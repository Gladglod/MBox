package com.github.tvbox.osc.music.qr;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import com.google.zxing.common.BitMatrix;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * 隐形歌单海报绘制器（方案 4 原型：每张海报只嵌入一个分片）。
 * <p>整幅海报（2048 × 2560）为一张连续的暖色系全幅艺术底图，不设独立亮色卡片与描边：
 * 极光渐变、光球、丝带、同心声波环、标题水印、前 10 首曲目列表等全部先画进底图，
 * 再在中央标准网格上叠加 EC H 二维码的双通道正弦载波（载波垫底图之上）；
 * 顶部/底部只在载波网格之外叠渐变暗角保证文字可读。四角放固定配色的黑胶圆盘艺术锚点，
 * 最后绘制，保证定位特征纯净。底图构图由内容种子驱动带受控随机性（每张分片海报各不相同，
 * 但始终落在三套暖色调色板与安全参数区间内）。所有文案由调用方传入，类内不写死中文。</p>
 */
public final class MusicStealthPoster {
    private MusicStealthPoster() {
    }

    // ------------------------------------------------------------------ 暖色调色板（三套策展方案）

    /** 深色基底三段渐变（会被封面主色轻微影响，但始终落在暖色区间） */
    private static final int[][] WARM_BASES = {
            {0xFF2B1610, 0xFF4A1F1A, 0xFF1F120E}, // 琥珀余晖
            {0xFF2B121C, 0xFF4A1B2B, 0xFF1F1116}, // 玫瑰暮色
            {0xFF2B1A12, 0xFF4A2418, 0xFF1F1510}, // 蜜桃日落
    };
    /** 6 个大号柔和光球颜色（ARGB） */
    private static final int[][] WARM_ORBS = {
            {0xAAFFB347, 0x99FF6B5E, 0x99F2803C, 0x88E85D75, 0x77FFC078, 0x66FFD166},
            {0xAAFF6E8A, 0x99FFA94D, 0x99FF7A59, 0x88FFD166, 0x77E85D8A, 0x66FFB38A},
            {0xAAFF9E5E, 0x99FFC857, 0x99FF7F3F, 0x88FF6B8A, 0x77FFD98A, 0x66E07A4F},
    };
    /** 丝带颜色（3 色循环） */
    private static final int[][] WARM_RIBBONS = {
            {0x1EFFD9A0, 0x1AFFF3E0, 0x16FF8A5C},
            {0x1EFFD2C2, 0x1AFFF1E6, 0x16FF7A9C},
            {0x1EFFE0B0, 0x1AFFF6E0, 0x16FF9A5C},
    };
    /** 同心环颜色（交替） */
    private static final int[][] WARM_RINGS = {
            {0x14FFB347, 0x12FFE8C8},
            {0x14FF8FA3, 0x12FFE0D0},
            {0x14FFB86B, 0x12FFF0D8},
    };
    /** 强调色（序号/角标/小标/细线） */
    private static final int[] WARM_ACCENTS = {0xFFFFC46B, 0xFFFF9EB5, 0xFFFFB86B};
    /** 暖黑雾带 / 暗角基色（RGB，无 alpha） */
    private static final int WARM_SCRIM_RGB = 0x160C0A;

    public static Bitmap render(String title, String subtitle, String badgeText,
                                List<String[]> trackMeta, List<Bitmap> covers,
                                String footerText, List<String> frames, int shardIndex) {
        return render(title, subtitle, badgeText, trackMeta, covers, footerText, frames, shardIndex,
                MusicStealthSpec.DEFAULT_LUMA_AMPLITUDE, MusicStealthSpec.DEFAULT_CHROMA_AMPLITUDE);
    }

    public static Bitmap render(String title, String subtitle, String badgeText,
                                List<String[]> trackMeta, List<Bitmap> covers,
                                String footerText, List<String> frames, int shardIndex,
                                double lumaAmp, double chromaAmp) {
        if (frames == null || shardIndex < 0 || shardIndex >= frames.size()) {
            throw new IllegalArgumentException("invalid shardIndex: " + shardIndex);
        }
        String frame = frames.get(shardIndex);
        BitMatrix matrix = buildEcHMatrix(frame);
        int dim = matrix.getWidth();
        if (dim > MusicStealthSpec.SPAN || (MusicStealthSpec.SPAN - dim) % 2 != 0) {
            throw new IllegalArgumentException("matrix dim " + dim + " exceeds SPAN " + MusicStealthSpec.SPAN);
        }

        // 内容种子：同一歌单同一分片构图稳定；不同分片/不同歌单自动变化（受控随机）
        long artSeed = 0x9E3779B97F4A7C15L
                ^ ((long) (title == null ? 0 : title.hashCode()) * 31L)
                ^ (long) frame.hashCode();
        Random rnd = new Random(artSeed);
        int palIdx = rnd.nextInt(WARM_BASES.length);
        int seedColor = extractCoverAccent(covers);

        // 1. 全幅连续暖色艺术底图（含前 10 首曲目列表），所有文字/装饰先画进底图
        Bitmap poster = Bitmap.createBitmap(MusicStealthSpec.POSTER_W, MusicStealthSpec.POSTER_H,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(poster);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        drawFullBleedArtwork(canvas, seedColor, title, trackMeta, palIdx, rnd, paint);

        // 2. 在中央标准网格上叠双通道正弦载波（与解码端固定 Profile 对齐，垫在底图/文字之上）
        embedCarrierOnPoster(poster, matrix, lumaAmp, chromaAmp);

        // 3. 仅在载波网格之外的顶部/底部画渐变暗角，保证文字可读且不衰减载波
        drawReadabilityScrims(canvas, paint);

        // 4. 头部：错位封面组 + 标题/副标题/分片角标
        drawCoverStack(canvas, covers, seedColor, paint);
        drawHeaderText(canvas, title, subtitle, badgeText, palIdx, paint);

        // 5. 4 个黑胶圆盘艺术锚点（固定配色，在载波嵌入后绘制，保证特征纯净）
        float[] center = new float[2];
        for (int i = 0; i < 4; i++) {
            MusicStealthSpec.anchorPosterCenter(i, center);
            drawVinylAnchor(canvas, center[0], center[1], paint);
        }

        // 6. 底部 footer 文案与装饰音波
        paint.setShader(null);
        paint.setColor(0xD8F4E4D0);
        paint.setTextSize(34f);
        paint.setFakeBoldText(false);
        drawEllipsized(canvas, footerText, 110f, 2386f, MusicStealthSpec.POSTER_W - 380f, paint);
        drawWaveBars(canvas, paint);
        paint.setColor(0x8CF5D6B0);
        paint.setTextSize(32f);
        paint.setTextAlign(Paint.Align.RIGHT);
        if (badgeText != null) canvas.drawText(badgeText, MusicStealthSpec.POSTER_W - 110f, 2468f, paint);
        paint.setTextAlign(Paint.Align.LEFT);

        return poster;
    }

    // ------------------------------------------------------------------ 载波与矩阵

    public static BitMatrix buildEcHMatrix(String frame) {
        return MusicStealthCarrier.buildEcHMatrix(frame);
    }

    private static void embedCarrierOnPoster(Bitmap poster, BitMatrix matrix, double lumaAmp, double chromaAmp) {
        int box = MusicStealthSpec.BOX_SIZE;
        int[] pixels = new int[box * box];
        poster.getPixels(pixels, 0, box, MusicStealthSpec.BOX_X, MusicStealthSpec.BOX_Y, box, box);
        MusicStealthCarrier.embedCarrierPixels(pixels, box, matrix, lumaAmp, chromaAmp);
        poster.setPixels(pixels, 0, box, MusicStealthSpec.BOX_X, MusicStealthSpec.BOX_Y, box, box);
    }

    // ------------------------------------------------------------------ 艺术底图与视觉元素

    /**
     * 全幅连续暖色底图：整张 2048×2560 用同一套暖色渐变/光球/丝带/同心环绘制，无独立卡片与描边。
     * 载波区内的可读曲目列表、标题水印、声波折线等都先画进底图，之后载波叠加其上。
     */
    private static void drawFullBleedArtwork(Canvas c, int seedColor, String title,
                                             List<String[]> trackMeta, int palIdx, Random rnd, Paint p) {
        float wf = MusicStealthSpec.POSTER_W;
        float hf = MusicStealthSpec.POSTER_H;
        int[] base = WARM_BASES[palIdx];
        int[] orbs = WARM_ORBS[palIdx];
        int[] ribbons = WARM_RIBBONS[palIdx];
        int[] rings = WARM_RINGS[palIdx];

        int deepA = mixColor(seedColor, base[0], 0.86f);
        int deepB = mixColor(seedColor, base[1], 0.82f);
        int deepC = mixColor(seedColor, base[2], 0.88f);
        p.setStyle(Paint.Style.FILL);
        // 渐变方向随机：左上→右下 / 右上→左下 / 上→下
        int dir = rnd.nextInt(3);
        float gx0, gy0, gx1, gy1;
        if (dir == 0) {
            gx0 = 0; gy0 = 0; gx1 = wf; gy1 = hf;
        } else if (dir == 1) {
            gx0 = wf; gy0 = 0; gx1 = 0; gy1 = hf;
        } else {
            gx0 = wf * 0.5f; gy0 = 0; gx1 = wf * 0.5f; gy1 = hf;
        }
        p.setShader(new LinearGradient(gx0, gy0, gx1, gy1, new int[]{deepA, deepB, deepC},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, wf, hf, p);
        p.setShader(null);

        // 大号柔和暖色光球（贯穿整幅海报，跨过载波区边界，消除矩形分界感；位置/半径受控抖动）
        float[][] orbPos = {{0.18f, 0.20f}, {0.86f, 0.16f}, {0.82f, 0.62f},
                {0.16f, 0.74f}, {0.50f, 0.50f}, {0.56f, 0.90f}};
        float[] orbRad = {0.58f, 0.52f, 0.60f, 0.52f, 0.58f, 0.44f};
        for (int i = 0; i < orbs.length; i++) {
            float cx = wf * (orbPos[i][0] + jit(rnd, 0.05f));
            float cy = hf * (orbPos[i][1] + jit(rnd, 0.04f));
            float rr = wf * orbRad[i] * (0.92f + rnd.nextFloat() * 0.16f);
            drawGlowOrb(c, cx, cy, rr, orbs[i], p);
        }

        // 流线型声波丝带（全幅连续穿过载波区，低对比宽笔触；数量/曲线/宽度受控随机）
        int ribbonCount = 7 + rnd.nextInt(3);
        for (int k = 0; k < ribbonCount; k++) {
            Path path = new Path();
            float yBase = hf * (0.08f + k * 0.84f / (ribbonCount - 1)) + jit(rnd, 32f);
            path.moveTo(-80, yBase);
            path.cubicTo(wf * 0.24f + jit(rnd, 70f), yBase - 240 + jit(rnd, 130f),
                    wf * 0.40f + jit(rnd, 70f), yBase + 280 + jit(rnd, 130f),
                    wf * 0.66f + jit(rnd, 60f), yBase - 30 + jit(rnd, 120f));
            path.cubicTo(wf * 0.82f + jit(rnd, 60f), yBase - 170 + jit(rnd, 110f),
                    wf * 0.94f + jit(rnd, 50f), yBase + 110 + jit(rnd, 110f),
                    wf + 80, yBase + 20 + jit(rnd, 40f));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(22f + rnd.nextInt(4) * 11f);
            p.setColor(ribbons[k % ribbons.length]);
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);

        // 载波区装饰一：黑胶同心纹 / 声波涟漪环（低透明度，先画进底图；中心与半径受控抖动）
        float ringCx = wf * 0.50f + jit(rnd, 46f);
        float ringCy = hf * 0.56f + jit(rnd, 40f);
        float[] ringR = {240f, 400f, 560f, 720f, 880f};
        for (int i = 0; i < ringR.length; i++) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(i % 2 == 0 ? 3.2f : 2.2f);
            p.setColor(rings[i % rings.length]);
            c.drawCircle(ringCx, ringCy, ringR[i] + jit(rnd, 18f), p);
        }
        p.setStyle(Paint.Style.FILL);

        // 载波区装饰二：歌单标题半透明大水印（位于载波区下部）
        if (title != null && !title.isEmpty()) {
            p.setColor(0x1CFFE8CC);
            p.setTextSize(140f);
            p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.LEFT);
            drawEllipsized(c, title, 140f, 1880f, wf - 280f, p);
            p.setFakeBoldText(false);
        }

        // 载波区装饰三：横向声波折线（位于载波区底部，距网格底边留白）
        drawArtWaveLine(c, wf, 2030f, palIdx, p);

        // 细腻胶片颗粒（打散载波纹理与渐变色带，让载波区与周边质感连续）
        drawFilmGrain(c, (int) wf, (int) hf, rnd, p);

        // 载波区内的可读曲目列表（前 10 首）：柔和暖黑雾带 + 小标 + 10 行曲目，全部垫在载波之下
        drawTrackListArt(c, trackMeta, palIdx, p);
    }

    private static float jit(Random r, float amp) {
        return (r.nextFloat() - 0.5f) * 2f * amp;
    }

    private static void drawTrackListArt(Canvas c, List<String[]> trackMeta, int palIdx, Paint p) {
        if (trackMeta == null || trackMeta.isEmpty()) return;
        float wf = MusicStealthSpec.POSTER_W;
        float cx = wf * 0.5f;
        int accent = WARM_ACCENTS[palIdx];
        // 载波区内的文字留出亮度余量（避免亮色像素被载波预补偿后削顶产生非线性偏置）
        int accentInk = withAlpha(accent, 0xCC);
        int count = Math.min(10, trackMeta.size());

        // 柔和暖黑雾带（垂直羽化，无矩形硬边），提升文字可读性
        p.setShader(new LinearGradient(0, 590f, 0, 1560f,
                new int[]{0x00140C0A, 0xB8140C0A, 0xB8140C0A, 0x00140C0A},
                new float[]{0f, 0.18f, 0.84f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 590f, wf, 1560f, p);
        p.setShader(null);

        // 居中小标 + 细线
        p.setTextAlign(Paint.Align.CENTER);
        p.setFakeBoldText(true);
        p.setTextSize(30f);
        p.setColor(accentInk);
        c.drawText("TRACKLIST  ·  TOP " + count, cx, 704f, p);
        p.setFakeBoldText(false);
        p.setColor(withAlpha(accent, 0x66));
        c.drawRect(cx - 520f, 736f, cx + 520f, 739f, p);

        // 前 10 首曲目：逐行居中、字号加大（序号 40px / 歌名歌手 46px / 行高 68px）
        float y = 822f;
        float rowH = 68f;
        float gap = 24f;
        float maxLineW = wf - 320f;
        for (int i = 0; i < count; i++) {
            String[] pair = trackMeta.get(i);
            String name = pair != null && pair.length > 0 && pair[0] != null ? pair[0] : "";
            String artist = pair != null && pair.length > 1 && pair[1] != null ? pair[1] : "";
            String num = String.format(Locale.US, "%02d", i + 1);
            String line = artist.isEmpty() ? name : name + "   /   " + artist;

            p.setFakeBoldText(true);
            p.setTextSize(40f);
            float numW = p.measureText(num);
            p.setFakeBoldText(false);
            p.setTextSize(46f);
            float lineW = p.measureText(line);
            if (lineW > maxLineW - numW - gap) {
                line = ellipsizeToWidth(line, maxLineW - numW - gap, p);
                lineW = p.measureText(line);
            }
            float totalW = numW + gap + lineW;
            float startX = cx - totalW / 2f;

            p.setTextAlign(Paint.Align.LEFT);
            p.setColor(accentInk);
            p.setTextSize(40f);
            p.setFakeBoldText(true);
            c.drawText(num, startX, y, p);
            p.setFakeBoldText(false);
            p.setColor(0xCCEDE0CE);
            p.setTextSize(46f);
            c.drawText(line, startX + numW + gap, y, p);
            y += rowH;
        }
        p.setTextAlign(Paint.Align.LEFT);
    }

    private static String ellipsizeToWidth(String text, float maxW, Paint p) {
        if (text == null) return "";
        if (p.measureText(text) <= maxW) return text;
        String dots = "...";
        int lo = 0, hi = text.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (p.measureText(text, 0, mid) + p.measureText(dots) <= maxW) lo = mid;
            else hi = mid - 1;
        }
        return text.substring(0, lo) + dots;
    }

    private static void drawArtWaveLine(Canvas c, float wf, float baseY, int palIdx, Paint p) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        float x0 = 150f;
        float x1 = wf - 150f;
        int steps = 120;
        int[] warmWave = {0x2EFFC46B, 0x2EFF9EB5, 0x2EFFB86B};
        for (int pass = 0; pass < 2; pass++) {
            Path path = new Path();
            float amp = pass == 0 ? 62f : 40f;
            for (int i = 0; i <= steps; i++) {
                float t = (float) i / steps;
                float x = x0 + (x1 - x0) * t;
                float env = (float) Math.sin(Math.PI * t);
                float y = baseY + (pass == 0 ? 0f : 10f)
                        + env * amp * (float) (Math.sin(t * Math.PI * 7.0) * 0.55
                        + Math.sin(t * Math.PI * 13.0) * 0.30);
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            p.setStrokeWidth(pass == 0 ? 6f : 3f);
            p.setColor(pass == 0 ? warmWave[palIdx] : 0x22FFF1DC);
            c.drawPath(path, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawFilmGrain(Canvas c, int w, int h, Random rnd, Paint p) {
        final int n = 192;
        int[] px = new int[n * n];
        for (int i = 0; i < px.length; i++) {
            int alpha = 5 + rnd.nextInt(8); // 5..12，极低透明度颗粒
            int gray = rnd.nextInt(2) == 0 ? 0 : 255;
            px[i] = (alpha << 24) | (gray << 16) | (gray << 8) | gray;
        }
        Bitmap noise = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new BitmapShader(noise, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        noise.recycle();
    }

    /**
     * 顶部与底部渐变暗角：严格只画在标准网格（载波区）之外，既不衰减载波信号，也保证封面/文字可读。
     */
    private static void drawReadabilityScrims(Canvas c, Paint p) {
        float w = MusicStealthSpec.POSTER_W;
        float gridTop = MusicStealthSpec.gridOriginPosterY();
        float gridBottom = gridTop + MusicStealthSpec.GRID_PX;
        float posterH = MusicStealthSpec.POSTER_H;

        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, 0, 0, gridTop,
                new int[]{withAlpha(WARM_SCRIM_RGB, 0xE6), withAlpha(WARM_SCRIM_RGB, 0xB2), withAlpha(WARM_SCRIM_RGB, 0)},
                new float[]{0f, 0.66f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, gridTop, p);

        p.setShader(new LinearGradient(0, gridBottom, 0, posterH,
                new int[]{withAlpha(WARM_SCRIM_RGB, 0), withAlpha(WARM_SCRIM_RGB, 0xC8), withAlpha(WARM_SCRIM_RGB, 0xF0)},
                new float[]{0f, 0.38f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, gridBottom, w, posterH, p);
        p.setShader(null);
    }

    private static void drawGlowOrb(Canvas c, float cx, float cy, float radius, int centerColor, Paint p) {
        RadialGradient g = new RadialGradient(cx, cy, radius,
                new int[]{centerColor, withAlpha(centerColor, 0x33), withAlpha(centerColor, 0)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        p.setShader(g);
        c.drawCircle(cx, cy, radius, p);
        p.setShader(null);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private static int mixColor(int a, int b, float ratioB) {
        float ra = (a >> 16) & 255, ga = (a >> 8) & 255, ba = a & 255;
        float rb = (b >> 16) & 255, gb = (b >> 8) & 255, bb = b & 255;
        int r = (int) (ra * (1 - ratioB) + rb * ratioB);
        int g = (int) (ga * (1 - ratioB) + gb * ratioB);
        int bl = (int) (ba * (1 - ratioB) + bb * ratioB);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static int lighten(int color, float ratioWhite) {
        return mixColor(color, 0xFFFFFFFF, ratioWhite);
    }

    private static int extractCoverAccent(List<Bitmap> covers) {
        if (covers != null) {
            for (Bitmap bm : covers) {
                if (bm == null || bm.isRecycled()) continue;
                long rSum = 0, gSum = 0, bSum = 0;
                int n = 0;
                int w = bm.getWidth(), h = bm.getHeight();
                for (int y = 0; y < h; y += Math.max(1, h / 24)) {
                    for (int x = 0; x < w; x += Math.max(1, w / 24)) {
                        int p = bm.getPixel(x, y);
                        int r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
                        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
                        if (max < 45 || min > 225 || (max - min) < 24) continue;
                        rSum += r; gSum += g; bSum += b; n++;
                    }
                }
                if (n > 8) {
                    return 0xFF000000 | ((int) (rSum / n) << 16) | ((int) (gSum / n) << 8) | (int) (bSum / n);
                }
            }
        }
        return 0xFFFF9E4F;
    }

    private static void drawCoverStack(Canvas canvas, List<Bitmap> covers, int seedColor, Paint p) {
        List<Bitmap> valid = new ArrayList<>();
        if (covers != null) {
            for (Bitmap bm : covers) {
                if (bm != null && !bm.isRecycled() && bm.getWidth() > 0 && bm.getHeight() > 0) valid.add(bm);
            }
        }
        // 槽位：后左、后右、主前景（最右边缘约 354+旋转余量 < 370，避开 textX=410 的文字区）
        float[][] slots = {{50f, 96f, 168f, -10f}, {96f, 82f, 174f, 8f}, {140f, 62f, 208f, -2f}};
        for (int i = 0; i < slots.length; i++) {
            float x = slots[i][0], y = slots[i][1], size = slots[i][2], deg = slots[i][3];
            canvas.save();
            canvas.rotate(deg, x + size / 2, y + size / 2);
            RectF r = new RectF(x, y, x + size, y + size);
            Path clip = new Path();
            clip.addRoundRect(r, 24f, 24f, Path.Direction.CW);
            canvas.clipPath(clip);
            if (i < valid.size()) {
                Bitmap bm = valid.get(i);
                canvas.drawBitmap(bm, null, r, p);
            } else {
                int c1 = mixColor(seedColor, 0xFFFF8A5C, i * 0.22f);
                p.setShader(new LinearGradient(x, y, x + size, y + size, c1, 0xFF2A1512, Shader.TileMode.CLAMP));
                canvas.drawRect(r, p);
                p.setShader(null);
                p.setColor(0x55000000);
                canvas.drawCircle(x + size / 2, y + size / 2, size * 0.31f, p);
                p.setColor(0x99FFFFFF);
                canvas.drawCircle(x + size / 2, y + size / 2, size * 0.09f, p);
            }
            canvas.restore();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(0x99FFE8CC);
            canvas.drawRoundRect(r, 24f, 24f, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    private static void drawHeaderText(Canvas canvas, String title, String subtitle, String badgeText,
                                       int palIdx, Paint p) {
        float textX = 410f;
        float maxTextW = MusicStealthSpec.POSTER_W - textX - 96f;
        int accent = WARM_ACCENTS[palIdx];

        // 顶部胶囊标签（英文装饰字标）
        String capsule = "MBOX  ·  SONIC STEALTH POSTER";
        p.setTextSize(26f);
        p.setFakeBoldText(true);
        float capW = p.measureText(capsule) + 48f;
        p.setColor(withAlpha(accent, 0x33));
        canvas.drawRoundRect(new RectF(textX, 54f, textX + capW, 102f), 24f, 24f, p);
        p.setColor(lighten(accent, 0.30f));
        canvas.drawText(capsule, textX + 24f, 88f, p);
        p.setFakeBoldText(false);

        // 标题
        p.setColor(0xFFFFF6EA);
        p.setTextSize(66f);
        p.setFakeBoldText(true);
        drawEllipsized(canvas, title, textX, 178f, maxTextW - 240f, p);
        p.setFakeBoldText(false);

        // 右上角分片大角标
        if (badgeText != null && !badgeText.isEmpty()) {
            p.setTextAlign(Paint.Align.RIGHT);
            p.setColor(accent);
            p.setTextSize(44f);
            p.setFakeBoldText(true);
            canvas.drawText(badgeText, MusicStealthSpec.POSTER_W - 96f, 176f, p);
            p.setFakeBoldText(false);
            p.setTextAlign(Paint.Align.LEFT);
        }

        // 副标题
        p.setColor(0xC8F2DCC4);
        p.setTextSize(32f);
        drawEllipsized(canvas, subtitle, textX, 230f, maxTextW, p);
    }

    private static void drawEllipsized(Canvas canvas, String text, float x, float y, float maxW, Paint p) {
        if (text == null) return;
        if (p.measureText(text) <= maxW) {
            canvas.drawText(text, x, y, p);
            return;
        }
        String dots = "...";
        int lo = 0, hi = text.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (p.measureText(text, 0, mid) + p.measureText(dots) <= maxW) lo = mid;
            else hi = mid - 1;
        }
        canvas.drawText(text.substring(0, lo) + dots, x, y, p);
    }

    private static void drawVinylAnchor(Canvas canvas, float cx, float cy, Paint p) {
        // 柔和暖色外发光晕
        p.setShader(new RadialGradient(cx, cy, MusicStealthSpec.ANCHOR_GLOW_R,
                0x80FFB347, 0x00FFB347, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, MusicStealthSpec.ANCHOR_GLOW_R, p);
        p.setShader(null);

        // 暖白外环
        p.setColor(0xFFFBF3E6);
        canvas.drawCircle(cx, cy, MusicStealthSpec.ANCHOR_RING_R, p);
        // 深色黑胶盘
        p.setColor(0xFF14100E);
        canvas.drawCircle(cx, cy, MusicStealthSpec.ANCHOR_DISC_R, p);
        // 黑胶同心细纹
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.6f);
        p.setColor(0xFF3A2A22);
        canvas.drawCircle(cx, cy, 31f, p);
        canvas.drawCircle(cx, cy, 26f, p);
        canvas.drawCircle(cx, cy, 20.5f, p);
        p.setStyle(Paint.Style.FILL);
        // 中心暖金亮标
        p.setColor(0xFFFFB347);
        canvas.drawCircle(cx, cy, MusicStealthSpec.ANCHOR_CORE_R, p);
        p.setColor(0xFF14100E);
        canvas.drawCircle(cx, cy, 3.5f, p);
    }

    private static void drawWaveBars(Canvas canvas, Paint p) {
        float x = 110f;
        for (int i = 0; i < 26; i++) {
            float h = 16f + (float) (26 * Math.abs(Math.sin(i * 0.7)) + 10 * Math.abs(Math.cos(i * 1.3)));
            p.setColor(i % 3 == 0 ? 0xAAFFC46B : 0x55FF9E4F);
            canvas.drawRoundRect(new RectF(x, 2444f - h / 2, x + 7f, 2444f + h / 2), 4f, 4f, p);
            x += 14f;
        }
    }
}
