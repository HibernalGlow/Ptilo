package org.nsh07.pomodoro.ui.motionshowcase

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import org.nsh07.pomodoro.ui.theme.TomatoTheme

/**
 * 无设备回归：在 JVM 桌面 Compose 测试宿主渲染 Showcase，验证
 * 1) 初始 demo 渲染；2) 切换标签页会切换到对应 demo；3) 档位/规范切换会更新选中状态。
 */
@OptIn(ExperimentalTestApi::class)
class MotionShowcaseUiTest {

    private fun runShowcase(block: androidx.compose.ui.test.ComposeUiTest.() -> Unit) =
        runComposeUiTest {
            setContent {
                TomatoTheme(dynamicColor = false, darkTheme = false) {
                    Box(Modifier.size(360.dp, 640.dp)) {
                        MotionShowcaseScreen()
                    }
                }
            }
            waitForIdle()
            block()
        }

    @Test
    fun rendersInitialDemoAndSwitchesCategories() = runShowcase {
        onNodeWithTag("showcase_demo_0").assertIsDisplayed()

        onNodeWithContentDescription("容器").performClick()
        waitForIdle()
        onNodeWithTag("showcase_demo_1").assertIsDisplayed()

        onNodeWithContentDescription("微交互").performClick()
        waitForIdle()
        onNodeWithTag("showcase_demo_5").assertIsDisplayed()
    }

    @Test
    fun speedAndSchemeControlsUpdateSelection() = runShowcase {
        val selected = SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
        onNodeWithTag("speed_DEFAULT").assert(selected)
        onNodeWithTag("scheme_EXPRESSIVE").assert(selected)

        onNodeWithTag("speed_FAST").performClick()
        waitForIdle()
        onNodeWithTag("speed_FAST").assert(selected)

        onNodeWithTag("scheme_STANDARD").performClick()
        waitForIdle()
        onNodeWithTag("scheme_STANDARD").assert(selected)
    }
}
