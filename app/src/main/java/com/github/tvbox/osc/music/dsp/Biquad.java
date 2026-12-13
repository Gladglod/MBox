package com.github.tvbox.osc.music.dsp;

/**
 * RBJ 双二阶滤波器系数。
 *
 * <p>系数一律在 UI 线程算好（{@link SoundEffectEngine#publish()}），音频线程只做乘加，
 * 不在回调里出现三角函数。滤波状态（s1/s2）由各 processor 自己按声道持有，
 * 系数对象本身无状态，可以安全地在两条线程之间传引用。
 */
public final class Biquad {

    /** 直通：b0=1，其余为 0，用于「该效果未启用」时避免分支判断 */
    public static final Biquad BYPASS = new Biquad(1f, 0f, 0f, 0f, 0f);

    public final float b0;
    public final float b1;
    public final float b2;
    public final float a1;
    public final float a2;

    private Biquad(float b0, float b1, float b2, float a1, float a2) {
        this.b0 = b0;
        this.b1 = b1;
        this.b2 = b2;
        this.a1 = a1;
        this.a2 = a2;
    }

    /** 峰值（peaking）滤波器，用于 EQ 各段 */
    public static Biquad peaking(float sampleRate, float centerHz, float gainDb, float q) {
        if (gainDb == 0f) return BYPASS;
        double fs = sampleRate;
        double f0 = clampFreq(centerHz, fs);
        double a = Math.pow(10.0, gainDb / 40.0);
        double w0 = 2.0 * Math.PI * f0 / fs;
        double cos = Math.cos(w0);
        double alpha = Math.sin(w0) / (2.0 * Math.max(0.1f, q));
        double b0 = 1.0 + alpha * a;
        double b1 = -2.0 * cos;
        double b2 = 1.0 - alpha * a;
        double a0 = 1.0 + alpha / a;
        double a1 = -2.0 * cos;
        double a2 = 1.0 - alpha / a;
        return new Biquad((float) (b0 / a0), (float) (b1 / a0), (float) (b2 / a0),
                (float) (a1 / a0), (float) (a2 / a0));
    }

    /** 二阶高通，用于外放保护与响度计权的低频切除 */
    public static Biquad highPass(float sampleRate, float cutoffHz, float q) {
        if (cutoffHz <= 0f) return BYPASS;
        double fs = sampleRate;
        double f0 = clampFreq(cutoffHz, fs);
        double w0 = 2.0 * Math.PI * f0 / fs;
        double cos = Math.cos(w0);
        double alpha = Math.sin(w0) / (2.0 * Math.max(0.1f, q));
        double b0 = (1.0 + cos) / 2.0;
        double b1 = -(1.0 + cos);
        double b2 = (1.0 + cos) / 2.0;
        double a0 = 1.0 + alpha;
        double a1 = -2.0 * cos;
        double a2 = 1.0 - alpha;
        return new Biquad((float) (b0 / a0), (float) (b1 / a0), (float) (b2 / a0),
                (float) (a1 / a0), (float) (a2 / a0));
    }

    /** 二阶低通，用于虚拟低音的分频、交叉馈送的低通支路、人声消除的上边沿 */
    public static Biquad lowPass(float sampleRate, float cutoffHz, float q) {
        if (cutoffHz <= 0f) return BYPASS;
        double fs = sampleRate;
        double f0 = clampFreq(cutoffHz, fs);
        double w0 = 2.0 * Math.PI * f0 / fs;
        double cos = Math.cos(w0);
        double alpha = Math.sin(w0) / (2.0 * Math.max(0.1f, q));
        double b0 = (1.0 - cos) / 2.0;
        double b1 = 1.0 - cos;
        double b2 = (1.0 - cos) / 2.0;
        double a0 = 1.0 + alpha;
        double a1 = -2.0 * cos;
        double a2 = 1.0 - alpha;
        return new Biquad((float) (b0 / a0), (float) (b1 / a0), (float) (b2 / a0),
                (float) (a1 / a0), (float) (a2 / a0));
    }

    /** 高架（high shelf），响度计权的 K 加权曲线要用 */
    public static Biquad highShelf(float sampleRate, float centerHz, float gainDb, float q) {
        double fs = sampleRate;
        double f0 = clampFreq(centerHz, fs);
        double a = Math.pow(10.0, gainDb / 40.0);
        double w0 = 2.0 * Math.PI * f0 / fs;
        double cos = Math.cos(w0);
        double alpha = Math.sin(w0) / (2.0 * Math.max(0.1f, q));
        double sqrtA = Math.sqrt(a);
        double b0 = a * ((a + 1) + (a - 1) * cos + 2 * sqrtA * alpha);
        double b1 = -2 * a * ((a - 1) + (a + 1) * cos);
        double b2 = a * ((a + 1) + (a - 1) * cos - 2 * sqrtA * alpha);
        double a0 = (a + 1) - (a - 1) * cos + 2 * sqrtA * alpha;
        double a1 = 2 * ((a - 1) - (a + 1) * cos);
        double a2 = (a + 1) - (a - 1) * cos - 2 * sqrtA * alpha;
        return new Biquad((float) (b0 / a0), (float) (b1 / a0), (float) (b2 / a0),
                (float) (a1 / a0), (float) (a2 / a0));
    }

    /** 中心频率不能越过奈奎斯特，否则系数发散成噪声 */
    private static double clampFreq(double hz, double fs) {
        double max = fs * 0.45;
        if (hz > max) return max;
        if (hz < 10.0) return 10.0;
        return hz;
    }
}
