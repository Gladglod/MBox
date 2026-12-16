package com.github.tvbox.osc.videocache;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 缓存命中统计。所有计数均为线程安全。
 */
public final class VideoCacheStats {

    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();
    private final AtomicLong cacheBytes = new AtomicLong();
    private final AtomicLong networkBytes = new AtomicLong();
    private final AtomicLong preloadBytes = new AtomicLong();
    private final AtomicLong evictedBytes = new AtomicLong();
    private final AtomicLong networkBytesWindow = new AtomicLong();
    private final AtomicLong windowStartMs = new AtomicLong(System.currentTimeMillis());
    private final AtomicLong lastNetworkSpeedBps = new AtomicLong();

    public void recordHit(long bytes) {
        hits.incrementAndGet();
    }

    public void recordMiss() {
        misses.incrementAndGet();
    }

    /** 记录从磁盘缓存实际读出的字节数。 */
    public void recordCacheBytes(long bytes) {
        if (bytes > 0) {
            cacheBytes.addAndGet(bytes);
        }
    }

    /** 记录从网络实际读出的字节数（含边下边播与预加载）。 */
    public void recordNetworkBytes(long bytes) {
        if (bytes <= 0) {
            return;
        }
        networkBytes.addAndGet(bytes);
        networkBytesWindow.addAndGet(bytes);
        long now = System.currentTimeMillis();
        long start = windowStartMs.get();
        if (now - start >= 1000) {
            if (windowStartMs.compareAndSet(start, now)) {
                long winBytes = networkBytesWindow.getAndSet(0);
                lastNetworkSpeedBps.set(winBytes);
            }
        }
    }

    public void recordPreloadBytes(long bytes) {
        if (bytes > 0) {
            preloadBytes.addAndGet(bytes);
        }
    }

    public void recordEvictedBytes(long bytes) {
        if (bytes > 0) {
            evictedBytes.addAndGet(bytes);
        }
    }

    /** 最近一个采样窗口的下载速度（字节/秒），未采样时返回 -1。 */
    public long getRecentNetworkSpeedBps() {
        long speed = lastNetworkSpeedBps.get();
        return speed > 0 ? speed : -1;
    }

    public long getHits() {
        return hits.get();
    }

    public long getMisses() {
        return misses.get();
    }

    public long getCacheBytesServed() {
        return cacheBytes.get();
    }

    public long getNetworkBytes() {
        return networkBytes.get();
    }

    public long getPreloadBytes() {
        return preloadBytes.get();
    }

    public long getEvictedBytes() {
        return evictedBytes.get();
    }

    /** 请求/分块级命中率，范围 0..1。 */
    public double getHitRate() {
        long h = hits.get();
        long m = misses.get();
        long total = h + m;
        return total <= 0 ? 0d : (double) h / (double) total;
    }

    /** 字节级命中率，范围 0..1。 */
    public double getByteHitRate() {
        long c = cacheBytes.get();
        long n = networkBytes.get();
        long total = c + n;
        return total <= 0 ? 0d : (double) c / (double) total;
    }

    public Snapshot snapshot() {
        return new Snapshot(hits.get(), misses.get(), cacheBytes.get(), networkBytes.get(),
                preloadBytes.get(), evictedBytes.get(), getHitRate(), getByteHitRate());
    }

    public void reset() {
        hits.set(0);
        misses.set(0);
        cacheBytes.set(0);
        networkBytes.set(0);
        preloadBytes.set(0);
        evictedBytes.set(0);
        networkBytesWindow.set(0);
    }

    public static final class Snapshot {
        public final long hits;
        public final long misses;
        public final long cacheBytesServed;
        public final long networkBytes;
        public final long preloadBytes;
        public final long evictedBytes;
        public final double hitRate;
        public final double byteHitRate;

        Snapshot(long hits, long misses, long cacheBytesServed, long networkBytes,
                 long preloadBytes, long evictedBytes, double hitRate, double byteHitRate) {
            this.hits = hits;
            this.misses = misses;
            this.cacheBytesServed = cacheBytesServed;
            this.networkBytes = networkBytes;
            this.preloadBytes = preloadBytes;
            this.evictedBytes = evictedBytes;
            this.hitRate = hitRate;
            this.byteHitRate = byteHitRate;
        }

        @Override
        public String toString() {
            return "VideoCacheStats{hits=" + hits + ", misses=" + misses
                    + ", cacheBytes=" + cacheBytesServed + ", networkBytes=" + networkBytes
                    + ", preloadBytes=" + preloadBytes + ", evictedBytes=" + evictedBytes
                    + ", hitRate=" + String.format(java.util.Locale.US, "%.2f%%", hitRate * 100)
                    + ", byteHitRate=" + String.format(java.util.Locale.US, "%.2f%%", byteHitRate * 100)
                    + '}';
        }
    }
}
