package com.github.tvbox.osc.util;

import com.github.tvbox.osc.bean.VodInfo;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 选集名称识别：区分「纯编号」与「带剧名的标题」。
 *
 * <p>选集列表抽屉 / 缓存选集抽屉在纯编号时保持多列网格；
 * 只要存在带剧名的选集，就改为每行一列，避免标题被截断或只剩编号。</p>
 */
public class EpisodeNameUtil {

    /**
     * 简单编号：1 / 01 / 001、第1集 / 第01话 / 第1期、EP01 / E01 / Episode 1、
     * 一 / 第一集 等；允许前后空白与结尾的 . / 、。
     */
    private static final Pattern SIMPLE_EPISODE_PATTERN = Pattern.compile(
            "^\\s*(?:(?:第|episode|ep|e)\\s*)?([0-9]+|[一二三四五六七八九十百千零两]+)\\s*(?:集|话|期|回|部|篇|章|节)?\\s*[.、]?\\s*$",
            Pattern.CASE_INSENSITIVE);

    private EpisodeNameUtil() {
    }

    /** 是否只是简单编号（空名按简单编号处理，沿用原网格排版） */
    public static boolean isSimpleNumericName(String name) {
        if (name == null) return true;
        String text = name.trim();
        if (text.isEmpty()) return true;
        return SIMPLE_EPISODE_PATTERN.matcher(text).matches();
    }

    /** 是否存在带剧名的选集（任意一集不是简单编号即视为带剧名） */
    public static boolean hasRichEpisodeNames(List<VodInfo.VodSeries> episodes) {
        if (episodes == null || episodes.isEmpty()) return false;
        for (VodInfo.VodSeries series : episodes) {
            if (series != null && !isSimpleNumericName(series.name)) {
                return true;
            }
        }
        return false;
    }
}
