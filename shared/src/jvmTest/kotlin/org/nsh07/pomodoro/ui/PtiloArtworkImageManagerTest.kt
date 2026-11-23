package org.nsh07.pomodoro.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PtiloArtworkImageManagerTest {

    @Test
    fun sequencePreservesPageCountAndStableImageIdsEvenWithoutOriginals() {
        val illust = IllustSummaryDto(
            id = 99001L,
            title = "多页插画测试",
            authorId = 1L,
            authorName = "画师A",
            width = 1200,
            height = 1800,
            pageCount = 5,
            totalBookmarks = 10,
            totalViews = 100,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("测试"),
            previewUrl = "https://i.pximg.net/c/540x540_70/img-master/img/2026/01/01/00/00/00/99001_p0_master1200.jpg",
            pageUrls = emptyList()
        )

        // 查看器未加载详情前直接使用缩略图打开
        val flow = PtiloArtworkImageManager.getOrCreateSequenceFlow(illust, emptyList())
        val sequence = flow.value

        assertEquals(99001L, sequence.illustId)
        assertEquals(5, sequence.pageCount, "必须完整保留作品的 5 张图片数量，不能坍缩为 1")
        assertEquals(5, sequence.pages.size)
        assertFalse(sequence.detailLoaded)

        // 验证每一页的稳定 imageId 与原始顺序
        for (i in 0 until 5) {
            val page = sequence.pages[i]
            assertEquals(i, page.pageIndex)
            assertEquals("99001_p$i", page.imageId, "imageId 必须稳定唯一")
            assertTrue(page.thumbnailUrl.isNotBlank(), "缩略图地址不能为 blank")
            assertNull(page.originalUrl, "详情未就绪前原图地址为 null")
            assertEquals(PageOriginalImageStatus.Idle, page.originalStatus)
        }
    }

    @Test
    fun detailUpdateUpgradesAllPagesWithOriginalUrls() {
        val illust = IllustSummaryDto(
            id = 99002L,
            title = "原图更新测试",
            authorId = 2L,
            authorName = "画师B",
            width = 1000,
            height = 1500,
            pageCount = 3,
            totalBookmarks = 5,
            totalViews = 50,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = emptyList(),
            previewUrl = "https://i.pximg.net/preview_99002_p0.jpg"
        )

        val flow = PtiloArtworkImageManager.getOrCreateSequenceFlow(illust)
        assertEquals(3, flow.value.pageCount)

        val originalUrls = listOf(
            "https://i.pximg.net/img-original/img/2026/99002_p0.jpg",
            "https://i.pximg.net/img-original/img/2026/99002_p1.jpg",
            "https://i.pximg.net/img-original/img/2026/99002_p2.png"
        )
        val previewUrls = listOf(
            "https://i.pximg.net/c/540x540/img-master/99002_p0.jpg",
            "https://i.pximg.net/c/540x540/img-master/99002_p1.jpg",
            "https://i.pximg.net/c/540x540/img-master/99002_p2.jpg"
        )

        PtiloArtworkImageManager.updateDetail(99002L, originalUrls, previewUrls)

        val updated = flow.value
        assertTrue(updated.detailLoaded)
        assertEquals(3, updated.pages.size)
        assertEquals("https://i.pximg.net/img-original/img/2026/99002_p0.jpg", updated.pages[0].originalUrl)
        assertEquals("https://i.pximg.net/img-original/img/2026/99002_p1.jpg", updated.pages[1].originalUrl)
        assertEquals("https://i.pximg.net/img-original/img/2026/99002_p2.png", updated.pages[2].originalUrl)
    }

    @Test
    fun viewerFocusAndDetailSubscriptionsSafelyCoexist() = runTest {
        val illust = IllustSummaryDto(
            id = 99003L,
            title = "租约安全测试",
            authorId = 3L,
            authorName = "画师C",
            width = 800,
            height = 1200,
            pageCount = 4,
            totalBookmarks = 1,
            totalViews = 10,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = emptyList(),
            previewUrl = "https://i.pximg.net/preview_99003.jpg"
        )

        PtiloArtworkImageManager.getOrCreateSequenceFlow(illust)
        val settings = PtiloSettings()

        // 1. 详情页订阅第 0 页
        PtiloArtworkImageManager.attachDetail(99003L, 0, settings)
        assertTrue(PtiloArtworkImageManager.getActiveSubscriptionCount("99003_p0") >= 1)

        // 2. 查看器打开，聚焦在第 0 页
        PtiloArtworkImageManager.updateViewerFocus(99003L, 0, settings)
        // 此时第 0 页有 detail 和 viewer 两个订阅者
        assertEquals(2, PtiloArtworkImageManager.getActiveSubscriptionCount("99003_p0"))

        // 3. 用户在查看器中切到第 2 页
        PtiloArtworkImageManager.updateViewerFocus(99003L, 2, settings)
        // 第 0 页不再处于查看器窗口内，但由于详情页仍在展示，详情页订阅必须保留
        assertEquals(1, PtiloArtworkImageManager.getActiveSubscriptionCount("99003_p0"), "详情页对第 0 页的订阅不可被切页误取消")

        // 4. 查看器关闭
        PtiloArtworkImageManager.detachViewer(99003L)
        // 详情页依然保留对第 0 页的订阅
        assertEquals(1, PtiloArtworkImageManager.getActiveSubscriptionCount("99003_p0"), "关闭查看器不可误取消详情页仍在使用的主图下载")

        // 5. 详情页关闭
        PtiloArtworkImageManager.detachDetail(99003L)
        assertEquals(0, PtiloArtworkImageManager.getActiveSubscriptionCount("99003_p0"), "详情页关闭后全部安全释放")
    }
}
