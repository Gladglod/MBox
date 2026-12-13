package com.github.tvbox.osc.music.dsp;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.audio.AudioProcessor.AudioFormat;
import com.google.android.exoplayer2.audio.AudioProcessor.UnhandledAudioFormatException;
import com.google.android.exoplayer2.audio.BaseAudioProcessor;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/**
 * 采样级处理器的公共外壳：只做格式判定与 16bit / float 两种 PCM 的搬运，
 * 子类实现 {@link #process(float, int)} 即可。
 *
 * <p>为什么要兼容 16bit：{@code setEnableFloatOutput(true)} 在 API 21 以下不生效，
 * 而且浮点转换在 sink 内部的位置不是契约，processor 自己判一次编码最稳。
 */
abstract class PcmProcessor extends BaseAudioProcessor {

    protected int sampleRate;
    protected int channels = 2;
    protected boolean isFloat;

    @Override
    protected AudioFormat onConfigure(AudioFormat inputAudioFormat) throws UnhandledAudioFormatException {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT
                && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw new UnhandledAudioFormatException(inputAudioFormat);
        }
        this.sampleRate = inputAudioFormat.sampleRate;
        this.channels = inputAudioFormat.channelCount;
        this.isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT;
        onFormatChanged(sampleRate, channels);
        return inputAudioFormat;
    }

    /** 采样率或声道数变化时重建状态；此时允许做三角运算 */
    protected void onFormatChanged(int sampleRate, int channels) {
    }

    /** 每个 buffer 处理前调用一次：在这里取参数快照，避免逐采样读 volatile */
    protected void beforeBuffer() {
    }

    /** 处理单个采样，返回写回的值；禁止在这里分配内存 */
    protected abstract float process(float sample, int channel);

    @Override
    public boolean isActive() {
        return true;
    }

    @Override
    public void queueInput(ByteBuffer inputBuffer) {
        int limit = inputBuffer.limit();
        int size = limit - inputBuffer.position();
        ByteBuffer out = replaceOutputBuffer(size);
        beforeBuffer();
        int ch = 0;
        if (isFloat) {
            FloatBuffer in = inputBuffer.asFloatBuffer();
            int count = size / 4;
            for (int i = 0; i < count; i++) {
                float y = process(in.get(), ch);
                if (y != y) y = 0f;
                out.putFloat(y);
                if (++ch == channels) ch = 0;
            }
        } else {
            ShortBuffer in = inputBuffer.asShortBuffer();
            int count = size / 2;
            for (int i = 0; i < count; i++) {
                float y = process(in.get() / 32768f, ch);
                if (y != y) y = 0f;
                int v = Math.round(y * 32768f);
                if (v > 32767) v = 32767;
                else if (v < -32768) v = -32768;
                out.putShort((short) v);
                if (++ch == channels) ch = 0;
            }
        }
        inputBuffer.position(limit);
        out.flip();
    }

    /** 指数逼近系数：{@code ms} 时间常数在 {@code fs} 下每采样的接近比例 */
    static float smoothingCoef(float ms, int fs) {
        if (ms <= 0f || fs <= 0) return 1f;
        return (float) (1.0 - Math.exp(-1000.0 / (ms * fs)));
    }
}
