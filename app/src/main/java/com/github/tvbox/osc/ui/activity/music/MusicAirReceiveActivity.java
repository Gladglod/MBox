package com.github.tvbox.osc.ui.activity.music;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;
import android.widget.TextView;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.base.BaseActivity;
import com.github.tvbox.osc.util.GlassTip;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.air.AirAnchorFinder;
import com.github.tvbox.osc.music.air.AirTransferProtocol;
import com.github.tvbox.osc.music.qr.MusicQrCodec;
import com.github.tvbox.osc.music.qr.MusicStealthDecoder;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 屏幕对传接收端：Camera2 实时预览 + YUV 亮度帧送 {@link MusicStealthDecoder} 解码。
 * 收集齐同一批次的全部分片并校验通过后，把分片帧列表回传给 {@link AudioPlayerActivity}，
 * 复用既有分片落库 / 元数据补全 / 导入目标抽屉流程。
 */
public class MusicAirReceiveActivity extends BaseActivity implements TextureView.SurfaceTextureListener {
    private static final String TAG = "MusicAirReceive";
    private static final int REQUEST_CAMERA = 0x201;
    private static final long DECODE_INTERVAL_MS = 140L;

    private TextureView textureView;
    private TextView statusView;
    private TextView progressView;

    private CameraManager cameraManager;
    private CameraDevice cameraDevice;
    private CameraCaptureSession captureSession;
    private ImageReader imageReader;
    private HandlerThread cameraThread;
    private Handler cameraHandler;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String cameraId;
    private Size previewSize;
    private boolean manualExposure;
    private long manualExposureNs;
    private int manualIso;
    private int isoMin = 100;
    private int isoMax = 1600;
    private Surface previewSurface;
    private int exposureFrameCount;
    private long exposureMeanSum;
    private boolean autoWhiteBalance;
    private int sensorRotation = 90;

    private boolean running;
    private boolean surfaceAvailable;
    private boolean cameraOpened;
    private SurfaceTexture previewSurfaceTexture;
    private long lastDecodeAt;

    private final Object stateLock = new Object();
    private MusicQrCodec.ShardAssembler assembler = new MusicQrCodec.ShardAssembler();
    private final List<String> collectedFrames = new ArrayList<>();
    private String currentBatch;
    private int expectedTotal;
    private boolean finishing;


    private void showTip(String message) {
        if (message == null || isFinishing() || isDestroyed()) return;
        if (Looper.myLooper() == Looper.getMainLooper()) GlassTip.show(this, message);
        else runOnUiThread(() -> GlassTip.show(this, message));
    }

    @Override
    protected int getLayoutResID() {
        return R.layout.activity_music_air_receive;
    }

    @Override
    protected void init() {
        applySafeAreaToContentRoot();
        running = true;
        textureView = findViewById(R.id.airReceivePreview);
        statusView = findViewById(R.id.tvAirReceiveStatus);
        progressView = findViewById(R.id.tvAirReceiveProgress);
        findViewById(R.id.btnAirReceiveClose).setOnClickListener(v -> finishWithCollected());
        addBackCallback(cb -> finishWithCollected());

        textureView.setSurfaceTextureListener(this);
        cameraManager = (CameraManager) getSystemService(CAMERA_SERVICE);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            statusView.setText(R.string.music_air_receive_camera_denied);
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_CAMERA) return;
        if (grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            statusView.setText(R.string.music_air_receive_hint);
            if (surfaceAvailable) openCamera();
        } else {
            showTip(getString(R.string.music_air_receive_camera_denied));
            finish();
        }
    }

    // ------------------------------------------------------------------ TextureView / Camera2

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
        previewSurfaceTexture = surface;
        surfaceAvailable = true;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            openCamera();
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        surfaceAvailable = false;
        previewSurfaceTexture = null;
        closeCamera();
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture surface) {
    }

    private void openCamera() {
        if (cameraOpened || cameraManager == null || !running) return;
        try {
            String chosen = null;
            CameraCharacteristics chosenChars = null;
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics ch = cameraManager.getCameraCharacteristics(id);
                Integer facing = ch.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    chosen = id;
                    chosenChars = ch;
                    break;
                }
                if (chosen == null) {
                    chosen = id;
                    chosenChars = ch;
                }
            }
            if (chosen == null || chosenChars == null) {
                showTip(getString(R.string.music_air_receive_camera_failed));
                finish();
                return;
            }
            cameraId = chosen;
            StreamConfigurationMap map = chosenChars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                showTip(getString(R.string.music_air_receive_camera_failed));
                finish();
                return;
            }
            Size captureSize = chooseCaptureSize(map.getOutputSizes(ImageFormat.YUV_420_888));
            if (captureSize == null) {
                showTip(getString(R.string.music_air_receive_camera_failed));
                finish();
                return;
            }
            previewSize = choosePreviewSize(map.getOutputSizes(SurfaceTexture.class), captureSize);
            configureManualExposure(chosenChars);
            Integer sensorOri = chosenChars.get(CameraCharacteristics.SENSOR_ORIENTATION);
            int deviceDeg = 0;
            int rot = getWindowManager().getDefaultDisplay().getRotation();
            if (rot == android.view.Surface.ROTATION_90) deviceDeg = 90;
            else if (rot == android.view.Surface.ROTATION_180) deviceDeg = 180;
            else if (rot == android.view.Surface.ROTATION_270) deviceDeg = 270;
            Integer facingVal = chosenChars.get(CameraCharacteristics.LENS_FACING);
            boolean front = facingVal != null && facingVal == CameraCharacteristics.LENS_FACING_FRONT;
            int ori = sensorOri == null ? 90 : sensorOri;
            sensorRotation = front ? (ori + deviceDeg) % 360 : (ori - deviceDeg + 360) % 360;

            if (cameraThread == null) {
                cameraThread = new HandlerThread("air-camera");
                cameraThread.start();
                cameraHandler = new Handler(cameraThread.getLooper());
            }
            if (imageReader != null) {
                try {
                    imageReader.close();
                } catch (Throwable ignored) {
                }
            }
            imageReader = ImageReader.newInstance(captureSize.getWidth(), captureSize.getHeight(),
                    ImageFormat.YUV_420_888, 2);
            imageReader.setOnImageAvailableListener(this::onImageAvailable, cameraHandler);

            cameraOpened = true;
            cameraManager.openCamera(cameraId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice camera) {
                    if (!running) {
                        camera.close();
                        return;
                    }
                    cameraDevice = camera;
                    startPreview();
                }

                @Override
                public void onDisconnected(CameraDevice camera) {
                    camera.close();
                    if (cameraDevice == camera) cameraDevice = null;
                }

                @Override
                public void onError(CameraDevice camera, int error) {
                    camera.close();
                    if (cameraDevice == camera) cameraDevice = null;
                    cameraOpened = false;
                    mainHandler.post(() -> {
                        if (!running) return;
                        showTip(getString(R.string.music_air_receive_camera_failed));
                    });
                }
            }, cameraHandler);
        } catch (Throwable e) {
            Log.e(TAG, "open camera failed", e);
            cameraOpened = false;
            showTip(getString(R.string.music_air_receive_camera_failed));
            finish();
        }
    }

    private Size chooseCaptureSize(Size[] sizes) {
        if (sizes == null || sizes.length == 0) return null;
        Size best = null;
        long bestScore = Long.MAX_VALUE;
        // 取接近 1600x1200 的较高分辨率：旋转为竖屏后单模块仍有 5~7 像素，抗相机模糊
        long targetArea = 1600L * 1200L;
        for (Size s : sizes) {
            int w = s.getWidth(), h = s.getHeight();
            if (w > 1920 || h > 1440) continue;
            long score = Math.abs((long) w * h - targetArea);
            if (score < bestScore) {
                bestScore = score;
                best = s;
            }
        }
        return best != null ? best : sizes[0];
    }

    private Size choosePreviewSize(Size[] sizes, Size captureSize) {
        if (sizes == null || sizes.length == 0) return captureSize;
        double targetAspect = captureSize.getWidth() / (double) captureSize.getHeight();
        Size best = null;
        double bestScore = Double.MAX_VALUE;
        for (Size s : sizes) {
            int w = s.getWidth(), h = s.getHeight();
            if (w > 1920 || h > 1440) continue;
            double aspectDiff = Math.abs(w / (double) h - targetAspect);
            double sizeDiff = Math.abs(w - captureSize.getWidth()) / 1000.0;
            double score = aspectDiff * 100.0 + sizeDiff;
            if (score < bestScore) {
                bestScore = score;
                best = s;
            }
        }
        return best != null ? best : sizes[0];
    }

    private void configureManualExposure(CameraCharacteristics chars) {
        manualExposure = false;
        try {
            int[] aeModes = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES);
            boolean supportsOff = false;
            if (aeModes != null) {
                for (int m : aeModes) {
                    if (m == CameraMetadata.CONTROL_AE_MODE_OFF) {
                        supportsOff = true;
                        break;
                    }
                }
            }
            android.util.Range<Long> expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
            android.util.Range<Integer> isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
            if (!supportsOff || expRange == null || isoRange == null) return;
            long exposure = 3_000_000L; // 3ms 短曝光，足以冻结 60/120Hz 频闪相位
            exposure = Math.max(expRange.getLower(), Math.min(expRange.getUpper(), exposure));
            isoMin = isoRange.getLower();
            isoMax = isoRange.getUpper();
            int iso = Math.max(isoMin, Math.min(isoMax, 200));
            manualExposureNs = exposure;
            manualIso = iso;
            int[] awbModes = chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);
            autoWhiteBalance = false;
            if (awbModes != null) {
                for (int m : awbModes) {
                    if (m == CameraMetadata.CONTROL_AWB_MODE_AUTO) {
                        autoWhiteBalance = true;
                        break;
                    }
                }
            }
            manualExposure = true;
        } catch (Throwable ignored) {
            manualExposure = false;
        }
    }

    private void startPreview() {
        final CameraDevice camera = cameraDevice;
        final SurfaceTexture st = previewSurfaceTexture;
        if (camera == null || !surfaceAvailable || st == null) return;
        try {
            Size pv = previewSize;
            if (st != null && pv != null) st.setDefaultBufferSize(pv.getWidth(), pv.getHeight());
            previewSurface = new Surface(st);
            List<Surface> outputs = Arrays.asList(previewSurface, imageReader.getSurface());
            camera.createCaptureSession(outputs, new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession session) {
                    if (!running || cameraDevice == null) {
                        session.close();
                        return;
                    }
                    captureSession = session;
                    startRepeatingRequest(true);
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession session) {
                    mainHandler.post(() -> {
                        if (!running) return;
                        showTip(getString(R.string.music_air_receive_camera_failed));
                    });
                }
            }, cameraHandler);
        } catch (Throwable e) {
            Log.e(TAG, "start preview failed", e);
            showTip(getString(R.string.music_air_receive_camera_failed));
        }
    }

    private void startRepeatingRequest(boolean allowManualFallback) {
        CameraDevice camera = cameraDevice;
        CameraCaptureSession session = captureSession;
        if (camera == null || session == null || imageReader == null || previewSurface == null) return;
        try {
            CaptureRequest.Builder builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            builder.addTarget(previewSurface);
            builder.addTarget(imageReader.getSurface());
            builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO);
            if (manualExposure) {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF);
                builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, manualExposureNs);
                builder.set(CaptureRequest.SENSOR_SENSITIVITY, manualIso);
                if (autoWhiteBalance) {
                    builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO);
                }
            } else {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON);
            }
            try {
                session.setRepeatingRequest(builder.build(), null, cameraHandler);
            } catch (Throwable e) {
                if (manualExposure && allowManualFallback) {
                    Log.w(TAG, "manual exposure rejected, fallback to auto", e);
                    manualExposure = false;
                    startRepeatingRequest(false);
                } else {
                    throw e;
                }
            }
        } catch (Throwable e) {
            Log.e(TAG, "set repeating request failed", e);
        }
    }

    private void closeCamera() {
        cameraOpened = false;
        try {
            if (captureSession != null) {
                captureSession.close();
                captureSession = null;
            }
        } catch (Throwable ignored) {
        }
        try {
            if (cameraDevice != null) {
                cameraDevice.close();
                cameraDevice = null;
            }
        } catch (Throwable ignored) {
        }
        try {
            if (imageReader != null) {
                imageReader.close();
                imageReader = null;
            }
        } catch (Throwable ignored) {
        }
        try {
            if (previewSurface != null) {
                previewSurface.release();
                previewSurface = null;
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ 实时解码

    private void onImageAvailable(ImageReader reader) {
        Image image = null;
        try {
            image = reader.acquireLatestImage();
        } catch (Throwable ignored) {
        }
        if (image == null) return;
        try {
            if (!running) return;
            long now = SystemClock.uptimeMillis();
            if (now - lastDecodeAt < DECODE_INTERVAL_MS) return;
            lastDecodeAt = now;
            int[] dims = new int[2];
            int[] pixels = toUprightGray(image, sensorRotation, dims);
            int pw = dims[0], ph = dims[1];
            if (manualExposure) {
                long sum = 0;
                for (int i = 0; i < pixels.length; i += 7) sum += pixels[i] & 255;
                exposureMeanSum += sum;
                exposureFrameCount++;
                if (exposureFrameCount >= 15) {
                    double mean = exposureMeanSum / ((double) exposureFrameCount * ((pixels.length + 6) / 7));
                    exposureMeanSum = 0;
                    exposureFrameCount = 0;
                    int newIso = manualIso;
                    if (mean < 60) {
                        newIso = (int) Math.min(isoMax, Math.max(isoMin, manualIso * 1.7));
                    } else if (mean > 185) {
                        newIso = (int) Math.max(isoMin, Math.min(isoMax, manualIso * 0.62));
                    }
                    if (newIso != manualIso) {
                        manualIso = newIso;
                        startRepeatingRequest(false);
                    }
                }
            }
            float[][] anchors = AirAnchorFinder.find(pixels, pw, ph);
            if (anchors != null) {
                List<String> frames = tryDecodeWithAnchors(pixels, pw, ph, anchors);
                for (String text : frames) {
                    if (MusicQrCodec.isShardFrame(text)) {
                        handleDecodedFrame(text);
                    }
                }
            }
        } catch (Throwable e) {
            Log.w(TAG, "decode camera frame failed", e);
        } finally {
            try {
                image.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 将 YUV_420_888 的 Y 平面按传感器旋转转为正立灰度 ARGB 像素数组 */
    private static int[] toUprightGray(Image image, int rotation, int[] outDims) {
        int w = image.getWidth();
        int h = image.getHeight();
        Image.Plane plane = image.getPlanes()[0];
        ByteBuffer buf = plane.getBuffer();
        int rowStride = plane.getRowStride();
        boolean swap = rotation == 90 || rotation == 270;
        int outW = swap ? h : w;
        int outH = swap ? w : h;
        outDims[0] = outW;
        outDims[1] = outH;
        int[] px = new int[outW * outH];
        for (int y = 0; y < h; y++) {
            int base = y * rowStride;
            for (int x = 0; x < w; x++) {
                int v = buf.get(base + x) & 0xFF;
                int ox, oy;
                if (rotation == 90) {
                    ox = h - 1 - y;
                    oy = x;
                } else if (rotation == 180) {
                    ox = w - 1 - x;
                    oy = h - 1 - y;
                } else if (rotation == 270) {
                    ox = y;
                    oy = w - 1 - x;
                } else {
                    ox = x;
                    oy = y;
                }
                px[oy * outW + ox] = 0xFF000000 | (v << 16) | (v << 8) | v;
            }
        }
        return px;
    }

    /**
     * 用找到的 4 个锚点解单应并解码。发送端/接收端若存在 90° 倍数旋转，依次尝试 4 种循环角点对应关系。
     */
    private static List<String> tryDecodeWithAnchors(int[] pixels, int w, int h, float[][] anchors) {
        // 按顺时针环绕顺序 v = [TL, TR, BR, BL]
        float[][] v = {anchors[0], anchors[1], anchors[3], anchors[2]};
        for (int k = 0; k < 4; k++) {
            float[][] assigned = {
                    v[k % 4],
                    v[(k + 1) % 4],
                    v[(k + 3) % 4],
                    v[(k + 2) % 4]
            };
            List<String> frames = MusicStealthDecoder.decodeWithAnchors(pixels, w, h, assigned);
            if (!frames.isEmpty()) return frames;
        }
        return new ArrayList<>();
    }

    private void handleDecodedFrame(String text) {
        MusicQrCodec.Frame parsed;
        try {
            parsed = MusicQrCodec.parseFrame(text);
        } catch (Throwable e) {
            return;
        }
        boolean completed = false;
        int gotCount = 0;
        int total = parsed.total;
        synchronized (stateLock) {
            if (currentBatch == null) {
                currentBatch = parsed.batch;
                expectedTotal = parsed.total;
            } else if (!currentBatch.equals(parsed.batch)) {
                // 发送端重新开始（新批次）：丢弃旧批次未完成分片，切换到新批次
                assembler = new MusicQrCodec.ShardAssembler();
                collectedFrames.clear();
                currentBatch = parsed.batch;
                expectedTotal = parsed.total;
            }
            if (assembler.add(text)) {
                collectedFrames.add(text);
                gotCount = assembler.collectedCount();
                if (assembler.isComplete()) {
                    try {
                        List<MusicTrack> tracks = assembler.decodeTracks();
                        if (tracks != null && !tracks.isEmpty()) {
                            completed = true;
                        }
                    } catch (Throwable e) {
                        Log.w(TAG, "air payload verify failed", e);
                        assembler = new MusicQrCodec.ShardAssembler();
                        collectedFrames.clear();
                        currentBatch = null;
                        mainHandler.post(() -> {
                            if (!running || finishing) return;
                            showTip(getString(R.string.music_air_receive_decode_failed));
                            progressView.setText("");
                        });
                        return;
                    }
                }
            } else {
                return;
            }
        }
        final int got = gotCount;
        final int expect = expectedTotal;
        if (completed) {
            mainHandler.post(() -> {
                vibrate(45);
                finishWithCollected();
            });
        } else {
            mainHandler.post(() -> {
                if (!running || finishing) return;
                if (expect > 0) {
                    progressView.setText(getString(R.string.music_air_receive_progress, got, expect));
                }
                vibrate(15);
            });
        }
    }

    private void finishWithCollected() {
        if (finishing) return;
        finishing = true;
        ArrayList<String> frames;
        synchronized (stateLock) {
            frames = new ArrayList<>(collectedFrames);
        }
        Intent data = new Intent();
        data.putStringArrayListExtra(AirTransferProtocol.EXTRA_FRAMES, frames);
        setResult(RESULT_OK, data);
        finish();
    }

    private void vibrate(int ms) {
        try {
            Vibrator v;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) getSystemService(VIBRATOR_MANAGER_SERVICE);
                v = vm == null ? null : vm.getDefaultVibrator();
            } else {
                v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            }
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(ms);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        running = false;
        closeCamera();
        if (cameraThread != null) {
            cameraThread.quitSafely();
            cameraThread = null;
            cameraHandler = null;
        }
        super.onDestroy();
    }
}
