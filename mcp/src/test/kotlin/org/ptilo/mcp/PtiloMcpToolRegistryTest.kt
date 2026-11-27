package org.ptilo.mcp

import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.application.*
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.domain.*

class PtiloMcpToolRegistryTest {

    @Test
    fun testMcpToolRegistryListsCoreTools() {
        val settingsRepo = object : SettingsRepository {
            override fun load() = PtiloSettings()
            override fun save(settings: PtiloSettings) {}
        }
        val accountRepo = object : AccountRepository {
            override fun getActiveAccount(): AccountSession? = null
            override fun getAllAccounts(): List<AccountSession> = emptyList()
            override fun saveAndActivate(account: AccountSession) {}
            override fun switchAccount(userId: Long) = false
            override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) {}
            override fun removeAccount(userId: Long) = false
        }
        val taskRepo = object : TaskRepository {
            override fun saveTask(task: DownloadTask) {}
            override fun getTask(taskId: String): DownloadTask? = null
            override fun listTasks(limit: Int, offset: Int): List<DownloadTask> = emptyList()
            override fun deleteTask(taskId: String) = false
        }
        val historyRepo = object : HistoryRepository {
            override fun recordVisit(entry: BrowseHistoryEntry) {}
            override fun listRecent(limit: Int): List<BrowseHistoryEntry> = emptyList()
            override fun clearAll() {}
        }
        val authGateway = object : AuthGateway {
            override fun createPkceSession() = "" to ""
            override fun exchangeCode(settings: PtiloSettings, codeOrUrl: String, codeVerifier: String) = Result.failure<AccountSession>(UnsupportedOperationException())
            override fun refreshToken(settings: PtiloSettings, refreshToken: String) = Result.failure<AccountSession>(UnsupportedOperationException())
        }
        val pixivGateway = object : PixivGateway {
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
            override suspend fun getUserDetail(settings: PtiloSettings, userId: Long) =
                org.ptilo.core.contracts.UserDetailDto(id = userId, name = "", account = "", avatarUrl = "")
            override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) {}
            override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) {}
            override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?) = PagedItems<PixivIllust>(emptyList())
            override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) {}
            override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) {}
            override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?) = PagedItems<PixivIllust>(emptyList())
            override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long) = PixivNovel()
            override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long) = NovelContent(0L, "", "", "")
            override suspend fun getTrendingIllustTags(settings: PtiloSettings) = emptyList<org.ptilo.core.contracts.TrendingTagDto>()
            override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long) = emptyList<org.ptilo.core.contracts.IllustCommentDto>()
            override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) {}
            override suspend fun getUserFollowing(settings: PtiloSettings, userId: Long, restrict: String, offset: Int, cursor: String?) = PagedItems<PixivUser>(emptyList())
        }
        val dlGateway = object : DownloadGateway {
            override suspend fun downloadFile(url: String, destPath: String, settings: PtiloSettings, onProgress: (Long, Long) -> Unit) = Result.success(0L)
        }
        val diagGateway = object : NetworkDiagnosticsGateway {
            override suspend fun runDiagnostics(settings: PtiloSettings) = DiagnosticReportDto(true, emptyList())
        }

        val registry = PtiloMcpToolRegistry(
            AuthUseCases(authGateway, accountRepo, settingsRepo),
            PixivUseCases(pixivGateway, accountRepo, settingsRepo, historyRepo),
            DownloadAndTaskUseCases(pixivGateway, dlGateway, taskRepo, settingsRepo),
            SettingsUseCases(settingsRepo, diagGateway, accountRepo)
        )
        val names = registry.listToolSpecs().map { it.name }
        assertTrue("search_illustrations" in names)
        assertTrue("download_illustration" in names)
        assertTrue("read_novel" in names)
        // Verify new MCP tools
        assertTrue("export_ugoira" in names)
        assertTrue("list_mutes" in names)
        assertTrue("add_mute" in names)
        assertTrue("remove_mute" in names)
        assertTrue("get_following_users" in names)
        assertTrue("list_watch_later" in names)
        assertTrue("add_watch_later" in names)
        assertTrue("remove_watch_later" in names)
        assertTrue("list_bookmark_tags" in names)
        assertTrue("list_bookmarks_by_tag" in names)
        assertTrue("rename_bookmark_tag" in names)
        assertTrue("delete_bookmark_tag" in names)
        assertTrue("preset_rank" in names)
        val searchSpec = registry.listToolSpecs().first { it.name == "search_illustrations" }
        assertTrue(searchSpec.cliEquivalent.contains("--type"))
        assertTrue(searchSpec.cliEquivalent.contains("ugoira"))
    }
}
