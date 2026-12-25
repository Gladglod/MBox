package com.github.tvbox.osc.ui.activity;


import com.github.tvbox.osc.util.ThemeUtil;
import android.Manifest;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import com.github.tvbox.osc.util.MotionCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewpager.widget.ViewPager;

import com.google.android.material.tabs.TabLayout;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.base.BaseActivity;
import com.github.tvbox.osc.base.BaseLazyFragment;
import com.github.tvbox.osc.bean.AbsSortXml;
import com.github.tvbox.osc.bean.Movie;
import com.github.tvbox.osc.bean.MovieSort;
import com.github.tvbox.osc.bean.SourceBean;
import com.github.tvbox.osc.bean.VodInfo;
import com.github.tvbox.osc.cache.RoomDataManger;
import com.github.tvbox.osc.callback.HomeSkeletonCallback;
import com.github.tvbox.osc.event.RefreshEvent;
import com.github.tvbox.osc.server.ControlManager;
import com.github.tvbox.osc.ui.adapter.HomePageAdapter;
import com.github.tvbox.osc.ui.activity.vod.SearchActivity;
import com.github.tvbox.osc.ui.adapter.SortAdapter;
import com.github.tvbox.osc.ui.dialog.StartupSectionDialog;
import com.github.tvbox.osc.ui.dialog.TipDialog;
import com.github.tvbox.osc.ui.fragment.ShortDramaFragment;
import com.github.tvbox.osc.ui.fragment.GridFragment;
import com.github.tvbox.osc.ui.fragment.HotRecommendFragment;
import com.github.tvbox.osc.ui.fragment.UserFragment;
import com.github.tvbox.osc.ui.tv.widget.DefaultTransformer;
import com.github.tvbox.osc.ui.tv.widget.FixedSpeedScroller;
import com.github.tvbox.osc.ui.widget.FilterChipGroup;
import com.github.tvbox.osc.ui.widget.GlassIndicatorView;
import com.github.tvbox.osc.ui.widget.HomeCapsuleMenu;
import com.github.tvbox.osc.ui.widget.LiquidTabBar;
import com.github.tvbox.osc.util.AppManager;
import com.github.tvbox.osc.util.DefaultConfig;
import com.github.tvbox.osc.util.FastClickCheckUtil;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.HomeTabConfig;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.StartupSectionStore;
import com.github.tvbox.osc.util.UpdateChecker;
import com.github.tvbox.osc.viewmodel.SourceViewModel;
import com.orhanobut.hawk.Hawk;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.github.tvbox.osc.util.GlassTip;
import com.github.tvbox.osc.ui.activity.live.LivePlayActivity;
import com.github.tvbox.osc.ui.activity.music.AudioPlayerActivity;
import com.github.tvbox.osc.ui.activity.vod.DetailActivity;
import com.github.tvbox.osc.ui.activity.vod.DiscoverActivity;
public class HomeActivity extends BaseActivity {
    /** 首页顶栏（video 艺术字），高度跟随下方频道页签 */
    private View homeTopBar;
    /** 常驻首页顶部的频道页签 */
    private TabLayout mTabLayout;
    private ViewPager mViewPager;
    private View homeContent;
    private View flFragment;
    /** 当前挂到 flFragment 的子页，短剧页搜索需要读它的当前源 */
    private Fragment subFragment;
    /** 覆盖在首页之上的浮层：蒙层 + 胶囊串 + 搜索玻璃钮 */
    private View homeOverlay;
    /** 两级快捷胶囊串 + 搜索玻璃钮的控制器 */
    private HomeCapsuleMenu capsuleMenu;
    /** 胶囊第二级用到的数据源列表（与名称一一对应） */
    private final List<SourceBean> capsuleSources = new ArrayList<>();
    private ImageView ivNavHome, ivNavDrama, ivNavLive, ivNavMine;
    private TextView tvNavHome, tvNavDrama, tvNavLive, tvNavMine;
    /** 音频入口：固定宽度的方形胶囊，不参与页面切换，只负责打开播放页 */
    private View navAudio;
    private ImageView ivNavAudio;
    /** navItems 里音频入口的下标；页面 Tab 与子 View 下标从这里开始错开一位 */
    private static final int NAV_AUDIO_INDEX = 2;
    /** 底部导航里那枚会滑动的玻璃指示器 */
    private GlassIndicatorView navIndicator;
    /** 四个页面 Tab + 一个音频入口的容器，指示器按子 View 位置算坐标 */
    private ViewGroup navItems;
    private LiquidTabBar navBar;
    /** 拖拽开始时的选中项与其指示器边界，拖动过程中以它为基准做偏移 */
    private int dragBaseIndex;
    private float dragBaseLeft, dragBaseRight;
    private int currentBottomTab = 0;
    private List<Movie.Video> lastRecList;
    private SourceViewModel sourceViewModel;
    private SortAdapter sortAdapter;
    private HomePageAdapter pageAdapter;
    /** 首页实际渲染的分类页（不含最左侧「热门推荐」），顺序即页序 - 1 */
    private final List<MovieSort.SortData> pageSorts = new ArrayList<>();
    /** 页签下方的内联合选行：替代原来的分类筛选弹窗 */
    private View inlineFilterBar;
    private ScrollView inlineFilterScroll;
    private LinearLayout inlineFilterRows;
    private int inlineFilterPosition = -1;
    private AbsSortXml lastAbsXml;
    private int currentSelected = 0;
    private SourceBean previousHomeSource;
    private String loadingSourceKey;
    private boolean homeSortLoading = false;
    private final Handler mHandler = new Handler();
    private long mExitTime = 0;
    private boolean eventBusRegistered = false;

    @Override
    protected int getLayoutResID() {
        return R.layout.activity_home;
    }

    @Override
    protected boolean shouldRefreshAutoSize() {
        return true;
    }

    /** 首页用海报骨架代替通用转圈，见 HomeSkeletonCallback */
    @Override
    protected void showLoading() {
        showLoading(HomeSkeletonCallback.class);
    }

    @Override
    protected boolean isLoading() {
        return super.isLoading() || isShowingCallback(HomeSkeletonCallback.class);
    }

    boolean useCacheConfig = false;

    /**
     * 主题切换会重建 Activity；在「我的」页切日夜前记下目标 Tab，重建后恢复，
     * 否则用户会被送回首页。进程内静态字段足够，重建不改变进程。
     */
    public static int pendingTabAfterThemeSwitch = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        boolean redirectToMusic = savedInstanceState == null && StartupSectionStore.isMusic();
        super.onCreate(savedInstanceState);
        // 冷启动按配置直进音乐板块；HomeActivity 保留在栈里，从音乐退出后回到视频首页
        if (redirectToMusic && isLauncherIntent(getIntent())) {
            startActivity(new Intent(this, AudioPlayerActivity.class));
        }
        requestNotificationPermissionIfNeeded();
    }

    /**
     * targetSdk 33+ 通知需运行时授权，否则音乐/下载的前台服务通知不显示。
     * 用系统标准 API 静默申请（不依赖第三方权限库的版本兼容），拒绝也不影响主流程。
     */
    private void requestNotificationPermissionIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 10086);
        }
    }

    private static boolean isLauncherIntent(Intent intent) {
        return intent != null && Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_LAUNCHER);
    }

    @Override
    protected void init() {
        // P6：原 onBackPressed() 迁为根返回 callback，业务语义不变
        addBackCallback(self -> {
            if (capsuleMenu != null && capsuleMenu.isShowing()) {
                capsuleMenu.dismiss();
                return;
            }
            if (homeSortLoading) {
                cancelHomeSortLoading();
                return;
            }
            if (isLoading()) {
                refreshEmpty();
                return;
            }
            // 分类/我的 页面：返回键先回到首页
            if (currentBottomTab != 0) {
                selectBottomTab(0);
                return;
            }
            if (pageAdapter == null || this.currentSelected >= pageAdapter.getCount() || this.currentSelected < 0) {
                doExit();
                return;
            }

            BaseLazyFragment baseLazyFragment = pageAdapter.getFragment(this.currentSelected);
            if (baseLazyFragment instanceof GridFragment) {
                GridFragment grid = (GridFragment) baseLazyFragment;
                if (grid.restoreView()) {
                    return;
                } else if (this.currentSelected != 0) {
                    selectPage(0);
                } else {
                    doExit();
                }
            } else if (baseLazyFragment instanceof HotRecommendFragment
                    && ((HotRecommendFragment) baseLazyFragment).scrollToTop()) {
                // 热门推荐页已经上滑，先回到顶部
            } else {
                doExit();
            }
        });
        // 沉浸类：内容延伸到状态栏下，但顶部内容（页签条/艺术字）要有系统栏 top insets；
        // 底部导航本身加手势条 insets，内容区不加，保留「内容延伸到导航背后」的设计
        View homeRoot = findViewById(R.id.homeRoot);
        if (homeRoot != null) applyInsets(homeRoot, true, false, false);
        View bottomNavWrap = findViewById(R.id.bottomNavWrap);
        if (bottomNavWrap != null) applyInsets(bottomNavWrap, false, true, false);
        EventBus.getDefault().register(this);
        eventBusRegistered = true;
        ControlManager.get().startServer();
        initView();
        initViewModel();
        useCacheConfig = false;
        Intent intent = getIntent();
        if (intent != null && intent.getExtras() != null) {
            Bundle bundle = intent.getExtras();
            useCacheConfig = bundle.getBoolean("useCache", false);
        }
        initData();
        if (pendingTabAfterThemeSwitch >= 0) {
            final int tab = pendingTabAfterThemeSwitch;
            pendingTabAfterThemeSwitch = -1;
            mHandler.post(new Runnable() {
                @Override
                public void run() {
                    if (!isFinishing()) selectBottomTab(tab);
                }
            });
        }
        // 启动后静默检查一次新版本（24 小时内只查一次，发现新版才弹窗，可在「我的 → 关于」里关掉）
        UpdateChecker.autoCheckOnLaunch(this);
    }

    private void initView() {
        this.homeTopBar = findViewById(R.id.homeTopBar);
        // 长按左上角 video 艺术字：选择软件启动后进入的板块
        findViewById(R.id.tvVideoWordmark).setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            StartupSectionDialog.show(this);
            return true;
        });
        this.mTabLayout = findViewById(R.id.mTabLayout);
        this.mViewPager = findViewById(R.id.mViewPager);
        this.inlineFilterBar = findViewById(R.id.inlineFilterBar);
        this.inlineFilterScroll = findViewById(R.id.inlineFilterScroll);
        this.inlineFilterRows = findViewById(R.id.inlineFilterRows);
        this.sortAdapter = new SortAdapter();

        findViewById(R.id.inlineFilterClose).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                hideInlineFilter();
            }
        });

        // 频道页签：切分类的主动作，选中即切 ViewPager；再点一次回到页顶
        this.mTabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                applyTabState(tab, true);
                selectPage(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
                applyTabState(tab, false);
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                scrollPageToTop(tab.getPosition());
            }
        });

        initCapsuleMenu();

        // 左右滑动切换页面时，顶栏页签跟着走
        this.mViewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                currentSelected = position;
                if (mTabLayout == null) return;
                TabLayout.Tab tab = mTabLayout.getTabAt(position);
                if (tab != null && !tab.isSelected()) {
                    tab.select();
                }
            }
        });

        initBottomNav();
        // 加载/空占位必须挂在内容区：挂在顶栏上的话，加载时整条顶栏会被
        // 一个转圈替掉，而真正空着的海报区反而没有任何反馈
        setLoadSir(this.homeContent);
    }

    /** 顶栏搜索钮与右下角 FAB 共用的入口：短剧页只在自身源范围内搜索 */
    private void onSearchEntryClick() {
        if (currentBottomTab == 1 && subFragment instanceof ShortDramaFragment) {
            ShortDramaFragment drama = (ShortDramaFragment) subFragment;
            String key = drama.getCurrentSourceKey();
            if (!TextUtils.isEmpty(key)) {
                Bundle bundle = new Bundle();
                bundle.putString("limitSourceKey", key);
                bundle.putString("limitSourceName", drama.getCurrentSourceName());
                jumpActivity(SearchActivity.class, bundle);
                return;
            }
        }
        startActivity(new Intent(HomeActivity.this, SearchActivity.class));
    }

    /**
     * 两级快捷胶囊串 + 右下角搜索玻璃钮。
     *
     * <p>一级：发现 / 首页标签 / 片源；二级：数据源列表（选中即切源）。
     * 频道分类不在这里——它们常驻首页顶部的 {@code mTabLayout}。</p>
     */
    private void initCapsuleMenu() {
        this.homeOverlay = findViewById(R.id.homeOverlay);

        View scrim = findViewById(R.id.menuScrim);
        ScrollView capsuleScroll = findViewById(R.id.capsuleScroll);
        LinearLayout capsuleStack = findViewById(R.id.capsuleStack);
        View fab = findViewById(R.id.searchFab);
        ImageView fabSearch = findViewById(R.id.ivFabSearch);
        ImageView fabClose = findViewById(R.id.ivFabClose);

        this.capsuleMenu = new HomeCapsuleMenu(this, homeOverlay, scrim, capsuleScroll, capsuleStack,
                fab, fabSearch, fabClose, new HomeCapsuleMenu.Listener() {
            @Override
            public void onSearchClick() {
                onSearchEntryClick();
            }

            @Override
            public void onMenuLongPress() {
                openCapsuleMenu();
            }

            @Override
            public void onDiscoverClick() {
                jumpActivity(DiscoverActivity.class);
            }

            @Override
            public void onHomeTabsClick() {
                jumpActivity(HomeTabSettingActivity.class);
            }

            @Override
            public void onSourceClick() {
                if (capsuleMenu != null) capsuleMenu.enterSourceLevel();
            }

            @Override
            public void onSourceSelected(int index) {
                applyCapsuleSource(index);
            }
        });

        // 搜索钮 / 胶囊串的位置依赖底部导航与「我的」Tab 的实测坐标，布局变化后重新对齐
        homeOverlay.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                    alignCapsuleFab();
                }
            }
        });
    }

    /** 把搜索钮摆到「我的」Tab 正上方，胶囊串跟着贴边 */
    private void alignCapsuleFab() {
        if (capsuleMenu == null) return;
        View mine = findViewById(R.id.navMine);
        if (mine != null && navBar != null) {
            capsuleMenu.alignFab(mine, navBar);
        }
    }

    private void openCapsuleMenu() {
        if (capsuleMenu == null || currentBottomTab != 0) return;
        capsuleMenu.setSources(sourceNamesForCapsule(), currentSourceIndex());
        alignCapsuleFab();
        capsuleMenu.show();
    }

    /** 空状态里「换个数据源」：直接把胶囊展开到第二级 */
    private void openSourceCapsule() {
        if (capsuleMenu == null || currentBottomTab != 0) return;
        openCapsuleMenu();
        capsuleMenu.enterSourceLevel();
    }

    /** 二级胶囊的数据：可切换站点名，顺序与 {@link #capsuleSources} 一致 */
    private List<String> sourceNamesForCapsule() {
        capsuleSources.clear();
        List<String> names = new ArrayList<>();
        List<SourceBean> sites = ApiConfig.get().getSwitchSourceBeanList();
        if (sites != null) {
            for (SourceBean site : sites) {
                capsuleSources.add(site);
                names.add(site == null || site.getName() == null
                        ? getString(R.string.source_fallback) : site.getName());
            }
        }
        return names;
    }

    private int currentSourceIndex() {
        SourceBean home = ApiConfig.get().getHomeSourceBean();
        int index = capsuleSources.indexOf(home);
        return index < 0 ? 0 : index;
    }

    /** 胶囊二级选中站点：沿用原有切源路径，切完刷新首页数据 */
    private void applyCapsuleSource(int index) {
        if (index < 0 || index >= capsuleSources.size()) return;
        SourceBean bean = capsuleSources.get(index);
        if (bean == null) return;
        previousHomeSource = ApiConfig.get().getHomeSourceBean();
        ApiConfig.get().setSourceBean(bean);
        refreshHome(false);
    }

    /** 频道总数：热门推荐 + 可见分类 */
    private int channelCount() {
        return getVisibleSortData().size() + 1;
    }

    /** 搜索钮在首页与短剧页都出现；长按胶囊只在首页有效 */
    private void updateChromeForTab() {
        boolean home = currentBottomTab == 0;
        if (capsuleMenu != null) {
            capsuleMenu.setFabVisible(home || currentBottomTab == 1);
            capsuleMenu.setMenuEnabled(home);
        }
    }

    private void selectPage(int position) {
        hideInlineFilter();
        if (pageAdapter == null || position < 0 || position >= pageAdapter.getCount()) return;
        if (currentSelected == position) return;
        currentSelected = position;
        mViewPager.setCurrentItem(position, false);
        BaseLazyFragment baseLazyFragment = pageAdapter.getFragment(position);
        if (baseLazyFragment instanceof GridFragment && ((GridFragment) baseLazyFragment).shouldReloadOnSelect()) {
            ((GridFragment) baseLazyFragment).forceRefresh();
        }
    }

    /** 代码里切频道：交给顶部页签处理，再点当前频道 = 回到该页顶部 */
    private void selectChannel(int position) {
        if (position < 0 || position >= channelCount() || mTabLayout == null) return;
        TabLayout.Tab tab = mTabLayout.getTabAt(position);
        if (tab == null) return;
        if (tab.isSelected()) {
            scrollPageToTop(position);
            return;
        }
        tab.select();
    }

    /** 频道列表变化后重建顶部页签，并恢复当前选中项 */
    private void setupTabs() {
        if (mTabLayout == null || sortAdapter == null) return;
        hideInlineFilter();
        if (currentSelected < 0 || currentSelected >= channelCount()) {
            currentSelected = 0;
        }
        mTabLayout.removeAllTabs();
        // 第 0 页固定「热门推荐」，其后按用户配置的分类顺序排列
        addHomeTab(HomeTabConfig.HOT_NAME, null);
        for (MovieSort.SortData sortData : getVisibleSortData()) {
            addHomeTab(sortData.name, sortData);
        }
        for (int i = 0; i < mTabLayout.getTabCount(); i++) {
            applyTabState(mTabLayout.getTabAt(i), i == currentSelected);
        }
        TabLayout.Tab current = mTabLayout.getTabAt(currentSelected);
        if (current != null && !current.isSelected()) current.select();
    }

    /** 分类页签：纯文字 + 选中胶囊；带筛选的分类在选中时文字旁出现漏斗 */
    private void addHomeTab(String name, final MovieSort.SortData sortData) {
        final int pagePosition = mTabLayout.getTabCount();
        final String tabName = name == null ? "" : name;
        TabLayout.Tab tab = mTabLayout.newTab();
        tab.setText(tabName);
        View view = LayoutInflater.from(this).inflate(R.layout.item_home_tab, mTabLayout, false);
        view.setTag(sortData);
        TextView label = view.findViewById(R.id.tabLabel);
        label.setText(tabName);

        ImageView filter = view.findViewById(R.id.tabFilter);
        filter.setVisibility(View.GONE);
        filter.setContentDescription(getString(R.string.home_filter_for, tabName));
        filter.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                toggleInlineFilter(pagePosition, sortData);
            }
        });
        tab.setCustomView(view);
        mTabLayout.addTab(tab);
    }

    /** 选中态：加粗文字 + 低透明度绿色圆角胶囊；漏斗只在选中且该分类有筛选时出现 */
    private void applyTabState(TabLayout.Tab tab, boolean selected) {
        if (tab == null || tab.getCustomView() == null) return;
        View custom = tab.getCustomView();
        // 胶囊与下划线分开画：胶囊小一号，下划线和它之间留出间隔
        View pill = custom.findViewById(R.id.tabPill);
        pill.setBackgroundResource(selected ? R.drawable.bg_home_tab_selected : R.drawable.bg_home_tab_normal);
        View underline = custom.findViewById(R.id.tabUnderline);
        underline.setBackgroundColor(ThemeUtil.resolveColor(this,
                selected ? R.color.ui_accent : android.R.color.transparent));
        TextView label = custom.findViewById(R.id.tabLabel);
        label.setTextColor(ThemeUtil.resolveColor(this,
                selected ? R.color.ui_home_tab_selected_text : R.color.ui_text_secondary));
        label.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        MovieSort.SortData data = (MovieSort.SortData) custom.getTag();
        ImageView filter = custom.findViewById(R.id.tabFilter);
        filter.setVisibility(selected && hasFilterOptions(data) ? View.VISIBLE : View.GONE);
        if (hasFilterOptions(data)) {
            filter.setColorFilter(ThemeUtil.resolveColor(this,
                    data.filterSelectCount() > 0 ? R.color.ui_accent : R.color.ui_text_secondary));
        }
    }

    /** 点选中页签旁的漏斗：在内联行里展开/收起该分类的细分筛选 */
    private void toggleInlineFilter(final int position, final MovieSort.SortData data) {
        if (isActivityUnavailable() || !hasFilterOptions(data)) return;
        if (position == inlineFilterPosition && inlineFilterBar.getVisibility() == View.VISIBLE) {
            hideInlineFilter();
            return;
        }
        if (position != currentSelected) selectChannel(position);
        inlineFilterPosition = position;
        buildInlineFilterRows(data);
        inlineFilterBar.setVisibility(View.VISIBLE);
        capInlineFilterHeight();
    }

    /** 筛选行最多占内容区 1/3，超出部分在内部滚动 */
    private void capInlineFilterHeight() {
        if (inlineFilterScroll == null || homeContent == null) return;
        inlineFilterScroll.post(new Runnable() {
            @Override
            public void run() {
                if (isActivityUnavailable() || homeContent.getVisibility() != View.VISIBLE) return;
                int contentH = inlineFilterRows == null ? 0 : inlineFilterRows.getHeight();
                int maxH = (int) (homeContent.getHeight() / 3.0f);
                ViewGroup.LayoutParams lp = inlineFilterScroll.getLayoutParams();
                int target = contentH > 0 && contentH <= maxH
                        ? ViewGroup.LayoutParams.WRAP_CONTENT : Math.max(0, maxH);
                if (lp.height != target) {
                    lp.height = target;
                    inlineFilterScroll.setLayoutParams(lp);
                }
            }
        });
    }

    /** 把每个筛选维度铺在页签下方：维度名 + 可换行的选项，单选/再点取消 */
    private void buildInlineFilterRows(final MovieSort.SortData data) {
        inlineFilterRows.removeAllViews();
        final int position = inlineFilterPosition;
        LayoutInflater inflater = LayoutInflater.from(this);
        for (final MovieSort.SortFilter filter : data.filters) {
            if (filter == null || filter.values == null || filter.values.isEmpty()) continue;
            final String key = filter.key;
            View row = inflater.inflate(R.layout.popup_category_filter_row, inlineFilterRows, false);
            TextView name = row.findViewById(R.id.filterName);
            name.setText(filter.name);
            FilterChipGroup chips = row.findViewById(R.id.filterChips);

            String current = data.filterSelect == null ? null : data.filterSelect.get(key);
            for (final Map.Entry<String, String> option : filter.values.entrySet()) {
                TextView chip = (TextView) inflater.inflate(R.layout.item_category_filter_chip, chips, false);
                chip.setText(option.getKey());
                chip.setSelected(option.getValue() != null && option.getValue().equals(current));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        FastClickCheckUtil.check(v);
                        boolean wasSelected = v.isSelected();
                        for (int i = 0; i < chips.getChildCount(); i++) {
                            chips.getChildAt(i).setSelected(false);
                        }
                        v.setSelected(!wasSelected);
                        if (data.filterSelect == null) data.filterSelect = new HashMap<String, String>();
                        if (wasSelected) {
                            data.filterSelect.remove(key);
                        } else {
                            data.filterSelect.put(key, option.getValue());
                        }
                        updateFilterIcon(position, data);
                        refreshCategoryPage(position, data);
                    }
                });
                chips.addView(chip);
            }
            inlineFilterRows.addView(row);
        }
    }

    /** 面板关闭后再刷新对应分类页；页面可能还没被 ViewPager 创建，延后一帧再取 */
    private void refreshCategoryPage(final int position, final MovieSort.SortData data) {
        if (mViewPager == null) return;
        mViewPager.post(new Runnable() {
            @Override
            public void run() {
                if (isActivityUnavailable() || pageAdapter == null) return;
                BaseLazyFragment fragment = pageAdapter.getFragment(position);
                if (fragment instanceof GridFragment && ((GridFragment) fragment).isSameSort(data)) {
                    ((GridFragment) fragment).forceRefresh();
                }
            }
        });
    }

    private static boolean hasFilterOptions(MovieSort.SortData data) {
        if (data == null || data.filters == null) return false;
        for (MovieSort.SortFilter filter : data.filters) {
            if (filter != null && filter.values != null && !filter.values.isEmpty()) return true;
        }
        return false;
    }

    /** 漏斗只在选中的分类上出现；有生效筛选时用强调色 */
    private void updateFilterIcon(int position, MovieSort.SortData data) {
        if (mTabLayout == null) return;
        TabLayout.Tab tab = mTabLayout.getTabAt(position);
        if (tab == null || tab.getCustomView() == null) return;
        ImageView filter = tab.getCustomView().findViewById(R.id.tabFilter);
        boolean hasFilter = hasFilterOptions(data);
        filter.setVisibility(hasFilter && position == currentSelected ? View.VISIBLE : View.GONE);
        if (hasFilter) {
            filter.setColorFilter(ThemeUtil.resolveColor(this,
                    data.filterSelectCount() > 0 ? R.color.ui_accent : R.color.ui_text_secondary));
        }
    }

    private void updateAllFilterIcons() {
        List<MovieSort.SortData> sorts = getVisibleSortData();
        for (int i = 0; i < sorts.size(); i++) {
            updateFilterIcon(i + 1, sorts.get(i));
        }
    }

    /** 收起内联合选行（切页签 / 切源 / 返回 / 页面销毁时调用） */
    private void hideInlineFilter() {
        inlineFilterPosition = -1;
        if (inlineFilterBar != null) inlineFilterBar.setVisibility(View.GONE);
    }

    /** 首页要显示的分类（已按用户配置过滤 + 排序），不含「热门推荐」 */
    private List<MovieSort.SortData> getVisibleSortData() {
        return HomeTabConfig.visibleSortData(sortAdapter == null ? null : sortAdapter.getData());
    }

    private void initBottomNav() {
        this.homeContent = findViewById(R.id.homeContent);
        this.flFragment = findViewById(R.id.flFragment);
        this.ivNavHome = findViewById(R.id.ivNavHome);
        this.ivNavDrama = findViewById(R.id.ivNavDrama);
        this.ivNavLive = findViewById(R.id.ivNavLive);
        this.ivNavMine = findViewById(R.id.ivNavMine);
        this.tvNavHome = findViewById(R.id.tvNavHome);
        this.tvNavDrama = findViewById(R.id.tvNavDrama);
        this.tvNavLive = findViewById(R.id.tvNavLive);
        this.tvNavMine = findViewById(R.id.tvNavMine);
        this.navAudio = findViewById(R.id.navAudio);
        this.ivNavAudio = findViewById(R.id.ivNavAudio);
        this.navIndicator = findViewById(R.id.navIndicator);
        this.navItems = findViewById(R.id.navItems);
        this.navBar = findViewById(R.id.bottomNav);

        if (navIndicator != null) {
            navIndicator.setOrientation(GlassIndicatorView.HORIZONTAL);
            // 胶囊高 64dp，上下各缩 6dp → 52dp，四周留出玻璃边缘的呼吸空间
            navIndicator.setCrossInset(getResources().getDimensionPixelSize(R.dimen.vs_6));
        }
        if (navBar != null) {
            navBar.setOnDragListener(new LiquidTabBar.OnDragListener() {
                @Override
                public void onDragStart() {
                    beginNavDrag();
                }

                @Override
                public void onDrag(float dx) {
                    moveNavDrag(dx);
                }

                @Override
                public void onDragEnd(float dx) {
                    endNavDrag(dx);
                }
            });
        }
        if (navItems != null) {
            // 首次布局 / 旋转 / 字号变化后尺寸会变，指示器必须重新对位。
            // 只有尺寸真的变了才处理，避免普通重绘把正在跑的弹簧打断。
            navItems.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                           int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) {
                        moveNavIndicator(currentBottomTab, false);
                        alignCapsuleFab();
                    }
                }
            });
        }

        findViewById(R.id.navHome).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                selectBottomTab(0);
            }
        });
        // 底部「首页」长按 = 展开两级快捷胶囊（与长按首页内容区、点顶栏「更多」等效）
        findViewById(R.id.navHome).setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (currentBottomTab != 0) return false;
                if (capsuleMenu != null && capsuleMenu.isShowing()) return true;
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                openCapsuleMenu();
                return true;
            }
        });
        findViewById(R.id.navDrama).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                selectBottomTab(1);
            }
        });
        if (navAudio != null) {
            navAudio.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FastClickCheckUtil.check(v);
                    openAudioPlayer();
                }
            });
            // 电视遥控器没有触摸反馈，靠轻微放大告诉用户焦点落在哪
            navAudio.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    v.animate().cancel();
                    v.animate()
                            .scaleX(hasFocus ? 1.08f : 1f)
                            .scaleY(hasFocus ? 1.08f : 1f)
                            .setDuration(160)
                            .start();
                }
            });
        }
        findViewById(R.id.navLive).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                selectBottomTab(2);
            }
        });
        findViewById(R.id.navMine).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                selectBottomTab(3);
            }
        });
        // S1b 试点②底部导航：导航项按压形变（motion_* token 驱动，移除动画时自动跳过）
        MotionCompat.attachPressScale(findViewById(R.id.navHome));
        MotionCompat.attachPressScale(findViewById(R.id.navDrama));
        MotionCompat.attachPressScale(findViewById(R.id.navLive));
        MotionCompat.attachPressScale(findViewById(R.id.navMine));
        updateBottomNav(0);
        updateChromeForTab();
    }

    /** 打开音频播放页。音频入口不驻留在首页，返回后仍停在原来的 Tab。 */
    private void openAudioPlayer() {
        if (ivNavAudio != null) {
            // 按压回弹幅度收敛：按钮变小后 0.86 的凹陷+1.8 的过冲会显得很“弹”
            ivNavAudio.animate().cancel();
            ivNavAudio.setScaleX(0.94f);
            ivNavAudio.setScaleY(0.94f);
            ivNavAudio.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(200)
                    .setInterpolator(new OvershootInterpolator(1.4f))
                    .start();
        }
        startActivity(new Intent(HomeActivity.this, AudioPlayerActivity.class));
    }

    /**
     * 底部导航切换：0 首页 / 1 短剧 / 2 直播 / 3 我的。
     * 音频入口（navItems 的第 2 个子 View）不在这里的编号体系内，点击直接开播放页。
     */
    private void selectBottomTab(int tab) {
        if (tab == 2) {
            // 直播：直接进入直播播放页
            startActivity(new Intent(HomeActivity.this, LivePlayActivity.class));
            return;
        }
        // 已经在首页时再点「首页」= 平滑回到当前分类页顶部
        boolean alreadyHome = tab == 0 && currentBottomTab == 0
                && homeContent != null && homeContent.getVisibility() == View.VISIBLE;
        if (capsuleMenu != null && capsuleMenu.isShowing()) {
            capsuleMenu.dismiss();
        }
        currentBottomTab = tab;
        updateBottomNav(tab);
        // 顶栏与搜索钮只在首页出现：切到短剧 / 我的 时整体收起，不再占位
        updateChromeForTab();
        if (tab == 0) {
            showHomeContent();
            if (alreadyHome) {
                scrollPageToTop(currentSelected);
            }
        } else if (tab == 1) {
            // 短剧页自己去读配置里的短剧源，不需要首页把分类传进来
            showSubFragment(ShortDramaFragment.newInstance());
        } else if (tab == 3) {
            showSubFragment(UserFragment.newInstance(lastRecList));
        }
    }

    /** 把首页第 position 页平滑滚回顶部 */
    private boolean scrollPageToTop(int position) {
        if (pageAdapter == null) return false;
        BaseLazyFragment fragment = pageAdapter.getFragment(position);
        if (fragment instanceof GridFragment) {
            return ((GridFragment) fragment).smoothScrollToTop();
        }
        if (fragment instanceof HotRecommendFragment) {
            return ((HotRecommendFragment) fragment).scrollToTop();
        }
        return false;
    }

    private void showHomeContent() {
        subFragment = null;
        if (flFragment != null) {
            flFragment.setVisibility(View.GONE);
        }
        if (homeContent != null) {
            homeContent.setVisibility(View.VISIBLE);
        }
        Fragment existing = getSupportFragmentManager().findFragmentById(R.id.flFragment);
        if (existing != null) {
            getSupportFragmentManager().beginTransaction().remove(existing).commitAllowingStateLoss();
        }
    }

    private void showSubFragment(Fragment fragment) {
        subFragment = fragment;
        if (homeContent != null) {
            homeContent.setVisibility(View.GONE);
        }
        if (flFragment != null) {
            flFragment.setVisibility(View.VISIBLE);
        }
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.flFragment, fragment)
                .commitAllowingStateLoss();
    }

    private void updateBottomNav(int selected) {
        // 用语义色：日间是深青 + 半透明黑，夜间是亮青 + 半透明白，否则日间模式下图标会白到看不见
        int on = ThemeUtil.resolveColor(this, R.color.ui_accent);
        int off = getResources().getColor(R.color.nav_label_idle);
        applyNavState(ivNavHome, tvNavHome, selected == 0, on, off);
        applyNavState(ivNavDrama, tvNavDrama, selected == 1, on, off);
        applyNavState(ivNavLive, tvNavLive, selected == 2, on, off);
        applyNavState(ivNavMine, tvNavMine, selected == 3, on, off);
        moveNavIndicator(selected, true);
        bounceNavIcon(selected);
    }

    /**
     * 把玻璃指示器移到第 index 个 Tab 后面。
     *
     * <p>animate=false 只用于布局阶段（首次显示、旋转、字号变化）——
     * 那时候用户没有"点击"这个动作，指示器应该本来就在那儿，滑过去反而像卡了一下。
     */
    private void moveNavIndicator(int index, boolean animate) {
        if (navIndicator == null || navItems == null) return;
        int childIndex = navIndexForTab(index);
        if (childIndex < 0 || childIndex >= navItems.getChildCount()) return;
        View tab = navItems.getChildAt(childIndex);
        if (tab == null) return;
        int inset = getResources().getDimensionPixelSize(R.dimen.vs_4);
        navIndicator.setSpan(tab.getLeft() + inset, tab.getRight() - inset, animate);
    }

    /**
     * 页面 Tab 编号 → navItems 子 View 下标。
     * 音频入口插在短剧和直播之间，所以「直播 / 我的」要整体后移一位。
     */
    private int navIndexForTab(int tab) {
        if (tab < 0 || tab > 3) return -1;
        return tab <= 1 ? tab : tab + 1;
    }

    /** navItems 子 View 下标 → 页面 Tab 编号；音频入口返回 -1。 */
    private int tabForNavIndex(int index) {
        if (index < 0 || index > 4 || index == NAV_AUDIO_INDEX) return -1;
        return index <= 1 ? index : index - 1;
    }

    /**
     * 选中时图标轻轻"压一下再弹回来"。
     *
     * <p>这是第二层反馈：指示器告诉用户"选中的是这个位置"，
     * 图标回弹告诉用户"我确实点到了"。只有颜色变化的话，
     * 快速连点时用户分不清哪一次点生效了。
     */
    private void bounceNavIcon(int index) {
        if (navItems == null || navItems.getWidth() == 0) return;
        ImageView icon = index == 0 ? ivNavHome
                : index == 1 ? ivNavDrama
                : index == 2 ? ivNavLive
                : ivNavMine;
        if (icon == null) return;
        icon.animate().cancel();
        icon.setScaleX(0.86f);
        icon.setScaleY(0.86f);
        icon.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(280)
                .setInterpolator(new OvershootInterpolator(1.8f))
                .start();
    }

    /** 开始拖拽：记住当前选中 Tab 的指示器边界，后面所有位移都相对它算 */
    private void beginNavDrag() {
        if (navItems == null || navIndicator == null) return;
        dragBaseIndex = navIndexForTab(currentBottomTab);
        View tab = navItems.getChildAt(dragBaseIndex);
        if (tab == null) {
            dragBaseLeft = 0;
            dragBaseRight = 0;
            return;
        }
        int inset = getResources().getDimensionPixelSize(R.dimen.vs_4);
        dragBaseLeft = tab.getLeft() + inset;
        dragBaseRight = tab.getRight() - inset;
    }

    /**
     * 拖动中：把弹簧的目标位置直接设成"手指所在处"。
     *
     * <p>弹簧每帧都在追一个新目标，永远追不上，于是视觉上就是透镜被手指拽着、
     * 但比手指慢半拍 —— 这就是要求里说的"跟随手指但带有弹簧滞后"。
     * 不用手动做插值，也不需要额外的阻尼计算。
     */
    private void moveNavDrag(float dx) {
        if (navIndicator == null || navItems == null) return;
        int width = navItems.getWidth();
        if (width == 0) return;
        float left = clamp(dragBaseLeft + dx, 0f, width);
        float right = clamp(dragBaseRight + dx, 0f, width);
        if (right - left < 1f) return;
        navIndicator.setSpan(left, right, true);
    }

    /** 松手：落点最近的那个 Tab 被选中，指示器弹过去 */
    private void endNavDrag(float dx) {
        if (navIndicator == null || navItems == null || navItems.getChildCount() == 0) return;
        float center = (dragBaseLeft + dragBaseRight) / 2f + dx;
        int bestChild = navIndexForTab(currentBottomTab);
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < navItems.getChildCount(); i++) {
            View tab = navItems.getChildAt(i);
            float distance = Math.abs((tab.getLeft() + tab.getRight()) / 2f - center);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestChild = i;
            }
        }
        if (bestChild == NAV_AUDIO_INDEX) {
            // 音频入口不是页面：开播放页，指示器留在原来的 Tab
            moveNavIndicator(currentBottomTab, true);
            openAudioPlayer();
            return;
        }
        int best = tabForNavIndex(bestChild);
        if (best == 2) {
            // 直播不驻留在本页（会直接开播放页），指示器要弹回原来的位置
            moveNavIndicator(currentBottomTab, true);
            selectBottomTab(2);
            return;
        }
        if (best >= 0 && best != currentBottomTab) {
            selectBottomTab(best);
        } else {
            moveNavIndicator(currentBottomTab, true);
        }
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    private void applyNavState(ImageView icon, TextView label, boolean selected, int on, int off) {
        if (icon == null || label == null) {
            return;
        }
        final ImageView fIcon = icon;
        final TextView fLabel = label;
        final int target = selected ? on : off;
        final int current = label.getCurrentTextColor();
        // 打断上一次未完成的过渡，保证再次切换时从「当前呈现值」平滑重定向（Apple 式可打断动画）
        Object prev = label.getTag();
        if (prev instanceof ValueAnimator) {
            ((ValueAnimator) prev).cancel();
        }
        if (current == target) {
            fIcon.setColorFilter(target);
            fLabel.setTextColor(target);
            fLabel.setTag(null);
            return;
        }
        ValueAnimator animator = ValueAnimator.ofObject(new ArgbEvaluator(), current, target);
        animator.setDuration(180);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                int color = (Integer) animation.getAnimatedValue();
                fIcon.setColorFilter(color);
                fLabel.setTextColor(color);
            }
        });
        fLabel.setTag(animator);
        animator.start();
    }

    private void initViewModel() {
        sourceViewModel = new ViewModelProvider(this).get(SourceViewModel.class);
        sourceViewModel.sortResult.observe(this, new Observer<AbsSortXml>() {
            @Override
            public void onChanged(AbsSortXml absXml) {
                if (loadingSourceKey == null) {
                    return;
                }
                if (absXml != null && absXml.sourceKey != null && loadingSourceKey != null && !loadingSourceKey.equals(absXml.sourceKey)) {
                    return;
                }
                lastRecList = absXml != null ? absXml.videoList : null;
                lastAbsXml = absXml;
                SourceBean home = ApiConfig.get().getHomeSourceBean();
                showSuccess();
                clearHomePages();
                List<MovieSort.SortData> newSortData;
                if (absXml != null && absXml.classes != null && absXml.classes.sortList != null) {
                    newSortData = DefaultConfig.adjustSort(ApiConfig.get().getHomeSourceBean().getKey(), absXml.classes.sortList, false);
                } else {
                    newSortData = DefaultConfig.adjustSort(ApiConfig.get().getHomeSourceBean().getKey(), new ArrayList<>(), false);
                }
                updateSortData(newSortData);
                initViewPager(absXml);
                homeSortLoading = false;
                loadingSourceKey = null;
                previousHomeSource = null;
            }
        });
    }

    private boolean dataInitOk = false;
    private boolean jarInitOk = false;
    private boolean searchSpiderWarmStarted = false;
    private TipDialog mConfigErrorDialog;

    private void initData() {
        if (dataInitOk && jarInitOk) {
            loadHomeSort(false);
            if (!useCacheConfig && Hawk.get(HawkConfig.DEFAULT_LOAD_LIVE, false)) {
                jumpActivity(LivePlayActivity.class);
            }
            if (!useCacheConfig) warmSearchSpidersOnce();
            return;
        }
        showLoading();
        if (dataInitOk && !jarInitOk) {
            if (!ApiConfig.get().getSpider().isEmpty()) {
                ApiConfig.get().loadJar(useCacheConfig, ApiConfig.get().getSpider(), new ApiConfig.LoadConfigCallback() {
                    @Override
                    public void success() {
                        jarInitOk = true;
                        mHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                initData();
                            }
                        }, 50);
                    }

                    @Override
                    public void notice(String msg) {
                        mHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                GlassTip.show(HomeActivity.this, msg);
                            }
                        });
                    }

                    @Override
                    public void error(String msg) {
                        jarInitOk = true;
                        dataInitOk = true;
                        mHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                GlassTip.show(HomeActivity.this, msg + " jar load err");
                                initData();
                            }
                        }, 50);
                    }
                });
            }
            return;
        }
        ApiConfig.get().loadConfig(useCacheConfig, new ApiConfig.LoadConfigCallback() {
            @Override
            public void notice(String msg) {
                mHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        GlassTip.show(HomeActivity.this, msg);
                    }
                });
            }

            @Override
            public void success() {
                dataInitOk = true;
                if (ApiConfig.get().getSpider().isEmpty()) {
                    jarInitOk = true;
                }
                mHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        initData();
                    }
                }, 50);
            }

            @Override
            public void error(String msg) {
                if (msg.equalsIgnoreCase("-1")) {
                    mHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            dataInitOk = true;
                            jarInitOk = true;
                            initData();
                        }
                    });
                    return;
                }
                mHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isActivityUnavailable()) {
                            return;
                        }
                        if (mConfigErrorDialog == null)
                            mConfigErrorDialog = new TipDialog(HomeActivity.this, msg, "重试", "取消", new TipDialog.OnListener() {
                                @Override
                                public void left() {
                                    mHandler.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            dismissConfigErrorDialog();
                                            initData();
                                        }
                                    });
                                }

                                @Override
                                public void right() {
                                    dataInitOk = true;
                                    jarInitOk = true;
                                    mHandler.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            dismissConfigErrorDialog();
                                            initData();
                                        }
                                    });
                                }

                                @Override
                                public void cancel() {
                                    dataInitOk = true;
                                    jarInitOk = true;
                                    mHandler.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            dismissConfigErrorDialog();
                                            initData();
                                        }
                                    });
                                }
                            });
                        if (!mConfigErrorDialog.isShowing())
                            mConfigErrorDialog.show();
                    }
                });
            }
        }, this);
    }

    private void warmSearchSpidersOnce() {
        if (searchSpiderWarmStarted) return;
        searchSpiderWarmStarted = true;
        ApiConfig.get().warmSearchSpiders();
    }

    private void loadHomeSort(boolean keepCurrentContent) {
        SourceBean home = ApiConfig.get().getHomeSourceBean();
        homeSortLoading = keepCurrentContent;
        if (home == null) {
            loadingSourceKey = null;
            if (!keepCurrentContent) showLoading();
            sourceViewModel.getSort(null);
            return;
        }
        loadingSourceKey = home.getKey();
        if (!keepCurrentContent) {
            showLoading();
        }
        sourceViewModel.getSort(loadingSourceKey);
    }

    private void initViewPager(AbsSortXml absXml) {
        if (sortAdapter == null) return;
        // 交给「热门推荐」页的数据：站点推荐 / 历史记录
        HotRecommendFragment.setData(resolveHotList(absXml));

        pageSorts.clear();
        pageSorts.addAll(getVisibleSortData());
        final List<MovieSort.SortData> sorts = new ArrayList<>(pageSorts);

        // 懒加载：这里只给出「第几页是什么」，Fragment 实例等 ViewPager 真正需要时才创建
        pageAdapter = new HomePageAdapter(getSupportFragmentManager(), sorts.size() + 1,
                new HomePageAdapter.PageProvider() {
                    @Override
                    public BaseLazyFragment create(int position) {
                        if (position <= 0) {
                            return HotRecommendFragment.newInstance();
                        }
                        return GridFragment.newInstance(sorts.get(position - 1));
                    }
                });
        try {
            java.lang.reflect.Field field = ViewPager.class.getDeclaredField("mScroller");
            field.setAccessible(true);
            FixedSpeedScroller scroller = new FixedSpeedScroller(mContext, new android.view.animation.AccelerateInterpolator());
            field.set(mViewPager, scroller);
            scroller.setmDuration(300);
        } catch (Exception e) {
        }
        mViewPager.setPageTransformer(true, new DefaultTransformer());
        // 只保留当前页左右各一页；滑出范围的页面会被 detach，视图树和海报一起释放
        mViewPager.setOffscreenPageLimit(1);
        mViewPager.setAdapter(pageAdapter);
        if (currentSelected < 0 || currentSelected >= pageAdapter.getCount()) {
            currentSelected = 0;
        }
        mViewPager.setCurrentItem(currentSelected, false);
    }

    /** 「热门推荐」页的数据源：0 豆瓣热播 / 1 站点推荐走接口列表，2 走本地历史 */
    private List<Movie.Video> resolveHotList(AbsSortXml absXml) {
        if (Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 2) {
            return buildHistoryList();
        }
        List<Movie.Video> rec = absXml != null ? absXml.videoList : null;
        // 「热门推荐」是首页默认落地页，空着很难看。
        // 不少数据源的 homeContent 并不返回推荐列表，这种情况下退回到本地观看历史，
        // 至少让首屏有内容可点；历史也为空时才显示「暂无推荐内容」。
        if (rec == null || rec.isEmpty()) {
            return buildHistoryList();
        }
        return rec;
    }

    /** 本地观看历史 → 首页卡片。也用作「热门推荐」无推荐内容时的兜底 */
    private List<Movie.Video> buildHistoryList() {
        List<VodInfo> records = RoomDataManger.getAllVodRecord(30);
        List<Movie.Video> list = new ArrayList<>();
        if (records != null) {
            for (VodInfo info : records) {
                if (info == null) continue;
                Movie.Video video = new Movie.Video();
                video.id = info.id;
                video.sourceKey = info.sourceKey;
                video.name = info.name;
                video.pic = info.pic;
                if (info.playNote != null && !info.playNote.isEmpty()) {
                    video.note = "上次看到" + info.playNote;
                }
                list.add(video);
            }
        }
        return list;
    }

    private void clearHomePages() {
        hideInlineFilter();
        mHandler.removeCallbacks(mDataRunnable);
        currentSelected = 0;
        pageSorts.clear();
        if (pageAdapter != null) {
            mViewPager.setAdapter(null);
            pageAdapter.removeAll();
            pageAdapter = null;
        }
    }

    private void updateSortData(List<MovieSort.SortData> newSortData) {
        if (newSortData == null) {
            newSortData = new ArrayList<>();
        }
        sortSnapshot = new ArrayList<>(newSortData);
        sortAdapter.setNewData(newSortData);
        setupTabs();
    }

    /** 首页分类快照，供「首页标签」设置页读取（分类里带 filters，不适合走 Intent 序列化） */
    private static List<MovieSort.SortData> sortSnapshot = new ArrayList<>();

    public static List<MovieSort.SortData> getSortSnapshot() {
        return sortSnapshot;
    }

    private void doExit() {
        if (System.currentTimeMillis() - mExitTime < 2000) {
            AppManager.getInstance().finishAllActivity();
            unregisterEventBus();
            ControlManager.get().stopServer();
            finish();
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(0);
        } else {
            mExitTime = System.currentTimeMillis();
            GlassTip.show(mContext, "再按一次返回键退出应用");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyHomeTabChange();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // 点应用图标重新进入：按配置进音乐板块
        if (isLauncherIntent(intent) && StartupSectionStore.isMusic()) {
            startActivity(new Intent(this, AudioPlayerActivity.class));
            return;
        }
        // 点应用图标 → 直接回到播放页（对齐其他播放软件的小窗后台体验）：
        // launcher 重新进入（singleTop）时若播放页会话还活着，路由回播放任务。
        // 仅识别 launcher 意图（ACTION_MAIN + LAUNCHER），内部跳转/重启不触发，
        // 避免与播放页返回修复形成回路
        try {
            if (!DetailActivity.isDetailSessionAlive()) return;
            if (intent == null || !Intent.ACTION_MAIN.equals(intent.getAction())
                    || !intent.hasCategory(Intent.CATEGORY_LAUNCHER)) return;
            startActivity(new Intent(this, DetailActivity.class));
        } catch (Throwable th) {
            th.printStackTrace();
        }
    }

    /** 从「界面偏好 → 首页标签」返回后，按新配置重建页签与页面 */
    private void applyHomeTabChange() {
        // 首页数据还没回来时先不动，等下一次 onResume 或首页加载完成后再应用
        if (sortAdapter == null || sortAdapter.getData().isEmpty()) return;
        if (!HomeTabConfig.consumeChanged()) return;
        clearHomePages();
        setupTabs();
        initViewPager(lastAbsXml);
    }

    @Override
    protected void onPause() {
        super.onPause();
        // 跳去搜索页 / 其他 Activity 时把胶囊菜单收起来，回来时首页是干净的
        if (capsuleMenu != null && capsuleMenu.isShowing()) {
            capsuleMenu.dismiss();
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void refresh(RefreshEvent event) {
        if (event.type == RefreshEvent.TYPE_PUSH_URL) {
            if (ApiConfig.get().getSource("push_agent") != null) {
                Intent newIntent = new Intent(mContext, DetailActivity.class);
                newIntent.putExtra("id", (String) event.obj);
                newIntent.putExtra("sourceKey", "push_agent");
                newIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                HomeActivity.this.startActivity(newIntent);
            }
        } else if (event.type == RefreshEvent.TYPE_HOME_SOURCE_CHANGE) {
            refreshHome(false);
        } else if (event.type == RefreshEvent.TYPE_FILTER_CHANGE) {
            // 分类页内部改了筛选状态时，同步标签上的漏斗颜色
            updateAllFilterIcons();
        }
    }

    private final Runnable mDataRunnable = new Runnable() {
        @Override
        public void run() {
        }
    };

    @Override
    protected void onDestroy() {
        dismissHomeDialogs();
        mHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
        unregisterEventBus();
        if (isFinishing()) {
            ControlManager.get().stopServer();
        }
    }

    private void unregisterEventBus() {
        if (eventBusRegistered) {
            EventBus.getDefault().unregister(this);
            eventBusRegistered = false;
        }
    }

    /**
     * 首页空状态里「换个数据源」的动作。
     * 有多个可切换站点就把胶囊串直接展开到第二级；只有一个（或一个都没有）时，
     * 真正该去的是数据源地址页，而不是弹一个只有一项的列表。
     */
    public void onHomeEmptyAction() {
        if (isActivityUnavailable()) return;
        List<SourceBean> sites = ApiConfig.get().getSwitchSourceBeanList();
        if (sites != null && sites.size() > 1) {
            openSourceCapsule();
        } else {
            jumpActivity(ApiSettingActivity.class);
        }
    }

    private void refreshHome() {
        refreshHome(true);
    }

    private void refreshHome(final boolean restart) {
        if (Thread.currentThread() != android.os.Looper.getMainLooper().getThread()) {
            mHandler.post(new Runnable() {
                @Override
                public void run() {
                    refreshHome(restart);
                }
            });
            return;
        }
        if (isActivityUnavailable()) {
            return;
        }
        dismissHomeDialogs();
        if (!restart) {
            loadHomeSort(true);
            return;
        }
        Intent intent = new Intent(getApplicationContext(), HomeActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        Bundle bundle = new Bundle();
        bundle.putBoolean("useCache", true);
        intent.putExtras(bundle);
        HomeActivity.this.startActivity(intent);
    }

    private boolean isActivityUnavailable() {
        return isFinishing() || (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed());
    }

    private void dismissHomeDialogs() {
        dismissConfigErrorDialog();
        if (capsuleMenu != null && capsuleMenu.isShowing()) {
            capsuleMenu.dismiss();
        }
        hideInlineFilter();
    }

    private void dismissConfigErrorDialog() {
        if (mConfigErrorDialog != null) {
            if (mConfigErrorDialog.isShowing()) {
                mConfigErrorDialog.dismiss();
            }
            mConfigErrorDialog = null;
        }
    }

    private void refreshEmpty() {
        loadingSourceKey = null;
        showSuccess();
        cancelHomeSortLoading();
        clearHomePages();
        sortAdapter.setNewData(DefaultConfig.adjustSort(ApiConfig.get().getHomeSourceBean().getKey(), new ArrayList<>(), false));
        setupTabs();
        initViewPager(null);
    }

    private void cancelHomeSortLoading() {
        homeSortLoading = false;
        loadingSourceKey = null;
        if (previousHomeSource != null) {
            ApiConfig.get().setSourceBean(previousHomeSource);
        }
        previousHomeSource = null;
    }
}
