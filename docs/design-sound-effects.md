# 音乐模块 · 音效系统设计与实现说明

> 与 `design-music.md` 并列。`design-music.md` 第九节「音效」占位入口由本文交付。
> 音效只作用于音乐播放链路（`AudioPlayerActivity` 的那一个 `ExoPlayer`），不进入视频播放器。

## 一、定位与边界

音效系统分五层，逐层暴露：

| 层 | 解决的问题 | 默认可见性 |
| --- | --- | --- |
| 预设层 | 「不想知道 250Hz 是什么，只想低音多一点」 | 一级入口直接可见 |
| 调节层 | 进阶用户要自己动手（EQ / 低音 / 混响 / 消音） | 二级面板 |
| 空间层 | 耳机听感疲劳、声场窄 | 二级面板，交叉馈送默认温和开启 |
| 响度层 | 「为什么有的歌大声有的歌小声」 | 默认开启，不暴露细节 |
| 设备适配层 | 同一套设置在不同输出下都听得下去 | 默认开启，可关 |

四条硬边界：

1. **全部效果自研，不调 `android.media.audiofx.*`**。理由见第二节。
2. **不改变用户对系统音量的控制权**。`player.setVolume()` 恒为 1，所有增益（响度、淡入淡出、切歌斜坡）都在 DSP 链里做。
3. **不改动视频链路**。音效的 `RenderersFactory` 只在 `initPlayer()` 里给音乐实例，视频走 `player` 模块自己的 `ExoPlayer`。
4. **不跟系统音效抢音色**。新机型普遍自带 Dolby / DTS / 空间音频，这类处理挂在系统链路下游，
   我们既压不过也不该压——软件音效可以整体让位，见 5.6。

## 二、为什么不用系统 AudioEffect

| 维度 | `android.media.audiofx.Equalizer` | 自研 `AudioProcessor` |
| --- | --- | --- |
| 段数 | 通常 5 段，且中心频率由设备决定 | 任意，固定 ISO 10 段 |
| Q 值 | 不可调 | 每段可调（参数 EQ 的前提） |
| 串联顺序 | 由厂商音效框架决定，App 无法控制 | 完全可控，见第四节 |
| 与其他 App / 系统音效 | 抢 audio session，常被 Dolby / 厂商音效顶掉 | 互不干扰 |
| 蓝牙 offload | 直通模式下整条链路被绕过，效果静默失效 | 显式关闭 offload，行为确定 |
| 跨机型一致性 | 每台机器听起来都不一样 | 一致 |
| 限幅器 | 无 | 自研前瞻限幅 |

结论：`audiofx` 只适合做「系统级调音」这种一次性、弱一致性的场景，撑不起本设计要求的 10 段 EQ、虚拟低音、交叉馈送与真峰限幅。

## 三、管线接入点

ExoPlayer 2.19.1（`player/build.gradle`）暴露了两个足够的扩展点，已用 `javap` 确认签名：

```
DefaultRenderersFactory#buildAudioSink(Context, boolean enableFloatOutput,
                                       boolean enableAudioTrackPlaybackParams,
                                       boolean enableAudioOffload)
DefaultAudioSink.Builder#setAudioProcessorChain(AudioProcessorChain)
                     #setEnableFloatOutput(boolean)
                     #setOffloadMode(int)
```

新增 `music/dsp/SoundEffectRenderersFactory`：

```java
@Override
protected AudioSink buildAudioSink(Context context, boolean enableFloatOutput,
                                   boolean enableAudioTrackPlaybackParams, boolean enableAudioOffload) {
    return new DefaultAudioSink.Builder(context)
            .setAudioProcessorChain(
                    new DefaultAudioSink.DefaultAudioProcessorChain(engine.processors()))
            .setEnableFloatOutput(false)                     // 见下面第 3 条，开了反而会跳过整条链
            .setOffloadMode(DefaultAudioSink.OFFLOAD_MODE_DISABLED)  // offload 会绕过效果链
            .build();
}
```

四个必须注意的点：

1. **必须用 `setAudioProcessorChain` 而不是 `setAudioProcessors`**。后者会丢掉 ExoPlayer 默认的静音跳过与首尾裁剪，行为变化是隐性回归。正确做法是用 `DefaultAudioSink.DefaultAudioProcessorChain` 包一层，由它带上默认 processor。
2. **关闭 offload 会增加一点功耗**。蓝牙与部分机型默认会走直通，此时效果链静默失效——对音效功能来说这是不可接受的静默失败，宁可多耗一点电。
3. **不能开浮点输出**（`setEnableFloatOutput(true)` 是个坑）。2.19.1 的 `DefaultAudioSink.configure` 里：

   ```java
   if (shouldUseFloatOutput(pcmEncoding)) {          // 开了浮点 && 音源是高解析度 PCM
     pipelineProcessors.addAll(toFloatPcmAvailableAudioProcessors);   // 只有内置 ToFloat
   } else {
     pipelineProcessors.addAll(toIntPcmAvailableAudioProcessors);
     pipelineProcessors.add(audioProcessorChain.getAudioProcessors());  // 自定义链只在这条分支
   }
   ```

   `shouldUseFloatOutput = enableFloatOutput && isEncodingHighResolutionPcm()`，而本模块有 `flac24bit` 音质选项。也就是说**一旦 24bit 音源走浮点分支，整条自研链会被静默跳过**——用户会觉得「音效没反应」，且没有任何报错。关掉浮点输出后所有音源统一走 `ToInt16 + channelMapping + trimming + 自研链`；processor 内部仍按 float 逐采样运算，只是处理器之间传 16bit，量化噪声在 -96dB 以下，配合末端限幅不会削波。
4. **`configure()` 要同时兼容 `C.ENCODING_PCM_16BIT` 与 `C.ENCODING_PCM_FLOAT`**。虽然当前只走 16bit，但浮点转换在 sink 内部的位置不是契约，processor 自己判一次编码、必要时内部转 float，比假设位置可靠。

`AudioProcessor` 基类用 `BaseAudioProcessor`，每个 processor 持有固定内部缓冲，`getOutput()` 返回它——**绝不在 `queueInput()` 里分配内存**。

## 四、DSP 链顺序

```
解码
 → float 化
 → 静音跳过 / 首尾裁剪（ExoPlayer 原生，保留）
 → 响度增益（含切歌斜坡与淡入淡出）
 → 设备保护高通（外放路径）
 → 10 段 EQ（图形 / 参数同一内核）
 → 低音增强（虚拟低音）
 → 人声消除（mid/side 中置衰减）
 → 立体声处理（展宽 → 交叉馈送）
 → 混响
 → 前瞻限幅（末端安全网）
 → 输出
```

相对原始设计的四处调整，都是听感或可行性问题：

| 调整 | 原因 |
| --- | --- |
| 人声消除移到立体声处理**之前** | 展宽会把已消除的中置能量重新散回两侧，消音效果打对折 |
| 淡入淡出并入响度增益 | 现在 `fadeIn/fadeOutThen` 用 `ValueAnimator` 动 `player.setVolume()`，与响度增益、切歌斜坡在同一个旋钮上叠加会出爆音 |
| 高通放在 EQ **之前** | 先砍掉扬声器放不出来的超低频，EQ 的低频提升才不会把功率全烧在无效频段上 |
| 限幅恒在末端且不可关 | EQ、低音、响度提升都可能越过 0 dBFS，它是唯一的安全网 |

链上节点按职责分两组，这个分组是「系统音效接管」能干净实现的前提：

| 分组 | 节点 | 系统接管时 |
| --- | --- | --- |
| 音色段 | 设备高通、EQ、低音增强、人声消除、展宽、交叉馈送、混响 | **整体旁通** |
| 电平段 | 响度增益、增益平滑、前瞻限幅 | **保留** |

旁通是音色段的**一个总开关**（快照里的 `toneBypass` 位，20ms 交叉渐变），不是逐个关七个 processor。
逐关会有七次独立渐变叠加，既难对齐也难保证无咔嗒。电平段保留的理由：响度匹配只改电平不改音色，
系统音效不会替你做这件事；限幅则是系统增强之后的最后一道保护——系统音效把信号推上去，削波仍然要在这里拦。

## 五、各层落地方式

### 5.1 预设层

两条预设线并存：场景预设 5 条（通勤/外放、运动、睡前/放松、专注/工作、Live 氛围），设备基线 4 条（外放、有线、蓝牙、USB/DAC）。

设备基线不是「预设」，是**选中场景预设后再叠加的修正层**：外放叠高通 + 中频补偿、蓝牙降增强上限、USB 尽量直通。用户看到的仍是「场景预设」，设备修正对他不可见但可在二级面板查看。

- 参数斜坡：预设切换 80ms 指数交叉渐变（落在 50–150ms 区间内），避免跳变咔嗒声。
- 存储：`music_effect_presets` 存 JSON 数组，字段 `id / name / category(scene|device|custom) / deviceTags / params / modified`。
- 用户改过预设后**不覆盖原预设**，只置 `modified=true` 并在 UI 上显示「已修改」，另存为自定义预设才写新条目。
- 导入导出（JSON，SAF `ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`）放第二阶段。

### 5.2 调节层

**均衡器**：图形与参数共用一套 biquad 内核，只是 UI 暴露的参数不同。

- 10 段 ISO 中心频率：31 / 62 / 125 / 250 / 500 / 1k / 2k / 4k / 8k / 16k Hz，peaking，Q = 1.41（一倍频程）。
- 图形模式增益范围 ±12 dB；参数模式 ±15 dB，且频率与 Q 可改。
- 默认图形视图；面板内「切换到参数模式」进入精细视图，不新增页面。
- 曲线与推子自绘（`EffectEqView`），比 10 个旋转 `SeekBar` 稳，也和项目里 `StatsTrendView` 等自绘 View 的风格一致。

**低音增强**：用虚拟低音而不是硬推 100Hz 以下。

- 提取 60–120Hz → 全波整流 → 带通 100–240Hz（二、三次谐波区）→ 按强度混回干声。
- 强度 0–100% 映射到等效 0–6 dB；**外放路径上限 30%，蓝牙 60%，有线 / USB 100%**。
- 外放默认 0（不启用）。小尺寸扬声器上硬推低频只会换来失真和功耗。

**混响**：Schroeder 结构，4 comb（29.7 / 37.1 / 41.1 / 43.7 ms）+ 2 allpass（5.0 / 1.7 ms），decay 0.3–0.8s，mix 0–15%。默认关闭，只作「空间感微调」，不做 KTV 效果。

**人声消除**：mid/side 中置衰减，强度四档（关 / 25% / 50% / 100%），不是二值开关。100% 档为纯伴奏。UI 常驻一行提示「效果因曲目而异：对真立体声录音效果有限」。

### 5.3 空间层

**交叉馈送**（本阶段就做，收益最高）：

- BS2B 近似：一阶低通 700Hz、对侧延迟 260µs、馈送衰减三档（轻 4.5dB / 标准 3.0dB / 强 1.5dB）。
- 默认「轻」，与 `design-music.md` 里「温和档默认开启」一致。
- 智能旁通：`AudioCapabilities.getMaxChannelCount() > 2` 或曲目元数据表明是多声道 / 空间音频时自动禁用，避免破坏创作者意图。
- 强度用 0–100% 滑块 + 三档快捷位，可视化明确。

**立体声展宽**：mid/side 的 side 增益，范围 0–30%（对应 side ×1.0–1.3）。超过 20% 时在滑块下方提示「可能影响人声结实度」。

**HRTF**：第三阶段。需要 HRIR 数据集 + 低延迟卷积，APK 体积与算力成本都高，且只对耳机有意义。资源有限时优先把交叉馈送做扎实。

### 5.4 响度层（两段式）

流媒体曲目没有本地文件，无法「扫描曲库预计算 LUFS」，所以分两段：

| 阶段 | 行为 |
| --- | --- |
| 首次播放 | 目标电平按 -16 LUFS，但无测量值，**不做增益调整** |
| 播放中 | 滚动测量：K 加权（38Hz 高通 + 1.5kHz +4dB 高架）→ 400ms 块 / 100ms 跳 → 3s 窗求均值，收敛后写入缓存 |
| 二次播放起 | 直接读缓存做增益，不再测量 |

- 缓存键 `source:songId`，值存 0.1 LU 精度的整数，落在 `music_loudness`。
- 本地文件优先读 ReplayGain / ID3 标签，没有标签才走滚动测量。
- 精度取舍：不做绝对门限（-70 LUFS）与相对门限（-10 LU）的完整 gating，音乐内容误差约 ±0.5 LU，对「大小声拉平」这个目标足够。
- 目标电平可调：-18 / -16 / -14 LUFS，默认 -16。

**真峰限幅**：前瞻 5ms、ceiling -1.0 dBTP、release 80ms。真峰检测用 2 倍过采样线性插值估算，比 4 倍省一半算力，误差在 0.3dB 内，对 -1dBTP 的余量够用。默认开启且**不暴露给普通用户**，只在二级面板显示「保护中」。

**增益平滑**：响度增益变化 150ms 指数斜坡；切歌 200ms；暂停淡出 240ms、播放淡入 320ms（沿用现有手感），全部落在 DSP 增益节点，不再动 `player.setVolume()`。

### 5.5 设备适配层

输出路由检测（项目里已有 `ACTION_AUDIO_BECOMING_NOISY` 的接收器，在此基础上扩）：

```
AudioManager.getDevices(GET_DEVICES_OUTPUTS) 首次判定
  + AudioDeviceCallback 监听插拔
  + ACTION_AUDIO_BECOMING_NOISY 兜底
→ OutputRoute { SPEAKER, WIRED, BLUETOOTH, USB }
```

- 每个路由独立保存音效状态（预设 id + 参数快照 + 开关），切设备时 150ms 内恢复对应配置。
- 「按设备记忆」默认开启，可在设置里关闭；关闭后全局共用一份状态。
- 外放保护：高通截止 60–120Hz，按 `AudioDeviceInfo` 报告的采样率与声道能力给默认值，用户可手动选。用户在该频段大幅提升时给温和提示，不拦截。
- 车载噪声补偿不在本阶段：需要车速或麦克风输入，属于第三阶段，且只在产品明确覆盖车载时才做。

### 5.6 系统音效接管

新机型普遍自带 Dolby Atmos、DTS、索尼 360、小米/OPPO 的空间音频，这类处理挂在系统链路下游，
音色往往比软件 EQ 更贴合该机扬声器或耳机。所以音效面板要有**让位**的能力，而不是默认抢着处理。

**三档模式**（`music_effect_options` 的 `system_effect_mode`）：

| 模式 | 行为 | 默认 |
| --- | --- | --- |
| 自动 | 检测到系统空间音频已启用时，音色段整体旁通；检测不到就正常处理 | ✓ |
| 始终用软件音效 | 忽略系统信号，音色段全开（用户明确要自己的调音） | |
| 始终由系统处理 | 音色段常关，直通，面板置灰 | |

**检测手段与可靠性**——只有第一项够格做自动旁通的依据：

| 信号 | 接口 | 可靠性 |
| --- | --- | --- |
| 系统空间音频开关 | API 32+ `AudioManager.getSpatializer().isAvailable() / isEnabled()` | 可靠，唯一明确的「系统已接管」信号 |
| 曲目元数据 | `Format.sampleMimeType` 为 `AUDIO_E_AC3_JOC`（Atmos）、`AUDIO_AC3`、`AUDIO_DTS` | 只说明内容是多声道，不作自动旁通（立体声也能被上混），仅提示 |
| 设备声道能力 | `AudioCapabilities.getMaxChannelCount() > 2` | 作交叉馈送智能旁通的依据，不作接管依据 |
| 效果类型枚举 | `AudioEffect.queryEffects()`（API 34 起 deprecated） | 只能列出可用效果类型，拿不到「当前启用」，厂商 UUID 还得逐个认；最多作提示 |
| 厂商 SDK | 无公开接口 | 不做 |

**交互**：

- 二级页顶部一行「音频处理」，显示当前模式与来源，例如「系统音效已接管 · 空间音频」；
  右侧一个「仍使用软件音效」按钮，一键切到「始终用软件音效」，不弹确认框。
- 接管时音色段控件**置灰但保留数值**，不做清零。切回软件处理立刻恢复，用户不会觉得设置丢了。
- 一级抽屉的预设卡片加「系统接管中」角标；音效按钮的小圆点在接管期间不亮（当前没有软件音效在生效）。
- 切换模式只翻快照里的 `toneBypass`，20ms 交叉渐变，**不重建播放器、不打断播放**。

**两个实现约束**：

1. 我们的链在 `AudioTrack` 之前，系统效果在 `AudioFlinger` 之后，物理上可以共存。
   「接管」是软件让位，不是抢占，所以不会出现两套效果互相顶掉的竞争。
2. `setOffloadMode` 是 `DefaultAudioSink.Builder` 的构造参数，运行期改不了。部分厂商音效
   （尤其蓝牙 Dolby）只在直通路径生效，此时软件链与系统效果二者只能取一。MVP 保持
   offload 关闭以换取链路可控，若实测某机型必须直通才生效，需要重建 `ExoPlayer`
   （存进度与队列、seek 回来）——记为已知限制，不在 MVP 做。

接管期间链上只剩增益与限幅，CPU 占用接近 0，顺带省电。

**版本门槛**：本模块 `compileSdkVersion 33` / `minSdkVersion 19`。`Spatializer` 是 API 32 新增，
调用必须包在 `Build.VERSION.SDK_INT >= 32` 里（compileSdk 33 够用，不需要升 SDK）；API 34 才有
按 `AudioAttributes` 查询的重载，低于 34 用无参 `getSpatializer()`。minSdk 19 的老机器上这条路
直接走「始终用软件音效」，不做探测，也不弹提示。

## 六、参数与线程模型

音频回调里不允许分配内存、不允许加锁、不允许做三角函数。做法：

1. UI 线程把新参数算成**不可变快照** `EffectParams`（含已算好的 biquad 系数数组、各段增益线性值、延迟线长度），用 `AtomicReference` 发布，带自增 `version`。
2. 音频线程每个 buffer 开头 `get()` 一次引用，`version` 变了才更新内部系数与目标增益；否则只做乘加。
3. 增益、mix、强度这类连续量不直接跳变，在音频线程内按采样点做指数逼近（时间常数对应第五节的斜坡时长）。
4. 旁通与接管共用快照里的 `toneBypass` 位：为真时音色段整体跳过，**响度增益与限幅保留**。A/B 旁通按钮和系统接管写的是同一位，因此两者不会互相覆盖出意外状态。

## 七、性能与降级

- 48kHz 立体声下，10 段 biquad + 混响 6 条延迟线 + 限幅约每样本 150 次浮点乘加，中端机占用 < 3%，可接受。
- 降级策略（按 `Runtime.availableProcessors()` 与 API 级别判断）：
  - 低端机：混响强制关、交叉馈送降为单级低通、HRTF 不启用。
  - 同时启用的重效果（混响 / 交叉馈送 / 低音增强 / HRTF）上限 4 个，超出时给提示而非静默丢弃。
- 所有 processor 的缓冲在 `configure()` 时一次性分配，采样率或声道数变化才重建。

## 八、交互与入口

三级入口，与设计一致：

| 级别 | 位置 | 内容 |
| --- | --- | --- |
| 一级 | 歌曲详情抽屉 `btnPlayerTrackEffect` → 底部抽屉 `music_effect_sheet.xml` | 预设横滑卡片 + 低音/高音双滑块 + 旁通按钮 |
| 二级 | `PAGE_EFFECT`（新增，值 19）→ `music_effect_page.xml` | 顶部音频处理状态条 + 预设 / EQ / 增强 / 空间 / 响度分区 |
| 三级 | 二级页内切换 | 参数 EQ 精细视图、HRTF 个性化 |

- **A/B 旁通**：常驻按钮，按住临时跳过用户效果（保留响度与限幅），松开恢复。切换发生在同一条播放流上，不重新 prepare，因此是「同一时间点即时对比」。实现上是快照里 `toneBypass` 位翻转 + 20ms 交叉渐变，不是开关链路。
- **状态可见性**：音效按钮右上角小圆点，条件为「当前路由生效的预设不是设备默认值」，且系统接管期间不亮。接管与直通的状态条见 5.6；USB 独占 / 直通模式下同样在二级页顶部提示软件音效不生效。
- **预设卡片**显示参数摘要，长按出「另存为自定义 / 恢复默认」。

## 九、持久化

| SharedPreferences | 内容 |
| --- | --- |
| `music_effect_route_state` | 四个输出路由各自的 `{presetId, params, enabled}` |
| `music_effect_presets` | 自定义预设与「已修改」覆盖层（JSON 数组） |
| `music_effect_options` | 按设备记忆、限幅、响度匹配、目标电平、交叉馈送默认档、`system_effect_mode`（auto / software / system） |
| `music_loudness` | 曲目 LUFS 缓存（`source:songId` → 0.1LU 整数） |

`design-music.md` 第七节持久化表需同步补这四行。

## 十、文件清单

新增：

| 文件 | 职责 | 状态 |
| --- | --- | --- |
| `music/dsp/SoundEffectEngine.java` | 链的持有者：快照发布、开关、按路由切换、测量回调 | 已实现 |
| `music/dsp/SoundEffectRenderersFactory.java` | 覆写 `buildAudioSink`，接入效果链 | 已实现 |
| `music/dsp/EffectParams.java` | 不可变参数快照（含预算好的 biquad 系数） | 已实现 |
| `music/dsp/Biquad.java` | 系数计算（peaking / highpass / highshelf），无状态 | 已实现 |
| `music/dsp/PcmProcessor.java` | processor 公共外壳：16bit / float 两种 PCM 的搬运 | 已实现 |
| `music/dsp/ToneMix.java` | 音色段总旁通的干湿渐变 | 已实现 |
| `music/dsp/GainProcessor.java` | 预增益、响度增益、淡入淡出、切歌斜坡 | 已实现 |
| `music/dsp/HighPassProcessor.java` | 设备保护高通 | 已实现 |
| `music/dsp/EqProcessor.java` | 10 段 EQ（图形 / 参数共用） | 已实现（图形） |
| `music/dsp/LimiterProcessor.java` | 前瞻真峰限幅 | 已实现 |
| `music/dsp/LoudnessMeterProcessor.java` | K 加权 + 3s 窗能量，输出均方值 | 已实现 |
| `music/dsp/VirtualBassProcessor.java` | 谐波生成式低音增强 | 第二阶段 |
| `music/dsp/CenterCancelProcessor.java` | mid/side 中置衰减 | 第二阶段 |
| `music/dsp/StereoProcessor.java` | 展宽 + 交叉馈送 | 第二阶段 |
| `music/dsp/ReverbProcessor.java` | Schroeder 混响 | 第二阶段 |
| `music/dsp/SoundPreset.java` / `SoundPresetStore.java` | 预设模型、内置预设、设备基线、按路由 JSON 存取 | 已实现 |
| `music/dsp/OutputRoute.java` | 输出路径检测 | 已实现 |
| `music/dsp/SystemEffectDetector.java` | 系统空间音频探测 | 已实现（Spatializer） |
| `res/layout/music_effect_sheet.xml` | 一级抽屉 | 已实现 |
| `res/layout/music_effect_page.xml` | 二级面板 | 已实现 |
| `res/layout/item_effect_preset.xml` | 预设卡片 | 已实现 |
| `ui/widget/EffectEqView.java` | EQ 曲线 + 10 段推子自绘 | 已实现 |

改动：

| 文件 | 改动 |
| --- | --- |
| `ui/activity/music/AudioPlayerActivity.java`、同包 `MusicEffectController.java` | 主类 `initPlayer()` 换 `RenderersFactory`、保留 `PAGE_EFFECT = 19` 与路由、淡入淡出 DSP 增益；`MusicEffectController` 承载音效面板、滑杆/音效页绑定、预设与音效抽屉 |
| `res/values/strings.xml` | 音效相关文案（含「效果因曲目而异」「系统音效已接管」「仍使用软件音效」） |
| `res/values/colors.xml` / `dimens.xml` | EQ 推子与曲线色，沿用 `ui_accent` #4DC997 |
| `docs/design-music.md` | 1.3 路由表加 `PAGE_EFFECT`、第七节持久化表、第九节移除「音效」占位、迭代记录 |

## 十一、分阶段实施

| 阶段 | 内容 | 验收 |
| --- | --- | --- |
| MVP | 管线接入 + 10 段图形 EQ + 5 场景预设 + 4 设备基线 + 响度匹配（两段式）+ 真峰限幅 + 增益斜坡 + 按设备记忆 + 系统音效接管三档（`Spatializer` 检测 + 状态条）+ 一级抽屉 + 二级面板 | 切预设无可闻咔嗒；插拔耳机自动换配置；不同曲目响度接近；EQ 拉满不破音；开着系统空间音频时软件音效自动让位且一键可夺回 |
| 第二阶段 | 参数 EQ 模式 + 低音增强 + 交叉馈送 + A/B 旁通 + 预设导入导出 + 接管检测增强（`queryEffects` 厂商识别、曲目元数据提示） | 交叉馈送三档可闻且不糊；旁通无间隙；导入导出往返一致 |
| 第三阶段 | HRTF 空间音频 + 车载噪声补偿 + 系统音效桥接（`getAudioSessionId()` 挂载 session 级 effect） | 按场景需求再评估 |

顺序理由：MVP 全是「用户立刻觉得有用」的功能，且没有一项依赖外部数据或算力假设；第二阶段的低音增强与交叉馈送才是差异化；HRTF 是成本最高、收益最窄的一项，必须后置。

## 十二、已知限制

- 关闭 offload 后蓝牙功耗略高于直通，属可接受代价。
- 系统音效接管只在 API 32+ 有可靠信号（`Spatializer`）；更低版本只能靠曲目元数据提示，不敢自动旁通，误判会让用户以为音效坏了。
- `AudioEffect.queryEffects()` 自 API 34 起 deprecated，且只能枚举效果类型、拿不到启用状态，厂商 UUID 需逐个适配；不把 Dolby / DTS 的识别做成硬依赖。
- 部分厂商音效只在 offload 直通路径生效，与软件链互斥。要做到「两者都能选」需在切换时重建 `ExoPlayer`，MVP 不做，界面上如实提示二选一。
- 响度匹配首次播放不生效，缓存建立后才有拉平效果；冷启动听单曲时可能察觉不到。
- 人声消除对真立体声录音效果有限，只有「人声硬居中」的混音才干净。
- 蓝牙 codec 的实际能力无法从 `AudioDeviceInfo` 拿到全部信息，设备基线只能给保守修正。
- 音效只在音乐链路生效，视频播放器不加，两者音频会话互不影响。

## 十三、构建验证

```bash
export JAVA_HOME="/c/Users/hp/.jdks/jbr-17.0.14"
./gradlew :app:assembleJavaDebug
```

必须 JDK 17（JDK 25 会导致 D8/R8 崩溃）。音乐模块不要求补单元测试；
DSP 部分建议在 `SoundEffectEngine` 里留一个 `debugSelfTest()`，用合成正弦扫频验证
各段增益与限幅阈值，只在 debug 构建下由设置页长按触发，不进正式交互。

## 十四、实施记录（2026-12-13 · 第一阶段）

按第十一节 MVP 落地，`./gradlew :app:assembleJavaDebug` 通过。

**链上实际顺序**（第一阶段的四条）：

```
解码 → 浮点化 → 静音跳过/裁剪 → 响度测量（只读） → 预增益 × 响度增益 × 淡入淡出
     → 外放高通 → 10 段 EQ → 前瞻真峰限幅 → 输出
```

- 响度测量放在增益之前，测的是「内容本身的响度」；如果放在之后，自己的增益会把测量值污染成闭环。
- 高通与 EQ 共用一个 `toneBypass` 干湿渐变（`ToneMix`，20ms），所以旁通只有一次斜坡。
- 限幅器的 5ms 前瞻是恒定延迟，flush 时清空延迟线，不引入漂移。

**与设计稿的三处落地差异**：

| 设计稿 | 实际 | 原因 |
| --- | --- | --- |
| 二级页分「预设 / EQ / 增强 / 空间 / 响度」 | 预设 / EQ / 响度 / 音频处理 / 输出设备 | 增强与空间属于第二阶段，先不占位，避免出现点不动的区块 |
| 一级抽屉只放「预设 + 双滑块 + 旁通」 | 另加一个「完整面板」按钮 | 抽屉是临时弹窗，没有二级入口的话用户找不到 `PAGE_EFFECT` |
| 快捷双滑块是独立的低音/高音参数 | 直接写 31/62/125Hz 与 4k/8k/16k 三段的增益 | 少一套并行参数，面板上看到的就是真实生效的值；代价是这三段的独立设置会被整组覆盖 |

还有一处判断被代码推翻：原设计写「开浮点输出避免 16bit 中途削波」，实际读 2.19.1 的
`DefaultAudioSink.configure` 后发现开浮点会让高解析度音源走另一条只含内置 ToFloat 的分支，
自研链整条被跳过。改为关浮点输出 + 末端限幅兜底，详见第三节第 3 条。

**自测顺序（第一阶段）**：

1. 不插耳机、预设「直通」：确认没有异常染色，说明链是透明的。
2. 切「通勤 / 外放」：应听到中频人声更靠前、低频略收（100Hz 高通在起作用）。
3. 插耳机：当前输出变成「有线耳机」，高通回到 0，声音应明显变干净。
4. EQ 把 62Hz 推到 +12：不应破音，限幅器会把峰值压住。
5. 同专辑内切歌：音量不应突然变大变小（响度匹配第一遍不生效，第二遍起生效）。
6. 系统设置里打开空间音频：音效页顶部出现「系统音效已接管」，点「仍使用软件音效」可夺回。

## 十五、第二阶段设计

第一阶段（预设 / 图形 EQ / 响度 / 限幅 / 设备记忆 / 系统让位）已经落地。这一阶段补三块：
**专业能力**（参数 EQ、低音增强、混响、人声消除）、**空间处理**（展宽、交叉馈送）、
**预设的可携带性**（另存为、导入导出）。完成后第五节 5.2–5.3 才算真正兑现。

### 15.1 参数 EQ

**数据模型**：`SoundPreset` 增加 `eqFreq[10]`、`eqQ[10]`，`null` 表示沿用 ISO 中心频率与 Q=1.41。
老预设（第一阶段存的 JSON）没有这两个字段，解析时按默认值补齐，不需要版本号也能读。

**取值范围**：频率 20–20000Hz（引擎侧再夹到 `fs*0.45`）、Q 0.3–8、增益 ±15dB（图形模式仍限 ±12）。

**图形与参数不是两套数据**：共用同一个 `eqFreq/eqQ/eqGain` 三数组，图形模式只锁住频率与 Q 的编辑，
不重置它们。这样用户从参数模式切回图形模式再切回去，频率不会被清掉。

**关键实现点：曲线横坐标必须改对数**。第一阶段的 `EffectEqView` 把 10 段等分排在横轴上，
因为 ISO 频率近似等比；一旦用户把某段改成 2500Hz，等分就会画错位置。改成：

```
x(i) = width * log(f(i)/20) / log(20000/20)
```

推子命中判定也用同一公式反解。ISO 中心频率在这套坐标下几乎等距，所以图形模式的观感不变。

**交互**：EQ 分区右上角一个「精细」开关；进入后点选频段（`EffectEqView` 已回报 band），
下方展开「频率 / Q」两个滑块，当前增益仍用拖动推子改。切走页面不退出精细模式，下次进来还在。

### 15.2 低音增强（虚拟低音）

不做「把 100Hz 以下推上去」，那在小扬声器上只会换来失真和功耗。用谐波生成：

```
xl = LP(x, 120Hz, Q=0.707)          // 只取低频包络
h  = BP(|xl|, 80–300Hz)             // 全波整流后取二、三次谐波，25Hz 高通去直流
h' = delay(h, 0.6ms)                // 对齐 LP 的群延迟，减少与干声抵消
out = x + strength * g * h'
```

- `strength` 0–100%，`g` 归一到等效 +6dB 的感知量，不是真加 6dB 能量。
- 路由上限沿用第一阶段约定：外放 30%、蓝牙 60%、有线 / USB 100%，外放默认 0。
- 预设里只有「运动」带 0.2，其它默认关。
- 叠加后峰值大约抬高 3dB，交给末端限幅——这正是限幅器存在的意义。
- 真机调参重点：`g` 太大在手机外放上会变成"嗡嗡的中频"，宁小勿大。

### 15.3 立体声处理（展宽 → 交叉馈送）

**顺序不能反**：先展宽再交叉馈送。反过来的话，交叉馈送混进来的对侧信号会被展宽再放大一次，
声场会散得没有边界。

**展宽**：M/S 域，`S' = S × (1 + width)`，`width` 0–30%，超过 20% 在滑块下方提示
「可能影响人声结实度」。单声道内容 S≈0，天然无副作用。

**交叉馈送**（BS2B 近似）：

```
L→R: LP(L, 700Hz, 一阶) → delay 260µs → ×(-g) → 加到 R
R→L: 同理反向
```

- `g` 三档：轻 0.60（≈-4.5dB）/ 标准 0.71（≈-3dB）/ 强 0.84（≈-1.5dB），默认「轻」。
- 另给 0–100% 滑块做连续强度，三档只是滑块的快捷位。
- **智能旁通必须做**：通过 `AnalyticsListener.onAudioInputFormatChanged` 拿 `Format.channelCount > 2`，
  或 `sampleMimeType` 为 `AUDIO_E_AC3_JOC` / `AUDIO_AC3` / `AUDIO_DTS` 时自动关闭。
  系统空间音频已经在做外化，再叠一层交叉馈送会双重外化，听感更假。
- 延迟用环形缓冲，260µs @48k ≈ 13 个采样，按采样率现算。

### 15.4 人声消除

放在立体声处理**之前**（第一阶段已定的链序），用 mid/side 的带限衰减，而不是整段 mid 全砍：

```
mid  = (L + R) / 2
band = BP(mid, 200–4000Hz)
L' = L - k × band,  R' = R - k × band
```

- `k` 四档：关 / 25% / 50% / 100%（100% 为纯伴奏）。
- 只砍中置的人声频段，保留低频与高频，避免整首歌变薄。
- 单声道源（L≈R）在 100% 档会把 200–4kHz 全消，页面常驻提示「效果因曲目而异」；
  检测到 `channelCount == 1` 时额外提示「该曲目是单声道，消除效果会很强」。

### 15.5 混响

Schroeder：4 个 comb（29.7 / 37.1 / 41.1 / 43.7ms）+ 2 个 allpass（5.0 / 1.7ms），
comb 反馈系数 `g = 10^(-3d/decay)`，`d` 为该 comb 延迟秒数。

- `decay` 0.3–0.8s，`mix` 0–15%，**硬上限 15%**，超过就糊成 KTV。
- 左右声道延迟差 0.3ms，避免完全相关导致的居中堆积。
- 放在交叉馈送之后（第一阶段已定），否则尾音会被串到另一只耳朵，空间感很怪。
- 默认关闭；「Live 氛围」预设带 mix 8% / decay 0.5s。

### 15.6 A/B 旁通补完

第一阶段已经在抽屉里做了按住旁通，这一阶段补两件事：

1. 二级页顶部也放一个常驻旁通按钮，与抽屉共用 `toneBypass` 位。
2. 旁通范围扩到本阶段新增的全部音色 processor（低音、展宽、交叉馈送、消音、混响），
   仍然**不旁通**响度增益、增益平滑、限幅。
3. 旁通期间页面顶部显示「旁通中」，松手即消失——否则用户会以为设置丢了。

### 15.7 预设另存为与导入导出

**另存为**：预设卡片长按 → 抽屉「另存为自定义 / 恢复默认」。
另存为生成 `id = custom_<时间戳>`，`name` 让用户输入（复用 `music_new_playlist_hint` 那套输入框）。

**导出格式**：

```json
{ "schema": 1, "app": "MBox", "exportedAt": 1765600000000,
  "presets": [ { "id": "...", "name": "...", "eq": [...], "eqFreq": [...], "eqQ": [...],
                 "highPass": 90, "preamp": -1.5, "bass": 0.2, "width": 0.1,
                 "crossfeed": 0.71, "centerCancel": 0, "reverbMix": 0, "reverbDecay": 0.5 } ],
  "routes": { "speaker": {...}, "wired": {...}, "bt": {...}, "usb": {...} } }
```

**导入**：按 `id` 合并，冲突时生成 `id_copy_N`；所有数值按 15.1 的范围夹紧；
未知字段忽略，缺字段取默认值。文件上限 256KB，超了直接拒绝，防止拿超大 JSON 拖死 UI 线程。

**入口**：预设区右上「管理」→ 抽屉：另存为 / 恢复默认 / 导出 / 导入。
SAF 用 `ACTION_CREATE_DOCUMENT` 与 `ACTION_OPEN_DOCUMENT`，MIME `application/json`，
读写走 `ContentResolver.openInputStream/openOutputStream`，不申请存储权限。

### 15.8 接管检测增强

- `AnalyticsListener.onAudioInputFormatChanged` 抓 `Format`：
  `channelCount > 2` → 提示「当前内容为多声道」；`AUDIO_E_AC3_JOC` → 提示「杜比全景声内容」。
- `AudioEffect.queryEffects()` 扫 `EffectDescriptor.name/uuid` 关键字（dolby / dts / atmos / harman / bose / xperia），
  只用来把状态条文案写得更具体，**不参与自动旁通判断**。
- 自动旁通的判据仍然只有 `Spatializer.isEnabled()` 一条，保持第一阶段的口径。

### 15.9 数据模型与迁移

| 位置 | 变更 |
| --- | --- |
| `SoundPreset` | 加 `eqFreq[10]`、`eqQ[10]`、`bass`、`width`、`crossfeed`、`centerCancel`、`reverbMix`、`reverbDecay` |
| `EffectParams` | 加 `bassGain`、`width`、`crossfeedGain`、`crossfeedDelaySamples`、`centerK`、`reverbMix`、`reverbDecay`、`crossfeedBypass` |
| `SoundPresetStore` | JSON 读写补新字段；缺字段取默认；`schema` 字段只做记录不做分支 |
| `music_effect_route_state` | 值仍是单条 preset JSON，结构自然扩展，无需迁移脚本 |

### 15.10 性能预算

全开时每采样每声道大约 70 次乘加（EQ 20 + 低音 8 + 展宽 4 + 交叉馈送 6 + 消音 8 + 混响 20 + 限幅 4），
48kHz 立体声约 6.7M 次/秒，中端机占用 < 5%。

降级规则（`Runtime.availableProcessors() <= 4` 或 API < 24）：

- 混响强制关，UI 上显示「当前设备已自动关闭混响」而不是静默失效。
- 交叉馈送降为一阶低通 + 无延迟（省环形缓冲）。
- 同时启用的重效果（低音 / 展宽 / 交叉馈送 / 混响）上限 4 个，超出给提示。

### 15.11 实施顺序

| 步 | 内容 | 验收 |
| --- | --- | --- |
| 1 | 参数 EQ：数据模型 + 对数坐标 + 精细视图 | 改某段频率后曲线位置正确；切回图形模式频率不丢 |
| 2 | 低音增强 | 外放小音量下能听出更深的低频且不破音；关掉后声音变"薄" |
| 3 | 展宽 + 交叉馈送 | 早期立体声录音左右不再完全隔离；多声道内容自动关闭 |
| 4 | 人声消除 | 100% 档人声基本消失、鼓与贝斯还在 |
| 5 | 混响 | 8% 时有空间包裹感，15% 已接近上限 |
| 6 | 另存为 + 导入导出 | 导出再导入往返一致；冲突 id 不覆盖原预设 |
| 7 | 检测增强 | 多声道曲目有提示；状态条文案更具体 |

每步独立可编译、可单独验收，不必等全部做完。

### 15.12 风险

- 参数 EQ 的对数坐标改动会影响第一阶段已验收的图形 EQ 观感，需要一起回归。
- 低音增强的 `g` 只能靠真机听，模拟器听不出来；给一个 debug 开关便于对比。
- 交叉馈送与系统空间音频同时存在会双重外化，智能旁通是硬要求，不能省。
- 导入的预设可能带极端参数，必须夹紧后再写进引擎，否则会把限幅器逼到持续工作。
- 混响 + 展宽 + 交叉馈送同时开，声场容易散，预设里不要三个一起上。

### 15.13 实施记录（2026-12-13 · 第二阶段）

七步全部落地，`./gradlew :app:assembleJavaDebug` 通过。链上顺序：

```
解码 → 浮点化 → 静音/裁剪 → 响度测量 → 电平(预增益×响度×淡入淡出)
     → 高通 → EQ → 虚拟低音 → 人声消除 → 展宽+交叉馈送 → 混响 → 限幅 → 输出
```

**与 15.1–15.8 的落地差异**：

| 设计稿 | 实际 | 原因 |
| --- | --- | --- |
| 交叉馈送「三档 + 0–100% 滑块」 | 四档循环：关 / 轻 / 标准 / 强 | 两个控件表达同一件事容易互相打架；先给离散档位，等有人真的需要微调再加滑块 |
| 混响「开关 + 强度」 | 只有一个 0–15% 滑块，0 即关闭 | 少一个状态，UI 与参数不会不同步 |
| 接管检测用 `queryEffects()` 认厂商 | 只用 `Format.channelCount` 与 mime 判断 | `queryEffects` 自 API 34 deprecated，且拿不到「当前启用」，提示价值低于维护成本 |
| 参数 EQ 需要新页面 | 同页「精细」开关 + 频率/Q 双滑块 | 三级入口本来就是这个意思，多开一页反而打断对比 |

**几个实现细节**：

- `EffectEqView` 的横轴改成对数频率后，命中判定用同一公式反解；点一下只选中频段，按住上下拖才改增益，
  避免「想看看这段多少 Hz」顺手把音效改了。
- 内置预设的 `eqFreq/eqQ` 是 `null`，切回它们时会调用 `resetEqParams()` 回到 ISO 默认；
  不这么做的话，从参数模式切到「通勤」会继承上一次改过的频率。
- 预设列表加了内存缓存（内置 + 自定义各一份）。拖 EQ 时 `updatePresetBadges()` 每秒要查几十次，
  不缓存就会反复解析 JSON。
- 交叉馈送的智能旁通由 `AnalyticsListener.onAudioInputFormatChanged` 驱动，
  多声道或 Atmos/AC3/DTS 内容时引擎把 `crossfeedGain` 置 0，但**保留用户设定值**，
  切回立体声内容自动恢复。
- 导入导出的文件上限 256KB，超了直接拒绝；导入的数值全部夹紧后才写进引擎。

**自测顺序**（在 14 节的六步之后继续）：

7. 打开「精细」，把 2k 段改成 800Hz、Q 拉到 3：曲线节点应该往左移，且只有那一段变窄。
8. 低音增强拉到 40% 外放听：应更「深」而不是更「糊」；拉到 100% 若开始发闷说明 `MIX_SCALE` 还要再降。
9. 交叉馈送切到「标准」，听早期立体声录音：左右不再完全隔离，但人声仍在中间。
10. 人声消除 100%：人声基本消失，鼓与贝斯还在；换一首真立体声录音应该几乎没变化。
11. 混响 8%：有包裹感但不糊；15% 是上限，再高就成 KTV。
12. 预设管理导出，改几个参数后再导入：自定义预设应该多出来，原预设不被覆盖。

## 十六、第三阶段前置：面向普通用户的重排（2026-12-13）

第一阶段和第二阶段都是按「参数」组织的：均衡器、虚拟低音、交叉馈送、LUFS、真峰……
对懂音频的人是清晰的，对普通用户是一屏看不懂的名词。这一轮不改 DSP，只改**入口与信息层次**，
目标是把「听得出来」的东西放到第一屏，把「调得动」的东西收进折叠区。

### 16.1 新增音色风格层

在原有的场景预设之前，加一层 `CATEGORY_STYLE`：

| id | 名称 | 主要动作 |
| --- | --- | --- |
| `pop` | 流行 | 低频与 1–2kHz 轻微抬起，人声靠前 |
| `rock` | 摇滚 | 低频 +2.5dB、4k/8k 抬起，混响关 |
| `classical` | 古典 | 几乎不动 EQ，只加 5% 混响 |
| `jazz` | 爵士 | 低频 +1dB、中频 +1dB，4% 混响 |
| `electronic` | 电子 | 31/62Hz +3dB、高通 45Hz、宽度 0.2 |
| `vocal` | 人声 | 砍 31/62Hz 与 16kHz，500–2kHz 抬起，高通 70Hz |
| `bass` | 重低音 | 31Hz +5dB，预增益 −1.5dB 让限幅器有余量 |
| `light` | 轻音乐 | 全平 + 3% 混响 |

风格与场景的区别只在**语义**：风格回答「我想听成什么样」，场景回答「我在哪听」。
两者共用同一套 `SoundPreset` 字段与同一条应用路径（`applyScenePreset` → `mergeWithBaseline`），
所以设备基线叠加、路由记忆、修改角标这些机制一个都不用改。

`findPreset()` 的查找顺序改为 风格 → 场景 → 自定义，`findScene()` 同步扩展，
避免老用户存的 `activePresetId` 落到不认识的分支里。

**卡片文案**：`SoundPreset` 加了 `descRes` 字段，内置预设各配一句人话描述
（「低频更猛，适合炸机」），`fillPresetRow()` 优先用它，只有自定义预设（`descRes == 0`）
才回落到 `summary()` 的技术摘要（「低音 +2.5 · 高音 +1.5 · 高通 70Hz」）。
摘要本身没删——排障时还得靠它。

### 16.2 二级页重排

原来的顺序是 预设 / 均衡器 / 增强 / 空间 / 响度 / 音频处理 / 输出设备，七块平铺。
现在改成：

```
系统接管状态条（仅接管时出现）
音色风格     ← 8 个卡片横滑，右上角「管理」
使用场景     ← 6 个卡片横滑
我的预设     ← 有自定义时才出现
快速调节     ← 低音 / 高音 / 人声 三个滑块
高级设置 ▸   ← 默认收起，点开才是均衡器 / 增强 / 空间 / 响度 / 音频处理 / 输出设备
```

折叠状态记在 `effect_advanced`，下次进来保持上次的样子；折叠时右侧文字在「展开 / 收起」间切换。

三个快速滑块映射到 EQ 的三组频段，和抽屉里的双滑块是同一套写法：

| 滑块 | 频段 | 对应频率 |
| --- | --- | --- |
| 低音 | 0–2 | 31 / 62 / 125 Hz |
| 高音 | 7–9 | 4k / 8k / 16k Hz |
| 人声 | 4–6 | 500 / 1k / 2k Hz |

「人声」故意避开 4k，不然和高音组撞在同一段上，两个滑块会互相覆盖。
拖动时同步把 `EffectEqView` 的曲线一起刷，展开高级设置看到的就是同一条曲线；
松手后 `refreshEffectPage()` 用组内平均值回填滑块，因为整组已经被写成同一个值，不会跳。

### 16.3 设置页入口

设置页在「下载」之前插入一行「音效设置」，副标题显示当前风格名（`refreshEffectSummary()`），
点击进 `PAGE_EFFECT`。这样即使从没打开过歌曲详情抽屉，也能找到完整面板。

### 16.4 卡片列表的重构

原来只有一个 `effectPresetList`，现在拆成 `effectStyleList` / `effectSceneList` / `effectCustomList` 三组，
渲染抽成 `fillPresetRow(container, presets, afterApply)`。
`updatePresetBadges()` 从「遍历一个列表」改成「遍历三个 + 抽屉里的那一个」，
抽屉的列表引用存在 `effectSheetPresetList`，在 `setOnDismissListener` 里置空，
避免角标刷新打到已经销毁的视图上。

抽屉仍是一条横滑列表（风格 → 场景 → 自定义），因为它是个临时浮层，
分组标题会把可用高度吃掉。

### 16.5 自测

13. 首次进入音效页：只看到风格 / 场景 / 快速调节 / 折叠的高级设置，一屏放得下。
14. 点「重低音」：低音滑块应跳到 +5 附近，展开高级设置能看到 31Hz 抬起。
15. 把「人声」滑块拉到 +4：500Hz–2kHz 三段一起动，4k 段不受影响。
16. 切到「人声」风格：高通变成 70Hz，31/62Hz 被砍，齿音明显收敛。
17. 设置页 → 音效设置：能进同一个页面，副标题显示当前风格名。
18. 重启 App：高级设置的展开/收起状态保持上次的选择。

### 16.6 这一轮没动的东西

- DSP 链、参数快照、线程模型完全没改，`EffectParams` 字段一个没加。
- 抽屉里仍然只有低音/高音两个滑块，没加第三个：浮层高度有限，第三个滑块会把「完整面板」按钮挤出屏幕。
- 风格预设没有单独的「已修改」判定逻辑，沿用 `isActiveModified()` 的字段逐个比较。

## 十七、三处交互问题修复（2026-12-14）

### 17.1 旁通点了没反应

**原因**：旁通按钮用的是 `OnTouchListener`，`ACTION_DOWN` 开、`ACTION_UP` 关。
手指点一下，按下到抬起只有几十毫秒，旁通开了又立刻关掉，听起来、看起来都像没反应。
这个手势本来是为「按住 A/B 对比」设计的，但没有任何提示，用户只会当成开关去点。

**改法**：改成**点击切换、状态常驻**。

- 二级页右上角按钮：`旁通` ⇄ `已旁通`，开着时文字用主题色（`ui_accent`）。
- 抽屉里的按钮：同一套逻辑，`applySheetBypassLabel()` 负责改文字与颜色。
- 开着时页面顶部出现一条说明条 `effectBypassBar`：
  「旁通＝暂时跳过均衡器与各类音效，只保留原始音色，用来对比效果。点右上角「已旁通」即可恢复。」
  右侧带一个「恢复音效」快捷按钮。
- 状态不写进配置：重启后回到「不旁通」。旁通是临时对比用的，不该成为持久状态。

翻的仍然是同一个 `toneBypass` 位（`userBypass || systemTakeover`），20ms `ToneMix` 斜坡，不重建链路。

### 17.2 从设置进音效页，返回跳到播放页

**原因**：`onBackPressed()` 里 `PAGE_EFFECT` 分支写死了 `showPage(PAGE_NOW_PLAYING)`，
那是只有「歌曲抽屉 → 完整面板」这一条入口时才成立。设置页进来也走同一分支，于是返回越过了设置页。

**改法**：加 `effectReturnPage` 记录来源页，入口统一走 `openEffectPage(int from)`：

```java
private void openEffectPage(int from) {
    effectReturnPage = from == PAGE_EFFECT ? PAGE_NOW_PLAYING : from;
    if (panelVisible) hidePanel();      // 播放列表浮层会盖在二级页上
    showPage(PAGE_EFFECT, true);
}
```

- 设置页：`openEffectPage(PAGE_SETTINGS)`
- 歌曲抽屉：`openEffectPage(currentPage)`
- 返回：`showPage(effectReturnPage, true)`

顺带修掉一个潜在问题：进二级页前若播放列表浮层开着，先 `hidePanel()`，
否则浮层会盖在音效页上。

### 17.3 「音频处理」里的单选圈太大且是蓝色

**原因**：这三行复用了音质页的 `item_music_quality_option.xml`，
里面的 `ivQualityCheck` 是 `@dimen/vs_76`（32dp），
选中态用 `bg_check_circle_on`，填充色是 `@color/ui_link`（#2A6BE0 链接蓝），不是主题绿。

**改法**：新建音效页专用行 `item_effect_mode.xml` + 一对专用 drawable：

| 项 | 原值 | 现值 |
| --- | --- | --- |
| 行背景 | `bg_music_sheet_row` | `bg_settings_row`（跟音效页其它行一致） |
| 单选圈尺寸 | `vs_76`（32dp） | `vs_56`（22dp） |
| 选中色 | `ui_link` #2A6BE0 | `ui_accent` #4DC997 |
| 标题/说明色 | 抽屉色板 | `ui_text_primary` / `ui_text_tertiary` |

只改了音效页这一处，`bg_check_circle_on` 在 TV 端弹窗与音质页仍按原样使用——
那是另一套设计语言，不在这次范围内。

### 17.4 自测

19. 点右上角「旁通」：文字变「已旁通」并染成主题绿，顶部出现说明条，声音明显变「干」。
20. 再点一次：恢复音效，说明条消失。
21. 抽屉里点「旁通」：按钮变「已旁通」，关掉抽屉后进二级页，状态一致。
22. 设置 → 音效设置 → 返回：回到设置页，不是播放页。
23. 播放页 → 歌曲详情 → 音效 → 完整面板 → 返回：回到播放页。
24. 音频处理三行：单选圈 22dp、选中为绿色，与页面其它行样式一致。



## 十八、系统音效兼容（P1：会话归属 + 能力探测 + 设置引导）

> 目标不是「强制开启」厂商音效，而是让系统已启用的音效链能作用于本应用播放，
> 并在应用内提供可发现、可降级的说明与入口。厂商音效是否启用没有公开 API 可读，状态恒为未知。

### 18.1 实现

| 类 | 职责 |
| --- | --- |
| `music.compat.AudioSessionBridge` | 纯 Java。`AudioManager.generateAudioSessionId()` 生成应用自有 session，经公开 API `ExoPlayer.setAudioSessionId(int)` 绑定；关闭/生成失败/绑定异常一律回退默认 session |
| `music.compat.ProbeSpec` / `CapabilityProbe` / `ProbeEnvironment` | 配置表驱动的候选探测，三态 `DETECTED / NOT_FOUND / UNVERIFIED`；探测异常不误报「不支持」 |
| `music.compat.AndroidProbeEnvironment` | 只用 `PackageManager.hasSystemFeature` 与 `resolveActivity(MATCH_DEFAULT_ONLY)`；当前 targetSdk 28 不受包可见性过滤 |
| `music.compat.SystemSettingsNavigator` | 候选入口优先、标准 `ACTION_SOUND_SETTINGS` 兜底，全部失败返回 false 由 UI 提示 |
| `music.compat.SystemAudioCompatManager` | 门面：开关持久化（`music_audio_compat` / `compat_enabled`，默认开）、播放器 attach/release、探测刷新、日志 |
| `assets/audio_compat_probes.json` | 候选表：仅列 Feature / Intent action 候选，运行时实测才算证据；不是支持声明 |

- 接入点：`AudioPlayerActivity.initSoundEffects()` 初始化；`initPlayer()` 在首次 prepare 前 `attachPlayer(player)`；
  `onDestroy()` 调 `onPlayerReleased()`；音效页「音频处理」下新增「系统音效兼容」块（状态、开关、打开系统音效设置、重新检测）。
- 关闭兼容时对当前播放器调 `setAudioSessionId(0)` 回到默认 session，不重建播放器。
- 文案只陈述事实：会话归属、空间音频是否启用、是否检测到候选入口、厂商开关状态未知。

### 18.2 边界与降级

- 不调用私有 API、不伪造白名单、不承诺开启 MiSound / OReality / Honor Sound / vivo 音效。
- 默认不因未证实的厂商探测自动旁通软件音色；自动让位仍只认 `Spatializer.isEnabled()`。
- 现有 `SoundEffectRenderersFactory` 仍关闭 offload；若某些厂商音效只在直通路径生效，P1 无法保证，后续阶段再评估。
- 厂商专属 SDK（小米/vivo/OPPO/荣耀）留到 P3，以可选 Gradle module + feature flag 隔离，主工程零强依赖。
- 日志统一带 `[AudioCompat]` 前缀写入 `LOG` 环形缓冲，同时内存保留最近 80 条供后续诊断页使用。
