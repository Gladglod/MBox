package com.github.tvbox.osc.music.compat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * 系统音效兼容层的日志出口。
 *
 * <p>核心类保持纯 Java（便于 JVM 单测），不直接依赖 android.util.Log；
 * 应用启动时由 {@link SystemAudioCompatManager} 安装真正的日志 Sink。
 * 同时保留最近若干条记录在内存里，方便后续诊断页读取。
 */
public final class AudioCompatLog {

    public interface Sink {
        void i(String msg);

        void e(String msg);
    }

    private static final String PREFIX = "[AudioCompat] ";
    private static final int CAPACITY = 80;

    private static final ArrayDeque<String> RECENT = new ArrayDeque<>();
    private static volatile Sink sink;

    private AudioCompatLog() {
    }

    public static void install(Sink s) {
        sink = s;
    }

    public static void i(String msg) {
        record("I", msg);
        Sink s = sink;
        if (s == null) return;
        try {
            s.i(PREFIX + msg);
        } catch (Throwable ignored) {
        }
    }

    public static void e(String msg, Throwable t) {
        String detail = t == null ? msg : msg + " (" + t.getClass().getSimpleName()
                + (t.getMessage() == null ? "" : ": " + t.getMessage()) + ")";
        record("E", detail);
        Sink s = sink;
        if (s == null) return;
        try {
            s.e(PREFIX + detail);
        } catch (Throwable ignored) {
        }
    }

    public static List<String> recent() {
        synchronized (RECENT) {
            return new ArrayList<>(RECENT);
        }
    }

    private static void record(String level, String msg) {
        try {
            String line = System.currentTimeMillis() + " " + level + " " + msg;
            synchronized (RECENT) {
                if (RECENT.size() >= CAPACITY) RECENT.removeFirst();
                RECENT.addLast(line);
            }
        } catch (Throwable ignored) {
        }
    }
}
