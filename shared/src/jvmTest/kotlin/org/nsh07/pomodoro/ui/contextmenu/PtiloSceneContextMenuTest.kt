package org.nsh07.pomodoro.ui.contextmenu

import org.ptilo.core.contracts.IllustSummaryDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PtiloSceneContextMenuTest {

    private fun sampleIllust(pageCount: Int = 4) = IllustSummaryDto(
        id = 987654L,
        title = "示例作品",
        authorId = 77L,
        authorName = "白面鸮",
        width = 1000,
        height = 1400,
        pageCount = pageCount,
        totalBookmarks = 321,
        totalViews = 1234,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = listOf("插画", "风景"),
        previewUrl = "https://example.test/p0.jpg"
    )

    @Test
    fun feedContextIncludesPinnedScrollToTopAndSupportsContributorInjection() {
        var scrolledTop = false
        var customTriggered = false
        val context = PtiloMenuSceneContext.FeedIllust(
            illust = sampleIllust(),
            bookmarked = false,
            isKept = false,
            isWatchLater = false,
            isMuted = false,
            onOpenDetail = {},
            onToggleBookmark = {},
            onToggleKeep = {},
            onToggleWatchLater = {},
            onDownload = {},
            onOpenArtist = {},
            onScrollToTop = { scrolledTop = true },
            onToggleMuteWork = {},
            onCopyLink = {},
            onOpenInBrowser = {}
        )
        val contributor: PtiloContextMenuContributor = { ctx ->
            if (ctx is PtiloMenuSceneContext.FeedIllust) {
                listOf(
                    PtiloContextMenuItem(
                        id = "custom_refresh",
                        title = "刷新当前信息流",
                        onClick = { customTriggered = true }
                    )
                )
            } else emptyList()
        }

        val items = buildSceneContextMenuItems(context, listOf(contributor))
        val topItem = items.firstOrNull { it.id == "feed_scroll_to_top" }
        assertNotNull(topItem)
        assertEquals(PinLocation.TOP, topItem.defaultPinLocation)
        topItem.onClick?.invoke()
        assertTrue(scrolledTop)

        val injected = items.firstOrNull { it.id == "custom_refresh" }
        assertNotNull(injected)
        injected.onClick?.invoke()
        assertTrue(customTriggered)
    }

    @Test
    fun imageReaderContextExposesV3AndNativeActions() {
        val v3Ctx = PtiloMenuSceneContext.ImageReader(
            illust = sampleIllust(pageCount = 6),
            pageIndex = 3,
            pageCount = 6,
            isV3Reader = true,
            bookmarked = true,
            isKept = false,
            isWatchLater = false,
            showChrome = false,
            onToggleChrome = {},
            onToggleBookmark = {},
            onToggleKeep = {},
            onToggleWatchLater = {},
            onDownload = {},
            onJumpFirstPage = {},
            onOpenThumbs = {},
            onOpenBookmarks = {},
            onOpenSettings = {},
            onSwitchReaderMode = {},
            onCopyLink = {},
            onOpenInBrowser = {},
            onCloseReader = {}
        )
        val items = buildSceneContextMenuItems(v3Ctx)
        assertEquals("示例作品 · 4/6", v3Ctx.headerTitle)
        assertTrue(items.any { it.id == "reader_jump_first" })
        assertTrue(items.any { it.id == "reader_page_bookmarks" })
        assertTrue(items.any { it.id == "reader_settings" })
        val moreTools = items.firstOrNull { it.id == "reader_more_tools" }
        assertNotNull(moreTools)
        assertTrue(moreTools.children.any { it.id == "reader_switch_mode" && it.title == "切换至原生查看器" })
    }

    @Test
    fun artworkDetailContextIncludesRestoreAndScrollTopAndPinPersistence() {
        var scrolled = false
        var restored = false
        val detailCtx = PtiloMenuSceneContext.ArtworkDetail(
            illust = sampleIllust(),
            activePageIndex = 1,
            pageCount = 4,
            bookmarked = false,
            isKept = true,
            isWatchLater = false,
            isMuted = false,
            onOpenViewer = {},
            onToggleBookmark = {},
            onToggleKeep = {},
            onToggleWatchLater = {},
            onDownload = {},
            onOpenArtist = {},
            onOpenComments = {},
            onScrollToTop = { scrolled = true },
            onRestoreLayout = { restored = true },
            onCopyLink = {},
            onOpenInBrowser = {},
            onToggleMuteWork = {},
            onCloseDetail = {}
        )
        val items = buildSceneContextMenuItems(detailCtx)
        val restoreItem = items.firstOrNull { it.id == "detail_scroll_top_and_restore" }
        assertNotNull(restoreItem)
        restoreItem.onClick?.invoke()
        assertTrue(scrolled && restored)

        val stateA = PtiloContextMenuState(PtiloMenuSceneContext.MENU_KEY_ARTWORK_DETAIL)
        stateA.setPinLocation("detail_download", PinLocation.TOP)
        val stateB = PtiloContextMenuState(PtiloMenuSceneContext.MENU_KEY_ARTWORK_DETAIL)
        PtiloContextMenuStore.restore(PtiloMenuSceneContext.MENU_KEY_ARTWORK_DETAIL, stateB)
        assertEquals(PinLocation.TOP, stateB.pinOverrides["detail_download"])
        PtiloContextMenuStore.reset(PtiloMenuSceneContext.MENU_KEY_ARTWORK_DETAIL, stateB)
    }
}
