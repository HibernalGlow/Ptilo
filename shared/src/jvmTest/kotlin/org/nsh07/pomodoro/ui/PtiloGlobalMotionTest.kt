package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Interpolatable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3ExpressiveApi::class)
class PtiloGlobalMotionTest {

    @Test
    fun themeProvidesExpressiveIndicationAndMotionSchemeByDefault() = runComposeUiTest {
        var capturedReduced = true
        var capturedIndication: Any? = null
        var capturedSpatialSpec: Any? = null
        var capturedEffectsSpec: Any? = null

        setContent {
            PtiloTomatoTheme(
                darkTheme = false,
                seedColor = Color.White,
                blackTheme = false,
                reducedMotion = false,
            ) {
                capturedReduced = LocalPtiloReducedMotion.current
                capturedIndication = LocalIndication.current
                capturedSpatialSpec = motionScheme.defaultSpatialSpec<Float>()
                capturedEffectsSpec = motionScheme.fastEffectsSpec<Float>()
            }
        }
        waitForIdle()

        assertFalse(capturedReduced)
        assertIs<PtiloExpressiveIndication>(capturedIndication)
        assertIs<SpringSpec<Float>>(capturedSpatialSpec)
        assertIs<SpringSpec<Float>>(capturedEffectsSpec)
    }

    @Test
    fun reducedMotionDegradesMotionSchemeToSnapAndUpdatesIndication() = runComposeUiTest {
        var reduced by mutableStateOf(false)
        var capturedReduced = false
        var capturedSpatialSpec: Any? = null
        var capturedEffectsSpec: Any? = null
        var capturedIndication: PtiloExpressiveIndication? = null

        setContent {
            PtiloTomatoTheme(
                darkTheme = false,
                seedColor = Color.White,
                blackTheme = false,
                reducedMotion = reduced,
            ) {
                capturedReduced = LocalPtiloReducedMotion.current
                capturedIndication = LocalIndication.current as? PtiloExpressiveIndication
                capturedSpatialSpec = motionScheme.defaultSpatialSpec<Float>()
                capturedEffectsSpec = motionScheme.defaultEffectsSpec<Float>()
            }
        }
        waitForIdle()
        assertFalse(capturedReduced)
        assertIs<SpringSpec<Float>>(capturedSpatialSpec)

        reduced = true
        waitForIdle()
        assertTrue(capturedReduced)
        assertIs<SnapSpec<Float>>(capturedSpatialSpec)
        assertIs<SnapSpec<Float>>(capturedEffectsSpec)
        assertEquals(
            rememberExpectedReducedFlag(capturedIndication),
            true,
        )
    }

    @Test
    fun expressiveIndicationHandlesPressAndClickAcrossButtonAndClickableBox() = runComposeUiTest {
        var clicks by mutableIntStateOf(0)

        setContent {
            PtiloTomatoTheme(
                darkTheme = false,
                seedColor = Color.White,
                blackTheme = false,
                reducedMotion = false,
            ) {
                Column {
                    Button(
                        onClick = { clicks++ },
                        modifier = Modifier.testTag("motion_btn"),
                    ) {
                        Text("Action")
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable { clicks++ }
                            .testTag("motion_box"),
                    )
                }
            }
        }
        waitForIdle()

        onNodeWithTag("motion_btn").performTouchInput {
            down(center)
            up()
        }
        waitForIdle()
        onNodeWithTag("motion_box").performClick()
        waitForIdle()

        assertEquals(2, clicks)
    }

    @Test
    fun spatialMotionSpecsUseNonBouncyDampingToPreventNegativeCornerCrash() = runComposeUiTest {
        var fastSpatial: SpringSpec<Float>? = null
        var defaultSpatial: SpringSpec<Float>? = null
        var slowSpatial: SpringSpec<Float>? = null

        setContent {
            PtiloTomatoTheme(
                darkTheme = false,
                seedColor = Color.White,
                blackTheme = false,
                reducedMotion = false,
            ) {
                fastSpatial = motionScheme.fastSpatialSpec<Float>() as? SpringSpec<Float>
                defaultSpatial = motionScheme.defaultSpatialSpec<Float>() as? SpringSpec<Float>
                slowSpatial = motionScheme.slowSpatialSpec<Float>() as? SpringSpec<Float>
            }
        }
        waitForIdle()

        // 验证全局 Spatial 规格均设置为 DampingRatioNoBouncy (1.0f)，保证不会发生弹簧过冲（Overshoot）
        assertEquals(Spring.DampingRatioNoBouncy, fastSpatial?.dampingRatio)
        assertEquals(Spring.DampingRatioNoBouncy, defaultSpatial?.dampingRatio)
        assertEquals(Spring.DampingRatioNoBouncy, slowSpatial?.dampingRatio)
    }

    @Test
    fun reproductionAndGuard_overshootThrowsNegativeCorner_criticallyDampedPreventsIt() {
        val density = Density(2f)
        val r28 = RoundedCornerShape(28.dp)
        val r0 = RoundedCornerShape(0.dp)
        val size = Size(100f, 100f)

        // 复现原生 M3 欠阻尼弹簧过冲场景（overshoot t = 1.0152f）：
        // 28dp * 2x 屏幕 * (1 - 1.0152) = -0.8512px，精确触发
        // "Corner size in Px can't be negative(topStart = -0.8459244, ...)" 崩溃
        val ex = assertFailsWith<IllegalArgumentException> {
            val overshotShape = (r28 as Interpolatable).lerp(r0, 1.0152f) as Shape
            overshotShape.createOutline(size, LayoutDirection.Ltr, density)
        }
        assertTrue(ex.message?.contains("Corner size in Px can't be negative") == true)

        // 验证当使用 PtiloExpressiveMotionScheme (dampingRatio = 1.0f) 时，
        // progress 在整个动画周期内严格收敛于 [0f, 1f]，插值形状绝不抛异常
        val testProgresses = floatArrayOf(0.0f, 0.1f, 0.25f, 0.5f, 0.75f, 0.9f, 0.99f, 1.0f)
        for (p in testProgresses) {
            val morphed = (r28 as Interpolatable).lerp(r0, p) as Shape
            val outline = morphed.createOutline(size, LayoutDirection.Ltr, density)
            assertEquals(100f, outline.bounds.width)
            assertEquals(100f, outline.bounds.height)
        }

        // 验证 CircleShape 到 0.dp 的插值同样安全
        for (p in testProgresses) {
            val morphed = (CircleShape as Interpolatable).lerp(r0, p) as Shape
            val outline = morphed.createOutline(size, LayoutDirection.Ltr, density)
            assertEquals(100f, outline.bounds.width)
            assertEquals(100f, outline.bounds.height)
        }
    }

    private fun rememberExpectedReducedFlag(indication: PtiloExpressiveIndication?): Boolean {
        val field = PtiloExpressiveIndication::class.java.getDeclaredField("reducedMotion")
        field.isAccessible = true
        return field.getBoolean(indication)
    }
}
