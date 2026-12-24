package com.github.tvbox.osc.ui.adapter;

import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.bean.Movie;
import com.github.tvbox.osc.ui.widget.GlassSurface;
import com.github.tvbox.osc.util.ImgUtil;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 聚合搜索里每个来源分组下的横滑影片卡片。
 *
 * <p>海报角标直接读 XML 里的 note：纯数字当评分（★8.3），「共40集」这类抽数字当集数。
 * 图片按 ImageView 实测尺寸解码，用 tag 避免滚动时重复请求，回收时断开 bitmap 引用。</p>
 */
public class SearchResultCardAdapter extends BaseQuickAdapter<Movie.Video, BaseViewHolder> {

    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");

    public SearchResultCardAdapter() {
        this(R.layout.item_search_result_card);
    }

    /** layoutRes 允许同一套角标逻辑用于分组横滑卡片与来源结果页的三列网格卡片 */
    public SearchResultCardAdapter(int layoutRes) {
        super(layoutRes, new ArrayList<Movie.Video>());
    }

    @Override
    protected void convert(BaseViewHolder helper, Movie.Video item) {
        if (item == null) return;
        TextView tvNote = helper.getView(R.id.tvNote);
        if (tvNote != null) {
            // 列表行布局：根容器套玻璃行背景，并展示备注（网格/横滑卡片无 tvNote，不受影响）
            helper.itemView.setBackground(GlassSurface.listRow(mContext, false));
            String noteText = item.note == null ? "" : item.note.trim();
            tvNote.setVisibility(TextUtils.isEmpty(noteText) ? View.GONE : View.VISIBLE);
            tvNote.setText(noteText);
        }
        helper.setText(R.id.tvName, item.name);
        if (item.year > 0) {
            helper.setVisible(R.id.tvYear, true);
            helper.setText(R.id.tvYear, String.valueOf(item.year));
        } else {
            helper.setVisible(R.id.tvYear, false);
        }

        String note = item.note == null ? "" : item.note.trim();
        Matcher matcher = NUMBER.matcher(note);
        if (note.matches("\\d+(?:\\.\\d+)?")) {
            helper.setVisible(R.id.tvRating, true);
            helper.setText(R.id.tvRating, "★ " + note);
            helper.setVisible(R.id.tvEpisode, false);
        } else if (note.contains("集") && matcher.find()) {
            helper.setVisible(R.id.tvEpisode, true);
            helper.setText(R.id.tvEpisode, matcher.group() + "集");
            helper.setVisible(R.id.tvRating, false);
        } else {
            helper.setVisible(R.id.tvRating, false);
            helper.setVisible(R.id.tvEpisode, false);
        }

        ImageView ivThumb = helper.getView(R.id.ivThumb);
        if (ivThumb == null) return;
        String pic = item.pic == null ? "" : item.pic.trim();
        if (pic.equals(ivThumb.getTag())) return;
        ivThumb.setTag(pic);
        if (TextUtils.isEmpty(pic)) {
            ivThumb.setImageDrawable(ImgUtil.createTextDrawable(item.name));
        } else if (ImgUtil.isBase64Image(pic)) {
            ivThumb.setImageBitmap(ImgUtil.decodeBase64ToBitmap(pic));
        } else {
            ImgUtil.load(pic, ivThumb, 0, 0, 0, item.name);
        }
    }

    @Override
    public void onViewRecycled(@NonNull BaseViewHolder holder) {
        super.onViewRecycled(holder);
        ImageView ivThumb = holder.getView(R.id.ivThumb);
        if (ivThumb != null) {
            ivThumb.setImageDrawable(null);
            ivThumb.setTag(null);
        }
    }
}
