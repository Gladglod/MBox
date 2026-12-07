package com.github.tvbox.osc.ui.adapter;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.music.MusicPlaylist;

import java.util.ArrayList;
import java.util.List;

/**
 * 音乐首页的歌单卡片网格。
 */
public class MusicPlaylistCardAdapter extends RecyclerView.Adapter<MusicPlaylistCardAdapter.ViewHolder> {
    public interface OnPlaylistClickListener {
        void onPlaylistClick(MusicPlaylist playlist);
    }

    private final List<MusicPlaylist> data = new ArrayList<>();
    private final OnPlaylistClickListener listener;

    public MusicPlaylistCardAdapter(OnPlaylistClickListener listener) {
        this.listener = listener;
    }

    public void setData(List<MusicPlaylist> playlists) {
        data.clear();
        if (playlists != null) data.addAll(playlists);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_music_playlist, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
        final MusicPlaylist playlist = data.get(position);
        holder.tvName.setText(playlist.name);
        holder.tvSub.setText(playlist.subtitle);
        holder.itemView.setBackgroundTintList(ColorStateList.valueOf(playlist.color));
        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onPlaylistClick(playlist);
            }
        });
        holder.itemView.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                v.animate().cancel();
                v.animate()
                        .scaleX(hasFocus ? 1.04f : 1f)
                        .scaleY(hasFocus ? 1.04f : 1f)
                        .setDuration(150)
                        .start();
            }
        });
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvName;
        final TextView tvSub;

        ViewHolder(View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvPlaylistName);
            tvSub = itemView.findViewById(R.id.tvPlaylistSub);
        }
    }
}
