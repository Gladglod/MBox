package com.github.tvbox.osc.music.compat;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.provider.Settings;

import androidx.media3.exoplayer.ExoPlayer;

import com.github.tvbox.osc.music.dsp.SystemEffectDetector;
import com.github.tvbox.osc.util.LOG;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;

/**
 * 系统音效兼容门面（P1）。
 *
 * <p>职责边界：
 * <ul>
 *   <li>只做「让系统已启用的音效链能作用于本应用播放」所需的标准动作：
 *       给音乐 ExoPlayer 分配应用自有 audio session、保持正确的 AudioAttributes（原有逻辑）、
 *       提供系统音效设置入口与能力探测说明。</li>
 *   <li>不调用私有 API、不伪造厂商白名单、不强制开启任何厂商音效；
 *       厂商音效是否启用没有公开 API 可读，状态恒为 UNKNOWN。</li>
 *   <li>任何一步失败都回退到默认行为并写日志，普通播放不受影响。</li>
 * </ul>
 */
@SuppressLint({"UnsafeOptInUsageError", "StaticFieldLeak"})
public final class SystemAudioCompatManager {

    private static final String ASSET_PROBES = "audio_compat_probes.json";
    private static final String PREF = "music_audio_compat";
    private static final String KEY_ENABLED = "compat_enabled";

    private static SystemAudioCompatManager instance;

    public static synchronized SystemAudioCompatManager get() {
        if (instance == null) instance = new SystemAudioCompatManager();
        return instance;
    }

    private Context app;
    private boolean initialized;
    private boolean compatEnabled = true;
    private List<ProbeSpec> specs = Collections.emptyList();
    private final AudioSessionBridge sessionBridge = new AudioSessionBridge();
    private ExoPlayer playerRef;
    private CompatState state = CompatState.initial();
    private String lastError = "";

    private SystemAudioCompatManager() {
    }

    public synchronized void init(Context context) {
        if (initialized || context == null) return;
        app = context.getApplicationContext();
        AudioCompatLog.install(new AudioCompatLog.Sink() {
            @Override
            public void i(String msg) {
                LOG.i(msg);
            }

            @Override
            public void e(String msg) {
                LOG.e(msg);
            }
        });
        try {
            SharedPreferences sp = app.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            compatEnabled = sp.getBoolean(KEY_ENABLED, true);
        } catch (Throwable t) {
            compatEnabled = true;
            lastError = "prefs_read_failed";
            AudioCompatLog.e("read compat prefs failed, use default on", t);
        }
        specs = ProbeSpec.parseList(readAsset(ASSET_PROBES));
        initialized = true;
        AudioCompatLog.i("init: specs=" + specs.size() + " compatEnabled=" + compatEnabled);
        refresh("init");
    }

    /**
     * 播放器创建后立即调用（必须在首次 prepare 之前）。
     * 绑定失败只回退默认 session，不抛异常。
     */
    public synchronized void attachPlayer(ExoPlayer player) {
        if (player == null) return;
        playerRef = player;
        attachToPlayer(player, "player_created");
        refresh("attach");
    }

    public synchronized void onPlayerReleased() {
        playerRef = null;
        sessionBridge.reset("player_released");
        AudioCompatLog.i("player released, session bridge reset");
        refresh("release");
    }

    public synchronized void setCompatEnabled(boolean enabled) {
        if (compatEnabled == enabled) return;
        compatEnabled = enabled;
        try {
            if (app != null) {
                app.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                        .edit().putBoolean(KEY_ENABLED, enabled).apply();
            }
        } catch (Throwable t) {
            AudioCompatLog.e("save compat pref failed", t);
        }
        ExoPlayer p = playerRef;
        if (p != null) {
            if (enabled) {
                attachToPlayer(p, "toggle_on");
            } else {
                try {
                    // 0 表示回到系统默认 session 分配，不重建播放器
                    p.setAudioSessionId(0);
                    AudioCompatLog.i("session detach: setAudioSessionId(0)");
                } catch (Throwable t) {
                    AudioCompatLog.e("detach session failed", t);
                }
                sessionBridge.reset("compat_disabled");
            }
        }
        AudioCompatLog.i("compat toggled: enabled=" + enabled);
        refresh("toggle");
    }

    public synchronized CompatState refresh(String reason) {
        if (app == null) return state;
        lastError = "";
        List<ProbeResult> results = Collections.emptyList();
        boolean standardResolvable = false;
        try {
            AndroidProbeEnvironment env = new AndroidProbeEnvironment(app);
            results = CapabilityProbe.evaluateAll(specs, env);
            standardResolvable = env.canResolveAction(Settings.ACTION_SOUND_SETTINGS);
        } catch (Throwable t) {
            lastError = "probe_failed";
            AudioCompatLog.e("probe failed", t);
        }
        boolean spatial = false;
        try {
            spatial = SystemEffectDetector.detect(app).active;
        } catch (Throwable t) {
            lastError = lastError.isEmpty() ? "spatial_detect_failed" : lastError;
            AudioCompatLog.e("spatial detect failed", t);
        }
        state = new CompatState(compatEnabled,
                sessionBridge.isAttached(), sessionBridge.isAppOwned(), sessionBridge.sessionId(),
                sessionBridge.lastDetail(), spatial, standardResolvable, results,
                lastError, System.currentTimeMillis());
        AudioCompatLog.i("probe(" + reason + "): enabled=" + compatEnabled
                + " sessionReady=" + sessionBridge.isAttached()
                + " sessionId=" + sessionBridge.sessionId()
                + " sessionDetail=" + sessionBridge.lastDetail()
                + " spatial=" + spatial
                + " standardSettings=" + standardResolvable
                + " vendorDetected=" + state.vendorEntryDetected
                + " evidence=" + summarize(results));
        return state;
    }

    public synchronized CompatState getState() {
        return state;
    }

    public synchronized boolean isCompatEnabled() {
        return compatEnabled;
    }

    public synchronized int sessionId() {
        return sessionBridge.sessionId();
    }

    /** 打开系统音效设置：候选入口优先，标准声音设置兜底；全部失败返回 false */
    public boolean openSystemSettings(Activity activity) {
        CompatState snapshot = getState();
        boolean ok = SystemSettingsNavigator.open(activity, snapshot.probes);
        if (!ok) AudioCompatLog.e("openSystemSettings: no entry available", null);
        return ok;
    }

    // ------------------------------------------------------------------ 内部

    private void attachToPlayer(ExoPlayer player, String reason) {
        final Context ctx = app;
        AudioSessionBridge.Attachment att = sessionBridge.attach(compatEnabled,
                new AudioSessionBridge.IdGenerator() {
                    @Override
                    public int generate() {
                        if (ctx == null) return 0;
                        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
                        return am == null ? 0 : am.generateAudioSessionId();
                    }
                },
                new AudioSessionBridge.IdConsumer() {
                    @Override
                    public void accept(int id) {
                        player.setAudioSessionId(id);
                    }
                });
        AudioCompatLog.i("session attach(" + reason + "): compat=" + compatEnabled
                + " attached=" + att.attached + " appOwned=" + att.appOwned
                + " sessionId=" + att.sessionId + " detail=" + att.detail);
    }

    private String readAsset(String name) {
        if (app == null) return "";
        InputStream in = null;
        try {
            in = app.getAssets().open(name);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) > 0) {
                bos.write(buffer, 0, read);
            }
            return bos.toString("UTF-8");
        } catch (Throwable t) {
            lastError = "probe_table_missing";
            AudioCompatLog.e("read asset " + name + " failed, continue without probes", t);
            return "";
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static String summarize(List<ProbeResult> results) {
        if (results == null || results.isEmpty()) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < results.size(); i++) {
            if (i > 0) sb.append(", ");
            ProbeResult r = results.get(i);
            sb.append(r.id).append('=').append(r.state);
            if (!r.evidence.isEmpty()) sb.append(r.evidence);
        }
        return sb.append(']').toString();
    }
}
