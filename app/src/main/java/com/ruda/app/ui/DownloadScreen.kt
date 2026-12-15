package com.ruda.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ruda.app.AppLog
import com.ruda.app.DownloadStore
import com.ruda.app.ThemeColor
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/**
 * 下载管理页：全量真 Compose 重写（原 DownloadManagerActivity 342 行程序化 View）。
 * 数据仍走 DownloadStore，每 800ms 轮询快照（仅 RESUMED 时，与原 onResume/onPause 一致）；
 * 打开文件 / 打开系统下载目录 / 删除记录的 Intent 与提示文案与原版逐项一致。
 */

fun setDownloadComposeContent(activity: ComponentActivity, darkMode: Boolean) {
    activity.setContent {
        MiuixTheme(colors = if (darkMode) darkColorScheme() else lightColorScheme()) {
            rudaDownloadScreen(activity, darkMode)
        }
    }
}

@Composable
fun rudaDownloadScreen(activity: ComponentActivity, darkMode: Boolean) {
    val colors = rudaPageColors(darkMode, ThemeColor.getPrimary(activity))
    val backdrop = rememberLayerBackdrop()
    var items by remember { mutableStateOf(DownloadStore.snapshot()) }

    // 原版：onResume 起 800ms 轮询刷新列表，onPause 停。Compose 里用生命周期观察等价实现。
    DisposableEffect(activity) {
        val handler = Handler(Looper.getMainLooper())
        val refresh = object : Runnable {
            override fun run() {
                items = DownloadStore.snapshot()
                handler.postDelayed(this, 800L)
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    handler.removeCallbacks(refresh)
                    handler.post(refresh)
                }
                Lifecycle.Event.ON_PAUSE -> handler.removeCallbacks(refresh)
                else -> Unit
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose {
            activity.lifecycle.removeObserver(observer)
            handler.removeCallbacks(refresh)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        rudaGlassBackground(
            colors = colors,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
        )
        Column(modifier = Modifier.fillMaxSize()) {
            rudaTopBar(title = "下载管理", colors = colors) { activity.finish() }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 30.dp)
            ) {
                rudaGlassPanel(backdrop, colors, Modifier.fillMaxWidth()) {
                    Text(
                        text = "文件保存位置：下载/ruda",
                        color = colors.secondaryText,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.brand)
                        .clickable {
                            try {
                                activity.startActivity(
                                    Intent("android.intent.action.VIEW_DOWNLOADS")
                                )
                            } catch (e: ActivityNotFoundException) {
                                Toast.makeText(
                                    activity, "未找到系统下载管理器", Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "打开系统下载目录",
                        color = Color(ThemeColor.onPrimary(ThemeColor.getPrimary(activity))),
                        fontSize = 14.sp
                    )
                }

                Text(
                    text = "下载记录",
                    color = colors.secondaryText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
                )
                if (items.isEmpty()) {
                    Text(
                        text = "暂无下载记录",
                        color = colors.secondaryText,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 28.dp)
                    )
                } else {
                    for (item in items) {
                        rudaDownloadCard(
                            activity = activity,
                            colors = colors,
                            backdrop = backdrop,
                            item = item,
                            onRemoved = { items = DownloadStore.snapshot() }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun rudaDownloadCard(
    activity: ComponentActivity,
    colors: rudaPageColors,
    backdrop: com.kyant.backdrop.Backdrop,
    item: DownloadStore.Item,
    onRemoved: () -> Unit
) {
    var confirmDelete by remember(item.id) { mutableStateOf(false) }
    rudaGlassPanel(backdrop, colors, Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = item.name,
                color = colors.primaryText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            val failed = item.status == DownloadStore.Status.FAILED
            val statusText = when (item.status) {
                DownloadStore.Status.RUNNING ->
                    if (item.total > 0) {
                        "下载中 " + formatDownloadBytes(item.bytes) +
                            " / " + formatDownloadBytes(item.total)
                    } else {
                        "下载中 " + formatDownloadBytes(item.bytes)
                    }
                DownloadStore.Status.SUCCESS -> "已完成 · " + formatDownloadBytes(item.bytes)
                DownloadStore.Status.FAILED ->
                    if (item.error.isNullOrEmpty()) "下载失败" else "下载失败：" + item.error
            }
            Text(
                text = statusText,
                color = if (failed) Color(220, 70, 70) else colors.secondaryText,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp)
            )

            if (item.status == DownloadStore.Status.RUNNING) {
                Spacer(modifier = Modifier.height(10.dp))
                rudaDownloadProgress(
                    colors = colors,
                    fraction = if (item.total > 0) {
                        (item.bytes.toFloat() / item.total.toFloat()).coerceIn(0f, 1f)
                    } else {
                        null
                    }
                )
            } else if (item.status == DownloadStore.Status.SUCCESS) {
                val uri = item.uri
                val file = item.file
                if (uri != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 92.dp, height = 36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.brand)
                            .clickable { openDownloadedFile(activity, item) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "打开",
                            color = Color(
                                ThemeColor.onPrimary(ThemeColor.getPrimary(activity))
                            ),
                            fontSize = 13.sp
                        )
                    }
                } else if (file != null) {
                    Text(
                        text = file.absolutePath,
                        color = colors.secondaryText,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            Text(
                text = "删除记录",
                color = colors.secondaryText,
                fontSize = 12.sp,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        // 有本地文件才询问是否一并删除；失败/下载中无文件，直接删记录。
                        if (item.uri != null || item.file != null) {
                            confirmDelete = true
                        } else {
                            DownloadStore.remove(item)
                            onRemoved()
                        }
                    }
                    .padding(top = 10.dp)
            )
            if (confirmDelete) {
                rudaDeleteRecordDialog(
                    colors = colors,
                    item = item,
                    onDeleteFile = {
                        confirmDelete = false
                        val deleted = deleteDownloadedFile(activity, item)
                        DownloadStore.remove(item)
                        onRemoved()
                        Toast.makeText(
                            activity,
                            if (deleted) "已删除记录和本地文件" else "本地文件删除失败，记录已删除",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onKeepFile = {
                        confirmDelete = false
                        DownloadStore.remove(item)
                        onRemoved()
                    },
                    onDismiss = { confirmDelete = false }
                )
            }
        }
    }
}

/** 删除下载记录时询问是否删除本地文件：是 / 否 / 取消，点外关闭同取消。 */
@Composable
private fun rudaDeleteRecordDialog(
    colors: rudaPageColors,
    item: DownloadStore.Item,
    onDeleteFile: () -> Unit,
    onKeepFile: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.card)
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Text(
                text = "删除这条记录？",
                color = colors.primaryText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "是否同时删除本地文件？\n" + item.name,
                color = colors.secondaryText,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.brand)
                    .clickable { onDeleteFile() }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "是，删除本地文件",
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
                    .clickable { onKeepFile() }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "否，只删除记录",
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

/** 删除本地文件：MediaStore uri 走 ContentResolver，普通文件直接 delete；任一成功即算删掉。 */
private fun deleteDownloadedFile(
    activity: ComponentActivity,
    item: DownloadStore.Item
): Boolean {
    var deleted = false
    val uri = item.uri
    if (uri != null) {
        try {
            deleted = activity.contentResolver.delete(uri, null, null) > 0
        } catch (e: Exception) {
            AppLog.e("Download", "delete uri failed id=" + item.id, e)
        }
    }
    val file = item.file
    if (file != null && file.exists()) {
        try {
            if (file.delete()) {
                deleted = true
            }
        } catch (e: Exception) {
            AppLog.e("Download", "delete file failed id=" + item.id, e)
        }
    }
    AppLog.i("Download", "delete local id=" + item.id + " name=" + item.name + " ok=" + deleted)
    return deleted
}

/** 进度条：有总量走确定进度，无总量走往返动画（等价原 ProgressBar indeterminate）。 */
@Composable
private fun rudaDownloadProgress(colors: rudaPageColors, fraction: Float?) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(colors.divider)
    ) {
        if (fraction != null) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .background(colors.brand)
            )
        } else {
            val transition = rememberInfiniteTransition(label = "downloadIndeterminate")
            val offsetFraction by transition.animateFloat(
                initialValue = -0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1100, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "downloadIndeterminateOffset"
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(maxWidth * 0.35f)
                    .offset(x = maxWidth * offsetFraction)
                    .background(colors.brand)
            )
        }
    }
}

private fun openDownloadedFile(activity: ComponentActivity, item: DownloadStore.Item) {
    val uri = item.uri ?: return
    val intent = Intent("android.intent.action.VIEW")
    intent.setDataAndType(uri, item.mimeType ?: "*/*")
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        activity.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(activity, "没有可打开该文件的应用", Toast.LENGTH_SHORT).show()
    }
}

private fun formatDownloadBytes(bytes: Long): String {
    if (bytes < 1024) {
        return "$bytes B"
    }
    if (bytes < 1048576) {
        return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
    }
    return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0)
}
