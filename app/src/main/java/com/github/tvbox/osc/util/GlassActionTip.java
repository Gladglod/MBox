package com.github.tvbox.osc.util;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.ui.widget.GlassSurface;

/**
 * iOS 玻璃质感的动作胶囊：常驻在内容右下角偏上处，持续数秒自动消失，
 * 点按立即执行附带动作。用于「已自动跳过片头 · 点按撤销」这类
 * 需要用户来得及做选择的临时按钮（与 {@link GlassTip} 同一套玻璃画法）。
 */
public final class GlassActionTip {

    /** 胶囊停留时长：5 秒（撤销类操作要给用户足够反应时间） */
    private static final long DURATION_MS = 5000;

    /** 提示 active 期间的全局引用，用完置空 */
    private static View sActiveTip;
    private static Runnable sHideRun;

    private GlassActionTip() {
    }

    /**
     * 在右下角偏上处显示一枚玻璃动作胶囊（锚定整个页面）。
     */
    public static void show(Context context, CharSequence text, final Runnable onAction) {
        show(context, text, onAction, null);
    }

    /**
     * 显示一枚玻璃动作胶囊。
     *
     * @param anchor   定位锚点：不为空时贴着它自己的右下角（例如竖屏播放时的视频画面），
     *                 为空时按旧逻辑挂在整个页面右下角偏上处
     * @param text     提示文案（同时也是点按目标）
     * @param onAction 点按胶囊后执行的动作（撤销等）
     */
    public static void show(Context context, CharSequence text, final Runnable onAction, final View anchor) {
        Activity activity = findActivity(context);
        if (activity == null || text == null) return;
        final ViewGroup content = (ViewGroup) activity.findViewById(android.R.id.content);
        if (content == null) return;

        // 同一时刻只留一枚：直接撤掉旧的（连同其延迟隐藏回调）
        dismiss();

        final TextView tip = (TextView) LayoutInflater.from(activity)
                .inflate(R.layout.view_glass_tip, content, false);
        tip.setText(text);
        // 底层材质统一为 GlassSurface.toast（日/夜半透明玻璃 + 主题色薄描边 + 顶部高光）
        tip.setBackground(GlassSurface.toast(activity));
        // 压住内容、可点按
        tip.setClickable(true);
        tip.setFocusable(true);
        try {
            // 按压涟漪跟随日夜间：夜间浅白、日间浅灰
            Drawable bg = tip.getBackground();
            tip.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(ThemeUtil.isNight(activity) ? 0x1AFFFFFF : 0x14000000), bg, bg));
        } catch (Throwable ignored) {
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (anchor != null && anchor.getWidth() > 0 && anchor.getHeight() > 0) {
            // 先量出胶囊自身尺寸，再按「锚点右下角内收」计算坐标：
            // 竖屏时视频只占页面上半部分，锚定整页会落到封面列表上，位置就错了
            tip.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            int tipW = tip.getMeasuredWidth();
            int tipH = tip.getMeasuredHeight();
            int[] aLoc = new int[2];
            anchor.getLocationOnScreen(aLoc);
            int[] cLoc = new int[2];
            content.getLocationOnScreen(cLoc);
            int pad = (int) dp(activity, 16);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.leftMargin = Math.max((int) dp(activity, 12),
                    aLoc[0] - cLoc[0] + anchor.getWidth() - pad - tipW);
            lp.topMargin = Math.max((int) dp(activity, 12),
                    aLoc[1] - cLoc[1] + anchor.getHeight() - pad - tipH);
        } else {
            lp.gravity = Gravity.BOTTOM | Gravity.END;
            // 右下角偏上：避开控制器进度条区域
            lp.bottomMargin = (int) dp(activity, 132);
            lp.rightMargin = (int) dp(activity, 24);
        }
        content.addView(tip, lp);

        tip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
                if (onAction != null) onAction.run();
            }
        });

        // 入场：自右侧轻滑入 + 玻璃胶囊弹出
        tip.setAlpha(0f);
        tip.setTranslationX(dp(tip.getContext(), 24));
        tip.setScaleX(0.9f);
        tip.setScaleY(0.9f);
        tip.animate().alpha(1f).translationX(0f).scaleX(1f).scaleY(1f)
                .setDuration(MotionTokens.durationMedium(tip.getContext()))
                .setInterpolator(new OvershootInterpolator(1.4f)).start();

        // 延迟淡出后移除
        sHideRun = new Runnable() {
            @Override
            public void run() {
                if (tip.getParent() == null) return;
                tip.animate().cancel();
                tip.animate().alpha(0f).translationX(dp(tip.getContext(), 24))
                        .setDuration(MotionTokens.durationShort(tip.getContext()))
                        .setInterpolator(new DecelerateInterpolator())
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                ViewGroup parent = (ViewGroup) tip.getParent();
                                if (parent != null) parent.removeView(tip);
                                if (sActiveTip == tip) {
                                    sActiveTip = null;
                                    sHideRun = null;
                                }
                            }
                        }).start();
            }
        };
        sActiveTip = tip;
        tip.postDelayed(sHideRun, DURATION_MS);
    }

    /** 撤掉当前展示中的动作胶囊（连同延迟隐藏回调） */
    public static void dismiss() {
        if (sActiveTip != null) {
            if (sHideRun != null) sActiveTip.removeCallbacks(sHideRun);
            sActiveTip.animate().cancel();
            ViewGroup oldParent = (ViewGroup) sActiveTip.getParent();
            if (oldParent != null) oldParent.removeView(sActiveTip);
            sActiveTip = null;
            sHideRun = null;
        }
    }

    /** Context / ContextThemeWrapper / ContextWrapper 层层解包，找到宿主 Activity */
    private static Activity findActivity(Context context) {
        Context ctx = context;
        while (ctx != null) {
            if (ctx instanceof Activity) return (Activity) ctx;
            if (ctx instanceof ContextWrapper) {
                ctx = ((ContextWrapper) ctx).getBaseContext();
            } else {
                ctx = null;
            }
        }
        return null;
    }

    private static float dp(Context context, float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }
}
