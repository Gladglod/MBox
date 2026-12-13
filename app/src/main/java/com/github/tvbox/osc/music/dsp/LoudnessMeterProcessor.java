package com.github.tvbox.osc.music.dsp;

/**
 * 响度测量：K 加权后统计 3 秒窗的均方值，交给引擎换算成 LUFS。
 *
 * <p>这是「两段式」响度匹配的第一段。流媒体曲目没有本地文件可以预扫，
 * 所以只能边播边测：首次播放不做增益调整，测出结果缓存下来，第二次起直接读缓存。
 *
 * <p>为了不在音频回调里算对数，这里只输出均方值，log10 在 UI 线程做。
 */
public final class LoudnessMeterProcessor extends PcmProcessor {

    /** 报告窗口长度；3 秒足够稳，又不会让第一遍听感飘太久 */
    private static final float WINDOW_SEC = 3f;

    public interface Listener {
        /** 在音频线程回调，只允许投递，不允许直接改 UI */
        void onBlockEnergy(double meanSquare);
    }

    private volatile Listener listener;
    private volatile boolean enabled = true;
    private volatile boolean resetPending;

    private Biquad shelf = Biquad.BYPASS;
    private Biquad highPass = Biquad.BYPASS;
    private float[] shelfS1 = new float[2];
    private float[] shelfS2 = new float[2];
    private float[] hpS1 = new float[2];
    private float[] hpS2 = new float[2];

    private double sumSq;
    private int frames;
    private int windowFrames = 1;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void resetWindow() {
        resetPending = true;
    }

    @Override
    protected void onFormatChanged(int sampleRate, int channels) {
        // BS.1770 的两级计权：1681.97Hz +4dB 高架，38.13Hz 高通
        shelf = Biquad.highShelf(sampleRate, 1681.97f, 4f, 0.7071f);
        highPass = Biquad.highPass(sampleRate, 38.13f, 0.5f);
        if (shelfS1.length < channels) {
            shelfS1 = new float[channels];
            shelfS2 = new float[channels];
            hpS1 = new float[channels];
            hpS2 = new float[channels];
        }
        java.util.Arrays.fill(shelfS1, 0f);
        java.util.Arrays.fill(shelfS2, 0f);
        java.util.Arrays.fill(hpS1, 0f);
        java.util.Arrays.fill(hpS2, 0f);
        windowFrames = Math.max(1, Math.round(WINDOW_SEC * sampleRate));
        sumSq = 0d;
        frames = 0;
    }

    @Override
    protected void beforeBuffer() {
        if (resetPending) {
            resetPending = false;
            sumSq = 0d;
            frames = 0;
        }
    }

    @Override
    protected float process(float sample, int channel) {
        if (!enabled) return sample;
        int c = channel < shelfS1.length ? channel : 0;

        float y = shelf.b0 * sample + shelfS1[c];
        shelfS1[c] = shelf.b1 * sample - shelf.a1 * y + shelfS2[c];
        shelfS2[c] = shelf.b2 * sample - shelf.a2 * y;

        float z = highPass.b0 * y + hpS1[c];
        hpS1[c] = highPass.b1 * y - highPass.a1 * z + hpS2[c];
        hpS2[c] = highPass.b2 * y - highPass.a2 * z;

        sumSq += (double) z * z;
        if (++frames >= windowFrames) {
            Listener l = listener;
            if (l != null) l.onBlockEnergy(sumSq / frames);
            sumSq = 0d;
            frames = 0;
        }
        return sample;
    }
}
