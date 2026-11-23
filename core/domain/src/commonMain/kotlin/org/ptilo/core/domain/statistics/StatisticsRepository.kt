package org.ptilo.core.domain.statistics

interface StatisticsRepository {
    fun recordEvent(event: BehaviorEvent)
    fun recordEvents(events: List<BehaviorEvent>)
    fun listEvents(
        accountId: Long,
        fromEpochMs: Long? = null,
        toEpochMs: Long? = null,
        limit: Int = 10_000,
        offset: Int = 0
    ): List<BehaviorEvent>
    fun countEvents(accountId: Long): Int
    fun deleteEventsOlderThan(accountId: Long, cutoffEpochMs: Long): Int
    fun clearEvents(accountId: Long): Int

    /** Watermark raised by clear/prune; events at or before it are excluded from the cloud mirror. */
    fun statisticsClearedThrough(accountId: Long): Long
}
