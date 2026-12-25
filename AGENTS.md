# AGENTS.md — MBox 协作规则

本文件约束所有在本仓库工作的 AI Agent 与协作者。开始修改前先通读，冲突时以用户当轮的明确要求为准。

## 1. 项目概览

- **MBox**：此项目为一个**手机竖屏**视频 + 音乐客户端，**不是电视应用**。
- 根目录 Gradle 工程 `MBox`，模块：`:app`（主应用）、`:player`（播放器封装）、`:quickjs`（LX 脚本运行时）。
- `applicationId` 为 `com.github.mbox.osc.dong`；`namespace` **必须保持** `com.github.tvbox.osc`（源码包与 R/BuildConfig 依赖它）。
- 视频端：单 Activity + Fragment（首页 / 搜索 / 短剧 / 详情 / 直播 / 我的 / 下载等）。
- Activity 分包：`ui/activity/` 根目录只放跨模块共用 Activity（`HomeActivity`、`SettingActivity`、`MineSettingActivity`、`ApiSettingActivity`、`HomeTabSettingActivity`、`LocalFileActivity`）；`vod/` 放点播，`live/` 放直播，`music/` 放音乐宿主 `AudioPlayerActivity` 及其同包控制器。
- 音乐端：独立模块 `com.github.tvbox.osc.music` + `AudioPlayerActivity`，**单 Activity 多页面**（`PAGE_*` 常量 + `setVisibility` 切页），播放器实例只有一份。
- 界面风格：手机触摸 + 浅色/夜间双主题的玻璃质感（`ui_*` 语义色、玻璃卡片/胶囊/抽屉）。新 UI 必须同时适配日间与夜间。
- 常用文档：`README.md`（产品定位/功能/限制）、`USER_GUIDE.md`（操作说明）、`docs/design-*.md`（实现细节）、`.workbuddy-ai/memory/`（工作日志与长期约定）。

## 2. 沟通与工作方式

- 用简体中文回复；结论先行，说明改了什么文件、为什么、验证结果。
- **先读后改**：动手前先看相关代码、`docs/` 与最近工作日志，理解现有实现再下手。
- **定位根因**：修 bug 先复现/推理出根因再改，不做「看起来能好」的猜测式补丁。
- **最小改动**：只改与当前需求相关的代码与资源，不顺带重构无关文件、不清理用户没让清理的内容。
- 大范围重构、删除公共 API/资源、跨模块调整需先说明方案并征得确认。
- 需求迭代中**以用户最新明确表述为准**；用户撤销/否定上一轮方向时，回退干净再按新方向做。
- 占位功能（未实现的入口）要明确标注，不要假装已实现。
- 不确定第三方接口/脚本行为时，先实测（curl / harness / 小脚本）再写结论。
- 不要把「工具报错」当结论前先排查环境（JDK 版本、内存、aapt 缓存等），失败可重试一次。

## 3. 构建、测试与验证

### 3.1 必须使用 JDK 17

```bash
export JAVA_HOME="/c/Users/hp/.jdks/jbr-17.0.14"
```

JDK 25 会让 AGP 7.4.2 的 D8/R8 崩溃。系统 PATH 中没有 java，必须显式设置 `JAVA_HOME`。

### 3.2 构建命令

```bash
# 音乐/界面常规改动（默认验证命令）
export JAVA_HOME="/c/Users/hp/.jdks/jbr-17.0.14" && ./gradlew :app:assembleJavaDebug

# 仅编译 Java（快速检查）
./gradlew :app:compileJavaDebugJavaWithJavac

# 其他方言 / 发布包
./gradlew :app:assembleJava32Debug
./gradlew :app:assembleJava64Debug
./gradlew :app:assembleJava64Release
```

- 机器内存紧张时可加低内存参数：`--no-daemon --max-workers=1 -Dorg.gradle.parallel=false -Xmx1024m -XX:+UseSerialGC`（或 `-Xmx1536m`）。
- 首次构建偶发 aapt/R.jar 缓存异常，重试即可；持续失败再排查。
- 输出 APK：`app/build/outputs/apk/<flavor>/<buildType>/MBox_<buildType>-<flavor>.apk`。

### 3.3 测试要求

- **音乐模块的常规 UI/逻辑改动**：不要求跑单测，执行 `:app:assembleJavaDebug` 并确认 `BUILD SUCCESSFUL` 即可。
- **缓存 / 兼容探测等有单测的模块**：改动后运行 `:app:testJavaDebugUnitTest`（现有 `videocache`、`music.compat` 测试）。
- 改动 UI 逻辑时按需检查 lint：`:app:lintJavaDebug`。
- 只改文档/记忆文件时无需编译，但要在回复中说明「未改代码、未跑编译」。
- **未实际执行验证不得声称通过**；编译失败要如实报告错误并继续修。

### 3.4 构建环境与依赖约束（2026-12-23 起：AndroidX / Material 3 已解禁）

> **策略变更（用户拍板）**：全面解禁 AndroidX 依赖升级、允许使用 Material 3、推进 UI 现代化。
> 以下只保留仍有效的技术底线；依赖升级按「先小步验证编译、再推广」执行，不做无回归的大爆炸升级。

- **AGP（7.4.2）/ Gradle 默认保持稳定**，当前 compileSdk 36 兼容三件套不要随意移除：
  - `gradle.properties`：`android.suppressUnsupportedCompileSdk=36`、`android.aapt2FromMavenOverride`（build-tools 36.0.0 的 aapt2）；
  - 根 `build.gradle`：`classpath 'com.android.tools:r8:8.13.25'` 覆盖 D8；
  - `compileSdk 36` / `minSdk 29` / `targetSdk 36`。
  - 如需升级 AGP/Gradle/Kotlin 以引入 Compose 等，须作为**独立任务**单独评估并全量回归，不在常规 UI 改动中顺带升级。
- **AndroidX 依赖可按需升级**（activity / appcompat / core / material / lifecycle / recyclerview / constraintlayout 等），
  优先选与 compileSdk 36 兼容的稳定版；升级后必须 `:app:assembleJavaDebug` 通过，并回归 edge-to-edge 与预测返回链路
  （尤其 `androidx.activity ≥ 1.6.0` 会由 AndroidX 接管 `OnBackInvokedDispatcher`，需同步重审 `BaseActivity` 自写平台桥接与 `edge-to-edge-plan.md` 债 4）。
- **允许使用 Material 3**（`com.google.android.material:material` 的 `Theme.Material3.*` / Material Components / M3 token）。
  视觉方向为「玻璃质感精修」：与现有 `ui_*` / `glass_*` 语义色共存，不照搬 M3 默认外观。
- `app/build.gradle` 的 `packagingOptions.jniLibs.useLegacyPackaging true` 必须保留（压缩 `.so`，否则 Release 包体积暴涨）。
- `proguard-rules.pro` **不要恢复** `-keep class/interface androidx.**{*;}`、`-keep class androidx.media3.**{*;}`（会阻止 shrink）。
- 播放器统一使用 **AndroidX Media3 1.11.1**（`androidx.media3.*`），**禁止**再引入或引用 `com.google.android.exoplayer*`（视频缓存里 `ExoMediaSourceHelper` 等已迁移）。
- 仍遵循「能自写轻量 View 解决的就不引第三方库」（参见 `FilterChipGroup`、`EffectHeroView`、`SwipeRevealHelper`）。

## 4. 架构与模块约定

### 4.1 音乐模块

- **单 Activity 多页面**：`ui/activity/music/AudioPlayerActivity.java`（包 `com.github.tvbox.osc.ui.activity.music`）内用 `PAGE_*` 常量路由，页面布局 `setVisibility` 显隐；播放器实例只保留一份，切页不中断播放。首页、搜索、歌词、收藏/歌单、设置、音效、评论分属同包 `MusicHomeController`、`MusicSearchController`、`MusicLyricController`、`MusicCollectionController`、`MusicSettingsController`、`MusicEffectController`、`MusicCommentController`（通过 `host` 访问主类共享状态并回调播放/路由）。新增页面必须登记：布局、`PAGE_*`、`showPage()`、`init()` 中 `addBackCallback` 返回层级、底栏显隐条件。
- **平台接口与音源脚本解耦**：`PlatformApi` 直接调五平台（kg/kw/tx/wy/mg）公开接口负责搜索/榜单/歌单/歌词；`LxSourceEngine` 只负责按「平台 + 歌曲 id」解析播放地址。不要把列表/搜索逻辑塞进 LX 脚本。
- **LX 运行时**：QuickJS 使用**单个 context**；多脚本通过 **IIFE 包裹脚本正文 + `handlers[scriptId][name]` 路由**隔离，`platformScripts` 记录平台→脚本列表并逐脚本回退。**不要再改成多 QuickJSContext**（wrapper 2.1.0 对多 context 敏感，会全量无源）。
- 脚本请求回调 `resp.body` 已是解析后的对象；`handleRequest` 异常必须回一次 error；`send('inited')` 可能是异步的，加载完 sources 为空要有兜底通知。
- 播放页/歌词/列表用状态字段（如 `progressPendingReset`、token、generation）防串数据；切歌或切源时同步清理临时状态（`pickedQuality`、`resumeSeekMs` 等）。
- 启动板块配置存 `HawkConfig.START_SECTION`（`StartupSectionStore`，默认 video）：长按首页 `video` 字标或音乐页 `Music` 标签弹 `StartupSectionDialog`；音乐模块退出长按在 `btnMusicHome`，**不要**把 `tvTabMusic` 长按改回退出。
- 不内置演示音源；没有音源时列表可看、播放提示无源。

### 4.2 音效（DSP）

- 链序固定：`meter → gain → highpass → eq → bass → center → stereo → reverb → limiter`；**meter 必须在 gain 之前**（否则响度测量被自身增益污染），限幅恒在末端。
- 淡入淡出走 DSP 增益节点 `setFade()`，`player.setVolume()` 恒为 1。
- `DefaultAudioSink` 用 `setAudioProcessorChain`（不是 `setAudioProcessors`），且 **`setEnableFloatOutput(false)`**（高解析度 PCM 下开浮点会跳过自定义 chain）。
- 内置预设 `eqFreq/eqQ` 为 null，切换时必须 `resetEqParams()`；预设列表有静态缓存，注意失效时机。
- 音量/响度/音效链中**不得按音质分支**；音质差异只来自音源解析结果。

### 4.3 视频与缓存

- 统一缓存入口 `VideoCacheManager`：Ijk 走本地代理 + 分块磁盘缓存，Exo/Media3 走官方 `SimpleCache`。
- **环回与本机代理地址**（`127.0.0.1`、`/proxy`、`/proxyM3u8`、`/dash/`、`/video/`）不得再套缓存代理（`isCacheableUrl()`），否则会回源触发 JAR 重复弹窗/重试。
- 缓存索引只存脱敏 URL，日志不输出 token；Key 使用 SHA-256。
- 后台音频/切回视频不要重建播放器，也不要用 `replay()`；通过渲染层显隐 + 视轨切换 + `rebindRenderView()` + `clearArtwork()` 组合处理。

### 4.4 配置与持久化

- 全局开关与设置项统一进 `HawkConfig`（Hawk），业务数据用 SharedPreferences（音乐模块 `PREF_SETTINGS`、`music_favorites`、`music_recent` 等）或 Room（视频历史/收藏）。
- 修改设置项命名、默认值或存储结构时，注意兼容旧值（如旧枚举归一化）与备份 `BackupUtil`。
- 播放器/音源相关的临时状态不持久化；跨进程/重启需要的状态才写盘。

## 5. 编码与资源规范

### 5.1 Java

- 存量以 Java 8 语法为主；**允许按需新增 Kotlin 文件 / Jetpack Compose**（作为独立模块或独立页面渐进引入，需先确认构建工具链就绪），沿用现有命名与风格（4 空格缩进、成员变量 `mXxx` 与局部字段并存，跟所在文件保持一致）。
- 主线程不做网络/重 IO；回调回主线程；Activity 销毁时清理 Handler/Runnable/监听器。
- 动态改 View 高度/宽高用 `ViewGroup.LayoutParams` 基类，**不要强转**成 `RecyclerView.LayoutParams` 等具体类型（曾导致 `ClassCastException`）。
- 自定义 ViewGroup 用 `setMeasuredDimension()`；`invalidate`/动画注意回收（`onViewRecycled` 停动画）。
- 长按交互直接用系统标准 `setOnLongClickListener`；**不做电视/遥控器适配**（不需要 `focusable`、确认键长按兼容）。
- 使用主题语义色 `ui_*` 与模块语义色，不写死 `Color.WHITE`/绝对色；夜间模式会反转 `ui_text_*`，固定浅底抽屉必须用专用 `music_sheet_*` 配色。
- 遇到隐藏 API（如 `ColorStateList.getColors()`、`GradientDrawable.getStrokeColor()`）不要直接调用，用公开 API 或状态枚举替代。

### 5.2 资源与布局

- 颜色/尺寸优先复用现有 token（`ui_*`、`ts_*`、`vs_*`、`music_*`）；新增资源命名与现有前缀保持一致（`bg_*`、`ic_*`、`item_*`、`music_*`）。
- **新增字符串前先查重**（`res/values/strings.xml`），重复定义会导致资源合并失败；已废弃的字符串要删除。
- `<include>` 根节点必须有 `xmlns:android`；`<include android:visibility="gone">` 不生效，初始显隐用代码控制。
- `ScrollView` 只能有一个直接子元素；`NestedScrollView` 内嵌 `RecyclerView` 时注意关闭嵌套滚动。
- 主题选择器（如 `drama_chip_text`）只作用于 View 自身 `selected`，父容器设置不会传递，图标与文字需分别 `setSelected`。
- 批量替换/脚本改文件时保留原行尾（CRLF/LF），避免整文件 diff；改完做 XML 合法性校验。
- 删除资源前先全局搜索引用（含代码 `R.*`、布局、`ids.xml`、proguard）。

### 5.3 文档同步

- 功能/交互变化时同步更新：`README.md`（功能概览）、`USER_GUIDE.md`（操作说明）、对应 `docs/design-*.md`（实现细节）、以及 `.workbuddy-ai/memory/YYYY-MM-DD.md`（当日工作日志，追加不覆盖）。
- 重要技术结论/踩坑写入当日日志；长期约定变化同步更新 `.workbuddy-ai/memory/MEMORY.md`。
- 文档中的命令、路径、类名必须与代码一致，不编造。

## 6. 禁止事项（红线）

- 禁止未经评估擅自升级 AGP/Gradle/Kotlin 或移除上述 compileSdk 36 兼容配置；AndroidX 依赖与 Material 3 已解禁，按 3.4 执行。
- 禁止恢复被注释的 AndroidX/Media3 宽泛 keep 规则、禁止关闭 `.so` 压缩。
- 禁止重新引入 `com.google.android.exoplayer*`。
- 禁止把 LX 运行时改回多 QuickJSContext。
- 禁止把电视遥控器/焦点逻辑加回手机端交互。
- 禁止做未经要求的破坏性操作（批量删除文件、`git reset --hard`、强推、改用户未提及的配置）。
- 禁止用占位/假实现冒充完成；未验证不得声称通过。
- 禁止在回复中泄露 API Key、Token、签名密码等敏感信息（日志同样不输出）。
- 除非用户明确要求，不自动 `git commit`/`push`；提交信息用简洁中文概括改动。

## 7. 完成标准（Definition of Done）

1. 改动范围清晰，只涉及当前需求；无关文件未动。
2. 遵循第 4、5 节架构与资源约定，无新增 lint/资源重复问题。
3. 执行对应构建/测试并确认成功（音乐常规改动至少 `:app:assembleJavaDebug` 通过）。
4. 同步必要文档与当日工作日志。
5. 最终回复说明：改了什么（文件/行为）、关键决策、验证命令与结果、遗留问题或未做项。
