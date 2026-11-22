package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.infrastructure.sync.ReadingStamp

internal enum class QuickReviewResetScope { CURRENT_BATCH, ACCOUNT }

/** Selection-affecting changes must not resume an immutable batch made with old preferences. */
internal fun QuickReviewAccountSnapshot.withoutReviewBatches() = copy(
    currentBatch = null, batchHistory = emptyList(), batchHistoryIndex = -1
)

internal fun QuickReviewAccountSnapshot.resetReading(scope: QuickReviewResetScope, at: Long): QuickReviewAccountSnapshot {
    if (scope == QuickReviewResetScope.CURRENT_BATCH && currentBatch == null) return this
    val batches = if (scope == QuickReviewResetScope.CURRENT_BATCH) listOfNotNull(currentBatch)
        else batchHistory + listOfNotNull(currentBatch)
    val imageIds = batches.flatMap { it.works }.map { it.id }.toSet()
    val novelIds = batches.flatMap { it.novels }.map { it.id }.toSet()
    fun reset(marks: List<QuickReviewWorkState>, ids: Set<Long>): List<QuickReviewWorkState> {
        val all = marks.associateBy { it.workId }.toMutableMap()
        val targets = if (scope == QuickReviewResetScope.ACCOUNT) all.keys.toSet() + ids else ids
        for (id in targets) {
            val old = all[id] ?: QuickReviewWorkState(id)
            all[id] = old.copy(
                status = if (old.status == QuickReviewReadState.SKIPPED) old.status else QuickReviewReadState.UNREAD,
                seenPages = emptySet(), lastPage = 0, updatedAt = at,
                revision = old.revision + 1, ignoreBookmarkRead = true,
                // Clear stale decisions so they cannot be re-uploaded. SKIPPED is re-stamped by
                // trackLocalReadingChange so it outlives the tombstone.
                decisionVersion = old.decisionVersion?.takeIf { old.status == QuickReviewReadState.SKIPPED },
                version = ReadingStamp(), clearedStamp = ReadingStamp()
            )
        }
        return all.values.toList()
    }
    return withoutReviewBatches().copy(
        works = reset(works, imageIds), novels = reset(novels, novelIds),
        // Do not let the legacy statistics migration immediately reapply the cleared marks.
        importedWorkViews = true, batchGeneration = batchGeneration + 1
    )
}

/** A single total budget, including mixed media, with unused capacity shared by either type. */
internal fun <A, B> selectReviewBatchItems(first: List<A>, second: List<B>, limit: Int): Pair<List<A>, List<B>> {
    val a = mutableListOf<A>()
    val b = mutableListOf<B>()
    var index = 0
    while (a.size + b.size < limit && (index < first.size || index < second.size)) {
        first.getOrNull(index)?.let { a.add(it) }
        if (a.size + b.size < limit) second.getOrNull(index)?.let { b.add(it) }
        index++
    }
    return a to b
}
