package com.github.tvbox.osc.videocache;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** 单个预加载任务，支持取消。 */
public final class PreloadTask {
    public final String url;
    public final Map<String, String> headers;
    public final String cacheKey;
    public final long offset;
    /** -1 表示读到末尾 */
    public final long length;

    private volatile boolean cancelled;
    private volatile Runnable cancelHook;
    private final AtomicBoolean hookExecuted = new AtomicBoolean(false);

    public PreloadTask(String url, Map<String, String> headers, String cacheKey, long offset, long length) {
        this.url = url;
        this.headers = headers;
        this.cacheKey = cacheKey;
        this.offset = offset;
        this.length = length;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelHook(Runnable hook) {
        this.cancelHook = hook;
        if (cancelled && hook != null && hookExecuted.compareAndSet(false, true)) {
            try {
                hook.run();
            } catch (Throwable ignored) {
            }
        }
    }

    public void cancel() {
        cancelled = true;
        Runnable hook = cancelHook;
        if (hook != null && hookExecuted.compareAndSet(false, true)) {
            try {
                hook.run();
            } catch (Throwable ignored) {
            }
        }
    }
}
