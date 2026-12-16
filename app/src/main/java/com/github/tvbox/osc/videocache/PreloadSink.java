package com.github.tvbox.osc.videocache;

import java.io.IOException;
import java.util.Map;

/** 预加载落地实现（Ijk 分块缓存 / Exo SimpleCache）。 */
public interface PreloadSink {

    void preload(PreloadTask task) throws IOException;

    interface Factory {
        /**
         * 为指定后端和请求头创建预加载器；不可用时返回 null。
         */
        PreloadSink create(PlaybackBackend backend, Map<String, String> headers);
    }
}
