package org.ptilo.core.application

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.contracts.BookmarkTagDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustCommentDto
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
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.UgoiraMetadata

class BookmarkTagMigrationTest {

    private data class ByTagKey(val scope: String, val tag: String)
    private data class Write(val type: String, val id: Long, val restrict: String, val tags: List<String>)

    private class MigrationFakeGateway : PixivGateway {
        val taggedIllusts = mutableMapOf<ByTagKey, MutableList<PixivIllust>>()
        val taggedNovels = mutableMapOf<ByTagKey, MutableList<PixivNovel>>()
        val detailTags = mutableMapOf<Long, List<BookmarkTagDto>>()
        val writes = mutableListOf<Write>()
        var lastListCall: Pair<String, String>? = null
        var failWriteFor: Long? = null

        fun addIllust(id: Long, scope: String, tag: String, tags: List<String>) {
            taggedIllusts.getOrPut(ByTagKey(scope, tag)) { mutableListOf() }
                .add(PixivIllust(id = id, title = "I$id", user = PixivUser(id = 1L, name = "author")))
            detailTags[id] = tags.map { BookmarkTagDto(it) }
        }

        fun addNovel(id: Long, scope: String, tag: String, tags: List<String>) {
            taggedNovels.getOrPut(ByTagKey(scope, tag)) { mutableListOf() }
                .add(PixivNovel(id = id, title = "N$id", user = PixivUser(id = 1L, name = "author")))
            detailTags[id] = tags.map { BookmarkTagDto(it) }
        }

        override suspend fun getUserBookmarkIllustsByTag(
            settings: PtiloSettings, userId: Long, restrict: String, tag: String, cursor: String?
        ): PagedItems<PixivIllust> {
            lastListCall = restrict to tag
            return PagedItems(taggedIllusts[ByTagKey(restrict, tag)].orEmpty())
        }

        override suspend fun getUserBookmarkNovelsByTag(
            settings: PtiloSettings, userId: Long, restrict: String, tag: String, cursor: String?
        ): PagedItems<PixivNovel> = PagedItems(taggedNovels[ByTagKey(restrict, tag)].orEmpty())

        override suspend fun getIllustBookmarkDetailTags(settings: PtiloSettings, illustId: Long): List<BookmarkTagDto> =
            detailTags[illustId].orEmpty()

        override suspend fun getNovelBookmarkDetailTags(settings: PtiloSettings, novelId: Long): List<BookmarkTagDto> =
            detailTags[novelId].orEmpty()

        override suspend fun addIllustBookmarkWithTags(
            settings: PtiloSettings, illustId: Long, restrict: String, tags: List<String>
        ) {
            if (illustId == failWriteFor) throw IllegalStateException("write failed")
            writes.add(Write("illust", illustId, restrict, tags))
        }

        override suspend fun addNovelBookmarkWithTags(
            settings: PtiloSettings, novelId: Long, restrict: String, tags: List<String>
        ) {
            if (novelId == failWriteFor) throw IllegalStateException("write failed")
            writes.add(Write("novel", novelId, restrict, tags))
        }

        override suspend fun getWalkthroughIllusts(settings: PtiloSettings) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getIllustRanking(settings: PtiloSettings, mode: String, date: String?, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long) = PixivIllust(id = illustId, user = PixivUser(id = 1L))
        override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long) = UgoiraMetadata()
        override suspend fun searchIllusts(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun searchNovels(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?) = PagedItems<PixivNovel>(emptyList())
        override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int) = PagedItems<PixivUser>(emptyList())
        override suspend fun getUserDetail(settings: PtiloSettings, userId: Long) = UserDetailDto(id = userId, name = "", account = "", avatarUrl = "")
        override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) = Unit
        override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) = Unit
        override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) = Unit
        override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) = Unit
        override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long) = PixivNovel(id = novelId, user = PixivUser(id = 1L))
        override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long) = NovelContent(novelId, "", "", "")
        override suspend fun getTrendingIllustTags(settings: PtiloSettings): List<TrendingTagDto> = emptyList()
        override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long): List<IllustCommentDto> = emptyList()
        override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) = Unit
        override suspend fun getUserFollowing(settings: PtiloSettings, userId: Long, restrict: String, offset: Int, cursor: String?) = PagedItems<PixivUser>(emptyList())
    }

    private class FakeAccountRepo : AccountRepository {
        private val account = AccountSession(
            userId = 42L,
            userName = "tester",
            userAccount = "tester",
            avatarUrl = "",
            accessToken = "token",
            refreshToken = "refresh",
            expiresAt = 0L,
            isActive = true
        )
        override fun getActiveAccount(): AccountSession? = account
        override fun getAllAccounts(): List<AccountSession> = listOf(account)
        override fun saveAndActivate(account: AccountSession) = Unit
        override fun switchAccount(userId: Long) = true
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) = Unit
        override fun removeAccount(userId: Long) = true
    }

    private class FakeSettingsRepo : SettingsRepository {
        override fun load(): PtiloSettings = PtiloSettings()
        override fun save(settings: PtiloSettings) = Unit
    }

    private class FakeHistoryRepo : HistoryRepository {
        override fun recordVisit(entry: BrowseHistoryEntry) = Unit
        override fun listRecent(limit: Int): List<BrowseHistoryEntry> = emptyList()
        override fun clearAll() = Unit
    }

    private fun useCases(gateway: MigrationFakeGateway) = PixivUseCases(
        gateway, FakeAccountRepo(), FakeSettingsRepo(), FakeHistoryRepo()
    )

    @Test
    fun renameReplacesTagAndKeepsOthersAcrossScopesAndTypes() = runBlocking {
        val gateway = MigrationFakeGateway()
        gateway.addIllust(101L, "public", "old", listOf("old", "keep"))
        gateway.addIllust(102L, "public", "old", listOf("old"))
        gateway.addIllust(103L, "private", "old", listOf("old", "privateKeep"))
        gateway.addNovel(201L, "public", "old", listOf("novelTag", "old"))

        val response = useCases(gateway).migrateBookmarkTag("old", newTag = "new")

        assertTrue(response.ok)
        val result = response.data!!
        assertEquals("rename", result.operation)
        assertEquals("new", result.newTag)
        assertEquals(4, result.scanned)
        assertEquals(4, result.updated)
        assertEquals(0, result.failed)
        assertEquals(4, gateway.writes.size)
        assertTrue(gateway.writes.any { it.id == 101L && it.restrict == "public" && it.tags == listOf("new", "keep") })
        assertTrue(gateway.writes.any { it.id == 102L && it.tags == listOf("new") })
        assertTrue(gateway.writes.any { it.id == 103L && it.restrict == "private" && it.tags == listOf("new", "privateKeep") })
        assertTrue(gateway.writes.any { it.type == "novel" && it.id == 201L && it.tags == listOf("novelTag", "new") })
    }

    @Test
    fun deleteRemovesTagAndReportsCounters() = runBlocking {
        val gateway = MigrationFakeGateway()
        gateway.addIllust(301L, "public", "gone", listOf("gone", "stay"))
        var progressCalls = 0

        val response = useCases(gateway).migrateBookmarkTag(
            tag = " gone ",
            restrict = "public",
            workType = "illust",
            onProgress = { _, _, _ -> progressCalls++ }
        )

        assertTrue(response.ok)
        val result = response.data!!
        assertEquals("delete", result.operation)
        assertEquals("gone", result.tag)
        assertEquals(1, result.updated)
        assertEquals(1, gateway.writes.size)
        assertEquals(listOf("stay"), gateway.writes.first().tags)
        assertTrue(progressCalls > 0)
    }

    @Test
    fun listByTagPassesTagAndRestrictToGateway() = runBlocking {
        val gateway = MigrationFakeGateway()
        gateway.addIllust(401L, "private", "target", listOf("target"))

        val response = useCases(gateway).listBookmarksByTag("target", "private")

        assertTrue(response.ok)
        assertEquals(1, response.data!!.items.size)
        assertEquals("private" to "target", gateway.lastListCall)
    }

    @Test
    fun writeFailureIsReportedWithoutAbortingOtherWorks() = runBlocking {
        val gateway = MigrationFakeGateway()
        gateway.addIllust(501L, "public", "old", listOf("old"))
        gateway.addIllust(502L, "public", "old", listOf("old"))
        gateway.failWriteFor = 501L

        val response = useCases(gateway).migrateBookmarkTag("old", newTag = "new", workType = "illust")

        assertTrue(response.ok)
        assertEquals(1, response.data!!.updated)
        assertEquals(1, response.data!!.failed)
        assertTrue(response.data!!.failures.any { it.contains("501") })
        assertEquals(502L, gateway.writes.single().id)
    }

    @Test
    fun workBookmarkTagsAreExposedThroughApplicationLayer() = runBlocking {
        val gateway = MigrationFakeGateway()
        gateway.detailTags[701L] = listOf(BookmarkTagDto("a"), BookmarkTagDto("b", isRegistered = true))

        val response = useCases(gateway).getWorkBookmarkTags(701L)

        assertTrue(response.ok)
        assertEquals(listOf("a", "b"), response.data!!.map { it.name })
        assertTrue(response.data!!.any { it.isRegistered })
    }

    @Test
    fun invalidArgumentsAreRejected() = runBlocking {
        val useCases = useCases(MigrationFakeGateway())
        assertEquals(ErrorCode.INVALID_ARGUMENT, useCases.migrateBookmarkTag(" ").error?.code)
        assertEquals(ErrorCode.INVALID_ARGUMENT, useCases.migrateBookmarkTag("old", newTag = "old").error?.code)
    }
}
