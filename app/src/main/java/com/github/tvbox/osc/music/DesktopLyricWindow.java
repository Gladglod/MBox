package com.github.tvbox.osc.music;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * 桌面歌词：盖在系统桌面上的那一行词。
 *
 * <p>用 {@link WindowManager} 加一个 {@code TYPE_APPLICATION_OVERLAY} 窗口，
 * 只显示当前这一句（跟播放页顶上那句同步）。用户可以拖着换位置，字号三档、
 * 透明度四档，位置和样式都存在 {@link #PREF} 里，下次打开还是原样。</p>
 *
 * <p>需要悬浮窗权限；没有权限时 {@link #show()} 返回 false，由调用方去申请。</p>
 */
public class DesktopLyricWindow {

    public static final String PREF = "music_desktop_lyric";
    public static final String KEY_X = "x";
    public static final String KEY_Y = "y";
    public static final String KEY_SIZE = "size";
    public static final String KEY_ALPHA = "alpha";
    public static final String KEY_LOCKED = "locked";

    /** 字号档位：小 / 中 / 大（sp） */
    public static final int[] SIZE_SP = {16, 21, 27};
    /** 透明度档位：不透明 → 半透明 */
    public static final float[] ALPHA_LEVEL = {1f, 0.85f, 0.7f, 0.5f};

    private static final int DRAG_SLOP_DP = 4;

    private final Context context;
    private final WindowManager windowManager;
    private TextView view;
    private WindowManager.LayoutParams params;
    private boolean showing;
    private String line = "";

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
            setLine(line);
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

    /** 换词：空字符串表示这首歌还没歌词，退回显示歌名 */
    public void setLine(String text) {
        line = text == null ? "" : text;
        if (!showing || view == null) return;
        String show = TextUtils.isEmpty(line) ? "…" : line;
        if (show.contentEquals(view.getText())) return;
        view.setText(show);
    }

    /** 按配置重刷字号 / 透明度 / 位置 */
    public void applyStyle() {
        if (!showing || view == null || params == null || windowManager == null) return;
        SharedPreferences pref = pref();
        int sizeLevel = clamp(pref.getInt(KEY_SIZE, 1), SIZE_SP.length);
        int alphaLevel = clamp(pref.getInt(KEY_ALPHA, 0), ALPHA_LEVEL.length);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, SIZE_SP[sizeLevel]);
        params.alpha = ALPHA_LEVEL[alphaLevel];
        // 锁住位置后整条歌词变成「点得穿」，不挡住下面的桌面 / 应用
        if (pref.getBoolean(KEY_LOCKED, false)) {
            params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        params.x = pref.getInt(KEY_X, -1);
        params.y = pref.getInt(KEY_Y, -1);
        if (params.x < 0 || params.y < 0) defaultPosition();
        try {
            windowManager.updateViewLayout(view, params);
        } catch (Throwable ignored) {
        }
    }

    public void resetPosition() {
        pref().edit().remove(KEY_X).remove(KEY_Y).apply();
        if (!showing || params == null || windowManager == null) return;
        defaultPosition();
        try {
            windowManager.updateViewLayout(view, params);
        } catch (Throwable ignored) {
        }
    }

    public boolean isLocked() {
        return pref().getBoolean(KEY_LOCKED, false);
    }

    private void defaultPosition() {
        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
        params.x = screenWidth / 10;
        params.y = Math.round(screenHeight * 0.72f);
    }

    private TextView buildView() {
        TextView text = new TextView(context);
        text.setTextColor(Color.WHITE);
        text.setGravity(Gravity.CENTER);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setShadowLayer(6f, 0f, 2f, 0xCC000000);
        text.setPadding(dp(18), dp(8), dp(18), dp(8));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0x66000000);
        background.setCornerRadius(dp(18));
        text.setBackground(background);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, SIZE_SP[1]);
        text.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                return handleTouch(event);
            }
        });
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
        layoutParams.gravity = Gravity.TOP | Gravity.START;
        defaultPosition(layoutParams);
        return layoutParams;
    }

    private void defaultPosition(WindowManager.LayoutParams target) {
        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
        target.x = screenWidth / 10;
        target.y = Math.round(screenHeight * 0.72f);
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

    private static int clamp(int value, int size) {
        if (value < 0) return 0;
        return Math.min(value, size - 1);
    }
}
