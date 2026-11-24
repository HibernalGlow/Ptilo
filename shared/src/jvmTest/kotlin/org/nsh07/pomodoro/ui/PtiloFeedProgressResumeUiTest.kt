package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.nsh07.pomodoro.ui.novelfeed.FeedSnapshot
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloUnifiedFeedLayout
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.FeedPresentationSettings
import org.ptilo.core.domain.FeedProgressCheckpoint
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressSyncArchive
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 回归：恢复胶囊点击后必须真正滚动到断点位置。
 *
 * 之前点击“继续”只切换了胶囊状态，列表位置不动。这里直接渲染真实的
 * [PtiloIllustFeedLayout]，让控制器像页面那样拿到布局绑定的滚动回调，
 * 然后模拟点击“继续”，断言目标作品进入视口、顶部作品离开视口。
 */
@OptIn(ExperimentalTestApi::class)
class PtiloFeedProgressResumeUiTest {

    private class FakeRepo(private val checkpoint: FeedProgressCheckpoint) : FeedProgressRepository {
        override val feedProgressChanges: Flow<Long> = emptyFlow()
        override suspend fun getCheckpoint(accountId: Long, streamKey: String): FeedProgressCheckpoint = checkpoint
        override suspend fun saveCheckpoint(accountId: Long, checkpoint: FeedProgressCheckpoint) = Unit
        override suspend fun deleteCheckpoint(accountId: Long, streamKey: String, deletedAt: Long) = Unit
        override suspend fun clearAllCheckpoints(accountId: Long, deletedAt: Long) = Unit
        override suspend fun getAllCheckpoints(accountId: Long): List<FeedProgressCheckpoint> = listOf(checkpoint)
        override suspend fun getSyncArchive(accountId: Long): FeedProgressSyncArchive = FeedProgressSyncArchive()
        override suspend fun mergeSyncArchive(
            accountId: Long,
            remote: FeedProgressSyncArchive,
            now: Long
        ): FeedProgressSyncArchive = remote
    }

    private fun illust(id: Long): IllustSummaryDto = IllustSummaryDto(
        id = id,
        title = "作品$id",
        authorId = 1L,
        authorName = "画师",
        width = 1000,
        height = 1400,
        pageCount = 1,
        totalBookmarks = 10,
        totalViews = 100,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = emptyList(),
        previewUrl = "https://example.com/$id.jpg"
    )

    private fun novel(id: Long): org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry = org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry(
        novel = org.ptilo.core.contracts.NovelSummaryDto(
            id = id,
            title = "小说$id",
            authorId = 2L,
            authorName = "作者",
            textLength = 5000,
            totalBookmarks = 5,
            isBookmarked = false,
            tags = emptyList()
        )
    )

    private fun checkpoint(anchorId: Long, index: Int) = FeedProgressCheckpoint(
        streamKey = "ranking:day:all",
        anchorWorkId = anchorId,
        neighborWorkIds = emptyList(),
        approxIndex = index,
        scrollOffsetRatio = 0f,
        updatedAt = 1_000L,
        deviceId = "test-device",
        deviceLabel = "Test"
    )

    @Test
    fun masonryResumeScrollsToCheckpoint() = verifyResume(masonry = true)

    @Test
    fun socialSingleColumnResumeScrollsToCheckpoint() = verifyResume(masonry = false)

    @Test
    fun recompositionDoesNotClobberScrollerBinding() = runComposeUiTest {
        val items = (0L until 40L).map(::illust)
        val repo = FakeRepo(checkpoint(anchorId = 25L, index = 25))
        var controller: PtiloFeedProgressController? = null
        var recomposeTrigger by androidx.compose.runtime.mutableStateOf(0)

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                // 读取触发器以驱动父组件重组
                @Suppress("UNUSED_VARIABLE")
                val tick = recomposeTrigger
                val created = rememberPtiloFeedProgressController(
                    streamKey = "ranking:day:all",
                    items = items,
                    onRequestMore = null,
                    repository = repo,
                    accountId = 1L,
                    settings = PtiloSettings()
                )
                controller = created
                Box(Modifier.size(400.dp, 800.dp)) {
                    PtiloIllustFeedLayout(
                        items = items,
                        settings = PtiloSettings(),
                        layoutMode = FeedLayoutMode.MASONRY,
                        selectedId = null,
                        bottomPadding = 0.dp,
                        minCardWidth = 160.dp,
                        spacing = 8.dp,
                        onSelectIllust = {},
                        onQuickDownload = {},
                        progressController = created
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithText("继续").assertExists("恢复胶囊应出现")

        // 模拟页面数据加载后或状态变化引发的重组（原 bug 中重组会将 scroller 覆盖为 no-op）
        recomposeTrigger++
        waitForIdle()

        onNodeWithText("继续").performClick()
        waitForIdle()

        assertTrue(controller?.showUndoTop == true, "重组后点击继续仍应成功定位")
        onNodeWithText("作品25").assertExists("恢复后目标作品应进入视口")
        onNodeWithText("作品0").assertDoesNotExist()
    }

    @Test
    fun unifiedFeedSocialResumeScrollsToCheckpoint() = runComposeUiTest {
        val items = (0L until 40L).map(::illust)
        val repo = FakeRepo(checkpoint(anchorId = 25L, index = 25))
        var controller: PtiloFeedProgressController? = null

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                val created = rememberPtiloFeedProgressController(
                    streamKey = "following:all:all",
                    items = items,
                    onRequestMore = null,
                    repository = repo,
                    accountId = 1L,
                    settings = PtiloSettings()
                )
                controller = created
                Box(Modifier.size(400.dp, 800.dp)) {
                    PtiloUnifiedFeedLayout(
                        lens = PtiloMediaLens.ALL,
                        illustItems = items,
                        novelSnapshot = FeedSnapshot(),
                        settings = PtiloSettings(feedPresentation = FeedPresentationSettings(followingFeedLayout = FeedLayoutMode.SOCIAL)),
                        layoutMode = FeedLayoutMode.SOCIAL,
                        selectedIllustId = null,
                        bottomPadding = 0.dp,
                        minCardWidth = 160.dp,
                        spacing = 8.dp,
                        illustHasMore = false,
                        illustLoading = false,
                        onLoadMoreIllusts = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onOpenNovel = {},
                        progressController = created
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithText("继续").assertExists("关注动态恢复胶囊应出现")
        onNodeWithText("作品0").assertExists("初始应停在顶部")

        onNodeWithText("继续").performClick()
        waitForIdle()

        assertTrue(controller?.showUndoTop == true, "动态页点击继续后应进入已定位状态")
        onNodeWithText("作品25").assertExists("动态恢复后目标作品应进入视口")
        onNodeWithText("作品0").assertDoesNotExist()
    }

    @Test
    fun unifiedFeedMasonryWithNovelsResumeScrollsToCheckpoint() = runComposeUiTest {
        val items = (0L until 40L).map(::illust)
        val novels = (100L until 110L).map(::novel)
        val repo = FakeRepo(checkpoint(anchorId = 25L, index = 25))
        var controller: PtiloFeedProgressController? = null

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                val created = rememberPtiloFeedProgressController(
                    streamKey = "following:all:all",
                    items = items,
                    onRequestMore = null,
                    repository = repo,
                    accountId = 1L,
                    settings = PtiloSettings()
                )
                controller = created
                Box(Modifier.size(400.dp, 800.dp)) {
                    PtiloUnifiedFeedLayout(
                        lens = PtiloMediaLens.ALL,
                        illustItems = items,
                        novelSnapshot = FeedSnapshot(items = novels),
                        settings = PtiloSettings(),
                        layoutMode = FeedLayoutMode.MASONRY,
                        selectedIllustId = null,
                        bottomPadding = 0.dp,
                        minCardWidth = 160.dp,
                        spacing = 8.dp,
                        illustHasMore = false,
                        illustLoading = false,
                        onLoadMoreIllusts = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onOpenNovel = {},
                        progressController = created
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithText("继续").assertExists("关注动态恢复胶囊应出现")
        onNodeWithText("作品0").assertExists("初始应停在顶部")

        onNodeWithText("继续").performClick()
        waitForIdle()

        assertTrue(controller?.showUndoTop == true, "混排动态点击继续后应进入已定位状态")
        onNodeWithText("作品25").assertExists("混排恢复后目标作品应进入视口")
        onNodeWithText("作品0").assertDoesNotExist()
    }

    private fun verifyResume(masonry: Boolean) = runComposeUiTest {
        val items = (0L until 40L).map(::illust)
        val repo = FakeRepo(checkpoint(anchorId = 25L, index = 25))
        var controller: PtiloFeedProgressController? = null

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val created = androidx.compose.runtime.remember {
                    PtiloFeedProgressController(
                        streamKey = "ranking:day:all",
                        items = items,
                        onRequestMore = null,
                        scrollToIndex = { _, _ -> },
                        repository = repo,
                        accountId = 1L,
                        settings = PtiloSettings(),
                        coroutineScope = scope
                    )
                }
                controller = created
                LaunchedEffect(Unit) { created.loadInitialCheckpoint() }
                Box(Modifier.size(400.dp, 800.dp)) {
                    PtiloIllustFeedLayout(
                        items = items,
                        settings = PtiloSettings(),
                        layoutMode = if (masonry) FeedLayoutMode.MASONRY else FeedLayoutMode.SOCIAL,
                        selectedId = null,
                        bottomPadding = 0.dp,
                        minCardWidth = 160.dp,
                        spacing = 8.dp,
                        onSelectIllust = {},
                        onQuickDownload = {},
                        progressController = created
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithText("继续").assertExists("恢复胶囊应出现")
        onNodeWithText("作品0").assertExists("初始应停在顶部")

        onNodeWithText("继续").performClick()
        waitForIdle()

        assertTrue(controller?.showUndoTop == true, "点击继续后应进入已定位状态")
        onNodeWithText("作品25").assertExists("恢复后目标作品应进入视口")
        onNodeWithText("作品0").assertDoesNotExist()
    }
}
