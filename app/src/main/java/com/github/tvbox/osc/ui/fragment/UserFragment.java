package com.github.tvbox.osc.ui.fragment;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import android.app.ActivityOptions;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.base.BaseLazyFragment;
import com.github.tvbox.osc.bean.Movie;
import com.github.tvbox.osc.bean.VodInfo;
import com.github.tvbox.osc.cache.RoomDataManger;
import com.github.tvbox.osc.ui.activity.ApiSettingActivity;
import com.github.tvbox.osc.ui.activity.vod.CollectActivity;
import com.github.tvbox.osc.ui.activity.vod.DetailActivity;
import com.github.tvbox.osc.ui.activity.vod.DownloadActivity;
import com.github.tvbox.osc.ui.activity.vod.HistoryActivity;
import com.github.tvbox.osc.ui.activity.HomeActivity;
import com.github.tvbox.osc.ui.activity.MineSettingActivity;
import com.github.tvbox.osc.ui.adapter.ContinueSquareAdapter;
import com.github.tvbox.osc.ui.widget.GlassGroupView;
import com.github.tvbox.osc.ui.widget.GlassSurface;
import com.github.tvbox.osc.util.FastClickCheckUtil;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.LunarCalendarUtils;
import com.github.tvbox.osc.util.MotionCompat;
import com.github.tvbox.osc.util.ThemeUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 「我的」页面：条状菜单。
 * 「播放历史」这一行下面直接挂一排「继续观看」小方块（横向滑动），相当于它的子模块。
 */
public class UserFragment extends BaseLazyFragment {

    private static final int ACTION_SOURCE = 0;   // 数据源地址
    private static final int ACTION_SECTION = 1;  // 打开 MineSettingActivity 的某个分组
    private static final int ACTION_HISTORY = 2;  // 播放历史
    private static final int ACTION_COLLECT = 3;  // 收藏
    private static final int ACTION_DOWNLOAD = 5; // 离线缓存

    private static final class MenuEntry {
        final String title;
        final int icon;
        final int action;
        final String section;

        MenuEntry(String title, int icon, int action, String section) {
            this.title = title;
            this.icon = icon;
            this.action = action;
            this.section = section;
        }
    }

    private static final MenuEntry E_SOURCE = new MenuEntry("数据源", R.drawable.ic_mine_source, ACTION_SOURCE, null);
    private static final MenuEntry E_THEME = new MenuEntry("外观主题", R.drawable.ic_mine_theme, ACTION_SECTION, MineSettingActivity.SECTION_APPEARANCE);
    private static final MenuEntry E_HISTORY = new MenuEntry("播放历史", R.drawable.ic_mine_history, ACTION_HISTORY, null);
    private static final MenuEntry E_COLLECT = new MenuEntry("收藏", R.drawable.icon_collect, ACTION_COLLECT, null);
    private static final MenuEntry E_DOWNLOAD = new MenuEntry("离线缓存", R.drawable.ic_mine_download, ACTION_DOWNLOAD, null);
    private static final MenuEntry E_PLAY = new MenuEntry("播放设定", R.drawable.ic_mine_play, ACTION_SECTION, MineSettingActivity.SECTION_PLAY);
    private static final MenuEntry E_UI = new MenuEntry("界面偏好", R.drawable.ic_mine_ui, ACTION_SECTION, MineSettingActivity.SECTION_UI);
    private static final MenuEntry E_GESTURE = new MenuEntry("播放手势", R.drawable.ic_mine_gesture, ACTION_SECTION, MineSettingActivity.SECTION_GESTURE);
    private static final MenuEntry E_DANMU = new MenuEntry("弹幕设定", R.drawable.ic_mine_danmu, ACTION_SECTION, MineSettingActivity.SECTION_DANMU);
    private static final MenuEntry E_BACKUP = new MenuEntry("备份与同步", R.drawable.ic_mine_backup, ACTION_SECTION, MineSettingActivity.SECTION_BACKUP);
    private static final MenuEntry E_ABOUT = new MenuEntry("关于", R.drawable.ic_mine_about, ACTION_SECTION, MineSettingActivity.SECTION_ABOUT);

    /**
     * 分组（每组一张卡片，组间留白）。分组标题为 null 表示该组不显示组头。
     * 采用 Apple Settings 的「分组卡片 + 组头」结构，信息层级更清晰。
     */
    private static final MenuEntry[][] MENU_GROUPS = {
            {E_SOURCE, E_THEME},
            {E_HISTORY, E_COLLECT, E_DOWNLOAD},
            {E_PLAY, E_UI, E_GESTURE, E_DANMU, E_BACKUP},
            {E_ABOUT}
    };
    // 各组之间统一用同样的卡片间距，不再额外插组头把间距撑大
    private static final String[] GROUP_TITLES = {null, null, null, null};

    private static final int CONTINUE_LIMIT = 12;

    private NestedScrollView userScroll;
    private RecyclerView continueStrip;
    private ContinueSquareAdapter continueAdapter;

    public static UserFragment newInstance() {
        return new UserFragment();
    }

    /**
     * 首页「推荐」页仍在用这个入口传推荐列表，但 Fragment 内部目前不消费该参数，
     * 保留签名以免调用方改动（{@link com.github.tvbox.osc.ui.activity.HomeActivity}）。
     */
    public static UserFragment newInstance(List<Movie.Video> recVod) {
        return new UserFragment();
    }

    @Override
    protected int getLayoutResID() {
        return R.layout.fragment_user;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
    }

    @Override
    protected void onFragmentResume() {
        super.onFragmentResume();
        refreshLunarHeader();
        loadContinueList();
    }

    @Override
    protected void init() {
        userScroll = findViewById(R.id.userScroll);
        setupHeader();
        buildMenu();
        loadContinueList();
        // 分组卡片首次进场：轻微上浮 + 淡入（MotionCompat 里会尊重「移除动画」）
        LinearLayout root = findViewById(R.id.menuCard);
        if (root != null && !sceneAnimated) {
            sceneAnimated = true;
            MotionCompat.staggerEnter(root);
        }
    }

    private boolean sceneAnimated;

    /* ======================== 顶栏：农历 + 主题快切 ======================== */

    /** 左上角农历（与音乐模块同一套 todayText），右上角太阳/月亮一键切日夜 */
    private void setupHeader() {
        ImageView toggle = findViewById(R.id.ivThemeToggle);
        if (toggle == null) return;
        // S1b 精修：圆形按钮也换成「主题色薄雾」玻璃，跟卡片/氛围光斑同一材质，不再是一枚突兀的白圆
        toggle.setBackground(GlassSurface.circle(mContext));
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                boolean night = ThemeUtil.isNight(mContext);
                // 系统模式也按当前实际明暗取反，保证点一下一定换到另一边。
                // setMode 会重建 Activity，先记下「我的」页，重建后由 HomeActivity 恢复。
                HomeActivity.pendingTabAfterThemeSwitch = 3;
                ThemeUtil.setMode(night ? HawkConfig.UI_MODE_DAY : HawkConfig.UI_MODE_NIGHT);
                applyThemeIcon(toggle);
            }
        });
        refreshLunarHeader();
    }

    /** 回到本页 / 主题变更后刷新农历文本与太阳月亮图标 */
    private void refreshLunarHeader() {
        TextView lunar = findViewById(R.id.tvLunarDate);
        if (lunar != null) lunar.setText(LunarCalendarUtils.todayText());
        ImageView toggle = findViewById(R.id.ivThemeToggle);
        if (toggle != null) applyThemeIcon(toggle);
    }

    private void applyThemeIcon(ImageView toggle) {
        boolean night = ThemeUtil.isNight(mContext);
        toggle.setImageResource(night ? R.drawable.ic_theme_day : R.drawable.ic_theme_night);
        toggle.setContentDescription(mContext.getString(night
                ? R.string.theme_to_day : R.string.theme_to_night));
    }

    /* ======================== 条状菜单 ======================== */

    private void buildMenu() {
        LinearLayout container = findViewById(R.id.menuCard);
        if (container == null) return;
        container.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(mContext);
        for (int g = 0; g < MENU_GROUPS.length; g++) {
            boolean hasHeader = GROUP_TITLES[g] != null;
            if (hasHeader) {
                container.addView(inflater.inflate(R.layout.item_group_header, container, false));
            }
            // 玻璃分组容器：半透明填充 + 高光描边 + 26dp 大圆角
            GlassGroupView card = new GlassGroupView(mContext);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (g > 0) {
                clp.topMargin = dp(6); // 三组之间统一间距（与「备份与同步 → 关于」一致）
            }
            card.setLayoutParams(clp);

            MenuEntry[] group = MENU_GROUPS[g];
            for (int i = 0; i < group.length; i++) {
                if (i > 0) card.addView(makeDivider());
                final MenuEntry entry = group[i];
                View row = inflater.inflate(R.layout.item_user_menu, card, false);
                ImageView menuIcon = row.findViewById(R.id.ivMenuIcon);
                menuIcon.setImageResource(entry.icon);
                // 图标是白色矢量图，模式化着色，与各主题统一
                menuIcon.setColorFilter(getResources().getColor(R.color.ui_icon));
                ((TextView) row.findViewById(R.id.tvMenuName)).setText(entry.title);
                TextView value = row.findViewById(R.id.tvMenuValue);
                // 「数据源」不再在表面显示网址，统一隐藏右侧值
                value.setVisibility(View.GONE);
                // 按压反馈：整行轻缩放 0.98 回弹（不挂 card 的圆角裁剪也没关系，
                // 26dp 圆角 + 行缩放 2% 视觉上几乎察觉不到溢出）
                MotionCompat.attachPressScale(row);
                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        FastClickCheckUtil.check(v);
                        openMenu(entry);
                    }
                });
                card.addView(row);
                // 「播放历史」下面挂「继续观看」小方块
                if (entry.action == ACTION_HISTORY) {
                    card.addView(makeContinueStrip());
                }
            }
            container.addView(card);
        }
    }

    /** 继续观看：横向滑动的小方块列表 */
    private View makeContinueStrip() {
        LinearLayout wrap = new LinearLayout(mContext);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wrap.setLayoutParams(wlp);
        wrap.setPadding(0, 0, 0, dp(4));

        continueStrip = new RecyclerView(mContext);
        continueStrip.setLayoutManager(new LinearLayoutManager(mContext, LinearLayoutManager.HORIZONTAL, false));
        continueStrip.setOverScrollMode(View.OVER_SCROLL_NEVER);
        continueStrip.setClipToPadding(false);
        continueStrip.setPadding(dp(14), 0, dp(14), 0);
        continueAdapter = new ContinueSquareAdapter();
        continueStrip.setAdapter(continueAdapter);
        continueAdapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                FastClickCheckUtil.check(view);
                if (position < 0 || position >= continueAdapter.getData().size()) return;
                VodInfo vodInfo = continueAdapter.getData().get(position);
                if (vodInfo == null) return;
                Bundle bundle = new Bundle();
                bundle.putString("id", vodInfo.id);
                bundle.putString("sourceKey", vodInfo.sourceKey);
                bundle.putString("title", vodInfo.name);
                bundle.putString("picture", vodInfo.pic);
                jumpActivity(DetailActivity.class, bundle);
            }
        });
        wrap.addView(continueStrip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.setVisibility(View.GONE);
        continueWrap = wrap;
        return wrap;
    }

    private View continueWrap;

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private View makeDivider() {
        View divider = new View(mContext);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
        // 左侧缩进与标题文字对齐（padding 14 + icon 24 + gap 10），右侧留白：Apple 分组列表的分隔线细节
        lp.leftMargin = dp(48);
        lp.rightMargin = dp(14);
        // 用语义色，日间为浅黑细线、夜间为浅白细线（原来写死 0x14FFFFFF，日间白卡上完全看不见）
        divider.setBackgroundColor(getResources().getColor(R.color.ui_divider));
        divider.setLayoutParams(lp);
        return divider;
    }

    private void openMenu(MenuEntry entry) {
        switch (entry.action) {
            case ACTION_SOURCE:
                jumpSharedAxis(ApiSettingActivity.class);
                break;
            case ACTION_HISTORY:
                jumpSharedAxis(HistoryActivity.class);
                break;
            case ACTION_COLLECT:
                jumpSharedAxis(CollectActivity.class);
                break;
            case ACTION_DOWNLOAD:
                jumpSharedAxis(DownloadActivity.class);
                break;
            case ACTION_SECTION:
            default:
                Bundle bundle = new Bundle();
                bundle.putString(MineSettingActivity.EXTRA_SECTION, entry.section);
                jumpSharedAxis(MineSettingActivity.class, bundle);
                break;
        }
    }

    /**
     * 共享轴（X 轴）转场：设置页覆盖层从右滑入、下层错开一点；返回时反向。
     * 系统「移除动画」开启时换成纯淡入淡出（那套时长缩放为 0 时也会自动变瞬切）。
     */
    private void jumpSharedAxis(Class<? extends android.app.Activity> clazz, Bundle args) {
        Intent intent = new Intent(mContext, clazz);
        if (args != null) intent.putExtras(args);
        boolean reduced = MotionCompat.reducedMotion(mContext);
        ActivityOptions options = ActivityOptions.makeCustomAnimation(mContext,
                reduced ? R.anim.anim_fade_in : R.anim.anim_shared_axis_in,
                reduced ? R.anim.anim_fade_out : R.anim.anim_shared_axis_out);
        startActivity(intent, options.toBundle());
    }

    private void jumpSharedAxis(Class<? extends android.app.Activity> clazz) {
        jumpSharedAxis(clazz, null);
    }

    /* ======================== 继续观看 ======================== */

    private void loadContinueList() {
        if (continueAdapter == null || continueWrap == null) return;
        List<VodInfo> records = RoomDataManger.getAllVodRecord(CONTINUE_LIMIT);
        if (records == null || records.isEmpty()) {
            continueWrap.setVisibility(View.GONE);
            continueAdapter.setNewData(new ArrayList<VodInfo>());
            return;
        }
        continueWrap.setVisibility(View.VISIBLE);
        continueAdapter.setNewData(records);
    }

    /* ======================== 返回键回顶 ======================== */

    /**
     * 供 HomeActivity 的返回键逻辑调用：列表已上滑时回到顶部并消费事件。
     */
    public boolean scrollToTop() {
        if (userScroll == null) return false;
        if (userScroll.getScrollY() > 0) {
            userScroll.scrollTo(0, 0);
            return true;
        }
        return false;
    }
}
