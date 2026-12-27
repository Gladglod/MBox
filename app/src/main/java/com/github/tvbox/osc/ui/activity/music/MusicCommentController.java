package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.util.ThemeUtil;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.api.MusicComment;
import com.github.tvbox.osc.music.api.MusicCommentApi;
import com.github.tvbox.osc.music.api.PlatformApi;
import com.bumptech.glide.Glide;
import java.util.List;

/** 播放页歌曲评论抽屉；由 AudioPlayerActivity 持有，共享其播放器、页面路由与状态。 */
final class MusicCommentController {
    final AudioPlayerActivity host;

    MusicCommentController(AudioPlayerActivity host) {
        this.host = host;
    }

    /** 打开当前曲目的评论抽屉：默认「最热」，没有数据时自动回退到「最新」 */
    void showCommentSheet() {
        final MusicTrack track = host.currentTrack();
        if (track == null) {
            host.toast(host.getString(R.string.music_playlist_empty));
            return;
        }
        if (host.commentDialog != null && host.commentDialog.isShowing()) return;
        if (track.isLocal() || TextUtils.isEmpty(track.id)) {
            host.toast(host.getString(R.string.music_comment_empty));
            return;
        }
        host.commentTrack = track;
        host.commentKey = track.source + ":" + track.id;
        host.commentPlatform = track.source;
        host.commentSongId = track.id;
        host.commentMatchToken++;
        host.commentHot = true;
        host.commentAutoFallback = true;
        host.commentPage = 1;
        host.commentHasMore = true;
        host.commentLoading = false;
        host.commentFooterView = null;

        final Dialog dialog = host.showBottomSheet(R.layout.music_comment_sheet);
        host.commentDialog = dialog;
        host.commentList = dialog.findViewById(R.id.commentList);
        host.commentScroll = dialog.findViewById(R.id.commentScroll);
        host.tvCommentSong = dialog.findViewById(R.id.tvCommentSong);
        host.tvCommentSub = dialog.findViewById(R.id.tvCommentSub);
        host.btnCommentHot = dialog.findViewById(R.id.btnCommentHot);
        host.btnCommentNew = dialog.findViewById(R.id.btnCommentNew);
        host.tvCommentPlatform = dialog.findViewById(R.id.tvCommentPlatform);
        host.tvCommentSong.setText(track.title);
        host.tvCommentSub.setText(track.artist + " · " + PlatformApi.displayName(track.source));
        updatePlatformLabel();
        dialog.findViewById(R.id.commentScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnCommentClose).setOnClickListener(v -> dialog.dismiss());
        host.btnCommentHot.setOnClickListener(v -> switchCommentTab(true));
        host.btnCommentNew.setOnClickListener(v -> switchCommentTab(false));
        dialog.findViewById(R.id.btnCommentPlatform).setOnClickListener(v -> showPlatformDropdown(v));
        updateCommentTabs();
        host.commentScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                if (host.commentLoading || !host.commentHasMore || host.commentScroll == null) return;
                View child = host.commentScroll.getChildAt(0);
                if (child == null) return;
                int maxScroll = child.getHeight() - host.commentScroll.getHeight();
                if (maxScroll <= 0) return;
                if (scrollY >= maxScroll - host.dp(120)) loadCommentPage(false);
            }
        });
        dialog.setOnDismissListener(d -> {
            if (host.commentDialog == dialog) {
                host.commentDialog = null;
                host.commentList = null;
                host.commentScroll = null;
                host.tvCommentPlatform = null;
                host.commentFooterView = null;
                host.commentToken++;
                host.commentMatchToken++;
            }
        });
        loadCommentPage(true);
    }

    /** 抽屉开着时切歌：重置到第一页重新拉当前曲目的评论 */
    void reloadCommentSheet(MusicTrack track) {
        if (host.commentDialog == null || !host.commentDialog.isShowing()) return;
        if (track == null || track.isLocal() || TextUtils.isEmpty(track.id)) return;
        host.commentTrack = track;
        host.commentKey = track.source + ":" + track.id;
        host.commentPlatform = track.source;
        host.commentSongId = track.id;
        host.commentMatchToken++;
        host.commentHot = true;
        host.commentAutoFallback = true;
        host.commentPage = 1;
        host.commentHasMore = true;
        host.commentLoading = false;
        host.commentToken++;
        host.commentFooterView = null;
        if (host.tvCommentSong != null) host.tvCommentSong.setText(track.title);
        if (host.tvCommentSub != null) {
            host.tvCommentSub.setText(track.artist + " · " + PlatformApi.displayName(track.source));
        }
        updatePlatformLabel();
        updateCommentTabs();
        loadCommentPage(true);
    }

    void switchCommentTab(boolean hot) {
        if (host.commentHot == hot) return;
        host.commentHot = hot;
        host.commentAutoFallback = false;
        host.commentLoading = false;
        host.commentToken++;
        updateCommentTabs();
        loadCommentPage(true);
    }

    /** 纯文本「最热 | 最新」：选中态主题色加粗，未选中态次色，无胶囊底 */
    void updateCommentTabs() {
        if (host.btnCommentHot == null || host.btnCommentNew == null) return;
        int accent = ThemeUtil.resolveColor(host, R.color.ui_accent);
        int secondary = ThemeUtil.resolveColor(host, R.color.music_sheet_text_secondary);
        host.btnCommentHot.setTextColor(host.commentHot ? accent : secondary);
        host.btnCommentNew.setTextColor(host.commentHot ? secondary : accent);
        host.btnCommentHot.setTypeface(null, host.commentHot ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        host.btnCommentNew.setTypeface(null, host.commentHot ? android.graphics.Typeface.NORMAL : android.graphics.Typeface.BOLD);
    }

    void updatePlatformLabel() {
        if (host.tvCommentPlatform == null) return;
        host.tvCommentPlatform.setText(PlatformApi.displayName(host.commentPlatform));
    }

    /** 左侧平台下拉框：列出全部支持评论的平台，选中后按歌名跨平台匹配曲目再拉评论 */
    void showPlatformDropdown(View anchor) {
        final String[] platforms = {PlatformApi.KG, PlatformApi.KW, PlatformApi.TX, PlatformApi.WY, PlatformApi.MG};
        final String[] labels = new String[platforms.length];
        int selected = -1;
        for (int i = 0; i < platforms.length; i++) {
            labels[i] = PlatformApi.displayName(platforms[i]);
            if (platforms[i].equals(host.commentPlatform)) selected = i;
        }
        int screenWidth = host.getResources().getDisplayMetrics().widthPixels;
        int width = Math.max(Math.round(screenWidth / 3.2f), host.dp(132));
        int pad = host.dp(6);
        int itemHeight = host.dp(44);
        float corner = host.dp(14);

        FrameLayout panel = new FrameLayout(host);
        panel.setBackgroundResource(R.drawable.bg_dropdown_menu);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            panel.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), corner);
                }
            });
            panel.setClipToOutline(true);
        }
        panel.setPadding(pad, pad, pad, pad);
        LinearLayout menu = new LinearLayout(host);
        menu.setOrientation(LinearLayout.VERTICAL);
        int accent = ThemeUtil.resolveColor(host, R.color.ui_accent);
        int primary = ThemeUtil.resolveColor(host, R.color.ui_text_primary);
        final PopupWindow[] popupRef = new PopupWindow[1];
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(host.dp(14), 0, host.dp(14), 0);
            row.setMinimumHeight(itemHeight);
            row.setBackgroundResource(R.drawable.bg_dropdown_item);
            row.setClickable(true);
            TextView text = new TextView(host);
            text.setText(labels[i]);
            text.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    host.getResources().getDimensionPixelSize(R.dimen.ts_16));
            text.setTextColor(i == selected ? accent : primary);
            row.addView(text, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (i == selected) {
                TextView check = new TextView(host);
                check.setText("✓");
                check.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                        host.getResources().getDimensionPixelSize(R.dimen.ts_16));
                check.setTextColor(accent);
                row.addView(check, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            row.setOnClickListener(v -> {
                popupRef[0].dismiss();
                selectCommentPlatform(platforms[index]);
            });
            menu.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        panel.addView(menu);
        popupRef[0] = new PopupWindow(panel, width, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popupRef[0].setOutsideTouchable(true);
        popupRef[0].setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popupRef[0].setAnimationStyle(R.style.MineDropdownPopup);
        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        popupRef[0].showAtLocation(anchor, Gravity.TOP | Gravity.START, loc[0], loc[1] + anchor.getHeight() + host.dp(4));
    }

    /** 切换评论平台：非当前平台先按歌名+歌手搜索匹配出对应平台歌曲 ID，再拉该平台评论 */
    void selectCommentPlatform(final String platform) {
        final MusicTrack track = host.commentTrack;
        if (track == null || platform == null || platform.equals(host.commentPlatform)) return;
        host.commentPlatform = platform;
        host.commentMatchToken++;
        final int token = host.commentMatchToken;
        updatePlatformLabel();
        if (host.tvCommentSub != null) {
            host.tvCommentSub.setText(track.artist + " · " + PlatformApi.displayName(platform));
        }
        host.commentAutoFallback = true;
        if (platform.equals(track.source)) {
            host.commentSongId = track.id;
            loadCommentPage(true);
            return;
        }
        host.commentLoading = true;
        host.commentToken++;
        if (host.commentList != null) {
            host.commentList.removeAllViews();
            host.commentList.addView(buildCommentHint(host.getString(R.string.music_comment_loading)));
        }
        final String keyword = TextUtils.isEmpty(track.title) ? "" : track.title;
        PlatformApi.search(platform, keyword, 1, new PlatformApi.SongCallback() {
            @Override
            public void onResult(List<MusicTrack> songs) {
                if (token != host.commentMatchToken || host.commentDialog == null
                        || !host.commentDialog.isShowing()) return;
                MusicTrack matched = PlatformApi.pickSameSong(songs, track.title, track.artist);
                if (matched == null && songs != null && !songs.isEmpty()) matched = songs.get(0);
                if (matched == null || TextUtils.isEmpty(matched.id)) {
                    host.commentLoading = false;
                    if (host.commentList != null) {
                        host.commentList.removeAllViews();
                        host.commentList.addView(buildCommentHint(
                                host.getString(R.string.music_comment_empty)));
                    }
                    return;
                }
                host.commentSongId = matched.id;
                loadCommentPage(true);
            }

            @Override
            public void onError(String message) {
                if (token != host.commentMatchToken || host.commentDialog == null
                        || !host.commentDialog.isShowing()) return;
                host.commentLoading = false;
                if (host.commentList != null) {
                    host.commentList.removeAllViews();
                    host.commentList.addView(buildCommentRetry(
                            host.getString(R.string.music_comment_failed, message == null ? "" : message)));
                }
            }
        });
    }

    void loadCommentPage(final boolean reset) {
        if (host.commentDialog == null || !host.commentDialog.isShowing()) return;
        if (host.commentList == null) return;
        final MusicTrack track = host.commentTrack;
        if (track == null || TextUtils.isEmpty(host.commentSongId)) return;
        if (!reset && (host.commentLoading || !host.commentHasMore)) return;
        if (reset) {
            host.commentLoading = false;
            host.commentPage = 1;
            host.commentHasMore = true;
            host.commentToken++;
            host.commentFooterView = null;
            host.commentList.removeAllViews();
            host.commentList.addView(buildCommentHint(host.getString(R.string.music_comment_loading)));
        }
        host.commentLoading = true;
        final int token = ++host.commentToken;
        final int page = host.commentPage;
        final boolean hot = host.commentHot;
        final String platform = host.commentPlatform;
        final String songId = host.commentSongId;
        MusicCommentApi.comments(platform, songId, page, hot,
                new MusicCommentApi.CommentCallback() {
                    @Override
                    public void onResult(MusicCommentApi.CommentPage result) {
                        if (token != host.commentToken || host.commentDialog == null
                                || !host.commentDialog.isShowing() || host.commentList == null) return;
                        host.commentLoading = false;
                        removeCommentFooter();
                        if (reset) host.commentList.removeAllViews();
                        if (result.total > 0 && host.tvCommentSub != null) {
                            host.tvCommentSub.setText(track.artist + " · "
                                    + PlatformApi.displayName(platform) + " · "
                                    + host.getString(R.string.music_comment_count, result.total));
                        }
                        if (result.comments.isEmpty()) {
                            if (reset && hot && host.commentAutoFallback) {
                                host.commentAutoFallback = false;
                                host.commentHot = false;
                                updateCommentTabs();
                                loadCommentPage(true);
                                return;
                            }
                            host.commentHasMore = false;
                            if (reset) {
                                host.commentList.addView(buildCommentHint(
                                        host.getString(R.string.music_comment_empty)));
                            } else {
                                addCommentFooter(host.getString(R.string.music_comment_no_more));
                            }
                            return;
                        }
                        host.commentAutoFallback = false;
                        for (MusicComment comment : result.comments) addCommentItem(comment);
                        host.commentPage = page + 1;
                        host.commentHasMore = page < result.maxPage;
                        addCommentFooter(host.getString(host.commentHasMore
                                ? R.string.music_comment_more_hint
                                : R.string.music_comment_no_more));
                    }

                    @Override
                    public void onError(String message) {
                        if (token != host.commentToken || host.commentDialog == null
                                || !host.commentDialog.isShowing() || host.commentList == null) return;
                        host.commentLoading = false;
                        removeCommentFooter();
                        if (reset && hot && host.commentAutoFallback) {
                            host.commentAutoFallback = false;
                            host.commentHot = false;
                            updateCommentTabs();
                            loadCommentPage(true);
                            return;
                        }
                        if (reset) {
                            host.commentList.removeAllViews();
                            host.commentList.addView(buildCommentRetry(
                                    host.getString(R.string.music_comment_failed, message)));
                        } else {
                            host.commentHasMore = false;
                            addCommentFooter(host.getString(R.string.music_comment_failed, message));
                        }
                    }
                });
    }

    void addCommentItem(final MusicComment comment) {
        if (host.commentList == null || comment == null) return;
        View row = host.getLayoutInflater().inflate(R.layout.item_music_comment, host.commentList, false);
        ImageView avatar = row.findViewById(R.id.ivCommentAvatar);
        if (!TextUtils.isEmpty(comment.avatar)) {
            avatar.clearColorFilter();
            Glide.with(host).load(comment.avatar).circleCrop()
                    .placeholder(R.drawable.ic_music_artist)
                    .error(R.drawable.ic_music_artist)
                    .into(avatar);
        } else {
            avatar.setImageResource(R.drawable.ic_music_artist);
            avatar.setColorFilter(ThemeUtil.resolveColor(host, R.color.music_sheet_text_tertiary));
        }
        TextView tvUser = row.findViewById(R.id.tvCommentUser);
        tvUser.setText(TextUtils.isEmpty(comment.userName)
                ? host.getString(R.string.music_comment_unknown_user) : comment.userName);
        TextView tvLike = row.findViewById(R.id.tvCommentLike);
        if (comment.likedCount > 0) {
            tvLike.setText(host.getString(R.string.music_comment_like, comment.likedCount));
            tvLike.setVisibility(View.VISIBLE);
        } else {
            tvLike.setVisibility(View.GONE);
        }
        TextView tvText = row.findViewById(R.id.tvCommentText);
        tvText.setText(comment.text == null ? "" : comment.text);
        TextView tvReplies = row.findViewById(R.id.tvCommentReplies);
        if (comment.replies != null && !comment.replies.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            int max = Math.min(comment.replies.size(), 2);
            for (int i = 0; i < max; i++) {
                MusicComment reply = comment.replies.get(i);
                if (reply == null) continue;
                if (sb.length() > 0) sb.append("\n");
                sb.append(TextUtils.isEmpty(reply.userName)
                        ? host.getString(R.string.music_comment_unknown_user) : reply.userName);
                sb.append("：").append(reply.text == null ? "" : reply.text);
            }
            int totalReplies = Math.max(comment.replies.size(), comment.replyNum);
            if (totalReplies > max) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(host.getString(R.string.music_comment_reply_count, totalReplies));
            }
            if (sb.length() > 0) {
                tvReplies.setText(sb.toString());
                tvReplies.setVisibility(View.VISIBLE);
            }
        }
        TextView tvTime = row.findViewById(R.id.tvCommentTime);
        StringBuilder time = new StringBuilder();
        if (!TextUtils.isEmpty(comment.timeStr)) time.append(comment.timeStr);
        if (!TextUtils.isEmpty(comment.location)) {
            if (time.length() > 0) time.append(" · ");
            time.append(comment.location);
        }
        if (time.length() > 0) {
            tvTime.setText(time.toString());
            tvTime.setVisibility(View.VISIBLE);
        } else {
            tvTime.setVisibility(View.GONE);
        }
        host.commentList.addView(row);
    }

    TextView buildCommentHint(String text) {
        TextView view = new TextView(host);
        view.setText(text);
        view.setTextColor(ThemeUtil.resolveColor(host, R.color.music_sheet_text_tertiary));
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, host.getResources().getDimension(R.dimen.ts_16));
        view.setGravity(Gravity.CENTER);
        view.setPadding(host.dp(8), host.dp(20), host.dp(8), host.dp(20));
        return view;
    }

    View buildCommentRetry(String text) {
        TextView view = buildCommentHint(text + "\n" + host.getString(R.string.music_comment_retry));
        view.setClickable(true);
        view.setOnClickListener(v -> loadCommentPage(true));
        return view;
    }

    void addCommentFooter(String text) {
        removeCommentFooter();
        if (host.commentList == null) return;
        TextView footer = buildCommentHint(text);
        footer.setPadding(host.dp(8), host.dp(12), host.dp(8), host.dp(12));
        host.commentFooterView = footer;
        host.commentList.addView(footer);
    }

    void removeCommentFooter() {
        if (host.commentFooterView != null && host.commentList != null) {
            host.commentList.removeView(host.commentFooterView);
        }
        host.commentFooterView = null;
    }
    }
