package com.github.tvbox.osc.music.dsp;

import com.github.tvbox.osc.R;

/**
 * 一条音效预设。
 *
 * <p>场景预设（通勤 / 运动 / 睡前 / 专注 / Live）是用户看得到的那一层；
 * 设备基线（外放 / 有线 / 蓝牙 / USB）是选中场景之后再叠加的修正层，
 * 两者共用这一个数据结构，靠 {@link #category} 区分。
 */
public class SoundPreset {

    public static final int CATEGORY_SCENE = 0;
    public static final int CATEGORY_DEVICE = 1;
    public static final int CATEGORY_CUSTOM = 2;
    /** 音色风格：流行 / 摇滚 / 重低音…普通用户最常用的一层 */
    public static final int CATEGORY_STYLE = 3;

    public String id;
    /** 内置预设用字符串资源，自定义预设用这里存的名字 */
    public String name;
    public int nameRes;
    /** 一句话人话描述，卡片上优先显示它；0 表示回落到 {@link #summary()} 的技术摘要 */
    public int descRes;
    public int category;
    /** 用户改过参数但没另存：UI 上要显示「已修改」 */
    public boolean modified;

    public float[] eq = new float[SoundEffectEngine.EQ_BANDS];
    /** null 表示沿用 ISO 中心频率 */
    public float[] eqFreq;
    /** null 表示沿用 Q=1.41 */
    public float[] eqQ;
    public float highPassHz;
    public float preampDb;

    /** 虚拟低音 0–1 */
    public float bass;
    /** 展宽 0–0.3 */
    public float width;
    /** 交叉馈送 0–1，0 为关闭 */
    public float crossfeed;
    /** 人声消除 0–1 */
    public float centerCancel;
    /** 混响干湿比 0–0.15 */
    public float reverbMix;
    public float reverbDecay = 0.5f;

    public SoundPreset() {
    }

    public SoundPreset(String id, int nameRes, int category) {
        this.id = id;
        this.nameRes = nameRes;
        this.category = category;
    }

    public SoundPreset copy() {
        SoundPreset p = new SoundPreset();
        p.id = id;
        p.name = name;
        p.nameRes = nameRes;
        p.descRes = descRes;
        p.category = category;
        p.modified = modified;
        p.eq = eq == null ? new float[SoundEffectEngine.EQ_BANDS] : eq.clone();
        p.eqFreq = eqFreq == null ? null : eqFreq.clone();
        p.eqQ = eqQ == null ? null : eqQ.clone();
        p.highPassHz = highPassHz;
        p.preampDb = preampDb;
        p.bass = bass;
        p.width = width;
        p.crossfeed = crossfeed;
        p.centerCancel = centerCancel;
        p.reverbMix = reverbMix;
        p.reverbDecay = reverbDecay;
        return p;
    }

    public boolean sameParams(SoundPreset other) {
        if (other == null) return false;
        if (Math.abs(highPassHz - other.highPassHz) > 0.5f) return false;
        if (Math.abs(preampDb - other.preampDb) > 0.05f) return false;
        if (Math.abs(bass - other.bass) > 0.02f) return false;
        if (Math.abs(width - other.width) > 0.02f) return false;
        if (Math.abs(crossfeed - other.crossfeed) > 0.02f) return false;
        if (Math.abs(centerCancel - other.centerCancel) > 0.02f) return false;
        if (Math.abs(reverbMix - other.reverbMix) > 0.02f) return false;
        if (Math.abs(reverbDecay - other.reverbDecay) > 0.02f) return false;
        for (int i = 0; i < SoundEffectEngine.EQ_BANDS; i++) {
            float a = eq == null ? 0f : eq[i];
            float b = other.eq == null ? 0f : other.eq[i];
            if (Math.abs(a - b) > 0.05f) return false;
            float fa = eqFreq == null ? SoundEffectEngine.EQ_FREQS[i] : eqFreq[i];
            float fb = other.eqFreq == null ? SoundEffectEngine.EQ_FREQS[i] : other.eqFreq[i];
            if (Math.abs(fa - fb) > 1f) return false;
            float qa = eqQ == null ? SoundEffectEngine.EQ_Q : eqQ[i];
            float qb = other.eqQ == null ? SoundEffectEngine.EQ_Q : other.eqQ[i];
            if (Math.abs(qa - qb) > 0.02f) return false;
        }
        return true;
    }

    /** 预设库里的一行摘要，例如「低音 +2 · 高音 +0 · 高通 90Hz」 */
    public String summary() {
        float low = 0f;
        float high = 0f;
        if (eq != null) {
            low = (eq[0] + eq[1] + eq[2]) / 3f;
            high = (eq[7] + eq[8] + eq[9]) / 3f;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("低音 ").append(formatDb(low)).append(" · 高音 ").append(formatDb(high));
        if (highPassHz > 0f) sb.append(" · 高通 ").append(Math.round(highPassHz)).append("Hz");
        if (reverbMix > 0f) sb.append(" · 空间感");
        if (bass > 0f) sb.append(" · 低音增强");
        return sb.toString();
    }

    private static String formatDb(float v) {
        String sign = v > 0.05f ? "+" : "";
        return sign + String.format(java.util.Locale.US, "%.1f", v);
    }

    public static SoundPreset flat() {
        SoundPreset p = new SoundPreset("flat", R.string.music_effect_preset_flat, CATEGORY_SCENE);
        p.crossfeed = 0f;
        return p;
    }
}
