package com.github.tvbox.osc.ui.dialog;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.github.tvbox.osc.R;

/**
 * 音乐模块统一确认弹窗：玻璃卡片样式，替代系统 android.app.AlertDialog。
 */
public class MusicConfirmDialog extends BaseDialog {
    public MusicConfirmDialog(@NonNull Context context, String title, String message,
                              String confirmText, final Runnable onConfirm) {
        super(context, R.style.CustomDialogStyleDim);
        setContentView(R.layout.dialog_music_confirm);
        applyDialogInsetsToView(findViewById(R.id.dialogContent), false);
        setCanceledOnTouchOutside(true);

        ((TextView) findViewById(R.id.tvMusicConfirmTitle)).setText(title);
        ((TextView) findViewById(R.id.tvMusicConfirmMessage)).setText(message);
        if (confirmText != null) {
            ((TextView) findViewById(R.id.btnMusicConfirmOk)).setText(confirmText);
        }
        findViewById(R.id.btnMusicConfirmCancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        findViewById(R.id.btnMusicConfirmOk).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
                if (onConfirm != null) onConfirm.run();
            }
        });
    }
}
