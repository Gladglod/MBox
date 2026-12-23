package com.github.tvbox.osc.base;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.AssetManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.PermissionChecker;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.callback.EmptyCallback;
import com.github.tvbox.osc.callback.LoadingCallback;
import com.github.tvbox.osc.util.AppManager;
import com.kingja.loadsir.callback.Callback;
import com.kingja.loadsir.core.LoadService;
import com.kingja.loadsir.core.LoadSir;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Map;
import java.util.WeakHashMap;

import me.jessyan.autosize.AutoSizeConfig;
import me.jessyan.autosize.AutoSizeCompat;
import me.jessyan.autosize.internal.CustomAdapt;
import xyz.doikki.videoplayer.util.CutoutUtil;

/**
 * @author pj567
 * @date :2020/12/17
 * @description:
 */
public abstract class BaseActivity extends AppCompatActivity implements CustomAdapt {
    protected Context mContext;
    private LoadService mLoadService;

    private static float screenRatio = -100.0f;
    private final Runnable refreshAutoSizeRunnable = new Runnable() {
        @Override
        public void run() {
            if (shouldRefreshAutoSize()) {
                refreshAutoSize();
            }
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        try {
            if (screenRatio < 0) {
                DisplayMetrics dm = new DisplayMetrics();
                getWindowManager().getDefaultDisplay().getMetrics(dm);
                updateScreenRatio(dm);
            }
        } catch (Throwable th) {
            th.printStackTrace();
        }
        super.onCreate(savedInstanceState);
        updateBaseSizeInDp();
        setContentView(getLayoutResID());
        mContext = this;
        com.github.tvbox.osc.util.ThemeUtil.applySystemBars(this);
        CutoutUtil.adaptCutoutAboveAndroidP(mContext, true);//设置刘海
        AppManager.getInstance().addActivity(this);
        // P6：targetSdk 36 + Manifest enableOnBackInvokedCallback=true 后，系统不再调用
        // Activity.onBackPressed()，必须单点注册平台回调转发到 dispatcher，否则 13 处返回逻辑失效。
        // 1.2.4 的 ComponentActivity 无此桥接（1.6.0+ 才内建），这里自己补，不改 gradle。
        registerPlatformBackCallback();
        init();
    }

    private OnBackInvokedCallback mPlatformBackCallback;

    private void registerPlatformBackCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        mPlatformBackCallback = new OnBackInvokedCallback() {
            @Override
            public void onBackInvoked() {
                // 唯一入口：转发到 dispatcher，命中当前 enabled 的根 callback（10 个 Activity 各一个），
                // 无 enabled callback 时走 fallback finish。Dialog/Popup 按口径不接 Activity dispatcher。
                getOnBackPressedDispatcher().onBackPressed();
            }
        };
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, mPlatformBackCallback);
    }

    /**
     * P6：注册一个常驻 enabled 的根返回 callback，绑定 Activity 生命周期自动注销。
     * 业务把原 {@code onBackPressed()} 的方法体搬进 handler；需要放行给系统默认
     * （等效原 {@code super.onBackPressed()}）时调用 {@link #passBackToNext(OnBackPressedCallback)}。
     * 这样所有直接调用 {@code activity.onBackPressed()} 的入口仍经 ComponentActivity 转发到 dispatcher。
     */
    protected void addBackCallback(java.util.function.Consumer<OnBackPressedCallback> handler) {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handler.accept(this);
            }
        });
    }

    /** P6：等效原 {@code super.onBackPressed()}——临时禁用自身并放行给 dispatcher 后续 callback / 系统 fallback */
    protected void passBackToNext(OnBackPressedCallback self) {
        self.setEnabled(false);
        try {
            getOnBackPressedDispatcher().onBackPressed();
        } finally {
            self.setEnabled(true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 后台回来/系统主题变化时重挂一次图标明暗；不碰系统栏显隐（沉浸态由 applyImmersive 管）
        com.github.tvbox.osc.util.ThemeUtil.applyIconAppearance(this);
        if (shouldRefreshAutoSize()) {
            refreshAutoSize();
            scheduleRefreshAutoSize();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        getWindow().getDecorView().removeCallbacks(refreshAutoSizeRunnable);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !isOverlayFocusActive(this)) {
            // onCreate/onResume 时 decor 可能还没 attach，Controller 为 null；焦点回来后再挂一次
            com.github.tvbox.osc.util.ThemeUtil.applyIconAppearance(this);
        }
        if (hasFocus && shouldRefreshAutoSize()) {
            scheduleRefreshAutoSize();
        }
    }

    protected boolean shouldRefreshAutoSize() {
        return false;
    }

    private void scheduleRefreshAutoSize() {
        View decorView = getWindow().getDecorView();
        decorView.removeCallbacks(refreshAutoSizeRunnable);
        decorView.postDelayed(refreshAutoSizeRunnable, 300);
    }

    private void refreshAutoSize() {
        try {
            DisplayMetrics dm = new DisplayMetrics();
            getWindowManager().getDefaultDisplay().getMetrics(dm);
            if (dm.widthPixels <= 0 || dm.heightPixels <= 0) {
                return;
            }
            updateScreenRatio(dm);
            updateBaseSizeInDp();
            AutoSizeConfig.getInstance()
                    .setScreenWidth(dm.widthPixels)
                    .setScreenHeight(dm.heightPixels);
            AutoSizeCompat.autoConvertDensityOfCustomAdapt(super.getResources(), this);
            getWindow().getDecorView().requestLayout();
        } catch (Throwable th) {
            th.printStackTrace();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        com.github.tvbox.osc.util.ThemeUtil.applyIconAppearance(this);
        // 横竖屏切换后重新折算设计宽度，否则横屏 density 会被放大
        updateBaseSizeInDp();
        AutoSizeCompat.autoConvertDensityOfCustomAdapt(super.getResources(), this);
    }

    private void updateScreenRatio(DisplayMetrics dm) {
        int screenWidth = dm.widthPixels;
        int screenHeight = dm.heightPixels;
        int min = Math.min(screenWidth, screenHeight);
        if (min > 0) {
            screenRatio = (float) Math.max(screenWidth, screenHeight) / (float) min;
        }
    }

    @Override
    public Resources getResources() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            AutoSizeCompat.autoConvertDensityOfCustomAdapt(super.getResources(), this);
        }
        return super.getResources();
    }

    public boolean hasPermission(String permission) {
        boolean has = true;
        try {
            has = PermissionChecker.checkSelfPermission(this, permission) == PermissionChecker.PERMISSION_GRANTED;
        } catch (Exception e) {
            e.printStackTrace();
        }
        return has;
    }

    /* ==================== 边到边 insets 分发 ==================== */

    /** 观感回退时的兜底顶部/底部 padding（dp），仅在新观感出问题时用，不关闭边到边 */
    private static final int FALLBACK_TOP_DP = 24;
    private static final int FALLBACK_BOTTOM_DP = 24;

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /**
     * 给根 View 施加 systemBars（及可选 IME）insets padding，保留 View 原有 padding 作为基数。
     *
     * <p>用法：在 {@link #init()} 里拿到根布局后调用。安全区页面 top+bottom 都加；沉浸类页面
     * 背景需要延伸到状态栏下，只给顶部「内容控件」单独加 top insets，不给整页加。</p>
     *
     * @param root       目标 View
     * @param applyTop   是否加状态栏 top insets
     * @param applyBottom 是否加导航栏 bottom insets
     * @param applyIme   是否加键盘 IME insets（搜索页用）
     */
    protected void applyInsets(View root, boolean applyTop, boolean applyBottom, boolean applyIme) {
        if (root == null) return;
        final int baseLeft = root.getPaddingLeft();
        final int baseTop = root.getPaddingTop();
        final int baseRight = root.getPaddingRight();
        final int baseBottom = root.getPaddingBottom();
        final boolean fallback = com.github.tvbox.osc.util.ThemeUtil.isEdgeToEdgeVisualFallback();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            int top = 0;
            int bottom = 0;
            if (fallback) {
                // 观感回退：固定兜底 padding（不声称关闭边到边，只是视觉兜底）
                if (applyTop) top = dp(FALLBACK_TOP_DP);
                if (applyBottom) bottom = dp(FALLBACK_BOTTOM_DP);
            } else {
                // core 1.9.0 的 Type.systemBars()/ime() 返回 int 位掩码，getInsets 接受 int
                int bars = WindowInsetsCompat.Type.systemBars();
                if (applyTop) top = insets.getInsets(bars).top;
                if (applyBottom) bottom = insets.getInsets(bars).bottom;
                if (applyIme) bottom = Math.max(bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            }
            v.setPadding(baseLeft, baseTop + top, baseRight, baseBottom + bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    /** 安全区页面快捷方法：顶部 + 底部都加 systemBars insets */
    protected void applySafeAreaInsets(View root) {
        applyInsets(root, true, true, false);
    }

    /**
     * 对 setContentView 的布局根施加安全区 insets，无需给根布局加 id。
     * 取 android.R.id.content 的第一个子 View（即 setContentView 的根）。
     */
    protected void applySafeAreaToContentRoot() {
        View content = findViewById(android.R.id.content);
        if (content instanceof ViewGroup && ((ViewGroup) content).getChildCount() > 0) {
            applySafeAreaInsets(((ViewGroup) content).getChildAt(0));
        }
    }

    /**
     * 搜索页专用：root 加 systemBars top/bottom + IME insets。
     * 键盘弹出时 bottom 取 max(navigationBars, ime)，避免输入框被键盘遮挡；
     * 根布局已移除 fitsSystemWindows，由这里统一显式分发，不与 adjustResize 双消费。
     */
    protected void applyImeInsetsToContentRoot() {
        View content = findViewById(android.R.id.content);
        if (content instanceof ViewGroup && ((ViewGroup) content).getChildCount() > 0) {
            applyInsets(((ViewGroup) content).getChildAt(0), true, true, true);
        }
    }

    /**
     * 音乐页专用：host 底部取 max(navigationBars, ime)，并在同一个 listener 里按
     * ime().visible 切换 bottomBar 显隐（键盘弹出 GONE、收起 VISIBLE）。
     *
     * <p>同源 listener 保证 padding 与底栏显隐在同一次 insets 分发里完成，避免两个 listener
     * 各触发一次造成的时序差；bottom 用 max(navBars, ime) 让键盘收起时 ime 归零后由
     * navBars 兜底，不会出现 navBars → 0 → navBars 的凹坑跳动。</p>
     *
     * @param host            页面宿主（底部 padding 施加对象）
     * @param bottomBar       键盘弹出时隐藏的底部栏
     * @param pageBottomBarVisible 动态判断「当前页面在无键盘时底栏是否应显示」（切页后会变），
     *                         由调用方提供，整屏页返回 false
     */
    protected void applyImeInsetsWithBottomBar(View host, View bottomBar,
                                               java.util.function.Supplier<Boolean> pageBottomBarVisible) {
        if (host == null) return;
        final int baseLeft = host.getPaddingLeft();
        final int baseTop = host.getPaddingTop();
        final int baseRight = host.getPaddingRight();
        final int baseBottom = host.getPaddingBottom();
        final boolean fallback = com.github.tvbox.osc.util.ThemeUtil.isEdgeToEdgeVisualFallback();
        ViewCompat.setOnApplyWindowInsetsListener(host, (v, insets) -> {
            int imeBottom = 0;
            boolean imeVisible;
            if (fallback) {
                imeBottom = 0;
                imeVisible = false;
            } else {
                int bars = WindowInsetsCompat.Type.systemBars();
                int navBottom = insets.getInsets(bars).bottom;
                imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
                imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
                // max 兜底：键盘收起时 ime 归零，navBars 继续兜底，无凹坑跳动
                v.setPadding(baseLeft, baseTop, baseRight, baseBottom + Math.max(navBottom, imeBottom));
            }
            if (bottomBar != null) {
                boolean shouldShow = pageBottomBarVisible != null && pageBottomBarVisible.get();
                int want = (!imeVisible && shouldShow) ? View.VISIBLE : View.GONE;
                if (bottomBar.getVisibility() != want) bottomBar.setVisibility(want);
            }
            return insets;
        });
        host.requestApplyInsets();
    }

    /* ==================== P4 沉浸式（immersive）系统栏控制 ==================== */

    /**
     * 全屏沉浸统一隐藏 statusBars + navigationBars（竖屏/横屏、手势/三键都一样）。
     * 不再按导航模式只隐藏 statusBars——三键设备的透明导航栏仍会压住底部按钮。
     */
    private static int immersiveTypes(View view, Context context) {
        return WindowInsetsCompat.Type.systemBars();
    }

    private static void applyImmersiveToView(View view, Window window, Context context, boolean immersive) {
        applyImmersiveToView(view, window, context, immersive, true);
    }

    private static void applyImmersiveToView(View view, Window window, Context context, boolean immersive,
                                             boolean allowLegacyFlag) {
        // 先设 appearance：API 30+ 用原生 WindowInsetsController，绝不调 setSystemUiVisibility；
        // 必须放在 hide 之前，避免任何 legacy flag 调用把刚 hide 的系统栏重新 show 出来。
        com.github.tvbox.osc.util.ThemeUtil.applyIconAppearance(view, window, context, allowLegacyFlag);
        WindowInsetsControllerCompat controller =
                com.github.tvbox.osc.util.ThemeUtil.getSystemBarsController(view, window);
        if (controller == null) return;
        // sticky：swipe 临时显示系统栏，几秒后自动收起；与旧 IMMERSIVE_STICKY 等价
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        boolean showStatusBar = immersive && isPortraitImmersive(context);
        int types = immersive ? immersiveTypes(view, context) : WindowInsetsCompat.Type.systemBars();
        if (Build.VERSION.SDK_INT < 30) {
            // API 29 局部补丁：先清空本模块管理的位 → 经显式 window controller 设完整目标，
            // 绕开 View.setSystemUiVisibility 值相等即 return 的早退；再用 FLAG_FULLSCREEN
            // 增删触发 WMS relayout，保证获焦窗口采纳上面的 bitmask（不制造 visibility 抖动 hack）。
            int managed = View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            view.setSystemUiVisibility(view.getSystemUiVisibility() & ~managed);
            if (showStatusBar) {
                // 竖屏沉浸：保留状态栏（黑底白图标），仅隐藏导航栏
                controller.hide(WindowInsetsCompat.Type.navigationBars());
                controller.show(WindowInsetsCompat.Type.statusBars());
            } else if (immersive) {
                controller.hide(types);
            } else {
                controller.show(types);
            }
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                // 竖屏沉浸不能加 FLAG_FULLSCREEN，否则状态栏被隐藏
                if (immersive && !showStatusBar) window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            }
            return;
        }
        if (showStatusBar) {
            controller.hide(WindowInsetsCompat.Type.navigationBars());
            controller.show(WindowInsetsCompat.Type.statusBars());
        } else if (immersive) {
            controller.hide(types);
        } else {
            controller.show(types);
        }
    }

    /** 供弹窗等独立 window 镜像宿主沉浸状态用；popup 必须先 attach 再调用。 */
    public static void applyImmersiveToWindow(View view, Context context, boolean immersive) {
        if (view == null || context == null) return;
        applyImmersiveToView(view, null, context, immersive);
    }

    /**
     * 弹框专用：API 29 显式绑定弹窗自己的 window 构造 controller，避免
     * ViewCompat.getWindowInsetsController(view) 沿 context 误绑宿主 Activity window。
     * API 30+ 走原生路径，行为不变。
     */
    public static void applyImmersiveToWindow(Window window, View view, Context context, boolean immersive) {
        if (view == null || context == null) return;
        applyImmersiveToView(view, window, context, immersive);
    }

    /**
     * 播放页进入/退出沉浸式。统一用 WindowInsetsControllerCompat：
     * API 30+ 走原生 WindowInsetsController，API 29 用显式 window 构造走 SYSTEM_UI_FLAG_*。
     * 沉浸式状态记在弱表里，供 PopupWindow 等独立 window 查询宿主状态。
     */
    public static void applyImmersive(Activity activity, boolean immersive) {
        if (activity == null) return;
        IMMERSIVE_STATES.put(activity, immersive);
        Window window = activity.getWindow();
        View decor = window == null ? null : window.getDecorView();
        if (decor == null) return;
        if (immersive && isPortraitImmersive(activity)) {
            // 竖屏沉浸：状态栏可见且黑底白图标（与视频顶部黑色画面衔接）
            window.setStatusBarColor(Color.BLACK);
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        } else if (!immersive) {
            // 退出沉浸：恢复透明栏色与按页面底色计算的图标明暗
            com.github.tvbox.osc.util.ThemeUtil.applySystemBars(activity);
        }
        applyImmersiveToView(decor, window, activity, immersive);
        // 状态变化后必须让已注册的 insets listener 重新分发，否则 padding 不会跟着变
        decor.requestApplyInsets();
        // 窗口刚 attach / 系统栏刚被别的窗口改过时，第一次 hide 可能被忽略；
        // post 一次按当前状态重挂，hide/show 仍只有这一个入口
        decor.post(new Runnable() {
            @Override
            public void run() {
                if (activity.isFinishing()) return;
                boolean current = Boolean.TRUE.equals(IMMERSIVE_STATES.get(activity));
                // post 兜底不允许再碰 legacy LIGHT flag，只走原生 appearance + hide/show
                applyImmersiveToView(decor, window, activity, current, false);
                decor.requestApplyInsets();
            }
        });
    }

    /** VodController 等浮层读取宿主 Activity 是否处于沉浸式。 */
    public static boolean isImmersive(Activity activity) {
        return activity != null && Boolean.TRUE.equals(IMMERSIVE_STATES.get(activity));
    }

    /** 竖屏沉浸：保留状态栏显示（黑底白图标）、只隐藏导航栏；横屏沉浸隐藏全部 systemBars。 */
    public static boolean isPortraitImmersive(Context context) {
        Activity activity = findActivity(context);
        return isImmersive(activity) && activity != null
                && activity.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
    }

    /** 从任意 Context 解析宿主 Activity，供 ThemeUtil 判断竖屏沉浸态。 */
    public static Activity findActivity(Context context) {
        while (context instanceof android.content.ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((android.content.ContextWrapper) context).getBaseContext();
        }
        return context instanceof Activity ? (Activity) context : null;
    }

    private static final Map<Activity, Boolean> IMMERSIVE_STATES = new WeakHashMap<>();
    /** 当前持有焦点的 Dialog / PopupWindow 数量（同一宿主可叠加多个弹框） */
    private static final Map<Activity, Integer> OVERLAY_FOCUS_COUNTS = new WeakHashMap<>();

    /** 弹框/弹窗 show 时登记：期间宿主侧 applySystemBars 不得改显隐/appearance */
    public static void beginOverlayFocus(Activity activity) {
        if (activity == null) return;
        Integer count = OVERLAY_FOCUS_COUNTS.get(activity);
        OVERLAY_FOCUS_COUNTS.put(activity, count == null ? 1 : count + 1);
    }

    /** 弹框/弹窗 dismiss 时注销；计数归零后宿主恢复可刷 appearance */
    public static void endOverlayFocus(Activity activity) {
        if (activity == null) return;
        Integer count = OVERLAY_FOCUS_COUNTS.get(activity);
        if (count == null || count <= 1) {
            OVERLAY_FOCUS_COUNTS.remove(activity);
        } else {
            OVERLAY_FOCUS_COUNTS.put(activity, count - 1);
        }
    }

    public static boolean isOverlayFocusActive(Activity activity) {
        if (activity == null) return false;
        Integer count = OVERLAY_FOCUS_COUNTS.get(activity);
        return count != null && count > 0;
    }

    /**
     * 刘海避让：按方向分别取 max(systemBars, displayCutout)，再按开关施加到目标 View。
     *
     * <p>不是把两个 insets 对象 OR 后整体取一个值——四个方向各自独立取 max，
     * 例如横屏刘海在左侧时只吃 left，right/top/bottom 仍按各自最大值算。
     * 本轮横屏只开 left/right；top/bottom 继续由 P0–P2 的 root insets 负责，避免双重 padding。</p>
     */
    public static void applyCutoutAwareInsets(View view, boolean applyLeft, boolean applyRight,
                                              boolean applyTop, boolean applyBottom) {
        if (view == null) return;
        final int baseLeft = view.getPaddingLeft();
        final int baseTop = view.getPaddingTop();
        final int baseRight = view.getPaddingRight();
        final int baseBottom = view.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
            int left = applyLeft ? Math.max(bars.left, cutout.left) : 0;
            int right = applyRight ? Math.max(bars.right, cutout.right) : 0;
            int top = applyTop ? Math.max(bars.top, cutout.top) : 0;
            int bottom = applyBottom ? Math.max(bars.bottom, cutout.bottom) : 0;
            v.setPadding(baseLeft + left, baseTop + top, baseRight + right, baseBottom + bottom);
            return insets;
        });
        view.requestApplyInsets();
    }

    /**
     * 4b2 状态驱动 insets：只对 top/bottom 负责，left/right 由 4b1 刘海工具负责。
     *
     * <p>与 {@link #applyInsets(View, boolean, boolean, boolean)} /
     * {@link #applySafeAreaToContentRoot()} 是替换关系：同一个 View 只能注册一条 listener。</p>
     *
     * <p>真相源是 {@link WindowInsetsCompat.Type#systemBars()} 的**实际可见性**，不再只看
     * {@link #isImmersive(Activity)} 弱表：API 29 的 hide() 可能因 DecorContext 导致 controller
     * 为 null 而未生效，此时弱表仍为 true、系统栏却真实可见，若按弱表给 0 就会让按钮压在状态栏/
     * 导航栏上。改为实际可见就避让、实际隐藏才给 0（只保留 cutout 避让），API 30+ 沉浸态下
     * systemBars insets 归零，行为与此前一致。swipe 临时显示系统栏按 overlay 处理，不追随改 padding。</p>
     */
    protected void applyImmersiveInsetsToView(View root) {
        if (root == null) return;
        final int baseLeft = root.getPaddingLeft();
        final int baseTop = root.getPaddingTop();
        final int baseRight = root.getPaddingRight();
        final int baseBottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            int top = 0;
            int bottom = 0;
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
            if (com.github.tvbox.osc.util.ThemeUtil.isEdgeToEdgeVisualFallback()) {
                top = dp(FALLBACK_TOP_DP);
                bottom = dp(FALLBACK_BOTTOM_DP);
            } else {
                // 按实际可见的系统栏 insets 避让：可见则非零、隐藏则归零（只留 cutout）
                top = Math.max(bars.top, cutout.top);
                bottom = Math.max(bars.bottom, cutout.bottom);
            }
            v.setPadding(baseLeft, baseTop + top, baseRight, baseBottom + bottom);
            return insets;
        });
        root.requestApplyInsets();
    }

    protected abstract int getLayoutResID();

    protected abstract void init();

    protected void setLoadSir(View view) {
        if (mLoadService == null) {
            mLoadService = LoadSir.getDefault().register(view, new Callback.OnReloadListener() {
                @Override
                public void onReload(View v) {
                }
            });
        }
    }

    protected void showLoading() {
        showLoading(LoadingCallback.class);
    }

    /** 允许子类换用更贴合页面内容的加载占位（例如海报骨架） */
    protected void showLoading(Class<? extends Callback> callbackClass) {
        if (mLoadService != null) {
            mLoadService.showCallback(callbackClass);
        }
    }

    protected boolean isLoading() {
        return isShowingCallback(LoadingCallback.class);
    }

    protected boolean isShowingCallback(Class<? extends Callback> callbackClass) {
        if (mLoadService != null && mLoadService.getCurrentCallback() != null) {
            return mLoadService.getCurrentCallback().equals(callbackClass);
        }
        return false;
    }

    protected void showEmpty() {
        if (null != mLoadService) {
            mLoadService.showCallback(EmptyCallback.class);
        }
    }

    protected void showSuccess() {
        if (null != mLoadService) {
            mLoadService.showSuccess();
        }
    }

    @Override
    protected void onDestroy() {
        // 兜底清理：弹框异常/Activity 提前销毁导致 overlay 计数没配对时，避免宿主永久被抑制
        OVERLAY_FOCUS_COUNTS.remove(this);
        // P6：注销平台返回回调，避免 Activity 泄漏
        if (mPlatformBackCallback != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(mPlatformBackCallback);
            }
            mPlatformBackCallback = null;
        }
        super.onDestroy();
        AppManager.getInstance().finishActivity(this);
    }

    public void jumpActivity(Class<? extends BaseActivity> clazz) {
        Intent intent = new Intent(mContext, clazz);
        startActivity(intent);
    }

    /**
     * 「我的」层级的共享轴（X 轴）返回转场。
     * 正向动效由 UserFragment 在 startActivity 的 ActivityOptions 里指定，
     * 从「我的」页进入的二级页只在 finish() 里调用本方法换上反向的一组。
     */
    protected void applyMineBackTransition() {
        super.finish();
        boolean reduced = com.github.tvbox.osc.util.MotionCompat.reducedMotion(mContext);
        overridePendingTransition(
                reduced ? R.anim.anim_fade_in : R.anim.anim_shared_axis_in_reverse,
                reduced ? R.anim.anim_fade_out : R.anim.anim_shared_axis_out_reverse);
    }

    public void jumpActivity(Class<? extends BaseActivity> clazz, Bundle bundle) {
        Intent intent = new Intent(mContext, clazz);
        intent.putExtras(bundle);
        startActivity(intent);
    }

    protected String getAssetText(String fileName) {
        StringBuilder stringBuilder = new StringBuilder();
        try {
            AssetManager assets = getAssets();
            BufferedReader bf = new BufferedReader(new InputStreamReader(assets.open(fileName)));
            String line;
            while ((line = bf.readLine()) != null) {
                stringBuilder.append(line);
            }
            return stringBuilder.toString();
        } catch (IOException e) {
            e.printStackTrace();
        }
        return "";
    }

    /**
     * AutoSize 设计宽度基准。
     *
     * 原来恒为 360：竖屏没问题，但横屏时 widthPixels 变大，AutoSize 会按
     * "屏幕宽 / 360" 重算 density，于是横屏下所有 dp/sp 都被放大 2 倍多
     * （播放器抽屉、下拉框、弹幕设置全部巨大且文字截断）。
     *
     * 现在横屏时按竖屏宽高比折算设计宽度，保证横屏的 density 与竖屏一致，
     * 控件在横竖屏下视觉大小相同。
     */
    @Override
    public float getSizeInDp() {
        return baseSizeInDp;
    }

    private float baseSizeInDp = DESIGN_WIDTH_DP;

    private static final float DESIGN_WIDTH_DP = 360f;

    private void updateBaseSizeInDp() {
        try {
            DisplayMetrics dm = new DisplayMetrics();
            getWindowManager().getDefaultDisplay().getMetrics(dm);
            int w = dm.widthPixels;
            int h = dm.heightPixels;
            if (w > 0 && h > 0 && w > h) {
                // 横屏：设计宽度 = 360 * (宽 / 高)，density 与竖屏保持一致
                baseSizeInDp = DESIGN_WIDTH_DP * w / (float) h;
            } else {
                baseSizeInDp = DESIGN_WIDTH_DP;
            }
        } catch (Throwable th) {
            baseSizeInDp = DESIGN_WIDTH_DP;
        }
    }

    @Override
    public boolean isBaseOnWidth() {
        return true;
    }
}
