# 音乐模块 · 功能与实现说明

> 用户使用方法见根目录 `USER_GUIDE.md` 的「音乐」一节，本文记录功能设计、实现细节与代码位置。
> 模块自 2026-12-07 起加入（首个提交 `5c79a17 新增音乐模块`），与视频部分相互独立。

## 一、定位与总体架构

音乐模块是一个**手机竖屏的在线音乐播放器**：歌单、榜单、搜索由播放器直接调各平台公开接口，
播放地址交给 LX 音源脚本解析——分工与 LX Music 一致。模块不依赖视频的数据源配置，
也不影响视频播放链路。

### 1.1 代码地图

| 层 | 文件 | 职责 |
| --- | --- | --- |
| 音乐宿主界面 | `ui/activity/music/AudioPlayerActivity.java`（约 3.9k 行） | 单 Activity 多页面宿主：单实例 ExoPlayer、LX 解析与播放队列、`PAGE_*` 路由与返回分发、跨页共享状态、正在播放/播放面板/音源导入 |
| 音乐页面域控制器 | 同目录 `MusicHomeController`、`MusicSearchController`、`MusicLyricController`、`MusicCollectionController`、`MusicSettingsController`、`MusicEffectController`、`MusicCommentController` | 分别承载首页/曲库、搜索、歌词、收藏与歌单、设置/缓存/桌面歌词/统计/定时、音效、评论抽屉的 UI 与业务逻辑；同包通过 `host` 共享主类状态 |
| 音乐轻量模型/回调 | 同目录 `CustomPlaylist`、`SearchGroup`、`SimpleSeekListener`、`DlSeekChange`、`SourceFoundCallback` | 从原内部类平移出的包级顶层类型 |
| 平台接口 | `music/api/PlatformApi.java`（约 1850 行） | 五平台的搜索 / 榜单 / 歌单 / 歌词，全部公开无签名接口 |
| 音源运行时 | `music/LxSourceEngine.java` | 在 QuickJS 上实现 `lx.send / on / request / utils` 脚本契约 |
| 音源仓库 | `music/LxSourceStore.java`、`LxSourceScript.java`、`assets/lx/lx-preload.js` | 脚本导入、元信息解析、本地持久化、JS 兼容垫片 |
| 模型 | `music/MusicTrack.java`、`MusicPlaylist.java`、`MusicLibrary.java`、`api/MusicBoard.java` | 曲目、歌单、榜单与乐库分组 |
| 歌词 | `music/Lyric.java` | LRC / 增强 LRC / 网易云 yrc 解析、逐字合并、缺字估算 |
| 通知与后台 | `music/MusicNotificationService.java` | 前台服务 + `MediaSessionCompat`，通知栏 / 锁屏 / 蓝牙控制 |
| 桌面歌词 | `music/DesktopLyricWindow.java` | `TYPE_APPLICATION_OVERLAY` 悬浮窗 |
| 缓存 | `music/MusicAudioCache.java` | ExoPlayer `SimpleCache` + `CacheDataSource` |
| 音效 | `music/dsp/` | 自研 DSP 链（EQ / 高通 / 响度 / 限幅）、预设、输出路径、系统音效探测，见 `design-sound-effects.md` |
| 统计 | `music/PlayRecord.java`、`PlayHistory.java`、`MusicStats.java` | 播放记录、持久化、周期统计 |
| 自定义 View | `ui/widget/MusicCoverView`、`MusicAmbientDrawable`、`SnapHorizontalScrollView`、`SwipeCardLayout`、`StatsTrendView`、`StatsHourBarView`、`StatsDonutView` | 封面裁切、封面色背景、卡片吸附、上下滑切歌、三张统计图 |
| 工具 | `util/LunarCalendarUtils.java` | 农历与二十四节气 |

### 1.2 两个基础约定

1. **单 Activity 多页面**。`AudioPlayerActivity`（包 `com.github.tvbox.osc.ui.activity.music`）内部用 `PAGE_*` 常量切页，
   页面布局用 `setVisibility` 显隐，播放器实例只有一份，切页不重建播放器。各页面域代码拆到同包控制器，
   控制器不持有播放器或生命周期，只通过 `host` 操作主类的视图、状态、播放与路由方法。
2. **平台接口与音源脚本解耦**。`MusicTrack` 只存 `source`（平台）与平台歌曲 id；
   播放时才由 `LxSourceEngine.resolveMusicUrl()` 换出带时效的播放地址。
   所以音源脚本失效只影响「能不能播」，不影响列表和搜索。

### 1.3 页面路由

| 常量 | 值 | 页面 | 布局 |
| --- | --- | --- | --- |
| `PAGE_HOME` | 0 | 音乐首页 | `music_home_page.xml` |
| `PAGE_NOW_PLAYING` | 1 | 正在播放 | `music_now_playing_page.xml` |
| `PAGE_SETTINGS` | 2 | 设置 | `music_settings_page.xml` |
| `PAGE_MINE` | 3 | 我的 | `music_mine_page.xml` |
| `PAGE_LYRIC` | 4 | 歌词 | `music_lyric_page.xml` |
| `PAGE_FAVORITE` | 5 | 我喜欢 | `music_favorite_page.xml` |
| `PAGE_RECENT` | 6 | 最近播放 | `music_recent_page.xml` |
| `PAGE_LOCAL` | 7 | 本地音乐 | `music_local_page.xml` |
| `PAGE_ADD_FROM_RECENT` | 8 | 从最近播放中添加 | `music_add_from_recent_page.xml` |
| `PAGE_BATCH_SELECT` | 9 | 歌曲批量选择 | `music_batch_select_page.xml` |
| `PAGE_PLAYLIST_BATCH` | 10 | 歌单批量选择 | `music_playlist_batch_page.xml` |
| `PAGE_SEARCH` | 11 | 搜索 | `music_search_page.xml` |
| `PAGE_CUSTOM_PLAYLIST` | 12 | 自建歌单详情 | `music_playlist_detail_page.xml` |
| `PAGE_COLLECTION_DETAIL` | 13 | 类「喜欢」集合详情 | `music_collection_detail_page.xml` |
| `PAGE_PLAYLIST_LIST` | 14 | 宝藏歌单（平台列表 / 平台歌单两级） | `music_playlist_list_page.xml` |
| `PAGE_PLAY_SETTINGS` | 15 | 播放设置 | `music_play_settings_page.xml` |
| `PAGE_DESKTOP_LYRIC` | 16 | 桌面歌词 | `music_desktop_lyric_page.xml` |
| `PAGE_MUSIC_STATS` | 17 | 听歌画像 | `music_stats_page.xml` |
| `PAGE_QUALITY` | 18 | 音质选择 | `music_quality_settings_page.xml` |
| `PAGE_EFFECT` | 19 | 音效 | `music_effect_page.xml` |

返回键在 `init()` 注册的 `addBackCallback` 里按页面层级逐层退；宝藏歌单页（`PAGE_PLAYLIST_LIST`）内依次判断：搜索框展开先收搜索框 → 平台歌单级退回平台级（`exitPlPlatform()`）→ 退回进入来源页。从歌单详情（`PAGE_COLLECTION_DETAIL`）返回 `PAGE_PLAYLIST_LIST` 时不重走路由入口，保留当前平台层级与滚动位置。

## 二、界面与功能设计

### 2.1 入口与模块内导航

- 视频首页底部导航共 5 项：**首页 / 短剧 / 音乐 / 直播 / 我的**。音乐入口是中间的音符图标，
  点击带一次 `OvershootInterpolator` 缩放反馈，然后打开 `AudioPlayerActivity`。
- 音乐模块内部多数页面底部是**胶囊栏**：左侧房子回首页、中间迷你播放器（圆形封面 + 标题/歌手，
  点击进播放页）、右侧齿轮进设置。播放页、歌词页、设置及其二级页（播放设置 / 桌面歌词 / 音质）、
  批量选择页会隐藏胶囊栏，避免整屏页误触。

### 2.2 音乐首页（`PAGE_HOME`）

顶部是「Music / 乐库」两个标签 + 搜索框 + 日间/夜间切换键（点击循环切换，原刷新键功能已并入「偶遇心动单曲」分区标题右侧），下面是三行内容：

1. **五张推荐卡**：潮趣日推 / 新歌大赏 / 排行榜 / 百万收藏 / 私人推荐。每张卡随机抽 30 首，
   点卡片进「类喜欢」集合详情，点卡上的播放键整体播放 30 首。
   这一行用 `SnapHorizontalScrollView`：松手 140ms 后把 `scrollX` 吸附到最近一张卡的左边缘，
   卡片不会停在两张之间。
2. **偶遇心动单曲**：5 张横向小卡，每块 3 首；刷新键重新抽 5 组。
3. **宝藏歌单**：各平台歌单随机汇总，点卡片进歌单详情；右侧箭头进宝藏歌单页（平台列表 → 平台歌单两级）。

内容由 `loadHomeFeed()` 从五个平台各取一个榜单后随机汇总，不再只取第一个平台的 8 首；
网络失败时用各平台榜单兜底。

**横向滚动隔离**：三行 `HorizontalScrollView` 各自有 id 且 `saveEnabled="false"`，
重建子视图前后用 `restoreRowScroll()` 按本行 `scrollX` 恢复，避免 View 状态恢复时三行互相串进度。

### 2.3 乐库

`MusicLibrary.build(platforms)` 按「平台 → 榜单」两级生成：只列出当前音源真正声明支持的平台，
没有音源时给出「去设置 → 音源导入脚本」的空态提示。点榜单进 `showBoardList()` 拉该榜单歌曲。

### 2.4 正在播放（`PAGE_NOW_PLAYING`）

- **封面与环境色背景**：`MusicCoverView` 解码封面后取主色（12 个色相桶按「饱和度 × 明度」加权投票，
  跳过近黑/近白/无彩色）→ 降饱和提亮 → 与 `ui_bg` 混 58% → 以 `(w/2, 0.30h)` 画径向渐变，
  底部再叠一层回到底色的线性遮罩。没有封面时用标题哈希出的占位色。
- **信息区**：歌名、歌手、音质 chip、音源 chip 同排展示，位于 `coverBlock` 内、封面下方。
  - `coverBlock` 为 `wrap_content` + `layout_gravity="center"`（外框 FrameLayout weight=1 垂直居中）：16:9 屏几乎不变，2340×1080 等 20:9 修长屏不再顶在上方远离收藏/进度条。
  - 封面尺寸 `music_player_cover=220dp`（由 300dp 缩下）：300dp 会把歌词 `tvLyric` 与引擎状态 `tvEngineStatus` 挤出 `coverBlock`，导致作者/音质/来源标签行贴底、下半部分看似被遮挡；缩为 220dp 并收紧 `tvSongTitle` marginTop 12dp、`tvLyric` marginTop 14dp 后全部行完整落在 `coverBlock` 内。
  - `tvSongArtist` 改 `wrap_content` + `maxWidth=200dp`（不再 `layout_weight=1` 把标签推远）；`tvQualityChip` / `tvSourceChip` 为 22dp 高胶囊（`bg_music_ch_label_chip`：`glass_row_fill` 底 + `1dp ?attr/uiAccentIndicatorStroke` + 12dp 圆角 + 顶部高光层），无上下 padding、`center_vertical`。
  - **向上抽屉统一新玻璃 UI**（22:45 统一轮，12-27 通透化）：全部 17 个 `music_*_sheet.xml` 面板底统一为「通透玻璃 + `1dp ?attr/uiAccentIndicatorStroke` 主题色薄描边 + 顶部 28dp 圆角 + 边缘细柔高光」，填充用专用 `music_sheet_glass_bg`（日 #B8F6F9FB≈72% / 夜 #B31D202A≈70%，让播放页封面氛围色透出、与背景自然交融，同时 `music_sheet_text_*` 日深/夜浅保证可读）；`bg_music_sheet` 与 `bg_music_glass_sheet` 定义一致。第二层高光新增专用 `music_sheet_highlight`（日 #33FFFFFF / 夜 #1FFFFFFF），由全幅 `glass_card_highlight` 收窄为一条边缘高光：`bg_music_sheet`/`bg_music_glass_sheet` 用 `<item android:height="72dp" android:gravity="top">` + `angle=270`（顶部向下淡出），左侧抽屉 `bg_music_left_drawer` 用 `<item android:width="72dp" android:gravity="right">` + `angle=180`（右缘向左淡出），消除全幅叠白「补白」观感。
    - **圆角缺口透色修复**：抽屉原本是「上半 scrim `#66000000` (weight=1) + 下半 panel」，scrim 不覆盖 panel 背后，panel 顶部两个圆角缺口直接透出未压暗的播放页内容（浅青环境色 + 黑色歌名），看起来像圆角被填了奇怪颜色。改为**根 LinearLayout 铺满全屏 `#66000000` 暗底、scrim View 背景改 `@android:color/transparent`**（仍可点击 dismiss），圆角缺口透出的是统一压暗后的背景，上下一致无色差。播放页歌单面板 `music_playlist_panel.xml` 同为「上半 `panelScrim` + 下半 `panelContainer`」，但它是常驻 include 进主布局、靠 `showPanel()`/`hidePanel()` 切换显隐，故给根加 `playlistPanelRoot`，`panelScrim` 背景改透明，`showPanel()` 设根 `0x66000000` 全屏暗底、`hidePanel()` 清回 `Color.TRANSPARENT`（暗底随显隐，避免关闭后遮住播放页）。
    - **主题色勾选圈**：`item_music_quality_option.xml`、`music_timer_sheet.xml` 及 `AudioPlayerActivity`（歌词来源/定时抽屉）原有 `bg_music_sheet_check_on/off` 全部替换为 `bg_check_circle_on/off`（`?attr/uiAccent` 主题色实心 + 白勾 / `ui_text_tertiary` 描边空心）；旧 `bg_music_sheet_check_*` drawable 内容也同步为主题色作兜底。
- **控制区**：收藏（空心/实心心形）、队列、更多（竖排三点）、进度条与时间、上一首/播放暂停/下一首。三个点图标 `ic_music_more_vertical_new`（与 `ic_music_more_vert` 同步）圆点半径 1.8→2.1、纵向拉开到 2.8~21.2，视觉高度与心形/队列图标对齐。
- **上下滑切歌**：`SwipeCardLayout` 在纵向位移超过 `touchSlop` 且大于横向 1.2 倍时接管手势，
  内容跟手平移 + 透明度渐变；超过 `max(72dp, 屏高 15%)` 或速度 900px/s 滑出后切歌，
  新卡片从反方向滑回；落点在进度条上时不接管，歌词展开时关闭滑切。
  环境背景分两层：`playerCard`（`music_now_playing_page.xml` 的内容 LinearLayout）铺当前曲目环境色，
  容器 `playerRoot` 平时也是当前色；方向一确定，`OnSwipeStartListener` 就把容器换成相邻曲目的主色
  （上滑下一首、下滑上一首，用 `MusicCoverView.placeholderColorFor(title)` + `MusicAmbientDrawable.fromColor`），
  卡片滑开时就能看到下一首/上一首的背景。切歌完成 `applyAmbientBackground()` 把两层都复位成新曲当前色，
  新卡滑入时不会串色；首数只有 1 首时方向仍可预览但不会切歌。
- **切歌进度闪回**：`bindTrack()` 置 `progressPendingReset`，`prepare()` 清位（12s 超时兜底），
  期间进度条 / 时间 / 胶囊外圈 / 通知栏进度一律按 0 显示，避免旧进度被 500ms 轮询写回。
- **歌曲详情抽屉**（`music_player_track_sheet.xml`）：顶部歌曲信息 + 播放模式胶囊，
  横向圆钮「添加到 / 下载 / 音效」，列表行「歌手 / 专辑（点击搜索）/ 定时关闭 / 音质」。
  音质走临时音质抽屉，只对本次应用生效，不写设置。

### 2.5 歌词页（`PAGE_LYRIC`）

- 解析：标准 LRC、增强 LRC（行内 `<mm:ss.xx>`）、网易云 yrc（逐字）。`Lyric.merge()` 以 LRC 行为骨架，
  把 yrc 逐字按 ±500ms 匹配挂到行上；没有逐字数据的行用 `ensureWordTiming()` 按行时长与字数均分，
  保证逐字效果每首歌都能开。
- 交互：点任意行 `seekToLyricLine()` 跳转；手指拖动歌词时暂停自动跟随，停手 3 秒恢复。
- 逐字高亮用 `ForegroundColorSpan`（已唱主色 / 未唱次级色），独立 90ms ticker（暂停降到 300ms）；
  切行时 `clearLyricSpans()` 还原上一行，否则 span 颜色会压过 `setTextColor`。
- 歌词设置抽屉：字体（系统默认 / 等宽 / 衬线 / 字体文件）、模糊、逐字开关；
  逐字副标题会区分「平台真实逐字 / 按字数估算 / 已关闭」。
- 「词」`btnLyricConfig` 与左侧「校」`btnLyricCalibrate` 背景均改为 `?attr/selectableItemBackgroundBorderless`（去掉外侧圆底，仅保留点击水波纹；不改共享 drawable `bg_music_circle_soft`）。

### 2.6 搜索页（`PAGE_SEARCH`）

- 单页三态：历史常态、编辑态（带删除 x）、结果态。
- 历史存 `music_search_history`，上限 20 条，最新在前去重；chip 默认折叠 4 个，可展开。
- 四个作用域：`GLOBAL`（多平台 + 本地）、`FAVORITE`、`PLAYLIST(id)`、`COLLECTION`。
  首页、播放页、喜欢页、歌单页、歌手搜索五个入口都跳这一页。
- 350ms 防抖 + token 丢弃旧结果；全局搜索每平台每页 100 条、最多 5 页，`searchAll()` 内去重。
- 全局结果每个来源一组（本地 + 各平台），在搜索框下方生成横排 tab（`bg_filter_chip` 选中态），
  一次只渲染选中组的歌曲；tab 跟随搜索结果显隐，新搜索/切作用域时清空。范围搜索（喜欢/歌单/集合）
  只有一个来源，仍按单列表展示。首页旧列表面板继续用可折叠分组（复用 `ic_music_collapse` 旋转 180°），
  两条路径共用 `renderSearchInto()`，`tabHost` 为空时走后者。
- 歌曲行 `item_music_song_row.xml` 收藏心右侧新增「加入播放列表」图标（`btnTrackAddQueue`）：
  把该曲追加到当前播放队列末尾并提示，不打断正在播放的曲目。

### 2.7 喜欢 / 最近 / 本地

- 三个页面共用歌曲行 `item_music_collection_track.xml`：封面、标题、歌手、右侧三点
  （搜索结果另用 `item_music_song_row.xml`）。
- 三点底部抽屉（`music_track_action_sheet.xml`）：收藏态红心、下载（占位）、下一首播放、移除、
  添加到歌单、歌手搜索。
- 右上角三点：喜欢页有「从最近播放中添加」「按添加顺序 / 按歌曲名」；最近页支持歌曲/歌单两个标签。
- 批量管理是独立页：全选、删除、下载（占位）、添加到；添加到歌单抽屉支持现场新建歌单。
- 本地音乐页有「本地 / 下载」两个标签，目前都是空态：没有接入系统媒体库扫描，
  `allTracks` 也不再注入演示曲目，只保留页面骨架与空提示。

### 2.8 歌单体系

| 类型 | 数据来源 | 入口 |
| --- | --- | --- |
| 自建歌单 | `music_custom_playlists` | 我的 → 新建歌单 / 添加到歌单时新建 |
| 收藏歌单 | `music_collect_playlists`（平台歌单快照） | 歌单详情页心形按钮 |
| 最近播放歌单 | `music_recent_playlists`（上限 50，按 platform+id 去重） | 播放歌单时自动写入 |
| 平台歌单 | `PlatformApi.playlists()` / `playlistsAll()` | 首页宝藏歌单、全部歌单页 |

- **自建歌单详情**：模板对齐「喜欢」页，ID 前缀 `plt*`；菜单抽屉支持设置歌单封面、从最近添加、排序、重命名、删除歌单。
  - **自定义封面**：`CustomPlaylist.cover` 复用 `PREF_CUSTOM_PLAYLISTS` JSON 持久化。入口有两处：详情页大封面 `ivPltBigCover` 点击、右上三点菜单 `btnPltMenuCover`「设置歌单封面」（`ic_music_image`），都打开 `music_playlist_cover_sheet.xml` 抽屉（`REQUEST_PICK_PLAYLIST_COVER = 0x63`）。
    - 「从相册选图」走 `ACTION_GET_CONTENT` (`image/*`)，`saveAlbumCoverToLocal(Uri, String)` 按 `inJustDecodeBounds` 采样、居中裁剪正方形、缩放为 `512×512` JPEG（质量 90）保存到 `FileUtils.getRootPath()/playlist_covers/<playlistId>_<timestamp>.jpg`，并删除同歌单旧文件；`onActivityResult` 回写路径。
    - 「选用歌曲封面」用 `gvPltCoverSongs`（3 列 `item_music_cover_pick`）列出歌单内 `track.cover` 非空的歌曲，点某首即把该曲封面写入 `target.cover`。
    - 「恢复默认封面」写空串 `""`；`setCustomPlaylistCover(String)` 统一 `saveCustomPlaylists` + `buildMinePage()` + `buildPlaylistDetailPage()`，详情页大封面与我的页行封面（`addMinePlaylistRow` 优先 `playlistCover`，否则回退 `firstCoveredTrackCover`）同步刷新。
- **类「喜欢」集合详情**（`PAGE_COLLECTION_DETAIL`）：大封面 + 副标题 + 标题 + 播放全部/搜索/批量
  （分享按钮已接入二维码图片导出），首页推荐卡与平台歌单共用。首页推荐卡没有平台歌单 id 时自动隐藏收藏按钮。
- **宝藏歌单页**（`PAGE_PLAYLIST_LIST`）：改为两级结构，不再一次性全平台拉 3 页混排。
  - 第一级「平台列表」：展示 `browsePlatforms()` 五个平台，网格两列（`item_music_platform_grid`）或列表行（`item_music_platform_row`）切换，图标用自绘魔改 Vector（`ic_music_pf_kg/kw/tx/wy/mg.xml`：蓝底狗头、黄底声波、绿底音符、红底黑胶唱臂、品红 M 声波）。无需网络请求，秒开。
  - 第二级「平台歌单」：点平台进 `plSelectedPlatform`，`PlatformApi.playlists(platform, page, 36, cb)` 按需分页拉取 + 底部「加载更多」，按 `id` 去重；网格两列（`item_music_playlist_grid` + `GlassSurface.card`）或列表行（`item_music_playlist_row` + `GlassSurface.listRow`）切换。会话内用 `plListCache` / `plPageCache` 缓存各平台已拉页，来回切平台不重拉。
  - 两级切换状态分别持久化到 `PREF_SETTINGS` 的 `music_pl_platform_grid` / `music_pl_song_grid`（默认 true 网格），顶栏 `btnPlViewToggle` 为玻璃圆钮（`GlassSurface.circle`）。切换请求用 `plPageLoadToken` + `plSelectedPlatform` 双重校验防串数据。
  - 右上角放大镜展开本页过滤：平台级匹配平台中文/英文名，歌单级匹配歌单名 / 作者 / 平台名，均不重新请求网络。
  - 搜索栏动画与去重：`plSearchBox` 在 XML 固定 `0dp + weight=1` 占据标题区，开/关只做 `alpha` + `translationX` 属性动画（不再逐帧改 `layoutParams.width`），键盘延后 90ms 弹出避开首段动画；展开时放大镜 GONE，最右端显示 `btnPlSearchCancel`「取消」（调 `closePlaylistSearch()`）。`applyPlaylistFilter()` 用 `plLastRenderKey`（层级+平台+网格模式+关键词）去重，数据回调/切层/切视图时置 null 失效，避免 `setText("")` 与手动调用造成两次全量 `removeAllViews` + inflate。
- **音乐封面高清与缓存（`MusicCoverView`）**：
  - 原缺陷：`startCoverLoad()` 硬编码 `min(200px)` 上限，且在 attach 未测量（宽高为 0）时用 `32px` 发请求；32px 小图命中缓存先回调后 `cover != null`，`onSizeChanged` 便不再重试大图 → 网格/列表互切、重启后磁盘缓存命中时封面模糊锁死。
  - 修复：宽高未测量（`<=0`）不发请求；目标像素按 View 尺寸向上对齐 64px 桶（`128~768px`），取消 200px 上限；记录 `requestedSize/requestedUrl` 与 `loadedSize/loadedUrl`，尺寸变大或源图档位升级时自动重新请求替换小 Bitmap。
  - URL 源规格归一化 `MusicCoverView.resolveCoverUrl(url, targetPx)`：按小档 300 / 大档 500~600 映射（KG `/120|240/` 等目录段或 `{size}` → 300/500；KW `_数字.jpg` 统一 `_500.jpg`（服务端上限实测 300px），列表/网格共享同一源图缓存；TX `imageView2` `w/h` 或路径尾尺寸 → 300/600；WY `music.126.net` 升 https 并加 `?param=300y300/500y500`，避免拉 1080px 原图）。档位 URL 不同，Glide 内存/磁盘缓存 key 天然隔离，无需清用户缓存。同时修复 `PlatformApi` 酷狗歌单封面读取 `img` 字段（原 `imgurl` 为空）并升级 `/240/`→`/500/`。
  - 性能与默认占位补充（17:25 反馈后）：`targetSizePx` 改 16px 步进桶（`128~640px`，紧贴实际显示像素避免超采大图）；圆角裁剪改 `ViewOutlineProvider` + `setClipToOutline(true)`，硬件加速下不再每帧 `canvas.clipPath`（仅软件渲染 fallback）。`resolveCoverUrl` 改三档源图：KG/WY 为 300 / 400（`targetPx<=380`）/ 500，TX 严格官方 300（`<=240`）/ 600（qpic 路径档不支持 400 会 400 Bad Request），KW 统一 `_500.jpg`。无封面音乐在 `MusicCoverView` 内按 label hash 稳定绘制 4 张内置扁平插画占位（`ic_music_art_default_1~4.xml`），不再画首字母；无封面歌单由 `firstCoveredTrackCover(tracks)` 取「第一个 cover 非空的歌曲封面」（跳过首曲也无封面的情况），接入 `openPlatformCollection` / `reloadCollection`（回填本地收藏/最近歌单空 cover）、自建歌单详情/我的页行/添加到歌单/批量行及推荐汇总歌单。
  - **可视窗口门控与离屏释放（18:00 首页越滚越卡根因治理）**：根因是首页 `playlistContainer` 用单个横向 `LinearLayout` 一次性塞入 `playlistsAll` 约 180 个歌单卡（加上推荐/单曲卡首屏约 200+ 个 attached 且 `isShown()==true` 的 `MusicCoverView`），而 `onSizeChanged` 与页面可见回调会对所有 `isShown()` 视图调 `startCoverLoad()`，把横向几十屏外的封面也全部下载/解码。HWUI 的 `prepareTree → pinImages` 遍历 `HorizontalScrollView` 全部子 RenderNode 不做屏幕裁剪，导致首屏未滚动 GPU 纹理就达 264 张 / 155.9MB，超过 Skia 99.53MB 纹理预算后帧末清空、每帧重新 `createTexture + memcpy + glTexSubImage2D` 再删纹理（RenderThread 占 97.5% CPU、59% 在 `memcpy`、帧中位 150ms、100% 慢位图上传）。修复要点：
    - `startCoverLoad()` 统一以 `isInVisibleViewport(0.25f)` 为门槛：`isShown()` + `getWindowVisibility()==VISIBLE` + `getGlobalVisibleRect(visibleRect)` 且横纵可见尺寸均达到 View 自身宽高的 25%（能感知父容器裁剪），横向屏幕外或只露一条边的卡片绝不发请求；移除 `onSizeChanged` 里的直接加载，只在布局后 `scheduleViewportCheck(0)`。
    - 监听 `ViewTreeObserver.OnScrollChangedListener`（`onAttachedToWindow` 注册、`onDetachedFromWindow` 移除并 `removeCallbacks`），限频约 80ms 做一次 `syncViewportCover()`：达到 25% 可见才加载、完全滑出父容器可视区（0% 门槛）才 `releaseHiddenCover()` 释放位图与 Glide target 并 `invalidate()`。加载/释放门槛留出 25% 缓冲带避免边缘来回抖动反复解码；也不能仅靠 `onDraw` 懒加载，因为纯滚动只偏移父容器 RenderNode、不一定重调子 View 的 `onDraw`。实测首屏静止 5s 进程 IO 增量 0KB，屏外不下载/解码。
  - **首页横向宝藏歌单先半量预加载 + 滑近末尾按批追加**（20:20 反馈后）：`AudioPlayerActivity` 的 `buildPlaylistSection()` 不再把 `homePlaylistSource` 全部 inflate，首次只渲染 `source.size()/2`（`appendHomePlaylistCards`）；`playlistScroll` 的 `OnScrollChangeListener` + `playlistContainer` 的 `OnLayoutChangeListener`（监听后者因其 `wrap_content` 宽度随追加真实变化）触发 `maybeAppendHomePlaylistCards()`，当距末尾剩余内容 ≤ 2 屏宽时按 `HOME_PL_APPEND_BATCH = 24` 追加一批卡片，用 `homePlaylistMutating` 防重入。追加卡片 inflate 与封面下载解耦：卡片只建视图，封面仍由上面的可视窗口门控按需加载。
    - `releaseHiddenCover()` 保留 `coverUrl`，滑回屏幕内或回到可见页时从 Glide 缓存重新绑定。高清 URL 分档与 `targetSizePx` 桶未变（不牺牲清晰度）。实测 `emulator-5554`：纹理稳定在 6~10MB（43 张内）、慢位图上传≈0、5 轮滚动+进出页面累计掉帧 2.0%、中位帧耗时 17ms、停手 CPU 0.0~0.9%。
- **音乐图标 / 播放按钮 / 首页玻璃化统一规范**（21:45 视觉统一轮）：
  - **图标线性与配色规范**：音乐模块功能性图标统一为 `24×24` 视口、`strokeWidth="1.8"`、`strokeLineCap/Join="round"` 的线性风格，drawable 默认 `strokeColor="@color/ui_text_secondary"`（不要写死 `#FF1F1F1F` / `@android:color/black` / `#FFFFFFFF`），布局按层级用 `android:tint` 指定：主玻璃圆钮（返回/顶栏主钮/播放页主钮）用 `@color/ui_text_primary`；普通功能钮（搜索/刷新/分享/排序/多选/更多/心形未选/歌单内搜索）统一 `@color/ui_text_secondary`；列表末尾弱化箭头 `@color/ui_text_tertiary`；强调态（选中 tab、播放三角、主播放胶囊图标）`?attr/uiAccent`；已收藏心形保留 `music_favorite_red`（代码 `setColorFilter`）。固定浅底抽屉（`music_sheet_*` 系）的图标继续用 `music_sheet_text_*`，不可改 `ui_text_*`。
  - **24vp 圆润实心图标**：播放/暂停/下一首统一用音乐专属 `ic_music_play_fill` / `ic_music_pause` / `ic_music_next`（不再直接引用视频共享的 `ic_player_play/pause/next`）。心形 `ic_music_heart`（1.8 描边）与 `ic_music_heart_filled`（实心）使用同一条 `pathData`，切换选中态不跳动；`ic_music_favorite_page` 保留「播放页选中只换色不换图形」约定（Java `applyFavoriteIcon` 染色）。底栏右侧与播放页右下跳 `PAGE_MINE` 的按钮统一改用人形线性 `ic_music_user`（原 `ic_music_settings` 是笑脸 path，现 `ic_music_settings` / `ic_music_settings_new` 已统一为标准 1.8 线性齿轮）。`ic_music_refresh` 与 `ic_music_refresh_note` 统一为同一循环刷新线性图标（原唱片音符刷新混用已消除）。`ic_audio_back` 改为 1.8 线性左箭头（13 处返回钮 padding 统一 `9dp`）。
  - **柔和播放按钮**：`bg_music_play_round.xml` 改为 `?attr/uiAccentSoft` 主题色浅雾填充 + `1dp ?attr/uiAccentIndicatorStroke` 薄描边（原实色 `ui_surface` + 1.5dp 强描边已废弃）；播放三角用 `?attr/uiAccent`，旁边「播放全部」文字统一 `@color/ui_text_primary`（不再用主题色文字）。辅助功能圆钮（分享/搜索/多选/心形/排序/刷新）统一 40dp 圆 + `10dp` padding（图标可视 20dp）+ `@drawable/bg_music_action_circle`（`glass_row_fill` 玻璃底 + 1dp `uiAccentIndicatorStroke`）+ 相邻按钮 `10dp` 间距；首页推荐卡 `btnCardPlay` 去掉 `setBackgroundTintList(tone)` 高饱和染色，改 `GlassSurface.circle` 玻璃圆 + 18dp 主题色小三角。
  - **首页与乐库玻璃模块**：首页推荐卡（`buildRecommendCard`）、偶遇心动单曲三连卡（`buildTrioCard`）、宝藏歌单小卡（`buildPlaylistCoverCard`）、乐库分组大卡与分组内小格统一 `GlassSurface.card(this)`（内格用 `GlassSurface.listRow(this, false)`），替换原近实白 `bg_music_card`；顶栏刷新键、各分区头右侧刷新/更多钮（`btnSectionAction` 32dp 玻璃圆 + `ui_text_secondary`）、顶栏右侧菜单/批量/设置等辅助钮统一 `GlassSurface.circle`（`applyMusicGlassChrome` 的 `auxCircleIds` 列表统一维护）。分区标题旁的小三角 `ivSectionMark` 缩至 14dp 并用 `?attr/uiAccent` 柔和点缀。
- 歌单排序按歌单 id 存 `music_playlist_sort`（0 添加顺序 / 1 名称），收藏歌单另有 `music_collection_sort`。

### 2.9 我的（`PAGE_MINE`）

- 顶部标题显示农历日期；当天正好是节气交节日则只显示节气名（如「大雪」），否则显示农历（如「十月三十」）。
- 个人信息卡：头像、昵称、总听歌时长（超 24h 显示天）、右侧箭头进「听歌画像」。
- 三个统计入口：我喜欢 / 最近播放 / 本地音乐，显示真实数量。
- 歌单区两个可切换标签：**自建**（新建、导入占位、批量）与**收藏**（发现更多歌单）。
  行内左右 padding 与箭头 margin 置 0，与「新建歌单」行对齐。

### 2.10 设置（`PAGE_SETTINGS`）

按参考截图做成居中标题 + 白色圆角分组卡：

- **第一组**：播放设置、下载（占位）、推荐黑名单（占位）、桌面歌词、锁屏/蓝牙歌词开关、
  音质选择、定时关闭、缓存管理。
- **第二组「音源」**：添加远程、本地导入、重新加载、手动解析四个按钮 + 源列表（每行启停开关、复制、删除）。

**播放设置**（`PAGE_PLAY_SETTINGS`）：启动后自动播歌、耳机线控控制启动播放、
与其他应用一起播放（不抢音频焦点）、通知栏控制播放（后台播放）。

**音质选择**（`PAGE_QUALITY`）：WiFi / 非 WiFi 两套配置，各提供 128k / 320k / FLAC / FLAC 24bit，
默认 WiFi 为 FLAC、移动网络为 128k；切换后重新解析当前歌曲地址。
配置键 `quality_wifi` / `quality_mobile`，临时覆盖值只在当前进程有效。

**定时关闭**：底部抽屉右滑刻度 0/15/30/45/60/90/120 分钟 + 「播完整首歌再停止」+「关闭定时」。 定时抽屉 `timerContainer`、临时音质抽屉容器及内层 ScrollView、临时音效抽屉面板（`music_effect_sheet.xml`）均改 `wrap_content`（去掉固定 50% 半屏 `weight=1`），底部只留自身 16~20dp padding，消除面板下方大片空白。
状态存 `timer_end`（wall clock）与 `timer_finish_current`，500ms 轮询到点暂停；
设置行显示剩余分钟或「未开启」。

**缓存管理**：封面缓存（Glide `cacheDir/glide_cache`，兼容旧 `image_manager_disk_cache`）、
歌曲缓存（`music_cache` / `music_downloads`）、全部缓存，异步计算大小，清理全部前二次确认。

**备份与同步**（`MusicBackupUtil`，设置页「备份与同步」分组）：音乐数据落在独立 SharedPreferences，
按 SP 文件粒度导出成一份 JSON（`format:1`、`app:"tvboxos_music"`、`prefs:{<spName>:{<key>:{t,v}}}`），
另在顶层 `scriptFiles:{<fileName>:<脚本正文>}` 附带 `filesDir/lx_sources/*.js` 脚本正文（跨机恢复不丢脚本文件），
与视频板块 `BackupUtil` 的 JSON 文本 + 文件选择器方案一致、但不碰全局 Hawk / 视频 DB。
白名单 `PREF_NAMES` 覆盖音乐源（`lx_music_sources`）、听歌数据（`music_play_history` / `music_recent` /
`music_last_play`）、自建歌单（`music_custom_playlists`）、收藏歌单（`music_collect_playlists` /
`music_recent_playlists`）、喜欢（`music_favorites`）、搜索历史、歌词配置/偏移/来源、排序、
宝藏歌单网格模式、桌面歌词、音效预设与参数、响度、缓存上限、音频兼容等 25 个 SP。
值类型支持 bool/int/long/float/string/stringset；`preview()` 校验 `app` 标签并统计音乐源、
听歌记录、自建/收藏歌单、喜欢、配置项数；`restore()` 对白名单内每个 SP 先 `clear()` 再逐条写回
（覆盖式同步；备份中缺失的 SP 桶也执行 `clear()` 清掉本机旧值）并还原 `scriptFiles` 到 `lx_sources`
（`LxSourceStore.writeScriptText` 校验文件名与 LX 脚本特征，防 HTML 错误页覆盖），
随后 `PlayHistory.reload()` 重读画像记录缓存、`SoundPresetStore.invalidateCaches()` 清自定义预设缓存；
导出前先 `PlayHistory.flush()` 等后台追加落盘队列写完（`append` 在 `LOCK` 内写盘，防迟到旧快照覆盖恢复结果）；
导入成功后调 `loadSources()` 重载音源，并立即 `buildStatsPage(false)`、`buildMinePage()`、`buildPresetCards()` + `refreshEffectPage()` 重绘当前会话界面；
随后 `redownloadRemoteSources()` 对所有 `remote=true` 且 `origin` 为 http/https 的脚本按原 URL 异步重下正文，写回原 `fileName`（保留 `id`/`enabled`），
全部结束（含失败）后再次 `loadSources()`（`remoteRedownloadGeneration` 防连续恢复乱序）；下载失败或超时的脚本沿用备份内嵌正文/本地文件。
导出 `ACTION_CREATE_DOCUMENT`（默认名 `mbox_music_backup_yyyyMMdd_HHmm.json`）、
导入 `ACTION_OPEN_DOCUMENT`（读上限 16MB + 二次确认弹窗）。

### 2.11 桌面歌词与通知栏

- **桌面歌词**（`PAGE_DESKTOP_LYRIC`）：`TYPE_APPLICATION_OVERLAY` 悬浮窗，无底、纯文字 + 阴影；
  字号 12–48sp、透明度 10–100%、颜色、最大 1–3 行、水平/垂直各三档对齐，全部用 SeekBar / 芯片自由调；
  按住拖动，锁定后加 `FLAG_NOT_TOUCHABLE` 点得穿，位置可复位。首次出现在顶部居中。
  没有悬浮窗权限时跳系统授权页，回来没给就把开关拨回去。
- **通知栏 / 锁屏**：`MusicNotificationService` 是前台服务（`foregroundServiceType=mediaPlayback`）+
  `MediaSessionCompat`。播放器仍在 Activity 里，服务只负责「显示 + 转发」：
  MediaStyle 通知（上一首 / 播放暂停 / 下一首），`Bridge` 把耳机线控和车机按键送回 Activity。
  当前歌词行同时塞进 `METADATA_KEY_DISPLAY_SUBTITLE` 与 `METADATA_KEY_ALBUM`，
  锁屏读副标题、车机读 album，两边都能看到词。通知 1 秒节流，切歌/播放态变化强制推。
- 拔耳机或断蓝牙（`ACTION_AUDIO_BECOMING_NOISY`）自动暂停；「耳机线控启动播放」关闭时，
  暂停态下的线控播放键直接忽略。

## 三、播放内核

### 3.1 播放器与音频焦点

- ExoPlayer 2.19.1（`player` 模块统一提供），音乐只用一个 `ExoPlayer` 实例。
- `applyAudioFocusSetting()`：关闭「与其他应用一起播放」时 `setAudioAttributes(..., true)` 抢焦点，
  开启时 `false`，可以和其他 App 同时出声。
- 播放/暂停用 `ValueAnimator + LinearInterpolator` 直接动 `setVolume()`：暂停 240ms 淡出后 pause，
  播放 320ms 淡入；距结尾 1.6s 内按剩余时长线性收尾，往回拖超过窗口 800ms 自动复位音量。

### 3.2 播放模式

最终只保留 **顺序播放 / 单曲循环** 两种（随机模式在迭代中删除）。队列面板按钮和歌曲详情抽屉胶囊
共用 `playMode` 与 `playModeShortLabel()`；恢复播放时把历史值 `2` 归一为顺序。

### 3.3 队列与续播

- `saveLastPlay()` 存整条队列（≤300 首）+ 索引 + 模式 + 进度到 `music_last_play`；
  周期 tick 只走 `savePosition()`，不反复序列化队列。
- `playAt()` 用 `saveLastPlay(0)`，避免把上一首的进度记到新歌上。
- `restoreLastPlay()` 还原队列、索引、模式，并兼容老版本只存单首的 `current` 字段；
  「启动后自动播歌」关闭时只恢复不播放。

### 3.4 跨平台回退

- **播放源**：`resolveWithFallback()` 先走本平台 LX 解析；失败后按「歌名 + 歌手」在其他平台搜同款，
  最多再试 4 个平台。成功后替换队列里的曲目，只刷新音源标记/封面/歌词，不动播放进度，并 toast 提示。
- **歌词**：`loadLyric()` 先取本平台，失败后 `lyricRichFallback()` 按歌名+歌手逐平台匹配同名同歌手再取。
  酷狗走 `krcs.kugou.com/search` 候选（优先歌手匹配）→ `download` Base64 解码；
  咪咕没有按 id 查歌词的公开接口，改为按歌名搜索后从结果的 `lrcUrl` / `lyricUrl` 下载纯文本。

### 3.5 音频缓存

- `MusicAudioCache`：`SimpleCache` + `CacheDataSource`，目录 `cacheDir/music_cache`，默认上限 512MB，
  可选 256MB / 512MB / 1GB / 2GB。
- **缓存键用 `source:songId:quality`，不用播放 URL**——音源地址带过期签名，用 URL 当键几乎命中不了。
- `prepare()` 使用 `DefaultMediaSourceFactory(MusicAudioCache.dataSourceFactory(...))`，
  先命中本地缓存，未命中再走网络并写回；本地 raw 资源仍走 `setMediaItem`。
- 上限变更在**下一次 `prepare` 时重建缓存**，避免打断当前播放；新上限小于当前已用缓存时拒绝写入
  （抽屉里对应档位置灰并提示先清理）。清缓存前先 `player.stop()`，避免文件仍被占用。

## 四、音源（LX 脚本）

- **契约**：在项目已有的 `quickjs` 模块上实现 `lx.send / lx.on / lx.request / lx.utils`，
  多条脚本跑在同一个 QuickJS 上下文，各自通过 `inited` 事件声明支持的平台；
  播放时按 `track.source` 找到对应平台再派发 `musicUrl` 请求。
- **执行细节**：wrapper 的 `JSFunction.call` 不会排空 Promise 微任务，而 `evaluate` 会，
  所以所有 JS 入口一律走 `evaluate`，之后补一次 pump。
- **导入**：远程地址或本地文件；`looksLikeLxScript()` 兼容 `globalThis['lx']` / `window.lx` / `self.lx`
  等混淆写法，导入时去掉 UTF-8 BOM。
- **存储**：元信息（名称、版本、作者、描述、来源、启用状态）存 `lx_music_sources`，
  脚本正文存 `filesDir/lx_sources`——单个脚本可能几百 KB，塞进 SharedPreferences 容易触发事务上限。
- **启停**：每行 SwitchCompat；禁用后保留脚本但不参与 `LxSourceEngine.load`。
  远程源可复制地址，本地源隐藏复制按钮。
- `lx-preload.js` 补了 `Promise.any` / `Promise.allSettled` 等兼容实现，避免新版脚本在 QuickJS 里解析失败。
- 内置演示源已删除，首次使用需要自行导入音源脚本；没有音源时列表和搜索仍可用，点播放会失败并提示。

## 五、平台接口（`PlatformApi`）

| 平台 | 代号 | 搜索 | 榜单 | 歌单 | 歌词 |
| --- | --- | --- | --- | --- | --- |
| 酷狗 | `kg` | `mobilecdn.kugou.com` | 有 | `getSpecial` + `special/song` | `krcs` 候选 + Base64 解码 |
| 酷我 | `kw` | `search.kuwo.cn/r.s`（单引号伪 JSON） | 有 | `getRcmPlayList` + `pl.svc` | 有 |
| QQ 音乐 | `tx` | `c.y.qq.com/soso/fcgi-bin/search_for_qq_cp` | 有 | `musicu.fcg` 推荐流 + `fcg_ucc_getcdinfo_byids_cp` | 有 |
| 网易云 | `wy` | `api/search/get` | 有 | `api/playlist/list` + `v6/playlist/detail` | `lv=-1&yv=-1` 同时拿 LRC + yrc |
| 咪咕 | `mg` | jadeite v3（MD5 签名头） | `querycontentbyId.do` | `playlist-square-recommend` + `playlist/song/v2.0` | 搜索结果的 `lrcUrl` |

解析一律防御式：单条失败跳过，不让一个字段改名导致整页空掉。几个踩过的坑：

- **酷我歌单**返回标准 JSON，搜索接口返回单引号伪 JSON，两者不能共用一套替换逻辑。
  统一走 `parseJsonLoose()`：先按标准 JSON 解，失败再替换单引号重试。
  歌单封面字段补 `albumpic` / `musicPic`，标题/歌手解 `&nbsp;` 等实体。
- **QQ 歌单**返回字段是 `mid / name / singer[].name / album.mid`，与搜索的 `songmid / songname` 不同，
  `parseTxCdSongs()` 两套都兼容。
- **网易云歌单**匿名 `api/playlist/detail` 只给前 10 首，改为 `v6/playlist/detail?n=1000`
  取完整 `trackIds`，再用 `api/song/detail` 每 50 个一批补歌曲信息。
- **咪咕歌词**结果 `resultList` 是嵌套数组，需要摊平。
- 歌单歌曲数不再截断 30 首：酷狗/酷我用 `pageSize/rn=1000`，QQ/网易云返回全部，咪咕按 `totalCount` 翻页。

## 六、听歌画像

### 6.1 采集

- `PlayRecord` + `PlayHistory`：播放时长按 ticker 真实播放状态累计（`SystemClock` 差值，暂停不计），
  切歌 / 退出模块时 `flushPlayRecord()` 结算。
- **有效播放** = 听满 30 秒或整首 50%，跳歌不落盘。
- 历史存 `music_play_history`，上限 2000 条；**内存缓存 + 单线程池落盘**，避免切歌时同步序列化几千条卡主线程。

### 6.2 统计口径（`MusicStats`）

- 总时长不去重；歌曲数按 `source|songId` 去重；活跃天数按自然日去重。
- 周期按本地时区自然年 / 月 / 周，周从周一开始（周日换算为 0）。
- 环比用「本周期开始前 1ms」反推上一周期，跨月天数不同也不会错。
- 时段取 `startMs` 的小时；曲风多标签每命中一个各计一次，所以占比之和可能超过 100%。
- 曲风来源：平台不返回曲风，用 `guessGenres(歌名, 专辑, 来源歌单名)` 关键词归类
  （DJ/电子、古风、纯音乐、摇滚、民谣、说唱、现场、爵士、二次元、网络热歌、车载、抒情），全不命中归「其他」。
- Top10 不在 `MusicStats` 里截断——界面要按「次数 / 时长」两种口径排序，先砍 10 条会让按时长排的不是真正的 Top10。

### 6.3 图表（自绘 Canvas）

| View | 表现 |
| --- | --- |
| `StatsTrendView` | 二次贝塞尔平滑折线 + 渐变面积，入场从基线长起；按住/拖动显示气泡（时长 + 次数），父容器禁止拦截触摸 |
| `StatsHourBarView` | 24 根柱子错峰生长，峰值小时实色 + 径向光晕 |
| `StatsDonutView` | 环形图扇形依次展开，中间显示占比最高的曲风 |

页面还有总览四项数字滚动、Top10 底条按 `layout_weight` 伸缩、画像文案（深夜占比 / 周末或工作日更活跃 / 最常听歌手 / 最常打开时段）。

## 七、持久化一览

| SharedPreferences | 内容 |
| --- | --- |
| `music_favorites` / `music_fav_sort` | 我喜欢列表 / 排序方式 |
| `music_recent` | 最近播放（歌曲） |
| `music_custom_playlists` | 自建歌单 |
| `music_collect_playlists` / `music_collection_sort` | 收藏的平台歌单 / 排序 |
| `music_recent_playlists` | 最近播放歌单（≤50） |
| `music_last_play` | 整条队列 + 索引 + 模式 + 进度 |
| `music_settings` | 播放设置、音质、定时、锁屏歌词、桌面歌词开关、后台播放等 |
| `music_lyric_config` | 歌词字号、模糊、逐字开关、字体 |
| `music_search_history` | 搜索历史（≤20） |
| `music_playlist_sort` | 自建歌单内排序（按歌单 id） |
| `music_play_history` | 播放记录（≤2000） |
| `music_audio_cache` | 音频缓存上限（MB） |
| `music_effect_route_state` | 四个输出路径各自的音效参数快照（JSON） |
| `music_effect_options` | 按设备记忆、限幅、响度匹配、目标电平、音频处理模式 |
| `music_loudness` | 曲目响度缓存（`平台:歌曲id` → LUFS） |
| `music_desktop_lyric` | 桌面歌词字号/透明度/颜色/行数/对齐/位置/锁定 |
| `lx_music_sources` | 音源脚本元信息与启用状态 |
| `music_downloads` / `music_cache` | 下载与缓存目录（文件系统） |

## 八、视觉与主题

- 全局强调色统一为 **#4DC997**（日间/夜间同步），`ui_accent` / pressed / disabled / soft / on_accent
  及玻璃描边、开关、选中背景一起改；`music_tone_*`、`music_favorite_red`、`music_search_icon` 等语义色保留。
- 图标统一为矢量 `ic_music_*`，基础色深色 `#FF1F1F1F`，布局里用 `android:tint` / `drawableTint` 按主题着色；
  同一功能只用一个图标，避免「同图标不同功能」。
- 应用图标为矢量自适应图标：浅绿底 `#E4F9E4` + 绿色播放卡片 + 白色三角 + 双八分音符；
  API 26+ 走 `mipmap-anydpi-v26`，低版本保留位图回退。
- 底部抽屉统一 `bg_music_sheet`（#EDECF2 底 + 顶部圆角），设置行 `bg_settings_row`
  （focused → `ui_accent_soft`，pressed → `ui_surface_pressed`）。

## 八.五、歌单二维码分享与相册导入

> 实现类：`ui/activity/music/MusicQrTransferController.java`（宿主字段 `qrTransferController`）
> 与 `music/qr/` 下 `MusicQrCodec` / `MusicQrMultiDecoder` / `MusicQrPoster` / `MusicQrTrackHydrator`
> 以及方案 4 隐形海报四件套 `MusicStealthSpec` / `MusicStealthCarrier` / `MusicStealthPoster` / `MusicStealthDecoder`。

- **入口接线**：
  - 导入：「我的 → 导入歌单」`btnMineImport` → `showImportSheet()` 向上抽屉 `music_import_sheet.xml`（固定浅底玻璃 `bg_music_sheet` + `music_sheet_*` 配色）。
    提供「从相册选择二维码图片」与「解析平台歌单链接」（右侧「即将支持」胶囊徽标，点击仅 toast 明确未开放）。
  - 分享：`btnPltShare`（自建歌单 `playlistTracks(currentPlaylistId)`）、`btnColShare`（`collectionTracks` / 平台歌单引用）、`btnFavShare`（`favoriteTracks()`）→ `share(ShareSpec)`（`shareTracks` 保留为兼容入口）。`ShareSpec` 统一携带标题/描述/来源/默认封面 URL/曲目/可选歌单引用。
- **编码协议（`MusicQrCodec`）**：
  - 载荷只含 `(source, id)`，过滤 `isLocal()` 与非五平台曲目并按 `(source,id)` 去重。**已解除 500 首上限**：编码保留全部有效曲目，实际容量由 `MAX_SHARDS=64` 与单帧容量（EC H 维度 / 256KB 压缩载荷 / 512KB 解压上限）决定；超出时二分查找能完整容纳的最大前缀并优雅截断（`truncated=true`，UI 摘要追加 `music_qr_stealth_truncated_note`）。`MAX_TRACKS=20000` 仅作解码端防御损坏载荷的安全上限。
  - 二进制按「连续同平台 run」分段（保留跨平台顺序）：kind 0 无前导零规范数字走 64 位 varint（兼容 `2729390570` 等大数字 ID），kind 1 32 位 hex（酷狗 hash）转 16 字节，kind 2 其它字符串按 UTF-8 长度前缀存储（QQ songmid 含大小写原样保留，前导零数字自动降级防改写）。
  - 未压缩流 = `body + CRC32(body)`，外层信封 `MZ + version(1) + flags(bit0=压缩)`，zlib 压缩后与原流取小；解压上限 512KB。
  - Base45（RFC 9285 字符表，恰为 QR ALPHANUMERIC 字符集）编码后帧格式为 `MZ1-<batch6>-<seq1基>OF<total>:<part>.`。
    **铁律**：协议头全大写、末尾加 `.` 哨兵，确保 ZXing 选择 ALPHANUMERIC 模式（约 5.5bit/字符）且首尾无空白，`trim()` 不损坏数据。
  - 分片按目标约 2000 Base45 字符均衡切分（典型混合 500 首 3–4 张，纯酷狗极端约 7 张），纠错级别固定 EC L；分片总数上限 64 片（隐形海报 EC H 目标 1000 字符时约可容纳 3000~8000 首，视平台 ID 长度而定）。
- **海报生成（`MusicQrPoster`）**：`QRCodeWriter.encode(text, QR_CODE, 0, 0, hints)` 拿 1px/模块精确矩阵，先经 `new Decoder().decode(MusicQrPoster.stripQuietZone(matrix, 4))` 纯矩阵自校验（**必须剥掉四周静区**，`Decoder.decode(BitMatrix)` 直接从 `(0,0)` 读格式信息，带 4 模块静区会直接抛 `ChecksumException`），再按 `MODULE_PX=5` 整数像素块直绘到白底 Bitmap（不经过分数缩放插值）。1 个码单列、多个码两列，每格下方画 `第 i / N 张`。生成在后台线程执行，对话框 dismiss 时回收预览 Bitmap。
- **多二维码识别（`MusicQrMultiDecoder`）**：
  - **ZXing 3.3.0 坑**：`QRCodeReader` 默认 `Detector` 对部分高版本二维码即使干净原图也有 ~15%–50% 漏解（纯 `Decoder.decode(BitMatrix)` 100% 还原）；`GenericMultipleBarcodeReader` 网格裁切又常切到邻码定位角导致 0 检出。
  - 因此自研：子类化 `FinderPatternFinder` 扫 1:1:3:1:1 定位角 → 按屏幕叉积/边长比/夹角聚成 `(tl,tr,bl)` 三元组 → 用 `tl + (i-3)*u + (j-3)*v` 精确仿射采样成 `D×D` BitMatrix（尝试候选维度 `d0, d0±4, d0±8`）→ 交公开的 `com.google.zxing.qrcode.decoder.Decoder` 解码。
  - 相册图片经 `inJustDecodeBounds` 计算 `inSampleSize`（长边压到 ≤3200，`DECODE_MAX_SIDE`）后台解码成像素数组后识别；`StopCondition` 限制单图最多收集 64 个码文本。
  - **双模解码入口（`MusicQrTransferController.decodeSingleImage`）**：拿到像素后先调 `MusicStealthDecoder.decode`（非隐形海报找不到黑胶锚点，几十毫秒返回空），有 `isShardFrame` 帧则直接返回；否则回退 `MusicQrMultiDecoder.decode` 识别旧版白底多码图。
- **分片累积与导入落库**：
  - 选图器 `ACTION_GET_CONTENT` + `EXTRA_ALLOW_MULTIPLE`（单批最多 32 张图），请求码 `REQUEST_QR_IMAGE_IMPORT = 0x66`（`onActivityResult` 转交 `handleImagePickResult(Intent)`，兼容 `getData` 与 `getClipData`）。
  - `pendingBatches`（主线程 `LinkedHashMap`，容量上限 8 批）按 `batch` 累积 `ShardAssembler`，支持跨多次选图乱序补齐；`isComplete()` 后还须 `decodeTracks()` 通过魔数/CRC32 才弹出落点抽屉 `music_import_target_sheet.xml`。
  - 落点可选：新建歌单（`RenamePlaylistDialog` 输入名字，创建后跳转详情页）、加入我喜欢的音乐（追加去重）、已有自建歌单（`addTracksToCustomPlaylist`）。统一按 `(source,id)` 去重。
- **元数据后台补全（`MusicQrTrackHydrator`）**：二维码解出曲目暂以 `title = id` 占位（`needsMetadata` 据此识别）。后台 4 线程池 + 45s 超时 + OkHttp 取消：网易云 `/api/song/detail?ids=[...]`（50/批），QQ `musicu.fcg` `get_song_detail_yqq`（`song_mid` 单条并发），**酷狗 `http://m.kugou.com/app/i/getSongInfo.php?cmd=playInfo&hash=<hash>`**（匿名可用，取 `songName` / `singerName`（兜底 `author_name`/`choricSinger`）/ `album_img`（`{size}`→240，兜底 `trans_param.union_cover`），`fileName` 兜底解析歌名）。酷我/咪咕公开详情接口鉴权或限流不稳，暂不接入（保留 ID 标题，不影响按 ID 解析播放）。回调在主线程，合并前重新读取最新 SP 列表，只替换仍是占位标题的项（`MusicTrack.restore` 新实例），不覆盖用户中途增删。另在 `MusicCollectionController.buildPlaylistDetailPage` / `buildFavoritePage` 调 `MusicQrTransferController.hydratePlaceholdersIfNeeded`：打开歌单/喜欢页时若还有占位标题的已导入曲目（如旧版本导入的酷狗歌）会自动补全一次，会话内按 `source+id` 去重避免重复请求。
- **分享保存与发送（多海报批量导出）**：分享 `shareTracks` 后台按 `result.shardCount()` 逐张渲染全部 N 张同系列海报（每张藏 1 片，角标/副标题为 `01 / N`…`N / N`，底图仍由 `hash(title, frame)` 独立随机）；每张渲染后立即把完整 PNG 写入 `externalCacheDir/qr_share/mbox_qr_<stamp>_<NN>.png`（兜底 `cacheDir`）并生成 `480×600` 预览 Bitmap，随即回收完整大图（峰值内存只保留 N 张预览，避免 8×21MB OOM），生成前清理 24h 前旧缓存；循环期间用 `music_qr_share_generating_multi` 轻提示进度。分享预览抽屉 `music_qr_share_sheet.xml`：N>1 时显示 `tvQrPosterPage`（第 i/N 张）+ 横向缩略图条 `qrPosterThumbRow`（点击切换大图预览，选中高亮），按钮文案切为「保存全部到相册 / 发送全部图片」。保存走 `MediaStore.Images.Media`（`RELATIVE_PATH = Pictures/MBox` + `IS_PENDING` 先 1 后 0，单张 `MBox_Stealth_<ts>.png` / 多张 `MBox_Stealth_<ts>_<NN>.png`），后台线程逐文件流式拷贝不重新编码大图；发送经现有 FileProvider（`${applicationId}.fileprovider`）单张 `ACTION_SEND`、多张 `ACTION_SEND_MULTIPLE` + `FLAG_GRANT_READ_URI_PERMISSION`。对话框 dismiss 时回收全部预览 Bitmap。多张导入复用既有 `ACTION_GET_CONTENT` 多选与 `ShardAssembler` 自动合并。
- 单元测试：`MusicQrCodecTest`（7 个用例：ID 类型往返/前导零/去重/本地过滤、500 纯酷狗逆序分片、500 数字压缩、620 首不截断全量往返 + 超 64 片优雅截断、哨兵 trim 与 CRC 篡改拦截、多码像素海报经 `MusicQrMultiDecoder` 端到端还原 500 首、`MusicQrPoster` 剥静区自校验回归）+ `MusicStealthCodecTest`（4 个用例，见下），共 **11/11 通过**。

### 方案 4 隐形艺术海报原型（EC H + 双通道载波 + 4 黑胶锚点，2026-12-26）

- **分片与批量导出**：分享 `shareTracks` 用 `MusicQrCodec.encode(tracks, 1000, 137)` 按 **EC H 纠错 + 最大矩阵边长 `SPAN=137`（V30）** 自动重切分片（EC H 容量远小于 EC L，1050 字符帧已达 `dim=137`，故单片 Base45 目标定为 `MusicStealthSpec.TARGET_SHARD_CHARS = 1000`）。**已开放多海报批量导出**：一次生成全部 N 张同系列海报（`shardIndex = 0..N-1`），`shardCount==1` 用 `music_qr_stealth_summary_complete` 摘要，多片用 `music_qr_stealth_summary_series` 提示「共 N 张同系列隐形海报，保存全部或发送全部，导入时一次多选自动合并分片」。导入端完全复用既有 `ShardAssembler` 跨次累积与 `MusicQrTrackHydrator` 补全。
- **固定网格几何（`MusicStealthSpec`）**：海报 `2048×2560`，中部艺术区 `BOX=1920²` 位于 `(64, 400)`；标准网格 `SPAN=137`、`CELL_PX=12`（跨度 1644px），码体 `dim`（`137,133,…`）按 `offset=(SPAN-dim)/2` 整数模块居中嵌入 `SPAN` 网格。解码器只需在标准网格上算一次相关矩阵，再按候选 `dim` 切居中子矩阵试解，无需预知版本。4 个黑胶圆盘锚点位于标准网格 `(-5,-5)` 等四角外侧 5 模块处（支持旋转/缩放/透视单应变换），`137 % 4 == 1` 使居中偏移恒为整数模块。
- **双通道正交正弦载波（`MusicStealthCarrier`，纯 Java）**：载波 `cv = cos(2π(dx+0.5)/cell)·cos(2π(dy+0.5)/cell)`，黑模块取负、白模块取正：
  - 亮度偏移 `dL = ±A_L·cv`（默认 `A_L = 11.0`，RGB 同加）；
  - 色度偏移 `dC = ±A_C·cv`（默认 `A_C = 4.0`），`R += dC`、`G += (-0.299/0.587)·dC`。
  在亮度特征 `Y = 0.299R+0.587G+0.114B` 与色度特征 `F = R-G` 中两路信号严格正交分离。
  - **关键实测结论（JPEG 4:2:0）**：无损原图色度信噪强，但经 JPEG（4:2:0 色度 2×2 降采样 + 粗量化）后色度相关幅度衰减约 **91%**（近乎纯噪声），而亮度信号几乎无损。若用 `1/sigma` 纯方差归一化融合会给弱色度噪声过大权重，故解码采用**三级策略**：① 亮度通道单独解码（主力，兼容 JPEG 55/70/85、缩至 1600/1080 宽、灰度化）；② 色度通道单独解码（无损原图补充）；③ 阻尼融合兜底（色度权重乘 `0.35*sigmaC/(sigmaC+40)` 阻尼）。每路在模块内取 8 个对称子采样点与载波做匹配滤波相关，再做多分位阈值扫描（0.50/0.47/0.53…）交 ZXing `Decoder` 解码并以 `isShardFrame` 严格过滤。
- **黑胶艺术锚点定位（`MusicStealthDecoder`）**：4 个黑胶圆盘（暖白外环 r=46 + 深色盘 r=38 + 暖金圆心 r=12 + 暖色外发光 r=56）画在载波嵌入**之后**以免被污染；解码端在标称位置 ±5.5% 窗口内做「外环-内盘亮度差 + 环完整性」粗搜 + 1px 细搜 + 暗像素（亮度 <85）质心迭代精修，4 点解单应矩阵（Gauss 消元）做双线性插值采样。
- **海报视觉（`MusicStealthPoster`，Android Canvas）**：**暖色系 + 去卡片化全幅底图 + 先画底图再叠载波 + 内容种子受控随机**。整张 `2048×2560` 用同一套连续暖色渐变/光球/全幅丝带绘制（无独立亮色卡片与描边，消除矩形分界）；内置三套策展暖色调色板（琥珀余晖 / 玫瑰暮色 / 蜜桃日落，含基底、6 个光球、丝带、同心环与强调色，封面主色只以 ~15% 权重混入），由 `hash(title, frame)` 作为 `Random` 种子决定：渐变方向、光球位置/半径（±5%/±8% 抖动）、丝带数量(7~9)/曲线/宽度、同心环中心/半径、颗粒噪声均受控变化，因此不同分片/歌单构图各不相同但始终在安全美学区间内。载波区内的装饰与可读文字全部**先画进底图**：黑胶同心纹/声波涟漪环、歌单标题半透明大水印、横向声波折线、细腻胶片颗粒，以及**前 10 首曲目列表**（柔和暖黑垂直羽化雾带 + 居中 `TRACKLIST · TOP N` 暖金小标与细线 + `01`~`10` 40px 暖金序号与 46px 暖白「歌名 / 歌手」逐行水平居中，行高 68px，`ellipsizeToWidth` 防超宽；文字色留亮度余量避免预补偿削顶）；随后由 `embedCarrierOnPoster` 在中央 `(BOX_X, BOX_Y)` 的 1920² 区域上叠双通道正弦载波；顶部/底部只在载波网格之外叠暖黑暗角（`drawReadabilityScrims`）保证文字可读且不衰减载波。左上错位叠放 3 张圆角封面（Glide `.asBitmap().load(cover).centerCrop().submit(480,480).get(5, SECONDS)` 同步下载，无封面槽位画暖色渐变黑胶占位）；右侧胶囊标签、`01 / N` 角标、歌单标题、副标题；底部 footer 与暖金音波竖条。4 个暖白外环/暖金圆心的黑胶锚点最后绘制，不被底图/文字污染。`MusicQrTransferController.shareTracks` 取前 10 首非占位曲目传入 `trackMeta`。文案全部由 `strings.xml` 传入，不硬编码中文。
- **载波抗文字干扰（关键）**：`MusicStealthCarrier.embedCarrierPixels` 在嵌入前按与解码端相同的 8×8 采样网格计算每模块底图的亮度载波投影偏置 `baseDot`（`baseProjection`），把该模块亮度载波幅度局部改为 `(sign*A_L - baseDot/PROJ_NORM)`，使「底图+载波」总投影恰为 `sign*A_L*PROJ_NORM`；否则高对比大字（尤其中小版本二维码、1080 宽 + JPEG70 重压）的模块偏置会淹没 ±A_L 载波导致解码失败。默认亮度摆幅调至 `A_L=11`（`MusicStealthSpec.DEFAULT_LUMA_AMPLITUDE`）留纠错余量。
- **解码候选维度**：`MusicStealthDecoder.tryDecodeMatrix` 枚举合法边长 `137,133,…,21`（曾下限卡在 61，导致 1~10 首小歌单低版本二维码完全无法识别）。
- **屏幕对传（方案 3：时间频闪互补帧，独立于海报玩法）**：
  - **入口**：分享按钮先弹 `music_qr_share_mode_sheet.xml` 选择「生成隐形艺术海报」或「屏幕对传（隔空发送）」；`startAirSend` 只做 `MusicQrCodec.encode`（不渲染海报图），把 `frames/title/trackCount/trackLines` 通过 Intent 传给 `MusicAirSendActivity`。导入抽屉新增 `btnImportFromAir`「屏幕对传接收」→ `MusicAirReceiveActivity`（请求码 `REQUEST_AIR_RECEIVE=0x67`）；接收端回传 `ArrayList<String> frames`，`handleAirReceiveResult` 过滤后走既有 `processDecodedFrames`（分片累积/校验/落点抽屉/元数据补全全部复用）。
  - **发送端（`music/air/AirSendPoster` + `AirSendView` + `MusicAirSendActivity`）**：沿用 `MusicStealthSpec` 固定几何（2048×2560、SPAN=137 标准网格、4 角锚点位置），但底图在载波网格区域内只有平滑暖色渐变、无高对比文字（标题/前 10 首曲目排布在网格外顶部，行底 ≤ 409px 避免与锚点白环粘连；底部说明在网格外）。发送端锚点改为专用高对比样式：纯白外盘 r=50 + 深色内盘 r=30 + 暖金圆心 r=10 + 外发光 r=62。对每个分片用 EC H 矩阵生成一对互补相位帧：**线性光空间乘性调制** `channel_lin * (1 ± 0.42·cv)`（`AirTransferProtocol.AIR_MODULATION_AMP`），两帧线性平均严格等于底图（实测最大 sRGB 误差 0），人眼积分看到稳定暖色画面，摄像头短曝光单帧看到强载波；`AirSendView` 用 `Choreographer` 逐帧交替绘制 A/B，`MusicAirSendActivity` 保持常亮 + 屏幕亮度 1.0，每片停留 `SHARD_DURATION_MS=5200ms` 循环播放，后台线程生成下一片相位（约 130~165ms/片），切换时回收旧帧。
  - **接收端（`MusicAirReceiveActivity` + `music/air/AirAnchorFinder` + `MusicStealthDecoder.decodeWithAnchors`）**：Camera2 后置相机，ImageReader 取接近 1600×1200 的 YUV_420_888 高分辨率（竖屏旋转后单模块约 5~7px）；优先 `CONTROL_AE_MODE_OFF` 手动 3ms 短曝光冻结频闪相位 + 按帧均值亮度每 15 帧自适应调整 ISO（60~185 目标区间），不支持则回退自动曝光；每帧取 Y 平面按 `SENSOR_ORIENTATION`/显示旋转转为正立灰度 ARGB（不依赖 JPEG/色度）；`AirAnchorFinder` 降采样取局部最大亮度→自适应阈值亮斑连通域→全分辨率白环亮/内盘暗校验 + 白环与深色内盘双质心亚像素精修（降采样质心 ±ds 误差会导致 5px 模块解码失败）→选面积最大且几何合理的四点凸四边形，输出 [左上,右上,左下,右下]；随后依次尝试 4 种循环角点对应（兼容 90° 倍数旋转）调用 `MusicStealthDecoder.decodeWithAnchors`。`MusicStealthDecoder` 新增 `decodeWithAnchors` 公开入口，并在正常极性三路失败后用**反极性**权重重试（互补帧 B 相位等于二维码矩阵取反，摄像头可能抓到任一相位）。解码节流 140ms；每收到新分片震动反馈并更新进度；同一批次收齐后 `decodeTracks()` 做 CRC32 校验，成功则把全部分片帧经 `setResult` 回传宿主自动弹导入落点抽屉；手动结束也会回传已收集分片供宿主暂存补片。
  - **验证（模拟器 ART，`AirTestCli`）**：500 首 8 片逐片验证，`AirSendPoster.buildPhaseBitmaps` 每片约 130~165ms；线性光互补平均还原底图 `maxDiff=0`；模拟相机画面（黑底内嵌海报 960×1280/1080×1920/1200×1600/1440×1920/2048×2560 及 ±7° 旋转）下 A/B 两相位全部解码成功（含极性反转与 4 向角点尝试），无人为载波的底图解码失败符合预期。Camera2 实时链路与真实双机对拍未在模拟器实测（需真机验证）。
- **两个隐蔽工程坑（已修并加回归测试）**：
  1. **ZXing 3.3.0 `Decoder.decode(BitMatrix)` 成功路径不 remask**：会在 `readCodewords` 阶段原地 unmask 传入矩阵（失败分支还可能 `mirror()` 原地翻转），成功后直接 `areturn` 不还原！因此 `buildEcHMatrix` 自校验必须传 `(BitMatrix) matrix.clone()`，解码循环每次新建 `BitMatrix` 只解一次。
  2. **像素数组写回必须带 `0xFF` alpha**：`embedCarrierPixels` 曾只写 RGB 导致嵌入区 alpha=0 变全透明灰块（纯数组测试不经 Alpha 合成测不出），现已写 `0xFF000000 | (nr<<16) | (ng<<8) | nb` 并在单测断言每个像素 alpha 为 `0xFF`。
- `MusicStealthCodecTest` 4 用例：EC H 500 首分片 `dim<=SPAN` 且 `%4==1`、原矩阵不被自校验污染、拼回 ID/顺序一致；带锚点模拟海报在原图/1600/1080 缩放/纯灰度下解码并合并还原 500 首（含 alpha=0xFF 断言）；4 首小歌单低版本（`dim<61`）解码回归；棋盘格普通图不误报。
- **模拟器 ART + Skia 实测（2026-12-26，`emulator-5554`）**：真实歌单前 500 首切成 8 片，用生产 `MusicStealthPoster.render`（下载真实 QQ 封面）出图存相册后从磁盘读回解码：PNG 原图、JPEG q85/q70/q55、缩至 1600×2000 + JPEG q70、缩至 1080×1350 + JPEG q70 共 **6 张全部与第 1 分片字符串逐字符完全相等（零误码）**；另造 60 首恰好 1 片（`01/01`）海报的 PNG 与 JPEG q70，均通过 `ShardAssembler.decodeTracks()` 魔数 + CRC32 校验并与原始 60 首 `(source,id)` 顺序逐一一致。**去卡片化全幅底图版本（标题水印/同心环/声波折线/丝带/颗粒均先画入载波区底图）重新实测同样 6+2 张全部零误码**，验证了「底图装饰在载波之下可与载波共存」。**暖色系 + 前 10 首可读曲目列表画入载波区底图版本重新实测同样 6+2 张全部零误码**（另专项测试满不透明常规字号/大字块文字在载波区底图内 PNG/JPEG70/1080 宽 JPEG70 共 9/9 通过）。随后按用户反馈修正：曲目文字改为居中并加大字号（46px），`MusicStealthCarrier` 增加偏置预补偿 + `A_L=11`，解码端候选维度下限 61→21；最终 500 首 6 张图 + 单分片 2 张 + 小歌单 4/10/20/40 首各自 PNG 与 1080 宽 JPEG70 全部零误码，且用户导出的 4 首小歌单海报（`dim=53`，帧长 133）已可正确解出。**批量导出全 8 张分片海报逐张实测**（`BatchCli`，模拟器 ART）：每张 `render≈240~350ms`、PNG 落盘≈2s，8 张 PNG 原图与各自 1080 宽 JPEG70 全部 `EXACT=true`。酷狗补全用 `KgHydrateTest` 在模拟器实测真实 hash `b3a52a7a958bf0aed0ebfba2e9a818b7` 解析出 `title=晴天 / artist=周杰伦 / cover=imge.kugou.com/stdmusic/240/...jpg`。

### 封面背景隐形海报 + 平台歌单引用（2026-12-27）

- **协议扩展（`MusicQrCodec`）**：信封 flags 新增 `FLAG_PLAYLIST_REF=0x02`（bit0 仍为 zlib 压缩）。曲目清单 body 保持 bit1=0 不变（向后兼容）；歌单引用 body（bit1=1）= `varint(平台码) + varint(ID 类型) + 单条 ID + UTF-8 歌单名/作者/封面 URL + varint(曲目数) + varint(播放量) + UTF-8 原始平台歌单链接`，与曲目清单共用 CRC32 + 可选 zlib + Base45 + 分片 + EC H 维度自检流程（`packEnvelope` 抽出共用）。新增 `PlaylistRef` 模型、`encodePlaylistRef`、`decodeEnvelopePlaylistRef`、`unpackEnvelope`；`ShardAssembler` 新增 `isPlaylistRef()` / `decodePlaylistRef()`，接收端按 flags 自动分流两条解码路径。通常仅 1 片。
- **平台歌单原始链接（`MusicSongSharePoster.playlistPageUrl`）**：wy `#/playlist?id=`、tx `y.qq.com/n/ryqq/playlist/`、kg `yy/html/special.html?specialid=`、kw `/playlist_detail/`、mg `/v3/music/playlist/`；链接随引用编码作展示/外部跳转，导入实际按 `platform + id` 走 `PlatformApi.playlistSongs` 拉起整张歌单。
- **封面背景海报（`MusicCoverPoster`）**：与 `MusicStealthPoster` 共享 `MusicStealthSpec` 几何与 `MusicStealthCarrier` 载波内核（复用其 `drawVinylAnchor`/`drawEllipsized`/`drawWaveBars`/`withAlpha` 改为包可见），但**以用户自定义封面 / 歌单封面为全幅背景**（centerCrop + 降饱和暖调 `ColorMatrix`，无封面时暖色渐变占位），载波区内仅叠柔和垂直羽化雾幕压低照片高频、**不放高对比文字**（解码最稳）；上下信息带（严格在载波网格之外）用更实的暖黑暗角（`0xFA→0xE2→0` / `0→0xE0→0xFA`）隔离封面自带文字，顶部排标题/描述/「来源 + 数量」胶囊，底部排「来源 · 共收录 N 首」/落款/音波/角标，4 角黑胶锚点最后画。
- **分享与自定义封面流程（`MusicQrTransferController`）**：`music_qr_share_mode_sheet.xml` 顶部新增背景封面行（`ivShareCoverThumb`/`tvShareCoverLabel`/`btnSharePickCover`「更换封面」/`btnShareCoverReset`「恢复默认」），相册单选经 `REQUEST_COVER_PICK=0x68` → `handleCoverPickResult` 解码缩至 ≤2048 后重建方式面板；`customCoverBitmap` 优先于 `loadPosterCover(spec)`（歌单封面 URL → 首曲封面）。`encodeShare(spec)` 分流：`spec.ref != null` 走 `encodePlaylistRef`，否则走 `encode(tracks)`；海报渲染统一走 `MusicCoverPoster.render`，屏幕对传 `startAirSend` 也复用 `encodeShare` 使平台歌单引用可隔空发送。
- **接收端直接拉起歌单**：`processDecodedFrames` 凑齐批次后先判 `assembler.isPlaylistRef()`，命中则 `handlePlaylistRef` 构造 `api.MusicPlaylist` 调用 `collectionController.openPlatformCollection`（进入详情并拉整张歌单）+ 未收藏则 `toggleCollectedPlaylist`，不再逐首导入落点抽屉；曲目清单批次维持原流程。
- **验证**：`MusicQrCodecTest` 新增 2 用例（歌单引用各平台/各 ID 类型往返 + 与曲目清单分流不误判），共 9 用例全过；模拟器 ART + Skia（`CoverCli`）对专辑封面风格/真实带文字封面/高对比棋盘/无封面 4 类背景、歌单引用与 120 首 2 片曲目清单，PNG / JPEG85 / 1080 宽 JPEG70 全部零误码，歌单引用往返字段一致；`render≈100~236ms`。

## 九、已知限制与待完成

- 「下载」「下载设置」「推荐黑名单」以及「导入歌单 → 解析平台歌单链接」目前是占位入口，点击只提示未开放（二维码分享、多海报批量导出与相册二维码导入已实现；wy/tx/kg 导入后元数据自动补全，kw/mg 暂保留 ID 标题）。
- 音效已做两阶段（10 段图形 + 参数 EQ / 场景预设 / 虚拟低音 / 展宽 / 交叉馈送 / 人声消除 / 混响 /
  响度两段式 / 真峰限幅 / 按设备记忆 / 系统音效让位 / 预设导入导出），HRTF 与车载噪声补偿未做，
  见 `design-sound-effects.md`。
- 平台接口均为公开无签名接口，平台改字段或加风控会失效；解析已尽量防御式，但仍需随平台调整。
- 音源脚本是第三方脚本，上游接口失效时表现为「能搜到、播不了」，需要用户更换脚本。
- 播放模式只保留顺序与单曲，随机模式已移除。
- 音乐模块按手机竖屏设计，未做 TV / 平板 / 横屏适配。

## 十、迭代记录（2026-12-07 ~ 12-19）

| 日期 | 主要改动 |
| --- | --- |
| 12-07 | 新增音乐模块（`5c79a17`）：LX 音源引擎、五平台接口、单 Activity 页面骨架；应用图标改矢量自适应；统一音乐图标；独立搜索页与自建歌单页；首页五平台随机汇总 + 咪咕；类喜欢集合详情与全量歌曲；首页滚动隔离、全部歌单页；歌词跨平台回退、逐字歌词与点击跳转；首页卡片吸附、设置页重做；通知栏服务、桌面歌词、队列记忆、淡入淡出、上下滑切歌 |
| 12-08 | 播放页返回固定到「我的」；控制组件尺寸统一；Mine 歌单标签；全部歌单页返回来源；Mine 标题农历节气；删除内置演示源；PlatformApi 补齐；封面主色环境背景；切歌进度闪回修复；QQ / 网易云 / 酷我歌单解析修复；听歌画像（记录、统计、三张 Canvas 图）；缓存管理、本地导入、音源启停 |
| 12-09 | 播放设置精简、音质选择二级页、定时关闭；歌曲详情抽屉与临时音质；桌面歌词扩展（字号/透明度/颜色/行数/对齐）；全局主题色统一 #4DC997；音频缓存与上限抽屉；批量替换模块图标；LX 混淆脚本导入兼容与预加载优化 |
| 12-13 | 音效第一阶段落地：自研 DSP 链（10 段图形 EQ / 外放高通 / 响度两段式 / 前瞻真峰限幅 / 增益斜坡）接入 ExoPlayer 音频出口；6 条场景预设 + 4 条设备基线叠加；按输出路径记忆；系统音效三档让位；音效抽屉与 `PAGE_EFFECT` 二级页；淡入淡出从 `player.setVolume` 迁到 DSP 增益节点。第二阶段：参数 EQ（对数坐标 + 精细视图）、虚拟低音、立体声展宽、交叉馈送（多声道自动旁通）、人声消除、Schroeder 混响、预设另存为与 SAF 导入导出。第三阶段前置：新增 8 条音色风格预设（流行/摇滚/古典/爵士/电子/人声/重低音/轻音乐），音效页重排为「风格 + 场景 + 快速调节（低音/高音/人声）」并把专业参数折叠进「高级设置」；设置页新增「音效设置」入口行 |
| 12-14 | 音效交互三处修复：旁通按钮由「按住对比」改为点击切换（文字 旁通/已旁通 + 主题色 + 顶部说明条），抽屉同步；`effectReturnPage` 记录来源页，从设置进音效页返回不再跳到播放页；「音频处理」单选圈改用音效页专用行 `item_effect_mode.xml`（22dp、主题绿） |
| 12-18 | 歌词页两项优化：① 切入歌词页即定位当前句——新增 `scrollLyricToCurrent(boolean)`，在 `openLyricPage` / `refreshLyricPageTrack` 时调用，等 `lyricViews` 完成测量（`OnGlobalLayoutListener` + `post` 兜底）再按行中心滚动，不再等下一句；② 左侧滑动校准——歌词舞台改为 `FrameLayout(lyricStage)` 叠加虚线辅助线 `lyricGuideLine`、提示条 `tvLyricCalibrateHint`、左侧 32dp「校」按钮 `btnLyricCalibrate`；拖动辅助线吸附到某句后点击应用整体偏移（`lyricOffsetMs`，±60s，<100ms 归零），长按重置，按 `source:id` 持久化到 `music_lyric_offset`；偏移参与高亮/逐字/点击跳转，校准期间暂停自动跟随与 3s 抢回。另修复「非 320k 音质人声极小」：`pickQuality` 偏好档源不支持时改为往上找（原来直接返回 128k，脚本收到不认识的 type 返回空/异常资源）；解析失败先按源支持的最高档重试一次再换平台（`retryQualityFor`）；`pickSameTrack` 增加 `versionTag` 版本标记比对（伴奏/纯音乐/消音/Live/DJ/翻唱等），不再把伴奏版当原曲；缓存键与响度键改用实际选中的音质 `pickedQuality` |
| 12-19 | ① 播放页歌手旁的「来源」标签改为可点：新增 `music_source_quick_sheet.xml` + `showSourceSwitchSheet()`，对每个已装 LX 源的平台按「歌名 歌手」搜索并用 `pickSameTrack` 过滤，只把确实搜到同款（同名同歌手同版本）的平台列进菜单，当前源置顶不可点；选中后 `switchTrackSource()` 替换队列条目、`applyFallbackSource` 刷新封面/歌词、`resumeSeekMs` 在 prepare 后 seek 回原进度并沿用播放状态。② 播放列表：`showPanel()` 后 `scrollPanelToCurrent()` 用 `scrollToPositionWithOffset(index, h/3)` 定位当前曲；`item_audio_track.xml` 序号位改 FrameLayout 内嵌 `PlayingBarsView`（三根错相位竖条，暂停静止、滚出屏幕停表），在线曲目不再显示「LX 演示曲」标签（本地曲仍标「本地」），`updatePlayButton()` 同步 `panelAdapter.setPlaying()` |
| 12-19 | 音效页按波点音乐结构重做：顶部三标签「银河音效 / 蝰蛇音效 / 环境音」；银河音效 = 顶部轮播（`EffectHeroView` 自绘轨道光晕 + 3 条特色预设 清澈人声/Live超现场/重低音，圆点可点、点卡片切下一张）+「推荐」列表（全部 11 条音色风格，行内「使用/使用中」按钮）；蝰蛇音效 = 六项特色宫格（AI智能音效/一键HiFi/3D环绕/超重低音/虚拟现场/纯净人声，对应 `smart/hifi/spatial/bass/live/vocal` 预设）；环境音 = 6 条使用场景；保留「我的预设」横滑卡片、快速调节、高级设置折叠（面板抽到 `music_effect_advanced_panel.xml` 用 include 复用）；**删除旁通按钮与旁通说明条**（页面右上与音效抽屉），改为底部固定「开启音效：<预设名> / 已启用·未启用」+ 总开关（`swEffectEnabled`，关 = `setUserBypass(true)`）；新增 `smart`（智能音效）/`hifi`（一键HiFi）/`spatial`（3D环绕）三条内置风格预设；新增条目布局 `item_effect_showcase.xml`、`item_effect_viper.xml`，图标 `ic_effect_*` 6 个，背景/指示点 drawable 若干 |
| 12-19 | 音效页结构调整与预设完善：顶部标签改为「乾坤音效 / 苍穹音效 / 天工音效 / 高级配置」四个（`tabEffectConfig` + `effectTabConfig`）；快速调节三滑块与整块高级设置面板从原页面底部移入「高级配置」标签（删除原折叠开关 `rowEffectAdvanced`/`tvEffectAdvancedToggle`/`bindAdvancedToggle`，面板 `music_effect_advanced_panel.xml` 去掉 `visibility=gone` 直接展示，`selectEffectTab` 支持 0–3 并点标签时 `effectScroll.scrollTo(0,0)`）；轮播扩为 5 条（vocal/spatial/live/bass/smart）；`SoundPresetStore` 重新调校全部内置预设（补充 preamp 抵消增益、高通、低音增强、展宽、混响与衰减），新增 4 条风格预设 `acoustic` 民谣原声 / `hiphop` 说唱嘻哈 / `ancient` 国风古韵 / `acg` 二次元 与 1 条场景预设 `cinema` 影院观影，`presetIcon` 补新图标映射（新增 `ic_effect_{acoustic,hiphop,ancient,acg,cinema}.xml`） |
| 12-19 | 歌词页「唱」按钮改为「源」（`music_lyric_sing` 文案改「源」，`showLyricSourceSheet()` + 新布局 `music_lyric_source_sheet.xml`）：点开并行探测各平台是否有当前歌歌词，有歌词的行可点（区分「有歌词·逐字/行级」），无歌词行置灰不可点；选中的来源按 `source:id` 存 `music_lyric_source`，`loadLyric()` 优先走指定平台（其它平台先搜索同款再取词），失败回落自动匹配；「自动匹配」行可清除指定来源。收藏/平台歌单详情页（`PAGE_COLLECTION_DETAIL`）：平台歌单右上角三点改为刷新键 `reloadCollection()` 重新拉取远程歌单；首页推荐轮播卡进入的汇总歌单隐藏右上角按钮，删除 `showCollectionMenu()` 及其排序对话框。首页「偶遇心动单曲」三首歌各自可点（`item_music_song_trio_card.xml` 增加 `rowTrio1/2/3`）：`playInsertNext()` 有队列时插到当前歌下一首并立即播放、播完续放原队列后续，无队列则以该曲起播；点整块仍进列表 |
| 12-20 | 音效预设去重与五项体验修复：`SoundPresetStore` 新增 `features()`（smart/hifi/spatial/bass/live/vocal 六条苍穹宫格预设单独成表，`findScene` 一并查找），`styles()` 去掉与苍穹重复的 vocal/bass/smart/hifi/spatial，`scenes()` 的 live 改为 `party` 派对现场（新增 `music_effect_preset_party/desc_party`），轮播改为 pop/electronic/acoustic/hiphop/acg，抽屉预设列表改为 styles+features+scenes；音效页标签栏包进 `HorizontalScrollView` 并给四个标签加 `singleLine`、间距收窄，不再把「高级配置」挤成竖条。歌词页「源」按钮背景改透明（`selectableItemBackgroundBorderless`）文字改 `ui_text_primary` 不透明。音质：`tvQualityChip` 可点击打开 `showQuickQualitySheet()`；新增 `reloadCurrentTrackKeepingProgress()` 在切音质重解析时通过 `resumeSeekMs` 保留进度与播放状态（`applyQualityChoice`/抽屉均走它）。歌曲详情抽屉 `playerTrackContainer` 与内部 ScrollView 改 `wrap_content` 去掉 2/3 屏高权重、底边距 12dp。播放页搜索图标 tint 改 `ui_text_primary` 加深 |
| 12-20 | 歌词时长匹配：`Lyric.lastTimeMs()` 计算歌词最后结束时间；`AudioPlayerActivity` 记录 `currentDurationMs`（bindTrack 清零，播放器 STATE_READY 写入）、`lyricEndMs`、`lyricManualPick`、`lyricDurationChecked`。`applyLyric()` 与 READY 时调 `checkLyricDurationMatch()`：歌词结束时间与歌曲时长差超过 `max(15s, 时长/5)` 时，并行向其它平台取歌词（`fetchLyricFromPlatform`），按 `|歌词结束时间-歌曲时长|` 选最贴近的一份（比当前至少近 1s 才替换），替换后静默刷新显示；用户手动指定歌词来源时不自动替换（来源失效回落自动时重新参与）。歌词来源抽屉中只有半截的歌词标注「歌词不全（到 mm:ss）」（新增 `music_lyric_source_incomplete`） |
| 12-20 | 桌面歌词两项调整：① 字体颜色取消 7 个预置色块（删除 `DesktopLyricWindow.COLORS` 与 `dlColorRow` 色块行），设置页改为可点的「字体颜色」行（`rowDlColor` + 圆形色样 `viewDlColorSwatch`），点击弹出调色板抽屉 `music_desktop_lyric_color_sheet.xml`（自绘 `ColorPickerView`：饱和度/明度色块 + 色相条 + 实时预览文字 + 确定/取消），确定后写入 `KEY_COLOR` 并刷新窗口样式；② 桌面歌词显隐改为跟随前后台：`appInForeground` 在 `onStart`/`onStop` 维护，`applyDesktopLyricSetting` 仅在「非前台」或「当前页为 `PAGE_DESKTOP_LYRIC`」时显示，`showPage` 切页时同步显隐——在音乐模块其它页面一律隐藏，退到桌面/其他应用才浮出，进入桌面歌词设置页作为预览显示 |
| 12-21 | 播放页上下滑切歌动画：环境背景拆成卡片/底层两层，卡片滑开时露出相邻曲目背景色。`music_now_playing_page.xml` 内容 LinearLayout 加 `playerCard` id；`SwipeCardLayout` 新增 `OnSwipeStartListener`（方向确定时回调上滑=-1/下滑=1）；`AudioPlayerActivity` 绑定 `playerCard`，`applyAmbientBackground()` 给卡片与容器各放一份当前环境色，`applyNeighborAmbient(direction)` 按队列相邻项标题算占位色刷到容器底层；`MusicCoverView` 新增静态 `placeholderColorFor(String)`。切歌完成两层复位成新曲当前色，避免新卡滑入串色 |
| 12-21 | 搜索结果按来源分组改横排 tab：`music_search_page.xml` 在顶栏与结果区之间加固定 `searchResultTabScroll`/`searchResultTabs`（默认 gone）；`renderSearchInto()` 加 `tabHost` 重载，全局搜索把「本地 + 各平台」拆成 `SearchGroup`，tab 文案「来源 · 首数」（新增 `music_search_group_tab`），点 tab 只渲染该组并 `smoothScrollTo` 居中；新搜索/切作用域时 `clearSearchGroups()` 清旧标签，范围搜索仍单列表，首页旧列表面板仍用可折叠分组。`item_music_song_row.xml` 在收藏心右侧加 `btnTrackAddQueue`（`ic_audio_playlist`），点击把曲目追加到当前 `queue` 并提示（`music_panel_added`），不打断正在播放的曲目（新增 `music_add_to_queue` 文案） |
| 12-24 | 图标/播放按钮/玻璃化视觉统一 + 自定义歌单封面 + 播放页标签行修复：① 音乐功能图标统一 24vp / 1.8dp / round-cap 线性风格并按层级用 `ui_text_primary/secondary/tertiary` 与 `?attr/uiAccent` 着色，播放/暂停/下一首改音乐专属 `ic_music_play_fill/pause/next`，跳 Mine 改人形 `ic_music_user`，`bg_music_play_round` 改 `uiAccentSoft` 柔和浅雾底、辅助圆钮统一 `bg_music_action_circle`，首页推荐/三连/宝藏小卡与乐库分组统一 `GlassSurface.card/listRow`。② 自建歌单支持自定义封面（相册上传裁剪 512×512 存 `FileUtils.getRootPath()/playlist_covers/`、选用歌单内歌曲封面、恢复默认），详情页大封面与我的页行同步，复用 `CustomPlaylist.cover`。③ 播放页封面 `music_player_cover` 300dp→220dp，作者/音质/来源/歌词/引擎行完整显示不遮挡；音质/来源弹窗与标签芯片改 `bg_music_glass_sheet`（不透明 `@color/ui_surface` 防透字）+ `bg_music_ch_label_chip` + 主题色勾选圈 `bg_check_circle_on/off` |
| 12-24 | 向上抽屉玻璃质感统一与圆角修复：全部 17 个 `music_*_sheet.xml` 面板统一为半透明玻璃（`music_sheet_glass_bg` 日 95%/夜 88% + 1dp `?attr/uiAccentIndicatorStroke` + 顶部高光 + 28dp 顶圆角，`bg_music_sheet`/`bg_music_glass_sheet` 定义一致）；新增全屏暗底（根 LinearLayout `#66000000`、scrim 透明）消除顶部两圆角缺口透出未压暗播放页内容的「奇怪填充色」，播放页歌单面板 `music_playlist_panel.xml` 同理以 `playlistPanelRoot` 随 `showPanel`/`hidePanel` 切换暗底；勾选圈统一 `bg_check_circle_on/off` 主题色；`bg_music_ch_label_chip` 加顶部高光；播放页 `btnDetail` 三点图标 `ic_music_more_vertical_new`/`ic_music_more_vert` 圆点放大拉开与相邻图标等高 |
| 12-24 | 音乐板块备份与同步：新增 `MusicBackupUtil` 按白名单导出/导入音乐全部 SharedPreferences（音乐源、听歌数据、自建/收藏歌单、喜欢、最近、歌词/音效/播放等 25 个 SP）为 JSON，覆盖式恢复 + 语义统计 + 格式校验；设置页新增「备份与同步」分组（备份音乐数据 / 从备份恢复），走 `ACTION_CREATE_DOCUMENT`/`ACTION_OPEN_DOCUMENT` 与二次确认，恢复后 `loadSources()` 重载音源 |
| 12-25 | 歌单二维码分享与相册导入：新增 `music/qr/`（`MusicQrCodec` Base45+zlib+varint+CRC32 上限 500 首分片协议、`MusicQrMultiDecoder` 定位角三元组仿射采样多码识别绕开 ZXing 3.3.0 Detector 高版本漏解、`MusicQrPoster` 整数像素模块海报自校验绘制、`MusicQrTrackHydrator` wy/tx 后台元数据补全）与同包 `MusicQrTransferController`；「我的 → 导入歌单」改向上抽屉（相册二维码导入 + 平台链接解析「即将支持」占位），自建歌单/平台歌单/喜欢三处「分享」接海报预览抽屉（保存相册 `Pictures/MBox` 或 FileProvider 发送）；6 个 JUnit 用例通过 |
| 12-26 | 方案 4 隐形艺术海报原型：新增 `MusicStealthSpec`/`MusicStealthCarrier`/`MusicStealthPoster`/`MusicStealthDecoder`（EC H + 固定 137 网格居中子矩阵 + 亮度/色度正交正弦载波 + 4 黑胶锚点单应定位，解码亮度优先三级策略抗 JPEG 4:2:0 色度衰减）；`MusicQrCodec` 新增自定义分片目标长度与 EC H 维度上限重载；`MusicQrTransferController` 分享改为生成带真实封面与前 3 首曲目信息的隐形海报（**原型暂只导出第 1 片**，摘要如实提示），导入先隐形后白底多码双模兼容、`DECODE_MAX_SIDE` 提至 3200；修复 ZXing `Decoder.decode` 原地 unmask 污染矩阵与载波像素漏写 alpha 两处坑；10 个单测全过，模拟器相册 PNG/JPEG 多档压缩/缩放下实测零误码，单分片海报 CRC32 与 60 首 ID 全对；同日按用户反馈改版为「去卡片化全幅底图 + 先画底图再叠载波」（标题水印/同心环/声波折线/丝带/颗粒画入载波区底图），重新实测 8 张图仍全部零误码；再按用户要求改为暖色系三套调色板 + 前 10 首曲目列表画入载波区底图 + 内容种子受控随机构图，重新实测 8 张图仍全部零误码；修复小歌单低版本二维码解码维度下限（61→21）导入失败问题；曲目文字改居中并放大（46px），载波嵌入加偏置预补偿 + `A_L=11` 抗文字干扰，大小歌单 PNG/1080 JPEG70 全通过；已开放多海报批量导出与酷狗元数据补全；解除 500 首上限（按 64 片/容量上限优雅截断）；新增「屏幕对传」独立玩法（方案 3 时间频闪互补帧 + 摄像头实时解码 + 锚点检测/极性重试，模拟器合成相机画面全量验证通过） |

## 十一、构建验证

```bash
export JAVA_HOME="/c/Users/hp/.jdks/jbr-17.0.14"
./gradlew :app:assembleJavaDebug
```

必须使用 JDK 17（JDK 25 会导致 D8/R8 崩溃）。每次改动后编译通过即可，
不要求为音乐模块补单元测试；布局改动另用 XML 解析确认 `ScrollView` 只有一个直接子元素。
| 12-24 | 四项细节修复：① 首页搜索 `etMusicSearch` 设 `clickable/focusable/focusableInTouchMode=false`、`btnClearSearch` 设 `clickable/focusable=false`、`musicSearchBox` 显式 `clickable/focusable=true`，点搜索图标或框即进 `PAGE_SEARCH`；`showKeyboard` 改 `requestFocus()` + `showSoftInput(input,0)` 替代 `SHOW_IMPLICIT`，`openSearchPage` 先收起旧键盘并在切页后 120ms 兜底再弹一次输入法；② `AudioPlayerActivity.toast()` 从系统 `Toast.makeText` 改 `GlassTip.show(this, message)` 并加主线程判断，覆盖全部约 115 处调用；③ 设置页缓存管理/备份与同步/音源三个分组标题 `layout_marginTop` 20dp→12dp；④ 列表面板 `ScrollView` 加 `listScroll` id 与 `saveEnabled=false`，`showListPanel()`/`hideListPanel()` 均 `scrollTo(0,0)`，修复「潮趣日推」→「新歌大赏」继承滚动位置 |
| 12-24 | 修复「潮趣日推→新歌大赏」滚动位置复用：上次误改 `musicListPanel` 的 `listScroll`，真正入口是首页推荐卡 `buildRecommendCard`→`openCuratedCollection`→`PAGE_COLLECTION_DETAIL`（`music_collection_detail_page.xml` 内无 id 的 ScrollView 包 `colTrackList`），单 Activity 多页面常驻使 `mScrollY` 跨入口继承。给该 ScrollView 加 `colScroll` id + `saveEnabled=false`，`showPage` 切进 `PAGE_COLLECTION_DETAIL` 且 `changed` 时 `colScroll.scrollTo(0,0)`。另修结构残留开销：`MusicCoverView` 原在 `onAttachedToWindow` 无条件注册窗口级 `OnScrollChangedListener`，GONE 页不 detach 导致首页每次滚动广播回调所有隐藏页封面（O(N) 限频与 postDelayed 调度）；改为 `attachScrollListener`/`detachScrollListener` 在 `syncVisibilityLoad` 按可见性动态注册/反注册，隐藏页不再参与滚动广播 |
| 12-25 | 「我的」页喜欢/最近/本地封面改斜堆叠：原单张 `MusicCoverView` 为 `match_parent` 宽 × 52dp 高扁条且 `buildMinePage` 只 `setLabel` 未设真实封面，默认插画被拉伸变形；改为每个入口 3 张 52dp 正方形 `MusicCoverView`（Front/Mid/Back，旋转 0/±12°、translationX 0/±14dp、translationY -2/+3dp，容器 `mine_stat_stack_h=72dp`、`clipChildren=false`），`bindMineStatStack` 取对应列表前 3 首有封面歌曲铺满、不足用不同 label 默认插画补齐；播放三角换圆润圆角三角 `ic_mine_play_round.xml` + 稍灰 token `mine_stat_play`（日 #7A000000 / 夜 #99FFFFFF，比 `ui_text_secondary` 淡），不再用 `tint` |
| 12-25 | 乐库平台榜单改两级独立新界面：原 `showBoardList`/`openBoard` 复用首页内嵌 `showListPanel`（左对齐标题），新增 `PAGE_PLATFORM_BOARDS`（`music_platform_boards_page.xml`，居中平台名 + 左返回 + 榜单列表）与 `PAGE_BOARD_TRACKS`（`music_board_tracks_page.xml`，居中榜单名 + 左返回 + 带编号歌曲列表），均整屏隐藏底栏并纳入 `showPage` 路由与返回回调（榜单页→平台榜单页→乐库，平台榜单页返回 `showTab(true)` 回乐库）；新增 `item_music_ranked_track.xml`（左编号 `tvRankIndex` + 封面 + 歌名/歌手 + 收藏 + 更多）与 `inflateRankedTrackRow()`/`renderRankedTrackList()`（编号 1..N，最多 50 首，点行 `playCollection`，更多走 `showTrackActionSheet(..., PAGE_BOARD_TRACKS, "")`）；两页 ScrollView `saveEnabled=false` + 进入时 `scrollTo(0,0)` |
| 12-25 | 榜单歌曲页收紧左侧间距 + 标题旁数量 + 右上角「播放全部」：`music_board_tracks_page.xml` 顶栏改三段式（左 `btnBoardTracksBack` / 中 `tvBoardTracksTitle` + 括号数量 `tvBoardTracksCount` / 右 `btnBoardTracksPlayAll` 玻璃胶囊，`GlassSurface.chip(this, true)` + `ic_music_play_fill` + `@string/music_play_all_short`），容器左 padding 12→6dp；`item_music_ranked_track.xml` 行 `paddingStart/Left` 6→3dp、`tvRankIndex` 宽 32→22dp；`AudioPlayerActivity` 新增字段 `boardTracksSongs`，`openBoard()` 进入清空、回调成功后 `addAll(songs)` 并设 `tvBoardTracksCount` 为「（N 首）」（`music_playlist_track_count`），`btnBoardTracksPlayAll` 点击 `playCollection(boardTracksSongs, 0)`；实测点击「播放全部」正常跳转播放页并起播 |
| 12-25 | 播放页新增歌曲评论：借鉴 lx-music-mobile `musicSdk/{kg,kw,tx,wy,mg}/comment.js` 新增 `music/api/MusicComment.java` + `music/api/MusicCommentApi.java`（酷狗参数排序 MD5 签名 newest/topliked；酷我 com.s get_comment/get_rec_comment；QQ 最新 fcg_global_comment_h5（songmid 先查 get_song_detail_yqq 缓存数字 songId）+ 最热 musicu GetHotCommentList；网易云 weapi 两次 AES-CBC + RSA/ECB/NoPadding 加密，最新 cursor 翻页；咪咕 MIGUM3.0 comment/stack 最新 commentId 游标 + 最热 hotCommentStart），统一返回 CommentPage{comments,total,page,limit,maxPage,hot} 并做防御式解析、表情/HTML 实体还原、相对时间格式化，后台线程池执行 + 主线程回调；播放页 `music_now_playing_page.xml` 在 `btnQueue` 左侧新增 `btnComment`（`ic_music_comment_line.xml` 24 视口 1.8dp 线性气泡图标），`AudioPlayerActivity` 新增 `showCommentSheet()/reloadCommentSheet()/switchCommentTab()/updateCommentTabs()/loadCommentPage()/addCommentItem()` 等，抽屉 `music_comment_sheet.xml`（根暗底 + 透明 scrim + weight 1:2 半透明玻璃面板 `bg_music_sheet`，标题/歌手·平台·评论数 + 最热/最新 GlassSurface.chip tab + ScrollView 评论列表），评论项 `item_music_comment.xml`（圆形头像 Glide circleCrop、昵称/点赞、正文、楼中楼回复摘要前 2 条 + 共 N 条回复、相对时间·IP 地点），默认最热、空/失败自动回退最新、滚动距底 120dp 自动加载下一页、切歌自动重载、空态/失败点击重试；strings 新增 music_comment* 13 条。JDK17 `:app:assembleJavaDebug` BUILD SUCCESSFUL + adb install Success；模拟器实测网易云「两难 - 加木」最热（1570 条）与最新（181276 条）均加载成功、表情替换/回复展示/滚动分页正常；其余四平台与边界交互留给用户自测 |
| 12-25 | 播放页评论/播放列表/更多图标统一：`ic_music_playlist_new.xml` 由 1024 视口实心填充重绘为 24 视口 1.8dp 线性圆头（三条递减横线 + 线性音符杆/旗/空心符头，宽约 16dp 高约 12.6dp）；`ic_music_more_vertical_new.xml` 三点半径 2.1→1.7、中心 y=6/12/18（总高 15.4dp）；与 `ic_music_favorite_page` 心形（16.8×15.9dp）、`ic_music_comment_line` 气泡（18×15.2dp）视觉重量一致；三按钮仍为 40dp + 10dp padding 不变 |
| 12-25 | 首页右上角刷新键改为日间/夜间切换：`music_home_page.xml` 将 `btnMusicRefresh`（FrameLayout+`ic_music_refresh`）替换为 `btnMusicTheme`（ImageView 40dp+9dp padding，默认 `ic_theme_night`/`ic_theme_day` 复用，tint `ui_text_secondary`，contentDescription `theme_toggle`）；`AudioPlayerActivity` 新增字段 `btnMusicTheme` + `toggleHomeTheme()`（按 `ThemeUtil.isNight(this)` 取反，`HawkConfig.UI_MODE_DAY/NIGHT` 二选一，`btn.post` 延后一拍调 `ThemeUtil.setMode` 避免点击分发中重建 Activity）+ `updateHomeThemeButton()`（日间显示月亮、夜间显示太阳）；`auxCircleIds` 同步改 `btnMusicTheme`；「偶遇心动单曲」分区标题右侧刷新钮与 `shuffleSingles()` 保留不变；`music_refreshed` 仍被该分区刷新使用 |
| 12-25 | 修复日间/夜间切换触发音源禁用：`item_source_row.xml` 的 `swSourceEnabled` 多行复用同一 id，主题切换重建 Activity 时 View 状态按 id 恢复（末行 false 覆盖）触发监听器把 `enabled=false` 写回 `LxSourceStore`；给 `swSourceEnabled` 加 `android:saveEnabled="false"`，`AudioPlayerActivity.renderSourceRows()` 中 `enabledSwitch.setSaveEnabled(false)` 双保险；实测启用音源后切日/夜，enabled 保持 true 且解析成功 |
| 12-25 | 切换日间/夜间不刷新主页：新增 `MusicRetainedViewModel`（ComponentActivity 的 `onRetainNonConfigurationInstance` 已 final，改用 ViewModel 跨重建保留）与 `AudioPlayerActivity.RetainedState`（homeFeed/recommendGroups/singleGroups/discoveredPlaylists/libraryGroups/homeLoaded/homeLoadToken/libraryTab/homePlaylistShownCount/滚动位置/lxEngine）；`onPause` 写、`init` 恢复、`onStart` 清空；`onDestroy` 在 `isChangingConfigurations()` 时仅 `lxEngine.detachListener()` 不销毁；`LxSourceEngine` 新增 `detachListener/reattach/isDestroyed`；`loadSources()` 优先 `reattach` 复用引擎不重载脚本；`MusicHomeController.buildRecommendCards()/buildSingleCards()` 已有非空分组时直接按原分组渲染，`shuffleSingles()` 先清空 `singleGroups`，`buildPlaylistSection()` 保留已展开数量 |
| 12-25 | 日间/夜间切换流畅度优化：① `init()` 仅同步做首页/播放器/音质偏好/上次播放恢复与音源复用，非首页页面初始化（`initSettings`/`initDesktopLyricPage`/`initStatsPage`/`initMine`/`initCollectionPages`/`initSearchPage`/歌单详情三页/`restoreSleepTimer`/`initQualityPage`/`initEffectPage`）收进 `postDeferredPageInit()` 首帧后执行；② 复用引擎重建时 `engineReusedOnRestore=true` 且首页数据完整则 `onReady` 跳过 `refreshPlatformSections()`，避免横向歌单与乐库 inflate 两遍（复用分支 `renderSourceRows(reused.getSources())` 减少空态闪动）；③ `buildPlaylistSection()` 在重建恢复（`restoredShown>0`）时按 `restoredPlaylistScrollX + 1.5 屏` 计算首帧卡片数（最少 8 张），其余 `appendRemainingPlaylistCards()` 每 20ms 一批 `HOME_PL_APPEND_BATCH` 分帧补齐到原展开数量，完成后恢复 `maybeAppendHomePlaylistCards()`；④ `toggleHomeTheme()` 先 `rotationBy(45)` 80ms 即时反馈再 `postDelayed` 70ms `ThemeUtil.setMode`，新实例根布局 alpha 0.65→1 180ms 淡入；⑤ `onDestroy` 在 `isChangingConfigurations()` 时跳过 `flushPlayRecord()` 与通知 dismiss（通知不闪、不写结算盘）；⑥ `restoreRetainedState` 中若 `discoveredPlaylists` 为空则 `homeLoaded=false` 重新请求（避免孤儿回调丢失） |
| 12-25 | 修复主题切换播放中断：旧实现 onDestroy 无条件 `player.release()`、新实例 `restoreLastPlay()` 重新 `playAt/prepare` 导致断流；改为旧实例 `isChangingConfigurations()` 时只 `removeListener`/`removeAnalyticsListener`（监听器提为字段 `playerListener`/`playerAnalyticsListener`），把 `ExoPlayer` 本体放进 `MusicRetainedViewModel.player` 移交，不调用 `audioCompat.onPlayerReleased()`、不重新 attach session；新实例 `initPlayer()` 复用并挂回监听，`restoreRetainedPlaybackUi()` 用 `RetainedState.queue/currentIndex/playMode` 恢复队列与 UI（调 `bindTrack` 后立即清 `progressPendingReset` 恢复真实进度），跳过 `restoreLastPlay()`；`MusicRetainedViewModel.onCleared()` 兜底释放未被接手的播放器 |
| 12-25 | 修复音乐备份恢复后听歌画像未同步：根因 `PlayHistory.sCache` 静态缓存未失效（且后台 `append` 任务在锁外写盘可能把旧列表覆盖回恢复的 SP），画像页/我的页也未重绘；修复 `PlayHistory` 新增 `reload`/`flush`、`append` 在 `LOCK` 内落盘并拷贝列表，`MusicBackupUtil` 导出附带 `scriptFiles` 脚本正文、恢复后 `PlayHistory.reload` + `SoundPresetStore.invalidateCaches`，`MusicEffectController` 导入后立即重算画像页、重建「我的」页与预设卡片 |
| 12-25 | 修复音乐同步后音源未重新下载获取：① `restore` 原先 `bucket==null` 或 `keys==null` 直接 `continue`（不 `apply` `clear`），备份里为空的 SP 本机旧值残留；改为白名单每个 SP 无条件 `clear()` 后写回再 `apply()`；② 恢复后先 `loadSources()` 用已还原/本地文件立即起引擎，再 `AudioPlayerActivity.redownloadRemoteSources()` 用 `httpClient` 并发重下所有远程脚本正文（`writeScriptText` 拦截非 LX 正文防止错误页覆盖），计数归零且代次未过期时再次 `loadSources()` 并 toast 成功数，失败脚本沿用本地副本 |
| 12-25 | 歌单/备份四处弹窗与抽屉统一：① 重命名歌单弃用原生 `AlertDialog`，新增 `RenamePlaylistDialog`（继承 `BaseDialog`、`CustomDialogStyleDim`、布局 `dialog_rename_playlist.xml`：`bg_music_dialog` 320dp 玻璃卡 + `bg_music_search` 输入框 + `bg_chip` 取消/确定，IME insets 处理同 `SourceUrlDialog`）；② 喜欢页三点菜单 `music_favorite_menu_sheet` 删除「取消」按钮（`btnFavMenuClose` 移除），面板改 `wrap_content`；③ 设置歌单封面抽屉 `music_playlist_cover_sheet` 面板 `wrap_content`、GridView 高度按实测行数计算（最多 3 行滚动）以收窄底部空白，「恢复默认封面」改为居中纯文本（`?attr/selectableItemBackgroundBorderless` + `?attr/uiAccent`），删除「取消」按钮，点遮罩关闭；④ 备份恢复确认弹窗改用新增 `MusicConfirmDialog`（`dialog_music_confirm.xml`，同套 S1d 玻璃卡，保留「取消」与「开始恢复」）替代系统 AlertDialog |
| 12-27 | 修复三平台歌曲封面获取：① 酷狗 `resolveCoverUrl` 的 `KG_SIZE_DIR` 正则 `/(120|150|200|240|300|400)(?=/)` 匹配「/尺寸」（前瞻不消耗尾斜杠）却用 `replaceAll(spec)` 丢了前导 `/`，把 `.../stdmusic/240/...` 变成 `.../stdmusic300/...` 致 404，改 `replaceAll("/" + spec)`；② 酷我搜索/榜单 `web_albumpic_short` 返回相对路径（如 `120/s4s15/47/939624580.jpg`），`parseKw` 未补域名前缀被 Glide 当本地文件报 ENOENT，补 `http://img1.kuwo.cn/star/albumcover/` 前缀（已是 http 的不动），并新增 `KW_ALBUM_SIZE` 在 `resolveCoverUrl` 将 `/albumcover/120/` 升到 300/400/500（实测各尺寸 200）；③ 网易云搜索 `/api/search/get` 的 `album` 已不含 `picUrl`（仅 `picId`），改用 `/api/cloudsearch/pc`（`al.picUrl`，`parseWy` 已兼容 `al`/`ar`） | 
| 12-27 | 播放页单曲分享海报 + 评论页平台切换：① 播放页点赞旁新增 `btnSongShare`（`ic_music_share`），新增 `music/qr/MusicSongSharePoster` 绘制封面主色渐变 + 圆角封面 + 歌名/歌手/专辑/平台徽章 + 整数模块直绘 QR，二维码内容为平台歌曲/歌词页链接（`songPageUrl`：wy `#/song?id=`、tx `y.qq.com/n/ryqq/songDetail/<songmid>`、kg `#hash=`、kw `/play_detail/`、mg `/v3/music/song/`；本地歌曲提示不支持），`MusicQrTransferController.shareCurrentSong()` 复用现有海报预览/保存相册/发送流程与 `cleanupOldShareFiles`（纳入 `mbox_song_`）；② 评论页 `music_comment_sheet` 左侧新增平台下拉框 `btnCommentPlatform`（复用 `bg_dropdown_menu`/`bg_dropdown_item`/`MineDropdownPopup`），右侧「最热 / 最新」改纯文本主题色加粗 + `|` 分隔，`MusicCommentController` 新增 `selectCommentPlatform` 按歌名跨平台 `PlatformApi.search` + `pickSameSong` 匹配 songId 后拉对应平台评论（`commentPlatform`/`commentSongId`/`commentMatchToken` 防串），`PlatformApi.pickSameSong` 提为 public | 
| 12-27 | 播放页左上角改为左侧滑出歌单抽屉：新增 `music_playlist_drawer.xml` + `bg_music_left_drawer.xml`（右侧 28dp 圆角玻璃）+ `drawer_in/out.xml` + `LeftDrawerDialogAnim` 样式，`btnPlaylist` 点击由 `showPage(PAGE_MINE)` 改调 `MusicCollectionController.showPlaylistDrawer()`；Dialog `Gravity.START` 全屏、面板宽 82% 屏宽、右侧遮罩可点关闭，分组列出自建歌单（`loadCustomPlaylists`，点击 `playCollection(playlistTracks(id),0)`）与收藏歌单（`loadStoredPlaylists(PREF_COLLECT_PLAYLISTS)`，点击 `PlatformApi.playlistSongs` 拉曲后播放），复用 `item_music_playlist_row` 行 + `buildDrawerRow` |
| 12-27 | 左侧歌单抽屉圆角「补色」修复 + 音乐抽屉通透化：① `music_playlist_drawer.xml` 原为横向并排（panel 82% + 右侧 18% `#66000000` scrim），圆角弧外侧三角区落在 panel 矩形内却不在 scrim 内，透出未压暗的播放页亮色形成「补角」色差；改 `FrameLayout` 根铺 `#66000000` 全屏暗底，全屏透明 `playlistDrawerScrim`（点击 dismiss）居中，`playlistDrawerPanel`（`layout_gravity="start"`）在上，圆角弧外侧与右侧统一压暗；② `music_sheet_glass_bg` 日 #F2F6F9FB→#B8F6F9FB(72%)、夜 #E31D202A→#B31D202A(70%)，新增 `music_sheet_highlight`，三个抽屉 drawable 高光由全幅 `glass_card_highlight` 改为边缘 72dp 细柔高光，播放页氛围色透出、抽屉与背景交融 |
| 12-27 | 修复乐库顶部「还没检测到可用音源」误判：`buildLibraryPage()` 里红字按 `hasPlayableSource()` 只算一次，而 `initHome()` 早于 `loadSources()` 必在无源阶段画上提示；主题切换复用引擎时 `onReady` 因 `engineReusedOnRestore && homeLoaded && !libraryGroups.isEmpty()` 跳过 `refreshPlatformSections()` 不重建乐库，红字残留。改新增 `MusicHomeController.updateLibrarySourceHint()`（`LIBRARY_SOURCE_HINT_TAG` 幂等增删、`addView(hint,0)` 置顶），`buildLibraryPage()` 改调它，`onReady`（无论是否跳过整页重建）与 `onError` 均补调独立刷新 |
| 12-27 | 单曲分享海报二维码背景交融化：`MusicSongSharePoster` 底部实心白卡 `0xFFF7F8FA` 改封面主色系半透明磨砂玻璃卡（`tint(accent,0.34f)&0x99FFFFFF`→`tint(deep,0.22f)&0x99FFFFFF` + `0x40FFFFFF` 描边），二维码白托底改浅色半透玻璃（`tint(accent,0.85f)&0xEBFFFFFF`→`0.78f` + `0x66FFFFFF` 描边），`buildQrBitmap(String,int moduleColor)` 像素默认全透明、模块用 `shade(deep,0.30f)` 深色系（静区透出下层玻璃、保证对比度可扫），扫码提示文字随之改白 `0xF2FFFFFF` | 
| 12-27 | 隐形海报改封面背景 + 平台官方歌单引用分享：① 需求三选（推荐项）落地，分享方式面板新增「更换封面/恢复默认」相册自选背景，所有歌单海报统一改由 MusicCoverPoster 以封面为全幅背景、上下填充数量/描述/来源（原暖色极光曲目列表版 MusicStealthPoster 保留兼容）；② MusicQrCodec 信封 flags 增 FLAG_PLAYLIST_REF=0x02，新增 PlaylistRef/encodePlaylistRef/decodeEnvelopePlaylistRef 与 ShardAssembler.isPlaylistRef/decodePlaylistRef，平台官方歌单只编一条 platform+id+元信息+原始链接引用（通常 1 片），接收端 processDecodedFrames 按 flags 分流、handlePlaylistRef 直接 openPlatformCollection+收藏拉起整张歌单；③ ShareSpec 统一三处分享入口上下文，MusicSongSharePoster.playlistPageUrl 生成五平台歌单页链接，REQUEST_COVER_PICK=0x68；④ 单测 9/9、模拟器 ART 4 类封面×3 压缩档零误码，已安装 |
