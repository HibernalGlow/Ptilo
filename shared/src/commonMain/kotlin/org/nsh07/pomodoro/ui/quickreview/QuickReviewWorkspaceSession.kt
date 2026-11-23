package org.nsh07.pomodoro.ui.quickreview

import kotlinx.coroutines.withContext
import org.ptilo.core.application.recall.RecallSessionPager
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.recall.RecallItem
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** A bubble borrows the account's starting defaults, then owns its batch, history and viewport. */
internal class QuickReviewWorkspaceSession(
    private val accountId: Long?,
    val request: RecallSessionRequest? = null
) : AbstractCoroutineContextElement(Key) {
    val pager = request?.let(::RecallSessionPager)
    var legacyUndoToken: QuickReviewUndoToken? = null
    val artistBatches = mutableListOf<List<RecallItem>>()
    var artistBatchIndex = -1
    val artistViewports = mutableMapOf<String, Pair<Int, Int>>()

    companion object Key : CoroutineContext.Key<QuickReviewWorkspaceSession>

    // Accessed only under the same transaction lock as the account store.
    private var state: BatchState? = null

    fun belongsTo(id: Long?, source: RecallSessionRequest?): Boolean = id == accountId && request == source

    fun ownsAccount(id: Long?): Boolean = id == accountId

    fun overlay(id: Long?, account: QuickReviewAccountSnapshot): QuickReviewAccountSnapshot {
        if (id != accountId) return account
        val local = state ?: BatchState.from(account).let { defaults ->
            if (request == null) defaults else defaults.copy(batch = null, history = emptyList(), index = -1)
        }.also { state = it }
        return local.applyTo(account)
    }

    /** Keep account-wide marks and sync metadata, while stripping bubble-only changes before persisting. */
    fun accountChanges(
        id: Long?,
        account: QuickReviewAccountSnapshot,
        edited: QuickReviewAccountSnapshot
    ): QuickReviewAccountSnapshot = if (id == accountId) BatchState.from(account).applyTo(edited) else edited

    fun commit(id: Long?, edited: QuickReviewAccountSnapshot) {
        if (id == accountId) state = BatchState.from(edited)
    }

    private data class BatchState(
        val preferences: QuickReviewPreferences,
        val generation: Long,
        val batch: QuickReviewBatchSnapshot?,
        val history: List<QuickReviewBatchSnapshot>,
        val index: Int
    ) {
        fun applyTo(account: QuickReviewAccountSnapshot) = account.copy(
            preferences = preferences,
            batchGeneration = generation,
            currentBatch = batch,
            batchHistory = history,
            batchHistoryIndex = index
        )

        companion object {
            fun from(account: QuickReviewAccountSnapshot) = BatchState(
                account.preferences, account.batchGeneration, account.currentBatch, account.batchHistory, account.batchHistoryIndex
            )
        }
    }
}

internal suspend fun <T> withQuickReviewWorkspace(session: QuickReviewWorkspaceSession?, block: suspend () -> T): T =
    if (session == null) block() else withContext(session) { block() }
