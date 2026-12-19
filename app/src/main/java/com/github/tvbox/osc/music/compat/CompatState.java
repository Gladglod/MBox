package com.github.tvbox.osc.music.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 兼容层状态快照（不可变），UI 只读这一份，避免直接触碰探测/会话内部状态。
 */
public final class CompatState {

    /** 厂商音效是否真正启用没有公开 API 可读，恒为未知 */
    public static final int VENDOR_EFFECT_ACTIVE_UNKNOWN = 0;

    public final boolean compatEnabled;
    public final boolean sessionReady;
    public final boolean sessionAppOwned;
    public final int sessionId;
    public final String sessionDetail;
    public final boolean spatializerActive;
    public final boolean standardSettingsResolvable;
    public final List<ProbeResult> probes;
    public final boolean vendorEntryDetected;
    public final int vendorEffectActive;
    public final String lastError;
    public final long timestampMs;

    public CompatState(boolean compatEnabled,
                       boolean sessionReady,
                       boolean sessionAppOwned,
                       int sessionId,
                       String sessionDetail,
                       boolean spatializerActive,
                       boolean standardSettingsResolvable,
                       List<ProbeResult> probes,
                       String lastError,
                       long timestampMs) {
        this.compatEnabled = compatEnabled;
        this.sessionReady = sessionReady;
        this.sessionAppOwned = sessionAppOwned;
        this.sessionId = sessionId;
        this.sessionDetail = sessionDetail == null ? "" : sessionDetail;
        this.spatializerActive = spatializerActive;
        this.standardSettingsResolvable = standardSettingsResolvable;
        this.probes = probes == null
                ? Collections.<ProbeResult>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(probes));
        boolean detected = false;
        for (ProbeResult r : this.probes) {
            if (r != null && r.isDetected()) {
                detected = true;
                break;
            }
        }
        this.vendorEntryDetected = detected;
        this.vendorEffectActive = VENDOR_EFFECT_ACTIVE_UNKNOWN;
        this.lastError = lastError == null ? "" : lastError;
        this.timestampMs = timestampMs;
    }

    public static CompatState initial() {
        return new CompatState(true, false, false, 0, "idle", false, false,
                null, "", 0L);
    }

    /** 已检测到证据的候选入口名称，用顿号连接；没有则返回空串 */
    public String detectedLabels() {
        StringBuilder sb = new StringBuilder();
        for (ProbeResult r : probes) {
            if (r == null || !r.isDetected()) continue;
            if (sb.length() > 0) sb.append("、");
            sb.append(r.label);
        }
        return sb.toString();
    }
}
