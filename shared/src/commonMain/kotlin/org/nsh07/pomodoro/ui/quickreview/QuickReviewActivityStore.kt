package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.core.contracts.IllustSummaryDto

/**
 * 已读活动：作品级读状态、已见页、跳过、撤销令牌，以及云端阅读标记合并。
 *
 * 只依赖 [QuickReviewPersistence] 的账号快照读写，不关心批次栈与视口。
 */
internal class QuickReviewActivityStore(
    private val persistence: QuickReviewPersistence
) {
    private val now get() = persistence.now

    private fun account(accountId: Long?) = persistence.account(accountId)

    private fun updateAccount(
        accountId: Long?,
        trackSync: Boolean = true,
        decision: Pair<QuickReviewMedia, Long>? = null,
        reset: QuickReviewResetScope? = null,
        resetWork: Pair<QuickReviewMedia, Long>? = null,
        transform: (QuickReviewAccountSnapshot) -> QuickReviewAccountSnapshot
    ) = persistence.updateAccount(
        accountId = accountId,
        trackSync = trackSync,
        decision = decision,
        reset = reset,
        resetWork = resetWork,
        transform = transform
    )

    internal fun mergeCloudMarks(
        accountId: Long,
        remote: org.ptilo.infrastructure.sync.ReadingMarks,
        onDelta: ((org.ptilo.infrastructure.sync.MergeDelta) -> Unit)? = null
    ): org.ptilo.infrastructure.sync.ReadingMarks {
        var result = remote
        updateAccount(accountId, trackSync = false) { account ->
            val local = account.cloudMarks()
            result = local.merge(remote)
            onDelta?.invoke(org.ptilo.infrastructure.sync.readingMergeDelta(local, remote))
            account.withCloudMarks(result)
        }
        return result
    }

    internal fun cloudReviewSnapshot(accountId: Long) = account(accountId).cloudReview()

    internal fun mergeCloudReview(
        accountId: Long,
        remote: org.ptilo.infrastructure.sync.ReadingReviewState
    ): org.ptilo.infrastructure.sync.ReadingReviewState {
        var result = remote
        updateAccount(accountId, trackSync = false) { account ->
            result = account.cloudReview().merge(remote)
            account.withCloudReview(accountId, result)
        }
        return result
    }

    /** Reset persisted marks, not Pixiv bookmarks or recommendation history. */
    internal fun resetReadState(accountId: Long?, scope: QuickReviewResetScope) {
        updateAccount(accountId, reset = scope) { account -> account.resetReading(scope, now()) }
        // Recovery must not resurrect marks or batches that the user explicitly reset.
        persistence.writeBackup()
    }

    internal fun marks(accountId: Long?, media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS) =
        account(accountId).marksFor(media).associateBy { it.workId }

    internal fun hasImportedWorkViews(accountId: Long) = account(accountId).importedWorkViews

    internal fun importWorkViews(accountId: Long, ids: Set<Long>) = updateAccount(accountId) { account ->
        if (account.importedWorkViews) return@updateAccount account
        val marks = account.works.associateBy { it.workId }.toMutableMap()
        for (id in ids) {
            val old = marks[id] ?: QuickReviewWorkState(id)
            marks[id] = old.withSeenPage(0)
        }
        account.copy(works = marks.values.toList(), importedWorkViews = true)
    }

    internal fun recordSeenPage(
        accountId: Long?, workId: Long, page: Int, media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
    ): Boolean {
        val old = account(accountId).stateFor(workId, media)
        if (workId <= 0 || page < 0 || page in old.seenPages) return false
        updateAccount(accountId) { putState(it, old.withSeenPage(page).copy(updatedAt = now()), media) }
        return true
    }

    fun state(accountId: Long?, workId: Long): QuickReviewWorkState = account(accountId).stateFor(workId)

    fun states(
        accountId: Long?, workIds: List<Long>, media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
    ): Map<Long, QuickReviewWorkState> =
        marks(accountId, media).let { indexed -> workIds.associateWith { indexed[it] ?: QuickReviewWorkState(it) } }

    private fun putState(
        account: QuickReviewAccountSnapshot,
        next: QuickReviewWorkState,
        media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
    ): QuickReviewAccountSnapshot {
        val marks = account.marksFor(media).filterNot { it.workId == next.workId } + next
        return if (media == QuickReviewMedia.NOVELS) account.copy(novels = marks) else account.copy(works = marks)
    }

    fun markViewed(accountId: Long?, workId: Long, at: Long = now()): QuickReviewWorkState {
        var result = state(accountId, workId)
        updateAccount(accountId) { account ->
            val previous = account.stateFor(workId)
            result = previous.withSeenPage(0).copy(updatedAt = at)
            putState(account, result)
        }
        return result
    }

    fun markRead(
        accountId: Long?, workId: Long, at: Long = now(), media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
    ): QuickReviewUndoToken {
        var token: QuickReviewUndoToken? = null
        updateAccount(accountId, decision = media to workId) { account ->
            val previous = account.stateFor(workId, media)
            val next = previous.copy(
                status = QuickReviewReadState.READ,
                updatedAt = at,
                revision = previous.revision + 1
            )
            token = QuickReviewUndoToken(accountId, workId, previous, next.revision, media)
            putState(account, next, media)
        }
        return requireNotNull(token)
    }

    /** One-shot completion: mark every work in the current batch as read. */
    internal fun markBatchRead(accountId: Long?, at: Long = now()): Int {
        var count = 0
        updateAccount(accountId) { account ->
            val batch = account.currentBatch ?: return@updateAccount account
            val workIds = batch.works.map { it.id }.toSet()
            val novelIds = batch.novels.map { it.id }.toSet()
            count = workIds.size + novelIds.size
            account.copy(
                works = account.works.withReadStatus(workIds, at),
                novels = account.novels.withReadStatus(novelIds, at)
            )
        }
        return count
    }

    private fun List<QuickReviewWorkState>.withReadStatus(ids: Set<Long>, at: Long): List<QuickReviewWorkState> {
        if (ids.isEmpty()) return this
        val updated = map { state ->
            if (state.workId in ids && state.status != QuickReviewReadState.READ) {
                state.copy(status = QuickReviewReadState.READ, updatedAt = at, revision = state.revision + 1)
            } else state
        }.toMutableList()
        val known = updated.mapTo(HashSet()) { it.workId }
        ids.forEach { id ->
            if (id !in known) updated += QuickReviewWorkState(
                workId = id, status = QuickReviewReadState.READ, updatedAt = at, revision = 1
            )
        }
        return updated
    }

    fun markSkipped(
        accountId: Long?, workId: Long, at: Long = now(), media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
    ): QuickReviewWorkState {
        var result = account(accountId).stateFor(workId, media)
        updateAccount(accountId, decision = media to workId) { account ->
            val previous = account.stateFor(workId, media)
            result = previous.copy(
                status = QuickReviewReadState.SKIPPED,
                updatedAt = at,
                revision = previous.revision + 1
            )
            putState(account, result, media)
        }
        return result
    }

    fun markUnread(
        accountId: Long?,
        workId: Long,
        media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS,
        at: Long = now()
    ) {
        updateAccount(accountId, resetWork = media to workId) { account ->
            val old = account.stateFor(workId, media)
            putState(
                account,
                old.copy(
                    status = QuickReviewReadState.UNREAD,
                    lastPage = 0,
                    seenPages = emptySet(),
                    ignoreBookmarkRead = true,
                    decisionVersion = null,
                    updatedAt = at,
                    revision = old.revision + 1
                ),
                media
            )
        }
    }

    fun undo(token: QuickReviewUndoToken): Boolean {
        var restored = false
        updateAccount(token.accountId, decision = token.media to token.workId) { account ->
            val current = account.stateFor(token.workId, token.media)
            if (current.revision != token.expectedRevision) return@updateAccount account
            restored = true
            val previous = token.previous
            val restoredState = previous.copy(
                seenPages = current.seenPages + previous.seenPages,
                status = if (previous.status == QuickReviewReadState.UNREAD && current.seenPages.isNotEmpty())
                    QuickReviewReadState.VIEWED else previous.status,
                revision = current.revision + 1, updatedAt = now()
            )
            putState(account, restoredState, token.media)
        }
        return restored
    }

    fun saveProgress(accountId: Long?, workId: Long, page: Int) {
        val normalizedPage = page.coerceAtLeast(0)
        updateAccount(accountId) { account ->
            val updated = account.currentBatch?.let { current ->
                account.withUpdatedCurrentBatch(current.copy(lastPageByWork = current.lastPageByWork + (workId to normalizedPage)))
            } ?: account
            // Preview navigation belongs to the bubble; recordSeenPage still tracks actual reading.
            if (persistence.workspaceSession?.ownsAccount(accountId) == true) updated
            else putState(updated, account.stateFor(workId).copy(lastPage = normalizedPage))
        }
    }

    /** 批次内预览图回填只改批次快照，不触发同步。 */
    internal fun updatePreview(accountId: Long?, batchId: String, work: IllustSummaryDto) =
        updateAccount(accountId, trackSync = false) { account ->
            val batch = account.currentBatch ?: return@updateAccount account
            if (batch.id != batchId || work.id !in batch.workIds) return@updateAccount account
            val updated = batch.copy(works = batch.works.map { if (it.id == work.id) work else it })
            account.withUpdatedCurrentBatch(updated)
        }
}
