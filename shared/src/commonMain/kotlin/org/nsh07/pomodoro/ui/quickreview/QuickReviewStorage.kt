package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem

/**
 * Quick Review 的对外门面。
 *
 * 实现已按职责拆到三处：
 * - [QuickReviewPersistence]：账号隔离快照、`state.json` + `.bak` 双写、归一化与损坏回退；
 * - [QuickReviewActivityStore]：已读/已见页/跳过/撤销与云端阅读标记合并；
 * - [QuickReviewBatchStore]：批次历史栈、视口与偏好。
 *
 * 门面保留原有公开签名，调用点与测试无需改动；新代码应直接依赖拆分后的两个 Store。
 */
class QuickReviewStore(
    fs: PlatformFileSystem = defaultPlatformFileSystem(),
    now: () -> Long = { org.ptilo.core.domain.currentTimeMillis() },
    newId: () -> String = { org.ptilo.core.domain.randomUuidString() }
) {
    private val persistence = QuickReviewPersistence(fs, now, newId)
    private val activity = QuickReviewActivityStore(persistence)
    private val batches = QuickReviewBatchStore(persistence)
    private val recall = persistence.recallStore()

    internal var workspaceSession: QuickReviewWorkspaceSession?
        get() = persistence.workspaceSession
        set(value) { persistence.workspaceSession = value }

    internal val syncDirtyAccount: Long? get() = persistence.syncDirtyAccount

    fun reload() = persistence.reload()

    // ---- 批次与会话上下文 ----

    fun currentBatch(accountId: Long?): QuickReviewBatchSnapshot? = batches.currentBatch(accountId)

    internal fun saveWorkspaceCheckpoint(accountId: Long?, checkpoint: QuickReviewWorkspaceCheckpoint) =
        persistence.saveWorkspaceCheckpoint(accountId, checkpoint)

    fun preferences(accountId: Long?): QuickReviewPreferences = batches.preferences(accountId)

    fun savePreferences(accountId: Long?, preferences: QuickReviewPreferences) =
        batches.savePreferences(accountId, preferences)

    internal fun batchGeneration(accountId: Long?): Long = batches.batchGeneration(accountId)

    internal fun updateNovelPreview(accountId: Long?, batchId: String, novel: NovelSummaryDto) =
        batches.updateNovelPreview(accountId, batchId, novel)

    fun startBatch(
        accountId: Long?,
        items: List<IllustSummaryDto>,
        createdAt: Long = persistence.now(),
        firstPages: Map<Long, Int> = emptyMap()
    ): QuickReviewBatchSnapshot = batches.startBatch(accountId, items, createdAt, firstPages)

    internal fun startNovelBatch(accountId: Long?, novels: List<NovelSummaryDto>): QuickReviewBatchSnapshot =
        batches.startNovelBatch(accountId, novels)

    internal fun startMixedBatch(
        accountId: Long?,
        items: List<IllustSummaryDto>,
        novels: List<NovelSummaryDto>,
        firstPages: Map<Long, Int> = emptyMap()
    ): QuickReviewBatchSnapshot = batches.startMixedBatch(accountId, items, novels, firstPages)

    fun canGoPreviousBatch(accountId: Long?): Boolean = batches.canGoPreviousBatch(accountId)

    fun canGoNextSavedBatch(accountId: Long?): Boolean = batches.canGoNextSavedBatch(accountId)

    fun batchHistoryPosition(accountId: Long?): Pair<Int, Int> = batches.batchHistoryPosition(accountId)

    fun previousBatch(accountId: Long?): QuickReviewBatchSnapshot? = batches.previousBatch(accountId)

    fun nextSavedBatch(accountId: Long?): QuickReviewBatchSnapshot? = batches.nextSavedBatch(accountId)

    fun resumeOrStartBatch(accountId: Long?, items: List<IllustSummaryDto>): QuickReviewBatchSnapshot? =
        batches.resumeOrStartBatch(accountId, items)

    fun clearBatch(accountId: Long?) = batches.clearBatch(accountId)

    fun saveViewport(accountId: Long?, currentIndex: Int, scrollIndex: Int, scrollOffset: Int) =
        batches.saveViewport(accountId, currentIndex, scrollIndex, scrollOffset)

    // ---- 已读活动 ----

    internal fun mergeCloudMarks(
        accountId: Long,
        remote: org.ptilo.infrastructure.sync.ReadingMarks,
        onDelta: ((org.ptilo.infrastructure.sync.MergeDelta) -> Unit)? = null
    ): org.ptilo.infrastructure.sync.ReadingMarks = activity.mergeCloudMarks(accountId, remote, onDelta)

    internal fun cloudReviewSnapshot(accountId: Long) = activity.cloudReviewSnapshot(accountId)

    internal fun mergeCloudReview(
        accountId: Long,
        remote: org.ptilo.infrastructure.sync.ReadingReviewState
    ): org.ptilo.infrastructure.sync.ReadingReviewState = activity.mergeCloudReview(accountId, remote)

    internal fun resetReadState(accountId: Long?, scope: QuickReviewResetScope) =
        activity.resetReadState(accountId, scope)

    internal fun updatePreview(accountId: Long?, batchId: String, work: IllustSummaryDto) =
        activity.updatePreview(accountId, batchId, work)

    internal fun marks(accountId: Long?, media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS) =
        activity.marks(accountId, media)

    internal fun hasImportedWorkViews(accountId: Long) = activity.hasImportedWorkViews(accountId)

    internal fun importWorkViews(accountId: Long, ids: Set<Long>) = activity.importWorkViews(accountId, ids)

    internal fun recordSeenPage(
        accountId: Long?, workId: Long, page: Int, media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
    ): Boolean = activity.recordSeenPage(accountId, workId, page, media)

    fun state(accountId: Long?, workId: Long): QuickReviewWorkState = activity.state(accountId, workId)

    fun states(
        accountId: Long?, workIds: List<Long>, media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
    ): Map<Long, QuickReviewWorkState> = activity.states(accountId, workIds, media)

    fun markViewed(accountId: Long?, workId: Long, at: Long = persistence.now()): QuickReviewWorkState =
        activity.markViewed(accountId, workId, at)

    fun markRead(
        accountId: Long?,
        workId: Long,
        at: Long = persistence.now(),
        media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
    ): QuickReviewUndoToken = activity.markRead(accountId, workId, at, media)

    internal fun markBatchRead(accountId: Long?, at: Long = persistence.now()): Int =
        activity.markBatchRead(accountId, at)

    fun markSkipped(
        accountId: Long?,
        workId: Long,
        at: Long = persistence.now(),
        media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS
    ): QuickReviewWorkState = activity.markSkipped(accountId, workId, at, media)

    internal fun markUnread(accountId: Long?, workId: Long, media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS) =
        activity.markUnread(accountId, workId, media)

    fun undo(token: QuickReviewUndoToken): Boolean = activity.undo(token)

    fun saveProgress(accountId: Long?, workId: Long, page: Int) = activity.saveProgress(accountId, workId, page)

    internal fun recallActivityState(accountId: Long?, bucket: String, itemKey: org.ptilo.core.domain.recall.RecallItemKey) =
        recall.activityState(accountId, bucket, itemKey)

    internal fun setRecallActivityState(accountId: Long?, bucket: String, state: org.ptilo.core.domain.recall.RecallItemState?) =
        recall.setActivityState(accountId, bucket, state)

    internal fun appendRecallEvent(accountId: Long?, event: org.ptilo.core.domain.recall.RecallEvent) =
        recall.appendEvent(accountId, event)

    internal fun recallEvents(accountId: Long?) = recall.events(accountId)

    internal fun saveRecallSession(session: org.ptilo.core.domain.recall.RecallSession) = recall.saveSession(session)

    internal fun recallSession(sessionId: String) = recall.session(sessionId)

    internal fun recallSessions(accountId: Long?, sourceId: String?, limit: Int) = recall.sessions(accountId, sourceId, limit)

    internal fun saveRecallBatch(batch: org.ptilo.core.domain.recall.RecallBatch) = recall.saveBatch(batch)

    internal fun currentRecallBatch(accountId: Long?, sessionId: String?) = recall.currentBatch(accountId, sessionId)

    internal fun previousRecallBatch(accountId: Long?, sessionId: String?) = recall.previousBatch(accountId, sessionId)

    internal fun nextRecallBatch(accountId: Long?, sessionId: String?) = recall.nextBatch(accountId, sessionId)

    internal fun clearRecallBatch(accountId: Long?) = recall.clearBatch(accountId)
}

internal expect fun quickReviewAtomicWrite(fs: PlatformFileSystem, path: String, text: String)
