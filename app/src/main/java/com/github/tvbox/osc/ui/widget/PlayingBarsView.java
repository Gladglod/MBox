package com.github.tvbox.osc.ui.widget;


import com.github.tvbox.osc.util.ThemeUtil;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;

/**
 * 播放列表里「正在播放」的跳动柱状图标。
 *
 * <p>三根竖条按正弦曲线错相位上下伸缩；暂停时停在半高静止，不占 CPU。
 * 用系统时间算高度而不是逐帧动画对象，复用（滚出屏幕）时不会有残留状态。
 */
public class PlayingBarsView extends View {

    private static final int BAR_COUNT = 3;
    private static final float[] PHASES = {0f, 0.34f, 0.67f};
    /** 一个完整周期 720ms */
    private static final float PERIOD_MS = 720f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean wantAnimate;
    private long startAt;

    public PlayingBarsView(Context context) {
        this(context, null);
    }

    public PlayingBarsView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(ThemeUtil.resolveColor(context, R.color.ui_accent));
    }

    /** true 开始跳动，false 停在静态位置 */
    public void setAnimating(boolean animate) {
        if (wantAnimate == animate) return;
        wantAnimate = animate;
        startAt = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (wantAnimate) {
            startAt = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;
        float gap = w * 0.14f;
        float barW = (w - gap * (BAR_COUNT - 1)) / BAR_COUNT;
        if (barW <= 0f) return;
        float minH = h * 0.30f;
        float maxH = h * 0.92f;
        float t = wantAnimate ? (SystemClock.uptimeMillis() - startAt) / PERIOD_MS : 0f;
        for (int i = 0; i < BAR_COUNT; i++) {
            float p;
            if (wantAnimate) {
                p = (float) (Math.sin((t + PHASES[i]) * Math.PI * 2.0) * 0.5 + 0.5);
            } else {
                p = 0.42f;
            }
            float bh = minH + (maxH - minH) * p;
            float left = i * (barW + gap);
            rect.set(left, (h - bh) * 0.5f, left + barW, (h + bh) * 0.5f);
            canvas.drawRoundRect(rect, barW * 0.5f, barW * 0.5f, paint);
        }
        if (wantAnimate && isAttachedToWindow()) postInvalidateOnAnimation();
    }
}
