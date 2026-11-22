package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme

/**
 * 预测性返回手势「中间帧」的确定性预览：渲染前景卡片按 ptiloBack 物理缩放/位移/圆角后的静态形态，
 * 以及跟手进度刻度。真实手势由系统触发，无法在 Preview 中驱动，故用固定 p 值展示视觉规格。
 * light/dark 双主题 + 长文本，便于核对对比度与裁剪。
 */
@Composable
private fun PredictiveBackFramePreview(
    dark: Boolean,
    progress: Float = 0.6f,
    deltaY: Float = 120f,
) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val p = ptiloBackEasedProgress(progress)
            val scale = ptiloBackLerp(1f, PTILO_BACK_TARGET_SCALE, p)
    val corner = 32.dp * p
    val offsetX = 12.dp * p
    val offsetY = ptiloBackYOffset(deltaY, 480f, 8f)
    val scrimColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "预测性返回 · 手势中间帧 p=$progress",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "缩放=${String.format("%.2f", scale)}  圆角=${corner.value.toInt()}dp  ΔY=${offsetY.toInt()}px",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .padding(horizontal = 8.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX.toPx()
                            translationY = offsetY
                            shape = RoundedCornerShape(corner)
                            clip = true
                        }
                        .clip(RoundedCornerShape(corner))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .drawWithContent {
                            drawContent()
                            drawRect(scrimColor)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "离开页预览\n长文本换行验证：返回手势中前景卡片会按进度缩小并保留物理圆角裁剪，背景仅提交后移动。",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }
}

@Preview(name = "Predictive Back · Light", widthDp = 360, heightDp = 640)
@Composable
private fun PreviewPredictiveBackLight() = PredictiveBackFramePreview(dark = false)

@Preview(name = "Predictive Back · Dark", widthDp = 360, heightDp = 640)
@Composable
private fun PreviewPredictiveBackDark() = PredictiveBackFramePreview(dark = true)

@Preview(name = "Predictive Back · Late Progress", widthDp = 360, heightDp = 640)
@Composable
private fun PreviewPredictiveBackLate() = PredictiveBackFramePreview(dark = false, progress = 0.9f, deltaY = -200f)
