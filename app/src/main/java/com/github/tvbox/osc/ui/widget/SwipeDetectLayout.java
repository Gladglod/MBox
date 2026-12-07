package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

/**
 * 只观察手势、不消费事件的容器。
 *
 * <p>正在播放页用它做「上滑下一首 / 下滑上一首」：</p>
 * 在 dispatchTouchEvent 里先喂给 GestureDetector，再原样交给子 View，
 * 所以按钮点击、进度条拖动都照常工作，不会因为加了手势而失灵。
 */
public class SwipeDetectLayout extends FrameLayout {
    public interface OnSwipeListener {
        /** direction < 0 向上滑（下一首），> 0 向下滑（上一首） */
        void onVerticalSwipe(int direction);
    }

    private GestureDetector detector;
    private OnSwipeListener listener;
    private final int threshold;

    public SwipeDetectLayout(Context context) {
        this(context, null);
    }

    public SwipeDetectLayout(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public SwipeDetectLayout(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        threshold = Math.round(48 * getResources().getDisplayMetrics().density);
        detector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null) return false;
                float dy = e2.getY() - e1.getY();
                float dx = e2.getX() - e1.getX();
                if (Math.abs(dy) < threshold || Math.abs(dy) <= Math.abs(dx)) return false;
                if (listener != null) listener.onVerticalSwipe(dy < 0 ? -1 : 1);
                return true;
            }
        });
    }

    public void setOnSwipeListener(OnSwipeListener listener) {
        this.listener = listener;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (detector != null) detector.onTouchEvent(ev);
        return super.dispatchTouchEvent(ev);
    }
}
