package com.github.tvbox.osc.ui.widget;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import com.github.tvbox.osc.util.MotionCompat;

/**
 * S1c 通用 Chip：胶囊玻璃芯片，选中态用主题色浅底 + 主题色描边，
 * 未选中态用玻璃底；{@link #setSelected(boolean)} 时自动切换背景。
 *
 * <p>继承 AppCompatTextView，布局里原来当 TextView 用的地方可以直接替换。</p>
 */
public class GlassChip extends AppCompatTextView {

    public GlassChip(@NonNull Context context) {
        super(context);
        init();
    }

    public GlassChip(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public GlassChip(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        refreshBackground();
        MotionCompat.attachPressScale(this);
    }

    @Override
    public void setSelected(boolean selected) {
        super.setSelected(selected);
        refreshBackground();
    }

    private void refreshBackground() {
        setBackground(GlassSurface.chip(getContext(), isSelected()));
    }
}
