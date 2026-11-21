package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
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
            account.copy(
                currentBatch = account.currentBatch?.normalized(),
                works = account.works.distinctBy { it.workId },
                novels = account.novels.distinctBy { it.workId },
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

    private fun updateAccount(
        accountId: Long?,
        trackSync: Boolean = true,
        decision: Pair<QuickReviewMedia, Long>? = null,
        transform: (QuickReviewAccountSnapshot) -> QuickReviewAccountSnapshot
    ) {
        val key = quickReviewAccountKey(accountId)
        val old = account(accountId)
        val next = transform(old)
        if (next == old) return
        val tracked = if (trackSync && accountId != null) next.trackLocalReadingChange(old, decision, now, newId) else next
        snapshot = snapshot.copy(accounts = snapshot.accounts + (key to tracked))
        persist()
        if (trackSync && accountId != null) syncDirtyAccount = accountId
    }

    internal fun mergeCloudMarks(accountId: Long, remote: org.ptilo.infrastructure.sync.ReadingMarks): org.ptilo.infrastructure.sync.ReadingMarks {
        var result = remote
        updateAccount(accountId, trackSync = false) { account ->
            result = account.cloudMarks().merge(remote)
            account.withCloudMarks(result)
        }
        return result
    }

    internal fun cloudReviewSnapshot(accountId: Long) = account(accountId).cloudReview()

    internal fun mergeCloudReview(accountId: Long, remote: org.ptilo.infrastructure.sync.ReadingReviewState): org.ptilo.infrastructure.sync.ReadingReviewState {
        var result = remote
        updateAccount(accountId, trackSync = false) { account ->
            result = account.cloudReview().merge(remote)
            account.withCloudReview(accountId, result)
        }
        return result
    }

    internal fun updateNovelPreview(accountId: Long?, batchId: String, novel: NovelSummaryDto) =
        updateAccount(accountId, trackSync = false) { account ->
            val batch = account.currentBatch ?: return@updateAccount account
            if (batch.id != batchId || novel.id !in batch.workIds) return@updateAccount account
            account.copy(currentBatch = batch.copy(novels = batch.novels.map { if (it.id == novel.id) novel else it }))
        }

    fun reload() {
        snapshot = readSnapshot()
    }

    fun currentBatch(accountId: Long?): QuickReviewBatchSnapshot? = account(accountId).currentBatch

    fun preferences(accountId: Long?): QuickReviewPreferences = account(accountId).preferences

    fun savePreferences(accountId: Long?, preferences: QuickReviewPreferences) =
        updateAccount(accountId) { it.copy(preferences = preferences.normalized()) }

    internal fun updatePreview(accountId: Long?, batchId: String, work: IllustSummaryDto) =
        updateAccount(accountId, trackSync = false) { account ->
            val batch = account.currentBatch ?: return@updateAccount account
            if (batch.id != batchId || work.id !in batch.workIds) return@updateAccount account
            account.copy(currentBatch = batch.copy(works = batch.works.map { if (it.id == work.id) work else it }))
        }

    fun startBatch(accountId: Long?, items: List<IllustSummaryDto>, createdAt: Long = now(), firstPages: Map<Long, Int> = emptyMap()): QuickReviewBatchSnapshot {
        val works = items.distinctBy { it.id }
        val batch = QuickReviewBatchSnapshot(
            id = newId(),
            accountId = accountId,
            createdAt = createdAt,
            workIds = works.map { it.id },
            works = works,
            source = if (accountId == null) QuickReviewSource.HISTORY else preferences(accountId).source,
            lastPageByWork = firstPages
        ).normalized()
        updateAccount(accountId) { it.copy(currentBatch = batch) }
        return batch
    }

    internal fun startNovelBatch(accountId: Long?, novels: List<NovelSummaryDto>): QuickReviewBatchSnapshot {
        val batch = QuickReviewBatchSnapshot(
            id = newId(), accountId = accountId, createdAt = now(), workIds = novels.map { it.id },
            works = emptyList(), novels = novels,
            source = if (accountId == null) QuickReviewSource.HISTORY else preferences(accountId).source
        ).normalized()
        updateAccount(accountId) { it.copy(currentBatch = batch) }
        return batch
    }

    /** Resume the saved batch; only create a batch when this account has none. */
    fun resumeOrStartBatch(accountId: Long?, items: List<IllustSummaryDto>): QuickReviewBatchSnapshot? =
        currentBatch(accountId) ?: items.takeIf { it.isNotEmpty() }?.let { startBatch(accountId, it) }

    fun clearBatch(accountId: Long?) = updateAccount(accountId) { it.copy(currentBatch = null) }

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
