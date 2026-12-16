package com.github.tvbox.osc.videocache;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;

/**
 * Ijk 分块缓存预加载器：通过 BlockCacheDataSource 顺序拉取指定字节区间并写入磁盘块缓存。
 */
public final class BlockPreloadSink implements PreloadSink {

    private final BlockCacheDataSource dataSource;
    private final VideoCacheStats stats;

    public BlockPreloadSink(BlockCacheDataSource dataSource, VideoCacheStats stats) {
        this.dataSource = dataSource;
        this.stats = stats;
    }

    @Override
    public void preload(PreloadTask task) throws IOException {
        if (task.isCancelled()) {
            return;
        }
        final InputStream in = dataSource.open(new VideoCacheDataSource.ReadRequest(
                task.url, task.headers, task.cacheKey, task.offset, task.length));
        task.setCancelHook(new Runnable() {
            @Override
            public void run() {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        });
        try {
            if (task.isCancelled()) {
                return;
            }
            byte[] buffer = new byte[64 * 1024];
            long remaining = task.length;
            while (!task.isCancelled()) {
                int want = buffer.length;
                if (remaining >= 0) {
                    if (remaining <= 0) {
                        break;
                    }
                    want = (int) Math.min(want, remaining);
                }
                int n = in.read(buffer, 0, want);
                if (n < 0) {
                    break;
                }
                if (n > 0) {
                    stats.recordPreloadBytes(n);
                    if (remaining > 0) {
                        remaining -= n;
                    }
                }
            }
            if (task.isCancelled()) {
                throw new InterruptedIOException("preload cancelled");
            }
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
            }
        }
    }
}
