package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PtiloSecondaryMenuTriggerTest {

    @Test
    fun rightClickOnIconOnlyFeedLayoutSwitchOpensDensityPopoverWithoutTogglingLayout() = runComposeUiTest {
        var toggledCount = 0
        val settings = PtiloSettings()

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(
                    LocalPtiloUpdateFeedLayout provides { _, _ -> toggledCount++ },
                    LocalPtiloUpdateSettings provides {}
                ) {
                    Box(Modifier.size(360.dp, 240.dp)) {
                        PtiloFeedLayoutSwitch(
                            destination = FeedLayoutDestination.DISCOVER,
                            settings = settings,
                            showLabel = false
                        )
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithContentDescription("切换为信息流").performMouseInput {
            rightClick(center)
        }
        waitForIdle()

        assertEquals(0, toggledCount)
        onNodeWithText("形态与显示样式").assertExists()
    }

    @Test
    fun rightClickOnLabeledFeedLayoutSwitchOpensDensityPopoverWithoutTogglingLayout() = runComposeUiTest {
        var toggledCount = 0
        val settings = PtiloSettings()

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(
                    LocalPtiloUpdateFeedLayout provides { _, _ -> toggledCount++ },
                    LocalPtiloUpdateSettings provides {}
                ) {
                    Box(Modifier.size(360.dp, 240.dp)) {
                        PtiloFeedLayoutSwitch(
                            destination = FeedLayoutDestination.DISCOVER,
                            settings = settings,
                            showLabel = true
                        )
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithText("信息流").performMouseInput {
            rightClick(center)
        }
        waitForIdle()

        assertEquals(0, toggledCount)
        onNodeWithText("形态与显示样式").assertExists()
    }

    @Test
    fun rightClickOnSidebarToggleButtonOpensDockCustomizeWithoutTogglingExpand() = runComposeUiTest {
        var expandedToggled = false
        var customizeOpened = false
        var expandTip = ""

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                expandTip = LocalPtiloStrings.current.sidebarExpandTip
                Box(Modifier.size(240.dp, 120.dp)) {
                    SidebarToggleButton(
                        expanded = false,
                        onToggleExpand = { expandedToggled = true },
                        onOpenDockCustomize = { customizeOpened = true }
                    )
                }
            }
        }

        waitForIdle()
        onNodeWithContentDescription(expandTip).performMouseInput {
            rightClick(center)
        }
        waitForIdle()

        assertFalse(expandedToggled)
        assertTrue(customizeOpened)
    }

    @Test
    fun rightClickOnWorkspaceSwitcherAnchorOpensManagerDialog() = runComposeUiTest {
        val settings = PtiloSettings()

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.size(320.dp, 200.dp)) {
                    PtiloWorkspaceSwitcherAnchor(
                        settings = settings,
                        onUpdateSettings = {}
                    ) {
                        Text("Ptilo")
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithText("Ptilo").performMouseInput {
            rightClick(center)
        }
        waitForIdle()

        onNodeWithText("工作空间管理（Workspace）").assertExists()
    }
}
