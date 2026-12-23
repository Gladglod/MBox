package com.github.tvbox.osc.ui.adapter;


import com.github.tvbox.osc.util.ThemeUtil;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicTrack;
import com.github.tvbox.osc.ui.widget.PlayingBarsView;

import java.util.List;
import java.util.Locale;

/**
 * 音频播放页的歌单列表。
 * 只负责展示和点击，不持有播放器。
 */
public class MusicPlaylistAdapter extends RecyclerView.Adapter<MusicPlaylistAdapter.ViewHolder> {
    public interface OnTrackClickListener {
        void onTrackClick(int position);
    }

    private final List<MusicTrack> data;
    private final OnTrackClickListener listener;
    private int currentIndex = -1;
    private boolean playing;

    public MusicPlaylistAdapter(List<MusicTrack> data, OnTrackClickListener listener) {
        this.data = data;
        this.listener = listener;
    }

    public void setCurrentIndex(int index) {
        int old = currentIndex;
        currentIndex = index;
        if (old >= 0) notifyItemChanged(old);
        if (index >= 0) notifyItemChanged(index);
    }

    /** 播放/暂停状态变化：正在播放的那一行在跳动与静止之间切换 */
    public void setPlaying(boolean playing) {
        if (this.playing == playing) return;
        this.playing = playing;
        if (currentIndex >= 0) notifyItemChanged(currentIndex);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_audio_track, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
        final MusicTrack track = data.get(position);
        boolean isCurrent = position == currentIndex;
        holder.tvIndex.setText(String.format(Locale.CHINA, "%02d", position + 1));
        holder.tvTitle.setText(track.title);
        holder.tvArtist.setText(track.artist);
        // 在线曲目不再挂「LX 演示曲」标签，只有本地导入的才标一下
        if (track.isLocal()) {
            holder.tvTag.setVisibility(View.VISIBLE);
            holder.tvTag.setText(R.string.audio_local_track);
        } else {
            holder.tvTag.setVisibility(View.GONE);
        }
        // 正在播放的那首用跳动图标顶掉序号
        holder.tvIndex.setVisibility(isCurrent ? View.INVISIBLE : View.VISIBLE);
        holder.bars.setVisibility(isCurrent ? View.VISIBLE : View.GONE);
        holder.bars.setAnimating(isCurrent && playing);
        holder.itemView.setSelected(isCurrent);
        holder.tvTitle.setTextColor(ThemeUtil.resolveColor(holder.itemView.getContext(),
                isCurrent ? R.color.ui_accent : R.color.ui_text_primary));
        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int index = holder.getAdapterPosition();
                if (index != RecyclerView.NO_POSITION && listener != null) listener.onTrackClick(index);
            }
        });
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        super.onViewRecycled(holder);
        holder.bars.setAnimating(false);
    }

    @Override
    public int getItemCount() {
        return data == null ? 0 : data.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvIndex;
        final TextView tvTitle;
        final TextView tvArtist;
        final TextView tvTag;
        final PlayingBarsView bars;

        ViewHolder(View itemView) {
            super(itemView);
            tvIndex = itemView.findViewById(R.id.tvTrackIndex);
            tvTitle = itemView.findViewById(R.id.tvTrackTitle);
            tvArtist = itemView.findViewById(R.id.tvTrackArtist);
            tvTag = itemView.findViewById(R.id.tvTrackTag);
            bars = itemView.findViewById(R.id.ivTrackPlaying);
        }
    }
}
