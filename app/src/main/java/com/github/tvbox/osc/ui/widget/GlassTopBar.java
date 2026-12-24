package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.util.MotionCompat;

/**
 * S1c 通用玻璃顶栏：圆形玻璃返回钮 + 标题 + 可选右侧文字操作。
 *
 * <p>布局里直接写 {@code app:tbTitle / tbActionText / tbActionId}；内部子 View 沿用
 * {@code ivBack / tvTitle} 以及 tbActionId 指定的 id，所以接入页面的
 * {@code findViewById(...)} 与点击逻辑完全不用改。</p>
 */
public class GlassTopBar extends LinearLayout {

    private ImageView backView;
    private TextView titleView;
    private TextView actionView;

    public GlassTopBar(Context context) {
        this(context, null);
    }

    public GlassTopBar(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GlassTopBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context, attrs);
    }

    private void init(Context context, AttributeSet attrs) {
        setOrientation(HORIZONTAL);
        setGravity(android.view.Gravity.CENTER_VERTICAL);
        LayoutInflater.from(context).inflate(R.layout.view_glass_topbar, this, true);

        backView = findViewById(R.id.ivBack);
        titleView = findViewById(R.id.tvTitle);
        actionView = findViewById(R.id.tvTopBarAction);

        if (backView != null) {
            backView.setBackground(GlassSurface.circle(context));
            MotionCompat.attachPressScale(backView);
        }
        if (actionView != null) {
            MotionCompat.attachPressScale(actionView);
        }

        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.GlassTopBar);
            try {
                CharSequence title = a.getText(R.styleable.GlassTopBar_tbTitle);
                if (title != null && titleView != null) titleView.setText(title);

                CharSequence action = a.getText(R.styleable.GlassTopBar_tbActionText);
                if (actionView != null) {
                    if (action != null && action.length() > 0) {
                        actionView.setText(action);
                    } else {
                        actionView.setVisibility(GONE);
                    }
                }

                int actionId = a.getResourceId(R.styleable.GlassTopBar_tbActionId, 0);
                if (actionId != 0 && actionView != null) {
                    actionView.setId(actionId);
                }

                boolean showBack = a.getBoolean(R.styleable.GlassTopBar_tbShowBack, true);
                if (backView != null) {
                    backView.setVisibility(showBack ? VISIBLE : GONE);
                }
            } finally {
                a.recycle();
            }
        }
    }

    public void setTitle(CharSequence title) {
        if (titleView != null) titleView.setText(title);
    }

    public void setActionText(CharSequence text) {
        if (actionView == null) return;
        if (text == null || text.length() == 0) {
            actionView.setVisibility(GONE);
        } else {
            actionView.setVisibility(VISIBLE);
            actionView.setText(text);
        }
    }

    public void setOnBackClickListener(OnClickListener listener) {
        if (backView != null) backView.setOnClickListener(listener);
    }

    public void setOnActionClickListener(OnClickListener listener) {
        if (actionView != null) actionView.setOnClickListener(listener);
    }

    /** 返回钮视图（需要单独设置可见性等场景） */
    public View getBackView() {
        return backView;
    }

    /** 标题视图 */
    public TextView getTitleView() {
        return titleView;
    }

    /** 右侧操作视图 */
    public TextView getActionView() {
        return actionView;
    }
}
