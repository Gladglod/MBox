package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.SeekBar;

import androidx.annotation.Nullable;

/**
 * 卡片式上下滑容器：正在播放页整页当一张卡，跟着手指上下走。
 *
 * <p>和之前那个只看手势的 {@link SwipeDetectLayout} 不同，这里是真的把内容
 * 跟着手指平移（阻力 0.85），松手时：</p>
 * <ul>
 *   <li>位移超过阈值（屏高的 15%，最少 72dp）或甩得够快 → 卡片滑出屏幕，
 *       回调切歌，切完从反方向滑回来，像换了一张卡；</li>
 *   <li>没到阈值 → 弹回原位，不切歌。</li>
 * </ul>
 *
 * <p>会主动避开两种手势：按在进度条上的（横向拖进度）和横向位移大于纵向的
 * （留给横向控件）。歌词展开时由外面调 {@link #setSwipeEnabled(boolean)} 关掉，
 * 让歌词自己的 ScrollView 拿垂直滚动。</p>
 */
public class SwipeCardLayout extends FrameLayout {

    public interface OnCardSwipeListener {
        /**
         * 卡片已经滑出屏幕，这里做真正的切歌（同步更新界面文字）。
         *
         * @param direction 小于 0 是上滑（下一首），大于 0 是下滑（上一首）
         * @return true 表示已经换歌，卡片从反方向滑进来；false 表示没换成，原路弹回
         */
        boolean onCardSwiped(int direction);
    }

    /** 拖动方向刚确定时回调：上层可提前把底层背景换成相邻那首 */
    public interface OnSwipeStartListener {
        /** direction 小于 0 是上滑（露出下一首），大于 0 是下滑（露出上一首） */
        void onSwipeStart(int direction);
    }

    private static final long COMMIT_DURATION_MS = 200;
    private static final long SETTLE_DURATION_MS = 220;
    /** 拖动时内容跟手的比例，小于 1 才有「拽着走」的手感 */
    private static final float DRAG_RATIO = 0.85f;
    /** 甩动速度超过这个值也算切歌（dp/s 换算前是 px/s） */
    private static final int MIN_FLING_VELOCITY = 900;

    private final int touchSlop;
    private final int minCommitDistance;

    private OnCardSwipeListener listener;
    private OnSwipeStartListener swipeStartListener;
    private boolean swipeEnabled = true;
    /** 本次手势落在进度条上，整段都不参与切歌 */
    private boolean skipGesture;
    private boolean dragging;
    private boolean settling;

    private float downX;
    private float downY;
    private VelocityTracker velocityTracker;

    public SwipeCardLayout(Context context) {
        this(context, null);
    }

    public SwipeCardLayout(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SwipeCardLayout(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        ViewConfiguration configuration = ViewConfiguration.get(context);
        touchSlop = configuration.getScaledTouchSlop();
        minCommitDistance = Math.round(72 * getResources().getDisplayMetrics().density);
    }

    public void setOnCardSwipeListener(OnCardSwipeListener listener) {
        this.listener = listener;
    }

    public void setOnSwipeStartListener(OnSwipeStartListener listener) {
        this.swipeStartListener = listener;
    }

    public void setSwipeEnabled(boolean enabled) {
        swipeEnabled = enabled;
        if (!enabled) {
            dragging = false;
            resetCard();
        }
    }

    /** 卡片回到原位（换页、切歌失败时用） */
    public void resetCard() {
        View card = getChildAt(0);
        if (card == null) return;
        card.animate().cancel();
        card.setTranslationY(0f);
        card.setAlpha(1f);
        settling = false;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        velocityTracker.addMovement(ev);
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            skipGesture = !swipeEnabled || settling || isHorizontalControl(ev.getX(), ev.getY());
            dragging = false;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (!swipeEnabled || skipGesture || settling) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                dragging = false;
                return false;
            case MotionEvent.ACTION_MOVE:
                if (dragging) return true;
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                // 横向优先：进度条、横向列表都该自己处理
                if (Math.abs(dy) <= touchSlop || Math.abs(dy) <= Math.abs(dx) * 1.2f) {
                    return false;
                }
                dragging = true;
                if (swipeStartListener != null) {
                    swipeStartListener.onSwipeStart(dy < 0 ? -1 : 1);
                }
                return true;
            default:
                return false;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!swipeEnabled || skipGesture) return super.onTouchEvent(ev);
        View card = getChildAt(0);
        if (card == null || getHeight() <= 0) return super.onTouchEvent(ev);

        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                float dy = (ev.getY() - downY) * DRAG_RATIO;
                card.setTranslationY(dy);
                card.setAlpha(1f - Math.min(0.55f, Math.abs(dy) / getHeight() * 0.8f));
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                float dy = card.getTranslationY();
                float velocity = readVelocityY();
                float commitDistance = Math.max(minCommitDistance, getHeight() * 0.15f);
                boolean farEnough = Math.abs(dy) > commitDistance;
                boolean fastEnough = Math.abs(velocity) > MIN_FLING_VELOCITY
                        && Math.abs(dy) > touchSlop * 2;
                boolean up = dy < 0;
                if (farEnough || fastEnough) {
                    commit(up ? -1 : 1);
                } else {
                    settleBack();
                }
                recycleVelocity();
                return true;
            }
            default:
                return true;
        }
    }

    /** 卡片滑出去 → 切歌 → 从另一头滑回来 */
    private void commit(final int direction) {
        View card = getChildAt(0);
        if (card == null || settling) return;
        settling = true;
        final int height = Math.max(getHeight(), 1);
        card.animate()
                .translationY(direction < 0 ? -height : height)
                .alpha(0f)
                .setDuration(COMMIT_DURATION_MS)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        boolean switched = listener != null && listener.onCardSwiped(direction);
                        // 换成了就推进新卡片；没换成（队列只有一首）就原路滑回来
                        settleFrom(switched ? (direction < 0 ? 1 : -1) : (direction < 0 ? -1 : 1));
                    }
                });
    }

    /** 从 sign 那一侧滑回原位：sign > 0 表示从下方进来 */
    private void settleFrom(int sign) {
        View card = getChildAt(0);
        if (card == null) return;
        int height = Math.max(getHeight(), 1);
        // 这里是滑出动画的 endAction 里，动画已经结束，不用再 cancel
        card.setTranslationY(sign * height * 0.9f);
        card.setAlpha(0.15f);
        settling = true;
        card.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(SETTLE_DURATION_MS)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        settling = false;
                    }
                });
    }

    private void settleBack() {
        View card = getChildAt(0);
        if (card == null) return;
        settling = true;
        card.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(SETTLE_DURATION_MS)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        settling = false;
                    }
                });
    }

    private float readVelocityY() {
        if (velocityTracker == null) return 0f;
        velocityTracker.computeCurrentVelocity(1000);
        return velocityTracker.getYVelocity();
    }

    private void recycleVelocity() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    /**
     * 按下去的那个点是不是落在进度条这类横向控件上。
     * 是的话整段手势都不接管，不然拖进度会变成切歌。
     */
    private boolean isHorizontalControl(float x, float y) {
        View card = getChildAt(0);
        if (card == null) return false;
        View hit = hitTest(card, x - card.getTranslationX(), y - card.getTranslationY());
        while (hit != null) {
            if (hit instanceof SeekBar) return true;
            if (!(hit.getParent() instanceof View) || hit == this) break;
            hit = (View) hit.getParent();
        }
        return false;
    }

    private View hitTest(View view, float x, float y) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (!(view instanceof ViewGroup)) return view;
        ViewGroup group = (ViewGroup) view;
        for (int i = group.getChildCount() - 1; i >= 0; i--) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            float cx = x + group.getScrollX() - child.getLeft() - child.getTranslationX();
            float cy = y + group.getScrollY() - child.getTop() - child.getTranslationY();
            if (cx >= 0 && cx < child.getWidth() && cy >= 0 && cy < child.getHeight()) {
                View inner = hitTest(child, cx, cy);
                return inner == null ? child : inner;
            }
        }
        return view;
    }

    @Override
    protected void onDetachedFromWindow() {
        recycleVelocity();
        super.onDetachedFromWindow();
    }
}
