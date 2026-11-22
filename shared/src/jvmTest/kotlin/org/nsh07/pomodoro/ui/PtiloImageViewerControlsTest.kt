package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PtiloImageViewerControlsTest {
    @Test
    fun pageNavigationDisablesEndsAndUsesOneArrowDirectionPerAction() = runComposeUiTest {
        val page = mutableIntStateOf(0)
        var previous = 0
        var next = 0
        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.size(360.dp, 80.dp)) {
                    ViewerPageNavigation(
                        pageIndex = page.intValue,
                        pageCount = 3,
                        onPrevious = { previous++ },
                        onNext = { next++ }
                    )
                }
            }
        }

        onNodeWithTag("viewer_prev_page").assertIsNotEnabled()
        onNodeWithTag("viewer_next_page").assertIsEnabled()
        onNodeWithTag("viewer_page_label").assertIsDisplayed()
        onNodeWithTag("viewer_next_page").performClick()
        assertEquals(1, next)
        assertEquals(0, previous)

        page.intValue = 2
        waitForIdle()
        onNodeWithTag("viewer_prev_page").assertIsEnabled()
        onNodeWithTag("viewer_next_page").assertIsNotEnabled()
        onNodeWithTag("viewer_prev_page").performClick()
        assertEquals(1, previous)
        assertEquals(1, next)
    }
}
