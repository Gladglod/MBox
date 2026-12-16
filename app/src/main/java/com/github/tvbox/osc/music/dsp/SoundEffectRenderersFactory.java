package com.github.tvbox.osc.music.dsp;

import android.content.Context;

import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.audio.AudioOffloadSupport;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;

/**
 * 把自研效果链接进 ExoPlayer 的音频出口。
 *
 * <p>三个必须做对的点：
 * <ul>
 *   <li>用 {@code setAudioProcessorChain} 而不是 {@code setAudioProcessors}：
 *       后者会丢掉 ExoPlayer 默认的静音跳过与首尾裁剪，属于隐性回归。
 *       这里包一层 {@link DefaultAudioSink.DefaultAudioProcessorChain}，由它带上默认 processor。</li>
 *   <li><b>关浮点输出</b>。Media3 的 sink 里这段分支是：
 *       <pre>
 *       if (shouldUseFloatOutput(pcmEncoding)) {
 *         pipeline = [ToFloatPcm]                    // 只有内置转换，没有自定义 chain
 *       } else {
 *         pipeline = [ToInt16, channelMapping, trimming] + audioProcessorChain
 *       }</pre>
 *       而 {@code shouldUseFloatOutput} 只在「开了浮点输出且音源是高解析度 PCM（24/32bit、float）」
 *       时为真。也就是说 24bit FLAC 一旦走浮点分支，整条自研链会被静默跳过——
 *       效果看起来「没反应」，还不报错。关掉浮点输出后所有音源都走同一条分支，
 *       processor 内部仍按 float 运算，只是处理器之间传的是 16bit，量化噪声在 -96dB 以下。</li>
 *   <li>关 offload：直通模式会整条绕过效果链，效果会静默失效——对音效功能来说不可接受。</li>
 * </ul>
 */
public final class SoundEffectRenderersFactory extends DefaultRenderersFactory {

    private final SoundEffectEngine engine;

    public SoundEffectRenderersFactory(Context context, SoundEffectEngine engine) {
        super(context);
        this.engine = engine;
    }

    @Override
    protected AudioSink buildAudioSink(Context context, boolean enableFloatOutput,
                                       boolean enableAudioTrackPlaybackParams) {
        // Media3 1.11.1 通过 AudioOffloadSupportProvider 控制 offload：返回 DEFAULT_UNSUPPORTED 即始终走 PCM 输出，
        // 避免直通模式绕过自研效果链（等价于旧版 OFFLOAD_MODE_DISABLED）。
        return new DefaultAudioSink.Builder(context)
                .setAudioProcessorChain(
                        new DefaultAudioSink.DefaultAudioProcessorChain(engine.processors()))
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioOffloadSupportProvider((format, audioAttributes) -> AudioOffloadSupport.DEFAULT_UNSUPPORTED)
                .build();
    }
}
