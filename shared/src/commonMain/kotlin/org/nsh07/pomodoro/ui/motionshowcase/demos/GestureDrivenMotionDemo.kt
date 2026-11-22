package org.nsh07.pomodoro.ui.motionshowcase.demos

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.motionshowcase.MotionFamily
import org.nsh07.pomodoro.ui.motionshowcase.MotionTokenLegend
import org.nsh07.pomodoro.ui.motionshowcase.ShowcaseSpeed

/**
 * ③ Gesture Driven Motion — 跟手拖动、释放惯性（decay）、弹性回弹（spring）与背景视差。
 * 这是自定义手势物理，不是把 spring 硬套在 M3 组件上；因此使用显式的 spring/decay 参数。
 */
@Composable
fun GestureDrivenMotionDemo(
    scheme: androidx.compose.material3.MotionScheme,
    speed: ShowcaseSpeed,
    replayKey: Int,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    var lastVelocity by remember { mutableFloatStateOf(0f) }
    var bouncy by remember { mutableStateOf(true) }

    val damping = if (bouncy) Spring.DampingRatioMediumBouncy else Spring.DampingRatioNoBouncy
    val springSpec = spring<Float>(dampingRatio = damping, stiffness = Spring.StiffnessMedium)

    LaunchedEffect(replayKey) {
        if (replayKey > 0) {
            offsetX.animateTo(140f, animationSpec = springSpec)
            offsetX.animateTo(0f, animationSpec = springSpec)
        }
    }

    Column(
        modifier = modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("③ Gesture Driven Motion · 手势驱动", style = MaterialTheme.typography.titleLarge)
        Text(
            "左右拖动卡片：位置跟手；松手后先按速度衰减（decay），再以 spring 回弹。背景层以 0.25× 视差跟随。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
        ) {
            // 视差背景层
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { translationX = offsetX.value * 0.25f },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "PARALLAX",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.secondaryContainer
                )
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = {},
                            onDragEnd = {
                                scope.launch {
                                    offsetX.animateDecay(
                                        initialVelocity = lastVelocity,
                                        animationSpec = exponentialDecay()
                                    )
                                    offsetX.animateTo(0f, animationSpec = springSpec)
                                }
                            },
                            onDragCancel = {},
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                lastVelocity = dragAmount
                                scope.launch {
                                    offsetX.snapTo(offsetX.value + dragAmount)
                                }
                            }
                        )
                    }
                    .testTag("gesture-drag-card")
            ) {
                Column(
                    modifier = Modifier
                        .height(96.dp)
                        .padding(horizontal = 28.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("← 拖动我 →", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "offset ${offsetX.value.roundToInt()}px · v ${lastVelocity.roundToInt()}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("回弹:", style = MaterialTheme.typography.labelLarge)
            FilterChip(
                selected = bouncy,
                onClick = { bouncy = true },
                label = { Text("弹性 MediumBouncy") }
            )
            FilterChip(
                selected = !bouncy,
                onClick = { bouncy = false },
                label = { Text("无回弹 NoBouncy") }
            )
        }

        MotionTokenLegend(
            text = "physics · spring(damping=$damping, stiffness=Medium) + decay 惯性 · ${speed.label}",
            family = MotionFamily.PHYSICS
        )
    }
}
