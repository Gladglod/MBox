package com.github.tvbox.osc.music;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.android.exoplayer2.database.StandaloneDatabaseProvider;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DefaultDataSource;
import com.google.android.exoplayer2.upstream.cache.CacheDataSource;
import com.google.android.exoplayer2.upstream.cache.LeastRecentlyUsedCacheEvictor;
import com.google.android.exoplayer2.upstream.cache.SimpleCache;

import java.io.File;

/**
 * 音频播放缓存。
 *
 * <p>播放器读取顺序是 CacheDataSource 的默认行为：先查本地缓存，命中就直接读；
 * 没命中才走上游网络，同时把数据写回缓存。这样反复听同一首歌、上下首切换时
 * 不用每次都重新下载。</p>
 *
 * <p>缓存键不用 URL：音源返回的播放地址通常带过期签名，同一首歌每次解析出来的
 * URL 都不一样，用 URL 当键永远命中不了。这里用「平台:歌曲ID:音质」做稳定键。</p>
 */
public final class MusicAudioCache {
    private static final String PREF_NAME = "music_audio_cache";
    private static final String KEY_MAX_MB = "max_mb";
    private static final long DEFAULT_MAX_MB = 512L;
    private static final String DIR_NAME = "music_cache";

    private static SimpleCache cache;
    private static long currentMaxBytes;

    private MusicAudioCache() {
    }

    public static long getMaxBytes(Context context) {
        long mb = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_MAX_MB, DEFAULT_MAX_MB);
        if (mb < 64L) mb = 64L;
        return mb * 1024L * 1024L;
    }

    /**
     * 只保存上限；下一次 prepare 时会按新上限重建缓存，避免打断正在播放的音频。
     * 新上限小于当前已用缓存时拒绝修改，调用方应先清理歌曲缓存。
     */
    public static boolean setMaxBytes(Context context, long bytes) {
        long used = dirSize(new File(context.getCacheDir(), DIR_NAME));
        if (bytes < used) return false;
        long mb = Math.max(64L, bytes / (1024L * 1024L));
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit().putLong(KEY_MAX_MB, mb).apply();
        return true;
    }

    public static synchronized DataSource.Factory dataSourceFactory(Context context, String cacheKey) {
        SimpleCache simpleCache = ensureCache(context);
        DefaultDataSource.Factory upstream = new DefaultDataSource.Factory(
                context.getApplicationContext());
        if (simpleCache == null) return upstream;
        return new CacheDataSource.Factory()
                .setCache(simpleCache)
                .setUpstreamDataSourceFactory(upstream)
                .setCacheKeyFactory(dataSpec -> cacheKey)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR);
    }

    /** 清空音频缓存。调用方应先停止播放器，避免缓存文件仍被读取 */
    public static synchronized void clear(Context context) {
        release();
        deleteRecursively(new File(context.getCacheDir(), DIR_NAME));
    }

    public static synchronized void release() {
        if (cache != null) {
            try {
                cache.release();
            } catch (Throwable ignored) {
            }
            cache = null;
        }
        currentMaxBytes = 0L;
    }

    private static SimpleCache ensureCache(Context context) {
        long maxBytes = getMaxBytes(context);
        if (cache != null && currentMaxBytes == maxBytes) return cache;
        release();
        File dir = new File(context.getCacheDir(), DIR_NAME);
        if (!dir.exists() && !dir.mkdirs()) return null;
        try {
            cache = new SimpleCache(dir,
                    new LeastRecentlyUsedCacheEvictor(maxBytes),
                    new StandaloneDatabaseProvider(context.getApplicationContext()));
            currentMaxBytes = maxBytes;
            return cache;
        } catch (Throwable th) {
            release();
            return null;
        }
    }

    private static long dirSize(File file) {
        if (file == null || !file.exists()) return 0;
        if (file.isFile()) return file.length();
        long total = 0;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) total += dirSize(child);
        }
        return total;
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
