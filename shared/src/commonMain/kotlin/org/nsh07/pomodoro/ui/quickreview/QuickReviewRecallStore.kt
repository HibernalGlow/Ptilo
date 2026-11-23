package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.infrastructure.storage.recall.QuickReviewRecallStore
import org.ptilo.infrastructure.storage.recall.RecallStorageSnapshot

internal fun QuickReviewPersistence.recallStore() = QuickReviewRecallStore(
    read = { account(it).recallSnapshot() },
    all = { accounts().values.asSequence().map { it.recallSnapshot() } },
    edit = { id, transform ->
        updateAccount(id, trackSync = false) { account ->
            val next = transform(account.recallSnapshot())
            account.copy(
                recallActivities = next.recallActivities,
                recallEvents = next.recallEvents,
                recallSessions = next.recallSessions,
                recallBatches = next.recallBatches,
                recallBatchIndex = next.recallBatchIndex
            )
        }
    },
    maxBatchHistory = MAX_BATCH_HISTORY
)

private fun QuickReviewAccountSnapshot.recallSnapshot() = RecallStorageSnapshot(
    recallActivities, recallEvents, recallSessions, recallBatches, recallBatchIndex
)
