package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * 桌面歌词字体颜色的调色板：
 *
 * <p>上面一块是饱和度 / 明度区域，下面一条是色相条。手指在任意一块上拖动即可选色，
 * 不提供任何预置色块，颜色完全由用户自己调。</p>
 */
public class ColorPickerView extends View {

    public interface OnColorChangedListener {
        void onColorChanged(int color);
    }

    private static final int[] HUE_COLORS = {
            0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF,
            0xFF0000FF, 0xFFFF00FF, 0xFFFF0000
    };

    private final Paint svPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint huePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectorFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectorDark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectorLight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF paletteRect = new RectF();
    private final RectF hueRect = new RectF();
    private final float[] hsv = new float[]{0f, 0f, 1f};

    private float corner;
    private float gap;
    private float hueHeight;
    private float selectorRadius;
    private float thumbHalfWidth;
    private OnColorChangedListener listener;
    private boolean draggingPalette;
    private boolean draggingHue;

    public ColorPickerView(Context context) {
        this(context, null);
    }

    public ColorPickerView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ColorPickerView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;
        corner = 10f * density;
        gap = 18f * density;
        hueHeight = 22f * density;
        selectorRadius = 11f * density;
        thumbHalfWidth = 4f * density;

        selectorDark.setStyle(Paint.Style.STROKE);
        selectorDark.setStrokeWidth(4f * density);
        selectorDark.setColor(0x66000000);

        selectorLight.setStyle(Paint.Style.STROKE);
        selectorLight.setStrokeWidth(2.5f * density);
        selectorLight.setColor(Color.WHITE);

        thumbFill.setStyle(Paint.Style.FILL);
        thumbFill.setColor(Color.WHITE);

        thumbBorder.setStyle(Paint.Style.STROKE);
        thumbBorder.setStrokeWidth(1.5f * density);
        thumbBorder.setColor(0x99000000);

        setFocusable(true);
        setClickable(true);
    }

    public void setOnColorChangedListener(OnColorChangedListener listener) {
        this.listener = listener;
    }

    /** 用已有颜色初始化（只取 RGB，透明度由设置项单独控制） */
    public void setColor(int color) {
        Color.colorToHSV(color | 0xFF000000, hsv);
        updateSvShader();
        invalidate();
    }

    /** 当前选中的颜色，始终不透明 */
    public int getColor() {
        return Color.HSVToColor(hsv);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float paletteHeight = Math.max(1f, h - hueHeight - gap);
        paletteRect.set(0f, 0f, w, paletteHeight);
        hueRect.set(0f, paletteHeight + gap, w, h);
        updateSvShader();
        shadePaint.setShader(new LinearGradient(0f, paletteRect.top, 0f, paletteRect.bottom,
                0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
        huePaint.setShader(new LinearGradient(hueRect.left, 0f, hueRect.right, 0f,
                HUE_COLORS, null, Shader.TileMode.CLAMP));
    }

    private void updateSvShader() {
        if (paletteRect.width() <= 0f) return;
        int pureHue = Color.HSVToColor(new float[]{hsv[0], 1f, 1f});
        svPaint.setShader(new LinearGradient(paletteRect.left, 0f, paletteRect.right, 0f,
                Color.WHITE, pureHue, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (paletteRect.width() <= 0f || paletteRect.height() <= 0f) return;

        // 饱和度 / 明度区域
        clipPath.reset();
        clipPath.addRoundRect(paletteRect, corner, corner, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clipPath);
        canvas.drawRect(paletteRect, svPaint);
        canvas.drawRect(paletteRect, shadePaint);
        canvas.restoreToCount(save);

        // 选中点
        float cx = paletteRect.left + hsv[1] * paletteRect.width();
        float cy = paletteRect.top + (1f - hsv[2]) * paletteRect.height();
        selectorFill.setColor(getColor());
        canvas.drawCircle(cx, cy, selectorRadius, selectorFill);
        canvas.drawCircle(cx, cy, selectorRadius, selectorDark);
        canvas.drawCircle(cx, cy, selectorRadius, selectorLight);

        // 色相条
        canvas.drawRoundRect(hueRect, hueHeight / 2f, hueHeight / 2f, huePaint);
        float hx = hueRect.left + hsv[0] / 360f * hueRect.width();
        float tx = Math.max(hueRect.left + thumbHalfWidth + 1f,
                Math.min(hueRect.right - thumbHalfWidth - 1f, hx));
        float overhang = 4f * getResources().getDisplayMetrics().density;
        RectF thumb = new RectF(tx - thumbHalfWidth, hueRect.top - overhang,
                tx + thumbHalfWidth, hueRect.bottom + overhang);
        float thumbRadius = thumbHalfWidth;
        canvas.drawRoundRect(thumb, thumbRadius, thumbRadius, thumbFill);
        canvas.drawRoundRect(thumb, thumbRadius, thumbRadius, thumbBorder);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!updateFromTouch(event.getX(), event.getY())) return false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!draggingPalette && !draggingHue) return false;
                updateFromTouch(event.getX(), event.getY());
                return true;
            case MotionEvent.ACTION_UP:
                if (draggingPalette || draggingHue) performClick();
                draggingPalette = false;
                draggingHue = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            case MotionEvent.ACTION_CANCEL:
                draggingPalette = false;
                draggingHue = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private boolean updateFromTouch(float x, float y) {
        if (paletteRect.width() <= 0f || hueRect.width() <= 0f) return false;
        float split = (paletteRect.bottom + hueRect.top) / 2f;
        if (y >= split) {
            draggingHue = true;
            draggingPalette = false;
            float ratio = clamp((x - hueRect.left) / hueRect.width(), 0f, 1f);
            hsv[0] = ratio * 360f;
            updateSvShader();
        } else {
            draggingPalette = true;
            draggingHue = false;
            hsv[1] = clamp((x - paletteRect.left) / paletteRect.width(), 0f, 1f);
            hsv[2] = 1f - clamp((y - paletteRect.top) / paletteRect.height(), 0f, 1f);
        }
        invalidate();
        if (listener != null) listener.onColorChanged(getColor());
        return true;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
