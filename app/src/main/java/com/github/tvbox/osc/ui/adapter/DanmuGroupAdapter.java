package com.github.tvbox.osc.ui.adapter;

import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.bean.DanmuGroup;

import java.util.ArrayList;

/** 搜索弹幕结果第一层：接口返回的每一部剧（原始标题 + 类型/集数） */
public class DanmuGroupAdapter extends BaseQuickAdapter<DanmuGroup, BaseViewHolder> {

    /** 当前已挂载弹幕的名称，用于在对应行显示对勾 */
    private String loadedName = "";

    public DanmuGroupAdapter() {
        super(R.layout.item_danmu_group, new ArrayList<DanmuGroup>());
    }

    public void setLoadedName(String name) {
        this.loadedName = name == null ? "" : name;
    }

    @Override
    protected void convert(BaseViewHolder helper, DanmuGroup item) {
        // 标题原样显示接口返回的 animeTitle，不做任何裁剪/改写
        helper.setText(R.id.groupName, item.getShowName());
        StringBuilder meta = new StringBuilder();
        String type = item.getType();
        if (!TextUtils.isEmpty(type)) meta.append(type).append("  ");
        meta.append(item.size()).append(" 集");
        helper.setText(R.id.groupMeta, meta.toString());

        View divider = helper.getView(R.id.groupDivider);
        if (divider != null) {
            divider.setVisibility(helper.getLayoutPosition() == getData().size() - 1 ? View.GONE : View.VISIBLE);
        }

        View check = helper.getView(R.id.groupCheck);
        if (check != null) {
            check.setVisibility(item.containsName(loadedName) ? View.VISIBLE : View.GONE);
        }

        helper.addOnClickListener(R.id.groupItem);
        View itemView = helper.getView(R.id.groupItem);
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
