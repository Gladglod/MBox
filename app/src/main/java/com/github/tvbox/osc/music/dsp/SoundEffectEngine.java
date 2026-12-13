package com.github.tvbox.osc.music.dsp;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.google.android.exoplayer2.audio.AudioProcessor;

import java.util.concurrent.atomic.AtomicReference;

/**
 * 音效引擎：参数快照的发布者，也是四个 processor 的持有者。
 *
 * <p>线程模型：UI 线程调 setter 改语义参数，然后 {@link #publish()} 把参数连同算好的
 * 双二阶系数打包成不可变快照；音频线程每个 buffer 取一次引用。音频回调里没有分配、
 * 没有锁、没有三角函数。
 *
 * <p>引擎是单例：{@code SoundEffectRenderersFactory} 在构造 sink 时要拿到同一份实例，
 * 而音乐播放器本身也只有一份。
 */
public final class SoundEffectEngine {

    public static final int EQ_BANDS = 10;
    /** ISO 一倍频程中心频率 */
    public static final float[] EQ_FREQS = {
            31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    };
    public static final float EQ_Q = 1.41f;
    public static final float EQ_GAIN_LIMIT = 12f;
    public static final float[] TARGET_LUFS = {-18f, -16f, -14f};
    public static final int TARGET_LUFS_DEFAULT_INDEX = 1;

    private static final String PREF_OPTIONS = "music_effect_options";
    private static final String PREF_LOUDNESS = "music_loudness";
    private static final String KEY_LOUDNESS = "loudness";
    private static final String KEY_TARGET = "target_lufs";
    private static final String KEY_LIMITER = "limiter";

    private static SoundEffectEngine instance;

    public static synchronized SoundEffectEngine get() {
        if (instance == null) instance = new SoundEffectEngine();
        return instance;
    }

    private final GainProcessor gainProcessor = new GainProcessor(this);
    private final HighPassProcessor highPassProcessor = new HighPassProcessor();
    private final EqProcessor eqProcessor = new EqProcessor();
    private final VirtualBassProcessor bassProcessor = new VirtualBassProcessor();
    private final CenterCancelProcessor centerProcessor = new CenterCancelProcessor();
    private final StereoProcessor stereoProcessor = new StereoProcessor();
    private final ReverbProcessor reverbProcessor = new ReverbProcessor();
    private final LimiterProcessor limiterProcessor = new LimiterProcessor();
    private final LoudnessMeterProcessor meterProcessor = new LoudnessMeterProcessor();
    /** 顺序就是 DSP 链顺序：测量 → 电平 → 高通 → EQ → 低音 → 消音 → 空间 → 混响 → 限幅 */
    private final AudioProcessor[] chain = {
            meterProcessor, gainProcessor, highPassProcessor, eqProcessor,
            bassProcessor, centerProcessor, stereoProcessor, reverbProcessor, limiterProcessor
    };

    private final AtomicReference<EffectParams> paramsRef = new AtomicReference<>(EffectParams.IDLE);
    private final Handler main = new Handler(Looper.getMainLooper());

    private Context app;
    private int version;

    private int sampleRate = 44100;
    private int channelCount = 2;

    private final float[] eqDb = new float[EQ_BANDS];
    private final float[] eqFreq = EQ_FREQS.clone();
    private final float[] eqQ = new float[EQ_BANDS];
    private float highPassHz;
    private float preampDb;
    private boolean userBypass;
    private boolean systemTakeover;
    private boolean toneBypass;
    private boolean limiterEnabled = true;
    private boolean loudnessEnabled = true;
    private float targetLufs = TARGET_LUFS[TARGET_LUFS_DEFAULT_INDEX];
    private float loudnessGainDb;
    private float lastSavedLufs = Float.NaN;
    private String trackKey = "";

    // 第二阶段：增强与空间
    private float bass;
    /** 外放 / 蓝牙 / 有线各自的低音上限，由输出路径决定 */
    private float bassCap = 1f;
    private float width;
    private float crossfeed;
    private float centerCancel;
    private float reverbMix;
    private float reverbDecay = 0.5f;
    /** 多声道 / 空间音频内容：交叉馈送要自动让位，避免双重外化 */
    private boolean multichannel;

    private SoundEffectEngine() {
        for (int i = 0; i < EQ_BANDS; i++) eqQ[i] = EQ_Q;
    }

    public AudioProcessor[] processors() {
        return chain;
    }

    public void init(Context context) {
        if (app == null) {
            app = context.getApplicationContext();
            SharedPreferences pref = app.getSharedPreferences(PREF_OPTIONS, Context.MODE_PRIVATE);
            loudnessEnabled = pref.getBoolean(KEY_LOUDNESS, true);
            limiterEnabled = pref.getBoolean(KEY_LIMITER, true);
            targetLufs = pref.getFloat(KEY_TARGET, TARGET_LUFS[TARGET_LUFS_DEFAULT_INDEX]);
            meterProcessor.setListener(new LoudnessMeterProcessor.Listener() {
                @Override
                public void onBlockEnergy(double meanSquare) {
                    handleEnergy(meanSquare);
                }
            });
        }
        meterProcessor.setEnabled(loudnessEnabled);
        publish();
    }

    // ------------------------------------------------------------------ 参数

    public float[] getEqGains() {
        return eqDb.clone();
    }

    public void setEqGains(float[] gains) {
        if (gains == null) return;
        for (int i = 0; i < EQ_BANDS && i < gains.length; i++) {
            eqDb[i] = clamp(gains[i], -EQ_GAIN_LIMIT, EQ_GAIN_LIMIT);
        }
        publish();
    }

    public void setEqBand(int index, float db) {
        if (index < 0 || index >= EQ_BANDS) return;
        eqDb[index] = clamp(db, -EQ_GAIN_LIMIT, EQ_GAIN_LIMIT);
        publish();
    }

    public float[] getEqFreqs() {
        return eqFreq.clone();
    }

    public float[] getEqQs() {
        return eqQ.clone();
    }

    /** 参数 EQ：频率与 Q 只在这一层可改，图形模式只读 */
    public void setEqBandParams(int index, float freqHz, float q) {
        if (index < 0 || index >= EQ_BANDS) return;
        eqFreq[index] = clamp(freqHz, 20f, 20000f);
        eqQ[index] = clamp(q, 0.3f, 8f);
        publish();
    }

    public void setEqParams(float[] freqs, float[] qs) {
        if (freqs != null) {
            for (int i = 0; i < EQ_BANDS && i < freqs.length; i++) {
                eqFreq[i] = clamp(freqs[i], 20f, 20000f);
            }
        }
        if (qs != null) {
            for (int i = 0; i < EQ_BANDS && i < qs.length; i++) {
                eqQ[i] = clamp(qs[i], 0.3f, 8f);
            }
        }
        publish();
    }

    /** 内置预设不带频率/Q：切回它们时必须回到 ISO 默认，否则会继承上一次的参数 */
    public void resetEqParams() {
        for (int i = 0; i < EQ_BANDS; i++) {
            eqFreq[i] = EQ_FREQS[i];
            eqQ[i] = EQ_Q;
        }
        publish();
    }

    public float getHighPassHz() {
        return highPassHz;
    }

    public void setHighPassHz(float hz) {
        highPassHz = hz <= 0f ? 0f : clamp(hz, 20f, 200f);
        publish();
    }

    public float getPreampDb() {
        return preampDb;
    }

    public void setPreampDb(float db) {
        preampDb = clamp(db, -12f, 6f);
        publish();
    }

    // ------------------------------------------------------------------ 增强与空间

    public float getBass() {
        return bass;
    }

    public void setBass(float value) {
        bass = clamp(value, 0f, 1f);
        publish();
    }

    /** 输出路径决定低音上限：外放 0.3、蓝牙 0.6、有线/USB 1.0 */
    public void setBassCap(float cap) {
        bassCap = clamp(cap, 0f, 1f);
        publish();
    }

    public float getWidth() {
        return width;
    }

    public void setWidth(float value) {
        width = clamp(value, 0f, 0.3f);
        publish();
    }

    public float getCrossfeed() {
        return crossfeed;
    }

    public void setCrossfeed(float value) {
        crossfeed = clamp(value, 0f, 1f);
        publish();
    }

    public float getCenterCancel() {
        return centerCancel;
    }

    public void setCenterCancel(float value) {
        centerCancel = clamp(value, 0f, 1f);
        publish();
    }

    public float getReverbMix() {
        return reverbMix;
    }

    public void setReverbMix(float value) {
        reverbMix = clamp(value, 0f, 0.15f);
        publish();
    }

    public float getReverbDecay() {
        return reverbDecay;
    }

    public void setReverbDecay(float value) {
        reverbDecay = clamp(value, 0.3f, 0.8f);
        publish();
    }

    /** 多声道内容：交叉馈送自动让位，用户的设定值保留着，切回立体声就恢复 */
    public void setMultichannel(boolean value) {
        if (multichannel == value) return;
        multichannel = value;
        publish();
    }

    public boolean isMultichannel() {
        return multichannel;
    }

    /** A/B 旁通按钮：只跳过音色段，响度与限幅保留 */
    public void setUserBypass(boolean bypass) {
        userBypass = bypass;
        updateToneBypass();
    }

    /** 系统音效接管：与用户旁通走同一位，两者不会互相覆盖出意外状态 */
    public void setSystemTakeover(boolean takeover) {
        systemTakeover = takeover;
        updateToneBypass();
    }

    public boolean isSystemTakeover() {
        return systemTakeover;
    }

    public boolean isToneBypassed() {
        return toneBypass;
    }

    public boolean isUserBypass() {
        return userBypass;
    }

    private void updateToneBypass() {
        toneBypass = userBypass || systemTakeover;
        publish();
    }

    public boolean isLimiterEnabled() {
        return limiterEnabled;
    }

    public void setLimiterEnabled(boolean enabled) {
        limiterEnabled = enabled;
        saveOption(KEY_LIMITER, enabled);
        publish();
    }

    public boolean isLoudnessEnabled() {
        return loudnessEnabled;
    }

    public void setLoudnessEnabled(boolean enabled) {
        loudnessEnabled = enabled;
        meterProcessor.setEnabled(enabled);
        saveOption(KEY_LOUDNESS, enabled);
        if (!enabled) {
            loudnessGainDb = 0f;
            meterProcessor.resetWindow();
        }
        publish();
    }

    public float getTargetLufs() {
        return targetLufs;
    }

    public void setTargetLufs(float lufs) {
        targetLufs = lufs;
        saveOption(KEY_TARGET, lufs);
        publish();
    }

    public float getLoudnessGainDb() {
        return loudnessGainDb;
    }

    public void setFadeGain(float value) {
        gainProcessor.setFade(value);
    }

    public float getFadeGain() {
        return gainProcessor.getFade();
    }

    public EffectParams currentParams() {
        return paramsRef.get();
    }

    // ------------------------------------------------------------------ 曲目与测量

    /** 换歌：读缓存响度，命中就直接应用，没命中就等这一遍测完 */
    public void setTrack(String key) {
        trackKey = key == null ? "" : key;
        loudnessGainDb = computeGainDb(readCachedLufs(trackKey));
        meterProcessor.resetWindow();
        publish();
    }

    private void handleEnergy(double meanSquare) {
        if (meanSquare <= 0d) return;
        main.post(new Runnable() {
            @Override
            public void run() {
                if (!loudnessEnabled || meanSquare <= 0d) return;
                double lufs = -0.691 + 10.0 * Math.log10(meanSquare);
                if (lufs < -70d || lufs > 0d) return;
                float value = (float) lufs;
                if (!trackKey.isEmpty()
                        && (Float.isNaN(lastSavedLufs) || Math.abs(lastSavedLufs - value) > 0.3f)) {
                    lastSavedLufs = value;
                    app.getSharedPreferences(PREF_LOUDNESS, Context.MODE_PRIVATE)
                            .edit().putFloat(trackKey, value).apply();
                }
                loudnessGainDb = computeGainDb(value);
                publish();
            }
        });
    }

    private float computeGainDb(float lufs) {
        if (!loudnessEnabled || Float.isNaN(lufs)) return 0f;
        return clamp(targetLufs - lufs, -12f, 12f);
    }

    private float readCachedLufs(String key) {
        if (app == null || key == null || key.isEmpty()) return Float.NaN;
        return app.getSharedPreferences(PREF_LOUDNESS, Context.MODE_PRIVATE)
                .getFloat(key, Float.NaN);
    }

    // ------------------------------------------------------------------ 发布

    /** 采样率由 processor 在 configure 时回报；系数依赖它，所以这里换到 UI 线程重发一次 */
    void onAudioFormat(int sampleRate, int channels) {
        final int sr = sampleRate;
        final int ch = channels;
        main.post(new Runnable() {
            @Override
            public void run() {
                if (sr == SoundEffectEngine.this.sampleRate && ch == SoundEffectEngine.this.channelCount) {
                    return;
                }
                SoundEffectEngine.this.sampleRate = sr;
                SoundEffectEngine.this.channelCount = ch;
                publish();
            }
        });
    }

    public void publish() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    publish();
                }
            });
            return;
        }
        Biquad highPass = highPassHz > 0f ? Biquad.highPass(sampleRate, highPassHz, 0.707f) : null;
        Biquad[] bands = null;
        for (int i = 0; i < EQ_BANDS; i++) {
            if (eqDb[i] != 0f) {
                bands = new Biquad[EQ_BANDS];
                break;
            }
        }
        if (bands != null) {
            for (int i = 0; i < EQ_BANDS; i++) {
                bands[i] = Biquad.peaking(sampleRate, eqFreq[i], eqDb[i], eqQ[i]);
            }
        }

        EffectParams.Builder builder = new EffectParams.Builder();
        builder.version = ++version;
        builder.toneBypass = toneBypass;
        builder.preampLinear = dbToLinear(preampDb);
        builder.loudnessLinear = dbToLinear(loudnessGainDb);
        builder.highPass = highPass;
        builder.eqBands = bands;
        builder.limiterEnabled = limiterEnabled;
        builder.bassAmount = Math.min(bass, bassCap);
        builder.width = width;
        builder.crossfeedGain = multichannel ? 0f : crossfeed;
        builder.crossfeedDelay = Math.max(1, Math.round(0.00026f * sampleRate));
        builder.crossfeedLowPass = Biquad.lowPass(sampleRate, 700f, 0.707f);
        builder.centerK = centerCancel;
        builder.centerHighPass = Biquad.highPass(sampleRate, 200f, 0.707f);
        builder.centerLowPass = Biquad.lowPass(sampleRate, 4000f, 0.707f);
        builder.reverbMix = reverbMix;
        builder.reverbDecay = reverbDecay;

        EffectParams snapshot = builder.build();
        paramsRef.set(snapshot);
        gainProcessor.setParams(snapshot);
        highPassProcessor.setParams(snapshot);
        eqProcessor.setParams(snapshot);
        bassProcessor.setParams(snapshot);
        centerProcessor.setParams(snapshot);
        stereoProcessor.setParams(snapshot);
        reverbProcessor.setParams(snapshot);
        limiterProcessor.setParams(snapshot);
    }

    private void saveOption(String key, boolean value) {
        if (app != null) {
            app.getSharedPreferences(PREF_OPTIONS, Context.MODE_PRIVATE)
                    .edit().putBoolean(key, value).apply();
        }
    }

    private void saveOption(String key, float value) {
        if (app != null) {
            app.getSharedPreferences(PREF_OPTIONS, Context.MODE_PRIVATE)
                    .edit().putFloat(key, value).apply();
        }
    }

    static float dbToLinear(float db) {
        return db == 0f ? 1f : (float) Math.pow(10.0, db / 20.0);
    }

    private static float clamp(float value, float min, float max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }
}
