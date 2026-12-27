package com.github.tvbox.osc.ui.dialog;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.bean.VodInfo;
import com.github.tvbox.osc.util.FastClickCheckUtil;
import com.github.tvbox.osc.util.ThemeUtil;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 播放器选集对话框（样式对齐弹幕对话框 SearchDanmuDialog）：
 * - 右侧悬浮半透明玻璃卡 + 头部圆徽标/标题/关闭 + 胶囊分段 tab + 单列剧集行列表；
 * - 每 50 集一个 tab（标题 1-50、51-100…，末组按实际集数收尾）；总集数 ≤50 时不显示 tab 栏，直接单列展示；
 * - 构造器接收完整剧集列表与全局当前播放索引，selectEpisode 回调的也是该完整列表中的全局下标。
 */
public class EpisodeDialog extends BaseDialog {
    private static final int PAGE_SIZE = 50;

    public interface EpisodeSelectListener {
        /** position 为传入构造器的完整 episodes 列表中的全局下标 */
        void selectEpisode(int position);
    }

    private final List<VodInfo.VodSeries> episodes;
    private final int selectedPosition;
    private final EpisodeSelectListener listener;
    private final List<TextView> tabViews = new ArrayList<>();

    private LinearLayoutManager listLayoutManager;
    private EpisodeAdapter adapter;
    private HorizontalScrollView tabScroll;
    private LinearLayout tabContainer;
    private int currentPage = 0;

    public EpisodeDialog(@NonNull @NotNull Context context, String title, List<VodInfo.VodSeries> episodes, int selectedPosition, EpisodeSelectListener listener) {
        super(context);
        if (context instanceof Activity) setOwnerActivity((Activity) context);
        this.episodes = episodes == null ? new ArrayList<>() : new ArrayList<>(episodes);
        this.selectedPosition = Math.max(0, Math.min(selectedPosition, Math.max(0, this.episodes.size() - 1)));
        this.listener = listener;
        setContentView(R.layout.dialog_episode);
        applyDialogInsetsToView(findViewById(R.id.dialog_root), false, SIDE_ALL);
        init(title);
        applyResponsiveSize();
    }

    private void init(String title) {
        TextView episodeTitle = findViewById(R.id.episode_title);
        if (episodeTitle != null) {
            episodeTitle.setText(TextUtils.isEmpty(title) ? "选集" : title);
        }
        TextView summary = findViewById(R.id.episode_summary);
        if (summary != null) {
            String currentName = episodes.isEmpty() ? "" : episodes.get(selectedPosition).name;
            summary.setText("共 " + episodes.size() + " 集"
                    + (TextUtils.isEmpty(currentName) ? "" : "  ·  当前：" + currentName));
        }

        View root = findViewById(R.id.dialog_root);
        if (root != null) root.setOnClickListener(v -> dismiss());
        View closeBtn = findViewById(R.id.iv_close);
        if (closeBtn != null) closeBtn.setOnClickListener(v -> dismiss());

        RecyclerView listView = findViewById(R.id.episode_list);
        listLayoutManager = new LinearLayoutManager(getContext(), LinearLayoutManager.VERTICAL, false);
        listView.setLayoutManager(listLayoutManager);
        listView.setHasFixedSize(true);
        adapter = new EpisodeAdapter(selectedPosition);
        listView.setAdapter(adapter);
        adapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter baseQuickAdapter, View view, int position) {
                onRowClick(view, position);
            }
        });
        // item_series_compact 根布局不可点击，内层 episode_row 才是 clickable=true：
        // 必须同时注册子 View 点击（convert 中 addOnClickListener），否则点击被 episode_row 消费而不回调
        adapter.setOnItemChildClickListener(new BaseQuickAdapter.OnItemChildClickListener() {
            @Override
            public void onItemChildClick(BaseQuickAdapter baseQuickAdapter, View view, int position) {
                if (view.getId() != R.id.episode_row) return;
                onRowClick(view, position);
            }
        });

        buildTabs();
    }

    private void onRowClick(View view, int position) {
        FastClickCheckUtil.check(view);
        int globalPosition = adapter.getPageStart() + position;
        if (globalPosition < 0 || globalPosition >= episodes.size()) return;
        dismiss();
        if (listener != null) listener.selectEpisode(globalPosition);
    }

    private void buildTabs() {
        tabScroll = findViewById(R.id.episode_tab_scroll);
        tabContainer = findViewById(R.id.episode_tabs);
        tabViews.clear();
        if (tabContainer != null) tabContainer.removeAllViews();

        int total = episodes.size();
        int pageCount = (total + PAGE_SIZE - 1) / PAGE_SIZE;
        if (total <= PAGE_SIZE || pageCount <= 1) {
            // 未超过 50 集：不显示 tab 栏，直接单列展示全部
            if (tabScroll != null) tabScroll.setVisibility(View.GONE);
            adapter.setPage(0, episodes);
            scrollListToInitialSelected(episodes, 0);
            return;
        }

        if (tabScroll != null) tabScroll.setVisibility(View.VISIBLE);
        for (int page = 0; page < pageCount; page++) {
            final int pageIndex = page;
            int start = page * PAGE_SIZE + 1;
            int end = Math.min((page + 1) * PAGE_SIZE, total);
            TextView tab = new TextView(getContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(30));
            lp.setMargins(dp(2), 0, dp(2), 0);
            tab.setLayoutParams(lp);
            tab.setGravity(Gravity.CENTER);
            tab.setSingleLine(true);
            tab.setTextSize(12);
            tab.setPadding(dp(12), 0, dp(12), 0);
            tab.setText(start + "-" + end);
            tab.setOnClickListener(v -> {
                FastClickCheckUtil.check(tab);
                if (currentPage != pageIndex) selectPage(pageIndex, false);
            });
            tabContainer.addView(tab);
            tabViews.add(tab);
        }
        selectPage(selectedPosition / PAGE_SIZE, true);
    }

    private void selectPage(int page, boolean initialLocate) {
        int pageCount = tabViews.size();
        if (pageCount == 0) return;
        currentPage = Math.max(0, Math.min(page, pageCount - 1));
        refreshTabStyles();

        int start = currentPage * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, episodes.size());
        List<VodInfo.VodSeries> pageEpisodes = new ArrayList<>(episodes.subList(start, end));
        adapter.setPage(start, pageEpisodes);

        if (initialLocate) {
            scrollListToInitialSelected(pageEpisodes, start);
        } else {
            RecyclerView listView = findViewById(R.id.episode_list);
            if (listView != null) listView.scrollToPosition(0);
        }
        scrollActiveTabIntoView();
    }

    private void scrollListToInitialSelected(final List<VodInfo.VodSeries> shown, final int pageStart) {
        RecyclerView listView = findViewById(R.id.episode_list);
        if (listView == null || listLayoutManager == null) return;
        int localSelected = selectedPosition - pageStart;
        if (localSelected < 0 || localSelected >= shown.size()) localSelected = 0;
        final int targetPos = Math.max(0, localSelected - 2);
        listView.post(new Runnable() {
            @Override
            public void run() {
                if (isShowing()) {
                    listLayoutManager.scrollToPositionWithOffset(targetPos, dp(6));
                }
            }
        });
    }

    private void refreshTabStyles() {
        int accentColor = ThemeUtil.resolveColor(getContext(), R.color.ui_accent);
        int normalColor = ContextCompat.getColor(getContext(), R.color.ui_text_secondary);
        for (int i = 0; i < tabViews.size(); i++) {
            TextView tab = tabViews.get(i);
            boolean selected = i == currentPage;
            if (selected) {
                tab.setBackgroundResource(R.drawable.bg_danmu_chip_selected);
                tab.setTextColor(accentColor);
                tab.setTypeface(Typeface.DEFAULT_BOLD);
            } else {
                tab.setBackgroundColor(Color.TRANSPARENT);
                tab.setTextColor(normalColor);
                tab.setTypeface(Typeface.DEFAULT);
            }
        }
    }

    private void scrollActiveTabIntoView() {
        if (tabScroll == null) return;
        tabScroll.post(new Runnable() {
            @Override
            public void run() {
                if (currentPage >= tabViews.size()) return;
                View active = tabViews.get(currentPage);
                int targetX = active.getLeft() - (tabScroll.getWidth() - active.getWidth()) / 2;
                tabScroll.scrollTo(Math.max(0, targetX), 0);
            }
        });
    }

    private void applyResponsiveSize() {
        try {
            android.util.DisplayMetrics dm = getContext().getResources().getDisplayMetrics();
            View card = findViewById(R.id.dialog_card);
            if (card == null) return;
            boolean portrait = dm.widthPixels <= dm.heightPixels;
            int maxWidth = dm.widthPixels - dp(24);
            int width = portrait
                    ? Math.min((int) (dm.widthPixels * 0.92f), dp(420))
                    : Math.min((int) (dm.widthPixels * 0.38f), dp(380));
            width = Math.min(width, maxWidth);
            width = Math.max(width, Math.min(dp(280), maxWidth));
            int height = portrait
                    ? Math.min((int) (dm.heightPixels * 0.86f), dp(620))
                    : Math.min((int) (dm.heightPixels * 0.90f), dp(620));
            height = Math.min(height, dm.heightPixels - dp(24));
            int gravity = portrait ? Gravity.CENTER : Gravity.END | Gravity.CENTER_VERTICAL;

            ViewGroup.LayoutParams lp = card.getLayoutParams();
            lp.width = width;
            lp.height = height;
            if (lp instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams llp = (LinearLayout.LayoutParams) lp;
                llp.gravity = gravity;
                llp.topMargin = 0;
                llp.bottomMargin = 0;
            }
            card.setLayoutParams(lp);
        } catch (Throwable th) {
            th.printStackTrace();
        }
    }

    private int dp(int value) {
        return Math.round(value * getContext().getResources().getDisplayMetrics().density);
    }

    @Override
    public void show() {
        super.show();
        if (!isShowing()) return;
        applyResponsiveSize();
        Window window = getWindow();
        if (window != null) {
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        }
    }

    private static class EpisodeAdapter extends BaseQuickAdapter<VodInfo.VodSeries, BaseViewHolder> {
        private final int selectedGlobalPosition;
        private int pageStart = 0;

        EpisodeAdapter(int selectedGlobalPosition) {
            super(R.layout.item_series_compact, new ArrayList<VodInfo.VodSeries>());
            this.selectedGlobalPosition = selectedGlobalPosition;
        }

        void setPage(int pageStart, List<VodInfo.VodSeries> data) {
            this.pageStart = pageStart;
            setNewData(data);
        }

        int getPageStart() {
            return pageStart;
        }

        @Override
        protected void convert(BaseViewHolder helper, VodInfo.VodSeries item) {
            helper.addOnClickListener(R.id.episode_row);
            int globalPosition = pageStart + helper.getAdapterPosition();
            boolean isCurrent = globalPosition == selectedGlobalPosition;
            View row = helper.getView(R.id.episode_row);
            TextView series = helper.getView(R.id.tvSeries);
            View badge = helper.getView(R.id.tv_playing_badge);
            series.setText(item == null || TextUtils.isEmpty(item.name) ? "" : item.name);
            if (isCurrent) {
                row.setBackgroundResource(R.drawable.bg_chip_selected);
                series.setTextColor(ThemeUtil.resolveColor(mContext, R.color.ui_accent));
                series.setTypeface(Typeface.DEFAULT_BOLD);
                badge.setVisibility(View.VISIBLE);
            } else {
                row.setBackgroundResource(R.drawable.bg_glass_card_chip);
                series.setTextColor(ContextCompat.getColor(mContext, R.color.ui_text_primary));
                series.setTypeface(Typeface.DEFAULT);
                badge.setVisibility(View.GONE);
            }
        }
    }
}
