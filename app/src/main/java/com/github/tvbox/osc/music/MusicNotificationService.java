package com.github.tvbox.osc.music;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.media.app.NotificationCompat.MediaStyle;

import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.ui.activity.music.AudioPlayerActivity;

import java.lang.ref.WeakReference;

/**
 * 音乐模块的通知栏播放服务。
 *
 * <p>播放器本身还在 {@link AudioPlayerActivity} 里（单 Activity 架构不能搬），
 * 这个服务只做三件事：</p>
 * <ul>
 *   <li>常驻一条 MediaStyle 通知，带上一首 / 播放暂停 / 下一首；</li>
 *   <li>持有 {@link MediaSessionCompat}，把耳机线控、蓝牙耳机、车机的按键
 *       转成 {@link Bridge} 回调，交给 Activity 执行；</li>
 *   <li>把当前歌词行推到会话元数据里 —— 锁屏界面显示在副标题，
 *       车机 / 蓝牙耳机按 album 字段读到的也是这一行（AVRCP 只传
 *       title / artist / album，没有单独的歌词字段）。</li>
 * </ul>
 *
 * <p>服务只负责「显示 + 转发」，没有自己的播放器，Activity 销毁时跟着停。</p>
 */
public class MusicNotificationService extends Service {

    /** 服务 → Activity 的回调，Activity 只在自己存活期间注册 */
    public interface Bridge {
        void onRemotePlay();

        void onRemotePause();

        void onRemoteNext();

        void onRemotePrevious();

        void onRemoteStop();

        void onRemoteSeek(long position);
    }

    private static final String CHANNEL_ID = "music_module_playback";
    private static final int NOTIFICATION_ID = 2001;
    private static final String ACTION_UPDATE = "com.github.tvbox.osc.music.notify.UPDATE";
    private static final String ACTION_PLAY = "com.github.tvbox.osc.music.notify.PLAY";
    private static final String ACTION_PAUSE = "com.github.tvbox.osc.music.notify.PAUSE";
    private static final String ACTION_NEXT = "com.github.tvbox.osc.music.notify.NEXT";
    private static final String ACTION_PREVIOUS = "com.github.tvbox.osc.music.notify.PREVIOUS";
    private static final String ACTION_STOP = "com.github.tvbox.osc.music.notify.STOP";

    private static final String EXTRA_TITLE = "title";
    private static final String EXTRA_ARTIST = "artist";
    private static final String EXTRA_COVER = "cover";
    private static final String EXTRA_LYRIC = "lyric";
    private static final String EXTRA_POSITION = "position";
    private static final String EXTRA_DURATION = "duration";
    private static final String EXTRA_PLAYING = "playing";

    private static MusicNotificationService instance;
    private static WeakReference<Bridge> bridgeRef;

    private MediaSessionCompat mediaSession;
    private PendingIntent contentIntent;
    private String title = "";
    private String artist = "";
    private String coverUrl = "";
    private String lyricLine = "";
    private Bitmap artwork;
    private long position;
    private long duration;
    private boolean playing;
    private CustomTarget<Bitmap> artworkTarget;

    /** Activity 在前台时注册，离开时注销；注销后按键只更新通知不做事 */
    public static void attach(Bridge bridge) {
        bridgeRef = bridge == null ? null : new WeakReference<>(bridge);
    }

    public static void detach(Bridge bridge) {
        Bridge current = bridgeRef == null ? null : bridgeRef.get();
        if (bridge == null || current == bridge) bridgeRef = null;
    }

    /**
     * 刷新通知。第一次调用会把服务拉起来进前台，之后直接更新。
     *
     * @param lyric 当前歌词行；锁屏 / 蓝牙上显示的就是它
     */
    public static void update(Context context, String title, String artist, String cover,
                              String lyric, long position, long duration, boolean playing) {
        if (context == null) return;
        Intent intent = new Intent(context, MusicNotificationService.class).setAction(ACTION_UPDATE);
        intent.putExtra(EXTRA_TITLE, title == null ? "" : title);
        intent.putExtra(EXTRA_ARTIST, artist == null ? "" : artist);
        intent.putExtra(EXTRA_COVER, cover == null ? "" : cover);
        intent.putExtra(EXTRA_LYRIC, lyric == null ? "" : lyric);
        intent.putExtra(EXTRA_POSITION, position);
        intent.putExtra(EXTRA_DURATION, duration);
        intent.putExtra(EXTRA_PLAYING, playing);
        if (instance != null) {
            instance.handleIntent(intent);
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Throwable ignored) {
            // 后台被系统限制时起不来就算了，不该因此崩掉播放页
        }
    }

    /** 退出音乐模块：通知和会话一起收掉 */
    public static void dismiss(Context context) {
        if (instance != null) {
            instance.shutdown();
        } else if (context != null) {
            context.stopService(new Intent(context, MusicNotificationService.class));
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        createChannel();
        mediaSession = new MediaSessionCompat(this, "TVBoxMusicModule");
        mediaSession.setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS
                | MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS);
        // 耳机线控 / 蓝牙按键都从这里进来
        mediaSession.setCallback(new MediaSessionCompat.Callback() {
            @Override
            public void onPlay() {
                Bridge bridge = getBridge();
                if (bridge != null) bridge.onRemotePlay();
            }

            @Override
            public void onPause() {
                Bridge bridge = getBridge();
                if (bridge != null) bridge.onRemotePause();
            }

            @Override
            public void onSkipToNext() {
                Bridge bridge = getBridge();
                if (bridge != null) bridge.onRemoteNext();
            }

            @Override
            public void onSkipToPrevious() {
                Bridge bridge = getBridge();
                if (bridge != null) bridge.onRemotePrevious();
            }

            @Override
            public void onStop() {
                Bridge bridge = getBridge();
                if (bridge != null) bridge.onRemoteStop();
            }

            @Override
            public void onSeekTo(long pos) {
                Bridge bridge = getBridge();
                if (bridge != null) bridge.onRemoteSeek(pos);
            }
        }, new Handler(Looper.getMainLooper()));
        contentIntent = buildContentIntent();
        if (contentIntent != null) mediaSession.setSessionActivity(contentIntent);
        // 没播放时也保持会话可用：耳机按一下播放键就能把歌续上
        mediaSession.setActive(true);
    }

    private PendingIntent buildContentIntent() {
        Intent intent = new Intent(this, AudioPlayerActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(this, 0, intent, flags);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) handleIntent(intent);
        else if (!playing) stopSelf();
        return START_NOT_STICKY;
    }

    private void handleIntent(Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        switch (action) {
            case ACTION_STOP:
                Bridge stopBridge = getBridge();
                if (stopBridge != null) stopBridge.onRemoteStop();
                shutdown();
                return;
            case ACTION_PLAY: {
                Bridge bridge = getBridge();
                if (bridge != null) bridge.onRemotePlay();
                return;
            }
            case ACTION_PAUSE: {
                Bridge bridge = getBridge();
                if (bridge != null) bridge.onRemotePause();
                return;
            }
            case ACTION_NEXT: {
                Bridge bridge = getBridge();
                if (bridge != null) bridge.onRemoteNext();
                return;
            }
            case ACTION_PREVIOUS: {
                Bridge bridge = getBridge();
                if (bridge != null) bridge.onRemotePrevious();
                return;
            }
            case ACTION_UPDATE: {
                title = intent.getStringExtra(EXTRA_TITLE);
                artist = intent.getStringExtra(EXTRA_ARTIST);
                lyricLine = intent.getStringExtra(EXTRA_LYRIC);
                position = intent.getLongExtra(EXTRA_POSITION, 0);
                duration = intent.getLongExtra(EXTRA_DURATION, 0);
                playing = intent.getBooleanExtra(EXTRA_PLAYING, false);
                updateArtwork(intent.getStringExtra(EXTRA_COVER));
                updateSession();
                startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
                return;
            }
            default:
        }
    }

    private void updateArtwork(String url) {
        if (TextUtils.equals(coverUrl, url)) return;
        coverUrl = url == null ? "" : url;
        artwork = null;
        if (TextUtils.isEmpty(coverUrl)) return;
        if (artworkTarget != null) Glide.with(this).clear(artworkTarget);
        artworkTarget = new CustomTarget<Bitmap>() {
            @Override
            public void onResourceReady(Bitmap resource, Transition<? super Bitmap> transition) {
                artwork = resource;
                updateSession();
                NotificationManager manager =
                        (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
            }

            @Override
            public void onLoadCleared(@Nullable android.graphics.drawable.Drawable placeholder) {
            }
        };
        try {
            Glide.with(this).asBitmap().load(coverUrl).override(256, 256).into(artworkTarget);
        } catch (Throwable ignored) {
        }
    }

    private void updateSession() {
        if (mediaSession == null) return;
        MediaMetadataCompat.Builder metadata = new MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE,
                        TextUtils.isEmpty(lyricLine) ? artist : lyricLine)
                // 车机 / 蓝牙耳机只读 title / artist / album，把歌词塞进 album，
                // 支持显示第三行的设备上就能看到当前这句词
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM,
                        TextUtils.isEmpty(lyricLine) ? artist : lyricLine);
        if (duration > 0) metadata.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration);
        if (artwork != null) metadata.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork);
        mediaSession.setMetadata(metadata.build());

        long actions = PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PAUSE
                | PlaybackStateCompat.ACTION_PLAY_PAUSE | PlaybackStateCompat.ACTION_SKIP_TO_NEXT
                | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS | PlaybackStateCompat.ACTION_SEEK_TO
                | PlaybackStateCompat.ACTION_STOP;
        mediaSession.setPlaybackState(new PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(playing ? PlaybackStateCompat.STATE_PLAYING
                                : PlaybackStateCompat.STATE_PAUSED,
                        position, playing ? 1f : 0f)
                .build());
        mediaSession.setActive(true);
    }

    private Notification buildNotification() {
        NotificationCompat.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new NotificationCompat.Builder(this, CHANNEL_ID)
                : new NotificationCompat.Builder(this);
        String subText = TextUtils.isEmpty(lyricLine) ? artist : lyricLine;
        builder.setSmallIcon(R.drawable.ic_stat_music)
                .setContentTitle(title)
                .setContentText(subText)
                .setSubText(artist)
                .setContentIntent(contentIntent)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(playing)
                .setDeleteIntent(actionIntent(ACTION_STOP))
                .setStyle(new MediaStyle()
                        .setMediaSession(mediaSession == null ? null : mediaSession.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));
        if (artwork != null) builder.setLargeIcon(artwork);
        builder.addAction(new NotificationCompat.Action(R.drawable.exo_icon_previous, "上一首",
                actionIntent(ACTION_PREVIOUS)));
        builder.addAction(new NotificationCompat.Action(
                playing ? R.drawable.exo_icon_pause : R.drawable.exo_icon_play,
                playing ? "暂停" : "播放",
                actionIntent(playing ? ACTION_PAUSE : ACTION_PLAY)));
        builder.addAction(new NotificationCompat.Action(R.drawable.exo_icon_next, "下一首",
                actionIntent(ACTION_NEXT)));
        return builder.build();
    }

    private PendingIntent actionIntent(String action) {
        Intent intent = new Intent(this, MusicNotificationService.class).setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getService(this, action.hashCode(), intent, flags);
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "音乐播放控制",
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("音乐模块的通知栏与锁屏控制");
        channel.setShowBadge(false);
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.createNotificationChannel(channel);
    }

    private Bridge getBridge() {
        return bridgeRef == null ? null : bridgeRef.get();
    }

    private void shutdown() {
        playing = false;
        if (artworkTarget != null) {
            try {
                Glide.with(this).clear(artworkTarget);
            } catch (Throwable ignored) {
            }
        }
        if (mediaSession != null) {
            mediaSession.setActive(false);
            mediaSession.release();
            mediaSession = null;
        }
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
