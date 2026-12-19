package com.github.tvbox.osc.music.compat;

import android.app.Activity;
import android.content.Intent;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 系统音效设置导航：优先尝试探测到可解析的候选入口，失败逐级回退到标准声音设置。
 * 不硬编码「某品牌设置页一定存在」，只使用运行时 resolve 成功的 action。
 */
public final class SystemSettingsNavigator {

    private SystemSettingsNavigator() {
    }

    /** 纯逻辑：按序整理可尝试的 action（候选入口在前，标准入口兜底），去重 */
    public static List<String> planActions(List<ProbeResult> probes, boolean standardResolvable) {
        Set<String> ordered = new LinkedHashSet<>();
        if (probes != null) {
            for (ProbeResult r : probes) {
                if (r == null || !r.isDetected()) continue;
                for (String action : r.resolvedActions) {
                    if (action != null && !action.isEmpty()) ordered.add(action);
                }
            }
        }
        if (standardResolvable) ordered.add(Settings.ACTION_SOUND_SETTINGS);
        return new ArrayList<>(ordered);
    }

    /**
     * 打开系统音效设置。
     *
     * @return true 表示成功启动某个设置页；false 表示全部失败（调用方负责提示用户手动前往）
     */
    public static boolean open(Activity activity, List<ProbeResult> probes) {
        if (activity == null) return false;
        boolean standardResolvable = false;
        try {
            standardResolvable = new AndroidProbeEnvironment(activity)
                    .canResolveAction(Settings.ACTION_SOUND_SETTINGS);
        } catch (Throwable t) {
            AudioCompatLog.e("probe standard sound settings failed", t);
        }
        List<String> actions = planActions(probes, standardResolvable);
        if (actions.isEmpty()) {
            // 极少数环境连标准入口都查不到，仍直接尝试一次标准 action
            actions.add(Settings.ACTION_SOUND_SETTINGS);
        }
        for (String action : actions) {
            try {
                Intent intent = new Intent(action);
                activity.startActivity(intent);
                boolean vendorFirst = !Settings.ACTION_SOUND_SETTINGS.equals(action);
                AudioCompatLog.i("open sound settings ok action=" + action
                        + " vendorEntry=" + vendorFirst);
                return true;
            } catch (Throwable t) {
                AudioCompatLog.e("open sound settings failed action=" + action, t);
            }
        }
        AudioCompatLog.e("open sound settings failed: all actions rejected", null);
        return false;
    }
}
