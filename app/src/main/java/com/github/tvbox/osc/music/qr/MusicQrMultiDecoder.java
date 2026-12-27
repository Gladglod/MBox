package com.github.tvbox.osc.music.qr;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.ResultPoint;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.qrcode.decoder.Decoder;
import com.google.zxing.qrcode.detector.FinderPattern;
import com.google.zxing.qrcode.detector.FinderPatternFinder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 相册图片多二维码解码器（纯 Java + ZXing，不依赖 Android Bitmap，可单测）。
 *
 * <p>为什么不用 GenericMultipleBarcodeReader / 直接 Detector：
 * ZXing 3.3.0 的多码递归裁切在高密网格下会切进邻近码定位角导致整图 NotFound；
 * 而 Detector 在部分版本/密度下对齐点透视采样有误判（纯矩阵 PURE_BARCODE 可 100% 还原）。</p>
 *
 * <p>方案：先用标准 QRCodeReader 走单码快路径；随后通过 FinderPatternFinder 子类收集全图定位角中心，
 * 按几何关系聚成三元组，用三个定位角中心直接做精确仿射模块采样（tl + (i-3)u + (j-3)v），
 * 采样成干净的 D×D 矩阵交给 ZXing 公开 Decoder 解码。对原图和缩放截图均稳定。</p>
 */
public final class MusicQrMultiDecoder {
    /** 每解出一个新二维码回调一次；返回 true 表示已满足需求、可提前结束扫描 */
    public interface StopCondition {
        boolean shouldStop(List<String> decodedSoFar);
    }

    private MusicQrMultiDecoder() {
    }

    public static List<String> decode(int[] pixels, int width, int height) {
        return decode(pixels, width, height, null);
    }

    public static List<String> decode(int[] pixels, int width, int height, StopCondition stopCondition) {
        List<String> out = new ArrayList<>();
        if (pixels == null || width <= 0 || height <= 0 || pixels.length < width * height) {
            return out;
        }
        // 超大原图先等比降采样到长边 <= 2600，避免数组过大且小模块仍然清晰
        if (Math.max(width, height) > 3000) {
            int scale = Math.max(width, height) / 2600 + 1;
            int dw = width / scale, dh = height / scale;
            int[] sub = new int[dw * dh];
            for (int y = 0; y < dh; y++) {
                for (int x = 0; x < dw; x++) {
                    sub[y * dw + x] = pixels[(y * scale) * width + (x * scale)];
                }
            }
            return decode(sub, dw, dh, stopCondition);
        }

        Map<DecodeHintType, ?> hints = Collections.singletonMap(DecodeHintType.TRY_HARDER, Boolean.TRUE);

        // 1. 单码快路径
        try {
            BinaryBitmap bb = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(width, height, pixels)));
            Result r = new QRCodeReader().decode(bb, hints);
            if (r != null) {
                add(out, r.getText());
                if (stopCondition != null && stopCondition.shouldStop(out)) return out;
            }
        } catch (Throwable ignored) {
        }

        // 2. 定位角扫描 + 三元组仿射采样
        int threshold = 118;
        byte[] lum = toLuminance(pixels, width, height);
        CenterFinder finder = new CenterFinder(width, height, lum, threshold);
        List<FinderPattern> centers = finder.findAll();
        if (centers.size() < 3) return out;

        List<Triplet> triplets = buildTriplets(centers);
        Decoder decoder = new Decoder();
        for (Triplet t : triplets) {
            String text = tryDecodeTriplet(decoder, lum, width, height, t);
            if (text == null) {
                text = tryBoundingBoxDecode(width, height, pixels, t, hints);
            }
            if (text != null) {
                add(out, text);
                if (stopCondition != null && stopCondition.shouldStop(out)) return out;
            }
        }
        return out;
    }

    private static byte[] toLuminance(int[] pixels, int w, int h) {
        byte[] out = new byte[w * h];
        for (int i = 0; i < w * h; i++) {
            int c = pixels[i];
            int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
            out[i] = (byte) (((r * 299 + g * 587 + b * 114) / 1000) & 0xFF);
        }
        return out;
    }

    private static void add(List<String> list, String text) {
        if (text != null && !text.isEmpty() && !list.contains(text)) list.add(text);
    }

    private static String tryBoundingBoxDecode(int w, int h, int[] pixels, Triplet t,
                                               Map<DecodeHintType, ?> hints) {
        try {
            float minX = Math.min(t.tl.getX(), Math.min(t.tr.getX(), t.bl.getX()));
            float minY = Math.min(t.tl.getY(), Math.min(t.tr.getY(), t.bl.getY()));
            float maxX = Math.max(t.tr.getX(), t.tl.getX());
            float maxY = Math.max(t.bl.getY(), t.tl.getY());
            float ms = t.msEstimate();
            int pad = (int) (ms * 8);
            int l = Math.max(0, (int) minX - pad), top = Math.max(0, (int) minY - pad);
            int r = Math.min(w, (int) maxX + pad + (int) ms * 6), b = Math.min(h, (int) maxY + pad + (int) ms * 6);
            int cw = r - l, ch = b - top;
            if (cw < 30 || ch < 30) return null;
            int[] sub = new int[cw * ch];
            for (int y = 0; y < ch; y++) {
                System.arraycopy(pixels, (top + y) * w + l, sub, y * cw, cw);
            }
            BinaryBitmap bb = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(cw, ch, sub)));
            Result res = new QRCodeReader().decode(bb, hints);
            return res == null ? null : res.getText();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String tryDecodeTriplet(Decoder decoder, byte[] lum, int w, int h, Triplet t) {
        float uxDist = t.tr.getX() - t.tl.getX();
        float uyDist = t.tr.getY() - t.tl.getY();
        float vxDist = t.bl.getX() - t.tl.getX();
        float vyDist = t.bl.getY() - t.tl.getY();
        float topSpan = ResultPoint.distance(t.tl, t.tr);
        float leftSpan = ResultPoint.distance(t.tl, t.bl);
        float estModules = (topSpan + leftSpan) / (2f * t.msEstimate()) + 7f;
        int d0 = Math.round((estModules - 17f) / 4f) * 4 + 17;
        int[] candidates = {d0, d0 - 4, d0 + 4, d0 - 8, d0 + 8};
        int threshold = 118;
        for (int dim : candidates) {
            if (dim < 21 || dim > 177 || (dim - 17) % 4 != 0) continue;
            float step = dim - 7f;
            float ux = uxDist / step, uy = uyDist / step;
            float vx = vxDist / step, vy = vyDist / step;
            BitMatrix matrix = new BitMatrix(dim, dim);
            for (int r = 0; r < dim; r++) {
                float rowY = t.tl.getY() + (r - 3) * vy;
                float rowX = t.tl.getX() + (r - 3) * vx;
                for (int c = 0; c < dim; c++) {
                    int px = Math.round(rowX + (c - 3) * ux);
                    int py = Math.round(rowY + (c - 3) * uy);
                    if (px < 0 || py < 0 || px >= w || py >= h) continue;
                    if ((lum[py * w + px] & 0xFF) < threshold) matrix.set(c, r);
                }
            }
            try {
                String text = decoder.decode(matrix).getText();
                if (text != null) return text;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static List<Triplet> buildTriplets(List<FinderPattern> centers) {
        List<Triplet> all = new ArrayList<>();
        int n = centers.size();
        for (int i = 0; i < n; i++) {
            FinderPattern tl = centers.get(i);
            for (int j = 0; j < n; j++) {
                if (j == i) continue;
                FinderPattern tr = centers.get(j);
                float ux = tr.getX() - tl.getX(), uy = tr.getY() - tl.getY();
                float lenU = (float) Math.hypot(ux, uy);
                float ms = tl.getEstimatedModuleSize();
                if (lenU < ms * 12 || lenU > ms * 190) continue;
                for (int k = 0; k < n; k++) {
                    if (k == i || k == j) continue;
                    FinderPattern bl = centers.get(k);
                    float vx = bl.getX() - tl.getX(), vy = bl.getY() - tl.getY();
                    float cross = ux * vy - uy * vx;
                    if (cross <= 0) continue; // 屏幕坐标系：tr 在 tl 右侧、bl 在下方
                    float lenV = (float) Math.hypot(vx, vy);
                    if (lenV <= 0) continue;
                    float lenRatio = lenU / lenV;
                    if (lenRatio < 0.78f || lenRatio > 1.28f) continue;
                    float dot = (ux * vx + uy * vy) / (lenU * lenV);
                    if (Math.abs(dot) > 0.32f) continue;
                    all.add(new Triplet(tl, tr, bl, Math.abs(dot) + Math.abs(1f - lenRatio)));
                }
            }
        }
        Collections.sort(all, new Comparator<Triplet>() {
            @Override
            public int compare(Triplet a, Triplet b) {
                return Float.compare(a.error, b.error);
            }
        });
        List<Triplet> picked = new ArrayList<>();
        for (Triplet t : all) {
            boolean dup = false;
            float cx = (t.tl.getX() + t.tr.getX() + t.bl.getX()) / 3f;
            float cy = (t.tl.getY() + t.tr.getY() + t.bl.getY()) / 3f;
            for (Triplet p : picked) {
                float pcx = (p.tl.getX() + p.tr.getX() + p.bl.getX()) / 3f;
                float pcy = (p.tl.getY() + p.tr.getY() + p.bl.getY()) / 3f;
                if (Math.hypot(cx - pcx, cy - pcy) < t.msEstimate() * 10) {
                    dup = true;
                    break;
                }
            }
            if (!dup) picked.add(t);
        }
        Collections.sort(picked, new Comparator<Triplet>() {
            @Override
            public int compare(Triplet a, Triplet b) {
                float dy = a.tl.getY() - b.tl.getY();
                if (Math.abs(dy) > 20) return dy > 0 ? 1 : -1;
                return Float.compare(a.tl.getX(), b.tl.getX());
            }
        });
        return picked;
    }

    private static final class Triplet {
        final FinderPattern tl, tr, bl;
        final float error;

        Triplet(FinderPattern tl, FinderPattern tr, FinderPattern bl, float error) {
            this.tl = tl;
            this.tr = tr;
            this.bl = bl;
            this.error = error;
        }

        float msEstimate() {
            return Math.max(1f, (tl.getEstimatedModuleSize() + tr.getEstimatedModuleSize()
                    + bl.getEstimatedModuleSize()) / 3f);
        }
    }

    /** 复用 ZXing FinderPatternFinder 的 protected 状态机与中心确认，仅自行驱动逐行扫描 */
    private static final class CenterFinder extends FinderPatternFinder {
        CenterFinder(int w, int h, byte[] lum, int threshold) {
            super(buildMatrix(w, h, lum, threshold));
        }

        private static BitMatrix buildMatrix(int w, int h, byte[] lum, int threshold) {
            BitMatrix m = new BitMatrix(w, h);
            for (int y = 0; y < h; y++) {
                int runStart = -1;
                for (int x = 0; x <= w; x++) {
                    boolean dark = x < w && (lum[y * w + x] & 0xFF) < threshold;
                    if (dark && runStart < 0) {
                        runStart = x;
                    } else if (!dark && runStart >= 0) {
                        m.setRegion(runStart, y, x - runStart, 1);
                        runStart = -1;
                    }
                }
            }
            return m;
        }

        List<FinderPattern> findAll() {
            BitMatrix image = getImage();
            int maxI = image.getHeight(), maxJ = image.getWidth();
            int[] stateCount = new int[5];
            for (int i = 0; i < maxI; i++) {
                clear(stateCount);
                int currentState = 0;
                for (int j = 0; j < maxJ; j++) {
                    if (image.get(j, i)) {
                        if ((currentState & 1) == 1) currentState++;
                        stateCount[currentState]++;
                    } else {
                        if ((currentState & 1) == 0) {
                            if (currentState == 4) {
                                if (foundPatternCross(stateCount)) {
                                    boolean confirmed = handlePossibleCenter(stateCount, i, j, false);
                                    if (confirmed) {
                                        clear(stateCount);
                                        currentState = 0;
                                    } else {
                                        shift2(stateCount);
                                        currentState = 3;
                                    }
                                } else {
                                    shift2(stateCount);
                                    currentState = 3;
                                }
                            } else {
                                stateCount[++currentState]++;
                            }
                        } else {
                            stateCount[currentState]++;
                        }
                    }
                }
                if (foundPatternCross(stateCount)) {
                    handlePossibleCenter(stateCount, i, maxJ, false);
                }
            }
            return new ArrayList<>(getPossibleCenters());
        }

        private static void clear(int[] s) {
            s[0] = s[1] = s[2] = s[3] = s[4] = 0;
        }

        private static void shift2(int[] s) {
            s[0] = s[2];
            s[1] = s[3];
            s[2] = s[4];
            s[3] = 1;
            s[4] = 0;
        }
    }
}
