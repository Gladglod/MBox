package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.music.MusicTrack;
import java.util.ArrayList;
import java.util.List;

/** 自定义歌单：只存名字、封面标签和曲目，够当前交互用 */
class CustomPlaylist {
    String id;
    String name;
    String cover;
    final List<MusicTrack> tracks = new ArrayList<>();
}
