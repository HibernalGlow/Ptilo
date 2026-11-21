package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import org.ptilo.infrastructure.sync.ReadingDecisionVersion
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto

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
    val decisionVersion: ReadingDecisionVersion? = null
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
    val novels: List<NovelSummaryDto> = emptyList()
) {
    val media: QuickReviewMedia get() = if (novels.isEmpty()) QuickReviewMedia.ILLUSTRATIONS else QuickReviewMedia.NOVELS

    @Transient
    val displayWorks = if (novels.isEmpty()) works else novels.map { it.reviewCover() }

    fun normalized(): QuickReviewBatchSnapshot {
        val byId = displayWorks.distinctBy { it.id }.associateBy { it.id }
        val ids = workIds.filterTo(linkedSetOf()) { it in byId }
        ids.addAll(byId.keys)
        val completeIds = ids.toList()
        val maxIndex = (completeIds.size - 1).coerceAtLeast(0)
        return copy(
            workIds = completeIds,
            works = if (novels.isEmpty()) completeIds.map(byId::getValue) else emptyList(),
            novels = novels.associateBy { it.id }.let { byNovelId -> completeIds.mapNotNull(byNovelId::get) },
            currentIndex = currentIndex.coerceIn(0, maxIndex),
            scrollIndex = scrollIndex.coerceAtLeast(0),
            scrollOffset = scrollOffset.coerceAtLeast(0),
            lastPageByWork = lastPageByWork.filterKeys { it in ids }.mapValues { (_, page) -> page.coerceAtLeast(0) }
        )
    }
}

@Serializable
data class QuickReviewAccountSnapshot(
    val currentBatch: QuickReviewBatchSnapshot? = null,
    val works: List<QuickReviewWorkState> = emptyList(),
    val preferences: QuickReviewPreferences = QuickReviewPreferences(),
    val importedWorkViews: Boolean = false,
    val novels: List<QuickReviewWorkState> = emptyList(),
    val sync: QuickReviewSyncMetadata = QuickReviewSyncMetadata()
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
