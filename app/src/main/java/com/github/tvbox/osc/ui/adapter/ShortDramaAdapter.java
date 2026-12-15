package com.github.tvbox.osc.ui.adapter;

import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.bean.Movie;
import com.github.tvbox.osc.util.ImgUtil;

import java.util.ArrayList;

/**
 * 短剧页双列海报网格。
 *
 * <p>没有复用 {@link GridAdapter}：短剧海报是竖版（2:3 左右），item 结构与首页的
 * {@code item_grid} 也不同（没有年份 / 地区角标，备注压在海报左下角）。图片加载策略
 * 与 GridAdapter 保持一致：不传 override 尺寸，交给 Glide 按 ImageView 实测宽高解码；
 * 用 tag 记住当前图避免滚动时重复请求；回收时断开 bitmap 引用。</p>
 */
public class ShortDramaAdapter extends BaseQuickAdapter<Movie.Video, BaseViewHolder> {

    public ShortDramaAdapter() {
        super(R.layout.item_short_drama_card, new ArrayList<Movie.Video>());
    }

    @Override
    protected void convert(BaseViewHolder helper, Movie.Video item) {
        if (item == null) return;
        helper.setText(R.id.tvName, item.name);
        if (TextUtils.isEmpty(item.note)) {
            helper.setVisible(R.id.tvNote, false);
        } else {
            helper.setVisible(R.id.tvNote, true);
            helper.setText(R.id.tvNote, item.note);
        }
        bindImage((ImageView) helper.getView(R.id.ivThumb), item);
    }

    private void bindImage(ImageView ivThumb, Movie.Video item) {
        if (ivThumb == null) return;
        String pic = item.pic == null ? "" : item.pic.trim();
        if (pic.equals(ivThumb.getTag())) return;
        ivThumb.setTag(pic);
        if (TextUtils.isEmpty(pic)) {
            ivThumb.setImageDrawable(ImgUtil.createTextDrawable(item.name));
        } else if (ImgUtil.isBase64Image(pic)) {
            ivThumb.setImageBitmap(ImgUtil.decodeBase64ToBitmap(pic));
        } else {
            // 圆角由 posterFrame 的 clipToOutline 负责；宽高传 0 让 Glide 按实测尺寸解码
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
