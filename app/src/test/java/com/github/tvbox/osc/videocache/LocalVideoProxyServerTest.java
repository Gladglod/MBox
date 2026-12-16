package com.github.tvbox.osc.videocache;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class LocalVideoProxyServerTest {

    private File root;
    private TestHttpServer upstream;
    private byte[] content;
    private BlockCacheDataSource ds;
    private VideoCacheStats stats;
    private LocalVideoProxyServer proxy;

    @Before
    public void setUp() throws Exception {
        root = new File(System.getProperty("java.io.tmpdir"), "vcache-proxy-" + System.nanoTime());
        assertTrue(root.mkdirs());
        content = new byte[8192];
        for (int i = 0; i < content.length; i++) {
            content[i] = (byte) ((i * 13 + i / 97) & 0xFF);
        }
        upstream = new TestHttpServer(content);
        VideoCacheConfig config = VideoCacheConfig.builder(root)
                .blockSize(1024)
                .maxRetries(2)
                .cacheTtlMs(0)
                .build();
        stats = new VideoCacheStats();
        BlockCacheStorage storage = new BlockCacheStorage(new File(root, "ijk"), 1024);
        ds = new BlockCacheDataSource(BlockCacheDataSource.buildClient(config), storage, config, stats);
        proxy = new LocalVideoProxyServer(ds);
        proxy.ensureStarted();
    }

    @After
    public void tearDown() {
        if (proxy != null) {
            proxy.stop();
        }
        if (upstream != null) {
            upstream.close();
        }
        deleteRecursively(root);
    }

    private String register() {
        return proxy.registerTarget(upstream.url("/video.mp4"), null);
    }

    private static final class Resp {
        int code;
        byte[] body;
        String contentRange;
        String contentLength;
        String acceptRanges;
    }

    private static Resp request(String url, String range, String method) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        conn.setRequestMethod(method);
        conn.setInstanceFollowRedirects(false);
        if (range != null) {
            conn.setRequestProperty("Range", range);
        }
        Resp resp = new Resp();
        resp.code = conn.getResponseCode();
        resp.contentRange = conn.getHeaderField("Content-Range");
        resp.contentLength = conn.getHeaderField("Content-Length");
        resp.acceptRanges = conn.getHeaderField("Accept-Ranges");
        InputStream in = resp.code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (in != null) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            in.close();
            resp.body = out.toByteArray();
        } else {
            resp.body = new byte[0];
        }
        conn.disconnect();
        return resp;
    }

    @Test
    public void fullRequestReturns200WithRangeHeaders() throws Exception {
        String proxyUrl = register();
        Resp resp = request(proxyUrl, null, "GET");
        assertEquals(200, resp.code);
        assertEquals(String.valueOf(content.length), resp.contentLength);
        assertEquals("bytes", resp.acceptRanges);
        assertArrayEquals(content, resp.body);
        assertTrue(ds.getStorage().getTotalSize() == content.length);
    }

    @Test
    public void rangeRequestReturns206AndCorrectSlice() throws Exception {
        String proxyUrl = register();
        Resp resp = request(proxyUrl, "bytes=100-199", "GET");
        assertEquals(206, resp.code);
        assertEquals("bytes 100-199/8192", resp.contentRange);
        assertEquals("100", resp.contentLength);
        assertEquals("bytes", resp.acceptRanges);
        assertArrayEquals(Arrays.copyOfRange(content, 100, 200), resp.body);
    }

    @Test
    public void openEndedAndSuffixRangesWork() throws Exception {
        String proxyUrl = register();
        Resp open = request(proxyUrl, "bytes=8000-", "GET");
        assertEquals(206, open.code);
        assertEquals("bytes 8000-8191/8192", open.contentRange);
        assertArrayEquals(Arrays.copyOfRange(content, 8000, 8192), open.body);

        Resp suffix = request(proxyUrl, "bytes=-50", "GET");
        assertEquals(206, suffix.code);
        assertEquals("bytes 8142-8191/8192", suffix.contentRange);
        assertArrayEquals(Arrays.copyOfRange(content, 8142, 8192), suffix.body);
    }

    @Test
    public void unsatisfiableRangeReturns416() throws Exception {
        String proxyUrl = register();
        Resp resp = request(proxyUrl, "bytes=999999-", "GET");
        assertEquals(416, resp.code);
        assertEquals("bytes */8192", resp.contentRange);
        assertEquals("bytes", resp.acceptRanges);
        assertEquals(0, resp.body.length);
    }

    @Test
    public void headRequestReturnsHeadersWithoutBody() throws Exception {
        String proxyUrl = register();
        Resp resp = request(proxyUrl, null, "HEAD");
        assertEquals(200, resp.code);
        assertEquals(String.valueOf(content.length), resp.contentLength);
        assertEquals(0, resp.body.length);
        assertEquals(1, upstream.dataRequests.get()); // 仅元数据探测，不下载视频块
    }

    @Test
    public void unknownKeyReturns404() throws Exception {
        register();
        String url = "http://127.0.0.1:" + proxy.getPort() + "/video/" + "0000" + "/video.mp4";
        Resp resp = request(url, null, "GET");
        assertEquals(404, resp.code);
    }

    @Test
    public void cachedRangeIsServedFromDiskWithoutUpstream() throws Exception {
        String proxyUrl = register();
        Resp first = request(proxyUrl, "bytes=0-8191", "GET");
        assertEquals(206, first.code);
        assertArrayEquals(content, first.body);

        upstream.resetCounters();
        Resp second = request(proxyUrl, "bytes=3000-3999", "GET");
        assertEquals(206, second.code);
        assertEquals("bytes 3000-3999/8192", second.contentRange);
        assertArrayEquals(Arrays.copyOfRange(content, 3000, 4000), second.body);
        assertEquals(0, upstream.dataRequests.get());
        assertTrue(stats.getHits() > 0);
    }

    @Test
    public void serverWithoutRangeSupportStillServes206ToPlayer() throws Exception {
        upstream.supportRange = false;
        String proxyUrl = register();
        Resp resp = request(proxyUrl, "bytes=2000-2999", "GET");
        assertEquals(206, resp.code);
        assertEquals("bytes 2000-2999/8192", resp.contentRange);
        assertEquals("1000", resp.contentLength);
        assertArrayEquals(Arrays.copyOfRange(content, 2000, 3000), resp.body);

        upstream.resetCounters();
        Resp cached = request(proxyUrl, "bytes=2000-2999", "GET");
        assertEquals(206, cached.code);
        assertArrayEquals(Arrays.copyOfRange(content, 2000, 3000), cached.body);
        assertEquals(0, upstream.dataRequests.get());
    }

    @Test
    public void clientDisconnectReleasesCacheStream() throws Exception {
        String proxyUrl = register();
        HttpURLConnection conn = (HttpURLConnection) new URL(proxyUrl).openConnection();
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        InputStream in = conn.getInputStream();
        byte[] small = new byte[64];
        int read = 0;
        while (read < small.length) {
            int n = in.read(small, read, small.length - read);
            if (n < 0) {
                break;
            }
            read += n;
        }
        assertTrue(read > 0);
        conn.disconnect();
        in.close();

        String key = VideoCacheKey.generate(upstream.url("/video.mp4"), null);
        BlockCacheEntry entry = ds.getStorage().getEntry(key);
        assertNotNull(entry);
        long deadline = System.currentTimeMillis() + 3000;
        while (entry.isActive() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertFalse("cache stream should be released after client disconnect", entry.isActive());
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        file.delete();
    }
}
