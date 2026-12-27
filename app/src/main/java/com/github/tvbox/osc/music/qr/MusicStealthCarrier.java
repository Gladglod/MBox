package com.github.tvbox.osc.music.qr;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.Decoder;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.EnumMap;
import java.util.Map;

/**
 * 隐形载波纯 Java 核心：EC H 矩阵生成与正弦载波像素嵌入（零 Android 依赖，可在 JVM 与设备 ART 直接运行）。
 */
public final class MusicStealthCarrier {
    private MusicStealthCarrier() {
    }

    /** 以 EC H 纠错、0 静区编码完整帧，并做纯矩阵解码自校验；返回不含静区的 dim×dim 矩阵。 */
    public static BitMatrix buildEcHMatrix(String frame) {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H);
        hints.put(EncodeHintType.MARGIN, 0);
        QRCodeWriter writer = new QRCodeWriter();
        BitMatrix matrix;
        try {
            matrix = writer.encode(frame, BarcodeFormat.QR_CODE, 0, 0, hints);
            // 注意：ZXing 3.3.0 Decoder.decode 成功返回时不会 remask，会把传入矩阵留在去掩码状态！
            // 因此必须传入副本解码，严禁直接传 matrix。
            String check = new Decoder().decode((BitMatrix) matrix.clone()).getText();
            if (!frame.equals(check)) throw new IllegalStateException("EC H self-check mismatch");
        } catch (Exception e) {
            throw new IllegalArgumentException("EC H encode failed: " + e.getMessage(), e);
        }
        return matrix;
    }

    /** 与解码端一致的 8 点子采样位置与一维余弦权重，用于计算底图在载波投影上的固有偏置 */
    private static final int K = 8;
    private static final double[] POS = new double[K];
    private static final double[] COS1 = new double[K];
    /** S = Σ (cos_i * cos_j)^2，即模块内载波与匹配滤波权重的投影系数 */
    private static final double PROJ_NORM;

    static {
        for (int i = 0; i < K; i++) {
            POS[i] = 0.07 + 0.86 * i / (double) (K - 1);
            COS1[i] = Math.cos(2 * Math.PI * POS[i]);
        }
        double sumSq = 0;
        for (double c : COS1) sumSq += c * c;
        PROJ_NORM = sumSq * sumSq;
    }

    /**
     * 在 boxSize × boxSize 艺术底图像素数组上按居中 Profile 嵌入亮度 + 色度正弦载波。
     * <p>关键抗干扰处理（偏置预补偿）：底图/文字本身在模块载波投影上可能带有很大偏置
     * （尤其高对比大字边缘），若直接加幅度仅 ±A_L 的载波，解码相关值会被底图偏置淹没。
     * 这里先按与解码端完全相同的 8×8 采样网格计算每个模块底图的亮度偏置 baseDot，
     * 再把该模块的亮度载波幅度局部调整为 (sign*A_L - baseDot/PROJ_NORM)，
     * 使「底图 + 载波」在模块上的总投影恰好等于 sign*A_L*PROJ_NORM，从而文字/插画可与载波共存。</p>
     */
    public static void embedCarrierPixels(int[] pixels, int boxSize, BitMatrix matrix,
                                          double lumaAmp, double chromaAmp) {
        int cell = MusicStealthSpec.CELL_PX;
        int dim = matrix.getWidth();
        if (dim > MusicStealthSpec.SPAN || (MusicStealthSpec.SPAN - dim) % 2 != 0) {
            throw new IllegalArgumentException("matrix dim " + dim + " exceeds SPAN " + MusicStealthSpec.SPAN);
        }
        int offsetModules = (MusicStealthSpec.SPAN - dim) / 2;
        int startPx = MusicStealthSpec.GRID_ORIGIN_IN_BOX + offsetModules * cell;

        double[] carrier = new double[cell * cell];
        for (int dy = 0; dy < cell; dy++) {
            double cy = Math.cos(2 * Math.PI * (dy + 0.5) / cell);
            for (int dx = 0; dx < cell; dx++) {
                double cx = Math.cos(2 * Math.PI * (dx + 0.5) / cell);
                carrier[dy * cell + dx] = cx * cy;
            }
        }

        for (int r = 0; r < dim; r++) {
            int y0 = startPx + r * cell;
            for (int c = 0; c < dim; c++) {
                int x0 = startPx + c * cell;
                double sign = matrix.get(c, r) ? -1.0 : 1.0;
                double biasK = baseProjection(pixels, boxSize, x0, y0, cell) / PROJ_NORM;
                double effLuma = sign * lumaAmp - biasK;
                for (int dy = 0; dy < cell; dy++) {
                    int rowBase = (y0 + dy) * boxSize + x0;
                    int carBase = dy * cell;
                    for (int dx = 0; dx < cell; dx++) {
                        double cv = carrier[carBase + dx];
                        double dL = effLuma * cv;
                        double dC = sign * chromaAmp * cv;
                        int p = pixels[rowBase + dx];
                        int nr = clamp255(((p >> 16) & 255) + dL + dC);
                        int ng = clamp255(((p >> 8) & 255) + dL + MusicStealthSpec.CHROMA_GREEN_COMP * dC);
                        int nb = clamp255((p & 255) + dL);
                        pixels[rowBase + dx] = 0xFF000000 | (nr << 16) | (ng << 8) | nb;
                    }
                }
            }
        }
    }

    /** 计算模块内底图亮度与载波匹配滤波权重的内积（与解码端 correlateAll 相同的采样几何） */
    private static double baseProjection(int[] pixels, int boxSize, int x0, int y0, int cell) {
        double dot = 0;
        for (int j = 0; j < K; j++) {
            double sy = y0 + POS[j] * cell;
            double wy = COS1[j];
            for (int i = 0; i < K; i++) {
                double sx = x0 + POS[i] * cell;
                double w = wy * COS1[i];
                int xI = (int) Math.floor(sx);
                int yI = (int) Math.floor(sy);
                if (xI < 0 || yI < 0 || xI >= boxSize - 1 || yI >= boxSize - 1) continue;
                double tx = sx - xI;
                double ty = sy - yI;
                int p00 = pixels[yI * boxSize + xI];
                int p10 = pixels[yI * boxSize + xI + 1];
                int p01 = pixels[(yI + 1) * boxSize + xI];
                int p11 = pixels[(yI + 1) * boxSize + xI + 1];
                double r = bilinear((p00 >> 16) & 255, (p10 >> 16) & 255, (p01 >> 16) & 255, (p11 >> 16) & 255, tx, ty);
                double g = bilinear((p00 >> 8) & 255, (p10 >> 8) & 255, (p01 >> 8) & 255, (p11 >> 8) & 255, tx, ty);
                double b = bilinear(p00 & 255, p10 & 255, p01 & 255, p11 & 255, tx, ty);
                double lum = 0.299 * r + 0.587 * g + 0.114 * b;
                dot += lum * w;
            }
        }
        return dot;
    }

    private static double bilinear(int p00, int p10, int p01, int p11, double tx, double ty) {
        return p00 * (1 - tx) * (1 - ty) + p10 * tx * (1 - ty) + p01 * (1 - tx) * ty + p11 * tx * ty;
    }

    private static int clamp255(double v) {
        int i = (int) Math.round(v);
        return i < 0 ? 0 : Math.min(255, i);
    }
}
