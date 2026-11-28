package org.nsh07.pomodoro.ui

import ceui.pixiv.utils.extractPixivId
import org.jetbrains.compose.resources.DrawableResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.open_in_browser
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.person
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Pixiv-Shaft 风格的搜索模式枚举（与上游 `SearchTypeUtil` 6 种模式 1:1 对齐）：
 * 0: 关键词搜索 (Keyword)
 * 1: ID搜插画 (Illust ID)
 * 2: ID搜画师 (Artist ID)
 * 3: ID搜小说 (Novel ID)
 * 4: 网址智能跳转 (URL smart jump)
 * 5: 智能搜索 (Smart search，默认综合模式)
 */
enum class PtiloSearchType(
    val code: Int,
    val title: String,
    val shortLabel: String,
    val placeholder: String,
    val icon: DrawableResource,
    val description: String
) {
    SMART(
        code = 5,
        title = "智能搜索",
        shortLabel = "智能",
        placeholder = "搜索标签，或直接粘贴作品ID/画师UID/网页链接…",
        icon = Res.drawable.bolt,
        description = "自动识别标签关键词、作品ID、画师UID或Pixiv网址"
    ),
    KEYWORD(
        code = 0,
        title = "关键词搜索",
        shortLabel = "关键词",
        placeholder = "搜索标签、作品名或角色…",
        icon = Res.drawable.label,
        description = "按作品标签、标题或角色名称检索"
    ),
    ILLUST_ID(
        code = 1,
        title = "ID搜插画",
        shortLabel = "插画ID",
        placeholder = "输入插画/漫画作品 ID (纯数字)…",
        icon = Res.drawable.palette,
        description = "根据作品 ID 直接打开插画或漫画详情"
    ),
    ARTIST_ID(
        code = 2,
        title = "ID搜画师",
        shortLabel = "画师ID",
        placeholder = "输入画师用户 UID (纯数字)…",
        icon = Res.drawable.person,
        description = "根据画师 UID 直接前往画师主页"
    ),
    NOVEL_ID(
        code = 3,
        title = "ID搜小说",
        shortLabel = "小说ID",
        placeholder = "输入小说作品 ID (纯数字)…",
        icon = Res.drawable.mobile_text,
        description = "根据作品 ID 直接进入小说阅读"
    ),
    URL_JUMP(
        code = 4,
        title = "网址智能跳转",
        shortLabel = "网址跳转",
        placeholder = "输入或粘贴 Pixiv 网页链接…",
        icon = Res.drawable.open_in_browser,
        description = "解析 pixiv.net 作品/画师/小说/特辑/图片直链并直达"
    );

    companion object {
        fun fromCode(code: Int): PtiloSearchType =
            entries.firstOrNull { it.code == code } ?: SMART
    }
}

/**
 * Pixiv 网址智能解析结果目标类型（完整对齐上游 `OutWakeActivity` 路由矩阵）。
 */
sealed class PixivUrlTarget {
    data class Illust(val id: Long) : PixivUrlTarget()
    data class Artist(val id: Long) : PixivUrlTarget()
    data class Novel(val id: Long) : PixivUrlTarget()
    data class NovelSeries(val id: Long) : PixivUrlTarget()
    data class Pixivision(val articleId: Long, val url: String) : PixivUrlTarget()
    data class TagSearch(val keyword: String) : PixivUrlTarget()
    data class ExternalWeb(val url: String) : PixivUrlTarget()
}

private val BARE_KNOWN_HOST_REGEX = Regex(
    """^(?:www\.)?(?:pixiv\.net|i\.pximg\.net|pixiv\.me|pixivision\.net)/.+""",
    RegexOption.IGNORE_CASE
)
private val ILLUST_URL_REGEX = Regex("""(?:artworks/|/i/|illust_id=)(\d+)""", RegexOption.IGNORE_CASE)
private val PXIMG_ILLUST_REGEX = Regex("""i\.pximg\.net/.*/(\d+)(?:_p\d+|_master\d+|_square\d+|_custom\d+)?\.""", RegexOption.IGNORE_CASE)
private val NOVEL_SERIES_URL_REGEX = Regex("""novel/series/(\d+)""", RegexOption.IGNORE_CASE)
private val NOVEL_URL_REGEX = Regex("""(?:novel/(?:show\.php\?[^#\s]*\bid=)?|/n/)(\d+)""", RegexOption.IGNORE_CASE)
private val USER_URL_REGEX = Regex("""(?:users/|/u/|member\.php\?[^#\s]*\bid=)(\d+)""", RegexOption.IGNORE_CASE)
private val PIXIVISION_ARTICLE_REGEX = Regex("""pixivision\.net/(?:[a-z-]+/)?a/(\d+)""", RegexOption.IGNORE_CASE)
private val PIXIV_TAGS_URL_REGEX = Regex("""pixiv\.net/(?:[a-z-]+/)?tags/([^/?#]+)""", RegexOption.IGNORE_CASE)
private val SHAFT_INTENT_ILLUST = Regex("""(?:pixiv|shaftintent)://illusts?/(\d+)""", RegexOption.IGNORE_CASE)
private val SHAFT_INTENT_USER = Regex("""(?:pixiv|shaftintent)://users?/(\d+)""", RegexOption.IGNORE_CASE)
private val SHAFT_INTENT_NOVEL = Regex("""(?:pixiv|shaftintent)://novels?/(\d+)""", RegexOption.IGNORE_CASE)
private val QUERY_ID_REGEX = Regex("""[?&]id=(\d+)""", RegexOption.IGNORE_CASE)

/**
 * 解析用户输入的链接，提取 Pixiv 插画、画师、小说、小说系列、Pixivision 特辑、标签搜索或普通网页目标。
 * 复用上游 `ceui.pixiv.utils.extractPixivId` 与 `OutWakeActivity` 路由优先级。
 */
fun parsePixivUrl(raw: String): PixivUrlTarget? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    val text = when {
        trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("pixiv://", ignoreCase = true) ||
            trimmed.startsWith("shaftintent://", ignoreCase = true) -> trimmed
        BARE_KNOWN_HOST_REGEX.matches(trimmed) -> "https://$trimmed"
        else -> return null
    }

    // 1. 直接复用上游 Shaft `extractPixivId` 解析 pixiv:// 协议
    val upstreamLink = extractPixivId(text)
    if (upstreamLink.type != "others") {
        val parsedId = upstreamLink.value.toLongOrNull()
        if (parsedId != null && parsedId > 0L) {
            return when (upstreamLink.type) {
                "illusts" -> PixivUrlTarget.Illust(parsedId)
                "users" -> PixivUrlTarget.Artist(parsedId)
                "novels" -> PixivUrlTarget.Novel(parsedId)
                else -> PixivUrlTarget.ExternalWeb(text)
            }
        }
    }

    // 2. shaftintent://search?... 外部搜索 deep link（对齐 OutWakeActivity.handleExternalSearch）
    if (text.startsWith("shaftintent://search", ignoreCase = true)) {
        parseShaftSearchDeepLink(text)?.let { return it }
    }

    // 3. 兼容单数/复数 App Scheme（pixiv://, shaftintent://）
    SHAFT_INTENT_ILLUST.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return PixivUrlTarget.Illust(it) }
    SHAFT_INTENT_USER.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return PixivUrlTarget.Artist(it) }
    SHAFT_INTENT_NOVEL.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return PixivUrlTarget.Novel(it) }

    // 4. Web URL 路由（遵循 OutWakeActivity 优先级）
    // 4.1 小说系列与单篇小说（优先于普通用户链接匹配）
    NOVEL_SERIES_URL_REGEX.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let {
        return PixivUrlTarget.NovelSeries(it)
    }
    NOVEL_URL_REGEX.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let {
        return PixivUrlTarget.Novel(it)
    }

    // 4.2 Pixivision 特辑文章
    PIXIVISION_ARTICLE_REGEX.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let {
        return PixivUrlTarget.Pixivision(it, text)
    }

    // 4.3 插画链接与 i.pximg.net 图片直链
    ILLUST_URL_REGEX.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return PixivUrlTarget.Illust(it) }
    PXIMG_ILLUST_REGEX.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return PixivUrlTarget.Illust(it) }

    // 4.4 画师主页链接
    USER_URL_REGEX.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return PixivUrlTarget.Artist(it) }

    // 4.5 Pixiv 标签搜索页链接 (https://www.pixiv.net/tags/{tag}/artworks)
    PIXIV_TAGS_URL_REGEX.find(text)?.groupValues?.getOrNull(1)?.let { encoded ->
        val decoded = decodeUrlSegment(encoded).trim()
        if (decoded.isNotEmpty()) return PixivUrlTarget.TagSearch(decoded)
    }

    // 4.6 旧版 pixiv.net?id=... 兜底（仅限 pixiv.net 域，避免误伤普通网页）
    if (text.contains("pixiv.net", ignoreCase = true)) {
        QUERY_ID_REGEX.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let {
            return PixivUrlTarget.Artist(it)
        }
    }

    return PixivUrlTarget.ExternalWeb(text)
}

private fun parseShaftSearchDeepLink(url: String): PixivUrlTarget? {
    val params = parseQueryParams(url)
    var illustId = params["illust_id"]
    var userId = params["user_id"]
    var novelId = params["novel_id"]
    var keyword = params["keyword"]
    val key = params["key"]
    val type = params["type"]

    if (illustId.isNullOrBlank() && userId.isNullOrBlank() && novelId.isNullOrBlank() && !key.isNullOrBlank()) {
        when {
            type.equals("illust", ignoreCase = true) -> illustId = key
            type.equals("user", ignoreCase = true) -> userId = key
            type.equals("novel", ignoreCase = true) -> novelId = key
            keyword.isNullOrBlank() -> keyword = key
        }
    }

    illustId?.filter(Char::isDigit)?.toLongOrNull()?.takeIf { it > 0L }?.let { return PixivUrlTarget.Illust(it) }
    userId?.filter(Char::isDigit)?.toLongOrNull()?.takeIf { it > 0L }?.let { return PixivUrlTarget.Artist(it) }
    novelId?.filter(Char::isDigit)?.toLongOrNull()?.takeIf { it > 0L }?.let { return PixivUrlTarget.Novel(it) }
    keyword?.trim()?.takeIf { it.isNotEmpty() }?.let { return PixivUrlTarget.TagSearch(it) }
    return null
}

private fun parseQueryParams(url: String): Map<String, String> {
    val query = runCatching { URI(url).rawQuery }.getOrNull()
        ?: url.substringAfter('?', "").substringBefore('#')
    if (query.isBlank()) return emptyMap()
    return query.split('&').mapNotNull { pair ->
        if (pair.isBlank()) return@mapNotNull null
        val eq = pair.indexOf('=')
        if (eq <= 0) return@mapNotNull null
        val k = decodeUrlSegment(pair.substring(0, eq))
        val v = decodeUrlSegment(pair.substring(eq + 1))
        k to v
    }.toMap()
}

private fun decodeUrlSegment(raw: String): String =
    runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw)

private val NUMERIC_PATTERN = Regex("""(?:^|\b|#|\D)([1-9]\d{3,9})(?:$|\b|\D)""")

/**
 * 判断用户输入是否为纯数字 ID（允许前导 `#` 及首尾空白）。
 */
fun isPureNumericId(text: String): Boolean {
    val cleaned = text.trim().removePrefix("#").trim()
    return cleaned.isNotEmpty() && cleaned.length in 1..12 && cleaned.all { it.isDigit() }
}

/**
 * 从输入文本中提取数字 ID（4-10 位数字，支持前缀 `#` 或 `id:`）。
 */
fun extractNumericId(text: String): Long? {
    val trimmed = text.trim().removePrefix("#").trim()
    if (trimmed.all { it.isDigit() } && trimmed.length in 4..10) {
        return trimmed.toLongOrNull()
    }
    return NUMERIC_PATTERN.find(text)?.groupValues?.get(1)?.toLongOrNull()
}

/**
 * 对应 Shaft 的 `SearchTypeUtil.getSuggestSearchType`:
 * - 网址 -> URL_JUMP
 * - 数字 > 10,000,000 -> 偏向 ILLUST_ID
 * - 数字 <= 10,000,000 -> 偏向 ARTIST_ID
 * - 其余文本 -> KEYWORD
 */
fun detectSuggestSearchType(content: String): PtiloSearchType {
    val trimmed = content.trim()
    if (trimmed.isEmpty()) return PtiloSearchType.SMART

    if (parsePixivUrl(trimmed) != null) {
        return PtiloSearchType.URL_JUMP
    }

    val id = extractNumericId(trimmed)
    if (id != null) {
        return if (id > 10_000_000L) {
            PtiloSearchType.ILLUST_ID
        } else {
            PtiloSearchType.ARTIST_ID
        }
    }

    return PtiloSearchType.KEYWORD
}

/**
 * 智能联想建议胶囊模型。
 */
sealed class SearchSmartSuggestion {
    abstract val label: String
    abstract val icon: DrawableResource
    abstract val isClipboard: Boolean

    data class JumpIllust(
        val illustId: Long,
        override val label: String = "插画 #$illustId",
        override val isClipboard: Boolean = false
    ) : SearchSmartSuggestion() {
        override val icon: DrawableResource = Res.drawable.palette
    }

    data class JumpArtist(
        val artistId: Long,
        override val label: String = "画师 #$artistId",
        override val isClipboard: Boolean = false
    ) : SearchSmartSuggestion() {
        override val icon: DrawableResource = Res.drawable.person
    }

    data class JumpNovel(
        val novelId: Long,
        override val label: String = "小说 #$novelId",
        override val isClipboard: Boolean = false
    ) : SearchSmartSuggestion() {
        override val icon: DrawableResource = Res.drawable.mobile_text
    }

    data class JumpNovelSeries(
        val seriesId: Long,
        override val label: String = "小说系列 #$seriesId",
        override val isClipboard: Boolean = false
    ) : SearchSmartSuggestion() {
        override val icon: DrawableResource = Res.drawable.mobile_text
    }

    data class OpenPixivision(
        val articleId: Long,
        val url: String,
        override val label: String = "特辑 #$articleId",
        override val isClipboard: Boolean = false
    ) : SearchSmartSuggestion() {
        override val icon: DrawableResource = Res.drawable.open_in_browser
    }

    data class OpenWeb(
        val url: String,
        override val label: String = "跳转链接",
        override val isClipboard: Boolean = false
    ) : SearchSmartSuggestion() {
        override val icon: DrawableResource = Res.drawable.open_in_browser
    }

    data class SearchKeyword(
        val keyword: String,
        override val label: String = "搜索 \"$keyword\"",
        override val isClipboard: Boolean = false
    ) : SearchSmartSuggestion() {
        override val icon: DrawableResource = Res.drawable.label
    }
}

private fun urlTargetToSuggestion(target: PixivUrlTarget, isClipboard: Boolean): SearchSmartSuggestion {
    val prefix = if (isClipboard) "剪贴板" else "打开"
    return when (target) {
        is PixivUrlTarget.Illust -> SearchSmartSuggestion.JumpIllust(target.id, label = "${prefix}插画 #${target.id}", isClipboard = isClipboard)
        is PixivUrlTarget.Artist -> SearchSmartSuggestion.JumpArtist(target.id, label = "${prefix}画师 #${target.id}", isClipboard = isClipboard)
        is PixivUrlTarget.Novel -> SearchSmartSuggestion.JumpNovel(target.id, label = "${prefix}小说 #${target.id}", isClipboard = isClipboard)
        is PixivUrlTarget.NovelSeries -> SearchSmartSuggestion.JumpNovelSeries(target.id, label = "${prefix}小说系列 #${target.id}", isClipboard = isClipboard)
        is PixivUrlTarget.Pixivision -> SearchSmartSuggestion.OpenPixivision(target.articleId, target.url, label = "${prefix}特辑 #${target.articleId}", isClipboard = isClipboard)
        is PixivUrlTarget.TagSearch -> SearchSmartSuggestion.SearchKeyword(target.keyword, label = if (isClipboard) "剪贴板标签 #${target.keyword}" else "搜索标签 #${target.keyword}", isClipboard = isClipboard)
        is PixivUrlTarget.ExternalWeb -> SearchSmartSuggestion.OpenWeb(target.url, label = if (isClipboard) "剪贴板链接" else "打开网页链接", isClipboard = isClipboard)
    }
}

/**
 * 根据用户当前输入或剪贴板内容，动态解析智能推荐胶囊列表。
 */
fun resolveSmartSuggestions(
    input: String,
    clipboardText: String? = null
): List<SearchSmartSuggestion> {
    val trimmed = input.trim()

    // 1. 用户有明确输入时，依据输入生成直达胶囊
    if (trimmed.isNotEmpty()) {
        val urlTarget = parsePixivUrl(trimmed)
        if (urlTarget != null) {
            return listOf(urlTargetToSuggestion(urlTarget, isClipboard = false))
        }

        val numId = extractNumericId(trimmed)
        if (numId != null) {
            return listOf(
                SearchSmartSuggestion.JumpIllust(numId, label = "插画 #$numId"),
                SearchSmartSuggestion.JumpArtist(numId, label = "画师 #$numId"),
                SearchSmartSuggestion.JumpNovel(numId, label = "小说 #$numId"),
                SearchSmartSuggestion.SearchKeyword(trimmed, label = "关键词 \"$trimmed\"")
            )
        }

        return emptyList()
    }

    // 2. 输入框为空时，若剪贴板内含有 Pixiv 网址或数字 ID，提供剪贴板快速跳转胶囊
    val clip = clipboardText?.trim()
    if (!clip.isNullOrBlank()) {
        val urlTarget = parsePixivUrl(clip)
        if (urlTarget != null) {
            return listOf(urlTargetToSuggestion(urlTarget, isClipboard = true))
        }

        val clipNumId = extractNumericId(clip)
        if (clipNumId != null) {
            return if (clipNumId > 10_000_000L) {
                listOf(
                    SearchSmartSuggestion.JumpIllust(clipNumId, label = "剪贴板插画 #$clipNumId", isClipboard = true),
                    SearchSmartSuggestion.JumpArtist(clipNumId, label = "剪贴板画师 #$clipNumId", isClipboard = true)
                )
            } else {
                listOf(
                    SearchSmartSuggestion.JumpArtist(clipNumId, label = "剪贴板画师 #$clipNumId", isClipboard = true),
                    SearchSmartSuggestion.JumpIllust(clipNumId, label = "剪贴板插画 #$clipNumId", isClipboard = true)
                )
            }
        }
    }

    return emptyList()
}
