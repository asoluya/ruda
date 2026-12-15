            package com.ruda.app;

            import android.app.Activity;
            import android.graphics.drawable.ColorDrawable;
            import android.view.View;
            import android.view.ViewGroup;
            import android.widget.FrameLayout;

            /**
             * 2.1.4 护眼模式。
             *
             * 做法是在窗口内容层（android.R.id.content）最上面盖一层半透明色膜：
             * 不改网页样式、不调系统亮度、不碰 WebView 的渲染管线，所以首页、笔记、
             * 设置页看到的是同一个色调，官方页面结构怎么改都不受影响。
             *
             * 这一层不可点击、不可聚焦，触摸事件会继续落到下面的 WebView 和控件上，
             * 视频进度条、滑动、长按都不会被它吃掉。
             */
/* 2.1.4 */ public final class EyeCareOverlay {
                private static final String TAG = "ruda-eye-care";

                private EyeCareOverlay() {
                }

                /** 挂上（或刷新）色膜，重复调用安全。 */
/* 2.1.4 */     public static void attach(Activity activity) {
                    if (activity == null || activity.isFinishing()) {
                        return;
                    }
                    ViewGroup content = resolveContent(activity);
                    if (content == null) {
                        return;
                    }
                    View overlay = content.findViewWithTag(TAG);
                    if (overlay == null) {
                        overlay = new View(activity);
                        overlay.setTag(TAG);
                        /* 三件套：不可点、不可聚焦、不参与无障碍，保证事件穿透 */
                        overlay.setClickable(false);
                        overlay.setFocusable(false);
                        overlay.setEnabled(false);
                        overlay.setImportantForAccessibility(
                                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                        content.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
                    }
                    if (!AppSettings.isEyeCareEnabled(activity)) {
                        overlay.setVisibility(View.GONE);
                        return;
                    }
                    overlay.setBackground(new ColorDrawable(
                            AppSettings.getEyeCareTintColor(activity)));
                    if (overlay.getVisibility() != View.VISIBLE) {
                        overlay.setVisibility(View.VISIBLE);
                    }
                    /* 色膜始终压在最上面：窗口里再往里加 loading / 弹层也不会把它盖住 */
                    overlay.bringToFront();
                }

                /** 设置改动后立刻刷新当前页（设置页自己也要变色，才好边调边看）。 */
/* 2.1.4 */     public static void refresh(Activity activity) {
                    attach(activity);
                }

                private static ViewGroup resolveContent(Activity activity) {
                    View root = activity.findViewById(android.R.id.content);
                    if (root instanceof ViewGroup) {
                        return (ViewGroup) root;
                    }
                    return null;
                }
            }
