package com.github.tvbox.osc.ui.dialog;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.base.BaseActivity;
import com.github.tvbox.osc.util.ThemeUtil;

import xyz.doikki.videoplayer.util.CutoutUtil;

public class BaseDialog extends Dialog {
    public BaseDialog(@NonNull Context context) {
        super(context, R.style.CustomDialogStyle);
        // S1b：弹窗使用独立的 CustomDialogStyle 主题，需单独 overlay 用户选择的主题色
        ThemeUtil.applyAccentOverlay(getContext().getTheme());
    }

    public BaseDialog(Context context, int customDialogStyle) {
        super(context, customDialogStyle);
        ThemeUtil.applyAccentOverlay(getContext().getTheme());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CutoutUtil.adaptCutoutAboveAndroidP(this, true);//设置刘海
        Window window = getWindow();
        if (window != null) {
            // Dialog window 与 Activity window 是两套：P0 只作用于 Activity，这里单独声明边到边
            WindowCompat.setDecorFitsSystemWindows(window, false);
            applyBarColors(window);
        }
    }

    /** 背景始终透明；观感回退开关打开时按 P0 口径回退为不透明 ui_bg */
    private void applyBarColors(Window window) {
        if (window == null) return;
        if (ThemeUtil.isEdgeToEdgeVisualFallback()) {
            int barColor = getContext().getResources().getColor(R.color.ui_bg);
            window.setStatusBarColor(barColor);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                window.setNavigationBarColor(barColor);
            }
        } else {
            window.setStatusBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                window.setNavigationBarColor(Color.TRANSPARENT);
            }
        }
    }

    private int dp(int value) {
        return Math.round(value * getContext().getResources().getDisplayMetrics().density);
    }

    /**
     * Dialog content root 的 insets 分发（P5a 试点由子类在 setContentView 后调用）。
     *
     * <p>left/right 取 max(systemBars, displayCutout) 做横屏刘海避让；top/bottom 默认取
     * systemBars（top 再与 cutout.top 取 max），输入类 bottom 再与 ime 取 max；
     * 观感回退开关打开时 top/bottom 用 24dp 兜底，与 P0 口径一致。
     * 与 applyInsets / 其他 listener 是替换关系，同一个 View 只挂一条。</p>
     */
    protected void applyDialogInsetsToContentRoot(boolean applyIme) {
        applyDialogInsetsToContentRoot(applyIme, SIDE_ALL);
    }

    /** P5b2：贴边面板直接把方向化 insets 挂到 Dialog content root，无需额外布局容器 */
    protected void applyDialogInsetsToContentRoot(boolean applyIme, int sides) {
        View content = findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) content;
        if (group.getChildCount() == 0) return;
        applyDialogInsetsToView(group.getChildAt(0), applyIme, sides);
    }

    /** P5b2：贴边面板只按需要的方向消费 insets，避免整圈 padding 把面板推离边缘 */
    public static final int SIDE_LEFT = 1;
    public static final int SIDE_TOP = 1 << 1;
    public static final int SIDE_RIGHT = 1 << 2;
    public static final int SIDE_BOTTOM = 1 << 3;
    public static final int SIDE_ALL = SIDE_LEFT | SIDE_TOP | SIDE_RIGHT | SIDE_BOTTOM;

    /**
     * P5b1：insets 挂到指定内部 content 容器（根布局铺满 scrim，容器承接 insets）。
     * 与 applyDialogInsetsToContentRoot 同一条实现，只是目标 View 由子类指定。
     */
    protected void applyDialogInsetsToView(View root, boolean applyIme) {
        applyDialogInsetsToView(root, applyIme, SIDE_ALL);
    }

    /**
     * P5b2：方向化版本。sides 由 SIDE_* 组合，未选中的方向保持 base padding 不变；
     * 观感回退开关打开时，只有选中的 top/bottom 才用 24dp 兜底。
     */
    protected void applyDialogInsetsToView(View root, boolean applyIme, int sides) {
        if (root == null) return;
        if (applyIme) {
            // floating Dialog 上 adjustResize 不可靠；关掉 window resize，只由显式 insets 驱动 padding
            Window window = getWindow();
            if (window != null) {
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
                window.getDecorView().requestApplyInsets();
            }
        }
        final int baseLeft = root.getPaddingLeft();
        final int baseTop = root.getPaddingTop();
        final int baseRight = root.getPaddingRight();
        final int baseBottom = root.getPaddingBottom();
        final boolean fallback = ThemeUtil.isEdgeToEdgeVisualFallback();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
            int left = (sides & SIDE_LEFT) != 0 ? Math.max(bars.left, cutout.left) : 0;
            int right = (sides & SIDE_RIGHT) != 0 ? Math.max(bars.right, cutout.right) : 0;
            int top = 0;
            int bottom = 0;
            if ((sides & SIDE_TOP) != 0) {
                top = fallback ? dp(24) : Math.max(bars.top, cutout.top);
            }
            if ((sides & SIDE_BOTTOM) != 0) {
                bottom = fallback ? dp(24) : Math.max(bars.bottom, cutout.bottom);
                if (applyIme) {
                    bottom = Math.max(bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
                }
            }
            v.setPadding(baseLeft + left, baseTop + top, baseRight + right, baseBottom + bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    /* ==================== 玻璃按钮通用动效（与播放页/各页面同一套） ==================== */

    /**
     * 玻璃按钮统一按压效果：按下缩至 0.86（90ms）、松开平滑回弹 1.0（180ms 减速曲线）。
     * 只动观感不改点击逻辑，各功能对话框的按钮统一挂这一套。
     */
    protected void bindGlassPressEffect(final View view) {
        if (view == null) return;
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.animate().cancel();
                        v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(90).start();
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().cancel();
                        v.animate().scaleX(1f).scaleY(1f).setDuration(180)
                                .setInterpolator(new DecelerateInterpolator()).start();
                        break;
                }
                return false;
            }
        });
    }

    private long mLastGlassClickAt = 0L;
    private int mLastGlassClickId = 0;

    /** @return true 放行本次点击；false 拦截（同一按钮 0.45s 内的连点） */
    protected boolean allowGlassClick(View v) {
        if (v == null) return false;
        long now = SystemClock.uptimeMillis();
        int id = v.getId();
        if (id == mLastGlassClickId && now - mLastGlassClickAt < 450) {
            return false;
        }
        mLastGlassClickAt = now;
        mLastGlassClickId = id;
        return true;
    }

    private boolean overlayFocusHeld = false;

    private void beginOverlayFocusForHost() {
        if (overlayFocusHeld) return;
        Activity host = hostActivity();
        if (host == null) return;
        BaseActivity.beginOverlayFocus(host);
        overlayFocusHeld = true;
    }

    private void endOverlayFocusForHost() {
        if (!overlayFocusHeld) return;
        overlayFocusHeld = false;
        BaseActivity.endOverlayFocus(hostActivity());
    }

    @Override
    public void show() {
        if (isContextInvalid()) {
            return;
        }
        Window window = getWindow();
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false);
            applyBarColors(window);
            // 样式里的 windowFullscreen 会把非沉浸宿主的系统栏也藏掉；显隐统一交给 Controller
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            window.getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    // 异常销毁（未走 onStop）也释放 overlay 抑制
                    endOverlayFocusForHost();
                }
            });
        }
        // 弹框持有焦点期间，宿主侧 applySystemBars 一律不碰显隐/appearance
        beginOverlayFocusForHost();
        // 保留防第一帧闪白的起手技巧；这是 WindowManager flag，不是 SYSTEM_UI_FLAG
        if (window != null) {
            window.setFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        }
        try {
            super.show();
        } catch (Throwable th) {
            endOverlayFocusForHost();
            throw th;
        }
        // 第一次：仍处于 NOT_FOCUSABLE 时先尝试 hide，压住首帧闪白
        applyHostImmersiveState();
        // 先清掉 NOT_FOCUSABLE 让弹窗真正拿到焦点，再对弹窗自己的 window hide 一次
        if (window != null) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        }
        applyHostImmersiveState();
    }

    @Override
    protected void onStop() {
        endOverlayFocusForHost();
        super.onStop();
    }

    private boolean isContextInvalid() {
        Context context = getContext();
        if (!(context instanceof Activity)) {
            return false;
        }
        Activity activity = (Activity) context;
        return activity.isFinishing()
                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && activity.isDestroyed());
    }

    /** 找到弹窗的宿主 Activity（context 可能是 ContextWrapper 包了一层） */
    private Activity hostActivity() {
        Context base = getContext();
        while (base instanceof android.content.ContextWrapper) {
            if (base instanceof Activity) {
                return (Activity) base;
            }
            base = ((android.content.ContextWrapper) base).getBaseContext();
        }
        return base instanceof Activity ? (Activity) base : null;
    }

    /**
     * 系统栏可见性唯一真相源：宿主 Activity 的沉浸状态。
     *
     * <p>背景透明/回退由 applyBarColors 独立负责，不在这里根据宿主 flag 改颜色；
     * 不再读宿主 decor 的 SYSTEM_UI_FLAG_*（4a 后 API 30+ 可能为空）。
     * attach 后再 post 一次，兼容窗口刚 attach 时 Controller 尚未就绪的情况。</p>
     */
    private void applyHostImmersiveState() {
        try {
            final Window mine = getWindow();
            if (mine == null) return;
            final View decor = mine.getDecorView();
            final Activity host = hostActivity();
            final Context ctx = getContext();
            final boolean immersive = BaseActivity.isImmersive(host);
            // API 29 显式传 dialog window，避免 ViewCompat 沿 context 误绑宿主 Activity window
            BaseActivity.applyImmersiveToWindow(mine, decor, ctx, immersive);
            decor.requestApplyInsets();
            decor.post(new Runnable() {
                @Override
                public void run() {
                    if (!isShowing()) return;
                    BaseActivity.applyImmersiveToWindow(mine, decor, ctx, BaseActivity.isImmersive(host));
                    decor.requestApplyInsets();
                }
            });
        } catch (Throwable ignore) {
        }
    }
}
