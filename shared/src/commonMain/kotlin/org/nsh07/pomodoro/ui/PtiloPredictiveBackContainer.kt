package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * 遵循 Compose 官方 Predictive Back 指南的高性能手势容器：
 * - 当 [enabled] 且 [predictiveEnabled] 时，响应系统滑动返回手势；
 * - 纯 `graphicsLayer` 阶段实时更新 scaleX/scaleY (1.0 -> 0.92)、alpha 与轻量水平位移；
 * - 动态圆角裁剪 (0dp -> 24dp)；
 * - 手势取消时通过 Expressive 弹簧平滑归位；
 * - 当 [predictiveEnabled] 为 false 时，保持平稳普通返回，不触发缩放。
 */
@Composable
fun PtiloPredictiveBackContainer(
    enabled: Boolean,
    predictiveEnabled: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val progressAnim = remember { Animatable(0f) }
    var isEdgeLeft by remember { mutableStateOf(true) }

    PtiloPlatformBackHandler(
        enabled = enabled,
        predictiveEnabled = predictiveEnabled,
        onProgress = { p, left ->
            isEdgeLeft = left
            scope.launch {
                progressAnim.snapTo(p)
            }
        },
        onCancel = {
            scope.launch {
                progressAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
        },
        onBack = {
            scope.launch {
                progressAnim.snapTo(0f)
            }
            onBack()
        }
    )

    val p = progressAnim.value
    val scale = 1f - (p * 0.08f)
    val alpha = 1f - (p * 0.15f)
    val transX = if (isEdgeLeft) p * 24f else -p * 24f
    val cornerRadius = (p * 24f).dp

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                translationX = transX
            }
            .then(
                if (p > 0.005f) Modifier.clip(RoundedCornerShape(cornerRadius)) else Modifier
            ),
        content = content
    )
}