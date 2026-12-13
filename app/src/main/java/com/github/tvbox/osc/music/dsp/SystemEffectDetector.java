package com.github.tvbox.osc.music.dsp;

import android.content.Context;
import android.media.AudioManager;
import android.media.Spatializer;
import android.os.Build;

/**
 * 系统音效探测。
 *
 * <p>新机型普遍自带 Dolby Atmos / DTS / 空间音频，这类处理挂在系统链路下游，
 * 音色往往比软件 EQ 更贴合本机扬声器或耳机。这里只判断「系统是否已经在做空间处理」，
 * 判到就让软件音效退到直通，不跟系统抢音色。
 *
 * <p>唯一可靠的公开信号是 API 32 的 {@link Spatializer#isEnabled()}：
 * {@code AudioEffect.queryEffects()} 只能枚举「系统提供哪些效果类型」，拿不到
 * 「当前启用了哪些」，厂商 UUID 还得逐个适配，所以只当提示用，不当自动旁通依据。
 */
public final class SystemEffectDetector {

    public static final class Result {
        public final boolean active;
        public final String source;

        Result(boolean active, String source) {
            this.active = active;
            this.source = source;
        }
    }

    private static final Result NONE = new Result(false, "");

    private SystemEffectDetector() {
    }

    public static Result detect(Context context) {
        if (Build.VERSION.SDK_INT < 32) return NONE;
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return NONE;
            Spatializer spatializer = am.getSpatializer();
            if (spatializer != null && spatializer.isAvailable() && spatializer.isEnabled()) {
                return new Result(true, "spatial");
            }
        } catch (Throwable ignored) {
            // 部分机型 Spatializer 实现会抛异常，按「没有系统音效」处理
        }
        return NONE;
    }
}
