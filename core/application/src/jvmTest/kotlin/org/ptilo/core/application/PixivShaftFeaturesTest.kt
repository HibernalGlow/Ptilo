package org.ptilo.core.application

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.*
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PixivShaftFeaturesTest {

    private class MemoryMuteRepo : MuteRepository {
        private val tags = mutableSetOf<String>()
        private val users = mutableMapOf<Long, String>()
        private val works = mutableSetOf<Pair<Long, String>>()

        override fun addMuteTag(tag: String) { tags.add(tag) }
        override fun removeMuteTag(tag: String): Boolean = tags.remove(tag)
        override fun getMutedTags(): List<MutedTag> = tags.map { MutedTag(it) }
        override fun isTagMuted(tag: String): Boolean = tag in tags

        override fun addMuteUser(userId: Long, userName: String) { users[userId] = userName }
        override fun removeMuteUser(userId: Long): Boolean = users.remove(userId) != null
        override fun getMutedUsers(): List<MutedUser> = users.map { MutedUser(it.key, it.value) }
        override fun isUserMuted(userId: Long): Boolean = userId in users

        override fun addMuteWork(workId: Long, workType: String, title: String) { works.add(workId to workType) }
        override fun removeMuteWork(workId: Long, workType: String): Boolean = works.remove(workId to workType)
        override fun getMutedWorks(workType: String?): List<MutedWork> =
            works.filter { workType == null || it.second == workType }.map { MutedWork(it.first, it.second) }
        override fun isWorkMuted(workId: Long, workType: String): Boolean = (workId to workType) in works
    }

    private class MemoryWatchLaterRepo : WatchLaterRepository {
        private val entries = mutableListOf<WatchLaterEntry>()
        override fun addWatchLater(entry: WatchLaterEntry) {
            entries.removeAll { it.workId == entry.workId && it.workType == entry.workType }
            entries.add(entry)
        }
        override fun removeWatchLater(workId: Long, workType: String): Boolean =
            entries.removeAll { it.workId == workId && it.workType == workType }
        override fun listWatchLater(limit: Int, offset: Int): List<WatchLaterEntry> =
            entries.drop(offset).take(limit)
        override fun isWatchLater(workId: Long, workType: String): Boolean =
            entries.any { it.workId == workId && it.workType == workType }
        override fun clearAll() { entries.clear() }
    }

    private class FakeGatewayWithFeatures : PixivGateway {
        var lastRankingMode: String? = null
        var lastRankingDate: String? = null
        var lastFollowRestrict: String? = null
        var recommendationResponse = NovelRecommendations(PagedItems(emptyList()))
        var lastRecommendationCursor: String? = null

        override suspend fun getWalkthroughIllusts(settings: PtiloSettings) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getNovelRecommendations(settings: PtiloSettings, cursor: String?): NovelRecommendations {
            lastRecommendationCursor = cursor
            return recommendationResponse
        }
        override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?) = PagedItems<PixivIllust>(emptyList())
        override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?) = PagedItems<PixivIllust>(emptyList())

        override suspend fun getIllustRanking(settings: PtiloSettings, mode: String, date: String?, offset: Int, cursor: String?): PagedItems<PixivIllust> {
            lastRankingMode = mode
            lastRankingDate = date
            return PagedItems(
                listOf(
                    PixivIllust(id = 101L, title = "Normal Work", user = PixivUser(id = 1L, name = "Author 1")),
                    PixivIllust(id = 102L, title = "Muted Work", user = PixivUser(id = 2L, name = "Author 2")),
                    PixivIllust(id = 103L, title = "Muted Author Work", user = PixivUser(id = 99L, name = "Bad Author")),
                    PixivIllust(id = 104L, title = "Muted Tag Work", user = PixivUser(id = 3L, name = "Author 3"), tags = listOf(PixivTag(name = "spoiler")))
                )
            )
        }

        override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long): PixivIllust =
            PixivIllust(id = illustId, title = "Detail #$illustId")

        override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long): UgoiraMetadata =
            UgoiraMetadata(
                zipUrl = "https://i.pximg.net/img-zip-ugoira/test.zip",
                frames = listOf(
                    UgoiraFrame("000000.jpg", 100),
                    UgoiraFrame("000001.jpg", 120)
                )
            )

        override suspend fun searchIllusts(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?): PagedItems<PixivIllust> =
            PagedItems(
                listOf(
                    PixivIllust(id = 201L, title = "Search Match 1", user = PixivUser(id = 10L, name = "Artist 1")),
                    PixivIllust(id = 202L, title = "Search Match 2 (Muted Tag)", user = PixivUser(id = 11L, name = "Artist 2"), tags = listOf(PixivTag(name = "bad_tag")))
                )
            )

        override suspend fun searchNovels(settings: PtiloSettings, query: String, sort: SearchSortType, offset: Int, cursor: String?): PagedItems<PixivNovel> =
            PagedItems(
                listOf(
                    PixivNovel(id = 301L, title = "Novel 1", user = PixivUser(id = 20L, name = "Writer 1")),
                    PixivNovel(id = 302L, title = "Novel 2", user = PixivUser(id = 21L, name = "Writer 2"), tags = listOf(PixivTag(name = "bad_tag")))
                )
            )

        override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int): PagedItems<PixivUser> =
            PagedItems(emptyList())

        override suspend fun getUserDetail(settings: PtiloSettings, userId: Long): org.ptilo.core.contracts.UserDetailDto =
            org.ptilo.core.contracts.UserDetailDto(id = userId, name = "User $userId", account = "user$userId", avatarUrl = "")

        override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) {
            lastFollowRestrict = restrict
        }

        override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) {}
        override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?): PagedItems<PixivIllust> =
            PagedItems(emptyList())

        override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) {}
        override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) {}
        override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?): PagedItems<PixivIllust> =
            PagedItems(emptyList())

        override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long): PixivNovel =
            PixivNovel(id = novelId, title = "Novel #$novelId")

        override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long): NovelContent =
            NovelContent(novelId, "Novel #$novelId", "Writer", "Body")

        override suspend fun getUserFollowing(settings: PtiloSettings, userId: Long, restrict: String, offset: Int, cursor: String?): PagedItems<PixivUser> =
            PagedItems(listOf(PixivUser(id = 501L, name = "Following Artist", account = "artist501")))

        override suspend fun getNovelMarkers(settings: PtiloSettings, cursor: String?): PagedItems<MarkedNovel> =
            PagedItems(
                listOf(
                    MarkedNovel(
                        novel = PixivNovel(id = 401L, title = "Marked Book", user = PixivUser(id = 30L, name = "Author 30")),
                        marker = NovelMarker(novelId = 401L, page = 3)
                    )
                )
            )

        override suspend fun addNovelMarker(settings: PtiloSettings, novelId: Long, page: Int) {}
        override suspend fun deleteNovelMarker(settings: PtiloSettings, novelId: Long) {}

        override suspend fun getTrendingIllustTags(settings: PtiloSettings): List<org.ptilo.core.contracts.TrendingTagDto> = emptyList()
        override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long): List<org.ptilo.core.contracts.IllustCommentDto> = emptyList()
        override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) {}
    }

    private class FakeActiveAccountRepo : AccountRepository {
        var active = AccountSession(
            userId = 9999L,
            userName = "TestUser",
            userAccount = "testuser",
            avatarUrl = "",
            accessToken = "mock_token",
            refreshToken = "mock_refresh",
            expiresAt = System.currentTimeMillis() + 3600000L,
            isActive = true
        )
        override fun getActiveAccount(): AccountSession? = active
        override fun getAllAccounts(): List<AccountSession> = listOf(active)
        override fun saveAndActivate(account: AccountSession) { active = account }
        override fun switchAccount(userId: Long) = true
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) {}
        override fun removeAccount(userId: Long) = true
    }

    private class SimpleSettingsRepo : SettingsRepository {
        var settings = PtiloSettings()
        override fun load(): PtiloSettings = settings
        override fun save(settings: PtiloSettings) { this.settings = settings }
    }

    private class SimpleHistoryRepo : HistoryRepository {
        override fun recordVisit(entry: BrowseHistoryEntry) {}
        override fun listRecent(limit: Int): List<BrowseHistoryEntry> = emptyList()
        override fun clearAll() {}
    }

    @Test
    fun translatedWorkTagsKeepDistinctSearchNames() {
        val useCases = PixivUseCases(FakeGatewayWithFeatures(), FakeActiveAccountRepo(), SimpleSettingsRepo(), SimpleHistoryRepo())
        val tags = listOf(
            PixivTag("ねこ", "猫"),
            PixivTag("ネコ", "猫"),
            PixivTag("風景", " "),
            PixivTag("背景"),
            PixivTag("", "无原名")
        )
        val expected = listOf(WorkTagDto("ねこ", "猫"), WorkTagDto("ネコ", "猫"), WorkTagDto("風景", " "), WorkTagDto("背景"))
        val illust = with(useCases) { PixivIllust(tags = tags).toSummaryDto() }
        val novel = with(useCases) { PixivNovel(tags = tags).toSummaryDto() }

        val legacyLabels = listOf("猫", "猫", "背景", "无原名")
        assertEquals(legacyLabels, illust.tags)
        assertEquals(legacyLabels, novel.tags)
        assertEquals(expected, illust.tagDetails)
        assertEquals(expected, novel.tagDetails)
        assertEquals(listOf("猫", "猫", "風景", "背景"), novel.tagDetails.map { it.displayName })
        assertEquals(expected, novel.toRecommendationSnapshot().toNovelSummaryFromSnapshot().tagDetails)
    }

    @Test
    fun testUgoiraMetadataAndDownloadFrames() = runBlocking {
        val gateway = FakeGatewayWithFeatures()
        val accountRepo = FakeActiveAccountRepo()
        val settingsRepo = SimpleSettingsRepo()
        val historyRepo = SimpleHistoryRepo()

        val downloadGateway = object : DownloadGateway {
            override suspend fun downloadFile(url: String, destPath: String, settings: PtiloSettings, onProgress: (Long, Long) -> Unit): Result<Long> {
                val destFile = File(destPath)
                // 生成一个内含两帧模拟 jpg 文件的 zip
                destFile.parentFile.mkdirs()
                ZipOutputStream(FileOutputStream(destFile)).use { zos ->
                    zos.putNextEntry(ZipEntry("000000.jpg"))
                    zos.write("frame0".toByteArray())
                    zos.closeEntry()
                    zos.putNextEntry(ZipEntry("000001.jpg"))
                    zos.write("frame1".toByteArray())
                    zos.closeEntry()
                }
                return Result.success(destFile.length())
            }
        }

        val useCases = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = accountRepo,
            settingsRepository = settingsRepo,
            historyRepository = historyRepo,
            downloadGateway = downloadGateway
        )

        // 1. 获取元数据
        val metaResp = useCases.getUgoiraMetadata(123456L)
        assertTrue(metaResp.ok)
        assertEquals(2, metaResp.data!!.frames.size)
        assertEquals(100, metaResp.data!!.frames[0].delay)
        assertEquals("000000.jpg", metaResp.data!!.frames[0].file)

        // 2. 解包下载分帧
        val tempDir = File.createTempFile("ugoira_test_out_", "").apply { delete(); mkdirs() }
        try {
            val dlResp = useCases.downloadUgoiraFrames(123456L, tempDir.absolutePath)
            assertTrue(dlResp.ok)
            assertEquals("ugoira_frames", dlResp.data!!.format)
            assertTrue(File(tempDir, "000000.jpg").exists())
            assertTrue(File(tempDir, "000001.jpg").exists())
            assertEquals("frame0", File(tempDir, "000000.jpg").readText())
            assertEquals("frame1", File(tempDir, "000001.jpg").readText())
            assertFalse(File(tempDir, "ugoira_123456_tmp.zip").exists()) // 临时 zip 已清理
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testMuteSystemAndFeedFiltering() = runBlocking {
        val gateway = FakeGatewayWithFeatures()
        val accountRepo = FakeActiveAccountRepo()
        val settingsRepo = SimpleSettingsRepo()
        val historyRepo = SimpleHistoryRepo()
        val muteRepo = MemoryMuteRepo()

        val useCases = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = accountRepo,
            settingsRepository = settingsRepo,
            historyRepository = historyRepo,
            muteRepository = muteRepo
        )

        // 屏蔽操作测试
        assertTrue(useCases.addMuteTag("spoiler").ok)
        assertTrue(useCases.addMuteUser(99L, "Bad Author").ok)
        assertTrue(useCases.addMuteWork(102L, "illust", "Muted Work").ok)

        assertTrue(useCases.isMuted(workId = 102L, workType = "illust").data == true)
        assertTrue(useCases.isMuted(userId = 99L).data == true)
        assertTrue(useCases.isMuted(tags = listOf("spoiler")).data == true)
        assertFalse(useCases.isMuted(workId = 101L, userId = 1L, tags = listOf("clean")).data == true)

        // 排行榜列表过滤测试
        val unfilteredRanking = useCases.getRankingFeed(mode = "day", filterMuted = false)
        assertTrue(unfilteredRanking.ok)
        assertEquals(4, unfilteredRanking.data!!.items.size)

        val filteredRanking = useCases.getRankingFeed(mode = "day", filterMuted = true)
        assertTrue(filteredRanking.ok)
        // 4条中有3条命中屏蔽(作品102、作者99、标签spoiler)，应仅剩 101
        assertEquals(1, filteredRanking.data!!.items.size)
        assertEquals(101L, filteredRanking.data!!.items.first().id)

        // 搜索过滤测试
        useCases.addMuteTag("bad_tag")
        val filteredSearch = useCases.searchIllustrations("test", filterMuted = true)
        assertTrue(filteredSearch.ok)
        assertEquals(1, filteredSearch.data!!.items.size)
        assertEquals(201L, filteredSearch.data!!.items.first().id)

        // 小说搜索过滤测试
        val filteredNovelSearch = useCases.searchNovels("test", filterMuted = true)
        assertTrue(filteredNovelSearch.ok)
        assertEquals(1, filteredNovelSearch.data!!.items.size)
        assertEquals(301L, filteredNovelSearch.data!!.items.first().id)

        // 移除屏蔽测试
        assertTrue(useCases.removeMuteTag("spoiler").ok)
        assertTrue(useCases.removeMuteUser(99L).ok)
        assertTrue(useCases.removeMuteWork(102L, "illust").ok)
        assertEquals(1, useCases.getMutedTags().data!!.size) // bad_tag 仍保留
    }

    @Test
    fun recommendationFilterAppliesToBothListsWithoutLosingCursor() = runBlocking {
        val gateway = FakeGatewayWithFeatures().apply {
            recommendationResponse = NovelRecommendations(
                PagedItems(listOf(PixivNovel(id = 1), PixivNovel(id = 2)), "next"),
                listOf(PixivNovel(id = 3), PixivNovel(id = 4, user = PixivUser(id = 10)))
            )
        }
        val settings = SimpleSettingsRepo().apply { this.settings = PtiloSettings(browsing = BrowsingSettings(filterMutedInFeeds = true)) }
        val muted = MemoryMuteRepo().apply {
            addMuteWork(2, "novel", "Blocked work")
            addMuteUser(10, "Blocked author")
        }
        val useCases = PixivUseCases(gateway, FakeActiveAccountRepo(), settings, SimpleHistoryRepo(), muted)

        val first = useCases.loadNovelRecommendations()
        assertEquals(listOf(1L), first.page.items.map { it.id })
        assertEquals(listOf(3L), first.rankingPreview.map { it.id })
        assertEquals("next", first.page.nextCursor)

        val append = useCases.loadNovelRecommendations(first.page.nextCursor)
        assertEquals("next", gateway.lastRecommendationCursor)
        assertTrue(append.rankingPreview.isEmpty())
    }

    @Test
    fun testRankingModesAndHistoricalDate() = runBlocking {
        val gateway = FakeGatewayWithFeatures()
        val accountRepo = FakeActiveAccountRepo()
        val settingsRepo = SimpleSettingsRepo()
        val historyRepo = SimpleHistoryRepo()

        val useCases = PixivUseCases(gateway, accountRepo, settingsRepo, historyRepo)

        // 验证 Shaft 模式支持
        val modes = listOf(
            "day_manga", "week_manga", "month_manga",
            "day_r18", "day_male_r18", "day_female_r18",
            "week_r18", "week_r18g"
        )
        for (mode in modes) {
            val resp = useCases.getRankingFeed(mode = mode, date = "2024-06-01")
            assertTrue(resp.ok)
            assertEquals(mode, gateway.lastRankingMode)
            assertEquals("2024-06-01", gateway.lastRankingDate)
        }

        // 枚举转换测试
        assertEquals(RankingMode.DAY_MANGA, RankingMode.fromApiValue("day_manga"))
        assertEquals(RankingMode.WEEK_R18G, RankingMode.fromApiValue("week_r18g"))
        assertEquals(RankingMode.DAY, RankingMode.fromApiValue("non_existent"))
    }

    @Test
    fun testWatchLaterUseCases() = runBlocking {
        val gateway = FakeGatewayWithFeatures()
        val accountRepo = FakeActiveAccountRepo()
        val settingsRepo = SimpleSettingsRepo()
        val historyRepo = SimpleHistoryRepo()
        val wlRepo = MemoryWatchLaterRepo()

        val useCases = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = accountRepo,
            settingsRepository = settingsRepo,
            historyRepository = historyRepo,
            watchLaterRepository = wlRepo
        )

        assertFalse(useCases.isWatchLater(555L).data == true)

        val addRes = useCases.addWatchLater(555L, "illust", "Sky", "Artist", "http://cover.jpg")
        assertTrue(addRes.ok)
        assertTrue(useCases.isWatchLater(555L).data == true)

        val list = useCases.listWatchLater()
        assertTrue(list.ok)
        assertEquals(1, list.data!!.size)
        assertEquals(555L, list.data!!.first().workId)

        val rmRes = useCases.removeWatchLater(555L)
        assertTrue(rmRes.ok)
        assertFalse(useCases.isWatchLater(555L).data == true)
        assertTrue(useCases.listWatchLater().data!!.isEmpty())
    }

    @Test
    fun testSocialFollowingAndPrivateFollow() = runBlocking {
        val gateway = FakeGatewayWithFeatures()
        val accountRepo = FakeActiveAccountRepo()
        val settingsRepo = SimpleSettingsRepo()
        val historyRepo = SimpleHistoryRepo()

        val useCases = PixivUseCases(gateway, accountRepo, settingsRepo, historyRepo)

        // 关注列表
        val followings = useCases.getFollowingUsers(restrict = "private")
        assertTrue(followings.ok)
        assertEquals(1, followings.data!!.items.size)
        assertEquals(501L, followings.data!!.items.first().id)

        // 私密关注
        val followResp = useCases.followUser(502L, restrict = "private")
        assertTrue(followResp.ok)
        assertEquals("private", gateway.lastFollowRestrict)
    }

    @Test
    fun testNovelMarkersAndLocalTxtParsing() = runBlocking {
        val gateway = FakeGatewayWithFeatures()
        val accountRepo = FakeActiveAccountRepo()
        val settingsRepo = SimpleSettingsRepo()
        val historyRepo = SimpleHistoryRepo()

        val useCases = PixivUseCases(gateway, accountRepo, settingsRepo, historyRepo)

        // 小说书签同步
        val markers = useCases.getNovelMarkers()
        assertTrue(markers.ok)
        assertEquals(1, markers.data!!.items.size)
        assertEquals(401L, markers.data!!.items.first().novel.id)
        assertEquals(3, markers.data!!.items.first().marker.page)

        assertTrue(useCases.addNovelMarker(401L, 4).ok)
        assertTrue(useCases.removeNovelMarker(401L).ok)

        // 本地文本解析测试
        val rawPixivNovel = """
            [chapter:第一章 启程]
            这是一个[[rb:旅人 > たびびと]]的开始。
            [pixivimage:12345]
            [newpage]
            [chapter:第二章 宿命]
            [jump:1]
            [uploadedimage:999]
            故事继续。
        """.trimIndent()

        val parsed = useCases.parseNovelText(rawPixivNovel, title = "幻想物语", author = "小明")
        assertTrue(parsed.ok)
        val doc = parsed.data!!
        assertEquals("幻想物语", doc.title)
        assertEquals("小明", doc.author)
        assertEquals(2, doc.chapters.size)
        assertEquals("第一章 启程", doc.chapters[0].title)
        assertTrue(doc.chapters[0].text.contains("旅人(たびびと)"))
        assertEquals("第二章 宿命", doc.chapters[1].title)

        // Markdown 格式输出测试
        val md = NovelTextParser.toMarkdown(rawPixivNovel, title = "幻想物语", author = "小明")
        assertTrue(md.contains("# 幻想物语"))
        assertTrue(md.contains("## 第一章 启程"))
        assertTrue(md.contains("<ruby>旅人<rt>たびびと</rt></ruby>"))
        assertTrue(md.contains("---"))
    }
}
