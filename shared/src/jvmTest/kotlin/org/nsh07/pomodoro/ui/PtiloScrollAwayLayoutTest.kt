package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 组件级布局回归：在 JVM/桌面 Compose 测试宿主里渲染滚动让位头部，验证
 * 1) 初始 header 占位、结果在下方；2) 向下滚动后 header 移出、结果填满视口。
 *
 * 该测试无需 Android 设备，可在现有 `:shared:jvmTest` 里跑，CI 已覆盖。
 */
@OptIn(ExperimentalTestApi::class)
class PtiloScrollAwayLayoutTest {

    @Test
    fun compactPhoneHeaderCollapses() = verifyCollapse(width = 320.dp, height = 568.dp)

    @Test
    fun narrowPhoneHeaderCollapses() = verifyCollapse(width = 360.dp, height = 800.dp)

    @Test
    fun primaryPhoneHeaderCollapses() = verifyCollapse(width = 400.dp, height = 890.dp)

    @Test
    fun tabletHeaderCollapses() = verifyCollapse(width = 600.dp, height = 720.dp)

    @Test
    fun landscapeHeaderCollapses() = verifyCollapse(width = 800.dp, height = 360.dp, headerHeight = 180.dp)

    @Test
    fun desktopWheelMovesHeaderWithSocialFeed() = verifyDesktopWheel(masonry = false)

    @Test
    fun desktopWheelMovesHeaderWithMasonryFeed() = verifyDesktopWheel(masonry = true)

    private fun verifyDesktopWheel(masonry: Boolean) = runComposeUiTest {
        setContent {
            Box(Modifier.size(1080.dp, 680.dp)) {
                PtiloScrollAwayHeader(
                    enabled = true,
                    modifier = Modifier.fillMaxSize(),
                    header = {
                        Box(Modifier.fillMaxWidth().height(180.dp).testTag("header")) {
                            Text("推荐画师")
                        }
                    },
                    content = {
                        if (masonry) {
                            LazyVerticalStaggeredGrid(
                                columns = StaggeredGridCells.Fixed(4),
                                modifier = Modifier.fillMaxSize().testTag("feed")
                            ) {
                                items(200) { index ->
                                    Box(Modifier.fillMaxWidth().height((50 + index % 3 * 10).dp))
                                }
                            }
                        } else {
                            FakeFeed(heightDp = 50.dp)
                        }
                    }
                )
            }
        }

        val feed = onNodeWithTag("feed")
        assertTrue(feed.getBoundsInRoot().top >= 179.dp, "Feed should start below the header")
        feed.performMouseInput {
            moveTo(center)
            scroll(20f)
        }
        waitForIdle()
        assertTrue(feed.getBoundsInRoot().top <= 1.dp, "Wheel scrolling should move the header out of the viewport")

        feed.performMouseInput {
            moveTo(center)
            scroll(-40f)
        }
        waitForIdle()
        assertTrue(feed.getBoundsInRoot().top >= 179.dp, "Scrolling back at the top should reveal the header")
    }

    @Test
    fun disabledHeaderStaysFixedAndFeedDoesNotCoverIt() = runComposeUiTest {
        setContent {
            Box(Modifier.size(360.dp, 640.dp)) {
                PtiloScrollAwayHeader(
                    enabled = false,
                    modifier = Modifier.fillMaxSize(),
                    header = {
                        Box(Modifier.fillMaxWidth().height(200.dp).testTag("fixed_header")) {
                            Text("fixed")
                        }
                    },
                    content = { FakeFeed(heightDp = 50.dp) }
                )
            }
        }

        onNodeWithTag("feed").performScrollToIndex(40)
        waitForIdle()

        val headerBounds = onNodeWithTag("fixed_header").getBoundsInRoot()
        assertTrue(headerBounds.top >= 0.dp, "Disabled header must not move: $headerBounds")
        assertTrue(headerBounds.bottom >= 199.dp, "Disabled header must stay fully visible: $headerBounds")
    }

    @Test
    fun revealOnScrollUpShowsHeaderMidList() = runComposeUiTest {
        val headerHeight = 120.dp
        setContent {
            Box(Modifier.size(400.dp, 760.dp)) {
                PtiloScrollAwayHeader(
                    enabled = true,
                    revealOnScrollUp = true,
                    modifier = Modifier.fillMaxSize(),
                    header = {
                        Box(Modifier.fillMaxWidth().height(headerHeight).testTag("header")) {
                            Text("header")
                        }
                    },
                    content = { FakeFeed(heightDp = 60.dp) }
                )
            }
        }

        repeat(5) {
            onNodeWithTag("feed").performTouchInput { swipeUp() }
            waitForIdle()
        }
        assertTrue(
            onNodeWithTag("header").getBoundsInRoot().bottom <= 1.dp,
            "Header should collapse after scrolling down"
        )

        // 仅向下轻滑一次（不回到列表顶部），头部应立即重新出现
        onNodeWithTag("feed").performTouchInput {
            swipeDown(startY = centerY - 120f, endY = centerY + 120f)
        }
        waitForIdle()
        val revealedBottom = onNodeWithTag("header").getBoundsInRoot().bottom
        assertTrue(
            revealedBottom >= headerHeight - 1.dp,
            "Header with revealOnScrollUp should reappear mid-list on upward scroll, bottom=$revealedBottom"
        )
    }

    @Test
    fun mobileTopBarReappearsMidListEvenWithNestedScrollAwayHeader() = runComposeUiTest {
        lateinit var topBarState: PtiloMobileTopBarScrollState
        setContent {
            topBarState = rememberPtiloMobileTopBarScrollState(enabled = true)
            Box(
                Modifier
                    .size(400.dp, 760.dp)
                    .nestedScroll(topBarState.nestedScrollConnection)
            ) {
                PtiloMobileCollapsibleTopBarContainer(
                    scrollState = topBarState,
                    containerColor = Color.White,
                    topBar = {
                        Box(Modifier.fillMaxWidth().height(64.dp).testTag("top_bar")) {
                            Text("Ptilo")
                        }
                    }
                ) {
                    PtiloScrollAwayHeader(
                        enabled = true,
                        revealOnScrollUp = true,
                        modifier = Modifier.fillMaxSize(),
                        header = {
                            Box(Modifier.fillMaxWidth().height(160.dp).testTag("sub_header")) {
                                Text("Tabs")
                            }
                        },
                        content = { FakeFeed(heightDp = 60.dp) }
                    )
                }
            }
        }

        repeat(5) {
            onNodeWithTag("feed").performTouchInput { swipeUp() }
            waitForIdle()
        }
        assertTrue(topBarState.isCollapsed, "Top bar should collapse after scrolling down")
        assertTrue(
            onNodeWithTag("sub_header").getBoundsInRoot().bottom <= 1.dp,
            "Sub-header should also collapse after scrolling down"
        )

        // 列表中段短距离往回滚（位移小于 sub_header 高度），标题栏必须优先重新出现而不是被子级头部吞掉
        onNodeWithTag("feed").performTouchInput {
            swipeDown(startY = centerY - 60f, endY = centerY + 60f)
        }
        waitForIdle()
        assertFalse(topBarState.isCollapsed, "Top bar should automatically reappear when scrolling back up mid-list")
        assertTrue(
            topBarState.collapsePx <= 1f,
            "Top bar should settle back to expanded state, collapsePx=${topBarState.collapsePx}"
        )
    }

    private fun verifyCollapse(width: Dp, height: Dp, headerHeight: Dp = 300.dp) = runComposeUiTest {
        setContent {
            Box(Modifier.size(width, height)) {
                PtiloScrollAwayHeader(
                    enabled = true,
                    modifier = Modifier.fillMaxSize(),
                    header = {
                        Box(Modifier.fillMaxWidth().height(headerHeight).testTag("header")) {
                            Text("header")
                        }
                    },
                    content = { FakeFeed(heightDp = 50.dp) }
                )
            }
        }

        val initialBottom = onNodeWithTag("header").getBoundsInRoot().bottom
        assertTrue(initialBottom >= headerHeight - 1.dp, "Header should be expanded initially, bottom=$initialBottom")

        repeat(3) {
            onNodeWithTag("feed").performTouchInput { swipeUp() }
            waitForIdle()
        }

        val collapsedBottom = onNodeWithTag("header").getBoundsInRoot().bottom
        assertTrue(collapsedBottom <= 1.dp, "Header should collapse after scrolling down, bottom=$collapsedBottom")

        val feedBounds = onNodeWithTag("feed").getBoundsInRoot()
        val rootBottom = onRoot().getBoundsInRoot().bottom
        assertTrue(feedBounds.top <= 1.dp, "Feed should start at top after collapse: $feedBounds")
        assertTrue(
            feedBounds.bottom >= rootBottom - 1.dp,
            "Feed should fill viewport after collapse: feed=$feedBounds rootBottom=$rootBottom"
        )
    }

    @Composable
    private fun FakeFeed(heightDp: Dp) {
        LazyColumn(Modifier.fillMaxSize().testTag("feed")) {
            items(200) { index ->
                Box(Modifier.fillMaxWidth().height(heightDp).testTag("row_$index")) {
                    Text("row $index")
                }
            }
        }
    }
}
