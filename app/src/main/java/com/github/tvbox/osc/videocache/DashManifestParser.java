package com.github.tvbox.osc.videocache;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.StringReader;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.xml.sax.InputSource;

/**
 * DASH MPD 清单解析（SegmentTemplate / SegmentTemplate+SegmentTimeline / SegmentList）。
 * 用于智能预缓存提前拉取后续分片；ExoPlayer 的 DashMediaSource 仍按标准流程播放与缓存。
 */
public final class DashManifestParser {

    public static final class Segment {
        public final String url;
        public final long startMs;
        public final long durationMs;
        public final long number;

        Segment(String url, long startMs, long durationMs, long number) {
            this.url = url;
            this.startMs = startMs;
            this.durationMs = durationMs;
            this.number = number;
        }
    }

    public static final class DashManifest {
        public final List<Segment> segments;
        public final long durationMs;

        DashManifest(List<Segment> segments, long durationMs) {
            this.segments = segments;
            this.durationMs = durationMs;
        }
    }

    private static final Pattern TEMPLATE_TOKEN =
            Pattern.compile("\\$(RepresentationID|Bandwidth|Number|Time)(?:%0(\\d+)d)?\\$");

    private DashManifestParser() {
    }

    public static DashManifest parse(String mpdUrl, String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            try {
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            } catch (Throwable ignored) {
            }
            try {
                factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
                factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            } catch (Throwable ignored) {
            }
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new InputSource(new StringReader(xml)));
            Element mpd = doc.getDocumentElement();
            if (mpd == null) {
                return new DashManifest(Collections.<Segment>emptyList(), 0);
            }
            long mediaPresentationMs = parseIsoDurationMs(mpd.getAttribute("mediaPresentationDuration"));
            String base = resolveBase(mpdUrl, firstChildText(mpd, "BaseURL"));
            Element period = firstChildElement(mpd, "Period");
            if (period == null) {
                return new DashManifest(Collections.<Segment>emptyList(), mediaPresentationMs);
            }
            base = resolveBase(base, firstChildText(period, "BaseURL"));
            long periodDurationMs = parseIsoDurationMs(period.getAttribute("duration"));
            if (periodDurationMs <= 0) {
                periodDurationMs = mediaPresentationMs;
            }
            Element adaptation = findVideoAdaptation(period);
            if (adaptation == null) {
                return new DashManifest(Collections.<Segment>emptyList(), periodDurationMs);
            }
            base = resolveBase(base, firstChildText(adaptation, "BaseURL"));
            Element representation = firstChildElement(adaptation, "Representation");
            if (representation == null) {
                return new DashManifest(Collections.<Segment>emptyList(), periodDurationMs);
            }
            base = resolveBase(base, firstChildText(representation, "BaseURL"));
            String repId = representation.getAttribute("id");
            long bandwidth = parseLong(representation.getAttribute("bandwidth"), 0);

            Element template = firstChildElement(representation, "SegmentTemplate");
            if (template == null) {
                template = firstChildElement(adaptation, "SegmentTemplate");
            }
            List<Segment> segments;
            if (template != null) {
                segments = parseTemplate(base, template, adaptation, representation, repId, bandwidth, periodDurationMs);
            } else {
                Element list = firstChildElement(representation, "SegmentList");
                if (list == null) {
                    list = firstChildElement(adaptation, "SegmentList");
                }
                if (list != null) {
                    segments = parseSegmentList(base, list, periodDurationMs);
                } else {
                    segments = Collections.emptyList();
                }
            }
            return new DashManifest(segments, periodDurationMs);
        } catch (Throwable th) {
            CacheLog.w("dash manifest parse failed", th);
            return new DashManifest(Collections.<Segment>emptyList(), 0);
        }
    }

    private static List<Segment> parseTemplate(String base, Element template, Element adaptation,
                                               Element representation, String repId, long bandwidth,
                                               long periodDurationMs) {
        String media = attr(template, adaptation, representation, "media");
        String durationAttr = attr(template, adaptation, representation, "duration");
        String timescaleAttr = attr(template, adaptation, representation, "timescale");
        String startNumberAttr = attr(template, adaptation, representation, "startNumber");
        long timescale = parseLong(timescaleAttr, 1);
        if (timescale <= 0) {
            timescale = 1;
        }
        long startNumber = parseLong(startNumberAttr, 1);
        if (media == null || media.isEmpty()) {
            return Collections.emptyList();
        }
        List<Segment> segments = new ArrayList<>();
        Element timeline = firstChildElement(template, "SegmentTimeline");
        if (timeline == null) {
            timeline = firstChildElement(adaptation, "SegmentTimeline");
        }
        if (timeline == null) {
            timeline = firstChildElement(representation, "SegmentTimeline");
        }
        if (timeline != null) {
            long time = 0;
            long number = startNumber;
            NodeList children = timeline.getChildNodes();
            for (int i = 0; i < children.getLength() && segments.size() < 2000; i++) {
                Node node = children.item(i);
                if (!(node instanceof Element) || !"S".equals(localName(node))) {
                    continue;
                }
                Element s = (Element) node;
                String tAttr = s.getAttribute("t");
                if (tAttr != null && !tAttr.isEmpty()) {
                    time = parseLong(tAttr, time);
                }
                long d = parseLong(s.getAttribute("d"), 0);
                if (d <= 0) {
                    continue;
                }
                long r = parseLong(s.getAttribute("r"), 0);
                if (r < 0) {
                    r = 0;
                }
                for (long k = 0; k <= r && segments.size() < 2000; k++) {
                    String url = resolve(base, replaceTemplate(media, repId, bandwidth, number, time));
                    segments.add(new Segment(url, time * 1000L / timescale, d * 1000L / timescale, number));
                    time += d;
                    number++;
                }
            }
            return segments;
        }
        long segmentDurationUnits = parseLong(durationAttr, 0);
        if (segmentDurationUnits <= 0) {
            return Collections.emptyList();
        }
        long segmentDurationMs = Math.max(1L, segmentDurationUnits * 1000L / timescale);
        long count;
        if (periodDurationMs > 0) {
            count = (periodDurationMs + segmentDurationMs - 1) / segmentDurationMs;
        } else {
            count = 100;
        }
        count = Math.min(count, 2000);
        for (long i = 0; i < count; i++) {
            long number = startNumber + i;
            long time = i * segmentDurationUnits;
            String url = resolve(base, replaceTemplate(media, repId, bandwidth, number, time));
            segments.add(new Segment(url, i * segmentDurationMs, segmentDurationMs, number));
        }
        return segments;
    }

    private static List<Segment> parseSegmentList(String base, Element list, long periodDurationMs) {
        String durationAttr = list.getAttribute("duration");
        String timescaleAttr = list.getAttribute("timescale");
        long timescale = parseLong(timescaleAttr, 1);
        if (timescale <= 0) {
            timescale = 1;
        }
        long durationUnits = parseLong(durationAttr, 0);
        long durationMs = durationUnits > 0 ? Math.max(1L, durationUnits * 1000L / timescale) : 0;
        List<Segment> segments = new ArrayList<>();
        NodeList children = list.getChildNodes();
        long startMs = 0;
        for (int i = 0; i < children.getLength() && segments.size() < 2000; i++) {
            Node node = children.item(i);
            if (!(node instanceof Element) || !"SegmentURL".equals(localName(node))) {
                continue;
            }
            Element s = (Element) node;
            String media = s.getAttribute("media");
            if (media == null || media.isEmpty()) {
                continue;
            }
            segments.add(new Segment(resolve(base, media), startMs, durationMs, i));
            startMs += durationMs;
        }
        return segments;
    }

    private static String replaceTemplate(String template, String repId, long bandwidth, long number, long time) {
        Matcher matcher = TEMPLATE_TOKEN.matcher(template);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String token = matcher.group(1);
            String widthGroup = matcher.group(2);
            String value;
            if ("RepresentationID".equals(token)) {
                value = repId == null ? "" : repId;
            } else if ("Bandwidth".equals(token)) {
                value = String.valueOf(bandwidth);
            } else if ("Time".equals(token)) {
                value = String.valueOf(time);
            } else {
                value = String.valueOf(number);
            }
            if (widthGroup != null && !"RepresentationID".equals(token) && !"Bandwidth".equals(token)) {
                try {
                    int width = Integer.parseInt(widthGroup);
                    value = String.format(Locale.US, "%0" + width + "d", parseLong(value, 0));
                } catch (Throwable ignored) {
                }
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static Element findVideoAdaptation(Element period) {
        Element first = null;
        NodeList children = period.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (!(node instanceof Element) || !"AdaptationSet".equals(localName(node))) {
                continue;
            }
            Element adaptation = (Element) node;
            if (first == null) {
                first = adaptation;
            }
            String contentType = adaptation.getAttribute("contentType");
            String mimeType = adaptation.getAttribute("mimeType");
            if ((contentType != null && contentType.contains("video"))
                    || (mimeType != null && mimeType.startsWith("video"))) {
                return adaptation;
            }
        }
        return first;
    }

    private static String attr(Element template, Element adaptation, Element representation, String name) {
        String value = template != null ? template.getAttribute(name) : "";
        if (value == null || value.isEmpty()) {
            value = adaptation != null ? adaptation.getAttribute(name) : "";
        }
        if (value == null || value.isEmpty()) {
            value = representation != null ? representation.getAttribute(name) : "";
        }
        return value == null ? "" : value;
    }

    private static Element firstChildElement(Element parent, String tagName) {
        if (parent == null) {
            return null;
        }
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node instanceof Element && tagName.equals(localName(node))) {
                return (Element) node;
            }
        }
        return null;
    }

    private static String firstChildText(Element parent, String tagName) {
        Element child = firstChildElement(parent, tagName);
        if (child == null) {
            return null;
        }
        String text = child.getTextContent();
        return text == null ? null : text.trim();
    }

    private static String localName(Node node) {
        String name = node.getNodeName();
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private static String resolveBase(String base, String reference) {
        if (reference == null || reference.isEmpty()) {
            return base;
        }
        try {
            return URI.create(base).resolve(reference).toString();
        } catch (Throwable ignored) {
            return base;
        }
    }

    private static String resolve(String base, String reference) {
        try {
            return URI.create(base).resolve(reference).toString();
        } catch (Throwable ignored) {
            return reference;
        }
    }

    private static long parseLong(String value, long fallback) {
        if (value == null || value.isEmpty()) {
            return fallback;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** 解析 ISO-8601 时长，如 PT1H2M3.5S / PT30S / P0DT0H1M0S。 */
    public static long parseIsoDurationMs(String value) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        String text = value.trim();
        if (!text.startsWith("P")) {
            return 0;
        }
        long totalMs = 0;
        boolean inTime = false;
        StringBuilder number = new StringBuilder();
        for (int i = 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 'T') {
                inTime = true;
                number.setLength(0);
                continue;
            }
            if (Character.isDigit(c) || c == '.') {
                number.append(c);
                continue;
            }
            double num = 0;
            if (number.length() > 0) {
                try {
                    num = Double.parseDouble(number.toString());
                } catch (NumberFormatException ignored) {
                }
                number.setLength(0);
            }
            if (!inTime) {
                if (c == 'D') {
                    totalMs += (long) (num * 24 * 3600 * 1000);
                } else if (c == 'W') {
                    totalMs += (long) (num * 7 * 24 * 3600 * 1000);
                }
            } else {
                if (c == 'H') {
                    totalMs += (long) (num * 3600 * 1000);
                } else if (c == 'M') {
                    totalMs += (long) (num * 60 * 1000);
                } else if (c == 'S') {
                    totalMs += (long) (num * 1000);
                }
            }
        }
        return totalMs;
    }

    /**
     * 选取预缓存分片：按时间窗口 [position-backward, position+forward] 过滤；
     * seek 前向/后向时只选目标位置之后的分片。
     */
    public static List<String> planSegments(DashManifest manifest, long positionMs, long forwardMs,
                                            long backwardMs, PreloadPlanner.Direction direction,
                                            boolean paused, boolean slowNetwork) {
        List<String> result = new ArrayList<>();
        if (manifest == null || manifest.segments.isEmpty()) {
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
        long windowStart = Math.max(0, positionMs - backward);
        long windowEnd = positionMs + forward;
        // 前向分片优先
        for (Segment s : manifest.segments) {
            if (s.startMs + s.durationMs <= positionMs) {
                continue;
            }
            if (s.startMs >= windowEnd && !result.isEmpty()) {
                break;
            }
            if (s.startMs < windowEnd) {
                result.add(s.url);
            }
        }
        if (backward > 0 && direction == PreloadPlanner.Direction.NONE) {
            List<String> back = new ArrayList<>();
            for (Segment s : manifest.segments) {
                if (s.startMs >= positionMs) {
                    break;
                }
                if (s.startMs + s.durationMs > windowStart) {
                    back.add(s.url);
                }
            }
            result.addAll(back);
        }
        return result;
    }
}
