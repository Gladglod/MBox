package com.github.tvbox.osc.ui.adapter;

import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.bean.Movie;

import java.util.ArrayList;
import java.util.List;

/**
 * 聚合搜索结果：一个来源一组，组头显示来源名 / 「当前」/「更多」，
 * 组内是该来源自己的横滑影片卡片。
 */
public class SearchResultGroupAdapter extends BaseQuickAdapter<SearchResultGroupAdapter.Group, BaseViewHolder> {

    public interface Listener {
        void onVideoClick(Movie.Video video);

        void onMoreClick(String sourceName);
    }

    public static class Group {
        public final String sourceName;
        public final boolean current;
        public final List<Movie.Video> videos;
        final SearchResultCardAdapter cardAdapter = new SearchResultCardAdapter();

        public Group(String sourceName, boolean current, List<Movie.Video> videos) {
            this.sourceName = sourceName;
            this.current = current;
            this.videos = videos == null ? new ArrayList<Movie.Video>() : videos;
        }
    }

    private final Listener listener;

    public SearchResultGroupAdapter(Listener listener) {
        super(R.layout.item_search_source_group, new ArrayList<Group>());
        this.listener = listener;
    }

    @Override
    protected void convert(final BaseViewHolder helper, final Group item) {
        helper.setText(R.id.tvSourceName, item.sourceName);
        helper.setVisible(R.id.tvCurrentSource, item.current);
        helper.setText(R.id.tvSourceMore, mContext.getString(R.string.search_source_more));
        helper.getView(R.id.tvSourceMore).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onMoreClick(item.sourceName);
            }
        });

        RecyclerView rv = helper.getView(R.id.rvGroupMovies);
        if (rv.getLayoutManager() == null) {
            rv.setLayoutManager(new LinearLayoutManager(mContext, LinearLayoutManager.HORIZONTAL, false));
        }
        rv.setNestedScrollingEnabled(false);
        rv.setAdapter(item.cardAdapter);
        item.cardAdapter.setNewData(new ArrayList<>(item.videos));
        item.cardAdapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                if (listener == null || position < 0 || position >= item.cardAdapter.getData().size()) return;
                listener.onVideoClick(item.cardAdapter.getData().get(position));
            }
        });
    }
}
