package com.github.tvbox.osc.music.qr;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

import com.google.zxing.common.BitMatrix;

import java.util.List;
import java.util.Locale;

/**
 * 封面背景隐形歌单海报：以「用户自定义封面 / 歌单原始封面」为全幅背景，
 * 上下用数量、描述、来源等信息做填充修饰，中央叠 EC H 双通道正弦载波（与
 * {@link MusicStealthSpec} 固定 Profile 完全对齐），四角放固定配色的黑胶艺术锚点。
 *
 * <p>与 {@link MusicStealthPoster}（暖色极光+曲目列表版）共享几何与载波内核，
 * 但载波区不放高对比文字，仅做柔和压暗/羽化，保证任意封面照片下都能稳定解码。</p>
 */
public final class MusicCoverPoster {
    /** 默认暖色占位背景（无封面时） */
    private static final int[] FALLBACK_GRADIENT = {0xFF3A1E16, 0xFF552A1C, 0xFF1F120E};
    private static final int SCRIM_RGB = 0x160C0A;

    private MusicCoverPoster() {
    }

    public static Bitmap render(String title, String desc, String sourceLabel,
                                int trackCount, String badgeText, String footerText,
                                Bitmap cover, List<String> frames, int shardIndex) {
        return render(title, desc, sourceLabel, trackCount, badgeText, footerText, cover,
                frames, shardIndex,
                MusicStealthSpec.DEFAULT_LUMA_AMPLITUDE, MusicStealthSpec.DEFAULT_CHROMA_AMPLITUDE);
    }

    public static Bitmap render(String title, String desc, String sourceLabel,
                                int trackCount, String badgeText, String footerText,
                                Bitmap cover, List<String> frames, int shardIndex,
                                double lumaAmp, double chromaAmp) {
        if (frames == null || shardIndex < 0 || shardIndex >= frames.size()) {
            throw new IllegalArgumentException("invalid shardIndex: " + shardIndex);
        }
        String frame = frames.get(shardIndex);
        BitMatrix matrix = MusicStealthCarrier.buildEcHMatrix(frame);
        int dim = matrix.getWidth();
        if (dim > MusicStealthSpec.SPAN || (MusicStealthSpec.SPAN - dim) % 2 != 0) {
            throw new IllegalArgumentException("matrix dim " + dim + " exceeds SPAN " + MusicStealthSpec.SPAN);
        }

        int w = MusicStealthSpec.POSTER_W;
        int h = MusicStealthSpec.POSTER_H;
        Bitmap poster = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(poster);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // 1. 全幅封面背景（centerCrop 铺满），无封面时暖色渐变占位
        drawCoverBackground(canvas, cover, p);

        // 2. 全幅柔化调色：略微压暗 + 暖色统一，降低照片高频对载波的干扰
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x4A160C0A);
        canvas.drawRect(0, 0, w, h, p);

        // 3. 载波区（BOX）内叠柔和羽化雾幕（垂直羽化无矩形硬边），进一步压低照片纹理
        drawCarrierZoneVeil(canvas, p);

        // 4. 在中央标准网格上叠双通道正弦载波（垫在底图之上，含偏置预补偿）
        embedCarrierOnPoster(poster, matrix, lumaAmp, chromaAmp);

        // 5. 上下渐变暗角只画在载波网格之外，保证文字可读且不衰减载波
        drawReadabilityScrims(canvas, p);

        // 6. 顶部信息修饰：标题 / 描述 / 来源 / 数量
        drawHeader(canvas, title, desc, sourceLabel, trackCount, p);

        // 7. 底部信息修饰：来源 · 数量 · 落款 · 音波
        drawFooter(canvas, sourceLabel, trackCount, footerText, badgeText, p);

        // 8. 4 个黑胶圆盘艺术锚点（固定配色，在载波嵌入后绘制，保证特征纯净）
        float[] center = new float[2];
        for (int i = 0; i < 4; i++) {
            MusicStealthSpec.anchorPosterCenter(i, center);
            MusicStealthPoster.drawVinylAnchor(canvas, center[0], center[1], p);
        }
        return poster;
    }

    private static void embedCarrierOnPoster(Bitmap poster, BitMatrix matrix, double lumaAmp, double chromaAmp) {
        int box = MusicStealthSpec.BOX_SIZE;
        int[] pixels = new int[box * box];
        poster.getPixels(pixels, 0, box, MusicStealthSpec.BOX_X, MusicStealthSpec.BOX_Y, box, box);
        MusicStealthCarrier.embedCarrierPixels(pixels, box, matrix, lumaAmp, chromaAmp);
        poster.setPixels(pixels, 0, box, MusicStealthSpec.BOX_X, MusicStealthSpec.BOX_Y, box, box);
    }

    private static void drawCoverBackground(Canvas c, Bitmap cover, Paint p) {
        float w = MusicStealthSpec.POSTER_W;
        float h = MusicStealthSpec.POSTER_H;
        if (cover == null || cover.isRecycled() || cover.getWidth() <= 0 || cover.getHeight() <= 0) {
            p.setShader(new LinearGradient(0, 0, w * 0.35f, h, FALLBACK_GRADIENT,
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
            return;
        }
        // 轻微降低饱和度与亮度，让任意封面都落在暖色、低频的氛围里，利于载波解码
        ColorMatrix cm = new ColorMatrix();
        cm.setSaturation(0.78f);
        float[] mul = {
                0.92f, 0, 0, 0, 0,
                0, 0.88f, 0, 0, 0,
                0, 0, 0.84f, 0, 0,
                0, 0, 0, 1f, 0
        };
        cm.postConcat(new ColorMatrix(mul));
        p.setColorFilter(new ColorMatrixColorFilter(cm));
        float scale = Math.max(w / (float) cover.getWidth(), h / (float) cover.getHeight());
        float dw = cover.getWidth() * scale;
        float dh = cover.getHeight() * scale;
        RectF dst = new RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f);
        c.drawBitmap(cover, null, dst, p);
        p.setColorFilter(null);
    }

    /** 载波区内的垂直羽化暖暗雾幕：两端透明、中部半透明，压低底图纹理且无矩形硬边 */
    private static void drawCarrierZoneVeil(Canvas c, Paint p) {
        float w = MusicStealthSpec.POSTER_W;
        float top = MusicStealthSpec.BOX_Y;
        float bottom = top + MusicStealthSpec.BOX_SIZE;
        p.setShader(new LinearGradient(0, top, 0, bottom,
                new int[]{0x00140C0A, 0x8C140C0A, 0x8C140C0A, 0x00140C0A},
                new float[]{0f, 0.16f, 0.84f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, top, w, bottom, p);
        p.setShader(null);
    }

    /** 顶部/底部渐变暗角：严格只画在标准网格之外，不衰减载波信号 */
    private static void drawReadabilityScrims(Canvas c, Paint p) {
        float w = MusicStealthSpec.POSTER_W;
        float gridTop = MusicStealthSpec.gridOriginPosterY();
        float gridBottom = gridTop + MusicStealthSpec.GRID_PX;
        float posterH = MusicStealthSpec.POSTER_H;

        // 上下信息带需要更实的遮罩，隔离封面自带的文字/纹理，保证标题与数量/来源清晰
        p.setShader(new LinearGradient(0, 0, 0, gridTop,
                new int[]{MusicStealthPoster.withAlpha(SCRIM_RGB, 0xFA),
                        MusicStealthPoster.withAlpha(SCRIM_RGB, 0xE2),
                        MusicStealthPoster.withAlpha(SCRIM_RGB, 0)},
                new float[]{0f, 0.74f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, gridTop, p);

        p.setShader(new LinearGradient(0, gridBottom, 0, posterH,
                new int[]{MusicStealthPoster.withAlpha(SCRIM_RGB, 0),
                        MusicStealthPoster.withAlpha(SCRIM_RGB, 0xE0),
                        MusicStealthPoster.withAlpha(SCRIM_RGB, 0xFA)},
                new float[]{0f, 0.32f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, gridBottom, w, posterH, p);
        p.setShader(null);
    }

    private static void drawHeader(Canvas c, String title, String desc,
                                   String sourceLabel, int trackCount, Paint p) {
        float cx = MusicStealthSpec.POSTER_W * 0.5f;
        // 水平安全区：避开左右锚点（x≈142 / 1906，白环半径 46）
        float safeLeft = 230f;
        float maxW = MusicStealthSpec.POSTER_W - safeLeft * 2f;
        int accent = 0xFFFFC46B;

        // 顶部品牌小标
        p.setTextAlign(Paint.Align.CENTER);
        p.setFakeBoldText(true);
        p.setTextSize(28f);
        p.setColor(0xC8FFD9B0);
        c.drawText("M B O X   ·   S O N I C   S T E A L T H", cx, 96f, p);
        p.setFakeBoldText(false);

        // 歌单标题（居中、大字号）
        p.setTextAlign(Paint.Align.LEFT);
        p.setFakeBoldText(true);
        p.setTextSize(76f);
        p.setColor(0xFFFFF6EA);
        MusicStealthPoster.drawEllipsized(c, title == null ? "" : title, cx - maxW / 2f, 232f, maxW, p);
        p.setFakeBoldText(false);

        // 描述（作者/副标题）
        if (desc != null && !desc.isEmpty()) {
            p.setTextSize(36f);
            p.setColor(0xD8F2DCC4);
            MusicStealthPoster.drawEllipsized(c, desc, cx - maxW / 2f, 304f, maxW, p);
        }

        // 来源 + 数量胶囊（居中并排）
        String src = sourceLabel == null ? "" : sourceLabel;
        String cnt = String.format(Locale.US, "%d 首", Math.max(0, trackCount));
        p.setTextSize(32f);
        float srcW = p.measureText(src) + 56f;
        float cntW = p.measureText(cnt) + 56f;
        float gap = 20f;
        float totalW = srcW + gap + cntW;
        float x0 = cx - totalW / 2f;
        float top = 348f, bottom = 412f;
        p.setTextAlign(Paint.Align.CENTER);
        if (!src.isEmpty()) {
            p.setColor(MusicStealthPoster.withAlpha(accent, 0x33));
            c.drawRoundRect(new RectF(x0, top, x0 + srcW, bottom), 32f, 32f, p);
            p.setColor(0xFFFFE4B8);
            c.drawText(src, x0 + srcW / 2f, 393f, p);
        }
        float x1 = x0 + srcW + gap;
        p.setColor(MusicStealthPoster.withAlpha(accent, 0x33));
        c.drawRoundRect(new RectF(x1, top, x1 + cntW, bottom), 32f, 32f, p);
        p.setColor(0xFFFFE4B8);
        c.drawText(cnt, x1 + cntW / 2f, 393f, p);
        p.setTextAlign(Paint.Align.LEFT);
    }

    private static void drawFooter(Canvas c, String sourceLabel, int trackCount,
                                   String footerText, String badgeText, Paint p) {
        float cx = MusicStealthSpec.POSTER_W * 0.5f;
        float safeLeft = 230f;
        float maxW = MusicStealthSpec.POSTER_W - safeLeft * 2f;

        p.setTextAlign(Paint.Align.LEFT);
        // 信息行：来源 · 共 N 首
        String src = sourceLabel == null ? "" : sourceLabel;
        String info = src.isEmpty()
                ? String.format(Locale.US, "共收录 %d 首", Math.max(0, trackCount))
                : String.format(Locale.US, "%s  ·  共收录 %d 首", src, Math.max(0, trackCount));
        p.setTextSize(34f);
        p.setFakeBoldText(true);
        p.setColor(0xFFFFE4B8);
        MusicStealthPoster.drawEllipsized(c, info, cx - maxW / 2f, 2348f, maxW, p);
        p.setFakeBoldText(false);

        // 落款 / 说明
        if (footerText != null && !footerText.isEmpty()) {
            p.setTextSize(30f);
            p.setColor(0xD0F4E4D0);
            MusicStealthPoster.drawEllipsized(c, footerText, cx - maxW / 2f, 2406f, maxW, p);
        }

        // 底部音波装饰 + 分片角标
        MusicStealthPoster.drawWaveBars(c, p);
        if (badgeText != null && !badgeText.isEmpty()) {
            p.setTextAlign(Paint.Align.RIGHT);
            p.setColor(0xB8FFC46B);
            p.setTextSize(30f);
            c.drawText(badgeText, MusicStealthSpec.POSTER_W - 180f, 2495f, p);
        }
        p.setTextAlign(Paint.Align.LEFT);
    }
}
