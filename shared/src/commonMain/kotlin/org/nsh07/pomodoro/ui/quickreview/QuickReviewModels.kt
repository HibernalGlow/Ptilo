package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.IllustSummaryDto

/** The shared reading state used by ordinary browsing and Quick Review. */
@Serializable
enum class QuickReviewReadState {
    UNREAD,
    VIEWED,
    READ,
    SKIPPED
}

@Serializable
data class QuickReviewWorkState(
    val workId: Long,
    val status: QuickReviewReadState = QuickReviewReadState.UNREAD,
    val lastPage: Int = 0,
    val updatedAt: Long = 0L,
    val revision: Long = 0L
)

/**
 * A batch is an immutable work list plus mutable resume metadata.
 * [works] is deliberately persisted with the IDs so a later sync cannot reorder the batch.
 */
@Serializable
data class QuickReviewBatchSnapshot(
    val id: String,
    val accountId: Long?,
    val createdAt: Long,
    val workIds: List<Long>,
    val works: List<IllustSummaryDto>,
    val currentIndex: Int = 0,
    val scrollIndex: Int = 0,
    val scrollOffset: Int = 0,
    val lastPageByWork: Map<Long, Int> = emptyMap()
) {
    fun normalized(): QuickReviewBatchSnapshot {
        val uniqueWorks = works.distinctBy { it.id }
        val ids = workIds.filter { id -> uniqueWorks.any { it.id == id } }.distinct()
        val completeIds = ids + uniqueWorks.map { it.id }.filterNot(ids::contains)
        val maxIndex = (completeIds.size - 1).coerceAtLeast(0)
        return copy(
            workIds = completeIds,
            works = completeIds.mapNotNull { id -> uniqueWorks.firstOrNull { it.id == id } },
            currentIndex = currentIndex.coerceIn(0, maxIndex),
            scrollIndex = scrollIndex.coerceAtLeast(0),
            scrollOffset = scrollOffset.coerceAtLeast(0),
            lastPageByWork = lastPageByWork.filterKeys { it in completeIds }.mapValues { (_, page) -> page.coerceAtLeast(0) }
        )
    }
}

@Serializable
data class QuickReviewAccountSnapshot(
    val currentBatch: QuickReviewBatchSnapshot? = null,
    val works: List<QuickReviewWorkState> = emptyList(),
    val preferences: QuickReviewPreferences = QuickReviewPreferences()
) {
    fun stateFor(workId: Long): QuickReviewWorkState =
        works.firstOrNull { it.workId == workId } ?: QuickReviewWorkState(workId)
}

@Serializable
data class QuickReviewFileSnapshot(
    val version: Int = 1,
    val accounts: Map<String, QuickReviewAccountSnapshot> = emptyMap()
)

/** A compare-and-restore token used by the snackbar undo action. */
data class QuickReviewUndoToken(
    val accountId: Long?,
    val workId: Long,
    val previous: QuickReviewWorkState,
    val expectedRevision: Long
)

internal fun quickReviewAccountKey(accountId: Long?): String = accountId?.toString() ?: "guest"
