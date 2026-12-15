package com.ruda.app.ui

import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ruda.app.AppSettings
import com.ruda.app.EyeCareOverlay
import com.ruda.app.Haptics
import com.ruda.app.R
import com.ruda.app.SettingsActivity
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * Compose 设置页（混合方案）：
 * - 本文件是真 Compose：顶栏、品牌头、全部顶层设置行/开关、玻璃卡片、摘要刷新。
 * - 二级面板（多账号 / 外观与主题 / 自定义颜色 / 护眼 / 阅读增强 / 底栏排序 /
 *   内容过滤 / 悬浮球 / 更新提示 / 协议 / 咖啡 / 项目支持）保留
 *   [SettingsActivity] 原有 Dialog 逻辑，经其 compose* 桥接方法打开，
 *   设置读写仍走 AppSettings / AccountStore / ThemeColor，不丢功能。
 * - 烟花彩蛋的 FireworksOverlayView 以 AndroidView 托管在 Compose 之上。
 */

internal data class rudaPageColors(
    val dark: Boolean,
    val brand: Color,
    val page: Color,
    val glassSurface: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val divider: Color,
    val card: Color,
    val selectedChip: Color,
    val field: Color
)

internal fun rudaPageColors(dark: Boolean, brandColorInt: Int): rudaPageColors {
    return if (dark) {
        rudaPageColors(
            dark = true,
            brand = Color(brandColorInt),
            page = Color(10, 10, 10),
            glassSurface = Color(26, 26, 26).copy(alpha = 0.72f),
            primaryText = Color(242, 242, 242),
            secondaryText = Color(168, 168, 168),
            divider = Color(44, 44, 44),
            card = Color(28, 28, 30),
            selectedChip = Color(48, 48, 52),
            field = Color(36, 36, 38)
        )
    } else {
        rudaPageColors(
            dark = false,
            brand = Color(brandColorInt),
            page = Color(242, 242, 244),
            glassSurface = Color(247, 247, 247).copy(alpha = 0.68f),
            primaryText = Color(26, 26, 28),
            secondaryText = Color(138, 138, 142),
            divider = Color(232, 232, 232),
            card = Color.White,
            selectedChip = Color(242, 242, 244),
            field = Color(245, 245, 246)
        )
    }
}

/** 被玻璃面板采样的背景：页面底色 + 主题色柔光团（录制进 backdrop）。 */
@Composable
internal fun rudaGlassBackground(colors: rudaPageColors, modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(colors.page)) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(340.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            colors.brand.copy(alpha = if (colors.dark) 0.30f else 0.20f),
                            Color.Transparent
                        )
                    ),
                    CircleShape
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(300.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            colors.brand.copy(alpha = if (colors.dark) 0.16f else 0.10f),
                            Color.Transparent
                        )
                    ),
                    CircleShape
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(320.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            colors.brand.copy(alpha = if (colors.dark) 0.20f else 0.12f),
                            Color.Transparent
                        )
                    ),
                    CircleShape
                )
        )
    }
}

/** Kyant0 backdrop 液态玻璃面板：vibrancy + blur + lens 折射（色散）+ 高光边。 */
@Composable
internal fun rudaGlassPanel(
    backdrop: Backdrop,
    colors: rudaPageColors,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { RoundedCornerShape(16.dp) },
            effects = {
                vibrancy()
                blur(10.dp.toPx())
                lens(12.dp.toPx(), 18.dp.toPx(), chromaticAberration = true)
            },
            highlight = { Highlight.Plain.copy(alpha = 0.55f) },
            onDrawSurface = { drawRect(colors.glassSurface) }
        ),
        content = content
    )
}

@Composable
internal fun rudaTopBar(
    title: String,
    colors: rudaPageColors,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(start = 6.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable { onBack() }
                .semantics { contentDescription = "返回" },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.ic_back_round),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colors.primaryText),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(11.dp)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            color = colors.primaryText,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun rudaSectionTitle(text: String, colors: rudaPageColors) {
    Text(
        text = text,
        color = colors.secondaryText,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
    )
}

@Composable
internal fun rudaRowDivider(colors: rudaPageColors) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(1.dp)
            .background(colors.divider)
    )
}

/** 信息行：标题 + 右侧摘要 + chevron；可长按（版本行用）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rudaInfoRow(
    colors: rudaPageColors,
    title: String,
    summary: String,
    showChevron: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = colors.primaryText,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = summary,
            color = colors.secondaryText,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 220.dp)
        )
        if (showChevron) {
            Spacer(modifier = Modifier.width(6.dp))
            Image(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colors.secondaryText),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** 开关行：Miuix Switch，选中轨道用主题色（与原程序化 Switch 一致）。 */
@Composable
internal fun rudaSwitchRow(
    colors: rudaPageColors,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = colors.primaryText,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.switchColors(
                checkedTrackColor = colors.brand,
                checkedThumbColor = Color.White
            )
        )
    }
}

fun setSettingsComposeContent(activity: SettingsActivity) {
    val dark = activity.composeDarkMode()
    activity.setContent {
        MiuixTheme(colors = if (dark) darkColorScheme() else lightColorScheme()) {
            rudaSettingsScreen(activity)
        }
    }
}

@Composable
fun rudaSettingsScreen(activity: SettingsActivity) {
    val colors = rudaPageColors(activity.composeDarkMode(), activity.composeBrandColor())
    val backdrop = rememberLayerBackdrop()

    // 原 Dialog 改完设置后经桥接回调 bump tick，摘要/开关就地重读，不重建页面。
    var refreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(activity) {
        activity.setComposeSummaryRefresh { refreshTick++ }
        onDispose { activity.setComposeSummaryRefresh(null) }
    }
    // 读取 tick 以订阅刷新；摘要每次重组都从原逻辑类现读。
    val tick = refreshTick
    val accountSummary = remember(tick) { activity.composeAccountSummary() }
    val appearanceSummary = remember(tick) { activity.composeAppearanceSummary() }
    val eyeCareSummary = remember(tick) { activity.composeEyeCareSummary() }
    val readingSummary = remember(tick) { activity.composeReadingSummary() }
    val filterSummary = remember(tick) { activity.composeFilterSummary() }
    val versionLabel = remember(tick) { activity.composeVersionLabel() }
    val versionRowLabel = remember(tick) { activity.composeVersionRowLabel() }
    val updatePromptDisabled = remember(tick) { activity.composeUpdatePromptDisabled() }
    var hapticEnabled by remember(tick) {
        mutableStateOf(AppSettings.isHapticFeedbackEnabled(activity))
    }
    var eyeCareEnabled by remember(tick) {
        mutableStateOf(AppSettings.isEyeCareEnabled(activity))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        rudaGlassBackground(
            colors = colors,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
        )
        Column(modifier = Modifier.fillMaxSize()) {
            rudaTopBar(title = "设置", colors = colors) {
                Haptics.play(activity, Haptics.TAP)
                activity.finish()
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 30.dp)
            ) {
                // 品牌头：图标连点 7 次触发烟花彩蛋（计数/提示在 Activity 桥接里）
                val iconInteraction = remember { MutableInteractionSource() }
                val iconPressed by iconInteraction.collectIsPressedAsState()
                val iconScale by animateFloatAsState(
                    targetValue = if (iconPressed) 0.92f else 1f,
                    label = "brandIconScale"
                )
                Image(
                    painter = painterResource(R.drawable.ic_launcher),
                    contentDescription = "小红笺图标，连续点击可触发彩蛋",
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 10.dp)
                        .size(78.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                        .clickable(
                            interactionSource = iconInteraction,
                            indication = null
                        ) { activity.onBrandIconTapFromCompose() }
                )
                Text(
                    text = stringResource(R.string.app_name),
                    color = colors.brand,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                )
                Text(
                    text = stringResource(R.string.app_slogan),
                    color = colors.brand,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                )

                rudaSectionTitle("关于应用", colors)
                rudaGlassPanel(backdrop, colors, Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.app_intro),
                        color = colors.secondaryText,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                rudaGlassPanel(backdrop, colors, Modifier.fillMaxWidth()) {
                    rudaInfoRow(colors, "多账号", accountSummary, onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.openAccountsPanel()
                    })
                }

                rudaSectionTitle("浏览设置", colors)
                rudaGlassPanel(backdrop, colors, Modifier.fillMaxWidth()) {
                    rudaInfoRow(colors, "外观与主题", appearanceSummary, onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.openAppearancePanel()
                    })
                    rudaRowDivider(colors)
                    rudaSwitchRow(colors, "触感反馈", hapticEnabled) { enabled ->
                        // 与原 addSwitchRow 一致：先震再写设置（关掉那一下震、开启那一下不震）
                        Haptics.play(activity, Haptics.TAP)
                        AppSettings.setHapticFeedbackEnabled(activity, enabled)
                        hapticEnabled = enabled
                    }
                    rudaRowDivider(colors)
                    rudaInfoRow(colors, "笔记工具", "导出 / 下载 / 摘要 / 诊断", onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.openNoteToolkitFromCompose()
                    })
                    rudaRowDivider(colors)
                    // 护眼行：左侧标题+摘要点开面板，右侧开关快速开关
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(start = 16.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    Haptics.play(activity, Haptics.TAP)
                                    activity.openEyeCarePanel()
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = "护眼模式",
                                color = colors.primaryText,
                                fontSize = 15.sp
                            )
                            Text(
                                text = eyeCareSummary,
                                color = colors.secondaryText,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Switch(
                            checked = eyeCareEnabled,
                            onCheckedChange = { enabled ->
                                Haptics.play(activity, Haptics.TAP)
                                AppSettings.setEyeCareEnabled(activity, enabled)
                                eyeCareEnabled = enabled
                                EyeCareOverlay.refresh(activity)
                                refreshTick++
                            },
                            colors = SwitchDefaults.switchColors(
                                checkedTrackColor = colors.brand,
                                checkedThumbColor = Color.White
                            )
                        )
                    }
                    rudaRowDivider(colors)
                    rudaInfoRow(colors, "阅读增强", readingSummary, onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.openReadingPanel()
                    })
                }

                Spacer(modifier = Modifier.height(12.dp))
                rudaGlassPanel(backdrop, colors, Modifier.fillMaxWidth()) {
                    rudaInfoRow(colors, "内容过滤", filterSummary, onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.openFilterPanel()
                    })
                }

                rudaSectionTitle("使用与支持", colors)
                rudaGlassPanel(backdrop, colors, Modifier.fillMaxWidth()) {
                    rudaInfoRow(
                        colors = colors,
                        title = versionRowLabel,
                        summary = versionLabel,
                        showChevron = !updatePromptDisabled,
                        onClick = { activity.onVersionRowClickFromCompose() },
                        onLongClick = { activity.openUpdateOptionsPanel() }
                    )
                    rudaRowDivider(colors)
                    rudaInfoRow(colors, "悬浮球设置", "查看", onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.showFloatingBallSettingsDialog()
                    })
                    rudaRowDivider(colors)
                    rudaInfoRow(colors, "下载管理", "查看", onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.openDownloadManagerFromCompose()
                    })
                    rudaRowDivider(colors)
                    rudaInfoRow(colors, "导出日志", "分享/保存", onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.exportLog()
                    })
                    rudaRowDivider(colors)
                    rudaInfoRow(colors, "使用说明与免责声明", "查看", onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.showAgreementDialog()
                    })
                    rudaRowDivider(colors)
                    rudaInfoRow(
                        colors,
                        "官方 QQ 群",
                        stringResource(R.string.official_qq_group),
                        onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.openQqGroup()
                    })
                    rudaRowDivider(colors)
                    rudaInfoRow(colors, "请作者喝杯咖啡", "微信 / 支付宝", onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.showCoffeeDialog()
                    })
                    rudaRowDivider(colors)
                    rudaInfoRow(colors, "项目支持", "项目赞助 / 技术支持", onClick = {
                        Haptics.play(activity, Haptics.TAP)
                        activity.showSupportersDialog()
                    })
                }

                Text(
                    text = "小红笺 · 让浏览回归纯粹",
                    color = colors.secondaryText,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                )
                Text(
                    text = "以后长按底栏「主页」可再次进入设置",
                    color = colors.secondaryText,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
            }
        }
        // 烟花彩蛋覆盖层：原 View 托管，不可点击、默认 GONE，launch 时自显
        AndroidView(
            factory = { activity.composeFireworksOverlay() },
            modifier = Modifier.fillMaxSize()
        )
    }
}
