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

// 进程级共享状态：适配器实例会被反复重建，作用域状态必须比实例活得更久。
private val sharedScopedStates = HashMap<String, RecallItemState>()
private val sharedEventLog = ArrayList<RecallEvent>()
private val sharedSessions = LinkedHashMap<String, RecallSession>()
private val sharedBatchesByAccount = HashMap<String, MutableList<RecallBatch>>()
private val sharedBatchIndexByAccount = HashMap<String, Int>()

/**
 * 复用现有 `QuickReviewStore` 的持久化、云端同步、撤销令牌与 `.bak` 损坏恢复能力，
 * 同时为 `SOURCE` / `SESSION` 作用域与 `artist` 等新内容类型提供独立的活动状态存储。
 *
 * 作用域状态保存在进程级单例中：`RecallEngine` 会按需重建，若每次新建实例，
 * 非 `GLOBAL` 作用域的已读/跳过状态会随实例一起丢失。
 */
internal class LegacyQuickReviewActivityStoreAdapter : RecallActivityStore {
    private val scopedMutex = Mutex()
    private val scopedStates: HashMap<String, RecallItemState> = sharedScopedStates
    private val eventLog: ArrayList<RecallEvent> = sharedEventLog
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
        scopedMutex.withLock {
            eventLog.add(event)
            if (eventLog.size > 2_000) {
                eventLog.subList(0, eventLog.size - 2_000).clear()
            }
        }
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
        return scopedMutex.withLock {
            scopedStates[scopedBucketKey(accountId, itemKey, scope, sourceId, sessionId)] ?: RecallItemState(itemKey)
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
            return scopedMutex.withLock {
                itemKeys.associateWith { key ->
                    legacyMarks[key]?.toRecallState(key)
                        ?: scopedStates[scopedBucketKey(accountId, key, scope, sourceId, sessionId)]
                        ?: RecallItemState(key)
                }
            }
        }
        return scopedMutex.withLock {
            itemKeys.associateWith { key ->
                scopedStates[scopedBucketKey(accountId, key, scope, sourceId, sessionId)] ?: RecallItemState(key)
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
        return scopedMutex.withLock {
            val key = scopedBucketKey(accountId, itemKey, scope, sourceId, sessionId)
            val old = scopedStates[key] ?: RecallItemState(itemKey)
            if (page < 0 || page in old.seenPages) return@withLock false
            scopedStates[key] = old.copy(
                seenPages = old.seenPages + page,
                status = if (old.status == RecallReadState.UNREAD) RecallReadState.VIEWED else old.status,
                updatedAt = currentTimeMillis(),
                revision = old.revision + 1
            )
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
        return scopedMutex.withLock {
            val key = scopedBucketKey(accountId, itemKey, scope, sourceId, sessionId)
            val old = scopedStates[key] ?: RecallItemState(itemKey)
            val next = old.copy(status = RecallReadState.READ, updatedAt = currentTimeMillis(), revision = old.revision + 1)
            scopedStates[key] = next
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
        return scopedMutex.withLock {
            val key = scopedBucketKey(accountId, itemKey, scope, sourceId, sessionId)
            val old = scopedStates[key] ?: RecallItemState(itemKey)
            val next = old.copy(status = RecallReadState.SKIPPED, updatedAt = currentTimeMillis(), revision = old.revision + 1)
            scopedStates[key] = next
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
        scopedMutex.withLock {
            scopedStates.remove(scopedBucketKey(accountId, itemKey, scope, sourceId, sessionId))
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
        return scopedMutex.withLock {
            val key = scopedBucketKey(token.accountId, token.key, token.scope, token.sourceId, token.sessionId)
            val current = scopedStates[key] ?: RecallItemState(token.key)
            if (current.revision != token.expectedRevision) return@withLock false
            scopedStates[key] = token.previous.copy(revision = current.revision + 1, updatedAt = currentTimeMillis())
            true
        }
    }

    override suspend fun getHistory(
        accountId: Long?,
        sourceId: String?,
        sessionId: String?,
        limit: Int
    ): List<RecallEvent> = scopedMutex.withLock {
        eventLog.asReversed().asSequence()
            .filter { it.accountId == accountId }
            .filter { sourceId == null || it.sourceId == sourceId }
            .filter { sessionId == null || it.sessionId == sessionId }
            .take(limit)
            .toList()
    }
}

internal class LegacyQuickReviewSessionStoreAdapter : RecallSessionStore {
    private val mutex = Mutex()
    private val sessions: LinkedHashMap<String, RecallSession> = sharedSessions
    private val batchesByAccount: HashMap<String, MutableList<RecallBatch>> = sharedBatchesByAccount
    private val batchIndexByAccount: HashMap<String, Int> = sharedBatchIndexByAccount
    private fun accountBucket(accountId: Long?): String = quickReviewAccountKey(accountId)

    override suspend fun saveSession(session: RecallSession) {
        mutex.withLock { sessions[session.sessionId] = session }
    }

    override suspend fun getSession(sessionId: String): RecallSession? =
        mutex.withLock { sessions[sessionId] }

    override suspend fun listSessions(accountId: Long?, sourceId: String?, limit: Int): List<RecallSession> =
        mutex.withLock {
            sessions.values.asSequence()
                .filter { it.accountId == accountId && (sourceId == null || it.sourceId == sourceId) }
                .sortedByDescending { it.updatedAt }
                .take(limit)
                .toList()
        }

    override suspend fun saveBatch(batch: RecallBatch) {
        mutex.withLock {
            val key = accountBucket(batch.accountId)
            val list = batchesByAccount.getOrPut(key) { mutableListOf() }
            val currentIdx = batchIndexByAccount[key] ?: -1
            if (currentIdx in list.indices && currentIdx < list.lastIndex) {
                list.subList(currentIdx + 1, list.size).clear()
            }
            list.add(batch)
            if (list.size > 20) list.removeAt(0)
            batchIndexByAccount[key] = list.lastIndex
        }
    }

    override suspend fun currentBatch(accountId: Long?, sessionId: String?): RecallBatch? =
        mutex.withLock {
            val key = accountBucket(accountId)
            val list = batchesByAccount[key] ?: return@withLock null
            val idx = batchIndexByAccount[key] ?: return@withLock null
            list.getOrNull(idx)?.takeIf { sessionId == null || it.sessionId == sessionId }
        }

    override suspend fun previousBatch(accountId: Long?, sessionId: String?): RecallBatch? =
        mutex.withLock {
            val key = accountBucket(accountId)
            val list = batchesByAccount[key] ?: return@withLock null
            val idx = batchIndexByAccount[key] ?: -1
            val nextIdx = when {
                idx > 0 -> idx - 1
                idx == -1 && list.isNotEmpty() -> list.lastIndex
                else -> return@withLock null
            }
            batchIndexByAccount[key] = nextIdx
            list.getOrNull(nextIdx)?.takeIf { sessionId == null || it.sessionId == sessionId }
        }

    override suspend fun nextSavedBatch(accountId: Long?, sessionId: String?): RecallBatch? =
        mutex.withLock {
            val key = accountBucket(accountId)
            val list = batchesByAccount[key] ?: return@withLock null
            val idx = batchIndexByAccount[key] ?: -1
            if (idx < 0 || idx >= list.lastIndex) return@withLock null
            val nextIdx = idx + 1
            batchIndexByAccount[key] = nextIdx
            list.getOrNull(nextIdx)?.takeIf { sessionId == null || it.sessionId == sessionId }
        }

    override suspend fun clearCurrentBatch(accountId: Long?, sessionId: String?) {
        mutex.withLock { batchIndexByAccount[accountBucket(accountId)] = -1 }
    }
}
