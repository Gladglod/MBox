package com.github.tvbox.osc.ui.dialog;

import android.app.Activity;
import android.content.Context;
import android.graphics.PorterDuff;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.api.DanmakuApi;
import com.github.tvbox.osc.bean.DanmuGroup;
import com.github.tvbox.osc.bean.DanmuSearchResult;
import com.github.tvbox.osc.event.RefreshEvent;
import com.github.tvbox.osc.ui.adapter.DanmuGroupAdapter;
import com.github.tvbox.osc.ui.adapter.SearchDanmuAdapter;
import com.github.tvbox.osc.util.DanmuHelper;
import com.github.tvbox.osc.util.DanmuTitleUtil;
import com.github.tvbox.osc.util.FastClickCheckUtil;
import com.github.tvbox.osc.util.GlassTip;
import com.github.tvbox.osc.util.HawkConfig;
import com.orhanobut.hawk.Hawk;

import org.greenrobot.eventbus.EventBus;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 弹幕搜索与选择面板：
 * 头部 + 两个标签页（搜索弹幕 / 显示设置）。
 * 搜索页自上而下为：导入本地弹幕文件、弹幕源选择、搜索框、结果列表；
 * 结果完全按接口返回展示（不过滤、不去重、不合并、不改写标题），
 * 点某一部剧进入它的剧集列表，点「挂载」加载对应弹幕。
 */
public class SearchDanmuDialog extends BaseDialog {
    /** 结果层级：剧集分组列表 / 某一部剧的剧集列表 */
    private static final int LEVEL_GROUP = 0;
    private static final int LEVEL_EPISODES = 1;

    private static final int TAB_SEARCH = 0;
    private static final int TAB_SETTINGS = 1;

    private static final int ACTION_NONE = 0;
    private static final int ACTION_CANCEL_LOAD = 1;

    private RecyclerView listView;
    private DanmuGroupAdapter groupAdapter;
    private SearchDanmuAdapter episodeAdapter;
    private EditText searchInput;
    private LinearLayout searchPanel;
    private LinearLayout statusBar;
    private TextView statusText;
    private TextView statusCancel;
    private ProgressBar statusProgress;
    private LinearLayout episodeHeader;
    private TextView episodeHeaderTitle;
    private TextView episodeHeaderCount;
    private View listContainer;
    private LinearLayout sourceChips;
    private View settingsPanel;
    private View tabSearch;
    private View tabSettings;
    private ImageView tabSearchIcon;
    private ImageView tabSettingsIcon;
    private TextView tabSearchText;
    private TextView tabSettingsText;

    // 显示设置控件
    private TextView setColorDefault;
    private TextView setColorRandom;
    private final TextView[] setSpeedChips = new TextView[4];
    private TextView setSizeValue;
    private TextView setLineValue;
    private TextView setAlphaValue;
    private static final float[] SPEED_VALUES = {2.4f, 1.8f, 1.5f, 1.0f};
    private static final int[] SPEED_IDS = {R.id.set_speed_0, R.id.set_speed_1, R.id.set_speed_2, R.id.set_speed_3};
    private int sizeValue;
    private int lineValue;
    private int alphaValue;

    private int level = LEVEL_GROUP;
    private int tab = TAB_SEARCH;
    private int statusAction = ACTION_NONE;
    private boolean searching = false;
    private DanmuProvider danmuProvider;
    private DanmuLoader danmuLoader;
    private DanmuGroup currentGroup;
    private List<DanmuGroup> groups = new ArrayList<>();
    private String episode = "";
    private String keyword = "";
    /** 当前播放的集数，0 表示解析不出来 */
    private int currentEpisode = 0;
    private final List<DanmuSource> sources = new ArrayList<>();
    private NestedScrollView contentScroll;
    /** 未全屏（详情页内嵌预览）时为 true：卡片高度缩到原来的 2/3 并贴底，避免遮挡视频预览区 */
    private boolean compactMode = false;

    public SearchDanmuDialog(@NonNull @NotNull Context context) {
        super(context);
        if (context instanceof Activity) {
            setOwnerActivity((Activity) context);
        }
        setContentView(R.layout.dialog_search_danmu);
        applyDialogInsetsToView(findViewById(R.id.dialog_root), false, SIDE_TOP | SIDE_RIGHT | SIDE_BOTTOM);
        initView();
        initSettings();
    }

    private void initView() {
        listView = findViewById(R.id.mGridView);
        searchInput = findViewById(R.id.input);
        searchPanel = findViewById(R.id.search_panel);
        statusBar = findViewById(R.id.statusBar);
        statusText = findViewById(R.id.statusText);
        statusCancel = findViewById(R.id.statusCancel);
        statusProgress = findViewById(R.id.statusProgress);
        episodeHeader = findViewById(R.id.episode_header);
        episodeHeaderTitle = findViewById(R.id.episode_header_title);
        episodeHeaderCount = findViewById(R.id.episode_header_count);
        listContainer = findViewById(R.id.list_container);
        sourceChips = findViewById(R.id.source_chips);
        contentScroll = findViewById(R.id.content_scroll);
        settingsPanel = findViewById(R.id.settings_panel);
        tabSearch = findViewById(R.id.tab_search);
        tabSettings = findViewById(R.id.tab_settings);
        tabSearchIcon = findViewById(R.id.tab_search_icon);
        tabSettingsIcon = findViewById(R.id.tab_settings_icon);
        tabSearchText = findViewById(R.id.tab_search_text);
        tabSettingsText = findViewById(R.id.tab_settings_text);

        TextView searchButton = findViewById(R.id.inputSubmit);
        ImageView closeBtn = findViewById(R.id.iv_close);
        ImageView backBtn = findViewById(R.id.iv_back);

        groupAdapter = new DanmuGroupAdapter();
        episodeAdapter = new SearchDanmuAdapter();

        listView.setHasFixedSize(false);
        listView.setLayoutManager(new LinearLayoutManager(getContext(), LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(groupAdapter);

        groupAdapter.setOnItemClickListener(new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                FastClickCheckUtil.check(view);
                openGroupAt(position);
            }
        });
        groupAdapter.setOnItemChildClickListener(new BaseQuickAdapter.OnItemChildClickListener() {
            @Override
            public void onItemChildClick(BaseQuickAdapter adapter, View view, int position) {
                if (view.getId() != R.id.groupItem) return;
                FastClickCheckUtil.check(view);
                openGroupAt(position);
            }
        });

        BaseQuickAdapter.OnItemClickListener episodeClick = new BaseQuickAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(BaseQuickAdapter adapter, View view, int position) {
                FastClickCheckUtil.check(view);
                if (position >= 0 && position < episodeAdapter.getData().size()) {
                    loadDanmu(episodeAdapter.getData().get(position));
                }
            }
        };
        episodeAdapter.setOnItemClickListener(episodeClick);
        episodeAdapter.setOnItemChildClickListener(new BaseQuickAdapter.OnItemChildClickListener() {
            @Override
            public void onItemChildClick(BaseQuickAdapter adapter, View view, int position) {
                if (view.getId() != R.id.danmuItem && view.getId() != R.id.danmuMount) return;
                FastClickCheckUtil.check(view);
                if (position >= 0 && position < episodeAdapter.getData().size()) {
                    loadDanmu(episodeAdapter.getData().get(position));
                }
            }
        });

        if (tabSearch != null) {
            tabSearch.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FastClickCheckUtil.check(v);
                    switchTab(TAB_SEARCH);
                }
            });
        }
        if (tabSettings != null) {
            tabSettings.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FastClickCheckUtil.check(v);
                    switchTab(TAB_SETTINGS);
                }
            });
        }
        if (backBtn != null) {
            backBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FastClickCheckUtil.check(v);
                    showGroupList();
                }
            });
        }
        if (searchButton != null) {
            searchButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    FastClickCheckUtil.check(view);
                    search(searchInput.getText().toString().trim());
                }
            });
        }
        if (searchInput != null) {
            searchInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
                @Override
                public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                    if (actionId == EditorInfo.IME_ACTION_SEARCH
                            || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                            && event.getAction() == KeyEvent.ACTION_DOWN)) {
                        search(searchInput.getText().toString().trim());
                        return true;
                    }
                    return false;
                }
            });
        }
        if (statusCancel != null) {
            statusCancel.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FastClickCheckUtil.check(v);
                    if (statusAction == ACTION_CANCEL_LOAD) {
                        DanmakuApi.cancel();
                        GlassTip.show(getContext(), "已取消加载弹幕");
                        statusAction = ACTION_NONE;
                        hideStatus();
                        updateContentVisibility();
                    }
                }
            });
        }
        if (closeBtn != null) {
            closeBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    DanmakuApi.cancel();
                    dismiss();
                }
            });
        }
        View root = findViewById(R.id.dialog_root);
        if (root != null) {
            root.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismiss();
                }
            });
        }
        buildSources();
        renderSourceChips();
        renderTabs();
        applyResponsiveSize();
    }

    /* ==================== 显示设置 ==================== */

    private void initSettings() {
        setColorDefault = findViewById(R.id.set_color_default);
        setColorRandom = findViewById(R.id.set_color_random);
        for (int i = 0; i < SPEED_IDS.length; i++) {
            setSpeedChips[i] = findViewById(SPEED_IDS[i]);
        }
        setSizeValue = findViewById(R.id.set_size_value);
        setLineValue = findViewById(R.id.set_line_value);
        setAlphaValue = findViewById(R.id.set_alpha_value);

        sizeValue = Math.round(DanmuHelper.getSizeScale() * 10);
        lineValue = DanmuHelper.getMaxLine();
        alphaValue = Math.round(DanmuHelper.getAlpha() * 100);

        if (setColorDefault != null) {
            setColorDefault.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FastClickCheckUtil.check(v);
                    DanmuHelper.setRandomColor(false);
                    renderSettings();
                    postSettingChanged(true);
                }
            });
        }
        if (setColorRandom != null) {
            setColorRandom.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FastClickCheckUtil.check(v);
                    DanmuHelper.setRandomColor(true);
                    renderSettings();
                    postSettingChanged(true);
                }
            });
        }
        for (int i = 0; i < setSpeedChips.length; i++) {
            final int index = i;
            if (setSpeedChips[i] == null) continue;
            setSpeedChips[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FastClickCheckUtil.check(v);
                    DanmuHelper.setSpeed(SPEED_VALUES[index]);
                    renderSettings();
                    postSettingChanged(false);
                }
            });
        }

        TextView sizeSub = findViewById(R.id.set_size_sub);
        TextView sizeAdd = findViewById(R.id.set_size_add);
        TextView lineSub = findViewById(R.id.set_line_sub);
        TextView lineAdd = findViewById(R.id.set_line_add);
        TextView alphaSub = findViewById(R.id.set_alpha_sub);
        TextView alphaAdd = findViewById(R.id.set_alpha_add);

        if (sizeSub != null) {
            sizeSub.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (sizeValue <= 6) return;
                    sizeValue--;
                    DanmuHelper.setSizeScale(sizeValue / 10f);
                    renderSettings();
                    postSettingChanged(false);
                }
            });
        }
        if (sizeAdd != null) {
            sizeAdd.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (sizeValue >= 20) return;
                    sizeValue++;
                    DanmuHelper.setSizeScale(sizeValue / 10f);
                    renderSettings();
                    postSettingChanged(false);
                }
            });
        }
        if (lineSub != null) {
            lineSub.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (lineValue <= 1) return;
                    lineValue--;
                    DanmuHelper.setMaxLine(lineValue);
                    renderSettings();
                    postSettingChanged(false);
                }
            });
        }
        if (lineAdd != null) {
            lineAdd.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (lineValue >= 15) return;
                    lineValue++;
                    DanmuHelper.setMaxLine(lineValue);
                    renderSettings();
                    postSettingChanged(false);
                }
            });
        }
        if (alphaSub != null) {
            alphaSub.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (alphaValue <= 10) return;
                    alphaValue -= 10;
                    DanmuHelper.setAlpha(alphaValue / 100f);
                    renderSettings();
                    postSettingChanged(false);
                }
            });
        }
        if (alphaAdd != null) {
            alphaAdd.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (alphaValue >= 100) return;
                    alphaValue += 10;
                    DanmuHelper.setAlpha(alphaValue / 100f);
                    renderSettings();
                    postSettingChanged(false);
                }
            });
        }
        renderSettings();
    }

    private void renderSettings() {
        styleChoice(setColorDefault, !DanmuHelper.useRandomColor());
        styleChoice(setColorRandom, DanmuHelper.useRandomColor());
        int nearest = nearestSpeedIndex(DanmuHelper.getSpeed());
        for (int i = 0; i < setSpeedChips.length; i++) {
            styleChoice(setSpeedChips[i], i == nearest);
        }
        if (setSizeValue != null) setSizeValue.setText(sizeValue + "档");
        if (setLineValue != null) setLineValue.setText(lineValue + "行");
        if (setAlphaValue != null) setAlphaValue.setText(alphaValue + "%");
    }

    private int nearestSpeedIndex(float speed) {
        int best = 0;
        float diff = Float.MAX_VALUE;
        for (int i = 0; i < SPEED_VALUES.length; i++) {
            float d = Math.abs(SPEED_VALUES[i] - speed);
            if (d < diff) {
                diff = d;
                best = i;
            }
        }
        return best;
    }

    private void styleChoice(TextView view, boolean selected) {
        if (view == null) return;
        view.setBackgroundResource(selected ? R.drawable.bg_danmu_chip_selected : R.drawable.bg_danmu_chip);
        view.setTextColor(ContextCompat.getColor(getContext(),
                selected ? R.color.ui_text_primary : R.color.ui_text_secondary));
    }

    private void postSettingChanged(boolean colorChanged) {
        EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_SET_DANMU_SETTINGS, colorChanged));
    }

    /* ==================== 标签页与层级 ==================== */

    private void switchTab(int target) {
        tab = target;
        renderTabs();
        if (tab == TAB_SETTINGS) renderSettings();
        updateContentVisibility();
        scrollContentToTop();
    }

    private void scrollContentToTop() {
        if (contentScroll == null) return;
        contentScroll.post(new Runnable() {
            @Override
            public void run() {
                contentScroll.scrollTo(0, 0);
            }
        });
    }

    private void renderTabs() {
        boolean searchSelected = tab == TAB_SEARCH;
        int selectedColor = ContextCompat.getColor(getContext(), R.color.ui_text_primary);
        int normalColor = ContextCompat.getColor(getContext(), R.color.ui_text_secondary);
        if (tabSearch != null) {
            tabSearch.setBackgroundResource(searchSelected ? R.drawable.bg_glass_card_pill : android.R.color.transparent);
        }
        if (tabSettings != null) {
            tabSettings.setBackgroundResource(searchSelected ? android.R.color.transparent : R.drawable.bg_glass_card_pill);
        }
        if (tabSearchText != null) tabSearchText.setTextColor(searchSelected ? selectedColor : normalColor);
        if (tabSettingsText != null) tabSettingsText.setTextColor(searchSelected ? normalColor : selectedColor);
        if (tabSearchIcon != null) tabSearchIcon.setColorFilter(searchSelected ? selectedColor : normalColor, PorterDuff.Mode.SRC_IN);
        if (tabSettingsIcon != null) tabSettingsIcon.setColorFilter(searchSelected ? normalColor : selectedColor, PorterDuff.Mode.SRC_IN);
    }

    private void updateContentVisibility() {
        if (tab == TAB_SETTINGS) {
            if (settingsPanel != null) settingsPanel.setVisibility(View.VISIBLE);
            if (searchPanel != null) searchPanel.setVisibility(View.GONE);
            if (statusBar != null) statusBar.setVisibility(View.GONE);
            if (episodeHeader != null) episodeHeader.setVisibility(View.GONE);
            if (listContainer != null) listContainer.setVisibility(View.GONE);
            return;
        }
        if (settingsPanel != null) settingsPanel.setVisibility(View.GONE);
        if (level == LEVEL_EPISODES) {
            if (searchPanel != null) searchPanel.setVisibility(View.GONE);
            if (episodeHeader != null) episodeHeader.setVisibility(View.VISIBLE);
        } else {
            if (searchPanel != null) searchPanel.setVisibility(View.VISIBLE);
            if (episodeHeader != null) episodeHeader.setVisibility(View.GONE);
        }
        if (searching || statusAction == ACTION_CANCEL_LOAD) {
            if (listContainer != null) listContainer.setVisibility(View.GONE);
        } else if (listContainer != null) {
            listContainer.setVisibility(View.VISIBLE);
        }
    }

    /* ==================== 弹幕源 ==================== */

    private static class DanmuSource {
        final String label;
        final String url;
        final boolean builtin;

        DanmuSource(String label, String url, boolean builtin) {
            this.label = label;
            this.url = url;
            this.builtin = builtin;
        }
    }

    private void buildSources() {
        sources.clear();
        String defaultUrl = DanmakuApi.getDefaultApiUrl();
        sources.add(new DanmuSource(hostLabel(defaultUrl, "内置默认"), defaultUrl, true));
        String custom = Hawk.get(HawkConfig.DANMU_API, "");
        if (!TextUtils.isEmpty(custom) && !sameApi(custom, defaultUrl)) {
            sources.add(new DanmuSource(hostLabel(custom, "自定义源"), custom.trim(), false));
        }
        String config = ApiConfig.get().getDanmaku();
        if (!TextUtils.isEmpty(config)) {
            boolean exists = false;
            for (DanmuSource source : sources) {
                if (sameApi(source.url, config)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) sources.add(new DanmuSource(hostLabel(config, "配置源"), config.trim(), false));
        }
    }

    private String hostLabel(String url, String fallback) {
        try {
            String host = Uri.parse(url == null ? "" : url.trim()).getHost();
            if (!TextUtils.isEmpty(host)) return host;
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private boolean sameApi(String left, String right) {
        return normalizeApi(left).equals(normalizeApi(right));
    }

    private String normalizeApi(String url) {
        String text = url == null ? "" : url.trim();
        while (text.endsWith("/")) text = text.substring(0, text.length() - 1);
        return text;
    }

    private void renderSourceChips() {
        if (sourceChips == null) return;
        sourceChips.removeAllViews();
        String current = DanmakuApi.getCurrentApiUrl();
        for (final DanmuSource source : sources) {
            final TextView chip = new TextView(getContext());
            chip.setText(source.label);
            chip.setSingleLine(true);
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setTextSize(11);
            chip.setGravity(Gravity.CENTER);
            int padH = dp(12);
            chip.setPadding(padH, 0, padH, 0);
            boolean selected = sameApi(source.url, current);
            chip.setBackgroundResource(selected ? R.drawable.bg_danmu_chip_selected : R.drawable.bg_danmu_chip);
            chip.setTextColor(ContextCompat.getColor(getContext(),
                    selected ? R.color.ui_text_primary : R.color.ui_text_secondary));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
            lp.rightMargin = dp(8);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    FastClickCheckUtil.check(v);
                    if (source.builtin) {
                        DanmakuApi.setUseDefault(true);
                    } else {
                        DanmakuApi.setCustomApi(source.url);
                    }
                    renderSourceChips();
                }
            });
            sourceChips.addView(chip);
        }
    }

    /* ==================== 尺寸与生命周期 ==================== */

    private void applyResponsiveSize() {
        try {
            android.util.DisplayMetrics dm = getContext().getResources().getDisplayMetrics();
            View card = findViewById(R.id.dialog_card);
            if (card == null) return;
            boolean portrait = dm.widthPixels <= dm.heightPixels;
            int maxWidth = dm.widthPixels - dp(24);
            int width = portrait
                    ? Math.min((int) (dm.widthPixels * 0.94f), dp(420))
                    : Math.min((int) (dm.widthPixels * 0.5f), dp(420));
            width = Math.min(width, maxWidth);
            width = Math.max(width, Math.min(dp(280), maxWidth));
            int height = portrait
                    ? Math.min((int) (dm.heightPixels * 0.86f), dp(620))
                    : Math.min((int) (dm.heightPixels * 0.90f), dp(620));
            height = Math.min(height, dm.heightPixels - dp(24));
            int gravity = portrait ? Gravity.CENTER : Gravity.END | Gravity.CENTER_VERTICAL;
            int bottomMargin = 0;
            if (compactMode) {
                // 未全屏：高度为原来的 2/3，贴底显示在视频预览区下方
                height = height * 2 / 3;
                int videoBottom = (int) (dm.widthPixels * 9f / 16f);
                int maxBelowVideo = dm.heightPixels - videoBottom - dp(24);
                if (maxBelowVideo > 0) {
                    height = Math.min(height, maxBelowVideo);
                }
                gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                bottomMargin = dp(12);
            }
            ViewGroup.LayoutParams lp = card.getLayoutParams();
            lp.width = width;
            lp.height = height;
            if (lp instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams llp = (LinearLayout.LayoutParams) lp;
                llp.gravity = gravity;
                llp.bottomMargin = bottomMargin;
                llp.topMargin = 0;
            }
            card.setLayoutParams(lp);
        } catch (Throwable th) {
            th.printStackTrace();
        }
    }

    private int dp(float value) {
        return Math.round(value * getContext().getResources().getDisplayMetrics().density);
    }

    /** 未全屏（详情页内嵌预览）时使用紧凑高度并贴底，不遮挡视频预览区域 */
    public void setCompactMode(boolean compact) {
        this.compactMode = compact;
        applyResponsiveSize();
    }

    @Override
    public void show() {
        super.show();
        buildSources();
        renderSourceChips();
        renderSettings();
        updateContentVisibility();
        try {
            android.view.Window window = getWindow();
            if (window != null) {
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }
        } catch (Throwable th) {
            th.printStackTrace();
        }
    }

    public void setEpisode(String episode) {
        this.episode = episode == null ? "" : episode;
    }

    public void setSearchWord(String word) {
        String searchWord = word == null ? "" : word.trim();
        searchInput.setText(searchWord);
        searchInput.setSelection(searchWord.length());
        searchInput.requestFocus();
        search(searchWord);
    }

    public void setDanmuLoader(DanmuLoader danmuLoader) {
        this.danmuLoader = danmuLoader;
    }

    public void setDanmuProvider(DanmuProvider provider) {
        this.danmuProvider = provider;
    }

    /* ==================== 搜索与加载 ==================== */

    private void search(String word) {
        groups = new ArrayList<>();
        currentGroup = null;
        level = LEVEL_GROUP;
        groupAdapter.setNewData(new ArrayList<DanmuGroup>());
        episodeAdapter.setNewData(new ArrayList<DanmuSearchResult>());
        if (TextUtils.isEmpty(word)) {
            GlassTip.show(getContext(), "输入内容不能为空");
            return;
        }
        keyword = word;
        currentEpisode = DanmuTitleUtil.episodeOf(episode, "");
        if (tab != TAB_SEARCH) {
            tab = TAB_SEARCH;
            renderTabs();
        }
        showLoading();
        DanmakuApi.searchList(word, episode, new DanmakuApi.SearchListCallback() {
            @Override
            public void onSuccess(List<DanmuSearchResult> results) {
                showResults(results);
            }

            @Override
            public void onError(String message) {
                searching = false;
                groups = new ArrayList<>();
                showGroupList();
                GlassTip.show(getContext(), message);
            }
        });
    }

    /** 选中某一集：状态条显示正在加载，失败/取消可回去继续挑 */
    private void loadDanmu(DanmuSearchResult result) {
        if (result == null) return;
        showDanmuLoading(result);
        DanmakuApi.loadSearchResult(result, new DanmakuApi.SearchResultCallback() {
            @Override
            public void onSuccess(String danmu) {
                if (danmuLoader != null) danmuLoader.loadDanmu(danmu, result.getName());
                GlassTip.showRich(getContext(), R.drawable.ic_mine_danmu, "弹幕已加载", result.getName());
                dismiss();
            }

            @Override
            public void onError(String message) {
                statusAction = ACTION_NONE;
                hideStatus();
                updateContentVisibility();
                GlassTip.show(getContext(), DanmakuApi.NO_DANMU_MESSAGE.equals(message)
                        ? message : "弹幕加载失败：" + message);
            }
        });
    }

    private void showStatus(String text, boolean action) {
        if (statusBar == null) return;
        if (statusText != null) statusText.setText(text);
        if (statusProgress != null) statusProgress.setVisibility(View.VISIBLE);
        if (statusCancel != null) {
            statusCancel.setVisibility(action ? View.VISIBLE : View.GONE);
        }
        statusBar.setVisibility(View.VISIBLE);
    }

    private void hideStatus() {
        if (statusBar != null) statusBar.setVisibility(View.GONE);
    }

    private void showDanmuLoading(DanmuSearchResult result) {
        statusAction = ACTION_CANCEL_LOAD;
        showStatus("正在加载弹幕：" + result.getName(), true);
        if (statusCancel != null) statusCancel.setText("取消");
        if (listContainer != null) listContainer.setVisibility(View.GONE);
    }

    private void showLoading() {
        level = LEVEL_GROUP;
        currentGroup = null;
        searching = true;
        statusAction = ACTION_NONE;
        showStatus("正在搜索弹幕…", false);
        if (listContainer != null) listContainer.setVisibility(View.GONE);
    }

    private void showResults(List<DanmuSearchResult> results) {
        searching = false;
        if (results == null) results = new ArrayList<>();
        // 不做过滤/去重/合并，按接口返回原样分组展示
        groups = DanmuTitleUtil.group(results, keyword);
        showGroupList();
        if (groups.isEmpty()) {
            GlassTip.show(getContext(), "未查询到匹配弹幕");
        }
    }

    /** 第一层：接口返回的剧名列表 */
    private void showGroupList() {
        level = LEVEL_GROUP;
        currentGroup = null;
        statusAction = ACTION_NONE;
        hideStatus();
        groupAdapter.setLoadedName(danmuProvider == null ? "" : danmuProvider.getLoadedDanmuName());
        listView.setAdapter(groupAdapter);
        groupAdapter.setNewData(new ArrayList<>(groups));
        if (listContainer != null) listContainer.setVisibility(View.VISIBLE);
        updateContentVisibility();
        scrollContentToTop();
    }

    private void openGroupAt(int position) {
        if (level != LEVEL_GROUP) return;
        if (position >= 0 && position < groups.size()) {
            openEpisodes(groups.get(position));
        }
    }

    /** 第二层：某一部剧的每一集 */
    private void openEpisodes(DanmuGroup group) {
        if (group == null) return;
        currentGroup = group;
        level = LEVEL_EPISODES;
        statusAction = ACTION_NONE;
        hideStatus();
        if (episodeHeaderTitle != null) episodeHeaderTitle.setText(group.getShowName());
        if (episodeHeaderCount != null) episodeHeaderCount.setText(group.size() + " 集");
        episodeAdapter.setCurrentEpisode(currentEpisode, keyword);
        episodeAdapter.setNewData(new ArrayList<>(group.getItems()));
        listView.setAdapter(episodeAdapter);
        if (listContainer != null) listContainer.setVisibility(View.VISIBLE);
        updateContentVisibility();
        scrollContentToTop();
        scrollToGuessEpisode(group);
    }

    /** 进入剧集列表后滚到「疑似此集」那一行（整体滚动，定位到内容区） */
    private void scrollToGuessEpisode(final DanmuGroup group) {
        if (group == null || currentEpisode <= 0) return;
        List<DanmuSearchResult> items = group.getItems();
        int target = -1;
        for (int i = 0; i < items.size(); i++) {
            DanmuSearchResult item = items.get(i);
            int ep = item.getEpisode() > 0 ? item.getEpisode() : DanmuTitleUtil.episodeOf(item.getName(), keyword);
            if (ep == currentEpisode) {
                target = i;
                break;
            }
        }
        if (target < 0) return;
        final int index = target;
        listView.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (contentScroll == null) return;
                int first = 0;
                if (listView.getLayoutManager() instanceof LinearLayoutManager) {
                    first = ((LinearLayoutManager) listView.getLayoutManager()).findFirstVisibleItemPosition();
                    if (first < 0) first = 0;
                }
                View child = listView.getChildAt(index - first);
                if (child == null) return;
                int offset = (listContainer == null ? 0 : listContainer.getTop()) + child.getTop();
                contentScroll.smoothScrollTo(0, Math.max(0, offset - dp(72)));
            }
        }, 80);
    }

    @Override
    public void onBackPressed() {
        if (tab == TAB_SETTINGS) {
            switchTab(TAB_SEARCH);
            return;
        }
        if (level == LEVEL_EPISODES) {
            showGroupList();
            return;
        }
        DanmakuApi.cancel();
        dismiss();
    }

    public interface DanmuLoader {
        /** danmu = 弹幕内容/地址；name = 搜索选中的条目名，供「当前弹幕：xxx」显示 */
        void loadDanmu(String danmu, String name);
    }

    /** 提供「当前已挂载弹幕」的状态（由播放页实现） */
    public interface DanmuProvider {
        /** 当前已挂载弹幕的显示名，空 = 没有挂载弹幕 */
        String getLoadedDanmuName();

        /** 卸载当前弹幕 */
        void unloadDanmu();
    }
}
