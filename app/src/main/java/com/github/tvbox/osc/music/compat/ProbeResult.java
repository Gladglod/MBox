package com.github.tvbox.osc.music.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 单个候选探测项的结果。
 *
 * <p>三态而非布尔：查不到证据只代表「没发现」，不代表设备不支持或系统没开音效；
 * 探测过程抛异常则标 UNVERIFIED，避免把探测失败误报成不支持。
 */
public final class ProbeResult {

    public enum State {
        /** 至少有一条实际证据（系统 Feature 存在或 Intent 可解析） */
        DETECTED,
        /** 所有候选都查过且均为否 */
        NOT_FOUND,
        /** 版本不满足或探测过程出错，无法判断 */
        UNVERIFIED
    }

    public final String id;
    public final String label;
    public final State state;
    /** 形如 feature:xxx / intent:xxx 的证据列表 */
    public final List<String> evidence;
    /** 实际可解析的 Intent action，供设置入口跳转按序尝试 */
    public final List<String> resolvedActions;
    public final String note;

    public ProbeResult(String id, String label, State state,
                       List<String> evidence, List<String> resolvedActions, String note) {
        this.id = id == null ? "" : id;
        this.label = label == null ? "" : label;
        this.state = state == null ? State.UNVERIFIED : state;
        this.evidence = evidence == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(evidence));
        this.resolvedActions = resolvedActions == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(resolvedActions));
        this.note = note == null ? "" : note;
    }

    public boolean isDetected() {
        return state == State.DETECTED;
    }
}
