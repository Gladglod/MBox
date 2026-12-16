package com.github.tvbox.osc.videocache;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class PreloadTest {

    private File root;
    private TestHttpServer server;
    private byte[] content;
    private VideoCacheConfig config;
    private BlockCacheStorage storage;
    private BlockCacheDataSource ds;
    private VideoCacheStats stats;
    private VideoPreloadManager preloadManager;

    @Before
    public void setUp() throws Exception {
        root = new File(System.getProperty("java.io.tmpdir"), "vcache-preload-" + System.nanoTime());
        assertTrue(root.mkdirs());
        content = new byte[32768];
        for (int i = 0; i < content.length; i++) {
            content[i] = (byte) ((i * 7 + i / 211) & 0xFF);
        }
        server = new TestHttpServer(content);
        config = VideoCacheConfig.builder(root)
                .blockSize(1024)
                .maxRetries(1)
                .cacheTtlMs(0)
                .preloadForwardMs(3000)
                .preloadBackwardMs(1000)
                .preloadThreads(2)
                .build();
        stats = new VideoCacheStats();
        storage = new BlockCacheStorage(new File(root, "ijk"), 1024);
        ds = new BlockCacheDataSource(BlockCacheDataSource.buildClient(config), storage, config, stats);
        preloadManager = new VideoPreloadManager(config, storage, ds, stats, new PreloadSink.Factory() {
            @Override
            public PreloadSink create(PlaybackBackend backend, Map<String, String> headers) {
                if (backend == PlaybackBackend.IJK) {
                    return new BlockPreloadSink(ds, stats);
                }
                return null;
            }
        });
    }

    @After
    public void tearDown() {
        if (preloadManager != null) {
            preloadManager.shutdown();
        }
        if (server != null) {
            server.close();
        }
        deleteRecursively(root);
    }

    // ---------------------------------------------------------------------------------------------
    // 时间 -> 字节偏移
    // ---------------------------------------------------------------------------------------------

    @Test
    public void byteRangeEstimatorUsesAverageBitrateAndExplicitBitrate() {
        long total = 10_000_000L;
        long duration = 100_000L;
        assertEquals(3_000_000L, ByteRangeEstimator.estimateOffset(30_000L, duration, total, 0));
        assertEquals(0L, ByteRangeEstimator.estimateOffset(0L, duration, total, 0));
        assertEquals(total, ByteRangeEstimator.estimateOffset(200_000L, duration, total, 0));
        // 800kbps = 100KB/s
        assertEquals(1_000_000L, ByteRangeEstimator.estimateOffset(10_000L, duration, total, 800_000L));
        assertEquals(10_000L, ByteRangeEstimator.offsetToTimeMs(1_000_000L, duration, total, 800_000L));
        assertEquals(-1L, ByteRangeEstimator.estimateOffset(1000L, 0, 0, 0));
    }

    @Test
    public void plannerUsesForward30sBackward10sAndSeekDirection() {
        long total = 10L * 1024 * 1024;
        long duration = 100_000L;
        long block = 1024 * 1024;
        List<PreloadPlanner.ByteRange> normal = PreloadPlanner.planProgressive(
                30_000L, duration, total, 0, 30_000L, 10_000L,
                PreloadPlanner.Direction.NONE, false, false, block);
        assertEquals(2, normal.size());
        // 前向 30s..60s -> 3MB..6MB
        assertEquals(3 * block, normal.get(0).start);
        assertEquals(3 * block, normal.get(0).length);
        // 后向 20s..30s -> 2MB..3MB
        assertEquals(2 * block, normal.get(1).start);
        assertEquals(1 * block, normal.get(1).length);

        List<PreloadPlanner.ByteRange> forwardSeek = PreloadPlanner.planProgressive(
                30_000L, duration, total, 0, 30_000L, 10_000L,
                PreloadPlanner.Direction.FORWARD, false, false, block);
        assertEquals(1, forwardSeek.size());
        assertEquals(3 * block, forwardSeek.get(0).start);

        List<PreloadPlanner.ByteRange> backwardSeek = PreloadPlanner.planProgressive(
                30_000L, duration, total, 0, 30_000L, 10_000L,
                PreloadPlanner.Direction.BACKWARD, false, false, block);
        assertEquals(1, backwardSeek.size());
        assertEquals(3 * block, backwardSeek.get(0).start);

        List<PreloadPlanner.ByteRange> paused = PreloadPlanner.planProgressive(
                30_000L, duration, total, 0, 30_000L, 10_000L,
                PreloadPlanner.Direction.NONE, true, false, block);
        // 暂停时前向限制为 15s: 30s..45s -> 3MB..5MB
        assertEquals(3 * block, paused.get(0).start);
        assertEquals(2 * block, paused.get(0).length);

        List<PreloadPlanner.ByteRange> slow = PreloadPlanner.planProgressive(
                30_000L, duration, total, 0, 30_000L, 10_000L,
                PreloadPlanner.Direction.NONE, false, true, block);
        assertEquals(1, slow.size());
        // 慢网时前向 5s: 30s..35s -> 3MB..4MB
        assertEquals(3 * block, slow.get(0).start);
        assertEquals(1 * block, slow.get(0).length);
    }

    // ---------------------------------------------------------------------------------------------
    // HLS / DASH 清单解析与分片规划
    // ---------------------------------------------------------------------------------------------

    @Test
    public void hlsManifestParsingAndSegmentPlanning() {
        String master = "#EXTM3U\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=800000\n"
                + "low/index.m3u8\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=2000000\n"
                + "high/index.m3u8\n";
        HlsManifestParser.MediaPlaylist masterPlaylist =
                HlsManifestParser.parse("https://cdn.example.com/video/master.m3u8", master);
        assertTrue(masterPlaylist.master);
        assertEquals(2, masterPlaylist.variantUrls.size());
        assertEquals("https://cdn.example.com/video/low/index.m3u8", masterPlaylist.variantUrls.get(0));

        String media = "#EXTM3U\n"
                + "#EXT-X-VERSION:3\n"
                + "#EXT-X-MEDIA-SEQUENCE:10\n"
                + "#EXTINF:4.0,\n"
                + "seg0.ts\n"
                + "#EXTINF:4.0,\n"
                + "seg1.ts\n"
                + "#EXTINF:4.0,\n"
                + "seg2.ts\n"
                + "#EXTINF:4.0,\n"
                + "seg3.ts\n"
                + "#EXT-X-ENDLIST\n";
        HlsManifestParser.MediaPlaylist playlist =
                HlsManifestParser.parse("https://cdn.example.com/video/index.m3u8", media);
        assertFalse(playlist.master);
        assertEquals(4, playlist.segments.size());
        assertEquals(16000L, playlist.totalDurationMs);
        assertEquals(10, playlist.segments.get(0).sequence);
        assertEquals("https://cdn.example.com/video/seg0.ts", playlist.segments.get(0).url);

        List<String> segments = HlsManifestParser.planSegments(playlist, 5000L, 10000L, 8000L,
                PreloadPlanner.Direction.NONE, false, false);
        // 当前位置在 seg1(4s-8s)，前向覆盖 seg1/seg2/seg3，后向覆盖 seg0
        assertTrue(segments.contains("https://cdn.example.com/video/seg1.ts"));
        assertTrue(segments.contains("https://cdn.example.com/video/seg2.ts"));
        assertTrue(segments.contains("https://cdn.example.com/video/seg3.ts"));
        assertTrue(segments.contains("https://cdn.example.com/video/seg0.ts"));
        assertEquals("https://cdn.example.com/video/seg1.ts", segments.get(0));

        List<String> forwardOnly = HlsManifestParser.planSegments(playlist, 5000L, 10000L, 8000L,
                PreloadPlanner.Direction.FORWARD, false, false);
        assertFalse(forwardOnly.contains("https://cdn.example.com/video/seg0.ts"));

        List<String> slow = HlsManifestParser.planSegments(playlist, 5000L, 10000L, 8000L,
                PreloadPlanner.Direction.NONE, false, true);
        // 慢网前向 5s：seg1 + seg2(8s-12s)，不包含 seg3
        assertTrue(slow.contains("https://cdn.example.com/video/seg1.ts"));
        assertTrue(slow.contains("https://cdn.example.com/video/seg2.ts"));
        assertFalse(slow.contains("https://cdn.example.com/video/seg3.ts"));
    }

    @Test
    public void dashManifestTemplateParsingAndSegmentPlanning() {
        String mpd = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" type=\"static\" mediaPresentationDuration=\"PT30S\">\n"
                + "  <Period duration=\"PT30S\">\n"
                + "    <AdaptationSet contentType=\"video\" mimeType=\"video/mp4\">\n"
                + "      <SegmentTemplate timescale=\"1000\" duration=\"5000\" startNumber=\"1\" "
                + "media=\"seg-$Number%05d$-$RepresentationID$-$Bandwidth$.m4s\" "
                + "initialization=\"init-$RepresentationID$.mp4\"/>\n"
                + "      <Representation id=\"v1\" bandwidth=\"1000000\" width=\"1280\" height=\"720\"/>\n"
                + "    </AdaptationSet>\n"
                + "  </Period>\n"
                + "</MPD>\n";
        DashManifestParser.DashManifest manifest =
                DashManifestParser.parse("https://cdn.example.com/dash/manifest.mpd", mpd);
        assertEquals(30000L, manifest.durationMs);
        assertEquals(6, manifest.segments.size());
        assertEquals("https://cdn.example.com/dash/seg-00001-v1-1000000.m4s", manifest.segments.get(0).url);
        assertEquals("https://cdn.example.com/dash/seg-00006-v1-1000000.m4s", manifest.segments.get(5).url);
        assertEquals(0L, manifest.segments.get(0).startMs);
        assertEquals(5000L, manifest.segments.get(1).startMs);

        List<String> planned = DashManifestParser.planSegments(manifest, 6000L, 10000L, 5000L,
                PreloadPlanner.Direction.NONE, false, false);
        // 前向：seg2(5-10s), seg3(10-15s), seg4(15-20s, start<16s)；后向：seg1(0-5s, end>1s)
        assertTrue(planned.contains("https://cdn.example.com/dash/seg-00002-v1-1000000.m4s"));
        assertTrue(planned.contains("https://cdn.example.com/dash/seg-00003-v1-1000000.m4s"));
        assertTrue(planned.contains("https://cdn.example.com/dash/seg-00004-v1-1000000.m4s"));
        assertTrue(planned.contains("https://cdn.example.com/dash/seg-00001-v1-1000000.m4s"));
        assertEquals("https://cdn.example.com/dash/seg-00002-v1-1000000.m4s", planned.get(0));

        List<String> forward = DashManifestParser.planSegments(manifest, 6000L, 10000L, 5000L,
                PreloadPlanner.Direction.FORWARD, false, false);
        assertFalse(forward.contains("https://cdn.example.com/dash/seg-00001-v1-1000000.m4s"));
    }

    @Test
    public void dashSegmentTimelineParsing() {
        String mpd = "<MPD mediaPresentationDuration=\"PT6S\">"
                + "<Period><AdaptationSet contentType=\"video\">"
                + "<Representation id=\"v\" bandwidth=\"500000\">"
                + "<SegmentTemplate timescale=\"1000\" media=\"chunk-$Number$-$Time$.m4s\" startNumber=\"1\">"
                + "<SegmentTimeline><S t=\"0\" d=\"2000\" r=\"2\"/></SegmentTimeline>"
                + "</SegmentTemplate></Representation></AdaptationSet></Period></MPD>";
        DashManifestParser.DashManifest manifest = DashManifestParser.parse("http://x/m.mpd", mpd);
        assertEquals(3, manifest.segments.size());
        assertEquals("http://x/chunk-1-0.m4s", manifest.segments.get(0).url);
        assertEquals("http://x/chunk-2-2000.m4s", manifest.segments.get(1).url);
        assertEquals("http://x/chunk-3-4000.m4s", manifest.segments.get(2).url);
        assertEquals(2000L, manifest.segments.get(1).startMs);
    }

    // ---------------------------------------------------------------------------------------------
    // 预加载管理器集成
    // ---------------------------------------------------------------------------------------------

    @Test
    public void seekPreloadsTargetRangeAndSkipsWhenCached() throws Exception {
        // 内容 32768 字节，按 32768ms 时长换算：1 字节/ms
        String url = server.url("/video.mp4");
        preloadManager.onSeek(PlaybackBackend.IJK, url, null, 0, 4096, 32768, true);
        assertTrue(preloadManager.awaitIdle(5000));
        String key = VideoCacheKey.generate(url, null);
        BlockCacheEntry entry = storage.getEntry(key);
        assertNotNull(entry);
        // 目标 4096ms，前向 3000ms -> 字节 4096..7168 -> 块 4,5,6
        assertTrue(entry.isBlockCached(4));
        assertTrue(entry.isBlockCached(5));
        assertTrue(entry.isBlockCached(6));
        assertFalse(entry.isBlockCached(0));
        assertEquals(3072, entry.getCachedBytes());

        server.resetCounters();
        preloadManager.onSeek(PlaybackBackend.IJK, url, null, 0, 4096, 32768, true);
        assertTrue(preloadManager.awaitIdle(5000));
        assertEquals(0, server.dataRequests.get());
    }

    @Test
    public void rapidSeeksAreDebouncedAndTargetRangeIsCached() throws Exception {
        String url = server.url("/video.mp4");
        preloadManager.onSeek(PlaybackBackend.IJK, url, null, 0, 20000, 32768, true);
        preloadManager.onSeek(PlaybackBackend.IJK, url, null, 20000, 2000, 32768, true);
        preloadManager.onSeek(PlaybackBackend.IJK, url, null, 2000, 16000, 32768, true);
        preloadManager.onSeek(PlaybackBackend.IJK, url, null, 16000, 12000, 32768, true);
        assertTrue(preloadManager.awaitIdle(8000));
        String key = VideoCacheKey.generate(url, null);
        BlockCacheEntry entry = storage.getEntry(key);
        assertNotNull(entry);
        // 最终目标 12000ms -> 字节 12000..15000 -> 块 11,12,13,14
        assertTrue(entry.isBlockCached(11));
        assertTrue(entry.isBlockCached(12));
        assertTrue(entry.isBlockCached(13));
        assertTrue(entry.isBlockCached(14));
        // 预加载的数据必须完整正确
        byte[] slice = new byte[3072];
        java.io.InputStream in = ds.open(new VideoCacheDataSource.ReadRequest(
                url, null, key, 12000, 3072));
        int off = 0;
        while (off < slice.length) {
            int n = in.read(slice, off, slice.length - off);
            if (n < 0) {
                break;
            }
            off += n;
        }
        in.close();
        assertEquals(3072, off);
        for (int i = 0; i < slice.length; i++) {
            assertEquals(content[12000 + i], slice[i]);
        }
    }

    @Test
    public void hlsPreloadFetchesUpcomingSegments() throws Exception {
        StringBuilder m3u8 = new StringBuilder("#EXTM3U\n");
        int segCount = 4;
        for (int i = 0; i < segCount; i++) {
            m3u8.append("#EXTINF:1.0,\nseg").append(i).append(".ts\n");
        }
        m3u8.append("#EXT-X-ENDLIST\n");
        Map<String, String> texts = new HashMap<>();
        texts.put("/playlist.m3u8", m3u8.toString());
        server.textResources = texts;

        String url = server.url("/playlist.m3u8");
        preloadManager.onSeek(PlaybackBackend.IJK, url, null, 0, 0, 4000, true);
        assertTrue(preloadManager.awaitIdle(8000));

        // 配置 forward=3000ms，从 0 开始预取 seg0/seg1/seg2（各 1s）
        for (int i = 0; i < 3; i++) {
            String segUrl = server.url("/seg" + i + ".ts");
            String segKey = VideoCacheKey.generate(segUrl, null);
            BlockCacheEntry entry = storage.getEntry(segKey);
            assertNotNull("segment " + i + " should be preloaded", entry);
            assertTrue("segment " + i + " should be complete", entry.isComplete());
            assertEquals(content.length, entry.getCachedBytes());
        }
    }

    @Test
    public void dashPreloadFetchesUpcomingSegments() throws Exception {
        String mpd = "<MPD mediaPresentationDuration=\"PT4S\">"
                + "<Period><AdaptationSet contentType=\"video\">"
                + "<SegmentTemplate timescale=\"1000\" duration=\"1000\" startNumber=\"1\" "
                + "media=\"dash-$Number$.m4s\"/>"
                + "<Representation id=\"v\" bandwidth=\"800000\"/>"
                + "</AdaptationSet></Period></MPD>";
        Map<String, String> texts = new HashMap<>();
        texts.put("/manifest.mpd", mpd);
        server.textResources = texts;

        String url = server.url("/manifest.mpd");
        preloadManager.onSeek(PlaybackBackend.IJK, url, null, 0, 0, 4000, true);
        assertTrue(preloadManager.awaitIdle(8000));

        for (int i = 1; i <= 3; i++) {
            String segUrl = server.url("/dash-" + i + ".m4s");
            String segKey = VideoCacheKey.generate(segUrl, null);
            BlockCacheEntry entry = storage.getEntry(segKey);
            assertNotNull("dash segment " + i + " should be preloaded", entry);
            assertTrue(entry.isComplete());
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
