package com.github.tvbox.osc.videocache;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一数据读取接口：缓存优先、未命中回源网络。
 * IjkPlayer 代理与预加载模块都通过该接口读取视频数据，屏蔽底层存储差异。
 */
public interface VideoCacheDataSource {

    /** 一次读取请求。length 为 -1 表示读到资源末尾。 */
    final class ReadRequest {
        public final String url;
        public final Map<String, String> headers;
        public final String cacheKey;
        public final long start;
        public final long length;

        public ReadRequest(String url, Map<String, String> headers, String cacheKey, long start, long length) {
            this.url = url;
            this.headers = headers == null ? Collections.<String, String>emptyMap() : headers;
            this.cacheKey = cacheKey;
            this.start = Math.max(0, start);
            this.length = length;
        }
    }

    /**
     * 打开从 start 开始、长度 length（-1 表示到末尾）的数据流。
     * 读取过程中按需命中缓存或回源网络并写缓存。
     */
    InputStream open(ReadRequest request) throws IOException;

    /** 返回资源总长度；无法确定时返回 -1。 */
    long resolveTotalLength(String url, Map<String, String> headers, String cacheKey) throws IOException;

    /** 释放数据源持有的资源。 */
    void close();

    static Map<String, String> copyHeaders(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return Collections.emptyMap();
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(headers));
    }
}
