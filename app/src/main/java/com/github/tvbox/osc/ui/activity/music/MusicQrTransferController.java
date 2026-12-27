package com.github.tvbox.osc.ui.activity.music;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import com.bumptech.glide.Glide;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.air.AirTransferProtocol;
import com.github.tvbox.osc.music.api.PlatformApi;
import com.github.tvbox.osc.music.qr.MusicQrCodec;
import com.github.tvbox.osc.music.qr.MusicQrMultiDecoder;
import com.github.tvbox.osc.music.qr.MusicQrTrackHydrator;
import com.github.tvbox.osc.music.qr.MusicStealthDecoder;
import com.github.tvbox.osc.music.qr.MusicStealthPoster;
import com.github.tvbox.osc.music.qr.MusicStealthSpec;
import com.github.tvbox.osc.ui.dialog.RenamePlaylistDialog;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 歌单二维码导入 / 分享控制器（挂在 AudioPlayerActivity，弹窗均为底部抽屉，不占页面栈）：
 * - 导入入口在「我的 → 导入歌单」：向上抽屉提供相册二维码导入 + 平台链接解析占位（未开放）；
 * - 分享入口：自建歌单 / 平台歌单 / 我喜欢的「分享」按钮，导出一张包含多个二维码的白底图片；
 * - 分片未集齐时按 batch 暂存在内存中，用户补齐剩余二维码截图后可跨次累积。
 */
final class MusicQrTransferController {
    private static final String TAG = "MusicQrTransfer";
    private static final int MAX_PENDING_BATCHES = 8;
    private static final int MAX_PICK_IMAGES = 32;
    private static final int DECODE_MAX_SIDE = 3200;

    private final AudioPlayerActivity host;
    /** 主线程访问；key 为 batch 标签 */
    /** 打开歌单/喜欢页时自动补全占位曲目元数据的会话内去重集合（避免重复请求） */
    private final Set<String> autoHydrateAttempted = new LinkedHashSet<>();
    /** 正在请求中的元数据补全 key，避免导入落库后页面刷新触发重复请求 */
    private final Set<String> hydrateInFlight = new LinkedHashSet<>();
    private final Map<String, MusicQrCodec.ShardAssembler> pendingBatches =
            new LinkedHashMap<String, MusicQrCodec.ShardAssembler>() {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, MusicQrCodec.ShardAssembler> eldest) {
                    return size() > MAX_PENDING_BATCHES;
                }
            };
    private volatile boolean decoding;

    MusicQrTransferController(AudioPlayerActivity host) {
        this.host = host;
    }

    void release() {
        pendingBatches.clear();
    }

    // ------------------------------------------------------------------ 导入抽屉与选图

    void showImportSheet() {
        final Dialog dialog = host.showBottomSheet(R.layout.music_import_sheet);
        dialog.findViewById(R.id.importSheetScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnImportSheetCancel).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnImportFromQr).setOnClickListener(v -> {
            dialog.dismiss();
            launchQrImagePicker();
        });
        dialog.findViewById(R.id.btnImportFromAir).setOnClickListener(v -> {
            dialog.dismiss();
            try {
                host.startActivityForResult(
                        new Intent(host, MusicAirReceiveActivity.class),
                        AudioPlayerActivity.REQUEST_AIR_RECEIVE);
            } catch (Throwable e) {
                Log.w(TAG, "launch air receive failed", e);
                host.toast(host.getString(R.string.music_air_receive_camera_failed));
            }
        });
        dialog.findViewById(R.id.btnImportFromLink).setOnClickListener(v ->
                host.toast(host.getString(R.string.music_qr_link_soon_toast)));
    }

    /** 屏幕对传接收端回传的分片帧：复用既有分片累积 / 校验 / 落点抽屉流程 */
    void handleAirReceiveResult(Intent data) {
        ArrayList<String> raw = data == null ? null : data.getStringArrayListExtra(AirTransferProtocol.EXTRA_FRAMES);
        List<String> frames = new ArrayList<>();
        if (raw != null) {
            for (String text : raw) {
                if (MusicQrCodec.isShardFrame(text)) frames.add(text);
            }
        }
        if (frames.isEmpty()) {
            host.toast(host.getString(R.string.music_air_receive_collected_none));
            return;
        }
        processDecodedFrames(frames);
    }

    private void launchQrImagePicker() {
        if (decoding) {
            host.toast(host.getString(R.string.music_qr_decoding));
            return;
        }
        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
        pick.setType("image/*");
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            host.startActivityForResult(
                    Intent.createChooser(pick, host.getString(R.string.music_qr_import_from_qr)),
                    AudioPlayerActivity.REQUEST_QR_IMAGE_IMPORT);
        } catch (ActivityNotFoundException e) {
            host.toast(host.getString(R.string.music_qr_decode_none));
        }
    }

    void handleImagePickResult(Intent data) {
        if (data == null || decoding) return;
        final List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount() && uris.size() < MAX_PICK_IMAGES; i++) {
                Uri uri = clip.getItemAt(i) == null ? null : clip.getItemAt(i).getUri();
                if (uri != null && !uris.contains(uri)) uris.add(uri);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;

        decoding = true;
        host.toast(host.getString(R.string.music_qr_decoding));
        new Thread(() -> {
            final Set<String> found = new LinkedHashSet<>();
            for (Uri uri : uris) {
                List<String> texts = decodeSingleImage(uri);
                found.addAll(texts);
            }
            final List<String> frames = new ArrayList<>();
            for (String text : found) {
                if (MusicQrCodec.isShardFrame(text)) frames.add(text);
            }
            host.runOnUiThread(() -> {
                decoding = false;
                if (host.isFinishing() || host.isDestroyed()) return;
                processDecodedFrames(frames);
            });
        }, "music-qr-decode").start();
    }

    private List<String> decodeSingleImage(Uri uri) {
        Bitmap bitmap = null;
        try {
            ContentResolver resolver = host.getContentResolver();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            InputStream in = resolver.openInputStream(uri);
            if (in == null) return new ArrayList<>();
            try {
                BitmapFactory.decodeStream(in, null, bounds);
            } finally {
                in.close();
            }
            int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
            int sample = 1;
            while (maxSide / sample > DECODE_MAX_SIDE && sample < 8) sample *= 2;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            in = resolver.openInputStream(uri);
            if (in == null) return new ArrayList<>();
            try {
                bitmap = BitmapFactory.decodeStream(in, null, opts);
            } finally {
                in.close();
            }
            if (bitmap == null) return new ArrayList<>();
            int w = bitmap.getWidth(), h = bitmap.getHeight();
            int[] pixels = new int[w * h];
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
            // 先跑隐形载波海报解码（普通白底二维码图上锚点搜索毫秒级快速失败），再回退显式多码识别
            List<String> stealthFrames = new ArrayList<>();
            try {
                for (String text : MusicStealthDecoder.decode(pixels, w, h)) {
                    if (MusicQrCodec.isShardFrame(text)) stealthFrames.add(text);
                }
            } catch (Throwable t) {
                Log.w(TAG, "stealth decode error", t);
            }
            if (!stealthFrames.isEmpty()) return stealthFrames;
            return MusicQrMultiDecoder.decode(pixels, w, h, decodedSoFar -> decodedSoFar.size() >= 64);
        } catch (Throwable t) {
            Log.w(TAG, "decode qr image failed", t);
            return new ArrayList<>();
        } finally {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        }
    }

    private void processDecodedFrames(List<String> frames) {
        if (frames.isEmpty()) {
            host.toast(host.getString(R.string.music_qr_decode_none));
            return;
        }
        List<String> touchedBatches = new ArrayList<>();
        for (String text : frames) {
            try {
                MusicQrCodec.Frame frame = MusicQrCodec.parseFrame(text);
                MusicQrCodec.ShardAssembler assembler = pendingBatches.get(frame.batch);
                if (assembler == null) {
                    assembler = new MusicQrCodec.ShardAssembler();
                    pendingBatches.put(frame.batch, assembler);
                    touchedBatches.add(frame.batch);
                }
                assembler.addFrame(frame);
            } catch (RuntimeException ignored) {
                // 非本协议帧已在 isShardFrame 过滤，防御性忽略
            }
        }

        // 找首个完整且能通过魔数/CRC32 校验的批次
        List<MusicTrack> completeTracks = null;
        String completeBatch = null;
        for (Map.Entry<String, MusicQrCodec.ShardAssembler> entry : pendingBatches.entrySet()) {
            MusicQrCodec.ShardAssembler assembler = entry.getValue();
            if (!assembler.isComplete()) continue;
            try {
                List<MusicTrack> decoded = assembler.decodeTracks();
                if (decoded != null && !decoded.isEmpty()) {
                    completeTracks = decoded;
                    completeBatch = entry.getKey();
                    break;
                }
            } catch (RuntimeException ignored) {
                // 凑齐但 CRC 不过：当作无效批次清掉
            }
        }
        if (completeTracks != null) {
            pendingBatches.remove(completeBatch);
            // 若一次多选了多张海报，其余也完整但本次未导入的批次一并清掉，避免下次误触发
            List<String> otherComplete = new ArrayList<>();
            for (Map.Entry<String, MusicQrCodec.ShardAssembler> entry : pendingBatches.entrySet()) {
                if (entry.getValue().isComplete()) otherComplete.add(entry.getKey());
            }
            for (String key : otherComplete) pendingBatches.remove(key);
            showImportTargetSheet(completeTracks);
            return;
        }

        // 未集齐：挑本次触达且进度最高的批次提示缺哪几张
        MusicQrCodec.ShardAssembler best = null;
        for (String batch : touchedBatches) {
            MusicQrCodec.ShardAssembler candidate = pendingBatches.get(batch);
            if (candidate == null) continue;
            if (best == null || candidate.collectedCount() > best.collectedCount()) best = candidate;
        }
        if (best == null) {
            for (MusicQrCodec.ShardAssembler candidate : pendingBatches.values()) {
                if (best == null || candidate.collectedCount() > best.collectedCount()) best = candidate;
            }
        }
        if (best != null) {
            List<Integer> missing = best.missingIndices();
            StringBuilder missingText = new StringBuilder();
            int limit = Math.min(missing.size(), 8);
            for (int i = 0; i < limit; i++) {
                if (i > 0) missingText.append('、');
                missingText.append(missing.get(i) + 1);
            }
            if (missing.size() > limit) missingText.append("…");
            host.toast(host.getString(R.string.music_qr_incomplete,
                    best.collectedCount(), best.expectedTotal(), missingText.toString()));
        } else {
            host.toast(host.getString(R.string.music_qr_decode_failed));
        }
    }

    // ------------------------------------------------------------------ 导入目标与落库

    private void showImportTargetSheet(final List<MusicTrack> tracks) {
        final Dialog dialog = host.showBottomSheet(R.layout.music_import_target_sheet);
        dialog.findViewById(R.id.importTargetScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnImportTargetCancel).setOnClickListener(v -> dialog.dismiss());
        ((TextView) dialog.findViewById(R.id.tvImportTargetSummary)).setText(
                host.getString(R.string.music_qr_target_summary, tracks.size()));
        LinearLayout list = dialog.findViewById(R.id.importTargetList);

        list.addView(host.collectionController.buildPlaylistPickRow(dialog, list,
                host.getString(R.string.music_qr_target_new_playlist), "", "+", v -> {
                    dialog.dismiss();
                    promptNewPlaylistName(tracks);
                }));

        final List<MusicTrack> favorites = host.collectionController.loadStored(AudioPlayerActivity.PREF_FAV);
        String favCover = favorites.isEmpty() ? "" : favorites.get(0).cover;
        list.addView(host.collectionController.buildPlaylistPickRow(dialog, list,
                host.getString(R.string.music_fav_title),
                host.getString(R.string.music_playlist_track_count, favorites.size()), favCover, v -> {
                    dialog.dismiss();
                    importToFavorites(tracks);
                }));

        for (final CustomPlaylist playlist : host.collectionController.loadCustomPlaylists()) {
            String cover = TextUtils.isEmpty(playlist.cover)
                    ? host.firstCoveredTrackCover(playlist.tracks) : playlist.cover;
            list.addView(host.collectionController.buildPlaylistPickRow(dialog, list,
                    playlist.name,
                    host.getString(R.string.music_playlist_track_count, playlist.tracks.size()),
                    cover, v -> {
                        dialog.dismiss();
                        host.collectionController.addTracksToCustomPlaylist(playlist.id, tracks);
                        host.collectionController.openCustomPlaylistPage(playlist.id);
                        hydrateInBackground(tracks, playlist.id, false);
                    }));
        }
    }

    private void promptNewPlaylistName(final List<MusicTrack> tracks) {
        new RenamePlaylistDialog(host, host.getString(R.string.music_qr_target_new_default_name), name -> {
            CustomPlaylist playlist = new CustomPlaylist();
            playlist.id = "pl_" + System.currentTimeMillis();
            playlist.name = name;
            playlist.cover = "";
            for (MusicTrack track : tracks) {
                if (!host.containsTrack(playlist.tracks, track)) playlist.tracks.add(track);
            }
            List<CustomPlaylist> all = host.collectionController.loadCustomPlaylists();
            all.add(playlist);
            host.collectionController.saveCustomPlaylists(all);
            host.collectionController.buildMinePage();
            host.toast(host.getString(R.string.music_qr_import_done, playlist.tracks.size()));
            host.collectionController.openCustomPlaylistPage(playlist.id);
            hydrateInBackground(playlist.tracks, playlist.id, false);
        }).show();
    }

    private void importToFavorites(List<MusicTrack> tracks) {
        List<MusicTrack> favorites = host.collectionController.loadStored(AudioPlayerActivity.PREF_FAV);
        int before = favorites.size();
        for (MusicTrack track : tracks) {
            if (!host.containsTrack(favorites, track)) favorites.add(track);
        }
        host.collectionController.saveStored(AudioPlayerActivity.PREF_FAV, favorites);
        host.collectionController.buildMinePage();
        if (host.currentPage == AudioPlayerActivity.PAGE_FAVORITE) {
            host.collectionController.buildFavoritePage();
        }
        host.toast(host.getString(R.string.music_qr_import_done, favorites.size() - before));
        host.showPage(AudioPlayerActivity.PAGE_FAVORITE, true);
        host.collectionController.buildFavoritePage();
        hydrateInBackground(tracks, "", true);
    }

    /**
     * 后台补全歌名/歌手/封面。回调在主线程，合并前重新读取最新 SP 列表，
     * 只替换仍是占位标题的项，避免覆盖用户在请求期间的手动增删。
     */
    /**
     * 打开自建歌单 / 喜欢页时调用：若列表里还有占位标题（如旧版本导入后未补全的酷狗歌曲），
     * 自动在后台补全一次（会话内按 source+id 去重，失败不反复打扰）。
     */
    void hydratePlaceholdersIfNeeded(List<MusicTrack> list, final String playlistId, final boolean intoFavorites) {
        if (list == null || list.isEmpty()) return;
        List<MusicTrack> pending = new ArrayList<>();
        for (MusicTrack track : list) {
            if (track == null || !MusicQrTrackHydrator.needsMetadata(track)) continue;
            if (!MusicQrTrackHydrator.isSupportedSource(track.source)) continue;
            String key = MusicQrTrackHydrator.keyOf(track.source, track.id);
            if (!autoHydrateAttempted.add(key)) continue;
            pending.add(track);
        }
        if (!pending.isEmpty()) hydrateInBackground(pending, playlistId, intoFavorites);
    }

    private void hydrateInBackground(List<MusicTrack> imported, final String playlistId,
                                     final boolean intoFavorites) {
        final List<MusicTrack> filtered = new ArrayList<>();
        final Set<String> keys = new LinkedHashSet<>();
        for (MusicTrack track : imported) {
            if (track == null || !MusicQrTrackHydrator.needsMetadata(track)) continue;
            if (!MusicQrTrackHydrator.isSupportedSource(track.source)) continue;
            String key = MusicQrTrackHydrator.keyOf(track.source, track.id);
            if (!hydrateInFlight.add(key)) continue;
            keys.add(key);
            filtered.add(track);
        }
        if (filtered.isEmpty()) return;

        MusicQrTrackHydrator.hydrateAsync(filtered, resolved -> {
            hydrateInFlight.removeAll(keys);
            if (resolved == null || resolved.isEmpty() || host.isFinishing() || host.isDestroyed()) return;
            MusicCollectionController cc = host.collectionController;
            if (intoFavorites) {
                List<MusicTrack> favs = cc.loadStored(AudioPlayerActivity.PREF_FAV);
                if (mergeResolved(favs, resolved)) {
                    cc.saveStored(AudioPlayerActivity.PREF_FAV, favs);
                    cc.buildMinePage();
                    if (host.currentPage == AudioPlayerActivity.PAGE_FAVORITE) cc.buildFavoritePage();
                }
            } else {
                List<CustomPlaylist> all = cc.loadCustomPlaylists();
                CustomPlaylist target = cc.findCustomPlaylist(all, playlistId);
                if (target != null && mergeResolved(target.tracks, resolved)) {
                    cc.saveCustomPlaylists(all);
                    cc.buildMinePage();
                    if (host.currentPage == AudioPlayerActivity.PAGE_CUSTOM_PLAYLIST
                            && playlistId.equals(host.currentPlaylistId)) {
                        cc.buildPlaylistDetailPage();
                    }
                }
            }
            mergeResolved(host.queue, resolved);
        });
    }

    private static boolean mergeResolved(List<MusicTrack> list, Map<String, MusicTrack> resolved) {
        boolean changed = false;
        if (list == null) return false;
        for (int i = 0; i < list.size(); i++) {
            MusicTrack old = list.get(i);
            if (!MusicQrTrackHydrator.needsMetadata(old)) continue;
            MusicTrack fresh = resolved.get(MusicQrTrackHydrator.keyOf(old.source, old.id));
            if (fresh != null) {
                list.set(i, fresh);
                changed = true;
            }
        }
        return changed;
    }

    // ------------------------------------------------------------------ 分享二维码海报

    void shareTracks(String title, List<MusicTrack> tracks) {
        if (tracks == null || tracks.isEmpty()) {
            host.toast(host.getString(R.string.music_qr_share_empty));
            return;
        }
        boolean hasPlatformTrack = false;
        for (MusicTrack track : tracks) {
            if (isShareableTrack(track)) {
                hasPlatformTrack = true;
                break;
            }
        }
        if (!hasPlatformTrack) {
            host.toast(host.getString(R.string.music_qr_share_empty));
            return;
        }
        showShareModeSheet(title, tracks);
    }

    /** 分享方式选择：隐形艺术海报 / 屏幕对传（两者互不冲突、各自独立） */
    private void showShareModeSheet(final String title, final List<MusicTrack> tracks) {
        final Dialog dialog = host.showBottomSheet(R.layout.music_qr_share_mode_sheet);
        dialog.findViewById(R.id.shareModeScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnShareModeCancel).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnShareModePoster).setOnClickListener(v -> {
            dialog.dismiss();
            shareTracksAsPoster(title, tracks);
        });
        dialog.findViewById(R.id.btnShareModeAir).setOnClickListener(v -> {
            dialog.dismiss();
            startAirSend(title, tracks);
        });
    }

    /** 屏幕对传发送端：只做分片编码（不渲染海报图片），随后拉起全屏频闪发送页 */
    private void startAirSend(final String title, final List<MusicTrack> tracks) {
        final String safeTitle = TextUtils.isEmpty(title)
                ? host.getString(R.string.music_qr_poster_title) : title;
        host.toast(host.getString(R.string.music_air_send_preparing));
        new Thread(() -> {
            try {
                MusicQrCodec.EncodeResult result = MusicQrCodec.encode(
                        tracks, MusicStealthSpec.TARGET_SHARD_CHARS, MusicStealthSpec.SPAN);
                ArrayList<String> trackLines = new ArrayList<>();
                for (MusicTrack t : tracks) {
                    if (t == null || TextUtils.isEmpty(t.title) || t.title.equals(t.id)) continue;
                    String line = TextUtils.isEmpty(t.artist) ? t.title : t.title + " / " + t.artist;
                    trackLines.add(line);
                    if (trackLines.size() >= 10) break;
                }
                Intent intent = new Intent(host, MusicAirSendActivity.class);
                intent.putExtra(AirTransferProtocol.EXTRA_TITLE, safeTitle);
                intent.putExtra(AirTransferProtocol.EXTRA_TRACK_COUNT, result.encodedTracks);
                intent.putStringArrayListExtra(AirTransferProtocol.EXTRA_FRAMES, new ArrayList<>(result.frames));
                intent.putStringArrayListExtra(AirTransferProtocol.EXTRA_TRACK_LINES, trackLines);
                host.runOnUiThread(() -> {
                    if (host.isFinishing() || host.isDestroyed()) return;
                    try {
                        host.startActivity(intent);
                    } catch (Throwable e) {
                        Log.w(TAG, "launch air send failed", e);
                        host.toast(host.getString(R.string.music_air_send_failed));
                    }
                });
            } catch (Throwable e) {
                Log.e(TAG, "air send prepare failed", e);
                host.runOnUiThread(() -> host.toast(host.getString(R.string.music_air_send_failed)));
            }
        }, "music-air-prepare").start();
    }

    private void shareTracksAsPoster(String title, List<MusicTrack> tracks) {
        final String safeTitle = TextUtils.isEmpty(title)
                ? host.getString(R.string.music_qr_poster_title) : title;
        host.toast(host.getString(R.string.music_qr_share_generating));
        new Thread(() -> {
            List<Bitmap> previews = new ArrayList<>();
            List<File> files = new ArrayList<>();
            List<Bitmap> covers = null;
            try {
                final MusicQrCodec.EncodeResult result = MusicQrCodec.encode(
                        tracks, MusicStealthSpec.TARGET_SHARD_CHARS, MusicStealthSpec.SPAN);
                final int total = result.shardCount();
                covers = loadCoverBitmaps(tracks, 3);
                List<String[]> trackMeta = new ArrayList<>();
                for (MusicTrack track : tracks) {
                    if (track == null || TextUtils.isEmpty(track.title) || track.title.equals(track.id)) continue;
                    trackMeta.add(new String[]{track.title, track.artist == null ? "" : track.artist});
                    if (trackMeta.size() >= 10) break; // 海报中部曲目列表取前 10 首
                }
                File dir = host.getExternalCacheDir();
                if (dir == null) dir = host.getCacheDir();
                File outDir = new File(dir, "qr_share");
                if (!outDir.exists() && !outDir.mkdirs()) outDir = dir;
                long stamp = System.currentTimeMillis();
                cleanupOldShareFiles(outDir, stamp);
                String footer = host.getString(R.string.music_qr_stealth_footer);
                for (int i = 0; i < total; i++) {
                    if (host.isFinishing() || host.isDestroyed()) {
                        throw new IllegalStateException("activity finished during poster generation");
                    }
                    final int page = i + 1;
                    host.runOnUiThread(() -> host.toast(host.getString(
                            R.string.music_qr_share_generating_multi, page, total)));
                    String badge = String.format(Locale.US, "%02d / %02d", i + 1, total);
                    String posterSubtitle = host.getString(R.string.music_qr_stealth_poster_subtitle,
                            result.encodedTracks, badge);
                    Bitmap poster = MusicStealthPoster.render(
                            safeTitle, posterSubtitle, badge, trackMeta, covers, footer, result.frames, i);
                    try {
                        File file = new File(outDir, "mbox_qr_" + stamp + "_"
                                + String.format(Locale.US, "%02d", i + 1) + ".png");
                        boolean compressed;
                        FileOutputStream fos = new FileOutputStream(file);
                        try {
                            compressed = poster.compress(Bitmap.CompressFormat.PNG, 100, fos);
                            fos.flush();
                        } finally {
                            fos.close();
                        }
                        if (!compressed) {
                            //noinspection ResultOfMethodCallIgnored
                            file.delete();
                            throw new IllegalStateException("poster compress failed");
                        }
                        Bitmap preview = Bitmap.createScaledBitmap(poster, 480, 600, true);
                        previews.add(preview);
                        files.add(file);
                    } finally {
                        if (!poster.isRecycled()) poster.recycle();
                    }
                }
                String summaryText;
                if (total == 1) {
                    summaryText = host.getString(R.string.music_qr_stealth_summary_complete,
                            safeTitle, result.encodedTracks);
                } else {
                    summaryText = host.getString(R.string.music_qr_stealth_summary_series,
                            safeTitle, result.encodedTracks, total);
                }
                if (result.truncated) {
                    summaryText += host.getString(R.string.music_qr_stealth_truncated_note, result.encodedTracks);
                }
                final String summary = summaryText;
                host.runOnUiThread(() -> {
                    if (host.isFinishing() || host.isDestroyed()) {
                        recyclePreviews(previews);
                        deleteFilesQuietly(files);
                        return;
                    }
                    showSharePreviewDialog(summary, previews, files);
                });
            } catch (Throwable e) {
                Log.e(TAG, "stealth poster failed", e);
                recyclePreviews(previews);
                deleteFilesQuietly(files);
                host.runOnUiThread(() -> host.toast(host.getString(R.string.music_qr_share_failed)));
            } finally {
                if (covers != null) {
                    for (Bitmap bm : covers) {
                        if (bm != null && !bm.isRecycled()) bm.recycle();
                    }
                }
            }
        }, "music-qr-poster").start();
    }

    /** 后台线程同步拉取前 maxCount 张不同封面（Glide 缓存与网络栈，超时/失败自动跳过，不阻塞海报生成） */
    private List<Bitmap> loadCoverBitmaps(List<MusicTrack> tracks, int maxCount) {
        List<Bitmap> out = new ArrayList<>();
        Set<String> seenUrls = new LinkedHashSet<>();
        for (MusicTrack track : tracks) {
            if (out.size() >= maxCount) break;
            if (track == null || TextUtils.isEmpty(track.cover) || !seenUrls.add(track.cover)) continue;
            try {
                Bitmap bm = Glide.with(host.getApplicationContext())
                        .asBitmap()
                        .load(track.cover)
                        .centerCrop()
                        .submit(480, 480)
                        .get(5, TimeUnit.SECONDS);
                if (bm != null && !bm.isRecycled()) out.add(bm);
            } catch (Throwable t) {
                Log.w(TAG, "load cover failed: " + t.getMessage());
            }
        }
        return out;
    }

    private boolean isShareableTrack(MusicTrack track) {
        return track != null && !track.isLocal() && track.id != null && !track.id.isEmpty()
                && PlatformApi.isSupported(track.source);
    }

    private void showSharePreviewDialog(String summary, final List<Bitmap> previews, final List<File> files) {
        final Dialog dialog = host.showBottomSheet(R.layout.music_qr_share_sheet);
        ((TextView) dialog.findViewById(R.id.tvQrShareSummary)).setText(summary);
        final ImageView preview = dialog.findViewById(R.id.ivQrPosterPreview);
        final TextView pageView = dialog.findViewById(R.id.tvQrPosterPage);
        final LinearLayout thumbRow = dialog.findViewById(R.id.qrPosterThumbRow);
        View thumbScroll = dialog.findViewById(R.id.qrPosterThumbScroll);
        final int total = previews.size();

        if (total <= 1) {
            thumbScroll.setVisibility(View.GONE);
            pageView.setVisibility(View.GONE);
        } else {
            thumbScroll.setVisibility(View.VISIBLE);
            pageView.setVisibility(View.VISIBLE);
            int thumbW = dp(46), thumbH = dp(58), gap = dp(8);
            for (int i = 0; i < total; i++) {
                final int idx = i;
                ImageView iv = new ImageView(host);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(thumbW, thumbH);
                lp.setMarginEnd(gap);
                iv.setLayoutParams(lp);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageBitmap(previews.get(i));
                iv.setAlpha(i == 0 ? 1f : 0.55f);
                iv.setOnClickListener(v -> {
                    preview.setImageBitmap(previews.get(idx));
                    pageView.setText(host.getString(R.string.music_qr_poster_page_multi, idx + 1, total));
                    for (int j = 0; j < thumbRow.getChildCount(); j++) {
                        thumbRow.getChildAt(j).setAlpha(j == idx ? 1f : 0.55f);
                    }
                });
                thumbRow.addView(iv);
            }
            pageView.setText(host.getString(R.string.music_qr_poster_page_multi, 1, total));
        }
        preview.setImageBitmap(previews.get(0));
        final TextView saveBtn = dialog.findViewById(R.id.btnQrShareSave);
        final TextView sendBtn = dialog.findViewById(R.id.btnQrShareSend);
        if (total > 1) {
            saveBtn.setText(R.string.music_qr_share_save_multi);
            sendBtn.setText(R.string.music_qr_share_send_multi);
        }

        dialog.findViewById(R.id.qrShareScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnQrShareClose).setOnClickListener(v -> dialog.dismiss());
        dialog.setOnDismissListener(d -> {
            preview.setImageDrawable(null);
            thumbRow.removeAllViews();
            recyclePreviews(previews);
        });

        final boolean[] busy = {false};
        saveBtn.setOnClickListener(v -> {
            if (busy[0]) return;
            busy[0] = true;
            savePostersToAlbum(files, () -> busy[0] = false);
        });
        sendBtn.setOnClickListener(v -> {
            if (busy[0]) return;
            sendPosterFiles(files);
        });
    }

    private int dp(int v) {
        return Math.round(v * host.getResources().getDisplayMetrics().density);
    }

    private static void recyclePreviews(List<Bitmap> previews) {
        if (previews == null) return;
        for (Bitmap bm : previews) {
            if (bm != null && !bm.isRecycled()) bm.recycle();
        }
    }

    private static void deleteFilesQuietly(List<File> files) {
        if (files == null) return;
        for (File f : files) {
            if (f != null && f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    private static void cleanupOldShareFiles(File dir, long now) {
        File[] arr = dir.listFiles();
        if (arr == null) return;
        long expire = 24L * 60 * 60 * 1000;
        for (File f : arr) {
            if (f == null || !f.isFile()) continue;
            String name = f.getName();
            if (!name.startsWith("mbox_qr_") || !name.endsWith(".png")) continue;
            if (now - f.lastModified() > expire) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    /** 把缓存中的全部海报逐张写入系统相册 Pictures/MBox（不占大图内存，逐文件流式拷贝） */
    private void savePostersToAlbum(final List<File> files, final Runnable onDone) {
        new Thread(() -> {
            ContentResolver resolver = host.getContentResolver();
            long stamp = System.currentTimeMillis();
            int total = files.size();
            int saved = 0;
            for (int i = 0; i < total; i++) {
                File file = files.get(i);
                if (file == null || !file.exists()) continue;
                ContentValues values = new ContentValues();
                String displayName = total == 1
                        ? "MBox_Stealth_" + stamp + ".png"
                        : String.format(Locale.US, "MBox_Stealth_%d_%02d.png", stamp, i + 1);
                values.put(MediaStore.Images.Media.DISPLAY_NAME, displayName);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MBox");
                values.put(MediaStore.Images.Media.IS_PENDING, 1);
                Uri uri = null;
                boolean ok = false;
                try {
                    uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                    if (uri != null) {
                        OutputStream out = resolver.openOutputStream(uri);
                        if (out != null) {
                            InputStream in = new FileInputStream(file);
                            try {
                                byte[] buf = new byte[64 * 1024];
                                int n;
                                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                                out.flush();
                                ok = true;
                            } finally {
                                in.close();
                                out.close();
                            }
                        }
                        if (ok) {
                            ContentValues done = new ContentValues();
                            done.put(MediaStore.Images.Media.IS_PENDING, 0);
                            resolver.update(uri, done, null, null);
                        }
                    }
                } catch (Throwable ignored) {
                    ok = false;
                }
                if (!ok && uri != null) {
                    try {
                        resolver.delete(uri, null, null);
                    } catch (Throwable ignored) {
                        // ignore cleanup failure
                    }
                }
                if (ok) saved++;
            }
            final int okCount = saved;
            host.runOnUiThread(() -> {
                if (onDone != null) onDone.run();
                if (total <= 1) {
                    host.toast(host.getString(okCount > 0
                            ? R.string.music_qr_save_success : R.string.music_qr_save_failed));
                } else if (okCount == total) {
                    host.toast(host.getString(R.string.music_qr_save_success_multi, okCount));
                } else {
                    host.toast(host.getString(R.string.music_qr_save_partial, okCount, total));
                }
            });
        }, "music-qr-save").start();
    }

    /** 通过 FileProvider 发送单张（ACTION_SEND）或整套系列海报（ACTION_SEND_MULTIPLE） */
    private void sendPosterFiles(final List<File> files) {
        try {
            ArrayList<Uri> uris = new ArrayList<>();
            for (File file : files) {
                if (file == null || !file.exists()) continue;
                uris.add(FileProvider.getUriForFile(host, host.getPackageName() + ".fileprovider", file));
            }
            if (uris.isEmpty()) {
                host.toast(host.getString(R.string.music_qr_save_failed));
                return;
            }
            Intent send;
            if (uris.size() == 1) {
                send = new Intent(Intent.ACTION_SEND);
                send.setType("image/png");
                send.putExtra(Intent.EXTRA_STREAM, uris.get(0));
            } else {
                send = new Intent(Intent.ACTION_SEND_MULTIPLE);
                send.setType("image/png");
                send.putExtra(Intent.EXTRA_STREAM, uris);
            }
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                host.startActivity(Intent.createChooser(send,
                        host.getString(R.string.music_qr_share_chooser)));
            } catch (Throwable e) {
                host.toast(host.getString(R.string.music_qr_save_failed));
            }
        } catch (Throwable e) {
            host.toast(host.getString(R.string.music_qr_save_failed));
        }
    }
}
