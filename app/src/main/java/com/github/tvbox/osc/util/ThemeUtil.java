package com.github.tvbox.osc.util;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.base.BaseActivity;
import com.orhanobut.hawk.Hawk;

/**
 * 界面明暗模式（日间 / 夜间 / 跟随系统）。
 *
 * <p>实现方式是 {@link AppCompatDelegate#setDefaultNightMode(int)} + {@code values-night} 资源覆盖：
 * 调用后 AppCompat 会改写 Resources 的 uiMode，从而让 {@code res/values-night/colors.xml}
 * 里的同名语义色自动生效，所有引用 {@code @color/ui_*} 的布局会一起变色。</p>
 *
 * <p>所以新增界面时**不要**再写死 {@code #0E0E12}、{@code @android:color/white} 这类字面量，
 * 一律用 {@code @color/ui_*}，否则那一块在切换主题时不会跟着变。</p>
 */
public final class ThemeUtil {

    private ThemeUtil() {
    }

    public static int getMode() {
        Object value = Hawk.get(HawkConfig.UI_MODE, HawkConfig.DEFAULT_UI_MODE);
        int mode = value instanceof Integer ? (Integer) value : HawkConfig.DEFAULT_UI_MODE;
        if (mode < HawkConfig.UI_MODE_DAY || mode > HawkConfig.UI_MODE_SYSTEM) {
            mode = HawkConfig.DEFAULT_UI_MODE;
        }
        return mode;
    }

    public static void setMode(int mode) {
        if (mode < HawkConfig.UI_MODE_DAY || mode > HawkConfig.UI_MODE_SYSTEM) {
            mode = HawkConfig.DEFAULT_UI_MODE;
        }
        Hawk.put(HawkConfig.UI_MODE, mode);
        applyMode();
    }

    public static String getModeName(int mode) {
        switch (mode) {
            case HawkConfig.UI_MODE_NIGHT:
                return "夜间";
            case HawkConfig.UI_MODE_SYSTEM:
                return "跟随系统";
            case HawkConfig.UI_MODE_DAY:
            default:
                return "日间";
        }
    }

    /** 把配置里的模式应用到 AppCompatDelegate。切换时会自动重建已启动的 Activity。 */
    public static void applyMode() {
        AppCompatDelegate.setDefaultNightMode(toNightMode(getMode()));
    }

    public static int toNightMode(int mode) {
        switch (mode) {
            case HawkConfig.UI_MODE_NIGHT:
                return AppCompatDelegate.MODE_NIGHT_YES;
            case HawkConfig.UI_MODE_SYSTEM:
                return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            case HawkConfig.UI_MODE_DAY:
            default:
                return AppCompatDelegate.MODE_NIGHT_NO;
        }
    }

    /** 当前是否处于夜间（读的是 Resources 的 uiMode，跟随系统时会随系统变化） */
    public static boolean isNight(Context context) {
        if (context == null) return false;
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    /**
     * 系统栏图标是否用深色（= 浅色背景）。唯一口径改为**实际页面底色亮度**，
     * 不再只信 uiMode——避免 uiMode 与视觉底色不同步时图标变成白底白字。
     */
    public static boolean iconAppearanceLight(Context context) {
        if (context == null) return false;
        int color = bgColor(context);
        double luminance = 0.2126 * Color.red(color)
                + 0.7152 * Color.green(color)
                + 0.0722 * Color.blue(color);
        return luminance > 128;
    }

    /**
     * 取系统栏 Controller（API 29 局部补丁，API 30+ 行为不变）。
     *
     * <p>core 1.9.0 的 {@code ViewCompat.getWindowInsetsController(view)} 在 API 29 走
     * 「沿 view.getContext() 向上找 Activity，再取该 Activity 的 window」路径。实测华为
     * Android 10 上 Activity DecorView 的 context 是 {@code DecorContext}，沿链找不到
     * Activity → 返回 null；弹窗 decor 的 context 则能找到宿主 Activity → 误绑定到宿主
     * window。所以 API 29 必须用**显式 window** 构造
     * {@code new WindowInsetsControllerCompat(window, view)}（走 Impl26/23/20 legacy flag），
     * API 30+ 保持原生 ViewCompat 路径。</p>
     */
    public static WindowInsetsControllerCompat getSystemBarsController(View view, Window window) {
        if (view == null) return null;
        if (Build.VERSION.SDK_INT >= 30) {
            return ViewCompat.getWindowInsetsController(view);
        }
        if (window == null) return null;
        return new WindowInsetsControllerCompat(window, view);
    }

    /** 只重挂图标明暗，不碰系统栏显隐/栏色，供 onResume / onWindowFocusChanged 调用。 */
    public static void applyIconAppearance(Activity activity) {
        if (activity == null) return;
        Window window = activity.getWindow();
        if (window == null) return;
        // 这里不写 legacy flag：onWindowFocusChanged 可能在沉浸态触发，
        // 不能在这里做任何 setSystemUiVisibility。
        applyIconAppearance(window.getDecorView(), window, activity, false);
    }

    /** 非沉浸场景（applySystemBars）可用 legacy LIGHT flag 作厂商 ROM 兜底。 */
    public static void applyIconAppearance(View decor, Context context) {
        applyIconAppearance(decor, null, context, false);
    }

    /**
     * 图标明暗的实际施加。
     *
     * <p>**API 30+ 不能走 WindowInsetsControllerCompat.setAppearanceLight*()**：
     * core 1.9.0 的 Impl30 在设原生 appearance 之外还会调
     * {@code decor.setSystemUiVisibility(existing | LIGHT_*)}。在 hide() 之后再调它，
     * 这个 legacy 调用会把系统栏重新 show 出来（透明栏盖住内容），这正是全屏隐藏失效的根因。
     * 所以 API 30+ 直接操作原生 WindowInsetsController.setSystemBarsAppearance；
     * 仅当调用方明确允许（hide 之前 / 非沉浸）时，才局部补 LIGHT flag 作 ROM 兜底，
     * 且只增删 LIGHT 位，不重设整组 SYSTEM_UI_FLAG。</p>
     *
     * <p>API 29：用显式 window 构造 controller（见 {@link #getSystemBarsController}），
     * 且每次操作「先清空 LIGHT_* 位 → 设完整目标 bitmask」，绕过
     * {@code View.setSystemUiVisibility} 值相等即 return 的早退，保证重挂生效。</p>
     */
    public static void applyIconAppearance(View decor, Window window, Context context, boolean allowLegacyFlag) {
        if (decor == null || context == null) return;
        boolean light = iconAppearanceLight(context);
        // 竖屏沉浸播放状态栏黑底，图标恒用白色（覆盖日间浅底推出的深色图标），
        // 且 onResume/onWindowFocusChanged 重挂时口径一致
        if (BaseActivity.isPortraitImmersive(context)) {
            light = false;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            Api30Impl.applyAppearance(decor, light);
            if (allowLegacyFlag) applyLegacyLightFlags(decor, light);
            return;
        }
        WindowInsetsControllerCompat controller = getSystemBarsController(decor, window);
        if (controller == null) return;
        // 清空 LIGHT_* 位 → 设完整目标 bitmask，绕开值相等早退（只动 LIGHT 位，不碰 HIDE/FULLSCREEN）
        int cleared = decor.getSystemUiVisibility();
        cleared &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        decor.setSystemUiVisibility(cleared);
        controller.setAppearanceLightStatusBars(light);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            controller.setAppearanceLightNavigationBars(light);
        }
    }

    /** 只改 LIGHT_STATUS/LIGHT_NAV 两个位，保留已有 HIDE/FULLSCREEN 等 flag */
    private static void applyLegacyLightFlags(View decor, boolean light) {
        if (decor == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return;
        int flags = decor.getSystemUiVisibility();
        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        if (light) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        decor.setSystemUiVisibility(flags);
    }

    @android.annotation.TargetApi(30)
    private static final class Api30Impl {
        static void applyAppearance(View decor, boolean light) {
            WindowInsetsController controller = decor.getWindowInsetsController();
            if (controller == null) return;
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controller.setSystemBarsAppearance(light ? mask : 0, mask);
        }
    }

    /**
     * 边到边观感回退开关是否打开。
     *
     * <p>Android 16（API 36）起强制边到边，无法 opt-out；本开关只回退「系统栏背景色 + 兜底 padding」，
     * 不声称关闭边到边。默认 false（用新的边到边观感）。</p>
     */
    public static boolean isEdgeToEdgeVisualFallback() {
        return Hawk.get(HawkConfig.EDGE_EDGE_VISUAL_FALLBACK, false);
    }

    /**
     * 启用边到边并让系统栏图标跟着主题走。
     *
     * <p>栏色策略：接受「栏色 = 页面底色」的现代观感——系统栏设为透明，页面底色
     * （windowBackground = ui_bg）从系统栏区域透上来。观感回退开关打开时才改回不透明栏色。</p>
     *
     * <p>API 分支（不升级 androidx.activity，core 1.9.0 + activity 1.2.4）：</p>
     * <ul>
     *   <li>API 30+：{@link WindowInsetsControllerCompat} 内部走原生
     *       {@code WindowInsetsController#setSystemBarsAppearance}；</li>
     *   <li>API 29：无原生 WindowInsetsController，Compat 内部回退到
     *       {@code SYSTEM_UI_FLAG_LIGHT_STATUS_BAR / LIGHT_NAVIGATION_BAR}，
     *       这两个 flag 在 API 29 仍然有效、在 API 30+ 才废弃。</li>
     * </ul>
     * 这里统一用 Compat 类，分支差异由它封装；调用方不需要自己判断版本。
     */
    public static void applySystemBars(Activity activity) {
        if (activity == null) return;
        // 沉浸态或弹框/弹窗持有焦点期间，宿主侧不碰显隐/appearance，
        // 避免任何生命周期回调把 hide 状态或图标明暗改回去。
        if (BaseActivity.isImmersive(activity) || BaseActivity.isOverlayFocusActive(activity)) return;
        Window window = activity.getWindow();
        if (window == null) return;
        View decor = window.getDecorView();
        if (decor == null) return;

        // 全局启用边到边：内容绘制延伸到系统栏区域（API 35+ 强制，这里显式声明保证各版本一致）
        WindowCompat.setDecorFitsSystemWindows(window, false);

        boolean fallback = isEdgeToEdgeVisualFallback();
        if (fallback) {
            // 观感回退：不透明栏色 = 页面底色（仅视觉兜底，边到边本身不关闭）
            int barColor = activity.getResources().getColor(R.color.ui_bg);
            window.setStatusBarColor(barColor);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                window.setNavigationBarColor(barColor);
            }
        } else {
            // 栏色 = 页面底色：透明栏让 ui_bg 透上来
            window.setStatusBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                window.setNavigationBarColor(Color.TRANSPARENT);
            }
        }

        // 图标明暗唯一口径：实际页面底色亮度（见 iconAppearanceLight）
        // 非沉浸场景允许 LIGHT flag 局部兜底（applySystemBars 已被 isImmersive/overlay 守卫）
        applyIconAppearance(decor, window, activity, true);
    }

    /** 方便布局里用：当前主题的页面底色 */
    public static int bgColor(Context context) {
        return context.getResources().getColor(R.color.ui_bg);
    }

    /* ==================== S1b 主题强调色色板（用户可调整体主题色） ==================== */

    private static final int[] ACCENT_OVERLAYS = {
            R.style.ThemeOverlay_MBox_Accent_Mint,
            R.style.ThemeOverlay_MBox_Accent_Violet,
            R.style.ThemeOverlay_MBox_Accent_Sunset,
            R.style.ThemeOverlay_MBox_Accent_Ocean,
            R.style.ThemeOverlay_MBox_Accent_Rose,
            R.style.ThemeOverlay_MBox_Accent_Amber
    };

    private static final String[] ACCENT_NAMES = {
            "薄荷", "紫罗兰", "落日", "海洋", "玫瑰", "琥珀"
    };

    public static int getAccentPalette() {
        Object value = Hawk.get(HawkConfig.THEME_ACCENT, HawkConfig.DEFAULT_THEME_ACCENT);
        int index = value instanceof Integer ? (Integer) value : HawkConfig.DEFAULT_THEME_ACCENT;
        if (index < 0 || index >= ACCENT_OVERLAYS.length) index = HawkConfig.DEFAULT_THEME_ACCENT;
        return index;
    }

    public static void setAccentPalette(int index) {
        if (index < 0 || index >= ACCENT_OVERLAYS.length) return;
        Hawk.put(HawkConfig.THEME_ACCENT, index);
    }

    public static String[] getAccentPaletteNames() {
        return ACCENT_NAMES.clone();
    }

    /** 按当前选择的色板把强调色属性 overlay 到 Activity / Dialog 的 Theme 上。 */
    public static void applyAccentOverlay(android.content.res.Resources.Theme theme) {
        if (theme == null) return;
        theme.applyStyle(ACCENT_OVERLAYS[getAccentPalette()], true);
    }

    /** 当前强调色（主题属性解析，带降级到色板资源）。 */
    public static int accentColor(Context context) {
        return resolveColor(context, R.color.ui_accent);
    }

    /**
     * 解析主题属性颜色（resolveRefs=true，会跟随到色板资源）；解析不到时返回 0。
     */
    public static int themeColor(Context context, int attrRes) {
        if (context == null) return 0;
        try {
            android.util.TypedValue tv = new android.util.TypedValue();
            if (context.getTheme().resolveAttribute(attrRes, tv, true)) {
                if (tv.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT
                        && tv.type <= android.util.TypedValue.TYPE_LAST_COLOR_INT) {
                    return tv.data;
                }
                if (tv.resourceId != 0) {
                    return androidx.core.content.ContextCompat.getColor(context, tv.resourceId);
                }
                if (tv.data != 0) {
                    return tv.data;
                }
            }
        } catch (Throwable ignore) {
        }
        return 0;
    }

    /**
     * 语义色统一解析入口。
     * 说明：Android 的 &lt;color&gt; 资源不支持写成 {@code ?attr/xxx}（运行期会报
     * Resource ID ... type #0x2 is not valid），所以强调色系列的实际取值放在主题属性
     * （uiAccent* / uiAccentIndicator*，由 ThemeOverlay.MBox.Accent.* 覆盖）。
     * 调用方仍可继续传 R.color.ui_accent 之类的 token id，这里统一映射到对应属性，
     * 其余颜色走常规资源解析。
     */
    public static int resolveColor(Context context, int colorResId) {
        if (context == null) return 0;
        if (colorResId == R.color.ui_accent || colorResId == R.color.ui_home_tab_selected_bg) {
            return orFallback(context, R.attr.uiAccent, colorResId);
        }
        if (colorResId == R.color.ui_accent_pressed) {
            return orFallback(context, R.attr.uiAccentPressed, colorResId);
        }
        if (colorResId == R.color.ui_accent_disabled) {
            return orFallback(context, R.attr.uiAccentDisabled, colorResId);
        }
        if (colorResId == R.color.ui_on_accent) {
            return orFallback(context, R.attr.uiOnAccent, colorResId);
        }
        if (colorResId == R.color.ui_accent_soft) {
            return orFallback(context, R.attr.uiAccentSoft, colorResId);
        }
        if (colorResId == R.color.glass_indicator_fill) {
            return orFallback(context, R.attr.uiAccentIndicatorFill, colorResId);
        }
        if (colorResId == R.color.glass_indicator_stroke) {
            return orFallback(context, R.attr.uiAccentIndicatorStroke, colorResId);
        }
        return androidx.core.content.ContextCompat.getColor(context, colorResId);
    }

    private static int orFallback(Context context, int attrRes, int fallbackRes) {
        int c = themeColor(context, attrRes);
        return c != 0 ? c : androidx.core.content.ContextCompat.getColor(context, fallbackRes);
    }

    /** 当前色板的 3 个氛围光斑色（BlurredAuraDrawable 使用）。 */
    public static int[] auraColors(Context context) {
        if (context == null) return new int[]{0, 0, 0};
        int index = getAccentPalette();
        int a1, a2, a3;
        switch (index) {
            case 1:
                a1 = R.color.palette_violet_aura1;
                a2 = R.color.palette_violet_aura2;
                a3 = R.color.palette_violet_aura3;
                break;
            case 2:
                a1 = R.color.palette_sunset_aura1;
                a2 = R.color.palette_sunset_aura2;
                a3 = R.color.palette_sunset_aura3;
                break;
            case 3:
                a1 = R.color.palette_ocean_aura1;
                a2 = R.color.palette_ocean_aura2;
                a3 = R.color.palette_ocean_aura3;
                break;
            case 4:
                a1 = R.color.palette_rose_aura1;
                a2 = R.color.palette_rose_aura2;
                a3 = R.color.palette_rose_aura3;
                break;
            case 5:
                a1 = R.color.palette_amber_aura1;
                a2 = R.color.palette_amber_aura2;
                a3 = R.color.palette_amber_aura3;
                break;
            case 0:
            default:
                a1 = R.color.palette_mint_aura1;
                a2 = R.color.palette_mint_aura2;
                a3 = R.color.palette_mint_aura3;
                break;
        }
        return new int[]{
                context.getResources().getColor(a1),
                context.getResources().getColor(a2),
                context.getResources().getColor(a3)
        };
    }
}
