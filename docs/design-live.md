# 直播页 · 实现说明

> 用户使用方法见根目录 `USER_GUIDE.md` 的「直播」一节，本文记录实现细节与代码位置。

## 页面结构

竖屏骨架与详情页一致：**上：16:9 播放器，下：常驻频道面板**；横屏全屏时面板藏掉、播放器撑满。

### 播放器控制层（`player_live_control_view.xml` + `LiveController`）

与点播 `player_vod_control_view.xml` 同一套视觉语言，去掉直播不需要的进度条 / 倍速 / 选集 / 弹幕：

- **顶部渐变栏**：`ic_player_x` 细线返回 + 频道名 / 当前节目 + 可选系统时间与网速（`LIVE_SHOW_TIME` / `LIVE_SHOW_NET_SPEED`）+ 右上角 `icon_setting` 设置图标钮（与左上角 X 对称）；
- **底部渐变控制条**：播放暂停 + 画面比例 + 节目单 + 全屏 / 退出全屏；画面比例由 `ApiConfig.initLiveSettings()` 原「画面比例」组迁入，走 `LiveController.showScalePicker()` 竖排玻璃菜单（与点播同款、不用 PopupWindow 以免冲掉沉浸），选中回调 `LivePlayerManager.changeLivePlayerScale()` 并持久化 `HawkConfig.LIVE_PLAY_SCALE`，设置抽屉不再有该分组（分组下标整体前移一位）。
- **中央无底托大播放三角**（暂停时由 `BaseController` 随 playState 显隐）、loading 与滑动调音量/亮度提示；
- 竖屏所有操作入口都在播放器控制条内，下方频道面板不再重复一排底部按钮；横屏全屏 4s 无操作自动收起控制层，单击画面唤出；
- 保留直播手势：单击显隐、双击播放/暂停、长按（回看态出时移条 / 普通态出设置抽屉）、左右滑换源；
- 全屏节目单抽屉（`liveFullscreenEpgOverlay`）与设置抽屉统一使用 `bg_live_setting_panel` 玻璃底 + 主题色描边，EPG 视图换宿主复用竖屏 adapter。

### 频道面板（常驻）

- 左侧**竖排分类列表**（央视 / 卫视 / 各省频道……，来自直播配置的分组，`mGroupGridView` 宽 96dp + 竖排 `LinearLayoutManager`，`LiveChannelGroupAdapter` 用 `GlassSurface.listRow`），选中态主题色浅底 + 主题色描边，和设置抽屉、EPG 日期列同一套语言；
- 切台时播放器中央短暂出现的频道 / 时间 / 节目信息条（`ll_epg`）**纯文字无深色底**，仅靠文字阴影保证在亮画面上可读。
- 下方是**单列玻璃频道行**（播放历史同款卡片材质，16dp 圆角）：
  - 上行是频道名，下行自动显示**正在直播的节目**（`20:00-21:00  新闻联播`）；
  - EPG 没到的行第二行自动隐藏，不影响选择；选中行的频道名 / 节目变品牌青色。
  - 点行切台；切回面板时当前频道自动滚到可见并高亮。

## 「正在直播」节目预取

分类数据刷新后，**单线程串行**排队请求该分类下每个频道的 EPG（不是一次并发几十个请求把源打爆）：

- 复用节目单同一套解析：JSON / XMLTV 双格式、多备用查询名（台标名 → 规范化频道名 → 原名）逐个重试，
  自定义源全部查不到时自动用兜底地址（`epg.51zmt.top` diyp 接口）再试；
- **XMLTV 地址优化**：一份 XMLTV 节目单覆盖全部频道，整个分类只拉一次，每个频道各自解析出自己的段落；
- 结果按「频道名｜日期」缓存一天，反复切分类不重复请求；
- **generation 代次失效**：切分类或退出直播页后，排队中的旧批次结果直接作废，不进 UI、不串台；
- EPG 地址默认 `epg.51zmt.top` 的 diyp 接口，支持自定义（`HawkConfig.EPG_URL` / 直播配置里的 `epg` 字段）。
