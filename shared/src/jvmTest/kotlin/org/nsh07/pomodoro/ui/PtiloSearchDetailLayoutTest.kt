package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.workspace.SpecialPanelKind
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.nsh07.pomodoro.ui.workspace.detailSettings
import org.ptilo.core.domain.ArtworkDetailSettings
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3ExpressiveApi::class)
class PtiloSearchDetailLayoutTest {
    @Test
    fun searchBubblesInheritLiveDefaultsUntilTheirOwnLayoutChanges() {
        val manager = WorkspaceManager()
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        val other = manager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = false)
        val default = ArtworkDetailSettings()
        val cases = listOf(
            default.copy(detailSidebarSide = DetailSidebarSide.LEFT) to PtiloDetailLayout.DOCKED_LEFT,
            default to PtiloDetailLayout.DOCKED_RIGHT,
            default.copy(detailSidebarSide = DetailSidebarSide.LEFT, detailSidebarPinned = false) to PtiloDetailLayout.FLOATING_LEFT,
            default.copy(detailSidebarPinned = false) to PtiloDetailLayout.FLOATING_RIGHT,
            default.copy(detailPresentationStyle = DetailPresentationStyle.FLOATING_CENTER) to PtiloDetailLayout.CENTER,
            default.copy(detailPresentationStyle = DetailPresentationStyle.DOME_SHEET, detailSidebarPinned = false) to PtiloDetailLayout.DOME,
        )
        cases.forEach { (settings, expected) ->
            assertEquals(expected, settings.resolveDetailLayout(isPhone = false))
            assertEquals(expected, search.detailSettings(settings).resolveDetailLayout(isPhone = false))
            assertEquals(PtiloDetailLayout.CENTER, search.detailSettings(settings).resolveDetailLayout(isPhone = true))
        }

        manager.updatePresentation(search.workspaceId, DetailPresentationStyle.DOME_SHEET, DetailSidebarSide.LEFT, false)
        manager.updateSidebarWidth(search.workspaceId, 580)
        val adjusted = manager.workspaces.single { it.workspaceId == search.workspaceId }
        val unchanged = manager.workspaces.single { it.workspaceId == other.workspaceId }
        val shared = default.copy(detailSidebarWidthDp = 420)
        val local = adjusted.detailSettings(shared)
        assertEquals(PtiloDetailLayout.DOME, local.resolveDetailLayout(isPhone = false))
        assertEquals(PtiloDetailLayout.CENTER, local.resolveDetailLayout(isPhone = true))
        assertEquals(580, local.detailSidebarWidthDp)
        assertEquals(shared, unchanged.detailSettings(shared))
    }

    @Test
    fun fixedLeftAndRightPanelsLeaveSearchResultsVisibleAndClickable() = runComposeUiTest {
        val settings = mutableStateOf(ArtworkDetailSettings(detailSidebarSide = DetailSidebarSide.LEFT))
        var selectedResults = 0
        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                val current = settings.value
                Box(Modifier.size(640.dp, 440.dp).testTag("search-host")) {
                    PtiloDockedDetailRow(
                        layout = current.resolveDetailLayout(isPhone = false),
                        motion = motionScheme,
                        detail = {
                            Box(Modifier.ptiloDetailPaneSize(current.detailPresentationStyle, current.detailSidebarWidthDp.dp)) {
                                Box(Modifier.fillMaxSize().testTag("detail"))
                            }
                        },
                    ) { modifier ->
                        Box(modifier.testTag("results").clickable { selectedResults++ }) {
                            Text("搜索结果")
                        }
                    }
                }
            }
        }

        val detail = onNodeWithTag("detail").assertIsDisplayed().getBoundsInRoot()
        val results = onNodeWithTag("results").assertIsDisplayed().getBoundsInRoot()
        assertEquals(360.dp, detail.right - detail.left)
        assertEquals(detail.right, results.left)
        onNodeWithTag("results").performTouchInput { click() }

        runOnIdle { settings.value = settings.value.copy(detailSidebarSide = DetailSidebarSide.RIGHT, detailSidebarWidthDp = 820) }
        val rightDetail = onNodeWithTag("detail").assertIsDisplayed().getBoundsInRoot()
        val leftResults = onNodeWithTag("results").assertIsDisplayed().getBoundsInRoot()
        assertEquals(leftResults.right, rightDetail.left)
        assertEquals(onNodeWithTag("search-host").getBoundsInRoot().right, rightDetail.right)
        assertTrue(leftResults.right - leftResults.left >= 160.dp, "Even the widest setting must leave room for results")
        onNodeWithTag("results").performTouchInput { click() }
        runOnIdle { assertEquals(2, selectedResults) }
    }
}
