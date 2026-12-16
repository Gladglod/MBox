package com.github.tvbox.osc.videocache;

import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import fi.iki.elonen.NanoHTTPD;

/**
 * 测试用本地 HTTP 视频服务器（基于 NanoHTTPD）：支持 Range(206/416)、忽略 Range(200)、重定向、
 * 鉴权 Token、模拟连接中断。
 */
final class TestHttpServer implements Closeable {

    private final NanoHTTPD server;
    final byte[] content;
    final int port;

    volatile boolean supportRange = true;
    volatile int dropRemaining = 0;
    volatile int dropAfterBytes = 0;
    volatile Map<String, byte[]> tokenContents = Collections.emptyMap();
    volatile Map<String, String> textResources = Collections.emptyMap();

    final AtomicInteger dataRequests = new AtomicInteger();
    final List<String> rangeHeaders = Collections.synchronizedList(new ArrayList<String>());
    final List<String> authHeaders = Collections.synchronizedList(new ArrayList<String>());

    TestHttpServer(byte[] content) throws IOException {
        this.content = content;
        this.server = new NanoHTTPD("127.0.0.1", 0) {
            @Override
            public NanoHTTPD.Response serve(IHTTPSession session) {
                return handle(session);
            }
        };
        this.server.start(5000, true);
        this.port = server.getListeningPort();
    }

    String url(String path) {
        return "http://127.0.0.1:" + port + path;
    }

    void resetCounters() {
        dataRequests.set(0);
        rangeHeaders.clear();
        authHeaders.clear();
    }

    @Override
    public void close() {
        server.stop();
    }

    private NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session) {
        try {
            String path = session.getUri();
            Map<String, String> headers = session.getHeaders();
            String range = headers.get("range");
            String auth = headers.get("authorization");
            if (range != null) {
                rangeHeaders.add(range);
            }
            if (auth != null) {
                authHeaders.add(auth);
            }
            if (path != null && path.startsWith("/redirect")) {
                NanoHTTPD.Response redirect = NanoHTTPD.newFixedLengthResponse(
                        NanoHTTPD.Response.Status.FOUND, "text/plain", "");
                redirect.addHeader("Location", "/video.mp4");
                return redirect;
            }
            if (path != null && textResources.containsKey(path)) {
                dataRequests.incrementAndGet();
                String text = textResources.get(path);
                byte[] bytes = text.getBytes("UTF-8");
                return NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.OK,
                        "application/octet-stream", new ByteArrayInputStream(bytes), bytes.length);
            }
            byte[] body = content;
            if (!tokenContents.isEmpty()) {
                String token = auth == null ? "" : auth;
                byte[] selected = tokenContents.get(token);
                if (selected == null) {
                    return NanoHTTPD.newFixedLengthResponse(
                            NanoHTTPD.Response.Status.UNAUTHORIZED, "text/plain", "unauthorized");
                }
                body = selected;
            }
            dataRequests.incrementAndGet();
            long total = body.length;
            int start = 0;
            int end = body.length - 1;
            int code = 200;
            if (range != null && supportRange) {
                HttpRange.Range resolved = HttpRange.resolve(range, total);
                if (resolved != null && resolved.unsatisfiable) {
                    NanoHTTPD.Response resp = NanoHTTPD.newFixedLengthResponse(
                            NanoHTTPD.Response.Status.RANGE_NOT_SATISFIABLE, "text/plain", "");
                    resp.addHeader("Content-Range", "bytes */" + total);
                    resp.addHeader("Accept-Ranges", "bytes");
                    return resp;
                }
                if (resolved != null) {
                    code = 206;
                    start = (int) resolved.start;
                    end = (int) resolved.end;
                }
            }
            int length = body.length == 0 ? 0 : end - start + 1;
            boolean drop = false;
            boolean probe = "bytes=0-0".equals(range);
            if (!probe && dropRemaining > 0) {
                synchronized (this) {
                    if (dropRemaining > 0) {
                        dropRemaining--;
                        drop = true;
                    }
                }
            }
            InputStream stream = new ByteArrayInputStream(body, start, length);
            if (drop) {
                stream = new FailingInputStream(body, start, Math.min(length, Math.max(1, dropAfterBytes)), length);
            }
            NanoHTTPD.Response resp = NanoHTTPD.newFixedLengthResponse(
                    code == 206 ? NanoHTTPD.Response.Status.PARTIAL_CONTENT : NanoHTTPD.Response.Status.OK,
                    "video/mp4", stream, length);
            if (supportRange) {
                resp.addHeader("Accept-Ranges", "bytes");
            }
            if (code == 206) {
                resp.addHeader("Content-Range", "bytes " + start + "-" + end + "/" + total);
            }
            return resp;
        } catch (Throwable th) {
            return NanoHTTPD.newFixedLengthResponse(
                    NanoHTTPD.Response.Status.INTERNAL_ERROR, "text/plain", String.valueOf(th));
        }
    }

    /** 写出 limit 字节后抛 IOException，模拟连接中断。 */
    private static final class FailingInputStream extends InputStream {
        private final byte[] data;
        private final int start;
        private final int limit;
        private final int declaredLength;
        private int pos;

        FailingInputStream(byte[] data, int start, int limit, int declaredLength) {
            this.data = data;
            this.start = start;
            this.limit = limit;
            this.declaredLength = declaredLength;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n < 0 ? -1 : (one[0] & 0xFF);
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (pos >= limit) {
                if (pos < declaredLength) {
                    throw new IOException("simulated connection drop");
                }
                return -1;
            }
            int n = Math.min(len, limit - pos);
            System.arraycopy(data, start + pos, b, off, n);
            pos += n;
            return n;
        }
    }
}
