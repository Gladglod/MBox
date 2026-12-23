package com.github.tvbox.osc.ui.dialog;

import android.content.Context;

import androidx.annotation.NonNull;

import com.github.tvbox.osc.R;

import org.jetbrains.annotations.NotNull;

public class AboutDialog extends BaseDialog {

    public AboutDialog(@NonNull @NotNull Context context) {
        // P5b1：About 不加 scrim，改用 window dim；根透明铺满，内层 dialogContent 承接 insets
        super(context, R.style.CustomDialogStyleDim);
        setContentView(R.layout.dialog_about);
        applyDialogInsetsToView(findViewById(R.id.dialogContent), false);
    }
}