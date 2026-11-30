package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.workspace.BubbleBarVisualState
import org.nsh07.pomodoro.ui.workspace.SpecialPanelKind
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PtiloStructuralNavigationTest {

    private fun sampleIllust(id: Long = 101L) = IllustSummaryDto(
        id = id,
        title = "作品 $id",
        authorId = 1L,
        authorName = "画师",
        previewUrl = "https://example.com/p.jpg",
        width = 1000,
        height = 1000,
        pageCount = 1,
        totalBookmarks = 0,
        totalViews = 0,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = emptyList()
    )

    @Test
    fun readerHasHighestBackPriority() {
        var readerClosed = false
        var viewerClosed = false
        var workspaceBackCalled = false
        val manager = WorkspaceManager()
        manager.openSpecialPanel(SpecialPanelKind.SEARCH)

        val action = resolveStructuralBackAction(
            hasReader = true,
            onCloseReader = { readerClosed = true },
            hasViewer = true,
            onCloseViewer = { viewerClosed = true },
            isWorkspaceFocused = manager.isWorkspaceFocused,
            workspaceManager = manager,
            isBubbleBarExpanded = false,
            onCollapseBubbleBar = {},
            hasModalDetail = true,
            onCloseModalDetail = {},
            hasActiveModalDialog = false,
            onCloseActiveModalDialog = {},
            isInMeSub = false,
            onPopMeSub = {},
            isInQuickTopBarPage = false,
            hasNestedSubPage = false,
            onPopQuickTopBarPage = {},
            confirmExitEnabled = false,
            onRequestExitConfirm = {}
        )

        assertNotNull(action)
        action.invoke()
        assertTrue(readerClosed)
        assertFalse(viewerClosed)
        assertFalse(workspaceBackCalled)
    }

    @Test
    fun viewerHasPriorityOverWorkspaceAndModalDetail() {
        var viewerClosed = false
        var modalDetailClosed = false
        val manager = WorkspaceManager()
        manager.openSpecialPanel(SpecialPanelKind.SEARCH)

        val action = resolveStructuralBackAction(
            hasReader = false,
            onCloseReader = {},
            hasViewer = true,
            onCloseViewer = { viewerClosed = true },
            isWorkspaceFocused = manager.isWorkspaceFocused,
            workspaceManager = manager,
            isBubbleBarExpanded = false,
            onCollapseBubbleBar = {},
            hasModalDetail = true,
            onCloseModalDetail = { modalDetailClosed = true },
            hasActiveModalDialog = false,
            onCloseActiveModalDialog = {},
            isInMeSub = false,
            onPopMeSub = {},
            isInQuickTopBarPage = false,
            hasNestedSubPage = false,
            onPopQuickTopBarPage = {},
            confirmExitEnabled = false,
            onRequestExitConfirm = {}
        )

        assertNotNull(action)
        action.invoke()
        assertTrue(viewerClosed)
        assertFalse(modalDetailClosed)
    }

    @Test
    fun focusedWorkspaceBubbleReturnsInsideWorkspaceFirst() {
        val manager = WorkspaceManager()
        val panel = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        manager.openSpecialPanelWork(panel.workspaceId, sampleIllust(201L))
        assertTrue(manager.isWorkspaceFocused)
        assertEquals(201L, manager.activeWorkspace?.specialPanelWork?.id)

        var modalDetailClosed = false
        val action = resolveStructuralBackAction(
            hasReader = false,
            onCloseReader = {},
            hasViewer = false,
            onCloseViewer = {},
            isWorkspaceFocused = manager.isWorkspaceFocused,
            workspaceManager = manager,
            isBubbleBarExpanded = false,
            onCollapseBubbleBar = {},
            hasModalDetail = true,
            onCloseModalDetail = { modalDetailClosed = true },
            hasActiveModalDialog = false,
            onCloseActiveModalDialog = {},
            isInMeSub = false,
            onPopMeSub = {},
            isInQuickTopBarPage = false,
            hasNestedSubPage = false,
            onPopQuickTopBarPage = {},
            confirmExitEnabled = false,
            onRequestExitConfirm = {}
        )

        assertNotNull(action)
        action.invoke()
        // 第一次返回：关闭气泡内部的详情，不离开气泡，也不关闭底层模态详情
        assertFalse(modalDetailClosed)
        assertTrue(manager.isWorkspaceFocused)
        assertNull(manager.activeWorkspace?.specialPanelWork)

        // 第二次返回：无气泡内详情，收起气泡到气泡坞
        action.invoke()
        assertFalse(manager.isWorkspaceFocused)
    }

    @Test
    fun modalDetailReturnsWhenNoActiveForegroundWorkspace() {
        val manager = WorkspaceManager()
        val panel = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        manager.collapseToFeed()
        assertFalse(manager.isWorkspaceFocused)

        var modalDetailClosed = false
        val action = resolveStructuralBackAction(
            hasReader = false,
            onCloseReader = {},
            hasViewer = false,
            onCloseViewer = {},
            isWorkspaceFocused = manager.isWorkspaceFocused,
            workspaceManager = manager,
            isBubbleBarExpanded = false,
            onCollapseBubbleBar = {},
            hasModalDetail = true,
            onCloseModalDetail = { modalDetailClosed = true },
            hasActiveModalDialog = false,
            onCloseActiveModalDialog = {},
            isInMeSub = false,
            onPopMeSub = {},
            isInQuickTopBarPage = false,
            hasNestedSubPage = false,
            onPopQuickTopBarPage = {},
            confirmExitEnabled = false,
            onRequestExitConfirm = {}
        )

        assertNotNull(action)
        action.invoke()
        assertTrue(modalDetailClosed)
    }

    @Test
    fun modalOverlaysStateDismissesInReverseOrder() {
        var seriesDismissed = false
        var profileDismissed = false
        val state = PtiloModalOverlaysState(
            authDialog = false,
            dismissAuthDialog = {},
            personalProfile = true,
            dismissPersonalProfile = { profileDismissed = true },
            followingUsers = false,
            dismissFollowingUsers = {},
            cardCustomize = false,
            dismissCardCustomize = {},
            dockCustomize = false,
            dismissDockCustomize = {},
            seriesTarget = 1L to "系列",
            dismissSeriesTarget = { seriesDismissed = true },
            artistTarget = null,
            dismissArtistTarget = {}
        )

        assertTrue(state.hasActiveDialog)
        // 系列弹窗更靠前，先被关闭
        assertTrue(state.dismissTopmost())
        assertTrue(seriesDismissed)
        assertFalse(profileDismissed)
    }

    @Test
    fun topBarBackButtonVisibilityAlignsWithActiveStates() {
        // 根 Tab 空闲态：不展示返回按钮
        assertFalse(
            shouldShowTopBarBackButton(
                isInMeSub = false,
                isInQuickTopBarPage = false,
                isWorkspaceFocused = false,
                hasModalDetail = false,
                hasViewer = false,
                hasActiveModalDialog = false
            )
        )

        // 在临时搜索页：展示
        assertTrue(
            shouldShowTopBarBackButton(
                isInMeSub = false,
                isInQuickTopBarPage = true,
                isWorkspaceFocused = false,
                hasModalDetail = false,
                hasViewer = false,
                hasActiveModalDialog = false
            )
        )

        // 打开了模态详情页：展示
        assertTrue(
            shouldShowTopBarBackButton(
                isInMeSub = false,
                isInQuickTopBarPage = false,
                isWorkspaceFocused = false,
                hasModalDetail = true,
                hasViewer = false,
                hasActiveModalDialog = false
            )
        )

        // 前台打开了气泡：展示
        assertTrue(
            shouldShowTopBarBackButton(
                isInMeSub = false,
                isInQuickTopBarPage = false,
                isWorkspaceFocused = true,
                hasModalDetail = false,
                hasViewer = false,
                hasActiveModalDialog = false
            )
        )
    }

    @Test
    fun topBarSubPageTitleResolvesAppropriately() {
        val strings = ptiloStringsFor("zh")
        val titleForWorkspace = resolveTopBarSubPageTitle(
            strings = strings,
            activeTab = PtiloTab.DISCOVER,
            meSubDest = MeSubDestination.ROOT,
            isInMeSub = false,
            isInQuickTopBarPage = false,
            isWorkspaceFocused = true,
            activeWorkspaceName = "测试画师",
            hasModalDetail = false
        )
        assertEquals("测试画师", titleForWorkspace)

        val titleForDetail = resolveTopBarSubPageTitle(
            strings = strings,
            activeTab = PtiloTab.DISCOVER,
            meSubDest = MeSubDestination.ROOT,
            isInMeSub = false,
            isInQuickTopBarPage = false,
            isWorkspaceFocused = false,
            activeWorkspaceName = null,
            hasModalDetail = true
        )
        assertEquals("作品详情", titleForDetail)
    }

    @Test
    fun quickReviewTopBarTabIsRecognizedForBackNavigation() {
        val visibleTabs = listOf(PtiloTab.RECOMMEND, PtiloTab.DISCOVER, PtiloTab.LIBRARY, PtiloTab.ME)
        assertTrue(isQuickTopBarTab(PtiloTab.QUICK_REVIEW, visibleTabs))
        assertFalse(isQuickTopBarTab(PtiloTab.QUICK_REVIEW, visibleTabs + PtiloTab.QUICK_REVIEW))

        var popped = false
        val navState = resolvePtiloTopBarNavigationState(
            strings = ptiloStringsFor("zh"),
            activeTab = PtiloTab.QUICK_REVIEW,
            visibleTabs = visibleTabs,
            meSubDest = MeSubDestination.ROOT,
            quickBackTab = PtiloTab.DISCOVER,
            settings = PtiloSettings(),
            settingsHasSubPage = false,
            workspaceManager = WorkspaceManager(),
            hasReader = false,
            onCloseReader = {},
            hasViewer = false,
            onCloseViewer = {},
            showIllustDetail = false,
            selectedNovel = null,
            onClearSelectedIllust = {},
            onClearSelectedNovel = {},
            modalOverlays = PtiloModalOverlaysState(
                authDialog = false, dismissAuthDialog = {},
                personalProfile = false, dismissPersonalProfile = {},
                followingUsers = false, dismissFollowingUsers = {},
                cardCustomize = false, dismissCardCustomize = {},
                dockCustomize = false, dismissDockCustomize = {},
                seriesTarget = null, dismissSeriesTarget = {},
                artistTarget = null, dismissArtistTarget = {}
            ),
            topBarToolsExpanded = false,
            onCollapseTopBarTools = {},
            onRequestExitConfirm = {},
            onPopMeSub = {},
            onPopQuickTopBarPage = { popped = true }
        )

        assertTrue(navState.showBackButton)
        assertEquals("回顾", navState.subPageTitle)
        assertFalse(navState.hasHigherPriorityOverlay)
        navState.onBack()
        assertTrue(popped)
    }

    @Test
    fun modalDialogAndExpandedBubbleBarTakePriorityOverFocusedWorkspace() {
        val manager = WorkspaceManager()
        manager.openSpecialPanel(SpecialPanelKind.QUICK_REVIEW)
        var dialogClosed = false
        var bubbleBarCollapsed = false

        val dialogAction = resolveStructuralBackAction(
            hasReader = false, onCloseReader = {},
            hasViewer = false, onCloseViewer = {},
            isWorkspaceFocused = manager.isWorkspaceFocused, workspaceManager = manager,
            isBubbleBarExpanded = true, onCollapseBubbleBar = { bubbleBarCollapsed = true },
            hasModalDetail = false, onCloseModalDetail = {},
            hasActiveModalDialog = true, onCloseActiveModalDialog = { dialogClosed = true },
            isInMeSub = false, onPopMeSub = {},
            isInQuickTopBarPage = false, hasNestedSubPage = false, onPopQuickTopBarPage = {},
            confirmExitEnabled = false, onRequestExitConfirm = {}
        )
        assertNotNull(dialogAction)
        dialogAction.invoke()
        assertTrue(dialogClosed)
        assertFalse(bubbleBarCollapsed)
        assertTrue(manager.isWorkspaceFocused)

        val bubbleAction = resolveStructuralBackAction(
            hasReader = false, onCloseReader = {},
            hasViewer = false, onCloseViewer = {},
            isWorkspaceFocused = manager.isWorkspaceFocused, workspaceManager = manager,
            isBubbleBarExpanded = true, onCollapseBubbleBar = { bubbleBarCollapsed = true },
            hasModalDetail = false, onCloseModalDetail = {},
            hasActiveModalDialog = false, onCloseActiveModalDialog = {},
            isInMeSub = false, onPopMeSub = {},
            isInQuickTopBarPage = false, hasNestedSubPage = false, onPopQuickTopBarPage = {},
            confirmExitEnabled = false, onRequestExitConfirm = {}
        )
        assertNotNull(bubbleAction)
        bubbleAction.invoke()
        assertTrue(bubbleBarCollapsed)
        assertTrue(manager.isWorkspaceFocused)
    }

    @Test
    fun previewTileSizeDefaultsToAutoAndRespectsManualSize() {
        val defaultSettings = PtiloSettings()
        assertEquals(org.ptilo.core.domain.DetailPreviewTileSizeMode.AUTO, defaultSettings.artworkDetail.previewTileSizeMode)
        assertNull(resolveManualPreviewTileSizeDp(defaultSettings))

        val manual = defaultSettings.copy(
            artworkDetail = org.ptilo.core.domain.ArtworkDetailSettings(
                previewTileSizeMode = org.ptilo.core.domain.DetailPreviewTileSizeMode.MANUAL,
                previewTileSizeDp = 136
            )
        )
        assertEquals(136f, resolveManualPreviewTileSizeDp(manual))

        val manualRelated = inspectorRelatedTiles(widthDp = 420f, heightDp = 240f, itemCount = 8, expanded = true, manualTileSizeDp = 136f)
        assertEquals(136f, manualRelated.sizeDp)
        assertEquals(3, manualRelated.columns)

        val autoArtistWide = artistWorksTilePlan(widthDp = 560f, gridMode = false, manualTileSizeDp = null)
        val autoArtistNarrow = artistWorksTilePlan(widthDp = 300f, gridMode = false, manualTileSizeDp = null)
        assertTrue(autoArtistWide.sizeDp > autoArtistNarrow.sizeDp)

        val manualArtistGrid = artistWorksTilePlan(widthDp = 360f, gridMode = true, manualTileSizeDp = 120f)
        assertEquals(120f, manualArtistGrid.sizeDp)
        assertEquals(2, manualArtistGrid.columns)
    }

    @Test
    fun detailSelectionStatePopsRelatedHistoryBeforeClosing() {
        val state = PtiloDetailSelectionState()
        val first = sampleIllust(101L)
        val second = sampleIllust(102L)
        val third = sampleIllust(103L)

        state.openIllust(first)
        state.pushRelatedIllust(second)
        state.pushRelatedIllust(third)
        state.updateCurrentIllust(third.copy(isBookmarked = true))

        assertTrue(state.navigateBack())
        assertEquals(second.id, state.selectedIllust?.id)

        assertTrue(state.navigateBack())
        assertEquals(first.id, state.selectedIllust?.id)

        assertTrue(state.navigateBack())
        assertNull(state.selectedIllust)
    }
}
