package com.ruda.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruda.app.MainActivity
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * 主壳 Compose 化：底栏悬浮玻璃胶囊 + 三个悬浮玻璃球。
 * MainActivity 仍持有全部业务逻辑（导航、下载、拖动、显隐、注入），
 * 本文件只负责渲染与点击回调；状态经 [MainShellState] 由 Java 侧推送。
 * 玻璃用 Kyant0 backdrop 真折射（vibrancy+blur+lens+高光+内外阴影）；
 * 采样源是壳内画布色+主题色柔光——WebView 是原生 Surface，
 * Compose backdrop 采不到网页像素，这是与 Mibo 全 Compose 的固有差距。
 */

class MainShellTab(val key: String, val iconRes: Int, val label: String, val selectedIconRes: Int = iconRes)

class MainShellState {
    var dark by mutableStateOf(false)
    var brandColor by mutableStateOf(0xFFFF2442.toInt())
    var selectedKey by mutableStateOf("HOME")
    var tabs by mutableStateOf<List<MainShellTab>>(emptyList())
    // 消息未读数（Java 侧有数据源时推送，0 不显示红点，不造假数）。
    var messageBadge by mutableStateOf(0)
}

/** 底栏 ComposeView：高度与原程序化底栏一致（62dp 行），外边距由 Java 侧 LayoutParams 给。 */
fun createBottomBarComposeView(
    activity: MainActivity,
    state: MainShellState,
    onTabClick: (String) -> Unit,
    onMeLongClick: () -> Unit
): ComposeView {
    return ComposeView(activity).apply {
        setContent {
            MiuixTheme(colors = if (state.dark) darkColorScheme() else lightColorScheme()) {
                rudaBottomBar(state, onTabClick, onMeLongClick)
            }
        }
    }
}

/**
 * 悬浮球 ComposeView：内容不可点击，点击/长按/拖动仍由 Java 侧
 * OnTouchListener + OnClickListener 处理（与原 ImageView 行为一致）。
 */
fun createBallComposeView(
    activity: MainActivity,
    state: MainShellState,
    iconRes: Int,
    iconPaddingDp: Int,
    description: String
): ComposeView {
    return ComposeView(activity).apply {
        contentDescription = description
        setContent {
            MiuixTheme(colors = if (state.dark) darkColorScheme() else lightColorScheme()) {
                rudaGlassBall(state, iconRes, iconPaddingDp, description)
            }
        }
    }
}

@Composable
private fun ShellGlassBackground(colors: rudaPageColors, modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(colors.page)) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(120.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            colors.brand.copy(alpha = if (colors.dark) 0.28f else 0.18f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun rudaBottomBar(
    state: MainShellState,
    onTabClick: (String) -> Unit,
    onMeLongClick: () -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    val backdrop = rememberLayerBackdrop()
    val unselected = Color(168, 168, 168)
    val tabs = state.tabs
    val selectedIndex = tabs.indexOfFirst { it.key == state.selectedKey }
    // 按压与指示胶囊手感对齐 Mibo 液态玻璃（与原生层底栏同参数）：
    // 按下整条胀 4% + lens 增强，指示胶囊弹簧滑动按速度拉伸，
    // 条目按压胀起不缩小，松开弹簧回弹。
    val indicatorPos = remember { Animatable(selectedIndex.coerceAtLeast(0).toFloat()) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0) {
            indicatorPos.animateTo(
                selectedIndex.toFloat(),
                spring(dampingRatio = 0.72f, stiffness = 300f)
            )
        }
    }
    // 拖动效果（与原生层底栏一致）：胶囊跟手指横移，松手落格
    // 切换；轻点走原点击，「我」长按进设置保留。
    var barPressed by remember { mutableStateOf(false) }
    var pressedIndex by remember { mutableStateOf(-1) }
    val anyPressed = barPressed
    val dragScope = rememberCoroutineScope()
    val pressProgress by animateFloatAsState(
        targetValue = if (anyPressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "barPressProgress"
    )
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (selectedIndex >= 0 &&
            tabs.getOrNull(selectedIndex)?.key != "PUBLISH") 1f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 400f),
        label = "indicatorAlpha"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .graphicsLayer {
                val scale = 1f + 0.04f * pressProgress
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(tabs.size, state.selectedKey) {
                if (tabs.isEmpty()) return@pointerInput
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
                        var longPressed = false
                        barPressed = true
                        pressedIndex = startIndex
                        var upX = startX
                        var cancelled = false
                        while (true) {
                            val event = withTimeoutOrNull(
                                viewConfiguration.longPressTimeoutMillis
                            ) { awaitPointerEvent() }
                            if (event == null) {
                                if (!dragging && !longPressed &&
                                    tabs[startIndex].key == "ME"
                                ) {
                                    longPressed = true
                                    onMeLongClick()
                                }
                                continue
                            }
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
                                pressedIndex = kotlin.math.round(pos).toInt()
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
                        if (!cancelled && !longPressed) {
                            if (dragging) {
                                val target = kotlin.math.round(posAt(upX)).toInt()
                                if (tabs[target].key == state.selectedKey) {
                                    dragScope.launch {
                                        indicatorPos.animateTo(
                                            selectedIndex.coerceAtLeast(0).toFloat(),
                                            spring(dampingRatio = 0.72f, stiffness = 300f)
                                        )
                                    }
                                } else {
                                    onTabClick(tabs[target].key)
                                }
                            } else {
                                onTabClick(tabs[startIndex].key)
                            }
                        } else if (dragging) {
                            dragScope.launch {
                                indicatorPos.animateTo(
                                    selectedIndex.coerceAtLeast(0).toFloat(),
                                    spring(dampingRatio = 0.72f, stiffness = 300f)
                                )
                            }
                        }
                    }
                }
            }
    ) {
        ShellGlassBackground(
            colors = colors,
            modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { RoundedCornerShape(30.dp) },
                    effects = {
                        vibrancy()
                        blur(10.dp.toPx())
                        lens(
                            (20f + 7f * pressProgress).dp.toPx(),
                            (30f + 10f * pressProgress).dp.toPx(),
                            chromaticAberration = true
                        )
                    },
                    highlight = { Highlight.Plain.copy(alpha = 0.55f) },
                    shadow = { Shadow(radius = 24.dp, color = Color.Black.copy(alpha = 0.12f)) },
                    innerShadow = { InnerShadow(radius = 8.dp) },
                    onDrawSurface = {
                        drawRect(colors.glassSurface.copy(alpha = 0.36f + 0.06f * pressProgress))
                    }
                )
        )
        if (tabs.isNotEmpty()) {
            val tabWidth = (maxWidth - 4.dp) / tabs.size
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 2.dp + tabWidth * (indicatorPos.value + 0.5f) - 28.dp)
                    .size(width = 56.dp, height = 40.dp)
                    .graphicsLayer {
                        val stretch = (kotlin.math.abs(indicatorPos.velocity) * 0.10f)
                            .coerceAtMost(0.45f)
                        scaleX = (1f + stretch) * (1f + 0.06f * pressProgress)
                        scaleY = (1f - stretch * 0.35f) * (1f + 0.10f * pressProgress)
                        alpha = indicatorAlpha
                    }
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.18f))
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            )
        }
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = tab.key == state.selectedKey
                val tint = if (selected) Color.White else unselected
                val pressed = pressedIndex == index
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 1.14f else 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                    label = "tabPressScale"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .semantics { contentDescription = tab.label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (tab.key == "PUBLISH") {
                        // 设计稿中央红色发布钮：渐变圆角块 + 白色加号，无文字。
                        Box(
                            modifier = Modifier
                                .size(width = 56.dp, height = 40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFFF5A3C), colors.brand)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+",
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Box(
                                modifier = Modifier.size(width = 56.dp, height = 40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                // 玻璃图标自带半透明填充+高光描边，不再 tint 压平；
                                // 纯图标无文字，图标放大居中。
                                Image(
                                    painter = painterResource(
                                        if (selected) tab.selectedIconRes else tab.iconRes
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(27.dp)
                                )
                            }
                            if (tab.key == "MESSAGES" && state.messageBadge > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.brand)
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (state.messageBadge > 99) "99+"
                                        else state.messageBadge.toString(),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rudaGlassBall(
    state: MainShellState,
    iconRes: Int,
    iconPaddingDp: Int,
    description: String
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    val backdrop = rememberLayerBackdrop()
    // 浅色玻璃上图标用主题色、深色用近白（与原 applyBallTheme 一致）
    val iconTint = if (state.dark) Color(242, 243, 245) else colors.brand

    Box(modifier = Modifier.fillMaxSize()) {
        ShellGlassBackground(
            colors = colors,
            modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { CircleShape },
                    effects = {
                        vibrancy()
                        blur(8.dp.toPx())
                        lens(18.dp.toPx(), 26.dp.toPx(), chromaticAberration = true)
                    },
                    highlight = { Highlight.Plain.copy(alpha = 0.55f) },
                    shadow = { Shadow(radius = 18.dp, color = Color.Black.copy(alpha = 0.14f)) },
                    innerShadow = { InnerShadow(radius = 6.dp) },
                    onDrawSurface = { drawRect(colors.glassSurface.copy(alpha = 0.36f)) }
                )
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().padding(iconPaddingDp.dp)
            )
        }
    }
}
