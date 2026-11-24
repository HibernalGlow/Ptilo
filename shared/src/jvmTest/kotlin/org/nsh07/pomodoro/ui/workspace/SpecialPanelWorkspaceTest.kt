package org.nsh07.pomodoro.ui.workspace

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpecialPanelWorkspaceTest {

    private fun work(id: Long) = IllustSummaryDto(
        id = id,
        title = "Work $id",
        authorId = 1L,
        authorName = "Artist",
        width = 800,
        height = 1200,
        pageCount = 1,
        totalBookmarks = 0,
        totalViews = 0,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = emptyList(),
        previewUrl = "",
        pageUrls = emptyList()
    )

    @Test
    fun singleInstanceReuseForSearchPanel() {
        val manager = WorkspaceManager()
        val first = manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = true)

        assertEquals(WorkspaceKind.SPECIAL_PANEL, first.kind)
        assertEquals(SpecialPanelKind.SEARCH, first.specialPanelKind)
        assertEquals("搜索", first.displayTitle)
        assertTrue(manager.isWorkspaceFocused)
        assertEquals(first.workspaceId, manager.selectedWorkspaceId)
        assertEquals(1, manager.workspaces.size)

        // Opening search again should reuse existing instance without creating duplicate
        val second = manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = true)
        assertEquals(first.workspaceId, second.workspaceId)
        assertEquals(1, manager.workspaces.size)
        assertEquals(first.workspaceId, manager.selectedWorkspaceId)
    }

    @Test
    fun novelReplacesIllustrationLocallyAndBackClosesOnlyTheDetail() {
        val manager = WorkspaceManager()
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        val novel = NovelSummaryDto(1L, "Sample novel", 2L, "Author", 900, 0, false, tags = emptyList())
        manager.openSpecialPanelWork(search.workspaceId, work(101L))
        manager.openSpecialPanelNovel(search.workspaceId, novel)
        assertNull(manager.activeWorkspace?.specialPanelWork)
        assertEquals(novel, manager.activeWorkspace?.specialPanelNovel)
        assertTrue(manager.activeWorkspace?.hasOpenLocalDetail == true)

        manager.navigateBackInWorkspace()
        assertEquals(search.workspaceId, manager.activeWorkspace?.workspaceId)
        assertNull(manager.activeWorkspace?.specialPanelNovel)
        assertFalse(manager.activeWorkspace?.hasOpenLocalDetail == true)
    }

    @Test
    fun singleInstanceReuseForSettingsPanel() {
        val manager = WorkspaceManager()
        val first = manager.openSpecialPanel(SpecialPanelKind.SETTINGS, singleInstance = true)

        assertEquals(WorkspaceKind.SPECIAL_PANEL, first.kind)
        assertEquals(SpecialPanelKind.SETTINGS, first.specialPanelKind)
        assertEquals("设置", first.displayTitle)
        assertTrue(manager.isWorkspaceFocused)
        assertEquals(first.workspaceId, manager.selectedWorkspaceId)
        assertEquals(1, manager.workspaces.size)

        val second = manager.openSpecialPanel(SpecialPanelKind.SETTINGS, singleInstance = true)
        assertEquals(first.workspaceId, second.workspaceId)
        assertEquals(1, manager.workspaces.size)
    }

    @Test
    fun backNavigationInSearchPanelClosesLocalDetailBeforeCollapsingToFeed() {
        val manager = WorkspaceManager()
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        val dummyWork = work(101L)

        manager.openSpecialPanelWork(search.workspaceId, dummyWork)

        val active = manager.activeWorkspace
        assertTrue(active != null && active.hasOpenLocalDetail)
        assertEquals(101L, active?.specialPanelWork?.id)

        // First back: closes the local work detail, stays in the search bubble
        manager.navigateBackInWorkspace()
        assertTrue(manager.isWorkspaceFocused)
        assertEquals(search.workspaceId, manager.selectedWorkspaceId)
        assertFalse(manager.activeWorkspace?.hasOpenLocalDetail == true)
        assertNull(manager.activeWorkspace?.specialPanelWork)

        // Second back: collapses to feed
        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
        assertEquals(search.workspaceId, manager.selectedWorkspaceId)
        // Workspace remains preserved in list
        assertEquals(1, manager.workspaces.size)
    }

    @Test
    fun backNavigationInSettingsPanelCollapsesDirectlyToFeed() {
        val manager = WorkspaceManager()
        val settings = manager.openSpecialPanel(SpecialPanelKind.SETTINGS)

        assertFalse(settings.hasOpenLocalDetail)

        // Back collapses directly to feed without extra intermediate detail steps
        manager.navigateBackInWorkspace()
        assertFalse(manager.isWorkspaceFocused)
        assertEquals(settings.workspaceId, manager.selectedWorkspaceId)
        assertEquals(1, manager.workspaces.size)
    }

    @Test
    fun dismissalRemovesSpecialPanelWorkspace() {
        val manager = WorkspaceManager()
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        val settings = manager.openSpecialPanel(SpecialPanelKind.SETTINGS)

        assertEquals(2, manager.workspaces.size)
        assertEquals(settings.workspaceId, manager.selectedWorkspaceId)

        manager.dismissWorkspace(search.workspaceId)
        assertEquals(1, manager.workspaces.size)
        assertFalse(manager.workspaces.any { it.specialPanelKind == SpecialPanelKind.SEARCH })
        assertTrue(manager.workspaces.any { it.specialPanelKind == SpecialPanelKind.SETTINGS })

        manager.dismissWorkspace(settings.workspaceId)
        assertTrue(manager.workspaces.isEmpty())
        assertFalse(manager.isWorkspaceFocused)
        assertNull(manager.selectedWorkspaceId)
    }

    @Test
    fun openingExistingSpecialPanelWithoutFocusWakesItWithoutStealingFocus() {
        val manager = WorkspaceManager()
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        manager.collapseToFeed()
        assertFalse(manager.isWorkspaceFocused)

        val reopened = manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = true, focus = false)
        assertEquals(search.workspaceId, reopened.workspaceId)
        assertFalse(manager.isWorkspaceFocused)
        assertFalse(manager.workspaces.first { it.workspaceId == search.workspaceId }.dormant)

        // Focus = true selects and focuses it
        manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = true, focus = true)
        assertTrue(manager.isWorkspaceFocused)
        assertEquals(search.workspaceId, manager.selectedWorkspaceId)
    }

    @Test
    fun openingSearchPanelAndClearingWorkDetailAvoidsDetailCoveringNewSearch() {
        val manager = WorkspaceManager()
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = true)
        val dummyWork = work(101L)
        manager.openSpecialPanelWork(search.workspaceId, dummyWork)

        assertTrue(manager.activeWorkspace?.hasOpenLocalDetail == true)
        assertEquals(101L, manager.activeWorkspace?.specialPanelWork?.id)

        // When tag search opens search bubble, closing local work ensures search content is visible
        val reopened = manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = true)
        manager.closeSpecialPanelWork(reopened.workspaceId)

        assertTrue(manager.isWorkspaceFocused)
        assertFalse(manager.activeWorkspace?.hasOpenLocalDetail == true)
        assertNull(manager.activeWorkspace?.specialPanelWork)
    }

    @Test
    fun collapsedBubbleRestoresFloatingModeWhenReopened() {
        val manager = WorkspaceManager()
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.activeWorkspace?.preferredWindowMode)

        manager.setWindowMode(WorkspaceWindowMode.FLOATING)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.activeWorkspace?.preferredWindowMode)

        // Collapsing to feed enters COLLAPSED mode without losing preferredWindowMode
        manager.collapseToFeed()
        assertEquals(WorkspaceWindowMode.COLLAPSED, manager.windowMode)
        assertFalse(manager.isWorkspaceFocused)
        assertEquals(
            WorkspaceWindowMode.FLOATING,
            manager.workspaces.first { it.workspaceId == search.workspaceId }.preferredWindowMode
        )

        // Clicking / selecting the bubble restores FLOATING mode rather than defaulting to FULLSCREEN
        manager.selectWorkspace(search.workspaceId)
        assertTrue(manager.isWorkspaceFocused)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.activeWorkspace?.preferredWindowMode)
    }

    @Test
    fun multiBubbleIndependentWindowModesArePreserved() {
        val manager = WorkspaceManager()
        val bubbleA = manager.openSpecialPanel(
            SpecialPanelKind.SEARCH,
            singleInstance = false,
            initialWindowMode = WorkspaceWindowMode.FLOATING
        )
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)
        assertEquals(WorkspaceWindowMode.FLOATING, bubbleA.preferredWindowMode)

        val bubbleB = manager.openSpecialPanel(
            SpecialPanelKind.SETTINGS,
            singleInstance = false,
            initialWindowMode = WorkspaceWindowMode.FULLSCREEN
        )
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, bubbleB.preferredWindowMode)

        // Switching back to bubble A restores FLOATING
        manager.selectWorkspace(bubbleA.workspaceId)
        assertEquals(bubbleA.workspaceId, manager.selectedWorkspaceId)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)

        // Switching back to bubble B restores FULLSCREEN
        manager.selectWorkspace(bubbleB.workspaceId)
        assertEquals(bubbleB.workspaceId, manager.selectedWorkspaceId)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)

        // Collapse to feed: both retain their own preferred mode
        manager.collapseToFeed()
        assertEquals(WorkspaceWindowMode.COLLAPSED, manager.windowMode)

        manager.selectWorkspace(bubbleA.workspaceId)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)

        manager.selectWorkspace(bubbleB.workspaceId)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
    }

    @Test
    fun toggleFloatingModeUpdatesPreferredWindowMode() {
        val manager = WorkspaceManager()
        val artist = manager.openArtist(1001L, "Artist One")
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.activeWorkspace?.preferredWindowMode)

        // Toggle to floating
        manager.toggleFloatingMode()
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.activeWorkspace?.preferredWindowMode)

        // Collapse and re-select verifies floating restored
        manager.collapseToFeed()
        manager.selectWorkspace(artist.workspaceId)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)

        // Toggle back to fullscreen
        manager.toggleFloatingMode()
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.activeWorkspace?.preferredWindowMode)

        manager.collapseToFeed()
        manager.selectWorkspace(artist.workspaceId)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
    }

    @Test
    fun openNovelAndArtistSupportInitialWindowMode() {
        val manager = WorkspaceManager()
        val novel = manager.openNovel(
            novelId = 501L,
            novelTitle = "Test Novel",
            initialWindowMode = WorkspaceWindowMode.FLOATING
        )
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)
        assertEquals(WorkspaceWindowMode.FLOATING, novel.preferredWindowMode)

        val artist = manager.openArtist(
            artistId = 2002L,
            artistName = "Artist Two",
            initialWindowMode = WorkspaceWindowMode.FULLSCREEN
        )
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, artist.preferredWindowMode)

        // Switching back to novel restores FLOATING
        manager.selectWorkspace(novel.workspaceId)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)
    }
}
