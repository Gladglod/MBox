package com.github.tvbox.osc.music;

import java.util.ArrayList;
import java.util.List;

/**
 * 音乐首页的歌单卡片（测试版）。
 *
 * <p>只承载展示信息和一组曲目；真实平台歌单需要接入音源后才能拉取，
 * 现在用本地演示曲目拼出几张可播放的卡片。</p>
 */
public class MusicPlaylist {
    public final String name;
    public final String subtitle;
    public final int color;
    /** 分类标签，和顶部胶囊一一对应 */
    public final String category;
    public final List<MusicTrack> tracks;

    public MusicPlaylist(String name, String subtitle, int color, String category, List<MusicTrack> tracks) {
        this.name = name;
        this.subtitle = subtitle;
        this.color = color;
        this.category = category;
        this.tracks = tracks == null ? new ArrayList<MusicTrack>() : tracks;
    }

    public boolean isPlayable() {
        return !tracks.isEmpty();
    }
}
