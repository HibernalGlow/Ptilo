package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.download.DownloadNaming
import kotlin.test.*

class SettingsPanesVerificationTest {

    @Test
    fun testDownloadSettingsStateChanges() {
        var settings = PtiloSettings()

        // 1. Concurrent tasks slider (1..8)
        settings = settings.copy(download = settings.download.copy(downloadConcurrentTasks = 6))
        assertEquals(6, settings.downloadConcurrentTasks)

        // 2. Desktop download dir and filename template
        settings = settings.copy(
            download = settings.download.copy(
                desktopDownloadDir = "/custom/downloads",
                fileNameTemplate = "{id}_{title}_{author}_p{page}",
            ),
        )
        assertEquals("/custom/downloads", settings.desktopDownloadDir)
        assertEquals("{id}_{title}_{author}_p{page}", settings.fileNameTemplate)

        // Live preview with DownloadNaming
        val preview = DownloadNaming.renderIllustPath(
            template = settings.fileNameTemplate,
            id = 123456,
            title = "作品标题",
            pageIndex = 0,
            totalPages = 1,
            ext = "png",
            authorName = "画师名称"
        )
        assertTrue(preview.contains("123456"))
        assertTrue(preview.contains("作品标题"))
        assertTrue(preview.contains("画师名称"))
        assertTrue(preview.endsWith(".png"))

        // 3. Switches: r18DivideSave, AIDivideSave, saveForSeparateAuthorStatus, directDownloadAllImage,
        // autoPostLikeWhenDownload, autoDownloadAfterStar, writeTagsToImageExif
        settings = settings.copy(
            download = settings.download.copy(
                r18DivideSave = true,
                AIDivideSave = true,
                saveForSeparateAuthorStatus = 1,
                directDownloadAllImage = false,
                autoPostLikeWhenDownload = true,
                writeTagsToImageExif = true,
            ),
            bookmarks = settings.bookmarks.copy(autoDownloadAfterStar = true),
        )
        assertTrue(settings.r18DivideSave)
        assertTrue(settings.AIDivideSave)
        assertEquals(1, settings.saveForSeparateAuthorStatus)
        assertFalse(settings.directDownloadAllImage)
        assertTrue(settings.autoPostLikeWhenDownload)
        assertTrue(settings.autoDownloadAfterStar)
        assertTrue(settings.writeTagsToImageExif)

        // Toggle switches back
        settings = settings.copy(
            download = settings.download.copy(
                r18DivideSave = false,
                AIDivideSave = false,
                saveForSeparateAuthorStatus = 0,
                directDownloadAllImage = true,
                autoPostLikeWhenDownload = false,
                writeTagsToImageExif = false,
            ),
            bookmarks = settings.bookmarks.copy(autoDownloadAfterStar = false),
        )
        assertFalse(settings.r18DivideSave)
        assertFalse(settings.AIDivideSave)
        assertEquals(0, settings.saveForSeparateAuthorStatus)
        assertTrue(settings.directDownloadAllImage)
        assertFalse(settings.autoPostLikeWhenDownload)
        assertFalse(settings.autoDownloadAfterStar)
        assertFalse(settings.writeTagsToImageExif)

        // 4. ugoiraSaveFormat segmented button (0=ZIP, 1=GIF, 2=WebP)
        for (fmt in listOf(0, 1, 2)) {
            settings = settings.copy(
                download = settings.download.copy(ugoiraSaveFormat = fmt),
                shaftNative = settings.shaftNative.copy(ugoiraSaveFormat = fmt),
            )
            assertEquals(fmt, settings.ugoiraSaveFormat)
            assertEquals(fmt, settings.shaftNative.ugoiraSaveFormat)
        }

        // 5. Custom bucket paths: illustPath, novelPath, gifResultPath, gifZipPath
        settings = settings.copy(
            download = settings.download.copy(
                illustPath = "CustomIllusts",
                novelPath = "CustomNovels",
                gifResultPath = "CustomGifs",
                gifZipPath = "CustomZips",
            ),
        )
        assertEquals("CustomIllusts", settings.illustPath)
        assertEquals("CustomNovels", settings.novelPath)
        assertEquals("CustomGifs", settings.gifResultPath)
        assertEquals("CustomZips", settings.gifZipPath)
    }

    @Test
    fun testBrowseSettingsStateChanges() {
        var settings = PtiloSettings()

        // Initial defaults check
        assertTrue(settings.saveViewHistory)
        assertFalse(settings.privateStar)
        assertFalse(settings.deleteStarIllust)
        assertFalse(settings.autoFollowAfterStar)
        assertFalse(settings.privateFollow)
        assertTrue(settings.filterRankBookmarked)
        assertFalse(settings.filterRecmdBookmarked)
        assertFalse(settings.searchFilterBookmarked)

        // Test toggle changes:
        // saveViewHistory, privateStar, deleteStarIllust, autoFollowAfterStar,
        // privateFollow, filterRankBookmarked, filterRecmdBookmarked, searchFilterBookmarked
        settings = settings.copy(
            history = settings.history.copy(saveViewHistory = false),
            bookmarks = settings.bookmarks.copy(privateStar = true, autoFollowAfterStar = true, privateFollow = true),
            browsing = settings.browsing.copy(
                deleteStarIllust = true,
                filterRankBookmarked = false,
                filterRecmdBookmarked = true,
                searchFilterBookmarked = true,
            ),
        )

        assertFalse(settings.saveViewHistory)
        assertTrue(settings.privateStar)
        assertTrue(settings.deleteStarIllust)
        assertTrue(settings.autoFollowAfterStar)
        assertTrue(settings.privateFollow)
        assertFalse(settings.filterRankBookmarked)
        assertTrue(settings.filterRecmdBookmarked)
        assertTrue(settings.searchFilterBookmarked)

        // Reset toggles back
        settings = settings.copy(
            history = settings.history.copy(saveViewHistory = true),
            bookmarks = settings.bookmarks.copy(
                privateStar = false,
                autoFollowAfterStar = false,
                privateFollow = false,
            ),
            browsing = settings.browsing.copy(
                deleteStarIllust = false,
                filterRankBookmarked = true,
                filterRecmdBookmarked = false,
                searchFilterBookmarked = false,
            ),
        )

        assertTrue(settings.saveViewHistory)
        assertFalse(settings.privateStar)
        assertFalse(settings.deleteStarIllust)
        assertFalse(settings.autoFollowAfterStar)
        assertFalse(settings.privateFollow)
        assertTrue(settings.filterRankBookmarked)
        assertFalse(settings.filterRecmdBookmarked)
        assertFalse(settings.searchFilterBookmarked)
    }

    @Test
    fun testNovelAndFilterSettingsStateChanges() {
        var settings = PtiloSettings()

        // Initial defaults
        assertEquals(0, settings.novelFilterMinTextLength)
        assertEquals(0, settings.novelFilterMaxTextLength)
        assertEquals(0, settings.novelFilterMaxTagNameLength)
        assertFalse(settings.filterComment)

        // Update novel filter values and comment filtering:
        // novelFilterMinTextLength, novelFilterMaxTextLength, novelFilterMaxTagNameLength, filterComment
        settings = settings.copy(
            novelReader = settings.novelReader.copy(
                novelFilterMinTextLength = 1200,
                novelFilterMaxTextLength = 80000,
                novelFilterMaxTagNameLength = 15,
            ),
            bookmarks = settings.bookmarks.copy(filterComment = true),
        )

        assertEquals(1200, settings.novelFilterMinTextLength)
        assertEquals(80000, settings.novelFilterMaxTextLength)
        assertEquals(15, settings.novelFilterMaxTagNameLength)
        assertTrue(settings.filterComment)

        // Reset values
        settings = settings.copy(
            novelReader = settings.novelReader.copy(
                novelFilterMinTextLength = 0,
                novelFilterMaxTextLength = 0,
                novelFilterMaxTagNameLength = 0,
            ),
            bookmarks = settings.bookmarks.copy(filterComment = false),
        )

        assertEquals(0, settings.novelFilterMinTextLength)
        assertEquals(0, settings.novelFilterMaxTextLength)
        assertEquals(0, settings.novelFilterMaxTagNameLength)
        assertFalse(settings.filterComment)
    }
}
