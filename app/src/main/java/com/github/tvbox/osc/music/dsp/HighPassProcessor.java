package com.github.tvbox.osc.music.dsp;

/**
 * 设备保护高通：外放路径砍掉扬声器放不出来的超低频。
 *
 * <p>放在 EQ 之前——先把无效频段滤掉，EQ 的低频提升才不会把功率全烧在
 * 扬声器根本推不动的频段上。外放时由设备基线给出 60–120Hz，其它路由默认关。
 */
public final class HighPassProcessor extends PcmProcessor {

    private volatile EffectParams params = EffectParams.IDLE;

    private Biquad biquad = Biquad.BYPASS;
    private float[] s1 = new float[2];
    private float[] s2 = new float[2];
    private final ToneMix mix = new ToneMix();

    void setParams(EffectParams params) {
        this.params = params;
    }

    @Override
    protected void onFormatChanged(int sampleRate, int channels) {
        if (s1.length < channels) {
            s1 = new float[channels];
            s2 = new float[channels];
        }
        java.util.Arrays.fill(s1, 0f);
        java.util.Arrays.fill(s2, 0f);
        mix.configure(sampleRate);
    }

    @Override
    protected void beforeBuffer() {
        EffectParams p = params;
        boolean usable = p.highPass != null;
        biquad = usable ? p.highPass : Biquad.BYPASS;
        mix.setTarget(usable && !p.toneBypass ? 1f : 0f);
    }

    @Override
    protected float process(float sample, int channel) {
        int c = channel < s1.length ? channel : 0;
        float dry = sample;
        float y = biquad.b0 * dry + s1[c];
        s1[c] = biquad.b1 * dry - biquad.a1 * y + s2[c];
        s2[c] = biquad.b2 * dry - biquad.a2 * y;
        float m = mix.next();
        return dry + (y - dry) * m;
    }
}
