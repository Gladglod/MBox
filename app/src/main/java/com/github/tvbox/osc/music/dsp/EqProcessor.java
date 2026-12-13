package com.github.tvbox.osc.music.dsp;

import java.util.Arrays;

/**
 * 10 段图形 EQ，参数模式共用同一内核——区别只在 UI 是否允许改频率与 Q。
 *
 * <p>每段一个 peaking 双二阶，转置直接 II 型，状态按「段 × 声道」铺平存放。
 * 系数由引擎在 UI 线程算好放进快照，这里只做乘加。
 */
public final class EqProcessor extends PcmProcessor {

    private volatile EffectParams params = EffectParams.IDLE;

    private Biquad[] bands;
    private int bandCount;
    private float[] s1 = new float[0];
    private float[] s2 = new float[0];
    private final ToneMix mix = new ToneMix();

    void setParams(EffectParams params) {
        this.params = params;
    }

    @Override
    protected void onFormatChanged(int sampleRate, int channels) {
        int size = SoundEffectEngine.EQ_BANDS * channels;
        if (s1.length < size) {
            s1 = new float[size];
            s2 = new float[size];
        }
        Arrays.fill(s1, 0f);
        Arrays.fill(s2, 0f);
        mix.configure(sampleRate);
    }

    @Override
    protected void beforeBuffer() {
        EffectParams p = params;
        bands = p.eqBands;
        bandCount = bands == null ? 0 : bands.length;
        mix.setTarget(bandCount > 0 && !p.toneBypass ? 1f : 0f);
    }

    @Override
    protected float process(float sample, int channel) {
        float y = sample;
        if (bandCount > 0) {
            for (int b = 0; b < bandCount; b++) {
                int idx = b * channels + channel;
                if (idx >= s1.length) break;
                Biquad bq = bands[b];
                float x = y;
                float out = bq.b0 * x + s1[idx];
                s1[idx] = bq.b1 * x - bq.a1 * out + s2[idx];
                s2[idx] = bq.b2 * x - bq.a2 * out;
                y = out;
            }
        }
        float m = mix.next();
        return sample + (y - sample) * m;
    }
}
