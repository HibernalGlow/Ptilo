package org.nsh07.pomodoro.ui.danmaku

import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.domain.PtiloCommentFilterRules
import org.ptilo.core.domain.PtiloSettings

internal expect suspend fun translateDanmakuTexts(
    texts: List<String>,
    settings: PtiloSettings,
): Result<List<String>>

private val imageOrStampPlaceholderRegex = Regex(
    "^\\s*(?:\\[(?:stamp|sticker|image|img|图片|表情|貼圖|スタンプ)(?::[^\\]]*)?]|\\((?:stamp|sticker|image|img|图片|表情)\\))\\s*$",
    RegexOption.IGNORE_CASE,
)

private val inlineImageTagRegex = Regex(
    "!\\[[^\\]]*]\\([^)]*\\)|<img\\b[^>]*>|\\[(?:stamp|sticker|image|img|图片|表情|貼圖|スタンプ)(?::[^\\]]*)?]",
    RegexOption.IGNORE_CASE,
)

private val invisibleOnlyRegex = Regex("^[\\s\\u200B-\\u200D\\uFEFF]+$")
private val urlRegex = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
private val mentionRegex = Regex("@[\\w\\-]+")

/**
 * 判断评论是否为「无文字内容」（空白、不可见字符、纯图片/贴纸/表情/标点）。
 */
internal fun isEmptyOrImageOnlyComment(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return true
    if (invisibleOnlyRegex.matches(trimmed)) return true
    if (imageOrStampPlaceholderRegex.matches(trimmed)) return true
    val withoutImages = inlineImageTagRegex.replace(trimmed, "").trim()
    if (withoutImages.isEmpty()) return true
    return PtiloCommentFilterRules.isEmojiOnlyComment(withoutImages)
}

/**
 * 复用 Shaft 已有的评论过滤系统（[PtiloCommentFilterRules]），拦截广告、引流、违规域名与刷屏重复评论。
 */
internal fun isSpamCommentForDanmaku(raw: String): Boolean {
    if (raw.isBlank()) return false
    return PtiloCommentFilterRules.judgeText(raw) || PtiloCommentFilterRules.isRepetitiveComment(raw)
}

internal fun normalizeCommentText(raw: String): String? {
    val cleaned = inlineImageTagRegex.replace(raw, " ")
        .trim()
        .replace(Regex("\\s+"), " ")
    return cleaned.takeIf { it.isNotEmpty() && !imageOrStampPlaceholderRegex.matches(it) }
}

/**
 * 判断一条评论是否需要自动翻译到 [targetLang]：
 * 若评论本身已是目标语言（如目标为中文时文本含汉字且无假名/谚文），则直接跳过翻译。
 */
internal fun needsTranslationForTarget(text: String, targetLang: String): Boolean {
    val stripped = mentionRegex.replace(urlRegex.replace(text, " "), " ")
        .trim()
    if (stripped.isEmpty()) return false

    var hasHan = false
    var hasKana = false
    var hasHangul = false
    var hasCyrillic = false
    var hasLatin = false

    for (ch in stripped) {
        val code = ch.code
        when {
            code in 0x3040..0x309F || code in 0x30A0..0x30FF || code in 0x31F0..0x31FF -> hasKana = true
            code in 0xAC00..0xD7AF || code in 0x1100..0x11FF || code in 0x3130..0x318F -> hasHangul = true
            code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF -> hasHan = true
            code in 0x0400..0x04FF -> hasCyrillic = true
            ch in 'a'..'z' || ch in 'A'..'Z' -> hasLatin = true
        }
    }

    if (!hasHan && !hasKana && !hasHangul && !hasCyrillic && !hasLatin) {
        return false
    }

    val lang = targetLang.trim().lowercase()
    return when {
        lang.startsWith("zh") -> !(hasHan && !hasKana && !hasHangul)
        lang.startsWith("ja") -> !(hasKana || (hasHan && !hasHangul && !hasLatin && !hasCyrillic))
        lang.startsWith("ko") -> !hasHangul
        lang.startsWith("en") -> !(hasLatin && !hasHan && !hasKana && !hasHangul && !hasCyrillic)
        else -> true
    }
}

internal fun filterCommentsForDanmaku(
    comments: List<IllustCommentDto>,
    filterEmpty: Boolean,
    filterSpam: Boolean,
): List<IllustCommentDto> = comments.filter { c ->
    val spamBlocked = filterSpam && isSpamCommentForDanmaku(c.comment)
    val emptyBlocked = filterEmpty && isEmptyOrImageOnlyComment(c.comment)
    !spamBlocked && !emptyBlocked
}

internal fun buildCommentDanmakuItems(
    comments: List<IllustCommentDto>,
    filterEmpty: Boolean,
    filterSpam: Boolean = true,
    translatedById: Map<Long, String> = emptyMap(),
): List<DanmakuItem> = filterCommentsForDanmaku(comments, filterEmpty, filterSpam)
    .map { c ->
        val translated = translatedById[c.id]?.takeIf { it.isNotBlank() }
        val display = translated ?: normalizeCommentText(c.comment) ?: "[图片/表情评论]"
        DanmakuItem(
            id = "comment:${c.id}",
            sourceType = org.ptilo.core.domain.DanmakuSourceType.COMMENTS,
            payload = DanmakuPayload.Comment(
                commentId = c.id,
                userName = c.userName,
                avatarUrl = c.userAvatarUrl,
                text = display,
            ),
        )
    }
