package com.github.tvbox.osc.util;

import com.orhanobut.hawk.Hawk;

/**
 * 软件启动后进入的板块：video（默认）/ music。
 *
 * <p>配置由长按左上角的 video / music 艺术字弹出选择框写入，
 * HomeActivity 冷启动时读取。</p>
 */
public final class StartupSectionStore {
    public static final String VIDEO = "video";
    public static final String MUSIC = "music";

    private StartupSectionStore() {
    }

    public static String get() {
        String section = Hawk.get(HawkConfig.START_SECTION, VIDEO);
        return MUSIC.equals(section) ? MUSIC : VIDEO;
    }

    public static boolean isMusic() {
        return MUSIC.equals(get());
    }

    public static void save(String section) {
        Hawk.put(HawkConfig.START_SECTION, MUSIC.equals(section) ? MUSIC : VIDEO);
    }
}
