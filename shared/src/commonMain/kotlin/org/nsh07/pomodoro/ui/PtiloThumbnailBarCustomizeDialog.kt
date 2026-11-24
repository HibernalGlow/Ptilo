package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.ptilo.core.domain.DetailThumbnailBarSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ThumbnailItemShape
import org.ptilo.core.domain.ThumbnailPageIndicatorPosition
import org.ptilo.core.domain.ThumbnailStripContainerStyle
import kotlin.math.roundToInt

/**
 * 详情页多图缩略图底栏与细节自定义组件（Material 3 Expressive 规范）：
 * - 支持数字按钮在右侧（默认推荐）或左侧
 * - 支持缩略图基准尺寸（32dp ~ 56dp）
 * - 支持缩略图数量限制/滑动窗口（全部滚动、5张、7张、9张、11张）
 * - 支持组件容器风格（悬浮胶囊、圆角卡片、毛玻璃浮层、极简无底色）
 * - 支持缩略图形状形变风格（动态超椭圆形变、统一柔圆、统一圆角方块）
 * - 实时交互预览，所见即所得
 */
@Composable
fun PtiloThumbnailBarCustomizeDialog(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.expressiveDialogEntrance(),
        shape = shapes.extraLargeIncreased,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "多图缩略图底栏细节自定义",
                    style = typography.titleLargeEmphasized
                )
                Text(
                    text = "自由调整数字按钮位置、图片数量与尺寸、容器与形变风格",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PtiloThumbnailBarSettingsEditor(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        val currentDetail = settings.artworkDetail
                        onUpdateSettings(
                            settings.copy(
                                artworkDetail = currentDetail.copy(
                                    thumbnailBar = DetailThumbnailBarSettings()
                                )
                            )
                        )
                    }
                ) {
                    Text("恢复默认")
                }
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = CircleShape
                ) {
                    Text("完成")
                }
            }
        }
    )
}

/**
 * 供设置页和快速弹窗共用的缩略图底栏外观与细节配置编辑器。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloThumbnailBarSettingsEditor(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val barConfig = settings.thumbnailBar
    val updateConfig: (DetailThumbnailBarSettings) -> Unit = { updated ->
        onUpdateSettings(
            settings.copy(
                artworkDetail = settings.artworkDetail.copy(thumbnailBar = updated)
            )
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 实时交互样张卡片
        Surface(
            shape = shapes.large,
            color = colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "实时效果预览（可点击交互）",
                        style = typography.labelMedium,
                        color = colorScheme.primary
                    )
                    Text(
                        text = "${barConfig.indicatorPosition.displayName} · ${barConfig.containerStyle.displayName}",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }

                PtiloThumbnailBarPreview(
                    config = barConfig,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 1. 数字按钮位置
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "数字按钮位置（推荐居右更符合操作流）",
                style = typography.labelLarge,
                color = colorScheme.primary
            )
            PtiloDisableSelection {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThumbnailPageIndicatorPosition.entries.forEachIndexed { idx, pos ->
                        SegmentedButton(
                            selected = barConfig.indicatorPosition == pos,
                            onClick = { updateConfig(barConfig.copy(indicatorPosition = pos)) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = ThumbnailPageIndicatorPosition.entries.size
                            ),
                            label = {
                                Text(
                                    text = pos.displayName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }

        // 2. 底栏整体容器风格
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "底栏容器风格",
                style = typography.labelLarge,
                color = colorScheme.primary
            )
            PtiloDisableSelection {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThumbnailStripContainerStyle.entries.forEachIndexed { idx, style ->
                        SegmentedButton(
                            selected = barConfig.containerStyle == style,
                            onClick = { updateConfig(barConfig.copy(containerStyle = style)) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = ThumbnailStripContainerStyle.entries.size
                            ),
                            label = {
                                Text(
                                    text = style.displayName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }

        // 3. 缩略图形状与形变
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "缩略图形状风格",
                style = typography.labelLarge,
                color = colorScheme.primary
            )
            PtiloDisableSelection {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThumbnailItemShape.entries.forEachIndexed { idx, shape ->
                        SegmentedButton(
                            selected = barConfig.itemShape == shape,
                            onClick = { updateConfig(barConfig.copy(itemShape = shape)) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = ThumbnailItemShape.entries.size
                            ),
                            label = {
                                Text(
                                    text = shape.displayName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }

        // 4. 图片基准尺寸调节
        var sliderDraft by remember(barConfig.thumbnailSizeDp) {
            mutableFloatStateOf(barConfig.thumbnailSizeDp.toFloat())
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "图片基准大小",
                    style = typography.labelLarge,
                    color = colorScheme.primary
                )
                Text(
                    text = "${sliderDraft.roundToInt()} dp",
                    style = typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface
                )
            }
            PtiloDisableSelection {
                Slider(
                    value = sliderDraft,
                    onValueChange = { sliderDraft = it },
                    valueRange = 32f..56f,
                    steps = 5,
                    onValueChangeFinished = {
                        val snapped = sliderDraft.roundToInt().coerceIn(32, 56)
                        updateConfig(barConfig.copy(thumbnailSizeDp = snapped))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("紧凑 32dp", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                Text("标准 40dp", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                Text("宽大 56dp", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
            }
        }

        // 5. 显示图片数量限制
        val countPresets = listOf(
            0 to "全部滚动",
            5 to "5张",
            7 to "7张",
            9 to "9张",
            11 to "11张"
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "单屏视窗图片数量限制",
                style = typography.labelLarge,
                color = colorScheme.primary
            )
            PtiloDisableSelection {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    countPresets.forEachIndexed { idx, (count, label) ->
                        SegmentedButton(
                            selected = barConfig.maxVisibleThumbnails == count,
                            onClick = { updateConfig(barConfig.copy(maxVisibleThumbnails = count)) },
                            shape = SegmentedButtonDefaults.itemShape(idx, countPresets.size),
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
            }
            Text(
                text = if (barConfig.maxVisibleThumbnails == 0) {
                    "当前为全量滚动：加载全部页面供自由滑动切换"
                } else {
                    "当前锁定展示 ${barConfig.maxVisibleThumbnails} 张：自动以选中页为中心滑动聚焦，保持底栏紧凑整洁"
                },
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))

        // 6. 开关细节
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("显示数字角标按钮", style = typography.bodyMedium)
                Text(
                    "显示当前所在页与总页数（如 1/31），点击快速展开全部画廊",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
            PtiloDisableSelection {
                Switch(
                    checked = barConfig.showPageIndicator,
                    onCheckedChange = { updateConfig(barConfig.copy(showPageIndicator = it)) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("启用 Expressive 弹性形变过渡动效", style = typography.bodyMedium)
                Text(
                    "切换选页时呈现物理弹簧超椭圆平滑形变；低动效偏好者可关闭",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
            PtiloDisableSelection {
                Switch(
                    checked = barConfig.enableSpringMorph,
                    onCheckedChange = { updateConfig(barConfig.copy(enableSpringMorph = it)) }
                )
            }
        }
    }
}

/**
 * 实时交互预览底栏组件。
 */
@Composable
fun PtiloThumbnailBarPreview(
    config: DetailThumbnailBarSettings,
    modifier: Modifier = Modifier
) {
    var previewIndex by remember { mutableIntStateOf(0) }
    val totalPages = 16

    // 容器形态样式
    val (containerShape, containerColor, containerBorder) = when (config.containerStyle) {
        ThumbnailStripContainerStyle.CAPSULE -> Triple(
            CircleShape,
            colorScheme.surfaceContainer,
            BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.25f))
        )
        ThumbnailStripContainerStyle.ROUNDED_CARD -> Triple(
            RoundedCornerShape(18.dp),
            colorScheme.surfaceContainerHigh,
            BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.18f))
        )
        ThumbnailStripContainerStyle.TRANSLUCENT_GLASS -> Triple(
            CircleShape,
            colorScheme.surfaceContainer.copy(alpha = 0.78f),
            BorderStroke(1.5.dp, colorScheme.outlineVariant.copy(alpha = 0.45f))
        )
        ThumbnailStripContainerStyle.SEAMLESS_FLAT -> Triple(
            RoundedCornerShape(12.dp),
            Color.Transparent,
            null
        )
    }

    val baseSize = config.thumbnailSizeDp.dp
    val selectedSize = (config.thumbnailSizeDp + 4).dp
    val indicatorSize = (config.thumbnailSizeDp - 2).coerceAtLeast(32).dp

    // 计算可视范围
    val visibleIndices = remember(previewIndex, config.maxVisibleThumbnails) {
        if (config.maxVisibleThumbnails in 1 until totalPages) {
            val count = config.maxVisibleThumbnails
            val half = count / 2
            val start = (previewIndex - half).coerceIn(0, totalPages - count)
            (start until (start + count)).toList()
        } else {
            (0 until totalPages).toList()
        }
    }

    Surface(
        shape = containerShape,
        color = containerColor,
        border = containerBorder,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val indicatorComposable: @Composable () -> Unit = {
                if (config.showPageIndicator) {
                    Surface(
                        onClick = { previewIndex = (previewIndex + 1) % totalPages },
                        shape = CircleShape,
                        color = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .size(indicatorSize)
                            .semantics { contentDescription = "展开全部画廊" }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${previewIndex + 1}/$totalPages",
                                style = typography.labelSmall.copy(
                                    fontSize = (config.thumbnailSizeDp * 0.28f).roundToInt().coerceIn(9, 13).sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 数字按钮居左时排在前面
            if (config.indicatorPosition == ThumbnailPageIndicatorPosition.LEFT) {
                indicatorComposable()
            }

            // 缩略图横排
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleIndices.forEach { idx ->
                    val isSelected = idx == previewIndex

                    val cornerDp = when (config.itemShape) {
                        ThumbnailItemShape.EXPRESSIVE_MORPH -> if (isSelected) 12.dp else (baseSize / 2)
                        ThumbnailItemShape.CIRCLE -> baseSize / 2
                        ThumbnailItemShape.ROUNDED_SQUARE -> 12.dp
                    }

                    val animatedCorner = if (config.enableSpringMorph) {
                        animateDpAsState(
                            targetValue = cornerDp,
                            animationSpec = spring(dampingRatio = 0.75f, stiffness = 1500f),
                            label = "preview_corner_$idx"
                        ).value
                    } else {
                        cornerDp
                    }

                    Surface(
                        onClick = { previewIndex = idx },
                        shape = RoundedCornerShape(animatedCorner),
                        color = if (isSelected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                        modifier = Modifier.size(if (isSelected) selectedSize else baseSize)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(if (isSelected) 2.dp else 0.dp)
                                .clip(RoundedCornerShape((animatedCorner - 2.dp).coerceAtLeast(6.dp)))
                                .background(
                                    if (isSelected) colorScheme.primaryContainer
                                    else colorScheme.surfaceVariant
                                )
                        ) {
                            Text(
                                text = "P${idx + 1}",
                                style = typography.labelSmall.copy(
                                    fontSize = (config.thumbnailSizeDp * 0.26f).roundToInt().coerceIn(9, 12).sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 数字按钮居右（默认推荐）排在后面
            if (config.indicatorPosition == ThumbnailPageIndicatorPosition.RIGHT) {
                indicatorComposable()
            }
        }
    }
}
