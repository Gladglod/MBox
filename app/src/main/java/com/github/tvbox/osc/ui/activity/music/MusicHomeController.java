package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.ThemeUtil;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicLibrary;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.api.MusicBoard;
import com.github.tvbox.osc.music.api.MusicPlaylist;
import com.github.tvbox.osc.music.api.PlatformApi;
import com.github.tvbox.osc.ui.dialog.StartupSectionDialog;
import com.github.tvbox.osc.ui.widget.GlassSurface;
import com.github.tvbox.osc.ui.widget.MusicCoverView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** 首页、曲库、榜单与列表弹窗；由 AudioPlayerActivity 持有，共享其播放器、页面路由与状态。 */
final class MusicHomeController {
    final AudioPlayerActivity host;

    MusicHomeController(AudioPlayerActivity host) {
        this.host = host;
    }

    void buildDemoLibrary() {
        // 本地测试音已经删掉：内容来自平台榜单/搜索，本地入口显示收藏和最近播放
        host.allTracks.clear();
        host.singleTracks.clear();
    }

    /** 乐库顶部「没有可用音源」提示的标记，用于独立刷新而不必整页重建 */
    private static final Object LIBRARY_SOURCE_HINT_TAG = new Object();

    /** 音源就绪后才知道有哪些平台，乐库和宝藏歌单都要跟着重建 */
    void refreshPlatformSections() {
        buildLibraryPage();
        buildPlaylistSection();
        loadHomeFeed();
    }

    /**
     * 刷新乐库顶部的「还没检测到可用音源」红字。
     * 与 buildLibraryPage() 的整页重建解耦：initHome() 早于 loadSources()，
     * 首帧必然无源而画上提示；主题切换复用引擎时会跳过整页重建，
     * 若不在 onReady 独立刷新，这条红字在有音源后仍会残留误判。
     */
    void updateLibrarySourceHint() {
        if (host.libraryContainer == null || host.libraryGroups.isEmpty()) return;
        View existing = host.libraryContainer.findViewWithTag(LIBRARY_SOURCE_HINT_TAG);
        if (host.hasPlayableSource()) {
            if (existing != null) host.libraryContainer.removeView(existing);
            return;
        }
        if (existing != null) return;
        TextView hint = host.searchController.buildEmptyHint(
                host.getString(R.string.music_library_hint_no_source));
        hint.setGravity(Gravity.START);
        hint.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_danger));
        hint.setPadding(host.dp(4), 0, host.dp(4), host.dp(10));
        hint.setTag(LIBRARY_SOURCE_HINT_TAG);
        host.libraryContainer.addView(hint, 0);
    }

    /** 五个平台各取一个榜单，随机汇总成首页三块内容共用的歌曲池 */
    void loadHomeFeed() {
        if (host.homeLoaded) return;
        host.homeLoaded = true;
        final int token = ++host.homeLoadToken;
        final List<String> platforms = host.browsePlatforms();
        if (platforms.isEmpty()) return;

        final List<MusicTrack> pool = Collections.synchronizedList(new ArrayList<>());
        final AtomicInteger remain = new AtomicInteger(platforms.size());
        for (final String platform : platforms) {
            List<MusicBoard> boards = PlatformApi.boards(platform);
            if (boards.isEmpty()) {
                if (remain.decrementAndGet() == 0) onHomeSongsReady(token, pool);
                continue;
            }
            PlatformApi.songs(boards.get(0), 1, new PlatformApi.SongCallback() {
                @Override
                public void onResult(List<MusicTrack> songs) {
                    if (songs != null && !songs.isEmpty()) pool.addAll(songs);
                    finishOne();
                }

                @Override
                public void onError(String message) {
                    finishOne();
                }

                private void finishOne() {
                    if (remain.decrementAndGet() != 0) return;
                    if (token == host.homeLoadToken) onHomeSongsReady(token, pool);
                }
            });
        }

        // 宝藏歌单库：各平台已有歌单随机汇总
        PlatformApi.playlistsAll(platforms, all -> {
            if (token != host.homeLoadToken || host.isFinishing()) return;
            host.discoveredPlaylists.clear();
            host.discoveredPlaylists.addAll(all);
            Collections.shuffle(host.discoveredPlaylists, host.random);
            buildPlaylistSection();
        });
    }

    void onHomeSongsReady(int token, List<MusicTrack> pool) {
        if (token != host.homeLoadToken || host.isFinishing()) return;
        host.homeFeed.clear();
        host.homeFeed.addAll(pool);
        Collections.shuffle(host.homeFeed, host.random);
        buildRecommendCards();
        buildSingleCards();
    }

    /**
     * S3 音乐模块视觉统一（只改视觉层，不动任何点击/长按/路由/insets 监听）：
     * 13 个二级页 ic_audio_back 返回钮换 GlassSurface 圆形玻璃；底栏圆钮加按压形变
     * （MotionCompat 的 onTouch 返回 false，不影响点击与 btnMusicHome 长按退出）。
     */
    void applyMusicGlassChrome() {
        int[] backIds = {
                R.id.btnSettingsBack, R.id.btnPlaySettingsBack, R.id.btnQualityBack,
                R.id.btnEffectBack, R.id.btnDlBack, R.id.btnStatsBack,
                R.id.btnFavBack, R.id.btnRecentBack, R.id.btnLocalBack,
                R.id.btnAddRecentBack, R.id.btnPlBack, R.id.btnColBack, R.id.btnPltBack
        };
        for (int id : backIds) {
            View back = host.findViewById(id);
            if (back != null) {
                back.setBackground(GlassSurface.circle(host));
                com.github.tvbox.osc.util.MotionCompat.attachPressScale(back);
            }
        }
        // 顶栏右侧与功能区的辅助圆钮统一玻璃圆底（主题色薄雾玻璃 + 线性图标）
        int[] auxCircleIds = {
                R.id.btnColMenu, R.id.btnPltMenu, R.id.btnFavMenu,
                R.id.btnRecentBatch, R.id.btnLocalRefresh, R.id.btnMusicTheme,
                R.id.btnMineSettings, R.id.btnMineImport, R.id.btnMineAdd, R.id.btnMinePlaylistBatch
        };
        for (int id : auxCircleIds) {
            View btn = host.findViewById(id);
            if (btn != null) {
                btn.setBackground(GlassSurface.circle(host));
                com.github.tvbox.osc.util.MotionCompat.attachPressScale(btn);
            }
        }
        com.github.tvbox.osc.util.MotionCompat.attachPressScale(host.btnMusicHome);
        com.github.tvbox.osc.util.MotionCompat.attachPressScale(host.btnMusicSettings);
    }

    void initHome() {
        buildRecommendCards();
        buildSingleSection();
        buildPlaylistSection();
        buildLibraryPage();
        initTabs();
        host.searchController.initSearch();

        host.btnMusicHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.showPage(AudioPlayerActivity.PAGE_HOME, true);
            }
        });
        // 长按音乐首页按钮 = 退出整个音乐模块（从 Music 标签移过来的后门）
        host.btnMusicHome.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            host.finish();
            return true;
        });
        host.btnMusicSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.showPage(AudioPlayerActivity.PAGE_MINE, true);
            }
        });
        host.miniPlayer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.showPage(AudioPlayerActivity.PAGE_NOW_PLAYING, true);
            }
        });
        // 顶栏右侧：日间 / 夜间循环切换（「换一批」只保留在「偶遇心动单曲」分区标题右侧）
        host.btnMusicTheme = host.findViewById(R.id.btnMusicTheme);
        host.btnMusicTheme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleHomeTheme();
            }
        });
        updateHomeThemeButton();
    }

    /** 顶栏右上角按钮：日间 / 夜间循环切换；AppCompat 会按新模式重建当前 Activity */
    void toggleHomeTheme() {
        boolean night = ThemeUtil.isNight(host);
        final int target = night ? HawkConfig.UI_MODE_DAY : HawkConfig.UI_MODE_NIGHT;
        if (ThemeUtil.getMode() == target) return;
        final View btn = host.btnMusicTheme;
        if (btn == null) return;
        // 先给图标一个轻量旋转反馈（点击当帧即可看到），再延迟触发 Activity 重建，
        // 避免点击事件分发中同步重建、用户感觉不到响应
        btn.animate().cancel();
        btn.animate().rotationBy(45f).setDuration(80).start();
        btn.postDelayed(new Runnable() {
            @Override
            public void run() {
                ThemeUtil.setMode(target);
            }
        }, 70);
    }

    /** 按钮图标按当前明暗显示：日间显示月亮（点它进夜间），夜间显示太阳（点它回日间） */
    void updateHomeThemeButton() {
        if (host.btnMusicTheme == null) return;
        boolean night = ThemeUtil.isNight(host);
        host.btnMusicTheme.setImageResource(night ? R.drawable.ic_theme_day : R.drawable.ic_theme_night);
        host.btnMusicTheme.setContentDescription(host.getString(night
                ? R.string.theme_to_day : R.string.theme_to_night));
    }

    /** 顶部五张推荐卡：每张 30 首，点卡片进列表，点播放键整体播放 */
    void buildRecommendCards() {
        String[] titles = {
                host.getString(R.string.music_recommend_daily),
                host.getString(R.string.music_recommend_new),
                host.getString(R.string.music_recommend_rank),
                host.getString(R.string.music_recommend_collect),
                host.getString(R.string.music_recommend_private)
        };
        String[] subtitles = {
                host.getString(R.string.music_recommend_daily_en),
                host.getString(R.string.music_recommend_new_en),
                host.getString(R.string.music_recommend_rank_en),
                host.getString(R.string.music_recommend_collect_en),
                host.getString(R.string.music_recommend_private_en)
        };
        int[] tones = {
                R.color.music_tone_green, R.color.music_tone_purple, R.color.music_tone_blue,
                R.color.music_tone_amber, R.color.music_tone_pink
        };
        int savedX = host.recommendScroll == null ? 0 : host.recommendScroll.getScrollX();
        host.recommendContainer.removeAllViews();
        // 主题切换重建时 recommendGroups 已从旧实例保留，直接按原分组渲染，不重新随机
        if (host.recommendGroups.size() == titles.length && !host.recommendGroups.get(0).isEmpty()) {
            for (int i = 0; i < titles.length; i++) {
                host.recommendContainer.addView(buildRecommendCard(
                        titles[i], subtitles[i], tones[i], host.recommendGroups.get(i)));
            }
            host.restoreRowScroll(host.recommendScroll, savedX);
            return;
        }
        host.recommendGroups.clear();
        for (int i = 0; i < titles.length; i++) {
            final List<MusicTrack> tracks = pickRandomTracks(30);
            host.recommendGroups.add(tracks);
            host.recommendContainer.addView(buildRecommendCard(titles[i], subtitles[i], tones[i], tracks));
        }
        host.restoreRowScroll(host.recommendScroll, savedX);
    }

    /** 从五平台汇总池里随机取 N 首，不足时循环补齐 */
    List<MusicTrack> pickRandomTracks(int count) {
        List<MusicTrack> src = host.homeFeed.isEmpty() ? host.allTracks : host.homeFeed;
        List<MusicTrack> copy = new ArrayList<>(src);
        List<MusicTrack> out = new ArrayList<>();
        if (copy.isEmpty()) return out;
        Collections.shuffle(copy, host.random);
        while (out.size() < count) {
            for (MusicTrack track : copy) {
                if (out.size() >= count) break;
                out.add(track);
            }
        }
        return out;
    }

    View buildRecommendCard(String title, String subtitle, int toneRes,
    final List<MusicTrack> tracks) {
        View card = host.getLayoutInflater().inflate(R.layout.item_music_recommend_card,
                host.recommendContainer, false);
        card.setBackground(GlassSurface.card(host));
        ((TextView) card.findViewById(R.id.tvCardTitle)).setText(title);

        int tone = ThemeUtil.resolveColor(host, toneRes);
        TextView sub = card.findViewById(R.id.tvCardSubtitle);
        sub.setText(subtitle);
        sub.setTextColor(tone);
        View play = card.findViewById(R.id.btnCardPlay);
        play.setBackground(GlassSurface.circle(host));

        MusicCoverView left = card.findViewById(R.id.ivCardCoverLeft);
        MusicCoverView right = card.findViewById(R.id.ivCardCoverRight);
        left.setCornerRadiusDp(16);
        right.setCornerRadiusDp(16);
        left.setLabel(tracks.size() > 0 ? tracks.get(0).title : title);
        right.setLabel(tracks.size() > 1 ? tracks.get(1).title : subtitle);
        if (tracks.size() > 0 && !TextUtils.isEmpty(tracks.get(0).cover)) {
            left.setCoverUrl(tracks.get(0).cover);
        }
        if (tracks.size() > 1 && !TextUtils.isEmpty(tracks.get(1).cover)) {
            right.setCoverUrl(tracks.get(1).cover);
        }

        card.setOnClickListener(v -> host.collectionController.openCuratedCollection(title, subtitle, tracks));
        play.setOnClickListener(v -> host.playCollection(tracks, 0));
        return card;
    }

    /** 推荐卡 / 单曲块 / 歌单详情共用的类歌单列表 */
    void openTrackList(String title, List<MusicTrack> tracks) {
        showListPanel(title);
        renderTrackList(tracks == null ? new ArrayList<>() : new ArrayList<>(tracks));
    }

    void buildSingleSection() {
        host.singleHeaderHost.removeAllViews();
        View header = host.getLayoutInflater().inflate(R.layout.item_music_section_header,
                host.singleHeaderHost, false);
        ((TextView) header.findViewById(R.id.tvSectionTitle)).setText(R.string.music_section_single);
        header.findViewById(R.id.ivSectionMark).setVisibility(View.VISIBLE);
        ImageView action = header.findViewById(R.id.btnSectionAction);
        action.setVisibility(View.VISIBLE);
        action.setImageResource(R.drawable.ic_music_refresh);
        action.setContentDescription(host.getString(R.string.music_refreshed));
        action.setOnClickListener(v -> shuffleSingles());
        host.singleHeaderHost.addView(header);
        buildSingleCards();
    }

    /** 偶遇心动单曲：五块，每块三首 */
    void buildSingleCards() {
        int savedX = host.singleScroll == null ? 0 : host.singleScroll.getScrollX();
        host.singleContainer.removeAllViews();
        // 主题切换重建时 singleGroups 已从旧实例保留，直接按原分组渲染，不重新随机
        if (host.singleGroups.size() == 5 && !host.singleGroups.get(0).isEmpty()) {
            for (int i = 0; i < 5; i++) {
                host.singleContainer.addView(buildTrioCard(host.singleGroups.get(i)));
            }
            host.restoreRowScroll(host.singleScroll, savedX);
            return;
        }
        host.singleGroups.clear();
        if (host.homeFeed.isEmpty() && host.allTracks.isEmpty()) {
            TextView empty = host.searchController.buildEmptyHint(host.getString(R.string.music_playlist_empty));
            empty.setPadding(host.dp(12), host.dp(12), host.dp(12), host.dp(12));
            host.singleContainer.addView(empty);
            return;
        }
        for (int i = 0; i < 5; i++) {
            List<MusicTrack> group = pickRandomTracks(3);
            host.singleGroups.add(group);
            host.singleContainer.addView(buildTrioCard(group));
        }
        host.restoreRowScroll(host.singleScroll, savedX);
    }

    View buildTrioCard(final List<MusicTrack> tracks) {
        View card = host.getLayoutInflater().inflate(R.layout.item_music_song_trio_card,
                host.singleContainer, false);
        card.setBackground(GlassSurface.card(host));
        int[] covers = {R.id.ivTrioCover1, R.id.ivTrioCover2, R.id.ivTrioCover3};
        int[] titles = {R.id.tvTrioTitle1, R.id.tvTrioTitle2, R.id.tvTrioTitle3};
        int[] artists = {R.id.tvTrioArtist1, R.id.tvTrioArtist2, R.id.tvTrioArtist3};
        int[] rows = {R.id.rowTrio1, R.id.rowTrio2, R.id.rowTrio3};
        for (int i = 0; i < 3; i++) {
            MusicCoverView cover = card.findViewById(covers[i]);
            TextView title = card.findViewById(titles[i]);
            TextView artist = card.findViewById(artists[i]);
            View row = card.findViewById(rows[i]);
            if (i < tracks.size()) {
                final MusicTrack track = tracks.get(i);
                cover.setLabel(track.title);
                cover.setCornerRadiusDp(8);
                if (!TextUtils.isEmpty(track.cover)) cover.setCoverUrl(track.cover);
                title.setText(track.title);
                artist.setText(track.artist);
                // 点单曲：插到当前播放的下一首并立刻播放，播完接着放队列里后面的
                if (row != null) row.setOnClickListener(v -> playInsertNext(track));
            } else {
                cover.setLabel("");
                title.setText("");
                artist.setText("");
                if (row != null) row.setVisibility(View.GONE);
            }
        }
        card.setOnClickListener(v -> openTrackList(host.getString(R.string.music_section_single), tracks));
        return card;
    }

    /**
     * 偶遇心动单曲点单曲：有队列就插到当前歌后面立刻播，播完继续接原来的下一首；
     * 没有队列就直接以这首歌起播。
     */
    void playInsertNext(MusicTrack track) {
        if (track == null) return;
        if (host.queue.isEmpty() || host.currentIndex < 0 || host.currentIndex >= host.queue.size()) {
            host.queue.clear();
            host.queue.add(track);
            if (host.panelAdapter != null) host.panelAdapter.notifyDataSetChanged();
            host.playAt(0, true);
        } else {
            int insertAt = host.currentIndex + 1;
            host.queue.add(insertAt, track);
            if (host.panelAdapter != null) host.panelAdapter.notifyItemInserted(insertAt);
            host.playAt(insertAt, true);
        }
        host.showPage(AudioPlayerActivity.PAGE_NOW_PLAYING, true);
    }

    /** 右上角的刷新键：重新从汇总池抽五组单曲 */
    void shuffleSingles() {
        host.singleGroups.clear();
        buildSingleCards();
        host.toast(host.getString(R.string.music_refreshed));
    }

    void buildPlaylistSection() {
        host.playlistHeaderHost.removeAllViews();
        View header = host.getLayoutInflater().inflate(R.layout.item_music_section_header,
                host.playlistHeaderHost, false);
        ((TextView) header.findViewById(R.id.tvSectionTitle)).setText(R.string.music_section_playlist);
        ImageView action = header.findViewById(R.id.btnSectionAction);
        action.setVisibility(View.VISIBLE);
        action.setImageResource(R.drawable.ic_music_arrow_right);
        action.setContentDescription(host.getString(R.string.music_playlist_all));
        action.setOnClickListener(v -> host.collectionController.openPlaylistListPage());
        host.playlistHeaderHost.addView(header);

        int savedX = host.playlistScroll == null ? 0 : host.playlistScroll.getScrollX();
        host.homePlaylistMutating = true;
        host.homePlaylistSource.clear();
        host.homePlaylistSource.addAll(host.discoveredPlaylists);
        if (host.homePlaylistSource.isEmpty()) {
            // 网络还没回来时用各平台榜单兜底，页面不至于空着
            for (MusicLibrary.Group group : host.libraryGroups) {
                for (MusicLibrary.Item item : group.items) {
                    host.homePlaylistSource.add(new MusicPlaylist(group.platform, item.board.id,
                            item.label, "", "", 0, 0));
                }
            }
        }
        host.playlistContainer.removeAllViews();
        int restoredShown = host.homePlaylistShownCount;
        host.homePlaylistShownCount = 0;
        if (host.homePlaylistSource.isEmpty()) {
            host.playlistContainer.addView(host.searchController.buildEmptyHint(host.getString(R.string.music_playlist_empty)));
            host.homePlaylistMutating = false;
            return;
        }
        // 首次只渲染一半作为预加载，剩下的滑到末尾附近再分批补上（卡片封面本身仍由可视窗口门控按需下载）
        int size = host.homePlaylistSource.size();
        int initialCount = size > 1 ? size / 2 : 1;
        // 主题切换重建：最终恢复到重建前已展开的卡片数量，但首帧只渲染覆盖当前横向位置的部分，
        // 其余首帧后分帧补齐，避免重建瞬间一次性 inflate 上百张卡片造成卡顿
        int targetCount = Math.min(size, restoredShown > initialCount ? restoredShown : initialCount);
        if (restoredShown > 0 && targetCount > 0) {
            final int posX = host.restoredPlaylistScrollX > 0 ? host.restoredPlaylistScrollX : savedX;
            int cardStepPx = host.dp(132 + 12); // 卡片宽 132dp + marginEnd 12dp
            int viewW = host.playlistScroll != null ? host.playlistScroll.getWidth() : 0;
            if (viewW <= 0) viewW = host.getResources().getDisplayMetrics().widthPixels;
            int coverCount = (int) Math.ceil((posX + viewW * 1.5f) / (float) cardStepPx) + 2;
            int immediateCount = Math.max(8, Math.min(targetCount, coverCount));
            appendHomePlaylistCards(Math.min(targetCount, immediateCount));
            host.homePlaylistMutating = true;
            appendRemainingPlaylistCards(targetCount);
            host.restoreRowScroll(host.playlistScroll, posX);
            return;
        }
        appendHomePlaylistCards(initialCount);
        host.homePlaylistMutating = false;
        host.restoreRowScroll(host.playlistScroll, savedX);
    }

    View buildPlaylistCoverCard(final MusicPlaylist playlist) {
        View card = host.getLayoutInflater().inflate(R.layout.item_music_cover_card,
                host.playlistContainer, false);
        card.setBackground(GlassSurface.card(host));
        MusicCoverView cover = card.findViewById(R.id.ivCoverCard);
        cover.setLabel(playlist.name);
        cover.setCornerRadiusDp(16);
        if (!TextUtils.isEmpty(playlist.cover)) cover.setCoverUrl(playlist.cover);
        ((TextView) card.findViewById(R.id.tvCoverCardName)).setText(playlist.name);
        card.setOnClickListener(v -> host.collectionController.openPlatformCollection(playlist));
        return card;
    }

    void appendHomePlaylistCards(int count) {
        if (count <= 0 || host.playlistContainer == null) return;
        int end = Math.min(host.homePlaylistSource.size(), host.homePlaylistShownCount + count);
        for (int i = host.homePlaylistShownCount; i < end; i++) {
            host.playlistContainer.addView(buildPlaylistCoverCard(host.homePlaylistSource.get(i)));
        }
        host.homePlaylistShownCount = end;
    }

    /** 重建恢复：首帧后每 20ms 补一批卡片直到重建前的展开数量，结束后恢复懒加载追加判断 */
    private void appendRemainingPlaylistCards(final int targetCount) {
        if (host.playlistContainer == null) return;
        host.playlistContainer.post(new Runnable() {
            @Override
            public void run() {
                if (host.playlistContainer == null || host.isFinishing()) {
                    host.homePlaylistMutating = false;
                    return;
                }
                appendHomePlaylistCards(Math.min(AudioPlayerActivity.HOME_PL_APPEND_BATCH,
                        targetCount - host.homePlaylistShownCount));
                if (host.homePlaylistShownCount < targetCount
                        && host.homePlaylistShownCount < host.homePlaylistSource.size()) {
                    host.playlistContainer.postDelayed(this, 20);
                } else {
                    host.homePlaylistMutating = false;
                    maybeAppendHomePlaylistCards();
                }
            }
        });
    }

    /** 横向滑到距末尾约两屏内时追加下一批卡片（一次一批，追加后新增内容有数屏宽，不会连续触发） */
    void maybeAppendHomePlaylistCards() {
        if (host.homePlaylistMutating || host.playlistContainer == null || host.playlistScroll == null) return;
        if (host.playlistScroll.getVisibility() != View.VISIBLE) return;
        if (host.homePlaylistShownCount >= host.homePlaylistSource.size()) return;
        int childW = host.playlistContainer.getWidth();
        int viewW = host.playlistScroll.getWidth();
        if (childW <= 0 || viewW <= 0) return;
        int remainPx = childW - host.playlistScroll.getScrollX() - viewW;
        if (remainPx <= viewW * 2) {
            host.homePlaylistMutating = true;
            appendHomePlaylistCards(Math.min(AudioPlayerActivity.HOME_PL_APPEND_BATCH,
                    host.homePlaylistSource.size() - host.homePlaylistShownCount));
            host.homePlaylistMutating = false;
            // 追加后触发 playlistContainer 自身 layout pass，由其 OnLayoutChangeListener 用最新宽度继续判断
        }
    }

    /** 宝藏歌单详情：类歌单列表，最多 30 首 */
    void openPlaylistDetail(final MusicPlaylist playlist) {
        if (playlist == null) return;
        showListPanel(playlist.name);
        host.listContainer.removeAllViews();
        host.listContainer.addView(host.searchController.buildLoadingHint());
        PlatformApi.playlistSongs(playlist, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                if (host.isFinishing()) return;
                renderTrackList(songs == null ? new ArrayList<>() : songs);
            }

            @Override
            public void onError(String message) {
                if (host.isFinishing()) return;
                host.listContainer.removeAllViews();
                host.listContainer.addView(host.searchController.buildEmptyHint(host.getString(R.string.music_list_failed,
                        TextUtils.isEmpty(message) ? "请求失败" : message)));
            }
        });
    }

    void buildLibraryPage() {
        host.libraryGroups.clear();
        host.libraryGroups.addAll(MusicLibrary.build(host.browsePlatforms()));
        host.libraryContainer.removeAllViews();
        if (host.libraryGroups.isEmpty()) {
            host.libraryContainer.addView(host.searchController.buildEmptyHint(host.getString(R.string.music_library_no_source)));
            return;
        }
        // 榜单本身能看，但没有音源就点不动 —— 先在上头提示一句，别让人白点
        updateLibrarySourceHint();
        for (final MusicLibrary.Group group : host.libraryGroups) {
            View card = host.getLayoutInflater().inflate(R.layout.item_music_library_group,
                    host.libraryContainer, false);
            card.setBackground(GlassSurface.card(host));
            card.findViewById(R.id.btnGroupMore).setBackground(GlassSurface.circle(host));
            ((TextView) card.findViewById(R.id.tvGroupCn)).setText(group.cn);
            TextView en = card.findViewById(R.id.tvGroupEn);
            en.setText(group.en);
            en.setTextColor(ThemeUtil.resolveColor(host, group.toneColorRes));

            // 分组右上角：列出这个平台的全部榜单
            card.findViewById(R.id.btnGroupMore).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showBoardList(group);
                }
            });

            LinearLayout subContainer = card.findViewById(R.id.libSubContainer);
            for (final MusicLibrary.Item item : group.items) {
                View sub = host.getLayoutInflater().inflate(R.layout.item_music_library_sub,
                        subContainer, false);
                sub.setBackground(GlassSurface.listRow(host, false));
                ((TextView) sub.findViewById(R.id.tvSubLabel)).setText(item.label);
                MusicCoverView cover = sub.findViewById(R.id.ivSubCover);
                cover.setLabel(item.label);
                cover.setCornerRadiusDp(12);
                sub.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openBoard(item.board);
                    }
                });
                subContainer.addView(sub);
            }
            host.libraryContainer.addView(card);
        }
    }

    /**
     * 打开一个榜单：进独立榜单歌曲页（PAGE_BOARD_TRACKS），居中显示榜单名，
     * 左侧返回，下面歌曲列表每行左侧带编号。
     */
    void openBoard(final MusicBoard board) {
        if (board == null) return;
        host.boardTracksReturnPage = host.currentPage == AudioPlayerActivity.PAGE_PLATFORM_BOARDS
                ? AudioPlayerActivity.PAGE_PLATFORM_BOARDS : AudioPlayerActivity.PAGE_HOME;
        ((TextView) host.boardTracksPage.findViewById(R.id.tvBoardTracksTitle)).setText(board.name);
        ((TextView) host.boardTracksPage.findViewById(R.id.tvBoardTracksCount)).setText("");
        host.boardTracksSongs.clear();
        if (host.boardTracksScroll != null) host.boardTracksScroll.scrollTo(0, 0);
        host.showPage(AudioPlayerActivity.PAGE_BOARD_TRACKS, true);
        host.boardTracksContainer.removeAllViews();
        host.boardTracksContainer.addView(host.searchController.buildLoadingHint());
        final int token = ++host.boardTracksToken;
        PlatformApi.songs(board, 1, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                if (token != host.boardTracksToken || host.isFinishing()) return;
                if (songs.isEmpty()) {
                    host.boardTracksContainer.removeAllViews();
                    host.boardTracksContainer.addView(host.searchController.buildEmptyHint(host.getString(R.string.music_list_empty)));
                    return;
                }
                host.boardTracksSongs.clear();
                host.boardTracksSongs.addAll(songs);
                ((TextView) host.boardTracksPage.findViewById(R.id.tvBoardTracksCount))
                        .setText("（" + host.getString(R.string.music_playlist_track_count, songs.size()) + "）");
                renderRankedTrackList(songs);
            }

            @Override
            public void onError(String message) {
                if (token != host.boardTracksToken || host.isFinishing()) return;
                host.boardTracksContainer.removeAllViews();
                host.boardTracksContainer.addView(host.searchController.buildEmptyHint(
                        host.getString(R.string.music_list_failed, message)));
            }
        });
    }

    /** 一个平台的全部榜单：进独立平台榜单页（PAGE_PLATFORM_BOARDS），居中显示平台名 + 左返回 */
    void showBoardList(final MusicLibrary.Group group) {
        if (group == null) return;
        ((TextView) host.platformBoardsPage.findViewById(R.id.tvPlatformBoardsTitle)).setText(group.cn);
        if (host.platformBoardsScroll != null) host.platformBoardsScroll.scrollTo(0, 0);
        host.showPage(AudioPlayerActivity.PAGE_PLATFORM_BOARDS, true);
        host.platformBoardsContainer.removeAllViews();
        for (final MusicLibrary.Item item : group.items) {
            View row = host.getLayoutInflater().inflate(R.layout.item_music_playlist_row,
                    host.platformBoardsContainer, false);
            ((TextView) row.findViewById(R.id.tvPlaylistName)).setText(item.label);
            ((TextView) row.findViewById(R.id.tvPlaylistCount))
                    .setText(group.cn + " · " + group.en);
            MusicCoverView cover = row.findViewById(R.id.ivPlaylistCover);
            cover.setLabel(item.label);
            cover.setCornerRadiusDp(10);
            row.setOnClickListener(v -> openBoard(item.board));
            host.platformBoardsContainer.addView(row);
        }
    }

    /** 榜单歌曲列表：每行左侧带 1..N 编号 */
    void renderRankedTrackList(final List<MusicTrack> songs) {
        host.boardTracksContainer.removeAllViews();
        final int count = Math.min(songs.size(), 50);
        for (int i = 0; i < count; i++) {
            final int index = i;
            View row = inflateRankedTrackRow(host.boardTracksContainer, songs.get(i), i + 1);
            row.setOnClickListener(v -> host.playCollection(songs, index));
            host.boardTracksContainer.addView(row);
        }
    }

    View inflateRankedTrackRow(LinearLayout parent, MusicTrack track, int rank) {
        View row = host.getLayoutInflater().inflate(R.layout.item_music_ranked_track, parent, false);
        ((TextView) row.findViewById(R.id.tvRankIndex)).setText(String.valueOf(rank));
        MusicCoverView cover = row.findViewById(R.id.ivRankCover);
        cover.setLabel(track.title);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(track.cover)) cover.setCoverUrl(track.cover);
        ((TextView) row.findViewById(R.id.tvRankTitle)).setText(track.title);
        ((TextView) row.findViewById(R.id.tvRankArtist)).setText(track.artist);
        final ImageView fav = row.findViewById(R.id.btnRankFav);
        host.lyricController.applyFavoriteIcon(fav, host.isFavorite(track));
        fav.setOnClickListener(v -> {
            host.collectionController.toggleFavorite(track);
            host.lyricController.applyFavoriteIcon(fav, host.isFavorite(track));
        });
        row.findViewById(R.id.btnRankMore).setOnClickListener(v ->
                host.collectionController.showTrackActionSheet(track, AudioPlayerActivity.PAGE_BOARD_TRACKS, ""));
        return row;
    }

    void renderTrackList(final List<MusicTrack> songs) {
        host.listContainer.removeAllViews();
        // 再兜一层：即使某个接口返回了几百首，也只渲染前 50 行
        final int count = Math.min(songs.size(), 50);
        for (int i = 0; i < count; i++) {
            final int index = i;
            View row = host.searchController.inflateTrackRow(host.listContainer, songs.get(i), null);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    host.playCollection(songs, index);
                }
            });
            host.listContainer.addView(row);
        }
    }

    void showListPanel(String title) {
        if (host.listScroll != null) host.listScroll.scrollTo(0, 0);
        host.tvListTitle.setText(title);
        host.listPanel.setVisibility(View.VISIBLE);
        host.homeScroll.setVisibility(View.GONE);
        host.libraryPage.setVisibility(View.GONE);
    }

    void hideListPanel() {
        if (host.listScroll != null) host.listScroll.scrollTo(0, 0);
        host.listPanel.setVisibility(View.GONE);
        host.listContainer.removeAllViews();
        host.homeScroll.setVisibility(host.libraryTab ? View.GONE : View.VISIBLE);
        host.libraryPage.setVisibility(host.libraryTab ? View.VISIBLE : View.GONE);
    }

    /** 关掉列表页：搜索状态下顺手清空关键词，回到原来的页面 */
    void closeList() {
        if (host.etSearch != null && !TextUtils.isEmpty(host.etSearch.getText())) {
            host.etSearch.setText("");
            return;
        }
        hideListPanel();
    }

    void initTabs() {
        host.tvTabMusic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clearSearch();
                hideListPanel();
                showTab(false);
            }
        });
        // 长按 Music 选择软件启动后进入的板块（原退出逻辑已移到音乐首页按钮）
        host.tvTabMusic.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            StartupSectionDialog.show(host);
            return true;
        });
        host.tvTabLibrary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clearSearch();
                hideListPanel();
                showTab(true);
            }
        });
        showTab(false);
    }

    void clearSearch() {
        if (host.etSearch != null && !TextUtils.isEmpty(host.etSearch.getText())) host.etSearch.setText("");
        host.searchController.hideKeyboard();
    }

    /** 选中项变大加粗，另一个退成灰色小字；列表页打开时两个页面都让位 */
    void showTab(boolean library) {
        host.libraryTab = library;
        boolean panelShowing = host.listPanel.getVisibility() == View.VISIBLE;
        host.homeScroll.setVisibility(!library && !panelShowing ? View.VISIBLE : View.GONE);
        host.libraryPage.setVisibility(library && !panelShowing ? View.VISIBLE : View.GONE);

        int active = ThemeUtil.resolveColor(host, R.color.ui_text_primary);
        int idle = ThemeUtil.resolveColor(host, R.color.ui_text_tertiary);
        float big = host.getResources().getDimension(R.dimen.ts_34);
        float small = host.getResources().getDimension(R.dimen.ts_24);

        host.tvTabMusic.setTextColor(library ? idle : active);
        host.tvTabMusic.setTextSize(TypedValue.COMPLEX_UNIT_PX, library ? small : big);
        host.tvTabMusic.setTypeface(null, library ? Typeface.NORMAL : Typeface.BOLD);

        host.tvTabLibrary.setTextColor(library ? active : idle);
        host.tvTabLibrary.setTextSize(TypedValue.COMPLEX_UNIT_PX, library ? big : small);
        host.tvTabLibrary.setTypeface(null, library ? Typeface.BOLD : Typeface.NORMAL);
    }
    }
