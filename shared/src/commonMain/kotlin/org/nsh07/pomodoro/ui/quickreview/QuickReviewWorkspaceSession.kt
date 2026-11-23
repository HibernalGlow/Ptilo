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
    val request: RecallSessionRequest? = null,
    private val persistContext: Boolean = false
) : AbstractCoroutineContextElement(Key) {
    val pager = request?.let(::RecallSessionPager)
    var legacyUndoToken: QuickReviewUndoToken? = null
    val artistBatches = mutableListOf<List<RecallItem>>()
    var artistBatchIndex = -1
    val artistViewports = mutableMapOf<String, Pair<Int, Int>>()

    companion object Key : CoroutineContext.Key<QuickReviewWorkspaceSession>

    // Accessed only under the same transaction lock as the account store.
    private var state: QuickReviewWorkspaceBatchState? = null
    private val checkpointRequest = request?.takeIf { persistContext }?.copy(existingSessionId = null)

    fun belongsTo(id: Long?, source: RecallSessionRequest?): Boolean = id == accountId && request == source

    fun ownsAccount(id: Long?): Boolean = id == accountId

    fun overlay(id: Long?, account: QuickReviewAccountSnapshot): QuickReviewAccountSnapshot {
        if (id != accountId) return account
        val local = state ?: restore(account).also { state = it }
        return local.applyTo(account)
    }

    private fun restore(account: QuickReviewAccountSnapshot): QuickReviewWorkspaceBatchState {
        val saved = checkpointRequest?.let { request -> account.recallWorkspaces.lastOrNull { it.request == request } }
        if (saved != null && pager?.restore(saved.pager) == true) {
            artistBatches.addAll(saved.artistBatches.takeLast(MAX_BATCH_HISTORY).filter { it.isNotEmpty() })
            val chosenId = saved.artistBatches.getOrNull(saved.artistBatchIndex)?.firstOrNull()?.entryId
            artistBatchIndex = artistBatches.indexOfLast { it.first().entryId == chosenId }
            artistBatches.forEach { batch ->
                val id = batch.first().entryId
                saved.artistViewports[id]?.let { artistViewports[id] = it }
            }
            return saved.batchState.normalized(accountId)
        }
        val defaults = QuickReviewWorkspaceBatchState.from(account)
        return if (request == null) defaults else defaults.copy(batch = null, history = emptyList(), index = -1)
    }

    /** Keep the main batch and its sync metadata independent from every contextual workspace. */
    fun accountChanges(
        id: Long?,
        account: QuickReviewAccountSnapshot,
        edited: QuickReviewAccountSnapshot
    ): QuickReviewAccountSnapshot {
        if (id != accountId) return edited
        val batchState = QuickReviewWorkspaceBatchState.from(edited)
        val base = QuickReviewWorkspaceBatchState.from(account).applyTo(edited)
        return if (batchState != state) checkpoint(batchState)?.let(base::withWorkspaceCheckpoint) ?: base else base
    }

    fun checkpoint(): QuickReviewWorkspaceCheckpoint? = state?.let(::checkpoint)

    private fun checkpoint(batchState: QuickReviewWorkspaceBatchState): QuickReviewWorkspaceCheckpoint? {
        val context = checkpointRequest ?: return null
        val paging = pager?.checkpoint() ?: return null
        return QuickReviewWorkspaceCheckpoint(context, batchState, paging, artistBatches.toList(), artistBatchIndex, artistViewports.toMap())
    }

    fun commit(id: Long?, edited: QuickReviewAccountSnapshot) {
        if (id == accountId) state = QuickReviewWorkspaceBatchState.from(edited)
    }
}

internal suspend fun <T> withQuickReviewWorkspace(session: QuickReviewWorkspaceSession?, block: suspend () -> T): T =
    if (session == null) block() else withContext(session) { block() }
