package com.github.tvbox.osc.videocache;

import android.net.Uri;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource;
import com.google.android.exoplayer2.upstream.cache.Cache;
import com.google.android.exoplayer2.upstream.cache.CacheDataSource;
import com.google.android.exoplayer2.upstream.cache.CacheKeyFactory;
import com.google.android.exoplayer2.upstream.cache.CacheWriter;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.Map;

/**
 * ExoPlayer（2.19.1 官方缓存组件）预加载器：使用 CacheWriter 将指定区间写入 SimpleCache。
 * 缓存 Key 与播放链路保持一致：VideoCacheKey.generate(uri, headers)。
 */
public final class ExoPreloadSink implements PreloadSink {

    private final Cache cache;
    private final VideoCacheConfig config;
    private final VideoCacheStats stats;
    private final Map<String, String> headers;

    public ExoPreloadSink(Cache cache, VideoCacheConfig config, VideoCacheStats stats,
                          Map<String, String> headers) {
        this.cache = cache;
        this.config = config;
        this.stats = stats;
        this.headers = headers;
    }

    @Override
    public void preload(PreloadTask task) throws IOException {
        if (task.isCancelled()) {
            return;
        }
        final Map<String, String> requestHeaders = headers;
        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setUserAgent(config.getUserAgent())
                .setConnectTimeoutMs(config.getConnectTimeoutMs())
                .setReadTimeoutMs(config.getReadTimeoutMs())
                .setAllowCrossProtocolRedirects(true);
        if (requestHeaders != null && !requestHeaders.isEmpty()) {
            httpFactory.setDefaultRequestProperties(requestHeaders);
        }
        CacheDataSource.Factory factory = new CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(httpFactory)
                .setCacheKeyFactory(new CacheKeyFactory() {
                    @Override
                    public String buildCacheKey(DataSpec dataSpec) {
                        return VideoCacheKey.generate(dataSpec.uri.toString(), requestHeaders);
                    }
                })
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR);
        final CacheDataSource dataSource = factory.createDataSourceForDownloading();
        DataSpec.Builder specBuilder = new DataSpec.Builder()
                .setUri(Uri.parse(task.url))
                .setPosition(Math.max(0, task.offset));
        if (task.length >= 0) {
            specBuilder.setLength(task.length);
        } else {
            specBuilder.setLength(C.LENGTH_UNSET);
        }
        DataSpec spec = specBuilder.build();
        final CacheWriter writer = new CacheWriter(dataSource, spec, null,
                new CacheWriter.ProgressListener() {
                    @Override
                    public void onProgress(long requestLength, long bytesCached, long newBytesCached) {
                        if (newBytesCached > 0) {
                            stats.recordPreloadBytes(newBytesCached);
                            stats.recordNetworkBytes(newBytesCached);
                        }
                    }
                });
        task.setCancelHook(new Runnable() {
            @Override
            public void run() {
                writer.cancel();
            }
        });
        try {
            if (task.isCancelled()) {
                return;
            }
            writer.cache();
        } catch (InterruptedIOException e) {
            // 取消或网络中断导致的中断，保持已缓存部分
        } finally {
            try {
                dataSource.close();
            } catch (Throwable ignored) {
            }
        }
    }
}
