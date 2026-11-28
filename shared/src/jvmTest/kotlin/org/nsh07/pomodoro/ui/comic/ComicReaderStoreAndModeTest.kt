package org.nsh07.pomodoro.ui.comic

import org.nsh07.pomodoro.ui.resolveInitialComicV3Mode
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FullscreenImageViewerMode
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.reader.ComicReaderPreferences
import java.nio.file.Files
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

    private fun tempConfigFs(prefix: String): PlatformFileSystem {
        val base = defaultPlatformFileSystem()
        val dir = Files.createTempDirectory(prefix).toFile().absolutePath
        return object : PlatformFileSystem by base {
            override fun defaultConfigDir(): String = dir
        }
    }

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
        val fsA = tempConfigFs("comic-store-a-")
        val fsB = tempConfigFs("comic-store-b-")
        try {
            val store = ComicReaderStore(fsA)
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

            val otherStore = ComicReaderStore(fsB)
            otherStore.apply(42L, archive)
            assertEquals(5, otherStore.progress(42L, 999L)?.pageIndex)
            assertEquals("精彩跨页", otherStore.bookmarks(42L, 999L).single().note)
            assertEquals("Webtoon", otherStore.preferences().readingMode)
        } finally {
            fsA.deleteRecursively(fsA.defaultConfigDir())
            fsB.deleteRecursively(fsB.defaultConfigDir())
        }
    }

    @Test
    fun wheelPageStepperAbsorbsInertialBurstIntoSingleFlip() {
        val stepper = ComicWheelPageStepper()
        // 模拟 macOS 触控板 / MOS 平滑滚动：单次拨动产生 25 帧连续事件（总时长 400ms）
        val deltas = listOf(
            0.12f, 0.25f, 0.40f, 0.55f, 0.50f, 0.42f, 0.35f, 0.28f, 0.22f, 0.18f,
            0.15f, 0.12f, 0.10f, 0.08f, 0.07f, 0.06f, 0.05f, 0.04f, 0.03f, 0.02f,
            0.02f, 0.01f, 0.01f, 0.01f, 0.01f
        )
        var flips = 0
        deltas.forEachIndexed { idx, d ->
            flips += stepper.onScroll(d, nowMs = idx * 16L)
        }
        assertEquals(1, flips)

        // 手势停顿 > 90ms 后再次拨动，应正常翻下一页
        assertEquals(1, stepper.onScroll(0.15f, nowMs = 600L))
    }

    @Test
    fun wheelPageStepperRespondsToSingleNotchAndQuickReverse() {
        val stepper = ComicWheelPageStepper()
        // 普通鼠标低速单格（macOS 上可能为 0.1）立即响应
        assertEquals(1, stepper.onScroll(0.10f, nowMs = 100L))
        // 冷却期内同向抖动被忽略
        assertEquals(0, stepper.onScroll(0.20f, nowMs = 200L))
        // 反向超过 reverseCooldownMs(120ms) 即可快速回翻
        assertEquals(-1, stepper.onScroll(-0.15f, nowMs = 250L))
    }
}
