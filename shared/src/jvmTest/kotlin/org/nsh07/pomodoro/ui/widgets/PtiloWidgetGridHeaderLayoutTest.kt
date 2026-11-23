package org.nsh07.pomodoro.ui.widgets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.WidgetSpan
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 1200×2670 @3.0 主力测试机的窄屏回归：
 * 编辑态标题栏里的「恢复默认 / 完成」必须完整落在可视宽度内，不能被标题和操作提示挤出屏幕。
 */
class PtiloWidgetGridHeaderLayoutTest {

    private val descriptor = PtiloWidgetDescriptor(
        id = "sample",
        title = "推荐画师",
        subtitle = "共 30 位",
        defaultSpan = WidgetSpan(2, 1),
        supportedSpans = listOf(WidgetSpan(1, 1), WidgetSpan(2, 1), WidgetSpan(2, 2))
    ) {
        Text("小组件内容")
    }

    @Test
    fun editingHeaderKeepsDoneAndResetButtonsOnScreenAtPhoneWidth() = assertHeaderActionsOnScreen(360.dp)

    @Test
    fun editingHeaderKeepsDoneAndResetButtonsOnScreenAtVeryNarrowWidth() = assertHeaderActionsOnScreen(320.dp)

    // 其余三个接入点（数据中心 / 我的 / 发现页）用的标题更长，分别锁一遍
    @Test
    fun statsHeaderWithLongestTitleStillFits() =
        assertHeaderActionsOnScreen(width = 400.dp, title = "数据中心小组件")

    @Test
    fun defaultEditingTitleStillFits() =
        assertHeaderActionsOnScreen(width = 400.dp, title = null)

    @OptIn(ExperimentalTestApi::class)
    private fun assertHeaderActionsOnScreen(width: Dp, title: String? = "推荐画师模块") = runComposeUiTest {
        setContent {
            MaterialExpressiveTheme {
                Box(Modifier.size(width = width, height = 720.dp)) {
                    PtiloWidgetGrid(
                        placements = listOf(WidgetPlacement(id = "sample", cols = 2, rows = 1, visible = true)),
                        descriptors = mapOf("sample" to descriptor),
                        columns = 2,
                        isEditing = true,
                        onEditingChange = {},
                        onPlacementsChange = { _, _ -> },
                        onResetDefault = {},
                        cellHeight = 130.dp,
                        spacing = 10.dp,
                        headerTitle = title
                    )
                }
            }
        }

        waitForIdle()

        listOf("恢复默认", "完成").forEach { label ->
            val bounds = onNodeWithText(label).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= 0.dp, "「$label」左侧越界: left=${bounds.left}")
            assertTrue(bounds.right <= width, "「$label」被挤出 ${width.value}dp 宽度: right=${bounds.right}")
        }
    }
}
