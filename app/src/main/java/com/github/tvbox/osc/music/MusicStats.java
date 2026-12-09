package com.github.tvbox.osc.music;

import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 听歌画像的统计计算。
 *
 * <p>口径按需求来：</p>
 * <ul>
 *   <li>有效播放：≥30 秒，或 ≥歌曲时长的 50%（{@link PlayHistory#isValidPlay}）；</li>
 *   <li>总时长不去重，歌曲数按 song_id 去重，活跃天数按自然日去重；</li>
 *   <li>时间跨度按本地时区的自然年 / 自然月 / 自然周，周一为周首；</li>
 *   <li>时段取 play_start 的小时数，0–23 聚合；</li>
 *   <li>曲风按标签统计，一首歌多个标签会重复计入占比。</li>
 * </ul>
 */
public final class MusicStats {

    public static final int PERIOD_YEAR = 0;
    public static final int PERIOD_MONTH = 1;
    public static final int PERIOD_WEEK = 2;

    private static final String[] WEEK_DAYS = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};

    private MusicStats() {
    }

    // ------------------------------------------------------------------ 周期

    public static class Period {
        public final int type;
        public final long startMs;
        public final long endMs;
        public final String title;

        Period(int type, long startMs, long endMs, String title) {
            this.type = type;
            this.startMs = startMs;
            this.endMs = endMs;
            this.title = title;
        }
    }

    /** 当前周期（今天所在的自然年 / 月 / 周） */
    public static Period currentPeriod(int type) {
        return period(type, System.currentTimeMillis(), 0);
    }

    /**
     * @param offset 0 表示当前周期，-1 表示上一个周期（环比要用）
     */
    public static Period period(int type, long timeMs, int offset) {
        Calendar calendar = Calendar.getInstance(Locale.CHINA);
        calendar.setTimeInMillis(timeMs);
        calendar.setFirstDayOfWeek(Calendar.MONDAY);
        calendar.set(Calendar.MILLISECOND, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        if (type == PERIOD_YEAR) {
            calendar.set(Calendar.DAY_OF_MONTH, 1);
            calendar.set(Calendar.MONTH, Calendar.JANUARY);
            calendar.add(Calendar.YEAR, offset);
            long start = calendar.getTimeInMillis();
            int year = calendar.get(Calendar.YEAR);
            calendar.add(Calendar.YEAR, 1);
            return new Period(type, start, calendar.getTimeInMillis(), year + "年");
        }
        if (type == PERIOD_MONTH) {
            calendar.set(Calendar.DAY_OF_MONTH, 1);
            calendar.add(Calendar.MONTH, offset);
            long start = calendar.getTimeInMillis();
            int year = calendar.get(Calendar.YEAR);
            int month = calendar.get(Calendar.MONTH) + 1;
            calendar.add(Calendar.MONTH, 1);
            return new Period(type, start, calendar.getTimeInMillis(),
                    year + "年" + month + "月");
        }
        // 周：先把日期退到本周一
        int dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK);
        int shift = dayOfWeek == Calendar.SUNDAY ? -6 : Calendar.MONDAY - dayOfWeek;
        calendar.add(Calendar.DAY_OF_MONTH, shift + offset * 7);
        long start = calendar.getTimeInMillis();
        int month = calendar.get(Calendar.MONTH) + 1;
        int day = calendar.get(Calendar.DAY_OF_MONTH);
        calendar.add(Calendar.DAY_OF_MONTH, 7);
        return new Period(type, start, calendar.getTimeInMillis(), month + "月" + day + "日那周");
    }

    // ------------------------------------------------------------------ 结果结构

    public static class TrendPoint {
        public String label;
        public long ms;
        public int count;

        TrendPoint(String label) {
            this.label = label;
        }
    }

    public static class TopSong {
        public String songId;
        public String source;
        public String title;
        public String artist;
        public String cover;
        public int count;
        public long ms;
    }

    public static class GenreSlice {
        public String name;
        public long ms;
        public int count;
    }

    public static class Result {
        public Period period;
        public long totalMs;
        public int playCount;
        public int songCount;
        public int activeDays;
        public long prevTotalMs;
        /** 环比百分比；上一个周期没有数据时为 0，用 hasPrev 判断 */
        public int ratioPercent;
        public boolean hasPrev;
        public List<TrendPoint> trend = new ArrayList<>();
        public List<TopSong> topSongs = new ArrayList<>();
        public int[] hourCounts = new int[24];
        public long[] hourMs = new long[24];
        public List<GenreSlice> genres = new ArrayList<>();
        /** 深夜（22:00–04:59）播放占比 */
        public int nightPercent;
        /** 周末人均播放次数高于工作日时为 true */
        public boolean weekendMoreActive;
        public int peakHour = -1;
        public String topArtist = "";
        public int topArtistCount;
        /** 全部历史总时长，我的页外面显示的就是它 */
        public long allTimeMs;
    }

    // ------------------------------------------------------------------ 计算

    public static Result compute(List<PlayRecord> all, int type) {
        Period period = currentPeriod(type);
        return compute(all, period);
    }

    public static Result compute(List<PlayRecord> all, Period period) {
        Result result = new Result();
        result.period = period;
        if (all == null) all = new ArrayList<>();
        result.allTimeMs = PlayHistory.totalPlayedMs(all);

        Map<String, TopSong> songMap = new LinkedHashMap<>();
        Map<String, int[]> dayMap = new HashMap<>();
        Map<String, long[]> genreMap = new LinkedHashMap<>();
        Map<String, Integer> artistMap = new HashMap<>();
        int weekendPlays = 0;
        int weekdayPlays = 0;
        int nightPlays = 0;
        int trendSize = trendSize(period);
        List<TrendPoint> trend = buildTrendLabels(period);
        long prevTotal = 0;
        // 上一个周期用「本周期开始前 1 毫秒」去反推，跨月天数不同也不会算错
        long prevBegin = period(period.type, period.startMs - 1, 0).startMs;

        Calendar calendar = Calendar.getInstance(Locale.CHINA);
        for (PlayRecord record : all) {
            if (record.startMs >= period.startMs && record.startMs < period.endMs) {
                result.playCount++;
                result.totalMs += Math.max(0, record.playedMs);

                calendar.setTimeInMillis(record.startMs);
                int hour = calendar.get(Calendar.HOUR_OF_DAY);
                result.hourCounts[hour]++;
                result.hourMs[hour] += Math.max(0, record.playedMs);
                if (hour >= 22 || hour < 5) nightPlays++;

                int dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK);
                if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) weekendPlays++;
                else weekdayPlays++;

                String dayKey = calendar.get(Calendar.YEAR) + "-" + calendar.get(Calendar.MONTH)
                        + "-" + calendar.get(Calendar.DAY_OF_MONTH);
                int[] dayCounter = dayMap.get(dayKey);
                if (dayCounter == null) dayMap.put(dayKey, new int[]{1});
                else dayCounter[0]++;

                int bucket = trendIndex(period, calendar);
                if (bucket >= 0 && bucket < trendSize) {
                    TrendPoint point = trend.get(bucket);
                    point.ms += Math.max(0, record.playedMs);
                    point.count++;
                }

                TopSong song = songMap.get(record.key());
                if (song == null) {
                    song = new TopSong();
                    song.songId = record.songId;
                    song.source = record.source;
                    song.title = record.title;
                    song.artist = record.artist;
                    song.cover = record.cover;
                    songMap.put(record.key(), song);
                }
                song.count++;
                song.ms += Math.max(0, record.playedMs);

                if (!TextUtils.isEmpty(record.artist)) {
                    Integer count = artistMap.get(record.artist);
                    artistMap.put(record.artist, count == null ? 1 : count + 1);
                }

                if (record.genres.isEmpty()) {
                    addGenre(genreMap, "其他", record.playedMs);
                } else {
                    // 多标签：每个标签都记一次，所以占比之和会超过 100%
                    for (String genre : record.genres) addGenre(genreMap, genre, record.playedMs);
                }
            } else if (record.startMs >= prevBegin && record.startMs < period.startMs) {
                prevTotal += Math.max(0, record.playedMs);
            }
        }

        result.trend = trend;
        result.songCount = songMap.size();
        result.activeDays = dayMap.size();
        result.prevTotalMs = prevTotal;
        result.hasPrev = prevTotal > 0;
        if (prevTotal > 0) {
            result.ratioPercent = Math.round((result.totalMs - prevTotal) * 100f / prevTotal);
        }
        if (result.playCount > 0) {
            result.nightPercent = Math.round(nightPlays * 100f / result.playCount);
        }
        result.weekendMoreActive = weekendPlays / 2f > weekdayPlays / 5f;

        result.topSongs = new ArrayList<>(songMap.values());
        // 这里不做截断：界面还要在「按次数 / 按时长」之间切换，
        // 先砍到 10 首的话，按时长排出来的就不是真正的时长 Top10 了
        Collections.sort(result.topSongs, new Comparator<TopSong>() {
            @Override
            public int compare(TopSong a, TopSong b) {
                if (b.count != a.count) return b.count - a.count;
                return Long.compare(b.ms, a.ms);
            }
        });

        for (Map.Entry<String, long[]> entry : genreMap.entrySet()) {
            GenreSlice slice = new GenreSlice();
            slice.name = entry.getKey();
            slice.ms = entry.getValue()[0];
            slice.count = (int) entry.getValue()[1];
            result.genres.add(slice);
        }
        Collections.sort(result.genres, new Comparator<GenreSlice>() {
            @Override
            public int compare(GenreSlice a, GenreSlice b) {
                return Long.compare(b.ms, a.ms);
            }
        });

        int peak = 0;
        for (int i = 1; i < 24; i++) {
            if (result.hourCounts[i] > result.hourCounts[peak]) peak = i;
        }
        result.peakHour = result.playCount > 0 ? peak : -1;

        int bestArtistCount = 0;
        for (Map.Entry<String, Integer> entry : artistMap.entrySet()) {
            if (entry.getValue() > bestArtistCount) {
                bestArtistCount = entry.getValue();
                result.topArtist = entry.getKey();
            }
        }
        result.topArtistCount = bestArtistCount;
        return result;
    }

    private static void addGenre(Map<String, long[]> map, String name, long ms) {
        long[] value = map.get(name);
        if (value == null) {
            map.put(name, new long[]{Math.max(0, ms), 1});
        } else {
            value[0] += Math.max(0, ms);
            value[1]++;
        }
    }

    private static int trendSize(Period period) {
        if (period.type == PERIOD_YEAR) return 12;
        if (period.type == PERIOD_MONTH) {
            Calendar calendar = Calendar.getInstance(Locale.CHINA);
            calendar.setTimeInMillis(period.startMs);
            return calendar.getActualMaximum(Calendar.DAY_OF_MONTH);
        }
        return 7;
    }

    private static List<TrendPoint> buildTrendLabels(Period period) {
        List<TrendPoint> points = new ArrayList<>();
        if (period.type == PERIOD_YEAR) {
            for (int i = 1; i <= 12; i++) points.add(new TrendPoint(i + "月"));
        } else if (period.type == PERIOD_MONTH) {
            int days = trendSize(period);
            for (int i = 1; i <= days; i++) points.add(new TrendPoint(String.valueOf(i)));
        } else {
            for (String day : WEEK_DAYS) points.add(new TrendPoint(day));
        }
        return points;
    }

    private static int trendIndex(Period period, Calendar calendar) {
        if (period.type == PERIOD_YEAR) return calendar.get(Calendar.MONTH);
        if (period.type == PERIOD_MONTH) return calendar.get(Calendar.DAY_OF_MONTH) - 1;
        int dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK);
        // Calendar 里周日是 1，换算成「周一=0」
        return dayOfWeek == Calendar.SUNDAY ? 6 : dayOfWeek - Calendar.MONDAY;
    }

    // ------------------------------------------------------------------ 曲风标签

    /** 关键词 → 曲风。多标签会全部命中，用来演示「多标签拆分统计」 */
    private static final String[][] GENRE_RULES = {
            {"dj", "电子"},
            {"remix", "电子"},
            {"电音", "电子"},
            {"电鼓", "电子"},
            {"mashup", "电子"},
            {"古风", "古风"},
            {"国风", "古风"},
            {"戏腔", "古风"},
            {"汉服", "古风"},
            {"钢琴", "纯音乐"},
            {"纯音乐", "纯音乐"},
            {"轻音乐", "纯音乐"},
            {"instrumental", "纯音乐"},
            {"bgm", "纯音乐"},
            {"摇滚", "摇滚"},
            {"rock", "摇滚"},
            {"metal", "摇滚"},
            {"民谣", "民谣"},
            {"folk", "民谣"},
            {"说唱", "说唱"},
            {"rap", "说唱"},
            {"hiphop", "说唱"},
            {"hip-hop", "说唱"},
            {"live", "现场"},
            {"现场", "现场"},
            {"演唱会", "现场"},
            {"爵士", "爵士"},
            {"jazz", "爵士"},
            {"蓝调", "爵士"},
            {"blues", "爵士"},
            {"儿歌", "儿童"},
            {"童声", "儿童"},
            {"动画", "二次元"},
            {"动漫", "二次元"},
            {"acg", "二次元"},
            {"二次元", "二次元"},
            {"抖音", "网络热歌"},
            {"热歌", "网络热歌"},
            {"车载", "车载"},
            {"伤感", "抒情"},
            {"治愈", "抒情"},
            {"抒情", "抒情"},
            {"慢歌", "抒情"},
    };

    /**
     * 猜曲风：平台接口不返回曲风，只能从歌名 / 专辑 / 来源歌单名里找关键词。
     * 一个都没命中就归到「其他」。
     *
     * @param scene 这首歌是从哪个歌单 / 榜单点进来的，歌单名往往就是风格（如「车载劲爆DJ」）
     */
    public static List<String> guessGenres(String title, String album, String scene) {
        StringBuilder haystack = new StringBuilder();
        if (title != null) haystack.append(title.toLowerCase(Locale.ROOT)).append(' ');
        if (album != null) haystack.append(album.toLowerCase(Locale.ROOT)).append(' ');
        if (scene != null) haystack.append(scene.toLowerCase(Locale.ROOT));
        String text = haystack.toString();
        List<String> genres = new ArrayList<>();
        if (TextUtils.isEmpty(text.trim())) return genres;
        for (String[] rule : GENRE_RULES) {
            if (text.contains(rule[0]) && !genres.contains(rule[1])) genres.add(rule[1]);
        }
        return genres;
    }
}
