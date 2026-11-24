package org.nsh07.pomodoro.ui.stats

import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.recall.RecallTrackingContext
import org.ptilo.core.domain.statistics.DiscoverySource

/**
 * 轻量级 UI 埋点桥接：将各页面的浏览、可视曝光、搜索、收藏、下载与画师访问事件
 * 异步/安全地转发给 `StatisticsUseCases`，并对同一批次的推荐曝光做会话级去重。
 *
 * 同时支持显式传入 [RecallTrackingContext]（携带 `sourceId` 与 `recallSessionId`），
 * 避免多工作区气泡并行时全局上下文串台。
 */
object PtiloStatsTracker {
    @Volatile
    private var useCases: StatisticsUseCases? = null

    @Volatile
    var currentSource: DiscoverySource = DiscoverySource.UNKNOWN

    @Volatile
    var currentSearchQuery: String = ""

    private val seenImpressions = HashSet<String>()
    val sessionViewCount = kotlinx.coroutines.flow.MutableStateFlow(0)
    val sessionBookmarkCount = kotlinx.coroutines.flow.MutableStateFlow(0)

    fun bind(statisticsUseCases: StatisticsUseCases) {
        useCases = statisticsUseCases
    }

    fun updateContext(source: DiscoverySource, query: String = "") {
        currentSource = source
        currentSearchQuery = query
    }

    fun recordImpression(
        illust: IllustSummaryDto,
        source: DiscoverySource = currentSource,
        tracking: RecallTrackingContext? = null
    ) {
        val uc = useCases ?: return
        val effectiveSource = tracking?.discoverySource ?: source
        if (effectiveSource != DiscoverySource.RECOMMENDED &&
            effectiveSource != DiscoverySource.RANKING &&
            effectiveSource != DiscoverySource.FOLLOWING &&
            effectiveSource != DiscoverySource.QUICK_REVIEW
        ) {
            return
        }
        val key = listOf(uc.activeAccountId(), effectiveSource.name, tracking?.sourceId.orEmpty(),
            tracking?.recallSessionId.orEmpty(), illust.id).joinToString(":")
        val shouldRecord = synchronized(seenImpressions) {
            if (seenImpressions.size > 5_000) seenImpressions.clear()
            seenImpressions.add(key)
        }
        if (shouldRecord) {
            runCatching {
                uc.recordRecommendImpressions(
                    works = listOf(illust),
                    source = effectiveSource,
                    sourceId = tracking?.sourceId.orEmpty(),
                    recallSessionId = tracking?.recallSessionId.orEmpty()
                )
            }
        }
    }

    fun recordWorkView(
        illust: IllustSummaryDto,
        source: DiscoverySource = currentSource,
        durationMs: Long = 0L,
        tracking: RecallTrackingContext? = null
    ) {
        sessionViewCount.value = sessionViewCount.value + 1
        val uc = useCases ?: return
        val effectiveSource = tracking?.discoverySource ?: source
        val q = tracking?.queryText?.takeIf { it.isNotBlank() }
            ?: if (effectiveSource == DiscoverySource.SEARCH || effectiveSource == DiscoverySource.TAG_SEARCH) currentSearchQuery else ""
        runCatching {
            uc.recordWorkView(
                work = illust,
                source = effectiveSource,
                queryText = q,
                durationMs = durationMs,
                sourceId = tracking?.sourceId.orEmpty(),
                recallSessionId = tracking?.recallSessionId.orEmpty()
            )
        }
    }

    fun recordSearch(
        query: String,
        source: DiscoverySource = DiscoverySource.SEARCH,
        tracking: RecallTrackingContext? = null
    ) {
        val uc = useCases ?: return
        val effectiveSource = tracking?.discoverySource ?: source
        if (tracking == null) {
            currentSource = effectiveSource
            currentSearchQuery = query
        }
        runCatching {
            uc.recordSearch(
                query = query,
                source = effectiveSource,
                sourceId = tracking?.sourceId.orEmpty(),
                recallSessionId = tracking?.recallSessionId.orEmpty()
            )
        }
    }

    fun recordBookmarkChange(
        illust: IllustSummaryDto,
        bookmarked: Boolean,
        source: DiscoverySource = currentSource,
        tracking: RecallTrackingContext? = null
    ) {
        if (bookmarked) sessionBookmarkCount.value = sessionBookmarkCount.value + 1
        val uc = useCases ?: return
        val effectiveSource = tracking?.discoverySource ?: source
        val q = tracking?.queryText?.takeIf { it.isNotBlank() }
            ?: if (effectiveSource == DiscoverySource.SEARCH || effectiveSource == DiscoverySource.TAG_SEARCH) currentSearchQuery else ""
        runCatching {
            uc.recordBookmarkChange(
                workId = illust.id,
                bookmarked = bookmarked,
                workType = illust.type,
                authorId = illust.authorId,
                authorName = illust.authorName,
                tags = illust.tags,
                source = effectiveSource,
                queryText = q,
                sourceId = tracking?.sourceId.orEmpty(),
                recallSessionId = tracking?.recallSessionId.orEmpty()
            )
        }
    }

    fun recordDownloadCompleted(
        illust: IllustSummaryDto,
        fileFormat: String,
        fileBytes: Long,
        source: DiscoverySource = currentSource,
        tracking: RecallTrackingContext? = null
    ) {
        val uc = useCases ?: return
        val effectiveSource = tracking?.discoverySource ?: source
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
                source = effectiveSource,
                sourceId = tracking?.sourceId.orEmpty(),
                recallSessionId = tracking?.recallSessionId.orEmpty()
            )
        }
    }

    fun recordArtistVisit(
        authorId: Long,
        authorName: String,
        tracking: RecallTrackingContext? = null
    ) {
        val uc = useCases ?: return
        runCatching {
            uc.recordArtistProfileVisit(
                authorId = authorId,
                authorName = authorName,
                source = tracking?.discoverySource ?: DiscoverySource.ARTIST_PROFILE,
                sourceId = tracking?.sourceId.orEmpty(),
                recallSessionId = tracking?.recallSessionId.orEmpty()
            )
        }
    }

    fun recordHeartbeat(durationMs: Long) {
        val uc = useCases ?: return
        runCatching { uc.recordSessionHeartbeat(durationMs) }
    }
}
