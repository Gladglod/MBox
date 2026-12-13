package com.github.tvbox.osc.music.dsp;

/**
 * 一次参数发布的不可变快照。
 *
 * <p>UI 线程构造完整体（含算好的双二阶系数与延迟线长度），用 {@code volatile} 引用发布；
 * 音频线程每个 buffer 取一次引用，版本没变就不做任何系数更新。
 * 这样音频回调里没有内存分配、没有锁、没有三角函数。
 *
 * <p>字段一多，构造函数参数就容易写串，所以用 {@link Builder} 组装。
 */
public final class EffectParams {

    /** 全直通：未启用音效或还没配置时的初值 */
    public static final EffectParams IDLE = new Builder().build();

    public final int version;
    /** 音色段总旁通：高通 / EQ / 低音 / 空间 / 消音 / 混响整体让位，响度与限幅不受影响 */
    public final boolean toneBypass;
    public final float preampLinear;
    public final float loudnessLinear;
    /** null 表示外放保护高通未启用 */
    public final Biquad highPass;
    /** 10 段图形 EQ，未启用时为 null */
    public final Biquad[] eqBands;
    public final boolean limiterEnabled;

    /** 虚拟低音强度 0–1 */
    public final float bassAmount;
    /** 立体声展宽 0–0.3 */
    public final float width;
    /** 交叉馈送强度 0–1，0 为关闭 */
    public final float crossfeedGain;
    /** 交叉馈送的对侧延迟，按采样率现算 */
    public final int crossfeedDelay;
    public final Biquad crossfeedLowPass;
    /** 人声消除强度 0–1 */
    public final float centerK;
    public final Biquad centerHighPass;
    public final Biquad centerLowPass;
    /** 混响干湿比 0–0.15 与衰减时间 */
    public final float reverbMix;
    public final float reverbDecay;

    private EffectParams(Builder b) {
        this.version = b.version;
        this.toneBypass = b.toneBypass;
        this.preampLinear = b.preampLinear;
        this.loudnessLinear = b.loudnessLinear;
        this.highPass = b.highPass;
        this.eqBands = b.eqBands;
        this.limiterEnabled = b.limiterEnabled;
        this.bassAmount = b.bassAmount;
        this.width = b.width;
        this.crossfeedGain = b.crossfeedGain;
        this.crossfeedDelay = b.crossfeedDelay;
        this.crossfeedLowPass = b.crossfeedLowPass;
        this.centerK = b.centerK;
        this.centerHighPass = b.centerHighPass;
        this.centerLowPass = b.centerLowPass;
        this.reverbMix = b.reverbMix;
        this.reverbDecay = b.reverbDecay;
    }

    public static final class Builder {
        public int version;
        public boolean toneBypass;
        public float preampLinear = 1f;
        public float loudnessLinear = 1f;
        public Biquad highPass;
        public Biquad[] eqBands;
        public boolean limiterEnabled = true;
        public float bassAmount;
        public float width;
        public float crossfeedGain;
        public int crossfeedDelay;
        public Biquad crossfeedLowPass;
        public float centerK;
        public Biquad centerHighPass;
        public Biquad centerLowPass;
        public float reverbMix;
        public float reverbDecay = 0.5f;

        public EffectParams build() {
            return new EffectParams(this);
        }
    }
}
