package com.ruda.app.nativefeed

import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.ruda.app.AppSettings
import com.ruda.app.Haptics
import com.ruda.app.R
import com.ruda.app.MainActivity
import com.ruda.app.ui.rudaPageColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import androidx.compose.ui.graphics.Shape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

// 一期原生 UI：发现流瀑布流 + 笔记详情（图文轮播/视频）+ 评论一级与楼中楼。
// 顶栏/底栏玻璃复用现壳（底栏在 MainShell，本层只做内容区）。
// 发现页固定推荐流，无频道选择；有缓存时禁止自动刷新，只认手动下拉/点刷新。

class NativeShellState {
    var dark by mutableStateOf(false)
    var brandColor by mutableStateOf(0xFFFF2442.toInt())
    // 原生路由：HOME/MESSAGES/ME/SEARCH/PROFILE/SCAN（市集/发布已从
    // 底栏去除），Java 底栏点击只改这里，不再跳网页。
    var route by mutableStateOf("HOME")
    // 重按底栏当前项（首页/消息/我）刷新当前页信号：底栏递增，
    // 当前页监听到新代次即刷新（与下拉刷新同一 load 入口）。
    var pageRefreshEpoch by mutableStateOf(0)
    // 诊断行开关：齿轮设置菜单（Java）与长按「发现」共用同一状态，
    // 菜单里切换后原生层立即生效，不用重进页面。
    var diagEnabled by mutableStateOf(false)
    var profileUserId by mutableStateOf("")
    // 返回键处理由 Compose 侧注册（详情回流），Java 侧 onBackPressed 先问它。
    var backHandler: (() -> Boolean)? = null
    // 浮层（评论输入条等）返回处理，优先于详情返回：输入条开着时
    // 返回先关输入条恢复底栏，不直接退出详情。
    var overlayBackHandler: (() -> Boolean)? = null
    // 键盘可见性（View 层 decor inset + 窗口高度双信号写入）：
    // adjustResize 下 Compose 的 WindowInsets.ime 常被框架消费读不到
    // （真机输入条返回残留即此因），不能只靠 Compose inset 判定。
    var keyboardVisible by mutableStateOf(false)
    // 原生层是否正在显示（Java updateNativeVisibility 同步）：
    // 全局预加载只在原生模式显示时启动，网页模式不抢桥。
    var nativeShown by mutableStateOf(false)
    // 登录成功代次：退闸门时 Java 侧递增，原生层据此整桥重置并
    // 强制重拉发现流（桥页游客态/旧 waiter 不清则永远获取中）。
    var loginEpoch by mutableStateOf(0)
    // 退闸门前登录真伪验证代次：Java 侧 DOM 判定只是候选，
    // 递增此代次让原生层经劫持桥截 user/me，guest=false 才
    // 回调放行。游客 web_session 也存在、登录框也会消失，
    // 只看 DOM+cookie 会把游客误放进发现流（guest=true）。
    var loginVerifyEpoch by mutableStateOf(0)
    // 验证结果回调（Java 注册）：(guest=false 是否成立, 诊断)。
    var onLoginVerified: ((Boolean, String) -> Unit)? = null
}

// 日夜状态下传给玻璃/手绘图标等无 state 参数的组件。
internal val LocalRudaDark = compositionLocalOf { false }

// 发现页默认且固定推荐流，不再提供频道选择。
private const val RECOMMEND_CATEGORY = "homefeed_recommend"

// 原生层根 View：FrameLayout 内含 Compose 内容 + 全屏垫底劫持 WebView。
// onFallback(reason)：保留回调签名兼容 Java 侧；原生入口失败只给空态重试，不再自动跳网页。
// onDownload(url, name, mime)：走 MainActivity 现有下载管线（DownloadStore 记录）。
//
fun createNativeComposeView(
    activity: MainActivity,
    state: NativeShellState,
    onFallback: (String) -> Unit,
    onDownload: (String, String, String) -> Unit
): FrameLayout {
    val bridge = SignBridge(activity)
    val api = RudaNativeApi(bridge)
    val root = FrameLayout(activity)
    val compose = ComposeView(activity)
    compose.layoutParams = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
    )
    compose.setContent {
        MiuixTheme(colors = if (state.dark) darkColorScheme() else lightColorScheme()) {
            CompositionLocalProvider(LocalRudaDark provides state.dark) {
            NativeRoot(activity, state, api, bridge, onFallback, onDownload)
            }
        }
    }
    val hidden = bridge.webView
    // 桥 WebView 给真实全屏尺寸并垫在 Compose 下层：1x1 时官方懒加载与
    // IntersectionObserver 不触发，homefeed 根本不发（真机 cap 有 trending 无 homefeed）。
    hidden.layoutParams = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
    )
    root.addView(hidden)
    root.addView(compose)
    root.tag = bridge
    // 键盘可见性双信号：① decorView 原始 IME inset（不消费，照常
    // 下发给 Compose）；② adjustResize 下根布局高度被键盘压缩/
    // 恢复。任一信号说键盘在就视为在，两者都说不在才算收起。
    // 上一版只读 Compose WindowInsets.ime，真机读不到故输入条残留。
    var imeInsetVisible = false
    var heightShrunk = false
    var baselineWidth = 0
    var baselineHeight = 0
    fun publishKeyboard() {
        state.keyboardVisible = imeInsetVisible || heightShrunk
    }
    activity.window.decorView.setOnApplyWindowInsetsListener { _, insets ->
        imeInsetVisible = insets.isVisible(android.view.WindowInsets.Type.ime()) &&
            insets.getInsets(android.view.WindowInsets.Type.ime()).bottom > 0
        publishKeyboard()
        insets
    }
    root.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
        val width = right - left
        val height = bottom - top
        if (width <= 0 || height <= 0) return@addOnLayoutChangeListener
        if (width != baselineWidth) {
            baselineWidth = width
            baselineHeight = height
            heightShrunk = false
        } else if (height > baselineHeight) {
            baselineHeight = height
            heightShrunk = false
        } else {
            // 键盘约占屏高三成以上；缩到基线 82% 以下判键盘升起，
            // 回到 96% 以上判收起，中间带保持原判防抖动。
            heightShrunk = when {
                height < baselineHeight * 0.82f -> true
                height > baselineHeight * 0.96f -> false
                else -> heightShrunk
            }
        }
        publishKeyboard()
    }
    return root
}


// 失败文案清洗：诊断关时只留简短错误，paths/token 等诊断细节不外露。
private fun cleanErrorText(raw: String, diagEnabled: Boolean): String {
    if (diagEnabled) return raw
    val s = raw.replace(Regex("\\s*paths=\\[[^]]*]"), "")
        .replace(Regex("\\s*token=\\S+"), "")
        .replace(Regex("\\s*source=\\S+"), "")
        .replace("没截获到", "获取失败")
        .replace("再劫持一次", "再试一次")
        .trim()
    return s.lineSequence().firstOrNull()?.take(40)?.ifBlank { "获取失败" } ?: "获取失败"
}

@Composable
private fun NativeRoot(
    activity: MainActivity,
    state: NativeShellState,
    api: RudaNativeApi,
    bridge: SignBridge,
    onFallback: (String) -> Unit,
    onDownload: (String, String, String) -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    var detailNote by remember { mutableStateOf<RudaNote?>(null) }

    // 打开后全局预加载：原生层一显示就后台串行预劫持关注/同城/
    // 消息/主页/热搜进缓存，进页秒出；只在首页且无详情时跑步，
    // 用户操作时队列自动让路（api 内部判定）。
    LaunchedEffect(state.nativeShown) {
        if (state.nativeShown) {
            // 原生层真正显示才启动桥页加载：闸门期加载的是游客页。
            bridge.ensureStarted()
            api.preloadAll(activity) {
                state.nativeShown && state.route == "HOME" && detailNote == null
            }
        }
    }
    // 登录成功：整桥以登录态重置（清游客截获/作废旧 waiter/重载
    // explore），预加载标记清零后由上面效应在下次显示时重跑；
    // 发现流重拉在 FeedScreen 按同一代次触发。
    // 退闸门候选验证：桥页重载 explore 截官方 user/me，
    // guest=false 才回调 Java 放行；guest=true/超时回调失败，
    // Java 留登录页报错。闸门期原生层 GONE 但组合存活，桥页
    // 照常加载（此前游客期 qrcode 截获即证明）。
    LaunchedEffect(state.loginVerifyEpoch) {
        if (state.loginVerifyEpoch > 0) {
            api.verifyLoginSession { ok, diag ->
                state.onLoginVerified?.invoke(ok, diag)
            }
        }
    }
    LaunchedEffect(state.loginEpoch) {
        if (state.loginEpoch > 0) {
            api.resetForLogin()
            if (state.nativeShown) {
                api.preloadAll(activity) {
                    state.nativeShown && state.route == "HOME" &&
                        detailNote == null
                }
            }
        }
    }
    // 回首页续跑预加载：用户进详情/切页抢占桥时预加载整队中止，
    // 回到首页无详情后延迟重触发（等中止收尾释放运行标记），
    // 各步自查缓存新鲜度，已新鲜的跳过，不重复劫持。
    LaunchedEffect(detailNote, state.route, state.nativeShown) {
        if (state.nativeShown && state.route == "HOME" && detailNote == null) {
            delay(3_000L)
            api.preloadAll(activity) {
                state.nativeShown && state.route == "HOME" &&
                    detailNote == null
            }
        }
    }

    DisposableEffect(Unit) {
        state.backHandler = {
            when {
                state.overlayBackHandler?.invoke() == true -> true
                detailNote != null -> { detailNote = null; true }
                state.route == "SEARCH" || state.route == "PROFILE" ||
                    state.route == "SCAN" -> { state.route = "HOME"; true }
                state.route != "HOME" -> { state.route = "HOME"; true }
                else -> false
            }
        }
        onDispose { state.backHandler = null }
    }
    fun openProfile(userId: String) {
        if (userId.isBlank()) return
        state.profileUserId = userId
        state.route = "PROFILE"
        detailNote = null
    }

    // 内容层录制进 backdrop，顶栏/底栏玻璃采样滚动内容真折射。
    val backdrop = rememberLayerBackdrop()
    Box(modifier = Modifier.fillMaxSize().background(colors.page)) {
        val note = detailNote
        if (note == null && state.route == "SEARCH") {
            SearchScreen(activity, state, api, bridge, backdrop,
                onOpenNote = { detailNote = it },
                onBack = { state.route = "HOME" })
        } else if (note == null && state.route == "MARKET") {
            MarketScreen(activity, state, api, bridge, backdrop)
        } else if (note == null && state.route == "MESSAGES") {
            MessagesScreen(activity, state, api, bridge, backdrop,
                onOpenNote = { detailNote = it })
        } else if (note == null && (state.route == "ME" || state.route == "PROFILE")) {
            ProfileScreen(activity, state, api, bridge, backdrop,
                userId = if (state.route == "ME") "" else state.profileUserId,
                onOpenNote = { detailNote = it },
                onBack = { state.route = "HOME" })
        } else if (note == null && state.route == "SCAN") {
            ScanScreen(activity, state, backdrop, onBack = { state.route = "HOME" })
        } else if (note == null) {
            FeedScreen(
                activity = activity,
                state = state,
                api = api,
                bridge = bridge,
                backdrop = backdrop,
                onOpenNote = { detailNote = it },
                onOpenSearch = { state.route = "SEARCH" },
                onOpenProfile = { openProfile(it) },
                onOpenMe = { state.route = "ME" },
                onOpenScan = { state.route = "SCAN" }
            )
        } else {
            DetailScreen(
                activity = activity,
                state = state,
                api = api,
                bridge = bridge,
                backdrop = backdrop,
                seed = note,
                onBack = { detailNote = null },
                onOpenProfile = { openProfile(it) },
                onDownload = onDownload
            )
        }
        // 详情页隐藏底栏，返回列表自动恢复。
        if (detailNote == null) {
            NativeGlassBottomBar(
                activity = activity,
                state = state,
                route = state.route,
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 14.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedScreen(
    activity: MainActivity,
    state: NativeShellState,
    api: RudaNativeApi,
    bridge: SignBridge,
    backdrop: LayerBackdrop,
    onOpenNote: (RudaNote) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenMe: () -> Unit,
    onOpenScan: () -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    // 关注/发现/附近三页左右滑切换（HorizontalPager），点顶栏胶囊同样切页；
    // 初始停发现。每页独立列表/缓存/滚动位置，邻页预渲染只露缓存，
    // 落定成当前页才触发首次加载（附近不在滑动途中抢定位/请求）。
    val tabs = listOf("关注" to "关注", "发现" to "发现", "同城" to "附近")
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    // 重按当前 tab 刷新：信号带 tab 名发给对应页，其余页忽略。
    var refreshTab by remember { mutableStateOf("") }
    var refreshNonce by remember { mutableStateOf(0) }
    // 重按底栏「首页」刷新当前 tab（关注/发现/附近哪页停哪页）；
    // seen 记进页时的代次，切页回来不误刷。
    var seenPageRefreshEpoch by remember { mutableStateOf(state.pageRefreshEpoch) }
    LaunchedEffect(state.pageRefreshEpoch) {
        if (state.pageRefreshEpoch != seenPageRefreshEpoch) {
            seenPageRefreshEpoch = state.pageRefreshEpoch
            refreshTab = tabs[pagerState.settledPage].first
            refreshNonce++
        }
    }
    var diag by remember { mutableStateOf(bridge.lastDiag) }
    // 诊断行默认隐藏：齿轮设置菜单或长按发现标题切换并持久化。
    LaunchedEffect(Unit) {
        state.diagEnabled = AppSettings.isNativeDebugEnabled(activity)
    }
    val showDiag = state.diagEnabled
    // 诊断监听带身份守卫：进详情时发现页卸载的 onDispose 若无条件
    // 置 null，会把详情页刚注册的监听清掉，诊断行永远停在旧值
    // （真机截图残留「点频道 notfound:评论和@」即此）。
    val stageListener: (String) -> Unit = { diag = it }
    DisposableEffect(bridge) {
        bridge.onStage = stageListener
        onDispose {
            if (bridge.onStage === stageListener) bridge.onStage = null
        }
    }
    // 滑到/点到附近落定后才要定位权限（点击路径也走落定，避免双弹）。
    LaunchedEffect(pagerState.settledPage) {
        if (tabs[pagerState.settledPage].first == "同城" &&
            !activity.ensureLocationPermission()
        ) {
            Toast.makeText(
                activity,
                "附近需要定位权限，授权后下拉刷新",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    // 三 tab 顶栏同高，内容顶距统一；沉浸式内容延伸到状态栏下。
    val statusTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val contentTopPadding = 62.dp + statusTopPadding

    // 内容全屏滚动到玻璃顶/底栏后方，backdrop 采样折射。
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(1f)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            // 顶栏单排：左菜单圆钮 + 关注/发现/附近大胶囊占满 + 右搜索圆钮。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassCircleButton(backdrop, size = 46, onClick = {
                    Haptics.play(activity, Haptics.TAP)
                    activity.openSettings()
                }) { MenuGlyph() }
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .liquidGlass(backdrop, RoundedCornerShape(26.dp), surfaceAlpha = 0.45f)
                        .padding(4.dp)
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val tabWidth = maxWidth / tabs.size
                        // 选中胶囊跟手：位置 = 当前页 + 页内偏移，滑动中连续移动。
                        // 选中胶囊颜色与底栏指示胶囊同步：同
                        // selectedChip 底 + divider 描边（用户定版，
                        // 不再用主文字色实底）。
                        val pos = (pagerState.currentPage +
                            pagerState.currentPageOffsetFraction).coerceIn(0f, 2f)
                        Box(
                            modifier = Modifier
                                .offset(x = tabWidth * pos)
                                .width(tabWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(22.dp))
                                .background(colors.selectedChip.copy(alpha = 0.9f))
                                .border(1.dp, colors.divider, RoundedCornerShape(22.dp))
                        )
                        Row(modifier = Modifier.fillMaxSize()) {
                            tabs.forEachIndexed { index, (label, display) ->
                                val selected = index == pagerState.currentPage
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(22.dp))
                                        .combinedClickable(
                                            onClick = {
                                                Haptics.play(activity, Haptics.TAP)
                                                if (index == pagerState.settledPage) {
                                                    refreshTab = label
                                                    refreshNonce++
                                                } else {
                                                    scope.launch {
                                                        pagerState.animateScrollToPage(index)
                                                    }
                                                }
                                            },
                                            onLongClick = if (label == "发现") {
                                                {
                                                    state.diagEnabled = !state.diagEnabled
                                                    AppSettings.setNativeDebugEnabled(
                                                        activity, state.diagEnabled
                                                    )
                                                    Toast.makeText(
                                                        activity,
                                                        if (state.diagEnabled) "诊断行已开"
                                                        else "诊断行已关",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            } else null
                                        )
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    // 选中字与底栏选中字同色（主文字色），
                                    // 特粗加大一号；未选中次级色常规字重。
                                    Text(
                                        text = display,
                                        color = if (selected) colors.primaryText
                                        else colors.secondaryText,
                                        fontSize = if (selected) 16.sp else 15.sp,
                                        fontWeight = if (selected)
                                            FontWeight.ExtraBold
                                        else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                GlassCircleButton(backdrop, size = 46, onClick = { onOpenSearch() }) {
                    SearchGlyph()
                }
            }
            // 频道排已去除：发现页固定推荐流，只留顶栏单排。
            // 关注/附近副标题+刷新行已去除；刷新走下拉或重按当前 tab。
        }

        if (showDiag) {
            Text(
                text = diag,
                color = colors.secondaryText,
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = contentTopPadding - 2.dp)
            )
        }
        // 内容层：录制进 backdrop 供顶/底玻璃采样（含环境柔光，空状态也有折射源）。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(colors.page)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(320.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(colors.brand.copy(alpha = 0.08f), Color.Transparent)
                        ),
                        CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size(300.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFFFF7A45).copy(alpha = 0.06f), Color.Transparent)
                        ),
                        CircleShape
                    )
            )
            HorizontalPager(
                state = pagerState,
                // 三页全保留：各页列表/滚动位置不因滑走被回收。
                beyondViewportPageCount = 2,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val label = tabs[page].first
                FeedTabPage(
                    activity = activity,
                    state = state,
                    api = api,
                    label = label,
                    isActive = page == pagerState.settledPage,
                    refreshNonce = if (refreshTab == label) refreshNonce else 0,
                    diag = diag,
                    showDiag = showDiag,
                    contentTopPadding = contentTopPadding,
                    onOpenNote = onOpenNote,
                    onOpenProfile = onOpenProfile
                )
            }
        }
    }
}

// 单个 tab 页：独立列表/游标/缓存/下拉刷新，与另两页互不污染。
// 只有落定为当前页（isActive）才首次加载；邻页预渲染只显示缓存。
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedTabPage(
    activity: MainActivity,
    state: NativeShellState,
    api: RudaNativeApi,
    label: String,
    isActive: Boolean,
    refreshNonce: Int,
    diag: String,
    showDiag: Boolean,
    contentTopPadding: androidx.compose.ui.unit.Dp,
    onOpenNote: (RudaNote) -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    // 发现页固定推荐流，缓存恒用推荐 category。
    val cacheKey = when (label) {
        "关注" -> "feed_follow"
        "同城" -> "feed_nearby"
        else -> RECOMMEND_CATEGORY
    }
    // 先渲染持久缓存（最近一屏）；有缓存就不自动刷新，手动刷成功再替换。
    val initialCache = remember(label) { FeedCache.load(activity, cacheKey) }
    val notes = remember(label) {
        mutableStateListOf<RudaNote>().apply { initialCache?.let { addAll(it.notes) } }
    }
    var cursor by remember(label) { mutableStateOf(initialCache?.cursorScore ?: "") }
    var loading by remember(label) { mutableStateOf(false) }
    var errorText by remember(label) { mutableStateOf("") }
    var queuedRefresh by remember(label) { mutableStateOf(false) }
    val diagNow by rememberUpdatedState(diag)
    val gridState = rememberLazyStaggeredGridState()

    fun load(refresh: Boolean) {
        if (loading) {
            if (refresh) queuedRefresh = true
            return
        }
        loading = true
        if (notes.isEmpty()) errorText = ""
        val onResult: (Result<FeedPage>) -> Unit = onResult@{ result ->
            loading = false
            result.onSuccess { page ->
                if (refresh && page.notes.isNotEmpty()) notes.clear()
                val seen = notes.map { it.id }.toHashSet()
                notes.addAll(page.notes.filter { it.id !in seen })
                if (page.cursorScore.isNotBlank()) cursor = page.cursorScore
                if (notes.isNotEmpty()) {
                    FeedCache.save(activity, cacheKey, notes.toList(), cursor)
                }
                if (notes.isEmpty()) errorText = "没有刷到内容，点重试再试一次"
            }.onFailure { error ->
                // 有缓存时保留缓存列表，只提示刷新失败，不进错误页。
                val apiError = error as? NativeApiException
                val message = (apiError?.let { it.kind.name + "/" + it.code + " " } ?: "") +
                    (error.message ?: "加载失败")
                com.ruda.app.AppLog.i("NativeFeed", "feed fail: " + message + " diag=" + diagNow)
                if (notes.isEmpty()) {
                    errorText = message
                } else {
                    Toast.makeText(activity, "刷新失败，显示缓存", Toast.LENGTH_SHORT).show()
                }
            }
            if (queuedRefresh) {
                queuedRefresh = false
                load(refresh = true)
            }
        }
        when (label) {
            "关注" -> api.followFeed(refresh, onResult)
            "同城" -> api.nearbyFeed(refresh, onResult)
            else -> api.homeFeed(
                category = RECOMMEND_CATEGORY,
                cursorScore = if (refresh) "" else cursor,
                noteIndex = if (refresh) 0 else notes.size,
                refresh = refresh,
                onDone = onResult
            )
        }
    }

    LaunchedEffect(isActive, state.nativeShown) {
        // 禁止自动刷新：进页/详情返回/滑回只用缓存，哪怕缓存已过期也不后台刷；
        // 只有从没刷到过（无缓存）且已落定为当前页才首次加载。
        // 闸门期原生层 GONE 不加载：游客态劫持只会截到登录框请求。
        if (isActive && state.nativeShown && notes.isEmpty()) {
            load(refresh = true)
        }
    }
    // 登录成功强制重拉：旧 waiter 被整桥重置作废后 loading 清零，
    // 在途时排队等它失败回调再拉，不与重置抢跑。
    LaunchedEffect(state.loginEpoch) {
        if (state.loginEpoch > 0 && isActive && notes.isEmpty()) {
            if (loading) queuedRefresh = true else load(refresh = true)
        }
    }
    // 重按当前 tab / 底栏首页的刷新信号：回顶并刷新。
    val refreshScope = rememberCoroutineScope()
    LaunchedEffect(refreshNonce) {
        if (refreshNonce > 0) {
            refreshScope.launch {
                runCatching { gridState.animateScrollToItem(0) }
            }
            load(refresh = true)
        }
    }

    // 手动下拉刷新：列表在顶部时下拉蓄力，松开过阈值才刷；不下拉永不自动刷。
    val pullState = remember(label) { mutableFloatStateOf(0f) }
    val pullThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
    val refreshNow by rememberUpdatedState { load(refresh = true) }
    val isLoadingNow by rememberUpdatedState(loading)
    val pullConnection = remember(label, pullThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.Drag || isLoadingNow) return Offset.Zero
                val atTop = gridState.firstVisibleItemIndex == 0 &&
                    gridState.firstVisibleItemScrollOffset == 0
                return when {
                    available.y > 0f && (atTop || pullState.floatValue > 0f) -> {
                        pullState.floatValue += available.y * 0.5f
                        Offset(0f, available.y)
                    }
                    available.y < 0f && pullState.floatValue > 0f -> {
                        val consumed = minOf(pullState.floatValue * 2f, -available.y)
                        pullState.floatValue -= consumed * 0.5f
                        Offset(0f, -consumed)
                    }
                    else -> Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.Drag && available.y > 0f && !isLoadingNow) {
                    pullState.floatValue += available.y * 0.5f
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullState.floatValue >= pullThresholdPx && !isLoadingNow) {
                    Haptics.play(activity, Haptics.TAP)
                    refreshNow()
                }
                pullState.floatValue = 0f
                return Velocity.Zero
            }
        }
    }
    // 接近底部自动续翻（仅当前页，邻页不抢请求）。
    val isActiveNow by rememberUpdatedState(isActive)
    LaunchedEffect(gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= info.totalItemsCount - 6 && info.totalItemsCount > 0
        }.collect { nearEnd ->
            if (nearEnd && isActiveNow && notes.isNotEmpty() && cursor.isNotBlank()) {
                load(refresh = false)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            notes.isEmpty() && loading -> CenterHint(
                "获取中…" + if (showDiag) "\n" + diag else "",
                colors.secondaryText
            )
            notes.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // 错误文案带探针/点tab/paths 诊断，完整显示供截图定位。
                Text(
                    text = cleanErrorText(errorText, showDiag).ifBlank { "暂无内容" },
                    color = colors.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                if (showDiag) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = diag, color = colors.secondaryText, fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                ActionPill("重试", colors.brand) { load(refresh = true) }
            }
            else -> LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                state = gridState,
                contentPadding = PaddingValues(
                    start = 12.dp, end = 12.dp, top = contentTopPadding, bottom = 96.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalItemSpacing = 10.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(pullConnection)
                    .graphicsLayer {
                        translationY = pullState.floatValue.coerceAtMost(pullThresholdPx * 1.4f)
                    }
            ) {
                items(notes, key = { it.id }) { note ->
                    NoteCard(note, state, onAuthorClick = { onOpenProfile(note.author.id) }) {
                        Haptics.play(activity, Haptics.TAP)
                        onOpenNote(note)
                    }
                }
            }
        }
        if (pullState.floatValue > 8f && !loading) {
            Text(
                text = if (pullState.floatValue >= pullThresholdPx) "松开刷新" else "下拉刷新",
                color = colors.secondaryText,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = contentTopPadding - 24.dp)
            )
        }
        if (loading && notes.isNotEmpty()) {
            Text(
                text = "刷新中…",
                color = colors.secondaryText,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 84.dp)
            )
        }
    }
}

// 笔记图片统一走无水印源；变换地址加载失败时回退原 URL 再试一次，
// 避免拼图规则在个别域名或文件 id 上失效就整图空白。
@Composable
internal fun RudaAsyncImage(
    originalUrl: String,
    contentDescription: String?,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    maxWidth: Int = 0
) {
    var useOriginal by remember(originalUrl, maxWidth) { mutableStateOf(false) }
    val normalized = normalizeRudaImageUrl(originalUrl)
    val model = if (useOriginal) normalized else rudaNoWatermarkUrl(normalized, maxWidth)
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
        onError = {
            if (!useOriginal && model != normalized) useOriginal = true
        }
    )
}

// 头像加载兜底：原 URL 失败依次试剥 query 处理参数、http 升 https
// 两变体，全失败留底色圆。主页头像 URL 形态多（带 imageView2
// 处理段/明文 http），单路加载失败就整圆空白。
@Composable
internal fun AvatarAsyncImage(
    url: String,
    modifier: Modifier = Modifier
) {
    val normalized = normalizeRudaImageUrl(url)
    val variants = remember(normalized) {
        listOf(
            normalized,
            normalized.substringBefore('?'),
            normalized.replaceFirst("http://", "https://")
        ).filter { it.isNotBlank() }.distinct()
    }
    var attempt by remember(normalized) { mutableStateOf(0) }
    AsyncImage(
        model = variants.getOrNull(attempt).orEmpty(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
        onError = { if (attempt < variants.lastIndex) attempt++ }
    )
}

@Composable
internal fun NoteCard(
    note: RudaNote, state: NativeShellState,
    onAuthorClick: (() -> Unit)? = null, onClick: () -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(colors.card)
            .border(1.dp, colors.divider, RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Box {
            // 封面走无水印源但限宽 720，瀑布流不拉全尺寸原图。
            RudaAsyncImage(
                originalUrl = note.coverUrl,
                contentDescription = note.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(note.aspectRatio),
                maxWidth = 720
            )
            if (note.isPrivate) {
                Text(
                    text = "私密",
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            if (note.isVideo) {
                Text(
                    text = "▶",
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
        if (note.title.isNotBlank()) {
            Text(
                text = note.title,
                color = colors.primaryText,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp)
            )
        }
        Row(
            modifier = Modifier
                .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 10.dp)
                .then(if (onAuthorClick != null && note.author.id.isNotBlank()) {
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable { onAuthorClick() }
                } else Modifier),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = normalizeRudaImageUrl(note.author.avatar),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(18.dp).clip(CircleShape)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = note.author.name,
                color = colors.secondaryText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            GlassIcon(R.drawable.ic_glass_heart, 14)
            Spacer(modifier = Modifier.width(2.dp))
            Text(text = note.likedCount, color = colors.secondaryText, fontSize = 12.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailScreen(
    activity: MainActivity,
    state: NativeShellState,
    api: RudaNativeApi,
    bridge: SignBridge,
    backdrop: LayerBackdrop,
    seed: RudaNote,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onDownload: (String, String, String) -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    val context = LocalContext.current
    var note by remember(seed.id) { mutableStateOf(seed) }
    var detailLoaded by remember(seed.id) { mutableStateOf(false) }
    var detailError by remember(seed.id) { mutableStateOf("") }
    var detailRetry by remember(seed.id) { mutableStateOf(0) }
    val comments = remember(seed.id) { mutableStateListOf<RudaComment>() }
    var commentCursor by remember(seed.id) { mutableStateOf("") }
    var commentsLoading by remember(seed.id) { mutableStateOf(false) }
    var commentsLoaded by remember(seed.id) { mutableStateOf(false) }
    var commentError by remember(seed.id) { mutableStateOf("") }
    var diag by remember(seed.id) { mutableStateOf(bridge.lastDiag) }
    val showDiag = state.diagEnabled
    // 诊断监听带身份守卫：进详情时发现页卸载的 onDispose 若无条件
    // 置 null，会把详情页刚注册的监听清掉，诊断行永远停在旧值
    // （真机截图残留「点频道 notfound:评论和@」即此）。
    val stageListener: (String) -> Unit = { diag = it }
    DisposableEffect(bridge) {
        bridge.onStage = stageListener
        onDispose {
            if (bridge.onStage === stageListener) bridge.onStage = null
        }
    }
    var liked by remember(seed.id) { mutableStateOf(seed.liked) }
    var collected by remember(seed.id) { mutableStateOf(seed.collected) }
    // 详情图集与大图查看器共用同一份列表；详情数据回来后自动扩充。
    val images = note.imageUrls.ifEmpty { listOf(note.coverUrl) }
        .filter { it.isNotBlank() }
    var viewerIndex by remember(seed.id) { mutableStateOf<Int?>(null) }
    // 长按图片先询问是否下载，确认才走保存管线。
    var pendingSaveIndex by remember(seed.id) { mutableStateOf<Int?>(null) }
    // 发评论：composerTarget 为 null 发一级评论，非 null 回复该评论。
    var composerOpen by remember(seed.id) { mutableStateOf(false) }
    var composerTarget by remember(seed.id) { mutableStateOf<RudaComment?>(null) }
    var composerText by remember(seed.id) { mutableStateOf("") }
    var sendingComment by remember(seed.id) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    // 自己笔记才亮删除入口：作者 id 与 user/me 本人 uid 一致
    // （种子与详情两份作者都判，详情解析丢 id 时种子兜底）。
    val isOwnNote = remember(seed.id, note.author.id) {
        api.isOwnNote(note) || api.isOwnNote(seed)
    }
    var showDeleteConfirm by remember(seed.id) { mutableStateOf(false) }
    var deletingNote by remember(seed.id) { mutableStateOf(false) }
    LaunchedEffect(seed.id, note.author.id) {
        bridge.reportStage(
            "删除入口判定 " + api.ownNoteDiag(note) +
                " seedAuthor=" + seed.author.id.take(8)
        )
    }

    // 关输入条恢复点赞/收藏/评论底栏（草稿保留，重开还在）。
    // 发送中不关，免得在途请求回来无处落。
    fun closeComposer() {
        if (sendingComment) return
        composerOpen = false
        composerTarget = null
        focusManager.clearFocus(force = true)
    }

    // 键盘收起即关输入条：返回键/下滑/收起键先被键盘消费，只收键盘
    // 不进 onBackPressed，没人关 composerOpen 输入条就残留盖住底栏。
    // 判定换 View 层双信号 state.keyboardVisible（decor 原始 IME
    // inset + adjustResize 窗口高度）：上一版读 Compose
    // WindowInsets.ime，真机 adjustResize 下 inset 被框架消费恒为 0，
    // 「键盘出现过」永远不成立故残留。只认出现过又消失，打开瞬间
    // 键盘还没升起不误关；键盘从未出现（硬件键盘）靠取消/返回/失焦关。
    val imeVisible = state.keyboardVisible
    var imeWasVisible by remember(seed.id) { mutableStateOf(false) }
    // 不把 sendingComment 放进 key：发送中收键盘被 closeComposer 拦下后，
    // 发送失败不延迟关条，留着重试；发送成功在回调里显式关。
    LaunchedEffect(composerOpen, imeVisible) {
        if (!composerOpen) {
            imeWasVisible = false
        } else if (imeVisible) {
            imeWasVisible = true
        } else if (imeWasVisible) {
            closeComposer()
        }
    }
    // 焦点丢失兜底：点列表/切走导致输入框失焦且 350ms 内没夺回，
    // 关输入条恢复底栏（点发送/取消不夺焦，不误关）。
    var composerFocused by remember(seed.id) { mutableStateOf(false) }
    var composerHadFocus by remember(seed.id) { mutableStateOf(false) }
    LaunchedEffect(composerOpen, composerFocused) {
        if (!composerOpen) {
            composerHadFocus = false
        } else if (composerFocused) {
            composerHadFocus = true
        } else if (composerHadFocus) {
            delay(350L)
            if (composerOpen && !composerFocused) closeComposer()
        }
    }

    // 键盘已收起（或硬件键盘）时返回键能进 onBackPressed：优先关
    // 输入条恢复底栏，而不是直接退出详情。
    DisposableEffect(composerOpen, sendingComment) {
        state.overlayBackHandler = {
            if (composerOpen && !sendingComment) {
                closeComposer()
                true
            } else {
                false
            }
        }
        onDispose { state.overlayBackHandler = null }
    }

    fun loadComments() {
        if (commentsLoading) return
        commentsLoading = true
        commentError = ""
        api.comments(note, commentCursor) { result ->
            commentsLoading = false
            result.onSuccess { page ->
                commentsLoaded = true
                val seen = comments.map { it.id }.toHashSet()
                comments.addAll(page.comments.filter { it.id !in seen })
                commentCursor = page.cursor
            }.onFailure { error ->
                // 不跳网页：原生空态加重试评论按钮。
                commentError = error.message ?: "评论加载失败"
            }
        }
    }

    // 发完刷新首屏评论：清游标重拉第一页，新评论（自己的）置顶可见；
    // 截获到的新评论对象先插队头，刷新回来按 id 去重合并。
    fun refreshComments(created: RudaComment?) {
        if (created != null && created.content.isNotBlank() &&
            comments.none { it.id == created.id }) {
            comments.add(0, created)
        }
        commentsLoading = true
        api.comments(note, "") { result ->
            commentsLoading = false
            result.onSuccess { page ->
                commentsLoaded = true
                // 新出现的评论插队头（自己的新评论立即可见），
                // 已加载的后续页保留，游标回到第一页后继续续翻去重。
                val fresh = page.comments.filter { item ->
                    comments.none { it.id == item.id }
                }
                comments.addAll(0, fresh)
                commentCursor = page.cursor
            }
        }
    }

    fun sendComment() {
        val text = composerText.trim()
        if (text.isBlank() || sendingComment) return
        sendingComment = true
        api.postComment(note, text, composerTarget) { result ->
            sendingComment = false
            result.onSuccess { created ->
                composerText = ""
                closeComposer()
                Toast.makeText(context, "评论已发送", Toast.LENGTH_SHORT).show()
                refreshComments(created)
            }.onFailure { error ->
                Toast.makeText(
                    context, error.message ?: "评论发送失败", Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    LaunchedEffect(seed.id, detailRetry) {
        // 详情正文与评论并行加载：原串行（详情回来才拉评论）时详情
        // 截获不到就永久堵死评论，页面只剩「暂无评论」。
        // 重试（detailRetry 变化）时评论未加载成功也一并重拉。
        if (detailRetry == 0 || (!commentsLoaded && !commentsLoading)) {
            loadComments()
        }
        detailLoaded = false
        detailError = ""
        api.noteDetail(note) { result ->
            detailLoaded = true
            result.onSuccess { full ->
                note = full
                liked = full.liked
                collected = full.collected
            }.onFailure { error ->
                // 不再只 Toast 装死：错误区给重试按钮+诊断
                // （token 有无/paths），截图即可定位。
                detailError = error.message ?: "详情没截获到"
            }
        }
    }

    // 全屏大图：Dialog 承载，返回键由 Dialog 关闭，不占用详情返回处理。
    viewerIndex?.let { startIndex ->
        if (images.isNotEmpty()) {
            FullscreenImageViewer(
                activity = activity,
                note = note,
                images = images,
                initialIndex = startIndex.coerceIn(0, images.lastIndex),
                onClose = { viewerIndex = null },
                onDownload = onDownload,
                dark = state.dark,
                brandColor = state.brandColor
            )
        }
    }

    pendingSaveIndex?.let { saveIndex ->
        SaveImageConfirmDialog(
            dark = state.dark,
            brandColor = state.brandColor,
            onConfirmCurrent = {
                pendingSaveIndex = null
                images.getOrNull(saveIndex)?.let { url ->
                    saveNoteImage(activity, note, url, saveIndex, onDownload)
                }
            },
            onConfirmAll = {
                pendingSaveIndex = null
                downloadNote(note, onDownload) {
                    Toast.makeText(activity, "没有可下载的直链", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { pendingSaveIndex = null }
        )
    }

    // 删除自己笔记确认弹窗：确认才走创作中心代点删除，
    // 删除中不关弹窗防重复点，成功回列表，失败报具体原因。
    if (showDeleteConfirm) {
        DeleteNoteConfirmDialog(
            dark = state.dark,
            brandColor = state.brandColor,
            deleting = deletingNote,
            onConfirm = {
                if (!deletingNote) {
                    deletingNote = true
                    api.deleteOwnNote(note) { result ->
                        deletingNote = false
                        showDeleteConfirm = false
                        result.onSuccess {
                            Toast.makeText(
                                context, "笔记已删除", Toast.LENGTH_SHORT
                            ).show()
                            onBack()
                        }.onFailure { error ->
                            val reason = error.message?.take(160).orEmpty()
                            Toast.makeText(
                                context,
                                "删除失败" +
                                    if (reason.isBlank()) "" else "：" + reason,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            },
            // 删除中也可关弹窗（后台继续，结果照样 Toast/回列表），
            // 不把用户锁死在「删除中…」里。
            onDismiss = { showDeleteConfirm = false }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(1f)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .liquidGlass(backdrop, RoundedCornerShape(22.dp), surfaceAlpha = 0.45f)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onBack() }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIcon(R.drawable.ic_glass_back, 18)
                Text(text = "返回", color = colors.primaryText, fontSize = 15.sp)
            }
            AsyncImage(
                model = note.author.avatar,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(30.dp).clip(CircleShape)
                    .clickable { onOpenProfile(note.author.id) }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = note.author.name,
                color = colors.primaryText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
                    .clickable { onOpenProfile(note.author.id) }
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        Haptics.play(activity, Haptics.TAP)
                        downloadNote(note, onDownload) {
                            Toast.makeText(context, "没有可下载的直链", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIcon(R.drawable.ic_glass_download_sel, 17)
                Spacer(modifier = Modifier.width(3.dp))
                Text(text = "下载", color = colors.brand, fontSize = 14.sp)
            }
            // 自己笔记顶栏加删除入口（他人笔记不显示）。
            if (isOwnNote) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            Haptics.play(activity, Haptics.TAP)
                            showDeleteConfirm = true
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "删除", color = colors.brand, fontSize = 14.sp)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(colors.page),
            // 底栏已隐藏，底部只给操作条留位。
            contentPadding = PaddingValues(
                top = 64.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                bottom = 96.dp
            )
        ) {
            item {
                if (note.isVideo && note.videoUrl.isNotBlank()) {
                    VideoPlayer(note.videoUrl, note.coverUrl)
                } else {
                    if (images.isNotEmpty()) {
                        val pagerState = rememberPagerState(pageCount = { images.size })
                        Box {
                            HorizontalPager(state = pagerState) { page ->
                                // 点图进全屏大图，长按保存当前无水印原图。
                                RudaAsyncImage(
                                    originalUrl = images[page],
                                    contentDescription = note.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(note.aspectRatio)
                                        .combinedClickable(
                                            onClick = {
                                                Haptics.play(activity, Haptics.TAP)
                                                viewerIndex = page
                                            },
                                            onLongClick = {
                                                Haptics.play(activity, Haptics.TAP)
                                                pendingSaveIndex = page
                                            }
                                        )
                                )
                            }
                            if (images.size > 1) {
                                Text(
                                    text = "${pagerState.currentPage + 1}/${images.size}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black.copy(alpha = 0.45f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    if (note.title.isNotBlank()) {
                        Text(
                            text = note.title,
                            color = colors.primaryText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    if (note.desc.isNotBlank()) {
                        Text(text = note.desc, color = colors.primaryText, fontSize = 15.sp)
                    }
                    if (note.tags.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = note.tags.joinToString(" ") { "#$it" },
                            color = Color(0xFF3A5A9C),
                            fontSize = 14.sp
                        )
                    }
                    if (note.timeText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = note.timeText, color = colors.secondaryText, fontSize = 12.sp)
                    }
                    if (!detailLoaded) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "获取中…", color = colors.secondaryText, fontSize = 12.sp)
                    } else if (detailError.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = cleanErrorText(detailError, showDiag),
                            color = colors.secondaryText,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        ActionPill("重试详情", colors.brand) { detailRetry++ }
                    }
                    if (showDiag) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = diag + "\npaths=[" + bridge.capturedPaths() + "]",
                            color = colors.secondaryText,
                            fontSize = 11.sp
                        )
                    }
                }
            }
            item {
                Text(
                    text = "评论 ${note.commentCount}",
                    color = colors.primaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            items(comments, key = { it.id }) { comment ->
                CommentRow(activity, state, api, note, comment, onOpenProfile) { target ->
                    composerTarget = target
                    composerOpen = true
                }
            }
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (commentsLoading) {
                        Text(text = "获取中…", color = colors.secondaryText, fontSize = 13.sp)
                    } else if (commentError.isNotBlank() && comments.isEmpty()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "评论没加载出来",
                                color = colors.secondaryText,
                                fontSize = 13.sp
                            )
                            run {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = cleanErrorText(commentError, showDiag),
                                    color = colors.secondaryText,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            ActionPill("重试评论", colors.brand) { loadComments() }
                        }
                    } else if (commentCursor.isNotBlank()) {
                        ActionPill("加载更多评论", colors.brand) { loadComments() }
                    } else if (comments.isEmpty() && commentsLoaded) {
                        Text(text = "暂无评论", color = colors.secondaryText, fontSize = 13.sp)
                    }
                }
            }
        }

        // 底部操作条玻璃悬浮（详情页底栏已隐藏，贴底）：采样详情滚动内容折射。
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 14.dp)
                .liquidGlass(backdrop, RoundedCornerShape(24.dp), surfaceAlpha = 0.45f, blurDp = 8f, lensDp = 16f)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        Haptics.play(activity, Haptics.TAP)
                        val target = !liked
                        liked = target
                        api.setLiked(note, target) { result ->
                            if (result.isFailure) {
                                liked = !target
                                val reason = result.exceptionOrNull()?.message
                                    ?.take(60).orEmpty()
                                Toast.makeText(
                                    context,
                                    "点赞失败" + if (reason.isBlank()) "" else "：" + reason,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                GlassIcon(
                    if (liked) R.drawable.ic_glass_heart_sel else R.drawable.ic_glass_heart, 20
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (liked) "已赞 ${note.likedCount}" else "点赞 ${note.likedCount}",
                    color = if (liked) colors.brand else colors.primaryText,
                    fontSize = 15.sp
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        Haptics.play(activity, Haptics.TAP)
                        val target = !collected
                        collected = target
                        api.setCollected(note, target) { result ->
                            if (result.isFailure) {
                                collected = !target
                                val reason = result.exceptionOrNull()?.message
                                    ?.take(60).orEmpty()
                                Toast.makeText(
                                    context,
                                    "收藏失败" + if (reason.isBlank()) "" else "：" + reason,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                GlassIcon(
                    if (collected) R.drawable.ic_glass_star_sel else R.drawable.ic_glass_star, 20
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (collected) "已收藏 ${note.collectedCount}"
                    else "收藏 ${note.collectedCount}",
                    color = if (collected) colors.brand else colors.primaryText,
                    fontSize = 15.sp
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        Haptics.play(activity, Haptics.TAP)
                        composerTarget = null
                        composerOpen = true
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                GlassIcon(R.drawable.ic_glass_comment, 19)
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = "评论 ${note.commentCount}", color = colors.primaryText, fontSize = 14.sp)
            }
        }

        // 发评论输入条：玻璃悬浮贴键盘上方，回复时带目标提示可取消。
        if (composerOpen) {
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(composerOpen, composerTarget?.id) {
                focusRequester.requestFocus()
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(2f)
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 14.dp)
                    .liquidGlass(backdrop, RoundedCornerShape(24.dp), surfaceAlpha = 0.45f, blurDp = 8f, lensDp = 16f)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (composerTarget != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "回复 @${composerTarget?.author?.name}",
                            color = colors.secondaryText,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "取消回复",
                            color = colors.brand,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { composerTarget = null }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (composerText.isEmpty()) {
                            Text(
                                text = if (composerTarget == null) "说点什么…"
                                else "回复 @${composerTarget?.author?.name}",
                                color = colors.secondaryText,
                                fontSize = 14.sp
                            )
                        }
                        BasicTextField(
                            value = composerText,
                            onValueChange = { composerText = it },
                            textStyle = TextStyle(color = colors.primaryText, fontSize = 15.sp),
                            cursorBrush = SolidColor(colors.brand),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendComment() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                                .onFocusChanged { composerFocused = it.isFocused }
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "取消",
                        color = colors.secondaryText,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { closeComposer() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                    Text(
                        text = if (sendingComment) "发送中…" else "发送",
                        color = if (composerText.isBlank() || sendingComment)
                            colors.secondaryText else colors.brand,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { sendComment() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    activity: MainActivity,
    state: NativeShellState,
    api: RudaNativeApi,
    note: RudaNote,
    comment: RudaComment,
    onOpenProfile: (String) -> Unit,
    onReply: (RudaComment) -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    val subs = remember(comment.id) { mutableStateListOf<RudaComment>() }
    var subCursor by remember(comment.id) { mutableStateOf(comment.subCursor) }
    var expanded by remember(comment.id) { mutableStateOf(false) }
    var loading by remember(comment.id) { mutableStateOf(false) }

    LaunchedEffect(comment.id) {
        if (subs.isEmpty() && comment.subComments.isNotEmpty()) subs.addAll(comment.subComments)
    }

    fun loadSubs() {
        if (loading) return
        loading = true
        api.subComments(note, comment.id, subCursor) { result ->
            loading = false
            result.onSuccess { page ->
                val seen = subs.map { it.id }.toHashSet()
                subs.addAll(page.comments.filter { it.id !in seen })
                subCursor = page.cursor
            }.onFailure {
                Toast.makeText(activity, "获取失败，再点一次", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        AsyncImage(
            model = comment.author.avatar,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(32.dp).clip(CircleShape)
                .clickable { onOpenProfile(comment.author.id) }
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = comment.author.name, color = colors.secondaryText, fontSize = 13.sp,
                modifier = Modifier.clickable { onOpenProfile(comment.author.id) }
            )
            Text(text = comment.content, color = colors.primaryText, fontSize = 14.sp)
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = comment.timeText, color = colors.secondaryText, fontSize = 11.sp)
                Spacer(modifier = Modifier.width(14.dp))
                GlassIcon(R.drawable.ic_glass_heart, 12)
                Spacer(modifier = Modifier.width(2.dp))
                Text(text = comment.likeCount, color = colors.secondaryText, fontSize = 11.sp)
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "回复",
                    color = colors.secondaryText,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            Haptics.play(activity, Haptics.TAP)
                            onReply(comment)
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            if (expanded) {
                subs.forEach { sub ->
                    Row(modifier = Modifier.padding(top = 10.dp)) {
                        AsyncImage(
                            model = sub.author.avatar,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(24.dp).clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(text = sub.author.name, color = colors.secondaryText, fontSize = 12.sp)
                            Text(text = sub.content, color = colors.primaryText, fontSize = 13.sp)
                            Text(
                                text = "回复",
                                color = colors.secondaryText,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        Haptics.play(activity, Haptics.TAP)
                                        onReply(sub)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (subCursor.isNotBlank()) {
                    Text(
                        text = if (loading) "加载中…" else "展开更多回复",
                        color = Color(0xFF3A5A9C),
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clickable { loadSubs() }
                            .padding(vertical = 6.dp)
                    )
                }
            } else if (comment.subCount > 0) {
                Text(
                    text = "展开 ${comment.subCount} 条回复",
                    color = Color(0xFF3A5A9C),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clickable {
                            Haptics.play(activity, Haptics.TAP)
                            expanded = true
                            if (subs.isEmpty()) loadSubs()
                        }
                        .padding(vertical = 6.dp)
                )
            }
        }
    }
}

// 全屏大图查看器：左右滑多图、双指缩放与拖动、点按或返回键关闭、
// 长按保存当前无水印原图。放大后锁定翻页，缩回 1 倍恢复左右滑。
@Composable
private fun FullscreenImageViewer(
    activity: MainActivity,
    note: RudaNote,
    images: List<String>,
    initialIndex: Int,
    onClose: () -> Unit,
    onDownload: (String, String, String) -> Unit,
    dark: Boolean,
    brandColor: Int
) {
    var pendingSaveIndex by remember { mutableStateOf<Int?>(null) }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val pagerState = rememberPagerState(
            initialPage = initialIndex,
            pageCount = { images.size }
        )
        var currentScale by remember { mutableFloatStateOf(1f) }
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = currentScale <= 1.01f,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                ZoomableImagePage(
                    originalUrl = images[page],
                    contentDescription = note.title,
                    isCurrent = page == pagerState.currentPage,
                    onScaleChange = { currentScale = it },
                    onTap = onClose,
                    onLongPress = {
                        Haptics.play(activity, Haptics.TAP)
                        pendingSaveIndex = page
                    }
                )
            }
            if (images.size > 1) {
                Text(
                    text = "${pagerState.currentPage + 1}/${images.size}",
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Text(
                text = "✕",
                color = Color.White,
                fontSize = 18.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 40.dp, end = 16.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { onClose() }
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            )
        }
    }
    pendingSaveIndex?.let { saveIndex ->
        SaveImageConfirmDialog(
            dark = dark,
            brandColor = brandColor,
            onConfirmCurrent = {
                pendingSaveIndex = null
                images.getOrNull(saveIndex)?.let { url ->
                    saveNoteImage(activity, note, url, saveIndex, onDownload)
                }
            },
            onConfirmAll = {
                pendingSaveIndex = null
                downloadNote(note, onDownload) {
                    Toast.makeText(activity, "没有可下载的直链", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { pendingSaveIndex = null }
        )
    }
}

// 长按图片询问是否下载：确认才保存原图，取消/点外关闭不下载。
@Composable
private fun SaveImageConfirmDialog(
    dark: Boolean,
    brandColor: Int,
    onConfirmCurrent: () -> Unit,
    onConfirmAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = rudaPageColors(dark, brandColor)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.card)
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Text(
                text = "下载这张图片？",
                color = colors.primaryText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "将保存无水印原图到 下载/ruda",
                color = colors.secondaryText,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.brand)
                    .clickable { onConfirmCurrent() }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "下载当前图片",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.selectedChip)
                    .clickable { onConfirmAll() }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "下载全部图片",
                    color = colors.primaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onDismiss() }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "取消", color = colors.secondaryText, fontSize = 15.sp)
            }
        }
    }
}

// 删除自己笔记确认弹窗：与下载确认同款式，删除钮品牌红，
// 删除中置灰文案防重复点；取消/点外关闭始终可用（删除中关
// 弹窗只是转后台，不取消已发出的删除）。
@Composable
private fun DeleteNoteConfirmDialog(
    dark: Boolean,
    brandColor: Int,
    deleting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = rudaPageColors(dark, brandColor)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.card)
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Text(
                text = "删除这篇笔记？",
                color = colors.primaryText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "删除后将无法恢复，点赞、收藏和评论也会一并消失。",
                color = colors.secondaryText,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (deleting) colors.brand.copy(alpha = 0.45f)
                        else colors.brand
                    )
                    .clickable(enabled = !deleting) { onConfirm() }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (deleting) "删除中…" else "删除",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onDismiss() }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (deleting) "关闭（后台继续）" else "取消",
                    color = colors.secondaryText, fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun ZoomableImagePage(
    originalUrl: String,
    contentDescription: String?,
    isCurrent: Boolean,
    onScaleChange: (Float) -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    var scale by remember(originalUrl) { mutableFloatStateOf(1f) }
    var offset by remember(originalUrl) { mutableStateOf(Offset.Zero) }
    var boxSize by remember(originalUrl) { mutableStateOf(IntSize.Zero) }
    // 离开当前页复位，避免滑回时还停在放大与偏移状态。
    LaunchedEffect(isCurrent) {
        if (!isCurrent) {
            scale = 1f
            offset = Offset.Zero
        }
    }
    LaunchedEffect(scale, isCurrent) {
        if (isCurrent) onScaleChange(scale)
    }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset = if (scale <= 1.01f) {
            Offset.Zero
        } else {
            val maxX = boxSize.width * (scale - 1f) / 2f
            val maxY = boxSize.height * (scale - 1f) / 2f
            Offset(
                x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                y = (offset.y + panChange.y).coerceIn(-maxY, maxY)
            )
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .pointerInput(originalUrl) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() }
                )
            }
            .transformable(state = transformState, canPan = { scale > 1.01f }),
        contentAlignment = Alignment.Center
    ) {
        RudaAsyncImage(
            originalUrl = originalUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
    }
}

@Composable
private fun VideoPlayer(url: String, coverUrl: String) {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    Box(modifier = Modifier.fillMaxWidth().aspectRatio(0.75f).background(Color.Black)) {
        if (coverUrl.isNotBlank()) {
            RudaAsyncImage(
                originalUrl = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                maxWidth = 720
            )
        }
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
internal fun CenterHint(text: String, color: Color) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = text, color = color, fontSize = 14.sp)
    }
}

@Composable
internal fun ActionPill(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(color.copy(alpha = 0.14f))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 9.dp)
    ) {
        Text(text = label, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

private fun noteSafeTitle(note: RudaNote): String = note.title.ifBlank { note.id }
    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
    .take(40)

// 长按单张保存：无水印原图走现有下载管线，触感加即时提示，
// 管线完成后再弹已保存提示（下载管线自带成功与失败 Toast）。
private fun saveNoteImage(
    activity: MainActivity,
    note: RudaNote,
    originalUrl: String,
    index: Int,
    onDownload: (String, String, String) -> Unit
) {
    if (originalUrl.isBlank()) return
    Haptics.play(activity, Haptics.TAP)
    // 传原 URL：下载管线候选链先试无水印 ci/sns-img，全灭回退原图，
    // 只传变换地址时原图已丢，ci 形态失效就整单 404。
    onDownload(
        originalUrl,
        "${noteSafeTitle(note)}_${index + 1}.jpg",
        "image/jpeg"
    )
    Toast.makeText(activity, "正在保存原图…", Toast.LENGTH_SHORT).show()
}

// 原生下载：视频优先无水印 origin 直链，图片逐张无水印原图，
// 走现有下载管线记 DownloadStore。
private fun downloadNote(
    note: RudaNote,
    onDownload: (String, String, String) -> Unit,
    onEmpty: () -> Unit
) {
    val safeTitle = noteSafeTitle(note)
    when {
        note.isVideo -> {
            val url = note.originVideoUrl.ifBlank { note.videoUrl }
            if (url.isBlank()) onEmpty() else onDownload(url, "$safeTitle.mp4", "video/mp4")
        }
        note.imageUrls.isNotEmpty() -> {
            note.imageUrls.forEachIndexed { index, url ->
                onDownload(
                    url,
                    "${safeTitle}_${index + 1}.jpg",
                    "image/jpeg"
                )
            }
        }
        note.coverUrl.isNotBlank() -> onDownload(
            note.coverUrl, "$safeTitle.jpg", "image/jpeg"
        )
        else -> onEmpty()
    }
}

// Activity 销毁时释放签名桥 WebView 与队列。
fun destroyNativeComposeView(root: FrameLayout?) {
    (root?.tag as? SignBridge)?.destroy()
    root?.tag = null
}

// 玻璃图标（ic_glass_*）：半透明填充+高光描边，选中态粉红实心版由调用方选 res。
@Composable
internal fun GlassIcon(res: Int, sizeDp: Int = 20) {
    Image(
        painter = painterResource(res),
        contentDescription = null,
        modifier = Modifier.size(sizeDp.dp)
    )
}


// 真液态玻璃：采样同合成内容层（瀑布流/详情滚动内容），
// vibrancy + blur + lens 折射色散 + 高光边 + 内阴影，参数对齐 Mibo。
@Composable
internal fun Modifier.liquidGlass(
    backdrop: LayerBackdrop,
    shape: Shape,
    surfaceAlpha: Float = 0.10f,
    blurDp: Float = 7f,
    lensDp: Float = 14f
): Modifier {
    val dark = LocalRudaDark.current
    return drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(blurDp.dp.toPx())
        lens(lensDp.dp.toPx(), (lensDp * 1.6f).dp.toPx(), chromaticAberration = true)
    },
    // 高光用 Plain 均匀描边：Default 是 45° 方向性 shader，强度在左上/右下角
    // 峰值叠加成一颗白点（详情顶/底栏左上角伪影），Plain 无热点只留均匀 rim。
    highlight = { Highlight.Plain.copy(alpha = 0.55f) },
    shadow = { Shadow(radius = 18.dp, color = Color.Black.copy(alpha = 0.22f)) },
    innerShadow = { InnerShadow(radius = 7.dp) },
    onDrawSurface = { drawRect((if (dark) Color(30, 30, 32) else Color.White).copy(alpha = surfaceAlpha)) }
    )
}

// 原生层内嵌玻璃底栏：与瀑布流同合成，滚动时后方内容折射模糊。
// 网页模式仍用 MainShell 壳底栏（Java 侧按原生层显隐切换）。
// 按压手感对齐 Mibo 液态玻璃：按下整条胶囊胀大 4%、折射 lens 增强，
// 选中指示胶囊弹簧滑动并按速度拉伸压扁，松开弹簧回弹；
// 条目图标按压胀起 14%（不是缩小）。
@Composable
private fun NativeGlassBottomBar(
    activity: MainActivity,
    state: NativeShellState,
    route: String,
    backdrop: LayerBackdrop,
    modifier: Modifier = Modifier
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    // 底栏三位带文字：首页/消息(红点)/我。红色+发布已移走，
    // 发布入口在「我」页右上角，点开跳网页创作中心。
    val tabs = listOf(
        Triple("HOME", R.drawable.ic_glass_home to R.drawable.ic_glass_home_sel, "首页"),
        Triple("MESSAGES", R.drawable.ic_glass_message to R.drawable.ic_glass_message_sel, "消息"),
        Triple("ME", R.drawable.ic_glass_me to R.drawable.ic_glass_me_sel, "我")
    )
    val selectedKey = when (route) {
        "MESSAGES" -> "MESSAGES"
        "ME", "PROFILE" -> "ME"
        else -> "HOME"
    }
    val selectedIndex = tabs.indexOfFirst { it.first == selectedKey }.coerceAtLeast(0)
    val indicatorPos = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        indicatorPos.animateTo(
            selectedIndex.toFloat(),
            spring(dampingRatio = 0.72f, stiffness = 300f)
        )
    }
    // 拖动效果：整条底栏一个手势，胶囊跟手指横移，松手落到
    // 最近一格切换；轻点（位移小于触摸阈值）走原点击逻辑。
    var barPressed by remember { mutableStateOf(false) }
    var pressedIndex by remember { mutableStateOf(-1) }
    val anyPressed = barPressed
    val dragScope = rememberCoroutineScope()
    val pressProgress by animateFloatAsState(
        targetValue = if (anyPressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "barPressProgress"
    )
    // 消息红点：缓存里未读条数（通知+私信），无未读不显示。
    val unreadCount = remember(route) {
        PageCache.loadMessages(activity, "notification").count { it.unread } +
            PageCache.loadMessages(activity, "chat").count { it.unread }
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .graphicsLayer {
                val scale = 1f + 0.04f * pressProgress
                scaleX = scale
                scaleY = scale
            }
            .liquidGlass(
                backdrop, RoundedCornerShape(34.dp),
                surfaceAlpha = 0.42f + 0.05f * pressProgress,
                blurDp = 9f, lensDp = 18f + 6f * pressProgress
            )
            .pointerInput(tabs.size, route) {
                val tabWidthPx = (size.width - 4.dp.toPx()) / tabs.size
                fun indexAt(x: Float): Int =
                    ((x - 2.dp.toPx()) / tabWidthPx).toInt().coerceIn(0, tabs.lastIndex)
                fun posAt(x: Float): Float =
                    ((x - 2.dp.toPx()) / tabWidthPx - 0.5f)
                        .coerceIn(0f, tabs.lastIndex.toFloat())
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent().changes
                            .firstOrNull { it.changedToDown() } ?: continue
                        val startX = down.position.x
                        val startIndex = indexAt(startX)
                        var dragging = false
                        var lastHapticIndex = startIndex
                        barPressed = true
                        pressedIndex = startIndex
                        var upX = startX
                        var cancelled = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes
                                .firstOrNull { it.id == down.id } ?: break
                            upX = change.position.x
                            if (!dragging &&
                                kotlin.math.abs(upX - startX) > viewConfiguration.touchSlop
                            ) {
                                dragging = true
                            }
                            if (dragging) {
                                change.consume()
                                val pos = posAt(upX)
                                dragScope.launch { indicatorPos.snapTo(pos) }
                                val near = kotlin.math.round(pos).toInt()
                                pressedIndex = near
                                if (near != lastHapticIndex) {
                                    lastHapticIndex = near
                                    Haptics.play(activity, Haptics.TAP)
                                }
                            }
                            if (change.changedToUpIgnoreConsumed()) {
                                // Compose 1.13 无 changedToUpOrCanceled；拖动中已
                                // consume，必须 IgnoreConsumed 才认得抬手。
                                if (dragging) change.consume()
                                break
                            }
                        }
                        barPressed = false
                        pressedIndex = -1
                        if (!cancelled) {
                            if (dragging) {
                                val target = kotlin.math.round(posAt(upX)).toInt()
                                val key = tabs[target].first
                                if (key == selectedKey) {
                                    dragScope.launch {
                                        indicatorPos.animateTo(
                                            selectedIndex.toFloat(),
                                            spring(dampingRatio = 0.72f, stiffness = 300f)
                                        )
                                    }
                                } else {
                                    activity.handleTabClickByKey(key)
                                }
                            } else {
                                val key = tabs[startIndex].first
                                if (key == route) {
                                    Haptics.play(activity, Haptics.TAP)
                                    state.pageRefreshEpoch++
                                } else {
                                    activity.handleTabClickByKey(key)
                                }
                            }
                        } else if (dragging) {
                            dragScope.launch {
                                indicatorPos.animateTo(
                                    selectedIndex.toFloat(),
                                    spring(dampingRatio = 0.72f, stiffness = 300f)
                                )
                            }
                        }
                    }
                }
            }
    ) {
        val tabWidth = (maxWidth - 4.dp) / tabs.size
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = 2.dp + tabWidth * (indicatorPos.value + 0.5f) - 34.dp)
                .size(width = 68.dp, height = 56.dp)
                .graphicsLayer {
                    val stretch = (kotlin.math.abs(indicatorPos.velocity) * 0.10f)
                        .coerceAtMost(0.45f)
                    scaleX = (1f + stretch) * (1f + 0.06f * pressProgress)
                    scaleY = (1f - stretch * 0.35f) * (1f + 0.10f * pressProgress)
                }
                .clip(RoundedCornerShape(28.dp))
                .background(colors.selectedChip.copy(alpha = 0.9f))
                .border(1.dp, colors.divider, RoundedCornerShape(28.dp))
        )
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, (key, icons, label) ->
                val selected = key == selectedKey
                val icon = if (selected) icons.second else icons.first
                val pressed = pressedIndex == index
                val itemScale by animateFloatAsState(
                    targetValue = if (pressed) 1.14f else 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                    label = "tabPressScale"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics { contentDescription = label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    scaleX = itemScale
                                    scaleY = itemScale
                                }
                                .size(28.dp),
                            contentAlignment = Alignment.Center
                        ) { GlassIcon(icon, 25) }
                        if (key == "MESSAGES" && unreadCount > 0) {
                            Box(
                                modifier = Modifier
                                    .offset(x = 8.dp, y = (-3).dp)
                                    .clip(CircleShape)
                                    .background(colors.brand)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                    color = Color.White, fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Text(
                        text = label,
                        color = if (selected) colors.primaryText else colors.secondaryText,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

// 设计稿玻璃圆钮：backdrop 真折射。
@Composable
internal fun GlassCircleButton(
    backdrop: LayerBackdrop,
    size: Int = 46,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .liquidGlass(backdrop, CircleShape, surfaceAlpha = 0.55f, blurDp = 6f, lensDp = 12f)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

// 搜索放大镜（无现成玻璃图标，手绘描边与玻璃图标同粗细）。
@Composable
internal fun SearchGlyph(size: Int = 19) {
    val glyphColor = if (LocalRudaDark.current) Color(242, 242, 242) else Color(26, 26, 28)
    Canvas(modifier = Modifier.size(size.dp)) {
        val stroke = this.size.minDimension * 0.088f
        drawCircle(
            color = glyphColor,
            radius = this.size.minDimension * 0.30f,
            center = center.copy(
                x = center.x - this.size.minDimension * 0.08f,
                y = center.y - this.size.minDimension * 0.08f
            ),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawLine(
            color = glyphColor,
            start = center.copy(
                x = center.x + this.size.minDimension * 0.14f,
                y = center.y + this.size.minDimension * 0.14f
            ),
            end = center.copy(
                x = center.x + this.size.minDimension * 0.36f,
                y = center.y + this.size.minDimension * 0.36f
            ),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

// 设置齿轮（手绘描边与玻璃图标同粗细）：外圈齿 + 中心圆孔。
@Composable
internal fun GearGlyph(size: Int = 20) {
    val glyphColor = if (LocalRudaDark.current) Color(242, 242, 242) else Color(26, 26, 28)
    Canvas(modifier = Modifier.size(size.dp)) {
        val stroke = this.size.minDimension * 0.088f
        val outer = this.size.minDimension * 0.34f
        val tooth = this.size.minDimension * 0.46f
        for (i in 0 until 8) {
            val angle = i * Math.PI / 4.0
            val dx = kotlin.math.cos(angle).toFloat()
            val dy = kotlin.math.sin(angle).toFloat()
            drawLine(
                color = glyphColor,
                start = center.copy(x = center.x + dx * outer, y = center.y + dy * outer),
                end = center.copy(x = center.x + dx * tooth, y = center.y + dy * tooth),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
        drawCircle(
            color = glyphColor,
            radius = outer,
            center = center,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawCircle(
            color = glyphColor,
            radius = this.size.minDimension * 0.13f,
            center = center,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}


// 设计稿手绘字形（深色描边，与玻璃图标同粗细）。
@Composable
internal fun MenuGlyph(size: Int = 22) {
    val glyphColor = if (LocalRudaDark.current) Color(242, 242, 242) else Color(26, 26, 28)
    Canvas(modifier = Modifier.size(size.dp)) {
        val stroke = this.size.minDimension * 0.088f
        val c = glyphColor
        listOf(0.38f, 0.62f).forEach { fy ->
            drawLine(
                color = c,
                start = Offset(this.size.width * 0.18f, this.size.height * fy),
                end = Offset(this.size.width * 0.82f, this.size.height * fy),
                strokeWidth = stroke, cap = StrokeCap.Round
            )
        }
    }
}

@Composable
internal fun MoreGlyph(size: Int = 22) {
    val glyphColor = if (LocalRudaDark.current) Color(242, 242, 242) else Color(26, 26, 28)
    Canvas(modifier = Modifier.size(size.dp)) {
        val c = glyphColor
        listOf(0.22f, 0.5f, 0.78f).forEach { fx ->
            drawCircle(
                color = c,
                radius = this.size.minDimension * 0.07f,
                center = Offset(this.size.width * fx, center.y)
            )
        }
    }
}

@Composable
internal fun MoonGlyph(size: Int = 20) {
    val glyphColor = if (LocalRudaDark.current) Color(242, 242, 242) else Color(26, 26, 28)
    Canvas(modifier = Modifier.size(size.dp)) {
        val stroke = this.size.minDimension * 0.088f
        drawArc(
            color = glyphColor,
            startAngle = 55f, sweepAngle = 250f, useCenter = false,
            topLeft = Offset(this.size.width * 0.16f, this.size.height * 0.14f),
            size = androidx.compose.ui.geometry.Size(
                this.size.width * 0.72f, this.size.height * 0.72f
            ),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}

@Composable
internal fun ScanGlyph(size: Int = 20) {
    val glyphColor = if (LocalRudaDark.current) Color(242, 242, 242) else Color(26, 26, 28)
    Canvas(modifier = Modifier.size(size.dp)) {
        val stroke = this.size.minDimension * 0.088f
        val c = glyphColor
        val w = this.size.width; val h = this.size.height
        // 四角框
        listOf(
            Offset(w * 0.14f, h * 0.34f) to Offset(w * 0.14f, h * 0.14f),
            Offset(w * 0.14f, h * 0.14f) to Offset(w * 0.34f, h * 0.14f),
            Offset(w * 0.66f, h * 0.14f) to Offset(w * 0.86f, h * 0.14f),
            Offset(w * 0.86f, h * 0.14f) to Offset(w * 0.86f, h * 0.34f),
            Offset(w * 0.86f, h * 0.66f) to Offset(w * 0.86f, h * 0.86f),
            Offset(w * 0.86f, h * 0.86f) to Offset(w * 0.66f, h * 0.86f),
            Offset(w * 0.34f, h * 0.86f) to Offset(w * 0.14f, h * 0.86f),
            Offset(w * 0.14f, h * 0.86f) to Offset(w * 0.14f, h * 0.66f)
        ).forEach { (a, b) ->
            drawLine(color = c, start = a, end = b, strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

@Composable
internal fun PlusGlyph(size: Int = 24) {
    Canvas(modifier = Modifier.size(size.dp)) {
        val stroke = this.size.minDimension * 0.095f
        drawLine(
            color = Color.White,
            start = Offset(center.x, this.size.height * 0.18f),
            end = Offset(center.x, this.size.height * 0.82f),
            strokeWidth = stroke, cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(this.size.width * 0.18f, center.y),
            end = Offset(this.size.width * 0.82f, center.y),
            strokeWidth = stroke, cap = StrokeCap.Round
        )
    }
}
