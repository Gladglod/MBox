package com.github.tvbox.osc.videocache;

import android.content.Context;

import com.github.tvbox.osc.util.LOG;
import androidx.media3.common.C;
import androidx.media3.database.StandaloneDatabaseProvider;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.cache.Cache;
import androidx.media3.datasource.cache.CacheDataSource;
import androidx.media3.datasource.cache.CacheKeyFactory;
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor;
import androidx.media3.datasource.cache.SimpleCache;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

import xyz.doikki.videoplayer.exo.ExoMediaSourceHelper;

/**
 * 统一视频缓存入口（单例）。
 * <p>
 * - ExoPlayer：统一持有唯一的 SimpleCache（独立目录 exo/），注入 ExoMediaSourceHelper，避免同目录多实例；
 * - IjkPlayer：统一持有分块磁盘缓存（目录 ijk/）与本地代理 LocalVideoProxyServer；
 * - 提供预加载、LRU/过期清理、容量与命中率统计、状态查询、清理接口。
 * <p>
 * 说明：项目播放器已迁移至 AndroidX Media3 1.11.1（androidx.media3）。
 * ExoPlayer 侧使用 Media3 官方缓存组件：SimpleCache、CacheDataSource.Factory、
 * LeastRecentlyUsedCacheEvictor、StandaloneDatabaseProvider、CacheWriter。
 * 缓存目录 video-cache/exo 与旧 ExoPlayer 2.19.1 的 SimpleCache 文件/数据库格式完全一致
 * （*.uid + cached_content_index.exi + exoplayer_internal.db，表结构与版本号相同），
 * 因此直接复用既有缓存目录；若旧缓存损坏，SimpleCache 会走 FLAG_IGNORE_CACHE_ON_ERROR 降级，
 * 也可通过 clearAll()/deleteExoCache() 清理后重建。
 */
public final class VideoCacheManager {

    private static volatile VideoCacheManager sInstance;

    private final Context appContext;
    private final VideoCacheConfig config;
    private final VideoCacheStats stats = new VideoCacheStats();
    private final BlockCacheStorage storage;
    private final BlockCacheDataSource blockDataSource;
    private final VideoCacheEvictor evictor;
    private final VideoPreloadManager preloadManager;
    private final LocalVideoProxyServer proxyServer;
    private final ScheduledExecutorService cleaner;
    private final Object proxyLock = new Object();
    private final Object exoLock = new Object();

    private SimpleCache exoCache;
    private StandaloneDatabaseProvider exoDatabaseProvider;
    private boolean exoInitFailed;
    private volatile boolean released;

    private VideoCacheManager(Context appContext, VideoCacheConfig config) {
        this.appContext = appContext;
        this.config = config;
        File root = config.getCacheDir();
        if (!root.exists()) {
            root.mkdirs();
        }
        this.storage = new BlockCacheStorage(new File(root, "ijk"), config.getBlockSize());
        this.blockDataSource = new BlockCacheDataSource(
                BlockCacheDataSource.buildClient(config), storage, config, stats);
        this.evictor = new VideoCacheEvictor(storage, config, stats, new VideoCacheEvictor.ExoSizeProvider() {
            @Override
            public long getExoCacheSize() {
                Cache cache = exoCache;
                if (cache == null) {
                    return 0;
                }
                try {
                    return cache.getCacheSpace();
                } catch (Throwable ignored) {
                    return 0;
                }
            }
        });
        this.preloadManager = new VideoPreloadManager(config, storage, blockDataSource, stats,
                new PreloadSink.Factory() {
                    @Override
                    public PreloadSink create(PlaybackBackend backend, Map<String, String> headers) {
                        if (backend == PlaybackBackend.IJK) {
                            return new BlockPreloadSink(blockDataSource, stats);
                        }
                        Cache cache = getExoCache();
                        if (cache == null) {
                            return null;
                        }
                        return new ExoPreloadSink(cache, config, stats, headers);
                    }
                });
        this.proxyServer = new LocalVideoProxyServer(blockDataSource);
        this.cleaner = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "video-cache-cleaner");
                t.setDaemon(true);
                return t;
            }
        });
        this.cleaner.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                try {
                    evictor.evictNow();
                } catch (Throwable th) {
                    CacheLog.w("cache evict failed", th);
                }
            }
        }, 60, 60, TimeUnit.SECONDS);
        // 启动时清理过期缓存并执行一次 LRU
        try {
            evictor.evictNow();
        } catch (Throwable ignored) {
        }
        CacheLog.i("video cache init dir=" + root.getAbsolutePath() + " max=" + config.getMaxCacheBytes()
                + " block=" + config.getBlockSize());
    }

    public static VideoCacheManager get(Context context) {
        VideoCacheManager manager = sInstance;
        if (manager == null) {
            synchronized (VideoCacheManager.class) {
                manager = sInstance;
                if (manager == null) {
                    initInternal(context, null);
                    manager = sInstance;
                }
            }
        }
        return manager;
    }

    public static synchronized void init(Context context, VideoCacheConfig config) {
        if (sInstance != null) {
            return;
        }
        initInternal(context, config);
    }

    private static void initInternal(Context context, VideoCacheConfig config) {
        if (context == null) {
            throw new IllegalArgumentException("context == null");
        }
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        if (config == null) {
            File base = app.getExternalCacheDir();
            if (base == null) {
                base = app.getCacheDir();
            }
            config = VideoCacheConfig.builder(new File(base, "video-cache")).build();
        }
        CacheLog.setLogger(new CacheLog.Logger() {
            @Override
            public void i(String message) {
                LOG.i("echo-vcache " + message);
            }

            @Override
            public void w(String message, Throwable throwable) {
                LOG.i("echo-vcache " + message + (throwable == null ? "" : " : " + throwable));
            }
        });
        sInstance = new VideoCacheManager(app, config);
    }

    public VideoCacheConfig getConfig() {
        return config;
    }

    public VideoCacheStats getStats() {
        return stats;
    }

    public BlockCacheStorage getStorage() {
        return storage;
    }

    public BlockCacheDataSource getBlockDataSource() {
        return blockDataSource;
    }

    public VideoPreloadManager getPreloadManager() {
        return preloadManager;
    }

    public LocalVideoProxyServer getProxyServer() {
        return proxyServer;
    }

    // ---------------------------------------------------------------------------------------------
    // ExoPlayer 接入
    // ---------------------------------------------------------------------------------------------

    /**
     * 获取（或创建）唯一的 SimpleCache 实例。整个进程只允许一个实例管理 exo 缓存目录。
     * 初始化失败返回 null，调用方降级为直连播放。
     */
    public Cache getExoCache() {
        synchronized (exoLock) {
            if (exoCache != null) {
                return exoCache;
            }
            if (exoInitFailed || released) {
                return null;
            }
            File dir = new File(config.getCacheDir(), "exo");
            try {
                exoCache = openExoCache(dir);
                return exoCache;
            } catch (Throwable th) {
                CacheLog.w("exo SimpleCache init failed, try recover", th);
                closeExoDatabase();
                if (recoverExoDir(dir)) {
                    try {
                        exoCache = openExoCache(dir);
                        return exoCache;
                    } catch (Throwable retryError) {
                        CacheLog.w("exo SimpleCache recover failed, fallback to direct play", retryError);
                        closeExoDatabase();
                    }
                }
                exoInitFailed = true;
                return null;
            }
        }
    }

    private SimpleCache openExoCache(File dir) {
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IllegalStateException("cannot create exo cache dir: " + dir);
        }
        exoDatabaseProvider = new StandaloneDatabaseProvider(appContext);
        SimpleCache cache = new SimpleCache(dir,
                new LeastRecentlyUsedCacheEvictor(config.getMaxCacheBytes()),
                exoDatabaseProvider);
        CacheLog.i("exo SimpleCache ready dir=" + dir.getAbsolutePath());
        return cache;
    }

    private void closeExoDatabase() {
        StandaloneDatabaseProvider provider = exoDatabaseProvider;
        exoDatabaseProvider = null;
        if (provider != null) {
            try {
                provider.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * 数据库/索引损坏时的自动恢复：不直接删除旧目录，而是整体重命名为 exo.broken.<ts> 保留现场，
     * 再重建空目录重新初始化 SimpleCache；重命名失败则不破坏原目录，直接降级直连播放。
     */
    private boolean recoverExoDir(File dir) {
        try {
            File backup = null;
            if (dir.exists()) {
                backup = new File(dir.getParentFile(),
                        dir.getName() + ".broken." + System.currentTimeMillis());
                if (!dir.renameTo(backup)) {
                    CacheLog.w("exo cache dir rename failed, skip destructive recovery: " + dir, null);
                    return false;
                }
            }
            if (!dir.exists() && !dir.mkdirs()) {
                return false;
            }
            CacheLog.w("exo cache dir recovered, broken dir kept at "
                    + (backup == null ? "none" : backup.getAbsolutePath()), null);
            return true;
        } catch (Throwable th) {
            CacheLog.w("exo cache dir recover failed", th);
            return false;
        }
    }

    /** 将统一缓存注入 ExoMediaSourceHelper（Cache Key、命中统计、网络字节统计）。 */
    public void attachExoMediaSourceHelper(ExoMediaSourceHelper helper) {
        if (helper == null) {
            return;
        }
        helper.setCache(getExoCache());
        helper.setCacheConfigurator(new ExoMediaSourceHelper.CacheConfigurator() {
            @Override
            public void configure(CacheDataSource.Factory factory, final Map<String, String> headers) {
                factory.setCacheKeyFactory(new CacheKeyFactory() {
                    @Override
                    public String buildCacheKey(DataSpec dataSpec) {
                        return VideoCacheKey.generate(dataSpec.uri.toString(), headers);
                    }
                });
                factory.setEventListener(new CacheDataSource.EventListener() {
                    @Override
                    public void onCachedBytesRead(long cacheSizeBytes, long cachedBytesRead) {
                        if (cachedBytesRead > 0) {
                            stats.recordHit(cachedBytesRead);
                            stats.recordCacheBytes(cachedBytesRead);
                        }
                    }

                    @Override
                    public void onCacheIgnored(int reason) {
                    }
                });
            }
        });
        helper.setReadListener(new ExoMediaSourceHelper.ReadListener() {
            @Override
            public void onBytesRead(long bytes) {
                stats.recordNetworkBytes(bytes);
            }

            @Override
            public void onUpstreamOpen() {
                stats.recordMiss();
            }
        });
    }

    // ---------------------------------------------------------------------------------------------
    // IjkPlayer 本地代理
    // ---------------------------------------------------------------------------------------------

    public static boolean isHttpUrl(String url) {
        if (url == null) {
            return false;
        }
        String lower = url.toLowerCase(Locale.US);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    /**
     * 是否为本机/环回地址（127.x、localhost、::1、0.0.0.0）。
     * 应用自身的 RemoteServer 代理（http://127.0.0.1:9978/proxy?...）、缓存本地代理（127.0.0.1:随机端口/video/...）
     * 以及其它本机服务都属于此类，不能再次进入视频缓存代理，否则会把本地代理地址当成视频源反复回源。
     */
    public static boolean isLoopbackUrl(String url) {
        if (url == null) {
            return false;
        }
        String trimmed = url.trim();
        int schemeEnd = trimmed.indexOf("://");
        if (schemeEnd < 0) {
            return false;
        }
        String rest = trimmed.substring(schemeEnd + 3);
        int end = rest.length();
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                end = i;
                break;
            }
        }
        String authority = rest.substring(0, end);
        int at = authority.lastIndexOf('@');
        if (at >= 0) {
            authority = authority.substring(at + 1);
        }
        String host = authority;
        if (host.startsWith("[")) {
            int close = host.indexOf(']');
            if (close > 0) {
                host = host.substring(1, close);
            }
        } else {
            int colon = host.indexOf(':');
            if (colon >= 0) {
                host = host.substring(0, colon);
            }
        }
        host = host.toLowerCase(Locale.US);
        if (host.isEmpty()) {
            return false;
        }
        if ("localhost".equals(host) || "::1".equals(host) || "0.0.0.0".equals(host)) {
            return true;
        }
        if (!host.startsWith("127.")) {
            return false;
        }
        String[] parts = host.split("\\.");
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            try {
                int value = Integer.parseInt(part);
                if (value < 0 || value > 255) {
                    return false;
                }
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    /**
     * 是否为应用自身的本机代理地址（或本地缓存代理地址）：
     * - 宿主 RemoteServer：http://127.0.0.1:9978/proxy?... / proxyM3u8 / dash/...
     * - 统一视频缓存本地代理：http://127.0.0.1:<port>/video/<key>/video.mp4
     * 这类地址由本机服务转发到源 JAR 的 Proxy 处理器，绝不能再次进入视频缓存代理，
     * 否则每个分块/Range 请求都会重复调用源 JAR（重复过滤广告、重复加载弹幕、重复弹 Toast）。
     */
    public static boolean isLocalProxyUrl(String url) {
        if (!isHttpUrl(url) || !isLoopbackUrl(url)) {
            return false;
        }
        String trimmed = url.trim();
        int schemeEnd = trimmed.indexOf("://");
        String rest = schemeEnd >= 0 ? trimmed.substring(schemeEnd + 3) : trimmed;
        int pathStart = -1;
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '/' || c == '?' || c == '#') {
                pathStart = i;
                break;
            }
        }
        if (pathStart < 0 || rest.charAt(pathStart) != '/') {
            return false;
        }
        String path = rest.substring(pathStart);
        return path.startsWith("/proxy")
                || path.startsWith("/proxyM3u8")
                || path.startsWith("/dash/")
                || path.startsWith("/video/");
    }

    /**
     * 是否允许进入统一视频缓存（代理 / 预加载 / SimpleCache）。
     * 仅外部 http(s) 资源可缓存；本机代理地址、file/content 等本地地址一律直连。
     */
    public static boolean isCacheableUrl(String url) {
        return isHttpUrl(url) && !isLocalProxyUrl(url);
    }

    /**
     * 注册代理目标并返回本地代理地址；代理未启用、非可缓存 http(s) 或启动失败时返回 null。
     * 原始 URL 与鉴权头只保存在内存中，代理 URL 只包含 SHA-256 缓存 Key。
     */
    public String getProxyUrl(String url, Map<String, String> headers) {
        if (!config.isProxyEnabled() || !isCacheableUrl(url) || released) {
            return null;
        }
        synchronized (proxyLock) {
            try {
                proxyServer.ensureStarted();
            } catch (IOException e) {
                CacheLog.w("local proxy start failed", e);
                return null;
            }
            return proxyServer.registerTarget(url, headers);
        }
    }

    public void releaseProxyTarget(String url, Map<String, String> headers) {
        proxyServer.unregisterTarget(VideoCacheKey.generate(url, headers));
    }

    // ---------------------------------------------------------------------------------------------
    // 预加载
    // ---------------------------------------------------------------------------------------------

    public void onPlaybackProgress(PlaybackBackend backend, String url, Map<String, String> headers,
                                   long positionMs, long durationMs, boolean playing) {
        if (released || !isCacheableUrl(url)) {
            return;
        }
        preloadManager.onPlaybackProgress(backend, url, headers, positionMs, durationMs, playing);
    }

    public void onSeek(PlaybackBackend backend, String url, Map<String, String> headers,
                       long fromMs, long toMs, long durationMs, boolean playing) {
        if (released || !isCacheableUrl(url)) {
            return;
        }
        preloadManager.onSeek(backend, url, headers, fromMs, toMs, durationMs, playing);
    }

    public void onPause(PlaybackBackend backend, String url, Map<String, String> headers,
                        long positionMs, long durationMs) {
        if (released || !isCacheableUrl(url)) {
            return;
        }
        preloadManager.onPause(backend, url, headers, positionMs, durationMs);
    }

    public void preload(PlaybackBackend backend, String url, Map<String, String> headers,
                        long positionMs, long durationMs) {
        if (released || !isCacheableUrl(url)) {
            return;
        }
        preloadManager.preload(backend, url, headers, positionMs, durationMs);
    }

    // ---------------------------------------------------------------------------------------------
    // 缓存管理/状态
    // ---------------------------------------------------------------------------------------------

    public long getCacheSize() {
        long total = storage.getTotalSize();
        Cache cache = exoCache;
        if (cache != null) {
            try {
                total += cache.getCacheSpace();
            } catch (Throwable ignored) {
            }
        }
        return total;
    }

    public VideoCacheStatus getCacheStatus(String url, Map<String, String> headers) {
        String key = VideoCacheKey.generate(url, headers);
        BlockCacheEntry entry = storage.getEntry(key);
        long ijkBytes = entry != null ? entry.getCachedBytes() : 0;
        long totalLength = entry != null ? entry.getTotalLength() : -1;
        long lastAccess = entry != null ? entry.getLastAccessAt() : 0;
        boolean rangeSupported = entry == null || entry.isRangeSupported();
        String contentType = entry != null ? entry.getContentType() : null;
        long exoBytes = 0;
        Cache cache = exoCache;
        if (cache != null) {
            try {
                exoBytes = Math.max(0, cache.getCachedBytes(key, 0, C.LENGTH_UNSET));
            } catch (Throwable ignored) {
            }
        }
        long effective = Math.max(ijkBytes, exoBytes);
        if (totalLength > 0) {
            effective = Math.min(effective, totalLength);
        }
        double ratio = totalLength > 0 ? (double) effective / (double) totalLength : 0d;
        boolean complete = totalLength > 0 && effective >= totalLength;
        long ttl = config.getCacheTtlMs();
        boolean expired = ttl > 0 && lastAccess > 0 && System.currentTimeMillis() - lastAccess > ttl;
        return new VideoCacheStatus(key, VideoCacheKey.sanitizeUrl(url), totalLength, ijkBytes, exoBytes,
                effective, ratio, complete, expired, lastAccess, rangeSupported, contentType);
    }

    public boolean isCached(String url, Map<String, String> headers) {
        return getCacheStatus(url, headers).complete;
    }

    public long getCachedBytes(String url, Map<String, String> headers) {
        return getCacheStatus(url, headers).cachedBytes;
    }

    /** 清理指定视频缓存（Ijk 分块 + Exo SimpleCache + 代理目标 + 预加载任务）。 */
    public boolean clearVideo(String url, Map<String, String> headers) {
        String key = VideoCacheKey.generate(url, headers);
        preloadManager.cancel(url, headers);
        proxyServer.unregisterTarget(key);
        boolean removed = storage.removeEntry(key);
        Cache cache = exoCache;
        if (cache != null) {
            try {
                cache.removeResource(key);
                removed = true;
            } catch (Throwable ignored) {
            }
        }
        return removed;
    }

    /** 清理全部视频缓存。 */
    public void clearAll() {
        preloadManager.cancelAll();
        proxyServer.clearTargets();
        storage.clearAll();
        Cache cache = exoCache;
        if (cache != null) {
            try {
                List<String> keys = new java.util.ArrayList<>(cache.getKeys());
                for (String key : keys) {
                    try {
                        cache.removeResource(key);
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public long evictNow() {
        return evictor.evictNow();
    }

    public boolean awaitPreloadIdle(long timeoutMs) {
        return preloadManager.awaitIdle(timeoutMs);
    }

    /** 应用退出/释放资源。 */
    public void shutdown() {
        if (released) {
            return;
        }
        released = true;
        try {
            preloadManager.shutdown();
        } catch (Throwable ignored) {
        }
        try {
            cleaner.shutdownNow();
        } catch (Throwable ignored) {
        }
        try {
            proxyServer.stop();
        } catch (Throwable ignored) {
        }
        try {
            storage.flushAll();
        } catch (Throwable ignored) {
        }
        synchronized (exoLock) {
            if (exoCache != null) {
                try {
                    exoCache.release();
                } catch (Throwable ignored) {
                }
                exoCache = null;
            }
            if (exoDatabaseProvider != null) {
                try {
                    exoDatabaseProvider.close();
                } catch (Throwable ignored) {
                }
                exoDatabaseProvider = null;
            }
        }
        synchronized (VideoCacheManager.class) {
            if (sInstance == this) {
                sInstance = null;
            }
        }
    }
}
