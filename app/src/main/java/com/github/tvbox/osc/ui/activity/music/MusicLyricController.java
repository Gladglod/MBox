package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.util.ThemeUtil;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.appcompat.widget.SwitchCompat;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.Lyric;
import com.github.tvbox.osc.music.MusicSourceBalancer;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.api.PlatformApi;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 歌词页、歌词加载、逐字高亮、校准与样式；由 AudioPlayerActivity 持有，共享其播放器、页面路由与状态。 */
final class MusicLyricController {
    final AudioPlayerActivity host;

    MusicLyricController(AudioPlayerActivity host) {
        this.host = host;
    }

    void applyLyricVisibility() {
        if (host.coverBlock == null || host.lyricBlock == null) return;
        boolean show = host.lyricsVisible;
        host.coverBlock.setVisibility(show ? View.GONE : View.VISIBLE);
        host.lyricBlock.setVisibility(show ? View.VISIBLE : View.GONE);
        // 歌词展开时垂直方向归歌词自己滚，卡片切歌先让开
        if (host.playerRoot instanceof com.github.tvbox.osc.ui.widget.SwipeCardLayout) {
            ((com.github.tvbox.osc.ui.widget.SwipeCardLayout) host.playerRoot).setSwipeEnabled(!show);
        }
    }

    void initLyricPage() {
        host.btnLyricClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.showPage(AudioPlayerActivity.PAGE_NOW_PLAYING, true);
            }
        });
        host.btnLyricPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.togglePlay();
            }
        });
        host.btnLyricNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.playNext(true);
            }
        });
        host.btnLyricFavIcon.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MusicTrack track = host.currentTrack();
                if (track != null) {
                    host.collectionController.toggleFavorite(track);
                    refreshLyricFavIcon();
                }
            }
        });
        host.btnLyricSing.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLyricSourceSheet();
            }
        });
        host.btnLyricConfig.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLyricConfigDialog();
            }
        });
        // 手动拖歌词时先不自动跟随，停手 3 秒再回到当前行
        host.lyricScroll.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                    onLyricScrollTouched();
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    onLyricScrollTouched();
                }
                return false;
            }
        });
        host.lyricSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || host.player == null) return;
                long duration = host.safeDuration();
                if (duration > 0) host.player.seekTo(duration * progress / 1000);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                host.userSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                host.userSeeking = false;
            }
        });
        initLyricCalibrate();
    }

    void openLyricPage() {
        // 收起播放页内的展开歌词态，避免返回后停在遮罩/无封面的中间状态
        if (host.lyricsVisible) {
            host.lyricsVisible = false;
            applyLyricVisibility();
        }
        host.showPage(AudioPlayerActivity.PAGE_LYRIC, true);
        MusicTrack track = host.currentTrack();
        if (track == null) return;
        refreshLyricPageTrack(track);
        host.lyricSeekBar.setProgress(host.seekBar.getProgress());
        // 进来就直接停在正在唱的这一句，不等下一句切换才滚过去
        scrollLyricToCurrent(false);
        startLyricTicker();
    }

    /** 歌词页停留时切歌（下一首/手势/面板选歌）要整页跟着换 */
    void refreshLyricPageTrack(MusicTrack track) {
        exitLyricCalibration();
        host.tvLyricTitle.setText(track.title);
        host.tvLyricArtist.setText(track.artist);
        host.ivLyricCover.setLabel(track.title);
        host.ivLyricCover.setCornerRadiusDp(12);
        if (TextUtils.isEmpty(track.cover)) host.ivLyricCover.setCover(null);
        else host.ivLyricCover.setCoverUrl(track.cover);
        refreshLyricFavIcon();
        loadLyric(track);
        renderLyricLines();
        host.currentLyricIndex = -2;
        host.lyricBrowsing = false;
        updateLyricHighlight(host.player == null ? 0 : host.player.getCurrentPosition());
        scrollLyricToCurrent(false);
        startLyricTicker();
    }

    void refreshLyricFavIcon() {
        MusicTrack track = host.currentTrack();
        if (host.btnLyricFavIcon == null || track == null) return;
        applyFavoriteIcon(host.btnLyricFavIcon, host.isFavorite(track));
    }

    /** 收藏用实心红心，未收藏是空心描边 */
    void applyFavoriteIcon(ImageView icon, boolean favorite) {
        if (icon == null) return;
        boolean playerFav = icon.getId() == R.id.ivFavIcon;
        if (playerFav) {
            // 播放页用用户指定的收藏图标，选中态只换颜色、不换图形
            icon.setImageResource(R.drawable.ic_music_favorite_page);
        } else {
            icon.setImageResource(favorite
                    ? R.drawable.ic_music_heart_filled : R.drawable.ic_music_heart);
        }
        icon.setColorFilter(ThemeUtil.resolveColor(host, favorite
                ? R.color.music_favorite_red : R.color.ui_text_secondary));
    }

    /** 用接口拿到的 LRC 重建歌词行 */
    void renderLyricLines() {
        if (host.lyricCalibrating) exitLyricCalibration();
        host.lyricViews.clear();
        host.lyricLines.removeAllViews();
        if (host.lyricData.isEmpty()) {
            if (host.btnLyricCalibrate != null) host.btnLyricCalibrate.setVisibility(View.GONE);
            TextView empty = new TextView(host);
            empty.setText(TextUtils.isEmpty(host.lyricError)
                    ? host.getString(R.string.music_lyric_no_data) : host.lyricError);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setOnClickListener(v -> {
                MusicTrack current = host.currentTrack();
                if (current != null) {
                    // 手动点重试：绕过短期负缓存，用户明确要求再试一次
                    host.lyricFailureCache.remove(current.source + ":" + current.id);
                }
                host.lyricError = "";
                host.lyricCacheKey = "";
                loadLyric(current);
            });
            empty.setTextSize(TypedValue.COMPLEX_UNIT_PX, host.spToPx(host.lyricSizeSp));
            empty.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_text_tertiary));
            empty.setPadding(0, host.dp(16), 0, host.dp(16));
            host.lyricLines.addView(empty);
            host.lyricViews.add(empty);
            return;
        }
        for (int i = 0; i < host.lyricData.size(); i++) {
            final int index = i;
            TextView line = new TextView(host);
            line.setText(host.lyricData.get(i).text);
            line.setGravity(Gravity.CENTER_HORIZONTAL);
            line.setPadding(0, host.dp(12), 0, host.dp(12));
            // 点哪句就跳到哪句，方便来回找副歌
            line.setOnClickListener(v -> seekToLyricLine(index));
            host.lyricLines.addView(line);
            host.lyricViews.add(line);
        }
        host.currentLyricIndex = -2;
        host.lyricWordCursor = -1;
        if (host.btnLyricCalibrate != null) host.btnLyricCalibrate.setVisibility(View.VISIBLE);
        applyLyricStyle();
    }

    /** 按平台拉歌词（含逐字）；用户选了歌词来源就只从那个平台取，否则当前平台优先、没有就跨平台找 */
    void loadLyric(MusicTrack track) {
        if (track == null) return;
        if (track.isLocal()) {
            host.lyricOffsetMs = 0L;
            return;
        }
        final String key = track.source + ":" + track.id;
        if (key.equals(host.lyricCacheKey)) return;
        host.lyricCacheKey = key;
        host.lyricOffsetMs = loadLyricOffset(key);
        host.lyricError = "";
        host.lyricEndMs = 0L;
        host.lyricPlatform = "";
        host.lyricDurationChecked = false;
        host.lyricData.clear();
        host.lyricHasRealWords = false;
        final int token = ++host.lyricToken;
        cancelLyricTimeout();
        // 刚确认过没有歌词的曲目，先别再打一圈接口；点歌词行仍可手动重试
        Long failedAt = host.lyricFailureCache.get(key);
        if (failedAt != null && System.currentTimeMillis() - failedAt < AudioPlayerActivity.LYRIC_NEGATIVE_CACHE_MS) {
            showLyricError(host.getString(R.string.music_lyric_no_data));
            return;
        }
        host.lyricFailureCache.remove(key);
        final String title = track.title;
        final String artist = track.artist;
        final String source = track.source;
        final List<String> ranked = rankedLyricPlatforms(source);
        // 所有平台都在冷却时仍要试一次，否则永远没人恢复
        if (ranked.isEmpty()) ranked.addAll(host.browsePlatforms());
        host.lyricTimeoutRunnable = new Runnable() {
            @Override
            public void run() {
                if (host.isFinishing() || token != host.lyricToken) return;
                for (String platform : ranked) {
                    host.sourceBalancer.recordFailure(platform, MusicSourceBalancer.LANE_LYRIC, "歌词加载超时");
                }
                lyricFailed(token, key, host.getString(R.string.music_lyric_timeout));
            }
        };
        host.lyricTimeoutHandler.postDelayed(host.lyricTimeoutRunnable, AudioPlayerActivity.LYRIC_TIMEOUT_MS);
        String preferred = loadLyricSourcePref(key);
        host.lyricManualPick = !TextUtils.isEmpty(preferred);
        if (!TextUtils.isEmpty(preferred)) {
            // 用户手动指定了歌词来源：先走这个平台，失败再回落到自动匹配
            loadLyricFromPlatform(preferred, track, token, key, ranked, true);
            return;
        }
        loadLyricAuto(track, token, key, ranked);
    }

    /** 自动流程：先取当前播放平台，没有就按健康度跨平台找同名同歌手 */
    void loadLyricAuto(final MusicTrack track, final int token, final String key,
    final List<String> ranked) {
        final String title = track.title;
        final String artist = track.artist;
        final String source = track.source;
        PlatformApi.lyricRich(source, track.id, title, artist,
                new PlatformApi.LyricRichCallback() {
                    @Override
                    public void onResult(PlatformApi.LyricResult result) {
                        if (host.isFinishing() || token != host.lyricToken) return;
                        cancelLyricTimeout();
                        host.sourceBalancer.recordSuccess(source, MusicSourceBalancer.LANE_LYRIC);
                        host.lyricFailureCache.remove(key);
                        host.lyricPlatform = source;
                        applyLyric(result);
                    }

                    @Override
                    public void onError(String message) {
                        if (host.isFinishing() || token != host.lyricToken) return;
                        host.sourceBalancer.recordFailure(source, MusicSourceBalancer.LANE_LYRIC, message);
                        // 本平台没歌词：按健康度去别的平台找，找到就无缝换过来
                        PlatformApi.lyricRichFallback(title, artist, ranked, "",
                                new PlatformApi.LyricRichCallback() {
                                    @Override
                                    public void onResult(PlatformApi.LyricResult result) {
                                        if (host.isFinishing() || token != host.lyricToken) return;
                                        cancelLyricTimeout();
                                        host.lyricFailureCache.remove(key);
                                        applyLyric(result);
                                    }

                                    @Override
                                    public void onError(String error) {
                                        if (host.isFinishing() || token != host.lyricToken) return;
                                        lyricFailed(token, key, message);
                                    }
                                }, new PlatformApi.LyricAttemptListener() {
                                    @Override
                                    public void onAttempt(String platform, boolean success, String msg) {
                                        if (success) host.sourceBalancer.recordSuccess(platform, MusicSourceBalancer.LANE_LYRIC);
                                        else host.sourceBalancer.recordFailure(platform, MusicSourceBalancer.LANE_LYRIC, msg);
                                    }
                                });
                    }
                });
    }

    /** 从指定平台取歌词：当前平台直接按 id 取，其它平台先按歌名+歌手搜到同款再取 */
    void loadLyricFromPlatform(final String platform, final MusicTrack track,
            final int token, final String key,
    final List<String> ranked, final boolean fallbackToAuto) {
        fetchLyricFromPlatform(platform, track, new PlatformApi.LyricRichCallback() {
            @Override
            public void onResult(PlatformApi.LyricResult result) {
                if (host.isFinishing() || token != host.lyricToken) return;
                cancelLyricTimeout();
                host.sourceBalancer.recordSuccess(platform, MusicSourceBalancer.LANE_LYRIC);
                host.lyricFailureCache.remove(key);
                host.lyricPlatform = platform;
                applyLyric(result);
            }

            @Override
            public void onError(String message) {
                if (host.isFinishing() || token != host.lyricToken) return;
                host.sourceBalancer.recordFailure(platform, MusicSourceBalancer.LANE_LYRIC, message);
                if (fallbackToAuto) {
                    // 指定的来源不可用，回落到自动匹配时也参与时长比对
                    host.lyricManualPick = false;
                    host.lyricDurationChecked = false;
                    loadLyricAuto(track, token, key, ranked);
                } else lyricFailed(token, key, message);
            }
        });
    }

    /** 单个平台的歌词探测/获取：供手动选源与按来源加载共用 */
    void fetchLyricFromPlatform(final String platform, final MusicTrack track,
    final PlatformApi.LyricRichCallback callback) {
        if (TextUtils.equals(platform, track.source) && !TextUtils.isEmpty(track.id)) {
            PlatformApi.lyricRich(platform, track.id, track.title, track.artist, callback);
            return;
        }
        String keyword = TextUtils.isEmpty(track.artist)
                ? track.title : track.title + " " + track.artist;
        PlatformApi.search(platform, keyword, 1, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                MusicTrack hit = host.pickSameTrack(songs, track);
                if (hit == null) {
                    callback.onError("没有找到同款歌曲");
                    return;
                }
                PlatformApi.lyricRich(platform, hit.id, track.title, track.artist, callback);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    /** 歌词页点「源」：列出各平台，探测哪些真的有歌词，选中即切换来源 */
    void showLyricSourceSheet() {
        final MusicTrack track = host.currentTrack();
        if (track == null || track.isLocal()) {
            host.toast(host.getString(R.string.music_lyric_source_need_play));
            return;
        }
        final String key = track.source + ":" + track.id;
        final String pref = loadLyricSourcePref(key);
        final Dialog dialog = host.showBottomSheet(R.layout.music_lyric_source_sheet);
        dialog.findViewById(R.id.lyricSourceScrim).setOnClickListener(v -> dialog.dismiss());
        final LinearLayout list = dialog.findViewById(R.id.lyricSourceList);
        final TextView loading = dialog.findViewById(R.id.tvLyricSourceLoading);
        if (list == null) return;
        list.removeAllViews();
        // 自动匹配：清掉本曲的指定来源
        addLyricSourceRow(list, host.getString(R.string.music_lyric_source_auto),
                host.getString(R.string.music_lyric_source_auto_desc), TextUtils.isEmpty(pref),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        selectLyricSource(null, null);
                    }
                });
        final List<String> platforms = new ArrayList<>();
        if (host.browsePlatforms().contains(track.source)) platforms.add(track.source);
        for (String platform : host.browsePlatforms()) {
            if (!platforms.contains(platform)) platforms.add(platform);
        }
        final Map<String, View> rows = new HashMap<>();
        for (final String platform : platforms) {
            View row = addLyricSourceRow(list, PlatformApi.displayName(platform),
                    host.getString(R.string.music_lyric_source_checking), false, null);
            rows.put(platform, row);
        }
        final int[] pending = {platforms.size()};
        final int[] found = {0};
        for (final String platform : platforms) {
            fetchLyricFromPlatform(platform, track, new PlatformApi.LyricRichCallback() {
                @Override
                public void onResult(final PlatformApi.LyricResult result) {
                    pending[0]--;
                    if (!dialog.isShowing()) return;
                    found[0]++;
                    loading.setVisibility(View.GONE);
                    View row = rows.get(platform);
                    if (row == null) return;
                    TextView desc = row.findViewById(R.id.tvQualityDesc);
                    if (desc != null) {
                        long duration = host.currentDurationMs > 0L ? host.currentDurationMs : host.safeDuration();
                        long end = Lyric.lastTimeMs(host.parseLyricLines(result));
                        if (host.lyricDurationMismatch(end, duration)) {
                            // 只有半截的歌词标出来，方便手动挑完整的那一份
                            desc.setText(host.getString(R.string.music_lyric_source_incomplete,
                                    host.formatTime(end)));
                        } else {
                            desc.setText(result.hasWords()
                                    ? R.string.music_lyric_source_words
                                    : R.string.music_lyric_source_line);
                        }
                    }
                    boolean selected = platform.equals(pref);
                    ImageView check = row.findViewById(R.id.ivQualityCheck);
                    if (check != null) {
                        check.setImageResource(selected
                                ? R.drawable.bg_check_circle_on
                                : R.drawable.bg_check_circle_off);
                    }
                    row.setClickable(true);
                    row.setFocusable(true);
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dialog.dismiss();
                            selectLyricSource(platform, result);
                        }
                    });
                    if (pending[0] == 0 && found[0] == 0) {
                        loading.setText(R.string.music_lyric_source_empty);
                    }
                }

                @Override
                public void onError(String message) {
                    pending[0]--;
                    if (!dialog.isShowing()) return;
                    View row = rows.get(platform);
                    if (row != null) {
                        TextView desc = row.findViewById(R.id.tvQualityDesc);
                        if (desc != null) desc.setText(R.string.music_lyric_source_none);
                        row.setAlpha(0.4f);
                        row.setClickable(false);
                        row.setFocusable(false);
                        ImageView check = row.findViewById(R.id.ivQualityCheck);
                        if (check != null) check.setVisibility(View.GONE);
                    }
                    if (pending[0] == 0 && found[0] == 0) {
                        loading.setText(R.string.music_lyric_source_empty);
                    }
                }
            });
        }
    }

    /** 歌词来源抽屉里的一行，复用音质选择的行布局 */
    View addLyricSourceRow(LinearLayout list, String name, String desc, boolean selected,
    View.OnClickListener click) {
        View row = host.getLayoutInflater().inflate(R.layout.item_music_quality_option, list, false);
        ((TextView) row.findViewById(R.id.tvQualityName)).setText(name);
        ((TextView) row.findViewById(R.id.tvQualityDesc)).setText(desc);
        ((ImageView) row.findViewById(R.id.ivQualityCheck)).setImageResource(
                selected ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
        if (click != null) {
            row.setOnClickListener(click);
        } else {
            row.setClickable(false);
            row.setFocusable(false);
        }
        list.addView(row);
        return row;
    }

    /**
     * 应用选中的歌词来源：指定平台就记住并按它重载，null 表示恢复自动匹配。
     * 已经探测到歌词的（cached 非空）直接套用，不再重复请求。
     */
    void selectLyricSource(String platform, PlatformApi.LyricResult cached) {
        MusicTrack track = host.currentTrack();
        if (track == null || track.isLocal()) return;
        final String key = track.source + ":" + track.id;
        saveLyricSourcePref(key, platform);
        host.lyricManualPick = !TextUtils.isEmpty(platform);
        host.lyricDurationChecked = false;
        if (cached != null) {
            host.lyricToken++;
            cancelLyricTimeout();
            host.lyricCacheKey = key;
            host.lyricOffsetMs = loadLyricOffset(key);
            host.lyricFailureCache.remove(key);
            host.lyricError = "";
            host.lyricPlatform = platform;
            applyLyric(cached);
        } else {
            host.lyricCacheKey = "";
            host.lyricFailureCache.remove(key);
            loadLyric(track);
        }
        host.toast(host.getString(R.string.music_lyric_source_switched,
                TextUtils.isEmpty(platform)
                        ? host.getString(R.string.music_lyric_source_auto)
                        : PlatformApi.displayName(platform)));
    }

    /** 跨平台找歌词时，按健康度和轮转次数排平台；熔断中的排最后 */
    List<String> rankedLyricPlatforms(String source) {
        List<String> candidates = new ArrayList<>();
        for (String platform : host.browsePlatforms()) {
            if (!TextUtils.equals(platform, source)) candidates.add(platform);
        }
        List<String> ranked = host.sourceBalancer.rank(candidates, MusicSourceBalancer.LANE_LYRIC, null);
        List<String> healthy = new ArrayList<>();
        for (String platform : ranked) {
            if (!host.sourceBalancer.isCoolingDown(platform, MusicSourceBalancer.LANE_LYRIC)) {
                healthy.add(platform);
            }
        }
        return healthy.isEmpty() ? ranked : healthy;
    }

    void lyricFailed(int token, String key, String message) {
        if (host.isFinishing() || token != host.lyricToken) return;
        cancelLyricTimeout();
        host.lyricFailureCache.put(key, System.currentTimeMillis());
        showLyricError(message);
    }

    void cancelLyricTimeout() {
        if (host.lyricTimeoutRunnable == null) return;
        host.lyricTimeoutHandler.removeCallbacks(host.lyricTimeoutRunnable);
        host.lyricTimeoutRunnable = null;
    }

    void applyLyric(PlatformApi.LyricResult result) {
        host.lyricData.clear();
        // 有逐字就用 yrc 的逐字补到 LRC 的行上，没有就只用行级 LRC
        host.lyricData.addAll(host.parseLyricLines(result));
        host.lyricEndMs = Lyric.lastTimeMs(host.lyricData);
        host.lyricHasRealWords = false;
        for (Lyric.Line line : host.lyricData) {
            if (line.hasWords()) {
                host.lyricHasRealWords = true;
                break;
            }
        }
        if (!host.lyricHasRealWords) {
            // 平台没给逐字：按行时长和字数补一份，逐字效果仍然可用
            Lyric.ensureWordTiming(host.lyricData);
        }
        host.lyricWordCursor = -1;
        renderLyricLines();
        updateLyricHighlight(host.player == null ? 0 : host.player.getCurrentPosition());
        // 歌词最后时间对不上歌曲时长（同源歌词只有半截）时，跨平台找最贴合的一份
        checkLyricDurationMatch();
    }

    /**
     * 歌词结束时间和歌曲时长明显对不上时，去其它平台各取一份歌词，
     * 选「最后一行时间最接近歌曲时长」的那一份显示；只有比当前更贴近才替换。
     * 用户手动指定了歌词来源时不自动替换。
     */
    void checkLyricDurationMatch() {
        if (host.lyricManualPick || host.lyricDurationChecked || host.lyricData.isEmpty()) return;
        final long duration = host.currentDurationMs;
        if (duration <= 0L) return;
        final MusicTrack track = host.currentTrack();
        if (track == null || track.isLocal()) return;
        final String key = track.source + ":" + track.id;
        if (!key.equals(host.lyricCacheKey)) return;
        host.lyricDurationChecked = true;
        if (!host.lyricDurationMismatch(host.lyricEndMs, duration)) return;
        final int token = host.lyricToken;
        final List<String> platforms = new ArrayList<>();
        for (String platform : host.browsePlatforms()) {
            if (!TextUtils.equals(platform, track.source)) platforms.add(platform);
        }
        if (platforms.isEmpty()) return;
        final long[] bestScore = {Math.abs(host.lyricEndMs - duration)};
        final PlatformApi.LyricResult[] bestResult = {null};
        final String[] bestPlatform = {""};
        final int[] pending = {platforms.size()};
        for (final String platform : platforms) {
            fetchLyricFromPlatform(platform, track, new PlatformApi.LyricRichCallback() {
                @Override
                public void onResult(PlatformApi.LyricResult result) {
                    pending[0]--;
                    List<Lyric.Line> lines = host.parseLyricLines(result);
                    if (!lines.isEmpty()) {
                        long end = Lyric.lastTimeMs(lines);
                        long score = Math.abs(end - duration);
                        // 至少要比当前明显更贴近（>1s）才值得替换
                        if (score < bestScore[0] - 1000L) {
                            bestScore[0] = score;
                            bestResult[0] = result;
                            bestPlatform[0] = platform;
                        }
                    }
                    finishLyricProbe(token, key, pending, bestResult, bestPlatform);
                }

                @Override
                public void onError(String message) {
                    pending[0]--;
                    finishLyricProbe(token, key, pending, bestResult, bestPlatform);
                }
            });
        }
    }

    void finishLyricProbe(int token, String key, int[] pending,
    PlatformApi.LyricResult[] bestResult, String[] bestPlatform) {
        if (pending[0] > 0) return;
        if (bestResult[0] == null) return;
        if (host.isFinishing() || token != host.lyricToken) return;
        if (!key.equals(host.lyricCacheKey)) return;
        host.lyricPlatform = bestPlatform[0];
        // 已经选出最匹配的一份，替换时不再触发第二轮比对
        host.lyricDurationChecked = true;
        applyLyric(bestResult[0]);
    }

    void showLyricError(String message) {
        host.lyricError = TextUtils.isEmpty(message) ? "" : message;
        host.lyricData.clear();
        renderLyricLines();
        if (host.tvLyric != null) {
            MusicTrack current = host.currentTrack();
            if (current != null) {
                host.tvLyric.setText(current.title + " - " + current.artist);
                host.setCurrentLyricLine(current.title + " - " + current.artist);
            }
        }
    }

    /**
     * 高亮当前行，其余行按配置虚化，并自动滚到中间。
     * 逐字开启时当前行按字上色；用户手动拖过歌词后暂停自动跟随，免得刚翻上去又被拽回来。
     */
    void updateLyricHighlight(long positionMs) {
        if (host.lyricViews.isEmpty() || host.lyricData.isEmpty()) return;
        // 歌词校准偏移：实际时间 = 原时间 + offset，比较时反向减掉
        long adjusted = positionMs - host.lyricOffsetMs;
        int index = Lyric.indexAt(host.lyricData, adjusted);
        boolean lineChanged = index != host.currentLyricIndex;
        if (!lineChanged) {
            // 行没变：只有逐字模式需要继续刷字
            refreshWordHighlight(index, adjusted);
            return;
        }
        int previous = host.currentLyricIndex;
        host.currentLyricIndex = index;
        host.lyricWordCursor = -1;
        int primary = ThemeUtil.resolveColor(host, R.color.ui_text_primary);
        int secondary = ThemeUtil.resolveColor(host, R.color.ui_text_secondary);
        // 上一行可能被逐字的 span 上过色，切走时要把 span 清掉，
        // 否则 span 颜色优先级高于 setTextColor，旧行会一直亮着
        if (previous >= 0 && previous < host.lyricViews.size() && previous != index
                && previous < host.lyricData.size()) {
            host.lyricViews.get(previous).setText(host.lyricData.get(previous).text);
        }
        for (int i = 0; i < host.lyricViews.size(); i++) {
            TextView view = host.lyricViews.get(i);
            boolean current = i == index;
            view.setTextColor(current ? primary : secondary);
            view.setTypeface(host.lyricFont, current ? Typeface.BOLD : Typeface.NORMAL);
            view.setAlpha(current ? 1f : (host.lyricBlur ? 0.22f : 0.8f));
        }
        if (index < 0 || index >= host.lyricData.size()) return;
        if (host.tvLyric != null) host.tvLyric.setText(host.lyricData.get(index).text);
        // 桌面歌词 / 锁屏 / 蓝牙读的就是这一行；桌面歌词还会带上后面几句
        host.setCurrentLyricLine(host.lyricData.get(index).text, index);
        refreshWordHighlight(index, adjusted);
        if (!host.lyricBrowsing && host.currentPage == AudioPlayerActivity.PAGE_LYRIC) {
            scrollLyricToCurrent(true);
        }
    }

    /**
     * 把当前唱到的行滚到歌词区中间。
     *
     * <p>切页或刚 inflate 歌词行时视图还没测量，getTop()/getHeight() 都是 0，
     * 这时直接滚只会落到顶部；必须等这一帧布局完成再算目标位置，
     * 否则要等到下一句切换才会跳过去。</p>
     */
    void scrollLyricToCurrent(final boolean smooth) {
        if (host.lyricScroll == null || host.lyricData.isEmpty() || host.currentPage != AudioPlayerActivity.PAGE_LYRIC) return;
        final int index = host.currentLyricIndex;
        if (index < 0 || index >= host.lyricViews.size()) {
            if (!smooth) host.lyricScroll.scrollTo(0, 0);
            return;
        }
        final TextView target = host.lyricViews.get(index);
        final boolean[] done = {false};
        final Runnable doScroll = new Runnable() {
            @Override
            public void run() {
                if (host.lyricScroll == null) return;
                int viewport = host.lyricScroll.getHeight();
                if (viewport <= 0 || target.getHeight() <= 0) return;
                done[0] = true;
                int y = target.getTop() + target.getHeight() / 2 - viewport / 2;
                if (y < 0) y = 0;
                if (smooth) host.lyricScroll.smoothScrollTo(0, y);
                else host.lyricScroll.scrollTo(0, y);
            }
        };
        if (host.lyricScroll.getHeight() > 0 && target.getHeight() > 0) {
            doScroll.run();
            return;
        }
        host.lyricScroll.getViewTreeObserver().addOnGlobalLayoutListener(
                new ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        if (host.lyricScroll == null) return;
                        ViewTreeObserver observer = host.lyricScroll.getViewTreeObserver();
                        if (observer.isAlive()) observer.removeOnGlobalLayoutListener(this);
                        if (done[0]) return;
                        if (host.lyricScroll.getHeight() <= 0 || target.getHeight() <= 0) return;
                        doScroll.run();
                    }
                });
        // 兜底：个别机型 GONE→VISIBLE 后不会立刻触发全局布局回调
        host.lyricScroll.post(doScroll);
    }

    /** 逐字上色：已唱的字用主色，没唱到的用次级色 */
    void refreshWordHighlight(int index, long adjustedPositionMs) {
        if (!host.lyricWordByWord || index < 0 || index >= host.lyricData.size()
                || index >= host.lyricViews.size()) {
            return;
        }
        Lyric.Line line = host.lyricData.get(index);
        if (!line.hasWords()) return;
        int cursor = Lyric.wordIndexAt(line, adjustedPositionMs);
        if (cursor == host.lyricWordCursor) return;
        host.lyricWordCursor = cursor;

        TextView view = host.lyricViews.get(index);
        int sung = ThemeUtil.resolveColor(host, R.color.ui_text_primary);
        int pending = ThemeUtil.resolveColor(host, R.color.ui_text_secondary);
        SpannableStringBuilder builder = new SpannableStringBuilder();
        for (int i = 0; i < line.words.size(); i++) {
            Lyric.Word word = line.words.get(i);
            int start = builder.length();
            builder.append(word.text);
            int end = builder.length();
            int color = i <= cursor ? sung : pending;
            builder.setSpan(new ForegroundColorSpan(color), start, end,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (builder.length() == 0) return;
        // 还没唱到这一行时整行都是待唱色
        view.setText(builder);
        view.setAlpha(cursor < 0 ? (host.lyricBlur ? 0.22f : 0.8f) : 1f);
    }

    /** 把逐字上色过的行还原成纯文本，否则 span 颜色会盖住后面设置的整行颜色 */
    void clearLyricSpans() {
        for (int i = 0; i < host.lyricViews.size() && i < host.lyricData.size(); i++) {
            TextView view = host.lyricViews.get(i);
            if (view.getText() instanceof Spanned) {
                view.setText(host.lyricData.get(i).text);
            }
        }
        host.lyricWordCursor = -1;
    }

    /** 点某一行歌词：跳到那一行的时间点，并恢复自动跟随 */
    void seekToLyricLine(int index) {
        if (index < 0 || index >= host.lyricData.size()) return;
        if (host.lyricCalibrating) exitLyricCalibration();
        long target = Math.max(0L, host.lyricData.get(index).timeMs + host.lyricOffsetMs);
        if (host.player != null) {
            host.player.seekTo(target);
            long duration = host.safeDuration();
            int progress = duration > 0 ? (int) (target * 1000 / duration) : 0;
            host.seekBar.setProgress(progress);
            if (host.lyricSeekBar != null) host.lyricSeekBar.setProgress(progress);
        }
        host.lyricBrowsing = false;
        host.lyricResumeHandler.removeCallbacks(host.lyricResumeRunnable);
        clearLyricSpans();
        host.currentLyricIndex = -2;
        updateLyricHighlight(target);
        scrollLyricToCurrent(true);
        startLyricTicker();
    }

    /** 手动拖过歌词：暂停自动跟随，停手 3 秒后再恢复 */
    void onLyricScrollTouched() {
        host.lyricBrowsing = true;
        host.lyricResumeHandler.removeCallbacks(host.lyricResumeRunnable);
        // 校准模式下保持手动，别过几秒又被自动跟随拽回当前句
        if (host.lyricCalibrating) return;
        host.lyricResumeHandler.postDelayed(host.lyricResumeRunnable, 3000);
    }

    /** 逐字高亮需要比进度条更快的刷新，只在歌词页 + 逐字开启 + 播放中才跑 */
    void startLyricTicker() {
        host.lyricTickHandler.removeCallbacks(host.lyricTickRunnable);
        host.lyricTickHandler.post(host.lyricTickRunnable);
    }

    void stopLyricTicker() {
        host.lyricTickHandler.removeCallbacks(host.lyricTickRunnable);
    }

    /**
     * 左侧「校」按钮：上下拖动虚辅助线到正在唱的那一句，再点一下按钮，
     * 把这一句的时间和当前播放位置对齐，整首歌词按这个差值整体平移。
     * 长按按钮清除本首歌的校准。
     */
    void initLyricCalibrate() {
        if (host.lyricStage != null) {
            host.lyricStage.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                           int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    int h = bottom - top;
                    if (h <= 0) return;
                    if (!host.lyricCalibrating) host.lyricGuideY = h / 2;
                    else host.lyricGuideY = Math.max(0, Math.min(h - 1, host.lyricGuideY));
                    positionCalibrateViews();
                }
            });
        }
        if (host.btnLyricCalibrate != null) {
            host.btnLyricCalibrate.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    return handleLyricCalibrateTouch(event);
                }
            });
        }
        if (host.lyricScroll != null) {
            host.lyricScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                @Override
                public void onScrollChange(View v, int scrollX, int scrollY,
                                           int oldScrollX, int oldScrollY) {
                    // 校准中手动滚动歌词：辅助线不动，重新找它压到的那一句
                    if (host.lyricCalibrating && !host.lyricCalibrateDragging) {
                        host.lyricCalibrateAnchorPos = lyricPosition();
                        updateCalibrateCandidate(false);
                        showCalibrateHint();
                    }
                }
            });
        }
    }

    boolean handleLyricCalibrateTouch(MotionEvent event) {
        if (host.lyricStage == null || host.btnLyricCalibrate == null) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                host.lyricCalibrateDownRawY = (int) event.getRawY();
                host.lyricCalibrateMoved = false;
                host.lyricCalibrateDragging = false;
                host.lyricCalibrateLongPressFired = false;
                if (host.lyricGuideY <= 0 && host.lyricStage.getHeight() > 0) {
                    host.lyricGuideY = host.lyricStage.getHeight() / 2;
                }
                host.lyricCalibrateDownGuideY = host.lyricGuideY;
                host.lyricCalibrateHandler.postDelayed(host.lyricCalibrateLongPress, 600);
                host.btnLyricCalibrate.setPressed(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                int dy = (int) event.getRawY() - host.lyricCalibrateDownRawY;
                if (!host.lyricCalibrateDragging && Math.abs(dy) > host.dp(6)) {
                    host.lyricCalibrateDragging = true;
                    host.lyricCalibrateMoved = true;
                    host.lyricCalibrateHandler.removeCallbacks(host.lyricCalibrateLongPress);
                    if (!host.lyricCalibrating) enterLyricCalibration(false);
                }
                if (host.lyricCalibrateDragging) {
                    moveLyricGuideTo(host.lyricCalibrateDownGuideY + dy);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                host.lyricCalibrateHandler.removeCallbacks(host.lyricCalibrateLongPress);
                stopCalibrateAutoScroll();
                host.btnLyricCalibrate.setPressed(false);
                boolean wasDragging = host.lyricCalibrateDragging;
                host.lyricCalibrateDragging = false;
                if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) return true;
                if (host.lyricCalibrateLongPressFired) return true;
                if (wasDragging) {
                    // 拖到位先吸附到最近的一句，再点一下按钮才真正应用
                    host.lyricCalibrateAnchorPos = lyricPosition();
                    updateCalibrateCandidate(true);
                    showCalibrateHint();
                } else if (host.lyricCalibrating) {
                    applyLyricCalibration();
                } else {
                    if (lyricPosition() <= 0) {
                        host.toast(host.getString(R.string.music_lyric_calibrate_need_play));
                        return true;
                    }
                    enterLyricCalibration(true);
                }
                return true;
            }
            default:
                return false;
        }
    }

    void enterLyricCalibration(boolean snapToCurrent) {
        if (host.lyricStage == null) return;
        host.lyricCalibrating = true;
        host.lyricBrowsing = true;
        host.lyricCalibrateAnchorPos = lyricPosition();
        host.lyricResumeHandler.removeCallbacks(host.lyricResumeRunnable);
        if (host.lyricGuideLine != null) host.lyricGuideLine.setVisibility(View.VISIBLE);
        if (host.tvLyricCalibrateHint != null) host.tvLyricCalibrateHint.setVisibility(View.VISIBLE);
        int h = host.lyricStage.getHeight();
        if (h <= 0) return;
        if (snapToCurrent) {
            int index = host.currentLyricIndex;
            if (index < 0) index = Lyric.indexAt(host.lyricData, lyricPosition() - host.lyricOffsetMs);
            if (index >= 0 && index < host.lyricViews.size() && host.lyricScroll != null) {
                View view = host.lyricViews.get(index);
                int center = view.getTop() + view.getHeight() / 2 - host.lyricScroll.getScrollY();
                host.lyricGuideY = Math.max(0, Math.min(h - 1, center));
            } else {
                host.lyricGuideY = h / 2;
            }
        } else if (host.lyricGuideY <= 0) {
            host.lyricGuideY = h / 2;
        }
        positionCalibrateViews();
        updateCalibrateCandidate(false);
        showCalibrateHint();
    }

    void exitLyricCalibration() {
        boolean was = host.lyricCalibrating;
        host.lyricCalibrating = false;
        host.lyricCalibrateDragging = false;
        host.lyricCalibrateMoved = false;
        host.lyricCalibrateCandidate = -1;
        host.lyricCalibrateScrollDir = 0;
        host.lyricCalibrateHandler.removeCallbacks(host.lyricCalibrateAutoScroll);
        host.lyricCalibrateHandler.removeCallbacks(host.lyricCalibrateLongPress);
        if (host.lyricGuideLine != null) host.lyricGuideLine.setVisibility(View.GONE);
        if (host.tvLyricCalibrateHint != null) host.tvLyricCalibrateHint.setVisibility(View.GONE);
        if (host.lyricStage != null && host.lyricStage.getHeight() > 0) {
            host.lyricGuideY = host.lyricStage.getHeight() / 2;
            positionCalibrateViews();
        }
        if (was) {
            host.lyricBrowsing = false;
            host.lyricResumeHandler.removeCallbacks(host.lyricResumeRunnable);
            if (host.currentPage == AudioPlayerActivity.PAGE_LYRIC) startLyricTicker();
        }
    }

    void moveLyricGuideTo(int y) {
        if (host.lyricStage == null) return;
        int h = host.lyricStage.getHeight();
        if (h <= 0) return;
        if (y < 0) y = 0;
        if (y > h - 1) y = h - 1;
        host.lyricGuideY = y;
        host.lyricCalibrateAnchorPos = lyricPosition();
        positionCalibrateViews();
        updateCalibrateCandidate(false);
        updateAutoScrollDir(y, h);
        showCalibrateHint();
    }

    void positionCalibrateViews() {
        if (host.lyricStage == null) return;
        int h = host.lyricStage.getHeight();
        if (h <= 0) return;
        if (host.lyricGuideLine != null) {
            int lineH = host.lyricGuideLine.getHeight();
            if (lineH <= 0) lineH = host.dp(2);
            int y = Math.max(0, Math.min(h - lineH, host.lyricGuideY - lineH / 2));
            host.lyricGuideLine.setTranslationY(y);
        }
        if (host.btnLyricCalibrate != null) {
            int btnH = host.btnLyricCalibrate.getHeight();
            if (btnH <= 0) btnH = host.dp(32);
            int y = Math.max(0, Math.min(h - btnH, host.lyricGuideY - btnH / 2));
            host.btnLyricCalibrate.setTranslationY(y);
        }
    }

    void updateAutoScrollDir(int y, int h) {
        int edge = host.dp(64);
        int dir = 0;
        if (y < edge) dir = -1;
        else if (y > h - edge) dir = 1;
        if (dir != host.lyricCalibrateScrollDir) {
            host.lyricCalibrateScrollDir = dir;
            host.lyricCalibrateHandler.removeCallbacks(host.lyricCalibrateAutoScroll);
            if (dir != 0) host.lyricCalibrateHandler.post(host.lyricCalibrateAutoScroll);
        }
    }

    void stopCalibrateAutoScroll() {
        host.lyricCalibrateScrollDir = 0;
        host.lyricCalibrateHandler.removeCallbacks(host.lyricCalibrateAutoScroll);
    }

    /** 找辅助线当前压着的歌词行（不在任何一行内就取最近的一行） */
    void updateCalibrateCandidate(boolean snap) {
        host.lyricCalibrateCandidate = -1;
        if (host.lyricScroll == null || host.lyricViews.isEmpty() || host.lyricData.isEmpty()) return;
        int scrollY = host.lyricScroll.getScrollY();
        int best = -1;
        int bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < host.lyricViews.size() && i < host.lyricData.size(); i++) {
            View view = host.lyricViews.get(i);
            if (view.getHeight() <= 0) continue;
            int top = view.getTop() - scrollY;
            int bottom = view.getBottom() - scrollY;
            if (host.lyricGuideY >= top && host.lyricGuideY <= bottom) {
                best = i;
                bestDist = 0;
                break;
            }
            int center = (top + bottom) / 2;
            int dist = Math.abs(host.lyricGuideY - center);
            if (dist < bestDist) {
                bestDist = dist;
                best = i;
            }
        }
        host.lyricCalibrateCandidate = best;
        if (snap && best >= 0 && host.lyricStage != null) {
            View view = host.lyricViews.get(best);
            int center = view.getTop() + view.getHeight() / 2 - scrollY;
            int h = host.lyricStage.getHeight();
            host.lyricGuideY = Math.max(0, Math.min(Math.max(0, h - 1), center));
            positionCalibrateViews();
        }
    }

    void showCalibrateHint() {
        if (host.tvLyricCalibrateHint == null) return;
        if (!host.lyricCalibrating) {
            host.tvLyricCalibrateHint.setVisibility(View.GONE);
            return;
        }
        host.tvLyricCalibrateHint.setVisibility(View.VISIBLE);
        if (host.lyricCalibrateCandidate < 0 || host.lyricCalibrateCandidate >= host.lyricData.size()) {
            host.tvLyricCalibrateHint.setText(R.string.music_lyric_calibrate_tip);
            return;
        }
        Lyric.Line line = host.lyricData.get(host.lyricCalibrateCandidate);
        long delta = host.lyricCalibrateAnchorPos - line.timeMs;
        host.tvLyricCalibrateHint.setText(host.getString(R.string.music_lyric_calibrate_candidate,
                line.text, lyricOffsetLabel(delta)));
    }

    void applyLyricCalibration() {
        if (host.lyricCalibrateCandidate < 0 || host.lyricCalibrateCandidate >= host.lyricData.size()) {
            host.toast(host.getString(R.string.music_lyric_calibrate_tip));
            return;
        }
        long position = host.lyricCalibrateAnchorPos > 0 ? host.lyricCalibrateAnchorPos : lyricPosition();
        long offset = position - host.lyricData.get(host.lyricCalibrateCandidate).timeMs;
        if (offset > AudioPlayerActivity.LYRIC_OFFSET_LIMIT_MS) offset = AudioPlayerActivity.LYRIC_OFFSET_LIMIT_MS;
        if (offset < -AudioPlayerActivity.LYRIC_OFFSET_LIMIT_MS) offset = -AudioPlayerActivity.LYRIC_OFFSET_LIMIT_MS;
        if (Math.abs(offset) < 100) offset = 0L;
        host.lyricOffsetMs = offset;
        saveLyricOffset(host.lyricCacheKey, offset);
        exitLyricCalibration();
        host.lyricBrowsing = false;
        clearLyricSpans();
        host.currentLyricIndex = -2;
        host.lyricWordCursor = -1;
        updateLyricHighlight(position);
        startLyricTicker();
        host.toast(host.getString(R.string.music_lyric_calibrate_done, lyricOffsetLabel(offset)));
    }

    void resetLyricOffset() {
        host.lyricOffsetMs = 0L;
        saveLyricOffset(host.lyricCacheKey, 0L);
        exitLyricCalibration();
        host.lyricBrowsing = false;
        clearLyricSpans();
        host.currentLyricIndex = -2;
        host.lyricWordCursor = -1;
        updateLyricHighlight(lyricPosition());
        startLyricTicker();
        host.toast(host.getString(R.string.music_lyric_calibrate_reset));
    }

    long lyricPosition() {
        return host.player == null ? 0L : Math.max(0L, host.player.getCurrentPosition());
    }

    String lyricOffsetLabel(long delta) {
        long abs = Math.abs(delta);
        if (abs < 100) return host.getString(R.string.music_lyric_offset_aligned);
        String seconds = String.format(Locale.US, "%.1f", abs / 1000f);
        return host.getString(delta < 0 ? R.string.music_lyric_offset_early
                : R.string.music_lyric_offset_late, seconds);
    }

    long loadLyricOffset(String key) {
        if (TextUtils.isEmpty(key)) return 0L;
        return host.getSharedPreferences(AudioPlayerActivity.PREF_LYRIC_OFFSET, host.MODE_PRIVATE).getLong(key, 0L);
    }

    void saveLyricOffset(String key, long offsetMs) {
        if (TextUtils.isEmpty(key)) return;
        SharedPreferences.Editor editor =
                host.getSharedPreferences(AudioPlayerActivity.PREF_LYRIC_OFFSET, host.MODE_PRIVATE).edit();
        if (offsetMs == 0L) editor.remove(key);
        else editor.putLong(key, offsetMs);
        editor.apply();
    }

    String loadLyricSourcePref(String key) {
        if (TextUtils.isEmpty(key)) return "";
        return host.getSharedPreferences(AudioPlayerActivity.PREF_LYRIC_SOURCE, host.MODE_PRIVATE).getString(key, "");
    }

    void saveLyricSourcePref(String key, String platform) {
        if (TextUtils.isEmpty(key)) return;
        SharedPreferences.Editor editor =
                host.getSharedPreferences(AudioPlayerActivity.PREF_LYRIC_SOURCE, host.MODE_PRIVATE).edit();
        if (TextUtils.isEmpty(platform)) editor.remove(key);
        else editor.putString(key, platform);
        editor.apply();
    }

    /**
     * 右下角「词」：从底部滑出的歌词设置抽屉。
     * 字体 / 字号 / 模糊，没有关闭按钮，点面板外自然收起。
     */
    void showLyricConfigDialog() {
        final Dialog dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.music_lyric_config_sheet);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setGravity(Gravity.BOTTOM);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        loadSystemFonts();
        final Spinner fontSpinner = dialog.findViewById(R.id.spLyricFont);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(host,
                android.R.layout.simple_spinner_item, host.fontNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        fontSpinner.setAdapter(adapter);
        int fontIndex = host.fontNames.indexOf(host.getSharedPreferences(AudioPlayerActivity.PREF_LYRIC_CONFIG, host.MODE_PRIVATE)
                .getString("font", "系统默认"));
        fontSpinner.setSelection(Math.max(0, fontIndex));
        fontSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= host.fontFaces.size()) return;
                host.lyricFont = host.fontFaces.get(position);
                applyLyricStyle();
                saveLyricConfig();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        final SeekBar sizeBar = dialog.findViewById(R.id.sbLyricSize);
        sizeBar.setProgress(host.lyricSizeSp);
        sizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                host.lyricSizeSp = Math.max(8, progress);
                applyLyricStyle();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveLyricConfig();
            }
        });
        dialog.findViewById(R.id.btnLyricSizeMinus).setOnClickListener(
                v -> sizeBar.setProgress(sizeBar.getProgress() - 1));
        dialog.findViewById(R.id.btnLyricSizePlus).setOnClickListener(
                v -> sizeBar.setProgress(sizeBar.getProgress() + 1));

        SwitchCompat blurSwitch = dialog.findViewById(R.id.swLyricBlur);
        blurSwitch.setChecked(host.lyricBlur);
        blurSwitch.setOnCheckedChangeListener((button, checked) -> {
            host.lyricBlur = checked;
            host.currentLyricIndex = -2;
            updateLyricHighlight(host.player == null ? 0 : host.player.getCurrentPosition());
            saveLyricConfig();
        });

        SwitchCompat wordSwitch = dialog.findViewById(R.id.swLyricWord);
        TextView wordHint = dialog.findViewById(R.id.tvLyricWordHint);
        wordSwitch.setChecked(host.lyricWordByWord);
        wordHint.setText(wordHintText());
        wordSwitch.setOnCheckedChangeListener((button, checked) -> {
            host.lyricWordByWord = checked;
            wordHint.setText(wordHintText());
            host.currentLyricIndex = -2;
            host.lyricWordCursor = -1;
            renderLyricLines();
            updateLyricHighlight(host.player == null ? 0 : host.player.getCurrentPosition());
            if (checked) startLyricTicker();
            else stopLyricTicker();
            saveLyricConfig();
        });
        dialog.show();
    }

    /** 逐字开关下面那行说明：说清现在是真逐字还是估算出来的 */
    String wordHintText() {
        if (!host.lyricWordByWord) return host.getString(R.string.music_lyric_word_hint_off);
        return host.getString(host.lyricHasRealWords
                ? R.string.music_lyric_word_hint_real
                : R.string.music_lyric_word_hint_guess);
    }

    void loadLyricConfig() {
        SharedPreferences pref = host.getSharedPreferences(AudioPlayerActivity.PREF_LYRIC_CONFIG, host.MODE_PRIVATE);
        host.lyricSizeSp = pref.getInt("size", 15);
        host.lyricBlur = pref.getBoolean("blur", true);
        host.lyricWordByWord = pref.getBoolean("word", true);
        String fontName = pref.getString("font", "系统默认");
        loadSystemFonts();
        int index = host.fontNames.indexOf(fontName);
        host.lyricFont = index >= 0 && index < host.fontFaces.size() ? host.fontFaces.get(index) : Typeface.DEFAULT;
        applyLyricStyle();
    }

    void saveLyricConfig() {
        String name = host.fontNames.isEmpty() ? "系统默认" : host.fontNames.get(0);
        int index = host.fontFaces.indexOf(host.lyricFont);
        if (index >= 0 && index < host.fontNames.size()) name = host.fontNames.get(index);
        host.getSharedPreferences(AudioPlayerActivity.PREF_LYRIC_CONFIG, host.MODE_PRIVATE).edit()
                .putString("font", name)
                .putInt("size", host.lyricSizeSp)
                .putBoolean("blur", host.lyricBlur)
                .putBoolean("word", host.lyricWordByWord)
                .apply();
    }

    /** 系统字体：/system/fonts 里的 ttf/otf，再加几个内置兜底 */
    void loadSystemFonts() {
        if (!host.fontNames.isEmpty()) return;
        host.fontNames.add("系统默认");
        host.fontFaces.add(Typeface.DEFAULT);
        host.fontNames.add("系统等宽");
        host.fontFaces.add(Typeface.MONOSPACE);
        host.fontNames.add("系统衬线");
        host.fontFaces.add(Typeface.SERIF);
        File[] files = new File("/system/fonts").listFiles();
        if (files == null) return;
        Arrays.sort(files, (a, b) -> a.getName().compareTo(b.getName()));
        int added = 0;
        for (File file : files) {
            String name = file.getName();
            if (!name.endsWith(".ttf") && !name.endsWith(".otf")) continue;
            try {
                host.fontFaces.add(Typeface.createFromFile(file));
                host.fontNames.add(name.replaceAll("\\.(ttf|otf)$", ""));
                if (++added >= 30) break;
            } catch (Throwable ignored) {
            }
        }
    }

    /** 字体、字号改完统一刷一遍；模糊状态靠 currentLyricIndex 强制重算 */
    void applyLyricStyle() {
        host.lyricLarge = host.lyricSizeSp >= 20;
        float size = host.spToPx(host.lyricSizeSp);
        if (host.tvLyric != null) {
            host.tvLyric.setTypeface(host.lyricFont, Typeface.BOLD);
            host.tvLyric.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        }
        if (host.tvFullLyric != null) {
            host.tvFullLyric.setTypeface(host.lyricFont);
            host.tvFullLyric.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        }
        for (TextView view : host.lyricViews) {
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            view.setTypeface(host.lyricFont);
        }
        host.currentLyricIndex = -2;
    }
    }
