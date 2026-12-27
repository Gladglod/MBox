package com.github.tvbox.osc.player.controller;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.util.PlayerHelper;

import org.jetbrains.annotations.NotNull;

import xyz.doikki.videoplayer.player.VideoView;

/**
 * 直播控制器：与点播 VodController 同一套控制层视觉（顶部渐变栏 + 底部渐变控制条 +
 * 中央无底托播放三角），去掉直播不需要的进度条 / 倍速 / 选集 / 弹幕。
 */
public class LiveController extends BaseController {
    protected ProgressBar mLoading;
    private int minFlingDistance = 100;             //最小识别距离
    private int minFlingVelocity = 10;              //最小识别速度

    private View mTopBar;
    private View mBottomBar;
    private View mTopStatus;
    private TextView mTvName;
    private TextView mTvProgram;
    private TextView mTvSysTime;
    private TextView mTvNetSpeed;
    private ImageView mIvPlayPause;
    private ImageView mIvFullscreen;
    private TextView mTvFullscreen;
    private View mBtnScale;
    /** 画面比例竖排玻璃菜单（控制器视图树内浮层，不用 PopupWindow 以免抢焦点/冲掉沉浸） */
    private View mScalePicker;
    private int mCurrentScale = 0;

    private boolean mControlsShown = true;
    private boolean mFullscreenMode = false;
    private boolean mPaused = false;
    private static final long CONTROLS_HIDE_DELAY = 4000L;
    private final Runnable mHideControlsRun = new Runnable() {
        @Override
        public void run() {
            hideControls();
        }
    };

    public LiveController(@NotNull Context context) {
        super(context);
    }

    @Override
    protected int getLayoutId() {
        return R.layout.player_live_control_view;
    }

    @Override
    protected void initView() {
        super.initView();
        mLoading = findViewById(R.id.loading);
        mTopBar = findViewById(R.id.live_top_bar);
        mBottomBar = findViewById(R.id.live_bottom_container);
        mTopStatus = findViewById(R.id.live_top_status);
        mTvName = findViewById(R.id.live_tv_name);
        mTvProgram = findViewById(R.id.live_tv_program);
        mTvSysTime = findViewById(R.id.live_tv_sys_time);
        mTvNetSpeed = findViewById(R.id.live_tv_net_speed);
        mIvPlayPause = findViewById(R.id.live_iv_play_pause);
        mIvFullscreen = findViewById(R.id.live_iv_fullscreen);
        mTvFullscreen = findViewById(R.id.live_tv_fullscreen);
        mBtnScale = findViewById(R.id.live_btn_scale);

        bind(R.id.live_tv_back, new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onBackClick();
            }
        });
        bind(R.id.live_btn_play_pause, new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onPlayPauseClick();
            }
        });
        bind(R.id.live_btn_scale, new OnClickListener() {
            @Override
            public void onClick(View v) {
                showScalePicker();
            }
        });
        bind(R.id.live_btn_epg, new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onEpgClick();
            }
        });
        bind(R.id.live_btn_setting, new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onSettingClick();
            }
        });
        bind(R.id.live_btn_fullscreen, new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onFullscreenClick();
            }
        });
        applyPlayPauseIcon();
    }

    private void bind(int id, OnClickListener l) {
        View v = findViewById(id);
        if (v != null) {
            v.setClickable(true);
            v.setOnClickListener(l);
        }
    }

    public interface LiveControlListener {
        boolean singleTap();

        void longPress();

        /** 双击画面：播放 / 暂停 */
        void doubleTap();

        void playStateChanged(int playState);

        void changeSource(int direction);

        /** 顶部 X：横屏退出全屏，竖屏返回上一页 */
        void onBackClick();

        /** 底部播放 / 暂停 */
        void onPlayPauseClick();

        /** 底部「节目单」 */
        void onEpgClick();

        /** 底部「设置」 */
        void onSettingClick();

        /** 底部「全屏 / 退出全屏」 */
        void onFullscreenClick();

        /** 画面比例选中（0 默认 / 1 16:9 / 2 4:3 / 3 填充 / 4 原始 / 5 裁剪） */
        void onScaleSelected(int index);
    }

    private LiveControlListener listener = null;

    public void setListener(LiveController.LiveControlListener listener) {
        this.listener = listener;
    }

    /** 更新频道名 / 当前节目文案（与点播顶部栏同一套排布） */
    public void setTitle(String name, String program) {
        if (mTvName != null) mTvName.setText(name == null ? "" : name);
        if (mTvProgram != null) mTvProgram.setText(program == null ? "" : program);
    }

    /** 顶部右侧状态区：系统时间 / 网速 */
    public void setStatus(String sysTime, String netSpeed, boolean showNetSpeed) {
        if (mTvSysTime != null) mTvSysTime.setText(sysTime == null ? "" : sysTime);
        if (mTvNetSpeed != null) {
            mTvNetSpeed.setText(netSpeed == null ? "" : netSpeed);
            mTvNetSpeed.setVisibility(showNetSpeed ? VISIBLE : GONE);
        }
        if (mTopStatus != null) {
            boolean show = (mTvSysTime != null && mTvSysTime.getVisibility() == VISIBLE)
                    || showNetSpeed;
            mTopStatus.setVisibility(show ? VISIBLE : GONE);
        }
    }

    /** 同步当前画面比例选中档位（0..5） */
    public void setCurrentScale(int scale) {
        mCurrentScale = Math.max(0, Math.min(5, scale));
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }

    /**
     * 画面比例竖排玻璃菜单：与点播 showScalePicker 同款，浮在比例按钮正上方。
     * 刻意不用 PopupWindow（独立窗口会抢焦点、按自身 systemUi 标志把已隐藏的状态栏重新显示）。
     */
    private void showScalePicker() {
        if (mBtnScale == null) return;
        dismissScalePicker();
        showControls();
        final int pad = dp(5);
        LinearLayout list = new LinearLayout(getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i <= 5; i++) {
            final int index = i;
            TextView tv = new TextView(getContext());
            tv.setText(PlayerHelper.getScaleName(i));
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            tv.setTextColor(i == mCurrentScale ? 0xFFFFFFFF : 0xF2FFFFFF);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setPadding(dp(12), 0, dp(12), 0);
            tv.setBackgroundResource(i == mCurrentScale
                    ? R.drawable.bg_menu_row_selected : R.drawable.bg_menu_row);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(34));
            lp.topMargin = i == 0 ? 0 : dp(3);
            tv.setLayoutParams(lp);
            tv.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismissScalePicker();
                    mCurrentScale = index;
                    showControls();
                    if (listener != null) listener.onScaleSelected(index);
                }
            });
            list.addView(tv);
        }
        ScrollView scroll = new ScrollView(getContext());
        scroll.setBackgroundResource(R.drawable.bg_menu_fan_panel);
        scroll.setPadding(pad, pad, pad, pad);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int panelWidth = Math.max(mBtnScale.getWidth(), dp(88));
        if (panelWidth <= 0) panelWidth = dp(88);
        scroll.measure(View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int contentHeight = scroll.getMeasuredHeight();
        int[] anchorLoc = new int[2];
        mBtnScale.getLocationOnScreen(anchorLoc);
        int[] selfLoc = new int[2];
        getLocationOnScreen(selfLoc);
        int anchorTop = anchorLoc[1] - selfLoc[1];
        int panelHeight = Math.min(contentHeight, getHeight() / 2);
        int top = anchorTop - panelHeight - dp(6);
        if (top < dp(8)) top = dp(8);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(panelWidth, panelHeight);
        params.leftMargin = anchorLoc[0] - selfLoc[0] + mBtnScale.getWidth() - panelWidth;
        if (params.leftMargin < dp(8)) params.leftMargin = dp(8);
        params.topMargin = top;
        mScalePicker = scroll;
        addView(scroll, params);
        // 菜单开着时暂停自动收起，避免选项还没点就被收走
        removeCallbacks(mHideControlsRun);
    }

    private void dismissScalePicker() {
        if (mScalePicker != null) {
            removeView(mScalePicker);
            mScalePicker = null;
        }
    }

    /** 横竖屏切换后同步全屏图标与文案、控制层显隐策略 */
    public void setFullscreenMode(boolean fullscreen) {
        dismissScalePicker();
        mFullscreenMode = fullscreen;
        if (mIvFullscreen != null) {
            mIvFullscreen.setImageResource(fullscreen
                    ? R.drawable.ic_player_exit_fullscreen_line
                    : R.drawable.ic_player_fullscreen_line);
        }
        if (mTvFullscreen != null) {
            mTvFullscreen.setText(fullscreen ? "退出全屏" : "全屏");
        }
        showControls();
    }

    /** 同步底部播放 / 暂停图标（暂停态也由 BaseController 的中央三角呈现） */
    public void setPaused(boolean paused) {
        if (mPaused == paused) return;
        mPaused = paused;
        applyPlayPauseIcon();
    }

    private void applyPlayPauseIcon() {
        if (mIvPlayPause != null) {
            mIvPlayPause.setImageResource(mPaused
                    ? R.drawable.ic_player_play
                    : R.drawable.ic_player_pause);
        }
    }

    public boolean isControlsShown() {
        return mControlsShown;
    }

    public void toggleControls() {
        if (mControlsShown) hideControls();
        else showControls();
    }

    public void showControls() {
        mControlsShown = true;
        removeCallbacks(mHideControlsRun);
        if (mTopBar != null) mTopBar.setVisibility(VISIBLE);
        if (mBottomBar != null) mBottomBar.setVisibility(VISIBLE);
        // 竖屏画面小、操作都靠这两条，常显；横屏全屏 4s 后自动收起
        if (mFullscreenMode) {
            postDelayed(mHideControlsRun, CONTROLS_HIDE_DELAY);
        }
    }

    public void hideControls() {
        mControlsShown = false;
        dismissScalePicker();
        removeCallbacks(mHideControlsRun);
        if (mTopBar != null) mTopBar.setVisibility(GONE);
        if (mBottomBar != null) mBottomBar.setVisibility(GONE);
    }

    @Override
    public boolean onSingleTapConfirmed(MotionEvent e) {
        if (listener != null && listener.singleTap())
            return true;
        toggleControls();
        return super.onSingleTapConfirmed(e);
    }

    @Override
    public boolean onDoubleTap(MotionEvent e) {
        if (listener != null) listener.doubleTap();
        return true;
    }

    @Override
    public void onLongPress(MotionEvent e) {
        if (listener != null) listener.longPress();
        super.onLongPress(e);
    }

    @Override
    protected void onPlayStateChanged(int playState) {
        super.onPlayStateChanged(playState);
        if (playState == VideoView.STATE_PAUSED) {
            setPaused(true);
        } else if (playState == VideoView.STATE_PLAYING
                || playState == VideoView.STATE_PREPARED
                || playState == VideoView.STATE_BUFFERED) {
            setPaused(false);
        }
        if (listener != null) listener.playStateChanged(playState);
    }

    @Override
    public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
        if (listener == null) return false;
        if (e1.getX() - e2.getX() > minFlingDistance && Math.abs(velocityX) > minFlingVelocity) {
            listener.changeSource(-1);          //左滑
        } else if (e2.getX() - e1.getX() > minFlingDistance && Math.abs(velocityX) > minFlingVelocity) {
            listener.changeSource(1);           //右滑
        } else if (e1.getY() - e2.getY() > minFlingDistance && Math.abs(velocityY) > minFlingVelocity) {
        } else if (e2.getY() - e1.getY() > minFlingDistance && Math.abs(velocityY) > minFlingVelocity) {
        }
        return false;
    }
}
