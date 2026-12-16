package com.github.tvbox.osc.ui.adapter;

import android.view.KeyEvent;
import android.view.View;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.bean.DanmuSearchResult;
import com.github.tvbox.osc.util.DanmuTitleUtil;

import java.util.ArrayList;

/** 搜索弹幕第二层：某一部剧下的每一集（原始标题 + 挂载按钮） */
public class SearchDanmuAdapter extends BaseQuickAdapter<DanmuSearchResult, BaseViewHolder> {

    /** 当前正在播放的集数，0 表示未知（不做「疑似此集」标记） */
    private int currentEpisode = 0;
    /** 当前搜索词，用于从裸数字标题里辅助识别集数 */
    private String keyword = "";

    public SearchDanmuAdapter() {
        super(R.layout.item_search_danmu_result, new ArrayList<DanmuSearchResult>());
    }

    public void setCurrentEpisode(int episode, String keyword) {
        this.currentEpisode = episode;
        this.keyword = keyword == null ? "" : keyword;
    }

    @Override
    protected void convert(BaseViewHolder helper, DanmuSearchResult item) {
        // 集标题原样显示接口返回的内容，不做任何裁剪/改写
        helper.setText(R.id.danmuName, item.getName());
        View guess = helper.getView(R.id.danmuGuess);
        if (guess != null) {
            int ep = item.getEpisode() > 0 ? item.getEpisode() : DanmuTitleUtil.episodeOf(item.getName(), keyword);
            guess.setVisibility(currentEpisode > 0 && ep == currentEpisode ? View.VISIBLE : View.GONE);
        }
        View divider = helper.getView(R.id.danmuDivider);
        if (divider != null) {
            divider.setVisibility(helper.getLayoutPosition() == getData().size() - 1 ? View.GONE : View.VISIBLE);
        }
        helper.addOnClickListener(R.id.danmuItem);
        helper.addOnClickListener(R.id.danmuMount);
        View itemView = helper.getView(R.id.danmuItem);
        itemView.setOnKeyListener((view, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_UP
                    && (keyCode == KeyEvent.KEYCODE_ENTER
                    || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                    || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                    || keyCode == KeyEvent.KEYCODE_BUTTON_A)) {
                view.performClick();
                return true;
            }
            return false;
        });
    }
}
