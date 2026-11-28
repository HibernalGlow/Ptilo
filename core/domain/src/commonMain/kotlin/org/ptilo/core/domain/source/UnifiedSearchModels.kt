package org.ptilo.core.domain.source

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.UnifiedArtwork

@Serializable
enum class TagMappingStatus(val displayName: String) {
    EXACT_MATCH("精确匹配"),
    TRANSLATED_MAPPING("翻译映射"),
    PARTIAL_DEGRADED("部分降级"),
    UNSUPPORTED("不支持")
}

@Serializable
data class TagMappingEntry(
    val originalTag: String,
    val mappedTag: String,
    val status: TagMappingStatus,
    val note: String = ""
)

@Serializable
data class MappedSourceQuery(
    val sourceId: String,
    val sourceDisplayName: String,
    val effectiveQuery: String,
    val mappings: List<TagMappingEntry> = emptyList(),
    val status: TagMappingStatus = TagMappingStatus.EXACT_MATCH,
    val degradedConditions: List<String> = emptyList()
)

@Serializable
enum class UnifiedSearchSort(val displayName: String) {
    INTERLEAVED("综合交错"),
    SCORE_DESC("高分优先"),
    NEWEST("最新发布"),
    SOURCE_GROUPED("按图源分组")
}

@Serializable
data class UnifiedSearchFilter(
    val sourceIds: Set<String> = emptySet(),
    val authorQuery: String = "",
    val requiredTags: Set<String> = emptySet(),
    val maxRating: ContentRating? = null,
    val sort: UnifiedSearchSort = UnifiedSearchSort.INTERLEAVED
) {
    val isActive: Boolean
        get() = sourceIds.isNotEmpty() ||
            authorQuery.isNotBlank() ||
            requiredTags.isNotEmpty() ||
            maxRating != null ||
            sort != UnifiedSearchSort.INTERLEAVED
}

@Serializable
data class SourceSearchReport(
    val sourceId: String,
    val displayName: String,
    val mappedQuery: String,
    val mappingStatus: TagMappingStatus = TagMappingStatus.EXACT_MATCH,
    val mappingEntries: List<TagMappingEntry> = emptyList(),
    val degradedNotes: List<String> = emptyList(),
    val fetchedCount: Int = 0,
    val hasMore: Boolean = false,
    val errorMessage: String? = null
)

@Serializable
data class UnifiedSearchSnapshot(
    val rawQuery: String,
    val activeSourceIds: List<String>,
    val items: List<UnifiedArtwork> = emptyList(),
    val sourceReports: List<SourceSearchReport> = emptyList(),
    val nextCursorsBySource: Map<String, String?> = emptyMap(),
    val warningsBySource: Map<String, String> = emptyMap()
) {
    val hasMore: Boolean get() = nextCursorsBySource.values.any { !it.isNullOrBlank() }
    val succeededCount: Int get() = sourceReports.count { it.errorMessage == null }
}

/**
 * 跨图源混合结果本地二次筛选与排序器（零网络开销、不破坏原始分页结果）。
 */
object UnifiedSearchFilterEvaluator {
    fun apply(items: List<UnifiedArtwork>, filter: UnifiedSearchFilter): List<UnifiedArtwork> {
        val authorNeedle = filter.authorQuery.trim().lowercase()
        val tagNeedles = filter.requiredTags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }

        val filtered = items.filter { work ->
            if (filter.sourceIds.isNotEmpty() && work.key.sourceId !in filter.sourceIds) {
                return@filter false
            }
            if (filter.maxRating != null && !work.rating.isAllowedUnder(filter.maxRating)) {
                return@filter false
            }
            if (authorNeedle.isNotEmpty()) {
                val authorMatch = work.authors.any { it.name.lowercase().contains(authorNeedle) } ||
                    work.tags.any { it.name.lowercase().contains(authorNeedle) }
                if (!authorMatch) return@filter false
            }
            if (tagNeedles.isNotEmpty()) {
                val workTags = work.tags.flatMap { t ->
                    listOfNotNull(t.name.lowercase(), t.translatedName?.lowercase())
                }.toSet()
                val titleLower = work.title?.lowercase().orEmpty()
                val allMatch = tagNeedles.all { needle ->
                    workTags.any { it.contains(needle) } || titleLower.contains(needle)
                }
                if (!allMatch) return@filter false
            }
            true
        }

        return when (filter.sort) {
            UnifiedSearchSort.INTERLEAVED -> filtered
            UnifiedSearchSort.SCORE_DESC -> filtered.sortedByDescending { it.score }
            UnifiedSearchSort.NEWEST -> filtered.sortedByDescending { it.createdAt }
            UnifiedSearchSort.SOURCE_GROUPED -> filtered.sortedWith(
                compareBy<UnifiedArtwork> { it.key.sourceId }.thenByDescending { it.score }
            )
        }
    }
}
