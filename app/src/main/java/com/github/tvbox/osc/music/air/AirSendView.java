package com.github.tvbox.osc.music.air;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.Choreographer;
import android.view.View;

/**
 * 发送端全屏频闪视图：以屏幕刷新率逐帧交替绘制互补相位帧 A/B。
 * 人眼积分看到稳定暖色底图，摄像头短曝光单帧看到强载波。
 */
public class AirSendView extends View {
    private Bitmap phaseA;
    private Bitmap phaseB;
    private boolean showB;
    private String statusText = "";

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint statusPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();
    private final RectF dst = new RectF();

    private boolean frameLoopRunning;

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!frameLoopRunning) return;
            showB = !showB;
            invalidate();
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    public AirSendView(Context context) {
        super(context);
        init();
    }

    public AirSendView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public AirSendView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        bgPaint.setColor(Color.BLACK);
        statusPaint.setColor(0xFFFFE2B8);
        statusPaint.setTextAlign(Paint.Align.CENTER);
        statusPaint.setFakeBoldText(true);
        statusPaint.setShadowLayer(6f, 0f, 2f, 0xCC000000);
        setBackgroundColor(Color.BLACK);
    }

    public void setPhases(Bitmap a, Bitmap b, String status) {
        this.phaseA = a;
        this.phaseB = b;
        this.statusText = status == null ? "" : status;
        invalidate();
    }

    public void setStatus(String status) {
        this.statusText = status == null ? "" : status;
        invalidate();
    }

    public void clearPhases() {
        phaseA = null;
        phaseB = null;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!frameLoopRunning) {
            frameLoopRunning = true;
            Choreographer.getInstance().postFrameCallback(frameCallback);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        frameLoopRunning = false;
        Choreographer.getInstance().removeFrameCallback(frameCallback);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        canvas.drawRect(0, 0, w, h, bgPaint);
        Bitmap bmp = showB ? phaseB : phaseA;
        if (bmp != null && !bmp.isRecycled()) {
            float bw = bmp.getWidth();
            float bh = bmp.getHeight();
            float scale = Math.min(w / bw, h / bh);
            float dw = bw * scale;
            float dh = bh * scale;
            float left = (w - dw) * 0.5f;
            float top = (h - dh) * 0.5f;
            dst.set(left, top, left + dw, top + dh);
            canvas.drawBitmap(bmp, null, dst, bitmapPaint);

            if (!statusText.isEmpty()) {
                statusPaint.setTextSize(Math.max(28f, dh * 0.030f));
                float baseline = dst.bottom - dh * 0.012f;
                canvas.drawText(statusText, w * 0.5f, baseline, statusPaint);
            }
        }
    }
}
