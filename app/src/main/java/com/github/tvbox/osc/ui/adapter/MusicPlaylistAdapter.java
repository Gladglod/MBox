package com.github.tvbox.osc.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicTrack;

import java.util.List;
import java.util.Locale;

/**
 * 音频播放页的歌单列表（测试版）。
 * 只负责展示和点击，不持有播放器。
 */
public class MusicPlaylistAdapter extends RecyclerView.Adapter<MusicPlaylistAdapter.ViewHolder> {
    public interface OnTrackClickListener {
        void onTrackClick(int position);
    }

    private final List<MusicTrack> data;
    private final OnTrackClickListener listener;
    private int currentIndex = -1;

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

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_audio_track, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
        final MusicTrack track = data.get(position);
        holder.tvIndex.setText(String.format(Locale.CHINA, "%02d", position + 1));
        holder.tvTitle.setText(track.title);
        holder.tvArtist.setText(track.artist);
        holder.tvTag.setText(track.isLocal() ? R.string.audio_local_track : R.string.audio_demo_track);
        holder.itemView.setSelected(position == currentIndex);
        holder.tvTitle.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                position == currentIndex ? R.color.ui_accent : R.color.ui_text_primary));
        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int index = holder.getAdapterPosition();
                if (index != RecyclerView.NO_POSITION && listener != null) listener.onTrackClick(index);
            }
        });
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

        ViewHolder(View itemView) {
            super(itemView);
            tvIndex = itemView.findViewById(R.id.tvTrackIndex);
            tvTitle = itemView.findViewById(R.id.tvTrackTitle);
            tvArtist = itemView.findViewById(R.id.tvTrackArtist);
            tvTag = itemView.findViewById(R.id.tvTrackTag);
        }
    }
}
