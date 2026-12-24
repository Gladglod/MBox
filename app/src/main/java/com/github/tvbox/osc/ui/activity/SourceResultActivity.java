package com.github.tvbox.osc.ui.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.base.BaseActivity;
import com.github.tvbox.osc.bean.Movie;
import com.github.tvbox.osc.ui.adapter.SearchResultCardAdapter;
import com.github.tvbox.osc.ui.widget.GridSpacingItemDecoration;
import com.github.tvbox.osc.util.FastClickCheckUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 搜索结果里点某个来源的「更多」后进入的独立页。
 *
 * <p>只展示该来源的搜索结果，三列竖版海报网格；海报上的角标与主搜索结果一致
 * （★评分 / 集数），片名下方是年份。</p>
 */
public class SourceResultActivity extends BaseActivity {

    public static final String EXTRA_SOURCE_NAME = "sourceName";
    public static final String EXTRA_VIDEOS = "sourceVideos";

    @Override
    protected int getLayoutResID() {
        return R.layout.activity_source_result;
    }

    @Override
    protected void init() {
        String sourceName = "";
        List<Movie.Video> videos = new ArrayList<>();
        Bundle extras = getIntent() == null ? null : getIntent().getExtras();
        if (extras != null) {
            sourceName = extras.getString(EXTRA_SOURCE_NAME, "");
            Object raw = extras.getSerializable(EXTRA_VIDEOS);
            if (raw instanceof ArrayList) {
                videos = (ArrayList<Movie.Video>) raw;
            } else if (raw instanceof List) {
                videos = (List<Movie.Video>) raw;
            }
        }

        ((android.widget.TextView) findViewById(R.id.tvSourceTitle)).setText(sourceName);
        View srcBack = findViewById(R.id.ivSourceBack);
        srcBack.setBackground(com.github.tvbox.osc.ui.widget.GlassSurface.circle(this));
        com.github.tvbox.osc.util.MotionCompat.attachPressScale(srcBack);
        findViewById(R.id.ivSourceBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                finish();
            }
        });

        RecyclerView rv = findViewById(R.id.rvSourceResults);
        rv.setLayoutManager(new GridLayoutManager(mContext, 3));
        rv.addItemDecoration(new GridSpacingItemDecoration(
                (int) getResources().getDimension(R.dimen.vs_8)));
        rv.setNestedScrollingEnabled(true);

        SearchResultCardAdapter adapter = new SearchResultCardAdapter(R.layout.item_source_result_grid);
        adapter.setNewData(videos);
        adapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                FastClickCheckUtil.check(view);
                if (position < 0 || position >= adapter.getData().size()) return;
                Movie.Video video = (Movie.Video) adapter.getData().get(position);
                if (video == null) return;
                Bundle bundle = new Bundle();
                bundle.putString("id", video.id);
                bundle.putString("sourceKey", video.sourceKey);
                bundle.putString("title", video.name);
                bundle.putString("picture", video.pic);
                jumpActivity(DetailActivity.class, bundle);
            }
        });
        rv.setAdapter(adapter);
    }
}
