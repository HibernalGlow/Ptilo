package org.nsh07.pomodoro.ui.ugoira

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download

/**
 * Material 3 Expressive 悬浮播放控制浮层（支持自动隐藏与交互唤醒）。
 */
@Composable
fun UgoiraControlsOverlay(
    controller: UgoiraPlayerController,
    title: String,
    visible: Boolean,
    onUserInteract: () -> Unit,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onOpenExporter: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val totalFrames = controller.scheduler?.frameCount ?: 0

    Box(modifier = modifier.fillMaxSize()) {
        // 顶部 Expressive 悬浮信息工具栏
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                contentColor = colorScheme.onSurface,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .padding(top = 14.dp, start = 16.dp, end = 16.dp)
                    .height(52.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    // UGOIRA 动图专属芯片标签
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(start = 4.dp, end = 2.dp)
                    ) {
                        Text(
                            text = "UGOIRA 动图",
                            style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }

                    Text(
                        text = title.ifBlank { "无题" },
                        style = typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    )

                    // 帧指示器
                    if (totalFrames > 0) {
                        Text(
                            text = "${controller.currentFrameIndex + 1}/$totalFrames",
                            style = typography.labelMedium,
                            color = colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    // 导出动图入口
                    if (onOpenExporter != null && totalFrames > 0) {
                        FilledTonalButton(
                            onClick = {
                                onUserInteract()
                                onOpenExporter()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("导出动图", style = typography.labelMedium)
                        }
                    }

                    // 下载原图/压缩包
                    FilledTonalIconButton(
                        onClick = {
                            onUserInteract()
                            onDownload()
                        },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(painterResource(Res.drawable.download), contentDescription = "下载原包")
                    }

                    // 关闭
                    FilledTonalIconButton(
                        onClick = onClose,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                    }
                }
            }
        }

        // 底部 Expressive 悬浮播放控制台
        AnimatedVisibility(
            visible = visible && totalFrames > 0,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                contentColor = colorScheme.onSurface,
                tonalElevation = 5.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .padding(bottom = 16.dp, start = 12.dp, end = 12.dp)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // RIFE 补帧进度提示
                    if (controller.isRifeInterpolating && controller.rifePhase.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 2.dp)
                        ) {
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { controller.rifeProgress },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                            )
                            Text(
                                text = controller.rifePhase,
                                style = typography.labelSmall,
                                color = colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // 进度条与当前帧快速拖拽
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${controller.currentFrameIndex + 1}",
                            style = typography.labelSmall,
                            modifier = Modifier.width(32.dp)
                        )
                        Slider(
                            value = controller.currentFrameIndex.toFloat(),
                            onValueChange = {
                                onUserInteract()
                                controller.seekTo(it.toInt())
                            },
                            valueRange = 0f..(totalFrames - 1).coerceAtLeast(0).toFloat(),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$totalFrames 帧",
                            style = typography.labelSmall,
                            color = colorScheme.outline,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }

                    // 播放控制器（单帧进退、播放/暂停、倍速、循环）
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // 单帧后退
                            FilledTonalIconButton(
                                onClick = {
                                    onUserInteract()
                                    controller.stepBackward()
                                },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Text("⏮", style = typography.bodySmall)
                            }

                            // 播放 / 暂停
                            FilledIconButton(
                                onClick = {
                                    onUserInteract()
                                    controller.togglePlay()
                                },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Text(
                                    text = if (controller.isPlaying) "⏸" else "▶",
                                    style = typography.titleSmall,
                                    color = colorScheme.onPrimary
                                )
                            }

                            // 单帧前进
                            FilledTonalIconButton(
                                onClick = {
                                    onUserInteract()
                                    controller.stepForward()
                                },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Text("⏭", style = typography.bodySmall)
                            }

                            // 循环切换
                            FilterChip(
                                selected = controller.isLooping,
                                onClick = {
                                    onUserInteract()
                                    controller.toggleLoop()
                                },
                                label = { Text(if (controller.isLooping) "循环" else "单次", style = typography.labelSmall) },
                                modifier = Modifier.height(30.dp)
                            )

                            // RIFE 补帧切换（直接对接 Shaft 原生算法）
                            if (controller.isRifeSupported) {
                                FilterChip(
                                    selected = controller.isRifeEnabled,
                                    onClick = {
                                        onUserInteract()
                                        controller.toggleRife()
                                    },
                                    enabled = !controller.isRifeInterpolating,
                                    label = {
                                        val labelText = when {
                                            controller.isRifeInterpolating -> "补帧中"
                                            controller.isRifeEnabled -> "RIFE"
                                            else -> "AI补帧"
                                        }
                                        Text(labelText, style = typography.labelSmall)
                                    },
                                    modifier = Modifier.height(30.dp)
                                )
                            }
                        }

                        // 倍速选择
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { speed ->
                                val isSelected = controller.speedMultiplier == speed
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                                    contentColor = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                                    onClick = {
                                        onUserInteract()
                                        controller.setSpeed(speed)
                                    },
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text(
                                        text = "${speed}x",
                                        style = typography.labelSmall.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, fontSize = 10.sp),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 供 Classic 与 V3 两个阅读器共用的轻量动图播控胶囊（帧进度滑块、单帧进退、播放/暂停、循环、RIFE AI 补帧、倍速与导出）。
 */
@Composable
fun UgoiraPlaybackControlBar(
    controller: UgoiraPlayerController,
    onUserInteract: () -> Unit,
    onOpenExporter: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val totalFrames = controller.scheduler?.frameCount ?: 0
    if (totalFrames <= 0) return

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        contentColor = colorScheme.onSurface,
        tonalElevation = 5.dp,
        shadowElevation = 8.dp,
        modifier = modifier
            .padding(horizontal = 12.dp)
            .widthIn(max = 640.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (controller.isRifeInterpolating && controller.rifePhase.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                ) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { controller.rifeProgress },
                        modifier = Modifier.weight(1f).height(3.dp)
                    )
                    Text(
                        text = controller.rifePhase,
                        style = typography.labelSmall,
                        color = colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${controller.currentFrameIndex + 1}",
                    style = typography.labelSmall,
                    modifier = Modifier.width(32.dp)
                )
                Slider(
                    value = controller.currentFrameIndex.toFloat(),
                    onValueChange = {
                        onUserInteract()
                        controller.seekTo(it.toInt())
                    },
                    valueRange = 0f..(totalFrames - 1).coerceAtLeast(0).toFloat(),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$totalFrames 帧",
                    style = typography.labelSmall,
                    color = colorScheme.outline,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { onUserInteract(); controller.stepBackward() },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Text("⏮", style = typography.bodySmall)
                    }
                    FilledIconButton(
                        onClick = { onUserInteract(); controller.togglePlay() },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Text(
                            text = if (controller.isPlaying) "⏸" else "▶",
                            style = typography.titleSmall,
                            color = colorScheme.onPrimary
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { onUserInteract(); controller.stepForward() },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Text("⏭", style = typography.bodySmall)
                    }
                    FilterChip(
                        selected = controller.isLooping,
                        onClick = { onUserInteract(); controller.toggleLoop() },
                        label = { Text(if (controller.isLooping) "循环" else "单次", style = typography.labelSmall) },
                        modifier = Modifier.height(30.dp)
                    )
                    if (controller.isRifeSupported) {
                        FilterChip(
                            selected = controller.isRifeEnabled,
                            onClick = { onUserInteract(); controller.toggleRife() },
                            enabled = !controller.isRifeInterpolating,
                            label = {
                                val labelText = when {
                                    controller.isRifeInterpolating -> "补帧中"
                                    controller.isRifeEnabled -> "RIFE"
                                    else -> "AI补帧"
                                }
                                Text(labelText, style = typography.labelSmall)
                            },
                            modifier = Modifier.height(30.dp)
                        )
                    }
                    if (onOpenExporter != null) {
                        FilledTonalButton(
                            onClick = { onUserInteract(); onOpenExporter() },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("导出", style = typography.labelSmall)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { speed ->
                        val isSelected = controller.speedMultiplier == speed
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                            contentColor = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                            onClick = { onUserInteract(); controller.setSpeed(speed) },
                            modifier = Modifier.height(26.dp)
                        ) {
                            Text(
                                text = "${speed}x",
                                style = typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 10.sp
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

internal class ControllerBackedUgoiraHandle(
    val controller: UgoiraPlayerController
) : org.nsh07.pomodoro.ui.PtiloUgoiraPlaybackHandle {
    override val isPlaying: Boolean get() = controller.isPlaying
    override val isLoading: Boolean get() = controller.isLoading
    override val currentFrameIndex: Int get() = controller.currentFrameIndex
    override val totalFrames: Int get() = controller.scheduler?.frameCount ?: 0
    override val speedMultiplier: Float get() = controller.speedMultiplier
    override val isLooping: Boolean get() = controller.isLooping
    override val isRifeSupported: Boolean get() = controller.isRifeSupported
    override val isRifeEnabled: Boolean get() = controller.isRifeEnabled
    override val isRifeInterpolating: Boolean get() = controller.isRifeInterpolating
    override val rifePhase: String get() = controller.rifePhase
    override val rifeProgress: Float get() = controller.rifeProgress
    override val errorMessage: String? get() = controller.errorMessage

    override fun togglePlay() = controller.togglePlay()
    override fun stepBackward() = controller.stepBackward()
    override fun stepForward() = controller.stepForward()
    override fun seekTo(frameIndex: Int) = controller.seekTo(frameIndex)
    override fun setSpeed(multiplier: Float) = controller.setSpeed(multiplier)
    override fun toggleLoop() = controller.toggleLoop()
    override fun toggleRife() = controller.toggleRife()
    override fun reload() = controller.loadSource()
}
