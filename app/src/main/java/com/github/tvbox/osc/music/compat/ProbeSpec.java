package com.github.tvbox.osc.music.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 候选探测项：描述「去哪里找证据」，不预设任何品牌一定支持某种音效。
 *
 * <p>数据来自 {@code assets/audio_compat_probes.json}，每一项都只是候选：
 * 只有运行时真的查到系统 Feature 或 Intent 可解析，才算 DETECTED。
 */
public final class ProbeSpec {

    public final String id;
    public final String label;
    public final int minApi;
    public final List<String> features;
    public final List<String> intentActions;

    public ProbeSpec(String id, String label, int minApi,
                     List<String> features, List<String> intentActions) {
        this.id = id == null ? "" : id;
        this.label = label == null ? "" : label;
        this.minApi = minApi;
        this.features = features == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(features));
        this.intentActions = intentActions == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(intentActions));
    }

    static final class Dto {
        String id;
        String label;
        int minApi;
        List<String> features;
        List<String> intentActions;
    }

    static final class RootDto {
        int version;
        String note;
        List<Dto> probes;
    }

    /**
     * 解析配置表。格式错误或条目缺少 id 时跳过该条，不抛异常，保证降级可用。
     * 使用 Gson（纯 Java），使解析逻辑可在 JVM 单测中直接验证。
     */
    public static List<ProbeSpec> parseList(String json) {
        if (json == null || json.trim().isEmpty()) return Collections.emptyList();
        try {
            RootDto root = new com.google.gson.Gson().fromJson(json, RootDto.class);
            if (root == null || root.probes == null || root.probes.isEmpty()) {
                return Collections.emptyList();
            }
            List<ProbeSpec> out = new ArrayList<>();
            for (Dto d : root.probes) {
                if (d == null || d.id == null || d.id.trim().isEmpty()) continue;
                String label = d.label == null || d.label.trim().isEmpty() ? d.id : d.label;
                out.add(new ProbeSpec(d.id.trim(), label, d.minApi <= 0 ? 23 : d.minApi,
                        d.features, d.intentActions));
            }
            return Collections.unmodifiableList(out);
        } catch (Throwable t) {
            AudioCompatLog.e("parse probe table failed", t);
            return Collections.emptyList();
        }
    }
}
