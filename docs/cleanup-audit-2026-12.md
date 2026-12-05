# 代码库复盘与冗余清理清单

- 日期：2026-12-05
- 范围：`app/src/main`（328 个 Java 文件、85,543 行）
- 方式：脚本全量扫描（死方法 / 死字段 / 注释代码 / 未引用资源 / 重复实现）+ 人工逐条核对
- 基线：改动前后 `:app:compileJava64DebugJavaWithJavac` 与 `:app:processJava64DebugResources` 均通过
- 总量：Java 58 个文件 `+27 / -797`；资源 40 个文件 `-918`（删除 39 个资源文件）

---

## 一、已执行（A 级：纯清理，行为不变）

### 1. 未使用 import

共移除 82 处，涉及 46 个文件。判定规则：该 import 的简单类名在文件其余部分（含注释）中完全不出现。

代表文件：`HomeActivity`(5)、`MineSettingActivity`(4)、`Epginfo`(3)、`LiveController`(3)、`DetailActivity`(3)、`LivePlayActivity`(3)、`LivePasswordDialog`(3)、`SelectDialog`(3)、`GridFragment`(3)。

### 2. 注释掉的死代码

共删除 205 行。判定规则：行首为 `//` 且内容符合代码语法，成块连续的一并删除；纯解释性注释一律保留。

| 文件                   | 行数 | 内容                                                                                |
| -------------------- | -- | --------------------------------------------------------------------------------- |
| `LivePlayActivity`   | 57 | 旧 EPG 日期列表构建、旧 `TvRecyclerView` 焦点监听、`tv_right_top_tipnetspeed` 相关、若干注释掉的 `LOG.i` |
| `DetailActivity`     | 35 | 已下线的 pullword 分词请求整块（30 行）、`tvSort` 旧字段与赋值、旧历史写入                                  |
| `FastSearchActivity` | 34 | 同上 pullword 分词请求整块                                                                |
| `SourceViewModel`    | 18 | 9 处注释掉的 `LOG.i` + 旧 URL 拆分循环                                                      |
| `SearchHelper`       | 18 | `getSourcesForSearch` 里整段被 `//` 掉的差集合并逻辑                                          |
| `PlayFragment`       | 10 | 旧 `setTip/errorWithRetry`、旧 WebView 缓存与 UA 设置                                     |
| 其余 12 个文件            | 33 | 零散的注释代码行                                                                          |

### 3. 死方法（无任何调用点，且非接口/框架回调）

| 文件                   | 方法                                                                                                                                            | 说明                                                        |
| -------------------- | --------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------- |
| `VodController`      | `showScaleDialog()`                                                                                                                           | 已被内联的「画面尺寸」配置行取代                                          |
| `VodController`      | `setUrlTitle(String)`                                                                                                                         | 与 `setPlayTitle` 重复，无调用                                   |
| `VodController`      | `getWebPlayUrlIfNeeded(String)`                                                                                                               | BOM 代理逻辑已废弃，无调用                                           |
| `VodController`      | `updateDanmuBtn()` / `updateDanmuSearchUiBtn()`                                                                                               | 抽屉弹幕按钮已移除后的空壳转发，5 处调用点已直接改调 `updatePlayLabelVisibility()` |
| `DanmakuApi`         | `findEpisodes(JSONObject)`                                                                                                                    | 被 `findEpisodeList` 取代                                    |
| `HomeActivity`       | `refreshHomeSort()`                                                                                                                           | 无调用                                                       |
| `SearchActivity`     | `loadRec(String)`                                                                                                                             | 旧「拼音联想」接口，无调用                                             |
| `XWalkUtils`         | `checkEmbedded(Activity)`                                                                                                                     | 反射探测 XWalk 内核，无调用                                         |
| `FastSearchActivity` | `setPosterFocusScale()` / `requestWordListFirstFocus()`                                                                                       | 焦点缩放与滚动逻辑已改由别处处理                                          |
| `BaseDialog`         | `hideSysBar()`                                                                                                                                | 空实现且零调用                                                   |
| `LivePlayActivity`   | `refreshChannelList(int)` / `focusCurrentGroupInMenu()` / `focusChannelFromSelectedGroup()` / `showResolutionSetting()` / `showChannelInfo()` | 频道面板改常驻、分辨率信息改由顶部控制条承载后的遗留                                |
| `DetailActivity`     | `startQuickSearch()`                                                                                                                          | 调用点早已注释，新的快速搜索流程已接管                                       |

连带删除：`isSameData()`、`mFocusCurrentChannelAndShowChannelList`、`mHideChannelInfoRun`（仅被上述死方法引用）。

### 4. 死字段 / 死常量

| 文件                   | 符号                                                                                                | 说明                      |
| -------------------- | ------------------------------------------------------------------------------------------------- | ----------------------- |
| `LivePlayActivity`   | `ll_right_top_loading`、`tv_right_top_channel_name`、`tv_right_top_tipnetspeed`、`tv_right_top_type` | 对应布局早已删除                |
| `LivePlayActivity`   | `myAdapter`、`RESOLUTION_INFO_HIDE_DELAY`、`mLastChannelGroupIndex`、`mLastChannelList`              | 只写不读 / 无引用              |
| `PlayFragment`       | `videoDuration = -1`、`VISIBLE_STATE`                                                              | 重构残留                    |
| `DetailActivity`     | `pauseRunnable`、`hadQuickStart`                                                                   | 无引用                     |
| `UserFragment`       | `ACTION_BACKUP`                                                                                   | 菜单项已改用 `ACTION_SECTION` |
| `LiveEpgAdapter`     | `focusSelection`                                                                                  | 无引用                     |
| `SwipeActionLayout`  | `MAX_OVER_PULL_DP`                                                                                | 无引用                     |
| `FastSearchActivity` | `POSTER_FOCUS_SCALE`、`POSTER_FOCUS_ANIM_DURATION`                                                 | 随死方法一并失效                |

### 5. 空壳兼容方法

- `UserFragment.newInstance(List<Movie.Video>)`：**保留**。初判为死代码，实际 `HomeActivity:502` 仍在调用，已在注释中写明「参数当前不被消费」。
- 其余「保留方法兼容外部调用」的空壳（`updateDanmuBtn` 等）已确认无外部调用，全部删除。

### 6. 未引用资源

删除 39 个文件（判定：全仓库 Java + XML 中无 `@drawable/`、`@layout/`、`R.*` 引用，且无 `getIdentifier` 动态查找）：

- drawable 33 个：`bg_bottom_nav`、`bg_channel_list`、`bg_channel_list_left`、`bg_channel_list_right`、`bg_detail_btn`、`bg_fast_site_word`、`bg_player_bottom`、`bg_player_btn`、`bg_player_pause`、`bg_player_speed_panel`、`bg_player_spinner`、`bg_progress_bar_out`、`button_detail_change_source`、`button_detail_collect`、`button_detail_play`、`button_detail_sort`、`button_dialog_vod`、`ic_player_prev`、`icon_history`、`icon_live`、`icon_push`、`icon_search`、`img_loading_placeholder`、`item_bg_selector_left`、`seekbar_style`、`shape_dialog_pg_search_checkbox`、`shape_live_select`、`shape_player_control_vod_seek_thumb_normal`、`shape_player_control_vod_seek_thumb_press`、`shape_source_series_focus`、`shape_thumb_lang`、`shape_user_search`、`transparent`
- layout 6 个：`box_vod_control_view`、`item_live`、`item_live_channel`、`item_live_channel_chip`、`item_search_word_hot`、`item_series_group`
- string 1 个：`_more_`

> 注：`transparent.xml` 实际内容是一个 seekbar selector（命名与内容不符），同样无引用，一并删除。

---

## 二、已执行（B 级：行为等价，涉及多处调用点）

### B1. 拆除 `LivePlayActivity` 的「假 View 兜底」

原代码：

```java
// 右上角「转圈图标 + 频道名」的加载提示已从布局里删除，
// 这里给个游离的空 view 兜底，免得下面那些老代码 setVisibility 时空指针
ll_right_top_loading = findViewById(R.id.ll_right_top_loading);
if (ll_right_top_loading == null) ll_right_top_loading = new View(this);
if (tv_right_top_channel_name == null) tv_right_top_channel_name = new TextView(this);
```

核实：`ll_right_top_loading`、`tv_right_top_channel_name` 仅存在于 `values/ids.xml`，**没有任何布局挂载**，`findViewById` 恒为 `null`，因此后续 6 处 `setVisibility` 与 1 处 `setText` 全是空操作。

处理：删除假 View 创建 + 全部空操作语句 + 相关字段。

### B2. 移除 `mHideChannelListRun` 空 Runnable

`mHideChannelListRun` 的 `run()` 只有一行注释「no-op：面板常驻」，但全文件仍有 11 处 `removeCallbacks` / `post` / `postDelayed`。

处理：删除 Runnable 定义，以及 2 个只包住它的 `if` 块、4 个只注册了它回调的 `addOnScrollListener`、2 个无花括号 `if`、1 处 `100ms` 延迟调用、2 处普通延迟调用。

### B3. 移除 `BaseActivity` 的沉浸式残留机制

原状：`hideSysBar()` 是空方法（注释写着「手机端不再使用 TV 的沉浸式隐藏」），但 `initSystemUiListener()` 仍在监听系统栏变化，一旦系统栏出现就每 300ms 重新 post 一次这个空方法。

处理：删除 `hideSysBarRunnable`、`initSystemUiListener()` 及其调用、`onResume`/`onWindowFocusChanged`/`onPause` 中的相关调用与 `hideSysBar()` 本身；同步删除 `ModelSettingFragment` 里对它的空调用；修正 `DetailActivity.applyImmersive()` 的注释（不再引用已删除的方法）。

> 全屏沉浸仍由 `DetailActivity.applyImmersive()` 独立实现，未受影响。

### B4. 抽取 `FastSearchActivity` 重复的线程池关闭块

`searchResult()` / `pauseSearchTasks()` / `onDestroy()` 三处逐字相同，抽出 `shutdownSearchExecutors()`。

---

## 三、未执行（C 级，需另行确认）

以下属大范围重构，本次未改动：

| 项                           | 现状                                                                               | 原因 / 风险                                                 |
| --------------------------- | -------------------------------------------------------------------------------- | ------------------------------------------------------- |
| `dp()` 抽取                   | 11 份逐字相同的实现                                                                      | 触及 11 个文件；`FilterChipGroup` 用 `+0.5f` 取整，四舍五入后有 1px 级差异 |
| `bindGlassPressEffect()` 抽取 | 4 份 20 行逐字相同（VodController / FastSearchActivity / LivePlayActivity / BaseDialog） | 影响播放器、直播、搜索、全部弹窗的按钮观感，需目视回归                             |
| Header JSON 解析统一            | `PlayFragment.appendHeaders` 与 `DownloadManager.parseHeaders` 重复，注释已自认「与…一致」     | 位于下载与播放请求头链路，属核心流程                                      |
| `AbsCallback` 基类            | `SourceViewModel` 内 14 份 `convertResponse` 样板                                    | 触及全部网络回调                                                |
| 定时档位常量                      | `PlayFragment.SLEEP_TIMER_MINUTES` 与 `VodController.SLEEP_TIMER_CHIP_MINUTES` 重复 | 需决定以哪边为准                                                |
| 来源删除逻辑                      | `MineSettingActivity` 行内 ✕ 与编辑区「删除」两套相同清理代码                                      | 涉及设置页交互                                                 |
| 超大类拆分                       | `LivePlayActivity` 4187 行、`VodController` 4258 行、`PlayFragment` 4130 行           | 需要设计评审                                                  |
| 上游代码注释                      | `catvod`、`subtitle`、`okhttp3` 中仍有 21 行注释代码                                       | 属第三方/上游代码，改动会与上游同步冲突                                    |



---

## 四、整体优化建议

1. **注释只写「为什么」，不写「改了什么」**：本次删掉的 205 行里，绝大多数是「原来是 X，后来改成 Y」的历史叙述，属于 commit message 的内容。这类注释每次重构都会变成新的误导。
2. **不要留「空壳兼容」**：`updateDanmuBtn()`、`mHideChannelListRun`、假 View 兜底都属于此类。空实现会让后来者（包括 AI）误以为这里仍有逻辑，是本次问题的主要来源。要么删，要么 `@Deprecated` 并保留真实逻辑。
3. **UI 基座收敛**：`dp()`、按压动效、玻璃背景是三处重复重灾区，建议统一到 `DensityUtil` / `GlassPressEffect`。
4. **用工具兜住回归**：`./gradlew :app:lint` 的 `UnusedResources` / `UnusedIds` 可自动发现本次这类问题，建议纳入提交前检查。
5. **注意 `values/ids.xml` 的僵尸 id**：`ll_right_top_loading`、`tv_right_top_channel_name` 仍留在 `ids.xml` 中。本次未删除（避免影响可能存在的 `@id/` 引用方），建议下次连同 `ids.xml` 一起清理。

---

## 五、验证

```
./gradlew :app:compileJava64DebugJavaWithJavac   -> BUILD SUCCESSFUL
./gradlew :app:processJava64DebugResources       -> BUILD SUCCESSFUL（--rerun-tasks 全量重跑）
```

真机回归建议覆盖：直播页（切台 / 滚动 / 回看 / 全屏 / 节目单）、详情页（选集 / 换源 / 快速搜索）、搜索页（暂停与重搜）、播放页（后台音频 / 定时暂停）。
