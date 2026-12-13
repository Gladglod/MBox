package com.github.tvbox.osc.music.dsp;

/**
 * 音色段的总旁通渐变。
 *
 * <p>旁通不是「逐个关七个 processor」，而是一个 0→1 的干湿混合量：
 * 音色段整体在 20ms 内退到干声，回来时同样平滑。这样只有一次渐变，
 * 不会出现七条独立斜坡互相错位导致的咔嗒。
 */
final class ToneMix {

    private static final float RAMP_MS = 20f;

    private float mix = 1f;
    private float target = 1f;
    private float coef = 0.01f;

    void configure(int sampleRate) {
        coef = PcmProcessor.smoothingCoef(RAMP_MS, sampleRate);
    }

    void setTarget(float value) {
        target = value < 0f ? 0f : (value > 1f ? 1f : value);
    }

    /** 复位到目标值，避免 flush 后从 0 慢慢爬回来 */
    void snap() {
        mix = target;
    }

    float next() {
        mix += (target - mix) * coef;
        return mix;
    }
}
