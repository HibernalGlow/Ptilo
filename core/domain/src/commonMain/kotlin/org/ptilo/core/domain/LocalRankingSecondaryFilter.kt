package org.ptilo.core.domain

import kotlinx.serialization.Serializable

/**
 * 本地热度榜「二次筛选」瞬时状态：仅作用于已采集的排行榜结果，绝不修改搜索预设或触发新采集版本。
 */
@Serializable
data class LocalRankingSecondaryFilter(
    val keyword: String = "",
    val contentType: IllustContentType = IllustContentType.IllustAndMangaAndUgoira,
    val aiMode: ShaftAiMode = ShaftAiMode.All,
    val r18Mode: ShaftR18Mode = ShaftR18Mode.All,
    val ratioPattern: RatioPattern? = null,
    val resolutionBucket: ResolutionBucket? = null,
    val minBookmarks: Int? = null,
    val maxBookmarks: Int? = null,
    val hideBookmarked: Boolean = false
) {
    val activeCount: Int
        get() {
            var count = 0
            if (keyword.isNotBlank()) count++
            if (contentType != IllustContentType.IllustAndMangaAndUgoira) count++
            if (aiMode != ShaftAiMode.All) count++
            if (r18Mode != ShaftR18Mode.All) count++
            if (ratioPattern != null) count++
            if (resolutionBucket != null) count++
            if (minBookmarks != null || maxBookmarks != null) count++
            if (hideBookmarked) count++
            return count
        }

    val isActive: Boolean get() = activeCount > 0

    fun matches(work: CollectedPresetWork, settings: PtiloSettings = PtiloSettings()): Boolean {
        if (hideBookmarked && work.isBookmarked) return false
        if (!contentType.accepts(work.type)) return false
        if (ratioPattern != null && !ratioPattern.accepts(work.width, work.height)) return false
        if (resolutionBucket != null && !resolutionBucket.accepts(work.width, work.height)) return false
        if (!r18Mode.accepts(work.restriction)) return false

        val min = minBookmarks
        val max = maxBookmarks
        if (min != null || max != null) {
            val bm = work.bookmarks ?: return false
            if (min != null && bm < min) return false
            if (max != null && bm > max) return false
        }

        if (aiMode != ShaftAiMode.All) {
            val aiTagged = settings.aiTagAssistEnabled && PtiloAiTagRules.hasAiTag(
                tagNames = work.tags,
                disabledTags = settings.aiTagDisabledTags,
                customTags = settings.aiTagCustomTags
            )
            val effectiveAiType = if (work.aiType == 2 || aiTagged) 2 else work.aiType
            if (!aiMode.accepts(effectiveAiType)) return false
        }

        val needle = keyword.trim()
        if (needle.isNotEmpty()) {
            val tokens = needle.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val matchedAll = tokens.all { token ->
                work.title.contains(token, ignoreCase = true) ||
                    work.author.contains(token, ignoreCase = true) ||
                    work.tags.any { it.contains(token, ignoreCase = true) }
            }
            if (!matchedAll) return false
        }
        return true
    }
}
