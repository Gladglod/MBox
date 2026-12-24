package com.github.tvbox.osc.ui.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.util.MotionCompat;
import com.github.tvbox.osc.util.ThemeUtil;

/**
 * S1c 骨架屏占位块：圆角玻璃底 + 顶部高光 + 横向扫光 shimmer。
 *
 * <p>颜色全部取自 ui_surface_alt / glass_card_highlight 语义 token，日/夜自动适配；
 * 系统开启「移除动画」时不启动 ValueAnimator，只保留静态玻璃块。</p>
 */
public class SkeletonDrawable extends Drawable {

    private static final int SHIMMER_DURATION_MS = 1100;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shimmerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rectF = new RectF();

    private final float radiusPx;
    private final int baseColor;
    private final int highlightColor;
    private final int shimmerColor;
    private final boolean animated;

    private ValueAnimator animator;
    private float phase = 0f;

    public SkeletonDrawable(Context context, float radiusPx) {
        this.radiusPx = Math.max(0f, radiusPx);
        this.baseColor = ThemeUtil.resolveColor(context, R.color.ui_surface_alt);
        boolean night = ThemeUtil.isNight(context);
        this.highlightColor = night ? 0x1FFFFFFF : 0x80FFFFFF;
        this.shimmerColor = night ? 0x26FFFFFF : 0x99FFFFFF;
        this.animated = !MotionCompat.reducedMotion(context);
        fillPaint.setStyle(Paint.Style.FILL);
        highlightPaint.setStyle(Paint.Style.FILL);
        shimmerPaint.setStyle(Paint.Style.FILL);
    }

    public void start() {
        if (!animated) return;
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(SHIMMER_DURATION_MS);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setRepeatMode(ValueAnimator.RESTART);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    phase = (Float) animation.getAnimatedValue();
                    invalidateSelf();
                }
            });
        }
        if (!animator.isStarted()) {
            animator.start();
        }
    }

    public void stop() {
        if (animator != null && animator.isStarted()) {
            animator.cancel();
        }
    }

    @Override
    public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (visible) start();
        else stop();
        return changed;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        rectF.set(b);
        path.reset();
        path.addRoundRect(rectF, radiusPx, radiusPx, Path.Direction.CW);

        fillPaint.setColor(baseColor);
        canvas.drawPath(path, fillPaint);

        int save = canvas.save();
        canvas.clipPath(path);

        // 顶部高光：玻璃厚度
        if (highlightColor != 0) {
            highlightPaint.setShader(new LinearGradient(0f, b.top, 0f,
                    b.top + b.height() * 0.62f, highlightColor, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRect(b, highlightPaint);
        }

        // 扫光：只在允许动画时绘制
        if (animated && shimmerColor != 0) {
            float w = b.width();
            float sweep = Math.max(w * 0.62f, radiusPx * 4f);
            float x = b.left - sweep + (w + sweep * 2f) * phase;
            shimmerPaint.setShader(new LinearGradient(x, 0f, x + sweep, 0f,
                    new int[]{0x00FFFFFF, shimmerColor, 0x00FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(b, shimmerPaint);
        }

        canvas.restoreToCount(save);
    }

    @Override
    public void setAlpha(int alpha) {
        fillPaint.setAlpha(alpha);
        highlightPaint.setAlpha(alpha);
        shimmerPaint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        highlightPaint.setColorFilter(colorFilter);
        shimmerPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
