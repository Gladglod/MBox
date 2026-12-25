package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.util.ThemeUtil;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.DesktopLyricWindow;
import com.github.tvbox.osc.music.LxSourceEngine;
import com.github.tvbox.osc.music.MusicAudioCache;
import com.github.tvbox.osc.music.MusicStats;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.PlayHistory;
import com.github.tvbox.osc.music.PlayRecord;
import com.github.tvbox.osc.music.dsp.SoundPreset;
import com.github.tvbox.osc.music.dsp.SoundPresetStore;
import com.github.tvbox.osc.ui.dialog.ManualResolveDialog;
import com.github.tvbox.osc.ui.dialog.SourceUrlDialog;
import com.github.tvbox.osc.ui.widget.ColorPickerView;
import com.github.tvbox.osc.ui.widget.MusicCoverView;
import com.bumptech.glide.Glide;
import androidx.media3.common.C;
import androidx.media3.common.AudioAttributes;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** 音乐设置、缓存、桌面歌词设置、统计与定时关闭；由 AudioPlayerActivity 持有，共享其播放器、页面路由与状态。 */
final class MusicSettingsController {
    final AudioPlayerActivity host;

    MusicSettingsController(AudioPlayerActivity host) {
        this.host = host;
    }

    void initSettings() {
        host.btnSettingsBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.showPage(AudioPlayerActivity.PAGE_MINE, true);
            }
        });

        // 播放设置二级页
        host.findViewById(R.id.rowPlaySettings).setOnClickListener(v -> host.showPage(AudioPlayerActivity.PAGE_PLAY_SETTINGS, true));
        host.findViewById(R.id.btnPlaySettingsBack).setOnClickListener(v -> host.onBackPressed());

        // 音效设置：完整的音效面板从这里也能进
        host.findViewById(R.id.rowEffectSettings).setOnClickListener(v -> host.effectController.openEffectPage(AudioPlayerActivity.PAGE_SETTINGS));

        // 还没做的项：给个明确提示，不做成假开关
        host.findViewById(R.id.rowDownload).setOnClickListener(
                v -> host.toast(host.getString(R.string.music_settings_soon)));
        host.findViewById(R.id.rowBlacklist).setOnClickListener(
                v -> host.toast(host.getString(R.string.music_settings_soon)));
        host.findViewById(R.id.rowTimer).setOnClickListener(v -> showTimerSheet());
        host.findViewById(R.id.rowDesktopLyric).setOnClickListener(
                v -> host.showPage(AudioPlayerActivity.PAGE_DESKTOP_LYRIC, true));
        host.findViewById(R.id.rowCacheLimit).setOnClickListener(v -> showAudioCacheLimitSheet());
        host.findViewById(R.id.rowCacheCover).setOnClickListener(v -> clearCoverCache());
        host.findViewById(R.id.rowCacheSong).setOnClickListener(v -> clearSongCache());
        host.findViewById(R.id.rowCacheAll).setOnClickListener(v -> confirmClearAllCache());
        refreshAudioCacheLimitLabel();
        refreshCacheLabels();

        // 音乐板块备份与同步
        host.findViewById(R.id.rowBackupExport).setOnClickListener(v -> host.effectController.exportMusicBackup());
        host.findViewById(R.id.rowBackupImport).setOnClickListener(v -> host.effectController.importMusicBackup());
        host.effectController.refreshMusicBackupLabel();

        host.swSettingLockLyric.setChecked(host.getSetting("lock_lyric", true));
        host.swSettingLockLyric.setOnCheckedChangeListener((button, checked) -> {
            host.saveSetting("lock_lyric", checked);
            // 歌词行推不推到锁屏/蓝牙，改完立刻按新配置重刷一次会话元数据
            host.pushNotification(true);
        });

        host.rowQuality.setOnClickListener(v -> host.showPage(AudioPlayerActivity.PAGE_QUALITY, true));

        // 播放设置里剩下的开关
        host.swAutoPlay.setChecked(host.getSetting("auto_play", true));
        host.swAutoPlay.setOnCheckedChangeListener((button, checked) -> {
            host.saveSetting("auto_play", checked);
            applyAutoPlaySetting();
        });

        host.swAutoSkipError.setChecked(host.getSetting("auto_skip_error", true));
        host.swAutoSkipError.setOnCheckedChangeListener((button, checked) ->
                host.saveSetting("auto_skip_error", checked));

        host.swHeadset.setChecked(host.getSetting("headset", true));
        host.swHeadset.setOnCheckedChangeListener((button, checked) -> {
            host.headsetControl = checked;
            host.saveSetting("headset", checked);
        });

        host.findViewById(R.id.rowPlayWithOthers).setOnClickListener(v -> {
            boolean next = !host.playWithOthers;
            host.playWithOthers = next;
            host.saveSetting("play_with_others", next);
            applyAudioFocusSetting();
            refreshSettingsLabels();
        });

        refreshSettingsLabels();
        applyAutoPlaySetting();
        applyAudioFocusSetting();
        host.btnReload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.loadSources();
            }
        });
        host.btnAddRemote.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new SourceUrlDialog(host, new SourceUrlDialog.OnConfirm() {
                    @Override
                    public void onConfirm(String url) {
                        host.downloadSource(url);
                    }
                }).show();
            }
        });
        host.btnAddLocal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.pickLocalSource();
            }
        });
        host.btnManualResolve.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                List<LxSourceEngine.SourceInfo> loaded = host.lxEngine == null
                        ? new ArrayList<LxSourceEngine.SourceInfo>() : host.lxEngine.getSources();
                String defaultSource = loaded.isEmpty() ? "" : loaded.get(0).id;
                StringBuilder platforms = new StringBuilder();
                for (LxSourceEngine.SourceInfo source : loaded) {
                    if (platforms.length() > 0) platforms.append(" · ");
                    platforms.append(source.id);
                }
                new ManualResolveDialog(host, defaultSource,
                        platforms.toString(), new ManualResolveDialog.OnConfirm() {
                            @Override
                            public void onConfirm(String source, String id, String name, String singer) {
                                host.playManual(source, id, name, singer);
                            }
                        }).show();
            }
        });
    }

    void refreshAudioCacheLimitLabel() {
        if (host.tvCacheLimit == null) return;
        host.tvCacheLimit.setText(formatCacheLimit(MusicAudioCache.getMaxBytes(host)));
    }

    String formatCacheLimit(long bytes) {
        long mb = Math.max(1L, bytes / (1024L * 1024L));
        if (mb >= 1024L) return String.format(Locale.CHINA, "%.0f GB", mb / 1024.0);
        return mb + " MB";
    }

    void showAudioCacheLimitSheet() {
        final Dialog dialog = host.showBottomSheet(R.layout.music_audio_cache_limit_sheet);
        final long[] values = {256L, 512L, 1024L, 2048L};
        final long current = MusicAudioCache.getMaxBytes(host);
        final long used = dirSize(new File(host.getCacheDir(), "music_cache"));

        ((TextView) dialog.findViewById(R.id.tvCacheLimitUsed)).setText(
                host.getString(R.string.music_cache_limit_used, formatCacheSize(used)));
        dialog.findViewById(R.id.cacheLimitScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnCacheLimitCancel).setOnClickListener(v -> dialog.dismiss());

        LinearLayout list = dialog.findViewById(R.id.cacheLimitList);
        for (long value : values) {
            final long bytes = value * 1024L * 1024L;
            final boolean selected = bytes == current;
            final boolean blocked = bytes < used;
            View row = host.getLayoutInflater().inflate(R.layout.item_music_cache_limit, list, false);
            ((TextView) row.findViewById(R.id.tvCacheLimitOption))
                    .setText(formatCacheLimit(bytes));
            TextView hint = row.findViewById(R.id.tvCacheLimitOptionHint);
            hint.setText(blocked ? R.string.music_cache_limit_blocked
                    : selected ? R.string.music_cache_limit_current
                    : R.string.music_cache_limit_available);
            if (blocked) hint.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_danger));
            row.findViewById(R.id.ivCacheLimitCheck).setVisibility(
                    selected ? View.VISIBLE : View.GONE);
            row.setAlpha(blocked ? 0.45f : 1f);
            row.setOnClickListener(v -> {
                if (blocked) {
                    host.toast(host.getString(R.string.music_cache_limit_too_small,
                            formatCacheSize(used)));
                    return;
                }
                if (!MusicAudioCache.setMaxBytes(host, bytes)) {
                    host.toast(host.getString(R.string.music_cache_limit_too_small,
                            formatCacheSize(used)));
                    return;
                }
                refreshAudioCacheLimitLabel();
                dialog.dismiss();
                host.toast(host.getString(R.string.music_cache_limit_set, formatCacheLimit(bytes)));
            });
            list.addView(row);
        }
    }

    void stopPlayerForCacheClear() {
        if (host.player != null) {
            try {
                host.player.stop();
            } catch (Throwable ignored) {
            }
            host.updatePlayButton();
        }
    }

    File[] coverCacheDirs() {
        File external = host.getExternalCacheDir();
        return new File[]{
                new File(host.getCacheDir(), "glide_cache"),
                new File(host.getCacheDir(), "image_manager_disk_cache"),
                external == null ? null : new File(external, "glide_cache"),
                external == null ? null : new File(external, "image_manager_disk_cache")
        };
    }

    File[] songCacheDirs() {
        File externalCache = host.getExternalCacheDir();
        File externalFiles = host.getExternalFilesDir(null);
        return new File[]{
                new File(host.getCacheDir(), "music_cache"),
                new File(host.getCacheDir(), "music_downloads"),
                externalCache == null ? null : new File(externalCache, "music_cache"),
                externalFiles == null ? null : new File(externalFiles, "music_cache")
        };
    }

    void refreshCacheLabels() {
        if (host.tvCacheCoverSize == null || host.tvCacheSongSize == null || host.tvCacheTotalSize == null) return;
        final int token = ++host.cacheCalcToken;
        host.tvCacheCoverSize.setText(R.string.music_cache_calculating);
        host.tvCacheSongSize.setText(R.string.music_cache_calculating);
        host.tvCacheTotalSize.setText(R.string.music_cache_calculating);
        new Thread(() -> {
            long cover = totalSize(coverCacheDirs());
            long song = totalSize(songCacheDirs());
            long total = cover + song;
            host.runOnUiThread(() -> {
                if (token != host.cacheCalcToken || host.isFinishing()) return;
                host.tvCacheCoverSize.setText(formatCacheSize(cover));
                host.tvCacheSongSize.setText(formatCacheSize(song));
                host.tvCacheTotalSize.setText(formatCacheSize(total));
            });
        }, "music-cache-size").start();
    }

    long totalSize(File[] dirs) {
        if (dirs == null) return 0;
        long total = 0;
        for (File dir : dirs) total += dirSize(dir);
        return total;
    }

    long dirSize(File file) {
        if (file == null || !file.exists()) return 0;
        if (file.isFile()) return file.length();
        long total = 0;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) total += dirSize(child);
        }
        return total;
    }

    String formatCacheSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.CHINA, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024L * 1024L) {
            return String.format(Locale.CHINA, "%.1f MB", bytes / 1048576.0);
        }
        return String.format(Locale.CHINA, "%.1f GB", bytes / 1073741824.0);
    }

    void clearCoverCache() {
        try {
            Glide.get(host).clearMemory();
        } catch (Throwable ignored) {
        }
        new Thread(() -> {
            try {
                Glide.get(host.getApplicationContext()).clearDiskCache();
            } catch (Throwable ignored) {
            }
            for (File dir : coverCacheDirs()) deleteRecursively(dir);
            host.runOnUiThread(() -> {
                refreshCacheLabels();
                host.toast(host.getString(R.string.music_cache_clear_cover_done));
            });
        }, "music-cache-cover").start();
    }

    void clearSongCache() {
        stopPlayerForCacheClear();
        new Thread(() -> {
            MusicAudioCache.clear(host.getApplicationContext());
            for (File dir : songCacheDirs()) deleteRecursively(dir);
            host.runOnUiThread(() -> {
                refreshCacheLabels();
                host.toast(host.getString(R.string.music_cache_clear_song_done));
            });
        }, "music-cache-song").start();
    }

    void confirmClearAllCache() {
        new android.app.AlertDialog.Builder(host)
                .setTitle(R.string.music_cache_all)
                .setMessage(R.string.music_cache_clear_all_confirm)
                .setNegativeButton(R.string.music_cancel, null)
                .setPositiveButton(R.string.music_cache_clear_confirm, (dialog, which) ->
                        clearAllCache())
                .show();
    }

    void clearAllCache() {
        stopPlayerForCacheClear();
        try {
            Glide.get(host).clearMemory();
        } catch (Throwable ignored) {
        }
        new Thread(() -> {
            try {
                Glide.get(host.getApplicationContext()).clearDiskCache();
            } catch (Throwable ignored) {
            }
            MusicAudioCache.clear(host.getApplicationContext());
            for (File dir : coverCacheDirs()) deleteRecursively(dir);
            for (File dir : songCacheDirs()) deleteRecursively(dir);
            host.runOnUiThread(() -> {
                refreshCacheLabels();
                host.toast(host.getString(R.string.music_cache_cleared));
            });
        }, "music-cache-all").start();
    }

    void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursively(child);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    void initDesktopLyricPage() {
        host.desktopLyric = new DesktopLyricWindow(host);
        host.headsetControl = host.getSetting("headset", true);
        host.backgroundPlay = host.getSetting("background_play", true);

        host.findViewById(R.id.btnDlBack).setOnClickListener(v -> host.showPage(AudioPlayerActivity.PAGE_SETTINGS, true));

        host.swDlEnable.setChecked(host.getSetting("desktop_lyric", false));
        host.swDlEnable.setOnCheckedChangeListener((button, checked) -> {
            host.saveSetting("desktop_lyric", checked);
            applyDesktopLyricSetting(true);
            refreshSettingsLabels();
        });

        host.sbDlSize.setOnSeekBarChangeListener(simpleDlSeekListener(progress ->
                lyricPref().edit().putInt(DesktopLyricWindow.KEY_SIZE_SP,
                        DesktopLyricWindow.SIZE_MIN + progress).apply()));
        host.sbDlAlpha.setOnSeekBarChangeListener(simpleDlSeekListener(progress ->
                lyricPref().edit().putInt(DesktopLyricWindow.KEY_ALPHA_PERCENT,
                        DesktopLyricWindow.ALPHA_MIN + progress).apply()));
        host.sbDlMaxLines.setOnSeekBarChangeListener(simpleDlSeekListener(progress ->
                lyricPref().edit().putInt(DesktopLyricWindow.KEY_MAX_LINES, progress + 1).apply()));
        if (host.rowDlColor != null) host.rowDlColor.setOnClickListener(v -> showDesktopLyricColorSheet());
        buildDesktopLyricChoices();

        host.swDlLock.setChecked(host.desktopLyric != null && host.desktopLyric.isLocked());
        host.swDlLock.setOnCheckedChangeListener((button, checked) -> {
            lyricPref().edit().putBoolean(DesktopLyricWindow.KEY_LOCKED, checked).apply();
            // 锁定后要把窗口改成「点得穿」，不然它会挡住下面一层的点击
            if (host.desktopLyric != null) host.desktopLyric.applyStyle();
        });

        host.rowDlReset.setOnClickListener(v -> {
            if (host.desktopLyric != null) host.desktopLyric.resetPosition();
            host.toast(host.getString(R.string.music_dl_reset_done));
        });

        host.swDlBackground.setChecked(host.backgroundPlay);
        host.swDlBackground.setOnCheckedChangeListener((button, checked) -> {
            host.backgroundPlay = checked;
            host.saveSetting("background_play", checked);
        });

        refreshDesktopLyricLabels();
        // 上次开着桌面歌词的话，进来就把它接上
        applyDesktopLyricSetting(false);
    }

    SharedPreferences lyricPref() {
        return host.getSharedPreferences(DesktopLyricWindow.PREF, host.MODE_PRIVATE);
    }

    int desktopLyricSizeSp() {
        return Math.max(DesktopLyricWindow.SIZE_MIN, Math.min(DesktopLyricWindow.SIZE_MAX,
                lyricPref().getInt(DesktopLyricWindow.KEY_SIZE_SP, DesktopLyricWindow.SIZE_DEFAULT)));
    }

    int desktopLyricAlphaPercent() {
        return Math.max(DesktopLyricWindow.ALPHA_MIN, Math.min(DesktopLyricWindow.ALPHA_MAX,
                lyricPref().getInt(DesktopLyricWindow.KEY_ALPHA_PERCENT,
                        DesktopLyricWindow.ALPHA_DEFAULT)));
    }

    int desktopLyricMaxLines() {
        return Math.max(1, Math.min(3,
                lyricPref().getInt(DesktopLyricWindow.KEY_MAX_LINES,
                        DesktopLyricWindow.MAX_LINES_DEFAULT)));
    }

    SeekBar.OnSeekBarChangeListener simpleDlSeekListener(final DlSeekChange change) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || host.refreshingDesktopLyrics) return;
                change.onChange(progress);
                commitDesktopLyricStyle();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        };
    }

    void commitDesktopLyricStyle() {
        if (host.desktopLyric != null) {
            host.desktopLyric.applyStyle();
            if (host.desktopLyric.isShowing()) host.setCurrentLyricLine(host.currentLyricLine, host.currentLyricIndex);
        }
        refreshDesktopLyricLabels();
    }

    TextView dlChoiceChip(String label, boolean selected, final Integer dotColor,
    View.OnClickListener listener) {
        TextView chip = new TextView(host);
        chip.setText(label);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(host.dp(9), host.dp(4), host.dp(9), host.dp(4));
        chip.setClickable(true);
        chip.setFocusable(true);
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(host.dp(14));
        background.setColor(selected ? ThemeUtil.resolveColor(host, R.color.ui_accent_soft)
                : Color.TRANSPARENT);
        background.setStroke(host.dp(1), ThemeUtil.resolveColor(host,
                selected ? R.color.ui_accent : R.color.ui_text_tertiary));
        chip.setBackground(background);
        chip.setTextColor(ThemeUtil.resolveColor(host,
                selected ? R.color.ui_accent : R.color.ui_text_secondary));
        if (dotColor != null) {
            GradientDrawable dot = new GradientDrawable();
            dot.setColor(dotColor);
            dot.setCornerRadius(host.dp(4));
            dot.setSize(host.dp(12), host.dp(12));
            chip.setCompoundDrawablesWithIntrinsicBounds(dot, null, null, null);
            chip.setCompoundDrawablePadding(host.dp(4));
        }
        chip.setOnClickListener(listener);
        return chip;
    }

    void addDlChip(LinearLayout row, String label, boolean selected,
    Integer dotColor, View.OnClickListener listener) {
        if (row == null) return;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(host.dp(6));
        lp.rightMargin = host.dp(6);
        row.addView(dlChoiceChip(label, selected, dotColor, listener), lp);
    }

    void buildDesktopLyricChoices() {
        SharedPreferences pref = lyricPref();
        updateDlColorSwatch();
        if (host.dlHAlignRow != null) {
            host.dlHAlignRow.removeAllViews();
            String[] names = {
                    host.getString(R.string.music_dl_align_left), host.getString(R.string.music_dl_align_center),
                    host.getString(R.string.music_dl_align_right)
            };
            int selected = Math.max(0, Math.min(2,
                    pref.getInt(DesktopLyricWindow.KEY_H_ALIGN, DesktopLyricWindow.ALIGN_CENTER)));
            for (int i = 0; i < names.length; i++) {
                final int value = i;
                addDlChip(host.dlHAlignRow, names[i], i == selected, null, v -> {
                    lyricPref().edit().putInt(DesktopLyricWindow.KEY_H_ALIGN, value).apply();
                    if (host.desktopLyric != null) host.desktopLyric.resetPosition();
                    commitDesktopLyricStyle();
                });
            }
        }
        if (host.dlVAlignRow != null) {
            host.dlVAlignRow.removeAllViews();
            String[] names = {
                    host.getString(R.string.music_dl_align_top), host.getString(R.string.music_dl_align_middle),
                    host.getString(R.string.music_dl_align_bottom)
            };
            int selected = Math.max(0, Math.min(2,
                    pref.getInt(DesktopLyricWindow.KEY_V_ALIGN, DesktopLyricWindow.ALIGN_TOP)));
            for (int i = 0; i < names.length; i++) {
                final int value = i;
                addDlChip(host.dlVAlignRow, names[i], i == selected, null, v -> {
                    lyricPref().edit().putInt(DesktopLyricWindow.KEY_V_ALIGN, value).apply();
                    if (host.desktopLyric != null) host.desktopLyric.resetPosition();
                    commitDesktopLyricStyle();
                });
            }
        }
    }

    void refreshDesktopLyricLabels() {
        host.refreshingDesktopLyrics = true;
        if (host.sbDlSize != null) {
            host.sbDlSize.setProgress(desktopLyricSizeSp() - DesktopLyricWindow.SIZE_MIN);
        }
        if (host.sbDlAlpha != null) {
            host.sbDlAlpha.setProgress(desktopLyricAlphaPercent() - DesktopLyricWindow.ALPHA_MIN);
        }
        if (host.sbDlMaxLines != null) host.sbDlMaxLines.setProgress(desktopLyricMaxLines() - 1);
        host.refreshingDesktopLyrics = false;

        if (host.tvDlSize != null) host.tvDlSize.setText(desktopLyricSizeSp() + "sp");
        if (host.tvDlAlpha != null) host.tvDlAlpha.setText(desktopLyricAlphaPercent() + "%");
        if (host.tvDlMaxLines != null) {
            host.tvDlMaxLines.setText(host.getString(R.string.music_dl_line_count, desktopLyricMaxLines()));
        }
        if (host.swDlEnable != null) host.swDlEnable.setChecked(host.getSetting("desktop_lyric", false));
        if (host.swDlLock != null && host.desktopLyric != null) host.swDlLock.setChecked(host.desktopLyric.isLocked());
        if (host.swDlBackground != null) host.swDlBackground.setChecked(host.backgroundPlay);
        buildDesktopLyricChoices();
    }

    int desktopLyricColor() {
        int color = lyricPref().getInt(DesktopLyricWindow.KEY_COLOR, 0xFFFFFFFF);
        return color == 0 ? 0xFFFFFFFF : color;
    }

    void updateDlColorSwatch() {
        if (host.viewDlColorSwatch == null) return;
        GradientDrawable swatch = new GradientDrawable();
        swatch.setShape(GradientDrawable.OVAL);
        swatch.setColor(desktopLyricColor());
        swatch.setStroke(host.dp(1), ThemeUtil.resolveColor(host, R.color.ui_text_tertiary));
        host.viewDlColorSwatch.setBackground(swatch);
    }

    /** 字体颜色：弹出调色板让用户自己选色 */
    void showDesktopLyricColorSheet() {
        Dialog dialog = host.showBottomSheet(R.layout.music_desktop_lyric_color_sheet);
        ColorPickerView picker = dialog.findViewById(R.id.dlColorPicker);
        TextView preview = dialog.findViewById(R.id.tvDlColorPreview);
        View scrim = dialog.findViewById(R.id.dlColorScrim);
        int current = desktopLyricColor();
        if (picker != null) {
            picker.setColor(current);
            picker.setOnColorChangedListener(color -> {
                if (preview != null) preview.setTextColor(color);
            });
        }
        if (preview != null) {
            preview.setTextColor(picker != null ? picker.getColor() : current);
        }
        if (scrim != null) scrim.setOnClickListener(v -> dialog.dismiss());
        View cancel = dialog.findViewById(R.id.btnDlColorCancel);
        if (cancel != null) cancel.setOnClickListener(v -> dialog.dismiss());
        View confirm = dialog.findViewById(R.id.btnDlColorConfirm);
        if (confirm != null) confirm.setOnClickListener(v -> {
            if (picker != null) {
                lyricPref().edit().putInt(DesktopLyricWindow.KEY_COLOR, picker.getColor()).apply();
                commitDesktopLyricStyle();
            }
            dialog.dismiss();
        });
    }

    /** 按配置开 / 关桌面歌词；没权限时问一次要不要去开 */
    void applyDesktopLyricSetting(boolean notifyUser) {
        host.lyricDesktopOn = host.getSetting("desktop_lyric", false);
        if (host.desktopLyric == null) return;
        if (!host.lyricDesktopOn) {
            host.desktopLyric.hide();
            if (notifyUser) host.toast(host.getString(R.string.music_dl_off));
            return;
        }
        // 人在音乐模块里的时候不浮在界面上，只有退到后台或停在桌面歌词设置页时才显示
        boolean showHere = !host.appInForeground || host.currentPage == AudioPlayerActivity.PAGE_DESKTOP_LYRIC;
        if (!showHere) {
            host.desktopLyric.hide();
            return;
        }
        if (!DesktopLyricWindow.canDrawOverlay(host)) {
            if (notifyUser) requestOverlayPermission();
            return;
        }
        if (host.desktopLyric.isShowing()) return;
        if (host.desktopLyric.show()) {
            host.setCurrentLyricLine(host.currentLyricLine, host.currentLyricIndex);
            if (notifyUser) host.toast(host.getString(R.string.music_dl_on));
        } else if (notifyUser) {
            host.toast(host.getString(R.string.music_dl_permission_failed));
        }
    }

    void requestOverlayPermission() {
        host.toast(host.getString(R.string.music_dl_need_permission));
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + host.getPackageName()));
            host.startActivityForResult(intent, AudioPlayerActivity.REQUEST_OVERLAY);
        } catch (Throwable th) {
            host.toast(host.getString(R.string.music_dl_permission_failed));
        }
    }

    void initStatsPage() {
        host.findViewById(R.id.btnStatsBack).setOnClickListener(v -> host.showPage(AudioPlayerActivity.PAGE_MINE, true));
        host.btnStatsYear.setOnClickListener(v -> setStatsPeriod(MusicStats.PERIOD_YEAR));
        host.btnStatsMonth.setOnClickListener(v -> setStatsPeriod(MusicStats.PERIOD_MONTH));
        host.btnStatsWeek.setOnClickListener(v -> setStatsPeriod(MusicStats.PERIOD_WEEK));
        host.btnTopByCount.setOnClickListener(v -> {
            if (host.topSortByCount) return;
            host.topSortByCount = true;
            buildTopList(host.lastStats);
        });
        host.btnTopByDuration.setOnClickListener(v -> {
            if (!host.topSortByCount) return;
            host.topSortByCount = false;
            buildTopList(host.lastStats);
        });
    }

    void setStatsPeriod(int period) {
        if (host.statsPeriod == period) return;
        host.statsPeriod = period;
        buildStatsPage(true);
    }

    /** 重新算一遍画像并刷新页面；切周期、进页面都走这里 */
    void buildStatsPage(boolean animate) {
        if (host.statsPage == null || host.tvStatsDuration == null) return;
        List<PlayRecord> records = PlayHistory.load(host);
        MusicStats.Result result = MusicStats.compute(records, host.statsPeriod);
        host.lastStats = result;

        host.tvStatsPeriod.setText(result.period.title);
        animateNumber(host.tvStatsDuration, result.totalMs, true);
        animateNumber(host.tvStatsPlays, result.playCount, false);
        animateNumber(host.tvStatsSongs, result.songCount, false);
        animateNumber(host.tvStatsDays, result.activeDays, false);

        if (!result.hasPrev) {
            host.tvStatsRatio.setText(R.string.stats_ratio_none);
        } else if (result.ratioPercent > 0) {
            host.tvStatsRatio.setText(host.getString(R.string.stats_ratio_up, result.ratioPercent));
        } else if (result.ratioPercent < 0) {
            host.tvStatsRatio.setText(host.getString(R.string.stats_ratio_down, -result.ratioPercent));
        } else {
            host.tvStatsRatio.setText(R.string.stats_ratio_flat);
        }

        host.tvStatsTrendHint.setText(host.statsPeriod == MusicStats.PERIOD_YEAR
                ? R.string.stats_trend_year
                : host.statsPeriod == MusicStats.PERIOD_MONTH
                ? R.string.stats_trend_month : R.string.stats_trend_week);
        host.trendView.setData(result.trend, animate);

        buildTopList(result);
        host.hourView.setData(result.hourCounts, result.peakHour, animate);
        host.tvStatsHourHint.setText(result.peakHour >= 0
                ? host.getString(R.string.stats_peak, result.peakHour)
                : host.getString(R.string.stats_hours_hint));
        buildGenreChart(result);
        buildStatsTags(result);
    }

    /** 总览里的数字滚动：从 0 数到目标值，时长按 xh ym 格式化 */
    void animateNumber(final TextView view, final long target, final boolean asDuration) {
        if (view == null) return;
        if (host.numberAnimator != null) {
            host.numberAnimator.cancel();
            host.numberAnimator = null;
        }
        if (target <= 0) {
            view.setText(asDuration ? PlayHistory.formatTotal(0) : "0");
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(560);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                float fraction = (Float) animation.getAnimatedValue();
                long value = (long) (target * fraction);
                view.setText(asDuration ? PlayHistory.formatTotal(value) : String.valueOf(value));
            }
        });
        animator.start();
        host.numberAnimator = animator;
    }

    void buildTopList(MusicStats.Result result) {
        if (host.topListContainer == null) return;
        updateTopSortStyle();
        host.topListContainer.removeAllViews();
        if (result == null || result.topSongs.isEmpty()) {
            TextView empty = new TextView(host);
            empty.setText(R.string.stats_top_empty);
            empty.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_text_tertiary));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    host.getResources().getDimension(R.dimen.ts_16));
            empty.setPadding(0, host.dp(12), 0, host.dp(4));
            host.topListContainer.addView(empty);
            return;
        }
        List<MusicStats.TopSong> songs = new ArrayList<>(result.topSongs);
        final boolean byCount = host.topSortByCount;
        Collections.sort(songs, new Comparator<MusicStats.TopSong>() {
            @Override
            public int compare(MusicStats.TopSong a, MusicStats.TopSong b) {
                return byCount ? Integer.compare(b.count, a.count) : Long.compare(b.ms, a.ms);
            }
        });
        if (songs.size() > 10) songs = new ArrayList<>(songs.subList(0, 10));
        long max = 0;
        for (MusicStats.TopSong song : songs) {
            max = Math.max(max, byCount ? song.count : song.ms);
        }
        for (int i = 0; i < songs.size(); i++) {
            MusicStats.TopSong song = songs.get(i);
            View row = host.getLayoutInflater().inflate(R.layout.item_stats_top_row,
                    host.topListContainer, false);
            ((TextView) row.findViewById(R.id.tvTopRank)).setText(String.valueOf(i + 1));
            MusicCoverView cover = row.findViewById(R.id.ivTopCover);
            cover.setLabel(song.title);
            cover.setCornerRadiusDp(8);
            if (TextUtils.isEmpty(song.cover)) cover.setCover(null);
            else cover.setCoverUrl(song.cover);
            ((TextView) row.findViewById(R.id.tvTopTitle)).setText(song.title);
            ((TextView) row.findViewById(R.id.tvTopArtist)).setText(song.artist);
            ((TextView) row.findViewById(R.id.tvTopValue)).setText(byCount
                    ? host.getString(R.string.stats_plays_format, song.count)
                    : PlayHistory.formatTotal(song.ms));

            // 背后的条按相对长度伸缩：weight 分配比等布局完再量宽度稳
            long value = byCount ? song.count : song.ms;
            float ratio = max > 0 ? Math.max(0.12f, value / (float) max) : 0.12f;
            View fill = row.findViewById(R.id.topBarFill);
            View rest = row.findViewById(R.id.topBarRest);
            LinearLayout.LayoutParams fillParams =
                    (LinearLayout.LayoutParams) fill.getLayoutParams();
            LinearLayout.LayoutParams restParams =
                    (LinearLayout.LayoutParams) rest.getLayoutParams();
            fillParams.width = 0;
            fillParams.weight = ratio;
            restParams.width = 0;
            restParams.weight = 1f - ratio;
            fill.setLayoutParams(fillParams);
            rest.setLayoutParams(restParams);
            host.topListContainer.addView(row);
        }
    }

    void updateTopSortStyle() {
        if (host.btnTopByCount == null || host.btnTopByDuration == null) return;
        host.btnTopByCount.setTextColor(ThemeUtil.resolveColor(host,
                host.topSortByCount ? R.color.ui_accent : R.color.ui_text_tertiary));
        host.btnTopByDuration.setTextColor(ThemeUtil.resolveColor(host,
                host.topSortByCount ? R.color.ui_text_tertiary : R.color.ui_accent));
    }

    void buildGenreChart(MusicStats.Result result) {
        if (host.donutView == null || host.genreLegendContainer == null) return;
        List<com.github.tvbox.osc.ui.widget.StatsDonutView.Slice> slices = new ArrayList<>();
        long total = 0;
        for (MusicStats.GenreSlice genre : result.genres) total += Math.max(0, genre.ms);
        for (int i = 0; i < result.genres.size(); i++) {
            MusicStats.GenreSlice genre = result.genres.get(i);
            slices.add(new com.github.tvbox.osc.ui.widget.StatsDonutView.Slice(
                    genre.name, genre.ms, AudioPlayerActivity.GENRE_COLORS[i % AudioPlayerActivity.GENRE_COLORS.length]));
        }
        host.donutView.setData(slices, true);

        host.genreLegendContainer.removeAllViews();
        int limit = Math.min(result.genres.size(), 6);
        for (int i = 0; i < limit; i++) {
            MusicStats.GenreSlice genre = result.genres.get(i);
            host.genreLegendContainer.addView(buildLegendRow(genre.name,
                    AudioPlayerActivity.GENRE_COLORS[i % AudioPlayerActivity.GENRE_COLORS.length],
                    total > 0 ? Math.round(genre.ms * 100f / total) : 0));
        }
        if (limit == 0) {
            TextView empty = new TextView(host);
            empty.setText(R.string.stats_no_data);
            empty.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_text_tertiary));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    host.getResources().getDimension(R.dimen.ts_16));
            host.genreLegendContainer.addView(empty);
        }
    }

    View buildLegendRow(String name, int color, int percent) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, host.dp(3), 0, host.dp(3));

        View dot = new View(host);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(host.dp(8), host.dp(8));
        dot.setLayoutParams(dotParams);
        GradientDrawable dotBackground = new GradientDrawable();
        dotBackground.setShape(GradientDrawable.OVAL);
        dotBackground.setColor(color);
        dot.setBackground(dotBackground);
        row.addView(dot);

        TextView label = new TextView(host);
        LinearLayout.LayoutParams labelParams =
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        labelParams.leftMargin = host.dp(8);
        label.setLayoutParams(labelParams);
        label.setText(name);
        label.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_text_secondary));
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, host.getResources().getDimension(R.dimen.ts_16));
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(label);

        TextView value = new TextView(host);
        value.setText(percent + "%");
        value.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_text_tertiary));
        value.setTextSize(TypedValue.COMPLEX_UNIT_PX, host.getResources().getDimension(R.dimen.ts_16));
        row.addView(value);
        return row;
    }

    void buildStatsTags(MusicStats.Result result) {
        if (host.tvStatsTag1 == null) return;
        if (result.playCount == 0) {
            host.tvStatsTag1.setText(R.string.stats_no_data);
            host.tvStatsTag2.setText("");
            host.tvStatsTag3.setText("");
            return;
        }
        host.tvStatsTag1.setText(host.getString(R.string.stats_night, result.nightPercent));
        host.tvStatsTag2.setText(result.weekendMoreActive
                ? R.string.stats_weekend : R.string.stats_weekday);
        if (TextUtils.isEmpty(result.topArtist)) {
            host.tvStatsTag3.setText("");
        } else {
            host.tvStatsTag3.setText(host.getString(R.string.stats_artist, result.topArtist,
                    result.topArtistCount));
        }
    }

    /**
     * 这一段播放结束（切歌 / 退出模块）时把记录写进历史。
     * 只有「有效播放」才会真正落盘，判定在 {@link PlayHistory#append} 里。
     */
    void flushPlayRecord() {
        MusicTrack track = host.playRecordTrack;
        if (track == null || host.playAccumMs < 1000) {
            host.playRecordTrack = null;
            host.playAccumMs = 0;
            host.lastPlayTickAt = 0;
            return;
        }
        PlayRecord record = new PlayRecord();
        record.songId = track.id == null ? "" : track.id;
        record.source = track.source == null ? "" : track.source;
        record.title = track.title == null ? "" : track.title;
        record.artist = track.artist == null ? "" : track.artist;
        record.cover = track.cover == null ? "" : track.cover;
        record.startMs = host.playRecordStartMs;
        record.playedMs = host.playAccumMs;
        record.totalMs = host.safeDuration();
        record.genres.addAll(MusicStats.guessGenres(track.title, track.album, host.playRecordScene));
        PlayHistory.append(host, record);
        host.playRecordTrack = null;
        host.playAccumMs = 0;
        host.lastPlayTickAt = 0;
    }

    void beginPlayRecord(MusicTrack track) {
        host.playRecordTrack = track;
        host.playRecordStartMs = System.currentTimeMillis();
        host.playRecordScene = currentSceneName();
        host.playAccumMs = 0;
        host.lastPlayTickAt = 0;
    }

    /** 这首歌是从哪个歌单 / 榜单点进来的，曲风关键词会一起参考它 */
    String currentSceneName() {
        if (host.currentPage == AudioPlayerActivity.PAGE_COLLECTION_DETAIL) return host.collectionTitle;
        if (host.currentPage == AudioPlayerActivity.PAGE_CUSTOM_PLAYLIST && host.tvPltTitle != null) {
            return host.tvPltTitle.getText().toString();
        }
        if (host.listPanel != null && host.listPanel.getVisibility() == View.VISIBLE && host.tvListTitle != null) {
            return host.tvListTitle.getText().toString();
        }
        return "";
    }

    /** 我的页外面只显示总听歌时长；历史在内存里缓存着，这里只是遍历一遍 */
    long totalPlayedMs() {
        return PlayHistory.totalPlayedMs(PlayHistory.load(host));
    }

    /** 读一遍配置，把设置页上的状态文字刷新成最新 */
    void refreshSettingsLabels() {
        host.lyricDesktopOn = host.getSetting("desktop_lyric", false);
        host.playWithOthers = host.getSetting("play_with_others", false);
        host.autoPlayOnStart = host.getSetting("auto_play", true);

        if (host.tvSettingDesktopLyric != null) {
            host.tvSettingDesktopLyric.setText(host.lyricDesktopOn
                    ? R.string.music_settings_on : R.string.music_settings_off);
        }
        if (host.swSettingLockLyric != null) {
            host.swSettingLockLyric.setChecked(host.getSetting("lock_lyric", true));
        }
        if (host.tvPlayWithOthers != null) {
            host.tvPlayWithOthers.setText(host.playWithOthers
                    ? R.string.music_settings_on : R.string.music_settings_off);
        }
        refreshEffectSummary();
        refreshTimerLabel();
    }

    /** 设置页那一行的副标题：当前用的是哪个音色风格 */
    void refreshEffectSummary() {
        if (host.tvEffectSettingsSummary == null) return;
        SoundPreset active = SoundPresetStore.findPreset(host, host.activePresetId);
        if (active == null) {
            host.tvEffectSettingsSummary.setText(R.string.music_effect_summary_off);
            return;
        }
        host.tvEffectSettingsSummary.setText(active.nameRes != 0
                ? host.getString(active.nameRes) : active.name);
    }

    void restoreSleepTimer() {
        SharedPreferences pref = host.getSharedPreferences(AudioPlayerActivity.PREF_SETTINGS, host.MODE_PRIVATE);
        host.sleepTimerEnd = pref.getLong("timer_end", 0L);
        host.sleepTimerFinishCurrent = pref.getBoolean("timer_finish_current", false);
        if (host.sleepTimerEnd > 0 && host.sleepTimerEnd <= System.currentTimeMillis()) {
            host.sleepTimerEnd = 0L;
            pref.edit().remove("timer_end").apply();
        }
    }

    String timerLabel(int minutes) {
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    String timerRemainingLabel() {
        long minutes = Math.max(0L, (host.sleepTimerEnd - System.currentTimeMillis() + 59999L) / 60000L);
        return host.getString(R.string.music_timer_minutes, (int) minutes);
    }

    void refreshTimerLabel() {
        if (host.tvTimerValue != null) {
            host.tvTimerValue.setText(host.sleepTimerEnd > 0
                    ? timerRemainingLabel() : host.getString(R.string.music_settings_timer_off));
        }
    }

    int timerProgressForRemaining() {
        if (host.sleepTimerEnd <= 0) return 0;
        int remaining = (int) Math.max(0L, (host.sleepTimerEnd - System.currentTimeMillis() + 59999L) / 60000L);
        int best = 0;
        int bestDiff = Integer.MAX_VALUE;
        for (int i = 0; i < AudioPlayerActivity.TIMER_MINUTES.length; i++) {
            int diff = Math.abs(AudioPlayerActivity.TIMER_MINUTES[i] - remaining);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        return best;
    }

    void saveSleepTimer(int minutes) {
        if (minutes <= 0) {
            clearSleepTimer(false);
            host.toast(host.getString(R.string.music_settings_timer_off));
            return;
        }
        host.sleepTimerEnd = System.currentTimeMillis() + minutes * 60000L;
        host.getSharedPreferences(AudioPlayerActivity.PREF_SETTINGS, host.MODE_PRIVATE).edit()
                .putLong("timer_end", host.sleepTimerEnd).apply();
        refreshTimerLabel();
        host.toast(host.getString(R.string.music_timer_set, timerLabel(minutes)));
    }

    void clearSleepTimer(boolean notify) {
        host.sleepTimerEnd = 0L;
        host.getSharedPreferences(AudioPlayerActivity.PREF_SETTINGS, host.MODE_PRIVATE).edit().remove("timer_end").apply();
        refreshTimerLabel();
        if (notify) host.toast(host.getString(R.string.music_settings_timer_off));
    }

    void stopForSleepTimer() {
        clearSleepTimer(false);
        host.cancelAutoSkip();
        if (host.player != null && host.player.isPlaying()) host.player.pause();
        host.updatePlayButton();
        host.pushNotification(true);
        host.toast(host.getString(R.string.music_timer_reached));
    }

    void showTimerSheet() {
        Dialog dialog = host.showBottomSheet(R.layout.music_timer_sheet);
        Window window = dialog.getWindow();
        if (window != null) window.setWindowAnimations(R.style.BottomSheetDialogAnim);
        dialog.findViewById(R.id.timerScrim).setOnClickListener(v -> dialog.dismiss());

        final TextView time = dialog.findViewById(R.id.tvTimerTime);
        final ImageView check = dialog.findViewById(R.id.ivTimerFinishCheck);
        LinearLayout ticks = dialog.findViewById(R.id.timerTicks);
        if (ticks != null) {
            ticks.removeAllViews();
            for (int minute : AudioPlayerActivity.TIMER_MINUTES) {
                TextView tick = new TextView(host);
                tick.setText(String.valueOf(minute));
                tick.setGravity(Gravity.CENTER);
                tick.setTextColor(ThemeUtil.resolveColor(host, R.color.music_sheet_text_tertiary));
                tick.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                        host.getResources().getDimension(R.dimen.ts_14));
                tick.setLayoutParams(new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                ticks.addView(tick);
            }
        }
        check.setImageResource(host.sleepTimerFinishCurrent
                ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
        View finishRow = dialog.findViewById(R.id.rowTimerFinishCurrent);
        finishRow.setOnClickListener(v -> {
            host.sleepTimerFinishCurrent = !host.sleepTimerFinishCurrent;
            host.getSharedPreferences(AudioPlayerActivity.PREF_SETTINGS, host.MODE_PRIVATE).edit()
                    .putBoolean("timer_finish_current", host.sleepTimerFinishCurrent).apply();
            check.setImageResource(host.sleepTimerFinishCurrent
                    ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
        });

        SeekBar bar = dialog.findViewById(R.id.sbTimer);
        int initial = timerProgressForRemaining();
        bar.setProgress(initial);
        time.setText(timerLabel(AudioPlayerActivity.TIMER_MINUTES[initial]));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                time.setText(timerLabel(AudioPlayerActivity.TIMER_MINUTES[Math.max(0,
                        Math.min(AudioPlayerActivity.TIMER_MINUTES.length - 1, progress))]));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int progress = Math.max(0, Math.min(AudioPlayerActivity.TIMER_MINUTES.length - 1, seekBar.getProgress()));
                saveSleepTimer(AudioPlayerActivity.TIMER_MINUTES[progress]);
            }
        });
        dialog.findViewById(R.id.btnTimerCancel).setOnClickListener(v -> {
            clearSleepTimer(true);
            dialog.dismiss();
        });
    }

    /**
     * 「与其他应用一起播放」：开启时不处理音频焦点，可以和别的 App 同时出声；
     * 关闭时按系统默认，别的应用播放会顶掉本机。
     */
    void applyAudioFocusSetting() {
        if (host.player == null) return;
        host.player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(), !host.playWithOthers);
    }

    /** 「启动后自动播歌」：有上次播放的曲目就接着播，没有就播队列第一首 */
    void applyAutoPlaySetting() {
        host.autoPlayOnStart = host.getSetting("auto_play", true);
    }

    /** 播放设置子页的开关按磁盘配置重刷（setChecked 只在值变化时回调，不会误触发保存） */
    void refreshPlaySettings() {
        if (host.swAutoPlay != null) host.swAutoPlay.setChecked(host.getSetting("auto_play", true));
        if (host.swAutoSkipError != null) host.swAutoSkipError.setChecked(host.getSetting("auto_skip_error", true));
        if (host.swHeadset != null) host.swHeadset.setChecked(host.getSetting("headset", true));
        refreshSettingsLabels();
    }
    }
