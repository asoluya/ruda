package com.ruda.app.nativefeed

import android.graphics.Bitmap
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruda.app.MainActivity
import com.ruda.app.R
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

// 原生登录页状态：MainActivity 登录闸门驱动，JS 代填代点官方登录框的结果回写这里。
class NativeLoginState {
    var dark by mutableStateOf(false)
    var status by mutableStateOf("")
    var error by mutableStateOf("")
    // 发码与提交分开：共用 busy 时点获取验证码按钮就误显「登录中…」
    var sending by mutableStateOf(false)
    var submitting by mutableStateOf(false)
    val busy: Boolean get() = sending || submitting
    var codeSentTick by mutableIntStateOf(0)
    var qrBitmap by mutableStateOf<Bitmap?>(null)
    var qrMode by mutableStateOf(false)

    // 发码成功原子确认：清「发送中…」、清错误、状态改已发送并
    // 触发 60 秒倒计时（codeSentTick 变化驱动 LaunchedEffect）。
    fun markCodeSent() {
        sending = false
        error = ""
        status = "验证码已发送"
        codeSentTick++
    }

    fun reset() {
        status = ""
        error = ""
        sending = false
        submitting = false
        qrBitmap = null
        qrMode = false
    }
}

private val LoginRed = Color(0xFFFF2442)

// 日夜两套登录配色，state.dark 驱动（菜单开关持久化后同步进来）。
private class LoginPalette(dark: Boolean) {
    val bg = if (dark) Color(0xFF0A0A0A) else Color(0xFFF7F7F8)
    val card = if (dark) Color(0xFF1C1C1E) else Color.White
    val field = if (dark) Color(0xFF242426) else Color(0xFFF5F5F6)
    val text = if (dark) Color(0xFFF2F2F2) else Color(0xFF1A1A1A)
    val sub = if (dark) Color(0xFFA8A8A8) else Color(0xFF8A8A8F)
    val divider = if (dark) Color(0xFF2C2C2E) else LocalLoginPalette.current.divider
    val ring = if (dark) Color(0xFF48484A) else LocalLoginPalette.current.ring
    val disabledBtn = if (dark) Color(0xFF5A2A32) else LocalLoginPalette.current.disabledBtn
}

private val LocalLoginPalette = compositionLocalOf { LoginPalette(false) }

fun createNativeLoginComposeView(
    activity: MainActivity,
    state: NativeLoginState,
    onSendCode: (String) -> Unit,
    onLogin: (String, String) -> Unit,
    onRequestQr: (Boolean) -> Unit,
    onOpenWebLogin: () -> Unit
): FrameLayout {
    // 触摸拦截宿主：Compose 空白区不消费的点按若直接盖在 WebView 上，
    // 会穿透到垫底的官方登录页（点任意处跳网页登录）。宿主 clickable
    // 兜底消费子层未消费的触摸，子控件点击/输入不受影响。
    val host = FrameLayout(activity)
    host.isClickable = true
    host.isFocusable = true
    // 子层未消费的点按在宿主兜底吞掉，绝不穿透到垫底官方页
    // （协议链接就在勾选框旁，穿透即进协议页）。
    host.setOnTouchListener { _, _ -> true }
    val view = ComposeView(activity)
    view.layoutParams = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
    )
    view.setContent {
        MiuixTheme(colors = if (state.dark) darkColorScheme() else lightColorScheme()) {
            CompositionLocalProvider(LocalLoginPalette provides LoginPalette(state.dark)) {
            NativeLoginScreen(state, onSendCode, onLogin, onRequestQr, onOpenWebLogin)
            }
        }
    }
    host.addView(view)
    return host
}

@Composable
private fun NativeLoginScreen(
    state: NativeLoginState,
    onSendCode: (String) -> Unit,
    onLogin: (String, String) -> Unit,
    onRequestQr: (Boolean) -> Unit,
    onOpenWebLogin: () -> Unit
) {
    // rememberSaveable：切出去看短信时进程被回收/配置变化，
    // 回来手机号、已填验证码与协议勾选不丢。
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.codeSentTick) {
        if (state.codeSentTick > 0) {
            countdown = 60
            while (countdown > 0) {
                delay(1000)
                countdown--
            }
        }
    }
    // 扫码 tab：周期截获官方二维码（只截获展示，不重新生成），
    // 官方侧扫码确认后 cookie 轮询自动进发现流。
    LaunchedEffect(state.qrMode) {
        if (state.qrMode) {
            onRequestQr(false)
            while (true) {
                delay(3000)
                onRequestQr(false)
            }
        }
    }

    val phoneOk = phone.length == 11 && phone.all { it.isDigit() }
    val canLogin = phoneOk && code.length >= 4 && agreed && !state.busy

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalLoginPalette.current.bg)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(56.dp))
        Image(
            painter = painterResource(R.drawable.ic_launcher),
            contentDescription = "小红笺",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
        )
        Spacer(Modifier.height(16.dp))
        Text("登录后更精彩", color = LocalLoginPalette.current.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("手机号验证码或扫码登录", color = LocalLoginPalette.current.sub, fontSize = 13.sp)
        Spacer(Modifier.height(28.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(LocalLoginPalette.current.card)
                .padding(20.dp)
        ) {
            // 模式胶囊
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(LocalLoginPalette.current.field)
                    .padding(4.dp)
            ) {
                LoginTab("手机号登录", !state.qrMode, Modifier.weight(1f)) { state.qrMode = false }
                LoginTab("扫码登录", state.qrMode, Modifier.weight(1f)) { state.qrMode = true }
            }
            Spacer(Modifier.height(20.dp))

            if (!state.qrMode) {
                LocalLoginPalette.current.fieldBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("+86", color = LocalLoginPalette.current.text, fontSize = 15.sp)
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.width(1.dp).height(18.dp).background(LocalLoginPalette.current.divider))
                        Spacer(Modifier.width(10.dp))
                        BasicTextField(
                            value = phone,
                            onValueChange = { v -> phone = v.filter { it.isDigit() }.take(11) },
                            singleLine = true,
                            textStyle = TextStyle(color = LocalLoginPalette.current.text, fontSize = 16.sp),
                            cursorBrush = SolidColor(LoginRed),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (phone.isEmpty()) {
                                    Text("请输入手机号", color = LocalLoginPalette.current.sub, fontSize = 15.sp)
                                }
                                inner()
                            }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                LocalLoginPalette.current.fieldBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            value = code,
                            onValueChange = { v -> code = v.filter { it.isDigit() }.take(8) },
                            singleLine = true,
                            textStyle = TextStyle(color = LocalLoginPalette.current.text, fontSize = 16.sp),
                            cursorBrush = SolidColor(LoginRed),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (code.isEmpty()) {
                                    Text("请输入验证码", color = LocalLoginPalette.current.sub, fontSize = 15.sp)
                                }
                                inner()
                            }
                        )
                        val sendEnabled = phoneOk && agreed && countdown == 0 && !state.busy
                        Text(
                            text = when {
                                countdown > 0 -> "${countdown}s 后重发"
                                state.sending -> "发送中…"
                                else -> "获取验证码"
                            },
                            color = if (sendEnabled) LoginRed else LocalLoginPalette.current.sub,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = sendEnabled) { onSendCode(phone) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { agreed = !agreed }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(if (agreed) LoginRed else Color.Transparent)
                            .border(1.dp, if (agreed) LoginRed else LocalLoginPalette.current.ring, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (agreed) Text("✓", color = Color.White, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "我已阅读并同意《用户协议》与《隐私政策》",
                        color = LocalLoginPalette.current.sub, fontSize = 12.sp
                    )
                }
                Spacer(Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(CircleShape)
                        .background(if (canLogin) LoginRed else LocalLoginPalette.current.disabledBtn)
                        .clickable(enabled = canLogin) { onLogin(phone, code) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (state.submitting) "登录中…" else "登录",
                        color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(208.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(LocalLoginPalette.current.field)
                            .clickable { onRequestQr(true) },
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = state.qrBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "登录二维码",
                                modifier = Modifier.size(192.dp)
                            )
                        } else {
                            Text("二维码获取中…", color = LocalLoginPalette.current.sub, fontSize = 14.sp)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "用小红书 App 扫码登录，点二维码刷新",
                        color = LocalLoginPalette.current.sub, fontSize = 13.sp, textAlign = TextAlign.Center
                    )
                }
            }

            if (state.error.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(state.error, color = LoginRed, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth())
            } else if (state.status.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(state.status, color = LocalLoginPalette.current.sub, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth())
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            "遇到问题？使用网页登录",
            color = LocalLoginPalette.current.sub, fontSize = 13.sp,
            modifier = Modifier
                .clip(CircleShape)
                .clickable { onOpenWebLogin() }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun LoginTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(if (selected) LocalLoginPalette.current.card else Color.Transparent)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) LocalLoginPalette.current.text else LocalLoginPalette.current.sub,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun LocalLoginPalette.current.fieldBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .background(LocalLoginPalette.current.field)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        content()
    }
}
