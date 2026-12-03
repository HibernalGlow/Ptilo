package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkspaceReturnNavigationTest {
    @Test
    fun closingArtistOpenedFromFeedDoesNotFocusBackgroundBubble() {
        val manager = WorkspaceManager()
        val background = manager.openNovel(1L, "后台小说")
        manager.collapseToFeed()
        val artist = manager.openArtist(2L, "画师")

        manager.dismissWorkspace(artist.workspaceId)

        assertAtFeed(manager)
        assertEquals(listOf(background.workspaceId), manager.workspaces.map { it.workspaceId })
    }

    @Test
    fun closingReusedArtistOpenedFromFeedDoesNotRestoreItsOldOrigin() {
        val manager = WorkspaceManager()
        val origin = manager.openNovel(1L)
        val artist = manager.openArtist(2L, "画师")
        manager.collapseToFeed()

        assertEquals(artist.workspaceId, manager.openArtist(2L, "画师").workspaceId)
        manager.dismissWorkspace(artist.workspaceId)

        assertAtFeed(manager)
        assertTrue(manager.workspaces.any { it.workspaceId == origin.workspaceId })
    }

    @Test
    fun closingNestedArtistReturnsToTheActualOpenerNotFirstBubble() {
        val manager = WorkspaceManager()
        val origin = manager.openNovel(1L)
        val unrelated = manager.openArtist(2L, "无关画师")
        manager.collapseToFeed()
        manager.selectWorkspace(origin.workspaceId)
        val artist = manager.openArtist(3L, "当前画师")

        manager.dismissWorkspace(artist.workspaceId)

        assertFocused(manager, origin.workspaceId)
        assertTrue(manager.workspaces.any { it.workspaceId == unrelated.workspaceId })
    }

    @Test
    fun nestedWorkspacesReturnInOpeningOrderThenToFeed() {
        val manager = WorkspaceManager()
        val first = manager.openArtist(1L, "第一位")
        val second = manager.openArtist(2L, "第二位")
        val novel = manager.openNovel(3L)

        manager.dismissWorkspace(novel.workspaceId)
        assertFocused(manager, second.workspaceId)
        manager.dismissWorkspace(second.workspaceId)
        assertFocused(manager, first.workspaceId)
        manager.dismissWorkspace(first.workspaceId)
        assertAtFeed(manager)
    }

    @Test
    fun closingInactiveBubbleDoesNotChangeCurrentWorkspace() {
        val manager = WorkspaceManager()
        val first = manager.openArtist(1L, "第一位")
        val second = manager.openArtist(2L, "第二位")

        manager.dismissWorkspace(first.workspaceId)

        assertFocused(manager, second.workspaceId)
        manager.dismissWorkspace(second.workspaceId)
        assertAtFeed(manager)
    }

    @Test
    fun closingAnIntermediateOriginSkipsItOnReturn() {
        val manager = WorkspaceManager()
        val first = manager.openArtist(1L, "第一位")
        val second = manager.openArtist(2L, "第二位")
        val third = manager.openArtist(3L, "第三位")

        manager.dismissWorkspace(second.workspaceId)
        assertFocused(manager, third.workspaceId)
        manager.dismissWorkspace(third.workspaceId)

        assertFocused(manager, first.workspaceId)
    }

    @Test
    fun closingSelectedBubbleWhileMinimizedStaysAtFeed() {
        val manager = WorkspaceManager()
        val first = manager.openArtist(1L, "第一位")
        val second = manager.openArtist(2L, "第二位")
        manager.collapseToFeed()

        manager.dismissWorkspace(second.workspaceId)

        assertAtFeed(manager)
        assertEquals(first.workspaceId, manager.workspaces.single().workspaceId)
    }

    @Test
    fun closingAnUnselectedBubbleWhileMinimizedDoesNotFocusSelectedBubble() {
        val manager = WorkspaceManager()
        val first = manager.openArtist(1L, "第一位")
        val second = manager.openArtist(2L, "第二位")
        manager.collapseToFeed()

        manager.dismissWorkspace(first.workspaceId)

        assertFalse(manager.isWorkspaceFocused)
        assertEquals(second.workspaceId, manager.selectedWorkspaceId)
    }

    @Test
    fun selectingBubbleFromFeedStartsANewReturnPath() {
        val manager = WorkspaceManager()
        val first = manager.openArtist(1L, "第一位")
        val second = manager.openArtist(2L, "第二位")
        manager.collapseToFeed()
        manager.selectWorkspace(second.workspaceId)

        manager.dismissWorkspace(second.workspaceId)

        assertAtFeed(manager)
        assertEquals(first.workspaceId, manager.workspaces.single().workspaceId)
    }

    @Test
    fun reselectingCurrentWorkspaceDoesNotAddSelfAsReturnTarget() {
        val manager = WorkspaceManager()
        val first = manager.openArtist(1L, "第一位")
        val second = manager.openArtist(2L, "第二位")
        repeat(3) { manager.selectWorkspace(second.workspaceId) }

        manager.dismissWorkspace(second.workspaceId)

        assertFocused(manager, first.workspaceId)
        manager.dismissWorkspace(first.workspaceId)
        assertAtFeed(manager)
    }

    @Test
    fun revisitingWorkspaceReturnsToPreviousVisibleWorkspaceWithoutCycles() {
        val manager = WorkspaceManager()
        val first = manager.openArtist(1L, "第一位")
        val second = manager.openArtist(2L, "第二位")
        manager.selectWorkspace(first.workspaceId)

        manager.dismissWorkspace(first.workspaceId)
        assertFocused(manager, second.workspaceId)
        manager.dismissWorkspace(second.workspaceId)
        assertAtFeed(manager)
    }

    @Test
    fun forcedNewArtistReturnsToOriginalInstance() {
        val manager = WorkspaceManager()
        val first = manager.openArtist(1L, "画师")
        val second = manager.openArtist(1L, "画师", forceNew = true)

        manager.dismissWorkspace(second.workspaceId)

        assertFocused(manager, first.workspaceId)
    }

    @Test
    fun backFromArtworkOpenedInArtistBubbleReturnsToArtistBubble() {
        val manager = WorkspaceManager()
        val origin = manager.openNovel(1L, "打开气泡前的界面")
        manager.collapseToFeed()
        val artist = manager.openArtist(2L, "画师")
        manager.openArtworkInWorkspace(artist.workspaceId, work(101L))

        manager.navigateBackInWorkspace()

        assertFocused(manager, artist.workspaceId)
        assertNull(manager.activeWorkspace?.activeWork)
        assertTrue(manager.workspaces.any { it.workspaceId == origin.workspaceId })

        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
        assertEquals(artist.workspaceId, manager.selectedWorkspaceId)
    }

    @Test
    fun backClosesEachOpenWorkBeforeLeavingArtistBubble() {
        val manager = WorkspaceManager()
        val artist = manager.openArtist(1L, "画师")
        val first = work(201L)
        val second = work(202L)
        manager.openArtworkInWorkspace(artist.workspaceId, first)
        manager.openArtworkInWorkspace(artist.workspaceId, second)

        manager.navigateBackInWorkspace()
        assertEquals(first.id, manager.activeWorkspace?.activeWork?.id)

        manager.navigateBackInWorkspace()
        assertFocused(manager, artist.workspaceId)
        assertNull(manager.activeWorkspace?.activeWork)

        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
    }

    @Test
    fun backFromSpecialPanelWorkDetailKeepsItsBubbleOpen() {
        val manager = WorkspaceManager()
        val panel = manager.openSpecialPanel(SpecialPanelKind.RECOMMENDED_ARTISTS)
        manager.openSpecialPanelWork(panel.workspaceId, work(301L))

        manager.navigateBackInWorkspace()

        assertFocused(manager, panel.workspaceId)
        assertNull(manager.activeWorkspace?.specialPanelWork)
    }

    @Test
    fun artistBubbleReportsWhenItsLocalDetailIsOpen() {
        val manager = WorkspaceManager()
        val artist = manager.openArtist(1L, "画师")
        assertFalse(manager.activeWorkspace!!.hasOpenLocalDetail)

        manager.openArtworkInWorkspace(artist.workspaceId, work(401L))
        assertTrue(manager.activeWorkspace!!.hasOpenLocalDetail)

        manager.navigateBackInWorkspace()
        assertFalse(manager.activeWorkspace!!.hasOpenLocalDetail)
    }

    @Test
    fun specialPanelWorkIsKeptPerPanelAndCanBeClosedWithoutLeavingThePanel() {
        val manager = WorkspaceManager()
        val review = manager.openSpecialPanel(SpecialPanelKind.QUICK_REVIEW)
        val artists = manager.openSpecialPanel(SpecialPanelKind.RECOMMENDED_ARTISTS)
        val sample = work(7)

        manager.openSpecialPanelWork(review.workspaceId, sample)
        assertEquals(
            sample.id,
            manager.workspaces.first { it.workspaceId == review.workspaceId }.specialPanelWork?.id
        )
        assertNull(manager.workspaces.first { it.workspaceId == artists.workspaceId }.specialPanelWork)

        manager.selectWorkspace(review.workspaceId)
        manager.closeSpecialPanelWork(review.workspaceId)
        assertNull(manager.activeWorkspace?.specialPanelWork)
        assertEquals(review.workspaceId, manager.selectedWorkspaceId)
    }

    @Test
    fun backFromArtistOpenedInsideQuickReviewReturnsToQuickReviewBeforeFeed() {
        val manager = WorkspaceManager()
        val review = manager.openSpecialPanel(SpecialPanelKind.QUICK_REVIEW)
        manager.openSpecialPanelWork(review.workspaceId, work(701L))
        val artist = manager.openArtist(42L, "回顾中点开的画师")
        manager.openArtworkInWorkspace(artist.workspaceId, work(702L))

        // 1. 先关闭画师气泡内作品详情，留在画师工作区
        manager.navigateBackInWorkspace()
        assertFocused(manager, artist.workspaceId)
        assertNull(manager.activeWorkspace?.activeWork)

        // 2. 再返回：退回到打开它的「快速回顾」气泡，而不是直接跳回主信息流
        manager.navigateBackInWorkspace()
        assertFocused(manager, review.workspaceId)
        assertEquals(701L, manager.activeWorkspace?.specialPanelWork?.id)

        // 3. 再返回：关闭「快速回顾」内的作品详情，留在快速回顾列表
        manager.navigateBackInWorkspace()
        assertFocused(manager, review.workspaceId)
        assertNull(manager.activeWorkspace?.specialPanelWork)

        // 4. 再返回：收起回主信息流
        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
    }

    @Test
    fun backFromNestedSpecialPanelReturnsToPreviousWorkspaceWithoutLooping() {
        val manager = WorkspaceManager()
        val review = manager.openSpecialPanel(SpecialPanelKind.QUICK_REVIEW)
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH)

        manager.navigateBackInWorkspace()
        assertFocused(manager, review.workspaceId)

        // 再次返回直接回到主信息流，不会再跳回 search 形成循环
        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
        assertEquals(2, manager.workspaces.size)
    }

    @Test
    fun reusedNovelUsesItsLatestOpeningOrigin() {
        val manager = WorkspaceManager()
        val novel = manager.openNovel(1L, accountId = 10L)
        manager.collapseToFeed()
        val artist = manager.openArtist(2L, "画师")
        assertEquals(novel.workspaceId, manager.openNovel(1L, accountId = 10L).workspaceId)

        manager.dismissWorkspace(novel.workspaceId)

        assertFocused(manager, artist.workspaceId)
    }

    @Test
    fun backFromNovelOpenedInArtistReturnsToArtistThenClosesNovelDetailBeforeFeed() {
        val manager = WorkspaceManager()
        val artist = manager.openArtist(42L, "作者")
        val novelB = NovelSummaryDto(
            id = 9002L, title = "另一部新小说", authorId = 42L, authorName = "作者",
            textLength = 3200, totalBookmarks = 120, isBookmarked = false, tags = emptyList()
        )
        manager.openNovelInWorkspace(artist.workspaceId, novelB)
        assertTrue(manager.activeWorkspace!!.hasOpenLocalDetail)

        val readerWs = manager.openNovel(novelB.id, novelB.title, accountId = 10L)
        assertFocused(manager, readerWs.workspaceId)

        // 1. 从小说阅读器返回：退回到画师工作区（保留刚才打开的小说详情），不会连带画师页一起退回主信息流
        manager.navigateBackInWorkspace()
        assertFocused(manager, artist.workspaceId)
        assertEquals(novelB.id, manager.activeWorkspace?.activeNovel?.id)

        // 2. 再返回：关闭画师工作区内的小说详情，停留在画师工作区
        manager.navigateBackInWorkspace()
        assertFocused(manager, artist.workspaceId)
        assertNull(manager.activeWorkspace?.activeNovel)

        // 3. 再返回：才收起画师工作区回到主信息流
        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
    }

    @Test
    fun novelSeriesOpensAsFloatingBubbleAndClosesLocalDetailBeforeLeaving() {
        val manager = WorkspaceManager()
        val seriesWs = manager.openNovelSeries(555L, "测试小说系列")
        assertEquals(WorkspaceKind.NOVEL_SERIES, seriesWs.kind)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)
        assertFocused(manager, seriesWs.workspaceId)

        val chapter = NovelSummaryDto(
            id = 55501L, title = "第一章", authorId = 42L, authorName = "作者",
            textLength = 2400, totalBookmarks = 88, isBookmarked = false, tags = emptyList()
        )
        manager.openNovelInWorkspace(seriesWs.workspaceId, chapter)
        assertTrue(manager.activeWorkspace!!.hasOpenLocalDetail)

        // 1. 返回先关闭系列气泡内的章节详情，系列悬浮气泡保持打开
        manager.navigateBackInWorkspace()
        assertFocused(manager, seriesWs.workspaceId)
        assertNull(manager.activeWorkspace?.activeNovel)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)

        // 2. 再次返回收起回主界面
        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
    }

    @Test
    fun returningWakesDormantOriginAndUpdatesRecency() {
        val origin = ArtistWorkspace("origin", 1L, "原画师", lastUsedAt = 1L, dormant = true)
        val background = (2L..6L).map {
            ArtistWorkspace("background-$it", it, "后台 $it", lastUsedAt = it)
        }
        val manager = WorkspaceManager(background + origin, origin.workspaceId)
        val child = manager.openArtist(7L, "当前画师")
        assertTrue(manager.workspaces.first { it.workspaceId == origin.workspaceId }.dormant)

        manager.dismissWorkspace(child.workspaceId)

        assertFocused(manager, origin.workspaceId)
        assertFalse(manager.activeWorkspace!!.dormant)
        assertTrue(manager.activeWorkspace!!.lastUsedAt > origin.lastUsedAt)
        assertEquals("已从后台休眠恢复 原画师", manager.lastWakeupMessage)
    }

    @Test
    fun initializedWorkspaceCanBeAnOriginWithoutInferringOtherBackgroundBubbles() {
        val background = ArtistWorkspace("background", 1L, "后台")
        val origin = ArtistWorkspace("origin", 2L, "来源")
        val manager = WorkspaceManager(listOf(background, origin), origin.workspaceId)
        val child = manager.openArtist(3L, "当前")

        manager.dismissWorkspace(child.workspaceId)
        assertFocused(manager, origin.workspaceId)
        manager.dismissWorkspace(origin.workspaceId)
        assertAtFeed(manager)
        assertEquals(background.workspaceId, manager.workspaces.single().workspaceId)
    }

    @Test
    fun closingUnknownWorkspaceDoesNotChangeNavigation() {
        val manager = WorkspaceManager()
        val artist = manager.openArtist(1L, "画师")

        manager.dismissWorkspace("missing")
        assertFocused(manager, artist.workspaceId)
        manager.dismissWorkspace(artist.workspaceId)
        assertAtFeed(manager)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun singleBubbleTapReturnsDirectlyWithoutExpandingTheBar() = runComposeUiTest {
        val manager = WorkspaceManager()
        val only = manager.openSpecialPanel(SpecialPanelKind.QUICK_REVIEW)
        manager.collapseToFeed()
        val selected = mutableListOf<String>()
        var expanded = 0

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.size(120.dp, 80.dp)) {
                    PtiloFusedCornerCapsule(
                        manager = manager,
                        settings = PtiloSettings(),
                        collapsedTopBarActions = null,
                        onExpand = { expanded++ },
                        onSelectWorkspace = { selected += it }
                    )
                }
            }
        }

        onNodeWithTag("workspace_fused_capsule").performClick()
        assertEquals(listOf(only.workspaceId), selected)
        assertEquals(0, expanded)
    }

    @Test
    fun backFromFloatingSearchOpenedInsideArtistBubbleReturnsToArtistBeforeFeed() {
        val manager = WorkspaceManager()
        val artist = manager.openArtist(88L, "画师A")
        manager.openArtworkInWorkspace(artist.workspaceId, work(8801L))
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)

        val search = manager.openSpecialPanel(
            SpecialPanelKind.SEARCH,
            singleInstance = true,
            initialWindowMode = WorkspaceWindowMode.FLOATING
        )
        assertFocused(manager, search.workspaceId)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)

        // 1. 从悬浮搜索气泡返回：回到上一层画师气泡（恢复全屏态与作品详情），不直接退回无气泡主信息流
        manager.navigateBackInWorkspace()
        assertFocused(manager, artist.workspaceId)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
        assertEquals(8801L, manager.activeWorkspace?.activeWork?.id)

        // 2. 再返回：关闭画师气泡内的作品详情，留在画师气泡
        manager.navigateBackInWorkspace()
        assertFocused(manager, artist.workspaceId)
        assertNull(manager.activeWorkspace?.activeWork)

        // 3. 再返回：才收起回无气泡主信息流
        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
    }

    @Test
    fun backFromReusedFloatingSearchOpenedInsideArtistBubbleReturnsToArtist() {
        val manager = WorkspaceManager()
        // 后台已有一个旧搜索气泡
        val existingSearch = manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = true)
        manager.collapseToFeed()

        val artist = manager.openArtist(99L, "画师B")
        val reusedSearch = manager.openSpecialPanel(
            SpecialPanelKind.SEARCH,
            singleInstance = true,
            initialWindowMode = WorkspaceWindowMode.FLOATING
        )
        assertEquals(existingSearch.workspaceId, reusedSearch.workspaceId)
        assertFocused(manager, reusedSearch.workspaceId)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)

        manager.navigateBackInWorkspace()
        assertFocused(manager, artist.workspaceId)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)

        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun tappingFloatingStageScrimFromNestedSearchReturnsToArtistBubbleInsteadOfFeed() = runComposeUiTest {
        val manager = WorkspaceManager()
        val artist = manager.openArtist(108L, "画师C")
        val search = manager.openSpecialPanel(
            SpecialPanelKind.SEARCH,
            singleInstance = true,
            initialWindowMode = WorkspaceWindowMode.FLOATING
        )
        assertFocused(manager, search.workspaceId)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                PtiloWorkspaceFloatingStage(
                    manager = manager,
                    settings = PtiloSettings(),
                    isPhone = true
                ) {
                    Box(Modifier.size(200.dp))
                }
            }
        }

        waitForIdle()
        onNodeWithTag("workspace_floating_stage").performTouchInput { click(Offset(2f, 2f)) }
        waitForIdle()

        assertFocused(manager, artist.workspaceId)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
    }

    @Test
    fun unpinnedNovelBackDismissesInsteadOfAutoEnteringBubble() {
        val manager = WorkspaceManager()
        val novel = manager.openNovel(9001L, "直接阅读的小说", accountId = 1L)
        assertFalse(novel.pinnedAsBubble)
        assertEquals(1, manager.workspaces.size)

        manager.navigateBackInWorkspace()
        assertAtFeed(manager)
        assertTrue(manager.workspaces.isEmpty())
    }

    @Test
    fun pinnedNovelBackMinimizesToBubbleAndExplicitDismissRemovesIt() {
        val manager = WorkspaceManager()
        val novel = manager.openNovel(9002L, "主动挂起的小说", accountId = 1L)
        manager.pinWorkspaceAsBubble(novel.workspaceId)

        assertFalse(manager.isWorkspaceFocused)
        assertEquals(1, manager.workspaces.size)
        assertTrue(manager.workspaces.single().pinnedAsBubble)

        manager.selectWorkspace(novel.workspaceId)
        assertFocused(manager, novel.workspaceId)

        // 已挂起的小说按返回只收起到气泡栏，不销毁
        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
        assertEquals(1, manager.workspaces.size)

        // 显式关闭按钮才彻底移除气泡
        manager.dismissWorkspace(novel.workspaceId)
        assertTrue(manager.workspaces.isEmpty())
    }

    @Test
    fun specialPanelRelatedNavigationPopsBackBeforeClosingDetail() {
        val manager = WorkspaceManager()
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        manager.openSpecialPanelWork(search.workspaceId, work(301L))
        manager.openSpecialPanelWork(search.workspaceId, work(302L), pushHistory = true)
        manager.openSpecialPanelWork(search.workspaceId, work(303L), pushHistory = true)

        assertEquals(303L, manager.activeWorkspace?.specialPanelWork?.id)

        manager.navigateBackInWorkspace()
        assertEquals(302L, manager.activeWorkspace?.specialPanelWork?.id)

        manager.navigateBackInWorkspace()
        assertEquals(301L, manager.activeWorkspace?.specialPanelWork?.id)

        manager.navigateBackInWorkspace()
        assertNull(manager.activeWorkspace?.specialPanelWork)
        assertTrue(manager.isWorkspaceFocused)
    }

    @Test
    fun artistWorkspaceBackPopsMostRecentlyOpenedRelatedWorkFirst() {
        val manager = WorkspaceManager()
        val artist = manager.openArtist(1L, "画师")
        manager.openArtworkInWorkspace(artist.workspaceId, work(401L))
        manager.openArtworkInWorkspace(artist.workspaceId, work(402L))
        manager.openArtworkInWorkspace(artist.workspaceId, work(403L))

        manager.navigateBackInWorkspace()
        assertEquals(402L, manager.activeWorkspace?.activeWork?.id)

        manager.navigateBackInWorkspace()
        assertEquals(401L, manager.activeWorkspace?.activeWork?.id)

        manager.navigateBackInWorkspace()
        assertNull(manager.activeWorkspace?.activeWork)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun layeredBubblesPreserveStateWithoutReloadOnReturn() = runComposeUiTest {
        val manager = WorkspaceManager()
        val artist = manager.openArtist(11L, "画师A")
        val mountCounts = mutableMapOf<String, Int>()

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.size(320.dp)) {
                    manager.workspaces.filterNot { it.dormant }.forEach { ws ->
                        androidx.compose.runtime.key(ws.workspaceId) {
                            val visible = manager.isWorkspaceFocused && manager.selectedWorkspaceId == ws.workspaceId
                            PtiloKeepAliveWorkspaceSlot(visible = visible) {
                                androidx.compose.runtime.LaunchedEffect(ws.workspaceId) {
                                    mountCounts[ws.workspaceId] = (mountCounts[ws.workspaceId] ?: 0) + 1
                                }
                                Box(Modifier.size(100.dp))
                            }
                        }
                    }
                }
            }
        }

        waitForIdle()
        assertEquals(1, mountCounts[artist.workspaceId])

        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH, initialWindowMode = WorkspaceWindowMode.FLOATING)
        waitForIdle()
        assertEquals(1, mountCounts[artist.workspaceId])
        assertEquals(1, mountCounts[search.workspaceId])

        val rec = manager.openSpecialPanel(SpecialPanelKind.RECOMMENDED_ARTISTS)
        waitForIdle()
        assertEquals(1, mountCounts[artist.workspaceId])
        assertEquals(1, mountCounts[search.workspaceId])
        assertEquals(1, mountCounts[rec.workspaceId])

        // 逐级返回：每个被覆盖的气泡都保持原挂载实例、零重载
        manager.navigateBackInWorkspace()
        waitForIdle()
        assertFocused(manager, search.workspaceId)
        assertEquals(1, mountCounts[search.workspaceId])

        manager.navigateBackInWorkspace()
        waitForIdle()
        assertFocused(manager, artist.workspaceId)
        assertEquals(1, mountCounts[artist.workspaceId])
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun backFromArtworkOpenedInSearchBubbleClosesOnlyDetailAndKeepsSearchResultsOpen() = runComposeUiTest {
        val manager = WorkspaceManager()
        val search = manager.openSpecialPanel(
            SpecialPanelKind.SEARCH,
            singleInstance = true,
            initialWindowMode = WorkspaceWindowMode.FLOATING
        )
        val targetWork = work(9101L)
        val input = androidx.navigationevent.DirectNavigationEventInput()
        val owner = object : androidx.navigationevent.NavigationEventDispatcherOwner {
            override val navigationEventDispatcher =
                androidx.navigationevent.NavigationEventDispatcher(onBackCompletedFallback = {}).apply { addInput(input) }
        }
        var searchResultsVisible = true

        setContent {
            androidx.compose.runtime.DisposableEffect(owner) {
                onDispose { owner.navigationEventDispatcher.dispose() }
            }
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner provides owner,
                LocalWorkspaceActive provides true
            ) {
                TomatoTheme(darkTheme = false, dynamicColor = false) {
                    val ws = manager.activeWorkspace
                    val hasDetail = ws?.hasOpenLocalDetail == true
                    val specialPanelHandlesDetailBack = ws?.kind == WorkspaceKind.SPECIAL_PANEL && hasDetail
                    org.nsh07.pomodoro.ui.PtiloPredictiveBackContainer(
                        enabled = manager.isWorkspaceFocused && !specialPanelHandlesDetailBack,
                        predictiveEnabled = true,
                        onBack = { manager.navigateBackInWorkspace() }
                    ) {
                        Box(Modifier.size(320.dp)) {
                            val selectedId = ws?.specialPanelWork?.id
                            org.nsh07.pomodoro.ui.PtiloPlatformBackHandler(
                                enabled = selectedId == null && searchResultsVisible,
                                onBack = { searchResultsVisible = false }
                            )
                            org.nsh07.pomodoro.ui.PtiloPredictiveBackContainer(
                                enabled = hasDetail,
                                predictiveEnabled = true,
                                onBack = { manager.navigateBackInWorkspace() }
                            ) {
                                Box(Modifier.size(320.dp))
                            }
                        }
                    }
                }
            }
        }

        // 1. 在搜索气泡中点进作品详情
        manager.openSpecialPanelWork(search.workspaceId, targetWork)
        waitForIdle()
        assertEquals(targetWork.id, manager.activeWorkspace?.specialPanelWork?.id)

        // 2. 第一次返回：只关闭作品详情，搜索气泡与搜索结果均保持打开
        input.backCompleted()
        waitForIdle()
        assertNull(manager.activeWorkspace?.specialPanelWork)
        assertFocused(manager, search.workspaceId)
        assertTrue(searchResultsVisible)

        // 3. 第二次返回：从搜索结果退回搜索看板，搜索气泡仍保持打开
        input.backCompleted()
        waitForIdle()
        assertFocused(manager, search.workspaceId)
        assertFalse(searchResultsVisible)

        // 4. 第三次返回：收起搜索气泡
        input.backCompleted()
        waitForIdle()
        assertFalse(manager.isWorkspaceFocused)
    }

    private fun work(id: Long) = IllustSummaryDto(
        id = id, title = "Work $id", authorId = 1, authorName = "Artist",
        width = 800, height = 1200, pageCount = 1, totalBookmarks = 0, totalViews = 0,
        isBookmarked = false, isAi = false, isR18 = false,
        tags = emptyList(), previewUrl = "", pageUrls = emptyList()
    )

    private fun assertFocused(manager: WorkspaceManager, workspaceId: String) {
        assertTrue(manager.isWorkspaceFocused)
        assertEquals(workspaceId, manager.selectedWorkspaceId)
        assertEquals(workspaceId, manager.activeWorkspace?.workspaceId)
    }

    private fun assertAtFeed(manager: WorkspaceManager) {
        assertFalse(manager.isWorkspaceFocused)
        assertNull(manager.selectedWorkspaceId)
        assertNull(manager.activeWorkspace)
        assertFalse(manager.overflowOpen)
        assertEquals(BubbleBarVisualState.COLLAPSED, manager.barState)
    }
}
