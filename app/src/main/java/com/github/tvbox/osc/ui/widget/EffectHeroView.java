package com.github.tvbox.osc.ui.widget;


import com.github.tvbox.osc.util.ThemeUtil;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;

/**
 * 音效页顶部轮播卡片的视觉：中心光晕 + 三道倾斜轨道环 + 轨道光点。
 *
 * <p>纯几何绘制，不依赖图片资源；按 {@link #setVariant(int)} 切换轨道倾角与光点分布，
 * 让三个轮播项看起来不一样。静态绘制，不占动画帧。
 */
public class EffectHeroView extends View {

    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final int accent;
    private int variant;

    public EffectHeroView(Context context) {
        this(context, null);
    }

    public EffectHeroView(Context context, AttributeSet attrs) {
        super(context, attrs);
        accent = ThemeUtil.resolveColor(context, R.color.ui_accent);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setColor(accent);
        dotPaint.setColor(accent);
    }

    public void setVariant(int variant) {
        if (this.variant == variant) return;
        this.variant = variant;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) * 0.34f;

        // 中心光晕
        glowPaint.setShader(new RadialGradient(cx, cy, r * 2.2f,
                new int[]{withAlpha(accent, 96), withAlpha(accent, 30), 0x00000000},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r * 2.2f, glowPaint);

        // 三道轨道环
        int[] tilts = {0, 58, -52};
        int[] alphas = {230, 150, 96};
        float[] scales = {1f, 1.36f, 1.62f};
        for (int i = 0; i < 3; i++) {
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(tilts[i] + variant * 24f);
            ringPaint.setAlpha(alphas[i]);
            ringPaint.setStrokeWidth(Math.max(1.2f, r * 0.04f));
            float rx = r * scales[i];
            float ry = r * scales[i] * 0.42f;
            oval.set(-rx, -ry, rx, ry);
            canvas.drawOval(oval, ringPaint);

            int count = 22 + i * 10;
            dotPaint.setAlpha(170);
            for (int k = 0; k < count; k++) {
                double ang = k * 2 * Math.PI / count + variant * 0.7 + i * 0.9;
                float jitter = 0.84f + 0.16f * hash(k + i * 31 + variant * 7);
                float px = (float) Math.cos(ang) * rx * jitter;
                float py = (float) Math.sin(ang) * ry * jitter;
                float rad = Math.max(1f, r * 0.022f) * (0.6f + 0.9f * hash(k * 13 + i * 5));
                canvas.drawCircle(px, py, rad, dotPaint);
            }
            canvas.restore();
        }

        // 中心亮核
        dotPaint.setAlpha(235);
        canvas.drawCircle(cx, cy, r * 0.15f, dotPaint);
    }

    private static float hash(int x) {
        int n = x * 374761393 + 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        n = n ^ (n >>> 16);
        return (n & 0xFFFF) / 65535f;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }
}
