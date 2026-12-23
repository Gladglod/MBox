package com.github.tvbox.osc.util;

import android.content.Context;
import android.graphics.RectF;

import com.github.tvbox.osc.R;
import com.google.android.material.shape.CornerFamily;
import com.google.android.material.shape.CornerSize;
import com.google.android.material.shape.ShapeAppearanceModel;

/**
 * S1b 形状 token：基于 Material 1.12.0 的 {@link ShapeAppearanceModel} 统一产出形状。
 *
 * <p>所有圆角尺寸来自 {@code res/values/shape_tokens.xml}，页面不直接硬编码 dp；
 * 卡片用四角对称的大圆角（Expressive 非对称圆角经反馈已改为对称）。</p>
 */
public final class ShapeTokens {

    /**
     * 胶囊圆角：按视图短边的一半动态计算。
     * 不能用固定的大半径（如 999dp）——ShapeAppearancePathProvider 不做钳制，
     * 半径超过短边一半时路径会退化成直角矩形（底部导航胶囊变矩形就是这个原因）。
     */
    private static final CornerSize HALF_MIN_SIDE = new CornerSize() {
        @Override
        public float getCornerSize(RectF bounds) {
            if (bounds == null) return 0f;
            return Math.min(bounds.width(), bounds.height()) / 2f;
        }
    };

    private ShapeTokens() {
    }

    /** 卡片：Expressive 非对称圆角（TL/BR 大，TR/BL 小）。 */
    /** 卡片：四角对称的统一大圆角（用户反馈：非对称圆角看着不协调，改为四角一致）。 */
    public static ShapeAppearanceModel card(Context context) {
        float large = dim(context, R.dimen.shape_expressive_large);
        return ShapeAppearanceModel.builder()
                .setAllCorners(CornerFamily.ROUNDED, large)
                .build();
    }

    /** 面板：四角统一 xl 圆角。 */
    public static ShapeAppearanceModel panel(Context context) {
        float r = dim(context, R.dimen.shape_radius_xl);
        return ShapeAppearanceModel.builder()
                .setAllCorners(CornerFamily.ROUNDED, r)
                .build();
    }

    /** 胶囊 / 导航条 / 按钮：全圆角（半径 = 短边一半，随视图高度自适应）。 */
    public static ShapeAppearanceModel pill(Context context) {
        return ShapeAppearanceModel.builder()
                .setAllCornerSizes(HALF_MIN_SIDE)
                .build();
    }

    /** 小胶囊 / chip：sm 圆角。 */
    public static ShapeAppearanceModel chip(Context context) {
        float r = dim(context, R.dimen.shape_radius_sm);
        return ShapeAppearanceModel.builder()
                .setAllCorners(CornerFamily.ROUNDED, r)
                .build();
    }

    private static float dim(Context context, int resId) {
        return context.getResources().getDimension(resId);
    }
}
