package com.ruda.app.nativefeed

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.webkit.ValueCallback
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.ruda.app.AppLog
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

// 一期全原生数据层：隐藏 WebView 签名桥 + edith 网页接口 + 容错解析。
// xsec_token 是全链路门票，与 note 绑定存放在模型里，详情/评论/写操作全程透传。

data class RudaUser(
    val id: String = "",
    val name: String = "",
    val avatar: String = ""
)

data class RudaNote(
    val id: String,
    val xsecToken: String,
    val xsecSource: String = "pc_feed",
    val title: String = "",
    val desc: String = "",
    val type: String = "normal",
    val coverUrl: String = "",
    val coverWidth: Int = 0,
    val coverHeight: Int = 0,
    val imageUrls: List<String> = emptyList(),
    val videoUrl: String = "",
    val originVideoUrl: String = "",
    val author: RudaUser = RudaUser(),
    val likedCount: String = "",
    val collectedCount: String = "",
    val commentCount: String = "",
    val liked: Boolean = false,
    val collected: Boolean = false,
    val tags: List<String> = emptyList(),
    val timeText: String = "",
    // 仅自己可见（私密）笔记：本人主页笔记 tab 应包含并带标识，
    // 官方网页版 SSR 首屏常只直出公开子集，接口全量才有私密。
    val isPrivate: Boolean = false
) {
    val isVideo: Boolean get() = type == "video" || videoUrl.isNotBlank()
    val aspectRatio: Float
        get() = if (coverWidth > 0 && coverHeight > 0) {
            (coverWidth.toFloat() / coverHeight.toFloat()).coerceIn(0.55f, 1.35f)
        } else 0.75f
}

data class RudaComment(
    val id: String,
    val content: String,
    val author: RudaUser,
    val likeCount: String = "",
    val timeText: String = "",
    val subCount: Int = 0,
    val subComments: List<RudaComment> = emptyList(),
    val subCursor: String = ""
)

// 图片 URL 规范化：主页/收藏接口常给协议相对（//sns-…）、http 明文
// 或无协议域名，Coil 直接加载会失败（封面全黑、头像空白）；
// 统一补 https，明文小红书域名升 https 防 cleartext 被系统拦截。
internal fun normalizeRudaImageUrl(raw: String): String {
    var url = raw.trim().replace("\\/", "/")
    if (url.isBlank() || url == "null") return ""
    if (url.startsWith("//")) return "https:" + url
    if (url.startsWith("/")) return "https://www.xiaohongshu.com" + url
    val lower = url.lowercase()
    if (lower.startsWith("http://")) {
        val host = lower.removePrefix("http://").substringBefore('/').substringBefore('?')
        if (host.endsWith("xhscdn.com") || host.endsWith("xiaohongshu.com")) {
            return "https://" + url.substring(7)
        }
        return url
    }
    if (!lower.startsWith("https://") && !lower.startsWith("data:")) {
        val host = lower.substringBefore('/').substringBefore('?')
        if (host.endsWith("xhscdn.com") || host.endsWith("xiaohongshu.com")) {
            return "https://" + url
        }
    }
    return url
}

// 无水印原图 URL：url_default 本身仍带处理后缀，须再剥一层才是原图。
// 规则：sns-webpic 路径尾段是文件 id，拼 ci.xiaohongshu.com 原图地址
// （只带 format 转码、不带水印段）；路径的感叹号处理后缀
// （nd_dft_wgth、nd_prv_wlteh 等）整段剥离；query 里的
// imageView2、imageMogr2、watermark 等处理参数剥离，ci 域名被剥后
// 补 format/jpg 拿全尺寸无水印图。非小红书域名原样返回。
// maxWidth 大于 0 时给 ci 原图加宽度上限（封面用，省流量仍无水印），
// 详情、大图、下载传 0 拿全尺寸。变换后加载失败由调用方回退原 URL。
internal fun rudaNoWatermarkUrl(raw: String, maxWidth: Int = 0): String {
    var url = normalizeRudaImageUrl(raw)
    if (url.isBlank()) return raw
    url = url.substringBefore('#')
    val schemeEnd = url.indexOf("://")
    if (schemeEnd < 0) return url
    val rest = url.substring(schemeEnd + 3)
    val host = rest.substringBefore('/').substringBefore('?').lowercase()
    if (!host.endsWith("xhscdn.com") && !host.endsWith("xiaohongshu.com")) return url
    val pathAndQuery = rest.substring(host.length)
    var path = pathAndQuery.substringBefore('?')
    val query = pathAndQuery.substringAfter('?', "")
    // 感叹号后缀是 CDN 处理指令（含水印与预览缩放），剥掉取原图。
    path = path.substringBefore('!')
    if (path.isBlank()) path = "/"
    val formatSuffix = if (maxWidth > 0) {
        "?imageView2/2/w/$maxWidth/format/jpg"
    } else {
        // 全尺寸须带 w/0，缺宽度段 ci 个别形态直接 404。
        "?imageView2/2/w/0/format/jpg"
    }
    if (host.startsWith("sns-webpic")) {
        val fileId = rudaWebpicFileId(path)
        if (fileId.isNotBlank()) return "https://ci.xiaohongshu.com/$fileId$formatSuffix"
    }
    // query 若以处理指令开头则整段都是指令；否则逐参剥水印与处理参数，
    // 未知参数保留（可能是签名），避免误伤可达性。
    val lowerQuery = query.lowercase()
    val keptQuery = if (
        lowerQuery.startsWith("imageview2") || lowerQuery.startsWith("imagemogr2") ||
        lowerQuery.startsWith("watermark")
    ) {
        ""
    } else {
        query.split('&').filter { param ->
            val key = param.substringBefore('=').lowercase()
            key.isNotBlank() && !key.contains("imageview2") &&
                !key.contains("imagemogr2") && !key.contains("watermark") &&
                !key.contains("x-oss-process")
        }.joinToString("&")
    }
    if (host == "ci.xiaohongshu.com" && keptQuery.isBlank() && query.isNotBlank()) {
        // 原 query 是带缩放或水印的处理指令，换成纯 format 拿全尺寸原图。
        return "https://$host$path$formatSuffix"
    }
    val suffix = if (keptQuery.isBlank()) "" else "?$keptQuery"
    return "https://$host$path$suffix"
}

// sns-webpic 路径形态 /日期/签名hash/fileId!处理后缀，fileId 本身可能带
// notes_pre_post/、spectrum/ 等前缀目录，斜杠是 id 的一部分，
// 只取尾段拼 ci 会 404（下载全候选同源全灭、显示靠回退原 URL 掩盖）。
// 只剥日期与签名两段，其余整段保留；形态不符时退回尾段。
internal fun rudaWebpicFileId(path: String): String {
    val segments = path.trim('/').split('/').filter { it.isNotBlank() }
    if (segments.isEmpty()) return ""
    val dated = segments.size >= 3 &&
        segments[0].all { it.isDigit() } &&
        segments[1].length >= 16 && segments[1].all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
    return if (dated) segments.drop(2).joinToString("/") else segments.joinToString("/")
}

data class FeedPage(val notes: List<RudaNote>, val cursorScore: String, val hasMore: Boolean)
data class CommentPage(val comments: List<RudaComment>, val cursor: String, val hasMore: Boolean)

// 市集商品（官方 mall/goods 响应字段不一，容错解析 title/cover/price）。
data class RudaProduct(
    val id: String,
    val title: String,
    val coverUrl: String = "",
    val priceText: String = "",
    val shopName: String = ""
)

// 消息列表项（通知/消息统一模型：头像+标题+摘要+时间+未读）。
// 「消息」tab 合并私信（im/web/v3/chats）与群消息
// （im/web/chats/group）一个列表：isGroup 标群聊（UI 挂「群」
// 标识），sortTime 为归一化毫秒时间戳供合并后按时间排序
// （timeText 只是展示文案，不能排序）。
data class RudaMessageItem(
    val id: String,
    val title: String,
    val summary: String = "",
    val avatar: String = "",
    val timeText: String = "",
    val unread: Boolean = false,
    val noteId: String = "",
    val xsecToken: String = "",
    val xsecSource: String = "",
    val isGroup: Boolean = false,
    val sortTime: Long = 0L
)

// 当前账号身份：只接受 user/me 响应根部（root 或 root.data）本人字段，
// uid 与 red_id 必须同对象出现；source 记录字段路径供诊断，
// 深搜到的关注/聊天/推荐用户 id 一律不算本人。
data class RudaSelfIdentity(
    val uid: String,
    val redId: String,
    val name: String = "",
    val source: String,
    // user/me 根部本人头像：主页资料解析常丢头像（候选合并/字段形态），
    // 身份里带一份作主页头部兜底，进页即有图不等资料劫持。
    val avatar: String = ""
)

// 个人主页资料（自己或他人，tab 笔记/收藏/赞过共用）。
data class RudaProfile(
    val user: RudaUser = RudaUser(),
    val redId: String = "",
    val desc: String = "",
    val followingCount: String = "",
    val followerCount: String = "",
    val likedCount: String = "",
    val isSelf: Boolean = false,
    // 是否已关注（他人主页）：null=未知，按钮先按关注显示、点后以官方页为准。
    val isFollowing: Boolean? = null
)


// 发现流持久缓存：最近一屏按频道落盘，进入先渲染缓存、后台刷新替换，
// 不再每次白屏等劫持。只存渲染所需字段，xsec_token 一并保存保证详情可达。
object FeedCache {
    private const val PREFS = "native_feed_cache"
    private const val MAX_NOTES = 60
    const val FRESH_MS = 2 * 60 * 1000L
    private val memory = HashMap<String, FeedPage>()
    private val savedAt = HashMap<String, Long>()

    fun load(context: Context, category: String): FeedPage? {
        memory[category]?.let { return it }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(category, null) ?: return null
        val page = runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("notes") ?: JSONArray()
            val notes = ArrayList<RudaNote>()
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { noteFromJson(it)?.let { n -> notes.add(n) } }
            }
            if (notes.isEmpty()) null
            else FeedPage(notes, root.optString("cursor"), true)
        }.getOrNull() ?: return null
        memory[category] = page
        savedAt[category] = prefs.getLong(category + "_at", 0L)
        return page
    }

    fun save(context: Context, category: String, notes: List<RudaNote>, cursor: String) {
        if (notes.isEmpty()) return
        val kept = notes.take(MAX_NOTES)
        val page = FeedPage(kept, cursor, true)
        memory[category] = page
        val now = System.currentTimeMillis()
        savedAt[category] = now
        val arr = JSONArray()
        kept.forEach { arr.put(noteToJson(it)) }
        val root = JSONObject().put("notes", arr).put("cursor", cursor)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(category, root.toString())
            .putLong(category + "_at", now)
            .apply()
    }

    fun isStale(context: Context, category: String): Boolean {
        load(context, category) ?: return true
        val at = savedAt[category] ?: 0L
        return System.currentTimeMillis() - at > FRESH_MS
    }

    fun clear(context: Context, category: String) {
        memory.remove(category)
        savedAt.remove(category)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(category).remove(category + "_at").apply()
    }

    fun noteToJson(note: RudaNote): JSONObject = JSONObject()
        .put("id", note.id).put("xsecToken", note.xsecToken)
        .put("xsecSource", note.xsecSource).put("title", note.title)
        .put("desc", note.desc).put("type", note.type)
        .put("coverUrl", note.coverUrl).put("coverWidth", note.coverWidth)
        .put("coverHeight", note.coverHeight)
        .put("imageUrls", JSONArray(note.imageUrls))
        .put("videoUrl", note.videoUrl).put("originVideoUrl", note.originVideoUrl)
        .put("authorId", note.author.id).put("authorName", note.author.name)
        .put("authorAvatar", note.author.avatar)
        .put("likedCount", note.likedCount).put("collectedCount", note.collectedCount)
        .put("commentCount", note.commentCount).put("liked", note.liked)
        .put("collected", note.collected).put("tags", JSONArray(note.tags))
        .put("timeText", note.timeText).put("isPrivate", note.isPrivate)

    fun noteFromJson(obj: JSONObject): RudaNote? {
        val id = obj.optString("id")
        if (id.isBlank()) return null
        fun strings(key: String): List<String> {
            val arr = obj.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }
        return RudaNote(
            id = id,
            xsecToken = obj.optString("xsecToken"),
            xsecSource = obj.optString("xsecSource", "pc_feed"),
            title = obj.optString("title"),
            desc = obj.optString("desc"),
            type = obj.optString("type", "normal"),
            coverUrl = obj.optString("coverUrl"),
            coverWidth = obj.optInt("coverWidth"),
            coverHeight = obj.optInt("coverHeight"),
            imageUrls = strings("imageUrls"),
            videoUrl = obj.optString("videoUrl"),
            originVideoUrl = obj.optString("originVideoUrl"),
            author = RudaUser(
                obj.optString("authorId"), obj.optString("authorName"),
                obj.optString("authorAvatar")
            ),
            likedCount = obj.optString("likedCount"),
            collectedCount = obj.optString("collectedCount"),
            commentCount = obj.optString("commentCount"),
            liked = obj.optBoolean("liked"),
            collected = obj.optBoolean("collected"),
            tags = strings("tags"),
            timeText = obj.optString("timeText"),
            isPrivate = obj.optBoolean("isPrivate")
        )
    }
}

// 市集/主页持久缓存：与发现流同理，进页先渲染缓存、后台刷新替换，
// 不再每次白屏等整页劫持。主页笔记复用 FeedCache（key 带 uid+tab），
// 这里只存商品与主页资料。5 分钟内视为新鲜，进页不重复劫持。
object PageCache {
    private const val PREFS = "native_page_cache"
    private const val MAX_PRODUCTS = 60
    const val FRESH_MS = 5 * 60 * 1000L
    private var memoryProducts: List<RudaProduct>? = null
    private var productsAt = 0L
    private val memoryProfiles = HashMap<String, RudaProfile>()
    private val profileAt = HashMap<String, Long>()

    fun profileNotesKey(userId: String, tab: String): String =
        "profile_" + userId + "_" + tab

    fun loadProducts(context: Context): List<RudaProduct> {
        memoryProducts?.let { return it }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString("products", null) ?: return emptyList()
        val list = runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<RudaProduct>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val title = obj.optString("title")
                if (id.isBlank() || title.isBlank()) continue
                out.add(RudaProduct(
                    id = id, title = title,
                    coverUrl = obj.optString("coverUrl"),
                    priceText = obj.optString("priceText"),
                    shopName = obj.optString("shopName")
                ))
            }
            out
        }.getOrDefault(emptyList())
        if (list.isNotEmpty()) {
            memoryProducts = list
            productsAt = prefs.getLong("products_at", 0L)
        }
        return list
    }

    fun saveProducts(context: Context, goods: List<RudaProduct>) {
        if (goods.isEmpty()) return
        val kept = goods.take(MAX_PRODUCTS)
        memoryProducts = kept
        productsAt = System.currentTimeMillis()
        val arr = JSONArray()
        kept.forEach { p ->
            arr.put(JSONObject()
                .put("id", p.id).put("title", p.title)
                .put("coverUrl", p.coverUrl).put("priceText", p.priceText)
                .put("shopName", p.shopName))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("products", arr.toString())
            .putLong("products_at", productsAt)
            .apply()
    }

    fun isProductsStale(context: Context): Boolean {
        if (loadProducts(context).isEmpty()) return true
        return System.currentTimeMillis() - productsAt > FRESH_MS
    }

    fun loadProfile(context: Context, userId: String): RudaProfile? {
        if (userId.isBlank()) return null
        memoryProfiles[userId]?.let { return it }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString("profile_" + userId, null) ?: return null
        val profile = runCatching {
            val obj = JSONObject(raw)
            RudaProfile(
                user = RudaUser(
                    obj.optString("uid", userId),
                    obj.optString("name"),
                    obj.optString("avatar")
                ),
                redId = obj.optString("redId"),
                desc = obj.optString("desc"),
                followingCount = obj.optString("following"),
                followerCount = obj.optString("follower"),
                likedCount = obj.optString("liked"),
                isSelf = obj.optBoolean("isSelf"),
                isFollowing = if (obj.has("isFollowing")) obj.optBoolean("isFollowing") else null
            )
        }.getOrNull() ?: return null
        if (profile.user.name.isBlank() && profile.user.avatar.isBlank()) return null
        memoryProfiles[userId] = profile
        profileAt[userId] = prefs.getLong("profile_" + userId + "_at", 0L)
        return profile
    }

    fun saveProfile(context: Context, profile: RudaProfile) {
        val userId = profile.user.id
        if (userId.isBlank()) return
        if (profile.user.name.isBlank() && profile.user.avatar.isBlank()) return
        // 不完整资料（只有昵称的作者兜底）不能覆盖已缓存的头像/计数。
        val old = loadProfile(context, userId)
        val merged = if (old == null) profile else profile.copy(
            user = profile.user.copy(
                name = profile.user.name.ifBlank { old.user.name },
                avatar = profile.user.avatar.ifBlank { old.user.avatar }
            ),
            redId = profile.redId.ifBlank { old.redId },
            desc = profile.desc.ifBlank { old.desc },
            followingCount = profile.followingCount.ifBlank { old.followingCount },
            followerCount = profile.followerCount.ifBlank { old.followerCount },
            likedCount = profile.likedCount.ifBlank { old.likedCount }
        )
        memoryProfiles[userId] = merged
        val now = System.currentTimeMillis()
        profileAt[userId] = now
        val obj = JSONObject()
            .put("uid", userId).put("name", merged.user.name)
            .put("avatar", merged.user.avatar).put("redId", merged.redId)
            .put("desc", merged.desc).put("following", merged.followingCount)
            .put("follower", merged.followerCount).put("liked", merged.likedCount)
                .put("isFollowing", merged.isFollowing)
            .put("isSelf", merged.isSelf)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("profile_" + userId, obj.toString())
            .putLong("profile_" + userId + "_at", now)
            .apply()
    }

    fun isProfileStale(context: Context, userId: String): Boolean {
        loadProfile(context, userId) ?: return true
        val at = profileAt[userId] ?: 0L
        return System.currentTimeMillis() - at > FRESH_MS
    }

    // 消息缓存：通知/私信各一份，预加载与进页后台刷新都落这里，
    // 进消息页先渲染缓存不再白屏等劫持。2 分钟内新鲜不重复劫持。
    private val memoryMessages = HashMap<String, List<RudaMessageItem>>()
    private val messagesAt = HashMap<String, Long>()

    fun loadMessages(context: Context, kind: String): List<RudaMessageItem> {
        memoryMessages[kind]?.let { return it }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString("messages_" + kind, null) ?: return emptyList()
        val list = runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<RudaMessageItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isBlank()) continue
                out.add(RudaMessageItem(
                    id = id,
                    title = obj.optString("title"),
                    summary = obj.optString("summary"),
                    avatar = obj.optString("avatar"),
                    timeText = obj.optString("timeText"),
                    unread = obj.optBoolean("unread"),
                    noteId = obj.optString("noteId"),
                    xsecToken = obj.optString("xsecToken"),
                    xsecSource = obj.optString("xsecSource"),
                    isGroup = obj.optBoolean("isGroup"),
                    sortTime = obj.optLong("sortTime")
                ))
            }
            out
        }.getOrDefault(emptyList())
        if (list.isNotEmpty()) {
            memoryMessages[kind] = list
            messagesAt[kind] = prefs.getLong("messages_" + kind + "_at", 0L)
        }
        return list
    }

    fun saveMessages(context: Context, kind: String, items: List<RudaMessageItem>) {
        if (items.isEmpty()) return
        val kept = items.take(80)
        memoryMessages[kind] = kept
        val now = System.currentTimeMillis()
        messagesAt[kind] = now
        val arr = JSONArray()
        kept.forEach { item ->
            arr.put(JSONObject()
                .put("id", item.id).put("title", item.title)
                .put("summary", item.summary).put("avatar", item.avatar)
                .put("timeText", item.timeText).put("unread", item.unread)
                .put("noteId", item.noteId).put("xsecToken", item.xsecToken)
                .put("xsecSource", item.xsecSource)
                .put("isGroup", item.isGroup).put("sortTime", item.sortTime))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("messages_" + kind, arr.toString())
            .putLong("messages_" + kind + "_at", now)
            .apply()
    }

    fun isMessagesStale(context: Context, kind: String): Boolean {
        if (loadMessages(context, kind).isEmpty()) return true
        val at = messagesAt[kind] ?: 0L
        return System.currentTimeMillis() - at > 2 * 60 * 1000L
    }

    // 热搜词缓存：预加载落盘，搜索页先出词再后台更新。
    private var memoryHotWords: List<String>? = null
    private var hotWordsAt = 0L

    fun loadHotWords(context: Context): List<String> {
        memoryHotWords?.let { return it }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString("hot_words", null) ?: return emptyList()
        val list = raw.split("\n").filter { it.isNotBlank() }
        if (list.isNotEmpty()) {
            memoryHotWords = list
            hotWordsAt = prefs.getLong("hot_words_at", 0L)
        }
        return list
    }

    fun saveHotWords(context: Context, words: List<String>) {
        if (words.isEmpty()) return
        memoryHotWords = words
        hotWordsAt = System.currentTimeMillis()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("hot_words", words.joinToString("\n"))
            .putLong("hot_words_at", hotWordsAt)
            .apply()
    }

    fun isHotWordsStale(context: Context): Boolean {
        if (loadHotWords(context).isEmpty()) return true
        return System.currentTimeMillis() - hotWordsAt > 10 * 60 * 1000L
    }

    // 本人 red_id 校验不一致时清掉该 uid 的资料与三 tab 笔记缓存，
    // 防错误账号内容继续被当「我的主页」先渲染。
    fun clearProfile(context: Context, userId: String) {
        if (userId.isBlank()) return
        memoryProfiles.remove(userId)
        profileAt.remove(userId)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("profile_" + userId)
            .remove("profile_" + userId + "_at")
            .apply()
        listOf("notes", "collect", "liked").forEach { tab ->
            FeedCache.clear(context, profileNotesKey(userId, tab))
        }
    }
}

enum class NativeErrorKind { CAPTCHA, SIGN, LOGIN, NETWORK, API, TIMEOUT }

class NativeApiException(
    val kind: NativeErrorKind,
    val code: String,
    message: String
) : Exception(message) {
    // 验证码/签名失效/未登录：原生层应整页回退现有 WebView 模式。
    val shouldFallback: Boolean
        get() = kind == NativeErrorKind.CAPTCHA || kind == NativeErrorKind.SIGN ||
            kind == NativeErrorKind.LOGIN
}

// homefeed 请求体里的 category 真实值（JSON 或表单两种形态都认）。
internal fun extractFeedCategory(reqBody: String): String {
    if (reqBody.isBlank()) return ""
    Regex("\"category\"\\s*:\\s*\"([^\"]+)\"").find(reqBody)
        ?.let { return it.groupValues[1] }
    Regex("(?:^|[?&])category=([^&]+)").find(reqBody)
        ?.let { return runCatching {
            java.net.URLDecoder.decode(it.groupValues[1], "UTF-8")
        }.getOrDefault(it.groupValues[1]) }
    return ""
}

// 数据劫持桥（461 后定版）：不自组装任何请求头。
// x-rap-param 与请求绑定，克隆模板复用无效（真机 route=clone 头齐仍 461）。
// 改为让官方页面自己发请求：文档起始 hook XHR/fetch 响应，
// 原生触发滚动/频道点击/详情导航，截获官方 homefeed/feed/comment JSON 回传渲染。
// 请求完全官方发出，签名与风控指纹天然一致。
internal data class Capture(
    val path: String,
    val url: String,
    val reqBody: String,
    val status: Int,
    val text: String,
    val at: Long,
    var consumed: Boolean = false,
    // 截获到达时桥所在页：导航切换瞬间旧页迟到响应靠它与 expectTag 对照丢弃。
    var pageTag: String = ""
)

private data class Waiter(
    val path: String,
    val pathMatch: (String) -> Boolean,
    val match: (Capture) -> Boolean,
    val trigger: () -> Unit,
    val retrigger: Boolean,
    val timeoutMs: Long,
    val onDone: (Result<JSONObject>) -> Unit,
    val expectTag: String = "",
    val retriggerMs: Long = 3_500L
) {
    var timeoutRunnable: Runnable? = null
    var retriggerRunnable: Runnable? = null
    var retriggerCount: Int = 0
    var finished: Boolean = false
}

class SignBridge(context: Context) {
    private val appContext: Context = context.applicationContext
    val webView: WebView = WebView(context)
    private val main = Handler(Looper.getMainLooper())
    private val captures = ArrayList<Capture>()
    // 并行等待：详情 feed 与评论 comment/page 必须同时等，串行队列会让
    // 先等的那个（常因 SSR 直出不发请求）堵死后面的评论直到超时。
    private val actives = ArrayList<Waiter>()
    private var destroyed = false
    // 桥页是否已启动加载：未登录时原生层 GONE，桥在 onCreate 就以
    // 游客身份加载 explore 会弹登录框发 qrcode/create、永不发
    // homefeed，且登录后页面仍停在游客态。改为原生层真正显示/
    // 登录重置后才加载，加载时 cookie 已是登录态。
    private var started = false
    private var captureSeq = 0
    private var ssrUsed = false
    // 当前隐藏页位置：explore 或 detail:<noteId>，决定触发动作。
    var pageTag: String = "explore"
        private set
    // 当前登录用户身份缓存：只存 user/me 根部校验过的
    // uid+red_id+来源三元组。旧版只存 uid（深搜/SSR 头像链接都可能
    // 误认他人，真机已出现「我的主页」是别人账号），旧键一律作废，
    // 首次进「我」重新走 user/me 拿本人身份。
    private val bridgePrefs =
        appContext.getSharedPreferences("native_bridge", Context.MODE_PRIVATE)
    var cachedUserId: String = bridgePrefs.getString("self_uid_v2", "") ?: ""
        private set
    var cachedSelfRedId: String =
        bridgePrefs.getString("self_red_id_v2", "") ?: ""
        private set
    var cachedUserIdSource: String =
        bridgePrefs.getString("self_uid_source_v2", "") ?: ""
        private set
    // user/me 根部本人头像缓存：主页头部兜底，不等资料解析。
    var cachedSelfAvatar: String =
        bridgePrefs.getString("self_avatar_v2", "") ?: ""
        private set

    // 预加载避让：用户触发的劫持 waiter 在途时预加载不抢桥。
    fun hasActiveWaiters(): Boolean = actives.any { !it.finished }

    fun cachedSelfIdentity(): RudaSelfIdentity? {
        if (cachedUserId.isBlank() || cachedSelfRedId.isBlank() ||
            !cachedUserIdSource.startsWith("user/me")
        ) return null
        return RudaSelfIdentity(
            uid = cachedUserId,
            redId = cachedSelfRedId,
            source = "缓存(" + cachedUserIdSource + ")",
            avatar = cachedSelfAvatar
        )
    }

    fun rememberSelfIdentity(identity: RudaSelfIdentity) {
        if (identity.uid.isBlank() || identity.redId.isBlank() ||
            !identity.source.startsWith("user/me")
        ) return
        cachedUserId = identity.uid
        cachedSelfRedId = identity.redId
        cachedUserIdSource = identity.source
        if (identity.avatar.isNotBlank()) cachedSelfAvatar = identity.avatar
        bridgePrefs.edit()
            .putString("self_uid_v2", identity.uid)
            .putString("self_red_id_v2", identity.redId)
            .putString("self_uid_source_v2", identity.source)
            .putString("self_avatar_v2", cachedSelfAvatar)
            .remove("uid")
            .apply()
    }

    // 身份校验不一致/主页失败时清掉缓存身份与该 uid 的主页缓存，
    // 改走 user/me 截获重新拿当前账号 uid 再导航。
    fun forgetUserId(clearPageCache: Boolean = true) {
        val old = cachedUserId
        cachedUserId = ""
        cachedSelfRedId = ""
        cachedUserIdSource = ""
        cachedSelfAvatar = ""
        bridgePrefs.edit()
            .remove("uid")
            .remove("self_uid_v2")
            .remove("self_red_id_v2")
            .remove("self_uid_source_v2")
            .remove("self_avatar_v2")
            .apply()
        if (clearPageCache && old.isNotBlank()) {
            PageCache.clearProfile(appContext, old)
        }
    }

    // 删自己笔记成功后清本人主页缓存：回「我」页重拉官方列表，
    // 已删笔记不再靠缓存残留在笔记 tab 里。
    fun clearSelfProfileCache() {
        if (cachedUserId.isNotBlank()) {
            PageCache.clearProfile(appContext, cachedUserId)
        }
    }

    // 页内点击官方入口（SPA 客户端路由，不走 loadUrl）前调用：
    // 清旧缓冲并把 pageTag 切到目标页，截获才不会被 expectTag 丢弃。
    fun preparePage(tag: String, clearBuffer: Boolean = true) {
        main.post {
            // 页内点击后调用时不清缓冲：点击与切 tag 之间到达的市集
            // 响应已在缓冲里，清掉就把首屏数据一起丢了。
            if (clearBuffer) captures.forEach { it.consumed = true }
            ssrUsed = false
            pageTag = tag
            stage("页内入口 " + tag + " route=hijack")
        }
    }

    // 非 /api/sns/ 的接口路径只记路径不记正文（市集接口可能在
    // /api/store 等路径下，旧 hook 直接过滤掉，诊断里完全看不见）。
    private val discoveredPaths = LinkedHashSet<String>()

    // 最近一条匹配截获（不论是否已消费）：user/me 每页都发，
    // 拿当前账号 uid 不必等它再发一次。
    fun peekCapture(pathPart: String): JSONObject? {
        val hit = captures.lastOrNull { it.path.contains(pathPart) } ?: return null
        return runCatching { JSONObject(hit.text) }.getOrNull()
    }
    var onStage: ((String) -> Unit)? = null
    var lastDiag: String = "桥未启动"
        private set
    var lastRequestDiag: String = ""
        private set
    private fun stage(text: String) {
        lastDiag = text
        AppLog.i("NativeFeed", "bridge: " + text)
        main.post { onStage?.invoke(text) }
    }
    fun reportStage(text: String) = stage(text)

    init {
        // 旧 uid 无 red_id/来源校验，可能已是误认的他人 id，直接清掉；
        // v2 三元组不完整同样不信，进「我」时重走 user/me。
        if (bridgePrefs.contains("uid") || cachedSelfIdentity() == null) {
            forgetUserId(clearPageCache = false)
        }
        configure()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure() {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        // 创作中心是桌面站：桥全屏但 CSS 宽只有手机宽，窄视口被
        // 官方判移动端重定向回 www 主页（删笔记真机即此，笔记管理
        // 页没打开）。宽视口加 HOOK 里 creator 域 width=1280
        // viewport，与主 WebView 发布页电脑模式同款。
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.userAgentString =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        // 同城流依赖网页定位：桥 WebView 原先无 WebChromeClient，
        // 定位请求默认被拒，官方 nearby 请求根本不发/发了也无坐标。
        // 开 geolocation 并在 prompt 时直接放行；系统定位权限已在
        // manifest 声明、切入同城时运行时申请，无权限走 IP 兜底。
        @Suppress("DEPRECATION")
        settings.setGeolocationEnabled(true)
        webView.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                stage("定位授权放行 origin=" + origin)
                callback?.invoke(origin, true, false)
            }

            override fun onShowFileChooser(
                view: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                params: FileChooserParams?
            ): Boolean {
                val uris = pendingPublishUris
                if (uris != null && uris.isNotEmpty()) {
                    pendingPublishUris = null
                    publishChooserUsed = true
                    stage("发布文件选择已喂图 " + uris.size + " 张")
                    callback?.onReceiveValue(uris)
                    return true
                }
                callback?.onReceiveValue(null)
                return true
            }
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.addJavascriptInterface(BridgeJs(), "RudaSignBridge")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(
                webView, HOOK_JS,
                setOf(
                    "https://www.xiaohongshu.com",
                    "https://mall.xiaohongshu.com",
                    "https://creator.xiaohongshu.com"
                )
            )
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                view?.evaluateJavascript(HOOK_JS, null)
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                stage("劫持页已加载 route=hijack cap=" + captureSeq + " page=" + pageTag)
            }
            override fun onReceivedError(
                view: WebView?, request: WebResourceRequest?, error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    failAll(NativeApiException(NativeErrorKind.NETWORK, "page", "劫持页加载失败"))
                }
            }
        }
        stage("桥已就绪 route=hijack 等原生层显示后加载 explore")
    }

    // 原生发布预选图片：创作中心页触发文件选择时直接喂给官方页，
    // 不弹系统选择器（原生页已选好图，官方自己上传）。
    @Volatile var pendingPublishUris: Array<Uri>? = null
    @Volatile var publishChooserUsed: Boolean = false

    // 真实坐标触摸注入桥 WebView（CSS 坐标按 innerWidth 换算，
    // 同登录 mode0）：JS click 触发不了文件选择/发布时兜底。
    fun injectTap(cssX: Double, cssY: Double, innerWidth: Double) {
        main.post {
            if (destroyed || innerWidth <= 0 || webView.width <= 0) return@post
            val fx = (cssX * webView.width / innerWidth).toFloat()
            val fy = (cssY * webView.width / innerWidth).toFloat()
            val down = SystemClock.uptimeMillis()
            val d = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, fx, fy, 0)
            val u = MotionEvent.obtain(down, down + 80L, MotionEvent.ACTION_UP, fx, fy, 0)
            try {
                webView.dispatchTouchEvent(d)
                webView.dispatchTouchEvent(u)
            } finally {
                d.recycle(); u.recycle()
            }
            stage("桥触摸注入 x=" + fx.toInt() + " y=" + fy.toInt())
        }
    }

    // 原生层首次显示（已登录直进）才真正加载官方页：此前加载的
    // 是游客页（登录框+qrcode 请求），截获全是登录流程噪声。
    fun ensureStarted() {
        main.post {
            if (destroyed || started) return@post
            started = true
            stage("桥启动 route=hijack 加载 explore…")
            webView.loadUrl("https://www.xiaohongshu.com/explore")
        }
    }

    // 登录成功后整桥重置：清游客期截获缓冲/诊断路径、作废在途
    // waiter（回调失败让 UI 清 loading 并排队重拉）、cookie 落盘后
    // 以登录态重新加载 explore。旧版退闸门只重载主 WebView，桥页
    // 停在游客登录框，点频道/滚动都不发 homefeed，所有页面干等。
    fun resetForLogin() {
        main.post {
            if (destroyed) return@post
            captures.clear()
            discoveredPaths.clear()
            ssrUsed = false
            pageTag = "explore"
            started = true
            CookieManager.getInstance().flush()
            actives.toList().forEach {
                finishWaiter(it, Result.failure(NativeApiException(
                    NativeErrorKind.LOGIN, "session-reset", "登录后重置劫持桥")))
            }
            stage("登录后重置劫持桥 route=hijack 加载 explore…")
            webView.stopLoading()
            webView.loadUrl("https://www.xiaohongshu.com/explore")
        }
    }

    // 退闸门前登录真伪验证：清旧截获、cookie 落盘后重载 explore，
    // 只认本次加载官方自己发的 user/me。guest=false 才算真登录；
    // guest=true 是游客会话（web_session 照样存在、登录框照样
    // 消失，DOM+cookie 判定会被骗，ruda-9 真机即此）。超时/无
    // guest 字段回 diag 前缀区分，调用方决定重试或报错。
    fun verifyLoginSession(onDone: (Boolean, String) -> Unit) {
        main.post {
            if (destroyed) {
                onDone(false, "timeout:bridge-dead")
                return@post
            }
            val verifyStartAt = System.currentTimeMillis()
            captures.forEach { it.consumed = true }
            ssrUsed = false
            pageTag = "explore"
            started = true
            CookieManager.getInstance().flush()
            stage("登录验证 route=hijack 重载 explore 等 user/me…")
            awaitCapture(
                path = "/api/sns/web/v2/user/me",
                match = { capture ->
                    val root = runCatching { JSONObject(capture.text) }
                        .getOrNull()
                    val data = root?.optJSONObject("data")
                    capture.at >= verifyStartAt && root != null &&
                        (data?.has("guest") == true ||
                        root.has("guest") ||
                        data?.has("red_id") == true ||
                        data?.has("user_id") == true)
                },
                retrigger = false,
                trigger = {
                    webView.stopLoading()
                    webView.loadUrl("https://www.xiaohongshu.com/explore")
                },
                pathMatch = { it.contains("user/me") },
                timeoutMs = 15_000L,
                expectTag = "explore"
            ) { result ->
                val root = result.getOrNull()
                if (root == null) {
                    onDone(false, "timeout:" +
                        (result.exceptionOrNull()?.message ?: "no-user/me"))
                    return@awaitCapture
                }
                val data = root.optJSONObject("data")
                val guest = when {
                    data?.has("guest") == true -> data.optBoolean("guest")
                    root.has("guest") -> root.optBoolean("guest")
                    else -> null
                }
                when {
                    guest == false -> {
                        stage("登录验证通过 user/me guest=false")
                        onDone(true, "guest=false")
                    }
                    guest == true -> {
                        stage("登录验证失败 user/me guest=true 仍游客")
                        onDone(false, "guest=true")
                    }
                    data?.has("red_id") == true &&
                        data.has("user_id") -> {
                        stage("登录验证通过 user/me 无guest字段带本人id")
                        onDone(true, "guest-field-absent-with-id")
                    }
                    else -> onDone(false, "timeout:no-guest-field")
                }
            }
        }
    }

    // 等待一条官方响应：先查未消费缓冲，命中直接回；否则执行 trigger
    // （滚动/点频道/导航）等截获，超时报错带诊断。
    internal fun awaitCapture(
        path: String,
        match: (Capture) -> Boolean,
        retrigger: Boolean,
        trigger: () -> Unit,
        pathMatch: (String) -> Boolean = { it == path },
        timeoutMs: Long = 35_000L,
        expectTag: String = "",
        retriggerMs: Long = 3_500L,
        onDone: (Result<JSONObject>) -> Unit
    ) {
        ensureStarted()
        main.post {
            if (destroyed) {
                onDone(Result.failure(NativeApiException(NativeErrorKind.NETWORK, "dead", "桥已销毁")))
                return@post
            }
            startWaiter(Waiter(
                path, pathMatch, match, trigger, retrigger, timeoutMs, onDone,
                expectTag, retriggerMs
            ))
        }
    }

    // 静默取消某 path 的等待（SSR 竞速先命中时用，不回调 onDone，
    // 避免迟到 waiter 再抢截获或重复回调）。
    fun cancelCapture(path: String) {
        main.post {
            actives.filter { it.path == path }.forEach { waiter ->
                waiter.finished = true
                cancelWaiter(waiter)
                actives.remove(waiter)
            }
        }
    }

    fun evalJs(js: String, onResult: ((String) -> Unit)? = null) {
        main.post {
            webView.evaluateJavascript(js) { raw ->
                val decoded = runCatching {
                    JSONArray("[" + (raw ?: "null") + "]").optString(0)
                }.getOrDefault((raw ?: "").trim().trim('"'))
                onResult?.invoke(decoded)
            }
        }
    }

    // 诊断 paths 精简：只看最近截获、去重、剥公共前缀、滤掉
    // config/unread/metrics 等噪声、上限 12 条。旧版把全历史 60 条
    // 原样拼进错误文案，截图满屏且分不清哪条是本页发的。
    fun capturedPaths(): String {
        val noise = listOf(
            "global/config", "unread_count", "message/web/detect",
            "worldcup", "celestial", "metrics_report", "history/report",
            "share/code", "system/config", "search/history",
            "get_recent_chats", "live_bar"
        )
        val recent = (captures.takeLast(30).map { it.path } + discoveredPaths)
            .distinct()
            .filter { path -> noise.none { path.contains(it) } }
            .map {
                it.removePrefix("/api/sns/web/v1/")
                    .removePrefix("/api/sns/web/")
                    .removePrefix("/api/sns/")
                    .removePrefix("/api/")
            }
        val shown = recent.takeLast(12)
        val more = recent.size - shown.size
        return shown.joinToString(",") + if (more > 0) ",+${more}" else ""
    }

    // 关注/同城深挖诊断：最近 homefeed 请求实际带的 category 值。
    // 网页版频道只有内容分类时，这里能实测点 tab/试 channel_id 后
    // 官方到底发了什么 category，而不是靠猜关键词对不对。
    fun recentHomefeedCategories(): String {
        val cats = captures.takeLast(30)
            .filter { it.path.contains("homefeed") }
            .map { extractFeedCategory(it.reqBody).ifBlank { "(无category)" } }
            .distinct()
        return cats.takeLast(6).joinToString(",")
    }

    // 最近截获快照（不消费）：消息合并收尾扫缓冲 + 诊断解析条数用。
    // waiter 的 match 要求能解析出消息才命中，解析不出的截获会留在
    // 缓冲里无人认领，收尾时靠它区分「没截到/截到但解析为 0」。
    internal fun recentCaptures(match: (Capture) -> Boolean): List<Capture> =
        captures.filter(match).takeLast(12)

    // peek 一条已截获响应（不等待）：关注/同城状态机轮询验证用，
    // 命中即消费防下一轮重复吃同一条。
    internal fun peekCaptureJson(match: (Capture) -> Boolean): JSONObject? {
        val hit = captures.lastOrNull { !it.consumed && match(it) } ?: return null
        hit.consumed = true
        return runCatching { JSONObject(hit.text) }.getOrNull()
    }

    // SSR 首屏：官方 explore 可能 __INITIAL_STATE__ 直出不发 homefeed，
    // 深搜状态树里带 note_card 的 items 数组回传。
    fun readInitialFeed(onDone: (JSONObject?) -> Unit) {
        if (ssrUsed) { onDone(null); return }
        ssrUsed = true
        val js = """
(function(){
  try{
    var root=window.__INITIAL_STATE__;
    if(!root) return '';
    var seen=[],found=null;
    function walk(o,d){
      if(found||!o||typeof o!=='object'||d>8||seen.indexOf(o)>=0) return;
      seen.push(o);
      if(Array.isArray(o)){
        for(var i=0;i<o.length;i++){
          var it=o[i];
          if(it&&typeof it==='object'&&(it.note_card||it.note)){
            found=o; return;
          }
        }
        for(var j=0;j<o.length;j++) walk(o[j],d+1);
        return;
      }
      for(var k in o){ walk(o[k],d+1); if(found) return; }
    }
    walk(root,0);
    if(!found||!found.length) return '';
    return JSON.stringify({items:found});
  }catch(e){ return ''; }
})()
"""
        evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            stage("SSR首屏 items=" + (obj?.optJSONArray("items")?.length() ?: 0) +
                " paths=" + capturedPaths())
            onDone(obj)
        }
    }

    // SSR 详情兜底：官方详情页常 __INITIAL_STATE__ 直出正文不发 feed 请求，
    // 深搜状态树里 id 匹配且带 desc/title/image_list 的 note 对象回传。
    fun readInitialDetail(noteId: String, onDone: (JSONObject?) -> Unit) {
        val js = """
(function(){
  try{
    var root=window.__INITIAL_STATE__;
    if(!root) return '';
    var id=${JSONObject.quote(noteId)};
    var direct=null;
    try{ direct=root.note&&root.note.noteDetailMap&&root.note.noteDetailMap[id]&&root.note.noteDetailMap[id].note; }catch(e){}
    if(direct) return JSON.stringify({note:direct});
    var seen=[],found=null;
    function isNote(o){
      if(!o||typeof o!=='object'||Array.isArray(o)) return false;
      var oid=o.note_id||o.id||o.noteId;
      if(String(oid||'')!==id) return false;
      return !!(o.desc||o.title||o.image_list||o.images||o.display_title);
    }
    function walk(o,d){
      if(found||!o||typeof o!=='object'||d>9||seen.indexOf(o)>=0) return;
      seen.push(o);
      if(isNote(o)){ found=o; return; }
      if(o.note_card&&isNote(o.note_card)){ found=o.note_card; return; }
      for(var k in o){ walk(o[k],d+1); if(found) return; }
    }
    walk(root,0);
    return found?JSON.stringify({note:found}):'';
  }catch(e){ return ''; }
})()
"""
        evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            if (obj != null) stage("SSR详情命中 id=" + noteId + " paths=" + capturedPaths())
            onDone(obj)
        }
    }

    // SSR 评论兜底：详情状态树 noteDetailMap[id].comments 常直出
    // 首屏评论（list+cursor+hasMore），官方页久置/风控时 comment/page
    // 不发也能先渲染。深搜 comments/comment_list 数组兜底，条目须
    // 带 content/text 与 user 类字段才认，防把笔记列表误当评论。
    // 回传统一成 {data:{comments,cursor,has_more}}，parseCommentPage 直吃。
    fun readInitialComments(noteId: String, onDone: (JSONObject?) -> Unit) {
        val js = """
(function(){
  try{
    if(location.href.indexOf(${JSONObject.quote(noteId)})<0) return '';
    var root=window.__INITIAL_STATE__;
    if(!root) return '';
    function unwrap(o){return (o&&o.value!==undefined)?o.value:
      ((o&&o._value!==undefined)?o._value:o);}
    function isComment(it){
      if(!it||typeof it!=='object'||Array.isArray(it)) return false;
      var body=it.content||it.text||it.comment_content;
      var user=it.user_info||it.user||it.author||it.sender;
      return !!(body&&user&&(it.id||it.comment_id||it.commentId));
    }
    function pack(container){
      var list=null,cursor='',hasMore=false;
      if(Array.isArray(container)) list=container;
      else if(container&&typeof container==='object'){
        list=container.list||container.comments||container.comment_list||null;
        cursor=container.cursor||container.next_cursor||'';
        hasMore=!!(container.has_more||container.hasMore);
      }
      list=unwrap(list);
      if(!Array.isArray(list)||!list.length) return null;
      var hits=0;
      for(var i=0;i<list.length;i++){ if(isComment(list[i])) hits++; }
      if(hits<Math.max(1,list.length-1)) return null;
      return {data:{comments:list,cursor:String(cursor||''),
        has_more:hasMore}};
    }
    var direct=null;
    try{
      var entry=root.note&&root.note.noteDetailMap&&
        root.note.noteDetailMap[${JSONObject.quote(noteId)}];
      if(entry) direct=pack(unwrap(entry.comments))||
        pack(unwrap(entry.comment))||pack(entry);
    }catch(e){}
    if(direct) return JSON.stringify(direct);
    var seen=[],found=null;
    function walk(o,d){
      if(found||!o||typeof o!=='object'||d>9||seen.indexOf(o)>=0) return;
      seen.push(o);
      if(!Array.isArray(o)){
        var keys=['comments','comment_list','commentList'];
        for(var i=0;i<keys.length;i++){
          if(o[keys[i]]!==undefined){
            var packed=pack(unwrap(o[keys[i]]));
            if(packed){ found=packed; return; }
          }
        }
      }
      for(var k in o){ walk(o[k],d+1); if(found) return; }
    }
    walk(root,0);
    return found?JSON.stringify(found):'';
  }catch(e){ return ''; }
})()
"""
        evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            if (obj != null) stage("SSR评论命中 id=" + noteId +
                " 条数=" + (obj.optJSONObject("data")
                    ?.optJSONArray("comments")?.length() ?: 0))
            onDone(obj)
        }
    }

    // 评论探针：comment/page 不发时先实测桥页真实状态。pageTag 是
    // 原生侧记账，官方 SPA 自己跳走（登录框/风控页/回 explore）后
    // pageTag 仍停在 detail，旧逻辑只滚动一个不在详情的页面，
    // 永远触发不了评论懒加载。探针回当前 URL、captcha/登录痕迹、
    // 评论 DOM 与状态树评论条数，进 stage 与错误信息供截图定位。
    fun probeDetailPage(noteId: String, onDone: (String) -> Unit) {
        val js = """
(function(){
  try{
    var id=${JSONObject.quote(noteId)};
    var bodyText=(document.body?document.body.innerText:'')||'';
    var captcha=location.href.indexOf('captcha')>=0||
      !!document.querySelector('[class*="captcha"],[id*="captcha"],iframe[src*="captcha"]')||
      bodyText.indexOf('滑块')>=0||bodyText.indexOf('安全验证')>=0;
    var login=location.href.indexOf('login')>=0||
      !!document.querySelector('[class*="login-container"],[class*="login-modal"]');
    var commentDom=document.querySelectorAll(
      '[class*="comment-item"],[class*="comments-container"],[class*="comment-list"]').length;
    var stateComments=-1;
    try{
      var root=window.__INITIAL_STATE__;
      var entry=root&&root.note&&root.note.noteDetailMap&&
        root.note.noteDetailMap[id];
      var c=entry&&entry.comments;
      if(c&&c.value!==undefined) c=c.value;
      if(Array.isArray(c)) stateComments=c.length;
      else if(c&&Array.isArray(c.list)) stateComments=c.list.length;
      else if(entry) stateComments=0;
    }catch(e){}
    return 'url='+location.pathname+
      ' onDetail='+(location.href.indexOf(id)>=0)+
      ' captcha='+captcha+' login='+login+
      ' commentDom='+commentDom+' stateComments='+stateComments+
      ' ready='+document.readyState+
      ' scrollH='+(document.body?document.body.scrollHeight:0);
  }catch(e){ return 'probe-err:'+e; }
})()
"""
        evalJs(js) { text ->
            val summary = text.ifBlank { "probe-empty" }
            stage("评论探针 " + summary + " paths=[" + capturedPaths() + "]")
            onDone(summary)
        }
    }

    // 评论强触发：旧 scrollToComments 只滚窗口与容器，官方评论区
    // 靠 IntersectionObserver 懒加载，隐藏 WebView 里程序化
    // scrollTop 常不触发 IO；锚点匹配还可能命中祖先大容器。
    // 现：精确找评论标题叶子 scrollIntoView 并派发点击，滚评论
    // 容器与窗口到底，补 wheel/touchmove 事件，重复两轮。
    fun pokeComments(noteId: String, onDone: ((String) -> Unit)? = null) {
        val js = """
(function(){
  try{
    var id=${JSONObject.quote(noteId)};
    if(location.href.indexOf(id)<0) return 'wrong-page:'+location.pathname;
    var anchor=null;
    var els=document.querySelectorAll('div,span,h2,h3,a,button');
    for(var i=0;i<els.length;i++){
      if(els[i].children.length>2) continue;
      var t=(els[i].textContent||'').trim();
      if(t==='评论'||/^共\s*\d+\s*条评论$/.test(t)){ anchor=els[i]; break; }
    }
    var box=document.querySelector(
      '[class*="comments-container"],[class*="comment-list"],[class*="note-scroller"],[class*="detail"]');
    function round(f){
      if(anchor) anchor.scrollIntoView({block:'start'});
      var H=document.body?document.body.scrollHeight:0;
      window.scrollTo(0,H*f);
      window.dispatchEvent(new Event('scroll'));
      try{window.dispatchEvent(new WheelEvent('wheel',{deltaY:1200,bubbles:true}));}catch(e){}
      try{window.dispatchEvent(new TouchEvent('touchmove',{bubbles:true}));}catch(e){}
      var sc=document.querySelectorAll('*');
      for(var j=0;j<sc.length;j++){
        var e=sc[j];
        if(e.scrollHeight>e.clientHeight+200){
          e.scrollTop=e.scrollHeight*f;
          e.dispatchEvent(new Event('scroll',{bubbles:true}));
        }
      }
      if(box){ box.scrollTop=box.scrollHeight*f; }
    }
    round(0.85);
    setTimeout(function(){ round(1.0); },450);
    setTimeout(function(){
      if(anchor){
        ['pointerdown','mousedown','pointerup','mouseup'].forEach(function(t){
          try{anchor.dispatchEvent(new MouseEvent(t,
            {bubbles:true,cancelable:true,view:window}));}catch(e){}
        });
      }
      round(1.0);
    },900);
    return 'poked anchor='+(anchor?(anchor.textContent||'').trim().slice(0,20):'none')+
      ' box='+(box?String(box.className||'').slice(0,40):'none');
  }catch(e){ return 'err:'+e; }
})()
"""
        evalJs(js) { text ->
            if (text.isNotBlank()) stage("评论强触发 " + text)
            onDone?.invoke(text)
        }
    }

    // 最近一次导航时刻：同详情页去重只认新鲜导航。主页停留过久
    // 再进同一笔记时桥页可能已冻结/会话过期，只滚动触发评论懒加载
    // 永远不发 comment/page（真机「获取中」卡住），过期必须重载。
    private var lastNavigateAt = 0L

    fun navigate(url: String, tag: String) {
        // tag 立即置位：详情与评论并行触发导航时只真正 load 一次。
        if (pageTag == tag && tag.startsWith("detail:") && started &&
            System.currentTimeMillis() - lastNavigateAt < 45_000L
        ) return
        started = true
        pageTag = tag
        lastNavigateAt = System.currentTimeMillis()
        main.post {
            ssrUsed = false
            stage("导航 " + tag + " route=hijack")
            webView.loadUrl(url)
        }
    }

    fun reload() {
        navigate("https://www.xiaohongshu.com/explore", "explore")
    }

    // 新入口（关注/搜索/市集/消息/主页）专用：旧缓冲全部标记已消费，
    // 强制导航官方对应页，只等本次导航后官方新发的响应，避免吃到
    // 上一页的同名接口数据串页。同 tag 也真 reload：已加载的官方页
    // 滚动不会重发首屏请求（通知/主页尤其如此），只清缓冲靠滚动触发
    // 会让 waiter 干等满超时，点重试也永远救不回来。
    fun freshNavigate(url: String, tag: String) {
        // pageTag/lastNavigateAt 同步置位（与 navigate 一致）：紧随其后
        // 的 trigger 判定才不会误判桥还在旧页、重复导航打断加载。
        started = true
        pageTag = tag
        lastNavigateAt = System.currentTimeMillis()
        main.post {
            captures.forEach { it.consumed = true }
            ssrUsed = false
            stage("导航 " + tag + " route=hijack")
            webView.loadUrl(url)
        }
    }

    // 用户操作抢占劫持桥：作废除白名单外的全部在途 waiter。
    // 预加载 waiter（消息点「评论和@」/主页/热搜等）的 retrigger
    // 会在用户已进详情后继续点频道/滚动/导航抢桥，详情页被反复
    // 带走，comment/page 永远发不出（主页停留越久预加载队列走得
    // 越深、越容易撞上，真机诊断残留「点频道 notfound:评论和@」
    // 即此）。白名单保留详情正文/评论/写操作 waiter 不误杀。
    fun cancelWaitersExcept(keep: List<String>) {
        main.post {
            val victims = actives.filter { waiter ->
                !waiter.finished && keep.none { waiter.path.contains(it) }
            }
            if (victims.isEmpty()) return@post
            stage("用户操作抢占劫持桥，作废在途等待 " +
                victims.joinToString(",") { it.path })
            victims.forEach { waiter ->
                finishWaiter(waiter, Result.failure(NativeApiException(
                    NativeErrorKind.API, "preempted", "已被用户操作抢占"
                )))
            }
        }
    }

    // 通用 SSR 深搜：状态树里找第一个含 note_card/note 的 items 数组，
    // 搜索/主页/关注等页 SSR 直出时兜底（与 readInitialFeed 同逻辑，
    // 但不受 ssrUsed 一次性限制，导航后状态树已换新）。
    fun readInitialItems(urlPart: String = "", onDone: (JSONObject?) -> Unit) {
        val js = """
(function(){
  try{
    var urlPart=${JSONObject.quote(urlPart)};
    if(urlPart&&location.href.indexOf(urlPart)<0) return '';
    var root=window.__INITIAL_STATE__;
    if(!root) return '';
    var seen=[],found=null;
    function walk(o,d){
      if(found||!o||typeof o!=='object'||d>9||seen.indexOf(o)>=0) return;
      seen.push(o);
      if(Array.isArray(o)){
        for(var i=0;i<o.length;i++){
          var it=o[i];
          if(it&&typeof it==='object'&&(it.note_card||it.note||it.display_title)){
            found=o; return;
          }
        }
        for(var j=0;j<o.length;j++) walk(o[j],d+1);
        return;
      }
      for(var k in o){ walk(o[k],d+1); if(found) return; }
    }
    walk(root,0);
    if(!found||!found.length) return '';
    return JSON.stringify({items:found});
  }catch(e){ return ''; }
})()
"""
        evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            if (obj != null) stage("SSR items=" +
                (obj.optJSONArray("items")?.length() ?: 0) + " page=" + pageTag)
            onDone(obj)
        }
    }

    // SSR 消息兜底：通知/私信页状态树里找带 user_info 的消息数组回传，
    // 结构与接口响应同形，parseMessages 直接吃。
    fun readInitialMessages(onDone: (JSONObject?) -> Unit) {
        val js = """
(function(){
  try{
    var root=window.__INITIAL_STATE__;
    if(!root) return '';
    var seen=[],found=null;
    function isMsg(o){
      return o&&typeof o==='object'&&!Array.isArray(o)&&
        (o.user_info||o.sender||o.comment_info||o.item_info||
         o.chat_id||o.conversation_id||o.last_message||o.last_msg||
         o.target_user||o.peer_user||o.friend_info);
    }
    function walk(o,d){
      if(found||!o||typeof o!=='object'||d>9||seen.indexOf(o)>=0) return;
      seen.push(o);
      if(Array.isArray(o)){
        var hits=0;
        for(var i=0;i<o.length;i++){ if(isMsg(o[i])) hits++; }
        if(o.length&&hits>=Math.max(1,o.length-1)){ found=o; return; }
        for(var j=0;j<o.length;j++) walk(o[j],d+1);
        return;
      }
      for(var k in o){ walk(o[k],d+1); if(found) return; }
    }
    walk(root,0);
    return found?JSON.stringify({items:found}):'';
  }catch(e){ return ''; }
})()
"""
        evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            if (obj != null) stage("SSR消息 items=" +
                (obj.optJSONArray("items")?.length() ?: 0) + " page=" + pageTag)
            onDone(obj)
        }
    }

    // SSR 主页资料：状态树里找带 nickname 与 avatar/red_id 的
    // basicInfo 类对象回传，parseProfile 直接吃。优先回传同时带
    // interactions 计数的父对象，否则关注/粉丝/获赞数会丢。
    // url 守卫防导航未完成时吃到上一页状态树。
    fun readInitialProfile(onDone: (JSONObject?) -> Unit) {
        val js = """
(function(){
  try{
    if(location.href.indexOf('/user/profile/')<0) return '';
    var root=window.__INITIAL_STATE__;
    // DOM 头像兜底：资料对象字段形态再变，页面头部渲染的头像 img
    // 一定在。取顶部区域内 src 含 avatar 的最大图。
    var domAvatar='';
    try{
      var imgs=document.querySelectorAll('img'),best=0;
      for(var i=0;i<imgs.length;i++){
        var im=imgs[i],src=im.currentSrc||im.src||'';
        if(src.indexOf('avatar')<0) continue;
        var r=im.getBoundingClientRect();
        if(r.top>420||r.width<28) continue;
        var area=r.width*r.height;
        if(area>best){best=area;domAvatar=src;}
      }
    }catch(e){}
    if(!root) return domAvatar?JSON.stringify({dom_avatar:domAvatar}):'';
    var seen=[],found=null,foundParent=null;
    function isInfo(o){
      if(!o||typeof o!=='object'||Array.isArray(o)) return false;
      var name=o.nickname||o.nick_name||o.name||o.user_name;
      var avatar=o.avatar||o.avatar_url||o.avatarUrl||o.image||
        (Array.isArray(o.images)&&o.images.length);
      return !!name&&!!(avatar||o.red_id||o.redId||o.xhs_id);
    }
    function walk(o,d,parent){
      if(foundParent||!o||typeof o!=='object'||d>9||seen.indexOf(o)>=0) return;
      seen.push(o);
      if(!Array.isArray(o)&&o.interactions&&isInfo(o.basicInfo||o.basic_info)){
        foundParent=o; return;
      }
      if(!found&&isInfo(o)){
        found=o;
        if(parent&&parent.interactions){ foundParent=parent; return; }
      }
      for(var k in o){ walk(o[k],d+1,o); if(foundParent) return; }
    }
    walk(root,0,null);
    var hit=foundParent||found;
    if(hit) return JSON.stringify({profile:hit,dom_avatar:domAvatar});
    return domAvatar?JSON.stringify({dom_avatar:domAvatar}):'';
  }catch(e){ return ''; }
})()
"""
        evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            if (obj != null) stage("SSR主页资料命中 page=" + pageTag)
            onDone(obj)
        }
    }

    // SSR 市集商品：mall 页常状态树直出商品不发 goods 请求，
    // 深搜带 title+price+cover 的商品对象回传，parseProducts 直接吃。
    // url 守卫防导航未完成时吃到上一页状态树。
    fun readInitialProducts(onDone: (JSONObject?) -> Unit) {
        val js = """
(function(){
  try{
    // 市集可能是 mall 子域根路径，旧守卫只认 /mall 会把真市集页挡掉；
    // 发现页则必须挡（防吃上一页状态树里的带货笔记冒充商品）。
    var onMarket=/mall/.test(location.hostname)||
      /(mall|goods|shop|market)/.test(location.pathname);
    if(!onMarket) return '';
    var roots=[window.__INITIAL_STATE__,window.__NEXT_DATA__,
      window.__NUXT__,window.__STORE__];
    var seen=[],found=[];
    function isProduct(o){
      if(!o||typeof o!=='object'||Array.isArray(o)) return false;
      var title=o.title||o.name||o.goods_name||o.item_name;
      var price=o.price||o.sale_price||o.discount_price||o.final_price;
      var cover=o.cover||o.image||o.pic_url||o.image_url||o.images;
      return !!title&&price!==undefined&&price!==null&&String(price)!==''&&!!cover;
    }
    function walk(o,d){
      if(found.length>=60||!o||typeof o!=='object'||d>9||seen.indexOf(o)>=0) return;
      seen.push(o);
      if(isProduct(o)) found.push(o);
      for(var k in o){ walk(o[k],d+1); if(found.length>=60) return; }
    }
    for(var i=0;i<roots.length;i++){ if(roots[i]) walk(roots[i],0); }
    return found.length?JSON.stringify({items:found}):'';
  }catch(e){ return ''; }
})()
"""
        evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            if (obj != null) stage("SSR市集 items=" +
                (obj.optJSONArray("items")?.length() ?: 0) + " page=" + pageTag)
            onDone(obj)
        }
    }

    // 在官方页里找市集真实入口：侧边栏「市集/购物/商城」链接或
    // href 带 mall/shop/goods/market 的链接。真机证据表明直达
    // www/mall 被重定向回 explore（截获全是发现页接口），入口
    // 只能以官方页面自己给的链接为准。返回 href；只有可点元素
    // 无 href 时页内点击并返回 clicked；找不到返回空。
    fun findMarketEntry(onDone: (String) -> Unit) {
        val js = """
(function(){
  try{
    var labels=['市集','友好市集','购物','商城'];
    var links=document.querySelectorAll('a[href]');
    var best='',bestScore=0;
    for(var i=0;i<links.length;i++){
      var a=links[i],href=a.href||'';
      if(!href||href.indexOf('javascript:')===0) continue;
      var text=(a.textContent||'').replace(/\s+/g,'').trim();
      var r=a.getBoundingClientRect();
      if(r.width<=0||r.height<=0) continue;
      var score=0;
      if(labels.indexOf(text)>=0) score+=5;
      else if(text.indexOf('市集')>=0) score+=3;
      if(/(mall|shop|goods|market)/i.test(href)) score+=3;
      if(/goods-detail|goods_detail/.test(href)) score-=4;
      if(score>bestScore){bestScore=score;best=href;}
    }
    if(best&&bestScore>=3) return best;
    var els=document.querySelectorAll('div,span,li,button');
    for(var j=0;j<els.length;j++){
      var el=els[j];
      var t=(el.textContent||'').replace(/\s+/g,'').trim();
      if(labels.indexOf(t)<0) continue;
      var er=el.getBoundingClientRect();
      if(er.width<=0||er.width>160||er.height<=0||er.height>80) continue;
      var target=el;
      for(var up=0;up<3&&target.parentElement;up++){
        if(target.onclick||target.getAttribute('role')==='button') break;
        target=target.parentElement;
      }
      target.click();
      return 'clicked';
    }
    return '';
  }catch(e){ return ''; }
})()
"""
        evalJs(js) { text ->
            val entry = text.trim()
            if (entry.isNotBlank()) stage("市集入口 " + entry)
            onDone(entry)
        }
    }

    // DOM 刮商品卡：市集页商品锚点 goods-detail + 图 + ¥价，
    // 不依赖接口路径与状态树结构，接口/SSR 都没截到时的兜底。
    fun readDomProducts(onDone: (JSONObject?) -> Unit) {
        val js = """
(function(){
  try{
    var onMarket=/mall/.test(location.hostname)||
      /(mall|goods|shop|market)/.test(location.pathname);
    if(!onMarket) return '';
    var anchors=document.querySelectorAll(
      'a[href*="goods-detail"],a[href*="goods_detail"],a[href*="/goods/"]');
    var items=[],seen={};
    for(var i=0;i<anchors.length&&items.length<60;i++){
      var a=anchors[i];
      var m=(a.href||'').match(/goods[-_/]([A-Za-z0-9]+)/);
      var id=m?m[1]:a.href;
      if(!id||seen[id]) continue;
      var card=a;
      for(var up=0;up<4&&card.parentElement;up++){
        if(card.querySelector&&card.querySelector('img')) break;
        card=card.parentElement;
      }
      var img=card.querySelector?card.querySelector('img'):null;
      var cover=img?(img.currentSrc||img.src||''):'';
      if(!cover) continue;
      var text=(card.textContent||'').replace(/\s+/g,' ').trim();
      var pm=text.match(/[¥￥]\s*([0-9]+(?:\.[0-9]+)?)/);
      var title=(img&&img.alt)?img.alt.trim():'';
      if(!title){
        var lines=text.split(/[¥￥]/)[0].trim();
        title=lines;
      }
      if(!title) continue;
      seen[id]=1;
      items.push({id:id,title:title,price:pm?pm[1]:'',cover:cover});
    }
    return items.length?JSON.stringify({items:items}):'';
  }catch(e){ return ''; }
})()
"""
        evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            if (obj != null) stage("DOM市集 items=" +
                (obj.optJSONArray("items")?.length() ?: 0) + " page=" + pageTag)
            onDone(obj)
        }
    }

    fun destroy() {
        destroyed = true
        actives.toList().forEach { cancelWaiter(it) }
        failAll(NativeApiException(NativeErrorKind.NETWORK, "dead", "桥已销毁"))
        webView.stopLoading()
        webView.destroy()
    }

    private fun tagOk(waiter: Waiter, capture: Capture): Boolean =
        waiter.expectTag.isBlank() || capture.pageTag == waiter.expectTag

    // 缓冲里找一条未消费的匹配响应并消费；命中返回 true。
    private fun deliverBuffered(waiter: Waiter): Boolean {
        val hit = captures.firstOrNull { !it.consumed && tagOk(waiter, it) && waiter.pathMatch(it.path) && waiter.match(it) }
            ?: return false
        hit.consumed = true
        lastRequestDiag = "route=hijack-buffer path=" + waiter.path + " cap=" + captureSeq
        stage("截获命中(缓冲) " + waiter.path + " HTTP " + hit.status + " | " + lastRequestDiag)
        waiter.onDone(parseResponse(hit.status, hit.text))
        return true
    }

    // 首屏直吃已缓冲响应（页面加载时官方已发的 homefeed），不触发任何动作。
    internal fun consumeBuffered(
        path: String,
        match: (Capture) -> Boolean,
        onResult: (Result<JSONObject>?) -> Unit
    ) {
        main.post {
            if (destroyed) { onResult(null); return@post }
            val hit = captures.firstOrNull { !it.consumed && it.path == path && match(it) }
            if (hit == null) { onResult(null); return@post }
            hit.consumed = true
            lastRequestDiag = "route=hijack-buffer path=" + path + " cap=" + captureSeq
            stage("截获命中(缓冲) " + path + " HTTP " + hit.status + " | " + lastRequestDiag)
            onResult(parseResponse(hit.status, hit.text))
        }
    }

    private fun cancelWaiter(waiter: Waiter) {
        waiter.timeoutRunnable?.let { main.removeCallbacks(it) }
        waiter.retriggerRunnable?.let { main.removeCallbacks(it) }
    }

    private fun finishWaiter(waiter: Waiter, result: Result<JSONObject>) {
        if (waiter.finished) return
        waiter.finished = true
        cancelWaiter(waiter)
        actives.remove(waiter)
        waiter.onDone(result)
    }

    private fun startWaiter(waiter: Waiter) {
        if (destroyed) return
        // 缓冲命中：官方已发过且未被消费的响应直接用（评论常在详情
        // 导航时就已发出，等原生来等时早在缓冲里）。
        if (deliverBuffered(waiter)) {
            waiter.finished = true
            return
        }
        actives.add(waiter)
        lastRequestDiag = "route=hijack path=" + waiter.path + " page=" + pageTag + " cap=" + captureSeq
        stage("等待官方响应 " + waiter.path + " | " + lastRequestDiag)
        waiter.trigger()
        if (waiter.retrigger) scheduleRetrigger(waiter)
        // 真机 homefeed 截获常晚于 15s（cap=29 才到），发现流等待 35s；
        // 详情/评论由调用方给更短超时并走 SSR/滚动兜底。
        val timeout = Runnable {
            if (!waiter.finished) {
                waiter.retriggerRunnable?.let { main.removeCallbacks(it) }
                // 超时先查缓冲：匹配响应已截获就直接消费，不报错。
                if (deliverBuffered(waiter)) {
                    waiter.finished = true
                    actives.remove(waiter)
                    return@Runnable
                }
                // 截获回调可能已排队未入缓冲，宽限 1s 再查一次才判超时。
                val grace = Runnable {
                    if (!waiter.finished) {
                        if (deliverBuffered(waiter)) {
                            waiter.finished = true
                            actives.remove(waiter)
                        } else {
                            finishWaiter(waiter, Result.failure(NativeApiException(
                                NativeErrorKind.TIMEOUT, "hijack-timeout",
                                "等官方响应超时 " + lastRequestDiag + " paths=[" + capturedPaths() + "] last=" + lastDiag)))
                        }
                    }
                }
                waiter.timeoutRunnable = grace
                main.postDelayed(grace, 1_000L)
            }
        }
        waiter.timeoutRunnable = timeout
        main.postDelayed(timeout, waiter.timeoutMs)
    }

    private fun scheduleRetrigger(waiter: Waiter) {
        // 导航后首个 trigger 常打在旧页/空白页上白费，旧节奏要等 3.5s
        // 才有第一次有效触发。改早密后疏：0.7s、1.6s 各补一脚，
        // 之后按 retriggerMs 周期（市集/主页给 1.8s，其余默认 3.5s）。
        val delay = when (waiter.retriggerCount) {
            0 -> 700L
            1 -> 900L
            else -> waiter.retriggerMs
        }
        val runnable = Runnable {
            if (!waiter.finished && !destroyed) {
                waiter.retriggerCount++
                waiter.trigger()
                scheduleRetrigger(waiter)
            }
        }
        waiter.retriggerRunnable = runnable
        main.postDelayed(runnable, delay)
    }

    private fun failAll(error: NativeApiException) {
        main.post {
            actives.toList().forEach { finishWaiter(it, Result.failure(error)) }
        }
    }

    inner class BridgeJs {
        // 页内代填代点（发评论）的阶段回报：只进诊断日志，不回数据。
        @JavascriptInterface
        fun onStage(text: String?) {
            val t = text.orEmpty()
            if (t.isNotBlank()) stage(t)
        }

        @JavascriptInterface
        fun onApiPath(path: String?) {
            val p = path.orEmpty()
            if (p.isBlank()) return
            main.post {
                discoveredPaths.add(p)
                while (discoveredPaths.size > 40) {
                    discoveredPaths.remove(discoveredPaths.first())
                }
            }
        }

        @JavascriptInterface
        fun onCapture(path: String?, url: String?, reqBody: String?, status: Int, text: String?) {
            val capture = Capture(
                path.orEmpty(), url.orEmpty(), reqBody.orEmpty(),
                status, text.orEmpty(), System.currentTimeMillis()
            )
            main.post {
                captureSeq++
                capture.pageTag = pageTag
                captures.add(capture)
                if (captures.size > 60) captures.removeAt(0)
                stage("截获 " + capture.path + " HTTP " + status + " cap=" + captureSeq +
                    " page=" + pageTag)
                val waiter = actives.firstOrNull {
                    !it.finished && tagOk(it, capture) &&
                        it.pathMatch(capture.path) && it.match(capture)
                } ?: return@post
                capture.consumed = true
                finishWaiter(waiter, parseResponse(capture.status, capture.text))
            }
        }
    }

    private fun parseResponse(status: Int, text: String): Result<JSONObject> {
        stage("响应 HTTP " + status + " " + text.take(160) + " | " + lastRequestDiag)
        if (status == 461 || status == 471) {
            return Result.failure(
                NativeApiException(NativeErrorKind.CAPTCHA, status.toString(), "需要过滑块验证"))
        }
        if (status == 406) {
            return Result.failure(NativeApiException(NativeErrorKind.SIGN, "406", "签名失效"))
        }
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: return Result.failure(
                NativeApiException(NativeErrorKind.API, status.toString(), "响应不是 JSON"))
        val code = root.optInt("code", 0)
        // im 类接口成功码形态未知（可能 code=200 或只给 success=true）：
        // 显式 success=true 即认成功，无 success 字段时 code 0/200 都认，
        // 免得私信截到了却被判接口错误丢弃。
        val success = root.optBoolean("success", code == 0 || code == 200)
        if (!success || (!root.has("success") && code != 0 && code != 200)) {
            val msg = root.optString("msg", root.optString("message", "接口错误"))
            val kind = when (code) {
                461, 471 -> NativeErrorKind.CAPTCHA
                406 -> NativeErrorKind.SIGN
                -100, -104, 401 -> NativeErrorKind.LOGIN
                else -> NativeErrorKind.API
            }
            return Result.failure(NativeApiException(kind, code.toString(), msg))
        }
        return Result.success(root)
    }

    companion object {
        // 文档起始 hook 官方 XHR/fetch 响应：/api/sns/ 响应全文回传原生。
        private const val HOOK_JS = """
(function(){
  try{
    if(window.__rudaHooked) return 'hooked';
    window.__rudaHooked=1;
    try{
      if(location.hostname.indexOf('creator.')===0){
        var mv=document.querySelector('meta[name=viewport]');
        if(!mv){mv=document.createElement('meta');mv.name='viewport';
          (document.head||document.documentElement).appendChild(mv);}
        mv.setAttribute('content','width=1280');
      }
    }catch(e){}
    function pathOf(u){try{return new URL(u,location.href).pathname;}catch(e){return String(u||'');}}
    function report(url,reqBody,status,text){
      try{
        var p=pathOf(url);
        // 市集接口未必在 /api/sns/ 下（可能 /api/store 等）：电商类
        // 路径全文回传，其余非 sns 接口只记路径供诊断发现真实接口。
        // 私信在 /api/im/web/v3/chats 等 im 路径下（真机 paths 实测），
        // 旧版只记路径不回正文，私信永远截不到；im/消息/通知类一并
        // 全文回传，emoji/redmoji/未读计数等噪声仍只记路径防挤缓冲。
        var commerce=/(mall|goods|shop|store|commerce|trade|market|sku|product)/i.test(p);
        var msgNoise=/(emoji|redmoji|get_unread|users\/following)/i.test(p);
        var messaging=!msgNoise&&
          /(^\/api\/im\/|notification|\/you\/|chat|message|inbox|conversation)/i.test(p);
        // 创作中心删笔记在 galaxy 域（note/delete），不在 sns 下，
        // 不放行全文就永远截不到删除确认，只剩 DOM 猜测。
        var noteDelete=p.indexOf('\/api\/galaxy\/')===0&&/delete/.test(p);
        // im 接口未必挂在 www 的 /api/ 下（可能独立 im 域名、
        // 路径只有 /im/web/v3/chats）：messaging/commerce 命中就
        // 全文回传，不再被 /api/ 前缀一刀切掉——私信 paths 里
        // 看得见却永远没正文就是这个坑。
        if(p.indexOf('/api/')!==0&&!commerce&&!messaging&&!noteDelete) return;
        if(p.indexOf('/api/sns/')!==0&&!commerce&&!messaging&&!noteDelete){
          RudaSignBridge.onApiPath(p);
          return;
        }
        RudaSignBridge.onCapture(p,String(url),
          (typeof reqBody==='string'?reqBody:''),status||0,String(text||''));
      }catch(e){}
    }
    var XO=XMLHttpRequest.prototype.open, XS=XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.open=function(m,u){
      this.__bUrl=u;
      return XO.apply(this,arguments);
    };
    XMLHttpRequest.prototype.send=function(b){
      var self=this;
      try{
        self.addEventListener('load',function(){
          // responseType=json/arraybuffer 时读 responseText 直接抛
          // InvalidStateError，旧版在 report 调用前就死了，连路径
          // 都不报；按 responseType 取正文，取不到也报路径+状态。
          var t='';
          try{
            if(!self.responseType||self.responseType==='text') t=self.responseText||'';
            else if(self.responseType==='json') t=JSON.stringify(self.response||'');
            else if(self.response) t=String(self.response);
          }catch(e){}
          report(self.__bUrl,b,self.status,t);
        });
      }catch(e){}
      return XS.apply(this,arguments);
    };
    if(window.fetch){
      var OF=window.fetch;
      window.fetch=function(input,init){
        var url=(typeof input==='string')?input:(input&&input.url);
        var reqBody=init&&init.body;
        var pr=OF.apply(this,arguments);
        try{
          pr.then(function(r){
            try{
              r.clone().text().then(function(t){report(url,reqBody,r.status,t);});
            }catch(e){}
          });
        }catch(e){}
        return pr;
      };
    }
  }catch(e){}
  return 'hooked';
})()
"""
    }
}


// edith 接口封装（数据劫持版）：全部等官方页面自己发请求后截获响应。
// 发现流=滚动/点频道触发官方 homefeed；详情/评论=导航官方详情页截获
// feed 与 comment/page；点赞收藏=页内点官方按钮。原生不发任何请求。
class RudaNativeApi(private val bridge: SignBridge) {
    private var lastWriteAt = 0L
    private var firstFeedServed = false
    // 预加载避让：记录最近一次用户触发的劫持调用，预加载队列在
    // 用户刚操作过/桥上有 waiter 在途时让路，不抢桥不串页。
    private var lastUserCallAt = 0L
    private var preloadCalling = false
    private var preloadStarted = false
    // 用户操作代次：每次真用户调用递增。预加载/旧页面发起的异步
    // 状态机（关注/同城探针、主页 tab 导航、市集找入口）捕获起始
    // 代次，代次变了立即中止，不再导航抢桥——只取消 waiter 拦不住
    // 这类 postDelayed 状态机，主页停留过久进笔记评论卡「获取中」
    // 正是它们在详情页反复 freshNavigate 把桥带走。
    private var userEpoch = 0
    // 预加载队列中止标记：用户一操作整队停下（在途步的回调/看门狗
    // 到达时收尾），回首页后由原生层重新触发 preloadAll 续跑，
    // 各步自查缓存新鲜度，已新鲜的直接跳过。
    private var preloadAborted = false

    private fun markUserCall() {
        if (preloadCalling) return
        lastUserCallAt = System.currentTimeMillis()
        userEpoch++
        preloadAborted = true
        bridge.cancelWaitersExcept(listOf(
            "/feed", "comment/page", "comment/sub/page",
            "comment/post", "publish", "note/delete"
        ))
    }

    // 登录后重置：首屏/预加载标记清零（游客期跑过的预加载不算数），
    // 桥整页以登录态重载；预加载由原生层显示效应重新触发。
    fun resetForLogin() {
        firstFeedServed = false
        preloadStarted = false
        preloadAborted = false
        userEpoch++
        bridge.resetForLogin()
    }

    // 退闸门前验证：user/me guest=false 才放行（见 SignBridge）。
    fun verifyLoginSession(onDone: (Boolean, String) -> Unit) {
        bridge.verifyLoginSession(onDone)
    }

    // 全局预加载：打开后后台串行预劫持各页数据进缓存，进页秒出。
    // 推荐流只在无缓存时预载（守「禁止自动刷新」：有缓存不后台换新）；
    // 关注/同城/消息/主页三 tab/热搜按各自缓存新鲜度跳过已新鲜的。
    // 每步等桥空闲（无用户 waiter、用户 4 秒内没操作、调用方判定
    // 处于首页无详情）才跑，久等不到就跳过该步，不与用户抢桥。
    fun preloadAll(context: Context, isIdle: () -> Boolean) {
        if (preloadStarted) return
        preloadStarted = true
        preloadAborted = false
        val app = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        fun feedStep(
            name: String, key: String, onlyIfEmpty: Boolean,
            call: ((Result<FeedPage>) -> Unit) -> Unit
        ): Pair<String, ((Boolean) -> Unit) -> Unit> = name to { done ->
            val cached = FeedCache.load(app, key)
            val fresh = cached != null &&
                (onlyIfEmpty || !FeedCache.isStale(app, key))
            if (fresh) {
                done(true)
            } else {
                call { result ->
                    result.onSuccess { page ->
                        if (page.notes.isNotEmpty()) {
                            FeedCache.save(app, key, page.notes, page.cursorScore)
                        }
                    }
                    done(result.isSuccess)
                }
            }
        }
        fun messageStep(kind: String): Pair<String, ((Boolean) -> Unit) -> Unit> =
            ("消息" + kind) to { done ->
                if (!PageCache.isMessagesStale(app, kind)) {
                    done(true)
                } else {
                    messageList(kind) { result ->
                        result.onSuccess { PageCache.saveMessages(app, kind, it) }
                        done(result.isSuccess)
                    }
                }
            }
        fun profileStep(tab: String): Pair<String, ((Boolean) -> Unit) -> Unit> =
            ("主页" + tab) to { done ->
                val uid = bridge.cachedUserId
                val profileFresh = uid.isNotBlank() &&
                    !PageCache.isProfileStale(app, uid) &&
                    !PageCache.loadProfile(app, uid)?.user?.avatar.isNullOrBlank()
                val notesFresh = uid.isNotBlank() &&
                    !FeedCache.isStale(app, PageCache.profileNotesKey(uid, tab))
                if (profileFresh && notesFresh) {
                    done(true)
                } else {
                    loadProfile("", tab, false) { result ->
                        result.onSuccess { (info, page) ->
                            PageCache.saveProfile(app, info)
                            val id = info.user.id.ifBlank { bridge.cachedUserId }
                            if (id.isNotBlank() && page.notes.isNotEmpty()) {
                                FeedCache.save(
                                    app, PageCache.profileNotesKey(id, tab),
                                    page.notes, page.cursorScore
                                )
                            }
                        }
                        done(result.isSuccess)
                    }
                }
            }
        // 顺序：消息步排在关注/同城前面——同城常久等/跳过，排前面
        // 会把通知/私信预加载堵在后面，用户进消息页还是干等截获。
        val steps = listOf(
            feedStep("推荐", "homefeed_recommend", onlyIfEmpty = true) { cb ->
                homeFeed("homefeed_recommend", "", 0, true, cb)
            },
            messageStep("notification"),
            messageStep("chat"),
            profileStep("notes"),
            feedStep("关注", "feed_follow", onlyIfEmpty = false) { cb ->
                followFeed(true, cb)
            },
            feedStep("同城", "feed_nearby", onlyIfEmpty = false) { cb ->
                nearbyFeed(true, cb)
            },
            profileStep("collect"),
            profileStep("liked"),
            "热搜" to { done: (Boolean) -> Unit ->
                if (!PageCache.isHotWordsStale(app)) {
                    done(true)
                } else {
                    hotWords { result ->
                        result.onSuccess { PageCache.saveHotWords(app, it) }
                        done(result.isSuccess)
                    }
                }
            }
        )
        // 中止后空闲续跑：首页首载/刷新同样算用户抢占，若只等回
        // 首页效应重触发，停在首页时预加载永远续不上。20 秒后仍
        // 空闲（首页无详情）就重新排队，各步自查新鲜度跳过已新鲜。
        fun scheduleResume() {
            handler.postDelayed({
                if (!preloadStarted && isIdle()) preloadAll(context, isIdle)
            }, 20_000L)
        }
        fun runStep(index: Int, waits: Int) {
            if (preloadAborted) {
                // 用户已抢占桥：整队停下并释放运行标记，空闲后
                // 自动续跑（新鲜步跳过），回首页效应也会重触发。
                preloadStarted = false
                AppLog.i("NativeFeed", "预加载中止 用户抢占")
                scheduleResume()
                return
            }
            if (index >= steps.size) {
                preloadStarted = false
                bridge.reportStage("预加载完成")
                return
            }
            val idle = isIdle() && !bridge.hasActiveWaiters() &&
                System.currentTimeMillis() - lastUserCallAt > 4_000L
            if (!idle) {
                if (waits >= 40) {
                    // 跳过只记日志不写诊断行：旧版 reportStage 把
                    // 「预加载跳过 同城」顶进消息页错误文案，用户以为
                    // 是同城连累了消息；跳过本身不影响后续步。
                    AppLog.i("NativeFeed", "预加载跳过 " + steps[index].first)
                    runStep(index + 1, 0)
                } else {
                    handler.postDelayed({ runStep(index, waits + 1) }, 2_500L)
                }
                return
            }
            val (name, step) = steps[index]
            bridge.reportStage("预加载 " + name)
            var finished = false
            fun finish(ok: Boolean) {
                if (finished) return
                finished = true
                if (preloadAborted) {
                    preloadStarted = false
                    AppLog.i("NativeFeed", "预加载中止 用户抢占 步=" + name)
                    scheduleResume()
                    return
                }
                bridge.reportStage(
                    "预加载 " + name + if (ok) " 完成" else " 未截获"
                )
                handler.postDelayed({ runStep(index + 1, 0) }, 800L)
            }
            // 看门狗：单步劫持卡死不堵整队，迟到结果仍会落缓存。
            handler.postDelayed({ finish(false) }, 45_000L)
            preloadCalling = true
            try {
                step { ok -> finish(ok) }
            } catch (e: Exception) {
                finish(false)
            } finally {
                preloadCalling = false
            }
        }
        handler.postDelayed({ runStep(0, 0) }, 2_000L)
    }

    fun homeFeed(
        category: String,
        cursorScore: String,
        noteIndex: Int,
        refresh: Boolean,
        onDone: (Result<FeedPage>) -> Unit
    ) {
        markUserCall()
        val label = CHANNEL_LABELS[category] ?: "推荐"
        fun parseItems(items: JSONArray, source: String): List<RudaNote> {
            val notes = ArrayList<RudaNote>()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                parseNote(item)?.let { notes.add(it) }
            }
            bridge.reportStage("解析 " + source + " items原始=" + items.length() +
                " 解析成功=" + notes.size)
            return notes
        }
        val match: (Capture) -> Boolean = { cap -> !refresh || cap.reqBody.contains(category) ||
            (category == "homefeed_recommend" && !cap.reqBody.contains("homefeed.")) ||
            // 频道 id 猜测不准时：点官方频道后发出的非推荐/关注/同城
            // homefeed 请求即认，频道以官方页点击为准。
            (category.startsWith("homefeed.") && cap.reqBody.contains("homefeed.") &&
                !cap.reqBody.contains("homefeed_recommend") &&
                !cap.reqBody.contains("homefeed_follow") &&
                !cap.reqBody.contains("homefeed_nearby")) }
        fun deliver(result: Result<JSONObject>) {
            onDone(result.map { root ->
                val data = root.optJSONObject("data") ?: JSONObject()
                val items = data.optJSONArray("items") ?: data.optJSONArray("notes")
                    ?: root.optJSONArray("items") ?: JSONArray()
                val notes = parseItems(items, "homefeed")
                if (notes.isNotEmpty()) firstFeedServed = true
                val cursor = data.optString("cursor_score")
                    .ifBlank { data.optString("cursor") }
                FeedPage(notes, cursor, notes.isNotEmpty())
            })
        }
        fun awaitOfficial(round: Int = 0) {
            var attempt = 0
            bridge.awaitCapture(
                path = "/api/sns/web/v1/homefeed",
                match = match,
                retrigger = true,
                trigger = {
                    attempt++
                    // 不 reload：会打断在途的官方 homefeed（真机截获本就慢）。
                    // 点频道与滚动交替：桥页刚重载时首点常打在空白页，
                    // 只点一次后干等滚动救不回来（登录后重置即此景）。
                    when {
                        bridge.pageTag != "explore" -> bridge.reload()
                        refresh && attempt in intArrayOf(1, 4, 7, 10) ->
                            clickChannel(label, "/explore")
                        else -> scrollBottom()
                    }
                }
            ) { result ->
                val err = result.exceptionOrNull() as? NativeApiException
                if (result.isFailure && round == 0 &&
                    err?.kind == NativeErrorKind.TIMEOUT
                ) {
                    // 超时自愈一轮：整页以当前 cookie 重载 explore 再等，
                    // 治桥页停在游客登录框/旧会话时点什么都不发请求。
                    bridge.reportStage("homefeed 超时，重载 explore 再劫持一次")
                    bridge.freshNavigate(
                        "https://www.xiaohongshu.com/explore", "explore")
                    Handler(Looper.getMainLooper()).postDelayed(
                        { awaitOfficial(1) }, 1_500L)
                } else {
                    deliver(result)
                }
            }
        }
        if (refresh && bridge.pageTag == "explore" && !firstFeedServed) {
            // 首屏优先吃已缓冲 homefeed（页面加载时官方已发），其次 SSR 直出。
            bridge.consumeBuffered("/api/sns/web/v1/homefeed", match) { buffered ->
                if (buffered != null && buffered.isSuccess) {
                    deliver(buffered)
                } else if (buffered != null) {
                    awaitOfficial()
                } else {
                    bridge.readInitialFeed { obj ->
                        val notes = obj?.optJSONArray("items")?.let { parseItems(it, "SSR") }.orEmpty()
                        if (notes.isNotEmpty()) {
                            firstFeedServed = true
                            onDone(Result.success(FeedPage(notes, "", true)))
                        } else awaitOfficial()
                    }
                }
            }
        } else awaitOfficial()
    }

    fun noteDetail(note: RudaNote, onDone: (Result<RudaNote>) -> Unit) {
        markUserCall()
        // 详情正文双路竞速：截获官方 feed 响应，或读 SSR __INITIAL_STATE__
        // 直出（官方详情常不发 feed 请求，只等截获会一直「详情加载中」）。
        var done = false
        val handler = Handler(Looper.getMainLooper())
        fun finish(result: Result<RudaNote>) {
            if (done) return
            done = true
            onDone(result)
        }
        fun merge(parsed: RudaNote): RudaNote = parsed.copy(
            xsecToken = parsed.xsecToken.ifBlank { note.xsecToken },
            title = parsed.title.ifBlank { note.title },
            desc = parsed.desc.ifBlank { note.desc },
            coverUrl = parsed.coverUrl.ifBlank { note.coverUrl },
            imageUrls = parsed.imageUrls.ifEmpty { note.imageUrls },
            videoUrl = parsed.videoUrl.ifBlank { note.videoUrl },
            // 作者 id 单独补齐：详情解析常只有昵称无 id，整份替换会
            // 把种子里的作者 id 冲掉，自己笔记判定（删入口）随之失效。
            author = parsed.author.copy(
                id = parsed.author.id.ifBlank { note.author.id },
                name = parsed.author.name.ifBlank { note.author.name },
                avatar = parsed.author.avatar.ifBlank { note.author.avatar }
            ),
            likedCount = parsed.likedCount.ifBlank { note.likedCount },
            collectedCount = parsed.collectedCount.ifBlank { note.collectedCount },
            commentCount = parsed.commentCount.ifBlank { note.commentCount }
        )
        navigateDetail(note)
        bridge.awaitCapture(
            path = "/api/sns/web/v1/feed",
            match = { cap -> cap.reqBody.contains(note.id) || cap.url.contains(note.id) },
            retrigger = false,
            trigger = { navigateDetail(note) },
            pathMatch = { it.endsWith("/feed") || it.contains("/note/") },
            timeoutMs = 20_000L
        ) { result ->
            if (result.isSuccess) {
                val parsed = result.getOrNull()?.let { root ->
                    val data = root.optJSONObject("data") ?: JSONObject()
                    val first = data.optJSONArray("items")?.optJSONObject(0)
                    first?.let { parseNote(it) }
                        ?: data.optJSONObject("note")?.let { parseNoteCard(it, note.xsecToken, note.id) }
                        ?: root.optJSONObject("note")?.let { parseNoteCard(it, note.xsecToken, note.id) }
                        ?: parseNoteCard(data, note.xsecToken, note.id)
                }
                if (parsed != null) finish(Result.success(merge(parsed)))
                // 解析不出正文不判死，等 SSR 路。
            }
            // 截获失败/超时不直接回失败：SSR 轮询还在跑，最终由它兜底判死。
        }
        var polls = 0
        fun pollSsr() {
            if (done) return
            bridge.readInitialDetail(note.id) { obj ->
                if (done) return@readInitialDetail
                val parsed = obj?.optJSONObject("note")
                    ?.let { parseNoteCard(it, note.xsecToken, note.id) }
                if (parsed != null && (parsed.desc.isNotBlank() ||
                        parsed.imageUrls.isNotEmpty() || parsed.title.isNotBlank())) {
                    finish(Result.success(merge(parsed)))
                    return@readInitialDetail
                }
                polls++
                if (polls >= 12) {
                    // 两路都没拿到完整正文：种子完整（信息流进来）用种子
                    // 渲染；种子只有标题（通知进来、无 token）判失败，
                    // UI 给重试+诊断，不再永久「详情加载中」装死。
                    val diag = "详情没截获到 token=" +
                        if (note.xsecToken.isBlank()) "无" else "有" +
                        " paths=[" + bridge.capturedPaths() + "]"
                    bridge.reportStage(diag)
                    if (note.desc.isNotBlank() || note.imageUrls.isNotEmpty() ||
                        note.coverUrl.isNotBlank()
                    ) {
                        finish(Result.success(note))
                    } else {
                        finish(Result.failure(NativeApiException(
                            NativeErrorKind.API, "detail-empty", diag
                        )))
                    }
                } else {
                    handler.postDelayed({ pollSsr() }, 1_500L)
                }
            }
        }
        handler.postDelayed({ pollSsr() }, 800L)
    }

    fun comments(note: RudaNote, cursor: String, onDone: (Result<CommentPage>) -> Unit) {
        markUserCall()
        commentsRound(note, cursor, 0, onDone)
    }

    private fun commentsRound(
        note: RudaNote,
        cursor: String,
        round: Int,
        onDone: (Result<CommentPage>) -> Unit
    ) {
        val handler = Handler(Looper.getMainLooper())
        var done = false
        fun finish(result: Result<CommentPage>) {
            if (done) return
            done = true
            onDone(result)
        }
        // 首屏 SSR 评论竞速：状态树直出就直接渲染，不等
        // comment/page。桥页久置/风控时官方常不发评论请求，
        // 但 SSR 首屏评论还在状态树里（截图 paths 带
        // redcaptcha 即此景）。翻页（cursor 非空）不走 SSR，
        // 状态树只有首屏，拿它冒充下一页会重复。
        if (cursor.isBlank()) {
            var polls = 0
            fun pollSsr() {
                if (done) return
                bridge.readInitialComments(note.id) { obj ->
                    if (done) return@readInitialComments
                    val page = obj?.let { parseCommentPage(it) }
                    if (page != null && page.comments.isNotEmpty()) {
                        bridge.cancelCapture("/api/sns/web/v2/comment/page")
                        bridge.reportStage("评论走 SSR 状态树 条数=" +
                            page.comments.size)
                        finish(Result.success(page))
                        return@readInitialComments
                    }
                    polls++
                    if (polls < 8) {
                        handler.postDelayed({ pollSsr() }, 2_500L)
                    }
                }
            }
            handler.postDelayed({ pollSsr() }, 600L)
        }
        var triggers = 0
        var pulledBack = false
        bridge.awaitCapture(
            path = "/api/sns/web/v2/comment/page",
            match = { cap ->
                (cap.url.contains(note.id) || cap.reqBody.contains(note.id)) &&
                    (cursor.isBlank() || cap.url.contains(cursor) ||
                        cap.url.contains(enc(cursor)) || cap.reqBody.contains(cursor))
            },
            // 评论区在详情页下方懒加载：首屏也要反复触发。
            // 触发轮换：强触发滚评论区/点锚点，与探针核对桥页
            // 真实 URL——pageTag 说 detail 但官方 SPA 已跳走时
            // 探针报 wrong-page，立即 freshNavigate 拉回详情，
            // 不再对着错页面滚动干等满超时。
            retrigger = true,
            trigger = {
                triggers++
                when {
                    bridge.pageTag != "detail:" + note.id ->
                        navigateDetail(note)
                    triggers % 3 == 0 -> bridge.probeDetailPage(note.id) { probe ->
                        if (!done && !pulledBack &&
                            probe.contains("onDetail=false")) {
                            // 只拉回一次：登录/风控重定向时反复重载
                            // 只会加深风控，剩下的交给超时探针报错。
                            pulledBack = true
                            bridge.reportStage("评论探针发现桥不在详情页，拉回重载")
                            bridge.freshNavigate(
                                detailUrl(note), "detail:" + note.id)
                        } else if (!done) {
                            bridge.pokeComments(note.id)
                        }
                    }
                    else -> bridge.pokeComments(note.id)
                }
            },
            pathMatch = { it.contains("comment/page") },
            timeoutMs = if (round == 0) 18_000L else 25_000L
        ) { result ->
            if (done) return@awaitCapture
            val err = result.exceptionOrNull() as? NativeApiException
            if (result.isFailure && err?.kind == NativeErrorKind.TIMEOUT) {
                // 超时先探针实测再决定：SSR 有评论直接交；
                // captcha/登录页把探针结果带进错误信息；
                // 其余整页重载详情再劫持一轮，重载后强触发
                // 点评论锚点+滚到底（pokeComments 内置三轮）。
                bridge.probeDetailPage(note.id) { probe ->
                    if (done) return@probeDetailPage
                    bridge.readInitialComments(note.id) { obj ->
                        if (done) return@readInitialComments
                        val page = if (cursor.isBlank()) {
                            obj?.let { parseCommentPage(it) }
                        } else null
                        when {
                            page != null && page.comments.isNotEmpty() -> {
                                bridge.reportStage("评论超时后走 SSR 条数=" +
                                    page.comments.size + " 探针 " + probe)
                                finish(Result.success(page))
                            }
                            round == 0 -> {
                                bridge.reportStage("评论超时，重载详情再劫持一次 探针 " +
                                    probe)
                                bridge.freshNavigate(
                                    detailUrl(note), "detail:" + note.id)
                                handler.postDelayed({
                                    bridge.pokeComments(note.id)
                                    commentsRound(note, cursor, 1) { finish(it) }
                                }, 1_800L)
                            }
                            else -> finish(Result.failure(NativeApiException(
                                NativeErrorKind.TIMEOUT, "comment-timeout",
                                "评论没截获到 探针 " + probe +
                                    " paths=[" + bridge.capturedPaths() + "]"
                            )))
                        }
                    }
                }
            } else {
                finish(result.map { parseCommentPage(it) })
            }
        }
    }

    fun subComments(
        note: RudaNote,
        rootCommentId: String,
        cursor: String,
        onDone: (Result<CommentPage>) -> Unit
    ) {
        bridge.awaitCapture(
            path = "/api/sns/web/v2/comment/sub/page",
            match = { cap -> cap.url.contains(rootCommentId) || cap.reqBody.contains(rootCommentId) },
            retrigger = true,
            trigger = {
                if (bridge.pageTag != "detail:" + note.id) navigateDetail(note)
                else { scrollToComments(); clickExpand() }
            },
            pathMatch = { it.contains("comment/sub/page") },
            timeoutMs = 30_000L
        ) { result -> onDone(result.map { parseCommentPage(it) }) }
    }

    // ---- 全入口原生化（关注/同城/搜索/市集/消息/主页）----
    // 统一套路：freshNavigate 官方对应页清旧缓冲，官方自己发请求，
    // 截获响应容错解析；截不到读 SSR items 兜底；再不行回失败，
    // UI 给原生空态加重试，不跳网页。

    // 关注/同城流深挖（2026-12-15，用户真机仍解析不出后重做）：
    // 网页版 explore 的频道条是内容分类（推荐/穿搭/美食…，
    // __INITIAL_STATE__.channel.categories），未必有 App 的
    // 关注/发现/同城 tab——旧版盲点 tab 文本，点不到/点错侧边栏
    // 就干等超时，诊断也看不出官方页到底有什么。现先探针实测
    // 官方页的频道表、tab 文本、当前 category 与 feed 条数，再分路：
    // ① 频道表里有对应频道 → explore?channel_id= 直达；
    // ② 有顶部 tab → 点击后验 active 态/截获 category 才吃数据；
    // ③ 都没有 → 逐个试候选 channel_id，要求当前 category 或
    // homefeed 请求 category 回显候选值才认，防推荐流冒充。
    // SSR/DOM 兜底只在路线验证通过后启用；失败错误必带探针结果、
    // 点 tab 结果、实测 category 与精简 paths，截图即可定位。
    private data class ExploreProbe(
        val url: String,
        val categories: List<Pair<String, String>>,
        val current: String,
        val tabs: List<String>,
        val activeTabs: List<String>,
        val feedCount: Int
    ) {
        fun summary(): String =
            "探针url=" + url +
                " categories=[" + categories.take(12)
                    .joinToString(",") { it.first + ":" + it.second } + "]" +
                " current=" + current.ifBlank { "空" } +
                " tabs=[" + tabs.joinToString(",") + "]" +
                " active=[" + activeTabs.joinToString(",") + "]" +
                " feed=" + feedCount
    }

    private fun probeExplore(onDone: (ExploreProbe?) -> Unit) {
        val js = """
(function(){
  try{
    function u(o){return (o&&o.value!==undefined)?o.value:
      ((o&&o._value!==undefined)?o._value:o);}
    var root=window.__INITIAL_STATE__||{};
    var cats=[];
    function addCats(arr){
      arr=u(arr); if(!Array.isArray(arr)) return;
      for(var i=0;i<arr.length;i++){
        var c=u(arr[i]); if(!c||typeof c!=='object') continue;
        var id=c.id||c.category_id||c.categoryId||c.channel_id||'';
        var name=c.name||c.title||c.label||'';
        if(id&&cats.every(function(x){return x.id!==id;}))
          cats.push({id:String(id),name:String(name)});
      }
    }
    try{addCats(root.channel&&root.channel.categories);}catch(e){}
    try{addCats(root.feed&&root.feed.categories);}catch(e){}
    if(!cats.length){
      var seen=[],found=null;
      (function walk(o,d){
        if(found||!o||typeof o!=='object'||d>6||seen.indexOf(o)>=0) return;
        seen.push(o);
        if(Array.isArray(o)){
          var hit=o.some(function(it){it=u(it);
            return it&&typeof it==='object'&&
              String(it.id||it.category_id||'').indexOf('homefeed')===0;});
          if(hit){found=o;return;}
          for(var i=0;i<o.length;i++){walk(o[i],d+1);if(found)return;}
          return;
        }
        for(var k in o){walk(o[k],d+1);if(found)return;}
      })(root,0);
      if(found) addCats(found);
    }
    var current='';
    try{current=new URL(location.href).searchParams.get('channel_id')||'';}catch(e){}
    if(!current){
      var ch=root.channel||{}, fd=root.feed||{};
      current=ch.currentChannelId||ch.current_id||ch.currentId||
        (typeof ch.current==='string'?ch.current:'')||
        fd.channel_id||fd.category||fd.currentCategory||fd.current_category||'';
      current=String(u(current)||'');
    }
    var feedCount=0;
    try{var feeds=u(root.feed&&root.feed.feeds);
      if(Array.isArray(feeds)) feedCount=feeds.length;}catch(e){}
    var wanted={'关注':1,'发现':1,'同城':1,'附近':1};
    var tabs=[],active=[];
    var els=document.querySelectorAll('a,div,span,li,button,[role="tab"]');
    for(var i=0;i<els.length&&tabs.length<12;i++){
      var el=els[i];
      if(el.children.length>1) continue;
      var text=(el.textContent||'').trim();
      if(!wanted[text]) continue;
      var r=el.getBoundingClientRect();
      if(r.width<16||r.width>200||r.height<=0||r.height>90||r.bottom<=0) continue;
      var chain=String(el.className||'')+' '+
        String(el.parentElement&&el.parentElement.className||'');
      var isActive=/(^|[\s_-])(active|selected|current)([\s_-]|$)/i.test(chain)||
        el.getAttribute('aria-selected')==='true';
      tabs.push(text+'@'+Math.round(r.left)+','+Math.round(r.top));
      if(isActive&&active.indexOf(text)<0) active.push(text);
    }
    return JSON.stringify({url:location.pathname+location.search,
      categories:cats,current:current,tabs:tabs,active:active,
      feedCount:feedCount});
  }catch(e){ return ''; }
})()
"""
        bridge.evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            if (obj == null) {
                onDone(null)
                return@evalJs
            }
            val cats = ArrayList<Pair<String, String>>()
            val catArr = obj.optJSONArray("categories")
            if (catArr != null) {
                for (i in 0 until catArr.length()) {
                    val c = catArr.optJSONObject(i) ?: continue
                    cats.add(c.optString("id") to c.optString("name"))
                }
            }
            fun strList(key: String): List<String> {
                val arr = obj.optJSONArray(key) ?: return emptyList()
                return (0 until arr.length()).map { arr.optString(it) }
                    .filter { it.isNotBlank() }
            }
            onDone(ExploreProbe(
                url = obj.optString("url"),
                categories = cats,
                current = obj.optString("current"),
                tabs = strList("tabs"),
                activeTabs = strList("active"),
                feedCount = obj.optInt("feedCount")
            ))
        }
    }

    private fun tabFeed(
        label: String,
        tabLabel: String,
        tag: String,
        keywords: List<String>,
        refresh: Boolean,
        onDone: (Result<FeedPage>) -> Unit
    ) {
        markUserCall()
        // 续翻：桥已停在本流页面，滚动触发官方续页请求即可，
        // match 认关键词或未知 category（排除已知发现频道防串流）。
        if (!refresh && bridge.pageTag == tag) {
            awaitNotes(
                label = label,
                pathMatch = { path ->
                    path.contains("homefeed") ||
                        keywords.any { path.contains(it) }
                },
                match = { cap ->
                    val cat = extractFeedCategory(cap.reqBody)
                    keywords.any { cap.path.contains(it) || cap.reqBody.contains(it) } ||
                        (cat.isNotBlank() && cat !in DISCOVER_CATEGORIES)
                },
                trigger = { scrollBottom() },
                timeoutMs = 18_000L,
                expectTag = tag,
                retriggerMs = 2_200L,
                allowSsr = false,
                onDone = onDone
            )
            return
        }
        val handler = Handler(Looper.getMainLooper())
        val tabNames = tabLabel.split("|")
        var finished = false
        // 起始用户代次：代次变了（用户进详情/切页抢占桥）本状态机
        // 立即中止并回失败，不再 freshNavigate/点 tab 把桥从详情带走。
        val epochAtStart = userEpoch
        fun checkAborted(): Boolean {
            if (finished) return true
            if (userEpoch != epochAtStart) {
                finished = true
                onDone(Result.failure(NativeApiException(
                    NativeErrorKind.API, "preempted", "已被用户操作抢占"
                )))
                return true
            }
            return false
        }
        var probeSummary = "探针未回"
        var lastClick = "未点"
        var route = "未定"
        var candidateLog = ""
        var lastEchoed = false
        fun finish(result: Result<FeedPage>) {
            if (checkAborted()) return
            finished = true
            onDone(result)
        }
        fun fail(reason: String) {
            finish(Result.failure(NativeApiException(
                NativeErrorKind.API, label + "-empty",
                reason + " 路线=" + route + " 点tab=" + lastClick +
                    " " + probeSummary +
                    " 实测category=[" + bridge.recentHomefeedCategories() + "]" +
                    (if (candidateLog.isNotBlank()) " 候选[" + candidateLog + "]" else "") +
                    " paths=[" + bridge.capturedPaths() + "]"
            )))
        }
        fun succeed(notes: List<RudaNote>, source: String) {
            bridge.reportStage("解析 " + label + " " + source + "成功=" + notes.size +
                " 路线=" + route + " paths=[" + bridge.capturedPaths() + "]")
            finish(Result.success(FeedPage(notes, "more", true)))
        }
        fun captureNotes(categoryExact: String): List<RudaNote> {
            val obj = bridge.peekCaptureJson { cap ->
                if (!cap.path.contains("homefeed") &&
                    keywords.none { cap.path.contains(it) }
                ) {
                    false
                } else if (categoryExact.isNotBlank()) {
                    extractFeedCategory(cap.reqBody) == categoryExact ||
                        cap.reqBody.contains(categoryExact)
                } else {
                    val cat = extractFeedCategory(cap.reqBody)
                    keywords.any { cap.path.contains(it) || cap.reqBody.contains(it) } ||
                        (cat.isNotBlank() && cat !in DISCOVER_CATEGORIES)
                }
            } ?: return emptyList()
            return parseNotesDeep(obj)
        }
        // 路线验证通过后收集数据：截获 ∥ SSR feed ∥ DOM 刮卡轮询，
        // 中途滚动逼官方发 homefeed（category 回显也靠它）。
        // requireEcho 时当前 category 必须回显目标值才吃 SSR/DOM，
        // 当前是已知发现频道一律不吃（推荐流冒充防线）。
        fun collect(
            categoryExact: String,
            domAllowed: Boolean,
            requireEcho: Boolean,
            verifyTab: String,
            onExhaust: () -> Unit
        ) {
            val delays = listOf(0L, 800L, 1_600L, 2_600L)
            fun step(index: Int) {
                if (checkAborted()) return
                if (index >= delays.size) {
                    // 定向 SSR/DOM 最后一搏（DOM 仅验证通过时）。
                    tabFeedFallback(label, keywords, domAllowed && lastEchoed) { notes ->
                        if (notes.isNotEmpty()) succeed(notes, "兜底")
                        else onExhaust()
                    }
                    return
                }
                if (index >= 1) scrollBottom()
                handler.postDelayed({
                    if (checkAborted()) return@postDelayed
                    val captured = captureNotes(categoryExact)
                    if (captured.isNotEmpty()) {
                        succeed(captured, "截获")
                        return@postDelayed
                    }
                    probeExplore { probe ->
                        if (checkAborted()) return@probeExplore
                        if (probe != null) probeSummary = probe.summary()
                        val cur = probe?.current.orEmpty()
                        val echoed = when {
                            verifyTab.isNotBlank() ->
                                probe?.activeTabs?.any { it in tabNames } == true
                            cur == categoryExact && categoryExact.isNotBlank() -> true
                            cur.isNotBlank() && cur in DISCOVER_CATEGORIES -> false
                            requireEcho -> bridge.recentHomefeedCategories()
                                .split(",").contains(categoryExact)
                            else -> true
                        }
                        lastEchoed = echoed
                        if (!echoed) {
                            step(index + 1)
                            return@probeExplore
                        }
                        bridge.readInitialItems("/explore") { obj ->
                            if (checkAborted()) return@readInitialItems
                            val ssrNotes = obj?.optJSONArray("items")?.let { arr ->
                                val list = ArrayList<RudaNote>()
                                for (i in 0 until arr.length()) {
                                    arr.optJSONObject(i)?.let {
                                        parseNote(it)?.let { n -> list.add(n) }
                                    }
                                }
                                list
                            }.orEmpty()
                            if (ssrNotes.isNotEmpty()) {
                                succeed(ssrNotes, "SSR")
                            } else if (domAllowed) {
                                readDomNotes { domNotes ->
                                    if (domNotes.isNotEmpty()) {
                                        succeed(domNotes, "DOM刮卡")
                                    } else {
                                        step(index + 1)
                                    }
                                }
                            } else {
                                step(index + 1)
                            }
                        }
                    }
                }, delays[index] + if (index == 0) 0L else 700L)
            }
            step(0)
        }
        fun candidatesFor(): List<String> = if (label == "follow") {
            listOf(
                "homefeed_follow", "homefeed.follow",
                "homefeed_following", "homefeed.follow_v3"
            )
        } else {
            listOf(
                "homefeed_nearby", "homefeed.nearby", "homefeed_city",
                "homefeed.city_v3", "homefeed_local"
            )
        }
        fun tryCandidates(candidates: List<String>, index: Int) {
            if (checkAborted()) return
            if (index >= candidates.size) {
                fail("网页版无此tab/频道，候选category均未回显")
                return
            }
            val cand = candidates[index]
            route = "候选channel:" + cand
            bridge.freshNavigate(
                "https://www.xiaohongshu.com/explore?channel_id=" + enc(cand), tag
            )
            handler.postDelayed({
                if (checkAborted()) return@postDelayed
                scrollBottom()
                handler.postDelayed({
                    if (checkAborted()) return@postDelayed
                    val captured = captureNotes(cand)
                    if (captured.isNotEmpty()) {
                        succeed(captured, "截获")
                        return@postDelayed
                    }
                    probeExplore { probe ->
                        if (checkAborted()) return@probeExplore
                        if (probe != null) probeSummary = probe.summary()
                        val echoed = probe?.current == cand ||
                            bridge.recentHomefeedCategories().split(",").contains(cand)
                        candidateLog += cand + "->current=" +
                            (probe?.current?.ifBlank { "空" } ?: "探针空") + ";"
                        bridge.reportStage("候选 " + cand + " echoed=" + echoed +
                            " " + probeSummary)
                        if (echoed) {
                            collect(cand, domAllowed = true, requireEcho = false,
                                verifyTab = "") {
                                fail("候选category已回显但无数据")
                            }
                        } else {
                            tryCandidates(candidates, index + 1)
                        }
                    }
                }, 1_300L)
            }, 1_600L)
        }
        fun tryTab() {
            route = "点tab"
            clickChannel(tabLabel, "/explore") { result ->
                if (checkAborted()) return@clickChannel
                lastClick = result
                if (result.startsWith("clicked") || result.startsWith("already")) {
                    handler.postDelayed({
                        collect("", domAllowed = true, requireEcho = false,
                            verifyTab = tabLabel) {
                            // tab 点了但 active/截获都没验证到：转候选路线。
                            tryCandidates(candidatesFor(), 0)
                        }
                    }, 700L)
                } else {
                    tryCandidates(candidatesFor(), 0)
                }
            }
        }
        fun probePhase(left: Int) {
            if (checkAborted()) return
            probeExplore { probe ->
                if (checkAborted()) return@probeExplore
                if (probe != null) probeSummary = probe.summary()
                val ready = probe != null && (probe.categories.isNotEmpty() ||
                    probe.tabs.isNotEmpty() || probe.feedCount > 0)
                if (!ready && left > 0) {
                    handler.postDelayed({ probePhase(left - 1) }, 800L)
                    return@probeExplore
                }
                bridge.reportStage("探针 " + label + " " + probeSummary)
                val cat = probe?.categories?.firstOrNull { (id, name) ->
                    name in tabNames || keywords.any { id.contains(it) }
                }
                when {
                    cat != null -> {
                        route = "频道:" + cat.first + "(" + cat.second + ")"
                        bridge.freshNavigate(
                            "https://www.xiaohongshu.com/explore?channel_id=" +
                                enc(cat.first),
                            tag
                        )
                        handler.postDelayed({
                            collect(cat.first, domAllowed = true,
                                requireEcho = true, verifyTab = "") {
                                fail("官方频道页无数据或category未回显")
                            }
                        }, 900L)
                    }
                    probe?.tabs?.any { t -> tabNames.any { t.startsWith(it) } } == true ->
                        tryTab()
                    else -> tryCandidates(candidatesFor(), 0)
                }
            }
        }
        bridge.freshNavigate("https://www.xiaohongshu.com/explore", tag)
        handler.postDelayed({ probePhase(5) }, 700L)
    }

    // 关注/同城兜底：先定向 SSR（状态树里 follow/city 类键下的
    // note_card items，不吃通用首屏防发现流冒充），再 DOM 刮卡
    // （仅 tab 真点中/已选中时，页面内容才是该流）。
    private fun tabFeedFallback(
        label: String,
        keywords: List<String>,
        tabClicked: Boolean,
        onDone: (List<RudaNote>) -> Unit
    ) {
        readSsrTabNotes(keywords) { ssrNotes ->
            if (ssrNotes.isNotEmpty()) {
                bridge.reportStage("解析 " + label + " 定向SSR成功=" + ssrNotes.size)
                onDone(ssrNotes)
            } else if (tabClicked) {
                readDomNotes { domNotes ->
                    if (domNotes.isNotEmpty()) {
                        bridge.reportStage("解析 " + label + " DOM刮卡成功=" + domNotes.size)
                    }
                    onDone(domNotes)
                }
            } else {
                onDone(emptyList())
            }
        }
    }

    // 定向 SSR：深搜 __INITIAL_STATE__，只认键名含 follow/city 等
    // 关键词的数组里的 note_card items。
    private fun readSsrTabNotes(
        keywords: List<String>,
        onDone: (List<RudaNote>) -> Unit
    ) {
        val pattern = keywords.joinToString("|") { Regex.escape(it) }
        val js = """
(function(){
  try{
    var root=window.__INITIAL_STATE__;
    if(!root) return '';
    var keyRe=new RegExp(${JSONObject.quote(pattern)},'i');
    var seen=[],found=null;
    function isNoteArr(a){
      for(var i=0;i<a.length;i++){
        var it=a[i];
        if(it&&typeof it==='object'&&(it.note_card||it.note)) return true;
      }
      return false;
    }
    function walk(o,d){
      if(found||!o||typeof o!=='object'||d>9||seen.indexOf(o)>=0) return;
      seen.push(o);
      if(Array.isArray(o)){
        for(var i=0;i<o.length;i++){ walk(o[i],d+1); if(found) return; }
        return;
      }
      for(var k in o){
        var v=o[k];
        if(Array.isArray(v)&&v.length&&keyRe.test(k)&&isNoteArr(v)){ found=v; return; }
        walk(v,d+1);
        if(found) return;
      }
    }
    walk(root,0);
    return found?JSON.stringify({items:found}):'';
  }catch(e){ return ''; }
})()
"""
        bridge.evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            val notes = obj?.optJSONArray("items")?.let { arr ->
                val list = ArrayList<RudaNote>()
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { parseNote(it)?.let { n -> list.add(n) } }
                }
                list
            }.orEmpty()
            onDone(notes)
        }
    }

    // DOM 刮笔记卡：官方页已渲染的 /explore/<id> 锚点 + 封面图 +
    // 卡片文本标题，不依赖接口路径与响应结构。
    private fun readDomNotes(onDone: (List<RudaNote>) -> Unit) {
        val js = """
(function(){
  try{
    if(location.pathname.indexOf('/explore')!==0) return '';
    var anchors=document.querySelectorAll('a[href*="/explore/"]');
    var items=[],seen={};
    for(var i=0;i<anchors.length&&items.length<40;i++){
      var a=anchors[i];
      var m=(a.getAttribute('href')||'').match(/\/explore\/([0-9a-fA-F]{16,})/);
      if(!m||seen[m[1]]) continue;
      var card=a;
      for(var up=0;up<4&&card.parentElement;up++){
        if(card.querySelector&&card.querySelector('img')) break;
        card=card.parentElement;
      }
      var imgs=card.querySelectorAll?card.querySelectorAll('img'):[];
      var cover='';
      for(var j=0;j<imgs.length;j++){
        var cls=String(imgs[j].className||'');
        if(/avatar|icon|emoji|logo|badge/i.test(cls)) continue;
        var r=imgs[j].getBoundingClientRect();
        if(r.width<60) continue;
        cover=imgs[j].currentSrc||imgs[j].src||'';
        if(cover) break;
      }
      if(!cover) continue;
      var token='';
      try{ token=new URL(a.href).searchParams.get('xsec_token')||''; }catch(e){}
      var title='';
      var titleEl=card.querySelector?
        card.querySelector('[class*="title"],[class*="desc"]'):null;
      if(titleEl) title=(titleEl.textContent||'').trim();
      seen[m[1]]=1;
      items.push({id:m[1],xsec_token:token,note_card:{
        display_title:title,cover:{url_default:cover},user:{}}});
    }
    return items.length?JSON.stringify({items:items}):'';
  }catch(e){ return ''; }
})()
"""
        bridge.evalJs(js) { text ->
            val obj = if (text.isBlank()) null
                else runCatching { JSONObject(text) }.getOrNull()
            val notes = obj?.optJSONArray("items")?.let { arr ->
                val list = ArrayList<RudaNote>()
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { parseNote(it)?.let { n -> list.add(n) } }
                }
                list
            }.orEmpty()
            onDone(notes)
        }
    }

    fun followFeed(refresh: Boolean, onDone: (Result<FeedPage>) -> Unit) =
        tabFeed(
            "follow", "关注", "explore-follow",
            listOf("follow", "following"), refresh, onDone
        )

    // 同城流：网页版依赖定位，桥已开 geolocation 并放行 prompt，
    // 系统定位权限由原生层切入同城时申请（MainActivity）；
    // 官方 tab 可能叫同城也可能叫附近，两个标签都试。
    fun nearbyFeed(refresh: Boolean, onDone: (Result<FeedPage>) -> Unit) =
        tabFeed(
            "nearby", "同城|附近", "explore-nearby",
            listOf(
                "nearby", "near_feed", "local", "city",
                "same_city", "city_feed", "tongcheng"
            ), refresh, onDone
        )

    // 搜索结果：导航官方搜索结果页，截获 search/notes 响应；
    // 结果结构与 homefeed 同为 items 加 note_card，复用笔记解析。
    // 间歇失败根因（真机时好时坏）：旧 pathMatch 认所有含 search
    // 的接口，联想/热搜/筛选响应先到就被当结果吃掉，解析为空
    // 立刻判死，真正的 search/notes 还在路上；且触发只有滚动，
    // 页面偶发没发请求（重定向/加载慢）时永不重导航。现只认
    // search/notes、expectTag 钉本词页面、只吃本轮开始后的截获，
    // 刷新失败自动重导航重试一次，探针报每轮结果。
    fun searchNotes(keyword: String, refresh: Boolean, onDone: (Result<FeedPage>) -> Unit) {
        markUserCall()
        val kw = keyword.trim()
        val handler = Handler(Looper.getMainLooper())
        var attempt = 0
        fun run() {
            attempt++
            val startedAt = System.currentTimeMillis()
            if (refresh || attempt > 1) bridge.freshNavigate(
                "https://www.xiaohongshu.com/search_result?keyword=" + enc(kw) +
                    "&source=web_search_result_notes",
                "search:" + kw
            )
            bridge.reportStage("搜索 开始 kw=" + kw.take(20) +
                " attempt=" + attempt + " refresh=" + refresh)
            awaitNotes(
                label = "search",
                pathMatch = { it.contains("search/notes") },
                match = { cap -> cap.at >= startedAt - 500L },
                trigger = { scrollBottom() },
                timeoutMs = 20_000L,
                expectTag = if (refresh || attempt > 1) "search:" + kw else "",
                ssrUrlPart = "search_result"
            ) { result ->
                if (result.isSuccess || attempt >= 2 || !refresh) {
                    if (result.isFailure) {
                        bridge.reportStage("搜索 失败 kw=" + kw.take(20) +
                            " attempt=" + attempt + " err=" +
                            (result.exceptionOrNull()?.message ?: "") +
                            " paths=[" + bridge.capturedPaths() + "]")
                    }
                    onDone(result)
                } else {
                    bridge.reportStage("搜索 首轮失败重试 kw=" + kw.take(20) +
                        " err=" + (result.exceptionOrNull()?.message ?: "") +
                        " paths=[" + bridge.capturedPaths() + "]")
                    bridge.cancelCapture("/api/sns/search")
                    handler.postDelayed({ run() }, 800L)
                }
            }
        }
        run()
    }

    // 热搜词三路竞速：接口截获 ∥ DOM 下拉刮取 ∥ SSR 状态树。
    // 旧版只等接口：clickSearchBox 点的是 search 容器 div 不是 input，
    // focus 不进输入框 trending 请求不发；且响应结构 queries[].title
    // 旧 parseHotWords 不认，截到了也解析为空。现触发改真 focus
    // input，解析认 queries/title，接口没截到还能刮已渲染的下拉。
    fun hotWords(onDone: (Result<List<String>>) -> Unit) {
        markUserCall()
        bridge.cancelCapture("/api/sns/web/v1/search/trending")
        bridge.freshNavigate("https://www.xiaohongshu.com/explore", "explore-hot")
        var done = false
        fun finish(result: Result<List<String>>) {
            if (done) return
            done = true
            bridge.cancelCapture("/api/sns/web/v1/search/trending")
            onDone(result)
        }
        fun finishWords(words: List<String>, source: String) {
            if (words.isEmpty()) return
            bridge.reportStage("热搜 " + source + "命中 成功=" + words.size +
                " paths=[" + bridge.capturedPaths() + "]")
            finish(Result.success(words))
        }
        // DOM/SSR 轮询：下拉渲染或状态树就绪后先到先用。
        val handler = Handler(Looper.getMainLooper())
        listOf(1_200L, 2_500L, 4_500L, 7_500L, 12_000L, 17_000L).forEach { delay ->
            handler.postDelayed({
                if (done) return@postDelayed
                readHotWordsFromPage { words -> finishWords(words, "DOM/SSR") }
            }, delay)
        }
        var attempt = 0
        bridge.awaitCapture(
            path = "/api/sns/web/v1/search/trending",
            match = { true },
            retrigger = true,
            trigger = {
                attempt++
                // 前两脚真点击+focus 逼发 trending；之后只 focus 不点击，
                // 反复点击会把已打开的热搜下拉关掉。
                clickSearchBox(click = attempt <= 2)
            },
            pathMatch = {
                it.contains("trending") || it.contains("hot") ||
                    it.contains("search_box") || it.contains("searchbox") ||
                    (it.contains("search") && !it.contains("search/notes") &&
                        !it.contains("search/users") && !it.contains("search_result"))
            },
            timeoutMs = 20_000L,
            expectTag = "explore-hot",
            retriggerMs = 2_500L
        ) { result ->
            val words = result.getOrNull()?.let { parseHotWords(it) }.orEmpty()
            if (words.isNotEmpty()) {
                finishWords(words, "接口")
            } else if (!done) {
                // 截到但解析空/接口超时：再刮一次 DOM，还没有才判死，
                // 错误带 paths 供真机截图定位截到了哪些接口。
                readHotWordsFromPage { domWords ->
                    if (domWords.isNotEmpty()) {
                        finishWords(domWords, "DOM/SSR")
                    } else {
                        finish(Result.failure(result.exceptionOrNull()
                            ?: NativeApiException(
                                NativeErrorKind.API, "hot-empty",
                                "热搜词没截获到 paths=[" + bridge.capturedPaths() + "]"
                            )))
                    }
                }
            }
        }
    }

    // 热搜 DOM/SSR 兜底：先深搜 __INITIAL_STATE__ 里 queries/trending
    // 类数组的 title/keyword，再刮页面上已渲染的热搜下拉叶子文本。
    private fun readHotWordsFromPage(onDone: (List<String>) -> Unit) {
        val js = """
(function(){
  try{
    var out=[],seen={};
    var banned={'热搜':1,'热门搜索':1,'搜索历史':1,'换一换':1,'查看全部':1,'搜索':1,'发现':1,'关注':1,'附近':1,'同城':1};
    function add(w){
      w=String(w||'').trim();
      if(w.length>=2&&w.length<=24&&!banned[w]&&!seen[w]&&out.length<20){seen[w]=1;out.push(w);}
    }
    var root=window.__INITIAL_STATE__;
    if(root){
      var visited=[];
      function walk(o,d){
        if(out.length>=20||!o||typeof o!=='object'||d>9||visited.indexOf(o)>=0) return;
        visited.push(o);
        if(Array.isArray(o)){for(var i=0;i<o.length;i++)walk(o[i],d+1);return;}
        for(var k in o){
          var v=o[k];
          if(Array.isArray(v)&&/queries|trending|hot_?words?|hotlist/i.test(k)){
            for(var j=0;j<v.length;j++){
              var it=v[j];
              if(typeof it==='string')add(it);
              else if(it&&typeof it==='object')add(it.title||it.keyword||it.word||it.query||it.search_word||it.name||it.text);
            }
          }
          walk(v,d+1);
        }
      }
      walk(root,0);
    }
    if(out.length<3){
      var els=document.querySelectorAll('[class*="trending"] *,[class*="hot"] *,[class*="search-suggest"] *,[class*="suggest"] *');
      for(var i=0;i<els.length&&out.length<20;i++){
        var el=els[i];
        if(el.children.length===0)add(el.textContent);
      }
    }
    return JSON.stringify(out);
  }catch(e){ return '[]'; }
})()
"""
        bridge.evalJs(js) { text ->
            val arr = runCatching { JSONArray(text) }.getOrNull()
            val words = ArrayList<String>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { words.add(it) }
                }
            }
            onDone(words)
        }
    }

    // 市集：真机证据表明直达 www/mall 被重定向回 explore（截获全是
    // homefeed/trending 等发现页接口，无任何 mall/goods），市集真实
    // 入口以官方页侧边栏链接为准：先去 explore 找「市集」入口 href
    // 再导航；找不到退 mall 子域。进页后接口截获/SSR/DOM 刮卡三路
    // 竞速，先到先渲染。
    fun marketGoods(refresh: Boolean, onDone: (Result<List<RudaProduct>>) -> Unit) {
        markUserCall()
        val epochAtStart = userEpoch
        bridge.cancelCapture("/api/sns/web/v1/mall")
        var done = false
        fun finish(result: Result<List<RudaProduct>>) {
            if (done) return
            done = true
            bridge.cancelCapture("/api/sns/web/v1/mall")
            onDone(result)
        }
        fun startRace(expectMall: Boolean = true) {
            if (done) return
            // 状态树与 DOM 陆续就绪，阶梯轮询，先到先渲染。
            val handler = Handler(Looper.getMainLooper())
            listOf(600L, 1_500L, 3_000L, 5_000L, 8_000L).forEach { delay ->
                handler.postDelayed({
                    if (done) return@postDelayed
                    bridge.readInitialProducts { obj ->
                        if (done) return@readInitialProducts
                        val goods = obj?.let { parseProducts(it) }.orEmpty()
                        if (goods.isNotEmpty()) {
                            bridge.reportStage("市集 SSR命中 成功=" + goods.size)
                            finish(Result.success(goods))
                        }
                    }
                    bridge.readDomProducts { obj ->
                        if (done) return@readDomProducts
                        val goods = obj?.let { parseProducts(it) }.orEmpty()
                        if (goods.isNotEmpty()) {
                            bridge.reportStage("市集 DOM命中 成功=" + goods.size)
                            finish(Result.success(goods))
                        }
                    }
                }, delay)
            }
            bridge.awaitCapture(
                path = "/api/sns/web/v1/mall",
                match = { true },
                retrigger = true,
                trigger = { scrollBottom() },
                pathMatch = {
                    it.contains("mall") || it.contains("goods") ||
                        it.contains("shop") || it.contains("store") ||
                        it.contains("commerce") || it.contains("product")
                },
                timeoutMs = 15_000L,
                expectTag = if (refresh && expectMall) "mall" else "",
                retriggerMs = 1_800L
            ) { result ->
                if (done) return@awaitCapture
                val goods = result.getOrNull()?.let { parseProducts(it) }.orEmpty()
                if (goods.isNotEmpty()) {
                    finish(Result.success(goods))
                    return@awaitCapture
                }
                // 接口没截到：SSR 与 DOM 各读最后一次，仍空才判失败带 paths。
                bridge.readInitialProducts { ssrObj ->
                    val ssrGoods = ssrObj?.let { parseProducts(it) }.orEmpty()
                    if (ssrGoods.isNotEmpty()) {
                        finish(Result.success(ssrGoods))
                        return@readInitialProducts
                    }
                    bridge.readDomProducts { domObj ->
                        val domGoods = domObj?.let { parseProducts(it) }.orEmpty()
                        if (domGoods.isNotEmpty()) {
                            finish(Result.success(domGoods))
                        } else {
                            val base = result.exceptionOrNull()?.message
                                ?: "市集商品没截获到"
                            finish(Result.failure(NativeApiException(
                                NativeErrorKind.API, "mall-empty",
                                base + " paths=[" + bridge.capturedPaths() + "]"
                            )))
                        }
                    }
                }
            }
        }
        if (!refresh) {
            startRace()
            return
        }
        // 找入口：explore 页侧边栏市集链接。已在 explore 就不重载，
        // 直接找；不在先导航过去。轮询等侧边栏渲染，找不到退子域。
        if (bridge.pageTag != "explore") {
            bridge.freshNavigate(
                "https://www.xiaohongshu.com/explore", "explore-market"
            )
        }
        val handler = Handler(Looper.getMainLooper())
        var settled = false
        fun fallback() {
            if (settled || done || userEpoch != epochAtStart) return
            settled = true
            bridge.reportStage("市集入口未找到，退 mall 子域")
            bridge.freshNavigate("https://mall.xiaohongshu.com/", "mall")
            startRace()
        }
        listOf(700L, 1_600L, 2_800L).forEach { delay ->
            handler.postDelayed({
                if (settled || done) return@postDelayed
                bridge.findMarketEntry { entry ->
                    if (settled || done || userEpoch != epochAtStart) return@findMarketEntry
                    when {
                        entry.startsWith("http") -> {
                            settled = true
                            bridge.freshNavigate(entry, "mall")
                            startRace()
                        }
                        entry == "clicked" -> {
                            // SPA 客户端路由：页已在跳，先切 pageTag
                            // 清旧缓冲，截获才不会被 expectTag 丢弃。
                            settled = true
                            bridge.preparePage("mall", clearBuffer = false)
                            startRace(expectMall = false)
                        }
                    }
                }
            }, delay)
        }
        handler.postDelayed({ fallback() }, 4_200L)
    }

    // 消息列表：kind=notification 走官方通知页（赞/评论/关注）；
    // kind=chat 是「消息」tab，私信（im/web/v3/chats）与群消息
    // （im/web/chats/group）合并一个列表按时间排序，群聊带标识。
    fun messageList(kind: String, onDone: (Result<List<RudaMessageItem>>) -> Unit) {
        markUserCall()
        if (kind == "chat") {
            chatMergedList(onDone)
            return
        }
        val tag = "messages:" + kind
        bridge.freshNavigate("https://www.xiaohongshu.com/notification", tag)
        bridge.awaitCapture(
            path = "/api/sns/web/v1/you",
            // 只认能解析出消息的响应：先到的噪声响应解析为空不消费，
            // 继续等真正的通知响应，旧版先到先吃会判死。
            match = { cap ->
                runCatching { parseMessages(JSONObject(cap.text)) }
                    .getOrDefault(emptyList()).isNotEmpty()
            },
            retrigger = true,
            trigger = {
                // 通知页默认 tab 懒加载，点一次「评论和@」逼官方发 you 请求。
                clickChannel("评论和@")
                scrollBottom()
            },
            pathMatch = {
                it.contains("/you/") || it.contains("notification") ||
                    it.contains("mentions") || it.contains("likes") ||
                    it.contains("connections")
            },
            timeoutMs = 15_000L,
            expectTag = tag
        ) { result ->
            val items = result.getOrNull()?.let { parseMessages(it) }.orEmpty()
            if (items.isNotEmpty()) {
                bridge.reportStage("解析消息 成功=" + items.size +
                    " paths=[" + bridge.capturedPaths() + "]")
                onDone(Result.success(items))
                return@awaitCapture
            }
            // 接口没截到或解析为空：读 SSR 状态树兜底，再不行明确空态带 paths。
            bridge.readInitialMessages { obj ->
                val ssrItems = obj?.let { parseMessages(it) }.orEmpty()
                if (ssrItems.isNotEmpty()) {
                    onDone(Result.success(ssrItems))
                } else {
                    val base = result.exceptionOrNull()?.message ?: "消息没截获到"
                    onDone(Result.failure(NativeApiException(
                        NativeErrorKind.API, "msg-empty",
                        base + " paths=[" + bridge.capturedPaths() + "]"
                    )))
                }
            }
        }
    }

    // 「消息」合并列表：私信与群消息两个 waiter 并行等官方响应，
    // 任一先到先存，一边超时不拖死另一边（旧版只等 v3/chats 一条，
    // 且 match 要求解析非空，字段形态对不上就整页判死不显示）。
    // 收尾扫一遍缓冲：截获已到但 waiter 没认领（解析当时为空/
    // 被 freshNavigate 标消费/迟到）的 chats 响应再解析一次。
    // 诊断（诊断开关开时空态与消息页顶部可见）：每条 chats 截获的
    // 路径/HTTP/正文长度/解析条数/根部键名，区分没截到、截到
    // 空正文、截到但字段形态解析为 0 三种死法。
    private fun chatMergedList(onDone: (Result<List<RudaMessageItem>>) -> Unit) {
        val tag = "messages:chat"
        val startedAt = System.currentTimeMillis()
        bridge.freshNavigate("https://www.xiaohongshu.com/chat", tag)
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        var dmItems: List<RudaMessageItem>? = null
        var groupItems: List<RudaMessageItem>? = null
        var dmSettled = false
        var groupSettled = false

        fun isChatPath(path: String): Boolean =
            (path.contains("chats") || path.contains("conversation") ||
                path.contains("chat/list") || path.contains("inbox")) &&
                !path.contains("get_unread") && !path.contains("emoji") &&
                !path.contains("redmoji") && !path.contains("following")

        fun parseCapture(cap: Capture): List<RudaMessageItem> =
            runCatching {
                parseMessages(
                    JSONObject(cap.text),
                    forceGroup = cap.path.contains("chats/group"),
                    fallbackTitle = "消息"
                )
            }.getOrDefault(emptyList())

        fun diagText(): String {
            val caps = bridge.recentCaptures {
                it.pageTag == tag && it.at >= startedAt - 1_000L && isChatPath(it.path)
            }
            if (caps.isEmpty()) return "chats截获=0"
            return caps.joinToString("; ") { cap ->
                val root = runCatching { JSONObject(cap.text) }.getOrNull()
                val keys = if (root == null) "非JSON" else {
                    val ks = ArrayList<String>()
                    val it = root.keys()
                    while (it.hasNext() && ks.size < 8) ks.add(it.next())
                    ks.joinToString("/")
                }
                // 深层结构探针：data 形态 + 首个对象数组的元素键名，
                // 解析为 0 时靠它定字段形态，不再只看根部键。
                fun shape(node: Any?, depth: Int): String {
                    if (node == null || depth > 4) return ""
                    if (node is JSONObject) {
                        val ks = ArrayList<String>()
                        val iter = node.keys()
                        while (iter.hasNext() && ks.size < 14) {
                            val k = iter.next()
                            val v = node.opt(k)
                            ks.add(k + ":" + when (v) {
                                is JSONObject -> "obj"
                                is JSONArray -> "arr" + v.length()
                                is String -> "str" + v.length
                                else -> "v"
                            })
                        }
                        var extra = ""
                        val iter2 = node.keys()
                        while (iter2.hasNext() && extra.isEmpty()) {
                            val v = node.opt(iter2.next())
                            if (v is JSONArray && v.length() > 0 &&
                                v.opt(0) is JSONObject) {
                                extra = " elem{" + shape(v.opt(0), depth + 1) + "}"
                            } else if (v is JSONObject) {
                                val inner = shape(v, depth + 1)
                                if (inner.contains("elem{")) {
                                    extra = " " + inner
                                }
                            }
                        }
                        return ks.joinToString(",") + extra
                    }
                    if (node is JSONArray) {
                        return "arr" + node.length() +
                            if (node.length() > 0) {
                                " elem{" + shape(node.opt(0), depth + 1) + "}"
                            } else ""
                    }
                    if (node is String) return "str" + node.length
                    return "v"
                }
                val dataShape = root?.opt("data")?.let { shape(it, 0) }.orEmpty()
                cap.path + " HTTP" + cap.status + " len=" + cap.text.length +
                    " 解析=" + parseCapture(cap).size + " keys=" + keys +
                    " data[" + dataShape.take(420) + "]"
            }
        }

        fun merge(
            dm: List<RudaMessageItem>, group: List<RudaMessageItem>
        ): List<RudaMessageItem> {
            // 同一会话可能两边都出现：按 id 去重，群标识/未读取或，
            // 标题/头像/摘要取非空，时间取较新。
            val byId = LinkedHashMap<String, RudaMessageItem>()
            for (item in dm + group) {
                val old = byId[item.id]
                byId[item.id] = if (old == null) item else old.copy(
                    title = old.title.ifBlank { item.title },
                    summary = old.summary.ifBlank { item.summary },
                    avatar = old.avatar.ifBlank { item.avatar },
                    timeText = if (item.sortTime > old.sortTime) {
                        item.timeText
                    } else old.timeText,
                    unread = old.unread || item.unread,
                    isGroup = old.isGroup || item.isGroup,
                    sortTime = maxOf(old.sortTime, item.sortTime)
                )
            }
            return byId.values.sortedWith(
                compareByDescending<RudaMessageItem> { it.sortTime }
                    .thenByDescending { it.unread }
            )
        }

        fun finish() {
            if (finished) return
            // 缓冲扫尾：waiter 没认领的 chats 截获再解析一遍补齐。
            var dm = dmItems.orEmpty()
            var group = groupItems.orEmpty()
            if (dm.isEmpty() || group.isEmpty()) {
                for (cap in bridge.recentCaptures {
                    it.pageTag == tag && it.at >= startedAt - 1_000L &&
                        isChatPath(it.path)
                }) {
                    val parsed = parseCapture(cap)
                    if (parsed.isEmpty()) continue
                    if (cap.path.contains("chats/group")) {
                        if (group.isEmpty()) group = parsed
                    } else if (dm.isEmpty()) {
                        dm = parsed
                    }
                }
            }
            val merged = merge(dm, group)
            bridge.reportStage(
                "消息合并 私信=" + dm.size + " 群=" + group.size +
                    " 合并=" + merged.size + " " + diagText() +
                    " paths=[" + bridge.capturedPaths() + "]"
            )
            if (merged.isNotEmpty()) {
                finished = true
                onDone(Result.success(merged))
                return
            }
            // 接口全空：SSR 状态树兜底（群/私信同形，靠字段判群）。
            bridge.readInitialMessages { obj ->
                if (finished) return@readInitialMessages
                finished = true
                val ssrItems = obj?.let {
                    parseMessages(it, fallbackTitle = "消息")
                }.orEmpty()
                if (ssrItems.isNotEmpty()) {
                    onDone(Result.success(merge(ssrItems, emptyList())))
                } else {
                    onDone(Result.failure(NativeApiException(
                        NativeErrorKind.API, "msg-empty",
                        // 诊断细节放第二行：诊断关时 cleanErrorText
                        // 只留第一行简短错误，开时整段可见。
                        "消息没截获到\n" + diagText() +
                            " paths=[" + bridge.capturedPaths() + "]"
                    )))
                }
            }
        }

        fun settle(isGroupSource: Boolean, items: List<RudaMessageItem>?) {
            if (isGroupSource) {
                if (groupSettled) return
                groupSettled = true
                if (!items.isNullOrEmpty()) groupItems = items
            } else {
                if (dmSettled) return
                dmSettled = true
                if (!items.isNullOrEmpty()) dmItems = items
            }
            // 两边都落定立即收尾；一边已出数据另一边还在等时，
            // 给慢的那边最多再等 4 秒，不让整页陪跑满超时。
            if (dmSettled && groupSettled) {
                finish()
            } else if (!dmItems.isNullOrEmpty() || !groupItems.isNullOrEmpty()) {
                handler.postDelayed({ finish() }, 4_000L)
            }
        }

        // 总看门狗：两个 waiter 各 12 秒超时，16 秒必收尾出结果/空态。
        handler.postDelayed({ finish() }, 16_000L)

        bridge.awaitCapture(
            path = "/api/im/web/v3/chats",
            match = { cap -> parseCapture(cap).isNotEmpty() },
            retrigger = true,
            trigger = { scrollBottom() },
            pathMatch = { isChatPath(it) && !it.contains("chats/group") },
            timeoutMs = 12_000L,
            expectTag = tag
        ) { result ->
            settle(false, result.getOrNull()?.let {
                parseMessages(it, fallbackTitle = "消息")
            })
        }
        bridge.awaitCapture(
            path = "/api/im/web/chats/group",
            match = { cap -> parseCapture(cap).isNotEmpty() },
            retrigger = true,
            trigger = { scrollBottom() },
            pathMatch = { it.contains("chats/group") },
            timeoutMs = 12_000L,
            expectTag = tag
        ) { result ->
            settle(true, result.getOrNull()?.let {
                parseMessages(it, forceGroup = true, fallbackTitle = "群聊")
            })
        }
    }

    // 个人主页：userId 为空时本人身份只认 user/me 响应根部
    // （root 或 root.data 的 user_id+red_id 同对象），深搜关注列表/
    // 聊天对象/推荐作者、SSR 头像链接都可能误认他人，一律不用。
    // 缓存只信带 red_id+来源的 v2 三元组；与最新 user/me 截获或
    // 主页资料 red_id 不一致时清缓存，强制重走 user/me。
    fun loadProfile(
        userId: String,
        tab: String,
        refresh: Boolean,
        onPartial: ((RudaProfile?, FeedPage?) -> Unit)? = null,
        onDone: (Result<Pair<RudaProfile, FeedPage>>) -> Unit
    ) {
        markUserCall()
        if (userId.isNotBlank()) {
            loadProfileById(userId, tab, refresh, onPartial, onDone)
            return
        }
        // 手动刷新强制重走 user/me：换账号后缓存与缓冲截获都可能是
        // 旧账号，刷新是用户纠正身份的入口，不能再吃旧身份。
        if (refresh) {
            loadProfileSelf(tab, refresh, onPartial, onDone, forceFresh = true)
            return
        }
        val cached = bridge.cachedSelfIdentity()
        // 缓冲里最新一条 user/me 若与缓存不一致（换账号/旧缓存误认），
        // 以 user/me 根部为准，清掉错误缓存再导航。
        val peeked = bridge.peekCapture("user/me")
            ?.let { parseSelfIdentity(it, "user/me缓冲") }
        if (peeked != null && cached != null &&
            (peeked.uid != cached.uid || peeked.redId != cached.redId)
        ) {
            bridge.reportStage(
                "uid来源=" + peeked.source + " 与缓存不一致" +
                    " 缓存red_id=" + cached.redId +
                    " 本人red_id=" + peeked.redId + "，清错误缓存"
            )
            bridge.forgetUserId()
            loadProfileSelf(tab, refresh, onPartial, onDone, peeked)
            return
        }
        if (cached != null) {
            bridge.reportStage(
                "uid来源=" + cached.source + " uid=" + cached.uid.take(8) +
                    "… red_id=" + cached.redId
            )
            loadProfileById(
                cached.uid, tab, refresh, onPartial,
                expectedRedId = cached.redId,
                onDone = { result ->
                    if (result.isSuccess) {
                        onDone(result)
                    } else {
                        bridge.forgetUserId()
                        bridge.reportStage(
                            "缓存 uid 主页失败/校验不一致，清缓存强制重走 user/me"
                        )
                        loadProfileSelf(
                            tab, refresh, onPartial, onDone, forceFresh = true
                        )
                    }
                }
            )
            return
        }
        loadProfileSelf(tab, refresh, onPartial, onDone, peeked)
    }

    private fun loadProfileSelf(
        tab: String,
        refresh: Boolean,
        onPartial: ((RudaProfile?, FeedPage?) -> Unit)?,
        onDone: (Result<Pair<RudaProfile, FeedPage>>) -> Unit,
        peeked: RudaSelfIdentity? = null,
        forceFresh: Boolean = false
    ) {
        var done = false
        fun go(identity: RudaSelfIdentity) {
            if (done) return
            done = true
            bridge.rememberSelfIdentity(identity)
            bridge.reportStage(
                "uid来源=" + identity.source + " uid=" +
                    identity.uid.take(8) + "… red_id=" + identity.redId +
                    " 导航主页"
            )
            loadProfileById(
                identity.uid, tab, refresh, onPartial, onDone,
                expectedRedId = identity.redId
            )
        }
        // 缓冲里已有 user/me 根部本人字段直接用，不等重发；
        // 强制重走时跳过缓冲，避免又吃到导致不一致的旧截获。
        if (!forceFresh) {
            val identity = peeked ?: bridge.peekCapture("user/me")
                ?.let { parseSelfIdentity(it, "user/me缓冲") }
            if (identity != null) {
                go(identity)
                return
            }
        }
        bridge.freshNavigate("https://www.xiaohongshu.com/explore", "explore-me")
        bridge.awaitCapture(
            path = "/api/sns/web/v2/user/me",
            // 只等根部带本人 uid+red_id 的响应：guest/结构变体不消费，
            // 继续等官方重发，超时后带根部 keys 诊断判死。
            match = { cap ->
                runCatching { JSONObject(cap.text) }.getOrNull()
                    ?.let { parseSelfIdentity(it, "user/me新截获") } != null
            },
            retrigger = true,
            trigger = { scrollBottom() },
            pathMatch = { it.contains("user/me") },
            timeoutMs = 10_000L,
            expectTag = "explore-me",
            retriggerMs = 2_500L
        ) { result ->
            val identity = result.getOrNull()
                ?.let { parseSelfIdentity(it, "user/me新截获") }
            if (identity != null) {
                go(identity)
            } else if (!done) {
                done = true
                val root = bridge.peekCapture("user/me")
                val diag = if (root == null) "无user/me截获"
                    else selfIdentityDiag(root)
                bridge.reportStage("uid来源=user/me 校验失败 " + diag)
                onDone(Result.failure(NativeApiException(
                    NativeErrorKind.LOGIN, "no-user",
                    "user/me 根部没解析到本人 uid+red_id，可能未登录 " +
                        diag + " paths=[" + bridge.capturedPaths() + "]"
                )))
            }
        }
    }

    // 只认 user/me 响应根部本人字段：root.data 或 root 本身的
    // user_id/userId/userid/id，且同对象必须带 red_id/redId；
    // guest=true 或 code 非 0 直接判无本人。绝不深搜子对象——
    // 关注列表、聊天对象、推荐作者的 user_id 都在深层，旧深搜
    // 先到先得会把他人 id 当本人（真机「我的主页」显示别人账号）。
    private fun parseSelfIdentity(
        root: JSONObject,
        sourcePrefix: String
    ): RudaSelfIdentity? {
        fun usableUid(text: String): Boolean =
            text.length >= 16 && text.all { it.isLetterOrDigit() }
        fun field(obj: JSONObject, vararg keys: String): Pair<String, String>? {
            for (key in keys) {
                val value = obj.opt(key) ?: continue
                if (value is JSONObject || value is JSONArray) continue
                val text = value.toString().trim()
                if (text.isNotBlank() && text != "null") return key to text
            }
            return null
        }
        val candidates = ArrayList<Pair<String, JSONObject>>()
        root.optJSONObject("data")?.let { candidates.add("data" to it) }
        candidates.add("root" to root)
        for ((where, obj) in candidates) {
            if (obj.optBoolean("guest")) continue
            val code = field(obj, "code")?.second
            if (code != null && code != "0") continue
            val red = field(obj, "red_id", "redId", "redid", "xhs_id")
                ?: continue
            val uidField = field(
                obj, "user_id", "userId", "userid", "userID", "id"
            ) ?: continue
            val uid = uidField.second
            if (!usableUid(uid) || uid == red.second) continue
            val name = field(obj, "nickname", "nick_name", "name")
                ?.second.orEmpty()
            return RudaSelfIdentity(
                uid = uid,
                redId = red.second,
                name = name,
                avatar = parseUser(obj).avatar,
                source = sourcePrefix + ":" + where + "." + uidField.first +
                    "+" + where + "." + red.first
            )
        }
        return null
    }

    // user/me 校验失败诊断：只报根部/data 的键名与 guest/code，
    // 不报字段值，截图即可判断是未登录还是结构变体。
    private fun selfIdentityDiag(root: JSONObject): String {
        fun keys(obj: JSONObject?): String {
            if (obj == null) return "-"
            val list = ArrayList<String>()
            val it = obj.keys()
            while (it.hasNext() && list.size < 16) list.add(it.next())
            return list.joinToString(",")
        }
        val data = root.optJSONObject("data")
        return "rootKeys=[" + keys(root) + "] dataKeys=[" + keys(data) +
            "] guest=" + (data?.optBoolean("guest") ?: root.optBoolean("guest")) +
            " code=" + root.optString("code")
    }

    private fun loadProfileById(
        userId: String,
        tab: String,
        refresh: Boolean,
        onPartial: ((RudaProfile?, FeedPage?) -> Unit)?,
        onDone: (Result<Pair<RudaProfile, FeedPage>>) -> Unit,
        // 本人主页时传 user/me 根部的 red_id：资料候选 red_id 不一致
        // 一律丢弃；只剩不一致候选时判身份不一致，由上层清缓存重走。
        expectedRedId: String = ""
    ) {
        // 已在该主页上（切 tab/后台刷新）不整页重载：点官方 tab 逼发
        // 对应请求即可，省一次全页加载。桥不在主页或手动刷新才导航。
        // 切 tab/重进先取消上一轮 waiter，防旧 tab 等待抢新 tab 的截获。
        listOf("notes", "collect", "liked").forEach {
            bridge.cancelCapture("/api/sns/profile-" + it)
        }
        bridge.cancelCapture("/api/sns/web/v1/user/otherinfo")
        val navigated = refresh || bridge.pageTag != "profile:" + userId
        if (navigated) bridge.freshNavigate(
            "https://www.xiaohongshu.com/user/profile/" + enc(userId),
            "profile:" + userId
        )
        var profile: RudaProfile? = null
        var page: FeedPage? = null
        var infoDone = false
        var notesDone = false
        var notesError: Throwable? = null
        var finished = false
        // 起始用户代次：用户抢占桥后 navProfile 不再导航带走详情页。
        val epochAtStart = userEpoch
        var identityMismatch = false
        var mismatchRedId = ""
        fun noteMismatch(actualRedId: String) {
            if (expectedRedId.isBlank() || actualRedId.isBlank() ||
                actualRedId == expectedRedId
            ) return
            identityMismatch = true
            mismatchRedId = actualRedId
        }
        fun finish() {
            if (finished) return
            val p = page
            // 笔记先到就先渲染：资料 otherinfo 常晚发甚至不发，
            // 等它满超时会让整页卡在「正在劫持」十几秒。
            val ready = ((notesDone && p != null && p.notes.isNotEmpty()) ||
                (infoDone && notesDone)) &&
                // 已见 red_id 不一致候选且尚无有效资料时等资料路走完，
                // 防推荐用户候选抢先判死、有效 basicInfo 还在路上。
                !(identityMismatch && profile == null && !infoDone)
            if (!ready) return
            finished = true
            bridge.cancelCapture("/api/sns/web/v1/user/otherinfo")
            bridge.cancelCapture("/api/sns/profile-" + tab)
            if (identityMismatch && profile == null) {
                bridge.reportStage(
                    "主页 red_id 校验不一致 期望=" + expectedRedId +
                        " 实际=" + mismatchRedId + " uid=" + userId.take(8) + "…"
                )
                onDone(Result.failure(NativeApiException(
                    NativeErrorKind.API, "self-mismatch",
                    "主页 red_id 与本人不一致 期望=" + expectedRedId +
                        " 实际=" + mismatchRedId
                )))
            } else if (p != null && (p.notes.isNotEmpty() || profile != null)) {
                onDone(Result.success((profile ?: RudaProfile(
                    user = RudaUser(id = userId),
                    redId = expectedRedId,
                    isSelf = expectedRedId.isNotBlank()
                )) to p))
            } else if (profile != null) {
                onDone(Result.success(profile!! to FeedPage(emptyList(), "", false)))
            } else {
                val base = notesError?.message ?: "主页没截获到"
                onDone(Result.failure(NativeApiException(
                    NativeErrorKind.API, "profile-empty",
                    base + " paths=[" + bridge.capturedPaths() + "]"
                )))
            }
        }
        fun applyProfile(parsed: RudaProfile?) {
            if (parsed == null || finished) return
            if (expectedRedId.isNotBlank() && parsed.redId.isNotBlank() &&
                parsed.redId != expectedRedId
            ) {
                noteMismatch(parsed.redId)
                return
            }
            // 后到的一路只补缺：已有完整资料不被空字段覆盖。
            val old = profile
            profile = if (old == null) parsed else old.copy(
                user = old.user.copy(
                    name = old.user.name.ifBlank { parsed.user.name },
                    avatar = old.user.avatar.ifBlank { parsed.user.avatar }
                ),
                redId = old.redId.ifBlank { parsed.redId },
                desc = old.desc.ifBlank { parsed.desc },
                followingCount = old.followingCount.ifBlank { parsed.followingCount },
                followerCount = old.followerCount.ifBlank { parsed.followerCount },
                likedCount = old.likedCount.ifBlank { parsed.likedCount }
            )
            onPartial?.invoke(profile, null)
        }
        // SSR 竞速：资料与（笔记 tab 的）首屏笔记常状态树直出，
        // 与接口 waiter 并行阶梯轮询，先到先渲染，不等超时兜底。
        // 收藏/赞过 SSR 只有笔记 tab 数据，不参与竞速防串 tab。
        val handler = Handler(Looper.getMainLooper())
        listOf(500L, 1_300L, 2_500L, 4_500L).forEach { delay ->
            handler.postDelayed({
                if (finished) return@postDelayed
                if (!infoDone) {
                    bridge.readInitialProfile { obj ->
                        if (finished || infoDone) return@readInitialProfile
                        val parsed = obj?.let { parseProfile(it, userId, expectedRedId) { noteMismatch(it) } }
                        if (parsed != null) {
                            infoDone = true
                            applyProfile(parsed)
                            finish()
                        }
                    }
                }
                if (navigated && tab == "notes" && !notesDone) {
                    bridge.readInitialItems("/user/profile/") { obj ->
                        if (finished || notesDone) return@readInitialItems
                        val notes = obj?.optJSONArray("items")?.let { arr ->
                            val list = ArrayList<RudaNote>()
                            for (i in 0 until arr.length()) {
                                arr.optJSONObject(i)?.let {
                                    parseNote(it)?.let { n -> list.add(n) }
                                }
                            }
                            list
                        }.orEmpty()
                        if (notes.isNotEmpty()) {
                            // 本人笔记 tab：SSR 常只直出公开子集、私密
                            // 笔记只在 user_posted 接口全量里。SSR 只作
                            // 先渲染 partial，不置 notesDone 不 finish，
                            // 等接口回来合并并集，否则私密永远被截胡。
                            val selfNotes = expectedRedId.isNotBlank()
                            if (!selfNotes) notesDone = true
                            page = FeedPage(notes, "more", true)
                            bridge.reportStage("主页笔记 SSR命中 成功=" + notes.size +
                                " 私密=" + notes.count { it.isPrivate } +
                                if (selfNotes) " 等接口合并" else "")
                            onPartial?.invoke(profile, page)
                            if (!selfNotes) finish()
                        }
                    }
                }
            }, delay)
        }
        // 资料：user/otherinfo 类响应；截不到不判死，SSR/笔记作者兜底。
        // 重触发滚动逼发，超时收紧到 8s（SSR 竞速通常更早命中）。
        bridge.awaitCapture(
            path = "/api/sns/web/v1/user/otherinfo",
            match = { cap -> cap.url.contains(userId) || cap.reqBody.contains(userId) },
            retrigger = true,
            trigger = { scrollBottom() },
            pathMatch = { it.contains("otherinfo") || it.contains("user/info") },
            timeoutMs = 8_000L,
            expectTag = "profile:" + userId,
            retriggerMs = 2_000L
        ) { result ->
            if (finished) return@awaitCapture
            val parsed = result.getOrNull()?.let { parseProfile(it, userId, expectedRedId) { noteMismatch(it) } }
            if (parsed != null) {
                infoDone = true
                applyProfile(parsed)
                finish()
            } else if (!infoDone) {
                // otherinfo 没截到：读 SSR basicInfo 兜底，不判死。
                bridge.readInitialProfile { obj ->
                    if (finished) return@readInitialProfile
                    infoDone = true
                    applyProfile(obj?.let { parseProfile(it, userId, expectedRedId) { noteMismatch(it) } })
                    finish()
                }
            }
        }
        // 主页 tab 触发状态：桥页不在主页（预加载/切页把 webview 留在
        // 消息等页，pageTag 却还记着 profile）时旧版无守卫盲点，
        // 真机报 notfound:赞过 且 paths 全是 im 噪声。现点击带页面
        // 守卫，wrong-page 就重新导航主页；主页上仍找不到 tab 文案
        // （文案变体/结构变了）连试 3 次后直达带 tab 参数的 profile
        // URL 逼官方自己切 tab 发请求。
        var lastProfileNavAt = if (navigated) System.currentTimeMillis() else 0L
        var tabNotfoundCount = 0
        var tabUrlTried = false
        fun navProfile(withTabParam: Boolean) {
            if (finished || userEpoch != epochAtStart) return
            val now = System.currentTimeMillis()
            if (now - lastProfileNavAt < 4_000L) return
            lastProfileNavAt = now
            val base = "https://www.xiaohongshu.com/user/profile/" + enc(userId)
            bridge.freshNavigate(
                if (withTabParam && tab != "notes") base + "?tab=" + tab else base,
                "profile:" + userId
            )
        }
        awaitNotes(
            label = "profile-" + tab,
            pathMatch = {
                it.contains("user_posted") || it.contains("collect") ||
                    it.contains("fav") || it.contains("like") ||
                    it.contains("user") && it.contains("note")
            },
            match = { cap ->
                val tabHit = when (tab) {
                    "collect" -> cap.path.contains("collect") ||
                        cap.path.contains("fav")
                    "liked" -> cap.path.contains("like")
                    else -> cap.path.contains("posted") || cap.path.contains("note")
                }
                // 只认真带笔记列表的响应：note/like 点赞切换、收藏计数
                // 等同名接口先到会抢走 waiter 解析为空直接判死，
                // 真正的 collect/like page 随后到也无人等。
                tabHit && (cap.url.contains(userId) || cap.reqBody.contains(userId) ||
                    cap.path.contains("collect") || cap.path.contains("like")) &&
                    runCatching { JSONObject(cap.text) }.getOrNull()
                        ?.let { parseNotesDeep(it).isNotEmpty() } == true
            },
            trigger = {
                // 三个 tab 都点：不重载切回「笔记」时官方页还停在收藏/赞过，
                // 不点就永远等不到 posted 请求。
                clickProfileTab(tab) { result ->
                    when {
                        result.startsWith("wrong-page") -> navProfile(tabUrlTried)
                        result.startsWith("notfound") -> {
                            tabNotfoundCount++
                            if (tabNotfoundCount >= 3 && !tabUrlTried) {
                                tabUrlTried = true
                                tabNotfoundCount = 0
                                navProfile(true)
                            }
                        }
                        else -> tabNotfoundCount = 0
                    }
                }
                scrollBottom()
            },
            timeoutMs = 12_000L,
            expectTag = "profile:" + userId,
            retriggerMs = 1_800L,
            ssrUrlPart = "/user/profile/",
            allowSsr = tab == "notes"
        ) { result ->
            if (finished) return@awaitNotes
            notesDone = true
            // 接口全量与 SSR 先渲染取并集：接口顺序为准（含私密），
            // SSR 独有条目补尾；接口失败保留 SSR 不清空。
            val apiPage = result.getOrNull()
            val ssrPage = page
            page = when {
                apiPage == null -> ssrPage
                ssrPage == null || ssrPage.notes.isEmpty() -> apiPage
                else -> {
                    val apiIds = apiPage.notes.map { it.id }.toHashSet()
                    FeedPage(
                        apiPage.notes + ssrPage.notes.filter { it.id !in apiIds },
                        apiPage.cursorScore, apiPage.hasMore
                    )
                }
            }
            if (tab == "notes" && expectedRedId.isNotBlank()) {
                bridge.reportStage("本人笔记合并 接口=" +
                    (apiPage?.notes?.size ?: -1) + " SSR=" +
                    (ssrPage?.notes?.size ?: 0) + " 合并=" +
                    (page?.notes?.size ?: 0) + " 私密=" +
                    (page?.notes?.count { it.isPrivate } ?: 0))
            }
            notesError = result.exceptionOrNull()
            if (profile == null) {
                // 只认作者 id 与主页 uid 一致的笔记兜底资料：收藏/赞过
                // 首条笔记作者是别人，旧版直接冒充主页主人显示。
                page?.notes?.firstOrNull { it.author.id == userId }
                    ?.author?.takeIf { it.name.isNotBlank() }?.let {
                        profile = RudaProfile(
                            user = it,
                            redId = expectedRedId,
                            isSelf = expectedRedId.isNotBlank()
                        )
                    }
            }
            onPartial?.invoke(profile, page)
            finish()
        }
    }

    // 通用笔记截获：成功深搜 items 解析；失败读 SSR items 兜底。
    private fun awaitNotes(
        label: String,
        pathMatch: (String) -> Boolean,
        match: (Capture) -> Boolean,
        trigger: () -> Unit,
        timeoutMs: Long = 25_000L,
        expectTag: String = "",
        retriggerMs: Long = 3_500L,
        ssrUrlPart: String = "",
        allowSsr: Boolean = true,
        onDone: (Result<FeedPage>) -> Unit
    ) {
        bridge.awaitCapture(
            path = "/api/sns/" + label,
            match = match,
            retrigger = true,
            trigger = trigger,
            pathMatch = pathMatch,
            timeoutMs = timeoutMs,
            expectTag = expectTag,
            retriggerMs = retriggerMs
        ) { result ->
            val notes = result.getOrNull()?.let { parseNotesDeep(it) }.orEmpty()
            if (notes.isNotEmpty()) {
                bridge.reportStage("解析 " + label + " 成功=" + notes.size +
                    " paths=[" + bridge.capturedPaths() + "]")
                onDone(Result.success(FeedPage(notes, "more", true)))
                return@awaitCapture
            }
            // 收藏/赞过等 SSR 只有默认 tab 数据的场景 allowSsr=false，
            // 否则超时兜底会把笔记 tab 内容冒充收藏返回。
            if (!allowSsr) {
                onDone(Result.failure(result.exceptionOrNull()
                    ?: NativeApiException(
                        NativeErrorKind.API, label + "-empty",
                        label + " 没截获到内容 paths=[" + bridge.capturedPaths() + "]"
                    )))
                return@awaitCapture
            }
            bridge.readInitialItems(ssrUrlPart) { obj ->
                val ssrNotes = obj?.optJSONArray("items")?.let { arr ->
                    val list = ArrayList<RudaNote>()
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { parseNote(it)?.let { n -> list.add(n) } }
                    }
                    list
                }.orEmpty()
                if (ssrNotes.isNotEmpty()) {
                    bridge.reportStage("解析 " + label + " SSR成功=" + ssrNotes.size)
                    onDone(Result.success(FeedPage(ssrNotes, "more", true)))
                } else {
                    onDone(Result.failure(result.exceptionOrNull()
                        ?: NativeApiException(
                            NativeErrorKind.API, label + "-empty",
                            label + " 没截获到内容 paths=[" + bridge.capturedPaths() + "]"
                        )))
                }
            }
        }
    }

    // 触发热搜：必须真 focus 到顶部搜索 input，trending 请求由
    // focus 事件触发；旧版点 search 容器 div，focus 不进输入框。
    private fun clickSearchBox(click: Boolean = true) {
        val js = """
(function(){
  try{
    if(location.pathname.indexOf('/explore')!==0) return 'wrong-page:'+location.pathname;
    var doClick=${if (click) "true" else "false"};
    function fire(el){
      ['pointerdown','mousedown','pointerup','mouseup'].forEach(function(t){
        try{el.dispatchEvent(new MouseEvent(t,{bubbles:true,cancelable:true,view:window}));}catch(e){}
      });
      if(doClick) el.click();
      if(el.focus) el.focus();
      try{el.dispatchEvent(new Event('focus',{bubbles:true}));}catch(e){}
    }
    var inputs=document.querySelectorAll('input');
    var best=null,bestScore=-1;
    for(var i=0;i<inputs.length;i++){
      var el=inputs[i];
      var r=el.getBoundingClientRect();
      if(r.width<60||r.height<=0||r.top>280||r.bottom<=0) continue;
      var hint=(el.getAttribute('placeholder')||'')+' '+String(el.className||'')+' '+
        String(el.parentElement&&el.parentElement.className||'');
      var score=0;
      if(hint.indexOf('搜索')>=0) score+=4;
      if(/search/i.test(hint)) score+=2;
      if(r.top<120) score+=1;
      if(score>bestScore){bestScore=score;best=el;}
    }
    if(best&&bestScore>0){
      fire(best);
      return 'focus-search score='+bestScore+' click='+doClick;
    }
    // 没找到 input：点搜索容器展开，再延迟 focus 展开后出现的 input。
    var boxes=document.querySelectorAll('[class*="search"]');
    for(var j=0;j<boxes.length;j++){
      var b=boxes[j],br=b.getBoundingClientRect();
      if(br.width>60&&br.height>0&&br.top<220){
        if(doClick) b.click();
        setTimeout(function(){
          var inp=b.querySelector('input')||document.querySelector('input');
          if(inp) inp.focus();
        },350);
        return 'clicked-search-box';
      }
    }
    return 'notfound-search inputs='+inputs.length;
  }catch(e){ return 'err:'+e; }
})()
"""
        bridge.evalJs(js) { result ->
            bridge.reportStage("点搜索框 " + result + " paths=[" + bridge.capturedPaths() + "]")
        }
    }

    // 深搜响应树里所有笔记对象（note_card/display_title 结构），去重。
    // 同 id 多次出现时合并补齐：主页收藏响应里浅层引用对象（只有
    // id+标题、无封面无 token）常先于完整 note_card 被扫到，旧版
    // seenIds 先到先得把封面/token 锁死为空，封面全黑且点不进详情。
    private fun parseNotesDeep(root: JSONObject): List<RudaNote> {
        val out = ArrayList<RudaNote>()
        val indexById = HashMap<String, Int>()
        val seen = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Any, Boolean>()
        )
        fun looksLikeNote(node: JSONObject): Boolean {
            val card = node.optJSONObject("note_card") ?: node.optJSONObject("note")
                ?: node.optJSONObject("card") ?: node
            return card.has("display_title") || card.has("cover") ||
                card.has("privacy") || card.has("is_private") ||
                card.has("visible_type") ||
                card.has("image_list") || card.has("images") ||
                card.has("note_id") || node.has("note_card") ||
                (card.has("title") && (card.has("interact_info") ||
                    card.has("user") || card.has("xsec_token") ||
                    node.has("xsec_token")))
        }
        fun mergeNote(old: RudaNote, new: RudaNote): RudaNote = old.copy(
            xsecToken = old.xsecToken.ifBlank { new.xsecToken },
            xsecSource = if (old.xsecToken.isNotBlank()) old.xsecSource
                else new.xsecSource,
            title = old.title.ifBlank { new.title },
            desc = old.desc.ifBlank { new.desc },
            coverUrl = old.coverUrl.ifBlank { new.coverUrl },
            coverWidth = if (old.coverWidth > 0) old.coverWidth else new.coverWidth,
            coverHeight = if (old.coverHeight > 0) old.coverHeight else new.coverHeight,
            imageUrls = old.imageUrls.ifEmpty { new.imageUrls },
            videoUrl = old.videoUrl.ifBlank { new.videoUrl },
            originVideoUrl = old.originVideoUrl.ifBlank { new.originVideoUrl },
            author = old.author.copy(
                id = old.author.id.ifBlank { new.author.id },
                name = old.author.name.ifBlank { new.author.name },
                avatar = old.author.avatar.ifBlank { new.author.avatar }
            ),
            likedCount = old.likedCount.ifBlank { new.likedCount },
            collectedCount = old.collectedCount.ifBlank { new.collectedCount },
            commentCount = old.commentCount.ifBlank { new.commentCount },
            isPrivate = old.isPrivate || new.isPrivate
        )
        fun walk(node: Any?, depth: Int) {
            if (node == null || depth > 8) return
            if (node is JSONObject) {
                if (!seen.add(node)) return
                if (looksLikeNote(node)) {
                    parseNote(node)?.let { note ->
                        // 私密/纯文字笔记可能无封面无标题，别误杀。
                        if (note.coverUrl.isNotBlank() || note.title.isNotBlank() ||
                            note.desc.isNotBlank() || note.imageUrls.isNotEmpty() ||
                            note.isPrivate) {
                            val at = indexById[note.id]
                            if (at == null) {
                                if (out.size < 80) {
                                    indexById[note.id] = out.size
                                    out.add(note)
                                }
                            } else {
                                out[at] = mergeNote(out[at], note)
                            }
                        }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) walk(node.opt(keys.next()), depth + 1)
            } else if (node is JSONArray) {
                if (!seen.add(node)) return
                for (i in 0 until node.length()) walk(node.opt(i), depth + 1)
            }
        }
        walk(root, 0)
        return out
    }

    private fun strField(obj: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val value = obj.opt(key) ?: continue
            // 对象/数组字段（如 last_message、cover）不能 toString 当文本，
            // 否则摘要会变成一坨 JSON 且 ifBlank 兜底永远不触发。
            if (value is JSONObject || value is JSONArray) continue
            val text = value.toString().trim()
            if (text.isNotBlank() && text != "null" && text != "0") return text
        }
        return ""
    }

    private fun parseHotWords(root: JSONObject): List<String> {
        val out = ArrayList<String>()
        val seen = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Any, Boolean>()
        )
        fun addWord(word: String) {
            val w = word.trim()
            if (w.length in 2..24 && w !in out && out.size < 20) out.add(w)
        }
        fun walk(node: Any?, depth: Int) {
            if (node == null || depth > 8 || out.size >= 20) return
            if (node is JSONObject) {
                if (!seen.add(node)) return
                // trending 实际结构多为 data.queries[].title，旧版只认
                // keyword/word/query 且数组键不含 queries，截到也全丢。
                addWord(strField(
                    node, "keyword", "word", "query", "search_word", "title"
                ))
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = node.opt(key)
                    if (value is JSONArray &&
                        (key.contains("trend") || key.contains("hot") ||
                            key.contains("keyword") || key.contains("word") ||
                            key.contains("queries") || key == "list" ||
                            key == "items")
                    ) {
                        for (i in 0 until value.length()) {
                            val item = value.opt(i)
                            if (item is String) addWord(item)
                            else if (item is JSONObject) addWord(
                                strField(
                                    item, "keyword", "word", "title", "name",
                                    "query", "search_word", "text", "label"
                                )
                            )
                        }
                    }
                    walk(value, depth + 1)
                }
            } else if (node is JSONArray) {
                if (!seen.add(node)) return
                for (i in 0 until node.length()) walk(node.opt(i), depth + 1)
            }
        }
        walk(root, 0)
        return out
    }

    private fun parseProducts(root: JSONObject): List<RudaProduct> {
        val out = ArrayList<RudaProduct>()
        val seenIds = HashSet<String>()
        val seen = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Any, Boolean>()
        )
        fun walk(node: Any?, depth: Int) {
            if (node == null || depth > 8 || out.size >= 60) return
            if (node is JSONObject) {
                if (!seen.add(node)) return
                val title = strField(node, "title", "name", "goods_name", "item_name")
                val price = strField(
                    node, "price", "sale_price", "discount_price", "final_price"
                )
                val cover = strField(node, "cover", "image", "pic_url", "image_url")
                    .ifBlank {
                        node.optJSONObject("cover")?.let { bestImageUrl(it) }.orEmpty()
                    }
                    .ifBlank {
                        node.optJSONArray("images")?.optString(0).orEmpty()
                    }
                val id = strField(node, "id", "goods_id", "item_id", "sku_id")
                // DOM 刮卡可能没刮到价：goods id 形态明确时无价也收，
                // 否则整批商品因缺价被丢弃（市集解析不出的一因）。
                val goodsId = id.matches(Regex("[0-9a-fA-F]{20,}"))
                if (title.isNotBlank() && cover.isNotBlank() &&
                    (price.isNotBlank() || goodsId) &&
                    seenIds.add(id.ifBlank { title })
                ) {
                    out.add(RudaProduct(
                        id = id.ifBlank { title },
                        title = title,
                        coverUrl = cover,
                        priceText = when {
                            price.isBlank() -> ""
                            price.startsWith("¥") -> price
                            else -> "¥" + price
                        },
                        shopName = strField(node, "shop_name", "seller_name", "brand_name")
                    ))
                }
                val keys = node.keys()
                while (keys.hasNext()) walk(node.opt(keys.next()), depth + 1)
            } else if (node is JSONArray) {
                if (!seen.add(node)) return
                for (i in 0 until node.length()) walk(node.opt(i), depth + 1)
            }
        }
        walk(root, 0)
        return out
    }

    // forceGroup：群消息接口（chats/group）整批标群；fallbackTitle：
    // 标题解析不到时的兜底（通知/消息/群聊按来源给）。
    private fun parseMessages(
        root: JSONObject,
        forceGroup: Boolean = false,
        fallbackTitle: String = "通知"
    ): List<RudaMessageItem> {
        val out = ArrayList<RudaMessageItem>()
        val seenIds = HashSet<String>()
        val seen = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Any, Boolean>()
        )
        fun nestedText(node: JSONObject, vararg holders: String): String {
            for (holder in holders) {
                val obj = node.optJSONObject(holder) ?: continue
                val text = strField(
                    obj, "content", "desc", "text", "title", "message",
                    "msg_content", "preview", "summary"
                )
                if (text.isNotBlank()) return text
                // 最后消息正文可能再嵌一层（message.content 等）。
                val deep = nestedText(obj, "message", "msg", "content_info")
                if (deep.isNotBlank()) return deep
            }
            return ""
        }
        // last_message 可能是 JSON 字符串（{"content":"..."}），
        // 直接当摘要会显示一坨 JSON，试着解出正文。
        fun cleanSummary(raw: String): String {
            val text = raw.trim()
            if (!text.startsWith("{")) return text
            val obj = runCatching { JSONObject(text) }.getOrNull() ?: return text
            val body = strField(obj, "content", "text", "desc", "message")
            if (body.isNotBlank()) return body
            // 非文本消息只给 type：映射成占位文案，别显示一坨 JSON。
            return when (strField(obj, "type", "msg_type", "message_type")
                .lowercase()) {
                "image", "pic", "photo", "1" -> "[图片]"
                "video", "2" -> "[视频]"
                "audio", "voice", "3" -> "[语音]"
                "emoji", "sticker", "4" -> "[表情]"
                "note", "card", "share" -> "[笔记]"
                else -> text
            }
        }
        fun userOf(node: JSONObject): JSONObject? {
            for (holder in listOf(
                "user", "user_info", "sender", "author", "from_user",
                "target_user", "peer", "peer_user", "receiver",
                "friend", "friend_info", "contact", "chat_user",
                "opposite_user", "other_user", "member", "owner",
                "userInfo", "fromUser", "targetUser", "peerUser",
                "chatUser", "oppositeUser", "otherUser", "groupInfo",
                "chatInfo", "toUser", "senderInfo", "receiverInfo",
                "friendInfo", "memberInfo", "basic_info", "basicInfo",
                "group", "group_info", "room", "chat_info",
                "conversation", "session", "target", "to_user"
            )) {
                node.optJSONObject(holder)?.let { return it }
            }
            // 群聊/会话成员数组：取第一个带昵称的成员作对方。
            for (holder in listOf("members", "users", "participants")) {
                val arr = node.optJSONArray(holder) ?: continue
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val inner = m.optJSONObject("user_info")
                        ?: m.optJSONObject("user") ?: m
                    if (parseUser(inner).name.isNotBlank()) return inner
                }
            }
            return null
        }
        fun walk(node: Any?, depth: Int) {
            if (node == null || depth > 8 || out.size >= 60) return
            if (node is JSONObject) {
                if (!seen.add(node)) return
                val user = userOf(node)
                val title = strField(
                    node, "title", "nickname", "name", "user_name",
                    "remark_name", "display_name", "chat_name", "group_name",
                    "groupName", "chatName", "room_name", "session_name",
                    "conversation_name", "target_name", "peer_name",
                    "nickName", "userName", "remarkName", "displayName",
                    "targetName", "peerName", "sender_name", "senderName",
                    "from_name", "opposite_name", "group_title"
                ).ifBlank { user?.let { parseUser(it).name }.orEmpty() }
                    .ifBlank {
                        user?.let {
                            strField(
                                it, "display_name", "remark_name",
                                "chat_name", "group_name", "title"
                            )
                        }.orEmpty()
                    }
                // 通知结构：正文在 comment_info.content，笔记在 item_info；
                // 私信结构（im/web/v3/chats，字段形态未实测）：会话对象
                // 深搜对方昵称/头像、last_message/last_msg 正文、时间、
                // 未读数，多种命名都认。只认顶层字段会整批解析为空。
                val summary = cleanSummary(strField(
                    node, "content", "desc", "text", "message", "last_message",
                    "last_msg", "last_message_content", "preview",
                    "comment_content", "action_desc", "action",
                    "lastMessage", "latest_message", "recent_message",
                    "preview_text", "abstract", "msg_preview", "msgContent",
                    "lastMsgContent", "lastMessageContent", "messageContent",
                    "contentText", "textContent", "digest", "subTitle",
                    "subtitle", "last_content", "lastContent"
                ).ifBlank {
                    nestedText(
                        node, "comment_info", "last_message", "last_msg",
                        "latest_message", "lastMessage", "recent_message",
                        "message", "msg", "msg_info", "lastMsg", "latestMessage",
                        "recentMessage", "msgInfo", "commentInfo", "itemInfo",
                        "item_info", "note_info", "note"
                    )
                })
                val id = strField(
                    node, "id", "message_id", "chat_id", "conversation_id",
                    "session_id", "notification_id", "target_id",
                    "chatId", "conversationId", "sessionId",
                    "group_id", "groupId", "room_id", "roomId",
                    "peer_id", "target_user_id", "friend_id", "cid",
                    "targetId", "peerId", "groupChatId", "im_chat_id",
                    "imChatId", "unique_id", "uniqueId"
                )
                // 消息形态键：纯用户对象（成员/对方资料本身）没有这些
                // 键，旧版靠 user!=null 把群成员逐个当会话冒出来；
                // 无消息键的节点只递归不建项。
                val hasMsgKeys = listOf(
                    "comment_info", "item_info", "chat_id", "chatId",
                    "conversation_id", "conversationId", "session_id",
                    "sessionId", "group_id", "groupId", "room_id",
                    "last_message", "last_msg", "lastMessage",
                    "latest_message", "recent_message", "unread_num",
                    "unread_count", "unreadCount", "unread_msg_count",
                    "action_desc", "comment_content", "notification_id",
                    "last_msg_time", "last_message_time", "msg_time",
                    "cid", "unreadMsgCount", "unreadMsgNum", "lastMsgTime",
                    "lastMessageTime", "msgTime", "targetUser",
                    "target_user", "peerUser", "lastMsg", "latestMessage",
                    "msgContent", "lastMsgContent"
                ).any { node.has(it) }
                val looksLikeMsg = hasMsgKeys ||
                    (user != null && summary.isNotBlank()) ||
                    (title.isNotBlank() && summary.isNotBlank())
                if (looksLikeMsg && (title.isNotBlank() || summary.isNotBlank()) &&
                    seenIds.add(id.ifBlank { title + summary })
                ) {
                    val itemInfo = node.optJSONObject("item_info")
                        ?: node.optJSONObject("note_info") ?: node.optJSONObject("note")
                    val commentInfo = node.optJSONObject("comment_info")
                    val lastMsg = node.optJSONObject("last_message")
                        ?: node.optJSONObject("last_msg")
                        ?: node.optJSONObject("latest_message")
                        ?: node.optJSONObject("lastMessage")
                        ?: node.optJSONObject("recent_message")
                    fun timeOf(obj: JSONObject?): Long {
                        if (obj == null) return 0L
                        for (key in listOf(
                            "update_time", "last_time", "time", "create_time",
                            "send_time", "msg_time", "timestamp", "ts",
                            "last_msg_time", "last_message_time",
                            "updateTime", "lastTime", "created_at",
                            "sendTime", "msgTime"
                        )) {
                            // 时间戳可能是字符串形态，optLong 读不到。
                            val v = obj.optLong(key).takeIf { it > 0 }
                                ?: obj.optString(key).trim()
                                    .toLongOrNull()?.takeIf { it > 0 }
                                ?: continue
                            return v
                        }
                        return 0L
                    }
                    val rawTime = timeOf(node).takeIf { it > 0 }
                        ?: timeOf(lastMsg).takeIf { it > 0 }
                        ?: timeOf(commentInfo)
                    val sortTime = when {
                        rawTime <= 0L -> 0L
                        rawTime < 100_000_000_000L -> rawTime * 1000L
                        else -> rawTime
                    }
                    val isGroup = forceGroup ||
                        node.optBoolean("is_group") ||
                        node.has("group_name") || node.has("groupName") ||
                        node.has("group_id") || node.has("groupId") ||
                        strField(node, "chat_type", "type", "session_type")
                            .lowercase().contains("group") ||
                        (node.optJSONArray("members")?.length() ?: 0) > 2
                    // xsec_token 不只在 item_info 直字段：通知结构里常
                    // 埋在 comment_info/item_info 深层或 link/url 的
                    // 查询串里，只取直字段会拿到空 token，详情导航
                    // 带空 token 官方页不发 feed/comment 请求，永久
                    // 卡「详情加载中/评论加载中」。整棵子树深搜。
                    fun deepXsec(obj: Any?, depth: Int): Pair<String, String> {
                        if (obj == null || depth > 6) return "" to ""
                        if (obj is JSONObject) {
                            var token = strField(obj, "xsec_token", "xsecToken")
                            var source = strField(obj, "xsec_source", "xsecSource")
                            for (key in listOf(
                                "link", "url", "href", "share_link",
                                "jump_url", "target_url", "redirect_url"
                            )) {
                                val link = obj.optString(key)
                                if (token.isBlank()) {
                                    token = Regex("[?&]xsec_token=([^&#]+)")
                                        .find(link)?.groupValues?.get(1).orEmpty()
                                }
                                if (source.isBlank()) {
                                    source = Regex("[?&]xsec_source=([^&#]+)")
                                        .find(link)?.groupValues?.get(1).orEmpty()
                                }
                            }
                            if (token.isNotBlank() && source.isNotBlank()) {
                                return token to source
                            }
                            val keys = obj.keys()
                            while (keys.hasNext()) {
                                val found = deepXsec(obj.opt(keys.next()), depth + 1)
                                if (token.isBlank()) token = found.first
                                if (source.isBlank()) source = found.second
                                if (token.isNotBlank() && source.isNotBlank()) break
                            }
                            return token to source
                        }
                        if (obj is JSONArray) {
                            var token = ""
                            var source = ""
                            for (i in 0 until obj.length()) {
                                val found = deepXsec(obj.opt(i), depth + 1)
                                if (token.isBlank()) token = found.first
                                if (source.isBlank()) source = found.second
                                if (token.isNotBlank() && source.isNotBlank()) break
                            }
                            return token to source
                        }
                        return "" to ""
                    }
                    val xsec = deepXsec(node, 0)
                    out.add(RudaMessageItem(
                        id = id.ifBlank { title + summary },
                        title = title.ifBlank {
                            if (isGroup) "群聊" else fallbackTitle
                        },
                        summary = summary.ifBlank { "查看详情" },
                        avatar = user?.let { parseUser(it).avatar }.orEmpty()
                            .ifBlank {
                                strField(
                                    node, "avatar", "avatar_url", "head_url",
                                    "head_image", "icon_url", "image",
                                    "group_avatar", "chat_avatar",
                                    "conversation_avatar", "room_avatar"
                                )
                            },
                        timeText = formatTime(rawTime),
                        unread = node.optBoolean("unread") ||
                            node.optInt("unread_count") > 0 ||
                            node.optInt("unreadCount") > 0 ||
                            node.optInt("unread_num") > 0 ||
                            node.optInt("unread_msg_count") > 0 ||
                            node.optInt("read_status", 1) == 0 ||
                            (node.has("is_read") && !node.optBoolean("is_read", true)) ||
                            (node.has("isRead") && !node.optBoolean("isRead", true)),
                        noteId = strField(node, "note_id", "noteId")
                            .ifBlank { itemInfo?.let { strField(it, "id", "note_id") }.orEmpty() }
                            .ifBlank { commentInfo?.let { strField(it, "note_id", "noteId") }.orEmpty() },
                        xsecToken = xsec.first,
                        xsecSource = xsec.second,
                        isGroup = isGroup,
                        sortTime = sortTime
                    ))
                }
                val keys = node.keys()
                while (keys.hasNext()) walk(node.opt(keys.next()), depth + 1)
            } else if (node is JSONArray) {
                if (!seen.add(node)) return
                for (i in 0 until node.length()) walk(node.opt(i), depth + 1)
            } else if (node is String) {
                // data/会话字段可能是 JSON 字符串形态，解开再走。
                val text = node.trim()
                if (text.startsWith("{")) {
                    runCatching { JSONObject(text) }.getOrNull()
                        ?.let { walk(it, depth + 1) }
                } else if (text.startsWith("[")) {
                    runCatching { JSONArray(text) }.getOrNull()
                        ?.let { walk(it, depth + 1) }
                }
            }
        }
        walk(root, 0)
        return out
    }

    private fun parseProfile(
        root: JSONObject,
        userId: String,
        expectedRedId: String = "",
        onMismatch: ((String) -> Unit)? = null
    ): RudaProfile? {
        // 关注/粉丝/获赞常在与 basicInfo 平级的 interactions 数组里，
        // 形如 [{type:follows,count:..},{type:fans,count:..}]，单独扫一遍；
        // 也可能是 interactions 对象或 basicInfo 上的直字段，全部兜底。
        // 候选资料按完整度评分取最优：状态树里浅层用户对象（只有昵称+
        // red_id、无头像无计数）常先出现，旧版先到先得把头像/计数锁死。
        var found: RudaProfile? = null
        var foundScore = -1
        // 跨候选补齐：最优候选可能只有昵称+计数无头像，头像在另一
        // 候选（basicInfo/images）里，整份取最优会把头像丢掉。
        var bestAvatar = ""
        var bestDesc = ""
        val counts = HashMap<String, String>()
        val seen = java.util.Collections.newSetFromMap(
            java.util.IdentityHashMap<Any, Boolean>()
        )
        fun countField(obj: JSONObject, vararg keys: String): String {
            for (key in keys) {
                val value = obj.opt(key) ?: continue
                if (value is JSONObject || value is JSONArray) continue
                val text = value.toString().trim()
                if (text.isNotBlank() && text != "null") return text
            }
            return ""
        }
        fun avatarOf(node: JSONObject): String {
            val direct = strField(
                node, "avatar", "avatar_url", "avatarUrl", "head_image",
                "headImage", "portrait", "icon", "avatar_uri", "head_url",
                "profile_image_url", "icon_url", "image_url"
            )
            if (direct.isNotBlank()) return normalizeRudaImageUrl(direct)
            val avatarObj = node.optJSONObject("avatar")
            if (avatarObj != null) {
                val url = bestImageUrl(avatarObj)
                if (url.isNotBlank()) return url
            }
            val images = node.optJSONArray("images")
            if (images != null && images.length() > 0) {
                val first = images.optJSONObject(0)
                if (first != null) return bestImageUrl(first)
                val text = images.optString(0)
                if (text.isNotBlank()) return normalizeRudaImageUrl(text)
            }
            val image = strField(node, "image")
            return if (image.isNotBlank()) normalizeRudaImageUrl(image) else ""
        }
        fun noteCounts(node: JSONObject) {
            val type = node.optString("type").lowercase()
            if (type.isNotBlank()) {
                val count = countField(node, "count", "num", "value", "total", "text")
                if (count.isNotBlank()) {
                    val key = when (type) {
                        "follows", "following", "follow", "follow_count" -> "follows"
                        "fans", "follower", "followers", "fan" -> "fans"
                        "interaction", "liked", "likes", "like",
                        "liked_and_collected" -> "interaction"
                        else -> ""
                    }
                    if (key.isNotBlank() && counts[key].isNullOrBlank()) {
                        counts[key] = count
                    }
                }
            }
            val interactions = node.optJSONObject("interactions")
            if (interactions != null) {
                val f = countField(interactions, "follows", "following", "follow")
                if (f.isNotBlank() && counts["follows"].isNullOrBlank()) {
                    counts["follows"] = f
                }
                val fans = countField(interactions, "fans", "follower", "followers")
                if (fans.isNotBlank() && counts["fans"].isNullOrBlank()) {
                    counts["fans"] = fans
                }
                val liked = countField(
                    interactions, "interaction", "liked", "likes", "like"
                )
                if (liked.isNotBlank() && counts["interaction"].isNullOrBlank()) {
                    counts["interaction"] = liked
                }
            }
        }
        fun walk(node: Any?, depth: Int) {
            if (node == null || depth > 8) return
            if (node is JSONObject) {
                if (!seen.add(node)) return
                noteCounts(node)
                val name = strField(
                    node, "nickname", "nick_name", "name", "user_name", "username"
                )
                if (name.isNotBlank()) {
                    val avatar = avatarOf(node)
                    val redId = strField(node, "red_id", "redId", "xhs_id")
                    val candidateId = strField(
                        node, "user_id", "userId", "userid", "userID", "id"
                    )
                    val following = countField(
                        node, "follows", "following", "following_count",
                        "follow_count", "followCount", "follow_num"
                    )
                    val follower = countField(
                        node, "fans", "follower", "followers", "follower_count",
                        "fans_count", "fan_count", "followerCount"
                    )
                    val liked = countField(
                        node, "liked", "likes", "liked_count", "like_count",
                        "interaction", "interaction_count",
                        "liked_and_collected_count"
                    )
                    val desc = strField(
                        node, "desc", "description", "bio", "signature", "intro"
                    )
                    // 必须像资料对象：有头像/red_id/计数/简介之一，
                    // 防把笔记作者浅层对象当主页资料。
                    val looksProfile = avatar.isNotBlank() ||
                        redId.isNotBlank() || following.isNotBlank() ||
                        follower.isNotBlank() || desc.isNotBlank()
                    // 身份校验：候选自带 id 必须与主页 uid 一致；本人
                    // 主页还必须 red_id 与 user/me 根部一致（无 red_id
                    // 时须 id 明示一致才算验过）。不一致候选直接丢弃，
                    // 不再把深搜到的他人资料安到目标 uid 头上。
                    val idMismatch = candidateId.isNotBlank() &&
                        candidateId != userId
                    val redMismatch = expectedRedId.isNotBlank() &&
                        redId.isNotBlank() && redId != expectedRedId
                    val unverifiedSelf = expectedRedId.isNotBlank() &&
                        redId.isBlank() && candidateId != userId
                    if (looksProfile && redMismatch) onMismatch?.invoke(redId)
                    if (looksProfile && !idMismatch && !redMismatch &&
                        !unverifiedSelf
                    ) {
                        if (bestAvatar.isBlank() && avatar.isNotBlank()) {
                            bestAvatar = avatar
                        }
                        if (bestDesc.isBlank() && desc.isNotBlank()) {
                            bestDesc = desc
                        }
                        val score = (if (candidateId == userId) 6 else 0) +
                            (if (expectedRedId.isNotBlank() &&
                                redId == expectedRedId) 6 else 0) +
                            (if (avatar.isNotBlank()) 4 else 0) +
                            (if (redId.isNotBlank()) 2 else 0) +
                            (if (following.isNotBlank()) 2 else 0) +
                            (if (follower.isNotBlank()) 2 else 0) +
                            (if (liked.isNotBlank()) 1 else 0) +
                            (if (desc.isNotBlank()) 1 else 0)
                        if (score > foundScore) {
                            foundScore = score
                            found = RudaProfile(
                                user = RudaUser(
                                    id = userId, name = name, avatar = avatar
                                ),
                                redId = redId.ifBlank { expectedRedId },
                                desc = desc,
                                followingCount = following,
                                followerCount = follower,
                                likedCount = liked,
                                isSelf = expectedRedId.isNotBlank(),
                                isFollowing = when {
                                    node.has("is_following") ->
                                        node.optBoolean("is_following")
                                    node.has("isFollowing") ->
                                        node.optBoolean("isFollowing")
                                    node.has("followed") ->
                                        node.optBoolean("followed")
                                    node.opt("following") is Boolean ->
                                        node.optBoolean("following")
                                    node.has("follow_status") ->
                                        node.optInt("follow_status") > 0
                                    node.has("followStatus") ->
                                        node.optInt("followStatus") > 0
                                    else -> null
                                }
                            )
                        }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) walk(node.opt(keys.next()), depth + 1)
            } else if (node is JSONArray) {
                if (!seen.add(node)) return
                for (i in 0 until node.length()) walk(node.opt(i), depth + 1)
            }
        }
        walk(root, 0)
        val domAvatar = normalizeRudaImageUrl(root.optString("dom_avatar"))
        val base = found ?: return null
        return base.copy(
            user = base.user.copy(
                avatar = base.user.avatar.ifBlank { bestAvatar }
                    .ifBlank { domAvatar }
            ),
            desc = base.desc.ifBlank { bestDesc },
            followingCount = base.followingCount.ifBlank { counts["follows"].orEmpty() },
            followerCount = base.followerCount.ifBlank { counts["fans"].orEmpty() },
            likedCount = base.likedCount.ifBlank { counts["interaction"].orEmpty() }
        )
    }

    fun setLiked(note: RudaNote, liked: Boolean, onDone: (Result<Boolean>) -> Unit) {
        markUserCall()
        clickOfficial(note, "like", liked, onDone = onDone)
    }

    fun setCollected(note: RudaNote, collected: Boolean, onDone: (Result<Boolean>) -> Unit) {
        markUserCall()
        clickOfficial(note, "collect", collected, onDone = onDone)
    }

    // 关注/取关：导航官方主页点关注按钮（官方自己发请求），
    // DOM 文案变化确认；取关弹确认框时再点「取消关注」。
    fun setFollowing(userId: String, target: Boolean, onDone: (Result<Boolean>) -> Unit) {
        markUserCall()
        val label = if (target) "关注" else "取关"
        if (!writeInFlight.add("follow")) {
            onDone(Result.failure(NativeApiException(
                NativeErrorKind.API, "busy", "上一条关注还在处理")))
            return
        }
        val handler = Handler(Looper.getMainLooper())
        val startedAt = System.currentTimeMillis()
        var done = false
        fun finish(result: Result<Boolean>) {
            if (done) return
            done = true
            writeInFlight.remove("follow")
            onDone(result)
        }
        fun poll() {
            if (done) return
            bridge.evalJs("window.__rudaFollowState||''") { state ->
                if (done) return@evalJs
                when {
                    state == "already" || state == "dom-changed" -> {
                        bridge.reportStage(label + " DOM确认 " + state)
                        finish(Result.success(target))
                    }
                    state.startsWith("fail:") -> finish(Result.failure(
                        NativeApiException(NativeErrorKind.API, "follow",
                            label + "失败 " + state.removePrefix("fail:") +
                                " paths=[" + bridge.capturedPaths() + "]")))
                    System.currentTimeMillis() - startedAt > 18_000L ->
                        finish(Result.failure(NativeApiException(
                            NativeErrorKind.API, "timeout",
                            label + "超时 state=" + state)))
                    else -> handler.postDelayed({ poll() }, 800L)
                }
            }
        }
        bridge.freshNavigate(
            "https://www.xiaohongshu.com/user/profile/" + userId,
            "profile:" + userId
        )
        handler.postDelayed({
            bridge.evalJs(followJs(target))
            handler.postDelayed({ poll() }, 900L)
        }, 2_500L)
    }

    private fun followJs(target: Boolean): String {
        return """
(function(){
  var target=${'$'}{if (target) "true" else "false"};
  function setState(s){window.__rudaFollowState=s;
    try{RudaSignBridge.onStage('关注 '+s);}catch(e){}}
  setState('working');
  function visible(el){if(!el)return false;
    var r=el.getBoundingClientRect();
    if(r.width<=0||r.height<=0||r.bottom<=0||r.top>window.innerHeight)return false;
    var st=getComputedStyle(el);
    return st.display!=='none'&&st.visibility!=='hidden';}
  function fire(el){
    ['pointerdown','mousedown','pointerup','mouseup','click'].forEach(function(t){
      try{el.dispatchEvent(new MouseEvent(t,{bubbles:true,cancelable:true}));}catch(e){}
    });
    try{el.click();}catch(e){}
  }
  function findBtn(){
    var texts=['关注','已关注','互相关注','回关'];
    var best=null,bestArea=1e18;
    var nodes=document.querySelectorAll('button,a,div,span');
    for(var i=0;i<nodes.length;i++){
      var el=nodes[i];
      if(!visible(el))continue;
      var t=(el.innerText||el.textContent||'').trim();
      if(texts.indexOf(t)<0)continue;
      var r=el.getBoundingClientRect();
      var area=r.width*r.height;
      if(area<bestArea){bestArea=area;best={el:el,text:t};}
    }
    return best;
  }
  function isFollowingText(t){return t==='已关注'||t==='互相关注';}
  var tries=0;
  function attempt(){
    tries++;
    var found=findBtn();
    if(!found){
      if(tries<10){setTimeout(attempt,700);}
      else setState('fail:notfound');
      return;
    }
    if(isFollowingText(found.text)===target){setState('already');return;}
    fire(found.el);
    setTimeout(function(){
      // 取关确认框：点「取消关注」确认钮。
      if(!target){
        var nodes=document.querySelectorAll('button,a,div,span');
        for(var i=0;i<nodes.length;i++){
          var el=nodes[i];
          if(!visible(el))continue;
          var t=(el.innerText||el.textContent||'').trim();
          if(t==='取消关注'){fire(el);break;}
        }
      }
      setTimeout(function(){
        var now=findBtn();
        if(now&&isFollowingText(now.text)===target)setState('dom-changed');
        else if(tries<4)attempt();
        else setState('fail:nochange '+(now?now.text:'none'));
      },1200);
    },900);
  }
  attempt();
})();
"""
    }

    // 自己笔记判定：作者 id 与 user/me 校验过的本人 uid 一致。
    // 本人 uid 先吃缓存（进过「我」页即有），没有再吃缓冲里最新
    // 一条 user/me 根部解析并回填缓存；两处都没有判非自己，
    // 详情页不亮删除入口，宁可不给也不误删他人笔记。
    fun selfUid(): String {
        bridge.cachedSelfIdentity()?.let { return it.uid }
        val peeked = bridge.peekCapture("user/me")
            ?.let { parseSelfIdentity(it, "user/me缓冲") }
        if (peeked != null) {
            bridge.rememberSelfIdentity(peeked)
            return peeked.uid
        }
        return ""
    }

    fun isOwnNote(note: RudaNote): Boolean =
        note.author.id.isNotBlank() && note.author.id == selfUid()

    // 删除入口探针：只报 id 前 8 位，截图/日志即可定位判定结果。
    fun ownNoteDiag(note: RudaNote): String =
        "own=" + isOwnNote(note) + " author=" + note.author.id.take(8) +
            " self=" + selfUid().take(8) + " note=" + note.id.take(8)

    // 删除自己笔记：劫持路线不组装请求。官方网页详情页没有删除
    // 入口，删除在创作中心笔记管理（卡片悬停删除钮加确认弹窗，
    // 官方自己发 POST /api/galaxy/creator/note/delete）。桥页进
    // 笔记管理，页内按 noteId 或唯一标题定位卡片，代点删除与
    // 官方确认，截获删除响应确认；DOM 卡片消失/成功提示兜底。
    // 标题重名多张卡片直接判死不点，防误删同名笔记。
    fun deleteOwnNote(note: RudaNote, onDone: (Result<Boolean>) -> Unit) {
        markUserCall()
        if (!isOwnNote(note)) {
            bridge.reportStage("删除笔记 拒绝 非自己笔记 " + ownNoteDiag(note))
            onDone(Result.failure(NativeApiException(
                NativeErrorKind.API, "not-own", "不是自己的笔记，不能删除")))
            return
        }
        if (!writeInFlight.add("delete")) {
            onDone(Result.failure(NativeApiException(
                NativeErrorKind.API, "busy", "上一条删除还在处理")))
            return
        }
        lastWriteAt = System.currentTimeMillis()
        // 删除独占桥：markUserCall 白名单保留的详情/评论 waiter
        // retrigger 会把桥拉回 explore/<noteId>（ruda-26 真机
        // 笔记管理页没打开、href 停在 explore/6… 即此），删除
        // 期间全部作废，只留删除自己的 waiter。
        bridge.cancelWaitersExcept(listOf("note/delete"))
        val handler = Handler(Looper.getMainLooper())
        val startedAt = System.currentTimeMillis()
        val waitPath = "/api/galaxy/creator/note/delete"
        var done = false
        var hitPath = ""
        var confirmedAt = 0L
        var lastState = ""
        var lastHref = ""
        var directInjected = false
        var domInjected = false
        var domInjectAt = 0L
        var renavigated = false
        var fallbackAt = 0L
        var failApiDetail = ""
        var directAttempts = 0
        var directRetryAt = 0L
        var captureErrorAt = 0L
        var captureErrorDetail = ""
        var domRenavigated = false
        // 硬看门狗独立于 evalJs 回调，到点必收尾带最后状态/页面。
        lateinit var watchdog: Runnable
        fun finish(result: Result<Boolean>) {
            if (done) return
            done = true
            handler.removeCallbacks(watchdog)
            writeInFlight.remove("delete")
            bridge.cancelCapture(waitPath)
            if (result.isSuccess) bridge.clearSelfProfileCache()
            handler.post { onDone(result) }
        }
        fun fail(code: String, message: String) =
            finish(Result.failure(NativeApiException(
                NativeErrorKind.API, code, message)))
        watchdog = Runnable {
            if (!done) {
                bridge.reportStage("删除笔记 看门狗超时 state=" + lastState +
                    " href=" + lastHref.substringBefore('?') +
                    " direct=" + directInjected + " dom=" + domInjected +
                    " paths=[" + bridge.capturedPaths() + "]")
                fail("watchdog",
                    (if (failApiDetail.isNotBlank()) failApiDetail + " " else "") +
                        "删除超时未确认（可能已删，去主页核对）state=" +
                        lastState.ifBlank { "(空)" } +
                        " href=" + lastHref.substringBefore('?').take(80) +
                        " paths=[" + bridge.capturedPaths() + "]")
            }
        }
        handler.postDelayed(watchdog, 55_000L)
        bridge.reportStage("删除笔记 开始 " + ownNoteDiag(note) +
            " title=" + note.title.take(20))
        fun injectDirectJs() {
            directInjected = true
            directAttempts++
            bridge.reportStage("删除笔记 注入直调接口")
            bridge.evalJs(deleteDirectJs(note)) { receipt ->
                bridge.reportStage("删除笔记 直调回执 " +
                    receipt.ifBlank { "(空)" })
            }
        }
        fun injectDomJs() {
            domInjected = true
            domInjectAt = System.currentTimeMillis()
            bridge.reportStage("删除笔记 注入代点兜底")
            bridge.evalJs(deleteOwnNoteJs(note)) { receipt ->
                bridge.reportStage("删除笔记 代点回执 " +
                    receipt.ifBlank { "(空)" })
            }
        }
        fun startDomFallback(reason: String) {
            if (domInjected || fallbackAt != 0L) return
            if (reason.startsWith("fail-api")) failApiDetail = reason
            fallbackAt = System.currentTimeMillis()
            bridge.reportStage("删除笔记 直调失败转代点 " + reason)
            bridge.freshNavigate(
                "https://creator.xiaohongshu.com/new/note-manager" +
                    "?source=official",
                "delete-note:" + note.id
            )
        }
        // 直调失败分流：瞬态（页面被带走 fetch 中断、a1 没读到、
        // 风控/5xx）重导航发布页重试一次；确定性失败（404/业务
        // code）直接转代点。fail-api 详情全程保留进最终文案。
        fun handleDirectFail(detail: String) {
            if (fallbackAt != 0L || domInjected) return
            captureErrorAt = 0L
            failApiDetail = detail
            val transient = detail.contains("err=") ||
                detail.contains("no-a1") || detail.contains("no-subtle") ||
                detail.contains("http=461") || detail.contains("http=471") ||
                detail.contains("http=5")
            if (transient && directAttempts < 2) {
                directInjected = false
                directRetryAt = System.currentTimeMillis()
                lastState = ""
                bridge.reportStage("删除笔记 直调瞬态失败重试 " + detail)
                bridge.freshNavigate(
                    "https://creator.xiaohongshu.com/publish/publish" +
                        "?source=official",
                    "delete-note:" + note.id
                )
            } else {
                startDomFallback(detail)
            }
        }
        // 轮询由 handler 自驱动续命，不等 evalJs 回调。
        // 落点选发布页（真机已证创作中心能进）：直调删除接口同源
        // 发出；旧版直达笔记管理被窄视口重定向回 www 主页，
        // 代点 JS 注入在主页上永远找不到卡片。
        fun pollState() {
            if (done) return
            handler.postDelayed({ pollState() }, 900L)
            bridge.evalJs(
                "location.href+'|'+(window.__rudaDeleteState||'')+" +
                    "'|'+window.innerWidth"
            ) { raw ->
                if (done) return@evalJs
                val parts = raw.split('|')
                val href = parts.getOrElse(0) { "" }
                val state = parts.getOrElse(1) { "" }
                val innerWidth = parts.getOrElse(2) { "" }
                lastHref = href
                if (state != lastState) {
                    lastState = state
                    if (state.isNotBlank()) {
                        bridge.reportStage("删除笔记 状态 " + state +
                            " innerW=" + innerWidth)
                    }
                }
                val now = System.currentTimeMillis()
                val onCreator = href.contains("creator.xiaohongshu.com")
                when {
                    state.startsWith("done-api") ||
                        state.startsWith("done-dom") -> {
                        bridge.reportStage("删除笔记 确认 " + state +
                            " paths=[" + bridge.capturedPaths() + "]")
                        finish(Result.success(true))
                    }
                    state.startsWith("fail-api:") ->
                        handleDirectFail(state)
                    state.startsWith("fail:") -> fail(
                        "delete-" + state.removePrefix("fail:")
                            .substringBefore(":"),
                        (if (failApiDetail.isNotBlank())
                            failApiDetail + " " else "") +
                            "删除失败 " + state.removePrefix("fail:") +
                            " href=" + href.substringBefore('?').take(80) +
                            " paths=[" + bridge.capturedPaths() + "]")
                    state.startsWith("clicked-confirm") -> {
                        if (confirmedAt == 0L) confirmedAt = now
                        if (now - confirmedAt > 12_000L) {
                            fail("no-response",
                                (if (failApiDetail.isNotBlank())
                                    failApiDetail + " " else "") +
                                    "点了官方确认删除但无响应 " + state +
                                    " paths=[" + bridge.capturedPaths() + "]")
                        }
                    }
                    href.contains("login") && state.isBlank() &&
                        now - startedAt > 6_000L ->
                        fail("login", "创作中心要重新登录 " +
                            href.substringBefore('?'))
                    // 截获先报错但 JS 状态没跟上：等 6s 还没 fail-api
                    // 就按截获详情走直调失败分流，不干等看门狗。
                    captureErrorAt != 0L && fallbackAt == 0L &&
                        !state.startsWith("done") &&
                        now - captureErrorAt > 6_000L ->
                        handleDirectFail("fail-api:capture " +
                            captureErrorDetail)
                    // 直调：进创作中心任意页即可同源发接口。
                    onCreator && !directInjected && fallbackAt == 0L &&
                        state.isBlank() && now - startedAt > 1_500L &&
                        (directRetryAt == 0L ||
                            now - directRetryAt > 2_500L) ->
                        injectDirectJs()
                    // 代点兜底：笔记管理页到了再注入；状态残留
                    // fail-api 说明注入还没跑，注入后状态会被覆盖。
                    onCreator && href.contains("note-manager") &&
                        fallbackAt != 0L && !domInjected &&
                        now - fallbackAt > 2_500L ->
                        injectDomJs()
                    onCreator && href.contains("note-manager") &&
                        domInjected && state.isBlank() &&
                        now - domInjectAt > 6_000L ->
                        injectDomJs()
                    // 被重定向出创作中心：重导航一次发布页，
                    // 再出就带 innerWidth 判死供截图定位。
                    !onCreator && href.isNotBlank() &&
                        now - startedAt > 7_000L && fallbackAt == 0L -> {
                        if (!renavigated) {
                            renavigated = true
                            bridge.reportStage("删除笔记 被重定向 " +
                                href.substringBefore('?') +
                                " innerW=" + innerWidth + " 重导航发布页")
                            bridge.freshNavigate(
                                "https://creator.xiaohongshu.com" +
                                    "/publish/publish?source=official",
                                "delete-note:" + note.id
                            )
                        } else if (now - startedAt > 16_000L) {
                            fail("redirected",
                                (if (failApiDetail.isNotBlank())
                                    failApiDetail + " " else "") +
                                    "创作中心进不去被重定向 " +
                                    href.substringBefore('?').take(80) +
                                    " innerW=" + innerWidth)
                        }
                    }
                    fallbackAt != 0L && !onCreator && href.isNotBlank() &&
                        now - fallbackAt > 5_000L && !domRenavigated -> {
                        domRenavigated = true
                        domInjected = false
                        fallbackAt = now
                        bridge.reportStage("删除笔记 代点被重定向 " +
                            href.substringBefore('?') +
                            " innerW=" + innerWidth + " 重导航笔记管理")
                        bridge.freshNavigate(
                            "https://creator.xiaohongshu.com" +
                                "/new/note-manager?source=official",
                            "delete-note:" + note.id
                        )
                    }
                    fallbackAt != 0L && !onCreator &&
                        now - fallbackAt > 14_000L ->
                        fail("page-not-loaded",
                            (if (failApiDetail.isNotBlank())
                                failApiDetail + " " else "") +
                                "笔记管理页没打开 " +
                                href.substringBefore('?').take(80) +
                                " innerW=" + innerWidth +
                                " state=" + lastState)
                }
            }
        }
        bridge.awaitCapture(
            path = waitPath,
            match = { cap ->
                val ok = cap.at >= startedAt - 500L &&
                    (cap.reqBody.isBlank() || cap.reqBody.contains(note.id) ||
                        cap.url.contains(note.id))
                if (ok) hitPath = cap.path
                ok
            },
            retrigger = false,
            trigger = {
                bridge.freshNavigate(
                    "https://creator.xiaohongshu.com/publish/publish" +
                        "?source=official",
                    "delete-note:" + note.id
                )
                handler.postDelayed({ pollState() }, 1_200L)
            },
            pathMatch = { path ->
                val p = path.lowercase()
                p.contains("note/delete") || p.contains("delete_note") ||
                    (p.contains("/api/galaxy/") && p.contains("delete"))
            },
            timeoutMs = 52_000L,
            expectTag = "delete-note:" + note.id
        ) { result ->
            if (done) return@awaitCapture
            result.onSuccess {
                bridge.reportStage("删除笔记 截获确认 hit=" + hitPath)
                finish(Result.success(true))
            }.onFailure { error ->
                // 接口明确报错：直调阶段转代点兜底，代点阶段才判死；
                // 纯超时交给 pollState 与硬看门狗收尾。
                val apiError = error as? NativeApiException
                if (apiError == null ||
                    apiError.kind != NativeErrorKind.TIMEOUT) {
                    if (fallbackAt == 0L && !domInjected) {
                        // 不立刻转代点：等 JS fail-api 详情到齐由
                        // poll 分流（重试/代点），详情不丢。
                        if (captureErrorAt == 0L) {
                            captureErrorAt = System.currentTimeMillis()
                            captureErrorDetail =
                                (error.message ?: "").take(100)
                            bridge.reportStage("删除笔记 截获报错 " +
                                captureErrorDetail)
                        }
                    } else if (domInjected) {
                        finish(Result.failure(NativeApiException(
                            NativeErrorKind.API, "delete-capture",
                            (if (failApiDetail.isNotBlank())
                                failApiDetail + " " else "") +
                                (error.message ?: "删除截获报错"))))
                    }
                }
            }
        }
    }

    // 直调删除接口：创作中心签名 XYW_（MD5(url=path+JSON) 后
    // AES-128-CBC 固定 key/iv 加密信封，a1 cookie 参与），页内
    // WebCrypto 算 AES、同源 fetch 发出，官方 cookie 天然带上。
    // 每步探针：a1 长度/签名/HTTP/响应 code，失败回 fail-api
    // 由原生转 DOM 代点兜底，不假装成功。
    private fun deleteDirectJs(note: RudaNote): String {
        // a1 在 creator 域 document.cookie 未必读得到（域作用域/
        // httpOnly），原生 CookieManager 兜底传入，只报长度不报值。
        val nativeA1 = listOf(
            "https://creator.xiaohongshu.com",
            "https://www.xiaohongshu.com"
        ).firstNotNullOfOrNull { url ->
            CookieManager.getInstance().getCookie(url)
                ?.split(';')?.map { it.trim() }
                ?.firstOrNull { it.startsWith("a1=") }
                ?.removePrefix("a1=")?.takeIf { it.isNotBlank() }
        } ?: ""
        return """
(function(){
  var noteId=${JSONObject.quote(note.id)};
  var nativeA1=${JSONObject.quote(nativeA1)};
  function setState(s){
    window.__rudaDeleteState=s;
    try{RudaSignBridge.onStage('删除笔记 '+s);}catch(e){}
  }
  setState('working:direct');
  function md5cycle(x,k){var a=x[0],b=x[1],c=x[2],d=x[3];
    function ff(a,b,c,d,x,s,t){a=(a+((b&c)|(~b&d))+x+t)|0;
      return (((a<<s)|(a>>>(32-s)))+b)|0;}
    function gg(a,b,c,d,x,s,t){a=(a+((b&d)|(c&~d))+x+t)|0;
      return (((a<<s)|(a>>>(32-s)))+b)|0;}
    function hh(a,b,c,d,x,s,t){a=(a+(b^c^d)+x+t)|0;
      return (((a<<s)|(a>>>(32-s)))+b)|0;}
    function ii(a,b,c,d,x,s,t){a=(a+(c^(b|~d))+x+t)|0;
      return (((a<<s)|(a>>>(32-s)))+b)|0;}
    a=ff(a,b,c,d,k[0],7,-680876936);d=ff(d,a,b,c,k[1],12,-389564586);
    c=ff(c,d,a,b,k[2],17,606105819);b=ff(b,c,d,a,k[3],22,-1044525330);
    a=ff(a,b,c,d,k[4],7,-176418897);d=ff(d,a,b,c,k[5],12,1200080426);
    c=ff(c,d,a,b,k[6],17,-1473231341);b=ff(b,c,d,a,k[7],22,-45705983);
    a=ff(a,b,c,d,k[8],7,1770035416);d=ff(d,a,b,c,k[9],12,-1958414417);
    c=ff(c,d,a,b,k[10],17,-42063);b=ff(b,c,d,a,k[11],22,-1990404162);
    a=ff(a,b,c,d,k[12],7,1804603682);d=ff(d,a,b,c,k[13],12,-40341101);
    c=ff(c,d,a,b,k[14],17,-1502002290);b=ff(b,c,d,a,k[15],22,1236535329);
    a=gg(a,b,c,d,k[1],5,-165796510);d=gg(d,a,b,c,k[6],9,-1069501632);
    c=gg(c,d,a,b,k[11],14,643717713);b=gg(b,c,d,a,k[0],20,-373897302);
    a=gg(a,b,c,d,k[5],5,-701558691);d=gg(d,a,b,c,k[10],9,38016083);
    c=gg(c,d,a,b,k[15],14,-660478335);b=gg(b,c,d,a,k[4],20,-405537848);
    a=gg(a,b,c,d,k[9],5,568446438);d=gg(d,a,b,c,k[14],9,-1019803690);
    c=gg(c,d,a,b,k[3],14,-187363961);b=gg(b,c,d,a,k[8],20,1163531501);
    a=gg(a,b,c,d,k[13],5,-1444681467);d=gg(d,a,b,c,k[2],9,-51403784);
    c=gg(c,d,a,b,k[7],14,1735328473);b=gg(b,c,d,a,k[12],20,-1926607734);
    a=hh(a,b,c,d,k[5],4,-378558);d=hh(d,a,b,c,k[8],11,-2022574463);
    c=hh(c,d,a,b,k[11],16,1839030562);b=hh(b,c,d,a,k[14],23,-35309556);
    a=hh(a,b,c,d,k[1],4,-1530992060);d=hh(d,a,b,c,k[4],11,1272893353);
    c=hh(c,d,a,b,k[7],16,-155497632);b=hh(b,c,d,a,k[10],23,-1094730640);
    a=hh(a,b,c,d,k[13],4,681279174);d=hh(d,a,b,c,k[0],11,-358537222);
    c=hh(c,d,a,b,k[3],16,-722521979);b=hh(b,c,d,a,k[6],23,76029189);
    a=hh(a,b,c,d,k[9],4,-640364487);d=hh(d,a,b,c,k[12],11,-421815835);
    c=hh(c,d,a,b,k[15],16,530742520);b=hh(b,c,d,a,k[2],23,-995338651);
    a=ii(a,b,c,d,k[0],6,-198630844);d=ii(d,a,b,c,k[7],10,1126891415);
    c=ii(c,d,a,b,k[14],15,-1416354905);b=ii(b,c,d,a,k[5],21,-57434055);
    a=ii(a,b,c,d,k[12],6,1700485571);d=ii(d,a,b,c,k[3],10,-1894986606);
    c=ii(c,d,a,b,k[10],15,-1051523);b=ii(b,c,d,a,k[1],21,-2054922799);
    a=ii(a,b,c,d,k[8],6,1873313359);d=ii(d,a,b,c,k[15],10,-30611744);
    c=ii(c,d,a,b,k[6],15,-1560198380);b=ii(b,c,d,a,k[13],21,1309151649);
    a=ii(a,b,c,d,k[4],6,-145523070);d=ii(d,a,b,c,k[11],10,-1120210379);
    c=ii(c,d,a,b,k[2],15,718787259);b=ii(b,c,d,a,k[9],21,-343485551);
    x[0]=(a+x[0])|0;x[1]=(b+x[1])|0;x[2]=(c+x[2])|0;x[3]=(d+x[3])|0;}
  function md5blk(s){var md5blks=[],i;
    for(i=0;i<64;i+=4){md5blks[i>>2]=s.charCodeAt(i)+(s.charCodeAt(i+1)<<8)+
      (s.charCodeAt(i+2)<<16)+(s.charCodeAt(i+3)<<24);}
    return md5blks;}
  function md5(s){
    var n=s.length,state=[1732584193,-271733879,-1732584194,271733878],i;
    for(i=64;i<=n;i+=64){md5cycle(state,md5blk(s.substring(i-64,i)));}
    s=s.substring(i-64);
    var tail=new Array(16).fill(0);
    for(i=0;i<s.length;i++){tail[i>>2]|=s.charCodeAt(i)<<((i%4)<<3);}
    tail[i>>2]|=0x80<<((i%4)<<3);
    if(i>55){md5cycle(state,tail);tail=new Array(16).fill(0);}
    tail[14]=n*8;md5cycle(state,tail);
    var hex='';
    for(i=0;i<4;i++){for(var j=0;j<4;j++){
      var b=(state[i]>>(j*8))&0xff;
      hex+=(b<16?'0':'')+b.toString(16);}}
    return hex;}
  function cookieVal(name){
    var m=document.cookie.match(new RegExp('(^|; )'+name+'=([^;]*)'));
    return m?decodeURIComponent(m[2]):'';}
  function b64(bytes){
    var bin='';bytes.forEach(function(b){bin+=String.fromCharCode(b);});
    return btoa(bin);}
  (async function(){
    try{
      var a1=cookieVal('a1')||nativeA1;
      setState('working:direct a1len='+a1.length+
        ' a1src='+(cookieVal('a1')?'cookie':'native')+
        ' href='+location.pathname);
      if(!a1){setState('fail-api:no-a1');return;}
      if(!window.crypto||!crypto.subtle){
        setState('fail-api:no-subtle');return;}
      var api='/api/galaxy/creator/note/delete';
      var data={note_id:noteId};
      var body=JSON.stringify(data);
      var x1=md5('url='+api+body);
      var x4=Date.now();
      var plain='x1='+x1+';x2=0|0|0|1|0|0|1|0|0|0|1|0|0|0|0|1|0|0|0'+
        ';x3='+a1+';x4='+x4+';';
      var enc=new TextEncoder();
      var key=await crypto.subtle.importKey('raw',
        enc.encode('7cc4adla5ay0701v'),{name:'AES-CBC'},false,['encrypt']);
      var cipher=await crypto.subtle.encrypt(
        {name:'AES-CBC',iv:enc.encode('4uzjr7mbsibcaldp')},key,
        enc.encode(btoa(plain)));
      var payload=Array.from(new Uint8Array(cipher)).map(function(b){
        return (b<16?'0':'')+b.toString(16);}).join('');
      var envelope={signSvn:'56',signType:'x2',appId:'ugc',
        signVersion:'1',payload:payload};
      var xs='XYW_'+btoa(JSON.stringify(envelope));
      setState('working:direct signed x1='+x1.slice(0,8));
      var resp=await fetch(api,{method:'POST',credentials:'include',
        headers:{'content-type':'application/json;charset=UTF-8',
          'x-s':xs,'x-t':String(x4)},
        body:body});
      var text=await resp.text();
      var code='',msg='';
      try{var j=JSON.parse(text);code=j.code;
        msg=j.msg||j.message||'';}catch(e){}
      setState('working:direct http='+resp.status+' code='+code+
        ' msg='+String(msg).slice(0,40));
      if(resp.status===200&&(code===0||code===200||code==='0')){
        setState('done-api:http='+resp.status+' code='+code);
      }else{
        setState('fail-api:http='+resp.status+' code='+code+
          ' msg='+String(msg).slice(0,60)+
          ' body='+text.slice(0,80).replace(/[|\s]+/g,' '));
      }
    }catch(e){
      setState('fail-api:err='+String(e&&e.message||e).slice(0,80));
    }
  })();
  return 'started';
})()
"""
    }

    // 页内删除状态机：定位卡片（noteId 优先，标题须唯一）到悬停
    // 删除钮（或更多菜单里的删除）到官方确认弹窗到卡片消失。
    // 状态写 window.__rudaDeleteState 并回报诊断探针：
    // working / found:* / clicked-* / done-dom:* / fail:*
    private fun deleteOwnNoteJs(note: RudaNote): String {
        return """
(function(){
  var noteId=${JSONObject.quote(note.id)};
  var title=${JSONObject.quote(note.title.trim())};
  function setState(s){
    window.__rudaDeleteState=s;
    try{RudaSignBridge.onStage('删除笔记 '+s);}catch(e){}
  }
  setState('working');
  function norm(t){return String(t||'').replace(/\s+/g,'').trim();}
  var titleNorm=norm(title);
  function rendered(el){
    if(!el) return false;
    var r=el.getBoundingClientRect();
    if(r.width<=0||r.height<=0) return false;
    var st=getComputedStyle(el);
    return st.display!=='none'&&st.visibility!=='hidden';
  }
  function attrsOf(el){
    var parts=[String(el.className&&el.className.baseVal!==undefined
      ?el.className.baseVal:el.className||''),String(el.id||'')];
    ['aria-label','title','data-testid','data-type','data-action','role']
      .forEach(function(a){
        try{parts.push(String(el.getAttribute(a)||''));}catch(e){}
      });
    return parts.join(' ').toLowerCase();
  }
  function tap(el){
    try{el.scrollIntoView({block:'center'});}catch(e){}
    var r=el.getBoundingClientRect();
    var x=r.left+r.width/2,y=r.top+r.height/2;
    ['pointerdown','mousedown','pointerup','mouseup'].forEach(function(t){
      try{
        var ev=(t.indexOf('pointer')===0&&window.PointerEvent)
          ?new PointerEvent(t,{bubbles:true,cancelable:true,view:window,
              clientX:x,clientY:y,pointerId:1,pointerType:'touch'})
          :new MouseEvent(t,{bubbles:true,cancelable:true,view:window,
              clientX:x,clientY:y});
        el.dispatchEvent(ev);
      }catch(e){}
    });
    el.click();
  }
  function hover(el){
    ['mouseover','mouseenter','mousemove'].forEach(function(t){
      try{el.dispatchEvent(new MouseEvent(t,
        {bubbles:true,cancelable:true,view:window}));}catch(e){}
    });
  }
  function climbCard(el){
    var node=el,best=null;
    for(var d=0;d<9&&node;d++){
      var r=node.getBoundingClientRect();
      if(r.width>=200&&r.height>=60&&node.querySelector&&
         node.querySelector('img')){
        best=node;
        if(r.width>460||r.height>560) break;
      }
      node=node.parentElement;
    }
    return best;
  }
  function dedupeCards(list){
    var out=[];
    list.forEach(function(c){
      if(!c) return;
      for(var i=0;i<out.length;i++){
        if(out[i]===c||out[i].contains(c)) return;
        if(c.contains(out[i])){out[i]=c;return;}
      }
      out.push(c);
    });
    return out;
  }
  function findCards(){
    var byId=[],byTitle=[];
    var els=document.querySelectorAll('a,div,span,h1,h2,h3,h4,p');
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(!rendered(el)) continue;
      var href='';
      try{href=String(el.getAttribute('href')||'');}catch(e){}
      var dataId='';
      try{
        dataId=String(el.getAttribute('data-id')||'')+' '+
          String(el.getAttribute('data-note-id')||'');
      }catch(e){}
      var impression='';
      try{impression=String(el.getAttribute('data-impression')||'');}catch(e){}
      if(href.indexOf(noteId)>=0||dataId.indexOf(noteId)>=0||
         impression.indexOf(noteId)>=0){
        byId.push(climbCard(el));
        continue;
      }
      if(titleNorm.length>=2){
        var t=norm(el.textContent);
        if(t===titleNorm||
           (t.indexOf(titleNorm)>=0&&t.length<=titleNorm.length+30)||
           (t.length>=6&&titleNorm.indexOf(t.replace(/…+$/,''))>=0)){
          byTitle.push(climbCard(el));
        }
      }
    }
    return {byId:dedupeCards(byId),byTitle:dedupeCards(byTitle)};
  }
  function findControl(root,mode){
    var els=root.querySelectorAll('button,a,div,span,i,svg');
    var best=null,bestScore=0,bestDesc='';
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(!rendered(el)) continue;
      var r=el.getBoundingClientRect();
      if(r.width<10||r.width>160||r.height<10||r.height>70) continue;
      var t=norm(el.textContent);
      var attrs=attrsOf(el);
      var score=0,why='';
      if(mode==='delete'){
        if(t==='删除'){score+=10;why='text';}
        if(attrs.indexOf('删除')>=0){score+=8;why+='+aria';}
        if(/delete|trash|remove/.test(attrs)){score+=6;why+='+cls';}
        if(t.length>6&&t!=='删除') score-=8;
      }else{
        if(t==='…'||t==='...'||t==='更多'||t==='操作'){score+=8;why='text';}
        if(attrs.indexOf('更多')>=0||attrs.indexOf('操作')>=0||
           attrs.indexOf('菜单')>=0){score+=7;why+='+aria';}
        if(/more|ellipsis|operate|dropdown/.test(attrs)){
          score+=6;why+='+cls';
        }
        if(t.length>6) score-=8;
      }
      if(score>bestScore){
        bestScore=score;best=el;
        bestDesc=why+' score='+score+' '+Math.round(r.width)+'x'+
          Math.round(r.height);
      }
    }
    return bestScore>=6?{el:best,desc:bestDesc}:null;
  }
  function scrollStep(){
    var before=window.scrollY||0;
    window.scrollBy(0,window.innerHeight*0.8);
    var sc=document.querySelectorAll('*');
    for(var j=0;j<sc.length;j++){
      var e=sc[j];
      if(e.scrollHeight>e.clientHeight+200){
        e.scrollTop+=e.clientHeight*0.8;
        e.dispatchEvent(new Event('scroll',{bubbles:true}));
      }
    }
    return (window.scrollY||0)!==before;
  }
  function clickNextPage(){
    var els=document.querySelectorAll('button,a,li,div,span');
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(!rendered(el)) continue;
      var t=norm(el.textContent);
      var attrs=attrsOf(el);
      var isNext=t==='下一页'||attrs.indexOf('下一页')>=0||
        /next/.test(attrs);
      if(!isNext) continue;
      if(/disabled/.test(attrs)||el.disabled) continue;
      var r=el.getBoundingClientRect();
      if(r.width>200||r.height>80) continue;
      tap(el);
      return true;
    }
    return false;
  }
  function clickAllTab(){
    var els=document.querySelectorAll('div,span,a,li,button');
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(!rendered(el)) continue;
      var t=norm(el.textContent);
      if(t!=='已发布'&&t!=='全部'&&t!=='全部笔记') continue;
      var r=el.getBoundingClientRect();
      if(r.width>180||r.height>70||r.top>420) continue;
      tap(el);
      return true;
    }
    return false;
  }
  var phase='find',attempts=0,card=null,stillScrolls=0,allTabTried=false;
  function failNotFound(){
    var body=norm(document.body?document.body.innerText:'').slice(0,120);
    setState('fail:notfound:attempts='+attempts+' path='+
      location.pathname+' body='+body);
  }
  function step(){
    attempts++;
    var path=location.pathname||'';
    if(path.indexOf('login')>=0){
      setState('fail:login:'+path);
      return;
    }
    if(phase==='find'){
      var found=findCards();
      if(found.byId.length>=1){
        card=found.byId[0];
        setState('found:id cards='+found.byId.length);
        phase='delete';attempts=0;
        setTimeout(step,400);
        return;
      }
      if(found.byTitle.length===1){
        card=found.byTitle[0];
        setState('found:title');
        phase='delete';attempts=0;
        setTimeout(step,400);
        return;
      }
      if(found.byTitle.length>1){
        setState('fail:ambiguous-title:cards='+found.byTitle.length);
        return;
      }
      if(attempts===3&&!allTabTried){
        allTabTried=true;
        if(clickAllTab()){
          setState('working:all-tab');
          setTimeout(step,1200);
          return;
        }
      }
      if(attempts>=26){failNotFound();return;}
      if(!scrollStep()){
        stillScrolls++;
        if(stillScrolls>=2&&clickNextPage()){
          stillScrolls=0;
          setState('working:next-page attempts='+attempts);
          setTimeout(step,1500);
          return;
        }
      }else{
        stillScrolls=0;
      }
      setState('working:find attempts='+attempts);
      setTimeout(step,900);
      return;
    }
    if(phase==='delete'){
      if(!card||!document.contains(card)){
        setState('fail:card-lost');
        return;
      }
      hover(card);
      var del=findControl(card,'delete');
      if(del){
        hover(del.el);
        tap(del.el);
        setState('clicked-delete:'+del.desc);
        phase='confirm';attempts=0;
        setTimeout(step,700);
        return;
      }
      var more=findControl(card,'more');
      if(more&&attempts>=2){
        hover(more.el);
        tap(more.el);
        setState('clicked-more:'+more.desc);
        phase='menu';attempts=0;
        setTimeout(step,700);
        return;
      }
      if(attempts>=8){
        setState('fail:no-delete-control');
        return;
      }
      setState('working:delete attempts='+attempts);
      setTimeout(step,700);
      return;
    }
    if(phase==='menu'){
      var items=[];
      var els=document.querySelectorAll('button,a,div,span,li');
      for(var i=0;i<els.length;i++){
        var el=els[i];
        if(!rendered(el)||norm(el.textContent)!=='删除') continue;
        var r=el.getBoundingClientRect();
        if(r.width<20||r.width>260||r.height<14||r.height>80) continue;
        if(card&&card.contains(el)) continue;
        items.push(el);
      }
      var inMenu=items.filter(function(el){
        var node=el;
        for(var d=0;d<6&&node;d++){
          if(/menu|popover|dropdown|overlay|popup/.test(attrsOf(node)))
            return true;
          node=node.parentElement;
        }
        return false;
      });
      var pick=inMenu.length===1?inMenu[0]:
        (items.length===1?items[0]:null);
      if(pick){
        tap(pick);
        setState('clicked-menu-delete:items='+items.length);
        phase='confirm';attempts=0;
        setTimeout(step,700);
        return;
      }
      if(items.length>1){
        setState('fail:ambiguous-menu:items='+items.length);
        return;
      }
      if(attempts>=8){
        setState('fail:no-menu-delete');
        return;
      }
      setTimeout(step,700);
      return;
    }
    if(phase==='confirm'){
      var dialogs=[];
      var all=document.querySelectorAll('div,section');
      for(var i=0;i<all.length;i++){
        var el=all[i];
        if(!rendered(el)) continue;
        var r=el.getBoundingClientRect();
        if(r.width<220||r.width>720||r.height<80||r.height>560) continue;
        var t=norm(el.textContent);
        if(t.length>300) continue;
        if(t.indexOf('删除笔记')>=0||t.indexOf('确认删除')>=0||
           t.indexOf('确定删除')>=0||t.indexOf('无法恢复')>=0||
           t.indexOf('删除后')>=0){
          dialogs.push(el);
        }
      }
      dialogs.sort(function(a,b){
        var ra=a.getBoundingClientRect(),rb=b.getBoundingClientRect();
        return ra.width*ra.height-rb.width*rb.height;
      });
      for(var d=0;d<dialogs.length;d++){
        var btns=dialogs[d].querySelectorAll('button,a,div,span');
        var confirmBtn=null,deleteBtn=null;
        for(var b=0;b<btns.length;b++){
          var btn=btns[b];
          if(!rendered(btn)) continue;
          var bt=norm(btn.textContent);
          var br=btn.getBoundingClientRect();
          if(br.width<36||br.width>280||br.height<20||br.height>80)
            continue;
          if(bt==='确定'||bt==='确认'||bt==='是的') confirmBtn=btn;
          if(bt==='删除'||bt==='继续删除') deleteBtn=btn;
        }
        var target=confirmBtn||deleteBtn;
        if(target){
          tap(target);
          setState('clicked-confirm:'+norm(target.textContent));
          phase='verify';attempts=0;
          setTimeout(step,900);
          return;
        }
      }
      if(attempts>=12){
        setState('fail:no-confirm:dialogs='+dialogs.length);
        return;
      }
      setState('working:confirm attempts='+attempts);
      setTimeout(step,700);
      return;
    }
    if(phase==='verify'){
      var bodyText=norm(document.body?document.body.innerText:'');
      if(bodyText.indexOf('删除成功')>=0||
         bodyText.indexOf('已删除')>=0){
        setState('done-dom:toast');
        return;
      }
      if(card&&!document.contains(card)){
        setState('done-dom:card-gone');
        return;
      }
      if(attempts>=14){
        setState('clicked-confirm:nochange');
        return;
      }
      setTimeout(step,800);
      return;
    }
  }
  step();
  return 'started';
})()
"""
    }

    private var publishing = false

    // 原生发布：原生页选图/填标题正文话题，发布时桥页进官方创作
    // 中心代点「上传图文」→文件选择拦截喂预选图（官方自己上传）
    // →代填标题/正文（含 #话题）→代点发布，截获发布接口或页面
    // 成功文案确认。任一步找不到入口明确报错带阶段，不假装成功。
    fun publishNote(
        uris: List<Uri>,
        title: String,
        content: String,
        topics: List<String>,
        onStage: (String) -> Unit,
        onDone: (Result<String>) -> Unit
    ) {
        markUserCall()
        if (publishing) {
            onDone(Result.failure(NativeApiException(
                NativeErrorKind.API, "busy", "上一条还在发布")))
            return
        }
        if (uris.isEmpty()) {
            onDone(Result.failure(NativeApiException(
                NativeErrorKind.API, "empty", "先选图片")))
            return
        }
        publishing = true
        val handler = Handler(Looper.getMainLooper())
        val startedAt = System.currentTimeMillis()
        var done = false
        var tapSentFor = ""
        fun finish(result: Result<String>) {
            if (done) return
            done = true
            publishing = false
            bridge.pendingPublishUris = null
            bridge.cancelCapture("publish")
            onDone(result)
        }
        fun fail(msg: String) = finish(Result.failure(
            NativeApiException(NativeErrorKind.API, "publish", msg)))
        // 发布接口截获：creator 域 note 发布接口路径形态多变，
        // 认 publish/create 且正文带标题片段，成功码由 parseResponse 判。
        bridge.awaitCapture(
            path = "publish",
            match = { cap ->
                cap.at >= startedAt - 500L &&
                    (title.isBlank() || cap.reqBody.contains(title.take(8)) ||
                        cap.text.contains("note_id") || cap.text.contains("noteId"))
            },
            retrigger = false,
            trigger = {},
            pathMatch = { path ->
                (path.contains("publish") || path.contains("note/create") ||
                    path.contains("note/post")) &&
                    !path.contains("config") && !path.contains("draft/list")
            },
            timeoutMs = 240_000L,
            expectTag = "publish"
        ) { result ->
            if (done) return@awaitCapture
            result.onSuccess {
                onStage("发布成功")
                finish(Result.success("发布成功"))
            }
            // 截获失败不直接判死：页面成功文案轮询兜底，超时由
            // 总看门狗收尾。
        }
        bridge.pendingPublishUris = uris.toTypedArray()
        bridge.publishChooserUsed = false
        onStage("打开创作中心…")
        bridge.freshNavigate(
            "https://creator.xiaohongshu.com/publish/publish?source=official",
            "publish"
        )
        handler.postDelayed({
            if (!done) bridge.evalJs(publishJs(title, content, topics))
        }, 2_800L)
        fun poll() {
            if (done) return
            if (System.currentTimeMillis() - startedAt > 240_000L) {
                fail("发布超时，官方页状态未确认（可能已发出，去主页核对）")
                return
            }
            bridge.evalJs("window.__rudaPublishState||''") { state ->
                if (done) return@evalJs
                when {
                    state.startsWith("fail:") -> fail(
                        state.removePrefix("fail:").ifBlank { "发布失败" })
                    state == "done" -> {
                        onStage("发布成功")
                        finish(Result.success("发布成功"))
                    }
                    state.startsWith("tap:") -> {
                        // JS click 没触发文件选择/发布钮，真实触摸注入
                        // 中心坐标（每目标只注入一次，防重复点发布）。
                        if (tapSentFor != state) {
                            tapSentFor = state
                            val parts = state.removePrefix("tap:")
                                .split(",").mapNotNull { it.toDoubleOrNull() }
                            if (parts.size == 3) {
                                bridge.injectTap(parts[0], parts[1], parts[2])
                            }
                        }
                        handler.postDelayed({ poll() }, 1_200L)
                    }
                    state.isNotBlank() -> {
                        onStage(state)
                        handler.postDelayed({ poll() }, 1_200L)
                    }
                    else -> handler.postDelayed({ poll() }, 1_200L)
                }
            }
        }
        handler.postDelayed({ poll() }, 3_500L)
    }

    // 页内发布状态机：切上传图文→点上传区（文件选择被桥拦截喂图）
    // →等上传完成（标题框出现）→填标题/正文+话题→点发布→等成功
    // 文案或跳转。状态写 window.__rudaPublishState，Kotlin 轮询；
    // 需要真实触摸时写 tap:cx,cy,iw 交 Kotlin 注入。
    private fun publishJs(
        title: String, content: String, topics: List<String>
    ): String {
        val body = buildString {
            append(content.trim())
            topics.map { it.trim().trimStart('#') }
                .filter { it.isNotBlank() }
                .forEach { append(" #").append(it) }
        }
        return """
(function(){
  var title=${JSONObject.quote(title.trim())};
  var body=${JSONObject.quote(body)};
  window.__rudaPublishState='打开创作中心…';
  var t0=Date.now(), clickedUpload=0, filled=false, clickedPublish=0;
  function setState(s){
    window.__rudaPublishState=s;
    try{RudaSignBridge.onStage('发布 '+s);}catch(e){}
  }
  function visible(el){
    if(!el) return false;
    var r=el.getBoundingClientRect();
    if(r.width<=0||r.height<=0) return false;
    var st=getComputedStyle(el);
    return st.display!=='none'&&st.visibility!=='hidden';
  }
  function textOf(el){return (el.textContent||'').replace(/\s+/g,'').trim();}
  function tap(el){
    try{el.scrollIntoView({block:'center'});}catch(e){}
    ['pointerdown','mousedown','pointerup','mouseup'].forEach(function(t){
      try{el.dispatchEvent(new MouseEvent(t,{bubbles:true,cancelable:true,view:window}));}catch(e){}
    });
    el.click();
  }
  function findByText(labels,maxW,preferBottom){
    var els=document.querySelectorAll('div,span,button,a,li');
    var best=null,bestScore=1e18;
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(labels.indexOf(textOf(el))<0||!visible(el)) continue;
      var r=el.getBoundingClientRect();
      if(maxW&&r.width>maxW) continue;
      // 发布钮优先真 button 且靠页面下部，防误点侧栏「发布笔记」。
      var score=r.width*r.height;
      if(preferBottom){
        if(el.tagName==='BUTTON') score-=1e9;
        score-=r.top*1000;
      }
      if(score<bestScore){bestScore=score;best=el;}
    }
    return best;
  }
  function fileInput(){
    var inputs=document.querySelectorAll('input[type="file"]');
    for(var i=0;i<inputs.length;i++){
      var acc=(inputs[i].getAttribute('accept')||'').toLowerCase();
      if(!acc||acc.indexOf('image')>=0||acc.indexOf('.jpg')>=0||
         acc.indexOf('.png')>=0) return inputs[i];
    }
    return inputs.length?inputs[0]:null;
  }
  function titleInput(){
    var els=document.querySelectorAll('input[type="text"],input:not([type])');
    for(var i=0;i<els.length;i++){
      var ph=els[i].getAttribute('placeholder')||'';
      if(ph.indexOf('标题')>=0&&visible(els[i])) return els[i];
    }
    return null;
  }
  function bodyInput(){
    var els=document.querySelectorAll(
      'textarea,[contenteditable="true"],[contenteditable=""]');
    var best=null,bestArea=0;
    for(var i=0;i<els.length;i++){
      if(!visible(els[i])) continue;
      var ph=(els[i].getAttribute('placeholder')||'')+
        (els[i].getAttribute('data-placeholder')||'');
      var r=els[i].getBoundingClientRect();
      var area=r.width*r.height;
      if((ph.indexOf('正文')>=0||ph.indexOf('描述')>=0||
          ph.indexOf('分享')>=0)&&area>bestArea){bestArea=area;best=els[i];}
    }
    if(best) return best;
    for(var j=0;j<els.length;j++){
      if(!visible(els[j])) continue;
      var r2=els[j].getBoundingClientRect();
      var a2=r2.width*r2.height;
      if(a2>bestArea){bestArea=a2;best=els[j];}
    }
    return best;
  }
  function setVal(el,text){
    el.focus();
    if(el.tagName==='TEXTAREA'||el.tagName==='INPUT'){
      var proto=el.tagName==='TEXTAREA'?
        window.HTMLTextAreaElement.prototype:
        window.HTMLInputElement.prototype;
      var setter=Object.getOwnPropertyDescriptor(proto,'value');
      if(setter&&setter.set) setter.set.call(el,text); else el.value=text;
      el.dispatchEvent(new Event('input',{bubbles:true}));
      el.dispatchEvent(new Event('change',{bubbles:true}));
    }else{
      document.execCommand('selectAll',false,null);
      document.execCommand('insertText',false,text);
    }
  }
  function uploaded(){
    if(titleInput()) return true;
    var imgs=document.querySelectorAll('img');
    var n=0;
    for(var i=0;i<imgs.length;i++){
      var src=imgs[i].currentSrc||imgs[i].src||'';
      if(/blob:|ros\.|xhscdn/.test(src)&&visible(imgs[i])) n++;
    }
    return n>0&&!!bodyInput();
  }
  function step(){
    var now=Date.now();
    var pageText=document.body?document.body.innerText:'';
    if(/发布成功|笔记发布成功/.test(pageText)||
       /publish\/success|note-manager|notes-manager/.test(location.href)){
      setState('done'); return;
    }
    if(!filled){
      var tab=findByText(['上传图文','图文笔记','发布图文'],320);
      var input=fileInput();
      if(tab&&!input){ tap(tab); setState('切换图文…');
        setTimeout(step,1200); return; }
      if(!uploaded()){
        if(now-t0>150000){ setState('fail:上传超时，官方页没等到图片就绪'); return; }
        if(input&&now-clickedUpload>5000){
          clickedUpload=now;
          setState('上传图片中…');
          var zone=input.parentElement;
          for(var up=0;up<4&&zone;up++){
            var zr=zone.getBoundingClientRect();
            if(zr.width>80&&zr.height>40) break;
            zone=zone.parentElement;
          }
          try{input.click();}catch(e){}
          if(zone&&visible(zone)){
            var r=zone.getBoundingClientRect();
            setTimeout(function(){
              if(!uploaded()&&window.__rudaPublishState==='上传图片中…'){
                setState('tap:'+(r.left+r.width/2)+','+
                  (r.top+r.height/2)+','+window.innerWidth);
              }
            },3500);
          }
        }else if(!input&&now-t0>30000){
          setState('fail:官方创作中心没找到上传入口（可能未登录或页面改版）');
          return;
        }else if(String(window.__rudaPublishState).indexOf('tap:')!==0){
          setState(clickedUpload?'上传图片中…':'打开创作中心…');
        }
        setTimeout(step,1500); return;
      }
      var ti=titleInput(), bi=bodyInput();
      if(!ti&&!bi){
        if(now-t0>150000){ setState('fail:上传后没找到标题/正文输入框'); return; }
        setState('上传图片中…'); setTimeout(step,1500); return;
      }
      if(ti&&title) setVal(ti,title);
      if(bi&&body){
        setVal(bi,body);
        // 话题联想下拉可能盖住发布钮，Esc 收起。
        bi.dispatchEvent(new KeyboardEvent('keydown',
          {key:'Escape',bubbles:true}));
      }
      filled=true;
      setState('已填标题正文，准备发布…');
      setTimeout(step,1600); return;
    }
    if(now-t0>210000){
      setState('fail:点了发布但未确认成功（去主页核对是否已发出）');
      return;
    }
    if(now-clickedPublish>6000){
      var btn=findByText(['发布','发布笔记'],260,true);
      if(!btn){
        if(now-t0>180000){ setState('fail:没找到发布按钮'); return; }
        setTimeout(step,1500); return;
      }
      var cls=String(btn.className||'')+
        String(btn.parentElement?btn.parentElement.className:'');
      if(/disabled/.test(cls)||btn.disabled){
        setState('等待图片上传完成…');
        setTimeout(step,2000); return;
      }
      clickedPublish=now;
      setState('发布中…');
      tap(btn);
      var r2=btn.getBoundingClientRect();
      setTimeout(function(){
        if(window.__rudaPublishState==='发布中…'){
          setState('tap:'+(r2.left+r2.width/2)+','+
            (r2.top+r2.height/2)+','+window.innerWidth);
        }
      },4000);
    }
    setTimeout(step,1500);
  }
  step();
})()
"""
    }

    private var lastCommentAt = 0L
    private var commentPosting = false

    // 发评论/回复：劫持路线不组装请求，页内定位官方评论框代填代点，
    // 官方自己发 comment/post，截获响应确认成功。回复先点目标评论的
    // 「回复」进回复态，找不到目标直接失败，绝不误发成一级评论。
    // 限频：两条评论至少间隔 3 秒，且同时只允许一条在途。
    fun postComment(
        note: RudaNote,
        content: String,
        target: RudaComment? = null,
        onDone: (Result<RudaComment?>) -> Unit
    ) {
        markUserCall()
        val text = content.trim()
        if (text.isBlank()) {
            onDone(Result.failure(NativeApiException(
                NativeErrorKind.API, "empty", "评论内容为空")))
            return
        }
        if (commentPosting) {
            onDone(Result.failure(NativeApiException(
                NativeErrorKind.API, "busy", "上一条还在发送")))
            return
        }
        commentPosting = true
        val handler = Handler(Looper.getMainLooper())
        val startedAt = System.currentTimeMillis()
        var done = false
        var sentClearedAt = 0L
        fun finish(result: Result<RudaComment?>) {
            if (done) return
            done = true
            commentPosting = false
            bridge.cancelCapture("comment/post")
            onDone(result)
        }
        // 轮询页内状态机：fail:* 立即判死不等截获超时；
        // sent-cleared（点发送后官方输入框被清空）是已发出的实证，
        // 截获迟迟不来时宽限 6 秒后按成功回（UI 随后刷新列表核对）。
        fun pollState() {
            if (done) return
            bridge.evalJs("window.__rudaPostState||''") { state ->
                if (done) return@evalJs
                when {
                    state.startsWith("fail:") -> finish(Result.failure(
                        NativeApiException(NativeErrorKind.API, state, when (state) {
                            "fail:reply-notfound" -> "官方页没找到这条评论的回复入口"
                            "fail:input-notfound" -> "官方页没找到评论输入框"
                            "fail:send-notfound" -> "官方页没找到发送按钮"
                            else -> "发评论失败 " + state
                        })))
                    state == "sent-cleared" -> {
                        if (sentClearedAt == 0L) sentClearedAt = System.currentTimeMillis()
                        if (System.currentTimeMillis() - sentClearedAt > 6_000L) {
                            bridge.reportStage("发评论 sent-cleared 未截获 post，按成功回")
                            finish(Result.success(null))
                        } else handler.postDelayed({ pollState() }, 900L)
                    }
                    state == "sent-uncleared" -> finish(Result.failure(
                        NativeApiException(NativeErrorKind.API, state,
                            "点了发送但内容还在框里，可能被官方拦截")))
                    else -> handler.postDelayed({ pollState() }, 900L)
                }
            }
        }
        val wait = (lastCommentAt + 3_000L - startedAt).coerceAtLeast(0L)
        lastCommentAt = startedAt + wait
        handler.postDelayed({
            bridge.awaitCapture(
                path = "comment/post",
                match = { cap ->
                    cap.at >= startedAt - 500L &&
                        (cap.reqBody.isBlank() || cap.reqBody.contains(note.id) ||
                            cap.reqBody.contains(text.take(12)))
                },
                retrigger = false,
                trigger = {
                    if (bridge.pageTag != "detail:" + note.id) {
                        navigateDetail(note)
                        handler.postDelayed({
                            bridge.evalJs(fillCommentJs(text, target))
                        }, 2_500L)
                    } else {
                        bridge.evalJs(fillCommentJs(text, target))
                    }
                    handler.postDelayed({ pollState() }, 1_200L)
                },
                pathMatch = { path ->
                    path.contains("comment") &&
                        (path.contains("post") || path.contains("create") ||
                            path.contains("add") || path.contains("reply")) &&
                        !path.contains("page")
                },
                timeoutMs = 25_000L,
                expectTag = "detail:" + note.id
            ) { result ->
                result.onSuccess { root ->
                    val data = root.optJSONObject("data") ?: root
                    val created = (data.optJSONObject("comment")
                        ?: data.optJSONObject("comment_info") ?: data)
                        .let { parseComment(it) }
                    finish(Result.success(created))
                }.onFailure { error ->
                    // 截获超时但页内已 sent-cleared 的由 pollState 兜底成功，
                    // 这里只处理真失败（接口报错/验证/超时且未发出）。
                    if (sentClearedAt == 0L) finish(Result.failure(error))
                }
            }
        }, wait)
    }

    // 页内代填代点状态机：找回复入口（回复时）→ 点开假输入框 →
    // 定位真输入框填字（React 原生 setter / contenteditable insertText）
    // → 点发送 → 观察输入框清空。状态写 window.__rudaPostState
    // 并回报诊断，Kotlin 侧轮询判死/兜底。
    private fun fillCommentJs(text: String, target: RudaComment?): String {
        val targetName = target?.author?.name.orEmpty()
        val targetSnippet = target?.content?.trim()?.take(16).orEmpty()
        return """
(function(){
  var text=${JSONObject.quote(text)};
  var targetName=${JSONObject.quote(targetName)};
  var targetSnippet=${JSONObject.quote(targetSnippet)};
  window.__rudaPostState='working';
  function setState(s){
    window.__rudaPostState=s;
    try{RudaSignBridge.onStage('发评论 '+s);}catch(e){}
  }
  function visible(el){
    if(!el) return false;
    var r=el.getBoundingClientRect();
    if(r.width<=0||r.height<=0) return false;
    var st=getComputedStyle(el);
    return st.display!=='none'&&st.visibility!=='hidden';
  }
  function tap(el){
    try{el.scrollIntoView({block:'center'});}catch(e){}
    ['pointerdown','mousedown','pointerup','mouseup'].forEach(function(t){
      try{el.dispatchEvent(new MouseEvent(t,{bubbles:true,cancelable:true,view:window}));}catch(e){}
    });
    el.click();
  }
  function placeholderOf(el){
    return String(el.getAttribute&&el.getAttribute('placeholder')||'')+
      String(el.getAttribute&&el.getAttribute('data-placeholder')||'');
  }
  function valueOf(el){
    if(!el) return '';
    if(el.tagName==='TEXTAREA'||el.tagName==='INPUT') return el.value||'';
    return el.textContent||'';
  }
  function findInput(){
    var els=document.querySelectorAll('textarea,[contenteditable="true"],input[type="text"],input:not([type])');
    var best=null,bestScore=-1;
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(!visible(el)) continue;
      var ph=placeholderOf(el);
      var cls=String(el.className||'')+' '+String(el.id||'');
      if(ph.indexOf('搜索')>=0||/search/i.test(cls)) continue;
      var r=el.getBoundingClientRect();
      var score=0;
      if(ph.indexOf('回复')>=0) score+=targetName?6:1;
      if(ph.indexOf('评论')>=0||ph.indexOf('说点什么')>=0) score+=5;
      if(/comment/i.test(cls)) score+=3;
      if(/input|editor|textarea/i.test(cls)) score+=2;
      if(r.bottom>window.innerHeight*0.4) score+=2;
      if(r.width>120) score+=2;
      if(score>bestScore){bestScore=score;best=el;}
    }
    return bestScore>=2?best:null;
  }
  function findFakeInput(){
    var els=document.querySelectorAll('div,span,p');
    var best=null,bestScore=-1;
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(el.children.length>1||!visible(el)) continue;
      var t=(el.textContent||'').trim();
      if(t.length>24) continue;
      if(t.indexOf('说点什么')<0&&t.indexOf('写评论')<0&&
         t.indexOf('发表评论')<0&&t.indexOf('添加评论')<0&&
         t.indexOf('写下你的评论')<0) continue;
      var r=el.getBoundingClientRect();
      if(r.width<80||r.height>90) continue;
      var score=r.bottom>window.innerHeight*0.4?2:0;
      if(score>bestScore){bestScore=score;best=el;}
    }
    return best;
  }
  function findReplyButton(){
    var els=document.querySelectorAll('div,span,a,button');
    var best=null,bestLen=1e9;
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(el.children.length>1||!visible(el)) continue;
      if((el.textContent||'').trim()!=='回复') continue;
      var node=el,ok=false;
      for(var d=0;d<7&&node;d++){
        var t=node.textContent||'';
        if(t.indexOf(targetName)>=0&&
           (!targetSnippet||t.indexOf(targetSnippet)>=0)){ok=true;break;}
        node=node.parentElement;
      }
      if(!ok||!node) continue;
      var len=(node.textContent||'').length;
      if(len<bestLen){bestLen=len;best=el;}
    }
    return best;
  }
  function fill(el){
    el.focus();
    if(el.tagName==='TEXTAREA'||el.tagName==='INPUT'){
      var proto=el.tagName==='TEXTAREA'
        ?window.HTMLTextAreaElement.prototype
        :window.HTMLInputElement.prototype;
      var setter=Object.getOwnPropertyDescriptor(proto,'value');
      if(setter&&setter.set) setter.set.call(el,text); else el.value=text;
      el.dispatchEvent(new Event('input',{bubbles:true}));
      el.dispatchEvent(new Event('change',{bubbles:true}));
    }else{
      try{
        var sel=window.getSelection();
        var range=document.createRange();
        range.selectNodeContents(el);
        sel.removeAllRanges();
        sel.addRange(range);
        document.execCommand('delete',false,null);
        document.execCommand('insertText',false,text);
      }catch(e){ el.textContent=text; }
      try{el.dispatchEvent(new InputEvent('input',{bubbles:true,data:text}));}
      catch(e){el.dispatchEvent(new Event('input',{bubbles:true}));}
    }
  }
  function findSend(){
    var els=document.querySelectorAll('button,div,span,a');
    var best=null,bestScore=-1;
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(el.children.length>1||!visible(el)) continue;
      if(el.disabled||el.getAttribute('aria-disabled')==='true') continue;
      var cls=String(el.className||'');
      if(/(^|[\s_-])disabled([\s_-]|$)/i.test(cls)) continue;
      var t=(el.textContent||'').trim();
      var r=el.getBoundingClientRect();
      if(r.width>160||r.height>90) continue;
      var score=-1;
      if(t==='发送'||t==='发布') score=6;
      else if(/send|submit|publish/i.test(cls)&&t.length<=6) score=3;
      if(score<0) continue;
      if(r.bottom>window.innerHeight*0.4) score+=2;
      if(score>bestScore){bestScore=score;best=el;}
    }
    return best;
  }
  var attempts=0;
  var replyClicked=!targetName;
  function step(){
    attempts++;
    if(!replyClicked){
      var rb=findReplyButton();
      if(rb){
        tap(rb);
        replyClicked=true;
        setState('reply-clicked');
        setTimeout(step,800);
        return;
      }
      if(attempts<12){
        var H=document.body?document.body.scrollHeight:0;
        window.scrollTo(0,H*Math.min(1,attempts/8));
        setTimeout(step,700);
        return;
      }
      setState('fail:reply-notfound');
      return;
    }
    var input=findInput();
    if(!input){
      var fake=findFakeInput();
      if(fake) tap(fake);
      if(attempts<18){setTimeout(step,700);return;}
      setState('fail:input-notfound');
      return;
    }
    if(!targetName&&placeholderOf(input).indexOf('回复')>=0){
      // 残留回复态发一级评论会串楼，先 Esc 退出再填。
      try{input.dispatchEvent(new KeyboardEvent('keydown',
        {key:'Escape',bubbles:true,cancelable:true}));}catch(e){}
    }
    fill(input);
    setState('filled');
    setTimeout(function(){
      var send=findSend();
      if(!send){
        if(attempts<20){setTimeout(step,700);return;}
        setState('fail:send-notfound');
        return;
      }
      tap(send);
      setState('send-clicked');
      var checks=0;
      (function check(){
        checks++;
        var cur=findInput();
        if(!cur||valueOf(cur).trim()===''){setState('sent-cleared');return;}
        if(checks<12){setTimeout(check,600);return;}
        setState('sent-uncleared');
      })();
    },500);
  }
  step();
  return 'started';
})()
"""
    }

    // 写操作（点赞/收藏）：劫持路线不组装请求，页内点官方按钮，
    // 官方自己发 note/like|dislike|collect|uncollect，截获响应确认。
    // 旧版只按 [class*=like] 取第一个可见元素裸 click() 且点了就算
    // 成功：类名混淆时找不到、找到的也可能是评论区点赞或不可点
    // 容器，失败原因还被 UI 吞成一句「点赞失败」。现：多信号评分
    // 定位（类名/aria/文案/svg 图标名/互动条位置/计数吻合，排除
    // 评论区）、pointer+mouse+click 完整派发、截获响应或 DOM 状态
    // 变化双确认、失败带具体原因。保守限频 1.2s，同类同时只一条。
    private val writeInFlight = HashSet<String>()

    private fun clickOfficial(
        note: RudaNote,
        kind: String,
        target: Boolean,
        attempt: Int = 0,
        onDone: (Result<Boolean>) -> Unit
    ) {
        val label = if (kind == "like") "点赞" else "收藏"
        if (attempt == 0 && !writeInFlight.add(kind)) {
            onDone(Result.failure(NativeApiException(
                NativeErrorKind.API, "busy", "上一条" + label + "还在处理")))
            return
        }
        val handler = Handler(Looper.getMainLooper())
        val now = System.currentTimeMillis()
        val wait = if (attempt == 0) {
            val w = (lastWriteAt + 1200L - now).coerceAtLeast(0L)
            lastWriteAt = now + w
            w
        } else 900L
        handler.postDelayed({
            val startedAt = System.currentTimeMillis()
            var done = false
            var clickedAt = 0L
            var hitPath = ""
            // 正向/反向端点都等：官方状态与原生种子不一致时点下去
            // 发的是反向请求（如已赞却点了取消），认出来再补点一次
            // 回到目标态，而不是误报成功或干等超时。
            val forward = when {
                kind == "like" && target -> "like"
                kind == "like" -> "dislike"
                target -> "collect"
                else -> "uncollect"
            }
            val backward = when (forward) {
                "like" -> "dislike"
                "dislike" -> "like"
                "collect" -> "uncollect"
                else -> "collect"
            }
            val waitPath = "/api/sns/web/v1/note/" + forward
            fun finish(result: Result<Boolean>) {
                if (done) return
                done = true
                writeInFlight.remove(kind)
                bridge.cancelCapture(waitPath)
                onDone(result)
            }
            fun fail(code: String, message: String) =
                finish(Result.failure(NativeApiException(
                    NativeErrorKind.API, code, message)))
            // 轮询页内状态机：fail:* 立即判死；already/dom-changed
            // 是 DOM 实证，截获没来也可按成功回；clicked-nochange
            // 说明点了但官方没反应，带 paths 判死不盲目重点（防双切）。
            fun pollState() {
                if (done) return
                bridge.evalJs("window.__rudaWriteState_" + kind + "||''") { state ->
                    if (done) return@evalJs
                    when {
                        state.startsWith("fail:notfound") -> fail(
                            "click-miss",
                            "官方页没找到" + label + "按钮 paths=[" +
                                bridge.capturedPaths() + "]")
                        state.startsWith("fail:wrong-page") -> fail(
                            "wrong-page",
                            "官方页不在这条笔记详情 " + state.removePrefix("fail:"))
                        state.startsWith("fail:") -> fail(
                            "click-error", label + "失败 " + state)
                        state == "already" || state == "dom-changed" -> {
                            bridge.reportStage(label + " DOM确认 " + state +
                                " paths=[" + bridge.capturedPaths() + "]")
                            finish(Result.success(target))
                        }
                        state == "clicked-nochange" -> fail(
                            "no-response",
                            "点了官方" + label + "按钮但状态没变 paths=[" +
                                bridge.capturedPaths() + "]")
                        state.startsWith("clicked") -> {
                            if (clickedAt == 0L) clickedAt = System.currentTimeMillis()
                            if (System.currentTimeMillis() - clickedAt > 8_000L) {
                                fail("no-response",
                                    "点了官方" + label + "按钮但无响应 " + state +
                                        " paths=[" + bridge.capturedPaths() + "]")
                            } else handler.postDelayed({ pollState() }, 800L)
                        }
                        System.currentTimeMillis() - startedAt > 16_000L -> fail(
                            "timeout",
                            label + "超时 state=" + state + " paths=[" +
                                bridge.capturedPaths() + "]")
                        else -> handler.postDelayed({ pollState() }, 800L)
                    }
                }
            }
            bridge.awaitCapture(
                path = waitPath,
                match = { cap ->
                    val ok = cap.at >= startedAt - 500L &&
                        (cap.reqBody.isBlank() || cap.reqBody.contains(note.id) ||
                            cap.url.contains(note.id))
                    if (ok) hitPath = cap.path
                    ok
                },
                retrigger = false,
                trigger = {
                    val count = if (kind == "like") note.likedCount else note.collectedCount
                    if (bridge.pageTag != "detail:" + note.id) {
                        navigateDetail(note)
                        handler.postDelayed({
                            bridge.evalJs(clickOfficialJs(note, kind, target, count))
                        }, 2_500L)
                    } else {
                        bridge.evalJs(clickOfficialJs(note, kind, target, count))
                    }
                    handler.postDelayed({ pollState() }, 900L)
                },
                pathMatch = { path ->
                    val p = path.trimEnd('/')
                    (p.endsWith("/note/" + forward) ||
                        p.endsWith("/note/" + backward)) &&
                        !p.contains("/page")
                },
                timeoutMs = 15_000L,
                expectTag = "detail:" + note.id
            ) { result ->
                if (done) return@awaitCapture
                result.onSuccess {
                    if (hitPath.trimEnd('/').endsWith("/note/" + backward) &&
                        attempt == 0
                    ) {
                        // 官方原状态与种子相反，这次点成了反向；补点
                        // 一次回到目标态（writeInFlight 保持占用）。
                        bridge.reportStage(label + " 官方状态与种子相反 hit=" +
                            hitPath + "，补点一次")
                        done = true
                        bridge.cancelCapture(waitPath)
                        clickOfficial(note, kind, target, attempt = 1, onDone)
                    } else {
                        bridge.reportStage(label + " 截获确认 hit=" + hitPath)
                        finish(Result.success(target))
                    }
                }.onFailure { error ->
                    // 接口明确报错（验证/限频/未登录）原样透传原因；
                    // 纯超时交给 pollState 的 DOM 确认/判死，不抢先回。
                    val apiError = error as? NativeApiException
                    if (apiError == null || apiError.kind != NativeErrorKind.TIMEOUT) {
                        finish(Result.failure(error))
                    }
                }
            }
        }, wait)
    }

    // 页内定位+点击状态机：多信号评分选官方点赞/收藏按钮。
    // 状态写 window.__rudaWriteState_<kind> 并回报诊断：
    // working / already / clicked:<描述> / dom-changed /
    // clicked-nochange / fail:notfound / fail:wrong-page:<path>
    private fun clickOfficialJs(
        note: RudaNote,
        kind: String,
        target: Boolean,
        count: String
    ): String {
        return """
(function(){
  var kind=${JSONObject.quote(kind)};
  var noteId=${JSONObject.quote(note.id)};
  var target=${if (target) "true" else "false"};
  var countText=${JSONObject.quote(count)};
  var stateKey='__rudaWriteState_'+kind;
  function setState(s){
    window[stateKey]=s;
    try{RudaSignBridge.onStage('写操作 '+kind+' '+s);}catch(e){}
  }
  setState('working');
  function visible(el){
    if(!el) return false;
    var r=el.getBoundingClientRect();
    if(r.width<=0||r.height<=0||r.bottom<=0||r.top>window.innerHeight) return false;
    var st=getComputedStyle(el);
    return st.display!=='none'&&st.visibility!=='hidden';
  }
  function attrsOf(el){
    var parts=[String(el.className&&el.className.baseVal!==undefined
      ?el.className.baseVal:el.className||''),String(el.id||'')];
    ['aria-label','title','data-testid','data-type','data-action','role']
      .forEach(function(a){
        try{parts.push(String(el.getAttribute(a)||''));}catch(e){}
      });
    try{
      var ds=el.dataset||{};
      for(var k in ds) parts.push(k+'='+ds[k]);
    }catch(e){}
    return parts.join(' ').toLowerCase();
  }
  function svgName(el){
    var out='';
    var nodes=[el];
    try{
      var inner=el.querySelectorAll?el.querySelectorAll('svg,use,path,i'):[] ;
      for(var i=0;i<inner.length;i++) nodes.push(inner[i]);
    }catch(e){}
    nodes.forEach(function(n){
      out+=' '+attrsOf(n);
      try{
        out+=' '+String(n.getAttribute('href')||'')+
          ' '+String(n.getAttribute('xlink:href')||'');
      }catch(e){}
    });
    return out.toLowerCase();
  }
  function inCommentArea(el){
    var node=el;
    for(var d=0;d<6&&node;d++){
      var cls=String(node.className||'').toLowerCase();
      if(/comment-item|comment-list|comments-container|sub-comment|reply-item/.test(cls))
        return true;
      node=node.parentElement;
    }
    return false;
  }
  function inInteractBar(el){
    var node=el;
    for(var d=0;d<5&&node;d++){
      var cls=String(node.className||'').toLowerCase();
      if(/interact|engage|action-bar|note-bar|bottom-bar|toolbar|footer/.test(cls))
        return true;
      node=node.parentElement;
    }
    return false;
  }
  function clickTarget(el){
    var node=el;
    for(var d=0;d<4&&node;d++){
      var tag=String(node.tagName||'').toLowerCase();
      var cls=String(node.className||'').toLowerCase();
      if(tag==='button'||tag==='a'||
         node.getAttribute&&node.getAttribute('role')==='button'||
         /wrapper|btn|button|item/.test(cls)) return node;
      node=node.parentElement;
    }
    return el;
  }
  function stateOf(el){
    // 只认明确信号：aria-pressed、active 类 token、品牌红填充。
    var nodes=[el];
    try{
      var inner=el.querySelectorAll?el.querySelectorAll('*'):[];
      for(var i=0;i<inner.length&&i<12;i++) nodes.push(inner[i]);
    }catch(e){}
    for(var j=0;j<nodes.length;j++){
      var n=nodes[j];
      try{
        if(n.getAttribute&&n.getAttribute('aria-pressed')==='true') return true;
      }catch(e){}
      var cls=' '+String(n.className&&n.className.baseVal!==undefined
        ?n.className.baseVal:n.className||'').toLowerCase()+' ';
      if(/[\s_-](active|selected|liked|collected|is-active|is-liked|is-collected)[\s_-]/.test(cls))
        return true;
      try{
        var fill=String(n.getAttribute&&n.getAttribute('fill')||'').toLowerCase();
        if(fill==='#ff2442'||fill==='rgb(255, 36, 66)') return true;
      }catch(e){}
    }
    return false;
  }
  function findButton(){
    var likeWords=['点赞','已赞','取消点赞'];
    var collectWords=['收藏','已收藏','取消收藏'];
    var words=kind==='like'?likeWords:collectWords;
    var otherWords=kind==='like'?collectWords:likeWords;
    var els=document.querySelectorAll(
      'button,[role="button"],a,div,span,svg,use,i');
    var best=null,bestScore=0,bestDesc='';
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(!visible(el)) continue;
      var r=el.getBoundingClientRect();
      if(r.width<12||r.width>260||r.height<12||r.height>110) continue;
      var attrs=attrsOf(el);
      var svg=svgName(el);
      var text=(el.textContent||'').replace(/\s+/g,'').trim();
      var score=0,why=[];
      if(kind==='like'){
        if(/like-wrapper|like-btn|like-button|btn-like|note-like|interact-like/.test(attrs)){score+=6;why.push('cls');}
        else if(/(^|[\s_-])like([\s_-]|$)/.test(attrs)){score+=4;why.push('like-token');}
        if(/#(like|heart)|icon-like|icon-heart|heart/.test(svg)){score+=5;why.push('svg');}
        if(/collect|favorite|bookmark/.test(attrs)) score-=6;
      }else{
        if(/collect-wrapper|collect-btn|collect-button|btn-collect|note-collect|interact-collect/.test(attrs)){score+=6;why.push('cls');}
        else if(/(^|[\s_-])(collect|favorite|bookmark)([\s_-]|$)/.test(attrs)){score+=4;why.push('collect-token');}
        if(/#(collect|star|favorite|bookmark)|icon-collect|icon-star/.test(svg)){score+=5;why.push('svg');}
        if(/(^|[\s_-])like([\s_-]|$)/.test(attrs)) score-=6;
      }
      for(var w=0;w<words.length;w++){
        if(text===words[w]||attrs.indexOf(words[w])>=0){score+=6;why.push('word');break;}
      }
      for(var o=0;o<otherWords.length;o++){
        if(text===otherWords[o]) score-=6;
      }
      if(score<=0) continue;
      if(/comment|share|follow|author|avatar/.test(attrs)) score-=5;
      if(inCommentArea(el)) continue;
      if(inInteractBar(el)){score+=3;why.push('bar');}
      if(r.top>window.innerHeight*0.5){score+=2;why.push('low');}
      if(countText&&text.indexOf(countText.replace(/\s/g,''))>=0){
        score+=2;why.push('count');
      }
      var tag=String(el.tagName||'').toLowerCase();
      if(tag==='button'||el.getAttribute&&el.getAttribute('role')==='button')
        score+=2;
      if(score>bestScore){
        bestScore=score;
        best=clickTarget(el);
        bestDesc=why.join('+')+' score='+score+' @'+
          Math.round(r.left)+','+Math.round(r.top)+' '+
          Math.round(r.width)+'x'+Math.round(r.height);
      }
    }
    return bestScore>=4?{el:best,desc:bestDesc}:null;
  }
  function tap(el){
    try{el.scrollIntoView({block:'center'});}catch(e){}
    var r=el.getBoundingClientRect();
    var x=r.left+r.width/2,y=r.top+r.height/2;
    ['pointerdown','mousedown','pointerup','mouseup'].forEach(function(t){
      try{
        var ev=(t.indexOf('pointer')===0&&window.PointerEvent)
          ?new PointerEvent(t,{bubbles:true,cancelable:true,view:window,
              clientX:x,clientY:y,pointerId:1,pointerType:'touch'})
          :new MouseEvent(t,{bubbles:true,cancelable:true,view:window,
              clientX:x,clientY:y});
        el.dispatchEvent(ev);
      }catch(e){}
    });
    el.click();
  }
  var attempts=0;
  function step(){
    attempts++;
    var path=location.pathname||'';
    if(path.indexOf(noteId)<0){
      if(attempts<10){setTimeout(step,700);return;}
      setState('fail:wrong-page:'+path);
      return;
    }
    var hit=findButton();
    if(!hit){
      if(attempts<10){setTimeout(step,700);return;}
      setState('fail:notfound');
      return;
    }
    var el=hit.el;
    var before=stateOf(el);
    var beforeText=(el.textContent||'').trim();
    if(before&&target){
      setState('already');
      return;
    }
    tap(el);
    setState('clicked:'+hit.desc);
    var checks=0;
    (function check(){
      checks++;
      var nowState=stateOf(el);
      var nowText=(el.textContent||'').trim();
      if(nowState!==before||nowText!==beforeText){
        setState('dom-changed');
        return;
      }
      if(checks<14){setTimeout(check,500);return;}
      setState('clicked-nochange');
    })();
  }
  step();
  return 'started';
})()
"""
    }

    private fun detailUrl(note: RudaNote): String =
        // 空 token 绝不拼进 URL：?xsec_token= 空值会被官方判为
        // 无效门票，详情页不发 feed/comment 请求永久卡加载中；
        // 无 token 时裸路径至少能让官方按登录态出 SSR/请求。
        "https://www.xiaohongshu.com/explore/" + note.id +
            if (note.xsecToken.isBlank()) "" else
                "?xsec_token=" + enc(note.xsecToken) +
                    "&xsec_source=" + enc(note.xsecSource.ifBlank { "pc_feed" })

    private fun navigateDetail(note: RudaNote) {
        val url = detailUrl(note)
        bridge.reportStage(
            "详情导航 id=" + note.id.take(8) + "… token=" +
                if (note.xsecToken.isBlank()) "无" else "有" +
                " source=" + note.xsecSource.ifBlank { "pc_feed" }
        )
        bridge.navigate(url, "detail:" + note.id)
    }

    // 滚到评论区触发懒加载：先找「评论」锚点 scrollIntoView，
    // 再分步滚窗口与内部滚动容器到底，派发 scroll/wheel 事件。
    private fun scrollToComments() {
        val js = """
(function(){
  try{
    var els=document.querySelectorAll('div,span,h2,h3');
    for(var i=0;i<els.length;i++){
      var t=(els[i].textContent||'').trim();
      if(t==='评论'||t.indexOf('共')===0&&t.indexOf('条评论')>0){
        els[i].scrollIntoView({block:'start'});
        break;
      }
    }
    var H=document.body?document.body.scrollHeight:0;
    [0.5,0.8,1.0].forEach(function(f,i){
      setTimeout(function(){
        window.scrollTo(0,H*f);
        window.dispatchEvent(new Event('scroll'));
        try{window.dispatchEvent(new WheelEvent('wheel',{deltaY:900,bubbles:true}));}catch(e){}
        var sc=document.querySelectorAll('*');
        for(var j=0;j<sc.length;j++){
          var e=sc[j];
          if(e.scrollHeight>e.clientHeight+200){
            e.scrollTop=e.scrollHeight*f;
            e.dispatchEvent(new Event('scroll',{bubbles:true}));
          }
        }
      },i*400);
    });
    return 'to-comments h='+H;
  }catch(e){ return 'err:'+e; }
})()
"""
        bridge.evalJs(js)
    }

    private fun scrollBottom() {
        val js = """
(function(){
  try{
    var H=document.body?document.body.scrollHeight:0;
    var steps=[0.3,0.6,1.0];
    steps.forEach(function(f,i){
      setTimeout(function(){
        window.scrollTo(0,H*f);
        window.dispatchEvent(new Event('scroll'));
        try{window.dispatchEvent(new WheelEvent('wheel',{deltaY:800,bubbles:true}));}catch(e){}
        var sc=document.querySelectorAll('*');
        for(var j=0;j<sc.length;j++){
          var e=sc[j];
          if(e.scrollHeight>e.clientHeight+200){
            e.scrollTop=e.scrollHeight*f;
            e.dispatchEvent(new Event('scroll',{bubbles:true}));
          }
        }
      },i*350);
    });
    return 'scrolled h='+H+' inner='+window.innerHeight+'x'+window.innerWidth;
  }catch(e){ return 'err:'+e; }
})()
"""
        bridge.evalJs(js)
    }

    // 点官方频道/tab：旧版从叶子无条件爬三层父容器再 click，
    // 事件不向下传，tab 处理器根本收不到（关注/同城获取不到主因；
    // 发现频道靠缓冲/SSR 首屏掩盖了）。现：候选评分选顶部小尺寸
    // 精确文本叶子，在叶子上派发 pointer/mouse/click 靠冒泡触发；
    // 已是选中态返回 already 让调用方改滚动续翻。
    private fun clickChannel(
        label: String,
        pathGuard: String = "",
        onResult: ((String) -> Unit)? = null
    ) {
        val js = """
(function(){
  try{
    var labels=${JSONObject.quote(label)}.split('|');
    var guard=${JSONObject.quote(pathGuard)};
    if(guard&&location.pathname.indexOf(guard)!==0) return 'wrong-page:'+location.pathname;
    var els=document.querySelectorAll('a,div,span,li,button,[role="tab"]');
    var best=null,bestScore=-1,bestText='';
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(el.children.length>1) continue;
      var text=(el.textContent||'').trim();
      if(labels.indexOf(text)<0) continue;
      var r=el.getBoundingClientRect();
      if(r.width<16||r.width>180||r.height<=0||r.height>90||r.bottom<=0) continue;
      var cls=String(el.className||'')+' '+
        String(el.parentElement&&el.parentElement.className||'');
      var score=0;
      if(r.top<160) score+=4;
      else if(r.top<300) score+=2;
      // 左侧边栏同名入口不是顶部 tab，点它会跳走/不发流请求，降权。
      // 侧边栏图标轨在最左约 90px 内，顶部 tab 不会贴这么左。
      if(r.left<140&&r.top>=160) score-=4;
      if(r.left<90) score-=4;
      if(/tab|channel|nav|menu/i.test(cls)) score+=3;
      if(el.tagName==='A'||el.tagName==='BUTTON'||el.getAttribute('role')==='tab') score+=2;
      if(score>bestScore){bestScore=score;best=el;bestText=text;}
    }
    if(!best) return 'notfound:'+labels.join('/');
    var chain=String(best.className||'')+' '+
      String(best.parentElement&&best.parentElement.className||'');
    // 选中态按类名 token 判：旧版子串匹配会把 inactive 误判成
    // active 直接返回 already，关注 tab 永远点不下去。
    if(/(^|[\s_-])(active|selected|current)([\s_-]|$)/i.test(chain))
      return 'already:'+bestText;
    ['pointerdown','mousedown','pointerup','mouseup'].forEach(function(t){
      try{best.dispatchEvent(new MouseEvent(t,{bubbles:true,cancelable:true,view:window}));}catch(e){}
    });
    best.click();
    var br=best.getBoundingClientRect();
    return 'clicked:'+bestText+'@'+Math.round(br.left)+','+Math.round(br.top)+
      ' score='+bestScore+' href='+(best.getAttribute&&best.getAttribute('href')||'')+
      ' cls='+String(best.className||'').slice(0,60);
  }catch(e){ return 'err:'+e; }
})()
"""
        // 找不到频道标签不 reload（会打断在途请求），等后续滚动/再点触发。
        bridge.evalJs(js) { result ->
            bridge.reportStage("点频道 " + result + " paths=[" + bridge.capturedPaths() + "]")
            onResult?.invoke(result)
        }
    }

    // 点官方主页 tab（笔记/收藏/赞过）：clickChannel 的精确文本+
    // 顶部位置口径对主页不成立——tab 在资料头下方（top 常 >300）、
    // 文案可能带计数或变体（我赞过的/我的收藏）、结构可能是
    // 图标+文字多子节点。现：页面守卫先行（不在主页直接报
    // wrong-page 让调用方重新导航，不在消息页盲点）；文案变体+
    // 前缀带计数+aria/title+href tab 参数多路匹配；以「笔记」tab
    // 的同排兄弟加分锚定 tab 栏；找不到时探针回传 tab 栏实际
    // 文案，截图即可见官方现行文案。
    private fun clickProfileTab(tab: String, onResult: (String) -> Unit) {
        val variants = when (tab) {
            "collect" -> "收藏|我的收藏|收藏的笔记|收藏夹"
            "liked" -> "赞过|我赞过的|赞过的|点赞|喜欢"
            else -> "笔记|我的笔记|作品"
        }
        val js = """
(function(){
  try{
    if(location.pathname.indexOf('/user/profile/')!==0)
      return 'wrong-page:'+location.pathname;
    var labels=${JSONObject.quote(variants)}.split('|');
    var tabKey=${JSONObject.quote(tab)};
    function textHit(text){
      for(var i=0;i<labels.length;i++){
        if(text===labels[i]) return true;
        // 文案带计数：「赞过 12」「收藏·3」等，前缀后须是分隔符/数字。
        if(text.indexOf(labels[i])===0&&text.length<=labels[i].length+6&&
           /[\s·:：0-9]/.test(text.charAt(labels[i].length))) return true;
      }
      return false;
    }
    var els=document.querySelectorAll('a,div,span,li,button,[role="tab"]');
    // 先找「笔记」锚点：主页 tab 栏同排兄弟是最可靠的定位信号。
    var anchor=null;
    for(var a=0;a<els.length;a++){
      var at=(els[a].textContent||'').trim();
      if(at!=='笔记'&&at!=='我的笔记') continue;
      var ar=els[a].getBoundingClientRect();
      if(ar.width<16||ar.width>180||ar.height<=0||ar.bottom<=0) continue;
      anchor=els[a]; break;
    }
    var best=null,bestScore=-1,bestText='';
    var probe=[];
    for(var i=0;i<els.length;i++){
      var el=els[i];
      if(el.children.length>3) continue;
      var text=(el.textContent||'').trim();
      var aria=(el.getAttribute&&
        (el.getAttribute('aria-label')||el.getAttribute('title')||''))||'';
      var href=(el.getAttribute&&el.getAttribute('href'))||'';
      var r=el.getBoundingClientRect();
      if(r.width<16||r.width>220||r.height<=0||r.height>90||r.bottom<=0) continue;
      var cls=String(el.className||'')+' '+
        String(el.parentElement&&el.parentElement.className||'');
      var tabish=/tab|channel|nav|menu/i.test(cls)||
        el.getAttribute('role')==='tab';
      if(tabish&&text.length>0&&text.length<=8&&probe.indexOf(text)<0&&
         probe.length<10) probe.push(text);
      var hit=textHit(text)||textHit(aria.trim())||
        href.indexOf('tab='+tabKey)>=0||
        (tabKey==='liked'&&href.indexOf('tab=like')>=0)||
        (tabKey!=='notes'&&href.indexOf('/'+tabKey)>=0);
      if(!hit) continue;
      var score=0;
      if(tabish) score+=3;
      if(el.tagName==='A'||el.tagName==='BUTTON') score+=2;
      if(anchor&&el!==anchor){
        var p=el.parentElement,q=anchor.parentElement,depth=0;
        while(p&&depth<3){
          if(p===q||p===anchor.parentElement){score+=5-depth;break;}
          p=p.parentElement;depth++;
        }
        var anr=anchor.getBoundingClientRect();
        if(Math.abs(r.top-anr.top)<24) score+=3;
      }
      if(r.left<90) score-=4;
      if(score>bestScore){bestScore=score;best=el;bestText=text||aria;}
    }
    if(!best) return 'notfound:'+tabKey+' tabs=['+probe.join('/')+']';
    var chain=String(best.className||'')+' '+
      String(best.parentElement&&best.parentElement.className||'');
    if(/(^|[\s_-])(active|selected|current)([\s_-]|$)/i.test(chain)||
       best.getAttribute('aria-selected')==='true')
      return 'already:'+bestText;
    ['pointerdown','mousedown','pointerup','mouseup'].forEach(function(t){
      try{best.dispatchEvent(new MouseEvent(t,{bubbles:true,cancelable:true,view:window}));}catch(e){}
    });
    best.click();
    var br=best.getBoundingClientRect();
    return 'clicked:'+bestText+'@'+Math.round(br.left)+','+Math.round(br.top)+
      ' score='+bestScore+
      ' href='+(best.getAttribute&&best.getAttribute('href')||'')+
      ' cls='+String(best.className||'').slice(0,60);
  }catch(e){ return 'err:'+e; }
})()
"""
        bridge.evalJs(js) { result ->
            bridge.reportStage("点主页tab " + result + " paths=[" + bridge.capturedPaths() + "]")
            onResult(result)
        }
    }

    private fun clickExpand() {
        bridge.evalJs(
            "(function(){var els=document.querySelectorAll('div,span,a');" +
                "for(var i=0;i<els.length;i++){var t=(els[i].textContent||'').trim();" +
                "if(t.indexOf('展开')===0&&t.length<12){els[i].click();return 'clicked';}}" +
                "return 'notfound';})()"
        )
    }

    private fun parseCommentPage(root: JSONObject): CommentPage {
        val data = root.optJSONObject("data") ?: root
        val arr = data.optJSONArray("comments") ?: data.optJSONArray("comment_list")
            ?: data.optJSONArray("list") ?: root.optJSONArray("comments") ?: JSONArray()
        val comments = ArrayList<RudaComment>()
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { parseComment(it)?.let { c -> comments.add(c) } }
        }
        bridge.reportStage("解析评论 原始=" + arr.length() + " 成功=" + comments.size +
            " paths=[" + bridge.capturedPaths() + "]")
        return CommentPage(
            comments = comments,
            cursor = data.optString("cursor").ifBlank { data.optString("next_cursor") },
            hasMore = data.optBoolean("has_more", data.optBoolean("hasMore", comments.isNotEmpty()))
        )
    }

    private fun parseComment(obj: JSONObject): RudaComment? {
        val id = obj.optString("id").ifBlank { obj.optString("comment_id") }
            .ifBlank { obj.optString("commentId") }
        if (id.isBlank()) return null
        val subs = ArrayList<RudaComment>()
        val subArr = obj.optJSONArray("sub_comments") ?: obj.optJSONArray("sub_comment_list")
            ?: obj.optJSONArray("subComments")
        if (subArr != null) {
            for (i in 0 until subArr.length()) {
                subArr.optJSONObject(i)?.let { parseComment(it)?.let { c -> subs.add(c) } }
            }
        }
        return RudaComment(
            id = id,
            content = obj.optString("content").ifBlank { obj.optString("text") },
            author = parseUser(obj.optJSONObject("user_info") ?: obj.optJSONObject("user")
                ?: obj.optJSONObject("author")),
            likeCount = obj.optString("like_count").ifBlank { obj.optString("liked_count") },
            timeText = formatTime(
                obj.optLong("create_time").takeIf { it > 0 } ?: obj.optLong("time")
            ),
            subCount = obj.optInt("sub_comment_count", subs.size),
            subComments = subs,
            subCursor = obj.optString("sub_comment_cursor")
                .ifBlank { obj.optString("sub_cursor") }
        )
    }

    private fun parseNote(item: JSONObject): RudaNote? {
        // homefeed 结构：id/xsec_token 在外层 item，note_card 内通常无 id。
        // 主页笔记/收藏/赞过结构更杂：flat 笔记、note_info/item_info
        // 包裹、link 里带 id+token 都有，逐层兜底。
        // model_type 只作参考不作过滤（缺失/变体别整批丢）。
        val card = item.optJSONObject("note_card") ?: item.optJSONObject("note")
            ?: item.optJSONObject("card") ?: item.optJSONObject("note_info")
            ?: item.optJSONObject("item_info") ?: item
        fun field(vararg keys: String): String {
            for (holder in listOf(item, card)) {
                for (key in keys) {
                    val text = holder.optString(key).trim()
                    if (text.isNotBlank() && text != "null") return text
                }
            }
            return ""
        }
        var token = field("xsec_token", "xsecToken")
        var outerId = field("note_id", "noteId")
        if (outerId.isBlank() && card !== item) outerId = item.optString("id")
        // link/url/href 里常带 /explore/<id>?xsec_token=…，最后兜底。
        if (token.isBlank() || outerId.isBlank()) {
            val link = field("link", "url", "href", "share_url", "note_url")
            if (link.isNotBlank()) {
                if (outerId.isBlank()) {
                    outerId = Regex("/(?:explore|discovery/item)/([0-9a-zA-Z]+)")
                        .find(link)?.groupValues?.getOrNull(1).orEmpty()
                }
                if (token.isBlank()) {
                    token = Regex("[?&]xsec_token=([^&#]+)")
                        .find(link)?.groupValues?.getOrNull(1).orEmpty()
                }
            }
        }
        val source = field("xsec_source", "xsecSource")
        return parseNoteCard(card, token, outerId, source)
            ?.copy(isPrivate = detectPrivate(item) || detectPrivate(card))
    }

    // 私密判定：字段形态各接口不一，布尔/数字/字符串全认。
    // permission/visible 类数字码：0 公开，1 仅自己（常见口径）；
    // 字符串含 private/only/self/私密/仅自己 判私密。
    private fun detectPrivate(obj: JSONObject): Boolean {
        for (key in listOf(
            "is_private", "isPrivate", "private", "only_self",
            "onlySelf", "self_only", "is_only_self"
        )) {
            val v = obj.opt(key) ?: continue
            if (v == true || v.toString() == "1" ||
                v.toString().equals("true", true)) return true
        }
        for (key in listOf(
            "privacy", "privacy_type", "privacyType", "visible_type",
            "visibleType", "visibility", "permission", "permission_type",
            "note_permission", "view_permission"
        )) {
            val v = obj.opt(key) ?: continue
            if (v is JSONObject) {
                if (detectPrivate(v)) return true
                continue
            }
            val text = v.toString().trim().lowercase()
            if (text == "1" || text.contains("private") ||
                text.contains("only") || text.contains("self") ||
                text.contains("私密") || text.contains("仅自己")) return true
        }
        // 角标/标签文案兜底：私密笔记常带 lock/private badge。
        for (key in listOf("badge", "corner_badge", "privacy_badge", "label")) {
            val text = obj.optString(key).lowercase()
            if (text.contains("private") || text.contains("私密") ||
                text.contains("仅自己")) return true
        }
        return false
    }

    private fun parseNoteCard(
        card: JSONObject,
        token: String,
        fallbackId: String = "",
        xsecSource: String = ""
    ): RudaNote? {
        val id = card.optString("note_id").ifBlank { card.optString("id") }
            .ifBlank { card.optString("noteId") }.ifBlank { fallbackId }
        if (id.isBlank()) return null
        val images = ArrayList<String>()
        var firstImageWidth = 0
        var firstImageHeight = 0
        val imageList = card.optJSONArray("image_list") ?: card.optJSONArray("images")
            ?: card.optJSONArray("imageList") ?: card.optJSONArray("pic_list")
            ?: card.optJSONArray("pictures")
        if (imageList != null) {
            for (i in 0 until imageList.length()) {
                val img = imageList.optJSONObject(i)
                val url = if (img != null) bestImageUrl(img)
                    else normalizeRudaImageUrl(imageList.optString(i))
                if (url.isNotBlank()) {
                    if (images.isEmpty() && img != null) {
                        firstImageWidth = img.optInt("width", img.optInt("w"))
                        firstImageHeight = img.optInt("height", img.optInt("h"))
                    }
                    images.add(url)
                }
            }
        }
        val interact = card.optJSONObject("interact_info")
            ?: card.optJSONObject("interactInfo") ?: card
        val video = card.optJSONObject("video")
        val stream = video?.optJSONObject("media")?.optJSONObject("stream")
        val videoUrl = firstStreamUrl(stream, "h264").ifBlank { firstStreamUrl(stream, "h265") }
        val originKey = video?.optJSONObject("consumer")?.optString("origin_video_key").orEmpty()
        val tags = ArrayList<String>()
        val tagList = card.optJSONArray("tag_list") ?: card.optJSONArray("tags")
        if (tagList != null) {
            for (i in 0 until tagList.length()) {
                val name = tagList.optJSONObject(i)?.optString("name")
                    ?: tagList.optString(i)
                if (name.isNotBlank()) tags.add(name)
            }
        }
        // 封面形态：cover 对象（url_default/info_list）、cover 字符串、
        // cover_url 等直字段、video 封面、首图。主页收藏接口与
        // homefeed 字段不完全一致，全部兜底且统一规范化协议。
        val coverObj = card.optJSONObject("cover")
        val coverUrl = listOf(
            coverObj?.let { bestImageUrl(it) }.orEmpty(),
            normalizeRudaImageUrl(card.optString("cover")),
            normalizeRudaImageUrl(card.optString("cover_url")),
            normalizeRudaImageUrl(card.optString("coverUrl")),
            normalizeRudaImageUrl(card.optString("cover_image")),
            normalizeRudaImageUrl(card.optString("image")),
            normalizeRudaImageUrl(card.optString("pic_url")),
            normalizeRudaImageUrl(card.optString("thumbnail")),
            video?.optJSONObject("cover")?.let { bestImageUrl(it) }.orEmpty(),
            normalizeRudaImageUrl(video?.optString("cover").orEmpty()),
            normalizeRudaImageUrl(card.optString("video_cover")),
            images.firstOrNull().orEmpty()
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        val timeRaw = card.optLong("time").takeIf { it > 0 }
            ?: card.optLong("create_time").takeIf { it > 0 }
            ?: card.optLong("timestamp")
        return RudaNote(
            id = id,
            xsecToken = token.ifBlank { card.optString("xsec_token") }
                .ifBlank { card.optString("xsecToken") },
            xsecSource = xsecSource.ifBlank { "pc_feed" },
            title = card.optString("display_title").ifBlank { card.optString("title") }
                .ifBlank { card.optString("name") },
            desc = card.optString("desc").ifBlank { card.optString("description") }
                .ifBlank { card.optString("content") },
            type = card.optString("type", "normal"),
            coverUrl = coverUrl,
            coverWidth = coverObj?.optInt("width", coverObj.optInt("w"))
                ?.takeIf { it > 0 } ?: card.optInt("cover_width")
                .takeIf { it > 0 } ?: firstImageWidth,
            coverHeight = coverObj?.optInt("height", coverObj.optInt("h"))
                ?.takeIf { it > 0 } ?: card.optInt("cover_height")
                .takeIf { it > 0 } ?: firstImageHeight,
            imageUrls = images,
            videoUrl = videoUrl,
            originVideoUrl = if (originKey.isNotBlank()) {
                "https://sns-video-bd.xhscdn.com/$originKey"
            } else "",
            author = parseUser(card.optJSONObject("user") ?: card.optJSONObject("user_info")
                ?: card.optJSONObject("author") ?: card.optJSONObject("owner")),
            likedCount = interact.optString("liked_count")
                .ifBlank { interact.optString("like_count") }
                .ifBlank { interact.optString("likedCount") },
            collectedCount = interact.optString("collected_count")
                .ifBlank { interact.optString("collect_count") },
            commentCount = interact.optString("comment_count"),
            liked = interact.optBoolean("liked"),
            collected = interact.optBoolean("collected"),
            tags = tags,
            timeText = formatTime(timeRaw),
            isPrivate = detectPrivate(card)
        )
    }

    private fun parseUser(obj: JSONObject?): RudaUser {
        if (obj == null) return RudaUser()
        var avatar = listOf(
            obj.optString("avatar"), obj.optString("avatar_url"),
            obj.optString("avatarUrl"), obj.optString("head_image"),
            obj.optString("image")
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        if (avatar.isBlank()) {
            obj.optJSONObject("avatar")?.let { avatar = bestImageUrl(it) }
        }
        if (avatar.isBlank()) {
            val images = obj.optJSONArray("images")
            if (images != null && images.length() > 0) {
                val first = images.optJSONObject(0)
                avatar = if (first != null) bestImageUrl(first)
                    else images.optString(0)
            }
        }
        return RudaUser(
            id = obj.optString("user_id").ifBlank { obj.optString("id") }
                .ifBlank { obj.optString("userId") },
            name = obj.optString("nickname").ifBlank { obj.optString("nickName") }
                .ifBlank { obj.optString("name") }
                .ifBlank { obj.optString("nick_name") }
                .ifBlank { obj.optString("user_name") },
            avatar = normalizeRudaImageUrl(avatar)
        )
    }

    // 图片源优选：url_default 是默认大图，url_pre 是带水印预览只作兜底；
    // info_list 按 scene 选，WB_DFT 优先、WB_PRV 预览垫底。
    // 选出的 URL 规范化协议后存模型，无水印变换在显示与下载时做，
    // 变换失败才能回退原 URL。
    private fun bestImageUrl(obj: JSONObject): String {
        for (key in listOf(
            "url_default", "urlDefault", "default_url", "origin_url",
            "original_url", "url", "src", "file_url"
        )) {
            val value = obj.optString(key)
            if (value.isNotBlank()) return normalizeRudaImageUrl(value)
        }
        val infoList = obj.optJSONArray("info_list")
        if (infoList != null) {
            var nonPreview = ""
            var first = ""
            for (i in 0 until infoList.length()) {
                val entry = infoList.optJSONObject(i) ?: continue
                val entryUrl = listOf(
                    entry.optString("url"), entry.optString("url_default"),
                    entry.optString("src")
                ).firstOrNull { it.isNotBlank() }.orEmpty()
                if (entryUrl.isBlank()) continue
                if (first.isBlank()) first = entryUrl
                val scene = entry.optString("scene").uppercase()
                if (scene.contains("DFT")) return normalizeRudaImageUrl(entryUrl)
                if (!scene.contains("PRV") && nonPreview.isBlank()) {
                    nonPreview = entryUrl
                }
            }
            if (nonPreview.isNotBlank()) return normalizeRudaImageUrl(nonPreview)
            val pre = obj.optString("url_pre")
            if (pre.isNotBlank()) return normalizeRudaImageUrl(pre)
            return normalizeRudaImageUrl(first)
        }
        // 只有 file_id 时拼 ci 原图（前缀目录斜杠保留，剥掉会 404）。
        val fileId = listOf("file_id", "fileId", "trace_id", "traceId")
            .firstNotNullOfOrNull { obj.optString(it).takeIf { v -> v.isNotBlank() } }
        if (fileId != null) {
            return "https://ci.xiaohongshu.com/${fileId.trim('/')}?imageView2/2/w/0/format/jpg"
        }
        val pre = obj.optString("url_pre")
        if (pre.isNotBlank()) return normalizeRudaImageUrl(pre)
        return ""
    }

    private fun firstStreamUrl(stream: JSONObject?, codec: String): String {
        val arr = stream?.optJSONArray(codec) ?: return ""
        if (arr.length() == 0) return ""
        val first = arr.optJSONObject(0) ?: return ""
        return first.optString("master_url", first.optString("url"))
    }

    private fun formatTime(raw: Long): String {
        if (raw <= 0L) return ""
        val millis = if (raw < 100_000_000_000L) raw * 1000L else raw
        val diff = System.currentTimeMillis() - millis
        return when {
            diff < 60_000L -> "刚刚"
            diff < 3_600_000L -> "${diff / 60_000L}分钟前"
            diff < 86_400_000L -> "${diff / 3_600_000L}小时前"
            diff < 30L * 86_400_000L -> "${diff / 86_400_000L}天前"
            else -> java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA)
                .format(java.util.Date(millis))
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        private val CHANNEL_LABELS = mapOf(
            "homefeed_recommend" to "推荐",
            "homefeed.fashion_v3" to "穿搭",
            "homefeed.food_v3" to "美食",
            "homefeed.travel_v3" to "旅行",
            "homefeed.home_v3" to "家居",
            "homefeed.digital_v3" to "数码",
            "homefeed.shop_v3" to "探店",
            "homefeed.beauty_v3" to "护肤",
            "homefeed.sports_v3" to "运动",
            "homefeed.game_v3" to "游戏"
        )
        // 已知发现频道 category：关注/同城 match 排除这些后，
        // 其余 homefeed 响应都算点 tab 后官方发的。
        private val DISCOVER_CATEGORIES = CHANNEL_LABELS.keys
    }
}
