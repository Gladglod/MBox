package com.github.tvbox.osc.ui.widget;


import com.github.tvbox.osc.util.ThemeUtil;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicStats;
import com.github.tvbox.osc.music.PlayHistory;

import java.util.ArrayList;
import java.util.List;

/**
 * 听歌趋势：渐变面积 + 折线。
 *
 * <p>入场时数据从基线「长」起来（value 乘 progress），手指按住某一列会在
 * 顶部弹一个气泡显示这一格的时长和播放次数。</p>
 */
public class StatsTrendView extends View {

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubbleTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private final RectF bubbleRect = new RectF();

    private final List<MusicStats.TrendPoint> points = new ArrayList<>();
    private float progress = 1f;
    private int selected = -1;
    private int accent;
    private float density;

    public StatsTrendView(Context context) {
        this(context, null);
    }

    public StatsTrendView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        accent = ThemeUtil.resolveColor(context, R.color.ui_accent);
        gridPaint.setColor(0x14000000);
        gridPaint.setStrokeWidth(density);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2f * density);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(accent);
        dotPaint.setStyle(Paint.Style.FILL);
        labelPaint.setColor(ThemeUtil.resolveColor(context, R.color.ui_text_tertiary));
        labelPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10,
                getResources().getDisplayMetrics()));
        bubblePaint.setColor(0xF21A1B21);
        bubbleTextPaint.setColor(Color.WHITE);
        bubbleTextPaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11,
                getResources().getDisplayMetrics()));
    }

    public void setData(List<MusicStats.TrendPoint> data, boolean animate) {
        points.clear();
        if (data != null) points.addAll(data);
        selected = -1;
        if (animate) {
            ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(520);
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

        float left = 4 * density;
        float right = width - 4 * density;
        float top = 26 * density;
        float bottom = height - 18 * density;
        if (bottom <= top) return;

        // 三条横向参考线，不标具体数值，只做视觉刻度
        for (int i = 0; i <= 3; i++) {
            float y = top + (bottom - top) * i / 3f;
            canvas.drawLine(left, y, right, y, gridPaint);
        }
        if (points.isEmpty()) {
            drawEmpty(canvas, left, right, top, bottom);
            return;
        }

        long max = 0;
        for (MusicStats.TrendPoint point : points) max = Math.max(max, point.ms);
        if (max <= 0) {
            drawEmpty(canvas, left, right, top, bottom);
            return;
        }

        int count = points.size();
        float stepX = count > 1 ? (right - left) / (count - 1) : 0;
        float[] xs = new float[count];
        float[] ys = new float[count];
        for (int i = 0; i < count; i++) {
            xs[i] = count > 1 ? left + stepX * i : (left + right) / 2f;
            float ratio = points.get(i).ms / (float) max;
            ys[i] = bottom - (bottom - top) * ratio * progress;
        }

        buildPaths(xs, ys, count, bottom);
        fillPaint.setShader(new LinearGradient(0f, top, 0f, bottom,
                new int[]{withAlpha(accent, 90), withAlpha(accent, 10)},
                null, Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);

        // 点太密就只画最大值那个点
        if (count <= 14) {
            for (int i = 0; i < count; i++) {
                if (points.get(i).ms <= 0) continue;
                dotPaint.setColor(accent);
                canvas.drawCircle(xs[i], ys[i], 2.6f * density, dotPaint);
                dotPaint.setColor(Color.WHITE);
                canvas.drawCircle(xs[i], ys[i], 1.2f * density, dotPaint);
            }
        }

        drawLabels(canvas, xs, count, bottom, height);
        if (selected >= 0 && selected < count) {
            drawSelection(canvas, xs, ys, selected, left, right, top);
        }
    }

    private void buildPaths(float[] xs, float[] ys, int count, float bottom) {
        linePath.reset();
        fillPath.reset();
        linePath.moveTo(xs[0], ys[0]);
        for (int i = 1; i < count; i++) {
            // 取两点中点做二次贝塞尔，线看起来是圆的而不是硬折
            float midX = (xs[i - 1] + xs[i]) / 2f;
            float midY = (ys[i - 1] + ys[i]) / 2f;
            linePath.quadTo(xs[i - 1], ys[i - 1], midX, midY);
            if (i == count - 1) linePath.lineTo(xs[i], ys[i]);
        }
        fillPath.addPath(linePath);
        fillPath.lineTo(xs[count - 1], bottom);
        fillPath.lineTo(xs[0], bottom);
        fillPath.close();
    }

    private void drawLabels(Canvas canvas, float[] xs, int count, float bottom, int height) {
        // 最多标 7 个，避免挤成一团
        int step = Math.max(1, Math.round(count / 7f));
        float y = height - 4 * density;
        labelPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < count; i += step) {
            canvas.drawText(points.get(i).label, xs[i], y, labelPaint);
        }
        if ((count - 1) % step != 0) {
            canvas.drawText(points.get(count - 1).label, xs[count - 1], y, labelPaint);
        }
    }

    private void drawSelection(Canvas canvas, float[] xs, float[] ys, int index,
                               float left, float right, float top) {
        float x = xs[index];
        Paint line = gridPaint;
        line.setColor(0x33000000);
        canvas.drawLine(x, top, x, getHeight() - 18 * density, line);
        line.setColor(0x14000000);

        dotPaint.setColor(accent);
        canvas.drawCircle(x, ys[index], 4f * density, dotPaint);
        dotPaint.setColor(Color.WHITE);
        canvas.drawCircle(x, ys[index], 1.8f * density, dotPaint);

        MusicStats.TrendPoint point = points.get(index);
        String text = formatDuration(point.ms) + " · " + point.count + "次";
        float textWidth = bubbleTextPaint.measureText(text);
        float padding = 8 * density;
        float bubbleWidth = textWidth + padding * 2;
        float bubbleHeight = 24 * density;
        float bubbleLeft = Math.max(left, Math.min(x - bubbleWidth / 2, right - bubbleWidth));
        float bubbleTop = Math.max(0, ys[index] - bubbleHeight - 8 * density);
        bubbleRect.set(bubbleLeft, bubbleTop, bubbleLeft + bubbleWidth, bubbleTop + bubbleHeight);
        canvas.drawRoundRect(bubbleRect, 6 * density, 6 * density, bubblePaint);
        bubbleTextPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(text, bubbleLeft + padding, bubbleTop + bubbleHeight * 0.68f, bubbleTextPaint);
    }

    private void drawEmpty(Canvas canvas, float left, float right, float top, float bottom) {
        labelPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(getContext().getString(R.string.stats_no_data),
                (left + right) / 2f, (top + bottom) / 2f, labelPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (points.isEmpty()) return super.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE: {
                getParent().requestDisallowInterceptTouchEvent(true);
                float left = 4 * density;
                float right = getWidth() - 4 * density;
                int count = points.size();
                float stepX = count > 1 ? (right - left) / (count - 1) : 1f;
                int index = count > 1 ? Math.round((event.getX() - left) / stepX) : 0;
                index = Math.max(0, Math.min(count - 1, index));
                if (index != selected) {
                    selected = index;
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                selected = -1;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    /** 和统计页其他地方一样的时长格式：xh ym，超过一天用天 */
    public static String formatDuration(long ms) {
        return PlayHistory.formatTotal(ms);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
