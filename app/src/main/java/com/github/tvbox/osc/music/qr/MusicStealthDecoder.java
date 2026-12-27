package com.github.tvbox.osc.music.qr;

import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.Decoder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 隐形载波海报解码器（纯 Java，仅依赖 ZXing core，不引用 Android 类）：
 * 1. 在 4 个标称锚点位置附近的窗口内搜索「亮外环 + 暗内盘」的黑胶锚点并做暗像素质心精修；
 * 2. 由 4 个锚点中心解出「标准网格坐标 → 图像像素坐标」的单应矩阵（支持缩放、旋转与透视倾斜）；
 * 3. 在整个 SPAN × SPAN 标准网格上对亮度 Y 与色度 F=R-G 分别做载波匹配滤波（内积，自动去模块直流），
 *    按各自标准差归一化后分集融合为 Score；
 * 4. 枚举合法二维码版本边长 dim（%4==1 且 <=SPAN），取居中 dim×dim 子矩阵，用多分位阈值扫描 +
 *    ZXing 纯矩阵 Decoder 解码，并以 MusicQrCodec.isShardFrame 严格校验帧头/批次/分片格式。
 */
public final class MusicStealthDecoder {
    /** 单模块内一维子采样点位置（中心对称分布，保证 cos 权重之和为 0） */
    private static final int K = 8;
    private static final double[] POS = new double[K];
    private static final double[] COS1 = new double[K];

    static {
        for (int i = 0; i < K; i++) {
            POS[i] = 0.07 + 0.86 * i / (double) (K - 1);
            COS1[i] = Math.cos(2 * Math.PI * POS[i]);
        }
    }

    private MusicStealthDecoder() {
    }

    /** 识别单张海报中的一个有效分片帧；未识别到时返回 null。 */
    public static String decodeFirstFrame(int[] pixels, int width, int height) {
        List<String> frames = decode(pixels, width, height);
        return frames.isEmpty() ? null : frames.get(0);
    }

    /** 识别单张隐形海报，返回解析成功的分片帧列表（通常 0 或 1 个）。 */
    public static List<String> decode(int[] pixels, int width, int height) {
        if (pixels == null || width < 200 || height < 200 || pixels.length < width * height) {
            return new ArrayList<>();
        }
        float[][] centers = findAnchors(pixels, width, height);
        if (centers == null) return new ArrayList<>();
        return decodeWithAnchors(pixels, width, height, centers);
    }

    /**
     * 已知 4 个锚点中心（顺序：0=左上, 1=右上, 2=左下, 3=右下）时直接解单应并解码。
     * 屏幕对传接收端由 {@code AirAnchorFinder} 定位到锚点后走此入口。
     */
    public static List<String> decodeWithAnchors(int[] pixels, int width, int height, float[][] centers) {
        List<String> out = new ArrayList<>();
        if (pixels == null || width < 200 || height < 200 || pixels.length < width * height
                || centers == null || centers.length < 4) {
            return out;
        }

        // 标准网格坐标 -> 像素坐标 的单应矩阵 [a,b,c, d,e,f, g,h]
        double span = MusicStealthSpec.SPAN;
        double off = MusicStealthSpec.ANCHOR_OFFSET_MODULES;
        double[] gx = {-off, span + off, -off, span + off};
        double[] gy = {-off, -off, span + off, span + off};
        double[] xs = {centers[0][0], centers[1][0], centers[2][0], centers[3][0]};
        double[] ys = {centers[0][1], centers[1][1], centers[2][1], centers[3][1]};
        double[] h = solveHomography(gx, gy, xs, ys);
        if (h == null) return out;

        int n = MusicStealthSpec.SPAN;
        double[][] sL = new double[n][n];
        double[][] sC = new double[n][n];
        correlateAll(pixels, width, height, h, sL, sC);

        double sigmaL = stddev(sL, n);
        double sigmaC = stddev(sC, n);

        // JPEG 4:2:0 色度子采样+粗量化会严重衰减色度载波，因此分级解码：
        // 1) 亮度通道单独解码（抗 JPEG/缩放/黑白滤镜的主力，最快路径）；
        // 2) 色度通道单独解码（PNG 原图/无损传输下色度信号强且零亮度纹理干扰）；
        // 3) 阻尼加权融合兜底（色度权重按 sigmaC/(sigmaC+40) 阻尼，防止纯噪声弱通道喧宾夺主）。
        // 屏幕对传的互补相位帧中，反相位帧相当于整个载波符号取反（二维码矩阵取反），
        // 因此正常极性全部失败后再用反极性重试一次，兼容摄像头随机抓到 A/B 任一相位。
        String hit = decodeAttempt(sL, sC, sigmaL, sigmaC, false);
        if (hit == null) hit = decodeAttempt(sL, sC, sigmaL, sigmaC, true);
        if (hit != null) out.add(hit);
        return out;
    }

    private static String decodeAttempt(double[][] sL, double[][] sC,
                                        double sigmaL, double sigmaC, boolean inverted) {
        double sign = inverted ? -1.0 : 1.0;
        if (sigmaL > 4.0) {
            String hit = tryDecodeMatrix(sL, sign / sigmaL, null, 0.0);
            if (hit != null) return hit;
        }
        if (sigmaC > 4.0) {
            String hit = tryDecodeMatrix(sC, sign / sigmaC, null, 0.0);
            if (hit != null) return hit;
        }
        if (sigmaL > 4.0 && sigmaC > 4.0) {
            double extraWeight = (0.35 * sigmaC / (sigmaC + 40.0)) / sigmaC;
            String hit = tryDecodeMatrix(sL, sign / sigmaL, sC, sign * extraWeight);
            if (hit != null) return hit;
        }
        return null;
    }

    private static String tryDecodeMatrix(double[][] score, double wMain, double[][] extra, double wExtra) {
        int n = MusicStealthSpec.SPAN;
        double[] quantiles = {0.50, 0.47, 0.53, 0.44, 0.56, 0.40, 0.60, 0.36, 0.64, 0.32, 0.68};
        Decoder decoder = new Decoder();
        // 枚举所有合法二维码边长（V1=21 ~ V30=137，步长 4）；小歌单帧可能只有 V4~V16，
        // 若下限设得过高（如 61）会导致 1~4 首小歌单导出的海报完全无法识别。
        for (int dim = n; dim >= 21; dim -= 4) {
            int offset = (n - dim) / 2;
            double[] vals = new double[dim * dim];
            int k = 0;
            for (int r = 0; r < dim; r++) {
                for (int c = 0; c < dim; c++) {
                    double v = wMain * score[offset + r][offset + c];
                    if (extra != null) v += wExtra * extra[offset + r][offset + c];
                    vals[k++] = v;
                }
            }
            double[] sub = vals.clone();
            Arrays.sort(sub);
            for (double q : quantiles) {
                double thr = sub[(int) (q * (sub.length - 1))];
                BitMatrix bm = new BitMatrix(dim, dim);
                for (int r = 0; r < dim; r++) {
                    for (int c = 0; c < dim; c++) {
                        if (vals[r * dim + c] > thr) bm.set(c, r);
                    }
                }
                try {
                    // bm 每次新建仅解一次；即使 ZXing 成功路径不 remask 也不影响后续迭代
                    String text = decoder.decode(bm).getText();
                    if (MusicQrCodec.isShardFrame(text)) return text;
                } catch (Throwable ignored) {
                    // 继续尝试下一阈值或候选维度
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ 网格相关计算

    private static void correlateAll(int[] pixels, int w, int h, double[] hom, double[][] sL, double[][] sC) {
        int n = MusicStealthSpec.SPAN;
        for (int gy = 0; gy < n; gy++) {
            for (int gx = 0; gx < n; gx++) {
                double dotY = 0;
                double dotC = 0;
                for (int j = 0; j < K; j++) {
                    double yy = gy + POS[j];
                    double wy = COS1[j];
                    for (int i = 0; i < K; i++) {
                        double xx = gx + POS[i];
                        double wt = wy * COS1[i];
                        double denom = hom[6] * xx + hom[7] * yy + 1.0;
                        double px = (hom[0] * xx + hom[1] * yy + hom[2]) / denom;
                        double py = (hom[3] * xx + hom[4] * yy + hom[5]) / denom;
                        int rgb = sampleBilinear(pixels, w, h, px, py);
                        if (rgb < 0) continue;
                        int r = (rgb >> 16) & 0xFF;
                        int g = (rgb >> 8) & 0xFF;
                        int b = rgb & 0xFF;
                        double lum = 0.299 * r + 0.587 * g + 0.114 * b;
                        dotY += lum * wt;
                        dotC += (r - g) * wt;
                    }
                }
                // 黑模块 dL、dC 均为负，取负号使黑模块得分为正
                sL[gy][gx] = -dotY;
                sC[gy][gx] = -dotC;
            }
        }
    }

    /** 双线性采样 ARGB；越界返回 -1（调用处跳过，等价不贡献权重，影响极小） */
    private static int sampleBilinear(int[] pixels, int w, int h, double fx, double fy) {
        int x0 = (int) Math.floor(fx);
        int y0 = (int) Math.floor(fy);
        if (x0 < 0 || y0 < 0 || x0 >= w - 1 || y0 >= h - 1) return -1;
        if ((long) (y0 + 1) * w + (x0 + 1) >= pixels.length) return -1;
        double tx = fx - x0, ty = fy - y0;
        int p00 = pixels[y0 * w + x0];
        int p10 = pixels[y0 * w + x0 + 1];
        int p01 = pixels[(y0 + 1) * w + x0];
        int p11 = pixels[(y0 + 1) * w + x0 + 1];
        int r = (int) Math.round(((p00 >> 16) & 255) * (1 - tx) * (1 - ty)
                + ((p10 >> 16) & 255) * tx * (1 - ty) + ((p01 >> 16) & 255) * (1 - tx) * ty
                + ((p11 >> 16) & 255) * tx * ty);
        int g = (int) Math.round(((p00 >> 8) & 255) * (1 - tx) * (1 - ty)
                + ((p10 >> 8) & 255) * tx * (1 - ty) + ((p01 >> 8) & 255) * (1 - tx) * ty
                + ((p11 >> 8) & 255) * tx * ty);
        int b = (int) Math.round((p00 & 255) * (1 - tx) * (1 - ty)
                + (p10 & 255) * tx * (1 - ty) + (p01 & 255) * (1 - tx) * ty
                + (p11 & 255) * tx * ty);
        return (r << 16) | (g << 8) | b;
    }

    private static double stddev(double[][] m, int n) {
        double sum = 0;
        for (int r = 0; r < n; r++) for (int c = 0; c < n; c++) sum += m[r][c];
        double mean = sum / (n * (double) n);
        double var = 0;
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                double d = m[r][c] - mean;
                var += d * d;
            }
        }
        return Math.sqrt(var / (n * (double) n));
    }

    // ------------------------------------------------------------------ 单应求解（Gauss 消元）

    /** 求把 (gx[i], gy[i]) 映射到 (xs[i], ys[i]) 的单应矩阵 [a,b,c,d,e,f,g,h] */
    private static double[] solveHomography(double[] gx, double[] gy, double[] xs, double[] ys) {
        double[][] a = new double[8][9];
        for (int i = 0; i < 4; i++) {
            double u = gx[i], v = gy[i], x = xs[i], y = ys[i];
            int r1 = 2 * i, r2 = 2 * i + 1;
            a[r1][0] = u; a[r1][1] = v; a[r1][2] = 1;
            a[r1][6] = -x * u; a[r1][7] = -x * v; a[r1][8] = x;
            a[r2][3] = u; a[r2][4] = v; a[r2][5] = 1;
            a[r2][6] = -y * u; a[r2][7] = -y * v; a[r2][8] = y;
        }
        for (int col = 0; col < 8; col++) {
            int pivot = col;
            for (int r = col + 1; r < 8; r++) {
                if (Math.abs(a[r][col]) > Math.abs(a[pivot][col])) pivot = r;
            }
            if (Math.abs(a[pivot][col]) < 1e-12) return null;
            double[] tmp = a[col]; a[col] = a[pivot]; a[pivot] = tmp;
            for (int r = 0; r < 8; r++) {
                if (r == col) continue;
                double factor = a[r][col] / a[col][col];
                for (int k = col; k <= 8; k++) a[r][k] -= factor * a[col][k];
            }
        }
        double[] h = new double[8];
        for (int i = 0; i < 8; i++) h[i] = a[i][8] / a[i][i];
        return h;
    }

    // ------------------------------------------------------------------ 黑胶艺术锚点定位

    private static float[][] findAnchors(int[] pixels, int w, int h) {
        float[][] out = new float[4][2];
        float[] tmp = new float[2];
        double minSide = Math.min(w, h);
        double scale = minSide / MusicStealthSpec.POSTER_W;
        for (int i = 0; i < 4; i++) {
            MusicStealthSpec.anchorPosterCenter(i, tmp);
            // 按整图宽/高比例映射标称位置（兼容轻微非等比压缩）
            double nominalX = (tmp[0] / (double) MusicStealthSpec.POSTER_W) * w;
            double nominalY = (tmp[1] / (double) MusicStealthSpec.POSTER_H) * h;
            int searchX = (int) Math.round(0.055 * w);
            int searchY = (int) Math.round(0.055 * h);
            int step = Math.max(2, (int) Math.round(3.0 * scale));
            double s = scale; // 局部像素缩放因子近似

            double bestScore = -1;
            int bestX = (int) nominalX, bestY = (int) nominalY;
            int xStart = Math.max(0, (int) nominalX - searchX);
            int xEnd = Math.min(w - 1, (int) nominalX + searchX);
            int yStart = Math.max(0, (int) nominalY - searchY);
            int yEnd = Math.min(h - 1, (int) nominalY + searchY);
            for (int y = yStart; y <= yEnd; y += step) {
                for (int x = xStart; x <= xEnd; x += step) {
                    double sc = ringScore(pixels, w, h, x, y, s);
                    if (sc > bestScore) {
                        bestScore = sc;
                        bestX = x;
                        bestY = y;
                    }
                }
            }
            if (bestScore < 55) return null;

            // 细步长 1px 二次搜索
            int fineStepRange = step * 2;
            for (int y = bestY - fineStepRange; y <= bestY + fineStepRange; y++) {
                for (int x = bestX - fineStepRange; x <= bestX + fineStepRange; x++) {
                    if (x < 0 || y < 0 || x >= w || y >= h) continue;
                    double sc = ringScore(pixels, w, h, x, y, s);
                    if (sc > bestScore) {
                        bestScore = sc;
                        bestX = x;
                        bestY = y;
                    }
                }
            }

            // 黑胶暗像素质心精修（迭代 3 次收敛，排除外白环与中心亮标）
            double cx = bestX, cy = bestY;
            double rad = MusicStealthSpec.ANCHOR_DISC_R * s * 0.92;
            for (int it = 0; it < 3; it++) {
                double sx = 0, sy = 0;
                int cnt = 0;
                int rInt = (int) Math.ceil(rad);
                for (int dy = -rInt; dy <= rInt; dy++) {
                    for (int dx = -rInt; dx <= rInt; dx++) {
                        if (dx * dx + dy * dy > rad * rad) continue;
                        int px = (int) Math.round(cx) + dx;
                        int py = (int) Math.round(cy) + dy;
                        if (px < 0 || py < 0 || px >= w || py >= h) continue;
                        int rgb = pixels[py * w + px];
                        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                        double lum = 0.299 * r + 0.587 * g + 0.114 * b;
                        if (lum < 85) {
                            sx += px; sy += py; cnt++;
                        }
                    }
                }
                if (cnt > 20) {
                    cx = sx / cnt;
                    cy = sy / cnt;
                }
            }
            out[i][0] = (float) cx;
            out[i][1] = (float) cy;
        }

        // 基本几何合理性校验（四点围成的大致四边形，对边长差距在透视合理范围内）
        double topW = dist(out[0], out[1]);
        double botW = dist(out[2], out[3]);
        double leftH = dist(out[0], out[2]);
        double rightH = dist(out[1], out[3]);
        double meanW = (topW + botW) * 0.5;
        double meanH = (leftH + rightH) * 0.5;
        if (meanW < minSide * 0.4 || meanH < minSide * 0.4) return null;
        if (Math.min(topW, botW) / Math.max(topW, botW) < 0.6) return null;
        if (Math.min(leftH, rightH) / Math.max(leftH, rightH) < 0.6) return null;
        double ratio = meanW / meanH;
        if (ratio < 0.7 || ratio > 1.4) return null;
        return out;
    }

    private static double dist(float[] a, float[] b) {
        return Math.hypot(a[0] - b[0], a[1] - b[1]);
    }

    /** 外白环（r≈43s）与内黑胶盘两圈（r≈20s、29s）的对比度评分；不满足环结构返回 -1 */
    private static double ringScore(int[] pixels, int w, int h, double cx, double cy, double s) {
        double rRing = 43.0 * s;
        double ringSum = 0;
        int ringLit = 0;
        int ringCount = 32;
        double meanInnerProbe = innerMean(pixels, w, h, cx, cy, s);
        if (meanInnerProbe < 0 || meanInnerProbe > 115) return -1;
        for (int i = 0; i < ringCount; i++) {
            double ang = 2 * Math.PI * i / ringCount;
            int px = (int) Math.round(cx + rRing * Math.cos(ang));
            int py = (int) Math.round(cy + rRing * Math.sin(ang));
            long idx = (long) py * w + px;
            if (px < 0 || py < 0 || px >= w || py >= h || idx < 0 || idx >= pixels.length) return -1;
            int rgb = pixels[(int) idx];
            double lum = 0.299 * ((rgb >> 16) & 255) + 0.587 * ((rgb >> 8) & 255) + 0.114 * (rgb & 255);
            ringSum += lum;
            if (lum > meanInnerProbe + 60) ringLit++;
        }
        if (ringLit < ringCount * 0.78) return -1;
        double meanRing = ringSum / ringCount;
        double contrast = meanRing - meanInnerProbe;
        return contrast > 60 ? contrast : -1;
    }

    private static double innerMean(int[] pixels, int w, int h, double cx, double cy, double s) {
        double sum = 0;
        int cnt = 0;
        double[] radii = {19.0 * s, 28.0 * s};
        for (double rad : radii) {
            for (int i = 0; i < 16; i++) {
                double ang = 2 * Math.PI * (i + 0.5) / 16.0;
                int px = (int) Math.round(cx + rad * Math.cos(ang));
                int py = (int) Math.round(cy + rad * Math.sin(ang));
                long idx = (long) py * w + px;
                if (px < 0 || py < 0 || px >= w || py >= h || idx < 0 || idx >= pixels.length) return -1;
                int rgb = pixels[(int) idx];
                sum += 0.299 * ((rgb >> 16) & 255) + 0.587 * ((rgb >> 8) & 255) + 0.114 * (rgb & 255);
                cnt++;
            }
        }
        return cnt > 0 ? sum / cnt : -1;
    }
}
