package com.ruda.app;

import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Window;

import androidx.activity.ComponentActivity;

/**
 * 下载管理页入口。页面已全量 Compose 化（ui/DownloadScreen.kt，真 Compose +
 * Miuix + Kyant0 backdrop 玻璃面板）；这里只保留 Activity 壳、深浅色解析与
 * 窗口栏配色，类名与 EXTRA_DARK_MODE 不变，外部 Intent 跳转不受影响。
 */
public class DownloadManagerActivity extends ComponentActivity {
    public static final String EXTRA_DARK_MODE = "extra_dark_mode";
    private boolean darkMode;
    private int pageBackground;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        AppLog.init(getApplicationContext());
        AppLog.i("Download", "open download manager");
        /* 日夜三档实际深浅（默认跟随系统）；不用 Intent 快照，
           系统切换重建本页时能拿到新值。 */
        this.darkMode = AppSettings.isNightMode(this);
        this.pageBackground = this.darkMode ? Color.rgb(10, 10, 10) : -1;
        configureWindow();
        com.ruda.app.ui.DownloadScreenKt.setDownloadComposeContent(this, this.darkMode);
    }

    private void configureWindow() {
        int i;
        Window window = getWindow();
        window.setStatusBarColor(this.pageBackground);
        window.setNavigationBarColor(this.pageBackground);
        if (this.darkMode) {
            i = 0;
        } else {
            i = 8192;
            if (Build.VERSION.SDK_INT >= 26) {
                i = 8192 | 16;
            }
        }
        window.getDecorView().setSystemUiVisibility(i);
    }
}
