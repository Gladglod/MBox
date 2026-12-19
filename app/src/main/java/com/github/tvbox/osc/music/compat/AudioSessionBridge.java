package com.github.tvbox.osc.music.compat;

/**
 * 音频会话桥：为音乐播放实例分配应用自有的 audio session id，并绑定到 ExoPlayer。
 *
 * <p>为什么需要它：系统/厂商音效链通常按 audio session 或 AudioTrack 归属挂载处理。
 * 使用 {@code AudioManager.generateAudioSessionId()} 生成明确归属本应用的 session，
 * 再通过公开 API {@code ExoPlayer.setAudioSessionId(int)} 交给播放器，
 * 让系统已启用的音效链能识别并作用于本应用播放。这里不做任何「强制开启」动作。
 *
 * <p>降级：关闭兼容、生成失败、绑定抛异常时一律回退为播放器默认 session（不调用 setAudioSessionId），
 * 保证普通播放不受影响。纯 Java，无 Android 依赖，便于单测。
 */
public final class AudioSessionBridge {

    public interface IdGenerator {
        int generate();
    }

    public interface IdConsumer {
        void accept(int id);
    }

    public static final class Attachment {
        public final int sessionId;
        public final boolean appOwned;
        public final boolean attached;
        public final String detail;

        Attachment(int sessionId, boolean appOwned, boolean attached, String detail) {
            this.sessionId = sessionId;
            this.appOwned = appOwned;
            this.attached = attached;
            this.detail = detail;
        }
    }

    private int sessionId;
    private boolean appOwned;
    private boolean attached;
    private String detail = "idle";

    /**
     * 尝试绑定 session。
     *
     * @param compatEnabled 用户兼容开关；关闭时直接使用播放器默认 session
     * @param generator     session id 生成器（应用层用 AudioManager.generateAudioSessionId）
     * @param consumer      绑定动作（应用层用 ExoPlayer::setAudioSessionId）
     */
    public Attachment attach(boolean compatEnabled, IdGenerator generator, IdConsumer consumer) {
        if (!compatEnabled) {
            reset("compat_disabled");
            return new Attachment(0, false, false, detail);
        }
        if (generator == null || consumer == null) {
            reset("missing_binding");
            return new Attachment(0, false, false, detail);
        }
        try {
            int id = generator.generate();
            if (id <= 0) {
                reset("generate_returned_" + id);
                return new Attachment(0, false, false, detail);
            }
            consumer.accept(id);
            sessionId = id;
            appOwned = true;
            attached = true;
            detail = "app_session";
            return new Attachment(id, true, true, detail);
        } catch (Throwable t) {
            reset("bind_failed:" + t.getClass().getSimpleName());
            return new Attachment(0, false, false, detail);
        }
    }

    public void reset(String reason) {
        sessionId = 0;
        appOwned = false;
        attached = false;
        detail = reason == null ? "reset" : reason;
    }

    public int sessionId() {
        return sessionId;
    }

    public boolean isAppOwned() {
        return appOwned;
    }

    public boolean isAttached() {
        return attached;
    }

    public String lastDetail() {
        return detail;
    }
}
