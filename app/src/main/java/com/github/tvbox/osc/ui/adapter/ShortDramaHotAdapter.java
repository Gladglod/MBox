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
 * 短剧页「热门推荐」横滑 TOP3。
 *
 * <p>序号就是数据位置 + 1，用强调色圆形角标压在海报左上角；图片加载策略同
 * {@link ShortDramaAdapter}。</p>
 */
public class ShortDramaHotAdapter extends BaseQuickAdapter<Movie.Video, BaseViewHolder> {

    public ShortDramaHotAdapter() {
        super(R.layout.item_short_drama_hot, new ArrayList<Movie.Video>());
    }

    @Override
    protected void convert(BaseViewHolder helper, Movie.Video item) {
        if (item == null) return;
        helper.setText(R.id.tvRank, String.valueOf(helper.getLayoutPosition() + 1));
        helper.setText(R.id.tvName, item.name);
        if (TextUtils.isEmpty(item.note)) {
            helper.setVisible(R.id.tvNote, false);
        } else {
            helper.setVisible(R.id.tvNote, true);
            helper.setText(R.id.tvNote, item.note);
        }
        ImageView ivThumb = helper.getView(R.id.ivThumb);
        if (ivThumb != null) {
            String pic = item.pic == null ? "" : item.pic.trim();
            if (!pic.equals(ivThumb.getTag())) {
                ivThumb.setTag(pic);
                if (TextUtils.isEmpty(pic)) {
                    ivThumb.setImageDrawable(ImgUtil.createTextDrawable(item.name));
                } else if (ImgUtil.isBase64Image(pic)) {
                    ivThumb.setImageBitmap(ImgUtil.decodeBase64ToBitmap(pic));
                } else {
                    ImgUtil.load(pic, ivThumb, 0, 0, 0, item.name);
                }
            }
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
