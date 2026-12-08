package org.ptilo.core.application

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.DownloadTask
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivTag
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.DownloadSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.UgoiraMetadata
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.download.OverwritePolicy
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.max

class DownloadUseCasesTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private class TestSettingsRepo(initial: PtiloSettings = PtiloSettings()) : SettingsRepository {
        var current: PtiloSettings = initial
        override fun load(): PtiloSettings = current
        override fun save(settings: PtiloSettings) {
            current = settings
        }
    }

    private class TestTaskRepo : TaskRepository {
        val tasks = ConcurrentHashMap<String, DownloadTask>()
        override fun saveTask(task: DownloadTask) {
            tasks[task.taskId] = task
        }
        override fun getTask(taskId: String): DownloadTask? = tasks[taskId]
        override fun listTasks(limit: Int, offset: Int): List<DownloadTask> =
            tasks.values.drop(offset).take(limit)
        override fun deleteTask(taskId: String): Boolean = tasks.remove(taskId) != null
    }

    private class TestFileSystem : PlatformFileSystem {
        val files = ConcurrentHashMap<String, Long>()
        val dirs = ConcurrentHashMap.newKeySet<String>()

        override fun defaultDownloadsDir(): String = "/mock/downloads"
        override fun defaultNovelsDir(): String = "/mock/novels"
        override fun defaultUgoiraDir(illustId: Long): String = "/mock/ugoira/$illustId"
        override fun defaultPluginsDir(): String = "/mock/plugins"
        override fun defaultConfigDir(): String = "/mock/config"

        override fun ensureDirectory(path: String): String {
            dirs.add(path)
            return path
        }

        override fun joinPath(parent: String, child: String): String {
            val p = parent.trimEnd('/', '\\')
            val c = child.trimStart('/', '\\')
            return if (p.isEmpty()) c else "$p/$c"
        }

        override fun parentPath(path: String): String? {
            val idx = path.lastIndexOf('/')
            return if (idx > 0) path.substring(0, idx) else null
        }

        override fun fileName(path: String): String = path.substringAfterLast('/')
        override fun exists(path: String): Boolean = files.containsKey(path) || dirs.contains(path)
        override fun fileSize(path: String): Long = files[path] ?: 0L

        override fun readText(path: String): String = ""
        override fun writeText(path: String, content: String): Long = content.length.toLong()
        override fun readBytes(path: String): ByteArray = ByteArray(0)
        override fun writeBytes(path: String, bytes: ByteArray): Long = bytes.size.toLong()
        override fun copyFile(sourcePath: String, destPath: String): Long {
            val size = files[sourcePath] ?: 0L
            files[destPath] = size
            return size
        }
        override fun deleteFile(path: String): Boolean = files.remove(path) != null
        override fun deleteRecursively(path: String): Boolean = true
        override fun createTempFilePath(prefix: String, suffix: String): String = "/mock/tmp/$prefix$suffix"
        override fun createTempDirPath(prefix: String): String = "/mock/tmp/$prefix"
        override fun extractZipSafely(zipPath: String, targetDirPath: String): Long = 0L
    }

    private class TestPixivGateway : PixivGateway {
        val illusts = mutableMapOf<Long, PixivIllust>()
        val likedIllusts = mutableListOf<Long>()

        override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long): PixivIllust {
            return illusts[illustId] ?: error("Illust #$illustId not found")
        }

        override suspend fun postLike(settings: PtiloSettings, illustId: Long) {
            likedIllusts.add(illustId)
        }

        override suspend fun getUserIllusts(
            settings: PtiloSettings,
            userId: Long,
            offset: Int,
            cursor: String?
        ): PagedItems<PixivIllust> {
            val matching = illusts.values.filter { it.user.id == userId }
            return PagedItems(items = matching)
        }

        override suspend fun getWalkthroughIllusts(settings: PtiloSettings): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getIllustRanking(settings: PtiloSettings, mode: String, date: String?, offset: Int, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long): UgoiraMetadata = error("Not needed")
        override suspend fun searchIllusts(settings: PtiloSettings, query: String, sort: org.ptilo.core.domain.SearchSortType, offset: Int, cursor: String?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun searchNovels(settings: PtiloSettings, query: String, sort: org.ptilo.core.domain.SearchSortType, offset: Int, cursor: String?): PagedItems<org.ptilo.core.domain.PixivNovel> = PagedItems(emptyList())
        override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int): PagedItems<PixivUser> = PagedItems(emptyList())
        override suspend fun getUserDetail(settings: PtiloSettings, userId: Long): org.ptilo.core.contracts.UserDetailDto = error("Not needed")
        override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) {}
        override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) {}
        override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) {}
        override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) {}
        override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?): PagedItems<PixivIllust> = PagedItems(emptyList())
        override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long): org.ptilo.core.domain.PixivNovel = error("Not needed")
        override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long): org.ptilo.core.domain.NovelContent = error("Not needed")
        override suspend fun getTrendingIllustTags(settings: PtiloSettings): List<org.ptilo.core.contracts.TrendingTagDto> = emptyList()
        override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long): List<org.ptilo.core.contracts.IllustCommentDto> = emptyList()
        override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) {}
        override suspend fun getUserFollowing(settings: PtiloSettings, userId: Long, restrict: String, offset: Int, cursor: String?): PagedItems<PixivUser> = PagedItems(emptyList())
    }

    private class ConcurrencyTrackingDownloadGateway(
        private val fileSystem: TestFileSystem,
        private val perFileDelayMs: Long = 40L,
        private val failureOnUrl: String? = null
    ) : DownloadGateway {
        val activeConcurrency = AtomicInteger(0)
        val peakConcurrency = AtomicInteger(0)
        val downloadedUrls = mutableListOf<String>()
        val destPaths = mutableListOf<String>()

        override suspend fun downloadFile(
            url: String,
            destPath: String,
            settings: PtiloSettings,
            onProgress: (Long, Long) -> Unit
        ): Result<Long> {
            if (failureOnUrl != null && url == failureOnUrl) {
                return Result.failure(RuntimeException("Simulated network failure on $url"))
            }
            val current = activeConcurrency.incrementAndGet()
            peakConcurrency.updateAndGet { max(it, current) }
            onProgress(256L, 1024L)
            delay(perFileDelayMs)
            onProgress(1024L, 1024L)
            fileSystem.files[destPath] = 1024L
            synchronized(downloadedUrls) {
                downloadedUrls.add(url)
                destPaths.add(destPath)
            }
            activeConcurrency.decrementAndGet()
            return Result.success(1024L)
        }
    }

    @Test
    fun sharedFreyaReusePreservesCustomPathCategorizationAndRegistersIndex() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val urls = listOf("https://i.pximg.net/42_p0.jpg", "https://i.pximg.net/42_p1.png")
        val rossiSharedPage0 = "/mock/.freya/shared/downloads/pixiv/42/42_p0.jpg"
        fs.files[rossiSharedPage0] = 17L
        pixiv.illusts[42L] = PixivIllust(
            id = 42L,
            title = "Shared",
            xRestrict = 1,
            user = PixivUser(id = 10L, name = "Artist"),
            pageUrls = urls,
        )
        val delegate = ConcurrencyTrackingDownloadGateway(fs, perFileDelayMs = 0L)
        val registered = mutableMapOf<Int, String>()
        val gateway = object : DownloadGateway by delegate {
            override suspend fun findSharedIllustrationPage(illustId: Long, pageIndex: Int, url: String): String? {
                assertEquals(42L, illustId)
                return if (pageIndex == 0) rossiSharedPage0 else null
            }

            override suspend fun registerSharedIllustrationPage(illustId: Long, pageIndex: Int, path: String) {
                assertEquals(42L, illustId)
                registered[pageIndex] = path
            }
        }
        val settingsRepo = TestSettingsRepo(
            PtiloSettings(
                download = DownloadSettings(
                    desktopDownloadDir = "/custom/ptilo",
                    r18DivideSave = true,
                    saveForSeparateAuthorStatus = 1,
                ),
            ),
        )
        val useCases = DownloadAndTaskUseCases(pixiv, gateway, TestTaskRepo(), settingsRepo, fs)
        val result = useCases.downloadIllustration(42L)
        assertTrue(result.ok)
        val expectedPaths = listOf(
            "/custom/ptilo/Artist_10/R-18/42_Shared_p1.jpg",
            "/custom/ptilo/Artist_10/R-18/42_Shared_p2.png",
        )
        assertEquals(expectedPaths, result.data?.files?.map { it.path })
        // Page 0 was reused locally from Rossi's shared download without hitting the network.
        assertEquals(listOf(urls.last()), delegate.downloadedUrls)
        assertEquals(17L, fs.files[expectedPaths[0]])
        // Both custom categorized paths are registered in the Freya shared index for Rossi.
        assertEquals(mapOf(0 to expectedPaths[0], 1 to expectedPaths[1]), registered)

        // Explicit export directory stays separate and does not overwrite the shared index.
        registered.clear()
        val exported = useCases.downloadIllustration(42L, outputDir = "/mock/export")
        assertTrue(exported.ok)
        assertTrue(exported.data!!.files.all { it.path.startsWith("/mock/export/") })
        assertTrue(registered.isEmpty())
    }

    @Test
    fun testConcurrentDownloadsMultiPageThrottling() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val taskRepo = TestTaskRepo()
        val settingsRepo = TestSettingsRepo(PtiloSettings(download = DownloadSettings(downloadConcurrentTasks = 2)))
        val dlGateway = ConcurrencyTrackingDownloadGateway(fs, perFileDelayMs = 50L)

        val pages = (0..5).map { "https://i.pximg.net/img-original/img/2026/11/20/00/00/00/1001_p$it.jpg" }
        pixiv.illusts[1001L] = PixivIllust(
            id = 1001L,
            title = "MultiPageWork",
            user = PixivUser(id = 10L, name = "ArtistA"),
            pageUrls = pages
        )

        val useCases = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepo, fs)
        val resp = useCases.downloadIllustration(1001L)

        assertTrue(resp.ok)
        val dto = resp.data
        assertNotNull(dto)
        assertEquals("COMPLETED", dto?.state)
        assertEquals(6, dto?.files?.size)
        // Semaphore throttles to 2: peak concurrency must be exactly 2
        assertEquals(2, dlGateway.peakConcurrency.get())
        assertEquals(0, dlGateway.activeConcurrency.get())
        assertEquals(6, dlGateway.downloadedUrls.size)
        assertEquals(6 * 1024L, dto?.downloadedBytes)
    }

    @Test
    fun testConcurrentDownloadsUserIllustrationsBatch() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val taskRepo = TestTaskRepo()
        val settingsRepo = TestSettingsRepo(PtiloSettings(download = DownloadSettings(downloadConcurrentTasks = 3)))
        val dlGateway = ConcurrencyTrackingDownloadGateway(fs, perFileDelayMs = 40L)

        val userId = 202L
        for (i in 1..6) {
            val id = 2000L + i
            pixiv.illusts[id] = PixivIllust(
                id = id,
                title = "Work$i",
                user = PixivUser(id = userId, name = "BatchAuthor"),
                pageUrls = listOf("https://i.pximg.net/img/$id.jpg")
            )
        }

        val useCases = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepo, fs)
        val resp = useCases.downloadUserIllustrations(userId = userId, limit = 10)

        assertTrue(resp.ok)
        val items = resp.data?.items
        assertNotNull(items)
        assertEquals(6, items?.size)
        // Concurrency must not exceed configured downloadConcurrentTasks = 3
        assertTrue(dlGateway.peakConcurrency.get() in 2..3)
        assertEquals(0, dlGateway.activeConcurrency.get())
    }

    @Test
    fun testDirectoryRoutingR18Splitting() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val taskRepo = TestTaskRepo()
        val dlGateway = ConcurrencyTrackingDownloadGateway(fs, perFileDelayMs = 0L)

        val r18Illust = PixivIllust(
            id = 3001L,
            title = "R18Art",
            xRestrict = 1,
            user = PixivUser(id = 55L, name = "ArtistR18"),
            pageUrls = listOf("https://i.pximg.net/r18.jpg")
        )
        pixiv.illusts[3001L] = r18Illust

        // 1. With r18DivideSave = false -> base dir only
        val settingsRepo1 = TestSettingsRepo(PtiloSettings(
            download = DownloadSettings(r18DivideSave = false, saveForSeparateAuthorStatus = 0, desktopDownloadDir = "/base/downloads"),
        ))
        val useCases1 = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepo1, fs)
        val resp1 = useCases1.downloadIllustration(3001L)
        assertTrue(resp1.ok)
        val path1 = resp1.data!!.files.first().path
        assertFalse(path1.contains("/R-18/"))
        assertTrue(path1.startsWith("/base/downloads/"))

        // 2. With r18DivideSave = true -> subfolder R-18
        val settingsRepo2 = TestSettingsRepo(PtiloSettings(
            download = DownloadSettings(r18DivideSave = true, saveForSeparateAuthorStatus = 0, desktopDownloadDir = "/base/downloads"),
        ))
        val useCases2 = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepo2, fs)
        val resp2 = useCases2.downloadIllustration(3001L)
        assertTrue(resp2.ok)
        val path2 = resp2.data!!.files.first().path
        assertTrue("Expected path to contain /R-18/, got $path2", path2.contains("/base/downloads/R-18/"))
    }

    @Test
    fun testDirectoryRoutingAiSplitting() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val taskRepo = TestTaskRepo()
        val dlGateway = ConcurrencyTrackingDownloadGateway(fs, perFileDelayMs = 0L)

        val aiIllust = PixivIllust(
            id = 4001L,
            title = "AiArt",
            illustAiType = 2,
            user = PixivUser(id = 66L, name = "AiArtist"),
            pageUrls = listOf("https://i.pximg.net/ai.jpg")
        )
        pixiv.illusts[4001L] = aiIllust

        // 1. With AIDivideSave = false -> no AI subfolder
        val settingsRepo1 = TestSettingsRepo(PtiloSettings(
            download = DownloadSettings(AIDivideSave = false, saveForSeparateAuthorStatus = 0, desktopDownloadDir = "/base/downloads"),
        ))
        val useCases1 = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepo1, fs)
        val resp1 = useCases1.downloadIllustration(4001L)
        assertTrue(resp1.ok)
        val path1 = resp1.data!!.files.first().path
        assertFalse(path1.contains("/AI/"))

        // 2. With AIDivideSave = true -> subfolder AI
        val settingsRepo2 = TestSettingsRepo(PtiloSettings(
            download = DownloadSettings(AIDivideSave = true, saveForSeparateAuthorStatus = 0, desktopDownloadDir = "/base/downloads"),
        ))
        val useCases2 = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepo2, fs)
        val resp2 = useCases2.downloadIllustration(4001L)
        assertTrue(resp2.ok)
        val path2 = resp2.data!!.files.first().path
        assertTrue("Expected path to contain /AI/, got $path2", path2.contains("/base/downloads/AI/"))
    }

    @Test
    fun testDirectoryRoutingAuthorSeparationAndSanitization() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val taskRepo = TestTaskRepo()
        val dlGateway = ConcurrencyTrackingDownloadGateway(fs, perFileDelayMs = 0L)

        val specialAuthorIllust = PixivIllust(
            id = 5001L,
            title = "CoolDrawing",
            user = PixivUser(id = 888L, name = "Illustrator:Special/One*?"),
            pageUrls = listOf("https://i.pximg.net/special.jpg")
        )
        pixiv.illusts[5001L] = specialAuthorIllust

        // 1. With saveForSeparateAuthorStatus = 0 -> no author subfolder
        val settingsRepo0 = TestSettingsRepo(PtiloSettings(
            download = DownloadSettings(saveForSeparateAuthorStatus = 0, desktopDownloadDir = "/base/downloads"),
        ))
        val useCases0 = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepo0, fs)
        val resp0 = useCases0.downloadIllustration(5001L)
        assertTrue(resp0.ok)
        val path0 = resp0.data!!.files.first().path
        assertFalse(path0.contains("888"))

        // 2. With saveForSeparateAuthorStatus = 1 -> author subfolder with sanitized name
        val settingsRepo1 = TestSettingsRepo(PtiloSettings(
            download = DownloadSettings(saveForSeparateAuthorStatus = 1, desktopDownloadDir = "/base/downloads"),
        ))
        val useCases1 = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepo1, fs)
        val resp1 = useCases1.downloadIllustration(5001L)
        assertTrue(resp1.ok)
        val path1 = resp1.data!!.files.first().path
        // Slashes, colons, stars, question marks should be sanitized to underscores
        val expectedAuthorFolder = "Illustrator_Special_One___888"
        assertTrue("Expected path to contain $expectedAuthorFolder, got $path1", path1.contains("/$expectedAuthorFolder/"))
    }

    @Test
    fun testDirectoryRoutingCombinationR18AiAndAuthor() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val taskRepo = TestTaskRepo()
        val dlGateway = ConcurrencyTrackingDownloadGateway(fs, perFileDelayMs = 0L)

        val comboIllust = PixivIllust(
            id = 6001L,
            title = "ComboArt",
            xRestrict = 1,
            illustAiType = 2,
            user = PixivUser(id = 999L, name = "SuperCreator"),
            pageUrls = listOf("https://i.pximg.net/combo.jpg")
        )
        pixiv.illusts[6001L] = comboIllust

        val settingsRepo = TestSettingsRepo(
            PtiloSettings(
                download = DownloadSettings(
                    r18DivideSave = true,
                    AIDivideSave = true,
                    saveForSeparateAuthorStatus = 1,
                    desktopDownloadDir = "/base/downloads",
                ),
            )
        )
        val useCases = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepo, fs)
        val resp = useCases.downloadIllustration(6001L)

        assertTrue(resp.ok)
        val path = resp.data!!.files.first().path
        val expectedPrefix = "/base/downloads/SuperCreator_999/AI/R-18/"
        assertTrue("Expected path to start with $expectedPrefix, got $path", path.startsWith(expectedPrefix))
    }

    @Test
    fun testDirectDownloadAllImageOptionSingleVsMultiPage() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val taskRepo = TestTaskRepo()
        val dlGateway = ConcurrencyTrackingDownloadGateway(fs, perFileDelayMs = 0L)

        val multiPage = PixivIllust(
            id = 7001L,
            title = "MultiArt",
            user = PixivUser(id = 111L, name = "AuthorM"),
            pageUrls = listOf(
                "https://i.pximg.net/7001_p0.jpg",
                "https://i.pximg.net/7001_p1.jpg",
                "https://i.pximg.net/7001_p2.jpg"
            )
        )
        pixiv.illusts[7001L] = multiPage

        // 1. directDownloadAllImage = false: must download page 0 only
        val settingsRepoSingle = TestSettingsRepo(PtiloSettings(download = DownloadSettings(directDownloadAllImage = false)))
        val useCasesSingle = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepoSingle, fs)
        val respSingle = useCasesSingle.downloadIllustration(7001L)
        assertTrue(respSingle.ok)
        assertEquals(1, respSingle.data!!.files.size)
        assertEquals(1, dlGateway.downloadedUrls.size)
        assertTrue(dlGateway.downloadedUrls.first().endsWith("7001_p0.jpg"))

        // Reset tracking
        dlGateway.downloadedUrls.clear()

        // 2. directDownloadAllImage = true: must download all pages
        val settingsRepoAll = TestSettingsRepo(PtiloSettings(download = DownloadSettings(directDownloadAllImage = true)))
        val useCasesAll = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepoAll, fs)
        val respAll = useCasesAll.downloadIllustration(7001L)
        assertTrue(respAll.ok)
        assertEquals(3, respAll.data!!.files.size)
        assertEquals(3, dlGateway.downloadedUrls.size)
    }

    @Test
    fun testAutoPostLikeWhenDownloadOption() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val taskRepo = TestTaskRepo()
        val dlGateway = ConcurrencyTrackingDownloadGateway(fs, perFileDelayMs = 0L)

        pixiv.illusts[8001L] = PixivIllust(
            id = 8001L,
            title = "LikeWork",
            user = PixivUser(id = 222L, name = "LikeAuthor"),
            pageUrls = listOf("https://i.pximg.net/8001_p0.jpg")
        )

        // 1. autoPostLikeWhenDownload = false -> postLike not called
        val settingsRepoNoLike = TestSettingsRepo(PtiloSettings(download = DownloadSettings(autoPostLikeWhenDownload = false)))
        val useCasesNoLike = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepoNoLike, fs)
        useCasesNoLike.downloadIllustration(8001L)
        assertTrue(pixiv.likedIllusts.isEmpty())

        // 2. autoPostLikeWhenDownload = true -> postLike called with illustId
        val settingsRepoWithLike = TestSettingsRepo(PtiloSettings(download = DownloadSettings(autoPostLikeWhenDownload = true)))
        val useCasesWithLike = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepoWithLike, fs)
        useCasesWithLike.downloadIllustration(8001L)
        assertEquals(listOf(8001L), pixiv.likedIllusts)
    }

    @Test
    fun testDownloadFailureHandlesErrorProperly() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val taskRepo = TestTaskRepo()
        val failingUrl = "https://i.pximg.net/fail_p0.jpg"
        val dlGateway = ConcurrencyTrackingDownloadGateway(fs, perFileDelayMs = 0L, failureOnUrl = failingUrl)

        pixiv.illusts[9001L] = PixivIllust(
            id = 9001L,
            title = "FailingWork",
            user = PixivUser(id = 333L, name = "FailAuthor"),
            pageUrls = listOf(failingUrl)
        )

        val settingsRepo = TestSettingsRepo()
        val useCases = DownloadAndTaskUseCases(pixiv, dlGateway, taskRepo, settingsRepo, fs)
        val resp = useCases.downloadIllustration(9001L)

        assertFalse(resp.ok)
        assertEquals(ErrorCode.NETWORK_ERROR, resp.error?.code)
        val savedTasks = taskRepo.listTasks(10, 0)
        assertEquals(1, savedTasks.size)
        assertEquals(org.ptilo.core.domain.DownloadTaskState.FAILED, savedTasks.first().state)
    }

    @Test
    fun skipPolicyDoesNotTransferExistingFiles() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val gateway = ConcurrencyTrackingDownloadGateway(fs)
        val settings = TestSettingsRepo(PtiloSettings(download = DownloadSettings(saveForSeparateAuthorStatus = 0, downloadOverwritePolicy = OverwritePolicy.Skip)))
        val tasks = TestTaskRepo()
        val path = "/mock/downloads/123_Test_p1.jpg"
        fs.files[path] = 200L
        pixiv.illusts[123] = PixivIllust(
            id = 123, title = "Test", pageUrls = listOf("https://i.pximg.net/123.jpg")
        )

        val response = DownloadAndTaskUseCases(pixiv, gateway, tasks, settings, fs).downloadIllustration(123)

        assertTrue(response.ok)
        assertTrue(gateway.downloadedUrls.isEmpty())
        assertEquals(path, response.data?.files?.single()?.path)
        assertEquals(200L, response.data?.files?.single()?.sizeBytes)
    }

    @Test
    fun renamePolicyReservesDistinctPathsAndPersistsFirstActualName() = runBlocking {
        val fs = TestFileSystem()
        val pixiv = TestPixivGateway()
        val gateway = ConcurrencyTrackingDownloadGateway(fs)
        val tasks = TestTaskRepo()
        val settings = TestSettingsRepo(PtiloSettings(
            download = DownloadSettings(saveForSeparateAuthorStatus = 0, fileNameTemplate = "{id}", downloadOverwritePolicy = OverwritePolicy.Rename),
        ))
        val path = "/mock/downloads/123.jpg"
        fs.files[path] = 200L
        pixiv.illusts[123] = PixivIllust(
            id = 123, title = "Test", pageUrls = listOf("https://i.pximg.net/123_p0.jpg", "https://i.pximg.net/123_p1.jpg")
        )

        val response = DownloadAndTaskUseCases(pixiv, gateway, tasks, settings, fs).downloadIllustration(123)

        assertTrue(response.ok)
        val files = requireNotNull(response.data).files
        assertEquals(setOf("/mock/downloads/123 (1).jpg", "/mock/downloads/123 (2).jpg"), files.map { it.path }.toSet())
        assertEquals(200L, fs.files[path])
        assertEquals(files.first().path, tasks.tasks.values.single().destFilePath)
    }

    @Test
    fun downloadedJpegReceivesKeywordsOnlyWhenEnabled() = runBlocking {
        val directory = java.nio.file.Files.createTempDirectory("ptilo-download-keywords").toFile()
        try {
            val pixiv = TestPixivGateway()
            pixiv.illusts[9100L] = PixivIllust(
                id = 9100L,
                title = "Tagged",
                user = PixivUser(id = 1L, name = "Author"),
                tags = listOf(org.ptilo.core.domain.PixivTag(name = "cat & dog")),
                pageUrls = listOf("https://i.pximg.net/9100_p0.jpg")
            )
            val gateway = object : DownloadGateway {
                override suspend fun downloadFile(
                    url: String,
                    destPath: String,
                    settings: PtiloSettings,
                    onProgress: (Long, Long) -> Unit
                ): Result<Long> {
                    val bytes = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xd9.toByte())
                    java.io.File(destPath).apply { parentFile.mkdirs(); writeBytes(bytes) }
                    return Result.success(bytes.size.toLong())
                }
            }
            val settings = TestSettingsRepo(PtiloSettings(download = DownloadSettings(writeTagsToImageExif = true, downloadOverwritePolicy = OverwritePolicy.Replace)))
            val useCases = DownloadAndTaskUseCases(pixiv, gateway, TestTaskRepo(), settings)
            val enabled = useCases.downloadIllustration(9100L, outputDir = directory.path)
            assertTrue(enabled.ok)
            val file = java.io.File(enabled.data!!.files.single().path)
            assertTrue(file.readBytes().decodeToString().contains("cat &amp; dog"))
            assertEquals(file.length(), enabled.data!!.files.single().sizeBytes)
            settings.save(PtiloSettings(download = DownloadSettings(writeTagsToImageExif = false, downloadOverwritePolicy = OverwritePolicy.Replace)))
            val disabled = useCases.downloadIllustration(9100L, outputDir = directory.path)
            assertTrue(disabled.ok)
            assertEquals(4L, file.length())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun automaticCaptionUsesShaftTextAndIndependentPathExactlyOnce() = runBlocking {
        val fixture = CaptionFixture(type = "manga", caption = " <b>第一行</b><br />第二行 ")
        fixture.settings.current = fixture.settings.current.let { current ->
            current.copy(
                download = current.download.copy(downloadOverwritePolicy = OverwritePolicy.Rename),
            )
        }
        val response = fixture.download()

        assertTrue(response.ok)
        val data = requireNotNull(response.data)
        assertEquals(2, fixture.downloadedUrls.size)
        assertEquals(2048L, data.downloadedBytes)
        assertEquals(2048L, data.totalBytes)
        val txt = data.files.single { it.format == "txt" }
        assertEquals(fixture.captionFile.path, txt.path)
        assertEquals(fixture.captionFile.length(), txt.sizeBytes)
        assertEquals(listOf(fixture.captionFile), fixture.captionFile.parentFile.listFiles()?.toList())
        assertEquals(
            "标题：作品\n\n作者：作者\n\n作者ID：5\n\n作品ID：42\n\n" +
                "作品链接：https://www.pixiv.net/artworks/42\n\n标签：测试, tag\n\n简介：\n第一行\n第二行\n",
            fixture.captionFile.readText(Charsets.UTF_8)
        )
    }

    @Test
    fun automaticCaptionHonorsSettingQueueAndCleanedLengthThreshold() = runBlocking {
        val fixture = CaptionFixture(caption = " <b>短文</b> ")
        fixture.settings.current = fixture.settings.current.let { current ->
            current.copy(
                download = current.download.copy(autoExportIllustCaption = false),
            )
        }
        assertTrue(fixture.download().ok)
        assertFalse(fixture.captionFile.exists())

        fixture.settings.current = fixture.settings.current.let { current ->
            current.copy(
                download = current.download.copy(autoExportIllustCaption = true, autoExportCaptionMinLength = 3),
            )
        }
        assertTrue(fixture.download().ok)
        assertFalse(fixture.captionFile.exists())

        fixture.settings.current = fixture.settings.current.let { current ->
            current.copy(
                download = current.download.copy(autoExportCaptionMinLength = 2),
            )
        }
        assertTrue(fixture.download(executeNow = false).ok)
        assertFalse(fixture.captionFile.exists())

        assertTrue(fixture.download().ok)
        assertTrue(fixture.captionFile.exists())
    }

    @Test
    fun ugoiraSupportsManualCaptionOnlyAndEmptyCaptionReportsNotFound() = runBlocking {
        val fixture = CaptionFixture(type = "ugoira", caption = "动图简介")
        fixture.settings.current = fixture.settings.current.let { current ->
            current.copy(
                download = current.download.copy(autoExportCaptionMinLength = 1),
            )
        }
        assertTrue(fixture.download().ok)
        assertFalse(fixture.captionFile.exists())

        fixture.settings.current = fixture.settings.current.let { current ->
            current.copy(
                download = current.download.copy(autoExportIllustCaption = false, autoExportCaptionMinLength = 100),
            )
        }
        val exported = fixture.useCases.exportIllustrationCaption(42)
        assertEquals(fixture.captionFile.path, exported.data?.path)

        val empty = CaptionFixture(caption = " <b></b><br> ")
        assertEquals(ErrorCode.NOT_FOUND, empty.useCases.exportIllustrationCaption(42).error?.code)
        assertFalse(empty.captionFile.exists())
    }

    @Test
    fun captionUsesShaftSkipRenameAndReplacePolicies() = runBlocking {
        val fixture = CaptionFixture(caption = "新简介")
        fixture.captionFile.parentFile.mkdirs()
        fixture.captionFile.writeText("旧简介")

        fixture.settings.current = fixture.settings.current.let { current ->
            current.copy(
                download = current.download.copy(downloadOverwritePolicy = OverwritePolicy.Skip),
            )
        }
        assertEquals(fixture.captionFile.path, fixture.useCases.exportIllustrationCaption(42).data?.path)
        assertEquals("旧简介", fixture.captionFile.readText())

        fixture.settings.current = fixture.settings.current.let { current ->
            current.copy(
                download = current.download.copy(downloadOverwritePolicy = OverwritePolicy.Rename),
            )
        }
        val renamed = File(fixture.captionFile.parentFile, "作品_42 (1).txt")
        assertEquals(renamed.path, fixture.useCases.exportIllustrationCaption(42).data?.path)
        assertTrue(renamed.readText().endsWith("新简介\n"))
        assertEquals("旧简介", fixture.captionFile.readText())

        fixture.settings.current = fixture.settings.current.let { current ->
            current.copy(
                download = current.download.copy(downloadOverwritePolicy = OverwritePolicy.Replace),
            )
        }
        assertEquals(fixture.captionFile.path, fixture.useCases.exportIllustrationCaption(42).data?.path)
        assertTrue(fixture.captionFile.readText().endsWith("新简介\n"))
        assertEquals(setOf(renamed, fixture.captionFile), fixture.captionFile.parentFile.listFiles()?.toSet())
    }

    @Test
    fun failedCaptionWriteDoesNotFailImageDownload() = runBlocking {
        val fixture = CaptionFixture(caption = "简介")
        fixture.captionFile.parentFile.writeText("not a directory")

        val response = fixture.download()
        assertTrue(response.ok)
        assertEquals(listOf("jpg", "jpg"), response.data?.files?.map { it.format })
        assertEquals(ErrorCode.IO_ERROR, fixture.useCases.exportIllustrationCaption(42).error?.code)
    }

    @Test
    fun testNotifyMediaScanInvokedOnDownloadSuccess() = runBlocking {
        val scannedFiles = mutableListOf<Pair<String, String?>>()
        val trackingFs = object : PlatformFileSystem by defaultPlatformFileSystem() {
            override fun notifyMediaScan(path: String, mimeType: String?) {
                scannedFiles.add(path to mimeType)
            }
        }
        val dir = temporaryFolder.newFolder()
        val settings = TestSettingsRepo(PtiloSettings(download = DownloadSettings(desktopDownloadDir = dir.path)))
        val pixiv = TestPixivGateway().apply {
            illusts[8888] = PixivIllust(
                id = 8888, title = "扫描测试", user = PixivUser(1, "画师"),
                pageUrls = listOf("https://example.com/8888_p0.jpg")
            )
        }
        val gateway = object : DownloadGateway {
            override suspend fun downloadFile(url: String, destPath: String, settings: PtiloSettings, onProgress: (Long, Long) -> Unit): Result<Long> {
                return Result.success(trackingFs.writeBytes(destPath, ByteArray(256)))
            }
        }
        val useCases = DownloadAndTaskUseCases(pixiv, gateway, TestTaskRepo(), settings, trackingFs)
        val res = useCases.downloadIllustration(8888)
        assertTrue(res.ok)
        assertEquals(1, scannedFiles.size)
        assertEquals("image/jpeg", scannedFiles.first().second)
        assertTrue(scannedFiles.first().first.endsWith(".jpg"))
    }

    private inner class CaptionFixture(type: String = "illust", caption: String) {
        private val directory = temporaryFolder.newFolder()
        val captionFile = File(directory, "ShaftDescriptions/作品_42.txt")
        private val fs = defaultPlatformFileSystem()
        val settings = TestSettingsRepo(PtiloSettings(
            download = DownloadSettings(
                desktopDownloadDir = directory.path,
                autoExportIllustCaption = true,
                directDownloadAllImage = true,
            ),
        ))
        private val pixiv = TestPixivGateway().apply {
            illusts[42] = PixivIllust(
                id = 42, title = "作品", type = type, caption = caption, user = PixivUser(id = 5, name = "作者"),
                tags = listOf(PixivTag("测试"), PixivTag(" "), PixivTag("tag")),
                pageUrls = listOf("https://i.pximg.net/42_p0.jpg", "https://i.pximg.net/42_p1.jpg"),
            )
        }
        val downloadedUrls = ConcurrentHashMap.newKeySet<String>()
        private val gateway = object : DownloadGateway {
            override suspend fun downloadFile(
                url: String, destPath: String, settings: PtiloSettings, onProgress: (Long, Long) -> Unit,
            ): Result<Long> {
                downloadedUrls.add(url)
                return Result.success(fs.writeBytes(destPath, ByteArray(1024)))
            }
        }
        val useCases = DownloadAndTaskUseCases(pixiv, gateway, TestTaskRepo(), settings, fs)
        suspend fun download(executeNow: Boolean = true) = useCases.downloadIllustration(42, executeNow = executeNow)
    }
}
