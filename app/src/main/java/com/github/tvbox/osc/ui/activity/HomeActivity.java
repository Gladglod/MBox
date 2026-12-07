package com.github.tvbox.osc.ui.activity;

import android.Manifest;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.HapticFeedbackConstants;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewpager.widget.ViewPager;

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
import com.github.tvbox.osc.ui.activity.SearchActivity;
import com.github.tvbox.osc.ui.adapter.SortAdapter;
import com.github.tvbox.osc.ui.dialog.TipDialog;
import com.github.tvbox.osc.ui.dialog.HomeMenuSheetDialog;
import com.github.tvbox.osc.ui.fragment.ShortDramaFragment;
import com.github.tvbox.osc.ui.fragment.GridFragment;
import com.github.tvbox.osc.ui.fragment.HotRecommendFragment;
import com.github.tvbox.osc.ui.fragment.UserFragment;
import com.github.tvbox.osc.ui.tv.widget.DefaultTransformer;
import com.github.tvbox.osc.ui.tv.widget.FixedSpeedScroller;
import com.github.tvbox.osc.ui.widget.CategoryFilterPopup;
import com.github.tvbox.osc.ui.widget.GlassIndicatorView;
import com.github.tvbox.osc.ui.widget.LiquidTabBar;
import com.github.tvbox.osc.ui.widget.SourceSwitchPopup;
import com.github.tvbox.osc.util.AppManager;
import com.github.tvbox.osc.util.DefaultConfig;
import com.github.tvbox.osc.util.FastClickCheckUtil;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.HomeTabConfig;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.UpdateChecker;
import com.github.tvbox.osc.viewmodel.SourceViewModel;
import com.google.android.material.tabs.TabLayout;
import com.orhanobut.hawk.Hawk;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.List;

import com.github.tvbox.osc.util.GlassTip;
public class HomeActivity extends BaseActivity {
    private LinearLayout topLayout;
    private View searchBar;
    private TextView tvMenu;
    private TabLayout mTabLayout;
    private ViewPager mViewPager;
    private View homeContent;
    private View flFragment;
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
    /** 分类标签旁展开的细分筛选面板 */
    private CategoryFilterPopup mCategoryFilterPopup;
    private AbsSortXml lastAbsXml;
    private int currentSelected = 0;
    private SourceBean previousHomeSource;
    private String loadingSourceKey;
    private String previousHomeName;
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

    @Override
    protected void init() {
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
        // 启动后静默检查一次新版本（24 小时内只查一次，发现新版才弹窗，可在「我的 → 关于」里关掉）
        UpdateChecker.autoCheckOnLaunch(this);
    }

    private void initView() {
        this.topLayout = findViewById(R.id.topLayout);
        this.tvMenu = findViewById(R.id.tvMenu);
        this.searchBar = findViewById(R.id.searchBar);
        this.mTabLayout = findViewById(R.id.mTabLayout);
        this.mViewPager = findViewById(R.id.mViewPager);
        this.sortAdapter = new SortAdapter();

        // 假输入框：点击进搜索页。真键盘留给搜索页，首页不抢焦点
        searchBar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                startActivity(new Intent(HomeActivity.this, SearchActivity.class));
            }
        });
        // 右侧胶囊 = 当前数据源，点开切换
        tvMenu.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                FastClickCheckUtil.check(v);
                showSiteSwitch();
            }
        });
        // 数据源还没加载完时先给个占位，别让顶栏挂一个空胶囊
        SourceBean initialSource = ApiConfig.get().getHomeSourceBean();
        setSourceChipText(initialSource != null && initialSource.getName() != null
                ? initialSource.getName()
                : getString(R.string.source_fallback));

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
                // 再次点击当前页签 = 平滑回到该页顶部
                scrollPageToTop(tab.getPosition());
            }
        });

        // 左右滑动切换页面时，让顶部页签跟着走
        this.mViewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                if (mTabLayout == null) return;
                TabLayout.Tab tab = mTabLayout.getTabAt(position);
                if (tab != null && !tab.isSelected()) {
                    tab.select();
                }
            }
        });

        initBottomNav();
        // 加载/空占位必须挂在内容区：挂在顶栏（52dp）上的话，加载时整条顶栏会被
        // 一个转圈替掉，而真正空着的海报区反而没有任何反馈
        setLoadSir(this.homeContent);
    }

    /**
     * 底部「首页」长按弹出的快捷菜单。
     *
     * <p>入口只放在底部导航的「首页」上：首页内容区里的海报卡片有自己的长按行为
     * （快速搜索 / 详情），在内容区再挂一套长按手势会和卡片抢同一个事件。</p>
     */
    private void showHomeMenu() {
        mHomeMenuDialog = new HomeMenuSheetDialog(this, new HomeMenuSheetDialog.OnMenuClickListener() {
            @Override
            public void onDiscoverClick() {
                jumpActivity(DiscoverActivity.class);
            }

            @Override
            public void onHomeTabsClick() {
                jumpActivity(HomeTabSettingActivity.class);
            }
        });
        mHomeMenuDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialog) {
                mHomeMenuDialog = null;
            }
        });
        mHomeMenuDialog.show();
    }

    private void selectPage(int position) {
        if (pageAdapter == null || position < 0 || position >= pageAdapter.getCount()) return;
        if (currentSelected == position) return;
        currentSelected = position;
        mViewPager.setCurrentItem(position, false);
        BaseLazyFragment baseLazyFragment = pageAdapter.getFragment(position);
        if (baseLazyFragment instanceof GridFragment && ((GridFragment) baseLazyFragment).shouldReloadOnSelect()) {
            ((GridFragment) baseLazyFragment).forceRefresh();
        }
    }

    private void setupTabs() {
        if (mTabLayout == null || sortAdapter == null) return;
        dismissCategoryFilterPopup();
        mTabLayout.removeAllTabs();
        // 第 0 页固定是「热门推荐」，其后按用户配置的分类顺序排列
        addHomeTab(HomeTabConfig.HOT_NAME, null);
        for (MovieSort.SortData sortData : getVisibleSortData()) {
            addHomeTab(sortData.name, sortData);
        }
        for (int i = 0; i < mTabLayout.getTabCount(); i++) {
            applyTabState(mTabLayout.getTabAt(i), i == mTabLayout.getSelectedTabPosition());
        }
    }

    /** 分类页签：有细分筛选的分类在文字右侧多一枚可点的漏斗图标 */
    private void addHomeTab(String name, final MovieSort.SortData sortData) {
        final int pagePosition = mTabLayout.getTabCount();
        final String tabName = name == null ? "" : name;
        TabLayout.Tab tab = mTabLayout.newTab();
        tab.setText(tabName);
        View view = LayoutInflater.from(this).inflate(R.layout.item_home_tab, mTabLayout, false);
        TextView label = view.findViewById(R.id.tabLabel);
        label.setText(tabName);

        ImageView filter = view.findViewById(R.id.tabFilter);
        if (hasFilterOptions(sortData)) {
            filter.setVisibility(View.VISIBLE);
            filter.setContentDescription(getString(R.string.home_filter_for, tabName));
            filter.setColorFilter(ContextCompat.getColor(this,
                    sortData.filterSelectCount() > 0 ? R.color.ui_accent : R.color.ui_text_secondary));
            filter.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FastClickCheckUtil.check(v);
                    openCategoryFilter(pagePosition, v, sortData);
                }
            });
        }
        tab.setCustomView(view);
        mTabLayout.addTab(tab);
    }

    private static boolean hasFilterOptions(MovieSort.SortData data) {
        if (data == null || data.filters == null) return false;
        for (MovieSort.SortFilter filter : data.filters) {
            if (filter != null && filter.values != null && !filter.values.isEmpty()) return true;
        }
        return false;
    }

    /** TabLayout 不会替 customView 里的文字换色，选中态要自己同步 */
    private void applyTabState(TabLayout.Tab tab, boolean selected) {
        if (tab == null) return;
        View view = tab.getCustomView();
        if (view == null) return;
        TextView label = view.findViewById(R.id.tabLabel);
        label.setTextColor(ContextCompat.getColor(this,
                selected ? R.color.ui_text_primary : R.color.ui_text_secondary));
    }

    /** 点击标签旁的漏斗：先切到该分类，再贴着标签展开细分筛选 */
    private void openCategoryFilter(final int position, View anchor, final MovieSort.SortData data) {
        if (isActivityUnavailable() || !hasFilterOptions(data)) return;
        TabLayout.Tab tab = mTabLayout.getTabAt(position);
        if (tab != null && !tab.isSelected()) {
            tab.select();
        }
        dismissCategoryFilterPopup();
        mCategoryFilterPopup = new CategoryFilterPopup(this);
        mCategoryFilterPopup.show(anchor, data, new CategoryFilterPopup.OnFilterClosedListener() {
            @Override
            public void onClosed(boolean changed) {
                if (!changed) return;
                updateFilterIcon(position, data);
                refreshCategoryPage(position, data);
            }
        });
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

    private void updateFilterIcon(int position, MovieSort.SortData data) {
        TabLayout.Tab tab = mTabLayout == null ? null : mTabLayout.getTabAt(position);
        View view = tab == null ? null : tab.getCustomView();
        ImageView icon = view == null ? null : view.findViewById(R.id.tabFilter);
        if (icon == null) return;
        icon.setColorFilter(ContextCompat.getColor(this,
                data != null && data.filterSelectCount() > 0
                        ? R.color.ui_accent : R.color.ui_text_secondary));
    }

    private void updateAllFilterIcons() {
        List<MovieSort.SortData> sorts = getVisibleSortData();
        for (int i = 0; i < sorts.size(); i++) {
            updateFilterIcon(i + 1, sorts.get(i));
        }
    }

    private void dismissCategoryFilterPopup() {
        if (mCategoryFilterPopup == null) return;
        mCategoryFilterPopup.dismissImmediately();
        mCategoryFilterPopup = null;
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
        // 底部「首页」长按 = 首页快捷菜单（唯一入口）。放在导航上而不是内容区，
        // 是因为首页海报卡片自己已经占用了长按（快速搜索 / 详情）。
        findViewById(R.id.navHome).setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (currentBottomTab != 0) return false;
                if (mHomeMenuDialog != null && mHomeMenuDialog.isShowing()) return true;
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                showHomeMenu();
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
        updateBottomNav(0);
    }

    /** 打开音频播放页。音频入口不驻留在首页，返回后仍停在原来的 Tab。 */
    private void openAudioPlayer() {
        if (ivNavAudio != null) {
            ivNavAudio.animate().cancel();
            ivNavAudio.setScaleX(0.86f);
            ivNavAudio.setScaleY(0.86f);
            ivNavAudio.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(280)
                    .setInterpolator(new OvershootInterpolator(1.8f))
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
        currentBottomTab = tab;
        updateBottomNav(tab);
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
        int on = getResources().getColor(R.color.ui_accent);
        int off = getResources().getColor(R.color.ui_text_secondary);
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
                if (home != null && home.getName() != null && !home.getName().isEmpty()) {
                    setSourceChipText(home.getName());
                }
                stopSourceChipBlink();
                homeSortLoading = false;
                loadingSourceKey = null;
                previousHomeName = null;
                previousHomeSource = null;
            }
        });
    }

    private boolean dataInitOk = false;
    private boolean jarInitOk = false;
    private boolean searchSpiderWarmStarted = false;
    private TipDialog mConfigErrorDialog;
    private HomeMenuSheetDialog mHomeMenuDialog;

    private void initData() {
        if (dataInitOk && jarInitOk) {
            loadHomeSort(false);
            if (hasPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
                LOG.e("有");
            } else {
                LOG.e("无");
            }
            if (!useCacheConfig && Hawk.get(HawkConfig.DEFAULT_LOAD_LIVE, false)) {
                jumpActivity(LivePlayActivity.class);
            }
            if (!useCacheConfig) warmSearchSpidersOnce();
            return;
        }
        startSourceChipBlink();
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
        if (keepCurrentContent && home != null && home.getName() != null && !home.getName().isEmpty()) {
            previousHomeName = tvMenu.getText() == null ? null : tvMenu.getText().toString();
            setSourceChipText(home.getName());
        }
        startSourceChipBlink();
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
        dismissCategoryFilterPopup();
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

    @SuppressLint("NotifyDataSetChanged")
    @Override
    public void onBackPressed() {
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
    }

    /** 数据源胶囊的文字就是站点名；只有一个站点时它不可点，别做成死按钮 */
    private void setSourceChipText(String name) {
        if (tvMenu == null || name == null) return;
        tvMenu.setText(name);
        List<SourceBean> sites = ApiConfig.get().getSwitchSourceBeanList();
        boolean canSwitch = sites != null && sites.size() > 1;
        tvMenu.setClickable(canSwitch);
        applyChipChevron(canSwitch);
    }

    /** 胶囊右侧的箭头。矢量图标默认是白色，必须按语义色着色，否则浅色胶囊上等于没有 */
    private void applyChipChevron(boolean show) {
        if (!show) {
            tvMenu.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
            return;
        }
        Drawable chevron = AppCompatResources.getDrawable(this, R.drawable.ic_chevron_down);
        if (chevron == null) return;
        chevron = DrawableCompat.wrap(chevron).mutate();
        DrawableCompat.setTint(chevron, ContextCompat.getColor(this, R.color.ui_muted));
        int size = (int) getResources().getDimension(R.dimen.vs_30);
        chevron.setBounds(0, 0, size, size);
        tvMenu.setCompoundDrawablesRelative(null, null, chevron, null);
    }

    /** 切源期间让胶囊轻微呼吸，替代原来那个「站点名闪烁」 */
    private void startSourceChipBlink() {
        if (tvMenu == null) return;
        tvMenu.clearAnimation();
        AlphaAnimation blinkAnimation = new AlphaAnimation(0.35f, 1.0f);
        blinkAnimation.setDuration(500);
        blinkAnimation.setStartOffset(20);
        blinkAnimation.setRepeatMode(Animation.REVERSE);
        blinkAnimation.setRepeatCount(Animation.INFINITE);
        tvMenu.startAnimation(blinkAnimation);
    }

    private void stopSourceChipBlink() {
        if (tvMenu == null) return;
        tvMenu.clearAnimation();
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

    private SourceSwitchPopup mSiteSwitchPopup;

    /**
     * 首页空状态里「换个数据源」的动作。
     * 有多个可切换站点就直接弹列表；只有一个（或一个都没有）时，
     * 真正该去的是数据源地址页，而不是弹一个只有一项的列表。
     */
    public void onHomeEmptyAction() {
        if (isActivityUnavailable()) return;
        List<SourceBean> sites = ApiConfig.get().getSwitchSourceBeanList();
        if (sites != null && sites.size() > 1) {
            showSiteSwitch();
        } else {
            jumpActivity(ApiSettingActivity.class);
        }
    }

    /**
     * 右上角胶囊点开的数据源菜单。
     *
     * <p>以前是居中 {@link com.github.tvbox.osc.ui.dialog.SelectDialog}：一块 85% 宽的面板
     * 压在页面正中间。问题是它遮住了刚加载出来的内容，而用户其实只想换个站点。
     * 现在是贴着胶囊往下展开的玻璃菜单，视线不用离开右上角。
     */
    public void showSiteSwitch() {
        if (isActivityUnavailable()) return;
        List<SourceBean> sites = ApiConfig.get().getSwitchSourceBeanList();
        if (sites == null || sites.isEmpty()) return;
        int select = sites.indexOf(ApiConfig.get().getHomeSourceBean());
        if (select < 0 || select >= sites.size()) select = 0;
        if (mSiteSwitchPopup == null) {
            mSiteSwitchPopup = new SourceSwitchPopup(this);
        }
        mSiteSwitchPopup.show(tvMenu, sites, select, new SourceSwitchPopup.OnSourceSelectedListener() {
            @Override
            public void onSourceSelected(SourceBean bean) {
                if (bean == null) return;
                previousHomeSource = ApiConfig.get().getHomeSourceBean();
                ApiConfig.get().setSourceBean(bean);
                refreshHome(false);
            }
        });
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
        dismissSiteSwitchDialog();
        dismissHomeMenuDialog();
        dismissCategoryFilterPopup();
    }

    private void dismissHomeMenuDialog() {
        if (mHomeMenuDialog != null) {
            if (mHomeMenuDialog.isShowing()) {
                mHomeMenuDialog.dismiss();
            }
            mHomeMenuDialog = null;
        }
    }

    private void dismissConfigErrorDialog() {
        if (mConfigErrorDialog != null) {
            if (mConfigErrorDialog.isShowing()) {
                mConfigErrorDialog.dismiss();
            }
            mConfigErrorDialog = null;
        }
    }

    private void dismissSiteSwitchDialog() {
        if (mSiteSwitchPopup != null) {
            mSiteSwitchPopup.dismiss();
            mSiteSwitchPopup = null;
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
        stopSourceChipBlink();
    }

    private void cancelHomeSortLoading() {
        homeSortLoading = false;
        loadingSourceKey = null;
        stopSourceChipBlink();
        if (previousHomeSource != null) {
            ApiConfig.get().setSourceBean(previousHomeSource);
        }
        if (!TextUtils.isEmpty(previousHomeName)) {
            setSourceChipText(previousHomeName);
        }
        previousHomeSource = null;
        previousHomeName = null;
    }
}
