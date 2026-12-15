            package com.ruda.app;

            import android.content.Context;
            import android.graphics.Color;

            /* 1.6.13 新增：主题色。底栏、设置页、网页注入壳 UI 共用同一套取色逻辑 */
            public final class ThemeColor {
                public static final String KEY_THEME_COLOR = "theme_color_v1";
                public static final int DEFAULT_PRIMARY = Color.rgb(255, 36, 66);

                /* 1.6.17 预设扩到 16 色（4×4 铺满弹窗）。第 1 个是「默认」，
                   即加入主题色功能之前的原始红，选它等于回到原样。 */
                public static final int[] PRESETS = {
                        Color.rgb(255, 36, 66),   // 默认（原始红）
                        Color.rgb(255, 107, 90),  // 珊瑚
                        Color.rgb(255, 138, 101), // 蜜桃
                        Color.rgb(232, 163, 23),  // 琥珀
                        Color.rgb(124, 179, 66),  // 苔绿
                        Color.rgb(0, 168, 112),   // 松石
                        Color.rgb(0, 166, 166),   // 青碧
                        Color.rgb(30, 155, 215),  // 海蓝
                        Color.rgb(59, 130, 246),  // 天青
                        Color.rgb(79, 70, 229),   // 靛蓝
                        Color.rgb(139, 92, 246),  // 紫罗兰
                        Color.rgb(192, 38, 211),  // 紫红
                        Color.rgb(236, 72, 153),  // 樱粉
                        Color.rgb(214, 51, 108),  // 玫瑰
                        Color.rgb(181, 69, 27),   // 砖红
                        Color.rgb(75, 85, 99)     // 石墨
                };

                public static final String[] PRESET_NAMES = {
                        "默认", "珊瑚", "蜜桃", "琥珀",
                        "苔绿", "松石", "青碧", "海蓝",
                        "天青", "靛蓝", "紫罗兰", "紫红",
                        "樱粉", "玫瑰", "砖红", "石墨"
                };

                private ThemeColor() {
                }

                public static int getPrimary(Context context) {
                    if (context == null) {
                        return DEFAULT_PRIMARY;
                    }
                    int color = context.getSharedPreferences(AppSettings.PREFS_NAME, 0)
                            .getInt(KEY_THEME_COLOR, DEFAULT_PRIMARY);
                    return color == 0 ? DEFAULT_PRIMARY : color;
                }

                public static void setPrimary(Context context, int color) {
                    context.getSharedPreferences(AppSettings.PREFS_NAME, 0)
                            .edit().putInt(KEY_THEME_COLOR, color).apply();
                }

                public static String presetName(int color) {
                    for (int i = 0; i < PRESETS.length; i++) {
                        if (PRESETS[i] == color) {
                            return PRESET_NAMES[i];
                        }
                    }
                    return "自定义";
                }

                /* 主色上的文字色：深色底用白字，浅色底（琥珀金一类）用近黑字 */
                public static int onPrimary(int primary) {
                    double luminance = (0.299 * Color.red(primary)
                            + 0.587 * Color.green(primary)
                            + 0.114 * Color.blue(primary)) / 255.0;
                    return luminance > 0.62 ? Color.rgb(28, 24, 18) : Color.WHITE;
                }

                /* 选中胶囊、开关轨道底色的浅色版本 */
                public static int softColor(int primary, boolean dark) {
                    return dark
                            ? blend(primary, Color.rgb(38, 30, 32), 0.82f)
                            : blend(primary, Color.WHITE, 0.90f);
                }

                /* 深色模式下的主色需要提亮，否则压在深背景上看不清 */
                public static int primaryForDark(int primary) {
                    return blend(primary, Color.WHITE, 0.22f);
                }

                /* 2.0.17：深色页面上悬浮球的底色。
                   直接用提亮 22% 的主色会变成一块高亮色斑，压在深色页面上很突兀；
                   这里把主色向深灰收敛，保留色相但压低亮度，靠描边和浅色图标保证辨识度。 */
                public static int surfaceForDark(int primary) {
                    return blend(primary, Color.rgb(34, 37, 43), 0.46f);
                }

                /* 卡片描边：浅色主题用 26% 主色，深色主题用 36% 提亮主色 */
                public static int frameColor(int primary, boolean dark) {
                    int base = dark ? primaryForDark(primary) : primary;
                    return Color.argb(dark ? 92 : 66,
                            Color.red(base), Color.green(base), Color.blue(base));
                }

                public static int withAlpha(int color, int alpha) {
                    return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
                }

                public static String toHex(int color) {
                    return String.format("#%06X", Integer.valueOf(0xFFFFFF & color));
                }

                public static String toRgba(int color) {
                    return "rgba(" + Color.red(color) + "," + Color.green(color) + ","
                            + Color.blue(color) + "," + String.format(java.util.Locale.ROOT, "%.2f",
                            (Color.alpha(color) / 255.0f)) + ")";
                }

                private static int blend(int from, int to, float ratio) {
                    float inverse = 1.0f - ratio;
                    return Color.rgb(
                            Math.round(Color.red(from) * inverse + Color.red(to) * ratio),
                            Math.round(Color.green(from) * inverse + Color.green(to) * ratio),
                            Math.round(Color.blue(from) * inverse + Color.blue(to) * ratio));
                }
            }
