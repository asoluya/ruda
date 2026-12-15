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
        /* 2.1.8：和 2.0.1 之前一样，下载页跟着网页的深浅色走。
           优先用主界面传来的网页主题，拿不到才退回 MainActivity.currentDarkMode。 */
        this.darkMode = getIntent().hasExtra(EXTRA_DARK_MODE)
                ? getIntent().getBooleanExtra(EXTRA_DARK_MODE, false)
                : MainActivity.currentDarkMode(this);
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
