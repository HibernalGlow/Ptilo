package org.ptilo.core.application

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.DownloadSettings
import org.ptilo.core.domain.NovelReaderSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.UgoiraFrame
import org.ptilo.core.domain.UgoiraMediaGateway
import org.ptilo.core.domain.UgoiraMetadata
import org.ptilo.core.domain.download.DefaultTemplates
import org.ptilo.core.domain.download.DownloadNaming
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MediaAndNovelExportTest {

    private lateinit var tempRoot: File

    @Before
    fun setUp() {
        tempRoot = File(System.getProperty("java.io.tmpdir"), "ptilo_media_novel_test_${System.currentTimeMillis()}").also { it.mkdirs() }
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    private class MemorySettingsRepo(initial: PtiloSettings = PtiloSettings()) : SettingsRepository {
        var current: PtiloSettings = initial
        override fun load(): PtiloSettings = current
        override fun save(settings: PtiloSettings) {
            current = settings
        }
    }

    private class MemoryAccountRepo : AccountRepository {
        var active: AccountSession? = null
        override fun getActiveAccount(): AccountSession? = active
        override fun getAllAccounts(): List<AccountSession> = listOfNotNull(active)
        override fun saveAndActivate(account: AccountSession) { active = account }
        override fun switchAccount(userId: Long): Boolean = true
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) {}
        override fun removeAccount(userId: Long): Boolean = true
    }

    private class MemoryHistoryRepo : HistoryRepository {
        override fun recordVisit(entry: org.ptilo.core.domain.BrowseHistoryEntry) {}
        override fun listRecent(limit: Int): List<org.ptilo.core.domain.BrowseHistoryEntry> = emptyList()
        override fun clearAll() {}
    }

    private class FakeGateway : PixivGateway {
        val novels = mutableMapOf<Long, NovelContent>()
        val ugoiras = mutableMapOf<Long, UgoiraMetadata>()

        override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long): NovelContent {
            return novels[novelId] ?: NovelContent(
                novelId = novelId,
                title = "Novel_$novelId",
                authorName = "Author_$novelId",
                text = "Content text of novel #$novelId"
            )
        }

        override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long): UgoiraMetadata {
            return ugoiras[illustId] ?: UgoiraMetadata(
                zipUrl = "https://example.com/ugoira_$illustId.zip",
                frames = listOf(
                    UgoiraFrame("000000.jpg", 100),
                    UgoiraFrame("000001.jpg", 120)
                )
            )
        }

        override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long): PixivIllust = error("Not needed")
        override suspend fun postLike(settings: PtiloSettings, illustId: Long) {}
        override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getWalkthroughIllusts(settings: PtiloSettings): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getIllustRanking(settings: PtiloSettings, mode: String, date: String?, offset: Int, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun searchIllusts(settings: PtiloSettings, query: String, sort: org.ptilo.core.domain.SearchSortType, offset: Int, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun searchNovels(settings: PtiloSettings, query: String, sort: org.ptilo.core.domain.SearchSortType, offset: Int, cursor: String?): PagedItems<PixivNovel> = PagedItems(emptyList())
        override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int): PagedItems<PixivUser> = PagedItems(emptyList())
        override suspend fun getUserDetail(settings: PtiloSettings, userId: Long): org.ptilo.core.contracts.UserDetailDto = error("Not needed")
        override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) {}
        override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) {}
        override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) {}
        override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) {}
        override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long): PixivNovel = error("Not needed")
        override suspend fun getTrendingIllustTags(settings: PtiloSettings): List<org.ptilo.core.contracts.TrendingTagDto> = emptyList()
        override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long): List<org.ptilo.core.contracts.IllustCommentDto> = emptyList()
        override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) {}
        override suspend fun getUserFollowing(settings: PtiloSettings, userId: Long, restrict: String, offset: Int, cursor: String?): PagedItems<PixivUser> = PagedItems(emptyList())
    }

    private class FakeDownloadGateway : DownloadGateway {
        override suspend fun downloadFile(
            url: String,
            destFilePath: String,
            settings: PtiloSettings,
            onProgress: (Long, Long) -> Unit
        ): Result<Long> {
            val file = File(destFilePath)
            file.parentFile?.mkdirs()
            ZipOutputStream(FileOutputStream(file)).use { zos ->
                zos.putNextEntry(ZipEntry("000000.jpg"))
                zos.write("frame0_bytes".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("000001.jpg"))
                zos.write("frame1_bytes".toByteArray())
                zos.closeEntry()
            }
            return Result.success(file.length())
        }
    }

    private class RecordingMediaGateway : UgoiraMediaGateway {
        var lastEncodedGifPath: String? = null
        var lastEncodedWebpPath: String? = null
        var lastEncodedMp4Path: String? = null
        var encodedGifCount = 0
        var encodedWebpCount = 0
        var encodedMp4Count = 0

        override suspend fun encodeGif(
            framesDirPath: String,
            frames: List<UgoiraFrame>,
            destGifPath: String
        ): Result<Long> {
            lastEncodedGifPath = destGifPath
            encodedGifCount++
            val file = File(destGifPath)
            file.parentFile?.mkdirs()
            file.writeText("fake_gif_content")
            return Result.success(file.length())
        }

        override suspend fun encodeWebp(
            framesDirPath: String,
            frames: List<UgoiraFrame>,
            destWebpPath: String
        ): Result<Long> {
            lastEncodedWebpPath = destWebpPath
            encodedWebpCount++
            val file = File(destWebpPath)
            file.parentFile?.mkdirs()
            file.writeText("fake_webp_content")
            return Result.success(file.length())
        }

        override suspend fun encodeMp4(
            framesDirPath: String,
            frames: List<UgoiraFrame>,
            destMp4Path: String
        ): Result<Long> {
            lastEncodedMp4Path = destMp4Path
            encodedMp4Count++
            val file = File(destMp4Path)
            file.parentFile?.mkdirs()
            file.writeText("fake_mp4_content")
            return Result.success(file.length())
        }
    }

    @Test
    fun testDownloadNamingRenderNovelPath() {
        // 1. 默认无扩展名模板，追加 .txt
        val path1 = DownloadNaming.renderNovelPath(
            template = "{id}_{title}",
            id = 12345L,
            title = "My Novel",
            authorName = "Alice",
            authorId = 99L,
            ext = "txt"
        )
        assertEquals("12345_My Novel.txt", path1)

        // 2. Shaft 默认小说模板
        val path2 = DownloadNaming.renderNovelPath(
            template = DefaultTemplates.NOVEL,
            id = 67890L,
            title = "Adventure",
            authorName = "Bob",
            authorId = 88L,
            ext = "txt"
        )
        assertEquals("ShaftNovels/Adventure_ID67890.txt", path2)

        // 3. 自定义模板含 {author} 与 {ext}
        val path3 = DownloadNaming.renderNovelPath(
            template = "{author}/{title}_{id}.{ext}",
            id = 555L,
            title = "Fantasy",
            authorName = "Carol",
            authorId = 77L,
            ext = "md"
        )
        assertEquals("Carol/Fantasy_555.md", path3)

        // 4. 非法字符清理
        val path4 = DownloadNaming.renderNovelPath(
            template = "{id}_{title}",
            id = 777L,
            title = "Re:Zero/Starting*Life?In<Another>World|",
            authorName = "Author",
            authorId = 1L,
            ext = "txt"
        )
        assertFalse(path4.contains(":"))
        assertFalse(path4.contains("*"))
        assertFalse(path4.contains("?"))
        assertFalse(path4.contains("<"))
        assertFalse(path4.contains(">"))
        assertFalse(path4.contains("|"))
        assertTrue(path4.endsWith(".txt"))
    }

    @Test
    fun testDownloadNamingRenderUgoiraPath() {
        // 1. zip 导出：Bucket.UgoiraZip，后缀为 .zip
        val zipPath = DownloadNaming.renderUgoiraPath(
            template = "{id}_{title}",
            id = 1001L,
            title = "Dance",
            authorName = "ArtistA",
            authorId = 10L,
            ext = "zip"
        )
        assertEquals("1001_Dance.zip", zipPath)

        // 2. gif 导出：Bucket.UgoiraGif，后缀为 .gif
        val gifPath = DownloadNaming.renderUgoiraPath(
            template = "{id}_{title}",
            id = 1002L,
            title = "Run",
            authorName = "ArtistB",
            authorId = 20L,
            ext = "gif"
        )
        assertEquals("1002_Run.gif", gifPath)

        // 3. webp 导出：Bucket.UgoiraGif，后缀强制转为 .webp
        val webpPath = DownloadNaming.renderUgoiraPath(
            template = "{id}_{title}",
            id = 1003L,
            title = "Jump",
            authorName = "ArtistC",
            authorId = 30L,
            ext = "webp"
        )
        assertEquals("1003_Jump.webp", webpPath)

        // 4. 模板写死 .gif 时，若 ext 为 zip，通过 forceUgoiraExt 强转为 .zip
        val forceZip = DownloadNaming.renderUgoiraPath(
            template = DefaultTemplates.UGOIRA,
            id = 1004L,
            title = "Spin",
            ext = "zip"
        )
        assertEquals("ShaftImages/Spin_1004.zip", forceZip)

        // 5. 模板写死 .gif 时，若 ext 为 webp，强转为 .webp
        val forceWebp = DownloadNaming.renderUgoiraPath(
            template = DefaultTemplates.UGOIRA,
            id = 1005L,
            title = "Spin",
            ext = "webp"
        )
        assertEquals("ShaftImages/Spin_1005.webp", forceWebp)
    }

    @Test
    fun testNovelExportRouting() = runBlocking {
        val novelDir = File(tempRoot, "novels_custom").also { it.mkdirs() }
        val desktopDir = File(tempRoot, "desktop_downloads").also { it.mkdirs() }
        val gateway = FakeGateway()
        gateway.novels[2001L] = NovelContent(2001L, "RoutingTest", "WriterX", "Hello World Novel")

        // 场景 1: settings.novelPath 配置且非空 -> 保存到 novelPath
        val settingsRepo1 = MemorySettingsRepo(
            PtiloSettings(download = DownloadSettings(novelPath = novelDir.absolutePath))
        )
        val useCases1 = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = MemoryAccountRepo(),
            settingsRepository = settingsRepo1,
            historyRepository = MemoryHistoryRepo()
        )
        val resp1 = useCases1.exportNovel(2001L)
        assertTrue(resp1.ok)
        assertNotNull(resp1.data)
        val file1 = File(resp1.data!!.path)
        assertTrue("文件应在 novelPath 目录下", file1.absolutePath.startsWith(novelDir.absolutePath))
        assertTrue(file1.exists())
        assertEquals("txt", resp1.data!!.format)

        // 场景 2: settings.novelPath 为空，回退到 settings.desktopDownloadDir
        val settingsRepo2 = MemorySettingsRepo(
            PtiloSettings(download = DownloadSettings(novelPath = "", desktopDownloadDir = desktopDir.absolutePath))
        )
        val useCases2 = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = MemoryAccountRepo(),
            settingsRepository = settingsRepo2,
            historyRepository = MemoryHistoryRepo()
        )
        val resp2 = useCases2.exportNovel(2001L)
        assertTrue(resp2.ok)
        val file2 = File(resp2.data!!.path)
        assertTrue("文件应在 desktopDownloadDir 目录下", file2.absolutePath.startsWith(desktopDir.absolutePath))
        assertTrue(file2.exists())

        // 场景 3: 显式 outputDir 优先于 settings
        val explicitDir = File(tempRoot, "explicit_dir").also { it.mkdirs() }
        val resp3 = useCases1.exportNovel(2001L, outputDir = explicitDir.absolutePath)
        assertTrue(resp3.ok)
        val file3 = File(resp3.data!!.path)
        assertTrue("文件应在显式指定的 explicitDir 目录下", file3.absolutePath.startsWith(explicitDir.absolutePath))
        assertTrue(file3.exists())
    }

    @Test
    fun testNovelExportFormatResolution() = runBlocking {
        val exportDir = File(tempRoot, "novels_format").also { it.mkdirs() }
        val gateway = FakeGateway()
        gateway.novels[3001L] = NovelContent(3001L, "MarkdownNovel", "WriterMD", "Chapter 1...")

        // 场景 1: 未传 format，回退到 settings.defaultNovelExportFormat = "md"
        val settingsRepo1 = MemorySettingsRepo(
            PtiloSettings(
                download = DownloadSettings(novelPath = exportDir.absolutePath),
                novelReader = NovelReaderSettings(defaultNovelExportFormat = "md"),
            )
        )
        val useCases1 = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = MemoryAccountRepo(),
            settingsRepository = settingsRepo1,
            historyRepository = MemoryHistoryRepo()
        )
        val resp1 = useCases1.exportNovel(3001L)
        assertTrue(resp1.ok)
        assertEquals("md", resp1.data!!.format)
        val file1 = File(resp1.data!!.path)
        assertTrue(file1.name.endsWith(".md"))
        val content1 = file1.readText()
        assertTrue(content1.startsWith("# MarkdownNovel"))

        // 场景 2: 未传 format 且 settings.defaultNovelExportFormat 为空 -> 兜底 "txt"
        val settingsRepo2 = MemorySettingsRepo(
            PtiloSettings(
                download = DownloadSettings(novelPath = exportDir.absolutePath),
                novelReader = NovelReaderSettings(defaultNovelExportFormat = ""),
            )
        )
        val useCases2 = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = MemoryAccountRepo(),
            settingsRepository = settingsRepo2,
            historyRepository = MemoryHistoryRepo()
        )
        val resp2 = useCases2.exportNovel(3001L)
        assertTrue(resp2.ok)
        assertEquals("txt", resp2.data!!.format)
        val file2 = File(resp2.data!!.path)
        assertTrue(file2.name.endsWith(".txt"))
        val content2 = file2.readText()
        assertTrue(content2.startsWith("标题：MarkdownNovel"))

        // 场景 3: 显式传参 "md" 覆盖 settings.defaultNovelExportFormat = "txt"
        val settingsRepo3 = MemorySettingsRepo(
            PtiloSettings(
                download = DownloadSettings(novelPath = exportDir.absolutePath),
                novelReader = NovelReaderSettings(defaultNovelExportFormat = "txt"),
            )
        )
        val useCases3 = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = MemoryAccountRepo(),
            settingsRepository = settingsRepo3,
            historyRepository = MemoryHistoryRepo()
        )
        val resp3 = useCases3.exportNovel(3001L, format = "md")
        assertTrue(resp3.ok)
        assertEquals("md", resp3.data!!.format)
        assertTrue(File(resp3.data!!.path).name.endsWith(".md"))
    }

    @Test
    fun testUgoiraSaveFormatResolution() = runBlocking {
        val outDir = File(tempRoot, "ugoira_formats").also { it.mkdirs() }
        val gateway = FakeGateway()
        val dlGateway = FakeDownloadGateway()
        val mediaGateway = RecordingMediaGateway()

        // 1. settings.ugoiraSaveFormat = 0 -> 解析为 zip
        val settingsRepo0 = MemorySettingsRepo(
            PtiloSettings(download = DownloadSettings(ugoiraSaveFormat = 0, desktopDownloadDir = outDir.absolutePath))
        )
        val useCases0 = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = MemoryAccountRepo(),
            settingsRepository = settingsRepo0,
            historyRepository = MemoryHistoryRepo(),
            downloadGateway = dlGateway
        )
        val resp0 = useCases0.exportUgoira(4001L, mediaGateway = mediaGateway)
        assertTrue(resp0.ok)
        assertEquals("zip", resp0.data!!.format)
        assertTrue(File(resp0.data!!.path).name.endsWith(".zip"))

        // 2. settings.ugoiraSaveFormat = 1 -> 解析为 gif
        val settingsRepo1 = MemorySettingsRepo(
            PtiloSettings(download = DownloadSettings(ugoiraSaveFormat = 1, desktopDownloadDir = outDir.absolutePath))
        )
        val useCases1 = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = MemoryAccountRepo(),
            settingsRepository = settingsRepo1,
            historyRepository = MemoryHistoryRepo(),
            downloadGateway = dlGateway
        )
        val resp1 = useCases1.exportUgoira(4002L, mediaGateway = mediaGateway)
        assertTrue(resp1.ok)
        assertEquals("gif", resp1.data!!.format)
        assertTrue(File(resp1.data!!.path).name.endsWith(".gif"))
        assertEquals(1, mediaGateway.encodedGifCount)

        // 3. settings.ugoiraSaveFormat = 2 -> 解析为 webp
        val settingsRepo2 = MemorySettingsRepo(
            PtiloSettings(download = DownloadSettings(ugoiraSaveFormat = 2, desktopDownloadDir = outDir.absolutePath))
        )
        val useCases2 = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = MemoryAccountRepo(),
            settingsRepository = settingsRepo2,
            historyRepository = MemoryHistoryRepo(),
            downloadGateway = dlGateway
        )
        val resp2 = useCases2.exportUgoira(4003L, mediaGateway = mediaGateway)
        assertTrue(resp2.ok)
        assertEquals("webp", resp2.data!!.format)
        assertTrue(File(resp2.data!!.path).name.endsWith(".webp"))
        assertEquals(1, mediaGateway.encodedWebpCount)

        // 4. settings.ugoiraSaveFormat = 3 -> 解析为 mp4
        val settingsRepo3 = MemorySettingsRepo(
            PtiloSettings(download = DownloadSettings(ugoiraSaveFormat = 3, desktopDownloadDir = outDir.absolutePath))
        )
        val useCases3 = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = MemoryAccountRepo(),
            settingsRepository = settingsRepo3,
            historyRepository = MemoryHistoryRepo(),
            downloadGateway = dlGateway
        )
        val resp3 = useCases3.exportUgoira(40031L, mediaGateway = mediaGateway)
        assertTrue(resp3.ok)
        assertEquals("mp4", resp3.data!!.format)
        assertTrue(File(resp3.data!!.path).name.endsWith(".mp4"))
        assertEquals(1, mediaGateway.encodedMp4Count)

        // 5. 显式传参 "zip" 覆盖 settings.ugoiraSaveFormat = 1
        val respExplicitZip = useCases1.exportUgoira(4004L, format = "zip", mediaGateway = mediaGateway)
        assertTrue(respExplicitZip.ok)
        assertEquals("zip", respExplicitZip.data!!.format)

        // 6. 显式传参 "mp4" 支持直接导出
        val respExplicitMp4 = useCases1.exportUgoira(40041L, format = "mp4", mediaGateway = mediaGateway)
        assertTrue(respExplicitMp4.ok)
        assertEquals("mp4", respExplicitMp4.data!!.format)

        // 7. 非法格式返回 INVALID_ARGUMENT
        val respInvalid = useCases1.exportUgoira(4005L, format = "unknown_format", mediaGateway = mediaGateway)
        assertFalse(respInvalid.ok)
        assertEquals(ErrorCode.INVALID_ARGUMENT, respInvalid.error?.code)
    }

    @Test
    fun testUgoiraDirectoryRouting() = runBlocking {
        val gifResultDir = File(tempRoot, "gif_results").also { it.mkdirs() }
        val gifZipDir = File(tempRoot, "gif_zips").also { it.mkdirs() }
        val desktopDir = File(tempRoot, "desktop_dl").also { it.mkdirs() }
        val explicitDir = File(tempRoot, "explicit_ugoira").also { it.mkdirs() }

        val gateway = FakeGateway()
        val dlGateway = FakeDownloadGateway()
        val mediaGateway = RecordingMediaGateway()

        val settingsRepo = MemorySettingsRepo(
            PtiloSettings(
                download = DownloadSettings(
                    gifResultPath = gifResultDir.absolutePath,
                    gifZipPath = gifZipDir.absolutePath,
                    desktopDownloadDir = desktopDir.absolutePath,
                ),
            )
        )
        val useCases = PixivUseCases(
            pixivGateway = gateway,
            accountRepository = MemoryAccountRepo(),
            settingsRepository = settingsRepo,
            historyRepository = MemoryHistoryRepo(),
            downloadGateway = dlGateway
        )

        // 1. zip 导出路由至 gifZipPath
        val zipResp = useCases.exportUgoira(5001L, format = "zip", mediaGateway = mediaGateway)
        assertTrue(zipResp.ok)
        assertTrue(zipResp.data!!.path.startsWith(gifZipDir.absolutePath))

        // 2. gif 导出路由至 gifResultPath
        val gifResp = useCases.exportUgoira(5002L, format = "gif", mediaGateway = mediaGateway)
        assertTrue(gifResp.ok)
        assertTrue(gifResp.data!!.path.startsWith(gifResultDir.absolutePath))

        // 3. webp 导出路由至 gifResultPath
        val webpResp = useCases.exportUgoira(5003L, format = "webp", mediaGateway = mediaGateway)
        assertTrue(webpResp.ok)
        assertTrue(webpResp.data!!.path.startsWith(gifResultDir.absolutePath))

        // 4. gifZipPath 为空时，zip 导出回退至 desktopDownloadDir
        settingsRepo.current = settingsRepo.current.let { current -> current.copy(download = current.download.copy(gifZipPath = "")) }
        val zipFallbackResp = useCases.exportUgoira(5004L, format = "zip", mediaGateway = mediaGateway)
        assertTrue(zipFallbackResp.ok)
        assertTrue(zipFallbackResp.data!!.path.startsWith(desktopDir.absolutePath))

        // 5. gifResultPath 为空时，gif 导出回退至 desktopDownloadDir
        settingsRepo.current = settingsRepo.current.let { current -> current.copy(download = current.download.copy(gifResultPath = "")) }
        val gifFallbackResp = useCases.exportUgoira(5005L, format = "gif", mediaGateway = mediaGateway)
        assertTrue(gifFallbackResp.ok)
        assertTrue(gifFallbackResp.data!!.path.startsWith(desktopDir.absolutePath))

        // 6. 显式 outputDir 覆盖所有 settings 路径
        val explicitResp = useCases.exportUgoira(5006L, format = "gif", outputDir = explicitDir.absolutePath, mediaGateway = mediaGateway)
        assertTrue(explicitResp.ok)
        assertTrue(explicitResp.data!!.path.startsWith(explicitDir.absolutePath))
    }
}
