package com.github.tvbox.osc.util;

import android.content.Context;
import android.content.SharedPreferences;

import com.github.tvbox.osc.music.LxSourceScript;
import com.github.tvbox.osc.music.LxSourceStore;
import com.github.tvbox.osc.music.PlayHistory;
import com.github.tvbox.osc.music.dsp.SoundPresetStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Map;
import java.util.Set;

/**
 * 音乐板块「备份与同步」：把音乐模块所有 SharedPreferences 整体导出成一份 JSON，
 * 在另一台设备（或重装后）读回即完成同步。音乐数据不依赖 Hawk / Room，
 * 全部落在这组独立 SP 里，因此按 SP 文件粒度导出最完整、也最不易遗漏。
 *
 * <p>覆盖范围（白名单，见 {@link #PREF_NAMES}）：</p>
 * <ul>
 *     <li>音乐源：{@code lx_music_sources}</li>
 *     <li>听歌数据：{@code music_play_history}（含时长 / 次数 / 画像统计来源）、
 *     {@code music_recent}、{@code music_last_play}</li>
 *     <li>歌单：{@code music_custom_playlists}（自建歌单，含封面与曲目）、
 *     {@code music_collect_playlists}（收藏歌单）、{@code music_recent_playlists}、
 *     {@code music_favorites}（喜欢）</li>
 *     <li>配置与操作：{@code music_settings}（播放设置 / 音质 / 定时 / 桌面歌词 / 音效开关等）、
 *     {@code music_lyric_config} / {@code music_lyric_offset} / {@code music_lyric_source}、
 *     {@code music_fav_sort} / {@code music_playlist_sort} / {@code music_collection_sort}、
 *     {@code music_search_history}、{@code music_pl_*_grid}、
 *     {@code music_desktop_lyric}、{@code music_effect_*}、{@code music_loudness}、
 *     {@code music_audio_cache}、{@code music_audio_compat}</li>
 * </ul>
 *
 * <p>除 SP 外，另在顶层 {@code scriptFiles} 字段附带音源脚本正文
 * （{@code filesDir/lx_sources/*.js} 不在 SP 里，跨设备恢复只还原 SP 会导致脚本文件丢失）。</p>
 *
 * <p>刻意不碰全局 Hawk（如启动板块 / 后台播放）与视频板块的 DB / 配置，
 * 避免恢复音乐备份时把视频侧数据串改。</p>
 *
 * <p>格式：
 * <pre>{@code
 * {
 *   "format": 1,
 *   "app": "tvboxos_music",
 *   "time": 1700000000000,
 *   "prefs": {
 *     "music_settings": {
 *       "auto_play": {"t":"bool","v":true},
 *       "play_with_others": {"t":"bool","v":false}
 *     }
 *   }
 * }
 * }</pre></p>
 */
public final class MusicBackupUtil {

    public static final int FORMAT_VERSION = 1;
    private static final String APP_TAG = "tvboxos_music";

    /** 音乐板块全部 SharedPreferences 文件名白名单；只导出 / 导入这里的 key */
    private static final String[] PREF_NAMES = {
            "lx_music_sources",
            "music_play_history",
            "music_custom_playlists",
            "music_collect_playlists",
            "music_recent_playlists",
            "music_favorites",
            "music_recent",
            "music_last_play",
            "music_settings",
            "music_lyric_config",
            "music_lyric_offset",
            "music_lyric_source",
            "music_fav_sort",
            "music_playlist_sort",
            "music_collection_sort",
            "music_search_history",
            "music_pl_platform_grid",
            "music_pl_song_grid",
            "music_desktop_lyric",
            "music_effect_options",
            "music_effect_presets",
            "music_effect_route_state",
            "music_loudness",
            "music_audio_cache",
            "music_audio_compat",
    };

    /** 各段条数，供界面展示 */
    public static final class Counts {
        public int sources = 0;
        public int history = 0;
        public int customPlaylists = 0;
        public int collectPlaylists = 0;
        public int favorites = 0;
        public int entries = 0;

        public String describe() {
            return "音乐源 " + sources + " · 听歌记录 " + history
                    + " · 自建歌单 " + customPlaylists + " · 收藏歌单 " + collectPlaylists
                    + " · 喜欢 " + favorites + " · 配置项 " + entries;
        }
    }

    private MusicBackupUtil() {
    }

    /** 把当前音乐板块全部 SP（外加音源脚本正文）快照成一份 JSON */
    public static String buildJson(Context context) {
        // 画像原始记录由后台单线程异步落盘，导出前先等排队任务写完，避免漏掉刚产生的听歌记录
        PlayHistory.flush();
        JSONObject root = new JSONObject();
        JSONObject prefs = new JSONObject();
        JSONObject scriptFiles = new JSONObject();
        for (LxSourceScript script : LxSourceStore.load(context)) {
            if (script == null || script.fileName == null || script.fileName.isEmpty()) continue;
            try {
                scriptFiles.put(script.fileName, LxSourceStore.readScript(context, script));
            } catch (Throwable ignored) {
            }
        }
        int entries = 0;
        for (String name : PREF_NAMES) {
            SharedPreferences sp = context.getSharedPreferences(name, Context.MODE_PRIVATE);
            JSONObject bucket = new JSONObject();
            Map<String, ?> all;
            try {
                all = sp.getAll();
            } catch (Throwable th) {
                continue;
            }
            if (all == null) continue;
            for (Map.Entry<String, ?> entry : all.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if (key == null || value == null) continue;
                JSONObject typed = encodeValue(value);
                if (typed == null) continue;
                try {
                    bucket.put(key, typed);
                    entries++;
                } catch (Throwable ignored) {
                }
            }
            if (bucket.length() > 0) {
                try {
                    prefs.put(name, bucket);
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            root.put("format", FORMAT_VERSION);
            root.put("app", APP_TAG);
            root.put("time", System.currentTimeMillis());
            root.put("prefs", prefs);
            if (scriptFiles.length() > 0) root.put("scriptFiles", scriptFiles);
        } catch (Throwable ignored) {
        }
        return root.toString();
    }

    /** 本机当前可备份的条数 */
    public static Counts localCounts(Context context) {
        return countJson(buildJson(context));
    }

    /**
     * 预览一份备份的内容（不落库）。
     *
     * @return null 表示不是有效的音乐备份文件
     */
    public static Counts preview(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(json);
            if (!APP_TAG.equals(root.optString("app", ""))) return null;
            if (!root.has("prefs") || !(root.opt("prefs") instanceof JSONObject)) return null;
        } catch (Throwable th) {
            return null;
        }
        return countJson(json);
    }

    /**
     * 从 JSON 恢复音乐板块全部 SP。白名单内每个 SP 先清空再逐条写回（覆盖式同步），
     * 只认白名单 SP 与受支持的值类型，脏数据不会灌进来。
     *
     * @return 恢复的配置项总数
     * @throws JSONException 格式不对时抛出
     */
    public static int restore(Context context, String json) throws JSONException {
        if (json == null || json.trim().isEmpty()) {
            throw new JSONException("empty backup");
        }
        JSONObject root = new JSONObject(json);
        if (!APP_TAG.equals(root.optString("app", ""))) {
            throw new JSONException("not a music backup");
        }
        JSONObject prefs = root.optJSONObject("prefs");
        if (prefs == null) {
            throw new JSONException("no prefs");
        }
        int restored = 0;
        for (String name : PREF_NAMES) {
            JSONObject bucket = prefs.optJSONObject(name);
            // 备份里没有该 SP（源设备此文件为空）时也要清空本机旧值，才是真正的覆盖式同步
            SharedPreferences.Editor editor =
                    context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear();
            if (bucket != null) {
                JSONArray keys = bucket.names();
                if (keys != null) {
                    for (int i = 0; i < keys.length(); i++) {
                        String key = keys.optString(i);
                        JSONObject typed = bucket.optJSONObject(key);
                        if (key == null || typed == null) continue;
                        String type = typed.optString("t", "");
                        Object raw = typed.opt("v");
                        if (!applyEntry(editor, key, type, raw)) continue;
                        restored++;
                    }
                }
            }
            editor.apply();
        }
        // 还原脚本正文文件，保证 lx_music_sources 里的元信息能找到对应 .js
        JSONObject scriptFiles = root.optJSONObject("scriptFiles");
        if (scriptFiles != null) {
            JSONArray names = scriptFiles.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String fileName = names.optString(i);
                    String text = scriptFiles.optString(fileName, null);
                    try {
                        LxSourceStore.writeScriptText(context, fileName, text);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        // SP 已覆盖，立即刷新进程内静态缓存；否则画像/自定义预设仍读旧缓存，
        // 甚至可能被迟到的后台写入用旧列表覆盖回 SP。
        PlayHistory.reload(context.getApplicationContext());
        SoundPresetStore.invalidateCaches();
        return restored;
    }

    /* ============================ 统计 ============================ */

    private static Counts countJson(String json) {
        Counts counts = new Counts();
        try {
            JSONObject root = new JSONObject(json);
            JSONObject prefs = root.optJSONObject("prefs");
            if (prefs == null) return counts;
            counts.sources = arrayLength(prefs, "lx_music_sources", "scripts");
            counts.history = arrayLength(prefs, "music_play_history", "records");
            counts.customPlaylists = arrayLength(prefs, "music_custom_playlists", "tracks");
            counts.collectPlaylists = arrayLength(prefs, "music_collect_playlists", "tracks");
            counts.favorites = arrayLength(prefs, "music_favorites", "tracks");
            JSONArray names = prefs.names();
            if (names == null) return counts;
            for (int i = 0; i < names.length(); i++) {
                JSONObject bucket = prefs.optJSONObject(names.optString(i));
                if (bucket != null) counts.entries += bucket.length();
            }
        } catch (Throwable ignored) {
        }
        return counts;
    }

    private static int arrayLength(JSONObject prefs, String spName, String key) {
        JSONObject bucket = prefs.optJSONObject(spName);
        if (bucket == null) return 0;
        JSONObject typed = bucket.optJSONObject(key);
        if (typed == null || !"string".equals(typed.optString("t", ""))) return 0;
        String raw = typed.optString("v", "");
        if (raw == null || raw.trim().isEmpty()) return 0;
        try {
            return new JSONArray(raw).length();
        } catch (Throwable th) {
            return 0;
        }
    }

    /* ============================ 类型编解码 ============================ */

    private static JSONObject encodeValue(Object value) {
        try {
            JSONObject typed = new JSONObject();
            if (value instanceof Boolean) {
                typed.put("t", "bool");
                typed.put("v", value);
            } else if (value instanceof Integer) {
                typed.put("t", "int");
                typed.put("v", value);
            } else if (value instanceof Long) {
                typed.put("t", "long");
                typed.put("v", value);
            } else if (value instanceof Float) {
                typed.put("t", "float");
                typed.put("v", value);
            } else if (value instanceof String) {
                typed.put("t", "string");
                typed.put("v", value);
            } else if (value instanceof Set) {
                JSONArray array = new JSONArray();
                for (Object item : (Set<?>) value) {
                    array.put(item == null ? "" : String.valueOf(item));
                }
                typed.put("t", "stringset");
                typed.put("v", array);
            } else {
                return null;
            }
            return typed;
        } catch (Throwable th) {
            return null;
        }
    }

    private static boolean applyEntry(SharedPreferences.Editor editor, String key,
                                      String type, Object raw) {
        if ("bool".equals(type) && raw instanceof Boolean) {
            editor.putBoolean(key, (Boolean) raw);
        } else if ("int".equals(type) && raw instanceof Number) {
            editor.putInt(key, ((Number) raw).intValue());
        } else if ("long".equals(type) && raw instanceof Number) {
            editor.putLong(key, ((Number) raw).longValue());
        } else if ("float".equals(type) && raw instanceof Number) {
            editor.putFloat(key, ((Number) raw).floatValue());
        } else if ("string".equals(type) && raw instanceof String) {
            editor.putString(key, (String) raw);
        } else if ("stringset".equals(type) && raw instanceof JSONArray) {
            JSONArray array = (JSONArray) raw;
            Set<String> set = new java.util.HashSet<>();
            for (int i = 0; i < array.length(); i++) {
                set.add(array.optString(i));
            }
            editor.putStringSet(key, set);
        } else {
            return false;
        }
        return true;
    }
}
