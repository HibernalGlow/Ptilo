package org.ptilo.core.domain.recall

import kotlinx.serialization.Serializable

object RecallContentTypes {
    const val ARTWORK = "artwork"
    const val NOVEL = "novel"
    const val ARTIST = "artist"
    const val SEARCH_QUERY = "search_query"
}

@Serializable
enum class RecallCapability {
    PAGINATION,
    REFRESH,
    RESTORE_CONTEXT,
    READ_TRACKING,
    FILTER_READ,
    STATISTICS,
    LIVE_UPDATE
}

@Serializable
data class RecallSourceDescriptor(
    val id: String,
    val name: String,
    val description: String = "",
    val supportedContentTypes: Set<String>,
    val capabilities: Set<RecallCapability>
)
