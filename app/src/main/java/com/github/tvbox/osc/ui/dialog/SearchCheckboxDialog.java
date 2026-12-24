package com.github.tvbox.osc.ui.dialog;

import android.app.Activity;
import android.content.Context;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.bean.SourceBean;
import com.github.tvbox.osc.ui.adapter.CheckboxSearchAdapter;
import com.github.tvbox.osc.ui.widget.GlassSurface;
import com.github.tvbox.osc.util.FastClickCheckUtil;
import com.github.tvbox.osc.util.MotionCompat;

import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;

public class SearchCheckboxDialog extends BaseDialog {

    private RecyclerView mGridView;
    private CheckboxSearchAdapter checkboxSearchAdapter;
    public List<SourceBean> mSourceList;
    TextView checkAll;
    TextView clearAll;
    TextView tvDone;
    TextView tvSelectedCount;

    public HashMap<String, String> mCheckSourcees;

    public SearchCheckboxDialog(@NonNull @NotNull Context context, List<SourceBean> sourceList, HashMap<String, String> checkedSources) {
        super(context);
        if (context instanceof Activity) {
            setOwnerActivity((Activity) context);
        }
        setCanceledOnTouchOutside(true);
        setCancelable(true);
        mSourceList = sourceList;
        mCheckSourcees = checkedSources;
        setContentView(R.layout.dialog_checkbox_search);
        applyDialogInsetsToView(findViewById(R.id.dialogContent), false);
        initView(context);
    }

    @Override
    public void dismiss() {
        if (checkboxSearchAdapter != null) {
            checkboxSearchAdapter.setMCheckedSources();
        }
        super.dismiss();
    }

    protected void initView(final Context context) {
        mGridView = findViewById(R.id.mGridView);
        checkAll = findViewById(R.id.checkAll);
        clearAll = findViewById(R.id.clearAll);
        tvDone = findViewById(R.id.tvDone);
        tvSelectedCount = findViewById(R.id.tvSelectedCount);

        checkboxSearchAdapter = new CheckboxSearchAdapter(new DiffUtil.ItemCallback<SourceBean>() {
            @Override
            public boolean areItemsTheSame(@NonNull SourceBean oldItem, @NonNull SourceBean newItem) {
                return oldItem.getKey().equals(newItem.getKey());
            }

            @Override
            public boolean areContentsTheSame(@NonNull SourceBean oldItem, @NonNull SourceBean newItem) {
                return oldItem.getName().equals(newItem.getName());
            }
        });
        checkboxSearchAdapter.setOnCheckedCountListener(new CheckboxSearchAdapter.OnCheckedCountListener() {
            @Override
            public void onCheckedCountChanged(int checkedCount, int totalCount) {
                updateSelectedCount(checkedCount, totalCount);
            }
        });
        mGridView.setHasFixedSize(true);
        mGridView.setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.VERTICAL, false));
        mGridView.setAdapter(checkboxSearchAdapter);

        // 弹窗内按钮统一玻璃胶囊样式 + 按压动效
        checkAll.setBackground(GlassSurface.chip(context, false));
        clearAll.setBackground(GlassSurface.chip(context, false));
        tvDone.setBackground(GlassSurface.chip(context, true));
        MotionCompat.attachPressScale(checkAll);
        MotionCompat.attachPressScale(clearAll);
        MotionCompat.attachPressScale(tvDone);

        checkboxSearchAdapter.setData(mSourceList, mCheckSourcees);
        resizePanel();

        checkAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                FastClickCheckUtil.check(view);
                mCheckSourcees = new HashMap<>();
                for (SourceBean sourceBean : mSourceList) {
                    mCheckSourcees.put(sourceBean.getKey(), "1");
                }
                checkboxSearchAdapter.setData(mSourceList, mCheckSourcees);
            }
        });
        clearAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                FastClickCheckUtil.check(view);
                mCheckSourcees = new HashMap<>();
                checkboxSearchAdapter.setData(mSourceList, mCheckSourcees);
            }
        });
        if (tvDone != null) {
            tvDone.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    FastClickCheckUtil.check(view);
                    dismiss();
                }
            });
        }
    }

    private void updateSelectedCount(int checkedCount, int totalCount) {
        if (tvSelectedCount != null) {
            tvSelectedCount.setText(getContext().getString(R.string.search_source_selected_count, checkedCount, totalCount));
        }
    }

    /**
     * 手机竖屏：面板宽度铺满（左右留白），高度按单列行数自适应，最多占屏幕 72%。
     */
    private void resizePanel() {
        View root = findViewById(R.id.root);
        if (root == null) return;
        DisplayMetrics dm = getContext().getResources().getDisplayMetrics();
        int rowHeight = Math.round(56 * dm.density);      // 列表行 minHeight 48dp + 底部间距 8dp
        int headerHeight = Math.round(120 * dm.density);  // 标题行 + 全选行 + 上下留白与间距
        int rows = Math.max(1, mSourceList == null ? 1 : mSourceList.size());
        int contentHeight = rows * rowHeight + Math.round(8 * dm.density);
        int maxHeight = Math.round(dm.heightPixels * 0.72f);
        int panelHeight = Math.min(headerHeight + contentHeight, maxHeight);

        ViewGroup.LayoutParams lp = root.getLayoutParams();
        lp.height = panelHeight;
        root.setLayoutParams(lp);
    }

    public void setMSourceList(List<SourceBean> SourceBeanList) {
        mSourceList = SourceBeanList;
        checkboxSearchAdapter.setData(mSourceList, mCheckSourcees);
        resizePanel();
    }
}
