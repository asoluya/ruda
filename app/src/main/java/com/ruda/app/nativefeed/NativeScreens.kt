package com.ruda.app.nativefeed

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.ruda.app.Haptics
import com.ruda.app.MainActivity
import com.ruda.app.R
import com.ruda.app.ui.rudaPageColors
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import top.yukonga.miuix.kmp.basic.Text

// 全入口原生页：搜索/市集/消息/主页/扫码占位。
// 数据全部走 SignBridge 劫持官方响应，截不到给原生空态加重试，不跳网页。

private fun openProfile(state: NativeShellState, userId: String) {
    if (userId.isBlank()) return
    state.profileUserId = userId
    state.route = "PROFILE"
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
private fun ScreenHeader(
    state: NativeShellState,
    backdrop: LayerBackdrop,
    title: String,
    onBack: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .liquidGlass(backdrop, RoundedCornerShape(22.dp), surfaceAlpha = 0.45f)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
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
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = title,
            color = colors.primaryText,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            trailing()
            Spacer(modifier = Modifier.width(6.dp))
        }
        if (onRefresh != null) {
            ActionPill("刷新", colors.brand) { onRefresh() }
        }
    }
}

@Composable
private fun EmptyRetry(
    state: NativeShellState,
    message: String,
    loading: Boolean,
    diag: String,
    onRetry: () -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = if (loading) "获取中…"
            else cleanErrorText(message, state.diagEnabled)
                .ifBlank { "暂无内容" },
            color = colors.secondaryText,
            fontSize = 14.sp
        )
        if (!loading && state.diagEnabled && diag.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = diag, color = colors.secondaryText, fontSize = 11.sp)
        }
        if (!loading) {
            Spacer(modifier = Modifier.height(14.dp))
            ActionPill("重试", colors.brand) { onRetry() }
        }
    }
}

// 下拉刷新（消息/主页，与发现流同手感）：列表在顶部时下拉蓄力，
// 松开过阈值才刷；返回 modifier 挂到 LazyColumn 上，hint 叠在顶部。
// 同时监听底栏重按当前项信号（pageRefreshEpoch），回顶并刷新。
@Composable
private fun rememberPullRefresh(
    activity: MainActivity,
    state: NativeShellState,
    listState: LazyListState,
    loading: Boolean,
    onRefresh: () -> Unit
): Pair<Modifier, @Composable () -> Unit> {
    val colors = rudaPageColors(state.dark, state.brandColor)
    val pullState = remember { mutableFloatStateOf(0f) }
    val pullThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
    val refreshNow by rememberUpdatedState(onRefresh)
    val isLoadingNow by rememberUpdatedState(loading)
    val scope = rememberCoroutineScope()
    var seenEpoch by remember { mutableStateOf(state.pageRefreshEpoch) }
    LaunchedEffect(state.pageRefreshEpoch) {
        if (state.pageRefreshEpoch != seenEpoch) {
            seenEpoch = state.pageRefreshEpoch
            scope.launch { runCatching { listState.animateScrollToItem(0) } }
            refreshNow()
        }
    }
    val connection = remember(pullThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.Drag || isLoadingNow) return Offset.Zero
                val atTop = listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset == 0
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
    val modifier = Modifier
        .nestedScroll(connection)
        .graphicsLayer {
            translationY = pullState.floatValue.coerceAtMost(pullThresholdPx * 1.4f)
        }
    val hint: @Composable () -> Unit = {
        if (pullState.floatValue > 8f && !loading) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Text(
                    text = if (pullState.floatValue >= pullThresholdPx) "松开刷新" else "下拉刷新",
                    color = colors.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(top = 40.dp)
                )
            }
        }
    }
    return modifier to hint
}

@Composable
private fun rememberDiag(
    activity: MainActivity, bridge: SignBridge
): androidx.compose.runtime.State<String> {
    val diag = remember { mutableStateOf(bridge.lastDiag) }
    DisposableEffect(bridge) {
        bridge.onStage = { diag.value = it }
        onDispose { bridge.onStage = null }
    }
    // 诊断常开但只在失败空态展示（EmptyRetry 按 loading 门控），
    // 不再依赖调试开关，卡住时用户截图就能带回 paths。
    return remember {
        androidx.compose.runtime.derivedStateOf {
            // 只留一行关键诊断 + 一行精简 paths：旧版错误文案、diag、
            // 本处各拼一遍全量 paths，截图满屏重复还看不清。
            val clean = diag.value
                .replace(Regex("paths=\\[[^]]*]"), "")
                .replace(Regex("last=.*$"), "")
                .trim().take(220)
            clean + "\npaths=[" + bridge.capturedPaths() + "]"
        }
    }
}

// ---------- 搜索 ----------

@Composable
internal fun SearchScreen(
    activity: MainActivity,
    state: NativeShellState,
    api: RudaNativeApi,
    bridge: SignBridge,
    backdrop: LayerBackdrop,
    onOpenNote: (RudaNote) -> Unit,
    onBack: () -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    val diag by rememberDiag(activity, bridge)
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    val notes = remember { mutableStateListOf<RudaNote>() }
    var loading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf("") }
    val hotWords = remember {
        mutableStateListOf<String>().apply {
            addAll(PageCache.loadHotWords(activity))
        }
    }
    var hotError by remember { mutableStateOf("") }
    var hotLoading by remember { mutableStateOf(false) }
    val history = remember {
        mutableStateListOf<String>().apply {
            val raw = activity.getSharedPreferences("native_search", Context.MODE_PRIVATE)
                .getString("history", "").orEmpty()
            addAll(raw.split("\n").filter { it.isNotBlank() })
        }
    }

    fun saveHistory(word: String) {
        history.remove(word)
        history.add(0, word)
        while (history.size > 12) history.removeAt(history.lastIndex)
        activity.getSharedPreferences("native_search", Context.MODE_PRIVATE).edit()
            .putString("history", history.joinToString("\n")).apply()
    }

    fun loadHot() {
        if (hotLoading) return
        hotLoading = true
        hotError = ""
        api.hotWords { result ->
            hotLoading = false
            result.onSuccess { words ->
                hotWords.clear()
                hotWords.addAll(words)
                PageCache.saveHotWords(activity, words)
            }.onFailure { error ->
                if (hotWords.isEmpty()) {
                    hotError = error.message ?: "热搜没截获到"
                }
            }
        }
    }

    fun search(word: String, refresh: Boolean = true) {
        val kw = word.trim()
        if (kw.isBlank() || loading) return
        query = kw
        submitted = kw
        if (refresh) saveHistory(kw)
        loading = true
        errorText = ""
        api.searchNotes(kw, refresh) { result ->
            loading = false
            result.onSuccess { page ->
                if (refresh) notes.clear()
                val seen = notes.map { it.id }.toHashSet()
                notes.addAll(page.notes.filter { it.id !in seen })
                if (notes.isEmpty()) errorText = "没有搜到「" + kw + "」"
            }.onFailure { error ->
                if (notes.isEmpty()) {
                    errorText = error.message ?: "搜索没截获到"
                } else {
                    Toast.makeText(activity, "加载更多失败", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // 热搜缓存新鲜（预加载刚落盘）就不重复劫持，过期才后台更新。
    LaunchedEffect(Unit) {
        if (PageCache.isHotWordsStale(activity)) loadHot()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(1f)
                .fillMaxWidth()
        ) {
            ScreenHeader(state, backdrop, "搜索", onBack = onBack)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .liquidGlass(backdrop, RoundedCornerShape(22.dp), surfaceAlpha = 0.45f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchGlyph(size = 17)
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "搜索笔记、用户、好物",
                            color = colors.secondaryText, fontSize = 14.sp
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = colors.primaryText, fontSize = 15.sp),
                        cursorBrush = SolidColor(colors.brand),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search(query) }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotBlank()) {
                    Text(
                        text = "搜索",
                        color = colors.brand,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { search(query) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(colors.page)
        ) {
            when {
                submitted.isBlank() -> LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp, end = 16.dp, top = 132.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = 96.dp
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (history.isNotEmpty()) {
                        item {
                            Text(
                                text = "搜索历史", color = colors.primaryText,
                                fontSize = 15.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            WordChips(state, history) { search(it) }
                            Spacer(modifier = Modifier.height(22.dp))
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "热搜", color = colors.primaryText,
                                fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            ActionPill("刷新热搜", colors.brand) { loadHot() }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        when {
                            hotWords.isNotEmpty() -> WordChips(state, hotWords) { search(it) }
                            hotLoading -> Text(
                                text = "获取中…",
                                color = colors.secondaryText, fontSize = 13.sp
                            )
                            else -> Column {
                                Text(
                                    text = cleanErrorText(hotError.ifBlank { "热搜词获取失败" }, state.diagEnabled),
                                    color = colors.secondaryText, fontSize = 13.sp
                                )
                                if (!loading && state.diagEnabled && diag.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(text = diag, color = colors.secondaryText, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                notes.isEmpty() -> EmptyRetry(
                    state, errorText, loading, diag
                ) { search(submitted) }
                else -> LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    contentPadding = PaddingValues(
                        start = 12.dp, end = 12.dp, top = 132.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = 96.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalItemSpacing = 10.dp,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(notes, key = { it.id }) { note ->
                        NoteCard(
                            note, state,
                            onAuthorClick = { openProfile(state, note.author.id) }
                        ) {
                            Haptics.play(activity, Haptics.TAP)
                            onOpenNote(note)
                        }
                    }
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (loading) {
                                Text(
                                    text = "加载中…",
                                    color = colors.secondaryText, fontSize = 13.sp
                                )
                            } else {
                                ActionPill("加载更多", colors.brand) {
                                    search(submitted, refresh = false)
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
private fun WordChips(
    state: NativeShellState,
    words: List<String>,
    onPick: (String) -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    Column {
        words.chunked(3).forEach { row ->
            Row(modifier = Modifier.padding(bottom = 8.dp)) {
                row.forEach { word ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.card)
                            .border(
                                1.dp, colors.divider,
                                RoundedCornerShape(16.dp)
                            )
                            .clickable { onPick(word) }
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = word, color = colors.primaryText,
                            fontSize = 13.sp, maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }
        }
    }
}

// ---------- 市集 ----------

@Composable
internal fun MarketScreen(
    activity: MainActivity,
    state: NativeShellState,
    api: RudaNativeApi,
    bridge: SignBridge,
    backdrop: LayerBackdrop
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    val diag by rememberDiag(activity, bridge)
    // 缓存先渲染：进页秒出上次商品，后台刷新成功再替换。
    val goods = remember {
        mutableStateListOf<RudaProduct>().apply {
            addAll(PageCache.loadProducts(activity))
        }
    }
    var loading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf("") }

    fun load(refresh: Boolean) {
        if (loading) return
        loading = true
        errorText = ""
        api.marketGoods(refresh) { result ->
            loading = false
            result.onSuccess { list ->
                if (refresh) goods.clear()
                val seen = goods.map { it.id }.toHashSet()
                goods.addAll(list.filter { it.id !in seen })
                if (goods.isNotEmpty()) {
                    PageCache.saveProducts(activity, goods.toList())
                } else {
                    errorText = "市集商品没截获到"
                }
            }.onFailure { error ->
                if (goods.isEmpty()) {
                    errorText = error.message ?: "市集没截获到"
                } else {
                    // 有缓存保留列表，只提示，不进错误页。
                    Toast.makeText(
                        activity,
                        if (refresh) "刷新失败，显示缓存" else "加载更多失败",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    // 无缓存必刷；缓存新鲜（5 分钟内）进页不重复劫持，过期后台刷。
    LaunchedEffect(Unit) {
        if (goods.isEmpty() || PageCache.isProductsStale(activity)) {
            load(refresh = true)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f).fillMaxWidth()
        ) {
            ScreenHeader(state, backdrop, "市集", onRefresh = { load(refresh = true) })
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(colors.page)
        ) {
            if (goods.isEmpty()) {
                EmptyRetry(state, errorText, loading, diag) { load(refresh = true) }
            } else {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    contentPadding = PaddingValues(
                        start = 12.dp, end = 12.dp, top = 76.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = 96.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalItemSpacing = 10.dp,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(goods, key = { it.id }) { product ->
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.card)
                                .border(
                                    1.dp, colors.divider,
                                    RoundedCornerShape(18.dp)
                                )
                                .clickable {
                                    Toast.makeText(
                                        activity,
                                        product.title + " " + product.priceText +
                                            "（商品详情暂未原生化）",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                        ) {
                            RudaAsyncImage(
                                originalUrl = product.coverUrl,
                                contentDescription = product.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                maxWidth = 720
                            )
                            Text(
                                text = product.title,
                                color = colors.primaryText,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(
                                    start = 10.dp, end = 10.dp, top = 8.dp
                                )
                            )
                            Row(
                                modifier = Modifier.padding(
                                    start = 10.dp, end = 10.dp, top = 5.dp, bottom = 10.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = product.priceText,
                                    color = colors.brand,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (product.shopName.isNotBlank()) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = product.shopName,
                                        color = colors.secondaryText,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (loading) {
                                Text(
                                    text = "加载中…",
                                    color = colors.secondaryText, fontSize = 13.sp
                                )
                            } else {
                                ActionPill("加载更多", colors.brand) { load(refresh = false) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- 消息 ----------

@Composable
internal fun MessagesScreen(
    activity: MainActivity,
    state: NativeShellState,
    api: RudaNativeApi,
    bridge: SignBridge,
    backdrop: LayerBackdrop,
    onOpenNote: (RudaNote) -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    val diag by rememberDiag(activity, bridge)
    var kind by remember { mutableStateOf("notification") }
    // 缓存先渲染（预加载已落盘）：进页秒出，后台刷新替换。
    val msgItems = remember {
        mutableStateListOf<RudaMessageItem>().apply {
            addAll(PageCache.loadMessages(activity, "notification"))
        }
    }
    var loading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf("") }
    var loadedKind by remember { mutableStateOf("") }
    var loadToken by remember { mutableStateOf(0) }
    var loadingKind by remember { mutableStateOf("") }

    fun load(target: String) {
        // 同 tab 重复点刷新不叠请求（两个 waiter 抢同一条截获必有一个等满超时）；
        // 切 tab 必须能顶掉在途旧请求，否则新 tab 永远不发、页面假死在加载态。
        if (loading && loadingKind == target) return
        loadingKind = target
        val token = ++loadToken
        loading = true
        errorText = ""
        api.messageList(target) { result ->
            if (token != loadToken) return@messageList
            loading = false
            if (target != kind) return@messageList
            result.onSuccess { list ->
                msgItems.clear()
                msgItems.addAll(list)
                loadedKind = target
                PageCache.saveMessages(activity, target, list)
                if (msgItems.isEmpty()) errorText = "暂无消息"
            }.onFailure { error ->
                // 有缓存保留缓存列表，只在无缓存时进错误空态。
                if (msgItems.isEmpty()) {
                    errorText = error.message ?: "消息没截获到"
                } else {
                    loadedKind = target
                }
            }
        }
    }

    // 下拉 / 重按底栏「消息」刷新当前 tab。
    val msgListState = rememberLazyListState()
    val (msgPullModifier, msgPullHint) = rememberPullRefresh(
        activity, state, msgListState, loading
    ) { load(kind) }

    LaunchedEffect(kind) {
        if (loadedKind != kind) {
            // 先换该 tab 缓存秒出；缓存新鲜就不重复劫持，过期后台刷。
            msgItems.clear()
            msgItems.addAll(PageCache.loadMessages(activity, kind))
            if (PageCache.isMessagesStale(activity, kind)) {
                load(kind)
            } else {
                loadedKind = kind
                if (msgItems.isEmpty()) errorText = "暂无消息"
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f).fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .liquidGlass(backdrop, RoundedCornerShape(22.dp), surfaceAlpha = 0.45f)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("notification" to "通知", "chat" to "消息").forEach { (key, label) ->
                    val selected = key == kind
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (selected) Modifier.liquidGlass(
                                    backdrop, RoundedCornerShape(18.dp),
                                    surfaceAlpha = 0.22f, blurDp = 5f, lensDp = 10f
                                ) else Modifier.clip(RoundedCornerShape(18.dp))
                            )
                            .clickable {
                                Haptics.play(activity, Haptics.TAP)
                                kind = key
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) colors.primaryText else colors.secondaryText,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
            if (state.diagEnabled && diag.isNotBlank()) {
                Text(
                    text = diag,
                    color = colors.secondaryText,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(colors.page)
        ) {
            if (msgItems.isEmpty()) {
                EmptyRetry(state, errorText, loading, diag) { load(kind) }
            } else {
                LazyColumn(
                    state = msgListState,
                    contentPadding = PaddingValues(
                        start = 14.dp, end = 14.dp, top = 64.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize().then(msgPullModifier)
                ) {
                    items(msgItems, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.card)
                                .border(
                                    1.dp, colors.divider,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    Haptics.play(activity, Haptics.TAP)
                                    if (item.noteId.isNotBlank()) {
                                        onOpenNote(
                                            RudaNote(
                                                id = item.noteId,
                                                xsecToken = item.xsecToken,
                                                xsecSource = item.xsecSource
                                                    .ifBlank { "pc_feed" },
                                                title = item.summary
                                            )
                                        )
                                    } else {
                                        Toast.makeText(
                                            activity,
                                            if (kind == "chat") "消息对话暂未原生化"
                                            else "这条通知没有关联笔记",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                AvatarAsyncImage(
                                    url = item.avatar,
                                    modifier = Modifier.size(42.dp).clip(CircleShape)
                                        .background(Color(38, 38, 40))
                                )
                                if (item.unread) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(colors.brand)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (item.isGroup) {
                                        Text(
                                            text = "群",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.brand)
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = item.title,
                                        color = colors.primaryText,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = item.summary,
                                    color = colors.secondaryText,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (item.timeText.isNotBlank()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = item.timeText,
                                    color = colors.secondaryText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
        msgPullHint()
    }
}

// ---------- 主页 ----------

@Composable
internal fun ProfileScreen(
    activity: MainActivity,
    state: NativeShellState,
    api: RudaNativeApi,
    bridge: SignBridge,
    backdrop: LayerBackdrop,
    userId: String,
    onOpenNote: (RudaNote) -> Unit,
    onBack: () -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    val diag by rememberDiag(activity, bridge)
    // 缓存先渲染：资料与各 tab 笔记落盘，进页/切 tab 秒出上次内容，
    // 后台刷新替换。自己主页只用 user/me 校验过的缓存身份查缓存，
    // 且缓存资料 red_id 必须与本人 red_id 一致才先渲染，防旧错误
    // 缓存把别人账号当「我的主页」显示。
    val cacheUid = userId.ifBlank { bridge.cachedUserId }
    val selfRedId = if (userId.isBlank()) bridge.cachedSelfRedId else ""
    var tab by remember(userId) { mutableStateOf("notes") }
    var profile by remember(userId) {
        mutableStateOf(
            PageCache.loadProfile(activity, cacheUid)?.takeIf {
                selfRedId.isBlank() || it.redId == selfRedId
            }
        )
    }
    val notes = remember(userId) {
        mutableStateListOf<RudaNote>().apply {
            if (cacheUid.isNotBlank()) {
                FeedCache.load(
                    activity, PageCache.profileNotesKey(cacheUid, "notes")
                )?.let { addAll(it.notes) }
            }
        }
    }
    var loading by remember(userId) { mutableStateOf(false) }
    var errorText by remember(userId) { mutableStateOf("") }
    var loadToken by remember(userId) { mutableStateOf(0) }
    var loadingTab by remember(userId) { mutableStateOf("") }
    var appliedTab by remember(userId) { mutableStateOf("notes") }
    var following by remember(userId) { mutableStateOf<Boolean?>(null) }
    var followBusy by remember(userId) { mutableStateOf(false) }

    // 资料/笔记合并补齐：不完整的一路（只有昵称、无封面无 token）
    // 不能覆盖已有的头像/计数/封面，否则主页头像计数变空、封面全黑。
    fun mergeProfile(old: RudaProfile?, new: RudaProfile): RudaProfile {
        if (old == null) return new
        // red_id 不一致说明旧缓存是别人账号，整份丢弃不合并字段。
        if (old.redId.isNotBlank() && new.redId.isNotBlank() &&
            old.redId != new.redId
        ) return new
        return new.copy(
            user = new.user.copy(
                id = new.user.id.ifBlank { old.user.id },
                name = new.user.name.ifBlank { old.user.name },
                avatar = new.user.avatar.ifBlank { old.user.avatar }
            ),
            redId = new.redId.ifBlank { old.redId },
            desc = new.desc.ifBlank { old.desc },
            followingCount = new.followingCount.ifBlank { old.followingCount },
            followerCount = new.followerCount.ifBlank { old.followerCount },
            likedCount = new.likedCount.ifBlank { old.likedCount }
        )
    }
    fun mergeNote(old: RudaNote, new: RudaNote): RudaNote = new.copy(
        xsecToken = new.xsecToken.ifBlank { old.xsecToken },
        title = new.title.ifBlank { old.title },
        desc = new.desc.ifBlank { old.desc },
        coverUrl = new.coverUrl.ifBlank { old.coverUrl },
        coverWidth = if (new.coverWidth > 0) new.coverWidth else old.coverWidth,
        coverHeight = if (new.coverHeight > 0) new.coverHeight else old.coverHeight,
        imageUrls = new.imageUrls.ifEmpty { old.imageUrls },
        author = new.author.copy(
            id = new.author.id.ifBlank { old.author.id },
            name = new.author.name.ifBlank { old.author.name },
            avatar = new.author.avatar.ifBlank { old.author.avatar }
        ),
        likedCount = new.likedCount.ifBlank { old.likedCount },
        isPrivate = new.isPrivate || old.isPrivate
    )

    fun applyTabCache(targetTab: String) {
        notes.clear()
        errorText = ""
        if (cacheUid.isNotBlank()) {
            FeedCache.load(
                activity, PageCache.profileNotesKey(cacheUid, targetTab)
            )?.let { notes.addAll(it.notes) }
        }
        appliedTab = targetTab
    }

    // refresh=true 手动刷新整页重载；replace=true 首屏替换（后台刷新），
    // 加载更多 replace=false 追加去重。
    fun load(targetTab: String, refresh: Boolean, replace: Boolean = refresh) {
        if (loading && loadingTab == targetTab) return
        loadingTab = targetTab
        val token = ++loadToken
        loading = true
        errorText = ""
        api.loadProfile(
            userId, targetTab, refresh,
            onPartial = { info, page ->
                if (token != loadToken || targetTab != tab) return@loadProfile
                if (info != null) {
                    profile = mergeProfile(profile, info)
                    profile?.let { PageCache.saveProfile(activity, it) }
                }
                if (page != null && page.notes.isNotEmpty() && notes.isEmpty()) {
                    notes.addAll(page.notes)
                }
            }
        ) { result ->
            if (token != loadToken) return@loadProfile
            loading = false
            if (targetTab != tab) return@loadProfile
            result.onSuccess { (info, page) ->
                profile = mergeProfile(profile, info)
                profile?.let { PageCache.saveProfile(activity, it) }
                val existingById = notes.associateBy { it.id }
                if (replace) notes.clear()
                val seen = notes.map { it.id }.toHashSet()
                notes.addAll(page.notes
                    .filter { it.id !in seen }
                    .map { note ->
                        existingById[note.id]?.let { mergeNote(it, note) } ?: note
                    })
                val uid = info.user.id.ifBlank { cacheUid }
                if (uid.isNotBlank() && notes.isNotEmpty()) {
                    FeedCache.save(
                        activity, PageCache.profileNotesKey(uid, targetTab),
                        notes.toList(), page.cursorScore
                    )
                }
                if (notes.isEmpty()) {
                    errorText = when (targetTab) {
                        "collect" -> "收藏没截获到或暂无收藏"
                        "liked" -> "赞过没截获到或暂无赞过"
                        else -> "笔记没截获到或暂无笔记"
                    }
                }
            }.onFailure { error ->
                if (notes.isEmpty() && profile == null) {
                    errorText = error.message ?: "主页没截获到"
                } else if (notes.isEmpty()) {
                    errorText = error.message ?: "主页没截获到"
                } else {
                    Toast.makeText(activity, "刷新失败，显示缓存", Toast.LENGTH_SHORT)
                        .show()
                }
            }
        }
    }

    LaunchedEffect(userId, tab) {
        if (appliedTab != tab) applyTabCache(tab)
        // 无缓存必刷；有缓存但过期/资料缺失才后台刷（不整页重载，
        // 数据层已在主页时只点官方 tab 逼发请求）。
        val notesStale = cacheUid.isBlank() || FeedCache.isStale(
            activity, PageCache.profileNotesKey(cacheUid, tab)
        )
        val profileStale = cacheUid.isBlank() ||
            PageCache.isProfileStale(activity, cacheUid) ||
            profile?.user?.avatar.isNullOrBlank() ||
            profile?.followingCount.isNullOrBlank() ||
            profile?.followerCount.isNullOrBlank()
        if (notes.isEmpty() && profile == null) {
            load(tab, refresh = true)
        } else if (notesStale || profileStale) {
            load(tab, refresh = false, replace = true)
        }
    }

    LaunchedEffect(profile?.isFollowing) {
        if (following == null) following = profile?.isFollowing
    }

    // 下拉 / 重按底栏「我」刷新当前主页 tab。
    val profileListState = rememberLazyListState()
    val (profilePullModifier, profilePullHint) = rememberPullRefresh(
        activity, state, profileListState, loading
    ) { load(tab, refresh = true) }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f).fillMaxWidth()
        ) {
            // 本人「我」页不挂标题胶囊条（用户定去掉）；他人主页保留返回条。
            if (userId.isNotBlank()) {
                ScreenHeader(
                    state, backdrop,
                    title = "主页",
                    onBack = onBack,
                    onRefresh = { load(tab, refresh = true) },
                    trailing = {
                        // 他人主页右上关注/取关：官方页点按钮确认后翻态。
                        val isFollowing = following == true
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isFollowing) colors.selectedChip
                                    else colors.brand
                                )
                                .clickable(enabled = !followBusy) {
                                    Haptics.play(activity, Haptics.TAP)
                                    followBusy = true
                                    api.setFollowing(userId, !isFollowing) { result ->
                                        followBusy = false
                                        result.onSuccess { following = it }
                                            .onFailure { error ->
                                                Toast.makeText(
                                                    activity,
                                                    error.message ?: "关注失败",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    followBusy -> "处理中"
                                    isFollowing -> "已关注"
                                    else -> "关注"
                                },
                                color = if (isFollowing) {
                                    colors.primaryText
                                } else Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                )
            }
        }
        // 「我」页右上角发布入口：底栏红色+已移走，发布改这里，
        // 点开跳官方网页创作中心（主 WebView），不走原生发布页。
        if (userId.isBlank()) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(1f)
                    .statusBarsPadding()
                    .padding(end = 14.dp, top = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.brand)
                    .clickable {
                        Haptics.play(activity, Haptics.TAP)
                        com.ruda.app.AppLog.i(
                            "NativeFeed",
                            "发布入口 我页右上角 跳网页创作中心"
                        )
                        activity.handleTabClickByKey("PUBLISH")
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlusGlyph(15)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "发布",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(colors.page)
        ) {
            if (profile == null && notes.isEmpty()) {
                EmptyRetry(state, errorText, loading, diag) { load(tab, refresh = true) }
            } else {
                LazyColumn(
                    state = profileListState,
                    contentPadding = PaddingValues(
                        start = 14.dp, end = 14.dp,
                        top = (if (userId.isBlank()) 60.dp else 76.dp) +
                            WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                        bottom = 96.dp
                    ),
                    modifier = Modifier.fillMaxSize().then(profilePullModifier)
                ) {
                    item {
                        val info = profile
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AvatarAsyncImage(
                                // 本人主页资料头像缺失时用 user/me 身份
                                // 缓存头像兜底，进页即有图。
                                url = info?.user?.avatar.orEmpty().ifBlank {
                                    if (userId.isBlank()) bridge.cachedSelfAvatar
                                    else ""
                                },
                                modifier = Modifier.size(64.dp).clip(CircleShape)
                                    .background(Color(38, 38, 40))
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = info?.user?.name?.ifBlank { "小红书用户" }
                                        ?: "小红书用户",
                                    color = colors.primaryText,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!info?.redId.isNullOrBlank()) {
                                    Text(
                                        text = "小红书号：" + info!!.redId,
                                        color = colors.secondaryText, fontSize = 12.sp
                                    )
                                }
                                if (!info?.desc.isNullOrBlank()) {
                                    Text(
                                        text = info!!.desc,
                                        color = colors.secondaryText,
                                        fontSize = 13.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row {
                            ProfileStat(info?.followingCount.orEmpty(), "关注", state)
                            ProfileStat(info?.followerCount.orEmpty(), "粉丝", state)
                            ProfileStat(info?.likedCount.orEmpty(), "获赞与收藏", state)
                        }
                        // uid 来源诊断行默认不显示，诊断开关开才出。
                        if (state.diagEnabled && userId.isBlank() &&
                            bridge.cachedUserIdSource.isNotBlank()
                        ) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "uid来源 " + bridge.cachedUserIdSource +
                                    " · red_id " + bridge.cachedSelfRedId,
                                color = colors.secondaryText, fontSize = 11.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.card)
                                .padding(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                "notes" to "笔记", "collect" to "收藏", "liked" to "赞过"
                            ).forEach { (key, label) ->
                                val selected = key == tab
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            // 白色轨道上选中胶囊须浅灰，
                                            // 白胶囊+白字会整字消失。
                                            if (selected) colors.selectedChip
                                            else Color.Transparent
                                        )
                                        .clickable {
                                            Haptics.play(activity, Haptics.TAP)
                                            tab = key
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) colors.primaryText
                                        else colors.secondaryText,
                                        fontSize = 15.sp,
                                        fontWeight = if (selected) FontWeight.Bold
                                        else FontWeight.Normal
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        if (notes.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (loading) "获取中…" else cleanErrorText(errorText, state.diagEnabled),
                                    color = colors.secondaryText, fontSize = 13.sp
                                )
                                if (!loading && state.diagEnabled && diag.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(text = diag, color = colors.secondaryText, fontSize = 11.sp)
                                }
                                if (!loading) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    ActionPill("重试", colors.brand) {
                                        load(tab, refresh = true)
                                    }
                                }
                            }
                        }
                    }
                    items(notes.chunked(2)) { rowNotes ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            rowNotes.forEach { note ->
                                Box(modifier = Modifier.weight(1f)) {
                                    NoteCard(
                                        note, state,
                                        onAuthorClick = {
                                            openProfile(state, note.author.id)
                                        }
                                    ) {
                                        Haptics.play(activity, Haptics.TAP)
                                        onOpenNote(note)
                                    }
                                }
                            }
                            if (rowNotes.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    if (notes.isNotEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (loading) {
                                    Text(
                                        text = "加载中…",
                                        color = colors.secondaryText, fontSize = 13.sp
                                    )
                                } else {
                                    ActionPill("加载更多", colors.brand) {
                                        load(tab, refresh = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        profilePullHint()
    }
}

@Composable
private fun ProfileStat(count: String, label: String, state: NativeShellState) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    Column(modifier = Modifier.padding(end = 28.dp)) {
        Text(
            text = count.ifBlank { "-" },
            color = colors.primaryText,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Text(text = label, color = colors.secondaryText, fontSize = 12.sp)
    }
}

// ---------- 扫码占位 ----------

@Composable
internal fun ScanScreen(
    activity: MainActivity,
    state: NativeShellState,
    backdrop: LayerBackdrop,
    onBack: () -> Unit
) {
    val colors = rudaPageColors(state.dark, state.brandColor)
    Box(modifier = Modifier.fillMaxSize().background(colors.page)) {
        Box(
            modifier = Modifier.align(Alignment.TopCenter).zIndex(1f).fillMaxWidth()
        ) {
            ScreenHeader(state, backdrop, "扫一扫", onBack = onBack)
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(text = "⛶", color = colors.secondaryText, fontSize = 44.sp)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "扫码暂未原生化，不跳网页版",
                color = colors.primaryText, fontSize = 15.sp, fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "可以先用搜索找笔记、用户和好物",
                color = colors.secondaryText, fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            ActionPill("去搜索", colors.brand) { state.route = "SEARCH" }
        }
    }
}
