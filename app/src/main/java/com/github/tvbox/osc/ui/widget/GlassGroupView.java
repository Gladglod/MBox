package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;

import androidx.annotation.Nullable;

import com.github.tvbox.osc.util.ShapeTokens;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.google.android.material.shape.ShapeAppearancePathProvider;

/**
 * 「我的」页分组容器 —— 玻璃材质的设置卡片（S1b 试点）。
 *
 * <p>实现已切换到通用 {@link GlassSurface}：半透明填充 + 顶部高光 + 1dp 细描边 + 可选内阴影，
 * 形状来自 {@link ShapeTokens} 的四角对称大圆角。类名与公开 API 保持不变，调用方不改。</p>
 */
public class GlassGroupView extends android.widget.LinearLayout {

    private final ShapeAppearanceModel shapeModel;
    private final Path outlinePath = new Path();
    private final RectF outlineRect = new RectF();

    private final ViewOutlineProvider outlineProvider = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            int w = view.getWidth();
            int h = view.getHeight();
            if (w <= 0 || h <= 0) return;
            outlineRect.set(0, 0, w, h);
            outlinePath.reset();
            ShapeAppearancePathProvider.getInstance()
                    .calculatePath(shapeModel, 1f, outlineRect, outlinePath);
            outline.setConvexPath(outlinePath);
        }
    };

    public GlassGroupView(Context context) {
        this(context, null);
    }

    public GlassGroupView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassGroupView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        shapeModel = ShapeTokens.card(context);
        setOrientation(VERTICAL);
        setBackground(GlassSurface.card(context));
        setOutlineProvider(outlineProvider);
        setClipToOutline(true); // 展开动画伸缩时，超出部分裁掉
        setClipChildren(true);
    }
}
