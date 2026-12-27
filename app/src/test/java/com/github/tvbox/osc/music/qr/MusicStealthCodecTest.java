package com.github.tvbox.osc.music.qr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.github.tvbox.osc.music.MusicTrack;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.Decoder;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class MusicStealthCodecTest {

    private static List<MusicTrack> sampleTracks(int count) {
        List<MusicTrack> list = new ArrayList<>();
        Random r = new Random(7);
        String[] pf = {"wy", "tx", "kw", "mg", "kg"};
        for (int i = 0; i < count; i++) {
            String p = pf[i % pf.length];
            String id;
            if ("kg".equals(p)) id = String.format("%032x", r.nextLong()) + String.format("%016x", r.nextLong()).substring(0, 16);
            else if ("tx".equals(p)) id = "00" + Long.toHexString(r.nextLong()).substring(0, 12);
            else id = String.valueOf(2000000 + i * 131);
            list.add(MusicTrack.platform(id, "Song " + i, "Artist " + i, "", p));
        }
        return list;
    }

    @Test
    public void ecHShardLimitAndMatrixSelfCheckDoNotMutateMatrix() throws Exception {
        List<MusicTrack> tracks = sampleTracks(500);
        MusicQrCodec.EncodeResult enc = MusicQrCodec.encode(
                tracks, MusicStealthSpec.TARGET_SHARD_CHARS, MusicStealthSpec.SPAN);
        assertTrue(enc.frames.size() >= 2);
        for (String frame : enc.frames) {
            BitMatrix matrix = MusicStealthCarrier.buildEcHMatrix(frame);
            assertTrue(matrix.getWidth() <= MusicStealthSpec.SPAN);
            assertEquals(1, matrix.getWidth() % 4);
            // ZXing 3.3.0 Decoder.decode 成功后不 remask 会原地 unmask 传入矩阵：
            // 1) 前两次都在解码前 clone，原 matrix 保持未被 Decoder 触碰；
            // 2) 第三次直接传原 matrix 仍能解出，证明 buildEcHMatrix 内部自检（传 clone）完全未污染它。
            assertEquals(frame, new Decoder().decode((BitMatrix) matrix.clone()).getText());
            assertEquals(frame, new Decoder().decode((BitMatrix) matrix.clone()).getText());
            assertEquals(frame, new Decoder().decode(matrix).getText());
        }

        // 全部帧拼回后曲目顺序与 (source,id) 完全一致
        MusicQrCodec.ShardAssembler assembler = new MusicQrCodec.ShardAssembler();
        for (String frame : enc.frames) assertTrue(assembler.add(frame));
        assertTrue(assembler.isComplete());
        List<MusicTrack> decoded = assembler.decodeTracks();
        assertEquals(Math.min(500, tracks.size()), decoded.size());
        for (int i = 0; i < decoded.size(); i++) {
            assertEquals(tracks.get(i).source, decoded.get(i).source);
            assertEquals(tracks.get(i).id, decoded.get(i).id);
        }
    }

    @Test
    public void stealthPosterRawJpegScaledAndGrayscaleDecodeLossless() throws Exception {
        List<MusicTrack> tracks = sampleTracks(500);
        MusicQrCodec.EncodeResult enc = MusicQrCodec.encode(
                tracks, MusicStealthSpec.TARGET_SHARD_CHARS, MusicStealthSpec.SPAN);
        // 用前 2 个分片模拟「每张海报藏一片」，验证整组海报识别结果可拼回完整曲目
        int posters = Math.min(2, enc.frames.size());
        List<String> collected = new ArrayList<>();
        for (int s = 0; s < posters; s++) {
            BitMatrix matrix = MusicStealthCarrier.buildEcHMatrix(enc.frames.get(s));
            int[] raw = makePosterPixels(matrix);

            // 1. PNG 原图无损解码
            List<String> gotRaw = MusicStealthDecoder.decode(raw, MusicStealthSpec.POSTER_W, MusicStealthSpec.POSTER_H);
            assertEquals(1, gotRaw.size());
            assertEquals(enc.frames.get(s), gotRaw.get(0));
            collected.add(gotRaw.get(0));

            // 2. 社交软件常见等比缩放（1600 宽与 1080 宽）后像素解码（双线性重采样，纯 Java）
            for (int targetW : new int[]{1600, 1080}) {
                int targetH = targetW * 5 / 4;
                int[] scaledPx = resizePixels(raw, MusicStealthSpec.POSTER_W, MusicStealthSpec.POSTER_H, targetW, targetH);
                assertEquals("scaled " + targetW, enc.frames.get(s),
                        MusicStealthDecoder.decodeFirstFrame(scaledPx, targetW, targetH));
            }

            // 3. 黑白滤镜（RGB 全部替换为灰度 Y，色度信号完全丢失后由亮度通道独立扛住）
            int[] grayPx = toGrayPixels(raw);
            assertEquals(enc.frames.get(s),
                    MusicStealthDecoder.decodeFirstFrame(grayPx, MusicStealthSpec.POSTER_W, MusicStealthSpec.POSTER_H));
        }

        // 把多张海报分别识别出的分片与其余分片合并 -> 还原全部曲目
        MusicQrCodec.ShardAssembler assembler = new MusicQrCodec.ShardAssembler();
        for (String f : collected) assembler.add(f);
        for (int s = posters; s < enc.frames.size(); s++) assembler.add(enc.frames.get(s));
        List<MusicTrack> decoded = assembler.decodeTracks();
        assertEquals(tracks.size(), decoded.size());
        for (int i = 0; i < tracks.size(); i++) {
            assertEquals(tracks.get(i).id, decoded.get(i).id);
        }
    }

    @Test
    public void smallPlaylistLowQrVersionDecodes() {
        // 回归：4 首小歌单帧的二维码版本很低（dim < 61），解码端枚举候选维度下限曾卡在 61 导致识别失败
        List<MusicTrack> tracks = sampleTracks(4);
        MusicQrCodec.EncodeResult enc = MusicQrCodec.encode(
                tracks, MusicStealthSpec.TARGET_SHARD_CHARS, MusicStealthSpec.SPAN);
        assertEquals(1, enc.frames.size());
        BitMatrix matrix = MusicStealthCarrier.buildEcHMatrix(enc.frames.get(0));
        assertTrue("expected low QR version dim < 61, got " + matrix.getWidth(), matrix.getWidth() < 61);
        int[] px = makePosterPixels(matrix);
        assertEquals(enc.frames.get(0),
                MusicStealthDecoder.decodeFirstFrame(px, MusicStealthSpec.POSTER_W, MusicStealthSpec.POSTER_H));
    }

    @Test
    public void plainQrPosterIsNotMisdetectedAsStealth() {
        int w = 800, h = 800;
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                px[y * w + x] = ((x / 10 + y / 10) % 2 == 0) ? 0xFFFFFFFF : 0xFF111111;
            }
        }
        assertTrue(MusicStealthDecoder.decode(px, w, h).isEmpty());
    }

    // ------------------------------------------------------------------ 测试辅助（纯内存像素）

    private static int[] makePosterPixels(BitMatrix matrix) {
        int W = MusicStealthSpec.POSTER_W, H = MusicStealthSpec.POSTER_H;
        int[] px = new int[W * H];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                double t = (x / (double) W + y / (double) H) * 0.5;
                int rr = (int) ((1 - t) * 0x22 + t * 0x55 + 30 * Math.sin(x * 0.004));
                int gg = (int) ((1 - t) * 0x33 + t * 0x22 + 40 * Math.cos((x + y) * 0.003));
                int bb = (int) ((1 - t) * 0x55 + t * 0x66 + 35 * Math.sin(y * 0.005));
                px[y * W + x] = 0xFF000000 | (clamp(rr) << 16) | (clamp(gg) << 8) | clamp(bb);
            }
        }
        int b = MusicStealthSpec.BOX_SIZE;
        int[] boxPx = new int[b * b];
        for (int y = 0; y < b; y++) {
            System.arraycopy(px, (y + MusicStealthSpec.BOX_Y) * W + MusicStealthSpec.BOX_X, boxPx, y * b, b);
        }
        MusicStealthCarrier.embedCarrierPixels(boxPx, b, matrix,
                MusicStealthSpec.DEFAULT_LUMA_AMPLITUDE, MusicStealthSpec.DEFAULT_CHROMA_AMPLITUDE);
        // 回归防护：嵌入后像素必须保持不透明（曾因漏写 0xFF alpha 导致海报透出底层灰块）
        int centerSample = boxPx[b / 2 * b + b / 2];
        assertEquals(0xFF, (centerSample >>> 24) & 0xFF);
        for (int y = 0; y < b; y++) {
            System.arraycopy(boxPx, y * b, px, (y + MusicStealthSpec.BOX_Y) * W + MusicStealthSpec.BOX_X, b);
        }

        float[] c = new float[2];
        for (int i = 0; i < 4; i++) {
            MusicStealthSpec.anchorPosterCenter(i, c);
            drawCircle(px, W, H, c[0], c[1], MusicStealthSpec.ANCHOR_RING_R, 0xFFF4F7FF);
            drawCircle(px, W, H, c[0], c[1], MusicStealthSpec.ANCHOR_DISC_R, 0xFF0E111A);
            drawRing(px, W, H, c[0], c[1], 31f, 1.6f, 0xFF283044);
            drawRing(px, W, H, c[0], c[1], 26f, 1.6f, 0xFF283044);
            drawRing(px, W, H, c[0], c[1], 20.5f, 1.6f, 0xFF283044);
            drawCircle(px, W, H, c[0], c[1], MusicStealthSpec.ANCHOR_CORE_R, 0xFF3EE8C8);
            drawCircle(px, W, H, c[0], c[1], 3.5f, 0xFF0E111A);
        }
        return px;
    }

    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }

    private static void drawCircle(int[] px, int W, int H, float cx, float cy, float rad, int col) {
        int x0 = (int) (cx - rad) - 1, x1 = (int) (cx + rad) + 1, y0 = (int) (cy - rad) - 1, y1 = (int) (cy + rad) + 1;
        for (int y = Math.max(0, y0); y <= Math.min(H - 1, y1); y++)
            for (int x = Math.max(0, x0); x <= Math.min(W - 1, x1); x++)
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= rad * rad) px[y * W + x] = col;
    }

    private static void drawRing(int[] px, int W, int H, float cx, float cy, float rad, float wdt, int col) {
        float r1 = rad - wdt / 2, r2 = rad + wdt / 2;
        int x0 = (int) (cx - r2) - 1, x1 = (int) (cx + r2) + 1, y0 = (int) (cy - r2) - 1, y1 = (int) (cy + r2) + 1;
        for (int y = Math.max(0, y0); y <= Math.min(H - 1, y1); y++)
            for (int x = Math.max(0, x0); x <= Math.min(W - 1, x1); x++) {
                float d2 = (x - cx) * (x - cx) + (y - cy) * (y - cy);
                if (d2 >= r1 * r1 && d2 <= r2 * r2) px[y * W + x] = col;
            }
    }

    private static int[] resizePixels(int[] src, int sw, int sh, int dw, int dh) {
        int[] out = new int[dw * dh];
        for (int y = 0; y < dh; y++) {
            double fy = (y + 0.5) * sh / dh - 0.5;
            int y0 = Math.max(0, Math.min(sh - 2, (int) Math.floor(fy)));
            double ty = Math.max(0, Math.min(1, fy - y0));
            for (int x = 0; x < dw; x++) {
                double fx = (x + 0.5) * sw / dw - 0.5;
                int x0 = Math.max(0, Math.min(sw - 2, (int) Math.floor(fx)));
                double tx = Math.max(0, Math.min(1, fx - x0));
                int p00 = src[y0 * sw + x0], p10 = src[y0 * sw + x0 + 1];
                int p01 = src[(y0 + 1) * sw + x0], p11 = src[(y0 + 1) * sw + x0 + 1];
                int r = (int) Math.round(((p00 >> 16) & 255) * (1 - tx) * (1 - ty) + ((p10 >> 16) & 255) * tx * (1 - ty)
                        + ((p01 >> 16) & 255) * (1 - tx) * ty + ((p11 >> 16) & 255) * tx * ty);
                int g = (int) Math.round(((p00 >> 8) & 255) * (1 - tx) * (1 - ty) + ((p10 >> 8) & 255) * tx * (1 - ty)
                        + ((p01 >> 8) & 255) * (1 - tx) * ty + ((p11 >> 8) & 255) * tx * ty);
                int b = (int) Math.round((p00 & 255) * (1 - tx) * (1 - ty) + (p10 & 255) * tx * (1 - ty)
                        + (p01 & 255) * (1 - tx) * ty + (p11 & 255) * tx * ty);
                out[y * dw + x] = (r << 16) | (g << 8) | b;
            }
        }
        return out;
    }

    private static int[] toGrayPixels(int[] src) {
        int[] out = new int[src.length];
        for (int i = 0; i < src.length; i++) {
            int r = (src[i] >> 16) & 255, g = (src[i] >> 8) & 255, b = src[i] & 255;
            int y = (int) Math.round(0.299 * r + 0.587 * g + 0.114 * b);
            out[i] = (y << 16) | (y << 8) | y;
        }
        return out;
    }
}
