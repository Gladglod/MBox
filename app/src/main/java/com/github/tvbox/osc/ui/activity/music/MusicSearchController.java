package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.util.ThemeUtil;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.api.PlatformApi;
import com.github.tvbox.osc.ui.widget.GlassChip;
import com.github.tvbox.osc.ui.widget.MusicCoverView;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** 音乐搜索、搜索历史与搜索页；由 AudioPlayerActivity 持有，共享其播放器、页面路由与状态。 */
final class MusicSearchController {
    final AudioPlayerActivity host;

    MusicSearchController(AudioPlayerActivity host) {
        this.host = host;
    }

    void initSearch() {
        host.btnListClose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.homeController.closeList();
            }
        });
        host.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String keyword = s == null ? "" : s.toString().trim();
                boolean searching = !TextUtils.isEmpty(keyword);
                host.btnClearSearch.setVisibility(searching ? View.VISIBLE : View.GONE);
                if (!searching) {
                    host.searchHandler.removeCallbacksAndMessages(null);
                    host.listToken++;
                    host.homeController.hideListPanel();
                    return;
                }
                host.homeController.showListPanel(host.getString(R.string.music_search_title, keyword));
                scheduleSearch(keyword);
            }
        });
        host.etSearch.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                hideKeyboard();
                return true;
            }
        });
        host.btnClearSearch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.etSearch.setText("");
                host.etSearch.requestFocus();
            }
        });
    }

    void hideKeyboard() {
        hideKeyboard(host.etSearch);
    }

    void hideKeyboard(View input) {
        try {
            InputMethodManager manager = (InputMethodManager) host.getSystemService(host.INPUT_METHOD_SERVICE);
            if (manager != null && input != null) {
                manager.hideSoftInputFromWindow(input.getWindowToken(), 0);
            }
            if (input != null) input.clearFocus();
        } catch (Throwable ignored) {
        }
    }

    void showKeyboard(View input) {
        try {
            InputMethodManager manager = (InputMethodManager) host.getSystemService(host.INPUT_METHOD_SERVICE);
            if (manager != null && input != null) {
                input.requestFocus();
                manager.showSoftInput(input, 0);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 打字的时候别每敲一个字就发一轮请求，停 350ms 再搜 */
    void scheduleSearch(final String keyword) {
        host.searchHandler.removeCallbacksAndMessages(null);
        final int token = ++host.listToken;
        host.listContainer.removeAllViews();
        host.listContainer.addView(buildLoadingHint());
        host.searchHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (token != host.listToken) return;
                runSearch(keyword, token);
            }
        }, 350);
    }

    void runSearch(final String keyword, final int token) {
        final List<String> platforms = host.browsePlatforms();
        if (platforms.isEmpty()) {
            host.listContainer.removeAllViews();
            host.listContainer.addView(buildEmptyHint(host.getString(R.string.music_search_no_source)));
            return;
        }
        PlatformApi.searchAll(platforms, keyword, new PlatformApi.AllCallback() {
            @Override
            public void onResult(List<PlatformApi.PlatformResult> results) {
                if (token != host.listToken) return;
                renderSearch(keyword, results);
            }
        });
    }

    void renderSearch(String keyword, List<PlatformApi.PlatformResult> results) {
        renderSearchInto(host.listContainer, keyword, results);
    }

    /** 首页旧列表面板：沿用可折叠分组 */
    void renderSearchInto(LinearLayout container, String keyword,
    List<PlatformApi.PlatformResult> results) {
        renderSearchInto(container, null, keyword, results);
    }

    /**
     * 搜索结果渲染。tabHost 非空（独立搜索页）时每个来源一组、横排 tab 一次只显示一组；
     * tabHost 为空（首页旧列表面板）时保持原来的可折叠分组。
     */
    void renderSearchInto(LinearLayout container, LinearLayout tabHost, String keyword,
    List<PlatformApi.PlatformResult> results) {
        container.removeAllViews();
        if (tabHost != null) tabHost.removeAllViews();

        // 本地曲目顺手也搜一遍，没网的时候不至于整页空
        List<MusicTrack> localHits = filterTracks(host.allTracks, keyword);

        int total = localHits.size();
        for (PlatformApi.PlatformResult result : results) total += result.songs.size();

        if (total == 0) {
            boolean allFailed = true;
            StringBuilder reason = new StringBuilder();
            for (PlatformApi.PlatformResult result : results) {
                if (result.error == null) allFailed = false;
                else if (reason.length() == 0) reason.append(result.error);
            }
            container.addView(buildEmptyHint(host.getString(R.string.music_search_none, keyword)));
            container.addView(buildEmptyHint(allFailed && reason.length() > 0
                    ? host.getString(R.string.music_search_failed, reason.toString())
                    : host.getString(R.string.music_search_none_hint)));
            return;
        }

        List<SearchGroup> groups = new ArrayList<>();
        if (!localHits.isEmpty()) {
            groups.add(new SearchGroup(host.getString(R.string.music_search_group_local), localHits));
        }
        for (PlatformApi.PlatformResult result : results) {
            if (result.songs.isEmpty()) continue;
            groups.add(new SearchGroup(PlatformApi.displayName(result.platform), result.songs));
        }

        if (tabHost == null) {
            addResultCount(container, total);
            for (SearchGroup group : groups) {
                LinearLayout section = addSearchSection(container,
                        group.title + " · " + group.songs.size());
                addTrackSection(section, group.songs, keyword);
            }
            return;
        }

        host.searchGroups.clear();
        host.searchGroups.addAll(groups);
        host.pageSearchKeyword = keyword;
        for (int i = 0; i < host.searchGroups.size(); i++) {
            tabHost.addView(buildSearchGroupTab(i, host.searchGroups.get(i)));
        }
        selectSearchGroup(0);
    }

    View buildSearchGroupTab(final int index, SearchGroup group) {
        GlassChip tab = new GlassChip(host);
        tab.setText(host.getString(R.string.music_search_group_tab, group.title, group.songs.size()));
        tab.setSelected(index == host.searchGroupIndex);
        tab.setSingleLine(true);
        tab.setEllipsize(TextUtils.TruncateAt.END);
        tab.setGravity(Gravity.CENTER);
        tab.setTextSize(TypedValue.COMPLEX_UNIT_PX, host.getResources().getDimension(R.dimen.type_body));
        tab.setPadding(host.dp(14), host.dp(7), host.dp(14), host.dp(7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (index > 0) lp.leftMargin = host.dp(10);
        tab.setLayoutParams(lp);
        tab.setClickable(true);
        tab.setOnClickListener(v -> selectSearchGroup(index));
        return tab;
    }

    /** 切换来源 tab：选中态同步更新，列表只渲染当前分组 */
    void selectSearchGroup(int index) {
        if (host.searchGroups.isEmpty() || host.searchResultTabs == null) return;
        host.searchGroupIndex = Math.max(0, Math.min(index, host.searchGroups.size() - 1));
        for (int i = 0; i < host.searchResultTabs.getChildCount(); i++) {
            View child = host.searchResultTabs.getChildAt(i);
            boolean selected = i == host.searchGroupIndex;
            child.setSelected(selected);
            if (child instanceof TextView) {
                ((TextView) child).setTextColor(ThemeUtil.resolveColor(host,
                        selected ? R.color.ui_accent : R.color.ui_text_primary));
            }
        }
        if (host.searchResultTabScroll != null) host.searchResultTabScroll.setVisibility(View.VISIBLE);
        SearchGroup group = host.searchGroups.get(host.searchGroupIndex);
        host.searchResultList.removeAllViews();
        addResultCount(host.searchResultList, group.songs.size());
        addTrackSection(host.searchResultList, group.songs, host.pageSearchKeyword);
        View tab = host.searchResultTabs.getChildAt(host.searchGroupIndex);
        if (tab != null && host.searchResultTabScroll != null) {
            int target = tab.getLeft() + tab.getWidth() / 2 - host.searchResultTabScroll.getWidth() / 2;
            host.searchResultTabScroll.smoothScrollTo(Math.max(0, target), 0);
        }
    }

    void addResultCount(LinearLayout container, int total) {
        TextView count = new TextView(host);
        count.setText(host.getString(R.string.music_search_count, total));
        count.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_text_tertiary));
        count.setTextSize(TypedValue.COMPLEX_UNIT_PX, host.getResources().getDimension(R.dimen.ts_16));
        count.setPadding(host.dp(4), host.dp(4), 0, host.dp(6));
        container.addView(count);
    }

    List<MusicTrack> filterTracks(List<MusicTrack> source, String keyword) {
        List<MusicTrack> hits = new ArrayList<>();
        if (source == null || TextUtils.isEmpty(keyword)) return hits;
        String lower = keyword.toLowerCase(Locale.ROOT);
        for (MusicTrack track : source) {
            if (host.matches(track.title, lower) || host.matches(track.artist, lower)
                    || host.matches(track.album, lower)) hits.add(track);
        }
        return hits;
    }

    void addTrackSection(LinearLayout container, final List<MusicTrack> songs,
    String keyword) {
        for (int i = 0; i < songs.size(); i++) {
            final int index = i;
            View row = inflateTrackRow(container, songs.get(i), keyword);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    host.playCollection(songs, index);
                }
            });
            container.addView(row);
        }
    }

    /** 搜索结果按来源分组，来源标题可折叠/展开 */
    LinearLayout addSearchSection(LinearLayout container, String title) {
        View header = host.getLayoutInflater().inflate(R.layout.item_music_section_header,
                container, false);
        ((TextView) header.findViewById(R.id.tvSectionTitle)).setText(title);
        ImageView chevron = header.findViewById(R.id.btnSectionAction);
        chevron.setVisibility(View.VISIBLE);
        chevron.setImageResource(R.drawable.ic_music_collapse);
        chevron.setContentDescription(host.getString(R.string.music_search_group_collapse));
        header.setClickable(true);
        header.setFocusable(true);

        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        container.addView(header);
        container.addView(content);

        View.OnClickListener toggle = v -> {
            boolean collapse = content.getVisibility() == View.VISIBLE;
            content.setVisibility(collapse ? View.GONE : View.VISIBLE);
            chevron.setRotation(collapse ? 180f : 0f);
        };
        header.setOnClickListener(toggle);
        chevron.setOnClickListener(toggle);
        return content;
    }

    View inflateTrackRow(LinearLayout parent, MusicTrack track, String keyword) {
        View row = host.getLayoutInflater().inflate(R.layout.item_music_song_row, parent, false);
        MusicCoverView cover = row.findViewById(R.id.ivTrackCover);
        cover.setLabel(track.title);
        cover.setCornerRadiusDp(10);
        if (!TextUtils.isEmpty(track.cover)) cover.setCoverUrl(track.cover);
        ((TextView) row.findViewById(R.id.tvTrackTitle)).setText(highlight(track.title, keyword));
        ((TextView) row.findViewById(R.id.tvTrackArtist)).setText(highlight(track.artist, keyword));
        final ImageView fav = row.findViewById(R.id.btnTrackFav);
        host.lyricController.applyFavoriteIcon(fav, host.isFavorite(track));
        fav.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.collectionController.toggleFavorite(track);
                host.lyricController.applyFavoriteIcon(fav, host.isFavorite(track));
            }
        });
        // 收藏右侧：直接追加到当前播放队列，不打断正在播放的曲目
        ImageView addQueue = row.findViewById(R.id.btnTrackAddQueue);
        if (addQueue != null) {
            addQueue.setOnClickListener(v -> {
                host.queue.add(track);
                if (host.panelAdapter != null) host.panelAdapter.notifyDataSetChanged();
                host.toast(host.getString(R.string.music_panel_added));
            });
        }
        return row;
    }

    /** 命中片段标成强调色 + 加粗；没命中就原样返回，省一次对象分配 */
    CharSequence highlight(String text, String keyword) {
        if (TextUtils.isEmpty(text) || TextUtils.isEmpty(keyword)) return text;
        int index = text.toLowerCase(Locale.ROOT).indexOf(keyword.toLowerCase(Locale.ROOT));
        if (index < 0) return text;
        SpannableStringBuilder builder = new SpannableStringBuilder(text);
        int end = Math.min(text.length(), index + keyword.length());
        builder.setSpan(new ForegroundColorSpan(ThemeUtil.resolveColor(host, R.color.ui_accent)),
                index, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        builder.setSpan(new StyleSpan(Typeface.BOLD), index, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return builder;
    }

    void initSearchPage() {
        loadSearchHistory();
        host.historyEditButton.setOnClickListener(v -> {
            host.etPageSearch.setText("");
            host.historyEditMode = true;
            host.historyExpanded = true;
            buildSearchPage();
        });
        host.historyClearButton.setOnClickListener(v -> {
            host.searchHistory.clear();
            saveSearchHistory();
            buildSearchPage();
            host.toast(host.getString(R.string.music_search_history_cleared));
        });
        host.historyDoneButton.setOnClickListener(v -> {
            host.historyEditMode = false;
            host.historyExpanded = false;
            buildSearchPage();
        });
        host.historyExpandButton.setOnClickListener(v -> {
            host.historyExpanded = !host.historyExpanded;
            buildSearchPage();
        });
        host.findViewById(R.id.btnSearchCancel).setOnClickListener(v -> closeSearchPage());
        host.etPageSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                String keyword = e == null ? "" : e.toString().trim();
                if (TextUtils.isEmpty(keyword)) {
                    host.pageSearchHandler.removeCallbacksAndMessages(null);
                    host.pageSearchToken++;
                    clearSearchGroups();
                    showSearchResultBlock(false);
                    host.searchHistoryBlock.setVisibility(View.VISIBLE);
                    return;
                }
                host.searchHistoryBlock.setVisibility(View.GONE);
                showSearchResultBlock(true);
                schedulePageSearch(keyword);
            }
        });
        host.etPageSearch.setOnEditorActionListener((v, actionId, event) -> {
            commitPageSearch();
            return true;
        });
    }

    void openSearchPage(int scope, String playlistId, String keyword) {
        host.searchScope = scope;
        host.searchPlaylistId = playlistId == null ? "" : playlistId;
        host.searchOriginPage = host.currentPage;
        host.historyExpanded = false;
        host.historyEditMode = false;
        String text = keyword == null ? "" : keyword;
        host.etPageSearch.setText(text);
        host.etPageSearch.setHint(searchPageHint());
        if (!TextUtils.isEmpty(text)) host.etPageSearch.setSelection(text.length());
        hideKeyboard(host.etSearch);
        host.showPage(AudioPlayerActivity.PAGE_SEARCH, true);
        buildSearchPage();
        host.etPageSearch.post(() -> {
            host.etPageSearch.requestFocus();
            showKeyboard(host.etPageSearch);
            // 切页动画与窗口焦点稳定后再兜底一次，确保系统输入法稳定弹出
            host.etPageSearch.postDelayed(() -> {
                if (host.currentPage == AudioPlayerActivity.PAGE_SEARCH && host.etPageSearch.hasFocus()) {
                    showKeyboard(host.etPageSearch);
                }
            }, 120);
        });
    }

    String searchPageHint() {
        if (host.searchScope == AudioPlayerActivity.SEARCH_SCOPE_FAVORITE) {
            return host.getString(R.string.music_search_placeholder_favorite);
        }
        if (host.searchScope == AudioPlayerActivity.SEARCH_SCOPE_PLAYLIST) {
            CustomPlaylist playlist = host.collectionController.findCustomPlaylist(host.collectionController.loadCustomPlaylists(), host.searchPlaylistId);
            String name = playlist == null ? host.getString(R.string.music_title) : playlist.name;
            return host.getString(R.string.music_search_placeholder_scope, name);
        }
        if (host.searchScope == AudioPlayerActivity.SEARCH_SCOPE_COLLECTION) {
            return host.getString(R.string.music_search_placeholder_scope, host.collectionTitle);
        }
        return host.getString(R.string.music_search_placeholder);
    }

    void closeSearchPage() {
        host.pageSearchHandler.removeCallbacksAndMessages(null);
        host.pageSearchToken++;
        hideKeyboard(host.etPageSearch);
        host.showPage(host.searchOriginPage, true);
    }

    void commitPageSearch() {
        String keyword = host.etPageSearch.getText() == null
                ? "" : host.etPageSearch.getText().toString().trim();
        if (TextUtils.isEmpty(keyword)) return;
        addSearchHistory(keyword);
        hideKeyboard(host.etPageSearch);
        schedulePageSearch(keyword);
    }

    void schedulePageSearch(String keyword) {
        host.pageSearchHandler.removeCallbacksAndMessages(null);
        final int token = ++host.pageSearchToken;
        host.pageSearchKeyword = keyword;
        clearSearchGroups();
        host.searchResultList.removeAllViews();
        host.searchResultList.addView(buildLoadingHint());
        showSearchResultBlock(true);
        host.pageSearchHandler.postDelayed(() -> {
            if (token != host.pageSearchToken || host.currentPage != AudioPlayerActivity.PAGE_SEARCH) return;
            if (host.searchScope == AudioPlayerActivity.SEARCH_SCOPE_GLOBAL) runGlobalPageSearch(keyword, token);
            else runScopedPageSearch(keyword, token);
        }, 350);
    }

    /** 清掉上一次搜索的来源分组与 tab，避免新搜索加载期间残留旧标签 */
    void clearSearchGroups() {
        host.searchGroups.clear();
        host.searchGroupIndex = 0;
        if (host.searchResultTabs != null) host.searchResultTabs.removeAllViews();
        if (host.searchResultTabScroll != null) host.searchResultTabScroll.setVisibility(View.GONE);
    }

    void showSearchResultBlock(boolean show) {
        if (host.searchResultBlock != null) {
            host.searchResultBlock.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        if (host.searchResultTabScroll != null) {
            host.searchResultTabScroll.setVisibility(
                    show && !host.searchGroups.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    void runGlobalPageSearch(String keyword, int token) {
        List<String> platforms = host.browsePlatforms();
        if (platforms.isEmpty()) {
            host.searchResultList.removeAllViews();
            host.searchResultList.addView(buildEmptyHint(host.getString(R.string.music_search_no_source)));
            return;
        }
        PlatformApi.searchAll(platforms, keyword, new PlatformApi.AllCallback() {
            @Override
            public void onResult(List<PlatformApi.PlatformResult> results) {
                if (token != host.pageSearchToken || host.currentPage != AudioPlayerActivity.PAGE_SEARCH) return;
                renderSearchInto(host.searchResultList, host.searchResultTabs, keyword, results);
            }
        });
    }

    void runScopedPageSearch(String keyword, int token) {
        List<MusicTrack> source;
        if (host.searchScope == AudioPlayerActivity.SEARCH_SCOPE_FAVORITE) {
            source = host.collectionController.favoriteTracks();
        } else if (host.searchScope == AudioPlayerActivity.SEARCH_SCOPE_COLLECTION) {
            source = new ArrayList<>(host.collectionTracks);
        } else {
            CustomPlaylist playlist = host.collectionController.findCustomPlaylist(host.collectionController.loadCustomPlaylists(), host.searchPlaylistId);
            source = playlist == null ? new ArrayList<>() : new ArrayList<>(playlist.tracks);
        }
        List<MusicTrack> hits = filterTracks(source, keyword);
        if (token != host.pageSearchToken || host.currentPage != AudioPlayerActivity.PAGE_SEARCH) return;
        clearSearchGroups();
        host.searchResultList.removeAllViews();
        if (hits.isEmpty()) {
            host.searchResultList.addView(buildEmptyHint(host.getString(R.string.music_search_none, keyword)));
            host.searchResultList.addView(buildEmptyHint(host.getString(R.string.music_search_none_hint)));
            return;
        }
        addResultCount(host.searchResultList, hits.size());
        LinearLayout section = addSearchSection(host.searchResultList,
                host.getString(R.string.music_search_group_track));
        addTrackSection(section, hits, keyword);
    }

    void buildSearchPage() {
        boolean searching = !TextUtils.isEmpty(host.etPageSearch.getText());
        host.searchHistoryBlock.setVisibility(searching ? View.GONE : View.VISIBLE);
        if (!searching) clearSearchGroups();
        showSearchResultBlock(searching);
        if (searching) return;

        host.historyEditButton.setVisibility(host.historyEditMode ? View.GONE : View.VISIBLE);
        host.historyClearButton.setVisibility(host.historyEditMode ? View.VISIBLE : View.GONE);
        host.historyDoneButton.setVisibility(host.historyEditMode ? View.VISIBLE : View.GONE);

        host.historyCollapsedPanel.removeAllViews();
        host.historyExpandedPanel.removeAllViews();
        if (host.searchHistory.isEmpty()) {
            TextView empty = buildEmptyHint(host.getString(R.string.music_search_history_empty));
            empty.setPadding(0, host.dp(16), 0, host.dp(16));
            host.historyExpandedPanel.addView(empty);
            host.historyExpandedPanel.setVisibility(View.VISIBLE);
            host.historyCollapsedPanel.setVisibility(View.GONE);
            return;
        }

        int collapsed = Math.min(4, host.searchHistory.size());
        for (int i = 0; i < collapsed; i++) {
            host.historyCollapsedPanel.addView(buildHistoryChip(host.searchHistory.get(i), false));
        }
        boolean showExpand = !host.historyEditMode && host.searchHistory.size() > collapsed;
        host.historyExpandButton.setVisibility(showExpand ? View.VISIBLE : View.GONE);
        if (showExpand) host.historyCollapsedPanel.addView(host.historyExpandButton);
        host.historyCollapsedPanel.setVisibility(host.historyExpanded ? View.GONE : View.VISIBLE);

        LinearLayout row = null;
        for (int i = 0; i < host.searchHistory.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(host);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                host.historyExpandedPanel.addView(row);
            }
            row.addView(buildHistoryChip(host.searchHistory.get(i), host.historyEditMode));
        }
        host.historyExpandedPanel.setVisibility(host.historyExpanded ? View.VISIBLE : View.GONE);
    }

    TextView buildHistoryChip(final String word, boolean editMode) {
        GlassChip chip = new GlassChip(host);
        chip.setText(word);
        chip.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_text_primary));
        chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, host.getResources().getDimension(R.dimen.type_body));
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setMaxWidth(host.dp(260));
        int pad = host.dp(14);
        chip.setPadding(pad, 0, editMode ? host.dp(8) : pad, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, host.dp(36));
        lp.setMargins(0, 0, host.dp(10), host.dp(10));
        chip.setLayoutParams(lp);
        if (editMode) {
            chip.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_music_chip_delete, 0);
            chip.setCompoundDrawablePadding(host.dp(6));
            chip.setOnClickListener(v -> removeSearchHistory(word));
        } else {
            chip.setOnClickListener(v -> {
                host.etPageSearch.setText(word);
                commitPageSearch();
            });
        }
        return chip;
    }

    void removeSearchHistory(String word) {
        Iterator<String> iterator = host.searchHistory.iterator();
        while (iterator.hasNext()) {
            if (word.equals(iterator.next())) iterator.remove();
        }
        saveSearchHistory();
        buildSearchPage();
    }

    void loadSearchHistory() {
        host.searchHistory.clear();
        try {
            String raw = host.getSharedPreferences(AudioPlayerActivity.PREF_SEARCH_HISTORY, host.MODE_PRIVATE)
                    .getString("words", "");
            if (TextUtils.isEmpty(raw)) return;
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                String word = array.optString(i).trim();
                if (!TextUtils.isEmpty(word)) host.searchHistory.add(word);
            }
        } catch (Throwable ignored) {
        }
    }

    void saveSearchHistory() {
        try {
            JSONArray array = new JSONArray();
            for (String word : host.searchHistory) array.put(word);
            host.getSharedPreferences(AudioPlayerActivity.PREF_SEARCH_HISTORY, host.MODE_PRIVATE)
                    .edit().putString("words", array.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    void addSearchHistory(String word) {
        String value = word.trim();
        if (TextUtils.isEmpty(value)) return;
        Iterator<String> iterator = host.searchHistory.iterator();
        while (iterator.hasNext()) {
            if (value.equalsIgnoreCase(iterator.next())) iterator.remove();
        }
        host.searchHistory.add(0, value);
        if (host.searchHistory.size() > 20) {
            List<String> trimmed = new ArrayList<>(host.searchHistory.subList(0, 20));
            host.searchHistory.clear();
            host.searchHistory.addAll(trimmed);
        }
        saveSearchHistory();
    }

    TextView buildEmptyHint(String text) {
        TextView view = new TextView(host);
        view.setText(text);
        view.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_text_tertiary));
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, host.getResources().getDimension(R.dimen.ts_16));
        view.setGravity(Gravity.CENTER);
        view.setPadding(host.dp(8), host.dp(24), host.dp(8), host.dp(12));
        return view;
    }

    TextView buildLoadingHint() {
        TextView view = buildEmptyHint(host.getString(R.string.music_loading));
        view.setTextColor(ThemeUtil.resolveColor(host, R.color.ui_text_secondary));
        return view;
    }
    }
