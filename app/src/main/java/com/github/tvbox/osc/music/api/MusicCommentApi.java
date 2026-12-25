package com.github.tvbox.osc.music.api;

import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.text.TextUtils;
import android.util.Base64;

import com.github.tvbox.osc.music.MusicTrack;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import okhttp3.FormBody;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * 各平台「歌曲评论」接口。
 *
 * <p>接口路径、参数与签名方式全部借鉴 LX Music 的
 * {@code src/utils/musicSdk/{kg,kw,tx,wy,mg}/comment.js}：</p>
 * <ul>
 *     <li>酷狗：{@code m.comment.service.kugou.com/r/v1/rank/{newest,topliked}}，参数按字典序拼 MD5 签名</li>
 *     <li>酷我：{@code ncomment.kuwo.cn/com.s}，{@code get_comment / get_rec_comment}</li>
 *     <li>QQ：最新走 {@code fcg_global_comment_h5.fcg}（需数字 songId），最热走 musicu
 *         {@code GetHotCommentList}；songmid → songId 先查 {@code get_song_detail_yqq}</li>
 *     <li>网易云：weapi（AES-CBC 两次 + RSA 无填充加密 secretKey），最新用 cursor 翻页</li>
 *     <li>咪咕：{@code app.c.nf.migu.cn/MIGUM3.0/user/comment/stack/v1.0}，最新用上一页最后一条 id 做游标</li>
 * </ul>
 *
 * <p>所有解析都是防御式的：单条评论字段缺失就跳过，不影响整页。请求统一放到后台线程，
 * 结果回主线程回调，调用方只需要用 token 防串即可。</p>
 */
public final class MusicCommentApi {
    public static final int DEFAULT_LIMIT = 20;

    public interface CommentCallback {
        void onResult(CommentPage page);

        void onError(String message);
    }

    /** 一页评论结果：total 可能为 0（平台没给总数），maxPage 由 total 与 limit 推算 */
    public static class CommentPage {
        public final List<MusicComment> comments;
        public final int total;
        public final int page;
        public final int limit;
        public final int maxPage;
        public final boolean hot;

        CommentPage(List<MusicComment> comments, int total, int page, int limit, boolean hot) {
            this.comments = comments == null ? new ArrayList<MusicComment>() : comments;
            this.total = Math.max(total, 0);
            this.page = page;
            this.limit = limit;
            this.hot = hot;
            if (this.total > 0) {
                this.maxPage = (int) Math.ceil(this.total / (double) limit);
            } else {
                // 平台没给总数：返回满一页就先当作还有下一页，下一页为空自然停
                this.maxPage = this.comments.size() >= limit ? page + 1 : page;
            }
        }
    }

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO = Executors.newFixedThreadPool(3);
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/120.0.0.0 Mobile Safari/537.36";

    private MusicCommentApi() {
    }

    /** 按当前播放曲目拉评论；本地曲目没有评论 */
    public static void comments(MusicTrack track, int page, boolean hot, CommentCallback callback) {
        if (track == null || track.isLocal() || TextUtils.isEmpty(track.id)) {
            postError(callback, "当前歌曲没有评论");
            return;
        }
        comments(track.source, track.id, page, hot, callback);
    }

    public static void comments(String platform, String songId, int page, boolean hot,
                                CommentCallback callback) {
        if (TextUtils.isEmpty(songId)) {
            postError(callback, "缺少歌曲 ID");
            return;
        }
        final int p = Math.max(1, page);
        final int limit = DEFAULT_LIMIT;
        final String pid = songId;
        IO.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    CommentPage result;
                    if (PlatformApi.KG.equals(platform)) result = fetchKg(pid, p, limit, hot);
                    else if (PlatformApi.KW.equals(platform)) result = fetchKw(pid, p, limit, hot);
                    else if (PlatformApi.TX.equals(platform)) result = fetchTx(pid, p, limit, hot);
                    else if (PlatformApi.WY.equals(platform)) result = fetchWy(pid, p, limit, hot);
                    else if (PlatformApi.MG.equals(platform)) result = fetchMg(pid, p, limit, hot);
                    else throw new IOException("该平台暂不支持评论");
                    postPage(callback, result);
                } catch (Throwable th) {
                    postError(callback, friendlyError(th));
                }
            }
        });
    }

    // ------------------------------------------------------------------ 酷狗

    private static CommentPage fetchKg(String hash, int page, int limit, boolean hot) throws Exception {
        long timestamp = System.currentTimeMillis();
        String params = "dfid=0&mid=16249512204336365674023395779019&clienttime=" + timestamp
                + "&uuid=0&extdata=" + hash + "&appid=1005&code=fc4be23b4e972707f36b8a828a93ba8a"
                + "&schash=" + hash + "&clientver=11409&p=" + page + "&clienttoken=&pagesize=" + limit
                + "&ver=10&kugouid=0";
        String url = "http://m.comment.service.kugou.com/r/v1/rank/" + (hot ? "topliked" : "newest")
                + "?" + params + "&signature=" + kgSignature(params);
        Request request = new Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) "
                        + "Chrome/107.0.0.0 Safari/537.36 Edg/107.0.1418.24")
                .build();
        JSONObject json = executeJson(request);
        if (json.optInt("err_code", -1) != 0) throw new IOException("获取评论失败");
        int total = json.optInt("count", 0);
        return new CommentPage(parseKgComments(json.optJSONArray("list")), total, page, limit, hot);
    }

    /** 酷狗签名：keyparam + 按字典序排好的参数串 + body + keyparam，取 MD5 */
    private static String kgSignature(String params) {
        String[] parts = params.split("&");
        List<String> sorted = new ArrayList<>();
        Collections.addAll(sorted, parts);
        Collections.sort(sorted);
        StringBuilder joined = new StringBuilder();
        for (String part : sorted) joined.append(part);
        String key = "OIlwieks28dk2k092lksi2UIkp";
        return md5(key + joined + key);
    }

    private static List<MusicComment> parseKgComments(JSONArray array) {
        List<MusicComment> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                MusicComment data = new MusicComment();
                data.id = item.optString("id");
                String content = item.optString("content");
                JSONArray atlist = item.optJSONArray("atlist");
                if (atlist != null) content = kgReplaceAt(content, atlist);
                data.text = decodeHtml(content);
                data.images = kgImages(item.optJSONArray("images"));
                data.location = item.optString("location");
                data.time = item.optLong("addtime", 0);
                data.timeStr = formatTime(data.time);
                data.userName = item.optString("user_name");
                data.avatar = item.optString("user_pic");
                data.userId = item.optString("user_id");
                JSONObject like = item.optJSONObject("like");
                data.likedCount = like == null ? 0 : like.optInt("likenum", 0);
                data.replyNum = item.optInt("reply_num", 0);

                // 回复某条评论的「楼中楼」：外层展示被回复的那句话，实际回复挂在 replies
                String pcontent = item.optString("pcontent");
                if (!TextUtils.isEmpty(pcontent)) {
                    MusicComment outer = new MusicComment();
                    outer.id = data.id;
                    outer.text = decodeHtml(pcontent);
                    outer.userName = item.optString("puser");
                    outer.userId = item.optString("puser_id");
                    outer.replies = new ArrayList<>();
                    outer.replies.add(data);
                    out.add(outer);
                } else {
                    out.add(data);
                }
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static String kgReplaceAt(String raw, JSONArray atlist) {
        String result = raw == null ? "" : raw;
        for (int i = 0; i < atlist.length(); i++) {
            JSONObject at = atlist.optJSONObject(i);
            if (at == null) continue;
            String id = at.optString("id");
            if (TextUtils.isEmpty(id)) continue;
            result = result.replace("[at=" + id + "]", "@" + at.optString("name") + " ");
        }
        return result;
    }

    private static List<String> kgImages(JSONArray images) {
        List<String> out = new ArrayList<>();
        if (images == null) return out;
        for (int i = 0; i < images.length(); i++) {
            JSONObject image = images.optJSONObject(i);
            if (image == null) continue;
            String url = image.optString("url");
            if (!TextUtils.isEmpty(url)) out.add(url);
        }
        return out;
    }

    // ------------------------------------------------------------------ 酷我

    private static CommentPage fetchKw(String songId, int page, int limit, boolean hot) throws Exception {
        String type = hot ? "get_rec_comment" : "get_comment";
        String url = "http://ncomment.kuwo.cn/com.s?f=web&type=" + type
                + "&aapiver=1&prod=kwplayer_ar_10.5.2.0&digest=15&sid=" + songId
                + "&start=" + (limit * (page - 1)) + "&msgflag=1&count=" + limit + "&newver=3&uid=0";
        Request request = new Request.Builder().url(url)
                .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 9;)")
                .build();
        JSONObject json = executeJson(request);
        if (!"200".equals(json.optString("code"))) throw new IOException("获取评论失败");
        int total = json.optInt(hot ? "hot_comments_counts" : "comments_counts", 0);
        JSONArray array = json.optJSONArray(hot ? "hot_comments" : "comments");
        return new CommentPage(parseKwComments(array), total, page, limit, hot);
    }

    private static List<MusicComment> parseKwComments(JSONArray array) {
        List<MusicComment> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                MusicComment c = new MusicComment();
                c.id = item.optString("id");
                c.text = item.optString("msg");
                c.time = parseLong(item.optString("time"), 0) * 1000L;
                c.timeStr = formatTime(c.time);
                c.userName = item.optString("u_name");
                c.avatar = item.optString("u_pic");
                c.userId = item.optString("u_id");
                c.likedCount = item.optInt("like_num", 0);
                c.replyNum = item.optInt("reply_num", 0);
                String mpic = item.optString("mpic");
                if (!TextUtils.isEmpty(mpic)) {
                    c.images.add(safeDecode(mpic));
                }
                JSONArray children = item.optJSONArray("child_comments");
                if (children != null) {
                    for (int j = 0; j < children.length(); j++) {
                        JSONObject child = children.optJSONObject(j);
                        if (child == null) continue;
                        MusicComment rc = new MusicComment();
                        rc.id = child.optString("id");
                        rc.text = child.optString("msg");
                        rc.time = parseLong(child.optString("time"), 0) * 1000L;
                        rc.timeStr = formatTime(rc.time);
                        rc.userName = child.optString("u_name");
                        rc.avatar = child.optString("u_pic");
                        rc.userId = child.optString("u_id");
                        rc.likedCount = child.optInt("like_num", 0);
                        String cmpic = child.optString("mpic");
                        if (!TextUtils.isEmpty(cmpic)) rc.images.add(cmpic);
                        c.replies.add(rc);
                    }
                    if (c.replyNum <= 0) c.replyNum = c.replies.size();
                }
                out.add(c);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ QQ 音乐

    private static final Map<String, String> TX_SONG_ID_CACHE = new ConcurrentHashMap<>();

    private static CommentPage fetchTx(String songmid, int page, int limit, boolean hot) throws Exception {
        String songId = txSongId(songmid);
        if (hot) {
            JSONObject comm = new JSONObject();
            comm.put("cv", 4747474);
            comm.put("ct", 24);
            comm.put("format", "json");
            comm.put("inCharset", "utf-8");
            comm.put("outCharset", "utf-8");
            comm.put("notice", 0);
            comm.put("platform", "yqq.json");
            comm.put("needNewCode", 1);
            comm.put("uin", 0);
            JSONObject param = new JSONObject();
            param.put("BizType", 1);
            param.put("BizId", songId);
            param.put("LastCommentSeqNo", "");
            param.put("PageSize", limit);
            param.put("PageNum", page - 1);
            param.put("HotType", 1);
            param.put("WithAirborne", 0);
            param.put("PicEnable", 1);
            JSONObject req = new JSONObject();
            req.put("module", "music.globalComment.CommentRead");
            req.put("method", "GetHotCommentList");
            req.put("param", param);
            JSONObject body = new JSONObject();
            body.put("comm", comm);
            body.put("req", req);
            Request request = new Request.Builder().url("https://u.y.qq.com/cgi-bin/musicu.fcg")
                    .post(RequestBody.create(JSON, body.toString()))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/113.0.0.0 Safari/537.36 Edg/113.0.0.0")
                    .header("Referer", "https://y.qq.com/")
                    .header("Origin", "https://y.qq.com")
                    .build();
            JSONObject json = executeJson(request);
            JSONObject r = json.optJSONObject("req");
            if (json.optInt("code", -1) != 0 || r == null || r.optInt("code", -1) != 0) {
                throw new IOException("获取热门评论失败");
            }
            JSONObject data = r.optJSONObject("data");
            JSONObject commentList = data == null ? null : data.optJSONObject("CommentList");
            if (commentList == null) throw new IOException("获取热门评论失败");
            int total = commentList.optInt("Total", 0);
            List<MusicComment> list = parseTxHotComments(commentList.optJSONArray("Comments"));
            return new CommentPage(list, total, page, limit, true);
        }

        FormBody form = new FormBody.Builder()
                .add("uin", "0")
                .add("format", "json")
                .add("cid", "205360772")
                .add("reqtype", "2")
                .add("biztype", "1")
                .add("topid", songId)
                .add("cmd", "8")
                .add("needmusiccrit", "1")
                .add("pagenum", String.valueOf(page - 1))
                .add("pagesize", String.valueOf(limit))
                .build();
        Request request = new Request.Builder()
                .url("http://c.y.qq.com/base/fcgi-bin/fcg_global_comment_h5.fcg")
                .post(form)
                .header("User-Agent", "Mozilla/5.0 (compatible; MSIE 9.0; Windows NT 6.1; WOW64; Trident/5.0)")
                .build();
        JSONObject json = executeJson(request);
        if (json.optInt("code", -1) != 0) throw new IOException("获取评论失败");
        JSONObject comment = json.optJSONObject("comment");
        if (comment == null) throw new IOException("获取评论失败");
        int total = comment.optInt("commenttotal", 0);
        List<MusicComment> list = parseTxNewComments(comment.optJSONArray("commentlist"));
        return new CommentPage(list, total, page, limit, false);
    }

    /** QQ 评论接口要数字 songId，队列里存的是 songmid，先查一次歌曲详情并缓存 */
    private static String txSongId(String songmid) throws Exception {
        String cached = TX_SONG_ID_CACHE.get(songmid);
        if (!TextUtils.isEmpty(cached)) return cached;
        JSONObject comm = new JSONObject();
        comm.put("ct", "19");
        comm.put("cv", "1859");
        comm.put("uin", "0");
        JSONObject param = new JSONObject();
        param.put("song_type", 0);
        param.put("song_mid", songmid);
        JSONObject req = new JSONObject();
        req.put("module", "music.pf_song_detail_svr");
        req.put("method", "get_song_detail_yqq");
        req.put("param", param);
        JSONObject body = new JSONObject();
        body.put("comm", comm);
        body.put("req", req);
        Request request = new Request.Builder().url("https://u.y.qq.com/cgi-bin/musicu.fcg")
                .post(RequestBody.create(JSON, body.toString()))
                .header("User-Agent", "Mozilla/5.0 (compatible; MSIE 9.0; Windows NT 6.1; WOW64; Trident/5.0)")
                .build();
        JSONObject json = executeJson(request);
        JSONObject r = json.optJSONObject("req");
        if (json.optInt("code", -1) != 0 || r == null || r.optInt("code", -1) != 0) {
            throw new IOException("获取歌曲信息失败");
        }
        JSONObject data = r.optJSONObject("data");
        JSONObject info = data == null ? null : data.optJSONObject("track_info");
        String id = info == null ? "" : info.optString("id");
        if (TextUtils.isEmpty(id) || "0".equals(id)) throw new IOException("获取歌曲 ID 失败");
        TX_SONG_ID_CACHE.put(songmid, id);
        return id;
    }

    private static List<MusicComment> parseTxNewComments(JSONArray array) {
        List<MusicComment> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                MusicComment c = new MusicComment();
                String rootId = item.optString("rootcommentid");
                String commentId = item.optString("commentid");
                c.id = rootId + "_" + commentId;
                c.text = replaceTxEmoji(item.optString("rootcommentcontent")).replace("\\n", "\n");
                c.time = txTime(item.optString("time"));
                c.timeStr = formatTime(c.time);
                String nick = item.optString("rootcommentnick");
                c.userName = nick.startsWith("@") ? nick.substring(1) : nick;
                c.avatar = item.optString("avatarurl");
                c.userId = item.optString("encrypt_rootcommentuin");
                c.likedCount = item.optInt("praisenum", 0);

                JSONArray middle = item.optJSONArray("middlecommentcontent");
                if (middle != null) {
                    for (int j = 0; j < middle.length(); j++) {
                        JSONObject sub = middle.optJSONObject(j);
                        if (sub == null) continue;
                        MusicComment rc = new MusicComment();
                        String subId = sub.optString("subcommentid");
                        rc.id = "sub_" + rootId + "_" + subId;
                        rc.text = replaceTxEmoji(sub.optString("subcommentcontent")).replace("\\n", "\n");
                        boolean self = subId.equals(commentId);
                        rc.time = self ? c.time : 0;
                        rc.timeStr = self ? c.timeStr : "";
                        String subNick = sub.optString("replynick");
                        rc.userName = subNick.startsWith("@") ? subNick.substring(1) : subNick;
                        rc.avatar = sub.optString("avatarurl");
                        rc.userId = sub.optString("encrypt_replyuin");
                        rc.likedCount = sub.optInt("praisenum", 0);
                        c.replies.add(rc);
                    }
                }
                out.add(c);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static List<MusicComment> parseTxHotComments(JSONArray array) {
        List<MusicComment> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                MusicComment c = new MusicComment();
                c.id = item.optString("SeqNo") + "_" + item.optString("CmId");
                c.text = replaceTxEmoji(item.optString("Content")).replace("\\n", "\n");
                c.time = txTime(item.optString("PubTime"));
                c.timeStr = formatTime(c.time);
                c.userName = item.optString("Nick");
                c.avatar = item.optString("Avatar");
                c.location = item.optString("Location");
                c.userId = item.optString("EncryptUin");
                c.likedCount = item.optInt("PraiseNum", 0);
                String pic = item.optString("Pic");
                if (!TextUtils.isEmpty(pic)) c.images.add(pic);

                JSONArray subs = item.optJSONArray("SubComments");
                if (subs != null) {
                    for (int j = 0; j < subs.length(); j++) {
                        JSONObject sub = subs.optJSONObject(j);
                        if (sub == null) continue;
                        MusicComment rc = new MusicComment();
                        rc.id = "sub_" + sub.optString("SeqNo") + "_" + sub.optString("CmId");
                        rc.text = replaceTxEmoji(sub.optString("Content")).replace("\\n", "\n");
                        rc.time = txTime(sub.optString("PubTime"));
                        rc.timeStr = formatTime(rc.time);
                        rc.userName = sub.optString("Nick");
                        rc.avatar = sub.optString("Avatar");
                        rc.userId = sub.optString("EncryptUin");
                        rc.likedCount = sub.optInt("PraiseNum", 0);
                        String subPic = sub.optString("Pic");
                        if (!TextUtils.isEmpty(subPic)) rc.images.add(subPic);
                        c.replies.add(rc);
                    }
                }
                out.add(c);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static final Pattern TX_EMOJI = Pattern.compile("\\[em\\](e\\d+)\\[/em\\]");

    private static final Map<String, String> TX_EMOJIS = new HashMap<>();

    static {
        TX_EMOJIS.put("e400846", "😘");
        TX_EMOJIS.put("e400874", "😴");
        TX_EMOJIS.put("e400825", "😃");
        TX_EMOJIS.put("e400847", "😙");
        TX_EMOJIS.put("e400835", "😍");
        TX_EMOJIS.put("e400873", "😳");
        TX_EMOJIS.put("e400836", "😎");
        TX_EMOJIS.put("e400867", "😭");
        TX_EMOJIS.put("e400832", "😊");
        TX_EMOJIS.put("e400837", "😏");
        TX_EMOJIS.put("e400875", "😫");
        TX_EMOJIS.put("e400831", "😉");
        TX_EMOJIS.put("e400855", "😡");
        TX_EMOJIS.put("e400823", "😄");
        TX_EMOJIS.put("e400862", "😨");
        TX_EMOJIS.put("e400844", "😖");
        TX_EMOJIS.put("e400841", "😓");
        TX_EMOJIS.put("e400830", "😈");
        TX_EMOJIS.put("e400828", "😆");
        TX_EMOJIS.put("e400833", "😋");
        TX_EMOJIS.put("e400822", "😀");
        TX_EMOJIS.put("e400843", "😕");
        TX_EMOJIS.put("e400829", "😇");
        TX_EMOJIS.put("e400824", "😂");
        TX_EMOJIS.put("e400834", "😌");
        TX_EMOJIS.put("e400877", "😷");
        TX_EMOJIS.put("e400132", "🍉");
        TX_EMOJIS.put("e400181", "🍺");
        TX_EMOJIS.put("e401067", "☕️");
        TX_EMOJIS.put("e400186", "🥧");
        TX_EMOJIS.put("e400343", "🐷");
        TX_EMOJIS.put("e400116", "🌹");
        TX_EMOJIS.put("e400126", "🍃");
        TX_EMOJIS.put("e400613", "💋");
        TX_EMOJIS.put("e401236", "❤️");
        TX_EMOJIS.put("e400622", "💔");
        TX_EMOJIS.put("e400637", "💣");
        TX_EMOJIS.put("e400643", "💩");
        TX_EMOJIS.put("e400773", "🔪");
        TX_EMOJIS.put("e400102", "🌛");
        TX_EMOJIS.put("e401328", "🌞");
        TX_EMOJIS.put("e400420", "👏");
        TX_EMOJIS.put("e400914", "🙌");
        TX_EMOJIS.put("e400408", "👍");
        TX_EMOJIS.put("e400414", "👎");
        TX_EMOJIS.put("e401121", "✋");
        TX_EMOJIS.put("e400396", "👋");
        TX_EMOJIS.put("e400384", "👉");
        TX_EMOJIS.put("e401115", "✊");
        TX_EMOJIS.put("e400402", "👌");
        TX_EMOJIS.put("e400905", "🙈");
        TX_EMOJIS.put("e400906", "🙉");
        TX_EMOJIS.put("e400907", "🙊");
        TX_EMOJIS.put("e400562", "👻");
        TX_EMOJIS.put("e400932", "🙏");
        TX_EMOJIS.put("e400644", "💪");
        TX_EMOJIS.put("e400611", "💉");
        TX_EMOJIS.put("e400185", "🎁");
        TX_EMOJIS.put("e400655", "💰");
        TX_EMOJIS.put("e400325", "🐥");
        TX_EMOJIS.put("e400612", "💊");
        TX_EMOJIS.put("e400198", "🎉");
        TX_EMOJIS.put("e401685", "⚡️");
        TX_EMOJIS.put("e400631", "💝");
        TX_EMOJIS.put("e400768", "🔥");
        TX_EMOJIS.put("e400432", "👑");
    }

    private static String replaceTxEmoji(String text) {
        if (TextUtils.isEmpty(text)) return "";
        Matcher matcher = TX_EMOJI.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String emoji = TX_EMOJIS.get(matcher.group(1));
            matcher.appendReplacement(sb, Matcher.quoteReplacement(emoji == null ? "" : emoji));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static long txTime(String value) {
        if (TextUtils.isEmpty(value)) return 0;
        String v = value.trim();
        try {
            long n = Long.parseLong(v);
            if (v.length() <= 10) return n * 1000L;
            return n;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ 网易云

    private static final String WY_IV = "0102030405060708";
    private static final String WY_PRESET_KEY = "0CoJUm6Qyw8W8jud";
    private static final String WY_PUBLIC_KEY =
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDgtQn2JZ34ZC28NWYpAUd98iZ37BUrX/aKzmFbt7clFSs6sXqHauqKWqdt"
                    + "LkF2KexO40H1YTX8z2lSgBBOAxLsvaklV8k4cBFK9snQXE9/DDaFt6Rr7iVZMldczhC0JNgTz+SHXT6CBHuX3e9SdB1"
                    + "Ua44oncaTWz7OBGLbCiK45wIDAQAB";
    private static final Map<String, Long> WY_CURSORS = new ConcurrentHashMap<>();
    private static final Random RANDOM = new Random();

    private static CommentPage fetchWy(String songId, int page, int limit, boolean hot) throws Exception {
        String rid = "R_SO_4_" + songId;
        String params;
        String encSecKey;
        if (hot) {
            JSONObject payload = new JSONObject();
            payload.put("rid", rid);
            payload.put("limit", limit);
            payload.put("offset", limit * (page - 1));
            payload.put("beforeTime", String.valueOf(System.currentTimeMillis()));
            String[] weapi = weapi(payload);
            params = weapi[0];
            encSecKey = weapi[1];
            Request request = new Request.Builder()
                    .url("https://music.163.com/weapi/v1/resource/hotcomments/" + rid)
                    .post(new FormBody.Builder().add("params", params).add("encSecKey", encSecKey).build())
                    .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) "
                            + "Chrome/60.0.3112.90 Safari/537.36")
                    .header("Referer", "https://music.163.com/")
                    .header("Origin", "https://music.163.com")
                    .build();
            JSONObject json = executeJson(request);
            if (json.optInt("code", -1) != 200) throw new IOException("获取热门评论失败");
            JSONArray array = json.optJSONArray("hotComments");
            List<MusicComment> list = parseWyComments(array);
            int total = json.optInt("total", 0);
            if (total <= 0) total = list.size();
            return new CommentPage(list, total, page, limit, true);
        }

        long cursor;
        if (page <= 1) {
            cursor = System.currentTimeMillis();
            WY_CURSORS.remove(songId);
        } else {
            Long saved = WY_CURSORS.get(songId);
            cursor = saved == null ? System.currentTimeMillis() : saved;
        }
        JSONObject payload = new JSONObject();
        payload.put("cursor", cursor);
        payload.put("offset", 0);
        payload.put("orderType", 1);
        payload.put("pageNo", page);
        payload.put("pageSize", limit);
        payload.put("rid", rid);
        payload.put("threadId", rid);
        String[] weapi = weapi(payload);
        params = weapi[0];
        encSecKey = weapi[1];
        Request request = new Request.Builder()
                .url("https://music.163.com/weapi/comment/resource/comments/get")
                .post(new FormBody.Builder().add("params", params).add("encSecKey", encSecKey).build())
                .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) "
                        + "Chrome/60.0.3112.90 Safari/537.36")
                .header("Referer", "https://music.163.com/")
                .header("Origin", "https://music.163.com")
                .build();
        JSONObject json = executeJson(request);
        if (json.optInt("code", -1) != 200) throw new IOException("获取评论失败");
        JSONObject data = json.optJSONObject("data");
        if (data == null) throw new IOException("获取评论失败");
        long nextCursor = data.optLong("cursor", 0);
        if (nextCursor > 0) WY_CURSORS.put(songId, nextCursor);
        int total = data.optInt("totalCount", 0);
        List<MusicComment> list = parseWyComments(data.optJSONArray("comments"));
        return new CommentPage(list, total, page, limit, false);
    }

    /** weapi 加密：两次 AES-CBC + RSA 无填充加密 secretKey，返回 [params, encSecKey] */
    private static String[] weapi(JSONObject object) throws Exception {
        String text = object.toString();
        StringBuilder keyBuilder = new StringBuilder(16);
        for (int i = 0; i < 16; i++) keyBuilder.append((char) ('0' + RANDOM.nextInt(10)));
        String secretKey = keyBuilder.toString();
        String first = wyAes(text, WY_PRESET_KEY, WY_IV);
        String params = wyAes(first, secretKey, WY_IV);
        String encSecKey = wyRsa(secretKey);
        return new String[]{params, encSecKey};
    }

    private static String wyAes(String text, String key, String iv) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS7Padding");
        cipher.init(Cipher.ENCRYPT_MODE,
                new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "AES"),
                new IvParameterSpec(iv.getBytes(StandardCharsets.UTF_8)));
        return Base64.encodeToString(cipher.doFinal(text.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
    }

    private static String wyRsa(String secretKey) throws Exception {
        byte[] reversed = new StringBuilder(secretKey).reverse().toString().getBytes(StandardCharsets.UTF_8);
        byte[] block = new byte[128];
        System.arraycopy(reversed, 0, block, 128 - reversed.length, reversed.length);
        PublicKey publicKey = KeyFactory.getInstance("RSA").generatePublic(
                new X509EncodedKeySpec(Base64.decode(WY_PUBLIC_KEY, Base64.DEFAULT)));
        Cipher cipher = Cipher.getInstance("RSA/ECB/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, publicKey);
        byte[] encrypted = cipher.doFinal(block);
        StringBuilder hex = new StringBuilder(encrypted.length * 2);
        for (byte b : encrypted) hex.append(String.format(Locale.US, "%02x", b & 0xff));
        return hex.toString();
    }

    private static final String[][] WY_EMOJIS = {
            {"大笑", "😃"}, {"可爱", "😊"}, {"憨笑", "☺️"}, {"色", "😍"}, {"亲亲", "😙"},
            {"惊恐", "😱"}, {"流泪", "😭"}, {"亲", "😚"}, {"呆", "😳"}, {"哀伤", "😔"},
            {"呲牙", "😁"}, {"吐舌", "😝"}, {"撇嘴", "😒"}, {"怒", "😡"}, {"奸笑", "😏"},
            {"汗", "😓"}, {"痛苦", "😖"}, {"惶恐", "😰"}, {"生病", "😨"}, {"口罩", "😷"},
            {"大哭", "😂"}, {"晕", "😵"}, {"发怒", "👿"}, {"开心", "😄"}, {"鬼脸", "😜"},
            {"皱眉", "😞"}, {"流感", "😢"}, {"爱心", "❤️"}, {"心碎", "💔"}, {"钟情", "💘"},
            {"星星", "⭐️"}, {"生气", "💢"}, {"便便", "💩"}, {"强", "👍"}, {"弱", "👎"},
            {"拜", "🙏"}, {"牵手", "👫"}, {"跳舞", "👯‍♀️"}, {"禁止", "🙅‍♀️"}, {"这边", "💁‍♀️"},
            {"爱意", "💏"}, {"示爱", "👩‍❤️‍👨"}, {"嘴唇", "👄"}, {"狗", "🐶"}, {"猫", "🐱"},
            {"猪", "🐷"}, {"兔子", "🐰"}, {"小鸡", "🐤"}, {"公鸡", "🐔"}, {"幽灵", "👻"},
            {"圣诞", "🎅"}, {"外星", "👽"}, {"钻石", "💎"}, {"礼物", "🎁"}, {"男孩", "👦"},
            {"女孩", "👧"}, {"蛋糕", "🎂"}, {"18", "🔞"}, {"圈", "⭕"}, {"叉", "❌"},
    };

    private static String applyWyEmoji(String text) {
        if (TextUtils.isEmpty(text)) return "";
        String result = text;
        for (String[] pair : WY_EMOJIS) {
            result = result.replace("[" + pair[0] + "]", pair[1]);
        }
        return result;
    }

    private static List<MusicComment> parseWyComments(JSONArray array) {
        List<MusicComment> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                MusicComment data = new MusicComment();
                data.id = item.optString("commentId");
                data.text = applyWyEmoji(item.optString("content"));
                data.time = item.optLong("time", 0);
                data.timeStr = formatTime(data.time);
                JSONObject ip = item.optJSONObject("ipLocation");
                data.location = ip == null ? "" : ip.optString("location");
                JSONObject user = item.optJSONObject("user");
                if (user != null) {
                    data.userName = user.optString("nickname");
                    data.avatar = user.optString("avatarUrl");
                    data.userId = user.optString("userId");
                }
                data.likedCount = item.optInt("likedCount", 0);
                JSONArray replied = item.optJSONArray("beReplied");
                JSONObject replyData = replied == null ? null : replied.optJSONObject(0);
                if (replyData != null) {
                    MusicComment outer = new MusicComment();
                    outer.id = data.id;
                    outer.text = applyWyEmoji(replyData.optString("content"));
                    JSONObject ruser = replyData.optJSONObject("user");
                    if (ruser != null) {
                        outer.userName = ruser.optString("nickname");
                        outer.avatar = ruser.optString("avatarUrl");
                        outer.userId = ruser.optString("userId");
                    }
                    outer.time = data.time;
                    JSONObject rip = replyData.optJSONObject("ipLocation");
                    outer.location = rip == null ? "" : rip.optString("location");
                    outer.replies = new ArrayList<>();
                    outer.replies.add(data);
                    out.add(outer);
                } else {
                    out.add(data);
                }
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ 咪咕

    private static final Map<String, Map<String, String>> MG_CURSORS = new ConcurrentHashMap<>();

    private static CommentPage fetchMg(String songId, int page, int limit, boolean hot) throws Exception {
        String url;
        if (hot) {
            url = "https://app.c.nf.migu.cn/MIGUM3.0/user/comment/stack/v1.0?pageSize=" + limit
                    + "&queryType=2&resourceId=" + songId + "&resourceType=2&hotCommentStart="
                    + ((page - 1) * limit);
        } else {
            String commentId = "";
            if (page > 1) {
                Map<String, String> cursors = MG_CURSORS.get(songId);
                commentId = cursors == null ? "" : cursors.get(String.valueOf(page));
                if (TextUtils.isEmpty(commentId)) throw new IOException("获取评论失败");
            }
            url = "https://app.c.nf.migu.cn/MIGUM3.0/user/comment/stack/v1.0?pageSize=" + limit
                    + "&queryType=1&resourceId=" + songId + "&resourceType=2&commentId=" + commentId;
        }
        Request request = new Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 13_2_3 like Mac OS X) "
                        + "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/13.0.3 Mobile/15E148 Safari/604.1")
                .build();
        JSONObject json = executeJson(request);
        if (!"000000".equals(json.optString("code"))) throw new IOException("获取评论失败");
        JSONObject data = json.optJSONObject("data");
        if (data == null) throw new IOException("获取评论失败");
        int total;
        JSONArray array;
        if (hot) {
            total = parseLong(data.optString("cfgHotCount"), 0).intValue();
            array = data.optJSONArray("hotComments");
        } else {
            total = parseLong(data.optString("commentNums"), 0).intValue();
            array = data.optJSONArray("comments");
        }
        List<MusicComment> list = parseMgComments(array);
        if (!hot) {
            if (page == 1) MG_CURSORS.remove(songId);
            if (!list.isEmpty()) {
                Map<String, String> cursors = MG_CURSORS.get(songId);
                if (cursors == null) {
                    cursors = new ConcurrentHashMap<>();
                    MG_CURSORS.put(songId, cursors);
                }
                cursors.put(String.valueOf(page + 1), list.get(list.size() - 1).id);
            }
        }
        return new CommentPage(list, total, page, limit, hot);
    }

    private static List<MusicComment> parseMgComments(JSONArray array) {
        List<MusicComment> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                MusicComment c = new MusicComment();
                c.id = item.optString("commentId");
                c.text = item.optString("commentInfo");
                c.time = parseMgTime(item.optString("commentTime"));
                c.timeStr = formatTime(c.time);
                JSONObject user = item.optJSONObject("user");
                if (user != null) {
                    c.userName = user.optString("nickName");
                    String avatar = user.optString("middleIcon");
                    if (TextUtils.isEmpty(avatar)) avatar = user.optString("bigIcon");
                    if (TextUtils.isEmpty(avatar)) avatar = user.optString("smallIcon");
                    c.avatar = avatar;
                    c.userId = user.optString("userId");
                }
                JSONObject op = item.optJSONObject("opNumItem");
                c.likedCount = op == null ? 0 : op.optInt("thumbNum", 0);
                c.replyNum = item.optInt("replyTotalCount", 0);
                JSONArray replies = item.optJSONArray("replyComments");
                if (replies != null) {
                    for (int j = 0; j < replies.length(); j++) {
                        JSONObject sub = replies.optJSONObject(j);
                        if (sub == null) continue;
                        MusicComment rc = new MusicComment();
                        rc.id = sub.optString("replyId");
                        rc.text = sub.optString("replyInfo");
                        rc.time = parseMgTime(sub.optString("replyTime"));
                        rc.timeStr = formatTime(rc.time);
                        JSONObject ruser = sub.optJSONObject("user");
                        if (ruser != null) {
                            rc.userName = ruser.optString("nickName");
                            String avatar = ruser.optString("middleIcon");
                            if (TextUtils.isEmpty(avatar)) avatar = ruser.optString("bigIcon");
                            if (TextUtils.isEmpty(avatar)) avatar = ruser.optString("smallIcon");
                            rc.avatar = avatar;
                            rc.userId = ruser.optString("userId");
                        }
                        c.replies.add(rc);
                    }
                }
                out.add(c);
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static long parseMgTime(String value) {
        if (TextUtils.isEmpty(value)) return 0;
        String v = value.trim();
        if (v.matches("\\d{10,13}")) {
            long n = parseLong(v, 0);
            return v.length() <= 10 ? n * 1000L : n;
        }
        String[] patterns = {"yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd"};
        for (String pattern : patterns) {
            try {
                SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.CHINA);
                format.setLenient(false);
                java.util.Date date = format.parse(v);
                if (date != null) return date.getTime();
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ 通用工具

    private static JSONObject executeJson(Request request) throws Exception {
        try (Response response = CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("HTTP " + response.code());
            }
            String text = response.body().string();
            if (TextUtils.isEmpty(text)) throw new IOException("空响应");
            try {
                return new JSONObject(text);
            } catch (Throwable ignored) {
                // 酷我的接口偶尔返回单引号伪 JSON
                return new JSONObject(text.replace('\'', '"'));
            }
        }
    }

    private static String friendlyError(Throwable th) {
        if (th == null) return "加载失败";
        String message = th.getMessage();
        if (TextUtils.isEmpty(message)) return "加载失败";
        return message;
    }

    private static void postPage(final CommentCallback callback, final CommentPage page) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (callback != null) callback.onResult(page);
            }
        });
    }

    private static void postError(final CommentCallback callback, final String message) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (callback != null) callback.onError(TextUtils.isEmpty(message) ? "加载失败" : message);
            }
        });
    }

    private static String md5(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) builder.append(String.format(Locale.US, "%02x", b & 0xff));
            return builder.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String decodeHtml(String text) {
        if (TextUtils.isEmpty(text)) return "";
        try {
            String plain = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString();
            return plain.replace('\u00A0', ' ');
        } catch (Throwable ignored) {
            return text;
        }
    }

    private static String safeDecode(String value) {
        if (TextUtils.isEmpty(value)) return "";
        try {
            return java.net.URLDecoder.decode(value.replace("+", "%2B"), "UTF-8");
        } catch (Throwable ignored) {
            return value;
        }
    }

    private static Long parseLong(String value, long fallback) {
        if (TextUtils.isEmpty(value)) return fallback;
        try {
            return Long.parseLong(value.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    /** 评论时间：近期显示相对时间，今年显示月-日，跨年显示完整日期 */
    private static String formatTime(long millis) {
        if (millis <= 0) return "";
        long now = System.currentTimeMillis();
        long diff = now - millis;
        if (diff < 0) diff = 0;
        if (diff < 60_000L) return "刚刚";
        if (diff < 3_600_000L) return (diff / 60_000L) + " 分钟前";
        if (diff < 86_400_000L) return (diff / 3_600_000L) + " 小时前";
        if (diff < 2 * 86_400_000L) return "昨天";
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(millis);
        Calendar nowCalendar = Calendar.getInstance();
        String pattern = calendar.get(Calendar.YEAR) == nowCalendar.get(Calendar.YEAR)
                ? "MM-dd" : "yyyy-MM-dd";
        return new SimpleDateFormat(pattern, Locale.CHINA).format(new java.util.Date(millis));
    }
}
