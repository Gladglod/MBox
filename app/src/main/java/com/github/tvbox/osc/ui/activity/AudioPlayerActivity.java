package com.github.tvbox.osc.ui.activity;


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
 * 音乐模块（测试版）。
 *
 * <p>三层结构叠在同一个 Activity 里：</p>
 * <ul>
 *   <li>首页：返回 + Music + 分类 + 搜索，中间是歌单卡片，底部是
 *       小房子 / 胶囊迷你播放器 / 笑脸设置；</li>
 *   <li>正在播放：从胶囊点开，封面、歌词、进度、上一首下一首；</li>
 *   <li>我：播放 / 歌词 / 音源三块配置。</li>
 * </ul>
 *
 * <p>不做成三个 Activity 是因为 ExoPlayer 实例只应该有一份：
 * 切页时播放不能断，胶囊上的进度也要一直跟着走。</p>
 */
public class AudioPlayerActivity extends BaseActivity {
    private static final int PAGE_HOME = 0;
    private static final int PAGE_NOW_PLAYING = 1;
    private static final int PAGE_SETTINGS = 2;
    private static final int PAGE_MINE = 3;
    private static final int PAGE_LYRIC = 4;
    private static final int PAGE_FAVORITE = 5;
    private static final int PAGE_RECENT = 6;
    private static final int PAGE_LOCAL = 7;
    private static final int PAGE_ADD_FROM_RECENT = 8;
    private static final int PAGE_BATCH_SELECT = 9;
    private static final int PAGE_PLAYLIST_BATCH = 10;
    private static final int PAGE_SEARCH = 11;
    private static final int PAGE_CUSTOM_PLAYLIST = 12;
    private static final int PAGE_COLLECTION_DETAIL = 13;
    private static final int PAGE_PLAYLIST_LIST = 14;
    private static final int PAGE_PLAY_SETTINGS = 15;
    private static final int PAGE_DESKTOP_LYRIC = 16;
    private static final int PAGE_MUSIC_STATS = 17;
    private static final int PAGE_QUALITY = 18;
    private static final int PAGE_EFFECT = 19;
    private static final int PAGE_PLATFORM_BOARDS = 20;
    private static final int PAGE_BOARD_TRACKS = 21;
    /** 快速调节的频段映射：低音 31/62/125Hz，高音 4k/8k/16k，人声 500/1k/2k */
    private static final int[] QUICK_BASS_BANDS = {0, 1, 2};
    private static final int[] QUICK_TREBLE_BANDS = {7, 8, 9};
    private static final int[] QUICK_VOCAL_BANDS = {4, 5, 6};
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
    private static final long LYRIC_TIMEOUT_MS = 20_000L;
    /** 确认没歌词的曲目，1 分钟内不再重复打一圈接口 */
    private static final long LYRIC_NEGATIVE_CACHE_MS = 60_000L;
    /** 暂停前淡出的时长；结尾淡出按剩余时长走，最多这么久 */
    private static final long FADE_OUT_MS = 240;
    /** 播放时淡入的时长 */
    private static final long FADE_IN_MS = 320;
    /** 距离结尾还有这么久就开始往下压音量 */
    private static final long END_FADE_WINDOW_MS = 1600;
    /** 通知栏进度刷新间隔，太快会一直重建通知 */
    private static final long NOTIFY_INTERVAL_MS = 1000;
    /** 全部歌单页搜索框展开后的宽度 */
    private static final int SEARCH_SCOPE_GLOBAL = 0;
    private static final int SEARCH_SCOPE_FAVORITE = 1;
    private static final int SEARCH_SCOPE_PLAYLIST = 2;
    private static final int SEARCH_SCOPE_COLLECTION = 3;
    private static final int COLLECTION_CURATED = 0;
    private static final int COLLECTION_PLAYLIST = 1;
    private static final String PREF_FAV_SORT = "music_fav_sort";
    private static final String PREF_FAV = "music_favorites";
    private static final String PREF_RECENT = "music_recent";
    private static final String PREF_COLLECT_PLAYLISTS = "music_collect_playlists";
    private static final String PREF_RECENT_PLAYLISTS = "music_recent_playlists";
    private static final String PREF_CUSTOM_PLAYLISTS = "music_custom_playlists";
    private static final String PREF_LAST_PLAY = "music_last_play";
    private static final String PREF_LYRIC_CONFIG = "music_lyric_config";
    /** 设置页各项开关 */
    private static final String PREF_SETTINGS = "music_settings";
    private static final String PREF_SEARCH_HISTORY = "music_search_history";
    private static final String PREF_PL_SORT = "music_playlist_sort";
    private static final String PREF_COL_SORT = "music_collection_sort";
    private static final String KEY_TRACKS = "tracks";
    private static final int REQUEST_PICK_SOURCE = 0x51;
    private static final int REQUEST_OVERLAY = 0x52;
    private static final int REQUEST_EFFECT_EXPORT = 0x61;
    private static final int REQUEST_EFFECT_IMPORT = 0x62;
    private static final int REQUEST_PICK_PLAYLIST_COVER = 0x63;
    private static final int REQUEST_MUSIC_BACKUP_EXPORT = 0x64;
    private static final int REQUEST_MUSIC_BACKUP_IMPORT = 0x65;

    private static final String[] QUALITIES = {"128k", "320k", "flac", "flac24bit"};
    private static final String[] QUALITY_LABELS = {"128k", "320k", "FLAC", "FLAC 24bit"};
    private static final int[] QUALITY_NAMES = {
            R.string.audio_quality_128, R.string.audio_quality_320,
            R.string.audio_quality_flac, R.string.audio_quality_flac24
    };
    private static final int[] QUALITY_SIZES = {
            R.string.music_quality_size_128, R.string.music_quality_size_320,
            R.string.music_quality_size_flac, R.string.music_quality_size_flac24
    };
    private static final int[] TIMER_MINUTES = {0, 15, 30, 45, 60, 90, 120};
    private static final int MODE_SEQUENCE = 0;
    private static final int MODE_SINGLE = 1;

    /** 音频处理模式：自动让位 / 始终软件 / 始终系统 */
    private static final int SYSTEM_EFFECT_AUTO = 0;
    private static final int SYSTEM_EFFECT_SOFTWARE = 1;
    private static final int SYSTEM_EFFECT_SYSTEM = 2;
    private static final String KEY_SYSTEM_EFFECT_MODE = "system_effect_mode";

    private static final int[] CARD_COLORS = {
            0xFF3D6FB4, 0xFF2E8B72, 0xFF8A5AA8,
            0xFFB9722F, 0xFF4A6572, 0xFF9C4A5E
    };

    private ExoPlayer player;
    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private final List<MusicTrack> allTracks = new ArrayList<>();
    private final List<MusicTrack> queue = new ArrayList<>();
    /** 首页「偶遇心动单曲」那一段，刷新键换的就是它 */
    private final List<MusicTrack> singleTracks = new ArrayList<>();
    /** 五个平台随机汇总的歌曲池，首页三块内容都从这里取 */
    private final List<MusicTrack> homeFeed = new ArrayList<>();
    private final List<List<MusicTrack>> recommendGroups = new ArrayList<>();
    private final List<List<MusicTrack>> singleGroups = new ArrayList<>();
    private final List<MusicPlaylist> discoveredPlaylists = new ArrayList<>();
    private boolean homeLoaded;
    private int homeLoadToken;
    private final List<MusicLibrary.Group> libraryGroups = new ArrayList<>();

    private MusicPlaylistAdapter panelAdapter;
    private LxSourceEngine lxEngine;
    private final List<LxSourceScript> scripts = new ArrayList<>();
    private final OkHttpClient httpClient = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build();

    // 首页
    private View musicHome;
    private View bottomBar;
    private TextView tvTabMusic;
    private TextView tvTabLibrary;
    private EditText etSearch;
    private ImageView btnClearSearch;
    private ScrollView homeScroll;
    private HorizontalScrollView recommendScroll;
    private HorizontalScrollView singleScroll;
    private HorizontalScrollView playlistScroll;
    private LinearLayout recommendContainer;
    private LinearLayout singleHeaderHost;
    private LinearLayout singleContainer;
    private LinearLayout playlistHeaderHost;
    private LinearLayout playlistContainer;
    /** 首页横向宝藏歌单：先只挂一半卡片做预加载，滑近末尾再按批追加，避免一次性 inflate 上百张卡 */
    private final List<MusicPlaylist> homePlaylistSource = new ArrayList<>();
    private int homePlaylistShownCount;
    private boolean homePlaylistMutating;
    private static final int HOME_PL_APPEND_BATCH = 24;
    private View libraryPage;
    private LinearLayout libraryContainer;
    private View platformBoardsPage;
    private LinearLayout platformBoardsContainer;
    private ScrollView platformBoardsScroll;
    private View boardTracksPage;
    private LinearLayout boardTracksContainer;
    private ScrollView boardTracksScroll;
    private int boardTracksReturnPage = PAGE_HOME;
    private int boardTracksToken;
    private final List<MusicTrack> boardTracksSongs = new ArrayList<>();
    private LinearLayout listPanel;
    private TextView tvListTitle;
    private ImageView btnListClose;
    private ScrollView listScroll;
    private LinearLayout listContainer;
    private ImageView btnMusicHome;
    private ImageView btnMusicTheme;
    private MusicMiniPlayerView miniPlayer;
    private MusicCoverView ivMiniCover;
    private TextView tvMiniTitle;
    private TextView tvMiniArtist;
    private ImageView btnMusicSettings;
    private MusicCoverView ivCoverArt;

    // 正在播放
    private View nowPlayingPage;
    private View playerRoot;
    /** 当前曲目这张卡：背景是不透明的环境色，滑走后露出底层相邻曲目背景 */
    private View playerCard;
    private TextView tvPlaySource;
    private View btnPlayerSearch;
    private TextView tvQualityChip;
    private TextView tvSourceChip;
    private View btnFav;
    private ImageView ivFavIcon;
    private TextView tvFullLyric;
    // 歌词页
    private View lyricPage;
    private View lyricRoot;
    private TextView tvLyricTitle;
    private TextView tvLyricArtist;
    private MusicCoverView ivLyricCover;
    private ScrollView lyricScroll;
    private LinearLayout lyricLines;
    private View lyricStage;
    private View lyricGuideLine;
    private View btnLyricCalibrate;
    private TextView tvLyricCalibrateHint;
    private SeekBar lyricSeekBar;
    private ImageView btnLyricPlay;
    private ImageView btnLyricNext;
    private View btnLyricClose;
    private ImageView btnLyricFavIcon;
    private View btnLyricSing;
    private View btnLyricConfig;
    private ImageView btnPlaylist;
    private ImageView btnComment;
    private ImageView btnQueue;
    private ImageView btnDetail;
    private View coverBlock;
    private View lyricBlock;
    private TextView tvLyric;
    private TextView tvSongTitle;
    private TextView tvSongArtist;
    private TextView tvEngineStatus;
    private SeekBar seekBar;
    private TextView tvPosition;
    private TextView tvDuration;
    private ImageView btnBackHome;
    private ImageView btnPlayPause;
    private ImageView btnOpenSettings;

    // 评论抽屉（播放页播放列表左边按钮打开）
    private Dialog commentDialog;
    private LinearLayout commentList;
    private ScrollView commentScroll;
    private TextView tvCommentSong;
    private TextView tvCommentSub;
    private TextView btnCommentHot;
    private TextView btnCommentNew;
    private View commentFooterView;
    private MusicTrack commentTrack;
    private String commentKey = "";
    private int commentToken;
    private boolean commentHot = true;
    private boolean commentAutoFallback = true;
    private int commentPage = 1;
    private boolean commentLoading;
    private boolean commentHasMore = true;

    // 设置
    private View settingsPage;
    private ImageView btnSettingsBack;
    private View rowQuality;
    private TextView tvSettingQuality;
    private TextView tvEngineDetail;
    private TextView btnReload;
    private TextView btnAddRemote;
    private TextView btnAddLocal;
    private TextView btnManualResolve;
    private LinearLayout sourceListContainer;
    private TextView tvCacheLimit;
    private TextView tvCacheCoverSize;
    private TextView tvCacheSongSize;
    private TextView tvCacheTotalSize;
    private int cacheCalcToken;

    // 设置页（分组卡片版）与播放设置子页
    private View playSettingsPage;
    private TextView tvSettingDesktopLyric;
    private TextView tvPlayWithOthers;
    private SwitchCompat swSettingLockLyric;
    private SwitchCompat swAutoPlay;
    private SwitchCompat swAutoSkipError;
    private SwitchCompat swHeadset;
    /** 设置页状态（与 SP 同步，避免每次都读盘） */
    private boolean lyricDesktopOn;
    private boolean playWithOthers;
    private boolean autoPlayOnStart = true;

    // 桌面歌词
    private View desktopLyricPage;
    private SwitchCompat swDlEnable;
    private SeekBar sbDlSize;
    private TextView tvDlSize;
    private SeekBar sbDlAlpha;
    private TextView tvDlAlpha;
    private SeekBar sbDlMaxLines;
    private TextView tvDlMaxLines;
    private LinearLayout dlHAlignRow;
    private LinearLayout dlVAlignRow;
    private View rowDlColor;
    private View viewDlColorSwatch;
    private boolean refreshingDesktopLyrics;
    /** 音乐模块是否在前台：桌面歌词只在前台之外（或桌面歌词设置页）显示 */
    private boolean appInForeground = true;
    private SwitchCompat swDlLock;
    private View rowDlReset;
    private SwitchCompat swDlBackground;
    private DesktopLyricWindow desktopLyric;
    /** 通知栏控制的后台播放：退出模块也继续放 */
    private boolean backgroundPlay;
    /** 耳机线控是否接管播放键 */
    private boolean headsetControl = true;

    // 听歌画像
    private View statsPage;
    private TextView btnStatsYear;
    private TextView btnStatsMonth;
    private TextView btnStatsWeek;
    private TextView tvStatsPeriod;
    private TextView tvStatsDuration;
    private TextView tvStatsRatio;
    private TextView tvStatsPlays;
    private TextView tvStatsSongs;
    private TextView tvStatsDays;
    private TextView tvStatsTrendHint;
    private TextView tvStatsHourHint;
    private TextView btnTopByCount;
    private TextView btnTopByDuration;
    private TextView tvStatsTag1;
    private TextView tvStatsTag2;
    private TextView tvStatsTag3;
    private LinearLayout topListContainer;
    private LinearLayout genreLegendContainer;
    private com.github.tvbox.osc.ui.widget.StatsTrendView trendView;
    private com.github.tvbox.osc.ui.widget.StatsHourBarView hourView;
    private com.github.tvbox.osc.ui.widget.StatsDonutView donutView;
    private int statsPeriod = MusicStats.PERIOD_YEAR;
    /** Top10 排序：true 按次数，false 按时长 */
    private boolean topSortByCount = true;
    private ValueAnimator numberAnimator;
    private MusicStats.Result lastStats;

    // 播放记录（画像统计的原始数据）
    private long playAccumMs;
    private long lastPlayTickAt;
    private MusicTrack playRecordTrack;
    private long playRecordStartMs;
    private String playRecordScene = "";

    // 音量淡入淡出
    private ValueAnimator volumeAnimator;
    /** 结尾淡出只做一次，切歌时复位 */
    private boolean endFadeStarted;
    /** 当前这句歌词（桌面歌词 / 通知栏都读它） */
    private String currentLyricLine = "";
    private long lastNotifyAt;
    private String lastNotifyKey = "";

    // 我的
    private View minePage;
    private TextView tvMineTitle;
    private View btnMineSettings;
    private View btnMineFav;
    private View btnMineRecent;
    private View btnMineLocal;
    private View btnMineImport;
    private View btnMinePlaylistBatch;
    private View btnMineAdd;
    private TextView tvMineSelfCount;
    private TextView tvMineListen;
    private TextView tvMineCollectCount;
    private MusicCoverView ivMineAvatar;
    // 「我的」页喜欢/最近/本地：每个入口 3 张正方形封面斜堆叠（Front/Mid/Back）
    private MusicCoverView[] mineFavStack;
    private MusicCoverView[] mineRecentStack;
    private MusicCoverView[] mineLocalStack;
    private TextView tvMineFavCount;
    private TextView tvMineRecentCount;
    private TextView tvMineLocalCount;
    private LinearLayout minePlaylistContainer;
    /** 0=自建歌单，1=收藏歌单 */
    private int minePlaylistTab;

    // 喜欢 / 最近 / 本地 三个独立页
    private View favoritePage;
    private MusicCoverView ivFavBigCover;
    private TextView tvFavCountLine;
    private LinearLayout favTrackList;

    private View recentPage;
    private TextView tvRecentPlayAll;
    private LinearLayout recentTrackList;
    private TextView tvRecentEmpty;
    private int recentTab;

    private View localPage;
    private TextView tvLocalPlayAll;
    private LinearLayout localTrackList;
    private TextView tvLocalEmpty;
    private int localTab;

    // 从最近播放添加
    private View addFromRecentPage;
    private EditText etAddRecentFilter;
    private LinearLayout addRecentTrackList;
    private TextView tvAddRecentEmpty;
    private final List<MusicTrack> addRecentSelected = new ArrayList<>();

    // 批量选择独立页
    private View batchPage;
    private LinearLayout batchTrackList;
    private TextView tvBatchTitle;
    private TextView tvBatchSelected;
    private TextView tvBatchEmpty;
    private final List<MusicTrack> batchSelected = new ArrayList<>();
    private List<MusicTrack> batchSource = new ArrayList<>();
    private int batchOrigin = PAGE_FAVORITE;
    private String batchPlaylistId = "";

    // 歌单批量选择独立页
    private View playlistBatchPage;
    private LinearLayout playlistBatchList;
    private TextView tvPlaylistBatchSelected;
    private TextView tvPlaylistBatchEmpty;
    private final List<CustomPlaylist> playlistBatchSelected = new ArrayList<>();

    // 独立搜索页
    private View searchPage;
    private EditText etPageSearch;
    private View searchHistoryBlock;
    private LinearLayout historyCollapsedPanel;
    private LinearLayout historyExpandedPanel;
    private View historyEditButton;
    private View historyClearButton;
    private View historyDoneButton;
    private View historyExpandButton;
    private View searchResultBlock;
    private HorizontalScrollView searchResultTabScroll;
    private LinearLayout searchResultTabs;
    private LinearLayout searchResultList;
    /** 全局搜索按来源分组，横排 tab 一次只显示一组 */
    private final List<SearchGroup> searchGroups = new ArrayList<>();
    private int searchGroupIndex;
    private String pageSearchKeyword = "";
    private final List<String> searchHistory = new ArrayList<>();
    private boolean historyExpanded;
    private boolean historyEditMode;
    private final Handler pageSearchHandler = new Handler(Looper.getMainLooper());
    private int pageSearchToken;
    private int searchScope = SEARCH_SCOPE_GLOBAL;
    private String searchPlaylistId = "";
    private int searchOriginPage = PAGE_HOME;

    // 自建歌单独立页
    private View playlistDetailPage;
    private MusicCoverView ivPltBigCover;
    private TextView tvPltCountLine;
    private TextView tvPltTitle;
    private LinearLayout pltTrackList;
    private String currentPlaylistId = "";
    private int playlistOriginPage = PAGE_MINE;
    private int addRecentOrigin = PAGE_FAVORITE;
    private String addRecentPlaylistId = "";

    // 类「喜欢」的收藏详情（首页推荐卡 / 平台歌单共用）
    private View collectionPage;
    private MusicCoverView ivColBigCover;
    private TextView tvColCountLine;
    private TextView tvColTitle;
    private TextView tvColSubtitle;
    private LinearLayout colTrackList;
    private ScrollView colScroll;
    private int collectionOrigin = COLLECTION_CURATED;
    private int collectionReturnPage = PAGE_HOME;
    private int collectionLoadToken;
    private boolean collectionLoading;
    private String collectionTitle = "";
    private String collectionSubtitle = "";
    private String collectionCover = "";
    private String collectionAuthor = "";
    private MusicPlaylist collectionPlaylist;
    private final List<MusicTrack> collectionTracks = new ArrayList<>();

    // 宝藏歌单页（首页第三行右侧箭头进入）：第一级平台列表，第二级平台歌单列表
    private static final String PREF_PL_PLATFORM_GRID = "music_pl_platform_grid";
    private static final String PREF_PL_SONG_GRID = "music_pl_song_grid";
    private static final int PL_PAGE_SIZE = 36;
    private View playlistListPage;
    /** 从哪个页面进的宝藏歌单页，返回时原路退回 */
    private int playlistListReturnPage = PAGE_HOME;
    private TextView tvPlPageCount;
    private LinearLayout plPageContainer;
    private View plPageScroll;
    private ImageView btnPlViewToggle;
    private TextView btnPlLoadMore;
    /** null = 平台选择页；非 null = 正在浏览歌单的平台 key */
    private String plSelectedPlatform;
    private int plPageLoadToken;
    private boolean plLoadingMore;
    private int plPageNum;
    private boolean plHasMore = true;
    private final List<MusicPlaylist> plPlatformPlaylists = new ArrayList<>();
    /** 会话内歌单缓存：来回切平台不用每次重拉第一页 */
    private final Map<String, List<MusicPlaylist>> plListCache = new LinkedHashMap<>();
    private final Map<String, Integer> plPageCache = new LinkedHashMap<>();
    private final Map<String, Boolean> plHasMoreCache = new LinkedHashMap<>();
    /** 本页搜索：放大镜 + 可展开的搜索框 */
    private LinearLayout plSearchBox;
    private EditText etPlSearch;
    private ImageView btnPlSearchClear;
    private ImageView btnPlSearch;
    private TextView btnPlSearchCancel;
    private TextView tvPlPageTitle;
    private boolean plSearchOpen;
    /** 当前列表渲染签名：相同则跳过，避免开/关搜索或清空词时重复全量重建 View */
    private String plLastRenderKey;
    private final Runnable showPlKeyboardRunnable = () -> {
        if (!plSearchOpen || isFinishing() || etPlSearch == null) return;
        etPlSearch.requestFocus();
        showKeyboard(etPlSearch);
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
    private SoundEffectEngine soundEffects;
    private View effectPage;
    /** 我的预设：自定义预设横滑卡片 */
    private LinearLayout effectCustomList;
    private View effectCustomSection;
    /** 乾坤音效 / 苍穹音效 / 天工音效 / 高级配置 四个标签的页面与内容容器 */
    private LinearLayout effectTabGalaxy;
    private LinearLayout effectTabViper;
    private LinearLayout effectTabAmbient;
    private LinearLayout effectTabConfig;
    private LinearLayout effectGalaxyList;
    private LinearLayout effectViperGrid;
    private LinearLayout effectAmbientList;
    private LinearLayout effectHeroDots;
    private com.github.tvbox.osc.ui.widget.EffectHeroView effectHeroView;
    private TextView tvEffectTabGalaxy;
    private TextView tvEffectTabViper;
    private TextView tvEffectTabAmbient;
    private TextView tvEffectTabConfig;
    private View indEffectTabGalaxy;
    private View indEffectTabViper;
    private View indEffectTabAmbient;
    private View indEffectTabConfig;
    private ScrollView effectScroll;
    private TextView tvHeroName;
    private TextView tvHeroDesc;
    private TextView btnHeroUse;
    private ImageView ivHeroIcon;
    private TextView tvEffectEnabledTitle;
    private TextView tvEffectEnabledSub;
    private ImageView ivEffectBottomIcon;
    private SwitchCompat swEffectEnabled;
    private boolean bindingEffectSwitch;
    /** 当前标签：0 乾坤音效 / 1 苍穹音效 / 2 天工音效 / 3 高级配置 */
    private int effectTab;
    /** 顶部轮播当前显示第几个 */
    private int heroIndex;
    /** 顶部轮播的预设 id（取自乾坤音效自己的风格预设，避免和苍穹音效重复） */
    private static final String[] EFFECT_HERO_PRESETS = {"pop", "electronic", "acoustic", "hiphop", "acg"};
    /** 抽屉里的那一份预设列表，抽屉关掉就置空，免得角标刷到已销毁的视图上 */
    private LinearLayout effectSheetPresetList;
    private LinearLayout effectModeList;
    private EffectEqView effectEqView;
    private TextView tvEffectHighPass;
    private TextView tvEffectTarget;
    private TextView tvEffectLimiter;
    private TextView tvEffectLoudnessGain;
    private TextView tvEffectRoute;
    private View effectStatusBar;
    private TextView tvEffectStatus;
    /** 音效页从哪进来的：设置页进来就退回设置页，抽屉进来就退回播放页 */
    private int effectReturnPage = PAGE_NOW_PLAYING;
    private SwitchCompat swEffectLoudness;
    private SwitchCompat swEffectDeviceMemory;
    private SwitchCompat swEffectFine;
    /** 系统音效兼容（P1）：状态块与开关 */
    private SystemAudioCompatManager audioCompat;
    private SwitchCompat swSystemCompat;
    private TextView tvCompatSummary;
    private TextView tvCompatStatus;
    private boolean bindingCompatSwitch;
    private View effectFinePanel;
    private TextView tvEffectFineBand;
    private SeekBar sbEffectFreq;
    private TextView tvEffectFreq;
    private SeekBar sbEffectQ;
    private TextView tvEffectQ;
    private SeekBar sbEffectBass;
    private TextView tvEffectBass;
    private TextView tvEffectCenter;
    private SeekBar sbEffectReverb;
    private TextView tvEffectReverb;
    private TextView tvEffectCrossfeed;
    private SeekBar sbEffectWidth;
    private TextView tvEffectWidth;
    /** 快速调节：低音 / 高音 / 人声，各自映射一段 EQ 频段 */
    private SeekBar sbEffectQuickBass;
    private SeekBar sbEffectQuickTreble;
    private SeekBar sbEffectQuickVocal;
    private TextView tvEffectQuickBass;
    private TextView tvEffectQuickTreble;
    private TextView tvEffectQuickVocal;
    private TextView tvEffectSettingsSummary;
    /** 参数 EQ 当前选中的频段 */
    private int effectFineBand;
    /** 当前音频内容的声道数与 mime，用来做交叉馈送智能旁通与提示 */
    private int audioContentChannels = 2;
    private String audioContentMime = "";
    /** 导出时暂存待写入的 JSON，SAF 回调里再落盘 */
    private String pendingExportJson;
    private String pendingMusicBackupJson;
    /** 当前输出路径：外放 / 有线 / 蓝牙 / USB */
    private int effectRoute = OutputRoute.SPEAKER;
    /** 当前选中的场景预设 id；参数以引擎里的实时值为准 */
    private String activePresetId = "flat";
    private int systemEffectMode = SYSTEM_EFFECT_AUTO;
    private AudioDeviceCallback audioDeviceCallback;

    private int currentPage = PAGE_HOME;
    private int currentIndex = -1;
    private int qualityIndex = 0;
    /**
     * 本次真正发给音源脚本的音质（{@link #pickQuality} 的结果，可能因源不支持而回退）。
     * 缓存键/响度键必须用它而不是偏好值，否则「偏好 flac、实际拿到 128k」会写错缓存。
     */
    private String pickedQuality = "";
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
    private TextView tvTimerValue;
    private long sleepTimerEnd;
    private boolean sleepTimerFinishCurrent;

    private int playMode = MODE_SEQUENCE;
    /** false = Music（首页），true = 乐库 */
    /** 歌词数据/配置 */
    private final List<Lyric.Line> lyricData = new ArrayList<>();
    private final List<TextView> lyricViews = new ArrayList<>();
    private String lyricCacheKey = "";
    private String lyricError = "";
    private int currentLyricIndex = -2;
    /** 当前行唱到第几个字；-1 表示这行还没开口 */
    private int lyricWordCursor = -1;
    /** 逐字高亮开关（设置面板里改） */
    private boolean lyricWordByWord = true;
    /** 平台是否真的给了逐字数据；false 时用的是按字数均分出来的时间 */
    private boolean lyricHasRealWords;
    /** 用户手动拖过歌词：暂停自动跟随 */
    private boolean lyricBrowsing;
    /** 歌词整体偏移（毫秒）：实际时间 = 原时间 + offset，负数表示歌词提前出现 */
    private long lyricOffsetMs;
    /** 左侧滑动校准：虚辅助线 / 按钮当前纵坐标（相对歌词区域顶部） */
    private int lyricGuideY;
    private int lyricCalibrateCandidate = -1;
    private int lyricCalibrateDownRawY;
    private int lyricCalibrateDownGuideY;
    private int lyricCalibrateScrollDir;
    /** 校准时的基准播放位置：拖动/松手那一刻的进度，应用时按它算差值 */
    private long lyricCalibrateAnchorPos;
    private boolean lyricCalibrating;
    private boolean lyricCalibrateDragging;
    private boolean lyricCalibrateMoved;
    private boolean lyricCalibrateLongPressFired;
    private static final long LYRIC_OFFSET_LIMIT_MS = 60000L;
    private static final String PREF_LYRIC_OFFSET = "music_lyric_offset";
    /** 用户手动指定的歌词来源：key 为 source:id，值为平台代号，没设就是自动匹配 */
    private static final String PREF_LYRIC_SOURCE = "music_lyric_source";
    private final Handler lyricResumeHandler = new Handler(Looper.getMainLooper());
    private final Handler lyricTickHandler = new Handler(Looper.getMainLooper());
    private final Handler lyricCalibrateHandler = new Handler(Looper.getMainLooper());
    private Typeface lyricFont = Typeface.DEFAULT;
    private int lyricSizeSp = 15;
    private boolean lyricBlur = true;
    private final List<String> fontNames = new ArrayList<>();
    private final List<Typeface> fontFaces = new ArrayList<>();
    private boolean libraryTab;
    /** 搜索防抖 + 结果丢弃用：每次新请求都自增，回来的旧结果直接丢掉 */
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private int listToken;
    /** 恢复上次播放位置用：等播放器 READY 后再 seek */
    private long pendingSeekMs;
    private int saveTick;
    private boolean userSeeking;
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
    private boolean panelVisible;
    private boolean lyricsVisible;
    private boolean lyricEnabled = true;
    private boolean lyricLarge;
    private int pendingLxIndex = -1;
    private boolean pendingLxAutoPlay;

    /** 播放地址 / 歌词分开记健康度，避免失效平台反复被点名 */
    private final MusicSourceBalancer sourceBalancer = new MusicSourceBalancer();
    /** 解析彻底失败后的自动切歌倒计时 */
    private final Handler autoSkipHandler = new Handler(Looper.getMainLooper());
    private Runnable autoSkipRunnable;
    private Runnable engineLoadTimeoutRunnable;
    /** 音源加载回调已经结束（成功或失败），避免一直停在「正在加载」 */
    private boolean sourcesLoadFinished;
    private int resolveFailStreak;
    private int lastFailedIndex = -1;
    /** 歌词请求防串歌：切歌后旧请求的结果直接丢掉 */
    private int lyricToken;
    private final Handler lyricTimeoutHandler = new Handler(Looper.getMainLooper());
    private Runnable lyricTimeoutRunnable;
    /** 确认没有歌词的歌，短时间内不再跨平台翻一遍 */
    private final Map<String, Long> lyricFailureCache = new HashMap<>();
    /** 当前显示歌词的最后时间与来源平台，用于和歌曲时长比对 */
    private long lyricEndMs;
    private String lyricPlatform = "";
    /** 用户手动指定了歌词来源：不自动替换成别的平台 */
    private boolean lyricManualPick;
    /** 本次加载是否已经做过「歌词结束时间 vs 歌曲时长」的跨平台比对 */
    private boolean lyricDurationChecked;
    /** 当前曲目在播放器里确认过的时长：bindTrack 清零，READY 后写入 */
    private long currentDurationMs;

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
                closeList();
                return;
            }
            if (currentPage == PAGE_LYRIC) {
                showPage(PAGE_NOW_PLAYING, true);
                return;
            }
            if (currentPage == PAGE_SEARCH) {
                closeSearchPage();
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
                showTab(true);
                showPage(PAGE_HOME, true);
                return;
            }
            if (currentPage == PAGE_PLAYLIST_LIST) {
                // 搜索框开着先收搜索框；在平台歌单级先退回平台级；最后才退出本页
                if (plSearchOpen) {
                    closePlaylistSearch();
                    return;
                }
                if (plSelectedPlatform != null) {
                    exitPlPlatform();
                    return;
                }
                showPage(playlistListReturnPage, true);
                return;
            }
            if (currentPage == PAGE_ADD_FROM_RECENT) {
                showPage(addRecentOrigin, true);
                refreshCollectionPage(addRecentOrigin);
                return;
            }
            if (currentPage == PAGE_BATCH_SELECT) {
                closeBatchPage();
                return;
            }
            if (currentPage == PAGE_PLAYLIST_BATCH) {
                closePlaylistBatchPage();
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
                showTab(false);
                return;
            }
            passBackToNext(self);
        });
        bindViews();
        loadLyricConfig();
        initSoundEffects();
        initPlayer();
        buildDemoLibrary();
        initHome();
        initNowPlaying();
        initSettings();
        initDesktopLyricPage();
        initStatsPage();
        initMine();
        initCollectionPages();
        initSearchPage();
        initPlaylistDetailPage();
        initPlaylistListPage();
        initCollectionDetailPage();
        loadQualityPrefs();
        restoreSleepTimer();
        initQualityPage();
        initEffectPage();
        updateQualityLabel();
        updateModeLabel();
        showPage(PAGE_HOME, false);
        // 恢复上次播放的曲子（不自动播），进度在播放器 READY 后再 seek
        restoreLastPlay();
        loadSources();
        progressHandler.post(progressRunnable);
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
                    maybeAppendHomePlaylistCards();
                }
            });
        }
        playlistContainer.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                // playlistContainer 是 wrap_content 横向 LinearLayout，每次追加卡片它的宽度都会变
                maybeAppendHomePlaylistCards();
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
                openSearchPage(SEARCH_SCOPE_GLOBAL, "", "");
            }
        });
        btnMusicHome = findViewById(R.id.btnMusicHome);
        miniPlayer = findViewById(R.id.musicMiniPlayer);
        ivMiniCover = findViewById(R.id.ivMiniCover);
        ivMiniCover.setCircular(true);
        tvMiniTitle = findViewById(R.id.tvMiniTitle);
        tvMiniArtist = findViewById(R.id.tvMiniArtist);
        btnMusicSettings = findViewById(R.id.btnMusicSettings);
        applyMusicGlassChrome();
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

    private void initPlayer() {
        // 音频出口换成带自研效果链的 sink：EQ / 响度 / 限幅都挂在这条链上
        player = new ExoPlayer.Builder(this)
                .setRenderersFactory(new SoundEffectRenderersFactory(this, soundEffects))
                .build();
        // 系统音效兼容：在首次 prepare 前把应用自有 audio session 绑定给音乐实例；
        // 绑定失败只回退默认 session，不影响普通播放
        if (audioCompat != null) audioCompat.attachPlayer(player);
        // 「与其他应用一起播放」开启时不处理音频焦点，可以和别的 App 同时出声
        playWithOthers = getSetting("play_with_others", false);
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(), !playWithOthers);
        // 音频内容格式：多声道 / 空间音频时交叉馈送要自动让位，避免和系统外化叠两层
        player.addAnalyticsListener(new AnalyticsListener() {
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
                if (currentPage == PAGE_EFFECT) refreshEffectPage();
            }
        });
        player.addListener(new Player.Listener() {            @Override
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
                    checkLyricDurationMatch();
                }
                if (playbackState == Player.STATE_ENDED) onTrackEnded();
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                updatePlayButton();
                // 音源给回一个地址但打不开，多半是脚本上游接口失效，提示得说清楚
                toast(getString(R.string.music_play_failed));
            }
        });
    }

    // ------------------------------------------------------------------ 首页数据

    private void buildDemoLibrary() {
        // 本地测试音已经删掉：内容来自平台榜单/搜索，本地入口显示收藏和最近播放
        allTracks.clear();
        singleTracks.clear();
    }

    /** 音源就绪后才知道有哪些平台，乐库和宝藏歌单都要跟着重建 */
    private void refreshPlatformSections() {
        buildLibraryPage();
        buildPlaylistSection();
        loadHomeFeed();
    }

    /**
     * 首页的推荐流也从平台榜单里取一批真歌。
     * 取不到（没音源 / 接口挂了）就保持本地曲目，页面不至于空着。
     */
    /** 五个平台各取一个榜单，随机汇总成首页三块内容共用的歌曲池 */
    private void loadHomeFeed() {
        if (homeLoaded) return;
        homeLoaded = true;
        final int token = ++homeLoadToken;
        final List<String> platforms = browsePlatforms();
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
                    if (token == homeLoadToken) onHomeSongsReady(token, pool);
                }
            });
        }

        // 宝藏歌单库：各平台已有歌单随机汇总
        PlatformApi.playlistsAll(platforms, all -> {
            if (token != homeLoadToken || isFinishing()) return;
            discoveredPlaylists.clear();
            discoveredPlaylists.addAll(all);
            Collections.shuffle(discoveredPlaylists, random);
            buildPlaylistSection();
        });
    }

    private void onHomeSongsReady(int token, List<MusicTrack> pool) {
        if (token != homeLoadToken || isFinishing()) return;
        homeFeed.clear();
        homeFeed.addAll(pool);
        Collections.shuffle(homeFeed, random);
        buildRecommendCards();
        buildSingleCards();
    }

    // ------------------------------------------------------------------ 首页

    /**
     * S3 音乐模块视觉统一（只改视觉层，不动任何点击/长按/路由/insets 监听）：
     * 13 个二级页 ic_audio_back 返回钮换 GlassSurface 圆形玻璃；底栏圆钮加按压形变
     * （MotionCompat 的 onTouch 返回 false，不影响点击与 btnMusicHome 长按退出）。
     */
    private void applyMusicGlassChrome() {
        int[] backIds = {
                R.id.btnSettingsBack, R.id.btnPlaySettingsBack, R.id.btnQualityBack,
                R.id.btnEffectBack, R.id.btnDlBack, R.id.btnStatsBack,
                R.id.btnFavBack, R.id.btnRecentBack, R.id.btnLocalBack,
                R.id.btnAddRecentBack, R.id.btnPlBack, R.id.btnColBack, R.id.btnPltBack
        };
        for (int id : backIds) {
            View back = findViewById(id);
            if (back != null) {
                back.setBackground(GlassSurface.circle(this));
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
            View btn = findViewById(id);
            if (btn != null) {
                btn.setBackground(GlassSurface.circle(this));
                com.github.tvbox.osc.util.MotionCompat.attachPressScale(btn);
            }
        }
        com.github.tvbox.osc.util.MotionCompat.attachPressScale(btnMusicHome);
        com.github.tvbox.osc.util.MotionCompat.attachPressScale(btnMusicSettings);
    }

    private void initHome() {
        buildRecommendCards();
        buildSingleSection();
        buildPlaylistSection();
        buildLibraryPage();
        initTabs();
        initSearch();

        btnMusicHome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPage(PAGE_HOME, true);
            }
        });
        // 长按音乐首页按钮 = 退出整个音乐模块（从 Music 标签移过来的后门）
        btnMusicHome.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            finish();
            return true;
        });
        btnMusicSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPage(PAGE_MINE, true);
            }
        });
        miniPlayer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPage(PAGE_NOW_PLAYING, true);
            }
        });
        // 顶栏右侧：日间 / 夜间循环切换（「换一批」只保留在「偶遇心动单曲」分区标题右侧）
        btnMusicTheme = findViewById(R.id.btnMusicTheme);
        btnMusicTheme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleHomeTheme();
            }
        });
        updateHomeThemeButton();
    }

    /** 顶栏右上角按钮：日间 / 夜间循环切换；AppCompat 会按新模式重建当前 Activity */
    private void toggleHomeTheme() {
        boolean night = ThemeUtil.isNight(this);
        final int target = night ? HawkConfig.UI_MODE_DAY : HawkConfig.UI_MODE_NIGHT;
        if (ThemeUtil.getMode() == target) return;
        View btn = btnMusicTheme;
        if (btn == null) return;
        // 延后一拍再切：避免在点击事件分发过程中重建当前 Activity
        btn.post(new Runnable() {
            @Override
            public void run() {
                ThemeUtil.setMode(target);
            }
        });
    }

    /** 按钮图标按当前明暗显示：日间显示月亮（点它进夜间），夜间显示太阳（点它回日间） */
    private void updateHomeThemeButton() {
        if (btnMusicTheme == null) return;
        boolean night = ThemeUtil.isNight(this);
        btnMusicTheme.setImageResource(night ? R.drawable.ic_theme_day : R.drawable.ic_theme_night);
        btnMusicTheme.setContentDescription(getString(night
                ? R.string.theme_to_day : R.string.theme_to_night));
    }

    /** 顶部五张推荐卡：每张 30 首，点卡片进列表，点播放键整体播放 */
    private void buildRecommendCards() {
        String[] titles = {
                getString(R.string.music_recommend_daily),
                getString(R.string.music_recommend_new),
                getString(R.string.music_recommend_rank),
                getString(R.string.music_recommend_collect),
                getString(R.string.music_recommend_private)
        };
        String[] subtitles = {
                getString(R.string.music_recommend_daily_en),
                getString(R.string.music_recommend_new_en),
                getString(R.string.music_recommend_rank_en),
                getString(R.string.music_recommend_collect_en),
                getString(R.string.music_recommend_private_en)
        };
        int[] tones = {
                R.color.music_tone_green, R.color.music_tone_purple, R.color.music_tone_blue,
                R.color.music_tone_amber, R.color.music_tone_pink
        };
        int savedX = recommendScroll == null ? 0 : recommendScroll.getScrollX();
        recommendContainer.removeAllViews();
        recommendGroups.clear();
        for (int i = 0; i < titles.length; i++) {
            final List<MusicTrack> tracks = pickRandomTracks(30);
            recommendGroups.add(tracks);
            recommendContainer.addView(buildRecommendCard(titles[i], subtitles[i], tones[i], tracks));
        }
        restoreRowScroll(recommendScroll, savedX);
    }

    /** 从五平台汇总池里随机取 N 首，不足时循环补齐 */
    private List<MusicTrack> pickRandomTracks(int count) {
        List<MusicTrack> src = homeFeed.isEmpty() ? allTracks : homeFeed;
        List<MusicTrack> copy = new ArrayList<>(src);
        List<MusicTrack> out = new ArrayList<>();
        if (copy.isEmpty()) return out;
        Collections.shuffle(copy, random);
        while (out.size() < count) {
            for (MusicTrack track : copy) {
                if (out.size() >= count) break;
                out.add(track);
            }
        }
        return out;
    }

    private View buildRecommendCard(String title, String subtitle, int toneRes,
                                    final List<MusicTrack> tracks) {
        View card = getLayoutInflater().inflate(R.layout.item_music_recommend_card,
                recommendContainer, false);
        card.setBackground(GlassSurface.card(this));
        ((TextView) card.findViewById(R.id.tvCardTitle)).setText(title);

        int tone = ThemeUtil.resolveColor(this, toneRes);
        TextView sub = card.findViewById(R.id.tvCardSubtitle);
        sub.setText(subtitle);
        sub.setTextColor(tone);
        View play = card.findViewById(R.id.btnCardPlay);
        play.setBackground(GlassSurface.circle(this));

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

        card.setOnClickListener(v -> openCuratedCollection(title, subtitle, tracks));
        play.setOnClickListener(v -> playCollection(tracks, 0));
        return card;
    }

    /** 推荐卡 / 单曲块 / 歌单详情共用的类歌单列表 */
    private void openTrackList(String title, List<MusicTrack> tracks) {
        showListPanel(title);
        renderTrackList(tracks == null ? new ArrayList<>() : new ArrayList<>(tracks));
    }

    private void buildSingleSection() {
        singleHeaderHost.removeAllViews();
        View header = getLayoutInflater().inflate(R.layout.item_music_section_header,
                singleHeaderHost, false);
        ((TextView) header.findViewById(R.id.tvSectionTitle)).setText(R.string.music_section_single);
        header.findViewById(R.id.ivSectionMark).setVisibility(View.VISIBLE);
        ImageView action = header.findViewById(R.id.btnSectionAction);
        action.setVisibility(View.VISIBLE);
        action.setImageResource(R.drawable.ic_music_refresh);
        action.setContentDescription(getString(R.string.music_refreshed));
        action.setOnClickListener(v -> shuffleSingles());
        singleHeaderHost.addView(header);
        buildSingleCards();
    }

    /** 偶遇心动单曲：五块，每块三首 */
    private void buildSingleCards() {
        int savedX = singleScroll == null ? 0 : singleScroll.getScrollX();
        singleContainer.removeAllViews();
        singleGroups.clear();
        if (homeFeed.isEmpty() && allTracks.isEmpty()) {
            TextView empty = buildEmptyHint(getString(R.string.music_playlist_empty));
            empty.setPadding(dp(12), dp(12), dp(12), dp(12));
            singleContainer.addView(empty);
            return;
        }
        for (int i = 0; i < 5; i++) {
            List<MusicTrack> group = pickRandomTracks(3);
            singleGroups.add(group);
            singleContainer.addView(buildTrioCard(group));
        }
        restoreRowScroll(singleScroll, savedX);
    }

    private View buildTrioCard(final List<MusicTrack> tracks) {
        View card = getLayoutInflater().inflate(R.layout.item_music_song_trio_card,
                singleContainer, false);
        card.setBackground(GlassSurface.card(this));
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
        card.setOnClickListener(v -> openTrackList(getString(R.string.music_section_single), tracks));
        return card;
    }

    /**
     * 偶遇心动单曲点单曲：有队列就插到当前歌后面立刻播，播完继续接原来的下一首；
     * 没有队列就直接以这首歌起播。
     */
    private void playInsertNext(MusicTrack track) {
        if (track == null) return;
        if (queue.isEmpty() || currentIndex < 0 || currentIndex >= queue.size()) {
            queue.clear();
            queue.add(track);
            if (panelAdapter != null) panelAdapter.notifyDataSetChanged();
            playAt(0, true);
        } else {
            int insertAt = currentIndex + 1;
            queue.add(insertAt, track);
            if (panelAdapter != null) panelAdapter.notifyItemInserted(insertAt);
            playAt(insertAt, true);
        }
        showPage(PAGE_NOW_PLAYING, true);
    }

    /** 右上角的刷新键：重新从汇总池抽五组单曲 */
    private void shuffleSingles() {
        buildSingleCards();
        toast(getString(R.string.music_refreshed));
    }

    private void buildPlaylistSection() {
        playlistHeaderHost.removeAllViews();
        View header = getLayoutInflater().inflate(R.layout.item_music_section_header,
                playlistHeaderHost, false);
        ((TextView) header.findViewById(R.id.tvSectionTitle)).setText(R.string.music_section_playlist);
        ImageView action = header.findViewById(R.id.btnSectionAction);
        action.setVisibility(View.VISIBLE);
        action.setImageResource(R.drawable.ic_music_arrow_right);
        action.setContentDescription(getString(R.string.music_playlist_all));
        action.setOnClickListener(v -> openPlaylistListPage());
        playlistHeaderHost.addView(header);

        int savedX = playlistScroll == null ? 0 : playlistScroll.getScrollX();
        homePlaylistMutating = true;
        homePlaylistSource.clear();
        homePlaylistSource.addAll(discoveredPlaylists);
        if (homePlaylistSource.isEmpty()) {
            // 网络还没回来时用各平台榜单兜底，页面不至于空着
            for (MusicLibrary.Group group : libraryGroups) {
                for (MusicLibrary.Item item : group.items) {
                    homePlaylistSource.add(new MusicPlaylist(group.platform, item.board.id,
                            item.label, "", "", 0, 0));
                }
            }
        }
        playlistContainer.removeAllViews();
        homePlaylistShownCount = 0;
        if (homePlaylistSource.isEmpty()) {
            playlistContainer.addView(buildEmptyHint(getString(R.string.music_playlist_empty)));
            homePlaylistMutating = false;
            return;
        }
        // 首次只渲染一半作为预加载，剩下的滑到末尾附近再分批补上（卡片封面本身仍由可视窗口门控按需下载）
        int initialCount = homePlaylistSource.size() > 1 ? homePlaylistSource.size() / 2 : 1;
        appendHomePlaylistCards(initialCount);
        homePlaylistMutating = false;
        restoreRowScroll(playlistScroll, savedX);
    }

    private View buildPlaylistCoverCard(final MusicPlaylist playlist) {
        View card = getLayoutInflater().inflate(R.layout.item_music_cover_card,
                playlistContainer, false);
        card.setBackground(GlassSurface.card(this));
        MusicCoverView cover = card.findViewById(R.id.ivCoverCard);
        cover.setLabel(playlist.name);
        cover.setCornerRadiusDp(16);
        if (!TextUtils.isEmpty(playlist.cover)) cover.setCoverUrl(playlist.cover);
        ((TextView) card.findViewById(R.id.tvCoverCardName)).setText(playlist.name);
        card.setOnClickListener(v -> openPlatformCollection(playlist));
        return card;
    }

    private void appendHomePlaylistCards(int count) {
        if (count <= 0 || playlistContainer == null) return;
        int end = Math.min(homePlaylistSource.size(), homePlaylistShownCount + count);
        for (int i = homePlaylistShownCount; i < end; i++) {
            playlistContainer.addView(buildPlaylistCoverCard(homePlaylistSource.get(i)));
        }
        homePlaylistShownCount = end;
    }

    /** 横向滑到距末尾约两屏内时追加下一批卡片（一次一批，追加后新增内容有数屏宽，不会连续触发） */
    private void maybeAppendHomePlaylistCards() {
        if (homePlaylistMutating || playlistContainer == null || playlistScroll == null) return;
        if (playlistScroll.getVisibility() != View.VISIBLE) return;
        if (homePlaylistShownCount >= homePlaylistSource.size()) return;
        int childW = playlistContainer.getWidth();
        int viewW = playlistScroll.getWidth();
        if (childW <= 0 || viewW <= 0) return;
        int remainPx = childW - playlistScroll.getScrollX() - viewW;
        if (remainPx <= viewW * 2) {
            homePlaylistMutating = true;
            appendHomePlaylistCards(Math.min(HOME_PL_APPEND_BATCH,
                    homePlaylistSource.size() - homePlaylistShownCount));
            homePlaylistMutating = false;
            // 追加后触发 playlistContainer 自身 layout pass，由其 OnLayoutChangeListener 用最新宽度继续判断
        }
    }

    /** 宝藏歌单详情：类歌单列表，最多 30 首 */
    private void openPlaylistDetail(final MusicPlaylist playlist) {
        if (playlist == null) return;
        showListPanel(playlist.name);
        listContainer.removeAllViews();
        listContainer.addView(buildLoadingHint());
        PlatformApi.playlistSongs(playlist, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                if (isFinishing()) return;
                renderTrackList(songs == null ? new ArrayList<>() : songs);
            }

            @Override
            public void onError(String message) {
                if (isFinishing()) return;
                listContainer.removeAllViews();
                listContainer.addView(buildEmptyHint(getString(R.string.music_list_failed,
                        TextUtils.isEmpty(message) ? "请求失败" : message)));
            }
        });
    }

    // ------------------------------------------------------------------ 乐库

    /**
     * 能浏览的平台。
     *
     * <p>这里刻意不依赖音源是否加载完成：列表和搜索是播放器自己调的公开接口，
     * 音源没就绪也应该能看、能搜，点播放时再提示"没有音源支持这个平台"。</p>
     */
    private static List<String> browsePlatforms() {
        List<String> list = new ArrayList<>();
        Collections.addAll(list, PlatformApi.SUPPORTED);
        return list;
    }

    private void buildLibraryPage() {
        libraryGroups.clear();
        libraryGroups.addAll(MusicLibrary.build(browsePlatforms()));
        libraryContainer.removeAllViews();
        if (libraryGroups.isEmpty()) {
            libraryContainer.addView(buildEmptyHint(getString(R.string.music_library_no_source)));
            return;
        }
        // 榜单本身能看，但没有音源就点不动 —— 先在上头提示一句，别让人白点
        if (!hasPlayableSource()) {
            TextView hint = buildEmptyHint(getString(R.string.music_library_hint_no_source));
            hint.setGravity(Gravity.START);
            hint.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_danger));
            hint.setPadding(dp(4), 0, dp(4), dp(10));
            libraryContainer.addView(hint);
        }
        for (final MusicLibrary.Group group : libraryGroups) {
            View card = getLayoutInflater().inflate(R.layout.item_music_library_group,
                    libraryContainer, false);
            card.setBackground(GlassSurface.card(this));
            card.findViewById(R.id.btnGroupMore).setBackground(GlassSurface.circle(this));
            ((TextView) card.findViewById(R.id.tvGroupCn)).setText(group.cn);
            TextView en = card.findViewById(R.id.tvGroupEn);
            en.setText(group.en);
            en.setTextColor(ThemeUtil.resolveColor(this, group.toneColorRes));

            // 分组右上角：列出这个平台的全部榜单
            card.findViewById(R.id.btnGroupMore).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showBoardList(group);
                }
            });

            LinearLayout subContainer = card.findViewById(R.id.libSubContainer);
            for (final MusicLibrary.Item item : group.items) {
                View sub = getLayoutInflater().inflate(R.layout.item_music_library_sub,
                        subContainer, false);
                sub.setBackground(GlassSurface.listRow(this, false));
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
            libraryContainer.addView(card);
        }
    }

    // ------------------------------------------------------------------ 列表页

    /**
     * 打开一个榜单：进独立榜单歌曲页（PAGE_BOARD_TRACKS），居中显示榜单名，
     * 左侧返回，下面歌曲列表每行左侧带编号。
     */
    private void openBoard(final MusicBoard board) {
        if (board == null) return;
        boardTracksReturnPage = currentPage == PAGE_PLATFORM_BOARDS
                ? PAGE_PLATFORM_BOARDS : PAGE_HOME;
        ((TextView) boardTracksPage.findViewById(R.id.tvBoardTracksTitle)).setText(board.name);
        ((TextView) boardTracksPage.findViewById(R.id.tvBoardTracksCount)).setText("");
        boardTracksSongs.clear();
        if (boardTracksScroll != null) boardTracksScroll.scrollTo(0, 0);
        showPage(PAGE_BOARD_TRACKS, true);
        boardTracksContainer.removeAllViews();
        boardTracksContainer.addView(buildLoadingHint());
        final int token = ++boardTracksToken;
        PlatformApi.songs(board, 1, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                if (token != boardTracksToken || isFinishing()) return;
                if (songs.isEmpty()) {
                    boardTracksContainer.removeAllViews();
                    boardTracksContainer.addView(buildEmptyHint(getString(R.string.music_list_empty)));
                    return;
                }
                boardTracksSongs.clear();
                boardTracksSongs.addAll(songs);
                ((TextView) boardTracksPage.findViewById(R.id.tvBoardTracksCount))
                        .setText("（" + getString(R.string.music_playlist_track_count, songs.size()) + "）");
                renderRankedTrackList(songs);
            }

            @Override
            public void onError(String message) {
                if (token != boardTracksToken || isFinishing()) return;
                boardTracksContainer.removeAllViews();
                boardTracksContainer.addView(buildEmptyHint(
                        getString(R.string.music_list_failed, message)));
            }
        });
    }

    /** 一个平台的全部榜单：进独立平台榜单页（PAGE_PLATFORM_BOARDS），居中显示平台名 + 左返回 */
    private void showBoardList(final MusicLibrary.Group group) {
        if (group == null) return;
        ((TextView) platformBoardsPage.findViewById(R.id.tvPlatformBoardsTitle)).setText(group.cn);
        if (platformBoardsScroll != null) platformBoardsScroll.scrollTo(0, 0);
        showPage(PAGE_PLATFORM_BOARDS, true);
        platformBoardsContainer.removeAllViews();
        for (final MusicLibrary.Item item : group.items) {
            View row = getLayoutInflater().inflate(R.layout.item_music_playlist_row,
                    platformBoardsContainer, false);
            ((TextView) row.findViewById(R.id.tvPlaylistName)).setText(item.label);
            ((TextView) row.findViewById(R.id.tvPlaylistCount))
                    .setText(group.cn + " · " + group.en);
            MusicCoverView cover = row.findViewById(R.id.ivPlaylistCover);
            cover.setLabel(item.label);
            cover.setCornerRadiusDp(10);
            row.setOnClickListener(v -> openBoard(item.board));
            platformBoardsContainer.addView(row);
        }
    }

    /** 榜单歌曲列表：每行左侧带 1..N 编号 */
    private void renderRankedTrackList(final List<MusicTrack> songs) {
        boardTracksContainer.removeAllViews();
        final int count = Math.min(songs.size(), 50);
        for (int i = 0; i < count; i++) {
            final int index = i;
            View row = inflateRankedTrackRow(boardTracksContainer, songs.get(i), i + 1);
            row.setOnClickListener(v -> playCollection(songs, index));
            boardTracksContainer.addView(row);
        }
    }

    private View inflateRankedTrackRow(LinearLayout parent, MusicTrack track, int rank) {
        View row = getLayoutInflater().inflate(R.layout.item_music_ranked_track, parent, false);
        ((TextView) row.findViewById(R.id.tvRankIndex)).setText(String.valueOf(rank));
        MusicCoverView cover = row.findViewById(R.id.ivRankCover);
        cover.setLabel(track.title);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(track.cover)) cover.setCoverUrl(track.cover);
        ((TextView) row.findViewById(R.id.tvRankTitle)).setText(track.title);
        ((TextView) row.findViewById(R.id.tvRankArtist)).setText(track.artist);
        final ImageView fav = row.findViewById(R.id.btnRankFav);
        applyFavoriteIcon(fav, isFavorite(track));
        fav.setOnClickListener(v -> {
            toggleFavorite(track);
            applyFavoriteIcon(fav, isFavorite(track));
        });
        row.findViewById(R.id.btnRankMore).setOnClickListener(v ->
                showTrackActionSheet(track, PAGE_BOARD_TRACKS, ""));
        return row;
    }

    private void renderTrackList(final List<MusicTrack> songs) {
        listContainer.removeAllViews();
        // 再兜一层：即使某个接口返回了几百首，也只渲染前 50 行
        final int count = Math.min(songs.size(), 50);
        for (int i = 0; i < count; i++) {
            final int index = i;
            View row = inflateTrackRow(listContainer, songs.get(i), null);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    playCollection(songs, index);
                }
            });
            listContainer.addView(row);
        }
    }

    /** 当前加载的音源里，有没有能解析平台地址的 */
    private boolean hasPlayableSource() {
        if (lxEngine == null) return false;
        for (LxSourceEngine.SourceInfo source : lxEngine.getSources()) {
            if (PlatformApi.isSupported(source.id)) return true;
        }
        return false;
    }

    private void showListPanel(String title) {
        if (listScroll != null) listScroll.scrollTo(0, 0);
        tvListTitle.setText(title);
        listPanel.setVisibility(View.VISIBLE);
        homeScroll.setVisibility(View.GONE);
        libraryPage.setVisibility(View.GONE);
    }

    private void hideListPanel() {
        if (listScroll != null) listScroll.scrollTo(0, 0);
        listPanel.setVisibility(View.GONE);
        listContainer.removeAllViews();
        homeScroll.setVisibility(libraryTab ? View.GONE : View.VISIBLE);
        libraryPage.setVisibility(libraryTab ? View.VISIBLE : View.GONE);
    }

    /** 关掉列表页：搜索状态下顺手清空关键词，回到原来的页面 */
    private void closeList() {
        if (etSearch != null && !TextUtils.isEmpty(etSearch.getText())) {
            etSearch.setText("");
            return;
        }
        hideListPanel();
    }

    // ------------------------------------------------------------------ 标签页

    private void initTabs() {
        tvTabMusic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clearSearch();
                hideListPanel();
                showTab(false);
            }
        });
        // 长按 Music 选择软件启动后进入的板块（原退出逻辑已移到音乐首页按钮）
        tvTabMusic.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            StartupSectionDialog.show(this);
            return true;
        });
        tvTabLibrary.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clearSearch();
                hideListPanel();
                showTab(true);
            }
        });
        showTab(false);
    }

    private void clearSearch() {
        if (etSearch != null && !TextUtils.isEmpty(etSearch.getText())) etSearch.setText("");
        hideKeyboard();
    }

    /** 选中项变大加粗，另一个退成灰色小字；列表页打开时两个页面都让位 */
    private void showTab(boolean library) {
        libraryTab = library;
        boolean panelShowing = listPanel.getVisibility() == View.VISIBLE;
        homeScroll.setVisibility(!library && !panelShowing ? View.VISIBLE : View.GONE);
        libraryPage.setVisibility(library && !panelShowing ? View.VISIBLE : View.GONE);

        int active = ThemeUtil.resolveColor(this, R.color.ui_text_primary);
        int idle = ThemeUtil.resolveColor(this, R.color.ui_text_tertiary);
        float big = getResources().getDimension(R.dimen.ts_34);
        float small = getResources().getDimension(R.dimen.ts_24);

        tvTabMusic.setTextColor(library ? idle : active);
        tvTabMusic.setTextSize(TypedValue.COMPLEX_UNIT_PX, library ? small : big);
        tvTabMusic.setTypeface(null, library ? Typeface.NORMAL : Typeface.BOLD);

        tvTabLibrary.setTextColor(library ? active : idle);
        tvTabLibrary.setTextSize(TypedValue.COMPLEX_UNIT_PX, library ? big : small);
        tvTabLibrary.setTypeface(null, library ? Typeface.BOLD : Typeface.NORMAL);
    }

    // ------------------------------------------------------------------ 搜索

    private void initSearch() {
        btnListClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeList();
            }
        });
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String keyword = s == null ? "" : s.toString().trim();
                boolean searching = !TextUtils.isEmpty(keyword);
                btnClearSearch.setVisibility(searching ? View.VISIBLE : View.GONE);
                if (!searching) {
                    searchHandler.removeCallbacksAndMessages(null);
                    listToken++;
                    hideListPanel();
                    return;
                }
                showListPanel(getString(R.string.music_search_title, keyword));
                scheduleSearch(keyword);
            }
        });
        etSearch.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                hideKeyboard();
                return true;
            }
        });
        btnClearSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                etSearch.setText("");
                etSearch.requestFocus();
            }
        });
    }

    private void hideKeyboard() {
        hideKeyboard(etSearch);
    }

    private void hideKeyboard(View input) {
        try {
            InputMethodManager manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (manager != null && input != null) {
                manager.hideSoftInputFromWindow(input.getWindowToken(), 0);
            }
            if (input != null) input.clearFocus();
        } catch (Throwable ignored) {
        }
    }

    private void showKeyboard(View input) {
        try {
            InputMethodManager manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (manager != null && input != null) {
                input.requestFocus();
                manager.showSoftInput(input, 0);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 打字的时候别每敲一个字就发一轮请求，停 350ms 再搜 */
    private void scheduleSearch(final String keyword) {
        searchHandler.removeCallbacksAndMessages(null);
        final int token = ++listToken;
        listContainer.removeAllViews();
        listContainer.addView(buildLoadingHint());
        searchHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (token != listToken) return;
                runSearch(keyword, token);
            }
        }, 350);
    }

    private void runSearch(final String keyword, final int token) {
        final List<String> platforms = browsePlatforms();
        if (platforms.isEmpty()) {
            listContainer.removeAllViews();
            listContainer.addView(buildEmptyHint(getString(R.string.music_search_no_source)));
            return;
        }
        PlatformApi.searchAll(platforms, keyword, new PlatformApi.AllCallback() {
            @Override
            public void onResult(List<PlatformApi.PlatformResult> results) {
                if (token != listToken) return;
                renderSearch(keyword, results);
            }
        });
    }

    private void renderSearch(String keyword, List<PlatformApi.PlatformResult> results) {
        renderSearchInto(listContainer, keyword, results);
    }

    /** 首页旧列表面板：沿用可折叠分组 */
    private void renderSearchInto(LinearLayout container, String keyword,
                                  List<PlatformApi.PlatformResult> results) {
        renderSearchInto(container, null, keyword, results);
    }

    /**
     * 搜索结果渲染。tabHost 非空（独立搜索页）时每个来源一组、横排 tab 一次只显示一组；
     * tabHost 为空（首页旧列表面板）时保持原来的可折叠分组。
     */
    private void renderSearchInto(LinearLayout container, LinearLayout tabHost, String keyword,
                                  List<PlatformApi.PlatformResult> results) {
        container.removeAllViews();
        if (tabHost != null) tabHost.removeAllViews();

        // 本地曲目顺手也搜一遍，没网的时候不至于整页空
        List<MusicTrack> localHits = filterTracks(allTracks, keyword);

        int total = localHits.size();
        for (PlatformApi.PlatformResult result : results) total += result.songs.size();

        if (total == 0) {
            boolean allFailed = true;
            StringBuilder reason = new StringBuilder();
            for (PlatformApi.PlatformResult result : results) {
                if (result.error == null) allFailed = false;
                else if (reason.length() == 0) reason.append(result.error);
            }
            container.addView(buildEmptyHint(getString(R.string.music_search_none, keyword)));
            container.addView(buildEmptyHint(allFailed && reason.length() > 0
                    ? getString(R.string.music_search_failed, reason.toString())
                    : getString(R.string.music_search_none_hint)));
            return;
        }

        List<SearchGroup> groups = new ArrayList<>();
        if (!localHits.isEmpty()) {
            groups.add(new SearchGroup(getString(R.string.music_search_group_local), localHits));
        }
        for (PlatformApi.PlatformResult result : results) {
            if (result.songs.isEmpty()) continue;
            groups.add(new SearchGroup(PlatformApi.displayName(result.platform), result.songs));
        }

        if (tabHost == null) {
            addResultCount(container, total);
            for (SearchGroup group : groups) {
                LinearLayout section = addSearchSection(container,
                        group.title + " · " + group.songs.size());
                addTrackSection(section, group.songs, keyword);
            }
            return;
        }

        searchGroups.clear();
        searchGroups.addAll(groups);
        pageSearchKeyword = keyword;
        for (int i = 0; i < searchGroups.size(); i++) {
            tabHost.addView(buildSearchGroupTab(i, searchGroups.get(i)));
        }
        selectSearchGroup(0);
    }

    private static class SearchGroup {
        final String title;
        final List<MusicTrack> songs;

        SearchGroup(String title, List<MusicTrack> songs) {
            this.title = title;
            this.songs = songs;
        }
    }

    private View buildSearchGroupTab(final int index, SearchGroup group) {
        GlassChip tab = new GlassChip(this);
        tab.setText(getString(R.string.music_search_group_tab, group.title, group.songs.size()));
        tab.setSelected(index == searchGroupIndex);
        tab.setSingleLine(true);
        tab.setEllipsize(TextUtils.TruncateAt.END);
        tab.setGravity(Gravity.CENTER);
        tab.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.type_body));
        tab.setPadding(dp(14), dp(7), dp(14), dp(7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (index > 0) lp.leftMargin = dp(10);
        tab.setLayoutParams(lp);
        tab.setClickable(true);
        tab.setOnClickListener(v -> selectSearchGroup(index));
        return tab;
    }

    /** 切换来源 tab：选中态同步更新，列表只渲染当前分组 */
    private void selectSearchGroup(int index) {
        if (searchGroups.isEmpty() || searchResultTabs == null) return;
        searchGroupIndex = Math.max(0, Math.min(index, searchGroups.size() - 1));
        for (int i = 0; i < searchResultTabs.getChildCount(); i++) {
            View child = searchResultTabs.getChildAt(i);
            boolean selected = i == searchGroupIndex;
            child.setSelected(selected);
            if (child instanceof TextView) {
                ((TextView) child).setTextColor(ThemeUtil.resolveColor(this,
                        selected ? R.color.ui_accent : R.color.ui_text_primary));
            }
        }
        if (searchResultTabScroll != null) searchResultTabScroll.setVisibility(View.VISIBLE);
        SearchGroup group = searchGroups.get(searchGroupIndex);
        searchResultList.removeAllViews();
        addResultCount(searchResultList, group.songs.size());
        addTrackSection(searchResultList, group.songs, pageSearchKeyword);
        View tab = searchResultTabs.getChildAt(searchGroupIndex);
        if (tab != null && searchResultTabScroll != null) {
            int target = tab.getLeft() + tab.getWidth() / 2 - searchResultTabScroll.getWidth() / 2;
            searchResultTabScroll.smoothScrollTo(Math.max(0, target), 0);
        }
    }

    private void addResultCount(LinearLayout container, int total) {
        TextView count = new TextView(this);
        count.setText(getString(R.string.music_search_count, total));
        count.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_tertiary));
        count.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.ts_16));
        count.setPadding(dp(4), dp(4), 0, dp(6));
        container.addView(count);
    }

    private List<MusicTrack> filterTracks(List<MusicTrack> source, String keyword) {
        List<MusicTrack> hits = new ArrayList<>();
        if (source == null || TextUtils.isEmpty(keyword)) return hits;
        String lower = keyword.toLowerCase(Locale.ROOT);
        for (MusicTrack track : source) {
            if (matches(track.title, lower) || matches(track.artist, lower)
                    || matches(track.album, lower)) hits.add(track);
        }
        return hits;
    }

    private void addTrackSection(LinearLayout container, final List<MusicTrack> songs,
                                 String keyword) {
        for (int i = 0; i < songs.size(); i++) {
            final int index = i;
            View row = inflateTrackRow(container, songs.get(i), keyword);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    playCollection(songs, index);
                }
            });
            container.addView(row);
        }
    }

    /** 搜索结果按来源分组，来源标题可折叠/展开 */
    private LinearLayout addSearchSection(LinearLayout container, String title) {
        View header = getLayoutInflater().inflate(R.layout.item_music_section_header,
                container, false);
        ((TextView) header.findViewById(R.id.tvSectionTitle)).setText(title);
        ImageView chevron = header.findViewById(R.id.btnSectionAction);
        chevron.setVisibility(View.VISIBLE);
        chevron.setImageResource(R.drawable.ic_music_collapse);
        chevron.setContentDescription(getString(R.string.music_search_group_collapse));
        header.setClickable(true);
        header.setFocusable(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        container.addView(header);
        container.addView(content);

        View.OnClickListener toggle = v -> {
            boolean collapse = content.getVisibility() == View.VISIBLE;
            content.setVisibility(collapse ? View.GONE : View.VISIBLE);
            chevron.setRotation(collapse ? 180f : 0f);
        };
        header.setOnClickListener(toggle);
        chevron.setOnClickListener(toggle);
        return content;
    }

    private View inflateTrackRow(LinearLayout parent, MusicTrack track, String keyword) {
        View row = getLayoutInflater().inflate(R.layout.item_music_song_row, parent, false);
        MusicCoverView cover = row.findViewById(R.id.ivTrackCover);
        cover.setLabel(track.title);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(track.cover)) cover.setCoverUrl(track.cover);
        ((TextView) row.findViewById(R.id.tvTrackTitle)).setText(highlight(track.title, keyword));
        ((TextView) row.findViewById(R.id.tvTrackArtist)).setText(highlight(track.artist, keyword));
        final ImageView fav = row.findViewById(R.id.btnTrackFav);
        applyFavoriteIcon(fav, isFavorite(track));
        fav.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleFavorite(track);
                applyFavoriteIcon(fav, isFavorite(track));
            }
        });
        // 收藏右侧：直接追加到当前播放队列，不打断正在播放的曲目
        ImageView addQueue = row.findViewById(R.id.btnTrackAddQueue);
        if (addQueue != null) {
            addQueue.setOnClickListener(v -> {
                queue.add(track);
                if (panelAdapter != null) panelAdapter.notifyDataSetChanged();
                toast(getString(R.string.music_panel_added));
            });
        }
        return row;
    }

    /** 命中片段标成强调色 + 加粗；没命中就原样返回，省一次对象分配 */
    private CharSequence highlight(String text, String keyword) {
        if (TextUtils.isEmpty(text) || TextUtils.isEmpty(keyword)) return text;
        int index = text.toLowerCase(Locale.ROOT).indexOf(keyword.toLowerCase(Locale.ROOT));
        if (index < 0) return text;
        SpannableStringBuilder builder = new SpannableStringBuilder(text);
        int end = Math.min(text.length(), index + keyword.length());
        builder.setSpan(new ForegroundColorSpan(ThemeUtil.resolveColor(this, R.color.ui_accent)),
                index, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        builder.setSpan(new StyleSpan(Typeface.BOLD), index, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return builder;
    }

    private static boolean matches(String text, String lowerKeyword) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(lowerKeyword);
    }

    // ------------------------------------------------------------------ 独立搜索页

    private void initSearchPage() {
        loadSearchHistory();
        historyEditButton.setOnClickListener(v -> {
            etPageSearch.setText("");
            historyEditMode = true;
            historyExpanded = true;
            buildSearchPage();
        });
        historyClearButton.setOnClickListener(v -> {
            searchHistory.clear();
            saveSearchHistory();
            buildSearchPage();
            toast(getString(R.string.music_search_history_cleared));
        });
        historyDoneButton.setOnClickListener(v -> {
            historyEditMode = false;
            historyExpanded = false;
            buildSearchPage();
        });
        historyExpandButton.setOnClickListener(v -> {
            historyExpanded = !historyExpanded;
            buildSearchPage();
        });
        findViewById(R.id.btnSearchCancel).setOnClickListener(v -> closeSearchPage());
        etPageSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                String keyword = e == null ? "" : e.toString().trim();
                if (TextUtils.isEmpty(keyword)) {
                    pageSearchHandler.removeCallbacksAndMessages(null);
                    pageSearchToken++;
                    clearSearchGroups();
                    showSearchResultBlock(false);
                    searchHistoryBlock.setVisibility(View.VISIBLE);
                    return;
                }
                searchHistoryBlock.setVisibility(View.GONE);
                showSearchResultBlock(true);
                schedulePageSearch(keyword);
            }
        });
        etPageSearch.setOnEditorActionListener((v, actionId, event) -> {
            commitPageSearch();
            return true;
        });
    }

    private void openSearchPage(int scope, String playlistId, String keyword) {
        searchScope = scope;
        searchPlaylistId = playlistId == null ? "" : playlistId;
        searchOriginPage = currentPage;
        historyExpanded = false;
        historyEditMode = false;
        String text = keyword == null ? "" : keyword;
        etPageSearch.setText(text);
        etPageSearch.setHint(searchPageHint());
        if (!TextUtils.isEmpty(text)) etPageSearch.setSelection(text.length());
        hideKeyboard(etSearch);
        showPage(PAGE_SEARCH, true);
        buildSearchPage();
        etPageSearch.post(() -> {
            etPageSearch.requestFocus();
            showKeyboard(etPageSearch);
            // 切页动画与窗口焦点稳定后再兜底一次，确保系统输入法稳定弹出
            etPageSearch.postDelayed(() -> {
                if (currentPage == PAGE_SEARCH && etPageSearch.hasFocus()) {
                    showKeyboard(etPageSearch);
                }
            }, 120);
        });
    }

    private String searchPageHint() {
        if (searchScope == SEARCH_SCOPE_FAVORITE) {
            return getString(R.string.music_search_placeholder_favorite);
        }
        if (searchScope == SEARCH_SCOPE_PLAYLIST) {
            CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), searchPlaylistId);
            String name = playlist == null ? getString(R.string.music_title) : playlist.name;
            return getString(R.string.music_search_placeholder_scope, name);
        }
        if (searchScope == SEARCH_SCOPE_COLLECTION) {
            return getString(R.string.music_search_placeholder_scope, collectionTitle);
        }
        return getString(R.string.music_search_placeholder);
    }

    private void closeSearchPage() {
        pageSearchHandler.removeCallbacksAndMessages(null);
        pageSearchToken++;
        hideKeyboard(etPageSearch);
        showPage(searchOriginPage, true);
    }

    private void commitPageSearch() {
        String keyword = etPageSearch.getText() == null
                ? "" : etPageSearch.getText().toString().trim();
        if (TextUtils.isEmpty(keyword)) return;
        addSearchHistory(keyword);
        hideKeyboard(etPageSearch);
        schedulePageSearch(keyword);
    }

    private void schedulePageSearch(String keyword) {
        pageSearchHandler.removeCallbacksAndMessages(null);
        final int token = ++pageSearchToken;
        pageSearchKeyword = keyword;
        clearSearchGroups();
        searchResultList.removeAllViews();
        searchResultList.addView(buildLoadingHint());
        showSearchResultBlock(true);
        pageSearchHandler.postDelayed(() -> {
            if (token != pageSearchToken || currentPage != PAGE_SEARCH) return;
            if (searchScope == SEARCH_SCOPE_GLOBAL) runGlobalPageSearch(keyword, token);
            else runScopedPageSearch(keyword, token);
        }, 350);
    }

    /** 清掉上一次搜索的来源分组与 tab，避免新搜索加载期间残留旧标签 */
    private void clearSearchGroups() {
        searchGroups.clear();
        searchGroupIndex = 0;
        if (searchResultTabs != null) searchResultTabs.removeAllViews();
        if (searchResultTabScroll != null) searchResultTabScroll.setVisibility(View.GONE);
    }

    private void showSearchResultBlock(boolean show) {
        if (searchResultBlock != null) {
            searchResultBlock.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        if (searchResultTabScroll != null) {
            searchResultTabScroll.setVisibility(
                    show && !searchGroups.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void runGlobalPageSearch(String keyword, int token) {
        List<String> platforms = browsePlatforms();
        if (platforms.isEmpty()) {
            searchResultList.removeAllViews();
            searchResultList.addView(buildEmptyHint(getString(R.string.music_search_no_source)));
            return;
        }
        PlatformApi.searchAll(platforms, keyword, new PlatformApi.AllCallback() {
            @Override
            public void onResult(List<PlatformApi.PlatformResult> results) {
                if (token != pageSearchToken || currentPage != PAGE_SEARCH) return;
                renderSearchInto(searchResultList, searchResultTabs, keyword, results);
            }
        });
    }

    private void runScopedPageSearch(String keyword, int token) {
        List<MusicTrack> source;
        if (searchScope == SEARCH_SCOPE_FAVORITE) {
            source = favoriteTracks();
        } else if (searchScope == SEARCH_SCOPE_COLLECTION) {
            source = new ArrayList<>(collectionTracks);
        } else {
            CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), searchPlaylistId);
            source = playlist == null ? new ArrayList<>() : new ArrayList<>(playlist.tracks);
        }
        List<MusicTrack> hits = filterTracks(source, keyword);
        if (token != pageSearchToken || currentPage != PAGE_SEARCH) return;
        clearSearchGroups();
        searchResultList.removeAllViews();
        if (hits.isEmpty()) {
            searchResultList.addView(buildEmptyHint(getString(R.string.music_search_none, keyword)));
            searchResultList.addView(buildEmptyHint(getString(R.string.music_search_none_hint)));
            return;
        }
        addResultCount(searchResultList, hits.size());
        LinearLayout section = addSearchSection(searchResultList,
                getString(R.string.music_search_group_track));
        addTrackSection(section, hits, keyword);
    }

    private void buildSearchPage() {
        boolean searching = !TextUtils.isEmpty(etPageSearch.getText());
        searchHistoryBlock.setVisibility(searching ? View.GONE : View.VISIBLE);
        if (!searching) clearSearchGroups();
        showSearchResultBlock(searching);
        if (searching) return;

        historyEditButton.setVisibility(historyEditMode ? View.GONE : View.VISIBLE);
        historyClearButton.setVisibility(historyEditMode ? View.VISIBLE : View.GONE);
        historyDoneButton.setVisibility(historyEditMode ? View.VISIBLE : View.GONE);

        historyCollapsedPanel.removeAllViews();
        historyExpandedPanel.removeAllViews();
        if (searchHistory.isEmpty()) {
            TextView empty = buildEmptyHint(getString(R.string.music_search_history_empty));
            empty.setPadding(0, dp(16), 0, dp(16));
            historyExpandedPanel.addView(empty);
            historyExpandedPanel.setVisibility(View.VISIBLE);
            historyCollapsedPanel.setVisibility(View.GONE);
            return;
        }

        int collapsed = Math.min(4, searchHistory.size());
        for (int i = 0; i < collapsed; i++) {
            historyCollapsedPanel.addView(buildHistoryChip(searchHistory.get(i), false));
        }
        boolean showExpand = !historyEditMode && searchHistory.size() > collapsed;
        historyExpandButton.setVisibility(showExpand ? View.VISIBLE : View.GONE);
        if (showExpand) historyCollapsedPanel.addView(historyExpandButton);
        historyCollapsedPanel.setVisibility(historyExpanded ? View.GONE : View.VISIBLE);

        LinearLayout row = null;
        for (int i = 0; i < searchHistory.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                historyExpandedPanel.addView(row);
            }
            row.addView(buildHistoryChip(searchHistory.get(i), historyEditMode));
        }
        historyExpandedPanel.setVisibility(historyExpanded ? View.VISIBLE : View.GONE);
    }

    private TextView buildHistoryChip(final String word, boolean editMode) {
        GlassChip chip = new GlassChip(this);
        chip.setText(word);
        chip.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_primary));
        chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.type_body));
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setMaxWidth(dp(260));
        int pad = dp(14);
        chip.setPadding(pad, 0, editMode ? dp(8) : pad, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        lp.setMargins(0, 0, dp(10), dp(10));
        chip.setLayoutParams(lp);
        if (editMode) {
            chip.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_music_chip_delete, 0);
            chip.setCompoundDrawablePadding(dp(6));
            chip.setOnClickListener(v -> removeSearchHistory(word));
        } else {
            chip.setOnClickListener(v -> {
                etPageSearch.setText(word);
                commitPageSearch();
            });
        }
        return chip;
    }

    private void removeSearchHistory(String word) {
        Iterator<String> iterator = searchHistory.iterator();
        while (iterator.hasNext()) {
            if (word.equals(iterator.next())) iterator.remove();
        }
        saveSearchHistory();
        buildSearchPage();
    }

    private void loadSearchHistory() {
        searchHistory.clear();
        try {
            String raw = getSharedPreferences(PREF_SEARCH_HISTORY, MODE_PRIVATE)
                    .getString("words", "");
            if (TextUtils.isEmpty(raw)) return;
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                String word = array.optString(i).trim();
                if (!TextUtils.isEmpty(word)) searchHistory.add(word);
            }
        } catch (Throwable ignored) {
        }
    }

    private void saveSearchHistory() {
        try {
            JSONArray array = new JSONArray();
            for (String word : searchHistory) array.put(word);
            getSharedPreferences(PREF_SEARCH_HISTORY, MODE_PRIVATE)
                    .edit().putString("words", array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private void addSearchHistory(String word) {
        String value = word.trim();
        if (TextUtils.isEmpty(value)) return;
        Iterator<String> iterator = searchHistory.iterator();
        while (iterator.hasNext()) {
            if (value.equalsIgnoreCase(iterator.next())) iterator.remove();
        }
        searchHistory.add(0, value);
        if (searchHistory.size() > 20) {
            List<String> trimmed = new ArrayList<>(searchHistory.subList(0, 20));
            searchHistory.clear();
            searchHistory.addAll(trimmed);
        }
        saveSearchHistory();
    }

    private void playCollection(List<MusicTrack> tracks, int index) {
        if (tracks == null || tracks.isEmpty()) {
            toast(getString(R.string.music_playlist_empty));
            return;
        }
        playFrom(tracks, index, true);
        showPage(PAGE_NOW_PLAYING, true);
    }

    private TextView buildEmptyHint(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_tertiary));
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.ts_16));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(8), dp(24), dp(8), dp(12));
        return view;
    }

    private TextView buildLoadingHint() {
        TextView view = buildEmptyHint(getString(R.string.music_loading));
        view.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_secondary));
        return view;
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
                openLyricPage();
            }
        });
        initLyricPage();
        btnPlaylist.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 左上角改为进入「我的」：自建歌单 + 收藏歌单
                showPage(PAGE_MINE, true);
            }
        });
        btnComment.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCommentSheet();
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
                openLyricPage();
            }
        });
        btnPlayerSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSearchPage(SEARCH_SCOPE_GLOBAL, "", "");
            }
        });
        btnFav.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MusicTrack track = currentTrack();
                if (track != null) toggleFavorite(track);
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
        applyLyricVisibility();
    }

    private void applyLyricVisibility() {
        if (coverBlock == null || lyricBlock == null) return;
        boolean show = lyricsVisible;
        coverBlock.setVisibility(show ? View.GONE : View.VISIBLE);
        lyricBlock.setVisibility(show ? View.VISIBLE : View.GONE);
        // 歌词展开时垂直方向归歌词自己滚，卡片切歌先让开
        if (playerRoot instanceof com.github.tvbox.osc.ui.widget.SwipeCardLayout) {
            ((com.github.tvbox.osc.ui.widget.SwipeCardLayout) playerRoot).setSwipeEnabled(!show);
        }
    }

    // ------------------------------------------------------------------ 歌词页

    private void initLyricPage() {
        btnLyricClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPage(PAGE_NOW_PLAYING, true);
            }
        });
        btnLyricPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlay();
            }
        });
        btnLyricNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                playNext(true);
            }
        });
        btnLyricFavIcon.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                MusicTrack track = currentTrack();
                if (track != null) {
                    toggleFavorite(track);
                    refreshLyricFavIcon();
                }
            }
        });
        btnLyricSing.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLyricSourceSheet();
            }
        });
        btnLyricConfig.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLyricConfigDialog();
            }
        });
        // 手动拖歌词时先不自动跟随，停手 3 秒再回到当前行
        lyricScroll.setOnTouchListener(new View.OnTouchListener() {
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
        lyricSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || player == null) return;
                long duration = safeDuration();
                if (duration > 0) player.seekTo(duration * progress / 1000);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                userSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                userSeeking = false;
            }
        });
        initLyricCalibrate();
    }

    private void openLyricPage() {
        // 收起播放页内的展开歌词态，避免返回后停在遮罩/无封面的中间状态
        if (lyricsVisible) {
            lyricsVisible = false;
            applyLyricVisibility();
        }
        showPage(PAGE_LYRIC, true);
        MusicTrack track = currentTrack();
        if (track == null) return;
        refreshLyricPageTrack(track);
        lyricSeekBar.setProgress(seekBar.getProgress());
        // 进来就直接停在正在唱的这一句，不等下一句切换才滚过去
        scrollLyricToCurrent(false);
        startLyricTicker();
    }

    /** 歌词页停留时切歌（下一首/手势/面板选歌）要整页跟着换 */
    private void refreshLyricPageTrack(MusicTrack track) {
        exitLyricCalibration();
        tvLyricTitle.setText(track.title);
        tvLyricArtist.setText(track.artist);
        ivLyricCover.setLabel(track.title);
        ivLyricCover.setCornerRadiusDp(12);
        if (TextUtils.isEmpty(track.cover)) ivLyricCover.setCover(null);
        else ivLyricCover.setCoverUrl(track.cover);
        refreshLyricFavIcon();
        loadLyric(track);
        renderLyricLines();
        currentLyricIndex = -2;
        lyricBrowsing = false;
        updateLyricHighlight(player == null ? 0 : player.getCurrentPosition());
        scrollLyricToCurrent(false);
        startLyricTicker();
    }
    private void refreshLyricFavIcon() {
        MusicTrack track = currentTrack();
        if (btnLyricFavIcon == null || track == null) return;
        applyFavoriteIcon(btnLyricFavIcon, isFavorite(track));
    }

    /** 收藏用实心红心，未收藏是空心描边 */
    private void applyFavoriteIcon(ImageView icon, boolean favorite) {
        if (icon == null) return;
        boolean playerFav = icon.getId() == R.id.ivFavIcon;
        if (playerFav) {
            // 播放页用用户指定的收藏图标，选中态只换颜色、不换图形
            icon.setImageResource(R.drawable.ic_music_favorite_page);
        } else {
            icon.setImageResource(favorite
                    ? R.drawable.ic_music_heart_filled : R.drawable.ic_music_heart);
        }
        icon.setColorFilter(ThemeUtil.resolveColor(this, favorite
                ? R.color.music_favorite_red : R.color.ui_text_secondary));
    }

    /**
     * LX 脚本没有 lyric action，暂时只能用「歌名 - 歌手」拼几行占位，
     * 排版按设计稿来：当前行高亮加粗，其它行半透明。
     */
    /** 用接口拿到的 LRC 重建歌词行 */
    private void renderLyricLines() {
        if (lyricCalibrating) exitLyricCalibration();
        lyricViews.clear();
        lyricLines.removeAllViews();
        if (lyricData.isEmpty()) {
            if (btnLyricCalibrate != null) btnLyricCalibrate.setVisibility(View.GONE);
            TextView empty = new TextView(this);
            empty.setText(TextUtils.isEmpty(lyricError)
                    ? getString(R.string.music_lyric_no_data) : lyricError);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setOnClickListener(v -> {
                MusicTrack current = currentTrack();
                if (current != null) {
                    // 手动点重试：绕过短期负缓存，用户明确要求再试一次
                    lyricFailureCache.remove(current.source + ":" + current.id);
                }
                lyricError = "";
                lyricCacheKey = "";
                loadLyric(current);
            });
            empty.setTextSize(TypedValue.COMPLEX_UNIT_PX, spToPx(lyricSizeSp));
            empty.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_tertiary));
            empty.setPadding(0, dp(16), 0, dp(16));
            lyricLines.addView(empty);
            lyricViews.add(empty);
            return;
        }
        for (int i = 0; i < lyricData.size(); i++) {
            final int index = i;
            TextView line = new TextView(this);
            line.setText(lyricData.get(i).text);
            line.setGravity(Gravity.CENTER_HORIZONTAL);
            line.setPadding(0, dp(12), 0, dp(12));
            // 点哪句就跳到哪句，方便来回找副歌
            line.setOnClickListener(v -> seekToLyricLine(index));
            lyricLines.addView(line);
            lyricViews.add(line);
        }
        currentLyricIndex = -2;
        lyricWordCursor = -1;
        if (btnLyricCalibrate != null) btnLyricCalibrate.setVisibility(View.VISIBLE);
        applyLyricStyle();
    }

    /** 按平台拉歌词（含逐字）；用户选了歌词来源就只从那个平台取，否则当前平台优先、没有就跨平台找 */
    private void loadLyric(MusicTrack track) {
        if (track == null) return;
        if (track.isLocal()) {
            lyricOffsetMs = 0L;
            return;
        }
        final String key = track.source + ":" + track.id;
        if (key.equals(lyricCacheKey)) return;
        lyricCacheKey = key;
        lyricOffsetMs = loadLyricOffset(key);
        lyricError = "";
        lyricEndMs = 0L;
        lyricPlatform = "";
        lyricDurationChecked = false;
        lyricData.clear();
        lyricHasRealWords = false;
        final int token = ++lyricToken;
        cancelLyricTimeout();
        // 刚确认过没有歌词的曲目，先别再打一圈接口；点歌词行仍可手动重试
        Long failedAt = lyricFailureCache.get(key);
        if (failedAt != null && System.currentTimeMillis() - failedAt < LYRIC_NEGATIVE_CACHE_MS) {
            showLyricError(getString(R.string.music_lyric_no_data));
            return;
        }
        lyricFailureCache.remove(key);
        final String title = track.title;
        final String artist = track.artist;
        final String source = track.source;
        final List<String> ranked = rankedLyricPlatforms(source);
        // 所有平台都在冷却时仍要试一次，否则永远没人恢复
        if (ranked.isEmpty()) ranked.addAll(browsePlatforms());
        lyricTimeoutRunnable = new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || token != lyricToken) return;
                for (String platform : ranked) {
                    sourceBalancer.recordFailure(platform, MusicSourceBalancer.LANE_LYRIC, "歌词加载超时");
                }
                lyricFailed(token, key, getString(R.string.music_lyric_timeout));
            }
        };
        lyricTimeoutHandler.postDelayed(lyricTimeoutRunnable, LYRIC_TIMEOUT_MS);
        String preferred = loadLyricSourcePref(key);
        lyricManualPick = !TextUtils.isEmpty(preferred);
        if (!TextUtils.isEmpty(preferred)) {
            // 用户手动指定了歌词来源：先走这个平台，失败再回落到自动匹配
            loadLyricFromPlatform(preferred, track, token, key, ranked, true);
            return;
        }
        loadLyricAuto(track, token, key, ranked);
    }

    /** 自动流程：先取当前播放平台，没有就按健康度跨平台找同名同歌手 */
    private void loadLyricAuto(final MusicTrack track, final int token, final String key,
                               final List<String> ranked) {
        final String title = track.title;
        final String artist = track.artist;
        final String source = track.source;
        PlatformApi.lyricRich(source, track.id, title, artist,
                new PlatformApi.LyricRichCallback() {
                    @Override
                    public void onResult(PlatformApi.LyricResult result) {
                        if (isFinishing() || token != lyricToken) return;
                        cancelLyricTimeout();
                        sourceBalancer.recordSuccess(source, MusicSourceBalancer.LANE_LYRIC);
                        lyricFailureCache.remove(key);
                        lyricPlatform = source;
                        applyLyric(result);
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || token != lyricToken) return;
                        sourceBalancer.recordFailure(source, MusicSourceBalancer.LANE_LYRIC, message);
                        // 本平台没歌词：按健康度去别的平台找，找到就无缝换过来
                        PlatformApi.lyricRichFallback(title, artist, ranked, "",
                                new PlatformApi.LyricRichCallback() {
                                    @Override
                                    public void onResult(PlatformApi.LyricResult result) {
                                        if (isFinishing() || token != lyricToken) return;
                                        cancelLyricTimeout();
                                        lyricFailureCache.remove(key);
                                        applyLyric(result);
                                    }

                                    @Override
                                    public void onError(String error) {
                                        if (isFinishing() || token != lyricToken) return;
                                        lyricFailed(token, key, message);
                                    }
                                }, new PlatformApi.LyricAttemptListener() {
                                    @Override
                                    public void onAttempt(String platform, boolean success, String msg) {
                                        if (success) sourceBalancer.recordSuccess(platform, MusicSourceBalancer.LANE_LYRIC);
                                        else sourceBalancer.recordFailure(platform, MusicSourceBalancer.LANE_LYRIC, msg);
                                    }
                                });
                    }
                });
    }

    /** 从指定平台取歌词：当前平台直接按 id 取，其它平台先按歌名+歌手搜到同款再取 */
    private void loadLyricFromPlatform(final String platform, final MusicTrack track,
                                       final int token, final String key,
                                       final List<String> ranked, final boolean fallbackToAuto) {
        fetchLyricFromPlatform(platform, track, new PlatformApi.LyricRichCallback() {
            @Override
            public void onResult(PlatformApi.LyricResult result) {
                if (isFinishing() || token != lyricToken) return;
                cancelLyricTimeout();
                sourceBalancer.recordSuccess(platform, MusicSourceBalancer.LANE_LYRIC);
                lyricFailureCache.remove(key);
                lyricPlatform = platform;
                applyLyric(result);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || token != lyricToken) return;
                sourceBalancer.recordFailure(platform, MusicSourceBalancer.LANE_LYRIC, message);
                if (fallbackToAuto) {
                    // 指定的来源不可用，回落到自动匹配时也参与时长比对
                    lyricManualPick = false;
                    lyricDurationChecked = false;
                    loadLyricAuto(track, token, key, ranked);
                } else lyricFailed(token, key, message);
            }
        });
    }

    /** 单个平台的歌词探测/获取：供手动选源与按来源加载共用 */
    private void fetchLyricFromPlatform(final String platform, final MusicTrack track,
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
                MusicTrack hit = pickSameTrack(songs, track);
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
    private void showLyricSourceSheet() {
        final MusicTrack track = currentTrack();
        if (track == null || track.isLocal()) {
            toast(getString(R.string.music_lyric_source_need_play));
            return;
        }
        final String key = track.source + ":" + track.id;
        final String pref = loadLyricSourcePref(key);
        final Dialog dialog = showBottomSheet(R.layout.music_lyric_source_sheet);
        dialog.findViewById(R.id.lyricSourceScrim).setOnClickListener(v -> dialog.dismiss());
        final LinearLayout list = dialog.findViewById(R.id.lyricSourceList);
        final TextView loading = dialog.findViewById(R.id.tvLyricSourceLoading);
        if (list == null) return;
        list.removeAllViews();
        // 自动匹配：清掉本曲的指定来源
        addLyricSourceRow(list, getString(R.string.music_lyric_source_auto),
                getString(R.string.music_lyric_source_auto_desc), TextUtils.isEmpty(pref),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        selectLyricSource(null, null);
                    }
                });
        final List<String> platforms = new ArrayList<>();
        if (browsePlatforms().contains(track.source)) platforms.add(track.source);
        for (String platform : browsePlatforms()) {
            if (!platforms.contains(platform)) platforms.add(platform);
        }
        final Map<String, View> rows = new HashMap<>();
        for (final String platform : platforms) {
            View row = addLyricSourceRow(list, PlatformApi.displayName(platform),
                    getString(R.string.music_lyric_source_checking), false, null);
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
                        long duration = currentDurationMs > 0L ? currentDurationMs : safeDuration();
                        long end = Lyric.lastTimeMs(parseLyricLines(result));
                        if (lyricDurationMismatch(end, duration)) {
                            // 只有半截的歌词标出来，方便手动挑完整的那一份
                            desc.setText(getString(R.string.music_lyric_source_incomplete,
                                    formatTime(end)));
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
    private View addLyricSourceRow(LinearLayout list, String name, String desc, boolean selected,
                                   View.OnClickListener click) {
        View row = getLayoutInflater().inflate(R.layout.item_music_quality_option, list, false);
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
    private void selectLyricSource(String platform, PlatformApi.LyricResult cached) {
        MusicTrack track = currentTrack();
        if (track == null || track.isLocal()) return;
        final String key = track.source + ":" + track.id;
        saveLyricSourcePref(key, platform);
        lyricManualPick = !TextUtils.isEmpty(platform);
        lyricDurationChecked = false;
        if (cached != null) {
            lyricToken++;
            cancelLyricTimeout();
            lyricCacheKey = key;
            lyricOffsetMs = loadLyricOffset(key);
            lyricFailureCache.remove(key);
            lyricError = "";
            lyricPlatform = platform;
            applyLyric(cached);
        } else {
            lyricCacheKey = "";
            lyricFailureCache.remove(key);
            loadLyric(track);
        }
        toast(getString(R.string.music_lyric_source_switched,
                TextUtils.isEmpty(platform)
                        ? getString(R.string.music_lyric_source_auto)
                        : PlatformApi.displayName(platform)));
    }

    /** 跨平台找歌词时，按健康度和轮转次数排平台；熔断中的排最后 */
    private List<String> rankedLyricPlatforms(String source) {
        List<String> candidates = new ArrayList<>();
        for (String platform : browsePlatforms()) {
            if (!TextUtils.equals(platform, source)) candidates.add(platform);
        }
        List<String> ranked = sourceBalancer.rank(candidates, MusicSourceBalancer.LANE_LYRIC, null);
        List<String> healthy = new ArrayList<>();
        for (String platform : ranked) {
            if (!sourceBalancer.isCoolingDown(platform, MusicSourceBalancer.LANE_LYRIC)) {
                healthy.add(platform);
            }
        }
        return healthy.isEmpty() ? ranked : healthy;
    }

    private void lyricFailed(int token, String key, String message) {
        if (isFinishing() || token != lyricToken) return;
        cancelLyricTimeout();
        lyricFailureCache.put(key, System.currentTimeMillis());
        showLyricError(message);
    }

    private void cancelLyricTimeout() {
        if (lyricTimeoutRunnable == null) return;
        lyricTimeoutHandler.removeCallbacks(lyricTimeoutRunnable);
        lyricTimeoutRunnable = null;
    }

    private void applyLyric(PlatformApi.LyricResult result) {
        lyricData.clear();
        // 有逐字就用 yrc 的逐字补到 LRC 的行上，没有就只用行级 LRC
        lyricData.addAll(parseLyricLines(result));
        lyricEndMs = Lyric.lastTimeMs(lyricData);
        lyricHasRealWords = false;
        for (Lyric.Line line : lyricData) {
            if (line.hasWords()) {
                lyricHasRealWords = true;
                break;
            }
        }
        if (!lyricHasRealWords) {
            // 平台没给逐字：按行时长和字数补一份，逐字效果仍然可用
            Lyric.ensureWordTiming(lyricData);
        }
        lyricWordCursor = -1;
        renderLyricLines();
        updateLyricHighlight(player == null ? 0 : player.getCurrentPosition());
        // 歌词最后时间对不上歌曲时长（同源歌词只有半截）时，跨平台找最贴合的一份
        checkLyricDurationMatch();
    }

    /** 解析歌词结果：有逐字就合并，没有就只用行级 LRC */
    private static List<Lyric.Line> parseLyricLines(PlatformApi.LyricResult result) {
        if (result == null) return new ArrayList<>();
        return result.hasWords() ? Lyric.merge(result.lrc, result.yrc) : Lyric.parse(result.lrc);
    }

    /** 歌词结束时间和歌曲时长差得太多：可能只有半截，或版本对不上 */
    private static boolean lyricDurationMismatch(long lyricEndMs, long durationMs) {
        if (lyricEndMs <= 0L || durationMs <= 0L) return false;
        long tolerance = Math.max(15000L, durationMs / 5);
        return Math.abs(lyricEndMs - durationMs) > tolerance;
    }

    /**
     * 歌词结束时间和歌曲时长明显对不上时，去其它平台各取一份歌词，
     * 选「最后一行时间最接近歌曲时长」的那一份显示；只有比当前更贴近才替换。
     * 用户手动指定了歌词来源时不自动替换。
     */
    private void checkLyricDurationMatch() {
        if (lyricManualPick || lyricDurationChecked || lyricData.isEmpty()) return;
        final long duration = currentDurationMs;
        if (duration <= 0L) return;
        final MusicTrack track = currentTrack();
        if (track == null || track.isLocal()) return;
        final String key = track.source + ":" + track.id;
        if (!key.equals(lyricCacheKey)) return;
        lyricDurationChecked = true;
        if (!lyricDurationMismatch(lyricEndMs, duration)) return;
        final int token = lyricToken;
        final List<String> platforms = new ArrayList<>();
        for (String platform : browsePlatforms()) {
            if (!TextUtils.equals(platform, track.source)) platforms.add(platform);
        }
        if (platforms.isEmpty()) return;
        final long[] bestScore = {Math.abs(lyricEndMs - duration)};
        final PlatformApi.LyricResult[] bestResult = {null};
        final String[] bestPlatform = {""};
        final int[] pending = {platforms.size()};
        for (final String platform : platforms) {
            fetchLyricFromPlatform(platform, track, new PlatformApi.LyricRichCallback() {
                @Override
                public void onResult(PlatformApi.LyricResult result) {
                    pending[0]--;
                    List<Lyric.Line> lines = parseLyricLines(result);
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

    private void finishLyricProbe(int token, String key, int[] pending,
                                  PlatformApi.LyricResult[] bestResult, String[] bestPlatform) {
        if (pending[0] > 0) return;
        if (bestResult[0] == null) return;
        if (isFinishing() || token != lyricToken) return;
        if (!key.equals(lyricCacheKey)) return;
        lyricPlatform = bestPlatform[0];
        // 已经选出最匹配的一份，替换时不再触发第二轮比对
        lyricDurationChecked = true;
        applyLyric(bestResult[0]);
    }

    private void showLyricError(String message) {
        lyricError = TextUtils.isEmpty(message) ? "" : message;
        lyricData.clear();
        renderLyricLines();
        if (tvLyric != null) {
            MusicTrack current = currentTrack();
            if (current != null) {
                tvLyric.setText(current.title + " - " + current.artist);
                setCurrentLyricLine(current.title + " - " + current.artist);
            }
        }
    }

    /**
     * 高亮当前行，其余行按配置虚化，并自动滚到中间。
     * 逐字开启时当前行按字上色；用户手动拖过歌词后暂停自动跟随，免得刚翻上去又被拽回来。
     */
    private void updateLyricHighlight(long positionMs) {
        if (lyricViews.isEmpty() || lyricData.isEmpty()) return;
        // 歌词校准偏移：实际时间 = 原时间 + offset，比较时反向减掉
        long adjusted = positionMs - lyricOffsetMs;
        int index = Lyric.indexAt(lyricData, adjusted);
        boolean lineChanged = index != currentLyricIndex;
        if (!lineChanged) {
            // 行没变：只有逐字模式需要继续刷字
            refreshWordHighlight(index, adjusted);
            return;
        }
        int previous = currentLyricIndex;
        currentLyricIndex = index;
        lyricWordCursor = -1;
        int primary = ThemeUtil.resolveColor(this, R.color.ui_text_primary);
        int secondary = ThemeUtil.resolveColor(this, R.color.ui_text_secondary);
        // 上一行可能被逐字的 span 上过色，切走时要把 span 清掉，
        // 否则 span 颜色优先级高于 setTextColor，旧行会一直亮着
        if (previous >= 0 && previous < lyricViews.size() && previous != index
                && previous < lyricData.size()) {
            lyricViews.get(previous).setText(lyricData.get(previous).text);
        }
        for (int i = 0; i < lyricViews.size(); i++) {
            TextView view = lyricViews.get(i);
            boolean current = i == index;
            view.setTextColor(current ? primary : secondary);
            view.setTypeface(lyricFont, current ? Typeface.BOLD : Typeface.NORMAL);
            view.setAlpha(current ? 1f : (lyricBlur ? 0.22f : 0.8f));
        }
        if (index < 0 || index >= lyricData.size()) return;
        if (tvLyric != null) tvLyric.setText(lyricData.get(index).text);
        // 桌面歌词 / 锁屏 / 蓝牙读的就是这一行；桌面歌词还会带上后面几句
        setCurrentLyricLine(lyricData.get(index).text, index);
        refreshWordHighlight(index, adjusted);
        if (!lyricBrowsing && currentPage == PAGE_LYRIC) {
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
    private void scrollLyricToCurrent(final boolean smooth) {
        if (lyricScroll == null || lyricData.isEmpty() || currentPage != PAGE_LYRIC) return;
        final int index = currentLyricIndex;
        if (index < 0 || index >= lyricViews.size()) {
            if (!smooth) lyricScroll.scrollTo(0, 0);
            return;
        }
        final TextView target = lyricViews.get(index);
        final boolean[] done = {false};
        final Runnable doScroll = new Runnable() {
            @Override
            public void run() {
                if (lyricScroll == null) return;
                int viewport = lyricScroll.getHeight();
                if (viewport <= 0 || target.getHeight() <= 0) return;
                done[0] = true;
                int y = target.getTop() + target.getHeight() / 2 - viewport / 2;
                if (y < 0) y = 0;
                if (smooth) lyricScroll.smoothScrollTo(0, y);
                else lyricScroll.scrollTo(0, y);
            }
        };
        if (lyricScroll.getHeight() > 0 && target.getHeight() > 0) {
            doScroll.run();
            return;
        }
        lyricScroll.getViewTreeObserver().addOnGlobalLayoutListener(
                new ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        if (lyricScroll == null) return;
                        ViewTreeObserver observer = lyricScroll.getViewTreeObserver();
                        if (observer.isAlive()) observer.removeOnGlobalLayoutListener(this);
                        if (done[0]) return;
                        if (lyricScroll.getHeight() <= 0 || target.getHeight() <= 0) return;
                        doScroll.run();
                    }
                });
        // 兜底：个别机型 GONE→VISIBLE 后不会立刻触发全局布局回调
        lyricScroll.post(doScroll);
    }

    /** 逐字上色：已唱的字用主色，没唱到的用次级色 */
    private void refreshWordHighlight(int index, long adjustedPositionMs) {
        if (!lyricWordByWord || index < 0 || index >= lyricData.size()
                || index >= lyricViews.size()) {
            return;
        }
        Lyric.Line line = lyricData.get(index);
        if (!line.hasWords()) return;
        int cursor = Lyric.wordIndexAt(line, adjustedPositionMs);
        if (cursor == lyricWordCursor) return;
        lyricWordCursor = cursor;

        TextView view = lyricViews.get(index);
        int sung = ThemeUtil.resolveColor(this, R.color.ui_text_primary);
        int pending = ThemeUtil.resolveColor(this, R.color.ui_text_secondary);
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
        view.setAlpha(cursor < 0 ? (lyricBlur ? 0.22f : 0.8f) : 1f);
    }

    /** 把逐字上色过的行还原成纯文本，否则 span 颜色会盖住后面设置的整行颜色 */
    private void clearLyricSpans() {
        for (int i = 0; i < lyricViews.size() && i < lyricData.size(); i++) {
            TextView view = lyricViews.get(i);
            if (view.getText() instanceof Spanned) {
                view.setText(lyricData.get(i).text);
            }
        }
        lyricWordCursor = -1;
    }

    /** 点某一行歌词：跳到那一行的时间点，并恢复自动跟随 */
    private void seekToLyricLine(int index) {
        if (index < 0 || index >= lyricData.size()) return;
        if (lyricCalibrating) exitLyricCalibration();
        long target = Math.max(0L, lyricData.get(index).timeMs + lyricOffsetMs);
        if (player != null) {
            player.seekTo(target);
            long duration = safeDuration();
            int progress = duration > 0 ? (int) (target * 1000 / duration) : 0;
            seekBar.setProgress(progress);
            if (lyricSeekBar != null) lyricSeekBar.setProgress(progress);
        }
        lyricBrowsing = false;
        lyricResumeHandler.removeCallbacks(lyricResumeRunnable);
        clearLyricSpans();
        currentLyricIndex = -2;
        updateLyricHighlight(target);
        scrollLyricToCurrent(true);
        startLyricTicker();
    }

    /** 手动拖过歌词：暂停自动跟随，停手 3 秒后再恢复 */
    private void onLyricScrollTouched() {
        lyricBrowsing = true;
        lyricResumeHandler.removeCallbacks(lyricResumeRunnable);
        // 校准模式下保持手动，别过几秒又被自动跟随拽回当前句
        if (lyricCalibrating) return;
        lyricResumeHandler.postDelayed(lyricResumeRunnable, 3000);
    }

    private final Runnable lyricResumeRunnable = new Runnable() {
        @Override
        public void run() {
            if (lyricCalibrating) return;
            lyricBrowsing = false;
            clearLyricSpans();
            currentLyricIndex = -2;
            updateLyricHighlight(player == null ? 0 : player.getCurrentPosition());
            // 拖拽期间 ticker 已经退出循环，这里重新拉起来
            startLyricTicker();
        }
    };

    /** 逐字高亮需要比进度条更快的刷新，只在歌词页 + 逐字开启 + 播放中才跑 */
    private void startLyricTicker() {
        lyricTickHandler.removeCallbacks(lyricTickRunnable);
        lyricTickHandler.post(lyricTickRunnable);
    }

    private void stopLyricTicker() {
        lyricTickHandler.removeCallbacks(lyricTickRunnable);
    }

    private final Runnable lyricTickRunnable = new Runnable() {
        @Override
        public void run() {
            if (currentPage != PAGE_LYRIC || player == null || !lyricWordByWord
                    || lyricBrowsing) {
                return;
            }
            updateLyricHighlight(Math.max(0, player.getCurrentPosition()));
            // 暂停时放慢，恢复播放后自动回到逐字节奏
            lyricTickHandler.postDelayed(this, player.isPlaying() ? 90 : 300);
        }
    };

    // ------------------------------------------------------------------ 歌词校准（左侧滑动）

    /**
     * 左侧「校」按钮：上下拖动虚辅助线到正在唱的那一句，再点一下按钮，
     * 把这一句的时间和当前播放位置对齐，整首歌词按这个差值整体平移。
     * 长按按钮清除本首歌的校准。
     */
    private void initLyricCalibrate() {
        if (lyricStage != null) {
            lyricStage.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                           int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    int h = bottom - top;
                    if (h <= 0) return;
                    if (!lyricCalibrating) lyricGuideY = h / 2;
                    else lyricGuideY = Math.max(0, Math.min(h - 1, lyricGuideY));
                    positionCalibrateViews();
                }
            });
        }
        if (btnLyricCalibrate != null) {
            btnLyricCalibrate.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    return handleLyricCalibrateTouch(event);
                }
            });
        }
        if (lyricScroll != null) {
            lyricScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                @Override
                public void onScrollChange(View v, int scrollX, int scrollY,
                                           int oldScrollX, int oldScrollY) {
                    // 校准中手动滚动歌词：辅助线不动，重新找它压到的那一句
                    if (lyricCalibrating && !lyricCalibrateDragging) {
                        lyricCalibrateAnchorPos = lyricPosition();
                        updateCalibrateCandidate(false);
                        showCalibrateHint();
                    }
                }
            });
        }
    }

    private boolean handleLyricCalibrateTouch(MotionEvent event) {
        if (lyricStage == null || btnLyricCalibrate == null) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lyricCalibrateDownRawY = (int) event.getRawY();
                lyricCalibrateMoved = false;
                lyricCalibrateDragging = false;
                lyricCalibrateLongPressFired = false;
                if (lyricGuideY <= 0 && lyricStage.getHeight() > 0) {
                    lyricGuideY = lyricStage.getHeight() / 2;
                }
                lyricCalibrateDownGuideY = lyricGuideY;
                lyricCalibrateHandler.postDelayed(lyricCalibrateLongPress, 600);
                btnLyricCalibrate.setPressed(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                int dy = (int) event.getRawY() - lyricCalibrateDownRawY;
                if (!lyricCalibrateDragging && Math.abs(dy) > dp(6)) {
                    lyricCalibrateDragging = true;
                    lyricCalibrateMoved = true;
                    lyricCalibrateHandler.removeCallbacks(lyricCalibrateLongPress);
                    if (!lyricCalibrating) enterLyricCalibration(false);
                }
                if (lyricCalibrateDragging) {
                    moveLyricGuideTo(lyricCalibrateDownGuideY + dy);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                lyricCalibrateHandler.removeCallbacks(lyricCalibrateLongPress);
                stopCalibrateAutoScroll();
                btnLyricCalibrate.setPressed(false);
                boolean wasDragging = lyricCalibrateDragging;
                lyricCalibrateDragging = false;
                if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) return true;
                if (lyricCalibrateLongPressFired) return true;
                if (wasDragging) {
                    // 拖到位先吸附到最近的一句，再点一下按钮才真正应用
                    lyricCalibrateAnchorPos = lyricPosition();
                    updateCalibrateCandidate(true);
                    showCalibrateHint();
                } else if (lyricCalibrating) {
                    applyLyricCalibration();
                } else {
                    if (lyricPosition() <= 0) {
                        toast(getString(R.string.music_lyric_calibrate_need_play));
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

    private final Runnable lyricCalibrateLongPress = new Runnable() {
        @Override
        public void run() {
            if (lyricCalibrateDragging || lyricCalibrateMoved) return;
            if (lyricOffsetMs == 0L && !lyricCalibrating) return;
            lyricCalibrateLongPressFired = true;
            resetLyricOffset();
        }
    };

    private final Runnable lyricCalibrateAutoScroll = new Runnable() {
        @Override
        public void run() {
            if (!lyricCalibrateDragging || !lyricCalibrating || lyricScroll == null) return;
            int dir = lyricCalibrateScrollDir;
            if (dir == 0) return;
            int before = lyricScroll.getScrollY();
            lyricScroll.scrollBy(0, dir * dp(6));
            if (lyricScroll.getScrollY() != before) {
                updateCalibrateCandidate(false);
                showCalibrateHint();
            }
            lyricCalibrateHandler.postDelayed(this, 16);
        }
    };

    private void enterLyricCalibration(boolean snapToCurrent) {
        if (lyricStage == null) return;
        lyricCalibrating = true;
        lyricBrowsing = true;
        lyricCalibrateAnchorPos = lyricPosition();
        lyricResumeHandler.removeCallbacks(lyricResumeRunnable);
        if (lyricGuideLine != null) lyricGuideLine.setVisibility(View.VISIBLE);
        if (tvLyricCalibrateHint != null) tvLyricCalibrateHint.setVisibility(View.VISIBLE);
        int h = lyricStage.getHeight();
        if (h <= 0) return;
        if (snapToCurrent) {
            int index = currentLyricIndex;
            if (index < 0) index = Lyric.indexAt(lyricData, lyricPosition() - lyricOffsetMs);
            if (index >= 0 && index < lyricViews.size() && lyricScroll != null) {
                View view = lyricViews.get(index);
                int center = view.getTop() + view.getHeight() / 2 - lyricScroll.getScrollY();
                lyricGuideY = Math.max(0, Math.min(h - 1, center));
            } else {
                lyricGuideY = h / 2;
            }
        } else if (lyricGuideY <= 0) {
            lyricGuideY = h / 2;
        }
        positionCalibrateViews();
        updateCalibrateCandidate(false);
        showCalibrateHint();
    }

    private void exitLyricCalibration() {
        boolean was = lyricCalibrating;
        lyricCalibrating = false;
        lyricCalibrateDragging = false;
        lyricCalibrateMoved = false;
        lyricCalibrateCandidate = -1;
        lyricCalibrateScrollDir = 0;
        lyricCalibrateHandler.removeCallbacks(lyricCalibrateAutoScroll);
        lyricCalibrateHandler.removeCallbacks(lyricCalibrateLongPress);
        if (lyricGuideLine != null) lyricGuideLine.setVisibility(View.GONE);
        if (tvLyricCalibrateHint != null) tvLyricCalibrateHint.setVisibility(View.GONE);
        if (lyricStage != null && lyricStage.getHeight() > 0) {
            lyricGuideY = lyricStage.getHeight() / 2;
            positionCalibrateViews();
        }
        if (was) {
            lyricBrowsing = false;
            lyricResumeHandler.removeCallbacks(lyricResumeRunnable);
            if (currentPage == PAGE_LYRIC) startLyricTicker();
        }
    }

    private void moveLyricGuideTo(int y) {
        if (lyricStage == null) return;
        int h = lyricStage.getHeight();
        if (h <= 0) return;
        if (y < 0) y = 0;
        if (y > h - 1) y = h - 1;
        lyricGuideY = y;
        lyricCalibrateAnchorPos = lyricPosition();
        positionCalibrateViews();
        updateCalibrateCandidate(false);
        updateAutoScrollDir(y, h);
        showCalibrateHint();
    }

    private void positionCalibrateViews() {
        if (lyricStage == null) return;
        int h = lyricStage.getHeight();
        if (h <= 0) return;
        if (lyricGuideLine != null) {
            int lineH = lyricGuideLine.getHeight();
            if (lineH <= 0) lineH = dp(2);
            int y = Math.max(0, Math.min(h - lineH, lyricGuideY - lineH / 2));
            lyricGuideLine.setTranslationY(y);
        }
        if (btnLyricCalibrate != null) {
            int btnH = btnLyricCalibrate.getHeight();
            if (btnH <= 0) btnH = dp(32);
            int y = Math.max(0, Math.min(h - btnH, lyricGuideY - btnH / 2));
            btnLyricCalibrate.setTranslationY(y);
        }
    }

    private void updateAutoScrollDir(int y, int h) {
        int edge = dp(64);
        int dir = 0;
        if (y < edge) dir = -1;
        else if (y > h - edge) dir = 1;
        if (dir != lyricCalibrateScrollDir) {
            lyricCalibrateScrollDir = dir;
            lyricCalibrateHandler.removeCallbacks(lyricCalibrateAutoScroll);
            if (dir != 0) lyricCalibrateHandler.post(lyricCalibrateAutoScroll);
        }
    }

    private void stopCalibrateAutoScroll() {
        lyricCalibrateScrollDir = 0;
        lyricCalibrateHandler.removeCallbacks(lyricCalibrateAutoScroll);
    }

    /** 找辅助线当前压着的歌词行（不在任何一行内就取最近的一行） */
    private void updateCalibrateCandidate(boolean snap) {
        lyricCalibrateCandidate = -1;
        if (lyricScroll == null || lyricViews.isEmpty() || lyricData.isEmpty()) return;
        int scrollY = lyricScroll.getScrollY();
        int best = -1;
        int bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < lyricViews.size() && i < lyricData.size(); i++) {
            View view = lyricViews.get(i);
            if (view.getHeight() <= 0) continue;
            int top = view.getTop() - scrollY;
            int bottom = view.getBottom() - scrollY;
            if (lyricGuideY >= top && lyricGuideY <= bottom) {
                best = i;
                bestDist = 0;
                break;
            }
            int center = (top + bottom) / 2;
            int dist = Math.abs(lyricGuideY - center);
            if (dist < bestDist) {
                bestDist = dist;
                best = i;
            }
        }
        lyricCalibrateCandidate = best;
        if (snap && best >= 0 && lyricStage != null) {
            View view = lyricViews.get(best);
            int center = view.getTop() + view.getHeight() / 2 - scrollY;
            int h = lyricStage.getHeight();
            lyricGuideY = Math.max(0, Math.min(Math.max(0, h - 1), center));
            positionCalibrateViews();
        }
    }

    private void showCalibrateHint() {
        if (tvLyricCalibrateHint == null) return;
        if (!lyricCalibrating) {
            tvLyricCalibrateHint.setVisibility(View.GONE);
            return;
        }
        tvLyricCalibrateHint.setVisibility(View.VISIBLE);
        if (lyricCalibrateCandidate < 0 || lyricCalibrateCandidate >= lyricData.size()) {
            tvLyricCalibrateHint.setText(R.string.music_lyric_calibrate_tip);
            return;
        }
        Lyric.Line line = lyricData.get(lyricCalibrateCandidate);
        long delta = lyricCalibrateAnchorPos - line.timeMs;
        tvLyricCalibrateHint.setText(getString(R.string.music_lyric_calibrate_candidate,
                line.text, lyricOffsetLabel(delta)));
    }

    private void applyLyricCalibration() {
        if (lyricCalibrateCandidate < 0 || lyricCalibrateCandidate >= lyricData.size()) {
            toast(getString(R.string.music_lyric_calibrate_tip));
            return;
        }
        long position = lyricCalibrateAnchorPos > 0 ? lyricCalibrateAnchorPos : lyricPosition();
        long offset = position - lyricData.get(lyricCalibrateCandidate).timeMs;
        if (offset > LYRIC_OFFSET_LIMIT_MS) offset = LYRIC_OFFSET_LIMIT_MS;
        if (offset < -LYRIC_OFFSET_LIMIT_MS) offset = -LYRIC_OFFSET_LIMIT_MS;
        if (Math.abs(offset) < 100) offset = 0L;
        lyricOffsetMs = offset;
        saveLyricOffset(lyricCacheKey, offset);
        exitLyricCalibration();
        lyricBrowsing = false;
        clearLyricSpans();
        currentLyricIndex = -2;
        lyricWordCursor = -1;
        updateLyricHighlight(position);
        startLyricTicker();
        toast(getString(R.string.music_lyric_calibrate_done, lyricOffsetLabel(offset)));
    }

    private void resetLyricOffset() {
        lyricOffsetMs = 0L;
        saveLyricOffset(lyricCacheKey, 0L);
        exitLyricCalibration();
        lyricBrowsing = false;
        clearLyricSpans();
        currentLyricIndex = -2;
        lyricWordCursor = -1;
        updateLyricHighlight(lyricPosition());
        startLyricTicker();
        toast(getString(R.string.music_lyric_calibrate_reset));
    }

    private long lyricPosition() {
        return player == null ? 0L : Math.max(0L, player.getCurrentPosition());
    }

    private String lyricOffsetLabel(long delta) {
        long abs = Math.abs(delta);
        if (abs < 100) return getString(R.string.music_lyric_offset_aligned);
        String seconds = String.format(Locale.US, "%.1f", abs / 1000f);
        return getString(delta < 0 ? R.string.music_lyric_offset_early
                : R.string.music_lyric_offset_late, seconds);
    }

    private long loadLyricOffset(String key) {
        if (TextUtils.isEmpty(key)) return 0L;
        return getSharedPreferences(PREF_LYRIC_OFFSET, MODE_PRIVATE).getLong(key, 0L);
    }

    private void saveLyricOffset(String key, long offsetMs) {
        if (TextUtils.isEmpty(key)) return;
        SharedPreferences.Editor editor =
                getSharedPreferences(PREF_LYRIC_OFFSET, MODE_PRIVATE).edit();
        if (offsetMs == 0L) editor.remove(key);
        else editor.putLong(key, offsetMs);
        editor.apply();
    }

    private String loadLyricSourcePref(String key) {
        if (TextUtils.isEmpty(key)) return "";
        return getSharedPreferences(PREF_LYRIC_SOURCE, MODE_PRIVATE).getString(key, "");
    }

    private void saveLyricSourcePref(String key, String platform) {
        if (TextUtils.isEmpty(key)) return;
        SharedPreferences.Editor editor =
                getSharedPreferences(PREF_LYRIC_SOURCE, MODE_PRIVATE).edit();
        if (TextUtils.isEmpty(platform)) editor.remove(key);
        else editor.putString(key, platform);
        editor.apply();
    }

    private float spToPx(float sp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp,
                getResources().getDisplayMetrics());
    }

    /**
     * 右下角「词」：从底部滑出的歌词设置抽屉。
     * 字体 / 字号 / 模糊，没有关闭按钮，点面板外自然收起。
     */
    private void showLyricConfigDialog() {
        final Dialog dialog = new Dialog(this);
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
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, fontNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        fontSpinner.setAdapter(adapter);
        int fontIndex = fontNames.indexOf(getSharedPreferences(PREF_LYRIC_CONFIG, MODE_PRIVATE)
                .getString("font", "系统默认"));
        fontSpinner.setSelection(Math.max(0, fontIndex));
        fontSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position < 0 || position >= fontFaces.size()) return;
                lyricFont = fontFaces.get(position);
                applyLyricStyle();
                saveLyricConfig();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        final SeekBar sizeBar = dialog.findViewById(R.id.sbLyricSize);
        sizeBar.setProgress(lyricSizeSp);
        sizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                lyricSizeSp = Math.max(8, progress);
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
        blurSwitch.setChecked(lyricBlur);
        blurSwitch.setOnCheckedChangeListener((button, checked) -> {
            lyricBlur = checked;
            currentLyricIndex = -2;
            updateLyricHighlight(player == null ? 0 : player.getCurrentPosition());
            saveLyricConfig();
        });

        SwitchCompat wordSwitch = dialog.findViewById(R.id.swLyricWord);
        TextView wordHint = dialog.findViewById(R.id.tvLyricWordHint);
        wordSwitch.setChecked(lyricWordByWord);
        wordHint.setText(wordHintText());
        wordSwitch.setOnCheckedChangeListener((button, checked) -> {
            lyricWordByWord = checked;
            wordHint.setText(wordHintText());
            currentLyricIndex = -2;
            lyricWordCursor = -1;
            renderLyricLines();
            updateLyricHighlight(player == null ? 0 : player.getCurrentPosition());
            if (checked) startLyricTicker();
            else stopLyricTicker();
            saveLyricConfig();
        });
        dialog.show();
    }

    /** 逐字开关下面那行说明：说清现在是真逐字还是估算出来的 */
    private String wordHintText() {
        if (!lyricWordByWord) return getString(R.string.music_lyric_word_hint_off);
        return getString(lyricHasRealWords
                ? R.string.music_lyric_word_hint_real
                : R.string.music_lyric_word_hint_guess);
    }

    private void loadLyricConfig() {
        SharedPreferences pref = getSharedPreferences(PREF_LYRIC_CONFIG, MODE_PRIVATE);
        lyricSizeSp = pref.getInt("size", 15);
        lyricBlur = pref.getBoolean("blur", true);
        lyricWordByWord = pref.getBoolean("word", true);
        String fontName = pref.getString("font", "系统默认");
        loadSystemFonts();
        int index = fontNames.indexOf(fontName);
        lyricFont = index >= 0 && index < fontFaces.size() ? fontFaces.get(index) : Typeface.DEFAULT;
        applyLyricStyle();
    }

    private void saveLyricConfig() {
        String name = fontNames.isEmpty() ? "系统默认" : fontNames.get(0);
        int index = fontFaces.indexOf(lyricFont);
        if (index >= 0 && index < fontNames.size()) name = fontNames.get(index);
        getSharedPreferences(PREF_LYRIC_CONFIG, MODE_PRIVATE).edit()
                .putString("font", name)
                .putInt("size", lyricSizeSp)
                .putBoolean("blur", lyricBlur)
                .putBoolean("word", lyricWordByWord)
                .apply();
    }

    /** 系统字体：/system/fonts 里的 ttf/otf，再加几个内置兜底 */
    private void loadSystemFonts() {
        if (!fontNames.isEmpty()) return;
        fontNames.add("系统默认");
        fontFaces.add(Typeface.DEFAULT);
        fontNames.add("系统等宽");
        fontFaces.add(Typeface.MONOSPACE);
        fontNames.add("系统衬线");
        fontFaces.add(Typeface.SERIF);
        File[] files = new File("/system/fonts").listFiles();
        if (files == null) return;
        Arrays.sort(files, (a, b) -> a.getName().compareTo(b.getName()));
        int added = 0;
        for (File file : files) {
            String name = file.getName();
            if (!name.endsWith(".ttf") && !name.endsWith(".otf")) continue;
            try {
                fontFaces.add(Typeface.createFromFile(file));
                fontNames.add(name.replaceAll("\\.(ttf|otf)$", ""));
                if (++added >= 30) break;
            } catch (Throwable ignored) {
            }
        }
    }

    /** 字体、字号改完统一刷一遍；模糊状态靠 currentLyricIndex 强制重算 */
    private void applyLyricStyle() {
        lyricLarge = lyricSizeSp >= 20;
        float size = spToPx(lyricSizeSp);
        if (tvLyric != null) {
            tvLyric.setTypeface(lyricFont, Typeface.BOLD);
            tvLyric.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        }
        if (tvFullLyric != null) {
            tvFullLyric.setTypeface(lyricFont);
            tvFullLyric.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        }
        for (TextView view : lyricViews) {
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            view.setTypeface(lyricFont);
        }
        currentLyricIndex = -2;
    }

    // ------------------------------------------------------------------ 我的

    private void initMine() {
        btnMineSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPage(PAGE_SETTINGS, true);
            }
        });
        // 个人信息卡 → 听歌画像
        findViewById(R.id.rowMineProfile).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                statsPeriod = MusicStats.PERIOD_YEAR;
                showPage(PAGE_MUSIC_STATS, true);
            }
        });
        btnMineImport.setOnClickListener(v -> toast(getString(R.string.mine_toast_soon)));
        btnMineAdd.setOnClickListener(v -> showCreatePlaylistSheet(null));
        btnMinePlaylistBatch.setOnClickListener(v -> openPlaylistBatchPage());
        tvMineSelfCount.setOnClickListener(v -> {
            minePlaylistTab = 0;
            buildMinePage();
        });
        tvMineCollectCount.setOnClickListener(v -> {
            minePlaylistTab = 1;
            buildMinePage();
        });
        findViewById(R.id.btnPlaylistBatchSelectAll).setOnClickListener(v ->
                toggleSelectAllPlaylists());
        findViewById(R.id.btnPlaylistBatchDone).setOnClickListener(v ->
                closePlaylistBatchPage());
        findViewById(R.id.btnPlaylistBatchDelete).setOnClickListener(v ->
                deleteSelectedPlaylists());

        btnMineFav.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openFavoritePage();
            }
        });
        btnMineRecent.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openRecentPage();
            }
        });
        btnMineLocal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openLocalPage();
            }
        });
        buildMinePage();
    }

    private void refreshMineTitle() {
        if (tvMineTitle != null) tvMineTitle.setText(LunarCalendarUtils.todayText());
    }

    private void buildMinePage() {
        if (minePlaylistContainer == null) return;
        List<MusicTrack> favorites = loadStored(PREF_FAV);
        List<MusicTrack> recent = loadStored(PREF_RECENT);

        ivMineAvatar.setLabel("M");
        ivMineAvatar.setCornerRadiusDp(24);
        // 外面只显示总听歌时长，画像详情点进去看
        if (tvMineListen != null) {
            tvMineListen.setText(getString(R.string.mine_listen_format,
                    PlayHistory.formatTotal(totalPlayedMs())));
        }
        bindMineStatStack(mineFavStack, favorites, getString(R.string.mine_fav));
        bindMineStatStack(mineRecentStack, recent, getString(R.string.mine_recent));
        bindMineStatStack(mineLocalStack, allTracks, getString(R.string.mine_local));
        tvMineFavCount.setText(getString(R.string.mine_fav) + " " + favorites.size());
        tvMineRecentCount.setText(getString(R.string.mine_recent) + " " + recent.size());
        tvMineLocalCount.setText(getString(R.string.mine_local) + " " + allTracks.size());

        List<CustomPlaylist> playlists = loadCustomPlaylists();
        List<MusicPlaylist> collected = loadStoredPlaylists(PREF_COLLECT_PLAYLISTS);
        tvMineSelfCount.setText(getString(R.string.mine_self_playlists_format, playlists.size()));
        tvMineCollectCount.setText(getString(R.string.mine_collect_playlists_format, collected.size()));
        setMinePlaylistTabStyle(tvMineSelfCount, minePlaylistTab == 0);
        setMinePlaylistTabStyle(tvMineCollectCount, minePlaylistTab == 1);
        btnMineAdd.setVisibility(minePlaylistTab == 0 ? View.VISIBLE : View.GONE);
        btnMinePlaylistBatch.setVisibility(minePlaylistTab == 0 ? View.VISIBLE : View.GONE);

        minePlaylistContainer.removeAllViews();
        if (minePlaylistTab == 0) {
            View newRow = getLayoutInflater().inflate(
                    R.layout.item_music_new_playlist_row, minePlaylistContainer, false);
            newRow.setOnClickListener(v -> showCreatePlaylistSheet(null));
            minePlaylistContainer.addView(newRow);
            for (CustomPlaylist playlist : playlists) {
                addMinePlaylistRow(playlist.name, playlist.tracks, playlist.name, playlist.id, playlist.cover);
            }
        } else {
            View moreRow = getLayoutInflater().inflate(
                    R.layout.item_music_new_playlist_row, minePlaylistContainer, false);
            ImageView icon = moreRow.findViewById(R.id.ivNewPlaylistIcon);
            if (icon != null) {
                icon.setImageResource(R.drawable.ic_music_heart);
                icon.setColorFilter(ThemeUtil.resolveColor(this, R.color.music_favorite_red));
            }
            TextView label = moreRow.findViewById(R.id.tvNewPlaylistName);
            if (label != null) label.setText(R.string.music_discover_more_playlists);
            moreRow.setOnClickListener(v -> openPlaylistListPage());
            minePlaylistContainer.addView(moreRow);
            for (MusicPlaylist playlist : collected) {
                minePlaylistContainer.addView(buildStoredPlaylistRow(minePlaylistContainer, playlist));
            }
        }
    }

    private void setMinePlaylistTabStyle(TextView tab, boolean active) {
        tab.setTextColor(ThemeUtil.resolveColor(this,
                active ? R.color.ui_accent : R.color.ui_text_tertiary));
        tab.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                getResources().getDimension(R.dimen.ts_20));
        tab.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void addMinePlaylistRow(String name, final List<MusicTrack> tracks,
                                    String coverLabel, final String playlistId, String playlistCover) {
        View row = getLayoutInflater().inflate(R.layout.item_music_playlist_row,
                minePlaylistContainer, false);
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
                .setText(getString(R.string.music_playlist_track_count, tracks.size()));
        MusicCoverView cover = row.findViewById(R.id.ivPlaylistCover);
        cover.setLabel(coverLabel);
        cover.setCornerRadiusDp(10);
        String minePlCover = !TextUtils.isEmpty(playlistCover)
                ? playlistCover : firstCoveredTrackCover(tracks);
        if (!TextUtils.isEmpty(minePlCover)) cover.setCoverUrl(minePlCover);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCustomPlaylistPage(playlistId);
            }
        });
        minePlaylistContainer.addView(row);
    }

    private void openStoredList(String title, List<MusicTrack> tracks) {
        if (tracks == null || tracks.isEmpty()) {
            toast(getString(R.string.music_playlist_empty));
            return;
        }
        // 列表面板在首页里，从「我的」点进来得先把首页显示出来
        showPage(PAGE_HOME, false);
        showListPanel(title);
        renderTrackList(new ArrayList<>(tracks));
    }

    // ------------------------------------------------------------------ 自建歌单独立页

    private void initPlaylistDetailPage() {
        findViewById(R.id.btnPltBack).setOnClickListener(v -> showPage(playlistOriginPage, true));
        findViewById(R.id.btnPltShare).setOnClickListener(v ->
                toast(getString(R.string.mine_toast_soon)));
        findViewById(R.id.btnPltSearch).setOnClickListener(v ->
                openSearchPage(SEARCH_SCOPE_PLAYLIST, currentPlaylistId, ""));
        findViewById(R.id.btnPltMenu).setOnClickListener(v -> showPlaylistMenuSheet());
        ivPltBigCover.setOnClickListener(v -> showPlaylistCoverSheet());
        findViewById(R.id.btnPltPlay).setOnClickListener(v -> {
            List<MusicTrack> tracks = playlistTracks(currentPlaylistId);
            if (tracks.isEmpty()) toast(getString(R.string.music_playlist_empty));
            else playCollection(tracks, 0);
        });
        findViewById(R.id.btnPltBatch).setOnClickListener(v -> {
            CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), currentPlaylistId);
            if (playlist == null) return;
            openBatchPage(PAGE_CUSTOM_PLAYLIST, playlistTracks(currentPlaylistId),
                    playlist.name, currentPlaylistId);
        });
    }

    private void openCustomPlaylistPage(String id) {
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), id);
        if (playlist == null) {
            toast(getString(R.string.music_playlist_empty));
            return;
        }
        currentPlaylistId = id;
        playlistOriginPage = currentPage == PAGE_CUSTOM_PLAYLIST ? PAGE_MINE : currentPage;
        showPage(PAGE_CUSTOM_PLAYLIST, true);
        buildPlaylistDetailPage();
    }

    private List<MusicTrack> playlistTracks(String id) {
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), id);
        List<MusicTrack> tracks = playlist == null
                ? new ArrayList<>() : new ArrayList<>(playlist.tracks);
        boolean byName = getSharedPreferences(PREF_PL_SORT, MODE_PRIVATE).getInt(id, 0) == 1;
        if (byName) Collections.sort(tracks, (a, b) -> a.title.compareTo(b.title));
        return tracks;
    }

    private void buildPlaylistDetailPage() {
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), currentPlaylistId);
        if (playlist == null) return;
        tvPltTitle.setText(playlist.name);
        tvPltCountLine.setText(getString(R.string.music_playlist_track_count, playlist.tracks.size()));
        ivPltBigCover.setLabel(playlist.name);
        ivPltBigCover.setCornerRadiusDp(20);
        ivPltBigCover.setContentDescription(getString(R.string.music_playlist_cover));
        String pltCover = !TextUtils.isEmpty(playlist.cover) ? playlist.cover
                : firstCoveredTrackCover(playlist.tracks);
        if (TextUtils.isEmpty(pltCover)) ivPltBigCover.setCover(null);
        else ivPltBigCover.setCoverUrl(pltCover);

        List<MusicTrack> tracks = playlistTracks(currentPlaylistId);
        pltTrackList.removeAllViews();
        if (tracks.isEmpty()) {
            pltTrackList.addView(buildEmptyHint(getString(R.string.music_playlist_empty)));
            return;
        }
        for (int i = 0; i < tracks.size(); i++) {
            pltTrackList.addView(inflateCollectionRow(pltTrackList, tracks.get(i), i,
                    tracks, PAGE_CUSTOM_PLAYLIST, currentPlaylistId));
        }
    }

    private void showPlaylistMenuSheet() {
        final Dialog dialog = showBottomSheet(R.layout.music_playlist_menu_sheet);
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), currentPlaylistId);
        if (playlist == null) {
            dialog.dismiss();
            return;
        }
        ((TextView) dialog.findViewById(R.id.tvPltMenuTitle)).setText(playlist.name);
        final TextView sort = dialog.findViewById(R.id.btnPltMenuSort);
        final boolean byName = getSharedPreferences(PREF_PL_SORT, MODE_PRIVATE)
                .getInt(currentPlaylistId, 0) == 1;
        sort.setText(byName ? R.string.music_menu_sort_default : R.string.music_menu_sort_name);
        dialog.findViewById(R.id.pltMenuScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnPltMenuClose).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnPltMenuAddRecent).setOnClickListener(v -> {
            dialog.dismiss();
            openAddFromRecentPage(PAGE_CUSTOM_PLAYLIST, currentPlaylistId);
        });
        sort.setOnClickListener(v -> {
            getSharedPreferences(PREF_PL_SORT, MODE_PRIVATE).edit()
                    .putInt(currentPlaylistId, byName ? 0 : 1).apply();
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
    private void showPlaylistCoverSheet() {
        final CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), currentPlaylistId);
        if (playlist == null) return;
        final Dialog dialog = showBottomSheet(R.layout.music_playlist_cover_sheet);
        dialog.findViewById(R.id.pltCoverScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnPltCoverClose).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnPltCoverUpload).setOnClickListener(v -> {
            dialog.dismiss();
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(Intent.createChooser(
                        pick, getString(R.string.music_playlist_cover_upload)),
                        REQUEST_PICK_PLAYLIST_COVER);
            } catch (Throwable ignored) {
                toast(getString(R.string.music_playlist_cover_failed));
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
                    View view = getLayoutInflater().inflate(R.layout.item_music_cover_pick, parent, false);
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
        }
    }

    private void setCustomPlaylistCover(String cover) {
        List<CustomPlaylist> all = loadCustomPlaylists();
        CustomPlaylist target = findCustomPlaylist(all, currentPlaylistId);
        if (target == null) return;
        target.cover = cover == null ? "" : cover;
        saveCustomPlaylists(all);
        buildMinePage();
        buildPlaylistDetailPage();
        toast(getString(R.string.music_playlist_cover_saved));
    }

    /** 把相册选中的图片居中裁剪并压缩到 512×512，保存到应用自有目录，返回绝对路径 */
    private String saveAlbumCoverToLocal(Uri uri, String playlistId) {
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
            in = getContentResolver().openInputStream(uri);
            if (in == null) return null;
            BitmapFactory.decodeStream(in, null, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            int minSide = Math.min(bounds.outWidth, bounds.outHeight);
            while (minSide / sample > 1024) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            try { in.close(); } catch (Throwable ignored) {}
            in = getContentResolver().openInputStream(uri);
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

    private void showRenamePlaylistDialog() {
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), currentPlaylistId);
        if (playlist == null) return;
        final EditText input = new EditText(this);
        input.setHint(R.string.music_playlist_rename_hint);
        input.setText(playlist.name);
        input.setPadding(dp(20), dp(12), dp(20), dp(12));
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.music_playlist_rename)
                .setView(input)
                .setPositiveButton(R.string.music_confirm, (dialog, which) -> {
                    String name = input.getText() == null ? "" : input.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) return;
                    List<CustomPlaylist> all = loadCustomPlaylists();
                    CustomPlaylist target = findCustomPlaylist(all, currentPlaylistId);
                    if (target == null) return;
                    target.name = name;
                    saveCustomPlaylists(all);
                    buildMinePage();
                    buildPlaylistDetailPage();
                })
                .setNegativeButton(R.string.music_cancel, null)
                .show();
    }

    private void showDeletePlaylistDialog() {
        CustomPlaylist playlist = findCustomPlaylist(loadCustomPlaylists(), currentPlaylistId);
        if (playlist == null) return;
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.music_playlist_delete)
                .setMessage(getString(R.string.music_playlist_delete_confirm, playlist.name))
                .setPositiveButton(R.string.music_confirm, (dialog, which) -> {
                    List<CustomPlaylist> all = loadCustomPlaylists();
                    CustomPlaylist target = findCustomPlaylist(all, currentPlaylistId);
                    if (target != null) all.remove(target);
                    saveCustomPlaylists(all);
                    buildMinePage();
                    showPage(PAGE_MINE, true);
                })
                .setNegativeButton(R.string.music_cancel, null)
                .show();
    }

    // ------------------------------------------------------------------ 收藏详情（首页推荐卡 / 平台歌单共用）

    private void initCollectionDetailPage() {
        findViewById(R.id.btnColBack).setOnClickListener(v -> showPage(collectionReturnPage, true));
        findViewById(R.id.btnColShare).setOnClickListener(v ->
                toast(getString(R.string.mine_toast_soon)));
        findViewById(R.id.btnColPlay).setOnClickListener(v -> {
            if (collectionOrigin == COLLECTION_PLAYLIST && collectionPlaylist != null) {
                addRecentPlaylist(collectionPlaylist);
            }
            playCollection(collectionTracks, 0);
        });
        findViewById(R.id.btnColSearch).setOnClickListener(v ->
                openSearchPage(SEARCH_SCOPE_COLLECTION, "", ""));
        findViewById(R.id.btnColFavorite).setOnClickListener(v ->
                toggleCollectedPlaylist(collectionPlaylist));
        // 远程歌单右上角是刷新键；首页轮播图的本地汇总歌单没有右上角按钮
        findViewById(R.id.btnColMenu).setOnClickListener(v -> reloadCollection());
    }

    private String collectionSortKey() {
        return collectionTitle + "_" + collectionOrigin;
    }

    private void sortCollectionTracks() {
        boolean byName = getSharedPreferences(PREF_COL_SORT, MODE_PRIVATE)
                .getInt(collectionSortKey(), 0) == 1;
        if (byName && collectionTracks.size() > 1) {
            Collections.sort(collectionTracks, (a, b) -> a.title.compareTo(b.title));
        }
    }

    /** 重新拉取当前远程歌单的歌曲（右上角刷新键） */
    private void reloadCollection() {
        if (collectionOrigin != COLLECTION_PLAYLIST || collectionPlaylist == null) return;
        final int token = ++collectionLoadToken;
        collectionLoading = true;
        PlatformApi.playlistSongs(collectionPlaylist, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                if (token != collectionLoadToken || isFinishing()) return;
                collectionLoading = false;
                collectionTracks.clear();
                if (songs != null) collectionTracks.addAll(songs);
                sortCollectionTracks();
                ensureCollectionCoverFromTracks();
                buildCollectionDetailPage();
                toast(getString(R.string.music_playlist_refreshed));
            }

            @Override
            public void onError(String message) {
                if (token != collectionLoadToken || isFinishing()) return;
                collectionLoading = false;
                buildCollectionDetailPage();
                toast(getString(R.string.music_list_failed,
                        TextUtils.isEmpty(message) ? "请求失败" : message));
            }
        });
    }

    /** 首页推荐卡：直接带着随机 30 首进类「喜欢」详情页 */
    private void openCuratedCollection(String title, String subtitle, List<MusicTrack> tracks) {
        collectionOrigin = COLLECTION_CURATED;
        collectionReturnPage = currentPage;
        collectionTitle = title;
        collectionSubtitle = subtitle;
        collectionCover = firstCoveredTrackCover(tracks);
        collectionAuthor = "我";
        collectionPlaylist = null;
        collectionTracks.clear();
        if (tracks != null) collectionTracks.addAll(tracks);
        collectionLoading = false;
        collectionLoadToken++;
        sortCollectionTracks();
        showPage(PAGE_COLLECTION_DETAIL, true);
        buildCollectionDetailPage();
    }

    /** 平台歌单：进入详情页后拉取全部歌曲（不截取 30 首） */
    // ------------------------------------------------------------------ 全部歌单列表页

    /** 首页第三行右侧箭头 / 我的页「发现更多歌单」：第一级展示五个平台，可切网格或列表 */
    private void openPlaylistListPage() {
        boolean entering = currentPage != PAGE_PLAYLIST_LIST;
        if (entering) playlistListReturnPage = currentPage;
        if (entering && plSelectedPlatform != null) {
            exitPlPlatform();
        }
        showPage(PAGE_PLAYLIST_LIST, true);
        if (plSelectedPlatform == null) {
            plLastRenderKey = null;
            applyPlaylistFilter();
        }
        updatePlViewToggleIcon();
    }

    private void initPlaylistListPage() {
        findViewById(R.id.btnPlBack).setOnClickListener(v -> onBackPressed());
        plPageScroll = findViewById(R.id.plPageScroll);
        btnPlViewToggle = findViewById(R.id.btnPlViewToggle);
        btnPlLoadMore = findViewById(R.id.btnPlLoadMore);
        plSearchBox = findViewById(R.id.plSearchBox);
        etPlSearch = findViewById(R.id.etPlSearch);
        btnPlSearchClear = findViewById(R.id.btnPlSearchClear);
        btnPlSearch = findViewById(R.id.btnPlSearch);
        btnPlSearchCancel = findViewById(R.id.btnPlSearchCancel);
        tvPlPageTitle = findViewById(R.id.tvPlPageTitle);

        btnPlViewToggle.setBackground(GlassSurface.circle(this));
        com.github.tvbox.osc.util.MotionCompat.attachPressScale(btnPlViewToggle);
        btnPlSearch.setBackground(GlassSurface.circle(this));
        btnPlLoadMore.setBackground(GlassSurface.chip(this, false));
        btnPlViewToggle.setOnClickListener(v -> {
            boolean onPlatform = plSelectedPlatform == null;
            boolean next = !(onPlatform ? isPlPlatformGrid() : isPlSongGrid());
            saveSetting(onPlatform ? PREF_PL_PLATFORM_GRID : PREF_PL_SONG_GRID, next);
            plLastRenderKey = null;
            applyPlaylistFilter();
        });
        btnPlLoadMore.setOnClickListener(v -> loadPlatformPlaylists(true));
        updatePlViewToggleIcon();

        btnPlSearch.setOnClickListener(v -> {
            if (plSearchOpen) closePlaylistSearch();
            else openPlaylistSearch();
        });
        btnPlSearchCancel.setOnClickListener(v -> closePlaylistSearch());
        btnPlSearchClear.setOnClickListener(v -> {
            etPlSearch.setText("");
            applyPlaylistFilter();
        });
        etPlSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                btnPlSearchClear.setVisibility(
                        e.length() > 0 ? View.VISIBLE : View.GONE);
                applyPlaylistFilter();
            }
        });
        etPlSearch.setOnEditorActionListener((v, actionId, event) -> {
            hideKeyboard();
            etPlSearch.clearFocus();
            return true;
        });
    }

    private boolean isPlPlatformGrid() {
        return getSetting(PREF_PL_PLATFORM_GRID, true);
    }

    private boolean isPlSongGrid() {
        return getSetting(PREF_PL_SONG_GRID, true);
    }

    private void updatePlViewToggleIcon() {
        if (btnPlViewToggle == null) return;
        boolean grid = plSelectedPlatform == null ? isPlPlatformGrid() : isPlSongGrid();
        btnPlViewToggle.setImageResource(grid ? R.drawable.ic_view_grid : R.drawable.ic_view_list);
        btnPlViewToggle.setColorFilter(ThemeUtil.resolveColor(this, R.color.ui_text_secondary));
    }

    /**
     * 点放大镜展开搜索：搜索框固定占满标题区（weight=1），只做 alpha + translationX 硬件动画，
     * 不再逐帧改 layoutParams 宽度触发整行 requestLayout；键盘延后 90ms 弹出，避开首段动画帧。
     */
    private void openPlaylistSearch() {
        if (plSearchOpen || plSearchBox == null) return;
        plSearchOpen = true;
        plSearchBox.animate().cancel();
        tvPlPageTitle.animate().cancel();
        tvPlPageTitle.setVisibility(View.GONE);
        btnPlSearch.setVisibility(View.GONE);
        btnPlSearchCancel.setVisibility(View.VISIBLE);
        btnPlSearchCancel.setAlpha(1f);

        plSearchBox.setVisibility(View.VISIBLE);
        plSearchBox.setAlpha(0f);
        plSearchBox.setTranslationX(dp(40));
        plSearchBox.animate().alpha(1f).translationX(0f).setDuration(200)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();

        plSearchBox.removeCallbacks(showPlKeyboardRunnable);
        plSearchBox.postDelayed(showPlKeyboardRunnable, 90);
    }

    /** 收起搜索（右上角取消按钮 / 放大镜 / 返回键共用）：淡出并右滑，动画结束再切显隐，避免布局抖动 */
    private void closePlaylistSearch() {
        if (!plSearchOpen || plSearchBox == null) return;
        plSearchOpen = false;
        plSearchBox.removeCallbacks(showPlKeyboardRunnable);
        hideKeyboard();
        etPlSearch.clearFocus();
        etPlSearch.setText("");
        btnPlSearchClear.setVisibility(View.GONE);

        btnPlSearchCancel.setVisibility(View.GONE);
        btnPlSearch.setVisibility(View.VISIBLE);
        plSearchBox.animate().cancel();
        plSearchBox.animate().alpha(0f).translationX(dp(36)).setDuration(160)
                .withEndAction(() -> {
                    if (plSearchOpen) return;
                    plSearchBox.setVisibility(View.GONE);
                    plSearchBox.setAlpha(1f);
                    plSearchBox.setTranslationX(0f);
                }).start();
        tvPlPageTitle.setAlpha(0f);
        tvPlPageTitle.setVisibility(View.VISIBLE);
        tvPlPageTitle.animate().alpha(1f).setDuration(180).start();
        // setText("") 非空时已触发一次过滤，这里兜底原本就为空的情况；applyPlaylistFilter 内部按 key 去重
        applyPlaylistFilter();
    }

    /** 关键词过滤：平台级匹配平台名/英文名，歌单级匹配歌单名、作者、平台名 */
    private void applyPlaylistFilter() {
        if (plPageContainer == null) return;
        String keyword = etPlSearch == null || etPlSearch.getText() == null
                ? "" : etPlSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        String renderKey = (plSelectedPlatform == null ? "PF" : plSelectedPlatform)
                + (plSelectedPlatform == null ? isPlPlatformGrid() : isPlSongGrid()) + "|" + keyword;
        if (renderKey.equals(plLastRenderKey)) {
            updatePlLoadMoreButton();
            return;
        }
        plLastRenderKey = renderKey;
        if (plSelectedPlatform == null) {
            List<String> all = browsePlatforms();
            if (keyword.isEmpty()) {
                buildPlatformListContent(all);
                return;
            }
            List<String> hits = new ArrayList<>();
            for (String platform : all) {
                if (matches(PlatformApi.displayName(platform), keyword)
                        || matches(PlatformApi.displayNameEn(platform), keyword)
                        || matches(platform, keyword)) {
                    hits.add(platform);
                }
            }
            buildPlatformListContent(hits);
            return;
        }
        List<MusicPlaylist> hits = new ArrayList<>();
        for (MusicPlaylist playlist : plPlatformPlaylists) {
            if (keyword.isEmpty() || matches(playlist.name, keyword)
                    || matches(playlist.author, keyword)
                    || matches(PlatformApi.displayName(playlist.platform), keyword)) {
                hits.add(playlist);
            }
        }
        if (!keyword.isEmpty() && hits.isEmpty()) {
            updatePlViewToggleIcon();
            btnPlLoadMore.setVisibility(View.GONE);
            plPageContainer.removeAllViews();
            tvPlPageCount.setText(getString(R.string.music_playlist_search_none, keyword));
            return;
        }
        buildPlaylistListContent(hits);
    }

    // ------------------------------------------------------------------ 第一级：平台列表（网格/列表）

    private void buildPlatformListContent(List<String> platforms) {
        if (plPageContainer == null) return;
        plPageContainer.removeAllViews();
        btnPlLoadMore.setVisibility(View.GONE);
        tvPlPageTitle.setText(R.string.music_section_playlist);
        etPlSearch.setHint(R.string.music_platform_search_hint);
        updatePlViewToggleIcon();
        if (platforms == null || platforms.isEmpty()) {
            String kw = etPlSearch.getText() == null ? "" : etPlSearch.getText().toString().trim();
            tvPlPageCount.setText(kw.isEmpty() ? "" : getString(R.string.music_platform_search_none, kw));
            return;
        }
        tvPlPageCount.setText(getString(R.string.music_platform_count_hint, platforms.size()));
        if (isPlPlatformGrid()) {
            LinearLayout row = null;
            for (int i = 0; i < platforms.size(); i++) {
                boolean leftColumn = i % 2 == 0;
                if (leftColumn) {
                    row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    rowLp.bottomMargin = dp(12);
                    row.setLayoutParams(rowLp);
                    plPageContainer.addView(row);
                }
                View card = buildPlatformCard(platforms.get(i), true);
                card.setLayoutParams(gridCellParams(leftColumn));
                row.addView(card);
                if (leftColumn && i == platforms.size() - 1) {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
                }
            }
        } else {
            for (String platform : platforms) {
                View row = buildPlatformCard(platform, false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(10);
                row.setLayoutParams(lp);
                plPageContainer.addView(row);
            }
        }
    }

    private View buildPlatformCard(final String platform, boolean grid) {
        View card = getLayoutInflater().inflate(
                grid ? R.layout.item_music_platform_grid : R.layout.item_music_platform_row,
                plPageContainer, false);
        card.setBackground(grid ? GlassSurface.card(this) : GlassSurface.listRow(this, false));
        com.github.tvbox.osc.util.MotionCompat.attachPressScale(card);
        ((ImageView) card.findViewById(R.id.ivPfIcon))
                .setImageResource(platformIconRes(platform));
        ((TextView) card.findViewById(R.id.tvPfName)).setText(PlatformApi.displayName(platform));
        ((TextView) card.findViewById(R.id.tvPfSub)).setText(PlatformApi.displayNameEn(platform));
        card.setContentDescription(PlatformApi.displayName(platform));
        card.setOnClickListener(v -> enterPlPlatform(platform));
        return card;
    }

    private static int platformIconRes(String platform) {
        if (PlatformApi.KG.equals(platform)) return R.drawable.ic_music_pf_kg;
        if (PlatformApi.KW.equals(platform)) return R.drawable.ic_music_pf_kw;
        if (PlatformApi.TX.equals(platform)) return R.drawable.ic_music_pf_tx;
        if (PlatformApi.WY.equals(platform)) return R.drawable.ic_music_pf_wy;
        return R.drawable.ic_music_pf_mg;
    }

    // ------------------------------------------------------------------ 第二级：某平台歌单（网格/列表 + 分页）

    private void enterPlPlatform(String platform) {
        if (platform == null || TextUtils.isEmpty(platform)) return;
        plSelectedPlatform = platform;
        ++plPageLoadToken;
        plLoadingMore = false;
        plPlatformPlaylists.clear();

        List<MusicPlaylist> cached = plListCache.get(platform);
        Integer cachedPage = plPageCache.get(platform);
        Boolean cachedMore = plHasMoreCache.get(platform);
        plPageNum = cachedPage == null ? 0 : cachedPage;
        plHasMore = cachedMore == null || cachedMore;
        if (cached != null && !cached.isEmpty()) {
            plPlatformPlaylists.addAll(cached);
        } else {
            plPageNum = 0;
            plHasMore = true;
        }

        plLastRenderKey = null;
        if (plSearchOpen) closePlaylistSearch();
        else etPlSearch.setText("");
        etPlSearch.clearFocus();
        applyPlaylistFilter();
        scrollPlPageToTop();
        if (plPlatformPlaylists.isEmpty()) {
            loadPlatformPlaylists(false);
        } else {
            updatePlLoadMoreButton();
        }
    }

    private void exitPlPlatform() {
        plSelectedPlatform = null;
        ++plPageLoadToken;
        plLoadingMore = false;
        plPlatformPlaylists.clear();
        plLastRenderKey = null;
        if (plSearchOpen) closePlaylistSearch();
        else etPlSearch.setText("");
        etPlSearch.clearFocus();
        applyPlaylistFilter();
        scrollPlPageToTop();
    }

    private void scrollPlPageToTop() {
        if (plPageScroll != null) plPageScroll.scrollTo(0, 0);
    }

    private void loadPlatformPlaylists(boolean append) {
        final String platform = plSelectedPlatform;
        if (platform == null || plPageContainer == null) return;
        if (append && (plLoadingMore || !plHasMore)) return;
        final int page = append ? plPageNum + 1 : 1;
        final int token = append ? plPageLoadToken : ++plPageLoadToken;
        plLoadingMore = true;
        updatePlLoadMoreButton();
        if (!append && plPlatformPlaylists.isEmpty()) {
            plLastRenderKey = null;
            applyPlaylistFilter();
        }
        PlatformApi.playlists(platform, page, PL_PAGE_SIZE, new PlatformApi.PlaylistCallback() {
            @Override
            public void onResult(List<MusicPlaylist> playlists) {
                if (isFinishing() || token != plPageLoadToken
                        || !platform.equals(plSelectedPlatform)) return;
                plLoadingMore = false;
                if (!append) plPlatformPlaylists.clear();
                if (playlists != null) {
                    for (MusicPlaylist item : playlists) {
                        if (item == null || containsPlaylist(plPlatformPlaylists, item.id)) continue;
                        plPlatformPlaylists.add(item);
                    }
                }
                plPageNum = page;
                plHasMore = playlists != null && !playlists.isEmpty() && page < 30;
                plListCache.put(platform, new ArrayList<>(plPlatformPlaylists));
                plPageCache.put(platform, plPageNum);
                plHasMoreCache.put(platform, plHasMore);
                plLastRenderKey = null;
                applyPlaylistFilter();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || token != plPageLoadToken
                        || !platform.equals(plSelectedPlatform)) return;
                plLoadingMore = false;
                if (!append && plPlatformPlaylists.isEmpty()) {
                    plLastRenderKey = null;
                    applyPlaylistFilter();
                }
                updatePlLoadMoreButton();
                toast(getString(R.string.music_list_failed,
                        TextUtils.isEmpty(message) ? "请求失败" : message));
            }
        });
    }

    private static boolean containsPlaylist(List<MusicPlaylist> list, String id) {
        if (TextUtils.isEmpty(id)) return false;
        for (MusicPlaylist item : list) {
            if (item != null && id.equals(item.id)) return true;
        }
        return false;
    }

    private void updatePlLoadMoreButton() {
        if (btnPlLoadMore == null) return;
        String keyword = etPlSearch == null || etPlSearch.getText() == null
                ? "" : etPlSearch.getText().toString().trim();
        boolean show = plSelectedPlatform != null && plHasMore && keyword.isEmpty()
                && !plPlatformPlaylists.isEmpty();
        btnPlLoadMore.setVisibility(show ? View.VISIBLE : View.GONE);
        btnPlLoadMore.setEnabled(!plLoadingMore);
        btnPlLoadMore.setText(plLoadingMore ? R.string.music_loading : R.string.music_load_more);
        btnPlLoadMore.setAlpha(plLoadingMore ? 0.65f : 1f);
    }

    private void buildPlaylistListContent(List<MusicPlaylist> items) {
        plPageContainer.removeAllViews();
        tvPlPageTitle.setText(PlatformApi.displayName(plSelectedPlatform));
        etPlSearch.setHint(R.string.music_playlist_search_hint);
        updatePlViewToggleIcon();
        if (items == null || items.isEmpty()) {
            tvPlPageCount.setText("");
            if (plLoadingMore) {
                tvPlPageCount.setText(getString(R.string.music_playlist_all_loading));
            } else {
                plPageContainer.addView(buildEmptyHint(getString(R.string.music_playlist_all_empty)));
            }
            updatePlLoadMoreButton();
            return;
        }
        tvPlPageCount.setText(getString(R.string.music_platform_pl_count, items.size()));
        if (isPlSongGrid()) {
            LinearLayout row = null;
            for (int i = 0; i < items.size(); i++) {
                boolean leftColumn = i % 2 == 0;
                if (leftColumn) {
                    row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
                    rowLp.bottomMargin = dp(10);
                    row.setLayoutParams(rowLp);
                    plPageContainer.addView(row);
                }
                View card = buildPlaylistGridCard(items.get(i));
                card.setLayoutParams(gridCellParams(leftColumn));
                row.addView(card);
                if (leftColumn && i == items.size() - 1) {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
                }
            }
        } else {
            for (MusicPlaylist playlist : items) {
                View row = buildPlaylistRowCard(playlist);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(8);
                row.setLayoutParams(lp);
                plPageContainer.addView(row);
            }
        }
        updatePlLoadMoreButton();
    }

    private LinearLayout.LayoutParams gridCellParams(boolean leftColumn) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMarginEnd(leftColumn ? dp(10) : 0);
        return lp;
    }

    private View buildPlaylistGridCard(final MusicPlaylist playlist) {
        View card = getLayoutInflater().inflate(R.layout.item_music_playlist_grid,
                plPageContainer, false);
        card.setBackground(GlassSurface.card(this));
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        MusicCoverView cover = card.findViewById(R.id.ivPlCardCover);
        cover.setLabel(playlist.name);
        cover.setCornerRadiusDp(12);
        if (!TextUtils.isEmpty(playlist.cover)) cover.setCoverUrl(playlist.cover);
        ((TextView) card.findViewById(R.id.tvPlCardName)).setText(playlist.name);

        String meta = playlist.total > 0
                ? getString(R.string.music_playlist_track_count, playlist.total)
                : (TextUtils.isEmpty(playlist.author) ? "" : playlist.author);
        ((TextView) card.findViewById(R.id.tvPlCardMeta)).setText(meta);
        card.setOnClickListener(v -> openPlatformCollection(playlist));
        return card;
    }

    private View buildPlaylistRowCard(final MusicPlaylist playlist) {
        View row = getLayoutInflater().inflate(R.layout.item_music_playlist_row,
                plPageContainer, false);
        row.setBackground(GlassSurface.listRow(this, false));
        MusicCoverView cover = row.findViewById(R.id.ivPlaylistCover);
        cover.setLabel(playlist.name);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(playlist.cover)) cover.setCoverUrl(playlist.cover);
        ((TextView) row.findViewById(R.id.tvPlaylistName)).setText(playlist.name);
        String meta = playlist.total > 0
                ? getString(R.string.music_playlist_track_count, playlist.total)
                : "";
        if (!TextUtils.isEmpty(playlist.author)) {
            meta = meta.isEmpty() ? playlist.author : meta + " · " + playlist.author;
        }
        ((TextView) row.findViewById(R.id.tvPlaylistCount)).setText(meta);
        row.setOnClickListener(v -> openPlatformCollection(playlist));
        return row;
    }

    /** 无封面歌单回退：取曲目里第一个真正有封面的歌曲封面（跳过前几首本身也没封面的情况） */
    private static String firstCoveredTrackCover(List<MusicTrack> tracks) {
        if (tracks != null) {
            for (MusicTrack track : tracks) {
                if (track != null && !TextUtils.isEmpty(track.cover)) return track.cover;
            }
        }
        return "";
    }

    /** 歌单本身无封面时，用第一个有封面歌曲的封面补大封面并回填本地空封面记录 */
    private void ensureCollectionCoverFromTracks() {
        if (!TextUtils.isEmpty(collectionCover)) return;
        String firstCover = firstCoveredTrackCover(collectionTracks);
        if (TextUtils.isEmpty(firstCover)) return;
        collectionCover = firstCover;
        if (collectionPlaylist != null) {
            collectionPlaylist = new MusicPlaylist(collectionPlaylist.platform, collectionPlaylist.id,
                    collectionPlaylist.name, firstCover, collectionPlaylist.author,
                    collectionPlaylist.total, collectionPlaylist.playCount);
            backfillStoredPlaylistCover(PREF_COLLECT_PLAYLISTS, collectionPlaylist);
            backfillStoredPlaylistCover(PREF_RECENT_PLAYLISTS, collectionPlaylist);
        }
    }

    private void backfillStoredPlaylistCover(String prefName, MusicPlaylist playlist) {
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

    private void openPlatformCollection(MusicPlaylist playlist) {
        if (playlist == null) return;
        collectionOrigin = COLLECTION_PLAYLIST;
        collectionReturnPage = currentPage;
        collectionTitle = playlist.name;
        collectionSubtitle = PlatformApi.displayName(playlist.platform);
        collectionCover = playlist.cover;
        collectionAuthor = TextUtils.isEmpty(playlist.author) ? "" : playlist.author;
        collectionPlaylist = playlist;
        collectionTracks.clear();
        collectionLoading = true;
        final int token = ++collectionLoadToken;
        showPage(PAGE_COLLECTION_DETAIL, true);
        buildCollectionDetailPage();
        PlatformApi.playlistSongs(playlist, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                if (token != collectionLoadToken || isFinishing()) return;
                collectionLoading = false;
                collectionTracks.clear();
                if (songs != null) collectionTracks.addAll(songs);
                sortCollectionTracks();
                ensureCollectionCoverFromTracks();
                buildCollectionDetailPage();
            }

            @Override
            public void onError(String message) {
                if (token != collectionLoadToken || isFinishing()) return;
                collectionLoading = false;
                buildCollectionDetailPage();
                toast(getString(R.string.music_list_failed,
                        TextUtils.isEmpty(message) ? "请求失败" : message));
            }
        });
    }

    private void buildCollectionDetailPage() {
        tvColTitle.setText(collectionTitle);
        String count = getString(R.string.music_playlist_track_count, collectionTracks.size());
        tvColCountLine.setText(TextUtils.isEmpty(collectionAuthor)
                ? count : count + " · by " + collectionAuthor);
        tvColSubtitle.setText(TextUtils.isEmpty(collectionSubtitle) ? "" : collectionSubtitle);
        refreshCollectionFavoriteIcon();
        ImageView action = findViewById(R.id.btnColMenu);
        if (action != null) {
            if (collectionOrigin == COLLECTION_PLAYLIST && collectionPlaylist != null) {
                // 远程歌单：右上角是刷新键，重新拉一遍歌单歌曲
                action.setVisibility(View.VISIBLE);
                action.setImageResource(R.drawable.ic_music_refresh);
                action.setContentDescription(getString(R.string.music_refresh_playlist));
            } else {
                // 首页轮播图汇总歌单：不提供右上角菜单
                action.setVisibility(View.GONE);
            }
        }
        ivColBigCover.setLabel(collectionTitle);
        ivColBigCover.setCornerRadiusDp(20);
        if (TextUtils.isEmpty(collectionCover)) ivColBigCover.setCover(null);
        else ivColBigCover.setCoverUrl(collectionCover);

        colTrackList.removeAllViews();
        if (collectionTracks.isEmpty()) {
            colTrackList.addView(buildEmptyHint(getString(collectionLoading
                    ? R.string.music_loading : R.string.music_playlist_empty)));
            return;
        }
        for (int i = 0; i < collectionTracks.size(); i++) {
            colTrackList.addView(inflateCollectionRow(colTrackList, collectionTracks.get(i),
                    i, collectionTracks, PAGE_COLLECTION_DETAIL));
        }
    }

    /**
     * 「我的」页统计入口的斜堆叠封面：取列表里前 3 首有封面的歌铺满 Front/Mid/Back，
     * 不足 3 首时用不同 label 的默认插画补齐，避免三张重复或空白，且正方形不拉伸变形。
     */
    private void bindMineStatStack(MusicCoverView[] stack, List<MusicTrack> tracks, String fallback) {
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

    // ------------------------------------------------------------------ 收藏 / 最近

    private List<MusicTrack> loadStored(String prefName) {
        List<MusicTrack> result = new ArrayList<>();
        try {
            String raw = getSharedPreferences(prefName, MODE_PRIVATE).getString(KEY_TRACKS, "");
            if (TextUtils.isEmpty(raw)) return result;
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                result.add(trackFromJson(item));
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private void saveStored(String prefName, List<MusicTrack> tracks) {
        try {
            JSONArray array = new JSONArray();
            for (MusicTrack track : tracks) array.put(trackToJson(track));
            getSharedPreferences(prefName, MODE_PRIVATE)
                    .edit().putString(KEY_TRACKS, array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static JSONObject trackToJson(MusicTrack track) throws Exception {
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

    private static MusicTrack trackFromJson(JSONObject item) {
        if (item == null) return null;
        return MusicTrack.restore(
                item.optString("id"), item.optString("title"),
                item.optString("artist"), item.optString("album"),
                item.optString("source"), item.optInt("rawRes"),
                item.optString("cover"));
    }

    /** 自定义歌单：只存名字、封面标签和曲目，够当前交互用 */
    private static class CustomPlaylist {
        String id;
        String name;
        String cover;
        final List<MusicTrack> tracks = new ArrayList<>();
    }

    private List<CustomPlaylist> loadCustomPlaylists() {
        List<CustomPlaylist> result = new ArrayList<>();
        try {
            String raw = getSharedPreferences(PREF_CUSTOM_PLAYLISTS, MODE_PRIVATE)
                    .getString(KEY_TRACKS, "");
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
                        MusicTrack track = trackFromJson(songs.optJSONObject(j));
                        if (track != null) playlist.tracks.add(track);
                    }
                }
                result.add(playlist);
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private void saveCustomPlaylists(List<CustomPlaylist> playlists) {
        try {
            JSONArray array = new JSONArray();
            for (CustomPlaylist playlist : playlists) {
                JSONObject item = new JSONObject();
                item.put("id", playlist.id);
                item.put("name", playlist.name);
                item.put("cover", playlist.cover == null ? "" : playlist.cover);
                JSONArray songs = new JSONArray();
                for (MusicTrack track : playlist.tracks) songs.put(trackToJson(track));
                item.put("tracks", songs);
                array.put(item);
            }
            getSharedPreferences(PREF_CUSTOM_PLAYLISTS, MODE_PRIVATE)
                    .edit().putString(KEY_TRACKS, array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** 平台歌单摘要的读写：收藏歌单和最近播放歌单共用 */
    private List<MusicPlaylist> loadStoredPlaylists(String prefName) {
        List<MusicPlaylist> result = new ArrayList<>();
        try {
            String raw = getSharedPreferences(prefName, MODE_PRIVATE).getString(KEY_TRACKS, "");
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

    private void saveStoredPlaylists(String prefName, List<MusicPlaylist> playlists) {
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
            getSharedPreferences(prefName, MODE_PRIVATE)
                    .edit().putString(KEY_TRACKS, array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private boolean samePlaylist(MusicPlaylist a, MusicPlaylist b) {
        return a != null && b != null
                && TextUtils.equals(a.platform, b.platform)
                && TextUtils.equals(a.id, b.id);
    }

    private boolean isCollectedPlaylist(MusicPlaylist playlist) {
        for (MusicPlaylist item : loadStoredPlaylists(PREF_COLLECT_PLAYLISTS)) {
            if (samePlaylist(item, playlist)) return true;
        }
        return false;
    }

    private void toggleCollectedPlaylist(MusicPlaylist playlist) {
        if (playlist == null) return;
        List<MusicPlaylist> list = loadStoredPlaylists(PREF_COLLECT_PLAYLISTS);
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
        saveStoredPlaylists(PREF_COLLECT_PLAYLISTS, list);
        buildMinePage();
        refreshCollectionFavoriteIcon();
        toast(getString(added ? R.string.music_collect_playlist_added
                : R.string.music_collect_playlist_removed));
    }

    private void addRecentPlaylist(MusicPlaylist playlist) {
        if (playlist == null) return;
        List<MusicPlaylist> list = loadStoredPlaylists(PREF_RECENT_PLAYLISTS);
        for (Iterator<MusicPlaylist> it = list.iterator(); it.hasNext(); ) {
            if (samePlaylist(it.next(), playlist)) it.remove();
        }
        list.add(0, playlist);
        if (list.size() > 50) list = new ArrayList<>(list.subList(0, 50));
        saveStoredPlaylists(PREF_RECENT_PLAYLISTS, list);
        if (currentPage == PAGE_RECENT) buildRecentPage();
    }

    /** Mine 收藏歌单 / 最近播放歌单共用的行 */
    private View buildStoredPlaylistRow(LinearLayout parent, final MusicPlaylist playlist) {
        View row = getLayoutInflater().inflate(R.layout.item_music_playlist_row, parent, false);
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
                ? getString(R.string.music_playlist_track_count, playlist.total) : "";
        if (!TextUtils.isEmpty(platform) && !TextUtils.isEmpty(meta)) meta = platform + " · " + meta;
        else if (!TextUtils.isEmpty(platform)) meta = platform;
        ((TextView) row.findViewById(R.id.tvPlaylistCount)).setText(meta);
        row.setOnClickListener(v -> openPlatformCollection(playlist));
        return row;
    }

    private void refreshCollectionFavoriteIcon() {
        ImageView btn = findViewById(R.id.btnColFavorite);
        if (btn == null) return;
        boolean usable = collectionOrigin == COLLECTION_PLAYLIST && collectionPlaylist != null;
        btn.setVisibility(usable ? View.VISIBLE : View.GONE);
        if (usable) applyFavoriteIcon(btn, isCollectedPlaylist(collectionPlaylist));
    }

    /**
     * 记住整条播放列表 + 当前是第几首 + 进度 + 播放模式。
     * 队列最多存 300 首（正常用不到，防止有人一次播几千首把 SP 撑爆）。
     */
    private void saveLastPlay() {
        saveLastPlay(player == null ? 0 : Math.max(0, player.getCurrentPosition()));
    }

    /**
     * @param position 要记下的进度；切歌时传 0，免得把上一首的进度记到新歌上
     */
    private void saveLastPlay(long position) {
        MusicTrack track = currentTrack();
        if (track == null) return;
        try {
            JSONArray array = new JSONArray();
            int limit = Math.min(queue.size(), 300);
            for (int i = 0; i < limit; i++) array.put(trackToJson(queue.get(i)));
            getSharedPreferences(PREF_LAST_PLAY, MODE_PRIVATE).edit()
                    .putString(KEY_TRACKS, array.toString())
                    .putInt("index", currentIndex)
                    .putInt("mode", playMode)
                    .putLong("position", position)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    /** 只写进度：每 10 秒一次，不必每次都把整条队列序列化一遍 */
    private void savePosition() {
        if (currentTrack() == null) return;
        try {
            getSharedPreferences(PREF_LAST_PLAY, MODE_PRIVATE).edit()
                    .putLong("position", player == null ? 0 : Math.max(0, player.getCurrentPosition()))
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    private void restoreLastPlay() {
        try {
            SharedPreferences pref = getSharedPreferences(PREF_LAST_PLAY, MODE_PRIVATE);
            List<MusicTrack> restored = new ArrayList<>();
            String raw = pref.getString(KEY_TRACKS, "");
            if (!TextUtils.isEmpty(raw)) {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    MusicTrack item = trackFromJson(array.optJSONObject(i));
                    if (item != null) restored.add(item);
                }
            }
            // 老版本只存了一首，字段是 current：读得到就退化成单曲队列
            if (restored.isEmpty()) {
                String single = pref.getString("current", "");
                MusicTrack item = TextUtils.isEmpty(single) ? null : trackFromJson(new JSONObject(single));
                if (item != null) restored.add(item);
            }
            if (restored.isEmpty()) return;
            int index = pref.getInt("index", 0);
            if (index < 0 || index >= restored.size()) index = 0;
            playMode = pref.getInt("mode", MODE_SEQUENCE) == MODE_SINGLE
                    ? MODE_SINGLE : MODE_SEQUENCE;
            long savedPosition = pref.getLong("position", 0);
            pendingSeekMs = savedPosition;
            queue.clear();
            queue.addAll(restored);
            panelAdapter.notifyDataSetChanged();
            updateModeLabel();
            // 「启动后自动播歌」开着就接着播，关着只把队列和进度摆好
            playAt(index, getSetting("auto_play", true));
            // playAt 会把进度归零（切歌语义），这里把上次的进度写回去，
            // 免得刚进来就退出时进度丢了
            if (savedPosition > 0) saveLastPlay(savedPosition);
        } catch (Throwable ignored) {
        }
    }

    private static boolean sameTrack(MusicTrack a, MusicTrack b) {
        return a != null && b != null && a.source.equals(b.source) && a.id.equals(b.id);
    }

    private boolean isFavorite(MusicTrack track) {
        for (MusicTrack favorite : loadStored(PREF_FAV)) {
            if (sameTrack(favorite, track)) return true;
        }
        return false;
    }

    private void toggleFavorite(MusicTrack track) {
        if (track == null) return;
        List<MusicTrack> favorites = loadStored(PREF_FAV);
        MusicTrack found = null;
        for (MusicTrack favorite : favorites) {
            if (sameTrack(favorite, track)) {
                found = favorite;
                break;
            }
        }
        boolean added = found == null;
        if (added) favorites.add(0, track);
        else favorites.remove(found);
        saveStored(PREF_FAV, favorites);
        buildMinePage();
        // 只刷新收藏图标：bindTrack 是切歌语义，里面会把进度条清 0，
        // 但播放器位置并未改变，轮询随后会把进度写回，造成进度条闪回。
        applyFavoriteIcon(ivFavIcon, isFavorite(track));
        refreshLyricFavIcon();
        toast(getString(added ? R.string.mine_fav_added : R.string.mine_fav_removed));
    }

    /** 每首歌加入队首就记一次最近播放，最多留 50 条 */
    private void addRecent(MusicTrack track) {
        if (track == null) return;
        List<MusicTrack> recent = loadStored(PREF_RECENT);
        Iterator<MusicTrack> iterator = recent.iterator();
        while (iterator.hasNext()) {
            if (sameTrack(iterator.next(), track)) iterator.remove();
        }
        recent.add(0, track);
        if (recent.size() > 50) recent = new ArrayList<>(recent.subList(0, 50));
        saveStored(PREF_RECENT, recent);
        buildMinePage();
    }

    // ------------------------------------------------------------------ 喜欢 / 最近 / 本地

    private void initCollectionPages() {
        findViewById(R.id.btnFavBack).setOnClickListener(v -> showPage(PAGE_MINE, true));
        findViewById(R.id.btnFavMenu).setOnClickListener(v -> showFavoriteMenuSheet());
        findViewById(R.id.btnFavPlay).setOnClickListener(v ->
                playCollection(favoriteTracks(), 0));
        findViewById(R.id.btnFavShare).setOnClickListener(v ->
                toast(getString(R.string.mine_toast_soon)));
        findViewById(R.id.btnFavSearch).setOnClickListener(v ->
                openSearchPage(SEARCH_SCOPE_FAVORITE, "", ""));
        findViewById(R.id.btnFavBatch).setOnClickListener(v ->
                openBatchPage(PAGE_FAVORITE, favoriteTracks(),
                        getString(R.string.music_fav_title), ""));

        findViewById(R.id.btnRecentBack).setOnClickListener(v -> showPage(PAGE_MINE, true));
        findViewById(R.id.btnRecentPlayAll).setOnClickListener(v -> {
            if (recentTab == 1) {
                List<MusicPlaylist> playlists = loadStoredPlaylists(PREF_RECENT_PLAYLISTS);
                if (!playlists.isEmpty()) openPlatformCollection(playlists.get(0));
                return;
            }
            playCollection(loadStored(PREF_RECENT), 0);
        });
        findViewById(R.id.btnRecentBatch).setOnClickListener(v -> {
            if (recentTab != 0) {
                toast(getString(R.string.mine_toast_soon));
                return;
            }
            openBatchPage(PAGE_RECENT, loadStored(PREF_RECENT),
                    getString(R.string.mine_recent_title), "");
        });
        findViewById(R.id.btnRecentSort).setOnClickListener(v -> {
            toast(getString(R.string.mine_sort));
            buildRecentPage();
        });
        findViewById(R.id.tvRecentTabSong).setOnClickListener(v -> { recentTab = 0; buildRecentPage(); });
        findViewById(R.id.tvRecentTabPlaylist).setOnClickListener(v -> { recentTab = 1; buildRecentPage(); });
        findViewById(R.id.tvRecentTabAlbum).setOnClickListener(v -> { recentTab = 2; buildRecentPage(); });

        findViewById(R.id.btnLocalBack).setOnClickListener(v -> showPage(PAGE_MINE, true));
        findViewById(R.id.btnLocalPlayAll).setOnClickListener(v -> playCollection(allTracks, 0));
        findViewById(R.id.btnLocalSort).setOnClickListener(v -> {
            toast(getString(R.string.mine_sort));
            buildLocalPage();
        });
        findViewById(R.id.btnLocalRefresh).setOnClickListener(v -> {
            buildLocalPage();
            toast(getString(R.string.audio_reload));
        });
        findViewById(R.id.tvLocalTabLocal).setOnClickListener(v -> { localTab = 0; buildLocalPage(); });
        findViewById(R.id.tvLocalTabDownload).setOnClickListener(v -> { localTab = 1; buildLocalPage(); });

        findViewById(R.id.btnAddRecentBack).setOnClickListener(v -> showPage(PAGE_FAVORITE, true));
        findViewById(R.id.btnAddRecentDone).setOnClickListener(v -> finishAddFromRecent());
        etAddRecentFilter.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { buildAddFromRecentPage(); }
        });

        findViewById(R.id.btnBatchSelectAll).setOnClickListener(v -> toggleSelectAllBatch());
        findViewById(R.id.btnBatchClose).setOnClickListener(v -> closeBatchPage());
        findViewById(R.id.btnBatchDelete).setOnClickListener(v -> deleteSelectedBatch());
        findViewById(R.id.btnBatchDownload).setOnClickListener(v ->
                toast(getString(R.string.mine_toast_soon)));
        findViewById(R.id.btnBatchAddTo).setOnClickListener(v ->
                showAddToPlaylistSheet(new ArrayList<>(batchSelected), batchOrigin, batchPlaylistId));
    }

    private void openFavoritePage() {
        showPage(PAGE_FAVORITE, true);
        buildFavoritePage();
    }

    private void openRecentPage() {
        showPage(PAGE_RECENT, true);
        buildRecentPage();
    }

    private void openLocalPage() {
        showPage(PAGE_LOCAL, true);
        buildLocalPage();
    }

    /** 收藏列表：可选按歌曲名排序 */
    private List<MusicTrack> favoriteTracks() {
        List<MusicTrack> list = loadStored(PREF_FAV);
        if (getSharedPreferences(PREF_FAV_SORT, MODE_PRIVATE).getInt("sort", 0) == 1) {
            Collections.sort(list, (a, b) -> a.title.compareTo(b.title));
        }
        return list;
    }

    private void buildFavoritePage() {
        List<MusicTrack> all = favoriteTracks();

        ivFavBigCover.setLabel(all.isEmpty() ? "♥" : all.get(0).title);
        ivFavBigCover.setCornerRadiusDp(20);
        if (!all.isEmpty() && !TextUtils.isEmpty(all.get(0).cover)) {
            ivFavBigCover.setCoverUrl(all.get(0).cover);
        } else {
            ivFavBigCover.setCover(null);
        }
        tvFavCountLine.setText(getString(R.string.music_fav_count_line, all.size()));

        favTrackList.removeAllViews();
        for (int i = 0; i < all.size(); i++) {
            favTrackList.addView(inflateCollectionRow(favTrackList, all.get(i),
                    i, all, PAGE_FAVORITE));
        }
    }

    private void setRecentTabStyle(int id, boolean active) {
        TextView tab = findViewById(id);
        if (tab == null) return;
        tab.setTextColor(ThemeUtil.resolveColor(this,
                active ? R.color.ui_accent : R.color.ui_text_tertiary));
    }

    private void buildRecentPage() {
        List<MusicTrack> list = loadStored(PREF_RECENT);
        List<MusicPlaylist> playlists = loadStoredPlaylists(PREF_RECENT_PLAYLISTS);
        setRecentTabStyle(R.id.tvRecentTabSong, recentTab == 0);
        setRecentTabStyle(R.id.tvRecentTabPlaylist, recentTab == 1);
        setRecentTabStyle(R.id.tvRecentTabAlbum, recentTab == 2);

        boolean showList;
        if (recentTab == 0) {
            showList = !list.isEmpty();
            tvRecentPlayAll.setText(getString(R.string.music_play_all_count, list.size()));
        } else if (recentTab == 1) {
            showList = !playlists.isEmpty();
            tvRecentPlayAll.setText(getString(R.string.music_play_all_count, playlists.size()));
        } else {
            showList = false;
            tvRecentPlayAll.setText(getString(R.string.music_play_all_count, 0));
        }
        tvRecentEmpty.setVisibility(showList ? View.GONE : View.VISIBLE);
        recentTrackList.setVisibility(showList ? View.VISIBLE : View.GONE);
        recentTrackList.removeAllViews();
        if (!showList) return;
        if (recentTab == 0) {
            for (int i = 0; i < list.size(); i++) {
                recentTrackList.addView(inflateCollectionRow(recentTrackList, list.get(i),
                        i, list, PAGE_RECENT));
            }
        } else {
            for (MusicPlaylist playlist : playlists) {
                recentTrackList.addView(buildStoredPlaylistRow(recentTrackList, playlist));
            }
        }
    }

    private void buildLocalPage() {
        List<MusicTrack> list = allTracks;
        boolean showList = localTab == 0 && !list.isEmpty();
        tvLocalEmpty.setVisibility(showList ? View.GONE : View.VISIBLE);
        localTrackList.setVisibility(showList ? View.VISIBLE : View.GONE);
        tvLocalPlayAll.setText(getString(R.string.music_play_all_count, list.size()));
        localTrackList.removeAllViews();
        if (!showList) return;
        for (int i = 0; i < list.size(); i++) {
            localTrackList.addView(inflateCollectionRow(localTrackList, list.get(i),
                    i, list, PAGE_LOCAL));
        }
    }

    /** 喜欢 / 最近 / 本地 / 自建歌单共用的歌曲行 */
    private View inflateCollectionRow(LinearLayout parent, final MusicTrack track,
                                      final int index, final List<MusicTrack> source, final int page) {
        return inflateCollectionRow(parent, track, index, source, page, "");
    }

    private View inflateCollectionRow(LinearLayout parent, final MusicTrack track,
                                      final int index, final List<MusicTrack> source, final int page,
                                      final String playlistId) {
        View row = getLayoutInflater().inflate(R.layout.item_music_collection_track, parent, false);
        MusicCoverView cover = row.findViewById(R.id.ivCollectionCover);
        cover.setLabel(track.title);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(track.cover)) cover.setCoverUrl(track.cover);
        ((TextView) row.findViewById(R.id.tvCollectionTitle)).setText(track.title);
        ((TextView) row.findViewById(R.id.tvCollectionArtist)).setText(track.artist);
        row.findViewById(R.id.ivCollectionCheck).setVisibility(View.GONE);

        row.setOnClickListener(v -> {
            if (page == PAGE_COLLECTION_DETAIL
                    && collectionOrigin == COLLECTION_PLAYLIST
                    && collectionPlaylist != null) {
                addRecentPlaylist(collectionPlaylist);
            }
            playCollection(source, index);
        });
        row.findViewById(R.id.btnCollectionMore).setOnClickListener(v ->
                showTrackActionSheet(track, page, playlistId));
        return row;
    }

    private void addToFavorites(MusicTrack track) {
        List<MusicTrack> favorites = loadStored(PREF_FAV);
        for (MusicTrack favorite : favorites) {
            if (sameTrack(favorite, track)) return;
        }
        favorites.add(0, track);
        saveStored(PREF_FAV, favorites);
        buildMinePage();
        toast(getString(R.string.mine_fav_added));
    }

    /** 喜欢的右上三点：底部抽屉，而不是系统弹窗 */
    private void showFavoriteMenuSheet() {
        final Dialog dialog = showBottomSheet(R.layout.music_favorite_menu_sheet);
        final TextView sort = dialog.findViewById(R.id.btnFavMenuSort);
        final boolean byName = getSharedPreferences(PREF_FAV_SORT, MODE_PRIVATE)
                .getInt("sort", 0) == 1;
        sort.setText(byName ? R.string.music_menu_sort_default : R.string.music_menu_sort_name);
        dialog.findViewById(R.id.favMenuScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnFavMenuClose).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnFavMenuAddRecent).setOnClickListener(v -> {
            dialog.dismiss();
            openAddFromRecentPage();
        });
        sort.setOnClickListener(v -> {
            getSharedPreferences(PREF_FAV_SORT, MODE_PRIVATE).edit()
                    .putInt("sort", byName ? 0 : 1).apply();
            dialog.dismiss();
            buildFavoritePage();
        });
    }

    private void openAddFromRecentPage() {
        openAddFromRecentPage(PAGE_FAVORITE, "");
    }

    private void openAddFromRecentPage(int origin, String playlistId) {
        addRecentOrigin = origin;
        addRecentPlaylistId = playlistId == null ? "" : playlistId;
        addRecentSelected.clear();
        etAddRecentFilter.setText("");
        showPage(PAGE_ADD_FROM_RECENT, true);
        buildAddFromRecentPage();
    }

    private void buildAddFromRecentPage() {
        if (addRecentTrackList == null) return;
        String filter = etAddRecentFilter.getText() == null
                ? "" : etAddRecentFilter.getText().toString().trim();
        String lower = filter.toLowerCase(Locale.ROOT);
        List<MusicTrack> all = loadStored(PREF_RECENT);
        List<MusicTrack> visible = new ArrayList<>();
        for (MusicTrack track : all) {
            if (TextUtils.isEmpty(lower) || matches(track.title, lower)
                    || matches(track.artist, lower)) visible.add(track);
        }
        tvAddRecentEmpty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        addRecentTrackList.removeAllViews();
        for (MusicTrack track : visible) {
            View row = getLayoutInflater().inflate(R.layout.item_music_pick_row,
                    addRecentTrackList, false);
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
                else addRecentSelected.add(track);
                check.setImageResource(isSelectedAddRecent(track)
                        ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
            });
            addRecentTrackList.addView(row);
        }
    }

    private boolean isSelectedAddRecent(MusicTrack track) {
        for (MusicTrack selected : addRecentSelected) {
            if (sameTrack(selected, track)) return true;
        }
        return false;
    }

    private void removeSelectedAddRecent(MusicTrack track) {
        Iterator<MusicTrack> iterator = addRecentSelected.iterator();
        while (iterator.hasNext()) {
            if (sameTrack(iterator.next(), track)) iterator.remove();
        }
    }

    private void finishAddFromRecent() {
        if (addRecentSelected.isEmpty()) {
            toast(getString(R.string.music_pick_song_first));
            return;
        }
        List<MusicTrack> picked = new ArrayList<>(addRecentSelected);
        if (addRecentOrigin == PAGE_CUSTOM_PLAYLIST && !TextUtils.isEmpty(addRecentPlaylistId)) {
            addTracksToCustomPlaylist(addRecentPlaylistId, picked);
        } else {
            addTracksToFavorites(picked);
        }
        addRecentSelected.clear();
        showPage(addRecentOrigin, true);
        refreshCollectionPage(addRecentOrigin);
    }

    /** 批量管理改成独立页：来源可以是喜欢 / 最近 / 自建歌单 */
    private void openBatchPage(int origin, List<MusicTrack> source, String title, String playlistId) {
        batchOrigin = origin;
        batchPlaylistId = playlistId == null ? "" : playlistId;
        batchSource = source == null ? new ArrayList<>() : new ArrayList<>(source);
        batchSelected.clear();
        tvBatchTitle.setText(title);
        showPage(PAGE_BATCH_SELECT, true);
        buildBatchPage();
    }

    private void buildBatchPage() {
        if (batchTrackList == null) return;
        batchTrackList.removeAllViews();
        tvBatchEmpty.setVisibility(batchSource.isEmpty() ? View.VISIBLE : View.GONE);
        for (MusicTrack track : batchSource) {
            View row = getLayoutInflater().inflate(R.layout.item_music_batch_row,
                    batchTrackList, false);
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
                else batchSelected.add(track);
                check.setImageResource(isSelectedBatch(track)
                        ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
                updateBatchSelectedLabel();
            });
            batchTrackList.addView(row);
        }
        updateBatchSelectedLabel();
    }

    private boolean isSelectedBatch(MusicTrack track) {
        for (MusicTrack selected : batchSelected) {
            if (sameTrack(selected, track)) return true;
        }
        return false;
    }

    private void removeSelectedBatch(MusicTrack track) {
        Iterator<MusicTrack> iterator = batchSelected.iterator();
        while (iterator.hasNext()) {
            if (sameTrack(iterator.next(), track)) iterator.remove();
        }
    }

    private void updateBatchSelectedLabel() {
        if (tvBatchSelected != null) {
            tvBatchSelected.setText(getString(R.string.music_selected_count, batchSelected.size()));
        }
    }

    private void toggleSelectAllBatch() {
        if (batchSelected.size() == batchSource.size() && !batchSource.isEmpty()) batchSelected.clear();
        else {
            batchSelected.clear();
            batchSelected.addAll(batchSource);
        }
        buildBatchPage();
    }

    private void closeBatchPage() {
        showPage(batchOrigin, true);
        refreshCollectionPage(batchOrigin);
    }

    private void deleteSelectedBatch() {
        if (batchSelected.isEmpty()) {
            toast(getString(R.string.music_pick_song_first));
            return;
        }
        if (batchOrigin == PAGE_FAVORITE) {
            removeTracksFromStored(PREF_FAV, batchSelected);
        } else if (batchOrigin == PAGE_RECENT) {
            removeTracksFromStored(PREF_RECENT, batchSelected);
        } else if (batchOrigin == PAGE_COLLECTION_DETAIL) {
            for (MusicTrack track : batchSelected) removeTrackFromList(collectionTracks, track);
        } else if (!TextUtils.isEmpty(batchPlaylistId)) {
            List<CustomPlaylist> all = loadCustomPlaylists();
            CustomPlaylist playlist = findCustomPlaylist(all, batchPlaylistId);
            if (playlist != null) {
                for (MusicTrack track : batchSelected) removeTrackFromList(playlist.tracks, track);
                saveCustomPlaylists(all);
            }
        } else {
            for (MusicTrack track : batchSelected) removeTrackFromList(queue, track);
            panelAdapter.notifyDataSetChanged();
        }
        batchSelected.clear();
        closeBatchPage();
        toast(getString(R.string.music_track_remove));
    }

    /** 行内三点：从底部弹出的歌曲操作抽屉 */
    private void showTrackActionSheet(final MusicTrack track, final int origin, final String playlistId) {
        if (track == null) return;
        final Dialog dialog = showBottomSheet(R.layout.music_track_action_sheet);
        MusicCoverView cover = dialog.findViewById(R.id.ivTrackActionCover);
        cover.setLabel(track.title);
        cover.setCornerRadiusDp(10);
        if (TextUtils.isEmpty(track.cover)) cover.setCover(null);
        else cover.setCoverUrl(track.cover);
        ((TextView) dialog.findViewById(R.id.tvTrackActionTitle)).setText(track.title);
        ((TextView) dialog.findViewById(R.id.tvTrackActionArtist)).setText(track.artist);
        final ImageView fav = dialog.findViewById(R.id.btnTrackActionFav);
        applyFavoriteIcon(fav, isFavorite(track));

        dialog.findViewById(R.id.trackActionScrim).setOnClickListener(v -> dialog.dismiss());
        fav.setOnClickListener(v -> {
            toggleFavorite(track);
            applyFavoriteIcon(fav, isFavorite(track));
            refreshCollectionPage(origin);
        });
        dialog.findViewById(R.id.btnTrackActionDownload).setOnClickListener(v -> {
            dialog.dismiss();
            toast(getString(R.string.mine_toast_soon));
        });
        dialog.findViewById(R.id.btnTrackActionNext).setOnClickListener(v -> {
            dialog.dismiss();
            playNextTrack(track);
        });
        dialog.findViewById(R.id.btnTrackActionRemove).setOnClickListener(v -> {
            dialog.dismiss();
            removeTrackFromSource(track, origin, playlistId);
            refreshCollectionPage(origin);
            toast(getString(R.string.music_track_remove));
        });
        dialog.findViewById(R.id.btnTrackActionAddPlaylist).setOnClickListener(v -> {
            dialog.dismiss();
            List<MusicTrack> one = new ArrayList<>();
            one.add(track);
            showAddToPlaylistSheet(one, origin, playlistId == null ? "" : playlistId);
        });
        TextView artist = dialog.findViewById(R.id.btnTrackActionArtist);
        artist.setText(getString(R.string.music_artist_prefix) + track.artist);
        artist.setOnClickListener(v -> {
            dialog.dismiss();
            openSearchPage(SEARCH_SCOPE_GLOBAL, "", track.artist);
            commitPageSearch();
        });
    }

    private void playNextTrack(MusicTrack track) {
        if (queue.isEmpty()) {
            queue.add(track);
            currentIndex = 0;
        } else {
            removeTrackFromList(queue, track);
            int insert = currentIndex >= 0
                    ? Math.min(currentIndex + 1, queue.size()) : queue.size();
            queue.add(insert, track);
        }
        panelAdapter.notifyDataSetChanged();
        toast(getString(R.string.music_added_to_next));
    }

    private void removeTrackFromSource(MusicTrack track, int origin, String playlistId) {
        if (origin == PAGE_FAVORITE) {
            List<MusicTrack> one = new ArrayList<>();
            one.add(track);
            removeTracksFromStored(PREF_FAV, one);
        } else if (origin == PAGE_RECENT) {
            List<MusicTrack> one = new ArrayList<>();
            one.add(track);
            removeTracksFromStored(PREF_RECENT, one);
        } else if (origin == PAGE_COLLECTION_DETAIL) {
            removeTrackFromList(collectionTracks, track);
        } else if (!TextUtils.isEmpty(playlistId)) {
            List<CustomPlaylist> all = loadCustomPlaylists();
            CustomPlaylist playlist = findCustomPlaylist(all, playlistId);
            if (playlist != null) {
                removeTrackFromList(playlist.tracks, track);
                saveCustomPlaylists(all);
            }
        } else {
            removeTrackFromList(queue, track);
            panelAdapter.notifyDataSetChanged();
        }
    }

    private void refreshCollectionPage(int origin) {
        buildMinePage();
        if (origin == PAGE_FAVORITE) buildFavoritePage();
        else if (origin == PAGE_RECENT) buildRecentPage();
        else if (origin == PAGE_LOCAL) buildLocalPage();
        else if (origin == PAGE_CUSTOM_PLAYLIST) buildPlaylistDetailPage();
        else if (origin == PAGE_COLLECTION_DETAIL) buildCollectionDetailPage();
        else if (currentPage == PAGE_FAVORITE) buildFavoritePage();
        else if (currentPage == PAGE_RECENT) buildRecentPage();
    }

    private void removeTracksFromStored(String prefName, List<MusicTrack> tracks) {
        List<MusicTrack> stored = loadStored(prefName);
        for (MusicTrack track : tracks) removeTrackFromList(stored, track);
        saveStored(prefName, stored);
    }

    private static void removeTrackFromList(List<MusicTrack> list, MusicTrack track) {
        if (list == null || track == null) return;
        Iterator<MusicTrack> iterator = list.iterator();
        while (iterator.hasNext()) {
            if (sameTrack(iterator.next(), track)) iterator.remove();
        }
    }

    /** 「添加到歌单」底部抽屉 */
    private void showAddToPlaylistSheet(final List<MusicTrack> tracks, final int origin,
                                        final String playlistId) {
        if (tracks == null || tracks.isEmpty()) return;
        final List<MusicTrack> pending = new ArrayList<>(tracks);
        final Dialog dialog = showBottomSheet(R.layout.music_add_to_playlist_sheet);
        LinearLayout list = dialog.findViewById(R.id.addPlaylistList);
        dialog.findViewById(R.id.addPlaylistScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnAddPlaylistCancel).setOnClickListener(v -> dialog.dismiss());

        list.addView(buildPlaylistPickRow(dialog, list, getString(R.string.music_new_playlist),
                "", "+", v -> {
                    dialog.dismiss();
                    showCreatePlaylistSheet(pending);
                }));

        final List<MusicTrack> favorites = loadStored(PREF_FAV);
        String favCover = favorites.isEmpty() ? "" : favorites.get(0).cover;
        list.addView(buildPlaylistPickRow(dialog, list, getString(R.string.music_fav_title),
                getString(R.string.music_playlist_track_count, favorites.size()), favCover, v -> {
                    addTracksToFavorites(pending);
                    dialog.dismiss();
                }));

        for (final CustomPlaylist playlist : loadCustomPlaylists()) {
            String cover = TextUtils.isEmpty(playlist.cover)
                    ? firstCoveredTrackCover(playlist.tracks) : playlist.cover;
            list.addView(buildPlaylistPickRow(dialog, list, playlist.name,
                    getString(R.string.music_playlist_track_count, playlist.tracks.size()),
                    cover, v -> {
                        addTracksToCustomPlaylist(playlist.id, pending);
                        dialog.dismiss();
                        refreshCollectionPage(origin);
                    }));
        }
    }

    private View buildPlaylistPickRow(final Dialog dialog, LinearLayout parent, String name,
                                      String count, String coverUrl, View.OnClickListener onClick) {
        View row = getLayoutInflater().inflate(R.layout.item_music_playlist_pick, parent, false);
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

    private void addTracksToFavorites(List<MusicTrack> tracks) {
        List<MusicTrack> favorites = loadStored(PREF_FAV);
        for (MusicTrack track : tracks) {
            if (!containsTrack(favorites, track)) favorites.add(0, track);
        }
        saveStored(PREF_FAV, favorites);
        buildMinePage();
        if (currentPage == PAGE_FAVORITE) buildFavoritePage();
        toast(getString(R.string.mine_fav_added));
    }

    private CustomPlaylist findCustomPlaylist(List<CustomPlaylist> playlists, String id) {
        if (playlists == null || TextUtils.isEmpty(id)) return null;
        for (CustomPlaylist playlist : playlists) {
            if (id.equals(playlist.id)) return playlist;
        }
        return null;
    }

    private void addTracksToCustomPlaylist(String id, List<MusicTrack> tracks) {
        List<CustomPlaylist> all = loadCustomPlaylists();
        CustomPlaylist playlist = findCustomPlaylist(all, id);
        if (playlist == null) return;
        for (MusicTrack track : tracks) {
            if (!containsTrack(playlist.tracks, track)) playlist.tracks.add(track);
        }
        saveCustomPlaylists(all);
        buildMinePage();
        if (currentPage == PAGE_CUSTOM_PLAYLIST && currentPlaylistId.equals(id)) {
            buildPlaylistDetailPage();
        }
        toast(getString(R.string.music_playlist_added, playlist.name));
    }

    /** 新建歌单：向上弹出的抽屉 */
    private void showCreatePlaylistSheet(final List<MusicTrack> initial) {
        final Dialog dialog = showBottomSheet(R.layout.music_create_playlist_sheet);
        final EditText input = dialog.findViewById(R.id.etCreatePlaylistName);
        dialog.findViewById(R.id.createPlaylistScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnCreatePlaylistConfirm).setOnClickListener(v -> {
            String name = input.getText() == null ? "" : input.getText().toString().trim();
            if (TextUtils.isEmpty(name)) name = getString(R.string.music_new_playlist_default);
            CustomPlaylist playlist = new CustomPlaylist();
            playlist.id = "pl_" + System.currentTimeMillis();
            playlist.name = name;
            playlist.cover = initial == null || initial.isEmpty() ? "" : initial.get(0).cover;
            if (initial != null) {
                for (MusicTrack track : initial) {
                    if (!containsTrack(playlist.tracks, track)) playlist.tracks.add(track);
                }
            }
            List<CustomPlaylist> all = loadCustomPlaylists();
            all.add(playlist);
            saveCustomPlaylists(all);
            buildMinePage();
            dialog.dismiss();
            toast(getString(R.string.music_playlist_created, name));
        });
        input.requestFocus();
    }

    // ------------------------------------------------------------------ 歌单批量选择

    private void openPlaylistBatchPage() {
        playlistBatchSelected.clear();
        showPage(PAGE_PLAYLIST_BATCH, true);
        buildPlaylistBatchPage();
    }

    private void buildPlaylistBatchPage() {
        if (playlistBatchList == null) return;
        List<CustomPlaylist> all = loadCustomPlaylists();
        playlistBatchList.removeAllViews();
        tvPlaylistBatchEmpty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        for (final CustomPlaylist playlist : all) {
            View row = getLayoutInflater().inflate(R.layout.item_music_playlist_batch_row,
                    playlistBatchList, false);
            MusicCoverView cover = row.findViewById(R.id.ivPlaylistBatchCover);
            cover.setLabel(playlist.name);
            cover.setCornerRadiusDp(10);
            String coverUrl = TextUtils.isEmpty(playlist.cover)
                    ? firstCoveredTrackCover(playlist.tracks) : playlist.cover;
            if (!TextUtils.isEmpty(coverUrl)) cover.setCoverUrl(coverUrl);
            ((TextView) row.findViewById(R.id.tvPlaylistBatchName)).setText(playlist.name);
            ((TextView) row.findViewById(R.id.tvPlaylistBatchCount))
                    .setText(getString(R.string.music_playlist_track_count, playlist.tracks.size()));
            final ImageView check = row.findViewById(R.id.ivPlaylistBatchCheck);
            check.setImageResource(isSelectedPlaylist(playlist)
                    ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
            row.setOnClickListener(v -> {
                if (isSelectedPlaylist(playlist)) removeSelectedPlaylist(playlist);
                else playlistBatchSelected.add(playlist);
                check.setImageResource(isSelectedPlaylist(playlist)
                        ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
                updatePlaylistBatchSelectedLabel();
            });
            playlistBatchList.addView(row);
        }
        updatePlaylistBatchSelectedLabel();
    }

    private boolean isSelectedPlaylist(CustomPlaylist playlist) {
        for (CustomPlaylist selected : playlistBatchSelected) {
            if (playlist != null && playlist.id.equals(selected.id)) return true;
        }
        return false;
    }

    private void removeSelectedPlaylist(CustomPlaylist playlist) {
        Iterator<CustomPlaylist> iterator = playlistBatchSelected.iterator();
        while (iterator.hasNext()) {
            if (playlist.id.equals(iterator.next().id)) iterator.remove();
        }
    }

    private void updatePlaylistBatchSelectedLabel() {
        if (tvPlaylistBatchSelected != null) {
            tvPlaylistBatchSelected.setText(getString(
                    R.string.music_selected_playlist_count, playlistBatchSelected.size()));
        }
    }

    private void toggleSelectAllPlaylists() {
        List<CustomPlaylist> all = loadCustomPlaylists();
        if (!all.isEmpty() && playlistBatchSelected.size() == all.size()) playlistBatchSelected.clear();
        else {
            playlistBatchSelected.clear();
            playlistBatchSelected.addAll(all);
        }
        buildPlaylistBatchPage();
    }

    private void closePlaylistBatchPage() {
        showPage(PAGE_MINE, true);
        buildMinePage();
    }

    private void deleteSelectedPlaylists() {
        if (playlistBatchSelected.isEmpty()) {
            toast(getString(R.string.music_pick_playlist_first));
            return;
        }
        List<CustomPlaylist> all = loadCustomPlaylists();
        Iterator<CustomPlaylist> iterator = all.iterator();
        while (iterator.hasNext()) {
            if (isSelectedPlaylist(iterator.next())) iterator.remove();
        }
        saveCustomPlaylists(all);
        playlistBatchSelected.clear();
        closePlaylistBatchPage();
        toast(getString(R.string.music_track_remove));
    }

    /** 所有底部抽屉共用的全屏透明容器：上半屏遮罩，下半屏内容 */
    private Dialog showBottomSheet(int layoutRes) {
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

    // ------------------------------------------------------------------ 设置

    private void initSettings() {
        btnSettingsBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPage(PAGE_MINE, true);
            }
        });

        // 播放设置二级页
        findViewById(R.id.rowPlaySettings).setOnClickListener(v -> showPage(PAGE_PLAY_SETTINGS, true));
        findViewById(R.id.btnPlaySettingsBack).setOnClickListener(v -> onBackPressed());

        // 音效设置：完整的音效面板从这里也能进
        findViewById(R.id.rowEffectSettings).setOnClickListener(v -> openEffectPage(PAGE_SETTINGS));

        // 还没做的项：给个明确提示，不做成假开关
        findViewById(R.id.rowDownload).setOnClickListener(
                v -> toast(getString(R.string.music_settings_soon)));
        findViewById(R.id.rowBlacklist).setOnClickListener(
                v -> toast(getString(R.string.music_settings_soon)));
        findViewById(R.id.rowTimer).setOnClickListener(v -> showTimerSheet());
        findViewById(R.id.rowDesktopLyric).setOnClickListener(
                v -> showPage(PAGE_DESKTOP_LYRIC, true));
        findViewById(R.id.rowCacheLimit).setOnClickListener(v -> showAudioCacheLimitSheet());
        findViewById(R.id.rowCacheCover).setOnClickListener(v -> clearCoverCache());
        findViewById(R.id.rowCacheSong).setOnClickListener(v -> clearSongCache());
        findViewById(R.id.rowCacheAll).setOnClickListener(v -> confirmClearAllCache());
        refreshAudioCacheLimitLabel();
        refreshCacheLabels();

        // 音乐板块备份与同步
        findViewById(R.id.rowBackupExport).setOnClickListener(v -> exportMusicBackup());
        findViewById(R.id.rowBackupImport).setOnClickListener(v -> importMusicBackup());
        refreshMusicBackupLabel();

        swSettingLockLyric.setChecked(getSetting("lock_lyric", true));
        swSettingLockLyric.setOnCheckedChangeListener((button, checked) -> {
            saveSetting("lock_lyric", checked);
            // 歌词行推不推到锁屏/蓝牙，改完立刻按新配置重刷一次会话元数据
            pushNotification(true);
        });

        rowQuality.setOnClickListener(v -> showPage(PAGE_QUALITY, true));

        // 播放设置里剩下的开关
        swAutoPlay.setChecked(getSetting("auto_play", true));
        swAutoPlay.setOnCheckedChangeListener((button, checked) -> {
            saveSetting("auto_play", checked);
            applyAutoPlaySetting();
        });

        swAutoSkipError.setChecked(getSetting("auto_skip_error", true));
        swAutoSkipError.setOnCheckedChangeListener((button, checked) ->
                saveSetting("auto_skip_error", checked));

        swHeadset.setChecked(getSetting("headset", true));
        swHeadset.setOnCheckedChangeListener((button, checked) -> {
            headsetControl = checked;
            saveSetting("headset", checked);
        });

        findViewById(R.id.rowPlayWithOthers).setOnClickListener(v -> {
            boolean next = !playWithOthers;
            playWithOthers = next;
            saveSetting("play_with_others", next);
            applyAudioFocusSetting();
            refreshSettingsLabels();
        });

        refreshSettingsLabels();
        applyAutoPlaySetting();
        applyAudioFocusSetting();
        btnReload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadSources();
            }
        });
        btnAddRemote.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new SourceUrlDialog(AudioPlayerActivity.this, new SourceUrlDialog.OnConfirm() {
                    @Override
                    public void onConfirm(String url) {
                        downloadSource(url);
                    }
                }).show();
            }
        });
        btnAddLocal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickLocalSource();
            }
        });
        btnManualResolve.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                List<LxSourceEngine.SourceInfo> loaded = lxEngine == null
                        ? new ArrayList<LxSourceEngine.SourceInfo>() : lxEngine.getSources();
                String defaultSource = loaded.isEmpty() ? "" : loaded.get(0).id;
                StringBuilder platforms = new StringBuilder();
                for (LxSourceEngine.SourceInfo source : loaded) {
                    if (platforms.length() > 0) platforms.append(" · ");
                    platforms.append(source.id);
                }
                new ManualResolveDialog(AudioPlayerActivity.this, defaultSource,
                        platforms.toString(), new ManualResolveDialog.OnConfirm() {
                            @Override
                            public void onConfirm(String source, String id, String name, String singer) {
                                playManual(source, id, name, singer);
                            }
                        }).show();
            }
        });
    }

    // ------------------------------------------------------------------ 缓存管理

    private void refreshAudioCacheLimitLabel() {
        if (tvCacheLimit == null) return;
        tvCacheLimit.setText(formatCacheLimit(MusicAudioCache.getMaxBytes(this)));
    }

    private String formatCacheLimit(long bytes) {
        long mb = Math.max(1L, bytes / (1024L * 1024L));
        if (mb >= 1024L) return String.format(Locale.CHINA, "%.0f GB", mb / 1024.0);
        return mb + " MB";
    }

    private void showAudioCacheLimitSheet() {
        final Dialog dialog = showBottomSheet(R.layout.music_audio_cache_limit_sheet);
        final long[] values = {256L, 512L, 1024L, 2048L};
        final long current = MusicAudioCache.getMaxBytes(this);
        final long used = dirSize(new File(getCacheDir(), "music_cache"));

        ((TextView) dialog.findViewById(R.id.tvCacheLimitUsed)).setText(
                getString(R.string.music_cache_limit_used, formatCacheSize(used)));
        dialog.findViewById(R.id.cacheLimitScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnCacheLimitCancel).setOnClickListener(v -> dialog.dismiss());

        LinearLayout list = dialog.findViewById(R.id.cacheLimitList);
        for (long value : values) {
            final long bytes = value * 1024L * 1024L;
            final boolean selected = bytes == current;
            final boolean blocked = bytes < used;
            View row = getLayoutInflater().inflate(R.layout.item_music_cache_limit, list, false);
            ((TextView) row.findViewById(R.id.tvCacheLimitOption))
                    .setText(formatCacheLimit(bytes));
            TextView hint = row.findViewById(R.id.tvCacheLimitOptionHint);
            hint.setText(blocked ? R.string.music_cache_limit_blocked
                    : selected ? R.string.music_cache_limit_current
                    : R.string.music_cache_limit_available);
            if (blocked) hint.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_danger));
            row.findViewById(R.id.ivCacheLimitCheck).setVisibility(
                    selected ? View.VISIBLE : View.GONE);
            row.setAlpha(blocked ? 0.45f : 1f);
            row.setOnClickListener(v -> {
                if (blocked) {
                    toast(getString(R.string.music_cache_limit_too_small,
                            formatCacheSize(used)));
                    return;
                }
                if (!MusicAudioCache.setMaxBytes(this, bytes)) {
                    toast(getString(R.string.music_cache_limit_too_small,
                            formatCacheSize(used)));
                    return;
                }
                refreshAudioCacheLimitLabel();
                dialog.dismiss();
                toast(getString(R.string.music_cache_limit_set, formatCacheLimit(bytes)));
            });
            list.addView(row);
        }
    }

    private void stopPlayerForCacheClear() {
        if (player != null) {
            try {
                player.stop();
            } catch (Throwable ignored) {
            }
            updatePlayButton();
        }
    }

    private File[] coverCacheDirs() {
        File external = getExternalCacheDir();
        return new File[]{
                new File(getCacheDir(), "glide_cache"),
                new File(getCacheDir(), "image_manager_disk_cache"),
                external == null ? null : new File(external, "glide_cache"),
                external == null ? null : new File(external, "image_manager_disk_cache")
        };
    }

    private File[] songCacheDirs() {
        File externalCache = getExternalCacheDir();
        File externalFiles = getExternalFilesDir(null);
        return new File[]{
                new File(getCacheDir(), "music_cache"),
                new File(getCacheDir(), "music_downloads"),
                externalCache == null ? null : new File(externalCache, "music_cache"),
                externalFiles == null ? null : new File(externalFiles, "music_cache")
        };
    }

    private void refreshCacheLabels() {
        if (tvCacheCoverSize == null || tvCacheSongSize == null || tvCacheTotalSize == null) return;
        final int token = ++cacheCalcToken;
        tvCacheCoverSize.setText(R.string.music_cache_calculating);
        tvCacheSongSize.setText(R.string.music_cache_calculating);
        tvCacheTotalSize.setText(R.string.music_cache_calculating);
        new Thread(() -> {
            long cover = totalSize(coverCacheDirs());
            long song = totalSize(songCacheDirs());
            long total = cover + song;
            runOnUiThread(() -> {
                if (token != cacheCalcToken || isFinishing()) return;
                tvCacheCoverSize.setText(formatCacheSize(cover));
                tvCacheSongSize.setText(formatCacheSize(song));
                tvCacheTotalSize.setText(formatCacheSize(total));
            });
        }, "music-cache-size").start();
    }

    private long totalSize(File[] dirs) {
        if (dirs == null) return 0;
        long total = 0;
        for (File dir : dirs) total += dirSize(dir);
        return total;
    }

    private long dirSize(File file) {
        if (file == null || !file.exists()) return 0;
        if (file.isFile()) return file.length();
        long total = 0;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) total += dirSize(child);
        }
        return total;
    }

    private String formatCacheSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.CHINA, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024L * 1024L) {
            return String.format(Locale.CHINA, "%.1f MB", bytes / 1048576.0);
        }
        return String.format(Locale.CHINA, "%.1f GB", bytes / 1073741824.0);
    }

    private void clearCoverCache() {
        try {
            Glide.get(this).clearMemory();
        } catch (Throwable ignored) {
        }
        new Thread(() -> {
            try {
                Glide.get(getApplicationContext()).clearDiskCache();
            } catch (Throwable ignored) {
            }
            for (File dir : coverCacheDirs()) deleteRecursively(dir);
            runOnUiThread(() -> {
                refreshCacheLabels();
                toast(getString(R.string.music_cache_clear_cover_done));
            });
        }, "music-cache-cover").start();
    }

    private void clearSongCache() {
        stopPlayerForCacheClear();
        new Thread(() -> {
            MusicAudioCache.clear(getApplicationContext());
            for (File dir : songCacheDirs()) deleteRecursively(dir);
            runOnUiThread(() -> {
                refreshCacheLabels();
                toast(getString(R.string.music_cache_clear_song_done));
            });
        }, "music-cache-song").start();
    }

    private void confirmClearAllCache() {
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.music_cache_all)
                .setMessage(R.string.music_cache_clear_all_confirm)
                .setNegativeButton(R.string.music_cancel, null)
                .setPositiveButton(R.string.music_cache_clear_confirm, (dialog, which) ->
                        clearAllCache())
                .show();
    }

    private void clearAllCache() {
        stopPlayerForCacheClear();
        try {
            Glide.get(this).clearMemory();
        } catch (Throwable ignored) {
        }
        new Thread(() -> {
            try {
                Glide.get(getApplicationContext()).clearDiskCache();
            } catch (Throwable ignored) {
            }
            MusicAudioCache.clear(getApplicationContext());
            for (File dir : coverCacheDirs()) deleteRecursively(dir);
            for (File dir : songCacheDirs()) deleteRecursively(dir);
            runOnUiThread(() -> {
                refreshCacheLabels();
                toast(getString(R.string.music_cache_cleared));
            });
        }, "music-cache-all").start();
    }

    private void deleteRecursively(File file) {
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

    // ------------------------------------------------------------------ 桌面歌词

    private void initDesktopLyricPage() {
        desktopLyric = new DesktopLyricWindow(this);
        headsetControl = getSetting("headset", true);
        backgroundPlay = getSetting("background_play", true);

        findViewById(R.id.btnDlBack).setOnClickListener(v -> showPage(PAGE_SETTINGS, true));

        swDlEnable.setChecked(getSetting("desktop_lyric", false));
        swDlEnable.setOnCheckedChangeListener((button, checked) -> {
            saveSetting("desktop_lyric", checked);
            applyDesktopLyricSetting(true);
            refreshSettingsLabels();
        });

        sbDlSize.setOnSeekBarChangeListener(simpleDlSeekListener(progress ->
                lyricPref().edit().putInt(DesktopLyricWindow.KEY_SIZE_SP,
                        DesktopLyricWindow.SIZE_MIN + progress).apply()));
        sbDlAlpha.setOnSeekBarChangeListener(simpleDlSeekListener(progress ->
                lyricPref().edit().putInt(DesktopLyricWindow.KEY_ALPHA_PERCENT,
                        DesktopLyricWindow.ALPHA_MIN + progress).apply()));
        sbDlMaxLines.setOnSeekBarChangeListener(simpleDlSeekListener(progress ->
                lyricPref().edit().putInt(DesktopLyricWindow.KEY_MAX_LINES, progress + 1).apply()));
        if (rowDlColor != null) rowDlColor.setOnClickListener(v -> showDesktopLyricColorSheet());
        buildDesktopLyricChoices();

        swDlLock.setChecked(desktopLyric != null && desktopLyric.isLocked());
        swDlLock.setOnCheckedChangeListener((button, checked) -> {
            lyricPref().edit().putBoolean(DesktopLyricWindow.KEY_LOCKED, checked).apply();
            // 锁定后要把窗口改成「点得穿」，不然它会挡住下面一层的点击
            if (desktopLyric != null) desktopLyric.applyStyle();
        });

        rowDlReset.setOnClickListener(v -> {
            if (desktopLyric != null) desktopLyric.resetPosition();
            toast(getString(R.string.music_dl_reset_done));
        });

        swDlBackground.setChecked(backgroundPlay);
        swDlBackground.setOnCheckedChangeListener((button, checked) -> {
            backgroundPlay = checked;
            saveSetting("background_play", checked);
        });

        refreshDesktopLyricLabels();
        // 上次开着桌面歌词的话，进来就把它接上
        applyDesktopLyricSetting(false);
    }

    private SharedPreferences lyricPref() {
        return getSharedPreferences(DesktopLyricWindow.PREF, MODE_PRIVATE);
    }

    private int desktopLyricSizeSp() {
        return Math.max(DesktopLyricWindow.SIZE_MIN, Math.min(DesktopLyricWindow.SIZE_MAX,
                lyricPref().getInt(DesktopLyricWindow.KEY_SIZE_SP, DesktopLyricWindow.SIZE_DEFAULT)));
    }

    private int desktopLyricAlphaPercent() {
        return Math.max(DesktopLyricWindow.ALPHA_MIN, Math.min(DesktopLyricWindow.ALPHA_MAX,
                lyricPref().getInt(DesktopLyricWindow.KEY_ALPHA_PERCENT,
                        DesktopLyricWindow.ALPHA_DEFAULT)));
    }

    private int desktopLyricMaxLines() {
        return Math.max(1, Math.min(3,
                lyricPref().getInt(DesktopLyricWindow.KEY_MAX_LINES,
                        DesktopLyricWindow.MAX_LINES_DEFAULT)));
    }

    private interface DlSeekChange {
        void onChange(int progress);
    }

    private SeekBar.OnSeekBarChangeListener simpleDlSeekListener(final DlSeekChange change) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || refreshingDesktopLyrics) return;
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

    private void commitDesktopLyricStyle() {
        if (desktopLyric != null) {
            desktopLyric.applyStyle();
            if (desktopLyric.isShowing()) setCurrentLyricLine(currentLyricLine, currentLyricIndex);
        }
        refreshDesktopLyricLabels();
    }

    private TextView dlChoiceChip(String label, boolean selected, final Integer dotColor,
                                  View.OnClickListener listener) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(9), dp(4), dp(9), dp(4));
        chip.setClickable(true);
        chip.setFocusable(true);
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(14));
        background.setColor(selected ? ThemeUtil.resolveColor(this, R.color.ui_accent_soft)
                : Color.TRANSPARENT);
        background.setStroke(dp(1), ThemeUtil.resolveColor(this,
                selected ? R.color.ui_accent : R.color.ui_text_tertiary));
        chip.setBackground(background);
        chip.setTextColor(ThemeUtil.resolveColor(this,
                selected ? R.color.ui_accent : R.color.ui_text_secondary));
        if (dotColor != null) {
            GradientDrawable dot = new GradientDrawable();
            dot.setColor(dotColor);
            dot.setCornerRadius(dp(4));
            dot.setSize(dp(12), dp(12));
            chip.setCompoundDrawablesWithIntrinsicBounds(dot, null, null, null);
            chip.setCompoundDrawablePadding(dp(4));
        }
        chip.setOnClickListener(listener);
        return chip;
    }

    private void addDlChip(LinearLayout row, String label, boolean selected,
                           Integer dotColor, View.OnClickListener listener) {
        if (row == null) return;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(6));
        lp.rightMargin = dp(6);
        row.addView(dlChoiceChip(label, selected, dotColor, listener), lp);
    }

    private void buildDesktopLyricChoices() {
        SharedPreferences pref = lyricPref();
        updateDlColorSwatch();
        if (dlHAlignRow != null) {
            dlHAlignRow.removeAllViews();
            String[] names = {
                    getString(R.string.music_dl_align_left), getString(R.string.music_dl_align_center),
                    getString(R.string.music_dl_align_right)
            };
            int selected = Math.max(0, Math.min(2,
                    pref.getInt(DesktopLyricWindow.KEY_H_ALIGN, DesktopLyricWindow.ALIGN_CENTER)));
            for (int i = 0; i < names.length; i++) {
                final int value = i;
                addDlChip(dlHAlignRow, names[i], i == selected, null, v -> {
                    lyricPref().edit().putInt(DesktopLyricWindow.KEY_H_ALIGN, value).apply();
                    if (desktopLyric != null) desktopLyric.resetPosition();
                    commitDesktopLyricStyle();
                });
            }
        }
        if (dlVAlignRow != null) {
            dlVAlignRow.removeAllViews();
            String[] names = {
                    getString(R.string.music_dl_align_top), getString(R.string.music_dl_align_middle),
                    getString(R.string.music_dl_align_bottom)
            };
            int selected = Math.max(0, Math.min(2,
                    pref.getInt(DesktopLyricWindow.KEY_V_ALIGN, DesktopLyricWindow.ALIGN_TOP)));
            for (int i = 0; i < names.length; i++) {
                final int value = i;
                addDlChip(dlVAlignRow, names[i], i == selected, null, v -> {
                    lyricPref().edit().putInt(DesktopLyricWindow.KEY_V_ALIGN, value).apply();
                    if (desktopLyric != null) desktopLyric.resetPosition();
                    commitDesktopLyricStyle();
                });
            }
        }
    }

    private void refreshDesktopLyricLabels() {
        refreshingDesktopLyrics = true;
        if (sbDlSize != null) {
            sbDlSize.setProgress(desktopLyricSizeSp() - DesktopLyricWindow.SIZE_MIN);
        }
        if (sbDlAlpha != null) {
            sbDlAlpha.setProgress(desktopLyricAlphaPercent() - DesktopLyricWindow.ALPHA_MIN);
        }
        if (sbDlMaxLines != null) sbDlMaxLines.setProgress(desktopLyricMaxLines() - 1);
        refreshingDesktopLyrics = false;

        if (tvDlSize != null) tvDlSize.setText(desktopLyricSizeSp() + "sp");
        if (tvDlAlpha != null) tvDlAlpha.setText(desktopLyricAlphaPercent() + "%");
        if (tvDlMaxLines != null) {
            tvDlMaxLines.setText(getString(R.string.music_dl_line_count, desktopLyricMaxLines()));
        }
        if (swDlEnable != null) swDlEnable.setChecked(getSetting("desktop_lyric", false));
        if (swDlLock != null && desktopLyric != null) swDlLock.setChecked(desktopLyric.isLocked());
        if (swDlBackground != null) swDlBackground.setChecked(backgroundPlay);
        buildDesktopLyricChoices();
    }

    private int desktopLyricColor() {
        int color = lyricPref().getInt(DesktopLyricWindow.KEY_COLOR, 0xFFFFFFFF);
        return color == 0 ? 0xFFFFFFFF : color;
    }

    private void updateDlColorSwatch() {
        if (viewDlColorSwatch == null) return;
        GradientDrawable swatch = new GradientDrawable();
        swatch.setShape(GradientDrawable.OVAL);
        swatch.setColor(desktopLyricColor());
        swatch.setStroke(dp(1), ThemeUtil.resolveColor(this, R.color.ui_text_tertiary));
        viewDlColorSwatch.setBackground(swatch);
    }

    /** 字体颜色：弹出调色板让用户自己选色 */
    private void showDesktopLyricColorSheet() {
        Dialog dialog = showBottomSheet(R.layout.music_desktop_lyric_color_sheet);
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
    private void applyDesktopLyricSetting(boolean notifyUser) {
        lyricDesktopOn = getSetting("desktop_lyric", false);
        if (desktopLyric == null) return;
        if (!lyricDesktopOn) {
            desktopLyric.hide();
            if (notifyUser) toast(getString(R.string.music_dl_off));
            return;
        }
        // 人在音乐模块里的时候不浮在界面上，只有退到后台或停在桌面歌词设置页时才显示
        boolean showHere = !appInForeground || currentPage == PAGE_DESKTOP_LYRIC;
        if (!showHere) {
            desktopLyric.hide();
            return;
        }
        if (!DesktopLyricWindow.canDrawOverlay(this)) {
            if (notifyUser) requestOverlayPermission();
            return;
        }
        if (desktopLyric.isShowing()) return;
        if (desktopLyric.show()) {
            setCurrentLyricLine(currentLyricLine, currentLyricIndex);
            if (notifyUser) toast(getString(R.string.music_dl_on));
        } else if (notifyUser) {
            toast(getString(R.string.music_dl_permission_failed));
        }
    }

    private void requestOverlayPermission() {
        toast(getString(R.string.music_dl_need_permission));
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(intent, REQUEST_OVERLAY);
        } catch (Throwable th) {
            toast(getString(R.string.music_dl_permission_failed));
        }
    }

    // ------------------------------------------------------------------ 听歌画像

    private static final int[] GENRE_COLORS = {
            0xFF007A70, 0xFF3D6FB4, 0xFFB9722F, 0xFF8A5AA8,
            0xFF2E8B72, 0xFF9C4A5E, 0xFF4A6572, 0xFF7C8A99
    };

    private void initStatsPage() {
        findViewById(R.id.btnStatsBack).setOnClickListener(v -> showPage(PAGE_MINE, true));
        btnStatsYear.setOnClickListener(v -> setStatsPeriod(MusicStats.PERIOD_YEAR));
        btnStatsMonth.setOnClickListener(v -> setStatsPeriod(MusicStats.PERIOD_MONTH));
        btnStatsWeek.setOnClickListener(v -> setStatsPeriod(MusicStats.PERIOD_WEEK));
        btnTopByCount.setOnClickListener(v -> {
            if (topSortByCount) return;
            topSortByCount = true;
            buildTopList(lastStats);
        });
        btnTopByDuration.setOnClickListener(v -> {
            if (!topSortByCount) return;
            topSortByCount = false;
            buildTopList(lastStats);
        });
    }

    private void setStatsPeriod(int period) {
        if (statsPeriod == period) return;
        statsPeriod = period;
        buildStatsPage(true);
    }

    /** 重新算一遍画像并刷新页面；切周期、进页面都走这里 */
    private void buildStatsPage(boolean animate) {
        if (statsPage == null || tvStatsDuration == null) return;
        List<PlayRecord> records = PlayHistory.load(this);
        MusicStats.Result result = MusicStats.compute(records, statsPeriod);
        lastStats = result;

        tvStatsPeriod.setText(result.period.title);
        animateNumber(tvStatsDuration, result.totalMs, true);
        animateNumber(tvStatsPlays, result.playCount, false);
        animateNumber(tvStatsSongs, result.songCount, false);
        animateNumber(tvStatsDays, result.activeDays, false);

        if (!result.hasPrev) {
            tvStatsRatio.setText(R.string.stats_ratio_none);
        } else if (result.ratioPercent > 0) {
            tvStatsRatio.setText(getString(R.string.stats_ratio_up, result.ratioPercent));
        } else if (result.ratioPercent < 0) {
            tvStatsRatio.setText(getString(R.string.stats_ratio_down, -result.ratioPercent));
        } else {
            tvStatsRatio.setText(R.string.stats_ratio_flat);
        }

        tvStatsTrendHint.setText(statsPeriod == MusicStats.PERIOD_YEAR
                ? R.string.stats_trend_year
                : statsPeriod == MusicStats.PERIOD_MONTH
                ? R.string.stats_trend_month : R.string.stats_trend_week);
        trendView.setData(result.trend, animate);

        buildTopList(result);
        hourView.setData(result.hourCounts, result.peakHour, animate);
        tvStatsHourHint.setText(result.peakHour >= 0
                ? getString(R.string.stats_peak, result.peakHour)
                : getString(R.string.stats_hours_hint));
        buildGenreChart(result);
        buildStatsTags(result);
    }

    /** 总览里的数字滚动：从 0 数到目标值，时长按 xh ym 格式化 */
    private void animateNumber(final TextView view, final long target, final boolean asDuration) {
        if (view == null) return;
        if (numberAnimator != null) {
            numberAnimator.cancel();
            numberAnimator = null;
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
        numberAnimator = animator;
    }

    private void buildTopList(MusicStats.Result result) {
        if (topListContainer == null) return;
        updateTopSortStyle();
        topListContainer.removeAllViews();
        if (result == null || result.topSongs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.stats_top_empty);
            empty.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_tertiary));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    getResources().getDimension(R.dimen.ts_16));
            empty.setPadding(0, dp(12), 0, dp(4));
            topListContainer.addView(empty);
            return;
        }
        List<MusicStats.TopSong> songs = new ArrayList<>(result.topSongs);
        final boolean byCount = topSortByCount;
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
            View row = getLayoutInflater().inflate(R.layout.item_stats_top_row,
                    topListContainer, false);
            ((TextView) row.findViewById(R.id.tvTopRank)).setText(String.valueOf(i + 1));
            MusicCoverView cover = row.findViewById(R.id.ivTopCover);
            cover.setLabel(song.title);
            cover.setCornerRadiusDp(8);
            if (TextUtils.isEmpty(song.cover)) cover.setCover(null);
            else cover.setCoverUrl(song.cover);
            ((TextView) row.findViewById(R.id.tvTopTitle)).setText(song.title);
            ((TextView) row.findViewById(R.id.tvTopArtist)).setText(song.artist);
            ((TextView) row.findViewById(R.id.tvTopValue)).setText(byCount
                    ? getString(R.string.stats_plays_format, song.count)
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
            topListContainer.addView(row);
        }
    }

    private void updateTopSortStyle() {
        if (btnTopByCount == null || btnTopByDuration == null) return;
        btnTopByCount.setTextColor(ThemeUtil.resolveColor(this,
                topSortByCount ? R.color.ui_accent : R.color.ui_text_tertiary));
        btnTopByDuration.setTextColor(ThemeUtil.resolveColor(this,
                topSortByCount ? R.color.ui_text_tertiary : R.color.ui_accent));
    }

    private void buildGenreChart(MusicStats.Result result) {
        if (donutView == null || genreLegendContainer == null) return;
        List<com.github.tvbox.osc.ui.widget.StatsDonutView.Slice> slices = new ArrayList<>();
        long total = 0;
        for (MusicStats.GenreSlice genre : result.genres) total += Math.max(0, genre.ms);
        for (int i = 0; i < result.genres.size(); i++) {
            MusicStats.GenreSlice genre = result.genres.get(i);
            slices.add(new com.github.tvbox.osc.ui.widget.StatsDonutView.Slice(
                    genre.name, genre.ms, GENRE_COLORS[i % GENRE_COLORS.length]));
        }
        donutView.setData(slices, true);

        genreLegendContainer.removeAllViews();
        int limit = Math.min(result.genres.size(), 6);
        for (int i = 0; i < limit; i++) {
            MusicStats.GenreSlice genre = result.genres.get(i);
            genreLegendContainer.addView(buildLegendRow(genre.name,
                    GENRE_COLORS[i % GENRE_COLORS.length],
                    total > 0 ? Math.round(genre.ms * 100f / total) : 0));
        }
        if (limit == 0) {
            TextView empty = new TextView(this);
            empty.setText(R.string.stats_no_data);
            empty.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_tertiary));
            empty.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    getResources().getDimension(R.dimen.ts_16));
            genreLegendContainer.addView(empty);
        }
    }

    private View buildLegendRow(String name, int color, int percent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(3), 0, dp(3));

        View dot = new View(this);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(8), dp(8));
        dot.setLayoutParams(dotParams);
        GradientDrawable dotBackground = new GradientDrawable();
        dotBackground.setShape(GradientDrawable.OVAL);
        dotBackground.setColor(color);
        dot.setBackground(dotBackground);
        row.addView(dot);

        TextView label = new TextView(this);
        LinearLayout.LayoutParams labelParams =
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        labelParams.leftMargin = dp(8);
        label.setLayoutParams(labelParams);
        label.setText(name);
        label.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_secondary));
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.ts_16));
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(label);

        TextView value = new TextView(this);
        value.setText(percent + "%");
        value.setTextColor(ThemeUtil.resolveColor(this, R.color.ui_text_tertiary));
        value.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.ts_16));
        row.addView(value);
        return row;
    }

    private void buildStatsTags(MusicStats.Result result) {
        if (tvStatsTag1 == null) return;
        if (result.playCount == 0) {
            tvStatsTag1.setText(R.string.stats_no_data);
            tvStatsTag2.setText("");
            tvStatsTag3.setText("");
            return;
        }
        tvStatsTag1.setText(getString(R.string.stats_night, result.nightPercent));
        tvStatsTag2.setText(result.weekendMoreActive
                ? R.string.stats_weekend : R.string.stats_weekday);
        if (TextUtils.isEmpty(result.topArtist)) {
            tvStatsTag3.setText("");
        } else {
            tvStatsTag3.setText(getString(R.string.stats_artist, result.topArtist,
                    result.topArtistCount));
        }
    }

    // ------------------------------------------------------------------ 播放记录

    /**
     * 这一段播放结束（切歌 / 退出模块）时把记录写进历史。
     * 只有「有效播放」才会真正落盘，判定在 {@link PlayHistory#append} 里。
     */
    private void flushPlayRecord() {
        MusicTrack track = playRecordTrack;
        if (track == null || playAccumMs < 1000) {
            playRecordTrack = null;
            playAccumMs = 0;
            lastPlayTickAt = 0;
            return;
        }
        PlayRecord record = new PlayRecord();
        record.songId = track.id == null ? "" : track.id;
        record.source = track.source == null ? "" : track.source;
        record.title = track.title == null ? "" : track.title;
        record.artist = track.artist == null ? "" : track.artist;
        record.cover = track.cover == null ? "" : track.cover;
        record.startMs = playRecordStartMs;
        record.playedMs = playAccumMs;
        record.totalMs = safeDuration();
        record.genres.addAll(MusicStats.guessGenres(track.title, track.album, playRecordScene));
        PlayHistory.append(this, record);
        playRecordTrack = null;
        playAccumMs = 0;
        lastPlayTickAt = 0;
    }

    private void beginPlayRecord(MusicTrack track) {
        playRecordTrack = track;
        playRecordStartMs = System.currentTimeMillis();
        playRecordScene = currentSceneName();
        playAccumMs = 0;
        lastPlayTickAt = 0;
    }

    /** 这首歌是从哪个歌单 / 榜单点进来的，曲风关键词会一起参考它 */
    private String currentSceneName() {
        if (currentPage == PAGE_COLLECTION_DETAIL) return collectionTitle;
        if (currentPage == PAGE_CUSTOM_PLAYLIST && tvPltTitle != null) {
            return tvPltTitle.getText().toString();
        }
        if (listPanel != null && listPanel.getVisibility() == View.VISIBLE && tvListTitle != null) {
            return tvListTitle.getText().toString();
        }
        return "";
    }

    /** 我的页外面只显示总听歌时长；历史在内存里缓存着，这里只是遍历一遍 */
    private long totalPlayedMs() {
        return PlayHistory.totalPlayedMs(PlayHistory.load(this));
    }


    // ------------------------------------------------------------------ 设置项

    private boolean getSetting(String key, boolean def) {
        return getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE).getBoolean(key, def);
    }

    private void saveSetting(String key, boolean value) {
        getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE).edit().putBoolean(key, value).apply();
    }

    /** 读一遍配置，把设置页上的状态文字刷新成最新 */
    private void refreshSettingsLabels() {
        lyricDesktopOn = getSetting("desktop_lyric", false);
        playWithOthers = getSetting("play_with_others", false);
        autoPlayOnStart = getSetting("auto_play", true);

        if (tvSettingDesktopLyric != null) {
            tvSettingDesktopLyric.setText(lyricDesktopOn
                    ? R.string.music_settings_on : R.string.music_settings_off);
        }
        if (swSettingLockLyric != null) {
            swSettingLockLyric.setChecked(getSetting("lock_lyric", true));
        }
        if (tvPlayWithOthers != null) {
            tvPlayWithOthers.setText(playWithOthers
                    ? R.string.music_settings_on : R.string.music_settings_off);
        }
        refreshEffectSummary();
        refreshTimerLabel();
    }

    /** 设置页那一行的副标题：当前用的是哪个音色风格 */
    private void refreshEffectSummary() {
        if (tvEffectSettingsSummary == null) return;
        SoundPreset active = SoundPresetStore.findPreset(this, activePresetId);
        if (active == null) {
            tvEffectSettingsSummary.setText(R.string.music_effect_summary_off);
            return;
        }
        tvEffectSettingsSummary.setText(active.nameRes != 0
                ? getString(active.nameRes) : active.name);
    }

    private void restoreSleepTimer() {
        SharedPreferences pref = getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE);
        sleepTimerEnd = pref.getLong("timer_end", 0L);
        sleepTimerFinishCurrent = pref.getBoolean("timer_finish_current", false);
        if (sleepTimerEnd > 0 && sleepTimerEnd <= System.currentTimeMillis()) {
            sleepTimerEnd = 0L;
            pref.edit().remove("timer_end").apply();
        }
    }

    private String timerLabel(int minutes) {
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private String timerRemainingLabel() {
        long minutes = Math.max(0L, (sleepTimerEnd - System.currentTimeMillis() + 59999L) / 60000L);
        return getString(R.string.music_timer_minutes, (int) minutes);
    }

    private void refreshTimerLabel() {
        if (tvTimerValue != null) {
            tvTimerValue.setText(sleepTimerEnd > 0
                    ? timerRemainingLabel() : getString(R.string.music_settings_timer_off));
        }
    }

    private int timerProgressForRemaining() {
        if (sleepTimerEnd <= 0) return 0;
        int remaining = (int) Math.max(0L, (sleepTimerEnd - System.currentTimeMillis() + 59999L) / 60000L);
        int best = 0;
        int bestDiff = Integer.MAX_VALUE;
        for (int i = 0; i < TIMER_MINUTES.length; i++) {
            int diff = Math.abs(TIMER_MINUTES[i] - remaining);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        return best;
    }

    private void saveSleepTimer(int minutes) {
        if (minutes <= 0) {
            clearSleepTimer(false);
            toast(getString(R.string.music_settings_timer_off));
            return;
        }
        sleepTimerEnd = System.currentTimeMillis() + minutes * 60000L;
        getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE).edit()
                .putLong("timer_end", sleepTimerEnd).apply();
        refreshTimerLabel();
        toast(getString(R.string.music_timer_set, timerLabel(minutes)));
    }

    private void clearSleepTimer(boolean notify) {
        sleepTimerEnd = 0L;
        getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE).edit().remove("timer_end").apply();
        refreshTimerLabel();
        if (notify) toast(getString(R.string.music_settings_timer_off));
    }

    private void stopForSleepTimer() {
        clearSleepTimer(false);
        cancelAutoSkip();
        if (player != null && player.isPlaying()) player.pause();
        updatePlayButton();
        pushNotification(true);
        toast(getString(R.string.music_timer_reached));
    }

    private void showTimerSheet() {
        Dialog dialog = showBottomSheet(R.layout.music_timer_sheet);
        Window window = dialog.getWindow();
        if (window != null) window.setWindowAnimations(R.style.BottomSheetDialogAnim);
        dialog.findViewById(R.id.timerScrim).setOnClickListener(v -> dialog.dismiss());

        final TextView time = dialog.findViewById(R.id.tvTimerTime);
        final ImageView check = dialog.findViewById(R.id.ivTimerFinishCheck);
        LinearLayout ticks = dialog.findViewById(R.id.timerTicks);
        if (ticks != null) {
            ticks.removeAllViews();
            for (int minute : TIMER_MINUTES) {
                TextView tick = new TextView(this);
                tick.setText(String.valueOf(minute));
                tick.setGravity(Gravity.CENTER);
                tick.setTextColor(ThemeUtil.resolveColor(this, R.color.music_sheet_text_tertiary));
                tick.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                        getResources().getDimension(R.dimen.ts_14));
                tick.setLayoutParams(new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                ticks.addView(tick);
            }
        }
        check.setImageResource(sleepTimerFinishCurrent
                ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
        View finishRow = dialog.findViewById(R.id.rowTimerFinishCurrent);
        finishRow.setOnClickListener(v -> {
            sleepTimerFinishCurrent = !sleepTimerFinishCurrent;
            getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE).edit()
                    .putBoolean("timer_finish_current", sleepTimerFinishCurrent).apply();
            check.setImageResource(sleepTimerFinishCurrent
                    ? R.drawable.bg_check_circle_on : R.drawable.bg_check_circle_off);
        });

        SeekBar bar = dialog.findViewById(R.id.sbTimer);
        int initial = timerProgressForRemaining();
        bar.setProgress(initial);
        time.setText(timerLabel(TIMER_MINUTES[initial]));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                time.setText(timerLabel(TIMER_MINUTES[Math.max(0,
                        Math.min(TIMER_MINUTES.length - 1, progress))]));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int progress = Math.max(0, Math.min(TIMER_MINUTES.length - 1, seekBar.getProgress()));
                saveSleepTimer(TIMER_MINUTES[progress]);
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
    private void applyAudioFocusSetting() {
        if (player == null) return;
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(), !playWithOthers);
    }

    /** 「启动后自动播歌」：有上次播放的曲目就接着播，没有就播队列第一首 */
    private void applyAutoPlaySetting() {
        autoPlayOnStart = getSetting("auto_play", true);
    }

    /** 播放设置子页的开关按磁盘配置重刷（setChecked 只在值变化时回调，不会误触发保存） */
    private void refreshPlaySettings() {
        if (swAutoPlay != null) swAutoPlay.setChecked(getSetting("auto_play", true));
        if (swAutoSkipError != null) swAutoSkipError.setChecked(getSetting("auto_skip_error", true));
        if (swHeadset != null) swHeadset.setChecked(getSetting("headset", true));
        refreshSettingsLabels();
    }

    // ------------------------------------------------------------------ 播放控制

    private void playFrom(List<MusicTrack> source, int index, boolean autoPlay) {
        if (source == null || source.isEmpty()) return;
        queue.clear();
        queue.addAll(source);
        panelAdapter.notifyDataSetChanged();
        playAt(Math.max(0, Math.min(index, queue.size() - 1)), autoPlay);
    }

    private void playAt(int index, boolean autoPlay) {
        if (index < 0 || index >= queue.size()) return;
        // 用户主动切歌 / 自动切歌生效：上一首排的倒计时作废
        cancelAutoSkip();
        currentIndex = index;
        MusicTrack track = queue.get(index);
        addRecent(track);
        panelAdapter.setCurrentIndex(index);
        bindTrack(track);
        // 切歌就把队列和「第几首」写下去，进度归零（新歌从头开始）
        saveLastPlay(0);
        if (currentPage == PAGE_LYRIC) refreshLyricPageTrack(track);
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

    private void cancelAutoSkip() {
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

    private interface SourceFoundCallback {
        void onFound(MusicTrack candidate);

        void onNone();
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
        loadLyric(track);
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
    private MusicTrack pickSameTrack(List<MusicTrack> songs, MusicTrack origin) {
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
            if (soundEffects != null) soundEffects.setTrack(loudnessKey(track));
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
        flushPlayRecord();
        beginPlayRecord(track);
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
        loadLyric(track);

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

        applyFavoriteIcon(ivFavIcon, isFavorite(track));

        // 评论抽屉开着的时候切歌：直接换成新歌的评论
        if (commentDialog != null && commentDialog.isShowing()
                && !TextUtils.equals(commentKey, track.source + ":" + track.id)) {
            reloadCommentSheet(track);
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

    private void togglePlay() {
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

    private void playNext(boolean autoPlay) {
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
            stopForSleepTimer();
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

    private void updatePlayButton() {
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

    private void initSoundEffects() {
        soundEffects = SoundEffectEngine.get();
        soundEffects.init(this);
        // 系统音效兼容：读取开关、加载候选探测表并做一次能力探测
        audioCompat = SystemAudioCompatManager.get();
        audioCompat.init(this);
        systemEffectMode = getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE)
                .getInt(KEY_SYSTEM_EFFECT_MODE, SYSTEM_EFFECT_AUTO);
        effectRoute = OutputRoute.detect(this);
        // 恢复当前输出路径上的配置（没存过就用场景预设 + 设备基线）
        applyRouteConfig();
        registerAudioDeviceCallback();
    }

    private void registerAudioDeviceCallback() {
        if (Build.VERSION.SDK_INT < 23) return;
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        audioDeviceCallback = new AudioDeviceCallback() {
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
            am.registerAudioDeviceCallback(audioDeviceCallback, progressHandler);
        } catch (Throwable ignored) {
            // 个别机型会抛异常，路由就固定为启动时的那条
        }
    }

    private void unregisterAudioDeviceCallback() {
        if (audioDeviceCallback == null) return;
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            try {
                am.unregisterAudioDeviceCallback(audioDeviceCallback);
            } catch (Throwable ignored) {
            }
        }
        audioDeviceCallback = null;
    }

    private void onOutputRouteMaybeChanged() {
        int route = OutputRoute.detect(this);
        if (route == effectRoute) return;
        // 先把当前路径上的改动落盘，再切到新路径的配置
        saveActiveRouteState();
        effectRoute = route;
        applyRouteConfig();
        if (currentPage == PAGE_EFFECT) refreshEffectPage();
    }

    /** 按当前输出路径恢复配置：有记忆就用记忆，没有就用「场景预设 + 设备基线」 */
    private void applyRouteConfig() {
        // 低音上限跟着输出路径走：外放 30%、蓝牙 60%、有线/USB 不限
        soundEffects.setBassCap(SoundPresetStore.bassCap(effectRoute));
        SoundPreset saved = SoundPresetStore.isDeviceMemoryEnabled(this)
                ? SoundPresetStore.loadRouteState(this, effectRoute) : null;
        if (saved != null) {
            activePresetId = saved.id == null || saved.id.isEmpty() ? "flat" : saved.id;
            applyPresetToEngine(saved);
        } else {
            applyScenePreset(activePresetId);
        }
        updateSystemTakeover();
    }

    private void applyScenePreset(String id) {
        SoundPreset scene = SoundPresetStore.findPreset(this, id);
        if (scene == null) scene = SoundPresetStore.findPreset(this, "flat");
        if (scene == null) return;
        activePresetId = scene.id;
        applyPresetToEngine(mergeWithBaseline(scene, effectRoute));
    }

    /** 把一条预设的所有参数推给引擎；freq/Q 为 null 时回到 ISO 默认 */
    private void applyPresetToEngine(SoundPreset p) {
        soundEffects.setEqGains(p.eq);
        if (p.eqFreq == null && p.eqQ == null) {
            soundEffects.resetEqParams();
        } else {
            soundEffects.setEqParams(p.eqFreq, p.eqQ);
        }
        soundEffects.setHighPassHz(p.highPassHz);
        soundEffects.setPreampDb(p.preampDb);
        soundEffects.setBass(p.bass);
        soundEffects.setWidth(p.width);
        soundEffects.setCrossfeed(p.crossfeed);
        soundEffects.setCenterCancel(p.centerCancel);
        soundEffects.setReverbMix(p.reverbMix);
        soundEffects.setReverbDecay(p.reverbDecay);
    }

    /**
     * 设备修正层叠加：高通取两者较大值（设备保护优先），EQ 与预增益相加。
     * 这样「通勤」在外放上会多一点高通，在 USB DAC 上基本原样。
     */
    private SoundPreset mergeWithBaseline(SoundPreset scene, int route) {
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

    private void saveActiveRouteState() {
        if (soundEffects == null) return;
        if (!SoundPresetStore.isDeviceMemoryEnabled(this)) return;
        SoundPreset p = currentParamsAsPreset();
        p.id = activePresetId;
        p.category = SoundPreset.CATEGORY_SCENE;
        p.modified = isActiveModified();
        SoundPresetStore.saveRouteState(this, effectRoute, p);
    }

    private SoundPreset currentParamsAsPreset() {
        SoundPreset p = new SoundPreset();
        p.eq = soundEffects.getEqGains();
        p.eqFreq = soundEffects.getEqFreqs();
        p.eqQ = soundEffects.getEqQs();
        p.highPassHz = soundEffects.getHighPassHz();
        p.preampDb = soundEffects.getPreampDb();
        p.bass = soundEffects.getBass();
        p.width = soundEffects.getWidth();
        p.crossfeed = soundEffects.getCrossfeed();
        p.centerCancel = soundEffects.getCenterCancel();
        p.reverbMix = soundEffects.getReverbMix();
        p.reverbDecay = soundEffects.getReverbDecay();
        return p;
    }

    private boolean isActiveModified() {
        SoundPreset scene = SoundPresetStore.findPreset(this, activePresetId);
        if (scene == null) return false;
        return !mergeWithBaseline(scene, effectRoute).sameParams(currentParamsAsPreset());
    }

    /** 三档：自动让位 / 始终软件 / 始终系统。只有 API 32+ 的 Spatializer 够格做自动判断 */
    private void updateSystemTakeover() {
        if (soundEffects == null) return;
        boolean takeover;
        if (systemEffectMode == SYSTEM_EFFECT_SYSTEM) {
            takeover = true;
        } else if (systemEffectMode == SYSTEM_EFFECT_SOFTWARE) {
            takeover = false;
        } else {
            takeover = SystemEffectDetector.detect(this).active;
        }
        soundEffects.setSystemTakeover(takeover);
    }

    private void saveSystemEffectMode() {
        getSharedPreferences(PREF_SETTINGS, MODE_PRIVATE).edit()
                .putInt(KEY_SYSTEM_EFFECT_MODE, systemEffectMode).apply();
    }

    /**
     * 响度缓存键：平台 + 歌曲 id + 实际音质。同一首歌不同音质是不同母带/响度，
     * 混用一个键会把 320k 测出来的响度套到 128k 上，切音质瞬间音量会偏掉好几 dB。
     */
    private String loudnessKey(MusicTrack track) {
        String id = TextUtils.isEmpty(track.id)
                ? String.valueOf(track.url == null ? 0 : track.url.hashCode()) : track.id;
        String quality = TextUtils.isEmpty(pickedQuality) ? QUALITIES[qualityIndex] : pickedQuality;
        return track.source + ":" + id + ":" + quality;
    }

    private void initEffectPage() {
        if (effectPage == null) return;
        effectPage.findViewById(R.id.btnEffectBack).setOnClickListener(v -> onBackPressed());
        effectCustomList = effectPage.findViewById(R.id.effectCustomList);
        effectCustomSection = effectPage.findViewById(R.id.effectCustomSection);
        effectTabGalaxy = effectPage.findViewById(R.id.effectTabGalaxy);
        effectTabViper = effectPage.findViewById(R.id.effectTabViper);
        effectTabAmbient = effectPage.findViewById(R.id.effectTabAmbient);
        effectTabConfig = effectPage.findViewById(R.id.effectTabConfig);
        effectGalaxyList = effectPage.findViewById(R.id.effectGalaxyList);
        effectViperGrid = effectPage.findViewById(R.id.effectViperGrid);
        effectAmbientList = effectPage.findViewById(R.id.effectAmbientList);
        effectHeroDots = effectPage.findViewById(R.id.effectHeroDots);
        effectHeroView = effectPage.findViewById(R.id.effectHeroView);
        effectScroll = effectPage.findViewById(R.id.effectScroll);
        tvEffectTabGalaxy = effectPage.findViewById(R.id.tvEffectTabGalaxy);
        tvEffectTabViper = effectPage.findViewById(R.id.tvEffectTabViper);
        tvEffectTabAmbient = effectPage.findViewById(R.id.tvEffectTabAmbient);
        tvEffectTabConfig = effectPage.findViewById(R.id.tvEffectTabConfig);
        indEffectTabGalaxy = effectPage.findViewById(R.id.indEffectTabGalaxy);
        indEffectTabViper = effectPage.findViewById(R.id.indEffectTabViper);
        indEffectTabAmbient = effectPage.findViewById(R.id.indEffectTabAmbient);
        indEffectTabConfig = effectPage.findViewById(R.id.indEffectTabConfig);
        tvHeroName = effectPage.findViewById(R.id.tvHeroName);
        tvHeroDesc = effectPage.findViewById(R.id.tvHeroDesc);
        btnHeroUse = effectPage.findViewById(R.id.btnHeroUse);
        ivHeroIcon = effectPage.findViewById(R.id.ivHeroIcon);
        tvEffectEnabledTitle = effectPage.findViewById(R.id.tvEffectEnabledTitle);
        tvEffectEnabledSub = effectPage.findViewById(R.id.tvEffectEnabledSub);
        ivEffectBottomIcon = effectPage.findViewById(R.id.ivEffectBottomIcon);
        swEffectEnabled = effectPage.findViewById(R.id.swEffectEnabled);
        effectPage.findViewById(R.id.tabEffectGalaxy).setOnClickListener(v -> onEffectTabClicked(0));
        effectPage.findViewById(R.id.tabEffectViper).setOnClickListener(v -> onEffectTabClicked(1));
        effectPage.findViewById(R.id.tabEffectAmbient).setOnClickListener(v -> onEffectTabClicked(2));
        effectPage.findViewById(R.id.tabEffectConfig).setOnClickListener(v -> onEffectTabClicked(3));
        // 轮播卡片：点卡片切下一个，点「使用」直接套用当前展示的预设
        View heroCard = effectPage.findViewById(R.id.effectHeroCard);
        if (heroCard != null) {
            heroCard.setOnClickListener(v -> {
                heroIndex = (heroIndex + 1) % EFFECT_HERO_PRESETS.length;
                renderEffectHero();
            });
        }
        if (btnHeroUse != null) {
            btnHeroUse.setOnClickListener(v -> {
                if (EFFECT_HERO_PRESETS.length == 0) return;
                applyEffectPreset(EFFECT_HERO_PRESETS[heroIndex % EFFECT_HERO_PRESETS.length]);
            });
        }
        if (swEffectEnabled != null) {
            swEffectEnabled.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (bindingEffectSwitch) return;
                // 开关就是原来的旁通位取反：关掉 = 旁通，声音直出
                setUserBypass(!isChecked);
            });
        }
        effectModeList = effectPage.findViewById(R.id.effectModeList);
        effectEqView = effectPage.findViewById(R.id.effectEqView);
        tvEffectHighPass = effectPage.findViewById(R.id.tvEffectHighPass);
        tvEffectTarget = effectPage.findViewById(R.id.tvEffectTarget);
        tvEffectLimiter = effectPage.findViewById(R.id.tvEffectLimiter);
        tvEffectLoudnessGain = effectPage.findViewById(R.id.tvEffectLoudnessGain);
        tvEffectRoute = effectPage.findViewById(R.id.tvEffectRoute);
        effectStatusBar = effectPage.findViewById(R.id.effectStatusBar);
        tvEffectStatus = effectPage.findViewById(R.id.tvEffectStatus);
        swEffectLoudness = effectPage.findViewById(R.id.swEffectLoudness);
        swEffectDeviceMemory = effectPage.findViewById(R.id.swEffectDeviceMemory);
        swEffectFine = effectPage.findViewById(R.id.swEffectFine);
        swSystemCompat = effectPage.findViewById(R.id.swSystemCompat);
        tvCompatSummary = effectPage.findViewById(R.id.tvCompatSummary);
        tvCompatStatus = effectPage.findViewById(R.id.tvCompatStatus);
        swSystemCompat.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingCompatSwitch) return;
            if (audioCompat != null) audioCompat.setCompatEnabled(isChecked);
            refreshEffectPage();
        });
        effectPage.findViewById(R.id.btnCompatOpenSettings).setOnClickListener(v -> {
            if (audioCompat == null) return;
            if (!audioCompat.openSystemSettings(this)) {
                toast(getString(R.string.music_compat_open_failed));
            }
        });
        effectPage.findViewById(R.id.btnCompatRecheck).setOnClickListener(v -> {
            if (audioCompat != null) audioCompat.refresh("manual");
            refreshEffectPage();
            toast(getString(R.string.music_compat_rechecked));
        });
        effectFinePanel = effectPage.findViewById(R.id.effectFinePanel);
        tvEffectFineBand = effectPage.findViewById(R.id.tvEffectFineBand);
        sbEffectFreq = effectPage.findViewById(R.id.sbEffectFreq);
        tvEffectFreq = effectPage.findViewById(R.id.tvEffectFreq);
        sbEffectQ = effectPage.findViewById(R.id.sbEffectQ);
        tvEffectQ = effectPage.findViewById(R.id.tvEffectQ);
        sbEffectBass = effectPage.findViewById(R.id.sbEffectBass);
        tvEffectBass = effectPage.findViewById(R.id.tvEffectBass);
        tvEffectCenter = effectPage.findViewById(R.id.tvEffectCenter);
        sbEffectReverb = effectPage.findViewById(R.id.sbEffectReverb);
        tvEffectReverb = effectPage.findViewById(R.id.tvEffectReverb);
        tvEffectCrossfeed = effectPage.findViewById(R.id.tvEffectCrossfeed);
        sbEffectWidth = effectPage.findViewById(R.id.sbEffectWidth);
        tvEffectWidth = effectPage.findViewById(R.id.tvEffectWidth);
        sbEffectQuickBass = effectPage.findViewById(R.id.sbEffectQuickBass);
        sbEffectQuickTreble = effectPage.findViewById(R.id.sbEffectQuickTreble);
        sbEffectQuickVocal = effectPage.findViewById(R.id.sbEffectQuickVocal);
        tvEffectQuickBass = effectPage.findViewById(R.id.tvEffectQuickBass);
        tvEffectQuickTreble = effectPage.findViewById(R.id.tvEffectQuickTreble);
        tvEffectQuickVocal = effectPage.findViewById(R.id.tvEffectQuickVocal);

        effectEqView.setOnGainChanged(new EffectEqView.OnGainChanged() {
            @Override
            public void onBandSelected(int band) {
                effectFineBand = band;
                if (swEffectFine != null && swEffectFine.isChecked()) refreshFinePanel();
            }

            @Override
            public void onGainChanged(int band, float db) {
                soundEffects.setEqBand(band, db);
                // 拖动过程中只更新「已修改」角标，重建列表会卡手
                updatePresetBadges();
                if (swEffectFine != null && swEffectFine.isChecked()) refreshFinePanel();
            }

            @Override
            public void onGainCommitted() {
                saveActiveRouteState();
                refreshEffectPage();
            }
        });

        effectPage.findViewById(R.id.rowEffectHighPass).setOnClickListener(v -> cycleHighPass());

        swEffectLoudness.setOnCheckedChangeListener((buttonView, isChecked) -> {
            soundEffects.setLoudnessEnabled(isChecked);
            refreshEffectPage();
        });
        swEffectDeviceMemory.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SoundPresetStore.setDeviceMemoryEnabled(this, isChecked);
            if (isChecked) saveActiveRouteState();
        });
        swEffectFine.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (effectFinePanel != null) {
                effectFinePanel.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            }
            if (isChecked) {
                effectEqView.setActiveBand(effectFineBand);
                refreshFinePanel();
            }
        });

        bindFineSliders();
        bindEnhanceSliders();
        bindQuickSliders();

        effectPage.findViewById(R.id.rowEffectCenter).setOnClickListener(v -> cycleCenterCancel());
        effectPage.findViewById(R.id.rowEffectCrossfeed).setOnClickListener(v -> cycleCrossfeed());
        effectPage.findViewById(R.id.rowEffectManage).setOnClickListener(v -> showEffectManageSheet());

        effectPage.findViewById(R.id.rowEffectTarget).setOnClickListener(v -> cycleTargetLufs());
        effectPage.findViewById(R.id.rowEffectLimiter).setOnClickListener(v -> {
            soundEffects.setLimiterEnabled(!soundEffects.isLimiterEnabled());
            refreshEffectPage();
        });
        effectPage.findViewById(R.id.btnEffectTakeBack).setOnClickListener(v -> {
            systemEffectMode = SYSTEM_EFFECT_SOFTWARE;
            saveSystemEffectMode();
            updateSystemTakeover();
            refreshEffectPage();
        });

        buildModeRows();
        buildPresetCards();
    }

    // ------------------------------------------------------------------ 快速调节 / 高级设置

    /** 三个滑块各管一段 EQ，映射表在 {@link #QUICK_BASS_BANDS} 等常量里 */
    private void bindQuickSliders() {
        bindQuickSlider(sbEffectQuickBass, tvEffectQuickBass, QUICK_BASS_BANDS);
        bindQuickSlider(sbEffectQuickTreble, tvEffectQuickTreble, QUICK_TREBLE_BANDS);
        bindQuickSlider(sbEffectQuickVocal, tvEffectQuickVocal, QUICK_VOCAL_BANDS);
    }

    private void bindQuickSlider(final SeekBar sb, final TextView tv, final int[] bands) {
        if (sb == null) return;
        sb.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                applyQuickBands(bands, progressToDb(progress));
                if (tv != null) tv.setText(quickDbText(progress));
                // 高级面板里的 EQ 曲线跟着动，用户展开时看到的是同一条曲线
                if (effectEqView != null) effectEqView.setGains(soundEffects.getEqGains());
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
    private void applyQuickBands(int[] bands, float db) {
        if (bands == null || bands.length == 0) return;
        float[] gains = soundEffects.getEqGains();
        for (int band : bands) {
            if (band >= 0 && band < gains.length) gains[band] = db;
        }
        soundEffects.setEqGains(gains);
    }

    private void syncQuickSliders() {
        syncQuickSlider(sbEffectQuickBass, tvEffectQuickBass, QUICK_BASS_BANDS);
        syncQuickSlider(sbEffectQuickTreble, tvEffectQuickTreble, QUICK_TREBLE_BANDS);
        syncQuickSlider(sbEffectQuickVocal, tvEffectQuickVocal, QUICK_VOCAL_BANDS);
    }

    /** 一组频段取平均回填滑块，预设切换后滑块跟着变 */
    private void syncQuickSlider(SeekBar sb, TextView tv, int[] bands) {
        if (sb == null || bands == null || bands.length == 0) return;
        float[] gains = soundEffects.getEqGains();
        float sum = 0f;
        for (int band : bands) {
            if (band >= 0 && band < gains.length) sum += gains[band];
        }
        int progress = dbToProgress(sum / bands.length);
        sb.setProgress(progress);
        if (tv != null) tv.setText(quickDbText(progress));
    }

    /** 参数 EQ：频率走对数映射（20Hz–20kHz），Q 也是对数（0.3–8） */
    private void bindFineSliders() {
        sbEffectFreq.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float freq = freqFromProgress(progress);
                tvEffectFreq.setText(formatFreq(freq));
                soundEffects.setEqBandParams(effectFineBand, freq, soundEffects.getEqQs()[effectFineBand]);
                effectEqView.setBandFreqs(soundEffects.getEqFreqs());
                updatePresetBadges();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
                refreshFinePanel();
            }
        });
        sbEffectQ.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float q = qFromProgress(progress);
                tvEffectQ.setText(String.format(Locale.US, "%.2f", q));
                soundEffects.setEqBandParams(effectFineBand,
                        soundEffects.getEqFreqs()[effectFineBand], q);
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
    private void bindEnhanceSliders() {
        sbEffectBass.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                soundEffects.setBass(progress / 100f);
                tvEffectBass.setText(progress + "%");
                updatePresetBadges();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
            }
        });
        sbEffectReverb.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                soundEffects.setReverbMix(progress / 100f);
                tvEffectReverb.setText(progress + "%");
                updatePresetBadges();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
            }
        });
        sbEffectWidth.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                soundEffects.setWidth(progress / 100f);
                tvEffectWidth.setText(progress + "%");
                updatePresetBadges();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveActiveRouteState();
            }
        });
    }

    private void refreshFinePanel() {
        if (effectFinePanel == null || tvEffectFineBand == null) return;
        float[] freqs = soundEffects.getEqFreqs();
        float[] qs = soundEffects.getEqQs();
        float[] gains = soundEffects.getEqGains();
        int band = effectFineBand < 0 || effectFineBand >= SoundEffectEngine.EQ_BANDS ? 0 : effectFineBand;
        effectFineBand = band;
        tvEffectFineBand.setText(getString(R.string.music_effect_fine_band,
                formatFreq(freqs[band]) + " · " + String.format(Locale.US, "%+.1fdB", gains[band])));
        sbEffectFreq.setProgress(freqProgress(freqs[band]));
        sbEffectQ.setProgress(qProgress(qs[band]));
        tvEffectFreq.setText(formatFreq(freqs[band]));
        tvEffectQ.setText(String.format(Locale.US, "%.2f", qs[band]));
    }

    private void cycleCenterCancel() {
        float k = soundEffects.getCenterCancel();
        float next;
        if (k <= 0.01f) next = 0.25f;
        else if (k < 0.3f) next = 0.5f;
        else if (k < 0.8f) next = 1f;
        else next = 0f;
        soundEffects.setCenterCancel(next);
        saveActiveRouteState();
        refreshEffectPage();
    }

    private void cycleCrossfeed() {
        float g = soundEffects.getCrossfeed();
        float next;
        if (g <= 0.01f) next = 0.6f;
        else if (g < 0.65f) next = 0.71f;
        else if (g < 0.8f) next = 0.84f;
        else next = 0f;
        soundEffects.setCrossfeed(next);
        saveActiveRouteState();
        refreshEffectPage();
    }

    private static float freqFromProgress(int progress) {
        return (float) (20.0 * Math.pow(1000.0, progress / 100.0));
    }

    private static int freqProgress(float freq) {
        double p = 100.0 * Math.log(freq / 20.0) / Math.log(1000.0);
        return (int) Math.max(0, Math.min(100, Math.round(p)));
    }

    private static float qFromProgress(int progress) {
        return (float) (0.3 * Math.pow(8.0 / 0.3, progress / 100.0));
    }

    private static int qProgress(float q) {
        double p = 100.0 * Math.log(q / 0.3) / Math.log(8.0 / 0.3);
        return (int) Math.max(0, Math.min(100, Math.round(p)));
    }

    private static String formatFreq(float freq) {
        if (freq < 1000f) return Math.round(freq) + "Hz";
        return String.format(Locale.US, "%.1fkHz", freq / 1000f).replace(".0kHz", "kHz");
    }

    private static String centerLabel(float k) {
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

    private static String crossfeedLabel(float g) {
        if (g <= 0.01f) return "关闭";
        if (g < 0.65f) return "轻";
        if (g < 0.8f) return "标准";
        return "强";
    }

    /** SeekBar 只关心进度变化与抬手，起点不用处理 */
    private abstract static class SimpleSeekListener implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
        }
    }

    // ------------------------------------------------------------------ 预设管理

    private void showEffectManageSheet() {
        final Dialog dialog = showBottomSheet(R.layout.music_effect_manage_sheet);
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

    private void showSavePresetDialog() {
        final EditText input = new EditText(this);
        input.setHint(R.string.music_effect_save_hint);
        SoundPreset current = SoundPresetStore.findPreset(this, activePresetId);
        if (current != null) {
            input.setText(current.nameRes != 0 ? getString(current.nameRes) : current.name);
            input.setSelection(input.getText().length());
        }
        new android.app.AlertDialog.Builder(this)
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
                    SoundPresetStore.saveCustom(this, p);
                    activePresetId = p.id;
                    buildPresetCards();
                    refreshEffectPage();
                    toast(getString(R.string.music_effect_saved, name));
                })
                .setNegativeButton(R.string.music_cancel, null)
                .show();
    }

    /** 恢复默认 = 丢掉当前路由的记忆，回到「场景预设 + 设备基线」 */
    private void resetToPresetDefault() {
        SoundPresetStore.clearRouteState(this, effectRoute);
        SoundPreset scene = SoundPresetStore.findPreset(this, activePresetId);
        if (scene == null) activePresetId = "flat";
        applyScenePreset(activePresetId);
        refreshEffectPage();
        toast(getString(R.string.music_effect_reset_done));
    }

    // ------------------------------------------------------------------ 音乐板块备份与同步

    /** 设置页「备份音乐数据」行副标题：显示本机当前可备份的数据统计 */
    private void refreshMusicBackupLabel() {
        TextView tv = findViewById(R.id.tvBackupLocal);
        if (tv == null) return;
        MusicBackupUtil.Counts counts = MusicBackupUtil.localCounts(this);
        tv.setText(getString(R.string.music_backup_local) + "：" + counts.describe());
    }

    private void exportMusicBackup() {
        String json = MusicBackupUtil.buildJson(this);
        if (TextUtils.isEmpty(json)) {
            toast(getString(R.string.music_backup_export_failed));
            return;
        }
        pendingMusicBackupJson = json;
        try {
            Calendar c = Calendar.getInstance();
            String name = String.format(Locale.getDefault(), "mbox_music_backup_%04d%02d%02d_%02d%02d.json",
                    c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                    c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, name);
            startActivityForResult(intent, REQUEST_MUSIC_BACKUP_EXPORT);
        } catch (Throwable th) {
            pendingMusicBackupJson = null;
            toast(getString(R.string.music_backup_export_failed));
        }
    }

    private void importMusicBackup() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, REQUEST_MUSIC_BACKUP_IMPORT);
        } catch (Throwable th) {
            toast(getString(R.string.music_backup_read_failed));
        }
    }

    private void handleMusicBackupExportResult(Uri uri) {
        if (uri == null || TextUtils.isEmpty(pendingMusicBackupJson)) return;
        String payload = pendingMusicBackupJson;
        pendingMusicBackupJson = null;
        try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IllegalStateException();
            out.write(payload.getBytes("UTF-8"));
            out.flush();
            MusicBackupUtil.Counts counts = MusicBackupUtil.localCounts(this);
            toast(getString(R.string.music_backup_export_done, counts.describe()));
        } catch (Throwable th) {
            toast(getString(R.string.music_backup_export_failed));
        }
    }

    private void handleMusicBackupImportResult(Uri uri) {
        if (uri == null) return;
        String raw = readTextLimited(uri, 16 * 1024 * 1024);
        MusicBackupUtil.Counts counts = MusicBackupUtil.preview(raw);
        if (counts == null) {
            toast(getString(R.string.music_backup_invalid));
            return;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.music_backup_import)
                .setMessage(getString(R.string.music_backup_import_confirm, counts.describe()))
                .setNegativeButton(R.string.music_cancel, null)
                .setPositiveButton(R.string.music_backup_import_confirm_btn, (dialog, which) -> {
                    try {
                        int restored = MusicBackupUtil.restore(this, raw);
                        // 音源脚本、配置等按新数据重新加载，尽量让恢复结果在当前会话即时生效
                        loadSources();
                        refreshMusicBackupLabel();
                        refreshSettingsLabels();
                        toast(getString(R.string.music_backup_import_done, restored));
                    } catch (Throwable th) {
                        toast(getString(R.string.music_backup_read_failed));
                    }
                })
                .show();
    }

    private void exportPresets() {
        String json = SoundPresetStore.exportJson(this);
        if (TextUtils.isEmpty(json)) {
            toast(getString(R.string.music_effect_export_failed));
            return;
        }
        pendingExportJson = json;
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "mbox_effect_presets.json");
            startActivityForResult(intent, REQUEST_EFFECT_EXPORT);
        } catch (Throwable th) {
            toast(getString(R.string.music_effect_export_failed));
        }
    }

    private void importPresets() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            // 部分机型不给 application/json 过滤，放开成任意文件更稳
            intent.setType("*/*");
            startActivityForResult(intent, REQUEST_EFFECT_IMPORT);
        } catch (Throwable th) {
            toast(getString(R.string.music_effect_import_failed));
        }
    }

    private void handleExportResult(Uri uri) {
        if (uri == null || TextUtils.isEmpty(pendingExportJson)) return;
        try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IllegalStateException();
            out.write(pendingExportJson.getBytes("UTF-8"));
            out.flush();
            toast(getString(R.string.music_effect_export_done));
        } catch (Throwable th) {
            toast(getString(R.string.music_effect_export_failed));
        } finally {
            pendingExportJson = null;
        }
    }

    private void handleImportResult(Uri uri) {
        if (uri == null) return;
        String raw = readTextLimited(uri, 256 * 1024);
        if (TextUtils.isEmpty(raw)) {
            toast(getString(R.string.music_effect_import_failed));
            return;
        }
        int count = SoundPresetStore.importJson(this, raw);
        if (count < 0) {
            toast(getString(R.string.music_effect_import_failed));
        } else if (count == 0) {
            toast(getString(R.string.music_effect_import_empty));
        } else {
            buildPresetCards();
            refreshEffectPage();
            toast(getString(R.string.music_effect_import_done, count));
        }
    }

    private String readTextLimited(Uri uri, int limit) {
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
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

    private void buildModeRows() {
        if (effectModeList == null) return;
        effectModeList.removeAllViews();
        String[] names = {
                getString(R.string.music_effect_system_auto),
                getString(R.string.music_effect_system_software),
                getString(R.string.music_effect_system_system)
        };
        String[] descs = {
                getString(R.string.music_effect_system_auto_desc),
                getString(R.string.music_effect_system_software_desc),
                getString(R.string.music_effect_system_system_desc)
        };
        for (int i = 0; i < names.length; i++) {
            final int mode = i;
            View row = getLayoutInflater().inflate(R.layout.item_effect_mode, effectModeList, false);
            ((TextView) row.findViewById(R.id.tvQualityName)).setText(names[i]);
            ((TextView) row.findViewById(R.id.tvQualityDesc)).setText(descs[i]);
            row.setOnClickListener(v -> {
                systemEffectMode = mode;
                saveSystemEffectMode();
                updateSystemTakeover();
                refreshEffectPage();
            });
            effectModeList.addView(row);
        }
    }

    /**
     * 进音效页，并记住是从哪进来的。设置页进来的要退回设置页，
     * 歌曲抽屉进来的退回播放页，不然从设置点进来再返回会直接跳去播放界面。
     */
    private void openEffectPage(int from) {
        effectReturnPage = from == PAGE_EFFECT ? PAGE_NOW_PLAYING : from;
        // 播放列表浮层盖在页面之上，进二级页前先收起来
        if (panelVisible) hidePanel();
        showPage(PAGE_EFFECT, true);
    }

    /** 音效总开关（底部开关）：true = 旁通（直出，不做任何处理） */
    private void setUserBypass(boolean bypass) {
        if (soundEffects == null) return;
        soundEffects.setUserBypass(bypass);
        refreshEffectPage();
    }

    /** 套用某个预设：顺手把音效总开关打开，再存一次当前路由状态 */
    private void applyEffectPreset(String id) {
        if (soundEffects == null || TextUtils.isEmpty(id)) return;
        if (soundEffects.isUserBypass()) soundEffects.setUserBypass(false);
        applyScenePreset(id);
        saveActiveRouteState();
        refreshEffectPage();
    }

    /** 切换顶部标签：0 乾坤音效 / 1 苍穹音效 / 2 天工音效 / 3 高级配置 */
    private void selectEffectTab(int tab) {
        effectTab = Math.max(0, Math.min(3, tab));
        if (effectTabGalaxy != null) {
            effectTabGalaxy.setVisibility(effectTab == 0 ? View.VISIBLE : View.GONE);
        }
        if (effectTabViper != null) {
            effectTabViper.setVisibility(effectTab == 1 ? View.VISIBLE : View.GONE);
        }
        if (effectTabAmbient != null) {
            effectTabAmbient.setVisibility(effectTab == 2 ? View.VISIBLE : View.GONE);
        }
        if (effectTabConfig != null) {
            effectTabConfig.setVisibility(effectTab == 3 ? View.VISIBLE : View.GONE);
        }
        int active = ThemeUtil.resolveColor(this, R.color.ui_text_primary);
        int idle = ThemeUtil.resolveColor(this, R.color.ui_text_secondary);
        if (tvEffectTabGalaxy != null) tvEffectTabGalaxy.setTextColor(effectTab == 0 ? active : idle);
        if (tvEffectTabViper != null) tvEffectTabViper.setTextColor(effectTab == 1 ? active : idle);
        if (tvEffectTabAmbient != null) tvEffectTabAmbient.setTextColor(effectTab == 2 ? active : idle);
        if (tvEffectTabConfig != null) tvEffectTabConfig.setTextColor(effectTab == 3 ? active : idle);
        if (indEffectTabGalaxy != null) {
            indEffectTabGalaxy.setVisibility(effectTab == 0 ? View.VISIBLE : View.INVISIBLE);
        }
        if (indEffectTabViper != null) {
            indEffectTabViper.setVisibility(effectTab == 1 ? View.VISIBLE : View.INVISIBLE);
        }
        if (indEffectTabAmbient != null) {
            indEffectTabAmbient.setVisibility(effectTab == 2 ? View.VISIBLE : View.INVISIBLE);
        }
        if (indEffectTabConfig != null) {
            indEffectTabConfig.setVisibility(effectTab == 3 ? View.VISIBLE : View.INVISIBLE);
        }
    }

    /** 点顶部标签：切页并回到顶部，避免上一页滚动位置带过来 */
    private void onEffectTabClicked(int tab) {
        selectEffectTab(tab);
        if (effectScroll != null) effectScroll.scrollTo(0, 0);
    }

    /** 二级页：按三个标签重建预设内容 */
    private void buildPresetCards() {
        if (soundEffects == null) return;
        renderEffectHero();
        renderShowcaseList(effectGalaxyList, SoundPresetStore.styles());
        renderViperGrid();
        renderShowcaseList(effectAmbientList, SoundPresetStore.scenes());
        List<SoundPreset> custom = SoundPresetStore.loadCustom(this);
        if (effectCustomSection != null) {
            effectCustomSection.setVisibility(custom.isEmpty() ? View.GONE : View.VISIBLE);
        }
        fillPresetRow(effectCustomList, custom, null);
        updatePresetBadges();
        selectEffectTab(effectTab);
    }

    /** 顶部轮播：三张特色预设，点卡片切下一张，点圆点直达 */
    private void renderEffectHero() {
        if (tvHeroName == null) return;
        int count = EFFECT_HERO_PRESETS.length;
        if (count == 0) return;
        heroIndex = ((heroIndex % count) + count) % count;
        SoundPreset preset = SoundPresetStore.findPreset(this, EFFECT_HERO_PRESETS[heroIndex]);
        if (preset == null) preset = SoundPresetStore.findPreset(this, "flat");
        if (preset != null) {
            tvHeroName.setText(preset.nameRes != 0 ? getString(preset.nameRes) : preset.name);
            if (tvHeroDesc != null) {
                tvHeroDesc.setText(preset.descRes != 0 ? getString(preset.descRes) : preset.summary());
            }
            if (ivHeroIcon != null) ivHeroIcon.setImageResource(presetIcon(preset.id));
        }
        if (effectHeroView != null) effectHeroView.setVariant(heroIndex);
        updateHeroUseState();
        if (effectHeroDots != null) {
            effectHeroDots.removeAllViews();
            for (int i = 0; i < count; i++) {
                final int index = i;
                int size = dp(i == heroIndex ? 8 : 6);
                View dot = new View(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
                lp.setMarginStart(dp(5));
                lp.setMarginEnd(dp(5));
                dot.setLayoutParams(lp);
                dot.setBackgroundResource(R.drawable.bg_effect_dot);
                dot.setAlpha(i == heroIndex ? 1f : 0.28f);
                dot.setClickable(true);
                dot.setOnClickListener(v -> {
                    heroIndex = index;
                    renderEffectHero();
                });
                effectHeroDots.addView(dot);
            }
        }
    }

    private void updateHeroUseState() {
        if (btnHeroUse == null || soundEffects == null || EFFECT_HERO_PRESETS.length == 0) return;
        String id = EFFECT_HERO_PRESETS[heroIndex % EFFECT_HERO_PRESETS.length];
        boolean using = id.equals(activePresetId) && !soundEffects.isUserBypass();
        btnHeroUse.setText(using ? R.string.music_effect_in_use : R.string.music_effect_use);
        btnHeroUse.setBackgroundResource(using
                ? R.drawable.bg_effect_use_pill_on : R.drawable.bg_effect_use_pill);
        btnHeroUse.setTextColor(ThemeUtil.resolveColor(this,
                using ? R.color.ui_on_accent : R.color.ui_accent));
    }

    private void renderShowcaseList(LinearLayout container, List<SoundPreset> presets) {
        if (container == null) return;
        container.removeAllViews();
        for (final SoundPreset preset : presets) {
            View row = getLayoutInflater().inflate(R.layout.item_effect_showcase, container, false);
            ((TextView) row.findViewById(R.id.tvPresetName)).setText(
                    preset.nameRes != 0 ? getString(preset.nameRes) : preset.name);
            ((TextView) row.findViewById(R.id.tvPresetDesc)).setText(
                    preset.descRes != 0 ? getString(preset.descRes) : preset.summary());
            ImageView icon = row.findViewById(R.id.ivPresetIcon);
            if (icon != null) icon.setImageResource(presetIcon(preset.id));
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
    private void renderViperGrid() {
        if (effectViperGrid == null) return;
        effectViperGrid.removeAllViews();
        String[][] cards = {
                {"smart", getString(R.string.music_effect_viper_smart), getString(R.string.music_effect_viper_smart_desc)},
                {"hifi", getString(R.string.music_effect_viper_hifi), getString(R.string.music_effect_viper_hifi_desc)},
                {"spatial", getString(R.string.music_effect_viper_spatial), getString(R.string.music_effect_viper_spatial_desc)},
                {"bass", getString(R.string.music_effect_viper_bass), getString(R.string.music_effect_viper_bass_desc)},
                {"live", getString(R.string.music_effect_viper_live), getString(R.string.music_effect_viper_live_desc)},
                {"vocal", getString(R.string.music_effect_viper_vocal), getString(R.string.music_effect_viper_vocal_desc)}
        };
        LinearLayout rowView = null;
        for (int i = 0; i < cards.length; i++) {
            if (i % 2 == 0) {
                rowView = new LinearLayout(this);
                rowView.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rlp.topMargin = dp(10);
                rowView.setLayoutParams(rlp);
                effectViperGrid.addView(rowView);
            }
            final String presetId = cards[i][0];
            View card = getLayoutInflater().inflate(R.layout.item_effect_viper, rowView, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 2 == 1) {
                lp.leftMargin = dp(10);
                lp.setMarginStart(dp(10));
            }
            card.setLayoutParams(lp);
            ((TextView) card.findViewById(R.id.tvPresetName)).setText(cards[i][1]);
            ((TextView) card.findViewById(R.id.tvPresetDesc)).setText(cards[i][2]);
            ImageView icon = card.findViewById(R.id.ivPresetIcon);
            if (icon != null) icon.setImageResource(presetIcon(presetId));
            card.setTag(presetId);
            card.setOnClickListener(v -> applyEffectPreset(presetId));
            rowView.addView(card);
            // 奇数个时补一个空位，最后一张别被拉满整行
            if (i % 2 == 0 && i == cards.length - 1) {
                View spacer = new View(this);
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, 1, 1f);
                sp.leftMargin = dp(10);
                sp.setMarginStart(dp(10));
                spacer.setLayoutParams(sp);
                rowView.addView(spacer);
            }
        }
        applyViperStates();
    }

    private static int presetIcon(String id) {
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

    private void applyShowcaseStates(LinearLayout list) {
        if (list == null || soundEffects == null) return;
        boolean bypassed = soundEffects.isUserBypass();
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            Object tag = row.getTag();
            boolean selected = tag != null && tag.equals(activePresetId) && !bypassed;
            row.setSelected(selected);
            TextView name = row.findViewById(R.id.tvPresetName);
            if (name != null) {
                name.setTextColor(ThemeUtil.resolveColor(this,
                        selected ? R.color.ui_accent : R.color.ui_text_primary));
            }
            TextView use = row.findViewById(R.id.btnPresetUse);
            if (use != null) {
                use.setText(selected ? R.string.music_effect_in_use : R.string.music_effect_use);
                use.setBackgroundResource(selected
                        ? R.drawable.bg_effect_use_pill_on : R.drawable.bg_effect_use_pill);
                use.setTextColor(ThemeUtil.resolveColor(this,
                        selected ? R.color.ui_on_accent : R.color.ui_accent));
            }
        }
    }

    private void applyViperStates() {
        if (effectViperGrid == null || soundEffects == null) return;
        boolean bypassed = soundEffects.isUserBypass();
        for (int r = 0; r < effectViperGrid.getChildCount(); r++) {
            View row = effectViperGrid.getChildAt(r);
            if (!(row instanceof ViewGroup)) continue;
            ViewGroup group = (ViewGroup) row;
            for (int c = 0; c < group.getChildCount(); c++) {
                View card = group.getChildAt(c);
                Object tag = card.getTag();
                if (tag == null) continue;
                boolean selected = tag.equals(activePresetId) && !bypassed;
                card.setSelected(selected);
                TextView name = card.findViewById(R.id.tvPresetName);
                if (name != null) {
                    name.setTextColor(ThemeUtil.resolveColor(this,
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
    private void buildPresetCards(LinearLayout container, final Runnable afterApply) {
        if (container == null || soundEffects == null) return;
        List<SoundPreset> all = new ArrayList<>(SoundPresetStore.styles());
        all.addAll(SoundPresetStore.features());
        all.addAll(SoundPresetStore.scenes());
        all.addAll(SoundPresetStore.loadCustom(this));
        fillPresetRow(container, all, afterApply);
        updatePresetBadges();
    }

    private void fillPresetRow(LinearLayout container, List<SoundPreset> presets,
                               final Runnable afterApply) {
        if (container == null) return;
        container.removeAllViews();
        for (final SoundPreset preset : presets) {
            View card = getLayoutInflater().inflate(R.layout.item_effect_preset, container, false);
            String label = preset.nameRes != 0 ? getString(preset.nameRes) : preset.name;
            // 卡片副标题优先用人话描述；自定义预设没有描述，才回落到参数摘要
            String desc = preset.descRes != 0 ? getString(preset.descRes) : preset.summary();
            ((TextView) card.findViewById(R.id.tvPresetName)).setText(label);
            ((TextView) card.findViewById(R.id.tvPresetSummary)).setText(desc);
            card.setTag(preset.id);
            ViewGroup.LayoutParams params = card.getLayoutParams();
            if (params instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) params).setMarginEnd(dp(8));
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
    private void showPresetActions(final SoundPreset preset) {
        final boolean custom = preset.category == SoundPreset.CATEGORY_CUSTOM;
        String[] items = custom
                ? new String[]{getString(R.string.music_effect_manage_save), "删除预设"}
                : new String[]{getString(R.string.music_effect_manage_save)};
        new android.app.AlertDialog.Builder(this)
                .setTitle(preset.nameRes != 0 ? getString(preset.nameRes) : preset.name)
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        activePresetId = preset.id;
                        applyScenePreset(preset.id);
                        showSavePresetDialog();
                    } else if (which == 1 && custom) {
                        SoundPresetStore.deleteCustom(this, preset.id);
                        if (preset.id != null && preset.id.equals(activePresetId)) {
                            activePresetId = "flat";
                            applyScenePreset("flat");
                        }
                        buildPresetCards();
                        refreshEffectPage();
                    }
                })
                .show();
    }

    /** 只更新选中态与「已修改」角标，供拖动 EQ 时高频调用 */
    private void updatePresetBadges() {
        boolean modified = isActiveModified();
        applyPresetBadges(effectCustomList, modified);
        applyPresetBadges(effectSheetPresetList, modified);
        applyShowcaseStates(effectGalaxyList);
        applyShowcaseStates(effectAmbientList);
        applyViperStates();
        updateHeroUseState();
    }

    private void applyPresetBadges(LinearLayout list, boolean modified) {
        if (list == null) return;
        for (int i = 0; i < list.getChildCount(); i++) {
            View card = list.getChildAt(i);
            Object tag = card.getTag();
            boolean selected = tag != null && tag.equals(activePresetId);
            card.findViewById(R.id.viewPresetIndicator)
                    .setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            card.findViewById(R.id.tvPresetBadge)
                    .setVisibility(selected && modified ? View.VISIBLE : View.GONE);
        }
    }

    private void refreshEffectPage() {
        if (effectPage == null || soundEffects == null) return;
        updateSystemTakeover();
        refreshCompatBlock();

        boolean takeover = soundEffects.isSystemTakeover();
        if (effectStatusBar != null) {
            effectStatusBar.setVisibility(takeover ? View.VISIBLE : View.GONE);
            if (takeover && tvEffectStatus != null) {
                tvEffectStatus.setText(systemEffectMode == SYSTEM_EFFECT_SYSTEM
                        ? getString(R.string.music_effect_system_passthrough)
                        : getString(R.string.music_effect_system_active));
            }
        }

        // 底部总开关：开着 = 启用当前音效，关着 = 直出（未启用）
        boolean bypassed = soundEffects.isUserBypass();
        if (swEffectEnabled != null) {
            bindingEffectSwitch = true;
            swEffectEnabled.setChecked(!bypassed);
            bindingEffectSwitch = false;
        }
        if (tvEffectEnabledTitle != null) {
            SoundPreset active = SoundPresetStore.findPreset(this, activePresetId);
            String name = active == null ? getString(R.string.music_effect_preset_flat)
                    : (active.nameRes != 0 ? getString(active.nameRes) : active.name);
            tvEffectEnabledTitle.setText(getString(R.string.music_effect_enable_prefix, name));
        }
        if (tvEffectEnabledSub != null) {
            tvEffectEnabledSub.setText(bypassed
                    ? R.string.music_effect_state_off : R.string.music_effect_state_on);
        }

        if (effectModeList != null) {
            for (int i = 0; i < effectModeList.getChildCount(); i++) {
                View row = effectModeList.getChildAt(i);
                ((ImageView) row.findViewById(R.id.ivQualityCheck)).setImageResource(
                        i == systemEffectMode ? R.drawable.bg_effect_check_on : R.drawable.bg_effect_check_off);
            }
        }

        if (effectEqView != null) {
            effectEqView.setGains(soundEffects.getEqGains());
            effectEqView.setBandFreqs(soundEffects.getEqFreqs());
            if (swEffectFine != null && swEffectFine.isChecked()) effectEqView.setActiveBand(effectFineBand);
        }
        updatePresetBadges();
        syncQuickSliders();
        if (swEffectFine != null && swEffectFine.isChecked()) refreshFinePanel();

        if (sbEffectBass != null) {
            sbEffectBass.setProgress(Math.round(soundEffects.getBass() * 100f));
            tvEffectBass.setText(Math.round(soundEffects.getBass() * 100f) + "%");
        }
        if (sbEffectReverb != null) {
            sbEffectReverb.setProgress(Math.round(soundEffects.getReverbMix() * 100f));
            tvEffectReverb.setText(Math.round(soundEffects.getReverbMix() * 100f) + "%");
        }
        if (sbEffectWidth != null) {
            sbEffectWidth.setProgress(Math.round(soundEffects.getWidth() * 100f));
            tvEffectWidth.setText(Math.round(soundEffects.getWidth() * 100f) + "%");
        }
        if (tvEffectCenter != null) {
            tvEffectCenter.setText(centerLabel(soundEffects.getCenterCancel()));
        }
        if (tvEffectCrossfeed != null) {
            tvEffectCrossfeed.setText(soundEffects.isMultichannel()
                    ? getString(R.string.music_effect_multichannel)
                    : crossfeedLabel(soundEffects.getCrossfeed()));
        }

        float hp = soundEffects.getHighPassHz();
        if (tvEffectHighPass != null) {
            tvEffectHighPass.setText(hp > 0f
                    ? Math.round(hp) + "Hz" : getString(R.string.music_effect_high_pass_off));
        }
        if (tvEffectTarget != null) {
            tvEffectTarget.setText(String.format(Locale.US, "%.0f LUFS", soundEffects.getTargetLufs()));
        }
        if (tvEffectLimiter != null) {
            tvEffectLimiter.setText(soundEffects.isLimiterEnabled()
                    ? getString(R.string.music_effect_limiter_on)
                    : getString(R.string.music_effect_limiter_off));
        }
        if (tvEffectLoudnessGain != null) {
            if (!soundEffects.isLoudnessEnabled()) {
                tvEffectLoudnessGain.setText(getString(R.string.music_effect_off));
            } else if (Math.abs(soundEffects.getLoudnessGainDb()) < 0.05f) {
                tvEffectLoudnessGain.setText(getString(R.string.music_effect_loudness_waiting));
            } else {
                tvEffectLoudnessGain.setText(String.format(Locale.US, "%+.1f dB",
                        soundEffects.getLoudnessGainDb()));
            }
        }
        if (tvEffectRoute != null) tvEffectRoute.setText(OutputRoute.labelRes(effectRoute));
        if (swEffectLoudness != null) swEffectLoudness.setChecked(soundEffects.isLoudnessEnabled());
        if (swEffectDeviceMemory != null) {
            swEffectDeviceMemory.setChecked(SoundPresetStore.isDeviceMemoryEnabled(this));
        }
    }

    /** 系统音效兼容状态块：只展示可验证的事实，不宣称厂商音效已开启 */
    private void refreshCompatBlock() {
        if (audioCompat == null || swSystemCompat == null) return;
        CompatState state = audioCompat.getState();
        bindingCompatSwitch = true;
        swSystemCompat.setChecked(state.compatEnabled);
        bindingCompatSwitch = false;
        if (tvCompatSummary != null) {
            tvCompatSummary.setText(state.compatEnabled
                    ? R.string.music_compat_summary_on
                    : R.string.music_compat_summary_off);
        }
        if (tvCompatStatus == null) return;
        String sessionText = state.sessionAppOwned
                ? getString(R.string.music_compat_session_app, state.sessionId)
                : getString(R.string.music_compat_session_default);
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.music_compat_session_line, sessionText));
        sb.append('\n').append(getString(state.spatializerActive
                ? R.string.music_compat_spatial_on
                : R.string.music_compat_spatial_off));
        if (state.vendorEntryDetected) {
            sb.append('\n').append(getString(R.string.music_compat_vendor_detected,
                    state.detectedLabels()));
        } else {
            sb.append('\n').append(getString(R.string.music_compat_vendor_none));
        }
        sb.append('\n').append(getString(R.string.music_compat_vendor_unknown));
        sb.append('\n').append(getString(R.string.music_compat_note));
        tvCompatStatus.setText(sb.toString());
    }

    private void cycleHighPass() {
        float hp = soundEffects.getHighPassHz();
        float next;
        if (hp <= 0f) next = 60f;
        else if (hp < 70f) next = 80f;
        else if (hp < 90f) next = 100f;
        else if (hp < 110f) next = 120f;
        else next = 0f;
        soundEffects.setHighPassHz(next);
        saveActiveRouteState();
        refreshEffectPage();
    }

    private void cycleTargetLufs() {
        float current = soundEffects.getTargetLufs();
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
        soundEffects.setTargetLufs(SoundEffectEngine.TARGET_LUFS[index]);
        refreshEffectPage();
    }

    /** 一级入口：预设 + 低音/高音双滑块 + 旁通，覆盖轻量需求 */
    private void showEffectSheet() {
        if (soundEffects == null) return;
        final Dialog dialog = showBottomSheet(R.layout.music_effect_sheet);
        dialog.findViewById(R.id.effectSheetScrim).setOnClickListener(v -> dialog.dismiss());

        final LinearLayout presetList = dialog.findViewById(R.id.sheetPresetList);
        effectSheetPresetList = presetList;
        dialog.setOnDismissListener(d -> effectSheetPresetList = null);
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
                tvBass.setText(quickDbText(progress));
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
                tvTreble.setText(quickDbText(progress));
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
            openEffectPage(currentPage);
        });
    }

    /** 快捷滑块是「组」操作：低音管 31/62/125Hz，高音管 4k/8k/16kHz，会覆盖这三段的独立设置 */
    private void applyQuickBand(int from, int to, int progress) {
        float[] gains = soundEffects.getEqGains();
        float db = progressToDb(progress);
        for (int i = from; i <= to && i < gains.length; i++) {
            gains[i] = db;
        }
        soundEffects.setEqGains(gains);
    }

    private void syncQuickSliders(SeekBar bass, SeekBar treble, TextView tvBass, TextView tvTreble) {
        float[] gains = soundEffects.getEqGains();
        int bassProgress = dbToProgress((gains[0] + gains[1] + gains[2]) / 3f);
        int trebleProgress = dbToProgress((gains[7] + gains[8] + gains[9]) / 3f);
        bass.setProgress(bassProgress);
        treble.setProgress(trebleProgress);
        tvBass.setText(quickDbText(bassProgress));
        tvTreble.setText(quickDbText(trebleProgress));
    }

    private static int progressToDb(int progress) {
        return progress - 6;
    }

    private static int dbToProgress(float db) {
        int v = Math.round(db) + 6;
        if (v < 0) v = 0;
        if (v > 12) v = 12;
        return v;
    }

    private static String quickDbText(int progress) {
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
        long pos = lyricPosition();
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

    private void updateModeLabel() {
        if (btnPanelMode != null) {
            btnPanelMode.setImageResource(playMode == MODE_SINGLE
                    ? R.drawable.ic_music_mode_single : R.drawable.ic_music_mode_sequence);
        }
    }

    // ------------------------------------------------------------------ 页面切换

    private void showPage(int page, boolean animate) {
        if (page == PAGE_NOW_PLAYING && panelVisible) hidePanel();
        // 离开歌词页时退出校准态，免得辅助线和提示条留在别的页面上
        if (page != PAGE_LYRIC && lyricCalibrating) exitLyricCalibration();
        // 逐字刷新只在歌词页跑，离开就停，别在后台空转
        if (page != PAGE_LYRIC) stopLyricTicker();
        // 设置页的状态文字/开关每次进来都按磁盘上的配置重刷一遍
        if (page == PAGE_SETTINGS) {
            refreshSettingsLabels();
            refreshAudioCacheLimitLabel();
            refreshCacheLabels();
        } else if (page == PAGE_PLAY_SETTINGS) refreshPlaySettings();
        else if (page == PAGE_DESKTOP_LYRIC) refreshDesktopLyricLabels();
        else if (page == PAGE_MUSIC_STATS) buildStatsPage(true);
        else if (page == PAGE_QUALITY) refreshQualitySettings();
        else if (page == PAGE_EFFECT) refreshEffectPage();
        else if (page == PAGE_MINE) refreshMineTitle();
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
        applyDesktopLyricSetting(false);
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

    /** 打开当前曲目的评论抽屉：默认「最热」，没有数据时自动回退到「最新」 */
    private void showCommentSheet() {
        final MusicTrack track = currentTrack();
        if (track == null) {
            toast(getString(R.string.music_playlist_empty));
            return;
        }
        if (commentDialog != null && commentDialog.isShowing()) return;
        if (track.isLocal() || TextUtils.isEmpty(track.id)) {
            toast(getString(R.string.music_comment_empty));
            return;
        }
        commentTrack = track;
        commentKey = track.source + ":" + track.id;
        commentHot = true;
        commentAutoFallback = true;
        commentPage = 1;
        commentHasMore = true;
        commentLoading = false;
        commentFooterView = null;

        final Dialog dialog = showBottomSheet(R.layout.music_comment_sheet);
        commentDialog = dialog;
        commentList = dialog.findViewById(R.id.commentList);
        commentScroll = dialog.findViewById(R.id.commentScroll);
        tvCommentSong = dialog.findViewById(R.id.tvCommentSong);
        tvCommentSub = dialog.findViewById(R.id.tvCommentSub);
        btnCommentHot = dialog.findViewById(R.id.btnCommentHot);
        btnCommentNew = dialog.findViewById(R.id.btnCommentNew);
        tvCommentSong.setText(track.title);
        tvCommentSub.setText(track.artist + " · " + PlatformApi.displayName(track.source));
        dialog.findViewById(R.id.commentScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnCommentClose).setOnClickListener(v -> dialog.dismiss());
        btnCommentHot.setOnClickListener(v -> switchCommentTab(true));
        btnCommentNew.setOnClickListener(v -> switchCommentTab(false));
        updateCommentTabs();
        commentScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                if (commentLoading || !commentHasMore || commentScroll == null) return;
                View child = commentScroll.getChildAt(0);
                if (child == null) return;
                int maxScroll = child.getHeight() - commentScroll.getHeight();
                if (maxScroll <= 0) return;
                if (scrollY >= maxScroll - dp(120)) loadCommentPage(false);
            }
        });
        dialog.setOnDismissListener(d -> {
            if (commentDialog == dialog) {
                commentDialog = null;
                commentList = null;
                commentScroll = null;
                commentFooterView = null;
                commentToken++;
            }
        });
        loadCommentPage(true);
    }

    /** 抽屉开着时切歌：重置到第一页重新拉当前曲目的评论 */
    private void reloadCommentSheet(MusicTrack track) {
        if (commentDialog == null || !commentDialog.isShowing()) return;
        if (track == null || track.isLocal() || TextUtils.isEmpty(track.id)) return;
        commentTrack = track;
        commentKey = track.source + ":" + track.id;
        commentHot = true;
        commentAutoFallback = true;
        commentPage = 1;
        commentHasMore = true;
        commentLoading = false;
        commentToken++;
        commentFooterView = null;
        if (tvCommentSong != null) tvCommentSong.setText(track.title);
        if (tvCommentSub != null) {
            tvCommentSub.setText(track.artist + " · " + PlatformApi.displayName(track.source));
        }
        updateCommentTabs();
        loadCommentPage(true);
    }

    private void switchCommentTab(boolean hot) {
        if (commentHot == hot) return;
        commentHot = hot;
        commentAutoFallback = false;
        commentLoading = false;
        commentToken++;
        updateCommentTabs();
        loadCommentPage(true);
    }

    private void updateCommentTabs() {
        if (btnCommentHot == null || btnCommentNew == null) return;
        int primary = ThemeUtil.resolveColor(this, R.color.music_sheet_text_primary);
        int secondary = ThemeUtil.resolveColor(this, R.color.music_sheet_text_secondary);
        btnCommentHot.setBackground(GlassSurface.chip(this, commentHot));
        btnCommentNew.setBackground(GlassSurface.chip(this, !commentHot));
        btnCommentHot.setTextColor(commentHot ? primary : secondary);
        btnCommentNew.setTextColor(commentHot ? secondary : primary);
    }

    private void loadCommentPage(final boolean reset) {
        if (commentDialog == null || !commentDialog.isShowing()) return;
        if (commentList == null) return;
        final MusicTrack track = commentTrack;
        if (track == null || TextUtils.isEmpty(track.id)) return;
        if (!reset && (commentLoading || !commentHasMore)) return;
        if (reset) {
            commentLoading = false;
            commentPage = 1;
            commentHasMore = true;
            commentToken++;
            commentFooterView = null;
            commentList.removeAllViews();
            commentList.addView(buildCommentHint(getString(R.string.music_comment_loading)));
        }
        commentLoading = true;
        final int token = ++commentToken;
        final int page = commentPage;
        final boolean hot = commentHot;
        MusicCommentApi.comments(track.source, track.id, page, hot,
                new MusicCommentApi.CommentCallback() {
                    @Override
                    public void onResult(MusicCommentApi.CommentPage result) {
                        if (token != commentToken || commentDialog == null
                                || !commentDialog.isShowing() || commentList == null) return;
                        commentLoading = false;
                        removeCommentFooter();
                        if (reset) commentList.removeAllViews();
                        if (result.total > 0 && tvCommentSub != null) {
                            tvCommentSub.setText(track.artist + " · "
                                    + PlatformApi.displayName(track.source) + " · "
                                    + getString(R.string.music_comment_count, result.total));
                        }
                        if (result.comments.isEmpty()) {
                            if (reset && hot && commentAutoFallback) {
                                commentAutoFallback = false;
                                commentHot = false;
                                updateCommentTabs();
                                loadCommentPage(true);
                                return;
                            }
                            commentHasMore = false;
                            if (reset) {
                                commentList.addView(buildCommentHint(
                                        getString(R.string.music_comment_empty)));
                            } else {
                                addCommentFooter(getString(R.string.music_comment_no_more));
                            }
                            return;
                        }
                        commentAutoFallback = false;
                        for (MusicComment comment : result.comments) addCommentItem(comment);
                        commentPage = page + 1;
                        commentHasMore = page < result.maxPage;
                        addCommentFooter(getString(commentHasMore
                                ? R.string.music_comment_more_hint
                                : R.string.music_comment_no_more));
                    }

                    @Override
                    public void onError(String message) {
                        if (token != commentToken || commentDialog == null
                                || !commentDialog.isShowing() || commentList == null) return;
                        commentLoading = false;
                        removeCommentFooter();
                        if (reset && hot && commentAutoFallback) {
                            commentAutoFallback = false;
                            commentHot = false;
                            updateCommentTabs();
                            loadCommentPage(true);
                            return;
                        }
                        if (reset) {
                            commentList.removeAllViews();
                            commentList.addView(buildCommentRetry(
                                    getString(R.string.music_comment_failed, message)));
                        } else {
                            commentHasMore = false;
                            addCommentFooter(getString(R.string.music_comment_failed, message));
                        }
                    }
                });
    }

    private void addCommentItem(final MusicComment comment) {
        if (commentList == null || comment == null) return;
        View row = getLayoutInflater().inflate(R.layout.item_music_comment, commentList, false);
        ImageView avatar = row.findViewById(R.id.ivCommentAvatar);
        if (!TextUtils.isEmpty(comment.avatar)) {
            avatar.clearColorFilter();
            Glide.with(this).load(comment.avatar).circleCrop()
                    .placeholder(R.drawable.ic_music_artist)
                    .error(R.drawable.ic_music_artist)
                    .into(avatar);
        } else {
            avatar.setImageResource(R.drawable.ic_music_artist);
            avatar.setColorFilter(ThemeUtil.resolveColor(this, R.color.music_sheet_text_tertiary));
        }
        TextView tvUser = row.findViewById(R.id.tvCommentUser);
        tvUser.setText(TextUtils.isEmpty(comment.userName)
                ? getString(R.string.music_comment_unknown_user) : comment.userName);
        TextView tvLike = row.findViewById(R.id.tvCommentLike);
        if (comment.likedCount > 0) {
            tvLike.setText(getString(R.string.music_comment_like, comment.likedCount));
            tvLike.setVisibility(View.VISIBLE);
        } else {
            tvLike.setVisibility(View.GONE);
        }
        TextView tvText = row.findViewById(R.id.tvCommentText);
        tvText.setText(comment.text == null ? "" : comment.text);
        TextView tvReplies = row.findViewById(R.id.tvCommentReplies);
        if (comment.replies != null && !comment.replies.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            int max = Math.min(comment.replies.size(), 2);
            for (int i = 0; i < max; i++) {
                MusicComment reply = comment.replies.get(i);
                if (reply == null) continue;
                if (sb.length() > 0) sb.append("\n");
                sb.append(TextUtils.isEmpty(reply.userName)
                        ? getString(R.string.music_comment_unknown_user) : reply.userName);
                sb.append("：").append(reply.text == null ? "" : reply.text);
            }
            int totalReplies = Math.max(comment.replies.size(), comment.replyNum);
            if (totalReplies > max) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(getString(R.string.music_comment_reply_count, totalReplies));
            }
            if (sb.length() > 0) {
                tvReplies.setText(sb.toString());
                tvReplies.setVisibility(View.VISIBLE);
            }
        }
        TextView tvTime = row.findViewById(R.id.tvCommentTime);
        StringBuilder time = new StringBuilder();
        if (!TextUtils.isEmpty(comment.timeStr)) time.append(comment.timeStr);
        if (!TextUtils.isEmpty(comment.location)) {
            if (time.length() > 0) time.append(" · ");
            time.append(comment.location);
        }
        if (time.length() > 0) {
            tvTime.setText(time.toString());
            tvTime.setVisibility(View.VISIBLE);
        } else {
            tvTime.setVisibility(View.GONE);
        }
        commentList.addView(row);
    }

    private TextView buildCommentHint(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(ThemeUtil.resolveColor(this, R.color.music_sheet_text_tertiary));
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, getResources().getDimension(R.dimen.ts_16));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(8), dp(20), dp(8), dp(20));
        return view;
    }

    private View buildCommentRetry(String text) {
        TextView view = buildCommentHint(text + "\n" + getString(R.string.music_comment_retry));
        view.setClickable(true);
        view.setOnClickListener(v -> loadCommentPage(true));
        return view;
    }

    private void addCommentFooter(String text) {
        removeCommentFooter();
        if (commentList == null) return;
        TextView footer = buildCommentHint(text);
        footer.setPadding(dp(8), dp(12), dp(8), dp(12));
        commentFooterView = footer;
        commentList.addView(footer);
    }

    private void removeCommentFooter() {
        if (commentFooterView != null && commentList != null) {
            commentList.removeView(commentFooterView);
        }
        commentFooterView = null;
    }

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
            showAddToPlaylistSheet(pending, PAGE_NOW_PLAYING, null);
        });
        dialog.findViewById(R.id.btnPlayerTrackDownload).setOnClickListener(v -> {
            dialog.dismiss();
            toast(getString(R.string.mine_toast_soon));
        });

        ((TextView) dialog.findViewById(R.id.tvPlayerTrackArtistRow)).setText(
                getString(R.string.music_artist_prefix) + track.artist);
        dialog.findViewById(R.id.rowPlayerTrackArtist).setOnClickListener(v -> {
            dialog.dismiss();
            openSearchPage(SEARCH_SCOPE_GLOBAL, "", track.artist);
            commitPageSearch();
        });

        ((TextView) dialog.findViewById(R.id.tvPlayerTrackAlbumRow)).setText(
                getString(R.string.music_album) + "：" + (TextUtils.isEmpty(track.album) ? "—" : track.album));
        dialog.findViewById(R.id.rowPlayerTrackAlbum).setOnClickListener(v -> {
            dialog.dismiss();
            openSearchPage(SEARCH_SCOPE_GLOBAL, "", track.album);
            commitPageSearch();
        });

        ((TextView) dialog.findViewById(R.id.tvPlayerTrackTimerValue)).setText(
                sleepTimerEnd > 0 ? timerRemainingLabel() : getString(R.string.music_settings_timer_off));
        dialog.findViewById(R.id.rowPlayerTrackTimer).setOnClickListener(v -> {
            dialog.dismiss();
            showTimerSheet();
        });

        dialog.findViewById(R.id.btnPlayerTrackEffect).setOnClickListener(v -> {
            dialog.dismiss();
            showEffectSheet();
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
        long pos = lyricPosition();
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
        for (MusicTrack track : loadStored(PREF_FAV)) {
            if (!containsTrack(candidates, track)) candidates.add(track);
        }
        for (MusicTrack track : loadStored(PREF_RECENT)) {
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

    private static boolean containsTrack(List<MusicTrack> list, MusicTrack track) {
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

    private void hidePanel() {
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
    private void loadSources() {
        scripts.clear();
        scripts.addAll(LxSourceStore.load(this));

        tvEngineStatus.setText(R.string.audio_engine_loading);
        if (tvEngineDetail != null) tvEngineDetail.setText(R.string.audio_engine_loading);
        sourcesLoadFinished = false;
        cancelEngineLoadTimeout();
        if (lxEngine != null) lxEngine.destroy();
        lxEngine = new LxSourceEngine(this);
        renderSourceRows(null);
        List<LxSourceScript> enabled = new ArrayList<>();
        for (LxSourceScript script : scripts) {
            if (script.enabled) enabled.add(script);
        }
        lxEngine.load(enabled, new LxSourceEngine.Listener() {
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
                // 音源加载完才知道哪些平台可用，乐库这时候才能建
                refreshPlatformSections();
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
                if (pending >= 0 && pending == currentIndex) {
                    handleResolveFailed(currentTrack(), pending, getString(R.string.music_no_source));
                }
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
    private void downloadSource(final String url) {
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
    private void pickLocalSource() {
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
    private void playManual(String source, String id, String name, String singer) {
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

    private long safeDuration() {
        if (player == null) return 0;
        long duration = player.getDuration();
        return duration == C.TIME_UNSET || duration < 0 ? 0 : duration;
    }

    private MusicTrack currentTrack() {
        return currentIndex >= 0 && currentIndex < queue.size() ? queue.get(currentIndex) : null;
    }

    // ------------------------------------------------------------------ 通知栏 / 锁屏 / 桌面歌词

    /** 换一句词：桌面歌词窗口和通知栏（锁屏、蓝牙）都跟着刷 */
    private void setCurrentLyricLine(String text) {
        setCurrentLyricLine(text, -1);
    }

    /** 同时把当前句和后面几句推给桌面歌词，行数由桌面歌词配置决定 */
    private void setCurrentLyricLine(String text, int index) {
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
    private void pushNotification(boolean force) {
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
            saveLastPlay();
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
    private void restoreRowScroll(HorizontalScrollView scroll, int x) {
        if (scroll == null) return;
        scroll.post(() -> {
            View child = scroll.getChildAt(0);
            int max = child == null ? 0 : Math.max(0, child.getWidth() - scroll.getWidth());
            scroll.scrollTo(Math.min(Math.max(x, 0), max), 0);
        });
    }

    private int dp(float value) {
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
                updateLyricHighlight(position);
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
                    stopForSleepTimer();
                }
                // 通知栏的进度条也要走，1 秒一次就够
                pushNotification(false);
                if (++saveTick % 20 == 0) savePosition();
            }
            progressHandler.postDelayed(this, 500);
        }
    };

    private static String formatTime(long millis) {
        long totalSeconds = Math.max(0, millis) / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return String.format(Locale.CHINA, "%02d:%02d", minutes, seconds);
    }

    private void toast(String message) {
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
        // 回到音乐模块：除了桌面歌词设置页，其他页面都不显示桌面歌词
        appInForeground = true;
        applyDesktopLyricSetting(false);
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
            applyDesktopLyricSetting(false);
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
        saveLastPlay();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        progressHandler.removeCallbacksAndMessages(null);
        cancelAutoSkip();
        cancelLyricTimeout();
        cancelVolumeAnimator();
        // 退出模块前把正在听的这首结算掉，否则这一次播放会丢
        flushPlayRecord();
        MusicNotificationService.detach(remoteBridge);
        MusicNotificationService.dismiss(this);
        if (desktopLyric != null) {
            desktopLyric.hide();
            desktopLyric = null;
        }
        unregisterNoisyReceiver();
        unregisterAudioDeviceCallback();
        // 退出前把当前输出路径上的音效配置落盘
        saveActiveRouteState();
        if (audioCompat != null) audioCompat.onPlayerReleased();
        if (player != null) {
            player.release();
            player = null;
        }
        if (lxEngine != null) {
            lxEngine.destroy();
            lxEngine = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_EFFECT_EXPORT) {
            if (resultCode == RESULT_OK && data != null) handleExportResult(data.getData());
            return;
        }
        if (requestCode == REQUEST_EFFECT_IMPORT) {
            if (resultCode == RESULT_OK && data != null) handleImportResult(data.getData());
            return;
        }
        if (requestCode == REQUEST_MUSIC_BACKUP_EXPORT) {
            if (resultCode == RESULT_OK && data != null) handleMusicBackupExportResult(data.getData());
            else pendingMusicBackupJson = null;
            return;
        }
        if (requestCode == REQUEST_MUSIC_BACKUP_IMPORT) {
            if (resultCode == RESULT_OK && data != null) handleMusicBackupImportResult(data.getData());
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
                String path = saveAlbumCoverToLocal(data.getData(), currentPlaylistId);
                if (!TextUtils.isEmpty(path)) setCustomPlaylistCover(path);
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
            applyDesktopLyricSetting(false);
            refreshDesktopLyricLabels();
            refreshSettingsLabels();
        }
    }

}
