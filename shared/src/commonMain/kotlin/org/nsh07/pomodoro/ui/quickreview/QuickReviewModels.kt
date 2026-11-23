package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import org.ptilo.infrastructure.sync.ReadingDecisionVersion
import org.ptilo.infrastructure.sync.ReadingStamp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.recall.RecallBatch
import org.ptilo.core.domain.recall.RecallEvent
import org.ptilo.core.domain.recall.RecallItemState
import org.ptilo.core.domain.recall.RecallSession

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
    val revision: Long = 0L,
    val seenPages: Set<Int> = emptySet(),
    // Explicit reset overrides the read status inferred from an existing remote bookmark.
    val ignoreBookmarkRead: Boolean = false,
    val decisionVersion: ReadingDecisionVersion? = null,
    /** Logical generation of the last change to this row; zero = legacy/undated. */
    val version: ReadingStamp = ReadingStamp(),
    /** Non-null after an explicit reset; zero is the sentinel replaced by a real generation on sync. */
    val clearedStamp: ReadingStamp? = null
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
    val lastPageByWork: Map<Long, Int> = emptyMap(),
    val source: QuickReviewSource? = null,
    val novels: List<NovelSummaryDto> = emptyList(),
    val batchMedia: QuickReviewMedia? = null
) {
    val media: QuickReviewMedia
        get() = batchMedia ?: when {
            works.isNotEmpty() && novels.isNotEmpty() -> QuickReviewMedia.BOTH
            novels.isNotEmpty() -> QuickReviewMedia.NOVELS
            else -> QuickReviewMedia.ILLUSTRATIONS
        }

    @Transient
    val displayWorks: List<IllustSummaryDto> = when {
        novels.isEmpty() -> works
        works.isEmpty() -> novels.map { it.reviewCover() }
        else -> works + novels.map { it.reviewCover() }
    }

    val totalItemCount: Int get() = works.size + novels.size

    fun normalized(): QuickReviewBatchSnapshot {
        val distinctWorks = works.distinctBy { it.id }
        val distinctNovels = novels.distinctBy { it.id }
        val validIds = (distinctWorks.map { it.id } + distinctNovels.map { it.id }).toSet()
        val orderedIds = workIds.filterTo(linkedSetOf()) { it in validIds }
        distinctWorks.forEach { orderedIds.add(it.id) }
        distinctNovels.forEach { orderedIds.add(it.id) }
        val completeIds = orderedIds.toList()
        val workById = distinctWorks.associateBy { it.id }
        val novelById = distinctNovels.associateBy { it.id }
        val orderedWorks = completeIds.mapNotNull(workById::get)
        val orderedNovels = completeIds.mapNotNull(novelById::get)
        val maxIndex = (completeIds.size - 1).coerceAtLeast(0)
        return copy(
            workIds = completeIds,
            works = orderedWorks,
            novels = orderedNovels,
            currentIndex = currentIndex.coerceIn(0, maxIndex),
            scrollIndex = scrollIndex.coerceAtLeast(0),
            scrollOffset = scrollOffset.coerceAtLeast(0),
            lastPageByWork = lastPageByWork.filterKeys { it in validIds }.mapValues { (_, page) -> page.coerceAtLeast(0) }
        )
    }
}

@Serializable
data class QuickReviewAccountSnapshot(
    val currentBatch: QuickReviewBatchSnapshot? = null,
    val works: List<QuickReviewWorkState> = emptyList(),
    val preferences: QuickReviewPreferences = QuickReviewPreferences(),
    val importedWorkViews: Boolean = false,
    val batchGeneration: Long = 0,
    val novels: List<QuickReviewWorkState> = emptyList(),
    val batchHistory: List<QuickReviewBatchSnapshot> = emptyList(),
    val batchHistoryIndex: Int = -1,
    val sync: QuickReviewSyncMetadata = QuickReviewSyncMetadata(),
    val recallActivities: Map<String, RecallItemState> = emptyMap(),
    val recallEvents: List<RecallEvent> = emptyList(),
    val recallSessions: List<RecallSession> = emptyList(),
    val recallBatches: List<RecallBatch> = emptyList(),
    val recallBatchIndex: Int = -1,
    val recallWorkspaces: List<QuickReviewWorkspaceCheckpoint> = emptyList()
) {
    fun marksFor(media: QuickReviewMedia) = if (media == QuickReviewMedia.NOVELS) novels else works

    fun stateFor(workId: Long, media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS): QuickReviewWorkState =
        marksFor(media).firstOrNull { it.workId == workId } ?: QuickReviewWorkState(workId)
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
    val expectedRevision: Long,
    val media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
)

internal fun quickReviewAccountKey(accountId: Long?): String = accountId?.toString() ?: "guest"

/** 用新的批次快照替换当前批次，并同步历史栈中同 ID 的条目。 */
internal fun QuickReviewAccountSnapshot.withUpdatedCurrentBatch(
    batch: QuickReviewBatchSnapshot
): QuickReviewAccountSnapshot {
    val updatedHistory =
        if (batchHistoryIndex in batchHistory.indices && batchHistory[batchHistoryIndex].id == batch.id) {
            batchHistory.toMutableList().apply { set(batchHistoryIndex, batch) }
        } else {
            batchHistory
        }
    return copy(currentBatch = batch, batchHistory = updatedHistory)
}
