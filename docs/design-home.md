# 首页 · 实现说明

> 用户使用方法见根目录 `README.md` 的「首页」一节，本文记录实现细节与代码位置。

## 页签（没有顶栏）

- **频道页签**（`mTabLayout`）常驻页面顶部，是切分类的主动作；第 0 页固定「热门推荐」。
  有细分筛选的分类在文字右侧带漏斗图标，点击贴着该页签展开筛选面板（`openCategoryFilter()`）。
  高度用 `minHeight + wrap_content`，字号跟随系统后也不会被裁掉。
- 顶栏（`topChrome` / `channelPill` / `tvMenu`）已整体删除：原来那个每秒刷新的日期
  `yyyy/MM/dd E HH:mm` 是 TV 版遗留，手机状态栏自带时间；片源选择也收进了胶囊串。

## 搜索入口（右下角玻璃钮）

旧的顶栏假搜索框已删除，搜索改成**只在首页出现**的玻璃搜索钮（`searchFab`）：

- 位置固定在首页右下角、正对底部导航的「我的」Tab 上方（`HomeCapsuleMenu.alignFab()`
  读取 `navMine` 与底部导航的实测坐标计算），不占用顶栏，也不出现在其他 Tab。
- 定位必须用 `FrameLayout.LayoutParams.leftMargin/topMargin`，不能用 `setX()/setY()`：
  后者改的是 `translationY`，切 Tab 时的显隐动画会把它动画回 0，按钮就会"跑"到屏幕上方。
- **短按**进入全屏搜索页（`SearchActivity`）。
- **长按**这枚搜索钮才唤出两级胶囊串（`HomeCapsuleMenu.Listener.onMenuLongPress()`）；
  `setOnLongClickListener` 返回 true 吃掉事件，松手时不会误触发短按进搜索页。
- 菜单展开时按钮切换成关闭态（`ic_player_close` + `bg_search_fab_active`），再点一次收起。

## 长按搜索钮 · 两级胶囊串

长按右下角的搜索钮会在**首页本身的浮层** `homeOverlay` 里从它上方弹出胶囊串
（`HomeCapsuleMenu`）；频道分类不在这里，它们常驻顶部页签。

- 浮层是 `activity_home.xml` 里的 `FrameLayout homeOverlay`（遮罩 `menuScrim` +
  可滚动胶囊栈 `capsuleScroll`/`capsuleStack` + 搜索钮 `searchFab`），不是 Dialog，
  也不是底部抽屉——胶囊串与搜索钮共用同一套坐标系，才能做到贴着搜索钮往上长。
- **一级**：说明文字（`home_capsule_caption`）→ 发现 / 首页标签 / 片源三个操作胶囊。
- **二级**：点「片源」后原地换成数据源列表（`home_source_caption`），
  第一枚是「返回上一级」，其后每个站点一枚胶囊；当前站点用
  `bg_glass_capsule_active` + `ui_on_accent` 高亮，点选即切源并收起。
  空状态的「换个数据源」会直接展开到第二级。
- 错峰动画：`STAGGER_MS=45`、`OPEN_DURATION=340`、`CLOSE_DURATION=150`、`RISE_DP=26`，
  逐枚从下往上浮起；收起时快速淡出。
- 长按手势直接挂在搜索钮上（系统长按超时 + 触感反馈），不再在
  `dispatchTouchEvent` 里旁路计时；海报卡片自己的长按行为不受影响。
- 切换底部 Tab、`onPause`、返回键、打开其他弹层时自动收起（`dismissHomeDialogs()`）。
- 旧的 `HomeMenuSheetDialog`、`dialog_home_menu.xml`、`SourceSwitchPopup`、
  `popup_source_menu.xml`、`item_source_menu_row.xml` 已删除。

## 内容

- **热门推荐**（`HotRecommendFragment`）：网格展示首页接口返回的推荐列表（`AbsSortXml.videoList`）；
  当「界面偏好 → 首页推荐」选成「历史记录」时改读本地播放记录（最多 30 条，带「上次看到 x 集」）。
  列表按批追加：首批 12 条，滑到底再补 12 条，不会一进首页就把几十张海报一次性丢给 Glide。
- **空推荐兜底**：不少数据源的 `homeContent` 根本不返回推荐列表，此时自动退回本地观看历史，
  避免默认落地页是一片「暂无推荐内容」；历史也为空时才显示提示文案 + 一个「换个数据源」按钮
  （`HomeActivity.onHomeEmptyAction()`：可切站点多于 1 个就把胶囊串展开到片源二级，否则直接进数据源地址页）。
- **间距**：与分类页共用 `GridSpacingItemDecoration(8dp)`，落地页不再是 0dp 紧贴。
- **标题两行**：`item_grid` 的 `tvName` 允许 2 行，中文长片名不再被截成一个省略号。

## 加载态

加载态是骨架屏不是转圈（`HomeSkeletonCallback` + `loadsir_home_skeleton`）：
LoadSir 挂在内容区而不是顶栏，骨架按真实网格尺寸先占位（三列海报位），
数据回来后原地替换，不会整块跳一下。

## 首页标签

「我的 → 界面偏好 → 首页标签」（`HomeTabSettingActivity`）：

- 勾选决定某个分类是否出现在首页，**长按拖动**调整顺序，底部有「全选 / 全不选 / 恢复默认」。
- 配置存 `HawkConfig.HOME_TABS`（每行 `可见(1/0)\t分类id`，行序即页序），换数据源后新增的分类会自动追加到末尾并默认显示。
- 保存返回后首页在 `onResume` 里检测到配置变化，重建页面与顶部页签，无需重启。

## 交互

- **左右滑动**切换页面时顶部页签同步跟随（`TabLayout.OnTabSelectedListener` ↔ `ViewPager`）；
  代码里切频道走 `selectChannel()` → `tab.select()`，再点当前页签回到该页顶部。

## 搜索页（`SearchActivity`）

全屏搜索页按「先发现、再搜索」组织：

- 顶部玻璃输入框（`bg_search_input_glass` + `ic_search` + `etSearch` + 清空钮 + 「取消」），
  进入页面不自动弹键盘；工具行保留「指定搜索源」（`tvSearchCheckboxBtn`）与「搜索」按钮。
- 未输入关键词时展示发现区（`discoverScroll`）：**搜索历史**（可清空、单条删除）、
  **热门搜索**（`HotSearchAdapter`，纵向列表，前三名带「热」标签 `bg_hot_tag`）与提示文案。
- 输入后实时出结果：聚合搜索走 `SearchAdapter`（横排卡片 `item_search_lite`：
  海报 + 剧名两行 + 站点胶囊 + 备注），结果标题行显示条数。
- 无结果时展示空状态（`searchEmpty`）：标题 + 一句建议 + 「换个关键词 / 返回发现」按钮。
- 聚合 / 普通搜索模式仍由 `HawkConfig.FAST_SEARCH_MODE` 决定。

## 短剧页（`ShortDramaFragment`）

- 顶部固定「短剧库」大标题（`short_drama_library_title`）+ 副标题（`tvLibrarySub`：
  识别进度 / `%d 部好剧 · 来自 %s` / 正在加载）+ 「管理」入口（`bg_glass_chip`）。
- 下方是一整个双列 `RecyclerView`：**头部**（`header_short_drama.xml`，随内容滚走）依次是
  源胶囊 `chipList`（`ShortDramaChipAdapter`，文案规则同旧版）→「热门推荐」横滑 TOP3
  （`ShortDramaHotAdapter` + `item_short_drama_hot.xml`，取首屏前 3 部，翻页不变）→
  「全部短剧」分节标题 + 条数；**主体**是双列竖版海报网格（`ShortDramaAdapter` +
  `item_short_drama_card.xml`）。
- 头部通过 `BaseQuickAdapter.addHeaderView()` 挂进网格；`GridSpacingItemDecoration(space, skipCount)`
  跳过 header，避免通栏头部被左右缩进。
- 保留原有逻辑：渐进式识别短剧源、源切换、分页加载（LoadMoreView）、空状态与「去添加 / 重新识别 / 换个源」。
