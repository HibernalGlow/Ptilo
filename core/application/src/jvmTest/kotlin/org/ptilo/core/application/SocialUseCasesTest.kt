package org.ptilo.core.application

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.contracts.BookmarkTagDto
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.BookmarkSettings
import org.ptilo.core.domain.BrowsingHistorySettings
import org.ptilo.core.domain.BrowsingSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.UgoiraMetadata

class SocialUseCasesTest {

    private class SocialFakeGateway : PixivGateway {
        var lastIllustBookmarkRestrict: String? = null
        var lastNovelBookmarkRestrict: String? = null
        var lastFollowRestrict: String? = null

        val addedIllustBookmarks = mutableListOf<Pair<Long, String>>()
        val deletedIllustBookmarks = mutableListOf<Long>()
        val addedNovelBookmarks = mutableListOf<Pair<Long, String>>()
        val deletedNovelBookmarks = mutableListOf<Long>()
        val followedUsers = mutableListOf<Pair<Long, String>>()
        val unfollowedUsers = mutableListOf<Long>()

        val illustDetailMap = mutableMapOf<Long, PixivIllust>()
        val novelDetailMap = mutableMapOf<Long, PixivNovel>()

        var rankingIllusts: List<PixivIllust> = emptyList()
        var recommendedIllusts: List<PixivIllust> = emptyList()
        var followingIllusts: List<PixivIllust> = emptyList()
        var searchIllustsList: List<PixivIllust> = emptyList()
        var bookmarkTags: List<BookmarkTagDto> = listOf(
            BookmarkTagDto(name = "Original", count = 10),
            BookmarkTagDto(name = "Landscape", count = 5)
        )

        override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) {
            lastIllustBookmarkRestrict = restrict
            addedIllustBookmarks.add(illustId to restrict)
        }

        override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) {
            deletedIllustBookmarks.add(illustId)
        }

        override suspend fun addNovelBookmark(settings: PtiloSettings, novelId: Long, restrict: String) {
            lastNovelBookmarkRestrict = restrict
            addedNovelBookmarks.add(novelId to restrict)
        }

        override suspend fun deleteNovelBookmark(settings: PtiloSettings, novelId: Long) {
            deletedNovelBookmarks.add(novelId)
        }

        override suspend fun addIllustBookmarkWithTags(settings: PtiloSettings, illustId: Long, restrict: String, tags: List<String>) {
            lastIllustBookmarkRestrict = restrict
            addedIllustBookmarks.add(illustId to restrict)
        }

        override suspend fun addNovelBookmarkWithTags(settings: PtiloSettings, novelId: Long, restrict: String, tags: List<String>) {
            lastNovelBookmarkRestrict = restrict
            addedNovelBookmarks.add(novelId to restrict)
        }

        override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) {
            lastFollowRestrict = restrict
            followedUsers.add(userId to restrict)
        }

        override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) {
            unfollowedUsers.add(userId)
        }

        override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long): PixivIllust {
            return illustDetailMap[illustId] ?: PixivIllust(
                id = illustId,
                title = "Illust $illustId",
                user = PixivUser(id = 888L, name = "Author 888")
            )
        }

        override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long): PixivNovel {
            return novelDetailMap[novelId] ?: PixivNovel(
                id = novelId,
                title = "Novel $novelId",
                user = PixivUser(id = 777L, name = "Author 777")
            )
        }

        override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long): NovelContent {
            return NovelContent(
                novelId = novelId,
                title = "Novel Content $novelId",
                authorName = "Author 777",
                text = "Novel body text"
            )
        }

        override suspend fun getIllustRanking(settings: PtiloSettings, mode: String, date: String?, offset: Int, cursor: String?): PagedItems<PixivIllust> =
            PagedItems(rankingIllusts)

        override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?): PagedItems<PixivIllust> =
            PagedItems(recommendedIllusts)

        override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?): PagedItems<PixivIllust> =
            PagedItems(followingIllusts)

        override suspend fun searchIllustsAdvanced(
            settings: PtiloSettings,
            query: String,
            sort: SearchSortType,
            searchTarget: SearchTargetType,
            startDate: String?,
            endDate: String?,
            offset: Int,
            cursor: String?
        ): PagedItems<PixivIllust> = PagedItems(searchIllustsList)

        override suspend fun getAllIllustBookmarkTags(settings: PtiloSettings, userId: Long, restrict: String, cursor: String?): PagedItems<BookmarkTagDto> =
            PagedItems(bookmarkTags)

        override suspend fun getAllNovelBookmarkTags(settings: PtiloSettings, userId: Long, restrict: String, cursor: String?): PagedItems<BookmarkTagDto> =
            PagedItems(bookmarkTags)

        override suspend fun getWalkthroughIllusts(settings: PtiloSettings): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long): UgoiraMetadata = UgoiraMetadata()
        override suspend fun searchIllusts(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun searchNovels(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?): PagedItems<PixivNovel> = PagedItems(emptyList())
        override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int): PagedItems<PixivUser> = PagedItems(emptyList())
        override suspend fun getUserDetail(settings: PtiloSettings, userId: Long): UserDetailDto = UserDetailDto(id = userId, name = "User $userId", account = "user$userId", avatarUrl = "")
        override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getUserFollowing(settings: PtiloSettings, userId: Long, restrict: String, offset: Int, cursor: String?): PagedItems<PixivUser> = PagedItems(emptyList())
        override suspend fun getTrendingIllustTags(settings: PtiloSettings): List<TrendingTagDto> = emptyList()
        override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long): List<IllustCommentDto> = emptyList()
        override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) {}
    }

    private class SocialFakeAccountRepo : AccountRepository {
        var active: AccountSession? = AccountSession(
            userId = 1001L,
            userName = "SocialUser",
            userAccount = "social_user",
            avatarUrl = "",
            accessToken = "token_abc",
            refreshToken = "refresh_xyz",
            expiresAt = System.currentTimeMillis() + 3600000L,
            isActive = true
        )
        override fun getActiveAccount(): AccountSession? = active
        override fun getAllAccounts(): List<AccountSession> = listOfNotNull(active)
        override fun saveAndActivate(account: AccountSession) { active = account }
        override fun switchAccount(userId: Long): Boolean = true
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) {}
        override fun removeAccount(userId: Long): Boolean = true
    }

    private class SocialFakeSettingsRepo(var currentSettings: PtiloSettings = PtiloSettings()) : SettingsRepository {
        override fun load(): PtiloSettings = currentSettings
        override fun save(settings: PtiloSettings) { currentSettings = settings }
    }

    private class SocialFakeHistoryRepo : HistoryRepository {
        val records = mutableListOf<BrowseHistoryEntry>()
        override fun recordVisit(entry: BrowseHistoryEntry) { records.add(entry) }
        override fun listRecent(limit: Int): List<BrowseHistoryEntry> = records.takeLast(limit).reversed()
        override fun clearAll() { records.clear() }
    }

    @Test
    fun testPrivateStarRespected() = runBlocking {
        val gateway = SocialFakeGateway()
        val accountRepo = SocialFakeAccountRepo()
        val settingsRepo = SocialFakeSettingsRepo(PtiloSettings(bookmarks = BookmarkSettings(privateStar = true)))
        val historyRepo = SocialFakeHistoryRepo()
        val useCases = PixivUseCases(gateway, accountRepo, settingsRepo, historyRepo)

        // 1. privateStar = true defaults to "private"
        val resp1 = useCases.bookmarkIllust(101L)
        assertTrue(resp1.ok)
        assertEquals("private", gateway.lastIllustBookmarkRestrict)

        val resp2 = useCases.addBookmarkWithTags(102L)
        assertTrue(resp2.ok)
        assertEquals("private", gateway.lastIllustBookmarkRestrict)

        val resp3 = useCases.bookmarkNovel(201L)
        assertTrue(resp3.ok)
        assertEquals("private", gateway.lastNovelBookmarkRestrict)

        // 2. privateStar = false defaults to "public"
        settingsRepo.save(PtiloSettings(bookmarks = BookmarkSettings(privateStar = false)))
        val resp4 = useCases.bookmarkIllust(103L)
        assertTrue(resp4.ok)
        assertEquals("public", gateway.lastIllustBookmarkRestrict)

        val resp5 = useCases.bookmarkNovel(202L)
        assertTrue(resp5.ok)
        assertEquals("public", gateway.lastNovelBookmarkRestrict)

        // 3. Explicit restrict overrides settings default
        settingsRepo.save(PtiloSettings(bookmarks = BookmarkSettings(privateStar = true)))
        val resp6 = useCases.bookmarkIllust(104L, restrict = "public")
        assertTrue(resp6.ok)
        assertEquals("public", gateway.lastIllustBookmarkRestrict)
    }

    @Test
    fun testPrivateFollowRespected() = runBlocking {
        val gateway = SocialFakeGateway()
        val accountRepo = SocialFakeAccountRepo()
        val settingsRepo = SocialFakeSettingsRepo(PtiloSettings(bookmarks = BookmarkSettings(privateFollow = true)))
        val historyRepo = SocialFakeHistoryRepo()
        val useCases = PixivUseCases(gateway, accountRepo, settingsRepo, historyRepo)

        // 1. privateFollow = true defaults to "private"
        val resp1 = useCases.followUserWithPreferences(501L)
        assertTrue(resp1.ok)
        assertEquals("private", gateway.lastFollowRestrict)

        val resp2 = useCases.followArtist(502L)
        assertTrue(resp2.ok)
        assertEquals("private", gateway.lastFollowRestrict)

        val resp3 = useCases.follow(503L)
        assertTrue(resp3.ok)
        assertEquals("private", gateway.lastFollowRestrict)

        // 2. privateFollow = false defaults to "public"
        settingsRepo.save(PtiloSettings(bookmarks = BookmarkSettings(privateFollow = false)))
        val resp4 = useCases.followUserWithPreferences(504L)
        assertTrue(resp4.ok)
        assertEquals("public", gateway.lastFollowRestrict)

        // 3. Explicit restrict overrides settings default
        settingsRepo.save(PtiloSettings(bookmarks = BookmarkSettings(privateFollow = true)))
        val resp5 = useCases.followUserWithPreferences(505L, restrict = "public")
        assertTrue(resp5.ok)
        assertEquals("public", gateway.lastFollowRestrict)
    }

    @Test
    fun testUnbookmark() = runBlocking {
        val gateway = SocialFakeGateway()
        val accountRepo = SocialFakeAccountRepo()
        val settingsRepo = SocialFakeSettingsRepo()
        val historyRepo = SocialFakeHistoryRepo()
        val useCases = PixivUseCases(gateway, accountRepo, settingsRepo, historyRepo)

        // 1. unbookmarkIllust and unbookmark shorthand
        val resp1 = useCases.unbookmarkIllust(101L)
        assertTrue(resp1.ok)
        assertTrue(gateway.deletedIllustBookmarks.contains(101L))

        val resp2 = useCases.unbookmark(102L)
        assertTrue(resp2.ok)
        assertTrue(gateway.deletedIllustBookmarks.contains(102L))

        // 2. unbookmarkNovel
        val resp3 = useCases.unbookmarkNovel(201L)
        assertTrue(resp3.ok)
        assertTrue(gateway.deletedNovelBookmarks.contains(201L))

        // 3. toggleBookmarkIllust
        val resp4 = useCases.toggleBookmarkIllust(103L, isCurrentlyBookmarked = true)
        assertTrue(resp4.ok)
        assertTrue(gateway.deletedIllustBookmarks.contains(103L))

        val resp5 = useCases.toggleBookmarkIllust(104L, isCurrentlyBookmarked = false)
        assertTrue(resp5.ok)
        assertTrue(gateway.addedIllustBookmarks.any { it.first == 104L })

        // 4. setIllustBookmark
        val resp6 = useCases.setIllustBookmark(105L, bookmark = false)
        assertTrue(resp6.ok)
        assertTrue(gateway.deletedIllustBookmarks.contains(105L))

        val resp7 = useCases.setIllustBookmark(106L, bookmark = true)
        assertTrue(resp7.ok)
        assertTrue(gateway.addedIllustBookmarks.any { it.first == 106L })
    }

    @Test
    fun testAutoFollowAfterStar() = runBlocking {
        val gateway = SocialFakeGateway()
        val accountRepo = SocialFakeAccountRepo()
        val settingsRepo = SocialFakeSettingsRepo(PtiloSettings(
            bookmarks = BookmarkSettings(autoFollowAfterStar = true, privateFollow = true),
        ))
        val historyRepo = SocialFakeHistoryRepo()
        val useCases = PixivUseCases(gateway, accountRepo, settingsRepo, historyRepo)

        // 1. autoFollowAfterStar = true with explicit authorId follows author
        useCases.bookmarkIllust(101L, authorId = 888L)
        assertTrue(gateway.followedUsers.any { it.first == 888L && it.second == "private" })

        // 2. autoFollowAfterStar = true when authorFollowed is true -> do NOT duplicate follow
        gateway.followedUsers.clear()
        useCases.bookmarkIllust(102L, authorId = 888L, authorFollowed = true)
        assertTrue(gateway.followedUsers.isEmpty())

        // 3. autoFollowAfterStar = false -> do NOT follow
        settingsRepo.save(PtiloSettings(bookmarks = BookmarkSettings(autoFollowAfterStar = false)))
        useCases.bookmarkIllust(103L, authorId = 999L)
        assertTrue(gateway.followedUsers.isEmpty())

        // 4. autoFollowAfterStar = true without authorId -> fetches detail and follows
        settingsRepo.save(PtiloSettings(bookmarks = BookmarkSettings(autoFollowAfterStar = true, privateFollow = false)))
        gateway.illustDetailMap[104L] = PixivIllust(id = 104L, user = PixivUser(id = 666L, name = "Target Artist"))
        useCases.bookmarkIllust(104L)
        assertTrue(gateway.followedUsers.any { it.first == 666L && it.second == "public" })

        // 5. autoFollowAfterStar = true for novel bookmark
        gateway.followedUsers.clear()
        useCases.bookmarkNovel(201L, authorId = 555L)
        assertTrue(gateway.followedUsers.any { it.first == 555L && it.second == "public" })
    }

    @Test
    fun testSaveViewHistoryToggle() = runBlocking {
        val gateway = SocialFakeGateway()
        val accountRepo = SocialFakeAccountRepo()
        val settingsRepo = SocialFakeSettingsRepo(PtiloSettings(history = BrowsingHistorySettings(saveViewHistory = true)))
        val historyRepo = SocialFakeHistoryRepo()
        val useCases = PixivUseCases(gateway, accountRepo, settingsRepo, historyRepo)

        // 1. saveViewHistory = true: records history
        val recorded1 = useCases.recordBrowseHistory(
            BrowseHistoryEntry(workId = 101L, title = "Art 101", authorId = 1L, authorName = "A1", coverUrl = "", workType = "illust")
        )
        assertTrue(recorded1)
        assertEquals(1, historyRepo.records.size)
        assertEquals(101L, historyRepo.records.first().workId)

        val detailResp = useCases.getIllustrationDetailWithHistory(102L)
        assertTrue(detailResp.ok)
        assertEquals(2, historyRepo.records.size)

        val infoResp = useCases.getIllustrationInfoWithHistory(103L)
        assertTrue(infoResp.ok)
        assertEquals(3, historyRepo.records.size)

        val novelResp = useCases.readNovelWithHistory(201L)
        assertTrue(novelResp.ok)
        assertEquals(4, historyRepo.records.size)

        // 2. saveViewHistory = false: does NOT record history
        settingsRepo.save(PtiloSettings(history = BrowsingHistorySettings(saveViewHistory = false)))
        historyRepo.clearAll()

        val recorded2 = useCases.recordBrowseHistory(
            BrowseHistoryEntry(workId = 104L, title = "Art 104", authorId = 2L, authorName = "A2", coverUrl = "", workType = "illust")
        )
        assertFalse(recorded2)
        assertTrue(historyRepo.records.isEmpty())

        useCases.getIllustrationDetailWithHistory(105L)
        assertTrue(historyRepo.records.isEmpty())

        useCases.getIllustrationInfoWithHistory(106L)
        assertTrue(historyRepo.records.isEmpty())

        useCases.readNovelWithHistory(202L)
        assertTrue(historyRepo.records.isEmpty())
    }

    @Test
    fun testFeedAndRankingFiltering() = runBlocking {
        val gateway = SocialFakeGateway()
        val accountRepo = SocialFakeAccountRepo()
        val settingsRepo = SocialFakeSettingsRepo()
        val historyRepo = SocialFakeHistoryRepo()
        val useCases = PixivUseCases(gateway, accountRepo, settingsRepo, historyRepo)

        val rawList = listOf(
            PixivIllust(id = 1L, title = "Bookmarked Art 1", isBookmarked = true),
            PixivIllust(id = 2L, title = "Unbookmarked Art 2", isBookmarked = false),
            PixivIllust(id = 3L, title = "Bookmarked Art 3", isBookmarked = true),
            PixivIllust(id = 4L, title = "Unbookmarked Art 4", isBookmarked = false)
        )
        gateway.rankingIllusts = rawList
        gateway.recommendedIllusts = rawList
        gateway.followingIllusts = rawList
        gateway.searchIllustsList = rawList

        // 1. Ranking filtering: filterRankBookmarked
        settingsRepo.save(PtiloSettings(browsing = BrowsingSettings(filterRankBookmarked = true)))
        val rankRespFiltered = useCases.getRankingFeedFiltered()
        assertTrue(rankRespFiltered.ok)
        assertEquals(2, rankRespFiltered.data!!.items.size)
        assertTrue(rankRespFiltered.data!!.items.all { !it.isBookmarked })

        settingsRepo.save(PtiloSettings(browsing = BrowsingSettings(filterRankBookmarked = false)))
        val rankRespUnfiltered = useCases.getRankingFeedFiltered()
        assertTrue(rankRespUnfiltered.ok)
        assertEquals(4, rankRespUnfiltered.data!!.items.size)

        // 2. Recommended filtering: filterRecmdBookmarked
        settingsRepo.save(PtiloSettings(browsing = BrowsingSettings(filterRecmdBookmarked = true)))
        val recmdRespFiltered = useCases.getRecommendedFeedFiltered()
        assertTrue(recmdRespFiltered.ok)
        assertEquals(2, recmdRespFiltered.data!!.items.size)
        assertTrue(recmdRespFiltered.data!!.items.all { !it.isBookmarked })

        settingsRepo.save(PtiloSettings(browsing = BrowsingSettings(filterRecmdBookmarked = false)))
        val recmdRespUnfiltered = useCases.getRecommendedFeedFiltered()
        assertTrue(recmdRespUnfiltered.ok)
        assertEquals(4, recmdRespUnfiltered.data!!.items.size)

        // 3. Search filtering: searchFilterBookmarked
        settingsRepo.save(PtiloSettings(browsing = BrowsingSettings(searchFilterBookmarked = true)))
        val searchRespFiltered = useCases.searchIllustrationsFiltered(query = "test")
        assertTrue(searchRespFiltered.ok)
        assertEquals(2, searchRespFiltered.data!!.items.size)
        assertTrue(searchRespFiltered.data!!.items.all { !it.isBookmarked })

        settingsRepo.save(PtiloSettings(browsing = BrowsingSettings(searchFilterBookmarked = false, hideBookmarkedInFeeds = false)))
        val searchRespUnfiltered = useCases.searchIllustrationsFiltered(query = "test")
        assertTrue(searchRespUnfiltered.ok)
        assertEquals(4, searchRespUnfiltered.data!!.items.size)

        // 4. Following filtering: deleteStarIllust
        settingsRepo.save(PtiloSettings(browsing = BrowsingSettings(deleteStarIllust = true)))
        val followingRespFiltered = useCases.getFollowingFeedFiltered()
        assertTrue(followingRespFiltered.ok)
        assertEquals(2, followingRespFiltered.data!!.items.size)
        assertTrue(followingRespFiltered.data!!.items.all { !it.isBookmarked })

        settingsRepo.save(PtiloSettings(browsing = BrowsingSettings(deleteStarIllust = false)))
        val followingRespUnfiltered = useCases.getFollowingFeedFiltered()
        assertTrue(followingRespUnfiltered.ok)
        assertEquals(4, followingRespUnfiltered.data!!.items.size)

        // 5. DTO direct filtering functions
        val dtos = listOf(
            IllustSummaryDto(id = 1L, title = "A1", authorId = 1L, authorName = "U1", width = 100, height = 100, pageCount = 1, totalBookmarks = 10, totalViews = 100, isBookmarked = true, isAi = false, isR18 = false, tags = emptyList(), previewUrl = ""),
            IllustSummaryDto(id = 2L, title = "A2", authorId = 2L, authorName = "U2", width = 100, height = 100, pageCount = 1, totalBookmarks = 20, totalViews = 200, isBookmarked = false, isAi = false, isR18 = false, tags = emptyList(), previewUrl = "")
        )
        val filteredDtos = filterRankBookmarked(dtos, PtiloSettings(browsing = BrowsingSettings(filterRankBookmarked = true)))
        assertEquals(1, filteredDtos.size)
        assertEquals(2L, filteredDtos.first().id)
    }

    @Test
    fun testStarWithTagSelectAll() = runBlocking {
        val gateway = SocialFakeGateway()
        val accountRepo = SocialFakeAccountRepo()
        val settingsRepo = SocialFakeSettingsRepo(PtiloSettings(bookmarks = BookmarkSettings(starWithTagSelectAll = true)))
        val historyRepo = SocialFakeHistoryRepo()
        val useCases = PixivUseCases(gateway, accountRepo, settingsRepo, historyRepo)

        val tags = listOf(
            BookmarkTagDto(name = "Tag1", count = 10, isRegistered = false),
            BookmarkTagDto(name = "Tag2", count = 5, isRegistered = false)
        )

        // 1. starWithTagSelectAll = true with empty work tags marks all tags as registered
        val resolvedAll = useCases.resolveBookmarkTagsSelection(tags, emptyList())
        assertTrue(resolvedAll.all { it.isRegistered })

        // 2. starWithTagSelectAll = false with empty work tags leaves them unmodified
        settingsRepo.save(PtiloSettings(bookmarks = BookmarkSettings(starWithTagSelectAll = false)))
        val resolvedNone = useCases.resolveBookmarkTagsSelection(tags, emptyList())
        assertTrue(resolvedNone.none { it.isRegistered })

        // 3. workTagNames matching selects matched tags
        val resolvedMatched = useCases.resolveBookmarkTagsSelection(tags, listOf("Tag1"))
        assertEquals(true, resolvedMatched.first { it.name == "Tag1" }.isRegistered)
        assertEquals(false, resolvedMatched.first { it.name == "Tag2" }.isRegistered)

        // 4. getAllIllustBookmarkTags with starWithTagSelectAll = true
        settingsRepo.save(PtiloSettings(bookmarks = BookmarkSettings(starWithTagSelectAll = true)))
        val tagsResp = useCases.getAllIllustBookmarkTags()
        assertTrue(tagsResp.ok)
        assertTrue(tagsResp.data!!.items.all { it.isRegistered })
    }
}
