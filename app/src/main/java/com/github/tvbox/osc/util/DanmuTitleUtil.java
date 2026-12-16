package com.github.tvbox.osc.util;

import android.net.Uri;
import android.text.TextUtils;

import com.github.tvbox.osc.bean.DanmuGroup;
import com.github.tvbox.osc.bean.DanmuSearchResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 弹幕搜索结果整理：
 * 取消关键词过滤、去重、合并与标题改写，接口返回什么就展示什么；
 * 这里只负责按接口返回的剧名（animeTitle）原样分组，组内保持接口返回顺序。
 */
public final class DanmuTitleUtil {

    /** 第3集 / 第03话 / 第十二集 */
    private static final Pattern P_EP_CN =
            Pattern.compile("第\\s*([0-9]{1,4}|[一二三四五六七八九十]{1,3})\\s*[集话話回期章篇]");
    /** 03集 / 03话 */
    private static final Pattern P_EP_SUFFIX = Pattern.compile("([0-9]{1,4})\\s*[集话話回期章篇]");
    /** EP03 / E03 */
    private static final Pattern P_EP_EN = Pattern.compile("(?i)\\bEP?\\.?\\s*([0-9]{1,4})\\b");
    /** 第3季 / 第三部 / 第3篇 */
    private static final Pattern P_SEASON_CN =
            Pattern.compile("第\\s*([0-9]{1,3}|[一二三四五六七八九十]{1,3})\\s*[季部篇]");
    /** Season 3 / S03 */
    private static final Pattern P_SEASON_EN = Pattern.compile("(?i)\\bSEASON\\s*([0-9]{1,3})\\b|\\bS([0-9]{1,3})\\b");
    /** 裸数字（「天下 03」这种没有「第…集」字样的标题）；不匹配长数字片段，避免把 1080P、年份当集数 */
    private static final Pattern P_BARE_NUMBER = Pattern.compile("(?<![0-9])[0-9]{1,3}(?![0-9])");
    /** 日期（综艺单集标题常带录制/播出日期）：20220128 / 2022-01-28 / 2022.1.28 / 2022年1月28日 */
    private static final Pattern P_DATE = Pattern.compile(
            "(?<![0-9])20[0-9]{2}[-/.年]\\s*[0-9]{1,2}[-/.月]\\s*[0-9]{1,2}日?(?![0-9])"
                    + "|(?<![0-9])20[0-9]{6}(?![0-9])");
    /** 标题头部成段的括号标注：【综艺】 / 【qq】 / （高清） 这类 */
    private static final Pattern P_BRACKET_HEAD =
            Pattern.compile("^[\\(（\\[【][^\\)）\\]】]*[\\)）\\]】]");
    /** 标题头部的来源标注：from 360 / From qq 这类 */
    private static final Pattern P_FROM_HEAD = Pattern.compile("(?i)^[\\s]*from\\s+\\S+");

    private DanmuTitleUtil() {
    }

    /**
     * 按接口返回原样分组：
     * <ol>
     *     <li>接口带了 animeTitle 的，按原始 animeTitle 整部聚合（不做去重、不合并同名、不改写标题）；</li>
     *     <li>接口没带剧名的（自定义平铺源），按来源聚成一组，标题沿用搜索词；</li>
     *     <li>组内保持接口返回的顺序，不做排序与过滤。</li>
     * </ol>
     */
    public static List<DanmuGroup> group(List<DanmuSearchResult> results, String keyword) {
        List<DanmuGroup> groups = new ArrayList<>();
        if (results == null || results.isEmpty()) return groups;
        String title = keyword == null ? "" : keyword.trim();

        Map<String, DanmuGroup> index = new LinkedHashMap<>();
        for (DanmuSearchResult item : results) {
            if (item == null) continue;
            String anime = item.getAnime();
            boolean byAnime = !TextUtils.isEmpty(anime);
            String key = byAnime ? "anime|" + anime : "source|" + item.getSource();
            DanmuGroup group = index.get(key);
            if (group == null) {
                String showName = byAnime ? anime : (TextUtils.isEmpty(title) ? item.getSource() : title);
                group = new DanmuGroup(showName, item.getSource());
                index.put(key, group);
            }
            if (TextUtils.isEmpty(group.getType()) && !TextUtils.isEmpty(item.getAnimeType())) {
                group.setType(item.getAnimeType());
            }
            group.add(item);
        }
        groups.addAll(index.values());
        return groups;
    }

    /** 来源标识：取接口域名，取不到时按内置/自定义兜底 */
    public static String sourceOf(String url, boolean builtIn) {
        if (!TextUtils.isEmpty(url)) {
            try {
                String host = Uri.parse(url).getHost();
                if (!TextUtils.isEmpty(host)) return host;
            } catch (Throwable ignored) {
            }
        }
        return builtIn ? "内置弹幕" : "自定义源";
    }

    /** 关键字里的剧集名部分：「天下3」→「天下」，「天下 第三季」→「天下」 */
    public static String keywordBase(String keyword) {
        String text = compact(keyword);
        if (TextUtils.isEmpty(text)) return "";
        Matcher matcher = P_SEASON_CN.matcher(text);
        if (matcher.find()) return text.substring(0, matcher.start());
        int end = text.length();
        while (end > 0 && Character.isDigit(text.charAt(end - 1))) end--;
        return text.substring(0, end);
    }

    /** 关键字里的季数：「天下3」→ 3，「天下第三季」→ 3，没有则 0 */
    public static int keywordSeason(String keyword) {
        String text = compact(keyword);
        if (TextUtils.isEmpty(text)) return 0;
        Matcher matcher = P_SEASON_CN.matcher(text);
        if (matcher.find()) return toNumber(matcher.group(1));
        int end = text.length();
        int start = end;
        while (start > 0 && Character.isDigit(text.charAt(start - 1))) start--;
        if (start < end) {
            try {
                int value = Integer.parseInt(text.substring(start, end));
                // 季数不会太大，尾部是年份之类的数字就不当季数用
                return value > 0 && value <= 20 ? value : 0;
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    /** 从一条结果标题里读出季数，读不到返回 0 */
    public static int seasonOf(String raw) {
        String text = normalize(raw);
        Matcher matcher = P_SEASON_CN.matcher(text);
        if (matcher.find()) return toNumber(matcher.group(1));
        matcher = P_SEASON_EN.matcher(text);
        if (matcher.find()) {
            String value = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            return toNumber(value);
        }
        return 0;
    }

    /** 从一条结果标题里读出集数，读不到返回 0 */
    public static int episodeOf(String raw, String keyword) {
        String text = normalize(raw);
        Matcher matcher = P_EP_CN.matcher(text);
        if (matcher.find()) return toNumber(matcher.group(1));
        matcher = P_EP_SUFFIX.matcher(text);
        if (matcher.find()) return toNumber(matcher.group(1));
        matcher = P_EP_EN.matcher(text);
        if (matcher.find()) return toNumber(matcher.group(1));
        // 「天下 03」「S01E03」这种没有标记词的：取剧集名之后最后一个数字当集数
        String tail = text;
        String base = keywordBase(keyword);
        if (!TextUtils.isEmpty(base)) {
            int from = text.indexOf(base);
            if (from >= 0) tail = text.substring(from + base.length());
        }
        Matcher numbers = P_BARE_NUMBER.matcher(tail);
        int last = 0;
        while (numbers.find()) {
            int value = toNumber(numbers.group());
            if (value > 0) last = value;
        }
        return last;
    }

    /**
     * 综艺等节目单集标题的显示整理（只改显示，不改加载用的原始标题）：
     * <ol>
     *     <li>去掉头部成段的来源标注：「【综艺】from 360 【qq】 第1期…」→「第1期…」；</li>
     *     <li>标题里的日期提到最前面（「第1期 … 2023-08-13期」→「20230813 第1期 …」），按日期找期数更直观。</li>
     * </ol>
     * 没有日期也没有头部标注的标题原样返回。
     */
    public static String displayTitle(String raw) {
        String text = stripSourcePrefix(normalize(raw));
        if (TextUtils.isEmpty(text)) return text;
        Matcher matcher = P_DATE.matcher(text);
        if (!matcher.find()) return text;
        String digits = compactDate(matcher.group());
        if (TextUtils.isEmpty(digits) || text.startsWith(digits)) return text;
        String head = text.substring(0, matcher.start()).trim();
        String tail = text.substring(matcher.end()).trim();
        // 日期后面如果只剩「期 / 集」标记词，是日期自带的「…期」尾巴，一并去掉
        if (tail.matches("^[期集][\\s:：，,·.．-]*$")) tail = "";
        StringBuilder display = new StringBuilder(digits);
        if (!TextUtils.isEmpty(head)) display.append(' ').append(head);
        if (!TextUtils.isEmpty(tail)) display.append(' ').append(tail);
        return display.toString().replaceAll("\\s{2,}", " ").trim();
    }

    /**
     * 去掉标题头部成段的来源标注：「【综艺】from 360 【qq】 第1期…」→「第1期…」。
     * 只从头部连续地摘，遇到真正的标题内容就停，避免误伤正文里的括号段。
     */
    private static String stripSourcePrefix(String text) {
        String result = text;
        while (true) {
            String trimmed = result.replaceFirst("^[\\s\\-–—:：|｜]+", "");
            Matcher bracket = P_BRACKET_HEAD.matcher(trimmed);
            if (bracket.find()) {
                result = trimmed.substring(bracket.end());
                continue;
            }
            Matcher from = P_FROM_HEAD.matcher(trimmed);
            if (from.find()) {
                result = trimmed.substring(from.end());
                continue;
            }
            return trimmed;
        }
    }

    /** 日期统一成 20220128 的 8 位形式，解析不出返回空 */
    private static String compactDate(String matched) {
        String digits = matched.replaceAll("[^0-9]", "");
        if (digits.length() == matched.length()) {
            // 纯数字形式，8 位才算日期
            return digits.length() == 8 ? digits : "";
        }
        // 带分隔符的形式：2022-01-28 / 2022年1月28日 → 补零成 8 位
        String[] parts = matched.split("[-/.年月日\\s]+");
        if (parts.length != 3) return "";
        try {
            return String.format(java.util.Locale.US, "%04d%02d%02d",
                    Integer.parseInt(parts[0].trim()),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim()));
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** 全角转半角 + 去首尾空白 */
    public static String normalize(String text) {
        if (text == null) return "";
        StringBuilder builder = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch >= 0xFF01 && ch <= 0xFF5E) builder.append((char) (ch - 0xFEE0));
            else if (ch == 0x3000) builder.append(' ');
            else builder.append(ch);
        }
        return builder.toString().trim();
    }

    /** 去掉空白、括号段（含内容）与常见分隔符，便于做包含判断 */
    public static String compact(String text) {
        String normalized = normalize(text);
        // 「天下3(2023)」「【高清】狂飙」这类括注直接整段丢掉
        normalized = normalized.replaceAll("[\\(（\\[【][^\\)）\\]】]*[\\)）\\]】]", "");
        StringBuilder builder = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char ch = normalized.charAt(i);
            if (Character.isWhitespace(ch)) continue;
            if ("-_·|,，.。:：;；/\\()（）[]【】<>《》\"'“”‘’".indexOf(ch) >= 0) continue;
            builder.append(ch);
        }
        return builder.toString();
    }

    private static int toNumber(String value) {
        if (TextUtils.isEmpty(value)) return 0;
        try {
            return Integer.parseInt(value);
        } catch (Throwable ignored) {
            return chineseToNumber(value);
        }
    }

    /** 只处理 1~99 的中文数字，够用 */
    private static int chineseToNumber(String value) {
        if (TextUtils.isEmpty(value)) return 0;
        final String digits = "零一二三四五六七八九";
        int result = 0;
        int current = 0;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '十') {
                if (current == 0) current = 1;
                result += current * 10;
                current = 0;
            } else {
                int digit = digits.indexOf(ch);
                if (digit < 0) return 0;
                current = digit;
            }
        }
        return result + current;
    }
}
