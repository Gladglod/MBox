package com.github.tvbox.osc.music.air;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import com.github.tvbox.osc.music.qr.MusicStealthSpec;
import com.google.zxing.common.BitMatrix;

import java.util.List;
import java.util.Locale;

/**
 * 「屏幕对传」发送端渲染器（方案 3：互补帧时间频闪）。
 *
 * <p>与静态隐形海报共用同一套固定几何（{@link MusicStealthSpec}：2048×2560 画布、中央 137 模块标准网格、
 * 四角黑胶锚点），因此接收端可以直接复用 {@code MusicStealthDecoder}。区别在于：这里不做静态低幅度载波，
 * 而是把底图先画好（载波网格区域内保持平滑暖色渐变、不放高对比文字，避免模块偏置），
 * 再生成一对互补相位帧：在<b>线性光空间</b>对 RGB 乘性调制 {@code 1 ± amp·cv}（amp=0.42，符号由二维码模块决定），
 * 两帧线性平均严格还原底图（人眼积分看到稳定暖色画面），摄像头短曝光单帧则能看到强载波图案。</p>
 */
public final class AirSendPoster {
    private static final int CELL = MusicStealthSpec.CELL_PX;
    private static final double[] CARRIER = new double[CELL * CELL];
    private static final double[] SRGB_TO_LIN = new double[256];
    private static final int LUT_SIZE = 4096;
    private static final int[] LIN_TO_SRGB = new int[LUT_SIZE + 1];

    static {
        for (int dy = 0; dy < CELL; dy++) {
            double cy = Math.cos(2 * Math.PI * (dy + 0.5) / CELL);
            for (int dx = 0; dx < CELL; dx++) {
                double cx = Math.cos(2 * Math.PI * (dx + 0.5) / CELL);
                CARRIER[dy * CELL + dx] = cx * cy;
            }
        }
        for (int i = 0; i < 256; i++) {
            double v = i / 255.0;
            SRGB_TO_LIN[i] = v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        }
        for (int i = 0; i <= LUT_SIZE; i++) {
            double lin = i / (double) LUT_SIZE;
            double s = lin <= 0.0031308 ? lin * 12.92 : 1.055 * Math.pow(lin, 1.0 / 2.4) - 0.055;
            int b = (int) Math.round(s * 255.0);
            LIN_TO_SRGB[i] = Math.max(0, Math.min(255, b));
        }
    }

    private AirSendPoster() {
    }

    private static int toSrgb(double lin) {
        if (lin <= 0) return 0;
        if (lin >= 1) return 255;
        int idx = (int) Math.round(lin * LUT_SIZE);
        if (idx < 0) idx = 0;
        if (idx > LUT_SIZE) idx = LUT_SIZE;
        return LIN_TO_SRGB[idx];
    }

    /** 绘制发送端底图（人眼在频闪积分后看到的画面；载波网格区域内只有平滑暖色渐变与锚点） */
    public static Bitmap buildBase(String title, int trackCount, List<String> trackLines) {
        int W = MusicStealthSpec.POSTER_W;
        int H = MusicStealthSpec.POSTER_H;
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float wf = W, hf = H;

        // 暖色基底（整体控制在中高亮度但不过曝，线性光乘性调制不会削顶）
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, 0, wf, hf,
                new int[]{0xFF6B3327, 0xFFB56A45, 0xFF7E4030}, new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, wf, hf, p);
        p.setShader(null);

        drawGlowOrb(c, wf * 0.16f, hf * 0.18f, wf * 0.50f, 0x55FFB347, p);
        drawGlowOrb(c, wf * 0.86f, hf * 0.20f, wf * 0.46f, 0x44FF6B5E, p);
        drawGlowOrb(c, wf * 0.82f, hf * 0.66f, wf * 0.54f, 0x44FFD166, p);
        drawGlowOrb(c, wf * 0.18f, hf * 0.78f, wf * 0.46f, 0x44E85D75, p);
        drawGlowOrb(c, wf * 0.50f, hf * 0.50f, wf * 0.56f, 0x3DFF9E5E, p);

        // 全幅流光丝带（低对比，避开 12px 周期规则条纹）
        for (int k = 0; k < 7; k++) {
            Path path = new Path();
            float yBase = hf * (0.10f + k * 0.13f);
            path.moveTo(-80, yBase);
            path.cubicTo(wf * 0.26f, yBase - 200, wf * 0.42f, yBase + 240, wf * 0.66f, yBase - 30);
            path.cubicTo(wf * 0.84f, yBase - 150, wf * 0.94f, yBase + 100, wf + 80, yBase + 20);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(22f + (k % 4) * 10f);
            p.setColor(k % 3 == 0 ? 0x1EFFE6C8 : (k % 3 == 1 ? 0x18FFF8EC : 0x14FF9A6C));
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);

        // 中央声波涟漪环（低透明）
        float ringCx = wf * 0.5f, ringCy = hf * 0.56f;
        float[] ringR = {250f, 420f, 590f, 760f, 930f};
        for (int i = 0; i < ringR.length; i++) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(i % 2 == 0 ? 3.2f : 2.2f);
            p.setColor(i % 2 == 0 ? 0x1AFFD9A0 : 0x14FFF3E0);
            c.drawCircle(ringCx, ringCy, ringR[i], p);
        }
        p.setStyle(Paint.Style.FILL);

        // 顶部标题 + 前 10 首曲目（全部在载波网格之外）
        p.setTextAlign(Paint.Align.LEFT);
        p.setFakeBoldText(true);
        p.setTextSize(60f);
        p.setColor(0xFFFFF4E4);
        drawEllipsized(c, title == null || title.isEmpty() ? "MBox 歌单" : title, 110f, 140f, wf - 220f, p);
        p.setFakeBoldText(false);
        p.setTextSize(27f);
        p.setColor(0xE0F5DFC8);
        c.drawText(String.format(Locale.US, "共收录 %d 首 · 屏幕对传（时间频闪）", Math.max(0, trackCount)),
                110f, 194f, p);

        p.setFakeBoldText(true);
        p.setTextSize(22f);
        p.setColor(0xFFFFC46B);
        c.drawText("TRACKLIST  ·  TOP " + (trackLines == null ? 0 : Math.min(10, trackLines.size())), 110f, 240f, p);
        p.setFakeBoldText(false);
        p.setColor(0x66FFC46B);
        c.drawRect(110f, 254f, wf - 110f, 256.5f, p);

        if (trackLines != null) {
            int count = Math.min(10, trackLines.size());
            for (int i = 0; i < count; i++) {
                boolean right = i >= 5;
                float x = right ? 1060f : 110f;
                // 与左上/右上锚点（外盘顶边 y=428）保持 20px 以上间距，避免摄像头降采样后文字与白环粘连
                float y = 280f + (i % 5) * 31f;
                p.setColor(0xFFFFC46B);
                p.setFakeBoldText(true);
                p.setTextSize(23f);
                c.drawText(String.format(Locale.US, "%02d", i + 1), x, y, p);
                p.setFakeBoldText(false);
                p.setColor(0xF2FFF3E2);
                p.setTextSize(24f);
                drawEllipsized(c, trackLines.get(i), x + 44f, y, 800f, p);
            }
        }

        // 4 个黑胶艺术锚点（静态，两相位一致，供接收端定位）
        float[] center = new float[2];
        for (int i = 0; i < 4; i++) {
            MusicStealthSpec.anchorPosterCenter(i, center);
            drawVinylAnchor(c, center[0], center[1], p);
        }

        // 底部说明（载波网格之外）
        p.setTextAlign(Paint.Align.CENTER);
        p.setFakeBoldText(true);
        p.setTextSize(27f);
        p.setColor(0xD8FFD9A8);
        c.drawText("MBOX  ·  AIR DROP  ·  屏幕对传", wf * 0.5f, 2375f, p);
        p.setFakeBoldText(false);
        p.setTextSize(25f);
        p.setColor(0xCCF5E2CC);
        c.drawText("对方打开 MBox「我的 → 导入歌单 → 屏幕对传接收」，将摄像头对准本屏幕",
                wf * 0.5f, 2425f, p);
        p.setTextAlign(Paint.Align.LEFT);
        return bmp;
    }

    /**
     * 由底图 + EC H 二维码矩阵生成一对互补相位帧（线性光乘性调制 ±amp·cv）。
     * 两帧像素在线性光下平均严格等于底图，避免人眼看到明暗闪动；单帧保留强载波供摄像头解码。
     */
    public static Bitmap[] buildPhaseBitmaps(Bitmap base, BitMatrix matrix, double amp) {
        int dim = matrix.getWidth();
        if (dim > MusicStealthSpec.SPAN || (MusicStealthSpec.SPAN - dim) % 2 != 0) {
            throw new IllegalArgumentException("matrix dim " + dim + " exceeds SPAN " + MusicStealthSpec.SPAN);
        }
        int offset = (MusicStealthSpec.SPAN - dim) / 2;
        int startX = Math.round(MusicStealthSpec.gridOriginPosterX()) + offset * CELL;
        int startY = Math.round(MusicStealthSpec.gridOriginPosterY()) + offset * CELL;
        int side = dim * CELL;

        int[] basePx = new int[side * side];
        base.getPixels(basePx, 0, side, startX, startY, side, side);
        int[] pxA = basePx.clone();
        int[] pxB = basePx.clone();

        for (int r = 0; r < dim; r++) {
            for (int col = 0; col < dim; col++) {
                double sign = matrix.get(col, r) ? -1.0 : 1.0;
                double signedAmp = sign * amp;
                for (int dy = 0; dy < CELL; dy++) {
                    int rowBase = (r * CELL + dy) * side + col * CELL;
                    int carBase = dy * CELL;
                    for (int dx = 0; dx < CELL; dx++) {
                        int idx = rowBase + dx;
                        int px = basePx[idx];
                        double lr = SRGB_TO_LIN[(px >> 16) & 255];
                        double lg = SRGB_TO_LIN[(px >> 8) & 255];
                        double lb = SRGB_TO_LIN[px & 255];
                        double d = signedAmp * CARRIER[carBase + dx];
                        double fa = 1.0 + d;
                        double fb = 1.0 - d;
                        pxA[idx] = 0xFF000000 | (toSrgb(lr * fa) << 16) | (toSrgb(lg * fa) << 8) | toSrgb(lb * fa);
                        pxB[idx] = 0xFF000000 | (toSrgb(lr * fb) << 16) | (toSrgb(lg * fb) << 8) | toSrgb(lb * fb);
                    }
                }
            }
        }

        Bitmap a = base.copy(Bitmap.Config.ARGB_8888, true);
        Bitmap b = base.copy(Bitmap.Config.ARGB_8888, true);
        a.setPixels(pxA, 0, side, startX, startY, side, side);
        b.setPixels(pxB, 0, side, startX, startY, side, side);
        return new Bitmap[]{a, b};
    }

    private static void drawGlowOrb(Canvas c, float cx, float cy, float radius, int centerColor, Paint p) {
        RadialGradient g = new RadialGradient(cx, cy, radius,
                new int[]{centerColor, (centerColor & 0x00FFFFFF) | 0x22000000, centerColor & 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(g);
        c.drawCircle(cx, cy, radius, p);
        p.setShader(null);
    }

    /**
     * 屏幕对传专用锚点：更大的纯白外盘 + 深色内盘 + 暖金圆心，摄像头下高对比且便于亮斑检测；
     * 与静态海报锚点（r=46/38）不同，但接收端 AirAnchorFinder 专门适配该尺寸并直接传锚点中心给解码器。
     */
    private static void drawVinylAnchor(Canvas canvas, float cx, float cy, Paint p) {
        p.setShader(new RadialGradient(cx, cy, 62f,
                0x66FFB347, 0x00FFB347, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, 62f, p);
        p.setShader(null);
        p.setColor(0xFFFFFFFF);
        canvas.drawCircle(cx, cy, 50f, p);
        p.setColor(0xFF0A0806);
        canvas.drawCircle(cx, cy, 30f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(0xFF3A2A22);
        canvas.drawCircle(cx, cy, 24f, p);
        canvas.drawCircle(cx, cy, 19f, p);
        canvas.drawCircle(cx, cy, 14.5f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFC46B);
        canvas.drawCircle(cx, cy, 10f, p);
        p.setColor(0xFF0A0806);
        canvas.drawCircle(cx, cy, 3.5f, p);
    }

    private static void drawEllipsized(Canvas canvas, String text, float x, float y, float maxW, Paint p) {
        if (text == null) return;
        if (p.measureText(text) <= maxW) {
            canvas.drawText(text, x, y, p);
            return;
        }
        String dots = "...";
        int lo = 0, hi = text.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (p.measureText(text, 0, mid) + p.measureText(dots) <= maxW) lo = mid;
            else hi = mid - 1;
        }
        canvas.drawText(text.substring(0, lo) + dots, x, y, p);
    }
}
