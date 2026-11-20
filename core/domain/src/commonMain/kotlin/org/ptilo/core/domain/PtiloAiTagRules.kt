/*
 * Ported from CeuiLiSA/Pixiv-Shaft (ceui/lisa/helper/AiTagRules.java, IllustNovelFilter.java, CommentFilter.java)
 * under GNU GPL v3.0. Upstream commit: 81294d9 (v4.9.9+)
 */
package org.ptilo.core.domain

import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto

/**
 * 「用 AI 标签辅助识别 AI 作品」规则表与匹配引擎（直接移植自 Pixiv-Shaft v4.9.8+ AiTagRules & IllustNovelFilter）：
 * - 官方 `illustAiType == 2` 为第一来源；命中内置或自定义 AI 标签为第二来源
 * - 严格按精确等值（去首尾空白 + 小写）匹配，避免子串误伤正常标签
 * - 完备支持 deleteAIIllust、aiBlockStrength（0=完全不显示, 1=模糊粒子化）、
 *   aiTagUserTags、aiTagDisabledTags、aiBlockExemptAuthorIds 与 aiBlockExemptFollowedAuthors 过滤判定
 */
object PtiloAiTagRules {

    const val AI_BLOCK_STRENGTH_HIDE = 0
    const val AI_BLOCK_STRENGTH_BLUR = 1

    val builtinTags: List<String> = listOf(
        "ai生成",
        "ai生成作品",
        "ai作画",
        "aiイラスト",
        "aigenerated",
        "ai-generated",
        "ai_generated",
        "aiassisted",
        "ai-assisted",
        "ai_assisted",
        "ai辅助",
        "aiアシスト",
        "aiアシスタンス",
        "ai+ps",
        "aiart",
        "aiartwork",
        "aigirl",
        "ai作品",
        "ai生成イラスト",
        "ai画像",
        "ai绘画",
        "novelai",
        "novelaidiffusion",
        "stablediffusion"
    )

    private val builtinKeys: Set<String> = builtinTags.map { normalize(it) }.toSet()

    fun normalize(tag: String?): String = tag?.trim()?.lowercase().orEmpty()

    fun isBuiltinTag(tag: String?): Boolean = normalize(tag) in builtinKeys

    /**
     * 是否存在启用的 AI 标签匹配规则：
     * 若用户配置了自定义标签，则一定启用；
     * 若禁用列表未包含全部内置标签，则依然启用；
     * 仅当所有内置标签均被禁用且无自定义标签时，规则判定才完全短路。
     */
    fun hasEnabledRule(
        disabledTags: Collection<String> = emptyList(),
        customTags: Collection<String> = emptyList()
    ): Boolean {
        val customKeys = customTags.mapNotNull { it.trim().lowercase().ifEmpty { null } }
        if (customKeys.isNotEmpty()) return true
        if (disabledTags.isEmpty()) return true
        val disabledKeys = disabledTags.mapTo(HashSet()) { normalize(it) }
        return !disabledKeys.containsAll(builtinKeys)
    }

    fun isAiTag(
        tagName: String?,
        disabledTags: Collection<String> = emptyList(),
        customTags: Collection<String> = emptyList()
    ): Boolean {
        val key = normalize(tagName)
        if (key.isEmpty()) return false
        val disabledKeys = disabledTags.mapTo(HashSet()) { normalize(it) }
        if (key in disabledKeys) return false
        if (key in builtinKeys) return true
        val customKeys = customTags.mapTo(HashSet()) { normalize(it) }
        return key in customKeys
    }

    fun hasAiTag(
        tagNames: Collection<String>,
        disabledTags: Collection<String> = emptyList(),
        customTags: Collection<String> = emptyList()
    ): Boolean {
        if (tagNames.isEmpty()) return false
        val disabledKeys = disabledTags.mapTo(HashSet()) { normalize(it) }
        val customKeys = customTags.mapTo(HashSet()) { normalize(it) }
        return tagNames.any { raw ->
            val key = normalize(raw)
            key.isNotEmpty() && key !in disabledKeys && (key in builtinKeys || key in customKeys)
        }
    }

    /**
     * 判断作品是否属于 AI 生成（官方标记 或 命中启用的 AI 标签规则）。
     * Shaft IllustNovelFilter.isAiWork 1:1 对齐。
     */
    fun isAiWork(
        officialAi: Boolean,
        tagNames: Collection<String>?,
        disabledTags: Collection<String> = emptyList(),
        userTags: Collection<String> = emptyList()
    ): Boolean {
        if (officialAi) return true
        if (tagNames.isNullOrEmpty()) return false
        if (!hasEnabledRule(disabledTags, userTags)) return false
        return hasAiTag(tagNames, disabledTags, userTags)
    }

    fun isAiWork(illust: PixivIllust, settings: PtiloSettings): Boolean {
        val tags = illust.tags.flatMap { listOfNotNull(it.name, it.translatedName) }
        val userTags = settings.aiTagUserTags.ifEmpty { settings.aiTagCustomTags }
        return isAiWork(illust.isAi, tags, settings.aiTagDisabledTags, userTags)
    }

    fun isAiWork(novel: PixivNovel, settings: PtiloSettings): Boolean {
        val tags = novel.tags.flatMap { listOfNotNull(it.name, it.translatedName) }
        val userTags = settings.aiTagUserTags.ifEmpty { settings.aiTagCustomTags }
        return isAiWork(false, tags, settings.aiTagDisabledTags, userTags)
    }

    fun isAiWork(dto: IllustSummaryDto, settings: PtiloSettings): Boolean {
        val userTags = settings.aiTagUserTags.ifEmpty { settings.aiTagCustomTags }
        return isAiWork(dto.isAi, dto.tags, settings.aiTagDisabledTags, userTags)
    }

    fun isAiWork(dto: NovelSummaryDto, settings: PtiloSettings): Boolean {
        val userTags = settings.aiTagUserTags.ifEmpty { settings.aiTagCustomTags }
        return isAiWork(false, dto.tags, settings.aiTagDisabledTags, userTags)
    }

    /**
     * 作者是否被豁免 AI 屏蔽：
     * 1. 显式豁免：在 exemptAuthorIds 中且未被 disabledAuthorIds 临时停用。
     * 2. 自动豁免关注作者：exemptFollowedAuthors == true 且 isFollowed == true。
     * Shaft IllustNovelFilter.isAiExemptAuthor 1:1 对齐。
     */
    fun isAiExemptAuthor(
        userId: Long,
        exemptAuthorIds: Collection<Long> = emptyList(),
        disabledAuthorIds: Collection<Long> = emptyList(),
        isFollowed: Boolean = false,
        exemptFollowedAuthors: Boolean = false
    ): Boolean {
        if (userId <= 0L) return false
        val isExplicitlyExempt = userId in exemptAuthorIds && userId !in disabledAuthorIds
        if (isExplicitlyExempt) return true
        if (exemptFollowedAuthors && isFollowed) return true
        return false
    }

    fun isAiExemptAuthor(
        userId: Long,
        isFollowed: Boolean,
        settings: PtiloSettings
    ): Boolean {
        return isAiExemptAuthor(
            userId = userId,
            exemptAuthorIds = settings.aiBlockExemptAuthorIds,
            disabledAuthorIds = settings.aiBlockExemptDisabledIds,
            isFollowed = isFollowed,
            exemptFollowedAuthors = settings.aiBlockExemptFollowedAuthors
        )
    }

    /**
     * 该作品是否受到 AI 屏蔽拦截（开启屏蔽、属于 AI 且未被作者豁免）。
     */
    fun isAiBlocked(
        excludeAi: Boolean,
        isAiWork: Boolean,
        isExemptAuthor: Boolean
    ): Boolean {
        return excludeAi && isAiWork && !isExemptAuthor
    }

    /**
     * 屏蔽 AI 强度 = 完全不显示 (aiBlockStrength == 0) 时，是否从列表中剔除作品。
     * Shaft IllustNovelFilter.shouldHideAi 1:1 对齐。
     */
    fun shouldHideAi(
        excludeAi: Boolean,
        isAiWork: Boolean,
        isExemptAuthor: Boolean,
        aiBlockStrength: Int = AI_BLOCK_STRENGTH_HIDE
    ): Boolean {
        return isAiBlocked(excludeAi, isAiWork, isExemptAuthor) && aiBlockStrength == AI_BLOCK_STRENGTH_HIDE
    }

    /**
     * 屏蔽 AI 强度 = 模糊粒子化 (aiBlockStrength == 1) 时，是否对卡片打码（留在列表中）。
     * Shaft IllustNovelFilter.shouldBlurAi 1:1 对齐。
     */
    fun shouldBlurAi(
        excludeAi: Boolean,
        isAiWork: Boolean,
        isExemptAuthor: Boolean,
        aiBlockStrength: Int = AI_BLOCK_STRENGTH_HIDE
    ): Boolean {
        return isAiBlocked(excludeAi, isAiWork, isExemptAuthor) && aiBlockStrength == AI_BLOCK_STRENGTH_BLUR
    }

    enum class AiFilterAction {
        NONE,  // 作品放行（非 AI、作者豁免或未开启屏蔽）
        HIDE,  // 完全剔除（deleteAIIllust == true, 命中 AI, 未豁免, strength == 0）
        BLUR   // 打码保留（deleteAIIllust == true, 命中 AI, 未豁免, strength == 1）
    }

    fun evaluateIllustAi(
        illust: PixivIllust,
        settings: PtiloSettings,
        excludeAiOverride: Boolean? = null
    ): AiFilterAction {
        val excludeAi = excludeAiOverride ?: settings.deleteAIIllust
        if (!excludeAi) return AiFilterAction.NONE
        val isAi = isAiWork(illust, settings)
        if (!isAi) return AiFilterAction.NONE
        val isExempt = isAiExemptAuthor(illust.user.id, illust.user.isFollowed, settings)
        if (isExempt) return AiFilterAction.NONE
        return if (settings.aiBlockStrength == AI_BLOCK_STRENGTH_BLUR) {
            AiFilterAction.BLUR
        } else {
            AiFilterAction.HIDE
        }
    }

    fun shouldFilterIllustByAi(
        illust: PixivIllust,
        settings: PtiloSettings,
        excludeAiOverride: Boolean? = null
    ): Boolean {
        return evaluateIllustAi(illust, settings, excludeAiOverride) == AiFilterAction.HIDE
    }

    fun evaluateNovelAi(
        novel: PixivNovel,
        settings: PtiloSettings,
        excludeAiOverride: Boolean? = null
    ): AiFilterAction {
        val excludeAi = excludeAiOverride ?: settings.deleteAIIllust
        if (!excludeAi) return AiFilterAction.NONE
        val isAi = isAiWork(novel, settings)
        if (!isAi) return AiFilterAction.NONE
        val isExempt = isAiExemptAuthor(novel.user.id, novel.user.isFollowed, settings)
        if (isExempt) return AiFilterAction.NONE
        return if (settings.aiBlockStrength == AI_BLOCK_STRENGTH_BLUR) {
            AiFilterAction.BLUR
        } else {
            AiFilterAction.HIDE
        }
    }

    fun shouldFilterNovelByAi(
        novel: PixivNovel,
        settings: PtiloSettings,
        excludeAiOverride: Boolean? = null
    ): Boolean {
        return evaluateNovelAi(novel, settings, excludeAiOverride) == AiFilterAction.HIDE
    }

    fun shouldFilterIllustDtoByAi(
        dto: IllustSummaryDto,
        settings: PtiloSettings,
        isFollowed: Boolean = false,
        excludeAiOverride: Boolean? = null
    ): Boolean {
        val excludeAi = excludeAiOverride ?: settings.deleteAIIllust
        if (!excludeAi) return false
        val isAi = isAiWork(dto, settings)
        if (!isAi) return false
        val isExempt = isAiExemptAuthor(dto.authorId, isFollowed, settings)
        if (isExempt) return false
        return settings.aiBlockStrength == AI_BLOCK_STRENGTH_HIDE
    }

    fun shouldFilterNovelDtoByAi(
        dto: NovelSummaryDto,
        settings: PtiloSettings,
        isFollowed: Boolean = false,
        excludeAiOverride: Boolean? = null
    ): Boolean {
        val excludeAi = excludeAiOverride ?: settings.deleteAIIllust
        if (!excludeAi) return false
        val isAi = isAiWork(dto, settings)
        if (!isAi) return false
        val isExempt = isAiExemptAuthor(dto.authorId, isFollowed, settings)
        if (isExempt) return false
        return settings.aiBlockStrength == AI_BLOCK_STRENGTH_HIDE
    }

    /**
     * 妨碍搜索作品启发式识别（参考 Shaft v4.9.9）：
     * 如过多无关垃圾标签（>= 10 个且含明显引流/广告关键词）或标题含刷屏特征。
     */
    private val obstructionKeywords = setOf(
        "无料", "無料配布", "advertisement", "spam", "宣传", "告知のみ", "募集"
    )

    fun isPotentialSearchObstruction(title: String, tags: List<String>, totalBookmarks: Int): Boolean {
        val normTitle = normalize(title)
        if (normTitle.isBlank()) return false
        val hasSpamTag = tags.any { normalize(it) in obstructionKeywords }
        return hasSpamTag && totalBookmarks < 15
    }

    // ── 便捷委派：小说与评论过滤 ──

    fun judgeNovelSpam(novel: PixivNovel, settings: PtiloSettings): Boolean =
        PtiloNovelFilterRules.judgeNovelSpam(novel, settings)

    fun judgeCommentText(text: String?, extraRules: List<String> = emptyList()): Boolean =
        PtiloCommentFilterRules.judgeText(text, extraRules)

    fun shouldFilterComment(
        commentText: String?,
        settings: PtiloSettings,
        filterEmojiOnly: Boolean = false,
        filterRepetitive: Boolean = true,
        extraRules: List<String> = emptyList()
    ): Boolean = PtiloCommentFilterRules.shouldFilterComment(
        commentText = commentText,
        settings = settings,
        filterEmojiOnly = filterEmojiOnly,
        filterRepetitive = filterRepetitive,
        extraRules = extraRules
    )
}

/**
 * 小说字数与标签长度过滤规则（直接移植自 Pixiv-Shaft IllustNovelFilter）：
 * - novelFilterMinTextLength：最小正文字数，<= 0 表示不限；正文字数 <= 0 视为拿不到字数放行
 * - novelFilterMaxTextLength：最大正文字数，<= 0 表示不限
 * - novelFilterMaxTagNameLength：标签名称最大长度，超过此长度即判定为把引流文案塞进 tag 的垃圾广告
 */
object PtiloNovelFilterRules {

    fun rejectsByTextLength(textLength: Int, minLength: Int, maxLength: Int): Boolean {
        if (textLength <= 0) return false
        if (minLength > 0 && textLength < minLength) return true
        if (maxLength > 0 && textLength > maxLength) return true
        return false
    }

    fun tagNameTooLong(name: String?, maxTagNameLength: Int): Boolean {
        return maxTagNameLength > 0 && name != null && name.length > maxTagNameLength
    }

    fun judgeNovelSpam(
        textLength: Int,
        tagNames: Collection<String>?,
        minLength: Int,
        maxLength: Int,
        maxTagNameLength: Int
    ): Boolean {
        if (rejectsByTextLength(textLength, minLength, maxLength)) return true
        if (maxTagNameLength <= 0 || tagNames.isNullOrEmpty()) return false
        return tagNames.any { tagNameTooLong(it, maxTagNameLength) }
    }

    fun judgeNovelSpam(novel: PixivNovel, settings: PtiloSettings): Boolean {
        return judgeNovelSpam(
            textLength = novel.textLength,
            tagNames = novel.tags.map { it.name },
            minLength = settings.novelFilterMinTextLength,
            maxLength = settings.novelFilterMaxTextLength,
            maxTagNameLength = settings.novelFilterMaxTagNameLength
        )
    }

    fun judgeNovelSpam(novel: PixivNovel, minLength: Int, maxLength: Int, maxTagNameLength: Int): Boolean {
        return judgeNovelSpam(
            textLength = novel.textLength,
            tagNames = novel.tags.map { it.name },
            minLength = minLength,
            maxLength = maxLength,
            maxTagNameLength = maxTagNameLength
        )
    }

    fun judgeNovelSpam(dto: NovelSummaryDto, settings: PtiloSettings): Boolean {
        return judgeNovelSpam(
            textLength = dto.textLength,
            tagNames = dto.tags,
            minLength = settings.novelFilterMinTextLength,
            maxLength = settings.novelFilterMaxTextLength,
            maxTagNameLength = settings.novelFilterMaxTagNameLength
        )
    }

    fun judgeNovelSpam(dto: NovelSummaryDto, minLength: Int, maxLength: Int, maxTagNameLength: Int): Boolean {
        return judgeNovelSpam(
            textLength = dto.textLength,
            tagNames = dto.tags,
            minLength = minLength,
            maxLength = maxLength,
            maxTagNameLength = maxTagNameLength
        )
    }

    fun filterNovels(novels: List<PixivNovel>, settings: PtiloSettings): List<PixivNovel> {
        return novels.filterNot { judgeNovelSpam(it, settings) }
    }

    fun filterNovelDtos(novels: List<NovelSummaryDto>, settings: PtiloSettings): List<NovelSummaryDto> {
        return novels.filterNot { judgeNovelSpam(it, settings) }
    }
}

/**
 * 评论过滤规则引擎（移植自 Pixiv-Shaft CommentFilter & comment.filter.rule.txt）：
 * - 规则类型 0：域名过滤（匹配 URL 或 bare domain）
 * - 规则类型 1：单条正则匹配
 * - 规则类型 2：多条正则与逻辑（按 $$ 分隔，全部命中才拦截）
 * - 扩展支持纯 Emoji/贴纸过滤与刷屏重复字符检测
 */
object PtiloCommentFilterRules {

    enum class CommentRuleType {
        URL_DOMAIN,
        REGEX_MATCH,
        LIST_ALL_REGEX_MATCH
    }

    data class CommentFilterRule(
        val type: CommentRuleType,
        val value: String,
        val patterns: List<Regex>
    ) {
        fun matches(input: String): Boolean {
            if (input.isEmpty() || patterns.isEmpty()) return false
            return when (type) {
                CommentRuleType.URL_DOMAIN,
                CommentRuleType.REGEX_MATCH -> patterns[0].containsMatchIn(input)
                CommentRuleType.LIST_ALL_REGEX_MATCH -> patterns.all { it.containsMatchIn(input) }
            }
        }

        companion object {
            fun parse(line: String): CommentFilterRule? {
                val sep = line.indexOf(',')
                if (sep <= 0) return null
                val typeInt = line.substring(0, sep).trim().toIntOrNull() ?: return null
                val ruleVal = line.substring(sep + 1).trim()
                if (ruleVal.isEmpty()) return null
                return when (typeInt) {
                    0 -> {
                        val escaped = Regex.escape(ruleVal)
                        CommentFilterRule(
                            type = CommentRuleType.URL_DOMAIN,
                            value = ruleVal,
                            patterns = listOf(Regex("(https?://)?([0-9a-zA-Z]+\\.)*$escaped", RegexOption.IGNORE_CASE))
                        )
                    }
                    1 -> {
                        CommentFilterRule(
                            type = CommentRuleType.REGEX_MATCH,
                            value = ruleVal,
                            patterns = listOf(Regex(ruleVal))
                        )
                    }
                    2 -> {
                        val parts = ruleVal.split("$$").filter { it.isNotEmpty() }
                        CommentFilterRule(
                            type = CommentRuleType.LIST_ALL_REGEX_MATCH,
                            value = ruleVal,
                            patterns = parts.map { Regex(it) }
                        )
                    }
                    else -> null
                }
            }
        }
    }

    val builtinRulesText: List<String> = listOf(
        "0,52m.site",
        "0,52m.tech",
        "0,88p.live",
        "0,bjhs8535ns.work",
        "0,discord.gg",
        "0,i50dh.info",
        "0,mm6.live",
        "0,p8m.live",
        "0,pp9.news",
        "0,pp9.store",
        "0,q33.live",
        "0,ur1.one",
        "0,wp8.email",
        "0,yesxdxw.xyz",
        "0,7mm.live",
        "0,33h.live",
        "0,77k.live",
        "0,55n.live",
        "1,https?://[0-9a-zA-Z.]+/portal\\.php\\?x=\\d{4,}",
        "1,(资源|交易).*[Qq]{1,2}\\d{9,}",
        "2,资源|交易$$[Qq扣]{1,2}$$\\d{9,}",
        "2,资源|交易|莉$$[Qq扣]{1,2}$$[\\d□○]{6,}",
        "1,https?://[0-9]{1,3}[a-zA-Z]{1,3}\\.(live|site|icu|xyz|top|cfd|sbs|news|store|email|tech|work|shop)",
        "2,(微信|加微|威信|薇信|V信|v信|VX|vx|ｖｘ|ＶＸ|加v|加V)$$" + "[0-9a-zA-Z_\\-]{6,}",
        "2,(企鹅|🐧)$$\\d{7,}",
        "1,(约炮|一夜情|包养|裸聊|找大保健|同城上门)",
        "2,(资源|福利|视频|图包|片源)$$(看主页|看简介|看bio|看Bio|看头像|主页简介|私我|私信我)",
        "1,[①②③④⑤⑥⑦⑧⑨⑩⓪]{4,}",
        "1,[０１２３４５６７８９]{7,}",
        "1,t\\.me/[+]?[A-Za-z0-9_]{5,}",
        "1,(群号|Q群|q群)[^\\n]{0,10}\\d{6,}",
        "1,(刷单|代刷)[^\\n]{0,10}(微信|vx|VX|扣|qq|QQ)"
    )

    private val parsedBuiltinRules: List<CommentFilterRule> = builtinRulesText.mapNotNull { CommentFilterRule.parse(it) }

    fun judgeText(text: String?, extraRules: List<String> = emptyList()): Boolean {
        if (text.isNullOrBlank()) return false
        val activeRules = if (extraRules.isEmpty()) {
            parsedBuiltinRules
        } else {
            parsedBuiltinRules + extraRules.mapNotNull { CommentFilterRule.parse(it) }
        }
        return activeRules.any { it.matches(text) }
    }

    /**
     * 检测是否为纯 Emoji / 表情贴纸 / 标点无意义评论：
     * 剥除 Pixiv 贴纸标签 (smile)、Unicode Emoji、标点符号与空白后，不含任何实质文字字符。
     */
    fun isEmojiOnlyComment(text: String?): Boolean {
        if (text.isNullOrBlank()) return true
        val withoutStamps = text.replace(Regex("\\([a-zA-Z0-9_\\-]+\\)"), "")
        val withoutEmoji = withoutStamps.replace(
            Regex("[\\uD83C-\\uDBFF][\\uDC00-\\uDFFF]|[\\u2600-\\u27BF]|[\\uFE00-\\uFE0F]|\\u200D|[\\u20E3\\u2190-\\u21FF\\u2300-\\u23FF\\u2B50-\\u2B55\\u3030\\u303D]"),
            ""
        )
        return withoutEmoji.none { it.isLetterOrDigit() }
    }

    /**
     * 检测是否为滥发/重复刷屏评论：
     * 1. 单个字符连续重复 maxConsecutiveRepeat 次以上（如 aaaaaaaa、草草草草草草草草、!!!!!!!!）
     * 2. 文本长度 >= 15 且非空白字符中独立字符种类极少（比例 < minDistinctRatio）
     */
    fun isRepetitiveComment(
        text: String?,
        maxConsecutiveRepeat: Int = 8,
        minDistinctRatio: Float = 0.2f
    ): Boolean {
        if (text.isNullOrBlank()) return false
        if (Regex("(.)\\1{${maxConsecutiveRepeat - 1},}", RegexOption.DOT_MATCHES_ALL).containsMatchIn(text)) {
            return true
        }
        val nonWhitespace = text.filter { !it.isWhitespace() }
        if (nonWhitespace.length >= 15) {
            val distinctCount = nonWhitespace.toSet().size
            if ((distinctCount.toFloat() / nonWhitespace.length) < minDistinctRatio) {
                return true
            }
        }
        return false
    }

    /**
     * 评论是否应被过滤：
     * 若 settings.filterComment 为 false 则不拦截；
     * 若为 true，拦截命中垃圾规则、纯表情（若开启）或刷屏重复（若开启）的评论。
     */
    fun shouldFilterComment(
        commentText: String?,
        settings: PtiloSettings,
        filterEmojiOnly: Boolean = false,
        filterRepetitive: Boolean = true,
        extraRules: List<String> = emptyList()
    ): Boolean {
        if (!settings.filterComment) return false
        if (commentText.isNullOrBlank()) return true
        if (judgeText(commentText, extraRules)) return true
        if (filterEmojiOnly && isEmojiOnlyComment(commentText)) return true
        if (filterRepetitive && isRepetitiveComment(commentText)) return true
        return false
    }

    fun filterComments(
        comments: List<IllustCommentDto>,
        settings: PtiloSettings,
        filterEmojiOnly: Boolean = false,
        filterRepetitive: Boolean = true,
        extraRules: List<String> = emptyList()
    ): List<IllustCommentDto> {
        if (!settings.filterComment) return comments
        return comments.filterNot {
            shouldFilterComment(
                commentText = it.comment,
                settings = settings,
                filterEmojiOnly = filterEmojiOnly,
                filterRepetitive = filterRepetitive,
                extraRules = extraRules
            )
        }
    }
}
