            package com.ruda.app;

            import androidx.activity.ComponentActivity;
import androidx.compose.ui.platform.ComposeView;
            import android.app.AlertDialog;
            import android.app.Dialog;
            import android.app.DownloadManager;
            import android.content.ActivityNotFoundException;
            import android.content.ClipData;
            import android.content.ClipDescription;
            import android.content.ClipboardManager;
            import android.content.ContentValues;
            import android.content.Context;
            import android.content.DialogInterface;
            import android.content.Intent;
            import android.content.SharedPreferences;
            import android.content.res.Configuration;
            import android.content.res.ColorStateList;
            import android.graphics.Bitmap;
            import android.graphics.Canvas;
            import android.graphics.Color;
            import android.graphics.drawable.ColorDrawable;
            import android.graphics.drawable.GradientDrawable;
            import android.media.MediaCodec;
            import android.media.MediaExtractor;
            import android.media.MediaFormat;
            import android.media.MediaMuxer;
            import android.media.MediaScannerConnection;
            import android.net.Uri;
            import android.os.Build;
            import android.os.Bundle;
            import android.os.CountDownTimer;
            import android.os.Environment;
            import android.os.Handler;
            import android.os.Looper;
            import android.os.Message;
            import android.os.SystemClock;
            import android.provider.MediaStore;
            import android.util.Base64;
            import android.view.MotionEvent;
            import android.view.View;
            import android.view.ViewGroup;
            import android.view.Window;
            import android.view.animation.PathInterpolator;
            import android.webkit.ConsoleMessage;
            import android.webkit.CookieManager;
            import android.webkit.DownloadListener;
            import android.webkit.JavascriptInterface;
            import android.webkit.MimeTypeMap;
            import android.webkit.PermissionRequest;
            import android.webkit.URLUtil;
            import android.webkit.ValueCallback;
            import android.webkit.WebBackForwardList;
            import android.webkit.WebChromeClient;
            import android.webkit.WebHistoryItem;
            import android.webkit.WebResourceError;
            import android.webkit.WebResourceRequest;
            import android.webkit.WebResourceResponse;
            import android.webkit.WebSettings;
            import android.webkit.WebView;
            import android.webkit.WebViewClient;
            import android.widget.Button;
            import android.widget.CheckBox;
            import android.widget.CompoundButton;
            import android.widget.FrameLayout;
            import android.widget.ImageView;
            import android.widget.LinearLayout;
            import android.widget.ProgressBar;
            import android.widget.ScrollView;
            import android.widget.TextView;
            import android.widget.Toast;
            import java.io.BufferedReader;
            import java.io.File;
            import java.io.FileInputStream;
            import java.io.FileOutputStream;
            import java.io.InputStream;
            import java.io.InputStreamReader;
            import java.io.OutputStream;
            import java.net.HttpURLConnection;
            import java.net.URL;
            import java.nio.ByteBuffer;
            import java.util.ArrayList;
            import java.util.List;
            import java.util.Locale;
            import java.util.concurrent.ExecutorService;
            import java.util.concurrent.Executors;
            import java.util.regex.Matcher;
            import java.util.regex.Pattern;
            import org.json.JSONArray;
            import org.json.JSONObject;
            
            /* JADX INFO: loaded from: classes.dex */
/* 86 */    public class MainActivity extends ComponentActivity {
                private static final int BLOB_FAILED = 2;
                private static final int BLOB_PREPARING = 0;
                private static final int BLOB_READY = 1;
                private static final String DESKTOP_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
                private static final String HOME_URL = "https://www.xiaohongshu.com/explore";
                private static final String AI_URL = "https://www.xiaohongshu.com/ai_chat";
                private static final String LEGACY_PREFS_NAME = "tubered_prefs";
                private static final String LIVE_URL = "https://www.xiaohongshu.com/livelist";
                private static final String LOGIN_URL = "https://www.xiaohongshu.com/login";
                private static final String MESSAGES_URL = "https://www.xiaohongshu.com/chat";
                private static final String NOTIFICATION_URL = "https://www.xiaohongshu.com/notification";
                private static final String PREFS_NAME = "ruda_prefs";
                private static final String PREF_AGREEMENT_ACCEPTED = "agreement_accepted_v1";
                private static final String PREF_FIRST_SETTINGS_SHOWN = "first_settings_shown_v1";
                private static final String PREF_LAST_CLIPBOARD_LINK = "last_clipboard_link_v1";
                private static final String PREF_SETTINGS_HINT_SHOWN = "settings_hint_shown_v1";
                private static final String PUBLISH_URL = "https://creator.xiaohongshu.com/publish/publish?source=official";
                private static final int REQ_FILE_CHOOSER = 1001;
                private static final int REQ_STORAGE = 1002;
                private static final int REQ_LOCATION = 1003;
                private static final String START_URL = "https://www.xiaohongshu.com/explore";
                private static final String UPDATE_URL = UpdateConfig.CONFIG_URL;
                private static final Pattern RUDA_CLIPBOARD_LINK_PATTERN = Pattern.compile(
                        "(?i)https?://(?:www\\.)?(?:xhslink\\.(?:com|cn)/[^\\s<>\"'，。！？；：]+"
                                + "|xiaohongshu\\.com/(?:explore|discovery/item|red_video)/"
                                + "[^\\s<>\"'，。！？；：]+)");
                private static boolean updateCheckStarted;
                private Button agreementButton;
                private CheckBox agreementCheckBox;
                private CountDownTimer agreementCountdown;
                private Dialog agreementDialog;
                private boolean agreementWaitFinished;
                private volatile BlobTransferRequest blobTransfer;
                private ComposeView bottomBar;
                private final com.ruda.app.ui.MainShellState shellState = new com.ruda.app.ui.MainShellState();
                /* 一期全原生层：覆盖首页内容区，其余 tab 隐藏回网页；失效自动回退 */
                private android.widget.FrameLayout nativeView;
                private final com.ruda.app.nativefeed.NativeShellState nativeState =
                        new com.ruda.app.nativefeed.NativeShellState();
                private boolean nativeFallbackSession;
                /* 首次/未登录：原生登录页盖住网页，底层代填代点官方登录框，
                   登录成功自动进发现流；网页登录仅作验证码/滑块兜底 */
                private boolean loginGateActive;
                /* 前台标志：切出去看短信/扫码期间，轮询与 JS 回调
                   可能在后台继续跑或在回来瞬间集中交付，拿着
                   后台期间的 DOM 快照与累积计数退闸门，就会
                   回来落到发现页「获取中…」。退闸门判定与
                   无框计数只认前台，回来清零重新判。 */
                private boolean activityResumed;
                private boolean loginGatePolling;
                private boolean captchaConfirmPending;
                private boolean loginUiSeen;
                private int loginGateNoUiPolls;
                /* 发码后等填码期间禁止退闸门：游客 cookie 本就在，
                   发码后官方框文案短暂消失会被误判登录成功。 */
                private boolean loginCodeAwaiting;
                private boolean loginSubmitPending;
                /* 扫码 tab 等待期间禁止误退闸门：游客 cookie 本就在，
                   官方二维码视图的 tab 文案可能不在 innerText 里，
                   单轮「登录框消失+cookie」会被误判扫码成功跳发现页。
                   须 cookie 指纹较进扫码时变化（真登录换发会话）且
                   登录框连续多轮消失才退。 */
                private boolean loginQrAwaiting;
                private String loginQrBaselineFp = "";
                private int loginQrNoUiPolls;
                private boolean loginUiEnsuring;
                /* 退闸门真伪验证：DOM 判定只算候选，须经劫持桥截
                   user/me guest=false 才放行。游客 web_session 也在、
                   登录框提交失败也会消失，只看 DOM+cookie 会把游客
                   放进发现流并把游客指纹存成已验证（ruda-9 真机
                   guest=true 全页获取中，冷启动还直进不再入闸门）。 */
                private boolean loginVerifyPending;
                private int loginVerifyRetries;
                private String loginVerifyFailedFp = "";
                private String loginSubmitBaselineFp = "";
                /* 发码/提交代次：重试链回调若被页面导航吞掉，靠代次+
                   看门狗推进/超时释放忙碌态，防按钮永久「登录中…」。 */
                private int loginSendGen;
                private int loginSubmitGen;
                /* 本轮发码是否已代点过发码/下一步按钮及点击时刻：
                   点过之后官方框切倒计时或验证码页、回调被导航吞掉
                   都算已发，靠多信号+超时兜底确认，不再空转重试
                   把「发送中…/正在打开登录框…」挂到短信都到了。 */
                private boolean loginSendClicked;
                private long loginSendClickedAt;
                /* 提交代点时刻与登录接口诊断：点完 3 秒内不许
                   退闸门候选验证（登录请求还在飞就验 user/me
                   必 guest=true，还会 loadUrl 打断会话建立）；
                   net 诊断截 login/sms 接口路径+状态码+业务码
                   回写原生页，区分没真提交/被官方拒。 */
                private long loginSubmitClickedAt;
                private String loginNetDiag = "";
                private String loginClickDiag = "";
                private android.widget.FrameLayout loginView;
                private final com.ruda.app.nativefeed.NativeLoginState loginState =
                        new com.ruda.app.nativefeed.NativeLoginState();
                private boolean webLoginFallback;
                private boolean appliedNativeMode = true;
                /* 沉浸式系统栏：状态栏/导航栏 inset（px），edge-to-edge 下
                   网页模式内容避开状态栏、原生深色层延伸到状态栏下。 */
                private int statusBarInsetPx;
                private int navBarInsetPx;
                private boolean bottomBarAutoHidden;
                private String appliedBottomBarConfig;
                private Uri cameraOutputUri;
                private WebChromeClient chromeClient;
                /* 2.1.1：上一次推给网页的增强配置，用来判断设置页回来要不要重新注入 */
                private String appliedBoostSignature;
                private FrameLayout contentHost;
                private volatile String currentMainUrl;
                private volatile String currentVideoName;
                private volatile String currentVideoUrl;
                private View customView;
                private WebChromeClient.CustomViewCallback customViewCallback;
                private boolean darkMode;
                private TextView errorHintView;
                private LinearLayout errorOverlay;
                private TextView errorTitleView;
                private ValueCallback<Uri[]> filePathCallback;
                private boolean floatingBallEnabled;
                /* 2.0.17：通知悬浮球独立开关；原生主题（关闭自绘壳 UI 与主题色修饰） */
                private boolean notificationBallEnabled = true;
                private boolean nativeTheme;
                private boolean fullPageImmersiveActive;
                private boolean immersiveBrowsingEnabled;
                private int immersiveMediaPollAttempts;
                private boolean immersiveMediaPolling;
                private volatile long lastAudioMediaAt;
                private volatile String lastAudioMediaUrl;
                private long lastHttpUpgradeAt;
                private String lastHttpUpgradeUrl;
                private volatile String lastVideoMediaUrl;
                private volatile long lastVideoMediaAt;
                private LinearLayout loadingOverlay;
                private boolean mediaViewerActive;
                private boolean noteAnimationPending;
                private boolean noteAnimationRunning;
                private int noteContentPollAttempts;
                private View noteCurtain;
                private boolean noteCurtainCovered;
                private boolean noteCurtainRevealing;
                private boolean noteCurtainRunning;
                private Bitmap noteFadeBitmap;
                private ImageView noteFadeOverlay;
                private int noteFadePollAttempts;
                private boolean noteFadeRevealing;
                private boolean noteFadeRunning;
                private boolean notePageActive;
                private boolean notePageWasActive;
                private ComposeView notificationBallButton;
                private DownloadRequest pendingDownload;
                private String pendingSpaUrl;
                private WebView popupWebView;
                private volatile String profileUserId;
                private LinearLayout root;
                private ComposeView settingsBallButton;
                private int tabNavigationToken;
                private ProgressBar topProgress;
                private ComposeView videoDownloadButton;
                private WebView webView;
                private static final int BRAND_COLOR = Color.rgb(255, 36, 66);
                private int brandColor = BRAND_COLOR;
                private int appliedBrandColor = -1;
                /* 2.0.2：记住已生效的顶部 logo 模式，回前台时比对，改了立刻重注入 */
                private int appliedLogoMode = -1;
                /* 2.0.17：记住已生效的原生主题状态，设置页切回来立即重注入 */
                private boolean appliedNativeTheme;
                private TextView loadingBrandText;
                private ProgressBar loadingProgressBar;
                private Button errorRetryButton;
                private static final int DARK_BAR_COLOR = Color.rgb(10, 10, 10);
                private static final int LIGHT_DIVIDER_COLOR = Color.rgb(238, 238, 238);
                private static final int DARK_DIVIDER_COLOR = Color.rgb(44, 44, 44);
                private static final int LIGHT_NAV_UNSELECTED_COLOR = Color.rgb(122, 122, 122);
                private static final int DARK_NAV_UNSELECTED_COLOR = Color.rgb(168, 168, 168);
                private boolean floatingBallDraggable = true;
                private String glassCss;
                /* 2.0.2：主题注入缓存（引号转义后的 CSS + 签名），避免每页重复拼接与重写 */
                private String cachedSkinQuoted;
                private String cachedSkinSignature;
                /* 2.0.1：注入用到的 assets 在 onCreate 后台线程预读进内存，注入时零磁盘 IO */
                private final java.util.HashMap<String, String> assetCache = new java.util.HashMap<>();
                private volatile boolean assetsPreloaded;
                /* 2.0.1：更新检查推迟到首屏可见后再发，避免和首屏抢 DNS/TLS/带宽 */
                private boolean deferredUpdateCheckStarted;
                private boolean settingsBallEnabled = true;
                private boolean settingsBallDraggable = true;
                /* 2.0.2：普通下载并行 3 路（多图笔记保存不再一张张排队）；
                   blob 分片传输必须严格串行，单独一个单线程池 */
                private final ExecutorService downloadExecutor = Executors.newFixedThreadPool(3,
                        new java.util.concurrent.ThreadFactory() {
                            private int index;

                            @Override
                            public Thread newThread(Runnable runnable) {
                                Thread thread = new Thread(runnable,
                                        "ruda-download-" + (++this.index));
                                thread.setPriority(Thread.NORM_PRIORITY - 1);
                                return thread;
                            }
                        });
                private final ExecutorService blobExecutor = Executors.newSingleThreadExecutor();
                private boolean initialLoad = true;
                private boolean mainFrameError = false;
                private boolean clipboardLinkCheckScheduled;
                private boolean hideBottomBarOnScroll = true;
                private Tab selectedTab = Tab.HOME;
                /* 2.0.2 底栏独立：记录每条历史属于哪个栏目，返回时据此判断是否跨栏 */
                private final java.util.ArrayList<TabFrame> tabFrames = new java.util.ArrayList<>();
                private long lastTabBackBlockedAt;
                private final Runnable initialLoadingTimeout = new Runnable() { // from class: com.ruda.app.MainActivity.1
                    @Override // java.lang.Runnable
/* 188 */           public void run() {
/* 88 */                MainActivity.this.initialLoad = false;
/* 88 */                if (MainActivity.this.loadingOverlay != null) {
/* 88 */                    MainActivity.this.loadingOverlay.setVisibility(8);
                        }
                    }
                };
                /* 2.0.16：当前实际生效的账号（设置页切号后 onResume 比对执行切换） */
                private String appliedAccountId;
                private boolean accountSwitching;
                private final Runnable noteInAnimationRunnable = new Runnable() { // from class: com.ruda.app.MainActivity.20
                    @Override // java.lang.Runnable
/* 1691 */          public void run() {
/* 88 */                MainActivity.this.startNoteInAnimation();
                    }
                };

                private enum Tab {
                    HOME,
                    LIVE,
                    PUBLISH,
                    MESSAGES,
                    ME
                }

                /* 2.0.2：一条历史记录 + 产生它时所在的底栏栏目 */
                private static final class TabFrame {
                    final String url;
                    final Tab tab;

                    TabFrame(String str, Tab tab) {
                        this.url = str;
                        this.tab = tab;
                    }
                }

/* 87 */        static /* synthetic */ int access$1808(MainActivity mainActivity) {
/* 88 */            int i = mainActivity.immersiveMediaPollAttempts;
                    mainActivity.immersiveMediaPollAttempts = i + BLOB_READY;
                    return i;
                }

/* 87 */        static /* synthetic */ int access$2308(MainActivity mainActivity) {
/* 88 */            int i = mainActivity.noteFadePollAttempts;
                    mainActivity.noteFadePollAttempts = i + BLOB_READY;
                    return i;
                }

/* 87 */        static /* synthetic */ int access$3308(MainActivity mainActivity) {
/* 88 */            int i = mainActivity.noteContentPollAttempts;
                    mainActivity.noteContentPollAttempts = i + BLOB_READY;
                    return i;
                }

                @Override // android.app.Activity
/* 197 */       protected void onCreate(Bundle bundle) {
/* 198 */           super.onCreate(bundle);
/* 199 */           AppLog.init(getApplicationContext());
                    liveInstance = new java.lang.ref.WeakReference<>(this);
/* 200 */           AppLog.i("App", "MainActivity onCreate");
                    /* 2.0.7：<=2.0.6 的「不再提示」是全局布尔，升级后仍会静音所有版本。
                       第一次启动时清掉它，改为按版本跳过；真要永久关闭去设置页长按。 */
                    if (AppSettings.migrateLegacyUpdatePrompt(getApplicationContext())) {
                        AppLog.i("Update", "migrated legacy prompt flag -> per-version skip");
                    }
                    preloadAssetsAsync();
/* 201 */           loadFloatingBallSettings();
                    /* 2.0.16：多账号初始化——首个账号沿用当前 Cookie，老用户升级后还是自己的登录态 */
                    initAccounts();
/* 203 */           configureWindow();
/* 204 */           buildUi();
                    /* 2.1.8：沿用 2.0.1 之前的做法——按日夜三档（默认跟随系统）打底，
                       跟随系统档读系统深浅，日间/夜间档固定。
                       设置页 / 下载页 / 升级弹窗都读当前主界面的 darkMode，跟着网页一起变。 */
                    applyTheme(AppSettings.isNightMode(this));
/* 205 */           configureWebView();
                    this.appliedBrandColor = this.brandColor;
                    this.appliedLogoMode = AppSettings.getTopLogoMode(this);
                    /* 放在 WebView 建好之后：靠首屏 commit 触发，3.5s 只是兜底 */
                    scheduleUpdateCheck();
                    // 免责/EULA 页已去除：启动直进主界面
                    startWebExperience(bundle);
                    openFirstLaunchSettingsIfNeeded();
                }

                /* 系统深浅切换：manifest 已声明 uiMode 不重建 Activity，
                   跟随系统档直接 applyTheme 变色，页面/登录态不丢。 */
                @Override
                public void onConfigurationChanged(Configuration newConfig) {
                    super.onConfigurationChanged(newConfig);
                    if (AppSettings.getThemeMode(this) == AppSettings.THEME_FOLLOW_SYSTEM) {
                        boolean systemDark = (newConfig.uiMode
                                & Configuration.UI_MODE_NIGHT_MASK)
                                == Configuration.UI_MODE_NIGHT_YES;
                        if (systemDark != this.darkMode) {
                            applyTheme(systemDark);
                        }
                    }
                }

                /**
                 * 2.0.1：把注入用到的 4 个 assets 一次性读到内存（后台线程）。
                 * 原实现每次导航都要在主线程读 3~4 次磁盘。
                 */
                private void preloadAssetsAsync() {
                    Thread thread = new Thread(new Runnable() {
                        @Override // java.lang.Runnable
                        public void run() {
                            String[] names = {
                                    "ruda_glass.css",
                                    "ruda_brand_sweep.js",
                                    "ruda_logo_tint.js",
                                    "ruda_download_guard.js"
                            };
                            java.util.HashMap<String, String> loaded = new java.util.HashMap<>();
                            for (String name : names) {
                                try {
                                    loaded.put(name, readAssetFromDisk(name));
                                } catch (Exception e) {
                                    AppLog.e("UI", "preload asset failed: " + name, e);
                                }
                            }
                            synchronized (assetCache) {
                                assetCache.putAll(loaded);
                            }
                            assetsPreloaded = true;
                        }
                    }, "ruda-assets");
                    thread.setDaemon(true);
                    thread.setPriority(Thread.NORM_PRIORITY - 1);
                    thread.start();
                }

/* 215 */       private void loadFloatingBallSettings() {
/* 216 */           this.floatingBallEnabled = AppSettings.isFloatingBallEnabled(this);
                    /* 2.0.17：三个悬浮球一律可拖动、点击一律有反馈，设置里不再暴露这两项 */
                    this.floatingBallDraggable = true;
/* 218 */           this.settingsBallEnabled = false; // 设置功能已移除：设置球不再显示
/* 219 */           this.settingsBallDraggable = true;
                    this.notificationBallEnabled = AppSettings.isNotificationBallEnabled(this);
                    this.nativeTheme = AppSettings.isNativeThemeEnabled(this);
/* 221 */           this.immersiveBrowsingEnabled = AppSettings.isImmersiveBrowsingEnabled(this);
                    this.hideBottomBarOnScroll = AppSettings.isHideBottomBarOnScroll(this);
                    this.brandColor = ThemeColor.getPrimary(this);
                    syncShellState();
                    if (!this.hideBottomBarOnScroll && this.bottomBarAutoHidden) {
                        showBottomBarAutomatically();
                    }
                }

/* 224 */       private void resetFloatingBallPosition() {
/* 225 */           if (this.videoDownloadButton == null) {
/* 226 */               return;
                    }
/* 229 */           FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) this.videoDownloadButton.getLayoutParams();
/* 230 */           layoutParams.gravity = 8388693;
/* 231 */           layoutParams.leftMargin = BLOB_PREPARING;
/* 232 */           layoutParams.topMargin = BLOB_PREPARING;
/* 233 */           layoutParams.rightMargin = dp(16);
/* 234 */           layoutParams.bottomMargin = dp(16);
/* 235 */           this.videoDownloadButton.setLayoutParams(layoutParams);
                }

/* 238 */       private void resetSettingsBallPosition() {
/* 239 */           if (this.settingsBallButton == null) {
/* 240 */               return;
                    }
/* 243 */           FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) this.settingsBallButton.getLayoutParams();
/* 244 */           layoutParams.gravity = 8388693;
/* 245 */           layoutParams.leftMargin = BLOB_PREPARING;
/* 246 */           layoutParams.topMargin = BLOB_PREPARING;
/* 247 */           layoutParams.rightMargin = dp(16);
/* 248 */           layoutParams.bottomMargin = dp(76);
/* 249 */           this.settingsBallButton.setLayoutParams(layoutParams);
                }

/* 252 */       private void applySettingsBallTheme() {
/* 253 */           if (this.settingsBallButton == null) {
/* 254 */               return;
                    }
                    applyBallTheme(this.settingsBallButton);
                }

                /* Compose 玻璃球：深浅色/主题色经 shellState 推送重组（原 applyBallTheme 配色语义保留） */
                private void applyBallTheme(ComposeView ball) {
                    if (ball == null) {
                        return;
                    }
                    ball.setElevation(dp(14));
                    syncShellState();
                }

                private void syncShellState() {
                    this.shellState.setDark(this.darkMode);
                    this.shellState.setBrandColor(this.brandColor);
                    this.shellState.setSelectedKey(this.selectedTab.name());
                    this.nativeState.setDark(this.darkMode);
                    this.loginState.setDark(this.darkMode);
                    this.nativeState.setBrandColor(this.brandColor);
                }

                /* 原生层显隐：原生模式开 + 首页 tab + 本次会话未回退才盖住网页 */
                public void updateNativeVisibility() {
                    if (this.nativeView == null) {
                        return;
                    }
                    boolean show = AppSettings.isNativeModeEnabled(this)
                            && !this.loginGateActive
                            && !this.nativeFallbackSession
                            && this.selectedTab != Tab.PUBLISH
                            && hasAcceptedAgreement();
                    this.nativeView.setVisibility(show ? View.VISIBLE : View.GONE);
                    if (this.nativeState != null) {
                        this.nativeState.setNativeShown(show);
                    }
                    // 原生层内嵌玻璃底栏（同合成采样瀑布流真折射），网页模式才用壳底栏。
                    if (this.bottomBar != null) {
                        this.bottomBar.setVisibility(show || this.loginGateActive
                            || this.selectedTab == Tab.PUBLISH ? View.GONE : View.VISIBLE);
                    }
                    // 原生登录页：闸门期盖住官方登录页（网页兜底时让出）。
                    boolean showLogin = this.loginGateActive && !this.webLoginFallback;
                    if (this.loginView != null) {
                        this.loginView.setVisibility(showLogin ? View.VISIBLE : View.GONE);
                        if (showLogin) {
                            this.loginView.bringToFront();
                        }
                    }
                    // 闸门期垫底网页禁触：原生层未消费的点按不得穿透到
                    // 官方登录页（JS 代填代点不受触摸监听影响）；
                    // 网页兜底/退出闸门即恢复。
                    if (this.webView != null) {
                        if (showLogin) {
                            this.webView.setOnTouchListener(
                                    (v, event) -> true);
                        } else {
                            this.webView.setOnTouchListener(null);
                        }
                    }
                    if (this.loginGateActive) {
                        if (this.settingsBallButton != null) {
                            this.settingsBallButton.setVisibility(View.GONE);
                        }
                        if (this.notificationBallButton != null) {
                            this.notificationBallButton.setVisibility(View.GONE);
                        }
                        if (this.videoDownloadButton != null) {
                            this.videoDownloadButton.setVisibility(View.GONE);
                        }
                    }
                    // 原生深色层显隐决定状态栏图标明暗与内容是否延伸到栏下。
                    applySystemBars();
                    applySystemBarInsets();
                    if (show) {
                        this.nativeView.bringToFront();
                        if (this.settingsBallButton != null) {
                            this.settingsBallButton.bringToFront();
                        }
                        if (this.notificationBallButton != null) {
                            this.notificationBallButton.bringToFront();
                        }
                        if (this.videoDownloadButton != null) {
                            this.videoDownloadButton.bringToFront();
                        }
                    }
                }

                /* 原生接口失效/验证码/用户切网页：本会话回退 WebView 模式（设置开关不变） */
                public void fallbackToWebMode(String reason) {
                    this.nativeFallbackSession = true;
                    AppLog.i("NativeFeed", "fallback to web: " + reason);
                    updateNativeVisibility();
                    if (this.webView != null) {
                        navigateTabUrl(Tab.HOME, HOME_URL);
                    }
                }

                /* 2.0.16：多账号初始化。列表为空时建「账号 1」，其快照在 onPause / 切号前补齐。 */
                private void initAccounts() {
                    java.util.List<AccountStore.Account> accounts = AccountStore.load(this);
                    if (accounts.isEmpty()) {
                        AccountStore.Account first = AccountStore.add(this, accounts, "账号 1");
                        AccountStore.setCurrentId(this, first.id);
                        AccountStore.setAppliedId(this, first.id);
                    }
                    String cur = AccountStore.getCurrentId(this);
                    if (cur == null || cur.isEmpty()) {
                        cur = accounts.get(0).id;
                        AccountStore.setCurrentId(this, cur);
                    }
                    /* 以「真正注入过」的账号为准：若上次切号被中断，applied 仍是旧值，
                       onResume 会发现 current != applied 并补一次切换 */
                    String applied = AccountStore.getAppliedId(this);
                    this.appliedAccountId = (applied == null || applied.isEmpty()) ? cur : applied;
                    AppLog.i("Account", "init current=" + cur + " applied=" + this.appliedAccountId
                            + " total=" + accounts.size());
                }

                /* 2.0.16：切换账号——停加载、清空 Cookie/WebStorage、注入目标快照后重载首页。 */
                private void switchAccountNow(final String accountId) {
                    if (this.accountSwitching) {
                        return;
                    }
                    this.accountSwitching = true;
                    AppLog.i("Account", "switch -> " + accountId);
                    if (this.webView != null) {
                        this.webView.stopLoading();
                    }
                    AccountStore.apply(this, AccountStore.load(this), accountId, new Runnable() {
                        @Override // java.lang.Runnable
                        public void run() {
                            /* 注入完成才认账；中途被杀进程时 applied 仍是旧值，下次启动会重新切 */
                            MainActivity.this.accountSwitching = false;
                            MainActivity.this.appliedAccountId = accountId;
                            AccountStore.setAppliedId(MainActivity.this, accountId);
                            if (MainActivity.this.webView == null || MainActivity.this.isFinishing()) {
                                return;
                            }
                            MainActivity.this.webView.clearHistory();
                            MainActivity.this.tabFrames.clear();
                            MainActivity.this.lastTabBackBlockedAt = 0L;
                            MainActivity.this.initialLoad = true;
                            MainActivity.this.mainFrameError = false;
                            MainActivity.this.errorOverlay.setVisibility(8);
                            MainActivity.this.loadingOverlay.removeCallbacks(MainActivity.this.initialLoadingTimeout);
                            MainActivity.this.loadingOverlay.setVisibility(MainActivity.BLOB_PREPARING);
                            MainActivity.this.loadingOverlay.postDelayed(MainActivity.this.initialLoadingTimeout, 20000L);
                            MainActivity.this.topProgress.setVisibility(MainActivity.BLOB_PREPARING);
                            if (!MainActivity.this.isVerifiedLogin()) {
                                MainActivity.this.enterLoginGate();
                                MainActivity.this.updateNativeVisibility();
                                MainActivity.this.webView.loadUrl(LOGIN_URL);
                                MainActivity.this.startLoginGatePoll();
                            } else {
                                /* 切号后桥页仍是旧账号会话，同样整桥重置。 */
                                CookieManager.getInstance().flush();
                                MainActivity.this.nativeState.setLoginEpoch(
                                        MainActivity.this.nativeState
                                                .getLoginEpoch() + 1);
                                MainActivity.this.webView.loadUrl("https://www.xiaohongshu.com/explore");
                            }
                        }
                    });
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 269 */       public void startWebExperience(Bundle bundle) {
                    if (!isVerifiedLogin()) {
                        /* 未登录/未验证（含首次、登录失败杀进程重开）：
                           游客 web_session 也存在，只看 cookie 会误判已登录
                           卡发现页获取中。须此前真登录成功验证过的 cookie
                           指纹才直进；否则入闸门，轮询 DOM 佐证后退出。 */
                        enterLoginGate();
                        updateNativeVisibility();
                        this.webView.loadUrl(LOGIN_URL);
                        startLoginGatePoll();
                    } else if (bundle != null && this.webView.restoreState(bundle) != null) {
/* 271 */               this.initialLoad = false;
/* 272 */               this.loadingOverlay.setVisibility(8);
                    } else {
/* 274 */               this.webView.loadUrl("https://www.xiaohongshu.com/explore");
                    }
                    scheduleClipboardLinkCheck();
                }

                /* 登录态判定：官方登录后下发 web_session cookie，游客只有 a1/webId */
                private boolean hasLoginCookie() {
                    try {
                        String cookie = CookieManager.getInstance()
                                .getCookie("https://www.xiaohongshu.com");
                        if (cookie == null) return false;
                        for (String part : cookie.split(";")) {
                            String kv = part.trim();
                            if (kv.startsWith("web_session=")
                                    && kv.length() > "web_session=".length() + 8) {
                                return true;
                            }
                        }
                    } catch (Exception e) {
                    }
                    return false;
                }

                private String loginCookieFingerprint() {
                    try {
                        String cookie = CookieManager.getInstance()
                                .getCookie("https://www.xiaohongshu.com");
                        if (cookie == null) return "";
                        for (String part : cookie.split(";")) {
                            String kv = part.trim();
                            if (kv.startsWith("web_session=")) {
                                String v = kv.substring(
                                        "web_session=".length());
                                return String.valueOf(v.hashCode())
                                        + ":" + v.length();
                            }
                        }
                    } catch (Exception e) {
                    }
                    return "";
                }

                /* 指纹键 v2：旧键 verified_login_fp 可能存的是
                   DOM 误退时游客 web_session 的指纹（已毒化，
                   冷启动直进永不入闸门），一律作废。v2 只在
                   user/me guest=false 验证通过后写入。 */
                private boolean isVerifiedLogin() {
                    if (!hasLoginCookie()) return false;
                    String saved = getSharedPreferences(PREFS_NAME, 0)
                            .getString("verified_login_fp_v2", "");
                    return !saved.isEmpty()
                            && saved.equals(loginCookieFingerprint());
                }

                /* 登录页期间轮询：SPA 登录成功不一定触发整页加载。
                   cookie 单独不算登录成功——游客/残留 web_session 也在，
                   只看 cookie 会在进登录页约 1 秒后误退闸门，落到官方
                   扫码网页。须 DOM 佐证：官方登录框（扫码/手机号 tab）
                   已消失才退出；登录框还没出现过且仍在 /login 时继续等。 */
                /* 退闸门统一判定（轮询与 probe 共用）：
                   - 登录框还在：不退，计数清零。
                   - 等填码（未点登录）：不退。
                   - 扫码等待：cookie 指纹须较进扫码时变化且登录框
                     连续 2 轮消失；或连续 8 轮消失且已离开 /login
                     （指纹未换发的兜底）。截图/二维码刚出现时
                     指纹没变，绝不退。
                   - 其余：登录框出现过后消失、或已离开 /login、
                     或连续 4 轮无框（已登录未验证指纹的补记路径）。 */
                private boolean loginGateExitAllowed(boolean loginUi,
                        String url) {
                    /* 后台绝不退闸门：切出去看验证码时回调交付的
                       是过期 DOM，等回来前台重新判。 */
                    if (!this.activityResumed) {
                        return false;
                    }
                    /* 发码进行中（尚未确认已发、等填码标志未置位）
                       也不退：官方框发码后切验证码页，登录 tab
                       文案消失会被误判登录成功。提交中才允许退。 */
                    if (this.loginState.getSending()) {
                        return false;
                    }
                    if (loginUi) {
                        this.loginQrNoUiPolls = 0;
                        return false;
                    }
                    if (this.loginCodeAwaiting
                            && !this.loginSubmitPending) {
                        return false;
                    }
                    /* 提交代点后 3 秒宽限：登录请求还在飞、cookie
                       未换发时 loginUi 先消失触发候选验证，桥页
                       user/me 必 guest=true，报错后 loadUrl(/login)
                       还会打断会话建立。没点到（填阶段）更不许退。 */
                    if (this.loginSubmitPending
                            && (this.loginSubmitClickedAt == 0L
                            || System.currentTimeMillis()
                                    - this.loginSubmitClickedAt
                                    < 3000L)) {
                        return false;
                    }
                    if (this.loginQrAwaiting
                            && !this.loginSubmitPending) {
                        this.loginQrNoUiPolls++;
                        String fp = loginCookieFingerprint();
                        boolean cookieChanged = !fp.isEmpty()
                                && !fp.equals(this.loginQrBaselineFp);
                        boolean leftLogin = url != null
                                && !url.isEmpty()
                                && !url.contains("/login");
                        return (cookieChanged
                                && this.loginQrNoUiPolls >= 2)
                                || (leftLogin
                                && this.loginQrNoUiPolls >= 8);
                    }
                    return this.loginUiSeen
                            || (url != null && !url.isEmpty()
                            && !url.contains("/login"))
                            || this.loginGateNoUiPolls >= 4;
                }

                private void startLoginGatePoll() {
                    if (this.loginGatePolling || this.webView == null) return;
                    this.loginGatePolling = true;
                    this.webView.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (!MainActivity.this.loginGateActive
                                    || MainActivity.this.isFinishing()) {
                                MainActivity.this.loginGatePolling = false;
                                return;
                            }
                            /* 后台不判不计数：无框轮次若在切出去
                               期间累积，回来瞬间就够阈值误退。 */
                            if (!MainActivity.this.activityResumed) {
                                MainActivity.this.webView
                                        .postDelayed(this, 1500L);
                                return;
                            }
                            if (MainActivity.this.hasLoginCookie()) {
                                MainActivity.this.verifyLoginGateExit(this);
                                return;
                            }
                            MainActivity.this.webView.postDelayed(this, 1500L);
                        }
                    }, 1500L);
                }

                private void verifyLoginGateExit(final Runnable poll) {
                    if (this.webView == null) {
                        this.loginGatePolling = false;
                        return;
                    }
                    this.webView.evaluateJavascript(
                            "(function(){try{" + LOGIN_JS_HELPERS
                            + "var t=pageText();"
                            /* 第二步只有验证码框、tab 文案消失
                               也算登录框在，不累计无框轮次。 */
                            + "var ui=(findPhoneInput()||hasCodeInput()"
                            + "||t.indexOf('扫码登录')>=0"
                            + "||t.indexOf('手机号登录')>=0"
                            + "||t.indexOf('验证码登录')>=0||t.indexOf('扫一扫')>=0||t.indexOf('二维码已失效')>=0)?1:0;"
                            + "return JSON.stringify({loginUi:ui,"
                            + "url:location.pathname});}"
                            + "catch(e){return JSON.stringify({loginUi:1});}})();",
                            new ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String value) {
                                    if (!MainActivity.this.loginGateActive
                                            || MainActivity.this.isFinishing()) {
                                        MainActivity.this.loginGatePolling = false;
                                        return;
                                    }
                                    /* JS 在前台发出、回调在后台才交付：
                                       快照已过期，不计数不退闸门，
                                       回前台后下一轮重新探。 */
                                    if (!MainActivity.this.activityResumed) {
                                        if (MainActivity.this.webView
                                                != null) {
                                            MainActivity.this.webView
                                                    .postDelayed(poll,
                                                            1500L);
                                        } else {
                                            MainActivity.this
                                                    .loginGatePolling
                                                    = false;
                                        }
                                        return;
                                    }
                                    JSONObject o = MainActivity.this
                                            .parseJsJson(value);
                                    boolean loginUi = o == null
                                            || o.optInt("loginUi") == 1;
                                    String url = o == null ? ""
                                            : o.optString("url", "");
                                    if (loginUi) {
                                        MainActivity.this.loginUiSeen = true;
                                    }
                                    if (!loginUi) {
                                        MainActivity.this
                                                .loginGateNoUiPolls++;
                                    } else {
                                        MainActivity.this
                                                .loginGateNoUiPolls = 0;
                                    }
                                    /* 已真登录但未验证指纹时 /login 可能
                                       不跳转也不弹框：连续 4 轮无登录框
                                       (约 6 秒)同样算 DOM 佐证退出，
                                       游客则框会出现、计数清零留闸门。
                                       等填码/扫码等待的禁退在统一判定里。 */
                                    if (MainActivity.this.loginCodeAwaiting
                                            && !MainActivity.this
                                                    .loginSubmitPending) {
                                        MainActivity.this
                                                .loginGateNoUiPolls = 0;
                                    }
                                    boolean canExit = MainActivity.this
                                            .loginGateExitAllowed(loginUi,
                                                    url);
                                    if (canExit
                                            && MainActivity.this
                                                    .hasLoginCookie()) {
                                        /* DOM 只算候选：先经桥截
                                           user/me，guest=false
                                           才真退闸门。 */
                                        AppLog.i("Login",
                                                "gate exit candidate, url="
                                                + url);
                                        MainActivity.this
                                                .requestLoginVerify();
                                        MainActivity.this.webView
                                                .postDelayed(poll, 1500L);
                                        return;
                                    }
                                    if (MainActivity.this.webView != null) {
                                        MainActivity.this.webView
                                                .postDelayed(poll, 1500L);
                                    } else {
                                        MainActivity.this.loginGatePolling
                                                = false;
                                    }
                                }
                            });
                }

                /* 退闸门候选验证：cookie 先落盘，再让原生层经劫持
                   桥重载 explore 截官方 user/me。guest=false 才
                   exitLoginGate；guest=true 留登录页报错并记下失败
                   指纹，同指纹不再重复验证（防轮询每 1.5 秒重载
                   桥页），须重新提交/扫码换指纹才再验；超时重试
                   一次后报错留页。验证期间状态显「正在确认登录…」。 */
                private void requestLoginVerify() {
                    if (!this.loginGateActive || this.loginVerifyPending
                            || !this.activityResumed) {
                        return;
                    }
                    String fp = loginCookieFingerprint();
                    if (!this.loginSubmitPending
                            && !fp.isEmpty()
                            && fp.equals(this.loginVerifyFailedFp)) {
                        return;
                    }
                    this.loginVerifyPending = true;
                    CookieManager.getInstance().flush();
                    AppLog.i("Login", "verify user/me, fpChanged="
                            + (!fp.equals(this.loginSubmitBaselineFp))
                            + " submitPending=" + this.loginSubmitPending);
                    this.loginState.setStatus("正在确认登录…");
                    this.nativeState.setOnLoginVerified(
                            new kotlin.jvm.functions.Function2<Boolean,
                                    String, kotlin.Unit>() {
                                @Override
                                public kotlin.Unit invoke(Boolean ok,
                                        String diag) {
                                    MainActivity.this
                                            .onLoginVerifiedResult(
                                                    Boolean.TRUE.equals(ok),
                                                    diag == null ? "" : diag);
                                    return kotlin.Unit.INSTANCE;
                                }
                            });
                    this.nativeState.setLoginVerifyEpoch(
                            this.nativeState.getLoginVerifyEpoch() + 1);
                }

                private void onLoginVerifiedResult(boolean ok,
                        String diag) {
                    this.loginVerifyPending = false;
                    if (!this.loginGateActive || this.isFinishing()) {
                        return;
                    }
                    if (ok) {
                        AppLog.i("Login",
                                "user/me guest=false, exit gate");
                        this.loginVerifyRetries = 0;
                        this.loginVerifyFailedFp = "";
                        exitLoginGate();
                        return;
                    }
                    if (diag.startsWith("timeout")
                            && this.loginVerifyRetries < 2
                            && this.activityResumed) {
                        this.loginVerifyRetries++;
                        AppLog.i("Login", "verify timeout, retry: "
                                + diag);
                        if (this.webView != null) {
                            this.webView.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    MainActivity.this
                                            .requestLoginVerify();
                                }
                            }, 2000L);
                        }
                        return;
                    }
                    /* 登录接口已回 success/code=0 却 guest=true：
                       cookie 还没传播到桥页，再验一次，不直接报错
                       把已登录会话打回登录页。 */
                    if (diag.startsWith("guest=true")
                            && this.loginVerifyRetries < 3
                            && this.activityResumed
                            && (this.loginNetDiag.contains("success=true")
                            || this.loginNetDiag.contains("code=0"))) {
                        this.loginVerifyRetries++;
                        AppLog.i("Login",
                                "guest but login api ok, reverify: "
                                + this.loginNetDiag);
                        if (this.webView != null) {
                            this.webView.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    MainActivity.this
                                            .requestLoginVerify();
                                }
                            }, 3000L);
                        }
                        return;
                    }
                    this.loginVerifyRetries = 0;
                    boolean guest = diag.startsWith("guest=true");
                    if (guest) {
                        this.loginVerifyFailedFp =
                                loginCookieFingerprint();
                    }
                    /* 登录没真建立：清毒化指纹、回等填码态、留
                       登录页报错，并把主 WebView 拉回登录页重新
                       唤起登录框（候选时它可能已落 explore）。 */
                    getSharedPreferences(PREFS_NAME, 0).edit()
                            .remove("verified_login_fp")
                            .remove("verified_login_fp_v2").apply();
                    this.loginSubmitPending = false;
                    this.loginCodeAwaiting = true;
                    this.loginQrAwaiting = false;
                    this.loginQrBaselineFp = "";
                    this.loginQrNoUiPolls = 0;
                    this.loginUiSeen = false;
                    this.loginGateNoUiPolls = 0;
                    this.loginState.setSubmitting(false);
                    this.loginState.setSending(false);
                    this.loginState.setStatus("");
                    this.loginState.setError((guest
                            ? "登录未生效（仍是游客状态），请重新获取验证码登录，或点下方网页登录"
                            : "登录确认超时，请重试或点下方网页登录")
                            + loginDiagSuffix());
                    AppLog.i("Login", "verify failed, stay gate: "
                            + diag);
                    /* 网页兜底登录同样没生效时切回原生登录页
                       显示报错，不把用户留在官方页干等。 */
                    this.webLoginFallback = false;
                    updateNativeVisibility();
                    if (this.webView != null) {
                        this.webView.loadUrl(LOGIN_URL);
                        ensureLoginUi(true);
                        startLoginGatePoll();
                    }
                }

                private void enterLoginGate() {
                    this.loginGateActive = true;
                    this.webLoginFallback = false;
                    this.loginUiSeen = false;
                    this.loginGateNoUiPolls = 0;
                    this.loginCodeAwaiting = false;
                    this.loginSubmitPending = false;
                    this.loginQrAwaiting = false;
                    this.loginQrBaselineFp = "";
                    this.loginQrNoUiPolls = 0;
                    this.loginVerifyPending = false;
                    this.loginVerifyRetries = 0;
                    this.loginVerifyFailedFp = "";
                    this.loginSubmitBaselineFp = "";
                    this.loginSubmitClickedAt = 0L;
                    this.loginNetDiag = "";
                    this.loginState.reset();
                }

                /* 只许 user/me guest=false 验证通过后调用：
                   此刻存的指纹才是真登录会话，冷启动可直进。 */
                private void exitLoginGate() {
                    CookieManager.getInstance().flush();
                    getSharedPreferences(PREFS_NAME, 0).edit()
                            .remove("verified_login_fp")
                            .putString("verified_login_fp_v2",
                                    loginCookieFingerprint()).apply();
                    this.loginVerifyPending = false;
                    this.loginVerifyRetries = 0;
                    this.loginVerifyFailedFp = "";
                    this.loginGateActive = false;
                    this.webLoginFallback = false;
                    this.loginCodeAwaiting = false;
                    this.loginSubmitPending = false;
                    this.loginQrAwaiting = false;
                    this.loginQrBaselineFp = "";
                    this.loginQrNoUiPolls = 0;
                    this.loginState.reset();
                    AppLog.i("Login", "login detected, enter explore");
                    /* cookie 落盘 + 通知原生层整桥重置：桥页是闸门期
                       以游客身份加载的（登录框发 qrcode/create、不发
                       homefeed），不重置则登录后所有页面一直获取中。 */
                    CookieManager.getInstance().flush();
                    this.nativeState.setLoginEpoch(
                            this.nativeState.getLoginEpoch() + 1);
                    updateNativeVisibility();
                    if (this.webView != null) {
                        this.webView.loadUrl(HOME_URL);
                    }
                }

                /* 原生登录页动作：代填代点官方登录框。JS 找输入框/按钮的
                   口径放宽（placeholder/文案），结果 JSON 回写 loginState；
                   滑块/图形验证出现时自动切网页登录兜底。 */
                private static final String LOGIN_JS_HELPERS =
                        "function norm(s){return (s||'').replace(/\\s+/g,'');}"
                        + "function vis(e){if(!e)return false;var r=e.getBoundingClientRect();"
                        + "if(r.width<=0||r.height<=0)return false;"
                        + "var st=window.getComputedStyle(e);"
                        + "return st.display!=='none'&&st.visibility!=='hidden'"
                        + "&&parseFloat(st.opacity||'1')>0;}"
                        + "function findInput(keys){var ins=document.querySelectorAll('input');"
                        + "for(var i=0;i<ins.length;i++){var p=(ins[i].placeholder||'')+' '"
                        + "+(ins[i].type||'')+' '+(ins[i].name||'')+' '+(ins[i].id||'')+' '"
                        + "+(ins[i].getAttribute('aria-label')||'')+' '"
                        + "+(ins[i].getAttribute('autocomplete')||'');"
                        + "for(var j=0;j<keys.length;j++){if(p.indexOf(keys[j])>=0&&vis(ins[i]))return ins[i];}}return null;}"
                        /* placeholder 口径认不出时按形态兜底：手机号框
                           maxlength=11 或 type=tel；验证码框 maxlength
                           4-8。认不出框会让发码重试一直 noBox 空转。 */
                        + "function findPhoneInput(){var e=findInput(['手机号','手机号码','tel','phone']);"
                        + "if(e)return e;var ins=document.querySelectorAll('input');"
                        + "for(var i=0;i<ins.length;i++){if(!vis(ins[i]))continue;"
                        + "var ml=ins[i].maxLength;if(ml===11||ins[i].type==='tel')return ins[i];}"
                        + "return null;}"
                        + "function findCodeInput(){var e=findInput(['验证码','one-time-code']);"
                        + "if(e)return e;var ins=document.querySelectorAll('input');"
                        + "for(var i=0;i<ins.length;i++){if(!vis(ins[i]))continue;"
                        + "var ml=ins[i].maxLength;if(ml>=4&&ml<=8&&ml!==11)return ins[i];}"
                        + "return null;}"
                        /* 发码后官方切第二步：可能只有验证码框
                           （无手机号框），甚至六格分段输入
                           （每格 maxlength=1）。旧提交要求
                           手机号+验证码框同时在，分段格也认不出，
                           于是 summon 空转报「登录框未打开」。
                           统一走 hasCodeInput/fillCode/codeLen。 */
                        + "function codeBoxes(){var ins=document.querySelectorAll('input');"
                        + "var out=[];for(var i=0;i<ins.length;i++){"
                        + "if(!vis(ins[i]))continue;"
                        + "if(ins[i].maxLength===1&&ins[i].type!=='checkbox'"
                        + "&&ins[i].type!=='radio')out.push(ins[i]);}"
                        + "return out.length>=4?out:[];}"
                        + "function hasCodeInput(){return !!findCodeInput()"
                        + "||codeBoxes().length>=4;}"
                        + "function codeAnchor(){var b=codeBoxes();"
                        + "return b.length?b[0]:findCodeInput();}"
                        + "function fillCode(v){var b=codeBoxes();"
                        + "if(b.length>=4){for(var i=0;i<b.length&&i<v.length;i++)"
                        + "setVal(b[i],v.charAt(i));return b[0];}"
                        + "var cin=findCodeInput();if(cin)setVal(cin,v);"
                        + "return cin;}"
                        + "function clearCode(){var b=codeBoxes();"
                        + "if(b.length>=4){for(var i=0;i<b.length;i++)"
                        + "setVal(b[i],'');return;}"
                        + "var cin=findCodeInput();if(cin)setVal(cin,'');}"
                        + "function codeLen(){var b=codeBoxes();"
                        + "if(b.length>=4){var n=0;for(var i=0;i<b.length;i++)"
                        + "n+=(b[i].value||'').length;return n;}"
                        + "var cin=findCodeInput();"
                        + "return cin?(cin.value||'').length:0;}"
                        + "function setVal(e,v){if(e.value===v)return;try{e.focus();e.select();"
                        + "document.execCommand('insertText',false,v);}catch(err){}"
                        + "if(e.value!==v){var s=Object.getOwnPropertyDescriptor("
                        + "window.HTMLInputElement.prototype,'value').set;s.call(e,v);}"
                        + "try{e.dispatchEvent(new InputEvent('input',"
                        + "{bubbles:true,inputType:'insertText',data:v}));}"
                        + "catch(err){e.dispatchEvent(new Event('input',{bubbles:true}));}"
                        + "e.dispatchEvent(new Event('change',{bubbles:true}));"
                        + "e.dispatchEvent(new KeyboardEvent('keyup',{bubbles:true}));e.blur();}"
                        + "function btnDisabled(e){return !!(e.disabled"
                        + "||e.getAttribute('aria-disabled')==='true'"
                        + "||/(^|\\s)(disabled|disable)(\\s|$)/.test(e.className||''));}"
                        + "function findBtn(texts,root){var els=(root||document).querySelectorAll("
                        + "'button,a,div,span,p,li,[role=button],input[type=button],input[type=submit]');"
                        + "var best=null,bestScore=1e18;"
                        + "for(var i=0;i<els.length;i++){if(!vis(els[i]))continue;"
                        + "if(isAgreeLink(els[i]))continue;"
                        + "var t=norm(els[i].textContent||els[i].value"
                        + "||els[i].getAttribute('aria-label')||'');if(!t||t.length>24)continue;"
                        + "for(var j=0;j<texts.length;j++){var want=norm(texts[j]);"
                        + "var exact=(t===want);"
                        + "if(!exact&&!(t.indexOf(want)>=0&&t.length<=want.length+4))continue;"
                        + "var r=els[i].getBoundingClientRect();"
                        + "var score=(exact?0:100000)+j*10000+els[i].children.length*100"
                        + "+Math.min(r.width*r.height,9999)/100;"
                        + "if(score<bestScore){bestScore=score;best=els[i];}}}"
                        + "return best;}"
                        + "function ancestor(e,levels){var r=e;"
                        + "for(var k=0;k<levels&&r&&r.parentElement;k++)r=r.parentElement;return r;}"
                        + "function isAgreeLink(e){if(!e||e.tagName!=='A')return false;"
                        + "var h='';try{h=decodeURIComponent(e.href||'');}"
                        + "catch(err){h=e.href||'';}"
                        + "return /agree|agreement|protocol|privacy|terms|policy/i.test(h)"
                        + "||h.indexOf('用户协议')>=0||h.indexOf('隐私政策')>=0;}"
                        + "function clickEl(e){if(!e||isAgreeLink(e))return;"
                        + "try{e.scrollIntoView({block:'center'});}catch(err){}"
                        + "if(e.click)e.click();else e.dispatchEvent("
                        + "new MouseEvent('click',{bubbles:true}));}"
                        /* 点击诊断：中心点实际命中谁。findSubmitBtn
                           取面积最大者常是包裹按钮的外层 div，
                           对它 e.click() 事件只向上冒泡、内层
                           React onClick 永不触发（ruda-13 诊断
                           无登录请求记录实锤）。真实触摸/指针
                           序列打中心点，命中内层按钮本体。 */
                        + "function hitInfo(x,y){"
                        + "var e=document.elementFromPoint(x,y);"
                        + "if(!e)return 'none';return e.tagName+'.'"
                        + "+String(e.className||'').slice(0,40)"
                        + "+'['+norm(e.textContent||'').slice(0,12)+']';}"
                        + "function pointerTap(e){"
                        + "if(!e||isAgreeLink(e))return;"
                        + "try{e.scrollIntoView({block:'center'});}"
                        + "catch(err){}"
                        + "var r=e.getBoundingClientRect();"
                        + "var x=r.left+r.width/2,y=r.top+r.height/2;"
                        + "var t=document.elementFromPoint(x,y)||e;"
                        + "var o={bubbles:true,cancelable:true,"
                        + "clientX:x,clientY:y,button:0,buttons:1,"
                        + "pointerId:1,pointerType:'touch',"
                        + "isPrimary:true};"
                        + "try{t.dispatchEvent("
                        + "new PointerEvent('pointerdown',o));}"
                        + "catch(err){}"
                        + "t.dispatchEvent(new MouseEvent('mousedown',o));"
                        + "try{t.dispatchEvent("
                        + "new PointerEvent('pointerup',o));}"
                        + "catch(err){}"
                        + "t.dispatchEvent(new MouseEvent('mouseup',o));"
                        + "t.dispatchEvent(new MouseEvent('click',o));}"
                        /* 只勾协议行内的框：全页乱勾可能点中旁边的协议链接
                           把垫底页导航进协议页；框在 <a> 内时改设值+事件，
                           不 click，避免触发链接默认跳转。 */
                        + "function agree(){var cs=document.querySelectorAll('input[type=checkbox]');"
                        + "for(var i=0;i<cs.length;i++){var c=cs[i];if(c.checked)continue;"
                        + "var box=ancestor(c,4);var bt=box?(box.textContent||''):'';"
                        + "if(bt.indexOf('协议')<0&&bt.indexOf('同意')<0"
                        + "&&bt.indexOf('隐私')<0)continue;"
                        + "var inLink=false;for(var a=c.parentElement;a;a=a.parentElement)"
                        + "{if(isAgreeLink(a)){inLink=true;break;}}"
                        + "if(inLink){c.checked=true;"
                        + "c.dispatchEvent(new Event('input',{bubbles:true}));"
                        + "c.dispatchEvent(new Event('change',{bubbles:true}));}"
                        + "else c.click();}"
                        /* 自定义勾选框：官方协议行无 input[type=checkbox]
                           （ag=-1 实锤），是 div/span 图标框。找协议行内
                           左侧小尺寸非链接元素，未勾（无 checked/active
                           标记）才点，防把已勾的点掉。 */
                        + "var box=agreeBoxEl();"
                        + "if(box&&!agreeBoxChecked(box))pointerTap(box);}"
                        + "function agreeRow(){var els=document.querySelectorAll("
                        + "'div,span,p,label,li');var best=null,bestArea=1e18;"
                        + "for(var i=0;i<els.length;i++){var e=els[i];"
                        + "if(!vis(e))continue;var t=norm(e.textContent||'');"
                        + "if(t.length<6||t.length>90)continue;"
                        + "if(!(/已阅读|同意/.test(t)&&/协议|隐私/.test(t)))continue;"
                        + "var r=e.getBoundingClientRect();"
                        + "if(r.width<80||r.height<12||r.height>80)continue;"
                        + "var area=r.width*r.height;"
                        + "if(area<bestArea){bestArea=area;best=e;}}return best;}"
                        + "function agreeBoxEl(){var row=agreeRow();if(!row)return null;"
                        + "var els=row.querySelectorAll('input[type=checkbox],"
                        + "[role=checkbox],[class*=checkbox],[class*=check],"
                        + "i,svg,div,span');var rr=row.getBoundingClientRect();"
                        + "for(var i=0;i<els.length;i++){var e=els[i];"
                        + "if(isAgreeLink(e))continue;"
                        + "var a=false;for(var q=e;q&&q!==row;q=q.parentElement)"
                        + "{if(q.tagName==='A'){a=true;break;}}if(a)continue;"
                        + "var r=e.getBoundingClientRect();"
                        + "if(r.width<10||r.width>44||r.height<10||r.height>44)continue;"
                        + "if(r.left>rr.left+60)continue;"
                        + "if(norm(e.textContent||'').length>2)continue;"
                        + "return e.tagName==='svg'&&e.parentElement"
                        + "?e.parentElement:e;}return null;}"
                        + "function agreeBoxChecked(e){"
                        + "for(var q=e;q;q=q.parentElement){"
                        + "if(q.getAttribute&&q.getAttribute('aria-checked')==='true')"
                        + "return true;"
                        + "if(/(^|\\s|-|_)(checked|active|selected|is-check)/"
                        + ".test(String(q.className||'')))return true;"
                        + "if(q===agreeRow())break;}return false;}"
                        /* reds-alert 遮罩：未勾协议点登录，官方弹
                           reds-alert（请先同意协议类），mask 盖住按钮
                           中心，后续点击全打在 mask 上（ruda-14 诊断
                           hit=DIV.reds-alert-mask 实锤）。先点弹窗内
                           同意/确定钮关掉（同意类通常顺带勾选协议），
                           无钮才点 mask 本身。返回弹窗文案供日志。 */
                        + "function alertMask(){var ms=document.querySelectorAll("
                        + "'.reds-alert-mask,[class*=reds-alert-mask]');"
                        + "for(var i=0;i<ms.length;i++)if(vis(ms[i]))return ms[i];"
                        + "return null;}"
                        + "function dismissAlert(){var m=alertMask();if(!m)return '';"
                        + "var txt='';var roots=document.querySelectorAll("
                        + "'[class*=reds-alert]');"
                        + "for(var i=0;i<roots.length;i++){"
                        + "if(vis(roots[i]))txt+=norm(roots[i].textContent||'')+' ';}"
                        + "var want=['同意','我同意','同意并继续','确定','知道了',"
                        + "'我知道了','继续登录','确认'];"
                        + "var els=document.querySelectorAll("
                        + "'button,a,div,span,[role=button]');"
                        + "var best=null,bestRank=1e9;"
                        + "for(var i=0;i<els.length;i++){var e=els[i];"
                        + "if(!vis(e)||isAgreeLink(e))continue;"
                        + "var t=norm(e.textContent||'');"
                        + "var rank=want.indexOf(t);if(rank<0)continue;"
                        + "var r=e.getBoundingClientRect();"
                        + "if(r.width<40||r.height<20)continue;"
                        + "var inAlert=false;"
                        + "for(var q=e;q;q=q.parentElement){"
                        + "if(/reds-alert/.test(String(q.className||'')))"
                        + "{inAlert=true;break;}}"
                        + "var score=rank+(inAlert?0:100);"
                        + "if(score<bestRank){bestRank=score;best=e;}}"
                        + "if(best)pointerTap(best);else m.click();"
                        + "return (txt||'mask').slice(0,60);}"
                        + "function pageText(){return document.body?document.body.innerText:'';}"
                        /* 发码成功多信号：官方按钮变倒计时文案
                           （59秒后重新获取/重新获取(59)/59s）、重新获取
                           被禁用、已发送提示。旧判定只认代点成功回调，
                           回调被吞或框切形态后短信已到还显发送中。 */
                        + "function codeSentSignal(){var els=document.querySelectorAll("
                        + "'button,a,div,span,p,li,[role=button],input[type=button]');"
                        + "for(var i=0;i<els.length;i++){var e=els[i];"
                        + "if(!vis(e)||isAgreeLink(e))continue;"
                        + "var t=norm(e.textContent||e.value||'');"
                        + "if(!t||t.length>30)continue;"
                        + "if(/验证码已发送|短信已发送|已发送至|发送成功/.test(t))return 1;"
                        + "if(/\\d{1,3}秒/.test(t)&&/重新|获取|发送|后/.test(t))return 1;"
                        + "if(/^\\d{1,3}s$/i.test(t))return 1;"
                        + "if(/\\d{1,3}s/i.test(t)&&/重新获取|重新发送/.test(t))return 1;"
                        + "if(/\\d/.test(t)&&/重新获取|重新发送/.test(t))return 1;"
                        + "if(/重新获取|重新发送/.test(t)&&btnDisabled(e))return 1;}"
                        + "return 0;}"
                        /* 发码类错误文案（不含验证码错误等提交类，
                           防上一轮残留文案误杀本轮发码）。 */
                        + "function sendErrorText(){var t=pageText();"
                        + "var errs=['发送频繁','操作频繁','手机号格式','发送失败',"
                        + "'账号异常','网络异常'];"
                        + "for(var i=0;i<errs.length;i++){if(t.indexOf(errs[i])>=0)"
                        + "return errs[i];}return '';}"
                        /* 滑块判定须在视口内：官方页预载的验证节点常在屏外/
                           折叠区，旧判定只看尺寸与 computed style 会误判，
                           概率性自动切网页登录。 */
                        + "function captcha(t){var els=document.querySelectorAll('div,span,p');"
                        + "var vw=window.innerWidth||0,vh=window.innerHeight||0;"
                        + "for(var i=0;i<els.length;i++){var e=els[i];if(!vis(e))continue;"
                        + "var r=e.getBoundingClientRect();if(r.width<40||r.height<10)continue;"
                        + "var cx=r.left+r.width/2,cy=r.top+r.height/2;"
                        + "if(cx<0||cy<0||cx>vw||cy>vh)continue;"
                        + "var x=(e.textContent||'').trim();if(x.length>60)continue;"
                        + "if(x.indexOf('滑块验证')>=0||x.indexOf('安全验证')>=0"
                        + "||x.indexOf('图形验证码')>=0||x.indexOf('拖动滑块')>=0)return true;}"
                        + "return false;}"
                        + "function switchTab(texts){var b=findBtn(texts);if(b){clickEl(b);return true;}"
                        + "return false;}"
                        /* 登录框未弹出时主动唤起：/login 有时只落到发现页，
                           顶栏只有一个「登录」入口，不点它登录框永远不出现，
                           发码重试只能干等到报「登录框未就绪」。只认精确
                           文案（防点中「登录后查看」之类），取面积最小者；
                           协议链接照旧永不点。 */
                        /* 框已开（tab 文案在）就不唤起，防点中框内「登录」提交钮；
                           发码后第二步 tab 文案可能消失，只剩验证码框，
                           输入框在同样算框已开，绝不 summon 打断保活。 */
                        + "function summonLogin(){"
                        + "if(findPhoneInput()||hasCodeInput())return false;"
                        + "var pt=pageText();"
                        + "if(pt.indexOf('扫码登录')>=0||pt.indexOf('手机号登录')>=0"
                        + "||pt.indexOf('验证码登录')>=0||pt.indexOf('扫一扫')>=0||pt.indexOf('二维码已失效')>=0)return false;"
                        + "var want=['登录','立即登录',"
                        + "'登录/注册','注册/登录','手机号登录','验证码登录'];"
                        + "var els=document.querySelectorAll("
                        + "'button,a,div,span,p,li,[role=button]');"
                        + "var best=null,bestArea=1e18,bestRank=1e9;"
                        + "for(var i=0;i<els.length;i++){var e=els[i];"
                        + "if(!vis(e)||isAgreeLink(e))continue;"
                        + "var t=norm(e.textContent||'');"
                        + "var rank=want.indexOf(t);if(rank<0)continue;"
                        + "var r=e.getBoundingClientRect();"
                        + "if(r.width<20||r.height<14)continue;"
                        + "var area=r.width*r.height;"
                        + "if(rank<bestRank||(rank===bestRank&&area<bestArea))"
                        + "{bestRank=rank;bestArea=area;best=e;}}"
                        + "if(best){clickEl(best);return true;}return false;}"
                        /* 登录接口诊断钩子：只记路径（去 query）+
                           HTTP 状态+业务 code/success/msg，不记
                           token/手机号/验证码。fetch 与 XHR 双挂，
                           官方 axios 走哪条都截得到。 */
                        + "function installLoginNetHook(){"
                        + "if(window.__rudaLoginNetHooked)return;"
                        + "window.__rudaLoginNetHooked=1;"
                        + "window.__rudaLoginNet=window.__rudaLoginNet||[];"
                        + "function rec(u,st,txt){try{var p='';"
                        + "try{p=new URL(u,location.href).pathname;}"
                        + "catch(e){p=String(u||'').split('?')[0];}"
                        + "if(!/login|sms|captcha|verification|passport|user\\/me/i.test(p))return;"
                        + "var extra='';try{var j=JSON.parse(txt||'');"
                        + "if(j&&typeof j==='object'){extra=' code='"
                        + "+(j.code!==undefined?j.code:'?')+' success='"
                        + "+(j.success!==undefined?j.success:'?')"
                        + "+(j.msg?' msg='+String(j.msg).slice(0,40):'');}}catch(e){}"
                        + "window.__rudaLoginNet.push(p+' HTTP '+st+extra);"
                        + "if(window.__rudaLoginNet.length>12)"
                        + "window.__rudaLoginNet.shift();}catch(e){}}"
                        + "var of=window.fetch;"
                        + "if(of){window.fetch=function(){var a=arguments;"
                        + "var u=(a[0]&&a[0].url)||a[0]||'';"
                        + "rec(u,'pending','');"
                        + "return of.apply(this,a).then(function(r){"
                        + "try{r.clone().text().then(function(t){"
                        + "rec(u,r.status,t);});}catch(e){rec(u,r.status,'');}"
                        + "return r;},function(err){rec(u,0,'');throw err;});};}"
                        + "var xo=XMLHttpRequest.prototype.open;"
                        + "var xs=XMLHttpRequest.prototype.send;"
                        + "XMLHttpRequest.prototype.open=function(m,u){"
                        + "this.__rudaUrl=u;return xo.apply(this,arguments);};"
                        + "XMLHttpRequest.prototype.send=function(){var x=this;"
                        + "rec(x.__rudaUrl||'','pending','');"
                        + "x.addEventListener('loadend',function(){try{"
                        + "rec(x.__rudaUrl||'',x.status,x.responseText||'');"
                        + "}catch(e){}});return xs.apply(this,arguments);};}"
                        + "function loginNetDiag(){"
                        + "return (window.__rudaLoginNet||[]).join(' | ');}"
                        /* 协议勾选状态：无 checkbox 返回 -1（自定义勾选框）。 */
                        + "function agreeChecked(){"
                        + "var cs=document.querySelectorAll('input[type=checkbox]');"
                        + "var found=false;"
                        + "for(var i=0;i<cs.length;i++){var box=ancestor(cs[i],4);"
                        + "var bt=box?(box.textContent||''):'';"
                        + "if(bt.indexOf('协议')<0&&bt.indexOf('同意')<0"
                        + "&&bt.indexOf('隐私')<0)continue;"
                        + "found=true;if(cs[i].checked)return 1;}"
                        + "if(found)return 0;"
                        + "var box=agreeBoxEl();"
                        + "if(box)return agreeBoxChecked(box)?1:0;"
                        + "return -1;}"
                        /* 提交钮定位：只在验证码框祖先容器内找精确
                           「登录」，取面积最大者（提交钮本体）。
                           旧 findBtn 取最小面积，会点中顶栏「登录」
                           入口或钮内 span，且不查禁用，点了没反应
                           还回报 ok。 */
                        + "function findSubmitBtn(cin){"
                        + "var scopes=[ancestor(cin,6),ancestor(cin,8),"
                        + "ancestor(cin,10),document];"
                        + "for(var s=0;s<scopes.length;s++){var root=scopes[s];"
                        + "if(!root)continue;"
                        + "var els=root.querySelectorAll('button,[role=button],"
                        + "div,span,a,input[type=submit]');"
                        + "var best=null,bestArea=0;"
                        + "for(var i=0;i<els.length;i++){var e=els[i];"
                        + "if(!vis(e)||isAgreeLink(e))continue;"
                        + "var t=norm(e.textContent||e.value||'');"
                        + "if(t!=='登录'&&t!=='立即登录')continue;"
                        + "var r=e.getBoundingClientRect();"
                        + "if(r.width<60||r.height<24)continue;"
                        + "var area=r.width*r.height"
                        + "*(e.tagName==='BUTTON'?4:1);"
                        + "if(area>bestArea){bestArea=area;best=e;}}"
                        + "if(best)return best;}"
                        + "return null;}";

                private void nativeLoginSendCode(String phone) {
                    if (this.webView == null) return;
                    this.loginQrAwaiting = false;
                    this.loginQrBaselineFp = "";
                    this.loginQrNoUiPolls = 0;
                    this.loginCodeAwaiting = true;
                    this.loginSubmitPending = false;
                    this.loginGateNoUiPolls = 0;
                    this.loginSendClicked = false;
                    this.loginSendClickedAt = 0L;
                    this.loginState.setSending(true);
                    this.loginState.setError("");
                    this.loginState.setStatus("正在获取验证码…");
                    final int gen = ++this.loginSendGen;
                    /* 总看门狗：25 秒无终局必释放忙碌态给明确报错，
                       不许按钮永久卡「登录中…/发送中…」。 */
                    this.webView.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (gen != MainActivity.this.loginSendGen
                                    || !MainActivity.this.loginState
                                            .getSending()) return;
                            MainActivity.this.loginSendGen++;
                            if (MainActivity.this.loginSendClicked) {
                                /* 已代点且全程无错误文案：按已发处理，
                                   起倒计时，不再报超时。 */
                                MainActivity.this.confirmCodeSent();
                            } else {
                                MainActivity.this.loginState.setSending(false);
                                MainActivity.this.loginState.setStatus("");
                                MainActivity.this.loginState.setError(
                                        "获取验证码超时，若已收到短信可直接填码登录");
                            }
                        }
                    }, 25000L);
                    nativeLoginSendCodeAttempt(phone, 0, gen);
                }

                /* 官方页是分步 DOM：扫码页先切手机号 tab，填号后发码按钮
                   才渲染/启用。单次同步查找必然概率性找不到，故分步重试：
                   切 tab → 等 DOM → 填号（真实 insertText 触发 React 校验）
                   → 祖先容器内找发码按钮 → 无则点「下一步/登录」推进。 */
                private void nativeLoginSendCodeAttempt(final String phone,
                        final int attempt, final int gen) {
                    if (gen != this.loginSendGen) return;
                    if (this.webView == null || !this.loginGateActive) {
                        this.loginState.setSending(false);
                        return;
                    }
                    /* 单次回调看门狗：导航/reload 可能吞掉
                       evaluateJavascript 回调，3.5 秒无回音按重试推进，
                       迟到回调凭代次+attempt 作废。 */
                    final boolean[] answered = {false};
                    this.webView.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (answered[0]
                                    || gen != MainActivity.this
                                            .loginSendGen) return;
                            answered[0] = true;
                            if (attempt < 11) {
                                MainActivity.this
                                        .nativeLoginSendCodeAttempt(
                                                phone, attempt + 1, gen);
                            } else {
                                MainActivity.this.loginSendGen++;
                                if (MainActivity.this.loginSendClicked) {
                                    MainActivity.this.confirmCodeSent();
                                } else {
                                    MainActivity.this.loginState
                                            .setSending(false);
                                    MainActivity.this.loginState
                                            .setStatus("");
                                    MainActivity.this.loginState.setError(
                                            "获取验证码超时，若已收到短信可直接填码登录");
                                }
                            }
                        }
                    }, 3500L);
                    String js = "(function(){try{" + LOGIN_JS_HELPERS
                            + "installLoginNetHook();"
                            + "var attemptNo=" + attempt + ";"
                            + "var wasClicked="
                            + (this.loginSendClicked ? 1 : 0) + ";"
                            + "var t=pageText();if(captcha(t))return JSON.stringify({ok:0,captcha:1});"
                            /* 先探成功信号：上一轮已点发码、回调被吞时，
                               官方框已是倒计时文案，直接确认已发，
                               不再重复找按钮空转。 */
                            + "if(attemptNo>0&&codeSentSignal())"
                            + "return JSON.stringify({ok:1,sent:1});"
                            + "if(wasClicked){var se=sendErrorText();"
                            + "if(se)return JSON.stringify({ok:0,msg:se});}"
                            + "var cin=codeAnchor();"
                            + "if(!cin)switchTab(['手机号登录','手机登录','验证码登录',"
                            + "'短信登录','短信验证码登录']);"
                            + "var inp=findPhoneInput();"
                            /* 两步流切到验证码页（只有验证码框、无手机号
                               框）即上一步已触发发码，按已发确认，
                               不再当 noBox 显「正在打开登录框…」。 */
                            + "if(cin&&!inp&&(wasClicked||attemptNo>0))"
                            + "return JSON.stringify({ok:1,sent:1});"
                            + "if(!inp){var summoned=summonLogin();"
                            + "return JSON.stringify({ok:0,retry:1,noBox:1,"
                            + "summoned:summoned?1:0,"
                            + "msg:'登录框未就绪，稍后再试'});}"
                            + "agree();setVal(inp," + JSONObject.quote(phone) + ");agree();"
                            + "cin=codeAnchor();"
                            + "var texts=['获取验证码','发送验证码','获取短信验证码',"
                            + "'发送短信验证码','重新获取','重新发送','发送','获取'];"
                            + "var btn=(cin?findBtn(texts,ancestor(cin,6)):null)"
                            + "||findBtn(texts,ancestor(inp,8))"
                            + "||findBtn(texts.slice(0,6));"
                            /* 点过之后按钮被禁用（倒计时中官方常禁用
                               且文案未必带数字）：按已发确认。 */
                            + "if(btn&&btnDisabled(btn)&&wasClicked)"
                            + "return JSON.stringify({ok:1,sent:1});"
                            + "if(btn&&btnDisabled(btn))return JSON.stringify({ok:0,retry:1,"
                            + "msg:'发送太频繁，稍后再试'});"
                            + "if(btn){clickEl(btn);"
                            + "return JSON.stringify({ok:1,clicked:1});}"
                            + "if(!cin){var next=findBtn(['下一步','继续','登录/注册',"
                            + "'立即登录','登录'],ancestor(inp,8))"
                            + "||findBtn(['下一步','继续']);"
                            + "if(next&&!btnDisabled(next)){clickEl(next);"
                            + "return JSON.stringify({ok:0,retry:1,clicked:1,"
                            + "msg:'未找到获取验证码按钮'});}}"
                            + "return JSON.stringify({ok:0,retry:1,"
                            + "msg:'未找到获取验证码按钮'});"
                            + "}catch(e){return JSON.stringify({ok:0,retry:1,"
                            + "msg:String(e)});}})();";
                    this.webView.evaluateJavascript(js, new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            if (answered[0]
                                    || gen != MainActivity.this
                                            .loginSendGen) return;
                            answered[0] = true;
                            JSONObject o = parseJsJson(value);
                            if (o != null && o.optInt("clicked") == 1
                                    && !MainActivity.this.loginSendClicked) {
                                MainActivity.this.loginSendClicked = true;
                                MainActivity.this.loginSendClickedAt =
                                        System.currentTimeMillis();
                            }
                            /* 超时兜底：已代点超 7 秒、历轮探测无错误
                               文案（有错误会走非 retry 分支），按已发
                               确认起倒计时，不等 25 秒看门狗报错。 */
                            if (o != null && o.optInt("retry") == 1
                                    && MainActivity.this.loginSendClicked
                                    && System.currentTimeMillis()
                                            - MainActivity.this
                                                    .loginSendClickedAt
                                            > 7000L) {
                                MainActivity.this.loginSendGen++;
                                MainActivity.this.confirmCodeSent();
                                return;
                            }
                            if (o != null && o.optInt("retry") == 1
                                    && attempt < 11
                                    && MainActivity.this.webView != null
                                    && MainActivity.this.loginGateActive) {
                                if (MainActivity.this.loginSendClicked) {
                                    MainActivity.this.loginState
                                            .setStatus("正在确认发送…");
                                } else if (o.optInt("noBox") == 1) {
                                    MainActivity.this.loginState
                                            .setStatus("正在打开登录框…");
                                    String url = MainActivity.this.webView
                                            .getUrl();
                                    boolean onLogin = url != null
                                            && url.contains("/login");
                                    /* 唤起数次仍无框：不在 /login 就导航过去。
                                       不再 reload：在 /login 重载会关掉已开的
                                       登录框、吞回调，正是发码卡死的来源。 */
                                    if (attempt == 4 && !onLogin) {
                                        MainActivity.this.webView
                                                .loadUrl(LOGIN_URL);
                                    }
                                }
                                long delay = 400L + attempt * 300L;
                                MainActivity.this.webView.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        MainActivity.this
                                                .nativeLoginSendCodeAttempt(
                                                        phone, attempt + 1,
                                                        gen);
                                    }
                                }, delay);
                                return;
                            }
                            if (o != null && o.optInt("retry") == 1) {
                                MainActivity.this.loginSendGen++;
                                if (MainActivity.this.loginSendClicked) {
                                    MainActivity.this.confirmCodeSent();
                                    return;
                                }
                                MainActivity.this.loginState.setSending(false);
                                MainActivity.this.loginState.setStatus("");
                                String msg = o.optString("msg",
                                        "未找到获取验证码按钮");
                                if (o.optInt("noBox") == 1) {
                                    msg = "登录框未打开，请点下方网页登录";
                                } else if (msg.indexOf("未找到") >= 0) {
                                    msg = "未找到获取验证码按钮，请使用网页登录";
                                }
                                MainActivity.this.loginCodeAwaiting
                                        = false;
                                MainActivity.this.loginState.setError(msg);
                                return;
                            }
                            MainActivity.this.loginSendGen++;
                            handleLoginJsResult(value, true);
                        }
                    });
                }

                private void nativeLoginSubmit(String phone, String code) {
                    if (this.webView == null) return;
                    /* 记提交前指纹：验证时对照 web_session 是否真
                       换发（日志诊断）；新提交清失败指纹允许再验。 */
                    this.loginSubmitBaselineFp = loginCookieFingerprint();
                    this.loginVerifyFailedFp = "";
                    this.loginVerifyRetries = 0;
                    this.loginQrAwaiting = false;
                    this.loginQrBaselineFp = "";
                    this.loginQrNoUiPolls = 0;
                    this.loginCodeAwaiting = false;
                    this.loginSubmitPending = true;
                    this.loginSubmitClickedAt = 0L;
                    this.loginNetDiag = "";
                    this.loginClickDiag = "";
                    this.loginState.setSubmitting(true);
                    this.loginState.setError("");
                    this.loginState.setStatus("登录中…");
                    final int gen = ++this.loginSubmitGen;
                    /* 总看门狗 45 秒：旧 25 秒比验证链还短——
                       代点后 probe 候选（约 9 秒）+ user/me
                       验证 15 秒超时 + 重试 2 秒 + 再验 15 秒
                       本就超 25 秒，看门狗在验证中途触发，
                       报错「登录超时」且不带诊断（ruda-12
                       真机）。验证进行中顺延，不抢先判死。 */
                    this.webView.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (gen != MainActivity.this.loginSubmitGen
                                    || !MainActivity.this.loginState
                                            .getSubmitting()
                                    || !MainActivity.this
                                            .loginGateActive) return;
                            if (MainActivity.this.loginVerifyPending
                                    && MainActivity.this.webView
                                            != null) {
                                MainActivity.this.webView
                                        .postDelayed(this, 10000L);
                                return;
                            }
                            MainActivity.this.failLoginSubmit(gen,
                                    "登录超时，请重试或点下方网页登录");
                        }
                    }, 45000L);
                    nativeLoginSubmitAttempt(phone, code, 0, gen);
                }

                /* 与发码同理：登录框未弹出先唤起+等待重试，不直接报错。 */
                private void nativeLoginSubmitAttempt(final String phone,
                        final String code, final int attempt,
                        final int gen) {
                    if (gen != this.loginSubmitGen) return;
                    if (this.webView == null || !this.loginGateActive) {
                        this.loginState.setSubmitting(false);
                        return;
                    }
                    final boolean[] answered = {false};
                    this.webView.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (answered[0]
                                    || gen != MainActivity.this
                                            .loginSubmitGen) return;
                            answered[0] = true;
                            if (attempt < 11) {
                                MainActivity.this
                                        .nativeLoginSubmitAttempt(phone,
                                                code, attempt + 1, gen);
                            } else {
                                MainActivity.this.failLoginSubmit(gen,
                                        "登录超时，请重试或点下方网页登录");
                            }
                        }
                    }, 3500L);
                    /* 两阶段提交：先填+勾+挂 net 钩子，隔 700ms
                       等 React 状态刷新（按钮禁用态更新）再点。
                       旧版同 tick 填完立刻 btn.click()，官方钮
                       还处禁用闭包，点击被吞且不查禁用直接报 ok，
                       登录请求根本没发，验证必 guest=true。 */
                    /* 发码后官方多切第二步：只有验证码框
                       （或六格分段）、无手机号框。旧版要求
                       两框同在且先 switchTab，框明明开着也
                       判 noBox，summon 又因 tab 文案在场被
                       挡下，空转 12 次报「登录框未打开」，
                       中途 loadUrl 还打断已发码会话。改：
                       验证码框在即填码提交，手机号框有才填；
                       两框皆无才切 tab/summon 重唤。 */
                    String js = "(function(){try{" + LOGIN_JS_HELPERS
                            + "installLoginNetHook();"
                            + "window.__rudaLoginNet=[];"
                            + "if(!hasCodeInput()&&!findPhoneInput())"
                            + "switchTab(['手机号登录','验证码登录','短信登录']);"
                            + "var inp=findPhoneInput();"
                            + "var cin=codeAnchor();"
                            + "if(!cin){var summoned=summonLogin();"
                            + "return JSON.stringify({ok:0,retry:1,noBox:1,"
                            + "summoned:summoned?1:0,"
                            + "hasPhone:inp?1:0,url:location.pathname,"
                            + "msg:'登录框未就绪，稍后再试'});}"
                            + "agree();if(inp)setVal(inp,"
                            + JSONObject.quote(phone) + ");"
                            + "fillCode(" + JSONObject.quote(code)
                            + ");agree();"
                            + "var btn=findSubmitBtn(cin);"
                            + "return JSON.stringify({ok:1,filled:1,"
                            + "pv:inp?(inp.value||'').length:-1,"
                            + "cv:codeLen(),seg:codeBoxes().length,"
                            + "ag:agreeChecked(),"
                            + "bd:btn?(btnDisabled(btn)?1:0):-1});"
                            + "}catch(e){return JSON.stringify({ok:0,msg:String(e)});}})();";
                    this.webView.evaluateJavascript(js, new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            if (answered[0]
                                    || gen != MainActivity.this
                                            .loginSubmitGen) return;
                            answered[0] = true;
                            JSONObject o = parseJsJson(value);
                            if (o != null && o.optInt("retry") == 1
                                    && attempt < 11
                                    && MainActivity.this.webView != null
                                    && MainActivity.this.loginGateActive) {
                                AppLog.i("Login", "submit noBox attempt="
                                        + attempt + " summoned="
                                        + o.optInt("summoned")
                                        + " hasPhone="
                                        + o.optInt("hasPhone")
                                        + " url=" + o.optString("url"));
                                MainActivity.this.loginState
                                        .setStatus("正在打开登录框…");
                                String url = MainActivity.this.webView
                                        .getUrl();
                                boolean onLogin = url != null
                                        && url.contains("/login");
                                /* 框真不在才导航：已发码会话靠
                                   手机号+验证码在服务端校验，
                                   重开框填同码仍有效；但只在
                                   summon 数次无果后走这一步。 */
                                if (attempt == 4 && !onLogin) {
                                    MainActivity.this.webView
                                            .loadUrl(LOGIN_URL);
                                }
                                MainActivity.this.webView.postDelayed(
                                        new Runnable() {
                                            @Override
                                            public void run() {
                                                MainActivity.this
                                                        .nativeLoginSubmitAttempt(
                                                                phone, code,
                                                                attempt + 1,
                                                                gen);
                                            }
                                        }, 350L + attempt * 150L);
                                return;
                            }
                            if (o != null && o.optInt("retry") == 1) {
                                MainActivity.this.loginSubmitGen++;
                                MainActivity.this.loginState
                                        .setSubmitting(false);
                                MainActivity.this.loginState.setStatus("");
                                MainActivity.this.loginSubmitPending
                                        = false;
                                MainActivity.this.loginCodeAwaiting
                                        = true;
                                MainActivity.this.loginState.setError(
                                        "登录框未打开，请点下方网页登录"
                                                + MainActivity.this
                                                        .loginDiagSuffix());
                                return;
                            }
                            if (o != null && o.optInt("filled") == 1) {
                                AppLog.i("Login", "submit filled pv="
                                        + o.optInt("pv") + " cv="
                                        + o.optInt("cv") + " ag="
                                        + o.optInt("ag") + " btnDisabled="
                                        + o.optInt("bd"));
                                if (MainActivity.this.webView != null) {
                                    MainActivity.this.webView
                                            .postDelayed(new Runnable() {
                                                @Override
                                                public void run() {
                                                    MainActivity.this
                                                            .nativeLoginSubmitClick(
                                                                    phone,
                                                                    code,
                                                                    gen, 0, 0);
                                                }
                                            }, 700L);
                                }
                                return;
                            }
                            MainActivity.this.loginSubmitGen++;
                            MainActivity.this.loginState.setStatus("登录中…");
                            handleLoginJsResult(value, false);
                            // 点完等官方校验：错误文案/滑块延迟出现，多探几次；
                            // 12 秒仍在闸门且无结果给明确报错，不许状态
                            // 永久停在「登录中…」。
                            if (MainActivity.this.webView != null) {
                                for (long d : new long[]{1600L, 4000L,
                                        8000L}) {
                                    MainActivity.this.webView.postDelayed(
                                            new Runnable() {
                                                @Override
                                                public void run() {
                                                    MainActivity.this
                                                            .probeLoginError();
                                                }
                                            }, d);
                                }
                                MainActivity.this.webView.postDelayed(
                                        new Runnable() {
                                            @Override
                                            public void run() {
                                                if (!MainActivity.this
                                                        .loginGateActive
                                                        || !MainActivity.this
                                                                .loginSubmitPending) {
                                                    return;
                                                }
                                                MainActivity.this
                                                        .loginSubmitPending
                                                        = false;
                                                MainActivity.this
                                                        .loginCodeAwaiting
                                                        = true;
                                                MainActivity.this.loginState
                                                        .setStatus("");
                                                MainActivity.this.loginState
                                                        .setError("登录无响应，请重试或点下方网页登录"
                                                                + MainActivity.this
                                                                        .loginDiagSuffix());
                                            }
                                        }, 30000L);
                            }
                        }
                    });
                }

                /* 诊断后缀：登录接口截获回写原生页。空记录本身
                   就是结论——代点没真发出登录请求。 */
                private String loginDiagSuffix() {
                    return "\n诊断："
                            + (this.loginNetDiag.isEmpty()
                                    ? "无登录请求记录（代点未真提交）"
                                    : this.loginNetDiag)
                            + (this.loginClickDiag.isEmpty() ? ""
                                    : "\n点击：" + this.loginClickDiag);
                }

                /* 提交第二阶段（换打法，ruda-13 诊断实锤）：
                   旧版 clickEl 只 e.click()，findSubmitBtn 取
                   面积最大者常是包裹按钮的外层 div，事件只
                   向上冒泡、内层 React onClick 永不触发，
                   登录请求根本没发。改三级点击，每级点后
                   2 秒查 net 诊断，无请求记录自动换下一级：
                   0=真实坐标触摸注入（dispatchTouchEvent 打
                   按钮中心，命中最上层内层按钮）；
                   1=PointerEvent+Mouse 全序列打中心命中元素；
                   2=中心命中元素 click（+钮本体兜底）。 */
                private void nativeLoginSubmitClick(final String phone,
                        final String code, final int gen,
                        final int mode, final int disabledTry) {
                    if (gen != this.loginSubmitGen || this.webView == null
                            || !this.loginGateActive) {
                        return;
                    }
                    String js = "(function(){try{" + LOGIN_JS_HELPERS
                            + "installLoginNetHook();"
                            + "var am=dismissAlert();"
                            + "if(am)return JSON.stringify({ok:0,"
                            + "retryClick:1,mask:am,cv:codeLen(),"
                            + "ag:agreeChecked()});"
                            + "var inp=findPhoneInput();"
                            + "var cin=codeAnchor();"
                            + "if(!cin)return JSON.stringify("
                            + "{ok:0,gone:1,msg:'登录框已消失'});"
                            + "if(inp&&(inp.value||'')!=="
                            + JSONObject.quote(phone)
                            + ")setVal(inp," + JSONObject.quote(phone) + ");"
                            + "if(codeLen()!==" + code.length()
                            + ")fillCode(" + JSONObject.quote(code) + ");"
                            + "agree();"
                            + "var btn=findSubmitBtn(cin);"
                            /* 分段格填满常自动提交、无登录钮：
                               按已点击处理等 probe/验证判定。 */
                            + "if(!btn&&codeBoxes().length>=4"
                            + "&&codeLen()>=" + code.length() + ")"
                            + "return JSON.stringify({ok:1,clicked:1,"
                            + "auto:1,cv:codeLen(),ag:agreeChecked(),bd:0});"
                            + "if(!btn)return JSON.stringify({ok:0,gone:1,"
                            + "msg:'未找到登录按钮',cv:codeLen(),"
                            + "ag:agreeChecked()});"
                            + "var inner=btn.querySelector"
                            + "?btn.querySelector('button'):null;"
                            + "if(btnDisabled(btn)"
                            + "||(inner&&btnDisabled(inner))){"
                            + "clearCode();fillCode("
                            + JSONObject.quote(code) + ");agree();"
                            + "return JSON.stringify({ok:0,retryClick:1,"
                            + "bd:1,cv:codeLen(),"
                            + "ag:agreeChecked()});}"
                            + "try{btn.scrollIntoView({block:'center'});}"
                            + "catch(err){}"
                            + "var r=btn.getBoundingClientRect();"
                            + "var cx=r.left+r.width/2,"
                            + "cy=r.top+r.height/2;"
                            + "var info={cv:codeLen(),ag:agreeChecked(),"
                            + "bd:0,cx:cx,cy:cy,iw:window.innerWidth,"
                            + "ih:window.innerHeight,"
                            + "btn:btn.tagName+'.'"
                            + "+String(btn.className||'').slice(0,40),"
                            + "hit:hitInfo(cx,cy),"
                            + "pe:getComputedStyle(btn).pointerEvents};"
                            + "if(" + mode + "===1){pointerTap(btn);"
                            + "info.ok=1;info.clicked=1;"
                            + "return JSON.stringify(info);}"
                            + "if(" + mode + "===2){"
                            + "var t=document.elementFromPoint(cx,cy);"
                            + "if(t&&!isAgreeLink(t))t.click();"
                            + "if(!t||!btn.contains(t))btn.click();"
                            + "info.ok=1;info.clicked=1;"
                            + "return JSON.stringify(info);}"
                            + "info.ok=1;info.ready=1;"
                            + "return JSON.stringify(info);"
                            + "}catch(e){return JSON.stringify({ok:0,"
                            + "msg:String(e)});}})();";
                    this.webView.evaluateJavascript(js,
                            new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            if (gen != MainActivity.this
                                    .loginSubmitGen) return;
                            JSONObject o = parseJsJson(value);
                            if (o != null
                                    && o.optInt("retryClick") == 1) {
                                AppLog.i("Login",
                                        "submit retry try="
                                        + disabledTry + " cv="
                                        + o.optInt("cv") + " ag="
                                        + o.optInt("ag") + " mask="
                                        + o.optString("mask", ""));
                                if (disabledTry < 4
                                        && MainActivity.this.webView
                                                != null) {
                                    MainActivity.this.webView
                                            .postDelayed(new Runnable() {
                                                @Override
                                                public void run() {
                                                    MainActivity.this
                                                            .nativeLoginSubmitClick(
                                                                    phone,
                                                                    code,
                                                                    gen, mode,
                                                                    disabledTry
                                                                            + 1);
                                                }
                                            }, 700L);
                                } else {
                                    MainActivity.this.loginSubmitGen++;
                                    MainActivity.this
                                            .loginSubmitPending = false;
                                    MainActivity.this
                                            .loginCodeAwaiting = true;
                                    MainActivity.this.loginState
                                            .setSubmitting(false);
                                    MainActivity.this.loginState
                                            .setStatus("");
                                    MainActivity.this.loginState
                                            .setError("官方登录按钮未启用"
                                                    + "（验证码/协议未被识别，cv="
                                                    + o.optInt("cv")
                                                    + " ag="
                                                    + o.optInt("ag")
                                                    + "），请点下方网页登录"
                                                    + MainActivity.this
                                                            .loginDiagSuffix());
                                }
                                return;
                            }
                            /* 已点过一轮后框消失=大概率登录已
                               生效跳页，不许判失败，交 probe/
                               闸门轮询验证。 */
                            if (o != null && o.optInt("gone") == 1
                                    && (mode > 0 || disabledTry > 0)) {
                                AppLog.i("Login",
                                        "submit box gone after mode="
                                        + mode + ", await verify");
                                MainActivity.this.probeLoginError();
                                return;
                            }
                            if (o == null || (o.optInt("clicked") != 1
                                    && o.optInt("ready") != 1)) {
                                MainActivity.this.loginSubmitGen++;
                                MainActivity.this.loginSubmitPending
                                        = false;
                                MainActivity.this.loginCodeAwaiting
                                        = true;
                                MainActivity.this.loginState
                                        .setSubmitting(false);
                                MainActivity.this.loginState
                                        .setStatus("");
                                MainActivity.this.loginState.setError(
                                        (o == null ? "登录页未就绪"
                                                : o.optString("msg",
                                                        "登录点击失败"))
                                                + MainActivity.this
                                                        .loginDiagSuffix());
                                return;
                            }
                            MainActivity.this.loginClickDiag =
                                    "mode=" + mode + " btn="
                                    + o.optString("btn") + " hit="
                                    + o.optString("hit") + " pe="
                                    + o.optString("pe") + " cv="
                                    + o.optInt("cv") + " ag="
                                    + o.optInt("ag") + " bd="
                                    + o.optInt("bd");
                            if (o.optInt("ready") == 1) {
                                /* 真实触摸注入：CSS 坐标按
                                   innerWidth→WebView 宽换算。 */
                                double iw = o.optDouble("iw", 0);
                                double cx = o.optDouble("cx", 0);
                                double cy = o.optDouble("cy", 0);
                                if (iw > 0 && MainActivity.this
                                        .webView != null) {
                                    float fx = (float) (cx
                                            * MainActivity.this.webView
                                                    .getWidth() / iw);
                                    float fy = (float) (cy
                                            * MainActivity.this.webView
                                                    .getWidth() / iw);
                                    MainActivity.this
                                            .injectWebViewTap(fx, fy);
                                }
                            }
                            MainActivity.this.loginSubmitClickedAt =
                                    System.currentTimeMillis();
                            AppLog.i("Login", "submit clicked "
                                    + MainActivity.this.loginClickDiag);
                            MainActivity.this.loginState
                                    .setStatus("登录中…");
                            if (MainActivity.this.webView != null) {
                                if (mode == 0) {
                                    /* probe 窗口放宽到 26 秒 */
                                    for (long d : new long[]{1600L,
                                            4000L, 8000L, 12000L,
                                            18000L, 26000L}) {
                                        MainActivity.this.webView
                                                .postDelayed(
                                                        new Runnable() {
                                                            @Override
                                                            public void
                                                                    run() {
                                                                MainActivity
                                                                        .this
                                                                        .probeLoginError();
                                                            }
                                                        }, d);
                                    }
                                }
                                /* 点后 2 秒无请求记录自动换打法 */
                                MainActivity.this.webView.postDelayed(
                                        new Runnable() {
                                            @Override
                                            public void run() {
                                                MainActivity.this
                                                        .checkLoginClickEffect(
                                                                phone, code,
                                                                gen, mode);
                                            }
                                        }, 2000L);
                            }
                        }
                    });
                }

                /* 真实坐标触摸注入垫底 WebView：闸门期触摸
                   监听全吞（防穿透），注入前摘掉、注入后
                   updateNativeVisibility 恢复。DOWN/UP 同
                   坐标间隔 80ms，WebView 合成 pointer/touch/
                   click 全序列，命中中心最上层元素。 */
                private void injectWebViewTap(float x, float y) {
                    if (this.webView == null) return;
                    long down = SystemClock.uptimeMillis();
                    MotionEvent d = MotionEvent.obtain(down, down,
                            MotionEvent.ACTION_DOWN, x, y, 0);
                    MotionEvent u = MotionEvent.obtain(down, down + 80L,
                            MotionEvent.ACTION_UP, x, y, 0);
                    this.webView.setOnTouchListener(null);
                    try {
                        this.webView.dispatchTouchEvent(d);
                        this.webView.dispatchTouchEvent(u);
                    } finally {
                        d.recycle();
                        u.recycle();
                        updateNativeVisibility();
                    }
                    AppLog.i("Login", "inject tap x=" + x + " y=" + y
                            + " webW=" + this.webView.getWidth()
                            + " webH=" + this.webView.getHeight());
                }

                /* 点后 2 秒验效：net 有记录=请求已发，交
                   probe/验证；指纹换发/验证中=已生效不重试；
                   无记录换下一级点击，三级全空明确报错带
                   点击诊断（btn/hit/cv/ag/bd）。 */
                private void checkLoginClickEffect(final String phone,
                        final String code, final int gen,
                        final int mode) {
                    if (gen != this.loginSubmitGen || this.webView == null
                            || !this.loginGateActive
                            || !this.loginSubmitPending
                            || this.loginVerifyPending) return;
                    if (!loginCookieFingerprint()
                            .equals(this.loginSubmitBaselineFp)) {
                        AppLog.i("Login",
                                "click effect fp changed mode=" + mode);
                        probeLoginError();
                        return;
                    }
                    final boolean[] answered = {false};
                    this.webView.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (answered[0]
                                    || gen != MainActivity.this
                                            .loginSubmitGen) return;
                            answered[0] = true;
                            MainActivity.this.nextLoginClickMode(
                                    phone, code, gen, mode, "");
                        }
                    }, 1500L);
                    this.webView.evaluateJavascript(
                            "(function(){try{" + LOGIN_JS_HELPERS
                            + "var net=loginNetDiag();"
                            + "var am=net?'':dismissAlert();"
                            + "return JSON.stringify({net:net,mask:am});}"
                            + "catch(e){return JSON.stringify({net:''});}})();",
                            new ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String value) {
                                    if (answered[0]
                                            || gen != MainActivity.this
                                                    .loginSubmitGen) return;
                                    answered[0] = true;
                                    JSONObject o = MainActivity.this
                                            .parseJsJson(value);
                                    String net = o == null ? ""
                                            : o.optString("net", "");
                                    String mask = o == null ? ""
                                            : o.optString("mask", "");
                                    if (!mask.isEmpty()
                                            && net.isEmpty()) {
                                        /* 点击触发了协议弹窗且已
                                           点同意关掉：回 mode0
                                           重新提交，不再往下换
                                           打法打 mask。 */
                                        AppLog.i("Login",
                                                "click alert dismissed: "
                                                + mask);
                                        MainActivity.this.webView
                                                .postDelayed(new Runnable() {
                                                    @Override
                                                    public void run() {
                                                        MainActivity.this
                                                                .nativeLoginSubmitClick(
                                                                        phone,
                                                                        code,
                                                                        gen,
                                                                        0, 1);
                                                    }
                                                }, 700L);
                                        return;
                                    }
                                    MainActivity.this.nextLoginClickMode(
                                            phone, code, gen, mode, net);
                                }
                            });
                }

                private void nextLoginClickMode(String phone,
                        String code, int gen, int mode, String net) {
                    if (gen != this.loginSubmitGen
                            || !this.loginGateActive
                            || !this.loginSubmitPending
                            || this.loginVerifyPending) return;
                    if (net != null && !net.isEmpty()) {
                        this.loginNetDiag = net;
                        AppLog.i("Login", "click effect net mode="
                                + mode + " net=" + net);
                        return;
                    }
                    if (mode < 2) {
                        AppLog.i("Login", "click no request mode="
                                + mode + " -> mode=" + (mode + 1)
                                + " " + this.loginClickDiag);
                        nativeLoginSubmitClick(phone, code, gen,
                                mode + 1, 0);
                    } else {
                        failLoginSubmit(gen,
                                "登录点击无响应（三种点击均未发出请求），"
                                        + "请点下方网页登录");
                    }
                }

                /* 提交失败统一出口：先现读一遍页面 net 诊断
                   （probe 末次读取后官方响应才回来时，字段里
                   是旧值/空值），再报错必带诊断后缀——无记录
                   明示代点未真提交，有 pending 明示发了没回。 */
                private void failLoginSubmit(final int gen,
                        final String msg) {
                    if (gen != this.loginSubmitGen) return;
                    this.loginSubmitGen++;
                    this.loginSubmitPending = false;
                    this.loginCodeAwaiting = true;
                    this.loginState.setSubmitting(false);
                    this.loginState.setStatus("");
                    AppLog.i("Login", "submit failed: " + msg
                            + " clickedAt=" + this.loginSubmitClickedAt
                            + " verifyPending=" + this.loginVerifyPending
                            + " net=" + this.loginNetDiag);
                    if (this.webView == null || !this.loginGateActive) {
                        this.loginState.setError(msg + loginDiagSuffix());
                        return;
                    }
                    final boolean[] answered = {false};
                    this.webView.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (answered[0]
                                    || MainActivity.this.loginSubmitGen
                                            != gen + 1) return;
                            answered[0] = true;
                            MainActivity.this.loginState.setError(msg
                                    + MainActivity.this
                                            .loginDiagSuffix());
                        }
                    }, 1500L);
                    this.webView.evaluateJavascript(
                            "(function(){try{" + LOGIN_JS_HELPERS
                            + "return JSON.stringify({net:loginNetDiag(),"
                            + "url:location.pathname});}"
                            + "catch(e){return JSON.stringify({net:''});}})();",
                            new ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String value) {
                                    if (answered[0]
                                            || MainActivity.this
                                                    .loginSubmitGen
                                                    != gen + 1) return;
                                    answered[0] = true;
                                    JSONObject o = MainActivity.this
                                            .parseJsJson(value);
                                    String net = o == null ? ""
                                            : o.optString("net", "");
                                    if (!net.isEmpty()) {
                                        MainActivity.this.loginNetDiag
                                                = net;
                                    }
                                    AppLog.i("Login",
                                            "submit fail diag url="
                                            + (o == null ? ""
                                                    : o.optString("url"))
                                            + " net="
                                            + MainActivity.this
                                                    .loginNetDiag);
                                    MainActivity.this.loginState
                                            .setError(msg + MainActivity.this
                                                    .loginDiagSuffix());
                                }
                            });
                }

                private void probeLoginError() {
                    if (!this.loginGateActive || this.webLoginFallback
                            || this.webView == null) return;
                    String js = "(function(){try{" + LOGIN_JS_HELPERS
                            + "var t=pageText();if(captcha(t))return JSON.stringify({captcha:1});"
                            + "var ui=(findPhoneInput()||hasCodeInput()"
                            + "||t.indexOf('扫码登录')>=0||t.indexOf('手机号登录')>=0"
                            + "||t.indexOf('验证码登录')>=0||t.indexOf('扫一扫')>=0||t.indexOf('二维码已失效')>=0)?1:0;"
                            + "var net=loginNetDiag();"
                            + "var netOk=0;var recs=window.__rudaLoginNet||[];"
                            + "for(var k=0;k<recs.length;k++){var rr=recs[k];"
                            + "if(rr.indexOf('login')>=0"
                            + "&&rr.indexOf('qrcode')<0"
                            + "&&(rr.indexOf('success=true')>=0"
                            + "||rr.indexOf('code=0')>=0))netOk=1;}"
                            + "var errs=['验证码错误','验证码不正确','验证码已过期','手机号格式','操作频繁',"
                            + "'发送频繁','账号异常','登录失败','网络异常','请先同意','请阅读并同意',"
                            + "'同意协议','验证码不能为空','请输入验证码','请输入手机号',"
                            + "'登录过于频繁','请求过于频繁','系统繁忙','稍后再试'];"
                            + "for(var i=0;i<errs.length;i++){if(t.indexOf(errs[i])>=0)"
                            + "return JSON.stringify({msg:errs[i],loginUi:ui,url:location.pathname,net:net,netOk:netOk,hasCode:hasCodeInput()?1:0});}"
                            + "return JSON.stringify({loginUi:ui,url:location.pathname,net:net,netOk:netOk,hasCode:hasCodeInput()?1:0});}"
                            + "catch(e){return JSON.stringify({loginUi:1});}})();";
                    this.webView.evaluateJavascript(js, new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            /* 后台交付的过期快照不退闸门、不清
                               等待标志、不切网页兜底；回前台后
                               轮询会重新判。 */
                            if (!MainActivity.this.activityResumed
                                    || !MainActivity.this.loginGateActive) {
                                return;
                            }
                            JSONObject o = parseJsJson(value);
                            if (o == null) return;
                            String net = o.optString("net", "");
                            if (!net.isEmpty()
                                    && !net.equals(MainActivity.this
                                            .loginNetDiag)) {
                                MainActivity.this.loginNetDiag = net;
                                AppLog.i("Login", "login net: " + net);
                            }
                            if (o.optInt("loginUi") == 1) {
                                MainActivity.this.loginUiSeen = true;
                                MainActivity.this.loginQrNoUiPolls = 0;
                            }
                            /* 登录成功信号不只认登录框消失：
                               登录接口已回 success/code=0、
                               或 cookie 指纹较提交前换发且已
                               过 6 秒、或已离开 /login 且无
                               验证码框，即使 tab 文案还残留
                               在 DOM 里也触发候选验证（终判
                               仍是 user/me guest=false）。 */
                            long clickedElapsed = MainActivity.this
                                    .loginSubmitClickedAt == 0L ? 0L
                                    : System.currentTimeMillis()
                                            - MainActivity.this
                                                    .loginSubmitClickedAt;
                            String fpNow = MainActivity.this
                                    .loginCookieFingerprint();
                            boolean successSignal = MainActivity.this
                                    .loginSubmitPending
                                    && clickedElapsed > 3000L
                                    && (o.optInt("netOk") == 1
                                    || (clickedElapsed > 6000L
                                            && !fpNow.isEmpty()
                                            && !fpNow.equals(
                                                    MainActivity.this
                                                            .loginSubmitBaselineFp))
                                    || (!o.optString("url", "")
                                                    .contains("/login")
                                            && o.optInt("hasCode") == 0));
                            if (successSignal
                                    && MainActivity.this
                                            .hasLoginCookie()) {
                                AppLog.i("Login",
                                        "probe success signal netOk="
                                        + o.optInt("netOk")
                                        + " loginUi="
                                        + o.optInt("loginUi")
                                        + " url=" + o.optString("url"));
                                MainActivity.this.requestLoginVerify();
                                return;
                            }
                            if (o.optInt("loginUi") != 1
                                    && MainActivity.this.hasLoginCookie()
                                    && MainActivity.this.loginUiSeen
                                    && MainActivity.this
                                            .loginGateExitAllowed(false,
                                                    o.optString("url", ""))) {
                                // 登录框已消失且统一判定放行：只是候选，
                                // 须 user/me guest=false 佐证才退
                                // （等填码/扫码等待未真成功时不退）
                                MainActivity.this.requestLoginVerify();
                                return;
                            }
                            if (o.optInt("captcha") == 1) {
                                // 二次确认：900ms 后仍检出才切网页，防瞬时 DOM 误判。
                                if (!MainActivity.this.captchaConfirmPending) {
                                    MainActivity.this.captchaConfirmPending = true;
                                    MainActivity.this.webView.postDelayed(new Runnable() {
                                        @Override public void run() {
                                            MainActivity.this.probeLoginError();
                                        }
                                    }, 900L);
                                } else {
                                    MainActivity.this.captchaConfirmPending = false;
                                    MainActivity.this.openWebLoginFallback("需要完成安全验证");
                                }
                            } else if (o.has("msg")) {
                                MainActivity.this.captchaConfirmPending = false;
                                if (MainActivity.this.loginSubmitPending) {
                                    MainActivity.this.loginSubmitPending
                                            = false;
                                    MainActivity.this.loginCodeAwaiting
                                            = true;
                                }
                                MainActivity.this.loginState.setSubmitting(false);
                                MainActivity.this.loginState.setSending(false);
                                MainActivity.this.loginState.setStatus("");
                                MainActivity.this.loginState.setError(
                                        o.optString("msg")
                                                + MainActivity.this
                                                        .loginDiagSuffix());
                            }
                        }
                    });
                }

                /* 发码成功确认（代点成功/倒计时信号/超时兜底共用）：
                   清发送中、起原生 60 秒倒计时、状态改已发送；
                   等填码标志保持，闸门不退。延迟探一次滑块/错误。 */
                private void confirmCodeSent() {
                    this.loginCodeAwaiting = true;
                    this.loginState.markCodeSent();
                    if (this.webView != null) {
                        this.webView.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                MainActivity.this.probeLoginError();
                            }
                        }, 1200L);
                    }
                }

                private void handleLoginJsResult(String value, boolean isSendCode) {
                    this.loginState.setSubmitting(false);
                    this.loginState.setSending(false);
                    JSONObject o = parseJsJson(value);
                    if (o == null) {
                        this.loginState.setError("登录页未就绪，稍后再试");
                        return;
                    }
                    if (o.optInt("captcha") == 1) {
                        // 单次检出不直接切网页：走 probe 二次确认
                        // （900ms 后仍检出才切），防瞬时/预载 DOM 误判。
                        this.captchaConfirmPending = false;
                        this.loginState.setStatus("");
                        probeLoginError();
                        return;
                    }
                    if (o.optInt("ok") == 1) {
                        if (isSendCode) {
                            confirmCodeSent();
                        }
                        // 登录点击成功与否由 cookie 轮询 + probeLoginError 判定。
                    } else {
                        if (isSendCode) {
                            this.loginCodeAwaiting = false;
                        } else if (this.loginSubmitPending) {
                            this.loginSubmitPending = false;
                            this.loginCodeAwaiting = true;
                        }
                        this.loginState.setStatus("");
                        this.loginState.setError(o.optString("msg", "操作失败，稍后再试"));
                    }
                }

                private JSONObject parseJsJson(String value) {
                    try {
                        if (value == null || "null".equals(value)) return null;
                        String unquoted = new JSONArray("[" + value + "]").getString(0);
                        return new JSONObject(unquoted);
                    } catch (Exception e) {
                        return null;
                    }
                }

                private void openWebLoginFallback(String reason) {
                    this.webLoginFallback = true;
                    this.loginCodeAwaiting = false;
                    this.loginSubmitPending = false;
                    this.loginQrAwaiting = false;
                    this.loginQrBaselineFp = "";
                    this.loginQrNoUiPolls = 0;
                    this.loginState.setSubmitting(false);
                    this.loginState.setSending(false);
                    AppLog.i("Login", "web fallback: " + reason);
                    Toast.makeText(this, reason + "，已切换网页登录",
                            Toast.LENGTH_SHORT).show();
                    updateNativeVisibility();
                    ensureLoginUi();
                }

                /* 扫码：截获官方登录二维码（img/canvas）展示到原生页；
                   refresh=true 时先代点官方刷新再截。 */
                private void nativeLoginCaptureQr(boolean refresh) {
                    if (!this.loginGateActive || this.webView == null) return;
                    /* 切扫码即放弃等填码，进入扫码等待：记下当前
                       cookie 指纹作基线（只记首次，周期截获不更新，
                       防真登录换发的指纹被基线吸收）。真扫码成功
                       指纹变化后才退闸门，二维码出现/截图不退。 */
                    this.loginCodeAwaiting = false;
                    if (!this.loginQrAwaiting) {
                        this.loginQrAwaiting = true;
                        this.loginQrBaselineFp = loginCookieFingerprint();
                        this.loginQrNoUiPolls = 0;
                    }
                    String js = "(function(){try{" + LOGIN_JS_HELPERS
                            + (refresh
                                ? "var rb=findBtn(['点击刷新','刷新二维码','二维码已失效','重新获取']);"
                                  + "if(rb)rb.click();"
                                : "")
                            + "var imgs=document.querySelectorAll('img');var best=null;"
                            + "for(var i=0;i<imgs.length;i++){var im=imgs[i];"
                            + "if(!vis(im))continue;var r=im.getBoundingClientRect();"
                            + "if(r.width<80||r.width>360)continue;"
                            + "var s=im.currentSrc||im.src||'';"
                            + "if(s.indexOf('data:image')===0||s.indexOf('qr')>=0"
                            + "||(im.className||'').indexOf('qr')>=0){best=s;break;}}"
                            + "if(!best){var cs=document.querySelectorAll('canvas');"
                            + "for(var j=0;j<cs.length;j++){var r2=cs[j].getBoundingClientRect();"
                            + "if(vis(cs[j])&&r2.width>=80&&r2.width<=360){"
                            + "try{best=cs[j].toDataURL('image/png');}catch(e){}break;}}}"
                            + "if(!best&&!switchTab(['扫码登录','二维码登录']))"
                            + "summonLogin();"
                            + "return JSON.stringify({qr:best||''});"
                            + "}catch(e){return JSON.stringify({qr:''});}})();";
                    this.webView.evaluateJavascript(js, new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            JSONObject o = parseJsJson(value);
                            if (o == null) return;
                            String qr = o.optString("qr", "");
                            if (qr.isEmpty()) return;
                            try {
                                if (qr.startsWith("data:image")) {
                                    String b64 = qr.substring(qr.indexOf(',') + 1);
                                    byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                                    Bitmap bmp = android.graphics.BitmapFactory
                                            .decodeByteArray(bytes, 0, bytes.length);
                                    if (bmp != null) {
                                        MainActivity.this.loginState.setQrBitmap(bmp);
                                    }
                                }
                            } catch (Exception e) {
                                AppLog.e("Login", "qr decode fail", e);
                            }
                        }
                    });
                }

                /* /login 若只落到发现页没弹登录框，代点官方「登录」按钮。
                   不在闸门时若官方登录框已弹出（冷启动残留游客 cookie
                   误判已登录、或会话过期），入闸门盖原生登录页，
                   不把官方扫码网页露出来。 */
                private void ensureLoginUi() {
                    ensureLoginUi(false);
                }

                private void ensureLoginUi(boolean force) {
                    if (this.webView == null) return;
                    /* 发码后保活：等填码/发码中官方框已开在
                       第二步，onPageFinished 等被动 ensure
                       不许 summon/导航打断；只有验证失败
                       主动拉回 /login 时 force 重唤。 */
                    if (!force && this.loginGateActive
                            && (this.loginCodeAwaiting
                            || this.loginState.getSending())) {
                        return;
                    }
                    if (!this.loginGateActive) {
                        this.webView.evaluateJavascript(
                                "(function(){try{var t=document.body"
                                + "?document.body.innerText:'';"
                                + "return (t.indexOf('扫码登录')>=0"
                                + "||t.indexOf('手机号登录')>=0"
                                + "||t.indexOf('验证码登录')>=0||t.indexOf('扫一扫')>=0||t.indexOf('二维码已失效')>=0)"
                                + "?'1':'0';}catch(e){return '0';}})();",
                                new ValueCallback<String>() {
                                    @Override
                                    public void onReceiveValue(String value) {
                                        if (value != null
                                                && value.contains("1")
                                                && !MainActivity.this
                                                        .loginGateActive
                                                && !MainActivity.this
                                                        .isFinishing()) {
                                            AppLog.i("Login",
                                                    "login modal seen "
                                                    + "outside gate, enter");
                                            MainActivity.this
                                                    .enterLoginGate();
                                            MainActivity.this.loginUiSeen
                                                    = true;
                                            MainActivity.this
                                                    .updateNativeVisibility();
                                            MainActivity.this
                                                    .startLoginGatePoll();
                                        }
                                    }
                                });
                        return;
                    }
                    ensureLoginUiAttempt(0);
                }

                /* 登录框 SPA 渲染常晚于 onPageFinished，旧版只探一次：
                   那一刻框没出来、入口没找到，就再没人唤起它，用户点
                   获取验证码只能等到「登录框未就绪」。改轮询唤起：
                   框已在则停，不在就点「登录」入口，间隔 700ms 最多
                   10 次；防并发叠加。 */
                private void ensureLoginUiAttempt(final int attempt) {
                    /* 后台停唤起链（不代点官方页），回前台由
                       onResume 重新 ensure。 */
                    if (this.webView == null || !this.loginGateActive
                            || !this.activityResumed || attempt > 10) {
                        this.loginUiEnsuring = false;
                        return;
                    }
                    if (attempt == 0) {
                        if (this.loginUiEnsuring) return;
                        this.loginUiEnsuring = true;
                    }
                    String js = "(function(){try{" + LOGIN_JS_HELPERS
                            + "var t=pageText();"
                            + "if(findPhoneInput()||hasCodeInput()"
                            + "||t.indexOf('扫码登录')>=0"
                            + "||t.indexOf('手机号登录')>=0"
                            + "||t.indexOf('验证码登录')>=0||t.indexOf('扫一扫')>=0||t.indexOf('二维码已失效')>=0)"
                            + "return JSON.stringify({ui:1});"
                            + "var s=summonLogin();"
                            + "return JSON.stringify({ui:0,summoned:s?1:0});"
                            + "}catch(e){return JSON.stringify({ui:0});}})();";
                    this.webView.evaluateJavascript(js,
                            new ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String value) {
                                    JSONObject o = parseJsJson(value);
                                    if (o != null && o.optInt("ui") == 1) {
                                        MainActivity.this.loginUiSeen = true;
                                        MainActivity.this.loginUiEnsuring
                                                = false;
                                        return;
                                    }
                                    if (MainActivity.this.webView == null
                                            || !MainActivity.this
                                                    .loginGateActive
                                            || MainActivity.this
                                                    .isFinishing()) {
                                        MainActivity.this.loginUiEnsuring
                                                = false;
                                        return;
                                    }
                                    MainActivity.this.webView.postDelayed(
                                            new Runnable() {
                                                @Override
                                                public void run() {
                                                    MainActivity.this
                                                            .ensureLoginUiAttempt(
                                                                    attempt + 1);
                                                }
                                            }, 700L);
                                }
                            });
                }

                private void scheduleClipboardLinkCheck() {
                    /* 闸门期不查剪贴板：切回来看验证码时不该在
                       登录页上弹笔记链接卡片。 */
                    if (this.clipboardLinkCheckScheduled || this.webView == null
                            || this.loginGateActive
                            || !hasAcceptedAgreement()
                            || this.agreementDialog != null || isFinishing()) {
                        return;
                    }
                    this.clipboardLinkCheckScheduled = true;
                    this.webView.postDelayed(new Runnable() {
                        @Override // java.lang.Runnable
                        public void run() {
                            clipboardLinkCheckScheduled = false;
                            checkClipboardForRudaLink();
                        }
                    }, 500L);
                }

                private void checkClipboardForRudaLink() {
                    if (this.webView == null || !hasAcceptedAgreement()
                            || this.agreementDialog != null || isFinishing()) {
                        return;
                    }
                    ClipboardManager clipboard = (ClipboardManager)
                            getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard == null || !clipboard.hasPrimaryClip()) {
                        return;
                    }
                    /* 2.0.2：先看 MIME 描述（不读内容、不触发系统「已读取剪贴板」提示），
                       非文本剪贴板直接跳过；内容只读一次，原来读了 3 次。 */
                    ClipDescription description = clipboard.getPrimaryClipDescription();
                    if (description == null) {
                        return;
                    }
                    boolean textClip = false;
                    for (int i = 0; i < description.getMimeTypeCount(); i++) {
                        String mime = description.getMimeType(i);
                        if (mime != null && mime.startsWith("text/")) {
                            textClip = true;
                            break;
                        }
                    }
                    if (!textClip) {
                        return;
                    }
                    ClipData clipData = clipboard.getPrimaryClip();
                    if (clipData == null || clipData.getItemCount() == 0) {
                        return;
                    }
                    StringBuilder text = new StringBuilder();
                    for (int i = 0; i < clipData.getItemCount(); i++) {
                        CharSequence value = clipData.getItemAt(i).coerceToText(this);
                        if (value != null) {
                            text.append(value).append('\n');
                        }
                    }
                    Matcher matcher = RUDA_CLIPBOARD_LINK_PATTERN.matcher(text.toString());
                    if (!matcher.find()) {
                        return;
                    }
                    String link = matcher.group(0);
                    if (link.startsWith("http://")) {
                        link = "https://" + link.substring("http://".length());
                    }
                    Uri uri = Uri.parse(link);
                    String host = uri.getHost();
                    if (host == null || !isInternalHost(host)) {
                        return;
                    }
                    SharedPreferences prefs = getSharedPreferences(PREFS_NAME, 0);
                    if (link.equals(prefs.getString(PREF_LAST_CLIPBOARD_LINK, ""))) {
                        return;
                    }
                    prefs.edit().putString(PREF_LAST_CLIPBOARD_LINK, link).apply();
                    final String target = link;
                    AppLog.i("Clipboard", "detected note link=" + AppLog.safeUrl(target));
                    /* 2.0.18：系统 AlertDialog 换成应用内卡片，带封面首图与笔记标题 */
                    NoteLinkPreview.show(this, this.darkMode, this.brandColor, target,
                            new NoteLinkPreview.OnOpenListener() {
                                @Override // com.ruda.app.NoteLinkPreview.OnOpenListener
                                public void onOpen(String url) {
                                    if (webView == null) {
                                        return;
                                    }
                                    AppLog.i("Clipboard", "open note link="
                                            + AppLog.safeUrl(url));
                                    setSelectedTab(Tab.HOME);
                                    webView.loadUrl(url);
                                }
                            });
                }

                /**
                 * 2.0.1：更新检查推迟到首屏可见后再发请求。
                 * 原来在 onCreate 立刻建连，会和首页 HTML/JS/CSS 抢 DNS、TLS 和带宽。
                 */
                private void scheduleUpdateCheck() {
                    if (this.webView == null) {
                        checkForUpdates();
                        return;
                    }
                    this.webView.postDelayed(new Runnable() {
                        @Override // java.lang.Runnable
                        public void run() {
                            startDeferredUpdateCheck();
                        }
                    }, 3500L);
                }

                private void startDeferredUpdateCheck() {
                    if (this.deferredUpdateCheckStarted || isFinishing()) {
                        return;
                    }
                    this.deferredUpdateCheckStarted = true;
                    checkForUpdates();
                }

/* 278 */       private void checkForUpdates() {
/* 279 */           if (updateCheckStarted) {
/* 280 */               return;
                    }
/* 282 */           updateCheckStarted = true;
/* 283 */           final Context applicationContext = getApplicationContext();
/* 349 */           new Thread(new Runnable() {
                        @Override // java.lang.Runnable
/* 286 */               public void run() {
                            HttpURLConnection connection = null;
                            try {
                                connection = (HttpURLConnection) new URL(MainActivity.UPDATE_URL).openConnection();
                                connection.setConnectTimeout(10000);
                                connection.setReadTimeout(10000);
                                connection.setInstanceFollowRedirects(true);
                                connection.setRequestProperty("User-Agent",
                                        "ruda/" + MainActivity.this.getCurrentVersionName());
                                connection.setRequestProperty("Accept", "application/json");
                                int responseCode = connection.getResponseCode();
                                if (responseCode != 200) {
                                    AppLog.e("Update", "check failed HTTP " + responseCode, null);
                                    return;
                                }
                                StringBuilder builder = new StringBuilder();
                                try (BufferedReader reader = new BufferedReader(
                                        new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                                    String line;
                                    while ((line = reader.readLine()) != null) {
                                        builder.append(line);
                                    }
                                }
                                UpdateConfig config = UpdateConfig.parse(builder.toString());
                                String latestVersion = config.latestVersion;
                                String notice = config.notice;
                                String currentVersionName = MainActivity.this.getCurrentVersionName();
                                AppLog.i("Update", "current=" + currentVersionName + " latest="
                                        + latestVersion + " noticeLength=" + notice.length());
                                if (!latestVersion.isEmpty()
                                        && MainActivity.this.compareVersions(currentVersionName, latestVersion) < 0) {
                                    if (AppSettings.isUpdatePromptDisabled(applicationContext)) {
                                        AppLog.i("Update", "prompt disabled, skip " + latestVersion);
                                        return;
                                    }
                                    /* 2.0.6：只对用户点过「跳过此版本」的那一版静音；
                                       再发新版本（latest 变化）时会重新弹。 */
                                    if (latestVersion.equals(
                                            AppSettings.getSkippedUpdateVersion(applicationContext))) {
                                        AppLog.i("Update", "version skipped by user, skip " + latestVersion);
                                        return;
                                    }
                                    final UpdateConfig promptConfig = config;
                                    new Handler(Looper.getMainLooper()).post(() -> {
                                        if (!MainActivity.this.hasAcceptedAgreement()) {
                                            AppLog.i("Update", "agreement pending, skip prompt " + latestVersion);
                                            return;
                                        }
                                        AppLog.i("Update", "show prompt latest=" + promptConfig.latestVersion
                                                + " url=" + AppLog.safeUrl(promptConfig.downloadUrl));
                                        UpdatePrompt.show(MainActivity.this, currentVersionName,
                                                promptConfig, null);
                                    });
                                }
                            } catch (Exception e) {
                                AppLog.e("Update", "check exception", e);
                            } finally {
                                if (connection != null) {
                                    connection.disconnect();
                                }
                            }
                        }
                    }, "ruda-update-check").start();
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 353 */       public String getCurrentVersionName() {
                    try {
/* 355 */               return getPackageManager().getPackageInfo(getPackageName(), BLOB_PREPARING).versionName;
                    } catch (Exception e) {
/* 358 */               return "0";
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 362 */       public int compareVersions(String str, String str2) {
                    if (str == null) {
/* 363 */               str = "0";
                    }
/* 366 */           if (str2 == null) {
/* 363 */               str2 = "0";
                    }
/* 369 */           String[] strArrSplit = str.split("[^0-9]+");
/* 370 */           String[] strArrSplit2 = str2.split("[^0-9]+");
/* 371 */           int iMax = Math.max(strArrSplit.length, strArrSplit2.length);
                    for (int i = BLOB_PREPARING; i < iMax; i += BLOB_READY) {
/* 373 */               int versionPart = parseVersionPart(strArrSplit, i);
/* 374 */               int versionPart2 = parseVersionPart(strArrSplit2, i);
/* 375 */               if (versionPart != versionPart2) {
/* 376 */                   if (versionPart < versionPart2) {
                                return -1;
                            }
                            return BLOB_READY;
                        }
                    }
/* 372 */           return BLOB_PREPARING;
                }

/* 382 */       private int parseVersionPart(String[] strArr, int i) {
/* 383 */           if (i >= strArr.length || strArr[i].isEmpty()) {
                        return BLOB_PREPARING;
                    }
                    try {
/* 387 */               return Integer.parseInt(strArr[i]);
                    } catch (Exception e) {
                        return BLOB_PREPARING;
                    }
                }

/* 393 */       private boolean hasAcceptedAgreement() {
                    // 免责/EULA 页已去除（启动直进）：新装 pref 恒 false
                    // 会把原生层/悬浮球全拦掉，只剩网页模式。恒放行。
                    if (true) {
                        return true;
                    }
/* 394 */           SharedPreferences sharedPreferences = getSharedPreferences("ruda_prefs", BLOB_PREPARING);
/* 395 */           if (sharedPreferences.getBoolean(PREF_AGREEMENT_ACCEPTED, false)) {
                        return true;
                    }
/* 399 */           if (!getSharedPreferences(LEGACY_PREFS_NAME, BLOB_PREPARING).getBoolean(PREF_AGREEMENT_ACCEPTED, false)) {
                        return false;
                    }
/* 395 */           sharedPreferences.edit().putBoolean(PREF_AGREEMENT_ACCEPTED, true).apply();
                    return true;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 406 */       public void openFirstLaunchSettingsIfNeeded() {
/* 408 */           // 设置功能已移除：首启不再打开设置页，只标记已处理
                    getSharedPreferences("ruda_prefs", BLOB_PREPARING).edit()
                            .putBoolean(PREF_FIRST_SETTINGS_SHOWN, true)
                            .putBoolean(PREF_SETTINGS_HINT_SHOWN, true).apply();
                }

/* 420 */       private void maybeShowSettingsHint() {
/* 422 */           final SharedPreferences sharedPreferences = getSharedPreferences("ruda_prefs", BLOB_PREPARING);
/* 423 */           if (sharedPreferences.getBoolean(PREF_SETTINGS_HINT_SHOWN, false)) {
/* 424 */               return;
                    }
/* 430 */           AlertDialog alertDialogCreate = new AlertDialog.Builder(this).setTitle("使用提示").setMessage("长按底栏的「我」，可进下载管理。").setPositiveButton("知道了", (DialogInterface.OnClickListener) null).create();
/* 431 */           alertDialogCreate.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: com.ruda.app.MainActivity.3
                        @Override // android.content.DialogInterface.OnDismissListener
/* 433 */               public void onDismiss(DialogInterface dialogInterface) {
/* 434 */                   sharedPreferences.edit().putBoolean(MainActivity.PREF_SETTINGS_HINT_SHOWN, true).apply();
                        }
                    });
/* 437 */           alertDialogCreate.show();
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 440 */       public void cancelAgreementCountdown() {
/* 441 */           if (this.agreementCountdown != null) {
/* 442 */               this.agreementCountdown.cancel();
/* 443 */               this.agreementCountdown = null;
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 447 */       public void updateAgreementButtonState() {
/* 448 */           if (this.agreementButton == null) {
/* 449 */               return;
                    }
/* 451 */           boolean z = this.agreementWaitFinished && this.agreementCheckBox != null && this.agreementCheckBox.isChecked();
/* 454 */           this.agreementButton.setEnabled(z);
/* 455 */           this.agreementButton.setAlpha(z ? 1.0f : 0.45f);
/* 456 */           if (this.agreementWaitFinished) {
/* 457 */               this.agreementButton.setText("同意并继续");
                    }
                }

                /* JADX WARN: Type inference failed for: r7v26, types: [com.ruda.app.MainActivity$9] */
/* 461 */       private void showAgreementDialog() {
                    int i;
                    cancelAgreementCountdown();
/* 462 */           this.agreementWaitFinished = false;
/* 462 */           this.agreementButton = null;
/* 465 */           this.agreementCheckBox = null;
/* 462 */           final Dialog dialog = new Dialog(this);
/* 467 */           this.agreementDialog = dialog;
/* 468 */           dialog.requestWindowFeature(BLOB_READY);
/* 469 */           dialog.setCancelable(true);
/* 470 */           dialog.setCanceledOnTouchOutside(false);
/* 462 */           dialog.setOnCancelListener(new DialogInterface.OnCancelListener() { // from class: com.ruda.app.MainActivity.4
                        @Override // android.content.DialogInterface.OnCancelListener
/* 473 */               public void onCancel(DialogInterface dialogInterface) {
/* 88 */                    MainActivity.this.cancelAgreementCountdown();
/* 88 */                    MainActivity.this.agreementDialog = null;
/* 88 */                    MainActivity.this.agreementButton = null;
/* 88 */                    MainActivity.this.agreementCheckBox = null;
/* 478 */                   MainActivity.this.finish();
                        }
                    });
/* 462 */           FrameLayout frameLayout = new FrameLayout(this);
/* 483 */           frameLayout.setBackgroundColor(-1);
/* 462 */           ScrollView scrollView = new ScrollView(this);
/* 485 */           scrollView.setFillViewport(true);
/* 486 */           scrollView.setVerticalScrollBarEnabled(false);
/* 462 */           LinearLayout linearLayout = new LinearLayout(this);
/* 489 */           linearLayout.setOrientation(BLOB_READY);
/* 490 */           linearLayout.setGravity(BLOB_READY);
/* 462 */           linearLayout.setPadding(dp(24), dp(24), dp(24), dp(24));
/* 492 */           scrollView.addView(linearLayout, new FrameLayout.LayoutParams(-1, -2));
/* 495 */           frameLayout.addView(scrollView, new FrameLayout.LayoutParams(-1, -1));
/* 462 */           ImageView imageView = new ImageView(this);
/* 500 */           imageView.setImageResource(R.drawable.ic_launcher);
/* 501 */           linearLayout.addView(imageView, new LinearLayout.LayoutParams(dp(82), dp(82)));
/* 462 */           TextView textView = new TextView(this);
/* 504 */           textView.setText("Ruda");
/* 505 */           textView.setTextColor(this.brandColor);
/* 506 */           textView.setTextSize(30.0f);
/* 507 */           textView.setGravity(17);
/* 508 */           textView.setTypeface(null, BLOB_READY);
/* 509 */           LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
/* 462 */           layoutParams.topMargin = dp(10);
/* 513 */           linearLayout.addView(textView, layoutParams);
/* 462 */           TextView textView2 = new TextView(this);
/* 516 */           textView2.setText("使用说明与免责声明");
/* 517 */           textView2.setTextColor(Color.rgb(70, 70, 70));
/* 518 */           textView2.setTextSize(16.0f);
/* 519 */           textView2.setGravity(17);
/* 520 */           LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
/* 462 */           layoutParams2.topMargin = dp(4);
/* 462 */           layoutParams2.bottomMargin = dp(18);
/* 525 */           linearLayout.addView(textView2, layoutParams2);
/* 462 */           TextView textView3 = new TextView(this);
/* 528 */           textView3.setText(R.string.agreement_text);
/* 529 */           textView3.setTextColor(Color.rgb(55, 55, 55));
/* 530 */           textView3.setTextSize(14.0f);
/* 531 */           textView3.setLineSpacing(dp(4), 1.0f);
/* 462 */           textView3.setPadding(dp(16), dp(16), dp(16), dp(16));
/* 462 */           textView3.setBackground(roundedBackground(Color.rgb(247, 247, 247), dp(16)));
/* 534 */           linearLayout.addView(textView3, new LinearLayout.LayoutParams(-1, -2));
/* 462 */           TextView textView4 = new TextView(this);
/* 539 */           textView4.setText("查看《ruda 用户许可协议（EULA）》");
/* 540 */           textView4.setTextColor(this.brandColor);
/* 541 */           textView4.setTextSize(14.0f);
/* 542 */           textView4.setGravity(17);
/* 543 */           textView4.setTypeface(null, BLOB_READY);
/* 544 */           LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, -2);
/* 462 */           layoutParams3.topMargin = dp(10);
/* 462 */           textView4.setPadding(BLOB_PREPARING, dp(6), BLOB_PREPARING, dp(6));
/* 462 */           textView4.setOnClickListener(new View.OnClickListener() { // from class: com.ruda.app.MainActivity.5
                        @Override // android.view.View.OnClickListener
/* 551 */               public void onClick(View view) {
/* 552 */                   EulaDialog.show(MainActivity.this, -1, MainActivity.this.brandColor, Color.rgb(55, 55, 55));
                        }
                    });
/* 559 */           linearLayout.addView(textView4, layoutParams3);
/* 462 */           TextView textView5 = new TextView(this);
/* 562 */           textView5.setText("使用提示：长按底栏的「我」打开菜单");
/* 563 */           textView5.setTextColor(this.brandColor);
/* 564 */           textView5.setTextSize(14.0f);
/* 565 */           textView5.setTypeface(null, BLOB_READY);
/* 462 */           textView5.setPadding(BLOB_PREPARING, dp(14), BLOB_PREPARING, BLOB_PREPARING);
/* 567 */           linearLayout.addView(textView5, new LinearLayout.LayoutParams(-1, -2));
/* 462 */           final CheckBox checkBox = new CheckBox(this);
/* 572 */           this.agreementCheckBox = checkBox;
/* 573 */           checkBox.setText("我已阅读并同意上述说明及《用户许可协议》");
/* 574 */           checkBox.setTextColor(Color.rgb(45, 45, 45));
/* 575 */           checkBox.setTextSize(14.0f);
/* 576 */           checkBox.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked}, new int[BLOB_PREPARING]}, new int[]{this.brandColor, Color.rgb(150, 150, 150)}));
/* 462 */           checkBox.setPadding(BLOB_PREPARING, dp(14), BLOB_PREPARING, dp(8));
/* 583 */           linearLayout.addView(checkBox, new LinearLayout.LayoutParams(-1, -2));
/* 462 */           Button button = new Button(this);
/* 588 */           this.agreementButton = button;
/* 589 */           button.setText("请阅读 5 秒");
/* 590 */           button.setTextColor(-1);
/* 591 */           button.setTextSize(16.0f);
/* 592 */           button.setAllCaps(false);
/* 593 */           button.setEnabled(false);
/* 594 */           button.setAlpha(0.45f);
/* 462 */           button.setBackground(roundedBackground(this.brandColor, dp(24)));
/* 596 */           button.setStateListAnimator(null);
/* 597 */           linearLayout.addView(button, new LinearLayout.LayoutParams(-1, dp(50)));
/* 462 */           Button button2 = new Button(this);
/* 601 */           button2.setText("不同意，退出");
/* 602 */           button2.setTextColor(Color.rgb(120, 120, 120));
/* 603 */           button2.setTextSize(14.0f);
/* 604 */           button2.setAllCaps(false);
/* 605 */           button2.setBackgroundColor(BLOB_PREPARING);
/* 606 */           button2.setStateListAnimator(null);
/* 607 */           LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, dp(46));
/* 462 */           layoutParams4.topMargin = dp(4);
/* 610 */           linearLayout.addView(button2, layoutParams4);
/* 462 */           TextView textView6 = new TextView(this);
/* 613 */           textView6.setText("首次启动需同意，本提示仅显示一次。");
/* 614 */           textView6.setTextColor(Color.rgb(145, 145, 145));
/* 615 */           textView6.setTextSize(12.0f);
/* 616 */           textView6.setGravity(17);
/* 617 */           LinearLayout.LayoutParams layoutParams5 = new LinearLayout.LayoutParams(-1, -2);
/* 462 */           layoutParams5.topMargin = dp(12);
/* 621 */           linearLayout.addView(textView6, layoutParams5);
/* 462 */           checkBox.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.ruda.app.MainActivity.6
                        @Override // android.widget.CompoundButton.OnCheckedChangeListener
/* 625 */               public void onCheckedChanged(CompoundButton compoundButton, boolean z) {
/* 88 */                    MainActivity.this.updateAgreementButtonState();
                        }
                    });
/* 462 */           button.setOnClickListener(new View.OnClickListener() { // from class: com.ruda.app.MainActivity.7
                        @Override // android.view.View.OnClickListener
/* 632 */               public void onClick(View view) {
/* 633 */                   if (!checkBox.isChecked()) {
/* 634 */                       return;
                            }
/* 640 */                   MainActivity.this.getSharedPreferences("ruda_prefs", MainActivity.BLOB_PREPARING).edit().putBoolean(MainActivity.PREF_AGREEMENT_ACCEPTED, true).putBoolean(MainActivity.PREF_SETTINGS_HINT_SHOWN, true).apply();
/* 88 */                    MainActivity.this.cancelAgreementCountdown();
/* 88 */                    MainActivity.this.agreementDialog = null;
/* 88 */                    MainActivity.this.agreementButton = null;
/* 88 */                    MainActivity.this.agreementCheckBox = null;
/* 645 */                   dialog.dismiss();
/* 88 */                    MainActivity.this.initialLoad = true;
/* 88 */                    MainActivity.this.loadingOverlay.setVisibility(MainActivity.BLOB_PREPARING);
/* 88 */                    MainActivity.this.startWebExperience(null);
/* 88 */                    MainActivity.this.updateSettingsBallVisibility();
/* 88 */                    MainActivity.this.openFirstLaunchSettingsIfNeeded();
                        }
                    });
/* 462 */           button2.setOnClickListener(new View.OnClickListener() { // from class: com.ruda.app.MainActivity.8
                        @Override // android.view.View.OnClickListener
/* 656 */               public void onClick(View view) {
/* 88 */                    MainActivity.this.cancelAgreementCountdown();
/* 88 */                    MainActivity.this.agreementDialog = null;
/* 88 */                    MainActivity.this.agreementButton = null;
/* 88 */                    MainActivity.this.agreementCheckBox = null;
/* 661 */                   dialog.dismiss();
/* 662 */                   MainActivity.this.finish();
                        }
                    });
/* 666 */           dialog.setContentView(frameLayout);
/* 667 */           dialog.show();
/* 668 */           Window window = dialog.getWindow();
/* 669 */           if (window != null) {
/* 670 */               window.setBackgroundDrawable(new ColorDrawable(-1));
/* 671 */               window.setDimAmount(0.0f);
/* 672 */               window.setLayout(-1, -1);
/* 677 */               if (Build.VERSION.SDK_INT < 26) {
/* 677 */                   i = 8192;
                        } else {
/* 678 */                   i = 8208;
                        }
/* 680 */               window.getDecorView().setSystemUiVisibility(i);
/* 682 */               window.setStatusBarColor(-1);
/* 683 */               window.setNavigationBarColor(-1);
                    }
/* 462 */           this.agreementCountdown = new CountDownTimer(5000L, 1000L) { // from class: com.ruda.app.MainActivity.9
                        @Override // android.os.CountDownTimer
/* 687 */               public void onTick(long j) {
/* 88 */                    if (MainActivity.this.agreementButton != null) {
/* 88 */                        MainActivity.this.agreementButton.setText("请阅读 " + ((int) Math.ceil(j / 1000.0d)) + " 秒");
                            }
                        }

                        @Override // android.os.CountDownTimer
/* 695 */               public void onFinish() {
/* 88 */                    MainActivity.this.agreementWaitFinished = true;
/* 88 */                    MainActivity.this.agreementCountdown = null;
/* 88 */                    MainActivity.this.updateAgreementButtonState();
                        }
                    }.start();
                }

                private void configureWindow() {
                    Window window = getWindow();
                    // 沉浸式：内容延伸到状态栏/导航栏下，系统栏全透明，
                    // 深色原生层与状态栏融为一体（此前浅色主题白状态栏）。
                    window.setDecorFitsSystemWindows(false);
                    window.setStatusBarColor(Color.TRANSPARENT);
                    window.setNavigationBarColor(Color.TRANSPARENT);
                    window.setStatusBarContrastEnforced(false);
                    window.setNavigationBarContrastEnforced(false);
                    applySystemBars();
                    window.setSoftInputMode(16);
                }

                private boolean nativeLayerShown() {
                    return this.nativeView != null
                            && this.nativeView.getVisibility() == View.VISIBLE;
                }

                /* 系统栏图标明暗：原生层强制深色或网页深色时白字图标，
                   网页浅色时深字图标；栏本身恒透明沉浸。 */
                private void applySystemBars() {
                    if (this.mediaViewerActive || this.fullPageImmersiveActive) {
                        getWindow().getDecorView().setSystemUiVisibility(5894);
                        getWindow().setStatusBarColor(Color.TRANSPARENT);
                        getWindow().setNavigationBarColor(Color.TRANSPARENT);
                        return;
                    }
                    boolean loginShown = this.loginView != null
                            && this.loginView.getVisibility() == View.VISIBLE;
                    boolean lightIcons = loginShown ? !this.darkMode
                            : !(nativeLayerShown() || this.darkMode);
                    int flags = lightIcons ? (8192 | 16) : 0;
                    getWindow().getDecorView().setSystemUiVisibility(flags);
                    getWindow().setStatusBarColor(Color.TRANSPARENT);
                    getWindow().setNavigationBarColor(Color.TRANSPARENT);
                }

                /* inset 落位：根布局底部垫导航栏高（壳底栏/原生底栏不压
                   手势条）；网页模式内容顶部垫状态栏高防网页顶栏被遮，
                   原生模式不垫，深色内容直达状态栏下、顶栏自带安全距。 */
                private void applySystemBarInsets() {
                    if (this.root != null) {
                        this.root.setPadding(0, 0, 0, this.navBarInsetPx);
                        this.root.setBackgroundColor(nativeLayerShown()
                                ? (this.darkMode ? Color.rgb(10, 10, 10)
                                        : Color.rgb(242, 242, 244))
                                : (this.darkMode ? Color.rgb(21, 23, 27) : Color.WHITE));
                    }
                    if (this.contentHost != null) {
                        this.contentHost.setPadding(0,
                                nativeLayerShown() ? 0 : this.statusBarInsetPx, 0, 0);
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 736 */       public void applyTheme(boolean z) {
                    int i;
/* 740 */           this.darkMode = z;
/* 741 */           applySettingsBallTheme();
                    /* 2.0.17：下载球与通知球同步深浅色配色，别只换设置球 */
                    applyBallTheme(this.videoDownloadButton);
                    applyBallTheme(this.notificationBallButton);
/* 742 */           int i2 = z ? Color.rgb(29, 32, 38) : -1;
                    int canvasColor = z ? Color.rgb(21, 23, 27) : Color.WHITE;
/* 743 */           int i3 = z ? DARK_DIVIDER_COLOR : LIGHT_DIVIDER_COLOR;
/* 744 */           int i4 = z ? 242 : 35;
                    int iRgb = Color.rgb(i4, i4, i4);
/* 745 */           int i5 = z ? 168 : 130;
                    int iRgb2 = Color.rgb(i5, i5, i5);
                    syncShellState();
                    if (this.contentHost != null) {
                        FrameLayout frameLayout = this.contentHost;
                        if (this.mediaViewerActive || this.fullPageImmersiveActive) {
                            i = -16777216;
                        } else if (nativeLayerShown()) {
                            // 原生层延伸到状态栏下，底色同页面色防露边。
                            i = z ? Color.rgb(10, 10, 10) : Color.rgb(242, 242, 244);
                        } else {
                            i = canvasColor;
                        }
                        frameLayout.setBackgroundColor(i);
                    }
                    if (this.root != null) {
                        this.root.setBackgroundColor(nativeLayerShown()
                                ? (z ? Color.rgb(10, 10, 10)
                                        : Color.rgb(242, 242, 244))
                                : canvasColor);
                    }
                    if (this.webView != null) {
                        this.webView.setBackgroundColor(canvasColor);
                    }
/* 759 */           if (this.noteCurtain != null) {
/* 760 */               this.noteCurtain.setBackground(createNoteCurtainBackground());
                    }
/* 762 */           if (this.noteFadeOverlay != null) {
/* 763 */               this.noteFadeOverlay.setBackgroundColor(i2);
                    }
/* 765 */           if (this.loadingOverlay != null) {
/* 766 */               this.loadingOverlay.setBackgroundColor(i2);
                    }
/* 768 */           if (this.errorOverlay != null) {
/* 769 */               this.errorOverlay.setBackgroundColor(i2);
                    }
/* 771 */           if (this.errorTitleView != null) {
/* 772 */               this.errorTitleView.setTextColor(iRgb);
                    }
/* 774 */           if (this.errorHintView != null) {
/* 775 */               this.errorHintView.setTextColor(iRgb2);
                    }
/* 777 */           setSelectedTab(this.selectedTab);
/* 778 */           if (this.customView == null) {
/* 779 */               applySystemBars();
                    }
                }

/* 783 */       private void buildUi() {
/* 784 */           this.root = new LinearLayout(this);
/* 785 */           this.root.setOrientation(BLOB_READY);
/* 786 */           this.root.setBackgroundColor(Color.WHITE);
/* 787 */           setContentView(this.root);
/* 789 */           this.contentHost = new FrameLayout(this);
/* 790 */           this.contentHost.setBackgroundColor(Color.WHITE);
/* 793 */           this.root.addView(this.contentHost, new LinearLayout.LayoutParams(-1, BLOB_PREPARING, 1.0f));
            this.bottomBar = createBottomBar();
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, -2);
            barParams.leftMargin = dp(14);
            barParams.rightMargin = dp(14);
            barParams.topMargin = dp(6);
            barParams.bottomMargin = dp(14);
            this.root.addView(this.bottomBar, barParams);
            // 沉浸式 inset：记录系统栏高度并落位，不消费（Compose 顶栏
            // statusBarsPadding 与评论条 imePadding 还要读）。
            this.root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars());
                this.statusBarInsetPx = bars.top;
                this.navBarInsetPx = bars.bottom;
                applySystemBarInsets();
                return insets;
            });
            applySystemBarInsets();
            LiquidGlass.windowBlur(this, dp(24));
                }

                /* Compose 悬浮玻璃胶囊底栏（ui/MainShell.kt，真折射）；点击/长按回调回本类原逻辑 */
                private ComposeView createBottomBar() {
                    syncShellState();
                    ComposeView bar = com.ruda.app.ui.MainShellKt.createBottomBarComposeView(
                            this, this.shellState,
                            new kotlin.jvm.functions.Function1<String, kotlin.Unit>() {
                                @Override
                                public kotlin.Unit invoke(String key) {
                                    Haptics.play(MainActivity.this, Haptics.TAP);
                                    handleTabClick(Tab.valueOf(key));
                                    return kotlin.Unit.INSTANCE;
                                }
                            },
                            new kotlin.jvm.functions.Function0<kotlin.Unit>() {
                                @Override
                                public kotlin.Unit invoke() {
                                    openSettings();
                                    return kotlin.Unit.INSTANCE;
                                }
                            });
                    this.appliedBottomBarConfig = null;
                    rebuildTabButtons();
                    return bar;
                }

                /* 1.6.11: 按设置里的底栏配置重建标签（首页、主页固定，中间三个可删可排序） */
                private void rebuildTabButtons() {
                    // 底栏只留三位：首页 / 消息 / 我（市集、发布已去除）。
                    java.util.List<com.ruda.app.ui.MainShellTab> tabs = new ArrayList<>();
                    tabs.add(new com.ruda.app.ui.MainShellTab(
                            Tab.HOME.name(), R.drawable.ic_glass_home, "首页", R.drawable.ic_glass_home_sel));
                    tabs.add(new com.ruda.app.ui.MainShellTab(
                            Tab.MESSAGES.name(), R.drawable.ic_glass_message, "消息", R.drawable.ic_glass_message_sel));
                    tabs.add(new com.ruda.app.ui.MainShellTab(
                            Tab.ME.name(), R.drawable.ic_glass_me, "我", R.drawable.ic_glass_me_sel));
                    this.shellState.setTabs(tabs);
                    setSelectedTab(this.selectedTab);
                    this.appliedBottomBarConfig = AppSettings.getBottomBarConfig(this);
                }

                /* 从设置页返回时按需重建，避免每次都抖动 */
                private void applyBottomBarConfig() {
                    String config = AppSettings.getBottomBarConfig(this);
                    if (config.equals(this.appliedBottomBarConfig)) {
                        return;
                    }
                    this.appliedBottomBarConfig = config;
                    rebuildTabButtons();
                    AppLog.i("Nav", "bottom bar rebuilt config=" + config);
                }

                /* 同城流定位权限：原生层切到同城时调用。已授权返回 true；
                   未授权弹系统申请并返回 false，本次先走官方 IP 定位兜底，
                   授权后用户点刷新即可拿到真实坐标。 */
                public boolean hasLocationPermission() {
                    return checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") == 0
                            || checkSelfPermission("android.permission.ACCESS_COARSE_LOCATION") == 0;
                }

                public boolean ensureLocationPermission() {
                    if (hasLocationPermission()) {
                        return true;
                    }
                    requestPermissions(new String[]{
                            "android.permission.ACCESS_FINE_LOCATION",
                            "android.permission.ACCESS_COARSE_LOCATION"}, REQ_LOCATION);
                    return false;
                }

                /* JADX INFO: Access modifiers changed from: private */
                public void handleTabClickByKey(String key) {
                    Haptics.play(this, Haptics.TAP);
                    handleTabClick(Tab.valueOf(key));
                }

                /* 原生模式下底栏只切原生路由，不加载网页；返回是否已原生处理。
                   发布不走这里：handleTabClick 里直接跳网页创作中心。 */
                private boolean nativeRoute(Tab tab, String route) {
                    if (!AppSettings.isNativeModeEnabled(this)
                            || this.nativeFallbackSession) {
                        return false;
                    }
                    this.nativeState.setRoute(route);
                    setSelectedTab(tab);
                    updateNativeVisibility();
                    return true;
                }

/* 873 */       public void handleTabClick(Tab tab) {
/* 874 */           if (this.webView == null) {
                    }
                    switch (tab.ordinal()) {
                        case BLOB_PREPARING /* 0 */:
                            if (!nativeRoute(Tab.HOME, "HOME")) {
/* 879 */                       navigateTabUrl(Tab.HOME, "https://www.xiaohongshu.com/explore");
                            }
                            break;
                        case BLOB_READY /* 1 */:
                            if (!nativeRoute(Tab.LIVE, "MARKET")) {
/* 882 */                       navigateTabUrl(Tab.LIVE, LIVE_URL);
                            }
                            break;
                        case BLOB_FAILED /* 2 */:
                            // 发布定版跳官方网页创作中心（主 WebView，
                            // 文件选择/上传链路现成），不再走原生发布页
                            // （点发布闪退即原生发布路径，绕开）。
                            // selectedTab=PUBLISH 时原生层自动隐藏、
                            // 壳底栏隐藏（返回回我页），切回首页/消息/我恢复原生。
                            AppLog.i("NativeFeed",
                                    "发布跳转 网页创作中心 url=" + PUBLISH_URL);
                            if (this.nativeState != null) {
                                this.nativeState.setRoute("HOME");
                            }
                            loadTabUrl(Tab.PUBLISH, PUBLISH_URL);
                            break;
                        case 3:
                            if (!nativeRoute(Tab.MESSAGES, "MESSAGES")) {
/* 888 */                       navigateTabUrl(Tab.MESSAGES, MESSAGES_URL);
                            }
                            break;
                        case 4:
                            if (!nativeRoute(Tab.ME, "ME")) {
/* 891 */                       openProfileTab();
                            }
                            break;
                    }
                }

                /* 2.1.1：设置页里点「笔记工具」时，需要一个活着的 MainActivity + WebView 去读当前笔记。
                   这里留一个弱引用，避免设置页自己 new 一个空壳。 */
                private static java.lang.ref.WeakReference<MainActivity> liveInstance;

                public static MainActivity peek() {
                    return liveInstance == null ? null : liveInstance.get();
                }

                /* 2.1.8：当前生效的深浅色，供设置页 / 下载页 / 更新弹窗跟随网页主题。
                   主界面还活着就直接用它的 darkMode（网页 onThemeChanged 驱动），
                   拿不到时才退回系统深浅色——和 2.0.1 之前一样是网页说了算。 */
                public static boolean currentDarkMode(Context context) {
                    MainActivity host = peek();
                    if (host != null && !host.isFinishing()) {
                        return host.darkMode;
                    }
                    return AppSettings.isNightMode(context);
                }

                /** 当前是不是停在某篇笔记上——工具面板要靠它读正文。 */
                public static boolean canOpenToolkit() {
                    MainActivity host = peek();
                    return host != null && !host.isFinishing() && host.webView != null;
                }

                /** 设置页入口：真正把笔记工具弹出来，返回是否成功。 */
                public static boolean openToolkitFromSettings() {
                    final MainActivity host = peek();
                    if (host == null || host.isFinishing() || host.webView == null) {
                        return false;
                    }
                    host.runOnUiThread(new Runnable() {
                        @Override // java.lang.Runnable
                        public void run() {
                            NoteToolkit.show(host, host.webView, host.darkMode, host.brandColor);
                        }
                    });
                    return true;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 898 */       public void openSettings() {
                    // 设置页已移除：只保留极简菜单（下载管理 + 诊断开关），原生模式恒开无开关。
                    final boolean diagOn = AppSettings.isNativeDebugEnabled(this);
                    final int themeMode = AppSettings.getThemeMode(this);
                    String[] items = new String[]{
                            "下载管理",
                            "日夜模式：" + AppSettings.themeModeName(themeMode)
                                    + "（点按切换）",
                            "诊断行：" + (diagOn ? "开（点按关闭）" : "关（点按开启）")
                    };
                    new AlertDialog.Builder(this)
                            .setTitle("菜单")
                            .setItems(items, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    if (which == 0) {
                                        Intent intent = new Intent(MainActivity.this,
                                                (Class<?>) DownloadManagerActivity.class);
                                        intent.putExtra("extra_dark_mode", MainActivity.this.darkMode);
                                        MainActivity.this.startActivity(intent);
                                    } else if (which == 1) {
                                        int next = (themeMode + 1) % 3;
                                        AppSettings.setThemeMode(
                                                MainActivity.this, next);
                                        MainActivity.this.applyTheme(
                                                AppSettings.isNightMode(MainActivity.this));
                                        Toast.makeText(MainActivity.this,
                                                "日夜模式：" + AppSettings.themeModeName(next),
                                                Toast.LENGTH_SHORT).show();
                                    } else if (which == 2) {
                                        boolean next = !diagOn;
                                        AppSettings.setNativeDebugEnabled(
                                                MainActivity.this, next);
                                        // 同步原生层状态，诊断行立即显隐。
                                        MainActivity.this.nativeState.setDiagEnabled(next);
                                        Toast.makeText(MainActivity.this,
                                                next ? "诊断行已开" : "诊断行已关",
                                                Toast.LENGTH_SHORT).show();
                                    }
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                }

                /* 2.1.7：长按设置球选了「多账号」时，进设置页直接把账号面板弹出来 */
                public static void openSettingsWithAccounts() {
                    MainActivity host = peek();
                    if (host == null || host.isFinishing()) {
                        return;
                    }
                    // 设置页/多账号面板已移除：改走极简菜单
                    host.openSettings();
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 904 */       public void openNotifications() {
                    if (nativeRoute(Tab.MESSAGES, "MESSAGES")) {
                        return;
                    }
/* 905 */           if (this.webView == null) {
/* 906 */               return;
                    }
/* 908 */           setSelectedTab(Tab.MESSAGES);
/* 909 */           if (samePage(this.webView.getUrl(), NOTIFICATION_URL)) {
/* 910 */               scrollToTop();
                    } else {
/* 912 */               navigateInApp(NOTIFICATION_URL);
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 916 */       public void showVideoDownloadButton() {
/* 917 */           if (this.videoDownloadButton != null) {
/* 918 */               this.videoDownloadButton.setVisibility(this.floatingBallEnabled ? BLOB_PREPARING : 8);
                    }
                }

/* 923 */       private void hideVideoDownloadButton() {
/* 924 */           if (this.videoDownloadButton != null) {
/* 925 */               this.videoDownloadButton.setVisibility(8);
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 929 */       public void updateSettingsBallVisibility() {
/* 930 */           if (this.settingsBallButton == null) {
/* 931 */               return;
                    }
/* 933 */           boolean z = this.settingsBallEnabled;
                    int i = BLOB_PREPARING;
                    boolean z2 = z && hasAcceptedAgreement() && !this.loginGateActive;
/* 934 */           View imageView = this.settingsBallButton;
                    if (!z2) {
                        i = 8;
                    }
                    imageView.setVisibility(i);
                }

/* 937 */       private void updateNotificationBallVisibility() {
/* 938 */           if (this.notificationBallButton == null) {
/* 939 */               return;
                    }
                    /* 2.1.9：消息页里跳到 /notification 或从笔记详情退回 /chat 都是页内路由，
                       底栏 tab 不会变。旧代码只在 setSelectedTab / onResume 刷通知球，
                       于是页内跳一次再返回，球就停在「隐藏」不恢复。
                       现在统一按 WebView 实时地址判断是否还在消息页，并在每次路由变化时调用。 */
                    String url = this.currentMainUrl;
                    String liveUrl = this.webView == null ? null : this.webView.getUrl();
                    int i = BLOB_PREPARING;
/* 942 */           boolean z = (isMessagePageUrl(url) || isMessagePageUrl(liveUrl))
                            && hasAcceptedAgreement() && !this.loginGateActive
                            && !this.mediaViewerActive
                            && !this.fullPageImmersiveActive
                            /* 2.0.17：通知球只看自己的开关，不跟随其它悬浮球 */
                            && this.notificationBallEnabled;
/* 946 */           View imageView = this.notificationBallButton;
                    if (!z) {
                        i = 8;
                    }
                    imageView.setVisibility(i);
                    AppLog.i("Ball", "notification -> " + z + " url=" + AppLog.safeUrl(url));
                }

                private void updateBottomBarAutoHide(boolean shouldHide) {
                    if (this.loginGateActive) {
                        // 登录闸门期底栏恒隐藏，页面回调不得把它拉回来。
                        if (this.bottomBar != null) {
                            this.bottomBar.setVisibility(View.GONE);
                        }
                        return;
                    }
                    if (this.bottomBar == null) {
                        return;
                    }
                    if (this.selectedTab == Tab.PUBLISH) {
                        // 发布网页页隐藏底栏，滚动回调不得拉回
                        hideBottomBarImmediately();
                        return;
                    }
                    if (this.fullPageImmersiveActive || this.mediaViewerActive
                            || this.customView != null || this.agreementDialog != null
                            || this.mainFrameError) {
                        this.bottomBarAutoHidden = false;
                        return;
                    }
                    if (isNoteDetailUrl(this.currentMainUrl)) {
                        hideBottomBarImmediately();
                        return;
                    }
                    boolean contentTab = this.selectedTab == Tab.HOME
                            || this.selectedTab == Tab.LIVE
                            || this.selectedTab == Tab.MESSAGES
                            || this.selectedTab == Tab.ME
                            || isNoteDetailUrl(this.currentMainUrl);
                    if (!this.hideBottomBarOnScroll || !contentTab) {
                        showBottomBarAutomatically();
                        return;
                    }
                    if (shouldHide) {
                        hideBottomBarAutomatically();
                    } else {
                        showBottomBarAutomatically();
                    }
                }

                private void hideBottomBarAutomatically() {
                    if (this.bottomBarAutoHidden
                            || this.bottomBar.getVisibility() != View.VISIBLE) {
                        return;
                    }
                    this.bottomBarAutoHidden = true;
                    float distance = this.bottomBar.getHeight() > 0
                            ? this.bottomBar.getHeight() : dp(59);
                    this.bottomBar.animate().cancel();
                    this.bottomBar.animate()
                            .translationY(distance)
                            .alpha(0.0f)
                            .setDuration(180L)
                            .withEndAction(new Runnable() {
                                @Override // java.lang.Runnable
                                public void run() {
                                    if (bottomBarAutoHidden && bottomBar != null) {
                                        bottomBar.setVisibility(View.GONE);
                                        bottomBar.setTranslationY(0.0f);
                                        bottomBar.setAlpha(1.0f);
                                    }
                                }
                            })
                            .start();
                }

                private void hideBottomBarImmediately() {
                    if (this.bottomBar == null) {
                        return;
                    }
                    this.bottomBarAutoHidden = true;
                    this.bottomBar.animate().cancel();
                    this.bottomBar.setTranslationY(0.0f);
                    this.bottomBar.setAlpha(1.0f);
                    this.bottomBar.setVisibility(View.GONE);
                }

                private void showBottomBarAutomatically() {
                    if (this.loginGateActive || this.selectedTab == Tab.PUBLISH) {
                        return;
                    }
                    if (this.webView != null) {
                        this.webView.evaluateJavascript(
                                "(function(){try{document.documentElement.classList.remove("
                                        + "'ruda-scroll-header-hidden');}catch(e){}})();",
                                null);
                    }
                    if (!this.bottomBarAutoHidden || this.bottomBar == null) {
                        return;
                    }
                    this.bottomBarAutoHidden = false;
                    this.bottomBar.animate().cancel();
                    int height = this.bottomBar.getHeight() > 0
                            ? this.bottomBar.getHeight() : dp(59);
                    this.bottomBar.setVisibility(View.VISIBLE);
                    this.bottomBar.setTranslationY(height);
                    this.bottomBar.setAlpha(0.0f);
                    this.bottomBar.animate()
                            .translationY(0.0f)
                            .alpha(1.0f)
                            .setDuration(180L)
                            .start();
                }

/* 949 */       private boolean isMessagePageUrl(String str) {
                    String path;
/* 954 */           if (str == null || (path = Uri.parse(str).getPath()) == null) {
/* 950 */               return false;
                    }
                    return path.startsWith("/chat") || path.startsWith("/notification");
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 958 */       public void updateFloatingBallForUrl(String str) {
/* 959 */           this.notePageActive = isNotePageUrl(str);
/* 960 */           if (this.notePageActive) {
/* 961 */               showVideoDownloadButton();
                    } else {
/* 963 */               hideVideoDownloadButton();
                    }
/* 965 */           applyImmersiveMode(str);
                    /* 2.1.9：每次路由 / 页面变化都重算通知球。
                       登录页 -> /chat 的首屏、/chat -> /notification、笔记详情返回消息页
                       都走这里，不再依赖底栏 tab 变化才刷新。 */
                    updateNotificationBallVisibility();
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 968 */       public void applyImmersiveMode(String str) {
/* 969 */           if (this.webView == null) {
/* 970 */               return;
                    }
/* 972 */           boolean z = this.immersiveBrowsingEnabled && isNoteDetailUrl(str);
/* 973 */           this.webView.evaluateJavascript("window.__rudaImmersiveEnabled=false;", null);
/* 976 */           this.immersiveMediaPolling = false;
/* 977 */           this.immersiveMediaPollAttempts = BLOB_PREPARING;
/* 978 */           setFullPageImmersive(z);
                }

/* 981 */       private void setFullPageImmersive(boolean z) {
                    int i;
/* 982 */           if (this.fullPageImmersiveActive == z) {
/* 983 */               if (z) {
/* 984 */                   applyImmersivePageStyles(true);
/* 986 */                   return;
                        }
/* 986 */               return;
                    }
/* 988 */           this.fullPageImmersiveActive = z;
/* 989 */           if (this.contentHost != null) {
/* 990 */               FrameLayout frameLayout = this.contentHost;
/* 991 */               if (z) {
/* 992 */                   i = -16777216;
                        } else {
/* 993 */                   i = this.darkMode ? DARK_BAR_COLOR : -1;
                        }
/* 990 */               frameLayout.setBackgroundColor(i);
                    }
/* 995 */           if (this.bottomBar != null) {
/* 996 */               this.bottomBar.setVisibility(z || this.loginGateActive
                            || this.selectedTab == Tab.PUBLISH ? 8 : BLOB_PREPARING);
                    }
/* 998 */           if (z) {
/* 999 */               if (this.videoDownloadButton != null) {
/* 1000 */                  this.videoDownloadButton.setVisibility(8);
                        }
/* 1002 */              if (this.settingsBallButton != null) {
/* 1003 */                  this.settingsBallButton.setVisibility(8);
                        }
/* 1005 */              if (this.notificationBallButton != null) {
/* 1006 */                  this.notificationBallButton.setVisibility(8);
                        }
                    } else if (!this.mediaViewerActive) {
/* 1009 */              if (this.notePageActive) {
/* 1010 */                  showVideoDownloadButton();
                        } else {
/* 1012 */                  hideVideoDownloadButton();
                        }
/* 1014 */              updateSettingsBallVisibility();
/* 1015 */              updateNotificationBallVisibility();
                    }
/* 1017 */          applySystemBars();
/* 1018 */          applyImmersivePageStyles(z);
                }

/* 1021 */      private void applyImmersivePageStyles(boolean z) {
/* 1022 */          if (this.webView == null) {
/* 1023 */              return;
                    }
                    if (!z) {
/* 1025 */              this.webView.evaluateJavascript("(function(){var s=document.getElementById('ruda-immersive-style');if(s){s.remove();}document.documentElement.style.overflow='';document.body.style.overflow='';})();", null);
                    } else {
/* 1025 */              this.webView.evaluateJavascript("(function(){try{var id='ruda-immersive-style';var s=document.getElementById(id);if(!s){s=document.createElement('style');s.id=id;(document.head||document.documentElement).appendChild(s);}s.textContent='html,body{background:#000!important;overflow:hidden!important;}.media-container,.note-slider{position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;padding:0!important;background:#000!important;z-index:2147483000!important;}.note-slider-img,.media-container img{width:auto!important;height:auto!important;max-width:100vw!important;max-height:100vh!important;object-fit:contain!important;display:block!important;margin:auto!important;}video{max-width:100vw!important;max-height:100vh!important;object-fit:contain!important;background:#000!important;}';}catch(e){}})();", null);
                    }
                }

/* 1053 */      private void scheduleImmersiveMediaOpen() {
/* 1054 */          if (this.immersiveMediaPolling || this.webView == null || !this.immersiveBrowsingEnabled || this.mediaViewerActive) {
/* 1058 */              return;
                    }
/* 1060 */          this.immersiveMediaPolling = true;
/* 1061 */          this.immersiveMediaPollAttempts = BLOB_PREPARING;
/* 1062 */          pollImmersiveMediaOpen();
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1065 */      public void pollImmersiveMediaOpen() {
/* 1066 */          if (!this.immersiveMediaPolling || this.webView == null || !this.immersiveBrowsingEnabled || !isNoteDetailUrl(this.webView.getUrl())) {
/* 1070 */              this.immersiveMediaPolling = false;
                    } else {
/* 1083 */              this.webView.evaluateJavascript("(function(){try{var video=document.querySelector('.note-container video,.media-container video,.note-detail video,.note-slider video');if(video){return '1';}var nodes=document.querySelectorAll('.note-slider-img,.media-container img,.note-container img');for(var i=0;i<nodes.length;i++){var img=nodes[i];var src=img.currentSrc||img.src||'';if(!src||src.indexOf('data:')===0){src=img.getAttribute('data-src')||img.getAttribute('data-original')||img.getAttribute('data-xhs-img')||'';}if(src&&src.indexOf('data:')!==0){return '1';}}return '0';}catch(e){return '0';}})();", new ValueCallback<String>() { // from class: com.ruda.app.MainActivity.10
                            @Override // android.webkit.ValueCallback
/* 1085 */                  public void onReceiveValue(String str) {
/* 88 */                        if (MainActivity.this.immersiveMediaPolling && MainActivity.this.immersiveBrowsingEnabled && MainActivity.this.webView != null) {
                                    if (str != null && str.contains("1")) {
/* 88 */                                MainActivity.this.immersiveMediaPolling = false;
/* 88 */                                MainActivity.this.webView.evaluateJavascript("window.__rudaAutoOpenNoteMedia&&window.__rudaAutoOpenNoteMedia();", null);
                                    } else if (MainActivity.access$1808(MainActivity.this) < 12) {
/* 88 */                                MainActivity.this.webView.postDelayed(new Runnable() { // from class: com.ruda.app.MainActivity.10.1
                                            @Override // java.lang.Runnable
/* 1102 */                                  public void run() {
/* 88 */                                        MainActivity.this.pollImmersiveMediaOpen();
                                            }
                                        }, 150L);
                                    } else {
/* 88 */                                MainActivity.this.immersiveMediaPolling = false;
                                    }
                                }
                            }
                        });
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1113 */      public void setMediaViewerActive(boolean z) {
                    int i;
/* 1114 */          if (this.mediaViewerActive == z) {
/* 1115 */              return;
                    }
/* 1117 */          this.mediaViewerActive = z;
/* 1118 */          if (!z && this.fullPageImmersiveActive) {
/* 1119 */              applySystemBars();
/* 1120 */              return;
                    }
/* 1122 */          if (this.contentHost != null) {
/* 1123 */              FrameLayout frameLayout = this.contentHost;
/* 1124 */              if (z) {
/* 1125 */                  i = -16777216;
                        } else {
/* 1126 */                  i = this.darkMode ? DARK_BAR_COLOR : -1;
                        }
/* 1123 */              frameLayout.setBackgroundColor(i);
                    }
/* 1128 */          if (this.bottomBar != null) {
/* 1129 */              this.bottomBar.setVisibility(z || this.loginGateActive
                            || this.selectedTab == Tab.PUBLISH ? 8 : BLOB_PREPARING);
                    }
/* 1131 */          if (z) {
/* 1132 */              if (this.videoDownloadButton != null) {
/* 1133 */                  this.videoDownloadButton.setVisibility(8);
                        }
/* 1135 */              if (this.settingsBallButton != null) {
/* 1136 */                  this.settingsBallButton.setVisibility(8);
                        }
/* 1138 */              if (this.notificationBallButton != null) {
/* 1139 */                  this.notificationBallButton.setVisibility(8);
                        }
                    } else {
/* 1142 */              if (this.notePageActive) {
/* 1143 */                  showVideoDownloadButton();
                        } else {
/* 1145 */                  hideVideoDownloadButton();
                        }
/* 1147 */              updateSettingsBallVisibility();
/* 1148 */              updateNotificationBallVisibility();
                    }
/* 1150 */          applySystemBars();
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1153 */      public boolean isNotePageUrl(String str) {
                    String path;
/* 1154 */          if (isNoteDetailUrl(str)) {
/* 1155 */              return true;
                    }
/* 1161 */          if (str == null || (path = Uri.parse(str).getPath()) == null) {
/* 1157 */              return false;
                    }
/* 1164 */          return path.matches("^/user/profile/[^/]+/[^/]+/?$");
                }

/* 1167 */      private boolean isNoteDetailUrl(String str) {
                    String path;
/* 1172 */          if (str == null || (path = Uri.parse(str).getPath()) == null) {
/* 1168 */              return false;
                    }
                    return path.matches("^/explore/[^/]+/?$") || path.matches("^/discovery/item/(?:sgh/)?[^/]+/?$") || path.matches("^/red_video/[^/]+/?$");
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1180 */      public boolean isAudioUrl(String str) {
                    if (str == null) {
/* 1181 */              return false;
                    }
/* 1184 */          String lowerCase = str.toLowerCase(Locale.ROOT);
                    return lowerCase.contains(".m4a") || lowerCase.contains(".mp3") || lowerCase.contains("audio");
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1190 */      public boolean isUsableVideoDownloadUrl(String str) {
                    return (str == null || (!str.startsWith("http://") && !str.startsWith("https://")) || isAudioUrl(str) || str.toLowerCase(Locale.ROOT).contains(".m3u8")) ? false : true;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1197 */      public boolean isRecentAudioDownloadUrl(String str) {
                    return str != null && (str.startsWith("http://") || str.startsWith("https://")) && isAudioUrl(str) && this.lastAudioMediaAt > 0 && SystemClock.elapsedRealtime() - this.lastAudioMediaAt < 120000;
                }

/* 1.6.10 */      private static final long CAPTURED_MEDIA_MAX_AGE_MS = 180000L;

                /* JADX INFO: Access modifiers changed from: private */
/* 1.6.10 */      public boolean hasCapturedVideo() {
                    String url = this.lastVideoMediaUrl;
                    long at = this.lastVideoMediaAt;
                    if (!isUsableVideoDownloadUrl(url) || at <= 0L) {
                        return false;
                    }
                    if (!isNoteDetailUrl(this.currentMainUrl)) {
                        return false;
                    }
                    long age = SystemClock.elapsedRealtime() - at;
                    return age <= CAPTURED_MEDIA_MAX_AGE_MS;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1.6.10 */      public boolean tryDownloadCapturedVideo(String str) {
                    if (!hasCapturedVideo()) {
                        AppLog.i("Download", "captured video unavailable url=" + AppLog.safeUrl(this.lastVideoMediaUrl)
                                + " at=" + this.lastVideoMediaAt + " page=" + AppLog.safeUrl(this.currentMainUrl));
                        return false;
                    }
                    String url = this.lastVideoMediaUrl;
                    String name = str;
                    if (name == null || name.isEmpty()) {
                        name = "ruda视频.mp4";
                    }
                    String audio = isRecentAudioDownloadUrl(this.lastAudioMediaUrl) ? this.lastAudioMediaUrl : null;
                    AppLog.i("Download", "captured video used age=" + (SystemClock.elapsedRealtime() - this.lastVideoMediaAt)
                            + " url=" + AppLog.safeUrl(url) + " audio=" + AppLog.safeUrl(audio));
                    if (audio == null || audio.equals(url)) {
                        startNativeMediaDownload(url, name, "video/mp4");
                    } else {
                        startMuxedMediaDownload(url, audio, name, "video/mp4");
                    }
                    return true;
                }

/* 1205 */      private void loadTabUrl(Tab tab, String str) {
/* 1206 */          setSelectedTab(tab);
/* 1208 */          if (samePage(this.webView.getUrl(), str)) {
/* 1209 */              scrollToTop();
                    } else {
/* 1211 */              this.webView.loadUrl(str);
                    }
                }

/* 1215 */      private void navigateTabUrl(Tab tab, String str) {
/* 1216 */          setSelectedTab(tab);
/* 1217 */          if (samePage(this.webView.getUrl(), str)) {
/* 1218 */              scrollToTop();
                    } else {
/* 1221 */              navigateInApp(str);
                    }
                }

/* 1224 */      private void scrollToTop() {
/* 1225 */          this.webView.evaluateJavascript("window.scrollTo({top:0,behavior:'smooth'});", null);
                }

/* 1230 */      private void navigateInApp(String str) {
/* 1231 */          if (this.webView == null || str == null) {
/* 1232 */              return;
                    }
/* 1234 */          String url = this.webView.getUrl();
/* 1235 */          if (url == null) {
/* 1236 */              this.webView.loadUrl(str);
/* 1237 */              return;
                    }
/* 1241 */          if (!String.valueOf(Uri.parse(url).getHost()).equalsIgnoreCase(String.valueOf(Uri.parse(str).getHost()))) {
/* 1243 */              this.webView.loadUrl(str);
/* 1244 */              return;
                    }
/* 1247 */          beginSpaNavigation(str);
/* 1248 */          String strJsString = jsString(str);
/* 1266 */          this.webView.evaluateJavascript("(function(){try{var before=String(document.title||'')+String((document.body&&document.body.innerText||'').slice(0,500));var target=new URL(" + strJsString + ",location.href);if(target.origin!==location.origin){location.href=target.href;return;}history.pushState({},'',target.pathname+target.search+target.hash);var event;try{event=new PopStateEvent('popstate',{state:history.state});}catch(e){event=document.createEvent('Event');event.initEvent('popstate',true,true);}window.dispatchEvent(event);setTimeout(function(){window.dispatchEvent(new Event('resize'));},80);setTimeout(function(){var after=String(document.title||'')+String((document.body&&document.body.innerText||'').slice(0,500));try{window.RudaNativeBridge.onSpaNavigationResult(after!==before);}catch(e){}},600);}catch(e){location.href=" + strJsString + ";}})();", null);
                }

/* 1269 */      private void beginSpaNavigation(String str) {
/* 1270 */          this.pendingSpaUrl = str;
/* 1271 */          int i = this.tabNavigationToken + BLOB_READY;
                    this.tabNavigationToken = i;
/* 1272 */          this.topProgress.setIndeterminate(true);
/* 1273 */          this.topProgress.setVisibility(BLOB_PREPARING);
/* 1274 */          this.webView.postDelayed(new SpaNavigationFallback(i), 1300L);
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1277 */      public void clearPendingSpaNavigation() {
/* 1278 */          this.pendingSpaUrl = null;
/* 1279 */          this.tabNavigationToken += BLOB_READY;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1282 */      public void onWebRouteChanged(String str) {
/* 1283 */          this.currentVideoUrl = null;
/* 1284 */          this.currentVideoName = null;
/* 1285 */          this.lastVideoMediaUrl = null;
/* 1285 */          this.lastVideoMediaAt = 0L;
/* 1286 */          this.lastAudioMediaUrl = null;
/* 1287 */          this.lastAudioMediaAt = 0L;
/* 1288 */          this.currentMainUrl = str;
/* 1289 */          updateFloatingBallForUrl(str);
/* 1290 */          updateSelectedTabFromUrl(str);
                    recordTabFrame(str);
                    updateBottomBarAutoHide(false);
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1293 */      public void onSpaNavigationResult(boolean z) {
/* 1294 */          if (!z || this.pendingSpaUrl == null) {
/* 1295 */              return;
                    }
/* 1297 */          clearPendingSpaNavigation();
/* 1298 */          this.topProgress.setIndeterminate(false);
/* 1299 */          this.topProgress.setVisibility(8);
                }

/* 1302 */      private String jsString(String str) {
/* 1303 */          return "\"" + str.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
                }

/* 1306 */      private Bitmap captureWebViewBitmap() {
/* 1307 */          if (this.webView == null || this.webView.getWidth() <= 0 || this.webView.getHeight() <= 0) {
                        return null;
                    }
                    try {
/* 1313 */              Bitmap bitmapCreateBitmap = Bitmap.createBitmap(this.webView.getWidth(), this.webView.getHeight(), Bitmap.Config.ARGB_8888);
/* 1318 */              this.webView.draw(new Canvas(bitmapCreateBitmap));
/* 1319 */              return bitmapCreateBitmap;
                    } catch (Exception e) {
/* 1321 */              AppLog.e("Animation", "capture page failed", e);
                        return null;
                    }
                }

/* 1326 */      private boolean isBlankBitmap(Bitmap bitmap) {
/* 1327 */          int pixel = bitmap.getPixel(BLOB_PREPARING, BLOB_PREPARING);
/* 1328 */          int iRed = Color.red(pixel);
/* 1329 */          int iGreen = Color.green(pixel);
/* 1330 */          int iBlue = Color.blue(pixel);
/* 1331 */          int iMax = Math.max(BLOB_READY, bitmap.getWidth() / 12);
/* 1332 */          int iMax2 = Math.max(BLOB_READY, bitmap.getHeight() / 12);
                    for (int i = BLOB_PREPARING; i < bitmap.getWidth(); i += iMax) {
                        for (int i2 = BLOB_PREPARING; i2 < bitmap.getHeight(); i2 += iMax2) {
/* 1335 */                  int pixel2 = bitmap.getPixel(i, i2);
/* 1336 */                  if (Math.abs(Color.red(pixel2) - iRed) > 8 || Math.abs(Color.green(pixel2) - iGreen) > 8 || Math.abs(Color.blue(pixel2) - iBlue) > 8) {
/* 1327 */                      return false;
                            }
                        }
                    }
                    return true;
                }

/* 1346 */      private void showNoteFadeIn() {
/* 1347 */          if (this.noteFadeOverlay == null || this.webView == null || this.contentHost == null || this.noteFadeRunning || isFinishing()) {
/* 1352 */              return;
                    }
/* 1354 */          Bitmap bitmapCaptureWebViewBitmap = captureWebViewBitmap();
/* 1355 */          if (bitmapCaptureWebViewBitmap == null || isBlankBitmap(bitmapCaptureWebViewBitmap)) {
/* 1356 */              if (bitmapCaptureWebViewBitmap != null) {
/* 1357 */                  bitmapCaptureWebViewBitmap.recycle();
/* 1359 */                  return;
                        }
/* 1359 */              return;
                    }
/* 1361 */          this.noteFadeRunning = true;
/* 1362 */          this.noteFadeRevealing = false;
/* 1363 */          this.noteFadePollAttempts = BLOB_PREPARING;
/* 1364 */          if (this.noteFadeBitmap != null) {
/* 1365 */              this.noteFadeBitmap.recycle();
                    }
/* 1367 */          this.noteFadeBitmap = bitmapCaptureWebViewBitmap;
/* 1368 */          this.noteFadeOverlay.setImageBitmap(bitmapCaptureWebViewBitmap);
/* 1369 */          this.noteFadeOverlay.setBackgroundColor(this.darkMode ? Color.rgb(10, 10, 10) : -1);
/* 1371 */          this.noteFadeOverlay.setAlpha(1.0f);
/* 1372 */          this.noteFadeOverlay.setTranslationX(0.0f);
/* 1362 */          this.noteFadeOverlay.setVisibility(BLOB_PREPARING);
/* 1374 */          AppLog.i("Animation", "note fade in wait");
/* 1375 */          pollNoteFadeReady();
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1378 */      public void pollNoteFadeReady() {
/* 1379 */          if (this.noteFadeOverlay == null || !this.noteFadeRunning || this.noteFadeRevealing) {
/* 1382 */              return;
                    }
/* 1384 */          if (this.webView == null) {
/* 1385 */              fadeOutNoteLeft();
                    } else {
/* 1400 */              this.webView.evaluateJavascript("(function(){try{var root=document.querySelector('.note-detail,.note-container,.note-slider,.media-container');if(!root){return '0';}var media=root.querySelectorAll('img,video');for(var i=0;i<media.length;i++){var m=media[i];if(m.tagName==='IMG'&&m.complete&&(m.naturalWidth||0)>0){return '1';}if(m.tagName==='VIDEO'&&m.readyState>0){return '1';}}if((root.innerText||'').length>30){return '1';}return '0';}catch(e){return '0';}})();", new ValueCallback<String>() { // from class: com.ruda.app.MainActivity.11
                            @Override // android.webkit.ValueCallback
/* 1402 */                  public void onReceiveValue(String str) {
/* 88 */                        if (!MainActivity.this.noteFadeRunning || MainActivity.this.noteFadeOverlay == null) {
/* 1404 */                          return;
                                }
/* 1406 */                      if (str != null && str.contains("1")) {
/* 88 */                            MainActivity.this.fadeOutNoteLeft();
                                } else if (MainActivity.access$2308(MainActivity.this) < 12) {
/* 88 */                            MainActivity.this.noteFadeOverlay.postDelayed(new Runnable() { // from class: com.ruda.app.MainActivity.11.1
                                        @Override // java.lang.Runnable
/* 1413 */                              public void run() {
/* 88 */                                    MainActivity.this.pollNoteFadeReady();
                                        }
                                    }, 120L);
                                } else {
/* 88 */                            MainActivity.this.fadeOutNoteLeft();
                                }
                            }
                        });
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1424 */      public void fadeOutNoteLeft() {
/* 1425 */          if (this.noteFadeOverlay == null || this.contentHost == null || !this.noteFadeRunning || this.noteFadeRevealing) {
/* 1429 */              return;
                    }
/* 1431 */          this.noteFadeRevealing = true;
/* 1443 */          this.noteFadeOverlay.animate().translationX((-this.contentHost.getWidth()) * 0.22f).alpha(0.0f).setDuration(300L).setInterpolator(new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)).withEndAction(new Runnable() { // from class: com.ruda.app.MainActivity.12
                        @Override // java.lang.Runnable
/* 1439 */              public void run() {
/* 88 */                    MainActivity.this.finishNoteFade();
                        }
                    }).start();
/* 1444 */          AppLog.i("Animation", "note fade out left");
                }

/* 1447 */      private void showNoteFadeOut() {
/* 1448 */          if (this.noteFadeOverlay == null || this.webView == null || this.contentHost == null) {
/* 1451 */              if (this.webView != null) {
/* 1452 */                  this.webView.goBack();
/* 1454 */                  return;
                        }
/* 1454 */              return;
                    }
/* 1456 */          if (this.noteFadeRunning) {
/* 1457 */              this.noteFadeOverlay.animate().cancel();
/* 1458 */              finishNoteFade();
                    }
/* 1460 */          Bitmap bitmapCaptureWebViewBitmap = captureWebViewBitmap();
/* 1461 */          if (bitmapCaptureWebViewBitmap == null || isBlankBitmap(bitmapCaptureWebViewBitmap)) {
/* 1462 */              if (bitmapCaptureWebViewBitmap != null) {
/* 1463 */                  bitmapCaptureWebViewBitmap.recycle();
                        }
/* 1465 */              this.webView.goBack();
/* 1466 */              return;
                    }
/* 1468 */          this.noteFadeRunning = true;
/* 1469 */          this.noteFadeRevealing = false;
/* 1470 */          if (this.noteFadeBitmap != null) {
/* 1471 */              this.noteFadeBitmap.recycle();
                    }
/* 1473 */          this.noteFadeBitmap = bitmapCaptureWebViewBitmap;
/* 1474 */          this.noteFadeOverlay.setImageBitmap(bitmapCaptureWebViewBitmap);
/* 1475 */          this.noteFadeOverlay.setBackgroundColor(this.darkMode ? Color.rgb(10, 10, 10) : -1);
/* 1477 */          this.noteFadeOverlay.setAlpha(1.0f);
/* 1478 */          this.noteFadeOverlay.setTranslationX(0.0f);
/* 1469 */          this.noteFadeOverlay.setVisibility(BLOB_PREPARING);
/* 1480 */          this.webView.goBack();
/* 1481 */          this.noteFadeOverlay.postDelayed(new Runnable() { // from class: com.ruda.app.MainActivity.13
                        @Override // java.lang.Runnable
/* 1483 */              public void run() {
/* 88 */                    MainActivity.this.fadeOutNoteRight();
                        }
                    }, 220L);
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1489 */      public void fadeOutNoteRight() {
/* 1490 */          if (this.noteFadeOverlay == null || this.contentHost == null || !this.noteFadeRunning || this.noteFadeRevealing) {
/* 1494 */              return;
                    }
/* 1496 */          this.noteFadeRevealing = true;
/* 1509 */          this.noteFadeOverlay.animate().translationX(this.contentHost.getWidth() * 0.22f).alpha(0.0f).setDuration(300L).setInterpolator(new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)).withEndAction(new Runnable() { // from class: com.ruda.app.MainActivity.14
                        @Override // java.lang.Runnable
/* 1504 */              public void run() {
/* 88 */                    MainActivity.this.notePageWasActive = false;
/* 88 */                    MainActivity.this.finishNoteFade();
                        }
                    }).start();
/* 1510 */          AppLog.i("Animation", "note fade out right");
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1513 */      public void finishNoteFade() {
/* 1514 */          this.noteFadeRunning = false;
/* 1515 */          this.noteFadeRevealing = false;
/* 1516 */          if (this.noteFadeOverlay != null) {
/* 1517 */              this.noteFadeOverlay.setVisibility(8);
/* 1518 */              this.noteFadeOverlay.setTranslationX(0.0f);
/* 1519 */              this.noteFadeOverlay.setAlpha(1.0f);
/* 1520 */              this.noteFadeOverlay.setImageDrawable(null);
                    }
/* 1522 */          if (this.noteFadeBitmap != null) {
/* 1523 */              this.noteFadeBitmap.recycle();
/* 1524 */              this.noteFadeBitmap = null;
                    }
                }

/* 1528 */      private void showNoteCurtain() {
/* 1529 */          if (this.noteCurtain == null || this.contentHost == null || this.noteCurtainRunning) {
/* 1530 */              return;
                    }
/* 1532 */          this.noteCurtainRunning = true;
/* 1533 */          this.noteCurtainCovered = false;
/* 1534 */          this.noteCurtainRevealing = false;
/* 1535 */          this.noteContentPollAttempts = BLOB_PREPARING;
/* 1536 */          this.noteCurtain.animate().cancel();
/* 1533 */          this.noteCurtain.setVisibility(BLOB_PREPARING);
/* 1538 */          this.noteCurtain.setAlpha(0.0f);
/* 1550 */          this.noteCurtain.animate().alpha(1.0f).setDuration(160L).setInterpolator(new PathInterpolator(0.2f, 0.8f, 0.2f, 1.0f)).withEndAction(new Runnable() { // from class: com.ruda.app.MainActivity.15
                        @Override // java.lang.Runnable
/* 1545 */              public void run() {
/* 88 */                    MainActivity.this.noteCurtainCovered = true;
/* 88 */                    MainActivity.this.pollNoteContentReady();
                        }
                    }).start();
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1553 */      public void pollNoteContentReady() {
/* 1554 */          if (this.noteCurtain == null || !this.noteCurtainRunning || !this.noteCurtainCovered || this.noteCurtainRevealing) {
/* 1558 */              return;
                    }
/* 1560 */          if (this.webView == null) {
/* 1561 */              revealNoteCurtainLeft();
                    } else {
/* 1576 */              this.webView.evaluateJavascript("(function(){try{var root=document.querySelector('.note-detail,.note-container,.note-slider,.media-container');if(!root){return '0';}var media=root.querySelectorAll('img,video');for(var i=0;i<media.length;i++){var m=media[i];if(m.tagName==='IMG'&&m.complete&&(m.naturalWidth||0)>0){return '1';}if(m.tagName==='VIDEO'&&m.readyState>0){return '1';}}if((root.innerText||'').length>30){return '1';}return '0';}catch(e){return '0';}})();", new ValueCallback<String>() { // from class: com.ruda.app.MainActivity.16
                            @Override // android.webkit.ValueCallback
/* 1578 */                  public void onReceiveValue(String str) {
/* 88 */                        if (!MainActivity.this.noteCurtainRunning || MainActivity.this.noteCurtain == null) {
/* 1580 */                          return;
                                }
/* 1582 */                      if (str != null && str.contains("1")) {
/* 88 */                            MainActivity.this.revealNoteCurtainLeft();
                                } else if (MainActivity.access$3308(MainActivity.this) < 12) {
/* 88 */                            MainActivity.this.noteCurtain.postDelayed(new Runnable() { // from class: com.ruda.app.MainActivity.16.1
                                        @Override // java.lang.Runnable
/* 1589 */                              public void run() {
/* 88 */                                    MainActivity.this.pollNoteContentReady();
                                        }
                                    }, 120L);
                                } else {
/* 88 */                            MainActivity.this.revealNoteCurtainLeft();
                                }
                            }
                        });
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1600 */      public void revealNoteCurtainLeft() {
/* 1601 */          if (this.noteCurtain == null || this.contentHost == null || !this.noteCurtainRunning || this.noteCurtainRevealing) {
/* 1605 */              return;
                    }
/* 1607 */          this.noteCurtainRevealing = true;
/* 1622 */          this.noteCurtain.animate().alpha(0.0f).setDuration(220L).setInterpolator(new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)).withEndAction(new Runnable() { // from class: com.ruda.app.MainActivity.17
                        @Override // java.lang.Runnable
/* 1614 */              public void run() {
/* 88 */                    MainActivity.this.noteCurtainRunning = false;
/* 88 */                    MainActivity.this.noteCurtainCovered = false;
/* 88 */                    MainActivity.this.noteCurtainRevealing = false;
/* 88 */                    MainActivity.this.noteCurtain.setVisibility(8);
/* 88 */                    MainActivity.this.noteCurtain.setAlpha(1.0f);
                        }
                    }).start();
                }

/* 1625 */      private void hideNoteWithCurtain() {
/* 1626 */          if (this.noteCurtain == null || this.contentHost == null) {
/* 1627 */              if (this.webView != null) {
/* 1628 */                  this.webView.goBack();
/* 1630 */                  return;
                        }
/* 1630 */              return;
                    }
/* 1632 */          this.noteCurtain.animate().cancel();
/* 1633 */          this.noteCurtainRunning = true;
/* 1634 */          this.noteCurtainCovered = false;
/* 1635 */          this.noteCurtainRevealing = false;
/* 1636 */          this.noteContentPollAttempts = BLOB_PREPARING;
/* 1634 */          this.noteCurtain.setVisibility(BLOB_PREPARING);
/* 1638 */          this.noteCurtain.setAlpha(0.0f);
/* 1657 */          this.noteCurtain.animate().alpha(1.0f).setDuration(160L).setInterpolator(new PathInterpolator(0.2f, 0.8f, 0.2f, 1.0f)).withEndAction(new Runnable() { // from class: com.ruda.app.MainActivity.18
                        @Override // java.lang.Runnable
/* 1645 */              public void run() {
/* 88 */                    if (MainActivity.this.webView != null) {
/* 88 */                        MainActivity.this.webView.goBack();
                            }
/* 88 */                    MainActivity.this.noteCurtain.postDelayed(new Runnable() { // from class: com.ruda.app.MainActivity.18.1
                                @Override // java.lang.Runnable
/* 1651 */                      public void run() {
/* 88 */                            MainActivity.this.revealNoteCurtainRight();
                                }
                            }, 220L);
                        }
                    }).start();
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1660 */      public void revealNoteCurtainRight() {
/* 1661 */          if (this.noteCurtain == null || this.contentHost == null || !this.noteCurtainRunning) {
/* 1662 */              return;
                    }
/* 1677 */          this.noteCurtain.animate().alpha(0.0f).setDuration(220L).setInterpolator(new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)).withEndAction(new Runnable() { // from class: com.ruda.app.MainActivity.19
                        @Override // java.lang.Runnable
/* 1670 */              public void run() {
/* 88 */                    MainActivity.this.noteCurtainRunning = false;
/* 88 */                    MainActivity.this.notePageWasActive = false;
/* 88 */                    MainActivity.this.noteCurtain.setVisibility(8);
/* 88 */                    MainActivity.this.noteCurtain.setAlpha(1.0f);
                        }
                    }).start();
                }

/* 1680 */      private void scheduleNoteInAnimation(int i) {
/* 1681 */          if (this.webView == null || this.noteAnimationRunning) {
/* 1682 */              return;
                    }
/* 1684 */          this.noteAnimationPending = true;
/* 1685 */          this.webView.removeCallbacks(this.noteInAnimationRunnable);
/* 1686 */          this.webView.postDelayed(this.noteInAnimationRunnable, i);
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1696 */      public void startNoteInAnimation() {
/* 1697 */          if (this.webView == null || this.noteAnimationRunning || this.contentHost == null) {
/* 1698 */              return;
                    }
/* 1700 */          this.noteAnimationPending = false;
/* 1701 */          this.noteAnimationRunning = true;
/* 1702 */          this.webView.animate().cancel();
/* 1703 */          this.webView.setLayerType(BLOB_FAILED, null);
/* 1705 */          this.webView.setTranslationX(this.contentHost.getWidth() * 0.16f);
/* 1706 */          this.webView.setAlpha(0.7f);
/* 1731 */          this.webView.animate().translationX(0.0f).alpha(1.0f).setDuration(280L).setInterpolator(new PathInterpolator(0.2f, 0.8f, 0.2f, 1.0f)).withEndAction(new Runnable() { // from class: com.ruda.app.MainActivity.21
                        @Override // java.lang.Runnable
/* 1714 */              public void run() {
/* 88 */                    MainActivity.this.noteAnimationRunning = false;
/* 88 */                    if (MainActivity.this.webView != null) {
/* 88 */                        MainActivity.this.webView.setTranslationX(0.0f);
/* 88 */                        MainActivity.this.webView.setAlpha(1.0f);
/* 88 */                        MainActivity.this.webView.postDelayed(new Runnable() { // from class: com.ruda.app.MainActivity.21.1
                                    @Override // java.lang.Runnable
/* 1721 */                          public void run() {
/* 88 */                                if (MainActivity.this.webView != null) {
/* 88 */                                    MainActivity.this.webView.setLayerType(MainActivity.BLOB_PREPARING, null);
                                        }
                                    }
                                }, 60L);
                            }
                        }
                    }).start();
                }

/* 1734 */      private void animateNoteOutAndGoBack() {
/* 1735 */          if (this.webView == null || this.contentHost == null) {
/* 1736 */              return;
                    }
/* 1738 */          if (this.noteCurtain != null) {
/* 1739 */              this.noteCurtain.animate().cancel();
/* 1740 */              this.noteCurtain.setVisibility(8);
/* 1741 */              this.noteCurtainRunning = false;
/* 1742 */              this.noteCurtainCovered = false;
/* 1743 */              this.noteCurtainRevealing = false;
                    }
/* 1745 */          this.webView.animate().cancel();
/* 1746 */          this.noteAnimationRunning = true;
/* 1747 */          this.webView.setLayerType(BLOB_FAILED, null);
/* 1799 */          this.webView.animate().translationX(this.contentHost.getWidth() * 0.12f).alpha(0.2f).setDuration(220L).setInterpolator(new PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)).withEndAction(new AnonymousClass22()).start();
                }

                /* JADX INFO: renamed from: com.ruda.app.MainActivity$22, reason: invalid class name */
/* 1751 */      class AnonymousClass22 implements Runnable {
/* 1752 */          AnonymousClass22() {
                    }

                    @Override // java.lang.Runnable
/* 1755 */          public void run() {
/* 88 */                if (MainActivity.this.webView == null) {
/* 88 */                    MainActivity.this.noteAnimationRunning = false;
/* 1758 */                  return;
                        }
/* 88 */                MainActivity.this.webView.setAlpha(0.0f);
/* 88 */                MainActivity.this.webView.setTranslationX(0.0f);
/* 88 */                MainActivity.this.webView.setLayerType(MainActivity.BLOB_PREPARING, null);
/* 88 */                MainActivity.this.webView.goBack();
/* 88 */                MainActivity.this.webView.postDelayed(new Runnable() { // from class: com.ruda.app.MainActivity.22.1
                            @Override // java.lang.Runnable
/* 1766 */                  public void run() {
/* 88 */                        if (MainActivity.this.webView == null) {
/* 88 */                            MainActivity.this.noteAnimationRunning = false;
/* 1769 */                          return;
                                }
/* 1771 */                      MainActivity.this.webView.setTranslationX((-MainActivity.this.contentHost.getWidth()) * 0.06f);
/* 88 */                        MainActivity.this.webView.setAlpha(0.25f);
/* 1794 */                      MainActivity.this.webView.animate().translationX(0.0f).alpha(1.0f).setDuration(260L).setInterpolator(new PathInterpolator(0.2f, 0.8f, 0.2f, 1.0f)).withEndAction(new Runnable() { // from class: com.ruda.app.MainActivity.22.1.1
                                    @Override // java.lang.Runnable
/* 1782 */                          public void run() {
/* 88 */                                MainActivity.this.noteAnimationRunning = false;
/* 88 */                                MainActivity.this.notePageWasActive = false;
/* 88 */                                if (MainActivity.this.webView != null) {
/* 88 */                                    MainActivity.this.webView.setTranslationX(0.0f);
/* 88 */                                    MainActivity.this.webView.setAlpha(1.0f);
/* 88 */                                    MainActivity.this.webView.setLayerType(MainActivity.BLOB_PREPARING, null);
                                        }
                                    }
                                }).start();
                            }
                        }, 80L);
                    }
                }

/* 1802 */      private boolean samePage(String str, String str2) {
                    if (str == null || str2 == null) {
/* 1803 */              return false;
                    }
/* 1806 */          Uri uri = Uri.parse(str);
/* 1807 */          Uri uri2 = Uri.parse(str2);
/* 1808 */          if (!String.valueOf(uri.getHost()).equalsIgnoreCase(String.valueOf(uri2.getHost())) || !String.valueOf(uri.getPath()).equals(String.valueOf(uri2.getPath()))) {
/* 1803 */              return false;
                    }
/* 1816 */          String queryParameter = uri.getQueryParameter("keyword");
/* 1817 */          String queryParameter2 = uri2.getQueryParameter("keyword");
/* 1818 */          if (queryParameter == null) {
                        return queryParameter2 == null;
                    }
/* 1820 */          return queryParameter.equals(queryParameter2);
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1823 */      public void setSelectedTab(Tab tab) {
                    if (tab != this.selectedTab) {
                        // 换栏目后重新计「连按两次返回」
                        this.lastTabBackBlockedAt = 0L;
                    }
/* 1824 */          this.selectedTab = tab;
                    syncShellState();
/* 1844 */          updateNotificationBallVisibility();
                    updateNativeVisibility();
                }

                /* JADX INFO: Access modifiers changed from: private */
                /**
                 * 2.0.2 底栏独立：
                 * 旧版按 URL 前缀猜栏目，聊天里点开笔记会被判成首页、个人主页里点开笔记会跳到别的栏目，
                 * 底栏跟着 URL 乱跳。现在只在「栏目首屏」才切换底栏，内容页沿用进入时的栏目。
                 */
/* 1847 */      public void updateSelectedTabFromUrl(String str) {
                    Tab tab = structuralTabOfUrl(str);
                    if (tab != null && tab != this.selectedTab) {
                        setSelectedTab(tab);
                    }
                }


                /* 发布网页页默认电脑模式：创作中心是桌面站，手机窄视口
                   会把侧栏挤成一列。桌面 UA 全局已有，这里再把
                   viewport 撑到 1280 宽视口整页缩放显示，可双指放大。 */
                private boolean isCreatorUrl(String str) {
                    if (str == null) {
                        return false;
                    }
                    String host = Uri.parse(str).getHost();
                    return host != null && host.endsWith("creator.xiaohongshu.com");
                }

                private void applyCreatorDesktopMode(WebView webView, String str) {
                    if (webView == null || !isCreatorUrl(str)) {
                        return;
                    }
                    WebSettings settings = webView.getSettings();
                    settings.setUserAgentString(DESKTOP_USER_AGENT);
                    settings.setUseWideViewPort(true);
                    settings.setLoadWithOverviewMode(true);
                    settings.setSupportZoom(true);
                    settings.setBuiltInZoomControls(true);
                    settings.setDisplayZoomControls(false);
                    webView.evaluateJavascript(
                            "(function(){try{var m=document.querySelector('meta[name=viewport]');"
                            + "if(!m){m=document.createElement('meta');m.name='viewport';"
                            + "(document.head||document.documentElement).appendChild(m);}"
                            + "if(m.getAttribute('content')!=='width=1280'){"
                            + "m.setAttribute('content','width=1280');}"
                            + "}catch(e){}})();", null);
                    AppLog.i("NativeFeed", "发布页电脑模式 宽视口1280 url=" + AppLog.safeUrl(str));
                }

                /** 栏目首屏（只有这些地址算「用户进了某个底栏」），内容页一律返回 null */
                private Tab structuralTabOfUrl(String str) {
                    Uri uri;
                    String host;
                    if (str == null || (host = (uri = Uri.parse(str)).getHost()) == null) {
                        return null;
                    }
                    String path = uri.getPath();
                    if (path == null || path.isEmpty()) {
                        path = "/";
                    }
                    if (host.endsWith("creator.xiaohongshu.com") || path.startsWith("/publish")) {
                        return Tab.PUBLISH;
                    }
                    if (path.startsWith("/ai_chat")) {
                        return Tab.PUBLISH;
                    }
                    if (path.equals("/chat") || path.equals("/chat/")
                            || path.equals("/notification") || path.equals("/notification/")) {
                        return Tab.MESSAGES;
                    }
                    if (path.equals("/") || path.equals("/explore") || path.equals("/explore/")) {
                        return Tab.HOME;
                    }
                    if (path.equals("/livelist") || path.equals("/livelist/")) {
                        return Tab.LIVE;
                    }
                    return null;
                }

                /**
                 * 记录一条历史记录所属栏目。同一 URL 再次出现说明是「返回/前进」，
                 * 把栈截断到该位置，保持与 WebView 历史顺序一致。
                 */
                private void recordTabFrame(String str) {
                    if (str == null || str.isEmpty() || "about:blank".equals(str)) {
                        return;
                    }
                    for (int i = this.tabFrames.size() - 1; i >= 0; i--) {
                        if (str.equals(this.tabFrames.get(i).url)) {
                            while (this.tabFrames.size() > i + 1) {
                                this.tabFrames.remove(this.tabFrames.size() - 1);
                            }
                            return;
                        }
                    }
                    this.tabFrames.add(new TabFrame(str, this.selectedTab));
                    while (this.tabFrames.size() > 160) {
                        this.tabFrames.remove(0);
                    }
                }

                private Tab tabOwnerOfFrame(String str) {
                    if (str == null) {
                        return null;
                    }
                    for (int i = this.tabFrames.size() - 1; i >= 0; i--) {
                        if (str.equals(this.tabFrames.get(i).url)) {
                            return this.tabFrames.get(i).tab;
                        }
                    }
                    // 带临时参数的同一页面：退一步按 path 比对
                    String path = pathOfUrl(str);
                    if (path != null && !path.isEmpty()) {
                        for (int i = this.tabFrames.size() - 1; i >= 0; i--) {
                            if (path.equals(pathOfUrl(this.tabFrames.get(i).url))) {
                                return this.tabFrames.get(i).tab;
                            }
                        }
                    }
                    return null;
                }

                private static String pathOfUrl(String str) {
                    if (str == null) {
                        return null;
                    }
                    try {
                        return Uri.parse(str).getPath();
                    } catch (Throwable t) {
                        return null;
                    }
                }

                /**
                 * 返回是否留在当前栏目内：
                 * 上一条历史属于本栏目 → 正常后退；属于别的栏目 → 拦住，避免在底栏之间来回跳。
                 */
                private boolean canGoBackWithinTab() {
                    if (this.webView == null) {
                        return false;
                    }
                    WebBackForwardList list;
                    try {
                        list = this.webView.copyBackForwardList();
                    } catch (Throwable t) {
                        list = null;
                    }
                    if (list == null) {
                        return true;
                    }
                    int index = list.getCurrentIndex();
                    if (index <= 0) {
                        return false;
                    }
                    WebHistoryItem prevItem = list.getItemAtIndex(index - 1);
                    WebHistoryItem curItem = list.getItemAtIndex(index);
                    String prevUrl = prevItem == null ? null : prevItem.getUrl();
                    String curUrl = curItem == null ? this.currentMainUrl : curItem.getUrl();
                    Tab curOwner = tabOwnerOfFrame(curUrl);
                    if (curOwner == null) {
                        curOwner = structuralTabOfUrl(curUrl);
                    }
                    if (curOwner == null) {
                        curOwner = this.selectedTab;
                    }
                    Tab prevOwner = tabOwnerOfFrame(prevUrl);
                    if (prevOwner == null) {
                        prevOwner = structuralTabOfUrl(prevUrl);
                    }
                    // 认不出来的内容页（笔记、直播间等）按本栏目算，允许正常后退
                    if (prevOwner == null) {
                        return true;
                    }
                    boolean allowed = prevOwner == curOwner;
                    if (!allowed) {
                        AppLog.i("Nav", "back blocked at tab boundary " + prevOwner
                                + " -> " + curOwner + " " + AppLog.safeUrl(prevUrl));
                    }
                    return allowed;
                }

                /** 到栏目首屏还想返回：第一次提示，连按两次退出 */
                private void handleTabBoundaryBack() {
                    long now = SystemClock.uptimeMillis();
                    if (this.lastTabBackBlockedAt > 0L && now - this.lastTabBackBlockedAt < 2500L) {
                        this.lastTabBackBlockedAt = 0L;
                        AppLog.i("Nav", "exit from tab root " + this.selectedTab);
                        super.onBackPressed();
                        return;
                    }
                    this.lastTabBackBlockedAt = now;
                    Toast.makeText(this, "已在「" + tabLabel(this.selectedTab) + "」，再按一次返回退出",
                            Toast.LENGTH_SHORT).show();
                }

                private static String tabLabel(Tab tab) {
                    switch (tab) {
                        case LIVE:
                            return "直播";
                        case PUBLISH:
                            return "点点";
                        case MESSAGES:
                            return "消息";
                        case ME:
                            return "主页";
                        default:
                            return "首页";
                    }
                }

/* 1884 */      private void openProfileTab() {
                    if (nativeRoute(Tab.ME, "ME")) {
                        return;
                    }
/* 1885 */          if (this.profileUserId != null && !this.profileUserId.isEmpty()) {
/* 1886 */              openProfileById(this.profileUserId);
                    } else {
/* 1924 */              this.webView.evaluateJavascript("(function(){try{var s=window.__INITIAL_STATE__;var u=s&&s.user;var info=u&&u.userInfo;var id=info&&(info.userId||info.user_id);if(id&&String(id)!=='undefined'&&String(id)!=='null'){try{window.RudaNativeBridge.openProfileById(String(id));}catch(e){}return;}var links=Array.prototype.slice.call(document.querySelectorAll('a[href*=\"/user/profile/\"]')).filter(function(a){return a.offsetParent!==null;});if(links.length){var target=null;for(var i=0;i<links.length;i++){var a=links[i];var text=(a.textContent||'')+(a.title||'')+(a.getAttribute('aria-label')||'');var cls=String(a.className||'')+' '+String(a.parentElement&&a.parentElement.className||'');if(text.indexOf('我')>=0||/avatar|user-info|side-bar|header-user/i.test(cls)){target=a;break;}}target=target||links[0];try{window.RudaNativeBridge.onProfileFallback('clicked');}catch(e){}target.click();return;}if(!u||!u.loggedIn){try{window.RudaNativeBridge.onProfileFallback('login');}catch(e){}return;}try{window.RudaNativeBridge.onProfileFallback('missing');}catch(e){}}catch(e){try{window.RudaNativeBridge.onProfileFallback('error');}catch(e2){}}})();", null);
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 1927 */      public void openProfileById(String str) {
/* 1928 */          if (str == null || str.isEmpty()) {
/* 1929 */              return;
                    }
                    if (AppSettings.isNativeModeEnabled(this)
                            && !this.nativeFallbackSession) {
                        this.nativeState.setProfileUserId(str);
                        if (nativeRoute(Tab.ME, "PROFILE")) {
                            return;
                        }
                    }
/* 1931 */          this.profileUserId = str;
/* 1932 */          setSelectedTab(Tab.ME);
/* 1935 */          String str2 = "https://www.xiaohongshu.com/user/profile/" + Uri.encode(str);
/* 1936 */          if (samePage(this.webView.getUrl(), str2)) {
/* 1937 */              scrollToTop();
                    } else {
/* 1939 */              navigateInApp(str2);
                    }
                }

/* 1944 */      private void configureWebView() {
/* 1945 */          this.webView = new WebView(this);
/* 1946 */          this.webView.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
/* 1949 */          this.webView.setBackgroundColor(-1);
/* 1950 */          this.webView.setOverScrollMode(BLOB_FAILED);
/* 1951 */          this.contentHost.addView(this.webView);
/* 1953 */          WebSettings settings = this.webView.getSettings();
/* 1954 */          settings.setJavaScriptEnabled(true);
/* 1955 */          settings.setDomStorageEnabled(true);
/* 1956 */          settings.setDatabaseEnabled(true);
/* 1957 */          settings.setJavaScriptCanOpenWindowsAutomatically(true);
/* 1958 */          settings.setSupportMultipleWindows(true);
/* 1959 */          settings.setMediaPlaybackRequiresUserGesture(false);
/* 1960 */          settings.setLoadWithOverviewMode(true);
/* 1961 */          settings.setUseWideViewPort(true);
/* 1962 */          settings.setBuiltInZoomControls(false);
/* 1963 */          settings.setDisplayZoomControls(false);
/* 1964 */          settings.setSupportZoom(true);
/* 1965 */          settings.setAllowFileAccess(false);
/* 1966 */          settings.setAllowContentAccess(true);
/* 1967 */          settings.setMixedContentMode(BLOB_FAILED);
/* 1968 */          settings.setCacheMode(-1);
/* 1969 */          settings.setUserAgentString(DESKTOP_USER_AGENT);
/* 1971 */          CookieManager cookieManager = CookieManager.getInstance();
/* 1972 */          cookieManager.setAcceptCookie(true);
/* 1954 */          cookieManager.setAcceptThirdPartyCookies(this.webView, true);
/* 1975 */          this.webView.addJavascriptInterface(new NativeBridge(), "RudaNativeBridge");
/* 1976 */          this.webView.setWebViewClient(new AppWebViewClient());
/* 1977 */          this.chromeClient = new AppChromeClient();
/* 1978 */          this.webView.setWebChromeClient(this.chromeClient);
/* 1979 */          this.webView.setDownloadListener(new AppDownloadListener());
/* 1981 */          this.loadingOverlay = createLoadingOverlay();
/* 1982 */          this.contentHost.addView(this.loadingOverlay, new FrameLayout.LayoutParams(-1, -1));
/* 1986 */          this.topProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
/* 1987 */          this.topProgress.setMax(100);
/* 1988 */          this.topProgress.setProgressTintList(ColorStateList.valueOf(this.brandColor));
/* 1989 */          this.topProgress.setVisibility(8);
/* 1991 */          this.errorOverlay = createErrorOverlay();
/* 1992 */          this.contentHost.addView(this.errorOverlay, new FrameLayout.LayoutParams(-1, -1));
                    syncShellState();
                    this.videoDownloadButton = com.ruda.app.ui.MainShellKt.createBallComposeView(
                            this, this.shellState, R.drawable.ic_glass_download_sel, 10, "下载视频");
                    applyBallTheme(this.videoDownloadButton);
/* 1954 */          this.videoDownloadButton.setClickable(true);
/* 1954 */          this.videoDownloadButton.setFocusable(true);
/* 2006 */          this.videoDownloadButton.setVisibility(8);
/* 2008 */          this.videoDownloadButton.setElevation(dp(6));
/* 2010 */          this.videoDownloadButton.setOnClickListener(new View.OnClickListener() { // from class: com.ruda.app.MainActivity.23
                        @Override // android.view.View.OnClickListener
/* 2012 */              public void onClick(View view) {
/* 88 */                    if (MainActivity.this.webView == null) {
/* 2014 */                      return;
                            }
/* 2016 */                  AppLog.i("Download", "floating ball click");
/* 88 */                    MainActivity.this.webView.evaluateJavascript("(function(){try{if(window.__rudaFloatingDownload){window.__rudaFloatingDownload();return;}if(window.__rudaDownloadCurrentNoteImage){window.__rudaDownloadCurrentNoteImage();return;}window.RudaNativeBridge.downloadFloatingFallback();}catch(e){try{window.RudaNativeBridge.onJsError(String(e&&e.message||e),location.href,0);}catch(e2){}}})();", null);
                        }
                    });
/* 2029 */          this.videoDownloadButton.setOnTouchListener(new VideoButtonTouchListener());
/* 2030 */          this.videoDownloadButton.setOnLongClickListener(new NoteImagesLongClickListener());
/* 2031 */          FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(dp(44), dp(44), 8388693);
/* 2033 */          layoutParams.rightMargin = dp(16);
/* 2034 */          layoutParams.bottomMargin = dp(16);
/* 2035 */          this.contentHost.addView(this.videoDownloadButton, layoutParams);
                    this.settingsBallButton = com.ruda.app.ui.MainShellKt.createBallComposeView(
                            this, this.shellState, R.drawable.ic_glass_settings_sel, 9, "设置");
/* 1954 */          this.settingsBallButton.setClickable(true);
/* 1954 */          this.settingsBallButton.setFocusable(true);
/* 2043 */          this.settingsBallButton.setVisibility(8);
/* 2045 */          this.settingsBallButton.setElevation(dp(6));
/* 2047 */          applySettingsBallTheme();
/* 2048 */          this.settingsBallButton.setOnClickListener(new View.OnClickListener() { // from class: com.ruda.app.MainActivity.24
                        @Override // android.view.View.OnClickListener
/* 2050 */              public void onClick(View view) {
/* 2051 */                  AppLog.i("Settings", "settings ball click");
/* 88 */                    MainActivity.this.openSettings();
                        }
                    });
/* 2055 */          this.settingsBallButton.setOnTouchListener(new SettingsBallTouchListener());
                    /* 2.1.7：长按设置球去哪儿由悬浮球设置里选择（默认笔记工具，可改多账号） */
                    this.settingsBallButton.setOnLongClickListener(new View.OnLongClickListener() {
                        @Override // android.view.View.OnLongClickListener
                        public boolean onLongClick(View view) {
                            Haptics.play(MainActivity.this, Haptics.TAP);
                            if (AppSettings.getBallLongPressAction(MainActivity.this)
                                    == AppSettings.BALL_LONG_ACCOUNTS) {
                                AppLog.i("Settings", "settings ball long press -> accounts");
                                openSettingsWithAccounts();
                            } else {
                                AppLog.i("Settings", "settings ball long press -> toolkit");
                                NoteToolkit.show(MainActivity.this, MainActivity.this.webView,
                                        MainActivity.this.darkMode, MainActivity.this.brandColor);
                            }
                            return true;
                        }
                    });
/* 2056 */          FrameLayout.LayoutParams layoutParams2 = new FrameLayout.LayoutParams(dp(40), dp(40), 8388693);
/* 2059 */          layoutParams2.rightMargin = dp(16);
/* 2060 */          layoutParams2.bottomMargin = dp(76);
/* 2061 */          this.contentHost.addView(this.settingsBallButton, layoutParams2);
                    this.notificationBallButton = com.ruda.app.ui.MainShellKt.createBallComposeView(
                            this, this.shellState, R.drawable.ic_glass_notification_sel, 10, "通知");
                    applyBallTheme(this.notificationBallButton);
/* 1954 */          this.notificationBallButton.setClickable(true);
/* 1954 */          this.notificationBallButton.setFocusable(true);
/* 2072 */          this.notificationBallButton.setVisibility(8);
/* 2074 */          this.notificationBallButton.setElevation(dp(6));
/* 2076 */          this.notificationBallButton.setOnClickListener(new View.OnClickListener() { // from class: com.ruda.app.MainActivity.25
                        @Override // android.view.View.OnClickListener
/* 2078 */              public void onClick(View view) {
/* 88 */                    MainActivity.this.openNotifications();
                        }
                    });
                    /* 2.0.17：通知球支持拖动，和下载球 / 设置球一致 */
                    this.notificationBallButton.setOnTouchListener(new NotificationBallTouchListener());
/* 2082 */          FrameLayout.LayoutParams layoutParams3 = new FrameLayout.LayoutParams(dp(44), dp(44), 8388693);
/* 2085 */          layoutParams3.rightMargin = dp(16);
/* 2086 */          layoutParams3.bottomMargin = dp(126);
/* 2087 */          this.contentHost.addView(this.notificationBallButton, layoutParams3);
/* 2089 */          this.noteCurtain = new View(this);
/* 2090 */          this.noteCurtain.setBackground(createNoteCurtainBackground());
/* 2091 */          this.noteCurtain.setVisibility(8);
/* 2092 */          this.contentHost.addView(this.noteCurtain, new FrameLayout.LayoutParams(-1, -1));
/* 2096 */          this.noteFadeOverlay = new ImageView(this);
/* 2097 */          this.noteFadeOverlay.setScaleType(ImageView.ScaleType.CENTER_CROP);
/* 2098 */          this.noteFadeOverlay.setBackgroundColor(this.darkMode ? Color.rgb(10, 10, 10) : -1);
/* 1959 */          this.noteFadeOverlay.setClickable(false);
/* 1959 */          this.noteFadeOverlay.setFocusable(false);
/* 2102 */          this.noteFadeOverlay.setVisibility(8);
/* 2103 */          this.contentHost.addView(this.noteFadeOverlay, new FrameLayout.LayoutParams(-1, -1));
                    this.nativeView = com.ruda.app.nativefeed.NativeFeedKt.createNativeComposeView(
                            this, this.nativeState,
                            new kotlin.jvm.functions.Function1<String, kotlin.Unit>() {
                                @Override
                                public kotlin.Unit invoke(String reason) {
                                    fallbackToWebMode(reason);
                                    return kotlin.Unit.INSTANCE;
                                }
                            },
                            new kotlin.jvm.functions.Function3<String, String, String, kotlin.Unit>() {
                                @Override
                                public kotlin.Unit invoke(String url, String name, String mime) {
                                    startNativeMediaDownload(url, name, mime);
                                    return kotlin.Unit.INSTANCE;
                                }
                            });
                    this.nativeView.setVisibility(View.GONE);
                    this.contentHost.addView(this.nativeView,
                            new FrameLayout.LayoutParams(-1, -1));
                    // 原生登录页：闸门期盖住官方登录页，动作回本类代填代点。
                    this.loginView = com.ruda.app.nativefeed.NativeLoginKt
                            .createNativeLoginComposeView(
                                    this, this.loginState,
                                    new kotlin.jvm.functions.Function1<String, kotlin.Unit>() {
                                        @Override
                                        public kotlin.Unit invoke(String phone) {
                                            nativeLoginSendCode(phone);
                                            return kotlin.Unit.INSTANCE;
                                        }
                                    },
                                    new kotlin.jvm.functions.Function2<String, String, kotlin.Unit>() {
                                        @Override
                                        public kotlin.Unit invoke(String phone, String code) {
                                            nativeLoginSubmit(phone, code);
                                            return kotlin.Unit.INSTANCE;
                                        }
                                    },
                                    new kotlin.jvm.functions.Function1<Boolean, kotlin.Unit>() {
                                        @Override
                                        public kotlin.Unit invoke(Boolean refresh) {
                                            nativeLoginCaptureQr(Boolean.TRUE.equals(refresh));
                                            return kotlin.Unit.INSTANCE;
                                        }
                                    },
                                    new kotlin.jvm.functions.Function0<kotlin.Unit>() {
                                        @Override
                                        public kotlin.Unit invoke() {
                                            openWebLoginFallback("手动切换");
                                            return kotlin.Unit.INSTANCE;
                                        }
                                    });
                    this.loginView.setVisibility(View.GONE);
                    this.loginView.setElevation(dp(24));
                    this.contentHost.addView(this.loginView,
                            new FrameLayout.LayoutParams(-1, -1));
/* 2106 */          updateSettingsBallVisibility();
/* 2107 */          updateNotificationBallVisibility();
                    updateNativeVisibility();
                }

/* 2110 */      private LinearLayout createLoadingOverlay() {
/* 2111 */          LinearLayout linearLayout = new LinearLayout(this);
/* 2112 */          linearLayout.setOrientation(BLOB_READY);
/* 2113 */          linearLayout.setGravity(17);
/* 2114 */          linearLayout.setBackgroundColor(-1);
/* 2115 */          linearLayout.setClickable(true);
/* 2117 */          ImageView imageView = new ImageView(this);
/* 2118 */          imageView.setImageResource(R.drawable.ic_launcher);
/* 2119 */          LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(dp(88), dp(88));
/* 2120 */          layoutParams.gravity = BLOB_READY;
/* 2121 */          layoutParams.bottomMargin = dp(20);
/* 2122 */          linearLayout.addView(imageView, layoutParams);
/* 2124 */          TextView textView = new TextView(this);
/* 2125 */          textView.setText("Ruda");
                    this.loadingBrandText = textView;
/* 2126 */          textView.setTextColor(this.brandColor);
/* 2127 */          textView.setTextSize(30.0f);
/* 2128 */          textView.setGravity(17);
/* 2112 */          textView.setTypeface(null, BLOB_READY);
/* 2130 */          linearLayout.addView(textView);
/* 2132 */          ProgressBar progressBar = new ProgressBar(this);
                    this.loadingProgressBar = progressBar;
/* 2133 */          progressBar.setIndeterminateTintList(ColorStateList.valueOf(this.brandColor));
/* 2134 */          LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dp(28), dp(28));
/* 2135 */          layoutParams2.topMargin = dp(24);
/* 2136 */          linearLayout.addView(progressBar, layoutParams2);
/* 2137 */          return linearLayout;
                }

/* 2140 */      private LinearLayout createErrorOverlay() {
/* 2141 */          LinearLayout linearLayout = new LinearLayout(this);
/* 2142 */          linearLayout.setOrientation(BLOB_READY);
/* 2143 */          linearLayout.setGravity(17);
/* 2144 */          linearLayout.setPadding(dp(32), dp(32), dp(32), dp(32));
/* 2145 */          linearLayout.setBackgroundColor(-1);
/* 2146 */          linearLayout.setVisibility(8);
/* 2147 */          linearLayout.setClickable(true);
/* 2149 */          TextView textView = new TextView(this);
/* 2150 */          this.errorTitleView = textView;
/* 2151 */          textView.setText("页面加载失败");
/* 2152 */          textView.setTextColor(Color.rgb(35, 35, 35));
/* 2153 */          textView.setTextSize(22.0f);
/* 2154 */          textView.setGravity(17);
/* 2142 */          textView.setTypeface(null, BLOB_READY);
/* 2156 */          linearLayout.addView(textView);
/* 2158 */          TextView textView2 = new TextView(this);
/* 2159 */          this.errorHintView = textView2;
/* 2160 */          textView2.setText("请检查网络连接后重试");
/* 2161 */          textView2.setTextColor(Color.rgb(130, 130, 130));
/* 2162 */          textView2.setTextSize(14.0f);
/* 2163 */          textView2.setGravity(17);
/* 2164 */          LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
/* 2167 */          layoutParams.topMargin = dp(10);
/* 2168 */          layoutParams.bottomMargin = dp(26);
/* 2169 */          linearLayout.addView(textView2, layoutParams);
/* 2171 */          Button button = new Button(this);
                    this.errorRetryButton = button;
/* 2172 */          button.setText("重新加载");
/* 2173 */          button.setTextColor(-1);
/* 2174 */          button.setTextSize(15.0f);
/* 2175 */          button.setAllCaps(false);
/* 2176 */          button.setMinWidth(dp(140));
/* 2168 */          button.setPadding(dp(26), dp(12), dp(26), dp(12));
/* 2178 */          button.setBackground(roundedBackground(this.brandColor, dp(24)));
/* 2179 */          button.setStateListAnimator(null);
/* 2180 */          button.setOnClickListener(new RetryClickListener());
/* 2181 */          linearLayout.addView(button);
/* 2182 */          return linearLayout;
                }

/* 2185 */      private GradientDrawable createNoteCurtainBackground() {
                    int[] iArr;
                    GradientDrawable.Orientation orientation = GradientDrawable.Orientation.LEFT_RIGHT;
/* 2188 */          if (this.darkMode) {
/* 2189 */              iArr = new int[]{Color.rgb(10, 10, 10), Color.rgb(24, 24, 24)};
                    } else {
/* 2190 */              iArr = new int[]{-1, Color.rgb(244, 244, 244)};
                    }
/* 2186 */          return new GradientDrawable(orientation, iArr);
                }

/* 2193 */      private GradientDrawable roundedBackground(int i, int i2) {
/* 2194 */          GradientDrawable gradientDrawable = new GradientDrawable();
/* 2195 */          gradientDrawable.setColor(i);
/* 2196 */          gradientDrawable.setCornerRadius(i2);
/* 2197 */          return gradientDrawable;
                }

/* 2198 */      final class AppWebViewClient extends WebViewClient {
/* 2199 */          AppWebViewClient() {
                    }

                    @Override // android.webkit.WebViewClient
/* 2205 */          public WebResourceResponse shouldInterceptRequest(WebView webView, WebResourceRequest webResourceRequest) {
                        String lowerCase;
                        try {
                            Uri url = webResourceRequest.getUrl();
/* 2207 */                  String string = url.toString();
                            /* 2.0.2 粗筛：js/css/图片等绝大多数请求在这里直接放行，
                               不做 toLowerCase 与多次 contains（一页 300+ 请求） */
                            if (!containsIgnoreCase(string, ".mp4")
                                    && !containsIgnoreCase(string, ".m4")
                                    && !containsIgnoreCase(string, ".mp3")
                                    && !containsIgnoreCase(string, ".m3u8")
                                    && !containsIgnoreCase(string, "audio")
                                    && !containsIgnoreCase(string, "video")
                                    && !containsIgnoreCase(string, "stream")) {
                                return super.shouldInterceptRequest(webView, webResourceRequest);
                            }
/* 2208 */                  String lowerCase2 = string.toLowerCase(Locale.ROOT);
/* 2209 */                  String host = url.getHost();
/* 2210 */                  if (host == null) {
/* 2211 */                      lowerCase = "";
                            } else {
/* 2212 */                      lowerCase = host.toLowerCase(Locale.ROOT);
                            }
/* 2213 */                  boolean z = lowerCase.contains("sns-video") || lowerCase.contains("video");
/* 2215 */                  boolean z2 = lowerCase2.contains(".m4a") || lowerCase2.contains(".mp3") || lowerCase2.contains("audio");
/* 2218 */                  boolean z3 = lowerCase2.contains(".mp4") || lowerCase2.contains(".m4s") || lowerCase2.contains(".m3u8") || lowerCase2.contains("/stream/");
/* 2223 */                  boolean zContainsKey = webResourceRequest.getRequestHeaders().containsKey("Range");
/* 2227 */                  if (!z2 && ((z || z3) && ((zContainsKey || z3) && !lowerCase2.contains(".m3u8")))) {
                        long captureAt = SystemClock.elapsedRealtime();
                        /* 2.0.2：同一媒体 30s 内只记一条日志（一部视频的分段请求会有几百条） */
                        boolean sameVideo = string.equals(MainActivity.this.lastVideoMediaUrl)
                                && captureAt - MainActivity.this.lastVideoMediaAt < 30000L;
/* 88 */                        MainActivity.this.lastVideoMediaUrl = string;
/* 88 */                        MainActivity.this.lastVideoMediaAt = captureAt;
                        if (!sameVideo) {
/* 2229 */                      AppLog.i("Media", "capture video url=" + AppLog.safeUrl(string) + " range=" + zContainsKey);
                        }
                            } else if (z2 && ((z || z3) && (zContainsKey || z3))) {
                        long captureAt2 = SystemClock.elapsedRealtime();
                        boolean sameAudio = string.equals(MainActivity.this.lastAudioMediaUrl)
                                && captureAt2 - MainActivity.this.lastAudioMediaAt < 30000L;
/* 88 */                        MainActivity.this.lastAudioMediaUrl = string;
/* 88 */                        MainActivity.this.lastAudioMediaAt = captureAt2;
                        if (!sameAudio) {
/* 2238 */                      AppLog.i("Media", "capture audio url=" + AppLog.safeUrl(string) + " range=" + zContainsKey);
                        }
                            }
                        } catch (Exception e) {
/* 2206 */                  AppLog.e("Media", "capture failed", e);
                        }
/* 2246 */              return super.shouldInterceptRequest(webView, webResourceRequest);
                    }

                    /** 2.0.2：零分配的忽略大小写包含判断（避免每个请求都建小写副本） */
                    private boolean containsIgnoreCase(String source, String needle) {
                        if (source == null || needle == null) {
                            return false;
                        }
                        int n = source.length();
                        int m = needle.length();
                        if (m == 0 || m > n) {
                            return false;
                        }
                        char first = Character.toLowerCase(needle.charAt(0));
                        for (int i = 0; i <= n - m; i++) {
                            if (Character.toLowerCase(source.charAt(i)) != first) {
                                continue;
                            }
                            int j = 1;
                            while (j < m && Character.toLowerCase(source.charAt(i + j))
                                    == Character.toLowerCase(needle.charAt(j))) {
                                j++;
                            }
                            if (j == m) {
                                return true;
                            }
                        }
                        return false;
                    }

                    @Override // android.webkit.WebViewClient
/* 2250 */          public boolean shouldOverrideUrlLoading(WebView webView, WebResourceRequest webResourceRequest) {
/* 88 */                return MainActivity.this.handleUri(webResourceRequest.getUrl());
                    }

                    @Override // android.webkit.WebViewClient
/* 2255 */          public boolean shouldOverrideUrlLoading(WebView webView, String str) {
/* 88 */                return MainActivity.this.handleUri(Uri.parse(str));
                    }

                    @Override // android.webkit.WebViewClient
/* 2260 */          public void onPageStarted(WebView webView, String str, Bitmap bitmap) {
/* 2261 */              super.onPageStarted(webView, str, bitmap);
                        MainActivity.this.injectBrandSkin(webView);
                        MainActivity.this.injectBottomBarAutoHide(webView);
                        MainActivity.this.applyCreatorDesktopMode(webView, str);
/* 88 */                MainActivity.this.currentMainUrl = str;
/* 88 */                MainActivity.this.currentVideoUrl = null;
/* 88 */                MainActivity.this.currentVideoName = null;
/* 88 */                MainActivity.this.lastVideoMediaUrl = null;
/* 88 */                MainActivity.this.lastVideoMediaAt = 0L;
/* 88 */                MainActivity.this.lastAudioMediaUrl = null;
/* 88 */                MainActivity.this.lastAudioMediaAt = 0L;
/* 88 */                MainActivity.this.updateFloatingBallForUrl(str);
                        MainActivity.this.updateBottomBarAutoHide(
                                MainActivity.this.isNoteDetailUrl(str));
/* 88 */                if (!MainActivity.this.upgradeHttpToHttps(webView, str)) {
/* 88 */                    MainActivity.this.clearPendingSpaNavigation();
/* 88 */                    MainActivity.this.topProgress.setIndeterminate(false);
/* 88 */                    MainActivity.this.mainFrameError = false;
/* 88 */                    MainActivity.this.updateSelectedTabFromUrl(str);
/* 88 */                    if (MainActivity.this.initialLoad) {
/* 88 */                        MainActivity.this.loadingOverlay.removeCallbacks(MainActivity.this.initialLoadingTimeout);
/* 88 */                        MainActivity.this.loadingOverlay.setVisibility(MainActivity.BLOB_PREPARING);
/* 88 */                        MainActivity.this.loadingOverlay.postDelayed(MainActivity.this.initialLoadingTimeout, 20000L);
                            }
/* 88 */                    MainActivity.this.topProgress.setVisibility(MainActivity.BLOB_PREPARING);
                        }
                    }

                    @Override // android.webkit.WebViewClient
/* 2285 */          public void onPageCommitVisible(WebView webView, String str) {
/* 2286 */              super.onPageCommitVisible(webView, str);
                        MainActivity.this.injectBrandSkin(webView);
                        MainActivity.this.injectBottomBarAutoHide(webView);
                        MainActivity.this.applyCreatorDesktopMode(webView, str);
                        /* 2.0.1：首屏已经画出来了，这时候再去检查更新，不和首屏抢网络 */
                        MainActivity.this.startDeferredUpdateCheck();
/* 88 */                if (!MainActivity.this.mainFrameError) {
/* 88 */                    MainActivity.this.loadingOverlay.removeCallbacks(MainActivity.this.initialLoadingTimeout);
/* 88 */                    MainActivity.this.initialLoad = false;
/* 88 */                    MainActivity.this.loadingOverlay.setVisibility(8);
                        }
                    }

                    @Override // android.webkit.WebViewClient
/* 2295 */          public void onPageFinished(WebView webView, String str) {
/* 2296 */              super.onPageFinished(webView, str);
/* 88 */                MainActivity.this.currentMainUrl = str;
/* 88 */                MainActivity.this.loadingOverlay.removeCallbacks(MainActivity.this.initialLoadingTimeout);
/* 88 */                MainActivity.this.topProgress.setVisibility(8);
/* 88 */                if (!MainActivity.this.mainFrameError) {
/* 88 */                    MainActivity.this.initialLoad = false;
/* 88 */                    MainActivity.this.loadingOverlay.setVisibility(8);
/* 88 */                    MainActivity.this.errorOverlay.setVisibility(8);
                        }
/* 88 */                MainActivity.this.injectMobileHelpers(webView);
/* 88 */                MainActivity.this.injectNoteDownloadGuard(webView);
/* 88 */                MainActivity.this.injectProfileNavigationGuard(webView);
/* 88 */                MainActivity.this.injectBrandSkin(webView);
/* 88 */                MainActivity.this.injectBottomBarAutoHide(webView);
                        MainActivity.this.applyCreatorDesktopMode(webView, str);
                        if (MainActivity.this.isCreatorUrl(str)) {
                            // SPA 渲染后可能重置 viewport，延迟补一次
                            webView.postDelayed(
                                    () -> MainActivity.this.applyCreatorDesktopMode(webView, str),
                                    900L);
                        }
/* 88 */                MainActivity.this.applyImmersiveMode(str);
                        /* 2.1.9：整页加载完成后再算一次通知球（登录页跳首页 / 消息页刷新） */
                        MainActivity.this.updateNotificationBallVisibility();
                        MainActivity.this.ensureLoginUi();
                    }

                    @Override // android.webkit.WebViewClient
/* 2310 */          public void onReceivedError(WebView webView, WebResourceRequest webResourceRequest, WebResourceError webResourceError) {
/* 2311 */              super.onReceivedError(webView, webResourceRequest, webResourceError);
/* 2312 */              if (webResourceRequest.isForMainFrame()) {
/* 2313 */                  AppLog.e("WebView", "main frame error code=" + (webResourceError == null ? "null" : Integer.valueOf(webResourceError.getErrorCode())) + " desc=" + ((Object) (webResourceError == null ? "" : webResourceError.getDescription())) + " url=" + AppLog.safeUrl(webResourceRequest.getUrl().toString()), null);
/* 88 */                    MainActivity.this.mainFrameError = true;
/* 88 */                    MainActivity.this.loadingOverlay.removeCallbacks(MainActivity.this.initialLoadingTimeout);
/* 88 */                    MainActivity.this.topProgress.setVisibility(8);
/* 88 */                    MainActivity.this.loadingOverlay.setVisibility(8);
/* 88 */                    MainActivity.this.errorOverlay.setVisibility(MainActivity.BLOB_PREPARING);
                        }
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2331 */      public boolean upgradeHttpToHttps(WebView webView, String str) {
                    String host;
/* 2337 */          if (str == null || !str.startsWith("http://") || (host = Uri.parse(str).getHost()) == null || !isInternalHost(host)) {
/* 2332 */              return false;
                    }
/* 2340 */          long jElapsedRealtime = SystemClock.elapsedRealtime();
/* 2341 */          if (str.equals(this.lastHttpUpgradeUrl) && jElapsedRealtime - this.lastHttpUpgradeAt < 5000) {
/* 2332 */              return false;
                    }
/* 2344 */          this.lastHttpUpgradeUrl = str;
/* 2345 */          this.lastHttpUpgradeAt = jElapsedRealtime;
/* 2346 */          webView.loadUrl("https://" + str.substring("http://".length()));
/* 2347 */          return true;
                }

/* 2348 */      final class AppDownloadListener implements DownloadListener {
/* 2349 */          AppDownloadListener() {
                    }

                    @Override // android.webkit.DownloadListener
/* 2357 */          public void onDownloadStart(String str, String str2, String str3, String str4, long j) {
/* 88 */                MainActivity.this.handleDownload(str, str2, str3, str4, j);
                    }
                }

/* 2360 */      final class RetryClickListener implements View.OnClickListener {
/* 2361 */          RetryClickListener() {
                    }

                    @Override // android.view.View.OnClickListener
/* 2364 */          public void onClick(View view) {
/* 2365 */              MainActivity mainActivity = MainActivity.this;
                        int i = MainActivity.BLOB_PREPARING;
/* 88 */                mainActivity.mainFrameError = false;
/* 88 */                MainActivity.this.errorOverlay.setVisibility(8);
/* 88 */                LinearLayout linearLayout = MainActivity.this.loadingOverlay;
/* 88 */                if (!MainActivity.this.initialLoad) {
                            i = 8;
                        }
                        linearLayout.setVisibility(i);
/* 88 */                if (MainActivity.this.webView.getUrl() == null) {
/* 88 */                    MainActivity.this.webView.loadUrl("https://www.xiaohongshu.com/explore");
                        } else {
/* 88 */                    MainActivity.this.webView.reload();
                        }
                    }
                }

/* 2374 */      final class AppChromeClient extends WebChromeClient {
/* 2375 */          AppChromeClient() {
                    }

                    @Override // android.webkit.WebChromeClient
/* 2378 */          public void onProgressChanged(WebView webView, int i) {
/* 2379 */              super.onProgressChanged(webView, i);
/* 88 */                boolean zIsIndeterminate = MainActivity.this.topProgress.isIndeterminate();
                        int i2 = MainActivity.BLOB_PREPARING;
                        if (zIsIndeterminate) {
/* 88 */                    MainActivity.this.topProgress.setIndeterminate(false);
                        }
/* 88 */                MainActivity.this.topProgress.setProgress(i);
/* 88 */                ProgressBar progressBar = MainActivity.this.topProgress;
                        if (i >= 100) {
                            i2 = 8;
                        }
                        progressBar.setVisibility(i2);
                    }

                    @Override // android.webkit.WebChromeClient
/* 2388 */          public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
/* 2389 */              if (consoleMessage != null && (consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR || consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.WARNING)) {
/* 2392 */                  AppLog.e("JS", consoleMessage.message() + " @ " + consoleMessage.sourceId() + ":" + consoleMessage.lineNumber(), null);
                        }
/* 2401 */              return super.onConsoleMessage(consoleMessage);
                    }

                    @Override // android.webkit.WebChromeClient
/* 2408 */          public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> valueCallback, WebChromeClient.FileChooserParams fileChooserParams) {
/* 88 */                if (MainActivity.this.filePathCallback != null) {
/* 88 */                    MainActivity.this.filePathCallback.onReceiveValue(null);
                        }
/* 88 */                MainActivity.this.discardCameraFile(false);
/* 88 */                MainActivity.this.filePathCallback = valueCallback;
/* 2415 */              Intent intentCreateIntent = fileChooserParams.createIntent();
/* 2416 */              intentCreateIntent.addCategory("android.intent.category.OPENABLE");
/* 2417 */              intentCreateIntent.putExtra("android.intent.extra.ALLOW_MULTIPLE", fileChooserParams.getMode() == MainActivity.BLOB_READY ? MainActivity.BLOB_READY : MainActivity.BLOB_PREPARING);
/* 88 */                MainActivity.this.applyAcceptedMimeTypes(intentCreateIntent, fileChooserParams.getAcceptTypes());
/* 2422 */              Intent intentCreateChooser = Intent.createChooser(intentCreateIntent, "选择文件");
/* 88 */                Intent intentCreateCameraIntent = MainActivity.this.createCameraIntent(fileChooserParams.getAcceptTypes());
/* 2424 */              if (intentCreateCameraIntent != null) {
/* 2425 */                  intentCreateChooser.putExtra("android.intent.extra.INITIAL_INTENTS", new Intent[]{intentCreateCameraIntent});
                        }
                        try {
/* 2429 */                  MainActivity.this.startActivityForResult(intentCreateChooser, MainActivity.REQ_FILE_CHOOSER);
                        } catch (ActivityNotFoundException e) {
/* 88 */                    MainActivity.this.filePathCallback = null;
/* 88 */                    MainActivity.this.discardCameraFile(false);
/* 2433 */                  valueCallback.onReceiveValue(null);
/* 2434 */                  Toast.makeText(MainActivity.this, "没有可用的文件选择器", MainActivity.BLOB_PREPARING).show();
                        }
                        return true;
                    }

                    @Override // android.webkit.WebChromeClient
/* 2440 */          public void onShowCustomView(View view, WebChromeClient.CustomViewCallback customViewCallback) {
/* 88 */                if (MainActivity.this.customView == null) {
/* 88 */                    MainActivity.this.customView = view;
/* 88 */                    MainActivity.this.customViewCallback = customViewCallback;
/* 88 */                    MainActivity.this.setMediaViewerActive(true);
/* 2449 */                  ((FrameLayout) MainActivity.this.getWindow().getDecorView()).addView(view, new FrameLayout.LayoutParams(-1, -1));
/* 2452 */                  MainActivity.this.getWindow().addFlags(128);
/* 2453 */                  MainActivity.this.getWindow().getDecorView().setSystemUiVisibility(5894);
/* 2460 */                  return;
                        }
/* 2442 */              customViewCallback.onCustomViewHidden();
                    }

                    @Override // android.webkit.WebChromeClient
/* 2463 */          public void onHideCustomView() {
/* 88 */                MainActivity.this.hideVideoView();
                    }

                    @Override // android.webkit.WebChromeClient
/* 2468 */          public void onPermissionRequest(PermissionRequest permissionRequest) {
/* 2469 */              permissionRequest.deny();
                    }

                    @Override // android.webkit.WebChromeClient
/* 2477 */          public boolean onCreateWindow(WebView webView, boolean z, boolean z2, Message message) {
/* 2478 */              if (message != null && (message.obj instanceof WebView.WebViewTransport)) {
/* 88 */                    if (MainActivity.this.popupWebView != null) {
/* 88 */                        MainActivity.this.closePopupWebView(MainActivity.this.popupWebView);
                            }
/* 2484 */                  WebView webView2 = new WebView(MainActivity.this);
/* 88 */                    MainActivity.this.popupWebView = webView2;
/* 2486 */                  webView2.setAlpha(0.0f);
/* 2487 */                  webView2.getSettings().setJavaScriptEnabled(true);
/* 2488 */                  webView2.getSettings().setDomStorageEnabled(true);
/* 2489 */                  webView2.getSettings().setUserAgentString(MainActivity.DESKTOP_USER_AGENT);
/* 2490 */                  webView2.setWebViewClient(new WebViewClient() { // from class: com.ruda.app.MainActivity.AppChromeClient.1
                                @Override // android.webkit.WebViewClient
/* 2494 */                      public boolean shouldOverrideUrlLoading(WebView webView3, WebResourceRequest webResourceRequest) {
/* 88 */                            MainActivity.this.handlePopupNavigation(webResourceRequest.getUrl(), webView3);
/* 2496 */                          return true;
                                }

                                @Override // android.webkit.WebViewClient
/* 2500 */                      public boolean shouldOverrideUrlLoading(WebView webView3, String str) {
/* 88 */                            MainActivity.this.handlePopupNavigation(Uri.parse(str), webView3);
/* 2502 */                          return true;
                                }

                                @Override // android.webkit.WebViewClient
/* 2509 */                      public void onPageStarted(WebView webView3, String str, Bitmap bitmap) {
/* 2510 */                          super.onPageStarted(webView3, str, bitmap);
/* 2511 */                          if (str != null && !"about:blank".equals(str)) {
/* 88 */                                MainActivity.this.handlePopupNavigation(Uri.parse(str), webView3);
                                    }
                                }
                            });
/* 88 */                    MainActivity.this.contentHost.addView(webView2, new FrameLayout.LayoutParams(MainActivity.this.dp(MainActivity.BLOB_READY), MainActivity.this.dp(MainActivity.BLOB_READY)));
/* 2519 */                  ((WebView.WebViewTransport) message.obj).setWebView(webView2);
/* 2520 */                  message.sendToTarget();
                            return true;
                        }
/* 2479 */              return false;
                    }

                    @Override // android.webkit.WebChromeClient
/* 2525 */          public void onCloseWindow(WebView webView) {
/* 88 */                if (webView == MainActivity.this.popupWebView) {
/* 88 */                    MainActivity.this.closePopupWebView(webView);
                        }
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2532 */      public void handlePopupNavigation(Uri uri, WebView webView) {
                    String scheme;
/* 2533 */          if (uri == null || (scheme = uri.getScheme()) == null || "about".equalsIgnoreCase(scheme)) {
/* 2538 */              return;
                    }
                    if (isAgreementUrl(uri)) {
                        closePopupWebView(webView);
                        return;
                    }
/* 2540 */          closePopupWebView(webView);
/* 2541 */          String host = uri.getHost();
                    if (host != null && isInternalHost(host)
                            && this.webView != null
                            && ("http".equalsIgnoreCase(scheme)
                                || "https".equalsIgnoreCase(scheme))) {
                        this.webView.loadUrl(uri.toString());
                        return;
                    }
/* 2542 */          boolean z = host == null || !isInternalHost(host);
/* 2543 */          String url = this.webView == null ? null : this.webView.getUrl();
/* 2544 */          String path = url == null ? "" : Uri.parse(url).getPath();
/* 2545 */          boolean z2 = path == null || !path.startsWith("/user/profile/");
/* 2546 */          String path2 = uri.getPath();
/* 2547 */          boolean z3 = path2 == null || !path2.startsWith("/chat");
/* 2548 */          if (z) {
                        if (!z2 || z3) {
/* 2550 */                  if (("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) && this.webView != null) {
/* 2552 */                      this.webView.loadUrl(uri.toString());
                            }
                        }
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2558 */      public void closePopupWebView(WebView webView) {
/* 2559 */          if (webView == null) {
/* 2560 */              return;
                    }
/* 2562 */          if (this.popupWebView == webView) {
/* 2563 */              this.popupWebView = null;
                    }
/* 2565 */          webView.stopLoading();
/* 2566 */          webView.setWebViewClient(null);
/* 2567 */          if (webView.getParent() instanceof ViewGroup) {
/* 2568 */              ((ViewGroup) webView.getParent()).removeView(webView);
                    }
/* 2570 */          webView.post(new PopupDestroyRunnable(webView));
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2573 */      public void hideVideoView() {
/* 2574 */          if (this.customView == null) {
/* 2575 */              return;
                    }
/* 2578 */          ((FrameLayout) getWindow().getDecorView()).removeView(this.customView);
/* 2579 */          this.customView = null;
/* 2580 */          getWindow().clearFlags(128);
/* 2581 */          setMediaViewerActive(false);
/* 2582 */          applySystemBars();
/* 2583 */          if (this.customViewCallback != null) {
/* 2584 */              this.customViewCallback.onCustomViewHidden();
/* 2585 */              this.customViewCallback = null;
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2589 */      public void applyAcceptedMimeTypes(Intent intent, String[] strArr) {
                    if (strArr == null || strArr.length == 0) {
/* 2591 */              intent.setType("*/*");
/* 2592 */              return;
                    }
/* 2594 */          ArrayList arrayList = new ArrayList();
/* 2595 */          int length = strArr.length;
                    for (int i = BLOB_PREPARING; i < length; i += BLOB_READY) {
/* 2596 */              String strNormalizeMimeType = normalizeMimeType(strArr[i]);
/* 2597 */              if (strNormalizeMimeType != null && !arrayList.contains(strNormalizeMimeType)) {
/* 2598 */                  arrayList.add(strNormalizeMimeType);
                        }
                    }
/* 2601 */          if (arrayList.isEmpty()) {
/* 2602 */              intent.setType("*/*");
                    } else if (arrayList.size() == BLOB_READY) {
/* 2604 */              intent.setType((String) arrayList.get(BLOB_PREPARING));
                    } else {
/* 2606 */              intent.setType("*/*");
/* 2607 */              intent.putExtra("android.intent.extra.MIME_TYPES", (String[]) arrayList.toArray(new String[BLOB_PREPARING]));
                    }
                }

                /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
                /* JADX WARN: Code duplicated, block: B:47:0x0099  */
/* 2611 */      private String normalizeMimeType(String str) {
                    if (str == null) {
/* 2612 */              return null;
                    }
/* 2615 */          String lowerCase = str.trim().toLowerCase(Locale.ROOT);
/* 2616 */          if (lowerCase.isEmpty()) {
/* 2612 */              return null;
                    }
/* 2619 */          if (lowerCase.contains("/")) {
/* 2620 */              return lowerCase;
                    }
/* 2622 */          if (lowerCase.startsWith(".")) {
                        lowerCase = lowerCase.substring(BLOB_READY);
                    }
                    switch (lowerCase) {
                        case "jpg":
                        case "jpeg":
/* 2626 */                  return "image/jpeg";
                        case "png":
/* 2628 */                  return "image/png";
                        case "gif":
/* 2630 */                  return "image/gif";
                        case "webp":
/* 2632 */                  return "image/webp";
                        case "heic":
                        case "heif":
/* 2635 */                  return "image/heic";
                        case "mp4":
/* 2637 */                  return "video/mp4";
                        case "mov":
/* 2639 */                  return "video/quicktime";
                        case "pdf":
/* 2641 */                  return "application/pdf";
                        default:
/* 2612 */                  return null;
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2647 */      public Intent createCameraIntent(String[] strArr) {
                    boolean z = true;
                    if (strArr != null && strArr.length > 0) {
/* 2651 */              int length = strArr.length;
/* 2649 */              int i = BLOB_PREPARING;
                        while (true) {
                            if (i >= length) {
/* 2649 */                      z = false;
                                break;
                            }
/* 2652 */                  String strNormalizeMimeType = normalizeMimeType(strArr[i]);
/* 2653 */                  if (strNormalizeMimeType != null && strNormalizeMimeType.startsWith("image/")) {
                                break;
                            }
/* 2651 */                  i += BLOB_READY;
                        }
                    }
                    if (!z) {
/* 2659 */              return null;
                    }
/* 2663 */          Intent intent = new Intent("android.media.action.IMAGE_CAPTURE");
/* 2664 */          if (intent.resolveActivity(getPackageManager()) == null) {
/* 2659 */              return null;
                    }
                    try {
/* 2669 */              ContentValues contentValues = new ContentValues();
/* 2670 */              contentValues.put("_display_name", "ruda_" + System.currentTimeMillis() + ".jpg");
/* 2673 */              contentValues.put("mime_type", "image/jpeg");
/* 2674 */              if (Build.VERSION.SDK_INT >= 29) {
/* 2675 */                  contentValues.put("relative_path", Environment.DIRECTORY_PICTURES + "/RUDAWeb");
                        }
/* 2679 */              this.cameraOutputUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues);
/* 2682 */              if (this.cameraOutputUri == null) {
/* 2659 */                  return null;
                        }
/* 2685 */              intent.putExtra("output", this.cameraOutputUri);
/* 2686 */              intent.addFlags(3);
/* 2688 */              return intent;
                    } catch (Exception e) {
/* 2690 */              discardCameraFile(false);
/* 2659 */              return null;
                    }
                }

                @Override // android.app.Activity
/* 2696 */      protected void onActivityResult(int i, int i2, Intent intent) {
/* 2697 */          super.onActivityResult(i, i2, intent);
/* 2698 */          if (i != REQ_FILE_CHOOSER) {
/* 2699 */              return;
                    }
/* 2701 */          ValueCallback<Uri[]> valueCallback = this.filePathCallback;
/* 2702 */          Uri[] uriArr = null;
/* 2702 */          this.filePathCallback = null;
                    if (valueCallback == null) {
/* 2704 */              discardCameraFile(false);
/* 2705 */              return;
                    }
/* 2709 */          if (i2 == -1) {
                        if (intent != null) {
/* 2711 */                  ClipData clipData = intent.getClipData();
/* 2712 */                  if (clipData != null) {
/* 2713 */                      Uri[] uriArr2 = new Uri[clipData.getItemCount()];
                                for (int i3 = BLOB_PREPARING; i3 < clipData.getItemCount(); i3 += BLOB_READY) {
/* 2715 */                          uriArr2[i3] = clipData.getItemAt(i3).getUri();
                                }
                                uriArr = uriArr2;
                            } else if (intent.getData() != null) {
/* 2718 */                      uriArr = new Uri[]{intent.getData()};
                            }
                        }
/* 2721 */              if ((uriArr == null || uriArr.length == 0) && this.cameraOutputUri != null) {
/* 2722 */                  uriArr = new Uri[]{this.cameraOutputUri};
                        }
                    }
/* 2726 */          discardCameraFile(containsUri(uriArr, this.cameraOutputUri));
/* 2727 */          valueCallback.onReceiveValue(uriArr);
                }

/* 2730 */      private boolean containsUri(Uri[] uriArr, Uri uri) {
                    if (uriArr == null || uri == null) {
/* 2731 */              return false;
                    }
/* 2734 */          int length = uriArr.length;
                    for (int i = BLOB_PREPARING; i < length; i += BLOB_READY) {
/* 2735 */              if (uri.equals(uriArr[i])) {
/* 2736 */                  return true;
                        }
                    }
/* 2731 */          return false;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2742 */      public void discardCameraFile(boolean z) {
/* 2743 */          if (this.cameraOutputUri == null) {
/* 2744 */              return;
                    }
                    if (!z) {
                        try {
/* 2746 */                  getContentResolver().delete(this.cameraOutputUri, null, null);
                        } catch (Exception e) {
                        }
                    }
/* 2752 */          this.cameraOutputUri = null;
                }

                /* JADX INFO: Access modifiers changed from: private */
                /* 原生登录闸门期（未切网页兜底）拦截协议页导航：
                   JS 代点/误触把垫底页带进《用户协议》后，一旦切网页
                   兜底用户就落在协议页。只拦协议类地址，登录跳转不受影响。 */
                private boolean isAgreementUrl(Uri uri) {
                    if (!this.loginGateActive || this.webLoginFallback
                            || uri == null) {
                        return false;
                    }
                    String host = uri.getHost();
                    String path = uri.getPath();
                    String all = ((host == null ? "" : host) + " "
                            + (path == null ? "" : path))
                            .toLowerCase(Locale.ROOT);
                    boolean hit = all.contains("agree")
                            || all.contains("protocol")
                            || all.contains("privacy")
                            || all.contains("terms")
                            || all.contains("policy");
                    if (hit) {
                        AppLog.i("Login", "block agreement nav: "
                                + AppLog.safeUrl(uri.toString()));
                    }
                    return hit;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2755 */      public boolean handleUri(Uri uri) {
                    String scheme;
                    String host;
                    String host2;
/* 2760 */          if (uri == null || (scheme = uri.getScheme()) == null) {
/* 2756 */              return false;
                    }
/* 2763 */          if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                        if (isAgreementUrl(uri)) {
                            return true;
                        }
/* 2764 */              String host3 = uri.getHost();
                        return host3 == null || !isInternalHost(host3);
                    }
/* 2770 */          if ("about".equalsIgnoreCase(scheme) || "data".equalsIgnoreCase(scheme) || "blob".equalsIgnoreCase(scheme) || "javascript".equalsIgnoreCase(scheme)) {
/* 2756 */              return false;
                    }
/* 2776 */          if ("xhsdiscover".equalsIgnoreCase(scheme) || "xhsapp".equalsIgnoreCase(scheme) || "xiaohongshu".equalsIgnoreCase(scheme) || !"intent".equalsIgnoreCase(scheme)) {
                        return true;
                    }
                    try {
/* 2783 */              Intent uri2 = Intent.parseUri(uri.toString(), BLOB_READY);
/* 2784 */              Uri data = uri2.getData();
/* 2785 */              if (data != null && (("http".equalsIgnoreCase(data.getScheme()) || "https".equalsIgnoreCase(data.getScheme())) && (host2 = data.getHost()) != null && isInternalHost(host2))) {
/* 2790 */                  this.webView.loadUrl(data.toString());
                            return true;
                        }
/* 2794 */              String stringExtra = uri2.getStringExtra("browser_fallback_url");
/* 2795 */              if (stringExtra != null && (host = Uri.parse(stringExtra).getHost()) != null && isInternalHost(host)) {
/* 2799 */                  this.webView.loadUrl(stringExtra);
                            return true;
                        }
/* 2803 */              String str = uri2.getPackage();
/* 2804 */              if (str != null && !str.startsWith("com.xingin.ruda")) {
/* 2806 */                  str.contains("xiaohongshu");
                        }
                        return true;
                    } catch (Exception e) {
                    }
                    return true;
                }

/* 2816 */      private boolean isInternalHost(String str) {
/* 2817 */          String lowerCase = str.toLowerCase(Locale.ROOT);
                    return lowerCase.equals("xiaohongshu.com")
                            || lowerCase.endsWith(".xiaohongshu.com")
                            || lowerCase.equals("xhslink.com")
                            || lowerCase.endsWith(".xhslink.com")
                            || lowerCase.equals("xhslink.cn")
                            || lowerCase.endsWith(".xhslink.cn");
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2829 */      public void handleDownload(String str, String str2, String str3, String str4, long j) {
/* 2830 */          if (str == null || str.isEmpty()) {
/* 2831 */              return;
                    }
/* 2833 */          AppLog.i("Download", "request url=" + AppLog.safeUrl(str) + " mime=" + str4 + " length=" + j);
/* 2838 */          String strGuessFileName = URLUtil.guessFileName(str, str3, str4);
/* 2840 */          if (str.startsWith("blob:") || str.startsWith("data:")) {
/* 2842 */              startBlobTransferFromPage(str, strGuessFileName, str4);
                    } else if (isMediaDownload(str, str4)) {
/* 2846 */              startNativeMediaDownload(str, strGuessFileName, str4);
                    } else {
/* 2852 */              enqueueDownload(new DownloadRequest(str, str2, str3, str4, j));
                    }
                }

/* 2855 */      private void enqueueDownload(DownloadRequest downloadRequest) {
/* 2856 */          if (Build.VERSION.SDK_INT < 29 && checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") != 0) {
/* 2859 */              this.pendingDownload = downloadRequest;
/* 2860 */              requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, REQ_STORAGE);
                    } else {
/* 2865 */              startDownload(downloadRequest);
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2868 */      public void enqueueMediaFallback(String str, String str2, String str3) {
                    String url;
/* 2869 */          if (this.webView == null || str == null || (url = this.webView.getUrl()) == null) {
/* 2874 */              return;
                    }
/* 2876 */          Uri uri = Uri.parse(url);
/* 2877 */          if (uri.getHost() == null || !isInternalHost(uri.getHost())) {
/* 2879 */              return;
                    }
/* 2881 */          if (!str.startsWith("http://") && !str.startsWith("https://")) {
/* 2882 */              return;
                    }
/* 2884 */          enqueueDownload(new DownloadRequest(str, null, null, str3, -1L, str2));
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2896 */      public void startNativeMediaDownload(String str, String str2, String str3) {
                    String url;
/* 2897 */          if (this.webView == null || (url = this.webView.getUrl()) == null) {
/* 2902 */              return;
                    }
/* 2904 */          String strResolveDownloadMime = resolveDownloadMime(str3, str2);
/* 2905 */          String strSanitizeDownloadName = sanitizeDownloadName(str2, strResolveDownloadMime);
/* 2906 */          String userAgentString = this.webView.getSettings().getUserAgentString();
/* 2907 */          String cookie = CookieManager.getInstance().getCookie(str);
/* 2908 */          AppLog.i("Download", "native start url=" + AppLog.safeUrl(str) + " file=" + strSanitizeDownloadName + " mime=" + strResolveDownloadMime + " cookie=" + ((cookie == null || cookie.isEmpty()) ? false : true));
                    /* 2.0.2：Activity 销毁后线程池已关闭，JS 迟到回调再提交要静默丢弃 */
                    try {
/* 2915 */              this.downloadExecutor.execute(new NativeMediaDownloadTask(str, strSanitizeDownloadName, strResolveDownloadMime, url, userAgentString, cookie, DownloadStore.create(strSanitizeDownloadName, strResolveDownloadMime)));
                    } catch (java.util.concurrent.RejectedExecutionException ignored) {
                        AppLog.e("Download", "executor rejected (activity destroyed)", null);
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 2929 */      public void startMuxedMediaDownload(String str, String str2, String str3, String str4) {
                    String url;
/* 2930 */          if (this.webView == null || (url = this.webView.getUrl()) == null) {
/* 2935 */              return;
                    }
/* 2937 */          String strResolveDownloadMime = resolveDownloadMime(str4, str3);
/* 2938 */          String strSanitizeDownloadName = sanitizeDownloadName(str3, strResolveDownloadMime);
/* 2939 */          String userAgentString = this.webView.getSettings().getUserAgentString();
/* 2940 */          String cookie = CookieManager.getInstance().getCookie(str);
/* 2941 */          String cookie2 = CookieManager.getInstance().getCookie(str2);
/* 2942 */          AppLog.i("Download", "muxed start video=" + AppLog.safeUrl(str) + " audio=" + AppLog.safeUrl(str2) + " file=" + strSanitizeDownloadName);
                    try {
/* 2948 */              this.downloadExecutor.execute(new MuxedMediaDownloadTask(str, str2, strSanitizeDownloadName, strResolveDownloadMime, url, userAgentString, cookie, cookie2, DownloadStore.create(strSanitizeDownloadName, strResolveDownloadMime)));
                    } catch (java.util.concurrent.RejectedExecutionException ignored) {
                        AppLog.e("Download", "executor rejected (activity destroyed)", null);
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
                /* JADX WARN: Code duplicated, block: B:108:? A[RETURN, SYNTHETIC] */
                /* JADX WARN: Code duplicated, block: B:109:? A[SYNTHETIC] */
                /* JADX WARN: Code duplicated, block: B:70:0x0188  */
                /* JADX WARN: Code duplicated, block: B:86:0x01dd  */
                /* JADX WARN: Code duplicated, block: B:88:0x0179 A[EXC_TOP_SPLITTER, SYNTHETIC] */
                /* JADX WARN: Code duplicated, block: B:93:0x01d6 A[EXC_TOP_SPLITTER, SYNTHETIC] */
                /* JADX WARN: Code duplicated, block: B:98:0x01c5 A[EXC_TOP_SPLITTER, SYNTHETIC] */
/* 2967 */      public void performHttpDownload(String str, String str2, String str3, String str4,
                        String str5, String str6, DownloadStore.Item item) {
                    // 无水印变换地址个别形态会 404（ci 拼图/处理后缀失效），
                    // 依次试原地址、剥 query、ci 限宽版，全失败才报最后一个错。
                    java.util.List<String> candidates = downloadUrlCandidates(str);
                    Exception lastError = null;
                    for (int i = 0; i < candidates.size(); i++) {
                        try {
                            performHttpDownloadOnce(candidates.get(i), str2, str3, str4, str5, str6, item);
                            return;
                        } catch (Exception e) {
                            lastError = e;
                            AppLog.e("Download", "native attempt " + (i + 1) + "/" + candidates.size()
                                    + " failed file=" + str2 + " error=" + e.getMessage(), null);
                        }
                    }
                    String message = lastError == null ? null : lastError.getMessage();
                    if (message == null || message.isEmpty()) {
                        message = "网络请求失败";
                    }
                    DownloadStore.failed(item, message);
                    AppLog.e("Download", "native failed file=" + str2 + " error=" + message, lastError);
                    Haptics.play(this, Haptics.FAIL);
                    showToast("下载失败：" + message);
                }

                // 下载候选链：图片先试无水印原图形态（ci w/0、sns-img 原图域、
                // ci 裸文件、ci 限宽），全灭回退传入的原 URL（显示能加载的
                // 那条），不再只传变换地址导致 ci 失效整单 404。
                // fileId 可能带 notes_pre_post/、spectrum/ 前缀，斜杠须保留，
                // 只取尾段拼 ci 必 404；sns-webpic 只剥日期与签名两段。
                // 视频等非图片域不变换，原地址单候选（带 query 剥离垫底）。
                private java.util.List<String> downloadUrlCandidates(String url) {
                    java.util.List<String> list = new java.util.ArrayList<>();
                    if (url == null || url.isEmpty()) {
                        return list;
                    }
                    String noQuery = url;
                    int q = url.indexOf('?');
                    if (q > 0) {
                        noQuery = url.substring(0, q);
                    }
                    String fileId = null;
                    if (url.contains("sns-webpic") && url.contains("xhscdn.com/")) {
                        String path = noQuery.substring(noQuery.indexOf("xhscdn.com/") + 11);
                        int bang = path.indexOf('!');
                        if (bang >= 0) {
                            path = path.substring(0, bang);
                        }
                        String[] seg = path.split("/");
                        java.util.List<String> parts = new java.util.ArrayList<>();
                        for (String s : seg) {
                            if (!s.isEmpty()) {
                                parts.add(s);
                            }
                        }
                        if (parts.size() >= 3 && parts.get(0).matches("\\d+")
                                && parts.get(1).matches("[0-9a-fA-F]{16,}")) {
                            parts = parts.subList(2, parts.size());
                        }
                        if (!parts.isEmpty()) {
                            fileId = String.join("/", parts);
                        }
                    } else if (url.contains("ci.xiaohongshu.com/")) {
                        fileId = noQuery.substring(
                                noQuery.indexOf("ci.xiaohongshu.com/") + 19);
                        int bang = fileId.indexOf('!');
                        if (bang >= 0) {
                            fileId = fileId.substring(0, bang);
                        }
                        if (fileId.isEmpty()) {
                            fileId = null;
                        }
                    }
                    if (fileId != null) {
                        addCandidate(list, "https://ci.xiaohongshu.com/" + fileId
                                + "?imageView2/2/w/0/format/jpg");
                        addCandidate(list, "https://sns-img-bd.xhscdn.com/" + fileId
                                + "?imageView2/2/w/0/format/jpg");
                        addCandidate(list, "https://ci.xiaohongshu.com/" + fileId);
                        addCandidate(list, "https://sns-img-hw.xhscdn.com/" + fileId
                                + "?imageView2/2/w/0/format/jpg");
                        addCandidate(list, "https://ci.xiaohongshu.com/" + fileId
                                + "?imageView2/2/w/1440/format/jpg");
                    }
                    addCandidate(list, url);
                    if (url.contains("xhscdn.com/") && q > 0) {
                        addCandidate(list, noQuery);
                    }
                    return list;
                }

                private void addCandidate(java.util.List<String> list, String candidate) {
                    if (candidate != null && !candidate.isEmpty() && !list.contains(candidate)) {
                        list.add(candidate);
                    }
                }

                private void performHttpDownloadOnce(String str, String str2, String str3, String str4,
                        String str5, String str6, DownloadStore.Item item) throws Exception {
                    HttpURLConnection connection = null;
                    DownloadOutput output = null;
                    try {
                        connection = (HttpURLConnection) new URL(str).openConnection();
                        connection.setInstanceFollowRedirects(true);
                        connection.setConnectTimeout(30000);
                        connection.setReadTimeout(30000);
                        connection.setRequestProperty("User-Agent", str5);
                        connection.setRequestProperty("Accept",
                                "image/avif,image/webp,image/apng,image/*,video/*,*/*;q=0.8");
                        if (str4 != null) {
                            connection.setRequestProperty("Referer", str4);
                        }
                        if (str6 != null && !str6.isEmpty()) {
                            connection.setRequestProperty("Cookie", str6);
                        }
                        connection.connect();
                        int responseCode = connection.getResponseCode();
                        AppLog.i("Download", "native response code=" + responseCode
                                + " type=" + connection.getContentType()
                                + " length=" + connection.getContentLengthLong()
                                + " url=" + AppLog.safeUrl(str));
                        if (responseCode < 200 || responseCode >= 300) {
                            throw new IllegalStateException("HTTP " + responseCode);
                        }
                        String contentType = connection.getContentType();
                        if (contentType != null
                                && contentType.toLowerCase(Locale.ROOT).startsWith("text/html")) {
                            throw new IllegalStateException("链接不是可下载的媒体文件");
                        }
                        long total = connection.getContentLengthLong();
                        output = openDownloadOutput(str2, str3);
                        long bytes = 0;
                        long lastUpdate = 0;
                        try (InputStream input = connection.getInputStream()) {
                            byte[] buffer = new byte[16384];
                            int count;
                            while ((count = input.read(buffer)) != -1) {
                                output.outputStream.write(buffer, 0, count);
                                bytes += count;
                                long now = SystemClock.elapsedRealtime();
                                if (now - lastUpdate > 200) {
                                    DownloadStore.update(item, bytes, total);
                                    lastUpdate = now;
                                }
                            }
                        }
                        if (bytes <= 0) {
                            throw new IllegalStateException("下载内容为空");
                        }
                        DownloadOutput completed = output;
                        completeDownloadOutput(completed);
                        output = null;
                        DownloadStore.update(item, bytes, bytes);
                        DownloadStore.success(item, completed.mediaUri, completed.file);
                        AppLog.i("Download", "native success file=" + str2 + " bytes=" + bytes);
                        Haptics.play(this, Haptics.DONE);
                        showToast("已保存到 下载/ruda：" + str2);
                    } catch (Exception e) {
                        if (output != null) {
                            deleteDownloadOutput(output);
                        }
                        throw e;
                    } finally {
                        if (connection != null) {
                            connection.disconnect();
                        }
                    }
                }

                /* JADX WARN: Code duplicated, block: B:89:0x0155 A[EXC_TOP_SPLITTER, SYNTHETIC] */
/* 3061 */      public File downloadTempMedia(String str, String str2, String str3, String str4,
                        String str5, String str6, DownloadStore.Item item, long j) throws Exception {
                    File tempFile = File.createTempFile(str2, str3, getCacheDir());
                    HttpURLConnection connection = null;
                    try {
                        connection = (HttpURLConnection) new URL(str).openConnection();
                        connection.setInstanceFollowRedirects(true);
                        connection.setConnectTimeout(30000);
                        connection.setReadTimeout(30000);
                        connection.setRequestProperty("User-Agent", str5);
                        connection.setRequestProperty("Accept",
                                "video/*,audio/*,application/octet-stream,*/*;q=0.8");
                        if (str4 != null) {
                            connection.setRequestProperty("Referer", str4);
                        }
                        if (str6 != null && !str6.isEmpty()) {
                            connection.setRequestProperty("Cookie", str6);
                        }
                        connection.connect();
                        int responseCode = connection.getResponseCode();
                        String contentType = connection.getContentType();
                        AppLog.i("Download", "temp response code=" + responseCode
                                + " type=" + contentType
                                + " length=" + connection.getContentLengthLong()
                                + " url=" + AppLog.safeUrl(str));
                        if (responseCode < 200 || responseCode >= 300) {
                            throw new IllegalStateException("HTTP " + responseCode);
                        }
                        if (contentType != null
                                && contentType.toLowerCase(Locale.ROOT).startsWith("text/html")) {
                            throw new IllegalStateException("链接不是可下载的媒体文件");
                        }
                        long bytes = 0;
                        long lastUpdate = 0;
                        try (InputStream input = connection.getInputStream();
                             FileOutputStream output = new FileOutputStream(tempFile)) {
                            byte[] buffer = new byte[32768];
                            int count;
                            while ((count = input.read(buffer)) != -1) {
                                output.write(buffer, 0, count);
                                bytes += count;
                                long now = SystemClock.elapsedRealtime();
                                if (now - lastUpdate > 200) {
                                    DownloadStore.update(item, j + bytes, -1L);
                                    lastUpdate = now;
                                }
                            }
                            output.flush();
                        }
                        if (bytes <= 0) {
                            throw new IllegalStateException("下载内容为空");
                        }
                        return tempFile;
                    } catch (Exception e) {
                        tempFile.delete();
                        throw e;
                    } finally {
                        if (connection != null) {
                            connection.disconnect();
                        }
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3143 */      public void saveTempMediaToDownloads(File file, String str, String str2,
                        DownloadStore.Item item) throws Exception {
                    DownloadOutput output = openDownloadOutput(str, str2);
                    boolean completed = false;
                    try {
                        long bytes = 0;
                        long lastUpdate = 0;
                        try (FileInputStream input = new FileInputStream(file)) {
                            byte[] buffer = new byte[16384];
                            int count;
                            while ((count = input.read(buffer)) != -1) {
                                output.outputStream.write(buffer, 0, count);
                                bytes += count;
                                long now = SystemClock.elapsedRealtime();
                                if (now - lastUpdate > 200) {
                                    DownloadStore.update(item, bytes, file.length());
                                    lastUpdate = now;
                                }
                            }
                        }
                        if (bytes <= 0) {
                            throw new IllegalStateException("下载内容为空");
                        }
                        completeDownloadOutput(output);
                        completed = true;
                        DownloadStore.update(item, bytes, bytes);
                        DownloadStore.success(item, output.mediaUri, output.file);
                    } finally {
                        if (!completed) {
                            deleteDownloadOutput(output);
                        }
                    }
                }
                /* JADX INFO: Access modifiers changed from: private */
/* 3179 */      public boolean hasMediaTrack(File file, String str) {
/* 3180 */          MediaExtractor mediaExtractor = new MediaExtractor();
                    try {
                        mediaExtractor.setDataSource(file.getAbsolutePath());
/* 3183 */              return findTrack(mediaExtractor, str) >= 0;
                    } catch (Exception e) {
/* 3185 */              AppLog.e("Download", "inspect track failed=" + file.getName(), e);
/* 3182 */              return false;
                    } finally {
/* 3188 */              mediaExtractor.release();
                    }
                }

/* 3192 */      private int findTrack(MediaExtractor mediaExtractor, String str) {
                    for (int i = BLOB_PREPARING; i < mediaExtractor.getTrackCount(); i += BLOB_READY) {
/* 3195 */              String string = mediaExtractor.getTrackFormat(i).getString("mime");
/* 3196 */              if (string != null && string.startsWith(str)) {
/* 3197 */                  return i;
                        }
                    }
/* 3200 */          return -1;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3206 */      public void muxVideoAndAudio(File file, File file2, File file3) throws Exception {
                    MediaExtractor videoExtractor = new MediaExtractor();
                    MediaExtractor audioExtractor = new MediaExtractor();
                    MediaMuxer muxer = null;
                    boolean started = false;
                    try {
                        videoExtractor.setDataSource(file.getAbsolutePath());
                        audioExtractor.setDataSource(file2.getAbsolutePath());
                        int videoTrack = findTrack(videoExtractor, "video/");
                        int audioTrack = findTrack(audioExtractor, "audio/");
                        if (videoTrack < 0) {
/* 3217 */                  throw new IllegalStateException("视频文件没有画面轨");
                        }
                        if (audioTrack < 0) {
/* 3220 */                  throw new IllegalStateException("音频文件没有声音轨");
                        }
                        videoExtractor.selectTrack(videoTrack);
                        audioExtractor.selectTrack(audioTrack);
                        MediaFormat videoFormat = videoExtractor.getTrackFormat(videoTrack);
                        MediaFormat audioFormat = audioExtractor.getTrackFormat(audioTrack);
                        muxer = new MediaMuxer(file3.getAbsolutePath(),
                                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                        int videoOutputTrack = muxer.addTrack(videoFormat);
                        int audioOutputTrack = muxer.addTrack(audioFormat);
                        try {
                            int rotation = videoFormat.getInteger("rotation-degrees");
                            if (rotation != 0) {
                                muxer.setOrientationHint(rotation);
                            }
                        } catch (Exception ignored) {
                        }
                        muxer.start();
                        started = true;
                        MuxTrackReader videoReader = new MuxTrackReader(videoExtractor, videoFormat);
                        MuxTrackReader audioReader = new MuxTrackReader(audioExtractor, audioFormat);
                        videoReader.readNext();
                        audioReader.readNext();
                        for (int written = 0; written < 2000000; written++) {
                            if (!videoReader.hasSample && !audioReader.hasSample) {
                                break;
                            }
                            if (videoReader.hasSample && (!audioReader.hasSample
                                    || videoReader.info.presentationTimeUs
                                    <= audioReader.info.presentationTimeUs)) {
                                muxer.writeSampleData(videoOutputTrack,
                                        videoReader.buffer, videoReader.info);
                                videoReader.advance();
                            } else {
                                muxer.writeSampleData(audioOutputTrack,
                                        audioReader.buffer, audioReader.info);
                                audioReader.advance();
                            }
                        }
                        muxer.stop();
                        started = false;
                    } finally {
                        if (started) {
                            try {
                                muxer.stop();
                            } catch (Exception ignored) {
                            }
                        }
                        if (muxer != null) {
                            try {
                                muxer.release();
                            } catch (Exception ignored) {
                            }
                        }
                        videoExtractor.release();
                        audioExtractor.release();
                    }
                }
                /* JADX INFO: Access modifiers changed from: private */
/* 3288 */      public DownloadOutput openDownloadOutput(String str, String str2) throws Exception {
/* 3289 */          DownloadOutput downloadOutput = new DownloadOutput();
/* 3290 */          if (Build.VERSION.SDK_INT >= 29) {
/* 3291 */              ContentValues contentValues = new ContentValues();
/* 3292 */              contentValues.put("_display_name", str);
/* 3293 */              contentValues.put("mime_type", str2);
/* 3294 */              contentValues.put("relative_path", Environment.DIRECTORY_DOWNLOADS + "/ruda");
/* 3297 */              contentValues.put("is_pending", Integer.valueOf(BLOB_READY));
/* 3298 */              downloadOutput.mediaUri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues);
/* 3301 */              if (downloadOutput.mediaUri == null) {
/* 3302 */                  throw new IllegalStateException("无法创建下载文件");
                        }
/* 3305 */              downloadOutput.outputStream = getContentResolver().openOutputStream(downloadOutput.mediaUri, "w");
/* 3306 */              if (downloadOutput.outputStream == null) {
/* 3307 */                  getContentResolver().delete(downloadOutput.mediaUri, null, null);
/* 3308 */                  throw new IllegalStateException("无法写入下载目录");
                        }
                    } else {
/* 3311 */              File externalStoragePublicDirectory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
/* 3313 */              if (externalStoragePublicDirectory == null || checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") != 0) {
/* 3316 */                  externalStoragePublicDirectory = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                        }
/* 3318 */              if (externalStoragePublicDirectory == null) {
/* 3319 */                  externalStoragePublicDirectory = getFilesDir();
                        }
/* 3321 */              if (!externalStoragePublicDirectory.exists() && !externalStoragePublicDirectory.mkdirs()) {
/* 3322 */                  throw new IllegalStateException("无法创建下载目录");
                        }
/* 3324 */              downloadOutput.file = new File(externalStoragePublicDirectory, str);
/* 3325 */              downloadOutput.outputStream = new FileOutputStream(downloadOutput.file);
                    }
/* 3327 */          return downloadOutput;
                }

/* 3330 */      private void completeDownloadOutput(DownloadOutput downloadOutput) throws Exception {
/* 3331 */          downloadOutput.outputStream.flush();
/* 3332 */          downloadOutput.outputStream.close();
/* 3333 */          if (downloadOutput.mediaUri != null) {
/* 3334 */              ContentValues contentValues = new ContentValues();
/* 3335 */              contentValues.put("is_pending", Integer.valueOf(BLOB_PREPARING));
/* 3336 */              getContentResolver().update(downloadOutput.mediaUri, contentValues, null, null);
                    } else if (downloadOutput.file != null) {
/* 3338 */              MediaScannerConnection.scanFile(this, new String[]{downloadOutput.file.getAbsolutePath()}, null, null);
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3346 */      public void deleteDownloadOutput(DownloadOutput downloadOutput) {
/* 3347 */          if (downloadOutput == null) {
/* 3348 */              return;
                    }
                    try {
/* 3351 */              downloadOutput.outputStream.close();
                    } catch (Exception e) {
                    }
/* 3354 */          if (downloadOutput.mediaUri != null) {
/* 3355 */              getContentResolver().delete(downloadOutput.mediaUri, null, null);
                    } else if (downloadOutput.file != null) {
/* 3357 */              downloadOutput.file.delete();
                    }
                }

/* 3361 */      private boolean isMediaDownload(String str, String str2) {
                    boolean z;
/* 3363 */          if (str2 != null && (str2.startsWith("image/") || str2.startsWith("video/"))) {
/* 3362 */              return true;
                    }
/* 3366 */          String path = Uri.parse(str).getPath();
                    if (path == null) {
/* 3367 */              return false;
                    }
/* 3370 */          String lowerCase = path.toLowerCase(Locale.ROOT);
/* 3371 */          if (lowerCase.endsWith(".jpg") || lowerCase.endsWith(".jpeg") || lowerCase.endsWith(".png") || lowerCase.endsWith(".gif") || lowerCase.endsWith(".webp") || lowerCase.endsWith(".mp4") || lowerCase.endsWith(".mov") || lowerCase.endsWith(".webm")) {
/* 3362 */              z = true;
                    } else {
/* 3367 */              z = false;
                    }
/* 3379 */          if (z) {
/* 3362 */              return true;
                    }
/* 3382 */          String host = Uri.parse(str).getHost();
/* 3383 */          if (host == null) {
/* 3367 */              return false;
                    }
/* 3386 */          String lowerCase2 = host.toLowerCase(Locale.ROOT);
/* 3387 */          if (lowerCase2.contains("xhscdn.com") || lowerCase2.contains("xiaohongshu.com") || lowerCase2.contains("ruda")) {
/* 3362 */              return true;
                    }
/* 3367 */          return false;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3392 */      public void startBlobTransferFromPage(String str, String str2, String str3) {
/* 3393 */          if (this.webView == null) {
/* 3394 */              return;
                    }
/* 3396 */          AppLog.i("Download", "blob transfer request url=" + AppLog.safeUrl(str) + " name=" + str2 + " mime=" + str3);
/* 3404 */          StringBuilder sbAppend = new StringBuilder().append("(function(){if(window.__rudaStartBlobTransfer){window.__rudaStartBlobTransfer(").append(jsString(str)).append(",");
                    if (str2 == null) {
/* 3405 */              str2 = "";
                    }
                    StringBuilder sbAppend2 = sbAppend.append(jsString(str2)).append(",");
/* 3406 */          if (str3 == null) {
/* 3405 */              str3 = "";
                    }
/* 3410 */          this.webView.evaluateJavascript(sbAppend2.append(jsString(str3)).append(");}})();").toString(), null);
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3416 */      public synchronized boolean beginBlobSession(String str, String str2, long j) {
/* 3417 */          AppLog.i("Download", "blob queued name=" + str + " mime=" + str2 + " size=" + j);
/* 3422 */          String str3 = this.currentMainUrl;
                    if (str3 == null) {
/* 3423 */              return false;
                    }
/* 3426 */          Uri uri = Uri.parse(str3);
/* 3427 */          if (uri.getHost() != null && isInternalHost(uri.getHost())) {
/* 3431 */              cancelBlobSession(false);
/* 3433 */              String strResolveDownloadMime = resolveDownloadMime(str2, str);
/* 3434 */              String strSanitizeDownloadName = sanitizeDownloadName(str, strResolveDownloadMime);
/* 3436 */              BlobTransferRequest blobTransferRequest = new BlobTransferRequest(strSanitizeDownloadName, strResolveDownloadMime, j, DownloadStore.create(strSanitizeDownloadName, strResolveDownloadMime));
/* 3441 */              this.blobTransfer = blobTransferRequest;
                    try {
/* 3442 */                  this.blobExecutor.execute(new BlobPrepareTask(blobTransferRequest));
                    } catch (java.util.concurrent.RejectedExecutionException ignored) {
                        AppLog.e("Download", "blob executor rejected", null);
                        this.blobTransfer = null;
                        return false;
                    }
                        return true;
                    }
/* 3423 */          return false;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3446 */      public synchronized int currentBlobStatus() {
/* 3447 */          BlobTransferRequest blobTransferRequest = this.blobTransfer;
/* 3448 */          if (blobTransferRequest == null) {
                        return -1;
                    }
/* 3451 */          return blobTransferRequest.status;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3454 */      public synchronized void appendBlobSession(String str) {
/* 3455 */          BlobTransferRequest blobTransferRequest = this.blobTransfer;
/* 3456 */          if (blobTransferRequest == null || blobTransferRequest.status != BLOB_READY || blobTransferRequest.session == null || str == null || str.isEmpty()) {
                        return;
                    }
                    try {
/* 3464 */              byte[] bArrDecode = Base64.decode(str, BLOB_PREPARING);
/* 3465 */              blobTransferRequest.session.outputStream.write(bArrDecode);
                        blobTransferRequest.session.bytesWritten += (long) bArrDecode.length;
/* 3467 */              DownloadStore.update(blobTransferRequest.item, blobTransferRequest.session.bytesWritten, blobTransferRequest.totalSize);
                    } catch (Exception e) {
/* 3472 */              blobTransferRequest.status = BLOB_FAILED;
/* 3473 */              DownloadStore.failed(blobTransferRequest.item, "写入文件失败");
/* 3474 */              AppLog.e("Download", "blob append exception", e);
/* 3475 */              cancelBlobSession(false);
/* 3476 */              showToast("保存失败：写入文件时出错");
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3480 */      public synchronized void finishBlobSession() {
/* 3481 */          BlobTransferRequest blobTransferRequest = this.blobTransfer;
/* 3482 */          if (blobTransferRequest == null) {
                        return;
                    }
/* 3485 */          this.blobTransfer = null;
/* 3486 */          if (blobTransferRequest.session == null) {
/* 3487 */              blobTransferRequest.cancelled = true;
/* 3488 */              DownloadStore.failed(blobTransferRequest.item, "下载准备失败");
                    } else {
                    try {
/* 3491 */                  this.blobExecutor.execute(new BlobFinalizeTask(blobTransferRequest.session));
                    } catch (java.util.concurrent.RejectedExecutionException ignored) {
                        AppLog.e("Download", "blob executor rejected", null);
                    }
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3494 */      public synchronized void cancelBlobSession(boolean z) {
/* 3495 */          BlobTransferRequest blobTransferRequest = this.blobTransfer;
/* 3496 */          if (blobTransferRequest == null) {
                        return;
                    }
/* 3499 */          this.blobTransfer = null;
/* 3500 */          blobTransferRequest.cancelled = true;
/* 3501 */          if (blobTransferRequest.session != null) {
                    try {
/* 3502 */                  this.blobExecutor.execute(new BlobCleanupTask(blobTransferRequest.session));
                    } catch (java.util.concurrent.RejectedExecutionException ignored) {
                        AppLog.e("Download", "blob executor rejected", null);
                    }
                    }
/* 3504 */          DownloadStore.failed(blobTransferRequest.item, "已取消或保存失败");
/* 3499 */          AppLog.e("Download", "blob cancel " + blobTransferRequest.fileName, null);
/* 3509 */          if (z) {
/* 3510 */              showToast("保存失败");
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3515 */      public void finalizeBlobSession(BlobDownloadSession blobDownloadSession) {
                    try {
                        blobDownloadSession.outputStream.flush();
/* 3517 */              blobDownloadSession.outputStream.close();
                        if (blobDownloadSession.bytesWritten <= 0) {
/* 3516 */                  AppLog.e("Download", "blob empty " + blobDownloadSession.fileName, null);
/* 3520 */                  if (blobDownloadSession.mediaUri != null) {
/* 3521 */                      getContentResolver().delete(blobDownloadSession.mediaUri, null, null);
                            } else if (blobDownloadSession.file != null) {
/* 3523 */                      blobDownloadSession.file.delete();
                            }
/* 3525 */                  DownloadStore.failed(blobDownloadSession.storeItem, "文件为空");
/* 3526 *//* 2.0.9 */           Haptics.play(this, Haptics.FAIL);
                  showToast("保存失败：文件为空");
/* 3527 */                  return;
                        }
/* 3529 */              if (blobDownloadSession.mediaUri != null) {
/* 3530 */                  ContentValues contentValues = new ContentValues();
/* 3531 */                  contentValues.put("is_pending", Integer.valueOf(BLOB_PREPARING));
/* 3532 */                  getContentResolver().update(blobDownloadSession.mediaUri, contentValues, null, null);
/* 3534 */                  DownloadStore.update(blobDownloadSession.storeItem, blobDownloadSession.bytesWritten, blobDownloadSession.bytesWritten);
/* 3538 */                  DownloadStore.success(blobDownloadSession.storeItem, blobDownloadSession.mediaUri, null);
/* 3516 */                  AppLog.i("Download", "blob success " + blobDownloadSession.fileName + " bytes=" + blobDownloadSession.bytesWritten);
/* 3546 *//* 2.0.9 */       Haptics.play(this, Haptics.DONE);
                  showToast("已保存到 下载/ruda：" + blobDownloadSession.fileName);
/* 3577 */                  return;
                        }
/* 3548 */              MediaScannerConnection.scanFile(this, new String[]{blobDownloadSession.file.getAbsolutePath()}, null, null);
/* 3553 */              DownloadStore.update(blobDownloadSession.storeItem, blobDownloadSession.bytesWritten, blobDownloadSession.bytesWritten);
/* 3557 */              DownloadStore.success(blobDownloadSession.storeItem, null, blobDownloadSession.file);
/* 3561 */              AppLog.i("Download", "blob success " + blobDownloadSession.file.getAbsolutePath() + " bytes=" + blobDownloadSession.bytesWritten);
/* 3565 *//* 2.0.9 */       Haptics.play(this, Haptics.DONE);
              showToast("已保存：" + blobDownloadSession.file.getAbsolutePath());
                    } catch (Exception e) {
/* 3516 */              AppLog.e("Download", "blob finish exception", e);
/* 3569 */              if (blobDownloadSession.mediaUri != null) {
/* 3570 */                  getContentResolver().delete(blobDownloadSession.mediaUri, null, null);
                        } else if (blobDownloadSession.file != null) {
/* 3572 */                  blobDownloadSession.file.delete();
                        }
/* 3574 */              DownloadStore.failed(blobDownloadSession.storeItem, e.getMessage());
/* 2.0.9 */           Haptics.play(this, Haptics.FAIL);
/* 3575 */              showToast("保存失败：" + e.getMessage());
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3580 */      public void cleanupBlobSession(BlobDownloadSession blobDownloadSession) {
                    try {
/* 3581 */              blobDownloadSession.outputStream.close();
                    } catch (Exception e) {
                    }
/* 3584 */          if (blobDownloadSession.mediaUri != null) {
/* 3585 */              getContentResolver().delete(blobDownloadSession.mediaUri, null, null);
                    } else if (blobDownloadSession.file != null) {
/* 3587 */              blobDownloadSession.file.delete();
                    }
                }

/* 3591 */      private String resolveDownloadMime(String str, String str2) {
                    int iLastIndexOf;
/* 3592 */          if (str != null && !str.isEmpty()) {
/* 3593 */              return str;
                    }
/* 3595 */          if (str2 != null && (iLastIndexOf = str2.lastIndexOf(46)) >= 0 && iLastIndexOf < str2.length() - 1) {
/* 3600 */              String mimeTypeFromExtension = MimeTypeMap.getSingleton().getMimeTypeFromExtension(str2.substring(iLastIndexOf + BLOB_READY).toLowerCase(Locale.ROOT));
/* 3601 */              if (mimeTypeFromExtension != null && !mimeTypeFromExtension.isEmpty()) {
/* 3602 */                  return mimeTypeFromExtension;
                        }
/* 3606 */              return "application/octet-stream";
                    }
/* 3606 */          return "application/octet-stream";
                }

/* 3609 */      private String sanitizeDownloadName(String str, String str2) {
/* 3610 */          String strTrim = str == null ? "" : str.trim();
/* 3611 */          if (strTrim.isEmpty() || strTrim.startsWith("downloadfile")) {
/* 3612 */              strTrim = "ruda_" + System.currentTimeMillis();
                    }
/* 3614 */          String strReplaceAll = strTrim.replaceAll("[\\\\/:*?\"<>|]", "_");
/* 3615 */          int iLastIndexOf = strReplaceAll.lastIndexOf(46);
/* 3616 */          if (iLastIndexOf <= 0 || iLastIndexOf == strReplaceAll.length() - 1) {
/* 3618 */              String extensionFromMimeType = MimeTypeMap.getSingleton().getExtensionFromMimeType(str2);
/* 3619 */              if (extensionFromMimeType == null || extensionFromMimeType.isEmpty()) {
/* 3620 */                  extensionFromMimeType = "bin";
                        }
/* 3622 */              return strReplaceAll + "." + extensionFromMimeType;
                    }
/* 3624 */          return strReplaceAll;
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3627 */      public void showToast(String str) {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
/* 3628 */          runOnUiThread(new ToastRunnable(str));
                }

/* 3632 */      private void startDownload(DownloadRequest downloadRequest) {
                    try {
                        String strGuessFileName = downloadRequest.fileNameOverride;
/* 3634 */              if (strGuessFileName == null || strGuessFileName.isEmpty()) {
/* 3635 */                  strGuessFileName = URLUtil.guessFileName(downloadRequest.url, downloadRequest.contentDisposition, downloadRequest.mimeType);
                        }
/* 3638 */              String strReplace = strGuessFileName.replace('/', '_').replace('\\', '_');
/* 3640 */              DownloadManager.Request request = new DownloadManager.Request(Uri.parse(downloadRequest.url));
/* 3641 */              String userAgentString = downloadRequest.userAgent;
/* 3642 */              if (userAgentString == null || userAgentString.isEmpty()) {
/* 3643 */                  userAgentString = this.webView.getSettings().getUserAgentString();
                        }
/* 3645 */              request.addRequestHeader("User-Agent", userAgentString);
/* 3646 */              String cookie = CookieManager.getInstance().getCookie(downloadRequest.url);
/* 3647 */              if (cookie != null && !cookie.isEmpty()) {
/* 3648 */                  request.addRequestHeader("Cookie", cookie);
                        }
/* 3650 */              String url = this.webView.getUrl();
/* 3651 */              if (url != null) {
/* 3652 */                  request.addRequestHeader("Referer", url);
                        }
/* 3654 */              if (downloadRequest.mimeType != null && !downloadRequest.mimeType.isEmpty()) {
/* 3655 */                  request.setMimeType(downloadRequest.mimeType);
                        }
/* 3657 */              request.setTitle(strReplace);
/* 3658 */              request.setDescription("ruda下载");
/* 3659 */              request.setNotificationVisibility(BLOB_READY);
/* 3661 */              request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, strReplace);
/* 3663 */              request.allowScanningByMediaScanner();
/* 3666 */              ((DownloadManager) getSystemService("download")).enqueue(request);
/* 3633 */              Toast.makeText(this, "已开始下载：" + strReplace, BLOB_READY).show();
                    } catch (Exception e) {
/* 3633 */              Toast.makeText(this, "下载失败：" + e.getMessage(), BLOB_READY).show();
                    }
                }

                @Override // android.app.Activity
/* 3677 */      public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
/* 3678 */          super.onRequestPermissionsResult(i, strArr, iArr);
                    if (i == REQ_LOCATION) {
                        boolean granted = false;
                        for (int r : iArr) {
                            if (r == 0) {
                                granted = true;
                                break;
                            }
                        }
                        Toast.makeText(this, granted
                                ? "定位已授权，点刷新加载同城"
                                : "未授权定位，同城只能按 IP 估算", Toast.LENGTH_SHORT).show();
                        return;
                    }
/* 3679 */          if (i != REQ_STORAGE) {
/* 3680 */              return;
                    }
/* 3682 */          DownloadRequest downloadRequest = this.pendingDownload;
/* 3683 */          this.pendingDownload = null;
/* 3684 */          if (downloadRequest == null) {
/* 3685 */              return;
                    }
/* 3687 */          if (iArr.length > 0 && iArr[BLOB_PREPARING] == 0) {
/* 3688 */              startDownload(downloadRequest);
                    } else {
/* 3690 */              Toast.makeText(this, "需要存储权限才能保存文件", BLOB_PREPARING).show();
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 3694 */      public void injectMobileHelpers(WebView webView) {
/* 4323 */          webView.evaluateJavascript("(function(){try{var m=document.querySelector('meta[name=\"viewport\"]');if(!m){m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m);}m.setAttribute('content','width=device-width, initial-scale=1, maximum-scale=5, user-scalable=yes, viewport-fit=cover');var style=document.getElementById('ruda-mobile-shell-style');if(!style){style=document.createElement('style');style.id='ruda-mobile-shell-style';(document.head||document.documentElement).appendChild(style);}style.textContent='html{-webkit-text-size-adjust:100%;} body{overscroll-behavior-y:none;-webkit-tap-highlight-color:transparent;} ::-webkit-scrollbar{width:0!important;height:0!important;} .bottom-menu,.bottom-menu-ai,.bottom-menu-component,.app-info{display:none!important;} html.ruda-live-page .xhs-live-list-container{padding-left:10px!important;padding-right:10px!important;padding-top:64px!important;overflow-x:hidden!important;} html.ruda-live-page .channel-container,html.ruda-live-page .channel-scroll-container{width:100%!important;} html.ruda-live-page .channel-scroll-container{height:44px!important;} html.ruda-live-page .channel{padding:0 10px!important;font-size:14px!important;} html.ruda-live-page .xhs-live-note-item,html.ruda-live-page .xhs-live-note-item .xhs-live-note-item-cover{border-radius:12px!important;} html.ruda-live-page .xhs-live-note-item .xhs-live-note-item-footer{padding:8px 4px!important;gap:4px!important;} html.ruda-live-page .xhs-live-note-item .xhs-live-note-item-footer .xhs-live-note-item-title{font-size:13px!important;line-height:1.35!important;} @media (max-width:695.98px){html.ruda-live-page{--horizontalGapPx:10px!important;--verticalGapPx:8px!important;--feeds-width:calc(100vw - 20px)!important;--feeds-columns:2!important;--columnWidth:calc((100vw - 30px) / 2)!important;--note-card-corner-radius:12px!important;} html.ruda-live-page #live-layout .main-container{width:100vw!important;height:100vh!important;padding:0!important;gap:0!important;} html.ruda-live-page #live-layout .main-player{width:100%!important;height:100%!important;min-width:0!important;border-radius:0!important;} html.ruda-live-page #live-layout .xhsplayer-skin-live .xgplayer-fullscreen{display:inline-flex!important;visibility:visible!important;opacity:1!important;pointer-events:auto!important;} html.ruda-live-page #live-layout .main-comment{display:none!important;} } html.ruda-notification-page .notification-page{width:100%!important;max-width:100vw!important;margin:0!important;box-sizing:border-box!important;} html.ruda-notification-page .notification-page .reds-sticky{width:100%!important;} html.ruda-notification-page .notification-page .tabs-content-container{padding-left:6px!important;padding-right:6px!important;} html.ruda-notification-page .notification-page .container{max-width:100%!important;} html.ruda-notification-page .notification-page .container .user-avatar{margin-right:12px!important;} html.ruda-notification-page .notification-page .container .user-avatar img,html.ruda-notification-page .notification-page .container .user-avatar span{width:36px!important;height:36px!important;} html.ruda-notification-page .notification-page .container .info{min-width:0!important;} html.ruda-notification-page .notification-page .container .extra{margin-left:10px!important;} html.ruda-notification-page .notification-page .interaction-content{font-size:13px!important;line-height:1.45!important;word-break:break-word!important;} html.ruda-notification-page .notification-page .actions .action{padding:12px 6px!important;} ';var applyShellPageMode=function(){var de=document.documentElement;var p=String(location.pathname||'');de.classList.toggle('ruda-live-page',p.indexOf('/livelist')===0||p.indexOf('/livestream/')===0);de.classList.toggle('ruda-notification-page',p.indexOf('/notification')===0);};window.__rudaApplyShellPageMode=applyShellPageMode;applyShellPageMode();var s=window.__INITIAL_STATE__;var u=s&&s.user;var info=u&&u.userInfo;var id=info&&(info.userId||info.user_id);if(id&&String(id)!=='undefined'&&String(id)!=='null'){try{window.RudaNativeBridge.setProfileUserId(String(id));}catch(e){}}var notify=function(){applyShellPageMode();try{window.RudaNativeBridge.onRouteChanged(location.href);}catch(e){}};if(!window.__rudaShellRouteHooked){window.__rudaShellRouteHooked=true;var wrap=function(name){var original=history[name];if(typeof original==='function'&&!original.__rudaShellWrapped){var wrapped=function(){var result=original.apply(this,arguments);setTimeout(notify,0);return result;};wrapped.__rudaShellWrapped=true;history[name]=wrapped;}};wrap('pushState');wrap('replaceState');window.addEventListener('popstate',notify);window.addEventListener('hashchange',notify);}notify();window.addEventListener('error',function(event){try{window.RudaNativeBridge.onJsError(String(event.message||''),String(event.filename||''),Number(event.lineno||0));}catch(e){}},true);window.addEventListener('unhandledrejection',function(event){try{var reason=event.reason;window.RudaNativeBridge.onJsError('unhandledrejection: '+String(reason&&reason.message||reason||''),String(location.href),0);}catch(e){}},true);var root=document.documentElement;var themeQuery=window.matchMedia('(prefers-color-scheme: dark)');var lastTheme=null;var reportTheme=function(){var meta=document.querySelector('meta[name=\"theme-color\"]');var metaContent=meta&&meta.getAttribute('content')||'';var dark=root.hasAttribute('dark')||root.getAttribute('dark')!==null||root.classList.contains('dark')||root.classList.contains('dark-mode')||metaContent.indexOf('10, 10, 10')>=0||metaContent.indexOf('10,10,10')>=0;if(dark!==lastTheme){lastTheme=dark;try{window.RudaNativeBridge.onThemeChanged(dark);}catch(e){}}};if(!window.__rudaShellThemeHooked){window.__rudaShellThemeHooked=true;var themeObserver=new MutationObserver(function(){reportTheme();});themeObserver.observe(root,{attributes:true,attributeFilter:['dark','class','style']});var meta=document.querySelector('meta[name=\"theme-color\"]');if(meta){themeObserver.observe(meta,{attributes:true,attributeFilter:['content']});}try{themeQuery.addEventListener('change',reportTheme);}catch(e){if(themeQuery&&themeQuery.addListener){themeQuery.addListener(reportTheme);}}window.addEventListener('storage',reportTheme);}reportTheme();window.__rudaPendingBlobUrls=window.__rudaPendingBlobUrls||{};window.__rudaRetryCaptured=function(name,tries,tk){var b=window.RudaNativeBridge||{};if(tk!==window.__rudaBlobSeq){return;}var ok=false;try{ok=b.downloadCapturedNoteVideo(name||'');}catch(e){}if(ok){return;}if(!tries){try{b.onDownloadRetrying(name||'');}catch(e){}}if(tries>=8){try{b.onDownloadBlocked(name||'');}catch(e){}return;}setTimeout(function(){window.__rudaRetryCaptured(name,(tries||0)+1,tk);},700);};window.__rudaStartBlobTransfer=function(url,name,mime){try{var tk=(window.__rudaBlobSeq=(window.__rudaBlobSeq||0)+1);if(!url){return;}if(url.indexOf('blob:')===0){window.__rudaPendingBlobUrls[url]=true;}var bridge=window.RudaNativeBridge;fetch(url).then(function(response){if(!response.ok){throw new Error('HTTP '+response.status);}return response.blob();}).then(function(blob){if(!blob||blob.size<=0){throw new Error('empty');}var type=blob.type||mime||'';if(!bridge.beginBlobDownload(name||'',type,blob.size)){window.__rudaRetryCaptured(name||'',0,tk);return;}var attempts=0;function startChunks(){var status=bridge.getBlobDownloadStatus();if(status===1){var offset=0;var chunkSize=524288;function next(){if(offset>=blob.size){bridge.finishBlobDownload();return;}var end=Math.min(offset+chunkSize,blob.size);var reader=new FileReader();reader.onload=function(){try{var result=String(reader.result||'');var comma=result.indexOf(',');if(comma>=0){bridge.appendBlobChunk(result.slice(comma+1));}offset=end;next();}catch(e){bridge.cancelBlobDownload();}};reader.onerror=function(){bridge.cancelBlobDownload();};reader.readAsDataURL(blob.slice(offset,end));}next();}else if(status===2){return;}else if(attempts++>300){try{bridge.cancelBlobDownload();}catch(e){}return;}else{setTimeout(startChunks,100);}}startChunks();}).catch(function(){try{bridge.cancelBlobDownload();}catch(e){}if(url.indexOf('blob:')===0){window.__rudaRetryCaptured(name||'',0,tk);return;}if(url.indexOf('http://')===0||url.indexOf('https://')===0){try{bridge.onMediaFetchFailed(url,name||'',mime||'');}catch(e){}}});}catch(e){try{window.RudaNativeBridge.cancelBlobDownload();}catch(e2){}}};if(!window.__rudaDownloadHooked){window.__rudaDownloadHooked=true;var nativeRevoke=URL.revokeObjectURL;URL.revokeObjectURL=function(url){try{if(window.__rudaPendingBlobUrls[url]){setTimeout(function(){try{delete window.__rudaPendingBlobUrls[url];}catch(e){}try{nativeRevoke.call(URL,url);}catch(e){}},300000);return;}}catch(e){}return nativeRevoke.call(URL,url);};var nativeClick=HTMLAnchorElement.prototype.click;HTMLAnchorElement.prototype.click=function(){try{var href=this.href||'';if((href.indexOf('blob:')===0||href.indexOf('data:')===0)&&this.download){if(href.indexOf('blob:')===0){window.__rudaPendingBlobUrls[href]=true;}return nativeClick.apply(this,arguments);}}catch(e){}return nativeClick.apply(this,arguments);};}if(!window.__rudaMediaViewerHooked){window.__rudaMediaViewerHooked=true;if(typeof window.__rudaImmersiveEnabled==='undefined'){window.__rudaImmersiveEnabled=false;}window.__rudaImmersiveAutoOpened=false;window.__rudaCloseMediaViewer=function(){try{var o=document.getElementById('ruda-media-viewer');if(o){o.remove();}}catch(e){}try{var c=document.getElementById('ruda-media-close');if(c){c.remove();}}catch(e){}try{var v=document.getElementById('ruda-fullscreen-video');if(v){v.setAttribute('style',v.getAttribute('data-ruda-old-style')||'');v.controls=v.getAttribute('data-ruda-old-controls')==='1';v.removeAttribute('id');var st=window.__rudaVideoState;if(st&&st.parent){if(st.next&&st.next.parentNode===st.parent){st.parent.insertBefore(v,st.next);}else{st.parent.appendChild(v);}}window.__rudaVideoState=null;}}catch(e){}try{window.RudaNativeBridge.onMediaViewerClosed();}catch(e){}};var openImageOverlay=function(img){try{var old=document.getElementById('ruda-media-viewer');if(old){old.remove();}var overlay=document.createElement('div');overlay.id='ruda-media-viewer';overlay.style.cssText='position:fixed;left:0;top:0;width:100vw;height:100vh;background:#000;z-index:2147483647;display:flex;align-items:center;justify-content:center;';var image=document.createElement('img');image.src=img.currentSrc||img.src||'';image.style.cssText='max-width:100vw;max-height:100vh;width:auto;height:auto;object-fit:contain;';overlay.appendChild(image);var close=document.createElement('div');close.textContent='×';close.style.cssText='position:fixed;top:8px;right:18px;color:#fff;font-size:34px;line-height:1;z-index:2147483647;padding:8px;';overlay.appendChild(close);overlay.addEventListener('click',function(e){e.stopPropagation();e.preventDefault();window.__rudaCloseMediaViewer();},true);document.body.appendChild(overlay);try{window.RudaNativeBridge.onMediaViewerOpened();}catch(e){}}catch(e){}};var openVideoFullscreen=function(video,auto){try{var opened=false;if(!auto){try{if(video.requestFullscreen){video.requestFullscreen();opened=true;}else if(video.webkitRequestFullscreen){video.webkitRequestFullscreen();opened=true;}else if(video.webkitEnterFullscreen){video.webkitEnterFullscreen();opened=true;}}catch(e){opened=false;}}try{window.RudaNativeBridge.onMediaViewerOpened();}catch(e){}if(opened){var handler=function(){if(!document.fullscreenElement&&!document.webkitFullscreenElement){document.removeEventListener('fullscreenchange',handler);document.removeEventListener('webkitfullscreenchange',handler);if(window.__rudaImmersiveAutoOpened){window.__rudaImmersiveAutoOpened=false;try{window.RudaNativeBridge.onImmersiveNoteExit();}catch(e){}}else{try{window.RudaNativeBridge.onMediaViewerClosed();}catch(e){}}}};document.addEventListener('fullscreenchange',handler);document.addEventListener('webkitfullscreenchange',handler);return;}var oldStyle=video.getAttribute('style')||'';video.setAttribute('data-ruda-old-style',oldStyle);video.setAttribute('data-ruda-old-controls',video.controls?'1':'0');video.controls=true;video.id='ruda-fullscreen-video';try{window.__rudaVideoState={parent:video.parentNode,next:video.nextSibling};document.body.appendChild(video);}catch(e){}video.style.position='fixed';video.style.left='0';video.style.top='0';video.style.width='100vw';video.style.height='100vh';video.style.maxWidth='100vw';video.style.maxHeight='100vh';video.style.objectFit='contain';video.style.background='#000';video.style.zIndex='2147483647';try{video.play();}catch(e){}var close=document.createElement('div');close.id='ruda-media-close';close.textContent='×';close.style.cssText='position:fixed;top:8px;right:18px;color:#fff;font-size:34px;line-height:1;z-index:2147483647;padding:8px;';close.addEventListener('click',function(e){e.stopPropagation();e.preventDefault();window.__rudaCloseMediaViewer();if(window.__rudaImmersiveAutoOpened){window.__rudaImmersiveAutoOpened=false;try{window.RudaNativeBridge.onImmersiveNoteExit();}catch(e2){}}},true);document.body.appendChild(close);}catch(e){}};var openNoteImagesOverlay=function(urls){try{var overlay=document.createElement('div');overlay.id='ruda-media-viewer';overlay.style.cssText='position:fixed;left:0;top:0;width:100vw;height:100vh;background:#000;z-index:2147483647;display:flex;align-items:center;justify-content:center;overflow:hidden;';var image=document.createElement('img');image.style.cssText='max-width:100vw;max-height:100vh;width:auto;height:auto;object-fit:contain;';overlay.appendChild(image);var index=0;for(var p=0;p<urls.length;p++){try{var pre=new Image();pre.src=urls[p];}catch(e){}}var swiped=false;var counter=document.createElement('div');counter.style.cssText='position:fixed;top:14px;left:0;right:0;text-align:center;color:#fff;font-size:13px;z-index:2147483647;pointer-events:none;';overlay.appendChild(counter);var prev=document.createElement('div');prev.textContent='‹';prev.style.cssText='position:fixed;left:10px;top:50%;transform:translateY(-50%);color:#fff;font-size:44px;line-height:1;padding:8px 14px;background:rgba(0,0,0,.35);border-radius:24px;z-index:2147483647;';var next=document.createElement('div');next.textContent='›';next.style.cssText='position:fixed;right:10px;top:50%;transform:translateY(-50%);color:#fff;font-size:44px;line-height:1;padding:8px 14px;background:rgba(0,0,0,.35);border-radius:24px;z-index:2147483647;';var close=document.createElement('div');close.textContent='×';close.style.cssText='position:fixed;top:8px;right:18px;color:#fff;font-size:34px;line-height:1;z-index:2147483647;padding:8px;';overlay.appendChild(prev);overlay.appendChild(next);overlay.appendChild(close);var render=function(){image.src=urls[index];counter.textContent=(index+1)+' / '+urls.length;prev.style.display=urls.length>1?'block':'none';next.style.display=urls.length>1?'block':'none';};var closeViewer=function(){overlay.remove();if(window.__rudaImmersiveAutoOpened){window.__rudaImmersiveAutoOpened=false;try{window.RudaNativeBridge.onImmersiveNoteExit();}catch(e){}}else{try{window.RudaNativeBridge.onMediaViewerClosed();}catch(e){}}};prev.addEventListener('click',function(e){e.stopPropagation();e.preventDefault();index=(index-1+urls.length)%urls.length;render();},true);next.addEventListener('click',function(e){e.stopPropagation();e.preventDefault();index=(index+1)%urls.length;render();},true);close.addEventListener('click',function(e){e.stopPropagation();e.preventDefault();closeViewer();},true);overlay.addEventListener('click',function(e){if(swiped){swiped=false;return;}if(e.target===overlay||e.target===image){e.stopPropagation();closeViewer();}},true);var startX=0;overlay.addEventListener('touchstart',function(e){swiped=false;if(e.touches&&e.touches.length){startX=e.touches[0].clientX;}},true);overlay.addEventListener('touchend',function(e){if(e.changedTouches&&e.changedTouches.length){var dx=e.changedTouches[0].clientX-startX;if(Math.abs(dx)>50){swiped=true;index=dx<0?(index+1)%urls.length:(index-1+urls.length)%urls.length;render();}}},true);render();document.body.appendChild(overlay);try{window.RudaNativeBridge.onMediaViewerOpened();}catch(e){}}catch(e){}};window.__rudaAutoOpenNoteMedia=function(){try{var video=document.querySelector('.note-container video,.media-container video,.note-detail video,.note-slider video');if(video){window.__rudaImmersiveAutoOpened=true;openVideoFullscreen(video,true);return '1';}var urls=[];var seen={};var nodes=document.querySelectorAll('.note-slider-img,.media-container img,.note-container img');for(var i=0;i<nodes.length;i++){var img=nodes[i];var src=img.currentSrc||img.src||'';if(!src||src.indexOf('data:')===0){src=img.getAttribute('data-src')||img.getAttribute('data-original')||img.getAttribute('data-xhs-img')||img.getAttribute('data-lazy-src')||'';}if(src&&src.indexOf('//')===0){src='https:'+src;}if(!src||src.indexOf('data:')===0){continue;}if(src.indexOf('http')!==0&&src.indexOf('blob:')!==0){continue;}if(seen[src]){continue;}var cls=String(img.className||'')+' '+String(img.parentElement&&img.parentElement.className||'');if(/avatar|icon|emoji|logo|badge/i.test(cls)){continue;}var r=img.getBoundingClientRect();if(!/note-slider-img/.test(cls)&&!img.closest('.note-slider')&&(r.width<100||r.height<100)){continue;}seen[src]=true;urls.push(src);if(urls.length>=30){break;}}if(urls.length){window.__rudaImmersiveAutoOpened=true;openNoteImagesOverlay(urls);return '1';}return '0';}catch(e){return '0';}};document.addEventListener('click',function(event){try{if(!window.__rudaImmersiveEnabled){return;}var target=event.target;if(!target||!target.closest){return;}var img=target.closest('img');if(img){var cls=String(img.className||'')+' '+String(img.parentElement&&img.parentElement.className||'');var rect=img.getBoundingClientRect();if(rect.width>=150&&rect.height>=150&&!/avatar|icon|emoji|logo|badge/i.test(cls)&&img.closest('.note-slider,.note-slider-img,.media-container,.note-container,.note-detail')){event.preventDefault();event.stopPropagation();window.__rudaImmersiveAutoOpened=false;openImageOverlay(img);return;}}var video=target.closest('video');if(!video){var vc=target.closest('.player-container,.video-container,.xg-video-container,.media-container');if(vc){video=vc.querySelector('video');}}if(video){event.preventDefault();event.stopPropagation();window.__rudaImmersiveAutoOpened=false;openVideoFullscreen(video,false);return;}}catch(e){}},true);}if(!window.__rudaVideoHooked){window.__rudaVideoHooked=true;window.__rudaCurrentVideo=null;window.__rudaVideoActive=false;var videoFileName=function(){var title=(document.title||'ruda视频').replace(/[\\\\/:*?\"<>|]/g,'_');if(title.length>80){title=title.slice(0,80);}return title+'.mp4';};var viewportSize=function(){var doc=document.documentElement||{};return {w:window.innerWidth||doc.clientWidth||0,h:window.innerHeight||doc.clientHeight||0};};var visibleArea=function(el){if(!el||!el.getBoundingClientRect){return 0;}var style=null;try{style=window.getComputedStyle(el);}catch(e){}if(style&&(style.display==='none'||style.visibility==='hidden')){return 0;}if(el.offsetParent===null&&style&&style.position!=='fixed'){return 0;}var rect=el.getBoundingClientRect();if(!rect||rect.width<2||rect.height<2){return 0;}var vp=viewportSize();var w=Math.min(rect.right,vp.w)-Math.max(rect.left,0);var h=Math.min(rect.bottom,vp.h)-Math.max(rect.top,0);if(w<=0||h<=0){return 0;}return w*h;};var onTop=function(el){var rect=el.getBoundingClientRect();if(!rect){return false;}var vp=viewportSize();var left=Math.max(rect.left,0);var right=Math.min(rect.right,vp.w);var topY=Math.max(rect.top,0);var bottom=Math.min(rect.bottom,vp.h);if(right-left<2||bottom-topY<2){return false;}var x=(left+right)/2;var y=(topY+bottom)/2;var top=null;try{top=document.elementFromPoint(x,y);}catch(e){}if(!top){return false;}if(top===el||el.contains(top)){return true;}var node=top;for(var i=0;i<8&&node;i++){if(node===el||node.contains(el)){return true;}if(node===document.body||node===document.documentElement){break;}node=node.parentElement;}return false;};var videoSrc=function(video){var src=video.currentSrc||video.src||'';if(!src){var source=video.querySelector&&video.querySelector('source');if(source){src=source.src||source.getAttribute('src')||'';}}return String(src||'');};var findVisibleVideo=function(){var videos=document.querySelectorAll('video');var best=null;var bestScore=-1;for(var i=0;i<videos.length;i++){var video=videos[i];if(!videoSrc(video)){continue;}var rect=video.getBoundingClientRect();if(!rect||rect.width<100||rect.height<100){continue;}var area=visibleArea(video);if(area<10000){continue;}if(!onTop(video)){continue;}var score=area*10+(video.paused?0:1);if(score>bestScore){bestScore=score;best=video;}}return best;};var noteContainers=function(){var result=[];var add=function(el){if(el&&result.indexOf(el)<0){result.push(el);}};var sliders=document.querySelectorAll('.note-slider-img');for(var i=0;i<sliders.length;i++){if(visibleArea(sliders[i])>0){add(sliders[i].closest('.note-slider,.media-container,.note-container,.note-detail'));}}if(!result.length){var roots=document.querySelectorAll('.note-slider,.media-container,.note-container,.note-detail');for(var j=0;j<roots.length;j++){if(visibleArea(roots[j])>100){add(roots[j]);}}}return result;};var noteVideoIn=function(roots){for(var r=0;r<roots.length;r++){var videos=roots[r].querySelectorAll('video');for(var i=0;i<videos.length;i++){var video=videos[i];var src=videoSrc(video);if(src){return video;}}}return null;};var findNoteVideo=function(){var visible=findVisibleVideo();if(visible){return visible;}var current=window.__rudaCurrentVideo;if(current&&current.tagName==='VIDEO'&&videoSrc(current)&&visibleArea(current)>0&&onTop(current)){return current;}var roots=noteContainers();var direct=noteVideoIn(roots);if(direct){return direct;}var videos=document.querySelectorAll('.note-slider video,.media-container video,.note-container video,.note-detail video,.video-container video,.player-container video,.note-video video');for(var i=0;i<videos.length;i++){var video=videos[i];if(videoSrc(video)){return video;}}return null;};var getCurrentVideo=function(){var visible=findVisibleVideo();if(visible){return visible;}var roots=noteContainers();if(roots.length){return findNoteVideo();}var videos=document.querySelectorAll('video');var best=null;var bestArea=0;for(var i=0;i<videos.length;i++){var video=videos[i];if(video.paused||!videoSrc(video)){continue;}var area=visibleArea(video);if(area>bestArea){bestArea=area;best=video;}}return best;};var imageFileName=function(){var title=(document.title||'ruda图片').replace(/[\\\\/:*?\"<>|]/g,'_');if(title.length>80){title=title.slice(0,80);}return title+'.jpg';};var imageSource=function(img){var direct=img.currentSrc||img.src||'';var src=direct;if(!src||src.indexOf('data:')===0||src.indexOf('blob:')===0){src=img.getAttribute('data-src')||img.getAttribute('data-original')||img.getAttribute('data-lazy-src')||'';}if(src&&src.indexOf('//')===0){src='https:'+src;}if(src&&src.indexOf('http')!==0){src='';}return {url:src,raw:String(direct||img.getAttribute('data-src')||'')};};var collectNoteImages=function(){var result=[];var seen={};var selectors=['.note-slider-img','.media-container img','.note-container img'];for(var s=0;s<selectors.length;s++){var nodes=document.querySelectorAll(selectors[s]);for(var i=0;i<nodes.length;i++){var img=nodes[i];var source=imageSource(img);if(!source.url&&!source.raw){continue;}var key=source.url||source.raw;if(seen[key]){continue;}var cls=String(img.className||'')+' '+String(img.parentElement&&img.parentElement.className||'');if(/avatar|icon|emoji|logo|badge/i.test(cls)){continue;}var width=img.naturalWidth||img.width||0;var height=img.naturalHeight||img.height||0;var slider=/note-slider-img/.test(cls);if(!slider&&(width<200||height<200)){continue;}seen[key]=true;result.push({img:img,url:source.url,raw:source.raw});if(result.length>=30){break;}}if(result.length>=30){break;}}return result;};var pickCurrentImage=function(list){if(!list||!list.length){return null;}var best=null;var bestScore=-1;var vp=viewportSize();for(var i=0;i<list.length;i++){var rect=list[i].img.getBoundingClientRect();var area=visibleArea(list[i].img);var centerX=(rect.left+rect.right)/2;var score=area*1000-Math.abs(centerX-vp.w/2)+(list[i].url?1:0);if(score>bestScore){bestScore=score;best=list[i];}}return best||list[0];};var downloadImageViaCanvas=function(item){var img=item&&item.img;if(!img){window.RudaNativeBridge.onNoteImagesEmpty();return;}var width=img.naturalWidth||img.width||0;var height=img.naturalHeight||img.height||0;if(width<2||height<2){window.RudaNativeBridge.onNoteImagesEmpty();return;}try{var canvas=document.createElement('canvas');canvas.width=width;canvas.height=height;var context=canvas.getContext('2d');if(!context){window.RudaNativeBridge.onNoteImagesEmpty();return;}context.drawImage(img,0,0,width,height);canvas.toBlob(function(blob){if(!blob||blob.size<=0){window.RudaNativeBridge.onNoteImagesEmpty();return;}var url=URL.createObjectURL(blob);window.__rudaStartBlobTransfer(url,imageFileName(),blob.type||'image/jpeg');setTimeout(function(){try{URL.revokeObjectURL(url);}catch(e){}},300000);},'image/jpeg',0.95);}catch(e){window.RudaNativeBridge.onNoteImagesEmpty();}};var reportVideo=function(active){var url='';var name='';if(active){var video=getCurrentVideo();if(video){url=video.currentSrc||video.src||'';name=videoFileName();}}try{window.RudaNativeBridge.onVideoPlaybackChanged(active,url,name);}catch(e){}};window.__rudaDownloadCurrentVideo=function(target){try{var video=target&&target.tagName==='VIDEO'?target:getCurrentVideo();if(!video){return false;}var src=video.currentSrc||video.src||'';if(!src){return false;}if(src.indexOf('blob:')===0||src.indexOf('data:')===0){try{window.RudaNativeBridge.downloadCurrentVideo(src,videoFileName());}catch(e){window.__rudaStartBlobTransfer(src,videoFileName(),'video/mp4');}}else{try{window.RudaNativeBridge.downloadMedia(src,videoFileName(),'video/mp4');}catch(e){}}return true;}catch(e){return false;}};window.__rudaFloatingDownload=function(){try{var video=findNoteVideo();if(video){try{window.RudaNativeBridge.log('floating choose video');}catch(e){}window.__rudaDownloadCurrentVideo(video);return;}var list=collectNoteImages();try{window.RudaNativeBridge.log('floating images='+list.length);}catch(e){}if(!list.length){window.RudaNativeBridge.onNoteImagesEmpty();return;}var item=pickCurrentImage(list);if(!item){window.RudaNativeBridge.onNoteImagesEmpty();return;}if(item.url){try{window.RudaNativeBridge.log('floating choose image http');}catch(e){}window.RudaNativeBridge.downloadMedia(item.url,imageFileName(),'image/jpeg');}else{try{window.RudaNativeBridge.log('floating choose image canvas');}catch(e){}downloadImageViaCanvas(item);}}catch(e){try{window.RudaNativeBridge.onJsError(String(e&&e.message||e),location.href,0);}catch(e2){try{window.RudaNativeBridge.onNoteImagesEmpty();}catch(e3){}}}};window.__rudaDownloadCurrentNoteImage=function(){window.__rudaFloatingDownload();};window.__rudaDownloadNoteImages=function(){try{var items=collectNoteImages();var urls=[];var seen={};for(var i=0;i<items.length;i++){var url=items[i].url;if(!url||seen[url]){continue;}seen[url]=true;urls.push(url);if(urls.length>=30){break;}}if(urls.length){window.RudaNativeBridge.downloadNoteImages(JSON.stringify(urls));}else{window.RudaNativeBridge.onNoteImagesEmpty();}}catch(e){try{window.RudaNativeBridge.onNoteImagesEmpty();}catch(e2){}}};document.addEventListener('play',function(event){if(event.target&&event.target.tagName==='VIDEO'){window.__rudaCurrentVideo=event.target;window.__rudaVideoActive=true;reportVideo(true);}},true);document.addEventListener('playing',function(event){if(event.target&&event.target.tagName==='VIDEO'){window.__rudaCurrentVideo=event.target;window.__rudaVideoActive=true;reportVideo(true);}},true);document.addEventListener('ended',function(event){if(event.target&&event.target.tagName==='VIDEO'){window.__rudaVideoActive=false;reportVideo(false);}},true);document.addEventListener('emptied',function(event){if(event.target&&event.target.tagName==='VIDEO'){window.__rudaVideoActive=false;reportVideo(false);}},true);}if(navigator.share===undefined){navigator.share=function(data){try{window.RudaNativeBridge.share((data&&data.title)||document.title||'',(data&&data.text)||'',(data&&data.url)||location.href);}catch(e){}return Promise.resolve();};navigator.canShare=function(){return true;};}}catch(e){}})();", null);
                }

                /* 1.6.13 主题色切换后重刷原生部件与网页注入色 */
                private void applyBrandColorToViews() {
                    /* 2.0.5：悬浮球也跟着换，否则从设置页换了色，球还是旧色 */
                    applySettingsBallTheme();
                    if (this.topProgress != null) {
                        this.topProgress.setProgressTintList(ColorStateList.valueOf(this.brandColor));
                    }
                    /* 2.0.17：三个球统一走 applyBallTheme，深色下一起变柔和 */
                    applyBallTheme(this.videoDownloadButton);
                    applyBallTheme(this.notificationBallButton);
                    if (this.loadingBrandText != null) {
                        this.loadingBrandText.setTextColor(this.brandColor);
                    }
                    if (this.loadingProgressBar != null) {
                        this.loadingProgressBar.setIndeterminateTintList(
                                ColorStateList.valueOf(this.brandColor));
                    }
                    if (this.errorRetryButton != null) {
                        this.errorRetryButton.setBackground(
                                roundedBackground(this.brandColor, dp(24)));
                    }
                    if (this.agreementCheckBox != null) {
                        this.agreementCheckBox.setButtonTintList(new ColorStateList(
                                new int[][]{new int[]{android.R.attr.state_checked}, new int[0]},
                                new int[]{this.brandColor, Color.rgb(150, 150, 150)}));
                    }
                    setSelectedTab(this.selectedTab);
                    if (this.webView != null) {
                        injectBrandSkin(this.webView);
                    }
                    AppLog.i("Theme", "brand color -> " + ThemeColor.toHex(this.brandColor));
                }

                /* 覆盖 ruda_glass.css 里的品牌色变量，含深色与卡片描边 */
                private String buildBrandOverrideCss() {
                    int primary = this.brandColor;
                    int darkPrimary = ThemeColor.primaryForDark(primary);
                    /* 深色页面站点会挂 html[dark] / .dark / .dark-mode，特异性高于 :root，
                       所以深色变量必须用同等或更高的选择器覆盖，并靠 JS 维护的 class 兜底。 */
                    String darkSelector = ":root,html.ruda-dark,html[dark],html.dark,"
                            + "html.dark-mode,html[data-theme=\"dark\"]";
                    return ":root{"
                            + "--ruda-primary:" + ThemeColor.toHex(primary) + ";"
                            + "--ruda-on-primary:" + ThemeColor.toHex(ThemeColor.onPrimary(primary)) + ";"
                            + "--ruda-soft:" + ThemeColor.toHex(ThemeColor.softColor(primary, false)) + ";"
                            + "--ruda-frame:" + ThemeColor.toRgba(ThemeColor.frameColor(primary, false)) + ";"
                            + "}"
                            + "html.ruda-dark{"
                            + "--ruda-primary:" + ThemeColor.toHex(darkPrimary) + ";"
                            + "--ruda-on-primary:" + ThemeColor.toHex(ThemeColor.onPrimary(darkPrimary)) + ";"
                            + "--ruda-soft:" + ThemeColor.toHex(ThemeColor.softColor(primary, true)) + ";"
                            + "--ruda-frame:" + ThemeColor.toRgba(ThemeColor.frameColor(primary, true)) + ";"
                            + "}"
                            + "@media (prefers-color-scheme: dark){" + darkSelector + "{"
                            + "--ruda-primary:" + ThemeColor.toHex(darkPrimary) + ";"
                            + "--ruda-on-primary:" + ThemeColor.toHex(ThemeColor.onPrimary(darkPrimary)) + ";"
                            + "--ruda-soft:" + ThemeColor.toHex(ThemeColor.softColor(primary, true)) + ";"
                            + "--ruda-frame:" + ThemeColor.toRgba(ThemeColor.frameColor(primary, true)) + ";"
                            + "}}";
                }

                /* 2.0.17：原生主题清理脚本——撤掉壳 CSS、画布改色、logo 重绘与硬编码色标记。 */
                private String buildNativeThemeReset() {
                    return "(function(){try{"
                            + "window.__rudaNativeTheme=true;"
                            + "var s=document.getElementById('ruda-brand-style');"
                            + "if(s&&s.parentNode){s.parentNode.removeChild(s);}"
                            + "if(window.__rudaCanvasObserver){try{window.__rudaCanvasObserver.disconnect();}"
                            + "catch(e){}window.__rudaCanvasObserver=null;}"
                            + "var root=document.documentElement;"
                            + "if(root){"
                            + "root.classList.remove('ruda-dark','ruda-logo-tint',"
                            + "'ruda-logo-official','ruda-logo-color');"
                            + "['--ruda-primary','--ruda-on-primary','--ruda-soft','--ruda-frame',"
                            + "'--ruda-logo-img','--ruda-logo-filter','background-color','background-image']"
                            + ".forEach(function(p){root.style.removeProperty(p);});}"
                            + "if(document.body){document.body.style.removeProperty('background-color');"
                            + "document.body.style.removeProperty('background-image');}"
                            + "var marked=document.querySelectorAll('[data-ruda-bar]');"
                            + "for(var i=0;i<marked.length;i++){marked[i].removeAttribute('data-ruda-bar');}"
                            + "['#global','#mfContainer','.feeds-page'].forEach(function(sel){"
                            + "var n=document.querySelector(sel);if(n){"
                            + "n.style.removeProperty('background-color');"
                            + "n.style.removeProperty('background-image');}});"
                            + "var header=document.querySelector("
                            + "'#global>.header-container:first-of-type>header.mask-paper');"
                            + "if(header){['background-color','background-image','backdrop-filter',"
                            + "'-webkit-backdrop-filter','box-shadow','height','min-height','max-height']"
                            + ".forEach(function(p){header.style.removeProperty(p);});}"
                            + "var container=document.querySelector('#global>.header-container:first-of-type');"
                            + "if(container){['background-color','background-image','height','min-height',"
                            + "'max-height'].forEach(function(p){container.style.removeProperty(p);});}"
                            + "var im=document.querySelector('.xhs-im-page');"
                            + "if(im){im.style.removeProperty('margin-top');im.style.removeProperty('padding-top');}"
                            + "}catch(e){}})();";
                }

                private void injectBrandSkin(WebView webView) {
                    if (webView == null) {
                        return;
                    }
                    /* 2.1.0：阅读增强 / 内容过滤 / 评论增强都在网页里跑，和外观无关，
                       所以原生主题分支之前先注入一次。 */
                    injectBoost(webView);
                    /* 2.0.17：原生主题。不注入 ruda_glass.css、品牌色覆盖、logo 重绘、
                       硬编码红条改写，网页完全保持官方原生外观；同时把已经注入的撤干净，
                       这样在设置里来回切也能立刻看到差别。 */
                    if (this.nativeTheme) {
                        webView.evaluateJavascript(buildNativeThemeReset(), null);
                        return;
                    }
                    if (this.glassCss == null) {
                        this.glassCss = readAppAsset("ruda_glass.css");
                    }
                    /* 2.0.2：payload 按（主题色 | logo 模式）缓存，且用签名避免同一页重复重写 style。
                       原来每页要注入 3 次（started/commit/finished），每次都重解析整段 CSS。 */
                    int logoMode = AppSettings.getTopLogoMode(this);
                    String brandHex = ThemeColor.toHex(this.brandColor);
                    String skinSignature = brandHex + "|" + logoMode;
                    if (this.cachedSkinQuoted == null || !skinSignature.equals(this.cachedSkinSignature)) {
                        this.cachedSkinSignature = skinSignature;
                        this.cachedSkinQuoted = JSONObject.quote(
                                this.glassCss + "\n" + buildBrandOverrideCss());
                    }
                    webView.evaluateJavascript(
                            "(function(){try{"
                                    + "window.__rudaNativeTheme=false;"
                                    + "window.__rudaLogoMode=" + logoMode + ";"
                                    + "window.__rudaPrimaryHex='" + brandHex + "';"
                                    + "var style=document.getElementById('ruda-brand-style');"
                                    + "if(!style){var parent=document.head||document.documentElement;"
                                    + "if(!parent){return;}style=document.createElement('style');"
                                    + "style.id='ruda-brand-style';parent.appendChild(style);}"
                                    + "var sig='" + skinSignature + "';"
                                    + "if(style.getAttribute('data-ruda-sig')!==sig){"
                                    + "style.setAttribute('data-ruda-sig',sig);"
                                    + "style.textContent="
                                    + this.cachedSkinQuoted + ";}"
                                    + "var applyCanvas=function(){"
                                    + "var root=document.documentElement;"
                                    + "var dark=root.hasAttribute('dark')"
                                    + "||root.classList.contains('dark')"
                                    + "||root.classList.contains('dark-mode')"
                                    + "||root.getAttribute('data-theme')==='dark'"
                                    + "||window.matchMedia('(prefers-color-scheme: dark)').matches;"
                                    + "root.classList.toggle('ruda-dark',dark);"
                                    + "var canvas=dark?'#15171b':'#ffffff';"
                                    + "root.style.setProperty('background-color',canvas,'important');"
                                    + "if(document.body){document.body.style.setProperty("
                                    + "'background-color',canvas,'important');}"
                                    + "['#global','#mfContainer','.feeds-page'].forEach(function(selector){"
                                    + "var node=document.querySelector(selector);"
                                    + "if(node){node.style.setProperty('background-color',canvas,'important');"
                                    + "node.style.setProperty('background-image','none','important');}});"
                                    + "var header=document.querySelector("
                                    + "'#global>.header-container:first-of-type>header.mask-paper');"
                                    + "var container=document.querySelector("
                                    + "'#global>.header-container:first-of-type');"
                                    + "if(header){header.style.setProperty('background-color',canvas,'important');"
                                    + "header.style.setProperty('background-image','none','important');"
                                    + "header.style.setProperty('backdrop-filter','none','important');"
                                    + "header.style.setProperty('-webkit-backdrop-filter','none','important');"
                                    + "header.style.setProperty('box-shadow','none','important');"
                                    + "header.style.setProperty('height','36px','important');"
                                    + "header.style.setProperty('min-height','36px','important');"
                                    + "header.style.setProperty('max-height','36px','important');}"
                                    + "if(container){container.style.setProperty('background-color',canvas,'important');"
                                    + "container.style.setProperty('background-image','none','important');"
                                    + "container.style.setProperty('height','36px','important');"
                                    + "container.style.setProperty('min-height','36px','important');"
                                    + "container.style.setProperty('max-height','36px','important');}"
                                    + "var im=document.querySelector('.xhs-im-page');"
                                    + "if(im){im.style.setProperty('margin-top','0','important');"
                                    + "im.style.setProperty('padding-top','0','important');}"
                                    + "};applyCanvas();"
                                    + "if(!window.__rudaCanvasObserver){"
                                    + "window.__rudaCanvasObserver=new MutationObserver(applyCanvas);"
                                    + "window.__rudaCanvasObserver.observe(document.documentElement,"
                                    + "{attributes:true,attributeFilter:['class','dark','data-theme','style']});"
                                    + "var themeMedia=window.matchMedia('(prefers-color-scheme: dark)');"
                                    + "if(themeMedia.addEventListener){themeMedia.addEventListener('change',applyCanvas);}}"
                                    + "}catch(e){try{window.RudaNativeBridge.onJsError("
                                    + "'brand skin: '+String(e&&e.message||e),location.href,0);"
                                    + "}catch(e2){}}})();",
                            null);
                    /* 硬编码的红色短条（频道选中条等）由脚本打标记后交给 CSS 改写 */
                    String sweepScript = readAppAsset("ruda_brand_sweep.js");
                    if (sweepScript != null && !sweepScript.isEmpty()) {
                        webView.evaluateJavascript(sweepScript, null);
                    }
                    /* 顶部 logo 主题色化：filter 兜底 + canvas 精确重上色 */
                    String logoTintScript = readAppAsset("ruda_logo_tint.js");
                    if (logoTintScript != null && !logoTintScript.isEmpty()) {
                        webView.evaluateJavascript(logoTintScript, null);
                    }
                }

                /* 2.1.0：把设置项拼成一份配置交给网页端脚本 */
                private String buildBoostConfig() {
                    try {
                        org.json.JSONObject config = new org.json.JSONObject();
                        config.put("clean", AppSettings.isCleanReadingEnabled(this));
                        String keywords = AppSettings.getFilterKeywords(this);
                        String authorsText = AppSettings.getFilterAuthors(this);
                        config.put("keywords", keywords);
                        config.put("authors", authorsText);
                        config.put("filterAds", AppSettings.isFilterAdsEnabled(this));
                        config.put("filterOn", !keywords.trim().isEmpty()
                                || !authorsText.trim().isEmpty()
                                || AppSettings.isFilterAdsEnabled(this));
                        config.put("hideHeader", AppSettings.isHideWebHeader(this));
                        return config.toString();
                    } catch (org.json.JSONException e) {
                        AppLog.e("Boost", "build config failed", e);
                        return "{}";
                    }
                }

                private void injectBoost(WebView webView) {
                    if (webView == null) {
                        return;
                    }
                    String script = readAppAsset("ruda_boost.js");
                    if (script == null || script.isEmpty()) {
                        return;
                    }
                    String config = buildBoostConfig();
                    /* 已经注入过的页面只推新配置并就地重跑，避免重复 setInterval */
                    webView.evaluateJavascript(
                            "(function(){window.__rudaBoostConfig=" + config + ";"
                                    + "if(window.__rudaBoostApply){"
                                    + "window.__rudaBoostApply(window.__rudaBoostConfig);return true;}"
                                    + "return false;})();",
                            null);
                    webView.evaluateJavascript(script, null);
                }

                /**
                 * 2.0.1：优先取内存缓存（onCreate 已在后台线程预热），未命中才读盘。
                 */
                private String readAppAsset(String name) {
                    synchronized (this.assetCache) {
                        String cached = this.assetCache.get(name);
                        if (cached != null) {
                            return cached;
                        }
                    }
                    String loaded = readAssetFromDisk(name);
                    synchronized (this.assetCache) {
                        this.assetCache.put(name, loaded);
                    }
                    return loaded;
                }

                private String readAssetFromDisk(String name) {
                    try (InputStream input = getAssets().open(name);
                         BufferedReader reader = new BufferedReader(
                                 new InputStreamReader(input, "UTF-8"))) {
                        StringBuilder builder = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) {
                            builder.append(line).append('\n');
                        }
                        return builder.toString();
                    } catch (Exception e) {
                        AppLog.e("UI", "read asset failed: " + name, e);
                        return "";
                    }
                }

                private void injectBottomBarAutoHide(WebView webView) {
                    if (webView == null) {
                        return;
                    }
                    boolean enabled = AppSettings.isHideBottomBarOnScroll(this);
                    webView.evaluateJavascript(
                            "(function(){try{var enabled="
                                    + (enabled ? "true" : "false")
                                    + ";window.__rudaBottomBarAutoHideEnabled=enabled;"
                                    + "var bridge=window.RudaNativeBridge;"
                                    + "if(!enabled){try{document.documentElement.classList.remove("
                                    + "'ruda-scroll-header-hidden');}catch(e){}"
                                    + "try{bridge.onPageScrollDirection(false);}"
                                    + "catch(e){}return;}"
                                    + "if(window.__rudaBottomBarAutoHideHooked){return;}"
                                    + "window.__rudaBottomBarAutoHideHooked=true;"
                                    + "var style=document.getElementById('ruda-auto-hide-style');"
                                    + "if(!style){var parent=document.head||document.documentElement;"
                                    + "if(parent){style=document.createElement('style');"
                                    + "style.id='ruda-auto-hide-style';parent.appendChild(style);"
                                    + "style.textContent=\"html.ruda-scroll-header-hidden "
                                    + "#global>.header-container:first-of-type,"
                                    + "html.ruda-scroll-header-hidden "
                                    + "#global>.header-container:first-of-type>header.mask-paper"
                                    + "{height:0!important;min-height:0!important;max-height:0!important;"
                                    + "padding-top:0!important;padding-bottom:0!important;margin:0!important;"
                                    + "overflow:hidden!important;opacity:0!important;"
                                    + "pointer-events:none!important;transition:none!important;}\";}}"
                                    + "var lastY=Math.max(window.scrollY||0,"
                                    + "document.documentElement?document.documentElement.scrollTop:0,"
                                    + "document.body?document.body.scrollTop:0);"
                                    + "var lastHidden=false;var ticking=false;var scrollTarget=window;"
                                    + "var readY=function(target){if(target===window||target===document){"
                                    + "return Math.max(window.scrollY||0,"
                                    + "document.documentElement?document.documentElement.scrollTop:0,"
                                    + "document.body?document.body.scrollTop:0);}"
                                    + "return target?target.scrollTop||0:0;};"
                                    + "var report=function(hide){if(hide!==lastHidden){"
                                    + "lastHidden=hide;"
                                    + "try{bridge.onPageScrollDirection(hide);}catch(e){}}};"
                                    + "var schedule=function(target){"
                                    + "if(!window.__rudaBottomBarAutoHideEnabled){return;}"
                                    + "if(target!==scrollTarget){scrollTarget=target;lastY=readY(target);return;}"
                                    + "if(ticking){return;}ticking=true;"
                                    + "requestAnimationFrame(function(){var y=readY(target);"
                                    + "var delta=y-lastY;"
                                    + "if(y<18){report(false);}"
                                    + "else if(delta>10&&y>70){report(true);}"
                                    + "else if(delta<-6){report(false);}"
                                    + "lastY=y;ticking=false;});};"
                                    + "window.addEventListener('scroll',function(){schedule(window);},"
                                    + "{passive:true});"
                                    + "document.addEventListener('scroll',function(event){"
                                    + "if(event.target&&event.target.nodeType===1){"
                                    + "schedule(event.target);}},true);"
                                    + "report(false);"
                                    + "}catch(e){try{window.RudaNativeBridge.onJsError("
                                    + "'bottom bar auto hide: '+String(e&&e.message||e),"
                                    + "location.href,0);}catch(e2){}}})();",
                            null);
                }

                private void injectProfileNavigationGuard(WebView webView) {
                    if (webView == null) {
                        return;
                    }
                    webView.evaluateJavascript(
                            "(function(){if(window.__rudaProfileNavHooked){return;}"
                                    + "window.__rudaProfileNavHooked=true;"
                                    + "document.addEventListener('click',function(event){"
                                    + "var target=event.target;"
                                    + "var link=target&&target.closest"
                                    + "?target.closest('a[href*=\"/user/profile/\"]'):null;"
                                    + "if(!link){return;}try{"
                                    + "var url=new URL(link.href,location.href);"
                                    + "var host=url.hostname.toLowerCase();"
                                    + "if((host==='xiaohongshu.com'||host.endsWith('.xiaohongshu.com'))"
                                    + "&&url.pathname.indexOf('/user/profile/')===0){"
                                    + "event.preventDefault();event.stopImmediatePropagation();"
                                    + "window.RudaNativeBridge.openUserProfile(url.href);"
                                    + "}}catch(e){}},true);})();",
                            null);
                }

                private void injectNoteDownloadGuard(WebView webView) {
                    if (webView == null) {
                        return;
                    }
                    String script = readAppAsset("ruda_download_guard.js");
                    if (script == null || script.isEmpty()) {
                        AppLog.e("Download", "download guard asset missing", null);
                        return;
                    }
                    webView.evaluateJavascript(script, null);
                }

/* 4371 */      final class RouteChangedRunnable implements Runnable {
                    private final String url;

/* 4372 */          RouteChangedRunnable(String str) {
/* 4374 */              this.url = str;
                    }

                    @Override // java.lang.Runnable
/* 4378 */          public void run() {
/* 88 */                MainActivity.this.onWebRouteChanged(this.url);
                    }
                }

/* 4384 */      final class SpaNavigationFallback implements Runnable {
                    private final int token;

/* 4385 */          SpaNavigationFallback(int i) {
/* 4387 */              this.token = i;
                    }

                    @Override // java.lang.Runnable
/* 4391 */          public void run() {
/* 88 */                if (this.token == MainActivity.this.tabNavigationToken && MainActivity.this.pendingSpaUrl != null) {
/* 88 */                    if (MainActivity.this.webView == null) {
/* 88 */                        MainActivity.this.clearPendingSpaNavigation();
/* 4397 */                      return;
                            }
/* 88 */                    String str = MainActivity.this.pendingSpaUrl;
/* 88 */                    MainActivity.this.clearPendingSpaNavigation();
/* 88 */                    MainActivity.this.topProgress.setIndeterminate(false);
/* 88 */                    MainActivity.this.topProgress.setVisibility(MainActivity.BLOB_PREPARING);
/* 88 */                    MainActivity.this.webView.loadUrl(str);
                        }
                    }
                }

/* 4408 */      final class SpaNavigationResultRunnable implements Runnable {
                    private final boolean success;

/* 4409 */          SpaNavigationResultRunnable(boolean z) {
/* 4411 */              this.success = z;
                    }

                    @Override // java.lang.Runnable
/* 4415 */          public void run() {
/* 88 */                MainActivity.this.onSpaNavigationResult(this.success);
                    }
                }

/* 4421 */      final class ThemeChangedRunnable implements Runnable {
                    private final boolean dark;

/* 4422 */          ThemeChangedRunnable(boolean z) {
/* 4424 */              this.dark = z;
                    }

                    @Override // java.lang.Runnable
/* 4428 */          public void run() {
                // 日夜由三档设置说了算，网页主题变化不覆盖。
                AppLog.i("Theme", "web theme ignored -> " + this.dark);
                    }
                }

/* 4434 */      final class PopupDestroyRunnable implements Runnable {
                    private final WebView popup;

/* 4435 */          PopupDestroyRunnable(WebView webView) {
/* 4437 */              this.popup = webView;
                    }

                    @Override // java.lang.Runnable
/* 4442 */          public void run() {
                        try {
/* 4443 */                  this.popup.destroy();
                        } catch (Exception e) {
                        }
                    }
                }

/* 4450 */      final class ToastRunnable implements Runnable {
                    private final String message;

/* 4451 */          ToastRunnable(String str) {
/* 4453 */              this.message = str;
                    }

                    @Override // java.lang.Runnable
/* 4457 */          public void run() {
                        /* 2.0.2：下载等后台任务可能在界面销毁后才回调 */
                        if (MainActivity.this.isFinishing() || MainActivity.this.isDestroyed()) {
                            return;
                        }
/* 4461 */              Toast.makeText(MainActivity.this, this.message, MainActivity.BLOB_READY).show();
                    }
                }

/* 4468 */      final class VideoPlaybackRunnable implements Runnable {
                    private final boolean active;
                    private final String name;
                    private final String url;

/* 4469 */          VideoPlaybackRunnable(boolean z, String str, String str2) {
/* 4471 */              this.active = z;
/* 4472 */              this.url = str;
/* 4473 */              this.name = str2;
                    }

                    @Override // java.lang.Runnable
/* 4477 */          public void run() {
/* 4478 */              if (this.active) {
/* 88 */                    MainActivity.this.currentVideoUrl = this.url;
/* 88 */                    MainActivity.this.currentVideoName = this.name;
/* 4481 */                  if (this.url != null && this.url.startsWith("http") && !MainActivity.this.isAudioUrl(this.url) && !this.url.toLowerCase(Locale.ROOT).contains(".m3u8")) {
/* 88 */                        MainActivity.this.lastVideoMediaUrl = this.url;
                            }
/* 88 */                    if (MainActivity.this.notePageActive) {
/* 88 */                        MainActivity.this.showVideoDownloadButton();
/* 4495 */                      return;
                            }
/* 4495 */                  return;
                        }
/* 88 */                MainActivity.this.currentVideoUrl = null;
/* 88 */                MainActivity.this.currentVideoName = null;
/* 88 */                MainActivity.this.updateFloatingBallForUrl(MainActivity.this.webView != null ? MainActivity.this.webView.getUrl() : null);
                    }
                }

/* 4496 */      final class VideoButtonTouchListener implements View.OnTouchListener {
                    private boolean dragging;
                    private final Runnable longPressRunnable = new Runnable() { // from class: com.ruda.app.MainActivity.VideoButtonTouchListener.1
                        @Override // java.lang.Runnable
/* 4509 */              public void run() {
/* 4498 */                  if (VideoButtonTouchListener.this.target != null && !VideoButtonTouchListener.this.dragging) {
/* 4498 */                      VideoButtonTouchListener.this.longPressTriggered = true;
/* 4498 */                      VideoButtonTouchListener.this.target.performLongClick();
                            }
                        }
                    };
                    private boolean longPressTriggered;
                    private int startLeft;
                    private int startTop;
                    private float startX;
                    private float startY;
                    private View target;

/* 4497 */          VideoButtonTouchListener() {
                    }

                    @Override // android.view.View.OnTouchListener
/* 4518 */          public boolean onTouch(View view, MotionEvent motionEvent) {
/* 4520 */              FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) view.getLayoutParams();
                        switch (motionEvent.getActionMasked()) {
                            case MainActivity.BLOB_PREPARING /* 0 */:
/* 4523 */                      this.startX = motionEvent.getRawX();
/* 4524 */                      this.startY = motionEvent.getRawY();
/* 4525 */                      this.startLeft = view.getLeft();
/* 4526 */                      this.startTop = view.getTop();
/* 4527 */                      this.dragging = false;
/* 4528 */                      this.longPressTriggered = false;
/* 4529 */                      this.target = view;
/* 2.0.9 */                        Haptics.play(view.getContext(), Haptics.TAP);
/* 4530 */                      layoutParams.gravity = 8388659;
/* 4531 */                      layoutParams.leftMargin = this.startLeft;
/* 4532 */                      layoutParams.topMargin = this.startTop;
/* 4533 */                      layoutParams.rightMargin = MainActivity.BLOB_PREPARING;
/* 4534 */                      layoutParams.bottomMargin = MainActivity.BLOB_PREPARING;
/* 4535 */                      view.setLayoutParams(layoutParams);
/* 4536 */                      view.postDelayed(this.longPressRunnable, 550L);
                                return true;
                            case MainActivity.BLOB_READY /* 1 */:
/* 4563 */                      view.removeCallbacks(this.longPressRunnable);
/* 4564 */                      if (!this.dragging && !this.longPressTriggered) {
/* 4565 */                          view.performClick();
                                }
/* 4567 */                      this.target = null;
/* 4568 */                      this.longPressTriggered = false;
                                return true;
                            case MainActivity.BLOB_FAILED /* 2 */:
/* 4539 */                      float rawX = motionEvent.getRawX() - this.startX;
/* 4540 */                      float rawY = motionEvent.getRawY() - this.startY;
                                if (Math.abs(rawX) > MainActivity.this.dp(6) || Math.abs(rawY) > MainActivity.this.dp(6)) {
/* 4542 */                          this.dragging = true;
/* 4543 */                          view.removeCallbacks(this.longPressRunnable);
                                }
/* 4545 */                      if (!this.dragging || !MainActivity.this.floatingBallDraggable) {
                                    return true;
                                }
/* 4549 */                      int iMax = Math.max(MainActivity.BLOB_PREPARING, MainActivity.this.contentHost.getWidth() - view.getWidth());
/* 4551 */                      int iMax2 = Math.max(MainActivity.BLOB_PREPARING, MainActivity.this.contentHost.getHeight() - view.getHeight());
/* 4553 */                      layoutParams.leftMargin = Math.max(MainActivity.BLOB_PREPARING, Math.min(iMax, this.startLeft + ((int) rawX)));
/* 4556 */                      layoutParams.topMargin = Math.max(MainActivity.BLOB_PREPARING, Math.min(iMax2, this.startTop + ((int) rawY)));
/* 4559 */                      view.setLayoutParams(layoutParams);
                                return true;
                            case 3:
/* 4571 */                      view.removeCallbacks(this.longPressRunnable);
/* 4572 */                      this.target = null;
/* 4573 */                      this.longPressTriggered = false;
                                return true;
                            default:
                                return false;
                        }
                    }
                }

/* 4579 */      final class SettingsBallTouchListener implements View.OnTouchListener {
                    private boolean dragging;
                    private boolean longPressTriggered;
                    private View target;
                    private int startLeft;
                    private int startTop;
                    private float startX;
                    private float startY;
                    /* 2.1.1：OnTouchListener 一返回 true，View 自己的长按检测就永远不会启动，
                       设置球的长按（打开笔记工具）一直是死的。这里自己起一个计时器补上。 */
                    private final Runnable longPressRunnable = new Runnable() {
                        @Override // java.lang.Runnable
                        public void run() {
                            if (SettingsBallTouchListener.this.target != null
                                    && !SettingsBallTouchListener.this.dragging) {
                                SettingsBallTouchListener.this.longPressTriggered = true;
                                SettingsBallTouchListener.this.target.performLongClick();
                            }
                        }
                    };

/* 4580 */          SettingsBallTouchListener() {
                    }

                    @Override // android.view.View.OnTouchListener
/* 4589 */          public boolean onTouch(View view, MotionEvent motionEvent) {
/* 4591 */              FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) view.getLayoutParams();
                        switch (motionEvent.getActionMasked()) {
                            case MainActivity.BLOB_PREPARING /* 0 */:
/* 4594 */                      this.startX = motionEvent.getRawX();
/* 4595 */                      this.startY = motionEvent.getRawY();
/* 4596 */                      this.startLeft = view.getLeft();
/* 4597 */                      this.startTop = view.getTop();
/* 4598 */                      this.dragging = false;
                                this.longPressTriggered = false;
                                this.target = view;
                                /* 2.0.17：设置球按下去也给一下反馈 */
                                Haptics.play(view.getContext(), Haptics.TAP);
/* 4599 */                      layoutParams.gravity = 8388659;
/* 4600 */                      layoutParams.leftMargin = this.startLeft;
/* 4601 */                      layoutParams.topMargin = this.startTop;
/* 4602 */                      layoutParams.rightMargin = MainActivity.BLOB_PREPARING;
/* 4603 */                      layoutParams.bottomMargin = MainActivity.BLOB_PREPARING;
/* 4604 */                      view.setLayoutParams(layoutParams);
                                view.postDelayed(this.longPressRunnable, 420L);
                                return true;
                            case MainActivity.BLOB_READY /* 1 */:
                                view.removeCallbacks(this.longPressRunnable);
/* 4631 */                      if (!this.dragging && !this.longPressTriggered) {
/* 4632 */                          view.performClick();
                                }
/* 4634 */                      this.dragging = false;
                                this.target = null;
                                this.longPressTriggered = false;
                                return true;
                            case MainActivity.BLOB_FAILED /* 2 */:
/* 4607 */                      float rawX = motionEvent.getRawX() - this.startX;
/* 4608 */                      float rawY = motionEvent.getRawY() - this.startY;
                                if (Math.abs(rawX) > MainActivity.this.dp(6) || Math.abs(rawY) > MainActivity.this.dp(6)) {
/* 4611 */                          this.dragging = true;
                                    view.removeCallbacks(this.longPressRunnable);
                                }
/* 4613 */                      if (!this.dragging || !MainActivity.this.settingsBallDraggable) {
                                    return true;
                                }
/* 4617 */                      int iMax = Math.max(MainActivity.BLOB_PREPARING, MainActivity.this.contentHost.getWidth() - view.getWidth());
/* 4619 */                      int iMax2 = Math.max(MainActivity.BLOB_PREPARING, MainActivity.this.contentHost.getHeight() - view.getHeight());
/* 4621 */                      layoutParams.leftMargin = Math.max(MainActivity.BLOB_PREPARING, Math.min(iMax, this.startLeft + ((int) rawX)));
/* 4624 */                      layoutParams.topMargin = Math.max(MainActivity.BLOB_PREPARING, Math.min(iMax2, this.startTop + ((int) rawY)));
/* 4627 */                      view.setLayoutParams(layoutParams);
                                return true;
                            case 3:
                                view.removeCallbacks(this.longPressRunnable);
/* 4637 */                      this.dragging = false;
                                this.target = null;
                                this.longPressTriggered = false;
                                return true;
                            default:
                                return false;
                        }
                    }
                }

/* 2.0.17 */  final class NotificationBallTouchListener implements View.OnTouchListener {
                    private boolean dragging;
                    private int startLeft;
                    private int startTop;
                    private float startX;
                    private float startY;

/* 2.0.17 */      NotificationBallTouchListener() {
                    }

                    @Override // android.view.View.OnTouchListener
                    public boolean onTouch(View view, MotionEvent motionEvent) {
                        FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) view.getLayoutParams();
                        switch (motionEvent.getActionMasked()) {
                            case MainActivity.BLOB_PREPARING /* 0 */:
                                this.startX = motionEvent.getRawX();
                                this.startY = motionEvent.getRawY();
                                this.startLeft = view.getLeft();
                                this.startTop = view.getTop();
                                this.dragging = false;
                                layoutParams.gravity = 8388659;
                                layoutParams.leftMargin = this.startLeft;
                                layoutParams.topMargin = this.startTop;
                                layoutParams.rightMargin = MainActivity.BLOB_PREPARING;
                                layoutParams.bottomMargin = MainActivity.BLOB_PREPARING;
                                view.setLayoutParams(layoutParams);
                                Haptics.play(view.getContext(), Haptics.TAP);
                                return true;
                            case MainActivity.BLOB_READY /* 1 */:
                                if (!this.dragging) {
                                    view.performClick();
                                }
                                this.dragging = false;
                                return true;
                            case MainActivity.BLOB_FAILED /* 2 */:
                                float rawX = motionEvent.getRawX() - this.startX;
                                float rawY = motionEvent.getRawY() - this.startY;
                                if (Math.abs(rawX) > MainActivity.this.dp(6)
                                        || Math.abs(rawY) > MainActivity.this.dp(6)) {
                                    this.dragging = true;
                                }
                                if (!this.dragging) {
                                    return true;
                                }
                                int iMax = Math.max(MainActivity.BLOB_PREPARING,
                                        MainActivity.this.contentHost.getWidth() - view.getWidth());
                                int iMax2 = Math.max(MainActivity.BLOB_PREPARING,
                                        MainActivity.this.contentHost.getHeight() - view.getHeight());
                                layoutParams.leftMargin = Math.max(MainActivity.BLOB_PREPARING,
                                        Math.min(iMax, this.startLeft + ((int) rawX)));
                                layoutParams.topMargin = Math.max(MainActivity.BLOB_PREPARING,
                                        Math.min(iMax2, this.startTop + ((int) rawY)));
                                view.setLayoutParams(layoutParams);
                                return true;
                            case 3:
                                this.dragging = false;
                                return true;
                            default:
                                return false;
                        }
                    }
                }

/* 4643 */      final class NoteImagesLongClickListener implements View.OnLongClickListener {
/* 4644 */          NoteImagesLongClickListener() {
                    }

                    @Override // android.view.View.OnLongClickListener
/* 4647 */          public boolean onLongClick(View view) {
/* 4648 */              view.performHapticFeedback(MainActivity.BLOB_PREPARING);
/* 2.1.8 */            MainActivity.this.downloadNoteImagesLikeBall();
/* 4655 */              return true;
                    }
                }

/* 4662 */      final class MediaFetchFailedRunnable implements Runnable {
                    private final String mimeType;
                    private final String name;
                    private final String url;

/* 4663 */          MediaFetchFailedRunnable(String str, String str2, String str3) {
/* 4665 */              this.url = str;
/* 4666 */              this.name = str2;
/* 4667 */              this.mimeType = str3;
                    }

                    @Override // java.lang.Runnable
/* 4671 */          public void run() {
/* 88 */                MainActivity.this.enqueueMediaFallback(this.url, this.name, this.mimeType);
                    }
                }

/* 4690 */      final class NativeMediaDownloadTask implements Runnable {
                    private final String cookie;
                    private final String fileName;
                    private final DownloadStore.Item item;
                    private final String mimeType;
                    private final String referer;
                    private final String url;
                    private final String userAgent;

/* 4691 */          NativeMediaDownloadTask(String str, String str2, String str3, String str4, String str5, String str6, DownloadStore.Item item) {
/* 4693 */              this.url = str;
/* 4694 */              this.fileName = str2;
/* 4695 */              this.mimeType = str3;
/* 4696 */              this.referer = str4;
/* 4697 */              this.userAgent = str5;
/* 4698 */              this.cookie = str6;
/* 4699 */              this.item = item;
                    }

                    @Override // java.lang.Runnable
    /* 4703 */          public void run() {
/* 88 */                MainActivity.this.performHttpDownload(this.url, this.fileName, this.mimeType, this.referer, this.userAgent, this.cookie, this.item);
                    }
                }

/* 4733 */      final class MuxedMediaDownloadTask implements Runnable {
                    private final String audioCookie;
                    private final String audioUrl;
                    private final String fileName;
                    private final DownloadStore.Item item;
                    private final String mimeType;
                    private final String referer;
                    private final String userAgent;
                    private final String videoCookie;
                    private final String videoUrl;

/* 4734 */          MuxedMediaDownloadTask(String str, String str2, String str3, String str4, String str5, String str6, String str7, String str8, DownloadStore.Item item) {
/* 4736 */              this.videoUrl = str;
/* 4737 */              this.audioUrl = str2;
/* 4738 */              this.fileName = str3;
/* 4739 */              this.mimeType = str4;
/* 4740 */              this.referer = str5;
/* 4741 */              this.userAgent = str6;
/* 4742 */              this.videoCookie = str7;
/* 4743 */              this.audioCookie = str8;
/* 4744 */              this.item = item;
                    }

                    /* JADX WARN: Code duplicated, block: B:64:0x015b  */
                    /* JADX WARN: Code duplicated, block: B:67:0x019e  */
                    /* JADX WARN: Code duplicated, block: B:69:0x01a3  */
                    /* JADX WARN: Code duplicated, block: B:75:0x01af  */
                    /* JADX WARN: Code duplicated, block: B:77:0x01b4  */
                    /* JADX WARN: Code duplicated, block: B:79:0x01b9  */
                    /* JADX WARN: Code duplicated, block: B:96:? A[RETURN, SYNTHETIC] */
                    @Override // java.lang.Runnable
/* 4748 */          public void run() {
                        File videoTemp = null;
                        File audioTemp = null;
                        File muxedTemp = null;
                        try {
/* 88 */                    videoTemp = MainActivity.this.downloadTempMedia(
                                    this.videoUrl, "ruda-video-", ".tmp", this.referer,
                                    this.userAgent, this.videoCookie, this.item, 0L);
                            File selectedFile;
                            boolean muxSucceeded = false;
                            String muxWarning = null;
                            if (MainActivity.this.hasMediaTrack(videoTemp, "audio/")) {
                                selectedFile = videoTemp;
                            } else {
/* 88 */                        audioTemp = MainActivity.this.downloadTempMedia(
                                        this.audioUrl, "ruda-audio-", ".tmp", this.referer,
                                        this.userAgent, this.audioCookie, this.item, videoTemp.length());
/* 88 */                        if (!MainActivity.this.hasMediaTrack(audioTemp, "audio/")) {
/* 4777 */                              throw new IllegalStateException("音频文件没有声音轨");
                                    }
/* 4779 */                          muxedTemp = File.createTempFile(
                                            "ruda-mux-", ".mp4", MainActivity.this.getCacheDir());
                                    try {
/* 88 */                                MainActivity.this.muxVideoAndAudio(videoTemp, audioTemp, muxedTemp);
                                        if (muxedTemp.length() <= 0) {
/* 4783 */                                  throw new IllegalStateException("合并后的文件为空");
                                        }
/* 4794 */                              muxSucceeded = true;
                                        selectedFile = muxedTemp;
                                    } catch (Exception e) {
/* 4788 */                              muxWarning = e.getMessage();
/* 4789 */                              AppLog.e("Download", "audio mux failed video="
                                                + AppLog.safeUrl(this.videoUrl) + " audio="
                                                + AppLog.safeUrl(this.audioUrl), e);
                                        selectedFile = videoTemp;
                                    }
                            }
/* 88 */                    MainActivity.this.saveTempMediaToDownloads(
                                    selectedFile, this.fileName, this.mimeType, this.item);
/* 4797 */                  if (muxSucceeded) {
/* 2.0.9 */                        Haptics.play(MainActivity.this, Haptics.DONE);
/* 88 */                        MainActivity.this.showToast("已保存并合并声音：" + this.fileName);
                                } else if (muxWarning != null) {
/* 88 */                        MainActivity.this.showToast("已保存无声视频（声音合并失败）：" + this.fileName);
                                } else {
/* 88 */                        MainActivity.this.showToast("已保存到 下载/ruda：" + this.fileName);
                                }
                        } catch (Exception e) {
/* 4805 */                  String message = e.getMessage();
/* 4807 */                  if (message == null || message.isEmpty()) {
                                message = "下载或合并失败";
                            }
/* 4809 */                  DownloadStore.failed(this.item, message);
/* 4749 */                  AppLog.e("Download", "muxed failed file=" + this.fileName
                                    + " error=" + message, e);
/* 2.0.9 */                  Haptics.play(MainActivity.this, Haptics.FAIL);
/* 88 */                    MainActivity.this.showToast("下载失败：" + message);
                        } finally {
/* 4816 */                  if (videoTemp != null) {
/* 4817 */                      videoTemp.delete();
                            }
/* 4819 */                  if (audioTemp != null) {
/* 4820 */                      audioTemp.delete();
                            }
/* 4822 */                  if (muxedTemp != null) {
/* 4823 */                      muxedTemp.delete();
                            }
                        }
                    }                }

/* 4833 */      static final class MuxTrackReader {
                    final ByteBuffer buffer;
                    final MediaExtractor extractor;
                    boolean hasSample;
                    final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

/* 4834 */          MuxTrackReader(MediaExtractor mediaExtractor, MediaFormat mediaFormat) {
/* 4836 */              this.extractor = mediaExtractor;
/* 4839 */              int iMax = 1048576;
                        try {
/* 4839 */                  iMax = Math.max(1048576, mediaFormat.getInteger("max-input-size"));
                        } catch (Exception e) {
                        }
/* 4845 */              this.buffer = ByteBuffer.allocateDirect(Math.min(iMax, 16777216));
                    }

/* 4848 */          void readNext() {
/* 4849 */              this.buffer.clear();
/* 4850 */              int sampleData = this.extractor.readSampleData(this.buffer, MainActivity.BLOB_PREPARING);
/* 4851 */              if (sampleData < 0) {
/* 4852 */                  this.hasSample = false;
                        } else {
/* 4855 */                  this.info.set(MainActivity.BLOB_PREPARING, sampleData, this.extractor.getSampleTime(), this.extractor.getSampleFlags());
/* 4860 */                  this.hasSample = true;
                        }
                    }

/* 4863 */          void advance() {
/* 4864 */              if (!this.extractor.advance()) {
/* 4865 */                  this.hasSample = false;
                        } else {
/* 4868 */                  readNext();
                        }
                    }
                }

/* 4875 */      final class DownloadMediaRunnable implements Runnable {
                    private final String mimeType;
                    private final String name;
                    private final String url;

/* 4876 */          DownloadMediaRunnable(String str, String str2, String str3) {
/* 4878 */              this.url = str;
/* 4879 */              this.name = str2;
/* 4880 */              this.mimeType = str3;
                    }

                    @Override // java.lang.Runnable
/* 4884 */          public void run() {
/* 4885 */              if (this.url == null || this.url.isEmpty()) {
/* 4886 */                  return;
                        }
/* 4888 */              if (this.url.startsWith("blob:") || this.url.startsWith("data:")) {
/* 88 */                    MainActivity.this.startBlobTransferFromPage(this.url, this.name, this.mimeType);
                        } else {
/* 88 */                    MainActivity.this.startNativeMediaDownload(this.url, this.name, this.mimeType);
                        }
                    }
                }

/* 4897 */      final class NoteImagesDownloadRunnable implements Runnable {
                    private final String json;

/* 4898 */          NoteImagesDownloadRunnable(String str) {
/* 4900 */              this.json = str;
                    }

                    @Override // java.lang.Runnable
/* 4904 */          public void run() {
/* 88 */                if (MainActivity.this.webView == null || !MainActivity.this.isNotePageUrl(MainActivity.this.webView.getUrl())) {
/* 4906 */                  return;
                        }
                        int queued = 0;
                        try {
                            JSONArray jSONArray = new JSONArray(this.json == null ? "[]" : this.json);
/* 4911 */                  int iMin = Math.min(jSONArray.length(), 30);
                            for (int i2 = 0; i2 < iMin; i2++) {
/* 4913 */                          String strOptString = jSONArray.optString(i2, "");
/* 4914 */                          if (strOptString.startsWith("http://") || strOptString.startsWith("https://")) {
/* 4917 */                              String strGuessFileName = URLUtil.guessFileName(strOptString, null, "image/jpeg");
/* 4919 */                              if (strGuessFileName == null || strGuessFileName.isEmpty() || strGuessFileName.startsWith("downloadfile")) {
/* 4922 */                                  strGuessFileName = "ruda_note_" + (i2 + MainActivity.BLOB_READY) + ".jpg";
                                        }
/* 88 */                                MainActivity.this.startNativeMediaDownload(strOptString, strGuessFileName, null);
/* 4925 */                              queued++;
                                    }
                                }
                        } catch (Exception e) {
/* 4905 */                  AppLog.e("Download", "download note images failed", e);
                        }
/* 4930 */              if (queued > 0) {
/* 4934 */                  Toast.makeText(MainActivity.this, "已开始下载 " + queued + " 张图片", Toast.LENGTH_SHORT).show();
/* 4905 */                  AppLog.i("Download", "note images queued=" + queued);
                        } else {
/* 4940 */                  Toast.makeText(MainActivity.this, "未找到可下载图片", Toast.LENGTH_SHORT).show();
                        }
                    }
                }

/* 4943 */      static final class DownloadOutput {
                    File file;
                    Uri mediaUri;
                    OutputStream outputStream;

/* 4944 */          DownloadOutput() {
                    }
                }

/* 4962 */      static final class BlobTransferRequest {
                    volatile boolean cancelled;
                    final String fileName;
                    final DownloadStore.Item item;
                    final String mimeType;
                    volatile BlobDownloadSession session;
                    volatile int status = MainActivity.BLOB_PREPARING;
                    final long totalSize;

/* 4963 */          BlobTransferRequest(String str, String str2, long j, DownloadStore.Item item) {
/* 4965 */              this.fileName = str;
/* 4966 */              this.mimeType = str2;
/* 4967 */              this.totalSize = j;
/* 4968 */              this.item = item;
                    }
                }

/* 4973 */      final class BlobPrepareTask implements Runnable {
                    private final BlobTransferRequest request;

/* 4974 */          BlobPrepareTask(BlobTransferRequest blobTransferRequest) {
/* 4976 */              this.request = blobTransferRequest;
                    }

                    @Override // java.lang.Runnable
/* 4980 */          public void run() {
                        if (!this.request.cancelled) {
                            try {
/* 88 */                        DownloadOutput downloadOutputOpenDownloadOutput = MainActivity.this.openDownloadOutput(this.request.fileName, this.request.mimeType);
/* 4987 */                      if (this.request.cancelled) {
/* 88 */                            MainActivity.this.deleteDownloadOutput(downloadOutputOpenDownloadOutput);
/* 4989 */                          return;
                                }
/* 4991 */                      this.request.session = new BlobDownloadSession(this.request.fileName, this.request.mimeType, downloadOutputOpenDownloadOutput.outputStream, downloadOutputOpenDownloadOutput.mediaUri, downloadOutputOpenDownloadOutput.file, this.request.item, this.request.totalSize);
/* 4999 */                      this.request.status = MainActivity.BLOB_READY;
/* 4981 */                      AppLog.i("Download", "blob ready file=" + this.request.fileName);
                            } catch (Exception e) {
/* 5004 */                      this.request.status = MainActivity.BLOB_FAILED;
/* 5005 */                      DownloadStore.failed(this.request.item, e.getMessage());
/* 4981 */                      AppLog.e("Download", "blob prepare failed", e);
/* 88 */                        MainActivity.this.showToast("保存失败：" + e.getMessage());
                            }
                        }
                    }
                }

/* 5013 */      final class BlobFinalizeTask implements Runnable {
                    private final BlobDownloadSession session;

/* 5014 */          BlobFinalizeTask(BlobDownloadSession blobDownloadSession) {
/* 5016 */              this.session = blobDownloadSession;
                    }

                    @Override // java.lang.Runnable
/* 5020 */          public void run() {
/* 88 */                MainActivity.this.finalizeBlobSession(this.session);
                    }
                }

/* 5026 */      final class BlobCleanupTask implements Runnable {
                    private final BlobDownloadSession session;

/* 5027 */          BlobCleanupTask(BlobDownloadSession blobDownloadSession) {
/* 5029 */              this.session = blobDownloadSession;
                    }

                    @Override // java.lang.Runnable
/* 5033 */          public void run() {
/* 88 */                MainActivity.this.cleanupBlobSession(this.session);
                    }
                }

/* 5053 */      static final class BlobDownloadSession {
                    long bytesWritten;
                    final File file;
                    final String fileName;
                    final Uri mediaUri;
                    final String mimeType;
                    final OutputStream outputStream;
                    final DownloadStore.Item storeItem;
                    final long totalSize;

/* 5054 */          BlobDownloadSession(String str, String str2, OutputStream outputStream, Uri uri, File file, DownloadStore.Item item, long j) {
/* 5056 */              this.fileName = str;
/* 5057 */              this.mimeType = str2;
/* 5058 */              this.outputStream = outputStream;
/* 5059 */              this.mediaUri = uri;
/* 5060 */              this.file = file;
/* 5061 */              this.storeItem = item;
/* 5062 */              this.totalSize = j;
                    }
                }

/* 5067 */      final class ProfileOpenRunnable implements Runnable {
                    private final String userId;

/* 5068 */          ProfileOpenRunnable(String str) {
/* 5070 */              this.userId = str;
                    }

                    @Override // java.lang.Runnable
/* 5074 */          public void run() {
/* 88 */                MainActivity.this.openProfileById(this.userId);
                    }
                }

/* 5080 */      final class ProfileFallbackRunnable implements Runnable {
                    private final String status;

/* 5081 */          ProfileFallbackRunnable(String str) {
/* 5083 */              this.status = str;
                    }

                    @Override // java.lang.Runnable
/* 5087 */          public void run() {
/* 5088 */              if ("clicked".equals(this.status)) {
/* 88 */                    MainActivity.this.setSelectedTab(Tab.ME);
/* 5090 */                  return;
                        }
/* 5092 */              if ("login".equals(this.status)) {
/* 5096 */                  Toast.makeText(MainActivity.this, "请先在网页中完成登录", MainActivity.BLOB_PREPARING).show();
                        } else if ("missing".equals(this.status) || "error".equals(this.status)) {
/* 5103 */                  Toast.makeText(MainActivity.this, "暂时无法打开个人主页，请刷新页面后重试", MainActivity.BLOB_PREPARING).show();
                        }
                    }
                }

/* 5106 */      final class NativeBridge {
/* 5107 */          NativeBridge() {
                    }

                    @JavascriptInterface
/* 2.1.0 */          public void noteToolkit(final String action, final String payload) {
                        MainActivity.this.runOnUiThread(new Runnable() {
                            @Override // java.lang.Runnable
                            public void run() {
                                NoteToolkit.handlePayload(MainActivity.this, action, payload);
                            }
                        });
                    }

                    @JavascriptInterface
/* 5110 */          public void onJsError(String str, String str2, int i) {
/* 5111 */              AppLog.e("JS", str + " @ " + str2 + ":" + i, null);
                    }

                    @JavascriptInterface
/* 5118 */          public void share(String str, String str2, String str3) {
/* 5119 */              MainActivity.this.runOnUiThread(MainActivity.this.new ShareRunnable(str, str2, str3));
                    }

                    @JavascriptInterface
/* 5123 */          public boolean beginBlobDownload(String str, String str2, long j) {
/* 88 */                return MainActivity.this.beginBlobSession(str, str2, j);
                    }

                    @JavascriptInterface
/* 5128 */          public int getBlobDownloadStatus() {
/* 88 */                return MainActivity.this.currentBlobStatus();
                    }

                    @JavascriptInterface
/* 5133 */          public void appendBlobChunk(String str) {
/* 88 */                MainActivity.this.appendBlobSession(str);
                    }

                    @JavascriptInterface
/* 5138 */          public void finishBlobDownload() {
/* 88 */                MainActivity.this.finishBlobSession();
                    }

                    @JavascriptInterface
/* 5143 */          public void cancelBlobDownload() {
/* 88 */                MainActivity.this.cancelBlobSession(false);
                    }

                    @JavascriptInterface
/* 5148 */          public void onVideoPlaybackChanged(boolean z, String str, String str2) {
/* 5149 */              AppLog.i("Video", "playback active=" + z + " url=" + AppLog.safeUrl(str));
/* 5152 */              MainActivity.this.runOnUiThread(MainActivity.this.new VideoPlaybackRunnable(z, str, str2));
                    }

                    @JavascriptInterface
/* 5156 */          public void downloadCurrentVideo(final String str, final String str2) {
/* 5157 */              AppLog.i("Video", "js video source=" + AppLog.safeUrl(str) + " name=" + str2);
/* 5161 */              MainActivity.this.runOnUiThread(new Runnable() { // from class: com.ruda.app.MainActivity.NativeBridge.1
                            @Override // java.lang.Runnable
/* 5163 */                  public void run() {
                                String str3;
                                String str4;
/* 5164 */                      if (str2 == null || str2.isEmpty()) {
/* 5165 */                          str3 = "ruda视频.mp4";
                                } else {
/* 5166 */                          str3 = str2;
                                }
/* 88 */                        if (MainActivity.this.isUsableVideoDownloadUrl(str)) {
                                    String audio = MainActivity.this.isRecentAudioDownloadUrl(MainActivity.this.lastAudioMediaUrl)
                                            ? MainActivity.this.lastAudioMediaUrl : null;
/* 5181 */                          AppLog.i("Video", "video source=" + AppLog.safeUrl(str) + " audio=" + AppLog.safeUrl(audio));
/* 5185 */                          if (audio == null || audio.equals(str)) {
/* 88 */                                MainActivity.this.startNativeMediaDownload(str, str3, "video/mp4");
                                    } else {
/* 88 */                                MainActivity.this.startMuxedMediaDownload(str, audio, str3, "video/mp4");
                                    }
/* 5211 */                              return;
                                }
                                if (MainActivity.this.tryDownloadCapturedVideo(str3)) {
                                    return;
                                }
/* 5196 */                      if (str != null && (str.startsWith("blob:") || str.startsWith("data:"))) {
/* 5199 */                          AppLog.i("Video", "video blob fallback=" + AppLog.safeUrl(str));
/* 88 */                            MainActivity.this.startBlobTransferFromPage(str, str3, "video/mp4");
                                } else {
/* 5209 */                          Toast.makeText(MainActivity.this, "未找到可下载视频", MainActivity.BLOB_PREPARING).show();
                                }
                            }
                        });
                    }

                    @JavascriptInterface
/* 5216 */          public void log(String str) {
/* 5217 */              if (str == null || str.isEmpty()) {
/* 5218 */                  return;
                        }
/* 5220 */              if (str.length() > 300) {
/* 5221 */                  str = str.substring(MainActivity.BLOB_PREPARING, 300);
                        }
/* 5223 */              AppLog.i("Page", str);
                    }

                    @JavascriptInterface
/* 5227 */          public void onMediaFetchFailed(String str, String str2, String str3) {
/* 5228 */              AppLog.e("Download", "media fetch failed url=" + AppLog.safeUrl(str) + " name=" + str2, null);
/* 5233 */              MainActivity.this.runOnUiThread(MainActivity.this.new MediaFetchFailedRunnable(str, str2, str3));
                    }

                    @JavascriptInterface
/* 5237 */          public void downloadMedia(String str, String str2, String str3) {
/* 5238 */              AppLog.i("Download", "downloadMedia url=" + AppLog.safeUrl(str) + " name=" + str2 + " mime=" + str3);
/* 5243 */              MainActivity.this.runOnUiThread(MainActivity.this.new DownloadMediaRunnable(str, str2, str3));
                    }

                    @JavascriptInterface
/* 5247 */          public void downloadNoteImages(String str) {
/* 5248 */              MainActivity.this.runOnUiThread(MainActivity.this.new NoteImagesDownloadRunnable(str));
                    }

                    @JavascriptInterface
/* 5252 */          public void onNoteImagesEmpty() {
/* 5253 */              MainActivity.this.runOnUiThread(MainActivity.this.new ToastRunnable("未找到可下载图片"));
                    }

                    @JavascriptInterface
/* 1.6.10 */          public boolean downloadCapturedNoteVideo(final String str) {
                        if (!MainActivity.this.hasCapturedVideo()) {
                            return false;
                        }
                        MainActivity.this.runOnUiThread(new Runnable() {
                            @Override // java.lang.Runnable
                            public void run() {
                                MainActivity.this.tryDownloadCapturedVideo(str);
                            }
                        });
                        return true;
                    }

                    @JavascriptInterface
/* 1.6.10 */          public void downloadFloatingFallback() {
                        MainActivity.this.runOnUiThread(new Runnable() {
                            @Override // java.lang.Runnable
                            public void run() {
                                if (MainActivity.this.tryDownloadCapturedVideo("ruda视频.mp4")) {
                                    return;
                                }
                                Toast.makeText(MainActivity.this, "未找到可下载视频或图片",
                                        MainActivity.BLOB_PREPARING).show();
                            }
                        });
                    }

                    @JavascriptInterface
/* 1.6.10 */          public void onNoteMediaEmpty(String str) {
                        AppLog.i("Download", "no media diag=" + (str == null ? "" : str));
/* 2.0.9 */             Haptics.play(MainActivity.this, Haptics.FAIL);
                        MainActivity.this.runOnUiThread(
                                MainActivity.this.new ToastRunnable("未找到可下载视频或图片"));
                    }

                    /* 2.0.9：blob 取不到内容时先原地重试（等原生嗅探抓到 m3u8/m4s），
                       给一次触感 + 一行提示，避免"点了等半天没动静"。 */
                    @JavascriptInterface
                    public void onDownloadRetrying(String str) {
                        AppLog.i("Download", "waiting sniffed media name=" + (str == null ? "" : str));
                        Haptics.play(MainActivity.this, Haptics.TAP);
                        MainActivity.this.runOnUiThread(
                                MainActivity.this.new ToastRunnable("正在解析视频，请稍候…"));
                    }

                    /* 2.0.8：blob 传输被拒（上次会话没结束 / 页面不是站内）或 fetch 失败时，
                       原来 JS 直接 return，用户看到的就是「点了没反应」。这里统一给反馈。 */
                    @JavascriptInterface
                    public void onDownloadBlocked(String str) {
                        AppLog.e("Download", "blocked name=" + (str == null ? "" : str)
                                + " page=" + AppLog.safeUrl(MainActivity.this.currentMainUrl), null);
/* 2.0.9 */             Haptics.play(MainActivity.this, Haptics.FAIL);
                        MainActivity.this.runOnUiThread(
                                MainActivity.this.new ToastRunnable("没取到视频地址，播放几秒后再点一次"));
                    }

                    @JavascriptInterface
/* 5257 */          public void onRouteChanged(String str) {
/* 5258 */              MainActivity.this.runOnUiThread(MainActivity.this.new RouteChangedRunnable(str));
                    }

                    @JavascriptInterface
/* 5262 */          public void onSpaNavigationResult(boolean z) {
/* 5263 */              MainActivity.this.runOnUiThread(MainActivity.this.new SpaNavigationResultRunnable(z));
                    }

                    @JavascriptInterface
/* 5267 */          public void onThemeChanged(boolean z) {
/* 5268 */              MainActivity.this.runOnUiThread(MainActivity.this.new ThemeChangedRunnable(z));
                    }

                    @JavascriptInterface
                    public void onPageScrollDirection(final boolean hide) {
                        MainActivity.this.runOnUiThread(new Runnable() {
                            @Override // java.lang.Runnable
                            public void run() {
                                MainActivity.this.updateBottomBarAutoHide(hide);
                            }
                        });
                    }

                    @JavascriptInterface
/* 5272 */          public void onMediaViewerOpened() {
/* 5273 */              MainActivity.this.runOnUiThread(new Runnable() { // from class: com.ruda.app.MainActivity.NativeBridge.2
                            @Override // java.lang.Runnable
/* 5275 */                  public void run() {
/* 88 */                        MainActivity.this.setMediaViewerActive(true);
                            }
                        });
                    }

                    @JavascriptInterface
/* 5282 */          public void onMediaViewerClosed() {
/* 5283 */              MainActivity.this.runOnUiThread(new Runnable() { // from class: com.ruda.app.MainActivity.NativeBridge.3
                            @Override // java.lang.Runnable
/* 5285 */                  public void run() {
/* 88 */                        MainActivity.this.setMediaViewerActive(false);
                            }
                        });
                    }

                    @JavascriptInterface
/* 5292 */          public void onImmersiveNoteExit() {
/* 5293 */              MainActivity.this.runOnUiThread(new Runnable() { // from class: com.ruda.app.MainActivity.NativeBridge.4
                            @Override // java.lang.Runnable
/* 5295 */                  public void run() {
/* 88 */                        if (MainActivity.this.customView != null) {
/* 88 */                            MainActivity.this.hideVideoView();
                                }
/* 88 */                        MainActivity.this.setMediaViewerActive(false);
/* 88 */                        if (MainActivity.this.webView != null) {
/* 88 */                            MainActivity.this.webView.goBack();
                                }
                            }
                        });
                    }

                    @JavascriptInterface
/* 5308 */          public void setProfileUserId(String str) {
/* 5309 */              if (str != null && !str.isEmpty() && !"undefined".equals(str) && !"null".equals(str)) {
/* 88 */                    MainActivity.this.profileUserId = str;
                        }
                    }

                    @JavascriptInterface
/* 5318 */          public void openProfileById(String str) {
/* 5319 */              MainActivity.this.runOnUiThread(MainActivity.this.new ProfileOpenRunnable(str));
                    }

                    @JavascriptInterface
                    public void openUserProfile(String url) {
                        MainActivity.this.runOnUiThread(() -> {
                            if (MainActivity.this.webView == null || url == null) {
                                return;
                            }
                            Uri uri = Uri.parse(url);
                            String host = uri.getHost();
                            String path = uri.getPath();
                            if (host != null && MainActivity.this.isInternalHost(host)
                                    && path != null
                                    && path.startsWith("/user/profile/")) {
                                MainActivity.this.webView.loadUrl(url);
                            }
                        });
                    }

                    @JavascriptInterface
/* 5323 */          public void onProfileFallback(String str) {
/* 5324 */              MainActivity.this.runOnUiThread(MainActivity.this.new ProfileFallbackRunnable(str));
                    }
                }

/* 5331 */      final class ShareRunnable implements Runnable {
                    private final String text;
                    private final String title;
                    private final String url;

/* 5332 */          ShareRunnable(String str, String str2, String str3) {
/* 5334 */              this.title = str;
/* 5335 */              this.text = str2;
/* 5336 */              this.url = str3;
                    }

                    @Override // java.lang.Runnable
/* 5340 */          public void run() {
/* 88 */                MainActivity.this.shareToSystem(this.title, this.text, this.url);
                    }
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 5345 */      public void shareToSystem(String str, String str2, String str3) {
/* 5346 */          String url = this.webView.getUrl();
/* 5347 */          Uri uri = url == null ? null : Uri.parse(url);
/* 5348 */          if (uri == null || uri.getHost() == null || !isInternalHost(uri.getHost())) {
/* 5351 */              return;
                    }
/* 5354 */          StringBuilder sb = new StringBuilder();
/* 5355 */          if (str2 != null && !str2.isEmpty()) {
/* 5356 */              sb.append(str2);
                    }
/* 5358 */          if (str3 != null && !str3.isEmpty()) {
/* 5359 */              if (sb.length() > 0) {
/* 5360 */                  sb.append('\n');
                        }
/* 5362 */              sb.append(str3);
                    }
/* 5364 */          if (sb.length() == 0) {
/* 5365 */              sb.append(url);
                    }
/* 5368 */          Intent intent = new Intent("android.intent.action.SEND");
/* 5369 */          intent.setType("text/plain");
/* 5370 */          if (str != null && !str.isEmpty()) {
/* 5371 */              intent.putExtra("android.intent.extra.SUBJECT", str);
                    }
/* 5373 */          intent.putExtra("android.intent.extra.TEXT", sb.toString());
/* 5374 */          startActivity(Intent.createChooser(intent, "分享到"));
                }

                // 评论输入条开着时返回先关输入条恢复底栏：键盘在时
                // 返回常被键盘先消费只收键盘，onBackPressed 根本不进，
                // 输入条残留。dispatchKeyEvent 若能先拿到返回键就直接
                // 交浮层处理（关条同时清焦点收键盘）；拿不到时靠
                // View 层键盘可见性信号兜底关条。
                @Override // android.app.Activity
                public boolean dispatchKeyEvent(android.view.KeyEvent event) {
                    if (event.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK
                            && event.getAction() == android.view.KeyEvent.ACTION_DOWN
                            && event.getRepeatCount() == 0
                            && this.nativeView != null
                            && this.nativeView.getVisibility() == View.VISIBLE
                            && this.nativeState != null
                            && this.nativeState.getOverlayBackHandler() != null
                            && Boolean.TRUE.equals(
                                    this.nativeState.getOverlayBackHandler().invoke())) {
                        return true;
                    }
                    return super.dispatchKeyEvent(event);
                }

                @Override // android.app.Activity
/* 5378 */      public void onBackPressed() {
                    if (this.nativeView != null
                            && this.nativeView.getVisibility() == View.VISIBLE
                            && this.nativeState.getBackHandler() != null
                            && Boolean.TRUE.equals(this.nativeState.getBackHandler().invoke())) {
                        return;
                    }
                    // 网页发布页返回：回「我」原生页（发布入口所在页），
                    // 不走 WebView 历史（跨栏目会被边界拦截卡住）。
                    if (this.selectedTab == Tab.PUBLISH) {
                        AppLog.i("NativeFeed", "发布页返回 回我页");
                        handleTabClick(Tab.ME);
                        return;
                    }
/* 5379 */          if (this.customView != null) {
/* 5380 */              hideVideoView();
/* 5381 */              return;
                    }
/* 5383 */          if (this.mediaViewerActive && this.webView != null) {
/* 5384 */              setMediaViewerActive(false);
/* 5385 */              this.webView.goBack();
                    } else if (this.webView != null && this.webView.canGoBack()) {
                        // 2.0.2：只在当前栏目内后退，跨底栏则拦住
                        if (canGoBackWithinTab()) {
                            this.lastTabBackBlockedAt = 0L;
/* 5389 */                  this.webView.goBack();
                        } else {
                            handleTabBoundaryBack();
                        }
                    } else {
/* 5392 */              super.onBackPressed();
                    }
                }

                @Override // android.app.Activity
/* 5396 */      protected void onPause() {
                    /* 先落前台标志：之后交付的轮询/JS 回调一律
                       不退闸门、不计数（切出去看短信防误退）。 */
                    this.activityResumed = false;
/* 5397 */          if (this.webView != null) {
/* 5398 */              this.webView.onPause();
                    }
                    /* 2.0.16：进后台 / 去设置页前，把当前账号的最新 Cookie 存一份；
                       切号进行中 Cookie 处于清空/注入的中间态，不能存，否则会污染旧账号 */
                    if (!this.accountSwitching && this.appliedAccountId != null
                            && !this.appliedAccountId.isEmpty()) {
                        AccountStore.capture(this, AccountStore.load(this), this.appliedAccountId);
                    }
/* 5400 */          CookieManager.getInstance().flush();
/* 5401 */          super.onPause();
                }

      /* 2.1.1：设置页里改的阅读增强 / 内容过滤 / 评论开关全都跑在网页里，
         只在导航时注入一次的话，用户改完回来什么都不会变，看着就是“功能坏了”。
         这里比对配置签名，变了就立刻重推一份给当前页面。 */
      private void reapplyBoostSettings() {
          if (this.webView == null) {
              return;
          }
          String signature = buildBoostConfig();
          if (signature == null || signature.equals(this.appliedBoostSignature)) {
              return;
          }
          this.appliedBoostSignature = signature;
          injectBoost(this.webView);
          AppLog.i("Boost", "config re-applied");
      }

      /* 2.1.1：网页端脚本没跑起来时（比如整页刷新把上下文清了），native 主动补一次 */
      public void forceReinjectBoost() {
          if (this.webView == null) {
              return;
          }
          this.appliedBoostSignature = buildBoostConfig();
          injectBoost(this.webView);
          AppLog.i("Boost", "force re-inject");
      }

      /* 2.1.8：长按下载球和笔记工具「全部原图」共用同一套逻辑。
          invoke ruda_download_guard.js 里的 __rudaDownloadNoteImages：
          DOM 抓笔记主图、排除评论头像图标、URL 拿不到就回退 canvas、最多 30 张。
          guard 没注入时先补一次再调，避免工具面板里点了没反应。 */
      public void downloadNoteImagesLikeBall() {
          if (this.webView == null) {
              Toast.makeText(this, "请先打开一篇笔记", Toast.LENGTH_SHORT).show();
              return;
          }
          this.webView.evaluateJavascript(
                  "(function(){if(typeof window.__rudaDownloadNoteImages==='function'){"
                          + "window.__rudaDownloadNoteImages();return 'ok';}return 'missing';})();",
                  new ValueCallback<String>() {
                      @Override
                      public void onReceiveValue(String value) {
                          if (value != null && value.contains("ok")) {
                              return;
                          }
                          MainActivity host = MainActivity.this;
                          if (host.webView == null) {
                              return;
                          }
                          host.injectNoteDownloadGuard(host.webView);
                          host.webView.evaluateJavascript(
                                  "window.__rudaDownloadNoteImages&&window.__rudaDownloadNoteImages();",
                                  null);
                      }
                  });
      }

                @Override // android.app.Activity
/* 5405 */      protected void onResume() {
/* 5406 */          super.onResume();
                    this.activityResumed = true;
                    /* 闸门期切回来（看完短信/扫完码）：不重判
                       登录、不退闸门，无框计数清零从前台重新
                       累积；等填码/等扫码/发码提交中保持登录
                       页与输入状态原样，只续轮询。真登录成功
                       （提交后或扫码确认）由前台轮询正常退出，
                       最多晚两轮。 */
                    if (this.loginGateActive) {
                        this.loginGateNoUiPolls = 0;
                        this.loginQrNoUiPolls = 0;
                        startLoginGatePoll();
                        if (!this.loginCodeAwaiting
                                && !this.loginQrAwaiting
                                && !this.loginState.getBusy()
                                && !this.webLoginFallback) {
                            ensureLoginUi();
                        }
                    }
/* 5407 */          loadFloatingBallSettings();
                    /* 2.1.4：从设置页回来时按最新开关/颜色重挂护眼色膜 */
                    EyeCareOverlay.refresh(this);
                    /* 2.1.1：设置改动立刻生效 */
                    reapplyBoostSettings();
                    applyBottomBarConfig();
                    /* 2.0.16：设置页切了账号，回到主界面时执行 Cookie 切换并重载 */
                    String accountNow = AccountStore.getCurrentId(this);
                    /* 登录进行中（等填码/等扫码/发码提交）切回来
                       不执行切号重载，保住登录页与官方框状态；
                       登录完成或退出闸门后下次 onResume 再切。 */
                    boolean loginInProgress = this.loginGateActive
                            && (this.loginCodeAwaiting
                            || this.loginQrAwaiting
                            || this.loginState.getBusy());
                    if (!loginInProgress && accountNow != null
                            && !accountNow.isEmpty()
                            && !accountNow.equals(this.appliedAccountId)) {
                        switchAccountNow(accountNow);
                    }
                    if (this.appliedBrandColor != this.brandColor) {
                        this.appliedBrandColor = this.brandColor;
                        applyBrandColorToViews();
                    }
                    /* 2.0.2：设置页改了顶部 logo 模式，返回时立即生效（原来要等下次导航） */
                    int logoMode = AppSettings.getTopLogoMode(this);
                    if (this.appliedLogoMode != logoMode) {
                        this.appliedLogoMode = logoMode;
                        if (this.webView != null) {
                            injectBrandSkin(this.webView);
                        }
                    }
                    /* 2.0.17：原生主题开关切换后，回到主界面立刻去掉 / 恢复壳 UI */
                    if (this.appliedNativeTheme != this.nativeTheme) {
                        this.appliedNativeTheme = this.nativeTheme;
                        if (this.webView != null) {
                            injectBrandSkin(this.webView);
                        }
                        AppLog.i("Theme", "native theme -> " + this.nativeTheme);
                    }
/* 5408 */          if (!this.floatingBallDraggable) {
/* 5409 */              resetFloatingBallPosition();
                    }
/* 5411 */          if (!this.settingsBallDraggable) {
/* 5412 */              resetSettingsBallPosition();
                    }
/* 5414 */          if (this.webView != null) {
/* 5415 */              this.webView.onResume();
                        this.injectBottomBarAutoHide(this.webView);
                    }
                    boolean nativeModeNow = AppSettings.isNativeModeEnabled(this);
                    if (nativeModeNow && !this.appliedNativeMode) {
                        this.nativeFallbackSession = false;
                    }
                    this.appliedNativeMode = nativeModeNow;
                    updateNativeVisibility();
/* 5417 */          updateSettingsBallVisibility();
/* 5418 */          updateNotificationBallVisibility();
/* 5419 */          updateFloatingBallForUrl(this.webView == null ? null : this.webView.getUrl());
                    scheduleClipboardLinkCheck();
                }

                @Override // android.app.Activity
                public void onWindowFocusChanged(boolean hasFocus) {
                    super.onWindowFocusChanged(hasFocus);
                    /* 2.0.2：窗口焦点变化不再重复读剪贴板（onResume 已覆盖），
                       避免 Android 12+ 反复弹「已读取剪贴板」 */
                }

                @Override // android.app.Activity
/* 5423 */      protected void onSaveInstanceState(Bundle bundle) {
/* 5424 */          if (this.webView != null) {
/* 5425 */              this.webView.saveState(bundle);
                    }
/* 5427 */          super.onSaveInstanceState(bundle);
                }

                @Override // android.app.Activity
/* 5431 */      protected void onDestroy() {
/* 5432 */          cancelAgreementCountdown();
                    /* 2.0.2：停止下载线程池，避免退出后仍写文件并持有 Activity */
                    try {
                        this.downloadExecutor.shutdownNow();
                        this.blobExecutor.shutdownNow();
                    } catch (Throwable t) {
                        /* 忽略 */
                    }
/* 5433 */          if (this.noteCurtain != null) {
/* 5434 */              this.noteCurtain.animate().cancel();
                    }
/* 5436 */          if (this.noteFadeOverlay != null) {
/* 5437 */              this.noteFadeOverlay.animate().cancel();
                    }
/* 5439 */          if (this.noteFadeBitmap != null) {
/* 5440 */              this.noteFadeBitmap.recycle();
/* 5441 */              this.noteFadeBitmap = null;
                    }
/* 5443 */          if (this.agreementDialog != null) {
/* 5444 */              this.agreementDialog.dismiss();
/* 5445 */              this.agreementDialog = null;
                    }
/* 5447 */          hideVideoView();
/* 5448 */          if (this.popupWebView != null) {
/* 5449 */              closePopupWebView(this.popupWebView);
                    }
                    com.ruda.app.nativefeed.NativeFeedKt.destroyNativeComposeView(this.nativeView);
                    this.nativeView = null;
/* 5451 */          if (this.webView != null) {
/* 5452 */              this.webView.stopLoading();
/* 5453 */              this.webView.setWebChromeClient(null);
/* 5454 */              this.webView.setWebViewClient(null);
/* 5455 */              this.webView.destroy();
/* 5456 */              this.webView = null;
                    }
/* 5458 */          super.onDestroy();
                }

                /* JADX INFO: Access modifiers changed from: private */
/* 5461 */      public int dp(int i) {
/* 5462 */          return Math.round(i * getResources().getDisplayMetrics().density);
                }

/* 5477 */      static final class DownloadRequest {
                    final String contentDisposition;
                    final long contentLength;
                    final String fileNameOverride;
                    final String mimeType;
                    final String url;
                    final String userAgent;

/* 5478 */          DownloadRequest(String str, String str2, String str3, String str4, long j) {
/* 5479 */              this(str, str2, str3, str4, j, null);
                    }

/* 5487 */          DownloadRequest(String str, String str2, String str3, String str4, long j, String str5) {
/* 5489 */              this.url = str;
/* 5490 */              this.userAgent = str2;
/* 5491 */              this.contentDisposition = str3;
/* 5492 */              this.mimeType = str4;
/* 5493 */              this.contentLength = j;
/* 5494 */              this.fileNameOverride = str5;
                    }
                }
            }
