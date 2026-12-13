package com.github.tvbox.osc.music.dsp;

/**
 * 虚拟低音：生成缺失基频的谐波，让大脑「听到」更低的低音。
 *
 * <p>为什么不直接把 100Hz 以下推上去：手机扬声器在那个频段效率极低，
 * 推上去的功率全变成失真和发热，听感是「糊」而不是「深」。
 *
 * <p>做法：取 120Hz 以下的低频包络 → 全波整流 → 只在 80–300Hz 留二、三次谐波 →
 * 延迟 0.6ms 对齐低通的群延迟后混回干声。人耳会根据谐波间距补出基频。
 *
 * <p>强度由路由限制（外放 30%、蓝牙 60%、有线/USB 100%），叠加后的峰值交给末端限幅。
 */
public final class VirtualBassProcessor extends PcmProcessor {

    /** 谐波混入量的手感系数：1.0 太冲，0.6 在手机上刚好「更深一层」 */
    private static final float MIX_SCALE = 0.6f;
    /** 对齐二阶低通的群延迟 */
    private static final float ALIGN_MS = 0.6f;

    private volatile EffectParams params = EffectParams.IDLE;

    private Biquad lowPass = Biquad.BYPASS;
    private Biquad dcBlock = Biquad.BYPASS;
    private Biquad harmHigh = Biquad.BYPASS;
    private Biquad harmLow = Biquad.BYPASS;

    private float[] lp1 = new float[8];
    private float[] lp2 = new float[8];
    private float[] dc1 = new float[8];
    private float[] dc2 = new float[8];
    private float[] hh1 = new float[8];
    private float[] hh2 = new float[8];
    private float[] hl1 = new float[8];
    private float[] hl2 = new float[8];

    private float[] delay = new float[0];
    private int delayLen = 1;
    private int delayPos;

    private float amount;

    void setParams(EffectParams params) {
        this.params = params;
    }

    @Override
    protected void onFormatChanged(int sampleRate, int channels) {
        lowPass = Biquad.lowPass(sampleRate, 120f, 0.707f);
        dcBlock = Biquad.highPass(sampleRate, 25f, 0.707f);
        harmHigh = Biquad.highPass(sampleRate, 80f, 0.707f);
        harmLow = Biquad.lowPass(sampleRate, 300f, 0.707f);

        int size = Math.max(2, channels);
        if (lp1.length < size) {
            lp1 = new float[size];
            lp2 = new float[size];
            dc1 = new float[size];
            dc2 = new float[size];
            hh1 = new float[size];
            hh2 = new float[size];
            hl1 = new float[size];
            hl2 = new float[size];
        }
        java.util.Arrays.fill(lp1, 0f);
        java.util.Arrays.fill(lp2, 0f);
        java.util.Arrays.fill(dc1, 0f);
        java.util.Arrays.fill(dc2, 0f);
        java.util.Arrays.fill(hh1, 0f);
        java.util.Arrays.fill(hh2, 0f);
        java.util.Arrays.fill(hl1, 0f);
        java.util.Arrays.fill(hl2, 0f);

        delayLen = Math.max(1, Math.round(ALIGN_MS * sampleRate / 1000f));
        delay = new float[delayLen * Math.max(1, channels)];
        delayPos = 0;
    }

    @Override
    protected void beforeBuffer() {
        EffectParams p = params;
        amount = p.toneBypass ? 0f : p.bassAmount;
    }

    @Override
    protected float process(float sample, int channel) {
        int c = channel < lp1.length ? channel : 0;
        float x = sample;

        // 只取低频
        float xl = lowPass.b0 * x + lp1[c];
        lp1[c] = lowPass.b1 * x - lowPass.a1 * xl + lp2[c];
        lp2[c] = lowPass.b2 * x - lowPass.a2 * xl;

        // 全波整流 + 去直流，再只留 80–300Hz 的谐波
        float rect = xl < 0f ? -xl : xl;
        float dc = dcBlock.b0 * rect + dc1[c];
        dc1[c] = dcBlock.b1 * rect - dcBlock.a1 * dc + dc2[c];
        dc2[c] = dcBlock.b2 * rect - dcBlock.a2 * dc;

        float h1 = harmHigh.b0 * dc + hh1[c];
        hh1[c] = harmHigh.b1 * dc - harmHigh.a1 * h1 + hh2[c];
        hh2[c] = harmHigh.b2 * dc - harmHigh.a2 * h1;

        float h2 = harmLow.b0 * h1 + hl1[c];
        hl1[c] = harmLow.b1 * h1 - harmLow.a1 * h2 + hl2[c];
        hl2[c] = harmLow.b2 * h1 - harmLow.a2 * h2;

        // 延迟对齐：低通本身有群延迟，直接混会跟干声部分抵消
        int idx = delayPos * channels + c;
        if (idx < delay.length) {
            float delayed = delay[idx];
            delay[idx] = h2;
            h2 = delayed;
        }
        if (c == channels - 1) {
            delayPos++;
            if (delayPos >= delayLen) delayPos = 0;
        }

        return x + amount * MIX_SCALE * h2;
    }
}
