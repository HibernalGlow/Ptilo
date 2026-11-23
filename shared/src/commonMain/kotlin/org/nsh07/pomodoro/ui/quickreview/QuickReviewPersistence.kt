package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem

/** 批次历史栈的最大保留批数，持久化归一化与入栈裁剪共用。 */
internal const val MAX_BATCH_HISTORY = 20

/**
 * Quick Review 的持久化底座：账号隔离快照、`state.json` + `state.json.bak` 原子双写、
 * 损坏回退与归一化校验。
 *
 * 这里只负责「读写与归一化」，不包含任何已读语义或批次语义；
 * 那些分别落在 [QuickReviewActivityStore] 与 [QuickReviewBatchStore]。
 * 文件格式与归一化规则保持与原实现逐字一致，确保既有存档零迁移。
 */
internal class QuickReviewPersistence(
    private val fs: PlatformFileSystem = defaultPlatformFileSystem(),
    internal val now: () -> Long = { org.ptilo.core.domain.currentTimeMillis() },
    internal val newId: () -> String = { org.ptilo.core.domain.randomUuidString() }
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val root get() = fs.ensureDirectory(fs.joinPath(fs.defaultConfigDir(), "quick-review-v1"))
    private val file get() = fs.joinPath(root, "state.json")

    private var snapshot: QuickReviewFileSnapshot = readSnapshot()

    internal var workspaceSession: QuickReviewWorkspaceSession? = null

    internal var syncDirtyAccount: Long? = null
        private set

    private fun readSnapshot(): QuickReviewFileSnapshot {
        val primary = file
        for (candidate in listOf(primary, "$primary.bak")) {
            if (!fs.exists(candidate)) continue
            try {
                return json.decodeFromString<QuickReviewFileSnapshot>(fs.readText(candidate)).normalized()
            } catch (_: Exception) {
                // A partial primary is expected after a process interruption; try the backup.
            }
        }
        return QuickReviewFileSnapshot()
    }

    private fun QuickReviewFileSnapshot.normalized(): QuickReviewFileSnapshot = copy(
        version = 1,
        accounts = accounts.mapValues { (_, account) ->
            val preferences = account.preferences.normalized()
            val current = account.currentBatch?.normalized()
            val normalizedHistory = account.batchHistory.map { it.normalized() }.filter { it.workIds.isNotEmpty() }
            val history = when {
                normalizedHistory.isNotEmpty() -> normalizedHistory.takeLast(MAX_BATCH_HISTORY)
                current != null && current.workIds.isNotEmpty() -> listOf(current)
                else -> emptyList()
            }
            val recallBatches = account.recallBatches.takeLast(MAX_BATCH_HISTORY)
            val droppedRecallBatches = account.recallBatches.size - recallBatches.size
            val recallIndex = if (account.recallBatchIndex < droppedRecallBatches) -1
            else (account.recallBatchIndex - droppedRecallBatches).coerceIn(-1, recallBatches.lastIndex)
            val index = when {
                current == null -> -1
                account.batchHistoryIndex in history.indices && history[account.batchHistoryIndex].id == current.id -> account.batchHistoryIndex
                else -> history.indexOfLast { it.id == current.id }.takeIf { it >= 0 } ?: history.lastIndex
            }
            val normalized = account.copy(
                currentBatch = current,
                batchHistory = history,
                batchHistoryIndex = index,
                works = account.works.distinctBy { it.workId },
                novels = account.novels.distinctBy { it.workId },
                recallActivities = account.recallActivities.toMap(),
                recallEvents = account.recallEvents.takeLast(2_000),
                recallSessions = account.recallSessions.distinctBy { it.sessionId }.takeLast(50),
                recallBatches = recallBatches,
                recallBatchIndex = recallIndex,
                recallWorkspaces = account.recallWorkspaces.takeLast(MAX_CONTEXTUAL_WORKSPACES),
                preferences = preferences
            )
            // Old versions could persist a batch larger than its saved size (notably mixed media).
            // Do not resume that immutable list or retain it in previous/next batch history.
            val batches = normalized.batchHistory + listOfNotNull(normalized.currentBatch)
            if (batches.any { it.works.size + it.novels.size > preferences.limit }) {
                normalized.withoutReviewBatches().copy(batchGeneration = normalized.batchGeneration + 1)
            } else normalized
        }
    )

    private fun persist() {
        if (fs.exists(file)) quickReviewAtomicWrite(fs, "$file.bak", fs.readText(file))
        quickReviewAtomicWrite(fs, file, json.encodeToString(snapshot))
    }

    /** 显式重置后同步刷新备份，避免恢复流程复活用户主动清掉的状态。 */
    internal fun writeBackup() {
        quickReviewAtomicWrite(fs, "$file.bak", json.encodeToString(snapshot))
    }

    private fun persistedAccount(accountId: Long?): QuickReviewAccountSnapshot =
        snapshot.accounts[quickReviewAccountKey(accountId)] ?: QuickReviewAccountSnapshot()

    internal fun account(accountId: Long?): QuickReviewAccountSnapshot {
        val persisted = persistedAccount(accountId)
        return workspaceSession?.overlay(accountId, persisted) ?: persisted
    }

    internal fun accounts(): Map<String, QuickReviewAccountSnapshot> = snapshot.accounts

    internal fun updateAccount(
        accountId: Long?,
        trackSync: Boolean = true,
        decision: Pair<QuickReviewMedia, Long>? = null,
        reset: QuickReviewResetScope? = null,
        resetWork: Pair<QuickReviewMedia, Long>? = null,
        transform: (QuickReviewAccountSnapshot) -> QuickReviewAccountSnapshot
    ) {
        val key = quickReviewAccountKey(accountId)
        val old = persistedAccount(accountId)
        val session = workspaceSession
        val edited = transform(session?.overlay(accountId, old) ?: old)
        val next = session?.accountChanges(accountId, old, edited) ?: edited
        if (next == old) {
            session?.commit(accountId, edited)
            return
        }
        val syncChanged = trackSync && accountId != null && next.copy(recallWorkspaces = old.recallWorkspaces) != old
        val tracked = if (syncChanged) {
            next.trackLocalReadingChange(old, decision, reset, resetWork, now, newId)
        } else {
            next
        }
        snapshot = snapshot.copy(accounts = snapshot.accounts + (key to tracked))
        persist()
        session?.commit(accountId, edited)
        if (syncChanged) syncDirtyAccount = accountId
    }

    internal fun saveWorkspaceCheckpoint(accountId: Long?, checkpoint: QuickReviewWorkspaceCheckpoint) {
        if (checkpoint.request.accountId != accountId) return
        updateAccount(accountId, trackSync = false) { it.withWorkspaceCheckpoint(checkpoint) }
    }

    internal fun reload() {
        snapshot = readSnapshot()
    }
}
