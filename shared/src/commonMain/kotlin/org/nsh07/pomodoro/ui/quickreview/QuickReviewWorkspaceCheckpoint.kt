package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.Serializable
import org.ptilo.core.application.recall.RecallPagerCheckpoint
import org.ptilo.core.domain.recall.RecallItem
import org.ptilo.core.domain.recall.RecallSessionRequest

/** Local-only resume data; it does not participate in ReadingReviewState sync. */
@Serializable
data class QuickReviewWorkspaceCheckpoint(
    val request: RecallSessionRequest,
    val batchState: QuickReviewWorkspaceBatchState,
    val pager: RecallPagerCheckpoint,
    val artistBatches: List<List<RecallItem>> = emptyList(),
    val artistBatchIndex: Int = -1,
    val artistViewports: Map<String, Pair<Int, Int>> = emptyMap()
)

@Serializable
data class QuickReviewWorkspaceBatchState(
    val preferences: QuickReviewPreferences,
    val generation: Long,
    val batch: QuickReviewBatchSnapshot?,
    val history: List<QuickReviewBatchSnapshot>,
    val index: Int
) {
    internal fun applyTo(account: QuickReviewAccountSnapshot) = account.copy(
        preferences = preferences,
        batchGeneration = generation,
        currentBatch = batch,
        batchHistory = history,
        batchHistoryIndex = index
    )

    internal fun normalized(accountId: Long?): QuickReviewWorkspaceBatchState {
        val normalizedPreferences = preferences.normalized()
        fun normalize(value: QuickReviewBatchSnapshot?) = value?.normalized()?.takeIf {
            it.accountId == accountId && it.totalItemCount in 1..normalizedPreferences.limit
        }
        val normalizedBatch = normalize(batch)
        val normalizedHistory = history.mapNotNull(::normalize).takeLast(MAX_BATCH_HISTORY)
        return copy(
            preferences = normalizedPreferences,
            batch = normalizedBatch,
            history = normalizedHistory,
            index = normalizedHistory.indexOfLast { it.id == normalizedBatch?.id }
        )
    }

    companion object {
        internal fun from(account: QuickReviewAccountSnapshot) = QuickReviewWorkspaceBatchState(
            account.preferences, account.batchGeneration, account.currentBatch, account.batchHistory, account.batchHistoryIndex
        )
    }
}

internal const val MAX_CONTEXTUAL_WORKSPACES = 8

internal fun QuickReviewAccountSnapshot.withWorkspaceCheckpoint(checkpoint: QuickReviewWorkspaceCheckpoint) = copy(
    recallWorkspaces = (recallWorkspaces.filterNot { it.request == checkpoint.request } + checkpoint)
        .takeLast(MAX_CONTEXTUAL_WORKSPACES)
)
