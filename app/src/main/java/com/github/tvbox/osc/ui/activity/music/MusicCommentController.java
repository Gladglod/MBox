package com.github.tvbox.osc.ui.activity.music;

import com.github.tvbox.osc.util.ThemeUtil;
import android.app.Dialog;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.music.api.MusicComment;
import com.github.tvbox.osc.music.api.MusicCommentApi;
import com.github.tvbox.osc.music.api.PlatformApi;
import com.github.tvbox.osc.ui.widget.GlassSurface;
import com.bumptech.glide.Glide;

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
        host.tvCommentSong.setText(track.title);
        host.tvCommentSub.setText(track.artist + " · " + PlatformApi.displayName(track.source));
        dialog.findViewById(R.id.commentScrim).setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.btnCommentClose).setOnClickListener(v -> dialog.dismiss());
        host.btnCommentHot.setOnClickListener(v -> switchCommentTab(true));
        host.btnCommentNew.setOnClickListener(v -> switchCommentTab(false));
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
                host.commentFooterView = null;
                host.commentToken++;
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

    void updateCommentTabs() {
        if (host.btnCommentHot == null || host.btnCommentNew == null) return;
        int primary = ThemeUtil.resolveColor(host, R.color.music_sheet_text_primary);
        int secondary = ThemeUtil.resolveColor(host, R.color.music_sheet_text_secondary);
        host.btnCommentHot.setBackground(GlassSurface.chip(host, host.commentHot));
        host.btnCommentNew.setBackground(GlassSurface.chip(host, !host.commentHot));
        host.btnCommentHot.setTextColor(host.commentHot ? primary : secondary);
        host.btnCommentNew.setTextColor(host.commentHot ? secondary : primary);
    }

    void loadCommentPage(final boolean reset) {
        if (host.commentDialog == null || !host.commentDialog.isShowing()) return;
        if (host.commentList == null) return;
        final MusicTrack track = host.commentTrack;
        if (track == null || TextUtils.isEmpty(track.id)) return;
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
        MusicCommentApi.comments(track.source, track.id, page, hot,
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
                                    + PlatformApi.displayName(track.source) + " · "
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
