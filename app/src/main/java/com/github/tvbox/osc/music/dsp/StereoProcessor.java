package com.github.tvbox.osc.music.dsp;

/**
 * 立体声处理：先展宽，再交叉馈送。
 *
 * <p>顺序不能反。反过来的话，交叉馈送混进来的对侧信号会被展宽再放大一次，
 * 声场会散得没有边界。
 *
 * <p>交叉馈送用 BS2B 近似：对侧信号先过 700Hz 一阶低通、延迟 260µs、再按 -g 混入。
 * 模拟的是听音箱时双耳的自然串音，长时间戴耳机听早期立体声录音不容易疲劳。
 */
public final class StereoProcessor extends FrameProcessor {

    /** BS2B 的对侧延迟 */
    private static final float CROSSFEED_DELAY_MS = 0.26f;

    private volatile EffectParams params = EffectParams.IDLE;

    private Biquad crossfeedLowPass = Biquad.BYPASS;
    private float[] lp1 = new float[2];
    private float[] lp2 = new float[2];

    private float[] ring = new float[0];
    private int ringLen = 1;
    private int ringPos;

    private float width;
    private float crossfeedGain;

    void setParams(EffectParams params) {
        this.params = params;
    }

    @Override
    protected void onFormatChanged(int sampleRate, int channels) {
        crossfeedLowPass = Biquad.lowPass(sampleRate, 700f, 0.707f);
        java.util.Arrays.fill(lp1, 0f);
        java.util.Arrays.fill(lp2, 0f);
        ringLen = Math.max(1, Math.round(CROSSFEED_DELAY_MS * sampleRate / 1000f));
        ring = new float[ringLen * 2];
        ringPos = 0;
    }

    @Override
    protected void beforeBuffer() {
        EffectParams p = params;
        if (p.toneBypass) {
            width = 0f;
            crossfeedGain = 0f;
        } else {
            width = p.width;
            crossfeedGain = p.crossfeedGain;
        }
    }

    @Override
    protected void processFrame(float[] frame, int channels) {
        if (channels < 2) return;
        float l = frame[0];
        float r = frame[1];

        // 展宽：mid 不动，只放大 side
        if (width > 0f) {
            float m = (l + r) * 0.5f;
            float s = (l - r) * 0.5f * (1f + width);
            l = m + s;
            r = m - s;
        }

        // 交叉馈送：把对侧的低频、稍晚一点、按比例混进来
        float xl = crossfeedLowPass.b0 * l + lp1[0];
        lp1[0] = crossfeedLowPass.b1 * l - crossfeedLowPass.a1 * xl + lp2[0];
        lp2[0] = crossfeedLowPass.b2 * l - crossfeedLowPass.a2 * xl;

        float xr = crossfeedLowPass.b0 * r + lp1[1];
        lp1[1] = crossfeedLowPass.b1 * r - crossfeedLowPass.a1 * xr + lp2[1];
        lp2[1] = crossfeedLowPass.b2 * r - crossfeedLowPass.a2 * xr;

        int idx = ringPos * 2;
        float delayedL = ring[idx];
        float delayedR = ring[idx + 1];
        ring[idx] = xl;
        ring[idx + 1] = xr;
        ringPos++;
        if (ringPos >= ringLen) ringPos = 0;

        if (crossfeedGain > 0f) {
            l -= crossfeedGain * delayedR;
            r -= crossfeedGain * delayedL;
        }

        frame[0] = l;
        frame[1] = r;
    }
}
