package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem

/** Durable account-isolated state for Quick Review. */
class QuickReviewStore(
    private val fs: PlatformFileSystem = defaultPlatformFileSystem(),
    private val now: () -> Long = { org.ptilo.core.domain.currentTimeMillis() },
    private val newId: () -> String = { org.ptilo.core.domain.randomUuidString() }
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val root get() = fs.ensureDirectory(fs.joinPath(fs.defaultConfigDir(), "quick-review-v1"))
    private val file get() = fs.joinPath(root, "state.json")

    private var snapshot: QuickReviewFileSnapshot = readSnapshot()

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
            account.copy(
                currentBatch = account.currentBatch?.normalized(),
                works = account.works.distinctBy { it.workId },
                preferences = account.preferences.normalized()
            )
        }
    )

    private fun persist() {
        if (fs.exists(file)) quickReviewAtomicWrite(fs, "$file.bak", fs.readText(file))
        quickReviewAtomicWrite(fs, file, json.encodeToString(snapshot))
    }

    private fun account(accountId: Long?): QuickReviewAccountSnapshot =
        snapshot.accounts[quickReviewAccountKey(accountId)] ?: QuickReviewAccountSnapshot()

    private fun updateAccount(accountId: Long?, transform: (QuickReviewAccountSnapshot) -> QuickReviewAccountSnapshot) {
        val key = quickReviewAccountKey(accountId)
        val next = transform(account(accountId))
        snapshot = snapshot.copy(accounts = snapshot.accounts + (key to next))
        persist()
    }

    fun reload() {
        snapshot = readSnapshot()
    }

    fun currentBatch(accountId: Long?): QuickReviewBatchSnapshot? = account(accountId).currentBatch

    fun preferences(accountId: Long?): QuickReviewPreferences = account(accountId).preferences

    fun savePreferences(accountId: Long?, preferences: QuickReviewPreferences) =
        updateAccount(accountId) { it.copy(preferences = preferences.normalized()) }

    internal fun updatePreview(accountId: Long?, batchId: String, work: IllustSummaryDto) =
        updateAccount(accountId) { account ->
            val batch = account.currentBatch ?: return@updateAccount account
            if (batch.id != batchId || work.id !in batch.workIds) return@updateAccount account
            account.copy(currentBatch = batch.copy(works = batch.works.map { if (it.id == work.id) work else it }))
        }

    fun startBatch(accountId: Long?, items: List<IllustSummaryDto>, createdAt: Long = now()): QuickReviewBatchSnapshot {
        val works = items.distinctBy { it.id }
        val batch = QuickReviewBatchSnapshot(
            id = newId(),
            accountId = accountId,
            createdAt = createdAt,
            workIds = works.map { it.id },
            works = works
        ).normalized()
        updateAccount(accountId) { it.copy(currentBatch = batch) }
        return batch
    }

    /** Resume the saved batch; only create a batch when this account has none. */
    fun resumeOrStartBatch(accountId: Long?, items: List<IllustSummaryDto>): QuickReviewBatchSnapshot? =
        currentBatch(accountId) ?: items.takeIf { it.isNotEmpty() }?.let { startBatch(accountId, it) }

    fun clearBatch(accountId: Long?) = updateAccount(accountId) { it.copy(currentBatch = null) }

    fun state(accountId: Long?, workId: Long): QuickReviewWorkState = account(accountId).stateFor(workId)

    fun states(accountId: Long?, workIds: List<Long>): Map<Long, QuickReviewWorkState> =
        workIds.distinct().associateWith { state(accountId, it) }

    private fun putState(account: QuickReviewAccountSnapshot, next: QuickReviewWorkState): QuickReviewAccountSnapshot =
        account.copy(works = (account.works.filterNot { it.workId == next.workId } + next).takeLast(2000))

    fun markViewed(accountId: Long?, workId: Long, at: Long = now()): QuickReviewWorkState {
        var result = state(accountId, workId)
        updateAccount(accountId) { account ->
            val previous = account.stateFor(workId)
            result = if (previous.status == QuickReviewReadState.READ) previous else previous.copy(
                status = QuickReviewReadState.VIEWED,
                updatedAt = at,
                revision = previous.revision + 1
            )
            putState(account, result)
        }
        return result
    }

    fun markRead(accountId: Long?, workId: Long, at: Long = now()): QuickReviewUndoToken {
        var token: QuickReviewUndoToken? = null
        updateAccount(accountId) { account ->
            val previous = account.stateFor(workId)
            val next = previous.copy(
                status = QuickReviewReadState.READ,
                updatedAt = at,
                revision = previous.revision + 1
            )
            token = QuickReviewUndoToken(accountId, workId, previous, next.revision)
            putState(account, next)
        }
        return requireNotNull(token)
    }

    fun markSkipped(accountId: Long?, workId: Long, at: Long = now()): QuickReviewWorkState {
        var result = state(accountId, workId)
        updateAccount(accountId) { account ->
            val previous = account.stateFor(workId)
            result = previous.copy(
                status = QuickReviewReadState.SKIPPED,
                updatedAt = at,
                revision = previous.revision + 1
            )
            putState(account, result)
        }
        return result
    }

    fun undo(token: QuickReviewUndoToken): Boolean {
        var restored = false
        updateAccount(token.accountId) { account ->
            val current = account.stateFor(token.workId)
            if (current.revision != token.expectedRevision) return@updateAccount account
            restored = true
            putState(account, token.previous.copy(revision = current.revision + 1, updatedAt = now()))
        }
        return restored
    }

    fun saveProgress(accountId: Long?, workId: Long, page: Int) {
        val normalizedPage = page.coerceAtLeast(0)
        updateAccount(accountId) { account ->
            val batch = account.currentBatch?.let { current ->
                current.copy(lastPageByWork = current.lastPageByWork + (workId to normalizedPage))
            }
            val previous = account.stateFor(workId)
            val next = previous.copy(lastPage = normalizedPage)
            putState(account.copy(currentBatch = batch), next)
        }
    }

    fun saveViewport(accountId: Long?, currentIndex: Int, scrollIndex: Int, scrollOffset: Int) {
        updateAccount(accountId) { account ->
            val batch = account.currentBatch ?: return@updateAccount account
            account.copy(currentBatch = batch.copy(
                currentIndex = currentIndex.coerceIn(0, (batch.workIds.size - 1).coerceAtLeast(0)),
                scrollIndex = scrollIndex.coerceAtLeast(0),
                scrollOffset = scrollOffset.coerceAtLeast(0)
            ))
        }
    }
}

internal expect fun quickReviewAtomicWrite(fs: PlatformFileSystem, path: String, text: String)
