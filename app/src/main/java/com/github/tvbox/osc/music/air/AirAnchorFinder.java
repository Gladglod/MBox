package com.github.tvbox.osc.music.air;

/**
 * 屏幕对传接收端专用锚点定位器（纯 Java，无 Android 依赖）。
 *
 * <p>相机画面里发送端海报只占画面一部分、且存在缩放/透视/旋转，静态海报解码器按整图比例猜锚点位置的
 * 方式不再适用。这里改为：降采样取局部最大亮度 → 自适应阈值找亮斑连通域（发送端锚点是纯白大外盘 +
 * 深色内盘，远亮于暖色底图）→ 全分辨率环形/暗心校验过滤文字等干扰 → 从候选中选面积最大且几何合理的
 * 四点四边形 → 按图像方位返回 [左上, 右上, 左下, 右下] 四个锚点中心。</p>
 */
public final class AirAnchorFinder {
    private AirAnchorFinder() {
    }

    /** 返回 [4][2] 锚点中心像素坐标（左上、右上、左下、右下），失败返回 null */
    public static float[][] find(int[] pixels, int w, int h) {
        if (pixels == null || w < 160 || h < 160 || pixels.length < w * h) return null;
        int ds = Math.max(1, w / 320);
        int dw = w / ds;
        int dh = h / ds;
        if (dw < 40 || dh < 40) return null;

        int[] luma = new int[dw * dh];
        int maxLuma = 0;
        for (int by = 0; by < dh; by++) {
            int y0 = by * ds;
            for (int bx = 0; bx < dw; bx++) {
                int x0 = bx * ds;
                int m = 0;
                for (int yy = 0; yy < ds; yy++) {
                    int row = (y0 + yy) * w + x0;
                    for (int xx = 0; xx < ds; xx++) {
                        int p = pixels[row + xx];
                        int lum = (((p >> 16) & 255) * 77 + ((p >> 8) & 255) * 150 + (p & 255) * 29) >> 8;
                        if (lum > m) m = lum;
                    }
                }
                luma[by * dw + bx] = m;
                if (m > maxLuma) maxLuma = m;
            }
        }
        if (maxLuma < 90) return null;
        int threshold = Math.max(185, (int) (maxLuma * 0.84));
        if (threshold > maxLuma - 10) threshold = Math.max(110, maxLuma - 25);

        boolean[] mask = new boolean[dw * dh];
        for (int i = 0; i < luma.length; i++) mask[i] = luma[i] >= threshold;

        // 8 邻域连通域
        int[] queue = new int[dw * dh];
        boolean[] visited = new boolean[dw * dh];
        java.util.List<Candidate> candidates = new java.util.ArrayList<>();
        for (int start = 0; start < mask.length; start++) {
            if (!mask[start] || visited[start]) continue;
            int qh = 0, qt = 0;
            queue[qt++] = start;
            visited[start] = true;
            int area = 0;
            int minX = dw, maxX = -1, minY = dh, maxY = -1;
            long sumX = 0, sumY = 0;
            while (qh < qt) {
                int idx = queue[qh++];
                int x = idx % dw;
                int y = idx / dw;
                area++;
                sumX += x;
                sumY += y;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
                for (int oy = -1; oy <= 1; oy++) {
                    int ny = y + oy;
                    if (ny < 0 || ny >= dh) continue;
                    for (int ox = -1; ox <= 1; ox++) {
                        if (ox == 0 && oy == 0) continue;
                        int nx = x + ox;
                        if (nx < 0 || nx >= dw) continue;
                        int ni = ny * dw + nx;
                        if (!mask[ni] || visited[ni]) continue;
                        visited[ni] = true;
                        queue[qt++] = ni;
                    }
                }
            }
            if (area < 6) continue;
            int bw = maxX - minX + 1;
            int bh = maxY - minY + 1;
            if (bw < 3 || bh < 3 || bw > 90 || bh > 90) continue;
            double aspect = bw / (double) bh;
            if (aspect < 0.55 || aspect > 1.8) continue;
            double fill = area / (double) (bw * bh);
            if (fill < 0.16 || fill > 0.92) continue;
            double cx = (sumX / (double) area + 0.5) * ds;
            double cy = (sumY / (double) area + 0.5) * ds;
            double radius = Math.max(bw, bh) * ds * 0.5;
            Candidate c = verifyCandidate(pixels, w, h, cx, cy, radius, threshold);
            if (c != null) candidates.add(c);
        }
        if (candidates.size() < 4) return null;

        // 按分数排序，最多保留前 8 个候选
        candidates.sort((a, b) -> Double.compare(b.score, a.score));
        if (candidates.size() > 8) candidates = candidates.subList(0, 8);

        // 枚举四元组，选几何合理且面积最大的四边形
        int n = candidates.size();
        float[][] bestQuad = null;
        double bestArea = 0;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                for (int k = j + 1; k < n; k++) {
                    for (int l = k + 1; l < n; l++) {
                        float[][] quad = orderConvexQuad(
                                candidates.get(i), candidates.get(j), candidates.get(k), candidates.get(l));
                        if (quad == null) continue;
                        double area = quadArea(quad);
                        if (area > bestArea) {
                            bestArea = area;
                            bestQuad = quad;
                        }
                    }
                }
            }
        }
        if (bestQuad == null) return null;
        if (bestArea < w * (double) h * 0.008) return null;

        // 规范化为 [左上, 右上, 左下, 右下]
        float[][] out = new float[4][2];
        float[][] sorted = bestQuad.clone();
        java.util.Arrays.sort(sorted, (a, b) -> Float.compare(a[1], b[1]));
        float[][] top = {sorted[0], sorted[1]};
        float[][] bottom = {sorted[2], sorted[3]};
        if (top[0][0] > top[1][0]) {
            float[] t = top[0]; top[0] = top[1]; top[1] = t;
        }
        if (bottom[0][0] > bottom[1][0]) {
            float[] t = bottom[0]; bottom[0] = bottom[1]; bottom[1] = t;
        }
        out[0] = top[0];
        out[1] = top[1];
        out[2] = bottom[0];
        out[3] = bottom[1];
        return out;
    }

    private static final class Candidate {
        final float x, y;
        final double score;

        Candidate(float x, float y, double score) {
            this.x = x;
            this.y = y;
            this.score = score;
        }
    }

    /** 全分辨率环形亮 / 内盘暗校验，过滤文字等亮斑 */
    private static Candidate verifyCandidate(int[] pixels, int w, int h, double cx, double cy,
                                             double radius, int threshold) {
        if (cx < radius * 0.5 || cy < radius * 0.5 || cx > w - radius * 0.5 || cy > h - radius * 0.5) {
            return null;
        }
        double rRing = radius * 0.80;
        double rInner = radius * 0.32;
        double ringSum = 0;
        int ringLit = 0;
        int ringCount = 24;
        for (int i = 0; i < ringCount; i++) {
            double ang = 2 * Math.PI * i / ringCount;
            int px = (int) Math.round(cx + rRing * Math.cos(ang));
            int py = (int) Math.round(cy + rRing * Math.sin(ang));
            if (px < 0 || py < 0 || px >= w || py >= h) return null;
            double lum = lumaOf(pixels[py * w + px]);
            ringSum += lum;
            if (lum >= threshold * 0.82) ringLit++;
        }
        if (ringLit < ringCount * 0.62) return null;
        double meanRing = ringSum / ringCount;

        double innerSum = 0;
        int innerCount = 12;
        for (int i = 0; i < innerCount; i++) {
            double ang = 2 * Math.PI * (i + 0.5) / innerCount;
            int px = (int) Math.round(cx + rInner * Math.cos(ang));
            int py = (int) Math.round(cy + rInner * Math.sin(ang));
            if (px < 0 || py < 0 || px >= w || py >= h) return null;
            innerSum += lumaOf(pixels[py * w + px]);
        }
        double meanInner = innerSum / innerCount;
        double contrast = meanRing - meanInner;
        if (contrast < 55 || meanInner > 130) return null;
        double score = contrast + ringLit * 3.0;
        double[] refined = refineCenter(pixels, w, h, cx, cy, radius, threshold);
        if (refined != null) {
            cx = refined[0];
            cy = refined[1];
        }
        return new Candidate((float) cx, (float) cy, score);
    }

    /**
     * 降采样连通域给出的中心有 ±ds 像素量化误差（模块仅约 5px 时会导致解码失败），
     * 这里在全分辨率上用「白环亮像素质心 + 深色内盘质心」做亚像素精修。
     */
    private static double[] refineCenter(int[] pixels, int w, int h, double cx, double cy,
                                         double radius, int threshold) {
        double rOuter = radius * 1.04;
        double rInner = radius * 0.58;
        int x0 = Math.max(0, (int) Math.floor(cx - rOuter - 1));
        int x1 = Math.min(w - 1, (int) Math.ceil(cx + rOuter + 1));
        int y0 = Math.max(0, (int) Math.floor(cy - rOuter - 1));
        int y1 = Math.min(h - 1, (int) Math.ceil(cy + rOuter + 1));
        double ringSx = 0, ringSy = 0, ringW = 0;
        double discSx = 0, discSy = 0, discW = 0;
        double brightThr = threshold * 0.80;
        double darkThr = threshold * 0.48;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                double dx = x - cx, dy = y - cy;
                double d2 = dx * dx + dy * dy;
                if (d2 > rOuter * rOuter) continue;
                double lum = lumaOf(pixels[y * w + x]);
                if (d2 >= rInner * rInner) {
                    if (lum >= brightThr) {
                        double wgt = lum - brightThr + 1.0;
                        ringSx += x * wgt;
                        ringSy += y * wgt;
                        ringW += wgt;
                    }
                } else {
                    if (lum <= darkThr) {
                        double wgt = darkThr - lum + 1.0;
                        discSx += x * wgt;
                        discSy += y * wgt;
                        discW += wgt;
                    }
                }
            }
        }
        double ncx = cx, ncy = cy;
        boolean ok = false;
        if (ringW > 0) {
            double rx = ringSx / ringW, ry = ringSy / ringW;
            if (Math.hypot(rx - cx, ry - cy) <= radius * 0.25) {
                ncx = rx;
                ncy = ry;
                ok = true;
            }
        }
        if (discW > 0) {
            double dx = discSx / discW, dy = discSy / discW;
            if (Math.hypot(dx - cx, dy - cy) <= radius * 0.25) {
                if (ok) {
                    ncx = (ncx + dx) * 0.5;
                    ncy = (ncy + dy) * 0.5;
                } else {
                    ncx = dx;
                    ncy = dy;
                    ok = true;
                }
            }
        }
        return ok ? new double[]{ncx, ncy} : null;
    }

    private static double lumaOf(int rgb) {
        return 0.299 * ((rgb >> 16) & 255) + 0.587 * ((rgb >> 8) & 255) + 0.114 * (rgb & 255);
    }

    /** 按质心角度排序并验证凸四边形/边长比例 */
    private static float[][] orderConvexQuad(Candidate a, Candidate b, Candidate c, Candidate d) {
        float[][] pts = {{a.x, a.y}, {b.x, b.y}, {c.x, c.y}, {d.x, d.y}};
        double cx = (a.x + b.x + c.x + d.x) * 0.25;
        double cy = (a.y + b.y + c.y + d.y) * 0.25;
        java.util.Arrays.sort(pts, (p, q) -> {
            double ap = Math.atan2(p[1] - cy, p[0] - cx);
            double aq = Math.atan2(q[1] - cy, q[0] - cx);
            return Double.compare(ap, aq);
        });
        // 凸性检查（同向叉积）
        int sign = 0;
        for (int i = 0; i < 4; i++) {
            float[] p0 = pts[i];
            float[] p1 = pts[(i + 1) % 4];
            float[] p2 = pts[(i + 2) % 4];
            double cross = (p1[0] - p0[0]) * (double) (p2[1] - p1[1])
                    - (p1[1] - p0[1]) * (double) (p2[0] - p1[0]);
            int s = cross > 0 ? 1 : (cross < 0 ? -1 : 0);
            if (s == 0) return null;
            if (sign == 0) sign = s;
            else if (s != sign) return null;
        }
        double[] sides = new double[4];
        for (int i = 0; i < 4; i++) {
            float[] p0 = pts[i];
            float[] p1 = pts[(i + 1) % 4];
            sides[i] = Math.hypot(p1[0] - p0[0], p1[1] - p0[1]);
            if (sides[i] < 12) return null;
        }
        double ratio1 = Math.min(sides[0], sides[2]) / Math.max(sides[0], sides[2]);
        double ratio2 = Math.min(sides[1], sides[3]) / Math.max(sides[1], sides[3]);
        if (ratio1 < 0.45 || ratio2 < 0.45) return null;
        return pts;
    }

    private static double quadArea(float[][] q) {
        double s = 0;
        for (int i = 0; i < 4; i++) {
            float[] a = q[i];
            float[] b = q[(i + 1) % 4];
            s += a[0] * (double) b[1] - b[0] * (double) a[1];
        }
        return Math.abs(s) * 0.5;
    }
}
