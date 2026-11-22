package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 复用 Pi Pixiv (`PredictiveBackCard`) 视觉规范的浮层预测性返回容器：
 * - 当 [enabled] 且 [predictiveEnabled] 为 true 时，响应系统滑动返回手势；
 * - 同步读取实时进度，避免协程派发带来的首帧延迟；
 * - 前景卡片按 Pi Pixiv 规范实时缩放 (1.0 -> 0.90)、水平位移 (12.dp * p) 与动态圆角裁剪 (32.dp * p)；
 * - 底层同步呈现主题对比度目的地蒙层 (`onBackground.copy(alpha = 0.18f * (1f - p))`)；
 * - 手势取消时通过弹簧平滑归位；
 * - 当 [predictiveEnabled] 为 false 时，平稳回退至普通非预测性返回，不触发任何缩放/裁剪。
 */
@Composable
fun PtiloPredictiveBackContainer(
    enabled: Boolean,
    predictiveEnabled: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showDestinationScrim: Boolean = true,
    cardBackgroundColor: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    var gestureProgress by remember { mutableFloatStateOf(0f) }
    val cancelAnim = remember { Animatable(0f) }
    var isCancelling by remember { mutableStateOf(false) }
    var cancelJob by remember { mutableStateOf<Job?>(null) }
    var isEdgeLeft by remember { mutableStateOf(true) }

    PtiloPlatformBackHandler(
        enabled = enabled,
        predictiveEnabled = predictiveEnabled,
        onProgress = { p, left ->
            cancelJob?.cancel()
            isCancelling = false
            isEdgeLeft = left
            gestureProgress = p.coerceIn(0f, 1f)
        },
        onCancel = {
            val start = gestureProgress
            if (start <= 0f) {
                isCancelling = false
                gestureProgress = 0f
                return@PtiloPlatformBackHandler
            }
            cancelJob?.cancel()
            cancelJob = scope.launch {
                isCancelling = true
                cancelAnim.snapTo(start)
                cancelAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
                gestureProgress = 0f
                isCancelling = false
            }
        },
        onBack = {
            cancelJob?.cancel()
            isCancelling = false
            gestureProgress = 0f
            onBack()
        }
    )

    val p = if (isCancelling) cancelAnim.value else gestureProgress
    val active = enabled && predictiveEnabled && p > 0.001f
    val scrimColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.18f * (1f - p * 0.5f))

    Box(modifier = modifier) {
        if (showDestinationScrim && active) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (active) {
                        scaleX = 1f - 0.1f * p
                        scaleY = scaleX
                        val direction = if (isEdgeLeft) 1f else -1f
                        translationX = direction * 12.dp.toPx() * p
                        shape = RoundedCornerShape(32.dp * p)
                        clip = true
                    }
                }
                .then(
                    if (active && cardBackgroundColor != Color.Transparent) {
                        Modifier.background(cardBackgroundColor)
                    } else {
                        Modifier
                    }
                ),
            content = content
        )
    }
}
