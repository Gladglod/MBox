package com.github.tvbox.osc.music.dsp;

/**
 * 电平节点：预增益 × 响度匹配增益 × 淡入淡出。
 *
 * <p>所有增益都做指数逼近（响度 150ms、淡入淡出 20ms），因此：
 * 切歌不会「突然变大」、暂停不会「啪」一下、拖响度目标也不会出现台阶噪声。
 * 这里不碰音色，所以 {@code toneBypass} 对它无效——系统音效接管时它照样工作。
 */
public final class GainProcessor extends PcmProcessor {

    private static final float FADE_MS = 20f;
    private static final float GAIN_MS = 150f;

    private final SoundEffectEngine engine;

    private volatile EffectParams params = EffectParams.IDLE;
    private volatile float fadeTarget = 1f;

    private float curFade = 1f;
    private float curPreamp = 1f;
    private float curLoudness = 1f;
    private float fadeCoef = 0.01f;
    private float gainCoef = 0.001f;

    // 每个 buffer 开头刷一次，避免逐采样读 volatile
    private float tPreamp = 1f;
    private float tLoudness = 1f;
    private float tFade = 1f;

    GainProcessor(SoundEffectEngine engine) {
        this.engine = engine;
    }

    void setParams(EffectParams params) {
        this.params = params;
    }

    void setFade(float value) {
        this.fadeTarget = value < 0f ? 0f : (value > 1f ? 1f : value);
    }

    float getFade() {
        return fadeTarget;
    }

    @Override
    protected void onFormatChanged(int sampleRate, int channels) {
        fadeCoef = smoothingCoef(FADE_MS, sampleRate);
        gainCoef = smoothingCoef(GAIN_MS, sampleRate);
        EffectParams p = params;
        // 新格式第一帧从静音淡入会更难听，直接对齐到当前目标
        curFade = fadeTarget;
        curPreamp = p.preampLinear;
        curLoudness = p.loudnessLinear;
        engine.onAudioFormat(sampleRate, channels);
    }

    @Override
    protected void beforeBuffer() {
        EffectParams p = params;
        tPreamp = p.preampLinear;
        tLoudness = p.loudnessLinear;
        tFade = fadeTarget;
    }

    @Override
    protected float process(float sample, int channel) {
        curFade += (tFade - curFade) * fadeCoef;
        curPreamp += (tPreamp - curPreamp) * gainCoef;
        curLoudness += (tLoudness - curLoudness) * gainCoef;
        return sample * curPreamp * curLoudness * curFade;
    }
}
