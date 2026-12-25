package com.github.tvbox.osc.music.api;

import java.util.ArrayList;
import java.util.List;

/**
 * 一条歌曲评论：五个平台（酷狗 / 酷我 / QQ / 网易云 / 咪咕）的字段统一归一到这里。
 *
 * <p>字段对应 LX Music 的评论模型：主评论 + 楼中楼回复（最多展示前几条），
 * 文本里的表情、HTML 实体在解析时已经处理掉，UI 直接显示即可。</p>
 */
public class MusicComment {
    public String id;
    public String text;
    /** 毫秒时间戳，0 表示平台没给 */
    public long time;
    public String timeStr;
    public String userName;
    public String avatar;
    public String userId;
    public int likedCount;
    public int replyNum;
    public String location;
    public List<String> images = new ArrayList<>();
    /** 楼中楼回复 */
    public List<MusicComment> replies = new ArrayList<>();
}
