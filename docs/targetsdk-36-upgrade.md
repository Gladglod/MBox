# targetSdk 36 升级记录

> 面向 Google Play 上架要求（目标平台须为 Android 16 / API 36 或更高），
> 2026-12-21 将 targetSdk 从 28 提升到 36、minSdk 提升到 29（Android 10）。
> **最终状态（2026-12-22）：存储 + edge-to-edge + 预测返回三条线全部完成并关账**，
> 详见第 9 节与 `edge-to-edge-plan.md`；四条有意保留的技术债见 `edge-to-edge-plan.md` 11.2。

## 1. 版本号

| 模块 | compileSdk | minSdk | targetSdk |
| --- | --- | --- | --- |
| app | 36（原 36） | 29（原 23） | 36（原 28） |
| player | 36（原 36） | 29（原 23） | 36（原 28） |
| quickjs | 36（原 33） | 29（原 19） | 36（原 28） |

最终 APK 的 targetSdk 只由 app 模块决定，但三个模块统一，避免 library 与 app 的 SDK 语义不一致。
quickjs 的 compileSdk 必须随 targetSdk 一起升到 36（targetSdk 不能高于 compileSdk）。

## 2. 前台服务类型（API 34 强制）

targetSdk 34+ 启动前台服务必须声明类型且调用带类型的 `startForeground`，否则抛
`MissingForegroundServiceTypeException`。

- Manifest 新增权限：`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`FOREGROUND_SERVICE_DATA_SYNC`。
- `MusicPlaybackService` / `MusicNotificationService`：`foregroundServiceType="mediaPlayback"`，
  `startForeground(..., ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)`。
- `DownloadService`：`foregroundServiceType="dataSync"`，
  `startForeground(..., ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)`。
- `DLNACastService` 继承 `AndroidUpnpServiceImpl`，非前台服务，无需声明。

## 3. 通知运行时权限（API 33 强制）

Manifest 新增 `POST_NOTIFICATIONS`。`HomeActivity.onCreate` 用系统标准 API 静默申请
（API 33+，未授权时 requestPermissions，requestCode 10086），拒绝不影响主流程。
未使用 XXPermissions——其 13.6 版本未内置该权限常量。

三处前台服务通知因此可正常显示：音乐播放、音乐通知栏控制、离线缓存下载。

## 4. 动态广播导出标志（API 33 强制）

`AudioPlayerActivity.registerNoisyReceiver()` 的
`registerReceiver(AudioManager.ACTION_AUDIO_BECOMING_NOISY)` 改为 API 33+ 带
`Context.RECEIVER_NOT_EXPORTED` 的三参数重载，低版本走两参数重载。

## 5. 包可见性（API 30 强制）

Manifest 新增 `<queries>`，用 `<intent><action>` 声明音效能力探测用到的全部 action：
`android.settings.SOUND_SETTINGS` 及 audio_compat_probes.json 中 miui / vivo / oplus /
oppo / honor 的 sound settings action。否则 targetSdk 30+ 下 `resolveActivity` 一律返回 null，
音效兼容探测恒为「未发现」。同步更新 `AndroidProbeEnvironment` 的类注释。

## 6. 分区存储（API 30 强制）— 迁私有目录 + SAF

所有应用自有文件统一迁到应用私有外部目录 `Android/data/<包名>/files`（无需任何存储权限），
与 `clan://localhost/` → `RemoteServer` 的 `/file/` 映射根保持一致。

- `FileUtils.getRootPath()` 由 `Environment.getExternalStorageDirectory()` 改为
  `getExternalFilesDir(null)`（回退 `getFilesDir()`）。这是全链路的核心根。
- 迁移到该根的文件功能：
  - `BackupDialog` 的 `tvbox_backup/` 备份/恢复/删除；
  - `JarLoader.local()` 的源 JAR 路径；
  - `LocalFileActivity` 的本地配置文件浏览根（`TVBox/` 子目录）；
  - `RemoteServer` 的 `/file/` 读取、上传、新建/删除目录、文件列表；
  - `PlayFragment` 字幕文件选择器起始路径。
- SAF 导入配置（`ModelSettingFragment` / `ApiSettingActivity` 的 `localConfigToApi`）：
  不再从 `content://` Uri 拼公共存储真实路径（分区存储下不可直读），改为
  `copyUriToLocalConfig` 把文件复制到私有根 `config/` 目录，再生成
  `clan://localhost/config/<文件名>`；`getPathFromUri` 只保留 file scheme 分支。
- 清理：所有文件移除 `Environment` import 与直接调用。

## 7. 存储遗留项清理（2026-12-21 已完成）

- **口径说明**：minSdk 为 29（即 Android 10，API level 29）。"最低 Android 10"与
  "minSdk 29"是同一约束的两种表述，从未变更。
- **Manifest 权限声明**：`READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` **已彻底移除**
  （app 与 player 两个模块的 Manifest 都清掉了，library manifest 会合并进最终 APK）。
  分区存储下文件走 `getExternalFilesDir` 私有目录、配置导入走 SAF、clan 映射私有根，
  全链路不依赖公共存储读写权限；minSdk 29 使 API ≤ 28 的旧回退路径不可达，无需保留声明。
- **4 处存储权限入口移除 SDK 分支与申请代码**：
  - `ApiSettingActivity`：`btnPermission` → `requestStoragePermission()` 只提示
    「当前系统无需存储权限」；`openLocalConfig()` 直接打开 `LocalFileActivity`。
  - `ApiDialog` / `BackupDialog`：`storagePermission` 按钮只提示，不触发权限请求。
  - `ModelSettingFragment`：`openLocalConfig()` 直接打开 `LocalFileActivity`。
  - 全项目代码中已无 `Permission.Group.STORAGE` 申请，相关 import（XXPermissions /
    Permission / OnPermissionCallback / Build）一并清理。
- 清理 `HomeActivity.initData()` 中一段只打日志的 `WRITE_EXTERNAL_STORAGE` 检查残留。

## 7b. 遗留项（已收口，2026-12-22）

- ~~**edge-to-edge / 预测返回**：targetSdk 35+ 强制边到边，全项目仍用 `SYSTEM_UI_FLAG_*`
  沉浸式方案，状态栏/导航栏行为在新系统可能异常；本轮明确不动。~~
- **状态**：已完成，见第 9 节与 `edge-to-edge-plan.md`。P0–P6 全阶段实施并通过真机验证。

## 8. 验证

- JDK 17（`/c/Users/hp/.jdks/jbr-17.0.14`），低内存参数
  `GRADLE_OPTS="-Xmx1536m -XX:+UseSerialGC"`。
- `./gradlew :app:assembleJavaDebug --no-daemon --max-workers=1 -Dorg.gradle.parallel=false`
  → BUILD SUCCESSFUL（2m45s）。
- `adb -s emulator-5554 install -r app/build/outputs/apk/java/debug/MBox_debug-java.apk` → Success。
- 按用户约定未做功能测试。

---

## 9. 三条线收口（2026-12-22）

targetSdk 36 升级衍生的三条工作线**全部完成并关账**：

| 线 | 内容 | 收口状态 |
| --- | --- | --- |
| **存储** | Manifest 移除 READ/WRITE_EXTERNAL_STORAGE；文件统一走 `FileUtils.getRootPath()`（私有外部目录）；SAF 导入先复制到私有根再生成 `clan://localhost/` URL；4 处权限按钮只提示；SQLite/配置/备份/下载全链路分区存储兼容 | 完成（见第 7 节） |
| **edge-to-edge** | P0–P3 基建与页面安全区/IME insets；P4 沉浸式 4a/4b1/4b2；P5 33 个 Dialog 全适配；四问题 overlay 时序修复（浅色图标 / 全屏隐藏 / 竖屏按钮重叠 / 播放器弹框冒系统栏） | 完成（见 `edge-to-edge-plan.md` 第 11 节） |
| **预测返回** | P6 10 个 Activity 的 `onBackPressed()` → `OnBackPressedCallback` 分发迁移；Manifest 显式 `enableOnBackInvokedCallback="true"`；BaseActivity 平台 `OnBackInvokedCallback` 单点桥接（API 33+） | 完成（见 `edge-to-edge-plan.md` 第 10、11 节） |

**验证**：JDK 17 `assembleJavaDebug` 通过、APK adb 安装；API 35 模拟器返回链路实测通过；
真机（Android 16 / API 36）返回层级 / 沉浸复原 / overlay 计数 / Dialog 返回全部验证通过。

**有意保留的四条技术债**（不影响收口，后续单独排期，详见 `edge-to-edge-plan.md` 11.2）：

1. player 模块 `VideoView` 旧 `SYSTEM_UI_FLAG_*` / `FLAG_FULLSCREEN`（红线不动 player 模块）。
2. `CutoutUtil` 刘海适配仍用第三方工具 + API 27 以下厂商反射（minSdk 29 下反射分支已不可达，可后续删）。
3. 观感回退开关 `EDGE_EDGE_VISUAL_FALLBACK`（默认 false，只回退栏色 + 兜底 padding，不关闭边到边）。
4. 预测返回系统动画被 `PRIORITY_DEFAULT` 回调抑制（需 `androidx.activity` ≥ 1.6.0 + 放行型返回重构，本轮不改 gradle）。

> **2026-12-23 后续（UI 现代化 S1a）**：`androidx.activity` 已升到 1.9.3，债 4 的「自写平台桥接」前半段已解
> （移除 `BaseActivity.registerPlatformBackCallback()`，改由 AndroidX 内建桥接接管），仅剩「拦截型返回改放行型以播放系统动画」
> 未做。详见 `docs/design-system.md` S1a 实施记录与 `docs/edge-to-edge-plan.md` 11.2 债 4。

至此，targetSdk 36 升级的存储 + edge-to-edge + 预测返回三条线全部收口，无阻断性遗留。
