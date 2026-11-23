package org.ptilo.infrastructure.storage.recall

import org.ptilo.core.domain.recall.RecallBatch
import org.ptilo.core.domain.recall.RecallEvent
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallItemState
import org.ptilo.core.domain.recall.RecallSession

/** Domain data projected from the legacy snapshot without changing its JSON shape. */
data class RecallStorageSnapshot(
    val recallActivities: Map<String, RecallItemState>,
    val recallEvents: List<RecallEvent>,
    val recallSessions: List<RecallSession>,
    val recallBatches: List<RecallBatch>,
    val recallBatchIndex: Int
)

/** Atomic snapshot updates are provided by the host so legacy marks and Recall share one file. */
class QuickReviewRecallStore(
    private val read: (Long?) -> RecallStorageSnapshot,
    private val all: () -> Sequence<RecallStorageSnapshot>,
    private val edit: (Long?, (RecallStorageSnapshot) -> RecallStorageSnapshot) -> Unit,
    private val maxBatchHistory: Int
) {
    fun activityState(accountId: Long?, bucket: String, itemKey: RecallItemKey): RecallItemState =
        read(accountId).recallActivities[bucket] ?: RecallItemState(itemKey)

    fun setActivityState(accountId: Long?, bucket: String, state: RecallItemState?) {
        edit(accountId) { account ->
            val activities = if (state == null) account.recallActivities - bucket
            else account.recallActivities + (bucket to state)
            if (activities == account.recallActivities) account else account.copy(recallActivities = activities)
        }
    }

    fun appendEvent(accountId: Long?, event: RecallEvent) {
        edit(accountId) { account ->
            account.copy(recallEvents = (account.recallEvents + event).takeLast(2_000))
        }
    }

    fun events(accountId: Long?): List<RecallEvent> = read(accountId).recallEvents

    fun saveSession(session: RecallSession) {
        edit(session.accountId) { account ->
            val sessions = (account.recallSessions.filterNot { it.sessionId == session.sessionId } + session)
                .sortedByDescending { it.updatedAt }
                .take(50)
            account.copy(recallSessions = sessions)
        }
    }

    fun session(sessionId: String): RecallSession? =
        all()
            .flatMap { it.recallSessions.asSequence() }
            .firstOrNull { it.sessionId == sessionId }

    fun sessions(accountId: Long?, sourceId: String?, limit: Int): List<RecallSession> =
        read(accountId).recallSessions.asSequence()
            .filter { sourceId == null || it.sourceId == sourceId }
            .sortedByDescending { it.updatedAt }
            .take(limit.coerceAtLeast(0))
            .toList()

    fun saveBatch(batch: RecallBatch) {
        edit(batch.accountId) { account ->
            val prefix = if (account.recallBatchIndex in account.recallBatches.indices) {
                account.recallBatches.take(account.recallBatchIndex + 1)
            } else account.recallBatches
            val batches = (prefix + batch).takeLast(maxBatchHistory)
            account.copy(recallBatches = batches, recallBatchIndex = batches.lastIndex)
        }
    }

    fun currentBatch(accountId: Long?, sessionId: String?): RecallBatch? {
        val account = read(accountId)
        return account.recallBatches.getOrNull(account.recallBatchIndex)
            ?.takeIf { sessionId == null || it.sessionId == sessionId }
    }

    fun previousBatch(accountId: Long?, sessionId: String?): RecallBatch? = moveBatch(accountId, sessionId, -1)

    fun nextBatch(accountId: Long?, sessionId: String?): RecallBatch? = moveBatch(accountId, sessionId, 1)

    fun clearBatch(accountId: Long?) {
        edit(accountId) { account ->
            if (account.recallBatchIndex == -1) account else account.copy(recallBatchIndex = -1)
        }
    }

    private fun moveBatch(accountId: Long?, sessionId: String?, direction: Int): RecallBatch? {
        var selected: RecallBatch? = null
        edit(accountId) { account ->
            val start = if (account.recallBatchIndex in account.recallBatches.indices) {
                account.recallBatchIndex + direction
            } else if (direction < 0) {
                account.recallBatches.lastIndex
            } else {
                return@edit account
            }
            val target = generateSequence(start) { it + direction }
                .takeWhile { it in account.recallBatches.indices }
                .firstOrNull { index -> sessionId == null || account.recallBatches[index].sessionId == sessionId }
                ?: return@edit account
            selected = account.recallBatches[target]
            account.copy(recallBatchIndex = target)
        }
        return selected
    }
}
