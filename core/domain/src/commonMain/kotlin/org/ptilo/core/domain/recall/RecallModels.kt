package org.ptilo.core.domain.recall

import kotlinx.serialization.Serializable
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.statistics.DiscoverySource

@Serializable
data class RecallItemKey(
    val contentType: String,
    val contentId: String
) {
    val compositeId: String get() = "$contentType:$contentId"

    companion object {
        fun artwork(id: Long): RecallItemKey = RecallItemKey(RecallContentTypes.ARTWORK, id.toString())
        fun novel(id: Long): RecallItemKey = RecallItemKey(RecallContentTypes.NOVEL, id.toString())
        fun artist(id: Long): RecallItemKey = RecallItemKey(RecallContentTypes.ARTIST, id.toString())
        fun searchQuery(query: String): RecallItemKey = RecallItemKey(RecallContentTypes.SEARCH_QUERY, query.trim())
    }
}

@Serializable
enum class RecallReadScope {
    GLOBAL,
    SOURCE,
    SESSION
}

@Serializable
enum class RecallReadState {
    UNREAD,
    VIEWED,
    READ,
    SKIPPED
}

@Serializable
data class RecallItemSnapshot(
    val title: String,
    val subtitle: String = "",
    val coverUrl: String = "",
    val authorName: String = "",
    val metadata: Map<String, String> = emptyMap()
)

@Serializable
data class RecallItem(
    val entryId: String,
    val key: RecallItemKey,
    val snapshot: RecallItemSnapshot
)

@Serializable
data class RecallCursor(
    val value: String
)

@Serializable
data class RecallPage(
    val items: List<RecallItem>,
    val nextCursor: RecallCursor? = null,
    val hasMore: Boolean = false,
    val totalCount: Int? = null
)

@Serializable
enum class RecallEventType {
    IMPRESSION,
    VIEW,
    READ,
    SKIP,
    UNDO,
    SEARCH,
    BOOKMARK,
    DOWNLOAD,
    ARTIST_VISIT
}

@Serializable
data class RecallEvent(
    val accountId: Long?,
    val sourceId: String,
    val sessionId: String,
    val itemKey: RecallItemKey,
    val eventType: RecallEventType,
    val page: Int = 0,
    val scope: RecallReadScope = RecallReadScope.GLOBAL,
    val occurredAt: Long = currentTimeMillis(),
    val metadata: Map<String, String> = emptyMap()
)

@Serializable
data class RecallItemState(
    val key: RecallItemKey,
    val status: RecallReadState = RecallReadState.UNREAD,
    val lastPage: Int = 0,
    val updatedAt: Long = 0L,
    val revision: Long = 0L,
    val seenPages: Set<Int> = emptySet(),
    val ignoreBookmarkRead: Boolean = false
) {
    val hasSeenCover: Boolean
        get() = status == RecallReadState.READ || 0 in seenPages ||
            (status == RecallReadState.VIEWED && seenPages.isEmpty())
}

data class RecallUndoToken(
    val accountId: Long?,
    val key: RecallItemKey,
    val scope: RecallReadScope,
    val sourceId: String?,
    val sessionId: String?,
    val previous: RecallItemState,
    val expectedRevision: Long
)

data class RecallTrackingContext(
    val discoverySource: DiscoverySource = DiscoverySource.QUICK_REVIEW,
    val sourceId: String = "",
    val recallSessionId: String = "",
    val queryText: String = ""
)
