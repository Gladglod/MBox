package com.github.tvbox.osc.ui.widget;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 播放页 / 歌词页的背景：从歌曲封面推一个主色，做成柔和的径向扩散。
 *
 * <p>做法是「封面主色 → 降饱和 + 提亮 → 和页面底色混 55%」，
 * 再以封面位置为中心画一层径向渐变，边缘完全化到页面底色里。
 * 因为整页是浅色的（ui_bg #F3F4F7），所以只做「加光」不做「压暗」，
 * 这样上面的深色文字不用改也看得清。</p>
 */
public class MusicAmbientDrawable extends Drawable {

    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint veilPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final int baseColor;
    private final int accentColor;
    private final Rect bounds = new Rect();

    public MusicAmbientDrawable(int accentColor, int baseColor) {
        this.baseColor = baseColor;
        this.accentColor = accentColor;
        basePaint.setColor(baseColor);
        glowPaint.setDither(true);
        veilPaint.setDither(true);
    }

    /** 没有封面时用占位色，直接当主色用 */
    public static MusicAmbientDrawable fromColor(int color, int baseColor) {
        return new MusicAmbientDrawable(soften(color, baseColor), baseColor);
    }

    /** 从封面位图里取主色；取不到就退回占位色 */
    public static MusicAmbientDrawable fromCover(@Nullable Bitmap cover, int fallbackColor,
                                                 int baseColor) {
        int dominant = cover == null ? 0 : dominantColor(cover);
        if (dominant == 0) dominant = fallbackColor;
        return new MusicAmbientDrawable(soften(dominant, baseColor), baseColor);
    }

    @Override
    protected void onBoundsChange(Rect newBounds) {
        bounds.set(newBounds);
        int width = Math.max(1, newBounds.width());
        int height = Math.max(1, newBounds.height());
        // 中心压在封面上半部分，往下淡出，看起来像封面把颜色「扩散」到了整页
        float cx = width / 2f;
        float cy = height * 0.30f;
        float radius = Math.max(width, height) * 0.95f;
        glowPaint.setShader(new RadialGradient(cx, cy, radius,
                new int[]{
                        withAlpha(accentColor, 255),
                        withAlpha(accentColor, 150),
                        withAlpha(accentColor, 0)
                },
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        // 底部再压一层底色，保证最后一行文字落在干净的浅底上
        veilPaint.setShader(new LinearGradient(0f, height * 0.55f, 0f, height,
                withAlpha(baseColor, 0), withAlpha(baseColor, 235), Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect rect = getBounds();
        if (rect.isEmpty()) return;
        canvas.drawRect(rect, basePaint);
        canvas.drawRect(rect, glowPaint);
        canvas.drawRect(rect, veilPaint);
    }

    @Override
    public void setAlpha(int alpha) {
        // 整页背景不做透明度控制，这里给个空实现满足接口
    }

    @Override
    public void setColorFilter(@Nullable android.graphics.ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return android.graphics.PixelFormat.OPAQUE;
    }

    /**
     * 取封面主色：按色相分桶，用「饱和度 × 明度」加权投票，
     * 挑最占份量的那一桶再求平均。这样不会像直接平均那样糊成灰色。
     */
    private static int dominantColor(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return 0;
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        if (width <= 0 || height <= 0) return 0;
        int stepX = Math.max(1, width / 24);
        int stepY = Math.max(1, height / 24);
        float[] hsv = new float[3];
        double[] bucketWeight = new double[12];
        double[] sumR = new double[12];
        double[] sumG = new double[12];
        double[] sumB = new double[12];
        for (int y = 0; y < height; y += stepY) {
            for (int x = 0; x < width; x += stepX) {
                int pixel = bitmap.getPixel(x, y);
                int alpha = Color.alpha(pixel);
                if (alpha < 128) continue;
                Color.colorToHSV(pixel, hsv);
                // 近黑、近白、灰得没色相的都跳过，它们只会把结果拉灰
                if (hsv[2] < 0.12f || hsv[2] > 0.97f || hsv[1] < 0.08f) continue;
                int bucket = ((int) (hsv[0] / 30f)) % 12;
                double weight = hsv[1] * hsv[2];
                bucketWeight[bucket] += weight;
                sumR[bucket] += Color.red(pixel) * weight;
                sumG[bucket] += Color.green(pixel) * weight;
                sumB[bucket] += Color.blue(pixel) * weight;
            }
        }
        int best = -1;
        double bestWeight = 0;
        for (int i = 0; i < 12; i++) {
            if (bucketWeight[i] > bestWeight) {
                bestWeight = bucketWeight[i];
                best = i;
            }
        }
        if (best < 0 || bestWeight <= 0) return 0;
        return Color.rgb(
                (int) Math.min(255, sumR[best] / bestWeight),
                (int) Math.min(255, sumG[best] / bestWeight),
                (int) Math.min(255, sumB[best] / bestWeight));
    }

    /** 降饱和 + 往页面底色里混，得到一块柔和的浅色 */
    private static int soften(int color, int baseColor) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[1] = Math.min(hsv[1], 0.62f);
        hsv[2] = Math.min(0.96f, Math.max(0.5f, hsv[2]));
        int saturated = Color.HSVToColor(hsv);
        return blend(saturated, baseColor, 0.58f);
    }

    private static int blend(int color, int base, float baseRatio) {
        float ratio = Math.max(0f, Math.min(1f, baseRatio));
        return Color.rgb(
                (int) (Color.red(color) * (1 - ratio) + Color.red(base) * ratio),
                (int) (Color.green(color) * (1 - ratio) + Color.green(base) * ratio),
                (int) (Color.blue(color) * (1 - ratio) + Color.blue(base) * ratio));
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
