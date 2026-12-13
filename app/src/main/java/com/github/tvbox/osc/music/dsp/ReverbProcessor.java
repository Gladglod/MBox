package com.github.tvbox.osc.music.dsp;

/**
 * Schroeder 混响：4 个梳状滤波器 + 2 个全通，只做「空间包裹感」。
 *
 * <p>播放器场景的混响不该做成 KTV 效果，所以 mix 硬上限 15%，decay 0.3–0.8s。
 * 左右声道的梳状延迟差 0.3ms，避免两声道完全相关导致能量堆在正中间。
 *
 * <p>位置在交叉馈送之后：放在之前的话，混响尾音会被交叉馈送串到另一只耳朵，
 * 空间感会变得很怪（尾音跟着头转）。
 */
public final class ReverbProcessor extends FrameProcessor {

    private static final float[] COMB_MS = {29.7f, 37.1f, 41.1f, 43.7f};
    private static final float[] ALLPASS_MS = {5.0f, 1.7f};
    /** 左右去相关的延迟差 */
    private static final float STEREO_SPREAD_MS = 0.3f;
    private static final float ALLPASS_GAIN = 0.5f;

    private volatile EffectParams params = EffectParams.IDLE;

    private final float[][] combL = new float[COMB_MS.length][];
    private final float[][] combR = new float[COMB_MS.length][];
    private final int[] combPosL = new int[COMB_MS.length];
    private final int[] combPosR = new int[COMB_MS.length];
    private final float[] combGain = new float[COMB_MS.length];

    private final float[][] apL = new float[ALLPASS_MS.length][];
    private final float[][] apR = new float[ALLPASS_MS.length][];
    private final int[] apPosL = new int[ALLPASS_MS.length];
    private final int[] apPosR = new int[ALLPASS_MS.length];

    private float mix;
    private float lastDecay = -1f;

    void setParams(EffectParams params) {
        this.params = params;
    }

    @Override
    protected void onFormatChanged(int sampleRate, int channels) {
        for (int i = 0; i < COMB_MS.length; i++) {
            int len = Math.max(1, Math.round(COMB_MS[i] * sampleRate / 1000f));
            int lenR = Math.max(1, Math.round((COMB_MS[i] + STEREO_SPREAD_MS) * sampleRate / 1000f));
            combL[i] = new float[len];
            combR[i] = new float[lenR];
            combPosL[i] = 0;
            combPosR[i] = 0;
        }
        for (int i = 0; i < ALLPASS_MS.length; i++) {
            int len = Math.max(1, Math.round(ALLPASS_MS[i] * sampleRate / 1000f));
            apL[i] = new float[len];
            apR[i] = new float[len];
            apPosL[i] = 0;
            apPosR[i] = 0;
        }
        lastDecay = -1f;
    }

    @Override
    protected void beforeBuffer() {
        EffectParams p = params;
        mix = p.toneBypass ? 0f : p.reverbMix;
        float decay = p.reverbDecay < 0.3f ? 0.3f : (p.reverbDecay > 0.8f ? 0.8f : p.reverbDecay);
        if (mix > 0f && Math.abs(decay - lastDecay) > 0.01f) {
            lastDecay = decay;
            for (int i = 0; i < COMB_MS.length; i++) {
                double d = COMB_MS[i] / 1000.0;
                combGain[i] = (float) Math.pow(10.0, -3.0 * d / decay);
            }
        }
    }

    @Override
    protected void processFrame(float[] frame, int channels) {
        if (channels < 2 || mix <= 0f) return;
        float in = (frame[0] + frame[1]) * 0.5f;

        float wetL = 0f;
        float wetR = 0f;
        for (int i = 0; i < COMB_MS.length; i++) {
            wetL += comb(combL[i], combPosL, i, in, combGain[i]);
            wetR += comb(combR[i], combPosR, i, in, combGain[i]);
        }
        wetL *= 0.25f;
        wetR *= 0.25f;

        for (int i = 0; i < ALLPASS_MS.length; i++) {
            wetL = allpass(apL[i], apPosL, i, wetL);
            wetR = allpass(apR[i], apPosR, i, wetR);
        }

        frame[0] += mix * wetL;
        frame[1] += mix * wetR;
    }

    private static float comb(float[] buf, int[] pos, int index, float in, float gain) {
        int p = pos[index];
        if (p >= buf.length) p = 0;
        float y = buf[p];
        buf[p] = in + y * gain;
        p++;
        if (p >= buf.length) p = 0;
        pos[index] = p;
        return y;
    }

    private static float allpass(float[] buf, int[] pos, int index, float in) {
        int p = pos[index];
        if (p >= buf.length) p = 0;
        float y = buf[p];
        buf[p] = in + y * ALLPASS_GAIN;
        p++;
        if (p >= buf.length) p = 0;
        pos[index] = p;
        return y - in;
    }
}
