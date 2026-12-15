            package com.ruda.app;

            import android.content.Context;
            import android.os.Build;
            import android.os.VibrationEffect;
            import android.os.Vibrator;

            /* 2.0.9 触感反馈
               三种节奏，和下载链路的三个状态一一对应：
                 TAP  点下去就震（不等结果，解决"点了没反应"）
                 DONE 成功：两下短震
                 FAIL 失败：一下长震
               总开关在设置 → 悬浮球设置 → 触感反馈，默认开。 */
/* 2.0.9 */ public final class Haptics {
                public static final int TAP = 0;
                public static final int DONE = 1;
                public static final int FAIL = 2;

                private static final long[] PATTERN_DONE = {0, 16, 70, 16};
                private static final long[] PATTERN_FAIL = {0, 42};

/* 2.0.9 */     private Haptics() {
                }

/* 2.0.9 */     public static void play(Context context, int kind) {
                    if (context == null) {
                        return;
                    }
                    if (!AppSettings.isHapticFeedbackEnabled(context)) {
                        return;
                    }
                    Vibrator vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
                    if (vibrator == null || !vibrator.hasVibrator()) {
                        return;
                    }
                    try {
                        if (Build.VERSION.SDK_INT >= 26) {
                            VibrationEffect effect;
                            if (kind == DONE) {
                                effect = VibrationEffect.createWaveform(PATTERN_DONE, -1);
                            } else if (kind == FAIL) {
                                effect = VibrationEffect.createWaveform(PATTERN_FAIL, -1);
                            } else {
                                effect = VibrationEffect.createOneShot(12L, 140);
                            }
                            vibrator.vibrate(effect);
                        } else if (kind == DONE) {
                            vibrator.vibrate(PATTERN_DONE, -1);
                        } else if (kind == FAIL) {
                            vibrator.vibrate(PATTERN_FAIL, -1);
                        } else {
                            vibrator.vibrate(12L);
                        }
                    } catch (Throwable ignored) {
                        /* 部分机型在没有 VIBRATE 权限或省电模式下会抛异常，忽略即可 */
                    }
                }

/* 2.0.9 */     public static void tap(android.view.View view) {
                    if (view == null) {
                        return;
                    }
                    play(view.getContext(), TAP);
                }
            }
