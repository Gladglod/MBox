package com.github.tvbox.osc.ui.widget;


import com.github.tvbox.osc.util.ThemeUtil;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.dsp.SoundEffectEngine;

/**
 * 10 段 EQ 的曲线 + 推子，自绘。
 *
 * <p>横轴是**对数频率**，不是等分。图形模式下 ISO 中心频率本来就近似等比，
 * 看起来跟等分差不多；一旦参数模式把某段改成 2500Hz，等分就会画错位置。
 * 所以坐标一律走 {@code log(f/20)/log(20000/20)}，命中判定用同一套公式反解。
 *
 * <p>交互：点一下只选中频段（不动增益），按住上下拖才改增益。
 * 这样「想看看这段是多少 Hz」不会顺手把音效改掉。
 */
public class EffectEqView extends View {

    public interface OnGainChanged {
        /** 选中了某个频段，UI 可以把频率/Q 面板切到这一段 */
        void onBandSelected(int band);

        /** 拖动过程中持续回调 */
        void onGainChanged(int band, float db);

        /** 手指抬起：适合在这里落盘 */
        void onGainCommitted();
    }

    private static final float MIN_FREQ = 20f;
    private static final float MAX_FREQ = 20000f;
    private static final float RANGE_DB = SoundEffectEngine.EQ_GAIN_LIMIT;
    private static final float TOUCH_SLOP_DP = 6f;

    private final float[] gains = new float[SoundEffectEngine.EQ_BANDS];
    private final float[] freqs = SoundEffectEngine.EQ_FREQS.clone();

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zeroPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curvePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path curve = new Path();

    private int accent;
    private int textColor;
    private int activeBand = -1;
    private OnGainChanged listener;

    private float downY;
    private float downGain;
    private boolean dragging;
    private int touchBand = -1;

    public EffectEqView(Context context) {
        this(context, null);
    }

    public EffectEqView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public EffectEqView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        accent = ThemeUtil.resolveColor(context, R.color.ui_accent);
        textColor = ThemeUtil.resolveColor(context, R.color.ui_text_tertiary);

        gridPaint.setColor(textColor);
        gridPaint.setAlpha(38);
        gridPaint.setStrokeWidth(dp(1f));

        zeroPaint.setColor(textColor);
        zeroPaint.setAlpha(90);
        zeroPaint.setStrokeWidth(dp(1f));

        barPaint.setColor(accent);
        barPaint.setStrokeWidth(dp(10f));
        barPaint.setStrokeCap(Paint.Cap.ROUND);

        curvePaint.setColor(accent);
        curvePaint.setStyle(Paint.Style.STROKE);
        curvePaint.setStrokeWidth(dp(2f));
        curvePaint.setStrokeJoin(Paint.Join.ROUND);

        labelPaint.setColor(textColor);
        labelPaint.setTextSize(dp(10f));
        labelPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setGains(float[] values) {
        if (values == null) return;
        for (int i = 0; i < gains.length && i < values.length; i++) {
            gains[i] = values[i];
        }
        invalidate();
    }

    /** 参数模式下频率可能被用户改过，曲线位置要跟着变 */
    public void setBandFreqs(float[] values) {
        if (values == null) return;
        for (int i = 0; i < freqs.length && i < values.length; i++) {
            freqs[i] = values[i];
        }
        invalidate();
    }

    public void setActiveBand(int band) {
        if (activeBand == band) return;
        activeBand = band;
        invalidate();
    }

    public void setOnGainChanged(OnGainChanged listener) {
        this.listener = listener;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        float padLeft = dp(14f);
        float padRight = dp(14f);
        float padTop = dp(10f);
        float padBottom = dp(18f);
        float areaTop = padTop;
        float areaBottom = height - padBottom;
        float areaHeight = areaBottom - areaTop;
        if (areaHeight <= 0f) return;
        float midY = areaTop + areaHeight / 2f;
        float innerWidth = Math.max(1f, width - padLeft - padRight);

        for (int i = -2; i <= 2; i++) {
            float y = midY - (areaHeight / 2f) * (i / 2f);
            canvas.drawLine(padLeft, y, width - padRight, y, i == 0 ? zeroPaint : gridPaint);
        }

        curve.reset();
        for (int i = 0; i < gains.length; i++) {
            float cx = padLeft + xForFreq(freqs[i], innerWidth);
            float ratio = gains[i] / RANGE_DB;
            if (ratio > 1f) ratio = 1f;
            else if (ratio < -1f) ratio = -1f;
            float y = midY - (areaHeight / 2f) * ratio;

            barPaint.setAlpha(i == activeBand ? 255 : 200);
            canvas.drawLine(cx, midY, cx, y, barPaint);

            if (i == 0) curve.moveTo(cx, y);
            else curve.lineTo(cx, y);

            canvas.drawText(label(freqs[i]), cx, height - dp(4f), labelPaint);
        }
        canvas.drawPath(curve, curvePaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                touchBand = bandAt(event.getX());
                if (touchBand < 0) return false;
                downY = event.getY();
                downGain = gains[touchBand];
                dragging = false;
                activeBand = touchBand;
                invalidate();
                if (listener != null) listener.onBandSelected(touchBand);
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (touchBand < 0) return false;
                float dy = downY - event.getY();
                if (!dragging && Math.abs(dy) < dp(TOUCH_SLOP_DP)) return true;
                dragging = true;
                float areaHeight = Math.max(1f, getHeight() - dp(10f) - dp(18f));
                float db = downGain + dy / (areaHeight / 2f) * RANGE_DB;
                if (db > RANGE_DB) db = RANGE_DB;
                else if (db < -RANGE_DB) db = -RANGE_DB;
                if (Math.abs(db - gains[touchBand]) > 0.05f) {
                    gains[touchBand] = db;
                    invalidate();
                    if (listener != null) listener.onGainChanged(touchBand, db);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean changed = dragging;
                touchBand = -1;
                dragging = false;
                invalidate();
                if (listener != null && changed) listener.onGainCommitted();
                return true;
            }
            default:
                return super.onTouchEvent(event);
        }
    }

    private int bandAt(float x) {
        float padLeft = dp(14f);
        float innerWidth = Math.max(1f, getWidth() - padLeft - dp(14f));
        int best = -1;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < freqs.length; i++) {
            float cx = padLeft + xForFreq(freqs[i], innerWidth);
            float d = Math.abs(cx - x);
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        return best;
    }

    private static float xForFreq(float freq, float width) {
        float f = freq < MIN_FREQ ? MIN_FREQ : (freq > MAX_FREQ ? MAX_FREQ : freq);
        return (float) (width * Math.log(f / MIN_FREQ) / Math.log(MAX_FREQ / MIN_FREQ));
    }

    private static String label(float freq) {
        if (freq < 1000f) return String.valueOf(Math.round(freq));
        float k = freq / 1000f;
        if (k >= 10f) return String.valueOf(Math.round(k)) + "k";
        return String.format(java.util.Locale.US, "%.1fk", k).replace(".0k", "k");
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
