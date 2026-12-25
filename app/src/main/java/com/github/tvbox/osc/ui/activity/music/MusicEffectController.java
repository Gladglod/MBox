package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.util.ThemeUtil;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.dsp.OutputRoute;
import com.github.tvbox.osc.music.dsp.SoundEffectEngine;
import com.github.tvbox.osc.music.dsp.SoundPreset;
import com.github.tvbox.osc.music.dsp.SoundPresetStore;
import com.github.tvbox.osc.music.dsp.SystemEffectDetector;
import com.github.tvbox.osc.music.compat.CompatState;
import com.github.tvbox.osc.music.compat.SystemAudioCompatManager;
import com.github.tvbox.osc.ui.widget.EffectEqView;
import java.io.ByteArrayOutputStream;
import com.github.tvbox.osc.util.MusicBackupUtil;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Calendar;
import java.util.Locale;

/** 音效链、预设、均衡器与音效面板；由 AudioPlayerActivity 持有，共享其播放器、页面路由与状态。 */
final class MusicEffectController {
    final AudioPlayerActivity host;

    MusicEffectController(AudioPlayerActivity host) {
        this.host = host;
    }

    void initSoundEffects() {
        host.soundEffects = SoundEffectEngine.get();
        host.soundEffects.init(host);
        // 系统音效兼容：读取开关、加载候选探测表并做一次能力探测
        host.audioCompat = SystemAudioCompatManager.get();
        host.audioCompat.init(host);
        host.systemEffectMode = host.getSharedPreferences(AudioPlayerActivity.PREF_SETTINGS, host.MODE_PRIVATE)
                .getInt(AudioPlayerActivity.KEY_SYSTEM_EFFECT_MODE, AudioPlayerActivity.SYSTEM_EFFECT_AUTO);
        host.effectRoute = OutputRoute.detect(host);
        // 恢复当前输出路径上的配置（没存过就用场景预设 + 设备基线）
        applyRouteConfig();
        registerAudioDeviceCallback();
    }

    void registerAudioDeviceCallback() {
        if (Build.VERSION.SDK_INT < 23) return;
        AudioManager am = (AudioManager) host.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        host.audioDeviceCallback = new AudioDeviceCallback() {
            @Override
            public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
                onOutputRouteMaybeChanged();
            }

            @Override
            public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
                onOutputRouteMaybeChanged();
            }
        };
        try {
            am.registerAudioDeviceCallback(host.audioDeviceCallback, host.progressHandler);
        } catch (Throwable ignored) {
            // 个别机型会抛异常，路由就固定为启动时的那条
        }
    }

    void unregisterAudioDeviceCallback() {
        if (host.audioDeviceCallback == null) return;
        AudioManager am = (AudioManager) host.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            try {
                am.unregisterAudioDeviceCallback(host.audioDeviceCallback);
            } catch (Throwable ignored) {
            }
        }
        host.audioDeviceCallback = null;
    }

    void onOutputRouteMaybeChanged() {
        int route = OutputRoute.detect(host);
        if (route == host.effectRoute) return;
        // 先把当前路径上的改动落盘，再切到新路径的配置
        saveActiveRouteState();
        host.effectRoute = route;
        applyRouteConfig();
        if (host.currentPage == AudioPlayerActivity.PAGE_EFFECT) refreshEffectPage();
    }

    /** 按当前输出路径恢复配置：有记忆就用记忆，没有就用「场景预设 + 设备基线」 */
    void applyRouteConfig() {
        // 低音上限跟着输出路径走：外放 30%、蓝牙 60%、有线/USB 不限
        host.soundEffects.setBassCap(SoundPresetStore.bassCap(host.effectRoute));
        SoundPreset saved = SoundPresetStore.isDeviceMemoryEnabled(host)
                ? SoundPresetStore.loadRouteState(host, host.effectRoute) : null;
        if (saved != null) {
            host.activePresetId = saved.id == null || saved.id.isEmpty() ? "flat" : saved.id;
            applyPresetToEngine(saved);
        } else {
            applyScenePreset(host.activePresetId);
        }
        updateSystemTakeover();
    }

    void applyScenePreset(String id) {
        SoundPreset scene = SoundPresetStore.findPreset(host, id);
        if (scene == null) scene = SoundPresetStore.findPreset(host, "flat");
        if (scene == null) return;
        host.activePresetId = scene.id;
        applyPresetToEngine(mergeWithBaseline(scene, host.effectRoute));
    }

    /** 把一条预设的所有参数推给引擎；freq/Q 为 null 时回到 ISO 默认 */
    void applyPresetToEngine(SoundPreset p) {
        host.soundEffects.setEqGains(p.eq);
        if (p.eqFreq == null && p.eqQ == null) {
            host.soundEffects.resetEqParams();
        } else {
            host.soundEffects.setEqParams(p.eqFreq, p.eqQ);
        }
        host.soundEffects.setHighPassHz(p.highPassHz);
        host.soundEffects.setPreampDb(p.preampDb);
        host.soundEffects.setBass(p.bass);
        host.soundEffects.setWidth(p.width);
        host.soundEffects.setCrossfeed(p.crossfeed);
        host.soundEffects.setCenterCancel(p.centerCancel);
        host.soundEffects.setReverbMix(p.reverbMix);
        host.soundEffects.setReverbDecay(p.reverbDecay);
    }

    /**
     * 设备修正层叠加：高通取两者较大值（设备保护优先），EQ 与预增益相加。
     * 这样「通勤」在外放上会多一点高通，在 USB DAC 上基本原样。
     */
    SoundPreset mergeWithBaseline(SoundPreset scene, int route) {
        SoundPreset base = SoundPresetStore.deviceBaseline(route);
        SoundPreset out = scene.copy();
        out.highPassHz = Math.max(scene.highPassHz, base.highPassHz);
        out.preampDb = scene.preampDb + base.preampDb;
        // 设备基线目前不设这几项，相加等于原样保留；将来给某类设备加修正时不用改这里
        out.bass = Math.min(1f, scene.bass + base.bass);
        out.width = Math.min(0.3f, scene.width + base.width);
        out.crossfeed = Math.max(scene.crossfeed, base.crossfeed);
        out.centerCancel = Math.max(scene.centerCancel, base.centerCancel);
        out.reverbMix = Math.min(0.15f, scene.reverbMix + base.reverbMix);
        out.reverbDecay = base.reverbMix > 0f ? base.reverbDecay : scene.reverbDecay;
        for (int i = 0; i < SoundEffectEngine.EQ_BANDS; i++) {
            float v = scene.eq[i] + base.eq[i];
            if (v > SoundEffectEngine.EQ_GAIN_LIMIT) v = SoundEffectEngine.EQ_GAIN_LIMIT;
            else if (v < -SoundEffectEngine.EQ_GAIN_LIMIT) v = -SoundEffectEngine.EQ_GAIN_LIMIT;
            out.eq[i] = v;
        }
        return out;
    }

    void saveActiveRouteState() {
        if (host.soundEffects == null) return;
        if (!SoundPresetStore.isDeviceMemoryEnabled(host)) return;
        SoundPreset p = currentParamsAsPreset();
        p.id = host.activePresetId;
        p.category = SoundPreset.CATEGORY_SCENE;
        p.modified = isActiveModified();
        SoundPresetStore.saveRouteState(host, host.effectRoute, p);
    }

    SoundPreset currentParamsAsPreset() {
        SoundPreset p = new SoundPreset();
        p.eq = host.soundEffects.getEqGains();
        p.eqFreq = host.soundEffects.getEqFreqs();
        p.eqQ = host.soundEffects.getEqQs();
        p.highPassHz = host.soundEffects.getHighPassHz();
        p.preampDb = host.soundEffects.getPreampDb();
        p.bass = host.soundEffects.getBass();
        p.width = host.soundEffects.getWidth();
        p.crossfeed = host.soundEffects.getCrossfeed();
        p.centerCancel = host.soundEffects.getCenterCancel();
        p.reverbMix = host.soundEffects.getReverbMix();
        p.reverbDecay = host.soundEffects.getReverbDecay();
        return p;
    }

    boolean isActiveModified() {
        SoundPreset scene = SoundPresetStore.findPreset(host, host.activePresetId);
        if (scene == null) return false;
        return !mergeWithBaseline(scene, host.effectRoute).sameParams(currentParamsAsPreset());
    }

    /** 三档：自动让位 / 始终软件 / 始终系统。只有 API 32+ 的 Spatializer 够格做自动判断 */
    void updateSystemTakeover() {
        if (host.soundEffects == null) return;
        boolean takeover;
        if (host.systemEffectMode == AudioPlayerActivity.SYSTEM_EFFECT_SYSTEM) {
            takeover = true;
        } else if (host.systemEffectMode == AudioPlayerActivity.SYSTEM_EFFECT_SOFTWARE) {
            takeover = false;
        } else {
            takeover = SystemEffectDetector.detect(host).active;
        }
        host.soundEffects.setSystemTakeover(takeover);
    }

    void saveSystemEffectMode() {
        host.getSharedPreferences(AudioPlayerActivity.PREF_SETTINGS, host.MODE_PRIVATE).edit()
                .putInt(AudioPlayerActivity.KEY_SYSTEM_EFFECT_MODE, host.systemEffectMode).apply();
    }

    /**
     * 响度缓存键：平台 + 歌曲 id + 实际音质。同一首歌不同音质是不同母带/响度，
     * 混用一个键会把 320k 测出来的响度套到 128k 上，切音质瞬间音量会偏掉好几 dB。
     */
    String loudnessKey(MusicTrack track) {
        String id = TextUtils.isEmpty(track.id)
                ? String.valueOf(track.url == null ? 0 : track.url.hashCode()) : track.id;
        String quality = TextUtils.isEmpty(host.pickedQuality) ? AudioPlayerActivity.QUALITIES[host.qualityIndex] : host.pickedQuality;
        return track.source + ":" + id + ":" + quality;
    }

    void initEffectPage() {
        if (host.effectPage == null) return;
        host.effectPage.findViewById(R.id.btnEffectBack).setOnClickListener(v -> host.onBackPressed());
        host.effectCustomList = host.effectPage.findViewById(R.id.effectCustomList);
        host.effectCustomSection = host.effectPage.findViewById(R.id.effectCustomSection);
        host.effectTabGalaxy = host.effectPage.findViewById(R.id.effectTabGalaxy);
        host.effectTabViper = host.effectPage.findViewById(R.id.effectTabViper);
        host.effectTabAmbient = host.effectPage.findViewById(R.id.effectTabAmbient);
        host.effectTabConfig = host.effectPage.findViewById(R.id.effectTabConfig);
        host.effectGalaxyList = host.effectPage.findViewById(R.id.effectGalaxyList);
        host.effectViperGrid = host.effectPage.findViewById(R.id.effectViperGrid);
        host.effectAmbientList = host.effectPage.findViewById(R.id.effectAmbientList);
        host.effectHeroDots = host.effectPage.findViewById(R.id.effectHeroDots);
        host.effectHeroView = host.effectPage.findViewById(R.id.effectHeroView);
        host.effectScroll = host.effectPage.findViewById(R.id.effectScroll);
        host.tvEffectTabGalaxy = host.effectPage.findViewById(R.id.tvEffectTabGalaxy);
        host.tvEffectTabViper = host.effectPage.findViewById(R.id.tvEffectTabViper);
        host.tvEffectTabAmbient = host.effectPage.findViewById(R.id.tvEffectTabAmbient);
        host.tvEffectTabConfig = host.effectPage.findViewById(R.id.tvEffectTabConfig);
        host.indEffectTabGalaxy = host.effectPage.findViewById(R.id.indEffectTabGalaxy);
        host.indEffectTabViper = host.effectPage.findViewById(R.id.indEffectTabViper);
        host.indEffectTabAmbient = host.effectPage.findViewById(R.id.indEffectTabAmbient);
        host.indEffectTabConfig = host.effectPage.findViewById(R.id.indEffectTabConfig);
        host.tvHeroName = host.effectPage.findViewById(R.id.tvHeroName);
        host.tvHeroDesc = host.effectPage.findViewById(R.id.tvHeroDesc);
        host.btnHeroUse = host.effectPage.findViewById(R.id.btnHeroUse);
        host.ivHeroIcon = host.effectPage.findViewById(R.id.ivHeroIcon);
        host.tvEffectEnabledTitle = host.effectPage.findViewById(R.id.tvEffectEnabledTitle);
        host.tvEffectEnabledSub = host.effectPage.findViewById(R.id.tvEffectEnabledSub);
        host.ivEffectBottomIcon = host.effectPage.findViewById(R.id.ivEffectBottomIcon);
        host.swEffectEnabled = host.effectPage.findViewById(R.id.swEffectEnabled);
        host.effectPage.findViewById(R.id.tabEffectGalaxy).setOnClickListener(v -> onEffectTabClicked(0));
        host.effectPage.findViewById(R.id.tabEffectViper).setOnClickListener(v -> onEffectTabClicked(1));
        host.effectPage.findViewById(R.id.tabEffectAmbient).setOnClickListener(v -> onEffectTabClicked(2));
        host.effectPage.findViewById(R.id.tabEffectConfig).setOnClickListener(v -> onEffectTabClicked(3));
        // 轮播卡片：点卡片切下一个，点「使用」直接套用当前展示的预设
        View heroCard = host.effectPage.findViewById(R.id.effectHeroCard);
        if (heroCard != null) {
            heroCard.setOnClickListener(v -> {
                host.heroIndex = (host.heroIndex + 1) % AudioPlayerActivity.EFFECT_HERO_PRESETS.length;
                renderEffectHero();
            });
        }
        if (host.btnHeroUse != null) {
            host.btnHeroUse.setOnClickListener(v -> {
                if (AudioPlayerActivity.EFFECT_HERO_PRESETS.length == 0) return;
                applyEffectPreset(AudioPlayerActivity.EFFECT_HERO_PRESETS[host.heroIndex % AudioPlayerActivity.EFFECT_HERO_PRESETS.length]);
            });
        }
        if (host.swEffectEnabled != null) {
            host.swEffectEnabled.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (host.bindingEffectSwitch) return;
                // 开关就是原来的旁通位取反：关掉 = 旁通，声音直出
                setUserBypass(!isChecked);
            });
        }
        host.effectModeList = host.effectPage.findViewById(R.id.effectModeList);
        host.effectEqView = host.effectPage.findViewById(R.id.effectEqView);
        host.tvEffectHighPass = host.effectPage.findViewById(R.id.tvEffectHighPass);
        host.tvEffectTarget = host.effectPage.findViewById(R.id.tvEffectTarget);
        host.tvEffectLimiter = host.effectPage.findViewById(R.id.tvEffectLimiter);
        host.tvEffectLoudnessGain = host.effectPage.findViewById(R.id.tvEffectLoudnessGain);
        host.tvEffectRoute = host.effectPage.findViewById(R.id.tvEffectRoute);
        host.effectStatusBar = host.effectPage.findViewById(R.id.effectStatusBar);
        host.tvEffectStatus = host.effectPage.findViewById(R.id.tvEffectStatus);
        host.swEffectLoudness = host.effectPage.findViewById(R.id.swEffectLoudness);
        host.swEffectDeviceMemory = host.effectPage.findViewById(R.id.swEffectDeviceMemory);
        host.swEffectFine = host.effectPage.findViewById(R.id.swEffectFine);
        host.swSystemCompat = host.effectPage.findViewById(R.id.swSystemCompat);
        host.tvCompatSummary = host.effectPage.findViewById(R.id.tvCompatSummary);
        host.tvCompatStatus = host.effectPage.findViewById(R.id.tvCompatStatus);
        host.swSystemCompat.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (host.bindingCompatSwitch) return;
            if (host.audioCompat != null) host.audioCompat.setCompatEnabled(isChecked);
            refreshEffectPage();
        });
        host.effectPage.findViewById(R.id.btnCompatOpenSettings).setOnClickListener(v -> {
            if (host.audioCompat == null) return;
            if (!host.audioCompat.openSystemSettings(host)) {
                host.toast(host.getString(R.string.music_compat_open_failed));
            }
        });
        host.effectPage.findViewById(R.id.btnCompatRecheck).setOnClickListener(v -> {
            if (host.audioCompat != null) host.audioCompat.refresh("manual");
            refreshEffectPage();
            host.toast(host.getString(R.string.music_compat_rechecked));
        });
        host.effectFinePanel = host.effectPage.findViewById(R.id.effectFinePanel);
        host.tvEffectFineBand = host.effectPage.findViewById(R.id.tvEffectFineBand);
        host.sbEffectFreq = host.effectPage.findViewById(R.id.sbEffectFreq);
        host.tvEffectFreq = host.effectPage.findViewById(R.id.tvEffectFreq);
        host.sbEffectQ = host.effectPage.findViewById(R.id.sbEffectQ);
        host.tvEffectQ = host.effectPage.findViewById(R.id.tvEffectQ);
        host.sbEffectBass = host.effectPage.findViewById(R.id.sbEffectBass);
        host.tvEffectBass = host.effectPage.findViewById(R.id.tvEffectBass);
        host.tvEffectCenter = host.effectPage.findViewById(R.id.tvEffectCenter);
        host.sbEffectReverb = host.effectPage.findViewById(R.id.sbEffectReverb);
        host.tvEffectReverb = host.effectPage.findViewById(R.id.tvEffectReverb);
        host.tvEffectCrossfeed = host.effectPage.findViewById(R.id.tvEffectCrossfeed);
        host.sbEffectWidth = host.effectPage.findViewById(R.id.sbEffectWidth);
        host.tvEffectWidth = host.effectPage.findViewById(R.id.tvEffectWidth);
        host.sbEffectQuickBass = host.effectPage.findViewById(R.id.sbEffectQuickBass);
        host.sbEffectQuickTreble = host.effectPage.findViewById(R.id.sbEffectQuickTreble);
        host.sbEffectQuickVocal = host.effectPage.findViewById(R.id.sbEffectQuickVocal);
        host.tvEffectQuickBass = host.effectPage.findViewById(R.id.tvEffectQuickBass);
        host.tvEffectQuickTreble = host.effectPage.findViewById(R.id.tvEffectQuickTreble);
        host.tvEffectQuickVocal = host.effectPage.findViewById(R.id.tvEffectQuickVocal);

        host.effectEqView.setOnGainChanged(new EffectEqView.OnGainChanged() {
            @Override
            public void onBandSelected(int band) {
                host.effectFineBand = band;
                if (host.swEffectFine != null && host.swEffectFine.isChecked()) refreshFinePanel();
            }

            @Override
            public void onGainChanged(int band, float db) {
                host.soundEffects.setEqBand(band, db);
                // 拖动过程中只更新「已修改」角标，重建列表会卡手
                updatePresetBadges();
                if (host.swEffectFine != null && host.swEffectFine.isChecked()) refreshFinePanel();
            }

            @Override
            public void onGainCommitted() {
                saveActiveRouteState();
                refreshEffectPage();
            }
        });

        host.effectPage.findViewById(R.id.rowEffectHighPass).setOnClickListener(v -> cycleHighPass());

        host.swEffectLoudness.setOnCheckedChangeListener((buttonView, isChecked) -> {
            host.soundEffects.setLoudnessEnabled(isChecked);
            refreshEffectPage();
        });
        host.swEffectDeviceMemory.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SoundPresetStore.setDeviceMemoryEnabled(host, isChecked);
            if (isChecked) saveActiveRouteState();
        });
        host.swEffectFine.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (host.effectFinePanel != null) {
                host.effectFinePanel.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            }
            if (isChecked) {
                host.effectEqView.setActiveBand(host.effectFineBand);
                refreshFinePanel();
            }
        });

        bindFineSliders();
        bindEnhanceSliders();
        bindQuickSliders();

        host.effectPage.findViewById(R.id.rowEffectCenter).setOnClickListener(v -> cycleCenterCancel());
        host.effectPage.findViewById(R.id.rowEffectCrossfeed).setOnClickListener(v -> cycleCrossfeed());
        host.effectPage.findViewById(R.id.rowEffectManage).setOnClickListener(v -> showEffectManageSheet());

        host.effectPage.findViewById(R.id.rowEffectTarget).setOnClickListener(v -> cycleTargetLufs());
        host.effectPage.findViewById(R.id.rowEffectLimiter).setOnClickListener(v -> {
            host.soundEffects.setLimiterEnabled(!host.soundEffects.isLimiterEnabled());
            refreshEffectPage();
        });
        host.effectPage.findViewById(R.id.btnEffectTakeBack).setOnClickListener(v -> {
            host.systemEffectMode = AudioPlayerActivity.SYSTEM_EFFECT_SOFTWARE;
            saveSystemEffectMode();
            updateSystemTakeover();
            refreshEffectPage();
        });

        buildModeRows();
        buildPresetCards();
    }

    /** 三个滑块各管一段 EQ，映射表在 {@link #QUICK_BASS_BANDS} 等常量里 */
    void bindQuickSliders() {
        bindQuickSlider(host.sbEffectQuickBass, host.tvEffectQuickBass, AudioPlayerActivity.QUICK_BASS_BANDS);
        bindQuickSlider(host.sbEffectQuickTreble, host.tvEffectQuickTreble, AudioPlayerActivity.QUICK_TREBLE_BANDS);
        bindQuickSlider(host.sbEffectQuickVocal, host.tvEffectQuickVocal, AudioPlayerActivity.QUICK_VOCAL_BANDS);
    }

    void bindQuickSlider(final SeekBar sb, final TextView tv, final int[] bands) {
        if (sb == null) return;
        sb.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                applyQuickBands(bands, host.progressToDb(progress));
                if (tv != null) tv.setText(host.quickDbText(progress));
                // 高级面板里的 EQ 曲线跟着动，用户展开时看到的是同一条曲线
                if (host.effectEqView != null) host.effectEqView.setGains(host.soundEffects.getEqGains());
                updatePresetBadges();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
                refreshEffectPage();
            }
        });
    }

    /** 快速调节是「组」操作：整组频段一起动，会覆盖这几段的独立设置 */
    void applyQuickBands(int[] bands, float db) {
        if (bands == null || bands.length == 0) return;
        float[] gains = host.soundEffects.getEqGains();
        for (int band : bands) {
            if (band >= 0 && band < gains.length) gains[band] = db;
        }
        host.soundEffects.setEqGains(gains);
    }

    void syncQuickSliders() {
        syncQuickSlider(host.sbEffectQuickBass, host.tvEffectQuickBass, AudioPlayerActivity.QUICK_BASS_BANDS);
        syncQuickSlider(host.sbEffectQuickTreble, host.tvEffectQuickTreble, AudioPlayerActivity.QUICK_TREBLE_BANDS);
        syncQuickSlider(host.sbEffectQuickVocal, host.tvEffectQuickVocal, AudioPlayerActivity.QUICK_VOCAL_BANDS);
    }

    /** 一组频段取平均回填滑块，预设切换后滑块跟着变 */
    void syncQuickSlider(SeekBar sb, TextView tv, int[] bands) {
        if (sb == null || bands == null || bands.length == 0) return;
        float[] gains = host.soundEffects.getEqGains();
        float sum = 0f;
        for (int band : bands) {
            if (band >= 0 && band < gains.length) sum += gains[band];
        }
        int progress = host.dbToProgress(sum / bands.length);
        sb.setProgress(progress);
        if (tv != null) tv.setText(host.quickDbText(progress));
    }

    /** 参数 EQ：频率走对数映射（20Hz–20kHz），Q 也是对数（0.3–8） */
    void bindFineSliders() {
        host.sbEffectFreq.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float freq = host.freqFromProgress(progress);
                host.tvEffectFreq.setText(host.formatFreq(freq));
                host.soundEffects.setEqBandParams(host.effectFineBand, freq, host.soundEffects.getEqQs()[host.effectFineBand]);
                host.effectEqView.setBandFreqs(host.soundEffects.getEqFreqs());
                updatePresetBadges();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
                refreshFinePanel();
            }
        });
        host.sbEffectQ.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float q = host.qFromProgress(progress);
                host.tvEffectQ.setText(String.format(Locale.US, "%.2f", q));
                host.soundEffects.setEqBandParams(host.effectFineBand,
                        host.soundEffects.getEqFreqs()[host.effectFineBand], q);
                updatePresetBadges();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
                refreshFinePanel();
            }
        });
    }

    /** 增强与空间：滑块只做比例映射，具体上限由引擎和路由限制兜住 */
    void bindEnhanceSliders() {
        host.sbEffectBass.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                host.soundEffects.setBass(progress / 100f);
                host.tvEffectBass.setText(progress + "%");
                updatePresetBadges();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
            }
        });
        host.sbEffectReverb.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                host.soundEffects.setReverbMix(progress / 100f);
                host.tvEffectReverb.setText(progress + "%");
                updatePresetBadges();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
            }
        });
        host.sbEffectWidth.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                host.soundEffects.setWidth(progress / 100f);
                host.tvEffectWidth.setText(progress + "%");
                updatePresetBadges();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
            }
        });
    }

    void refreshFinePanel() {
        if (host.effectFinePanel == null || host.tvEffectFineBand == null) return;
        float[] freqs = host.soundEffects.getEqFreqs();
        float[] qs = host.soundEffects.getEqQs();
        float[] gains = host.soundEffects.getEqGains();
        int band = host.effectFineBand < 0 || host.effectFineBand >= SoundEffectEngine.EQ_BANDS ? 0 : host.effectFineBand;
        host.effectFineBand = band;
        host.tvEffectFineBand.setText(host.getString(R.string.music_effect_fine_band,
                host.formatFreq(freqs[band]) + " · " + String.format(Locale.US, "%+.1fdB", gains[band])));
        host.sbEffectFreq.setProgress(host.freqProgress(freqs[band]));
        host.sbEffectQ.setProgress(host.qProgress(qs[band]));
        host.tvEffectFreq.setText(host.formatFreq(freqs[band]));
        host.tvEffectQ.setText(String.format(Locale.US, "%.2f", qs[band]));
    }

    void cycleCenterCancel() {
        float k = host.soundEffects.getCenterCancel();
        float next;
        if (k <= 0.01f) next = 0.25f;
        else if (k < 0.3f) next = 0.5f;
        else if (k < 0.8f) next = 1f;
        else next = 0f;
        host.soundEffects.setCenterCancel(next);
        saveActiveRouteState();
        refreshEffectPage();
    }

    void cycleCrossfeed() {
        float g = host.soundEffects.getCrossfeed();
        float next;
        if (g <= 0.01f) next = 0.6f;
        else if (g < 0.65f) next = 0.71f;
        else if (g < 0.8f) next = 0.84f;
        else next = 0f;
        host.soundEffects.setCrossfeed(next);
        saveActiveRouteState();
        refreshEffectPage();
    }

    void showEffectManageSheet() {
        final Dialog dialog = host.showBottomSheet(R.layout.music_effect_manage_sheet);
        dialog.findViewById(R.id.manageScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.rowManageSave).setOnClickListener(v -> {
            dialog.dismiss();
            showSavePresetDialog();
        });
        dialog.findViewById(R.id.rowManageReset).setOnClickListener(v -> {
            dialog.dismiss();
            resetToPresetDefault();
        });
        dialog.findViewById(R.id.rowManageExport).setOnClickListener(v -> {
            dialog.dismiss();
            exportPresets();
        });
        dialog.findViewById(R.id.rowManageImport).setOnClickListener(v -> {
            dialog.dismiss();
            importPresets();
        });
    }

    void showSavePresetDialog() {
        final EditText input = new EditText(host);
        input.setHint(R.string.music_effect_save_hint);
        SoundPreset current = SoundPresetStore.findPreset(host, host.activePresetId);
        if (current != null) {
            input.setText(current.nameRes != 0 ? host.getString(current.nameRes) : current.name);
            input.setSelection(input.getText().length());
        }
        new android.app.AlertDialog.Builder(host)
                .setTitle(R.string.music_effect_manage_save)
                .setView(input)
                .setPositiveButton(R.string.music_confirm, (dialog, which) -> {
                    String name = input.getText() == null ? "" : input.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) return;
                    SoundPreset p = currentParamsAsPreset();
                    p.id = "custom_" + System.currentTimeMillis();
                    p.name = name;
                    p.nameRes = 0;
                    p.category = SoundPreset.CATEGORY_CUSTOM;
                    p.modified = false;
                    SoundPresetStore.saveCustom(host, p);
                    host.activePresetId = p.id;
                    buildPresetCards();
                    refreshEffectPage();
                    host.toast(host.getString(R.string.music_effect_saved, name));
                })
                .setNegativeButton(R.string.music_cancel, null)
                .show();
    }

    /** 恢复默认 = 丢掉当前路由的记忆，回到「场景预设 + 设备基线」 */
    void resetToPresetDefault() {
        SoundPresetStore.clearRouteState(host, host.effectRoute);
        SoundPreset scene = SoundPresetStore.findPreset(host, host.activePresetId);
        if (scene == null) host.activePresetId = "flat";
        applyScenePreset(host.activePresetId);
        refreshEffectPage();
        host.toast(host.getString(R.string.music_effect_reset_done));
    }

    /** 设置页「备份音乐数据」行副标题：显示本机当前可备份的数据统计 */
    void refreshMusicBackupLabel() {
        TextView tv = host.findViewById(R.id.tvBackupLocal);
        if (tv == null) return;
        MusicBackupUtil.Counts counts = MusicBackupUtil.localCounts(host);
        tv.setText(host.getString(R.string.music_backup_local) + "：" + counts.describe());
    }

    void exportMusicBackup() {
        String json = MusicBackupUtil.buildJson(host);
        if (TextUtils.isEmpty(json)) {
            host.toast(host.getString(R.string.music_backup_export_failed));
            return;
        }
        host.pendingMusicBackupJson = json;
        try {
            Calendar c = Calendar.getInstance();
            String name = String.format(Locale.getDefault(), "mbox_music_backup_%04d%02d%02d_%02d%02d.json",
                    c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                    c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, name);
            host.startActivityForResult(intent, AudioPlayerActivity.REQUEST_MUSIC_BACKUP_EXPORT);
        } catch (Throwable th) {
            host.pendingMusicBackupJson = null;
            host.toast(host.getString(R.string.music_backup_export_failed));
        }
    }

    void importMusicBackup() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            host.startActivityForResult(intent, AudioPlayerActivity.REQUEST_MUSIC_BACKUP_IMPORT);
        } catch (Throwable th) {
            host.toast(host.getString(R.string.music_backup_read_failed));
        }
    }

    void handleMusicBackupExportResult(Uri uri) {
        if (uri == null || TextUtils.isEmpty(host.pendingMusicBackupJson)) return;
        String payload = host.pendingMusicBackupJson;
        host.pendingMusicBackupJson = null;
        try (java.io.OutputStream out = host.getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IllegalStateException();
            out.write(payload.getBytes("UTF-8"));
            out.flush();
            MusicBackupUtil.Counts counts = MusicBackupUtil.localCounts(host);
            host.toast(host.getString(R.string.music_backup_export_done, counts.describe()));
        } catch (Throwable th) {
            host.toast(host.getString(R.string.music_backup_export_failed));
        }
    }

    void handleMusicBackupImportResult(Uri uri) {
        if (uri == null) return;
        String raw = readTextLimited(uri, 16 * 1024 * 1024);
        MusicBackupUtil.Counts counts = MusicBackupUtil.preview(raw);
        if (counts == null) {
            host.toast(host.getString(R.string.music_backup_invalid));
            return;
        }
        new com.github.tvbox.osc.ui.dialog.MusicConfirmDialog(host,
                host.getString(R.string.music_backup_import),
                host.getString(R.string.music_backup_import_confirm, counts.describe()),
                host.getString(R.string.music_backup_import_confirm_btn), () -> {
            try {
                int restored = MusicBackupUtil.restore(host, raw);
                // 音源脚本、配置等按新数据重新加载，尽量让恢复结果在当前会话即时生效
                host.loadSources();
                // 远程音源再按 origin 重新下载最新正文（失败则沿用刚恢复/本地的脚本文件）
                host.redownloadRemoteSources();
                refreshMusicBackupLabel();
                host.settingsController.refreshSettingsLabels();
                // 画像 / 我的页时长与列表 / 自定义音效预设恢复后立刻重算重绘
                host.settingsController.buildStatsPage(false);
                host.collectionController.buildMinePage();
                buildPresetCards();
                refreshEffectPage();
                host.toast(host.getString(R.string.music_backup_import_done, restored));
            } catch (Throwable th) {
                host.toast(host.getString(R.string.music_backup_read_failed));
            }
        }).show();
    }

    void exportPresets() {
        String json = SoundPresetStore.exportJson(host);
        if (TextUtils.isEmpty(json)) {
            host.toast(host.getString(R.string.music_effect_export_failed));
            return;
        }
        host.pendingExportJson = json;
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "mbox_effect_presets.json");
            host.startActivityForResult(intent, AudioPlayerActivity.REQUEST_EFFECT_EXPORT);
        } catch (Throwable th) {
            host.toast(host.getString(R.string.music_effect_export_failed));
        }
    }

    void importPresets() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            // 部分机型不给 application/json 过滤，放开成任意文件更稳
            intent.setType("*/*");
            host.startActivityForResult(intent, AudioPlayerActivity.REQUEST_EFFECT_IMPORT);
        } catch (Throwable th) {
            host.toast(host.getString(R.string.music_effect_import_failed));
        }
    }

    void handleExportResult(Uri uri) {
        if (uri == null || TextUtils.isEmpty(host.pendingExportJson)) return;
        try (java.io.OutputStream out = host.getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IllegalStateException();
            out.write(host.pendingExportJson.getBytes("UTF-8"));
            out.flush();
            host.toast(host.getString(R.string.music_effect_export_done));
        } catch (Throwable th) {
            host.toast(host.getString(R.string.music_effect_export_failed));
        } finally {
            host.pendingExportJson = null;
        }
    }

    void handleImportResult(Uri uri) {
        if (uri == null) return;
        String raw = readTextLimited(uri, 256 * 1024);
        if (TextUtils.isEmpty(raw)) {
            host.toast(host.getString(R.string.music_effect_import_failed));
            return;
        }
        int count = SoundPresetStore.importJson(host, raw);
        if (count < 0) {
            host.toast(host.getString(R.string.music_effect_import_failed));
        } else if (count == 0) {
            host.toast(host.getString(R.string.music_effect_import_empty));
        } else {
            buildPresetCards();
            refreshEffectPage();
            host.toast(host.getString(R.string.music_effect_import_done, count));
        }
    }

    String readTextLimited(Uri uri, int limit) {
        try (java.io.InputStream in = host.getContentResolver().openInputStream(uri)) {
            if (in == null) return "";
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) > 0) {
                total += read;
                if (total > limit) return "";
                bos.write(buffer, 0, read);
            }
            return bos.toString("UTF-8");
        } catch (Throwable th) {
            return "";
        }
    }

    void buildModeRows() {
        if (host.effectModeList == null) return;
        host.effectModeList.removeAllViews();
        String[] names = {
                host.getString(R.string.music_effect_system_auto),
                host.getString(R.string.music_effect_system_software),
                host.getString(R.string.music_effect_system_system)
        };
        String[] descs = {
                host.getString(R.string.music_effect_system_auto_desc),
                host.getString(R.string.music_effect_system_software_desc),
                host.getString(R.string.music_effect_system_system_desc)
        };
        for (int i = 0; i < names.length; i++) {
            final int mode = i;
            View row = host.getLayoutInflater().inflate(R.layout.item_effect_mode, host.effectModeList, false);
            ((TextView) row.findViewById(R.id.tvQualityName)).setText(names[i]);
            ((TextView) row.findViewById(R.id.tvQualityDesc)).setText(descs[i]);
            row.setOnClickListener(v -> {
                host.systemEffectMode = mode;
                saveSystemEffectMode();
                updateSystemTakeover();
                refreshEffectPage();
            });
            host.effectModeList.addView(row);
        }
    }

    /**
     * 进音效页，并记住是从哪进来的。设置页进来的要退回设置页，
     * 歌曲抽屉进来的退回播放页，不然从设置点进来再返回会直接跳去播放界面。
     */
    void openEffectPage(int from) {
        host.effectReturnPage = from == AudioPlayerActivity.PAGE_EFFECT ? AudioPlayerActivity.PAGE_NOW_PLAYING : from;
        // 播放列表浮层盖在页面之上，进二级页前先收起来
        if (host.panelVisible) host.hidePanel();
        host.showPage(AudioPlayerActivity.PAGE_EFFECT, true);
    }

    /** 音效总开关（底部开关）：true = 旁通（直出，不做任何处理） */
    void setUserBypass(boolean bypass) {
        if (host.soundEffects == null) return;
        host.soundEffects.setUserBypass(bypass);
        refreshEffectPage();
    }

    /** 套用某个预设：顺手把音效总开关打开，再存一次当前路由状态 */
    void applyEffectPreset(String id) {
        if (host.soundEffects == null || TextUtils.isEmpty(id)) return;
        if (host.soundEffects.isUserBypass()) host.soundEffects.setUserBypass(false);
        applyScenePreset(id);
        saveActiveRouteState();
        refreshEffectPage();
    }

    /** 切换顶部标签：0 乾坤音效 / 1 苍穹音效 / 2 天工音效 / 3 高级配置 */
    void selectEffectTab(int tab) {
        host.effectTab = Math.max(0, Math.min(3, tab));
        if (host.effectTabGalaxy != null) {
            host.effectTabGalaxy.setVisibility(host.effectTab == 0 ? View.VISIBLE : View.GONE);
        }
        if (host.effectTabViper != null) {
            host.effectTabViper.setVisibility(host.effectTab == 1 ? View.VISIBLE : View.GONE);
        }
        if (host.effectTabAmbient != null) {
            host.effectTabAmbient.setVisibility(host.effectTab == 2 ? View.VISIBLE : View.GONE);
        }
        if (host.effectTabConfig != null) {
            host.effectTabConfig.setVisibility(host.effectTab == 3 ? View.VISIBLE : View.GONE);
        }
        int active = ThemeUtil.resolveColor(host, R.color.ui_text_primary);
        int idle = ThemeUtil.resolveColor(host, R.color.ui_text_secondary);
        if (host.tvEffectTabGalaxy != null) host.tvEffectTabGalaxy.setTextColor(host.effectTab == 0 ? active : idle);
        if (host.tvEffectTabViper != null) host.tvEffectTabViper.setTextColor(host.effectTab == 1 ? active : idle);
        if (host.tvEffectTabAmbient != null) host.tvEffectTabAmbient.setTextColor(host.effectTab == 2 ? active : idle);
        if (host.tvEffectTabConfig != null) host.tvEffectTabConfig.setTextColor(host.effectTab == 3 ? active : idle);
        if (host.indEffectTabGalaxy != null) {
            host.indEffectTabGalaxy.setVisibility(host.effectTab == 0 ? View.VISIBLE : View.INVISIBLE);
        }
        if (host.indEffectTabViper != null) {
            host.indEffectTabViper.setVisibility(host.effectTab == 1 ? View.VISIBLE : View.INVISIBLE);
        }
        if (host.indEffectTabAmbient != null) {
            host.indEffectTabAmbient.setVisibility(host.effectTab == 2 ? View.VISIBLE : View.INVISIBLE);
        }
        if (host.indEffectTabConfig != null) {
            host.indEffectTabConfig.setVisibility(host.effectTab == 3 ? View.VISIBLE : View.INVISIBLE);
        }
    }

    /** 点顶部标签：切页并回到顶部，避免上一页滚动位置带过来 */
    void onEffectTabClicked(int tab) {
        selectEffectTab(tab);
        if (host.effectScroll != null) host.effectScroll.scrollTo(0, 0);
    }

    /** 二级页：按三个标签重建预设内容 */
    void buildPresetCards() {
        if (host.soundEffects == null) return;
        renderEffectHero();
        renderShowcaseList(host.effectGalaxyList, SoundPresetStore.styles());
        renderViperGrid();
        renderShowcaseList(host.effectAmbientList, SoundPresetStore.scenes());
        List<SoundPreset> custom = SoundPresetStore.loadCustom(host);
        if (host.effectCustomSection != null) {
            host.effectCustomSection.setVisibility(custom.isEmpty() ? View.GONE : View.VISIBLE);
        }
        fillPresetRow(host.effectCustomList, custom, null);
        updatePresetBadges();
        selectEffectTab(host.effectTab);
    }

    /** 顶部轮播：三张特色预设，点卡片切下一张，点圆点直达 */
    void renderEffectHero() {
        if (host.tvHeroName == null) return;
        int count = AudioPlayerActivity.EFFECT_HERO_PRESETS.length;
        if (count == 0) return;
        host.heroIndex = ((host.heroIndex % count) + count) % count;
        SoundPreset preset = SoundPresetStore.findPreset(host, AudioPlayerActivity.EFFECT_HERO_PRESETS[host.heroIndex]);
        if (preset == null) preset = SoundPresetStore.findPreset(host, "flat");
        if (preset != null) {
            host.tvHeroName.setText(preset.nameRes != 0 ? host.getString(preset.nameRes) : preset.name);
            if (host.tvHeroDesc != null) {
                host.tvHeroDesc.setText(preset.descRes != 0 ? host.getString(preset.descRes) : preset.summary());
            }
            if (host.ivHeroIcon != null) host.ivHeroIcon.setImageResource(host.presetIcon(preset.id));
        }
        if (host.effectHeroView != null) host.effectHeroView.setVariant(host.heroIndex);
        updateHeroUseState();
        if (host.effectHeroDots != null) {
            host.effectHeroDots.removeAllViews();
            for (int i = 0; i < count; i++) {
                final int index = i;
                int size = host.dp(i == host.heroIndex ? 8 : 6);
                View dot = new View(host);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
                lp.setMarginStart(host.dp(5));
                lp.setMarginEnd(host.dp(5));
                dot.setLayoutParams(lp);
                dot.setBackgroundResource(R.drawable.bg_effect_dot);
                dot.setAlpha(i == host.heroIndex ? 1f : 0.28f);
                dot.setClickable(true);
                dot.setOnClickListener(v -> {
                    host.heroIndex = index;
                    renderEffectHero();
                });
                host.effectHeroDots.addView(dot);
            }
        }
    }

    void updateHeroUseState() {
        if (host.btnHeroUse == null || host.soundEffects == null || AudioPlayerActivity.EFFECT_HERO_PRESETS.length == 0) return;
        String id = AudioPlayerActivity.EFFECT_HERO_PRESETS[host.heroIndex % AudioPlayerActivity.EFFECT_HERO_PRESETS.length];
        boolean using = id.equals(host.activePresetId) && !host.soundEffects.isUserBypass();
        host.btnHeroUse.setText(using ? R.string.music_effect_in_use : R.string.music_effect_use);
        host.btnHeroUse.setBackgroundResource(using
                ? R.drawable.bg_effect_use_pill_on : R.drawable.bg_effect_use_pill);
        host.btnHeroUse.setTextColor(ThemeUtil.resolveColor(host,
                using ? R.color.ui_on_accent : R.color.ui_accent));
    }

    void renderShowcaseList(LinearLayout container, List<SoundPreset> presets) {
        if (container == null) return;
        container.removeAllViews();
        for (final SoundPreset preset : presets) {
            View row = host.getLayoutInflater().inflate(R.layout.item_effect_showcase, container, false);
            ((TextView) row.findViewById(R.id.tvPresetName)).setText(
                    preset.nameRes != 0 ? host.getString(preset.nameRes) : preset.name);
            ((TextView) row.findViewById(R.id.tvPresetDesc)).setText(
                    preset.descRes != 0 ? host.getString(preset.descRes) : preset.summary());
            ImageView icon = row.findViewById(R.id.ivPresetIcon);
            if (icon != null) icon.setImageResource(host.presetIcon(preset.id));
            row.setTag(preset.id);
            row.setOnClickListener(v -> applyEffectPreset(preset.id));
            row.setOnLongClickListener(v -> {
                showPresetActions(preset);
                return true;
            });
            container.addView(row);
        }
        applyShowcaseStates(container);
    }

    /** 苍穹音效：两列宫格，六项特色功能各对应一条内置预设 */
    void renderViperGrid() {
        if (host.effectViperGrid == null) return;
        host.effectViperGrid.removeAllViews();
        String[][] cards = {
                {"smart", host.getString(R.string.music_effect_viper_smart), host.getString(R.string.music_effect_viper_smart_desc)},
                {"hifi", host.getString(R.string.music_effect_viper_hifi), host.getString(R.string.music_effect_viper_hifi_desc)},
                {"spatial", host.getString(R.string.music_effect_viper_spatial), host.getString(R.string.music_effect_viper_spatial_desc)},
                {"bass", host.getString(R.string.music_effect_viper_bass), host.getString(R.string.music_effect_viper_bass_desc)},
                {"live", host.getString(R.string.music_effect_viper_live), host.getString(R.string.music_effect_viper_live_desc)},
                {"vocal", host.getString(R.string.music_effect_viper_vocal), host.getString(R.string.music_effect_viper_vocal_desc)}
        };
        LinearLayout rowView = null;
        for (int i = 0; i < cards.length; i++) {
            if (i % 2 == 0) {
                rowView = new LinearLayout(host);
                rowView.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = host.dp(10);
                rowView.setLayoutParams(rlp);
                host.effectViperGrid.addView(rowView);
            }
            final String presetId = cards[i][0];
            View card = host.getLayoutInflater().inflate(R.layout.item_effect_viper, rowView, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 2 == 1) {
                lp.leftMargin = host.dp(10);
                lp.setMarginStart(host.dp(10));
            }
            card.setLayoutParams(lp);
            ((TextView) card.findViewById(R.id.tvPresetName)).setText(cards[i][1]);
            ((TextView) card.findViewById(R.id.tvPresetDesc)).setText(cards[i][2]);
            ImageView icon = card.findViewById(R.id.ivPresetIcon);
            if (icon != null) icon.setImageResource(host.presetIcon(presetId));
            card.setTag(presetId);
            card.setOnClickListener(v -> applyEffectPreset(presetId));
            rowView.addView(card);
            // 奇数个时补一个空位，最后一张别被拉满整行
            if (i % 2 == 0 && i == cards.length - 1) {
                View spacer = new View(host);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, 1, 1f);
                sp.leftMargin = host.dp(10);
                sp.setMarginStart(host.dp(10));
                spacer.setLayoutParams(sp);
                rowView.addView(spacer);
            }
        }
        applyViperStates();
    }

    void applyShowcaseStates(LinearLayout list) {
        if (list == null || host.soundEffects == null) return;
        boolean bypassed = host.soundEffects.isUserBypass();
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            Object tag = row.getTag();
            boolean selected = tag != null && tag.equals(host.activePresetId) && !bypassed;
            row.setSelected(selected);
            TextView name = row.findViewById(R.id.tvPresetName);
            if (name != null) {
                name.setTextColor(ThemeUtil.resolveColor(host,
                        selected ? R.color.ui_accent : R.color.ui_text_primary));
            }
            TextView use = row.findViewById(R.id.btnPresetUse);
            if (use != null) {
                use.setText(selected ? R.string.music_effect_in_use : R.string.music_effect_use);
                use.setBackgroundResource(selected
                        ? R.drawable.bg_effect_use_pill_on : R.drawable.bg_effect_use_pill);
                use.setTextColor(ThemeUtil.resolveColor(host,
                        selected ? R.color.ui_on_accent : R.color.ui_accent));
            }
        }
    }

    void applyViperStates() {
        if (host.effectViperGrid == null || host.soundEffects == null) return;
        boolean bypassed = host.soundEffects.isUserBypass();
        for (int r = 0; r < host.effectViperGrid.getChildCount(); r++) {
            View row = host.effectViperGrid.getChildAt(r);
            if (!(row instanceof ViewGroup)) continue;
            ViewGroup group = (ViewGroup) row;
            for (int c = 0; c < group.getChildCount(); c++) {
                View card = group.getChildAt(c);
                Object tag = card.getTag();
                if (tag == null) continue;
                boolean selected = tag.equals(host.activePresetId) && !bypassed;
                card.setSelected(selected);
                TextView name = card.findViewById(R.id.tvPresetName);
                if (name != null) {
                    name.setTextColor(ThemeUtil.resolveColor(host,
                            selected ? R.color.ui_accent : R.color.ui_text_primary));
                }
            }
        }
    }

    /**
     * 抽屉：只有一条横滑列表，风格在前、场景居中、自定义收尾。
     *
     * @param afterApply 选完预设后的额外同步（抽屉里要顺带刷新手上的两个快捷滑块）
     */
    void buildPresetCards(LinearLayout container, final Runnable afterApply) {
        if (container == null || host.soundEffects == null) return;
        List<SoundPreset> all = new ArrayList<>(SoundPresetStore.styles());
        all.addAll(SoundPresetStore.features());
        all.addAll(SoundPresetStore.scenes());
        all.addAll(SoundPresetStore.loadCustom(host));
        fillPresetRow(container, all, afterApply);
        updatePresetBadges();
    }

    void fillPresetRow(LinearLayout container, List<SoundPreset> presets,
    final Runnable afterApply) {
        if (container == null) return;
        container.removeAllViews();
        for (final SoundPreset preset : presets) {
            View card = host.getLayoutInflater().inflate(R.layout.item_effect_preset, container, false);
            String label = preset.nameRes != 0 ? host.getString(preset.nameRes) : preset.name;
            // 卡片副标题优先用人话描述；自定义预设没有描述，才回落到参数摘要
            String desc = preset.descRes != 0 ? host.getString(preset.descRes) : preset.summary();
            ((TextView) card.findViewById(R.id.tvPresetName)).setText(label);
            ((TextView) card.findViewById(R.id.tvPresetSummary)).setText(desc);
            card.setTag(preset.id);
            ViewGroup.LayoutParams params = card.getLayoutParams();
            if (params instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) params).setMarginEnd(host.dp(8));
            }
            card.setOnClickListener(v -> {
                applyScenePreset(preset.id);
                saveActiveRouteState();
                refreshEffectPage();
                if (afterApply != null) afterApply.run();
            });
            card.setOnLongClickListener(v -> {
                showPresetActions(preset);
                return true;
            });
            container.addView(card);
        }
    }

    /** 长按预设卡片：另存为；自定义预设额外给删除 */
    void showPresetActions(final SoundPreset preset) {
        final boolean custom = preset.category == SoundPreset.CATEGORY_CUSTOM;
        String[] items = custom
                ? new String[]{host.getString(R.string.music_effect_manage_save), "删除预设"}
                : new String[]{host.getString(R.string.music_effect_manage_save)};
        new android.app.AlertDialog.Builder(host)
                .setTitle(preset.nameRes != 0 ? host.getString(preset.nameRes) : preset.name)
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        host.activePresetId = preset.id;
                        applyScenePreset(preset.id);
                        showSavePresetDialog();
                    } else if (which == 1 && custom) {
                        SoundPresetStore.deleteCustom(host, preset.id);
                        if (preset.id != null && preset.id.equals(host.activePresetId)) {
                            host.activePresetId = "flat";
                            applyScenePreset("flat");
                        }
                        buildPresetCards();
                        refreshEffectPage();
                    }
                })
                .show();
    }

    /** 只更新选中态与「已修改」角标，供拖动 EQ 时高频调用 */
    void updatePresetBadges() {
        boolean modified = isActiveModified();
        applyPresetBadges(host.effectCustomList, modified);
        applyPresetBadges(host.effectSheetPresetList, modified);
        applyShowcaseStates(host.effectGalaxyList);
        applyShowcaseStates(host.effectAmbientList);
        applyViperStates();
        updateHeroUseState();
    }

    void applyPresetBadges(LinearLayout list, boolean modified) {
        if (list == null) return;
        for (int i = 0; i < list.getChildCount(); i++) {
            View card = list.getChildAt(i);
            Object tag = card.getTag();
            boolean selected = tag != null && tag.equals(host.activePresetId);
            card.findViewById(R.id.viewPresetIndicator)
                    .setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            card.findViewById(R.id.tvPresetBadge)
                    .setVisibility(selected && modified ? View.VISIBLE : View.GONE);
        }
    }

    void refreshEffectPage() {
        if (host.effectPage == null || host.soundEffects == null) return;
        updateSystemTakeover();
        refreshCompatBlock();

        boolean takeover = host.soundEffects.isSystemTakeover();
        if (host.effectStatusBar != null) {
            host.effectStatusBar.setVisibility(takeover ? View.VISIBLE : View.GONE);
            if (takeover && host.tvEffectStatus != null) {
                host.tvEffectStatus.setText(host.systemEffectMode == AudioPlayerActivity.SYSTEM_EFFECT_SYSTEM
                        ? host.getString(R.string.music_effect_system_passthrough)
                        : host.getString(R.string.music_effect_system_active));
            }
        }

        // 底部总开关：开着 = 启用当前音效，关着 = 直出（未启用）
        boolean bypassed = host.soundEffects.isUserBypass();
        if (host.swEffectEnabled != null) {
            host.bindingEffectSwitch = true;
            host.swEffectEnabled.setChecked(!bypassed);
            host.bindingEffectSwitch = false;
        }
        if (host.tvEffectEnabledTitle != null) {
            SoundPreset active = SoundPresetStore.findPreset(host, host.activePresetId);
            String name = active == null ? host.getString(R.string.music_effect_preset_flat)
                    : (active.nameRes != 0 ? host.getString(active.nameRes) : active.name);
            host.tvEffectEnabledTitle.setText(host.getString(R.string.music_effect_enable_prefix, name));
        }
        if (host.tvEffectEnabledSub != null) {
            host.tvEffectEnabledSub.setText(bypassed
                    ? R.string.music_effect_state_off : R.string.music_effect_state_on);
        }

        if (host.effectModeList != null) {
            for (int i = 0; i < host.effectModeList.getChildCount(); i++) {
                View row = host.effectModeList.getChildAt(i);
                ((ImageView) row.findViewById(R.id.ivQualityCheck)).setImageResource(
                        i == host.systemEffectMode ? R.drawable.bg_effect_check_on : R.drawable.bg_effect_check_off);
            }
        }

        if (host.effectEqView != null) {
            host.effectEqView.setGains(host.soundEffects.getEqGains());
            host.effectEqView.setBandFreqs(host.soundEffects.getEqFreqs());
            if (host.swEffectFine != null && host.swEffectFine.isChecked()) host.effectEqView.setActiveBand(host.effectFineBand);
        }
        updatePresetBadges();
        syncQuickSliders();
        if (host.swEffectFine != null && host.swEffectFine.isChecked()) refreshFinePanel();

        if (host.sbEffectBass != null) {
            host.sbEffectBass.setProgress(Math.round(host.soundEffects.getBass() * 100f));
            host.tvEffectBass.setText(Math.round(host.soundEffects.getBass() * 100f) + "%");
        }
        if (host.sbEffectReverb != null) {
            host.sbEffectReverb.setProgress(Math.round(host.soundEffects.getReverbMix() * 100f));
            host.tvEffectReverb.setText(Math.round(host.soundEffects.getReverbMix() * 100f) + "%");
        }
        if (host.sbEffectWidth != null) {
            host.sbEffectWidth.setProgress(Math.round(host.soundEffects.getWidth() * 100f));
            host.tvEffectWidth.setText(Math.round(host.soundEffects.getWidth() * 100f) + "%");
        }
        if (host.tvEffectCenter != null) {
            host.tvEffectCenter.setText(host.centerLabel(host.soundEffects.getCenterCancel()));
        }
        if (host.tvEffectCrossfeed != null) {
            host.tvEffectCrossfeed.setText(host.soundEffects.isMultichannel()
                    ? host.getString(R.string.music_effect_multichannel)
                    : host.crossfeedLabel(host.soundEffects.getCrossfeed()));
        }

        float hp = host.soundEffects.getHighPassHz();
        if (host.tvEffectHighPass != null) {
            host.tvEffectHighPass.setText(hp > 0f
                    ? Math.round(hp) + "Hz" : host.getString(R.string.music_effect_high_pass_off));
        }
        if (host.tvEffectTarget != null) {
            host.tvEffectTarget.setText(String.format(Locale.US, "%.0f LUFS", host.soundEffects.getTargetLufs()));
        }
        if (host.tvEffectLimiter != null) {
            host.tvEffectLimiter.setText(host.soundEffects.isLimiterEnabled()
                    ? host.getString(R.string.music_effect_limiter_on)
                    : host.getString(R.string.music_effect_limiter_off));
        }
        if (host.tvEffectLoudnessGain != null) {
            if (!host.soundEffects.isLoudnessEnabled()) {
                host.tvEffectLoudnessGain.setText(host.getString(R.string.music_effect_off));
            } else if (Math.abs(host.soundEffects.getLoudnessGainDb()) < 0.05f) {
                host.tvEffectLoudnessGain.setText(host.getString(R.string.music_effect_loudness_waiting));
            } else {
                host.tvEffectLoudnessGain.setText(String.format(Locale.US, "%+.1f dB",
                        host.soundEffects.getLoudnessGainDb()));
            }
        }
        if (host.tvEffectRoute != null) host.tvEffectRoute.setText(OutputRoute.labelRes(host.effectRoute));
        if (host.swEffectLoudness != null) host.swEffectLoudness.setChecked(host.soundEffects.isLoudnessEnabled());
        if (host.swEffectDeviceMemory != null) {
            host.swEffectDeviceMemory.setChecked(SoundPresetStore.isDeviceMemoryEnabled(host));
        }
    }

    /** 系统音效兼容状态块：只展示可验证的事实，不宣称厂商音效已开启 */
    void refreshCompatBlock() {
        if (host.audioCompat == null || host.swSystemCompat == null) return;
        CompatState state = host.audioCompat.getState();
        host.bindingCompatSwitch = true;
        host.swSystemCompat.setChecked(state.compatEnabled);
        host.bindingCompatSwitch = false;
        if (host.tvCompatSummary != null) {
            host.tvCompatSummary.setText(state.compatEnabled
                    ? R.string.music_compat_summary_on
                    : R.string.music_compat_summary_off);
        }
        if (host.tvCompatStatus == null) return;
        String sessionText = state.sessionAppOwned
                ? host.getString(R.string.music_compat_session_app, state.sessionId)
                : host.getString(R.string.music_compat_session_default);
        StringBuilder sb = new StringBuilder();
        sb.append(host.getString(R.string.music_compat_session_line, sessionText));
        sb.append('\n').append(host.getString(state.spatializerActive
                ? R.string.music_compat_spatial_on
                : R.string.music_compat_spatial_off));
        if (state.vendorEntryDetected) {
            sb.append('\n').append(host.getString(R.string.music_compat_vendor_detected,
                    state.detectedLabels()));
        } else {
            sb.append('\n').append(host.getString(R.string.music_compat_vendor_none));
        }
        sb.append('\n').append(host.getString(R.string.music_compat_vendor_unknown));
        sb.append('\n').append(host.getString(R.string.music_compat_note));
        host.tvCompatStatus.setText(sb.toString());
    }

    void cycleHighPass() {
        float hp = host.soundEffects.getHighPassHz();
        float next;
        if (hp <= 0f) next = 60f;
        else if (hp < 70f) next = 80f;
        else if (hp < 90f) next = 100f;
        else if (hp < 110f) next = 120f;
        else next = 0f;
        host.soundEffects.setHighPassHz(next);
        saveActiveRouteState();
        refreshEffectPage();
    }

    void cycleTargetLufs() {
        float current = host.soundEffects.getTargetLufs();
        int index = 0;
        float best = Float.MAX_VALUE;
        for (int i = 0; i < SoundEffectEngine.TARGET_LUFS.length; i++) {
            float diff = Math.abs(SoundEffectEngine.TARGET_LUFS[i] - current);
            if (diff < best) {
                best = diff;
                index = i;
            }
        }
        index = (index + 1) % SoundEffectEngine.TARGET_LUFS.length;
        host.soundEffects.setTargetLufs(SoundEffectEngine.TARGET_LUFS[index]);
        refreshEffectPage();
    }

    /** 一级入口：预设 + 低音/高音双滑块 + 旁通，覆盖轻量需求 */
    void showEffectSheet() {
        if (host.soundEffects == null) return;
        final Dialog dialog = host.showBottomSheet(R.layout.music_effect_sheet);
        dialog.findViewById(R.id.effectSheetScrim).setOnClickListener(v -> dialog.dismiss());

        final LinearLayout presetList = dialog.findViewById(R.id.sheetPresetList);
        host.effectSheetPresetList = presetList;
        dialog.setOnDismissListener(d -> host.effectSheetPresetList = null);
        final SeekBar sbBass = dialog.findViewById(R.id.sbEffectBass);
        final SeekBar sbTreble = dialog.findViewById(R.id.sbEffectTreble);
        final TextView tvBass = dialog.findViewById(R.id.tvEffectBass);
        final TextView tvTreble = dialog.findViewById(R.id.tvEffectTreble);
        syncQuickSliders(sbBass, sbTreble, tvBass, tvTreble);
        buildPresetCards(presetList, new Runnable() {
            @Override
            public void run() {
                syncQuickSliders(sbBass, sbTreble, tvBass, tvTreble);
            }
        });

        sbBass.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                applyQuickBand(0, 2, progress);
                tvBass.setText(host.quickDbText(progress));
                updatePresetBadges();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
            }
        });
        sbTreble.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                applyQuickBand(7, 9, progress);
                tvTreble.setText(host.quickDbText(progress));
                updatePresetBadges();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
            }
        });

        dialog.findViewById(R.id.btnEffectMore).setOnClickListener(v -> {
            dialog.dismiss();
            openEffectPage(host.currentPage);
        });
    }

    /** 快捷滑块是「组」操作：低音管 31/62/125Hz，高音管 4k/8k/16kHz，会覆盖这三段的独立设置 */
    void applyQuickBand(int from, int to, int progress) {
        float[] gains = host.soundEffects.getEqGains();
        float db = host.progressToDb(progress);
        for (int i = from; i <= to && i < gains.length; i++) {
            gains[i] = db;
        }
        host.soundEffects.setEqGains(gains);
    }

    void syncQuickSliders(SeekBar bass, SeekBar treble, TextView tvBass, TextView tvTreble) {
        float[] gains = host.soundEffects.getEqGains();
        int bassProgress = host.dbToProgress((gains[0] + gains[1] + gains[2]) / 3f);
        int trebleProgress = host.dbToProgress((gains[7] + gains[8] + gains[9]) / 3f);
        bass.setProgress(bassProgress);
        treble.setProgress(trebleProgress);
        tvBass.setText(host.quickDbText(bassProgress));
        tvTreble.setText(host.quickDbText(trebleProgress));
    }
    }
