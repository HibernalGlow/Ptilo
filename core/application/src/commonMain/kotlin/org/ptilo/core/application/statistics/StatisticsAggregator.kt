@file:OptIn(kotlin.time.ExperimentalTime::class)

package org.ptilo.core.application.statistics

import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.ptilo.core.domain.DownloadTask
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.statistics.ArtistPreferenceStat
import org.ptilo.core.domain.statistics.BehaviorEvent
import org.ptilo.core.domain.statistics.BehaviorEventType
import org.ptilo.core.domain.statistics.DailyActivityPoint
import org.ptilo.core.domain.statistics.DiscoverySource
import org.ptilo.core.domain.statistics.HourlyHeatmapCell
import org.ptilo.core.domain.statistics.LibraryStats
import org.ptilo.core.domain.statistics.MonthlyGrowthPoint
import org.ptilo.core.domain.statistics.OverviewStats
import org.ptilo.core.domain.statistics.SearchQueryStat
import org.ptilo.core.domain.statistics.SessionStats
import org.ptilo.core.domain.statistics.SourceConversionStat
import org.ptilo.core.domain.statistics.SourceIdConversionStat
import org.ptilo.core.domain.statistics.StatisticsRange
import org.ptilo.core.domain.statistics.StatisticsSnapshot
import org.ptilo.core.domain.statistics.TagPreferenceStat

object StatisticsAggregator {

    private const val DAY_MS = 86_400_000L

    fun aggregate(
        accountId: Long,
        allEvents: List<BehaviorEvent>,
        downloadTasks: List<DownloadTask> = emptyList(),
        range: StatisticsRange = StatisticsRange.DAYS_30,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): StatisticsSnapshot {
        val today = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(timeZone).date
        val rangeCutoffMs = range.days?.let { days ->
            val startDate = today.minus(DatePeriod(days = (days - 1).coerceAtLeast(0)))
            epochDayToStartMs(startDate.toEpochDays().toLong(), timeZone)
        }
        val scopedEvents = if (rangeCutoffMs == null) {
            allEvents
        } else {
            allEvents.filter { it.occurredAt >= rangeCutoffMs }
        }

        val overview = buildOverview(allEvents, today, timeZone)
        val dailySeries = buildDailySeries(scopedEvents, range, today, timeZone)
        val hourlyHeatmap = buildHourlyHeatmap(scopedEvents, timeZone)
        val sessionStats = buildSessionStats(scopedEvents)
        val (byViews, byBookmarks, byRate, rising, unbookmarked) = buildTagPreferences(allEvents, scopedEvents, nowMs)
        val (artistsByViews, artistsByBookmarks) = buildArtistPreferences(scopedEvents)
        val sourceConversions = buildSourceConversions(scopedEvents)
        val sourceIdConversions = buildSourceIdConversions(scopedEvents)
        val topSearches = buildTopSearches(scopedEvents)
        val libraryStats = buildLibraryStats(scopedEvents, downloadTasks, timeZone)

        return StatisticsSnapshot(
            accountId = accountId,
            range = range,
            generatedAt = nowMs,
            overview = overview,
            dailySeries = dailySeries,
            hourlyHeatmap = hourlyHeatmap,
            sessionStats = sessionStats,
            topTagsByViews = byViews,
            topTagsByBookmarks = byBookmarks,
            topTagsByRate = byRate,
            risingTags = rising,
            unbookmarkedViewedTags = unbookmarked,
            topArtistsByViews = artistsByViews,
            topArtistsByBookmarks = artistsByBookmarks,
            sourceConversions = sourceConversions,
            topSearches = topSearches,
            libraryStats = libraryStats,
            sourceIdConversions = sourceIdConversions
        )
    }

    private fun buildOverview(
        allEvents: List<BehaviorEvent>,
        today: LocalDate,
        timeZone: TimeZone
    ): OverviewStats {
        val todayEpoch = today.toEpochDays().toLong()
        val weekStartEpoch = todayEpoch - 6
        val monthStartEpoch = todayEpoch - 29

        var totalViews = 0
        var totalBookmarks = 0
        var totalUnbookmarks = 0
        var totalDownloads = 0
        var totalDownloadBytes = 0L
        var totalSearches = 0
        var totalImpressions = 0
        var todayViews = 0
        var weekViews = 0
        var monthViews = 0

        val uniqueWorks = HashSet<Long>()
        val uniqueAuthors = HashSet<Long>()
        val uniqueTags = HashSet<String>()
        val activeDays = HashSet<Long>()
        var maxEpochDay: Long? = null

        for (event in allEvents) {
            val date = Instant.fromEpochMilliseconds(event.occurredAt).toLocalDateTime(timeZone).date
            val epochDay = date.toEpochDays().toLong()
            activeDays.add(epochDay)
            if (maxEpochDay == null || epochDay > maxEpochDay) {
                maxEpochDay = epochDay
            }

            when (event.eventType) {
                BehaviorEventType.WORK_VIEW -> {
                    totalViews++
                    if (event.workId > 0L) uniqueWorks.add(event.workId)
                    if (event.authorId > 0L) uniqueAuthors.add(event.authorId)
                    event.tags.forEach { if (it.isNotBlank()) uniqueTags.add(it) }
                    if (epochDay == todayEpoch) todayViews++
                    if (epochDay >= weekStartEpoch) weekViews++
                    if (epochDay >= monthStartEpoch) monthViews++
                }
                BehaviorEventType.BOOKMARK_ADD -> totalBookmarks++
                BehaviorEventType.BOOKMARK_REMOVE -> totalUnbookmarks++
                BehaviorEventType.DOWNLOAD_COMPLETED -> {
                    totalDownloads++
                    totalDownloadBytes += event.fileBytes.coerceAtLeast(0L)
                }
                BehaviorEventType.SEARCH_QUERY -> totalSearches++
                BehaviorEventType.RECOMMEND_IMPRESSION -> totalImpressions++
                else -> Unit
            }
        }

        val streak = computeStreak(activeDays, todayEpoch)
        val lastActiveIso = maxEpochDay?.let { LocalDate.fromEpochDays(it.toInt()).toString() }

        return OverviewStats(
            totalViews = totalViews,
            uniqueWorksViewed = uniqueWorks.size,
            totalBookmarks = totalBookmarks,
            totalUnbookmarks = totalUnbookmarks,
            uniqueAuthorsViewed = uniqueAuthors.size,
            totalDownloads = totalDownloads,
            totalDownloadBytes = totalDownloadBytes,
            uniqueTagsViewed = uniqueTags.size,
            totalSearches = totalSearches,
            totalRecommendImpressions = totalImpressions,
            todayViews = todayViews,
            weekViews = weekViews,
            monthViews = monthViews,
            lastActiveDateIso = lastActiveIso,
            activeStreakDays = streak
        )
    }

    private fun computeStreak(activeDays: Set<Long>, todayEpoch: Long): Int {
        if (activeDays.isEmpty()) return 0
        var cursor = when {
            todayEpoch in activeDays -> todayEpoch
            (todayEpoch - 1) in activeDays -> todayEpoch - 1
            else -> return 0
        }
        var streak = 0
        while (cursor in activeDays) {
            streak++
            cursor--
        }
        return streak
    }

    private fun buildDailySeries(
        events: List<BehaviorEvent>,
        range: StatisticsRange,
        today: LocalDate,
        timeZone: TimeZone
    ): List<DailyActivityPoint> {
        val todayEpoch = today.toEpochDays().toLong()
        val earliestEventEpoch = events.minOfOrNull {
            Instant.fromEpochMilliseconds(it.occurredAt).toLocalDateTime(timeZone).date.toEpochDays().toLong()
        }
        val startEpoch = when (val days = range.days) {
            null -> minOf(todayEpoch - 29, earliestEventEpoch ?: (todayEpoch - 29))
            else -> todayEpoch - (days - 1).coerceAtLeast(0)
        }

        val dayBuckets = HashMap<Long, MutableDayBucket>()
        for (event in events) {
            val epochDay = Instant.fromEpochMilliseconds(event.occurredAt).toLocalDateTime(timeZone).date.toEpochDays().toLong()
            if (epochDay < startEpoch || epochDay > todayEpoch) continue
            val bucket = dayBuckets.getOrPut(epochDay) { MutableDayBucket() }
            when (event.eventType) {
                BehaviorEventType.WORK_VIEW -> {
                    bucket.views++
                    if (event.workId > 0L) bucket.uniqueWorks.add(event.workId)
                    bucket.durationMs += event.durationMs.coerceAtLeast(0L)
                }
                BehaviorEventType.BOOKMARK_ADD -> bucket.bookmarks++
                BehaviorEventType.DOWNLOAD_COMPLETED -> bucket.downloads++
                BehaviorEventType.SEARCH_QUERY -> bucket.searches++
                BehaviorEventType.RECOMMEND_IMPRESSION -> bucket.impressions++
                BehaviorEventType.SESSION_HEARTBEAT -> bucket.durationMs += event.durationMs.coerceAtLeast(0L)
                else -> Unit
            }
        }

        val result = ArrayList<DailyActivityPoint>((todayEpoch - startEpoch + 1).toInt().coerceAtLeast(1))
        var day = startEpoch
        while (day <= todayEpoch) {
            val date = LocalDate.fromEpochDays(day.toInt())
            val bucket = dayBuckets[day]
            result.add(
                DailyActivityPoint(
                    dateIso = date.toString(),
                    epochDay = day,
                    views = bucket?.views ?: 0,
                    uniqueWorks = bucket?.uniqueWorks?.size ?: 0,
                    bookmarks = bucket?.bookmarks ?: 0,
                    downloads = bucket?.downloads ?: 0,
                    searches = bucket?.searches ?: 0,
                    impressions = bucket?.impressions ?: 0,
                    activeMinutes = ((bucket?.durationMs ?: 0L) / 60_000L).toInt()
                )
            )
            day++
        }
        return result
    }

    private fun buildHourlyHeatmap(
        events: List<BehaviorEvent>,
        timeZone: TimeZone
    ): List<HourlyHeatmapCell> {
        val counts = Array(7) { IntArray(24) }
        for (event in events) {
            if (event.eventType != BehaviorEventType.WORK_VIEW &&
                event.eventType != BehaviorEventType.SEARCH_QUERY &&
                event.eventType != BehaviorEventType.BOOKMARK_ADD &&
                event.eventType != BehaviorEventType.DOWNLOAD_COMPLETED
            ) continue
            val dt = Instant.fromEpochMilliseconds(event.occurredAt).toLocalDateTime(timeZone)
            val dowIndex = dt.dayOfWeek.ordinal // 0=Mon .. 6=Sun
            val hour = dt.hour.coerceIn(0, 23)
            counts[dowIndex][hour]++
        }
        val cells = ArrayList<HourlyHeatmapCell>(7 * 24)
        for (dow in 0 until 7) {
            for (hour in 0 until 24) {
                cells.add(HourlyHeatmapCell(dayOfWeek = dow + 1, hour = hour, count = counts[dow][hour]))
            }
        }
        return cells
    }

    private fun buildSessionStats(events: List<BehaviorEvent>): SessionStats {
        val viewAndHeartbeat = events.filter {
            it.eventType == BehaviorEventType.WORK_VIEW || it.eventType == BehaviorEventType.SESSION_HEARTBEAT
        }.sortedBy { it.occurredAt }

        if (viewAndHeartbeat.isEmpty()) return SessionStats()

        val sessions = HashMap<String, MutableList<BehaviorEvent>>()
        var syntheticIndex = 0
        var lastTimestamp = -1L
        val sessionGapMs = 30 * 60_000L

        for (event in viewAndHeartbeat) {
            val key = if (event.sessionId.isNotBlank()) {
                event.sessionId
            } else {
                if (lastTimestamp >= 0 && event.occurredAt - lastTimestamp > sessionGapMs) {
                    syntheticIndex++
                }
                lastTimestamp = event.occurredAt
                "__gap_$syntheticIndex"
            }
            sessions.getOrPut(key) { mutableListOf() }.add(event)
        }

        var singlePage = 0
        var multiPage = 0
        var manga = 0
        var ugoira = 0
        var novel = 0
        var totalViews = 0
        var totalDurationMs = 0L

        for (group in sessions.values) {
            val viewsInSession = group.count { it.eventType == BehaviorEventType.WORK_VIEW }
            totalViews += viewsInSession
            val explicitDuration = group.sumOf { it.durationMs.coerceAtLeast(0L) }
            val spanDuration = if (group.size >= 2) {
                (group.last().occurredAt - group.first().occurredAt).coerceIn(0L, 4 * 3_600_000L)
            } else {
                0L
            }
            totalDurationMs += maxOf(explicitDuration, spanDuration)

            for (ev in group) {
                if (ev.eventType != BehaviorEventType.WORK_VIEW) continue
                when {
                    ev.workType.equals("novel", ignoreCase = true) -> novel++
                    ev.workType.equals("ugoira", ignoreCase = true) -> ugoira++
                    ev.workType.equals("manga", ignoreCase = true) -> manga++
                    ev.pageCount > 1 -> multiPage++
                    else -> singlePage++
                }
            }
        }

        val sessionCount = sessions.size.coerceAtLeast(1)
        return SessionStats(
            totalSessions = sessions.size,
            avgWorksPerSession = totalViews.toDouble() / sessionCount,
            avgDurationMs = totalDurationMs / sessionCount,
            singlePageViews = singlePage,
            multiPageViews = multiPage,
            mangaViews = manga,
            ugoiraViews = ugoira,
            novelViews = novel
        )
    }

    private data class TagBundle(
        val byViews: List<TagPreferenceStat>,
        val byBookmarks: List<TagPreferenceStat>,
        val byRate: List<TagPreferenceStat>,
        val rising: List<TagPreferenceStat>,
        val unbookmarked: List<TagPreferenceStat>
    )

    private fun buildTagPreferences(
        allEvents: List<BehaviorEvent>,
        scopedEvents: List<BehaviorEvent>,
        nowMs: Long
    ): TagBundle {
        val recentCutoff = nowMs - 30 * DAY_MS
        val prevCutoff = nowMs - 60 * DAY_MS
        val recentCounts = HashMap<String, Int>()
        val prevCounts = HashMap<String, Int>()
        for (ev in allEvents) {
            if (ev.eventType != BehaviorEventType.WORK_VIEW) continue
            for (tag in ev.tags) {
                val clean = tag.trim()
                if (clean.isEmpty()) continue
                when {
                    ev.occurredAt >= recentCutoff -> recentCounts[clean] = (recentCounts[clean] ?: 0) + 1
                    ev.occurredAt >= prevCutoff -> prevCounts[clean] = (prevCounts[clean] ?: 0) + 1
                }
            }
        }

        val map = HashMap<String, MutableTagCount>()
        for (ev in scopedEvents) {
            for (raw in ev.tags) {
                val tag = raw.trim()
                if (tag.isEmpty()) continue
                val acc = map.getOrPut(tag) { MutableTagCount() }
                when (ev.eventType) {
                    BehaviorEventType.WORK_VIEW -> acc.views++
                    BehaviorEventType.BOOKMARK_ADD -> acc.bookmarks++
                    BehaviorEventType.DOWNLOAD_COMPLETED -> acc.downloads++
                    else -> Unit
                }
            }
        }

        val stats = map.entries.map { (tag, acc) ->
            val rate = if (acc.views > 0) acc.bookmarks.toDouble() / acc.views else 0.0
            val delta = (recentCounts[tag] ?: 0) - (prevCounts[tag] ?: 0)
            TagPreferenceStat(
                tag = tag,
                views = acc.views,
                bookmarks = acc.bookmarks,
                downloads = acc.downloads,
                bookmarkRate = rate,
                recentDelta = delta
            )
        }

        return TagBundle(
            byViews = stats.filter { it.views > 0 }.sortedByDescending { it.views }.take(20),
            byBookmarks = stats.filter { it.bookmarks > 0 }.sortedByDescending { it.bookmarks }.take(20),
            byRate = stats.filter { it.views >= 3 && it.bookmarks > 0 }.sortedByDescending { it.bookmarkRate }.take(20),
            rising = stats.filter { it.recentDelta > 0 }.sortedByDescending { it.recentDelta }.take(20),
            unbookmarked = stats.filter { it.views > 0 && it.bookmarks == 0 }.sortedByDescending { it.views }.take(20)
        )
    }

    private fun buildArtistPreferences(
        scopedEvents: List<BehaviorEvent>
    ): Pair<List<ArtistPreferenceStat>, List<ArtistPreferenceStat>> {
        val map = HashMap<Long, MutableArtistCount>()
        for (ev in scopedEvents) {
            if (ev.authorId <= 0L) continue
            val acc = map.getOrPut(ev.authorId) { MutableArtistCount(ev.authorName) }
            if (acc.name.isBlank() && ev.authorName.isNotBlank()) acc.name = ev.authorName
            when (ev.eventType) {
                BehaviorEventType.WORK_VIEW -> acc.views++
                BehaviorEventType.BOOKMARK_ADD -> acc.bookmarks++
                BehaviorEventType.DOWNLOAD_COMPLETED -> acc.downloads++
                BehaviorEventType.ARTIST_PROFILE_VISIT -> acc.profileVisits++
                else -> Unit
            }
        }
        val list = map.entries.map { (id, acc) ->
            ArtistPreferenceStat(
                authorId = id,
                authorName = acc.name.ifBlank { "画师 #$id" },
                views = acc.views,
                bookmarks = acc.bookmarks,
                downloads = acc.downloads,
                bookmarkRate = if (acc.views > 0) acc.bookmarks.toDouble() / acc.views else 0.0,
                profileVisits = acc.profileVisits
            )
        }
        return list.filter { it.views > 0 }.sortedByDescending { it.views }.take(20) to
            list.filter { it.bookmarks > 0 }.sortedByDescending { it.bookmarks }.take(20)
    }

    private fun buildSourceConversions(scopedEvents: List<BehaviorEvent>): List<SourceConversionStat> {
        val map = HashMap<DiscoverySource, MutableSourceCount>()
        for (ev in scopedEvents) {
            val acc = map.getOrPut(ev.source) { MutableSourceCount() }
            when (ev.eventType) {
                BehaviorEventType.RECOMMEND_IMPRESSION -> acc.impressions++
                BehaviorEventType.WORK_VIEW -> acc.opens++
                BehaviorEventType.BOOKMARK_ADD -> acc.bookmarks++
                BehaviorEventType.DOWNLOAD_COMPLETED -> acc.downloads++
                else -> Unit
            }
        }
        return map.entries.map { (source, acc) ->
            val denomOpen = if (acc.impressions > 0) acc.impressions else acc.opens
            SourceConversionStat(
                source = source,
                impressions = acc.impressions,
                opens = acc.opens,
                bookmarks = acc.bookmarks,
                downloads = acc.downloads,
                openRate = if (denomOpen > 0 && acc.impressions > 0) acc.opens.toDouble() / acc.impressions else 0.0,
                bookmarkRate = if (acc.opens > 0) acc.bookmarks.toDouble() / acc.opens else 0.0
            )
        }.sortedByDescending { it.opens + it.impressions }
    }

    private fun buildSourceIdConversions(scopedEvents: List<BehaviorEvent>): List<SourceIdConversionStat> {
        val map = HashMap<String, MutableSourceCount>()
        for (ev in scopedEvents) {
            val sid = ev.sourceId.trim()
            if (sid.isEmpty()) continue
            if (ev.eventType == BehaviorEventType.RECALL_READ || ev.eventType == BehaviorEventType.RECALL_SKIP) continue
            val acc = map.getOrPut(sid) { MutableSourceCount() }
            when (ev.eventType) {
                BehaviorEventType.RECOMMEND_IMPRESSION -> acc.impressions++
                BehaviorEventType.WORK_VIEW, BehaviorEventType.ARTIST_PROFILE_VISIT -> acc.opens++
                BehaviorEventType.BOOKMARK_ADD -> acc.bookmarks++
                BehaviorEventType.DOWNLOAD_COMPLETED -> acc.downloads++
                else -> Unit
            }
        }
        return map.entries.map { (sourceId, acc) ->
            val denomOpen = if (acc.impressions > 0) acc.impressions else acc.opens
            SourceIdConversionStat(
                sourceId = sourceId,
                impressions = acc.impressions,
                opens = acc.opens,
                bookmarks = acc.bookmarks,
                downloads = acc.downloads,
                openRate = if (denomOpen > 0 && acc.impressions > 0) acc.opens.toDouble() / acc.impressions else 0.0,
                bookmarkRate = if (acc.opens > 0) acc.bookmarks.toDouble() / acc.opens else 0.0
            )
        }.sortedByDescending { it.opens + it.impressions }
    }

    private fun buildTopSearches(scopedEvents: List<BehaviorEvent>): List<SearchQueryStat> {
        val searchCounts = HashMap<String, Int>()
        val openCounts = HashMap<String, Int>()
        val bookmarkCounts = HashMap<String, Int>()

        for (ev in scopedEvents) {
            val q = ev.queryText.trim()
            if (q.isEmpty()) continue
            when (ev.eventType) {
                BehaviorEventType.SEARCH_QUERY -> searchCounts[q] = (searchCounts[q] ?: 0) + 1
                BehaviorEventType.WORK_VIEW -> if (ev.source == DiscoverySource.SEARCH || ev.source == DiscoverySource.TAG_SEARCH) {
                    openCounts[q] = (openCounts[q] ?: 0) + 1
                }
                BehaviorEventType.BOOKMARK_ADD -> if (ev.source == DiscoverySource.SEARCH || ev.source == DiscoverySource.TAG_SEARCH) {
                    bookmarkCounts[q] = (bookmarkCounts[q] ?: 0) + 1
                }
                else -> Unit
            }
        }

        return searchCounts.entries.map { (query, count) ->
            val opens = openCounts[query] ?: 0
            SearchQueryStat(
                query = query,
                searchCount = count,
                opens = opens,
                bookmarks = bookmarkCounts[query] ?: 0,
                openRate = if (count > 0) opens.toDouble() / count else 0.0
            )
        }.sortedByDescending { it.searchCount }.take(20)
    }

    private fun buildLibraryStats(
        scopedEvents: List<BehaviorEvent>,
        downloadTasks: List<DownloadTask>,
        timeZone: TimeZone
    ): LibraryStats {
        val downloadEvents = scopedEvents.filter { it.eventType == BehaviorEventType.DOWNLOAD_COMPLETED }
        val formatCounts = HashMap<String, Int>()
        var totalBytes = 0L
        var singlePage = 0
        var multiPage = 0
        var manga = 0

        val bookmarkedWorks = scopedEvents
            .filter { it.eventType == BehaviorEventType.BOOKMARK_ADD && it.workId > 0L }
            .mapTo(HashSet()) { it.workId }
        val unbookmarkedCount = scopedEvents.count { it.eventType == BehaviorEventType.BOOKMARK_REMOVE }
        val downloadedWorks = HashSet<Long>()

        val monthlyBookmarks = HashMap<String, Int>()
        val monthlyDownloads = HashMap<String, Int>()
        val monthlyBytes = HashMap<String, Long>()

        for (ev in scopedEvents) {
            val dt = Instant.fromEpochMilliseconds(ev.occurredAt).toLocalDateTime(timeZone)
            val ym = "${dt.year}-${dt.monthNumber.toString().padStart(2, '0')}"
            when (ev.eventType) {
                BehaviorEventType.BOOKMARK_ADD -> monthlyBookmarks[ym] = (monthlyBookmarks[ym] ?: 0) + 1
                BehaviorEventType.DOWNLOAD_COMPLETED -> {
                    monthlyDownloads[ym] = (monthlyDownloads[ym] ?: 0) + 1
                    monthlyBytes[ym] = (monthlyBytes[ym] ?: 0L) + ev.fileBytes.coerceAtLeast(0L)
                }
                else -> Unit
            }
        }

        if (downloadEvents.isNotEmpty()) {
            for (ev in downloadEvents) {
                if (ev.workId > 0L) downloadedWorks.add(ev.workId)
                totalBytes += ev.fileBytes.coerceAtLeast(0L)
                val fmt = ev.fileFormat.lowercase().ifBlank { "unknown" }
                formatCounts[fmt] = (formatCounts[fmt] ?: 0) + 1
                when {
                    ev.workType.equals("manga", ignoreCase = true) -> manga++
                    ev.pageCount > 1 -> multiPage++
                    else -> singlePage++
                }
            }
        } else {
            val completed = downloadTasks.filter { it.state == DownloadTaskState.COMPLETED }
            for (t in completed) {
                downloadedWorks.add(t.workId)
                totalBytes += t.totalBytes.coerceAtLeast(t.downloadedBytes).coerceAtLeast(0L)
                val fmt = t.format.lowercase().ifBlank { "unknown" }
                formatCounts[fmt] = (formatCounts[fmt] ?: 0) + 1
                if (t.workType.equals("manga", ignoreCase = true)) manga++ else singlePage++
            }
        }

        val allMonths = (monthlyBookmarks.keys + monthlyDownloads.keys).toSortedSet()
        val monthlyGrowth = allMonths.map { ym ->
            MonthlyGrowthPoint(
                yearMonth = ym,
                newBookmarks = monthlyBookmarks[ym] ?: 0,
                newDownloads = monthlyDownloads[ym] ?: 0,
                addedBytes = monthlyBytes[ym] ?: 0L
            )
        }

        val bookmarkedAndDownloaded = downloadedWorks.count { it in bookmarkedWorks }
        val completedCount = if (downloadEvents.isNotEmpty()) downloadEvents.size else {
            downloadTasks.count { it.state == DownloadTaskState.COMPLETED }
        }

        return LibraryStats(
            totalCompletedDownloads = completedCount,
            totalDownloadBytes = totalBytes,
            formatCounts = formatCounts,
            singlePageDownloads = singlePage,
            multiPageDownloads = multiPage,
            mangaDownloads = manga,
            bookmarkedAndDownloaded = bookmarkedAndDownloaded,
            unbookmarkedCount = unbookmarkedCount,
            monthlyGrowth = monthlyGrowth
        )
    }

    private fun epochDayToStartMs(epochDay: Long, timeZone: TimeZone): Long {
        val date = LocalDate.fromEpochDays(epochDay.toInt())
        val next = date.plus(DatePeriod(days = 0))
        // Approximate midnight in local timezone safely using epochDay * DAY_MS adjusted if needed
        return next.toEpochDays().toLong() * DAY_MS
    }

    private class MutableDayBucket {
        var views = 0
        val uniqueWorks = HashSet<Long>()
        var bookmarks = 0
        var downloads = 0
        var searches = 0
        var impressions = 0
        var durationMs = 0L
    }

    private class MutableTagCount {
        var views = 0
        var bookmarks = 0
        var downloads = 0
    }

    private class MutableArtistCount(var name: String) {
        var views = 0
        var bookmarks = 0
        var downloads = 0
        var profileVisits = 0
    }

    private class MutableSourceCount {
        var impressions = 0
        var opens = 0
        var bookmarks = 0
        var downloads = 0
    }
}
