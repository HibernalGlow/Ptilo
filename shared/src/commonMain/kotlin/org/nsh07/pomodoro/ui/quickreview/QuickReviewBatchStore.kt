package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto

/**
 * 批次与会话上下文：批次创建、历史栈前进/后退、视口与偏好。
 *
 * 只依赖 [QuickReviewPersistence] 的账号快照读写，不关心单件作品的已读状态。
 */
internal class QuickReviewBatchStore(
    private val persistence: QuickReviewPersistence
) {
    private val now get() = persistence.now
    private val newId get() = persistence.newId

    private fun account(accountId: Long?) = persistence.account(accountId)

    private fun updateAccount(
        accountId: Long?,
        transform: (QuickReviewAccountSnapshot) -> QuickReviewAccountSnapshot
    ) = persistence.updateAccount(accountId, transform = transform)

    fun currentBatch(accountId: Long?): QuickReviewBatchSnapshot? = account(accountId).currentBatch

    fun preferences(accountId: Long?): QuickReviewPreferences = account(accountId).preferences

    fun savePreferences(accountId: Long?, preferences: QuickReviewPreferences) =
        updateAccount(accountId) { account ->
            val next = preferences.normalized()
            if (next == account.preferences) account
            else if (next.copy(layout = account.preferences.layout) == account.preferences) {
                account.copy(preferences = next)
            } else account.withoutReviewBatches().copy(
                preferences = next, batchGeneration = account.batchGeneration + 1
            )
        }

    internal fun batchGeneration(accountId: Long?): Long = account(accountId).batchGeneration

    internal fun updateNovelPreview(accountId: Long?, batchId: String, novel: NovelSummaryDto) =
        persistence.updateAccount(accountId, trackSync = false) transform@{ account ->
            val batch = account.currentBatch ?: return@transform account
            if (batch.id != batchId || novel.id !in batch.workIds) return@transform account
            account.copy(currentBatch = batch.copy(novels = batch.novels.map { if (it.id == novel.id) novel else it }))
        }

    fun startBatch(
        accountId: Long?,
        items: List<IllustSummaryDto>,
        createdAt: Long = now(),
        firstPages: Map<Long, Int> = emptyMap()
    ): QuickReviewBatchSnapshot {
        val works = items.distinctBy { it.id }.take(preferences(accountId).limit)
        val batch = QuickReviewBatchSnapshot(
            id = newId(),
            accountId = accountId,
            createdAt = createdAt,
            workIds = works.map { it.id },
            works = works,
            source = if (accountId == null) QuickReviewSource.HISTORY else preferences(accountId).source,
            lastPageByWork = firstPages,
            batchMedia = QuickReviewMedia.ILLUSTRATIONS
        ).normalized()
        updateAccount(accountId) { it.pushBatch(batch) }
        return batch
    }

    internal fun startNovelBatch(accountId: Long?, novels: List<NovelSummaryDto>): QuickReviewBatchSnapshot {
        val selected = novels.distinctBy { it.id }.take(preferences(accountId).limit)
        val batch = QuickReviewBatchSnapshot(
            id = newId(), accountId = accountId, createdAt = now(), workIds = selected.map { it.id },
            works = emptyList(), novels = selected,
            source = if (accountId == null) QuickReviewSource.HISTORY else preferences(accountId).source,
            batchMedia = QuickReviewMedia.NOVELS
        ).normalized()
        updateAccount(accountId) { it.pushBatch(batch) }
        return batch
    }

    internal fun startMixedBatch(
        accountId: Long?,
        items: List<IllustSummaryDto>,
        novels: List<NovelSummaryDto>,
        firstPages: Map<Long, Int> = emptyMap()
    ): QuickReviewBatchSnapshot {
        val (distinctWorks, distinctNovels) = selectReviewBatchItems(
            items.distinctBy { it.id }, novels.distinctBy { it.id }, preferences(accountId).limit
        )
        val media = when {
            distinctWorks.isNotEmpty() && distinctNovels.isNotEmpty() -> QuickReviewMedia.BOTH
            distinctNovels.isNotEmpty() -> QuickReviewMedia.NOVELS
            else -> QuickReviewMedia.ILLUSTRATIONS
        }
        val batch = QuickReviewBatchSnapshot(
            id = newId(),
            accountId = accountId,
            createdAt = now(),
            workIds = distinctWorks.map { it.id } + distinctNovels.map { it.id },
            works = distinctWorks,
            novels = distinctNovels,
            source = if (accountId == null) QuickReviewSource.HISTORY else preferences(accountId).source,
            lastPageByWork = firstPages,
            batchMedia = media
        ).normalized()
        updateAccount(accountId) { it.pushBatch(batch) }
        return batch
    }

    fun canGoPreviousBatch(accountId: Long?): Boolean {
        val acc = account(accountId)
        return acc.batchHistoryIndex > 0 || (acc.currentBatch == null && acc.batchHistory.isNotEmpty())
    }

    fun canGoNextSavedBatch(accountId: Long?): Boolean {
        val acc = account(accountId)
        return acc.batchHistoryIndex >= 0 && acc.batchHistoryIndex < acc.batchHistory.lastIndex
    }

    fun batchHistoryPosition(accountId: Long?): Pair<Int, Int> {
        val acc = account(accountId)
        val total = acc.batchHistory.size
        val pos = if (acc.batchHistoryIndex in acc.batchHistory.indices) acc.batchHistoryIndex + 1 else 0
        return pos to total
    }

    fun previousBatch(accountId: Long?): QuickReviewBatchSnapshot? {
        var target: QuickReviewBatchSnapshot? = null
        updateAccount(accountId) { acc ->
            val nextIdx = when {
                acc.batchHistoryIndex > 0 -> acc.batchHistoryIndex - 1
                acc.currentBatch == null && acc.batchHistory.isNotEmpty() -> acc.batchHistory.lastIndex
                else -> return@updateAccount acc
            }
            target = acc.batchHistory[nextIdx]
            acc.copy(currentBatch = target, batchHistoryIndex = nextIdx)
        }
        return target
    }

    fun nextSavedBatch(accountId: Long?): QuickReviewBatchSnapshot? {
        var target: QuickReviewBatchSnapshot? = null
        updateAccount(accountId) { acc ->
            if (acc.batchHistoryIndex < 0 || acc.batchHistoryIndex >= acc.batchHistory.lastIndex) return@updateAccount acc
            val nextIdx = acc.batchHistoryIndex + 1
            target = acc.batchHistory[nextIdx]
            acc.copy(currentBatch = target, batchHistoryIndex = nextIdx)
        }
        return target
    }

    /** Resume the saved batch; only create a batch when this account has none. */
    fun resumeOrStartBatch(accountId: Long?, items: List<IllustSummaryDto>): QuickReviewBatchSnapshot? =
        currentBatch(accountId) ?: items.takeIf { it.isNotEmpty() }?.let { startBatch(accountId, it) }

    fun clearBatch(accountId: Long?) = updateAccount(accountId) { it.copy(currentBatch = null, batchHistoryIndex = -1) }

    fun saveViewport(accountId: Long?, currentIndex: Int, scrollIndex: Int, scrollOffset: Int) {
        updateAccount(accountId) { account ->
            val batch = account.currentBatch ?: return@updateAccount account
            account.withUpdatedCurrentBatch(batch.copy(
                currentIndex = currentIndex.coerceIn(0, (batch.workIds.size - 1).coerceAtLeast(0)),
                scrollIndex = scrollIndex.coerceAtLeast(0),
                scrollOffset = scrollOffset.coerceAtLeast(0)
            ))
        }
    }

    private fun QuickReviewAccountSnapshot.pushBatch(batch: QuickReviewBatchSnapshot): QuickReviewAccountSnapshot {
        val prefix = if (batchHistoryIndex in batchHistory.indices) batchHistory.take(batchHistoryIndex + 1) else batchHistory
        val updated = (prefix + batch).takeLast(MAX_BATCH_HISTORY)
        return copy(currentBatch = batch, batchHistory = updated, batchHistoryIndex = updated.lastIndex)
    }
}
