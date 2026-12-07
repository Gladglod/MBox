package com.github.tvbox.osc.music.api;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicTrack;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 各音乐平台的"列表 / 搜索"接口。
 *
 * <p>这里的分工和 LX Music 一样：<b>歌单、榜单、搜索是播放器自己对接平台接口拿的</b>，
 * 音源脚本只负责把「平台 + 歌曲 id」换成播放地址（musicUrl）。所以：
 * 本类给出 {@link MusicTrack}（source = 平台，id = 平台歌曲 id），
 * 播放时再交给 {@code LxSourceEngine.resolveMusicUrl}。</p>
 *
 * <p>所有接口都是公开的无签名接口，解析一律走防御式写法：单条解析失败就跳过，
 * 不会因为某个字段改名导致整页空掉。</p>
 */
public final class PlatformApi {
    public interface SongCallback {
        void onResult(List<MusicTrack> songs);

        void onError(String message);
    }

    /** 多平台搜索结果：某个平台挂了不影响其它平台 */
    public static class PlatformResult {
        public final String platform;
        public final List<MusicTrack> songs;
        public final String error;

        PlatformResult(String platform, List<MusicTrack> songs, String error) {
            this.platform = platform;
            this.songs = songs;
            this.error = error;
        }
    }

    public interface AllCallback {
        void onResult(List<PlatformResult> results);
    }

    public interface LyricCallback {
        void onResult(String lrc);

        void onError(String message);
    }

    public static final String KG = "kg";
    public static final String KW = "kw";
    public static final String TX = "tx";
    public static final String WY = "wy";
    public static final String MG = "mg";

    /** 五个平台都走公开接口：列表/搜索/榜单由播放器自己取，音源只负责解析播放地址 */
    public static final String[] SUPPORTED = {KG, KW, TX, WY, MG};

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/120.0.0.0 Mobile Safari/537.36";
    private static final int PAGE_SIZE = 30;

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private PlatformApi() {
    }

    public static boolean isSupported(String platform) {
        for (String item : SUPPORTED) {
            if (item.equals(platform)) return true;
        }
        return false;
    }

    public static String displayName(String platform) {
        if (KG.equals(platform)) return "酷狗音乐";
        if (KW.equals(platform)) return "酷我音乐";
        if (TX.equals(platform)) return "QQ 音乐";
        if (WY.equals(platform)) return "网易云音乐";
        if (MG.equals(platform)) return "咪咕音乐";
        return platform;
    }

    public static String displayNameEn(String platform) {
        if (KG.equals(platform)) return "KUGOU";
        if (KW.equals(platform)) return "KUWO";
        if (TX.equals(platform)) return "QQ MUSIC";
        if (WY.equals(platform)) return "NETEASE";
        if (MG.equals(platform)) return "MIGU";
        return platform == null ? "" : platform.toUpperCase();
    }

    public static int toneColorRes(String platform) {
        if (KG.equals(platform)) return R.color.music_tone_blue;
        if (KW.equals(platform)) return R.color.music_tone_amber;
        if (TX.equals(platform)) return R.color.music_tone_green;
        if (WY.equals(platform)) return R.color.music_tone_pink;
        return R.color.music_tone_cyan;
    }

    /** 各平台榜单：id 是平台自己的榜单号，全部实测可用 */
    public static List<MusicBoard> boards(String platform) {
        List<MusicBoard> list = new ArrayList<>();
        if (KG.equals(platform)) {
            list.add(new MusicBoard(platform, "8888", "TOP500", null));
            list.add(new MusicBoard(platform, "6666", "飙升榜", null));
            list.add(new MusicBoard(platform, "74534", "新歌榜", null));
            list.add(new MusicBoard(platform, "51341", "民谣榜", null));
            list.add(new MusicBoard(platform, "59900", "纯音乐榜", null));
            list.add(new MusicBoard(platform, "33160", "电音榜", null));
        } else if (KW.equals(platform)) {
            list.add(new MusicBoard(platform, "16", "热歌榜", null));
            list.add(new MusicBoard(platform, "93", "飙升榜", null));
            list.add(new MusicBoard(platform, "17", "新歌榜", null));
        } else if (TX.equals(platform)) {
            list.add(new MusicBoard(platform, "26", "热歌榜", null));
            list.add(new MusicBoard(platform, "27", "新歌榜", null));
            list.add(new MusicBoard(platform, "62", "飙升榜", null));
        } else if (WY.equals(platform)) {
            list.add(new MusicBoard(platform, "3778678", "热歌榜", null));
            list.add(new MusicBoard(platform, "3779629", "新歌榜", null));
            list.add(new MusicBoard(platform, "19723756", "飙升榜", null));
        } else if (MG.equals(platform)) {
            // id 取自 lx-music-mobile/src/utils/musicSdk/mg/leaderboard.js
            list.add(new MusicBoard(platform, "27553319", "新歌榜", null));
            list.add(new MusicBoard(platform, "27186466", "热歌榜", null));
            list.add(new MusicBoard(platform, "27553408", "原创榜", null));
            list.add(new MusicBoard(platform, "75959118", "音乐风向榜", null));
            list.add(new MusicBoard(platform, "23189399", "内地榜", null));
            list.add(new MusicBoard(platform, "23189800", "港台榜", null));
            list.add(new MusicBoard(platform, "19190036", "欧美榜", null));
            list.add(new MusicBoard(platform, "83176390", "国风金曲榜", null));
        }
        return list;
    }

    // ------------------------------------------------------------------ 搜索

    public static void search(String platform, String keyword, int page, SongCallback callback) {
        if (TextUtils.isEmpty(keyword) || callback == null) return;
        final String word = keyword.trim();
        if (KG.equals(platform)) {
            get("http://mobilecdn.kugou.com/api/v3/search/song?format=json&showtype=1&page="
                            + Math.max(1, page) + "&pagesize=" + PAGE_SIZE + "&keyword=" + encode(word),
                    null, new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            return parseKg(new JSONObject(text).optJSONObject("data"), "info");
                        }
                    }, callback);
        } else if (KW.equals(platform)) {
            get("http://search.kuwo.cn/r.s?ft=music&itemset=web_2013&client=kt&rformat=json&encoding=utf8"
                            + "&pn=" + Math.max(0, page - 1) + "&rn=" + PAGE_SIZE + "&all=" + encode(word),
                    null, new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            // 酷我返回的是单引号的伪 JSON，LX Music 也是直接把单引号替换掉再解析
                            return parseKw(new JSONObject(text.replace('\'', '"')), "abslist");
                        }
                    }, callback);
        } else if (TX.equals(platform)) {
            get("https://c.y.qq.com/soso/fcgi-bin/search_for_qq_cp?format=json&platform=yqq.json"
                            + "&needNewCode=0&p=" + Math.max(1, page) + "&n=" + PAGE_SIZE + "&w=" + encode(word),
                    "https://y.qq.com/", new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            JSONObject data = new JSONObject(text).optJSONObject("data");
                            if (data == null) return new ArrayList<>();
                            return parseTx(data.optJSONObject("song"), "list");
                        }
                    }, callback);
        } else if (WY.equals(platform)) {
            get("https://music.163.com/api/search/get?s=" + encode(word) + "&type=1&limit=" + PAGE_SIZE
                            + "&offset=" + Math.max(0, page - 1) * PAGE_SIZE,
                    "https://music.163.com/", new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            JSONObject result = new JSONObject(text).optJSONObject("result");
                            return parseWy(result == null ? null : result.optJSONArray("songs"));
                        }
                    }, callback);
        } else if (MG.equals(platform)) {
            // 咪咕 v3 搜索需要签名头，算法照抄 lx-music-mobile/mg/musicSearch.js
            String time = String.valueOf(System.currentTimeMillis());
            String sign = md5(word + "6cdc72a439cef99a3418d2a78aa28c73"
                    + "yyapp2d16148780a1dcc7408e06336b98cfd50"
                    + "963B7AA0D21511ED807EE5846EC87D20" + time);
            Map<String, String> headers = new HashMap<>();
            headers.put("uiVersion", "A_music_3.6.1");
            headers.put("deviceId", "963B7AA0D21511ED807EE5846EC87D20");
            headers.put("timestamp", time);
            headers.put("sign", sign);
            headers.put("channel", "0146921");
            headers.put("User-Agent", UA);
            get("https://jadeite.migu.cn/music_search/v3/search/searchAll?isCorrect=0&isCopyright=1"
                            + "&searchSwitch=%7B%22song%22%3A1%2C%22album%22%3A0%2C%22singer%22%3A0"
                            + "%2C%22tagSong%22%3A1%2C%22mvSong%22%3A0%2C%22bestShow%22%3A1"
                            + "%2C%22songlist%22%3A0%2C%22lyricSong%22%3A0%7D"
                            + "&pageSize=" + PAGE_SIZE + "&text=" + encode(word)
                            + "&pageNo=" + Math.max(1, page) + "&sort=0&sid=USS",
                    null, headers, new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            JSONObject body = new JSONObject(text);
                            if (!"000000".equals(body.optString("code"))) return new ArrayList<>();
                            JSONObject result = body.optJSONObject("songResultData");
                            return parseMgSongs(result == null ? null : result.optJSONArray("resultList"));
                        }
                    }, callback);
        } else {
            postError(callback, "暂不支持该平台的搜索");
        }
    }

    /** 并发搜所有平台，全部回来（或失败）后一次性回调 */
    public static void searchAll(final List<String> platforms, String keyword, final AllCallback callback) {
        if (platforms == null || platforms.isEmpty()) {
            if (callback != null) callback.onResult(new ArrayList<PlatformResult>());
            return;
        }
        final PlatformResult[] slots = new PlatformResult[platforms.size()];
        final AtomicInteger remain = new AtomicInteger(platforms.size());
        for (int i = 0; i < platforms.size(); i++) {
            final int index = i;
            final String platform = platforms.get(i);
            search(platform, keyword, 1, new SongCallback() {
                @Override
                public void onResult(List<MusicTrack> songs) {
                    slots[index] = new PlatformResult(platform, songs, null);
                    finishOne();
                }

                @Override
                public void onError(String message) {
                    slots[index] = new PlatformResult(platform, new ArrayList<MusicTrack>(), message);
                    finishOne();
                }

                private void finishOne() {
                    if (remain.decrementAndGet() != 0) return;
                    final List<PlatformResult> results = new ArrayList<>();
                    for (PlatformResult slot : slots) {
                        if (slot != null) results.add(slot);
                    }
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            if (callback != null) callback.onResult(results);
                        }
                    });
                }
            });
        }
    }

    // ------------------------------------------------------------------ 歌词

    /** LRC 原文解析器 */
    private interface TextParser {
        String parse(String text) throws Exception;
    }

    /**
     * 拿 LRC 原文。和 LX Music 一样：歌词是播放器调平台接口取的，
     * 音源脚本只管播放地址。酷狗返回加密 KRC，暂时不支持。
     */
    public static void lyric(String platform, final String songId, final LyricCallback callback) {
        if (TextUtils.isEmpty(platform) || TextUtils.isEmpty(songId) || callback == null) return;
        if (WY.equals(platform)) {
            getLyric("https://music.163.com/api/song/lyric?id=" + encode(songId) + "&lv=1&kv=1&tv=-1",
                    "https://music.163.com/", text -> {
                        JSONObject lrc = new JSONObject(text).optJSONObject("lrc");
                        return lrc == null ? "" : lrc.optString("lyric");
                    }, callback);
        } else if (TX.equals(platform)) {
            getLyric("https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?format=json"
                            + "&inCharset=utf8&outCharset=utf-8&platform=yqq.json&needNewCode=0"
                            + "&songmid=" + encode(songId),
                    "https://y.qq.com/", text -> {
                        String encoded = new JSONObject(text).optString("lyric");
                        if (TextUtils.isEmpty(encoded)) return "";
                        byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
                        // 不能用 Html.fromHtml：它会把 LRC 的换行压成空格，
                        // 整份歌词就变成一行了。只把实体换回来即可。
                        return new String(bytes, "UTF-8")
                                .replace("&amp;", "&")
                                .replace("&lt;", "<")
                                .replace("&gt;", ">")
                                .replace("&quot;", "\"")
                                .replace("&#39;", "'")
                                .replace("&nbsp;", " ");
                    }, callback);
        } else if (KW.equals(platform)) {
            getLyric("http://m.kuwo.cn/newh5/singles/songinfoandlrc?musicId=" + encode(songId),
                    null, text -> {
                        JSONObject data = new JSONObject(text).optJSONObject("data");
                        if (data == null) return "";
                        JSONArray list = data.optJSONArray("lrclist");
                        if (list == null) return "";
                        StringBuilder lrc = new StringBuilder();
                        for (int i = 0; i < list.length(); i++) {
                            JSONObject item = list.optJSONObject(i);
                            if (item == null) continue;
                            double time = item.optDouble("time", 0);
                            int minutes = (int) (time / 60);
                            int seconds = (int) (time % 60);
                            int hundredths = (int) Math.round((time - Math.floor(time)) * 100);
                            if (hundredths >= 100) {
                                hundredths = 0;
                                seconds++;
                            }
                            lrc.append('[').append(String.format("%02d", minutes)).append(':')
                                    .append(String.format("%02d", seconds)).append('.')
                                    .append(String.format("%02d", hundredths)).append(']')
                                    .append(item.optString("lineLyric")).append('\n');
                        }
                        return lrc.toString();
                    }, callback);
        } else {
            MAIN.post(() -> {
                if (callback != null) callback.onError("该平台暂不支持歌词");
            });
        }
    }

    private static void getLyric(String url, String referer, final TextParser parser,
                                 final LyricCallback callback) {
        Request.Builder builder = new Request.Builder().url(url).header("User-Agent", UA);
        if (!TextUtils.isEmpty(referer)) builder.header("Referer", referer);
        Call call;
        try {
            call = CLIENT.newCall(builder.build());
        } catch (Throwable th) {
            MAIN.post(() -> { if (callback != null) callback.onError(th.getMessage()); });
            return;
        }
        call.enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                MAIN.post(() -> {
                    if (callback != null) callback.onError(e == null ? "网络错误" : e.getMessage());
                });
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (Response closeable = response) {
                    if (!closeable.isSuccessful() || closeable.body() == null) {
                        final String error = "HTTP " + closeable.code();
                        MAIN.post(() -> { if (callback != null) callback.onError(error); });
                        return;
                    }
                    final String lrc = parser.parse(closeable.body().string());
                    MAIN.post(() -> {
                        if (callback == null) return;
                        if (TextUtils.isEmpty(lrc)) callback.onError("没有找到歌词");
                        else callback.onResult(lrc);
                    });
                } catch (Throwable th) {
                    final String message = th.getMessage();
                    MAIN.post(() -> { if (callback != null) callback.onError(message); });
                }
            }
        });
    }

    // ------------------------------------------------------------------ 榜单

    public static void songs(MusicBoard board, int page, SongCallback callback) {
        if (board == null || callback == null) return;
        final int p = Math.max(1, page);
        if (KG.equals(board.platform)) {
            get("http://mobilecdn.kugou.com/api/v3/rank/song?format=json&rankid=" + board.id
                            + "&page=" + p + "&pagesize=" + PAGE_SIZE,
                    null, new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            return parseKg(new JSONObject(text).optJSONObject("data"), "info");
                        }
                    }, callback);
        } else if (KW.equals(board.platform)) {
            get("http://kbangserver.kuwo.cn/ksong.s?from=pc&fmt=json&type=bang&data=content"
                            + "&show_copyright_off=0&pcmp4=1&isbang=1&id=" + board.id
                            + "&pn=" + (p - 1) + "&rn=" + PAGE_SIZE,
                    null, new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            return parseKw(new JSONObject(text.replace('\'', '"')), "musiclist");
                        }
                    }, callback);
        } else if (TX.equals(board.platform)) {
            get("https://c.y.qq.com/v8/fcg-bin/fcg_v8_toplist_cp.fcg?format=json&platform=yqq.json"
                            + "&needNewCode=0&topid=" + board.id
                            + "&song_begin=" + (p - 1) * PAGE_SIZE + "&song_num=" + PAGE_SIZE,
                    "https://y.qq.com/", new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            JSONArray songlist = new JSONObject(text).optJSONArray("songlist");
                            return parseTxTop(songlist);
                        }
                    }, callback);
        } else if (WY.equals(board.platform)) {
            get("https://music.163.com/api/playlist/detail?id=" + board.id,
                    "https://music.163.com/", new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            JSONObject result = new JSONObject(text).optJSONObject("result");
                            JSONArray tracks = result == null ? null : result.optJSONArray("tracks");
                            // 网易榜单接口一次给 200 首，全塞进列表会瞬间创建上百个
                            // 封面请求，主线程直接卡死。这里只取前 40 首。
                            List<MusicTrack> all = parseWy(tracks);
                            return all.size() > 40 ? new ArrayList<>(all.subList(0, 40)) : all;
                        }
                    }, callback);
        } else if (MG.equals(board.platform)) {
            get("https://app.c.nf.migu.cn/MIGUM2.0/v1.0/content/querycontentbyId.do?columnId="
                            + board.id + "&needAll=0",
                    "https://app.c.nf.migu.cn/", new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            JSONObject root = new JSONObject(text);
                            if (!"000000".equals(root.optString("code"))) return new ArrayList<>();
                            JSONObject column = root.optJSONObject("columnInfo");
                            JSONArray contents = column == null ? null : column.optJSONArray("contents");
                            List<MusicTrack> all = new ArrayList<>();
                            if (contents != null) {
                                for (int i = 0; i < contents.length(); i++) {
                                    JSONObject item = contents.optJSONObject(i);
                                    if (item == null) continue;
                                    MusicTrack track = parseMgSong(item.optJSONObject("objectInfo"));
                                    if (track != null) all.add(track);
                                }
                            }
                            return all.size() > 30 ? new ArrayList<>(all.subList(0, 30)) : all;
                        }
                    }, callback);
        } else {
            postError(callback, "暂不支持该平台的榜单");
        }
    }

    // ------------------------------------------------------------------ 歌单库

    public interface PlaylistCallback {
        void onResult(List<MusicPlaylist> playlists);

        void onError(String message);
    }

    public interface PlaylistAllCallback {
        void onResult(List<MusicPlaylist> all);
    }

    private interface PlaylistParser {
        List<MusicPlaylist> parse(String text) throws Exception;
    }

    /** 各平台推荐歌单：URL 与字段取自 lx-music-mobile 的 songList.js */
    public static void playlists(String platform, final PlaylistCallback callback) {
        if (callback == null) return;
        if (KG.equals(platform)) {
            getJson("http://www2.kugou.kugou.com/yueku/v9/special/getSpecial?is_ajax=1&cdn=cdn&t=5&c=&p=1",
                    null, text -> {
                        List<MusicPlaylist> out = new ArrayList<>();
                        JSONArray array = new JSONObject(text).optJSONArray("special_db");
                        if (array == null) return out;
                        for (int i = 0; i < array.length(); i++) {
                            JSONObject item = array.optJSONObject(i);
                            if (item == null) continue;
                            String id = item.optString("specialid");
                            if (TextUtils.isEmpty(id)) continue;
                            String cover = item.optString("imgurl").replace("{size}", "240");
                            out.add(new MusicPlaylist(KG, id, item.optString("specialname"), cover,
                                    item.optString("nickname"), item.optInt("songcount"), 0));
                        }
                        return out;
                    }, callback);
        } else if (KW.equals(platform)) {
            getJson("http://wapi.kuwo.cn/api/pc/classify/playlist/getRcmPlayList?loginUid=0&loginSid=0"
                            + "&appUid=76039576&&pn=1&rn=36&order=hot",
                    null, text -> {
                        List<MusicPlaylist> out = new ArrayList<>();
                        JSONObject data = new JSONObject(text).optJSONObject("data");
                        JSONArray array = data == null ? null : data.optJSONArray("data");
                        if (array == null) return out;
                        for (int i = 0; i < array.length(); i++) {
                            JSONObject item = array.optJSONObject(i);
                            if (item == null) continue;
                            String id = item.optString("id");
                            if (TextUtils.isEmpty(id)) continue;
                            out.add(new MusicPlaylist(KW, id, item.optString("name"),
                                    item.optString("img"), item.optString("uname"),
                                    item.optInt("total"), parseLong(item.optString("listencnt"))));
                        }
                        return out;
                    }, callback);
        } else if (TX.equals(platform)) {
            JSONObject comm = new JSONObject();
            try {
                comm.put("cv", 1602);
                comm.put("ct", 20);
            } catch (Throwable ignored) {
            }
            JSONObject feedReq = new JSONObject();
            JSONObject param = new JSONObject();
            JSONObject pl = new JSONObject();
            JSONObject root = new JSONObject();
            try {
                feedReq.put("From", 0);
                feedReq.put("Size", 36);
                param.put("IsReqFeed", true);
                param.put("FeedReq", feedReq);
                pl.put("module", "music.playlist.PlaylistSquare");
                pl.put("method", "GetRecommendWhole");
                pl.put("param", param);
                root.put("comm", comm);
                root.put("playlist", pl);
            } catch (Throwable ignored) {
            }
            getJson("https://u.y.qq.com/cgi-bin/musicu.fcg?loginUin=0&hostUin=0&format=json"
                            + "&inCharset=utf-8&outCharset=utf-8&notice=0&platform=wk_v15.json"
                            + "&needNewCode=0&data=" + encode(root.toString()),
                    "https://y.qq.com/", text -> {
                        List<MusicPlaylist> out = new ArrayList<>();
                        JSONObject playlist = new JSONObject(text).optJSONObject("playlist");
                        JSONObject data = playlist == null ? null : playlist.optJSONObject("data");
                        JSONObject feed = data == null ? null : data.optJSONObject("FeedRsp");
                        JSONArray array = feed == null ? null : feed.optJSONArray("List");
                        if (array == null) return out;
                        for (int i = 0; i < array.length(); i++) {
                            JSONObject wrapper = array.optJSONObject(i);
                            JSONObject basic = wrapper == null ? null
                                    : wrapper.optJSONObject("Playlist");
                            if (basic == null) basic = wrapper;
                            if (basic == null) continue;
                            basic = basic.optJSONObject("basic");
                            if (basic == null) continue;
                            String id = basic.optString("tid");
                            if (TextUtils.isEmpty(id)) continue;
                            JSONObject cover = basic.optJSONObject("cover");
                            String img = cover == null ? "" : cover.optString("medium_url");
                            if (TextUtils.isEmpty(img)) img = cover == null ? "" : cover.optString("default_url");
                            JSONObject creator = basic.optJSONObject("creator");
                            out.add(new MusicPlaylist(TX, id, basic.optString("title"), img,
                                    creator == null ? "" : creator.optString("nick"),
                                    basic.optInt("song_cnt"), parseLong(basic.optString("play_cnt"))));
                        }
                        return out;
                    }, callback);
        } else if (WY.equals(platform)) {
            getJson("https://music.163.com/api/playlist/list?cat=" + encode("全部")
                            + "&order=hot&limit=30&offset=0",
                    "https://music.163.com/", text -> {
                        List<MusicPlaylist> out = new ArrayList<>();
                        JSONArray array = new JSONObject(text).optJSONArray("playlists");
                        if (array == null) return out;
                        for (int i = 0; i < array.length(); i++) {
                            JSONObject item = array.optJSONObject(i);
                            if (item == null) continue;
                            String id = item.optString("id");
                            if (TextUtils.isEmpty(id)) continue;
                            JSONObject creator = item.optJSONObject("creator");
                            out.add(new MusicPlaylist(WY, id, item.optString("name"),
                                    item.optString("coverImgUrl"),
                                    creator == null ? "" : creator.optString("nickname"),
                                    item.optInt("trackCount"), item.optLong("playCount")));
                        }
                        return out;
                    }, callback);
        } else if (MG.equals(platform)) {
            getJson("https://app.c.nf.migu.cn/pc/bmw/page-data/playlist-square-recommend/v1.0"
                            + "?templateVersion=2&pageNo=1",
                    "https://app.c.nf.migu.cn/", text -> {
                        List<MusicPlaylist> out = new ArrayList<>();
                        JSONObject body = new JSONObject(text);
                        if (!"000000".equals(body.optString("code"))) return out;
                        JSONObject data = body.optJSONObject("data");
                        collectMiguPlaylists(data == null ? null : data.optJSONArray("contents"), out);
                        return out;
                    }, callback);
        } else {
            MAIN.post(() -> {
                if (callback != null) callback.onError("暂不支持该平台的歌单库");
            });
        }
    }

    private static void collectMiguPlaylists(JSONArray array, List<MusicPlaylist> out) {
        if (array == null) return;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            JSONArray children = item.optJSONArray("contents");
            if (children != null) {
                collectMiguPlaylists(children, out);
                continue;
            }
            if (!"2021".equals(item.optString("resType"))) continue;
            String id = item.optString("resId");
            if (TextUtils.isEmpty(id)) continue;
            String name = item.optString("txt");
            String cover = item.optString("img");
            if (!TextUtils.isEmpty(cover) && cover.startsWith("/")) {
                cover = "https://d.musicapp.migu.cn" + cover;
            }
            out.add(new MusicPlaylist(MG, id, name, cover, "", item.optInt("contentCount"), 0));
        }
    }

    /** 并发取所有平台歌单，随机汇总由调用方做 */
    public static void playlistsAll(final List<String> platforms, final PlaylistAllCallback callback) {
        if (platforms == null || platforms.isEmpty()) {
            if (callback != null) callback.onResult(new ArrayList<>());
            return;
        }
        final List<MusicPlaylist> all = new ArrayList<>();
        final AtomicInteger remain = new AtomicInteger(platforms.size());
        for (String platform : platforms) {
            playlists(platform, new PlaylistCallback() {
                @Override
                public void onResult(List<MusicPlaylist> list) {
                    synchronized (all) {
                        if (list != null) all.addAll(list);
                    }
                    finishOne();
                }

                @Override
                public void onError(String message) {
                    finishOne();
                }

                private void finishOne() {
                    if (remain.decrementAndGet() != 0) return;
                    MAIN.post(() -> {
                        if (callback == null) return;
                        synchronized (all) {
                            callback.onResult(new ArrayList<>(all));
                        }
                    });
                }
            });
        }
    }

    /** 歌单详情：最多取 30 首，避免一次渲染太多封面 */
    public static void playlistSongs(MusicPlaylist playlist, SongCallback callback) {
        if (playlist == null || callback == null) return;
        final String id = playlist.id;
        if (KG.equals(playlist.platform)) {
            get("http://mobilecdn.kugou.com/api/v3/special/song?specialid=" + id
                            + "&page=1&pagesize=30",
                    null, text -> cap(parseKg(new JSONObject(text).optJSONObject("data"), "info"), 30),
                    callback);
        } else if (KW.equals(playlist.platform)) {
            get("http://nplserver.kuwo.cn/pl.svc?op=getlistinfo&pid=" + id
                            + "&pn=0&rn=30&encode=utf8&keyset=pl2012&identity=kuwo&pcmp4=1"
                            + "&vipver=MUSIC_9.0.5.0_W1&newver=1",
                    null, text -> {
                        JSONObject root = new JSONObject(text.replace('\'', '"'));
                        return cap(parseKw(root, "musiclist"), 30);
                    }, callback);
        } else if (TX.equals(playlist.platform)) {
            get("https://c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg?type=1&json=1"
                            + "&utf8=1&onlysong=0&new_format=1&disstid=" + id
                            + "&loginUin=0&hostUin=0&format=json&inCharset=utf8&outCharset=utf-8"
                            + "&notice=0&platform=yqq.json&needNewCode=0",
                    "https://y.qq.com/", text -> {
                        JSONArray cdlist = new JSONObject(text).optJSONArray("cdlist");
                        JSONObject cd = cdlist == null ? null : cdlist.optJSONObject(0);
                        return cap(parseTxArray(cd == null ? null : cd.optJSONArray("songlist")), 30);
                    }, callback);
        } else if (WY.equals(playlist.platform)) {
            get("https://music.163.com/api/playlist/detail?id=" + id,
                    "https://music.163.com/", text -> {
                        JSONObject result = new JSONObject(text).optJSONObject("result");
                        return cap(parseWy(result == null ? null : result.optJSONArray("tracks")), 30);
                    }, callback);
        } else if (MG.equals(playlist.platform)) {
            get("https://app.c.nf.migu.cn/MIGUM3.0/resource/playlist/song/v2.0?pageNo=1"
                            + "&pageSize=30&playlistId=" + id,
                    "https://app.c.nf.migu.cn/", text -> {
                        JSONObject body = new JSONObject(text);
                        if (!"000000".equals(body.optString("code"))) return new ArrayList<>();
                        JSONObject data = body.optJSONObject("data");
                        return cap(parseMgSongs(data == null ? null : data.optJSONArray("songList")), 30);
                    }, callback);
        } else {
            postError(callback, "暂不支持该平台的歌单详情");
        }
    }

    private static List<MusicTrack> cap(List<MusicTrack> list, int limit) {
        if (list == null || list.size() <= limit) return list == null ? new ArrayList<>() : list;
        return new ArrayList<>(list.subList(0, limit));
    }

    private static long parseLong(String value) {
        if (TextUtils.isEmpty(value)) return 0;
        try {
            return (long) Double.parseDouble(value);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void getJson(String url, String referer, final PlaylistParser parser,
                                final PlaylistCallback callback) {
        Request.Builder builder = new Request.Builder().url(url).header("User-Agent", UA);
        if (!TextUtils.isEmpty(referer)) builder.header("Referer", referer);
        try {
            CLIENT.newCall(builder.build()).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    postPlaylistError(callback, e == null ? "网络错误" : e.getMessage());
                }

                @Override
                public void onResponse(Call call, Response response) {
                    try (Response closeable = response) {
                        if (!closeable.isSuccessful() || closeable.body() == null) {
                            postPlaylistError(callback, "HTTP " + closeable.code());
                            return;
                        }
                        final List<MusicPlaylist> list = parser.parse(closeable.body().string());
                        MAIN.post(() -> {
                            if (callback != null) {
                                callback.onResult(list == null ? new ArrayList<>() : list);
                            }
                        });
                    } catch (Throwable th) {
                        postPlaylistError(callback, th.getMessage());
                    }
                }
            });
        } catch (Throwable th) {
            postPlaylistError(callback, th.getMessage());
        }
    }

    private static void postPlaylistError(final PlaylistCallback callback, String message) {
        MAIN.post(() -> {
            if (callback != null) {
                callback.onError(TextUtils.isEmpty(message) ? "请求失败" : message);
            }
        });
    }

    // ------------------------------------------------------------------ 解析

    private interface Parser {
        List<MusicTrack> parse(String text) throws Exception;
    }

    private static List<MusicTrack> parseKg(JSONObject data, String key) {
        List<MusicTrack> out = new ArrayList<>();
        if (data == null) return out;
        JSONArray array = data.optJSONArray(key);
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                String hash = item.optString("hash");
                if (TextUtils.isEmpty(hash)) continue;
                String title = item.optString("songname");
                if (TextUtils.isEmpty(title)) title = item.optString("filename");
                String singer = item.optString("singername");
                if (TextUtils.isEmpty(singer)) singer = singerFromFilename(item.optString("filename"));
                if (TextUtils.isEmpty(singer)) singer = firstAuthor(item.optJSONArray("authors"));
                String cover = "";
                JSONObject trans = item.optJSONObject("trans_param");
                if (trans != null) {
                    cover = trans.optString("union_cover").replace("{size}", "240");
                }
                // 酷狗 hash 有大小写两种写法，统一小写，代理那边更好匹配
                out.add(MusicTrack.platform(hash.toLowerCase(), title, singer,
                        item.optString("album_name"), KG).withCover(cover));
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static List<MusicTrack> parseKw(JSONObject json, String key) {
        List<MusicTrack> out = new ArrayList<>();
        if (json == null) return out;
        JSONArray array = json.optJSONArray(key);
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                String id = item.optString("MUSICRID").replace("MUSIC_", "");
                if (TextUtils.isEmpty(id)) id = item.optString("id");
                if (TextUtils.isEmpty(id)) continue;
                String title = item.optString("NAME");
                if (TextUtils.isEmpty(title)) title = item.optString("SONGNAME");
                if (TextUtils.isEmpty(title)) title = item.optString("name");
                String singer = item.optString("ARTIST");
                if (TextUtils.isEmpty(singer)) singer = item.optString("artist");
                String album = item.optString("ALBUM");
                if (TextUtils.isEmpty(album)) album = item.optString("album");
                String cover = item.optString("web_albumpic_short");
                if (TextUtils.isEmpty(cover)) cover = item.optString("PICPATH");
                out.add(MusicTrack.platform(id, title, singer, album, KW).withCover(cover));
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static List<MusicTrack> parseTx(JSONObject song, String key) {
        if (song == null) return new ArrayList<>();
        return parseTxArray(song.optJSONArray(key));
    }

    private static List<MusicTrack> parseTxArray(JSONArray array) {
        List<MusicTrack> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                String mid = item.optString("songmid");
                if (TextUtils.isEmpty(mid)) continue;
                out.add(MusicTrack.platform(mid, item.optString("songname"),
                        txSingers(item.optJSONArray("singer")), item.optString("albumname"), TX)
                        .withCover(txCover(item.optString("albummid"))));
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    /** 榜单接口外面多包了一层 data */
    private static List<MusicTrack> parseTxTop(JSONArray songlist) {
        List<MusicTrack> out = new ArrayList<>();
        if (songlist == null) return out;
        for (int i = 0; i < songlist.length(); i++) {
            JSONObject wrapper = songlist.optJSONObject(i);
            if (wrapper == null) continue;
            JSONObject data = wrapper.optJSONObject("data");
            if (data == null) continue;
            try {
                String mid = data.optString("songmid");
                if (TextUtils.isEmpty(mid)) continue;
                out.add(MusicTrack.platform(mid, data.optString("songname"),
                        txSingers(data.optJSONArray("singer")), data.optString("albumname"), TX)
                        .withCover(txCover(data.optString("albummid"))));
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static List<MusicTrack> parseWy(JSONArray array) {
        List<MusicTrack> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                String id = item.optString("id");
                if (TextUtils.isEmpty(id)) continue;
                String title = item.optString("name");
                String singer = wySingers(item.optJSONArray("artists"));
                if (TextUtils.isEmpty(singer)) singer = wySingers(item.optJSONArray("ar"));
                JSONObject album = item.optJSONObject("album");
                if (album == null) album = item.optJSONObject("al");
                String albumName = album == null ? "" : album.optString("name");
                String cover = album == null ? "" : album.optString("picUrl");
                out.add(MusicTrack.platform(id, title, singer, albumName, WY).withCover(cover));
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    /** 咪咕 song 对象：歌单详情是扁平数组，搜索是「数组的数组」 */
    private static MusicTrack parseMgSong(JSONObject item) {
        if (item == null) return null;
        String id = item.optString("songId");
        if (TextUtils.isEmpty(id)) id = item.optString("copyrightId");
        if (TextUtils.isEmpty(id)) return null;
        String title = item.optString("songName");
        if (TextUtils.isEmpty(title)) title = item.optString("name");
        String singer = mgSingers(item.optJSONArray("singerList"));
        if (TextUtils.isEmpty(singer)) singer = mgSingers(item.optJSONArray("artists"));
        String cover = item.optString("img3");
        if (TextUtils.isEmpty(cover)) cover = item.optString("img2");
        if (TextUtils.isEmpty(cover)) cover = item.optString("img1");
        if (!TextUtils.isEmpty(cover) && cover.startsWith("/")) {
            cover = "https://d.musicapp.migu.cn" + cover;
        }
        return MusicTrack.platform(id, title, singer, item.optString("album"), MG)
                .withCover(cover);
    }

    private static List<MusicTrack> parseMgSongs(JSONArray array) {
        List<MusicTrack> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            Object value = array.opt(i);
            if (value instanceof JSONArray) {
                JSONArray group = (JSONArray) value;
                for (int j = 0; j < group.length(); j++) {
                    MusicTrack track = parseMgSong(group.optJSONObject(j));
                    if (track != null) out.add(track);
                }
            } else if (value instanceof JSONObject) {
                MusicTrack track = parseMgSong((JSONObject) value);
                if (track != null) out.add(track);
            }
        }
        return out;
    }

    private static String mgSingers(JSONArray singers) {
        if (singers == null) return "";
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < singers.length(); i++) {
            JSONObject singer = singers.optJSONObject(i);
            if (singer == null) continue;
            String name = singer.optString("name");
            if (TextUtils.isEmpty(name)) continue;
            if (builder.length() > 0) builder.append("/");
            builder.append(name);
        }
        return builder.toString();
    }

    private static String md5(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("MD5").digest(value.getBytes("UTF-8"));
            StringBuilder builder = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) builder.append(String.format("%02x", b & 0xff));
            return builder.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String txSingers(JSONArray singers) {
        if (singers == null) return "";
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < singers.length(); i++) {
            JSONObject singer = singers.optJSONObject(i);
            if (singer == null) continue;
            String name = singer.optString("name");
            if (TextUtils.isEmpty(name)) continue;
            if (builder.length() > 0) builder.append("/");
            builder.append(name);
        }
        return builder.toString();
    }

    private static String wySingers(JSONArray singers) {
        if (singers == null) return "";
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < singers.length(); i++) {
            JSONObject singer = singers.optJSONObject(i);
            if (singer == null) continue;
            String name = singer.optString("name");
            if (TextUtils.isEmpty(name)) continue;
            if (builder.length() > 0) builder.append("/");
            builder.append(name);
        }
        return builder.toString();
    }

    private static String txCover(String albumMid) {
        if (TextUtils.isEmpty(albumMid)) return "";
        return "https://y.gtimg.cn/music/photo_new/T002R300x300M000" + albumMid + ".jpg";
    }

    private static String singerFromFilename(String filename) {
        if (TextUtils.isEmpty(filename)) return "";
        int index = filename.indexOf(" - ");
        return index > 0 ? filename.substring(0, index).trim() : "";
    }

    private static String firstAuthor(JSONArray authors) {
        if (authors == null || authors.length() == 0) return "";
        JSONObject first = authors.optJSONObject(0);
        return first == null ? "" : first.optString("author_name");
    }

    // ------------------------------------------------------------------ 网络

    private static void get(final String url, final String referer, final Parser parser,
                            final SongCallback callback) {
        get(url, referer, null, parser, callback);
    }

    private static void get(final String url, final String referer,
                            final Map<String, String> headers, final Parser parser,
                            final SongCallback callback) {
        Request.Builder builder = new Request.Builder().url(url).header("User-Agent", UA);
        if (!TextUtils.isEmpty(referer)) builder.header("Referer", referer);
        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                builder.header(entry.getKey(), entry.getValue());
            }
        }
        Call call;
        try {
            call = CLIENT.newCall(builder.build());
        } catch (Throwable th) {
            postError(callback, th.getMessage());
            return;
        }
        call.enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                postError(callback, e == null || e.getMessage() == null ? "网络错误" : e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (Response closeable = response) {
                    if (!closeable.isSuccessful() || closeable.body() == null) {
                        postError(callback, "HTTP " + closeable.code());
                        return;
                    }
                    postResult(callback, parser.parse(closeable.body().string()));
                } catch (Throwable th) {
                    postError(callback, th.getMessage());
                }
            }
        });
    }

    private static void postResult(final SongCallback callback, final List<MusicTrack> songs) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (callback != null) callback.onResult(songs == null ? new ArrayList<MusicTrack>() : songs);
            }
        });
    }

    private static void postError(final SongCallback callback, final String message) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (callback != null) callback.onError(TextUtils.isEmpty(message) ? "请求失败" : message);
            }
        });
    }

    private static String encode(String text) {
        try {
            return URLEncoder.encode(text, "UTF-8");
        } catch (Throwable th) {
            return text;
        }
    }
}
