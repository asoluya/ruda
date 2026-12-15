package com.ruda.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 2.1.0 笔记工具：复制、摘要、标签、导出 Markdown / 长图 / PDF、批量下载原图与原视频、
 * 收藏夹导出、评论增强入口。
 *
 * 数据全部由网页端的 ruda_boost.js 抽好后回传（__INITIAL_STATE__ 里的一手数据，
 * 图片与视频都取无水印源地址），这里只负责渲染、落盘与调用现成的下载通道。
 */
public final class NoteToolkit {

    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";

    private static final int LONG_IMAGE_WIDTH = 1080;
    private static final int LONG_IMAGE_PADDING = 56;
    private static final int MAX_EXPORT_IMAGES = 20;
    private static final int MAX_IMAGE_HEIGHT = 1600;
    private static final int MAX_LONG_IMAGE_HEIGHT = 14000;
    /* 单张图解码后的像素上限，超了继续降采样，长图不再直接 OOM */
    private static final long MAX_DECODE_PIXELS = 10000000L;
    /* 小红书 CDN 的图片样式后缀：带上它拿到的是压缩过的 webp，最稳也最小 */
    private static final String IMAGE_STYLE_WEBP = "!nc_n_webp_mw_1";
    private static final String IMAGE_STYLE_DETAIL = "!nd_dft_wlteh_webp_3";
    /* 2.1.4：记录上一次长图 / PDF 真正画进去的图片块数，导出提示里直接告诉用户 */
    private int lastImageBlocks;

    private static NoteToolkit current;

    private final MainActivity activity;
    private final WebView webView;
    private final boolean dark;
    private final int brand;
    private final Handler main = new Handler(Looper.getMainLooper());
    private String pendingAction;

    private NoteToolkit(MainActivity activity, WebView webView, boolean dark, int brand) {
        this.activity = activity;
        this.webView = webView;
        this.dark = dark;
        this.brand = brand;
    }

    /* ================= 对外入口 ================= */

    public static void show(final MainActivity activity, final WebView webView,
                            boolean dark, int brand) {
        if (activity == null) {
            return;
        }
        if (webView == null) {
            Toast.makeText(activity, "请先打开一篇笔记", Toast.LENGTH_SHORT).show();
            return;
        }
        NoteToolkit toolkit = new NoteToolkit(activity, webView, dark, brand);
        current = toolkit;
        AppLog.i("NoteToolkit", "open page=" + AppLog.safeUrl(webView.getUrl()));
        toolkit.buildDialog();
    }

    /** 网页回传数据，主线程调用 */
    public static void handlePayload(MainActivity activity, String action, String json) {
        NoteToolkit toolkit = current;
        if (toolkit == null) {
            /* 没有开弹窗也可能是网页端主动回传（例如收藏夹采集完成），这里补一个临时实例 */
            toolkit = new NoteToolkit(activity, null, false, ThemeColor.getPrimary(activity));
        }
        toolkit.onPayload(activity, action, json);
    }

    /* ================= 弹窗 ================= */

    private void buildDialog() {
        final android.app.Dialog dialog = new android.app.Dialog(activity);
        dialog.requestWindowFeature(1);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);

        int page = dark ? Color.rgb(26, 27, 31) : Color.WHITE;
        int card = dark ? Color.rgb(36, 38, 43) : Color.rgb(247, 247, 249);
        int primary = dark ? Color.rgb(238, 238, 240) : Color.rgb(28, 28, 30);
        int secondary = dark ? Color.rgb(154, 158, 166) : Color.rgb(128, 128, 136);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(14));
        root.setBackground(round(page, dp(22)));

        TextView title = new TextView(activity);
        title.setText("笔记工具");
        title.setTextColor(primary);
        title.setTextSize(18f);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView subtitle = new TextView(activity);
        subtitle.setText("内容直接从当前笔记页读取，图片视频取无水印源地址");
        subtitle.setTextColor(secondary);
        subtitle.setTextSize(12f);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-1, -2);
        subParams.topMargin = dp(4);
        subParams.bottomMargin = dp(10);
        root.addView(subtitle, subParams);

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body, new LinearLayout.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        body.addView(sectionTitle("内容", secondary));
        LinearLayout contentCard = card(card);
        addRow(contentCard, "复制正文", "去掉官方复制后缀", primary, secondary, new Runnable() {
            @Override
            public void run() {
                fire("copy");
            }
        });
        addRow(contentCard, "本地摘要", "抽取式归纳正文要点", primary, secondary, new Runnable() {
            @Override
            public void run() {
                fire("summary");
            }
        });
        addRow(contentCard, "复制标签", "提取笔记里的话题标签", primary, secondary, new Runnable() {
            @Override
            public void run() {
                fire("tags");
            }
        });
        body.addView(contentCard, new LinearLayout.LayoutParams(-1, -2));

        body.addView(sectionTitle("导出", secondary));
        LinearLayout exportCard = card(card);
        addRow(exportCard, "导出 Markdown", "正文 + 图片链接 + 精选评论", primary, secondary, new Runnable() {
            @Override
            public void run() {
                fire("export:md");
            }
        });
        addRow(exportCard, "导出长图", "一张 PNG，适合直接发出去", primary, secondary, new Runnable() {
            @Override
            public void run() {
                fire("export:png");
            }
        });
        addRow(exportCard, "导出 PDF", "A4 分页，适合存档打印", primary, secondary, new Runnable() {
            @Override
            public void run() {
                fire("export:pdf");
            }
        });
        addRow(exportCard, "导出当前列表", "收藏夹 / 搜索结果整页采集", primary, secondary, new Runnable() {
            @Override
            public void run() {
                fire("favorites");
            }
        });
        body.addView(exportCard, new LinearLayout.LayoutParams(-1, -2));

        body.addView(sectionTitle("下载", secondary));
        LinearLayout downloadCard = card(card);
        addRow(downloadCard, "全部原图", "和长按下载球一样，一次下完", primary, secondary, new Runnable() {
            @Override
            public void run() {
                /* 2.1.8：和长按下载悬浮球走同一套逻辑（download guard 抓主图） */
                activity.downloadNoteImagesLikeBall();
            }
        });
        addRow(downloadCard, "原视频", "无水印源文件", primary, secondary, new Runnable() {
            @Override
            public void run() {
                fire("download:video");
            }
        });
        body.addView(downloadCard, new LinearLayout.LayoutParams(-1, -2));

        body.addView(sectionTitle("评论", secondary));
        LinearLayout commentCard = card(card);
        addRow(commentCard, "搜索评论", "按关键词过滤评论", primary, secondary, new Runnable() {
            @Override
            public void run() {
                askCommentKeyword();
            }
        });
        body.addView(commentCard, new LinearLayout.LayoutParams(-1, -2));

        /* 2.1.1：功能“开了没反应”时，先看这里——每个功能依赖的节点有没有匹配上 */
        body.addView(sectionTitle("排查", secondary));
        LinearLayout diagCard = card(card);
        addRow(diagCard, "诊断信息", "看当前页面结构和开关状态", primary, secondary, new Runnable() {
            @Override
            public void run() {
                fire("diag");
            }
        });
        body.addView(diagCard, new LinearLayout.LayoutParams(-1, -2));

        Button close = new Button(activity);
        close.setText("关闭");
        close.setAllCaps(false);
        close.setTextSize(15f);
        close.setTextColor(Color.WHITE);
        close.setBackground(round(brand, dp(23)));
        close.setStateListAnimator(null);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(-1, dp(46));
        closeParams.topMargin = dp(12);
        root.addView(close, closeParams);

        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface dialogInterface) {
                /* 关掉弹窗就断开引用，导出线程晚到的回调会走临时实例 */
                if (current == NoteToolkit.this) {
                    current = null;
                }
            }
        });
        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            window.setLayout(Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.92f),
                    Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.8f));
        }
    }

    private TextView sectionTitle(String text, int color) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(12f);
        view.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(14);
        params.bottomMargin = dp(6);
        params.leftMargin = dp(4);
        view.setLayoutParams(params);
        return view;
    }

    private LinearLayout card(int color) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackground(round(color, dp(14)));
        return layout;
    }

    private void addRow(LinearLayout parent, String title, String subtitle, int primary,
                        int secondary, final Runnable action) {
        if (parent.getChildCount() > 0) {
            View divider = new View(activity);
            divider.setBackgroundColor(dark ? Color.rgb(54, 56, 62) : Color.rgb(232, 232, 236));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(1));
            params.leftMargin = dp(14);
            params.rightMargin = dp(14);
            parent.addView(divider, params);
        }
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14), dp(11), dp(14), dp(11));
        row.setClickable(true);
        row.setFocusable(true);

        TextView titleView = new TextView(activity);
        titleView.setText(title);
        titleView.setTextColor(primary);
        titleView.setTextSize(15f);
        row.addView(titleView, new LinearLayout.LayoutParams(-1, -2));

        TextView subtitleView = new TextView(activity);
        subtitleView.setText(subtitle);
        subtitleView.setTextColor(secondary);
        subtitleView.setTextSize(11.5f);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-1, -2);
        subParams.topMargin = dp(2);
        row.addView(subtitleView, subParams);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Haptics.play(activity, Haptics.TAP);
                action.run();
            }
        });
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void askCommentKeyword() {
        final android.app.Dialog dialog = new android.app.Dialog(activity);
        dialog.requestWindowFeature(1);
        int page = dark ? Color.rgb(26, 27, 31) : Color.WHITE;
        int primary = dark ? Color.rgb(238, 238, 240) : Color.rgb(28, 28, 30);
        int secondary = dark ? Color.rgb(154, 158, 166) : Color.rgb(128, 128, 136);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(14));
        root.setBackground(round(page, dp(20)));

        TextView title = new TextView(activity);
        title.setText("搜索评论");
        title.setTextColor(primary);
        title.setTextSize(17f);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        final android.widget.EditText input = new android.widget.EditText(activity);
        input.setHint("输入关键词，留空则恢复全部");
        input.setTextSize(14f);
        input.setTextColor(primary);
        input.setHintTextColor(secondary);
        input.setSingleLine(true);
        input.setBackground(round(dark ? Color.rgb(40, 42, 48) : Color.rgb(244, 244, 247), dp(12)));
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(-1, -2);
        inputParams.topMargin = dp(12);
        root.addView(input, inputParams);

        Button confirm = new Button(activity);
        confirm.setText("开始过滤");
        confirm.setAllCaps(false);
        confirm.setTextSize(15f);
        confirm.setTextColor(Color.WHITE);
        confirm.setBackground(round(brand, dp(23)));
        confirm.setStateListAnimator(null);
        confirm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String keyword = input.getText() == null ? "" : input.getText().toString().trim();
                dialog.dismiss();
                fire(keyword.isEmpty() ? "comment:reset" : "comment:search::" + keyword);
            }
        });
        LinearLayout.LayoutParams confirmParams = new LinearLayout.LayoutParams(-1, dp(44));
        confirmParams.topMargin = dp(12);
        root.addView(confirm, confirmParams);

        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            window.setLayout(Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.88f), -2);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
    }

    /* ================= 请求网页数据 ================= */

    private void fire(String action) {
        fire(action, true);
    }

    /* 2.1.1：网页端脚本没加载上时（比如刚重启、页面是纯静态），这里自动补注入一次再重试，
       而不是让用户点了一堆按钮什么都没发生。 */
    private void fire(final String action, final boolean allowRetry) {
        if (webView == null) {
            toast("请先打开一篇笔记");
            return;
        }
        pendingAction = action;
        final String expect = action;
        String script = "(function(){try{if(!window.__rudaToolkit){return 'no-boost';}"
                + "window.__rudaToolkit(" + JSONObject.quote(action) + ");return 'ok';}"
                + "catch(e){return 'err:' + String(e && e.message || e);}})();";
        webView.evaluateJavascript(script, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (value == null || !value.contains("no-boost")) {
                    return;
                }
                pendingAction = null;
                if (allowRetry && activity != null) {
                    activity.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            activity.forceReinjectBoost();
                            main.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    fire(action, false);
                                }
                            }, 320);
                        }
                    });
                    return;
                }
                toast("增强脚本还没加载好，下拉刷新当前页再试");
            }
        });
        if (action.startsWith("comment:") || "favorites".equals(action) || "diag".equals(action)) {
            /* 评论类在网页里就地处理，收藏夹采集要滚十几屏，诊断要立刻回传，都不按笔记超时算 */
            pendingAction = null;
            return;
        }
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (expect.equals(pendingAction)) {
                    pendingAction = null;
                    toast("没有读到笔记内容，请先打开笔记详情页再试");
                }
            }
        }, 7000);
    }

    private void onPayload(MainActivity host, String action, String json) {
        pendingAction = null;
        if ("error".equals(action)) {
            toast("没有读到笔记内容\n先打开一篇笔记详情再试；仍不行就点「排查 → 诊断信息」");
            AppLog.i("NoteToolkit", "payload error " + json);
            return;
        }
        if (action.startsWith("comment:")) {
            return;
        }
        if (action.startsWith("favorites")) {
            handleFavorites(host, json);
            return;
        }
        if ("diag".equals(action)) {
            showDiag(json);
            return;
        }
        final Note note = Note.parse(json);
        if (note == null) {
            toast("笔记内容为空，换个笔记再试");
            return;
        }
        AppLog.i("NoteToolkit", "action=" + action + " images=" + note.images.size()
                + " video=" + (!TextUtils.isEmpty(note.video)) + " comments=" + note.comments.size());
        if ("copy".equals(action)) {
            copyText(note.plainText(true), "正文已复制");
            return;
        }
        if ("tags".equals(action)) {
            if (note.tags.isEmpty()) {
                toast("这篇笔记没有话题标签");
                return;
            }
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < note.tags.size(); i++) {
                if (i > 0) {
                    builder.append(' ');
                }
                builder.append('#').append(note.tags.get(i));
            }
            copyText(builder.toString(), "标签已复制");
            return;
        }
        if ("summary".equals(action)) {
            showSummary(note);
            return;
        }
        if ("download:images".equals(action)) {
            /* 2.1.8：统一走长按下载球的逻辑，不再用 payload 里的缩略图链接 */
            host.downloadNoteImagesLikeBall();
            return;
        }
        if ("download:video".equals(action)) {
            downloadVideo(host, note);
            return;
        }
        if ("export:md".equals(action) || "export:png".equals(action) || "export:pdf".equals(action)) {
            exportAsync(host, note, action.substring(7));
        }
    }

    /* ================= 诊断 ================= */

    private void showDiag(String text) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        int page = dark ? Color.rgb(26, 27, 31) : Color.WHITE;
        int primary = dark ? Color.rgb(238, 238, 240) : Color.rgb(28, 28, 30);
        int secondary = dark ? Color.rgb(154, 158, 166) : Color.rgb(128, 128, 136);

        final android.app.Dialog dialog = new android.app.Dialog(activity);
        dialog.requestWindowFeature(1);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(14));
        root.setBackground(round(page, dp(20)));

        TextView title = new TextView(activity);
        title.setText("诊断信息");
        title.setTextColor(primary);
        title.setTextSize(17f);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(activity);
        hint.setText("上面是开关状态，dom 是每个功能依赖的节点匹配数；出现 0 就说明这一层选择器对不上当前页面结构。");
        hint.setTextColor(secondary);
        hint.setTextSize(11.5f);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.topMargin = dp(3);
        hintParams.bottomMargin = dp(10);
        root.addView(hint, hintParams);

        final String body = TextUtils.isEmpty(text) ? "没有拿到诊断数据" : text;
        TextView content = new TextView(activity);
        content.setText(body);
        content.setTextColor(primary);
        content.setTextSize(11.5f);
        content.setTypeface(Typeface.MONOSPACE);
        content.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content, new LinearLayout.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        Button copy = new Button(activity);
        copy.setText("复制");
        copy.setAllCaps(false);
        copy.setTextSize(14f);
        copy.setTextColor(primary);
        copy.setBackground(round(dark ? Color.rgb(48, 50, 56) : Color.rgb(240, 240, 244), dp(20)));
        copy.setStateListAnimator(null);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                android.content.ClipboardManager manager =
                        (android.content.ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (manager != null) {
                    manager.setPrimaryClip(ClipData.newPlainText("小红笺诊断", body));
                    toast("诊断信息已复制");
                }
            }
        });
        Button close = new Button(activity);
        close.setText("关闭");
        close.setAllCaps(false);
        close.setTextSize(14f);
        close.setTextColor(Color.WHITE);
        close.setBackground(round(brand, dp(20)));
        close.setStateListAnimator(null);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(0, dp(44), 1f);
        copyParams.rightMargin = dp(8);
        buttons.addView(copy, copyParams);
        buttons.addView(close, new LinearLayout.LayoutParams(0, dp(44), 1f));
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, -2);
        buttonParams.topMargin = dp(10);
        root.addView(buttons, buttonParams);

        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            window.setLayout(Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.92f),
                    Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.7f));
        }
        AppLog.i("NoteToolkit", "diag\n" + body);
    }

    private void showSummary(final Note note) {        final android.app.Dialog dialog = new android.app.Dialog(activity);
        dialog.requestWindowFeature(1);
        int page = dark ? Color.rgb(26, 27, 31) : Color.WHITE;
        int primary = dark ? Color.rgb(238, 238, 240) : Color.rgb(28, 28, 30);
        int secondary = dark ? Color.rgb(154, 158, 166) : Color.rgb(128, 128, 136);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(14));
        root.setBackground(round(page, dp(20)));

        TextView title = new TextView(activity);
        title.setText("笔记摘要");
        title.setTextColor(primary);
        title.setTextSize(17f);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(activity);
        hint.setText("本地抽取正文要点，不联网、不上传内容");
        hint.setTextColor(secondary);
        hint.setTextSize(11.5f);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.topMargin = dp(3);
        hintParams.bottomMargin = dp(10);
        root.addView(hint, hintParams);

        TextView body = new TextView(activity);
        body.setText(TextUtils.isEmpty(note.summary) ? "正文太短，没有可归纳的要点。" : note.summary);
        body.setTextColor(primary);
        body.setTextSize(14f);
        body.setLineSpacing(dp(4), 1.1f);
        root.addView(body, new LinearLayout.LayoutParams(-1, -2));

        Button copy = new Button(activity);
        copy.setText("复制摘要");
        copy.setAllCaps(false);
        copy.setTextSize(15f);
        copy.setTextColor(Color.WHITE);
        copy.setBackground(round(brand, dp(23)));
        copy.setStateListAnimator(null);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                copyText(note.summary, "摘要已复制");
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(-1, dp(44));
        copyParams.topMargin = dp(12);
        root.addView(copy, copyParams);

        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            window.setLayout(Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.88f), -2);
        }
    }

    /* ================= 下载 ================= */

    private void downloadVideo(MainActivity host, Note note) {
        if (TextUtils.isEmpty(note.video)) {
            toast("这篇笔记没有视频");
            return;
        }
        host.startNativeMediaDownload(note.video, safeName(note.title, "笔记") + ".mp4", "video/mp4");
        toast("已开始下载原视频\n保存到 Download/ruda");
    }

    /* ================= 导出 ================= */

    private void exportAsync(final MainActivity host, final Note note, final String type) {
        toast("正在生成" + ("md".equals(type) ? " Markdown" : ("png".equals(type) ? "长图" : " PDF")) + "…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String result = null;
                try {
                    if ("md".equals(type)) {
                        result = writeBytes(safeName(note.title, "笔记") + ".md", "text/markdown",
                                note.toMarkdown().getBytes("UTF-8"));
                    } else {
                        Bitmap bitmap = renderLongImage(note);
                        if (bitmap == null) {
                            throw new IllegalStateException("没有可渲染的内容");
                        }
                        if ("png".equals(type)) {
                            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, buffer);
                            result = writeBytes(safeName(note.title, "笔记") + ".png", "image/png",
                                    buffer.toByteArray());
                        } else {
                            result = writePdf(safeName(note.title, "笔记") + ".pdf", bitmap);
                        }
                        bitmap.recycle();
                    }
                } catch (Throwable e) {
                    AppLog.e("NoteToolkit", "export " + type + " failed", e);
                    result = null;
                }
                final String name = result;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (name == null) {
                            toast("导出失败，换个笔记再试");
                        } else {
                            String extra;
                            if ("md".equals(type)) {
                                extra = note.images.isEmpty()
                                        ? "\n这篇没有抽取到图片"
                                        : "\n已写入 " + note.images.size() + " 条图片链接";
                            } else {
                                extra = lastImageBlocks > 0
                                        ? "\n已画入 " + lastImageBlocks + " 块图片"
                                        : "\n图片下载失败，只导出了文字";
                            }
                            toast("已导出 " + name + extra + "\n保存到 Download/ruda");
                        }
                    }
                });
            }
        }, "note-export").start();
    }

    private Bitmap renderLongImage(Note note) {
        int width = LONG_IMAGE_WIDTH;
        int contentWidth = width - LONG_IMAGE_PADDING * 2;

        TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.rgb(24, 24, 26));
        titlePaint.setTextSize(50f);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        TextPaint metaPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        metaPaint.setColor(Color.rgb(136, 136, 142));
        metaPaint.setTextSize(26f);

        TextPaint bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(Color.rgb(38, 38, 42));
        bodyPaint.setTextSize(32f);

        TextPaint tagPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tagPaint.setColor(brand);
        tagPaint.setTextSize(28f);

        TextPaint commentPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        commentPaint.setColor(Color.rgb(52, 52, 56));
        commentPaint.setTextSize(28f);

        List<Object> head = new ArrayList<>();
        List<Integer> headGaps = new ArrayList<>();
        addBlock(head, headGaps, TextUtils.isEmpty(note.title) ? null
                : layout(note.title, titlePaint, contentWidth, 1.3f), dp(18));

        StringBuilder meta = new StringBuilder();
        if (!TextUtils.isEmpty(note.author)) {
            meta.append(note.author);
        }
        if (note.time > 0) {
            if (meta.length() > 0) {
                meta.append("  ·  ");
            }
            meta.append(formatDate(note.time));
        }
        addBlock(head, headGaps, meta.length() == 0 ? null
                : layout(meta.toString(), metaPaint, contentWidth, 1.3f), dp(24));
        addBlock(head, headGaps, TextUtils.isEmpty(note.desc) ? null
                : layout(note.desc, bodyPaint, contentWidth, 1.55f), dp(22));

        List<Bitmap> images = new ArrayList<>();
        int fetched = 0;
        for (int i = 0; i < note.images.size() && i < MAX_EXPORT_IMAGES; i++) {
            Bitmap bitmap = fetchBitmap(note.images.get(i), contentWidth, MAX_IMAGE_HEIGHT);
            if (bitmap == null) {
                continue;
            }
            fetched++;
            /* 超高的长图切片后连续排下去，比整张等比缩成一条更清楚 */
            sliceInto(images, bitmap, MAX_IMAGE_HEIGHT);
        }
        lastImageBlocks = images.size();
        AppLog.i("NoteToolkit", "export images=" + note.images.size()
                + " fetched=" + fetched + " blocks=" + images.size());

        List<Object> tail = new ArrayList<>();
        List<Integer> tailGaps = new ArrayList<>();
        if (!note.tags.isEmpty()) {
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < note.tags.size(); i++) {
                builder.append('#').append(note.tags.get(i)).append("  ");
            }
            addBlock(tail, tailGaps, layout(builder.toString().trim(), tagPaint, contentWidth, 1.5f), dp(20));
        }
        if (!note.comments.isEmpty()) {
            addBlock(tail, tailGaps, layout("精选评论", titlePaintSmall(), contentWidth, 1.3f), dp(10));
            for (int i = 0; i < note.comments.size() && i < 12; i++) {
                Note.Comment comment = note.comments.get(i);
                addBlock(tail, tailGaps, layout(comment.user + "：" + comment.content,
                        commentPaint, contentWidth, 1.5f), dp(12));
            }
        }
        addBlock(tail, tailGaps, layout("由小红笺导出 · " + note.url,
                metaPaint, contentWidth, 1.3f), dp(10));

        int headHeight = sumBlocks(head, headGaps);
        int tailHeight = sumBlocks(tail, tailGaps);
        int gap = dp(18);
        int available = MAX_LONG_IMAGE_HEIGHT - LONG_IMAGE_PADDING * 2 - headHeight - tailHeight;

        /* 图片太多就把张数压下来，剩下的按剩余高度等比缩放，避免整张图过大导致 OOM */
        while (images.size() > 1 && available - images.size() * gap < images.size() * dp(160)) {
            Bitmap removed = images.remove(images.size() - 1);
            removed.recycle();
        }
        int imageSpace = Math.max(dp(320), available - images.size() * gap);
        int totalImageHeight = 0;
        for (int i = 0; i < images.size(); i++) {
            totalImageHeight += images.get(i).getHeight();
        }
        if (totalImageHeight > imageSpace && totalImageHeight > 0) {
            float factor = imageSpace / (float) totalImageHeight;
            for (int i = 0; i < images.size(); i++) {
                Bitmap bitmap = images.get(i);
                int height = Math.max(dp(120), Math.round(bitmap.getHeight() * factor));
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap, contentWidth, height, true);
                if (scaled != bitmap) {
                    bitmap.recycle();
                }
                images.set(i, scaled);
            }
            totalImageHeight = imageSpace;
        }

        int total = LONG_IMAGE_PADDING * 2 + headHeight + tailHeight
                + (images.size() > 0 ? totalImageHeight + images.size() * gap : 0);
        total = Math.max(total, LONG_IMAGE_PADDING * 2 + dp(200));

        Bitmap output = Bitmap.createBitmap(width, total, Bitmap.Config.RGB_565);
        Canvas canvas = new Canvas(output);
        canvas.drawColor(Color.WHITE);

        int y = LONG_IMAGE_PADDING;
        for (int i = 0; i < head.size(); i++) {
            y = drawBlock(canvas, head.get(i), y, headGaps.get(i), contentWidth);
        }
        for (int i = 0; i < images.size(); i++) {
            Bitmap bitmap = images.get(i);
            if (y + bitmap.getHeight() > total) {
                break;
            }
            canvas.drawBitmap(bitmap, LONG_IMAGE_PADDING, y, null);
            y += bitmap.getHeight() + gap;
        }
        for (int i = 0; i < tail.size(); i++) {
            y = drawBlock(canvas, tail.get(i), y, tailGaps.get(i), contentWidth);
        }
        for (int i = 0; i < images.size(); i++) {
            images.get(i).recycle();
        }
        return output;
    }

    private void addBlock(List<Object> blocks, List<Integer> gaps, Object block, int gap) {
        if (block == null) {
            return;
        }
        blocks.add(block);
        gaps.add(gap);
    }

    private int sumBlocks(List<Object> blocks, List<Integer> gaps) {
        int height = 0;
        for (int i = 0; i < blocks.size(); i++) {
            height += heightOf(blocks.get(i)) + gaps.get(i);
        }
        return height;
    }

    private int drawBlock(Canvas canvas, Object block, int y, int gap, int contentWidth) {
        if (block instanceof StaticLayout) {
            canvas.save();
            canvas.translate(LONG_IMAGE_PADDING, y);
            ((StaticLayout) block).draw(canvas);
            canvas.restore();
            return y + heightOf(block) + gap;
        }
        if (block instanceof Bitmap) {
            canvas.drawBitmap((Bitmap) block, LONG_IMAGE_PADDING, y, null);
            return y + heightOf(block) + gap;
        }
        return y;
    }

    private TextPaint titlePaintSmall() {
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.rgb(24, 24, 26));
        paint.setTextSize(34f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        return paint;
    }

    private StaticLayout layout(String text, TextPaint paint, int width, float spacing) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
                .setLineSpacing(0f, spacing)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .build();
    }

    private int heightOf(Object block) {
        if (block instanceof StaticLayout) {
            return ((StaticLayout) block).getHeight();
        }
        if (block instanceof Bitmap) {
            return ((Bitmap) block).getHeight();
        }
        return 0;
    }

    /* 同一张图的小红书 CDN 地址有好几种写法：带 webp 样式、去样式、http/https。
       2.1.3 只试一种（去样式 + https），拿不到就静默返回 null，
       表现就是导出文件里一张图都没有。这里把几种写法都试一遍，并记日志。 */
    private Bitmap fetchBitmap(String url, int targetWidth, int maxHeight) {
        String[] candidates = imageCandidates(url);
        for (int i = 0; i < candidates.length; i++) {
            byte[] bytes = fetchBytes(candidates[i]);
            if (bytes == null || bytes.length == 0) {
                continue;
            }
            Bitmap bitmap = decodeImage(bytes, targetWidth, maxHeight, candidates[i]);
            if (bitmap != null) {
                if (i > 0) {
                    AppLog.i("NoteToolkit", "image ok via variant#" + i);
                }
                return bitmap;
            }
        }
        AppLog.i("NoteToolkit", "image all variants failed " + AppLog.safeUrl(url));
        return null;
    }

    private String[] imageCandidates(String url) {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        if (TextUtils.isEmpty(url)) {
            return new String[0];
        }
        String base = url.trim();
        int bang = base.indexOf('!');
        if (bang > 0) {
            base = base.substring(0, bang);
        }
        String https = toScheme(base, "https");
        String http = toScheme(base, "http");
        /* 先用站点自己在用的 webp 样式，体积小、命中率高 */
        set.add(https + IMAGE_STYLE_WEBP);
        set.add(https + IMAGE_STYLE_DETAIL);
        set.add(https);
        /* 少数 CDN 节点只认 http，网络安全配置已放行 xhscdn */
        set.add(http + IMAGE_STYLE_WEBP);
        set.add(http);
        return set.toArray(new String[0]);
    }

    private String toScheme(String url, String scheme) {
        int index = url.indexOf("://");
        if (index < 0) {
            return scheme + "://" + url;
        }
        return scheme + url.substring(index);
    }

    private Bitmap decodeImage(byte[] bytes, int targetWidth, int maxHeight, String tag) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                AppLog.i("NoteToolkit", "image decode bounds failed " + AppLog.safeUrl(tag)
                        + " len=" + bytes.length + " mime=" + bounds.outMimeType);
                return null;
            }
            int sample = 1;
            while (bounds.outWidth / sample > targetWidth * 2) {
                sample *= 2;
            }
            while ((long) (bounds.outWidth / sample) * (bounds.outHeight / sample) > MAX_DECODE_PIXELS) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            if (bitmap == null) {
                /* webp / jpeg 都能吃 RGB_565，个别带透明通道的图会失败，换 ARGB 再来一次 */
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            }
            if (bitmap == null) {
                AppLog.i("NoteToolkit", "image decode failed " + AppLog.safeUrl(tag)
                        + " " + bounds.outWidth + "x" + bounds.outHeight
                        + " len=" + bytes.length + " mime=" + bounds.outMimeType);
                return null;
            }
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            if (width > targetWidth) {
                height = Math.max(1, Math.round(height * (targetWidth / (float) width)));
                width = targetWidth;
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap, width, height, true);
                if (scaled != bitmap) {
                    bitmap.recycle();
                }
                bitmap = scaled;
            }
            AppLog.i("NoteToolkit", "image ok " + bitmap.getWidth() + "x" + bitmap.getHeight()
                    + " mime=" + bounds.outMimeType);
            return bitmap;
        } catch (Throwable e) {
            AppLog.e("NoteToolkit", "image decode throw " + AppLog.safeUrl(tag), e);
            return null;
        }
    }

    /* 一张特别高的长图切成若干块，避免一张超大 bitmap 撑爆内存，也避免被等比压成一条 */
    private void sliceInto(List<Bitmap> out, Bitmap bitmap, int maxHeight) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        if (height <= maxHeight || maxHeight <= 0) {
            out.add(bitmap);
            return;
        }
        int offset = 0;
        int pieces = 0;
        while (offset < height && pieces < 12) {
            int sliceHeight = Math.min(maxHeight, height - offset);
            Bitmap slice = Bitmap.createBitmap(bitmap, 0, offset, width, sliceHeight);
            out.add(slice);
            offset += sliceHeight;
            pieces++;
        }
        bitmap.recycle();
    }

    private byte[] fetchBytes(String url) {
        String current = url;
        for (int hop = 0; hop < 4; hop++) {
            HttpURLConnection connection = null;
            InputStream input = null;
            try {
                connection = (HttpURLConnection) new URL(current).openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(10000);
                /* 自己跟跳转：http -> https 的跨协议跳转系统不跟 */
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("User-Agent", DESKTOP_UA);
                connection.setRequestProperty("Referer", "https://www.xiaohongshu.com/");
                /* 只声明这三种：声明 avif 时 CDN 会回 AVIF，BitmapFactory 解不了 */
                connection.setRequestProperty("Accept", "image/webp,image/jpeg,image/png");
                String cookie = CookieManager.getInstance().getCookie(current);
                if (!TextUtils.isEmpty(cookie)) {
                    connection.setRequestProperty("Cookie", cookie);
                }
                int code = connection.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = connection.getHeaderField("Location");
                    connection.disconnect();
                    connection = null;
                    if (TextUtils.isEmpty(location)) {
                        return null;
                    }
                    current = new URL(new URL(current), location).toString();
                    continue;
                }
                if (code < 200 || code >= 300) {
                    AppLog.i("NoteToolkit", "image http " + code + " " + AppLog.safeUrl(current));
                    return null;
                }
                input = connection.getInputStream();
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[16384];
                int read;
                int total = 0;
                while ((read = input.read(chunk)) > 0) {
                    total += read;
                    if (total > 12 * 1024 * 1024) {
                        AppLog.i("NoteToolkit", "image too large " + AppLog.safeUrl(current));
                        return null;
                    }
                    buffer.write(chunk, 0, read);
                }
                return buffer.toByteArray();
            } catch (Throwable e) {
                AppLog.i("NoteToolkit", "image fetch error " + AppLog.safeUrl(current)
                        + " " + e.getClass().getSimpleName());
                return null;
            } finally {
                if (input != null) {
                    try {
                        input.close();
                    } catch (Throwable ignored) {
                    }
                }
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
        return null;
    }

    private String writePdf(String name, Bitmap bitmap) throws Exception {
        PdfDocument document = new PdfDocument();
        int pageWidth = 595;
        int pageHeight = 842;
        int margin = 24;
        int contentWidth = pageWidth - margin * 2;
        float scale = contentWidth / (float) bitmap.getWidth();
        int sliceHeight = Math.max(1, (int) ((pageHeight - margin * 2) / scale));
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        int page = 1;
        for (int top = 0; top < bitmap.getHeight(); top += sliceHeight) {
            int height = Math.min(sliceHeight, bitmap.getHeight() - top);
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, page).create();
            PdfDocument.Page pdfPage = document.startPage(info);
            Canvas canvas = pdfPage.getCanvas();
            canvas.drawColor(Color.WHITE);
            Rect src = new Rect(0, top, bitmap.getWidth(), top + height);
            Rect dst = new Rect(margin, margin, margin + contentWidth, margin + Math.round(height * scale));
            canvas.drawBitmap(bitmap, src, dst, paint);
            document.finishPage(pdfPage);
            page++;
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        document.writeTo(buffer);
        document.close();
        return writeBytes(name, "application/pdf", buffer.toByteArray());
    }

    /* ================= 落盘 ================= */

    private String writeBytes(String name, String mime, byte[] data) throws Exception {
        OutputStream output = null;
        Uri uri = null;
        File file = null;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put("_display_name", name);
                values.put("mime_type", mime);
                values.put("relative_path", Environment.DIRECTORY_DOWNLOADS + "/ruda");
                values.put("is_pending", 1);
                uri = activity.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) {
                    throw new IllegalStateException("无法创建文件");
                }
                output = activity.getContentResolver().openOutputStream(uri, "w");
            } else {
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (dir == null || activity.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") != 0) {
                    dir = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                }
                if (dir == null) {
                    dir = activity.getFilesDir();
                }
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new IllegalStateException("无法创建目录");
                }
                file = new File(dir, name);
                output = new FileOutputStream(file);
            }
            if (output == null) {
                throw new IllegalStateException("无法写入文件");
            }
            output.write(data);
            output.flush();
            output.close();
            output = null;
            if (uri != null) {
                ContentValues done = new ContentValues();
                done.put("is_pending", 0);
                activity.getContentResolver().update(uri, done, null, null);
            } else if (file != null) {
                MediaScannerConnection.scanFile(activity,
                        new String[]{file.getAbsolutePath()}, new String[]{mime}, null);
            }
            return name;
        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /* ================= 收藏夹 ================= */

    private void handleFavorites(MainActivity host, String json) {
        try {
            JSONObject object = new JSONObject(json);
            JSONArray array = object.optJSONArray("items");
            if (array == null || array.length() == 0) {
                toast("没有采集到条目，先打开自己的收藏夹页面再试");
                return;
            }
            StringBuilder markdown = new StringBuilder();
            StringBuilder csv = new StringBuilder();
            markdown.append("# 收藏夹导出\n\n");
            markdown.append("> 共 ").append(array.length()).append(" 条 · ")
                    .append(formatDate(System.currentTimeMillis())).append("\n\n");
            csv.append("标题,作者,链接\n");
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String title = item.optString("title", "").replace("\n", " ").trim();
                String author = item.optString("author", "").replace("\n", " ").trim();
                String url = item.optString("url", "");
                markdown.append(i + 1).append(". [").append(title).append("](").append(url).append(")");
                if (!author.isEmpty()) {
                    markdown.append(" — ").append(author);
                }
                markdown.append('\n');
                csv.append('"').append(title.replace("\"", "\"\"")).append("\",\"")
                        .append(author.replace("\"", "\"\"")).append("\",\"")
                        .append(url).append("\"\n");
            }
            String stamp = new SimpleDateFormat("MMdd-HHmm", Locale.CHINA).format(new Date());
            String md = writeBytes("收藏夹-" + stamp + ".md", "text/markdown",
                    markdown.toString().getBytes("UTF-8"));
            writeBytes("收藏夹-" + stamp + ".csv", "text/csv", csv.toString().getBytes("UTF-8"));
            toast("已导出 " + array.length() + " 条\n" + md + " 与同名 csv");
        } catch (Throwable e) {
            AppLog.e("NoteToolkit", "favorites export failed", e);
            toast("导出失败：" + e.getMessage());
        }
    }

    /* ================= 工具 ================= */

    private void copyText(String text, String message) {
        if (TextUtils.isEmpty(text)) {
            toast("没有可复制的内容");
            return;
        }
        try {
            ClipboardManager manager = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (manager != null) {
                manager.setPrimaryClip(ClipData.newPlainText("小红笺", text));
            }
            toast(message);
        } catch (Throwable e) {
            toast("复制失败");
        }
    }

    private void toast(final String message) {
        main.post(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private static String safeName(String title, String fallback) {
        String name = TextUtils.isEmpty(title) ? fallback : title.trim();
        name = name.replaceAll("[\\\\/:*?\"<>|\\r\\n]", " ").replaceAll("\\s+", " ").trim();
        if (name.length() == 0) {
            name = fallback;
        }
        if (name.length() > 40) {
            name = name.substring(0, 40);
        }
        return name;
    }

    private static String formatDate(long ms) {
        if (ms <= 0) {
            return "";
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date(ms));
    }

    /* ================= 数据结构 ================= */

    static final class Note {
        String url = "";
        String title = "";
        String desc = "";
        String author = "";
        long time;
        String video = "";
        String summary = "";
        final List<String> images = new ArrayList<>();
        final List<String> tags = new ArrayList<>();
        final List<Comment> comments = new ArrayList<>();

        static final class Comment {
            String user = "";
            String content = "";
            String likes = "";
        }

        static Note parse(String json) {
            try {
                JSONObject object = new JSONObject(json);
                Note note = new Note();
                note.url = object.optString("url", "");
                note.title = object.optString("title", "");
                note.desc = object.optString("desc", "");
                note.author = object.optString("author", "");
                note.time = object.optLong("time", 0);
                note.video = object.optString("video", "");
                note.summary = object.optString("summary", "");
                JSONArray images = object.optJSONArray("images");
                if (images != null) {
                    for (int i = 0; i < images.length(); i++) {
                        String url = images.optString(i, "");
                        if (!TextUtils.isEmpty(url)) {
                            note.images.add(url);
                        }
                    }
                }
                JSONArray tags = object.optJSONArray("tags");
                if (tags != null) {
                    for (int i = 0; i < tags.length(); i++) {
                        String tag = tags.optString(i, "");
                        if (!TextUtils.isEmpty(tag)) {
                            note.tags.add(tag);
                        }
                    }
                }
                JSONArray comments = object.optJSONArray("comments");
                if (comments != null) {
                    for (int i = 0; i < comments.length(); i++) {
                        JSONObject item = comments.optJSONObject(i);
                        if (item == null) {
                            continue;
                        }
                        Comment comment = new Comment();
                        comment.user = item.optString("user", "");
                        comment.content = item.optString("content", "");
                        comment.likes = item.optString("likes", "");
                        if (!TextUtils.isEmpty(comment.content)) {
                            note.comments.add(comment);
                        }
                    }
                }
                if (TextUtils.isEmpty(note.title) && TextUtils.isEmpty(note.desc)) {
                    return null;
                }
                return note;
            } catch (Throwable e) {
                return null;
            }
        }

        String plainText(boolean withTags) {
            StringBuilder builder = new StringBuilder();
            if (!TextUtils.isEmpty(title)) {
                builder.append(title).append("\n\n");
            }
            builder.append(desc.replaceAll("\\n{3,}", "\n\n").trim());
            if (withTags && !tags.isEmpty()) {
                builder.append("\n\n");
                for (int i = 0; i < tags.size(); i++) {
                    builder.append('#').append(tags.get(i)).append(' ');
                }
            }
            return builder.toString().trim();
        }

        String toMarkdown() {
            StringBuilder builder = new StringBuilder();
            builder.append("# ").append(TextUtils.isEmpty(title) ? "无标题笔记" : title).append("\n\n");
            if (!TextUtils.isEmpty(author) || time > 0) {
                builder.append("> ");
                if (!TextUtils.isEmpty(author)) {
                    builder.append(author);
                }
                if (time > 0) {
                    builder.append(" · ").append(formatDate(time));
                }
                builder.append("\n>\n> 原笔记：").append(url).append("\n\n");
            }
            builder.append(desc).append("\n\n");
            for (int i = 0; i < images.size(); i++) {
                builder.append("![图片").append(i + 1).append("](").append(images.get(i)).append(")\n\n");
            }
            if (!TextUtils.isEmpty(video)) {
                builder.append("视频源文件：").append(video).append("\n\n");
            }
            if (!tags.isEmpty()) {
                builder.append("**标签**：");
                for (int i = 0; i < tags.size(); i++) {
                    builder.append('#').append(tags.get(i)).append(' ');
                }
                builder.append("\n\n");
            }
            if (!comments.isEmpty()) {
                builder.append("## 精选评论\n\n");
                for (int i = 0; i < comments.size() && i < 20; i++) {
                    Comment comment = comments.get(i);
                    builder.append("- **").append(comment.user).append("**：")
                            .append(comment.content);
                    if (!TextUtils.isEmpty(comment.likes)) {
                        builder.append("（").append(comment.likes).append(" 赞）");
                    }
                    builder.append('\n');
                }
                builder.append('\n');
            }
            builder.append("---\n\n由小红笺导出\n");
            return builder.toString();
        }
    }
}
