package org.ptilo.core.domain.source

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.domain.currentTimeMillis

@Serializable
enum class TagGroupCategory(val displayName: String) {
    CHARACTER("角色"),
    STYLE("画风"),
    OUTFIT("服装"),
    COMPOSITION("构图"),
    THEME("主题"),
    CUSTOM("自定义")
}

@Serializable
data class TagGroup(
    val id: String,
    val name: String,
    val category: TagGroupCategory = TagGroupCategory.CUSTOM,
    val includeTags: List<String> = emptyList(),
    val excludeTags: List<String> = emptyList(),
    val preferredSourceIds: List<String> = emptyList(),
    val createdAt: Long = currentTimeMillis(),
    val updatedAt: Long = currentTimeMillis()
) {
    fun toQueryTokens(): List<String> = buildList {
        includeTags.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it) }
        excludeTags.map { it.trim().removePrefix("-") }.filter { it.isNotEmpty() }.forEach { add("-$it") }
    }

    fun toQueryString(): String = toQueryTokens().joinToString(" ")
}

@Serializable
enum class TagRelationKind(val displayName: String) {
    ALIAS("同义标签"),
    PARENT("父级标签"),
    SIBLING("关联标签"),
    DEPRECATED_TO("已废弃")
}

@Serializable
data class TagRelation(
    val sourceTag: String,
    val targetTag: String,
    val kind: TagRelationKind,
    val note: String = ""
)

@Serializable
data class TagUsageEntry(
    val tag: String,
    val count: Int = 1,
    val lastUsedAt: Long = currentTimeMillis(),
    val sourceIds: List<String> = emptyList()
)

@Serializable
data class TagCooccurrenceItem(
    val tag: String,
    val translatedName: String? = null,
    val category: TagCategory = TagCategory.GENERAL,
    val cooccurrenceCount: Int,
    val totalAnchorWorks: Int
) {
    val ratio: Float
        get() = if (totalAnchorWorks <= 0) 0f else (cooccurrenceCount.toFloat() / totalAnchorWorks.toFloat()).coerceIn(0f, 1f)

    val percentage: Int
        get() = (ratio * 100f).toInt().coerceIn(0, 100)
}

@Serializable
enum class TagCorrectionKind(val displayName: String) {
    ALIAS("同义替换"),
    DEPRECATED("已废弃标签"),
    SPELLING("拼写建议"),
    CROSS_SOURCE_SEMANTIC("跨站语义提示")
}

@Serializable
data class TagCorrectionHint(
    val originalTag: String,
    val kind: TagCorrectionKind,
    val suggestedTag: String? = null,
    val reason: String
)

@Serializable
data class TagWorkspaceSettings(
    val favoriteTags: List<String> = emptyList(),
    val tagGroups: List<TagGroup> = emptyList(),
    val tagRelations: List<TagRelation> = emptyList(),
    val recentTagHistory: List<TagUsageEntry> = emptyList(),
    val customTagMappings: Map<String, Map<String, String>> = emptyMap()
)

@Serializable
data class UnifiedSearchSettings(
    val enabledSourceIds: List<String> = emptyList(),
    val recentQueries: List<String> = emptyList(),
    val lastMaxRating: ContentRating? = null
)
