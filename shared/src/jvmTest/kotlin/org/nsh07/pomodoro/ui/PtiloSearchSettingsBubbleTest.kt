package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.workspace.LocalToggleWorkspaceFloating
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceWindowMode
import org.nsh07.pomodoro.ui.workspace.PtiloKeepAliveTabSlot
import org.nsh07.pomodoro.ui.workspace.PtiloSpecialPanelBubbleActions
import org.nsh07.pomodoro.ui.workspace.PtiloWorkspaceContextBottomBar
import org.nsh07.pomodoro.ui.workspace.PtiloWorkspaceFloatingStage
import org.nsh07.pomodoro.ui.workspace.SpecialPanelKind
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.nsh07.pomodoro.ui.workspace.WorkspaceWindowMode
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PtiloSearchSettingsBubbleTest {

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun popOutActionIsShownOutsideBubbleAndInvokesCallback() = runComposeUiTest {
        var popOuts = 0

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                PtiloSpecialPanelBubbleActions(onPopOutToBubble = { popOuts++ })
            }
        }

        onNodeWithTag("special_panel_pop_out_bubble").assertIsDisplayed().performClick()
        assertEquals(1, popOuts)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun minimizeAndCloseActionsAreShownInsideBubbleAndInvokeCallbacks() = runComposeUiTest {
        var minimizes = 0
        var closes = 0

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                PtiloSpecialPanelBubbleActions(
                    onPopOutToBubble = { error("Should not show pop-out inside bubble") },
                    onMinimizeBubble = { minimizes++ },
                    onCloseBubble = { closes++ }
                )
            }
        }

        onNodeWithTag("special_panel_minimize_bubble").assertIsDisplayed().performClick()
        onNodeWithTag("special_panel_close_bubble").assertIsDisplayed().performClick()
        assertEquals(1, minimizes)
        assertEquals(1, closes)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun keepAliveTabSlotPreservesOnlineSearchAndLocalRankingWithoutReload() = runComposeUiTest {
        var showRanking by mutableStateOf(false)
        var onlineLoads = 0
        var rankingLoads = 0
        var onlineDisposed = false
        var rankingDisposed = false

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                var rankingMounted by remember { mutableStateOf(showRanking) }
                if (showRanking && !rankingMounted) rankingMounted = true
                Box(Modifier.size(360.dp, 240.dp)) {
                    if (rankingMounted) {
                        PtiloKeepAliveTabSlot(visible = showRanking) {
                            var label by remember { mutableStateOf("ranking-init") }
                            LaunchedEffect(Unit) {
                                rankingLoads++
                                label = "ranking-ready"
                            }
                            DisposableEffect(Unit) { onDispose { rankingDisposed = true } }
                            Text(label)
                        }
                    }
                    PtiloKeepAliveTabSlot(visible = !showRanking) {
                        var label by remember { mutableStateOf("online-init") }
                        LaunchedEffect(Unit) {
                            onlineLoads++
                            label = "online-ready"
                        }
                        DisposableEffect(Unit) { onDispose { onlineDisposed = true } }
                        Text(label)
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithText("online-ready").assertIsDisplayed()
        assertEquals(1, onlineLoads)
        // Ranking tab stays unmounted until first visited.
        assertEquals(0, rankingLoads)

        // Switch to Local Ranking: mounts once without disposing Online Search.
        showRanking = true
        waitForIdle()
        onNodeWithText("ranking-ready").assertIsDisplayed()
        assertEquals(1, rankingLoads)
        assertFalse(onlineDisposed)

        // Switch back to Online Search: no reload and Ranking stays alive.
        showRanking = false
        waitForIdle()
        onNodeWithText("online-ready").assertIsDisplayed()
        assertEquals(1, onlineLoads)
        assertEquals(1, rankingLoads)
        assertFalse(rankingDisposed)
    }

    @Test
    fun workspaceWindowModeTransitionsAndSearchLocalRankingSeparation() {
        val manager = WorkspaceManager()
        val localRanking = manager.openSpecialPanel(SpecialPanelKind.LOCAL_RANKING)
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH)

        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
        assertTrue(manager.isWorkspaceFocused)

        // Switching to FLOATING keeps workspace focused while allowing strip + window coexistence.
        manager.toggleFloatingMode()
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)
        assertTrue(manager.isWorkspaceFocused)

        // Collapsing preserves preferred focus mode (FLOATING) on re-open.
        manager.collapseToFeed()
        assertEquals(WorkspaceWindowMode.COLLAPSED, manager.windowMode)
        assertFalse(manager.isWorkspaceFocused)

        manager.selectWorkspace(search.workspaceId)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)

        // Closing Search bubble leaves Local Ranking bubble intact and independent.
        manager.dismissWorkspace(search.workspaceId)
        assertNull(manager.workspaces.firstOrNull { it.workspaceId == search.workspaceId })
        assertNotNull(manager.workspaces.firstOrNull { it.workspaceId == localRanking.workspaceId })
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun floatingStageCoexistsWithBubbleStripAndContextBottomBarHidesChipInFloatingMode() = runComposeUiTest {
        val manager = WorkspaceManager().apply {
            openSpecialPanel(SpecialPanelKind.SEARCH)
            setWindowMode(WorkspaceWindowMode.FLOATING)
        }

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(
                    LocalWorkspaceWindowMode provides manager.windowMode,
                    LocalToggleWorkspaceFloating provides { manager.toggleFloatingMode() }
                ) {
                    PtiloWorkspaceFloatingStage(
                        manager = manager,
                        settings = PtiloSettings(),
                        isPhone = true
                    ) {
                        PtiloWorkspaceContextBottomBar(
                            onMinimize = { manager.collapseToFeed() },
                            onClose = {},
                            trailingBubbleSlot = { Text("bubble-chip-slot") }
                        )
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithTag("workspace_floating_stage").assertIsDisplayed()
        onNodeWithTag("workspace_floating_bubble_strip").assertIsDisplayed()
        onNodeWithTag("workspace_floating_window").assertIsDisplayed()
        onNodeWithTag("workspace_toggle_floating_mode").assertIsDisplayed()
        // In FLOATING mode the top strip already displays all bubbles, so bottom chip slot is hidden.
        onAllNodesWithTag("bubble-chip-slot").assertCountEquals(0)

        // Toggle back to FULLSCREEN: bottom chip slot becomes visible.
        onNodeWithTag("workspace_toggle_floating_mode").performClick()
        waitForIdle()
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
        onNodeWithText("bubble-chip-slot").assertIsDisplayed()
    }
}
