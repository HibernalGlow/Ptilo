package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PtiloCenteredStatusBoxTest {

    @Test
    fun centersContentAccuratelyBetweenHeaderAndBottomDock() = runComposeUiTest {
        // 模拟标准移动端基线视口：400 × 890 dp，包含 200dp 顶层页头与 80dp 底部悬浮底栏
        val screenHeight = 890.dp
        val headerHeight = 200.dp
        val bottomPadding = 80.dp
        val indicatorHeight = 60.dp

        setContent {
            Box(Modifier.size(400.dp, screenHeight)) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().height(headerHeight).testTag("header")) {
                        Text("Header")
                    }
                    PtiloCenteredStatusBox(
                        bottomPadding = bottomPadding,
                        modifier = Modifier.weight(1f).testTag("status_box")
                    ) {
                        Box(Modifier.size(60.dp, indicatorHeight).testTag("indicator"))
                    }
                }
            }
        }

        val indicatorBounds = onNodeWithTag("indicator").getBoundsInRoot()
        // 净可视区域高度 = 890 - 200 (header) - 80 (dock) = 610 dp
        // 净可视区域在屏幕上的中心 = 200 + 610 / 2 = 505 dp
        // 指示器高度 60dp，其中心应落在 505 dp 处（允许 ±2dp 舍入误差）
        val indicatorCenterY = (indicatorBounds.top + indicatorBounds.bottom) / 2f
        val expectedCenterY = headerHeight + (screenHeight - headerHeight - bottomPadding) / 2f

        assertTrue(
            abs(indicatorCenterY.value - expectedCenterY.value) <= 2.5f,
            "Indicator center ($indicatorCenterY) should match expected visual center ($expectedCenterY) within tolerance"
        )
    }
}
