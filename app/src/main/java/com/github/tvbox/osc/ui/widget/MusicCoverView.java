package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.github.tvbox.osc.R;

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
    /** 当前在途/最近一次 Glide 请求的目标边长与规范化 URL，用于判断是否需要更高清档位 */
    private int requestedSize;
    private String requestedUrl;
    /** 当前 cover 已解码的边长与规范化 URL，防止小尺寸位图在大视图里继续显示 */
    private int loadedSize;
    private String loadedUrl;
    /** 内置封面插画占位：按 label 稳定选一张，不再只画首字母 */
    private static final int[] DEFAULT_ART_RES = {
            R.drawable.ic_music_art_default_1, R.drawable.ic_music_art_default_2,
            R.drawable.ic_music_art_default_3, R.drawable.ic_music_art_default_4
    };
    private Drawable defaultArt;
    private int defaultArtRes;

    /** 可视窗口裁剪结果复用对象，滚动回调里不 new 对象 */
    private final Rect visibleRect = new Rect();
    private ViewTreeObserver scrollObserver;
    private boolean scrollListening;
    private boolean viewportCheckScheduled;
    private long lastScrollSyncMs;
    private final Runnable viewportCheckRunnable = new Runnable() {
        @Override
        public void run() {
            viewportCheckScheduled = false;
            syncViewportCover();
        }
    };
    private final ViewTreeObserver.OnScrollChangedListener scrollChangedListener =
            new ViewTreeObserver.OnScrollChangedListener() {
                @Override
                public void onScrollChanged() {
                    long now = SystemClock.uptimeMillis();
                    // 滚动中限频到 ~80ms 一次；松手后尾部还有一次兜底同步
                    if (now - lastScrollSyncMs >= 80) {
                        lastScrollSyncMs = now;
                        scheduleViewportCheck(0);
                    } else {
                        scheduleViewportCheck(80 - (now - lastScrollSyncMs));
                    }
                }
            };

    private static final Pattern KG_SIZE_DIR = Pattern.compile("/(120|150|200|240|300|400)(?=/)");
    private static final Pattern KW_JPG_SUFFIX = Pattern.compile("_\\d+(?=\\.jpg)");
    private static final Pattern KW_ALBUM_SIZE = Pattern.compile("/(120|300|400)(?=/)");
    private static final Pattern TX_IMAGE_VIEW = Pattern.compile("w/\\d+/h/\\d+");
    private static final Pattern TX_PATH_TAIL = Pattern.compile("/\\d+(\\?.*)?$");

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
        // 用硬件 Outline 圆角裁剪替代 onDraw 里的 canvas.clipPath：GPU 直接裁剪，滚动每帧省掉路径裁剪开销
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int w = getWidth();
                int h = getHeight();
                float r = circular ? Math.min(w, h) / 2f
                        : radiusDp * getResources().getDisplayMetrics().density;
                outline.setRoundRect(0, 0, w, h, r);
            }
        });
        setClipToOutline(true);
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
        if (url.equals(coverUrl)) {
            startCoverLoad();
            return;
        }
        coverUrl = url;
        cover = null;
        loadedSize = 0;
        loadedUrl = null;
        startCoverLoad();
        invalidate();
    }

    /**
     * 未测量完成（宽高为 0）时返回 0，绝不退回 32px 兜底。
     * 按 16px 步进桶紧贴真实显示像素（同类行/卡宽度一致，桶一致仍稳定命中 Glide 缓存），上限 640px，
     * 避免小卡超采到过大位图导致每帧缩放绘制负载过高。
     */
    private int targetSizePx() {
        int maxDim = Math.max(getWidth(), getHeight());
        if (maxDim <= 0) return 0;
        int bucket = ((maxDim + 15) / 16) * 16;
        return Math.max(128, Math.min(640, bucket));
    }

    private void startCoverLoad() {
        // 严格门控：必须真正落在屏幕且未被父容器（ScrollView/HorizontalScrollView）裁剪掉才发起请求
        if (TextUtils.isEmpty(coverUrl) || !isInVisibleViewport()) return;
        final int size = targetSizePx();
        if (size <= 0) return;
        final String resolved = resolveCoverUrl(coverUrl, size);
        // 已有同档且像素足够的封面，或在途请求就是该尺寸：直接复用，避免重复解码
        if (cover != null && TextUtils.equals(loadedUrl, resolved) && loadedSize >= size) return;
        if (coverTarget != null && requestedSize == size && TextUtils.equals(requestedUrl, resolved)) return;

        requestedSize = size;
        requestedUrl = resolved;
        final String rawUrl = coverUrl;
        try {
            if (coverTarget != null) Glide.with(this).clear(coverTarget);
            coverTarget = new CustomTarget<Bitmap>(size, size) {
                @Override
                public void onResourceReady(@NonNull Bitmap resource,
                                            @Nullable Transition<? super Bitmap> transition) {
                    if (!rawUrl.equals(coverUrl)) return;
                    loadedSize = size;
                    loadedUrl = resolved;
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
            Glide.with(this).asBitmap().load(resolved)
                    .override(size, size)
                    .into(coverTarget);
        } catch (Throwable ignored) {
            // 视图已销毁时 Glide 会抛异常，保持渐变占位即可
        }
    }

    private void clearCover() {
        coverUrl = null;
        cover = null;
        requestedSize = 0;
        requestedUrl = null;
        loadedSize = 0;
        loadedUrl = null;
        try {
            if (coverTarget != null) Glide.with(this).clear(coverTarget);
        } catch (Throwable ignored) {
        }
        coverTarget = null;
        invalidate();
    }

    /**
     * 按目标像素把封面 URL 映射到平台对应的高清/缩略规格。
     * 分档稳定：小档统一 300px 源图、大档统一 500~600px 源图，URL 本身不同 → Glide 缓存 key 天然隔离，
     * 列表小图缓存永远不会被网格/详情大图误用；同时避免网易拉几 MB 原图、酷狗只拿 240px、QQ 只拿 300px。
     */
    public static String resolveCoverUrl(String url, int targetPx) {
        if (TextUtils.isEmpty(url)) return url;
        try {
            String lower = url.toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("kgimg.com") || lower.contains("kugou.com")) {
                String spec = targetPx <= 200 ? "300" : (targetPx <= 380 ? "400" : "500");
                if (url.contains("{size}")) return url.replace("{size}", spec);
                // KG_SIZE_DIR 匹配的是「/尺寸」（前瞻 / 不消耗后面的斜杠），替换时必须补回前导 /
                // 否则 http://imge.kugou.com/stdmusic/240/... 会变成 .../stdmusic300/... 导致 404
                return KG_SIZE_DIR.matcher(url).replaceAll("/" + spec);
            }
            if (lower.contains("kuwo.cn")) {
                String spec = targetPx <= 200 ? "300" : (targetPx <= 380 ? "400" : "500");
                // 酷我歌曲封面目录段 /120/（搜索 web_albumpic_short 补前缀后、歌单详情 albumpic）升到 300/400/500
                if (lower.contains("/albumcover/")) {
                    return KW_ALBUM_SIZE.matcher(url).replaceFirst("/" + spec);
                }
                // 酷我歌单后缀 _120 才是真 120px，_500 服务端上限也是 300；统一 _500 让列表/网格共享同一张最优源图
                if (lower.endsWith(".jpg") && KW_JPG_SUFFIX.matcher(url).find()) {
                    return KW_JPG_SUFFIX.matcher(url).replaceFirst("_500");
                }
                return url;
            }
            if (lower.contains("y.qq.com") || lower.contains("qpic.y.qq.com")) {
                // qpic 路径档只支持官方固定尺寸（400 会 400 Bad Request），保持 300 / 600 两档
                String spec = targetPx <= 240 ? "300" : "600";
                if (url.contains("imageView2")) {
                    return TX_IMAGE_VIEW.matcher(url).replaceFirst("w/" + spec + "/h/" + spec);
                }
                Matcher m = TX_PATH_TAIL.matcher(url);
                if (m.find()) {
                    String tail = m.group(1) == null ? "" : m.group(1);
                    return url.substring(0, m.start()) + "/" + spec + tail;
                }
                return url;
            }
            if (lower.contains("music.126.net")) {
                String spec = targetPx <= 200 ? "300" : (targetPx <= 380 ? "400" : "500");
                int q = url.indexOf('?');
                String base = (q >= 0 ? url.substring(0, q) : url).replace("http://", "https://");
                return base + "?param=" + spec + "y" + spec;
            }
        } catch (Throwable ignored) {
        }
        return url;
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

        invalidateOutline();
        if (defaultArt != null) defaultArt.setBounds(0, 0, w, h);
        // 横向 LinearLayout 里几十屏外的子项也会回调 onSizeChanged，这里绝不直接加载，只排一次可视窗口检查
        scheduleViewportCheck(0);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // 统一由 syncVisibilityLoad 按可见性决定注册时机，隐藏页不挂全局滚动监听
        syncVisibilityLoad();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(viewportCheckRunnable);
        viewportCheckScheduled = false;
        detachScrollListener();
        releaseHiddenCover();
        super.onDetachedFromWindow();
    }

    private void attachScrollListener() {
        if (scrollListening || !isAttachedToWindow()) return;
        ViewTreeObserver observer = getViewTreeObserver();
        if (observer != null && observer.isAlive()) {
            observer.addOnScrollChangedListener(scrollChangedListener);
            scrollObserver = observer;
            scrollListening = true;
        }
    }

    private void detachScrollListener() {
        if (!scrollListening) return;
        if (scrollObserver != null && scrollObserver.isAlive()) {
            scrollObserver.removeOnScrollChangedListener(scrollChangedListener);
        }
        scrollObserver = null;
        scrollListening = false;
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        syncVisibilityLoad();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        syncVisibilityLoad();
    }

    private void syncVisibilityLoad() {
        if (!isAttachedToWindow()) return;
        if (isShown() && getWindowVisibility() == VISIBLE) {
            // 页面可见才挂全局滚动监听：ViewTreeObserver 广播是窗口级的，
            // 纯滚动只更新 RenderNode 偏移，不一定重调子 View onDraw，需监听树滚动增删封面
            attachScrollListener();
            // 页面重新可见时只恢复屏幕内的封面，屏幕外等滚动到窗口内再加载
            scheduleViewportCheck(0);
        } else {
            // GONE 页不会 detach，不反注册会让首页每次滚动都回调所有隐藏页的封面（O(N) 调度开销）
            detachScrollListener();
            removeCallbacks(viewportCheckRunnable);
            viewportCheckScheduled = false;
            releaseHiddenCover();
        }
    }

    private void scheduleViewportCheck(long delayMs) {
        if (!isAttachedToWindow() || viewportCheckScheduled) return;
        viewportCheckScheduled = true;
        if (delayMs <= 0) post(viewportCheckRunnable);
        else postDelayed(viewportCheckRunnable, delayMs);
    }

    /**
     * 当前是否足够显示在屏幕可视窗口内（加载门槛：横向/纵向可见部分均 >= 25%）。
     * HorizontalScrollView 右侧几十屏外的卡片 isShown() 仍是 true，但 getGlobalVisibleRect 会返回 false。
     */
    private boolean isInVisibleViewport() {
        return isInVisibleViewport(0.25f);
    }

    private boolean isInVisibleViewport(float minVisibleRatio) {
        if (!isAttachedToWindow() || !isShown() || getWindowVisibility() != VISIBLE) return false;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return false;
        if (!getGlobalVisibleRect(visibleRect)) return false;
        return visibleRect.width() >= w * minVisibleRatio && visibleRect.height() >= h * minVisibleRatio;
    }

    private void syncViewportCover() {
        if (!isAttachedToWindow()) return;
        if (isInVisibleViewport(0.25f)) {
            startCoverLoad();
        } else if ((cover != null || coverTarget != null) && !isInVisibleViewport(0f)) {
            // 加载用 25% 门槛、释放用 0%（完全滑出）门槛，中间留出缓冲带避免边缘来回抖动反复解码
            releaseHiddenCover();
        }
    }

    /**
     * 页面切到 GONE / 窗口不可见时释放位图与 Glide target（保留 coverUrl），
     * 防止单 Activity 多页面模式下隐藏页的成百上千张封面继续占内存和 GPU 纹理预算。
     */
    private void releaseHiddenCover() {
        try {
            if (coverTarget != null) Glide.with(this).clear(coverTarget);
        } catch (Throwable ignored) {
        }
        coverTarget = null;
        requestedSize = 0;
        requestedUrl = null;
        loadedSize = 0;
        loadedUrl = null;
        cover = null;
        invalidate();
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
        // 硬件加速下圆角裁剪已由 setClipToOutline 完成，不再每帧走昂贵的 clipPath；软件渲染才走路径裁剪
        if (!isHardwareAccelerated()) canvas.clipPath(clipPath);

        if (cover != null) {
            drawBitmapCover(canvas, width, height);
        } else {
            // 兜底：只有确认处于可视窗口内才补发请求，屏幕外绝不触发
            if (coverTarget == null && !TextUtils.isEmpty(coverUrl) && isInVisibleViewport()) {
                startCoverLoad();
            }
            drawDefaultArt(canvas, width, height);
        }
        canvas.restore();
    }

    private void drawDefaultArt(Canvas canvas, int width, int height) {
        int res = DEFAULT_ART_RES[(label.hashCode() & 0x7fffffff) % DEFAULT_ART_RES.length];
        if (defaultArt == null || defaultArtRes != res) {
            defaultArtRes = res;
            try {
                defaultArt = getContext().getDrawable(res).mutate();
            } catch (Throwable ignored) {
                defaultArt = null;
            }
        }
        if (defaultArt != null) {
            defaultArt.setBounds(0, 0, width, height);
            defaultArt.draw(canvas);
        } else {
            drawGradientCover(canvas, width, height);
            drawInitial(canvas, width, height);
        }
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
