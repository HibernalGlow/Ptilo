package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.ArtworkDetailSettings
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3ExpressiveApi::class)
class PtiloSafeStaggeredGridTest {

    @Test
    fun laneCountCalculationHandlesEdgeWidths() {
        assertEquals(1, resolveAdaptiveStaggeredLaneCount(0.dp, 200.dp, 12.dp))
        assertEquals(1, resolveAdaptiveStaggeredLaneCount(180.dp, 200.dp, 12.dp))
        assertEquals(2, resolveAdaptiveStaggeredLaneCount(412.dp, 200.dp, 12.dp))
        assertEquals(3, resolveAdaptiveStaggeredLaneCount(624.dp, 200.dp, 12.dp))
        assertEquals(5, resolveAdaptiveStaggeredLaneCount(1048.dp, 200.dp, 12.dp))
    }

    @Test
    fun switchingDockedSidebarToFloatingCenterInsideSharedTransitionDoesNotCrash() = runComposeUiTest {
        val settings = mutableStateOf(
            ArtworkDetailSettings(
                detailPresentationStyle = DetailPresentationStyle.SIDE_PANEL,
                detailSidebarSide = DetailSidebarSide.RIGHT,
                detailSidebarPinned = true,
                detailSidebarWidthDp = 420
            )
        )
        val items = (1..60).toList()

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                val current = settings.value
                val layout = current.resolveDetailLayout(isPhone = false)
                PtiloSharedTransitionHost {
                    Box(Modifier.size(960.dp, 720.dp)) {
                        PtiloDockedDetailRow(
                            layout = layout,
                            motion = motionScheme,
                            detail = {
                                Box(Modifier.ptiloDetailPaneSize(DetailPresentationStyle.SIDE_PANEL, current.detailSidebarWidthDp.dp)) {
                                    DetailStyleSwitcher(
                                        presentationStyle = current.detailPresentationStyle,
                                        sidebarSide = current.detailSidebarSide,
                                        onChangeStyle = { style, side ->
                                            settings.value = settings.value.copy(
                                                detailPresentationStyle = style,
                                                detailSidebarSide = side
                                            )
                                        }
                                    )
                                }
                            }
                        ) { modifier ->
                            val state = rememberPtiloSafeStaggeredGridState()
                            PtiloSafeLazyVerticalStaggeredGrid(
                                minCellWidth = 200.dp,
                                state = state,
                                horizontalSpacing = 12.dp,
                                verticalItemSpacing = 12.dp,
                                modifier = modifier.testTag("grid")
                            ) {
                                item(span = StaggeredGridItemSpan.FullLine) {
                                    Box(Modifier.fillMaxWidth().height(180.dp)) { Text("今日排行榜") }
                                }
                                itemsIndexed(items, key = { _, id -> id }) { _, id ->
                                    Box(
                                        Modifier
                                            .animateItem()
                                            .fillMaxWidth()
                                            .height((160 + (id % 4) * 40).dp)
                                    ) {
                                        Text("Item $id")
                                    }
                                }
                                item(span = StaggeredGridItemSpan.FullLine) {
                                    Box(Modifier.fillMaxWidth().height(64.dp)) { Text("加载更多") }
                                }
                            }
                        }
                        PtiloDetailOverlays(
                            layout = layout,
                            isPhone = false,
                            motion = motionScheme,
                            onClose = {}
                        ) { _, _, _ ->
                            Box(Modifier.fillMaxSize()) { Text("Center Detail") }
                        }
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithContentDescription("详情面板布局：右侧栏").performClick()
        waitForIdle()
        onNodeWithText("悬浮居中").performClick()
        mainClock.advanceTimeBy(1000)
        waitForIdle()

        assertEquals(DetailPresentationStyle.FLOATING_CENTER, settings.value.detailPresentationStyle)
    }

    @Test
    fun repeatedLaneCountTransitionsAcrossTwoToSixColumnsPreserveScrollWithoutCrash() = runComposeUiTest {
        val containerWidth = mutableStateOf(440.dp) // 2 columns
        val items = (1..120).toList()
        var stateRef: PtiloSafeStaggeredGridState? = null

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                PtiloSharedTransitionHost {
                    Box(Modifier.size(containerWidth.value, 720.dp)) {
                        val state = rememberPtiloSafeStaggeredGridState(initialFirstVisibleItemIndex = 12)
                        stateRef = state
                        PtiloSafeLazyVerticalStaggeredGrid(
                            minCellWidth = 200.dp,
                            state = state,
                            horizontalSpacing = 12.dp,
                            verticalItemSpacing = 12.dp,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(span = StaggeredGridItemSpan.FullLine) {
                                Box(Modifier.fillMaxWidth().height(160.dp)) { Text("Header") }
                            }
                            itemsIndexed(items, key = { _, id -> id }) { _, id ->
                                Box(
                                    Modifier
                                        .animateItem()
                                        .fillMaxWidth()
                                        .height((140 + (id % 5) * 30).dp)
                                ) {
                                    Text("Card $id")
                                }
                            }
                            item(span = StaggeredGridItemSpan.FullLine) {
                                Box(Modifier.fillMaxWidth().height(48.dp)) { Text("Footer") }
                            }
                        }
                    }
                }
            }
        }

        waitForIdle()
        // 依次跨 2 -> 3 -> 4 -> 5 -> 6 -> 4 -> 2 列（覆盖原 index 2/3/4/5 越界场景）
        listOf(660.dp, 880.dp, 1100.dp, 1320.dp, 880.dp, 440.dp).forEach { targetWidth ->
            runOnIdle { containerWidth.value = targetWidth }
            waitForIdle()
        }

        val finalIndex = stateRef?.firstVisibleItemIndex ?: -1
        assertTrue(finalIndex >= 0, "Scroll position should remain valid after lane transitions, got $finalIndex")
    }
}
