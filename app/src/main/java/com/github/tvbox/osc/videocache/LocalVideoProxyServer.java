package com.github.tvbox.osc.videocache;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import fi.iki.elonen.NanoHTTPD;

/**
 * 本地 HTTP 代理服务器（IjkPlayer 专用）。
 * <p>
 * IjkPlayer 播放形如 {@code http://127.0.0.1:<port>/video/<cacheKey>/video.mp4} 的本地地址，
 * 代理负责解析 Range、返回 200/206/416，并通过 {@link BlockCacheDataSource} 实现缓存优先读取与边下边播。
 * 原始 URL 与鉴权请求头只保存在内存映射中，不进入 URL、日志和磁盘索引。
 */
public final class LocalVideoProxyServer extends NanoHTTPD {

    private static final String PATH_PREFIX = "/video/";

    private final BlockCacheDataSource dataSource;
    private final Map<String, ProxyTarget> targets = new ConcurrentHashMap<>();

    public LocalVideoProxyServer(BlockCacheDataSource dataSource) {
        super("127.0.0.1", 0);
        this.dataSource = dataSource;
    }

    public synchronized void ensureStarted() throws IOException {
        if (!isAlive()) {
            start(5000, true);
        }
    }

    public int getPort() {
        return getListeningPort();
    }

    /**
     * 注册一个代理目标并返回本地播放地址。同一 URL + 请求头会复用同一个 key 与地址。
     */
    public String registerTarget(String url, Map<String, String> headers) {
        String key = VideoCacheKey.generate(url, headers);
        ProxyTarget target = new ProxyTarget(key, url, headers);
        targets.put(key, target);
        return "http://127.0.0.1:" + getListeningPort() + PATH_PREFIX + key + "/video." + target.extension;
    }

    public void unregisterTarget(String key) {
        if (key != null) {
            targets.remove(key);
        }
    }

    public void clearTargets() {
        targets.clear();
    }

    public boolean isRegistered(String key) {
        return key != null && targets.containsKey(key);
    }

    @Override
    public Response serve(IHTTPSession session) {
        String uri = session.getUri();
        if (uri == null || !uri.startsWith(PATH_PREFIX)) {
            return text(Response.Status.NOT_FOUND, "Not Found");
        }
        String rest = uri.substring(PATH_PREFIX.length());
        int slash = rest.indexOf('/');
        String key = slash >= 0 ? rest.substring(0, slash) : rest;
        ProxyTarget target = targets.get(key);
        if (target == null) {
            return text(Response.Status.NOT_FOUND, "Not Found");
        }
        Method method = session.getMethod();
        if (method != Method.GET && method != Method.HEAD) {
            return text(Response.Status.METHOD_NOT_ALLOWED, "Method Not Allowed");
        }
        String mime = guessMimeType(target.extension);
        try {
            BlockCacheEntry entry = dataSource.getOrCreateEntry(target.url, target.headers, key, null);
            long totalLength = dataSource.ensureMetadata(entry, target.url, target.headers);
            String contentType = entry.getContentType();
            if (contentType != null && !contentType.isEmpty()) {
                mime = contentType;
            }
            String rangeHeader = session.getHeaders().get("range");
            if (totalLength >= 0) {
                HttpRange.Range range = HttpRange.resolve(rangeHeader, totalLength);
                if (range != null && range.unsatisfiable) {
                    Response resp = text(Response.Status.RANGE_NOT_SATISFIABLE, "");
                    resp.addHeader("Content-Range", HttpRange.unsatisfiableContentRange(totalLength));
                    resp.addHeader("Accept-Ranges", "bytes");
                    return resp;
                }
                long start = 0;
                long end = totalLength - 1;
                boolean partial = false;
                if (range != null) {
                    start = range.start;
                    end = range.end;
                    partial = true;
                }
                long length = totalLength == 0 ? 0 : (end - start + 1);
                Response.Status status = partial ? Response.Status.PARTIAL_CONTENT : Response.Status.OK;
                InputStream stream;
                if (method == Method.HEAD || length == 0) {
                    stream = new ByteArrayInputStream(new byte[0]);
                } else {
                    stream = dataSource.open(new VideoCacheDataSource.ReadRequest(
                            target.url, target.headers, key, start, length));
                }
                Response resp = newFixedLengthResponse(status, mime, stream, length);
                resp.addHeader("Accept-Ranges", "bytes");
                if (partial) {
                    resp.addHeader("Content-Range", HttpRange.contentRange(start, end, totalLength));
                }
                return resp;
            } else {
                // 无法确定总长度：返回 chunked 200 顺序流（忽略 Range）
                InputStream stream;
                if (method == Method.HEAD) {
                    stream = new ByteArrayInputStream(new byte[0]);
                    Response resp = newFixedLengthResponse(Response.Status.OK, mime, stream, 0);
                    resp.addHeader("Accept-Ranges", "none");
                    return resp;
                }
                stream = dataSource.open(new VideoCacheDataSource.ReadRequest(
                        target.url, target.headers, key, 0, -1));
                Response resp = newChunkedResponse(Response.Status.OK, mime, stream);
                resp.addHeader("Accept-Ranges", "none");
                return resp;
            }
        } catch (IOException e) {
            CacheLog.w("proxy stream error key=" + key, e);
            return text(BAD_GATEWAY, "Bad Gateway");
        } catch (Throwable th) {
            CacheLog.w("proxy error key=" + key, th);
            return text(Response.Status.INTERNAL_ERROR, "Internal Server Error");
        }
    }

    private static final Response.IStatus BAD_GATEWAY = new Response.IStatus() {
        @Override
        public String getDescription() {
            return "502 Bad Gateway";
        }

        @Override
        public int getRequestStatus() {
            return 502;
        }
    };

    private static Response text(Response.IStatus status, String message) {
        return newFixedLengthResponse(status, "text/plain; charset=utf-8", message);
    }

    private static String guessMimeType(String extension) {
        if (extension == null) {
            return "video/mp4";
        }
        String ext = extension.toLowerCase(Locale.US);
        if ("mp4".equals(ext) || "m4v".equals(ext)) {
            return "video/mp4";
        }
        if ("mkv".equals(ext)) {
            return "video/x-matroska";
        }
        if ("webm".equals(ext)) {
            return "video/webm";
        }
        if ("avi".equals(ext)) {
            return "video/x-msvideo";
        }
        if ("mov".equals(ext)) {
            return "video/quicktime";
        }
        if ("ts".equals(ext)) {
            return "video/mp2t";
        }
        if ("flv".equals(ext)) {
            return "video/x-flv";
        }
        if ("m3u8".equals(ext)) {
            return "application/vnd.apple.mpegurl";
        }
        if ("mpd".equals(ext)) {
            return "application/dash+xml";
        }
        return "application/octet-stream";
    }

    private static String extractExtension(String url) {
        try {
            String path = VideoCacheKey.sanitizeUrl(url);
            int q = path.indexOf('?');
            if (q >= 0) {
                path = path.substring(0, q);
            }
            int slash = path.lastIndexOf('/');
            int dot = path.lastIndexOf('.');
            if (dot > slash && dot < path.length() - 1) {
                String ext = path.substring(dot + 1);
                if (ext.matches("[A-Za-z0-9]{1,5}")) {
                    return ext.toLowerCase(Locale.US);
                }
            }
        } catch (Throwable ignored) {
        }
        return "mp4";
    }

    private static final class ProxyTarget {
        final String key;
        final String url;
        final Map<String, String> headers;
        final String extension;

        ProxyTarget(String key, String url, Map<String, String> headers) {
            this.key = key;
            this.url = url;
            this.headers = headers == null || headers.isEmpty()
                    ? Collections.<String, String>emptyMap()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
            this.extension = extractExtension(url);
        }
    }
}
