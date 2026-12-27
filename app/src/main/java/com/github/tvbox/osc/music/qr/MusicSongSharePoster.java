package com.github.tvbox.osc.music.qr;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextUtils;

import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.api.PlatformApi;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.EnumMap;
import java.util.Map;

/**
 * 单曲分享海报：封面 + 歌名 / 歌手 / 专辑 / 平台 + 二维码（内容为对应平台的歌曲/歌词页链接）。
 * 二维码按整数模块直绘，不经过插值缩放，保证任意扫码器可识别。
 */
public final class MusicSongSharePoster {
    private static final int W = 900;
    private static final int H = 1360;
    private static final int QR_QUIET_MODULES = 2;
    private static final int QR_MODULE_PX = 6;

    private MusicSongSharePoster() {
    }

    /** 生成该歌曲在对应音乐平台的在线详情/歌词页链接；本地或未知平台返回空串 */
    public static String songPageUrl(MusicTrack track) {
        if (track == null || track.isLocal() || TextUtils.isEmpty(track.id)) return "";
        String id = track.id;
        if (PlatformApi.WY.equals(track.source)) {
            return "https://music.163.com/#/song?id=" + id;
        } else if (PlatformApi.TX.equals(track.source)) {
            // QQ 的 id 是 songmid
            return "https://y.qq.com/n/ryqq/songDetail/" + id;
        } else if (PlatformApi.KG.equals(track.source)) {
            return "https://www.kugou.com/song/#hash=" + id;
        } else if (PlatformApi.KW.equals(track.source)) {
            return "https://www.kuwo.cn/play_detail/" + id;
        } else if (PlatformApi.MG.equals(track.source)) {
            return "https://music.migu.cn/v3/music/song/" + id;
        }
        return "";
    }

    /** 生成平台官方歌单页链接（用于歌单引用分享的展示/外部跳转；导入实际按 platform + id 走接口） */
    public static String playlistPageUrl(String platform, String id) {
        if (platform == null || id == null || id.isEmpty()) return "";
        if (PlatformApi.WY.equals(platform)) {
            return "https://music.163.com/#/playlist?id=" + id;
        } else if (PlatformApi.TX.equals(platform)) {
            return "https://y.qq.com/n/ryqq/playlist/" + id;
        } else if (PlatformApi.KG.equals(platform)) {
            return "https://www.kugou.com/yy/html/special.html?specialid=" + id;
        } else if (PlatformApi.KW.equals(platform)) {
            return "https://www.kuwo.cn/playlist_detail/" + id;
        } else if (PlatformApi.MG.equals(platform)) {
            return "https://music.migu.cn/v3/music/playlist/" + id;
        }
        return "";
    }

    /**
     * 渲染分享海报。
     *
     * @param cover       已加载的封面位图，可为 null（用氛围渐变占位）
     * @param link        二维码内容（平台歌曲/歌词页链接）
     * @param platformLabel 平台显示名，如「网易云音乐」
     * @param scanHint    二维码下方提示，如「扫码查看歌词」
     * @param footer      底部落款，如「MBox · 音乐分享」
     */
    public static Bitmap render(String title, String artist, String album, String platformLabel,
                                Bitmap cover, String link, String scanHint, String footer) {
        Bitmap poster = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(poster);

        int accent = cover == null ? 0xFF3B82A6 : dominantColor(cover);
        int deep = shade(accent, 0.42f);
        int light = tint(accent, 0.25f);

        // 背景：从封面主色过渡的柔和竖向渐变
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(0, 0, W * 0.35f, H,
                new int[]{light, accent, deep}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, W, H, bg);

        // 氛围光斑
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setColor(tint(accent, 0.45f) & 0x44FFFFFF);
        canvas.drawCircle(W * 0.82f, H * 0.12f, 260, glow);
        glow.setColor(shade(deep, 0.7f) & 0x40FFFFFF);
        canvas.drawCircle(W * 0.14f, H * 0.62f, 320, glow);

        // 顶部品牌小标
        Paint brand = new Paint(Paint.ANTI_ALIAS_FLAG);
        brand.setColor(0xCCFFFFFF);
        brand.setTextSize(28f);
        brand.setFakeBoldText(true);
        brand.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("M B O X   ·   M U S I C", W / 2f, 78, brand);

        // 封面卡：圆角 + 细白描边
        int coverSize = 560;
        int coverLeft = (W - coverSize) / 2;
        int coverTop = 130;
        float r = 40f;
        Paint cardShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardShadow.setColor(0x33000000);
        canvas.drawRoundRect(new RectF(coverLeft + 6, coverTop + 14,
                coverLeft + coverSize + 6, coverTop + coverSize + 14), r, r, cardShadow);
        if (cover != null && !cover.isRecycled()) {
            Path clip = new Path();
            clip.addRoundRect(new RectF(coverLeft, coverTop, coverLeft + coverSize, coverTop + coverSize),
                    r, r, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            // 居中裁剪封面为正方形
            float scale = Math.max(coverSize / (float) cover.getWidth(), coverSize / (float) cover.getHeight());
            int dw = Math.round(cover.getWidth() * scale);
            int dh = Math.round(cover.getHeight() * scale);
            canvas.drawBitmap(cover, null,
                    new RectF(coverLeft + (coverSize - dw) / 2f, coverTop + (coverSize - dh) / 2f,
                            coverLeft + (coverSize + dw) / 2f, coverTop + (coverSize + dh) / 2f), null);
            canvas.restore();
        } else {
            Paint placeholder = new Paint(Paint.ANTI_ALIAS_FLAG);
            placeholder.setColor(shade(accent, 0.7f));
            canvas.drawRoundRect(new RectF(coverLeft, coverTop, coverLeft + coverSize, coverTop + coverSize),
                    r, r, placeholder);
            Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
            glyph.setColor(0xAAFFFFFF);
            glyph.setTextSize(160f);
            glyph.setTextAlign(Paint.Align.CENTER);
            String initial = TextUtils.isEmpty(title) ? "♪" : title.substring(0, 1);
            canvas.drawText(initial, W / 2f, coverTop + coverSize / 2f + 56, glyph);
        }
        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(3f);
        border.setColor(0x55FFFFFF);
        canvas.drawRoundRect(new RectF(coverLeft, coverTop, coverLeft + coverSize, coverTop + coverSize),
                r, r, border);

        // 歌名（最多两行，超长省略）
        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.WHITE);
        titlePaint.setTextSize(52f);
        titlePaint.setFakeBoldText(true);
        titlePaint.setTextAlign(Paint.Align.CENTER);
        String safeTitle = title == null ? "" : title.trim();
        int titleTop = coverTop + coverSize + 96;
        drawCenteredLines(canvas, safeTitle, W / 2f, titleTop, 64f, 2, 17, titlePaint);

        // 歌手 · 专辑
        Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(0xE6FFFFFF);
        subPaint.setTextSize(30f);
        subPaint.setTextAlign(Paint.Align.CENTER);
        String sub = TextUtils.isEmpty(artist) ? "" : artist;
        if (!TextUtils.isEmpty(album)) {
            sub = (TextUtils.isEmpty(sub) ? "" : sub + "  ·  ") + album;
        }
        canvas.drawText(ellipsize(sub, 30), W / 2f, titleTop + (safeTitle.length() > 17 ? 128 : 64), subPaint);

        // 平台徽章
        Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgePaint.setTextSize(26f);
        badgePaint.setTextAlign(Paint.Align.CENTER);
        String badge = TextUtils.isEmpty(platformLabel) ? "" : platformLabel;
        float badgeW = Math.max(150f, badgePaint.measureText(badge) + 56f);
        float badgeTop = titleTop + (safeTitle.length() > 17 ? 156 : 92);
        badgePaint.setColor(0x33FFFFFF);
        canvas.drawRoundRect(new RectF((W - badgeW) / 2f, badgeTop, (W + badgeW) / 2f, badgeTop + 46f),
                23f, 23f, badgePaint);
        badgePaint.setColor(Color.WHITE);
        canvas.drawText(badge, W / 2f, badgeTop + 31f, badgePaint);

        // 底部磨砂玻璃卡片：与封面主色同色系半透明，透出背景渐变自然交融，不再用实心白卡
        int panelTop = 1050;
        int panelLeft = 110;
        int panelRight = W - 110;
        RectF panelRect = new RectF(panelLeft, panelTop, panelRight, H - 100);
        Paint panel = new Paint(Paint.ANTI_ALIAS_FLAG);
        panel.setShader(new LinearGradient(panelLeft, panelTop, panelRight, H - 100,
                new int[]{tint(accent, 0.34f) & 0x99FFFFFF, tint(deep, 0.22f) & 0x99FFFFFF},
                null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(panelRect, 36f, 36f, panel);
        Paint panelStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        panelStroke.setStyle(Paint.Style.STROKE);
        panelStroke.setStrokeWidth(2f);
        panelStroke.setColor(0x40FFFFFF);
        canvas.drawRoundRect(panelRect, 36f, 36f, panelStroke);

        Bitmap qr = buildQrBitmap(link == null ? "" : link, shade(deep, 0.30f));
        if (qr != null) {
            int qrSize = Math.min(qr.getWidth(), 300);
            int qrLeft = (W - qrSize) / 2;
            int qrTop = panelTop + 34;
            // 浅色半透玻璃托底：带背景色调、非纯白，同时保证足够亮度让深色模块可扫
            RectF qrRect = new RectF(qrLeft - 16, qrTop - 16, qrLeft + qrSize + 16, qrTop + qrSize + 16);
            Paint qrBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            qrBg.setShader(new LinearGradient(qrRect.left, qrRect.top, qrRect.right, qrRect.bottom,
                    new int[]{tint(accent, 0.85f) & 0xEBFFFFFF, tint(accent, 0.78f) & 0xEBFFFFFF},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(qrRect, 22f, 22f, qrBg);
            Paint qrStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            qrStroke.setStyle(Paint.Style.STROKE);
            qrStroke.setStrokeWidth(2f);
            qrStroke.setColor(0x66FFFFFF);
            canvas.drawRoundRect(qrRect, 22f, 22f, qrStroke);
            canvas.drawBitmap(qr, null, new RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize), null);
            qr.recycle();
        }
        Paint hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        hintPaint.setColor(0xF2FFFFFF);
        hintPaint.setTextSize(30f);
        hintPaint.setFakeBoldText(true);
        hintPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(scanHint == null ? "" : scanHint, W / 2f, panelTop + 390, hintPaint);

        Paint footPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        footPaint.setColor(0xAAFFFFFF);
        footPaint.setTextSize(24f);
        footPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(footer == null ? "" : footer, W / 2f, H - 46, footPaint);
        return poster;
    }

    private static void drawCenteredLines(Canvas canvas, String text, float centerX, float top,
                                          float lineHeight, int maxLines, int maxCharsPerLine, Paint paint) {
        if (TextUtils.isEmpty(text)) return;
        String s = text;
        int line = 0;
        while (!TextUtils.isEmpty(s) && line < maxLines) {
            String part = s.length() > maxCharsPerLine ? s.substring(0, maxCharsPerLine) : s;
            if (s.length() > maxCharsPerLine && line == maxLines - 1) {
                part = part.substring(0, Math.max(1, part.length() - 1)) + "…";
            }
            canvas.drawText(part, centerX, top + line * lineHeight, paint);
            s = s.length() > maxCharsPerLine ? s.substring(maxCharsPerLine) : "";
            line++;
        }
    }

    /**
     * 整数模块直绘 QR，静区 MARGIN=2，纠错 M，保证链接可扫。
     * 背景保持透明（由下层浅色玻璃托底承担静区与底色），模块用与背景同色系的深色，
     * 避免白色方块破坏海报的交融感。
     */
    private static Bitmap buildQrBitmap(String text, int moduleColor) {
        if (TextUtils.isEmpty(text)) return null;
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, QR_QUIET_MODULES);
            BitMatrix matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints);
            int n = matrix.getWidth();
            // 缩小模块像素使总边长不超过 300
            int module = QR_MODULE_PX;
            while (n * module > 300 && module > 2) module--;
            int side = n * module;
            int[] pixels = new int[side * side];
            // 默认全透明，静区与浅色区域透出下层玻璃托底
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    if (!matrix.get(x, y)) continue;
                    int x0 = x * module, y0 = y * module;
                    for (int dy = 0; dy < module; dy++) {
                        int row = (y0 + dy) * side + x0;
                        for (int dx = 0; dx < module; dx++) pixels[row + dx] = moduleColor;
                    }
                }
            }
            return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 从封面低频采样算主色（避免极端暗/亮） */
    private static int dominantColor(Bitmap cover) {
        int w = cover.getWidth(), h = cover.getHeight();
        if (w <= 0 || h <= 0) return 0xFF3B82A6;
        long r = 0, g = 0, b = 0, count = 0;
        int step = Math.max(1, Math.min(w, h) / 24);
        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                int c = cover.getPixel(x, y);
                r += (c >> 16) & 0xFF;
                g += (c >> 8) & 0xFF;
                b += c & 0xFF;
                count++;
            }
        }
        if (count == 0) return 0xFF3B82A6;
        int cr = (int) (r / count), cg = (int) (g / count), cb = (int) (b / count);
        // 保证足够深邃，白字可读
        int max = Math.max(cr, Math.max(cg, cb));
        if (max > 200) {
            float k = 200f / max;
            cr = (int) (cr * k); cg = (int) (cg * k); cb = (int) (cb * k);
        }
        return 0xFF000000 | (cr << 16) | (cg << 8) | cb;
    }

    private static int shade(int color, float factor) {
        int r = (int) (((color >> 16) & 0xFF) * factor);
        int g = (int) (((color >> 8) & 0xFF) * factor);
        int b = (int) ((color & 0xFF) * factor);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int tint(int color, float factor) {
        int r = Math.min(255, (int) (((color >> 16) & 0xFF) + (255 - ((color >> 16) & 0xFF)) * factor));
        int g = Math.min(255, (int) (((color >> 8) & 0xFF) + (255 - ((color >> 8) & 0xFF)) * factor));
        int b = Math.min(255, (int) ((color & 0xFF) + (255 - (color & 0xFF)) * factor));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static String ellipsize(String text, int maxChars) {
        if (text == null) return "";
        return text.length() <= maxChars ? text : text.substring(0, Math.max(1, maxChars - 1)) + "…";
    }
}
