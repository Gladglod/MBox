package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Scroller;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.tvbox.osc.R;

/**
 * 侧滑菜单 RecyclerView（按 CSDN「Android RecyclerView —— 实现侧滑菜单」的思路实现）。
 *
 * <p>item 根布局必须是横向 {@link LinearLayout}，两个子 View：
 * 第一个是内容层，第二个是菜单层；菜单宽度即第二个子 View 的宽度。
 * 通过 itemView.scrollX 跟手露出菜单，松手用 Scroller 平滑吸附。</p>
 */
public class SlideMenuRecyclerView extends RecyclerView {

    private static final int MINIMUM_VELOCITY = 500;
    private static final int SETTLE_DURATION = 240;

    /** 过阈值松手删除的回调 */
    public interface OnSwipeDeleteListener {
        void onSwipeDelete(int adapterPosition);
    }

    private ViewGroup moveView;
    private ViewGroup lastView;
    private int menuWidth = -1;
    private VelocityTracker velocity;
    private int firstX, firstY, lastX;
    private int touchSlop;
    private Scroller scroller;
    private boolean moving;
    private boolean hapticFired;
    private boolean swipeEnabled = true;
    private OnSwipeDeleteListener deleteListener;

    public SlideMenuRecyclerView(@NonNull Context context) {
        super(context);
        init();
    }

    public SlideMenuRecyclerView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SlideMenuRecyclerView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        scroller = new Scroller(getContext());
    }

    public void setOnSwipeDeleteListener(OnSwipeDeleteListener listener) {
        this.deleteListener = listener;
    }

    /** 编辑模式下禁用侧滑，交给多选点击 */
    public void setSwipeEnabled(boolean enabled) {
        this.swipeEnabled = enabled;
        if (!enabled) closeMenuNow();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        int x = (int) e.getX();
        int y = (int) e.getY();
        addVelocityEvent(e);
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (!scroller.isFinished()) scroller.abortAnimation();
                firstX = x;
                firstY = y;
                lastX = x;
                moveView = findChildViewUnder(x, y) instanceof ViewGroup
                        ? (ViewGroup) findChildViewUnder(x, y) : null;
                // 互斥：点到别的条目时收起上一个已打开的菜单
                if (lastView != null && lastView != moveView && lastView.getScrollX() != 0) {
                    closeMenuNow();
                }
                menuWidth = -1;
                if (moveView != null && moveView.getChildCount() == 2) {
                    menuWidth = moveView.getChildAt(1).getWidth();
                }
                hapticFired = false;
                break;
            case MotionEvent.ACTION_MOVE:
                velocity.computeCurrentVelocity(1000);
                int vx = (int) Math.abs(velocity.getXVelocity());
                int vy = (int) Math.abs(velocity.getYVelocity());
                int moveX = Math.abs(x - firstX);
                int moveY = Math.abs(y - firstY);
                boolean horizontal = (vx >= MINIMUM_VELOCITY && vx > vy
                        || moveX > moveY && moveX > touchSlop)
                        && menuWidth > 0 && swipeEnabled && getScrollState() == SCROLL_STATE_IDLE;
                if (horizontal) {
                    moving = true;
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                releaseVelocity();
                // 竖直滑动 / 普通点击时收起菜单
                closeMenuNow();
                break;
            default:
                break;
        }
        return super.onInterceptTouchEvent(e);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int x = (int) e.getX();
        int y = (int) e.getY();
        addVelocityEvent(e);
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                break;
            case MotionEvent.ACTION_MOVE:
                if (moving && moveView != null && menuWidth > 0) {
                    int dx = lastX - x;
                    int next = moveView.getScrollX() + dx;
                    // 跟手钳制在 [0, menuWidth]
                    next = Math.max(0, Math.min(menuWidth, next));
                    moveView.scrollTo(next, 0);
                    updateVisual(moveView, (float) next / menuWidth);
                    lastX = x;
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (moving && moveView != null) {
                    if (!scroller.isFinished()) {
                        scroller.abortAnimation();
                    }
                    lastView = moveView;
                    velocity.computeCurrentVelocity(1000);
                    int scrollX = lastView.getScrollX();
                    boolean commit = velocity.getXVelocity() <= -MINIMUM_VELOCITY
                            || (velocity.getXVelocity() < MINIMUM_VELOCITY
                            && scrollX > menuWidth / 2f);
                    if (commit) {
                        int position = getChildAdapterPosition(lastView);
                        if (position != NO_POSITION && deleteListener != null) {
                            // 过阈值松手：振动后直接删除，不做吸附停留
                            deleteListener.onSwipeDelete(position);
                        }
                        smoothScrollTo(lastView, 0);
                    } else {
                        smoothScrollTo(lastView, 0);
                    }
                    moving = false;
                    moveView = null;
                    releaseVelocity();
                    return true;
                }
                break;
            default:
                break;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset() && lastView != null) {
            if (isInWindow(lastView)) {
                lastView.scrollTo(scroller.getCurrX(), 0);
                if (menuWidth > 0) updateVisual(lastView, (float) scroller.getCurrX() / menuWidth);
                postInvalidate();
            } else {
                scroller.abortAnimation();
                lastView.scrollTo(0, 0);
            }
        }
    }

    /** 平滑收回原位 */
    private void smoothScrollTo(ViewGroup view, int targetX) {
        int startX = view.getScrollX();
        scroller.startScroll(startX, 0, targetX - startX, 0, SETTLE_DURATION);
        updateVisual(view, 0f);
        invalidate();
    }

    /** 立刻收起当前展开的菜单 */
    private void closeMenuNow() {
        if (lastView != null && lastView.getScrollX() != 0) {
            lastView.scrollTo(0, 0);
            updateVisual(lastView, 0f);
        }
        moving = false;
        moveView = null;
    }

    /**
     * Telegram 式视觉反馈：<50% 浅红按钮 + 提示；≥50% 饱和红 + 垃圾桶 + 一次振动
     */
    private void updateVisual(ViewGroup view, float progress) {
        boolean active = progress >= 0.5f;
        Button delete = view.findViewById(R.id.btnDelete);
        if (delete != null) {
            delete.setBackgroundResource(active
                    ? R.drawable.bg_swipe_delete_active
                    : R.drawable.bg_swipe_delete_inactive);
            delete.setCompoundDrawablesWithIntrinsicBounds(
                    active ? R.drawable.ic_delete_white : 0, 0, 0, 0);
            delete.setTextColor(getResources().getColor(active
                    ? android.R.color.white : R.color.ui_danger));
        }
        TextView hint = view.findViewById(R.id.tvSwipeHint);
        if (hint != null) {
            hint.setVisibility(progress > 0.05f && !active ? VISIBLE : GONE);
        }
        if (active && !hapticFired) {
            performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM);
            hapticFired = true;
        }
    }

    private void addVelocityEvent(MotionEvent event) {
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(event);
    }

    private void releaseVelocity() {
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
    }

    private boolean isInWindow(View view) {
        if (getLayoutManager() instanceof LinearLayoutManager) {
            LinearLayoutManager manager = (LinearLayoutManager) getLayoutManager();
            int position = manager.getPosition(view);
            return position >= manager.findFirstVisibleItemPosition()
                    && position <= manager.findLastVisibleItemPosition();
        }
        return true;
    }
}
