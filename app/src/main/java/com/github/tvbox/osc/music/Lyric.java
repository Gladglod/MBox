package com.github.tvbox.osc.music;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * LRC 歌词解析。平台接口拿回来的都是标准 LRC（酷我那边在接口层转成 LRC），
 * 这里只负责：时间戳 → 毫秒 + 文本，并提供「当前播到第几行」的查找。
 */
public final class Lyric {
    public static class Line {
        public final long timeMs;
        public final String text;

        Line(long timeMs, String text) {
            this.timeMs = timeMs;
            this.text = text;
        }
    }

    private static final Pattern TAG =
            Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]");

    private Lyric() {
    }

    public static List<Line> parse(String lrc) {
        List<Line> result = new ArrayList<>();
        if (lrc == null || lrc.isEmpty()) return result;
        String[] rows = lrc.split("\\r?\\n");
        for (String row : rows) {
            Matcher matcher = TAG.matcher(row);
            int textStart = -1;
            long time = 0;
            boolean hasTag = false;
            while (matcher.find()) {
                hasTag = true;
                textStart = matcher.end();
                int minutes = Integer.parseInt(matcher.group(1));
                int seconds = Integer.parseInt(matcher.group(2));
                String fraction = matcher.group(3);
                long millis = 0;
                if (!isEmpty(fraction)) {
                    int digits = fraction.length();
                    int value = Integer.parseInt(fraction);
                    millis = digits == 1 ? value * 100 : digits == 2 ? value * 10 : value;
                }
                time = (minutes * 60L + seconds) * 1000L + millis;
            }
            if (!hasTag || textStart < 0) continue;
            String text = row.substring(textStart).trim();
            if (text.isEmpty()) continue;
            result.add(new Line(time, text));
        }
        Collections.sort(result, new Comparator<Line>() {
            @Override
            public int compare(Line a, Line b) {
                return Long.compare(a.timeMs, b.timeMs);
            }
        });
        return result;
    }

    /** 返回当前时间所在的歌词行；没到第一行时返回 -1 */
    public static int indexAt(List<Line> lines, long positionMs) {
        if (lines == null || lines.isEmpty()) return -1;
        int index = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).timeMs <= positionMs) index = i;
            else break;
        }
        return index;
    }

    private static boolean isEmpty(String text) {
        return text == null || text.length() == 0;
    }
}
