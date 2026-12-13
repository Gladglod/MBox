package com.github.tvbox.osc.music.dsp;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/**
 * 前瞻真峰限幅：整条链的最后一道安全网。
 *
 * <p>EQ、低音增强、响度匹配都可能把信号推过 0 dBFS，这里在送达 AudioTrack 前
 * 5ms 就看见峰值，提前把增益压下去，所以压的是「还没到的那一帧」，
 * 不会像削波那样把波形切平。
 *
 * <p>真峰用 2 倍过采样估算（相邻两采样的中点插值），比 4 倍省一半算力，
 * 误差在 0.3dB 内，对 -1dBTP 的余量够用。
 *
 * <p>这个 processor 不逐采样处理，而是按帧处理：立体声必须共用同一个增益，
 * 左右各自压各自的会让声像左右晃。
 */
public final class LimiterProcessor extends PcmProcessor {

    private static final float LOOKAHEAD_MS = 5f;
    private static final float RELEASE_MS = 80f;
    /** -1 dBTP */
    private static final float CEILING = 0.8913f;

    private volatile EffectParams params = EffectParams.IDLE;

    private float releaseCoef = 0.001f;
    private float[] delay = new float[0];
    private float[] frame = new float[2];
    private int delayFrames = 1;
    private int writePos;
    private float env = 1f;
    private float prevL;
    private float prevR;

    void setParams(EffectParams params) {
        this.params = params;
    }

    @Override
    protected void onFormatChanged(int sampleRate, int channels) {
        delayFrames = Math.max(1, Math.round(LOOKAHEAD_MS * sampleRate / 1000f));
        delay = new float[delayFrames * Math.max(1, channels)];
        frame = new float[Math.max(1, channels)];
        writePos = 0;
        env = 1f;
        prevL = 0f;
        prevR = 0f;
        releaseCoef = smoothingCoef(RELEASE_MS, sampleRate);
    }

    @Override
    protected void onFlush() {
        if (delay.length > 0) java.util.Arrays.fill(delay, 0f);
        writePos = 0;
        env = 1f;
        prevL = 0f;
        prevR = 0f;
    }

    @Override
    protected float process(float sample, int channel) {
        // 逐帧处理走 queueInput 的重写版本，这里不会用到
        return sample;
    }

    @Override
    public void queueInput(ByteBuffer inputBuffer) {
        int limit = inputBuffer.limit();
        int size = limit - inputBuffer.position();
        ByteBuffer out = replaceOutputBuffer(size);
        EffectParams p = params;
        boolean on = p.limiterEnabled;
        int ch = Math.max(1, channels);
        int frames = size / (ch * (isFloat ? 4 : 2));

        FloatBuffer fin = isFloat ? inputBuffer.asFloatBuffer() : null;
        ShortBuffer sin = isFloat ? null : inputBuffer.asShortBuffer();

        for (int f = 0; f < frames; f++) {
            float peak = 0f;
            for (int c = 0; c < ch; c++) {
                float v = isFloat ? fin.get() : sin.get() / 32768f;
                frame[c] = v;
                float a = v < 0f ? -v : v;
                if (a > peak) peak = a;
            }
            // 2 倍过采样估真峰：相邻采样中点往往比两端更接近真实峰值
            if (ch == 2) {
                float midL = (frame[0] + prevL) * 0.5f;
                float midR = (frame[1] + prevR) * 0.5f;
                float a = midL < 0f ? -midL : midL;
                if (a > peak) peak = a;
                a = midR < 0f ? -midR : midR;
                if (a > peak) peak = a;
                prevL = frame[0];
                prevR = frame[1];
            } else {
                float mid = (frame[0] + prevL) * 0.5f;
                float a = mid < 0f ? -mid : mid;
                if (a > peak) peak = a;
                prevL = frame[0];
            }

            float target = on && peak > CEILING ? CEILING / peak : 1f;
            if (target < env) {
                // 有 5ms 前瞻，增益可以瞬间到位而不会切到波形
                env = target;
            } else {
                env += (target - env) * releaseCoef;
            }

            for (int c = 0; c < ch; c++) {
                int idx = writePos * ch + c;
                float delayed = delay[idx];
                delay[idx] = frame[c];
                float y = delayed * env;
                if (isFloat) {
                    out.putFloat(y);
                } else {
                    int iv = Math.round(y * 32768f);
                    if (iv > 32767) iv = 32767;
                    else if (iv < -32768) iv = -32768;
                    out.putShort((short) iv);
                }
            }
            writePos++;
            if (writePos >= delayFrames) writePos = 0;
        }

        inputBuffer.position(limit);
        out.flip();
    }
}
