package com.github.tvbox.osc.videocache;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一视频缓存配置。默认值遵循需求：最大 2GB、分块 1MB、LRU 淘汰、30s 前向 / 10s 后向预缓存。
 */
public final class VideoCacheConfig {

    public static final long DEFAULT_MAX_CACHE_BYTES = 2L * 1024 * 1024 * 1024;
    public static final int DEFAULT_BLOCK_SIZE = 1024 * 1024;
    public static final long DEFAULT_TTL_MS = 7L * 24 * 60 * 60 * 1000;
    public static final long DEFAULT_PRELOAD_FORWARD_MS = 30_000L;
    public static final long DEFAULT_PRELOAD_BACKWARD_MS = 10_000L;
    public static final long DEFAULT_PRELOAD_PAUSED_FORWARD_MS = 15_000L;
    public static final long DEFAULT_SLOW_NETWORK_THRESHOLD_BPS = 256L * 1024L;
    public static final long DEFAULT_MIN_FREE_STORAGE_BYTES = 200L * 1024 * 1024;
    public static final String DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private final File cacheDir;
    private final long maxCacheBytes;
    private final int blockSize;
    private final long cacheTtlMs;
    private final long preloadForwardMs;
    private final long preloadBackwardMs;
    private final long preloadPausedForwardMs;
    private final long slowNetworkThresholdBps;
    private final long minFreeStorageBytes;
    private final boolean preloadEnabled;
    private final int preloadThreads;
    private final boolean proxyEnabled;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final int maxRetries;
    private final String userAgent;

    private VideoCacheConfig(Builder b) {
        this.cacheDir = b.cacheDir;
        this.maxCacheBytes = b.maxCacheBytes;
        this.blockSize = b.blockSize;
        this.cacheTtlMs = b.cacheTtlMs;
        this.preloadForwardMs = b.preloadForwardMs;
        this.preloadBackwardMs = b.preloadBackwardMs;
        this.preloadPausedForwardMs = b.preloadPausedForwardMs;
        this.slowNetworkThresholdBps = b.slowNetworkThresholdBps;
        this.minFreeStorageBytes = b.minFreeStorageBytes;
        this.preloadEnabled = b.preloadEnabled;
        this.preloadThreads = b.preloadThreads;
        this.proxyEnabled = b.proxyEnabled;
        this.connectTimeoutMs = b.connectTimeoutMs;
        this.readTimeoutMs = b.readTimeoutMs;
        this.maxRetries = b.maxRetries;
        this.userAgent = b.userAgent;
    }

    public File getCacheDir() {
        return cacheDir;
    }

    public long getMaxCacheBytes() {
        return maxCacheBytes;
    }

    public int getBlockSize() {
        return blockSize;
    }

    public long getCacheTtlMs() {
        return cacheTtlMs;
    }

    public long getPreloadForwardMs() {
        return preloadForwardMs;
    }

    public long getPreloadBackwardMs() {
        return preloadBackwardMs;
    }

    public long getPreloadPausedForwardMs() {
        return preloadPausedForwardMs;
    }

    public long getSlowNetworkThresholdBps() {
        return slowNetworkThresholdBps;
    }

    public long getMinFreeStorageBytes() {
        return minFreeStorageBytes;
    }

    public boolean isPreloadEnabled() {
        return preloadEnabled;
    }

    public int getPreloadThreads() {
        return preloadThreads;
    }

    public boolean isProxyEnabled() {
        return proxyEnabled;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public Builder newBuilder() {
        return new Builder(this);
    }

    public static Builder builder(File cacheDir) {
        return new Builder(cacheDir);
    }

    public static final class Builder {
        private final File cacheDir;
        private long maxCacheBytes = DEFAULT_MAX_CACHE_BYTES;
        private int blockSize = DEFAULT_BLOCK_SIZE;
        private long cacheTtlMs = DEFAULT_TTL_MS;
        private long preloadForwardMs = DEFAULT_PRELOAD_FORWARD_MS;
        private long preloadBackwardMs = DEFAULT_PRELOAD_BACKWARD_MS;
        private long preloadPausedForwardMs = DEFAULT_PRELOAD_PAUSED_FORWARD_MS;
        private long slowNetworkThresholdBps = DEFAULT_SLOW_NETWORK_THRESHOLD_BPS;
        private long minFreeStorageBytes = DEFAULT_MIN_FREE_STORAGE_BYTES;
        private boolean preloadEnabled = true;
        private int preloadThreads = 2;
        private boolean proxyEnabled = true;
        private int connectTimeoutMs = 15_000;
        private int readTimeoutMs = 30_000;
        private int maxRetries = 2;
        private String userAgent = DEFAULT_USER_AGENT;

        public Builder(File cacheDir) {
            if (cacheDir == null) {
                throw new IllegalArgumentException("cacheDir == null");
            }
            this.cacheDir = cacheDir;
        }

        private Builder(VideoCacheConfig source) {
            this.cacheDir = source.cacheDir;
            this.maxCacheBytes = source.maxCacheBytes;
            this.blockSize = source.blockSize;
            this.cacheTtlMs = source.cacheTtlMs;
            this.preloadForwardMs = source.preloadForwardMs;
            this.preloadBackwardMs = source.preloadBackwardMs;
            this.preloadPausedForwardMs = source.preloadPausedForwardMs;
            this.slowNetworkThresholdBps = source.slowNetworkThresholdBps;
            this.minFreeStorageBytes = source.minFreeStorageBytes;
            this.preloadEnabled = source.preloadEnabled;
            this.preloadThreads = source.preloadThreads;
            this.proxyEnabled = source.proxyEnabled;
            this.connectTimeoutMs = source.connectTimeoutMs;
            this.readTimeoutMs = source.readTimeoutMs;
            this.maxRetries = source.maxRetries;
            this.userAgent = source.userAgent;
        }

        public Builder maxCacheBytes(long bytes) {
            this.maxCacheBytes = Math.max(bytes, 1024);
            return this;
        }

        public Builder blockSize(int bytes) {
            this.blockSize = Math.max(bytes, 1024);
            return this;
        }

        public Builder cacheTtlMs(long ttlMs) {
            this.cacheTtlMs = Math.max(ttlMs, 0);
            return this;
        }

        public Builder preloadForwardMs(long ms) {
            this.preloadForwardMs = Math.max(ms, 0);
            return this;
        }

        public Builder preloadBackwardMs(long ms) {
            this.preloadBackwardMs = Math.max(ms, 0);
            return this;
        }

        public Builder preloadPausedForwardMs(long ms) {
            this.preloadPausedForwardMs = Math.max(ms, 0);
            return this;
        }

        public Builder slowNetworkThresholdBps(long bps) {
            this.slowNetworkThresholdBps = Math.max(bps, 0);
            return this;
        }

        public Builder minFreeStorageBytes(long bytes) {
            this.minFreeStorageBytes = Math.max(bytes, 0);
            return this;
        }

        public Builder preloadEnabled(boolean enabled) {
            this.preloadEnabled = enabled;
            return this;
        }

        public Builder preloadThreads(int threads) {
            this.preloadThreads = Math.max(1, threads);
            return this;
        }

        public Builder proxyEnabled(boolean enabled) {
            this.proxyEnabled = enabled;
            return this;
        }

        public Builder connectTimeoutMs(int ms) {
            this.connectTimeoutMs = Math.max(ms, 1000);
            return this;
        }

        public Builder readTimeoutMs(int ms) {
            this.readTimeoutMs = Math.max(ms, 1000);
            return this;
        }

        public Builder maxRetries(int retries) {
            this.maxRetries = Math.max(retries, 0);
            return this;
        }

        public Builder userAgent(String ua) {
            this.userAgent = ua;
            return this;
        }

        public VideoCacheConfig build() {
            return new VideoCacheConfig(this);
        }
    }

    public Map<String, Object> describe() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("cacheDir", cacheDir.getAbsolutePath());
        map.put("maxCacheBytes", maxCacheBytes);
        map.put("blockSize", blockSize);
        map.put("cacheTtlMs", cacheTtlMs);
        map.put("preloadForwardMs", preloadForwardMs);
        map.put("preloadBackwardMs", preloadBackwardMs);
        map.put("preloadEnabled", preloadEnabled);
        map.put("proxyEnabled", proxyEnabled);
        return map;
    }
}
