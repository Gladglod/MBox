package com.github.tvbox.osc.ui.dialog;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.github.tvbox.osc.R;

/**
 * 添加远程音源的地址输入框。
 */
public class SourceUrlDialog extends BaseDialog {
    public interface OnConfirm {
        void onConfirm(String url);
    }

    public SourceUrlDialog(@NonNull Context context, final OnConfirm confirm) {
        // P5b2：改继承 BaseDialog；Dim 样式保留原来的蒙层观感
        super(context, R.style.CustomDialogStyleDim);
        setContentView(R.layout.dialog_source_url);
        // P5b2：输入类，安全区 + 刘海 + IME 由 dialogContent 承接，底部按钮保持可见
        applyDialogInsetsToView(findViewById(R.id.dialogContent), true);
        setCanceledOnTouchOutside(true);

        final EditText input = findViewById(R.id.etSourceUrl);
        findViewById(R.id.btnSourceCancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        findViewById(R.id.btnSourceConfirm).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String url = input.getText() == null ? "" : input.getText().toString().trim();
                if (TextUtils.isEmpty(url)) {
                    Toast.makeText(getContext(), R.string.music_source_url_empty, Toast.LENGTH_SHORT).show();
                    return;
                }
                dismiss();
                if (confirm != null) confirm.onConfirm(url);
            }
        });
    }
}
