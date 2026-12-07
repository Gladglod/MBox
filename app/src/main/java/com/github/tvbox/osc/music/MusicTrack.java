package com.github.tvbox.osc.music;

/**
 * 音频播放页的曲目模型。
 *
 * <p>本地曲目直接指向 res/raw，用来保证没有网络时也能验证播放链路；
 * 平台曲目只保存 source + id（各平台的歌曲 id），真正的音频地址在点击时
 * 通过音源脚本解析 —— 这和 LX Music 的分工是一样的：平台接口负责"列表和搜索"，
 * 音源脚本只负责"给我这首歌的播放地址"。</p>
 */
public class MusicTrack {
    public final String id;
    public final String title;
    public final String artist;
    public final String album;
    public final String source;
    /** 非 0 表示本地 res/raw 资源 */
    public final int localRawRes;
    /** 已解析出的播放地址；本地曲目在播放时填充，平台曲目解析成功后填充 */
    public String url;
    /** 封面地址，平台接口能给出时就带上；为空则用渐变占位 */
    public String cover;

    private MusicTrack(String id, String title, String artist, String album, String source, int localRawRes) {
        this.id = id;
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.source = source;
        this.localRawRes = localRawRes;
    }

    public static MusicTrack local(String id, String title, int rawRes) {
        return new MusicTrack(id, title, "本地演示", "测试音频", "local", rawRes);
    }

    public static MusicTrack lx(String id, String title, String artist, String source) {
        return new MusicTrack(id, title, artist, "LX 演示音源", source, 0);
    }

    /** 手动解析出来的曲目：没有专辑信息，只用于验证音源能不能解析地址 */
    public static MusicTrack manual(String id, String title, String artist, String source) {
        return new MusicTrack(id, title, artist, "手动解析", source, 0);
    }

    /** 平台接口（搜索 / 榜单）返回的曲目 */
    public static MusicTrack platform(String id, String title, String artist, String album, String source) {
        return new MusicTrack(id, title, artist, album, source, 0);
    }

    /** 从本地存储恢复（收藏 / 最近播放） */
    public static MusicTrack restore(String id, String title, String artist, String album,
                                     String source, int rawRes, String cover) {
        MusicTrack track = new MusicTrack(id, title, artist, album, source, rawRes);
        track.cover = cover;
        return track;
    }

    /** 链式补封面，省得每处都写两行 */
    public MusicTrack withCover(String coverUrl) {
        this.cover = coverUrl;
        return this;
    }

    public boolean isLocal() {
        return localRawRes != 0;
    }
}
