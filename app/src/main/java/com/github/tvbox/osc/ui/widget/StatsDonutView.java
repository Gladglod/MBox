package com.github.tvbox.osc.ui.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;

import java.util.ArrayList;
import java.util.List;

/**
 * 曲风分布：环形图。
 *
 * <p>入场时扇形依次展开（按累计角度算进度，前面的扇区先出现），
 * 中间显示占比最高的那一类。</p>
 */
public class StatsDonutView extends View {

    public static class Slice {
        public final String name;
        public final long value;
        public final int color;

        public Slice(String name, long value, int color) {
            this.name = name;
            this.value = value;
            this.color = color;
        }
    }

    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerSubPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    private final List<Slice> slices = new ArrayList<>();
    private float progress = 1f;
    private float density;

    public StatsDonutView(Context context) {
        this(context, null);
    }

    public StatsDonutView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(16 * density);
        arcPaint.setStrokeCap(Paint.Cap.BUTT);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(16 * density);
        trackPaint.setColor(0x11000000);
        centerPaint.setColor(ContextCompat.getColor(context, R.color.ui_text_primary));
        centerPaint.setTextAlign(Paint.Align.CENTER);
        centerPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 15,
                getResources().getDisplayMetrics()));
        centerSubPaint.setColor(ContextCompat.getColor(context, R.color.ui_text_tertiary));
        centerSubPaint.setTextAlign(Paint.Align.CENTER);
        centerSubPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10,
                getResources().getDisplayMetrics()));
    }

    public void setData(List<Slice> data, boolean animate) {
        slices.clear();
        if (data != null) slices.addAll(data);
        if (animate) {
            ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(680);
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

        float size = Math.min(width, height);
        float stroke = 16 * density;
        float inset = stroke / 2f + 2 * density;
        oval.set((width - size) / 2f + inset, (height - size) / 2f + inset,
                (width + size) / 2f - inset, (height + size) / 2f - inset);
        canvas.drawArc(oval, 0f, 360f, false, trackPaint);

        long total = 0;
        for (Slice slice : slices) total += Math.max(0, slice.value);
        if (total <= 0) {
            centerPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12,
                    getResources().getDisplayMetrics()));
            canvas.drawText(getContext().getString(R.string.stats_no_data),
                    width / 2f, height / 2f + 4 * density, centerPaint);
            return;
        }

        float start = -90f;
        for (Slice slice : slices) {
            float sweep = Math.max(0, slice.value) * 360f / total;
            arcPaint.setColor(slice.color);
            canvas.drawArc(oval, start, sweep * progress, false, arcPaint);
            start += sweep;
        }

        Slice top = slices.get(0);
        int percent = Math.round(top.value * 100f / total);
        float centerY = height / 2f;
        canvas.drawText(top.name, width / 2f, centerY + 2 * density, centerPaint);
        canvas.drawText(percent + "%", width / 2f, centerY + 16 * density, centerSubPaint);
    }
}
