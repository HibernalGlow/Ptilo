package org.nsh07.pomodoro.ui.stats

import org.ptilo.core.domain.statistics.StatisticsRepository
import org.ptilo.infrastructure.sync.StatisticsSyncArchive

/**
 * Captures a bounded mirror of local behavior events, merges it with the cloud archive and applies
 * the result without ever deleting local-only data (notably unsampled heartbeats).
 */
internal class StatisticsSyncAdapter(private val repository: StatisticsRepository) {
    fun mergeArchive(accountId: Long, remote: StatisticsSyncArchive, now: Long): StatisticsSyncArchive {
        val localClear = repository.statisticsClearedThrough(accountId)
        val local = repository.listEvents(
            accountId = accountId,
            fromEpochMs = now - StatisticsSyncArchive.RETENTION_DAYS * 86_400_000L,
            toEpochMs = null,
            limit = 100_000,
            offset = 0
        )
        val captured = StatisticsSyncArchive.fromEvents(local, emptySet(), localClear, now)
        val merged = captured.merge(remote, now)

        // Tombstones win over imported rows; the delete also records the watermark locally.
        if (merged.clearedThrough > localClear) {
            repository.deleteEventsOlderThan(accountId, merged.clearedThrough)
        }
        for (wire in merged.events) {
            val event = wire.toDomain(accountId) ?: continue // unknown enum values are skipped
            if (event.occurredAt > merged.clearedThrough) repository.recordEvent(event)
        }
        return merged
    }
}
