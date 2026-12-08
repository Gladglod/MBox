package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;

/**
 * 会「吸附」的横向滚动容器。
 *
 * <p>普通的 {@link HorizontalScrollView} 里所有卡片共用一条连续的滚动轴，
 * 松手后可能停在两张卡中间，看起来就像几张卡共用一个滚动进度。
 * 这个类在滚动停止后把位置对齐到最近一张卡片的左边界，每张卡各自算一个落点。</p>
 *
 * <p>只对卡片数量固定、单卡宽度较大的行开启（首页第一行推荐卡）；
 * 歌单那种几十个卡片的行保持自由滚动更顺手。</p>
 */
public class SnapHorizontalScrollView extends HorizontalScrollView {

    /** 滚动停止多久后开始吸附 */
    private static final long SNAP_DELAY_MS = 140;

    private boolean snapEnabled = true;
    /** 吸附动画进行中，避免自己触发的滚动又去调度吸附 */
    private boolean snapping;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable snapRunnable = new Runnable() {
        @Override
        public void run() {
            snapToNearest();
        }
    };

    public SnapHorizontalScrollView(Context context) {
        this(context, null);
    }

    public SnapHorizontalScrollView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SnapHorizontalScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setHorizontalScrollBarEnabled(false);
    }

    public void setSnapEnabled(boolean enabled) {
        snapEnabled = enabled;
        if (!enabled) handler.removeCallbacks(snapRunnable);
    }

    @Override
    protected void onScrollChanged(int l, int t, int oldl, int oldt) {
        super.onScrollChanged(l, t, oldl, oldt);
        if (!snapEnabled || snapping) return;
        handler.removeCallbacks(snapRunnable);
        handler.postDelayed(snapRunnable, SNAP_DELAY_MS);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        boolean handled = super.onTouchEvent(ev);
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            scheduleSnap();
        }
        return handled;
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(snapRunnable);
        super.onDetachedFromWindow();
    }

    private void scheduleSnap() {
        if (!snapEnabled) return;
        handler.removeCallbacks(snapRunnable);
        handler.postDelayed(snapRunnable, SNAP_DELAY_MS);
    }

    /** 对齐到最近一张卡片的左边界 */
    private void snapToNearest() {
        if (!snapEnabled) return;
        View container = getChildAt(0);
        if (!(container instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) container;
        int count = group.getChildCount();
        if (count == 0) return;
        // 内容没超出一屏就没什么可吸附的，直接回原位
        int maxScroll = Math.max(0, group.getWidth() - (getWidth() - getPaddingLeft()
                - getPaddingRight()));
        if (maxScroll <= 0) {
            if (getScrollX() != 0) smoothScrollTo(0, 0);
            return;
        }

        int current = getScrollX();
        int padding = getPaddingLeft();
        int target = current;
        int bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() == View.GONE) continue;
            // 卡片左边缘相对内容起点的位置，减去左侧 padding 才是它作为落点时的 scrollX
            int stop = Math.min(maxScroll, child.getLeft() - padding);
            int distance = Math.abs(stop - current);
            if (distance < bestDistance) {
                bestDistance = distance;
                target = stop;
            }
        }
        if (bestDistance <= 1) return;
        snapping = true;
        smoothScrollTo(Math.max(0, target), 0);
        // 动画结束后放开，期间 onScrollChanged 不再调度新的吸附
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                snapping = false;
            }
        }, 420);
    }
}
