package com.github.tvbox.osc.videocache;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 预缓存计划器（纯计算，便于单元测试）。
 */
public final class PreloadPlanner {

    public enum Direction {
        NONE, FORWARD, BACKWARD
    }

    public static final class ByteRange {
        public final long start;
        public final long length;

        public ByteRange(long start, long length) {
            this.start = start;
            this.length = length;
        }

        public long end() {
            return start + length;
        }

        @Override
        public String toString() {
            return "ByteRange{" + start + "+" + length + "}";
        }
    }

    private static final long SLOW_NETWORK_FORWARD_MS = 5_000L;

    private PreloadPlanner() {
    }

    /**
     * 计算 progressive 视频的预缓存字节区间，按优先级排序（前向优先）。
     *
     * @param positionMs    当前播放位置
     * @param durationMs    视频总时长
     * @param totalLength   文件总字节数
     * @param bitrateBps    已知码率（<=0 表示未知，使用平均码率）
     * @param forwardMs     前向预缓存时长（通常 30s）
     * @param backwardMs    后向预缓存时长（通常 10s）
     * @param direction     最近一次 seek 方向
     * @param paused        是否处于暂停状态
     * @param slowNetwork   当前网络是否带宽不足
     * @param blockSize     缓存块大小，用于对齐
     */
    public static List<ByteRange> planProgressive(long positionMs, long durationMs, long totalLength,
                                                  long bitrateBps, long forwardMs, long backwardMs,
                                                  Direction direction, boolean paused,
                                                  boolean slowNetwork, long blockSize) {
        if (durationMs <= 0 || totalLength <= 0) {
            return Collections.emptyList();
        }
        long pos = clamp(positionMs, 0, durationMs);
        long forward = Math.max(0, forwardMs);
        long backward = Math.max(0, backwardMs);
        if (paused) {
            forward = Math.min(forward, VideoCacheConfig.DEFAULT_PRELOAD_PAUSED_FORWARD_MS);
        }
        if (slowNetwork) {
            // 带宽不足时降低预缓存范围，避免抢占播放带宽
            forward = Math.min(forward, SLOW_NETWORK_FORWARD_MS);
            backward = 0;
        }
        boolean seekDirectional = direction == Direction.FORWARD || direction == Direction.BACKWARD;
        if (seekDirectional) {
            // 快进/快退后优先保证目标位置之后的数据
            backward = 0;
        }
        long forwardEndMs = clamp(pos + forward, 0, durationMs);
        long backwardStartMs = clamp(pos - backward, 0, durationMs);
        List<ByteRange> ranges = new ArrayList<>(2);
        long forwardStart = ByteRangeEstimator.estimateOffset(pos, durationMs, totalLength, bitrateBps);
        long forwardEnd = ByteRangeEstimator.estimateOffset(forwardEndMs, durationMs, totalLength, bitrateBps);
        if (forwardStart >= 0 && forwardEnd > forwardStart) {
            addAligned(ranges, forwardStart, forwardEnd, totalLength, blockSize);
        }
        if (!seekDirectional && backwardStartMs < pos) {
            long backStart = ByteRangeEstimator.estimateOffset(backwardStartMs, durationMs, totalLength, bitrateBps);
            long backEnd = ByteRangeEstimator.estimateOffset(pos, durationMs, totalLength, bitrateBps);
            if (backStart >= 0 && backEnd > backStart) {
                addAligned(ranges, backStart, backEnd, totalLength, blockSize);
            }
        }
        return ranges;
    }

    private static void addAligned(List<ByteRange> out, long start, long end, long totalLength, long blockSize) {
        long bs = Math.max(1L, blockSize);
        long alignedStart = (start / bs) * bs;
        long alignedEnd = Math.min(totalLength, ((end + bs - 1) / bs) * bs);
        if (alignedEnd <= alignedStart) {
            return;
        }
        // 合并已存在区间
        for (int i = 0; i < out.size(); i++) {
            ByteRange existing = out.get(i);
            if (alignedStart < existing.end() && alignedEnd > existing.start) {
                long mergedStart = Math.min(existing.start, alignedStart);
                long mergedEnd = Math.max(existing.end(), alignedEnd);
                out.set(i, new ByteRange(mergedStart, mergedEnd - mergedStart));
                return;
            }
        }
        out.add(new ByteRange(alignedStart, alignedEnd - alignedStart));
    }

    private static long clamp(long value, long min, long max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
