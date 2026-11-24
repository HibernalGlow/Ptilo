package org.nsh07.pomodoro.ui.comic

import org.nsh07.pomodoro.ui.resolveInitialComicV3Mode
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FullscreenImageViewerMode
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.reader.ComicReaderPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComicReaderStoreAndModeTest {

    private fun sampleIllust(pageCount: Int = 1, type: String = "illust", tags: List<String> = emptyList()) =
        IllustSummaryDto(
            id = 123456L,
            title = "Sample",
            authorId = 1L,
            authorName = "Author",
            width = 1000,
            height = 1400,
            pageCount = pageCount,
            totalBookmarks = 10,
            totalViews = 100,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = tags,
            previewUrl = "https://example.test/1.jpg",
            type = type
        )

    @Test
    fun defaultViewerModeResolvesCorrectly() {
        val single = sampleIllust(pageCount = 1, type = "illust")
        val multi = sampleIllust(pageCount = 6, type = "illust")
        val mangaTagged = sampleIllust(pageCount = 1, type = "illust", tags = listOf("漫画"))

        assertFalse(resolveInitialComicV3Mode(FullscreenImageViewerMode.NATIVE, multi, 6))
        assertTrue(resolveInitialComicV3Mode(FullscreenImageViewerMode.COMIC_V3, single, 1))
        assertFalse(resolveInitialComicV3Mode(FullscreenImageViewerMode.AUTO_COMIC_FOR_MULTI_PAGE, single, 1))
        assertTrue(resolveInitialComicV3Mode(FullscreenImageViewerMode.AUTO_COMIC_FOR_MULTI_PAGE, multi, 6))
        assertTrue(resolveInitialComicV3Mode(FullscreenImageViewerMode.AUTO_COMIC_FOR_MULTI_PAGE, mangaTagged, 1))
    }

    @Test
    fun storePersistsProgressBookmarksAndSyncRoundtrip() {
        val files = linkedMapOf<String, String>()
        val fakeFs = object : PlatformFileSystem {
            override fun defaultConfigDir(): String = "/mem"
            override fun defaultDownloadsDir(): String = "/mem/dl"
            override fun joinPath(base: String, child: String): String = "$base/$child"
            override fun ensureDirectory(path: String): String = path
            override fun exists(path: String): Boolean = path in files
            override fun readText(path: String): String = files.getValue(path)
            override fun writeText(path: String, content: String) { files[path] = content }
            override fun writeBytes(path: String, bytes: ByteArray) { files[path] = bytes.decodeToString() }
            override fun readBytes(path: String): ByteArray = files.getValue(path).encodeToByteArray()
            override fun deleteFile(path: String): Boolean = files.remove(path) != null
            override fun listFiles(path: String): List<String> = files.keys.filter { it.startsWith(path) }
            override fun fileSize(path: String): Long = files[path]?.length?.toLong() ?: 0L
        }

        val store = ComicReaderStore(fakeFs)
        store.saveProgress(accountId = 42L, illustId = 999L, pageIndex = 5, totalPages = 12, notify = false)
        val added = store.addBookmark(
            accountId = 42L,
            illustId = 999L,
            pageIndex = 5,
            totalPages = 12,
            previewUrl = "https://example.test/p5.jpg",
            note = "精彩跨页",
            notify = false
        )
        store.savePreferences(ComicReaderPreferences(readingMode = "Webtoon", flipAnim = "Depth"), notifyAccount = 42L)

        assertEquals(5, store.progress(42L, 999L)?.pageIndex)
        assertEquals(1, added.size)
        assertEquals("Webtoon", store.preferences().readingMode)

        val archive = store.capture(42L)
        assertEquals(1, archive.progress.size)
        assertEquals(1, archive.bookmarks.size)
        assertEquals("Depth", archive.preferences?.flipAnim)

        val otherFiles = linkedMapOf<String, String>()
        val otherStore = ComicReaderStore(object : PlatformFileSystem by fakeFs {
            override fun exists(path: String): Boolean = path in otherFiles
            override fun readText(path: String): String = otherFiles.getValue(path)
            override fun writeText(path: String, content: String) { otherFiles[path] = content }
            override fun deleteFile(path: String): Boolean = otherFiles.remove(path) != null
        })
        otherStore.apply(42L, archive)
        assertEquals(5, otherStore.progress(42L, 999L)?.pageIndex)
        assertEquals("精彩跨页", otherStore.bookmarks(42L, 999L).single().note)
        assertEquals("Webtoon", otherStore.preferences().readingMode)
    }
}
