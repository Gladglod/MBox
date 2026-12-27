package com.github.tvbox.osc.music.qr;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import com.github.tvbox.osc.music.MusicTrack;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 二维码只传 (平台, id)，导入后后台尽力补全歌名/歌手/专辑/封面。
 * 目前接入实测稳定的：网易云 api/song/detail（50/批）、QQ get_song_detail_yqq（单条，受控并发）、
 * 酷狗 m.kugou.com/app/i/getSongInfo.php（单条，按 hash 查 songName/singerName/album_img）。
 * 其它平台接口鉴权/签名限制较多，不猜测拼装，保留占位 id 标题（不影响按 ID 解析播放）。
 * 结果回调在主线程，只包含成功查到的条目；调用方负责合并回最新存储（避免覆盖用户中途的改动）。
 */
public final class MusicQrTrackHydrator {
    public interface Callback {
        /** resolvedByKey 的 key 为 {@link #keyOf(String, String)}，在主线程回调 */
        void onComplete(Map<String, MusicTrack> resolvedByKey);
    }

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/120.0.0.0 Mobile Safari/537.36";
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private MusicQrTrackHydrator() {
    }

    public static String keyOf(String source, String id) {
        return (source == null ? "" : source) + "\n" + (id == null ? "" : id);
    }

    /** 判断该曲目是否还是二维码导入后的占位标题 */
    public static boolean needsMetadata(MusicTrack track) {
        if (track == null || track.id == null || track.id.isEmpty()) return false;
        return TextUtils.isEmpty(track.title) || track.title.equals(track.id);
    }

    public static void hydrateAsync(List<MusicTrack> tracks, final Callback callback) {
        if (callback == null) return;
        if (tracks == null || tracks.isEmpty()) {
            callback.onComplete(new HashMap<String, MusicTrack>());
            return;
        }
        // 过滤出待补全的平台曲目副本，避免跨线程持有调用方列表引用
        final List<MusicTrack> targets = new ArrayList<>();
        for (MusicTrack t : tracks) {
            if (needsMetadata(t) && isSupportedSource(t.source)) {
                targets.add(t);
            }
        }
        if (targets.isEmpty()) {
            callback.onComplete(new HashMap<String, MusicTrack>());
            return;
        }

        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                Map<String, MusicTrack> resolved = runFetch(targets);
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        callback.onComplete(resolved);
                    }
                });
            }
        }, "music-qr-hydrate");
        worker.setDaemon(true);
        worker.start();
    }

    /** 当前支持后台补全元数据的平台（网易云 / QQ / 酷狗） */
    public static boolean isSupportedSource(String source) {
        return "wy".equals(source) || "tx".equals(source) || "kg".equals(source);
    }

    private static Map<String, MusicTrack> runFetch(List<MusicTrack> targets) {
        final Map<String, MusicTrack> resolved = new HashMap<>();
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Callable<List<MusicTrack>>> tasks = new ArrayList<>();

        List<MusicTrack> wyList = new ArrayList<>();
        for (MusicTrack t : targets) {
            if ("wy".equals(t.source)) wyList.add(t);
        }
        for (int from = 0; from < wyList.size(); from += 50) {
            final List<MusicTrack> slice =
                    new ArrayList<>(wyList.subList(from, Math.min(from + 50, wyList.size())));
            tasks.add(new Callable<List<MusicTrack>>() {
                @Override
                public List<MusicTrack> call() throws Exception {
                    return fetchWyBatch(client, slice);
                }
            });
        }
        for (final MusicTrack t : targets) {
            if (!"tx".equals(t.source)) continue;
            tasks.add(new Callable<List<MusicTrack>>() {
                @Override
                public List<MusicTrack> call() throws Exception {
                    MusicTrack one = fetchTxOne(client, t.id);
                    List<MusicTrack> list = new ArrayList<>(1);
                    if (one != null) list.add(one);
                    return list;
                }
            });
        }
        for (final MusicTrack t : targets) {
            if (!"kg".equals(t.source)) continue;
            tasks.add(new Callable<List<MusicTrack>>() {
                @Override
                public List<MusicTrack> call() throws Exception {
                    MusicTrack one = fetchKgOne(client, t.id);
                    List<MusicTrack> list = new ArrayList<>(1);
                    if (one != null) list.add(one);
                    return list;
                }
            });
        }

        try {
            List<Future<List<MusicTrack>>> futures = pool.invokeAll(tasks, 45, TimeUnit.SECONDS);
            for (Future<List<MusicTrack>> f : futures) {
                try {
                    List<MusicTrack> list = f.get();
                    if (list == null) continue;
                    for (MusicTrack m : list) {
                        if (m != null && !TextUtils.isEmpty(m.title)) {
                            resolved.put(keyOf(m.source, m.id), m);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        } finally {
            pool.shutdownNow();
            client.dispatcher().cancelAll();
        }
        return resolved;
    }

    private static List<MusicTrack> fetchWyBatch(OkHttpClient client, List<MusicTrack> batch) throws Exception {
        StringBuilder json = new StringBuilder("[");
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < batch.size(); i++) {
            String id = batch.get(i).id;
            if (TextUtils.isEmpty(id)) continue;
            ids.add(id);
            if (json.length() > 1) json.append(',');
            json.append('"').append(id.replace("\"", "")).append('"');
        }
        json.append(']');
        if (ids.isEmpty()) return new ArrayList<>();

        String url = "https://music.163.com/api/song/detail?ids=" + URLEncoder.encode(json.toString(), "UTF-8");
        Request req = new Request.Builder().url(url)
                .header("User-Agent", UA)
                .header("Referer", "https://music.163.com/")
                .get().build();
        String text = execute(client, req);
        List<MusicTrack> out = new ArrayList<>();
        if (TextUtils.isEmpty(text)) return out;
        JSONObject root = new JSONObject(text);
        JSONArray songs = root.optJSONArray("songs");
        if (songs == null) return out;
        // 按 id 建索引再按请求顺序回填，保证 cover/名称对应原始请求 id
        Map<String, MusicTrack> byId = new HashMap<>();
        for (int i = 0; i < songs.length(); i++) {
            JSONObject item = songs.optJSONObject(i);
            if (item == null) continue;
            String id = item.optString("id");
            String name = item.optString("name");
            if (TextUtils.isEmpty(id) || TextUtils.isEmpty(name)) continue;
            JSONArray singers = item.optJSONArray("ar");
            if (singers == null) singers = item.optJSONArray("artists");
            String artist = joinNames(singers);
            JSONObject album = item.optJSONObject("al");
            if (album == null) album = item.optJSONObject("album");
            String albumName = album == null ? "" : album.optString("name");
            String cover = album == null ? "" : album.optString("picUrl");
            MusicTrack mt = MusicTrack.platform(id, name, artist, albumName, "wy").withCover(cover);
            byId.put(id, mt);
        }
        for (String id : ids) {
            MusicTrack mt = byId.get(id);
            if (mt != null) out.add(mt);
        }
        return out;
    }

    private static MusicTrack fetchTxOne(OkHttpClient client, String songmid) throws Exception {
        if (TextUtils.isEmpty(songmid)) return null;
        JSONObject param = new JSONObject();
        param.put("song_type", 0);
        param.put("song_mid", songmid);
        JSONObject inner = new JSONObject();
        inner.put("module", "music.pf_song_detail_svr");
        inner.put("method", "get_song_detail_yqq");
        inner.put("param", param);
        JSONObject body = new JSONObject();
        body.put("comm", new JSONObject());
        body.put("req", inner);

        Request req = new Request.Builder().url("https://u.y.qq.com/cgi-bin/musicu.fcg")
                .post(RequestBody.create(JSON, body.toString()))
                .header("User-Agent", UA)
                .header("Referer", "https://y.qq.com/")
                .build();
        String text = execute(client, req);
        if (TextUtils.isEmpty(text)) return null;
        JSONObject root = new JSONObject(text);
        JSONObject r = root.optJSONObject("req");
        if (r == null || r.optInt("code", -1) != 0) return null;
        JSONObject data = r.optJSONObject("data");
        JSONObject info = data == null ? null : data.optJSONObject("track_info");
        if (info == null) return null;
        String name = info.optString("name");
        if (TextUtils.isEmpty(name)) name = info.optString("title");
        if (TextUtils.isEmpty(name)) return null;
        String artist = joinNames(info.optJSONArray("singer"));
        JSONObject album = info.optJSONObject("album");
        String albumName = album == null ? "" : album.optString("name");
        String albumMid = album == null ? "" : album.optString("mid");
        String cover = TextUtils.isEmpty(albumMid) ? ""
                : "https://y.gtimg.cn/music/photo_new/T002R300x300M000" + albumMid + ".jpg";
        return MusicTrack.platform(songmid, name, artist, albumName, "tx").withCover(cover);
    }

    /**
     * 酷狗按 hash 查询歌曲详情（m.kugou.com 移动端 playInfo 接口，匿名可用）：
     * 返回 songName / singerName / fileName / album_img（{size} 占位替换为 240）。
     */
    private static MusicTrack fetchKgOne(OkHttpClient client, String hash) throws Exception {
        if (TextUtils.isEmpty(hash)) return null;
        String url = "http://m.kugou.com/app/i/getSongInfo.php?cmd=playInfo&hash="
                + URLEncoder.encode(hash, "UTF-8");
        Request req = new Request.Builder().url(url)
                .header("User-Agent", UA)
                .header("Referer", "http://m.kugou.com/")
                .get().build();
        String text = execute(client, req);
        if (TextUtils.isEmpty(text)) return null;
        JSONObject root = new JSONObject(text);
        String name = root.optString("songName");
        String fileName = root.optString("fileName");
        if (TextUtils.isEmpty(name) && !TextUtils.isEmpty(fileName)) {
            int sep = fileName.lastIndexOf(" - ");
            name = sep >= 0 && sep + 3 < fileName.length() ? fileName.substring(sep + 3).trim() : fileName.trim();
        }
        if (TextUtils.isEmpty(name)) return null;
        String artist = root.optString("singerName");
        if (TextUtils.isEmpty(artist)) artist = root.optString("author_name");
        if (TextUtils.isEmpty(artist)) artist = root.optString("choricSinger");
        String album = root.optString("album_name");
        String cover = root.optString("album_img");
        if (TextUtils.isEmpty(cover)) {
            JSONObject trans = root.optJSONObject("trans_param");
            if (trans != null) cover = trans.optString("union_cover");
        }
        if (!TextUtils.isEmpty(cover)) cover = cover.replace("{size}", "240");
        return MusicTrack.platform(hash.toLowerCase(), name, artist, album, "kg").withCover(cover);
    }

    private static String execute(OkHttpClient client, Request req) throws Exception {
        try (Response resp = client.newCall(req).execute()) {
            if (!resp.isSuccessful()) return null;
            ResponseBody body = resp.body();
            return body == null ? null : body.string();
        }
    }

    private static String joinNames(JSONArray array) {
        if (array == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o == null) continue;
            String n = o.optString("name");
            if (TextUtils.isEmpty(n)) continue;
            if (sb.length() > 0) sb.append('/');
            sb.append(n);
        }
        return sb.toString();
    }
}
