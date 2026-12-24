package com.github.tvbox.osc.util;

/**
 * @author pj567
 * @date :2020/12/23
 * @description:
 */
public class HawkConfig {
    public static final String API_URL = "api_url";
    public static final String EPG_URL = "epg_url";
    public static final String SHOW_PREVIEW = "show_preview";
    public static final String API_HISTORY = "api_history";
    public static final String API_LINE_LIST = "api_line_list";
    public static final String API_LINE_SOURCE = "api_line_source";
    public static final String LIVE_API_HISTORY = "live_api_history";
    public static final String EPG_HISTORY = "epg_history";
    public static final String HOME_API = "home_api";
    public static final String DEFAULT_PARSE = "parse_default";
    public static final String DEBUG_OPEN = "debug_open";
    public static final String PARSE_WEBVIEW = "parse_webview"; // true 系统 false xwalk
    public static final String IJK_CODEC = "ijk_codec";
    public static final String PLAY_TYPE = "play_type";//1 ijk 2 exo 10 MXPlayer
    public static final String LIVE_PLAY_TYPE = "live_play_type";//1 ijk 2 exo 10 MXPlayer
    public static final String PLAY_RENDER = "play_render"; //0 texture 2
    public static final String PLAY_SCALE = "play_scale"; //0 texture 2
    public static final String LIVE_PLAY_SCALE = "live_play_scale";
    public static final String PLAY_TIME_STEP = "play_time_step"; //0 texture 2
    public static final String DOH_URL = "doh_url";
    public static final int DEFAULT_HOME_REC = 1;
    public static final String HOME_REC = "home_rec"; // 0 豆瓣热播 1 数据源推荐 2 历史
    public static final String HISTORY_NUM = "history_num";
    public static final String HISTORY_MERGE = "history_merge";
    public static final String LIVE_CHANNEL = "last_live_channel_name";
    public static final String LIVE_CHANNEL_REVERSE = "live_channel_reverse";
    public static final String LIVE_CROSS_GROUP = "live_cross_group";
    public static final String LIVE_CONNECT_TIMEOUT = "live_connect_timeout";
    public static final String LIVE_SHOW_NET_SPEED = "live_show_net_speed";
    public static final String LIVE_SHOW_RESOLUTION = "live_show_resolution";
    public static final String LIVE_SHOW_TIME = "live_show_time";
    public static final String FAST_SEARCH_MODE = "fast_search_mode";
    public static final String SUBTITLE_TEXT_SIZE = "subtitle_text_size";
    public static final String SUBTITLE_TIME_DELAY = "subtitle_time_delay";
    public static final String SUBTITLE_EXO_SCALE = "subtitle_exo_scale";
    public static final String SUBTITLE_EXO_POSITION = "subtitle_exo_position";
    public static final String SOURCES_FOR_SEARCH = "checked_sources_for_search";
    public static final String SOURCE_RESULT_LIST_MODE = "source_result_list_mode";
    public static final String NOW_DATE = "now_date"; //当前日期
    public static final String REMOTE_TVBOX = "remote_tvbox_host";
    public static final String IJK_CACHE_PLAY = "ijk_cache_play";
    public static final String PLAYER_IS_LIVE = "player_is_live";
    public static final String DOH_JSON = "doh_json";
    public static final String LIVE_GROUP_INDEX = "live_group_index";
    public static final String LIVE_GROUP_LIST = "live_group_list";
    public static final String LIVE_API_URL = "live_api_url";
    public static final String M3U8_PURIFY = "m3u8_purify";
    /** 屏蔽播放过程中的轻提示（去广告条数、弹幕自动加载成功等） */
    public static final String SUPPRESS_PLAY_TIPS = "suppress_play_tips";
    public static final String AUTO_SWITCH_LINE = "auto_switch_line";
    public static final String SCREEN_DISPLAY = "screen_display";
    public static final String LIVE_WEB_HEADER = "live_web_header";
    public static final String DEFAULT_LOAD_LIVE = "DEFAULT_LOAD_LIVE";
    public static final String SEARCH_HISTORY = "search_history";
    /** 软件启动后进入的板块：video / music */
    public static final String START_SECTION = "start_section";
    public static final String DANMU_OPEN = "danmu_open";
    public static final String DANMU_MAX_LINE = "danmu_max_line";
    public static final String DANMU_SPEED = "danmu_speed";
    public static final String DANMU_ALPHA = "danmu_alpha";
    public static final String DANMU_SIZE_SCALE = "danmu_size_scale";
    public static final String DANMU_RANDOM_COLOR = "danmu_random_color";
    public static final String DANMU_API = "danmu_api";

    /** 「我的」→ 界面偏好 → 高级抽屉是否展开（保留跨进程重启的状态） */
    public static final String UI_ADVANCED = "ui_advanced";

    /**
     * 首页标签配置：每行一条 {@code 可见(1/0)\t分类id}，行序即显示顺序。
     * 空字符串表示「默认」——全部显示，按数据源给出的顺序。
     */
    public static final String HOME_TABS = "home_tabs";

    /* ===== 短剧 ===== */
    /**
     * 短剧源列表：每行一条
     * {@code 启用(1/0)\t手动(1/0)\t站点key\t分类id\t分类名}。
     * 分类名存下来是为了站点被删掉时仍能在设置页里显示「已失效」而不是凭空消失。
     */
    public static final String SHORT_DRAMA_SOURCES = "short_drama_sources";
    /** 已经探测过的站点 key（每行一个），用于下次只补扫没扫过的，避免每次启动都全量拉一遍 */
    public static final String SHORT_DRAMA_SCANNED = "short_drama_scanned";
    /** 短剧页当前选中的源：{@code 站点key|分类id} */
    public static final String SHORT_DRAMA_SELECTED = "short_drama_selected";

    /* ===== 外观主题 ===== */
    /**
     * 界面明暗模式：0 日间 / 1 夜间 / 2 跟随系统。默认 0（日间，白色为主）。
     * 具体映射到 {@code AppCompatDelegate.setDefaultNightMode()} 见 {@code ThemeUtil}。
     */
    public static final String UI_MODE = "ui_mode";
    public static final int UI_MODE_DAY = 0;
    public static final int UI_MODE_NIGHT = 1;
    public static final int UI_MODE_SYSTEM = 2;
    // 默认跟随系统：手机开了深色就该是深色，不该让用户自己来设置里找
    public static final int DEFAULT_UI_MODE = UI_MODE_SYSTEM;

    /**
     * S1b 主题强调色色板下标（0 薄荷 / 1 紫罗兰 / 2 落日 / 3 海洋 / 4 玫瑰 / 5 琥珀）。
     * 由 {@code ThemeUtil.getAccentPalette()/setAccentPalette()} 读写，默认 0（薄荷）。
     */
    public static final String THEME_ACCENT = "theme_accent";
    public static final int DEFAULT_THEME_ACCENT = 0;

    /**
     * 边到边「观感回退」开关（默认 false = 用新的边到边观感）。
     *
     * <p>注意：Android 16（API 36）起强制边到边，无法通过任何开关 opt-out；本开关**不声称关闭边到边**，
     * 只回退「系统栏背景色 + 兜底 padding」的视觉表现，用于新观感出问题时快速恢复旧的观感。
     * 边到边本身（内容延伸到系统栏区域）始终生效。</p>
     */
    public static final String EDGE_EDGE_VISUAL_FALLBACK = "edge_edge_visual_fallback";

    /* ===== 播放手势 ===== */
    /** 长按屏幕进入变速 */
    public static final String GESTURE_SPEED_BOOST = "gesture_speed_boost";
    /** 长按加速的最高倍速 */
    public static final String GESTURE_MAX_SPEED = "gesture_max_speed";
    /** 锁定控制条时是否仍允许长按加速 */
    public static final String GESTURE_SPEED_BOOST_LOCKED = "gesture_speed_boost_locked";
    /** 双击中间区域播放 / 暂停 */
    public static final String GESTURE_DOUBLE_TAP_PLAY = "gesture_double_tap_play";
    /** 双击左右两侧快进 / 快退的毫秒数 */
    public static final String GESTURE_DOUBLE_TAP_SEEK = "gesture_double_tap_seek";
    /** 竖屏上下滑动切换上一集 / 下一集 */
    public static final String GESTURE_PORTRAIT_SWIPE = "gesture_portrait_swipe";

    /* ===== 定时暂停 / 后台音频 ===== */
    /** 定时暂停的到期时间（SystemClock.elapsedRealtime()），0 或过期表示未设置 */
    public static final String SLEEP_TIMER_END = "sleep_timer_end";
    /** 后台纯音频播放：关闭画面、熄屏继续播放 */
    public static final String BACKGROUND_AUDIO = "background_audio";

    /* ===== 画中画（PiP） ===== */
    /**
     * 画中画模式：0 = 系统 PiP（默认，稳定省电）/ 1 = 自定义 Overlay 小窗（自由尺寸，
     * 需悬浮窗权限，功耗略高）/ 2 = 关闭画中画。
     * 系统 PiP 在 Android 12+ 自带双指缩放与双击切换大小；自定义 Overlay 提供任意尺寸。
     */
    public static final String PIP_MODE = "pip_mode";
    public static final int PIP_MODE_SYSTEM = 0;
    public static final int PIP_MODE_OVERLAY = 1;
    public static final int PIP_MODE_OFF = 2;
    /** 自定义小窗比例锁：FREE 自由（默认）/ 16:9 / VIDEO 跟随当前视频原始比例 */
    public static final String PIP_RATIO_LOCK = "pip_ratio_lock";
    public static final int PIP_RATIO_FREE = 0;
    public static final int PIP_RATIO_16_9 = 1;
    public static final int PIP_RATIO_VIDEO = 2;
    /** 自定义小窗上次尺寸（"w|h"），下次进窗恢复（读取后统一 clamp 到当前屏幕可用区） */
    public static final String PIP_WINDOW_SIZE = "pip_window_size";
    /** 自定义小窗上次位置（"x|y"），下次进窗恢复 */
    public static final String PIP_WINDOW_POS = "pip_window_pos";
    /** 自动画中画：返回桌面 / 切换其他应用时，按 PIP_MODE 自动进入系统画中画或自定义小窗 */
    public static final String PIP_AUTO_ENTER = "pip_auto_enter";
    /**
     * 小窗落位：0 = 顶部（默认）/ 1 = 底部。
     * 系统 PiP 只有 Android 14+ 能在入口落位时读取 keep-clear 区域把窗口推到顶部；
     * Android 13 及以下系统固定底部，选择「顶部」时自动改走自定义小窗实现。
     */
    public static final String PIP_POSITION = "pip_position";
    public static final int PIP_POSITION_TOP = 0;
    public static final int PIP_POSITION_BOTTOM = 1;

    /* ===== 版本更新（GitHub Releases） ===== */
    /** 启动时自动检查更新，默认开启（每天最多一次） */
    public static final String UPDATE_AUTO_CHECK = "update_auto_check";
    /** 上次检查更新的时间戳（毫秒），用于「每天最多一次」的节流 */
    public static final String UPDATE_LAST_CHECK = "update_last_check";
    /** 被用户「忽略此版本」的 tag，自动检查时跳过 */
    public static final String UPDATE_IGNORE_TAG = "update_ignore_tag";

    /** 换源测速延迟缓存（json：{sourceKey: [latencyMs, timestamp]}） */
    public static final String SOURCE_SPEED_CACHE = "source_speed_cache";

    /* ===== 片头片尾自动跳过（联网数据库） ===== */
    /** 自动跳过片头：查询数据库拿到片头区间，播放进入区间后跳到片尾结束点 */
    public static final String INTRO_SKIP_OPEN = "intro_skip_open";
    /** 自动跳过片尾：进入片尾设定秒数后自动跳过（跳到片尾结束或下一集） */
    public static final String INTRO_SKIP_CREDITS = "intro_skip_credits";
    /** 进入片尾多少秒后触发跳过（0~60） */
    public static final String INTRO_SKIP_CREDITS_DELAY = "intro_skip_credits_delay";
    /** 片头片尾数据库来源列表（json 数组：[{id,name,url,format,builtIn}]） */
    public static final String INTRO_DB_SOURCES = "intro_db_sources";
    /** 当前使用的数据库来源 id */
    public static final String INTRO_DB_ACTIVE = "intro_db_active";
    /* 旧版单选配置：仅用于向来源列表迁移，不再读写 */
    public static final String INTRO_DB_SOURCE = "intro_db_source";
    public static final String INTRO_DB_CUSTOM_URL = "intro_db_custom_url";
    /** 片头片尾查询结果的缓存 TTL（毫秒）：7 天 */
    public static final long INTRO_SKIP_CACHE_TTL = 7 * 24 * 3600 * 1000L;

    /* ===== 发现页（TMDB） ===== */
    /** TMDB v3 API Key 或 v4 Read Access Token，只保存在本机 */
    public static final String TMDB_API_KEY = "tmdb_api_key";
    /** TMDB API 根地址，默认 https://api.themoviedb.org（可填反向代理） */
    public static final String TMDB_BASE_URL = "tmdb_base_url";
    /** TMDB 图片根地址，默认 https://image.tmdb.org/t/p/ */
    public static final String TMDB_IMAGE_BASE = "tmdb_image_base";

    public static boolean hotVodDelete;
}
