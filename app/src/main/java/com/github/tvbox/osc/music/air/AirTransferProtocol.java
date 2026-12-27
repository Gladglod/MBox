package com.github.tvbox.osc.music.air;

/**
 * 「屏幕对传」Intent 协议常量（发送端 Activity 与接收端 Activity 共用）。
 */
public final class AirTransferProtocol {
    public static final String EXTRA_TITLE = "air_title";
    public static final String EXTRA_TRACK_COUNT = "air_track_count";
    public static final String EXTRA_FRAMES = "air_frames";
    public static final String EXTRA_TRACK_LINES = "air_track_lines";

    /** 每张分片海报在发送端屏幕停留的时长（毫秒） */
    public static final int SHARD_DURATION_MS = 5200;
    /** 载波在线性光空间的相对调制幅度（±42%），互补帧线性平均严格还原底图 */
    public static final double AIR_MODULATION_AMP = 0.42;

    private AirTransferProtocol() {
    }
}
