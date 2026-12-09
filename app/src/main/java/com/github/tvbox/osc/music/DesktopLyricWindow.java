package com.github.tvbox.osc.music;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 桌面歌词：浮在系统桌面上的歌词窗口。
 *
 * <p>{@link WindowManager} + TYPE_APPLICATION_OVERLAY。歌词没有胶囊底，只靠一层文字阴影
 * 保证在浅色壁纸上也能看清。字号、透明度、颜色、行数、对齐、位置都存 {@link #PREF}，
 * 锁定后窗口带 FLAG_NOT_TOUCHABLE，变成「点得穿」。</p>
 */
public class DesktopLyricWindow {

    public static final String PREF = "music_desktop_lyric";
    public static final String KEY_X = "x";
    public static final String KEY_Y = "y";
    public static final String KEY_LOCKED = "locked";
    public static final String KEY_SIZE_SP = "size_sp";
    public static final String KEY_ALPHA_PERCENT = "alpha_percent";
    public static final String KEY_COLOR = "color";
    public static final String KEY_MAX_LINES = "max_lines";
    public static final String KEY_H_ALIGN = "h_align";
    public static final String KEY_V_ALIGN = "v_align";

    public static final int ALIGN_LEFT = 0;
    public static final int ALIGN_CENTER = 1;
    public static final int ALIGN_RIGHT = 2;
    public static final int ALIGN_TOP = 0;
    public static final int ALIGN_MIDDLE = 1;
    public static final int ALIGN_BOTTOM = 2;

    public static final int SIZE_MIN = 12;
    public static final int SIZE_MAX = 48;
    public static final int SIZE_DEFAULT = 24;
    public static final int ALPHA_MIN = 10;
    public static final int ALPHA_MAX = 100;
    public static final int ALPHA_DEFAULT = 100;
    public static final int MAX_LINES_DEFAULT = 2;

    /** 预设主题色；白色放第一个作为默认 */
    public static final int[] COLORS = {
            0xFFFFFFFF, 0xFF02F8E1, 0xFFFF5C7A, 0xFFFFD166,
            0xFF4ADE80, 0xFFA78BFA, 0xFFF472B6
    };

    private static final int DRAG_SLOP_DP = 4;

    private final Context context;
    private final WindowManager windowManager;
    private TextView view;
    private WindowManager.LayoutParams params;
    private boolean showing;
    private final List<String> lines = new ArrayList<>();

    private float downRawX;
    private float downRawY;
    private int startX;
    private int startY;
    private boolean dragging;
    private final int dragSlop;

    public DesktopLyricWindow(Context context) {
        this.context = context.getApplicationContext();
        this.windowManager = (WindowManager) this.context.getSystemService(Context.WINDOW_SERVICE);
        this.dragSlop = Math.round(DRAG_SLOP_DP
                * this.context.getResources().getDisplayMetrics().density);
    }

    public boolean isShowing() {
        return showing;
    }

    /** 有没有悬浮窗权限 */
    public static boolean canDrawOverlay(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        return Settings.canDrawOverlays(context);
    }

    /** 打开；没权限返回 false，调用方自己跳权限页 */
    public boolean show() {
        if (showing || windowManager == null) return showing;
        if (!canDrawOverlay(context)) return false;
        try {
            view = buildView();
            params = buildParams();
            windowManager.addView(view, params);
            showing = true;
            applyStyle();
            renderLines();
            return true;
        } catch (Throwable ignored) {
            showing = false;
            view = null;
            return false;
        }
    }

    public void hide() {
        if (!showing || view == null || windowManager == null) {
            showing = false;
            return;
        }
        try {
            windowManager.removeView(view);
        } catch (Throwable ignored) {
        }
        showing = false;
        view = null;
    }

    /** 单行歌词；保留给歌名占位等场景 */
    public void setLine(String text) {
        List<String> one = new ArrayList<>();
        one.add(text == null ? "" : text);
        setLines(one);
    }

    /** 多行歌词：第一行是当前句，后面是接下来几句 */
    public void setLines(List<String> nextLines) {
        lines.clear();
        if (nextLines != null) lines.addAll(nextLines);
        renderLines();
    }

    private void renderLines() {
        if (!showing || view == null) return;
        StringBuilder builder = new StringBuilder();
        int max = maxLines();
        for (int i = 0; i < lines.size() && i < max; i++) {
            if (builder.length() > 0) builder.append('\n');
            builder.append(TextUtils.isEmpty(lines.get(i)) ? "…" : lines.get(i));
        }
        if (builder.length() == 0) builder.append('…');
        if (!builder.toString().contentEquals(view.getText())) view.setText(builder.toString());
    }

    public int maxLines() {
        return Math.max(1, Math.min(3, pref().getInt(KEY_MAX_LINES, MAX_LINES_DEFAULT)));
    }

    /** 按配置重刷字号 / 透明度 / 颜色 / 行数 / 对齐 / 位置 */
    public void applyStyle() {
        if (!showing || view == null || params == null || windowManager == null) return;
        SharedPreferences pref = pref();
        int sizeSp = Math.max(SIZE_MIN, Math.min(SIZE_MAX,
                pref.getInt(KEY_SIZE_SP, SIZE_DEFAULT)));
        int alphaPercent = Math.max(ALPHA_MIN, Math.min(ALPHA_MAX,
                pref.getInt(KEY_ALPHA_PERCENT, ALPHA_DEFAULT)));
        int color = pref.getInt(KEY_COLOR, 0xFFFFFFFF);
        if (color == 0) color = 0xFFFFFFFF;

        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        view.setMaxLines(maxLines());
        params.alpha = alphaPercent / (float) ALPHA_MAX;

        // 锁住位置后整条歌词变成「点得穿」，不挡住下面的桌面 / 应用
        if (pref.getBoolean(KEY_LOCKED, false)) {
            params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }

        params.gravity = gravity(pref);
        params.x = pref.getInt(KEY_X, 0);
        params.y = pref.getInt(KEY_Y, dp(72));
        try {
            windowManager.updateViewLayout(view, params);
        } catch (Throwable ignored) {
        }
        renderLines();
    }

    public void resetPosition() {
        pref().edit().remove(KEY_X).remove(KEY_Y).apply();
        if (showing) applyStyle();
    }

    public boolean isLocked() {
        return pref().getBoolean(KEY_LOCKED, false);
    }

    private int gravity(SharedPreferences pref) {
        int h = Math.max(0, Math.min(2, pref.getInt(KEY_H_ALIGN, ALIGN_CENTER)));
        int v = Math.max(0, Math.min(2, pref.getInt(KEY_V_ALIGN, ALIGN_TOP)));
        int horizontal = h == ALIGN_LEFT ? Gravity.START
                : h == ALIGN_RIGHT ? Gravity.END : Gravity.CENTER_HORIZONTAL;
        int vertical = v == ALIGN_MIDDLE ? Gravity.CENTER_VERTICAL
                : v == ALIGN_BOTTOM ? Gravity.BOTTOM : Gravity.TOP;
        return horizontal | vertical;
    }

    /** 首次出现：顶部居中，只留一点顶部空隙 */
    private void defaultPosition(WindowManager.LayoutParams target) {
        target.gravity = gravity(pref());
        target.x = pref().getInt(KEY_X, 0);
        target.y = pref().getInt(KEY_Y, dp(72));
    }

    private TextView buildView() {
        TextView text = new TextView(context);
        text.setTextColor(0xFFFFFFFF);
        text.setGravity(Gravity.CENTER);
        text.setMaxLines(maxLines());
        text.setEllipsize(TextUtils.TruncateAt.END);
        // 不要胶囊底：只留阴影，歌词直接浮在壁纸上
        text.setShadowLayer(8f, 0f, 2f, 0xCC000000);
        text.setPadding(dp(12), dp(6), dp(12), dp(6));
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, SIZE_DEFAULT);
        text.setOnTouchListener((v, event) -> handleTouch(event));
        return text;
    }

    private WindowManager.LayoutParams buildParams() {
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams layoutParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        defaultPosition(layoutParams);
        return layoutParams;
    }

    /** 拖动换位置；锁定后整段手势不接管 */
    private boolean handleTouch(MotionEvent event) {
        if (params == null || windowManager == null) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                startX = params.x;
                startY = params.y;
                dragging = false;
                return !isLocked();
            case MotionEvent.ACTION_MOVE: {
                if (isLocked()) return false;
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (!dragging && Math.abs(dx) < dragSlop && Math.abs(dy) < dragSlop) {
                    return true;
                }
                dragging = true;
                params.x = startX + Math.round(dx);
                params.y = startY + Math.round(dy);
                try {
                    windowManager.updateViewLayout(view, params);
                } catch (Throwable ignored) {
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    pref().edit().putInt(KEY_X, params.x).putInt(KEY_Y, params.y).apply();
                    dragging = false;
                }
                return true;
            default:
                return false;
        }
    }

    private SharedPreferences pref() {
        return context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
