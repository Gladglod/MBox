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
import java.util.Locale;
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

    /** 歌词结果：lrc 一定有，yrc 只有平台提供逐字歌词时才有 */
    public static class LyricResult {
        public final String lrc;
        public final String yrc;

        LyricResult(String lrc, String yrc) {
            this.lrc = lrc == null ? "" : lrc;
            this.yrc = yrc == null ? "" : yrc;
        }

        public boolean hasWords() {
            return !yrc.isEmpty();
        }
    }

    public interface LyricRichCallback {
        void onResult(LyricResult result);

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
    /** 搜索每页取 100 条，并继续翻页，不再只返回 30 条 */
    private static final int SEARCH_PAGE_SIZE = 100;
    private static final int SEARCH_MAX_PAGES = 5;
    /** 网易云补歌曲信息时一批带多少个 id（URL 长度和响应体大小的折中） */
    private static final int WY_SONG_BATCH = 50;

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
        if (KG.equals(platform)) return "狗音乐";
        if (KW.equals(platform)) return "我音乐";
        if (TX.equals(platform)) return "Q音乐";
        if (WY.equals(platform)) return "网音乐";
        if (MG.equals(platform)) return "咪音乐";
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
                            + Math.max(1, page) + "&pagesize=" + SEARCH_PAGE_SIZE + "&keyword=" + encode(word),
                    null, new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            return parseKg(new JSONObject(text).optJSONObject("data"), "info");
                        }
                    }, callback);
        } else if (KW.equals(platform)) {
            get("http://search.kuwo.cn/r.s?ft=music&itemset=web_2013&client=kt&rformat=json&encoding=utf8"
                            + "&pn=" + Math.max(0, page - 1) + "&rn=" + SEARCH_PAGE_SIZE + "&all=" + encode(word),
                    null, new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            // 酷我搜索返回的是单引号的伪 JSON
                            return parseKw(parseJsonLoose(text), "abslist");
                        }
                    }, callback);
        } else if (TX.equals(platform)) {
            get("https://c.y.qq.com/soso/fcgi-bin/search_for_qq_cp?format=json&platform=yqq.json"
                            + "&needNewCode=0&p=" + Math.max(1, page) + "&n=" + SEARCH_PAGE_SIZE + "&w=" + encode(word),
                    "https://y.qq.com/", new Parser() {
                        @Override
                        public List<MusicTrack> parse(String text) throws Exception {
                            JSONObject data = new JSONObject(text).optJSONObject("data");
                            if (data == null) return new ArrayList<>();
                            return parseTx(data.optJSONObject("song"), "list");
                        }
                    }, callback);
        } else if (WY.equals(platform)) {
            // /api/search/get 的 album 已不再返回 picUrl（只有 picId），改用 /api/cloudsearch/pc 取 al.picUrl
            get("https://music.163.com/api/cloudsearch/pc?s=" + encode(word) + "&type=1&limit=" + SEARCH_PAGE_SIZE
                            + "&offset=" + Math.max(0, page - 1) * SEARCH_PAGE_SIZE,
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
                            + "&pageSize=" + SEARCH_PAGE_SIZE + "&text=" + encode(word)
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

    /** 并发搜所有平台；每个平台内部继续翻页，直到取完或到安全上限 */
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
            searchPaged(platform, keyword, 1, new ArrayList<MusicTrack>(), new SongCallback() {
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

    private static void searchPaged(final String platform, final String keyword, final int page,
                                    final List<MusicTrack> acc, final SongCallback callback) {
        search(platform, keyword, page, new SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                if (songs != null) {
                    for (MusicTrack track : songs) {
                        if (!containsTrack(acc, track)) acc.add(track);
                    }
                }
                if (songs != null && songs.size() >= SEARCH_PAGE_SIZE && page < SEARCH_MAX_PAGES) {
                    searchPaged(platform, keyword, page + 1, acc, callback);
                } else {
                    callback.onResult(acc);
                }
            }

            @Override
            public void onError(String message) {
                if (acc.isEmpty()) callback.onError(message);
                else callback.onResult(acc);
            }
        });
    }

    private static boolean containsTrack(List<MusicTrack> list, MusicTrack track) {
        if (track == null) return true;
        for (MusicTrack item : list) {
            if (item != null && track.source.equals(item.source) && track.id.equals(item.id)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ 歌词

    /** LRC 原文解析器 */
    private interface TextParser {
        String parse(String text) throws Exception;
    }

    /**
     * 拿 LRC 原文。和 LX Music 一样：歌词是播放器调平台接口取的，
     * 音源脚本只管播放地址。
     */
    public static void lyric(String platform, final String songId, final LyricCallback callback) {
        lyric(platform, songId, "", "", callback);
    }

    /**
     * 带歌名/歌手的版本：酷狗和咪咕的歌词接口不吃 songId，只能靠歌名搜。
     */
    public static void lyric(String platform, final String songId, String title, String artist,
                             final LyricCallback callback) {
        if (TextUtils.isEmpty(platform) || callback == null) return;
        if (KG.equals(platform)) {
            if (TextUtils.isEmpty(title)) {
                MAIN.post(() -> callback.onError("没有找到歌词"));
                return;
            }
            kgLyricByKeyword(title, artist, callback);
            return;
        }
        if (TextUtils.isEmpty(songId)) {
            MAIN.post(() -> callback.onError("没有找到歌词"));
            return;
        }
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
        } else if (MG.equals(platform)) {
            // 咪咕没有按 id 查歌词的公开接口，歌词 URL 只挂在搜索结果里，
            // 所以拿歌名搜一次，再从结果里按 id 找回这一条。
            mgLyricById(title, artist, songId, callback);
        } else {
            MAIN.post(() -> {
                if (callback != null) callback.onError("该平台暂不支持歌词");
            });
        }
    }

    /**
     * 咪咕：按歌名搜一次（songId 就是搜索结果的 id），
     * 优先取 id 对上的那条，对不上就取同名同歌手的，再下载 lrcUrl 纯文本。
     */
    private static void mgLyricById(String title, String artist, final String songId,
                                    final LyricCallback callback) {
        String keyword = TextUtils.isEmpty(artist) ? title : title + " " + artist;
        if (TextUtils.isEmpty(keyword)) {
            MAIN.post(() -> {
                if (callback != null) callback.onError("没有找到歌词");
            });
            return;
        }
        mgSearchRaw(keyword, 10, new TextParser() {
            @Override
            public String parse(String text) {
                return text;
            }
        }, new LyricCallback() {
            @Override
            public void onResult(String text) {
                String byIdUrl = "";
                String byNameUrl = "";
                try {
                    JSONObject body = new JSONObject(text);
                    JSONObject result = body.optJSONObject("songResultData");
                    JSONArray array = result == null ? null : result.optJSONArray("resultList");
                    if (array != null) {
                        // resultList 里可能又套一层数组（搜索结果按分组返回），要摊平
                        List<JSONObject> items = new ArrayList<>();
                        for (int i = 0; i < array.length(); i++) {
                            Object value = array.opt(i);
                            if (value instanceof JSONArray) {
                                JSONArray group = (JSONArray) value;
                                for (int j = 0; j < group.length(); j++) {
                                    JSONObject item = group.optJSONObject(j);
                                    if (item != null) items.add(item);
                                }
                            } else if (value instanceof JSONObject) {
                                items.add((JSONObject) value);
                            }
                        }
                        for (JSONObject item : items) {
                            String url = item.optString("lrcUrl");
                            if (TextUtils.isEmpty(url)) url = item.optString("lyricUrl");
                            if (TextUtils.isEmpty(url)) continue;
                            if (!TextUtils.isEmpty(songId) && (songId.equals(item.optString("id"))
                                    || songId.equals(item.optString("songId")))) {
                                byIdUrl = url;
                                break;
                            }
                            if (TextUtils.isEmpty(byNameUrl)
                                    && similarSong(item.optString("name"), title)) {
                                byNameUrl = url;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
                String lrcUrl = TextUtils.isEmpty(byIdUrl) ? byNameUrl : byIdUrl;
                if (TextUtils.isEmpty(lrcUrl)) {                    if (callback != null) callback.onError("没有找到歌词");
                    return;
                }
                getLyric(lrcUrl, "https://app.c.nf.migu.cn/", new TextParser() {
                    @Override
                    public String parse(String body) {
                        return body;
                    }
                }, callback);
            }

            @Override
            public void onError(String message) {
                if (callback != null) callback.onError(message);
            }
        });
    }

    /** 咪咕 v3 搜索的裸请求：带签名头，结果原样交给 parser */
    private static void mgSearchRaw(final String keyword, int pageSize,
                                    final TextParser parser, final LyricCallback callback) {
        String time = String.valueOf(System.currentTimeMillis());
        String sign = md5(keyword + "6cdc72a439cef99a3418d2a78aa28c73"
                + "yyapp2d16148780a1dcc7408e06336b98cfd50"
                + "963B7AA0D21511ED807EE5846EC87D20" + time);
        Map<String, String> headers = new HashMap<>();
        headers.put("uiVersion", "A_music_3.6.1");
        headers.put("deviceId", "963B7AA0D21511ED807EE5846EC87D20");
        headers.put("timestamp", time);
        headers.put("sign", sign);
        headers.put("channel", "0146921");
        headers.put("User-Agent", UA);
        getLyric("https://jadeite.migu.cn/music_search/v3/search/searchAll?isCorrect=0&isCopyright=1"
                        + "&searchSwitch=%7B%22song%22%3A1%2C%22album%22%3A0%2C%22singer%22%3A0"
                        + "%2C%22tagSong%22%3A1%2C%22mvSong%22%3A0%2C%22bestShow%22%3A1"
                        + "%2C%22songlist%22%3A0%2C%22lyricSong%22%3A0%7D"
                        + "&pageSize=" + Math.max(1, pageSize) + "&text=" + encode(keyword)
                        + "&pageNo=1&sort=0&sid=USS",
                null, headers, parser, callback);
    }

    /**
     * 跨平台歌词：当前平台没歌词时，按「歌名 歌手」到其它平台搜一遍，
     * 命中同名同歌手（歌手任一方包含即可）就取那家的歌词。
     * 逐平台串行尝试，找到就停，找不到再报错。
     */
    public static void lyricFallback(final String title, final String artist,
                                     final List<String> platforms, final String skipPlatform,
                                     final LyricCallback callback) {
        if (callback == null) return;
        final List<String> order = new ArrayList<>();
        if (platforms != null) {
            for (String platform : platforms) {
                if (TextUtils.equals(platform, skipPlatform)) continue;
                if (!order.contains(platform)) order.add(platform);
            }
        }
        if (order.isEmpty()) {
            MAIN.post(() -> callback.onError("没有找到歌词"));
            return;
        }
        tryLyricNext(title, artist, order, 0, callback);
    }

    private static void tryLyricNext(final String title, final String artist,
                                     final List<String> order, final int index,
                                     final LyricCallback callback) {
        if (index >= order.size()) {
            MAIN.post(() -> callback.onError("没有找到歌词"));
            return;
        }
        final String platform = order.get(index);
        String keyword = TextUtils.isEmpty(artist) ? title : title + " " + artist;
        search(platform, keyword, 1, new SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                MusicTrack hit = pickSameSong(songs, title, artist);
                if (hit == null) {
                    tryLyricNext(title, artist, order, index + 1, callback);
                    return;
                }
                lyric(platform, hit.id, title, artist, new LyricCallback() {
                    @Override
                    public void onResult(String lrc) {
                        callback.onResult(lrc);
                    }

                    @Override
                    public void onError(String message) {
                        tryLyricNext(title, artist, order, index + 1, callback);
                    }
                });
            }

            @Override
            public void onError(String message) {
                tryLyricNext(title, artist, order, index + 1, callback);
            }
        });
    }

    /** 酷狗歌词：先 krcs 搜候选，再按 accesskey 下载 lrc 文本 */
    private static void kgLyricByKeyword(final String title, final String artist,
                                         final LyricCallback callback) {
        String keyword = TextUtils.isEmpty(artist) ? title : title + " " + artist;
        getLyric("https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword="
                        + encode(keyword) + "&duration=&hash=",
                null, new TextParser() {
                    @Override
                    public String parse(String text) {
                        return text;
                    }
                }, new LyricCallback() {
                    @Override
                    public void onResult(String text) {
                        String id = "";
                        String accessKey = "";
                        String looseId = "";
                        String looseKey = "";
                        try {
                            JSONArray candidates = new JSONObject(text).optJSONArray("candidates");
                            if (candidates != null) {
                                for (int i = 0; i < candidates.length(); i++) {
                                    JSONObject item = candidates.optJSONObject(i);
                                    if (item == null) continue;
                                    if (!similarSong(item.optString("song"), title)) continue;
                                    String singer = item.optString("singer");
                                    boolean artistMatch = TextUtils.isEmpty(artist)
                                            || TextUtils.isEmpty(singer)
                                            || singer.contains(artist) || artist.contains(singer);
                                    if (artistMatch) {
                                        id = item.optString("id");
                                        accessKey = item.optString("accesskey");
                                        break;
                                    }
                                    // 歌手对不上先记着，后面没有更好的再用
                                    if (TextUtils.isEmpty(looseId)) {
                                        looseId = item.optString("id");
                                        looseKey = item.optString("accesskey");
                                    }
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        if (TextUtils.isEmpty(id)) {
                            id = looseId;
                            accessKey = looseKey;
                        }
                        if (TextUtils.isEmpty(id) || TextUtils.isEmpty(accessKey)) {
                            if (callback != null) callback.onError("没有找到歌词");
                            return;
                        }
                        kgDownloadLyric(id, accessKey, callback);
                    }

                    @Override
                    public void onError(String message) {
                        if (callback != null) callback.onError(message);
                    }
                });
    }

    private static void kgDownloadLyric(String id, String accessKey, final LyricCallback callback) {
        getLyric("https://krcs.kugou.com/download?ver=1&client=mobi&id=" + encode(id)
                        + "&accesskey=" + encode(accessKey) + "&fmt=lrc&charset=utf8",
                null, new TextParser() {
                    @Override
                    public String parse(String text) {
                        try {
                            String content = new JSONObject(text).optString("content");
                            if (TextUtils.isEmpty(content)) return "";
                            return new String(Base64.decode(content, Base64.DEFAULT), "UTF-8");
                        } catch (Throwable ignored) {
                            return "";
                        }
                    }
                }, callback);
    }

    /** 在搜索结果里挑同名（或高度相似）且歌手对得上的那首 */
    public static MusicTrack pickSameSong(List<MusicTrack> songs, String title, String artist) {
        if (songs == null || songs.isEmpty()) return null;
        MusicTrack loose = null;
        for (MusicTrack song : songs) {
            if (!similarSong(song.title, title)) continue;
            if (TextUtils.isEmpty(artist) || TextUtils.isEmpty(song.artist)) {
                if (loose == null) loose = song;
                continue;
            }
            if (song.artist.contains(artist) || artist.contains(song.artist)) return song;
            if (loose == null) loose = song;
        }
        return loose;
    }

    /** 去掉括号内容与空白后做包含比较，避免「晴天 (Live)」这类对不上 */
    private static boolean similarSong(String a, String b) {
        if (TextUtils.isEmpty(a) || TextUtils.isEmpty(b)) return false;
        String left = normalizeSongName(a);
        String right = normalizeSongName(b);
        if (TextUtils.isEmpty(left) || TextUtils.isEmpty(right)) return false;
        return left.contains(right) || right.contains(left);
    }

    private static String normalizeSongName(String name) {
        if (name == null) return "";
        String value = name.replaceAll("[\\(（\\[【].*?[\\)）\\]】]", "");
        value = value.replaceAll("[\\s\\-_/·.]+", "");
        return value.toLowerCase(Locale.ROOT);
    }

    private static void getLyric(String url, String referer, final TextParser parser,
                                 final LyricCallback callback) {
        getLyric(url, referer, null, parser, callback);
    }

    private interface RawCallback {
        void onResult(String body);

        void onError(String message);
    }

    /** 只要原始响应体的请求，给需要自己解析多段内容的接口用 */
    private static void getRaw(String url, String referer, Map<String, String> headers,
                               final RawCallback callback) {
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
            MAIN.post(() -> {
                if (callback != null) callback.onError(th.getMessage());
            });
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
                        MAIN.post(() -> {
                            if (callback != null) callback.onError(error);
                        });
                        return;
                    }
                    final String body = closeable.body().string();
                    MAIN.post(() -> {
                        if (callback != null) callback.onResult(body);
                    });
                } catch (Throwable th) {
                    final String message = th.getMessage();
                    MAIN.post(() -> {
                        if (callback != null) callback.onError(message);
                    });
                }
            }
        });
    }

    private static void getLyric(String url, String referer, Map<String, String> headers,
                                 final TextParser parser, final LyricCallback callback) {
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

    /**
     * 拿「行级 + 逐字」两种歌词。
     * 目前只有网易云公开接口会给逐字（yrc），其它平台只能拿行级 LRC，
     * 上层会按行时长和字数补一份逐字时间，保证逐字效果对每首歌都能开。
     */
    public static void lyricRich(String platform, String songId, String title, String artist,
                                 final LyricRichCallback callback) {
        if (callback == null) return;
        if (WY.equals(platform) && !TextUtils.isEmpty(songId)) {
            getRaw("https://music.163.com/api/song/lyric?id=" + encode(songId)
                            + "&lv=-1&kv=-1&tv=-1&yv=-1",
                    "https://music.163.com/", null, new RawCallback() {
                        @Override
                        public void onResult(String body) {
                            String lrc = "";
                            String yrc = "";
                            try {
                                JSONObject root = new JSONObject(body);
                                JSONObject lrcObj = root.optJSONObject("lrc");
                                if (lrcObj != null) lrc = lrcObj.optString("lyric");
                                JSONObject yrcObj = root.optJSONObject("yrc");
                                if (yrcObj != null) yrc = yrcObj.optString("lyric");
                            } catch (Throwable ignored) {
                            }
                            if (TextUtils.isEmpty(lrc) && TextUtils.isEmpty(yrc)) {
                                callback.onError("没有找到歌词");
                                return;
                            }
                            if (TextUtils.isEmpty(lrc)) lrc = yrc;
                            callback.onResult(new LyricResult(lrc, yrc));
                        }

                        @Override
                        public void onError(String message) {
                            callback.onError(message);
                        }
                    });
            return;
        }
        lyric(platform, songId, title, artist, new LyricCallback() {
            @Override
            public void onResult(String lrc) {
                callback.onResult(new LyricResult(lrc, ""));
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    /**
     * 跨平台找歌词（含逐字）：按歌名 + 歌手逐平台搜索，匹配到同款再取歌词。
     * 找到哪家就用哪家的，找不到再报错。
     */
    /** 每个平台的尝试结果，供上层做音源健康度统计 */
    public interface LyricAttemptListener {
        void onAttempt(String platform, boolean success, String message);
    }

    public static void lyricRichFallback(final String title, final String artist,
                                         final List<String> platforms, final String skipPlatform,
                                         final LyricRichCallback callback) {
        lyricRichFallback(title, artist, platforms, skipPlatform, callback, null);
    }

    public static void lyricRichFallback(final String title, final String artist,
                                         final List<String> platforms, final String skipPlatform,
                                         final LyricRichCallback callback,
                                         final LyricAttemptListener listener) {
        if (callback == null) return;
        final List<String> order = new ArrayList<>();
        if (platforms != null) {
            for (String platform : platforms) {
                if (TextUtils.equals(platform, skipPlatform)) continue;
                if (!order.contains(platform)) order.add(platform);
            }
        }
        if (order.isEmpty()) {
            MAIN.post(() -> callback.onError("没有找到歌词"));
            return;
        }
        tryRichNext(title, artist, order, 0, callback, listener);
    }

    private static void tryRichNext(final String title, final String artist,
                                    final List<String> order, final int index,
                                    final LyricRichCallback callback,
                                    final LyricAttemptListener listener) {
        if (index >= order.size()) {
            MAIN.post(() -> callback.onError("没有找到歌词"));
            return;
        }
        final String platform = order.get(index);
        String keyword = TextUtils.isEmpty(artist) ? title : title + " " + artist;
        search(platform, keyword, 1, new SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                MusicTrack hit = pickSameSong(songs, title, artist);
                if (hit == null) {
                    if (listener != null) listener.onAttempt(platform, false, "没有找到同款歌曲");
                    tryRichNext(title, artist, order, index + 1, callback, listener);
                    return;
                }
                lyricRich(platform, hit.id, title, artist, new LyricRichCallback() {
                    @Override
                    public void onResult(LyricResult result) {
                        if (listener != null) listener.onAttempt(platform, true, null);
                        callback.onResult(result);
                    }

                    @Override
                    public void onError(String message) {
                        if (listener != null) listener.onAttempt(platform, false, message);
                        tryRichNext(title, artist, order, index + 1, callback, listener);
                    }
                });
            }

            @Override
            public void onError(String message) {
                if (listener != null) listener.onAttempt(platform, false, message);
                tryRichNext(title, artist, order, index + 1, callback, listener);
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
                            return parseKw(parseJsonLoose(text), "musiclist");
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
        playlists(platform, 1, 36, callback);
    }

    /**
     * 拉某一平台的歌单。
     *
     * @param page 页码，从 1 开始（部分平台用 offset，这里统一换算）
     * @param size 本页期望条数
     */
    public static void playlists(String platform, int page, int size,
                                 final PlaylistCallback callback) {
        if (callback == null) return;
        final int safePage = Math.max(1, page);
        final int safeSize = Math.max(1, size);
        if (KG.equals(platform)) {
            getJson("http://www2.kugou.kugou.com/yueku/v9/special/getSpecial?is_ajax=1&cdn=cdn&t=5&c=&p="
                            + safePage,
                    null, text -> {
                        List<MusicPlaylist> out = new ArrayList<>();
                        JSONArray array = new JSONObject(text).optJSONArray("special_db");
                        if (array == null) return out;
                        for (int i = 0; i < array.length(); i++) {
                            JSONObject item = array.optJSONObject(i);
                            if (item == null) continue;
                            String id = item.optString("specialid");
                            if (TextUtils.isEmpty(id)) continue;
                            String cover = item.optString("imgurl");
                            if (TextUtils.isEmpty(cover)) cover = item.optString("img");
                            cover = cover.replace("{size}", "500").replace("/240/", "/500/");
                            out.add(new MusicPlaylist(KG, id, item.optString("specialname"), cover,
                                    item.optString("nickname"), item.optInt("songcount"), 0));
                        }
                        return out;
                    }, callback);
        } else if (KW.equals(platform)) {
            getJson("http://wapi.kuwo.cn/api/pc/classify/playlist/getRcmPlayList?loginUid=0&loginSid=0"
                            + "&appUid=76039576&&pn=" + safePage + "&rn=" + safeSize + "&order=hot",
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
                feedReq.put("From", (safePage - 1) * safeSize);
                feedReq.put("Size", safeSize);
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
                            + "&order=hot&limit=" + safeSize
                            + "&offset=" + (safePage - 1) * safeSize,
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
                            + "?templateVersion=2&pageNo=" + safePage,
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
        playlistsAll(platforms, 1, callback);
    }

    /**
     * 并发取所有平台歌单，每个平台拉 {@code pages} 页后按平台去重合并。
     * 「全部歌单」页用它，比首页那一页能多拿好几倍。
     */
    public static void playlistsAll(final List<String> platforms, final int pages,
                                    final PlaylistAllCallback callback) {
        if (platforms == null || platforms.isEmpty()) {
            if (callback != null) callback.onResult(new ArrayList<>());
            return;
        }
        final int safePages = Math.max(1, pages);
        final List<MusicPlaylist> all = new ArrayList<>();
        final AtomicInteger remain = new AtomicInteger(platforms.size());
        for (String platform : platforms) {
            fetchPlaylistPages(platform, 1, safePages, new ArrayList<>(), new PlaylistCallback() {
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

    /** 逐页拉一个平台的歌单，拉不满一页或到页数上限就停 */
    private static void fetchPlaylistPages(final String platform, final int page, final int maxPages,
                                           final List<MusicPlaylist> acc,
                                           final PlaylistCallback callback) {
        playlists(platform, page, 36, new PlaylistCallback() {
            @Override
            public void onResult(List<MusicPlaylist> list) {
                int before = acc.size();
                if (list != null) {
                    for (MusicPlaylist playlist : list) {
                        boolean dup = false;
                        for (MusicPlaylist exists : acc) {
                            if (TextUtils.equals(exists.id, playlist.id)) {
                                dup = true;
                                break;
                            }
                        }
                        if (!dup) acc.add(playlist);
                    }
                }
                boolean gotSomething = list != null && !list.isEmpty();
                boolean grew = acc.size() > before;
                // 没有新数据说明这个平台翻到底了，别再空转
                if (page < maxPages && gotSomething && grew) {
                    fetchPlaylistPages(platform, page + 1, maxPages, acc, callback);
                } else {
                    callback.onResult(acc);
                }
            }

            @Override
            public void onError(String message) {
                if (acc.isEmpty()) callback.onError(message);
                else callback.onResult(acc);
            }
        });
    }

    /** 歌单详情：最多取 30 首，避免一次渲染太多封面 */
    public static void playlistSongs(MusicPlaylist playlist, SongCallback callback) {
        if (playlist == null || callback == null) return;
        final String id = playlist.id;
        if (KG.equals(playlist.platform)) {
            get("http://mobilecdn.kugou.com/api/v3/special/song?specialid=" + id
                            + "&page=1&pagesize=1000",
                    null, text -> parseKg(new JSONObject(text).optJSONObject("data"), "info"),
                    callback);
        } else if (KW.equals(playlist.platform)) {
            get("http://nplserver.kuwo.cn/pl.svc?op=getlistinfo&pid=" + id
                            + "&pn=0&rn=1000&encode=utf8&keyset=pl2012&identity=kuwo&pcmp4=1"
                            + "&vipver=MUSIC_9.0.5.0_W1&newver=1",
                    null, text -> {
                        // 这个接口是标准 JSON，不能再无脑替换单引号：
                        // 歌名里带撇号（Let's Go）时会被换坏，整张歌单直接解析失败
                        return parseKw(parseJsonLoose(text), "musiclist");
                    }, callback);
        } else if (TX.equals(playlist.platform)) {
            get("https://c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg?type=1&json=1"
                            + "&utf8=1&onlysong=0&new_format=1&disstid=" + id
                            + "&loginUin=0&hostUin=0&format=json&inCharset=utf8&outCharset=utf-8"
                            + "&notice=0&platform=yqq.json&needNewCode=0",
                    "https://y.qq.com/", text -> {
                        JSONArray cdlist = new JSONObject(text).optJSONArray("cdlist");
                        JSONObject cd = cdlist == null ? null : cdlist.optJSONObject(0);
                        return parseTxCdSongs(cd == null ? null : cd.optJSONArray("songlist"));
                    }, callback);
        } else if (WY.equals(playlist.platform)) {
            // 匿名调 api/playlist/detail 只给前 10 首，得走 v6 拿 trackIds 再批量补
            wyPlaylistSongs(id, callback);
        } else if (MG.equals(playlist.platform)) {
            // 咪咕每页最多给 50 首，按 totalCount 翻页取全
            playlistSongsMg(id, 1, new ArrayList<MusicTrack>(), callback);
        } else {
            postError(callback, "暂不支持该平台的歌单详情");
        }
    }

    /**
     * 网易云歌单详情。
     *
     * <p>匿名状态下 {@code api/playlist/detail} 只返回前 10 首，整张歌单看起来就是空的。
     * 改成 LX 的做法：{@code api/v6/playlist/detail} 拿完整的 trackIds，
     * 再用 {@code api/song/detail} 按 50 个一批把歌曲信息补齐。</p>
     */
    private static void wyPlaylistSongs(final String id, final SongCallback callback) {
        getRaw("https://music.163.com/api/v6/playlist/detail?id=" + id + "&n=1000",
                "https://music.163.com/", null, new RawCallback() {
                    @Override
                    public void onResult(String body) {
                        List<MusicTrack> head = new ArrayList<>();
                        List<String> ids = new ArrayList<>();
                        try {
                            JSONObject playlist = new JSONObject(body).optJSONObject("playlist");
                            if (playlist != null) {
                                head.addAll(parseWy(playlist.optJSONArray("tracks")));
                                JSONArray trackIds = playlist.optJSONArray("trackIds");
                                if (trackIds != null) {
                                    for (int i = 0; i < trackIds.length(); i++) {
                                        JSONObject item = trackIds.optJSONObject(i);
                                        String trackId = item == null ? "" : item.optString("id");
                                        if (!TextUtils.isEmpty(trackId)) ids.add(trackId);
                                    }
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        // trackIds 都拿不到（或本来就不超过 10 首）就直接用首屏那批
                        if (ids.isEmpty() || ids.size() <= head.size()) {
                            postResult(callback, head);
                            return;
                        }
                        fetchWySongs(ids, 0, new ArrayList<MusicTrack>(), callback);
                    }

                    @Override
                    public void onError(String message) {
                        postError(callback, message);
                    }
                });
    }

    /** 网易云 song/detail 一次别带太多 id，50 个一批顺着拉 */
    private static void fetchWySongs(final List<String> ids, final int from,
                                     final List<MusicTrack> acc, final SongCallback callback) {
        if (from >= ids.size()) {
            postResult(callback, acc);
            return;
        }
        int end = Math.min(from + WY_SONG_BATCH, ids.size());
        StringBuilder json = new StringBuilder("[");
        for (int i = from; i < end; i++) {
            if (i > from) json.append(',');
            json.append('"').append(ids.get(i)).append('"');
        }
        json.append(']');
        getRaw("https://music.163.com/api/song/detail?ids=" + encode(json.toString()),
                "https://music.163.com/", null, new RawCallback() {
                    @Override
                    public void onResult(String body) {
                        try {
                            JSONArray songs = new JSONObject(body).optJSONArray("songs");
                            for (MusicTrack track : parseWy(songs)) {
                                if (!containsTrack(acc, track)) acc.add(track);
                            }
                        } catch (Throwable ignored) {
                        }
                        fetchWySongs(ids, from + WY_SONG_BATCH, acc, callback);
                    }

                    @Override
                    public void onError(String message) {
                        // 某一批失败就先把已经拿到的交出去，别让整页空着
                        postResult(callback, acc);
                    }
                });
    }

    private static void playlistSongsMg(final String id, final int page,
                                        final List<MusicTrack> acc, final SongCallback callback) {
        final int[] totalHolder = new int[1];
        get("https://app.c.nf.migu.cn/MIGUM3.0/resource/playlist/song/v2.0?pageNo=" + page
                        + "&pageSize=50&playlistId=" + id,
                "https://app.c.nf.migu.cn/", text -> {
                    JSONObject body = new JSONObject(text);
                    if (!"000000".equals(body.optString("code"))) return new ArrayList<>();
                    JSONObject data = body.optJSONObject("data");
                    if (data != null) totalHolder[0] = data.optInt("totalCount");
                    return parseMgSongs(data == null ? null : data.optJSONArray("songList"));
                }, new SongCallback() {
                    @Override
                    public void onResult(List<MusicTrack> songs) {
                        if (songs != null) {
                            for (MusicTrack song : songs) {
                                if (!containsTrack(acc, song)) acc.add(song);
                            }
                        }
                        if (!songs.isEmpty() && acc.size() < totalHolder[0] && page < 20) {
                            playlistSongsMg(id, page + 1, acc, callback);
                        } else {
                            callback.onResult(acc);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (acc.isEmpty()) callback.onError(message);
                        else callback.onResult(acc);
                    }
                });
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

    /**
     * 酷我的接口有两种返回：搜索 / 榜单是单引号的伪 JSON，歌单详情是标准 JSON。
     *
     * <p>先按标准 JSON 解，解不开再把单引号换成双引号重试。不能一上来就替换 ——
     * 歌名里带撇号（{@code Let's Go}）时替换会把字符串截断，整份数据解析失败，
     * 表现就是「歌单加载为空」。</p>
     */
    private static JSONObject parseJsonLoose(String text) throws Exception {
        try {
            return new JSONObject(text);
        } catch (Throwable ignored) {
            return new JSONObject(text.replace('\'', '"'));
        }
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
                // 搜索 / 榜单接口的文本里带 &nbsp; 这类实体，直接显示会多出一串字符
                title = unescapeKw(title);
                singer = unescapeKw(singer);
                album = unescapeKw(album);
                String cover = item.optString("web_albumpic_short");
                if (TextUtils.isEmpty(cover)) cover = item.optString("PICPATH");
                // 歌单详情（pl.svc）的封面字段叫 albumpic / musicPic
                if (TextUtils.isEmpty(cover)) cover = item.optString("albumpic");
                if (TextUtils.isEmpty(cover)) cover = item.optString("musicPic");
                // 搜索/榜单的 web_albumpic_short 是相对路径（如 120/s4s15/47/939624580.jpg），补上域名前缀，
                // 否则 Glide 会当成本地文件路径加载报 ENOENT
                if (!TextUtils.isEmpty(cover) && !cover.startsWith("http://") && !cover.startsWith("https://")) {
                    if (cover.startsWith("/")) cover = cover.substring(1);
                    cover = "http://img1.kuwo.cn/star/albumcover/" + cover;
                }
                out.add(MusicTrack.platform(id, title, singer, album, KW).withCover(cover));
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static String unescapeKw(String text) {
        if (TextUtils.isEmpty(text)) return "";
        return text.replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&apos;", "'")
                .replace("&lt;", "<").replace("&gt;", ">");
    }

    private static List<MusicTrack> parseTx(JSONObject song, String key) {
        if (song == null) return new ArrayList<>();
        return parseTxArray(song.optJSONArray(key));
    }

    /**
     * QQ 音乐歌单详情（{@code fcg_ucc_getcdinfo_byids_cp}）的歌曲字段和搜索接口不一样：
     * 这里是 {@code mid / name / singer[].name / album.mid}，搜索那边是
     * {@code songmid / songname / albummid}。两套都兼容一下，不然整张歌单会被解析成空。
     */
    private static List<MusicTrack> parseTxCdSongs(JSONArray array) {
        List<MusicTrack> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                String mid = item.optString("songmid");
                if (TextUtils.isEmpty(mid)) mid = item.optString("mid");
                if (TextUtils.isEmpty(mid)) continue;
                String title = item.optString("songname");
                if (TextUtils.isEmpty(title)) title = item.optString("name");
                if (TextUtils.isEmpty(title)) title = item.optString("title");
                JSONObject album = item.optJSONObject("album");
                String albumName = item.optString("albumname");
                if (TextUtils.isEmpty(albumName) && album != null) albumName = album.optString("name");
                String albumMid = item.optString("albummid");
                if (TextUtils.isEmpty(albumMid) && album != null) albumMid = album.optString("mid");
                out.add(MusicTrack.platform(mid, title, txSingers(item.optJSONArray("singer")),
                        albumName, TX).withCover(txCover(albumMid)));
            } catch (Throwable ignored) {
            }
        }
        return out;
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
