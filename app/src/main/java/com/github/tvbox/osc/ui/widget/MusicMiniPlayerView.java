package com.github.tvbox.osc.ui.widget;


import com.github.tvbox.osc.util.ThemeUtil;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;

/**
 * 底部胶囊迷你播放器。
 *
 * <p>本体是一个左右全圆的胶囊，外圈那一条就是播放进度：从顶部中点开始，
 * 顺时针绕一圈走完表示播完。用 PathMeasure 把胶囊轮廓当作"进度条"来截取，
 * 比在胶囊内部再放一条直线进度条更贴近设计稿，也不会挤占歌名空间。</p>
 */
public class MusicMiniPlayerView extends FrameLayout {
    private GlassSurface surface;
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path pillPath = new Path();
    private final Path progressPath = new Path();
    private final PathMeasure pathMeasure = new PathMeasure();
    private final RectF bounds = new RectF();
    private final RectF arcRect = new RectF();

    private float strokeWidth;
    private float progress;

    public MusicMiniPlayerView(Context context) {
        this(context, null);
    }

    public MusicMiniPlayerView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public MusicMiniPlayerView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setWillNotDraw(false);
        strokeWidth = getResources().getDimension(R.dimen.vs_4) * 0.62f;
        // S1b：玻璃填充改由通用 GlassSurface 绘制（music_glass_* token），
        // 描边/进度仍由本 View 的 trackPaint/progressPaint 负责。
        surface = GlassSurface.music(getContext());

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(strokeWidth);
        trackPaint.setColor(color(R.color.music_glass_stroke));

        progressPaint.setStyle(Paint.Style.STROKE);
        progressPaint.setStrokeWidth(strokeWidth);
        progressPaint.setStrokeCap(Paint.Cap.ROUND);
        progressPaint.setColor(color(R.color.ui_accent));

        // 内边距交给布局里的子 View，这里留 0，胶囊窄的时候才不会被挤掉文字
        setPadding(0, 0, 0, 0);
    }

    private int color(int res) {
        return ThemeUtil.resolveColor(getContext(), res);
    }

    /** 0 ~ 1，超出范围会被夹住 */
    public void setProgress(float value) {
        float clamped = value < 0f ? 0f : (value > 1f ? 1f : value);
        if (Math.abs(clamped - progress) < 0.0005f) return;
        progress = clamped;
        invalidate();
    }

    public float getProgress() {
        return progress;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float inset = strokeWidth / 2f;
        bounds.set(inset, inset, Math.max(inset, w - inset), Math.max(inset, h - inset));
        if (surface != null) {
            surface.setBounds(Math.round(bounds.left), Math.round(bounds.top),
                    Math.round(bounds.right), Math.round(bounds.bottom));
        }
        buildPillPath();
    }

    /** 从顶部中点起笔，顺时针绕一圈；这样进度条起点永远在正上方 */
    private void buildPillPath() {
        pillPath.reset();
        if (bounds.width() <= 0 || bounds.height() <= 0) return;
        float left = bounds.left;
        float top = bounds.top;
        float right = bounds.right;
        float bottom = bounds.bottom;
        float radius = bounds.height() / 2f;
        float centerX = bounds.centerX();

        pillPath.moveTo(centerX, top);
        pillPath.lineTo(right - radius, top);
        arcRect.set(right - radius * 2f, top, right, bottom);
        pillPath.arcTo(arcRect, -90f, 180f, false);
        pillPath.lineTo(left + radius, bottom);
        arcRect.set(left, top, left + radius * 2f, bottom);
        pillPath.arcTo(arcRect, 90f, 180f, false);
        pillPath.close();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bounds.width() <= 0 || bounds.height() <= 0) return;
        if (surface != null) {
            surface.draw(canvas);
        }
        // 未播放的部分就是玻璃边缘本身，不再单独画描边，避免两条线叠在一起
        canvas.drawPath(pillPath, trackPaint);
        if (progress <= 0f) return;
        pathMeasure.setPath(pillPath, false);
        float length = pathMeasure.getLength();
        if (length <= 0f) return;
        progressPath.reset();
        if (pathMeasure.getSegment(0f, length * progress, progressPath, true)) {
            canvas.drawPath(progressPath, progressPaint);
        }
    }
}
