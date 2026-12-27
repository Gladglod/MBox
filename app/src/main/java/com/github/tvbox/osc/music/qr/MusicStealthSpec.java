package com.github.tvbox.osc.music.qr;

/**
 * 隐形二维码海报（方案 4：色度 + 亮度双通道低幅度正弦载波 + EC H）的固定几何/信号 Profile。
 * <p>纯 Java 常量类，供海报绘制端、解码端与测试共同引用，避免两边参数漂移。</p>
 * <ul>
 *   <li>整海报尺寸 {@link #POSTER_W} × {@link #POSTER_H}，中部方形艺术码区 {@link #BOX_SIZE}²；</li>
 *   <li>标准网格跨度固定 {@link #SPAN} 模块（奇数且 %4==1，对应最大 V30 矩阵 137 模块）；
 *       实际二维码版本维度 dim <= SPAN 时按 ((SPAN-dim)/2) 整数模块偏移居中嵌入；</li>
 *   <li>4 个黑胶圆盘艺术锚点中心固定位于标准网格坐标 (-A, -A)、(SPAN+A, -A)、(-A, SPAN+A)、(SPAN+A, SPAN+A)，
 *       解码端通过锚点质心建立单应矩阵，无需可见回字定位角；</li>
 *   <li>载波为模块内二维余弦波 cv = cos(2πu)·cos(2πv)（u,v 为模块内 0~1 坐标）：
 *       亮度偏移 dL = ±A_L·cv（RGB 同加），色度偏移 dC = ±A_C·cv（R 加 dC、G 加 -0.299/0.587·dC 补偿亮度），
 *       使亮度特征 Y=0.299R+0.587G+0.114B 只含 dL、色度特征 F=R-G 只含 1.5094·dC，两通道数学上严格正交。</li>
 * </ul>
 */
public final class MusicStealthSpec {
    /** 海报整图尺寸（4:5 竖版） */
    public static final int POSTER_W = 2048;
    public static final int POSTER_H = 2560;

    /** 中部隐形码艺术区正方形边长与左上角坐标 */
    public static final int BOX_SIZE = 1920;
    public static final int BOX_X = (POSTER_W - BOX_SIZE) / 2; // 64
    public static final int BOX_Y = 400;

    /** 标准网格跨度（模块数），同时是 EC H 编码允许的最大矩阵边长（V30） */
    public static final int SPAN = 137;
    /** 单模块在标准海报上的像素边长 */
    public static final int CELL_PX = 12;
    /** 网格像素跨度 = 1644 */
    public static final int GRID_PX = SPAN * CELL_PX;
    /** 标准网格左上角在 BOX 内的像素偏移 = (1920-1644)/2 = 138 */
    public static final int GRID_ORIGIN_IN_BOX = (BOX_SIZE - GRID_PX) / 2;

    /** 锚点中心相对标准网格四角的外偏模块数 */
    public static final int ANCHOR_OFFSET_MODULES = 5;
    /** 锚点中心间距（像素） = (137 + 10) * 12 = 1764 */
    public static final int ANCHOR_SPAN_PX = GRID_PX + 2 * ANCHOR_OFFSET_MODULES * CELL_PX;
    /** 左上锚点中心在 BOX 内的像素坐标 = (1920-1764)/2 = 78 */
    public static final int ANCHOR_ORIGIN_IN_BOX = (BOX_SIZE - ANCHOR_SPAN_PX) / 2;

    /** 黑胶艺术锚点结构半径（海报像素） */
    public static final float ANCHOR_GLOW_R = 56f;
    public static final float ANCHOR_RING_R = 46f;
    public static final float ANCHOR_DISC_R = 38f;
    public static final float ANCHOR_CORE_R = 12f;

    /** 双通道载波默认摆幅（灰度级 0~255 尺度）；亮度主导抗 JPEG/灰度，色度在原图提供额外分集。
     *  亮度摆幅取 11：在大字号曲目文字与载波区重叠、再经 1080 宽 + JPEG70 重压时仍有足够纠错余量。 */
    public static final double DEFAULT_LUMA_AMPLITUDE = 11.0;
    public static final double DEFAULT_CHROMA_AMPLITUDE = 4.0;

    /** EC H 编码的分片目标长度（Base45 正文字符数） */
    public static final int TARGET_SHARD_CHARS = 1000;

    /** 色度补偿系数：-0.299 / 0.587，保证色度调整严格不改变 Y */
    public static final double CHROMA_GREEN_COMP = -0.299 / 0.587;

    private MusicStealthSpec() {
    }

    /** 标准网格左上角在整海报中的像素 X 坐标 */
    public static float gridOriginPosterX() {
        return BOX_X + GRID_ORIGIN_IN_BOX;
    }

    /** 标准网格左上角在整海报中的像素 Y 坐标 */
    public static float gridOriginPosterY() {
        return BOX_Y + GRID_ORIGIN_IN_BOX;
    }

    /**
     * 计算第 idx 个锚点（0=左上, 1=右上, 2=左下, 3=右下）中心在整海报标称尺寸下的像素坐标。
     */
    public static void anchorPosterCenter(int idx, float[] outXY) {
        boolean right = (idx & 1) != 0;
        boolean bottom = (idx & 2) != 0;
        outXY[0] = BOX_X + ANCHOR_ORIGIN_IN_BOX + (right ? ANCHOR_SPAN_PX : 0);
        outXY[1] = BOX_Y + ANCHOR_ORIGIN_IN_BOX + (bottom ? ANCHOR_SPAN_PX : 0);
    }
}
