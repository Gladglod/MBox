package com.github.tvbox.osc.ui.widget;

import android.graphics.Rect;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * 网格等距间隔。
 *
 * <p>首页「热门推荐」与分类页共用同一套网格，间距必须一致——
 * 以前只有分类页加了间距，落地页是 0dp，两页来回切会明显感到"呼吸感"不同。</p>
 *
 * <p>带头部视图（如短剧页的源胶囊 / 热榜 / 分节标题）时，头部本身是通栏的，
 * 不能再被左右缩进，通过 {@code skipCount} 跳过前 N 个位置。</p>
 */
public class GridSpacingItemDecoration extends RecyclerView.ItemDecoration {

    private final int space;
    private final int skipCount;
    private final boolean skipFirstRowTop;

    public GridSpacingItemDecoration(int space) {
        this(space, 0, false);
    }

    /** 首页网格可用：收掉首行顶部间距，让海报紧贴分类下划线 */
    public GridSpacingItemDecoration(int space, boolean skipFirstRowTop) {
        this(space, 0, skipFirstRowTop);
    }

    public GridSpacingItemDecoration(int space, int skipCount) {
        this(space, skipCount, false);
    }

    public GridSpacingItemDecoration(int space, int skipCount, boolean skipFirstRowTop) {
        this.space = space;
        this.skipCount = Math.max(0, skipCount);
        this.skipFirstRowTop = skipFirstRowTop;
    }

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view,
                               @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (skipCount > 0 && parent.getChildAdapterPosition(view) < skipCount) {
            outRect.set(0, 0, 0, 0);
            return;
        }
        outRect.left = space;
        outRect.right = space;
        outRect.top = space;
        outRect.bottom = space;
        if (skipFirstRowTop && parent.getLayoutManager() instanceof GridLayoutManager) {
            int span = ((GridLayoutManager) parent.getLayoutManager()).getSpanCount();
            int pos = parent.getChildAdapterPosition(view);
            if (pos >= 0 && pos < span) outRect.top = 0;
        }
    }
}
