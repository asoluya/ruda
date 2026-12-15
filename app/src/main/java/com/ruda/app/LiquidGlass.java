package com.ruda.app;

import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/* Liquid Glass 材质（参考 liquidglass.onemorethink.dev 设计语言）：
   纯 Java 零依赖实现——半透明渐变底 + 顶部高光描边 + 内侧亮边，
   叠在 WebView 内容之上形成折射感；API 31+ 额外给窗口背景模糊。
   低版本回退为同样的半透明渐变（无真实模糊，观感接近）。 */
public final class LiquidGlass {

    private LiquidGlass() {
    }

    /* 玻璃面板：radiusPx 圆角，tint 主色染色（0 表示无染色） */
    public static Drawable panel(boolean dark, float radiusPx, int tint) {
        int top;
        int bottom;
        if (dark) {
            top = Color.argb(150, 52, 56, 66);
            bottom = Color.argb(170, 28, 30, 36);
        } else {
            top = Color.argb(165, 255, 255, 255);
            bottom = Color.argb(190, 242, 243, 247);
        }
        if (tint != 0) {
            top = blend(top, tint, 0.18f);
            bottom = blend(bottom, tint, 0.10f);
        }
        GradientDrawable fill = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        fill.setCornerRadius(radiusPx);

        /* 顶部高光边：上亮下透的描边模拟玻璃边缘折射 */
        GradientDrawable rim = new GradientDrawable();
        rim.setCornerRadius(radiusPx);
        rim.setColor(Color.TRANSPARENT);
        rim.setStroke(2, dark ? Color.argb(90, 255, 255, 255)
                : Color.argb(170, 255, 255, 255));

        /* 内侧柔光：顶部一条渐隐亮带 */
        GradientDrawable sheen = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{dark ? Color.argb(46, 255, 255, 255)
                        : Color.argb(90, 255, 255, 255), Color.TRANSPARENT});
        sheen.setCornerRadius(radiusPx);

        LayerDrawable layers = new LayerDrawable(new Drawable[]{fill, sheen, rim});
        layers.setLayerInset(1, 2, 2, 2, 2);
        return layers;
    }

    /* 玻璃圆球（悬浮球）：径向高光偏左上 */
    public static Drawable orb(boolean dark, int tint) {
        int center = dark ? Color.argb(185, 58, 62, 72) : Color.argb(200, 255, 255, 255);
        int edge = dark ? Color.argb(200, 30, 32, 38) : Color.argb(215, 238, 240, 245);
        if (tint != 0) {
            center = blend(center, tint, dark ? 0.30f : 0.55f);
            edge = blend(edge, tint, dark ? 0.22f : 0.75f);
        }
        GradientDrawable fill = new GradientDrawable();
        fill.setShape(GradientDrawable.OVAL);
        fill.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        fill.setGradientCenter(0.35f, 0.30f);
        fill.setGradientRadius(90f);
        fill.setColors(new int[]{center, edge});
        fill.setStroke(2, dark ? Color.argb(80, 255, 255, 255)
                : Color.argb(150, 255, 255, 255));
        return fill;
    }

    /* 选中胶囊：主色染色玻璃 */
    public static Drawable selectedPill(boolean dark, float radiusPx, int tint) {
        return panel(dark, radiusPx, tint);
    }

    /* 按压缩放回弹（spring 感）：不消费事件，点击/长按照常 */
    public static void pressSpring(final View view) {
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.90f).scaleY(0.90f)
                            .setDuration(120).start();
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1.0f).scaleY(1.0f)
                            .setDuration(320)
                            .setInterpolator(new OvershootInterpolator(2.2f))
                            .start();
                }
                return false;
            }
        });
    }

    /* 选中弹跳：胶囊胀起再落定 */
    public static void popIn(View view) {
        view.setScaleX(0.82f);
        view.setScaleY(0.82f);
        view.animate().scaleX(1.0f).scaleY(1.0f)
                .setDuration(380)
                .setInterpolator(new OvershootInterpolator(2.6f))
                .start();
    }

    /* API 31+ 窗口背景模糊（玻璃后面的内容真正糊开） */
    public static void windowBlur(android.app.Activity activity, int radiusPx) {
        if (Build.VERSION.SDK_INT >= 31) {
            activity.getWindow().setBackgroundBlurRadius(radiusPx);
        }
    }

    private static int blend(int from, int to, float ratio) {
        float inverse = 1.0f - ratio;
        return Color.argb(
                Math.round(Color.alpha(from) * inverse + Color.alpha(to) * ratio),
                Math.round(Color.red(from) * inverse + Color.red(to) * ratio),
                Math.round(Color.green(from) * inverse + Color.green(to) * ratio),
                Math.round(Color.blue(from) * inverse + Color.blue(to) * ratio));
    }
}
