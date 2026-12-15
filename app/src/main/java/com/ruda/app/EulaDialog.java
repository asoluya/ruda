            package com.ruda.app;

            import android.app.Activity;
            import android.app.Dialog;
            import android.graphics.Color;
            import android.graphics.drawable.ColorDrawable;
            import android.graphics.drawable.GradientDrawable;
            import android.util.TypedValue;
            import android.view.View;
            import android.view.Window;
            import android.widget.Button;
            import android.widget.FrameLayout;
            import android.widget.LinearLayout;
            import android.widget.ScrollView;
            import android.widget.TextView;
            import java.io.BufferedReader;
            import java.io.InputStream;
            import java.io.InputStreamReader;
            
            /* JADX INFO: loaded from: classes.dex */
/* 20 */    public final class EulaDialog {
/* 21 */        private EulaDialog() {
                }

/* 29 */        public static void show(Activity activity, int i, int i2, int i3) {
/* 30 */            if (activity == null || activity.isFinishing()) {
/* 31 */                return;
                    }
/* 34 */            final Dialog dialog = new Dialog(activity);
/* 35 */            dialog.requestWindowFeature(1);
/* 36 */            dialog.setCancelable(true);
/* 37 */            dialog.setCanceledOnTouchOutside(true);
/* 39 */            LinearLayout linearLayout = new LinearLayout(activity);
/* 40 */            linearLayout.setOrientation(1);
/* 41 */            linearLayout.setPadding(dp(activity, 20), dp(activity, 20), dp(activity, 20), dp(activity, 18));
/* 43 */            linearLayout.setBackground(rounded(i, dp(activity, 20)));
/* 45 */            TextView textView = new TextView(activity);
/* 46 */            textView.setText(R.string.eula_title);
/* 47 */            textView.setTextColor(i2);
/* 48 */            textView.setTextSize(19.0f);
/* 35 */            textView.setTypeface(null, 1);
/* 50 */            linearLayout.addView(textView, new LinearLayout.LayoutParams(-1, -2));
/* 54 */            TextView textView2 = new TextView(activity);
/* 55 */            textView2.setText("请仔细阅读以下条款");
/* 56 */            textView2.setTextColor(i3);
/* 57 */            textView2.setTextSize(12.0f);
/* 58 */            textView2.setAlpha(0.75f);
/* 59 */            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
/* 62 */            layoutParams.topMargin = dp(activity, 4);
/* 63 */            linearLayout.addView(textView2, layoutParams);
/* 65 */            ScrollView scrollView = new ScrollView(activity);
/* 66 */            scrollView.setVerticalScrollBarEnabled(false);
/* 67 */            TextView textView3 = new TextView(activity);
/* 68 */            textView3.setText(readEula(activity));
/* 69 */            textView3.setTextColor(i3);
/* 70 */            textView3.setTextSize(13.5f);
/* 71 */            textView3.setLineSpacing(dp(activity, 4), 1.0f);
/* 66 */            textView3.setPadding(0, dp(activity, 12), 0, dp(activity, 10));
/* 73 */            scrollView.addView(textView3, new FrameLayout.LayoutParams(-1, -2));
/* 76 */            linearLayout.addView(scrollView, new LinearLayout.LayoutParams(-1, 0, 1.0f));
/* 79 */            Button button = new Button(activity);
/* 80 */            button.setText("关闭");
/* 81 */            button.setTextColor(ThemeColor.onPrimary(i2));
/* 82 */            button.setTextSize(15.0f);
/* 83 */            button.setAllCaps(false);
/* 84 */            button.setBackground(rounded(i2, dp(activity, 23)));
/* 85 */            button.setStateListAnimator(null);
/* 86 */            button.setOnClickListener(new View.OnClickListener() { // from class: com.ruda.app.EulaDialog.1
                        @Override // android.view.View.OnClickListener
/* 88 */                public void onClick(View view) {
/* 89 */                    dialog.dismiss();
                        }
                    });
/* 92 */            linearLayout.addView(button, new LinearLayout.LayoutParams(-1, dp(activity, 46)));
/* 95 */            dialog.setContentView(linearLayout);
/* 96 */            dialog.show();
/* 97 */            Window window = dialog.getWindow();
/* 98 */            if (window != null) {
/* 99 */                window.setBackgroundDrawable(new ColorDrawable(0));
/* 100 */               window.setLayout(Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.92f), Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.86f));
                    }
                }

/* 108 */       private static String readEula(Activity activity) {
/* 109 */           StringBuilder sb = new StringBuilder();
                    try {
/* 110 */               InputStream inputStreamOpenRawResource = activity.getResources().openRawResource(R.raw.eula);
                        try {
/* 111 */                   BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(inputStreamOpenRawResource, "UTF-8"));
                            while (true) {
                                try {
/* 114 */                           String line = bufferedReader.readLine();
                                    if (line == null) {
                                        break;
                                    }
/* 115 */                           if (sb.length() > 0) {
/* 116 */                               sb.append('\n');
                                    }
/* 118 */                           sb.append(line);
                                } catch (Throwable th) {
                                    try {
                                        bufferedReader.close();
                                    } catch (Throwable th2) {
                                        th.addSuppressed(th2);
                                    }
                                    throw th;
                                }
                            }
/* 120 */                   bufferedReader.close();
                            if (inputStreamOpenRawResource != null) {
                                inputStreamOpenRawResource.close();
                            }
/* 123 */                   return sb.toString();
                        } catch (Throwable th3) {
                            if (inputStreamOpenRawResource != null) {
                                try {
                                    inputStreamOpenRawResource.close();
                                } catch (Throwable th4) {
                                    th3.addSuppressed(th4);
                                }
                            }
                            throw th3;
                        }
                    } catch (Exception e) {
/* 121 */               return activity.getString(R.string.agreement_text);
                    }
                }

/* 126 */       private static int dp(Activity activity, int i) {
/* 127 */           return Math.round(TypedValue.applyDimension(1, i, activity.getResources().getDisplayMetrics()));
                }

/* 133 */       private static GradientDrawable rounded(int i, int i2) {
/* 134 */           GradientDrawable gradientDrawable = new GradientDrawable();
/* 135 */           gradientDrawable.setColor(i);
/* 136 */           gradientDrawable.setCornerRadius(i2);
/* 137 */           return gradientDrawable;
                }
            }
