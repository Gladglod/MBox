package com.github.tvbox.osc.music;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 播放历史的读写。
 *
 * <p>存在 SharedPreferences 里的一串 JSON —— 这个模块没有数据库，
 * 画像统计只需要「按时间扫一遍」，没必要为它建表。条数上限 2000，
 * 超出后丢最早的：一年重度听歌也就几千条，再多存储和解析都会拖慢进页面。</p>
 *
 * <p>读写都在内存里做（{@link #sCache}），落盘丢到单线程池：
 * 切歌时如果同步解析 + 序列化几千条记录，主线程会明显卡一下。</p>
 */
public final class PlayHistory {

    private static final String PREF = "music_play_history";
    private static final String KEY_RECORDS = "records";
    /** 有效播放的最短时长 */
    public static final long MIN_VALID_MS = 30_000L;
    private static final int MAX_RECORDS = 2000;

    private static final Object LOCK = new Object();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static List<PlayRecord> sCache;

    private PlayHistory() {
    }

    /** 有效播放：听满 30 秒，或者听够整首歌的 50% */
    public static boolean isValidPlay(long playedMs, long totalMs) {
        if (playedMs >= MIN_VALID_MS) return true;
        return totalMs > 0 && playedMs >= totalMs / 2;
    }

    /** 读历史；第一次会解析一遍，之后都走内存缓存。返回的列表只读，不要改 */
    public static List<PlayRecord> load(Context context) {
        synchronized (LOCK) {
            if (sCache == null) sCache = read(context);
            return sCache;
        }
    }

    /** 追加一条；不是有效播放就不写。落盘在后台线程做 */
    public static void append(final Context context, final PlayRecord record) {
        if (context == null || record == null) return;
        if (TextUtils.isEmpty(record.songId)) return;
        if (!isValidPlay(record.playedMs, record.totalMs)) return;
        final Context appContext = context.getApplicationContext();
        IO.execute(new Runnable() {
            @Override
            public void run() {
                synchronized (LOCK) {
                    List<PlayRecord> list = sCache == null ? read(appContext) : new ArrayList<>(sCache);
                    list.add(record);
                    if (list.size() > MAX_RECORDS) {
                        list = new ArrayList<>(list.subList(list.size() - MAX_RECORDS, list.size()));
                    }
                    sCache = list;
                    // 写盘与缓存更新同锁串行，避免恢复备份后迟到的旧快照把新数据覆盖回去
                    write(appContext, list);
                }
            }
        });
    }

    /** 备份恢复后调用：丢弃旧内存缓存并从 SP 重读，后续追加基于恢复后的数据继续写 */
    public static void reload(Context context) {
        synchronized (LOCK) {
            sCache = context == null ? new ArrayList<PlayRecord>() : read(context.getApplicationContext());
        }
    }

    /** 导出前调用：等待已排队的后台落盘任务全部完成（apply 会同步更新 SP 内存表） */
    public static void flush() {
        try {
            IO.submit(new Runnable() {
                @Override
                public void run() {
                    // 队列屏障：前面的 append 任务均已执行完
                }
            }).get(3, TimeUnit.SECONDS);
        } catch (Throwable ignored) {
        }
    }

    private static List<PlayRecord> read(Context context) {
        List<PlayRecord> records = new ArrayList<>();
        if (context == null) return records;
        try {
            SharedPreferences pref = context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            String raw = pref.getString(KEY_RECORDS, "");
            if (TextUtils.isEmpty(raw)) return records;
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                PlayRecord record = PlayRecord.fromJson(array.optJSONObject(i));
                if (record != null && !TextUtils.isEmpty(record.songId)) records.add(record);
            }
        } catch (Throwable ignored) {
        }
        return records;
    }

    private static void write(Context context, List<PlayRecord> records) {
        if (context == null || records == null) return;
        try {
            JSONArray array = new JSONArray();
            for (PlayRecord record : records) array.put(record.toJson());
            context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putString(KEY_RECORDS, array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** 总听歌时长（全部记录，不去重） */
    public static long totalPlayedMs(List<PlayRecord> records) {
        long total = 0;
        if (records == null) return 0;
        for (PlayRecord record : records) total += Math.max(0, record.playedMs);
        return total;
    }

    /** 超过 24 小时用「天」，其余按 xh ym */
    public static String formatTotal(long ms) {
        long minutes = Math.max(0, ms) / 60_000L;
        if (minutes < 60) return minutes + "分钟";
        long hours = minutes / 60;
        if (hours < 24) {
            long rest = minutes % 60;
            return rest == 0 ? hours + "小时" : hours + "小时" + rest + "分";
        }
        long days = hours / 24;
        long restHours = hours % 24;
        return restHours == 0 ? days + "天" : days + "天" + restHours + "小时";
    }
}
