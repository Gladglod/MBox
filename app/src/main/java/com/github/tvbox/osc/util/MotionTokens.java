package com.github.tvbox.osc.util;

import android.content.Context;
import android.util.TypedValue;

import com.github.tvbox.osc.R;

/**
 * S1b 动效 token 读取器：时长（integer）与弹簧/缩放参数（float dimen）。
 * 业务与自定义 View 统一从这里取值，不再散落硬编码字面量。
 */
public final class MotionTokens {

    private MotionTokens() {
    }

    public static int durationShort(Context context) {
        return context.getResources().getInteger(R.integer.motion_duration_short);
    }

    public static int durationMedium(Context context) {
        return context.getResources().getInteger(R.integer.motion_duration_medium);
    }

    public static int durationLong(Context context) {
        return context.getResources().getInteger(R.integer.motion_duration_long);
    }

    public static int staggerMs(Context context) {
        return context.getResources().getInteger(R.integer.motion_stagger_ms);
    }

    public static float springDamping(Context context) {
        return floatRes(context, R.dimen.motion_spring_damping, 0.85f);
    }

    public static float springStiffness(Context context) {
        return floatRes(context, R.dimen.motion_spring_stiffness, 300f);
    }

    public static float indicatorDamping(Context context) {
        return floatRes(context, R.dimen.motion_indicator_damping, 0.75f);
    }

    public static float indicatorStiffness(Context context) {
        return floatRes(context, R.dimen.motion_indicator_stiffness, 400f);
    }

    public static float pressScale(Context context) {
        return floatRes(context, R.dimen.motion_press_scale, 0.97f);
    }

    public static float pressStiffness(Context context) {
        return floatRes(context, R.dimen.motion_press_stiffness, 500f);
    }

    private static float floatRes(Context context, int resId, float fallback) {
        try {
            TypedValue tv = new TypedValue();
            context.getResources().getValue(resId, tv, true);
            if (tv.type == TypedValue.TYPE_FLOAT) {
                return tv.getFloat();
            }
        } catch (Throwable ignored) {
            // 降级到默认值
        }
        return fallback;
    }
}
