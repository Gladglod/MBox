package com.github.tvbox.osc.ui.adapter;


import com.github.tvbox.osc.util.ThemeUtil;
import android.widget.TextView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.ui.widget.GlassSurface;
import com.github.tvbox.osc.bean.LiveChannelGroup;

import java.util.ArrayList;


/**
 * 直播分类（左侧竖排玻璃行）。
 *
 * <p>分类纵向排成一列，选中态用主题色浅底 + 主题色描边，与设置抽屉、EPG 日期列一致；
 * 文字使用语义色，日/夜模式都协调。</p>
 */
public class LiveChannelGroupAdapter extends BaseQuickAdapter<LiveChannelGroup, BaseViewHolder> {
    private int selectedGroupIndex = -1;
    private int focusedGroupIndex = -1;

    public LiveChannelGroupAdapter() {
        super(R.layout.item_live_group_chip, new ArrayList<>());
    }

    @Override
    protected void convert(BaseViewHolder holder, LiveChannelGroup item) {
        TextView tvGroupName = holder.getView(R.id.tvChannelGroupName);
        tvGroupName.setText(item.getGroupName());
        int groupIndex = item.getGroupIndex();
        boolean selected = groupIndex == selectedGroupIndex;
        holder.itemView.setSelected(selected);
        holder.itemView.setBackground(GlassSurface.listRow(mContext, selected));
        tvGroupName.setTextColor(ThemeUtil.resolveColor(mContext, 
                selected ? R.color.ui_accent : R.color.ui_text_primary));
    }

    public void setSelectedGroupIndex(int selectedGroupIndex) {
        if (selectedGroupIndex == this.selectedGroupIndex) return;
        int preSelectedGroupIndex = this.selectedGroupIndex;
        this.selectedGroupIndex = selectedGroupIndex;
        notifyGroupChanged(preSelectedGroupIndex);
        notifyGroupChanged(this.selectedGroupIndex);
    }

    public int getSelectedGroupIndex() {
        return selectedGroupIndex;
    }

    public void setFocusedGroupIndex(int focusedGroupIndex) {
        this.focusedGroupIndex = focusedGroupIndex;
        if (this.focusedGroupIndex != -1)
            notifyGroupChanged(this.focusedGroupIndex);
        else if (this.selectedGroupIndex != -1)
            notifyGroupChanged(this.selectedGroupIndex);
    }

    public void clearGroupState() {
        selectedGroupIndex = -1;
        focusedGroupIndex = -1;
    }

    private void notifyGroupChanged(int position) {
        if (position >= 0 && position < getItemCount()) {
            notifyItemChanged(position);
        }
    }
}
