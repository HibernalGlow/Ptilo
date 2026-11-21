package org.nsh07.pomodoro.ui.stats

import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.statistics.DiscoverySource

/**
 * 轻量级 UI 埋点桥接：将各页面的浏览、可视曝光、搜索、收藏、下载与画师访问事件
 * 异步/安全地转发给 `StatisticsUseCases`，并对同一批次的推荐曝光做会话级去重。
 */
object PtiloStatsTracker {
    @Volatile
    private var useCases: StatisticsUseCases? = null

    @Volatile
    var currentSource: DiscoverySource = DiscoverySource.UNKNOWN

    @Volatile
    var currentSearchQuery: String = ""

    private val seenImpressions = HashSet<String>()

    fun bind(statisticsUseCases: StatisticsUseCases) {
        useCases = statisticsUseCases
    }

    fun updateContext(source: DiscoverySource, query: String = "") {
        currentSource = source
        currentSearchQuery = query
    }

    fun recordImpression(illust: IllustSummaryDto, source: DiscoverySource = currentSource) {
        val uc = useCases ?: return
        if (source != DiscoverySource.RECOMMENDED && source != DiscoverySource.RANKING && source != DiscoverySource.FOLLOWING) {
            return
        }
        val key = "${uc.activeAccountId()}:${source.name}:${illust.id}"
        val shouldRecord = synchronized(seenImpressions) {
            if (seenImpressions.size > 5_000) seenImpressions.clear()
            seenImpressions.add(key)
        }
        if (shouldRecord) {
            runCatching { uc.recordRecommendImpressions(listOf(illust), source) }
        }
    }

    fun recordWorkView(illust: IllustSummaryDto, source: DiscoverySource = currentSource, durationMs: Long = 0L) {
        val uc = useCases ?: return
        val q = if (source == DiscoverySource.SEARCH || source == DiscoverySource.TAG_SEARCH) currentSearchQuery else ""
        runCatching { uc.recordWorkView(illust, source = source, queryText = q, durationMs = durationMs) }
    }

    fun recordSearch(query: String, source: DiscoverySource = DiscoverySource.SEARCH) {
        val uc = useCases ?: return
        currentSource = source
        currentSearchQuery = query
        runCatching { uc.recordSearch(query, source) }
    }

    fun recordBookmarkChange(illust: IllustSummaryDto, bookmarked: Boolean, source: DiscoverySource = currentSource) {
        val uc = useCases ?: return
        val q = if (source == DiscoverySource.SEARCH || source == DiscoverySource.TAG_SEARCH) currentSearchQuery else ""
        runCatching {
            uc.recordBookmarkChange(
                workId = illust.id,
                bookmarked = bookmarked,
                workType = illust.type,
                authorId = illust.authorId,
                authorName = illust.authorName,
                tags = illust.tags,
                source = source,
                queryText = q
            )
        }
    }

    fun recordDownloadCompleted(
        illust: IllustSummaryDto,
        fileFormat: String,
        fileBytes: Long,
        source: DiscoverySource = currentSource
    ) {
        val uc = useCases ?: return
        runCatching {
            uc.recordDownloadCompleted(
                workId = illust.id,
                workType = illust.type,
                authorId = illust.authorId,
                authorName = illust.authorName,
                tags = illust.tags,
                pageCount = illust.pageCount,
                fileFormat = fileFormat,
                fileBytes = fileBytes,
                source = source
            )
        }
    }

    fun recordArtistVisit(authorId: Long, authorName: String) {
        val uc = useCases ?: return
        runCatching { uc.recordArtistProfileVisit(authorId, authorName) }
    }

    fun recordHeartbeat(durationMs: Long) {
        val uc = useCases ?: return
        runCatching { uc.recordSessionHeartbeat(durationMs) }
    }
}
