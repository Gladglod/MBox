package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.github.tvbox.osc.R;

/**
 * S1c 骨架屏占位块：布局里写 {@code app:skeletonRadius="..."}，
 * 背景由 {@link SkeletonDrawable} 统一绘制（玻璃底 + 扫光），日/夜自动适配。
 */
public class SkeletonView extends View {

    private SkeletonDrawable skeleton;

    public SkeletonView(@NonNull Context context) {
        this(context, null);
    }

    public SkeletonView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SkeletonView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float radius = 8f * context.getResources().getDisplayMetrics().density;
        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.SkeletonView);
            try {
                radius = a.getDimension(R.styleable.SkeletonView_skeletonRadius, radius);
            } finally {
                a.recycle();
            }
        }
        skeleton = new SkeletonDrawable(context, radius);
        setBackground(skeleton);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (skeleton != null && getVisibility() == VISIBLE) skeleton.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (skeleton != null) skeleton.stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (skeleton == null) return;
        if (visibility == VISIBLE) skeleton.start();
        else skeleton.stop();
    }
}
