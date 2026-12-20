package com.github.tvbox.osc.music;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 歌词解析。
 *
 * <p>支持三种格式，都是各平台公开接口实际会返回的：</p>
 * <ul>
 *   <li>标准 LRC：{@code [mm:ss.xx]文本}，只有行级时间；</li>
 *   <li>增强 LRC：{@code [mm:ss.xx]<mm:ss.xx>字<mm:ss.xx>字}，行内带逐字时间；</li>
 *   <li>网易云 yrc：{@code [行开始,行时长](字开始,字时长,0)字(字开始,字时长,0)字}，逐字。</li>
 * </ul>
 *
 * <p>没有逐字时间的行，{@link #ensureWordTiming(List)} 会按行时长和字数均分补一份，
 * 这样「逐字高亮」对所有歌都能用，只是精度不如平台原生逐字。</p>
 */
public final class Lyric {

    /** 一个字（或一小段不能被拆开的文本）的时间片 */
    public static class Word {
        public final long startMs;
        public final long endMs;
        public final String text;

        Word(long startMs, long endMs, String text) {
            this.startMs = startMs;
            this.endMs = Math.max(startMs, endMs);
            this.text = text;
        }
    }

    public static class Line {
        public final long timeMs;
        /** 行结束时间：下一行开始时间，或平台给的时长 */
        public long endMs;
        public final String text;
        /** 逐字时间片；空表示这行没有逐字数据 */
        public final List<Word> words;

        Line(long timeMs, long endMs, String text, List<Word> words) {
            this.timeMs = timeMs;
            this.endMs = Math.max(timeMs, endMs);
            this.text = text;
            this.words = words == null ? new ArrayList<Word>() : words;
        }

        public boolean hasWords() {
            return !words.isEmpty();
        }
    }

    private static final Pattern TAG =
            Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]");
    /** yrc 行头：[开始毫秒,时长毫秒] */
    private static final Pattern YRC_HEAD = Pattern.compile("^\\[(\\d+),(\\d+)\\]");
    /** yrc 字片：(开始毫秒,时长毫秒,0)文本 */
    private static final Pattern YRC_WORD = Pattern.compile("\\((\\d+),(\\d+),-?\\d+\\)([^()]*)");
    /** 增强 LRC 的行内标签：<mm:ss.xx> */
    private static final Pattern ENH_TAG =
            Pattern.compile("<(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?>");

    private Lyric() {
    }

    /** 自动识别格式后解析 */
    public static List<Line> parse(String text) {
        if (text == null || text.isEmpty()) return new ArrayList<>();
        if (YRC_HEAD.matcher(text.trim()).find() && text.contains("](")) {
            List<Line> yrc = parseYrc(text);
            if (!yrc.isEmpty()) return yrc;
        }
        return parseLrc(text);
    }

    /** 标准 / 增强 LRC */
    public static List<Line> parseLrc(String lrc) {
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
                time = tagToMillis(matcher.group(1), matcher.group(2), matcher.group(3));
            }
            if (!hasTag || textStart < 0) continue;
            String body = row.substring(textStart);
            List<Word> words = parseEnhancedWords(body);
            String text = stripEnhancedTags(body).trim();
            if (text.isEmpty()) continue;
            result.add(new Line(time, time, text, words));
        }
        sortAndFillEnd(result);
        return result;
    }

    /** 网易云 yrc：行级 + 逐字都有 */
    public static List<Line> parseYrc(String yrc) {
        List<Line> result = new ArrayList<>();
        if (yrc == null || yrc.isEmpty()) return result;
        String[] rows = yrc.split("\\r?\\n");
        for (String row : rows) {
            Matcher head = YRC_HEAD.matcher(row.trim());
            if (!head.find()) continue;
            long lineStart = parseLong(head.group(1));
            long lineDuration = parseLong(head.group(2));
            String body = row.trim().substring(head.end());

            List<Word> words = new ArrayList<>();
            Matcher word = YRC_WORD.matcher(body);
            StringBuilder text = new StringBuilder();
            while (word.find()) {
                long start = parseLong(word.group(1));
                long duration = parseLong(word.group(2));
                String piece = word.group(3);
                if (piece == null) piece = "";
                if (piece.isEmpty()) continue;
                words.add(new Word(start, start + duration, piece));
                text.append(piece);
            }
            String plain = text.toString().trim();
            if (plain.isEmpty()) continue;
            // 元信息行（作词/作曲…）所有字片时间都是 0，去掉逐字但保留文本
            boolean meta = true;
            for (Word piece : words) {
                if (piece.startMs > 0) {
                    meta = false;
                    break;
                }
            }
            result.add(new Line(lineStart, lineStart + lineDuration, plain,
                    meta ? new ArrayList<Word>() : words));
        }
        sortAndFillEnd(result);
        return result;
    }

    /** 没有逐字时间的行，按字数均分出行内时间，用于「逐字高亮」降级 */
    public static void ensureWordTiming(List<Line> lines) {
        if (lines == null) return;
        for (Line line : lines) {
            if (line.hasWords()) continue;
            if (line.text.isEmpty()) continue;
            long start = line.timeMs;
            long end = line.endMs > start ? line.endMs : start + 3000;
            // 行太长时按字数分，保证每个字至少有一点时间
            int count = line.text.length();
            if (count <= 0) continue;
            long span = Math.max(count * 60L, end - start);
            long step = span / count;
            if (step <= 0) step = 1;
            List<Word> words = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                long wordStart = start + step * i;
                words.add(new Word(wordStart, wordStart + step,
                        line.text.substring(i, i + 1)));
            }
            line.words.clear();
            line.words.addAll(words);
        }
    }

    /**
     * 合并行级 LRC 和逐字 yrc：以 LRC 的行为准（它行更全，元信息行也在），
     * 把 yrc 里时间对得上的逐字挂到对应行上。
     *
     * <p>两个接口对同一首歌返回的行不完全一样：yrc 会漏掉一些元信息行甚至个别歌词行，
     * 所以不能直接拿 yrc 当歌词主体。</p>
     */
    public static List<Line> merge(String lrc, String yrc) {
        List<Line> lines = parseLrc(lrc);
        List<Line> wordLines = parseYrc(yrc);
        if (lines.isEmpty()) return wordLines;
        if (wordLines.isEmpty()) return lines;
        for (Line line : lines) {
            for (Line wordLine : wordLines) {
                if (Math.abs(wordLine.timeMs - line.timeMs) > 500) continue;
                if (!wordLine.hasWords()) continue;
                line.words.clear();
                line.words.addAll(wordLine.words);
                if (wordLine.endMs > wordLine.timeMs) line.endMs = wordLine.endMs;
                break;
            }
        }
        sortAndFillEnd(lines);
        return lines;
    }

    /** 歌词最后一行的结束时间；用来和歌曲时长比对，判断歌词是否只有半截 */
    public static long lastTimeMs(List<Line> lines) {
        if (lines == null || lines.isEmpty()) return 0L;
        long max = 0L;
        for (Line line : lines) {
            if (line.timeMs > max) max = line.timeMs;
            if (line.endMs > max) max = line.endMs;
            for (Word word : line.words) {
                if (word.endMs > max) max = word.endMs;
            }
        }
        return max;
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

    /** 当前唱到第几个字；还没开始返回 -1 */
    public static int wordIndexAt(Line line, long positionMs) {
        if (line == null || !line.hasWords()) return -1;
        int index = -1;
        for (int i = 0; i < line.words.size(); i++) {
            if (line.words.get(i).startMs <= positionMs) index = i;
            else break;
        }
        return index;
    }

    // ------------------------------------------------------------------ 内部

    private static void sortAndFillEnd(List<Line> lines) {
        Collections.sort(lines, new Comparator<Line>() {
            @Override
            public int compare(Line a, Line b) {
                return Long.compare(a.timeMs, b.timeMs);
            }
        });
        for (int i = 0; i < lines.size(); i++) {
            Line current = lines.get(i);
            long nextStart = i + 1 < lines.size() ? lines.get(i + 1).timeMs : 0;
            if (nextStart > current.timeMs) {
                // 下一行开始时间更可靠；平台给的时长只作为最后一行兜底
                current.endMs = nextStart;
            } else if (current.endMs <= current.timeMs) {
                current.endMs = current.timeMs + 3000;
            }
        }
    }

    /** 增强 LRC 的行内 <mm:ss.xx> 标签 → 逐字时间片 */
    private static List<Word> parseEnhancedWords(String body) {
        List<Word> words = new ArrayList<>();
        if (body == null || body.indexOf('<') < 0) return words;
        Matcher matcher = ENH_TAG.matcher(body);
        List<Long> times = new ArrayList<>();
        List<Integer> starts = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        while (matcher.find()) {
            times.add(tagToMillis(matcher.group(1), matcher.group(2), matcher.group(3)));
            starts.add(matcher.start());
            ends.add(matcher.end());
        }
        if (times.size() < 2) return words;
        for (int i = 0; i < times.size(); i++) {
            int from = ends.get(i);
            int to = i + 1 < starts.size() ? starts.get(i + 1) : body.length();
            if (to <= from) continue;
            String piece = body.substring(from, to);
            if (piece.isEmpty()) continue;
            long start = times.get(i);
            long end = i + 1 < times.size() ? times.get(i + 1) : start + 300;
            words.add(new Word(start, end, piece));
        }
        return words;
    }

    private static String stripEnhancedTags(String body) {
        if (body == null || body.indexOf('<') < 0) return body == null ? "" : body;
        return ENH_TAG.matcher(body).replaceAll("");
    }

    private static long tagToMillis(String minutes, String seconds, String fraction) {
        long value = (parseLong(minutes) * 60L + parseLong(seconds)) * 1000L;
        if (fraction != null && !fraction.isEmpty()) {
            int digits = fraction.length();
            long raw = parseLong(fraction);
            value += digits == 1 ? raw * 100 : digits == 2 ? raw * 10 : raw;
        }
        return value;
    }

    private static long parseLong(String value) {
        if (value == null || value.isEmpty()) return 0;
        try {
            return Long.parseLong(value);
        } catch (Throwable ignored) {
            return 0;
        }
    }
}
