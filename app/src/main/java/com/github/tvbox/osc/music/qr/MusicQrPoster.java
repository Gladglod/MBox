package com.github.tvbox.osc.music.qr;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.Decoder;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 多二维码合成海报绘制（白底 + 整数像素模块，不经过插值缩放，避免非整数模块节距影响识别）。
 * 文案由调用方从 strings.xml 传入，这里不写死语言。
 */
public final class MusicQrPoster {
    private static final int MODULE_PX = 5;
    private static final int QUIET_MODULES = 4;

    private MusicQrPoster() {
    }

    public static Bitmap render(String title, String subtitle, List<String> frames,
                                String captionTemplate, String footer) {
        if (frames == null || frames.isEmpty()) {
            throw new IllegalArgumentException("no frames");
        }
        List<int[]> grids = new ArrayList<>(frames.size());
        List<Integer> sides = new ArrayList<>(frames.size());
        int maxCellSide = 0;

        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.L);
        hints.put(EncodeHintType.MARGIN, QUIET_MODULES);
        QRCodeWriter writer = new QRCodeWriter();
        Decoder verifier = new Decoder();

        for (String frame : frames) {
            BitMatrix matrix;
            try {
                // 0,0 请求返回精确的 1px/模块矩阵（含 QUIET_MODULES 静区）
                matrix = writer.encode(frame, BarcodeFormat.QR_CODE, 0, 0, hints);
                // 用纯矩阵解码自校验载荷与 RS 编码（绕开 Detector 透视取样误差）。
                // 注意：ZXing Decoder.decode(BitMatrix) 要求不含四周静区，必须先剥掉 MARGIN
                String check = verifier.decode(stripQuietZone(matrix, QUIET_MODULES)).getText();
                if (!frame.equals(check)) {
                    throw new IllegalStateException("qr self-check mismatch");
                }
            } catch (Exception e) {
                throw new IllegalStateException("qr encode/self-check failed", e);
            }
            int n = matrix.getWidth();
            int pxSide = n * MODULE_PX;
            int[] pixels = new int[pxSide * pxSide];
            for (int i = 0; i < pixels.length; i++) pixels[i] = Color.WHITE;
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    if (!matrix.get(x, y)) continue;
                    int x0 = x * MODULE_PX, y0 = y * MODULE_PX;
                    for (int dy = 0; dy < MODULE_PX; dy++) {
                        int rowOffset = (y0 + dy) * pxSide + x0;
                        for (int dx = 0; dx < MODULE_PX; dx++) {
                            pixels[rowOffset + dx] = 0xFF000000;
                        }
                    }
                }
            }
            grids.add(pixels);
            sides.add(pxSide);
            maxCellSide = Math.max(maxCellSide, pxSide);
        }

        int count = frames.size();
        int cols = count == 1 ? 1 : 2;
        int rows = (count + cols - 1) / cols;
        int gap = 48;
        int sideMargin = 48;
        int topHeaderHeight = 176;
        int captionHeight = 64;
        int rowStride = maxCellSide + captionHeight + gap;
        int width = cols * maxCellSide + (cols + 1) * gap;
        int height = topHeaderHeight + rows * (maxCellSide + captionHeight)
                + (rows + 1) * gap + 92;
        // 顶部字幕距上边距
        width = Math.max(width, Math.max(640, sideMargin * 2));

        Bitmap poster = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(poster);
        canvas.drawColor(Color.WHITE);

        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(0xFF17181D);
        titlePaint.setTextSize(46f);
        titlePaint.setFakeBoldText(true);

        Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(0xFF5F6470);
        subPaint.setTextSize(27f);

        Paint captionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        captionPaint.setColor(0xFF333740);
        captionPaint.setTextSize(29f);
        captionPaint.setTextAlign(Paint.Align.CENTER);

        Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        footerPaint.setColor(0xFF6E7380);
        footerPaint.setTextSize(24f);
        footerPaint.setTextAlign(Paint.Align.CENTER);

        canvas.drawText(ellipsize(title, 28), sideMargin, 72, titlePaint);
        canvas.drawText(ellipsize(subtitle, 48), sideMargin, 122, subPaint);

        for (int i = 0; i < count; i++) {
            int col = i % cols;
            int row = i / cols;
            int pxSide = sides.get(i);
            int left = sideMargin + col * (maxCellSide + gap) + (maxCellSide - pxSide) / 2;
            int top = topHeaderHeight + row * rowStride;
            Bitmap qrBitmap = Bitmap.createBitmap(grids.get(i), pxSide, pxSide, Bitmap.Config.ARGB_8888);
            canvas.drawBitmap(qrBitmap, left, top, null);
            qrBitmap.recycle();

            String caption = String.format(java.util.Locale.ROOT, captionTemplate, i + 1, count);
            float centerX = left + pxSide / 2f;
            canvas.drawText(caption, centerX, top + maxCellSide + 42, captionPaint);
        }

        canvas.drawText(ellipsize(footer, 52), width / 2f, height - 42, footerPaint);
        return poster;
    }

    /** 剥掉 QRCodeWriter 四周 quietModules 静区，供纯矩阵 Decoder 使用（自校验与单测共用）。 */
    public static BitMatrix stripQuietZone(BitMatrix src, int quietModules) {
        int side = src.getWidth() - quietModules * 2;
        BitMatrix out = new BitMatrix(side, side);
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                if (src.get(x + quietModules, y + quietModules)) out.set(x, y);
            }
        }
        return out;
    }

    private static String ellipsize(String text, int maxChars) {
        if (text == null) return "";
        return text.length() <= maxChars ? text : text.substring(0, Math.max(1, maxChars - 1)) + "…";
    }
}
