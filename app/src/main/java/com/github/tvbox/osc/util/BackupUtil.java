package com.github.tvbox.osc.util;

import android.text.TextUtils;

import com.github.tvbox.osc.cache.VodCollect;
import com.github.tvbox.osc.cache.VodCollectDao;
import com.github.tvbox.osc.cache.VodRecord;
import com.github.tvbox.osc.cache.VodRecordDao;
import com.github.tvbox.osc.data.AppDataManager;
import com.orhanobut.hawk.Hawk;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/**
 * 「备份与同步」的快照：把用户可能关心的内容导出成一份 JSON 文本，
 * 在另一台设备（或重装后）读回来即完成同步。
 *
 * <p>覆盖范围：</p>
 * <ul>
 *     <li><b>设置</b>（{@code entries}）—— 数据源配置（API_URL/API_HISTORY 及直播、EPG、DOH）、
 *     外观主题、播放/字幕、直播、弹幕、手势、短剧源等；</li>
 *     <li><b>媒体数据</b>（{@code media}）—— 观看历史（含播放进度）与收藏，来自 Room 库
 *     {@code vodRecord} / {@code vodCollect}。</li>
 * </ul>
 *
 * <p>刻意不包含会话性质的状态（正在播放的频道、上次时间日期、搜索历史、离线缓存任务，
 * 后者的文件路径与本机绑定）。</p>
 *
 * <p>格式（format 2 起才有 {@code media} 段，format 1 的旧备份仍可导入，只是没有媒体数据）：
 * <pre>{@code
 * {
 *   "format": 2,
 *   "app": "tvboxos",
 *   "time": 1700000000000,
 *   "entries": [ {"k":"key","t":"string","v":"..."} ],
 *   "media": {
 *     "history": [ {"vodId":"","sourceKey":"","updateTime":0,"data":"{VodInfo json}"} ],
 *     "collect": [ {"vodId":"","sourceKey":"","updateTime":0,"name":"","pic":""} ]
 *   }
 * }
 * }</pre></p>
 */
public final class BackupUtil {

    /** 2：新增 media（观看历史 / 收藏）段 */
    public static final int FORMAT_VERSION = 2;

    /** 恢复结果：成功条数 + 需要即时生效的几个大类 */
    public static final class RestoreResult {
        public int count = 0;
        public int historyCount = 0;
        public int collectCount = 0;
        /** 本机已有更新的同名记录，按「保留较新」跳过 */
        public int historyKept = 0;
        public int collectKept = 0;
        public boolean uiModeChanged = false;      // 外观主题（即时应用）
        public boolean playerChanged = false;      // 播放内核相关（需 PlayerHelper.init）
        public boolean danmuChanged = false;       // 弹幕（发 Settings 事件）

        public boolean mediaChanged() {
            return historyCount > 0 || collectCount > 0;
        }
    }

    /** 一份快照：JSON 文本 + 各段条数（给界面显示用） */
    public static final class Snapshot {
        public String json = "";
        public Counts counts = new Counts();
    }

    /** 各段条数：设置 / 观看历史 / 收藏 */
    public static final class Counts {
        public int settings = 0;
        public int history = 0;
        public int collect = 0;

        public String describe() {
            return "设置 " + settings + " 项 · 观看历史 " + history + " 条 · 收藏 " + collect + " 个";
        }
    }

    /** 备份覆盖的配置 key（不在此列表里的 key 不导出也不导入，规避会话状态与自定义对象） */
    private static final String[] KEYS = {
            // 数据源 / 直播 / EPG / DOH
            HawkConfig.API_URL, HawkConfig.API_HISTORY, HawkConfig.LIVE_API_URL,
            HawkConfig.LIVE_API_HISTORY, HawkConfig.EPG_URL, HawkConfig.DOH_URL,
            HawkConfig.REMOTE_TVBOX,
            // 外观主题
            HawkConfig.UI_MODE, HawkConfig.HOME_TABS,
            HawkConfig.HOME_REC, HawkConfig.HOME_REC_STYLE, HawkConfig.SEARCH_VIEW,
            HawkConfig.DEFAULT_LOAD_LIVE,
            // 历史与搜索
            HawkConfig.HISTORY_NUM, HawkConfig.HISTORY_MERGE, HawkConfig.FAST_SEARCH_MODE,
            // 播放与默认嗅探
            HawkConfig.PLAY_TYPE, HawkConfig.PLAY_RENDER, HawkConfig.PLAY_SCALE,
            HawkConfig.IJK_CODEC, HawkConfig.PLAY_TIME_STEP, HawkConfig.IJK_CACHE_PLAY,
            HawkConfig.AUTO_SWITCH_LINE, HawkConfig.M3U8_PURIFY, HawkConfig.SHOW_PREVIEW,
            HawkConfig.DEFAULT_PARSE, HawkConfig.PARSE_WEBVIEW, HawkConfig.SCREEN_DISPLAY,
            // 字幕
            HawkConfig.SUBTITLE_TEXT_SIZE, HawkConfig.SUBTITLE_TIME_DELAY,
            HawkConfig.SUBTITLE_EXO_SCALE, HawkConfig.SUBTITLE_EXO_POSITION,
            // 直播偏好
            HawkConfig.LIVE_PLAY_TYPE, HawkConfig.LIVE_PLAY_SCALE,
            HawkConfig.LIVE_CONNECT_TIMEOUT, HawkConfig.LIVE_SHOW_NET_SPEED,
            HawkConfig.LIVE_SHOW_RESOLUTION, HawkConfig.LIVE_SHOW_TIME,
            HawkConfig.LIVE_CHANNEL_REVERSE, HawkConfig.LIVE_CROSS_GROUP,
            // 弹幕
            HawkConfig.DANMU_OPEN, HawkConfig.DANMU_MAX_LINE, HawkConfig.DANMU_SPEED,
            HawkConfig.DANMU_ALPHA, HawkConfig.DANMU_SIZE_SCALE,
            HawkConfig.DANMU_RANDOM_COLOR, HawkConfig.DANMU_API,
            // 播放手势
            HawkConfig.GESTURE_SPEED_BOOST, HawkConfig.GESTURE_MAX_SPEED,
            HawkConfig.GESTURE_SPEED_BOOST_LOCKED, HawkConfig.GESTURE_DOUBLE_TAP_PLAY,
            HawkConfig.GESTURE_DOUBLE_TAP_SEEK, HawkConfig.GESTURE_PORTRAIT_SWIPE,
            // 短剧
            HawkConfig.SHORT_DRAMA_SOURCES, HawkConfig.SHORT_DRAMA_SELECTED,
    };

    private BackupUtil() {
    }

    /** 把当前配置 + 观看历史 + 收藏快照成一份 JSON；不支持的值类型（自定义对象等）会被跳过 */
    public static Snapshot buildSnapshot() {
        Snapshot snapshot = new Snapshot();
        JSONObject root = new JSONObject();
        JSONArray entries = new JSONArray();
        for (String key : KEYS) {
            Object value;
            try {
                value = Hawk.get(key); // 未配置的 key 返回 null，直接跳过
            } catch (Throwable th) {
                continue;
            }
            String type = typeName(value);
            if (type == null) continue;
            try {
                JSONObject entry = new JSONObject();
                entry.put("k", key);
                entry.put("t", type);
                entry.put("v", value);
                entries.put(entry);
                snapshot.counts.settings++;
            } catch (Throwable ignored) {
            }
        }

        JSONArray history = buildHistoryArray();
        JSONArray collect = buildCollectArray();
        snapshot.counts.history = history.length();
        snapshot.counts.collect = collect.length();

        try {
            root.put("format", FORMAT_VERSION);
            root.put("app", "tvboxos");
            root.put("time", System.currentTimeMillis());
            root.put("entries", entries);
            JSONObject media = new JSONObject();
            media.put("history", history);
            media.put("collect", collect);
            root.put("media", media);
        } catch (Throwable ignored) {
        }
        snapshot.json = root.toString();
        return snapshot;
    }

    /** 只要 JSON 文本时用它（等价于 {@link #buildSnapshot()} 后取 json） */
    public static String buildJson() {
        return buildSnapshot().json;
    }

    /** 本机当前可备份的条数，用于界面「本机数据」一行 */
    public static Counts localCounts() {
        Counts counts = new Counts();
        for (String key : KEYS) {
            try {
                if (Hawk.get(key) != null) counts.settings++;
            } catch (Throwable ignored) {
            }
        }
        try {
            counts.history = AppDataManager.get().getVodRecordDao().getCount();
        } catch (Throwable ignored) {
        }
        try {
            List<VodCollect> collects = AppDataManager.get().getVodCollectDao().getAll();
            counts.collect = collects == null ? 0 : collects.size();
        } catch (Throwable ignored) {
        }
        return counts;
    }

    /**
     * 预览一份备份的内容（不落库），用于导入前的确认弹窗。
     *
     * @return null 表示这不是有效的备份文件
     */
    public static Counts preview(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray entries = root.optJSONArray("entries");
            if (entries == null) return null;
            Counts counts = new Counts();
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.optJSONObject(i);
                if (entry == null) continue;
                if (!isBackupKey(entry.optString("k", "")) || entry.opt("v") == null) continue;
                counts.settings++;
            }
            JSONObject media = root.optJSONObject("media");
            if (media != null) {
                JSONArray history = media.optJSONArray("history");
                JSONArray collect = media.optJSONArray("collect");
                counts.history = history == null ? 0 : history.length();
                counts.collect = collect == null ? 0 : collect.length();
            }
            return counts;
        } catch (Throwable th) {
            return null;
        }
    }

    /**
     * 从 JSON 文本恢复。只认白名单里的 key，未知 key 一律忽略，避免脏数据灌入。
     * 观看历史与收藏按 (sourceKey, vodId) 合并：本机没有的新增，两边都有的保留较新的一条，
     * 不会把本机已有的记录清掉。
     *
     * @return 恢复结果；格式不对抛 {@link org.json.JSONException}
     */
    public static RestoreResult restore(String json) throws org.json.JSONException {
        RestoreResult result = new RestoreResult();
        if (json == null || json.trim().isEmpty()) {
            throw new org.json.JSONException("empty backup");
        }
        JSONObject root = new JSONObject(json);
        JSONArray entries = root.optJSONArray("entries");
        if (entries == null) {
            throw new org.json.JSONException("no entries");
        }
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry == null) continue;
            String key = entry.optString("k", "");
            String type = entry.optString("t", "");
            Object raw = entry.opt("v");
            if (!isBackupKey(key) || raw == null) continue;
            try {
                if (!restoreEntry(key, type, raw, result)) continue;
                result.count++;
            } catch (Throwable ignored) {
                // 单条坏了不拖垮整份备份
            }
        }
        // 媒体数据（format 1 的旧备份没有这一段，直接跳过）
        JSONObject media = root.optJSONObject("media");
        if (media != null) {
            restoreHistory(media.optJSONArray("history"), result);
            restoreCollect(media.optJSONArray("collect"), result);
        }
        return result;
    }

    /* ============================ 媒体数据：导出 ============================ */

    private static JSONArray buildHistoryArray() {
        JSONArray array = new JSONArray();
        List<VodRecord> records;
        try {
            records = AppDataManager.get().getVodRecordDao().getAll(Integer.MAX_VALUE);
        } catch (Throwable th) {
            return array;
        }
        if (records == null) return array;
        for (VodRecord record : records) {
            if (record == null || TextUtils.isEmpty(record.dataJson)) continue;
            try {
                JSONObject item = new JSONObject();
                item.put("vodId", safe(record.vodId));
                item.put("sourceKey", safe(record.sourceKey));
                item.put("updateTime", record.updateTime);
                item.put("data", record.dataJson);
                array.put(item);
            } catch (Throwable ignored) {
            }
        }
        return array;
    }

    private static JSONArray buildCollectArray() {
        JSONArray array = new JSONArray();
        List<VodCollect> records;
        try {
            records = AppDataManager.get().getVodCollectDao().getAll();
        } catch (Throwable th) {
            return array;
        }
        if (records == null) return array;
        for (VodCollect record : records) {
            if (record == null || TextUtils.isEmpty(record.vodId)) continue;
            try {
                JSONObject item = new JSONObject();
                item.put("vodId", safe(record.vodId));
                item.put("sourceKey", safe(record.sourceKey));
                item.put("updateTime", record.updateTime);
                item.put("name", safe(record.name));
                item.put("pic", safe(record.pic));
                array.put(item);
            } catch (Throwable ignored) {
            }
        }
        return array;
    }

    /* ============================ 媒体数据：恢复 ============================ */

    private static void restoreHistory(JSONArray array, RestoreResult result) {
        if (array == null || array.length() == 0) return;
        VodRecordDao dao;
        try {
            dao = AppDataManager.get().getVodRecordDao();
        } catch (Throwable th) {
            return;
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                String vodId = item.optString("vodId", "");
                String sourceKey = item.optString("sourceKey", "");
                String data = item.optString("data", "");
                long updateTime = item.optLong("updateTime", 0L);
                if (TextUtils.isEmpty(vodId) || TextUtils.isEmpty(data)) continue;
                VodRecord exist = dao.getVodRecord(sourceKey, vodId);
                if (exist != null && exist.updateTime >= updateTime) {
                    // 本机这条更新（刚看过），保留本机进度
                    result.historyKept++;
                    continue;
                }
                VodRecord record = exist != null ? exist : new VodRecord();
                record.sourceKey = sourceKey;
                record.vodId = vodId;
                record.updateTime = updateTime > 0 ? updateTime : System.currentTimeMillis();
                record.dataJson = data;
                dao.insert(record);
                result.historyCount++;
            } catch (Throwable ignored) {
            }
        }
    }

    private static void restoreCollect(JSONArray array, RestoreResult result) {
        if (array == null || array.length() == 0) return;
        VodCollectDao dao;
        try {
            dao = AppDataManager.get().getVodCollectDao();
        } catch (Throwable th) {
            return;
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            try {
                String vodId = item.optString("vodId", "");
                String sourceKey = item.optString("sourceKey", "");
                if (TextUtils.isEmpty(vodId)) continue;
                long updateTime = item.optLong("updateTime", 0L);
                String name = item.optString("name", "");
                String pic = item.optString("pic", "");
                VodCollect exist = dao.getVodCollect(sourceKey, vodId);
                if (exist != null) {
                    // 已在收藏里：只补更完整的名字 / 海报，不重复计数
                    boolean changed = false;
                    if (TextUtils.isEmpty(exist.name) && !TextUtils.isEmpty(name)) {
                        exist.name = name;
                        changed = true;
                    }
                    if (TextUtils.isEmpty(exist.pic) && !TextUtils.isEmpty(pic)) {
                        exist.pic = pic;
                        changed = true;
                    }
                    if (changed) {
                        dao.insert(exist);
                        result.collectCount++;
                    } else {
                        result.collectKept++;
                    }
                    continue;
                }
                VodCollect record = new VodCollect();
                record.sourceKey = sourceKey;
                record.vodId = vodId;
                record.updateTime = updateTime > 0 ? updateTime : System.currentTimeMillis();
                record.name = name;
                record.pic = pic;
                dao.insert(record);
                result.collectCount++;
            } catch (Throwable ignored) {
            }
        }
    }

    /* ============================ 设置项 ============================ */

    private static boolean restoreEntry(String key, String type, Object raw, RestoreResult result) {
        if ("bool".equals(type) && raw instanceof Boolean) {
            Hawk.put(key, (Boolean) raw);
        } else if ("int".equals(type) && raw instanceof Number) {
            Hawk.put(key, (Object) ((Number) raw).intValue());
            // Integer 泛型消歧：显式转型避免 Hawk.put(String, Object) 重载歧义
        } else if ("long".equals(type) && raw instanceof Number) {
            Hawk.put(key, (Object) ((Number) raw).longValue());
        } else if ("float".equals(type) && raw instanceof Number) {
            Hawk.put(key, (Object) ((Number) raw).floatValue());
        } else if ("string".equals(type) && raw instanceof String) {
            Hawk.put(key, (String) raw);
        } else {
            return false;
        }
        markSideEffects(key, result);
        return true;
    }

    private static boolean isBackupKey(String key) {
        for (String k : KEYS) {
            if (k.equals(key)) return true;
        }
        return false;
    }

    /** 恢复完成后再按 key 触发即时生效逻辑 */
    private static void markSideEffects(String key, RestoreResult result) {
        if (HawkConfig.UI_MODE.equals(key)) {
            result.uiModeChanged = true;
        } else if (HawkConfig.PLAY_TYPE.equals(key) || HawkConfig.PLAY_RENDER.equals(key)) {
            result.playerChanged = true;
        } else if (key.startsWith("danmu_")) {
            result.danmuChanged = true;
        }
    }

    private static String typeName(Object value) {
        if (value instanceof Boolean) return "bool";
        if (value instanceof Integer) return "int";
        if (value instanceof Long) return "long";
        if (value instanceof Float) return "float";
        if (value instanceof String) return "string";
        return null;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
