package com.github.tvbox.osc.music.api;

/** 各平台公开接口返回的歌单摘要，用于首页「宝藏歌单库」和歌单详情入口。 */
public class MusicPlaylist {
    public final String platform;
    public final String id;
    public final String name;
    public final String cover;
    public final String author;
    public final int total;
    public final long playCount;

    public MusicPlaylist(String platform, String id, String name, String cover,
                         String author, int total, long playCount) {
        this.platform = platform;
        this.id = id;
        this.name = name;
        this.cover = cover;
        this.author = author;
        this.total = total;
        this.playCount = playCount;
    }
}
