package com.github.tvbox.osc.videocache;

/**
 * 视频缓存模块的轻量日志门面。
 * 核心缓存代码不直接依赖 Android Log，便于在 JVM 单元测试中运行；
 * 应用层可通过 {@link #setLogger(Logger)} 接入项目日志。
 * 约定：只记录缓存 key / 主机名等脱敏信息，禁止输出完整 URL 与鉴权头。
 */
public final class CacheLog {

    public interface Logger {
        void i(String message);

        void w(String message, Throwable throwable);
    }

    private static volatile Logger sLogger;

    private CacheLog() {
    }

    public static void setLogger(Logger logger) {
        sLogger = logger;
    }

    public static void i(String message) {
        Logger logger = sLogger;
        if (logger != null) {
            logger.i(message);
        }
    }

    public static void w(String message, Throwable throwable) {
        Logger logger = sLogger;
        if (logger != null) {
            logger.w(message, throwable);
        }
    }
}
