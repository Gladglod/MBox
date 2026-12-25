package com.github.tvbox.osc.ui.dialog;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;

import androidx.annotation.NonNull;

import com.github.tvbox.osc.R;

/**
 * 重命名歌单弹窗：与 {@link SourceUrlDialog} 统一玻璃卡片样式与 insets/IME 处理。
 */
public class RenamePlaylistDialog extends BaseDialog {
    public interface OnConfirm {
        void onConfirm(String name);
    }

    public RenamePlaylistDialog(@NonNull Context context, String currentName, final OnConfirm confirm) {
        super(context, R.style.CustomDialogStyleDim);
        setContentView(R.layout.dialog_rename_playlist);
        applyDialogInsetsToView(findViewById(R.id.dialogContent), true);
        setCanceledOnTouchOutside(true);

        final EditText input = findViewById(R.id.etRenamePlaylist);
        input.setText(currentName == null ? "" : currentName);
        input.setSelection(input.getText().length());
        input.requestFocus();
        Window window = getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        }

        findViewById(R.id.btnRenameCancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        findViewById(R.id.btnRenameConfirm).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String name = input.getText() == null ? "" : input.getText().toString().trim();
                if (TextUtils.isEmpty(name)) return;
                dismiss();
                if (confirm != null) confirm.onConfirm(name);
            }
        });
    }
}
