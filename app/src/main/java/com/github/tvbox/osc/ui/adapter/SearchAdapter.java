package com.github.tvbox.osc.ui.adapter;

import android.text.TextUtils;
import android.widget.ImageView;

import com.chad.library.adapter.base.BaseQuickAdapter;
import com.chad.library.adapter.base.BaseViewHolder;
import com.github.tvbox.osc.R;
import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.bean.Movie;
import com.github.tvbox.osc.bean.SourceBean;
import com.github.tvbox.osc.util.ImgUtil;

import java.util.ArrayList;

import me.jessyan.autosize.utils.AutoSizeUtils;

public class SearchAdapter extends BaseQuickAdapter<Movie.Video, BaseViewHolder> {

    public SearchAdapter() {
        super(R.layout.item_search_lite, new ArrayList<>());
    }

    @Override
    protected void convert(BaseViewHolder helper, Movie.Video item) {
        // 精简视图：海报缩略图 + 片名 + 来源胶囊 + 备注
        helper.setText(R.id.tvName, item.name);
        SourceBean source = ApiConfig.get().getSource(item.sourceKey);
        String sourceName = source == null || source.getName() == null ? "" : source.getName();
        helper.setText(R.id.tvSite, sourceName);
        helper.setGone(R.id.tvSite, TextUtils.isEmpty(sourceName));
        boolean hasNote = !TextUtils.isEmpty(item.note);
        helper.setText(R.id.tvNote, hasNote ? item.note : "");
        helper.setGone(R.id.tvNote, !hasNote);
        bindThumb(helper, item);
    }

    private void bindThumb(BaseViewHolder helper, Movie.Video item) {
        ImageView ivThumb = helper.getView(R.id.ivThumb);
        if (!TextUtils.isEmpty(item.pic)) {
            // 宽高传 0：按 ImageView 实际尺寸解码。原来传的是 180dp×240dp 的设计稿尺寸，
            // 经 AutoSize 放大后是 540×720，比实际缩略图大得多，解码慢、缓存命中率低。
            ImgUtil.load(item.pic, ivThumb, AutoSizeUtils.mm2px(mContext, 10), 0, 0, item.name);
        } else {
            ivThumb.setImageDrawable(ImgUtil.createTextDrawable(item.name));
        }
    }
}
