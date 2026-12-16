package com.github.tvbox.osc.videocache;

/**
 * 缓存淘汰器：先清理过期条目，再按 LRU 淘汰 Ijk 分块缓存，使 Ijk + Exo 总占用不超过配置上限。
 * ExoPlayer 的 SimpleCache 自身由 LeastRecentlyUsedCacheEvictor 限制在 maxCacheBytes 内。
 */
public final class VideoCacheEvictor {

    public interface ExoSizeProvider {
        long getExoCacheSize();
    }

    private final BlockCacheStorage storage;
    private final VideoCacheConfig config;
    private final VideoCacheStats stats;
    private final ExoSizeProvider exoSizeProvider;

    public VideoCacheEvictor(BlockCacheStorage storage, VideoCacheConfig config,
                             VideoCacheStats stats, ExoSizeProvider exoSizeProvider) {
        this.storage = storage;
        this.config = config;
        this.stats = stats;
        this.exoSizeProvider = exoSizeProvider;
    }

    public long evictNow() {
        long now = System.currentTimeMillis();
        long freed = storage.cleanExpired(config.getCacheTtlMs(), now);
        long exoSize = 0;
        if (exoSizeProvider != null) {
            try {
                exoSize = exoSizeProvider.getExoCacheSize();
            } catch (Throwable ignored) {
            }
        }
        long ijkBudget = Math.max(0L, config.getMaxCacheBytes() - exoSize);
        freed += storage.evictToFit(ijkBudget);
        if (freed > 0) {
            stats.recordEvictedBytes(freed);
        }
        return freed;
    }
}
