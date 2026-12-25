package com.github.tvbox.osc.ui.activity.music;

import androidx.lifecycle.ViewModel;

/**
 * 主题切换（Activity 重建）时保留音乐主页数据与音源引擎。
 *
 * <p>ComponentActivity 的 {@code onRetainNonConfigurationInstance()} 已 final（ViewModel 机制占用），
 * 所以用 ViewModel 跨配置变更持有内存状态：旧实例 onPause 写入，新实例 init 读取后清空。</p>
 */
public class MusicRetainedViewModel extends ViewModel {
    AudioPlayerActivity.RetainedState state;
}
