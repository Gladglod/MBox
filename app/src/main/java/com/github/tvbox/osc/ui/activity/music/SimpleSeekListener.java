package com.github.tvbox.osc.ui.activity.music;

import android.widget.SeekBar;

/** SeekBar 只关心进度变化与抬手，起点不用处理 */
abstract class SimpleSeekListener implements SeekBar.OnSeekBarChangeListener {
    @Override
    public void onStartTrackingTouch(SeekBar seekBar) {
    }
}
