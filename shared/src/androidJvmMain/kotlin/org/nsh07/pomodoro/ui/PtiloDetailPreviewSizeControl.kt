package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.ArtworkDetailSettings
import org.ptilo.core.domain.DetailPreviewTileSizeMode
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.floor
import kotlin.math.roundToInt

internal const val DETAIL_PREVIEW_TILE_MIN_DP = 56
internal const val DETAIL_PREVIEW_TILE_MAX_DP = 200
private val DETAIL_PREVIEW_TILE_PRESETS = listOf(64 to "小", 96 to "中", 136 to "大", 176 to "超大")

internal fun resolveManualPreviewTileSizeDp(settings: PtiloSettings): Float? =
    if (settings.artworkDetail.previewTileSizeMode == DetailPreviewTileSizeMode.MANUAL) {
        settings.artworkDetail.previewTileSizeDp.coerceIn(DETAIL_PREVIEW_TILE_MIN_DP, DETAIL_PREVIEW_TILE_MAX_DP).toFloat()
    } else null

internal data class ArtistWorksTilePlan(
    val columns: Int,
    val sizeDp: Float
)

/**
 * 画师更多作品缩略图布局计算：
 * - [manualTileSizeDp] 为 null 时（默认自动模式），按容器剩余宽度自适应列数与单图尺寸；
 * - [manualTileSizeDp] 非空时（手动模式），严格按用户指定尺寸（受容器宽度上限约束）计算列数与单图高度。
 */
internal fun artistWorksTilePlan(
    widthDp: Float,
    gridMode: Boolean,
    manualTileSizeDp: Float? = null,
    gapDp: Float = 8f
): ArtistWorksTilePlan {
    val safeWidth = widthDp.coerceAtLeast(DETAIL_PREVIEW_TILE_MIN_DP.toFloat())
    if (manualTileSizeDp != null) {
        val target = manualTileSizeDp.coerceIn(DETAIL_PREVIEW_TILE_MIN_DP.toFloat(), minOf(DETAIL_PREVIEW_TILE_MAX_DP.toFloat(), safeWidth))
        val cols = if (gridMode) {
            floor((safeWidth + gapDp) / (target + gapDp)).toInt().coerceAtLeast(1)
        } else 1
        return ArtistWorksTilePlan(columns = cols, sizeDp = target)
    }
    return if (gridMode) {
        val minTile = 86f
        val cols = floor((safeWidth + gapDp) / (minTile + gapDp)).toInt().coerceIn(2, 4)
        val sizeFromWidth = (safeWidth - (cols - 1) * gapDp) / cols
        ArtistWorksTilePlan(columns = cols, sizeDp = sizeFromWidth.coerceIn(86f, 136f))
    } else {
        val adaptiveSize = when {
            safeWidth >= 520f -> 88f
            safeWidth >= 360f -> 76f
            else -> 68f
        }
        ArtistWorksTilePlan(columns = 1, sizeDp = adaptiveSize)
    }
}

/** 分区标题右侧的缩略图尺寸触发胶囊：自动模式显示「自动」，手动模式高亮显示当前 dp。 */
@Composable
internal fun DetailPreviewTileSizeChip(
    settings: PtiloSettings,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isManual = settings.artworkDetail.previewTileSizeMode == DetailPreviewTileSizeMode.MANUAL
    val sizeDp = settings.artworkDetail.previewTileSizeDp.coerceIn(DETAIL_PREVIEW_TILE_MIN_DP, DETAIL_PREVIEW_TILE_MAX_DP)
    val label = if (isManual) "${sizeDp}dp" else "自动"
    val highlighted = expanded || isManual
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = if (highlighted) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        contentColor = if (highlighted) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        modifier = modifier.heightIn(min = 24.dp).semantics {
            contentDescription = if (isManual) "预览图尺寸：手动 $sizeDp dp，点击调整" else "预览图尺寸：自动适应，点击自定义"
        }
    ) {
        Text(
            text = label,
            style = typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

/**
 * 内联展开的预览图尺寸控制条（相关作品与作者作品共享）：
 * - 第一行：连通式双态胶囊切换「自动 / 手动」+ 当前模式说明；
 * - 拖拽滑块或点按预设时一步自动切入手动模式，减少额外切换点击。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailPreviewTileSizeControlBar(
    visible: Boolean,
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val detail = settings.artworkDetail
    val isManual = detail.previewTileSizeMode == DetailPreviewTileSizeMode.MANUAL
    val currentSize = detail.previewTileSizeDp.coerceIn(DETAIL_PREVIEW_TILE_MIN_DP, DETAIL_PREVIEW_TILE_MAX_DP)

    fun updateDetail(mode: DetailPreviewTileSizeMode, sizeDp: Int = currentSize) {
        onUpdateSettings(
            settings.copy(
                artworkDetail = detail.copy(
                    previewTileSizeMode = mode,
                    previewTileSizeDp = sizeDp.coerceIn(DETAIL_PREVIEW_TILE_MIN_DP, DETAIL_PREVIEW_TILE_MAX_DP)
                )
            )
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motionScheme.fastEffectsSpec()) + expandVertically(motionScheme.fastSpatialSpec()),
        exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec()),
        modifier = modifier
    ) {
        Surface(
            shape = shapes.large,
            color = colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        val autoSelected = !isManual
                        Surface(
                            onClick = { updateDetail(DetailPreviewTileSizeMode.AUTO) },
                            shape = RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                            color = if (autoSelected) colorScheme.primaryContainer else colorScheme.surfaceContainer,
                            contentColor = if (autoSelected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                            modifier = Modifier.height(28.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text("自动", style = typography.labelSmall)
                            }
                        }
                        Surface(
                            onClick = { updateDetail(DetailPreviewTileSizeMode.MANUAL) },
                            shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 999.dp, bottomEnd = 999.dp),
                            color = if (isManual) colorScheme.primaryContainer else colorScheme.surfaceContainer,
                            contentColor = if (isManual) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                            modifier = Modifier.height(28.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text("手动", style = typography.labelSmall)
                            }
                        }
                    }
                    Text(
                        text = if (isManual) "${currentSize} dp" else "按剩余空间自适应",
                        style = typography.labelSmall,
                        color = if (isManual) colorScheme.primary else colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Slider(
                    value = currentSize.toFloat(),
                    onValueChange = { raw ->
                        val snapped = ((raw / 4f).roundToInt() * 4).coerceIn(DETAIL_PREVIEW_TILE_MIN_DP, DETAIL_PREVIEW_TILE_MAX_DP)
                        updateDetail(DetailPreviewTileSizeMode.MANUAL, snapped)
                    },
                    valueRange = DETAIL_PREVIEW_TILE_MIN_DP.toFloat()..DETAIL_PREVIEW_TILE_MAX_DP.toFloat(),
                    modifier = Modifier.fillMaxWidth().height(28.dp)
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DETAIL_PREVIEW_TILE_PRESETS.forEach { (dpValue, label) ->
                        val selected = isManual && currentSize == dpValue
                        Surface(
                            onClick = { updateDetail(DetailPreviewTileSizeMode.MANUAL, dpValue) },
                            shape = CircleShape,
                            color = if (selected) colorScheme.secondaryContainer else colorScheme.surfaceContainer,
                            contentColor = if (selected) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
                            modifier = Modifier.height(24.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp)
                            ) {
                                Text("$label $dpValue", style = typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "预览图尺寸控制 · 360dp 自动模式", widthDp = 360)
@Composable
private fun PreviewDetailTileSizeControlAutoNarrow() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(Modifier.width(360.dp), color = colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailPreviewTileSizeControlBar(
                    visible = true,
                    settings = PtiloSettings(),
                    onUpdateSettings = {}
                )
            }
        }
    }
}

@Preview(name = "预览图尺寸控制 · 360dp 手动模式深色", widthDp = 360)
@Composable
private fun PreviewDetailTileSizeControlManualDark() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(Modifier.width(360.dp), color = colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailPreviewTileSizeControlBar(
                    visible = true,
                    settings = PtiloSettings(
                        artworkDetail = ArtworkDetailSettings(
                            previewTileSizeMode = DetailPreviewTileSizeMode.MANUAL,
                            previewTileSizeDp = 136
                        )
                    ),
                    onUpdateSettings = {}
                )
            }
        }
    }
}
