package org.ptilo.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PtiloReaderTest {

    private val pages = listOf(
        ReaderPage("1", 0.8f, Unit),
        ReaderPage("2", 1.4f, Unit),
        ReaderPage("3", 0.9f, Unit),
    )

    @Test
    fun peekingPageIsFocusedBeforeOpening() = runComposeUiTest {
        val opened = mutableStateListOf<Int>()
        setContent {
            MaterialTheme {
                Box(Modifier.size(360.dp, 200.dp)) {
                    PtiloReader(
                        pages = pages,
                        onOpenPage = { opened += it },
                        image = { _, modifier -> Box(modifier) },
                    )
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
        assertTrue(opened.isEmpty(), "focusing a peeking page must not open the viewer")

        onNodeWithTag("media_carousel_page_1").performClick()
        waitForIdle()
        assertEquals(listOf(1), opened.toList())
    }

    @Test
    fun adaptiveGridRendersAllPagesAndOpensOnTap() = runComposeUiTest {
        val opened = mutableStateListOf<Int>()
        setContent {
            MaterialTheme {
                Box(Modifier.size(400.dp, 300.dp)) {
                    PtiloReader(
                        pages = pages,
                        onOpenPage = { opened += it },
                        image = { _, modifier -> Box(modifier) },
                        state = rememberReaderState(initialMode = ReaderMode.Adaptive),
                    )
                }
            }
        }

        onNodeWithTag("adaptive_page_0").assertIsDisplayed()
        onNodeWithTag("adaptive_page_1").assertIsDisplayed()
        onNodeWithTag("adaptive_page_2").assertIsDisplayed()

        onNodeWithTag("adaptive_page_1").performClick()
        waitForIdle()
        assertEquals(listOf(1), opened.toList())
    }

    @Test
    fun modeSwitchRebuildsThePresentation() = runComposeUiTest {
        val stateHolder = arrayOf<ReaderState?>(null)
        setContent {
            MaterialTheme {
                stateHolder[0] = rememberReaderState(initialMode = ReaderMode.Paged)
                Box(Modifier.size(400.dp, 300.dp)) {
                    PtiloReader(
                        pages = pages,
                        onOpenPage = {},
                        image = { _, modifier -> Box(modifier) },
                        state = stateHolder[0]!!,
                    )
                }
            }
        }

        onNodeWithTag("media_carousel_page_0").assertIsDisplayed()
        runOnIdle { stateHolder[0]!!.setMode(ReaderMode.Adaptive) }
        waitForIdle()
        onNodeWithTag("adaptive_page_0").assertIsDisplayed()
    }

    /*
     * Kototoro Engine mode test commented out for now.
    @Test
    fun engineModeRendersEngineManagedPages() = runComposeUiTest {
        val opened = mutableStateListOf<Int>()
        setContent {
            MaterialTheme {
                Box(Modifier.size(400.dp, 300.dp)) {
                    PtiloReader(
                        pages = pages,
                        onOpenPage = { opened += it },
                        image = { _, modifier -> Box(modifier) },
                        state = rememberReaderState(initialMode = ReaderMode.Engine),
                    )
                }
            }
        }

        onNodeWithTag("engine_page_0").assertIsDisplayed()
        onNodeWithTag("engine_page_0").performClick()
        waitForIdle()
        assertTrue(opened.isNotEmpty(), "tapping an engine page should open the fullscreen viewer")
    }
    */
}
