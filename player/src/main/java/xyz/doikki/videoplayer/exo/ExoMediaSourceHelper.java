package xyz.doikki.videoplayer.exo;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.datasource.rtmp.RtmpDataSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.rtsp.RtspMediaSource;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;
import androidx.media3.datasource.cache.Cache;
import androidx.media3.datasource.cache.CacheDataSource;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import okhttp3.OkHttpClient;

/**
 * ExoPlayer MediaSource 构建助手。
 * <p>
 * 磁盘缓存统一由应用层 {@code VideoCacheManager} 注入（{@link #setCache(Cache)}），
 * 本类不再自行创建 SimpleCache，避免同一缓存目录被多个实例同时管理。
 */
public final class ExoMediaSourceHelper {
    public static final String HEADER_FORMAT = "TVBox-Format";

    /** 应用层统一缓存配置回调：设置 CacheKeyFactory / 命中统计等。 */
    public interface CacheConfigurator {
        void configure(CacheDataSource.Factory factory, Map<String, String> requestHeaders);
    }

    /** 上游网络读取回调：onUpstreamOpen 表示缓存未完全命中、需要回源。 */
    public interface ReadListener {
        void onBytesRead(long bytes);

        void onUpstreamOpen();
    }

    private static ExoMediaSourceHelper sInstance;

    private final Context mAppContext;
    private OkHttpClient mClient;
    private volatile Cache mCache;
    private volatile CacheConfigurator mCacheConfigurator;
    private volatile ReadListener mReadListener;

    private ExoMediaSourceHelper(Context context) {
        mAppContext = context.getApplicationContext();
    }

    public static ExoMediaSourceHelper getInstance(Context context) {
        if (sInstance == null) {
            synchronized (ExoMediaSourceHelper.class) {
                if (sInstance == null) {
                    sInstance = new ExoMediaSourceHelper(context);
                }
            }
        }
        return sInstance;
    }

    public synchronized void setOkClient(OkHttpClient client) {
        mClient = client;
    }

    public MediaSource getMediaSource(String uri) {
        return getMediaSource(uri, null, false);
    }

    public MediaSource getMediaSource(String uri, Map<String, String> headers) {
        return getMediaSource(uri, headers, false);
    }

    public MediaSource getMediaSource(String uri, boolean isCache) {
        return getMediaSource(uri, null, isCache);
    }

    public MediaSource getMediaSource(String uri, Map<String, String> headers, boolean isCache) {
        return getMediaSource(uri, headers, isCache, inferContentType(uri, headers));
    }

    public MediaSource getHlsMediaSource(String uri, Map<String, String> headers) {
        return getHlsMediaSource(uri, headers, false);
    }

    public MediaSource getHlsMediaSource(String uri, Map<String, String> headers, boolean isCache) {
        return getMediaSource(uri, headers, isCache, C.TYPE_HLS);
    }

    private MediaSource getMediaSource(String uri, Map<String, String> headers, boolean isCache, int contentType) {
        Uri contentUri = Uri.parse(uri);
        if ("rtmp".equals(contentUri.getScheme())) {
            return new ProgressiveMediaSource.Factory(new RtmpDataSource.Factory())
                    .createMediaSource(MediaItem.fromUri(contentUri));
        } else if ("rtsp".equals(contentUri.getScheme())) {
            return new RtspMediaSource.Factory().createMediaSource(MediaItem.fromUri(contentUri));
        }
        DataSource.Factory upstream = getDataSourceFactory(headers);
        // 只对网络流启用磁盘缓存：本地文件/本地缓存播放不必再拷贝一份；
        // 本机环回地址（如应用自身 RemoteServer 的 http://127.0.0.1:9978/proxy?... 代理地址）也不进入缓存，
        // 否则会把本地代理当成普通视频源反复回源，触发源 JAR 重复执行（重复弹 Toast / 重复过滤广告）。
        DataSource.Factory factory = isCache && isCacheableUri(contentUri)
                ? getCacheDataSourceFactory(upstream, headers)
                : upstream;
        switch (contentType) {
            case C.TYPE_DASH:
                return new DashMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(contentUri));
            case C.TYPE_HLS:
                return new HlsMediaSource.Factory(factory)
                        .setLoadErrorHandlingPolicy(new HlsErrorHandlingPolicy())  // 设置自定义错误处理策略，跳过坏的切片
                        .createMediaSource(MediaItem.fromUri(contentUri));
            default:
            case C.TYPE_OTHER:
                return new ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(contentUri));
        }
    }

    private boolean isHttpUri(Uri uri) {
        String scheme = uri.getScheme();
        return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
    }

    private boolean isCacheableUri(Uri uri) {
        if (!isHttpUri(uri)) {
            return false;
        }
        String host = uri.getHost();
        if (host == null) {
            return true;
        }
        host = host.toLowerCase(Locale.US);
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        boolean loopback;
        if ("localhost".equals(host) || "::1".equals(host) || "0.0.0.0".equals(host)) {
            loopback = true;
        } else if (host.startsWith("127.")) {
            String[] parts = host.split("\\.");
            loopback = parts.length == 4;
            if (loopback) {
                for (String part : parts) {
                    try {
                        int value = Integer.parseInt(part);
                        if (value < 0 || value > 255) {
                            loopback = false;
                            break;
                        }
                    } catch (Throwable ignored) {
                        loopback = false;
                        break;
                    }
                }
            }
        } else {
            loopback = false;
        }
        if (!loopback) {
            return true;
        }
        String path = uri.getPath();
        if (path == null) {
            return true;
        }
        // 本机 RemoteServer /proxy?...、/proxyM3u8、/dash/... 与缓存本地代理 /video/... 一律不进入缓存
        return !(path.startsWith("/proxy")
                || path.startsWith("/proxyM3u8")
                || path.startsWith("/dash/")
                || path.startsWith("/video/"));
    }

    private int inferContentType(String fileName, Map<String, String> headers) {
        int formatType = inferFormatContentType(headers);
        if (formatType != C.TYPE_OTHER) {
            return formatType;
        }
        fileName = fileName.toLowerCase();
        if (fileName.contains(".mpd") || fileName.contains("type=mpd") || fileName.contains("type=dash") || fileName.contains("format=mpd") || fileName.contains("format=dash")) {
            return C.TYPE_DASH;
        } else if (isHlsUri(fileName)) {
            return C.TYPE_HLS;
        } else {
            return C.TYPE_OTHER;
        }
    }

    private int inferFormatContentType(Map<String, String> headers) {
        if (headers == null || !headers.containsKey(HEADER_FORMAT)) {
            return C.TYPE_OTHER;
        }
        String format = headers.get(HEADER_FORMAT);
        if (format == null) {
            return C.TYPE_OTHER;
        }
        format = format.trim().toLowerCase();
        if (format.equals("hls") || format.contains("mpegurl") || format.contains("m3u8")) {
            return C.TYPE_HLS;
        }
        if (format.equals("dash") || format.equals("mpd") || format.contains("dash+xml")) {
            return C.TYPE_DASH;
        }
        return C.TYPE_OTHER;
    }

    private boolean isHlsUri(String uri) {
        if (isAudioUri(uri)) {
            return false;
        }
        if (uri.contains("m3u8") || uri.contains("type=hls") || uri.contains("format=hls")) {
            return true;
        }
        Uri parsedUri = Uri.parse(uri);
        String path = parsedUri.getPath();
        if (path == null) {
            return false;
        }
        path = path.toLowerCase();
        return path.endsWith("/live.php") || path.contains("/live/");
    }

    private boolean isAudioUri(String uri) {
        Uri parsedUri = Uri.parse(uri);
        String path = parsedUri.getPath();
        if (path == null) {
            path = uri;
        }
        path = path.toLowerCase();
        return path.endsWith(".mp3")
                || path.endsWith(".m4a")
                || path.endsWith(".aac")
                || path.endsWith(".flac")
                || path.endsWith(".wav")
                || path.endsWith(".ogg")
                || path.endsWith(".opus")
                || path.endsWith(".amr");
    }

    private DataSource.Factory getCacheDataSourceFactory(DataSource.Factory upstream, Map<String, String> headers) {
        Cache cache = mCache;
        if (cache == null) {
            // 缓存未注入/初始化失败时降级为直连，不能影响正常播放
            return upstream;
        }
        DataSource.Factory countedUpstream = new CountingDataSourceFactory(upstream, mReadListener);
        CacheDataSource.Factory factory = new CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(countedUpstream)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR);
        CacheConfigurator configurator = mCacheConfigurator;
        if (configurator != null) {
            try {
                configurator.configure(factory, headers == null ? new HashMap<String, String>() : headers);
            } catch (Throwable ignored) {
            }
        }
        return factory;
    }

    /**
     * 每次播放按当次 headers 创建独立的上游工厂，避免切换视频/清晰度时共享工厂的 header 相互覆盖。
     */
    private DataSource.Factory getDataSourceFactory(Map<String, String> headers) {
        String userAgent = null;
        Map<String, String> requestHeaders = new HashMap<>();
        if (headers != null && headers.size() > 0) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();
                if (TextUtils.isEmpty(key) || TextUtils.isEmpty(value)) {
                    continue;
                }
                if (HEADER_FORMAT.equalsIgnoreCase(key)) {
                    continue;
                }
                if ("User-Agent".equalsIgnoreCase(key)) {
                    userAgent = value.trim();
                } else {
                    requestHeaders.put(key, value.trim());
                }
            }
        }
        OkHttpDataSource.Factory httpFactory = new OkHttpDataSource.Factory(getOkClient());
        httpFactory.setUserAgent(userAgent);
        httpFactory.setDefaultRequestProperties(requestHeaders);
        return new androidx.media3.datasource.DefaultDataSource.Factory(mAppContext, httpFactory);
    }

    private synchronized OkHttpClient getOkClient() {
        if (mClient == null) {
            mClient = new OkHttpClient.Builder().build();
        }
        return mClient;
    }

    public synchronized void setCache(Cache cache) {
        this.mCache = cache;
    }

    public Cache getCache() {
        return mCache;
    }

    public void setCacheConfigurator(CacheConfigurator configurator) {
        this.mCacheConfigurator = configurator;
    }

    public void setReadListener(ReadListener listener) {
        this.mReadListener = listener;
    }

    /** 统计上游网络读取字节（缓存命中不会经过上游，因此只统计回源流量）。 */
    private static final class CountingDataSourceFactory implements DataSource.Factory {
        private final DataSource.Factory delegate;
        private final ReadListener listener;

        CountingDataSourceFactory(DataSource.Factory delegate, ReadListener listener) {
            this.delegate = delegate;
            this.listener = listener;
        }

        @Override
        public DataSource createDataSource() {
            return new CountingDataSource(delegate.createDataSource(), listener);
        }
    }

    private static final class CountingDataSource implements DataSource {
        private final DataSource delegate;
        private final ReadListener listener;

        CountingDataSource(DataSource delegate, ReadListener listener) {
            this.delegate = delegate;
            this.listener = listener;
        }

        @Override
        public void addTransferListener(TransferListener transferListener) {
            delegate.addTransferListener(transferListener);
        }

        @Override
        public long open(DataSpec dataSpec) throws java.io.IOException {
            if (listener != null) {
                listener.onUpstreamOpen();
            }
            return delegate.open(dataSpec);
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws java.io.IOException {
            int read = delegate.read(buffer, offset, length);
            if (read > 0 && listener != null) {
                listener.onBytesRead(read);
            }
            return read;
        }

        @Override
        public Uri getUri() {
            return delegate.getUri();
        }

        @Override
        public void close() throws java.io.IOException {
            delegate.close();
        }

        @Override
        public Map<String, List<String>> getResponseHeaders() {
            return delegate.getResponseHeaders();
        }
    }
}
