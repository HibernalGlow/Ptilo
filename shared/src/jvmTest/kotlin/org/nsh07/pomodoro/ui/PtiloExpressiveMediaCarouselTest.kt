package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PtiloExpressiveMediaCarouselTest {
    @Test
    fun adjacentPageIsFocusedBeforeTheViewerOpens() = runComposeUiTest {
        val opened = mutableStateListOf<Int>()
        val focused = mutableStateListOf<Int>()
        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.size(360.dp, 200.dp)) {
                    ExpressiveMediaCarousel(
                        urls = listOf("first", "second", "third"),
                        onOpen = { opened += it },
                        onCurrentPageChange = { focused += it }
                    ) { _, modifier -> Box(modifier) }
                }
            }
        }

        // In M3E Centered Hero Carousel, the peeking page is masked into a capsule.
        // Tap within its visible masked capsule (around x = 130f).
        onNodeWithTag("media_carousel_page_1").performTouchInput {
            down(Offset(x = 130f, y = height / 2f))
            up()
        }
        waitForIdle()
        assertTrue(opened.isEmpty(), "Focusing a neighbour must not open the viewer")
        assertEquals(1, focused.lastOrNull())

        onNodeWithTag("media_carousel_page_1").performClick()
        waitForIdle()
        assertEquals(listOf(1), opened.toList())
    }

    @Test
    fun rightPeekFromMiddlePageAlsoNeedsTwoTaps() = runComposeUiTest {
        val opened = mutableStateListOf<Int>()
        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.size(360.dp, 200.dp)) {
                    ExpressiveMediaCarousel(
                        urls = listOf("first", "second", "third"),
                        initialPage = 1,
                        onOpen = { opened += it }
                    ) { _, modifier -> Box(modifier) }
                }
            }
        }

        // In M3E Centered Hero Carousel, the peeking page is masked into a capsule.
        // Tap within its visible masked capsule (around x = 130f).
        onNodeWithTag("media_carousel_page_2").performTouchInput {
            down(Offset(x = 130f, y = height / 2f))
            up()
        }
        waitForIdle()
        assertTrue(opened.isEmpty(), "Right peek must focus without opening the viewer")

        onNodeWithTag("media_carousel_page_2").performClick()
        waitForIdle()
        assertEquals(listOf(2), opened.toList())
    }
}
