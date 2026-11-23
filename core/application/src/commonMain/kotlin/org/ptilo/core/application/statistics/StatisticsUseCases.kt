package org.ptilo.core.application.statistics

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.randomUuidString
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallTrackingContext
import org.ptilo.core.domain.statistics.BehaviorEvent
import org.ptilo.core.domain.statistics.BehaviorEventType
import org.ptilo.core.domain.statistics.DiscoverySource
import org.ptilo.core.domain.statistics.StatisticsRange
import org.ptilo.core.domain.statistics.StatisticsRepository
import org.ptilo.core.domain.statistics.StatisticsSnapshot

class StatisticsUseCases(
    private val statisticsRepository: StatisticsRepository,
    private val accountRepository: AccountRepository,
    private val taskRepository: TaskRepository? = null
) {
    private val sessionId: String = randomUuidString()
    private val exportJson = Json { prettyPrint = true; encodeDefaults = true }

    fun activeAccountId(): Long = accountRepository.getActiveAccount()?.userId ?: 0L

    /** Legacy work opens are evidence for the cover only, never the rest of a multipage work. */
    fun openedIllustrationIds(accountId: Long): Set<Long> = buildSet {
        var offset = 0
        val cutoff = currentTimeMillis()
        do {
            val page = statisticsRepository.listEvents(accountId, toEpochMs = cutoff, limit = 512, offset = offset)
            page.filter { it.eventType == BehaviorEventType.WORK_VIEW && it.workType != "novel" && it.workId > 0 }
                .forEach { add(it.workId) }
            offset += page.size
        } while (page.size == 512)
    }

    fun recordWorkView(
        work: IllustSummaryDto,
        source: DiscoverySource = DiscoverySource.UNKNOWN,
        queryText: String = "",
        durationMs: Long = 0L,
        sourceId: String = "",
        recallSessionId: String = ""
    ) {
        statisticsRepository.recordEvent(
            BehaviorEvent(
                accountId = activeAccountId(),
                eventType = BehaviorEventType.WORK_VIEW,
                workId = work.id,
                workType = work.type,
                authorId = work.authorId,
                authorName = work.authorName,
                tags = work.tags,
                source = source,
                queryText = queryText,
                pageCount = work.pageCount,
                durationMs = durationMs,
                isR18 = work.isR18,
                isAi = work.isAi,
                sessionId = sessionId,
                sourceId = sourceId,
                recallSessionId = recallSessionId
            )
        )
    }

    fun recordRecommendImpressions(
        works: List<IllustSummaryDto>,
        source: DiscoverySource = DiscoverySource.RECOMMENDED,
        sourceId: String = "",
        recallSessionId: String = ""
    ) {
        if (works.isEmpty()) return
        val accountId = activeAccountId()
        val now = currentTimeMillis()
        statisticsRepository.recordEvents(
            works.map { work ->
                BehaviorEvent(
                    accountId = accountId,
                    eventType = BehaviorEventType.RECOMMEND_IMPRESSION,
                    workId = work.id,
                    workType = work.type,
                    authorId = work.authorId,
                    authorName = work.authorName,
                    tags = work.tags,
                    source = source,
                    pageCount = work.pageCount,
                    isR18 = work.isR18,
                    isAi = work.isAi,
                    sessionId = sessionId,
                    occurredAt = now,
                    sourceId = sourceId,
                    recallSessionId = recallSessionId
                )
            }
        )
    }

    fun recordSearch(
        query: String,
        source: DiscoverySource = DiscoverySource.SEARCH,
        sourceId: String = "",
        recallSessionId: String = ""
    ) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        statisticsRepository.recordEvent(
            BehaviorEvent(
                accountId = activeAccountId(),
                eventType = BehaviorEventType.SEARCH_QUERY,
                source = source,
                queryText = clean,
                sessionId = sessionId,
                sourceId = sourceId,
                recallSessionId = recallSessionId
            )
        )
    }

    fun recordBookmarkChange(
        workId: Long,
        bookmarked: Boolean,
        workType: String = "illust",
        authorId: Long = 0L,
        authorName: String = "",
        tags: List<String> = emptyList(),
        source: DiscoverySource = DiscoverySource.UNKNOWN,
        queryText: String = "",
        sourceId: String = "",
        recallSessionId: String = ""
    ) {
        statisticsRepository.recordEvent(
            BehaviorEvent(
                accountId = activeAccountId(),
                eventType = if (bookmarked) BehaviorEventType.BOOKMARK_ADD else BehaviorEventType.BOOKMARK_REMOVE,
                workId = workId,
                workType = workType,
                authorId = authorId,
                authorName = authorName,
                tags = tags,
                source = source,
                queryText = queryText,
                sessionId = sessionId,
                sourceId = sourceId,
                recallSessionId = recallSessionId
            )
        )
    }

    fun recordDownloadCompleted(
        workId: Long,
        workType: String = "illust",
        authorId: Long = 0L,
        authorName: String = "",
        tags: List<String> = emptyList(),
        pageCount: Int = 1,
        fileFormat: String = "",
        fileBytes: Long = 0L,
        source: DiscoverySource = DiscoverySource.UNKNOWN,
        sourceId: String = "",
        recallSessionId: String = ""
    ) {
        statisticsRepository.recordEvent(
            BehaviorEvent(
                accountId = activeAccountId(),
                eventType = BehaviorEventType.DOWNLOAD_COMPLETED,
                workId = workId,
                workType = workType,
                authorId = authorId,
                authorName = authorName,
                tags = tags,
                source = source,
                pageCount = pageCount,
                fileFormat = fileFormat,
                fileBytes = fileBytes,
                sessionId = sessionId,
                sourceId = sourceId,
                recallSessionId = recallSessionId
            )
        )
    }

    fun recordFollowChange(authorId: Long, authorName: String = "", followed: Boolean) {
        statisticsRepository.recordEvent(
            BehaviorEvent(
                accountId = activeAccountId(),
                eventType = if (followed) BehaviorEventType.FOLLOW_USER else BehaviorEventType.UNFOLLOW_USER,
                authorId = authorId,
                authorName = authorName,
                sessionId = sessionId
            )
        )
    }

    fun recordArtistProfileVisit(
        authorId: Long,
        authorName: String = "",
        source: DiscoverySource = DiscoverySource.ARTIST_PROFILE,
        sourceId: String = "",
        recallSessionId: String = ""
    ) {
        statisticsRepository.recordEvent(
            BehaviorEvent(
                accountId = activeAccountId(),
                eventType = BehaviorEventType.ARTIST_PROFILE_VISIT,
                authorId = authorId,
                authorName = authorName,
                source = source,
                sessionId = sessionId,
                sourceId = sourceId,
                recallSessionId = recallSessionId
            )
        )
    }

    fun recordRecallDecision(
        accountId: Long?,
        key: RecallItemKey,
        tracking: RecallTrackingContext,
        skipped: Boolean
    ) {
        if (activeAccountId() != (accountId ?: 0L)) return
        statisticsRepository.recordEvent(
            BehaviorEvent(
                accountId = accountId ?: 0L,
                eventType = if (skipped) BehaviorEventType.RECALL_SKIP else BehaviorEventType.RECALL_READ,
                workId = key.contentId.toLongOrNull() ?: 0L,
                workType = key.contentType,
                source = tracking.discoverySource,
                queryText = tracking.queryText,
                sessionId = sessionId,
                sourceId = tracking.sourceId,
                recallSessionId = tracking.recallSessionId
            )
        )
    }

    fun recordSessionHeartbeat(durationMs: Long) {
        if (durationMs <= 0L) return
        statisticsRepository.recordEvent(
            BehaviorEvent(
                accountId = activeAccountId(),
                eventType = BehaviorEventType.SESSION_HEARTBEAT,
                durationMs = durationMs,
                sessionId = sessionId
            )
        )
    }

    fun getSnapshot(
        range: StatisticsRange = StatisticsRange.DAYS_30,
        accountId: Long = activeAccountId(),
        nowMs: Long = currentTimeMillis()
    ): StatisticsSnapshot {
        val events = statisticsRepository.listEvents(accountId = accountId, limit = 50_000)
        val tasks = taskRepository?.listTasks(limit = 5_000, offset = 0).orEmpty()
        return StatisticsAggregator.aggregate(
            accountId = accountId,
            allEvents = events,
            downloadTasks = tasks,
            range = range,
            nowMs = nowMs
        )
    }

    fun exportEventsJson(accountId: Long = activeAccountId()): String {
        val events = statisticsRepository.listEvents(accountId = accountId, limit = 100_000)
        return exportJson.encodeToString(events)
    }

    fun exportEventsCsv(accountId: Long = activeAccountId()): String {
        val events = statisticsRepository.listEvents(accountId = accountId, limit = 100_000)
        return buildString {
            appendLine("event_id,account_id,event_type,work_id,work_type,author_id,author_name,tags,source,query_text,page_count,file_format,file_bytes,duration_ms,is_r18,is_ai,session_id,occurred_at")
            for (e in events) {
                append(csvCell(e.eventId)).append(',')
                append(e.accountId).append(',')
                append(csvCell(e.eventType.name)).append(',')
                append(e.workId).append(',')
                append(csvCell(e.workType)).append(',')
                append(e.authorId).append(',')
                append(csvCell(e.authorName)).append(',')
                append(csvCell(e.tags.joinToString("|"))).append(',')
                append(csvCell(e.source.name)).append(',')
                append(csvCell(e.queryText)).append(',')
                append(e.pageCount).append(',')
                append(csvCell(e.fileFormat)).append(',')
                append(e.fileBytes).append(',')
                append(e.durationMs).append(',')
                append(e.isR18).append(',')
                append(e.isAi).append(',')
                append(csvCell(e.sessionId)).append(',')
                append(e.occurredAt)
                appendLine()
            }
        }
    }

    fun pruneOldEvents(retentionDays: Int, accountId: Long = activeAccountId(), nowMs: Long = currentTimeMillis()): Int {
        if (retentionDays <= 0) return 0
        val cutoff = nowMs - retentionDays.toLong() * 86_400_000L
        return statisticsRepository.deleteEventsOlderThan(accountId, cutoff)
    }

    fun clearAllEvents(accountId: Long = activeAccountId()): Int {
        return statisticsRepository.clearEvents(accountId)
    }

    private fun csvCell(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
