package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.util.ShapeTokens;
import com.github.tvbox.osc.util.ThemeUtil;
import com.google.android.material.shape.CornerFamily;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.google.android.material.shape.ShapeAppearancePathProvider;

/**
 * S1b 通用玻璃表面：半透明填充 + 顶部高光 + 1dp 细描边 + 可选内阴影。
 *
 * <p>它是 {@code glass_card_* / glass_bar_* / music_glass_*} 的统一实现：形状走
 * {@link ShapeTokens} 的 {@link ShapeAppearanceModel}，颜色仍读现有 glass_* token，
 * 因此替换后调用方（XML 里的 bg_glass_* / 自定义 View 的公开 API）都不需要改。</p>
 *
 * <p>真模糊增强（API 31+）收敛在本类一处：{@link #applyBackdropBlur(View, float)}
 * 用 {@code RenderEffect.createBlurEffect} 模糊静态背景层；API 29/30 跳过，靠
 * 半透明 + 高光 + 细描边 + {@link BlurredAuraDrawable} 背景柔光斑模拟，观感不掉档。</p>
 */
public class GlassSurface extends Drawable {

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rectF = new RectF();

    private ShapeAppearanceModel shapeModel;
    private int fillColor;
    private int fillTopColor;
    private int strokeColor;
    private int highlightColor;
    private int innerShadowColor;
    private float strokeWidthPx;
    private float innerShadowHeightPx;
    private boolean innerShadowEnabled;

    private int alpha = 255;

    private GlassSurface() {
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        highlightPaint.setStyle(Paint.Style.FILL);
        innerShadowPaint.setStyle(Paint.Style.FILL);
    }

    /**
     * 卡片玻璃：氛围光斑背景上的「主题色薄雾玻璃」。
     * 半透明填充（日 72%→50% 白 / 夜深灰）+ 顶部叠一层很淡的主题色，描边取主题色低透明，
     * 让卡片跟氛围光斑、强调色同色系，不再是突兀的纯白块；仍保留顶部高光与内阴影做厚度。
     */
    public static GlassSurface card(Context context) {
        GlassSurface s = new GlassSurface();
        s.shapeModel = ShapeTokens.card(context);
        boolean night = ThemeUtil.isNight(context);
        int accent = ThemeUtil.accentColor(context);
        int fill = ContextCompat.getColor(context, R.color.glass_aura_card_fill);
        int fillTop = ContextCompat.getColor(context, R.color.glass_aura_card_fill_top);
        s.fillColor = fill;
        // 顶部往强调色偏一点点，往下回到中性玻璃色，形成「被主题色晕染的玻璃」过渡
        s.fillTopColor = blendColor(fillTop, accent, night ? 0.18f : 0.10f);
        // 描边：主题色低透明（日 24% / 夜 35%），边缘像被光斑染色
        s.strokeColor = withAlpha(accent, night ? 0x59 : 0x3D);
        s.highlightColor = ContextCompat.getColor(context, R.color.glass_card_highlight);
        s.strokeWidthPx = context.getResources().getDimension(R.dimen.shape_stroke_glass);
        s.innerShadowEnabled = true;
        s.innerShadowColor = night ? 0x33000000 : 0x12000000;
        s.innerShadowHeightPx = 10f * context.getResources().getDisplayMetrics().density;
        return s;
    }

    /** 圆形玻璃按钮：与 {@link #card} 同一套「主题色薄雾」玻璃，形状换成全圆角（方形视图上即正圆）。 */
    public static GlassSurface circle(Context context) {
        GlassSurface s = card(context);
        s.shapeModel = ShapeTokens.pill(context);
        return s;
    }

    /** 保留旧卡片语义（纯 glass_card_* token，无主题色薄雾）。 */
    public static GlassSurface plainCard(Context context) {
        GlassSurface s = new GlassSurface();
        s.shapeModel = ShapeTokens.card(context);
        s.fillColor = ContextCompat.getColor(context, R.color.glass_card_fill);
        s.strokeColor = ContextCompat.getColor(context, R.color.glass_card_stroke);
        s.highlightColor = ContextCompat.getColor(context, R.color.glass_card_highlight);
        s.strokeWidthPx = context.getResources().getDimension(R.dimen.shape_stroke_glass);
        s.innerShadowEnabled = true;
        s.innerShadowColor = ThemeUtil.isNight(context) ? 0x33000000 : 0x14000000;
        s.innerShadowHeightPx = 10f * context.getResources().getDisplayMetrics().density;
        return s;
    }

    /**
     * S1c 通用 Chip 玻璃：全胶囊形。
     * 选中态 = 主题色浅底 + 主题色描边 + 顶部高光；未选中 = glass_row_* 玻璃底 + 细描边。
     */
    public static GlassSurface chip(Context context, boolean selected) {
        GlassSurface s = new GlassSurface();
        s.shapeModel = ShapeTokens.pill(context);
        s.strokeWidthPx = context.getResources().getDimension(R.dimen.shape_stroke_glass);
        s.highlightColor = ContextCompat.getColor(context, R.color.glass_card_highlight);
        if (selected) {
            s.fillColor = ThemeUtil.resolveColor(context, R.color.ui_accent_soft);
            s.strokeColor = ThemeUtil.accentColor(context);
        } else {
            s.fillColor = ContextCompat.getColor(context, R.color.glass_row_fill);
            s.strokeColor = ContextCompat.getColor(context, R.color.glass_row_stroke);
        }
        return s;
    }

    /** 列表行玻璃（直播频道行 / 歌曲行等）：对称圆角，未选中玻璃底 + 细描边，选中主题色浅底 + 主题色描边。 */
    public static GlassSurface listRow(Context context, boolean selected) {
        GlassSurface s = new GlassSurface();
        float radius = context.getResources().getDimension(R.dimen.shape_radius_lg);
        s.shapeModel = ShapeAppearanceModel.builder()
                .setAllCorners(CornerFamily.ROUNDED, radius)
                .build();
        s.strokeWidthPx = context.getResources().getDimension(R.dimen.shape_stroke_glass);
        s.highlightColor = ContextCompat.getColor(context, R.color.glass_card_highlight);
        if (selected) {
            s.fillColor = ThemeUtil.resolveColor(context, R.color.ui_accent_soft);
            s.strokeColor = ThemeUtil.accentColor(context);
        } else {
            s.fillColor = ContextCompat.getColor(context, R.color.glass_card_fill);
            s.strokeColor = ContextCompat.getColor(context, R.color.glass_card_stroke);
        }
        return s;
    }

    /** 轻提示胶囊：日/夜半透明玻璃（跟随 dialog_panel_bg）+ 主题色薄描边 + 顶部高光，配 ui_text_* 文字。 */
    public static GlassSurface toast(Context context) {
        GlassSurface s = new GlassSurface();
        s.shapeModel = ShapeTokens.pill(context);
        s.fillColor = ContextCompat.getColor(context, R.color.dialog_panel_bg);
        s.strokeColor = ThemeUtil.resolveColor(context, R.color.glass_indicator_stroke);
        s.highlightColor = ContextCompat.getColor(context, R.color.glass_card_highlight);
        s.strokeWidthPx = context.getResources().getDimension(R.dimen.shape_stroke_glass);
        return s;
    }

    /**
     * S1d 弹窗面板：原本的半透明玻璃（日/夜由 dialog_panel_bg 切换）+
     * 主题色薄描边 + 顶部高光 + 内阴影，圆角统一为 28dp 对称圆角。
     */
    public static GlassSurface dialog(Context context) {
        GlassSurface s = new GlassSurface();
        s.shapeModel = ShapeTokens.card(context);
        boolean night = ThemeUtil.isNight(context);
        s.fillColor = ContextCompat.getColor(context, R.color.dialog_panel_bg);
        s.strokeColor = ThemeUtil.resolveColor(context, R.color.glass_indicator_stroke);
        s.highlightColor = ContextCompat.getColor(context, R.color.glass_card_highlight);
        s.strokeWidthPx = context.getResources().getDimension(R.dimen.shape_stroke_glass);
        s.innerShadowEnabled = true;
        s.innerShadowColor = night ? 0x33000000 : 0x12000000;
        s.innerShadowHeightPx = 10f * context.getResources().getDisplayMetrics().density;
        return s;
    }

    private static int blendColor(int base, int overlay, float ratio) {
        float r = Math.max(0f, Math.min(1f, ratio));
        int red = Math.round(Color.red(base) * (1f - r) + Color.red(overlay) * r);
        int green = Math.round(Color.green(base) * (1f - r) + Color.green(overlay) * r);
        int blue = Math.round(Color.blue(base) * (1f - r) + Color.blue(overlay) * r);
        return Color.argb(Color.alpha(base), red, green, blue);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    /** 底部导航胶囊玻璃：glass_bar_* token + 全圆角。 */
    public static GlassSurface bar(Context context) {
        GlassSurface s = new GlassSurface();
        s.shapeModel = ShapeTokens.pill(context);
        s.fillColor = ContextCompat.getColor(context, R.color.glass_bar_bg);
        s.strokeColor = ContextCompat.getColor(context, R.color.glass_bar_stroke);
        s.highlightColor = ContextCompat.getColor(context, R.color.glass_bar_highlight);
        s.strokeWidthPx = context.getResources().getDimension(R.dimen.shape_stroke_glass);
        return s;
    }

    /** 音乐迷你播放器玻璃：music_glass_* token + 顶部渐变（描边交给进度环）。 */
    public static GlassSurface music(Context context) {
        GlassSurface s = new GlassSurface();
        s.shapeModel = ShapeTokens.pill(context);
        s.fillColor = ContextCompat.getColor(context, R.color.music_glass_fill);
        s.fillTopColor = ContextCompat.getColor(context, R.color.music_glass_fill_top);
        s.strokeWidthPx = 0f;
        return s;
    }

    /** 面板玻璃：glass_card_* token + 统一 xl 圆角。 */
    public static GlassSurface panel(Context context) {
        GlassSurface s = new GlassSurface();
        s.shapeModel = ShapeTokens.panel(context);
        s.fillColor = ContextCompat.getColor(context, R.color.glass_card_fill);
        s.strokeColor = ContextCompat.getColor(context, R.color.glass_card_stroke);
        s.highlightColor = ContextCompat.getColor(context, R.color.glass_card_highlight);
        s.strokeWidthPx = context.getResources().getDimension(R.dimen.shape_stroke_glass);
        return s;
    }

    /** 可选内阴影：底部向内渐隐的一层暗边，让玻璃在亮底上也有厚度。 */
    public GlassSurface setInnerShadow(int color, float heightPx) {
        this.innerShadowEnabled = true;
        this.innerShadowColor = color;
        this.innerShadowHeightPx = heightPx;
        invalidateSelf();
        return this;
    }

    public GlassSurface setShape(ShapeAppearanceModel model) {
        this.shapeModel = model;
        invalidateSelf();
        return this;
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        invalidateSelf();
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty() || shapeModel == null) return;
        rectF.set(b);
        path.reset();
        ShapeAppearancePathProvider.getInstance().calculatePath(shapeModel, 1f, rectF, path);

        fillPaint.setAlpha(alpha);
        fillPaint.setShader(null);
        fillPaint.setColor(fillColor);
        if (fillTopColor != 0 && fillTopColor != fillColor) {
            fillPaint.setShader(new LinearGradient(0f, b.top, 0f, b.bottom,
                    fillTopColor, fillColor, Shader.TileMode.CLAMP));
        }
        canvas.drawPath(path, fillPaint);

        int save = canvas.save();
        canvas.clipPath(path);
        if (highlightColor != 0) {
            highlightPaint.setAlpha(alpha);
            highlightPaint.setShader(new LinearGradient(0f, b.top, 0f,
                    b.top + b.height() * 0.62f, highlightColor, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRect(b, highlightPaint);
        }
        if (innerShadowEnabled && innerShadowColor != 0 && innerShadowHeightPx > 0f) {
            innerShadowPaint.setAlpha(alpha);
            innerShadowPaint.setShader(new LinearGradient(0f,
                    b.bottom - innerShadowHeightPx, 0f, b.bottom,
                    0x00000000, innerShadowColor, Shader.TileMode.CLAMP));
            canvas.drawRect(b, innerShadowPaint);
        }
        canvas.restoreToCount(save);

        if (strokeWidthPx > 0f && strokeColor != 0) {
            strokePaint.setAlpha(alpha);
            strokePaint.setStrokeWidth(strokeWidthPx);
            strokePaint.setColor(strokeColor);
            canvas.drawPath(path, strokePaint);
        }
    }

    /** 供 View 的 elevation 阴影使用：把玻璃形状转成 outline（胶囊/圆角卡片都是凸路径）。 */
    @Override
    public void getOutline(@NonNull Outline outline) {
        Rect b = getBounds();
        if (b.isEmpty() || shapeModel == null) return;
        rectF.set(b);
        Path outlinePath = new Path();
        ShapeAppearancePathProvider.getInstance().calculatePath(shapeModel, 1f, rectF, outlinePath);
        try {
            outline.setConvexPath(outlinePath);
        } catch (IllegalArgumentException ignored) {
            // 非凸路径不支持 setConvexPath，忽略即可（仅少一层阴影）
        }
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override
    public int getAlpha() {
        return alpha;
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        strokePaint.setColorFilter(colorFilter);
        highlightPaint.setColorFilter(colorFilter);
        innerShadowPaint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    /**
     * API 31+ 真模糊增强：对静态背景层挂 RenderEffect.createBlurEffect。
     * API 29/30 直接跳过（半透明 + 高光 + 细描边 + 柔光斑模拟）。
     * 不在滚动列表 / RecyclerView item 上调用。
     */
    public static void applyBackdropBlur(View backdrop, float radiusDp) {
        if (backdrop == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            float r = radiusDp * backdrop.getResources().getDisplayMetrics().density;
            backdrop.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));
        }
    }

    /** 清除模糊增强（API 31+ 生效，低版本无操作）。 */
    public static void clearBackdropBlur(View backdrop) {
        if (backdrop == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            backdrop.setRenderEffect(null);
        }
    }
}
