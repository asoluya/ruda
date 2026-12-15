package com.ruda.app.nativefeed

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.ruda.app.Haptics
import com.ruda.app.MainActivity
import com.ruda.app.R
import com.ruda.app.ui.rudaPageColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import top.yukonga.miuix.kmp.basic.Text

// 原生发布页：选图/拍照 + 标题 + 正文 + 话题全原生编辑；点发布后
// 桥页代点官方创作中心上传发布（官方自己发请求），状态行实时回报
// 阶段，失败明确报错不假装成功。
@Composable
internal fun PublishScreen(
    activity: MainActivity,
    state: NativeShellState,
    api: RudaNativeApi,
    bridge: SignBridge,
    backdrop: LayerBackdrop,
    onBack: () -> Unit,
    onPublished: () -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    val images = remember { mutableStateListOf<Uri>() }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var topicInput by remember { mutableStateOf("") }
    val topics = remember { mutableStateListOf<String>() }
    var publishing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun addImages(picked: List<Uri>) {
        val room = 18 - images.size
        if (room <= 0) {
            Toast.makeText(activity, "最多 18 张", Toast.LENGTH_SHORT).show()
            return
        }
        images.addAll(picked.filter { it !in images }.take(room))
        if (picked.size > room) {
            Toast.makeText(activity, "最多 18 张，已截取", Toast.LENGTH_SHORT)
                .show()
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(18)
    ) { uris -> addImages(uris) }
    val camera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = cameraUri
        if (ok && uri != null) addImages(listOf(uri))
    }

    fun launchCamera() {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,
                "ruda_" + System.currentTimeMillis() + ".jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/Ruda")
            }
        }
        val uri = activity.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            Toast.makeText(activity, "相机不可用", Toast.LENGTH_SHORT).show()
            return
        }
        cameraUri = uri
        camera.launch(uri)
    }

    fun publish() {
        if (publishing) return
        if (images.isEmpty()) {
            Toast.makeText(activity, "先选图片", Toast.LENGTH_SHORT).show()
            return
        }
        if (title.isBlank() && content.isBlank()) {
            Toast.makeText(activity, "标题和正文至少填一个",
                Toast.LENGTH_SHORT).show()
            return
        }
        Haptics.play(activity, Haptics.TAP)
        publishing = true
        status = "准备发布…"
        api.publishNote(
            uris = images.toList(),
            title = title,
            content = content,
            topics = topics.toList(),
            onStage = { status = it }
        ) { result ->
            publishing = false
            result.onSuccess {
                status = "发布成功"
                Toast.makeText(activity, "发布成功", Toast.LENGTH_SHORT).show()
                onPublished()
            }.onFailure { error ->
                status = error.message ?: "发布失败"
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .layerBackdrop(backdrop)
            .background(colors.page)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶栏：返回 + 标题 + 发布钮（玻璃胶囊，同其他原生页）。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .liquidGlass(backdrop, RoundedCornerShape(22.dp),
                        surfaceAlpha = 0.45f)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = !publishing) { onBack() }
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassIcon(R.drawable.ic_glass_back, 18)
                    Text(text = "返回", color = colors.primaryText,
                        fontSize = 15.sp)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "发布笔记",
                    color = colors.primaryText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (publishing) colors.brand.copy(alpha = 0.45f)
                            else colors.brand
                        )
                        .clickable(enabled = !publishing) { publish() }
                        .padding(horizontal = 20.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = if (publishing) "发布中…" else "发布",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 32.dp)
            ) {
                // 图片网格：3 列，末尾选图/拍照两个入口格。
                val cells = images.size + 2
                val rows = (cells + 2) / 3
                for (row in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (col in 0 until 3) {
                            val index = row * 3 + col
                            Box(modifier = Modifier.weight(1f)) {
                                when {
                                    index < images.size -> Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(colors.field)
                                    ) {
                                        AsyncImage(
                                            model = images[index],
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(5.dp)
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Color.Black.copy(alpha = 0.55f))
                                                .clickable(enabled = !publishing) {
                                                    images.removeAt(index)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = "×", color = Color.White,
                                                fontSize = 14.sp)
                                        }
                                        if (index == 0) {
                                            Text(
                                                text = "封面",
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(5.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(colors.brand)
                                                    .padding(
                                                        horizontal = 5.dp,
                                                        vertical = 1.dp)
                                            )
                                        }
                                    }
                                    index == images.size -> PublishEntryCell(
                                        label = "选图", colors = colors,
                                        enabled = !publishing
                                    ) {
                                        picker.launch(
                                            PickVisualMediaRequest(
                                                ActivityResultContracts
                                                    .PickVisualMedia.ImageOnly))
                                    }
                                    index == images.size + 1 -> PublishEntryCell(
                                        label = "拍照", colors = colors,
                                        enabled = !publishing
                                    ) { launchCamera() }
                                    else -> Spacer(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    text = "已选 " + images.size + "/18 张，第一张为封面",
                    color = colors.secondaryText, fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(14.dp))

                // 标题/正文卡片。
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.card)
                        .border(1.dp, colors.divider, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    BasicTextField(
                        value = title,
                        onValueChange = { if (it.length <= 20) title = it },
                        enabled = !publishing,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = colors.primaryText, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(colors.brand),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (title.isEmpty()) {
                                Text(text = "填写标题（20 字内）",
                                    color = colors.secondaryText,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold)
                            }
                            inner()
                        }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.divider)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    BasicTextField(
                        value = content,
                        onValueChange = { if (it.length <= 1000) content = it },
                        enabled = !publishing,
                        textStyle = TextStyle(
                            color = colors.primaryText, fontSize = 15.sp,
                            lineHeight = 22.sp),
                        cursorBrush = SolidColor(colors.brand),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp),
                        decorationBox = { inner ->
                            if (content.isEmpty()) {
                                Text(text = "分享你的想法…",
                                    color = colors.secondaryText,
                                    fontSize = 15.sp)
                            }
                            inner()
                        }
                    )
                    Text(
                        text = content.length.toString() + "/1000",
                        color = colors.secondaryText, fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))

                // 话题：输入回车/添加成胶囊，点胶囊删除；发布时拼
                // 进正文末尾 #话题 交官方识别。
                Text(text = "话题", color = colors.primaryText,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                if (topics.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        topics.forEach { topic ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.brand.copy(alpha = 0.14f))
                                    .clickable(enabled = !publishing) {
                                        topics.remove(topic)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text(text = "#" + topic + " ×",
                                    color = colors.brand, fontSize = 13.sp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.field)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = topicInput,
                            onValueChange = { topicInput = it },
                            enabled = !publishing,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = colors.primaryText, fontSize = 14.sp),
                            cursorBrush = SolidColor(colors.brand),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (topicInput.isEmpty()) {
                                    Text(text = "添加话题，如 日常",
                                        color = colors.secondaryText,
                                        fontSize = 14.sp)
                                }
                                inner()
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ActionPill("添加", colors.brand) {
                        val t = topicInput.trim().trimStart('#')
                            .replace(" ", "")
                        if (t.isNotBlank() && t !in topics) topics.add(t)
                        topicInput = ""
                    }
                }

                if (status.isNotBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = status,
                        color = if (status == "发布成功") colors.brand
                        else colors.secondaryText,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PublishEntryCell(
    label: String,
    colors: rudaPageColors,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.field)
            .border(1.dp, colors.divider, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = "+", color = colors.secondaryText, fontSize = 26.sp)
            Text(text = label, color = colors.secondaryText, fontSize = 13.sp)
        }
    }
}
