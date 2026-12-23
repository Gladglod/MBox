package com.github.tvbox.osc.ui.dialog;

import android.content.Context;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.NonNull;

import com.github.tvbox.osc.R;
import com.github.tvbox.osc.util.FastClickCheckUtil;
import com.github.tvbox.osc.util.GlassTip;
import com.github.tvbox.osc.util.StartupSectionStore;

/**
 * 长按 video / music 艺术字弹出：选择软件启动后进入的板块。
 *
 * <p>紧凑玻璃卡：一行两个图标胶囊，点一下即选中并关闭；点蒙层取消。
 * 切换结果用玻璃胶囊提示，不用系统 Toast。</p>
 */
public class StartupSectionDialog extends BaseDialog {

    /** 弹出启动板块选择框（两个板块长按入口共用） */
    public static void show(Context context) {
        if (context == null) return;
        new StartupSectionDialog(context).show();
    }

    public StartupSectionDialog(@NonNull Context context) {
        super(context);
        setContentView(R.layout.dialog_startup_section);
        applyDialogInsetsToView(findViewById(R.id.dialogContent), false);
        setCanceledOnTouchOutside(true);
        // 窗口铺满全屏，蒙层才能盖住整个页面（floating 窗口默认按内容收缩）
        Window window = getWindow();
        if (window != null) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.MATCH_PARENT;
            window.setAttributes(lp);
        }

        // 当前项高亮：选中 = 强调描边，未选中 = 普通玻璃底
        applySelection(StartupSectionStore.isMusic());

        View btnVideo = findViewById(R.id.btnVideo);
        View btnMusic = findViewById(R.id.btnMusic);
        btnVideo.setOnClickListener(v -> pick(v, StartupSectionStore.VIDEO));
        btnMusic.setOnClickListener(v -> pick(v, StartupSectionStore.MUSIC));
        // 蒙层点击 = 关闭（根布局铺满窗口，系统的「点外关闭」不再触发）
        findViewById(R.id.scrim).setOnClickListener(v -> dismiss());
    }

    private void pick(View view, String section) {
        FastClickCheckUtil.check(view);
        StartupSectionStore.save(section);
        dismiss();
        String label = getContext().getString(StartupSectionStore.MUSIC.equals(section)
                ? R.string.startup_section_music : R.string.startup_section_video);
        GlassTip.show(getContext(), getContext().getString(R.string.startup_section_saved, label));
    }

    /** 选中项用强调描边 + 强调色图标/文字，未选中项是普通玻璃底 + 主色图标/文字 */
    private void applySelection(boolean music) {
        View btnVideo = findViewById(R.id.btnVideo);
        View btnMusic = findViewById(R.id.btnMusic);
        btnVideo.setBackgroundResource(music ? R.drawable.bg_glass_chip : R.drawable.bg_chip_selected);
        btnMusic.setBackgroundResource(music ? R.drawable.bg_chip_selected : R.drawable.bg_glass_chip);
        // drama_chip_text 是按自身 selected 状态变色的选择器，逐个 View 设置才生效
        setSelected(R.id.ivVideoIcon, !music);
        setSelected(R.id.tvVideoLabel, !music);
        setSelected(R.id.ivMusicIcon, music);
        setSelected(R.id.tvMusicLabel, music);
    }

    private void setSelected(int id, boolean selected) {
        View v = findViewById(id);
        if (v != null) v.setSelected(selected);
    }
}
