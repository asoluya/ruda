            package com.ruda.app;

            import android.app.Activity;
            import android.app.Dialog;
            import android.content.ActivityNotFoundException;
            import android.content.ClipData;
            import android.content.ClipboardManager;
            import android.content.Context;
            import android.content.Intent;
            import android.content.res.Configuration;
            import android.graphics.Color;
            import android.graphics.drawable.ColorDrawable;
            import android.graphics.drawable.GradientDrawable;
            import android.net.Uri;
            import android.view.Gravity;
            import android.view.View;
            import android.view.Window;
            import android.widget.Button;
            import android.widget.LinearLayout;
            import android.widget.ScrollView;
            import android.widget.TextView;
            import android.widget.Toast;

            /* 1.6.12 新增：统一的更新弹窗，主界面自动检查与设置页手动检查共用 */
            public final class UpdatePrompt {

                public interface OnMutedListener {
                    void onMuted();
                }

                private UpdatePrompt() {
                }

                public static void show(final Activity activity, String currentVersion,
                        final UpdateConfig config, final OnMutedListener onMutedListener) {
                    if (activity == null || activity.isFinishing() || config == null) {
                        return;
                    }
                    /* 2.1.8：和 2.0.1 之前一样，更新弹窗跟着网页的深浅色走 */
                    boolean dark = MainActivity.currentDarkMode(activity);
                    int cardColor = dark ? Color.rgb(28, 28, 28) : Color.WHITE;
                    int boxColor = dark ? Color.rgb(40, 40, 40) : Color.rgb(246, 247, 248);
                    int primaryText = dark ? Color.rgb(238, 238, 238) : Color.rgb(24, 24, 24);
                    int secondaryText = dark ? Color.rgb(160, 160, 160) : Color.rgb(120, 120, 120);
                    int subtleColor = dark ? Color.rgb(52, 52, 52) : Color.rgb(240, 240, 240);

                    final Dialog dialog = new Dialog(activity);
                    dialog.requestWindowFeature(1);
                    dialog.setCancelable(true);
                    dialog.setCanceledOnTouchOutside(true);

                    LinearLayout card = new LinearLayout(activity);
                    card.setOrientation(1);
                    card.setPadding(dp(activity, 20), dp(activity, 20), dp(activity, 20), dp(activity, 16));
                    card.setBackground(rounded(cardColor, dp(activity, 20)));

                    TextView title = new TextView(activity);
                    title.setText("发现新版本 " + config.latestVersion);
                    title.setTextColor(primaryText);
                    title.setTextSize(19.0f);
                    title.setTypeface(null, 1);
                    card.addView(title, new LinearLayout.LayoutParams(-1, -2));

                    TextView versions = new TextView(activity);
                    versions.setText("当前版本 " + currentVersion + " · 最新版本 " + config.latestVersion);
                    versions.setTextColor(secondaryText);
                    versions.setTextSize(12.0f);
                    LinearLayout.LayoutParams versionsParams = new LinearLayout.LayoutParams(-1, -2);
                    versionsParams.topMargin = dp(activity, 6);
                    card.addView(versions, versionsParams);

                    TextView label = new TextView(activity);
                    label.setText("更新说明");
                    label.setTextColor(primaryText);
                    label.setTextSize(13.0f);
                    label.setTypeface(null, 1);
                    LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
                    labelParams.topMargin = dp(activity, 16);
                    labelParams.bottomMargin = dp(activity, 8);
                    card.addView(label, labelParams);

                    String notice = config.hasNotice()
                            ? config.notice : "新版本已发布，建议更新后再使用。";
                    TextView noticeView = new TextView(activity);
                    noticeView.setText(notice);
                    noticeView.setTextColor(primaryText);
                    noticeView.setTextSize(13.5f);
                    noticeView.setLineSpacing(dp(activity, 3), 1.0f);
                    noticeView.setTextIsSelectable(true);

                    ScrollView scrollView = new ScrollView(activity);
                    scrollView.setBackground(rounded(boxColor, dp(activity, 12)));
                    scrollView.setPadding(dp(activity, 14), dp(activity, 12),
                            dp(activity, 14), dp(activity, 12));
                    scrollView.addView(noticeView, new ScrollView.LayoutParams(-1, -2));
                    LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, -2);
                    scrollParams.bottomMargin = dp(activity, 18);
                    card.addView(scrollView, scrollParams);

                    Button download = new Button(activity);
                    download.setText(config.hasDownloadUrl() ? "用浏览器下载" : "下载链接暂未配置");
                    download.setTextColor(Color.WHITE);
                    download.setTextSize(15.0f);
                    download.setAllCaps(false);
                    download.setStateListAnimator(null);
                    download.setBackground(rounded(ThemeColor.getPrimary(activity), dp(activity, 23)));
                    download.setEnabled(config.hasDownloadUrl());
                    download.setAlpha(config.hasDownloadUrl() ? 1.0f : 0.4f);
                    download.setOnClickListener(new View.OnClickListener() {
                        @Override // android.view.View.OnClickListener
                        public void onClick(View view) {
                            if (!config.hasDownloadUrl()) {
                                Toast.makeText(activity, "更新配置里没有下载链接",
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }
                            dialog.dismiss();
                            openDownload(activity, config.downloadUrl);
                        }
                    });
                    card.addView(download, new LinearLayout.LayoutParams(-1, dp(activity, 46)));

                    LinearLayout secondary = new LinearLayout(activity);
                    secondary.setOrientation(0);
                    LinearLayout.LayoutParams secondaryParams =
                            new LinearLayout.LayoutParams(-1, dp(activity, 42));
                    secondaryParams.topMargin = dp(activity, 10);
                    card.addView(secondary, secondaryParams);

                    Button qqGroup = new Button(activity);
                    qqGroup.setText("加入 QQ 群");
                    qqGroup.setTextColor(primaryText);
                    qqGroup.setTextSize(14.0f);
                    qqGroup.setAllCaps(false);
                    qqGroup.setStateListAnimator(null);
                    qqGroup.setBackground(rounded(subtleColor, dp(activity, 21)));
                    qqGroup.setOnClickListener(new View.OnClickListener() {
                        @Override // android.view.View.OnClickListener
                        public void onClick(View view) {
                            openQqGroup(activity);
                        }
                    });
                    LinearLayout.LayoutParams qqParams =
                            new LinearLayout.LayoutParams(0, -1, 1.0f);
                    qqParams.rightMargin = dp(activity, 5);
                    secondary.addView(qqGroup, qqParams);

                    Button mute = new Button(activity);
                    mute.setText("跳过此版本");
                    mute.setTextColor(secondaryText);
                    mute.setTextSize(14.0f);
                    mute.setAllCaps(false);
                    mute.setStateListAnimator(null);
                    mute.setBackground(rounded(subtleColor, dp(activity, 21)));
                    mute.setOnClickListener(new View.OnClickListener() {
                        @Override // android.view.View.OnClickListener
                        public void onClick(View view) {
                            /* 2.0.6：只跳过当前这一版，下次有更高的版本照常提示 */
                            AppSettings.setSkippedUpdateVersion(activity, config.latestVersion);
                            dialog.dismiss();
                            Toast.makeText(activity,
                                    "已跳过 " + config.latestVersion + "，发布新版本时会再提示",
                                    Toast.LENGTH_LONG).show();
                            if (onMutedListener != null) {
                                onMutedListener.onMuted();
                            }
                        }
                    });
                    LinearLayout.LayoutParams muteParams =
                            new LinearLayout.LayoutParams(0, -1, 1.0f);
                    muteParams.leftMargin = dp(activity, 5);
                    secondary.addView(mute, muteParams);

                    dialog.setContentView(card);
                    dialog.show();
                    Window window = dialog.getWindow();
                    if (window != null) {
                        window.setBackgroundDrawable(new ColorDrawable(0));
                        int width = Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.9f);
                        window.setLayout(width, -2);
                    }
                }

                public static void openDownload(Context context, String url) {
                    if (context == null || url == null || url.isEmpty()) {
                        return;
                    }
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        context.startActivity(intent);
                    } catch (Exception e) {
                        AppLog.e("Update", "open download failed url=" + AppLog.safeUrl(url), e);
                        Toast.makeText(context, "无法打开浏览器，下载地址：" + url,
                                Toast.LENGTH_LONG).show();
                    }
                }

                public static void openQqGroup(Context context) {
                    if (context == null) {
                        return;
                    }
                    String group = context.getString(R.string.official_qq_group);
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(
                            "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=" + group
                                    + "&card_type=group&source=qrcode"));
                    intent.setPackage("com.tencent.mobileqq");
                    try {
                        context.startActivity(intent);
                    } catch (ActivityNotFoundException e) {
                        ClipboardManager clipboardManager =
                                (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (clipboardManager != null) {
                            clipboardManager.setPrimaryClip(
                                    ClipData.newPlainText("QQ群", group));
                        }
                        Toast.makeText(context, "未检测到 QQ，群号已复制：" + group,
                                Toast.LENGTH_LONG).show();
                    }
                }

                private static int dp(Context context, int value) {
                    return Math.round(value * context.getResources().getDisplayMetrics().density);
                }

                private static GradientDrawable rounded(int color, int radius) {
                    GradientDrawable drawable = new GradientDrawable();
                    drawable.setColor(color);
                    drawable.setCornerRadius(radius);
                    return drawable;
                }
            }
