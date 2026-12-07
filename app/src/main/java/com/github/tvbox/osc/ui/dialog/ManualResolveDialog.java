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
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.github.tvbox.osc.R;

/**
 * 手动解析：直接给平台 + 歌曲 id 让音源脚本解析地址。
 *
 * <p>LX 音源的 search 不在脚本契约里（搜索是播放器自己对接平台接口），
 * 所以接进来一条真实音源后，最快的验证方式就是手动填一首已知 id 的歌。</p>
 */
public class ManualResolveDialog extends Dialog {
    public interface OnConfirm {
        void onConfirm(String source, String id, String name, String singer);
    }

    public ManualResolveDialog(@NonNull Context context, final String defaultSource,
                               final OnConfirm confirm) {
        this(context, defaultSource, null, confirm);
    }

    /**
     * @param platforms 当前已加载的平台 id（kg/kw/tx…），只用于在对话框里提示可填什么；
     *                  为空则不显示这一行
     */
    public ManualResolveDialog(@NonNull Context context, final String defaultSource,
                               final String platforms, final OnConfirm confirm) {
        super(context);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_manual_resolve);
        setCanceledOnTouchOutside(true);

        final EditText etSource = findViewById(R.id.etManualSource);
        final EditText etId = findViewById(R.id.etManualId);
        final EditText etName = findViewById(R.id.etManualName);
        final EditText etSinger = findViewById(R.id.etManualSinger);
        if (!TextUtils.isEmpty(defaultSource)) etSource.setText(defaultSource);

        TextView tvPlatforms = findViewById(R.id.tvManualPlatforms);
        if (TextUtils.isEmpty(platforms)) {
            tvPlatforms.setVisibility(View.GONE);
        } else {
            tvPlatforms.setVisibility(View.VISIBLE);
            tvPlatforms.setText(getContext().getString(R.string.music_source_platforms, platforms));
        }

        findViewById(R.id.btnManualCancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        findViewById(R.id.btnManualConfirm).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String source = text(etSource);
                String id = text(etId);
                if (TextUtils.isEmpty(source) || TextUtils.isEmpty(id)) {
                    Toast.makeText(getContext(), R.string.music_source_manual_required,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                dismiss();
                if (confirm != null) confirm.onConfirm(source, id, text(etName), text(etSinger));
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

    private static String text(EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
