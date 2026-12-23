package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.util.ThemeUtil;

/**
 * S1b 氛围光斑背景：多层径向渐变模拟柔光，作为页面背景层（不参与前景模糊）。
 *
 * <p>颜色取自当前主题色板的 aura1..3（{@link ThemeUtil#auraColors(Context)}），
 * 任意尺寸铺满；放在玻璃卡片下方时，即使没有实时模糊也能读出层次。
 * 日/夜由 {@link ThemeUtil#isNight(Context)} 控制光斑透明度。</p>
 */
public class BlurredAuraDrawable extends Drawable {

    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectFCompat rect = new RectFCompat();

    private final int baseColor;
    private final int[] auraColors;
    private final boolean night;
    private Shader[] shaders;
    private int alpha = 255;

    public BlurredAuraDrawable(Context context) {
        this(ContextCompat.getColor(context, R.color.ui_bg),
                ThemeUtil.auraColors(context),
                ThemeUtil.isNight(context));
    }

    public BlurredAuraDrawable(int baseColor, int[] auraColors, boolean night) {
        this.baseColor = baseColor;
        this.auraColors = auraColors == null ? new int[]{0, 0, 0} : auraColors;
        this.night = night;
        basePaint.setStyle(Paint.Style.FILL);
        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setDither(true);
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        rect.set(bounds);
        buildShaders();
        invalidateSelf();
    }

    private void buildShaders() {
        float w = Math.max(1f, rect.width());
        float h = Math.max(1f, rect.height());
        float max = Math.max(w, h);
        int glowAlpha = night ? 70 : 105;
        float[] posX = {0.12f, 0.92f, 0.55f};
        float[] posY = {0.10f, 0.34f, 0.95f};
        float[] radius = {0.62f, 0.55f, 0.60f};
        shaders = new Shader[3];
        for (int i = 0; i < 3; i++) {
            int c = auraColors[i % auraColors.length];
            shaders[i] = new RadialGradient(w * posX[i], h * posY[i], max * radius[i],
                    withAlpha(c, glowAlpha), withAlpha(c, 0), Shader.TileMode.CLAMP);
        }
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        basePaint.setColor(baseColor);
        basePaint.setAlpha(alpha);
        canvas.drawRect(b, basePaint);
        if (shaders == null) buildShaders();
        if (shaders == null) return;
        glowPaint.setAlpha(alpha);
        for (Shader s : shaders) {
            glowPaint.setShader(s);
            canvas.drawRect(b, glowPaint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override
    public int getAlpha() {
        return alpha;
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        basePaint.setColorFilter(colorFilter);
        glowPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    private static int withAlpha(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    /** 避免额外 import android.graphics.RectF 的轻量持有类 */
    private static final class RectFCompat {
        private final android.graphics.RectF r = new android.graphics.RectF();

        void set(Rect b) {
            r.set(b.left, b.top, b.right, b.bottom);
        }

        float width() {
            return r.width();
        }

        float height() {
            return r.height();
        }
    }
}
