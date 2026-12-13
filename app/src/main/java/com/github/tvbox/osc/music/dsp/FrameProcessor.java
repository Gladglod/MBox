package com.github.tvbox.osc.music.dsp;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.audio.AudioProcessor.AudioFormat;
import com.google.android.exoplayer2.audio.AudioProcessor.UnhandledAudioFormatException;
import com.google.android.exoplayer2.audio.BaseAudioProcessor;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/**
 * 按帧处理的 processor 外壳。
 *
 * <p>立体声处理（展宽 / 交叉馈送）、人声消除、混响都必须同时看到左右两个采样：
 * 左右各自算各自的会让声像左右晃，中置消除更是压根做不了。
 */
abstract class FrameProcessor extends BaseAudioProcessor {

    protected int sampleRate;
    protected int channels = 2;
    protected boolean isFloat;

    private float[] frame = new float[8];

    @Override
    protected AudioFormat onConfigure(AudioFormat inputAudioFormat) throws UnhandledAudioFormatException {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT
                && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            throw new UnhandledAudioFormatException(inputAudioFormat);
        }
        this.sampleRate = inputAudioFormat.sampleRate;
        this.channels = inputAudioFormat.channelCount;
        this.isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT;
        if (frame.length < channels) frame = new float[channels];
        onFormatChanged(sampleRate, channels);
        return inputAudioFormat;
    }

    /** 采样率或声道数变化时重建状态；此时允许做三角运算 */
    protected void onFormatChanged(int sampleRate, int channels) {
    }

    /** 每个 buffer 处理前调用一次，在这里取参数快照 */
    protected void beforeBuffer() {
    }

    /** 就地处理一帧；超过 2 声道时只处理前两个，其余原样透传 */
    protected abstract void processFrame(float[] frame, int channels);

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
        int ch = Math.max(1, channels);
        int frames = size / (ch * (isFloat ? 4 : 2));
        FloatBuffer fin = isFloat ? inputBuffer.asFloatBuffer() : null;
        ShortBuffer sin = isFloat ? null : inputBuffer.asShortBuffer();

        for (int f = 0; f < frames; f++) {
            for (int c = 0; c < ch; c++) {
                frame[c] = isFloat ? fin.get() : sin.get() / 32768f;
            }
            processFrame(frame, ch);
            for (int c = 0; c < ch; c++) {
                float v = frame[c];
                if (v != v) v = 0f;
                if (isFloat) {
                    out.putFloat(v);
                } else {
                    int iv = Math.round(v * 32768f);
                    if (iv > 32767) iv = 32767;
                    else if (iv < -32768) iv = -32768;
                    out.putShort((short) iv);
                }
            }
        }
        inputBuffer.position(limit);
        out.flip();
    }

    static float smoothingCoef(float ms, int fs) {
        return PcmProcessor.smoothingCoef(ms, fs);
    }
}
