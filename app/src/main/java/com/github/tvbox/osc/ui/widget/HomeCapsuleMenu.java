package com.github.tvbox.osc.ui.widget;


import com.github.tvbox.osc.util.ThemeUtil;
import android.content.Context;
import android.content.res.Resources;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.github.tvbox.osc.R;

import java.util.ArrayList;
import java.util.List;

/**
 * 首页的「快捷胶囊串」+ 右下角搜索玻璃钮。
 *
 * <p>长按右下角的搜索钮时，从它上方自下而上错峰弹出玻璃胶囊；短按搜索钮仍然进搜索页。
 * 胶囊分两级：</p>
 * <ol>
 *     <li>一级：发现 / 首页标签 / 片源；</li>
 *     <li>二级：点「片源」后展开数据源胶囊列表，选中即切换站点；另有「返回上一级」。</li>
 * </ol>
 *
 * <p>频道（分类）不在这里——它们按原设计常驻首页最上方的 {@code mTabLayout}。</p>
 *
 * <p>为什么做成首页布局里的一层覆盖（而不是 Dialog / BottomSheet）：
 * 胶囊要「从搜索钮上方长出来」，坐标系必须和首页完全一致；整屏弹窗会多一层
 * window 偏移和返回键处理，反而更容易和首页的返回逻辑打架。</p>
 */
public class HomeCapsuleMenu {

    public interface Listener {
        /** 搜索钮在菜单收起状态被点击：进搜索页 */
        void onSearchClick();

        /** 搜索钮被长按：由 Activity 刷新片源数据后展开胶囊串 */
        void onMenuLongPress();

        /** 点「发现」胶囊 */
        void onDiscoverClick();

        /** 点「首页标签」胶囊 */
        void onHomeTabsClick();

        /** 一级菜单里点「片源」：展开二级数据源胶囊 */
        void onSourceClick();

        /** 二级菜单里选中了第 index 个数据源 */
        void onSourceSelected(int index);
    }

    private static final int STAGGER_MS = 18;
    private static final int OPEN_DURATION = 210;
    private static final int CLOSE_DURATION = 120;
    /** 弹出时胶囊的起始下沉距离（dp） */
    private static final int RISE_DP = 26;

    private final Context context;
    private final Resources res;
    /** 覆盖在首页之上的那一层：搜索钮与胶囊串的坐标系 */
    private final View overlay;
    private final View scrim;
    private final ScrollView scroll;
    private final LinearLayout stack;
    private final View fab;
    private final ImageView fabSearch;
    private final ImageView fabClose;
    private final Listener listener;

    /** 可切换的数据源名称（二级胶囊），以及当前选中的下标 */
    private final List<String> sourceNames = new ArrayList<>();
    private int selectedSource = 0;
    private boolean sourceLevel = false;

    /** 每次 rebuild 重建，与 delays 一一对应（按「从下往上」的出场顺序） */
    private final List<View> capsuleViews = new ArrayList<>();
    private final List<Integer> delays = new ArrayList<>();
    /** 二级列表里当前片源那一枚，展开时滚动到它 */
    private View selectedSourceView;

    private boolean showing = false;
    private boolean fabVisible = true;
    /** 长按是否展开胶囊：短剧页只借搜索钮，不借胶囊串 */
    private boolean menuEnabled = true;

    /** 最近一次对齐后的搜索钮几何（overlay 坐标系），胶囊串按它贴边 */
    private int fabLeft;
    private int fabTop;
    private int fabSize;

    public HomeCapsuleMenu(Context context, View overlay, View scrim, ScrollView scroll,
                           LinearLayout stack, View fab, ImageView fabSearch, ImageView fabClose,
                           Listener listener) {
        this.context = context;
        this.res = context.getResources();
        this.overlay = overlay;
        this.scrim = scrim;
        this.scroll = scroll;
        this.stack = stack;
        this.fab = fab;
        this.fabSearch = fabSearch;
        this.fabClose = fabClose;
        this.listener = listener;
        this.fabSize = res.getDimensionPixelSize(R.dimen.vs_140);

        scrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (showing) {
                    dismiss();
                } else if (HomeCapsuleMenu.this.listener != null) {
                    HomeCapsuleMenu.this.listener.onSearchClick();
                }
            }
        });
        // 长按搜索钮才展开胶囊；返回 true 吃掉事件，松手时不会再触发短按进搜索页
        fab.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (showing || !fabVisible || !menuEnabled || listener == null) return true;
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                listener.onMenuLongPress();
                return true;
            }
        });
    }

    public boolean isShowing() {
        return showing;
    }

    /** 搜索钮在非首页时仍然可用，但长按不再展开首页的胶囊串 */
    public void setMenuEnabled(boolean enabled) {
        menuEnabled = enabled;
    }

    /** 数据源变化时刷新二级胶囊内容；每次打开菜单前也会调一次 */
    public void setSources(List<String> names, int selectedIndex) {
        sourceNames.clear();
        if (names != null) sourceNames.addAll(names);
        selectedSource = clamp(selectedIndex, 0, Math.max(0, sourceNames.size() - 1));
        if (showing && sourceLevel) {
            rebuild();
            focusSelectedSource();
            animateCapsulesIn();
        }
    }

    /** 一级菜单点「片源」后由外部调用，切换到二级数据源胶囊 */
    public void enterSourceLevel() {
        if (!showing) return;
        sourceLevel = true;
        rebuild();
        focusSelectedSource();
        animateCapsulesIn();
    }

    /**
     * 二级列表展开后定位到当前片源：先回到顶部，等布局完成再把选中项滚到可视区中部。
     * 站点多时胶囊串会超过限高，不能只固定从第一项开始显示。
     */
    private void focusSelectedSource() {
        scroll.scrollTo(0, 0);
        if (selectedSourceView == null) return;
        scroll.post(new Runnable() {
            @Override
            public void run() {
                if (!showing || !sourceLevel || selectedSourceView == null) return;
                int centerOffset = (scroll.getHeight() - selectedSourceView.getHeight()) / 2;
                int target = selectedSourceView.getTop() - Math.max(0, centerOffset);
                scroll.scrollTo(0, Math.max(0, target));
            }
        });
    }

    /* ============================ 构建 ============================ */

    private void rebuild() {
        stack.removeAllViews();
        capsuleViews.clear();
        delays.clear();
        selectedSourceView = null;

        if (sourceLevel) {
            int count = sourceNames.size();
            addCaption(R.string.home_source_caption, count);
            addAction(R.string.home_source_back, R.drawable.ic_player_prev, count + 1, new Runnable() {
                @Override
                public void run() {
                    sourceLevel = false;
                    rebuild();
                    animateCapsulesIn();
                }
            });
            // delay 从 0 开始：最下面的（第 0 个源）先出场
            for (int i = count - 1; i >= 0; i--) {
                addSource(i);
            }
            return;
        }

        int count = sourceNames.size();
        addCaption(R.string.home_capsule_caption, count + 3);
        addAction(R.string.home_menu_discover, R.drawable.ic_discover, count + 2, new Runnable() {
            @Override
            public void run() {
                dismiss();
                if (listener != null) listener.onDiscoverClick();
            }
        });
        addAction(R.string.home_menu_tabs, R.drawable.ic_nav_category, count + 1, new Runnable() {
            @Override
            public void run() {
                dismiss();
                if (listener != null) listener.onHomeTabsClick();
            }
        });
        addAction(R.string.home_menu_source, R.drawable.ic_mine_source, count, new Runnable() {
            @Override
            public void run() {
                if (listener != null) listener.onSourceClick();
            }
        });
    }

    private void addCaption(int labelRes, int delayIndex) {
        TextView caption = new TextView(context);
        caption.setText(labelRes);
        caption.setTextColor(color(R.color.ui_text_tertiary));
        caption.setTextSize(TypedValue.COMPLEX_UNIT_PX, res.getDimension(R.dimen.ts_14));
        caption.setIncludeFontPadding(false);
        caption.setPadding(dp(6), dp(2), dp(8), dp(2));
        addToStack(caption, delayIndex);
    }

    private void addSource(final int index) {
        final String name = sourceNames.get(index);
        boolean isSelected = index == selectedSource;

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(res.getDimensionPixelSize(R.dimen.vs_100));
        row.setPadding(res.getDimensionPixelSize(R.dimen.vs_14), 0,
                res.getDimensionPixelSize(R.dimen.vs_14), 0);
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(name);

        View dot = new View(context);
        int dotSize = res.getDimensionPixelSize(R.dimen.vs_6);
        row.addView(dot, new LinearLayout.LayoutParams(dotSize, dotSize));

        TextView label = new TextView(context);
        label.setText(name);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setIncludeFontPadding(false);
        label.setMaxWidth(res.getDimensionPixelSize(R.dimen.vs_400));
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, res.getDimension(R.dimen.ts_18));
        label.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.leftMargin = res.getDimensionPixelSize(R.dimen.vs_8);
        row.addView(label, labelLp);

        row.setBackgroundResource(isSelected
                ? R.drawable.bg_glass_capsule_active : R.drawable.bg_glass_capsule);
        dot.setBackgroundResource(isSelected ? R.drawable.bg_dot_on_accent : R.drawable.bg_dot_accent);
        label.setTextColor(color(isSelected ? R.color.ui_on_accent : R.color.ui_text_primary));
        if (isSelected) selectedSourceView = row;

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
                if (listener != null) listener.onSourceSelected(index);
            }
        });
        addToStack(row, index);
    }

    private void addAction(int labelRes, int iconRes, int delayIndex, final Runnable action) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(res.getDimensionPixelSize(R.dimen.vs_100));
        row.setPadding(res.getDimensionPixelSize(R.dimen.vs_12), 0,
                res.getDimensionPixelSize(R.dimen.vs_14), 0);
        row.setBackgroundResource(R.drawable.bg_glass_capsule);
        row.setClickable(true);
        row.setFocusable(true);

        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setColorFilter(color(R.color.ui_text_secondary));
        int iconSize = res.getDimensionPixelSize(R.dimen.vs_60);
        row.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));

        TextView label = new TextView(context);
        label.setText(labelRes);
        label.setSingleLine(true);
        label.setIncludeFontPadding(false);
        label.setTextColor(color(R.color.ui_text_primary));
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, res.getDimension(R.dimen.ts_16));
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.leftMargin = res.getDimensionPixelSize(R.dimen.vs_6);
        row.addView(label, labelLp);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        addToStack(row, delayIndex);
    }

    private void addToStack(View child, int delayIndex) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = res.getDimensionPixelSize(R.dimen.vs_8);
        lp.gravity = Gravity.END;
        stack.addView(child, lp);
        capsuleViews.add(child);
        delays.add(delayIndex * STAGGER_MS);
    }

    /* ============================ 定位 ============================ */

    /**
     * 把搜索钮摆到「底部某个 Tab」正上方，并让胶囊串贴着搜索钮的右沿向上长。
     * 首页布局变化（旋转 / 字号变化 / 首次布局）后都要重新调一次。
     */
    public void alignFab(View tabAnchor, View navBar) {
        if (overlay == null || tabAnchor == null || navBar == null) return;
        int overlayW = overlay.getWidth();
        int overlayH = overlay.getHeight();
        if (overlayW <= 0 || overlayH <= 0) return;

        int[] overlayLoc = new int[2];
        overlay.getLocationInWindow(overlayLoc);
        int[] tabLoc = new int[2];
        tabAnchor.getLocationInWindow(tabLoc);
        int[] navLoc = new int[2];
        navBar.getLocationInWindow(navLoc);

        int centerX = tabLoc[0] - overlayLoc[0] + tabAnchor.getWidth() / 2;
        int navTop = navLoc[1] - overlayLoc[1];
        int size = fabSize > 0 ? fabSize : res.getDimensionPixelSize(R.dimen.vs_140);

        int edge = dp(8);
        int left = centerX - size / 2;
        left = Math.max(edge, Math.min(left, overlayW - size - edge));
        int top = navTop - size - dp(12);

        fabLeft = left;
        fabTop = top;
        // 用 LayoutParams 定位，不要用 setX/setY：setY() 改的是 translationY，
        // 而切 Tab 时的显隐动画会把 translationY 动画回 0，按钮就"跑"到屏幕上方去了。
        ViewGroup.LayoutParams rawLp = fab.getLayoutParams();
        if (rawLp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) rawLp;
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.leftMargin = left;
            lp.topMargin = top;
            fab.setLayoutParams(lp);
        }
        positionStack();
    }

    /** 胶囊串：右沿与搜索钮对齐，底边压在搜索钮上方；内容过高时限高可滚 */
    private void positionStack() {
        int overlayW = overlay.getWidth();
        int overlayH = overlay.getHeight();
        if (overlayW <= 0 || overlayH <= 0) return;
        int gap = dp(10);
        int right = fabLeft + fabSize;
        int bottom = fabTop - gap;

        ViewGroup.LayoutParams rawLp = scroll.getLayoutParams();
        if (!(rawLp instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) rawLp;
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.rightMargin = Math.max(0, overlayW - right);
        lp.bottomMargin = Math.max(0, overlayH - bottom);

        int maxHeight = Math.max(dp(140), bottom - dp(12));
        int widthSpec = View.MeasureSpec.makeMeasureSpec(overlayW, View.MeasureSpec.AT_MOST);
        int heightSpec = View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST);
        scroll.measure(widthSpec, heightSpec);
        lp.height = Math.min(scroll.getMeasuredHeight(), maxHeight);
        scroll.setLayoutParams(lp);
    }

    /* ============================ 显隐 ============================ */

    public void show() {
        if (showing) return;
        showing = true;
        sourceLevel = false;
        rebuild();
        positionStack();

        scrim.animate().cancel();
        scrim.setVisibility(View.VISIBLE);
        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(140).start();

        scroll.animate().cancel();
        scroll.setAlpha(1f);
        scroll.setVisibility(View.VISIBLE);

        animateCapsulesIn();
        applyFabState(true);
    }

    /** 胶囊逐枚上浮；一级与二级切换时复用 */
    private void animateCapsulesIn() {
        int rise = dp(RISE_DP);
        for (int i = 0; i < capsuleViews.size(); i++) {
            View v = capsuleViews.get(i);
            v.animate().cancel();
            v.setAlpha(0f);
            v.setScaleX(0.78f);
            v.setScaleY(0.78f);
            v.setTranslationY(rise);
            v.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    // 错峰总量不超过 200ms：源很多时不再一枚一枚排队，感知上仍然「一次弹出」
                    .setStartDelay(Math.min(delays.get(i), 200))
                    .setDuration(OPEN_DURATION)
                    .setInterpolator(new OvershootInterpolator(1.15f))
                    .start();
        }
    }

    public void dismiss() {
        if (!showing) return;
        showing = false;

        scrim.animate().cancel();
        scrim.animate().alpha(0f).setDuration(CLOSE_DURATION).withEndAction(new Runnable() {
            @Override
            public void run() {
                if (!showing) scrim.setVisibility(View.GONE);
            }
        }).start();

        int fall = dp(14);
        for (View v : capsuleViews) {
            v.animate().cancel();
            v.animate().alpha(0f).scaleX(0.86f).scaleY(0.86f).translationY(fall)
                    .setDuration(CLOSE_DURATION).setInterpolator(new DecelerateInterpolator()).start();
        }
        scroll.animate().cancel();
        scroll.animate().alpha(0f).setDuration(CLOSE_DURATION).withEndAction(new Runnable() {
            @Override
            public void run() {
                if (showing) return;
                scroll.setVisibility(View.GONE);
                scroll.setAlpha(1f);
                for (View v : capsuleViews) {
                    v.setAlpha(1f);
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                    v.setTranslationY(0f);
                }
            }
        }).start();
        applyFabState(false);
    }

    /** 搜索钮在菜单展开 / 收起两种状态下的图标与底色 */
    private void applyFabState(boolean open) {
        fab.setBackgroundResource(open ? R.drawable.bg_search_fab_active : R.drawable.bg_search_fab);
        fabSearch.animate().cancel();
        fabClose.animate().cancel();
        if (open) {
            fabClose.setVisibility(View.VISIBLE);
            fabClose.setAlpha(0f);
            fabClose.setScaleX(0.5f);
            fabClose.setScaleY(0.5f);
            fabClose.setRotation(-90f);
            fabClose.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(0f)
                    .setDuration(220).setInterpolator(new OvershootInterpolator(1.6f)).start();
            fabSearch.animate().alpha(0f).scaleX(0.5f).scaleY(0.5f).rotation(90f)
                    .setDuration(140).withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (showing) fabSearch.setVisibility(View.INVISIBLE);
                        }
                    }).start();
        } else {
            fabClose.animate().alpha(0f).scaleX(0.5f).scaleY(0.5f).rotation(-90f)
                    .setDuration(140).withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (!showing) fabClose.setVisibility(View.GONE);
                        }
                    }).start();
            fabSearch.setVisibility(View.VISIBLE);
            fabSearch.setAlpha(0f);
            fabSearch.setScaleX(0.5f);
            fabSearch.setScaleY(0.5f);
            fabSearch.setRotation(-90f);
            fabSearch.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(0f)
                    .setDuration(220).setInterpolator(new OvershootInterpolator(1.6f)).start();
        }
    }

    /** 搜索钮只在首页出现；切到短剧 / 我的时淡出并禁用 */
    public void setFabVisible(boolean visible) {
        if (fabVisible == visible) return;
        fabVisible = visible;
        fab.animate().cancel();
        if (visible) {
            fab.setVisibility(View.VISIBLE);
            fab.setAlpha(0f);
            fab.setScaleX(0.6f);
            fab.setScaleY(0.6f);
            fab.setTranslationY(dp(10));
            fab.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                    .setDuration(240).setInterpolator(new DecelerateInterpolator()).start();
        } else {
            fab.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).translationY(dp(10))
                    .setDuration(180).withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (!fabVisible) fab.setVisibility(View.GONE);
                        }
                    }).start();
        }
    }

    /** 首页根布局尺寸变化后重算搜索钮与胶囊串位置 */
    public void onOverlayLayoutChanged() {
        if (overlay == null) return;
        positionStack();
    }

    private int color(int resId) {
        return ThemeUtil.resolveColor(context, resId);
    }

    private int dp(float value) {
        return Math.round(value * res.getDisplayMetrics().density);
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : (value > max ? max : value);
    }
}
