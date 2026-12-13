package com.github.tvbox.osc.music.dsp;

import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;

import com.github.tvbox.osc.R;

/**
 * 输出路径：外放 / 有线 / 蓝牙 / USB。
 *
 * <p>音效按这四条路径分别记忆。判定优先级是「越专属越优先」：
 * USB DAC 与蓝牙耳机插着时，外放也还挂在那儿，所以不能见到 SPEAKER 就返回。
 *
 * <p>{@code AudioDeviceInfo} 是 API 23 才有的，低版本统一按外放处理。
 */
public final class OutputRoute {

    public static final int SPEAKER = 0;
    public static final int WIRED = 1;
    public static final int BLUETOOTH = 2;
    public static final int USB = 3;

    private OutputRoute() {
    }

    public static int detect(Context context) {
        if (Build.VERSION.SDK_INT < 23) return SPEAKER;
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return SPEAKER;
        try {
            AudioDeviceInfo[] devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
            boolean wired = false;
            boolean bluetooth = false;
            for (AudioDeviceInfo d : devices) {
                switch (d.getType()) {
                    case AudioDeviceInfo.TYPE_USB_DEVICE:
                    case AudioDeviceInfo.TYPE_USB_ACCESSORY:
                    case AudioDeviceInfo.TYPE_USB_HEADSET:
                        return USB;
                    case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                    case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                    case AudioDeviceInfo.TYPE_BLE_HEADSET:
                    case AudioDeviceInfo.TYPE_BLE_SPEAKER:
                        bluetooth = true;
                        break;
                    case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                    case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                        wired = true;
                        break;
                    default:
                        break;
                }
            }
            if (bluetooth) return BLUETOOTH;
            if (wired) return WIRED;
        } catch (Throwable ignored) {
            // 个别机型 getDevices 会抛 SecurityException，退化为外放
        }
        return SPEAKER;
    }

    public static String key(int route) {
        switch (route) {
            case WIRED:
                return "wired";
            case BLUETOOTH:
                return "bt";
            case USB:
                return "usb";
            case SPEAKER:
            default:
                return "speaker";
        }
    }

    public static int labelRes(int route) {
        switch (route) {
            case WIRED:
                return R.string.music_effect_route_wired;
            case BLUETOOTH:
                return R.string.music_effect_route_bluetooth;
            case USB:
                return R.string.music_effect_route_usb;
            case SPEAKER:
            default:
                return R.string.music_effect_route_speaker;
        }
    }
}
