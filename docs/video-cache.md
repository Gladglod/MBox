# 统一视频磁盘缓存系统（IjkPlayer + ExoPlayer）

## 1. 版本决策与总体架构

项目播放器已迁移至 **AndroidX Media3 1.11.1**（`androidx.media3`，见 `player/build.gradle`），本实现直接使用 Media3 官方缓存组件：

| 需求中的 Media3 组件 | 项目实际使用（Media3 1.11.1） |
| --- | --- |
| `SimpleCache` | `androidx.media3.datasource.cache.SimpleCache` |
| `CacheDataSource.Factory` | `androidx.media3.datasource.cache.CacheDataSource.Factory` |
| `LeastRecentlyUsedCacheEvictor` | `androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor` |
| `StandaloneDatabaseProvider` | `androidx.media3.database.StandaloneDatabaseProvider` |
| `CacheWriter` | `androidx.media3.datasource.cache.CacheWriter` |

IjkPlayer 没有等价官方磁盘缓存，采用 **本地 HTTP 代理（NanoHTTPD）+ 分块磁盘缓存**。

统一入口：`com.github.tvbox.osc.videocache.VideoCacheManager`（单例，`App.onCreate` 初始化）。

缓存根目录：`<externalCacheDir 或 cacheDir>/video-cache/`

- `video-cache/exo/`：ExoPlayer `SimpleCache` 目录（进程内只创建一个 `SimpleCache` 实例）
- `video-cache/ijk/<cacheKey>/`：Ijk 分块缓存目录
  - `data.bin`：稀疏数据文件，块 i 位于 `i * blockSize`
  - `blocks.idx`：每块 1 字节的完成位图（整块写完才置位）
  - `meta.json`：总长度、Content-Type、ETag、是否支持 Range、创建/最后访问时间（脱敏 URL，无鉴权信息）

## 2. 新增类及职责

包：`app/src/main/java/com/github/tvbox/osc/videocache/`

| 类 | 职责 |
| --- | --- |
| `VideoCacheManager` | 统一入口：初始化、配置、Exo `SimpleCache` 生命周期、代理 URL 注册、预加载回调、缓存状态/清理/容量/统计查询、定时清理调度 |
| `VideoCacheConfig` | 缓存配置（Builder）：2GB 上限、1MB 分块、TTL、30s/10s 预缓存窗口、超时/重试、线程数等 |
| `VideoCacheKey` | 缓存 Key：`SHA-256(版本 + 规范化 URL(含 query) + 鉴权/请求头)`；`sanitizeUrl` 日志脱敏 |
| `HttpRange` | Range 解析（`bytes=start-end`、`start-`、`-suffix`、多区间取首个）、206/416 响应头格式化 |
| `VideoCacheStats` | 命中/未命中次数、缓存/网络/预加载/淘汰字节、命中率、最近网络速度 |
| `VideoCacheDataSource` | 统一数据读取接口（`open(ReadRequest)`、`resolveTotalLength`） |
| `BlockCacheStorage` | Ijk 分块缓存存储：目录扫描恢复索引、完整性校验、过期清理、LRU 淘汰、删除/清空 |
| `BlockCacheEntry` | 单个视频条目：FileChannel 定位读写、块级锁、位图/元数据原子持久化、引用计数（避免淘汰正在读取的条目） |
| `BlockCacheDataSource` | 缓存优先数据源：块命中读盘；未命中按块 Range 回源并边接收边写盘；同块只下载一次；服务器不支持 Range 时降级顺序流并复用连接；支持重定向/HTTPS/鉴权头；断连重试 |
| `LocalVideoProxyServer` | 本地 `127.0.0.1` HTTP 代理（NanoHTTPD）：`/video/<key>/video.<ext>`，解析 Range，返回 200/206/416/HEAD，透传 `Content-Length`、`Content-Range`、`Accept-Ranges` |
| `VideoCacheEvictor` | 淘汰器：先清理过期条目，再按 LRU 让 Ijk 占用满足 `maxCacheBytes - exoSize` |
| `VideoPreloadManager` | 智能预缓存：进度/seek/暂停回调、去抖取消、覆盖区间去重、慢网降级、存储空间检查、HLS/DASH 清单分片预取 |
| `PreloadPlanner` | progressive 视频时间窗口 → 对齐块的字节区间（前向优先、seek 方向、暂停/慢网缩减） |
| `ByteRangeEstimator` | 时间 ↔ 字节偏移换算（优先码率，否则总长度/总时长平均码率，边界裁剪） |
| `HlsManifestParser` | HLS master/media playlist 解析、相对地址解析、分片预取规划 |
| `DashManifestParser` | DASH MPD 解析（`SegmentTemplate`、`SegmentTimeline`、`SegmentList`）、分片预取规划 |
| `PreloadTask` / `PreloadSink` | 可取消预加载任务与落地接口 |
| `BlockPreloadSink` | Ijk 预加载：通过 `BlockCacheDataSource` 顺序拉取写入分块缓存 |
| `ExoPreloadSink` | Exo 预加载：通过 `CacheDataSource.Factory` + `CacheWriter` 写入 `SimpleCache` |
| `VideoCacheStatus` | 缓存状态查询结果（总长度、Ijk/Exo 已缓存字节、比例、是否完整/过期等） |
| `CacheLog` | 日志门面，核心代码不依赖 Android API，便于 JVM 单测；应用层接入 `LOG` |

## 3. 项目文件修改清单

### 修改

| 文件 | 修改内容 |
| --- | --- |
| `app/build.gradle` | 增加 `testOptions.unitTests.returnDefaultValues = true` 与 `testImplementation 'junit:junit:4.13.2'`（无新增运行时依赖） |
| `app/proguard-rules.pro` | 保留 `CacheEntryMeta`（Gson 反射序列化 `meta.json`） |
| `app/src/main/java/com/github/tvbox/osc/base/App.java` | `onCreate` 中初始化 `VideoCacheManager.get(this)` |
| `app/src/main/java/com/github/tvbox/osc/player/IjkMediaPlayer.java` | 点播 progressive HTTP(S) 自动改走本地代理；保存原始 URL/请求头；seek/进度/暂停回调预加载；直播/m3u8/dash 保持原链路；统一缓存启用时不再叠加 ijk 原生 cache |
| `app/src/main/java/com/github/tvbox/osc/player/ExoPlayer.java` | 构造时把 `VideoCacheManager` 注入 `ExoMediaSourceHelper`；记录原始 URL/请求头；seek/进度/暂停回调预加载；直播不缓存 |
| `player/src/main/java/xyz/doikki/videoplayer/exo/ExoMediaSourceHelper.java` | 移除自建 `SimpleCache`（避免同目录多实例）；增加 `CacheConfigurator`（注入 CacheKeyFactory/命中统计）与 `ReadListener`（上游网络字节/回源次数统计，仅包装 upstream） |

### 新增

- `app/src/main/java/com/github/tvbox/osc/videocache/*.java`（见上表）
- `app/src/test/java/com/github/tvbox/osc/videocache/`
  - `TestHttpServer.java`（测试用本地 HTTP 服务器：Range/416/忽略 Range/重定向/Token/断连）
  - `HttpRangeTest.java`、`VideoCacheKeyTest.java`、`BlockCacheStorageTest.java`、`BlockCacheDataSourceTest.java`、`LocalVideoProxyServerTest.java`、`PreloadTest.java`、`VideoCacheEvictorTest.java`

## 4. Gradle 依赖配置

现有依赖已满足，无需新增运行时依赖：

- `org.nanohttpd:nanohttpd:2.3.1`（已有，本地代理）
- `com.squareup.okhttp3:okhttp:3.12.11` + `okio`（已有，Ijk 代理/探测/预加载）
- `com.google.code.gson:gson:2.10.1`（已有，索引元数据）
- `androidx.media3:media3-exoplayer:1.11.1`、`media3-exoplayer-hls`、`media3-exoplayer-dash`、`media3-exoplayer-rtsp`、`media3-datasource`、`media3-datasource-rtmp`、`media3-database`、`media3-ui`、`media3-session`（已有，Media3 缓存组件）
- 测试新增：`testImplementation 'junit:junit:4.13.2'`

## 5. IjkPlayer 接入示例

已自动接入 `IjkMediaPlayer.setDataSource`，无需业务层改动。核心逻辑等价于：

```java
// 1) 初始化（App.onCreate 已调用）
VideoCacheManager.init(context, VideoCacheConfig.builder(cacheDir)
        .maxCacheBytes(2L * 1024 * 1024 * 1024)
        .blockSize(1024 * 1024)
        .build());

// 2) 播放前把远程地址换成 127.0.0.1 代理地址（仅点播 progressive http/https）
if (!live && VideoCacheManager.isHttpUrl(url) && !isM3u8(url) && !isDash(url)) {
    String proxyUrl = VideoCacheManager.get(context).getProxyUrl(url, headers);
    if (proxyUrl != null) {
        // IjkPlayer 播放 proxyUrl；原始 URL 与 headers 只保存在内存映射中
        mMediaPlayer.setDataSource(context, Uri.parse(proxyUrl), null);
    }
}

// 3) seek / 进度 / 暂停 回调（IjkMediaPlayer 已实现）
VideoCacheManager.get(context).onSeek(PlaybackBackend.IJK, originalUrl, headers, fromMs, toMs, durationMs, playing);
VideoCacheManager.get(context).onPlaybackProgress(PlaybackBackend.IJK, originalUrl, headers, positionMs, durationMs, playing);
VideoCacheManager.get(context).onPause(PlaybackBackend.IJK, originalUrl, headers, positionMs, durationMs);
```

代理地址形态：`http://127.0.0.1:<随机端口>/video/<sha256>/video.mp4`。
服务器不支持 Range（对 Range 请求返回 200）时，代理仍对播放器正确返回 206/416，底层自动降级为顺序流并缓存已读取块。

## 6. ExoPlayer 接入示例

`ExoPlayer` 构造时已注入：

```java
// app/ExoPlayer 构造
VideoCacheManager.get(context).attachExoMediaSourceHelper(mMediaSourceHelper);
```

等价手动配置：

```java
Cache cache = VideoCacheManager.get(context).getExoCache(); // 唯一 SimpleCache，独立目录 exo/
helper.setCache(cache);
helper.setCacheConfigurator((factory, headers) -> {
    factory.setCacheKeyFactory(dataSpec ->
            VideoCacheKey.generate(dataSpec.uri.toString(), headers));
    factory.setEventListener(new CacheDataSource.EventListener() {
        @Override public void onCachedBytesRead(long cacheSize, long cachedBytes) { /* 命中统计 */ }
        @Override public void onCacheIgnored(int reason) { }
    });
});
```

`CacheDataSource.Factory` 使用 `FLAG_IGNORE_CACHE_ON_ERROR`，缓存异常时自动降级直连；`SimpleCache` 使用 `LeastRecentlyUsedCacheEvictor(2GB)` 与 `StandaloneDatabaseProvider`，应用重启后由 `SimpleCache` 自动恢复索引。

预加载写入 Exo 缓存：

```java
CacheDataSource ds = cacheDataSourceFactory.createDataSourceForDownloading();
CacheWriter writer = new CacheWriter(ds, new DataSpec.Builder()
        .setUri(Uri.parse(url)).setPosition(offset).setLength(length).build(), null, progressListener);
writer.cache(); // 取消时 writer.cancel()
```

## 7. 缓存配置说明

```java
VideoCacheConfig config = VideoCacheConfig.builder(new File(baseDir, "video-cache"))
        .maxCacheBytes(2L * 1024 * 1024 * 1024) // 默认 2GB
        .blockSize(1024 * 1024)                 // 默认 1MB
        .cacheTtlMs(7L * 24 * 3600 * 1000)      // 默认 7 天；0 表示不过期
        .preloadForwardMs(30_000)               // 前向 30s
        .preloadBackwardMs(10_000)              // 后向 10s
        .preloadPausedForwardMs(15_000)         // 暂停时前向 15s
        .slowNetworkThresholdBps(256 * 1024)    // 慢网阈值，低于时前向缩至 5s
        .minFreeStorageBytes(200L * 1024 * 1024)
        .preloadEnabled(true)
        .preloadThreads(2)
        .proxyEnabled(true)
        .connectTimeoutMs(15_000)
        .readTimeoutMs(30_000)
        .maxRetries(2)
        .build();
VideoCacheManager.init(appContext, config); // 或使用默认配置 VideoCacheManager.get(ctx)
```

- **缓存 Key**：`SHA-256(版本 + 规范化 URL(保留 query，去 fragment) + 排序后的鉴权/请求头)`；`Range/If-Range/Connection/Host/Accept-Encoding/Content-Length/Content-Type/Transfer-Encoding` 不参与；`Authorization/Cookie/Referer/User-Agent` 等参与。索引只存 key 与脱敏 URL（`scheme://host/path`），日志不输出 URL query/请求头。
- **容量与淘汰**：`Exo SimpleCache` 由 `LeastRecentlyUsedCacheEvictor` 限制在 2GB；`VideoCacheEvictor` 每 60s 以及启动时清理过期条目，并按 `maxCacheBytes - exoCacheSpace` 对 Ijk 分块缓存做 LRU 淘汰。正在被读取的条目跳过淘汰。
- **完整性**：块位图仅在整块数据落盘并 `force` 后置位；启动扫描时校验 `data.bin` 长度与位图，截断/损坏块自动作废；元数据/位图通过临时文件 rename 原子写入。
- **统计/管理 API**：`getStats().snapshot()`、`getCacheStatus(url, headers)`、`isCached(...)`、`getCacheSize()`、`clearVideo(url, headers)`、`clearAll()`、`evictNow()`、`preload(backend, url, headers, positionMs, durationMs)`、`shutdown()`。
- **智能预缓存**：默认前 30s / 后 10s；快进后只预取目标之后；快退后优先命中目标附近已有缓存（读取链路缓存优先）并向后预取；快速拖动通过 generation + 取消旧任务去抖；网络速度低于阈值或存储可用空间不足时降低/放弃预取；暂停时继续前向 15s 预取；HLS/DASH 解析清单按分片预取。

## 8. 测试结果

执行命令（JDK 17）：

```bash
export JAVA_HOME="/c/Users/hp/.jdks/jbr-17.0.14"
./gradlew :app:testJavaDebugUnitTest --tests "com.github.tvbox.osc.videocache.*" :app:assembleJavaDebug
```

结果：

- **47 个 JVM 单元测试全部通过**（0 失败 / 0 错误）：
  - `BlockCacheDataSourceTest` 12：首次播放落盘、重复播放命中、已缓存 seek 不访问网络、未缓存 seek 只拉所需块、连续快进快退数据一致性、断网后恢复、无 Range 服务器顺序缓存与冷 seek、重定向、Token 隔离与索引无明文泄漏、并发读取不重复下载、重启恢复、非整块长度尾块
  - `BlockCacheStorageTest` 6：读写/随机读、重启恢复、截断完整性校验、LRU 淘汰、活动条目保护、过期清理、清空
  - `LocalVideoProxyServerTest` 9：200、206、后缀/开放区间、416、HEAD、404、命中不访问上游、上游不支持 Range 仍对播放器返回 206、客户端断开释放资源
  - `PreloadTest` 9：时间-字节换算、30s/10s 窗口与 seek 方向/暂停/慢网规划、HLS master/media 与分片规划、DASH SegmentTemplate/SegmentTimeline 与分片规划、seek 预加载与已缓存跳过、快速 seek 去抖、HLS/DASH 预加载集成
  - `HttpRangeTest` 5、`VideoCacheKeyTest` 4、`VideoCacheEvictorTest` 2
- `:app:assembleJavaDebug` **BUILD SUCCESSFUL**，产物：`app/build/outputs/apk/java/debug/MBox_debug-java.apk`

## 9. 已知限制

1. **ExoPlayer 版本**：项目已全面迁移至 AndroidX Media3 1.11.1（`androidx.media3`），不再包含 `com.google.android.exoplayer2` 依赖或引用；缓存组件均为 Media3 官方实现。
2. **Exo `SimpleCache` 集成未在 JVM 单测中执行**：`SimpleCache` 依赖 Android `Context`/SQLite；JVM 单测覆盖了共享的 Key/预加载/统计逻辑，Exo 缓存链路通过编译与真机路径验证。
3. **Ijk 代理范围**：仅代理点播 progressive HTTP(S)（mp4/mkv/avi/webm 等及无扩展名直链）；m3u8/dash、直播、RTSP/UDP/RTP 保持原链路。HLS/DASH 的缓存与分片预取由 ExoPlayer 链路承担。
4. **时间 → 字节换算**：使用码率（若提供）或 `总长度 / 总时长` 平均码率估算并对齐分块，未解析 MP4 moov/MKV cue 索引；对恒定码率文件准确，对 VBR 文件为近似值，实际读取仍以 Range 请求和缓存命中为准。
5. **不支持 Range 的服务器**：冷 seek 需要从 0 跳过到目标位置，会消耗带宽；顺序播放时复用单连接边播边缓存。
6. **HTTPS**：由 OkHttp / Exo `DefaultHttpDataSource` 默认 TLS 栈处理；JVM 单测使用本地 HTTP 服务器，未搭建自签证书 HTTPS 测试。
7. **DRM**：不缓存任何许可证/密钥请求；仅缓存媒体字节。若 DRM 流因缓存策略异常，Exo 的 `FLAG_IGNORE_CACHE_ON_ERROR` 会回退直连；未经授权（401/403）的响应不会写入缓存。
8. **总容量上限**：Exo 由 LRU 实时限制；Ijk 由 60s 定时淘汰 + 启动清理限制，两次清理之间可能存在短暂超额。旧版本遗留的 `exo-video-cache/` 目录不会自动迁移。
9. **直播流**：不缓存、不预缓存（`PLAYER_IS_LIVE` 时关闭）。
10. **本机代理地址不进入缓存**：`VideoCacheManager.isCacheableUrl()` 会排除宿主 `RemoteServer` 的本地代理地址（`http://127.0.0.1:9978/proxy?...`、`/proxyM3u8`、`/dash/...`）以及统一缓存的本地代理地址（`/video/...`），避免缓存分块回源时反复调用源 JAR 的 `Proxy`（导致重复过滤广告、重复加载弹幕、重复弹 Toast 与播放重试）。Ijk、Exo 与预加载均使用该判定。
