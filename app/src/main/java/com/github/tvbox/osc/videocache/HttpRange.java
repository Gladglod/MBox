package com.github.tvbox.osc.videocache;

import java.util.Locale;

/**
 * HTTP Range 解析与响应头格式化工具（RFC 7233 单区间）。
 * 多区间请求只取第一个区间，这是点播播放器 seek 的常见形态。
 */
public final class HttpRange {

    private HttpRange() {
    }

    public static final class Range {
        /** 起始字节（含） */
        public final long start;
        /** 结束字节（含） */
        public final long end;
        /** 是否可满足；false 表示应返回 416 */
        public final boolean unsatisfiable;

        Range(long start, long end, boolean unsatisfiable) {
            this.start = start;
            this.end = end;
            this.unsatisfiable = unsatisfiable;
        }

        public long length() {
            return unsatisfiable ? 0 : (end - start + 1);
        }
    }

    /**
     * 解析 Range 请求头。
     *
     * @param header      Range 头，如 "bytes=0-1023"
     * @param totalLength 资源总长度（必须 >= 0）
     * @return null 表示没有 Range 头或语法不合法（按 RFC 忽略，返回 200）；
     *         否则返回解析结果，unsatisfiable=true 时应返回 416。
     */
    public static Range resolve(String header, long totalLength) {
        if (header == null || totalLength < 0) {
            return null;
        }
        String value = header.trim();
        if (!value.toLowerCase(Locale.US).startsWith("bytes=")) {
            return null;
        }
        String spec = value.substring("bytes=".length()).trim();
        int comma = spec.indexOf(',');
        if (comma >= 0) {
            spec = spec.substring(0, comma).trim();
        }
        int dash = spec.indexOf('-');
        if (dash < 0) {
            return null;
        }
        String startPart = spec.substring(0, dash).trim();
        String endPart = spec.substring(dash + 1).trim();
        try {
            if (startPart.isEmpty()) {
                // bytes=-N：最后 N 个字节
                if (endPart.isEmpty()) {
                    return null;
                }
                long suffix = Long.parseLong(endPart);
                if (suffix <= 0 || totalLength == 0) {
                    return new Range(0, -1, true);
                }
                long start = Math.max(0, totalLength - suffix);
                return new Range(start, totalLength - 1, false);
            }
            long start = Long.parseLong(startPart);
            long end;
            if (endPart.isEmpty()) {
                end = totalLength - 1;
            } else {
                end = Long.parseLong(endPart);
                if (end < start) {
                    return null;
                }
                if (end >= totalLength) {
                    end = totalLength - 1;
                }
            }
            if (start >= totalLength) {
                return new Range(start, end, true);
            }
            return new Range(start, end, false);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String contentRange(long start, long end, long totalLength) {
        return "bytes " + start + "-" + end + "/" + totalLength;
    }

    public static String unsatisfiableContentRange(long totalLength) {
        return "bytes */" + (totalLength < 0 ? 0 : totalLength);
    }
}
