package com.github.tvbox.osc.ui.adapter;


import com.github.tvbox.osc.util.ThemeUtil;
import android.content.Context;
import android.widget.TextView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;

import java.util.ArrayList;

/**
 * 搜索页「热门搜索」排行榜。
 *
 * <p>前三名用强调色 + 「热」标签，其余名次用三级文字色，和原型里的热榜列表同一套层级；
 * 名次直接由条目位置得出，不额外维护字段。</p>
 */
public class HotSearchAdapter extends BaseQuickAdapter<String, BaseViewHolder> {

    public HotSearchAdapter() {
        super(R.layout.item_search_hot, new ArrayList<String>());
    }

    @Override
    protected void convert(BaseViewHolder helper, String item) {
        int position = helper.getLayoutPosition();
        Context context = helper.itemView.getContext();

        TextView rank = helper.getView(R.id.tvRank);
        rank.setText(String.valueOf(position + 1));
        boolean top = position < 3;
        rank.setTextColor(ThemeUtil.resolveColor(context, 
                top ? R.color.ui_accent : R.color.ui_text_tertiary));

        helper.setText(R.id.tvWord, item == null ? "" : item);
        helper.setGone(R.id.tvHotTag, top);
    }
}
