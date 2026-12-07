package com.github.tvbox.osc.ui.dialog;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.github.tvbox.osc.R;

/**
 * 添加远程音源的地址输入框。
 */
public class SourceUrlDialog extends Dialog {
    public interface OnConfirm {
        void onConfirm(String url);
    }

    public SourceUrlDialog(@NonNull Context context, final OnConfirm confirm) {
        super(context);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_source_url);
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

        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = Math.min(dp(context, 320),
                    context.getResources().getDisplayMetrics().widthPixels - dp(context, 40));
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(lp);
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
