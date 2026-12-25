package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.music.MusicTrack;

interface SourceFoundCallback {
    void onFound(MusicTrack candidate);

    void onNone();
}
