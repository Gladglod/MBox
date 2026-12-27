package com.github.tvbox.osc.ui.activity.music;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.WindowManager;
import android.widget.TextView;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.base.BaseActivity;
import com.github.tvbox.osc.util.GlassTip;
import com.github.tvbox.osc.music.air.AirSendPoster;
import com.github.tvbox.osc.music.air.AirSendView;
import com.github.tvbox.osc.music.air.AirTransferProtocol;
import com.github.tvbox.osc.music.qr.MusicStealthCarrier;
import com.google.zxing.common.BitMatrix;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 屏幕对传发送端：全屏显示互补相位帧时间频闪（方案 3），循环播放所有分片。
 * 人眼积分看到稳定暖色歌单画面，另一台手机用摄像头短曝光捕捉单相位帧即可解码。
 */
public class MusicAirSendActivity extends BaseActivity {
    private static final String TAG = "MusicAirSend";

    private AirSendView sendView;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private ExecutorService worker;
    private volatile boolean running;

    private List<String> frames;
    private String title;
    private int trackCount;
    private List<String> trackLines;
    private int total;
    private int currentShard;

    private Bitmap base;
    private Bitmap curA;
    private Bitmap curB;

    private final Runnable nextShardRunnable = new Runnable() {
        @Override
        public void run() {
            if (running) requestShard(currentShard + 1);
        }
    };


    private void showTip(String message) {
        if (message == null || isFinishing() || isDestroyed()) return;
        if (Looper.myLooper() == Looper.getMainLooper()) GlassTip.show(this, message);
        else runOnUiThread(() -> GlassTip.show(this, message));
    }

    @Override
    protected int getLayoutResID() {
        return R.layout.activity_music_air_send;
    }

    @Override
    protected void init() {
        applySafeAreaToContentRoot();
        try {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = 1.0f;
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) {
        }

        sendView = findViewById(R.id.airSendView);
        TextView closeBtn = findViewById(R.id.btnAirSendClose);
        closeBtn.setOnClickListener(v -> finish());

        Intent intent = getIntent();
        title = intent == null ? null : intent.getStringExtra(AirTransferProtocol.EXTRA_TITLE);
        trackCount = intent == null ? 0 : intent.getIntExtra(AirTransferProtocol.EXTRA_TRACK_COUNT, 0);
        trackLines = intent == null ? null : intent.getStringArrayListExtra(AirTransferProtocol.EXTRA_TRACK_LINES);
        ArrayList<String> list = intent == null ? null : intent.getStringArrayListExtra(AirTransferProtocol.EXTRA_FRAMES);
        if (list == null || list.isEmpty()) {
            showTip(getString(R.string.music_air_send_empty));
            finish();
            return;
        }
        frames = list;
        total = frames.size();
        running = true;
        worker = Executors.newSingleThreadExecutor();
        sendView.setStatus(getString(R.string.music_air_send_preparing));

        worker.execute(() -> {
            final Bitmap built;
            try {
                built = AirSendPoster.buildBase(title, trackCount, trackLines);
            } catch (Throwable e) {
                Log.e(TAG, "build air base failed", e);
                mainHandler.post(() -> {
                    if (running) showTip(getString(R.string.music_air_send_failed));
                });
                return;
            }
            mainHandler.post(() -> {
                if (!running) {
                    if (!built.isRecycled()) built.recycle();
                    return;
                }
                base = built;
                requestShard(0);
            });
        });
    }

    private void requestShard(int index) {
        if (!running || worker == null || worker.isShutdown()) return;
        final int i = ((index % total) + total) % total;
        worker.execute(() -> {
            if (!running) return;
            try {
                Bitmap b = base;
                if (b == null || b.isRecycled()) return;
                BitMatrix matrix = MusicStealthCarrier.buildEcHMatrix(frames.get(i));
                final Bitmap[] phases = AirSendPoster.buildPhaseBitmaps(
                        b, matrix, AirTransferProtocol.AIR_MODULATION_AMP);
                mainHandler.post(() -> {
                    if (!running) {
                        recycleQuietly(phases[0]);
                        recycleQuietly(phases[1]);
                        return;
                    }
                    Bitmap oldA = curA;
                    Bitmap oldB = curB;
                    curA = phases[0];
                    curB = phases[1];
                    currentShard = i;
                    sendView.setPhases(curA, curB,
                            getString(R.string.music_air_send_status, i + 1, total));
                    recycleQuietly(oldA);
                    recycleQuietly(oldB);
                    mainHandler.removeCallbacks(nextShardRunnable);
                    mainHandler.postDelayed(nextShardRunnable, AirTransferProtocol.SHARD_DURATION_MS);
                });
            } catch (Throwable e) {
                Log.e(TAG, "build air phase failed", e);
                mainHandler.post(() -> {
                    if (running) showTip(getString(R.string.music_air_send_failed));
                });
            }
        });
    }

    private static void recycleQuietly(Bitmap bm) {
        if (bm != null && !bm.isRecycled()) bm.recycle();
    }

    @Override
    protected void onDestroy() {
        running = false;
        mainHandler.removeCallbacksAndMessages(null);
        if (worker != null) {
            worker.shutdownNow();
            worker = null;
        }
        if (sendView != null) sendView.clearPhases();
        recycleQuietly(curA);
        recycleQuietly(curB);
        recycleQuietly(base);
        curA = null;
        curB = null;
        base = null;
        super.onDestroy();
    }
}
