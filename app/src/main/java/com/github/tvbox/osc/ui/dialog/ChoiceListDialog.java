package com.github.tvbox.osc.ui.dialog;

import android.content.Context;
import android.util.TypedValue;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.ui.adapter.ChoiceAdapter;
import com.github.tvbox.osc.util.FastClickCheckUtil;

import java.util.List;

/**
 * 单选列表对话框。
 *
 * <p>选站点、选分类都是「从一堆名字里挑一个」，所以抽成一个通用控件，
 * 而不是每处各写一个 AlertDialog —— 后者在这套自定义主题下样式会跑偏。
 * 卡片采用与确认框一致的玻璃质感，列表高度按条目数自适应，选项少时不会留大片空白。</p>
 */
public class ChoiceListDialog extends BaseDialog {
    /** 单行玻璃行的近似高度（vp_108 = 44dp），列表最多显示 6 行，再多就滚动 */
    private static final int ROW_PX = 44;
    private static final int MAX_VISIBLE_ROWS = 6;

    public interface OnPick {
        void onPick(int position, String value);
    }

    public ChoiceListDialog(@NonNull Context context, String title, List<String> items,
                            int selected, final OnPick listener) {
        super(context);
        setContentView(R.layout.dialog_choice_list);
        // P5b1：scrim 留在根层保持全屏，内层 dialogContent 承接 insets
        applyDialogInsetsToView(findViewById(R.id.dialogContent), false);
        setCanceledOnTouchOutside(true);
        // 窗口铺满全屏，蒙层才能盖住整个页面（floating 窗口默认按内容收缩）
        Window window = getWindow();
        if (window != null) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            window.setAttributes(lp);
        }

        ((TextView) findViewById(R.id.title)).setText(title);

        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(context));
        ChoiceAdapter adapter = new ChoiceAdapter();
        list.setAdapter(adapter);
        adapter.setItems(items, selected);
        // 按条目数收紧列表高度：少选项时卡片不拖长，多选项封顶保留滚动
        int count = items == null ? 0 : items.size();
        int rowPx = dpToPx(context, ROW_PX);
        int maxPx = dpToPx(context, ROW_PX * MAX_VISIBLE_ROWS);
        // 列表在 LinearLayout 里，其 params 是 LinearLayout.LayoutParams；用通用基类避免强转错类型
        ViewGroup.LayoutParams listLp = list.getLayoutParams();
        listLp.height = Math.min(Math.max(count, 1) * rowPx, maxPx);
        list.setLayoutParams(listLp);
        adapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter baseAdapter, View view, int position) {
                FastClickCheckUtil.check(view);
                if (listener != null) {
                    listener.onPick(position, (String) baseAdapter.getItem(position));
                }
                dismiss();
            }
        });

        findViewById(R.id.btnCancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                dismiss();
            }
        });
        // 蒙层点击 = 关闭（根布局铺满窗口，系统的「点外关闭」不再触发）
        findViewById(R.id.scrim).setOnClickListener(v -> dismiss());
    }

    private static int dpToPx(Context context, float dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
                context.getResources().getDisplayMetrics()));
    }
}
