package com.github.tvbox.osc.music.compat;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * 真实 Android 环境下的探测实现：只用 PackageManager 公开接口。
 *
 * <p>包可见性：targetSdk 已提升到 36，受 Android 11+ 包可见性过滤影响。
 * Manifest 的 &lt;queries&gt; 已声明 audio_compat_probes.json 中全部候选 action
 * 以及 android.settings.SOUND_SETTINGS；若新增探测 action，需同步补充声明，
 * 否则 resolveActivity 会一律返回 null（表现为 NOT_FOUND，不会误报支持）。
 */
public final class AndroidProbeEnvironment implements ProbeEnvironment {

    private final PackageManager pm;
    private final int sdkInt;

    public AndroidProbeEnvironment(Context context) {
        this(context == null ? null : context.getPackageManager(), Build.VERSION.SDK_INT);
    }

    AndroidProbeEnvironment(PackageManager pm, int sdkInt) {
        this.pm = pm;
        this.sdkInt = sdkInt;
    }

    @Override
    public int sdkInt() {
        return sdkInt;
    }

    @Override
    public boolean hasSystemFeature(String feature) {
        if (pm == null || feature == null || feature.isEmpty()) return false;
        try {
            return pm.hasSystemFeature(feature);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public boolean canResolveAction(String action) {
        if (pm == null || action == null || action.isEmpty()) return false;
        try {
            Intent intent = new Intent(action);
            // 与 startActivity 的隐式匹配口径保持一致：只认带 CATEGORY_DEFAULT 的入口
            return pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
