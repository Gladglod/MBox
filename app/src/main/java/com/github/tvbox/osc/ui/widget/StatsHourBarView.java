package com.github.tvbox.osc.ui.widget;


import com.github.tvbox.osc.util.ThemeUtil;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;

/**
 * 24 小时时段分布：柱状图。
 *
 * <p>柱子从底部往上长（每根错开一点，像依次冒出来），播放最多的那个小时
 * 用实色 + 一圈光晕标出来，其余是淡色。</p>
 */
public class StatsHourBarView extends View {

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();

    private final int[] counts = new int[24];
    private float progress = 1f;
    private int peakHour = -1;
    private int accent;
    private float density;

    public StatsHourBarView(Context context) {
        this(context, null);
    }

    public StatsHourBarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        accent = ThemeUtil.resolveColor(context, R.color.ui_accent);
        barPaint.setColor(accent);
        labelPaint.setColor(ThemeUtil.resolveColor(context, R.color.ui_text_tertiary));
        labelPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10,
                getResources().getDisplayMetrics()));
        basePaint.setColor(0x14000000);
        basePaint.setStrokeWidth(density);
    }

    public void setData(int[] hourCounts, int peak, boolean animate) {
        for (int i = 0; i < counts.length; i++) {
            counts[i] = hourCounts != null && i < hourCounts.length ? hourCounts[i] : 0;
        }
        peakHour = peak;
        if (animate) {
            ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(620);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> {
                progress = (Float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else {
            progress = 1f;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        float left = 2 * density;
        float right = width - 2 * density;
        float top = 10 * density;
        float bottom = height - 18 * density;
        if (bottom <= top) return;

        canvas.drawLine(left, bottom, right, bottom, basePaint);

        int max = 0;
        for (int count : counts) max = Math.max(max, count);
        if (max <= 0) {
            labelPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(getContext().getString(R.string.stats_no_data),
                    width / 2f, (top + bottom) / 2f, labelPaint);
            return;
        }

        float slot = (right - left) / 24f;
        float barWidth = slot * 0.58f;
        for (int i = 0; i < 24; i++) {
            float centerX = left + slot * i + slot / 2f;
            // 每根柱子晚一点开始长，看起来是依次冒出来的
            float barProgress = Math.max(0f, Math.min(1f, progress * 1.8f - i * 0.035f));
            float ratio = counts[i] / (float) max;
            float barHeight = (bottom - top) * ratio * barProgress;
            if (barHeight < 1.5f * density && counts[i] > 0) barHeight = 1.5f * density;
            barRect.set(centerX - barWidth / 2f, bottom - barHeight,
                    centerX + barWidth / 2f, bottom);

            boolean isPeak = i == peakHour && counts[i] > 0;
            if (isPeak) {
                glowPaint.setShader(new RadialGradient(centerX, bottom - barHeight / 2f,
                        Math.max(barHeight, 26 * density),
                        new int[]{withAlpha(accent, 70), withAlpha(accent, 0)},
                        null, Shader.TileMode.CLAMP));
                canvas.drawCircle(centerX, bottom - barHeight / 2f,
                        Math.max(barHeight, 26 * density), glowPaint);
                barPaint.setShader(new LinearGradient(0f, bottom - barHeight, 0f, bottom,
                        accent, adjust(accent, 0.72f), Shader.TileMode.CLAMP));
            } else {
                barPaint.setShader(null);
                barPaint.setColor(withAlpha(accent, 70));
            }
            float radius = barWidth / 2f;
            canvas.drawRoundRect(barRect, radius, radius, barPaint);
        }
        barPaint.setShader(null);

        // 0 / 6 / 12 / 18 / 23 五个刻度
        labelPaint.setTextAlign(Paint.Align.CENTER);
        float labelY = height - 4 * density;
        int[] marks = {0, 6, 12, 18, 23};
        for (int hour : marks) {
            float x = left + slot * hour + slot / 2f;
            canvas.drawText(String.valueOf(hour), Math.min(right, Math.max(left, x)), labelY, labelPaint);
        }
    }

    private static int adjust(int color, float factor) {
        return Color.rgb(
                Math.min(255, (int) (Color.red(color) / factor)),
                Math.min(255, (int) (Color.green(color) / factor)),
                Math.min(255, (int) (Color.blue(color) / factor)));
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
