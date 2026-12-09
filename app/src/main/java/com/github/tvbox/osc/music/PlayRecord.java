package com.github.tvbox.osc.music;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 一条播放记录。
 *
 * <p>只在「有效播放」时落盘：{@code playedMs >= 30 秒}，
 * 或者听够了整首歌的 50%（跳歌、划走、秒切都不算）。</p>
 */
public class PlayRecord {
    public String songId = "";
    public String source = "";
    public String title = "";
    public String artist = "";
    public String cover = "";
    /** 开始播放的时间戳（毫秒），统计「几点听歌」就靠它 */
    public long startMs;
    /** 实际听了多久 */
    public long playedMs;
    /** 这首歌总时长，未知时为 0 */
    public long totalMs;
    /** 曲风标签，可能是多个（多标签会重复计入占比） */
    public final List<String> genres = new ArrayList<>();

    public String key() {
        return source + "|" + songId;
    }

    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        try {
            json.put("sid", songId);
            json.put("src", source);
            json.put("title", title);
            json.put("artist", artist);
            json.put("cover", cover);
            json.put("start", startMs);
            json.put("played", playedMs);
            json.put("total", totalMs);
            JSONArray tags = new JSONArray();
            for (String genre : genres) tags.put(genre);
            json.put("genres", tags);
        } catch (Throwable ignored) {
        }
        return json;
    }

    public static PlayRecord fromJson(JSONObject json) {
        if (json == null) return null;
        PlayRecord record = new PlayRecord();
        record.songId = json.optString("sid");
        record.source = json.optString("src");
        record.title = json.optString("title");
        record.artist = json.optString("artist");
        record.cover = json.optString("cover");
        record.startMs = json.optLong("start");
        record.playedMs = json.optLong("played");
        record.totalMs = json.optLong("total");
        JSONArray tags = json.optJSONArray("genres");
        if (tags != null) {
            for (int i = 0; i < tags.length(); i++) {
                String tag = tags.optString(i);
                if (tag != null && !tag.isEmpty()) record.genres.add(tag);
            }
        }
        return record;
    }
}
