package org.nsh07.pomodoro.ui

import org.jetbrains.compose.resources.DrawableResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.open_in_browser
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.person

/**
 * Pixiv-Shaft 风格的搜索模式枚举：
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
        description = "解析 pixiv.net 作品/画师/小说/图片直链并直达"
    );

    companion object {
        fun fromCode(code: Int): PtiloSearchType =
            entries.firstOrNull { it.code == code } ?: SMART
    }
}

/**
 * Pixiv 网址智能解析结果目标类型。
 */
sealed class PixivUrlTarget {
    data class Illust(val id: Long) : PixivUrlTarget()
    data class Artist(val id: Long) : PixivUrlTarget()
    data class Novel(val id: Long) : PixivUrlTarget()
    data class ExternalWeb(val url: String) : PixivUrlTarget()
}

private val ILLUST_URL_REGEX = Regex("""(?:artworks/|/i/|illust_id=)(\d+)""", RegexOption.IGNORE_CASE)
private val PXIMG_ILLUST_REGEX = Regex("""i\.pximg\.net/.*/(\d+)_p\d+""", RegexOption.IGNORE_CASE)
private val NOVEL_URL_REGEX = Regex("""(?:novel/(?:show\.php\?.*id=)?|/n/)(\d+)""", RegexOption.IGNORE_CASE)
private val USER_URL_REGEX = Regex("""(?:users/|/u/|member\.php\?.*id=)(\d+)""", RegexOption.IGNORE_CASE)
private val SHAFT_INTENT_ILLUST = Regex("""(?:pixiv|shaftintent)://illusts?/(\d+)""", RegexOption.IGNORE_CASE)
private val SHAFT_INTENT_USER = Regex("""(?:pixiv|shaftintent)://users?/(\d+)""", RegexOption.IGNORE_CASE)
private val SHAFT_INTENT_NOVEL = Regex("""(?:pixiv|shaftintent)://novels?/(\d+)""", RegexOption.IGNORE_CASE)

/**
 * 解析用户输入的链接，提取 Pixiv 插画、画师、小说或普通网页目标。
 */
fun parsePixivUrl(raw: String): PixivUrlTarget? {
    val text = raw.trim()
    if (!text.startsWith("http://", ignoreCase = true) &&
        !text.startsWith("https://", ignoreCase = true) &&
        !text.startsWith("pixiv://", ignoreCase = true) &&
        !text.startsWith("shaftintent://", ignoreCase = true)
    ) {
        return null
    }

    // 1. App Scheme (pixiv://, shaftintent://)
    SHAFT_INTENT_ILLUST.find(text)?.let { return PixivUrlTarget.Illust(it.groupValues[1].toLong()) }
    SHAFT_INTENT_USER.find(text)?.let { return PixivUrlTarget.Artist(it.groupValues[1].toLong()) }
    SHAFT_INTENT_NOVEL.find(text)?.let { return PixivUrlTarget.Novel(it.groupValues[1].toLong()) }

    // 2. Web URL
    // 小说链接（优先于普通用户链接匹配）
    NOVEL_URL_REGEX.find(text)?.let { return PixivUrlTarget.Novel(it.groupValues[1].toLong()) }

    // 插画链接与 pximg 图片直链
    ILLUST_URL_REGEX.find(text)?.let { return PixivUrlTarget.Illust(it.groupValues[1].toLong()) }
    PXIMG_ILLUST_REGEX.find(text)?.let { return PixivUrlTarget.Illust(it.groupValues[1].toLong()) }

    // 画师主页链接
    USER_URL_REGEX.find(text)?.let { return PixivUrlTarget.Artist(it.groupValues[1].toLong()) }

    return PixivUrlTarget.ExternalWeb(text)
}

private val NUMERIC_PATTERN = Regex("""(?:^|\b|#|\D)([1-9]\d{3,9})(?:$|\b|\D)""")

/**
 * 从输入文本中提取数字 ID（4-10 位纯数字，支持前缀 #）。
 */
fun extractNumericId(text: String): Long? {
    val trimmed = text.trim().removePrefix("#").trim()
    if (trimmed.all { it.isDigit() } && trimmed.length in 4..10) {
        return trimmed.toLongOrNull()
    }
    return NUMERIC_PATTERN.find(text)?.groupValues?.get(1)?.toLongOrNull()
}

/**
 * 对应 Shaft 的 SearchTypeUtil.getSuggestSearchType:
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
            return when (urlTarget) {
                is PixivUrlTarget.Illust -> listOf(SearchSmartSuggestion.JumpIllust(urlTarget.id, label = "打开插画 #${urlTarget.id}"))
                is PixivUrlTarget.Artist -> listOf(SearchSmartSuggestion.JumpArtist(urlTarget.id, label = "打开画师 #${urlTarget.id}"))
                is PixivUrlTarget.Novel -> listOf(SearchSmartSuggestion.JumpNovel(urlTarget.id, label = "打开小说 #${urlTarget.id}"))
                is PixivUrlTarget.ExternalWeb -> listOf(SearchSmartSuggestion.OpenWeb(urlTarget.url, label = "打开网页链接"))
            }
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
            return when (urlTarget) {
                is PixivUrlTarget.Illust -> listOf(SearchSmartSuggestion.JumpIllust(urlTarget.id, label = "剪贴板插画 #${urlTarget.id}", isClipboard = true))
                is PixivUrlTarget.Artist -> listOf(SearchSmartSuggestion.JumpArtist(urlTarget.id, label = "剪贴板画师 #${urlTarget.id}", isClipboard = true))
                is PixivUrlTarget.Novel -> listOf(SearchSmartSuggestion.JumpNovel(urlTarget.id, label = "剪贴板小说 #${urlTarget.id}", isClipboard = true))
                is PixivUrlTarget.ExternalWeb -> listOf(SearchSmartSuggestion.OpenWeb(urlTarget.url, label = "剪贴板链接", isClipboard = true))
            }
        }

        val clipNumId = extractNumericId(clip)
        if (clipNumId != null) {
            return if (clipNumId > 10_000_000L) {
                listOf(SearchSmartSuggestion.JumpIllust(clipNumId, label = "剪贴板插画 #$clipNumId", isClipboard = true))
            } else {
                listOf(SearchSmartSuggestion.JumpArtist(clipNumId, label = "剪贴板画师 #$clipNumId", isClipboard = true))
            }
        }
    }

    return emptyList()
}
