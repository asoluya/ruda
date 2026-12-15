package com.ruda.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 2.0.18：剪贴板里发现小红书笔记链接时的预览弹窗。
 *
 * 原来是一个系统 AlertDialog 只问「是否进入」，现在改成应用内卡片：
 * 封面首图 + 笔记标题，配色跟随主题色与深色模式。
 *
 * 2.0.19 修两处读不到数据的问题：
 * 1. 探测用的 WebView 原来走系统默认 UA（带 wv 标志），小红书会把它当成
 *    内置浏览器，直接给「打开 App」引导页，页面上没有标题也没有首图。
 *    现在和主 WebView 用同一个桌面 UA，并共享同一份 Cookie。
 * 2. 图片地址经常是 http://sns-webpic-qc.xhscdn.com/...，应用只放行了
 *    xiaohongshu.com 的明文流量，直接下载会失败，封面永远是空的。
 *    现在统一升级成 https 再下，失败再退回原地址。
 *
 * 除了隐藏 WebView，这里还并行跑一条纯 HTTP 通道：带登录 Cookie 直接抓
 * 笔记页 HTML，从 og 标签和 __INITIAL_STATE__ 里读标题与首图。两条通道
 * 谁先拿到谁先上屏，互相补位。
 */
public final class NoteLinkPreview {

    public interface OnOpenListener {
        void onOpen(String url);
    }

    /* 与 MainActivity 的 DESKTOP_USER_AGENT 保持一致 */
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";

    private static final long DEADLINE_MS = 9000L;
    private static final int[] EXTRACT_DELAYS = {0, 600, 1300, 2200, 3400, 5000};

    private NoteLinkPreview() {
    }

    /* 一次预览的共享状态：两条通道都往这里写，避免相互覆盖 */
    private static final class State {
        boolean released;
        boolean titleDone;
        boolean authorDone;
        boolean imageAsked;
        boolean coverDone;
        int coverTries;
        String resolved;
    }

    public static void show(final Activity activity, final boolean dark, final int brandColor,
                            final String link, final OnOpenListener listener) {
        if (activity == null || activity.isFinishing() || TextUtils.isEmpty(link)) {
            return;
        }
        final int cardColor = dark ? Color.rgb(24, 24, 24) : Color.WHITE;
        final int primaryText = dark ? Color.rgb(240, 240, 240) : Color.rgb(28, 28, 28);
        final int secondaryText = dark ? Color.rgb(150, 150, 150) : Color.rgb(128, 128, 128);
        final int subtleColor = dark ? Color.rgb(46, 46, 46) : Color.rgb(243, 244, 246);
        final int brand = brandColor;

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(cardColor);
        cardBg.setCornerRadius(dp(activity, 20));
        card.setBackground(cardBg);

        /* 封面区：加载中显示主题色渐隐底 + 转圈，读到首图后淡入 */
        final FrameLayout coverBox = new FrameLayout(activity);
        GradientDrawable coverBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{ThemeColor.softColor(brand, dark), cardColor});
        coverBg.setCornerRadii(new float[]{dp(activity, 20), dp(activity, 20),
                dp(activity, 20), dp(activity, 20), 0, 0, 0, 0});
        coverBox.setBackground(coverBg);
        clipTopRounded(coverBox, dp(activity, 20));

        final ImageView cover = new ImageView(activity);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setAlpha(0f);
        coverBox.addView(cover, new FrameLayout.LayoutParams(-1, -1));

        final ProgressBar spinner = new ProgressBar(activity);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(
                dark ? Color.rgb(200, 200, 200) : brand));
        FrameLayout.LayoutParams spinnerLp = new FrameLayout.LayoutParams(
                dp(activity, 26), dp(activity, 26));
        spinnerLp.gravity = Gravity.CENTER;
        coverBox.addView(spinner, spinnerLp);

        final TextView coverHint = new TextView(activity);
        coverHint.setText("正在读取笔记…");
        coverHint.setTextColor(dark ? Color.rgb(190, 190, 190) : Color.rgb(120, 120, 120));
        coverHint.setTextSize(12.0f);
        FrameLayout.LayoutParams hintLp = new FrameLayout.LayoutParams(-2, -2);
        hintLp.gravity = Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM;
        hintLp.bottomMargin = dp(activity, 14);
        coverBox.addView(coverHint, hintLp);

        card.addView(coverBox, new LinearLayout.LayoutParams(-1, dp(activity, 200)));

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(activity, 18), dp(activity, 14), dp(activity, 18), dp(activity, 16));

        final TextView titleView = new TextView(activity);
        titleView.setText("小红书笔记");
        titleView.setTextColor(primaryText);
        titleView.setTextSize(16.0f);
        titleView.setTypeface(null, 1);
        titleView.setMaxLines(3);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setLineSpacing(dp(activity, 3), 1.0f);
        body.addView(titleView, new LinearLayout.LayoutParams(-1, -2));

        final TextView metaView = new TextView(activity);
        metaView.setText("点开可以直接看全文");
        metaView.setTextColor(secondaryText);
        metaView.setTextSize(12.0f);
        metaView.setMaxLines(1);
        metaView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(-1, -2);
        metaLp.topMargin = dp(activity, 6);
        body.addView(metaView, metaLp);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, dp(activity, 44));
        actionsLp.topMargin = dp(activity, 16);
        body.addView(actions, actionsLp);

        Button cancel = new Button(activity);
        cancel.setText("取消");
        cancel.setTextColor(secondaryText);
        cancel.setTextSize(15.0f);
        cancel.setAllCaps(false);
        cancel.setStateListAnimator(null);
        cancel.setBackground(rounded(subtleColor, dp(activity, 22)));
        actions.addView(cancel, new LinearLayout.LayoutParams(0, -1, 1.0f));

        Button open = new Button(activity);
        open.setText("打开笔记");
        open.setTextColor(ThemeColor.onPrimary(brand));
        open.setTextSize(15.0f);
        open.setAllCaps(false);
        open.setStateListAnimator(null);
        open.setBackground(rounded(brand, dp(activity, 22)));
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(0, -1, 1.0f);
        openLp.leftMargin = dp(activity, 10);
        actions.addView(open, openLp);

        card.addView(body, new LinearLayout.LayoutParams(-1, -2));

        dialog.setContentView(card);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            int width = Math.round(
                    activity.getResources().getDisplayMetrics().widthPixels * 0.88f);
            window.setLayout(width, -2);
        }

        final Handler main = new Handler(Looper.getMainLooper());
        final State state = new State();
        state.resolved = link;
        final WebView[] probeRef = new WebView[]{null};
        final String script = readAsset(activity, "ruda_note_probe.js");

        final Runnable cleanup = new Runnable() {
            @Override
            public void run() {
                if (state.released) {
                    return;
                }
                state.released = true;
                WebView probe = probeRef[0];
                probeRef[0] = null;
                if (probe != null) {
                    try {
                        ViewGroup parent = (ViewGroup) probe.getParent();
                        if (parent != null) {
                            parent.removeView(probe);
                        }
                        probe.stopLoading();
                        probe.loadUrl("about:blank");
                        probe.destroy();
                    } catch (Throwable e) {
                        AppLog.e("NotePreview", "destroy probe failed", e);
                    }
                }
            }
        };

        /* 结果回调：两条通道读到的标题 / 首图 / 作者都回到这里，谁先到谁先上屏 */
        final ExtractSink sink = new ExtractSink() {
            @Override
            public void onData(String title, String image, String author, String url) {
                if (state.released) {
                    return;
                }
                if (!TextUtils.isEmpty(url) && url.indexOf("xiaohongshu.com") >= 0) {
                    state.resolved = url;
                }
                if (!state.titleDone && !TextUtils.isEmpty(title) && !isJunkTitle(title)) {
                    state.titleDone = true;
                    titleView.setText(title);
                    AppLog.i("NotePreview", "title ok len=" + title.length());
                    if (!state.coverDone) {
                        coverHint.setText("正在加载封面…");
                    }
                }
                if (!state.authorDone && !TextUtils.isEmpty(author)) {
                    state.authorDone = true;
                    metaView.setText(author + " · 小红书笔记");
                } else if (state.titleDone && TextUtils.isEmpty(author)) {
                    metaView.setText("小红书笔记 · 点开查看全文");
                }
                if (!state.imageAsked && !TextUtils.isEmpty(image) && state.coverTries < 3) {
                    state.imageAsked = true;
                    state.coverTries++;
                    AppLog.i("NotePreview", "cover try#" + state.coverTries
                            + " url=" + AppLog.safeUrl(image));
                    loadCover(activity, image, state.resolved, cover, spinner, coverHint,
                            main, state);
                }
            }
        };
        pending = sink;

        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialogInterface) {
                if (pending == sink) {
                    pending = null;
                }
                cleanup.run();
            }
        });

        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                dialog.dismiss();
            }
        });
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                final String target = state.resolved;
                dialog.dismiss();
                if (listener != null) {
                    listener.onOpen(target);
                }
            }
        });

        /* 到点还没读到封面就收工，别再转圈 */
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (state.released || state.coverDone) {
                    return;
                }
                state.coverDone = true;
                spinner.setVisibility(View.GONE);
                coverHint.setText(state.titleDone
                        ? "没能读取到封面，点开笔记可以直接看"
                        : "没能读取到笔记信息，点开可以直接看");
            }
        }, DEADLINE_MS);

        /* 通道一：纯 HTTP 抓页面。带登录 Cookie，通常一两秒就有结果 */
        startHttpProbe(link, main, sink, state);

        /* 通道二：隐藏 WebView 兜底，跑得通就拿它补封面 */
        startWebViewProbe(activity, link, script, main, sink, state, probeRef);
    }

    /* ------------------------------------------------------------------ */

    private interface ExtractSink {
        void onData(String title, String image, String author, String url);
    }

    /* 当前弹窗的结果接收器：同一时间只会有一个预览弹窗 */
    private static volatile ExtractSink pending;

    private static void startHttpProbe(final String link, final Handler main,
                                       final ExtractSink sink, final State state) {
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    FetchResult result = fetch(link);
                    if (result == null) {
                        AppLog.i("NotePreview", "http probe no result");
                        return;
                    }
                    if (result.url != null && result.url.indexOf("/login") >= 0) {
                        AppLog.i("NotePreview", "http probe hit login wall");
                        return;
                    }
                    NoteMeta meta = parse(result.html);
                    if (meta.isEmpty()) {
                        AppLog.i("NotePreview", "http probe empty, htmlLen="
                                + (result.html == null ? 0 : result.html.length()));
                        return;
                    }
                    final String title = meta.title;
                    final String image = meta.image;
                    final String author = meta.author;
                    final String url = result.url;
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!state.released) {
                                sink.onData(title, image, author, url);
                            }
                        }
                    });
                } catch (Throwable e) {
                    AppLog.e("NotePreview", "http probe failed", e);
                }
            }
        }, "note-http-probe");
        thread.start();
    }

    private static void startWebViewProbe(final Activity activity, final String link,
                                          final String script, final Handler main,
                                          final ExtractSink sink, final State state,
                                          final WebView[] probeRef) {
        WebView probe;
        try {
            probe = new WebView(activity);
        } catch (Throwable e) {
            AppLog.e("NotePreview", "create probe webview failed", e);
            return;
        }
        probeRef[0] = probe;
        WebSettings settings = probe.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        /* 关键：和主 WebView 同一个桌面 UA，否则小红书给的是「打开 App」页 */
        settings.setUserAgentString(DESKTOP_UA);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        try {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        } catch (Throwable ignored) {
        }
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        try {
            cookieManager.setAcceptThirdPartyCookies(probe, true);
        } catch (Throwable ignored) {
        }

        probe.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (url != null && url.indexOf("xiaohongshu.com") >= 0) {
                    state.resolved = url;
                }
                AppLog.i("NotePreview", "probe finished " + AppLog.safeUrl(url));
                if (state.released || script.isEmpty()) {
                    return;
                }
                for (int i = 0; i < EXTRACT_DELAYS.length; i++) {
                    final int delay = EXTRACT_DELAYS[i];
                    view.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            extract(probeRef, state, script, sink);
                        }
                    }, delay);
                }
            }
        });

        /* 放进窗口里但压到几乎透明：要真实尺寸页面才会排版、图片才会解码。
           Dialog 在更上层的窗口，所以用户看不到它。 */
        View anchor = activity.findViewById(android.R.id.content);
        if (anchor instanceof ViewGroup) {
            try {
                FrameLayout.LayoutParams probeLp = new FrameLayout.LayoutParams(
                        dp(activity, 320), dp(activity, 520));
                probeLp.leftMargin = 0;
                probeLp.topMargin = 0;
                probe.setAlpha(0.01f);
                probe.setClickable(false);
                probe.setFocusable(false);
                ((ViewGroup) anchor).addView(probe, probeLp);
            } catch (Throwable e) {
                AppLog.e("NotePreview", "attach probe failed", e);
            }
        }

        probe.loadUrl(link);
    }

    private static void extract(final WebView[] probeRef, final State state,
                                final String script, final ExtractSink sink) {
        final WebView probe = probeRef[0];
        if (probe == null || state.released || script.isEmpty()) {
            return;
        }
        try {
            probe.evaluateJavascript(script, new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String value) {
                    if (state.released) {
                        return;
                    }
                    String json = unwrapJsonString(value);
                    if (json == null || json.isEmpty()) {
                        return;
                    }
                    try {
                        JSONObject object = new JSONObject(json);
                        String title = object.optString("t", "");
                        String image = object.optString("i", "");
                        String author = object.optString("a", "");
                        String url = object.optString("u", "");
                        AppLog.i("NotePreview", "probe js title=" + (title.isEmpty() ? "-" : "yes")
                                + " image=" + (image.isEmpty() ? "-" : "yes"));
                        sink.onData(title, image, author, url);
                    } catch (Throwable e) {
                        AppLog.e("NotePreview", "parse probe json failed", e);
                    }
                }
            });
        } catch (Throwable e) {
            AppLog.e("NotePreview", "evaluate probe js failed", e);
        }
    }

    /* evaluateJavascript 返回的是一段 JSON 字符串字面量，先解出字符串本体 */
    private static String unwrapJsonString(String raw) {
        if (raw == null || raw.equals("null")) {
            return null;
        }
        try {
            return new JSONArray("[" + raw + "]").getString(0);
        } catch (Throwable e) {
            return null;
        }
    }

    /* ------------------------------------------------------------------ */
    /* 纯 HTTP 通道                                                        */
    /* ------------------------------------------------------------------ */

    private static final class FetchResult {
        final String url;
        final String html;

        FetchResult(String url, String html) {
            this.url = url;
            this.html = html;
        }
    }

    private static final class NoteMeta {
        String title = "";
        String image = "";
        String author = "";

        boolean isEmpty() {
            return TextUtils.isEmpty(title) && TextUtils.isEmpty(image);
        }
    }

    /* 手动跟随 302：每跳都按当前域名取 Cookie，短链才能跟到笔记页 */
    private static FetchResult fetch(String url) {
        String current = url;
        for (int hop = 0; hop < 8; hop++) {
            HttpURLConnection connection = null;
            InputStream input = null;
            try {
                connection = (HttpURLConnection) new URL(current).openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("User-Agent", DESKTOP_UA);
                connection.setRequestProperty("Accept",
                        "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
                connection.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
                String cookie = CookieManager.getInstance().getCookie(current);
                if (!TextUtils.isEmpty(cookie)) {
                    connection.setRequestProperty("Cookie", cookie);
                }
                int code = connection.getResponseCode();
                if (code >= 300 && code < 400) {
                    String location = connection.getHeaderField("Location");
                    if (TextUtils.isEmpty(location)) {
                        return null;
                    }
                    current = new URL(new URL(current), location).toString();
                    AppLog.i("NotePreview", "redirect -> " + AppLog.safeUrl(current));
                    continue;
                }
                if (code != 200) {
                    AppLog.i("NotePreview", "http code=" + code);
                    return null;
                }
                input = connection.getInputStream();
                String html = readAll(input, 3 * 1024 * 1024);
                if (TextUtils.isEmpty(html)) {
                    return null;
                }
                return new FetchResult(current, html);
            } catch (Throwable e) {
                AppLog.e("NotePreview", "fetch failed " + AppLog.safeUrl(current), e);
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

    private static NoteMeta parse(String html) {
        NoteMeta meta = new NoteMeta();
        if (TextUtils.isEmpty(html)) {
            return meta;
        }
        meta.title = cleanTitle(firstNonEmpty(
                metaContent(html, "og:title"),
                metaContent(html, "twitter:title")));
        meta.image = firstNonEmpty(
                metaContent(html, "og:image"),
                metaContent(html, "og:image:url"),
                metaContent(html, "twitter:image"),
                linkPreloadImage(html));
        meta.author = metaContent(html, "og:article:author");

        /* 服务端渲染的完整数据：og 缺失时从这里补 */
        int index = html.indexOf("\"noteDetailMap\"");
        if (index >= 0) {
            int end = Math.min(html.length(), index + 60000);
            String segment = html.substring(index, end);
            if (TextUtils.isEmpty(meta.title)) {
                meta.title = cleanTitle(unescape(jsonField(segment, "title")));
            }
            if (TextUtils.isEmpty(meta.image)) {
                int listIndex = segment.indexOf("\"imageList\"");
                if (listIndex >= 0) {
                    String listSegment = segment.substring(listIndex,
                            Math.min(segment.length(), listIndex + 8000));
                    meta.image = unescape(firstNonEmpty(
                            jsonField(listSegment, "urlDefault"),
                            jsonField(listSegment, "urlPre"),
                            jsonField(listSegment, "url")));
                }
                if (TextUtils.isEmpty(meta.image)) {
                    meta.image = unescape(firstNonEmpty(
                            jsonField(segment, "urlDefault"),
                            jsonField(segment, "urlPre")));
                }
            }
            if (TextUtils.isEmpty(meta.author)) {
                meta.author = unescape(jsonField(segment, "nickname"));
            }
        }
        if (TextUtils.isEmpty(meta.image)) {
            meta.image = scanCdnImage(html);
        }
        if (TextUtils.isEmpty(meta.title)) {
            Matcher matcher = Pattern.compile("<title[^>]*>([^<]{1,200})</title>")
                    .matcher(html);
            if (matcher.find()) {
                meta.title = cleanTitle(unescape(matcher.group(1)));
            }
        }
        meta.image = upgradeScheme(meta.image);
        if (isJunkTitle(meta.title)) {
            meta.title = "";
        }
        return meta;
    }

    /* 取 <meta property="og:title" content="...">，content 在前在后都能认 */
    private static String metaContent(String html, String key) {
        String quoted = Pattern.quote(key);
        Pattern after = Pattern.compile(
                "<meta[^>]+(?:property|name)\\s*=\\s*[\"']" + quoted
                        + "[\"'][^>]*?content\\s*=\\s*[\"']([^\"']*)[\"']",
                Pattern.CASE_INSENSITIVE);
        Matcher matcher = after.matcher(html);
        if (matcher.find()) {
            return unescape(matcher.group(1));
        }
        Pattern before = Pattern.compile(
                "<meta[^>]+content\\s*=\\s*[\"']([^\"']*)[\"'][^>]*?(?:property|name)\\s*=\\s*[\"']"
                        + quoted + "[\"']",
                Pattern.CASE_INSENSITIVE);
        matcher = before.matcher(html);
        if (matcher.find()) {
            return unescape(matcher.group(1));
        }
        return "";
    }

    /* <link rel="preload" as="image" href="..."> */
    private static String linkPreloadImage(String html) {
        Matcher matcher = Pattern.compile(
                "<link[^>]+as\\s*=\\s*[\"']image[\"'][^>]*?href\\s*=\\s*[\"']([^\"']+)[\"']",
                Pattern.CASE_INSENSITIVE).matcher(html);
        if (matcher.find()) {
            return unescape(matcher.group(1));
        }
        return "";
    }

    /* 最后兜底：整篇 HTML 里第一个像封面的 CDN 地址（排除头像 / 表情 / 图标） */
    private static String scanCdnImage(String html) {
        String flat = html.replace("\\/", "/");
        Matcher matcher = Pattern.compile(
                "https?://[^\"'<>\\s]{6,300}?(?:xhscdn\\.com|xhscdn\\.net|ci\\.xiaohongshu\\.com)"
                        + "[^\"'<>\\s]{0,300}", Pattern.CASE_INSENSITIVE).matcher(flat);
        while (matcher.find()) {
            String candidate = matcher.group();
            String lower = candidate.toLowerCase();
            if (lower.contains("avatar") || lower.contains("emoji")
                    || lower.contains("icon") || lower.contains("logo")) {
                continue;
            }
            return unescape(candidate);
        }
        return "";
    }

    private static String jsonField(String segment, String key) {
        Pattern pattern = Pattern.compile(
                "\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.){1,600})\"");
        Matcher matcher = pattern.matcher(segment);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return "";
    }

    private static String cleanTitle(String title) {
        if (TextUtils.isEmpty(title)) {
            return "";
        }
        String value = title.replaceAll("\\s*[-—|]\\s*小红书.*$", "").trim();
        if (value.length() == 0) {
            return "";
        }
        return value;
    }

    /* 登录页 / 首页的通用标题不能当成笔记标题 */
    private static boolean isJunkTitle(String title) {
        if (TextUtils.isEmpty(title)) {
            return true;
        }
        String value = title.trim();
        if (value.length() < 2) {
            return true;
        }
        return "小红书".equals(value)
                || value.startsWith("小红书 -")
                || value.contains("你的生活兴趣社区")
                || value.contains("登录")
                || value.contains("打开小红书");
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) {
            if (!TextUtils.isEmpty(value)) {
                return value;
            }
        }
        return "";
    }

    /* 小红书图片多半是 http 的 CDN 地址，应用只放行了部分域名，统一升到 https */
    private static String upgradeScheme(String url) {
        if (TextUtils.isEmpty(url)) {
            return "";
        }
        String value = url.trim();
        if (value.startsWith("//")) {
            return "https:" + value;
        }
        if (value.startsWith("http://")) {
            return "https://" + value.substring(7);
        }
        return value;
    }

    private static String unescape(String value) {
        if (TextUtils.isEmpty(value)) {
            return "";
        }
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\\' || i + 1 >= value.length()) {
                builder.append(c);
                continue;
            }
            char next = value.charAt(++i);
            switch (next) {
                case 'u':
                    if (i + 4 < value.length()) {
                        try {
                            builder.append((char) Integer.parseInt(
                                    value.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (Throwable e) {
                            builder.append("\\u");
                        }
                    } else {
                        builder.append("\\u");
                    }
                    break;
                case 'n':
                    builder.append(' ');
                    break;
                case 'r':
                case 't':
                    builder.append(' ');
                    break;
                case '/':
                    builder.append('/');
                    break;
                case '"':
                    builder.append('"');
                    break;
                case '\'':
                    builder.append('\'');
                    break;
                case '\\':
                    builder.append('\\');
                    break;
                default:
                    builder.append(next);
                    break;
            }
        }
        return builder.toString()
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ");
    }

    private static String readAll(InputStream input, int limit) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[16384];
        int read;
        int total = 0;
        while ((read = input.read(chunk)) > 0) {
            total += read;
            if (total > limit) {
                break;
            }
            buffer.write(chunk, 0, read);
        }
        return buffer.toString("UTF-8");
    }

    /* ------------------------------------------------------------------ */

    private static void loadCover(final Activity activity, final String url,
                                  final String referer, final ImageView cover,
                                  final ProgressBar spinner, final TextView hint,
                                  final Handler main, final State state) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Bitmap bitmap = download(url, referer);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (state.released) {
                            if (bitmap != null) {
                                bitmap.recycle();
                            }
                            return;
                        }
                        if (bitmap != null) {
                            state.coverDone = true;
                            cover.setImageBitmap(bitmap);
                            cover.animate().alpha(1f).setDuration(220).start();
                            spinner.setVisibility(View.GONE);
                            hint.setVisibility(View.GONE);
                            AppLog.i("NotePreview", "cover shown " + bitmap.getWidth()
                                    + "x" + bitmap.getHeight());
                        } else {
                            /* 这张没下成，放开让后面的通道拿新地址再试 */
                            state.imageAsked = false;
                            AppLog.i("NotePreview", "cover failed, allow retry");
                        }
                    }
                });
            }
        }, "note-cover").start();
    }

    private static Bitmap download(String url, String referer) {
        String https = upgradeScheme(url);
        String original = url == null ? "" : url.trim();
        String[] candidates = TextUtils.isEmpty(original) || original.equals(https)
                ? new String[]{https}
                : new String[]{https, original};
        for (String candidate : candidates) {
            if (TextUtils.isEmpty(candidate)) {
                continue;
            }
            Bitmap bitmap = downloadOnce(candidate, referer);
            if (bitmap != null) {
                return bitmap;
            }
            if (!TextUtils.isEmpty(referer)) {
                /* 有的 CDN 认死 Referer，有的反过来不喜欢，两种都试一遍 */
                bitmap = downloadOnce(candidate, null);
                if (bitmap != null) {
                    return bitmap;
                }
            }
        }
        return null;
    }

    private static Bitmap downloadOnce(String url, String referer) {
        HttpURLConnection connection = null;
        InputStream input = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(6000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", DESKTOP_UA);
            if (!TextUtils.isEmpty(referer)) {
                connection.setRequestProperty("Referer", referer);
            }
            /* 关键：别声明 avif。CDN 会按 Accept 回 AVIF，而 BitmapFactory 解不了 AVIF，
               表现出来就是「图下回来了但封面还是空的」。 */
            connection.setRequestProperty("Accept",
                    "image/webp,image/jpeg,image/png,image/*;q=0.8");
            String cookie = CookieManager.getInstance().getCookie(url);
            if (!TextUtils.isEmpty(cookie)) {
                connection.setRequestProperty("Cookie", cookie);
            }
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                AppLog.i("NotePreview", "cover code=" + code + " referer="
                        + (TextUtils.isEmpty(referer) ? "no" : "yes"));
                return null;
            }
            input = connection.getInputStream();
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[16384];
            int read;
            int total = 0;
            while ((read = input.read(chunk)) > 0) {
                total += read;
                if (total > 6 * 1024 * 1024) {
                    return null;
                }
                buffer.write(chunk, 0, read);
            }
            byte[] bytes = buffer.toByteArray();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            int sample = 1;
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            while (longest / sample > 1080) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            if (bitmap == null) {
                AppLog.i("NotePreview", "cover decode failed len=" + total
                        + " mime=" + bounds.outMimeType);
                /* 多半是 AVIF：换 ARGB_8888 再解一次 */
                BitmapFactory.Options retry = new BitmapFactory.Options();
                retry.inSampleSize = sample;
                retry.inPreferredConfig = Bitmap.Config.ARGB_8888;
                bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, retry);
            }
            return bitmap;
        } catch (Throwable e) {
            AppLog.e("NotePreview", "cover download failed url=" + AppLog.safeUrl(url), e);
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

    private static String readAsset(Activity activity, String name) {
        InputStream input = null;
        try {
            input = activity.getAssets().open(name);
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = input.read(chunk)) > 0) {
                buffer.write(chunk, 0, read);
            }
            return buffer.toString("UTF-8");
        } catch (Throwable e) {
            AppLog.e("NotePreview", "read asset failed " + name, e);
            return "";
        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void clipTopRounded(View view, final int radius) {
        view.setClipToOutline(true);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View target, Outline outline) {
                outline.setRoundRect(0, 0, target.getWidth(), target.getHeight() + radius, radius);
            }
        });
    }

    private static GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private static int dp(android.content.Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
