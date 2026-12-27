package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.util.ThemeUtil;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.net.Uri;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicStats;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.PlayHistory;
import com.github.tvbox.osc.music.api.MusicPlaylist;
import com.github.tvbox.osc.music.api.PlatformApi;
import com.github.tvbox.osc.music.qr.MusicQrCodec;
import com.github.tvbox.osc.music.qr.MusicSongSharePoster;
import com.github.tvbox.osc.ui.dialog.RenamePlaylistDialog;
import com.github.tvbox.osc.ui.widget.GlassSurface;
import com.github.tvbox.osc.ui.widget.MusicCoverView;
import com.github.tvbox.osc.util.LunarCalendarUtils;
import org.json.JSONArray;
import org.json.JSONObject;
import com.github.tvbox.osc.util.FileUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** 我的音乐、收藏/最近/本地、歌单与批量管理；由 AudioPlayerActivity 持有，共享其播放器、页面路由与状态。 */
final class MusicCollectionController {
    final AudioPlayerActivity host;

    MusicCollectionController(AudioPlayerActivity host) {
        this.host = host;
    }

    void initMine() {
        host.btnMineSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.showPage(AudioPlayerActivity.PAGE_SETTINGS, true);
            }
        });
        // 个人信息卡 → 听歌画像
        host.findViewById(R.id.rowMineProfile).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.statsPeriod = MusicStats.PERIOD_YEAR;
                host.showPage(AudioPlayerActivity.PAGE_MUSIC_STATS, true);
            }
        });
        host.btnMineImport.setOnClickListener(v -> host.qrTransferController.showImportSheet());
        host.btnMineAdd.setOnClickListener(v -> showCreatePlaylistSheet(null));
        host.btnMinePlaylistBatch.setOnClickListener(v -> openPlaylistBatchPage());
        host.tvMineSelfCount.setOnClickListener(v -> {
            host.minePlaylistTab = 0;
            buildMinePage();
        });
        host.tvMineCollectCount.setOnClickListener(v -> {
            host.minePlaylistTab = 1;
            buildMinePage();
        });
        host.findViewById(R.id.btnPlaylistBatchSelectAll).setOnClickListener(v ->
                toggleSelectAllPlaylists());
        host.findViewById(R.id.btnPlaylistBatchDone).setOnClickListener(v ->
                closePlaylistBatchPage());
        host.findViewById(R.id.btnPlaylistBatchDelete).setOnClickListener(v ->
                deleteSelectedPlaylists());

        host.btnMineFav.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openFavoritePage();
            }
        });
        host.btnMineRecent.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openRecentPage();
            }
        });
        host.btnMineLocal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLocalPage();
            }
        });
        buildMinePage();
    }

    void refreshMineTitle() {
        if (host.tvMineTitle != null) host.tvMineTitle.setText(LunarCalendarUtils.todayText());
    }

    void buildMinePage() {
        if (host.minePlaylistContainer == null) return;
        List<MusicTrack> favorites = loadStored(AudioPlayerActivity.PREF_FAV);
        List<MusicTrack> recent = loadStored(AudioPlayerActivity.PREF_RECENT);

        host.ivMineAvatar.setLabel("M");
        host.ivMineAvatar.setCornerRadiusDp(24);
        // 外面只显示总听歌时长，画像详情点进去看
        if (host.tvMineListen != null) {
            host.tvMineListen.setText(host.getString(R.string.mine_listen_format,
                    PlayHistory.formatTotal(host.settingsController.totalPlayedMs())));
        }
        bindMineStatStack(host.mineFavStack, favorites, host.getString(R.string.mine_fav));
        bindMineStatStack(host.mineRecentStack, recent, host.getString(R.string.mine_recent));
        bindMineStatStack(host.mineLocalStack, host.allTracks, host.getString(R.string.mine_local));
        host.tvMineFavCount.setText(host.getString(R.string.mine_fav) + " " + favorites.size());
        host.tvMineRecentCount.setText(host.getString(R.string.mine_recent) + " " + recent.size());
        host.tvMineLocalCount.setText(host.getString(R.string.mine_local) + " " + host.allTracks.size());

        List<CustomPlaylist> playlists = loadCustomPlaylists();
        List<MusicPlaylist> collected = loadStoredPlaylists(AudioPlayerActivity.PREF_COLLECT_PLAYLISTS);
        host.tvMineSelfCount.setText(host.getString(R.string.mine_self_playlists_format, playlists.size()));
        host.tvMineCollectCount.setText(host.getString(R.string.mine_collect_playlists_format, collected.size()));
        setMinePlaylistTabStyle(host.tvMineSelfCount, host.minePlaylistTab == 0);
        setMinePlaylistTabStyle(host.tvMineCollectCount, host.minePlaylistTab == 1);
        host.btnMineAdd.setVisibility(host.minePlaylistTab == 0 ? View.VISIBLE : View.GONE);
        host.btnMinePlaylistBatch.setVisibility(host.minePlaylistTab == 0 ? View.VISIBLE : View.GONE);

        host.minePlaylistContainer.removeAllViews();
        if (host.minePlaylistTab == 0) {
            View newRow = host.getLayoutInflater().inflate(
                    R.layout.item_music_new_playlist_row, host.minePlaylistContainer, false);
            newRow.setOnClickListener(v -> showCreatePlaylistSheet(null));
            host.minePlaylistContainer.addView(newRow);
            for (CustomPlaylist playlist : playlists) {
                addMinePlaylistRow(playlist.name, playlist.tracks, playlist.name, playlist.id, playlist.cover);
            }
        } else {
            View moreRow = host.getLayoutInflater().inflate(
                    R.layout.item_music_new_playlist_row, host.minePlaylistContainer, false);
            ImageView icon = moreRow.findViewById(R.id.ivNewPlaylistIcon);
            if (icon != null) {
                icon.setImageResource(R.drawable.ic_music_heart);
                icon.setColorFilter(ThemeUtil.resolveColor(host, R.color.music_favorite_red));
            }
            TextView label = moreRow.findViewById(R.id.tvNewPlaylistName);
            if (label != null) label.setText(R.string.music_discover_more_playlists);
            moreRow.setOnClickListener(v -> openPlaylistListPage());
            host.minePlaylistContainer.addView(moreRow);
            for (MusicPlaylist playlist : collected) {
                host.minePlaylistContainer.addView(buildStoredPlaylistRow(host.minePlaylistContainer, playlist));
            }
        }
    }

    void setMinePlaylistTabStyle(TextView tab, boolean active) {
        tab.setTextColor(ThemeUtil.resolveColor(host,
                active ? R.color.ui_accent : R.color.ui_text_tertiary));
        tab.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                host.getResources().getDimension(R.dimen.ts_20));
        tab.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
    }

    void addMinePlaylistRow(String name, final List<MusicTrack> tracks,
    String coverLabel, final String playlistId, String playlistCover) {
        View row = host.getLayoutInflater().inflate(R.layout.item_music_playlist_row,
                host.minePlaylistContainer, false);
        // 与「新建歌单」行对齐：去掉行内左右 padding 和右侧箭头缩进
        row.setPadding(0, row.getPaddingTop(), 0, row.getPaddingBottom());
        View arrow = row.findViewById(R.id.ivPlaylistArrow);
        if (arrow != null) {
            LinearLayout.LayoutParams arrowLp = (LinearLayout.LayoutParams) arrow.getLayoutParams();
            arrowLp.setMarginEnd(0);
            arrowLp.rightMargin = 0;
            arrow.setLayoutParams(arrowLp);
        }
        ((TextView) row.findViewById(R.id.tvPlaylistName)).setText(name);
        ((TextView) row.findViewById(R.id.tvPlaylistCount))
                .setText(host.getString(R.string.music_playlist_track_count, tracks.size()));
        MusicCoverView cover = row.findViewById(R.id.ivPlaylistCover);
        cover.setLabel(coverLabel);
        cover.setCornerRadiusDp(10);
        String minePlCover = !TextUtils.isEmpty(playlistCover)
                ? playlistCover : host.firstCoveredTrackCover(tracks);
        if (!TextUtils.isEmpty(minePlCover)) cover.setCoverUrl(minePlCover);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCustomPlaylistPage(playlistId);
            }
        });
        host.minePlaylistContainer.addView(row);
    }

    void openStoredList(String title, List<MusicTrack> tracks) {
        if (tracks == null || tracks.isEmpty()) {
            host.toast(host.getString(R.string.music_playlist_empty));
            return;
        }
        // 列表面板在首页里，从「我的」点进来得先把首页显示出来
        host.showPage(AudioPlayerActivity.PAGE_HOME, false);
        host.homeController.showListPanel(title);
        host.homeController.renderTrackList(new ArrayList<>(tracks));
    }

    void initPlaylistDetailPage() {
        host.findViewById(R.id.btnPltBack).setOnClickListener(v -> host.showPage(host.playlistOriginPage, true));
        host.findViewById(R.id.btnPltShare).setOnClickListener(v -> {
            CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), host.currentPlaylistId);
            if (playlist != null) {
                List<MusicTrack> tracks = playlistTracks(host.currentPlaylistId);
                String cover = TextUtils.isEmpty(playlist.cover)
                        ? host.firstCoveredTrackCover(tracks) : playlist.cover;
                host.qrTransferController.share(new MusicQrTransferController.ShareSpec(
                        playlist.name, "", host.getString(R.string.music_qr_source_self),
                        cover, tracks, null));
            }
        });
        host.findViewById(R.id.btnPltSearch).setOnClickListener(v ->
                host.searchController.openSearchPage(AudioPlayerActivity.SEARCH_SCOPE_PLAYLIST, host.currentPlaylistId, ""));
        host.findViewById(R.id.btnPltMenu).setOnClickListener(v -> showPlaylistMenuSheet());
        host.ivPltBigCover.setOnClickListener(v -> showPlaylistCoverSheet());
        host.findViewById(R.id.btnPltPlay).setOnClickListener(v -> {
            List<MusicTrack> tracks = playlistTracks(host.currentPlaylistId);
            if (tracks.isEmpty()) host.toast(host.getString(R.string.music_playlist_empty));
            else host.playCollection(tracks, 0);
        });
        host.findViewById(R.id.btnPltBatch).setOnClickListener(v -> {
            CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), host.currentPlaylistId);
            if (playlist == null) return;
            openBatchPage(AudioPlayerActivity.PAGE_CUSTOM_PLAYLIST, playlistTracks(host.currentPlaylistId),
                    playlist.name, host.currentPlaylistId);
        });
    }

    void openCustomPlaylistPage(String id) {
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), id);
        if (playlist == null) {
            host.toast(host.getString(R.string.music_playlist_empty));
            return;
        }
        host.currentPlaylistId = id;
        host.playlistOriginPage = host.currentPage == AudioPlayerActivity.PAGE_CUSTOM_PLAYLIST ? AudioPlayerActivity.PAGE_MINE : host.currentPage;
        host.showPage(AudioPlayerActivity.PAGE_CUSTOM_PLAYLIST, true);
        buildPlaylistDetailPage();
    }

    List<MusicTrack> playlistTracks(String id) {
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), id);
        List<MusicTrack> tracks = playlist == null
                ? new ArrayList<>() : new ArrayList<>(playlist.tracks);
        boolean byName = host.getSharedPreferences(AudioPlayerActivity.PREF_PL_SORT, host.MODE_PRIVATE).getInt(id, 0) == 1;
        if (byName) Collections.sort(tracks, (a, b) -> a.title.compareTo(b.title));
        return tracks;
    }

    void buildPlaylistDetailPage() {
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), host.currentPlaylistId);
        if (playlist == null) return;
        host.tvPltTitle.setText(playlist.name);
        host.tvPltCountLine.setText(host.getString(R.string.music_playlist_track_count, playlist.tracks.size()));
        host.ivPltBigCover.setLabel(playlist.name);
        host.ivPltBigCover.setCornerRadiusDp(20);
        host.ivPltBigCover.setContentDescription(host.getString(R.string.music_playlist_cover));
        String pltCover = !TextUtils.isEmpty(playlist.cover) ? playlist.cover
                : host.firstCoveredTrackCover(playlist.tracks);
        if (TextUtils.isEmpty(pltCover)) host.ivPltBigCover.setCover(null);
        else host.ivPltBigCover.setCoverUrl(pltCover);

        List<MusicTrack> tracks = playlistTracks(host.currentPlaylistId);
        host.pltTrackList.removeAllViews();
        if (tracks.isEmpty()) {
            host.pltTrackList.addView(host.searchController.buildEmptyHint(host.getString(R.string.music_playlist_empty)));
            return;
        }
        host.qrTransferController.hydratePlaceholdersIfNeeded(tracks, host.currentPlaylistId, false);
        for (int i = 0; i < tracks.size(); i++) {
            host.pltTrackList.addView(inflateCollectionRow(host.pltTrackList, tracks.get(i), i,
                    tracks, AudioPlayerActivity.PAGE_CUSTOM_PLAYLIST, host.currentPlaylistId));
        }
    }

    void showPlaylistMenuSheet() {
        final Dialog dialog = host.showBottomSheet(R.layout.music_playlist_menu_sheet);
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), host.currentPlaylistId);
        if (playlist == null) {
            dialog.dismiss();
            return;
        }
        ((TextView) dialog.findViewById(R.id.tvPltMenuTitle)).setText(playlist.name);
        final TextView sort = dialog.findViewById(R.id.btnPltMenuSort);
        final boolean byName = host.getSharedPreferences(AudioPlayerActivity.PREF_PL_SORT, host.MODE_PRIVATE)
                .getInt(host.currentPlaylistId, 0) == 1;
        sort.setText(byName ? R.string.music_menu_sort_default : R.string.music_menu_sort_name);
        dialog.findViewById(R.id.pltMenuScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnPltMenuClose).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnPltMenuAddRecent).setOnClickListener(v -> {
            dialog.dismiss();
            openAddFromRecentPage(AudioPlayerActivity.PAGE_CUSTOM_PLAYLIST, host.currentPlaylistId);
        });
        sort.setOnClickListener(v -> {
            host.getSharedPreferences(AudioPlayerActivity.PREF_PL_SORT, host.MODE_PRIVATE).edit()
                    .putInt(host.currentPlaylistId, byName ? 0 : 1).apply();
            dialog.dismiss();
            buildPlaylistDetailPage();
        });
        dialog.findViewById(R.id.btnPltMenuRename).setOnClickListener(v -> {
            dialog.dismiss();
            showRenamePlaylistDialog();
        });
        dialog.findViewById(R.id.btnPltMenuCover).setOnClickListener(v -> {
            dialog.dismiss();
            showPlaylistCoverSheet();
        });
        dialog.findViewById(R.id.btnPltMenuDelete).setOnClickListener(v -> {
            dialog.dismiss();
            showDeletePlaylistDialog();
        });
    }

    /** 自建歌单封面设置：相册上传 / 选用歌单内歌曲封面 / 恢复默认 */
    void showPlaylistCoverSheet() {
        final CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), host.currentPlaylistId);
        if (playlist == null) return;
        final Dialog dialog = host.showBottomSheet(R.layout.music_playlist_cover_sheet);
        dialog.findViewById(R.id.pltCoverScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnPltCoverUpload).setOnClickListener(v -> {
            dialog.dismiss();
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                host.startActivityForResult(Intent.createChooser(
                        pick, host.getString(R.string.music_playlist_cover_upload)),
                        AudioPlayerActivity.REQUEST_PICK_PLAYLIST_COVER);
            } catch (Throwable ignored) {
                host.toast(host.getString(R.string.music_playlist_cover_failed));
            }
        });
        dialog.findViewById(R.id.btnPltCoverReset).setOnClickListener(v -> {
            dialog.dismiss();
            setCustomPlaylistCover("");
        });

        final List<MusicTrack> coverSongs = new ArrayList<>();
        for (MusicTrack track : playlist.tracks) {
            if (track != null && !TextUtils.isEmpty(track.cover)) coverSongs.add(track);
        }
        final GridView grid = dialog.findViewById(R.id.gvPltCoverSongs);
        final TextView emptyHint = dialog.findViewById(R.id.tvPltCoverEmptyHint);
        if (coverSongs.isEmpty()) {
            grid.setVisibility(View.GONE);
            emptyHint.setVisibility(View.VISIBLE);
        } else {
            grid.setAdapter(new BaseAdapter() {
                @Override
                public int getCount() {
                    return coverSongs.size();
                }

                @Override
                public Object getItem(int position) {
                    return coverSongs.get(position);
                }

                @Override
                public long getItemId(int position) {
                    return position;
                }

                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    View view = host.getLayoutInflater().inflate(R.layout.item_music_cover_pick, parent, false);
                    final MusicTrack track = coverSongs.get(position);
                    MusicCoverView cover = view.findViewById(R.id.ivCoverPick);
                    cover.setLabel(track.title);
                    cover.setCornerRadiusDp(12);
                    cover.setCoverUrl(track.cover);
                    ((TextView) view.findViewById(R.id.tvCoverPickName)).setText(track.title);
                    view.setOnClickListener(v -> {
                        dialog.dismiss();
                        setCustomPlaylistCover(track.cover);
                    });
                    return view;
                }
            });
            // 抽屉整体 wrap_content：按实际行数计算 GridView 高度（最多 3 行可滚动），避免底部留空
            grid.post(() -> {
                int width = grid.getWidth();
                if (width <= 0) return;
                int spacing = host.dp(10);
                int itemWidth = (width - spacing * 2) / 3;
                View probe = host.getLayoutInflater().inflate(R.layout.item_music_cover_pick, grid, false);
                probe.measure(View.MeasureSpec.makeMeasureSpec(itemWidth, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                int rows = Math.min(3, (coverSongs.size() + 2) / 3);
                int height = probe.getMeasuredHeight() * rows + spacing * (rows - 1) + host.dp(2);
                ViewGroup.LayoutParams lp = grid.getLayoutParams();
                lp.height = height;
                grid.setLayoutParams(lp);
            });
        }
    }

    void setCustomPlaylistCover(String cover) {
        List<CustomPlaylist> all = loadCustomPlaylists();
        CustomPlaylist target = findCustomPlaylist(all, host.currentPlaylistId);
        if (target == null) return;
        target.cover = cover == null ? "" : cover;
        saveCustomPlaylists(all);
        buildMinePage();
        buildPlaylistDetailPage();
        host.toast(host.getString(R.string.music_playlist_cover_saved));
    }

    /** 把相册选中的图片居中裁剪并压缩到 512×512，保存到应用自有目录，返回绝对路径 */
    String saveAlbumCoverToLocal(Uri uri, String playlistId) {
        if (uri == null) return null;
        File dir = new File(FileUtils.getRootPath(), "playlist_covers");
        if (!dir.exists() && !dir.mkdirs()) return null;
        File out = new File(dir, playlistId + "_" + System.currentTimeMillis() + ".jpg");
        InputStream in = null;
        FileOutputStream fos = null;
        Bitmap src = null;
        Bitmap square = null;
        Bitmap scaled = null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            in = host.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            BitmapFactory.decodeStream(in, null, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            int minSide = Math.min(bounds.outWidth, bounds.outHeight);
            while (minSide / sample > 1024) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            try { in.close(); } catch (Throwable ignored) {}
            in = host.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            src = BitmapFactory.decodeStream(in, null, opts);
            if (src == null) return null;
            int w = src.getWidth();
            int h = src.getHeight();
            int side = Math.min(w, h);
            int left = (w - side) / 2;
            int top = (h - side) / 2;
            square = Bitmap.createBitmap(src, left, top, side, side);
            scaled = Bitmap.createScaledBitmap(square, 512, 512, true);
            fos = new FileOutputStream(out);
            if (!scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)) return null;
            fos.flush();
            // 清理该歌单旧的本地上传封面，避免反复换图堆积
            File[] old = dir.listFiles((d, name) ->
                    name.startsWith(playlistId + "_") && !name.equals(out.getName()));
            if (old != null) {
                for (File f : old) {
                    if (f.isFile()) f.delete();
                }
            }
            return out.getAbsolutePath();
        } catch (Throwable ignored) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) {}
            try { if (fos != null) fos.close(); } catch (Throwable ignored) {}
            if (src != null && src != square) src.recycle();
            if (square != null && square != scaled) square.recycle();
            if (scaled != null) scaled.recycle();
        }
    }

    void showRenamePlaylistDialog() {
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), host.currentPlaylistId);
        if (playlist == null) return;
        new RenamePlaylistDialog(host, playlist.name, name -> {
            List<CustomPlaylist> all = loadCustomPlaylists();
            CustomPlaylist target = findCustomPlaylist(all, host.currentPlaylistId);
            if (target == null) return;
            target.name = name;
            saveCustomPlaylists(all);
            buildMinePage();
            buildPlaylistDetailPage();
        }).show();
    }

    void showDeletePlaylistDialog() {
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), host.currentPlaylistId);
        if (playlist == null) return;
        new android.app.AlertDialog.Builder(host)
                .setTitle(R.string.music_playlist_delete)
                .setMessage(host.getString(R.string.music_playlist_delete_confirm, playlist.name))
                .setPositiveButton(R.string.music_confirm, (dialog, which) -> {
                    List<CustomPlaylist> all = loadCustomPlaylists();
                    CustomPlaylist target = findCustomPlaylist(all, host.currentPlaylistId);
                    if (target != null) all.remove(target);
                    saveCustomPlaylists(all);
                    buildMinePage();
                    host.showPage(AudioPlayerActivity.PAGE_MINE, true);
                })
                .setNegativeButton(R.string.music_cancel, null)
                .show();
    }

    void initCollectionDetailPage() {
        host.findViewById(R.id.btnColBack).setOnClickListener(v -> host.showPage(host.collectionReturnPage, true));
        host.findViewById(R.id.btnColShare).setOnClickListener(v -> {
            if (host.collectionOrigin == AudioPlayerActivity.COLLECTION_PLAYLIST
                    && host.collectionPlaylist != null) {
                MusicPlaylist pl = host.collectionPlaylist;
                String cover = TextUtils.isEmpty(host.collectionCover) ? pl.cover : host.collectionCover;
                String source = PlatformApi.displayName(pl.platform);
                MusicQrCodec.PlaylistRef ref = new MusicQrCodec.PlaylistRef(
                        pl.platform, pl.id, pl.name,
                        host.collectionAuthor, cover,
                        pl.total > 0 ? pl.total : host.collectionTracks.size(), pl.playCount,
                        MusicSongSharePoster.playlistPageUrl(pl.platform, pl.id));
                host.qrTransferController.share(new MusicQrTransferController.ShareSpec(
                        pl.name, host.collectionAuthor, source, cover, host.collectionTracks, ref));
            } else {
                host.qrTransferController.share(new MusicQrTransferController.ShareSpec(
                        host.collectionTitle, host.collectionSubtitle,
                        host.getString(R.string.music_qr_source_curated), host.collectionCover,
                        host.collectionTracks, null));
            }
        });
        host.findViewById(R.id.btnColPlay).setOnClickListener(v -> {
            if (host.collectionOrigin == AudioPlayerActivity.COLLECTION_PLAYLIST && host.collectionPlaylist != null) {
                addRecentPlaylist(host.collectionPlaylist);
            }
            host.playCollection(host.collectionTracks, 0);
        });
        host.findViewById(R.id.btnColSearch).setOnClickListener(v ->
                host.searchController.openSearchPage(AudioPlayerActivity.SEARCH_SCOPE_COLLECTION, "", ""));
        host.findViewById(R.id.btnColFavorite).setOnClickListener(v ->
                toggleCollectedPlaylist(host.collectionPlaylist));
        // 远程歌单右上角是刷新键；首页轮播图的本地汇总歌单没有右上角按钮
        host.findViewById(R.id.btnColMenu).setOnClickListener(v -> reloadCollection());
    }

    String collectionSortKey() {
        return host.collectionTitle + "_" + host.collectionOrigin;
    }

    void sortCollectionTracks() {
        boolean byName = host.getSharedPreferences(AudioPlayerActivity.PREF_COL_SORT, host.MODE_PRIVATE)
                .getInt(collectionSortKey(), 0) == 1;
        if (byName && host.collectionTracks.size() > 1) {
            Collections.sort(host.collectionTracks, (a, b) -> a.title.compareTo(b.title));
        }
    }

    /** 重新拉取当前远程歌单的歌曲（右上角刷新键） */
    void reloadCollection() {
        if (host.collectionOrigin != AudioPlayerActivity.COLLECTION_PLAYLIST || host.collectionPlaylist == null) return;
        final int token = ++host.collectionLoadToken;
        host.collectionLoading = true;
        PlatformApi.playlistSongs(host.collectionPlaylist, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                if (token != host.collectionLoadToken || host.isFinishing()) return;
                host.collectionLoading = false;
                host.collectionTracks.clear();
                if (songs != null) host.collectionTracks.addAll(songs);
                sortCollectionTracks();
                ensureCollectionCoverFromTracks();
                buildCollectionDetailPage();
                host.toast(host.getString(R.string.music_playlist_refreshed));
            }

            @Override
            public void onError(String message) {
                if (token != host.collectionLoadToken || host.isFinishing()) return;
                host.collectionLoading = false;
                buildCollectionDetailPage();
                host.toast(host.getString(R.string.music_list_failed,
                        TextUtils.isEmpty(message) ? "请求失败" : message));
            }
        });
    }

    /** 首页推荐卡：直接带着随机 30 首进类「喜欢」详情页 */
    void openCuratedCollection(String title, String subtitle, List<MusicTrack> tracks) {
        host.collectionOrigin = AudioPlayerActivity.COLLECTION_CURATED;
        host.collectionReturnPage = host.currentPage;
        host.collectionTitle = title;
        host.collectionSubtitle = subtitle;
        host.collectionCover = host.firstCoveredTrackCover(tracks);
        host.collectionAuthor = "我";
        host.collectionPlaylist = null;
        host.collectionTracks.clear();
        if (tracks != null) host.collectionTracks.addAll(tracks);
        host.collectionLoading = false;
        host.collectionLoadToken++;
        sortCollectionTracks();
        host.showPage(AudioPlayerActivity.PAGE_COLLECTION_DETAIL, true);
        buildCollectionDetailPage();
    }

    /** 首页第三行右侧箭头 / 我的页「发现更多歌单」：第一级展示五个平台，可切网格或列表 */
    void openPlaylistListPage() {
        boolean entering = host.currentPage != AudioPlayerActivity.PAGE_PLAYLIST_LIST;
        if (entering) host.playlistListReturnPage = host.currentPage;
        if (entering && host.plSelectedPlatform != null) {
            exitPlPlatform();
        }
        host.showPage(AudioPlayerActivity.PAGE_PLAYLIST_LIST, true);
        if (host.plSelectedPlatform == null) {
            host.plLastRenderKey = null;
            applyPlaylistFilter();
        }
        updatePlViewToggleIcon();
    }

    void initPlaylistListPage() {
        host.findViewById(R.id.btnPlBack).setOnClickListener(v -> host.onBackPressed());
        host.plPageScroll = host.findViewById(R.id.plPageScroll);
        host.btnPlViewToggle = host.findViewById(R.id.btnPlViewToggle);
        host.btnPlLoadMore = host.findViewById(R.id.btnPlLoadMore);
        host.plSearchBox = host.findViewById(R.id.plSearchBox);
        host.etPlSearch = host.findViewById(R.id.etPlSearch);
        host.btnPlSearchClear = host.findViewById(R.id.btnPlSearchClear);
        host.btnPlSearch = host.findViewById(R.id.btnPlSearch);
        host.btnPlSearchCancel = host.findViewById(R.id.btnPlSearchCancel);
        host.tvPlPageTitle = host.findViewById(R.id.tvPlPageTitle);

        host.btnPlViewToggle.setBackground(GlassSurface.circle(host));
        com.github.tvbox.osc.util.MotionCompat.attachPressScale(host.btnPlViewToggle);
        host.btnPlSearch.setBackground(GlassSurface.circle(host));
        host.btnPlLoadMore.setBackground(GlassSurface.chip(host, false));
        host.btnPlViewToggle.setOnClickListener(v -> {
            boolean onPlatform = host.plSelectedPlatform == null;
            boolean next = !(onPlatform ? isPlPlatformGrid() : isPlSongGrid());
            host.saveSetting(onPlatform ? AudioPlayerActivity.PREF_PL_PLATFORM_GRID : AudioPlayerActivity.PREF_PL_SONG_GRID, next);
            host.plLastRenderKey = null;
            applyPlaylistFilter();
        });
        host.btnPlLoadMore.setOnClickListener(v -> loadPlatformPlaylists(true));
        updatePlViewToggleIcon();

        host.btnPlSearch.setOnClickListener(v -> {
            if (host.plSearchOpen) closePlaylistSearch();
            else openPlaylistSearch();
        });
        host.btnPlSearchCancel.setOnClickListener(v -> closePlaylistSearch());
        host.btnPlSearchClear.setOnClickListener(v -> {
            host.etPlSearch.setText("");
            applyPlaylistFilter();
        });
        host.etPlSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                host.btnPlSearchClear.setVisibility(
                        e.length() > 0 ? View.VISIBLE : View.GONE);
                applyPlaylistFilter();
            }
        });
        host.etPlSearch.setOnEditorActionListener((v, actionId, event) -> {
            host.searchController.hideKeyboard();
            host.etPlSearch.clearFocus();
            return true;
        });
    }

    boolean isPlPlatformGrid() {
        return host.getSetting(AudioPlayerActivity.PREF_PL_PLATFORM_GRID, true);
    }

    boolean isPlSongGrid() {
        return host.getSetting(AudioPlayerActivity.PREF_PL_SONG_GRID, true);
    }

    void updatePlViewToggleIcon() {
        if (host.btnPlViewToggle == null) return;
        boolean grid = host.plSelectedPlatform == null ? isPlPlatformGrid() : isPlSongGrid();
        host.btnPlViewToggle.setImageResource(grid ? R.drawable.ic_view_grid : R.drawable.ic_view_list);
        host.btnPlViewToggle.setColorFilter(ThemeUtil.resolveColor(host, R.color.ui_text_secondary));
    }

    /**
     * 点放大镜展开搜索：搜索框固定占满标题区（weight=1），只做 alpha + translationX 硬件动画，
     * 不再逐帧改 layoutParams 宽度触发整行 requestLayout；键盘延后 90ms 弹出，避开首段动画帧。
     */
    void openPlaylistSearch() {
        if (host.plSearchOpen || host.plSearchBox == null) return;
        host.plSearchOpen = true;
        host.plSearchBox.animate().cancel();
        host.tvPlPageTitle.animate().cancel();
        host.tvPlPageTitle.setVisibility(View.GONE);
        host.btnPlSearch.setVisibility(View.GONE);
        host.btnPlSearchCancel.setVisibility(View.VISIBLE);
        host.btnPlSearchCancel.setAlpha(1f);

        host.plSearchBox.setVisibility(View.VISIBLE);
        host.plSearchBox.setAlpha(0f);
        host.plSearchBox.setTranslationX(host.dp(40));
        host.plSearchBox.animate().alpha(1f).translationX(0f).setDuration(200)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();

        host.plSearchBox.removeCallbacks(host.showPlKeyboardRunnable);
        host.plSearchBox.postDelayed(host.showPlKeyboardRunnable, 90);
    }

    /** 收起搜索（右上角取消按钮 / 放大镜 / 返回键共用）：淡出并右滑，动画结束再切显隐，避免布局抖动 */
    void closePlaylistSearch() {
        if (!host.plSearchOpen || host.plSearchBox == null) return;
        host.plSearchOpen = false;
        host.plSearchBox.removeCallbacks(host.showPlKeyboardRunnable);
        host.searchController.hideKeyboard();
        host.etPlSearch.clearFocus();
        host.etPlSearch.setText("");
        host.btnPlSearchClear.setVisibility(View.GONE);

        host.btnPlSearchCancel.setVisibility(View.GONE);
        host.btnPlSearch.setVisibility(View.VISIBLE);
        host.plSearchBox.animate().cancel();
        host.plSearchBox.animate().alpha(0f).translationX(host.dp(36)).setDuration(160)
                .withEndAction(() -> {
                    if (host.plSearchOpen) return;
                    host.plSearchBox.setVisibility(View.GONE);
                    host.plSearchBox.setAlpha(1f);
                    host.plSearchBox.setTranslationX(0f);
                }).start();
        host.tvPlPageTitle.setAlpha(0f);
        host.tvPlPageTitle.setVisibility(View.VISIBLE);
        host.tvPlPageTitle.animate().alpha(1f).setDuration(180).start();
        // setText("") 非空时已触发一次过滤，这里兜底原本就为空的情况；applyPlaylistFilter 内部按 key 去重
        applyPlaylistFilter();
    }

    /** 关键词过滤：平台级匹配平台名/英文名，歌单级匹配歌单名、作者、平台名 */
    void applyPlaylistFilter() {
        if (host.plPageContainer == null) return;
        String keyword = host.etPlSearch == null || host.etPlSearch.getText() == null
                ? "" : host.etPlSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        String renderKey = (host.plSelectedPlatform == null ? "PF" : host.plSelectedPlatform)
                + (host.plSelectedPlatform == null ? isPlPlatformGrid() : isPlSongGrid()) + "|" + keyword;
        if (renderKey.equals(host.plLastRenderKey)) {
            updatePlLoadMoreButton();
            return;
        }
        host.plLastRenderKey = renderKey;
        if (host.plSelectedPlatform == null) {
            List<String> all = host.browsePlatforms();
            if (keyword.isEmpty()) {
                buildPlatformListContent(all);
                return;
            }
            List<String> hits = new ArrayList<>();
            for (String platform : all) {
                if (host.matches(PlatformApi.displayName(platform), keyword)
                        || host.matches(PlatformApi.displayNameEn(platform), keyword)
                        || host.matches(platform, keyword)) {
                    hits.add(platform);
                }
            }
            buildPlatformListContent(hits);
            return;
        }
        List<MusicPlaylist> hits = new ArrayList<>();
        for (MusicPlaylist playlist : host.plPlatformPlaylists) {
            if (keyword.isEmpty() || host.matches(playlist.name, keyword)
                    || host.matches(playlist.author, keyword)
                    || host.matches(PlatformApi.displayName(playlist.platform), keyword)) {
                hits.add(playlist);
            }
        }
        if (!keyword.isEmpty() && hits.isEmpty()) {
            updatePlViewToggleIcon();
            host.btnPlLoadMore.setVisibility(View.GONE);
            host.plPageContainer.removeAllViews();
            host.tvPlPageCount.setText(host.getString(R.string.music_playlist_search_none, keyword));
            return;
        }
        buildPlaylistListContent(hits);
    }

    void buildPlatformListContent(List<String> platforms) {
        if (host.plPageContainer == null) return;
        host.plPageContainer.removeAllViews();
        host.btnPlLoadMore.setVisibility(View.GONE);
        host.tvPlPageTitle.setText(R.string.music_section_playlist);
        host.etPlSearch.setHint(R.string.music_platform_search_hint);
        updatePlViewToggleIcon();
        if (platforms == null || platforms.isEmpty()) {
            String kw = host.etPlSearch.getText() == null ? "" : host.etPlSearch.getText().toString().trim();
            host.tvPlPageCount.setText(kw.isEmpty() ? "" : host.getString(R.string.music_platform_search_none, kw));
            return;
        }
        host.tvPlPageCount.setText(host.getString(R.string.music_platform_count_hint, platforms.size()));
        if (isPlPlatformGrid()) {
            LinearLayout row = null;
            for (int i = 0; i < platforms.size(); i++) {
                boolean leftColumn = i % 2 == 0;
                if (leftColumn) {
                    row = new LinearLayout(host);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    rowLp.bottomMargin = host.dp(12);
                    row.setLayoutParams(rowLp);
                    host.plPageContainer.addView(row);
                }
                View card = buildPlatformCard(platforms.get(i), true);
                card.setLayoutParams(gridCellParams(leftColumn));
                row.addView(card);
                if (leftColumn && i == platforms.size() - 1) {
                    row.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1f));
                }
            }
        } else {
            for (String platform : platforms) {
                View row = buildPlatformCard(platform, false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = host.dp(10);
                row.setLayoutParams(lp);
                host.plPageContainer.addView(row);
            }
        }
    }

    View buildPlatformCard(final String platform, boolean grid) {
        View card = host.getLayoutInflater().inflate(
                grid ? R.layout.item_music_platform_grid : R.layout.item_music_platform_row,
                host.plPageContainer, false);
        card.setBackground(grid ? GlassSurface.card(host) : GlassSurface.listRow(host, false));
        com.github.tvbox.osc.util.MotionCompat.attachPressScale(card);
        ((ImageView) card.findViewById(R.id.ivPfIcon))
                .setImageResource(host.platformIconRes(platform));
        ((TextView) card.findViewById(R.id.tvPfName)).setText(PlatformApi.displayName(platform));
        ((TextView) card.findViewById(R.id.tvPfSub)).setText(PlatformApi.displayNameEn(platform));
        card.setContentDescription(PlatformApi.displayName(platform));
        card.setOnClickListener(v -> enterPlPlatform(platform));
        return card;
    }

    void enterPlPlatform(String platform) {
        if (platform == null || TextUtils.isEmpty(platform)) return;
        host.plSelectedPlatform = platform;
        ++host.plPageLoadToken;
        host.plLoadingMore = false;
        host.plPlatformPlaylists.clear();

        List<MusicPlaylist> cached = host.plListCache.get(platform);
        Integer cachedPage = host.plPageCache.get(platform);
        Boolean cachedMore = host.plHasMoreCache.get(platform);
        host.plPageNum = cachedPage == null ? 0 : cachedPage;
        host.plHasMore = cachedMore == null || cachedMore;
        if (cached != null && !cached.isEmpty()) {
            host.plPlatformPlaylists.addAll(cached);
        } else {
            host.plPageNum = 0;
            host.plHasMore = true;
        }

        host.plLastRenderKey = null;
        if (host.plSearchOpen) closePlaylistSearch();
        else host.etPlSearch.setText("");
        host.etPlSearch.clearFocus();
        applyPlaylistFilter();
        scrollPlPageToTop();
        if (host.plPlatformPlaylists.isEmpty()) {
            loadPlatformPlaylists(false);
        } else {
            updatePlLoadMoreButton();
        }
    }

    void exitPlPlatform() {
        host.plSelectedPlatform = null;
        ++host.plPageLoadToken;
        host.plLoadingMore = false;
        host.plPlatformPlaylists.clear();
        host.plLastRenderKey = null;
        if (host.plSearchOpen) closePlaylistSearch();
        else host.etPlSearch.setText("");
        host.etPlSearch.clearFocus();
        applyPlaylistFilter();
        scrollPlPageToTop();
    }

    void scrollPlPageToTop() {
        if (host.plPageScroll != null) host.plPageScroll.scrollTo(0, 0);
    }

    void loadPlatformPlaylists(boolean append) {
        final String platform = host.plSelectedPlatform;
        if (platform == null || host.plPageContainer == null) return;
        if (append && (host.plLoadingMore || !host.plHasMore)) return;
        final int page = append ? host.plPageNum + 1 : 1;
        final int token = append ? host.plPageLoadToken : ++host.plPageLoadToken;
        host.plLoadingMore = true;
        updatePlLoadMoreButton();
        if (!append && host.plPlatformPlaylists.isEmpty()) {
            host.plLastRenderKey = null;
            applyPlaylistFilter();
        }
        PlatformApi.playlists(platform, page, AudioPlayerActivity.PL_PAGE_SIZE, new PlatformApi.PlaylistCallback() {
            @Override
            public void onResult(List<MusicPlaylist> playlists) {
                if (host.isFinishing() || token != host.plPageLoadToken
                        || !platform.equals(host.plSelectedPlatform)) return;
                host.plLoadingMore = false;
                if (!append) host.plPlatformPlaylists.clear();
                if (playlists != null) {
                    for (MusicPlaylist item : playlists) {
                        if (item == null || host.containsPlaylist(host.plPlatformPlaylists, item.id)) continue;
                        host.plPlatformPlaylists.add(item);
                    }
                }
                host.plPageNum = page;
                host.plHasMore = playlists != null && !playlists.isEmpty() && page < 30;
                host.plListCache.put(platform, new ArrayList<>(host.plPlatformPlaylists));
                host.plPageCache.put(platform, host.plPageNum);
                host.plHasMoreCache.put(platform, host.plHasMore);
                host.plLastRenderKey = null;
                applyPlaylistFilter();
            }

            @Override
            public void onError(String message) {
                if (host.isFinishing() || token != host.plPageLoadToken
                        || !platform.equals(host.plSelectedPlatform)) return;
                host.plLoadingMore = false;
                if (!append && host.plPlatformPlaylists.isEmpty()) {
                    host.plLastRenderKey = null;
                    applyPlaylistFilter();
                }
                updatePlLoadMoreButton();
                host.toast(host.getString(R.string.music_list_failed,
                        TextUtils.isEmpty(message) ? "请求失败" : message));
            }
        });
    }

    void updatePlLoadMoreButton() {
        if (host.btnPlLoadMore == null) return;
        String keyword = host.etPlSearch == null || host.etPlSearch.getText() == null
                ? "" : host.etPlSearch.getText().toString().trim();
        boolean show = host.plSelectedPlatform != null && host.plHasMore && keyword.isEmpty()
                && !host.plPlatformPlaylists.isEmpty();
        host.btnPlLoadMore.setVisibility(show ? View.VISIBLE : View.GONE);
        host.btnPlLoadMore.setEnabled(!host.plLoadingMore);
        host.btnPlLoadMore.setText(host.plLoadingMore ? R.string.music_loading : R.string.music_load_more);
        host.btnPlLoadMore.setAlpha(host.plLoadingMore ? 0.65f : 1f);
    }

    void buildPlaylistListContent(List<MusicPlaylist> items) {
        host.plPageContainer.removeAllViews();
        host.tvPlPageTitle.setText(PlatformApi.displayName(host.plSelectedPlatform));
        host.etPlSearch.setHint(R.string.music_playlist_search_hint);
        updatePlViewToggleIcon();
        if (items == null || items.isEmpty()) {
            host.tvPlPageCount.setText("");
            if (host.plLoadingMore) {
                host.tvPlPageCount.setText(host.getString(R.string.music_playlist_all_loading));
            } else {
                host.plPageContainer.addView(host.searchController.buildEmptyHint(host.getString(R.string.music_playlist_all_empty)));
            }
            updatePlLoadMoreButton();
            return;
        }
        host.tvPlPageCount.setText(host.getString(R.string.music_platform_pl_count, items.size()));
        if (isPlSongGrid()) {
            LinearLayout row = null;
            for (int i = 0; i < items.size(); i++) {
                boolean leftColumn = i % 2 == 0;
                if (leftColumn) {
                    row = new LinearLayout(host);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    rowLp.bottomMargin = host.dp(10);
                    row.setLayoutParams(rowLp);
                    host.plPageContainer.addView(row);
                }
                View card = buildPlaylistGridCard(items.get(i));
                card.setLayoutParams(gridCellParams(leftColumn));
                row.addView(card);
                if (leftColumn && i == items.size() - 1) {
                    row.addView(new View(host), new LinearLayout.LayoutParams(0, 1, 1f));
                }
            }
        } else {
            for (MusicPlaylist playlist : items) {
                View row = buildPlaylistRowCard(playlist);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = host.dp(8);
                row.setLayoutParams(lp);
                host.plPageContainer.addView(row);
            }
        }
        updatePlLoadMoreButton();
    }

    LinearLayout.LayoutParams gridCellParams(boolean leftColumn) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginEnd(leftColumn ? host.dp(10) : 0);
        return lp;
    }

    View buildPlaylistGridCard(final MusicPlaylist playlist) {
        View card = host.getLayoutInflater().inflate(R.layout.item_music_playlist_grid,
                host.plPageContainer, false);
        card.setBackground(GlassSurface.card(host));
        card.setPadding(host.dp(10), host.dp(10), host.dp(10), host.dp(10));
        MusicCoverView cover = card.findViewById(R.id.ivPlCardCover);
        cover.setLabel(playlist.name);
        cover.setCornerRadiusDp(12);
        if (!TextUtils.isEmpty(playlist.cover)) cover.setCoverUrl(playlist.cover);
        ((TextView) card.findViewById(R.id.tvPlCardName)).setText(playlist.name);

        String meta = playlist.total > 0
                ? host.getString(R.string.music_playlist_track_count, playlist.total)
                : (TextUtils.isEmpty(playlist.author) ? "" : playlist.author);
        ((TextView) card.findViewById(R.id.tvPlCardMeta)).setText(meta);
        card.setOnClickListener(v -> openPlatformCollection(playlist));
        return card;
    }

    View buildPlaylistRowCard(final MusicPlaylist playlist) {
        View row = host.getLayoutInflater().inflate(R.layout.item_music_playlist_row,
                host.plPageContainer, false);
        row.setBackground(GlassSurface.listRow(host, false));
        MusicCoverView cover = row.findViewById(R.id.ivPlaylistCover);
        cover.setLabel(playlist.name);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(playlist.cover)) cover.setCoverUrl(playlist.cover);
        ((TextView) row.findViewById(R.id.tvPlaylistName)).setText(playlist.name);
        String meta = playlist.total > 0
                ? host.getString(R.string.music_playlist_track_count, playlist.total)
                : "";
        if (!TextUtils.isEmpty(playlist.author)) {
            meta = meta.isEmpty() ? playlist.author : meta + " · " + playlist.author;
        }
        ((TextView) row.findViewById(R.id.tvPlaylistCount)).setText(meta);
        row.setOnClickListener(v -> openPlatformCollection(playlist));
        return row;
    }

    /** 歌单本身无封面时，用第一个有封面歌曲的封面补大封面并回填本地空封面记录 */
    void ensureCollectionCoverFromTracks() {
        if (!TextUtils.isEmpty(host.collectionCover)) return;
        String firstCover = host.firstCoveredTrackCover(host.collectionTracks);
        if (TextUtils.isEmpty(firstCover)) return;
        host.collectionCover = firstCover;
        if (host.collectionPlaylist != null) {
            host.collectionPlaylist = new MusicPlaylist(host.collectionPlaylist.platform, host.collectionPlaylist.id,
                    host.collectionPlaylist.name, firstCover, host.collectionPlaylist.author,
                    host.collectionPlaylist.total, host.collectionPlaylist.playCount);
            backfillStoredPlaylistCover(AudioPlayerActivity.PREF_COLLECT_PLAYLISTS, host.collectionPlaylist);
            backfillStoredPlaylistCover(AudioPlayerActivity.PREF_RECENT_PLAYLISTS, host.collectionPlaylist);
        }
    }

    void backfillStoredPlaylistCover(String prefName, MusicPlaylist playlist) {
        List<MusicPlaylist> list = loadStoredPlaylists(prefName);
        boolean changed = false;
        for (int i = 0; i < list.size(); i++) {
            MusicPlaylist item = list.get(i);
            if (samePlaylist(item, playlist) && TextUtils.isEmpty(item.cover)) {
                list.set(i, playlist);
                changed = true;
            }
        }
        if (changed) saveStoredPlaylists(prefName, list);
    }

    void openPlatformCollection(MusicPlaylist playlist) {
        if (playlist == null) return;
        host.collectionOrigin = AudioPlayerActivity.COLLECTION_PLAYLIST;
        host.collectionReturnPage = host.currentPage;
        host.collectionTitle = playlist.name;
        host.collectionSubtitle = PlatformApi.displayName(playlist.platform);
        host.collectionCover = playlist.cover;
        host.collectionAuthor = TextUtils.isEmpty(playlist.author) ? "" : playlist.author;
        host.collectionPlaylist = playlist;
        host.collectionTracks.clear();
        host.collectionLoading = true;
        final int token = ++host.collectionLoadToken;
        host.showPage(AudioPlayerActivity.PAGE_COLLECTION_DETAIL, true);
        buildCollectionDetailPage();
        PlatformApi.playlistSongs(playlist, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                if (token != host.collectionLoadToken || host.isFinishing()) return;
                host.collectionLoading = false;
                host.collectionTracks.clear();
                if (songs != null) host.collectionTracks.addAll(songs);
                sortCollectionTracks();
                ensureCollectionCoverFromTracks();
                buildCollectionDetailPage();
            }

            @Override
            public void onError(String message) {
                if (token != host.collectionLoadToken || host.isFinishing()) return;
                host.collectionLoading = false;
                buildCollectionDetailPage();
                host.toast(host.getString(R.string.music_list_failed,
                        TextUtils.isEmpty(message) ? "请求失败" : message));
            }
        });
    }

    void buildCollectionDetailPage() {
        host.tvColTitle.setText(host.collectionTitle);
        String count = host.getString(R.string.music_playlist_track_count, host.collectionTracks.size());
        host.tvColCountLine.setText(TextUtils.isEmpty(host.collectionAuthor)
                ? count : count + " · by " + host.collectionAuthor);
        host.tvColSubtitle.setText(TextUtils.isEmpty(host.collectionSubtitle) ? "" : host.collectionSubtitle);
        refreshCollectionFavoriteIcon();
        ImageView action = host.findViewById(R.id.btnColMenu);
        if (action != null) {
            if (host.collectionOrigin == AudioPlayerActivity.COLLECTION_PLAYLIST && host.collectionPlaylist != null) {
                // 远程歌单：右上角是刷新键，重新拉一遍歌单歌曲
                action.setVisibility(View.VISIBLE);
                action.setImageResource(R.drawable.ic_music_refresh);
                action.setContentDescription(host.getString(R.string.music_refresh_playlist));
            } else {
                // 首页轮播图汇总歌单：不提供右上角菜单
                action.setVisibility(View.GONE);
            }
        }
        host.ivColBigCover.setLabel(host.collectionTitle);
        host.ivColBigCover.setCornerRadiusDp(20);
        if (TextUtils.isEmpty(host.collectionCover)) host.ivColBigCover.setCover(null);
        else host.ivColBigCover.setCoverUrl(host.collectionCover);

        host.colTrackList.removeAllViews();
        if (host.collectionTracks.isEmpty()) {
            host.colTrackList.addView(host.searchController.buildEmptyHint(host.getString(host.collectionLoading
                    ? R.string.music_loading : R.string.music_playlist_empty)));
            return;
        }
        for (int i = 0; i < host.collectionTracks.size(); i++) {
            host.colTrackList.addView(inflateCollectionRow(host.colTrackList, host.collectionTracks.get(i),
                    i, host.collectionTracks, AudioPlayerActivity.PAGE_COLLECTION_DETAIL));
        }
    }

    /**
     * 「我的」页统计入口的斜堆叠封面：取列表里前 3 首有封面的歌铺满 Front/Mid/Back，
     * 不足 3 首时用不同 label 的默认插画补齐，避免三张重复或空白，且正方形不拉伸变形。
     */
    void bindMineStatStack(MusicCoverView[] stack, List<MusicTrack> tracks, String fallback) {
        if (stack == null) return;
        List<String> covers = new ArrayList<>();
        if (tracks != null) {
            for (MusicTrack t : tracks) {
                if (covers.size() >= stack.length) break;
                if (t != null && !TextUtils.isEmpty(t.cover)) covers.add(t.cover);
            }
        }
        for (int i = 0; i < stack.length; i++) {
            MusicCoverView v = stack[i];
            if (v == null) continue;
            v.setCornerRadiusDp(10);
            if (i < covers.size()) {
                v.setLabel(fallback + "#" + i);
                v.setCoverUrl(covers.get(i));
            } else {
                v.setCoverUrl(null);
                v.setLabel(fallback + "#" + i);
            }
        }
    }

    List<MusicTrack> loadStored(String prefName) {
        List<MusicTrack> result = new ArrayList<>();
        try {
            String raw = host.getSharedPreferences(prefName, host.MODE_PRIVATE).getString(AudioPlayerActivity.KEY_TRACKS, "");
            if (TextUtils.isEmpty(raw)) return result;
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                result.add(host.trackFromJson(item));
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    void saveStored(String prefName, List<MusicTrack> tracks) {
        try {
            JSONArray array = new JSONArray();
            for (MusicTrack track : tracks) array.put(host.trackToJson(track));
            host.getSharedPreferences(prefName, host.MODE_PRIVATE)
                    .edit().putString(AudioPlayerActivity.KEY_TRACKS, array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    List<CustomPlaylist> loadCustomPlaylists() {
        List<CustomPlaylist> result = new ArrayList<>();
        try {
            String raw = host.getSharedPreferences(AudioPlayerActivity.PREF_CUSTOM_PLAYLISTS, host.MODE_PRIVATE)
                    .getString(AudioPlayerActivity.KEY_TRACKS, "");
            if (TextUtils.isEmpty(raw)) return result;
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                CustomPlaylist playlist = new CustomPlaylist();
                playlist.id = item.optString("id");
                playlist.name = item.optString("name");
                playlist.cover = item.optString("cover");
                JSONArray songs = item.optJSONArray("tracks");
                if (songs != null) {
                    for (int j = 0; j < songs.length(); j++) {
                        MusicTrack track = host.trackFromJson(songs.optJSONObject(j));
                        if (track != null) playlist.tracks.add(track);
                    }
                }
                result.add(playlist);
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    void saveCustomPlaylists(List<CustomPlaylist> playlists) {
        try {
            JSONArray array = new JSONArray();
            for (CustomPlaylist playlist : playlists) {
                JSONObject item = new JSONObject();
                item.put("id", playlist.id);
                item.put("name", playlist.name);
                item.put("cover", playlist.cover == null ? "" : playlist.cover);
                JSONArray songs = new JSONArray();
                for (MusicTrack track : playlist.tracks) songs.put(host.trackToJson(track));
                item.put("tracks", songs);
                array.put(item);
            }
            host.getSharedPreferences(AudioPlayerActivity.PREF_CUSTOM_PLAYLISTS, host.MODE_PRIVATE)
                    .edit().putString(AudioPlayerActivity.KEY_TRACKS, array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** 平台歌单摘要的读写：收藏歌单和最近播放歌单共用 */
    List<MusicPlaylist> loadStoredPlaylists(String prefName) {
        List<MusicPlaylist> result = new ArrayList<>();
        try {
            String raw = host.getSharedPreferences(prefName, host.MODE_PRIVATE).getString(AudioPlayerActivity.KEY_TRACKS, "");
            if (TextUtils.isEmpty(raw)) return result;
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                result.add(new MusicPlaylist(
                        item.optString("platform"), item.optString("id"),
                        item.optString("name"), item.optString("cover"),
                        item.optString("author"), item.optInt("total"),
                        item.optLong("playCount")));
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    void saveStoredPlaylists(String prefName, List<MusicPlaylist> playlists) {
        try {
            JSONArray array = new JSONArray();
            for (MusicPlaylist playlist : playlists) {
                JSONObject item = new JSONObject();
                item.put("platform", playlist.platform);
                item.put("id", playlist.id);
                item.put("name", playlist.name);
                item.put("cover", playlist.cover == null ? "" : playlist.cover);
                item.put("author", playlist.author == null ? "" : playlist.author);
                item.put("total", playlist.total);
                item.put("playCount", playlist.playCount);
                array.put(item);
            }
            host.getSharedPreferences(prefName, host.MODE_PRIVATE)
                    .edit().putString(AudioPlayerActivity.KEY_TRACKS, array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    boolean samePlaylist(MusicPlaylist a, MusicPlaylist b) {
        return a != null && b != null
                && TextUtils.equals(a.platform, b.platform)
                && TextUtils.equals(a.id, b.id);
    }

    boolean isCollectedPlaylist(MusicPlaylist playlist) {
        for (MusicPlaylist item : loadStoredPlaylists(AudioPlayerActivity.PREF_COLLECT_PLAYLISTS)) {
            if (samePlaylist(item, playlist)) return true;
        }
        return false;
    }

    void toggleCollectedPlaylist(MusicPlaylist playlist) {
        if (playlist == null) return;
        List<MusicPlaylist> list = loadStoredPlaylists(AudioPlayerActivity.PREF_COLLECT_PLAYLISTS);
        MusicPlaylist found = null;
        for (MusicPlaylist item : list) {
            if (samePlaylist(item, playlist)) {
                found = item;
                break;
            }
        }
        boolean added = found == null;
        if (added) list.add(0, playlist);
        else list.remove(found);
        saveStoredPlaylists(AudioPlayerActivity.PREF_COLLECT_PLAYLISTS, list);
        buildMinePage();
        refreshCollectionFavoriteIcon();
        host.toast(host.getString(added ? R.string.music_collect_playlist_added
                : R.string.music_collect_playlist_removed));
    }

    void addRecentPlaylist(MusicPlaylist playlist) {
        if (playlist == null) return;
        List<MusicPlaylist> list = loadStoredPlaylists(AudioPlayerActivity.PREF_RECENT_PLAYLISTS);
        for (Iterator<MusicPlaylist> it = list.iterator(); it.hasNext(); ) {
            if (samePlaylist(it.next(), playlist)) it.remove();
        }
        list.add(0, playlist);
        if (list.size() > 50) list = new ArrayList<>(list.subList(0, 50));
        saveStoredPlaylists(AudioPlayerActivity.PREF_RECENT_PLAYLISTS, list);
        if (host.currentPage == AudioPlayerActivity.PAGE_RECENT) buildRecentPage();
    }

    /** Mine 收藏歌单 / 最近播放歌单共用的行 */
    View buildStoredPlaylistRow(LinearLayout parent, final MusicPlaylist playlist) {
        View row = host.getLayoutInflater().inflate(R.layout.item_music_playlist_row, parent, false);
        // 与 Mine 的「发现更多歌单」行保持同一左右边距
        row.setPadding(0, row.getPaddingTop(), 0, row.getPaddingBottom());
        View arrow = row.findViewById(R.id.ivPlaylistArrow);
        if (arrow != null) {
            LinearLayout.LayoutParams arrowLp = (LinearLayout.LayoutParams) arrow.getLayoutParams();
            arrowLp.setMarginEnd(0);
            arrowLp.rightMargin = 0;
            arrow.setLayoutParams(arrowLp);
        }
        MusicCoverView cover = row.findViewById(R.id.ivPlaylistCover);
        cover.setLabel(playlist.name);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(playlist.cover)) cover.setCoverUrl(playlist.cover);
        ((TextView) row.findViewById(R.id.tvPlaylistName)).setText(playlist.name);
        String platform = PlatformApi.displayName(playlist.platform);
        String meta = playlist.total > 0
                ? host.getString(R.string.music_playlist_track_count, playlist.total) : "";
        if (!TextUtils.isEmpty(platform) && !TextUtils.isEmpty(meta)) meta = platform + " · " + meta;
        else if (!TextUtils.isEmpty(platform)) meta = platform;
        ((TextView) row.findViewById(R.id.tvPlaylistCount)).setText(meta);
        row.setOnClickListener(v -> openPlatformCollection(playlist));
        return row;
    }

    void refreshCollectionFavoriteIcon() {
        ImageView btn = host.findViewById(R.id.btnColFavorite);
        if (btn == null) return;
        boolean usable = host.collectionOrigin == AudioPlayerActivity.COLLECTION_PLAYLIST && host.collectionPlaylist != null;
        btn.setVisibility(usable ? View.VISIBLE : View.GONE);
        if (usable) host.lyricController.applyFavoriteIcon(btn, isCollectedPlaylist(host.collectionPlaylist));
    }

    /**
     * 记住整条播放列表 + 当前是第几首 + 进度 + 播放模式。
     * 队列最多存 300 首（正常用不到，防止有人一次播几千首把 SP 撑爆）。
     */
    void saveLastPlay() {
        saveLastPlay(host.player == null ? 0 : Math.max(0, host.player.getCurrentPosition()));
    }

    /**
     * @param position 要记下的进度；切歌时传 0，免得把上一首的进度记到新歌上
     */
    void saveLastPlay(long position) {
        MusicTrack track = host.currentTrack();
        if (track == null) return;
        try {
            JSONArray array = new JSONArray();
            int limit = Math.min(host.queue.size(), 300);
            for (int i = 0; i < limit; i++) array.put(host.trackToJson(host.queue.get(i)));
            host.getSharedPreferences(AudioPlayerActivity.PREF_LAST_PLAY, host.MODE_PRIVATE).edit()
                    .putString(AudioPlayerActivity.KEY_TRACKS, array.toString())
                    .putInt("index", host.currentIndex)
                    .putInt("mode", host.playMode)
                    .putLong("position", position)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    /** 只写进度：每 10 秒一次，不必每次都把整条队列序列化一遍 */
    void savePosition() {
        if (host.currentTrack() == null) return;
        try {
            host.getSharedPreferences(AudioPlayerActivity.PREF_LAST_PLAY, host.MODE_PRIVATE).edit()
                    .putLong("position", host.player == null ? 0 : Math.max(0, host.player.getCurrentPosition()))
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    void restoreLastPlay() {
        try {
            SharedPreferences pref = host.getSharedPreferences(AudioPlayerActivity.PREF_LAST_PLAY, host.MODE_PRIVATE);
            List<MusicTrack> restored = new ArrayList<>();
            String raw = pref.getString(AudioPlayerActivity.KEY_TRACKS, "");
            if (!TextUtils.isEmpty(raw)) {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    MusicTrack item = host.trackFromJson(array.optJSONObject(i));
                    if (item != null) restored.add(item);
                }
            }
            // 老版本只存了一首，字段是 current：读得到就退化成单曲队列
            if (restored.isEmpty()) {
                String single = pref.getString("current", "");
                MusicTrack item = TextUtils.isEmpty(single) ? null : host.trackFromJson(new JSONObject(single));
                if (item != null) restored.add(item);
            }
            if (restored.isEmpty()) return;
            int index = pref.getInt("index", 0);
            if (index < 0 || index >= restored.size()) index = 0;
            host.playMode = pref.getInt("mode", AudioPlayerActivity.MODE_SEQUENCE) == AudioPlayerActivity.MODE_SINGLE
                    ? AudioPlayerActivity.MODE_SINGLE : AudioPlayerActivity.MODE_SEQUENCE;
            long savedPosition = pref.getLong("position", 0);
            host.pendingSeekMs = savedPosition;
            host.queue.clear();
            host.queue.addAll(restored);
            host.panelAdapter.notifyDataSetChanged();
            host.updateModeLabel();
            // 「启动后自动播歌」开着就接着播，关着只把队列和进度摆好
            host.playAt(index, host.getSetting("auto_play", true));
            // playAt 会把进度归零（切歌语义），这里把上次的进度写回去，
            // 免得刚进来就退出时进度丢了
            if (savedPosition > 0) saveLastPlay(savedPosition);
        } catch (Throwable ignored) {
        }
    }

    void toggleFavorite(MusicTrack track) {
        if (track == null) return;
        List<MusicTrack> favorites = loadStored(AudioPlayerActivity.PREF_FAV);
        MusicTrack found = null;
        for (MusicTrack favorite : favorites) {
            if (host.sameTrack(favorite, track)) {
                found = favorite;
                break;
            }
        }
        boolean added = found == null;
        if (added) favorites.add(0, track);
        else favorites.remove(found);
        saveStored(AudioPlayerActivity.PREF_FAV, favorites);
        buildMinePage();
        // 只刷新收藏图标：bindTrack 是切歌语义，里面会把进度条清 0，
        // 但播放器位置并未改变，轮询随后会把进度写回，造成进度条闪回。
        host.lyricController.applyFavoriteIcon(host.ivFavIcon, host.isFavorite(track));
        host.lyricController.refreshLyricFavIcon();
        host.toast(host.getString(added ? R.string.mine_fav_added : R.string.mine_fav_removed));
    }

    /** 每首歌加入队首就记一次最近播放，最多留 50 条 */
    void addRecent(MusicTrack track) {
        if (track == null) return;
        List<MusicTrack> recent = loadStored(AudioPlayerActivity.PREF_RECENT);
        Iterator<MusicTrack> iterator = recent.iterator();
        while (iterator.hasNext()) {
            if (host.sameTrack(iterator.next(), track)) iterator.remove();
        }
        recent.add(0, track);
        if (recent.size() > 50) recent = new ArrayList<>(recent.subList(0, 50));
        saveStored(AudioPlayerActivity.PREF_RECENT, recent);
        buildMinePage();
    }

    void initCollectionPages() {
        host.findViewById(R.id.btnFavBack).setOnClickListener(v -> host.showPage(AudioPlayerActivity.PAGE_MINE, true));
        host.findViewById(R.id.btnFavMenu).setOnClickListener(v -> showFavoriteMenuSheet());
        host.findViewById(R.id.btnFavPlay).setOnClickListener(v ->
                host.playCollection(favoriteTracks(), 0));
        host.findViewById(R.id.btnFavShare).setOnClickListener(v -> {
            List<MusicTrack> tracks = favoriteTracks();
            host.qrTransferController.share(new MusicQrTransferController.ShareSpec(
                    host.getString(R.string.music_fav_title), "",
                    host.getString(R.string.music_qr_source_fav),
                    host.firstCoveredTrackCover(tracks), tracks, null));
        });
        host.findViewById(R.id.btnFavSearch).setOnClickListener(v ->
                host.searchController.openSearchPage(AudioPlayerActivity.SEARCH_SCOPE_FAVORITE, "", ""));
        host.findViewById(R.id.btnFavBatch).setOnClickListener(v ->
                openBatchPage(AudioPlayerActivity.PAGE_FAVORITE, favoriteTracks(),
                        host.getString(R.string.music_fav_title), ""));

        host.findViewById(R.id.btnRecentBack).setOnClickListener(v -> host.showPage(AudioPlayerActivity.PAGE_MINE, true));
        host.findViewById(R.id.btnRecentPlayAll).setOnClickListener(v -> {
            if (host.recentTab == 1) {
                List<MusicPlaylist> playlists = loadStoredPlaylists(AudioPlayerActivity.PREF_RECENT_PLAYLISTS);
                if (!playlists.isEmpty()) openPlatformCollection(playlists.get(0));
                return;
            }
            host.playCollection(loadStored(AudioPlayerActivity.PREF_RECENT), 0);
        });
        host.findViewById(R.id.btnRecentBatch).setOnClickListener(v -> {
            if (host.recentTab != 0) {
                host.toast(host.getString(R.string.mine_toast_soon));
                return;
            }
            openBatchPage(AudioPlayerActivity.PAGE_RECENT, loadStored(AudioPlayerActivity.PREF_RECENT),
                    host.getString(R.string.mine_recent_title), "");
        });
        host.findViewById(R.id.btnRecentSort).setOnClickListener(v -> {
            host.toast(host.getString(R.string.mine_sort));
            buildRecentPage();
        });
        host.findViewById(R.id.tvRecentTabSong).setOnClickListener(v -> { host.recentTab = 0; buildRecentPage(); });
        host.findViewById(R.id.tvRecentTabPlaylist).setOnClickListener(v -> { host.recentTab = 1; buildRecentPage(); });
        host.findViewById(R.id.tvRecentTabAlbum).setOnClickListener(v -> { host.recentTab = 2; buildRecentPage(); });

        host.findViewById(R.id.btnLocalBack).setOnClickListener(v -> host.showPage(AudioPlayerActivity.PAGE_MINE, true));
        host.findViewById(R.id.btnLocalPlayAll).setOnClickListener(v -> host.playCollection(host.allTracks, 0));
        host.findViewById(R.id.btnLocalSort).setOnClickListener(v -> {
            host.toast(host.getString(R.string.mine_sort));
            buildLocalPage();
        });
        host.findViewById(R.id.btnLocalRefresh).setOnClickListener(v -> {
            buildLocalPage();
            host.toast(host.getString(R.string.audio_reload));
        });
        host.findViewById(R.id.tvLocalTabLocal).setOnClickListener(v -> { host.localTab = 0; buildLocalPage(); });
        host.findViewById(R.id.tvLocalTabDownload).setOnClickListener(v -> { host.localTab = 1; buildLocalPage(); });

        host.findViewById(R.id.btnAddRecentBack).setOnClickListener(v -> host.showPage(AudioPlayerActivity.PAGE_FAVORITE, true));
        host.findViewById(R.id.btnAddRecentDone).setOnClickListener(v -> finishAddFromRecent());
        host.etAddRecentFilter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { buildAddFromRecentPage(); }
        });

        host.findViewById(R.id.btnBatchSelectAll).setOnClickListener(v -> toggleSelectAllBatch());
        host.findViewById(R.id.btnBatchClose).setOnClickListener(v -> closeBatchPage());
        host.findViewById(R.id.btnBatchDelete).setOnClickListener(v -> deleteSelectedBatch());
        host.findViewById(R.id.btnBatchDownload).setOnClickListener(v ->
                host.toast(host.getString(R.string.mine_toast_soon)));
        host.findViewById(R.id.btnBatchAddTo).setOnClickListener(v ->
                showAddToPlaylistSheet(new ArrayList<>(host.batchSelected), host.batchOrigin, host.batchPlaylistId));
    }

    void openFavoritePage() {
        host.showPage(AudioPlayerActivity.PAGE_FAVORITE, true);
        buildFavoritePage();
    }

    void openRecentPage() {
        host.showPage(AudioPlayerActivity.PAGE_RECENT, true);
        buildRecentPage();
    }

    void openLocalPage() {
        host.showPage(AudioPlayerActivity.PAGE_LOCAL, true);
        buildLocalPage();
    }

    /** 收藏列表：可选按歌曲名排序 */
    List<MusicTrack> favoriteTracks() {
        List<MusicTrack> list = loadStored(AudioPlayerActivity.PREF_FAV);
        if (host.getSharedPreferences(AudioPlayerActivity.PREF_FAV_SORT, host.MODE_PRIVATE).getInt("sort", 0) == 1) {
            Collections.sort(list, (a, b) -> a.title.compareTo(b.title));
        }
        return list;
    }

    void buildFavoritePage() {
        List<MusicTrack> all = favoriteTracks();

        host.ivFavBigCover.setLabel(all.isEmpty() ? "♥" : all.get(0).title);
        host.ivFavBigCover.setCornerRadiusDp(20);
        if (!all.isEmpty() && !TextUtils.isEmpty(all.get(0).cover)) {
            host.ivFavBigCover.setCoverUrl(all.get(0).cover);
        } else {
            host.ivFavBigCover.setCover(null);
        }
        host.tvFavCountLine.setText(host.getString(R.string.music_fav_count_line, all.size()));
        host.qrTransferController.hydratePlaceholdersIfNeeded(all, "", true);

        host.favTrackList.removeAllViews();
        for (int i = 0; i < all.size(); i++) {
            host.favTrackList.addView(inflateCollectionRow(host.favTrackList, all.get(i),
                    i, all, AudioPlayerActivity.PAGE_FAVORITE));
        }
    }

    void setRecentTabStyle(int id, boolean active) {
        TextView tab = host.findViewById(id);
        if (tab == null) return;
        tab.setTextColor(ThemeUtil.resolveColor(host,
                active ? R.color.ui_accent : R.color.ui_text_tertiary));
    }

    void buildRecentPage() {
        List<MusicTrack> list = loadStored(AudioPlayerActivity.PREF_RECENT);
        List<MusicPlaylist> playlists = loadStoredPlaylists(AudioPlayerActivity.PREF_RECENT_PLAYLISTS);
        setRecentTabStyle(R.id.tvRecentTabSong, host.recentTab == 0);
        setRecentTabStyle(R.id.tvRecentTabPlaylist, host.recentTab == 1);
        setRecentTabStyle(R.id.tvRecentTabAlbum, host.recentTab == 2);

        boolean showList;
        if (host.recentTab == 0) {
            showList = !list.isEmpty();
            host.tvRecentPlayAll.setText(host.getString(R.string.music_play_all_count, list.size()));
        } else if (host.recentTab == 1) {
            showList = !playlists.isEmpty();
            host.tvRecentPlayAll.setText(host.getString(R.string.music_play_all_count, playlists.size()));
        } else {
            showList = false;
            host.tvRecentPlayAll.setText(host.getString(R.string.music_play_all_count, 0));
        }
        host.tvRecentEmpty.setVisibility(showList ? View.GONE : View.VISIBLE);
        host.recentTrackList.setVisibility(showList ? View.VISIBLE : View.GONE);
        host.recentTrackList.removeAllViews();
        if (!showList) return;
        if (host.recentTab == 0) {
            for (int i = 0; i < list.size(); i++) {
                host.recentTrackList.addView(inflateCollectionRow(host.recentTrackList, list.get(i),
                        i, list, AudioPlayerActivity.PAGE_RECENT));
            }
        } else {
            for (MusicPlaylist playlist : playlists) {
                host.recentTrackList.addView(buildStoredPlaylistRow(host.recentTrackList, playlist));
            }
        }
    }

    void buildLocalPage() {
        List<MusicTrack> list = host.allTracks;
        boolean showList = host.localTab == 0 && !list.isEmpty();
        host.tvLocalEmpty.setVisibility(showList ? View.GONE : View.VISIBLE);
        host.localTrackList.setVisibility(showList ? View.VISIBLE : View.GONE);
        host.tvLocalPlayAll.setText(host.getString(R.string.music_play_all_count, list.size()));
        host.localTrackList.removeAllViews();
        if (!showList) return;
        for (int i = 0; i < list.size(); i++) {
            host.localTrackList.addView(inflateCollectionRow(host.localTrackList, list.get(i),
                    i, list, AudioPlayerActivity.PAGE_LOCAL));
        }
    }

    /** 喜欢 / 最近 / 本地 / 自建歌单共用的歌曲行 */
    View inflateCollectionRow(LinearLayout parent, final MusicTrack track,
    final int index, final List<MusicTrack> source, final int page) {
        return inflateCollectionRow(parent, track, index, source, page, "");
    }

    View inflateCollectionRow(LinearLayout parent, final MusicTrack track,
            final int index, final List<MusicTrack> source, final int page,
    final String playlistId) {
        View row = host.getLayoutInflater().inflate(R.layout.item_music_collection_track, parent, false);
        MusicCoverView cover = row.findViewById(R.id.ivCollectionCover);
        cover.setLabel(track.title);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(track.cover)) cover.setCoverUrl(track.cover);
        ((TextView) row.findViewById(R.id.tvCollectionTitle)).setText(track.title);
        ((TextView) row.findViewById(R.id.tvCollectionArtist)).setText(track.artist);
        row.findViewById(R.id.ivCollectionCheck).setVisibility(View.GONE);

        row.setOnClickListener(v -> {
            if (page == AudioPlayerActivity.PAGE_COLLECTION_DETAIL
                    && host.collectionOrigin == AudioPlayerActivity.COLLECTION_PLAYLIST
                    && host.collectionPlaylist != null) {
                addRecentPlaylist(host.collectionPlaylist);
            }
            host.playCollection(source, index);
        });
        row.findViewById(R.id.btnCollectionMore).setOnClickListener(v ->
                showTrackActionSheet(track, page, playlistId));
        return row;
    }

    void addToFavorites(MusicTrack track) {
        List<MusicTrack> favorites = loadStored(AudioPlayerActivity.PREF_FAV);
        for (MusicTrack favorite : favorites) {
            if (host.sameTrack(favorite, track)) return;
        }
        favorites.add(0, track);
        saveStored(AudioPlayerActivity.PREF_FAV, favorites);
        buildMinePage();
        host.toast(host.getString(R.string.mine_fav_added));
    }

    /** 喜欢的右上三点：底部抽屉，而不是系统弹窗 */
    void showFavoriteMenuSheet() {
        final Dialog dialog = host.showBottomSheet(R.layout.music_favorite_menu_sheet);
        final TextView sort = dialog.findViewById(R.id.btnFavMenuSort);
        final boolean byName = host.getSharedPreferences(AudioPlayerActivity.PREF_FAV_SORT, host.MODE_PRIVATE)
                .getInt("sort", 0) == 1;
        sort.setText(byName ? R.string.music_menu_sort_default : R.string.music_menu_sort_name);
        dialog.findViewById(R.id.favMenuScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnFavMenuAddRecent).setOnClickListener(v -> {
            dialog.dismiss();
            openAddFromRecentPage();
        });
        sort.setOnClickListener(v -> {
            host.getSharedPreferences(AudioPlayerActivity.PREF_FAV_SORT, host.MODE_PRIVATE).edit()
                    .putInt("sort", byName ? 0 : 1).apply();
            dialog.dismiss();
            buildFavoritePage();
        });
    }

    void openAddFromRecentPage() {
        openAddFromRecentPage(AudioPlayerActivity.PAGE_FAVORITE, "");
    }

    void openAddFromRecentPage(int origin, String playlistId) {
        host.addRecentOrigin = origin;
        host.addRecentPlaylistId = playlistId == null ? "" : playlistId;
        host.addRecentSelected.clear();
        host.etAddRecentFilter.setText("");
        host.showPage(AudioPlayerActivity.PAGE_ADD_FROM_RECENT, true);
        buildAddFromRecentPage();
    }

    void buildAddFromRecentPage() {
        if (host.addRecentTrackList == null) return;
        String filter = host.etAddRecentFilter.getText() == null
                ? "" : host.etAddRecentFilter.getText().toString().trim();
        String lower = filter.toLowerCase(Locale.ROOT);
        List<MusicTrack> all = loadStored(AudioPlayerActivity.PREF_RECENT);
        List<MusicTrack> visible = new ArrayList<>();
        for (MusicTrack track : all) {
            if (TextUtils.isEmpty(lower) || host.matches(track.title, lower)
                    || host.matches(track.artist, lower)) visible.add(track);
        }
        host.tvAddRecentEmpty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        host.addRecentTrackList.removeAllViews();
        for (MusicTrack track : visible) {
            View row = host.getLayoutInflater().inflate(R.layout.item_music_pick_row,
                    host.addRecentTrackList, false);
            MusicCoverView cover = row.findViewById(R.id.ivPickCover);
            cover.setLabel(track.title);
            cover.setCornerRadiusDp(10);
            if (!TextUtils.isEmpty(track.cover)) cover.setCoverUrl(track.cover);
            ((TextView) row.findViewById(R.id.tvPickTitle)).setText(track.title);
            ((TextView) row.findViewById(R.id.tvPickArtist)).setText(track.artist);
            final ImageView check = row.findViewById(R.id.ivPickCheck);
            check.setImageResource(isSelectedAddRecent(track)
                    ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
            row.setOnClickListener(v -> {
                if (isSelectedAddRecent(track)) removeSelectedAddRecent(track);
                else host.addRecentSelected.add(track);
                check.setImageResource(isSelectedAddRecent(track)
                        ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
            });
            host.addRecentTrackList.addView(row);
        }
    }

    boolean isSelectedAddRecent(MusicTrack track) {
        for (MusicTrack selected : host.addRecentSelected) {
            if (host.sameTrack(selected, track)) return true;
        }
        return false;
    }

    void removeSelectedAddRecent(MusicTrack track) {
        Iterator<MusicTrack> iterator = host.addRecentSelected.iterator();
        while (iterator.hasNext()) {
            if (host.sameTrack(iterator.next(), track)) iterator.remove();
        }
    }

    void finishAddFromRecent() {
        if (host.addRecentSelected.isEmpty()) {
            host.toast(host.getString(R.string.music_pick_song_first));
            return;
        }
        List<MusicTrack> picked = new ArrayList<>(host.addRecentSelected);
        if (host.addRecentOrigin == AudioPlayerActivity.PAGE_CUSTOM_PLAYLIST && !TextUtils.isEmpty(host.addRecentPlaylistId)) {
            addTracksToCustomPlaylist(host.addRecentPlaylistId, picked);
        } else {
            addTracksToFavorites(picked);
        }
        host.addRecentSelected.clear();
        host.showPage(host.addRecentOrigin, true);
        refreshCollectionPage(host.addRecentOrigin);
    }

    /** 批量管理改成独立页：来源可以是喜欢 / 最近 / 自建歌单 */
    void openBatchPage(int origin, List<MusicTrack> source, String title, String playlistId) {
        host.batchOrigin = origin;
        host.batchPlaylistId = playlistId == null ? "" : playlistId;
        host.batchSource = source == null ? new ArrayList<>() : new ArrayList<>(source);
        host.batchSelected.clear();
        host.tvBatchTitle.setText(title);
        host.showPage(AudioPlayerActivity.PAGE_BATCH_SELECT, true);
        buildBatchPage();
    }

    void buildBatchPage() {
        if (host.batchTrackList == null) return;
        host.batchTrackList.removeAllViews();
        host.tvBatchEmpty.setVisibility(host.batchSource.isEmpty() ? View.VISIBLE : View.GONE);
        for (MusicTrack track : host.batchSource) {
            View row = host.getLayoutInflater().inflate(R.layout.item_music_batch_row,
                    host.batchTrackList, false);
            MusicCoverView cover = row.findViewById(R.id.ivBatchCover);
            cover.setLabel(track.title);
            cover.setCornerRadiusDp(10);
            if (!TextUtils.isEmpty(track.cover)) cover.setCoverUrl(track.cover);
            ((TextView) row.findViewById(R.id.tvBatchTitle)).setText(track.title);
            ((TextView) row.findViewById(R.id.tvBatchArtist)).setText(track.artist);
            final ImageView check = row.findViewById(R.id.ivBatchCheck);
            check.setImageResource(isSelectedBatch(track)
                    ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
            row.setOnClickListener(v -> {
                if (isSelectedBatch(track)) removeSelectedBatch(track);
                else host.batchSelected.add(track);
                check.setImageResource(isSelectedBatch(track)
                        ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
                updateBatchSelectedLabel();
            });
            host.batchTrackList.addView(row);
        }
        updateBatchSelectedLabel();
    }

    boolean isSelectedBatch(MusicTrack track) {
        for (MusicTrack selected : host.batchSelected) {
            if (host.sameTrack(selected, track)) return true;
        }
        return false;
    }

    void removeSelectedBatch(MusicTrack track) {
        Iterator<MusicTrack> iterator = host.batchSelected.iterator();
        while (iterator.hasNext()) {
            if (host.sameTrack(iterator.next(), track)) iterator.remove();
        }
    }

    void updateBatchSelectedLabel() {
        if (host.tvBatchSelected != null) {
            host.tvBatchSelected.setText(host.getString(R.string.music_selected_count, host.batchSelected.size()));
        }
    }

    void toggleSelectAllBatch() {
        if (host.batchSelected.size() == host.batchSource.size() && !host.batchSource.isEmpty()) host.batchSelected.clear();
        else {
            host.batchSelected.clear();
            host.batchSelected.addAll(host.batchSource);
        }
        buildBatchPage();
    }

    void closeBatchPage() {
        host.showPage(host.batchOrigin, true);
        refreshCollectionPage(host.batchOrigin);
    }

    void deleteSelectedBatch() {
        if (host.batchSelected.isEmpty()) {
            host.toast(host.getString(R.string.music_pick_song_first));
            return;
        }
        if (host.batchOrigin == AudioPlayerActivity.PAGE_FAVORITE) {
            removeTracksFromStored(AudioPlayerActivity.PREF_FAV, host.batchSelected);
        } else if (host.batchOrigin == AudioPlayerActivity.PAGE_RECENT) {
            removeTracksFromStored(AudioPlayerActivity.PREF_RECENT, host.batchSelected);
        } else if (host.batchOrigin == AudioPlayerActivity.PAGE_COLLECTION_DETAIL) {
            for (MusicTrack track : host.batchSelected) host.removeTrackFromList(host.collectionTracks, track);
        } else if (!TextUtils.isEmpty(host.batchPlaylistId)) {
            List<CustomPlaylist> all = loadCustomPlaylists();
            CustomPlaylist playlist = findCustomPlaylist(all, host.batchPlaylistId);
            if (playlist != null) {
                for (MusicTrack track : host.batchSelected) host.removeTrackFromList(playlist.tracks, track);
                saveCustomPlaylists(all);
            }
        } else {
            for (MusicTrack track : host.batchSelected) host.removeTrackFromList(host.queue, track);
            host.panelAdapter.notifyDataSetChanged();
        }
        host.batchSelected.clear();
        closeBatchPage();
        host.toast(host.getString(R.string.music_track_remove));
    }

    /** 行内三点：从底部弹出的歌曲操作抽屉 */
    void showTrackActionSheet(final MusicTrack track, final int origin, final String playlistId) {
        if (track == null) return;
        final Dialog dialog = host.showBottomSheet(R.layout.music_track_action_sheet);
        MusicCoverView cover = dialog.findViewById(R.id.ivTrackActionCover);
        cover.setLabel(track.title);
        cover.setCornerRadiusDp(10);
        if (TextUtils.isEmpty(track.cover)) cover.setCover(null);
        else cover.setCoverUrl(track.cover);
        ((TextView) dialog.findViewById(R.id.tvTrackActionTitle)).setText(track.title);
        ((TextView) dialog.findViewById(R.id.tvTrackActionArtist)).setText(track.artist);
        final ImageView fav = dialog.findViewById(R.id.btnTrackActionFav);
        host.lyricController.applyFavoriteIcon(fav, host.isFavorite(track));

        dialog.findViewById(R.id.trackActionScrim).setOnClickListener(v -> dialog.dismiss());
        fav.setOnClickListener(v -> {
            toggleFavorite(track);
            host.lyricController.applyFavoriteIcon(fav, host.isFavorite(track));
            refreshCollectionPage(origin);
        });
        dialog.findViewById(R.id.btnTrackActionDownload).setOnClickListener(v -> {
            dialog.dismiss();
            host.toast(host.getString(R.string.mine_toast_soon));
        });
        dialog.findViewById(R.id.btnTrackActionNext).setOnClickListener(v -> {
            dialog.dismiss();
            playNextTrack(track);
        });
        dialog.findViewById(R.id.btnTrackActionRemove).setOnClickListener(v -> {
            dialog.dismiss();
            removeTrackFromSource(track, origin, playlistId);
            refreshCollectionPage(origin);
            host.toast(host.getString(R.string.music_track_remove));
        });
        dialog.findViewById(R.id.btnTrackActionAddPlaylist).setOnClickListener(v -> {
            dialog.dismiss();
            List<MusicTrack> one = new ArrayList<>();
            one.add(track);
            showAddToPlaylistSheet(one, origin, playlistId == null ? "" : playlistId);
        });
        TextView artist = dialog.findViewById(R.id.btnTrackActionArtist);
        artist.setText(host.getString(R.string.music_artist_prefix) + track.artist);
        artist.setOnClickListener(v -> {
            dialog.dismiss();
            host.searchController.openSearchPage(AudioPlayerActivity.SEARCH_SCOPE_GLOBAL, "", track.artist);
            host.searchController.commitPageSearch();
        });
    }

    void playNextTrack(MusicTrack track) {
        if (host.queue.isEmpty()) {
            host.queue.add(track);
            host.currentIndex = 0;
        } else {
            host.removeTrackFromList(host.queue, track);
            int insert = host.currentIndex >= 0
                    ? Math.min(host.currentIndex + 1, host.queue.size()) : host.queue.size();
            host.queue.add(insert, track);
        }
        host.panelAdapter.notifyDataSetChanged();
        host.toast(host.getString(R.string.music_added_to_next));
    }

    void removeTrackFromSource(MusicTrack track, int origin, String playlistId) {
        if (origin == AudioPlayerActivity.PAGE_FAVORITE) {
            List<MusicTrack> one = new ArrayList<>();
            one.add(track);
            removeTracksFromStored(AudioPlayerActivity.PREF_FAV, one);
        } else if (origin == AudioPlayerActivity.PAGE_RECENT) {
            List<MusicTrack> one = new ArrayList<>();
            one.add(track);
            removeTracksFromStored(AudioPlayerActivity.PREF_RECENT, one);
        } else if (origin == AudioPlayerActivity.PAGE_COLLECTION_DETAIL) {
            host.removeTrackFromList(host.collectionTracks, track);
        } else if (!TextUtils.isEmpty(playlistId)) {
            List<CustomPlaylist> all = loadCustomPlaylists();
            CustomPlaylist playlist = findCustomPlaylist(all, playlistId);
            if (playlist != null) {
                host.removeTrackFromList(playlist.tracks, track);
                saveCustomPlaylists(all);
            }
        } else {
            host.removeTrackFromList(host.queue, track);
            host.panelAdapter.notifyDataSetChanged();
        }
    }

    void refreshCollectionPage(int origin) {
        buildMinePage();
        if (origin == AudioPlayerActivity.PAGE_FAVORITE) buildFavoritePage();
        else if (origin == AudioPlayerActivity.PAGE_RECENT) buildRecentPage();
        else if (origin == AudioPlayerActivity.PAGE_LOCAL) buildLocalPage();
        else if (origin == AudioPlayerActivity.PAGE_CUSTOM_PLAYLIST) buildPlaylistDetailPage();
        else if (origin == AudioPlayerActivity.PAGE_COLLECTION_DETAIL) buildCollectionDetailPage();
        else if (host.currentPage == AudioPlayerActivity.PAGE_FAVORITE) buildFavoritePage();
        else if (host.currentPage == AudioPlayerActivity.PAGE_RECENT) buildRecentPage();
    }

    void removeTracksFromStored(String prefName, List<MusicTrack> tracks) {
        List<MusicTrack> stored = loadStored(prefName);
        for (MusicTrack track : tracks) host.removeTrackFromList(stored, track);
        saveStored(prefName, stored);
    }

    /** 「添加到歌单」底部抽屉 */
    void showAddToPlaylistSheet(final List<MusicTrack> tracks, final int origin,
    final String playlistId) {
        if (tracks == null || tracks.isEmpty()) return;
        final List<MusicTrack> pending = new ArrayList<>(tracks);
        final Dialog dialog = host.showBottomSheet(R.layout.music_add_to_playlist_sheet);
        LinearLayout list = dialog.findViewById(R.id.addPlaylistList);
        dialog.findViewById(R.id.addPlaylistScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnAddPlaylistCancel).setOnClickListener(v -> dialog.dismiss());

        list.addView(buildPlaylistPickRow(dialog, list, host.getString(R.string.music_new_playlist),
                "", "+", v -> {
                    dialog.dismiss();
                    showCreatePlaylistSheet(pending);
                }));

        final List<MusicTrack> favorites = loadStored(AudioPlayerActivity.PREF_FAV);
        String favCover = favorites.isEmpty() ? "" : favorites.get(0).cover;
        list.addView(buildPlaylistPickRow(dialog, list, host.getString(R.string.music_fav_title),
                host.getString(R.string.music_playlist_track_count, favorites.size()), favCover, v -> {
                    addTracksToFavorites(pending);
                    dialog.dismiss();
                }));

        for (final CustomPlaylist playlist : loadCustomPlaylists()) {
            String cover = TextUtils.isEmpty(playlist.cover)
                    ? host.firstCoveredTrackCover(playlist.tracks) : playlist.cover;
            list.addView(buildPlaylistPickRow(dialog, list, playlist.name,
                    host.getString(R.string.music_playlist_track_count, playlist.tracks.size()),
                    cover, v -> {
                        addTracksToCustomPlaylist(playlist.id, pending);
                        dialog.dismiss();
                        refreshCollectionPage(origin);
                    }));
        }
    }

    View buildPlaylistPickRow(final Dialog dialog, LinearLayout parent, String name,
    String count, String coverUrl, View.OnClickListener onClick) {
        View row = host.getLayoutInflater().inflate(R.layout.item_music_playlist_pick, parent, false);
        MusicCoverView cover = row.findViewById(R.id.ivPlaylistPickCover);
        boolean newPlaylist = "+".equals(coverUrl);
        cover.setLabel(newPlaylist ? "+" : name);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(coverUrl) && !newPlaylist) cover.setCoverUrl(coverUrl);
        ((TextView) row.findViewById(R.id.tvPlaylistPickName)).setText(name);
        ((TextView) row.findViewById(R.id.tvPlaylistPickCount)).setText(count);
        row.setOnClickListener(onClick);
        return row;
    }

    void addTracksToFavorites(List<MusicTrack> tracks) {
        List<MusicTrack> favorites = loadStored(AudioPlayerActivity.PREF_FAV);
        for (MusicTrack track : tracks) {
            if (!host.containsTrack(favorites, track)) favorites.add(0, track);
        }
        saveStored(AudioPlayerActivity.PREF_FAV, favorites);
        buildMinePage();
        if (host.currentPage == AudioPlayerActivity.PAGE_FAVORITE) buildFavoritePage();
        host.toast(host.getString(R.string.mine_fav_added));
    }

    CustomPlaylist findCustomPlaylist(List<CustomPlaylist> playlists, String id) {
        if (playlists == null || TextUtils.isEmpty(id)) return null;
        for (CustomPlaylist playlist : playlists) {
            if (id.equals(playlist.id)) return playlist;
        }
        return null;
    }

    void addTracksToCustomPlaylist(String id, List<MusicTrack> tracks) {
        List<CustomPlaylist> all = loadCustomPlaylists();
        CustomPlaylist playlist = findCustomPlaylist(all, id);
        if (playlist == null) return;
        for (MusicTrack track : tracks) {
            if (!host.containsTrack(playlist.tracks, track)) playlist.tracks.add(track);
        }
        saveCustomPlaylists(all);
        buildMinePage();
        if (host.currentPage == AudioPlayerActivity.PAGE_CUSTOM_PLAYLIST && host.currentPlaylistId.equals(id)) {
            buildPlaylistDetailPage();
        }
        host.toast(host.getString(R.string.music_playlist_added, playlist.name));
    }

    /** 新建歌单：向上弹出的抽屉 */
    void showCreatePlaylistSheet(final List<MusicTrack> initial) {
        final Dialog dialog = host.showBottomSheet(R.layout.music_create_playlist_sheet);
        final EditText input = dialog.findViewById(R.id.etCreatePlaylistName);
        dialog.findViewById(R.id.createPlaylistScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnCreatePlaylistConfirm).setOnClickListener(v -> {
            String name = input.getText() == null ? "" : input.getText().toString().trim();
            if (TextUtils.isEmpty(name)) name = host.getString(R.string.music_new_playlist_default);
            CustomPlaylist playlist = new CustomPlaylist();
            playlist.id = "pl_" + System.currentTimeMillis();
            playlist.name = name;
            playlist.cover = initial == null || initial.isEmpty() ? "" : initial.get(0).cover;
            if (initial != null) {
                for (MusicTrack track : initial) {
                    if (!host.containsTrack(playlist.tracks, track)) playlist.tracks.add(track);
                }
            }
            List<CustomPlaylist> all = loadCustomPlaylists();
            all.add(playlist);
            saveCustomPlaylists(all);
            buildMinePage();
            dialog.dismiss();
            host.toast(host.getString(R.string.music_playlist_created, name));
        });
        input.requestFocus();
    }

    void openPlaylistBatchPage() {
        host.playlistBatchSelected.clear();
        host.showPage(AudioPlayerActivity.PAGE_PLAYLIST_BATCH, true);
        buildPlaylistBatchPage();
    }

    void buildPlaylistBatchPage() {
        if (host.playlistBatchList == null) return;
        List<CustomPlaylist> all = loadCustomPlaylists();
        host.playlistBatchList.removeAllViews();
        host.tvPlaylistBatchEmpty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        for (final CustomPlaylist playlist : all) {
            View row = host.getLayoutInflater().inflate(R.layout.item_music_playlist_batch_row,
                    host.playlistBatchList, false);
            MusicCoverView cover = row.findViewById(R.id.ivPlaylistBatchCover);
            cover.setLabel(playlist.name);
            cover.setCornerRadiusDp(10);
            String coverUrl = TextUtils.isEmpty(playlist.cover)
                    ? host.firstCoveredTrackCover(playlist.tracks) : playlist.cover;
            if (!TextUtils.isEmpty(coverUrl)) cover.setCoverUrl(coverUrl);
            ((TextView) row.findViewById(R.id.tvPlaylistBatchName)).setText(playlist.name);
            ((TextView) row.findViewById(R.id.tvPlaylistBatchCount))
                    .setText(host.getString(R.string.music_playlist_track_count, playlist.tracks.size()));
            final ImageView check = row.findViewById(R.id.ivPlaylistBatchCheck);
            check.setImageResource(isSelectedPlaylist(playlist)
                    ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
            row.setOnClickListener(v -> {
                if (isSelectedPlaylist(playlist)) removeSelectedPlaylist(playlist);
                else host.playlistBatchSelected.add(playlist);
                check.setImageResource(isSelectedPlaylist(playlist)
                        ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
                updatePlaylistBatchSelectedLabel();
            });
            host.playlistBatchList.addView(row);
        }
        updatePlaylistBatchSelectedLabel();
    }

    boolean isSelectedPlaylist(CustomPlaylist playlist) {
        for (CustomPlaylist selected : host.playlistBatchSelected) {
            if (playlist != null && playlist.id.equals(selected.id)) return true;
        }
        return false;
    }

    void removeSelectedPlaylist(CustomPlaylist playlist) {
        Iterator<CustomPlaylist> iterator = host.playlistBatchSelected.iterator();
        while (iterator.hasNext()) {
            if (playlist.id.equals(iterator.next().id)) iterator.remove();
        }
    }

    void updatePlaylistBatchSelectedLabel() {
        if (host.tvPlaylistBatchSelected != null) {
            host.tvPlaylistBatchSelected.setText(host.getString(
                    R.string.music_selected_playlist_count, host.playlistBatchSelected.size()));
        }
    }

    void toggleSelectAllPlaylists() {
        List<CustomPlaylist> all = loadCustomPlaylists();
        if (!all.isEmpty() && host.playlistBatchSelected.size() == all.size()) host.playlistBatchSelected.clear();
        else {
            host.playlistBatchSelected.clear();
            host.playlistBatchSelected.addAll(all);
        }
        buildPlaylistBatchPage();
    }


    /**
     * 播放页左上角：从左向右滑出的歌单抽屉，分组列出自建歌单与收藏歌单，点击即播放。
     */
    void showPlaylistDrawer() {
        final Dialog dialog = new Dialog(host);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.music_playlist_drawer);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setGravity(Gravity.START);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            window.setWindowAnimations(R.style.LeftDrawerDialogAnim);
        }
        // 面板宽度约 82% 屏宽，右侧留出可点遮罩
        View panel = dialog.findViewById(R.id.playlistDrawerPanel);
        int screenW = host.getResources().getDisplayMetrics().widthPixels;
        if (panel != null) {
            ViewGroup.LayoutParams lp = panel.getLayoutParams();
            lp.width = Math.round(screenW * 0.82f);
            panel.setLayoutParams(lp);
        }
        final int loadToken = ++host.collectionLoadToken;
        dialog.findViewById(R.id.playlistDrawerScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnPlaylistDrawerClose).setOnClickListener(v -> dialog.dismiss());

        LinearLayout selfBox = dialog.findViewById(R.id.playlistDrawerSelf);
        LinearLayout collectBox = dialog.findViewById(R.id.playlistDrawerCollect);
        TextView selfEmpty = dialog.findViewById(R.id.tvPlaylistDrawerSelfEmpty);
        TextView collectEmpty = dialog.findViewById(R.id.tvPlaylistDrawerCollectEmpty);

        List<CustomPlaylist> self = loadCustomPlaylists();
        selfEmpty.setVisibility(self.isEmpty() ? View.VISIBLE : View.GONE);
        for (final CustomPlaylist playlist : self) {
            String cover = !TextUtils.isEmpty(playlist.cover)
                    ? playlist.cover : host.firstCoveredTrackCover(playlist.tracks);
            selfBox.addView(buildDrawerRow(selfBox, playlist.name,
                    host.getString(R.string.music_playlist_track_count, playlist.tracks.size()),
                    cover, playlist.name, v -> {
                        dialog.dismiss();
                        List<MusicTrack> tracks = playlistTracks(playlist.id);
                        if (tracks.isEmpty()) host.toast(host.getString(R.string.music_playlist_empty));
                        else host.playCollection(tracks, 0);
                    }));
        }

        List<MusicPlaylist> collected = loadStoredPlaylists(AudioPlayerActivity.PREF_COLLECT_PLAYLISTS);
        collectEmpty.setVisibility(collected.isEmpty() ? View.VISIBLE : View.GONE);
        for (final MusicPlaylist playlist : collected) {
            String platform = PlatformApi.displayName(playlist.platform);
            String meta = playlist.total > 0
                    ? host.getString(R.string.music_playlist_track_count, playlist.total) : "";
            if (!TextUtils.isEmpty(platform) && !TextUtils.isEmpty(meta)) meta = platform + " · " + meta;
            else if (!TextUtils.isEmpty(platform)) meta = platform;
            collectBox.addView(buildDrawerRow(collectBox, playlist.name, meta,
                    playlist.cover, playlist.name, v -> {
                        host.toast(host.getString(R.string.music_playlist_drawer_loading));
                        PlatformApi.playlistSongs(playlist, new PlatformApi.SongCallback() {
                            @Override
                            public void onResult(List<MusicTrack> songs) {
                                if (loadToken != host.collectionLoadToken || !dialog.isShowing()) return;
                                dialog.dismiss();
                                if (songs == null || songs.isEmpty()) {
                                    host.toast(host.getString(R.string.music_playlist_empty));
                                } else {
                                    host.playCollection(songs, 0);
                                }
                            }

                            @Override
                            public void onError(String message) {
                                if (loadToken != host.collectionLoadToken || !dialog.isShowing()) return;
                                host.toast(host.getString(R.string.music_list_failed,
                                        TextUtils.isEmpty(message) ? "请求失败" : message));
                            }
                        });
                    }));
        }
        dialog.show();
    }

    private View buildDrawerRow(LinearLayout parent, String name, String meta,
                                String coverUrl, String coverLabel, View.OnClickListener onClick) {
        View row = host.getLayoutInflater().inflate(R.layout.item_music_playlist_row, parent, false);
        ((TextView) row.findViewById(R.id.tvPlaylistName)).setText(name);
        ((TextView) row.findViewById(R.id.tvPlaylistCount)).setText(meta);
        MusicCoverView cover = row.findViewById(R.id.ivPlaylistCover);
        cover.setLabel(coverLabel);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(coverUrl)) cover.setCoverUrl(coverUrl);
        row.setOnClickListener(onClick);
        return row;
    }
    void closePlaylistBatchPage() {
        host.showPage(AudioPlayerActivity.PAGE_MINE, true);
        buildMinePage();
    }

    void deleteSelectedPlaylists() {
        if (host.playlistBatchSelected.isEmpty()) {
            host.toast(host.getString(R.string.music_pick_playlist_first));
            return;
        }
        List<CustomPlaylist> all = loadCustomPlaylists();
        Iterator<CustomPlaylist> iterator = all.iterator();
        while (iterator.hasNext()) {
            if (isSelectedPlaylist(iterator.next())) iterator.remove();
        }
        saveCustomPlaylists(all);
        host.playlistBatchSelected.clear();
        closePlaylistBatchPage();
        host.toast(host.getString(R.string.music_track_remove));
    }
    }
