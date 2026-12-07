package com.github.tvbox.osc.music.api;

/**
 * 一个平台榜单（酷狗 TOP500、酷我热歌榜、QQ 热歌榜…）。
 *
 * <p>id 是平台自己的榜单 id，具体含义由 {@link PlatformApi} 决定。</p>
 */
public class MusicBoard {
    public final String platform;
    public final String id;
    public final String name;
    /** 榜单封面，可能为空 */
    public final String cover;

    public MusicBoard(String platform, String id, String name, String cover) {
        this.platform = platform;
        this.id = id;
        this.name = name;
        this.cover = cover;
    }
}
