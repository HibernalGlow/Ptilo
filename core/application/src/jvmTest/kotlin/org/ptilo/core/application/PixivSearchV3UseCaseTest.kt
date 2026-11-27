package org.ptilo.core.application

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.*

class PixivSearchV3UseCaseTest {

    @Test
    fun popularPreviewServerIgnoredFiltersStillEnforcedOnClient() = runBlocking {
        val mixedItems = listOf(
            PixivIllust(
                id = 101L,
                title = "目标动图",
                type = "ugoira",
                width = 1920,
                height = 1080,
                totalBookmarks = 1500,
                createDate = "2026-11-25T10:00:00+09:00"
            ),
            PixivIllust(
                id = 102L,
                title = "静态插画（应被 contentType 过滤）",
                type = "illust",
                width = 1920,
                height = 1080,
                totalBookmarks = 2500,
                createDate = "2026-11-25T10:00:00+09:00"
            ),
            PixivIllust(
                id = 103L,
                title = "竖图动图（应被 ratioPattern 过滤）",
                type = "ugoira",
                width = 1080,
                height = 1920,
                totalBookmarks = 1800,
                createDate = "2026-11-25T10:00:00+09:00"
            ),
            PixivIllust(
                id = 104L,
                title = "低分动图（应被 resolutionBucket 过滤）",
                type = "ugoira",
                width = 800,
                height = 600,
                totalBookmarks = 1800,
                createDate = "2026-11-25T10:00:00+09:00"
            ),
            PixivIllust(
                id = 105L,
                title = "超期动图（应被日期范围过滤）",
                type = "ugoira",
                width = 1920,
                height = 1080,
                totalBookmarks = 1800,
                createDate = "2026-09-01T10:00:00+09:00"
            )
        )

        val useCases = PixivUseCases(
            pixivGateway = StubSearchV3Gateway(mixedItems),
            accountRepository = EmptyAccountRepo(),
            settingsRepository = InMemorySettingsRepo(),
            historyRepository = EmptyHistoryRepo()
        )

        val filter = ShaftSearchFilterV3(
            sort = ShaftSortType.POPULAR_PREVIEW,
            contentType = IllustContentType.Ugoira,
            ratioPattern = RatioPattern.Landscape,
            resolutionBucket = ResolutionBucket.Between1000And2999,
            durationBucket = DurationBucket.LastWeek
        )
        val resp = useCases.searchIllustrationsV3(
            query = "明日方舟",
            filter = filter,
            todayIso = "2026-11-27"
        )
        assertTrue(resp.ok)
        val items = resp.data?.items.orEmpty()
        assertEquals(listOf(101L), items.map { it.id })
        assertEquals("ugoira", items.single().type)
    }

    private class StubSearchV3Gateway(private val items: List<PixivIllust>) : PixivGateway {
        override suspend fun searchIllustsV3(
            settings: PtiloSettings,
            query: String,
            filter: ShaftSearchFilterV3,
            todayIso: String,
            offset: Int,
            cursor: String?
        ): PagedItems<PixivIllust> = PagedItems(items, null)

        override suspend fun getWalkthroughIllusts(settings: PtiloSettings) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getIllustRanking(settings: PtiloSettings, mode: String, date: String?, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long) = PixivIllust()
        override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long) = UgoiraMetadata("", emptyList())
        override suspend fun searchIllusts(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun searchNovels(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?) = PagedItems<PixivNovel>(emptyList())
        override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int) = PagedItems<PixivUser>(emptyList())
        override suspend fun getUserDetail(settings: PtiloSettings, userId: Long) = UserDetailDto(id = userId, name = "", account = "", avatarUrl = "")
        override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) {}
        override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) {}
        override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) {}
        override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) {}
        override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long) = PixivNovel()
        override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long) = NovelContent(0L, "", "", "")
        override suspend fun getTrendingIllustTags(settings: PtiloSettings) = emptyList<TrendingTagDto>()
        override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long) = emptyList<IllustCommentDto>()
        override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) {}
        override suspend fun getUserFollowing(settings: PtiloSettings, userId: Long, restrict: String, offset: Int, cursor: String?) = PagedItems<PixivUser>(emptyList())
    }

    private class EmptyAccountRepo : AccountRepository {
        override fun getActiveAccount(): AccountSession? = null
        override fun getAllAccounts(): List<AccountSession> = emptyList()
        override fun saveAndActivate(account: AccountSession) {}
        override fun switchAccount(userId: Long) = false
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) {}
        override fun removeAccount(userId: Long) = false
    }

    private class InMemorySettingsRepo : SettingsRepository {
        private var current = PtiloSettings()
        override fun load() = current
        override fun save(settings: PtiloSettings) { current = settings }
    }

    private class EmptyHistoryRepo : HistoryRepository {
        override fun recordVisit(entry: BrowseHistoryEntry) {}
        override fun listRecent(limit: Int): List<BrowseHistoryEntry> = emptyList()
        override fun clearAll() {}
    }
}
