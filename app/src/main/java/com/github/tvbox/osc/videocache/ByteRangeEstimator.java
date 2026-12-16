package com.github.tvbox.osc.videocache;

/**
 * 视频时间与字节偏移换算。
 * <p>
 * 说明：视频时间与文件字节偏移不能简单按固定比例换算。优先使用播放器/容器给出的码率信息
 * （bitrateBps），否则退化为总长度 / 总时长 的平均码率估算，并对结果做边界裁剪。
 * 对于有精确索引的容器，可在调用前传入更精确的 bitrateBps。
 */
public final class ByteRangeEstimator {

    private ByteRangeEstimator() {
    }

    public static long bytesPerSecond(long totalLength, long durationMs, long bitrateBps) {
        if (bitrateBps > 0) {
            return Math.max(1L, bitrateBps / 8L);
        }
        if (totalLength > 0 && durationMs > 0) {
            return Math.max(1L, (long) ((double) totalLength * 1000.0d / (double) durationMs));
        }
        return -1L;
    }

    /**
     * 将播放时间换算为文件字节偏移。
     *
     * @return 偏移字节；无法换算时返回 -1
     */
    public static long estimateOffset(long timeMs, long durationMs, long totalLength, long bitrateBps) {
        if (totalLength <= 0) {
            return -1L;
        }
        if (timeMs <= 0) {
            return 0L;
        }
        long offset;
        if (bitrateBps > 0) {
            offset = (long) ((double) timeMs * (double) bitrateBps / 8.0d / 1000.0d);
        } else if (durationMs > 0) {
            double ratio = (double) timeMs / (double) durationMs;
            offset = (long) (ratio * (double) totalLength);
        } else {
            return -1L;
        }
        if (offset < 0) {
            return 0L;
        }
        return Math.min(offset, totalLength);
    }

    /** 将字节偏移换算回时间（用于测试/状态展示）。 */
    public static long offsetToTimeMs(long offset, long durationMs, long totalLength, long bitrateBps) {
        if (offset <= 0) {
            return 0L;
        }
        if (bitrateBps > 0) {
            return (long) ((double) offset * 8.0d * 1000.0d / (double) bitrateBps);
        }
        if (totalLength <= 0 || durationMs <= 0) {
            return -1L;
        }
        double ratio = Math.min(1d, (double) offset / (double) totalLength);
        return (long) (ratio * (double) durationMs);
    }
}
