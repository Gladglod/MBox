package com.github.tvbox.osc.videocache;

/**
 * 磁盘索引元数据（持久化为 meta.json）。不包含任何明文 URL query 或鉴权头。
 */
final class CacheEntryMeta {
    String key;
    long totalLength = -1;
    String contentType;
    String etag;
    String urlHint;
    long createdAt;
    long lastAccessAt;
    boolean rangeSupported = true;
    int blockSize;
}
