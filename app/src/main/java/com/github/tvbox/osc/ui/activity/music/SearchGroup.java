package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.music.MusicTrack;
import java.util.List;

class SearchGroup {
    final String title;
    final List<MusicTrack> songs;

    SearchGroup(String title, List<MusicTrack> songs) {
        this.title = title;
        this.songs = songs;
    }
}
