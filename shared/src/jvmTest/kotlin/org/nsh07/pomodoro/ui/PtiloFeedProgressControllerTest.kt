package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedProgressCheckpoint
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressSyncArchive
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PtiloFeedProgressControllerTest {

    private class FakeFeedProgressRepository : FeedProgressRepository {
        val checkpoints = mutableMapOf<Pair<Long, String>, FeedProgressCheckpoint>()
        override val feedProgressChanges: Flow<Long> = emptyFlow()

        override suspend fun getCheckpoint(accountId: Long, streamKey: String): FeedProgressCheckpoint? {
            return checkpoints[accountId to streamKey]
        }

        override suspend fun saveCheckpoint(accountId: Long, checkpoint: FeedProgressCheckpoint) {
            checkpoints[accountId to checkpoint.streamKey] = checkpoint
        }

        override suspend fun deleteCheckpoint(accountId: Long, streamKey: String, deletedAt: Long) {
            checkpoints.remove(accountId to streamKey)
        }

        override suspend fun clearAllCheckpoints(accountId: Long, deletedAt: Long) {
            checkpoints.clear()
        }

        override suspend fun getAllCheckpoints(accountId: Long): List<FeedProgressCheckpoint> {
            return checkpoints.values.toList()
        }

        override suspend fun getSyncArchive(accountId: Long): FeedProgressSyncArchive {
            return FeedProgressSyncArchive(checkpoints = checkpoints.mapKeys { it.key.second })
        }

        override suspend fun mergeSyncArchive(
            accountId: Long,
            remote: FeedProgressSyncArchive,
            now: Long
        ): FeedProgressSyncArchive {
            return remote
        }
    }

    private fun dummyIllust(id: Long): IllustSummaryDto = IllustSummaryDto(
        id = id,
        title = "Illust $id",
        authorId = 1L,
        authorName = "Artist 1",
        width = 1000,
        height = 1000,
        pageCount = 1,
        totalBookmarks = 10,
        totalViews = 100,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = emptyList(),
        previewUrl = "https://example.com/$id.jpg"
    )

    @Test
    fun `controller ignores scroll positions below index 4`() = runTest {
        val repo = FakeFeedProgressRepository()
        val items = (0L..10L).map { dummyIllust(it) }
        val controller = PtiloFeedProgressController(
            streamKey = "ranking:day:all",
            items = items,
            onRequestMore = null,
            scrollToIndex = { _, _ -> },
            repository = repo,
            accountId = 1L,
            settings = PtiloSettings(),
            coroutineScope = this
        )

        controller.onViewportChanged(firstVisibleItemIndex = 2, firstVisibleItemScrollOffset = 10)
        advanceTimeBy(2000)

        assertNull(repo.getCheckpoint(1L, "ranking:day:all"))
    }

    @Test
    fun `controller debounces and saves checkpoint after 1500ms when index at least 4`() = runTest {
        val repo = FakeFeedProgressRepository()
        val items = (0L..20L).map { dummyIllust(it * 10) }
        val controller = PtiloFeedProgressController(
            streamKey = "ranking:day:all",
            items = items,
            onRequestMore = null,
            scrollToIndex = { _, _ -> },
            repository = repo,
            accountId = 1L,
            settings = PtiloSettings(),
            coroutineScope = this
        )

        controller.onViewportChanged(firstVisibleItemIndex = 6, firstVisibleItemScrollOffset = 250)

        // 尚未达到 1500ms 防抖时间
        advanceTimeBy(1000)
        assertNull(repo.getCheckpoint(1L, "ranking:day:all"))

        // 超过 1500ms，触发保存
        advanceTimeBy(600)
        val saved = repo.getCheckpoint(1L, "ranking:day:all")
        assertNotNull(saved)
        assertEquals("ranking:day:all", saved.streamKey)
        assertEquals(60L, saved.anchorWorkId) // items[6].id = 60
        assertEquals(6, saved.approxIndex)
        // 邻居验证：包含前 3 个和后 3 个
        assertEquals(listOf(30L, 40L, 50L, 70L, 80L, 90L), saved.neighborWorkIds)
    }

    @Test
    fun `flushImmediately saves pending checkpoint without waiting for debounce`() = runTest {
        val repo = FakeFeedProgressRepository()
        val items = (0L..10L).map { dummyIllust(it + 100) }
        val controller = PtiloFeedProgressController(
            streamKey = "ranking:day:all",
            items = items,
            onRequestMore = null,
            scrollToIndex = { _, _ -> },
            repository = repo,
            accountId = 2L,
            settings = PtiloSettings(),
            coroutineScope = this
        )

        controller.onViewportChanged(firstVisibleItemIndex = 5, firstVisibleItemScrollOffset = 100)
        controller.flushImmediately()
        advanceTimeBy(10)

        val saved = repo.getCheckpoint(2L, "ranking:day:all")
        assertNotNull(saved)
        assertEquals(105L, saved.anchorWorkId)
    }

    @Test
    fun `resume finds anchor directly in items, scrolls and pulses highlight`() = runTest {
        val repo = FakeFeedProgressRepository()
        val items = (0L..20L).map { dummyIllust(it + 100) }
        var scrolledIndex = -1
        var scrolledRatio = -1f

        val controller = PtiloFeedProgressController(
            streamKey = "ranking:day:all",
            items = items,
            onRequestMore = null,
            scrollToIndex = { idx, ratio ->
                scrolledIndex = idx
                scrolledRatio = ratio
            },
            repository = repo,
            accountId = 1L,
            settings = PtiloSettings(),
            coroutineScope = this
        )

        repo.saveCheckpoint(
            1L,
            FeedProgressCheckpoint(
                streamKey = "ranking:day:all",
                anchorWorkId = 108L, // 对应 items[8]
                neighborWorkIds = listOf(107L, 109L),
                approxIndex = 8,
                scrollOffsetRatio = 0.35f,
                updatedAt = 1000L,
                deviceId = "test-device",
                deviceLabel = "Test"
            )
        )

        controller.loadInitialCheckpoint()
        advanceTimeBy(100)

        assertTrue(controller.shouldShowBanner)
        assertEquals(108L, controller.targetCheckpoint?.anchorWorkId)

        // 触发恢复
        controller.resume()
        advanceTimeBy(100)

        assertEquals(8, scrolledIndex)
        assertEquals(0.35f, scrolledRatio)
        assertEquals(108L, controller.highlightWorkId)
        assertTrue(controller.showUndoTop)
        assertFalse(controller.shouldShowBanner)

        // 1.2s 后高亮自动清除
        advanceTimeBy(1300)
        assertNull(controller.highlightWorkId)

        // 3s 后回到顶部撤销入口自动关闭
        advanceTimeBy(2000)
        assertFalse(controller.showUndoTop)
    }

    @Test
    fun `resume paginates up to 5 pages when anchor not in initial items`() = runTest {
        val repo = FakeFeedProgressRepository()
        var currentItems = (0L..9L).map { dummyIllust(it) }.toMutableList()
        var requestMoreCount = 0

        var scrolledIndex = -1

        val controller = PtiloFeedProgressController(
            streamKey = "ranking:day:all",
            items = currentItems,
            onRequestMore = {
                requestMoreCount++
                val nextStart = currentItems.size.toLong()
                val newPage = (nextStart until nextStart + 10L).map { dummyIllust(it) }
                currentItems.addAll(newPage)
            },
            scrollToIndex = { idx, _ -> scrolledIndex = idx },
            repository = repo,
            accountId = 1L,
            settings = PtiloSettings(),
            coroutineScope = this
        )

        // 目标锚点为 25L，位于第 3 页
        repo.saveCheckpoint(
            1L,
            FeedProgressCheckpoint(
                streamKey = "ranking:day:all",
                anchorWorkId = 25L,
                neighborWorkIds = listOf(24L, 26L),
                approxIndex = 25,
                scrollOffsetRatio = 0f,
                updatedAt = 1000L,
                deviceId = "test",
                deviceLabel = "Test"
            )
        )

        controller.loadInitialCheckpoint()
        advanceTimeBy(50)

        controller.resume()

        // 推动分页轮询（翻页两次约 200ms）
        advanceTimeBy(300)

        assertTrue(requestMoreCount in 2..3)
        assertEquals(25, scrolledIndex)
        assertEquals(25L, controller.highlightWorkId)
        assertTrue(controller.showUndoTop)

        // 1.2s 后高亮清除
        advanceTimeBy(1000)
        assertNull(controller.highlightWorkId)
    }

    @Test
    fun `resume respects 5 pages limit and falls back to neighbors or approxIndex`() = runTest {
        val repo = FakeFeedProgressRepository()
        var currentItems = (0L..9L).map { dummyIllust(it) }.toMutableList()
        var requestMoreCount = 0
        var scrolledIndex = -1

        val controller = PtiloFeedProgressController(
            streamKey = "ranking:day:all",
            items = currentItems,
            onRequestMore = {
                requestMoreCount++
                val nextStart = currentItems.size.toLong()
                // 只翻页到 40，目标 999 永远不会出现
                val newPage = (nextStart until nextStart + 5L).map { dummyIllust(it) }
                currentItems.addAll(newPage)
            },
            scrollToIndex = { idx, _ -> scrolledIndex = idx },
            repository = repo,
            accountId = 1L,
            settings = PtiloSettings(),
            coroutineScope = this
        )

        repo.saveCheckpoint(
            1L,
            FeedProgressCheckpoint(
                streamKey = "ranking:day:all",
                anchorWorkId = 999L, // 缺失
                neighborWorkIds = listOf(7L), // 存在于首批
                approxIndex = 15,
                scrollOffsetRatio = 0f,
                updatedAt = 1000L,
                deviceId = "test",
                deviceLabel = "Test"
            )
        )

        controller.loadInitialCheckpoint()
        advanceTimeBy(50)

        controller.resume()
        // 推动 5 次翻页（每次 100ms 轮询）
        advanceTimeBy(600)

        // 翻页上限 5 次
        assertTrue(requestMoreCount <= 5)
        // 成功降级命中 neighborWorkIds 中的 7L
        assertEquals(7, scrolledIndex)
        assertEquals(7L, controller.highlightWorkId)
        assertTrue(controller.showUndoTop)

        // 1.2s 后高亮清除
        advanceTimeBy(800)
        assertNull(controller.highlightWorkId)
    }

    @Test
    fun `scrolling past top auto dismisses banner`() = runTest {
        val repo = FakeFeedProgressRepository()
        val items = (0L..10L).map { dummyIllust(it) }
        val controller = PtiloFeedProgressController(
            streamKey = "ranking:day:all",
            items = items,
            onRequestMore = null,
            scrollToIndex = { _, _ -> },
            repository = repo,
            accountId = 1L,
            settings = PtiloSettings(),
            coroutineScope = this
        )

        repo.saveCheckpoint(
            1L,
            FeedProgressCheckpoint(
                streamKey = "ranking:day:all",
                anchorWorkId = 5L,
                neighborWorkIds = emptyList(),
                approxIndex = 5,
                scrollOffsetRatio = 0f,
                updatedAt = 1000L,
                deviceId = "test",
                deviceLabel = "Test"
            )
        )

        controller.loadInitialCheckpoint()
        advanceTimeBy(50)

        assertTrue(controller.shouldShowBanner)

        // 视口下滚，首个可见项变为 2 (> 0)
        controller.onViewportChanged(firstVisibleItemIndex = 2, firstVisibleItemScrollOffset = 50)
        assertFalse(controller.shouldShowBanner)
    }
}
