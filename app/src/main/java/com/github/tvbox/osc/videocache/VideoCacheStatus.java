package com.github.tvbox.osc.videocache;

/** 单个视频的缓存状态。 */
public final class VideoCacheStatus {
    public final String key;
    public final String urlHint;
    public final long totalLength;
    public final long ijkCachedBytes;
    public final long exoCachedBytes;
    public final long cachedBytes;
    public final double cachedRatio;
    public final boolean complete;
    public final boolean expired;
    public final long lastAccessAt;
    public final boolean rangeSupported;
    public final String contentType;

    VideoCacheStatus(String key, String urlHint, long totalLength, long ijkCachedBytes, long exoCachedBytes,
                     long cachedBytes, double cachedRatio, boolean complete, boolean expired,
                     long lastAccessAt, boolean rangeSupported, String contentType) {
        this.key = key;
        this.urlHint = urlHint;
        this.totalLength = totalLength;
        this.ijkCachedBytes = ijkCachedBytes;
        this.exoCachedBytes = exoCachedBytes;
        this.cachedBytes = cachedBytes;
        this.cachedRatio = cachedRatio;
        this.complete = complete;
        this.expired = expired;
        this.lastAccessAt = lastAccessAt;
        this.rangeSupported = rangeSupported;
        this.contentType = contentType;
    }

    @Override
    public String toString() {
        return "VideoCacheStatus{key=" + key + ", total=" + totalLength + ", cached=" + cachedBytes
                + ", ratio=" + String.format(java.util.Locale.US, "%.2f%%", cachedRatio * 100)
                + ", complete=" + complete + ", expired=" + expired + '}';
    }
}
