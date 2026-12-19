package com.github.tvbox.osc.music.compat;

/**
 * 探测环境抽象：把 PackageManager / Build 等 Android 依赖挡在外面，
 * 让 {@link CapabilityProbe} 可以在普通 JVM 单测里验证。
 */
public interface ProbeEnvironment {

    int sdkInt();

    boolean hasSystemFeature(String feature);

    boolean canResolveAction(String action);
}
