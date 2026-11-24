package org.nsh07.pomodoro.ui.danmaku

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.ptilo.core.domain.DanmakuColorMode
import org.ptilo.core.domain.DanmakuDisplayArea
import org.ptilo.core.domain.DanmakuLaneZone
import org.ptilo.core.domain.DanmakuSettings
import org.ptilo.core.domain.DanmakuSourceType
import org.ptilo.core.domain.DanmakuStylePreset
import kotlin.math.roundToInt

private val customDanmakuPalette = listOf(
    0xFFFFFFFFL to "纯白",
    0xFFFFD54FL to "琥珀",
    0xFF80DEEAL to "青蓝",
    0xFFF48FB1L to "樱粉",
    0xFFA5D6A7L to "浅绿",
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloDanmakuConfigDialog(
    danmaku: DanmakuSettings,
    onUpdate: (DanmakuSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedSource by remember { mutableStateOf(DanmakuSourceType.COMMENTS) }
    val channelCfg = danmaku.channelConfig(selectedSource)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
            modifier = Modifier.widthIn(min = 310.dp, max = 460.dp).heightIn(max = 640.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExpressiveDanmakuIcon(
                            tint = if (danmaku.enabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                            enabled = danmaku.enabled,
                            modifier = Modifier.size(20.dp),
                        )
                        Text("弹幕与多源样式", style = typography.titleMediumEmphasized)
                    }
                    Switch(
                        checked = danmaku.enabled,
                        onCheckedChange = { onUpdate(danmaku.copy(enabled = it)) },
                    )
                }

                // 弹窗内实时滚动预览条，调节各源外观、色彩、速度与透明度即时可见（自定义区域可直接画框）
                PtiloDanmakuLivePreviewStrip(
                    danmaku = danmaku,
                    height = 120.dp,
                    editableArea = true,
                    onUpdate = onUpdate,
                )

                if (danmaku.displayArea == DanmakuDisplayArea.CUSTOM) {
                    DanmakuCustomRegionToolbar(
                        danmaku = danmaku,
                        onUpdate = onUpdate,
                    )
                }

                // 场景与交互开关
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = danmaku.showInDetail,
                        onClick = { onUpdate(danmaku.copy(showInDetail = !danmaku.showInDetail)) },
                        label = { Text("详情页", style = typography.labelSmall) },
                    )
                    FilterChip(
                        selected = danmaku.showInViewer,
                        onClick = { onUpdate(danmaku.copy(showInViewer = !danmaku.showInViewer)) },
                        label = { Text("全屏看图", style = typography.labelSmall) },
                    )
                    FilterChip(
                        selected = danmaku.allowInteraction,
                        onClick = { onUpdate(danmaku.copy(allowInteraction = !danmaku.allowInteraction)) },
                        label = { Text("悬停暂停/点击跳转", style = typography.labelSmall) },
                    )
                    FilterChip(
                        selected = danmaku.loopPlayback,
                        onClick = { onUpdate(danmaku.copy(loopPlayback = !danmaku.loopPlayback)) },
                        label = { Text("循环滚动", style = typography.labelSmall) },
                    )
                }

                // 评论过滤与自动翻译开关
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("评论过滤与自动翻译", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = danmaku.filterSpamComments,
                            onClick = { onUpdate(danmaku.copy(filterSpamComments = !danmaku.filterSpamComments)) },
                            label = { Text("过滤垃圾评论", style = typography.labelSmall) },
                        )
                        FilterChip(
                            selected = danmaku.filterEmptyComments,
                            onClick = { onUpdate(danmaku.copy(filterEmptyComments = !danmaku.filterEmptyComments)) },
                            label = { Text("过滤无文字（含图片）", style = typography.labelSmall) },
                        )
                        FilterChip(
                            selected = danmaku.autoTranslateComments,
                            onClick = { onUpdate(danmaku.copy(autoTranslateComments = !danmaku.autoTranslateComments)) },
                            label = { Text("自动翻译评论", style = typography.labelSmall) },
                        )
                    }
                }

                // 全局显示区域
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("显示区域", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DanmakuDisplayArea.entries.forEach { area ->
                            FilterChip(
                                selected = danmaku.displayArea == area,
                                onClick = { onUpdate(danmaku.copy(displayArea = area)) },
                                label = { Text(area.displayName, style = typography.labelSmall) },
                            )
                        }
                    }
                }

                // 全局速度与透明度
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "全局速度 ${(danmaku.globalSpeed * 10).roundToInt() / 10f}x",
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = danmaku.globalSpeed,
                            onValueChange = { onUpdate(danmaku.copy(globalSpeed = it)) },
                            valueRange = 0.5f..2.0f,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "不透明度 ${(danmaku.globalAlpha * 100).roundToInt()}%",
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = danmaku.globalAlpha,
                            onValueChange = { onUpdate(danmaku.copy(globalAlpha = it)) },
                            valueRange = 0.25f..1.0f,
                        )
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.3f))

                // 独立数据源快速开关条
                Text("数据源独立开关与样式", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DanmakuSourceType.entries.forEach { type ->
                        val cfg = danmaku.channelConfig(type)
                        val isSelectedTab = selectedSource == type
                        Surface(
                            onClick = { selectedSource = type },
                            shape = CircleShape,
                            color = if (isSelectedTab) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                            contentColor = if (isSelectedTab) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                            border = if (cfg.enabled) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)) else null,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (cfg.enabled) colorScheme.primary else colorScheme.outlineVariant)
                                )
                                Text(type.displayName, style = typography.labelSmall)
                            }
                        }
                    }
                }

                // 当前选中数据源的独立配置面板
                Surface(
                    shape = shapes.large,
                    color = colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("启用「${selectedSource.displayName}」弹幕", style = typography.labelLarge)
                            Switch(
                                checked = channelCfg.enabled,
                                onCheckedChange = { checked ->
                                    onUpdate(danmaku.withChannel(selectedSource) { it.copy(enabled = checked) })
                                },
                            )
                        }

                        Text("外观形态", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DanmakuStylePreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = channelCfg.stylePreset == preset,
                                    onClick = {
                                        onUpdate(danmaku.withChannel(selectedSource) { it.copy(stylePreset = preset) })
                                    },
                                    label = { Text(preset.displayName, style = typography.labelSmall) },
                                )
                            }
                        }

                        Text("轨道位置", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DanmakuLaneZone.entries.forEach { zone ->
                                FilterChip(
                                    selected = channelCfg.laneZone == zone,
                                    onClick = {
                                        onUpdate(danmaku.withChannel(selectedSource) { it.copy(laneZone = zone) })
                                    },
                                    label = { Text(zone.displayName, style = typography.labelSmall) },
                                )
                            }
                        }

                        Text("色彩策略", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DanmakuColorMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = channelCfg.colorMode == mode,
                                    onClick = {
                                        onUpdate(danmaku.withChannel(selectedSource) { it.copy(colorMode = mode) })
                                    },
                                    label = { Text(mode.displayName, style = typography.labelSmall) },
                                )
                            }
                        }
                        if (channelCfg.colorMode == DanmakuColorMode.CUSTOM) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                customDanmakuPalette.forEach { (argb, _) ->
                                    val selected = channelCfg.customColorArgb == argb
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(argb.toInt()),
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) colorScheme.primary else colorScheme.outlineVariant,
                                        ),
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clickable {
                                                onUpdate(danmaku.withChannel(selectedSource) { it.copy(customColorArgb = argb) })
                                            },
                                    ) {}
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "字号 ${(channelCfg.fontScale * 100).roundToInt()}%",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                                Slider(
                                    value = channelCfg.fontScale,
                                    onValueChange = { v ->
                                        onUpdate(danmaku.withChannel(selectedSource) { it.copy(fontScale = v) })
                                    },
                                    valueRange = 0.75f..1.5f,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "源速度 ${(channelCfg.speedMultiplier * 10).roundToInt() / 10f}x",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                                Slider(
                                    value = channelCfg.speedMultiplier,
                                    onValueChange = { v ->
                                        onUpdate(danmaku.withChannel(selectedSource) { it.copy(speedMultiplier = v) })
                                    },
                                    valueRange = 0.6f..1.8f,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    FilledTonalButton(onClick = onDismiss, shape = CircleShape) {
                        Text("完成")
                    }
                }
            }
        }
    }
}
