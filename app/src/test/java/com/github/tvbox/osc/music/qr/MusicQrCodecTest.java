package com.github.tvbox.osc.music.qr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.github.tvbox.osc.music.MusicTrack;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.Decoder;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class MusicQrCodecTest {

    private static List<MusicTrack> realisticTracks(int count) {
        Random rnd = new Random(12345);
        String[] platforms = {"kg", "kw", "tx", "wy", "mg"};
        String alpha62 = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
        String hex = "0123456789abcdef";
        List<MusicTrack> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String pf = platforms[rnd.nextInt(platforms.length)];
            String id;
            if ("kg".equals(pf)) {
                StringBuilder sb = new StringBuilder();
                for (int j = 0; j < 32; j++) sb.append(hex.charAt(rnd.nextInt(16)));
                id = sb.toString();
            } else if ("tx".equals(pf)) {
                StringBuilder sb = new StringBuilder("00");
                for (int j = 2; j < 14; j++) sb.append(alpha62.charAt(rnd.nextInt(alpha62.length())));
                id = sb.toString();
            } else if ("wy".equals(pf)) {
                id = String.valueOf(1_000_000L + (long) (rnd.nextDouble() * 2_600_000_000L));
            } else {
                id = String.valueOf(1_000_000L + rnd.nextInt(1_000_000_000));
            }
            list.add(MusicTrack.platform(id, "title" + i, "artist", "album", pf));
        }
        return list;
    }

    private static void assertSameTracks(List<MusicTrack> expected, List<MusicTrack> actual) {
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            MusicTrack e = expected.get(i), a = actual.get(i);
            assertEquals("source at " + i, e.source, a.source);
            assertEquals("id at " + i, e.id, a.id);
        }
    }

    @Test
    public void mixedIdFormatsRoundTripAndLeadingZeroPreserved() {
        List<MusicTrack> input = Arrays.asList(
                MusicTrack.platform("007890123", "007", "a", "b", "mg"),
                MusicTrack.platform("007890124", "007b", "a", "b", "mg"),
                MusicTrack.platform("2729390570", "big", "a", "b", "wy"),
                MusicTrack.platform("0029Zemv0kR1ur", "qq", "a", "b", "tx"),
                MusicTrack.platform("abcdef0123456789abcdef0123456789", "kg", "a", "b", "kg"),
                MusicTrack.platform("abc-special_id.123", "str", "a", "b", "kw"),
                MusicTrack.platform("2729390570", "big-dup", "a", "b", "wy"), // 重复身份应去重
                MusicTrack.local("raw1", "本地", 123) // 本地资源应过滤
        );
        MusicQrCodec.EncodeResult enc = MusicQrCodec.encode(input);
        assertEquals(6, enc.encodedTracks);
        assertFalse(enc.truncated);

        MusicQrCodec.ShardAssembler assembler = new MusicQrCodec.ShardAssembler();
        for (String f : enc.frames) assertTrue(assembler.add(f));
        assertTrue(assembler.isComplete());
        List<MusicTrack> out = assembler.decodeTracks();

        List<MusicTrack> expected = Arrays.asList(input.get(0), input.get(1), input.get(2),
                input.get(3), input.get(4), input.get(5));
        assertSameTracks(expected, out);
    }

    @Test
    public void large500PureKgUsesRawPathAndReversesRandomOrderShards() {
        Random rnd = new Random(7);
        List<MusicTrack> kg500 = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < 32; j++) sb.append("0123456789abcdef".charAt(rnd.nextInt(16)));
            kg500.add(MusicTrack.platform(sb.toString(), "t", "", "", "kg"));
        }
        MusicQrCodec.EncodeResult enc = MusicQrCodec.encode(kg500);
        assertEquals(500, enc.encodedTracks);
        assertTrue("500 kg must shard", enc.shardCount() >= 2);
        assertTrue(enc.shardCount() <= 10);

        // 逆序 + 随机插入干扰
        List<String> reversed = new ArrayList<>(enc.frames);
        Collections.reverse(reversed);
        MusicQrCodec.ShardAssembler assembler = new MusicQrCodec.ShardAssembler();
        assembler.add(reversed.get(0)); // 先锁定真实批次
        assertFalse(assembler.add("MZ1-AAAAAA-1OF1:ABCD.")); // 不同 batch 外来帧被拒绝、不污染
        for (String f : reversed) assembler.add(f);
        assertTrue(assembler.isComplete());
        assertSameTracks(kg500, assembler.decodeTracks());
    }

    @Test
    public void numeric500UsesCompressedPath() {
        Random rnd = new Random(99);
        List<MusicTrack> wy500 = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            wy500.add(MusicTrack.platform(String.valueOf(100_000_000L + rnd.nextInt(1_000_000_000)),
                    "t", "", "", "wy"));
        }
        MusicQrCodec.EncodeResult enc = MusicQrCodec.encode(wy500);
        assertTrue("numeric varints should compress", enc.compressed);
        MusicQrCodec.ShardAssembler assembler = new MusicQrCodec.ShardAssembler();
        for (String f : enc.frames) assembler.add(f);
        assertTrue(assembler.isComplete());
        assertSameTracks(wy500, assembler.decodeTracks());
    }

    @Test
    public void over500KeepsAllTracksAndTruncatesOnlyOnShardCap() {
        List<MusicTrack> many = new ArrayList<>();
        for (int i = 0; i < 620; i++) {
            many.add(MusicTrack.platform(String.valueOf(1000 + i), "t", "", "", "wy"));
        }
        MusicQrCodec.EncodeResult enc = MusicQrCodec.encode(many);
        assertFalse(enc.truncated);
        assertEquals(620, enc.encodedTracks);
        assertEquals(620, enc.totalValidTracks);
        MusicQrCodec.ShardAssembler assembler = new MusicQrCodec.ShardAssembler();
        for (String f : enc.frames) assembler.add(f);
        assertTrue(assembler.isComplete());
        assertSameTracks(many, assembler.decodeTracks());

        // 超过 64 片硬上限时优雅截断到能容纳的最大前缀，而不是抛异常
        List<MusicTrack> kg = new ArrayList<>();
        Random rnd = new Random(5);
        for (int i = 0; i < 400; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < 32; j++) sb.append("0123456789abcdef".charAt(rnd.nextInt(16)));
            kg.add(MusicTrack.platform(sb.toString(), "t", "", "", "kg"));
        }
        MusicQrCodec.EncodeResult capped = MusicQrCodec.encode(kg, 100, 0);
        assertTrue(capped.truncated);
        assertTrue(capped.encodedTracks > 0 && capped.encodedTracks < 400);
        assertTrue(capped.shardCount() <= MusicQrCodec.MAX_SHARDS);
        MusicQrCodec.ShardAssembler cappedAsm = new MusicQrCodec.ShardAssembler();
        for (String f : capped.frames) cappedAsm.add(f);
        assertTrue(cappedAsm.isComplete());
        assertSameTracks(kg.subList(0, capped.encodedTracks), cappedAsm.decodeTracks());
    }

    @Test
    public void sentinelProtectsWhitespaceTrimAndCorruptionRejected() {
        List<MusicTrack> tracks = new ArrayList<>();
        for (int i = 0; i < 60; i++) tracks.add(MusicTrack.platform(String.valueOf(900000 + i), "t", "", "", "kw"));
        MusicQrCodec.EncodeResult enc = MusicQrCodec.encode(tracks);
        String f0 = enc.frames.get(0);

        MusicQrCodec.Frame parsed = MusicQrCodec.parseFrame("  \n" + f0 + "   ");
        MusicQrCodec.Frame original = MusicQrCodec.parseFrame(f0);
        assertEquals(original.base45Part, parsed.base45Part);

        // 篡改某片 Base45 字符（换成另一个合法 Base45 字符），CRC32 必须拦住
        MusicQrCodec.ShardAssembler assembler = new MusicQrCodec.ShardAssembler();
        for (int i = 0; i < enc.frames.size(); i++) {
            String f = enc.frames.get(i);
            if (i == 0) {
                int colon = f.indexOf(':');
                char replace = f.charAt(colon + 2) == 'A' ? 'B' : 'A';
                f = f.substring(0, colon + 2) + replace + f.substring(colon + 3);
            }
            assembler.add(f);
        }
        if (assembler.isComplete()) {
            try {
                assembler.decodeTracks();
                fail("corrupted payload must fail decode");
            } catch (RuntimeException expected) {
                // expected
            }
        }

        // 小写前缀必须直接判非法，避免整段 BYTE 编码的其它二维码被误认
        assertFalse(MusicQrCodec.isShardFrame("mz1-AAAAAA-1OF1:AAAA."));
    }

    @Test
    public void multiQrImageDecodeRoundTripsAll500Tracks() throws Exception {
        List<MusicTrack> mixed = realisticTracks(500);
        MusicQrCodec.EncodeResult enc = MusicQrCodec.encode(mixed);
        assertTrue(enc.shardCount() >= 3);

        int[] pixels = renderPosterPixels(enc.frames, 2, 5, new int[2]);
        List<String> found = new ArrayList<>();
        List<String> decoded = MusicQrMultiDecoder.decode(pixels, pixels.length + 1, 1); // 尺寸不匹配防御
        assertTrue(decoded.isEmpty());

        int w = posterWidth(enc.frames.size(), 2, 5);
        decoded = MusicQrMultiDecoder.decode(pixels, w, posterHeight(enc.frames.size(), 5));
        assertEquals("must decode all shard QR codes from one image", enc.shardCount(), countFrames(decoded));

        Map<String, MusicQrCodec.ShardAssembler> byBatch = new HashMap<>();
        for (String text : decoded) {
            MusicQrCodec.Frame frame = MusicQrCodec.parseFrame(text);
            MusicQrCodec.ShardAssembler asm = byBatch.get(frame.batch);
            if (asm == null) {
                asm = new MusicQrCodec.ShardAssembler();
                byBatch.put(frame.batch, asm);
            }
            asm.addFrame(frame);
        }
        boolean foundComplete = false;
        for (MusicQrCodec.ShardAssembler asm : byBatch.values()) {
            if (asm.isComplete()) {
                assertSameTracks(mixed, asm.decodeTracks());
                foundComplete = true;
            }
        }
        assertTrue(foundComplete);
    }

    private static int countFrames(List<String> texts) {
        int n = 0;
        for (String t : texts) if (MusicQrCodec.isShardFrame(t)) n++;
        return n;
    }

    private static int posterWidth(int count, int cols, int mpx) {
        int cell = 720 * mpx / 5; // 略大于 V30 的边长，统一格宽
        return cols * cell + (cols + 1) * 48;
    }

    private static int posterHeight(int count, int mpx) {
        int cols = count == 1 ? 1 : 2;
        int rows = (count + cols - 1) / cols;
        int cell = 720 * mpx / 5;
        return 180 + rows * (cell + 64) + (rows + 1) * 48 + 80;
    }

    /** 与 MusicQrPoster 相同的整数模块像素绘制，供无 Android 环境的 JVM 测试使用 */
    private static int[] renderPosterPixels(List<String> frames, int cols, int mpx, int[] outDim) throws Exception {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.L);
        hints.put(EncodeHintType.MARGIN, 4);
        QRCodeWriter writer = new QRCodeWriter();
        int cell = 720 * mpx / 5;
        int gap = 48;
        int w = posterWidth(frames.size(), cols, mpx);
        int h = posterHeight(frames.size(), mpx);
        outDim[0] = w;
        outDim[1] = h;
        int[] canvas = new int[w * h];
        Arrays.fill(canvas, 0xFFFFFFFF);
        for (int i = 0; i < frames.size(); i++) {
            BitMatrix m = writer.encode(frames.get(i), BarcodeFormat.QR_CODE, 0, 0, hints);
            int n = m.getWidth();
            int ox = gap + (i % cols) * (cell + gap) + (cell - n * mpx) / 2;
            int oy = 180 + gap + (i / cols) * (cell + 64 + gap);
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    if (m.get(x, y)) {
                        for (int dy = 0; dy < mpx; dy++) {
                            for (int dx = 0; dx < mpx; dx++) {
                                canvas[(oy + y * mpx + dy) * w + (ox + x * mpx + dx)] = 0xFF000000;
                            }
                        }
                    }
                }
            }
        }
        return canvas;
    }

    @Test
    public void posterMatrixSelfCheckStripsQuietZoneBeforePureDecode() throws Exception {
        List<MusicTrack> one = new ArrayList<>();
        one.add(MusicTrack.platform("003XmmZO3OMAC9", "明月天涯", "五音Jw", "聆音", "tx"));

        List<MusicTrack> many = new ArrayList<>();
        Random rnd = new Random(42);
        for (int i = 0; i < 500; i++) {
            many.add(MusicTrack.platform(String.format("%032x", rnd.nextLong()), "t" + i, "a", "", "kg"));
        }

        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.L);
        hints.put(EncodeHintType.MARGIN, 4);
        QRCodeWriter writer = new QRCodeWriter();
        Decoder verifier = new Decoder();

        for (List<MusicTrack> list : Arrays.asList(one, many)) {
            List<String> frames = MusicQrCodec.encode(list).frames;
            for (String frame : frames) {
                BitMatrix withMargin = writer.encode(frame, BarcodeFormat.QR_CODE, 0, 0, hints);
                BitMatrix clean = MusicQrPoster.stripQuietZone(withMargin, 4);
                assertEquals(frame, verifier.decode(clean).getText());
            }
        }
    }

    @Test
    public void playlistRefRoundTripAndShardAssemblerDispatch() {
        MusicQrCodec.PlaylistRef ref = new MusicQrCodec.PlaylistRef(
                "wy", "3778678", "华语流行精选 · 2026 温柔治愈系",
                "MBox 音乐馆", "https://p1.music.126.net/abcdef/240.jpg",
                128, 9876543L, "https://music.163.com/#/playlist?id=3778678");
        MusicQrCodec.EncodeResult result = MusicQrCodec.encodePlaylistRef(
                ref, MusicStealthSpec.TARGET_SHARD_CHARS, MusicStealthSpec.SPAN);
        assertEquals(1, result.shardCount());
        String frame = result.frames.get(0);
        assertTrue(MusicQrCodec.isShardFrame(frame));

        MusicQrCodec.ShardAssembler assembler = new MusicQrCodec.ShardAssembler();
        assertTrue(assembler.add(frame));
        assertTrue(assembler.isComplete());
        assertTrue(assembler.isPlaylistRef());
        MusicQrCodec.PlaylistRef got = assembler.decodePlaylistRef();
        assertEquals(ref.platform, got.platform);
        assertEquals(ref.id, got.id);
        assertEquals(ref.name, got.name);
        assertEquals(ref.author, got.author);
        assertEquals(ref.cover, got.cover);
        assertEquals(ref.total, got.total);
        assertEquals(ref.playCount, got.playCount);
        assertEquals(ref.url, got.url);
        // 曲目清单解码路径应拒绝引用帧
        try {
            assembler.decodeTracks();
            fail("track list decoder must reject playlist ref");
        } catch (IllegalArgumentException expected) {
        }

        // 各平台 + 非规范 id（32hex / 字母数字混排）+ 空字段
        for (String[] pair : new String[][]{
                {"kg", "b3a52a7a958bf0aed0ebfba2e9a818b7"},
                {"tx", "003XmmZO3OMAC9"},
                {"kw", "123456"},
                {"mg", "PL-ABC-2026"}}) {
            MusicQrCodec.PlaylistRef r = new MusicQrCodec.PlaylistRef(
                    pair[0], pair[1], "歌单 " + pair[0], "", "", 42, 0, "");
            MusicQrCodec.ShardAssembler a = new MusicQrCodec.ShardAssembler();
            a.add(MusicQrCodec.encodePlaylistRef(r, MusicStealthSpec.TARGET_SHARD_CHARS,
                    MusicStealthSpec.SPAN).frames.get(0));
            assertTrue(a.isPlaylistRef());
            MusicQrCodec.PlaylistRef d = a.decodePlaylistRef();
            assertEquals(r.platform, d.platform);
            assertEquals(r.id, d.id);
            assertEquals(r.name, d.name);
            assertEquals("", d.url);
        }
    }

    @Test
    public void trackListShardAssemblerIsNotMisdetectedAsPlaylistRef() {
        List<MusicTrack> tracks = realisticTracks(12);
        MusicQrCodec.ShardAssembler a = new MusicQrCodec.ShardAssembler();
        for (String frame : MusicQrCodec.encode(tracks, MusicStealthSpec.TARGET_SHARD_CHARS,
                MusicStealthSpec.SPAN).frames) {
            a.add(frame);
        }
        assertTrue(a.isComplete());
        assertFalse(a.isPlaylistRef());
        assertSameTracks(tracks, a.decodeTracks());
    }
}
