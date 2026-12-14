package com.github.tvbox.osc.music;

import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 音源「负载均衡 + 熔断」。
 *
 * <p>参考 LX Music 的切源思路：先试当前源，失败后按歌名/歌手去别的平台找，
 * 每个平台只试一次。这里额外补两件事：</p>
 * <ul>
 *   <li>连续失败的平台先冷却一段时间，切歌、加载歌词时不再第一时间打它；</li>
 *   <li>健康平台之间按实际使用次数轮转，避免永远只用第一个。</li>
 * </ul>
 *
 * <p>播放地址（url）和歌词（lyric）分开统计：一个平台播放链接失效，不代表
 * 它的歌词也一定拿不到。</p>
 */
public final class MusicSourceBalancer {
    public static final String LANE_URL = "url";
    public static final String LANE_LYRIC = "lyric";

    /** 连续失败几次后熔断 */
    private static final int FAIL_THRESHOLD = 2;
    private static final long BASE_COOLDOWN_MS = 30_000L;
    private static final long MAX_COOLDOWN_MS = 5 * 60_000L;

    private static final String[] AGGREGATE_WORDS = {
            "聚合", "合集", "多源", "aggregate", "allinone", "all-in-one", "union"
    };

    /**
     * 这些是「这首歌没有」，不是「这个平台坏了」。
     * 不能拿它们去熔断平台，否则一首冷门歌会把所有源都冷却，
     * 后面本来有源的歌也跟着播不了。
     */
    private static final String[] CONTENT_MISS = {
            "没有返回播放地址", "没有音源支持", "没有找到同款", "没有找到歌词",
            "解析失败", "音源已关闭", "not found", "没有可播放"
    };

    private static class Health {
        int failures;
        long coolDownUntil;
        long used;
        long lastSuccess;
    }

    private final Map<String, Health> urlHealth = new HashMap<>();
    private final Map<String, Health> lyricHealth = new HashMap<>();

    private Map<String, Health> lane(String lane) {
        return LANE_LYRIC.equals(lane) ? lyricHealth : urlHealth;
    }

    /** 解析成功：清空失败计数，并立刻解除熔断 */
    public void recordSuccess(String source, String lane) {
        if (TextUtils.isEmpty(source)) return;
        Health health = lane(lane).get(source);
        if (health == null) {
            health = new Health();
            lane(lane).put(source, health);
        }
        health.failures = 0;
        health.coolDownUntil = 0;
        health.lastSuccess = System.currentTimeMillis();
    }

    /**
     * 解析失败。连续失败达到阈值后按 30s → 60s → 120s…封顶 5 分钟冷却。
     * 限流（429 / 请求过于频繁）直接冷却，因为它比「没有这首歌」更需要歇一下。
     */
    public void recordFailure(String source, String lane, String error) {
        if (TextUtils.isEmpty(source)) return;
        if (isContentMiss(error)) return;
        Health health = lane(lane).get(source);
        if (health == null) {
            health = new Health();
            lane(lane).put(source, health);
        }
        health.failures++;
        boolean limited = isRateLimited(error);
        if (limited) health.failures = Math.max(health.failures, FAIL_THRESHOLD);
        if (health.failures >= FAIL_THRESHOLD) {
            long backoff = BASE_COOLDOWN_MS << Math.min(4, health.failures - FAIL_THRESHOLD);
            health.coolDownUntil = Math.min(System.currentTimeMillis() + backoff,
                    System.currentTimeMillis() + MAX_COOLDOWN_MS);
        }
    }

    private static boolean isContentMiss(String error) {
        if (TextUtils.isEmpty(error)) return false;
        String value = error.toLowerCase(Locale.ROOT);
        for (String word : CONTENT_MISS) {
            if (value.contains(word.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    /** 记录一次实际请求，供轮转排序使用 */
    public void markUsed(String source, String lane) {
        if (TextUtils.isEmpty(source)) return;
        Health health = lane(lane).get(source);
        if (health == null) {
            health = new Health();
            lane(lane).put(source, health);
        }
        health.used++;
    }

    public boolean isCoolingDown(String source, String lane) {
        if (TextUtils.isEmpty(source)) return false;
        Health health = lane(lane).get(source);
        return health != null && health.coolDownUntil > System.currentTimeMillis();
    }

    public long cooldownSeconds(String source, String lane) {
        Health health = lane(lane).get(source);
        if (health == null) return 0;
        return Math.max(0, (health.coolDownUntil - System.currentTimeMillis() + 999) / 1000);
    }

    /**
     * 按健康度和轮转次数给平台排序，去重。
     *
     * <p>preferred（曲目原本的平台）在健康时排第一，保持「先试原平台」的习惯；
     * 熔断中的平台排到最后，只有在所有平台都熔断时才会被迫再试。</p>
     */
    public List<String> rank(List<String> sources, String lane, String preferred) {
        final Map<String, Health> healthMap = lane(lane);
        final List<String> result = new ArrayList<>();
        if (sources != null) {
            for (String source : sources) {
                if (!TextUtils.isEmpty(source) && !result.contains(source)) result.add(source);
            }
        }
        final long now = System.currentTimeMillis();
        Collections.sort(result, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                boolean preferredA = TextUtils.equals(a, preferred);
                boolean preferredB = TextUtils.equals(b, preferred);
                if (preferredA != preferredB) return preferredA ? -1 : 1;
                Health ha = healthMap.get(a);
                Health hb = healthMap.get(b);
                boolean coolA = ha != null && ha.coolDownUntil > now;
                boolean coolB = hb != null && hb.coolDownUntil > now;
                if (coolA != coolB) return coolA ? 1 : -1;
                int failA = ha == null ? 0 : ha.failures;
                int failB = hb == null ? 0 : hb.failures;
                if (failA != failB) return Integer.compare(failA, failB);
                long usedA = ha == null ? 0 : ha.used;
                long usedB = hb == null ? 0 : hb.used;
                if (usedA != usedB) return Long.compare(usedA, usedB);
                return a.compareTo(b);
            }
        });
        return result;
    }

    /** 是否限流类错误：LX 遇到这类错误不切源，而是等几秒重试 */
    public static boolean isRateLimited(String error) {
        if (TextUtils.isEmpty(error)) return false;
        String value = error.toLowerCase(Locale.ROOT);
        return value.contains("429")
                || value.contains("too many requests")
                || value.contains("rate limit")
                || value.contains("请求过多")
                || value.contains("请求频繁")
                || value.contains("访问频繁")
                || value.contains("操作频繁")
                || value.contains("限流");
    }

    /**
     * 聚合源自带内部切源/重试，外层不该再叠一堆跨平台尝试。
     * 脚本可以在 inited 里显式声明 aggregate，这里再按名字兜底认一遍。
     */
    public static boolean isAggregate(String... names) {
        if (names == null) return false;
        for (String name : names) {
            if (TextUtils.isEmpty(name)) continue;
            String value = name.toLowerCase(Locale.ROOT);
            for (String word : AGGREGATE_WORDS) {
                if (value.contains(word)) return true;
            }
        }
        return false;
    }

    public void reset() {
        urlHealth.clear();
        lyricHealth.clear();
    }
}
