package com.github.tvbox.osc.music.dsp;

/**
 * 人声消除：只砍中置声道里「人声频段」的成分，不是整段 mid 全砍。
 *
 * <pre>
 * mid  = (L + R) / 2
 * band = 200–4000Hz 的 mid
 * L' = L - k × band,  R' = R - k × band
 * </pre>
 *
 * <p>保留低频与高频，避免整首歌变薄；k 分四档（关 / 25% / 50% / 100%）。
 * 对「人声硬居中」的混音效果好，对真立体声录音效果有限，这一点 UI 上要如实提示。
 *
 * <p>位置在立体声处理之前：展宽会把已经消掉的中间能量重新散回两侧，消音效果会打对折。
 */
public final class CenterCancelProcessor extends FrameProcessor {

    private volatile EffectParams params = EffectParams.IDLE;

    private Biquad highPass = Biquad.BYPASS;
    private Biquad lowPass = Biquad.BYPASS;
    private float hp1;
    private float hp2;
    private float lp1;
    private float lp2;

    private float k;

    void setParams(EffectParams params) {
        this.params = params;
    }

    @Override
    protected void onFormatChanged(int sampleRate, int channels) {
        highPass = Biquad.highPass(sampleRate, 200f, 0.707f);
        lowPass = Biquad.lowPass(sampleRate, 4000f, 0.707f);
        hp1 = 0f;
        hp2 = 0f;
        lp1 = 0f;
        lp2 = 0f;
    }

    @Override
    protected void beforeBuffer() {
        EffectParams p = params;
        k = p.toneBypass ? 0f : p.centerK;
    }

    @Override
    protected void processFrame(float[] frame, int channels) {
        if (channels < 2 || k <= 0f) return;
        float mid = (frame[0] + frame[1]) * 0.5f;

        float hp = highPass.b0 * mid + hp1;
        hp1 = highPass.b1 * mid - highPass.a1 * hp + hp2;
        hp2 = highPass.b2 * mid - highPass.a2 * hp;

        float band = lowPass.b0 * hp + lp1;
        lp1 = lowPass.b1 * hp - lowPass.a1 * band + lp2;
        lp2 = lowPass.b2 * hp - lowPass.a2 * band;

        frame[0] -= k * band;
        frame[1] -= k * band;
    }
}
