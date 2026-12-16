package com.github.tvbox.osc.videocache;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * HLS 清单解析：支持 master playlist（取第一个/指定码率子清单）与 media playlist 分片列表。
 */
public final class HlsManifestParser {

    public static final class Segment {
        public final String url;
        public final long durationMs;
        public final long sequence;
        public long startMs;

        Segment(String url, long durationMs, long sequence) {
            this.url = url;
            this.durationMs = durationMs;
            this.sequence = sequence;
        }
    }

    public static final class MediaPlaylist {
        public final boolean master;
        public final List<String> variantUrls;
        public final List<Segment> segments;
        public final long totalDurationMs;

        MediaPlaylist(boolean master, List<String> variantUrls, List<Segment> segments) {
            this.master = master;
            this.variantUrls = variantUrls;
            this.segments = segments;
            long total = 0;
            for (Segment segment : segments) {
                segment.startMs = total;
                total += segment.durationMs;
            }
            this.totalDurationMs = total;
        }
    }

    private HlsManifestParser() {
    }

    public static boolean isMasterPlaylist(String content) {
        return content != null && content.contains("#EXT-X-STREAM-INF");
    }

    public static MediaPlaylist parse(String baseUrl, String content) {
        List<Segment> segments = new ArrayList<>();
        List<String> variants = new ArrayList<>();
        if (content == null) {
            return new MediaPlaylist(false, variants, segments);
        }
        String[] lines = content.split("\\r?\\n");
        if (isMasterPlaylist(content)) {
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    for (int j = i + 1; j < lines.length; j++) {
                        String candidate = lines[j].trim();
                        if (candidate.isEmpty() || candidate.startsWith("#")) {
                            continue;
                        }
                        variants.add(resolve(baseUrl, candidate));
                        break;
                    }
                }
            }
            return new MediaPlaylist(true, variants, segments);
        }
        long sequence = 0;
        long pendingDurationMs = 0;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
                try {
                    sequence = Long.parseLong(line.substring("#EXT-X-MEDIA-SEQUENCE:".length()).trim());
                } catch (NumberFormatException ignored) {
                }
            } else if (line.startsWith("#EXTINF:")) {
                String value = line.substring("#EXTINF:".length());
                int comma = value.indexOf(',');
                if (comma >= 0) {
                    value = value.substring(0, comma);
                }
                try {
                    pendingDurationMs = (long) (Double.parseDouble(value.trim()) * 1000.0d);
                } catch (NumberFormatException e) {
                    pendingDurationMs = 0;
                }
            } else if (line.startsWith("#")) {
                // 其他标签忽略
            } else {
                segments.add(new Segment(resolve(baseUrl, line), pendingDurationMs, sequence));
                sequence++;
                pendingDurationMs = 0;
            }
        }
        return new MediaPlaylist(false, variants, segments);
    }

    /**
     * 选出预缓存分片：前向优先，其次后向；seek 方向为前向/后向时只预取目标位置之后的分片。
     */
    public static List<String> planSegments(MediaPlaylist playlist, long positionMs, long forwardMs,
                                            long backwardMs, PreloadPlanner.Direction direction,
                                            boolean paused, boolean slowNetwork) {
        List<String> result = new ArrayList<>();
        if (playlist == null || playlist.segments.isEmpty()) {
            return result;
        }
        long forward = Math.max(0, forwardMs);
        long backward = Math.max(0, backwardMs);
        if (paused) {
            forward = Math.min(forward, VideoCacheConfig.DEFAULT_PRELOAD_PAUSED_FORWARD_MS);
        }
        if (slowNetwork) {
            forward = Math.min(forward, 5_000L);
            backward = 0;
        }
        if (direction == PreloadPlanner.Direction.FORWARD || direction == PreloadPlanner.Direction.BACKWARD) {
            backward = 0;
        }
        long pos = Math.max(0, positionMs);
        int current = playlist.segments.size() - 1;
        for (int i = 0; i < playlist.segments.size(); i++) {
            Segment s = playlist.segments.get(i);
            if (pos < s.startMs + s.durationMs) {
                current = i;
                break;
            }
        }
        long forwardEnd = pos + forward;
        for (int i = current; i < playlist.segments.size(); i++) {
            Segment s = playlist.segments.get(i);
            if (s.startMs >= forwardEnd && !result.isEmpty()) {
                break;
            }
            result.add(s.url);
            if (s.startMs + s.durationMs >= forwardEnd) {
                break;
            }
        }
        if (backward > 0 && direction == PreloadPlanner.Direction.NONE) {
            long backwardStart = Math.max(0, pos - backward);
            List<String> back = new ArrayList<>();
            for (int i = current - 1; i >= 0; i--) {
                Segment s = playlist.segments.get(i);
                if (s.startMs + s.durationMs <= backwardStart) {
                    break;
                }
                back.add(s.url);
            }
            result.addAll(back);
        }
        return result;
    }

    static String resolve(String baseUrl, String reference) {
        try {
            return URI.create(baseUrl).resolve(reference).toString();
        } catch (Throwable ignored) {
            if (reference.startsWith("http://") || reference.startsWith("https://")) {
                return reference;
            }
            int slash = baseUrl.lastIndexOf('/');
            return slash >= 0 ? baseUrl.substring(0, slash + 1) + reference : reference;
        }
    }
}
