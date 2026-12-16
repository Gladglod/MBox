package com.github.tvbox.osc.videocache;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class BlockCacheDataSourceTest {

    private File root;
    private TestHttpServer server;
    private byte[] content;

    @Before
    public void setUp() throws Exception {
        root = new File(System.getProperty("java.io.tmpdir"), "vcache-ds-" + System.nanoTime());
        assertTrue(root.mkdirs());
        content = pattern(8192, 7);
        server = new TestHttpServer(content);
    }

    @After
    public void tearDown() {
        if (server != null) {
            server.close();
        }
        deleteRecursively(root);
    }

    private static byte[] pattern(int size, int seed) {
        byte[] data = new byte[size];
        for (int i = 0; i < size; i++) {
            data[i] = (byte) ((i * 31 + seed * 17 + i / 251) & 0xFF);
        }
        return data;
    }

    private VideoCacheConfig config(int blockSize, int maxRetries) {
        return VideoCacheConfig.builder(root)
                .blockSize(blockSize)
                .maxRetries(maxRetries)
                .cacheTtlMs(0)
                .build();
    }

    private BlockCacheDataSource dataSource(VideoCacheConfig config, VideoCacheStats stats) {
        BlockCacheStorage storage = new BlockCacheStorage(new File(root, "ijk"), config.getBlockSize());
        return new BlockCacheDataSource(BlockCacheDataSource.buildClient(config), storage, config, stats);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static byte[] readRange(BlockCacheDataSource ds, String url, Map<String, String> headers,
                                    String key, long start, long length) throws IOException {
        InputStream in = ds.open(new VideoCacheDataSource.ReadRequest(url, headers, key, start, length));
        return readAll(in);
    }

    @Test
    public void firstPlayCreatesDiskCacheAndSecondPlayHitsCache() throws Exception {
        VideoCacheConfig config = config(1024, 2);
        VideoCacheStats stats = new VideoCacheStats();
        BlockCacheDataSource ds = dataSource(config, stats);
        String url = server.url("/video.mp4");
        String key = VideoCacheKey.generate(url, null);

        byte[] first = readRange(ds, url, null, key, 0, content.length);
        assertArrayEquals(content, first);
        assertEquals(content.length, ds.getStorage().getTotalSize());
        BlockCacheEntry entry = ds.getStorage().getEntry(key);
        assertNotNull(entry);
        assertTrue(entry.isComplete());
        assertEquals(8, entry.getCachedBlockCount());
        assertTrue(new File(entry.getDir(), "meta.json").exists());
        assertTrue(new File(entry.getDir(), "data.bin").exists());
        assertEquals(0, stats.getHits());
        assertEquals(8, stats.getMisses());
        assertEquals(9, server.dataRequests.get()); // 1 次探测 + 8 个块

        server.resetCounters();
        long cacheBytesBefore = stats.getCacheBytesServed();
        byte[] second = readRange(ds, url, null, key, 0, content.length);
        assertArrayEquals(content, second);
        assertEquals(0, server.dataRequests.get());
        assertEquals(8, stats.getHits());
        assertEquals(cacheBytesBefore + content.length, stats.getCacheBytesServed());
        assertEquals(0.5d, stats.getHitRate(), 0.0001d);
    }

    @Test
    public void seekToCachedRangeReadsDiskDirectly() throws Exception {
        VideoCacheConfig config = config(1024, 2);
        VideoCacheStats stats = new VideoCacheStats();
        BlockCacheDataSource ds = dataSource(config, stats);
        String url = server.url("/video.mp4");
        String key = VideoCacheKey.generate(url, null);
        readRange(ds, url, null, key, 0, content.length);

        server.resetCounters();
        long hitsBefore = stats.getHits();
        byte[] slice = readRange(ds, url, null, key, 5000, 700);
        assertArrayEquals(Arrays.copyOfRange(content, 5000, 5700), slice);
        assertEquals(0, server.dataRequests.get());
        assertTrue(stats.getHits() > hitsBefore);
    }

    @Test
    public void seekToUncachedRangeFetchesOnlyNeededBlocks() throws Exception {
        VideoCacheConfig config = config(1024, 2);
        VideoCacheStats stats = new VideoCacheStats();
        BlockCacheDataSource ds = dataSource(config, stats);
        String url = server.url("/video.mp4");
        String key = VideoCacheKey.generate(url, null);

        byte[] slice = readRange(ds, url, null, key, 6000, 500);
        assertArrayEquals(Arrays.copyOfRange(content, 6000, 6500), slice);
        BlockCacheEntry entry = ds.getStorage().getEntry(key);
        assertNotNull(entry);
        assertTrue(entry.isBlockCached(5));
        assertTrue(entry.isBlockCached(6));
        assertFalse(entry.isBlockCached(0));
        assertEquals(2048, entry.getCachedBytes());
        assertEquals(3, server.dataRequests.get()); // 探测 + 块5 + 块6
        assertTrue(server.rangeHeaders.contains("bytes=5120-6143"));
        assertTrue(server.rangeHeaders.contains("bytes=6144-7167"));
        assertTrue(stats.getMisses() >= 2);
    }

    @Test
    public void consecutiveSeeksKeepDataConsistent() throws Exception {
        VideoCacheConfig config = config(1024, 2);
        VideoCacheStats stats = new VideoCacheStats();
        BlockCacheDataSource ds = dataSource(config, stats);
        String url = server.url("/video.mp4");
        String key = VideoCacheKey.generate(url, null);

        long[][] ranges = {
                {7000, 300}, {100, 200}, {4000, 1500}, {500, 900},
                {8100, 92}, {0, 1024}, {2048, 1024}, {1024, 1024}
        };
        for (long[] r : ranges) {
            byte[] slice = readRange(ds, url, null, key, r[0], r[1]);
            assertArrayEquals("range " + Arrays.toString(r),
                    Arrays.copyOfRange(content, (int) r[0], (int) (r[0] + r[1])), slice);
        }
        // 最终全量读取，验证没有块数据错乱
        byte[] all = readRange(ds, url, null, key, 0, content.length);
        assertArrayEquals(content, all);
        assertTrue(ds.getStorage().getEntry(key).isComplete());
    }

    @Test
    public void networkDisconnectThenResumePlayback() throws Exception {
        VideoCacheConfig config = config(1024, 0);
        VideoCacheStats stats = new VideoCacheStats();
        BlockCacheDataSource ds = dataSource(config, stats);
        String url = server.url("/video.mp4");
        String key = VideoCacheKey.generate(url, null);
        server.dropRemaining = 1;
        server.dropAfterBytes = 300;

        try {
            readRange(ds, url, null, key, 0, content.length);
            fail("expected IOException when connection drops");
        } catch (IOException expected) {
            // 模拟网络中断
        }
        BlockCacheEntry entry = ds.getStorage().getEntry(key);
        assertNotNull(entry);
        assertEquals(8192, entry.getTotalLength());
        assertFalse(entry.isComplete());
        assertEquals(0, entry.getCachedBytes());

        // 网络恢复后继续播放
        server.dropRemaining = 0;
        byte[] all = readRange(ds, url, null, key, 0, content.length);
        assertArrayEquals(content, all);
        assertTrue(entry.isComplete());
        assertEquals(8192, entry.getCachedBytes());
    }

    @Test
    public void serverWithoutRangeSupportStillWorksAndCachesSequentially() throws Exception {
        server.supportRange = false;
        VideoCacheConfig config = config(1024, 2);
        VideoCacheStats stats = new VideoCacheStats();
        BlockCacheDataSource ds = dataSource(config, stats);
        String url = server.url("/video.mp4");
        String key = VideoCacheKey.generate(url, null);

        byte[] all = readRange(ds, url, null, key, 0, content.length);
        assertArrayEquals(content, all);
        BlockCacheEntry entry = ds.getStorage().getEntry(key);
        assertNotNull(entry);
        assertFalse(entry.isRangeSupported());
        assertTrue(entry.isComplete());
        assertEquals(8192, entry.getCachedBytes());
        // 不支持 Range 时只应使用一条顺序连接（1 次探测 + 1 次顺序流）
        assertEquals(2, server.dataRequests.get());

        server.resetCounters();
        byte[] cachedSlice = readRange(ds, url, null, key, 3000, 1200);
        assertArrayEquals(Arrays.copyOfRange(content, 3000, 4200), cachedSlice);
        assertEquals(0, server.dataRequests.get());
    }

    @Test
    public void serverWithoutRangeSupportHandlesColdSeekCorrectly() throws Exception {
        server.supportRange = false;
        VideoCacheConfig config = config(1024, 2);
        VideoCacheStats stats = new VideoCacheStats();
        BlockCacheDataSource ds = dataSource(config, stats);
        String url = server.url("/video.mp4");
        String key = VideoCacheKey.generate(url, null);

        byte[] slice = readRange(ds, url, null, key, 5120, 1024);
        assertArrayEquals(Arrays.copyOfRange(content, 5120, 6144), slice);
        BlockCacheEntry entry = ds.getStorage().getEntry(key);
        assertNotNull(entry);
        assertFalse(entry.isRangeSupported());
        assertTrue(entry.isBlockCached(5));
        assertFalse(entry.isBlockCached(0));
    }

    @Test
    public void followsHttpRedirects() throws Exception {
        VideoCacheConfig config = config(1024, 2);
        VideoCacheStats stats = new VideoCacheStats();
        BlockCacheDataSource ds = dataSource(config, stats);
        String url = server.url("/redirect");
        String key = VideoCacheKey.generate(url, null);

        byte[] all = readRange(ds, url, null, key, 0, content.length);
        assertArrayEquals(content, all);
        assertTrue(ds.getStorage().getEntry(key).isComplete());
    }

    @Test
    public void authTokenIsolationAndNoPlaintextLeak() throws Exception {
        byte[] contentA = pattern(4096, 11);
        byte[] contentB = pattern(4096, 29);
        Map<String, byte[]> tokens = new HashMap<>();
        tokens.put("Bearer tokenA-secret", contentA);
        tokens.put("Bearer tokenB-secret", contentB);
        server.tokenContents = tokens;

        Map<String, String> headersA = new HashMap<>();
        headersA.put("Authorization", "Bearer tokenA-secret");
        Map<String, String> headersB = new HashMap<>();
        headersB.put("Authorization", "Bearer tokenB-secret");
        String url = server.url("/auth.mp4?token=query-secret");
        String keyA = VideoCacheKey.generate(url, headersA);
        String keyB = VideoCacheKey.generate(url, headersB);
        assertNotEquals(keyA, keyB);

        VideoCacheConfig config = config(1024, 1);
        VideoCacheStats stats = new VideoCacheStats();
        BlockCacheDataSource ds = dataSource(config, stats);

        byte[] a = readRange(ds, url, headersA, keyA, 0, contentA.length);
        byte[] b = readRange(ds, url, headersB, keyB, 0, contentB.length);
        assertArrayEquals(contentA, a);
        assertArrayEquals(contentB, b);

        // 磁盘索引/元数据中不得出现明文 Token 与 query 参数
        List<File> files = new ArrayList<>();
        collectFiles(new File(root, "ijk"), files);
        assertFalse(files.isEmpty());
        for (File f : files) {
            String text = new String(readFileBytes(f), "ISO-8859-1");
            assertFalse("token leaked in " + f.getName(), text.contains("tokenA-secret"));
            assertFalse("token leaked in " + f.getName(), text.contains("tokenB-secret"));
            assertFalse("query leaked in " + f.getName(), text.contains("query-secret"));
        }

        // 错误鉴权不能命中他人缓存
        Map<String, String> badHeaders = new HashMap<>();
        badHeaders.put("Authorization", "Bearer invalid");
        String badKey = VideoCacheKey.generate(url, badHeaders);
        try {
            readRange(ds, url, badHeaders, badKey, 0, 1024);
            fail("expected IOException for 401");
        } catch (IOException expected) {
            // 401 回源失败
        }
    }

    @Test
    public void concurrentReadsDoNotDuplicateDownloads() throws Exception {
        VideoCacheConfig config = config(1024, 2);
        final VideoCacheStats stats = new VideoCacheStats();
        final BlockCacheDataSource ds = dataSource(config, stats);
        final String url = server.url("/video.mp4");
        final String key = VideoCacheKey.generate(url, null);

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<byte[]>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(new Callable<byte[]>() {
                @Override
                public byte[] call() throws Exception {
                    return readRange(ds, url, null, key, 0, content.length);
                }
            }));
        }
        for (Future<byte[]> f : futures) {
            assertArrayEquals(content, f.get());
        }
        pool.shutdownNow();
        // 1 次探测 + 8 个块，每个块只下载一次
        assertEquals(9, server.dataRequests.get());
        assertEquals(8192, ds.getStorage().getTotalSize());
    }

    @Test
    public void cacheSurvivesAppRestart() throws Exception {
        VideoCacheConfig config = config(1024, 2);
        VideoCacheStats stats = new VideoCacheStats();
        BlockCacheDataSource ds = dataSource(config, stats);
        String url = server.url("/video.mp4");
        String key = VideoCacheKey.generate(url, null);
        byte[] first = readRange(ds, url, null, key, 0, content.length);
        assertArrayEquals(content, first);

        // 模拟应用退出重启：丢弃内存对象，用同一磁盘目录重建
        server.resetCounters();
        VideoCacheStats stats2 = new VideoCacheStats();
        BlockCacheDataSource restarted = dataSource(config, stats2);
        BlockCacheEntry restored = restarted.getStorage().getEntry(key);
        assertNotNull(restored);
        assertTrue(restored.isComplete());
        byte[] second = readRange(restarted, url, null, key, 0, content.length);
        assertArrayEquals(content, second);
        assertEquals(0, server.dataRequests.get());
        assertTrue(stats2.getHits() >= 8);
        assertEquals(0, stats2.getMisses());
    }

    @Test
    public void nonAlignedContentLengthLastBlockIsHandled() throws Exception {
        byte[] odd = pattern(2500, 5);
        TestHttpServer oddServer = new TestHttpServer(odd);
        try {
            VideoCacheConfig config = config(1024, 2);
            VideoCacheStats stats = new VideoCacheStats();
            BlockCacheDataSource ds = dataSource(config, stats);
            String url = oddServer.url("/odd.mp4");
            String key = VideoCacheKey.generate(url, null);
            byte[] all = readRange(ds, url, null, key, 0, odd.length);
            assertArrayEquals(odd, all);
            BlockCacheEntry entry = ds.getStorage().getEntry(key);
            assertNotNull(entry);
            assertEquals(2500, entry.getTotalLength());
            assertEquals(2500, entry.getCachedBytes());
            assertTrue(entry.isComplete());
            assertEquals(452, entry.blockLength(2));
            assertTrue(entry.isBlockCached(2));

            oddServer.resetCounters();
            byte[] tail = readRange(ds, url, null, key, 2048, 452);
            assertArrayEquals(Arrays.copyOfRange(odd, 2048, 2500), tail);
            assertEquals(0, oddServer.dataRequests.get());
        } finally {
            oddServer.close();
        }
    }

    private static void collectFiles(File dir, List<File> out) {
        if (dir == null || !dir.exists()) {
            return;
        }
        if (dir.isFile()) {
            out.add(dir);
            return;
        }
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                collectFiles(child, out);
            }
        }
    }

    private static byte[] readFileBytes(File file) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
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
