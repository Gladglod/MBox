package com.github.tvbox.osc.ui.fragment;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DiffUtil;

import com.github.catvod.crawler.Spider;
import com.google.gson.JsonObject;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.api.DanmakuApi;
import com.github.tvbox.osc.base.App;
import com.github.tvbox.osc.base.BaseLazyFragment;
import com.github.tvbox.osc.bean.ParseBean;
import com.github.tvbox.osc.bean.SourceBean;
import com.github.tvbox.osc.bean.Subtitle;
import com.github.tvbox.osc.bean.VodInfo;
import com.github.tvbox.osc.cache.CacheManager;
import com.github.tvbox.osc.dlna.CastVideo;
import com.github.tvbox.osc.event.RefreshEvent;
import com.github.tvbox.osc.player.ExoPlayer;
import com.github.tvbox.osc.player.FloatPlayWindow;
import com.github.tvbox.osc.player.IjkMediaPlayer;
import com.github.tvbox.osc.player.MyVideoView;
import com.github.tvbox.osc.player.MusicPlaybackService;
import com.github.tvbox.osc.player.PipHelper;
import com.github.tvbox.osc.player.TrackInfo;
import com.github.tvbox.osc.player.TrackInfoBean;
import com.github.tvbox.osc.player.controller.VodController;
import com.github.tvbox.osc.player.danmu.DanmuLoadController;
import com.github.tvbox.osc.server.ControlManager;
import com.github.tvbox.osc.ui.adapter.SelectDialogAdapter;
import com.github.tvbox.osc.ui.activity.DetailActivity;
import com.github.tvbox.osc.ui.dialog.CastDeviceDialog;
import com.github.tvbox.osc.ui.dialog.DanmuSettingDialog;
import com.github.tvbox.osc.ui.dialog.EpisodeDialog;
import com.github.tvbox.osc.ui.dialog.SearchDanmuDialog;
import com.github.tvbox.osc.ui.dialog.SearchSubtitleDialog;
import com.github.tvbox.osc.ui.dialog.SelectDialog;
import com.github.tvbox.osc.ui.dialog.TipDialog;
import com.github.tvbox.osc.ui.dialog.SubtitleDialog;
import com.github.tvbox.osc.util.AdBlocker;
import com.github.tvbox.osc.util.DefaultConfig;
import com.github.tvbox.osc.util.FileUtils;
import com.github.tvbox.osc.util.GlassActionTip;
import com.github.tvbox.osc.util.GlassTip;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.ImgUtil;
import com.github.tvbox.osc.util.IntroSkipHelper;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.MD5;
import com.github.tvbox.osc.util.PlayerHelper;
import com.github.tvbox.osc.util.SubtitleHelper;
import com.github.tvbox.osc.util.VideoParseRuler;
import com.github.tvbox.osc.util.XWalkUtils;
import com.github.tvbox.osc.util.parser.SuperParse;
import com.github.tvbox.osc.util.thunder.Jianpian;
import com.github.tvbox.osc.util.thunder.Thunder;
import com.github.tvbox.osc.viewmodel.SourceViewModel;
import com.lzy.okgo.OkGo;
import com.lzy.okgo.callback.AbsCallback;
import com.lzy.okgo.model.HttpHeaders;
import com.lzy.okgo.model.Response;
import com.obsez.android.lib.filechooser.ChooserDialog;
import com.orhanobut.hawk.Hawk;
import androidx.media3.common.text.Cue;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;
import org.jetbrains.annotations.NotNull;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.xwalk.core.XWalkJavascriptResult;
import org.xwalk.core.XWalkResourceClient;
import org.xwalk.core.XWalkSettings;
import org.xwalk.core.XWalkUIClient;
import org.xwalk.core.XWalkView;
import org.xwalk.core.XWalkWebResourceRequest;
import org.xwalk.core.XWalkWebResourceResponse;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.io.File;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import me.jessyan.autosize.AutoSize;
import master.flame.danmaku.ui.widget.DanmakuView;
import tv.danmaku.ijk.media.player.IMediaPlayer;
import tv.danmaku.ijk.media.player.IjkTimedText;
import xyz.doikki.videoplayer.player.AbstractPlayer;
import xyz.doikki.videoplayer.player.ProgressManager;
import xyz.doikki.videoplayer.player.VideoView;

public class PlayFragment extends BaseLazyFragment implements FloatPlayWindow.Owner {
    private static final int MSG_PARSE_TIMEOUT = 100;
    private static final int MSG_RESOLVE_PLAY_URL_TIMEOUT = 101;
    private static final int MSG_SWITCH_LINE_PLAY_TIMEOUT = 102;
    private static final long RESOLVE_PLAY_URL_TIMEOUT_MS = 15 * 1000L;
    private static final long SWITCH_LINE_PLAY_TIMEOUT_MS = 20 * 1000L;
    private MyVideoView mVideoView;
    private TextView mPlayLoadTip;
    private ImageView mPlayLoadErr;
    private ProgressBar mPlayLoading;
    private VodController mController;
    private SourceViewModel sourceViewModel;
    private Observer<JSONObject> playResultObserver;
    private JSONObject qualityResult;
    private Handler mHandler;
    private boolean exitingPreview = false;
    private boolean audioPlayback;
    /** 用户在播放设置里打开的「后台音频」：关闭视频轨解码、熄屏继续播放 */
    private boolean audioOnlyRequested;
    /** 视轨是否已按后台音频模式关闭，换集 / 重播后要重新应用 */
    private boolean audioOnlyTrackApplied;
    /** 定时暂停到期时间（elapsedRealtime），0 表示未设置；与 HawkConfig 持久化同步 */
    private long sleepTimerEnd;
    private final Handler sleepTimerHandler = new Handler(Looper.getMainLooper());
    private final Runnable sleepTimerTick = this::onSleepTimerTick;
    /** 后台到期时不能弹窗，回到前台后再提醒 */
    private boolean sleepTimerWarningPending;
    private boolean switchingPlayback;
    private boolean reusePlayerOnSwitch;
    private boolean releasePlayerOnSwitch;
    private boolean previewMode;
    /** 系统 PiP 进行中（DetailActivity.onPictureInPictureModeChanged 转发） */
    private boolean pipModeActive;
    /* —— 系统 PiP 内的轻量控件层：轻点画面呼出 播放/暂停，再次轻点或超时自动消失 —— */
    private static final long PIP_CONTROLS_AUTO_HIDE_MS = 3500L;
    private FrameLayout pipOverlay;
    private LinearLayout pipControlRow;
    private ImageView pipPlayBtn;
    private final Handler pipOverlayHandler = new Handler(Looper.getMainLooper());
    private final Runnable pipOverlayAutoHide = new Runnable() {
        @Override
        public void run() {
            hidePipControls();
        }
    };
    private String playLyric;
    private String lyricCacheKey;
    private String playArtwork;
    private DanmakuView mDanmuView;
    private DanmuLoadController danmuLoadController;
    /** 片头片尾自动跳过（联网数据库），在 init 里挂到 mVideoView 上 */
    private IntroSkipHelper introSkipHelper;
    /** 每一集只提示一次「起播跳过片头」，避免多次回调重复弹胶囊 */
    private final Set<String> introResumeTipShown = new HashSet<>();
    /** 已点按撤销的片头跳过：本集后续起播不再按 st 跳片头 */
    private final Set<String> introSkipUndone = new HashSet<>();
    /** 起播跳过片头的待弹提示：等视频真正进入已播放状态再显示 */
    private String pendingIntroSkipKey;
    private long pendingIntroSkipFromPos;
    private final List<Cue> exoCues = new ArrayList<>();
    private boolean exoInternalSubtitle;

    @Override
    protected int getLayoutResID() {
        return R.layout.activity_play;
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void refresh(RefreshEvent event) {
        if (event.type == RefreshEvent.TYPE_SUBTITLE_SIZE_CHANGE) {
            mController.mSubtitleView.setTextSize((int) event.obj);
        }
        if (event.type == RefreshEvent.TYPE_SET_DANMU_SETTINGS) {
            setDanmuViewSettings(event.obj instanceof Boolean && (Boolean) event.obj);
        } else if (event.type == RefreshEvent.TYPE_DANMU_REFRESH) {
            checkDanmu(event.obj instanceof String ? (String) event.obj : "");
        }
    }

    @Override
    protected void init() {
        initView();
        initDanmuView();
        initViewModel();
        initData();
    }

    private void initDanmuView() {
        mDanmuView = findViewById(R.id.danmaku);
        danmuLoadController = new DanmuLoadController(mVideoView, mController, mDanmuView);
        // 弹幕层尺寸就绪后补一次启动：真机上视频/布局就绪晚于弹幕准备时，
        // 弹幕会停在"已准备但未开始"的状态，表现为一条都不显示。
        mDanmuView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left > 0 && bottom - top > 0 && danmuLoadController != null) {
                danmuLoadController.onViewSizeChanged();
            }
        });
    }

    private void setDanmuViewSettings(boolean reload) {
        if (danmuLoadController != null) danmuLoadController.applySettings(reload);
    }

    private void checkDanmu(String danmu) {
        checkDanmu(danmu, (DanmuLoadController.LoadCallback) null);
    }

    /** 带展示名的版本：搜索框里选中的那条弹幕名，供「当前弹幕：xxx」显示用 */
    private void checkDanmu(String danmu, String displayName) {
        if (danmuLoadController != null) {
            VodInfo.VodSeries series = mVodInfo == null ? null : getCurrentSeries(mVodInfo.playFlag, mVodInfo.playIndex);
            danmuLoadController.check(danmu, mVodInfo == null ? "" : mVodInfo.name, series == null ? "" : series.name, displayName, null);
        }
    }

    /** 打开「在线弹幕」搜索对话框（播放器设置抽屉里的「更换」） */
    private void openDanmuSearch() {
        if (!isAdded()) return;
        SearchDanmuDialog searchDanmuDialog = new SearchDanmuDialog(requireContext());
        // 未全屏（详情页内嵌预览）时弹幕对话框缩到 2/3 高并贴底，不遮挡视频预览区
        searchDanmuDialog.setCompactMode(previewMode);
        // 输入框上方的「当前弹幕」状态条：显示实际挂载的弹幕，并可一键卸载
        searchDanmuDialog.setDanmuProvider(new SearchDanmuDialog.DanmuProvider() {
            @Override
            public String getLoadedDanmuName() {
                return danmuLoadController == null ? "" : danmuLoadController.getDanmuDisplayName();
            }

            @Override
            public void unloadDanmu() {
                if (danmuLoadController != null) danmuLoadController.reset();
            }
        });
        searchDanmuDialog.setDanmuLoader(new SearchDanmuDialog.DanmuLoader() {
            @Override
            public void loadDanmu(String danmu, String name) {
                if (!isAdded()) return;
                checkDanmu(danmu, name);
            }
        });
        VodInfo.VodSeries series = mVodInfo == null ? null : getCurrentSeries(mVodInfo.playFlag, mVodInfo.playIndex);
        searchDanmuDialog.setEpisode(series == null ? "" : series.name);
        searchDanmuDialog.setSearchWord(mVodInfo == null ? "" : mVodInfo.name);
        searchDanmuDialog.show();
    }

    private void checkDanmu(String danmu, DanmuLoadController.LoadCallback callback) {
        if (danmuLoadController != null) {
            VodInfo.VodSeries series = mVodInfo == null ? null : getCurrentSeries(mVodInfo.playFlag, mVodInfo.playIndex);
            // 自动加载（片源 danmaku 字段 / 自动搜索命中）成功后弹富玻璃提示；
            // 空串是「清空弹幕」，不算成功也不提示
            danmuLoadController.check(danmu, mVodInfo == null ? "" : mVodInfo.name, series == null ? "" : series.name, "",
                    callback, TextUtils.isEmpty(danmu) ? null : this::showDanmuAutoLoadedTip);
        }
    }

    private String lastDanmuTipKey;
    private long lastDanmuTipAt;

    /** 自动加载弹幕挂载成功后的富玻璃提示：图标 + 「弹幕加载成功」+ 剧名·集名 */
    private void showDanmuAutoLoadedTip() {
        if (!isAdded()) return;
        if (Hawk.get(HawkConfig.SUPPRESS_PLAY_TIPS, false)) return;
        VodInfo.VodSeries series = mVodInfo == null ? null : getCurrentSeries(mVodInfo.playFlag, mVodInfo.playIndex);
        StringBuilder subtitle = new StringBuilder();
        if (mVodInfo != null && !TextUtils.isEmpty(mVodInfo.name)) subtitle.append(mVodInfo.name);
        if (series != null && !TextUtils.isEmpty(series.name)) {
            if (subtitle.length() > 0) subtitle.append(" · ");
            subtitle.append(series.name);
        }
        String tipKey = progressKey + "|" + subtitle;
        long now = SystemClock.uptimeMillis();
        if (tipKey.equals(lastDanmuTipKey) && now - lastDanmuTipAt <= 10_000L) return;
        lastDanmuTipKey = tipKey;
        lastDanmuTipAt = now;
        GlassTip.showRich(requireContext(), R.drawable.ic_mine_danmu, "弹幕加载成功", subtitle);
    }

    private void startDanmuIfReady() {
        if (danmuLoadController != null) danmuLoadController.startIfReady();
    }

    private void resetDanmuState() {
        if (danmuLoadController != null) danmuLoadController.reset();
    }

    private void reloadDanmuForPlayback() {
        if (danmuLoadController != null) danmuLoadController.reloadForPlayback();
    }

    public long getSavedProgress(String url) {
        int st = 0;
        try {
            st = mVodPlayerCfg.getInt("st");
        } catch (JSONException e) {
            e.printStackTrace();
        }
        long skip = st * 1000L;
        String cacheKey = MD5.string2MD5(url);
        // 本集已撤销过片头跳过：不再按 st 起播跳转，回到剧集开始
        if (introSkipUndone.contains(cacheKey)) return 0L;
        Object theCache = CacheManager.getCache(cacheKey);
        long rec = 0;
        if (theCache instanceof Long) {
            rec = (Long) theCache;
        } else if (theCache instanceof String) {
            try {
                rec = Long.parseLong((String) theCache);
            } catch (NumberFormatException e) {
                LOG.i("echo-String value is not a valid long.");
            }
        } else if (theCache != null) {
            LOG.i("echo-Value cannot be converted to long.");
        }
        long effective = Math.max(rec, skip);
        // 起播按 st 跳过片头：先记下待弹提示，等视频真正开始播放再显示
        if (skip > 0 && effective > rec && url.equals(progressKey)
                && introResumeTipShown.add(cacheKey)) {
            pendingIntroSkipKey = cacheKey;
            pendingIntroSkipFromPos = 0L; // 起播跳过时撤销应回到剧集开始
        }
        return effective;
    }

    /** 视频进入已播放状态后，兑现起播跳过片头的待弹提示 */
    private void flushPendingIntroSkipTip() {
        if (pendingIntroSkipKey == null || progressKey == null) return;
        String currentKey = MD5.string2MD5(progressKey);
        if (!pendingIntroSkipKey.equals(currentKey)) {
            pendingIntroSkipKey = null;
            return;
        }
        long fromPos = pendingIntroSkipFromPos;
        pendingIntroSkipKey = null;
        pendingIntroSkipFromPos = 0L;
        showIntroSkipTip(fromPos);
    }

    /** 片头跳过后的玻璃动作胶囊：点按撤销，回到跳过前的位置 */
    private void showIntroSkipTip(final long fromPos) {
        if (!isAdded()) return;
        GlassActionTip.show(mContext, "已跳过片头 · 点按撤销", new Runnable() {
            @Override
            public void run() {
                if (introSkipHelper != null) introSkipHelper.markIntroDone();
                // 本集后续起播/重试都不要再按 st 跳过片头
                String key = MD5.string2MD5(progressKey == null ? "" : progressKey);
                introSkipUndone.add(key);
                CacheManager.delete(key, 0);
                if (mVideoView != null) {
                    LOG.i("echo-intro 撤销片头跳过: seekTo " + Math.max(0, fromPos) + "ms");
                    mVideoView.seekTo(Math.max(0, fromPos));
                }
            }
        }, mVideoView);
    }

    private void initView() {
        EventBus.getDefault().register(this);
        mHandler = new Handler(new Handler.Callback() {
            @Override
            public boolean handleMessage(@NonNull Message msg) {
                switch (msg.what) {
                    case MSG_PARSE_TIMEOUT:
                        stopParse();
                        errorWithRetry("嗅探错误", false);
                        break;
                    case MSG_RESOLVE_PLAY_URL_TIMEOUT:
                        handleResolvePlayUrlTimeout();
                        break;
                    case MSG_SWITCH_LINE_PLAY_TIMEOUT:
                        handleSwitchLinePlayTimeout();
                        break;
                }
                return false;
            }
        });
        mVideoView = findViewById(R.id.mVideoView);
        mPlayLoadTip = findViewById(R.id.play_load_tip);
        mPlayLoading = findViewById(R.id.play_loading);
        mPlayLoadErr = findViewById(R.id.play_load_error);
        mController = new VodController(requireContext());
        View.OnTouchListener passThroughTouch = new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                return mController != null && mController.onTouchEvent(event);
            }
        };
        mPlayLoadTip.setOnTouchListener(passThroughTouch);
        mPlayLoadErr.setOnTouchListener(passThroughTouch);
        mController.mLyricView.setTextSize(previewMode ? 16 : 24);
        mController.setCanChangePosition(true);
        mController.setEnableInNormal(true);
        mController.setGestureEnabled(true);
        ProgressManager progressManager = new ProgressManager() {
            @Override
            public void saveProgress(String url, long progress) {
                CacheManager.save(MD5.string2MD5(url), progress);
                if (webPlayUrl != null && progress > 0) {
                    markPlaybackStarted();
                    hideTipOnUiThread();
                }
            }

            @Override
            public long getSavedProgress(String url) {
                return PlayFragment.this.getSavedProgress(url);
            }
        };
        mVideoView.setProgressManager(progressManager);
        mVideoView.addOnStateChangeListener(new VideoView.SimpleOnStateChangeListener() {
            @Override
            public void onPlayStateChanged(int playState) {
                if (webPlayUrl != null && isStartedPlayState(playState)) {
                    markPlaybackStarted();
                    hideTipOnUiThread();
                    // 视频真正就绪后再弹「已跳过片头 · 点按撤销」，避免画面还没出来就提示
                    flushPendingIntroSkipTip();
                }
                if (playState == VideoView.STATE_PREPARING) {
                    // 换集 / 重播会新建渲染层和视轨状态，后台音频模式下要重新应用
                    audioOnlyTrackApplied = false;
                    mVideoView.setRenderViewVisible(!audioOnlyRequested);
                }
                if (switchingPlayback) {
                    if (playState == VideoView.STATE_PLAYBACK_COMPLETED) {
                        LOG.i("echo-music keep session while resolving next episode");
                        return;
                    } else if (playState == VideoView.STATE_ERROR) {
                        switchingPlayback = false;
                        audioPlayback = false;
                    } else if (isStartedPlayState(playState)) {
                        Boolean audioOnly = getAudioOnlyPlayback();
                        if (audioOnly != null) {
                            switchingPlayback = false;
                            audioPlayback = audioOnly;
                        }
                    }
                }
                if (!switchingPlayback) updateMusicSession();
                // 后台音频开关可能在播放开始前就打开；换集 / 重播后也要重新关掉视频轨
                if (audioOnlyRequested && !audioOnlyTrackApplied && isStartedPlayState(playState)) {
                    applyAudioOnlyTrack(true);
                    updateMusicSession();
                }
                startDanmuIfReady();
                // PiP 中视频源切换 / 宽高变化 → 同步系统 PiP 画面比例（六.4 宽高正确上报）
                if (pipModeActive && isStartedPlayState(playState)) {
                    PipHelper.updateParams(getActivity(), currentVideoRatio());
                }
                // 自动画中画（Android 12+）：非 PiP 状态下随播放状态同步 autoEnter——
                // 播放中滑回桌面自动进 PiP；暂停/出错时关闭，不把冻结画面顶进小窗
                if (!pipModeActive && !floatMode && isStartedPlayState(playState)) {
                    PipHelper.syncAutoEnterParams(getActivity(), currentVideoRatio(),
                            playState == VideoView.STATE_PLAYING);
                }
                // 把真实视频比例提前告诉宿主，用于调整系统 PiP 的 keep-clear 避让区，
                // 让 PiP 入场时就被推到屏幕顶部（Android 14+）
                if (!pipModeActive && !floatMode && isStartedPlayState(playState)) {
                    try {
                        Activity act = getActivity();
                        if (act instanceof DetailActivity) {
                            ((DetailActivity) act).setPipVideoRatio(currentVideoRatio());
                        }
                    } catch (Throwable ignore) {
                    }
                }
                if (pipControlRow != null && pipControlRow.getVisibility() == View.VISIBLE) {
                    updatePipOverlayIcon();
                }
            }
        });
        mController.setListener(new VodController.VodControlListener() {
            @Override
            public void showDanmuSetting() {
                DanmuSettingDialog dialog = new DanmuSettingDialog(requireContext());
                dialog.setDanmuSearchListener(new DanmuSettingDialog.DanmuSearchListener() {
                    @Override
                    public void openSearchDanmuDialog() {
                        PlayFragment.this.openDanmuSearch();
                    }
                });
                dialog.show();
            }

            @Override
            public void openSearchDanmuDialog() {
                PlayFragment.this.openDanmuSearch();
            }

            @Override
            public void setSleepTimerMinutes(int minutes) {
                PlayFragment.this.setSleepTimer(minutes * 60_000L);
            }

            @Override
            public void setCustomSleepTimerMinutes(String minutes) {
                PlayFragment.this.setCustomSleepTimer(minutes);
            }

            @Override
            public void toggleBackgroundAudio() {
                PlayFragment.this.setBackgroundAudio(!audioOnlyRequested);
            }

            @Override
            public void exitFullScreen() {
                Activity activity = getActivity();
                if (activity instanceof DetailActivity) {
                    ((DetailActivity) activity).exitFullPreview();
                }
            }

            @Override
            public void enterFullScreen() {
                Activity activity = getActivity();
                if (activity instanceof DetailActivity) {
                    ((DetailActivity) activity).enterFullPreview();
                }
            }

            @Override
            public void onControlsVisibilityChanged(boolean visible) {
                Activity activity = getActivity();
                if (activity instanceof DetailActivity) {
                    ((DetailActivity) activity).setPreviewBlockVisible(!visible);
                }
            }

            @Override
            public boolean toggleDanmu() {
                return danmuLoadController != null && danmuLoadController.toggle();
            }

            @Override
            public void searchDanmuUi(boolean longClick) {
                VodInfo.VodSeries series = mVodInfo == null ? null : getCurrentSeries(mVodInfo.playFlag, mVodInfo.playIndex);
                ApiConfig.get().searchDanmuUi(mVodInfo == null ? "" : mVodInfo.name, series == null ? "" : series.name, longClick);
            }

            @Override
            public void playNext(boolean rmProgress) {
                String preProgressKey = progressKey;
                PlayFragment.this.playNext(rmProgress);
                if (rmProgress && preProgressKey != null)
                    CacheManager.delete(MD5.string2MD5(preProgressKey), 0);
            }

            @Override
            public void playPre() {
                PlayFragment.this.playPrevious();
            }

            @Override
            public void showEpisodeDialog() {
                PlayFragment.this.showEpisodeDialog();
            }

            @Override
            public void changeParse(ParseBean pb) {
                autoRetryCount = 0;
                hasAutoSwitchedPlayer = false;
                triedLineFlags.clear();
                doParse(pb);
            }

            @Override
            public void updatePlayerCfg() {
                mVodInfo.playerCfg = mVodPlayerCfg.toString();
                EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_REFRESH, mVodPlayerCfg));
            }

            @Override
            public void replay(boolean replay) {
                autoRetryCount = 0;
                hasAutoSwitchedPlayer = false;
                triedLineFlags.clear();
                if(replay){
                    play(true);
                }else {
                    reloadDanmuForPlayback();
                    if(webPlayUrl!=null && !webPlayUrl.isEmpty()) {
                        stopParse();
                        initParseLoadFound();
                        if(mVideoView!=null) mVideoView.release();
                        goPlayUrl(webPlayUrl,webHeaderMap);
                    }else {
                        play(false);
                    }
                }
            }

            @Override
            public void errReplay() {
                errorWithRetry("视频播放出错", false);
            }

            @Override
            public void selectSubtitle() {
                try {
                    selectMySubtitle();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }

            @Override
            public void selectAudioTrack() {
                selectMyAudioTrack();
            }

            @Override
            public void selectVideoTrack() {
                selectMyVideoTrack();
            }

            @Override
            public void prepared() {
                initSubtitleView();
                if (mVideoView != null) mVideoView.prepared();
                startDanmuIfReady();
            }
            @Override
            public void startPlayUrl(String url, HashMap<String, String> headers) {
                if (!TextUtils.isEmpty(m3u8SourceUrl) && !isM3u8ProxyUrl(url)) clearM3u8ProxyUrl();
                goPlayUrl(url, headers);
            }

            @Override
            public void onM3u8ProxyUrl(String proxyUrl, String sourceUrl) {
                m3u8ProxyUrl = proxyUrl;
                m3u8SourceUrl = sourceUrl;
            }

            @Override
            public void clickCast() {
                showCastDialog();
            }

            @Override
            public void setAllowSwitchPlayer(boolean isAllow){allowSwitchPlayer=isAllow;}

            @Override
            public void enterFloatPlayback() {
                PlayFragment.this.enterFloatPlayback();
            }
        });
        mVideoView.setVideoController(mController);
        setupIntroSkip();
        restorePlaybackPreferences();
    }

    /**
     * 片头片尾自动跳过：helper 自带播放状态监听与进度轮询，
     * 片尾没有结束点时回调这里走「下一集」（与手动 et 同一套逻辑）。
     */
    private void setupIntroSkip() {
        introSkipHelper = new IntroSkipHelper();
        introSkipHelper.setListener(new IntroSkipHelper.Listener() {
            @Override
            public void onSkipCreditsToEnd() {
                playNext(true);
            }

            @Override
            public void onIntroSkipped(final long fromPos) {
                // 贴着视频画面右下角的玻璃动作胶囊：5 秒内可点按撤销本次片头跳过
                showIntroSkipTip(fromPos);
            }
        });
        // API 取到的节点写进播放器片头片尾配置（st/et）：抽屉按钮同步显示、可手动微调
        introSkipHelper.setConfigHook(new IntroSkipHelper.ConfigHook() {
            @Override
            public int applyIntroOutro(int introSec, int creditsCountdownSec) {
                return applyIntroSkipConfig(introSec, creditsCountdownSec);
            }
        });
        introSkipHelper.attach(mVideoView);
    }

    /**
     * 把数据库解析到的片头 / 片尾节点并入播放器配置：
     * st = 片头结束点（秒），et = 片尾倒数秒数；只补空值，不动用户手动设过的数。
     * 写入后刷新控制器按钮显示，并持久化到本片的 playerCfg（下次进本集直接生效）。
     *
     * @return 最终生效的 et 值（0 表示片尾未接管）
     */
    private int applyIntroSkipConfig(int introSec, int creditsCountdownSec) {
        if (mVodPlayerCfg == null || mVodInfo == null) return 0;
        int et = 0;
        try {
            boolean changed = false;
            if (introSec > 0 && mVodPlayerCfg.optInt("st", 0) == 0) {
                mVodPlayerCfg.put("st", introSec);
                changed = true;
            }
            if (creditsCountdownSec > 0 && mVodPlayerCfg.optInt("et", 0) == 0) {
                mVodPlayerCfg.put("et", creditsCountdownSec);
                changed = true;
            }
            if (changed) {
                mController.setPlayerConfig(mVodPlayerCfg);
                mVodInfo.playerCfg = mVodPlayerCfg.toString();
                EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_REFRESH, mVodPlayerCfg));
            }
            et = mVodPlayerCfg.optInt("et", 0);
        } catch (Throwable ignored) {
        }
        return et;
    }

    /** 换集后预取本集的片头片尾数据（内部有缓存与序号保护，重复调用安全） */
    private void prepareIntroSkip() {
        introResumeTipShown.clear();
        introSkipUndone.clear();
        pendingIntroSkipKey = null;
        pendingIntroSkipFromPos = 0L;
        if (introSkipHelper == null || mVodInfo == null || mVideoView == null) {
            LOG.i("echo-intro prepare 跳过: helper=" + (introSkipHelper == null ? "null" : "ok")
                    + ", mVodInfo=" + (mVodInfo == null ? "null" : "ok")
                    + ", mVideoView=" + (mVideoView == null ? "null" : "ok"));
            return;
        }
        try {
            // 外部播放器（MX/VLC 等）不经过 mVideoView，跳过查询省流量
            if (mVodPlayerCfg != null && mVodPlayerCfg.optInt("pl", 0) >= 10) {
                LOG.i("echo-intro prepare 跳过: 外部播放器 pl=" + mVodPlayerCfg.optInt("pl", 0));
                return;
            }
        } catch (Throwable ignored) {
        }
        VodInfo.VodSeries series = null;
        try {
            series = mVodInfo.seriesMap.get(mVodInfo.playFlag).get(mVodInfo.playIndex);
        } catch (Throwable ignored) {
        }
        boolean manualCredits = false;
        try {
            manualCredits = mVodPlayerCfg != null && mVodPlayerCfg.optInt("et", 0) > 0;
        } catch (Throwable ignored) {
        }
        int season = IntroSkipHelper.guessSeason(mVodInfo);
        int episode = IntroSkipHelper.guessEpisode(series == null ? null : series.name, mVodInfo.playIndex);
        boolean isMovie = IntroSkipHelper.guessMovie(mVodInfo);
        LOG.i("echo-intro prepare: 片名=" + (mVodInfo.name == null ? "" : mVodInfo.name)
                + ", 年份=" + mVodInfo.year
                + ", 季=" + season + ", 集=" + episode
                + ", isMovie=" + isMovie
                + ", 手动Et=" + manualCredits
                + ", 集名=" + (series == null || series.name == null ? "null" : series.name));
        introSkipHelper.onEpisodeStart(
                mVodInfo.name == null ? "" : mVodInfo.name,
                mVodInfo.year,
                isMovie,
                season,
                episode,
                manualCredits);
    }

    private void showCastDialog() {
        if (TextUtils.isEmpty(webPlayUrl)) {
            GlassTip.show(mContext, "暂无可投屏播放地址");
            return;
        }
        HashMap<String, String> headers = webHeaderMap == null ? null : new HashMap<>(webHeaderMap);
        CastVideo video = new CastVideo(getCastUrl(webPlayUrl), getCastTitle(), headers, getCastPosition());
        CastDeviceDialog dialog = new CastDeviceDialog(requireActivity(), video);
        dialog.setOnCastListener(new CastDeviceDialog.OnCastListener() {
            @Override
            public void onCastSuccess() {
                if (mVideoView != null) mVideoView.pause();
            }

            @Override
            public void onCastFailed() {
            }
        });
        dialog.show();
    }

    private String getCastTitle() {
        if (mVodInfo == null) return "TVBox";
        try {
            VodInfo.VodSeries series = mVodInfo.seriesMap.get(mVodInfo.playFlag).get(mVodInfo.playIndex);
            return mVodInfo.name + " " + series.name;
        } catch (Exception e) {
            return TextUtils.isEmpty(mVodInfo.name) ? "TVBox" : mVodInfo.name;
        }
    }

    private long getCastPosition() {
        try {
            return mVideoView == null ? 0 : mVideoView.getCurrentPosition();
        } catch (Exception e) {
            return 0;
        }
    }

    private String getCastUrl(String url) {
        if (TextUtils.isEmpty(url)) return url;
        if (isM3u8ProxyUrl(url) && !TextUtils.isEmpty(m3u8SourceUrl)) return m3u8SourceUrl;
        String local = ControlManager.get().getAddress(true);
        String server = ControlManager.get().getAddress(false);
        if (!TextUtils.isEmpty(local) && !TextUtils.isEmpty(server) && url.startsWith(local)) {
            return server + url.substring(local.length());
        }
        return url;
    }

    private boolean isM3u8ProxyUrl(String url) {
        return !TextUtils.isEmpty(m3u8ProxyUrl) && url.equals(m3u8ProxyUrl);
    }

    private void clearM3u8ProxyUrl() {
        m3u8ProxyUrl = null;
        m3u8SourceUrl = null;
    }

    //设置字幕
    void setSubtitle(String path) {
        if (path != null && path .length() > 0) {
            hideExoInternalSubtitle();
            // 设置字幕
            mController.mSubtitleView.setVisibility(View.GONE);
            mController.mSubtitleView.setSubtitlePath(path);
            mController.mSubtitleView.setVisibility(View.VISIBLE);
        }
    }

    void selectMySubtitle() throws Exception {
        SubtitleDialog subtitleDialog = new SubtitleDialog(getActivity());
        AbstractPlayer mediaPlayer = mVideoView.getMediaPlayer();
        boolean hasInternal = mController.mSubtitleView.hasInternal || hasExoInternalSubtitle(mediaPlayer);
        if (hasInternal) {
            subtitleDialog.selectInternal.setVisibility(View.VISIBLE);
        } else {
            subtitleDialog.selectInternal.setVisibility(View.GONE);
        }
        subtitleDialog.setExoInternalSubtitle(mediaPlayer instanceof ExoPlayer && exoInternalSubtitle);
        subtitleDialog.setSubtitleViewListener(new SubtitleDialog.SubtitleViewListener() {
            @Override
            public void setTextSize(int size) {
                mController.mSubtitleView.setTextSize(size);
            }
            @Override
            public void setSubtitleDelay(int milliseconds) {
                if (mediaPlayer instanceof ExoPlayer && exoInternalSubtitle) {
                    ((ExoPlayer) mediaPlayer).setInternalSubtitleDelay(SubtitleHelper.getTimeDelay());
                } else {
                    mController.mSubtitleView.setSubtitleDelay(milliseconds);
                }
            }
            @Override
            public void selectInternalSubtitle() {
                selectMyInternalSubtitle();
            }
            @Override
            public void setTextStyle(int style) {
                setSubtitleViewTextStyle(style);
            }

            @Override
            public void setSubtitleScale(int scale) {
                if (mediaPlayer instanceof ExoPlayer && exoInternalSubtitle) {
                    applyExoSubtitleSettings();
                }
            }

            @Override
            public void moveSubtitle(float offset) {
                if (mediaPlayer instanceof ExoPlayer && exoInternalSubtitle) {
                    applyExoSubtitleSettings();
                }
            }
        });
        subtitleDialog.setSearchSubtitleListener(new SubtitleDialog.SearchSubtitleListener() {
            @Override
            public void openSearchSubtitleDialog() {
                SearchSubtitleDialog searchSubtitleDialog = new SearchSubtitleDialog(getActivity());
                searchSubtitleDialog.setSubtitleLoader(new SearchSubtitleDialog.SubtitleLoader() {
                    @Override
                    public void loadSubtitle(Subtitle subtitle) {
                        if (!isAdded()) return;
                        requireActivity().runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                String zimuUrl = subtitle.getUrl();
                                LOG.i("echo-Remote Subtitle Url: " + zimuUrl);
                                setSubtitle(zimuUrl);//设置字幕
                                searchSubtitleDialog.dismiss();
                            }
                        });
                    }
                });
                if(mVodInfo.playFlag.contains("Ali")||mVodInfo.playFlag.contains("parse")){
                    searchSubtitleDialog.setSearchWord(mVodInfo.playNote);
                }else {
                    searchSubtitleDialog.setSearchWord(mVodInfo.name);
                }
                searchSubtitleDialog.show();
            }
        });
        subtitleDialog.setLocalFileChooserListener(new SubtitleDialog.LocalFileChooserListener() {
            @Override
            public void openLocalFileChooserDialog() {
                new ChooserDialog(getActivity())
                        .withFilter(false, false, "srt", "ass", "scc", "stl", "ttml")
                        .withStartFile("/storage/emulated/0/Download")
                        .withChosenListener(new ChooserDialog.Result() {
                            @Override
                            public void onChoosePath(String path, File pathFile) {
                                LOG.i("echo-Local Subtitle Path: " + path);
                                setSubtitle(path);//设置字幕
                            }
                        })
                        .build()
                        .show();
            }
        });
        subtitleDialog.show();
    }

    @SuppressLint("UseCompatLoadingForColorStateLists")
    void setSubtitleViewTextStyle(int style) {
        if (style == 0) {
            mController.mSubtitleView.setTextColor(getContext().getResources().getColorStateList(R.color.color_FFFFFF));
        } else if (style == 1) {
            mController.mSubtitleView.setTextColor(getContext().getResources().getColorStateList(R.color.color_FFB6C1));
        }
    }

    private boolean isSameTrack(TrackInfoBean left, TrackInfoBean right) {
        return left.renderId == right.renderId
                && left.trackGroupId == right.trackGroupId
                && left.trackId == right.trackId;
    }

    void selectMyAudioTrack() {
        AbstractPlayer mediaPlayer = mVideoView.getMediaPlayer();
        TrackInfo trackInfo = null;
        if (mediaPlayer instanceof IjkMediaPlayer) {
            trackInfo = ((IjkMediaPlayer)mediaPlayer).getTrackInfo();
        }
        if (mediaPlayer instanceof ExoPlayer) {
            trackInfo = ((ExoPlayer)mediaPlayer).getTrackInfo();
        }
        if (trackInfo == null) {
            GlassTip.show(mContext, "没有音轨");
            return;
        }
        List<TrackInfoBean> bean = trackInfo.getAudio();
        if (bean.size() < 1) return;
        SelectDialog<TrackInfoBean> dialog = new SelectDialog<>(getActivity());
        dialog.setTip("切换音轨");
        dialog.setAdapter(new SelectDialogAdapter.SelectDialogInterface<TrackInfoBean>() {
            @Override
            public void click(TrackInfoBean value, int pos) {
                try {
                    for (TrackInfoBean audio : bean) {
                        audio.selected = isSameTrack(audio, value);
                    }
                    mediaPlayer.pause();
                    long progress = mediaPlayer.getCurrentPosition();//保存当前进度，ijk 切换轨道 会有快进几秒
                    if (mediaPlayer instanceof IjkMediaPlayer)((IjkMediaPlayer)mediaPlayer).setTrack(value.trackId,progressKey);
                    if (mediaPlayer instanceof ExoPlayer)((ExoPlayer)mediaPlayer).setTrack(value,progressKey);
                    new Handler().postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if(mediaPlayer instanceof IjkMediaPlayer)mediaPlayer.seekTo(progress);
                            mediaPlayer.start();
                        }
                    }, 200);
                    dialog.dismiss();
                } catch (Exception e) {
                    LOG.e("切换音轨出错");
                }
            }

            @Override
            public String getDisplay(TrackInfoBean val) {
                return val.name;
            }
        }, new DiffUtil.ItemCallback<TrackInfoBean>() {
            @Override
            public boolean areItemsTheSame(@NonNull @NotNull TrackInfoBean oldItem, @NonNull @NotNull TrackInfoBean newItem) {
                return isSameTrack(oldItem, newItem);
            }

            @Override
            public boolean areContentsTheSame(@NonNull @NotNull TrackInfoBean oldItem, @NonNull @NotNull TrackInfoBean newItem) {
                return isSameTrack(oldItem, newItem);
            }
        }, bean, trackInfo.getAudioSelected(false));
        dialog.show();
    }

    void selectMyVideoTrack() {
        AbstractPlayer mediaPlayer = mVideoView.getMediaPlayer();
        TrackInfo trackInfo = null;
        if (mediaPlayer instanceof IjkMediaPlayer) {
            trackInfo = ((IjkMediaPlayer) mediaPlayer).getTrackInfo();
        } else if (mediaPlayer instanceof ExoPlayer) {
            trackInfo = ((ExoPlayer) mediaPlayer).getTrackInfo();
        }
        if (trackInfo == null || trackInfo.getVideo().isEmpty()) {
            GlassTip.show(mContext, "没有视轨");
            return;
        }
        List<TrackInfoBean> tracks = trackInfo.getVideo();
        SelectDialog<TrackInfoBean> dialog = new SelectDialog<>(getActivity());
        dialog.setTip("切换视轨");
        dialog.setAdapter(new SelectDialogAdapter.SelectDialogInterface<TrackInfoBean>() {
            @Override
            public void click(TrackInfoBean value, int pos) {
                try {
                    for (TrackInfoBean track : tracks) {
                        track.selected = isSameTrack(track, value);
                    }
                    mediaPlayer.pause();
                    long progress = mediaPlayer.getCurrentPosition();
                    if (mediaPlayer instanceof IjkMediaPlayer) {
                        ((IjkMediaPlayer) mediaPlayer).setTrack(value.trackId);
                    } else if (mediaPlayer instanceof ExoPlayer) {
                        ((ExoPlayer) mediaPlayer).setTrack(value, "");
                    }
                    new Handler().postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            mediaPlayer.seekTo(progress);
                            mediaPlayer.start();
                        }
                    }, 200);
                    dialog.dismiss();
                } catch (Exception e) {
                    LOG.e("echo-switch-video-track-error:" + e.getMessage());
                }
            }

            @Override
            public String getDisplay(TrackInfoBean val) {
                return val.name;
            }
        }, new DiffUtil.ItemCallback<TrackInfoBean>() {
            @Override
            public boolean areItemsTheSame(@NonNull @NotNull TrackInfoBean oldItem, @NonNull @NotNull TrackInfoBean newItem) {
                return isSameTrack(oldItem, newItem);
            }

            @Override
            public boolean areContentsTheSame(@NonNull @NotNull TrackInfoBean oldItem, @NonNull @NotNull TrackInfoBean newItem) {
                return isSameTrack(oldItem, newItem);
            }
        }, tracks, trackInfo.getVideoSelected(false));
        dialog.show();
    }

    void selectMyInternalSubtitle() {
        AbstractPlayer mediaPlayer = mVideoView.getMediaPlayer();
        TrackInfo trackInfo = null;
        if (mediaPlayer instanceof IjkMediaPlayer) {
            trackInfo = ((IjkMediaPlayer) mediaPlayer).getTrackInfo();
        } else if (mediaPlayer instanceof ExoPlayer) {
            trackInfo = ((ExoPlayer) mediaPlayer).getTrackInfo();
        }
        if (trackInfo == null) {
            GlassTip.show(mContext, "没有内置字幕");
            return;
        }
        List<TrackInfoBean> bean = trackInfo.getSubtitle();
        if (bean.size() < 1) return;
        SelectDialog<TrackInfoBean> dialog = new SelectDialog<>(getActivity());
        dialog.setTip("切换内置字幕");
        dialog.setAdapter(new SelectDialogAdapter.SelectDialogInterface<TrackInfoBean>() {
            @Override
            public void click(TrackInfoBean value, int pos) {
                try {
                    for (TrackInfoBean subtitle : bean) {
                        subtitle.selected = isSameTrack(subtitle, value);
                    }
                    if (mediaPlayer instanceof IjkMediaPlayer) {
                        mediaPlayer.pause();
                        long progress = mediaPlayer.getCurrentPosition();
                        mController.mSubtitleView.destroy();
                        mController.mSubtitleView.clearSubtitleCache();
                        mController.mSubtitleView.isInternal = true;
                        ((IjkMediaPlayer) mediaPlayer).setTrack(value.trackId);
                        new Handler().postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                mediaPlayer.seekTo(progress);
                                mediaPlayer.start();
                            }
                        }, 800);
                    } else if (mediaPlayer instanceof ExoPlayer) {
                        mController.mSubtitleView.setVisibility(View.GONE);
                        mController.mSubtitleView.destroy();
                        mController.mSubtitleView.clearSubtitleCache();
                        mController.mSubtitleView.isInternal = false;
                        exoInternalSubtitle = true;
                        ((ExoPlayer) mediaPlayer).setTrack(value, "");
                        ((ExoPlayer) mediaPlayer).setInternalSubtitleDelay(SubtitleHelper.getTimeDelay());
                        mController.mExoSubtitleView.setVisibility(View.VISIBLE);
                        applyExoSubtitleSettings();
                    }
                    dialog.dismiss();
                } catch (Exception e) {
                    LOG.e("echo-switch-internal-subtitle-error:" + e.getMessage());
                }
            }

            @Override
            public String getDisplay(TrackInfoBean val) {
                return val.name;
            }
        }, new DiffUtil.ItemCallback<TrackInfoBean>() {
            @Override
            public boolean areItemsTheSame(@NonNull @NotNull TrackInfoBean oldItem, @NonNull @NotNull TrackInfoBean newItem) {
                return isSameTrack(oldItem, newItem);
            }

            @Override
            public boolean areContentsTheSame(@NonNull @NotNull TrackInfoBean oldItem, @NonNull @NotNull TrackInfoBean newItem) {
                return isSameTrack(oldItem, newItem);
            }
        }, bean, trackInfo.getSubtitleSelected(false));
        dialog.show();
    }

    private boolean hasExoInternalSubtitle(AbstractPlayer mediaPlayer) {
        if (!(mediaPlayer instanceof ExoPlayer)) return false;
        TrackInfo trackInfo = ((ExoPlayer) mediaPlayer).getTrackInfo();
        return trackInfo != null && !trackInfo.getSubtitle().isEmpty();
    }

    private void hideExoInternalSubtitle() {
        exoInternalSubtitle = false;
        exoCues.clear();
        if (mController != null && mController.mExoSubtitleView != null) {
            mController.mExoSubtitleView.setCues(exoCues);
            mController.mExoSubtitleView.setVisibility(View.GONE);
        }
    }

    private void onExoCues(List<Cue> cues) {
        if (!isAdded() || !exoInternalSubtitle) return;
        exoCues.clear();
        if (cues != null) exoCues.addAll(cues);
        requireActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                applyExoSubtitleSettings();
            }
        });
    }

    private void applyExoSubtitleSettings() {
        if (!exoInternalSubtitle || mController == null || mController.mExoSubtitleView == null) return;
        float scale = SubtitleHelper.getExoSubtitleScale() / 100f;
        float position = SubtitleHelper.getExoSubtitlePosition();
        mController.mExoSubtitleView.setFractionalTextSize(0.0533f * scale);
        mController.mExoSubtitleView.setBottomPaddingFraction(limit(0.08f + position / 100f, 0f, 0.9f));

        List<Cue> displayCues = new ArrayList<>();
        for (Cue cue : exoCues) {
            if (cue.bitmap == null) {
                displayCues.add(cue);
                continue;
            }
            Cue.Builder builder = cue.buildUpon();
            if (cue.size != Cue.DIMEN_UNSET) {
                builder.setSize(limit(cue.size * scale, 0f, 1f));
            }
            if (cue.bitmapHeight != Cue.DIMEN_UNSET) {
                builder.setBitmapHeight(limit(cue.bitmapHeight * scale, 0f, 1f));
            }
            if (cue.line != Cue.DIMEN_UNSET) {
                builder.setLine(limit(cue.line - position / 100f, 0f, 1f), cue.lineType);
            }
            displayCues.add(builder.build());
        }
        mController.mExoSubtitleView.setCues(displayCues);
    }

    private float limit(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    void setTip(String msg, boolean loading, boolean err) {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(new Runnable() { //影魔
            @Override
            public void run() {
                mPlayLoadTip.setText(msg);
                mPlayLoadTip.setVisibility(View.VISIBLE);
                mPlayLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
                mPlayLoadErr.setVisibility(err ? View.VISIBLE : View.GONE);
            }
        });
    }

    void hideTip() {
        mPlayLoadTip.setVisibility(View.GONE);
        mPlayLoading.setVisibility(View.GONE);
        mPlayLoadErr.setVisibility(View.GONE);
    }

    void hideTipOnUiThread() {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                hideTip();
            }
        });
    }

    void errorWithRetry(String err, boolean finish) {
        if (isPlaybackStarted()) {
            cancelPlayTimeout();
            hideTipOnUiThread();
            return;
        }
        if (!autoRetry()) {
            stopMusicSessionForFailedPlayback();
            if (!isAdded()) return;
            requireActivity().runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (finish) {
                        setTip(err, false, true);
                        GlassTip.show(mContext, err);
                    } else {
                        setTip(err, false, true);
                    }
                }
            });
        }
    }

    private void stopMusicSessionForFailedPlayback() {
        switchingPlayback = false;
        audioPlayback = false;
        MusicPlaybackService.stop(getContext(), this);
    }

    void playUrl(String url, HashMap<String, String> headers) {
        startSwitchLinePlayTimeout();
        url = attachProxySiteKey(url);
        if(!url.startsWith("data:application"))EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_REFRESH, url));//更新播放地址
        if (!Hawk.get(HawkConfig.M3U8_PURIFY, false)) {
            goPlayUrl(url,headers);
            return;
        }
        if (url.startsWith("http://127.0.0.1") || !url.contains(".m3u8")) {
            goPlayUrl(url,headers);
            return;
        }
        if(DefaultConfig.noAd(mVodInfo.playFlag)){
            goPlayUrl(url,headers);
            return;
        }
        LOG.i("echo-playM3u8:" + url);
        mController.playM3u8(url,headers);
    }
    public void goPlayUrl(String url, HashMap<String, String> headers) {
        LOG.i("echo-goPlayUrl:" + url);
        if (TextUtils.isEmpty(url)) {
            handleResolvePlayUrlFailed("获取播放地址为空");
            return;
        }
        if(autoRetryCount==0)webPlayUrl=url;
        if (mActivity == null) return;
        if (!isAdded()) return;
        final String finalUrl = url;
        requireActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                stopParse();
                if (mVideoView != null) {
                    if (finalUrl != null) {
                        String url = finalUrl;
                        try {
                            int playerType = mVodPlayerCfg.getInt("pl");
                            if (playerType >= 10) {
                                mVideoView.release();
                                VodInfo.VodSeries vs = mVodInfo.seriesMap.get(mVodInfo.playFlag).get(mVodInfo.playIndex);
                                String playTitle = mVodInfo.name + " " + vs.name;
                                setTip("调用外部播放器" + PlayerHelper.getPlayerName(playerType) + "进行播放", true, false);
                                boolean callResult = false;
                                long progress = getSavedProgress(progressKey);
                                callResult = PlayerHelper.runExternalPlayer(playerType, requireActivity(), url, playTitle, playSubtitle, headers, progress);
                                setTip("调用外部播放器" + PlayerHelper.getPlayerName(playerType) + (callResult ? "成功" : "失败"), callResult, !callResult);
                                return;
                            }
                        } catch (JSONException e) {
                            e.printStackTrace();
                        }
                        playTimeoutBasePosition = getSavedProgress(progressKey);
                        boolean forceExoPlayer = url.startsWith("data:application/dash+xml;base64,")
                                || url.contains(".mpd") || url.contains("type=mpd");
                        if (url.startsWith("data:application/dash+xml;base64,")) {
                            PlayerHelper.updateCfg(mVideoView, mVodPlayerCfg, 2);
                            App.getInstance().setDashData(url.split("base64,")[1]);
                            url = ControlManager.get().getAddress(true) + "dash/proxy.mpd";
                        } else if (url.contains(".mpd") || url.contains("type=mpd")) {
                            PlayerHelper.updateCfg(mVideoView, mVodPlayerCfg, 2);
                        } else {
                            PlayerHelper.updateCfg(mVideoView, mVodPlayerCfg);
                        }
                        mController.hidePauseRoot();
                        boolean reusePlayer = !forceExoPlayer && mVideoView.getMediaPlayer() != null;
                        if (!reusePlayer) hideTip();
                        if (!reusePlayer && mVideoView.getMediaPlayer() != null) {
                            mVideoView.release();
                        }
                        mVideoView.setProgressKey(progressKey);
                        if (headers != null) {
                            mVideoView.setUrl(url, headers);
                        } else {
                            mVideoView.setUrl(url);
                        }
                        startSwitchLinePlayTimeout();
                        if (reusePlayer) {
                            mVideoView.skipPositionWhenPlay((int) playTimeoutBasePosition);
                            mVideoView.replay(false);
                        } else {
                            mVideoView.start();
                        }
                        mController.resetSpeed();
                    }
                }
            }
        });
    }

    private String attachProxySiteKey(String url) {
        if (TextUtils.isEmpty(url) || TextUtils.isEmpty(sourceKey)) return url;
        if (!url.startsWith(ControlManager.get().getAddress(true) + "proxy?")) return url;
        if (url.contains("siteKey=")) return url;
        try {
            return url + (url.contains("?") ? "&" : "?") + "siteKey=" + URLEncoder.encode(sourceKey, "UTF-8");
        } catch (Throwable th) {
            return url + (url.contains("?") ? "&" : "?") + "siteKey=" + sourceKey;
        }
    }

    private void initSubtitleView() {
        TrackInfo trackInfo = null;
        AbstractPlayer mediaPlayer = mVideoView.getMediaPlayer();
        mController.mLyricView.setTextSize(previewMode ? 16 : 24);
        mController.mLyricView.setVisibility(View.GONE);
        mController.mLyricView.reset();
        mController.mLyricView.bindToMediaPlayer(mediaPlayer);
        mController.mLyricView.setMergeSameTime(true);
        mController.mLyricView.setLyricMode(true);
        mController.mLyricView.setPlaySubtitleCacheKey(lyricCacheKey);
        mController.mSubtitleView.hasInternal = false;
        mController.mSubtitleView.isInternal = false;
        hideExoInternalSubtitle();
        if (mediaPlayer instanceof IjkMediaPlayer) {
            trackInfo = ((IjkMediaPlayer)mediaPlayer).getTrackInfo();
            if (trackInfo != null && trackInfo.getSubtitle().size() > 0) {
                mController.mSubtitleView.hasInternal = true;
            }
            //默认选中第一个音轨 一般第一个音轨是国语 && 加载上一次选中的
            ((IjkMediaPlayer)mediaPlayer).loadDefaultTrack(trackInfo,progressKey);
            ((IjkMediaPlayer)mediaPlayer).setOnTimedTextListener(new IMediaPlayer.OnTimedTextListener() {
                @Override
                public void onTimedText(IMediaPlayer mp, IjkTimedText text) {
                    if(text==null)return;
                    if (mController.mSubtitleView.isInternal) {
                        com.github.tvbox.osc.subtitle.model.Subtitle subtitle = new com.github.tvbox.osc.subtitle.model.Subtitle();
                        subtitle.content = text.getText();
                        mController.mSubtitleView.onSubtitleChanged(subtitle);
                    }
                }
            });
        }
        if (mediaPlayer instanceof ExoPlayer) {
            ExoPlayer exoPlayer = (ExoPlayer) mediaPlayer;
            trackInfo = exoPlayer.getTrackInfo();
            if (trackInfo != null && !trackInfo.getSubtitle().isEmpty()) {
                mController.mSubtitleView.hasInternal = true;
                exoInternalSubtitle = true;
                mController.mExoSubtitleView.setVisibility(View.VISIBLE);
                exoPlayer.setInternalSubtitleDelay(SubtitleHelper.getTimeDelay());
                exoPlayer.setOnCuesListener(new ExoPlayer.OnCuesListener() {
                    @Override
                    public void onCues(List<Cue> cues) {
                        onExoCues(cues);
                    }
                });
                applyExoSubtitleSettings();
            }
            exoPlayer.loadDefaultTrack(progressKey);
        }
        if (!TextUtils.isEmpty(playLyric)) {
            mController.mLyricView.setSubtitlePath(playLyric);
            mController.mLyricView.setVisibility(View.VISIBLE);
        }
        mController.mSubtitleView.bindToMediaPlayer(mVideoView.getMediaPlayer());
        mController.mSubtitleView.setPlaySubtitleCacheKey(subtitleCacheKey);
        String subtitlePathCache = (String)CacheManager.getCache(MD5.string2MD5(subtitleCacheKey));
        if (subtitlePathCache != null && !subtitlePathCache.isEmpty()) {
            hideExoInternalSubtitle();
            mController.mSubtitleView.setSubtitlePath(subtitlePathCache);
        } else {
            if (playSubtitle != null && playSubtitle .length() > 0) {
                hideExoInternalSubtitle();
                mController.mSubtitleView.setSubtitlePath(playSubtitle);
            } else {
                if (mController.mSubtitleView.hasInternal) {
                    if (mediaPlayer instanceof ExoPlayer) {
                        ((ExoPlayer) mediaPlayer).setInternalSubtitleDelay(SubtitleHelper.getTimeDelay());
                        exoInternalSubtitle = true;
                        mController.mExoSubtitleView.setVisibility(View.VISIBLE);
                        applyExoSubtitleSettings();
                    } else if (mediaPlayer instanceof IjkMediaPlayer && trackInfo != null && trackInfo.getSubtitle().size() > 0) {
                        mController.mSubtitleView.isInternal = true;
                        List<TrackInfoBean> subtitleTrackList = trackInfo.getSubtitle();
                        int selectedIndex = trackInfo.getSubtitleSelected(true);
                        boolean hasMandarin = false;
                        for (TrackInfoBean subtitleTrackInfoBean : subtitleTrackList) {
                            if ("国语".equals(subtitleTrackInfoBean.language)) {
                                hasMandarin = true;
                                if (selectedIndex != subtitleTrackInfoBean.trackId) {
                                    ((IjkMediaPlayer) mediaPlayer).setTrack(subtitleTrackInfoBean.trackId);
                                    break;
                                }
                            }
                        }
                        if (!hasMandarin) {
                            ((IjkMediaPlayer) mediaPlayer).setTrack(subtitleTrackList.get(0).trackId);
                        }
                    }
                }
            }
        }
    }

    private String getSubtitleUrl(JSONObject object) {
        if (object == null) return "";
        String url = object.optString("url", "");
        if (!TextUtils.isEmpty(url) && !FileUtils.hasExtension(url)) {
            String format = object.optString("format", "");
            String name = object.optString("name", "字幕");
            String ext = ".srt";
            if ("text/x-ssa".equals(format)) {
                ext = ".ass";
            } else if ("text/vtt".equals(format)) {
                ext = ".vtt";
            } else if ("text/lrc".equals(format)) {
                ext = ".lrc";
            }
            String filename = name + (name.toLowerCase(Locale.ROOT).endsWith(ext) ? "" : ext);
            url += "#" + mController.encodeUrl(filename);
        }
        return url;
    }

    private boolean isLyricSubtitle(String name) {
        if (TextUtils.isEmpty(name)) return false;
        String value = name.toLowerCase(Locale.ROOT);
        return value.contains("lyric") || value.contains("lrc") || name.contains("歌词");
    }

    private void clearLyricView() {
        if (mController == null || mController.mLyricView == null) return;
        mController.mLyricView.setVisibility(View.GONE);
        mController.mLyricView.destroy();
        mController.mLyricView.setText("");
    }

    private void initViewModel() {
        sourceViewModel = new ViewModelProvider(this).get(SourceViewModel.class);
        playResultObserver = new Observer<JSONObject>() {
            @Override
            public void onChanged(JSONObject info) {
                if (info == null) publishQuality(null);
                if (info != null) {
                    try {
                        if (isStalePlayResult(info)) {
                            LOG.i("echo-ignore stale play result");
                            return;
                        }
                        mHandler.removeMessages(MSG_RESOLVE_PLAY_URL_TIMEOUT);
                        publishQuality(info);
                        webPlayUrl = null;
                        progressKey = info.optString("proKey", null);
                        boolean parse = info.optString("parse", "1").equals("1");
                        boolean jx = info.optString("jx", "0").equals("1");
                        playSubtitle = info.optString("subt", "");
                        playLyric = info.optString("lyric", "");
                        lyricCacheKey = info.optString("lyricKey", null);
                        if (TextUtils.isEmpty(lyricCacheKey) && !TextUtils.isEmpty(progressKey)) {
                            lyricCacheKey = progressKey + "-lyric";
                        }
                        JSONArray lyrics = info.optJSONArray("lyrics");
                        if (lyrics != null && lyrics.length() > 0) {
                            playLyric = getSubtitleUrl(lyrics.optJSONObject(0));
                        }
                        JSONArray subtitles = info.optJSONArray("subs");
                        if (subtitles != null) {
                            for (int i = 0; i < subtitles.length(); i++) {
                                JSONObject obj = subtitles.optJSONObject(i);
                                if (obj == null) continue;
                                String url = getSubtitleUrl(obj);
                                String name = obj.optString("name", "");
                                if (isLyricSubtitle(name)) {
                                    if (TextUtils.isEmpty(playLyric)) playLyric = url;
                                } else if (TextUtils.isEmpty(playSubtitle)) {
                                    playSubtitle = url;
                                }
                            }
                        }
                        subtitleCacheKey = info.optString("subtKey", null);
                        String playUrl = info.optString("playUrl", "");
                        String flag = info.optString("flag");
                        Object rawUrl = info.opt("url");
                        String url = rawUrl instanceof JSONArray ? rawUrl.toString() : String.valueOf(rawUrl);
                        if(url.startsWith("[")){
                            url=mController.firstUrlByArray(url);
                        }
                        String artwork = info.optString("artwork", "");
                        if (TextUtils.isEmpty(artwork) && !TextUtils.isEmpty(playLyric) && mVodInfo != null) {
                            artwork = mVodInfo.pic;
                        }
                        playArtwork = artwork;
                        mVideoView.setArtwork(playArtwork);
                        String msg = info.optString("msg", "");
                        if (!TextUtils.isEmpty(msg)) {
                            handleResolvePlayUrlFailed(msg);
                            return;
                        }
                        String danmaku = info.optString("danmaku", "").trim();
                        final String danmuProgressKey = progressKey;
                        HashMap<String, String> headers = null;
                        webUserAgent = null;
                        webHeaderMap = null;
                        headers = getHeaders(info);
                        if (headers != null) {
                            webHeaderMap = headers;
                            webUserAgent = getHeaderValue(headers, "user-agent");
                            if (webUserAgent != null) webUserAgent = webUserAgent.trim();
                        }
                        if (parse || jx) {
                            boolean userJxList = (playUrl.isEmpty() && ApiConfig.get().getVipParseFlags().contains(flag)) || jx;
                            initParse(flag, userJxList, playUrl, url);
                        } else {
                            mController.showParse(false);
                            playUrl(playUrl + url, headers);
                        }
                        if (TextUtils.isEmpty(danmaku)) {
                            checkDanmu("");
                            searchDanmu("");
                        } else {
                            checkDanmu(danmaku, () -> {
                                if (TextUtils.equals(danmuProgressKey, progressKey)) {
                                    searchDanmu("");
                                }
                            });
                        }
                    } catch (Throwable th) {
                        handleResolvePlayUrlFailed("获取播放信息错误");
                    }
                } else {
//                    获取播放信息错误后只需再重试一次
                    handleResolvePlayUrlFailed("获取播放信息错误");
                }
            }
        };
        sourceViewModel.playResult.observeForever(playResultObserver);
    }

    public boolean selectQuality(int position) {
        if (qualityResult == null) return false;
        try {
            JSONArray urls = new JSONArray(qualityResult.optString("url"));
            String url = urls.optString(position * 2 + 1);
            if (TextUtils.isEmpty(url)) return false;
            String playUrl = qualityResult.optString("playUrl", "");
            String flag = qualityResult.optString("flag");
            boolean parse = qualityResult.optString("parse", "1").equals("1");
            boolean jx = qualityResult.optString("jx", "0").equals("1");
            HashMap<String, String> headers = getHeaders(qualityResult);
            if (parse || jx) {
                boolean userJxList = (playUrl.isEmpty() && ApiConfig.get().getVipParseFlags().contains(flag)) || jx;
                initParse(flag, userJxList, playUrl, url);
            } else {
                mController.showParse(false);
                playUrl(playUrl + url, headers);
            }
            return true;
        } catch (Throwable th) {
            return false;
        }
    }

    private void publishQuality(JSONObject info) {
        try {
            JSONArray urls = new JSONArray(info == null ? "" : info.optString("url"));
            if (urls.length() < 4 || urls.length() % 2 != 0) throw new JSONException("invalid quality urls");
            qualityResult = new JSONObject(info.toString());
            EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_PLAY_QUALITY, qualityResult));
        } catch (Throwable th) {
            qualityResult = null;
            EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_PLAY_QUALITY, null));
        }
    }

    private void searchDanmu(String danmaku) {
        if (!TextUtils.isEmpty(danmaku) || !DanmakuApi.canSearch() || mVodInfo == null) return;
        VodInfo.VodSeries series = getCurrentSeries(mVodInfo.playFlag, mVodInfo.playIndex);
        String key = progressKey;
        DanmakuApi.search(mVodInfo.name, series == null ? "" : series.name, new DanmakuApi.SearchCallback() {
            @Override
            public void onFound(String url) {
                if (!TextUtils.equals(key, progressKey)) return;
                checkDanmu(url);
            }

            @Override
            public void onNotFound() {
                if (!TextUtils.equals(key, progressKey)) return;
                checkDanmu("");
            }
        });
    }

    boolean isStalePlayResult(JSONObject info) {
        if (mVodInfo == null || mVodInfo.seriesMap == null || TextUtils.isEmpty(progressKey)) return false;
        String resultKey = info.optString("proKey", "");
        if (!TextUtils.isEmpty(resultKey) && !progressKey.equals(resultKey)) return true;
        String resultFlag = info.optString("flag", "");
        if (!TextUtils.isEmpty(resultFlag) && !resultFlag.equals(mVodInfo.playFlag)) return true;
        String sourceUrl = info.optString("key", "");
        if (!TextUtils.isEmpty(sourceUrl)) {
            VodInfo.VodSeries vs = getCurrentSeries(mVodInfo.playFlag, mVodInfo.playIndex);
            return vs != null && !sourceUrl.equals(vs.url);
        }
        return false;
    }

    public void setData(Bundle bundle) {
//        mVodInfo = (VodInfo) bundle.getSerializable("VodInfo");
        mVodInfo = App.getInstance().getVodInfo();
        sourceKey = bundle.getString("sourceKey");
        sourceBean = ApiConfig.get().getSource(sourceKey);
        ApiConfig.get().setCurrentPlaySourceKey(sourceKey);
        initPlayerCfg();
        triedLineFlags.clear();
        play(false);
    }

    private void initData() {
        /*Intent intent = getIntent();
        if (intent != null && intent.getExtras() != null) {

        }*/
    }

    void initPlayerCfg() {
        try {
            mVodPlayerCfg = new JSONObject(mVodInfo.playerCfg);
        } catch (Throwable th) {
            mVodPlayerCfg = new JSONObject();
        }
        try {
            if (!mVodPlayerCfg.has("pl")) {
                mVodPlayerCfg.put("pl", (sourceBean.getPlayerType() == -1) ? (int)Hawk.get(HawkConfig.PLAY_TYPE, 2) : sourceBean.getPlayerType());
            }
            if (mVodPlayerCfg.optInt("pl", 2) == 0) {
                mVodPlayerCfg.put("pl", 2);
            }
            mVodPlayerCfg.put("pr", Hawk.get(HawkConfig.PLAY_RENDER, 0));
            if (!mVodPlayerCfg.has("ijk")) {
                mVodPlayerCfg.put("ijk", Hawk.get(HawkConfig.IJK_CODEC, "硬解码"));
            }
            if (!mVodPlayerCfg.has("sc")) {
                mVodPlayerCfg.put("sc", Hawk.get(HawkConfig.PLAY_SCALE, 0));
            }
            if (!mVodPlayerCfg.has("sp")) {
                mVodPlayerCfg.put("sp", 1.0f);
            }
            if (!mVodPlayerCfg.has("st")) {
                mVodPlayerCfg.put("st", 0);
            }
            if (!mVodPlayerCfg.has("et")) {
                mVodPlayerCfg.put("et", 0);
            }
        } catch (Throwable th) {

        }
        mController.setPlayerConfig(mVodPlayerCfg);
    }

    public boolean onBackPressed() {
        // 注意：这里不要再强制 setRequestedOrientation(SENSOR_LANDSCAPE)。
        // 竖屏下按返回本来是想退出播放，旧逻辑会先把画面转成横屏再退出，
        // 于是出现"返回时闪一下横屏"的问题。
        return mController.onBackPressed();
    }

    public void setExitingPreview(boolean exitingPreview) {
        this.exitingPreview = exitingPreview;
    }

    /* ==================== 定时暂停 / 后台音频 ==================== */

    private static final long[] SLEEP_TIMER_MINUTES = {15, 30, 45, 60, 90, 120};

    /** 从设置里恢复定时器与后台音频开关（旋转屏幕 / 重建 Fragment 后仍然有效） */
    private void restorePlaybackPreferences() {
        audioOnlyRequested = Hawk.get(HawkConfig.BACKGROUND_AUDIO, false);
        audioOnlyTrackApplied = false;
        if (mVideoView != null) mVideoView.setRenderViewVisible(!audioOnlyRequested);
        if (mController != null) mController.setAudioOnlyLabel(audioOnlyRequested);

        long end = Hawk.get(HawkConfig.SLEEP_TIMER_END, 0L);
        sleepTimerEnd = 0;
        if (end <= 0) return;
        if (SystemClock.elapsedRealtime() >= end) {
            // 期间 App 不在前台：下次回到播放页时补一次提醒
            Hawk.put(HawkConfig.SLEEP_TIMER_END, 0L);
            sleepTimerWarningPending = true;
        } else {
            startSleepTimerAt(end);
        }
    }

    /** 当前倒计时的抽屉显示，如「28分钟后 · 23:59」 */
    private String sleepTimerLabel() {
        if (sleepTimerEnd <= 0) return "";
        long left = sleepTimerEnd - SystemClock.elapsedRealtime();
        if (left <= 0) return "即将暂停";
        long minutes = (left + 30_000L) / 60_000L;
        String clock = new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date(System.currentTimeMillis() + left));
        return (minutes <= 0 ? "<1" : String.valueOf(minutes)) + "分钟后 · " + clock;
    }

    private void updateSleepTimerLabel() {
        if (mController == null) return;
        mController.setSleepTimerLabel(sleepTimerLabel());
        mController.setSleepTimerSelectedMinutes(currentSleepTimerMinutes());
    }

    /** 当前定时时长对应的档位；0 = 未设置，-1 = 自定义 */
    private int currentSleepTimerMinutes() {
        if (sleepTimerEnd <= 0) return 0;
        long left = sleepTimerEnd - SystemClock.elapsedRealtime();
        for (long minutes : SLEEP_TIMER_MINUTES) {
            if (Math.abs(left - minutes * 60_000L) < 60_000L) return (int) minutes;
        }
        return -1;
    }

    /** 抽屉里的自定义分钟输入：合法范围 1 ~ 600 */
    private void setCustomSleepTimer(String text) {
        int minutes;
        try {
            minutes = Integer.parseInt(text == null ? "" : text.trim());
        } catch (NumberFormatException e) {
            minutes = 0;
        }
        if (minutes < 1 || minutes > 600) {
            GlassTip.show(mContext, "请输入 1 ~ 600 的分钟数");
            return;
        }
        setSleepTimer(minutes * 60_000L);
    }

    private void setSleepTimer(long durationMillis) {
        if (durationMillis <= 0) {
            sleepTimerHandler.removeCallbacks(sleepTimerTick);
            sleepTimerEnd = 0;
            Hawk.put(HawkConfig.SLEEP_TIMER_END, 0L);
            updateSleepTimerLabel();
            GlassTip.show(mContext, "定时暂停已关闭");
            return;
        }
        startSleepTimerAt(SystemClock.elapsedRealtime() + durationMillis);
        GlassTip.show(mContext, "定时暂停已设置 · " + sleepTimerLabel());
    }

    private void startSleepTimerAt(long end) {
        sleepTimerHandler.removeCallbacks(sleepTimerTick);
        sleepTimerEnd = end;
        Hawk.put(HawkConfig.SLEEP_TIMER_END, end);
        updateSleepTimerLabel();
        sleepTimerHandler.postDelayed(sleepTimerTick, 1000L);
    }

    private void onSleepTimerTick() {
        if (sleepTimerEnd <= 0) return;
        long left = sleepTimerEnd - SystemClock.elapsedRealtime();
        if (left > 0) {
            updateSleepTimerLabel();
            sleepTimerHandler.postDelayed(sleepTimerTick, Math.min(1000L, left));
            return;
        }
        sleepTimerEnd = 0;
        Hawk.put(HawkConfig.SLEEP_TIMER_END, 0L);
        updateSleepTimerLabel();
        if (mVideoView != null) mVideoView.pause();
        updateMusicSession();
        // 后台纯音频时无法弹窗，等用户回到播放页再提醒；看视频时立即弹出警告
        if (isResumed() && !pipModeActive && !floatMode) {
            showSleepTimerWarning();
        } else {
            sleepTimerWarningPending = true;
        }
    }

    private void showSleepTimerWarning() {
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing()) return;
        sleepTimerWarningPending = false;
        String clock = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        TipDialog dialog = new TipDialog(activity,
                "已到定时时间（" + clock + "），播放已暂停。",
                "知道了", "继续播放", new TipDialog.OnListener() {
            @Override
            public void left() {
            }

            @Override
            public void right() {
                if (mVideoView != null) mVideoView.start();
                updateMusicSession();
            }

            @Override
            public void cancel() {
            }
        });
        dialog.show();
    }

    /**
     * 打开 / 关闭后台纯音频播放：关掉视频轨解码只留声音，省电且熄屏可继续听。
     * 关闭时恢复视频轨、把渲染层重新挂回播放器，并清掉后台音频时叠加的封面图。
     */
    private void setBackgroundAudio(boolean enabled) {
        audioOnlyRequested = enabled;
        audioOnlyTrackApplied = false;
        Hawk.put(HawkConfig.BACKGROUND_AUDIO, enabled);
        if (mController != null) mController.setAudioOnlyLabel(enabled);
        if (enabled) {
            if (mVideoView != null) mVideoView.setRenderViewVisible(false);
            applyAudioOnlyTrack(true);
            audioPlayback = true;
            updateMusicSession();
            GlassTip.show(mContext, "后台音频已开启 · 熄屏也能继续听");
        } else {
            MusicPlaybackService.stop(getContext(), this);
            audioPlayback = false;
            applyAudioOnlyTrack(false);
            if (mVideoView != null) {
                // 恢复视频轨后把 Surface / SurfaceHolder 重新挂回，不重建播放器
                mVideoView.rebindRenderView();
                mVideoView.setRenderViewVisible(true);
                // 后台音频时叠上去的封面必须清掉，否则封面会一直盖住视频
                mVideoView.clearArtwork();
            }
            GlassTip.show(mContext, "后台音频已关闭 · 恢复画面");
        }
    }

    /** @param audioOnly true = 关闭视频轨只留声音，false = 恢复视频轨 */
    private void applyAudioOnlyTrack(boolean audioOnly) {
        if (mVideoView == null) return;
        AbstractPlayer player = mVideoView.getMediaPlayer();
        boolean applied = false;
        if (player instanceof IjkMediaPlayer) {
            ((IjkMediaPlayer) player).setVideoTrackEnabled(!audioOnly);
            applied = true;
        } else if (player instanceof ExoPlayer) {
            ((ExoPlayer) player).setVideoTrackEnabled(!audioOnly);
            applied = true;
        }
        // 播放器还没就绪时不要标记成已应用，等 STATE_PREPARED 后由状态监听补一次
        audioOnlyTrackApplied = applied && audioOnly;
    }

    private boolean hasAudioOnlyPlayback() {
        // 用户显式打开的后台音频也算纯音频播放：退到后台时不暂停，由前台 Service 继续放音
        return audioOnlyRequested || Boolean.TRUE.equals(getAudioOnlyPlayback());
    }

    private Boolean getAudioOnlyPlayback() {
        if (mVideoView == null) return null;
        try {
            AbstractPlayer mediaPlayer = mVideoView.getMediaPlayer();
            TrackInfo trackInfo = null;
            if (mediaPlayer instanceof IjkMediaPlayer) {
                trackInfo = ((IjkMediaPlayer) mediaPlayer).getTrackInfo();
            } else if (mediaPlayer instanceof ExoPlayer) {
                trackInfo = ((ExoPlayer) mediaPlayer).getTrackInfo();
            }
            if (trackInfo == null) return null;
            return !trackInfo.getAudio().isEmpty() && trackInfo.getVideo().isEmpty();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void updateMusicSession() {
        if (!MusicPlaybackService.isSupported(getContext())) return;
        if (switchingPlayback) return;
        Boolean audioOnly = getAudioOnlyPlayback();
        if (audioOnly != null) audioPlayback = audioOnly;
        if (audioOnlyRequested) audioPlayback = true;
        if (audioPlayback && TextUtils.isEmpty(playArtwork) && mVodInfo != null && !TextUtils.isEmpty(mVodInfo.pic)) {
            playArtwork = mVodInfo.pic;
            mVideoView.setArtwork(playArtwork);
        }
        if (mVodInfo == null || mVideoView == null || !audioPlayback
                || mVideoView.getCurrentPlayState() == VideoView.STATE_ERROR
                || mVideoView.getCurrentPlayState() == VideoView.STATE_PLAYBACK_COMPLETED) {
            MusicPlaybackService.stop(getContext(), this);
            audioPlayback = false;
            return;
        }
        VodInfo.VodSeries currentSeries = getCurrentSeries(mVodInfo.playFlag, mVodInfo.playIndex);
        String episode = currentSeries == null || TextUtils.isEmpty(currentSeries.name) ? "" : currentSeries.name;
        MusicPlaybackService.update(getContext(), this,
                TextUtils.isEmpty(mVodInfo.name) ? "TVBox" : mVodInfo.name,
                episode, mVodInfo.pic, mVideoView.getCurrentPosition(),
                mVideoView.getDuration(), mVideoView.isPlaying());
    }

    public void resumeFromMediaSession() {
        if (mVideoView != null) {
            mVideoView.start();
            updateMusicSession();
        }
    }

    public void pauseFromMediaSession() {
        if (mVideoView != null) {
            mVideoView.pause();
            updateMusicSession();
        }
    }

    public void stopFromMediaSession() {
        if (mVideoView != null) mVideoView.pause();
        MusicPlaybackService.stop(getContext(), this);
    }

    public void seekFromMediaSession(long position) {
        if (mVideoView != null) {
            mVideoView.seekTo(position);
            updateMusicSession();
        }
    }

    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event != null) {
            if (mController.onKeyEvent(event)) {
                return true;
            }
        }
        return false;
    }

    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (event !=null) {
            if (mController.onKeyDown(keyCode,event)) {
                return true;
            }
        }
        return false;
    }

    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (event !=null) {
            if (mController.onKeyUp(keyCode,event)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onPause() {
        super.onPause();
        // 生命周期修正（红线 3）：此处刻意不暂停播放。旧实现把 pause 放在这里，
        // 导致系统 PiP（Activity 可见但 Paused）一进小窗就被暂停。
        // PiP / 悬浮小窗 / 退后台期间都不动播放状态，真正的暂停统一收敛在 onStop()。
    }

    @Override
    public void onStop() {
        super.onStop();
        // 生命周期修正（红线 3）：pause 由 onPause 迁移至此 —— Activity 真正不可见
        //（App 退后台 / PiP 被系统划掉）才暂停。幂等：VideoView.pause() 只对正在播放的
        // 实例生效，onStop 被多次触发也不会异常；恢复在 onResume() 的 resume() 完成。
        if (floatMode || pipModeActive || PipHelper.isInPip(getActivity())) return;
        if (hasAudioOnlyPlayback() || exitingPreview) return;
        if (mVideoView != null) {
            mVideoView.pause();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        exitingPreview = false;
        if (mVideoView != null) {
            mVideoView.resume();
        }
        if (sleepTimerWarningPending) {
            // 让播放页先完成恢复，再弹「已到定时时间」提醒
            sleepTimerHandler.postDelayed(this::showSleepTimerWarning, 300L);
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        if (hidden) {
            if (mVideoView != null && !floatMode && !pipModeActive) {
                mVideoView.pause();
            }
        } else {
            if (mVideoView != null) {
                mVideoView.resume();
            }
        }
        super.onHiddenChanged(hidden);
    }

    @Override
    public void onDestroyView() {
        audioPlayback = false;
        switchingPlayback = false;
        sleepTimerHandler.removeCallbacks(sleepTimerTick);
        MusicPlaybackService.stop(getContext(), this);
        if (sourceViewModel != null && playResultObserver != null) {
            sourceViewModel.playResult.removeObserver(playResultObserver);
            playResultObserver = null;
        }
        super.onDestroyView();
        ApiConfig.get().setCurrentPlaySourceKey("");
        cancelPlayTimeout();
        EventBus.getDefault().unregister(this);
        if (danmuLoadController != null) {
            danmuLoadController.destroy();
            danmuLoadController = null;
        }
        if (introSkipHelper != null) {
            introSkipHelper.release();
            introSkipHelper = null;
        }
        if (mVideoView != null) {
            if (floatMode && FloatPlayWindow.get().isOwner(this)) {
                // 小窗仍在悬浮：播放移交窗口以孤儿模式继续，本 fragment 不再过问
                // （此时才退出页面也不会中断小窗播放；收回新页面/释放时由窗口侧负责）
                FloatPlayWindow.get().markOwnerGone(this);
            } else {
                mVideoView.release();
            }
            mVideoView = null;
        }
        teardownPipOverlay();
        stopLoadWebView(true);
        stopParse();
        mController.stopOther();
    }

    private VodInfo mVodInfo;
    private JSONObject mVodPlayerCfg;
    private String sourceKey;
    private SourceBean sourceBean;

    public void playNext(boolean isProgress) {
        triedLineFlags.clear();
        boolean hasNext;
        if (mVodInfo == null || mVodInfo.seriesMap.get(mVodInfo.playFlag) == null) {
            hasNext = false;
        } else {
            hasNext = mVodInfo.playIndex + 1 < mVodInfo.seriesMap.get(mVodInfo.playFlag).size();
        }
        if (!hasNext) {
            GlassTip.show(requireContext(), "已经是最后一集了!");
            return;
        }else {
            mVodInfo.playIndex++;
        }
        reusePlayerOnSwitch = true;
        play(false);
    }

    public void playPrevious() {
        triedLineFlags.clear();
        boolean hasPre = true;
        if (mVodInfo == null || mVodInfo.seriesMap.get(mVodInfo.playFlag) == null) {
            hasPre = false;
        } else {
            hasPre = mVodInfo.playIndex - 1 >= 0;
        }
        if (!hasPre) {
            GlassTip.show(requireContext(), "已经是第一集了!");
            return;
        }
        mVodInfo.playIndex--;
        reusePlayerOnSwitch = true;
        play(false);
    }

    private void showEpisodeDialog() {
        if (!isAdded() || mVodInfo == null || mVodInfo.seriesMap == null || TextUtils.isEmpty(mVodInfo.playFlag)) return;
        List<VodInfo.VodSeries> episodes = mVodInfo.seriesMap.get(mVodInfo.playFlag);
        if (episodes == null || episodes.isEmpty()) return;
        final int episodeCount = episodes.size();
        final int currentPosition = Math.max(0, Math.min(mVodInfo.playIndex, episodeCount - 1));
        final int groupStart;
        final List<VodInfo.VodSeries> dialogEpisodes;
        final int selectedPosition;
        if (episodeCount > 200) {
            int groupCount = episodeCount <= 400 ? 60 : 120;
            groupStart = (currentPosition / groupCount) * groupCount;
            int groupEnd = Math.min(groupStart + groupCount, episodeCount);
            dialogEpisodes = new ArrayList<>(episodes.subList(groupStart, groupEnd));
            selectedPosition = currentPosition - groupStart;
        } else {
            groupStart = 0;
            dialogEpisodes = episodes;
            selectedPosition = currentPosition;
        }
        String title = TextUtils.isEmpty(mVodInfo.name) ? "选集" : mVodInfo.name + " 选集";
        EpisodeDialog dialog = new EpisodeDialog(requireContext(), title, dialogEpisodes, selectedPosition, new EpisodeDialog.EpisodeSelectListener() {
            @Override
            public void selectEpisode(int position) {
                int actualPosition = groupStart + position;
                if (position < 0 || position >= dialogEpisodes.size()
                        || actualPosition >= episodes.size() || actualPosition == mVodInfo.playIndex) return;
                triedLineFlags.clear();
                mVodInfo.playIndex = actualPosition;
                reusePlayerOnSwitch = true;
                play(false);
            }
        });
        dialog.show();
    }

    private int autoRetryCount = 0;
    private long lastRetryTime = 0;  // 记录上次调用时间（毫秒）

    private boolean allowSwitchPlayer = true;
    private boolean hasAutoSwitchedPlayer = false;
    private int autoSwitchedPlayerType = -1;
    private boolean allowAutoSwitchLine = true;
    private boolean playbackStarted = false;
    private long playTimeoutBasePosition = 0;
    private java.util.Set<String> triedLineFlags = new java.util.HashSet<>();  // 记录已尝试过的线路

    private void restoreAutoSwitchedPlayer() {
        if (autoSwitchedPlayerType < 0) return;
        releasePlayerOnSwitch = true;
        try {
            LOG.i("echo-autoRetry restore player: " + mVodPlayerCfg.optInt("pl", -1) + " -> " + autoSwitchedPlayerType);
            mVodPlayerCfg.put("pl", autoSwitchedPlayerType);
            mVodInfo.playerCfg = mVodPlayerCfg.toString();
            mController.setPlayerConfig(mVodPlayerCfg);
            EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_REFRESH, mVodPlayerCfg));
        } catch (Throwable th) {
            th.printStackTrace();
        } finally {
            autoSwitchedPlayerType = -1;
        }
    }

    boolean autoRetry() {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastRetryTime > 60_000){
            LOG.i("echo-reset-autoRetryCount");
            autoRetryCount = 0;
            allowSwitchPlayer = true;
            hasAutoSwitchedPlayer = false;
            triedLineFlags.clear();
        }

        lastRetryTime = currentTime;  // 更新上次调用时间
        if (loadFoundVideoUrls != null && loadFoundVideoUrls.size() > 0) {
            autoRetryFromLoadFoundVideoUrls();
            return true;
        }
        if (webPlayUrl != null) {
            if (allowSwitchPlayer && !hasAutoSwitchedPlayer) {
                LOG.i("echo-autoRetry switch player and replay current url");
                int playerType = mVodPlayerCfg.optInt("pl", -1);
                boolean switchSkipped = mController.switchPlayer();
                hasAutoSwitchedPlayer = true;
                allowSwitchPlayer = false;
                if (!switchSkipped) {
                    autoSwitchedPlayerType = playerType;
                    stopParse();
                    initParseLoadFound();
                    if(mVideoView!=null) mVideoView.release();
                    playUrl(webPlayUrl, webHeaderMap);
                    return true;
                }
            }
            LOG.i("echo-autoRetry current url failed after player switch, try next line");
            return tryNextLineIfEnabled();
        }
        return tryNextLineIfEnabled();
    }

    boolean tryNextLineIfEnabled() {
        restoreAutoSwitchedPlayer();
        if (allowAutoSwitchLine && Hawk.get(HawkConfig.AUTO_SWITCH_LINE, true)) return tryNextLine();
        LOG.i("echo-autoRetry line switching disabled");
        autoRetryCount = 0;
        allowSwitchPlayer = true;
        hasAutoSwitchedPlayer = false;
        triedLineFlags.clear();
        return false;
    }

    boolean tryNextLine() {
        if (mVodInfo == null || mVodInfo.seriesMap == null || mVodInfo.seriesMap.isEmpty()) {
            autoRetryCount = 0;
            triedLineFlags.clear();
            return false;
        }
        // 将当前线路标记为已尝试
        String currentFlag = mVodInfo.playFlag;
        int currentIndex = Math.max(mVodInfo.playIndex, 0);
        VodInfo.VodSeries currentSeries = getCurrentSeries(currentFlag, currentIndex);
        if (!TextUtils.isEmpty(currentFlag)) {
            triedLineFlags.add(currentFlag);
        }
        List<String> lineFlags = getLineFlagsInDisplayOrder();
        int currentLineIndex = findLineFlagIndex(lineFlags, currentFlag);
        int startLineIndex = currentLineIndex >= 0 ? currentLineIndex + 1 : 0;
        // 查找下一条未尝试过的线路
        String nextFlag = null;
        int nextIndex = 0;
        for (int i = startLineIndex; i < lineFlags.size(); i++) {
            String flag = lineFlags.get(i);
            List<VodInfo.VodSeries> seriesList = mVodInfo.seriesMap.get(flag);
            if (!triedLineFlags.contains(flag) && seriesList != null && !seriesList.isEmpty()) {
                nextFlag = flag;
                nextIndex = findSameEpisodeIndex(currentSeries, seriesList, currentIndex);
                break;
            }
        }
        if (nextFlag == null) {
            // 所有线路都已尝试过
            LOG.i("echo-autoRetry all lines exhausted");
            triedLineFlags.clear();
            autoRetryCount = 0;
            return requestDetailFallbackAfterLinesExhausted();
        }
        final String flagToSwitch = nextFlag;
        final String preProgressKey = progressKey;
        final long savedProgress = TextUtils.isEmpty(preProgressKey) ? 0 : getSavedProgress(preProgressKey);
        final long preProgress = Math.max(savedProgress, mVideoView == null ? 0 : mVideoView.getCurrentPosition());
        LOG.i("echo-autoRetry switch line: " + mVodInfo.playFlag + " -> " + flagToSwitch);
        // 显示切换线路提示
        if (isAdded()) {
            requireActivity().runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    GlassTip.show(mContext, "线路切换至" + flagToSwitch);
                }
            });
        }
        // 切换到新线路
        mVodInfo.playFlag = flagToSwitch;
        mVodInfo.playIndex = nextIndex;
        autoRetryCount = 0;
        allowSwitchPlayer = true;
        hasAutoSwitchedPlayer = false;
        inheritProgressKey = preProgressKey;
        inheritProgress = preProgress;
        reusePlayerOnSwitch = true;
        play(false);
        return true;
    }

    private boolean requestDetailFallbackAfterLinesExhausted() {
        Activity activity = getActivity();
        if (!(activity instanceof DetailActivity)) {
            return false;
        }
        return ((DetailActivity) activity).startDetailFallbackAfterLinesExhausted();
    }

    private List<String> getLineFlagsInDisplayOrder() {
        List<String> lineFlags = new java.util.ArrayList<>();
        if (mVodInfo == null || mVodInfo.seriesMap == null) {
            return lineFlags;
        }
        if (mVodInfo.seriesFlags != null) {
            for (VodInfo.VodSeriesFlag flag : mVodInfo.seriesFlags) {
                if (flag != null && !TextUtils.isEmpty(flag.name) && mVodInfo.seriesMap.containsKey(flag.name) && !lineFlags.contains(flag.name)) {
                    lineFlags.add(flag.name);
                }
            }
        }
        for (String flag : mVodInfo.seriesMap.keySet()) {
            if (!TextUtils.isEmpty(flag) && !lineFlags.contains(flag)) {
                lineFlags.add(flag);
            }
        }
        return lineFlags;
    }

    private int findLineFlagIndex(List<String> lineFlags, String currentFlag) {
        if (lineFlags == null || TextUtils.isEmpty(currentFlag)) {
            return -1;
        }
        for (int i = 0; i < lineFlags.size(); i++) {
            if (currentFlag.equals(lineFlags.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private VodInfo.VodSeries getCurrentSeries(String flag, int index) {
        if (flag == null || mVodInfo == null || mVodInfo.seriesMap == null) {
            return null;
        }
        List<VodInfo.VodSeries> currentList = mVodInfo.seriesMap.get(flag);
        if (currentList == null || currentList.isEmpty()) {
            return null;
        }
        int safeIndex = Math.max(0, Math.min(index, currentList.size() - 1));
        return currentList.get(safeIndex);
    }

    private int findSameEpisodeIndex(VodInfo.VodSeries currentSeries, List<VodInfo.VodSeries> targetList, int fallbackIndex) {
        if (targetList == null || targetList.isEmpty()) {
            return 0;
        }
        if (targetList.size() == 1) {
            return 0;
        }
        if (currentSeries == null || TextUtils.isEmpty(currentSeries.name)) {
            return Math.max(0, Math.min(fallbackIndex, targetList.size() - 1));
        }
        int currentEpisode = extractEpisodeNumber(currentSeries.name);
        int matchedIndex = -1;
        int bestScore = 0;
        for (int i = 0; i < targetList.size(); i++) {
            VodInfo.VodSeries targetSeries = targetList.get(i);
            int score = getEpisodeMatchScore(currentSeries.name, currentEpisode, targetSeries == null ? null : targetSeries.name);
            if (score > bestScore) {
                bestScore = score;
                matchedIndex = i;
            }
        }
        if (matchedIndex >= 0) {
            return matchedIndex;
        }
        return Math.max(0, Math.min(fallbackIndex, targetList.size() - 1));
    }

    private int getEpisodeMatchScore(String currentName, int currentEpisode, String targetName) {
        if (TextUtils.isEmpty(currentName) || TextUtils.isEmpty(targetName)) {
            return 0;
        }
        if (targetName.equalsIgnoreCase(currentName)) {
            return 100;
        }
        if (currentEpisode >= 0 && extractEpisodeNumber(targetName) == currentEpisode) {
            return 80;
        }
        String currentLower = currentName.toLowerCase(Locale.ROOT);
        String targetLower = targetName.toLowerCase(Locale.ROOT);
        if (currentEpisode < 0 && currentName.length() >= 2 && targetLower.contains(currentLower)) {
            return 70;
        }
        if (currentEpisode < 0 && targetName.length() >= 2 && currentLower.contains(targetLower)) {
            return 60;
        }
        return 0;
    }

    private int extractEpisodeNumber(String name) {
        if (TextUtils.isEmpty(name)) {
            return -1;
        }
        try {
            String text = name.replaceAll("\\[.*?\\]|\\(.*?\\)", "");
            text = text.replaceAll("\\b(19|20)\\d{2}\\b", "");
            text = text.toLowerCase(Locale.ROOT).replaceAll("2160p|1080p|720p|480p|4k|h26[45]|x26[45]|mp4", "");
            Matcher matcher = Pattern.compile("(?i)(?:ep|\\u7b2c|e|[\\-\\.\\s])\\s?(\\d{1,4})").matcher(text);
            if (matcher.find()) {
                return Integer.parseInt(matcher.group(1));
            }
            String number = text.replaceAll("\\D+", "");
            if (!TextUtils.isEmpty(number)) {
                return Integer.parseInt(number);
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    void autoRetryFromLoadFoundVideoUrls() {
        String videoUrl = loadFoundVideoUrls.poll();
        HashMap<String,String> header = loadFoundVideoUrlsHeader.get(videoUrl);
        playUrl(videoUrl, header);
    }

    void initParseLoadFound() {
        loadFoundCount.set(0);
        loadFoundVideoUrls = new LinkedList<String>();
        loadFoundVideoUrlsHeader = new HashMap<String, HashMap<String, String>>();
    }

    public void setPlayTitle(boolean show)
    {
        if(show){
            String playTitleInfo= "";
            if(mVodInfo!=null){
                playTitleInfo = mVodInfo.name + " " + mVodInfo.seriesMap.get(mVodInfo.playFlag).get(mVodInfo.playIndex).name;
            }
            mController.setTitle(playTitleInfo);
        }else {
            mController.setTitle("");
        }
    }

    public void play(boolean reset) {
        if(mVodInfo==null)return;
        boolean reusePlayer = reusePlayerOnSwitch && !releasePlayerOnSwitch;
        reusePlayerOnSwitch = false;
        releasePlayerOnSwitch = false;
        switchingPlayback = true;
        audioPlayback = false;
        playArtwork = "";
        exitingPreview = false;
        VodInfo.VodSeries vs = mVodInfo.seriesMap.get(mVodInfo.playFlag).get(mVodInfo.playIndex);
        EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_REFRESH, mVodInfo));
        if (reusePlayer) {
            mPlayLoadTip.setVisibility(View.GONE);
            mPlayLoadErr.setVisibility(View.GONE);
            mPlayLoading.setVisibility(View.VISIBLE);
        } else {
            setTip("正在获取播放信息", true, false);
        }
        String playTitleInfo = mVodInfo.name + " " + vs.name;
        mController.setTitle(playTitleInfo);

        stopParse();
        playbackStarted = false;
        playTimeoutBasePosition = 0;
        webPlayUrl = null;
        webHeaderMap = null;
        initParseLoadFound();
        allowSwitchPlayer=true;
        hasAutoSwitchedPlayer=false;
        mController.stopOther();
        resetDanmuState();
        clearLyricView();
        mVideoView.clearArtwork();
        if(mVideoView!=null) {
            if (reusePlayer) {
                long previousPosition = mVideoView.getCurrentPosition();
                if (previousPosition > 0 && !TextUtils.isEmpty(progressKey)) {
                    CacheManager.save(MD5.string2MD5(progressKey), previousPosition);
                }
                AbstractPlayer mediaPlayer = mVideoView.getMediaPlayer();
                if (mediaPlayer != null) {
                    mediaPlayer.stop();
                }
            } else {
                mVideoView.release();
            }
        }
        ImgUtil.clearMemoryCache();
        subtitleCacheKey = mVodInfo.sourceKey + "-" + mVodInfo.id + "-" + mVodInfo.playFlag + "-" + mVodInfo.playIndex+ "-" + vs.name + "-subt";
        progressKey = mVodInfo.sourceKey + mVodInfo.id + mVodInfo.playFlag + mVodInfo.playIndex + vs.name;
        prepareIntroSkip();
        startResolvePlayUrlTimeout();
        //重新播放清除现有进度
        if (reset) {
            CacheManager.delete(MD5.string2MD5(progressKey), 0);
            CacheManager.delete(MD5.string2MD5(subtitleCacheKey), 0);
        }else{
            inheritProgressIfNeeded();
            try{
                int playerType = mVodPlayerCfg.getInt("pl");
                if(playerType==1){
                    mController.mSubtitleView.setVisibility(View.VISIBLE);
                }else {
                    mController.mSubtitleView.setVisibility(View.GONE);
                }
            }catch (JSONException e) {
                e.printStackTrace();
            }
        }

        if(Jianpian.isJpUrl(vs.url)){//荐片地址特殊判断
            String jp_url= vs.url;
            mController.showParse(false);
            if(vs.url.startsWith("tvbox-xg:")){
                playUrl(Jianpian.JPUrlDec(jp_url.substring(9)), null);
            }else {
                playUrl(Jianpian.JPUrlDec(jp_url), null);
            }
            return;
        }
        if (Thunder.play(vs.url, new Thunder.ThunderCallback() {
            @Override
            public void status(int code, String info) {
                if (code < 0) {
                    setTip(info, false, true);
                } else {
                    setTip(info, true, false);
                }
            }

            @Override
            public void list(Map<Integer, String> urlMap) {
            }

            @Override
            public void play(String url) {
                playUrl(url, null);
            }
        })) {
            mController.showParse(false);
            return;
        }
        sourceViewModel.getPlay(sourceKey, mVodInfo.playFlag, progressKey, vs.url, subtitleCacheKey);
    }

    private void inheritProgressIfNeeded() {
        try {
            if (TextUtils.isEmpty(inheritProgressKey) || TextUtils.isEmpty(progressKey)) return;
            if (TextUtils.equals(inheritProgressKey, progressKey)) return;
            if (inheritProgress <= 0) return;
            Object targetCache = CacheManager.getCache(MD5.string2MD5(progressKey));
            if (targetCache == null) {
                CacheManager.save(MD5.string2MD5(progressKey), inheritProgress);
            }
        } finally {
            inheritProgressKey = null;
            inheritProgress = 0;
        }
    }

    private String playSubtitle;
    private String subtitleCacheKey;
    private String progressKey;
    private String inheritProgressKey;
    private long inheritProgress;
    private String parseFlag;
    private String webUrl;
    private String webUserAgent;
    private HashMap<String, String > webHeaderMap;
    private String webPlayUrl;
    private String m3u8ProxyUrl;
    private String m3u8SourceUrl;

    private void initParse(String flag, boolean useParse, String playUrl, final String url) {
        parseFlag = flag;
        webUrl = url;
        ParseBean parseBean = null;
        mController.showParse(useParse);
        if (useParse) {
            parseBean = ApiConfig.get().getDefaultParse();
        } else {
            if (playUrl.startsWith("json:")) {
                parseBean = new ParseBean();
                parseBean.setType(1);
                parseBean.setUrl(playUrl.substring(5));
            } else if (playUrl.startsWith("parse:")) {
                String parseRedirect = playUrl.substring(6);
                for (ParseBean pb : ApiConfig.get().getParseBeanList()) {
                    if (pb.getName().equals(parseRedirect)) {
                        parseBean = pb;
                        break;
                    }
                }
            }
            if (parseBean == null) {
                parseBean = new ParseBean();
                parseBean.setType(0);
                parseBean.setUrl(playUrl);
            }
        }
        doParse(parseBean);
    }

    JSONObject jsonParse(String input, String json) throws JSONException {
        JSONObject jsonPlayData = new JSONObject(json);
        JSONObject playData = jsonPlayData.optJSONObject("data");
        if (playData == null) {
            playData = jsonPlayData;
        }
        String url = playData.optString("url", jsonPlayData.optString("url", ""));
        if (url.startsWith("//")) {
            url = "http:" + url;
        }
        boolean parse = false;
        if (url.startsWith("video://")) {
            url = url.substring(8);
            parse = true;
        }
        url = DefaultConfig.checkReplaceProxy(url);
        if (!url.startsWith("http") && !url.startsWith("data:application")) {
            return null;
        }
        parse = parse || playData.optInt("parse", jsonPlayData.optInt("parse", 0)) == 1;
        JSONObject headers = new JSONObject();
        HashMap<String, String> headerMap = getHeaders(jsonPlayData);
        HashMap<String, String> dataHeaderMap = getHeaders(playData);
        if (headerMap != null) putHeaders(headers, headerMap);
        if (dataHeaderMap != null) putHeaders(headers, dataHeaderMap);
        String ua = playData.optString("user-agent", jsonPlayData.optString("user-agent", ""));
        if (ua.trim().length() > 0) {
            headers.put("User-Agent", " " + ua);
        }
        String referer = playData.optString("referer", jsonPlayData.optString("referer", ""));
        if (referer.trim().length() > 0) {
            headers.put("Referer", " " + referer);
        }
        JSONObject taskResult = new JSONObject();
        taskResult.put("header", headers);
        taskResult.put("url", url);
        taskResult.put("parse", parse ? 1 : 0);
        return taskResult;
    }

    private HashMap<String, String> getHeaders(JSONObject object) {
        if (object == null) return null;
        HashMap<String, String> headers = new HashMap<>();
        appendHeaders(headers, object.opt("header"));
        appendHeaders(headers, object.opt("headers"));
        return headers.isEmpty() ? null : headers;
    }

    private void appendHeaders(HashMap<String, String> headers, Object rawHeaders) {
        if (rawHeaders == null || rawHeaders == JSONObject.NULL) return;
        try {
            JSONObject json = null;
            if (rawHeaders instanceof JSONObject) {
                json = (JSONObject) rawHeaders;
            } else if (rawHeaders instanceof String) {
                String text = ((String) rawHeaders).trim();
                if (!TextUtils.isEmpty(text)) {
                    json = new JSONObject(text);
                }
            }
            if (json == null) return;
            Iterator<String> keys = json.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (!TextUtils.isEmpty(key)) {
                    headers.put(key, json.optString(key, ""));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void putHeaders(JSONObject target, HashMap<String, String> headers) throws JSONException {
        if (target == null || headers == null) return;
        for (String key : headers.keySet()) {
            target.put(key, headers.get(key));
        }
    }

    private String getHeaderValue(HashMap<String, String> headers, String name) {
        if (headers == null || name == null) return null;
        for (String key : headers.keySet()) {
            if (name.equalsIgnoreCase(key)) {
                return headers.get(key);
            }
        }
        return null;
    }

    void startResolvePlayUrlTimeout() {
        cancelPlayTimeout();
        mHandler.sendEmptyMessageDelayed(MSG_RESOLVE_PLAY_URL_TIMEOUT, getResolvePlayUrlTimeoutMs());
    }

    private long getResolvePlayUrlTimeoutMs() {
        if (sourceBean == null) return RESOLVE_PLAY_URL_TIMEOUT_MS;
        return Math.max(RESOLVE_PLAY_URL_TIMEOUT_MS, (sourceBean.getPlayTimeoutSeconds() + 1L) * 1000L);
    }

    void startSwitchLinePlayTimeout() {
        if (!allowAutoSwitchLine) {
            cancelPlayTimeout();
            return;
        }
        cancelPlayTimeout();
        LOG.i("echo-switchLinePlay start timeout");
        mHandler.sendEmptyMessageDelayed(MSG_SWITCH_LINE_PLAY_TIMEOUT, SWITCH_LINE_PLAY_TIMEOUT_MS);
    }

    void cancelSwitchLinePlayTimeout() {
        cancelPlayTimeout();
    }

    void cancelPlayTimeout() {
        mHandler.removeMessages(MSG_RESOLVE_PLAY_URL_TIMEOUT);
        mHandler.removeMessages(MSG_SWITCH_LINE_PLAY_TIMEOUT);
    }

    public void setAutoSwitchLineEnabled(boolean enabled) {
        allowAutoSwitchLine = enabled;
        if (!enabled) {
            cancelPlayTimeout();
            triedLineFlags.clear();
        }
    }

    public void setPreviewMode(boolean previewMode) {
        this.previewMode = previewMode;
        if (mController != null) {
            mController.setPreviewMode(previewMode);
            mController.mLyricView.setTextSize(previewMode ? 16 : 24);
        }
    }

    /* ==================== 画中画 / 小窗（悬浮窗） ==================== */

    /** 本 fragment 的视频当前是否处于悬浮小窗中 */
    private boolean floatMode;
    /** 进入小窗时在原页面隐藏的浮层（弹幕 / 加载 / 错误图标），收回时恢复 */
    private final java.util.ArrayList<View> floatHiddenViews = new java.util.ArrayList<>();
    private final java.util.ArrayList<Integer> floatHiddenVis = new java.util.ArrayList<>();

    public boolean isInFloatMode() {
        return floatMode;
    }

    /** 小窗播放入口：播放器锁定键对侧的 tv_pip 按钮；读取 PIP_MODE 三态分发 */
    public void enterFloatPlayback() {
        if (mVideoView == null || mController == null || !isAdded()) return;
        int pipConfig = Hawk.get(HawkConfig.PIP_MODE, HawkConfig.PIP_MODE_SYSTEM);
        FloatPlayWindow floatWindow = FloatPlayWindow.get();
        try {
            if (floatWindow.isOwner(this)) {
                // 已在窗口：再点一次入口按钮 = 收回全屏
                floatWindow.recall(false);
                return;
            }
            // 画中画已关闭：不进入任何小窗
            if (pipConfig == HawkConfig.PIP_MODE_OFF) {
                GlassTip.show(requireContext(), "画中画已在设置中关闭");
                return;
            }
            // 应用内唯一小窗：现存的旧悬浮窗内容被顶替（会先停掉并释放旧播放）
            if (floatWindow.isShowing()) {
                floatWindow.recall(true);
            }
            // 系统 PiP（Mode 0，默认）：Activity 整窗进入 PiP，mVideoView 原地不动，
            // Surface / 解码零迁移 —— 这是它稳定省电的原因
            if (pipConfig == HawkConfig.PIP_MODE_SYSTEM) {
                // 顶部落位 + 平台不支持系统 PiP 定位（Android 13 及以下）：改走自定义小窗；
                // 没授权悬浮窗时提示一次并回落系统 PiP（该平台的系统小窗固定在底部）
                if (PipHelper.shouldUseOverlayForTopPosition()) {
                    if (!FloatPlayWindow.hasOverlayPermission(requireContext())) {
                        GlassTip.show(requireContext(), "顶部小窗需要「显示在其他应用上层」权限，本次先使用系统画中画");
                    } else if (enterOverlayWindowNow(true)) {
                        return;
                    }
                }
                if (!PipHelper.isSupported(requireContext())) {
                    GlassTip.show(requireContext(), "系统画中画需要 Android 8.0+，可在设置中改用自定义画中画");
                    return;
                }
                PipHelper.logSurfaceIdentity("pip-enter", mVideoView);
                // 转场前预提升：PiP 窗口渲染整个 Activity 窗口，预览布局在缩放动画
                // 中途重排会跳帧；先在转场开始前铺满窗口（低版本 ROM 没有转场前回调，
                // 只能由已知的进入时机主动做，见 DetailActivity#preparePipPromotion）
                promotePreviewForPip();
                if (!PipHelper.enter(requireActivity(), currentVideoRatio())) {
                    cancelPipPromotion();
                    GlassTip.show(requireContext(), "系统画中画启动失败");
                }
                return;
            }
            // 自定义 Overlay（Mode 1）：走悬浮窗 reparent 路径（同一 mVideoView，不重建）
            // 内核兼容软防线（Phase C）：SurfaceView 跨窗口 reparent + 矩阵缩放的兼容性
            // 弱于 TextureView，软提示不改配置（IJK/EXO 均走同一 VideoView，无需特判内核类型）
            if (enterOverlayWindowNow(true)) {
                return;
            }
        } catch (Throwable th) {
            th.printStackTrace();
            recoverFloatUi();
        }
    }

    /**
     * 进入自定义 Overlay 小窗（手动入口与「自动画中画」共用）。
     *
     * @param showRenderTip 是否弹 SurfaceView 渲染软提示（自动触发时静默）
     * @return true=已进入小窗（调用方应立即返回）；false=未进入（权限缺失等）
     */
    private boolean enterOverlayWindowNow(boolean showRenderTip) {
        try {
            if (showRenderTip) {
                try {
                    JSONObject cfgForRender = mVodPlayerCfg;
                    int renderType = cfgForRender == null
                            ? Hawk.get(HawkConfig.PLAY_RENDER, 0) : cfgForRender.optInt("pr", Hawk.get(HawkConfig.PLAY_RENDER, 0));
                    if (renderType == 1) {
                        GlassTip.show(requireContext(), "当前为 SurfaceView 渲染，小窗缩放建议改用 TextureView（我的→播放设定→渲染方式）");
                    }
                } catch (Throwable ignore) {
                }
            }
            if (!FloatPlayWindow.hasOverlayPermission(requireContext())) {
                if (showRenderTip) {
                    GlassTip.show(requireContext(), "小窗播放需要「显示在其他应用上层」权限，请在打开的设置页中开启");
                    FloatPlayWindow.openOverlayPermission(requireActivity());
                }
                return false;
            }
            floatMode = true;
            mController.setFloatMode(true);
            hideFloatOverlayViews();
            PipHelper.logSurfaceIdentity("overlay-enter", mVideoView);
            // 入场动效起点：播放器此刻在屏幕上的可见区域（预览框或全屏）。小窗会先出现在
            // 这里再收缩到顶部小窗，同时应用整体退场——观感是「画面从页面里收成小窗」，
            // 而不是「瞬间切到另一个窗口」。
            Rect fromRect = null;
            try {
                // getGlobalVisibleRect 返回的是「窗口内坐标」，窗口坐标需换算成屏幕坐标，
                // 才能直接作为 TYPE_APPLICATION_OVERLAY 的 x/y（状态栏/挖孔会有偏移）
                Rect visible = new Rect();
                int[] locScreen = new int[2];
                int[] locWindow = new int[2];
                mVideoView.getLocationOnScreen(locScreen);
                mVideoView.getLocationInWindow(locWindow);
                if (mVideoView.getGlobalVisibleRect(visible) && !visible.isEmpty()) {
                    visible.offset(locScreen[0] - locWindow[0], locScreen[1] - locWindow[1]);
                    fromRect = visible;
                }
            } catch (Throwable ignore) {
            }
            final Activity host = getActivity();
            final boolean manualTrigger = showRenderTip;
            boolean ok = FloatPlayWindow.get().enter(requireContext(), mVideoView, mController, this,
                    currentVideoRatio(), fromRect, new Runnable() {
                        @Override
                        public void run() {
                            // 小窗已显示首帧：应用整体退场，与小窗收缩动效同时发生。
                            // 手动触发且未全屏：应用窗口自底部向上收起，收起完成再退后台，
                            // 最终屏幕上只留下顶部小窗；自动触发（按 Home / 切应用）时系统
                            // 已有自己的退场转场，直接退到后台避免两组动画叠加。
                            try {
                                if (host == null || host.isFinishing()) return;
                                if (manualTrigger && host instanceof DetailActivity) {
                                    ((DetailActivity) host).collapseToBackWithAnimation();
                                } else {
                                    host.moveTaskToBack(true);
                                }
                            } catch (Throwable ignore) {
                            }
                        }
                    });
            if (!ok) {
                recoverFloatUi();
                return false;
            }
            return true;
        } catch (Throwable th) {
            th.printStackTrace();
            recoverFloatUi();
            return false;
        }
    }

    /**
     * 「自动画中画」触发点：DetailActivity.onUserLeaveHint 转发（用户按 Home /
     * 切换到其他应用时系统回调）。按 PIP_MODE 分发：
     * <ul>
     *     <li>系统 PiP（Mode 0）：Android 12+ 由 {@code setAutoEnterEnabled} 原生接管，
     *         此处不再手动触发；Android 8~11 在此手动进入；</li>
     *     <li>自定义 Overlay（Mode 1）：任何版本都走悬浮窗路径；</li>
     *     <li>关闭（Mode 2）或开关未开：不动作。</li>
     * </ul>
     * 仅在「正在播放视频」（非暂停、非纯音频、非预览退出）时触发，避免把暂停画面顶进小窗。
     */
    public void autoEnterOnUserLeave() {
        try {
            if (!Hawk.get(HawkConfig.PIP_AUTO_ENTER, false)) return;
            if (mVideoView == null || mController == null || !isAdded()) return;
            if (floatMode || pipModeActive || PipHelper.isInPip(getActivity())) return;
            if (hasAudioOnlyPlayback() || exitingPreview) return;
            // 预览（未全屏）播放中切走也弹小窗：进入 PiP 前宿主会把播放器布局
            // 提升为全屏（promotePreviewForPip / 兜底 onPictureInPictureModeChanged），
            // 窗口内是干净视频；自定义 Overlay 直接 reparent 视频视图，天然干净
            if (mVideoView.getCurrentPlayState() != VideoView.STATE_PLAYING) return;
            int pipConfig = Hawk.get(HawkConfig.PIP_MODE, HawkConfig.PIP_MODE_SYSTEM);
            if (pipConfig == HawkConfig.PIP_MODE_OFF) return;
            if (pipConfig == HawkConfig.PIP_MODE_SYSTEM) {
                // 顶部落位 + 系统 PiP 不支持定位（Android 13 及以下）：自动切自定义小窗
                // （无悬浮窗权限时静默放弃，避免把系统 PiP 强行顶到底部打断用户）
                if (PipHelper.shouldUseOverlayForTopPosition()) {
                    if (!FloatPlayWindow.hasOverlayPermission(requireContext())) return;
                    PipHelper.logSurfaceIdentity("overlay-auto-enter-top", mVideoView);
                    enterOverlayWindowNow(false);
                    return;
                }
                // Android 12+：syncAutoEnterParams 已把 autoEnter 交给系统，离开时系统自动进入；
                // 此处再调 enterPictureInPictureMode 会与系统路径叠加，跳过。但本回调发生在
                // 系统 PiP 转场之前，正好用来提前铺满布局（低版本 ROM 没有转场前回调）
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    promotePreviewForPip();
                    return;
                }
                if (!PipHelper.isSupported(requireContext())) return;
                PipHelper.logSurfaceIdentity("pip-auto-enter", mVideoView);
                promotePreviewForPip();
                if (!PipHelper.enter(requireActivity(), currentVideoRatio())) {
                    cancelPipPromotion();
                }
                return;
            }
            // 自定义 Overlay：悬浮窗与系统 autoEnter 无关，任何版本走这里（静默，不弹提示）
            if (!FloatPlayWindow.hasOverlayPermission(requireContext())) return;
            PipHelper.logSurfaceIdentity("overlay-auto-enter", mVideoView);
            enterOverlayWindowNow(false);
        } catch (Throwable th) {
            th.printStackTrace();
        }
    }

    /**
     * PiP 转场前预提升宿主布局（预览未全屏时铺满窗口），由已知的进入时机调用：
     * 手动小窗按钮、自动画中画（8~11 手动进入 / 12+ 交给系统前的 onUserLeaveHint）。
     * 真正进入 PiP 后仍会走 onPictureInPictureModeChanged 兜底；未进入则自动还原。
     */
    private void promotePreviewForPip() {
        try {
            Activity act = getActivity();
            if (act instanceof DetailActivity) {
                ((DetailActivity) act).preparePipPromotion(currentVideoRatio());
            }
        } catch (Throwable ignored) {
        }
    }

    /** 系统拒绝进入 PiP 时立即还原预提升的布局（不等待兜底定时器） */
    private void cancelPipPromotion() {
        try {
            Activity act = getActivity();
            if (act instanceof DetailActivity) {
                ((DetailActivity) act).cancelPipPromotion();
            }
        } catch (Throwable ignored) {
        }
    }

    /** PiP 模式切换（DetailActivity.onPictureInPictureModeChanged 转发） */    public void setPipModeChanged(boolean inPip) {
        boolean changed = pipModeActive != inPip;
        pipModeActive = inPip;
        try {
            if (inPip) {
                // 到这一步系统已经整窗接管了画面：控制器抽稀 + 隐藏浮层（弹幕/加载/错误）
                if (mController != null && !floatMode) mController.setFloatMode(true);
                hideFloatOverlayViews();
                setupPipOverlay();
            } else {
                teardownPipOverlay();
                restoreFloatOverlayViews();
                if (mController != null && !floatMode) mController.setFloatMode(false);
            }
        } catch (Throwable th) {
            th.printStackTrace();
        }
        if (changed) {
            PipHelper.logSurfaceIdentity(inPip ? "pip-entered" : "pip-exited", mVideoView);
            if (!inPip) updateMusicSession();
        }
    }

    /* ==================== 系统 PiP 控件层 ==================== */

    /** PiP 内轻点画面呼出 播放/暂停 胶囊；再次轻点或 3.5 秒后自动消失 */
    private void setupPipOverlay() {
        if (floatMode || mVideoView == null || pipOverlay != null || !isAdded()) return;
        try {
            final GestureDetector detector = new GestureDetector(requireContext(),
                    new GestureDetector.SimpleOnGestureListener() {
                        @Override
                        public boolean onSingleTapConfirmed(MotionEvent e) {
                            togglePipControls();
                            return true;
                        }
                    });
            // 轻点命中层：盖在视频（此时控制器已抽稀隐藏）之上，负责呼出 / 隐藏控件
            FrameLayout catcher = new FrameLayout(requireContext());
            catcher.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            catcher.setClickable(true);
            catcher.setLongClickable(false);
            catcher.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    detector.onTouchEvent(event);
                    return true;
                }
            });

            // 控件行：回全屏 + 播放/暂停（与悬浮小窗一致的最小集合）
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setVisibility(View.GONE);

            ImageView expand = new ImageView(requireContext());
            LinearLayout.LayoutParams expandLp = new LinearLayout.LayoutParams(pipDp(34), pipDp(34));
            expandLp.setMarginEnd(pipDp(8));
            expand.setLayoutParams(expandLp);
            expand.setBackgroundResource(R.drawable.bg_player_circle);
            expand.setPadding(pipDp(8), pipDp(8), pipDp(8), pipDp(8));
            expand.setImageResource(R.drawable.ic_player_fullscreen);
            expand.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        PipHelper.expand(requireActivity());
                    } catch (Throwable ignore) {
                    }
                }
            });
            row.addView(expand);

            ImageView play = new ImageView(requireContext());
            LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(pipDp(34), pipDp(34));
            play.setLayoutParams(playLp);
            play.setBackgroundResource(R.drawable.bg_player_circle);
            play.setPadding(pipDp(8), pipDp(8), pipDp(8), pipDp(8));
            play.setImageResource(R.drawable.ic_player_play);
            play.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    togglePipPlayback();
                }
            });
            row.addView(play);
            pipPlayBtn = play;

            FrameLayout.LayoutParams rowLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.gravity = Gravity.BOTTOM | Gravity.START;
            int margin = pipDp(10);
            rowLp.setMargins(margin, 0, margin, margin);
            catcher.addView(row, rowLp);
            pipControlRow = row;

            // 插在播放器视图最上层（addDisplay / artwork 都在 index 0 侧，不被顶掉）
            mVideoView.addView(catcher, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            pipOverlay = catcher;
        } catch (Throwable th) {
            th.printStackTrace();
        }
    }

    private void teardownPipOverlay() {
        pipOverlayHandler.removeCallbacks(pipOverlayAutoHide);
        if (pipOverlay != null && mVideoView != null) {
            try {
                mVideoView.removeView(pipOverlay);
            } catch (Throwable ignore) {
            }
        }
        pipOverlay = null;
        pipControlRow = null;
        pipPlayBtn = null;
    }

    /** 轻点逻辑：控件隐藏 → 呼出并启动定时；控件已显示 → 立即隐藏 */
    private void togglePipControls() {
        if (pipControlRow == null) return;
        boolean show = pipControlRow.getVisibility() != View.VISIBLE;
        pipOverlayHandler.removeCallbacks(pipOverlayAutoHide);
        if (show) {
            updatePipOverlayIcon();
            pipControlRow.setVisibility(View.VISIBLE);
            pipOverlayHandler.postDelayed(pipOverlayAutoHide, PIP_CONTROLS_AUTO_HIDE_MS);
        } else {
            pipControlRow.setVisibility(View.GONE);
        }
    }

    private void hidePipControls() {
        pipOverlayHandler.removeCallbacks(pipOverlayAutoHide);
        if (pipControlRow != null) {
            pipControlRow.setVisibility(View.GONE);
        }
    }

    private void togglePipPlayback() {
        if (mVideoView == null) return;
        try {
            int state = mVideoView.getCurrentPlayState();
            if (state == VideoView.STATE_PAUSED) {
                mVideoView.resume();
            } else if (state == VideoView.STATE_PLAYING) {
                mVideoView.pause();
            } else {
                mVideoView.start();
            }
        } catch (Throwable ignore) {
        }
        updatePipOverlayIcon();
        // 操作过控件后重新计时，与「等一段时间自己消失」一致
        pipOverlayHandler.removeCallbacks(pipOverlayAutoHide);
        pipOverlayHandler.postDelayed(pipOverlayAutoHide, PIP_CONTROLS_AUTO_HIDE_MS);
    }

    private void updatePipOverlayIcon() {
        if (pipPlayBtn == null || mVideoView == null) return;
        try {
            boolean playing = mVideoView.getCurrentPlayState() == VideoView.STATE_PLAYING;
            pipPlayBtn.setImageResource(playing ? R.drawable.ic_player_pause : R.drawable.ic_player_play);
        } catch (Throwable ignore) {
        }
    }

    private int pipDp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    public boolean isInPipMode() {
        return pipModeActive;
    }

    /** 当前视频原始宽高比（w/h），PiP / 小窗初始形状与比例锁共用 */
    private float currentVideoRatio() {
        float ratio = 16f / 9f;
        try {
            int[] size = mVideoView == null ? null : mVideoView.getVideoSize();
            if (size != null && size[0] > 0 && size[1] > 0) {
                ratio = size[0] * 1f / size[1];
            }
        } catch (Throwable ignore) {
        }
        return ratio;
    }

    /** 进入小窗失败 / 异常时把本页 UI 还原到正常播放状态 */
    private void recoverFloatUi() {
        floatMode = false;
        restoreFloatOverlayViews();
        if (mController != null) mController.setFloatMode(false);
    }

    /** 小窗期间留在原页面的浮层（弹幕 / 加载态 / 错误图标）整个隐藏，避免空页面上鬼影 */
    private void hideFloatOverlayViews() {
        try {
            View root = getView();
            if (root == null) return;
            int[] ids = {R.id.danmaku, R.id.play_loading, R.id.play_load_error};
            for (int id : ids) {
                View v = root.findViewById(id);
                if (v == null || v.getVisibility() == GONE_STATE) continue;
                floatHiddenViews.add(v);
                floatHiddenVis.add(v.getVisibility());
                v.setVisibility(GONE_STATE);
            }
        } catch (Throwable th) {
            th.printStackTrace();
        }
    }

    private void restoreFloatOverlayViews() {
        try {
            for (int i = 0; i < floatHiddenViews.size(); i++) {
                floatHiddenViews.get(i).setVisibility(floatHiddenVis.get(i));
            }
        } catch (Throwable ignore) {
        }
        floatHiddenViews.clear();
        floatHiddenVis.clear();
    }

    private static final int GONE_STATE = View.GONE;

    @Override
    public void onFloatRecall(boolean releasePlayer) {
        // FloatPlayWindow 已先把播放器视图挂回原页面，这里恢复本页 UI
        PipHelper.logSurfaceIdentity("overlay-recall", mVideoView);
        recoverFloatUi();
        if (releasePlayer) {
            // 旧播放被新的小窗顶替：停止并释放
            if (mVideoView != null) {
                mVideoView.release();
            }
            return;
        }
        // 正常收回：视频继续播（小窗期间从未暂停）
        if (mVideoView != null && mVideoView.getCurrentPlayState() == VideoView.STATE_PAUSED) {
            mVideoView.resume();
        }
        mController.showControls();
        // 进入小窗时把整个应用退到了后台，这里把本页面带回前台
        bringActivityToFront();
    }

    /** 把进入小窗时退到后台的详情页整个任务拉回前台 */
    private void bringActivityToFront() {
        Activity act = null;
        try {
            act = getActivity();
            if (act == null || act.isFinishing()) return;
            android.app.ActivityManager am = (android.app.ActivityManager)
                    act.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null || act.getTaskId() == 0) throw new IllegalStateException("no task");
            am.moveTaskToFront(act.getTaskId(), android.app.ActivityManager.MOVE_TASK_NO_USER_ACTION);
        } catch (Throwable th) {
            // 兜底：走启动器意图回到应用首页
            try {
                if (act != null) {
                    Intent launch = act.getPackageManager().getLaunchIntentForPackage(act.getPackageName());
                    if (launch != null) act.startActivity(launch);
                }
            } catch (Throwable ignore) {
            }
        }
    }

    /** 显示/隐藏播放器控制条（详情页点击预览区域时调用） */
    public void toggleControls() {
        if (mController != null) {
            mController.toggleControls();
        }
    }

    /** 显示控制条 */
    public void showControls() {
        if (mController != null) {
            mController.showControls();
        }
    }

    /** 控制条是否可见 */
    public boolean isControlsVisible() {
        return mController != null && mController.isControlsVisible();
    }

    public void pauseForHidden() {
        cancelPlayTimeout();
        stopParse();
        playbackStarted = false;
        if (mVideoView != null) {
            mVideoView.pause();
            mVideoView.release();
        }
        mController.stopOther();
        resetDanmuState();
        webPlayUrl = null;
        webHeaderMap = null;
        initParseLoadFound();
    }

    void markPlaybackStarted() {
        playbackStarted = true;
        cancelPlayTimeout();
    }

    boolean isPlaybackStarted() {
        if (playbackStarted) return true;
        if (mVideoView == null) return false;
        int state = mVideoView.getCurrentPlayState();
        return isStartedPlayState(state) || hasPlaybackProgress(mVideoView.getCurrentPosition()) || mVideoView.isPlaying();
    }

    boolean isStartedPlayState(int state) {
        return state == VideoView.STATE_PREPARED || state == VideoView.STATE_BUFFERED || state == VideoView.STATE_PLAYING;
    }

    boolean hasPlaybackProgress(long progress) {
        return progress > Math.max(playTimeoutBasePosition, 0) + 1000;
    }

    void handleResolvePlayUrlTimeout() {
        LOG.i("echo-resolvePlayUrl timeout, try next line");
        if (sourceViewModel != null) sourceViewModel.cancelPlayRequest();
        stopParse();
        if (!tryNextLineIfEnabled()) {
            stopMusicSessionForFailedPlayback();
            setTip("获取播放地址超时", false, true);
        }
    }

    void handleResolvePlayUrlFailed(String err) {
        LOG.i("echo-resolvePlayUrl failed, try next line: " + err);
        if (sourceViewModel != null) sourceViewModel.cancelPlayRequest();
        stopParse();
        if (tryNextLineIfEnabled()) return;
        cancelPlayTimeout();
        stopMusicSessionForFailedPlayback();
        setTip(err, false, true);
    }

    void handleSwitchLinePlayTimeout() {
        int state = mVideoView == null ? -1 : mVideoView.getCurrentPlayState();
        LOG.i("echo-switchLinePlay timeout state: " + state + ", started: " + playbackStarted);
        if (isPlaybackStarted()) {
            cancelPlayTimeout();
            hideTipOnUiThread();
            return;
        }
        LOG.i("echo-switchLinePlay timeout, try next line");
        stopParse();
        if (hasAutoSwitchedPlayer) {
            if (!tryNextLineIfEnabled()) {
                stopMusicSessionForFailedPlayback();
                setTip("播放超时", false, true);
            }
            return;
        }
        if (!autoRetry()) {
            stopMusicSessionForFailedPlayback();
            setTip("播放超时", false, true);
        }
    }

    void stopParse() {
        mHandler.removeMessages(MSG_PARSE_TIMEOUT);
        stopLoadWebView(false);
        OkGo.getInstance().cancelTag("play");
        OkGo.getInstance().cancelTag("json_jx");
        if (parseThreadPool != null) {
            try {
                parseThreadPool.shutdown();
                parseThreadPool = null;
            } catch (Throwable th) {
                th.printStackTrace();
            }
        }
    }

    ExecutorService parseThreadPool;

    private void doParse(ParseBean pb) {
        stopParse();
        initParseLoadFound();
        if (pb.getType() == 4) {
            parseMix(pb,true);
        }
        else if (pb.getType() == 0) {
            setTip("正在嗅探播放地址", true, false);
            mHandler.removeMessages(MSG_PARSE_TIMEOUT);
            mHandler.sendEmptyMessageDelayed(MSG_PARSE_TIMEOUT, 20 * 1000);
            if(pb.getExt()!=null){
                // 解析ext
                try {
                    HashMap<String, String> reqHeaders = new HashMap<>();
                    JSONObject jsonObject = new JSONObject(pb.getExt());
                    HashMap<String, String> headerMap = getHeaders(jsonObject);
                    if (headerMap != null) {
                        for (String key : headerMap.keySet()) {
                            if (key.equalsIgnoreCase("user-agent")) {
                                webUserAgent = headerMap.get(key).trim();
                            } else {
                                reqHeaders.put(key, headerMap.get(key));
                            }
                        }
                        if(reqHeaders.size()>0)webHeaderMap = reqHeaders;
                    }
                } catch (Throwable e) {
                    e.printStackTrace();
                }
            }
            loadWebView(pb.getUrl() + webUrl);

        } else if (pb.getType() == 1) { // json 解析
            setTip("正在解析播放地址", true, false);
            // 解析ext
            HttpHeaders reqHeaders = new HttpHeaders();
            try {
                JSONObject jsonObject = new JSONObject(pb.getExt());
                HashMap<String, String> headerMap = getHeaders(jsonObject);
                if (headerMap != null) {
                    for (String key : headerMap.keySet()) {
                        reqHeaders.put(key, headerMap.get(key));
                    }
                }
            } catch (Throwable e) {
                e.printStackTrace();
            }
            OkGo.<String>get(pb.getUrl() + mController.encodeUrl(webUrl))
                    .tag("json_jx")
                    .headers(reqHeaders)
                    .execute(new AbsCallback<String>() {
                        @Override
                        public String convertResponse(okhttp3.Response response) throws Throwable {
                            if (response.body() != null) {
                                return response.body().string();
                            } else {
                                throw new IllegalStateException("网络请求错误");
                            }
                        }

                        @Override
                        public void onSuccess(Response<String> response) {
                            String json = response.body();
                            try {
                                JSONObject rs = jsonParse(webUrl, json);
                                HashMap<String, String> headers = getHeaders(rs);
                                if (rs.optInt("parse", 0) == 1) {
                                    webHeaderMap = headers;
                                    if (headers != null) {
                                        webUserAgent = getHeaderValue(headers, "user-agent");
                                        if (webUserAgent != null) webUserAgent = webUserAgent.trim();
                                    }
                                    loadWebView(DefaultConfig.checkReplaceProxy(rs.getString("url")));
                                } else {
                                    playUrl(rs.getString("url"), headers);
                                }
                            } catch (Throwable e) {
                                e.printStackTrace();
                                errorWithRetry("解析错误", false);
                            }
                        }

                        @Override
                        public void onError(Response<String> response) {
                            super.onError(response);
                            errorWithRetry("解析错误", false);
                        }
                    });
        } else if (pb.getType() == 2) { // json 扩展
            setTip("正在解析播放地址", true, false);
            parseThreadPool = Executors.newSingleThreadExecutor();
            LinkedHashMap<String, String> jxs = new LinkedHashMap<>();
            for (ParseBean p : ApiConfig.get().getParseBeanList()) {
                if (p.getType() == 1) {
                    jxs.put(p.getName(), p.mixUrl());
                }
            }
            parseThreadPool.execute(new Runnable() {
                @Override
                public void run() {
                    JSONObject rs = ApiConfig.get().jsonExt(pb.getUrl(), jxs, webUrl);
                    if (rs == null || !rs.has("url") || rs.optString("url").isEmpty()) {
                        setTip("解析错误", false, true);
                    } else {
                        HashMap<String, String> headers = getHeaders(rs);
                        if (rs.has("jxFrom")) {
                            if(!isAdded())return;
                            requireActivity().runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    GlassTip.show(mContext, "解析来自:" + rs.optString("jxFrom"));
                                }
                            });
                        }
                        boolean parseWV = rs.optInt("parse", 0) == 1;
                        if (parseWV) {
                            String wvUrl = DefaultConfig.checkReplaceProxy(rs.optString("url", ""));
                            loadUrl(wvUrl);
                        } else {
                            playUrl(rs.optString("url", ""), headers);
                        }
                    }
                }
            });
        } else if (pb.getType() == 3) { // json 聚合
             parseMix(pb,false);
        }
    }

    private void parseMix(ParseBean pb,boolean isSuper)
    {
        setTip("正在解析播放地址", true, false);
        parseThreadPool = Executors.newSingleThreadExecutor();
        LinkedHashMap<String, HashMap<String, String>> jxs = new LinkedHashMap<>();
        LinkedHashMap<String, String> json_jxs = new LinkedHashMap<>();
        String extendName = "";
        for (ParseBean p : ApiConfig.get().getParseBeanList()) {
            HashMap<String, String> data = new HashMap<String, String>();
            data.put("url", p.getUrl());
            if (p.getUrl().equals(pb.getUrl())) {
                extendName = p.getName();
            }
            data.put("type", p.getType() + "");
            data.put("ext", p.getExt());
            jxs.put(p.getName(), data);

            if (p.getType() == 1) {
                json_jxs.put(p.getName(), p.mixUrl());
            }
        }
        String finalExtendName = extendName;
        parseThreadPool.execute(new Runnable() {
            @Override
            public void run() {
                if(isSuper){
                    //并发执行 嗅探和json
                    JSONObject rs = SuperParse.parse(jxs, parseFlag+"123", webUrl);
                    if (!rs.has("url") || rs.optString("url").isEmpty()) {
                        setTip("解析错误", false, true);
                    } else {
                        if (rs.has("parse") && rs.optInt("parse", 0) == 1) {
                            if (rs.has("ua")) {
                                webUserAgent = rs.optString("ua").trim();
                            }
                            setTip("超级解析中", true, false);

                            if(!isAdded())return;
                            requireActivity().runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    String mixParseUrl = DefaultConfig.checkReplaceProxy(rs.optString("url", ""));
                                    stopParse();
                                    mHandler.removeMessages(MSG_PARSE_TIMEOUT);
                                    mHandler.sendEmptyMessageDelayed(MSG_PARSE_TIMEOUT, 20 * 1000);
                                    loadWebView(mixParseUrl);
                                }
                            });
                            parseThreadPool.execute(new Runnable() {
                                @Override
                                public void run() {
                                    JSONObject res = SuperParse.doJsonJx(webUrl);
                                    rsJsonJX(res, true);
                                }
                            });
                        } else {
                            rsJsonJX(rs,false);
                        }
                    }
                }else {
                    JSONObject rs = ApiConfig.get().jsonExtMix(parseFlag + "111", pb.getUrl(), finalExtendName, jxs, webUrl);
                    if (rs == null || !rs.has("url") || rs.optString("url").isEmpty()) {
                        setTip("解析错误", false, true);
                    } else {
                        if (rs.has("parse") && rs.optInt("parse", 0) == 1) {
                            if (rs.has("ua")) {
                                webUserAgent = rs.optString("ua").trim();
                            }
                            if(!isAdded())return;
                            requireActivity().runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    String mixParseUrl = DefaultConfig.checkReplaceProxy(rs.optString("url", ""));
                                    stopParse();
                                    setTip("正在嗅探播放地址", true, false);
                                    mHandler.removeMessages(MSG_PARSE_TIMEOUT);
                                    mHandler.sendEmptyMessageDelayed(MSG_PARSE_TIMEOUT, 20 * 1000);
                                    loadWebView(mixParseUrl);
                                }
                            });
                        } else {
                            rsJsonJX(rs,false);
                        }
                    }
                }
            }
        });
    }

    private void rsJsonJX(JSONObject rs,boolean isSuper){
        if(isSuper){
            if(rs==null || !rs.has("url"))return;
            stopLoadWebView(false);
        }
        HashMap<String, String> headers = getHeaders(rs);
        if (rs.has("jxFrom")) {
            if(!isAdded())return;
            requireActivity().runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    GlassTip.show(mContext, "解析来自:" + rs.optString("jxFrom"));
                }
            });
        }
        playUrl(rs.optString("url", ""), headers);
    }
    public MyVideoView getPlayer() {
        return mVideoView;
    }

    public JsonObject getMediaInfo() {
        JsonObject info = new JsonObject();
        if (mVideoView == null) return info;
        try {
            int playState = mVideoView.getCurrentPlayState();
            int state;
            if (mVideoView.isPlaying()) state = 3;
            else if (playState == VideoView.STATE_BUFFERING) state = 1;
            else if (playState == VideoView.STATE_PAUSED || playState == VideoView.STATE_PREPARED
                    || playState == VideoView.STATE_BUFFERED) state = 2;
            else state = -1;
            info.addProperty("state", state);
            info.addProperty("speed", mVideoView.getSpeed());
            info.addProperty("duration", mVideoView.getDuration());
            info.addProperty("position", mVideoView.getCurrentPosition());
            info.addProperty("url", webPlayUrl == null ? "" : webPlayUrl);
            String title = "";
            String artist = "";
            String artwork = "";
            if (mVodInfo != null) {
                title = TextUtils.isEmpty(mVodInfo.name) ? "" : mVodInfo.name;
                VodInfo.VodSeries series = getCurrentSeries(mVodInfo.playFlag, mVodInfo.playIndex);
                if (series != null && !TextUtils.isEmpty(series.name)) artist = series.name;
                artwork = TextUtils.isEmpty(mVodInfo.pic) ? "" : mVodInfo.pic;
            }
            if (!TextUtils.isEmpty(playArtwork)) artwork = playArtwork;
            info.addProperty("title", title);
            info.addProperty("artist", artist);
            info.addProperty("artwork", artwork);
        } catch (Throwable th) {
            LOG.e("echo-media getMediaInfo error: " + th.getMessage());
        }
        return info;
    }

    // webview
    private XWalkView mXwalkWebView;
    private WebView mSysWebView;
    private final Map<String, Boolean> loadedUrls = new HashMap<>();
    private LinkedList<String> loadFoundVideoUrls = new LinkedList<>();
    private HashMap<String, HashMap<String, String>> loadFoundVideoUrlsHeader = new HashMap<>();
    private final AtomicInteger loadFoundCount = new AtomicInteger(0);

    void loadWebView(String url) {
        if (mSysWebView == null && mXwalkWebView == null) {
            boolean useSystemWebView = Hawk.get(HawkConfig.PARSE_WEBVIEW, true);
            if (!useSystemWebView) {
                XWalkUtils.tryUseXWalk(mContext, new XWalkUtils.XWalkState() {
                    @Override
                    public void success() {
                        initWebView(false);
                        loadUrl(url);
                    }

                    @Override
                    public void fail() {
                        GlassTip.show(mContext, "XWalkView不兼容，已替换为系统自带WebView");
                        initWebView(true);
                        loadUrl(url);
                    }

                    @Override
                    public void ignore() {
                        GlassTip.show(mContext, "XWalkView运行组件未下载，已替换为系统自带WebView");
                        initWebView(true);
                        loadUrl(url);
                    }
                });
            } else {
                initWebView(true);
                loadUrl(url);
            }
        } else {
            loadUrl(url);
        }
    }

    void initWebView(boolean useSystemWebView) {
        if (useSystemWebView) {
            mSysWebView = new MyWebView(mContext);
            configWebViewSys(mSysWebView);
        } else {
            mXwalkWebView = new MyXWalkView(mContext);
            configWebViewX5(mXwalkWebView);
        }
    }

    void loadUrl(String url) {
        if(!isAdded())return;
        requireActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (mXwalkWebView != null) {
                    mXwalkWebView.stopLoading();
                    if(webUserAgent != null) {
                        mXwalkWebView.getSettings().setUserAgentString(webUserAgent);
                    }
                    if(webHeaderMap != null){
                        mXwalkWebView.loadUrl(url,webHeaderMap);
                    }else {
                        mXwalkWebView.loadUrl(url);
                    }
                }
                if (mSysWebView != null) {
                    mSysWebView.stopLoading();
                    if(webUserAgent != null) {
                        mSysWebView.getSettings().setUserAgentString(webUserAgent);
                    }
                    if(webHeaderMap != null){
                        mSysWebView.loadUrl(url,webHeaderMap);
                    }else {
                        mSysWebView.loadUrl(url);
                    }
                }
            }
        });
    }

    void stopLoadWebView(boolean destroy) {
        if (mActivity == null) return;
        if(!isAdded())return;
        requireActivity().runOnUiThread(new Runnable() {
            @Override
            public void run() {

                if (mXwalkWebView != null) {
                    mXwalkWebView.stopLoading();
                    mXwalkWebView.loadUrl("about:blank");
                    if (destroy) {
                        mXwalkWebView.clearCache(true);
                        mXwalkWebView.removeAllViews();
                        mXwalkWebView.onDestroy();
                        mXwalkWebView = null;
                    }
                }
                if (mSysWebView != null) {
                    mSysWebView.stopLoading();
                    mSysWebView.loadUrl("about:blank");
                    if (destroy) {
                        mSysWebView.clearCache(true);
                        mSysWebView.removeAllViews();
                        mSysWebView.destroy();
                        mSysWebView = null;
                    }
                }
            }
        });
    }

    boolean checkVideoFormat(String url) {
        try{
            if (url.contains("url=http") || url.contains(".html")) {
                return false;
            }
            if (sourceBean.getType() == 3) {
                Spider sp = ApiConfig.get().getCSP(sourceBean);
                if (sp != null && sp.manualVideoCheck()){
                    return sp.isVideoFormat(url);
                }
            }
            return VideoParseRuler.checkIsVideoForParse(webUrl, url);
        }catch (Exception e){
            return false;
        }
    }

    class MyWebView extends WebView {
        public MyWebView(@NonNull Context context) {
            super(context);
        }

        @Override
        public void setOverScrollMode(int mode) {
            super.setOverScrollMode(mode);
            if (mContext instanceof Activity)
                AutoSize.autoConvertDensityOfCustomAdapt((Activity) mContext, PlayFragment.this);
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            return false;
        }
    }

    class MyXWalkView extends XWalkView {
        public MyXWalkView(Context context) {
            super(context);
        }

        @Override
        public void setOverScrollMode(int mode) {
            super.setOverScrollMode(mode);
            if (mContext instanceof Activity)
                AutoSize.autoConvertDensityOfCustomAdapt((Activity) mContext, PlayFragment.this);
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            return false;
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configWebViewSys(WebView webView) {
        if (webView == null) {
            return;
        }
        ViewGroup.LayoutParams layoutParams = Hawk.get(HawkConfig.DEBUG_OPEN, false)
                ? new ViewGroup.LayoutParams(800, 400) :
                new ViewGroup.LayoutParams(1, 1);
        webView.setFocusable(false);
        webView.setFocusableInTouchMode(false);
        webView.clearFocus();
        webView.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        if(!isAdded())return;
        requireActivity().addContentView(webView, layoutParams);
        /* 添加webView配置 */
        final WebSettings settings = webView.getSettings();
        settings.setNeedInitialFocus(false);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccess(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setDatabaseEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptEnabled(true);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            settings.setMediaPlaybackRequiresUserGesture(false);
        }
        if (Hawk.get(HawkConfig.DEBUG_OPEN, false)) {
            settings.setBlockNetworkImage(false);
        } else {
            settings.setBlockNetworkImage(true);
        }
        settings.setUseWideViewPort(true);
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setSupportMultipleWindows(false);
        settings.setLoadWithOverviewMode(true);
        settings.setBuiltInZoomControls(true);
        settings.setSupportZoom(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        /* 添加webView配置 */
        //设置编码
        settings.setDefaultTextEncodingName("utf-8");
        settings.setUserAgentString(webView.getSettings().getUserAgentString());

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                return false;
            }

            @Override
            public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                return true;
            }

            @Override
            public boolean onJsPrompt(WebView view, String url, String message, String defaultValue, JsPromptResult result) {
                return true;
            }
        });
        SysWebClient mSysWebClient = new SysWebClient();
        webView.setWebViewClient(mSysWebClient);
        webView.setBackgroundColor(Color.BLACK);
    }

    private class SysWebClient extends WebViewClient {

        @SuppressLint("WebViewClientOnReceivedSslError")
        @Override
        public void onReceivedSslError(WebView webView, SslErrorHandler sslErrorHandler, SslError sslError) {
            sslErrorHandler.proceed();
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return false;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return false;
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            super.onPageStarted( view,  url, favicon);
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            LOG.i("echo-onPageFinished url:" + url);
            if(!url.equals("about:blank")){
                mController.evaluateScript(sourceBean,url,view,null);
            }
        }

        WebResourceResponse checkIsVideo(String url, HashMap<String, String> headers) {
            if (url.endsWith("/favicon.ico")) {
                if (url.startsWith("http://127.0.0.1")) {
                    return new WebResourceResponse("image/x-icon", "UTF-8", null);
                }
                return null;
            }

            boolean isFilter = VideoParseRuler.isFilter(webUrl, url);
            if (isFilter) {
                LOG.i( "shouldInterceptLoadRequest filter:" + url);
                return null;
            }

            boolean ad;
            if (!loadedUrls.containsKey(url)) {
                ad = AdBlocker.isAd(url);
                loadedUrls.put(url, ad);
            } else {
                ad = Boolean.TRUE.equals(loadedUrls.get(url));
            }

            if (!ad) {
                if (checkVideoFormat(url)) {
                    loadFoundVideoUrls.add(url);
                    loadFoundVideoUrlsHeader.put(url, headers);
                    LOG.i("echo-loadFoundVideoUrl:" + url );
                    if (loadFoundCount.incrementAndGet() == 1) {
                        stopLoadWebView(false);
                        SuperParse.stopJsonJx();
                        url = loadFoundVideoUrls.poll();
                        mHandler.removeMessages(MSG_PARSE_TIMEOUT);
                        String cookie = CookieManager.getInstance().getCookie(url);
                        if(!TextUtils.isEmpty(cookie))headers.put("Cookie", " " + cookie);//携带cookie
                        playUrl(url, headers);
                    }
                }
            }

            return ad || loadFoundCount.get() > 0 ?
                    AdBlocker.createEmptyResource() :
                    null;
        }

        @Nullable
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
//            WebResourceResponse response = checkIsVideo(url, new HashMap<>());
            return null;
        }

        @Nullable
        @Override
        @TargetApi(Build.VERSION_CODES.LOLLIPOP)
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            String url = request.getUrl().toString();
            LOG.i("echo-shouldInterceptRequest url:" + url);
            HashMap<String, String> webHeaders = new HashMap<>();
            Map<String, String> hds = request.getRequestHeaders();
            if (hds != null && hds.keySet().size() > 0) {
                for (String k : hds.keySet()) {
                    if (k.equalsIgnoreCase("user-agent")
                            || k.equalsIgnoreCase("referer")
                            || k.equalsIgnoreCase("origin")) {
                        webHeaders.put(k," " + hds.get(k));
                    }
                }
            }
            return checkIsVideo(url, webHeaders);
        }

        @Override
        public void onLoadResource(WebView webView, String url) {
            super.onLoadResource(webView, url);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configWebViewX5(XWalkView webView) {
        if (webView == null) {
            return;
        }
        ViewGroup.LayoutParams layoutParams = Hawk.get(HawkConfig.DEBUG_OPEN, false)
                ? new ViewGroup.LayoutParams(800, 400) :
                new ViewGroup.LayoutParams(1, 1);
        webView.setFocusable(false);
        webView.setFocusableInTouchMode(false);
        webView.clearFocus();
        webView.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        if(!isAdded())return;
        requireActivity().addContentView(webView, layoutParams);
        /* 添加webView配置 */
        final XWalkSettings settings = webView.getSettings();
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccess(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setDatabaseEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptEnabled(true);

        if (Hawk.get(HawkConfig.DEBUG_OPEN, false)) {
            settings.setBlockNetworkImage(false);
        } else {
            settings.setBlockNetworkImage(true);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            settings.setMediaPlaybackRequiresUserGesture(false);
        }
        settings.setUseWideViewPort(true);
        settings.setDomStorageEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setSupportMultipleWindows(false);
        settings.setLoadWithOverviewMode(true);
        settings.setBuiltInZoomControls(true);
        settings.setSupportZoom(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.setBackgroundColor(Color.BLACK);
        webView.setUIClient(new XWalkUIClient(webView) {
            @Override
            public boolean onConsoleMessage(XWalkView view, String message, int lineNumber, String sourceId, ConsoleMessageType messageType) {
                return false;
            }

            @Override
            public boolean onJsAlert(XWalkView view, String url, String message, XWalkJavascriptResult result) {
                return true;
            }

            @Override
            public boolean onJsConfirm(XWalkView view, String url, String message, XWalkJavascriptResult result) {
                return true;
            }

            @Override
            public boolean onJsPrompt(XWalkView view, String url, String message, String defaultValue, XWalkJavascriptResult result) {
                return true;
            }
        });
        XWalkWebClient mX5WebClient = new XWalkWebClient(webView);
        webView.setResourceClient(mX5WebClient);
    }

    private class XWalkWebClient extends XWalkResourceClient {
        public XWalkWebClient(XWalkView view) {
            super(view);
        }

        @Override
        public void onDocumentLoadedInFrame(XWalkView view, long frameId) {
            super.onDocumentLoadedInFrame(view, frameId);
        }

        @Override
        public void onLoadStarted(XWalkView view, String url) {
            super.onLoadStarted(view, url);
        }

        @Override
        public void onLoadFinished(XWalkView view, String url) {
            super.onLoadFinished(view, url);
            LOG.i("echo-onLoadFinished url:" + url);
            if(!url.equals("about:blank")){
                mController.evaluateScript(sourceBean,url,null,view);
            }
        }

        @Override
        public void onProgressChanged(XWalkView view, int progressInPercent) {
            super.onProgressChanged(view, progressInPercent);
        }

        @Override
        public XWalkWebResourceResponse shouldInterceptLoadRequest(XWalkView view, XWalkWebResourceRequest request) {
            String url = request.getUrl().toString();
            LOG.i("echo-shouldInterceptLoadRequest url:" + url);
            // suppress favicon requests as we don't display them anywhere
            if (url.endsWith("/favicon.ico")) {
                if (url.startsWith("http://127.0.0.1")) {
                    return createXWalkWebResourceResponse("image/x-icon", "UTF-8", null);
                }
                return null;
            }

            boolean isFilter = VideoParseRuler.isFilter(webUrl, url);
            if (isFilter) {
                LOG.i( "shouldInterceptLoadRequest filter:" + url);
                return null;
            }

            boolean ad;
            if (!loadedUrls.containsKey(url)) {
                ad = AdBlocker.isAd(url);
                loadedUrls.put(url, ad);
            } else {
                ad = Boolean.TRUE.equals(loadedUrls.get(url));
            }
            if (!ad ) {
                if (checkVideoFormat(url)) {
                    HashMap<String, String> webHeaders = new HashMap<>();
                    Map<String, String> hds = request.getRequestHeaders();
                    if (hds != null && hds.keySet().size() > 0) {
                        for (String k : hds.keySet()) {
                            if (k.equalsIgnoreCase("user-agent")
                                    || k.equalsIgnoreCase("referer")
                                    || k.equalsIgnoreCase("origin")) {
                                webHeaders.put(k," " + hds.get(k));
                            }
                        }
                    }
                    loadFoundVideoUrls.add(url);
                    loadFoundVideoUrlsHeader.put(url, webHeaders);
                    LOG.i("echo-loadFoundVideoUrl:" + url );
                    if (loadFoundCount.incrementAndGet() == 1) {
                        stopLoadWebView(false);
                        SuperParse.stopJsonJx();
                        mHandler.removeMessages(MSG_PARSE_TIMEOUT);
                        url = loadFoundVideoUrls.poll();
                        String cookie = CookieManager.getInstance().getCookie(url);
                        if(!TextUtils.isEmpty(cookie))webHeaders.put("Cookie", " " + cookie);//携带cookie
                        playUrl(url, webHeaders);
                    }
                }
            }
            return ad || loadFoundCount.get() > 0 ?
                    createXWalkWebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream("".getBytes())) :
                    null;
        }

        @Override
        public boolean shouldOverrideUrlLoading(XWalkView view, String s) {
            return false;
        }

        @Override
        public void onReceivedSslError(XWalkView view, ValueCallback<Boolean> callback, SslError error) {
            callback.onReceiveValue(true);
        }
    }

}
