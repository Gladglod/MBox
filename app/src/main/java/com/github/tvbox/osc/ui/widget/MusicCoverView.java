package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;

/**
 * 封面占位图。
 *
 * <p>现在的数据里没有真实封面，与其摆一堆灰色方块，不如按标题算一个稳定的
 * 渐变底 + 首字母，至少列表看起来是"有内容"的。同一个标题每次进来颜色一样，
 * 不会一刷新就换脸。</p>
 *
 * <p>以后接了真实封面，调 {@link #setCover(Bitmap)} 就行，圆角裁剪和占位逻辑
 * 都已经在里面了。</p>
 */
public class MusicCoverView extends View {
    /** 8 组渐变：每组「深色 → 亮色」，白字压在上面都够对比 */
    private static final int[][] PALETTE = {
            {0xFF6D28D9, 0xFFDB2777},
            {0xFF0EA5E9, 0xFF22D3EE},
            {0xFFF59E0B, 0xFFEF4444},
            {0xFF059669, 0xFF84CC16},
            {0xFF4F46E5, 0xFF8B5CF6},
            {0xFFE11D48, 0xFFFB923C},
            {0xFF0F766E, 0xFF14B8A6},
            {0xFF7C2D12, 0xFFCA8A04},
    };

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final RectF bitmapRect = new RectF();
    private final Path clipPath = new Path();

    private String label = "";
    private int seed;
    private float radiusDp = 12f;
    private boolean circular;
    private Bitmap cover;
    /** 正在加载的封面地址，用于去重和取消上一次请求 */
    private String coverUrl;
    private CustomTarget<Bitmap> coverTarget;

    public MusicCoverView(Context context) {
        this(context, null);
    }

    public MusicCoverView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public MusicCoverView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        glyphPaint.setTextAlign(Paint.Align.CENTER);
        glyphPaint.setFakeBoldText(true);
    }

    /**
     * 用一段文本决定封面的颜色和首字母。
     * 同一个文本永远得到同一套颜色。
     */
    public void setLabel(String text) {
        String value = text == null ? "" : text;
        if (value.equals(label)) return;
        label = value;
        // 用 & 而不是 Math.abs：Integer.MIN_VALUE 取绝对值还是负数，会越界
        seed = value.hashCode() & 0x7fffffff;
        if (getWidth() > 0) onSizeChanged(getWidth(), getHeight(), getWidth(), getHeight());
        invalidate();
    }

    /** 已有真实封面时用这个；传 null 回到渐变占位 */
    public void setCover(Bitmap bitmap) {
        cover = bitmap;
        // 清空封面时把地址一起清掉，否则下次同一个地址会被去重逻辑挡住、永远不再加载
        if (bitmap == null) coverUrl = null;
        invalidate();
        if (bitmap != null && coverListener != null) coverListener.onCoverLoaded(bitmap);
    }

    /** 封面解码完成后回调，播放页拿它去推背景主色 */
    public interface OnCoverLoadedListener {
        void onCoverLoaded(Bitmap bitmap);
    }

    private OnCoverLoadedListener coverListener;

    public void setOnCoverLoadedListener(OnCoverLoadedListener listener) {
        coverListener = listener;
        if (listener != null && cover != null) listener.onCoverLoaded(cover);
    }

    /** 当前已解码的封面；还没加载好就是 null */
    public Bitmap getCoverBitmap() {
        return cover;
    }

    /**
     * 按地址加载封面。
     *
     * <p>两个关键点：1) 等 view 测量完再发请求，否则拿不到目标尺寸；
     * 2) 显式 override 到很小的尺寸 —— 一个榜单几十行，按原图解码的话
     * 每张几 MB 的 bitmap 会把主线程和内存直接打爆。</p>
     */
    public void setCoverUrl(final String url) {
        if (TextUtils.isEmpty(url)) {
            clearCover();
            return;
        }
        if (url.equals(coverUrl)) return;
        coverUrl = url;
        cover = null;
        invalidate();
        startCoverLoad();
    }

    private void startCoverLoad() {
        if (TextUtils.isEmpty(coverUrl) || !isAttachedToWindow()) return;
        // 缩略图最大 200px 足够，52dp 的封面用不了更大
        int size = Math.max(32, Math.min(200, Math.max(getWidth(), getHeight())));
        try {
            if (coverTarget != null) Glide.with(this).clear(coverTarget);
            coverTarget = new CustomTarget<Bitmap>(size, size) {
                @Override
                public void onResourceReady(@NonNull Bitmap resource,
                                            @Nullable Transition<? super Bitmap> transition) {
                    cover = resource;
                    invalidate();
                    if (coverListener != null) coverListener.onCoverLoaded(resource);
                }

                @Override
                public void onLoadCleared(@Nullable Drawable placeholder) {
                    cover = null;
                    invalidate();
                }
            };
            Glide.with(this).asBitmap().load(coverUrl)
                    .override(size, size)
                    .into(coverTarget);
        } catch (Throwable ignored) {
            // 视图已销毁时 Glide 会抛异常，保持渐变占位即可
        }
    }

    private void clearCover() {
        coverUrl = null;
        cover = null;
        try {
            if (coverTarget != null) Glide.with(this).clear(coverTarget);
        } catch (Throwable ignored) {
        }
        coverTarget = null;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float radius = circular
                ? Math.min(w, h) / 2f
                : radiusDp * getResources().getDisplayMetrics().density;
        rect.set(0f, 0f, w, h);
        clipPath.reset();
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);

        int[] colors = PALETTE[seed % PALETTE.length];
        fillPaint.setShader(new LinearGradient(0f, 0f, w, h,
                colors[0], colors[1], Shader.TileMode.CLAMP));
        // 高光 shader 只在这里建一次；放 onDraw 里每帧 new 一个会卡
        sheenPaint.setShader(new RadialGradient(w * 0.22f, h * 0.16f,
                Math.max(w, h) * 0.78f,
                new int[]{0x33FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));

        if (!TextUtils.isEmpty(coverUrl) && cover == null) startCoverLoad();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!TextUtils.isEmpty(coverUrl) && cover == null) startCoverLoad();
    }

    public void setCornerRadiusDp(float dp) {
        if (Math.abs(dp - radiusDp) < 0.01f) return;
        radiusDp = dp;
        // 圆角变了要重建裁剪路径
        if (getWidth() > 0) onSizeChanged(getWidth(), getHeight(), getWidth(), getHeight());
        invalidate();
    }

    /** 裁剪成正圆（半径取宽高较小者的一半），不受 setCornerRadiusDp 影响 */
    public void setCircular(boolean circular) {
        if (this.circular == circular) return;
        this.circular = circular;
        if (getWidth() > 0) onSizeChanged(getWidth(), getHeight(), getWidth(), getHeight());
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        canvas.save();
        canvas.clipPath(clipPath);

        if (cover != null) {
            drawBitmapCover(canvas, width, height);
        } else {
            drawGradientCover(canvas, width, height);
            drawInitial(canvas, width, height);
        }
        canvas.restore();
    }

    private void drawGradientCover(Canvas canvas, int width, int height) {
        canvas.drawRect(rect, fillPaint);
        canvas.drawRect(rect, sheenPaint);
    }

    private void drawInitial(Canvas canvas, int width, int height) {
        String trimmed = label == null ? "" : label.trim();
        String text = trimmed.isEmpty() ? "♪" : trimmed.substring(0, 1).toUpperCase();
        glyphPaint.setTextSize(height * 0.46f);
        glyphPaint.setColor(0x59FFFFFF);
        float baseline = height / 2f - (glyphPaint.descent() + glyphPaint.ascent()) / 2f;
        canvas.drawText(text, width / 2f, baseline, glyphPaint);
    }

    private void drawBitmapCover(Canvas canvas, int width, int height) {
        float scale = Math.max(width / (float) cover.getWidth(), height / (float) cover.getHeight());
        float drawWidth = cover.getWidth() * scale;
        float drawHeight = cover.getHeight() * scale;
        bitmapRect.set((width - drawWidth) / 2f, (height - drawHeight) / 2f,
                (width + drawWidth) / 2f, (height + drawHeight) / 2f);
        bitmapPaint.setColorFilter(null);
        canvas.drawBitmap(cover, null, bitmapRect, bitmapPaint);
    }

    /** 给需要的地方（例如详情弹窗）取当前占位色，省得再算一遍 */
    public int placeholderColor() {
        return placeholderColorFor(label);
    }

    /** 只有标题、没有 View 实例时（例如切歌时相邻曲目的背景色）算同一个占位色 */
    public static int placeholderColorFor(String text) {
        int seed = (text == null ? "" : text).hashCode() & 0x7fffffff;
        int[] colors = PALETTE[seed % PALETTE.length];
        return Color.argb(255, Color.red(colors[0]), Color.green(colors[0]), Color.blue(colors[0]));
    }
}
