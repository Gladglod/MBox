# ExoPlayer 2.19.1 → AndroidX Media3 1.11.1 全面迁移交付文档

## 1. 迁移结果概览

- 目标版本：`androidx.media3:1.11.1`（统一版本），彻底移除 `com.google.android.exoplayer` / `com.google.android.exoplayer2` 依赖与代码引用。
- 覆盖范围：`player` 模块（ExoPlayer 封装、MediaSource 构建、OkHttpDataSource、HLS 错误策略）、`app` 模块（点播/音乐播放器初始化、缓存、字幕与音轨控制、音效 DSP、Python 扩展 Spider）。
- 编译验证：`:app:compileJavaDebugJavaWithJavac`、`:app:assembleJavaDebug` **BUILD SUCCESSFUL**。
- 单测验证：视频缓存 47 个 JVM 单元测试全部通过（0 失败 / 0 错误）。
- 旧 ExoPlayer 依赖：`./gradlew :app:dependencies --configuration javaDebugRuntimeClasspath` 已确认无 `com.google.android.exoplayer*`，所有 Media3 构件均解析为 `1.11.1`。

## 2. 迁移后架构

```
app
 ├─ 业务层
 │   ├─ PlayFragment / VodController / AudioPlayerActivity（自定义控制 UI，未替换为 Media3 默认控件）
 │   ├─ player/ExoPlayer（应用级封装：缓存注入、字幕/音轨记忆、预加载回调）
 │   └─ player/IjkMediaPlayer（Ijk 链路，未引入任何 Media3 依赖）
 │
 ├─ 统一视频缓存 VideoCacheManager（单例）
 │   ├─ Exo 后端：唯一 SimpleCache（video-cache/exo）
 │   │      ├─ StandaloneDatabaseProvider（exoplayer_internal.db）
 │   │      ├─ LeastRecentlyUsedCacheEvictor（2GB 上限）
 │   │      ├─ CacheDataSource.Factory（CacheKeyFactory + EventListener 命中统计）
 │   │      └─ CacheWriter（ExoPreloadSink 预加载）
 │   └─ Ijk 后端：分块磁盘缓存（video-cache/ijk）+ LocalVideoProxyServer
 │
 └─ player 模块（xyz.doikki.videoplayer.exo）
     ├─ ExoMediaPlayer：androidx.media3.exoplayer.ExoPlayer + ExoPlayer.Builder
     ├─ ExoMediaSourceHelper：Progressive / Hls / Dash / Rtsp / Rtmp MediaSource
     │      └─ DataSource.Factory 由 VideoCacheManager 注入的 CacheDataSource.Factory 提供
     ├─ OkHttpDataSource（自定义 HttpDataSource，仍基于 okhttp 3.12.11）
     └─ HlsErrorHandlingPolicy（androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy）

依赖（player/build.gradle）
 media3-exoplayer / media3-exoplayer-hls / media3-exoplayer-dash / media3-exoplayer-rtsp
 media3-datasource / media3-datasource-rtmp / media3-database / media3-ui / media3-session
 org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1（统一解析到 Media3 1.11.1）
```

## 3. Gradle 与构建配置改动

### 3.1 player/build.gradle

| 旧依赖（已移除）                                             | 新依赖                                              |
| ------------------------------------------------------------ | --------------------------------------------------- |
| `com.google.android.exoplayer:exoplayer-core:2.19.1`         | `androidx.media3:media3-exoplayer:1.11.1`           |
| `com.google.android.exoplayer:exoplayer-ui:2.19.1`           | `androidx.media3:media3-ui:1.11.1`                  |
| `com.google.android.exoplayer:exoplayer-dash:2.19.1`         | `androidx.media3:media3-exoplayer-dash:1.11.1`      |
| `com.google.android.exoplayer:exoplayer-hls:2.19.1`          | `androidx.media3:media3-exoplayer-hls:1.11.1`       |
| `com.google.android.exoplayer:exoplayer-rtsp:2.19.1`         | `androidx.media3:media3-exoplayer-rtsp:1.11.1`      |
| `com.google.android.exoplayer:exoplayer-datasource:2.19.1`   | `androidx.media3:media3-datasource:1.11.1`          |
| `com.google.android.exoplayer:extension-rtmp:2.19.1`         | `androidx.media3:media3-datasource-rtmp:1.11.1`     |
| —                                                            | `androidx.media3:media3-database:1.11.1`            |
| —                                                            | `androidx.media3:media3-session:1.11.1`             |
| `org.jellyfin.exoplayer:exoplayer-ffmpeg-extension:2.19.1+1` | `org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1` |

说明：

- `media3-ffmpeg-decoder` 自身依赖 Media3 1.9.0，Gradle 冲突解析后统一为 1.11.1（已确认 classpath 中不存在 1.9.0 残留）。
- 未引入 `media3-datasource-okhttp`（会带入 okhttp 4.12.0 + kotlin-stdlib），继续使用项目自定义 `OkHttpDataSource`（okhttp 3.12.11），避免额外依赖升级。
- `dkplayer-ui:3.3.5` 保持原版本，无 ExoPlayer 引用。

### 3.2 版本兼容性最小修复（未升级 AGP/Gradle/Kotlin）

Media3 1.11.1 的 AAR 元数据要求 `minCompileSdk=36`、`minSdkVersion=23`：

- `app/build.gradle`、`player/build.gradle`：`compileSdkVersion 33 → 36`。
- `app/build.gradle` 6 个 flavor（java/java32/java64/python/python32/python64）：`minSdkVersion 19/21 → 23`。
- `player/build.gradle`：`minSdkVersion 19 → 23`。
- `gradle.properties`：`android.suppressUnsupportedCompileSdk=36`（AGP 7.4.2 对 compileSdk 36 仅警告不阻断）。

AGP 7.4.2 工具链自身无法处理 Android 36 / Media3 1.11.1 的两个问题，采用最小覆盖方案而非升级 AGP/Gradle：

1. **aapt2**：AGP 7.4.2 自带 aapt2 解析 android-36 的 `resources.arsc` 报 `RES_TABLE_TYPE_TYPE entry offsets overlap actual entry data`。  
   修复：`gradle.properties` 增加
   `android.aapt2FromMavenOverride=D:/Installation/Android/Sdk/build-tools/36.0.0/aapt2.exe`
   （本机 SDK 路径，换机器时需同步调整）。
2. **D8/R8**：AGP 7.4.2 内置 D8 4.0.52 解析 Media3 1.11.1 / Kotlin 2.2 类文件中「未命名 MethodParameters」时抛 NPE（`Cannot invoke "String.length()" because "<parameter1>" is null`）。  
   修复：根 `build.gradle` buildscript 增加
   `classpath 'com.android.tools:r8:8.13.25'`
   仅覆盖 R8/D8，不改变 AGP/Gradle 版本。

## 4. 旧 → 新 API 映射表

| 旧 ExoPlayer 2.19.1                                                                                                                                                                | Media3 1.11.1                                                                                                                                                                                                                |
| ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `com.google.android.exoplayer2.*`                                                                                                                                                  | `androidx.media3.*`                                                                                                                                                                                                          |
| `SimpleExoPlayer` + `SimpleExoPlayer.Builder(...)`                                                                                                                                 | `androidx.media3.exoplayer.ExoPlayer` + `ExoPlayer.Builder(context).setRenderersFactory(...).setTrackSelector(...).setMediaSourceFactory(...).setLoadControl(...).setBandwidthMeter(...).setAnalyticsCollector(...).build()` |
| `DefaultRenderersFactory`                                                                                                                                                          | `androidx.media3.exoplayer.DefaultRenderersFactory`（`buildAudioSink(Context, boolean, boolean)` 由 4 参变为 3 参）                                                                                                          |
| `DefaultAudioSink.Builder.setOffloadMode(OFFLOAD_MODE_DISABLED)`                                                                                                                   | `DefaultAudioSink.Builder.setAudioOffloadSupportProvider((format, attrs) -> AudioOffloadSupport.DEFAULT_UNSUPPORTED)`                                                                                                        |
| `AudioProcessor.AudioFormat` / `UnhandledAudioFormatException`                                                                                                                     | `androidx.media3.common.audio.AudioProcessor.AudioFormat` / `UnhandledAudioFormatException`                                                                                                                                  |
| `BaseAudioProcessor`                                                                                                                                                               | `androidx.media3.common.audio.BaseAudioProcessor`                                                                                                                                                                            |
| `DefaultLoadControl` / `LoadControl`                                                                                                                                               | `androidx.media3.exoplayer.DefaultLoadControl` / `LoadControl`                                                                                                                                                               |
| `DefaultTrackSelector` / `MappingTrackSelector` / `TrackSelector`                                                                                                                  | `androidx.media3.exoplayer.trackselection.*`                                                                                                                                                                                 |
| `DefaultBandwidthMeter`                                                                                                                                                            | `androidx.media3.exoplayer.upstream.DefaultBandwidthMeter`                                                                                                                                                                   |
| `DefaultAnalyticsCollector`                                                                                                                                                        | `androidx.media3.exoplayer.analytics.DefaultAnalyticsCollector`                                                                                                                                                              |
| `AnalyticsListener.onAudioInputFormatChanged(EventTime, Format, DecoderReuseEvaluation)`                                                                                           | 同签名，`DecoderReuseEvaluation` 位于 `androidx.media3.exoplayer.DecoderReuseEvaluation`                                                                                                                                     |
| `EventLogger`                                                                                                                                                                      | `androidx.media3.exoplayer.util.EventLogger`                                                                                                                                                                                 |
| `MediaSource` / `ProgressiveMediaSource` / `DefaultMediaSourceFactory`                                                                                                             | `androidx.media3.exoplayer.source.*`                                                                                                                                                                                         |
| `HlsMediaSource` / `DashMediaSource` / `RtspMediaSource`                                                                                                                           | `androidx.media3.exoplayer.hls.HlsMediaSource` / `.dash.DashMediaSource` / `.rtsp.RtspMediaSource`（不再位于 `.source.` 下）                                                                                                 |
| `RtmpDataSourceFactory(null)`                                                                                                                                                      | `androidx.media3.datasource.rtmp.RtmpDataSource.Factory()`                                                                                                                                                                   |
| `DefaultDataSourceFactory(ctx, httpFactory)`                                                                                                                                       | `androidx.media3.datasource.DefaultDataSource.Factory(ctx, httpFactory)`                                                                                                                                                     |
| `OkHttpDataSource.Factory` / `HttpDataSource` / `HttpUtil`                                                                                                                         | `androidx.media3.datasource.*`（自定义 OkHttpDataSource 保留，仅替换包名）                                                                                                                                                   |
| `HttpDataSourceException` / `InvalidResponseCodeException` / `InvalidContentTypeException` / `DataSourceException`                                                                 | `androidx.media3.datasource.*`（同签名，`HttpUtil.buildRangeRequestHeader` 静态导入改为 Media3）                                                                                                                             |
| `LoadErrorHandlingPolicy` / `DefaultLoadErrorHandlingPolicy`                                                                                                                       | `androidx.media3.exoplayer.upstream.*`                                                                                                                                                                                       |
| `C` / `Format` / `MediaItem` / `PlaybackException` / `PlaybackParameters` / `Player` / `Player.Listener` / `Tracks` / `TrackGroup` / `VideoSize` / `AudioAttributes` / `MimeTypes` | `androidx.media3.common.*`                                                                                                                                                                                                   |
| `TrackGroupArray`                                                                                                                                                                  | `androidx.media3.exoplayer.source.TrackGroupArray`                                                                                                                                                                           |
| `Cue` / `CueGroup` / `Cue.Builder`                                                                                                                                                 | `androidx.media3.common.text.Cue` / `CueGroup`                                                                                                                                                                               |
| `UriUtil`                                                                                                                                                                          | `androidx.media3.common.util.UriUtil`                                                                                                                                                                                        |
| `Clock` / `Assertions` / `Util`                                                                                                                                                    | `androidx.media3.common.util.*`                                                                                                                                                                                              |
| `SubtitleView`（XML `com.google.android.exoplayer2.ui.SubtitleView`）                                                                                                              | `androidx.media3.ui.SubtitleView`                                                                                                                                                                                            |
| `SimpleCache` / `CacheDataSource.Factory` / `CacheWriter` / `LeastRecentlyUsedCacheEvictor` / `CacheKeyFactory` / `Cache`                                                          | `androidx.media3.datasource.cache.*`                                                                                                                                                                                         |
| `StandaloneDatabaseProvider`                                                                                                                                                       | `androidx.media3.database.StandaloneDatabaseProvider`                                                                                                                                                                        |

## 5. 修改文件清单

### 构建与配置

- `player/build.gradle`：Media3 1.11.1 依赖替换、compileSdk 36、minSdk 23、Jellyfin Media3 ffmpeg 解码器。
- `app/build.gradle`：compileSdk 36、6 个 flavor minSdk 23。
- `gradle.properties`：`android.suppressUnsupportedCompileSdk=36`、`android.aapt2FromMavenOverride=...`。
- `build.gradle`：buildscript 增加 `com.android.tools:r8:8.13.25`。
- `app/proguard-rules.pro`：`com.google.android.exoplayer2.**` keep 规则替换为 `androidx.media3.**`。
- `app/src/main/res/layout/player_vod_control_view.xml`：`SubtitleView` 标签改为 `androidx.media3.ui.SubtitleView`。

### 代码（包名/API 迁移）

- `player/.../exo/ExoMediaPlayer.java`：`SimpleExoPlayer` → `ExoPlayer` + `ExoPlayer.Builder` 链式配置。
- `player/.../exo/ExoMediaSourceHelper.java`：Media3 MediaSource/DataSource 工厂，RTMP 改用 `RtmpDataSource.Factory`。
- `player/.../exo/OkHttpDataSource.java`：Media3 `HttpDataSource`/`HttpUtil` 等。
- `player/.../exo/HlsErrorHandlingPolicy.java`：Media3 `LoadErrorHandlingPolicy`。
- `app/.../player/ExoPlayer.java`：Media3 `Player.Listener`、`Tracks`、`Cue`、`TrackSelector` 等。
- `app/.../player/controller/VodController.java`：`SubtitleView` 包名。
- `app/.../ui/fragment/PlayFragment.java`：`Cue` 包名。
- `app/.../ui/activity/music/AudioPlayerActivity.java`：Media3 `ExoPlayer`、`MediaItem`、`AudioAttributes`、`AnalyticsListener`、`DefaultMediaSourceFactory`。
- `app/.../music/MusicAudioCache.java`：Media3 `SimpleCache`/`CacheDataSource.Factory`。
- `app/.../music/dsp/FrameProcessor.java`、`PcmProcessor.java`、`SoundEffectEngine.java`：Media3 `AudioProcessor`/`BaseAudioProcessor`。
- `app/.../music/dsp/SoundEffectRenderersFactory.java`：3 参 `buildAudioSink` + `AudioOffloadSupportProvider` 禁用 offload。
- `app/.../videocache/VideoCacheManager.java`：Media3 缓存组件；SimpleCache 损坏自动恢复（备份 `exo.broken.<ts>` 后重建）；注释更新。
- `app/.../videocache/ExoPreloadSink.java`：Media3 `CacheWriter`/`CacheDataSource.Factory`/`DefaultHttpDataSource.Factory`。
- `app/.../api/ApiConfig.java`、`app/.../download/DownloadManager.java`、`app/.../util/M3u8.java`、`app/src/python/.../PythonSpider.java`：`UriUtil` 包名。
- `docs/video-cache.md`：组件版本说明更新为 Media3 1.11.1。

## 6. 关键实现说明

### 6.1 ExoPlayer 初始化（player/ExoMediaPlayer.java）

```java
mInternalPlayer = new ExoPlayer.Builder(mAppContext)
        .setRenderersFactory(mRenderersFactory == null
                ? mRenderersFactory = new DefaultRenderersFactory(mAppContext)
                        .setEnableDecoderFallback(true)
                        .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                : mRenderersFactory)
        .setTrackSelector(mTrackSelector == null
                ? mTrackSelector = new DefaultTrackSelector(mAppContext)
                : mTrackSelector)
        .setMediaSourceFactory(new DefaultMediaSourceFactory(mAppContext))
        .setLoadControl(mLoadControl)
        .setBandwidthMeter(DefaultBandwidthMeter.getSingletonInstance(mAppContext))
        .setAnalyticsCollector(new DefaultAnalyticsCollector(Clock.DEFAULT))
        .build();
```

- 播放器实例仍是每个 `ExoPlayer` 封装一个 `ExoPlayer`，生命周期 `release()` 时只释放播放器自身；**不会释放 `VideoCacheManager` 持有的全局 `SimpleCache`**。
- `VideoCacheManager.attachExoMediaSourceHelper()` 在构造时注入唯一的 `SimpleCache`、`CacheKeyFactory`、命中统计和上游流量统计。
- 音效链：`SoundEffectRenderersFactory` 仍通过 `DefaultAudioSink.DefaultAudioProcessorChain(engine.processors())` 接入，关闭浮点输出并通过 `AudioOffloadSupportProvider` 返回 `DEFAULT_UNSUPPORTED` 禁用 offload，保证效果链不被旁路。

### 6.2 缓存兼容方案

- 旧版 `ExoPlayer 2.19.1` 与 Media3 1.11.1 的 `SimpleCache` 磁盘格式一致：
  - 缓存 UID 文件 `*.uid`；
  - 旧索引 `cached_content_index.exi`（Media3 仍支持读取/迁移）；
  - 数据库 `exoplayer_internal.db`（`StandaloneDatabaseProvider.DATABASE_NAME` 相同），表前缀 `CacheIndex` / `CacheFileMetadata`，表版本均为 1。
- 决策：**复用 `video-cache/exo` 目录**，不删除旧缓存；旧版本遗留的 `exo-video-cache/` 保持原样不自动迁移、不删除。
- 容错：
  - `CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR`：缓存异常时自动回退直连，不阻塞播放；
  - `VideoCacheManager.getExoCache()` 初始化异常时关闭 DB provider，将损坏目录重命名为 `exo.broken.<timestamp>` 保留现场并重建空目录重试一次；重命名失败则不破坏原目录，直接降级直连；
  - `clearVideo()` / `clearAll()` 可主动清理 Ijk 分块缓存、Exo 资源、代理目标与预加载任务；
  - `shutdown()` 释放预加载线程、清理定时器、停止代理、刷新分块索引、释放 `SimpleCache` 与数据库连接。

### 6.3 IjkPlayer 兼容性

- Ijk 内部（`tv.danmaku.ijk`、`ijkplayer` 模块）未做任何修改，未引入 Media3 依赖。
- Ijk 仍通过 `VideoCacheManager.getProxyUrl()` 使用本地代理 + 分块磁盘缓存（Range 200/206/416、seek、边播边缓存逻辑不变）。
- 两个后端由 `VideoCacheManager` 统一管理容量、LRU、预加载与统计，互不直接操作对方缓存目录。

### 6.4 MediaSession 迁移结果

- 项目未使用旧 ExoPlayer 的 `MediaSessionConnector` 或 `PlayerNotificationManager`。
- 音乐后台播放/通知使用 `android.support.v4.media.session.MediaSessionCompat`（`MusicPlaybackService` / `MusicNotificationService`），与 ExoPlayer 无关，本次保持不动，避免引入重复 MediaSession 或破坏现有通知/耳机按键逻辑。
- `media3-session` 依赖已按目标版本统一引入备用，但未创建第二个 MediaSession，也没有强制迁移现有音乐服务。

### 6.5 UI 与业务功能

- 项目未使用 `PlayerView` / `StyledPlayerView`，点播界面仍为自定义控制层（`VodController` / `PlayFragment`），播放/暂停、进度、音量、亮度、倍速、全屏、手势、字幕、音轨、错误/完成回调、进度记忆、续播、后台播放、PiP 逻辑全部保留。
- 仅将 XML 中的 `SubtitleView` 替换为 `androidx.media3.ui.SubtitleView`，字幕数据通过 Media3 `Player.Listener.onCues(CueGroup)` → `Cue` 列表 → `SubtitleView.setCues()` 渲染，偏移/样式逻辑未变。

### 6.6 迁移脚本使用说明

- 参考了 Google 官方 Media3 迁移指南与 import 映射，但未直接运行自动脚本批量替换业务代码。
- 仅使用脚本完成 import 包名初筛，随后逐个文件人工核对 API 签名与自定义逻辑（缓存注入、音效链、字幕/音轨记忆、HLS 重试等），并手工处理 Gradle、XML、ProGuard、R8/aapt2 与 SimpleCache 兼容逻辑。

## 7. 编译与测试结果

执行环境：JDK 17（`/c/Users/hp/.jdks/jbr-17.0.14`）、AGP 7.4.2、Gradle 7.5、compileSdk 36、build-tools 36.0.0 aapt2、R8 8.13.25。

| 检查项             | 命令                                                                               | 结果                                                                                                                                                                                                   |
| ------------------ | ---------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 依赖解析           | `./gradlew :app:dependencies --configuration javaDebugRuntimeClasspath`            | 所有 `androidx.media3:*` 为 1.11.1；`org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1`；无旧 `com.google.android.exoplayer*`                                                                          |
| Java 编译          | `./gradlew :app:compileJavaDebugJavaWithJavac`                                     | BUILD SUCCESSFUL                                                                                                                                                                                       |
| 视频缓存单测       | `./gradlew :app:testJavaDebugUnitTest --tests "com.github.tvbox.osc.videocache.*"` | 47 个测试全部通过（BlockCacheDataSource 12、BlockCacheStorage 6、HttpRange 5、LocalVideoProxyServer 9、Preload 9、VideoCacheEvictor 2、VideoCacheKey 4）                                               |
| APK 打包           | `./gradlew :app:assembleJavaDebug`                                                 | BUILD SUCCESSFUL，产物 `app/build/outputs/apk/java/debug/MBox_debug-java.apk`（约 75 MB）                                                                                                              |
| 旧包引用扫描       | `grep com.google.android.exoplayer2`                                               | 代码/构建/ProGuard 中 0 处残留（仅历史文档/构建产物除外）                                                                                                                                              |
| Python flavor 编译 | `./gradlew :app:compilePythonDebugJavaWithJavac`                                   | 在 `:pyramid:generatePythonDebugPythonRequirements` 阶段失败：本机 `D:/Programs/Python/Python38/python.exe` 不存在（环境缺少 Python 3.8，与本次迁移无关）；`PythonSpider.java` 的 `UriUtil` 包名已迁移 |

## 8. 未完成项与已知风险

1. **真机运行时回归未执行**：当前环境只完成了编译、依赖解析与 JVM 单测；MP4/HLS/DASH 播放、缓存首次/二次播放、seek、倍速、字幕/音轨切换、DRM、后台播放/PiP、Ijk 代理缓存等真机链路需在设备上回归验证。
2. **Jellyfin ffmpeg 解码器版本**：`media3-ffmpeg-decoder:1.9.0+1` 基于 Media3 1.9.0 构建，被 Gradle 统一提升至 1.11.1；编译通过，但 FFmpeg 音频/视频渲染器在真机上的二进制兼容性需重点验证。
3. **R8 覆盖仅验证 Debug 打包**：`com.android.tools:r8:8.13.25` 覆盖 AGP 7.4.2 内置 R8 后 Debug 构建通过；Release minify/R8 混淆打包建议单独执行一次验证。
4. **aapt2 覆盖路径为本机绝对路径**：`android.aapt2FromMavenOverride` 指向 `D:/Installation/Android/Sdk/build-tools/36.0.0/aapt2.exe`，其他机器需调整为对应 SDK 路径。
5. **minSdk 提升**：Media3 1.11.1 要求 minSdk 23，原先 19/21 的 flavor 统一提升到 23，Android 5.x 设备将不再支持。
6. **kotlin-stdlib 2.2.10**：`media3-session` 传递引入 kotlin-stdlib 2.2.10（原项目无 Kotlin 依赖），APK 体积略有增加；当前业务代码未直接使用 Media3 Session。
7. **旧缓存目录**：`video-cache/exo` 直接复用；遗留的 `exo-video-cache/` 不自动迁移也不自动删除，需用户自行清理；损坏缓存备份为 `exo.broken.<ts>` 后不会自动删除，长期使用需关注占用。
8. **Python flavor**：因本机缺少 Python 3.8 未能完成 python flavor 的 Java 编译验证，仅确认 import 已迁移。
