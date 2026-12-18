package com.github.tvbox.osc.videocache;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 智能预缓存管理器。
 * <p>
 * 默认策略：当前位置前方 30s、后方 10s；快进后优先目标位置之后的数据；快退后优先利用目标附近已有缓存
 * （读取链路本身缓存优先）并从目标位置向后预取；拖动进度条时通过 generation + 取消旧任务去抖；
 * 网络带宽不足时缩小预取范围；暂停时继续适量预取。HLS/DASH 通过解析清单按分片预取。
 */
public final class VideoPreloadManager {

    private final VideoCacheConfig config;
    private final BlockCacheStorage storage;
    private final BlockCacheDataSource blockDataSource;
    private final VideoCacheStats stats;
    private final PreloadSink.Factory sinkFactory;
    private final OkHttpClient client;
    private final ThreadPoolExecutor executor;
    private final Map<String, PreloadState> states = new HashMap<>();
    private final AtomicInteger activeTasks = new AtomicInteger();
    private final Object idleMonitor = new Object();
    private volatile boolean shutdown;

    public VideoPreloadManager(VideoCacheConfig config, BlockCacheStorage storage,
                               BlockCacheDataSource blockDataSource, VideoCacheStats stats,
                               PreloadSink.Factory sinkFactory) {
        this.config = config;
        this.storage = storage;
        this.blockDataSource = blockDataSource;
        this.stats = stats;
        this.sinkFactory = sinkFactory;
        this.client = blockDataSource.getClient();
        int threads = config.getPreloadThreads();
        this.executor = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS,
                new LinkedBlockingQueue<Runnable>(), new ThreadFactory() {
            private final AtomicInteger seq = new AtomicInteger();

            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "video-preload-" + seq.incrementAndGet());
                t.setDaemon(true);
                return t;
            }
        });
        this.executor.allowCoreThreadTimeOut(true);
    }

    /** 播放进度回调（由播放器约 1s 调用一次，内部限频、异步执行，不阻塞调用线程）。 */
    public void onPlaybackProgress(PlaybackBackend backend, String url, Map<String, String> headers,
                                   long positionMs, long durationMs, boolean playing) {
        if (!isEnabled(url, durationMs)) {
            return;
        }
        String key = VideoCacheKey.generate(url, headers);
        PreloadState state = getState(key);
        synchronized (state.lock) {
            long now = System.currentTimeMillis();
            if (now - state.lastScheduleAt < 1500 && Math.abs(positionMs - state.lastPositionMs) < 1500) {
                return;
            }
            state.lastScheduleAt = now;
            state.lastPositionMs = positionMs;
        }
        schedule(backend, key, url, headers, positionMs, durationMs,
                PreloadPlanner.Direction.NONE, !playing, false);
    }

    /** seek 回调：取消旧方向任务并优先预取目标位置之后的数据。 */
    public void onSeek(PlaybackBackend backend, String url, Map<String, String> headers,
                       long fromMs, long toMs, long durationMs, boolean playing) {
        if (!isEnabled(url, durationMs)) {
            return;
        }
        PreloadPlanner.Direction direction = toMs >= fromMs
                ? PreloadPlanner.Direction.FORWARD : PreloadPlanner.Direction.BACKWARD;
        String key = VideoCacheKey.generate(url, headers);
        PreloadState state = getState(key);
        synchronized (state.lock) {
            state.lastScheduleAt = System.currentTimeMillis();
            state.lastPositionMs = toMs;
        }
        schedule(backend, key, url, headers, toMs, durationMs, direction, !playing, true);
    }

    /** 暂停回调：根据网络与存储条件继续适量预取。 */
    public void onPause(PlaybackBackend backend, String url, Map<String, String> headers,
                        long positionMs, long durationMs) {
        if (!isEnabled(url, durationMs)) {
            return;
        }
        String key = VideoCacheKey.generate(url, headers);
        PreloadState state = getState(key);
        synchronized (state.lock) {
            state.lastScheduleAt = System.currentTimeMillis();
            state.lastPositionMs = positionMs;
        }
        schedule(backend, key, url, headers, positionMs, durationMs,
                PreloadPlanner.Direction.NONE, true, true);
    }

    /** 手动预缓存指定位置附近区间。 */
    public void preload(PlaybackBackend backend, String url, Map<String, String> headers,
                        long positionMs, long durationMs) {
        if (!isEnabled(url, durationMs)) {
            return;
        }
        String key = VideoCacheKey.generate(url, headers);
        schedule(backend, key, url, headers, positionMs, durationMs,
                PreloadPlanner.Direction.NONE, false, true);
    }

    private boolean isEnabled(String url, long durationMs) {
        return !shutdown && config.isPreloadEnabled() && VideoCacheManager.isCacheableUrl(url) && durationMs > 0;
    }

    private void schedule(final PlaybackBackend backend, final String key, final String url,
                          final Map<String, String> headers, final long positionMs, final long durationMs,
                          final PreloadPlanner.Direction direction, final boolean paused,
                          final boolean force) {
        final PreloadState state = getState(key);
        final int gen;
        synchronized (state.lock) {
            if (!force && state.planRunning) {
                return;
            }
            if (force) {
                gen = ++state.generation;
                for (PreloadTask task : state.tasks) {
                    task.cancel();
                }
                state.tasks.clear();
                state.coverage.clear();
                state.lastManifestPlanAt = 0;
            } else {
                gen = state.generation;
            }
            state.planRunning = true;
        }
        activeTasks.incrementAndGet();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    runPlan(backend, state, gen, key, url, headers, positionMs, durationMs,
                            direction, paused);
                } catch (Throwable th) {
                    CacheLog.w("preload plan failed key=" + key, th);
                } finally {
                    synchronized (state.lock) {
                        if (state.generation == gen) {
                            state.planRunning = false;
                        }
                    }
                    taskFinished();
                }
            }
        });
    }

    private void runPlan(PlaybackBackend backend, PreloadState state, int gen, String key,
                         String url, Map<String, String> headers, long positionMs, long durationMs,
                         PreloadPlanner.Direction direction, boolean paused) {
        if (!isCurrent(state, gen) || shutdown) {
            return;
        }
        // 存储空间不足时放弃预加载
        long usable = config.getCacheDir() == null ? -1 : config.getCacheDir().getUsableSpace();
        if (usable > 0 && usable < config.getMinFreeStorageBytes()) {
            return;
        }
        long speed = stats.getRecentNetworkSpeedBps();
        boolean slowNetwork = speed > 0 && speed < config.getSlowNetworkThresholdBps();
        boolean hls = isHlsUrl(url, headers);
        boolean dash = !hls && isDashUrl(url, headers);
        if (hls || dash) {
            long now = System.currentTimeMillis();
            synchronized (state.lock) {
                if (!isCurrent(state, gen)) {
                    return;
                }
                if (!state.coverage.isEmpty() && now - state.lastManifestPlanAt < 8000L) {
                    return;
                }
                state.lastManifestPlanAt = now;
            }
            if (hls) {
                planHls(backend, state, gen, url, headers, positionMs, durationMs, direction, paused, slowNetwork);
            } else {
                planDash(backend, state, gen, url, headers, positionMs, durationMs, direction, paused, slowNetwork);
            }
            return;
        }
        long totalLength;
        try {
            totalLength = blockDataSource.resolveTotalLength(url, headers, key);
        } catch (Throwable th) {
            CacheLog.w("preload metadata failed key=" + key, th);
            return;
        }
        if (totalLength <= 0 || !isCurrent(state, gen)) {
            return;
        }
        List<PreloadPlanner.ByteRange> ranges = PreloadPlanner.planProgressive(
                positionMs, durationMs, totalLength, 0L,
                config.getPreloadForwardMs(), config.getPreloadBackwardMs(),
                direction, paused, slowNetwork, config.getBlockSize());
        if (ranges.isEmpty()) {
            return;
        }
        PreloadSink sink = sinkFactory.create(backend, headers);
        if (sink == null) {
            return;
        }
        for (PreloadPlanner.ByteRange range : ranges) {
            if (!isCurrent(state, gen)) {
                return;
            }
            List<long[]> pieces = subtractCoverage(state, gen, url, range.start, range.end());
            for (long[] piece : pieces) {
                if (!isCurrent(state, gen)) {
                    return;
                }
                long start = piece[0];
                long length = piece[1];
                if (isRangeCached(backend, key, start, length)) {
                    continue;
                }
                PreloadTask task = new PreloadTask(url, headers, key, start, length);
                Coverage coverage = new Coverage(url, start, start + length, task);
                submitTask(state, gen, sink, task, coverage);
            }
        }
    }

    private void planHls(PlaybackBackend backend, PreloadState state, int gen, String url,
                         Map<String, String> headers, long positionMs, long durationMs,
                         PreloadPlanner.Direction direction, boolean paused, boolean slowNetwork) {
        String text = fetchText(url, headers);
        if (text == null) {
            return;
        }
        HlsManifestParser.MediaPlaylist playlist = HlsManifestParser.parse(url, text);
        if (playlist.master) {
            if (playlist.variantUrls.isEmpty()) {
                return;
            }
            String variantUrl = playlist.variantUrls.get(0);
            String variantText = fetchText(variantUrl, headers);
            if (variantText == null) {
                return;
            }
            playlist = HlsManifestParser.parse(variantUrl, variantText);
        }
        List<String> segments = HlsManifestParser.planSegments(playlist, positionMs,
                config.getPreloadForwardMs(), config.getPreloadBackwardMs(), direction, paused, slowNetwork);
        if (segments.isEmpty()) {
            return;
        }
        PreloadSink sink = sinkFactory.create(backend, headers);
        if (sink == null) {
            return;
        }
        int limit = 0;
        for (String segmentUrl : segments) {
            if (limit++ >= 24 || !isCurrent(state, gen)) {
                break;
            }
            if (isCovered(state, gen, segmentUrl)) {
                continue;
            }
            String segKey = VideoCacheKey.generate(segmentUrl, headers);
            if (isWholeUrlCached(backend, segKey)) {
                continue;
            }
            PreloadTask task = new PreloadTask(segmentUrl, headers, segKey, 0, -1);
            Coverage coverage = new Coverage(segmentUrl, 0, -1, task);
            submitTask(state, gen, sink, task, coverage);
        }
    }

    private void planDash(PlaybackBackend backend, PreloadState state, int gen, String url,
                          Map<String, String> headers, long positionMs, long durationMs,
                          PreloadPlanner.Direction direction, boolean paused, boolean slowNetwork) {
        String text = fetchText(url, headers);
        if (text == null) {
            return;
        }
        DashManifestParser.DashManifest manifest = DashManifestParser.parse(url, text);
        List<String> segments = DashManifestParser.planSegments(manifest, positionMs,
                config.getPreloadForwardMs(), config.getPreloadBackwardMs(), direction, paused, slowNetwork);
        if (segments.isEmpty()) {
            return;
        }
        PreloadSink sink = sinkFactory.create(backend, headers);
        if (sink == null) {
            return;
        }
        int limit = 0;
        for (String segmentUrl : segments) {
            if (limit++ >= 24 || !isCurrent(state, gen)) {
                break;
            }
            if (isCovered(state, gen, segmentUrl)) {
                continue;
            }
            String segKey = VideoCacheKey.generate(segmentUrl, headers);
            if (isWholeUrlCached(backend, segKey)) {
                continue;
            }
            PreloadTask task = new PreloadTask(segmentUrl, headers, segKey, 0, -1);
            Coverage coverage = new Coverage(segmentUrl, 0, -1, task);
            submitTask(state, gen, sink, task, coverage);
        }
    }

    private void submitTask(final PreloadState state, final int gen, final PreloadSink sink,
                            final PreloadTask task, final Coverage coverage) {
        synchronized (state.lock) {
            if (state.generation != gen) {
                return;
            }
            state.tasks.add(task);
            state.coverage.add(coverage);
        }
        activeTasks.incrementAndGet();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                boolean success = false;
                try {
                    if (!isCurrent(state, gen) || task.isCancelled()) {
                        return;
                    }
                    sink.preload(task);
                    success = !task.isCancelled();
                } catch (Throwable th) {
                    if (!task.isCancelled() && isCurrent(state, gen)) {
                        CacheLog.w("preload task failed key=" + task.cacheKey, th);
                    }
                } finally {
                    synchronized (state.lock) {
                        state.tasks.remove(task);
                        if (!success) {
                            state.coverage.remove(coverage);
                        }
                    }
                    taskFinished();
                }
            }
        });
    }

    private boolean isRangeCached(PlaybackBackend backend, String key, long start, long length) {
        if (backend == PlaybackBackend.IJK) {
            BlockCacheEntry entry = storage.getEntry(key);
            if (entry != null) {
                if (length < 0) {
                    return entry.isComplete();
                }
                return entry.cachedRatio(start, length) >= 0.999d;
            }
            return false;
        }
        // Exo 由 CacheWriter 自动跳过已缓存区间
        return false;
    }

    private boolean isWholeUrlCached(PlaybackBackend backend, String key) {
        if (backend == PlaybackBackend.IJK) {
            BlockCacheEntry entry = storage.getEntry(key);
            return entry != null && entry.isComplete();
        }
        return false;
    }

    private List<long[]> subtractCoverage(PreloadState state, int gen, String url, long start, long end) {
        List<long[]> pieces = new ArrayList<>();
        synchronized (state.lock) {
            if (state.generation != gen) {
                return pieces;
            }
            List<long[]> remaining = new ArrayList<>();
            remaining.add(new long[]{start, end});
            for (Coverage c : state.coverage) {
                if (!url.equals(c.url) || c.end < 0) {
                    continue;
                }
                List<long[]> next = new ArrayList<>();
                for (long[] seg : remaining) {
                    if (c.end <= seg[0] || c.start >= seg[1]) {
                        next.add(seg);
                        continue;
                    }
                    if (c.start > seg[0]) {
                        next.add(new long[]{seg[0], c.start});
                    }
                    if (c.end < seg[1]) {
                        next.add(new long[]{c.end, seg[1]});
                    }
                }
                remaining = next;
                if (remaining.isEmpty()) {
                    break;
                }
            }
            for (long[] seg : remaining) {
                pieces.add(new long[]{seg[0], seg[1] - seg[0]});
            }
        }
        return pieces;
    }

    private boolean isCovered(PreloadState state, int gen, String url) {
        synchronized (state.lock) {
            if (state.generation != gen) {
                return true;
            }
            for (Coverage c : state.coverage) {
                if (url.equals(c.url)) {
                    return true;
                }
            }
            return false;
        }
    }

    private boolean isCurrent(PreloadState state, int gen) {
        synchronized (state.lock) {
            return state.generation == gen && !shutdown;
        }
    }

    private PreloadState getState(String key) {
        synchronized (states) {
            PreloadState state = states.get(key);
            if (state == null) {
                state = new PreloadState();
                states.put(key, state);
            }
            return state;
        }
    }

    private String fetchText(String url, Map<String, String> headers) {
        Call call = null;
        Response response = null;
        try {
            Request.Builder rb = new Request.Builder()
                    .url(url)
                    .header("Accept-Encoding", "identity");
            BlockCacheDataSource.applyHeaders(rb, headers);
            call = client.newCall(rb.build());
            response = call.execute();
            if (response.code() != 200) {
                return null;
            }
            ResponseBody body = response.body();
            return body == null ? null : body.string();
        } catch (Throwable th) {
            CacheLog.w("preload manifest fetch failed url=" + VideoCacheKey.sanitizeUrl(url), th);
            return null;
        } finally {
            BlockCacheDataSource.closeQuietly(response);
        }
    }

    public void cancelAll() {
        synchronized (states) {
            for (PreloadState state : states.values()) {
                synchronized (state.lock) {
                    state.generation++;
                    for (PreloadTask task : state.tasks) {
                        task.cancel();
                    }
                    state.tasks.clear();
                    state.coverage.clear();
                    state.planRunning = false;
                }
            }
        }
    }

    /** 取消指定视频的预加载任务。 */
    public void cancel(String url, Map<String, String> headers) {
        String key = VideoCacheKey.generate(url, headers);
        PreloadState state;
        synchronized (states) {
            state = states.get(key);
        }
        if (state == null) {
            return;
        }
        synchronized (state.lock) {
            state.generation++;
            for (PreloadTask task : state.tasks) {
                task.cancel();
            }
            state.tasks.clear();
            state.coverage.clear();
            state.planRunning = false;
        }
    }

    /** 等待当前所有预加载任务结束（测试/诊断用）。 */
    public boolean awaitIdle(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        synchronized (idleMonitor) {
            while (activeTasks.get() > 0) {
                long remain = deadline - System.currentTimeMillis();
                if (remain <= 0) {
                    return false;
                }
                try {
                    idleMonitor.wait(Math.min(remain, 200));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
            return true;
        }
    }

    private void taskFinished() {
        if (activeTasks.decrementAndGet() <= 0) {
            synchronized (idleMonitor) {
                idleMonitor.notifyAll();
            }
        }
    }

    public void shutdown() {
        shutdown = true;
        cancelAll();
        executor.shutdownNow();
    }

    static boolean isHttpUrl(String url) {
        if (url == null) {
            return false;
        }
        String lower = url.toLowerCase(Locale.US);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    public static boolean isHlsUrl(String url, Map<String, String> headers) {
        String format = headerFormat(headers);
        if (format != null) {
            if (format.contains("mpegurl") || format.contains("m3u8") || format.equals("hls")) {
                return true;
            }
            if (format.equals("dash") || format.equals("mpd") || format.contains("dash+xml")) {
                return false;
            }
        }
        String lower = stripQuery(url).toLowerCase(Locale.US);
        return lower.contains(".m3u8") || lower.contains("type=hls") || lower.contains("format=hls");
    }

    public static boolean isDashUrl(String url, Map<String, String> headers) {
        String format = headerFormat(headers);
        if (format != null) {
            if (format.equals("dash") || format.equals("mpd") || format.contains("dash+xml")) {
                return true;
            }
        }
        String lower = stripQuery(url).toLowerCase(Locale.US);
        return lower.contains(".mpd") || lower.contains("type=dash") || lower.contains("type=mpd")
                || lower.contains("format=dash") || lower.contains("format=mpd");
    }

    private static String headerFormat(Map<String, String> headers) {
        if (headers == null) {
            return null;
        }
        String value = headers.get("TVBox-Format");
        if (value == null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                if (e.getKey() != null && e.getKey().equalsIgnoreCase("TVBox-Format")) {
                    value = e.getValue();
                    break;
                }
            }
        }
        if (value == null) {
            return null;
        }
        value = value.trim().toLowerCase(Locale.US);
        return value.isEmpty() ? null : value;
    }

    private static String stripQuery(String url) {
        if (url == null) {
            return "";
        }
        int q = url.indexOf('?');
        return q >= 0 ? url.substring(0, q) : url;
    }

    private static final class PreloadState {
        final Object lock = new Object();
        int generation;
        long lastScheduleAt;
        long lastPositionMs = Long.MIN_VALUE;
        long lastManifestPlanAt;
        boolean planRunning;
        final List<PreloadTask> tasks = new ArrayList<>();
        final List<Coverage> coverage = new ArrayList<>();
    }

    private static final class Coverage {
        final String url;
        final long start;
        final long end;
        final PreloadTask task;

        Coverage(String url, long start, long end, PreloadTask task) {
            this.url = url;
            this.start = start;
            this.end = end;
            this.task = task;
        }
    }
}
