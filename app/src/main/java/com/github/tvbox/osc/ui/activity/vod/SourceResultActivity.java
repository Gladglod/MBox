package com.github.tvbox.osc.ui.activity.vod;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.base.BaseActivity;
import com.github.tvbox.osc.bean.Movie;
import com.github.tvbox.osc.ui.adapter.SearchResultCardAdapter;
import com.github.tvbox.osc.ui.widget.GlassSurface;
import com.github.tvbox.osc.ui.widget.GridSpacingItemDecoration;
import com.github.tvbox.osc.util.FastClickCheckUtil;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.MotionCompat;
import com.orhanobut.hawk.Hawk;

import java.util.ArrayList;
import java.util.List;

/**
 * 搜索结果里点某个来源的「更多」后进入的独立页。
 *
 * <p>只展示该来源的搜索结果，默认三列竖版海报网格，右上角玻璃钮可切换为单行列表；
 * 海报上的角标与主搜索结果一致（★评分 / 集数），片名下方是年份（列表模式额外显示备注）。</p>
 */
public class SourceResultActivity extends BaseActivity {

    public static final String EXTRA_SOURCE_NAME = "sourceName";
    public static final String EXTRA_VIDEOS = "sourceVideos";

    private RecyclerView rvResults;
    private ImageView ivViewToggle;
    private GridSpacingItemDecoration gridDecoration;
    private List<Movie.Video> sourceVideos = new ArrayList<>();
    private boolean listMode;

    @Override
    protected int getLayoutResID() {
        return R.layout.activity_source_result;
    }

    @Override
    protected void init() {
        String sourceName = "";
        sourceVideos = new ArrayList<>();
        Bundle extras = getIntent() == null ? null : getIntent().getExtras();
        if (extras != null) {
            sourceName = extras.getString(EXTRA_SOURCE_NAME, "");
            Object raw = extras.getSerializable(EXTRA_VIDEOS);
            if (raw instanceof List) {
                sourceVideos = (List<Movie.Video>) raw;
            }
        }

        ((android.widget.TextView) findViewById(R.id.tvSourceTitle)).setText(sourceName);
        View srcBack = findViewById(R.id.ivSourceBack);
        srcBack.setBackground(GlassSurface.circle(this));
        MotionCompat.attachPressScale(srcBack);
        srcBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                finish();
            }
        });

        rvResults = findViewById(R.id.rvSourceResults);
        rvResults.setNestedScrollingEnabled(true);

        ivViewToggle = findViewById(R.id.ivSourceViewToggle);
        ivViewToggle.setBackground(GlassSurface.circle(this));
        MotionCompat.attachPressScale(ivViewToggle);
        listMode = Hawk.get(HawkConfig.SOURCE_RESULT_LIST_MODE, false);
        ivViewToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                listMode = !listMode;
                Hawk.put(HawkConfig.SOURCE_RESULT_LIST_MODE, listMode);
                applyViewMode();
            }
        });
        applyViewMode();
    }

    private void applyViewMode() {
        if (gridDecoration != null) {
            rvResults.removeItemDecoration(gridDecoration);
            gridDecoration = null;
        }
        SearchResultCardAdapter adapter;
        if (listMode) {
            rvResults.setLayoutManager(new LinearLayoutManager(mContext));
            adapter = new SearchResultCardAdapter(R.layout.item_source_result_list);
            ivViewToggle.setImageResource(R.drawable.ic_view_grid);
        } else {
            rvResults.setLayoutManager(new GridLayoutManager(mContext, 3));
            gridDecoration = new GridSpacingItemDecoration(
                    (int) getResources().getDimension(R.dimen.vs_8));
            rvResults.addItemDecoration(gridDecoration);
            adapter = new SearchResultCardAdapter(R.layout.item_source_result_grid);
            ivViewToggle.setImageResource(R.drawable.ic_view_list);
        }
        adapter.setNewData(new ArrayList<>(sourceVideos));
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
        rvResults.setAdapter(adapter);
    }
}
