package org.ptilo.core.application.statistics

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallTrackingContext
import org.ptilo.core.domain.statistics.BehaviorEvent
import org.ptilo.core.domain.statistics.BehaviorEventType
import org.ptilo.core.domain.statistics.DiscoverySource
import org.ptilo.core.domain.statistics.StatisticsRange
import org.ptilo.core.domain.statistics.StatisticsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class InMemoryStatisticsRepository : StatisticsRepository {
    val events = mutableListOf<BehaviorEvent>()
    private val clearMarks = mutableMapOf<Long, Long>()

    override fun recordEvent(event: BehaviorEvent) {
        if (events.none { it.eventId == event.eventId }) events.add(event)
    }

    override fun recordEvents(events: List<BehaviorEvent>) {
        events.forEach(::recordEvent)
    }

    override fun listEvents(
        accountId: Long,
        fromEpochMs: Long?,
        toEpochMs: Long?,
        limit: Int,
        offset: Int
    ): List<BehaviorEvent> {
        return events
            .filter { it.accountId == accountId }
            .filter { fromEpochMs == null || it.occurredAt >= fromEpochMs }
            .filter { toEpochMs == null || it.occurredAt <= toEpochMs }
            .sortedByDescending { it.occurredAt }
            .drop(offset)
            .take(limit)
    }

    override fun countEvents(accountId: Long): Int = events.count { it.accountId == accountId }

    override fun deleteEventsOlderThan(accountId: Long, cutoffEpochMs: Long): Int {
        val before = events.size
        events.removeAll { it.accountId == accountId && it.occurredAt < cutoffEpochMs }
        clearMarks[accountId] = maxOf(clearMarks[accountId] ?: 0L, cutoffEpochMs)
        return before - events.size
    }

    override fun clearEvents(accountId: Long): Int {
        val before = events.size
        events.removeAll { it.accountId == accountId }
        clearMarks[accountId] = maxOf(clearMarks[accountId] ?: 0L, System.currentTimeMillis())
        return before - events.size
    }

    override fun statisticsClearedThrough(accountId: Long): Long = clearMarks[accountId] ?: 0L
}

private class FakeAccountRepo(private var activeId: Long) : AccountRepository {
    override fun getActiveAccount(): AccountSession? = if (activeId > 0L) {
        AccountSession(activeId, "User$activeId", "u$activeId", "", "a", "r", Long.MAX_VALUE, isActive = true)
    } else null
    override fun getAllAccounts(): List<AccountSession> = listOfNotNull(getActiveAccount())
    override fun saveAndActivate(account: AccountSession) { activeId = account.userId }
    override fun switchAccount(userId: Long): Boolean { activeId = userId; return true }
    override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) = Unit
    override fun removeAccount(userId: Long): Boolean = true
}

class StatisticsUseCasesTest {
    @Test
    fun `backlog imports opened illustrations only for the requested account across pages`() {
        val repo = InMemoryStatisticsRepository()
        for (id in 1L..620L) repo.recordEvent(BehaviorEvent(accountId = 7, eventType = BehaviorEventType.WORK_VIEW, workId = id))
        repo.recordEvent(BehaviorEvent(accountId = 8, eventType = BehaviorEventType.WORK_VIEW, workId = 1001))
        repo.recordEvent(BehaviorEvent(accountId = 7, eventType = BehaviorEventType.WORK_VIEW, workId = 1002, workType = "novel"))
        repo.recordEvent(BehaviorEvent(accountId = 7, eventType = BehaviorEventType.RECOMMEND_IMPRESSION, workId = 1003))
        assertEquals((1L..620L).toSet(), StatisticsUseCases(repo, FakeAccountRepo(7)).openedIllustrationIds(7))
    }


    @Test
    fun `aggregates overview tags artists sources library and respects account isolation`() {
        val repo = InMemoryStatisticsRepository()
        val accounts = FakeAccountRepo(42L)
        val useCases = StatisticsUseCases(repo, accounts)
        val dayMs = 86_400_000L
        val now = 1_760_000_000_000L

        val work1 = IllustSummaryDto(
            id = 101L,
            title = "Blue Sky",
            authorId = 7L,
            authorName = "Alice",
            width = 1200,
            height = 1600,
            pageCount = 1,
            totalBookmarks = 500,
            totalViews = 5000,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("landscape", "sky"),
            previewUrl = "u1",
            type = "illust"
        )
        val work2 = work1.copy(id = 102L, authorId = 8L, authorName = "Bob", pageCount = 4, tags = listOf("sky", "manga"), type = "manga")

        repo.recordEvents(
            listOf(
                BehaviorEvent("e1", 42L, BehaviorEventType.RECOMMEND_IMPRESSION, 101L, "illust", 7L, "Alice", work1.tags, DiscoverySource.RECOMMENDED, occurredAt = now - 2 * dayMs),
                BehaviorEvent("e2", 42L, BehaviorEventType.RECOMMEND_IMPRESSION, 102L, "manga", 8L, "Bob", work2.tags, DiscoverySource.RECOMMENDED, occurredAt = now - 2 * dayMs),
                BehaviorEvent("e3", 42L, BehaviorEventType.WORK_VIEW, 101L, "illust", 7L, "Alice", work1.tags, DiscoverySource.RECOMMENDED, durationMs = 12_000L, sessionId = "s1", occurredAt = now - dayMs),
                BehaviorEvent("e4", 42L, BehaviorEventType.WORK_VIEW, 102L, "manga", 8L, "Bob", work2.tags, DiscoverySource.SEARCH, queryText = "sky", pageCount = 4, durationMs = 20_000L, sessionId = "s1", occurredAt = now),
                BehaviorEvent("e5", 42L, BehaviorEventType.SEARCH_QUERY, source = DiscoverySource.SEARCH, queryText = "sky", sessionId = "s1", occurredAt = now),
                BehaviorEvent("e6", 42L, BehaviorEventType.BOOKMARK_ADD, 101L, "illust", 7L, "Alice", work1.tags, DiscoverySource.RECOMMENDED, occurredAt = now),
                BehaviorEvent("e7", 42L, BehaviorEventType.DOWNLOAD_COMPLETED, 101L, "illust", 7L, "Alice", work1.tags, DiscoverySource.RECOMMENDED, pageCount = 1, fileFormat = "png", fileBytes = 2048L, occurredAt = now),
                // Foreign account should never leak into 42L
                BehaviorEvent("e8", 99L, BehaviorEventType.WORK_VIEW, 999L, "illust", 99L, "Other", listOf("foreign"), DiscoverySource.DIRECT, occurredAt = now)
            )
        )

        val snap = useCases.getSnapshot(range = StatisticsRange.DAYS_30, accountId = 42L, nowMs = now)
        assertEquals(2, snap.overview.totalViews)
        assertEquals(2, snap.overview.uniqueWorksViewed)
        assertEquals(1, snap.overview.totalBookmarks)
        assertEquals(1, snap.overview.totalDownloads)
        assertEquals(2048L, snap.overview.totalDownloadBytes)
        assertEquals(2, snap.overview.totalRecommendImpressions)
        assertEquals(1, snap.overview.totalSearches)
        assertEquals(3, snap.overview.activeStreakDays)

        assertEquals("sky", snap.topTagsByViews.first().tag)
        assertEquals(2, snap.topTagsByViews.first().views)
        assertEquals(1, snap.topTagsByViews.first().bookmarks)
        assertEquals(listOf("manga"), snap.unbookmarkedViewedTags.map { it.tag })

        val recSource = snap.sourceConversions.first { it.source == DiscoverySource.RECOMMENDED }
        assertEquals(2, recSource.impressions)
        assertEquals(1, recSource.opens)
        assertEquals(1, recSource.bookmarks)
        assertEquals(0.5, recSource.openRate, 0.001)

        assertEquals(1, snap.libraryStats.totalCompletedDownloads)
        assertEquals(1, snap.libraryStats.formatCounts["png"])
        assertEquals(1, snap.libraryStats.bookmarkedAndDownloaded)

        val csv = useCases.exportEventsCsv(42L)
        assertTrue(csv.contains("event_id,account_id,event_type"))
        assertTrue(!csv.contains("foreign"))

        val pruned = useCases.pruneOldEvents(retentionDays = 1, accountId = 42L, nowMs = now)
        assertTrue(pruned >= 2)
    }

    @Test
    fun `aggregates sourceId conversions while preserving recallSessionId`() {
        val repo = InMemoryStatisticsRepository()
        val accounts = FakeAccountRepo(7L)
        val useCases = StatisticsUseCases(repo, accounts)
        val now = 1_760_000_000_000L

        val work = IllustSummaryDto(
            id = 501L,
            title = "City Night",
            authorId = 9L,
            authorName = "Carol",
            width = 1000,
            height = 1400,
            pageCount = 1,
            totalBookmarks = 200,
            totalViews = 1000,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("city"),
            previewUrl = "u501"
        )

        useCases.recordRecommendImpressions(listOf(work), DiscoverySource.QUICK_REVIEW, sourceId = "search.artworks", recallSessionId = "rs-1")
        useCases.recordWorkView(work, source = DiscoverySource.QUICK_REVIEW, queryText = "city", sourceId = "search.artworks", recallSessionId = "rs-1")
        useCases.recordBookmarkChange(work.id, bookmarked = true, source = DiscoverySource.QUICK_REVIEW, sourceId = "search.artworks", recallSessionId = "rs-1")
        useCases.recordArtistProfileVisit(authorId = 9L, authorName = "Carol", source = DiscoverySource.ARTIST_RANKING, sourceId = "ranking.artists", recallSessionId = "rs-2")

        val snap = useCases.getSnapshot(range = StatisticsRange.ALL_TIME, accountId = 7L, nowMs = now + 60_000L)
        val searchStat = snap.sourceIdConversions.first { it.sourceId == "search.artworks" }
        assertEquals(1, searchStat.impressions)
        assertEquals(1, searchStat.opens)
        assertEquals(1, searchStat.bookmarks)
        val artistStat = snap.sourceIdConversions.first { it.sourceId == "ranking.artists" }
        assertEquals(1, artistStat.opens)
        assertTrue(repo.events.any { it.recallSessionId == "rs-1" && it.sourceId == "search.artworks" })
    }

    @Test
    fun `recall decisions keep the given session and never follow an account switch`() {
        val repository = InMemoryStatisticsRepository()
        val statistics = StatisticsUseCases(repository, FakeAccountRepo(7L))
        val artworkSearch = RecallTrackingContext(DiscoverySource.QUICK_REVIEW, "search.works", "art-session", "city")
        val novelRanking = RecallTrackingContext(DiscoverySource.QUICK_REVIEW, "ranking.illustrations", "novel-session")
        statistics.recordRecallDecision(7L, RecallItemKey.artwork(42L), artworkSearch, skipped = false)
        statistics.recordRecallDecision(7L, RecallItemKey.novel(42L), novelRanking, skipped = true)
        statistics.recordRecallDecision(9L, RecallItemKey.artwork(99L), artworkSearch, skipped = false)
        assertEquals(listOf(BehaviorEventType.RECALL_READ, BehaviorEventType.RECALL_SKIP), repository.events.map { it.eventType })
        assertEquals(listOf("artwork", "novel"), repository.events.map { it.workType })
        assertEquals(listOf("art-session", "novel-session"), repository.events.map { it.recallSessionId })
        assertEquals(listOf("search.works", "ranking.illustrations"), repository.events.map { it.sourceId })
        assertTrue(statistics.getSnapshot(StatisticsRange.ALL_TIME, accountId = 7L).sourceIdConversions.isEmpty())
    }

}
