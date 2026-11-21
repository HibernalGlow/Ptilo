package org.ptilo.core.application

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.domain.*
import java.io.File

class UseCasesTest {

    private class FakeSettingsRepo : SettingsRepository {
        var current = PtiloSettings()
        override fun load() = current
        override fun save(settings: PtiloSettings) { current = settings }
    }

    private class FakeAccountRepo : AccountRepository {
        var active: AccountSession? = null
        override fun getActiveAccount(): AccountSession? = active
        override fun getAllAccounts(): List<AccountSession> = emptyList()
        override fun saveAndActivate(account: AccountSession) {}
        override fun switchAccount(userId: Long) = false
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) {}
        override fun removeAccount(userId: Long) = false
    }

    private class FakeTaskRepo : TaskRepository {
        private val map = linkedMapOf<String, DownloadTask>()
        override fun saveTask(task: DownloadTask) { map[task.taskId] = task }
        override fun getTask(taskId: String) = map[taskId]
        override fun listTasks(limit: Int, offset: Int) = map.values.drop(offset).take(limit)
        override fun deleteTask(taskId: String) = map.remove(taskId) != null
    }

    private class FakeHistoryRepo : HistoryRepository {
        val entries = mutableListOf<BrowseHistoryEntry>()
        override fun recordVisit(entry: BrowseHistoryEntry) { entries.add(entry) }
        override fun listRecent(limit: Int) = entries.take(limit)
        override fun clearAll() { entries.clear() }
    }

    private class FakePixivGateway : PixivGateway {
        override suspend fun getWalkthroughIllusts(settings: PtiloSettings) = PagedItems(listOf(PixivIllust(id = 1L, title = "Walkthrough")))
        override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?) = PagedItems(listOf(PixivIllust(id = 2L, title = "Rec")))
        override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?) = PagedItems(listOf(PixivIllust(id = 4L, title = "Follow")))
        override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?) = PagedItems(listOf(PixivIllust(id = 5L, title = "Related")))
        override suspend fun getIllustRanking(settings: PtiloSettings, mode: String, date: String?, offset: Int, cursor: String?) = PagedItems(listOf(PixivIllust(id = 3L, title = "Rank")))
        override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long) =
            PixivIllust(id = illustId, title = "Detail", pageUrls = listOf("https://example.com/${illustId}_p0.jpg"))
        override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long) =
            UgoiraMetadata(zipUrl = "https://example.com/ugoira.zip", frames = listOf(UgoiraFrame("000000.jpg", 100)))
        override suspend fun getUserFollowing(settings: PtiloSettings, userId: Long, restrict: String, offset: Int, cursor: String?) =
            PagedItems(listOf(PixivUser(id = 50L, name = "FollowedArtist")))
        override suspend fun searchIllusts(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?) =
            PagedItems(listOf(
                PixivIllust(id = 10L, title = "Human Safe", illustAiType = 1, xRestrict = 0, width = 2000, height = 1000),
                PixivIllust(id = 11L, title = "AI Work", illustAiType = 2, xRestrict = 0, width = 800, height = 800)
            ))
        override suspend fun searchNovels(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?) =
            PagedItems(listOf(PixivNovel(id = 20L, title = "Novel")))
        override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int) =
            PagedItems(listOf(PixivUser(id = 30L, name = "Artist")))
        override suspend fun getUserDetail(settings: PtiloSettings, userId: Long) =
            org.ptilo.core.contracts.UserDetailDto(id = userId, name = "Artist", account = "artist", avatarUrl = "")
        override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) {}
        override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) {}
        override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) {}
        override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) {}
        override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long) = PixivNovel(id = novelId, title = "Novel #$novelId")
        override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long) = NovelContent(novelId, "Novel #$novelId", "Author", "Body text")
        override suspend fun getTrendingIllustTags(settings: PtiloSettings) = emptyList<org.ptilo.core.contracts.TrendingTagDto>()
        override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long) = emptyList<org.ptilo.core.contracts.IllustCommentDto>()
        override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) {}
    }

    @Test
    fun novelVisitsUseTheSameHistoryEntryForCachedAndNetworkReads() = runBlocking {
        val history = FakeHistoryRepo()
        val useCases = PixivUseCases(FakePixivGateway(), FakeAccountRepo(), FakeSettingsRepo(), history)

        assertTrue(useCases.readNovel(42L).ok)
        useCases.recordNovelVisit(42L, "Novel #42", "Author")

        assertEquals(2, history.entries.size)
        history.entries.forEach { entry ->
            assertEquals(42L, entry.workId)
            assertEquals("Novel #42", entry.title)
            assertEquals("Author", entry.authorName)
            assertEquals("novel", entry.workType)
        }
    }

    @Test
    fun novelReadDoesNotRecordHistoryAfterAccountSwitch() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val response = CompletableDeferred<NovelContent>()
        val gateway = object : PixivGateway by FakePixivGateway() {
            override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long): NovelContent {
                started.complete(Unit)
                return response.await()
            }
        }
        val accounts = FakeAccountRepo()
        accounts.active = AccountSession(1, "user", "account", "", "token", "refresh", Long.MAX_VALUE)
        val history = FakeHistoryRepo()
        val useCases = PixivUseCases(gateway, accounts, FakeSettingsRepo(), history)
        val reading = async { useCases.readNovel(42) }
        started.await()
        accounts.active = AccountSession(2, "user", "account", "", "token", "refresh", Long.MAX_VALUE)
        response.complete(NovelContent(42, "Title", "Author", "Body"))

        assertFalse(reading.await().ok)
        assertTrue(history.entries.isEmpty())
    }

    @Test
    fun cancellingNovelReadDoesNotRecordHistory() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val gateway = object : PixivGateway by FakePixivGateway() {
            override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long): NovelContent {
                started.complete(Unit)
                return CompletableDeferred<NovelContent>().await()
            }
        }
        val history = FakeHistoryRepo()
        val useCases = PixivUseCases(gateway, FakeAccountRepo(), FakeSettingsRepo(), history)
        val reading = async { useCases.readNovel(42) }
        started.await()
        reading.cancelAndJoin()

        assertTrue(reading.isCancelled)
        assertTrue(history.entries.isEmpty())
    }

    @Test
    fun testSearchFiltersAndBookmarkAuthGuard() = runBlocking {
        val useCases = PixivUseCases(FakePixivGateway(), FakeAccountRepo(), FakeSettingsRepo(), FakeHistoryRepo())

        val unauthBookmark = useCases.addBookmark(10L)
        assertFalse(unauthBookmark.ok)
        assertEquals(ErrorCode.UNAUTHORIZED, unauthBookmark.error?.code)

        val filtered = useCases.searchIllustrations("test", aiFilter = AiFilterMode.HIDE_AI)
        assertTrue(filtered.ok)
        assertEquals(1, filtered.data?.items?.size)
        assertEquals(10L, filtered.data?.items?.first()?.id)
    }

    @Test
    fun testQueueDownloadAndCancelTask() = runBlocking {
        val taskRepo = FakeTaskRepo()
        val settingsRepo = FakeSettingsRepo()
        val dlGateway = object : DownloadGateway {
            override suspend fun downloadFile(url: String, destPath: String, settings: PtiloSettings, onProgress: (Long, Long) -> Unit) = Result.success(100L)
        }
        val useCases = DownloadAndTaskUseCases(FakePixivGateway(), dlGateway, taskRepo, settingsRepo)
        val queued = useCases.downloadIllustration(99L, executeNow = false)
        assertTrue(queued.ok)
        val taskId = queued.data!!.taskId
        assertEquals("QUEUED", queued.data!!.state)

        val cancelled = useCases.cancelTask(taskId)
        assertTrue(cancelled.ok)
        assertEquals("CANCELLED", cancelled.data!!.state)
    }

    @Test
    fun testSettingsDiagnostics() = runBlocking {
        val diagGateway = object : NetworkDiagnosticsGateway {
            override suspend fun runDiagnostics(settings: PtiloSettings) = DiagnosticReportDto(allSuccess = true, items = emptyList())
        }
        val useCases = SettingsUseCases(FakeSettingsRepo(), diagGateway, FakeAccountRepo())
        val res = useCases.runDiagnostics()
        assertTrue(res.ok)
        assertTrue(res.data!!.allSuccess)
    }
}
