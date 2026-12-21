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
| 界面 | `ui/activity/AudioPlayerActivity.java`（约 7100 行） | 单 Activity 承载全部页面、播放器、歌词、歌单、统计 |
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

1. **单 Activity 多页面**。`AudioPlayerActivity` 内部用 `PAGE_*` 常量切页，
   页面布局用 `setVisibility` 显隐，播放器实例只有一份，切页不重建播放器。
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
| `PAGE_PLAYLIST_LIST` | 14 | 全部歌单 | `music_playlist_list_page.xml` |
| `PAGE_PLAY_SETTINGS` | 15 | 播放设置 | `music_play_settings_page.xml` |
| `PAGE_DESKTOP_LYRIC` | 16 | 桌面歌词 | `music_desktop_lyric_page.xml` |
| `PAGE_MUSIC_STATS` | 17 | 听歌画像 | `music_stats_page.xml` |
| `PAGE_QUALITY` | 18 | 音质选择 | `music_quality_settings_page.xml` |
| `PAGE_EFFECT` | 19 | 音效 | `music_effect_page.xml` |

返回键在 `onBackPressed()` 里按页面层级逐层退；全部歌单页的搜索框展开时先收搜索框再退出。

## 二、界面与功能设计

### 2.1 入口与模块内导航

- 视频首页底部导航共 5 项：**首页 / 短剧 / 音乐 / 直播 / 我的**。音乐入口是中间的音符图标，
  点击带一次 `OvershootInterpolator` 缩放反馈，然后打开 `AudioPlayerActivity`。
- 音乐模块内部多数页面底部是**胶囊栏**：左侧房子回首页、中间迷你播放器（圆形封面 + 标题/歌手，
  点击进播放页）、右侧齿轮进设置。播放页、歌词页、设置及其二级页（播放设置 / 桌面歌词 / 音质）、
  批量选择页会隐藏胶囊栏，避免整屏页误触。

### 2.2 音乐首页（`PAGE_HOME`）

顶部是「Music / 乐库」两个标签 + 搜索框 + 刷新键，下面是三行内容：

1. **五张推荐卡**：潮趣日推 / 新歌大赏 / 排行榜 / 百万收藏 / 私人推荐。每张卡随机抽 30 首，
   点卡片进「类喜欢」集合详情，点卡上的播放键整体播放 30 首。
   这一行用 `SnapHorizontalScrollView`：松手 140ms 后把 `scrollX` 吸附到最近一张卡的左边缘，
   卡片不会停在两张之间。
2. **偶遇心动单曲**：5 张横向小卡，每块 3 首；刷新键重新抽 5 组。
3. **宝藏歌单**：各平台歌单随机汇总，点卡片进歌单详情；右侧箭头进「全部歌单」页。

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
- **信息区**：歌名、歌手、音质 chip、音源 chip。
- **控制区**：收藏（空心/实心心形）、队列、更多（竖排三点）、进度条与时间、上一首/播放暂停/下一首。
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

- **自建歌单详情**：模板对齐「喜欢」页，ID 前缀 `plt*`；菜单抽屉支持从最近添加、排序、重命名、删除歌单。
- **类「喜欢」集合详情**（`PAGE_COLLECTION_DETAIL`）：大封面 + 副标题 + 标题 + 播放全部/搜索/批量
  （分享按钮为占位 toast），首页推荐卡与平台歌单共用。首页推荐卡没有平台歌单 id 时自动隐藏收藏按钮。
- **全部歌单页**：按平台分组两列网格，分组可折叠；每平台拉 3 页（实测共 500+ 歌单）。
  右上角放大镜展开为本页过滤搜索，按歌单名 / 歌手 / 平台名匹配，不重新请求网络。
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

**定时关闭**：底部抽屉右滑刻度 0/15/30/45/60/90/120 分钟 + 「播完整首歌再停止」+「关闭定时」。
状态存 `timer_end`（wall clock）与 `timer_finish_current`，500ms 轮询到点暂停；
设置行显示剩余分钟或「未开启」。

**缓存管理**：封面缓存（Glide `cacheDir/glide_cache`，兼容旧 `image_manager_disk_cache`）、
歌曲缓存（`music_cache` / `music_downloads`）、全部缓存，异步计算大小，清理全部前二次确认。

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

## 九、已知限制与待完成

- 「下载」「分享」「下载设置」「推荐黑名单」「导入歌单」目前是占位入口，点击只提示未完成。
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

## 十一、构建验证

```bash
export JAVA_HOME="/c/Users/hp/.jdks/jbr-17.0.14"
./gradlew :app:assembleJavaDebug
```

必须使用 JDK 17（JDK 25 会导致 D8/R8 崩溃）。每次改动后编译通过即可，
不要求为音乐模块补单元测试；布局改动另用 XML 解析确认 `ScrollView` 只有一个直接子元素。
