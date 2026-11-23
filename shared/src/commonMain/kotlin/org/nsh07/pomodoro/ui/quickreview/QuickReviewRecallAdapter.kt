package org.nsh07.pomodoro.ui.quickreview

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.recall.RecallActivityStore
import org.ptilo.core.domain.recall.RecallBatch
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallEvent
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallItemState
import org.ptilo.core.domain.recall.RecallReadScope
import org.ptilo.core.domain.recall.RecallReadState
import org.ptilo.core.domain.recall.RecallSession
import org.ptilo.core.domain.recall.RecallSessionStore
import org.ptilo.core.domain.recall.RecallUndoToken

/**
 * 复用现有 `QuickReviewStore` 的持久化、云端同步、撤销令牌与 `.bak` 损坏恢复能力，
 * 同时为 `SOURCE` / `SESSION` 作用域与 `artist` 等新内容类型提供独立的活动状态存储。
 *
 * 读改写通过同一份快照锁完成，不依赖 Adapter 实例的生命周期。
 */
internal class LegacyQuickReviewActivityStoreAdapter : RecallActivityStore {
    private fun scopedBucketKey(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): String {
        val acc = accountId?.toString() ?: "guest"
        val scopeKey = when (scope) {
            RecallReadScope.GLOBAL -> "global"
            RecallReadScope.SOURCE -> "source:${sourceId.orEmpty()}"
            RecallReadScope.SESSION -> "session:${sessionId.orEmpty()}"
        }
        return "$acc|$scopeKey|${itemKey.compositeId}"
    }

    private fun isLegacyGlobalWork(itemKey: RecallItemKey, scope: RecallReadScope): Boolean =
        scope == RecallReadScope.GLOBAL &&
            (itemKey.contentType == RecallContentTypes.ARTWORK || itemKey.contentType == RecallContentTypes.NOVEL) &&
            itemKey.contentId.toLongOrNull() != null

    private fun RecallItemKey.toLegacyMedia(): QuickReviewMedia =
        if (contentType == RecallContentTypes.NOVEL) QuickReviewMedia.NOVELS else QuickReviewMedia.ILLUSTRATIONS

    private fun QuickReviewWorkState.toRecallState(key: RecallItemKey): RecallItemState = RecallItemState(
        key = key,
        status = when (status) {
            QuickReviewReadState.UNREAD -> RecallReadState.UNREAD
            QuickReviewReadState.VIEWED -> RecallReadState.VIEWED
            QuickReviewReadState.READ -> RecallReadState.READ
            QuickReviewReadState.SKIPPED -> RecallReadState.SKIPPED
        },
        lastPage = lastPage,
        updatedAt = updatedAt,
        revision = revision,
        seenPages = seenPages,
        ignoreBookmarkRead = ignoreBookmarkRead
    )

    private fun RecallItemState.toLegacyWorkState(workId: Long): QuickReviewWorkState = QuickReviewWorkState(
        workId = workId,
        status = when (status) {
            RecallReadState.UNREAD -> QuickReviewReadState.UNREAD
            RecallReadState.VIEWED -> QuickReviewReadState.VIEWED
            RecallReadState.READ -> QuickReviewReadState.READ
            RecallReadState.SKIPPED -> QuickReviewReadState.SKIPPED
        },
        lastPage = lastPage,
        updatedAt = updatedAt,
        revision = revision,
        seenPages = seenPages,
        ignoreBookmarkRead = ignoreBookmarkRead
    )

    override suspend fun record(event: RecallEvent) {
        quickReviewTransaction { it.appendRecallEvent(event.accountId, event) }
    }

    override suspend fun getReadState(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): RecallItemState {
        if (isLegacyGlobalWork(itemKey, scope)) {
            val id = itemKey.contentId.toLong()
            val media = itemKey.toLegacyMedia()
            return quickReviewTransaction { store ->
                (store.marks(accountId, media)[id] ?: QuickReviewWorkState(id)).toRecallState(itemKey)
            }
        }
        return quickReviewTransaction {
            it.recallActivityState(accountId, scopedBucketKey(accountId, itemKey, scope, sourceId, sessionId), itemKey)
        }
    }

    override suspend fun getReadStates(
        accountId: Long?,
        itemKeys: List<RecallItemKey>,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): Map<RecallItemKey, RecallItemState> {
        if (itemKeys.isEmpty()) return emptyMap()
        if (scope == RecallReadScope.GLOBAL) {
            val artworkIds = itemKeys.filter { it.contentType == RecallContentTypes.ARTWORK }.mapNotNull { it.contentId.toLongOrNull() }
            val novelIds = itemKeys.filter { it.contentType == RecallContentTypes.NOVEL }.mapNotNull { it.contentId.toLongOrNull() }
            val legacyMarks = if (artworkIds.isNotEmpty() || novelIds.isNotEmpty()) {
                quickReviewTransaction { store ->
                    val art = if (artworkIds.isNotEmpty()) store.states(accountId, artworkIds, QuickReviewMedia.ILLUSTRATIONS) else emptyMap()
                    val nov = if (novelIds.isNotEmpty()) store.states(accountId, novelIds, QuickReviewMedia.NOVELS) else emptyMap()
                    art.mapKeys { RecallItemKey.artwork(it.key) } + nov.mapKeys { RecallItemKey.novel(it.key) }
                }
            } else emptyMap()
            return quickReviewTransaction { store ->
                itemKeys.associateWith { key ->
                    legacyMarks[key]?.toRecallState(key)
                        ?: store.recallActivityState(accountId, scopedBucketKey(accountId, key, scope, sourceId, sessionId), key)
                        ?: RecallItemState(key)
                }
            }
        }
        return quickReviewTransaction { store ->
            itemKeys.associateWith { key ->
                store.recallActivityState(accountId, scopedBucketKey(accountId, key, scope, sourceId, sessionId), key)
            }
        }
    }

    override suspend fun recordSeenPage(
        accountId: Long?,
        itemKey: RecallItemKey,
        page: Int,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): Boolean {
        if (isLegacyGlobalWork(itemKey, scope)) {
            val id = itemKey.contentId.toLong()
            val media = itemKey.toLegacyMedia()
            return quickReviewTransaction { store ->
                val changed = store.recordSeenPage(accountId, id, page, media)
                if (changed) invalidateReviewMarks()
                changed
            }
        }
        return quickReviewTransaction { store ->
            val key = scopedBucketKey(accountId, itemKey, scope, sourceId, sessionId)
            val old = store.recallActivityState(accountId, key, itemKey)
            if (page < 0 || page in old.seenPages) return@quickReviewTransaction false
            val updated = old.copy(
                seenPages = old.seenPages + page,
                status = if (old.status == RecallReadState.UNREAD) RecallReadState.VIEWED else old.status,
                updatedAt = currentTimeMillis(),
                revision = old.revision + 1
            )
            store.setRecallActivityState(accountId, key, updated)
            true
        }
    }

    override suspend fun markRead(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): RecallUndoToken {
        if (isLegacyGlobalWork(itemKey, scope)) {
            val id = itemKey.contentId.toLong()
            val media = itemKey.toLegacyMedia()
            val token = quickReviewTransaction { store ->
                store.markRead(accountId, id, media = media).also { invalidateReviewMarks() }
            }
            return RecallUndoToken(
                accountId = accountId,
                key = itemKey,
                scope = scope,
                sourceId = sourceId,
                sessionId = sessionId,
                previous = token.previous.toRecallState(itemKey),
                expectedRevision = token.expectedRevision
            )
        }
        return quickReviewTransaction { store ->
            val key = scopedBucketKey(accountId, itemKey, scope, sourceId, sessionId)
            val old = store.recallActivityState(accountId, key, itemKey)
            val next = old.copy(status = RecallReadState.READ, updatedAt = currentTimeMillis(), revision = old.revision + 1)
            store.setRecallActivityState(accountId, key, next)
            RecallUndoToken(accountId, itemKey, scope, sourceId, sessionId, old, next.revision)
        }
    }

    override suspend fun markSkipped(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ): RecallItemState {
        if (isLegacyGlobalWork(itemKey, scope)) {
            val id = itemKey.contentId.toLong()
            val media = itemKey.toLegacyMedia()
            return quickReviewTransaction { store ->
                store.markSkipped(accountId, id, media = media).also { invalidateReviewMarks() }.toRecallState(itemKey)
            }
        }
        return quickReviewTransaction { store ->
            val key = scopedBucketKey(accountId, itemKey, scope, sourceId, sessionId)
            val old = store.recallActivityState(accountId, key, itemKey)
            val next = old.copy(status = RecallReadState.SKIPPED, updatedAt = currentTimeMillis(), revision = old.revision + 1)
            store.setRecallActivityState(accountId, key, next)
            next
        }
    }

    override suspend fun markUnread(
        accountId: Long?,
        itemKey: RecallItemKey,
        scope: RecallReadScope,
        sourceId: String?,
        sessionId: String?
    ) {
        if (isLegacyGlobalWork(itemKey, scope)) {
            val id = itemKey.contentId.toLong()
            val media = itemKey.toLegacyMedia()
            quickReviewTransaction {
                it.markUnread(accountId, id, media)
                invalidateReviewMarks()
            }
            return
        }
        quickReviewTransaction { store ->
            val key = scopedBucketKey(accountId, itemKey, scope, sourceId, sessionId)
            val old = store.recallActivityState(accountId, key, itemKey)
            val unread = old.copy(
                status = RecallReadState.UNREAD,
                lastPage = 0,
                seenPages = emptySet(),
                ignoreBookmarkRead = true,
                updatedAt = currentTimeMillis(),
                revision = old.revision + 1
            )
            store.setRecallActivityState(accountId, key, unread)
        }
    }

    override suspend fun undo(token: RecallUndoToken): Boolean {
        if (isLegacyGlobalWork(token.key, token.scope)) {
            val id = token.key.contentId.toLong()
            val media = token.key.toLegacyMedia()
            val legacyToken = QuickReviewUndoToken(
                accountId = token.accountId,
                workId = id,
                previous = token.previous.toLegacyWorkState(id),
                expectedRevision = token.expectedRevision,
                media = media
            )
            return quickReviewTransaction { store ->
                store.undo(legacyToken).also { if (it) invalidateReviewMarks() }
            }
        }
        return quickReviewTransaction { store ->
            val key = scopedBucketKey(token.accountId, token.key, token.scope, token.sourceId, token.sessionId)
            val current = store.recallActivityState(token.accountId, key, token.key)
            if (current.revision != token.expectedRevision) return@quickReviewTransaction false
            store.setRecallActivityState(
                token.accountId, key,
                token.previous.copy(revision = current.revision + 1, updatedAt = currentTimeMillis())
            )
            true
        }
    }

    override suspend fun getHistory(
        accountId: Long?,
        sourceId: String?,
        sessionId: String?,
        limit: Int
    ): List<RecallEvent> = quickReviewTransaction { store ->
        store.recallEvents(accountId).asReversed().asSequence()
            .filter { it.accountId == accountId }
            .filter { sourceId == null || it.sourceId == sourceId }
            .filter { sessionId == null || it.sessionId == sessionId }
            .take(limit)
            .toList()
    }
}

internal class LegacyQuickReviewSessionStoreAdapter : RecallSessionStore {
    private val mutex = Mutex()

    override suspend fun saveSession(session: RecallSession) {
        mutex.withLock { quickReviewTransaction { it.saveRecallSession(session) } }
    }

    override suspend fun getSession(sessionId: String): RecallSession? =
        mutex.withLock { quickReviewTransaction { it.recallSession(sessionId) } }

    override suspend fun listSessions(accountId: Long?, sourceId: String?, limit: Int): List<RecallSession> =
        mutex.withLock { quickReviewTransaction { it.recallSessions(accountId, sourceId, limit) } }

    override suspend fun saveBatch(batch: RecallBatch) {
        mutex.withLock { quickReviewTransaction { it.saveRecallBatch(batch) } }
    }

    override suspend fun currentBatch(accountId: Long?, sessionId: String?): RecallBatch? =
        mutex.withLock { quickReviewTransaction { it.currentRecallBatch(accountId, sessionId) } }

    override suspend fun previousBatch(accountId: Long?, sessionId: String?): RecallBatch? =
        mutex.withLock { quickReviewTransaction { it.previousRecallBatch(accountId, sessionId) } }

    override suspend fun nextSavedBatch(accountId: Long?, sessionId: String?): RecallBatch? =
        mutex.withLock { quickReviewTransaction { it.nextRecallBatch(accountId, sessionId) } }

    override suspend fun clearCurrentBatch(accountId: Long?, sessionId: String?) {
        mutex.withLock { quickReviewTransaction { it.clearRecallBatch(accountId) } }
    }
}
