package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.ThemeUtil;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.base.BaseActivity;
import com.github.tvbox.osc.music.DesktopLyricWindow;
import com.github.tvbox.osc.music.LxSourceEngine;
import com.github.tvbox.osc.music.LxSourceScript;
import com.github.tvbox.osc.music.LxSourceStore;
import com.github.tvbox.osc.music.Lyric;
import com.github.tvbox.osc.music.MusicAudioCache;
import com.github.tvbox.osc.music.MusicLibrary;
import com.github.tvbox.osc.music.MusicSourceBalancer;
import com.github.tvbox.osc.music.MusicNotificationService;
import com.github.tvbox.osc.music.MusicStats;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.PlayHistory;
import com.github.tvbox.osc.music.PlayRecord;
import com.github.tvbox.osc.music.dsp.OutputRoute;
import com.github.tvbox.osc.music.dsp.SoundEffectEngine;
import com.github.tvbox.osc.music.dsp.SoundEffectRenderersFactory;
import com.github.tvbox.osc.music.dsp.SoundPreset;
import com.github.tvbox.osc.music.dsp.SoundPresetStore;
import com.github.tvbox.osc.music.dsp.SystemEffectDetector;
import com.github.tvbox.osc.music.compat.CompatState;
import com.github.tvbox.osc.music.compat.SystemAudioCompatManager;
import com.github.tvbox.osc.music.api.MusicBoard;
import com.github.tvbox.osc.music.api.MusicComment;
import com.github.tvbox.osc.music.api.MusicCommentApi;
import com.github.tvbox.osc.music.api.MusicPlaylist;
import com.github.tvbox.osc.music.api.PlatformApi;
import com.github.tvbox.osc.ui.dialog.ManualResolveDialog;
import com.github.tvbox.osc.ui.dialog.SourceUrlDialog;
import com.github.tvbox.osc.ui.dialog.StartupSectionDialog;
import com.github.tvbox.osc.ui.adapter.MusicPlaylistAdapter;
import com.github.tvbox.osc.ui.widget.ColorPickerView;
import com.github.tvbox.osc.ui.widget.GlassChip;
import com.github.tvbox.osc.ui.widget.GlassSurface;
import com.github.tvbox.osc.ui.widget.EffectEqView;
import com.github.tvbox.osc.ui.widget.MusicCoverView;
import com.github.tvbox.osc.ui.widget.MusicMiniPlayerView;
import com.github.tvbox.osc.util.LunarCalendarUtils;
import androidx.lifecycle.ViewModelProvider;
import com.bumptech.glide.Glide;
import androidx.media3.common.C;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.common.AudioAttributes;
import androidx.media3.exoplayer.DecoderReuseEvaluation;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.common.MimeTypes;

import org.json.JSONArray;
import org.json.JSONObject;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import com.github.tvbox.osc.util.FileUtils;
import com.github.tvbox.osc.util.GlassTip;
import com.github.tvbox.osc.util.MusicBackupUtil;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Calendar;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 音乐模块主 Activity（单 Activity 多页面宿主）。
 *
 * <p>播放器实例、LX 解析与播放队列、{@code PAGE_*} 页面路由、返回层级与跨页共享状态
 * 统一由本类持有；首页/曲库、搜索、歌词、收藏与歌单、设置、音效、评论七个页面域
 * 分别交给同包的 MusicHome/Search/Lyric/Collection/Settings/Effect/CommentController。</p>
 *
 * <p>不拆成多个独立 Activity 是因为 ExoPlayer 实例只应该有一份：
 * 切页时播放不能断，胶囊上的进度也要一直跟着走。</p>
 */
public class AudioPlayerActivity extends BaseActivity {

    // 分领域页面控制器：状态、路由与单实例播放器仍由本 Activity 统一持有
    final MusicHomeController homeController = new MusicHomeController(this);
    final MusicSearchController searchController = new MusicSearchController(this);
    final MusicLyricController lyricController = new MusicLyricController(this);
    final MusicCollectionController collectionController = new MusicCollectionController(this);
    final MusicQrTransferController qrTransferController = new MusicQrTransferController(this);
    final MusicSettingsController settingsController = new MusicSettingsController(this);
    final MusicEffectController effectController = new MusicEffectController(this);
    final MusicCommentController commentController = new MusicCommentController(this);

    static final int PAGE_HOME = 0;
    static final int PAGE_NOW_PLAYING = 1;
    static final int PAGE_SETTINGS = 2;
    static final int PAGE_MINE = 3;
    static final int PAGE_LYRIC = 4;
    static final int PAGE_FAVORITE = 5;
    static final int PAGE_RECENT = 6;
    static final int PAGE_LOCAL = 7;
    static final int PAGE_ADD_FROM_RECENT = 8;
    static final int PAGE_BATCH_SELECT = 9;
    static final int PAGE_PLAYLIST_BATCH = 10;
    static final int PAGE_SEARCH = 11;
    static final int PAGE_CUSTOM_PLAYLIST = 12;
    static final int PAGE_COLLECTION_DETAIL = 13;
    static final int PAGE_PLAYLIST_LIST = 14;
    static final int PAGE_PLAY_SETTINGS = 15;
    static final int PAGE_DESKTOP_LYRIC = 16;
    static final int PAGE_MUSIC_STATS = 17;
    static final int PAGE_QUALITY = 18;
    static final int PAGE_EFFECT = 19;
    static final int PAGE_PLATFORM_BOARDS = 20;
    static final int PAGE_BOARD_TRACKS = 21;
    /** 快速调节的频段映射：低音 31/62/125Hz，高音 4k/8k/16k，人声 500/1k/2k */
    static final int[] QUICK_BASS_BANDS = {0, 1, 2};
    static final int[] QUICK_TREBLE_BANDS = {7, 8, 9};
    static final int[] QUICK_VOCAL_BANDS = {4, 5, 6};
    /** 解析播放地址时最多再试几个平台，避免网络差时一直转 */
    private static final int FALLBACK_MAX_PLATFORMS = 4;
    /** 聚合源自己已经切过源，外层只少量兜底 */
    private static final int AGGREGATE_FALLBACK_MAX = 2;
    /** 确认没有可用音源后，等这么久自动切下一首 */
    private static final long AUTO_SKIP_DELAY_MS = 4000L;
    /** 音源一直加载不出来时，超过这个时间就按「没有源」处理 */
    private static final long ENGINE_LOAD_TIMEOUT_MS = 15_000L;
    /** 聚合源内部串多个平台，给更长的解析时间 */
    private static final long AGGREGATE_RESOLVE_TIMEOUT_MS = 45_000L;
    /** 限流时随机延迟 2~6 秒重试，而不是立刻切源 */
    private static final long RATE_LIMIT_RETRY_MIN_MS = 2000L;
    private static final long RATE_LIMIT_RETRY_MAX_MS = 6000L;
    /** 歌词跨平台找一圈的总超时，别让用户对着「加载中」干等 */
    static final long LYRIC_TIMEOUT_MS = 20_000L;
    /** 确认没歌词的曲目，1 分钟内不再重复打一圈接口 */
    static final long LYRIC_NEGATIVE_CACHE_MS = 60_000L;
    /** 暂停前淡出的时长；结尾淡出按剩余时长走，最多这么久 */
    private static final long FADE_OUT_MS = 240;
    /** 播放时淡入的时长 */
    private static final long FADE_IN_MS = 320;
    /** 距离结尾还有这么久就开始往下压音量 */
    private static final long END_FADE_WINDOW_MS = 1600;
    /** 通知栏进度刷新间隔，太快会一直重建通知 */
    private static final long NOTIFY_INTERVAL_MS = 1000;
    /** 全部歌单页搜索框展开后的宽度 */
    static final int SEARCH_SCOPE_GLOBAL = 0;
    static final int SEARCH_SCOPE_FAVORITE = 1;
    static final int SEARCH_SCOPE_PLAYLIST = 2;
    static final int SEARCH_SCOPE_COLLECTION = 3;
    static final int COLLECTION_CURATED = 0;
    static final int COLLECTION_PLAYLIST = 1;
    static final String PREF_FAV_SORT = "music_fav_sort";
    static final String PREF_FAV = "music_favorites";
    static final String PREF_RECENT = "music_recent";
    static final String PREF_COLLECT_PLAYLISTS = "music_collect_playlists";
    static final String PREF_RECENT_PLAYLISTS = "music_recent_playlists";
    static final String PREF_CUSTOM_PLAYLISTS = "music_custom_playlists";
    static final String PREF_LAST_PLAY = "music_last_play";
    static final String PREF_LYRIC_CONFIG = "music_lyric_config";
    /** 设置页各项开关 */
    static final String PREF_SETTINGS = "music_settings";
    static final String PREF_SEARCH_HISTORY = "music_search_history";
    static final String PREF_PL_SORT = "music_playlist_sort";
    static final String PREF_COL_SORT = "music_collection_sort";
    static final String KEY_TRACKS = "tracks";
    private static final int REQUEST_PICK_SOURCE = 0x51;
    static final int REQUEST_OVERLAY = 0x52;
    static final int REQUEST_EFFECT_EXPORT = 0x61;
    static final int REQUEST_EFFECT_IMPORT = 0x62;
    static final int REQUEST_PICK_PLAYLIST_COVER = 0x63;
    static final int REQUEST_MUSIC_BACKUP_EXPORT = 0x64;
    static final int REQUEST_MUSIC_BACKUP_IMPORT = 0x65;
    static final int REQUEST_QR_IMAGE_IMPORT = 0x66;
    static final int REQUEST_AIR_RECEIVE = 0x67;
    static final int REQUEST_COVER_PICK = 0x68;

    static final String[] QUALITIES = {"128k", "320k", "flac", "flac24bit"};
    private static final String[] QUALITY_LABELS = {"128k", "320k", "FLAC", "FLAC 24bit"};
    private static final int[] QUALITY_NAMES = {
            R.string.audio_quality_128, R.string.audio_quality_320,
            R.string.audio_quality_flac, R.string.audio_quality_flac24
    };
    private static final int[] QUALITY_SIZES = {
            R.string.music_quality_size_128, R.string.music_quality_size_320,
            R.string.music_quality_size_flac, R.string.music_quality_size_flac24
    };
    static final int[] TIMER_MINUTES = {0, 15, 30, 45, 60, 90, 120};
    static final int MODE_SEQUENCE = 0;
    static final int MODE_SINGLE = 1;

    /** 音频处理模式：自动让位 / 始终软件 / 始终系统 */
    static final int SYSTEM_EFFECT_AUTO = 0;
    static final int SYSTEM_EFFECT_SOFTWARE = 1;
    static final int SYSTEM_EFFECT_SYSTEM = 2;
    static final String KEY_SYSTEM_EFFECT_MODE = "system_effect_mode";

    private static final int[] CARD_COLORS = {
            0xFF3D6FB4, 0xFF2E8B72, 0xFF8A5AA8,
            0xFFB9722F, 0xFF4A6572, 0xFF9C4A5E
    };

    ExoPlayer player;
    /** 主题切换重建时从 ViewModel 接管的播放器实例（接管后立即从 ViewModel 摘除） */
    private ExoPlayer retainedPlayerForRestore;
    /** 本次 initPlayer 复用了旧播放器：跳过 restoreLastPlay 的重新 prepare，只重绑界面 */
    private boolean playerReusedOnRestore;
    final Handler progressHandler = new Handler(Looper.getMainLooper());
    final Random random = new Random();

    final List<MusicTrack> allTracks = new ArrayList<>();
    final List<MusicTrack> queue = new ArrayList<>();
    /** 首页「偶遇心动单曲」那一段，刷新键换的就是它 */
    final List<MusicTrack> singleTracks = new ArrayList<>();
    /** 五个平台随机汇总的歌曲池，首页三块内容都从这里取 */
    final List<MusicTrack> homeFeed = new ArrayList<>();
    final List<List<MusicTrack>> recommendGroups = new ArrayList<>();
    final List<List<MusicTrack>> singleGroups = new ArrayList<>();
    final List<MusicPlaylist> discoveredPlaylists = new ArrayList<>();
    boolean homeLoaded;
    int homeLoadToken;
    /** 主题切换重建时保留的主页数据与音源引擎（ViewModel 跨配置变更传递） */
    RetainedState retainedState;
    private MusicRetainedViewModel retainedViewModel;
    /** 本次是主题切换重建：音源引擎复用旧实例、首页区块已恢复，onReady 不必重复构建 */
    boolean engineReusedOnRestore;
    boolean restoredFromThemeSwitch;
    boolean restoredLibraryTab;
    int restoredHomeScrollY;
    int restoredRecommendScrollX;
    int restoredSingleScrollX;
    int restoredPlaylistScrollX;

    /** 主题切换（Activity 重建）时保留的内存状态：主页内容与音源引擎，重建后只重绘不重新拉取/随机 */
    static final class RetainedState {
        final List<MusicTrack> homeFeed = new ArrayList<>();
        final List<List<MusicTrack>> recommendGroups = new ArrayList<>();
        final List<List<MusicTrack>> singleGroups = new ArrayList<>();
        final List<MusicPlaylist> discoveredPlaylists = new ArrayList<>();
        final List<MusicLibrary.Group> libraryGroups = new ArrayList<>();
        boolean homeLoaded;
        int homeLoadToken;
        boolean libraryTab;
        int homePlaylistShownCount;
        int homeScrollY;
        int recommendScrollX;
        int singleScrollX;
        int playlistScrollX;
        LxSourceEngine lxEngine;
        boolean sourcesLoadFinished;
        final List<MusicTrack> queue = new ArrayList<>();
        int currentIndex = -1;
        int playMode = MODE_SEQUENCE;
    }
    final List<MusicLibrary.Group> libraryGroups = new ArrayList<>();

    MusicPlaylistAdapter panelAdapter;
    LxSourceEngine lxEngine;
    private final List<LxSourceScript> scripts = new ArrayList<>();
    private final OkHttpClient httpClient = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build();

    // 首页
    private View musicHome;
    private View bottomBar;
    TextView tvTabMusic;
    TextView tvTabLibrary;
    EditText etSearch;
    ImageView btnClearSearch;
    ScrollView homeScroll;
    HorizontalScrollView recommendScroll;
    HorizontalScrollView singleScroll;
    HorizontalScrollView playlistScroll;
    LinearLayout recommendContainer;
    LinearLayout singleHeaderHost;
    LinearLayout singleContainer;
    LinearLayout playlistHeaderHost;
    LinearLayout playlistContainer;
    /** 首页横向宝藏歌单：先只挂一半卡片做预加载，滑近末尾再按批追加，避免一次性 inflate 上百张卡 */
    final List<MusicPlaylist> homePlaylistSource = new ArrayList<>();
    int homePlaylistShownCount;
    boolean homePlaylistMutating;
    static final int HOME_PL_APPEND_BATCH = 24;
    View libraryPage;
    LinearLayout libraryContainer;
    View platformBoardsPage;
    LinearLayout platformBoardsContainer;
    ScrollView platformBoardsScroll;
    View boardTracksPage;
    LinearLayout boardTracksContainer;
    ScrollView boardTracksScroll;
    int boardTracksReturnPage = PAGE_HOME;
    int boardTracksToken;
    final List<MusicTrack> boardTracksSongs = new ArrayList<>();
    LinearLayout listPanel;
    TextView tvListTitle;
    ImageView btnListClose;
    ScrollView listScroll;
    LinearLayout listContainer;
    ImageView btnMusicHome;
    ImageView btnMusicTheme;
    MusicMiniPlayerView miniPlayer;
    private MusicCoverView ivMiniCover;
    private TextView tvMiniTitle;
    private TextView tvMiniArtist;
    ImageView btnMusicSettings;
    private MusicCoverView ivCoverArt;

    // 正在播放
    private View nowPlayingPage;
    View playerRoot;
    /** 当前曲目这张卡：背景是不透明的环境色，滑走后露出底层相邻曲目背景 */
    private View playerCard;
    private TextView tvPlaySource;
    private View btnPlayerSearch;
    private TextView tvQualityChip;
    private TextView tvSourceChip;
    private View btnFav;
    private ImageView btnSongShare;
    ImageView ivFavIcon;
    TextView tvFullLyric;
    // 歌词页
    private View lyricPage;
    private View lyricRoot;
    TextView tvLyricTitle;
    TextView tvLyricArtist;
    MusicCoverView ivLyricCover;
    ScrollView lyricScroll;
    LinearLayout lyricLines;
    View lyricStage;
    View lyricGuideLine;
    View btnLyricCalibrate;
    TextView tvLyricCalibrateHint;
    SeekBar lyricSeekBar;
    ImageView btnLyricPlay;
    ImageView btnLyricNext;
    View btnLyricClose;
    ImageView btnLyricFavIcon;
    View btnLyricSing;
    View btnLyricConfig;
    private ImageView btnPlaylist;
    private ImageView btnComment;
    private ImageView btnQueue;
    private ImageView btnDetail;
    View coverBlock;
    View lyricBlock;
    TextView tvLyric;
    private TextView tvSongTitle;
    private TextView tvSongArtist;
    private TextView tvEngineStatus;
    SeekBar seekBar;
    private TextView tvPosition;
    private TextView tvDuration;
    private ImageView btnBackHome;
    private ImageView btnPlayPause;
    private ImageView btnOpenSettings;

    // 评论抽屉（播放页播放列表左边按钮打开）
    Dialog commentDialog;
    LinearLayout commentList;
    ScrollView commentScroll;
    TextView tvCommentSong;
    TextView tvCommentSub;
    TextView btnCommentHot;
    TextView btnCommentNew;
    TextView tvCommentPlatform;
    View commentFooterView;
    MusicTrack commentTrack;
    String commentKey = "";
    String commentPlatform = "";
    String commentSongId = "";
    int commentMatchToken;
    int commentToken;
    boolean commentHot = true;
    boolean commentAutoFallback = true;
    int commentPage = 1;
    boolean commentLoading;
    boolean commentHasMore = true;

    // 设置
    private View settingsPage;
    ImageView btnSettingsBack;
    View rowQuality;
    private TextView tvSettingQuality;
    private TextView tvEngineDetail;
    TextView btnReload;
    TextView btnAddRemote;
    TextView btnAddLocal;
    TextView btnManualResolve;
    private LinearLayout sourceListContainer;
    TextView tvCacheLimit;
    TextView tvCacheCoverSize;
    TextView tvCacheSongSize;
    TextView tvCacheTotalSize;
    int cacheCalcToken;

    // 设置页（分组卡片版）与播放设置子页
    private View playSettingsPage;
    TextView tvSettingDesktopLyric;
    TextView tvPlayWithOthers;
    SwitchCompat swSettingLockLyric;
    SwitchCompat swAutoPlay;
    SwitchCompat swAutoSkipError;
    SwitchCompat swHeadset;
    /** 设置页状态（与 SP 同步，避免每次都读盘） */
    boolean lyricDesktopOn;
    boolean playWithOthers;
    boolean autoPlayOnStart = true;

    // 桌面歌词
    private View desktopLyricPage;
    SwitchCompat swDlEnable;
    SeekBar sbDlSize;
    TextView tvDlSize;
    SeekBar sbDlAlpha;
    TextView tvDlAlpha;
    SeekBar sbDlMaxLines;
    TextView tvDlMaxLines;
    LinearLayout dlHAlignRow;
    LinearLayout dlVAlignRow;
    View rowDlColor;
    View viewDlColorSwatch;
    boolean refreshingDesktopLyrics;
    /** 音乐模块是否在前台：桌面歌词只在前台之外（或桌面歌词设置页）显示 */
    boolean appInForeground = true;
    SwitchCompat swDlLock;
    View rowDlReset;
    SwitchCompat swDlBackground;
    DesktopLyricWindow desktopLyric;
    /** 通知栏控制的后台播放：退出模块也继续放 */
    boolean backgroundPlay;
    /** 耳机线控是否接管播放键 */
    boolean headsetControl = true;

    // 听歌画像
    View statsPage;
    TextView btnStatsYear;
    TextView btnStatsMonth;
    TextView btnStatsWeek;
    TextView tvStatsPeriod;
    TextView tvStatsDuration;
    TextView tvStatsRatio;
    TextView tvStatsPlays;
    TextView tvStatsSongs;
    TextView tvStatsDays;
    TextView tvStatsTrendHint;
    TextView tvStatsHourHint;
    TextView btnTopByCount;
    TextView btnTopByDuration;
    TextView tvStatsTag1;
    TextView tvStatsTag2;
    TextView tvStatsTag3;
    LinearLayout topListContainer;
    LinearLayout genreLegendContainer;
    com.github.tvbox.osc.ui.widget.StatsTrendView trendView;
    com.github.tvbox.osc.ui.widget.StatsHourBarView hourView;
    com.github.tvbox.osc.ui.widget.StatsDonutView donutView;
    int statsPeriod = MusicStats.PERIOD_YEAR;
    /** Top10 排序：true 按次数，false 按时长 */
    boolean topSortByCount = true;
    ValueAnimator numberAnimator;
    MusicStats.Result lastStats;

    // 播放记录（画像统计的原始数据）
    long playAccumMs;
    long lastPlayTickAt;
    MusicTrack playRecordTrack;
    long playRecordStartMs;
    String playRecordScene = "";

    // 音量淡入淡出
    private ValueAnimator volumeAnimator;
    /** 结尾淡出只做一次，切歌时复位 */
    private boolean endFadeStarted;
    /** 当前这句歌词（桌面歌词 / 通知栏都读它） */
    String currentLyricLine = "";
    private long lastNotifyAt;
    private String lastNotifyKey = "";

    // 我的
    private View minePage;
    TextView tvMineTitle;
    View btnMineSettings;
    View btnMineFav;
    View btnMineRecent;
    View btnMineLocal;
    View btnMineImport;
    View btnMinePlaylistBatch;
    View btnMineAdd;
    TextView tvMineSelfCount;
    TextView tvMineListen;
    TextView tvMineCollectCount;
    MusicCoverView ivMineAvatar;
    // 「我的」页喜欢/最近/本地：每个入口 3 张正方形封面斜堆叠（Front/Mid/Back）
    MusicCoverView[] mineFavStack;
    MusicCoverView[] mineRecentStack;
    MusicCoverView[] mineLocalStack;
    TextView tvMineFavCount;
    TextView tvMineRecentCount;
    TextView tvMineLocalCount;
    LinearLayout minePlaylistContainer;
    /** 0=自建歌单，1=收藏歌单 */
    int minePlaylistTab;

    // 喜欢 / 最近 / 本地 三个独立页
    private View favoritePage;
    MusicCoverView ivFavBigCover;
    TextView tvFavCountLine;
    LinearLayout favTrackList;

    private View recentPage;
    TextView tvRecentPlayAll;
    LinearLayout recentTrackList;
    TextView tvRecentEmpty;
    int recentTab;

    private View localPage;
    TextView tvLocalPlayAll;
    LinearLayout localTrackList;
    TextView tvLocalEmpty;
    int localTab;

    // 从最近播放添加
    private View addFromRecentPage;
    EditText etAddRecentFilter;
    LinearLayout addRecentTrackList;
    TextView tvAddRecentEmpty;
    final List<MusicTrack> addRecentSelected = new ArrayList<>();

    // 批量选择独立页
    private View batchPage;
    LinearLayout batchTrackList;
    TextView tvBatchTitle;
    TextView tvBatchSelected;
    TextView tvBatchEmpty;
    final List<MusicTrack> batchSelected = new ArrayList<>();
    List<MusicTrack> batchSource = new ArrayList<>();
    int batchOrigin = PAGE_FAVORITE;
    String batchPlaylistId = "";

    // 歌单批量选择独立页
    private View playlistBatchPage;
    LinearLayout playlistBatchList;
    TextView tvPlaylistBatchSelected;
    TextView tvPlaylistBatchEmpty;
    final List<CustomPlaylist> playlistBatchSelected = new ArrayList<>();

    // 独立搜索页
    private View searchPage;
    EditText etPageSearch;
    View searchHistoryBlock;
    LinearLayout historyCollapsedPanel;
    LinearLayout historyExpandedPanel;
    View historyEditButton;
    View historyClearButton;
    View historyDoneButton;
    View historyExpandButton;
    View searchResultBlock;
    HorizontalScrollView searchResultTabScroll;
    LinearLayout searchResultTabs;
    LinearLayout searchResultList;
    /** 全局搜索按来源分组，横排 tab 一次只显示一组 */
    final List<SearchGroup> searchGroups = new ArrayList<>();
    int searchGroupIndex;
    String pageSearchKeyword = "";
    final List<String> searchHistory = new ArrayList<>();
    boolean historyExpanded;
    boolean historyEditMode;
    final Handler pageSearchHandler = new Handler(Looper.getMainLooper());
    int pageSearchToken;
    int searchScope = SEARCH_SCOPE_GLOBAL;
    String searchPlaylistId = "";
    int searchOriginPage = PAGE_HOME;

    // 自建歌单独立页
    private View playlistDetailPage;
    MusicCoverView ivPltBigCover;
    TextView tvPltCountLine;
    TextView tvPltTitle;
    LinearLayout pltTrackList;
    String currentPlaylistId = "";
    int playlistOriginPage = PAGE_MINE;
    int addRecentOrigin = PAGE_FAVORITE;
    String addRecentPlaylistId = "";

    // 类「喜欢」的收藏详情（首页推荐卡 / 平台歌单共用）
    private View collectionPage;
    MusicCoverView ivColBigCover;
    TextView tvColCountLine;
    TextView tvColTitle;
    TextView tvColSubtitle;
    LinearLayout colTrackList;
    private ScrollView colScroll;
    int collectionOrigin = COLLECTION_CURATED;
    int collectionReturnPage = PAGE_HOME;
    int collectionLoadToken;
    boolean collectionLoading;
    String collectionTitle = "";
    String collectionSubtitle = "";
    String collectionCover = "";
    String collectionAuthor = "";
    MusicPlaylist collectionPlaylist;
    final List<MusicTrack> collectionTracks = new ArrayList<>();

    // 宝藏歌单页（首页第三行右侧箭头进入）：第一级平台列表，第二级平台歌单列表
    static final String PREF_PL_PLATFORM_GRID = "music_pl_platform_grid";
    static final String PREF_PL_SONG_GRID = "music_pl_song_grid";
    static final int PL_PAGE_SIZE = 36;
    private View playlistListPage;
    /** 从哪个页面进的宝藏歌单页，返回时原路退回 */
    int playlistListReturnPage = PAGE_HOME;
    TextView tvPlPageCount;
    LinearLayout plPageContainer;
    View plPageScroll;
    ImageView btnPlViewToggle;
    TextView btnPlLoadMore;
    /** null = 平台选择页；非 null = 正在浏览歌单的平台 key */
    String plSelectedPlatform;
    int plPageLoadToken;
    boolean plLoadingMore;
    int plPageNum;
    boolean plHasMore = true;
    final List<MusicPlaylist> plPlatformPlaylists = new ArrayList<>();
    /** 会话内歌单缓存：来回切平台不用每次重拉第一页 */
    final Map<String, List<MusicPlaylist>> plListCache = new LinkedHashMap<>();
    final Map<String, Integer> plPageCache = new LinkedHashMap<>();
    final Map<String, Boolean> plHasMoreCache = new LinkedHashMap<>();
    /** 本页搜索：放大镜 + 可展开的搜索框 */
    LinearLayout plSearchBox;
    EditText etPlSearch;
    ImageView btnPlSearchClear;
    ImageView btnPlSearch;
    TextView btnPlSearchCancel;
    TextView tvPlPageTitle;
    boolean plSearchOpen;
    /** 当前列表渲染签名：相同则跳过，避免开/关搜索或清空词时重复全量重建 View */
    String plLastRenderKey;
    final Runnable showPlKeyboardRunnable = () -> {
        if (!plSearchOpen || isFinishing() || etPlSearch == null) return;
        etPlSearch.requestFocus();
        searchController.showKeyboard(etPlSearch);
    };

    // 歌单面板
    private View playlistPanelRoot;
    private View panelScrim;
    private View panelContainer;
    private ImageView btnPanelClose;
    private ImageView btnPanelAdd;
    private ImageView btnPanelMode;
    private RecyclerView playlistList;

    // 音效
    SoundEffectEngine soundEffects;
    View effectPage;
    /** 我的预设：自定义预设横滑卡片 */
    LinearLayout effectCustomList;
    View effectCustomSection;
    /** 乾坤音效 / 苍穹音效 / 天工音效 / 高级配置 四个标签的页面与内容容器 */
    LinearLayout effectTabGalaxy;
    LinearLayout effectTabViper;
    LinearLayout effectTabAmbient;
    LinearLayout effectTabConfig;
    LinearLayout effectGalaxyList;
    LinearLayout effectViperGrid;
    LinearLayout effectAmbientList;
    LinearLayout effectHeroDots;
    com.github.tvbox.osc.ui.widget.EffectHeroView effectHeroView;
    TextView tvEffectTabGalaxy;
    TextView tvEffectTabViper;
    TextView tvEffectTabAmbient;
    TextView tvEffectTabConfig;
    View indEffectTabGalaxy;
    View indEffectTabViper;
    View indEffectTabAmbient;
    View indEffectTabConfig;
    ScrollView effectScroll;
    TextView tvHeroName;
    TextView tvHeroDesc;
    TextView btnHeroUse;
    ImageView ivHeroIcon;
    TextView tvEffectEnabledTitle;
    TextView tvEffectEnabledSub;
    ImageView ivEffectBottomIcon;
    SwitchCompat swEffectEnabled;
    boolean bindingEffectSwitch;
    /** 当前标签：0 乾坤音效 / 1 苍穹音效 / 2 天工音效 / 3 高级配置 */
    int effectTab;
    /** 顶部轮播当前显示第几个 */
    int heroIndex;
    /** 顶部轮播的预设 id（取自乾坤音效自己的风格预设，避免和苍穹音效重复） */
    static final String[] EFFECT_HERO_PRESETS = {"pop", "electronic", "acoustic", "hiphop", "acg"};
    /** 抽屉里的那一份预设列表，抽屉关掉就置空，免得角标刷到已销毁的视图上 */
    LinearLayout effectSheetPresetList;
    LinearLayout effectModeList;
    EffectEqView effectEqView;
    TextView tvEffectHighPass;
    TextView tvEffectTarget;
    TextView tvEffectLimiter;
    TextView tvEffectLoudnessGain;
    TextView tvEffectRoute;
    View effectStatusBar;
    TextView tvEffectStatus;
    /** 音效页从哪进来的：设置页进来就退回设置页，抽屉进来就退回播放页 */
    int effectReturnPage = PAGE_NOW_PLAYING;
    SwitchCompat swEffectLoudness;
    SwitchCompat swEffectDeviceMemory;
    SwitchCompat swEffectFine;
    /** 系统音效兼容（P1）：状态块与开关 */
    SystemAudioCompatManager audioCompat;
    SwitchCompat swSystemCompat;
    TextView tvCompatSummary;
    TextView tvCompatStatus;
    boolean bindingCompatSwitch;
    View effectFinePanel;
    TextView tvEffectFineBand;
    SeekBar sbEffectFreq;
    TextView tvEffectFreq;
    SeekBar sbEffectQ;
    TextView tvEffectQ;
    SeekBar sbEffectBass;
    TextView tvEffectBass;
    TextView tvEffectCenter;
    SeekBar sbEffectReverb;
    TextView tvEffectReverb;
    TextView tvEffectCrossfeed;
    SeekBar sbEffectWidth;
    TextView tvEffectWidth;
    /** 快速调节：低音 / 高音 / 人声，各自映射一段 EQ 频段 */
    SeekBar sbEffectQuickBass;
    SeekBar sbEffectQuickTreble;
    SeekBar sbEffectQuickVocal;
    TextView tvEffectQuickBass;
    TextView tvEffectQuickTreble;
    TextView tvEffectQuickVocal;
    TextView tvEffectSettingsSummary;
    /** 参数 EQ 当前选中的频段 */
    int effectFineBand;
    /** 当前音频内容的声道数与 mime，用来做交叉馈送智能旁通与提示 */
    private int audioContentChannels = 2;
    private String audioContentMime = "";
    /** 导出时暂存待写入的 JSON，SAF 回调里再落盘 */
    String pendingExportJson;
    String pendingMusicBackupJson;
    /** 当前输出路径：外放 / 有线 / 蓝牙 / USB */
    int effectRoute = OutputRoute.SPEAKER;
    /** 当前选中的场景预设 id；参数以引擎里的实时值为准 */
    String activePresetId = "flat";
    int systemEffectMode = SYSTEM_EFFECT_AUTO;
    AudioDeviceCallback audioDeviceCallback;

    int currentPage = PAGE_HOME;
    int currentIndex = -1;
    int qualityIndex = 0;
    /**
     * 本次真正发给音源脚本的音质（{@link #pickQuality} 的结果，可能因源不支持而回退）。
     * 缓存键/响度键必须用它而不是偏好值，否则「偏好 flac、实际拿到 128k」会写错缓存。
     */
    String pickedQuality = "";
    /** 手动切换音源时记下当前进度，prepare 完成后 seek 回去，别从 0 重放 */
    private long resumeSeekMs;
    private View qualitySettingsPage;
    private LinearLayout wifiQualityList;
    private LinearLayout mobileQualityList;
    private int qualityWifiIndex = 2;
    private int qualityMobileIndex = 0;
    /** 歌曲详情临时音质覆盖，-1 表示按设置中的网络配置 */
    private int tempQualityIndex = -1;

    /** 定时关闭：到期时间戳（毫秒），0 表示未设置 */
    TextView tvTimerValue;
    long sleepTimerEnd;
    boolean sleepTimerFinishCurrent;

    int playMode = MODE_SEQUENCE;
    /** 歌词数据/配置 */
    final List<Lyric.Line> lyricData = new ArrayList<>();
    final List<TextView> lyricViews = new ArrayList<>();
    String lyricCacheKey = "";
    String lyricError = "";
    int currentLyricIndex = -2;
    /** 当前行唱到第几个字；-1 表示这行还没开口 */
    int lyricWordCursor = -1;
    /** 逐字高亮开关（设置面板里改） */
    boolean lyricWordByWord = true;
    /** 平台是否真的给了逐字数据；false 时用的是按字数均分出来的时间 */
    boolean lyricHasRealWords;
    /** 用户手动拖过歌词：暂停自动跟随 */
    boolean lyricBrowsing;
    /** 歌词整体偏移（毫秒）：实际时间 = 原时间 + offset，负数表示歌词提前出现 */
    long lyricOffsetMs;
    /** 左侧滑动校准：虚辅助线 / 按钮当前纵坐标（相对歌词区域顶部） */
    int lyricGuideY;
    int lyricCalibrateCandidate = -1;
    int lyricCalibrateDownRawY;
    int lyricCalibrateDownGuideY;
    int lyricCalibrateScrollDir;
    /** 校准时的基准播放位置：拖动/松手那一刻的进度，应用时按它算差值 */
    long lyricCalibrateAnchorPos;
    boolean lyricCalibrating;
    boolean lyricCalibrateDragging;
    boolean lyricCalibrateMoved;
    boolean lyricCalibrateLongPressFired;
    static final long LYRIC_OFFSET_LIMIT_MS = 60000L;
    static final String PREF_LYRIC_OFFSET = "music_lyric_offset";
    /** 用户手动指定的歌词来源：key 为 source:id，值为平台代号，没设就是自动匹配 */
    static final String PREF_LYRIC_SOURCE = "music_lyric_source";
    final Handler lyricResumeHandler = new Handler(Looper.getMainLooper());
    final Handler lyricTickHandler = new Handler(Looper.getMainLooper());
    final Handler lyricCalibrateHandler = new Handler(Looper.getMainLooper());
    Typeface lyricFont = Typeface.DEFAULT;
    int lyricSizeSp = 15;
    boolean lyricBlur = true;
    final List<String> fontNames = new ArrayList<>();
    final List<Typeface> fontFaces = new ArrayList<>();
    boolean libraryTab;
    /** 搜索防抖 + 结果丢弃用：每次新请求都自增，回来的旧结果直接丢掉 */
    final Handler searchHandler = new Handler(Looper.getMainLooper());
    int listToken;
    /** 恢复上次播放位置用：等播放器 READY 后再 seek */
    long pendingSeekMs;
    private int saveTick;
    boolean userSeeking;
    /**
     * 切歌后、新地址还没解析出来之前，播放器里放的还是上一首。
     * 这段时间不能读进度，否则进度条会先跳回上一首的位置再弹回 0。
     */
    private boolean progressPendingReset;
    private final Runnable progressResetTimeout = new Runnable() {
        @Override
        public void run() {
            progressPendingReset = false;
        }
    };
    boolean panelVisible;
    boolean lyricsVisible;
    private boolean lyricEnabled = true;
    boolean lyricLarge;
    private int pendingLxIndex = -1;
    private boolean pendingLxAutoPlay;

    /** 播放地址 / 歌词分开记健康度，避免失效平台反复被点名 */
    final MusicSourceBalancer sourceBalancer = new MusicSourceBalancer();
    /** 解析彻底失败后的自动切歌倒计时 */
    private final Handler autoSkipHandler = new Handler(Looper.getMainLooper());
    private Runnable autoSkipRunnable;
    private Runnable engineLoadTimeoutRunnable;
    /** 音源加载回调已经结束（成功或失败），避免一直停在「正在加载」 */
    private boolean sourcesLoadFinished;
    private int resolveFailStreak;
    private int lastFailedIndex = -1;
    /** 歌词请求防串歌：切歌后旧请求的结果直接丢掉 */
    int lyricToken;
    final Handler lyricTimeoutHandler = new Handler(Looper.getMainLooper());
    Runnable lyricTimeoutRunnable;
    /** 确认没有歌词的歌，短时间内不再跨平台翻一遍 */
    final Map<String, Long> lyricFailureCache = new HashMap<>();
    /** 当前显示歌词的最后时间与来源平台，用于和歌曲时长比对 */
    long lyricEndMs;
    String lyricPlatform = "";
    /** 用户手动指定了歌词来源：不自动替换成别的平台 */
    boolean lyricManualPick;
    /** 本次加载是否已经做过「歌词结束时间 vs 歌曲时长」的跨平台比对 */
    boolean lyricDurationChecked;
    /** 当前曲目在播放器里确认过的时长：bindTrack 清零，READY 后写入 */
    long currentDurationMs;

    @Override
    protected int getLayoutResID() {
        return R.layout.activity_audio_player;
    }

    @Override
    protected boolean shouldRefreshAutoSize() {
        return true;
    }

    @Override
    protected void init() {
        // P6：顶栏没有返回箭头，返回键层层退；单 callback 内部分发，18 分支顺序原样保留
        addBackCallback(self -> {
            if (panelVisible) {
                hidePanel();
                return;
            }
            if (listPanel != null && listPanel.getVisibility() == View.VISIBLE) {
                homeController.closeList();
                return;
            }
            if (currentPage == PAGE_LYRIC) {
                showPage(PAGE_NOW_PLAYING, true);
                return;
            }
            if (currentPage == PAGE_SEARCH) {
                searchController.closeSearchPage();
                return;
            }
            if (currentPage == PAGE_CUSTOM_PLAYLIST) {
                showPage(playlistOriginPage, true);
                return;
            }
            if (currentPage == PAGE_COLLECTION_DETAIL) {
                showPage(collectionReturnPage, true);
                return;
            }
            if (currentPage == PAGE_BOARD_TRACKS) {
                showPage(boardTracksReturnPage, true);
                return;
            }
            if (currentPage == PAGE_PLATFORM_BOARDS) {
                homeController.showTab(true);
                showPage(PAGE_HOME, true);
                return;
            }
            if (currentPage == PAGE_PLAYLIST_LIST) {
                // 搜索框开着先收搜索框；在平台歌单级先退回平台级；最后才退出本页
                if (plSearchOpen) {
                    collectionController.closePlaylistSearch();
                    return;
                }
                if (plSelectedPlatform != null) {
                    collectionController.exitPlPlatform();
                    return;
                }
                showPage(playlistListReturnPage, true);
                return;
            }
            if (currentPage == PAGE_ADD_FROM_RECENT) {
                showPage(addRecentOrigin, true);
                collectionController.refreshCollectionPage(addRecentOrigin);
                return;
            }
            if (currentPage == PAGE_BATCH_SELECT) {
                collectionController.closeBatchPage();
                return;
            }
            if (currentPage == PAGE_PLAYLIST_BATCH) {
                collectionController.closePlaylistBatchPage();
                return;
            }
            if (currentPage == PAGE_PLAY_SETTINGS || currentPage == PAGE_DESKTOP_LYRIC
                    || currentPage == PAGE_QUALITY) {
                showPage(PAGE_SETTINGS, true);
                return;
            }
            if (currentPage == PAGE_EFFECT) {
                // 退回进来时的那一页：设置进来的回设置，抽屉进来的回播放页
                showPage(effectReturnPage == PAGE_EFFECT ? PAGE_NOW_PLAYING : effectReturnPage, true);
                return;
            }
            if (currentPage == PAGE_MUSIC_STATS) {
                showPage(PAGE_MINE, true);
                return;
            }
            if (currentPage == PAGE_FAVORITE || currentPage == PAGE_RECENT
                    || currentPage == PAGE_LOCAL || currentPage == PAGE_SETTINGS) {
                showPage(PAGE_MINE, true);
                return;
            }
            if (currentPage != PAGE_HOME) {
                showPage(PAGE_HOME, true);
                return;
            }
            if (libraryTab) {
                homeController.showTab(false);
                return;
            }
            passBackToNext(self);
        });
        restoreRetainedState();
        bindViews();
        lyricController.loadLyricConfig();
        effectController.initSoundEffects();
        initPlayer();
        homeController.buildDemoLibrary();
        homeController.initHome();
        initNowPlaying();
        // 音质偏好在 restoreLastPlay/playAt 前就绪；其余非首页页面的初始化延后到首帧之后，
        // 避免主题切换重建时在首帧前一次性绑定/渲染 20+ 个隐藏页面导致卡顿
        loadQualityPrefs();
        showPage(PAGE_HOME, false);
        if (restoredLibraryTab) homeController.showTab(true);
        restoreHomeScrollPositions();
        // 主题切换复用了播放器时只恢复界面绑定，不重新 playAt/prepare（否则歌曲会断一下）；
        // 正常冷启动才走 restoreLastPlay（不自动播，进度在 READY 后 seek）
        if (playerReusedOnRestore) restoreRetainedPlaybackUi();
        else collectionController.restoreLastPlay();
        loadSources();
        progressHandler.post(progressRunnable);
        postDeferredPageInit();
        if (restoredFromThemeSwitch) {
            // 主题切换重建：新首页首帧就绪后轻微淡入，减轻画面硬跳的生硬感
            ViewGroup hostView = (ViewGroup) findViewById(android.R.id.content);
            View pageRoot = hostView != null && hostView.getChildCount() > 0
                    ? hostView.getChildAt(0) : null;
            if (pageRoot != null) {
                pageRoot.setAlpha(0.65f);
                pageRoot.animate().alpha(1f).setDuration(180).start();
            }
        }
    }

    /** 首帧后初始化非首页页面：切页（showPage）只依赖 View 显隐与字段判空，延后一帧安全 */
    private void postDeferredPageInit() {
        View root = findViewById(android.R.id.content);
        (root != null ? root : musicHome).post(() -> {
            if (isFinishing()) return;
            settingsController.initSettings();
            settingsController.initDesktopLyricPage();
            settingsController.initStatsPage();
            collectionController.initMine();
            collectionController.initCollectionPages();
            searchController.initSearchPage();
            collectionController.initPlaylistDetailPage();
            collectionController.initPlaylistListPage();
            collectionController.initCollectionDetailPage();
            settingsController.restoreSleepTimer();
            initQualityPage();
            effectController.initEffectPage();
            updateQualityLabel();
            updateModeLabel();
        });
    }

    /** 主题切换重建：取回上一个实例保留的主页数据与滚动位置，避免重建后重新拉取/随机 */
    private void restoreRetainedState() {
        retainedViewModel = new ViewModelProvider(this).get(MusicRetainedViewModel.class);
        retainedPlayerForRestore = retainedViewModel.player;
        retainedViewModel.player = null;
        RetainedState state = retainedViewModel.state;
        retainedViewModel.state = null;
        if (state == null) return;
        retainedState = state;
        restoredFromThemeSwitch = true;
        homeFeed.clear();
        homeFeed.addAll(state.homeFeed);
        recommendGroups.clear();
        for (List<MusicTrack> group : state.recommendGroups) {
            recommendGroups.add(new ArrayList<>(group));
        }
        singleGroups.clear();
        for (List<MusicTrack> group : state.singleGroups) {
            singleGroups.add(new ArrayList<>(group));
        }
        discoveredPlaylists.clear();
        discoveredPlaylists.addAll(state.discoveredPlaylists);
        libraryGroups.clear();
        libraryGroups.addAll(state.libraryGroups);
        // 若重建前歌单库还没请求回来，视为未加载完成，重建后重新拉取，避免拿到旧实例的孤儿回调
        homeLoaded = state.homeLoaded && !state.discoveredPlaylists.isEmpty();
        homeLoadToken = state.homeLoadToken;
        restoredLibraryTab = state.libraryTab;
        homePlaylistShownCount = state.homePlaylistShownCount;
        restoredHomeScrollY = state.homeScrollY;
        restoredRecommendScrollX = state.recommendScrollX;
        restoredSingleScrollX = state.singleScrollX;
        restoredPlaylistScrollX = state.playlistScrollX;
        if (retainedPlayerForRestore != null) {
            queue.clear();
            queue.addAll(state.queue);
            currentIndex = state.currentIndex;
            playMode = state.playMode;
        }
    }

    /** 重建后恢复首页纵向与各横向栏的滚动位置 */
    private void restoreHomeScrollPositions() {
        if (homeScroll == null) return;
        final int scrollY = restoredHomeScrollY;
        final int recX = restoredRecommendScrollX;
        final int singleX = restoredSingleScrollX;
        final int plX = restoredPlaylistScrollX;
        if (scrollY == 0 && recX == 0 && singleX == 0 && plX == 0) return;
        homeScroll.post(new Runnable() {
            @Override
            public void run() {
                homeScroll.scrollTo(0, scrollY);
                if (recommendScroll != null) recommendScroll.scrollTo(recX, 0);
                if (singleScroll != null) singleScroll.scrollTo(singleX, 0);
                if (playlistScroll != null) playlistScroll.scrollTo(plX, 0);
            }
        });
    }

    /** 主题切换重建前（onPause）把主页数据、滚动位置与音源引擎写入 ViewModel，供新实例恢复 */
    private void saveRetainedState() {
        if (retainedViewModel == null) return;
        RetainedState state = new RetainedState();
        state.homeFeed.addAll(homeFeed);
        for (List<MusicTrack> group : recommendGroups) {
            state.recommendGroups.add(new ArrayList<>(group));
        }
        for (List<MusicTrack> group : singleGroups) {
            state.singleGroups.add(new ArrayList<>(group));
        }
        state.discoveredPlaylists.addAll(discoveredPlaylists);
        state.libraryGroups.addAll(libraryGroups);
        state.homeLoaded = homeLoaded;
        state.homeLoadToken = homeLoadToken;
        state.libraryTab = libraryTab;
        state.homePlaylistShownCount = homePlaylistShownCount;
        if (homeScroll != null) state.homeScrollY = homeScroll.getScrollY();
        if (recommendScroll != null) state.recommendScrollX = recommendScroll.getScrollX();
        if (singleScroll != null) state.singleScrollX = singleScroll.getScrollX();
        if (playlistScroll != null) state.playlistScrollX = playlistScroll.getScrollX();
        state.lxEngine = lxEngine;
        state.sourcesLoadFinished = sourcesLoadFinished;
        state.queue.addAll(queue);
        state.currentIndex = currentIndex;
        state.playMode = playMode;
        retainedViewModel.state = state;
    }

    private void bindViews() {
        musicHome = findViewById(R.id.musicHome);
        bottomBar = findViewById(R.id.musicBottomBar);
        // 沉浸类：根内容延伸到状态栏下，但顶部内容要有 systemBars top insets
        View rootContent = findViewById(android.R.id.content);
        if (rootContent instanceof android.view.ViewGroup
                && ((android.view.ViewGroup) rootContent).getChildCount() > 0) {
            applyInsets(((android.view.ViewGroup) rootContent).getChildAt(0), true, false, false);
        }
        // 底部留白 = music_page_bottom_pad（底栏高度基数）+ max(navigationBars, ime)；
        // 键盘弹出时底栏 GONE、收起后按当前页面恢复；同源 listener 避免双跳动
        View pagesHost = findViewById(R.id.musicPagesHost);
        applyImeInsetsWithBottomBar(pagesHost, bottomBar, () -> shouldShowBottomBar(currentPage));
        if (bottomBar != null) applyInsets(bottomBar, false, true, false);
        tvTabMusic = findViewById(R.id.tvTabMusic);
        tvTabLibrary = findViewById(R.id.tvTabLibrary);
        etSearch = findViewById(R.id.etMusicSearch);
        btnClearSearch = findViewById(R.id.btnClearSearch);
        homeScroll = findViewById(R.id.musicHomeScroll);
        recommendScroll = findViewById(R.id.recommendScroll);
        singleScroll = findViewById(R.id.singleScroll);
        playlistScroll = findViewById(R.id.playlistScroll);
        recommendContainer = findViewById(R.id.recommendContainer);
        singleHeaderHost = findViewById(R.id.singleHeaderHost);
        singleContainer = findViewById(R.id.singleContainer);
        playlistHeaderHost = findViewById(R.id.playlistHeaderHost);
        playlistContainer = findViewById(R.id.playlistContainer);
        if (playlistScroll != null) {
            playlistScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                @Override
                public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                    homeController.maybeAppendHomePlaylistCards();
                }
            });
        }
        playlistContainer.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                // playlistContainer 是 wrap_content 横向 LinearLayout，每次追加卡片它的宽度都会变
                homeController.maybeAppendHomePlaylistCards();
            }
        });
        libraryPage = findViewById(R.id.musicLibraryPage);
        libraryContainer = findViewById(R.id.libraryContainer);
        platformBoardsPage = findViewById(R.id.musicPlatformBoardsPage);
        platformBoardsContainer = findViewById(R.id.platformBoardsContainer);
        platformBoardsScroll = findViewById(R.id.platformBoardsScroll);
        boardTracksPage = findViewById(R.id.musicBoardTracksPage);
        boardTracksContainer = findViewById(R.id.boardTracksContainer);
        boardTracksScroll = findViewById(R.id.boardTracksScroll);
        findViewById(R.id.btnPlatformBoardsBack).setOnClickListener(v -> onBackPressed());
        findViewById(R.id.btnBoardTracksBack).setOnClickListener(v -> onBackPressed());
        View btnBoardPlayAll = findViewById(R.id.btnBoardTracksPlayAll);
        btnBoardPlayAll.setBackground(GlassSurface.chip(this, true));
        btnBoardPlayAll.setOnClickListener(v -> playCollection(boardTracksSongs, 0));
        listPanel = findViewById(R.id.musicListPanel);
        tvListTitle = findViewById(R.id.tvListTitle);
        btnListClose = findViewById(R.id.btnListClose);
        listScroll = findViewById(R.id.listScroll);
        listContainer = findViewById(R.id.listContainer);
        findViewById(R.id.musicSearchBox).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchController.openSearchPage(SEARCH_SCOPE_GLOBAL, "", "");
            }
        });
        btnMusicHome = findViewById(R.id.btnMusicHome);
        miniPlayer = findViewById(R.id.musicMiniPlayer);
        ivMiniCover = findViewById(R.id.ivMiniCover);
        ivMiniCover.setCircular(true);
        tvMiniTitle = findViewById(R.id.tvMiniTitle);
        tvMiniArtist = findViewById(R.id.tvMiniArtist);
        btnMusicSettings = findViewById(R.id.btnMusicSettings);
        homeController.applyMusicGlassChrome();
        ivCoverArt = findViewById(R.id.ivCoverArt);
        // 封面解码完再按真图推一次背景色（刚进页面时只有标题算出来的占位色）
        ivCoverArt.setOnCoverLoadedListener(bitmap -> applyAmbientBackground());

        nowPlayingPage = findViewById(R.id.musicNowPlaying);
        // <include> 上的 id 会覆盖被引入布局根节点的 id，所以 R.id.playerRoot 有可能是空的，
        // 这时候直接拿 include 的根视图顶上（两者本来就是同一个 View）
        playerRoot = findViewById(R.id.playerRoot);
        if (playerRoot == null) playerRoot = nowPlayingPage;
        playerCard = findViewById(R.id.playerCard);
        tvPlaySource = findViewById(R.id.tvPlaySource);
        btnPlayerSearch = findViewById(R.id.btnPlayerSearch);
        tvQualityChip = findViewById(R.id.tvQualityChip);
        tvSourceChip = findViewById(R.id.tvSourceChip);
        btnFav = findViewById(R.id.btnFav);
        btnSongShare = findViewById(R.id.btnSongShare);
        ivFavIcon = findViewById(R.id.ivFavIcon);
        tvFullLyric = findViewById(R.id.tvFullLyric);

        lyricPage = findViewById(R.id.musicLyricPage);
        lyricRoot = findViewById(R.id.lyricRoot);
        if (lyricRoot == null) lyricRoot = lyricPage;
        lyricScroll = findViewById(R.id.lyricScroll);
        lyricStage = findViewById(R.id.lyricStage);
        lyricGuideLine = findViewById(R.id.lyricGuideLine);
        btnLyricCalibrate = findViewById(R.id.btnLyricCalibrate);
        tvLyricCalibrateHint = findViewById(R.id.tvLyricCalibrateHint);
        tvLyricTitle = findViewById(R.id.tvLyricTitle);
        tvLyricArtist = findViewById(R.id.tvLyricArtist);
        ivLyricCover = findViewById(R.id.ivLyricCover);
        lyricLines = findViewById(R.id.lyricLines);
        lyricSeekBar = findViewById(R.id.lyricSeekBar);
        btnLyricPlay = findViewById(R.id.btnLyricPlay);
        btnLyricNext = findViewById(R.id.btnLyricNext);
        btnLyricClose = findViewById(R.id.btnLyricClose);
        btnLyricFavIcon = findViewById(R.id.btnLyricFavIcon);
        btnLyricSing = findViewById(R.id.btnLyricSing);
        btnLyricConfig = findViewById(R.id.btnLyricConfig);
        btnPlaylist = findViewById(R.id.btnPlaylist);
        btnComment = findViewById(R.id.btnComment);
        btnQueue = findViewById(R.id.btnQueue);
        btnDetail = findViewById(R.id.btnDetail);
        coverBlock = findViewById(R.id.coverBlock);
        lyricBlock = findViewById(R.id.lyricBlock);
        tvLyric = findViewById(R.id.tvLyric);
        tvSongTitle = findViewById(R.id.tvSongTitle);
        tvSongArtist = findViewById(R.id.tvSongArtist);
        tvEngineStatus = findViewById(R.id.tvEngineStatus);
        seekBar = findViewById(R.id.seekBar);
        tvPosition = findViewById(R.id.tvPosition);
        tvDuration = findViewById(R.id.tvDuration);
        btnBackHome = findViewById(R.id.btnBackHome);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnOpenSettings = findViewById(R.id.btnOpenSettings);

        settingsPage = findViewById(R.id.musicSettingsPage);
        btnSettingsBack = findViewById(R.id.btnSettingsBack);
        rowQuality = findViewById(R.id.rowQuality);
        tvSettingQuality = findViewById(R.id.tvSettingQuality);
        tvTimerValue = findViewById(R.id.tvTimerValue);
        qualitySettingsPage = findViewById(R.id.musicQualitySettingsPage);
        effectPage = findViewById(R.id.musicEffectPage);
        tvEffectSettingsSummary = findViewById(R.id.tvEffectSettingsSummary);
        wifiQualityList = findViewById(R.id.wifiQualityList);
        mobileQualityList = findViewById(R.id.mobileQualityList);
        tvSettingDesktopLyric = findViewById(R.id.tvSettingDesktopLyric);
        swSettingLockLyric = findViewById(R.id.swSettingLockLyric);
        tvEngineDetail = findViewById(R.id.tvEngineDetail);
        btnReload = findViewById(R.id.btnReload);
        btnAddRemote = findViewById(R.id.btnAddRemote);
        btnAddLocal = findViewById(R.id.btnAddLocal);
        btnManualResolve = findViewById(R.id.btnManualResolve);
        sourceListContainer = findViewById(R.id.sourceListContainer);
        tvCacheLimit = findViewById(R.id.tvCacheLimit);
        tvCacheCoverSize = findViewById(R.id.tvCacheCoverSize);
        tvCacheSongSize = findViewById(R.id.tvCacheSongSize);
        tvCacheTotalSize = findViewById(R.id.tvCacheTotalSize);

        playSettingsPage = findViewById(R.id.musicPlaySettingsPage);
        tvPlayWithOthers = findViewById(R.id.tvPlayWithOthers);
        swAutoPlay = findViewById(R.id.swAutoPlay);
        swAutoSkipError = findViewById(R.id.swAutoSkipError);
        swHeadset = findViewById(R.id.swHeadset);

        desktopLyricPage = findViewById(R.id.musicDesktopLyricPage);
        swDlEnable = findViewById(R.id.swDlEnable);
        sbDlSize = findViewById(R.id.sbDlSize);
        tvDlSize = findViewById(R.id.tvDlSize);
        sbDlAlpha = findViewById(R.id.sbDlAlpha);
        tvDlAlpha = findViewById(R.id.tvDlAlpha);
        sbDlMaxLines = findViewById(R.id.sbDlMaxLines);
        tvDlMaxLines = findViewById(R.id.tvDlMaxLines);
        rowDlColor = findViewById(R.id.rowDlColor);
        viewDlColorSwatch = findViewById(R.id.viewDlColorSwatch);
        dlHAlignRow = findViewById(R.id.dlHAlignRow);
        dlVAlignRow = findViewById(R.id.dlVAlignRow);
        swDlLock = findViewById(R.id.swDlLock);
        rowDlReset = findViewById(R.id.rowDlReset);
        swDlBackground = findViewById(R.id.swDlBackground);

        statsPage = findViewById(R.id.musicStatsPage);
        btnStatsYear = findViewById(R.id.btnStatsYear);
        btnStatsMonth = findViewById(R.id.btnStatsMonth);
        btnStatsWeek = findViewById(R.id.btnStatsWeek);
        tvStatsPeriod = findViewById(R.id.tvStatsPeriod);
        tvStatsDuration = findViewById(R.id.tvStatsDuration);
        tvStatsRatio = findViewById(R.id.tvStatsRatio);
        tvStatsPlays = findViewById(R.id.tvStatsPlays);
        tvStatsSongs = findViewById(R.id.tvStatsSongs);
        tvStatsDays = findViewById(R.id.tvStatsDays);
        tvStatsTrendHint = findViewById(R.id.tvStatsTrendHint);
        tvStatsHourHint = findViewById(R.id.tvStatsHourHint);
        btnTopByCount = findViewById(R.id.btnTopByCount);
        btnTopByDuration = findViewById(R.id.btnTopByDuration);
        tvStatsTag1 = findViewById(R.id.tvStatsTag1);
        tvStatsTag2 = findViewById(R.id.tvStatsTag2);
        tvStatsTag3 = findViewById(R.id.tvStatsTag3);
        topListContainer = findViewById(R.id.topListContainer);
        genreLegendContainer = findViewById(R.id.genreLegendContainer);
        trendView = findViewById(R.id.trendView);
        hourView = findViewById(R.id.hourView);
        donutView = findViewById(R.id.donutView);
        swHeadset = findViewById(R.id.swHeadset);        minePage = findViewById(R.id.musicMinePage);
        tvMineTitle = findViewById(R.id.tvMineTitle);
        btnMineSettings = findViewById(R.id.btnMineSettings);
        btnMineFav = findViewById(R.id.btnMineFav);
        btnMineRecent = findViewById(R.id.btnMineRecent);
        btnMineLocal = findViewById(R.id.btnMineLocal);
        btnMineImport = findViewById(R.id.btnMineImport);
        btnMinePlaylistBatch = findViewById(R.id.btnMinePlaylistBatch);
        btnMineAdd = findViewById(R.id.btnMineAdd);
        tvMineSelfCount = findViewById(R.id.tvMineSelfCount);
        tvMineListen = findViewById(R.id.tvMineListen);
        tvMineCollectCount = findViewById(R.id.tvMineCollectCount);
        ivMineAvatar = findViewById(R.id.ivMineAvatar);
        mineFavStack = new MusicCoverView[]{
                findViewById(R.id.ivMineFavFront), findViewById(R.id.ivMineFavMid),
                findViewById(R.id.ivMineFavBack)};
        mineRecentStack = new MusicCoverView[]{
                findViewById(R.id.ivMineRecentFront), findViewById(R.id.ivMineRecentMid),
                findViewById(R.id.ivMineRecentBack)};
        mineLocalStack = new MusicCoverView[]{
                findViewById(R.id.ivMineLocalFront), findViewById(R.id.ivMineLocalMid),
                findViewById(R.id.ivMineLocalBack)};
        tvMineFavCount = findViewById(R.id.tvMineFavCount);
        tvMineRecentCount = findViewById(R.id.tvMineRecentCount);
        tvMineLocalCount = findViewById(R.id.tvMineLocalCount);
        minePlaylistContainer = findViewById(R.id.minePlaylistContainer);

        favoritePage = findViewById(R.id.musicFavoritePage);
        ivFavBigCover = findViewById(R.id.ivFavBigCover);
        tvFavCountLine = findViewById(R.id.tvFavCountLine);
        favTrackList = findViewById(R.id.favTrackList);

        recentPage = findViewById(R.id.musicRecentPage);
        tvRecentPlayAll = findViewById(R.id.tvRecentPlayAll);
        recentTrackList = findViewById(R.id.recentTrackList);
        tvRecentEmpty = findViewById(R.id.tvRecentEmpty);

        localPage = findViewById(R.id.musicLocalPage);
        tvLocalPlayAll = findViewById(R.id.tvLocalPlayAll);
        localTrackList = findViewById(R.id.localTrackList);
        tvLocalEmpty = findViewById(R.id.tvLocalEmpty);

        addFromRecentPage = findViewById(R.id.musicAddFromRecentPage);
        etAddRecentFilter = findViewById(R.id.etAddRecentFilter);
        addRecentTrackList = findViewById(R.id.addRecentTrackList);
        tvAddRecentEmpty = findViewById(R.id.tvAddRecentEmpty);

        batchPage = findViewById(R.id.musicBatchSelectPage);
        batchTrackList = findViewById(R.id.batchTrackList);
        tvBatchTitle = findViewById(R.id.tvBatchTitle);
        tvBatchSelected = findViewById(R.id.tvBatchSelected);
        tvBatchEmpty = findViewById(R.id.tvBatchEmpty);

        playlistBatchPage = findViewById(R.id.musicPlaylistBatchPage);
        playlistBatchList = findViewById(R.id.playlistBatchList);
        tvPlaylistBatchSelected = findViewById(R.id.tvPlaylistBatchSelected);
        tvPlaylistBatchEmpty = findViewById(R.id.tvPlaylistBatchEmpty);

        searchPage = findViewById(R.id.musicSearchPage);
        etPageSearch = findViewById(R.id.etPageSearch);
        searchHistoryBlock = findViewById(R.id.searchHistoryBlock);
        historyCollapsedPanel = findViewById(R.id.historyCollapsedPanel);
        historyExpandedPanel = findViewById(R.id.historyExpandedPanel);
        historyEditButton = findViewById(R.id.btnHistoryEdit);
        historyClearButton = findViewById(R.id.btnHistoryClear);
        historyDoneButton = findViewById(R.id.btnHistoryDone);
        historyExpandButton = findViewById(R.id.btnHistoryExpand);
        searchResultBlock = findViewById(R.id.searchResultBlock);
        searchResultTabScroll = findViewById(R.id.searchResultTabScroll);
        searchResultTabs = findViewById(R.id.searchResultTabs);
        searchResultList = findViewById(R.id.searchResultList);

        playlistDetailPage = findViewById(R.id.musicPlaylistDetailPage);
        ivPltBigCover = findViewById(R.id.ivPltBigCover);
        tvPltCountLine = findViewById(R.id.tvPltCountLine);
        tvPltTitle = findViewById(R.id.tvPltTitle);
        pltTrackList = findViewById(R.id.pltTrackList);

        collectionPage = findViewById(R.id.musicCollectionDetailPage);
        ivColBigCover = findViewById(R.id.ivColBigCover);
        tvColCountLine = findViewById(R.id.tvColCountLine);
        tvColTitle = findViewById(R.id.tvColTitle);
        tvColSubtitle = findViewById(R.id.tvColSubtitle);
        colTrackList = findViewById(R.id.colTrackList);
        colScroll = findViewById(R.id.colScroll);

        playlistListPage = findViewById(R.id.musicPlaylistListPage);
        tvPlPageCount = findViewById(R.id.tvPlPageCount);
        plPageContainer = findViewById(R.id.plPageContainer);

        playlistPanelRoot = findViewById(R.id.playlistPanelRoot);
        panelScrim = findViewById(R.id.panelScrim);
        panelContainer = findViewById(R.id.panelContainer);
        btnPanelClose = findViewById(R.id.btnPanelClose);
        btnPanelAdd = findViewById(R.id.btnPanelAdd);
        btnPanelMode = findViewById(R.id.btnPanelMode);
        playlistList = findViewById(R.id.playlistList);
    }

    private final AnalyticsListener playerAnalyticsListener = new AnalyticsListener() {
        @Override
        public void onAudioInputFormatChanged(EventTime eventTime, Format format,
                                              DecoderReuseEvaluation reuse) {
            if (format == null) return;
            int ch = format.channelCount;
            String mime = format.sampleMimeType == null ? "" : format.sampleMimeType;
            if (ch == audioContentChannels && mime.equals(audioContentMime)) return;
            audioContentChannels = ch;
            audioContentMime = mime;
            if (soundEffects != null) {
                soundEffects.setMultichannel(ch > 2 || isSpatialMime(mime));
            }
            if (currentPage == PAGE_EFFECT) effectController.refreshEffectPage();
        }
    };

    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onIsPlayingChanged(boolean isPlaying) {
            updatePlayButton();
            // 播放状态一变，通知栏的按钮图标和锁屏进度都要跟着换
            pushNotification(true);
        }

        @Override
        public void onPlaybackStateChanged(int playbackState) {
            if (playbackState == Player.STATE_READY && pendingSeekMs > 0 && player != null) {
                player.seekTo(pendingSeekMs);
                pendingSeekMs = 0;
            }
            if (playbackState == Player.STATE_READY && player != null) {
                // 时长确认后再比对一次歌词完整性（刚切歌时歌词可能先于时长到达）
                currentDurationMs = safeDuration();
                lyricController.checkLyricDurationMatch();
            }
            if (playbackState == Player.STATE_ENDED) onTrackEnded();
        }

        @Override
        public void onPlayerError(PlaybackException error) {
            updatePlayButton();
            // 音源给回一个地址但打不开，多半是脚本上游接口失效，提示得说清楚
            toast(getString(R.string.music_play_failed));
        }
    };

    private void initPlayer() {
        playWithOthers = getSetting("play_with_others", false);
        // 主题切换重建：直接接管旧实例的播放器，不重新 build / attachSession / prepare，
        // AudioTrack 与解码器持续工作，声音完全不断。
        if (retainedPlayerForRestore != null) {
            player = retainedPlayerForRestore;
            retainedPlayerForRestore = null;
            playerReusedOnRestore = true;
            progressPendingReset = false;
            player.addAnalyticsListener(playerAnalyticsListener);
            player.addListener(playerListener);
            return;
        }
        // 音频出口换成带自研效果链的 sink：EQ / 响度 / 限幅都挂在这条链上
        player = new ExoPlayer.Builder(this)
                .setRenderersFactory(new SoundEffectRenderersFactory(this, soundEffects))
                .build();
        // 系统音效兼容：在首次 prepare 前把应用自有 audio session 绑定给音乐实例；
        // 绑定失败只回退默认 session，不影响普通播放
        if (audioCompat != null) audioCompat.attachPlayer(player);
        // 「与其他应用一起播放」开启时不处理音频焦点，可以和别的 App 同时出声
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(), !playWithOthers);
        // 音频内容格式：多声道 / 空间音频时交叉馈送要自动让位，避免和系统外化叠两层
        player.addAnalyticsListener(playerAnalyticsListener);
        player.addListener(playerListener);
    }

    /** 播放器跨主题切换存活时，把新 Activity 的队列/标题/封面/歌词/进度重新绑到正在播的曲子上（不碰播放源） */
    private void restoreRetainedPlaybackUi() {
        if (panelAdapter != null) panelAdapter.notifyDataSetChanged();
        updateModeLabel();
        updateQualityLabel();
        updatePlayButton();
        if (queue.isEmpty()) return;
        if (currentIndex < 0 || currentIndex >= queue.size()) currentIndex = 0;
        if (panelAdapter != null) panelAdapter.setCurrentIndex(currentIndex);
        bindTrack(queue.get(currentIndex));
        // bindTrack 按切歌语义把进度清零并置 progressPendingReset，这里立刻改回真实播放进度
        progressPendingReset = false;
        progressHandler.removeCallbacks(progressResetTimeout);
        currentDurationMs = safeDuration();
        long position = player == null ? 0 : Math.max(0, player.getCurrentPosition());
        if (currentDurationMs > 0) {
            int progress = (int) (position * 1000 / currentDurationMs);
            seekBar.setProgress(progress);
            if (lyricSeekBar != null) lyricSeekBar.setProgress(progress);
        }
        tvPosition.setText(formatTime(position));
        tvDuration.setText(formatTime(currentDurationMs));
        pushNotification(true);
    }

    // ------------------------------------------------------------------ 首页

    /**
     * 能浏览的平台。
     *
     * <p>这里刻意不依赖音源是否加载完成：列表和搜索是播放器自己调的公开接口，
     * 音源没就绪也应该能看、能搜，点播放时再提示"没有音源支持这个平台"。</p>
     */
    static List<String> browsePlatforms() {
        List<String> list = new ArrayList<>();
        Collections.addAll(list, PlatformApi.SUPPORTED);
        return list;
    }

    // ------------------------------------------------------------------ 列表页

    /** 当前加载的音源里，有没有能解析平台地址的 */
    boolean hasPlayableSource() {
        if (lxEngine == null) return false;
        for (LxSourceEngine.SourceInfo source : lxEngine.getSources()) {
            if (PlatformApi.isSupported(source.id)) return true;
        }
        return false;
    }

    static boolean matches(String text, String lowerKeyword) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(lowerKeyword);
    }

    void playCollection(List<MusicTrack> tracks, int index) {
        if (tracks == null || tracks.isEmpty()) {
            toast(getString(R.string.music_playlist_empty));
            return;
        }
        playFrom(tracks, index, true);
        showPage(PAGE_NOW_PLAYING, true);
    }

    private static List<MusicTrack> rotate(List<MusicTrack> source, int offset) {
        List<MusicTrack> result = new ArrayList<>();
        if (source == null || source.isEmpty()) return result;
        int size = source.size();
        for (int i = 0; i < size; i++) result.add(source.get((i + offset) % size));
        return result;
    }

    // ------------------------------------------------------------------ 正在播放

    private void initNowPlaying() {
        panelAdapter = new MusicPlaylistAdapter(queue, new MusicPlaylistAdapter.OnTrackClickListener() {
            @Override
            public void onTrackClick(int position) {
                playAt(position, true);
                hidePanel();
            }
        });
        playlistList.setLayoutManager(new LinearLayoutManager(this));
        playlistList.setAdapter(panelAdapter);

        btnBackHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPage(PAGE_HOME, true);
            }
        });
        btnOpenSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 播放页笑脸固定回 Mine，不再按进入播放页前的来源跳转
                showPage(PAGE_MINE, true);
            }
        });
        // 点封面进歌词页
        ivCoverArt.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lyricController.openLyricPage();
            }
        });
        lyricController.initLyricPage();
        btnPlaylist.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 左上角：从左向右展开歌单抽屉，列出自建歌单与收藏歌单供选择播放
                collectionController.showPlaylistDrawer();
            }
        });
        btnComment.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                commentController.showCommentSheet();
            }
        });
        btnQueue.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPanel();
            }
        });
        btnDetail.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPlayerTrackSheet();
            }
        });
        // 点歌手旁边的「来源」标签：手动切换音源
        if (tvSourceChip != null) {
            tvSourceChip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showSourceSwitchSheet();
                }
            });
        }
        // 点音质标签：打开音质切换抽屉
        if (tvQualityChip != null) {
            tvQualityChip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showQuickQualitySheet();
                }
            });
        }
        // 点小行歌词直接进完整歌词页（有返回按钮/返回键可退出）
        tvLyric.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lyricController.openLyricPage();
            }
        });
        btnPlayerSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchController.openSearchPage(SEARCH_SCOPE_GLOBAL, "", "");
            }
        });
        btnFav.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MusicTrack track = currentTrack();
                if (track != null) collectionController.toggleFavorite(track);
            }
        });
        btnSongShare.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                qrTransferController.shareCurrentSong();
            }
        });
        btnPanelAdd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAddSongsDialog();
            }
        });
        btnPanelMode.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                playMode = playMode == MODE_SEQUENCE ? MODE_SINGLE : MODE_SEQUENCE;
                updateModeLabel();
                toast(getString(R.string.audio_play_mode) + " · " + playModeLabel());
            }
        });
        btnPanelClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hidePanel();
            }
        });
        panelScrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hidePanel();
            }
        });
        btnPlayPause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlay();
            }
        });
        // 上下曲改成整页卡片式上下滑：跟手拖动，超过阈值才切歌
        if (playerRoot instanceof com.github.tvbox.osc.ui.widget.SwipeCardLayout) {
            com.github.tvbox.osc.ui.widget.SwipeCardLayout swipeRoot =
                    (com.github.tvbox.osc.ui.widget.SwipeCardLayout) playerRoot;
            // 方向一确定就把底层换成相邻那首的背景，卡片滑开时就能看到它
            swipeRoot.setOnSwipeStartListener(direction -> applyNeighborAmbient(direction));
            swipeRoot.setOnCardSwipeListener(new com.github.tvbox.osc.ui.widget.SwipeCardLayout.OnCardSwipeListener() {
                @Override
                public boolean onCardSwiped(int direction) {
                    if (queue.size() <= 1) return false;
                    if (direction < 0) playNext(true);
                    else playPrevious(true);
                    return true;
                }
            });
        }
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                long duration = safeDuration();
                if (duration > 0) tvPosition.setText(formatTime(duration * progress / 1000));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                userSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                userSeeking = false;
                long duration = safeDuration();
                if (duration > 0 && player != null) player.seekTo(duration * bar.getProgress() / 1000);
            }
        });
        lyricController.applyLyricVisibility();
    }

    // ------------------------------------------------------------------ 歌词刷新与校准回调

    /** 解析歌词结果：有逐字就合并，没有就只用行级 LRC */
    static List<Lyric.Line> parseLyricLines(PlatformApi.LyricResult result) {
        if (result == null) return new ArrayList<>();
        return result.hasWords() ? Lyric.merge(result.lrc, result.yrc) : Lyric.parse(result.lrc);
    }

    /** 歌词结束时间和歌曲时长差得太多：可能只有半截，或版本对不上 */
    static boolean lyricDurationMismatch(long lyricEndMs, long durationMs) {
        if (lyricEndMs <= 0L || durationMs <= 0L) return false;
        long tolerance = Math.max(15000L, durationMs / 5);
        return Math.abs(lyricEndMs - durationMs) > tolerance;
    }

    final Runnable lyricResumeRunnable = new Runnable() {
        @Override
        public void run() {
            if (lyricCalibrating) return;
            lyricBrowsing = false;
            lyricController.clearLyricSpans();
            currentLyricIndex = -2;
            lyricController.updateLyricHighlight(player == null ? 0 : player.getCurrentPosition());
            // 拖拽期间 ticker 已经退出循环，这里重新拉起来
            lyricController.startLyricTicker();
        }
    };

    final Runnable lyricTickRunnable = new Runnable() {
        @Override
        public void run() {
            if (currentPage != PAGE_LYRIC || player == null || !lyricWordByWord
                    || lyricBrowsing) {
                return;
            }
            lyricController.updateLyricHighlight(Math.max(0, player.getCurrentPosition()));
            // 暂停时放慢，恢复播放后自动回到逐字节奏
            lyricTickHandler.postDelayed(this, player.isPlaying() ? 90 : 300);
        }
    };

    // ------------------------------------------------------------------ 歌词校准手势与自动滚动回调

    final Runnable lyricCalibrateLongPress = new Runnable() {
        @Override
        public void run() {
            if (lyricCalibrateDragging || lyricCalibrateMoved) return;
            if (lyricOffsetMs == 0L && !lyricCalibrating) return;
            lyricCalibrateLongPressFired = true;
            lyricController.resetLyricOffset();
        }
    };

    final Runnable lyricCalibrateAutoScroll = new Runnable() {
        @Override
        public void run() {
            if (!lyricCalibrateDragging || !lyricCalibrating || lyricScroll == null) return;
            int dir = lyricCalibrateScrollDir;
            if (dir == 0) return;
            int before = lyricScroll.getScrollY();
            lyricScroll.scrollBy(0, dir * dp(6));
            if (lyricScroll.getScrollY() != before) {
                lyricController.updateCalibrateCandidate(false);
                lyricController.showCalibrateHint();
            }
            lyricCalibrateHandler.postDelayed(this, 16);
        }
    };

    float spToPx(float sp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp,
                getResources().getDisplayMetrics());
    }

    // ------------------------------------------------------------------ 全部歌单列表页

    static int platformIconRes(String platform) {
        if (PlatformApi.KG.equals(platform)) return R.drawable.ic_music_pf_kg;
        if (PlatformApi.KW.equals(platform)) return R.drawable.ic_music_pf_kw;
        if (PlatformApi.TX.equals(platform)) return R.drawable.ic_music_pf_tx;
        if (PlatformApi.WY.equals(platform)) return R.drawable.ic_music_pf_wy;
        return R.drawable.ic_music_pf_mg;
    }

    // ------------------------------------------------------------------ 第二级：某平台歌单（网格/列表 + 分页）

    static boolean containsPlaylist(List<MusicPlaylist> list, String id) {
        if (TextUtils.isEmpty(id)) return false;
        for (MusicPlaylist item : list) {
            if (item != null && id.equals(item.id)) return true;
        }
        return false;
    }

    /** 无封面歌单回退：取曲目里第一个真正有封面的歌曲封面（跳过前几首本身也没封面的情况） */
    static String firstCoveredTrackCover(List<MusicTrack> tracks) {
        if (tracks != null) {
            for (MusicTrack track : tracks) {
                if (track != null && !TextUtils.isEmpty(track.cover)) return track.cover;
            }
        }
        return "";
    }

    // ------------------------------------------------------------------ 收藏 / 最近

    static JSONObject trackToJson(MusicTrack track) throws Exception {
        JSONObject item = new JSONObject();
        item.put("id", track.id);
        item.put("title", track.title);
        item.put("artist", track.artist);
        item.put("album", track.album);
        item.put("source", track.source);
        item.put("rawRes", track.localRawRes);
        item.put("cover", track.cover == null ? "" : track.cover);
        return item;
    }

    static MusicTrack trackFromJson(JSONObject item) {
        if (item == null) return null;
        return MusicTrack.restore(
                item.optString("id"), item.optString("title"),
                item.optString("artist"), item.optString("album"),
                item.optString("source"), item.optInt("rawRes"),
                item.optString("cover"));
    }

    static boolean sameTrack(MusicTrack a, MusicTrack b) {
        return a != null && b != null && a.source.equals(b.source) && a.id.equals(b.id);
    }

    boolean isFavorite(MusicTrack track) {
        for (MusicTrack favorite : collectionController.loadStored(PREF_FAV)) {
            if (sameTrack(favorite, track)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ 喜欢 / 最近 / 本地

    static void removeTrackFromList(List<MusicTrack> list, MusicTrack track) {
        if (list == null || track == null) return;
        Iterator<MusicTrack> iterator = list.iterator();
        while (iterator.hasNext()) {
            if (sameTrack(iterator.next(), track)) iterator.remove();
        }
    }

    // ------------------------------------------------------------------ 歌单批量选择

    /** 所有底部抽屉共用的全屏透明容器：上半屏遮罩，下半屏内容 */
    Dialog showBottomSheet(int layoutRes) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(layoutRes);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setGravity(Gravity.BOTTOM);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
        }
        dialog.show();
        return dialog;
    }

    // ------------------------------------------------------------------ 桌面歌词

    static final int[] GENRE_COLORS = {
            0xFF007A70, 0xFF3D6FB4, 0xFFB9722F, 0xFF8A5AA8,
            0xFF2E8B72, 0xFF9C4A5E, 0xFF4A6572, 0xFF7C8A99
    };

    // ------------------------------------------------------------------ 播放记录

    boolean getSetting(String key, boolean def) {
        return getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE).getBoolean(key, def);
    }

    void saveSetting(String key, boolean value) {
        getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE).edit().putBoolean(key, value).apply();
    }

    // ------------------------------------------------------------------ 播放控制

    private void playFrom(List<MusicTrack> source, int index, boolean autoPlay) {
        if (source == null || source.isEmpty()) return;
        queue.clear();
        queue.addAll(source);
        panelAdapter.notifyDataSetChanged();
        playAt(Math.max(0, Math.min(index, queue.size() - 1)), autoPlay);
    }

    void playAt(int index, boolean autoPlay) {
        if (index < 0 || index >= queue.size()) return;
        // 用户主动切歌 / 自动切歌生效：上一首排的倒计时作废
        cancelAutoSkip();
        currentIndex = index;
        MusicTrack track = queue.get(index);
        collectionController.addRecent(track);
        panelAdapter.setCurrentIndex(index);
        bindTrack(track);
        // 切歌就把队列和「第几首」写下去，进度归零（新歌从头开始）
        collectionController.saveLastPlay(0);
        if (currentPage == PAGE_LYRIC) lyricController.refreshLyricPageTrack(track);
        if (track.isLocal()) {
            track.url = "android.resource://" + getPackageName() + "/" + track.localRawRes;
            prepare(track, autoPlay);
        } else {
            resolveLxTrack(track, autoPlay);
        }
    }

    private void resolveLxTrack(final MusicTrack track, final boolean autoPlay) {
        if (lxEngine == null || !lxEngine.isReady()) {
            pendingLxIndex = currentIndex;
            pendingLxAutoPlay = autoPlay;
            if (sourcesLoadFinished) {
                // 音源已经加载完还是没有：别让用户一直停在「正在加载」
                handleResolveFailed(track, currentIndex, getString(R.string.music_no_source));
            } else {
                tvEngineStatus.setText(R.string.audio_engine_loading);
                scheduleEngineLoadTimeout(currentIndex, track);
            }
            return;
        }
        cancelEngineLoadTimeout();
        pendingLxIndex = -1;
        final int index = currentIndex;
        qualityIndex = currentQualityIndex();
        // 熔断只影响「回退时优先找谁」，绝不能跳过这首曲子自己的平台。
        // 之前冷却时直接去搜索别的平台，找到同款后原平台再也没被尝试，
        // 于是本来有源的歌也被报成「暂无该歌曲源」，而且会一路传染下去。
        tvEngineStatus.setText(R.string.audio_resolving);
        resolveWithFallback(track, autoPlay, index, 0, false);
    }

    /**
     * 解析播放地址；本平台解析不出来就按「歌名 + 歌手」去别的平台找同款再解析。
     * 只在真正拿到地址时才替换播放源，用户不会察觉中间换过平台。
     *
     * @param attempt          已经尝试到第几个回退平台（0 表示原始曲目）
     * @param retriedRateLimit 限流延迟重试已经做过一次，避免无限循环
     */
    private void resolveWithFallback(final MusicTrack track, final boolean autoPlay,
            final int index, final int attempt,
    final boolean retriedRateLimit) {
        resolveWithFallback(track, autoPlay, index, attempt, retriedRateLimit, null);
    }

    private void resolveWithFallback(final MusicTrack track, final boolean autoPlay,
            final int index, final int attempt,
    final boolean retriedRateLimit, final String forcedQuality) {
        if (lxEngine == null || !lxEngine.isReady()) return;
        // 每次解析都按当前网络取对应的音质偏好，WiFi 切换后立刻生效
        qualityIndex = currentQualityIndex();
        final String source = track.source;
        final LxSourceEngine.SourceInfo info = lxEngine.findSource(source);
        final boolean aggregate = info != null && info.aggregate;
        final String quality = forcedQuality != null ? forcedQuality : pickQuality(source);
        pickedQuality = quality;
        sourceBalancer.markUsed(source, MusicSourceBalancer.LANE_URL);
        lxEngine.resolveMusicUrl(track, quality, new LxSourceEngine.UrlCallback() {
            @Override
            public void onSuccess(String url) {
                if (isFinishing() || currentIndex != index) return;
                sourceBalancer.recordSuccess(source, MusicSourceBalancer.LANE_URL);
                resolveFailStreak = 0;
                lastFailedIndex = -1;
                track.url = url;
                tvEngineStatus.setText(R.string.audio_engine_ready);
                if (attempt > 0) {
                    // 换了平台：队列里这条也换成新平台的曲目，否则下次切回来又要重试一遍；
                    // 音源标记、封面、歌词都跟着切过去，但不动播放进度
                    if (index >= 0 && index < queue.size()) queue.set(index, track);
                    applyFallbackSource(track);
                    toast(getString(R.string.audio_fallback_source,
                            PlatformApi.displayName(track.source)));
                }
                prepare(track, autoPlay);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || currentIndex != index) return;
                sourceBalancer.recordFailure(source, MusicSourceBalancer.LANE_URL, message);
                // 限流不切源，跟 LX 一样随机等几秒再试一次
                if (!retriedRateLimit && MusicSourceBalancer.isRateLimited(message)) {
                    delayRateLimitRetry(track, autoPlay, index, attempt, forcedQuality);
                    return;
                }
                // 本平台解析不出来，先换成它支持的最高档音质再试一次，别直接跳平台。
                // 超时说明是网络/脚本卡住，不是音质问题，再试一次只会让用户多等一倍时间。
                if (forcedQuality == null && !"解析超时".equals(message)) {
                    String retryQuality = retryQualityFor(source, quality);
                    if (retryQuality != null) {
                        resolveWithFallback(track, autoPlay, index, attempt, retriedRateLimit,
                                retryQuality);
                        return;
                    }
                }
                int max = aggregate ? AGGREGATE_FALLBACK_MAX : FALLBACK_MAX_PLATFORMS;
                if (attempt >= max) {
                    handleResolveFailed(track, index, message);
                    return;
                }
                findFallbackSource(track, attempt, new SourceFoundCallback() {
                    @Override
                    public void onFound(MusicTrack candidate) {
                        if (isFinishing() || currentIndex != index) return;
                        resolveWithFallback(candidate, autoPlay, index, attempt + 1, false);
                    }

                    @Override
                    public void onNone() {
                        if (isFinishing() || currentIndex != index) return;
                        handleResolveFailed(track, index, message);
                    }
                });
            }
        }, aggregate ? AGGREGATE_RESOLVE_TIMEOUT_MS : 0L);
    }

    /** 平台声明了音质列表时，从用户偏好往下挑一个它真能给的，避免一上来就失败 */
    private String pickQuality(String source) {
        String wanted = QUALITIES[qualityIndex];
        LxSourceEngine.SourceInfo info = lxEngine == null ? null : lxEngine.findSource(source);
        if (info == null || info.qualitys == null || info.qualitys.isEmpty()
                || info.qualitys.contains(wanted)) return wanted;
        for (int i = qualityIndex - 1; i >= 0; i--) {
            if (info.qualitys.contains(QUALITIES[i])) return QUALITIES[i];
        }
        // 偏好已经是最低档、而源根本不提供这一档时，原来直接返回 QUALITIES[0]，
        // 脚本收到不认识的 type 往往返回空地址或别的资源；这里改成往上找它支持的档位
        for (int i = qualityIndex + 1; i < QUALITIES.length; i++) {
            if (info.qualitys.contains(QUALITIES[i])) return QUALITIES[i];
        }
        return wanted;
    }

    /**
     * 同一首歌在当前平台按某个音质解析失败时，先别急着换平台（换平台后的同名匹配可能
     * 命中伴奏/翻唱版，听起来像「人声很小」）。优先换成该源声明支持的另一档音质重试一次，
     * 通常是它最高支持的档位。
     *
     * @return 可重试的音质；没有其它可用档位时返回 null
     */
    private String retryQualityFor(String source, String tried) {
        LxSourceEngine.SourceInfo info = lxEngine == null ? null : lxEngine.findSource(source);
        if (info == null || info.qualitys == null || info.qualitys.isEmpty()) return null;
        for (int i = QUALITIES.length - 1; i >= 0; i--) {
            String q = QUALITIES[i];
            if (q.equals(tried)) continue;
            if (info.qualitys.contains(q)) return q;
        }
        return null;
    }

    private void delayRateLimitRetry(final MusicTrack track, final boolean autoPlay,
            final int index, final int attempt,
    final String forcedQuality) {
        long delay = RATE_LIMIT_RETRY_MIN_MS
                + (long) (Math.random() * (RATE_LIMIT_RETRY_MAX_MS - RATE_LIMIT_RETRY_MIN_MS));
        int seconds = Math.max(1, (int) ((delay + 500) / 1000));
        tvEngineStatus.setText(getString(R.string.audio_rate_limit_retry, seconds));
        autoSkipHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || currentIndex != index) return;
                resolveWithFallback(track, autoPlay, index, attempt, true, forcedQuality);
            }
        }, delay);
    }

    /**
     * 所有平台都拿不到播放地址：明确告诉用户是哪首歌、什么原因，然后自动下一首。
     * 连续失败到覆盖整队列就停下，避免列表里全是坏歌时无限空转。
     */
    private void handleResolveFailed(MusicTrack track, int index, String message) {
        if (isFinishing() || currentIndex != index) return;
        // 解析彻底失败必须停掉播放器：切源/切歌期间为了让过渡平滑，播放器里
        // 还留着上一首的媒体源在放。现在新地址拿不到，就必须把旧音乐停下，
        // 否则界面写着"暂无音源"，声音却还在放上一首，看起来像切换没生效。
        stopStalePlayback();
        // 直接在播放器界面上提示，不能只弹一个一闪而过的 toast
        final String noSource = getString(R.string.music_no_source);
        showNoSourceOnPlayer(noSource);
        toast(noSource);
        if (!getSetting("auto_skip_error", true) || queue.size() <= 1) return;
        if (index != lastFailedIndex) {
            resolveFailStreak++;
            lastFailedIndex = index;
        }
        // 整队都失败也照样往后切：这里原来直接 return，界面就永久停在
        // 「暂无该歌曲源」不动了，用户以为后面有源的歌也坏了。
        if (resolveFailStreak >= queue.size()) {
            toast(getString(R.string.audio_resolve_all_failed));
            resolveFailStreak = 0;
        }
        scheduleAutoSkip(index);
    }

    /**
     * 解析失败时停掉播放器里残留的旧媒体源。prepare() 只在拿到新地址后才会
     * stop + setMediaSource，失败路径没有这一步，旧歌会一直放到自动切歌为止。
     */
    private void stopStalePlayback() {
        if (player == null) return;
        try {
            cancelVolumeAnimator();
            setFade(1f);
            player.stop();
            updatePlayButton();
        } catch (Throwable ignored) {
        }
    }

    /** 主播放页的状态行和小歌词行都换成提示，切歌时由 bindTrack 恢复 */
    private void showNoSourceOnPlayer(String noSource) {
        tvEngineStatus.setText(noSource);
        tvEngineStatus.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_danger));
        if (tvLyric != null) {
            tvLyric.setText(noSource);
            tvLyric.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_danger));
        }
        if (tvFullLyric != null) tvFullLyric.setText(noSource);
        setCurrentLyricLine(noSource);
    }

    private void scheduleAutoSkip(final int index) {
        cancelAutoSkip();
        final int[] left = {(int) (AUTO_SKIP_DELAY_MS / 1000)};
        final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || currentIndex != index) {
                    autoSkipRunnable = null;
                    return;
                }
                if (left[0] <= 0) {
                    autoSkipRunnable = null;
                    playNext(true);
                    return;
                }
                tvEngineStatus.setText(getString(R.string.music_no_source) + "\n"
                        + getString(R.string.audio_auto_skip_countdown, left[0]));
                left[0]--;
                autoSkipHandler.postDelayed(this, 1000L);
            }
        };
        autoSkipRunnable = tick;
        tick.run();
    }

    void cancelAutoSkip() {
        autoSkipHandler.removeCallbacksAndMessages(null);
        autoSkipRunnable = null;
    }

    /** 音源加载迟迟没结果，也不能无限等：超时后按「没有源」提示并切歌 */
    private void scheduleEngineLoadTimeout(final int index, final MusicTrack track) {
        cancelEngineLoadTimeout();
        engineLoadTimeoutRunnable = new Runnable() {
            @Override
            public void run() {
                engineLoadTimeoutRunnable = null;
                if (isFinishing() || currentIndex != index || lxEngine != null && lxEngine.isReady()) return;
                sourcesLoadFinished = true;
                handleResolveFailed(track, index, getString(R.string.music_no_source));
            }
        };
        autoSkipHandler.postDelayed(engineLoadTimeoutRunnable, ENGINE_LOAD_TIMEOUT_MS);
    }

    private void cancelEngineLoadTimeout() {
        if (engineLoadTimeoutRunnable == null) return;
        autoSkipHandler.removeCallbacks(engineLoadTimeoutRunnable);
        engineLoadTimeoutRunnable = null;
    }

    /** 回退到别的平台后，只刷新跟「源」有关的显示，进度和播放状态保持不动 */
    private void applyFallbackSource(MusicTrack track) {
        if (tvSourceChip != null) {
            tvSourceChip.setText(PlatformApi.displayName(track.source));
        }
        if (ivCoverArt != null && !TextUtils.isEmpty(track.cover)) {
            ivCoverArt.setCoverUrl(track.cover);
        }
        if (ivMiniCover != null && !TextUtils.isEmpty(track.cover)) {
            ivMiniCover.setCoverUrl(track.cover);
        }
        // 歌词跟着新的源重拉一次（原来的平台本来就没歌词才会走到这里）
        lyricCacheKey = "";
        lyricController.loadLyric(track);
    }

    /**
     * 到其它平台找同一首歌。逐个平台串行搜索（搜索结果已经按相关度排序，
     * 取第一个同名同歌手的即可），全部落空再回调 onNone。
     */
    private void findFallbackSource(final MusicTrack origin, final int attempt,
    final SourceFoundCallback callback) {
        final List<String> candidates = new ArrayList<>();
        for (String platform : browsePlatforms()) {
            if (TextUtils.equals(platform, origin.source)) continue;
            // 没装对应 LX 源的平台，找到同款也解析不出地址，别浪费一次网络搜索
            if (lxEngine == null || lxEngine.findSource(platform) == null) continue;
            if (!candidates.contains(platform)) candidates.add(platform);
        }
        // 按健康度 + 使用次数轮转，熔断中的平台排到后面（全熔断时才用）
        List<String> ranked = sourceBalancer.rank(candidates, MusicSourceBalancer.LANE_URL, null);
        List<String> healthy = new ArrayList<>();
        for (String platform : ranked) {
            if (!sourceBalancer.isCoolingDown(platform, MusicSourceBalancer.LANE_URL)) {
                healthy.add(platform);
            }
        }
        final List<String> platforms = healthy.isEmpty() ? ranked : healthy;
        if (attempt >= platforms.size()) {
            callback.onNone();
            return;
        }
        final String platform = platforms.get(attempt);
        String keyword = TextUtils.isEmpty(origin.artist)
                ? origin.title : origin.title + " " + origin.artist;
        PlatformApi.search(platform, keyword, 1, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                MusicTrack hit = pickSameTrack(songs, origin);
                if (hit == null) {
                    findFallbackSource(origin, attempt + 1, callback);
                    return;
                }
                callback.onFound(hit);
            }

            @Override
            public void onError(String message) {
                sourceBalancer.recordFailure(platform, MusicSourceBalancer.LANE_URL, message);
                findFallbackSource(origin, attempt + 1, callback);
            }
        });
    }

    /**
     * 同名（或高度相似）且歌手对得上，才算同一首歌。
     *
     * <p>版本必须一致：歌名括号里的「伴奏 / 纯音乐 / 消音 / Live / DJ / 翻唱」等信息会被
     * {@link #normalizeSongName} 连同括号一起去掉，只看歌名会把伴奏版当成原曲——回退到
     * 别的平台后播出来就是「人声很小、像纯音乐」。所以这里先比版本标记，再比歌名。
     */
    MusicTrack pickSameTrack(List<MusicTrack> songs, MusicTrack origin) {
        if (songs == null || songs.isEmpty()) return null;
        String title = normalizeSongName(origin.title);
        if (TextUtils.isEmpty(title)) return null;
        String tag = versionTag(origin.title);
        String artist = origin.artist == null ? "" : origin.artist;
        MusicTrack best = null;
        int bestRank = 0;
        for (MusicTrack song : songs) {
            if (song == null) continue;
            String other = normalizeSongName(song.title);
            if (TextUtils.isEmpty(other)) continue;
            if (!tag.equals(versionTag(song.title))) continue;
            boolean exact = other.equals(title);
            if (!exact && !other.contains(title) && !title.contains(other)) continue;
            String otherArtist = song.artist == null ? "" : song.artist;
            int rank;
            if (TextUtils.isEmpty(artist) || TextUtils.isEmpty(otherArtist)) {
                rank = exact ? 3 : 1;
            } else if (otherArtist.contains(artist) || artist.contains(otherArtist)) {
                rank = exact ? 4 : 3;
            } else {
                // 歌名对得上但歌手完全不是一个人：只认全等，且排在最后
                rank = exact ? 2 : 0;
            }
            if (rank > bestRank) {
                bestRank = rank;
                best = song;
            }
        }
        return best;
    }

    /** 版本标记词：命中任意一个就写进 {@link #versionTag} 的结果 */
    private static final String[] VERSION_WORDS = {
            "伴奏", "纯音乐", "纯享", "消音", "伴唱", "和声", "卡拉ok", "ktv",
            "instrumental", "inst", "offvocal", "off vocal", "karaoke",
            "现场", "演唱会", "live", "翻唱", "cover", "remix", "dj", "混音", "慢摇",
            "串烧", "片段", "试听", "铃声", "加速", "降速", "变速", "spedup", "sped up",
            "slowed", "nightcore", "钢琴", "吉他", "八音盒", "古筝", "二胡", "笛子", "口琴",
            "demo", "女声", "男声", "粤语", "国语", "英文", "日文", "韩文"
    };

    /** 拉丁字母词按整词匹配，避免 "Alive" 命中 "live"、"DJ" 命中普通单词 */
    private static final java.util.regex.Pattern[] VERSION_PATTERNS = buildVersionPatterns();

    private static java.util.regex.Pattern[] buildVersionPatterns() {
        java.util.regex.Pattern[] out = new java.util.regex.Pattern[VERSION_WORDS.length];
        for (int i = 0; i < VERSION_WORDS.length; i++) {
            String w = VERSION_WORDS[i];
            boolean ascii = true;
            for (int k = 0; k < w.length(); k++) {
                if (w.charAt(k) > 127) {
                    ascii = false;
                    break;
                }
            }
            out[i] = ascii
                    ? java.util.regex.Pattern.compile("(?<![a-z0-9])"
                    + java.util.regex.Pattern.quote(w) + "(?![a-z0-9])")
                    : null;
        }
        return out;
    }

    /** 一首歌的版本标记集合（拼成字符串比较）；没标记返回空串 */
    private static String versionTag(String name) {
        if (name == null || name.isEmpty()) return "";
        String lower = name.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < VERSION_WORDS.length; i++) {
            java.util.regex.Pattern p = VERSION_PATTERNS[i];
            boolean hit = p != null ? p.matcher(lower).find() : lower.contains(VERSION_WORDS[i]);
            if (hit) sb.append(VERSION_WORDS[i]).append('|');
        }
        return sb.toString();
    }

    private static String normalizeSongName(String name) {
        if (name == null) return "";
        String value = name.replaceAll("[\\(（\\[【].*?[\\)）\\]】]", "");
        return value.replaceAll("[\\s\\-_/·.]+", "").toLowerCase(Locale.ROOT);
    }

    private void prepare(MusicTrack track, boolean autoPlay) {
        if (player == null || TextUtils.isEmpty(track.url)) return;
        try {
            resetVolume();
            endFadeStarted = false;
            // 换歌了：响度匹配按新曲目的缓存值换增益，没缓存就等这一遍测完
            if (soundEffects != null) soundEffects.setTrack(effectController.loudnessKey(track));
            // 先停掉旧媒体源，再按当前缓存上限取缓存；上限改过时这里会安全重建缓存
            player.stop();
            if (track.isLocal()) {
                player.setMediaItem(MediaItem.fromUri(track.url));
            } else {
                player.setMediaSource(new DefaultMediaSourceFactory(
                        MusicAudioCache.dataSourceFactory(this, audioCacheKey(track)))
                        .createMediaSource(MediaItem.fromUri(track.url)));
            }
            player.prepare();
            // 手动切换音源时保留播放进度：解析完在 prepare 之后 seek 回去
            if (resumeSeekMs > 0L) {
                player.seekTo(resumeSeekMs);
                resumeSeekMs = 0L;
            }
            // 从这里开始播放器里的就是新歌了，进度可以正常读
            progressPendingReset = false;
            progressHandler.removeCallbacks(progressResetTimeout);
            if (autoPlay) {
                player.play();
                fadeIn();
            }
            updatePlayButton();
        } catch (Throwable th) {
            toast(getString(R.string.audio_resolve_failed));
        }
    }

    /** 稳定缓存键：音源地址会带过期签名，不能用 URL 当缓存键；音质用实际选中的那档 */
    private String audioCacheKey(MusicTrack track) {
        String id = TextUtils.isEmpty(track.id)
                ? String.valueOf(track.url == null ? 0 : track.url.hashCode()) : track.id;
        String quality = TextUtils.isEmpty(pickedQuality) ? QUALITIES[qualityIndex] : pickedQuality;
        return track.source + ":" + id + ":" + quality;
    }

    private void bindTrack(MusicTrack track) {
        // 换歌了：先把上一首这一段播放结算掉，再开新的一条
        pickedQuality = "";
        resumeSeekMs = 0L;
        currentDurationMs = 0L;
        settingsController.flushPlayRecord();
        settingsController.beginPlayRecord(track);
        tvSongTitle.setText(track.title);
        tvSongArtist.setText(track.artist);
        // 上一首可能留下「暂无该歌曲源」的警示色，切歌先恢复常态
        tvEngineStatus.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_tertiary));
        tvLyric.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_primary));
        seekBar.setProgress(0);
        tvPosition.setText(R.string._00_00);
        tvDuration.setText(R.string._00_00);
        // 新地址解析出来之前播放器还在放上一首，这期间进度一律按 0 显示，
        // 不然进度条会「先显示旧进度 → 再弹回开头」，切换感很脏
        progressPendingReset = true;
        progressHandler.removeCallbacks(progressResetTimeout);
        progressHandler.postDelayed(progressResetTimeout, 12000);
        tvMiniTitle.setText(track.title);
        tvMiniArtist.setText(track.artist);

        tvPlaySource.setText(currentListName());
        // 还没有真正的歌词源，先显示「歌名 - 歌手」这一行，和设计稿一致
        String lyricLine = track.title + " - " + track.artist;
        tvLyric.setText(lyricLine);
        if (tvFullLyric != null) tvFullLyric.setText(lyricLine);
        currentLyricLine = lyricLine;
        if (desktopLyric != null && desktopLyric.isShowing()) desktopLyric.setLine(lyricLine);
        if (tvSourceChip != null) {
            tvSourceChip.setText(track.isLocal() ? getString(R.string.music_category_local)
                    : PlatformApi.displayName(track.source));
        }
        if (tvQualityChip != null) tvQualityChip.setText(QUALITY_LABELS[qualityIndex]);
        lyricController.loadLyric(track);

        // 没有真实封面，就用歌名算一套稳定的渐变，播放页和胶囊里保持同一张
        if (ivMiniCover != null) {
            ivMiniCover.setLabel(track.title);
            if (TextUtils.isEmpty(track.cover)) ivMiniCover.setCover(null);
            else ivMiniCover.setCoverUrl(track.cover);
        }
        if (ivCoverArt != null) {
            ivCoverArt.setLabel(track.title);
            ivCoverArt.setCornerRadiusDp(24);
            if (TextUtils.isEmpty(track.cover)) ivCoverArt.setCover(null);
            else ivCoverArt.setCoverUrl(track.cover);
            applyAmbientBackground();
        }

        lyricController.applyFavoriteIcon(ivFavIcon, isFavorite(track));

        // 评论抽屉开着的时候切歌：直接换成新歌的评论
        if (commentDialog != null && commentDialog.isShowing()
                && !TextUtils.equals(commentKey, track.source + ":" + track.id)) {
            commentController.reloadCommentSheet(track);
        }
    }

    /**
     * 背景：从歌曲封面推一个主色，做成柔和的径向扩散。
     * 封面还没解码完时先用标题算出来的占位色顶上，解码完由
     * {@link MusicCoverView.OnCoverLoadedListener} 再刷一次。
     *
     * <p>卡片和底层各放一份当前环境色：平时卡片盖住底层看不出差别；上下滑时
     * 底层按方向换成相邻曲目的主色，卡片滑开就能看到下一首/上一首的背景。</p>
     */
    private void applyAmbientBackground() {
        if (playerRoot == null || ivCoverArt == null) return;
        try {
            int base = ThemeUtil.resolveColor(this, R.color.ui_bg);
            android.graphics.Bitmap cover = ivCoverArt.getCoverBitmap();
            int fallback = ivCoverArt.placeholderColor();
            // 每个 View 各要一个实例：Drawable 的 bounds 是共享的，不能一个对象挂两个 View
            if (playerCard != null) {
                playerCard.setBackground(
                        com.github.tvbox.osc.ui.widget.MusicAmbientDrawable.fromCover(cover, fallback, base));
            }
            playerRoot.setBackground(
                    com.github.tvbox.osc.ui.widget.MusicAmbientDrawable.fromCover(cover, fallback, base));
            if (lyricRoot != null) {
                lyricRoot.setBackground(
                        com.github.tvbox.osc.ui.widget.MusicAmbientDrawable.fromCover(cover, fallback, base));
            }
        } catch (Throwable ignored) {
            playerRoot.setBackgroundResource(R.drawable.bg_music_player_ambient);
        }
    }

    /** 滑动方向确定：底层换成相邻那首的主色，卡片滑走时露出来 */
    private void applyNeighborAmbient(int direction) {
        if (playerRoot == null || queue.isEmpty() || currentIndex < 0) return;
        int index = direction < 0
                ? (currentIndex + 1) % queue.size()
                : (currentIndex - 1 + queue.size()) % queue.size();
        MusicTrack neighbor = queue.get(index);
        int base = ThemeUtil.resolveColor(this, R.color.ui_bg);
        int accent = MusicCoverView.placeholderColorFor(neighbor.title);
        playerRoot.setBackground(
                com.github.tvbox.osc.ui.widget.MusicAmbientDrawable.fromColor(accent, base));
    }

    /** 顶栏那行小字：从哪个列表点进来的 */
    private String currentListName() {
        if (currentPage == PAGE_MINE) return getString(R.string.mine_title);
        MusicTrack track = currentTrack();
        if (track != null && track.isLocal()) return getString(R.string.music_category_local);
        return getString(R.string.music_source_private);
    }

    void togglePlay() {
        if (player == null) return;
        if (player.getPlaybackState() == Player.STATE_IDLE || player.getMediaItemCount() == 0) {
            if (currentIndex >= 0) playAt(currentIndex, true);
            return;
        }
        if (player.isPlaying() || player.getPlayWhenReady()) {
            pauseWithFade();
        } else {
            resumeWithFade();
        }
    }

    /** 暂停：先线性压到静音再 pause，硬切会「啪」一下 */
    private void pauseWithFade() {
        if (player == null) return;
        // 缓冲中 isPlaying() 是 false，但 playWhenReady 已经是 true，也要能暂停
        if (!player.isPlaying() && !player.getPlayWhenReady()) return;
        fadeOutThen(new Runnable() {
            @Override
            public void run() {
                if (player == null) return;
                player.pause();
                pushNotification(true);
            }
        });
    }

    private void resumeWithFade() {
        if (player == null) return;
        endFadeStarted = false;
        player.play();
        fadeIn();
        pushNotification(true);
    }

    /** 淡入淡出改由 DSP 增益节点执行：与响度增益、切歌斜坡共用一个乘数，不会互相打架 */
    private float currentFade() {
        return soundEffects != null ? soundEffects.getFadeGain() : 1f;
    }

    private void setFade(float value) {
        if (soundEffects != null) {
            soundEffects.setFadeGain(value);
        } else if (player != null) {
            player.setVolume(value);
        }
    }

    /** 从当前音量线性淡到 0，结束后执行 action */
    private void fadeOutThen(final Runnable action) {
        if (player == null) {
            if (action != null) action.run();
            return;
        }
        cancelVolumeAnimator();
        final ValueAnimator animator = ValueAnimator.ofFloat(currentFade(), 0f);
        animator.setDuration(FADE_OUT_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                setFade((Float) animation.getAnimatedValue());
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (cancelled || volumeAnimator != animator) return;
                volumeAnimator = null;
                if (action != null) action.run();
            }
        });
        volumeAnimator = animator;
        animator.start();
    }

    /** 从静音线性升到原音量 */
    private void fadeIn() {
        if (player == null) return;
        cancelVolumeAnimator();
        setFade(0f);
        final ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(FADE_IN_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                setFade((Float) animation.getAnimatedValue());
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (volumeAnimator == animator) volumeAnimator = null;
                setFade(1f);
            }
        });
        volumeAnimator = animator;
        animator.start();
    }

    /** 结尾淡出：按剩余时长线性收尾，听起来是「自然收住」而不是断掉 */
    private void startEndFade(long durationMs) {
        if (player == null) return;
        cancelVolumeAnimator();
        final ValueAnimator animator = ValueAnimator.ofFloat(currentFade(), 0f);
        animator.setDuration(Math.max(300, durationMs));
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                setFade((Float) animation.getAnimatedValue());
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (volumeAnimator == animator) volumeAnimator = null;
            }
        });
        volumeAnimator = animator;
        animator.start();
    }

    private void resetVolume() {
        cancelVolumeAnimator();
        setFade(1f);
        if (player != null) player.setVolume(1f);
    }

    private void cancelVolumeAnimator() {
        if (volumeAnimator != null) {
            ValueAnimator animator = volumeAnimator;
            volumeAnimator = null;
            animator.cancel();
        }
    }

    void playNext(boolean autoPlay) {
        if (queue.isEmpty()) return;
        playAt((currentIndex + 1) % queue.size(), autoPlay);
    }

    private void playPrevious() {
        playPrevious(false);
    }

    /**
     * @param force true 表示忽略「播过 3 秒先回开头」的习惯，直接切上一首（下滑手势用）
     */
    private void playPrevious(boolean force) {
        if (queue.isEmpty()) return;
        if (!force && player != null && player.getCurrentPosition() > 3000) {
            player.seekTo(0);
            return;
        }
        int previous = currentIndex <= 0 ? queue.size() - 1 : currentIndex - 1;
        playAt(previous, true);
    }

    private void onTrackEnded() {
        // 定时到点且要求播完整首歌：这里停，不再进下一首
        if (sleepTimerEnd > 0 && System.currentTimeMillis() >= sleepTimerEnd) {
            settingsController.stopForSleepTimer();
            return;
        }
        // 下一首从满音量开始，别接着上一首的淡出状态
        resetVolume();
        endFadeStarted = false;
        if (playMode == MODE_SINGLE) {
            if (player != null) {
                player.seekTo(0);
                player.play();
                fadeIn();
            }
            return;
        }
        playNext(true);
    }

    private boolean isPlaying() {
        return player != null && player.isPlaying();
    }

    void updatePlayButton() {
        boolean playing = isPlaying();
        int icon = playing ? R.drawable.ic_music_pause : R.drawable.ic_music_play_fill;
        if (btnPlayPause != null) {
            btnPlayPause.setImageResource(icon);
            btnPlayPause.setContentDescription(getString(playing ? R.string.audio_pause : R.string.audio_play));
        }
        if (btnLyricPlay != null) btnLyricPlay.setImageResource(icon);
        // 播放列表里当前行的跳动图标跟着播放/暂停走
        if (panelAdapter != null) panelAdapter.setPlaying(playing);
    }

    private void loadQualityPrefs() {
        SharedPreferences pref = getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE);
        qualityWifiIndex = Math.max(0, Math.min(QUALITIES.length - 1, pref.getInt("quality_wifi", 2)));
        qualityMobileIndex = Math.max(0, Math.min(QUALITIES.length - 1, pref.getInt("quality_mobile", 0)));
        qualityIndex = currentQualityIndex();
    }

    private boolean isWifiConnected() {
        ConnectivityManager manager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network network = manager.getActiveNetwork();
            if (network == null) return false;
            NetworkCapabilities caps = manager.getNetworkCapabilities(network);
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        }
        android.net.NetworkInfo info = manager.getActiveNetworkInfo();
        return info != null && info.isConnected() && info.getType() == ConnectivityManager.TYPE_WIFI;
    }

    private int currentQualityIndex() {
        if (tempQualityIndex >= 0 && tempQualityIndex < QUALITIES.length) return tempQualityIndex;
        return isWifiConnected() ? qualityWifiIndex : qualityMobileIndex;
    }

    private void updateQualityLabel() {
        qualityIndex = currentQualityIndex();
        if (tvSettingQuality != null) tvSettingQuality.setText(QUALITY_LABELS[qualityIndex]);
        if (tvQualityChip != null) tvQualityChip.setText(QUALITY_LABELS[qualityIndex]);
    }

    private void initQualityPage() {
        if (findViewById(R.id.btnQualityBack) != null) {
            findViewById(R.id.btnQualityBack).setOnClickListener(v -> onBackPressed());
        }
        refreshQualitySettings();
    }

    // ------------------------------------------------------------------ 音效

    static float freqFromProgress(int progress) {
        return (float) (20.0 * Math.pow(1000.0, progress / 100.0));
    }

    static int freqProgress(float freq) {
        double p = 100.0 * Math.log(freq / 20.0) / Math.log(1000.0);
        return (int) Math.max(0, Math.min(100, Math.round(p)));
    }

    static float qFromProgress(int progress) {
        return (float) (0.3 * Math.pow(8.0 / 0.3, progress / 100.0));
    }

    static int qProgress(float q) {
        double p = 100.0 * Math.log(q / 0.3) / Math.log(8.0 / 0.3);
        return (int) Math.max(0, Math.min(100, Math.round(p)));
    }

    static String formatFreq(float freq) {
        if (freq < 1000f) return Math.round(freq) + "Hz";
        return String.format(Locale.US, "%.1fkHz", freq / 1000f).replace(".0kHz", "kHz");
    }

    static String centerLabel(float k) {
        if (k <= 0.01f) return "关闭";
        return Math.round(k * 100) + "%";
    }

    private static boolean isSpatialMime(String mime) {
        if (TextUtils.isEmpty(mime)) return false;
        return MimeTypes.AUDIO_E_AC3_JOC.equals(mime)
                || MimeTypes.AUDIO_AC3.equals(mime)
                || MimeTypes.AUDIO_DTS.equals(mime)
                || MimeTypes.AUDIO_DTS_HD.equals(mime);
    }

    static String crossfeedLabel(float g) {
        if (g <= 0.01f) return "关闭";
        if (g < 0.65f) return "轻";
        if (g < 0.8f) return "标准";
        return "强";
    }

    // ------------------------------------------------------------------ 预设管理

    static int presetIcon(String id) {
        if (id == null) return R.drawable.ic_music_effect_sheet;
        switch (id) {
            case "smart":
                return R.drawable.ic_effect_smart;
            case "hifi":
            case "flat":
                return R.drawable.ic_effect_hifi;
            case "spatial":
                return R.drawable.ic_effect_spatial;
            case "bass":
            case "sport":
                return R.drawable.ic_effect_bass;
            case "live":
                return R.drawable.ic_effect_live;
            case "vocal":
                return R.drawable.ic_effect_vocal;
            case "acoustic":
                return R.drawable.ic_effect_acoustic;
            case "hiphop":
                return R.drawable.ic_effect_hiphop;
            case "ancient":
                return R.drawable.ic_effect_ancient;
            case "acg":
                return R.drawable.ic_effect_acg;
            case "cinema":
                return R.drawable.ic_effect_cinema;
            case "party":
                return R.drawable.ic_effect_live;
            default:
                return R.drawable.ic_music_effect_sheet;
        }
    }

    static int progressToDb(int progress) {
        return progress - 6;
    }

    static int dbToProgress(float db) {
        int v = Math.round(db) + 6;
        if (v < 0) v = 0;
        if (v > 12) v = 12;
        return v;
    }

    static String quickDbText(int progress) {
        int db = progressToDb(progress);
        return (db > 0 ? "+" : "") + db + "dB";
    }

    private void refreshQualitySettings() {
        buildQualityRows(wifiQualityList, true);
        buildQualityRows(mobileQualityList, false);
    }

    private void buildQualityRows(LinearLayout container, final boolean wifi) {
        if (container == null) return;
        container.removeAllViews();
        int selected = wifi ? qualityWifiIndex : qualityMobileIndex;
        for (int i = 0; i < QUALITIES.length; i++) {
            final int index = i;
            View row = getLayoutInflater().inflate(R.layout.item_music_quality_option, container, false);
            ((TextView) row.findViewById(R.id.tvQualityName)).setText(QUALITY_NAMES[i]);
            ((TextView) row.findViewById(R.id.tvQualityDesc)).setText(QUALITY_SIZES[i]);
            ((ImageView) row.findViewById(R.id.ivQualityCheck)).setImageResource(
                    i == selected ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
            row.setOnClickListener(v -> applyQualityChoice(index, wifi));
            container.addView(row);
        }
    }

    private void applyQualityChoice(int index, boolean wifi) {
        // 从设置页改了永久配置，临时覆盖立即失效
        tempQualityIndex = -1;
        if (wifi) qualityWifiIndex = index;
        else qualityMobileIndex = index;
        getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE).edit()
                .putInt(wifi ? "quality_wifi" : "quality_mobile", index).apply();
        updateQualityLabel();
        refreshQualitySettings();
        reloadCurrentTrackKeepingProgress();
    }

    /** 切换音质后重新解析并播放当前曲目，但保留当前播放进度和播放/暂停状态 */
    private void reloadCurrentTrackKeepingProgress() {
        MusicTrack track = currentTrack();
        if (track == null || track.isLocal() || currentIndex < 0) return;
        long pos = lyricController.lyricPosition();
        boolean playing = isPlaying();
        playAt(currentIndex, playing);
        // playAt 里的 bindTrack 会清掉 resumeSeekMs，这里在异步解析完成前重新挂上
        if (pos > 0L) resumeSeekMs = pos;
    }

    private String playModeLabel() {
        return playMode == MODE_SINGLE
                ? getString(R.string.audio_mode_single) : getString(R.string.audio_mode_sequence);
    }

    private String playModeShortLabel() {
        return playMode == MODE_SINGLE
                ? getString(R.string.music_mode_short_single) : getString(R.string.music_mode_short_sequence);
    }

    void updateModeLabel() {
        if (btnPanelMode != null) {
            btnPanelMode.setImageResource(playMode == MODE_SINGLE
                    ? R.drawable.ic_music_mode_single : R.drawable.ic_music_mode_sequence);
        }
    }

    // ------------------------------------------------------------------ 页面切换

    void showPage(int page, boolean animate) {
        if (page == PAGE_NOW_PLAYING && panelVisible) hidePanel();
        // 离开歌词页时退出校准态，免得辅助线和提示条留在别的页面上
        if (page != PAGE_LYRIC && lyricCalibrating) lyricController.exitLyricCalibration();
        // 逐字刷新只在歌词页跑，离开就停，别在后台空转
        if (page != PAGE_LYRIC) lyricController.stopLyricTicker();
        // 设置页的状态文字/开关每次进来都按磁盘上的配置重刷一遍
        if (page == PAGE_SETTINGS) {
            settingsController.refreshSettingsLabels();
            settingsController.refreshAudioCacheLimitLabel();
            settingsController.refreshCacheLabels();
        } else if (page == PAGE_PLAY_SETTINGS) settingsController.refreshPlaySettings();
        else if (page == PAGE_DESKTOP_LYRIC) settingsController.refreshDesktopLyricLabels();
        else if (page == PAGE_MUSIC_STATS) settingsController.buildStatsPage(true);
        else if (page == PAGE_QUALITY) refreshQualitySettings();
        else if (page == PAGE_EFFECT) effectController.refreshEffectPage();
        else if (page == PAGE_MINE) collectionController.refreshMineTitle();
        View target = page == PAGE_HOME ? musicHome
                : page == PAGE_NOW_PLAYING ? nowPlayingPage
                : page == PAGE_SETTINGS ? settingsPage
                : page == PAGE_PLAY_SETTINGS ? playSettingsPage
                : page == PAGE_DESKTOP_LYRIC ? desktopLyricPage
                : page == PAGE_MUSIC_STATS ? statsPage
                : page == PAGE_QUALITY ? qualitySettingsPage
                : page == PAGE_EFFECT ? effectPage
                : page == PAGE_MINE ? minePage
                : page == PAGE_FAVORITE ? favoritePage
                : page == PAGE_RECENT ? recentPage
                : page == PAGE_LOCAL ? localPage
                : page == PAGE_ADD_FROM_RECENT ? addFromRecentPage
                : page == PAGE_BATCH_SELECT ? batchPage
                : page == PAGE_PLAYLIST_BATCH ? playlistBatchPage
                : page == PAGE_SEARCH ? searchPage
                : page == PAGE_CUSTOM_PLAYLIST ? playlistDetailPage
                : page == PAGE_COLLECTION_DETAIL ? collectionPage
                : page == PAGE_PLAYLIST_LIST ? playlistListPage
                : page == PAGE_PLATFORM_BOARDS ? platformBoardsPage
                : page == PAGE_BOARD_TRACKS ? boardTracksPage : lyricPage;
        if (target == null) return;
        boolean changed = currentPage != page;
        currentPage = page;

        setPageVisible(musicHome, page == PAGE_HOME);
        setPageVisible(nowPlayingPage, page == PAGE_NOW_PLAYING);
        setPageVisible(settingsPage, page == PAGE_SETTINGS);
        setPageVisible(playSettingsPage, page == PAGE_PLAY_SETTINGS);
        setPageVisible(desktopLyricPage, page == PAGE_DESKTOP_LYRIC);
        setPageVisible(statsPage, page == PAGE_MUSIC_STATS);
        setPageVisible(qualitySettingsPage, page == PAGE_QUALITY);
        setPageVisible(effectPage, page == PAGE_EFFECT);
        setPageVisible(minePage, page == PAGE_MINE);
        setPageVisible(lyricPage, page == PAGE_LYRIC);
        setPageVisible(favoritePage, page == PAGE_FAVORITE);
        setPageVisible(recentPage, page == PAGE_RECENT);
        setPageVisible(localPage, page == PAGE_LOCAL);
        setPageVisible(addFromRecentPage, page == PAGE_ADD_FROM_RECENT);
        setPageVisible(batchPage, page == PAGE_BATCH_SELECT);
        setPageVisible(playlistBatchPage, page == PAGE_PLAYLIST_BATCH);
        setPageVisible(searchPage, page == PAGE_SEARCH);
        setPageVisible(playlistDetailPage, page == PAGE_CUSTOM_PLAYLIST);
        setPageVisible(collectionPage, page == PAGE_COLLECTION_DETAIL);
        // 推荐卡（潮趣日推/新歌大赏）与平台歌单共用此详情页，每次进入都从顶部开始，
        // 避免单 Activity 多页面常驻导致 ScrollView 继承上一次的 scrollY
        if (page == PAGE_COLLECTION_DETAIL && changed && colScroll != null) {
            colScroll.scrollTo(0, 0);
        }
        setPageVisible(playlistListPage, page == PAGE_PLAYLIST_LIST);
        setPageVisible(platformBoardsPage, page == PAGE_PLATFORM_BOARDS);
        setPageVisible(boardTracksPage, page == PAGE_BOARD_TRACKS);
        // 播放页、歌词页、设置页和新增的独立页都是整屏页，把底栏收起来
        if (bottomBar != null) {
            bottomBar.setVisibility(shouldShowBottomBar(page) ? View.VISIBLE : View.GONE);
        }

        if (animate && changed) {
            target.setAlpha(0f);
            target.setTranslationY(dp(page == PAGE_HOME ? -12 : 16));
            target.animate().alpha(1f).translationY(0f).setDuration(220).start();
        }
        int accent = ThemeUtil.resolveColor(this, R.color.ui_accent);
        int normal = ThemeUtil.resolveColor(this, R.color.ui_text_secondary);
        btnMusicHome.setColorFilter(page == PAGE_HOME ? accent : normal);
        btnMusicSettings.setColorFilter(page == PAGE_MINE ? accent : normal);
        // 桌面歌词只在前台之外或桌面歌词设置页显示，切页时同步一次显隐
        settingsController.applyDesktopLyricSetting(false);
    }

    /** 当前页面无键盘时底栏是否应显示（整屏页隐藏）。供 showPage 与 IME insets listener 共用，单一真相源 */
    private boolean shouldShowBottomBar(int page) {
        return !(page == PAGE_NOW_PLAYING || page == PAGE_LYRIC
                || page == PAGE_SETTINGS || page == PAGE_PLAY_SETTINGS
                || page == PAGE_DESKTOP_LYRIC || page == PAGE_QUALITY
                || page == PAGE_EFFECT
                || page == PAGE_ADD_FROM_RECENT || page == PAGE_BATCH_SELECT
                || page == PAGE_PLAYLIST_BATCH
                || page == PAGE_PLATFORM_BOARDS || page == PAGE_BOARD_TRACKS);
    }

    private void setPageVisible(View page, boolean visible) {
        if (page == null) return;
        page.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            page.setAlpha(1f);
            page.setTranslationY(0f);
        }
    }

    // ------------------------------------------------------------------ 评论

    /** 播放页竖向三点：按参考图保留项的歌曲详情抽屉 */
    private void showPlayerTrackSheet() {
        final MusicTrack track = currentTrack();
        if (track == null) return;
        Dialog dialog = showBottomSheet(R.layout.music_player_track_sheet);
        dialog.findViewById(R.id.playerTrackScrim).setOnClickListener(v -> dialog.dismiss());

        MusicCoverView cover = dialog.findViewById(R.id.ivPlayerTrackCover);
        cover.setLabel(track.title);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(track.cover)) cover.setCoverUrl(track.cover);
        ((TextView) dialog.findViewById(R.id.tvPlayerTrackTitle)).setText(track.title);
        ((TextView) dialog.findViewById(R.id.tvPlayerTrackArtist)).setText(track.artist);

        final View mode = dialog.findViewById(R.id.btnPlayerTrackMode);
        final ImageView modeIcon = dialog.findViewById(R.id.ivPlayerTrackMode);
        final TextView modeText = dialog.findViewById(R.id.tvPlayerTrackMode);
        modeIcon.setImageResource(playMode == MODE_SINGLE
                ? R.drawable.ic_music_mode_single : R.drawable.ic_music_mode_sequence);
        modeText.setText(playModeShortLabel());
        mode.setOnClickListener(v -> {
            playMode = playMode == MODE_SEQUENCE ? MODE_SINGLE : MODE_SEQUENCE;
            updateModeLabel();
            modeIcon.setImageResource(playMode == MODE_SINGLE
                    ? R.drawable.ic_music_mode_single : R.drawable.ic_music_mode_sequence);
            modeText.setText(playModeShortLabel());
            toast(getString(R.string.audio_play_mode) + " · " + playModeLabel());
        });

        dialog.findViewById(R.id.btnPlayerTrackAdd).setOnClickListener(v -> {
            dialog.dismiss();
            List<MusicTrack> pending = new ArrayList<>();
            pending.add(track);
            collectionController.showAddToPlaylistSheet(pending, PAGE_NOW_PLAYING, null);
        });
        dialog.findViewById(R.id.btnPlayerTrackDownload).setOnClickListener(v -> {
            dialog.dismiss();
            toast(getString(R.string.mine_toast_soon));
        });

        ((TextView) dialog.findViewById(R.id.tvPlayerTrackArtistRow)).setText(
                getString(R.string.music_artist_prefix) + track.artist);
        dialog.findViewById(R.id.rowPlayerTrackArtist).setOnClickListener(v -> {
            dialog.dismiss();
            searchController.openSearchPage(SEARCH_SCOPE_GLOBAL, "", track.artist);
            searchController.commitPageSearch();
        });

        ((TextView) dialog.findViewById(R.id.tvPlayerTrackAlbumRow)).setText(
                getString(R.string.music_album) + "：" + (TextUtils.isEmpty(track.album) ? "—" : track.album));
        dialog.findViewById(R.id.rowPlayerTrackAlbum).setOnClickListener(v -> {
            dialog.dismiss();
            searchController.openSearchPage(SEARCH_SCOPE_GLOBAL, "", track.album);
            searchController.commitPageSearch();
        });

        ((TextView) dialog.findViewById(R.id.tvPlayerTrackTimerValue)).setText(
                sleepTimerEnd > 0 ? settingsController.timerRemainingLabel() : getString(R.string.music_settings_timer_off));
        dialog.findViewById(R.id.rowPlayerTrackTimer).setOnClickListener(v -> {
            dialog.dismiss();
            settingsController.showTimerSheet();
        });

        dialog.findViewById(R.id.btnPlayerTrackEffect).setOnClickListener(v -> {
            dialog.dismiss();
            effectController.showEffectSheet();
        });

        ((TextView) dialog.findViewById(R.id.tvPlayerTrackQuality)).setText(
                QUALITY_LABELS[currentQualityIndex()]);
        dialog.findViewById(R.id.rowPlayerTrackQuality).setOnClickListener(v -> {
            dialog.dismiss();
            showQuickQualitySheet();
        });
    }

    /** 歌曲详情里的音质抽屉：临时覆盖，只作用于当前进程 */
    private void showQuickQualitySheet() {
        Dialog dialog = showBottomSheet(R.layout.music_quality_quick_sheet);
        dialog.findViewById(R.id.quickQualityScrim).setOnClickListener(v -> dialog.dismiss());
        LinearLayout list = dialog.findViewById(R.id.quickQualityList);
        if (list == null) return;
        list.removeAllViews();
        int selected = currentQualityIndex();
        for (int i = 0; i < QUALITIES.length; i++) {
            final int index = i;
            View row = getLayoutInflater().inflate(R.layout.item_music_quality_option, list, false);
            ((TextView) row.findViewById(R.id.tvQualityName)).setText(QUALITY_NAMES[i]);
            ((TextView) row.findViewById(R.id.tvQualityDesc)).setText(QUALITY_SIZES[i]);
            ((ImageView) row.findViewById(R.id.ivQualityCheck)).setImageResource(
                    i == selected ? R.drawable.bg_check_circle_on
                            : R.drawable.bg_check_circle_off);
            row.setOnClickListener(v -> {
                tempQualityIndex = index;
                updateQualityLabel();
                dialog.dismiss();
                if (index != selected) reloadCurrentTrackKeepingProgress();
            });
            list.addView(row);
        }
    }

    /**
     * 点「来源」弹出的切换音源抽屉：对每个已装 LX 音源的平台按「歌名 + 歌手」搜一遍，
     * 只有搜到同款（同名同歌手、同版本）的平台才列进菜单，避免切过去播成伴奏/翻唱。
     */
    private void showSourceSwitchSheet() {
        final MusicTrack track = currentTrack();
        if (track == null) return;
        if (track.isLocal()) {
            toast(getString(R.string.music_switch_source_local));
            return;
        }
        if (lxEngine == null || !lxEngine.isReady()) {
            toast(getString(R.string.audio_engine_loading));
            return;
        }
        final Dialog dialog = showBottomSheet(R.layout.music_source_quick_sheet);
        dialog.findViewById(R.id.quickSourceScrim).setOnClickListener(v -> dialog.dismiss());
        final LinearLayout list = dialog.findViewById(R.id.quickSourceList);
        final TextView loading = dialog.findViewById(R.id.tvSourceLoading);
        if (list == null) return;
        list.removeAllViews();
        // 当前音源放第一行，只做标识不可点
        addSourceRow(list, PlatformApi.displayName(track.source),
                getString(R.string.music_switch_source_current), true, null);

        final List<String> platforms = new ArrayList<>();
        for (String platform : browsePlatforms()) {
            if (TextUtils.equals(platform, track.source)) continue;
            // 没装对应 LX 源的平台，搜到了也解析不出地址
            if (lxEngine.findSource(platform) == null) continue;
            platforms.add(platform);
        }
        if (platforms.isEmpty()) {
            loading.setText(R.string.music_switch_source_empty);
            return;
        }
        final String keyword = TextUtils.isEmpty(track.artist)
                ? track.title : track.title + " " + track.artist;
        final int[] pending = {platforms.size()};
        final int[] found = {0};
        for (final String platform : platforms) {
            PlatformApi.search(platform, keyword, 1, new PlatformApi.SongCallback() {
                @Override
                public void onResult(List<MusicTrack> songs) {
                    pending[0]--;
                    if (!dialog.isShowing()) return;
                    final MusicTrack hit = pickSameTrack(songs, track);
                    if (hit != null) {
                        found[0]++;
                        loading.setVisibility(View.GONE);
                        String desc = TextUtils.isEmpty(hit.artist) ? hit.title
                                : hit.title + " - " + hit.artist;
                        addSourceRow(list, PlatformApi.displayName(platform), desc, false,
                                new View.OnClickListener() {
                                    @Override
                                    public void onClick(View v) {
                                        dialog.dismiss();
                                        switchTrackSource(hit);
                                    }
                                });
                    }
                    if (pending[0] == 0 && found[0] == 0) {
                        loading.setText(R.string.music_switch_source_empty);
                    }
                }

                @Override
                public void onError(String message) {
                    pending[0]--;
                    if (!dialog.isShowing()) return;
                    if (pending[0] == 0 && found[0] == 0) {
                        loading.setText(R.string.music_switch_source_empty);
                    }
                }
            });
        }
    }

    /** 抽屉里的一行：复用音质选择的行布局（名称 + 说明 + 选中圈） */
    private void addSourceRow(LinearLayout list, String name, String desc, boolean current,
    View.OnClickListener click) {
        if (list == null) return;
        View row = getLayoutInflater().inflate(R.layout.item_music_quality_option, list, false);
        ((TextView) row.findViewById(R.id.tvQualityName)).setText(name);
        ((TextView) row.findViewById(R.id.tvQualityDesc)).setText(desc);
        ((ImageView) row.findViewById(R.id.ivQualityCheck)).setImageResource(
                current ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
        if (click != null) {
            row.setOnClickListener(click);
        } else {
            row.setClickable(false);
            row.setFocusable(false);
        }
        list.addView(row);
    }

    /**
     * 把当前这首换成另一个音源的同款曲目：队列里替换掉、保留播放进度，
     * 重新解析并沿用原来的播放/暂停状态。
     */
    private void switchTrackSource(final MusicTrack hit) {
        if (hit == null || currentIndex < 0 || currentIndex >= queue.size()) return;
        final int index = currentIndex;
        long pos = lyricController.lyricPosition();
        boolean playing = isPlaying();
        queue.set(index, hit);
        if (panelAdapter != null) panelAdapter.notifyItemChanged(index);
        pickedQuality = "";
        applyFallbackSource(hit);
        resumeSeekMs = pos;
        toast(getString(R.string.music_switch_source_switching,
                PlatformApi.displayName(hit.source)));
        resolveLxTrack(hit, playing);
    }

    /** 歌曲详情：歌名、歌手、专辑、音源、音质、ID */
    private void showDetailDialog() {
        final MusicTrack track = currentTrack();
        if (track == null) {
            toast(getString(R.string.music_idle_title));
            return;
        }
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_music_detail);
        ((TextView) dialog.findViewById(R.id.tvDetailName)).setText(track.title);
        ((TextView) dialog.findViewById(R.id.tvDetailArtist)).setText(track.artist);
        ((TextView) dialog.findViewById(R.id.tvDetailAlbum)).setText(track.album);
        ((TextView) dialog.findViewById(R.id.tvDetailSource)).setText(track.source);
        ((TextView) dialog.findViewById(R.id.tvDetailQuality)).setText(QUALITY_LABELS[qualityIndex]);
        ((TextView) dialog.findViewById(R.id.tvDetailId)).setText(track.id);
        dialog.findViewById(R.id.btnDetailClose).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(320), getResources().getDisplayMetrics().widthPixels - dp(40));
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = width;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(lp);
        }
        dialog.show();
    }

    /** 抽屉右上角的文件夹：从本地/收藏/最近里挑一首追加到当前队列（向上抽屉） */
    private void showAddSongsDialog() {
        final List<MusicTrack> candidates = new ArrayList<>();
        for (MusicTrack track : allTracks) {
            if (!containsTrack(candidates, track)) candidates.add(track);
        }
        for (MusicTrack track : collectionController.loadStored(PREF_FAV)) {
            if (!containsTrack(candidates, track)) candidates.add(track);
        }
        for (MusicTrack track : collectionController.loadStored(PREF_RECENT)) {
            if (!containsTrack(candidates, track)) candidates.add(track);
        }
        if (candidates.isEmpty()) {
            toast(getString(R.string.music_playlist_empty));
            return;
        }
        final Dialog dialog = showBottomSheet(R.layout.music_add_songs_sheet);
        Window window = dialog.getWindow();
        if (window != null) window.setWindowAnimations(R.style.BottomSheetDialogAnim);
        dialog.findViewById(R.id.addSongsScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnAddSongsClose).setOnClickListener(v -> dialog.dismiss());

        LinearLayout list = dialog.findViewById(R.id.addSongsList);
        if (list == null) return;
        list.removeAllViews();
        for (int i = 0; i < candidates.size(); i++) {
            final MusicTrack track = candidates.get(i);
            View row = getLayoutInflater().inflate(R.layout.item_music_add_song_row, list, false);
            ((TextView) row.findViewById(R.id.tvAddSongTitle)).setText(track.title);
            ((TextView) row.findViewById(R.id.tvAddSongArtist)).setText(track.artist);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.topMargin = dp(2);
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> {
                queue.add(track);
                panelAdapter.notifyDataSetChanged();
                toast(getString(R.string.music_panel_added));
                dialog.dismiss();
            });
            list.addView(row);
        }
    }

    static boolean containsTrack(List<MusicTrack> list, MusicTrack track) {
        if (list == null || track == null) return false;
        for (MusicTrack item : list) {
            if (sameTrack(item, track)) return true;
        }
        return false;
    }

    private void showPanel() {
        panelVisible = true;
        panelAdapter.notifyDataSetChanged();
        // 根铺满全屏暗底，panel 顶部圆角缺口透出压暗后的背景而非播放页亮色；关闭时清除
        playlistPanelRoot.setBackgroundColor(0x66000000);
        panelScrim.setVisibility(View.VISIBLE);
        panelContainer.setVisibility(View.VISIBLE);
        panelContainer.setTranslationY(dp(120));
        panelContainer.setAlpha(0f);
        panelContainer.animate().translationY(0f).alpha(1f).setDuration(220).start();
        scrollPanelToCurrent();
        playlistList.requestFocus();
    }

    /** 打开播放列表时把正在播放的那首滚到可视区（放在上三分之一处，上下都能看到邻居） */
    private void scrollPanelToCurrent() {
        final int target = currentIndex;
        if (target < 0 || target >= queue.size()) return;
        // 面板刚从 GONE 变 VISIBLE，等这一帧布局完成后再滚，否则高度还是 0
        playlistList.post(new Runnable() {
            @Override
            public void run() {
                if (!panelVisible) return;
                RecyclerView.LayoutManager lm = playlistList.getLayoutManager();
                if (!(lm instanceof LinearLayoutManager)) return;
                int h = playlistList.getHeight();
                ((LinearLayoutManager) lm).scrollToPositionWithOffset(target, h > 0 ? h / 3 : 0);
            }
        });
    }

    void hidePanel() {
        panelVisible = false;
        playlistPanelRoot.setBackgroundColor(Color.TRANSPARENT);
        panelScrim.setVisibility(View.GONE);
        panelContainer.setVisibility(View.GONE);
        panelContainer.setTranslationY(0f);
        panelContainer.setAlpha(1f);
        btnPlaylist.requestFocus();
    }

    // ------------------------------------------------------------------ 音源

    /** 加载用户导入的 LX 音源；内置演示源已移除 */
    void loadSources() {
        scripts.clear();
        scripts.addAll(LxSourceStore.load(this));

        tvEngineStatus.setText(R.string.audio_engine_loading);
        if (tvEngineDetail != null) tvEngineDetail.setText(R.string.audio_engine_loading);
        cancelEngineLoadTimeout();

        // 主题切换重建：复用上一个实例的引擎，不重新加载脚本（否则会重跑脚本、短暂无源）
        final RetainedState retained = retainedState;
        retainedState = null;
        final LxSourceEngine reused = retained == null ? null : retained.lxEngine;
        final boolean reuse = reused != null && !reused.isDestroyed()
                && (!retained.sourcesLoadFinished || reused.isReady());
        engineReusedOnRestore = reuse;
        sourcesLoadFinished = false;
        if (reuse) {
            if (lxEngine != null && lxEngine != reused) lxEngine.destroy();
            lxEngine = reused;
            renderSourceRows(reused.getSources());
            lxEngine.reattach(buildSourceListener());
            return;
        }
        if (reused != null && !reused.isDestroyed()) reused.destroy();
        if (lxEngine != null) lxEngine.destroy();
        lxEngine = new LxSourceEngine(this);
        renderSourceRows(null);
        List<LxSourceScript> enabled = new ArrayList<>();
        for (LxSourceScript script : scripts) {
            if (script.enabled) enabled.add(script);
        }
        lxEngine.load(enabled, buildSourceListener());
    }

    /** 音源加载回调：新建引擎与重建复用引擎共用 */
    private LxSourceEngine.Listener buildSourceListener() {
        return new LxSourceEngine.Listener() {
            @Override
            public void onReady(List<LxSourceEngine.SourceInfo> sources) {
                if (isFinishing()) return;
                sourcesLoadFinished = true;
                cancelEngineLoadTimeout();
                int count = sources == null ? 0 : sources.size();
                tvEngineStatus.setText(count == 0
                        ? R.string.music_no_source : R.string.audio_engine_ready);
                tvEngineDetail.setText(count == 0
                        ? getString(R.string.music_source_none)
                        : getString(R.string.music_source_loaded, count));
                if (count > 0) {
                    StringBuilder builder = new StringBuilder();
                    for (LxSourceEngine.SourceInfo source : sources) {
                        if (builder.length() > 0) builder.append(" · ");
                        builder.append(source.id);
                    }
                    tvEngineDetail.setText(builder.toString()
                            + "\n" + getString(R.string.audio_setting_engine_hint));
                }
                renderSourceRows(sources);
                // 音源加载完才知道哪些平台可用，乐库这时候才能建；
                // 主题切换重建且引擎复用时 initHome 已用保留数据渲染过，跳过避免把歌单卡 inflate 两遍
                if (!engineReusedOnRestore || !homeLoaded || libraryGroups.isEmpty()) {
                    homeController.refreshPlatformSections();
                }
                // 复用引擎跳过整页重建时，initHome 在无源阶段画上的「还没检测到可用音源」会残留；
                // 无论是否重建，都按当前音源状态独立刷新一次这条提示
                homeController.updateLibrarySourceHint();
                if (pendingLxIndex >= 0) {
                    int index = pendingLxIndex;
                    boolean auto = pendingLxAutoPlay;
                    pendingLxIndex = -1;
                    if (index != currentIndex) return;
                    if (count == 0) {
                        // 加载完成但没有音源：提示并倒计时切歌，不再回到 resolveLxTrack 死等
                        handleResolveFailed(currentTrack(), index, getString(R.string.music_no_source));
                    } else {
                        playAt(index, auto);
                    }
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing()) return;
                sourcesLoadFinished = true;
                cancelEngineLoadTimeout();
                final int pending = pendingLxIndex;
                pendingLxIndex = -1;
                tvEngineStatus.setText(R.string.audio_engine_failed);
                tvEngineDetail.setText(TextUtils.isEmpty(message)
                        ? getString(R.string.audio_engine_failed) : message);
                renderSourceRows(null);
                homeController.updateLibrarySourceHint();
                if (pending >= 0 && pending == currentIndex) {
                    handleResolveFailed(currentTrack(), pending, getString(R.string.music_no_source));
                }
            }
        };
    }

    private int remoteRedownloadGeneration;

    /**
     * 备份恢复后重新下载远程音源：按脚本元信息里的 origin URL 拉取最新正文，覆盖原 fileName 文件。
     * 调用前 loadSources() 已先用备份内嵌正文/本地文件加载过一遍；重下失败或超时的脚本仍沿用该本地副本，
     * 避免网络不通时把可用音源刷成无源。
     */
    void redownloadRemoteSources() {
        List<LxSourceScript> targets = new ArrayList<>();
        for (LxSourceScript script : LxSourceStore.load(this)) {
            if (script == null || !script.remote || TextUtils.isEmpty(script.origin)) continue;
            String url = script.origin.trim();
            String lower = url.toLowerCase(Locale.ROOT);
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) continue;
            if (TextUtils.isEmpty(script.fileName)) continue;
            targets.add(script);
        }
        if (targets.isEmpty()) return;
        toast(getString(R.string.music_source_redownloading));
        final int generation = ++remoteRedownloadGeneration;
        final AtomicInteger remaining = new AtomicInteger(targets.size());
        final AtomicInteger okCount = new AtomicInteger(0);
        final int total = targets.size();
        for (final LxSourceScript script : targets) {
            Request request;
            try {
                request = new Request.Builder().url(script.origin.trim()).build();
            } catch (Throwable th) {
                if (remaining.decrementAndGet() == 0) {
                    finishRemoteSourceRedownload(generation, okCount.get(), total);
                }
                continue;
            }
            httpClient.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    if (remaining.decrementAndGet() == 0) {
                        finishRemoteSourceRedownload(generation, okCount.get(), total);
                    }
                }

                @Override
                public void onResponse(Call call, Response response) {
                    boolean written = false;
                    try (Response closeable = response) {
                        if (closeable.isSuccessful() && closeable.body() != null) {
                            String text = closeable.body().string();
                            if (!TextUtils.isEmpty(text)) {
                                // 非 LX 正文会在 writeScriptText 内抛异常，不会覆盖本地文件
                                LxSourceStore.writeScriptText(AudioPlayerActivity.this,
                                        script.fileName, text);
                                written = true;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    if (written) okCount.incrementAndGet();
                    if (remaining.decrementAndGet() == 0) {
                        finishRemoteSourceRedownload(generation, okCount.get(), total);
                    }
                }
            });
        }
    }

    private void finishRemoteSourceRedownload(final int generation, final int ok, final int total) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed() || generation != remoteRedownloadGeneration) return;
                loadSources();
                toast(getString(R.string.music_source_redownload_done, ok, total));
            }
        });
    }

    /** 音源列表：每条脚本一行，显示名称、版本、来源，可启停、复制远程链接、删除 */
    private void renderSourceRows(List<LxSourceEngine.SourceInfo> loaded) {
        if (sourceListContainer == null) return;
        sourceListContainer.removeAllViews();
        for (final LxSourceScript script : scripts) {
            View row = getLayoutInflater().inflate(R.layout.item_source_row, sourceListContainer, false);
            TextView name = row.findViewById(R.id.tvSourceName);
            TextView meta = row.findViewById(R.id.tvSourceMeta);
            View delete = row.findViewById(R.id.btnSourceDelete);
            View copy = row.findViewById(R.id.btnSourceCopy);
            SwitchCompat enabledSwitch = row.findViewById(R.id.swSourceEnabled);

            name.setText(script.displayName());
            name.setAlpha(script.enabled ? 1f : 0.45f);
            StringBuilder info = new StringBuilder();
            info.append(script.remote ? getString(R.string.music_source_remote_tag)
                    : getString(R.string.music_source_local_tag));
            if (!TextUtils.isEmpty(script.version)) info.append(" · v").append(script.version);
            if (!TextUtils.isEmpty(script.author)) info.append(" · ").append(script.author);
            if (!script.enabled) info.append(" · ").append(getString(R.string.music_source_disabled_tag));
            String error = lxEngine == null ? null : lxEngine.getScriptErrors().get(script.id);
            if (!TextUtils.isEmpty(error)) info.append(" · 加载失败");
            meta.setText(info.toString());
            meta.setAlpha(script.enabled ? 1f : 0.45f);
            if (!TextUtils.isEmpty(error)) {
                meta.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_danger));
            }

            // 同一 id 在多行复用：禁止保存/恢复 View 状态，否则 Activity 重建（切日/夜）时
            // 恢复的 checked 会触发下面的监听器，把 enabled=false 写回 LxSourceStore
            enabledSwitch.setSaveEnabled(false);
            enabledSwitch.setOnCheckedChangeListener(null);
            enabledSwitch.setChecked(script.enabled);
            enabledSwitch.setContentDescription(getString(R.string.music_source_toggle));
            enabledSwitch.setOnCheckedChangeListener((button, checked) -> {
                if (script.enabled == checked) return;
                script.enabled = checked;
                List<LxSourceScript> saved = LxSourceStore.load(AudioPlayerActivity.this);
                for (LxSourceScript item : saved) {
                    if (script.id.equals(item.id)) item.enabled = checked;
                }
                LxSourceStore.save(AudioPlayerActivity.this, saved);
                toast(getString(checked ? R.string.music_source_enabled
                        : R.string.music_source_disabled));
                loadSources();
            });

            copy.setVisibility(script.remote && !TextUtils.isEmpty(script.origin)
                    ? View.VISIBLE : View.GONE);
            copy.setOnClickListener(v -> copySourceLink(script));

            delete.setVisibility(View.VISIBLE);
            delete.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    List<LxSourceScript> saved = LxSourceStore.load(AudioPlayerActivity.this);
                    for (int i = 0; i < saved.size(); i++) {
                        if (script.id.equals(saved.get(i).id)) {
                            saved.remove(i);
                            break;
                        }
                    }
                    LxSourceStore.save(AudioPlayerActivity.this, saved);
                    LxSourceStore.delete(AudioPlayerActivity.this, script);
                    toast(getString(R.string.music_source_removed));
                    loadSources();
                }
            });
            sourceListContainer.addView(row);
        }
    }

    /** 复制远程音源的原始地址，方便分享或在别处重新导入 */
    private void copySourceLink(LxSourceScript script) {
        if (script == null || !script.remote || TextUtils.isEmpty(script.origin)
                || !script.origin.toLowerCase(Locale.ROOT).startsWith("http")) {
            toast(getString(R.string.music_source_no_remote_link));
            return;
        }
        try {
            ClipboardManager manager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (manager == null) throw new IllegalStateException("剪贴板不可用");
            manager.setPrimaryClip(ClipData.newPlainText("music_source_url", script.origin));
            toast(getString(R.string.music_source_link_copied));
        } catch (Throwable th) {
            toast(getString(R.string.music_source_no_remote_link));
        }
    }

    /** 远程导入：下载脚本正文后落盘 */
    void downloadSource(final String url) {
        toast(getString(R.string.music_source_downloading));
        Request request = new Request.Builder().url(url).build();
        httpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                final String message = e == null || e.getMessage() == null ? "网络错误" : e.getMessage();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        toast(getString(R.string.music_source_import_failed, message));
                    }
                });
            }

            @Override
            public void onResponse(Call call, Response response) {
                String text = null;
                String error = null;
                try (Response closeable = response) {
                    if (!closeable.isSuccessful() || closeable.body() == null) {
                        error = "HTTP " + closeable.code();
                    } else {
                        text = closeable.body().string();
                    }
                } catch (Throwable th) {
                    error = th.getMessage();
                }
                final String body = text;
                final String failure = error;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (failure != null) {
                            toast(getString(R.string.music_source_import_failed, failure));
                        } else {
                            importSource(body, url, true);
                        }
                    }
                });
            }
        });
    }

    /** 本地导入：优先系统文档选择器，失败再退回 GET_CONTENT */
    void pickLocalSource() {
        toast(getString(R.string.music_source_local_pick_hint));
        Intent document = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        document.addCategory(Intent.CATEGORY_OPENABLE);
        document.setType("*/*");
        document.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if (launchSourcePicker(document)) return;

        Intent content = new Intent(Intent.ACTION_GET_CONTENT);
        content.addCategory(Intent.CATEGORY_OPENABLE);
        content.setType("*/*");
        content.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (launchSourcePicker(content)) return;
        toast(getString(R.string.music_source_local_pick_failed));
    }

    private boolean launchSourcePicker(Intent intent) {
        try {
            startActivityForResult(intent, REQUEST_PICK_SOURCE);
            return true;
        } catch (Throwable th) {
            return false;
        }
    }

    private void importLocalSource(Uri uri) {
        String text;
        try {
            InputStream input = getContentResolver().openInputStream(uri);
            if (input == null) throw new IllegalStateException("无法读取该文件");
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int length;
            while ((length = input.read(buffer)) != -1) output.write(buffer, 0, length);
            input.close();
            text = new String(output.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable th) {
            toast(getString(R.string.music_source_import_failed, th.getMessage()));
            return;
        }
        importSource(text, uri.toString(), false);
    }

    private void importSource(String text, String origin, boolean remote) {
        List<LxSourceScript> saved = LxSourceStore.load(this);
        if (LxSourceStore.exists(saved, origin)) {
            toast("这个音源已经导入过了");
            return;
        }
        try {
            LxSourceScript script = LxSourceStore.importText(this, text, origin, remote);
            saved.add(script);
            LxSourceStore.save(this, saved);
            toast(getString(R.string.music_source_imported, script.displayName()));
            loadSources();
        } catch (Throwable th) {
            toast(getString(R.string.music_source_import_failed, th.getMessage()));
        }
    }

    /** 手动解析：把用户填的歌曲信息拼成一条曲目直接解析播放 */
    void playManual(String source, String id, String name, String singer) {
        if (lxEngine == null || !lxEngine.isReady()) {
            toast(getString(R.string.audio_engine_failed));
            return;
        }
        if (lxEngine.findSource(source) == null) {
            toast("当前音源不支持「" + source + "」");
            return;
        }
        MusicTrack track = MusicTrack.manual(id,
                TextUtils.isEmpty(name) ? id : name,
                TextUtils.isEmpty(singer) ? getString(R.string.audio_unknown_artist) : singer,
                source);
        List<MusicTrack> single = new ArrayList<>();
        single.add(track);
        playFrom(single, 0, true);
        showPage(PAGE_NOW_PLAYING, true);
    }

    // ------------------------------------------------------------------ 工具

    long safeDuration() {
        if (player == null) return 0;
        long duration = player.getDuration();
        return duration == C.TIME_UNSET || duration < 0 ? 0 : duration;
    }

    MusicTrack currentTrack() {
        return currentIndex >= 0 && currentIndex < queue.size() ? queue.get(currentIndex) : null;
    }

    // ------------------------------------------------------------------ 通知栏 / 锁屏 / 桌面歌词

    /** 换一句词：桌面歌词窗口和通知栏（锁屏、蓝牙）都跟着刷 */
    void setCurrentLyricLine(String text) {
        setCurrentLyricLine(text, -1);
    }

    /** 同时把当前句和后面几句推给桌面歌词，行数由桌面歌词配置决定 */
    void setCurrentLyricLine(String text, int index) {
        currentLyricLine = text == null ? "" : text;
        if (desktopLyric != null && desktopLyric.isShowing()) {
            List<String> next = new ArrayList<>();
            next.add(currentLyricLine);
            int max = desktopLyric.maxLines();
            if (index >= 0) {
                for (int i = index + 1; i < lyricData.size() && next.size() < max; i++) {
                    next.add(lyricData.get(i).text);
                }
            }
            desktopLyric.setLines(next);
        }
        pushNotification(false);
    }

    /**
     * 推一次通知栏状态。
     *
     * @param force true 表示这次必须发（切歌 / 播放状态变了 / 设置改了）；
     *              false 走 1 秒节流，避免每 500ms 重建一次通知
     */
    void pushNotification(boolean force) {
        MusicTrack track = currentTrack();
        if (track == null || player == null) return;
        boolean withLyric = getSetting("lock_lyric", true);
        long now = System.currentTimeMillis();
        String key = track.title + "|" + track.artist + "|" + (isPlaying() ? 1 : 0)
                + "|" + (withLyric ? currentLyricLine : "");
        if (!force && now - lastNotifyAt < NOTIFY_INTERVAL_MS && key.equals(lastNotifyKey)) return;
        lastNotifyAt = now;
        lastNotifyKey = key;
        try {
            MusicNotificationService.update(this, track.title, track.artist, track.cover,
                    withLyric ? currentLyricLine : "",
                    progressPendingReset ? 0 : player.getCurrentPosition(),
                    progressPendingReset ? 0 : safeDuration(), isPlaying());
        } catch (Throwable ignored) {
        }
    }

    /** 服务把耳机线控 / 蓝牙按键转到这里，全部在主线程执行 */
    private final MusicNotificationService.Bridge remoteBridge = new MusicNotificationService.Bridge() {
        @Override
        public void onRemotePlay() {
            if (player == null) return;
            // 设置里关掉「耳机线控控制启动播放」后，暂停状态下按播放键不响应
            if (!headsetControl && !player.isPlaying() && !player.getPlayWhenReady()) return;
            if (player.getPlaybackState() == Player.STATE_IDLE || player.getMediaItemCount() == 0) {
                if (currentIndex >= 0) playAt(currentIndex, true);
                return;
            }
            if (!player.isPlaying()) resumeWithFade();
        }

        @Override
        public void onRemotePause() {
            pauseWithFade();
        }

        @Override
        public void onRemoteNext() {
            playNext(true);
        }

        @Override
        public void onRemotePrevious() {
            playPrevious(true);
        }

        @Override
        public void onRemoteStop() {
            if (player != null && player.isPlaying()) pauseWithFade();
            collectionController.saveLastPlay();
        }

        @Override
        public void onRemoteSeek(long position) {
            if (player != null) player.seekTo(Math.max(0, position));
        }
    };

    /** 拔耳机 / 断开蓝牙：按系统惯例直接暂停 */
    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) {
                return;
            }
            pauseWithFade();
        }
    };
    private boolean noisyRegistered;

    private void registerNoisyReceiver() {
        if (noisyRegistered) return;
        try {
            IntentFilter noisyFilter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            // targetSdk 33+ 动态注册广播必须显式声明导出标志，否则抛 SecurityException
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(noisyReceiver, noisyFilter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(noisyReceiver, noisyFilter);
            }
            noisyRegistered = true;
        } catch (Throwable ignored) {
        }
    }

    private void unregisterNoisyReceiver() {
        if (!noisyRegistered) return;
        try {
            unregisterReceiver(noisyReceiver);
        } catch (Throwable ignored) {
        }
        noisyRegistered = false;
    }

    /** 数据重建后只恢复本行的横向进度，三行互不干扰 */
    void restoreRowScroll(HorizontalScrollView scroll, int x) {
        if (scroll == null) return;
        scroll.post(() -> {
            View child = scroll.getChildAt(0);
            int max = child == null ? 0 : Math.max(0, child.getWidth() - scroll.getWidth());
            scroll.scrollTo(Math.min(Math.max(x, 0), max), 0);
        });
    }

    int dp(float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics()));
    }

    private final Runnable progressRunnable = new Runnable() {
        @Override
        public void run() {
            if (player != null) {
                long position = Math.max(0, player.getCurrentPosition());
                long duration = safeDuration();
                if (progressPendingReset) {
                    // 切歌后还没 prepare：进度条保持 0，别把上一首的位置读出来
                    position = 0;
                    duration = 0;
                }
                if (!userSeeking && !progressPendingReset) {
                    int progress = duration > 0 ? (int) (position * 1000 / duration) : 0;
                    seekBar.setProgress(progress);
                    if (lyricSeekBar != null) lyricSeekBar.setProgress(progress);
                }
                tvPosition.setText(formatTime(position));
                tvDuration.setText(formatTime(duration));
                // 胶囊外圈就是进度：没有时长时保持 0，不要显示成满圈
                miniPlayer.setProgress(duration > 0 ? (float) position / duration : 0f);
                lyricController.updateLyricHighlight(position);
                // 播放时长按真实播放状态累计：暂停期间不计时
                long nowTick = SystemClock.elapsedRealtime();
                if (player.isPlaying()) {
                    if (lastPlayTickAt > 0) {
                        playAccumMs += Math.min(nowTick - lastPlayTickAt, 1500);
                    }
                }
                lastPlayTickAt = nowTick;
                // 快结束了：按剩余时长线性压到静音，收得自然一点
                long remaining = duration - position;
                if (endFadeStarted && remaining > END_FADE_WINDOW_MS + 800) {
                    // 往回拖了：把音量放回去，别静着放完整首
                    endFadeStarted = false;
                    resetVolume();
                }
                if (!endFadeStarted && player.isPlaying() && duration > 0
                        && remaining > 200 && remaining <= END_FADE_WINDOW_MS) {
                    endFadeStarted = true;
                    startEndFade(remaining);
                }
                // 定时关闭：没勾「播完整首」时到点立即暂停
                if (sleepTimerEnd > 0 && !sleepTimerFinishCurrent
                        && System.currentTimeMillis() >= sleepTimerEnd) {
                    settingsController.stopForSleepTimer();
                }
                // 通知栏的进度条也要走，1 秒一次就够
                pushNotification(false);
                if (++saveTick % 20 == 0) collectionController.savePosition();
            }
            progressHandler.postDelayed(this, 500);
        }
    };

    static String formatTime(long millis) {
        long totalSeconds = Math.max(0, millis) / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return String.format(Locale.CHINA, "%02d:%02d", minutes, seconds);
    }

    void toast(String message) {
        if (isFinishing() || TextUtils.isEmpty(message)) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            GlassTip.show(this, message);
        } else {
            runOnUiThread(() -> GlassTip.show(this, message));
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        // 同一实例回到前台：清掉 onPause 暂存的保留状态，避免之后配置变更误用旧快照
        if (retainedViewModel != null) retainedViewModel.state = null;
        // 回到音乐模块：除了桌面歌词设置页，其他页面都不显示桌面歌词
        appInForeground = true;
        settingsController.applyDesktopLyricSetting(false);
        // 通知栏 / 耳机线控的按键从这里回到本页
        MusicNotificationService.attach(remoteBridge);
        registerNoisyReceiver();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // 离开音乐模块（回到桌面或别的应用）：桌面歌词这时候才浮出来
        appInForeground = false;
        if (!isChangingConfigurations() && !isFinishing()) {
            settingsController.applyDesktopLyricSetting(false);
        } else if (desktopLyric != null) {
            desktopLyric.hide();
        }
        if (isChangingConfigurations() || player == null) return;
        // 「通知栏控制播放」开着：退到后台继续放，用通知栏 / 锁屏控制
        if (backgroundPlay) {
            pushNotification(true);
            return;
        }
        if (player.isPlaying()) pauseWithFade();
    }

    @Override
    protected void onPause() {
        collectionController.saveLastPlay();
        saveRetainedState();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        progressHandler.removeCallbacksAndMessages(null);
        cancelAutoSkip();
        lyricController.cancelLyricTimeout();
        cancelVolumeAnimator();
        // 退出模块前把正在听的这首结算掉，否则这一次播放会丢（主题切换重建不算退出，跳过写盘）
        if (!isChangingConfigurations()) settingsController.flushPlayRecord();
        MusicNotificationService.detach(remoteBridge);
        // 配置变更重建时保留通知，避免通知栏通知闪一下消失再出现
        if (!isChangingConfigurations()) MusicNotificationService.dismiss(this);
        if (desktopLyric != null) {
            desktopLyric.hide();
            desktopLyric = null;
        }
        unregisterNoisyReceiver();
        effectController.unregisterAudioDeviceCallback();
        qrTransferController.release();
        // 退出前把当前输出路径上的音效配置落盘
        effectController.saveActiveRouteState();
        if (isChangingConfigurations() && player != null && retainedViewModel != null) {
            // 主题切换重建：摘掉旧实例回调（防泄漏与重复触发），把播放器本体移交新实例继续播
            player.removeListener(playerListener);
            player.removeAnalyticsListener(playerAnalyticsListener);
            retainedViewModel.player = player;
            player = null;
        } else {
            if (audioCompat != null) audioCompat.onPlayerReleased();
            if (player != null) {
                player.removeListener(playerListener);
                player.removeAnalyticsListener(playerAnalyticsListener);
                player.release();
                player = null;
            }
        }
        if (lxEngine != null) {
            if (isChangingConfigurations()) {
                // 主题切换重建：引擎交给新实例复用，只摘掉旧监听，不销毁/不重载脚本
                lxEngine.detachListener();
            } else {
                lxEngine.destroy();
            }
            lxEngine = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_EFFECT_EXPORT) {
            if (resultCode == RESULT_OK && data != null) effectController.handleExportResult(data.getData());
            return;
        }
        if (requestCode == REQUEST_EFFECT_IMPORT) {
            if (resultCode == RESULT_OK && data != null) effectController.handleImportResult(data.getData());
            return;
        }
        if (requestCode == REQUEST_MUSIC_BACKUP_EXPORT) {
            if (resultCode == RESULT_OK && data != null) effectController.handleMusicBackupExportResult(data.getData());
            else pendingMusicBackupJson = null;
            return;
        }
        if (requestCode == REQUEST_MUSIC_BACKUP_IMPORT) {
            if (resultCode == RESULT_OK && data != null) effectController.handleMusicBackupImportResult(data.getData());
            return;
        }
        if (requestCode == REQUEST_QR_IMAGE_IMPORT) {
            if (resultCode == RESULT_OK && data != null) qrTransferController.handleImagePickResult(data);
            return;
        }
        if (requestCode == REQUEST_AIR_RECEIVE) {
            if (resultCode == RESULT_OK && data != null) qrTransferController.handleAirReceiveResult(data);
            return;
        }
        if (requestCode == REQUEST_COVER_PICK) {
            if (resultCode == RESULT_OK && data != null) qrTransferController.handleCoverPickResult(data);
            return;
        }
        if (requestCode == REQUEST_PICK_SOURCE) {
            if (resultCode != RESULT_OK || data == null) return;
            Uri uri = data.getData();
            if (uri == null && data.getClipData() != null
                    && data.getClipData().getItemCount() > 0) {
                uri = data.getClipData().getItemAt(0).getUri();
            }
            if (uri == null) {
                toast(getString(R.string.music_source_local_no_uri));
                return;
            }
            try {
                getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {
            }
            importLocalSource(uri);
            return;
        }
        if (requestCode == REQUEST_PICK_PLAYLIST_COVER) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                String path = collectionController.saveAlbumCoverToLocal(data.getData(), currentPlaylistId);
                if (!TextUtils.isEmpty(path)) collectionController.setCustomPlaylistCover(path);
                else toast(getString(R.string.music_playlist_cover_failed));
            }
            return;
        }
        if (requestCode == REQUEST_OVERLAY) {
            // 从权限页回来：没给权限就把开关拨回去，别留个假「已开启」
            if (!DesktopLyricWindow.canDrawOverlay(this)) {
                saveSetting("desktop_lyric", false);
                toast(getString(R.string.music_dl_permission_failed));
            }
            settingsController.applyDesktopLyricSetting(false);
            settingsController.refreshDesktopLyricLabels();
            settingsController.refreshSettingsLabels();
        }
    }

    }
