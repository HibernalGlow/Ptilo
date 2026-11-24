package org.nsh07.pomodoro.ui.recall.sources

import kotlinx.coroutines.runBlocking
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.application.toRecommendationSnapshot
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import kotlin.io.path.createTempDirectory
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.nsh07.pomodoro.ui.ShaftDiscoverSubChannel
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceException
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.recall.RecallRegistry
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.MarkedNovel
import org.ptilo.core.domain.NovelMarker
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.WatchLaterEntry
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallCursor
import org.ptilo.core.domain.recall.RecallReadScope
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.PresetCollectionRepository
import org.ptilo.core.domain.PresetRankQuery
import org.ptilo.core.domain.PresetRankRow
import org.ptilo.core.domain.CollectedPresetWork
import org.ptilo.core.domain.PresetCollectionRevision
import org.ptilo.core.domain.PresetCollectionRun
import org.ptilo.core.domain.PresetCollectionMode
import org.ptilo.core.domain.PresetRunStatus
import org.ptilo.core.domain.PresetWatermark
import org.ptilo.core.domain.PresetWorkUpdate
import org.ptilo.core.domain.PresetRankTotals
import org.ptilo.core.domain.PresetWorkSample
import org.ptilo.core.domain.PresetRankInsights
import org.ptilo.core.domain.PresetRankOverlap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class StubAccountRepo : AccountRepository {
    override fun getActiveAccount() = AccountSession(1L, "Tester", "tester", "", "a", "r", Long.MAX_VALUE, isActive = true)
    override fun getAllAccounts() = listOf(getActiveAccount())
    override fun saveAndActivate(account: AccountSession) = Unit
    override fun switchAccount(userId: Long) = true
    override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) = Unit
    override fun removeAccount(userId: Long) = true
}

private class StubSettingsRepo : SettingsRepository {
    override fun load() = PtiloSettings()
    override fun save(settings: PtiloSettings) = Unit
}

private class StubHistoryRepo : HistoryRepository {
    override fun recordVisit(entry: BrowseHistoryEntry) = Unit
    override fun listRecent(limit: Int) = emptyList<BrowseHistoryEntry>()
    override fun clearAll() = Unit
}

private class StubPixivGateway : PixivGateway {
    val newWorkRequests = mutableListOf<Pair<String, String?>>()

    private fun illust(id: Long) = PixivIllust(
        id = id, title = "Art #$id", caption = "",
        user = PixivUser(10L + id, "Artist $id", "a$id", "avatar-$id"),
        previewUrl = "p-$id", largeUrl = "l-$id",
        width = 800, height = 1000, pageCount = 1, totalBookmarks = 100, totalViews = 1000,
        isBookmarked = false, tags = emptyList()
    )
    override suspend fun getNewIllusts(settings: PtiloSettings, contentType: String, cursor: String?): PagedItems<PixivIllust> {
        newWorkRequests.add(contentType to cursor)
        return if (cursor == null) PagedItems(listOf(illust(501L)), "https://app-api.pixiv.net/v1/illust/new?offset=1")
        else PagedItems(listOf(illust(502L)), null)
    }

    override suspend fun getNovelMarkers(settings: PtiloSettings, cursor: String?) = PagedItems(
        listOf(
            MarkedNovel(PixivNovel(id = 11L), NovelMarker(11L, page = 2)),
            MarkedNovel(PixivNovel(id = 12L), NovelMarker(12L, page = 0, isCancelled = true))
        )
    )

    override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?) = PagedItems(emptyList<PixivIllust>(), null)
    override suspend fun getWalkthroughIllusts(settings: PtiloSettings) = PagedItems(emptyList<PixivIllust>(), null)
    override suspend fun getIllustRanking(settings: PtiloSettings, mode: String, date: String?, offset: Int, cursor: String?) =
        PagedItems(listOf(illust(301L)), null)
    override suspend fun searchIllusts(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?) =
        PagedItems(listOf(illust(401L)), null)
    override suspend fun searchIllustsAdvanced(settings: PtiloSettings, query: String, sort: SearchSortType, searchTarget: SearchTargetType, startDate: String?, endDate: String?, offset: Int, cursor: String?) =
        PagedItems(listOf(illust(401L)), null)
    override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long) = illust(illustId)
    override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?) = PagedItems(emptyList<PixivIllust>(), null)
    override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?) = PagedItems(emptyList<PixivIllust>(), null)
    override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?) = PagedItems(emptyList<PixivIllust>(), null)
    override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) = Unit
    override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) = Unit
    override suspend fun getUserDetail(settings: PtiloSettings, userId: Long) = UserDetailDto(userId, "U", "u", "")
    override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?) =
        PagedItems(listOf(illust(501L)), null)
    override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) = Unit
    override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) = Unit
    override suspend fun getTrendingIllustTags(settings: PtiloSettings) = emptyList<org.ptilo.core.contracts.TrendingTagDto>()
    override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long) = emptyList<org.ptilo.core.contracts.IllustCommentDto>()
    override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) = Unit
    override suspend fun searchNovels(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?) = PagedItems(emptyList<PixivNovel>(), null)
    override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int) =
        PagedItems(listOf(PixivUser(701L, "Artist 701", "a701", "av701")), null)
    override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long) = throw UnsupportedOperationException()
    override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long) = throw UnsupportedOperationException()
    override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long) = throw UnsupportedOperationException()
    override suspend fun getRecommendedUsers(settings: PtiloSettings, cursor: String?) =
        PagedItems(listOf(PixivUser(801L, "Ranked Artist", "ra801", "av801")), null)

    override suspend fun getUserFollowing(settings: PtiloSettings, userId: Long, restrict: String, offset: Int, cursor: String?) =
        PagedItems(emptyList<PixivUser>(), null)
}

class RecallSourcesTest {
    @Test
    fun `library review selects active novel markers and saved artwork independently`(): Unit = runBlocking {
        val saved = listOf(
            WatchLaterEntry(21L, title = "Saved artwork", coverUrl = "art-cover"),
            WatchLaterEntry(21L, workType = "novel", title = "Saved novel")
        )
        val watchLater = object : WatchLaterRepository {
            override fun addWatchLater(entry: WatchLaterEntry) = error("read only")
            override fun removeWatchLater(workId: Long, workType: String): Boolean = error("read only")
            override fun listWatchLater(limit: Int, offset: Int) = saved.drop(offset).take(limit)
            override fun isWatchLater(workId: Long, workType: String) = saved.any { it.workId == workId && it.workType == workType }
            override fun clearAll() = error("read only")
        }
        val pixiv = PixivUseCases(
            StubPixivGateway(), StubAccountRepo(), StubSettingsRepo(), StubHistoryRepo(), watchLaterRepository = watchLater
        )
        val registry = createDefaultRecallRegistry(pixiv)
        suspend fun firstPage(sourceId: String) = registry.require(sourceId).let { source ->
            source.loadPage(source.createSession(RecallSessionRequest(sourceId, 1L)), null)
        }
        val marks = firstPage(RecallSourceIds.NOVEL_MARKERS)
        assertEquals(11L, NovelContentResolver.resolve(marks.items.single())?.id)
        val deferred = firstPage(RecallSourceIds.WATCH_LATER_WORKS)
        assertEquals("Saved artwork", IllustContentResolver.resolve(deferred.items.single())?.title)
    }

    @Test
    fun `recommendation review loads only the requested batch and retains its content type`(): Unit = runBlocking {
        val directory = createTempDirectory("ptilo-recommendation-recall").toFile()
        try {
            val provider = JvmPtiloStorageProvider(directory)
            val accounts = provider.accountRepository
            accounts.saveAndActivate(StubAccountRepo().getActiveAccount())
            val settings = provider.settingsRepository
            val repository = provider.recommendationHistoryRepository
            val pixiv = PixivUseCases(
                StubPixivGateway(), accounts, settings, provider.historyRepository,
                recommendationHistory = RecommendationHistoryUseCase(repository, accounts, settings)
            )
            fun batch(id: String, account: Long) = RecommendationBatch(
                id, account, RecommendationHistoryUseCase.ARTIST, 0L, 0L, 0L, RecommendationStatus.COMPLETE, null
            )
            repository.createBatch(batch("requested", 1L), listOf(UserSummaryDto(15L, "Saved artist", "saved", "avatar").toRecommendationSnapshot()))
            repository.createBatch(batch("other-account", 2L), listOf(UserSummaryDto(99L, "Other", "other", "avatar").toRecommendationSnapshot()))
            val source = createDefaultRecallRegistry(pixiv).require(RecallSourceIds.RECOMMENDATION_BATCH)
            val request = ptiloRecallRequest(RecallSourceIds.RECOMMENDATION_BATCH, 1L, "batchId" to "requested", "contentType" to "artist")
            val page = source.loadPage(source.createSession(request), null)
            assertEquals(15L, ArtistContentResolver.resolve(page.items.single())?.id)
            assertFailsWith<QuickReviewSourceException> {
                val inaccessible = ptiloRecallRequest(RecallSourceIds.RECOMMENDATION_BATCH, 1L, "batchId" to "other-account")
                source.loadPage(source.createSession(inaccessible), null)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `discovery shelf keeps manga filtering across pages and rejects a mismatched cursor`(): Unit = runBlocking {
        val gateway = StubPixivGateway()
        val pixiv = PixivUseCases(gateway, StubAccountRepo(), StubSettingsRepo(), StubHistoryRepo())
        val source = createDefaultRecallRegistry(pixiv).require(RecallSourceIds.DISCOVER_WORKS)
        val session = source.createSession(RecallSessionRequest(
            sourceId = RecallSourceIds.DISCOVER_WORKS,
            accountId = 1L,
            parameters = buildJsonObject { put("shelf", JsonPrimitive(ShaftDiscoverSubChannel.RECOMMENDED_MANGA.name)) }
        ))
        val first = source.loadPage(session, null)
        val second = source.loadPage(session, first.nextCursor)
        assertEquals(501L, IllustContentResolver.resolve(first.items.single())?.id)
        assertEquals(502L, IllustContentResolver.resolve(second.items.single())?.id)
        assertFailsWith<QuickReviewSourceException> {
            source.loadPage(session, RecallCursor("https://app-api.pixiv.net/v1/illust/ranking?offset=1"))
        }
        assertEquals(listOf("manga" to null, "manga" to first.nextCursor?.value), gateway.newWorkRequests)
    }

    @Test
    fun `registry integrates search ranking and artist ranking heterogeneous sources`() = runBlocking {
        val pixiv = PixivUseCases(StubPixivGateway(), StubAccountRepo(), StubSettingsRepo(), StubHistoryRepo())
        val requestedSorts = mutableListOf<String>()
        val registry: RecallRegistry = createDefaultRecallRegistry(pixiv) { sort ->
            requestedSorts.add(sort)
            listOf(UserSummaryDto(901L, "Ranked Artist", "ranked", "avatar", false))
        }

        val searchSource = registry.require(RecallSourceIds.SEARCH_WORKS)
        val searchSession = searchSource.createSession(
            RecallSessionRequest(
                sourceId = RecallSourceIds.SEARCH_WORKS,
                accountId = 1L,
                parameters = buildJsonObject {
                    put("query", JsonPrimitive("landscape"))
                    put("contentType", JsonPrimitive(RecallContentTypes.ARTWORK))
                },
                readScope = RecallReadScope.SESSION
            )
        )
        val searchPage = searchSource.loadPage(searchSession, null)
        assertEquals(401L, IllustContentResolver.resolve(searchPage.items.single())?.id)

        val rankingSource = registry.require(RecallSourceIds.RANKING_ILLUSTRATIONS)
        val rankSession = rankingSource.createSession(
            RecallSessionRequest(
                sourceId = RecallSourceIds.RANKING_ILLUSTRATIONS,
                accountId = 1L,
                parameters = buildJsonObject { put("period", JsonPrimitive("weekly")) }
            )
        )
        val rankPage = rankingSource.loadPage(rankSession, null)
        assertEquals(301L, IllustContentResolver.resolve(rankPage.items.single())?.id)

        val artistRankSource = registry.require(RecallSourceIds.RANKING_ARTISTS)
        val artistSession = artistRankSource.createSession(
            RecallSessionRequest(
                sourceId = RecallSourceIds.RANKING_ARTISTS,
                accountId = 1L,
                parameters = buildJsonObject { put("sort", JsonPrimitive("avg")) }
            )
        )
        val artistPage = artistRankSource.loadPage(artistSession, null)
        assertEquals(901L, ArtistContentResolver.resolve(artistPage.items.single())?.id)

        val recommendations = registry.require(RecallSourceIds.RECOMMENDED_ARTISTS)
        val recommendationSession = recommendations.createSession(
            RecallSessionRequest(sourceId = RecallSourceIds.RECOMMENDED_ARTISTS, accountId = 1L)
        )
        val recommendationPage = recommendations.loadPage(recommendationSession, null)
        assertEquals(801L, ArtistContentResolver.resolve(recommendationPage.items.single())?.id)
        assertEquals(listOf("avg"), requestedSorts)
    }

    @Test
    fun `preset ranking review loads ranked works and supports pagination`() = runBlocking {
        val pixiv = PixivUseCases(StubPixivGateway(), StubAccountRepo(), StubSettingsRepo(), StubHistoryRepo())
        val stubPresetRepo = object : PresetCollectionRepository {
            override suspend fun activate(accountId: Long, presetId: String, fingerprint: String, now: Long): PresetCollectionRevision = error("stub")
            override suspend fun versions(accountId: Long, presetId: String): List<PresetCollectionRevision> = listOf(
                PresetCollectionRevision("rev-1", accountId, presetId, "fp", 0L, null, 0L, null)
            )
            override suspend fun deleteMissing(accountId: Long, presetIds: Set<String>, now: Long) = Unit
            override suspend fun markSeen(accountId: Long, revisionId: String, now: Long) = Unit
            override suspend fun start(run: PresetCollectionRun): PresetCollectionRun = error("stub")
            override suspend fun lastRun(accountId: Long, revisionId: String, mode: PresetCollectionMode?): PresetCollectionRun? = null
            override suspend fun claim(run: PresetCollectionRun, token: String, now: Long, expiresAt: Long): Boolean = false
            override suspend fun renew(run: PresetCollectionRun, token: String, now: Long, expiresAt: Long): Boolean = false
            override suspend fun manualWorkWaiting(run: PresetCollectionRun): Boolean = false
            override suspend fun release(run: PresetCollectionRun, token: String) = Unit
            override suspend fun control(accountId: Long, runId: String, status: PresetRunStatus, now: Long) = Unit
            override suspend fun linkedIds(run: PresetCollectionRun, ids: Set<Long>): Set<Long> = emptySet()
            override suspend fun savePage(run: PresetCollectionRun, token: String, works: List<CollectedPresetWork>, capture: Boolean, discover: Boolean): PresetCollectionRun? = null
            override suspend fun finish(run: PresetCollectionRun, token: String, watermark: PresetWatermark?): Boolean = true
            override suspend fun pendingWorks(run: PresetCollectionRun, limit: Int, afterId: Long): List<PresetWorkUpdate> = emptyList()
            override suspend fun totals(accountId: Long, revisionId: String, query: PresetRankQuery): PresetRankTotals = error("stub")
            override suspend fun samples(accountId: Long, revisionId: String, workId: Long): List<PresetWorkSample> = emptyList()
            override suspend fun insights(accountId: Long, revisionId: String): PresetRankInsights = error("stub")
            override suspend fun overlap(accountId: Long, first: String, second: String): PresetRankOverlap = error("stub")
            override suspend fun rank(accountId: Long, revisionId: String, query: PresetRankQuery, now: Long): List<PresetRankRow> {
                val works = (1..45).map { i ->
                    PresetRankRow(
                        work = CollectedPresetWork(
                            id = 1000L + i,
                            title = "Work $i",
                            authorId = 50L,
                            author = "Artist",
                            thumb = "thumb_$i",
                            tags = listOf("tag1"),
                            restriction = 0,
                            aiType = 0,
                            publishedAt = now,
                            publishedDay = "2026-11-24",
                            bookmarks = 1000L - i,
                            views = 5000L
                        ),
                        observedAt = now,
                        score = 100.0 - i,
                        sampleFrom = null,
                        sampleTo = null
                    )
                }
                return works.drop(query.offset).take(query.limit)
            }
        }

        val registry = createDefaultRecallRegistry(pixiv, presetRepository = stubPresetRepo)
        val presetSource = registry.require(RecallSourceIds.PRESET_RANKING)
        val session = presetSource.createSession(
            ptiloRecallRequest(
                RecallSourceIds.PRESET_RANKING,
                1L,
                "presetId" to "preset-123",
                "presetName" to "Hifumi"
            )
        )
        val page1 = presetSource.loadPage(session, null)
        assertEquals(30, page1.items.size)
        assertEquals(1001L, IllustContentResolver.resolve(page1.items.first())?.id)
        assertTrue(page1.hasMore)
        assertEquals("30", page1.nextCursor?.value)

        val page2 = presetSource.loadPage(session, page1.nextCursor)
        assertEquals(15, page2.items.size)
        assertEquals(1031L, IllustContentResolver.resolve(page2.items.first())?.id)
        assertFalse(page2.hasMore)
        assertNull(page2.nextCursor)
    }
}
