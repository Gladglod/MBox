package com.github.tvbox.osc.ui.activity.music;

import androidx.lifecycle.ViewModel;

import androidx.media3.exoplayer.ExoPlayer;

/**
 * 主题切换（Activity 重建）时保留音乐主页数据、音源引擎与正在播放的 ExoPlayer。
 *
 * <p>ComponentActivity 的 {@code onRetainNonConfigurationInstance()} 已 final（ViewModel 机制占用），
 * 所以用 ViewModel 跨配置变更持有内存状态：旧实例 onPause 写入，新实例 init 读取后清空。</p>
 */
public class MusicRetainedViewModel extends ViewModel {
    AudioPlayerActivity.RetainedState state;
    /** 仅在 isChangingConfigurations() 的 onDestroy 中移交；新实例取走后立即置空 */
    ExoPlayer player;

    @Override
    protected void onCleared() {
        // 兜底：若持有期间 ViewModel 被永久清理且没有新实例接手，避免播放器泄漏
        if (player != null) {
            player.release();
            player = null;
        }
        super.onCleared();
    }
}
