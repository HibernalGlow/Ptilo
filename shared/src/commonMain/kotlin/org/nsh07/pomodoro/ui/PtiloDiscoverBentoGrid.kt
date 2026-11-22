package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

internal data class BentoCell(
    val illust: IllustSummaryDto,
    val width: Dp
)

internal data class BentoRow(
    val cells: List<BentoCell>,
    val imageHeight: Dp
)

/**
 * 两端对齐（justified）bento 排布：同一行的图片等高，格子宽度按作品真实宽高比分配，
 * 整行恰好铺满可用宽度。相比固定宽度卡片，同一行里不再出现「矮卡下方大片留白」。
 *
 * 末行保持自然比例不做拉伸，避免结尾出现不成比例的大卡片。
 */
internal fun buildBentoRows(
    illusts: List<IllustSummaryDto>,
    settings: PtiloSettings,
    maxWidth: Dp,
    targetImageHeight: Dp,
    gap: Dp,
    maxRows: Int
): List<BentoRow> {
    if (illusts.isEmpty() || maxRows <= 0 || maxWidth <= 0.dp || targetImageHeight <= 0.dp) return emptyList()

    val rows = ArrayList<BentoRow>(maxRows)
    val pending = ArrayList<Pair<IllustSummaryDto, Float>>()
    var pendingRawWidth = 0f

    fun commitRow(scale: Float) {
        rows += BentoRow(
            cells = pending.map { (illust, ratio) ->
                BentoCell(illust, (targetImageHeight.value * ratio * scale).dp)
            },
            imageHeight = (targetImageHeight.value * scale).dp
        )
        pending.clear()
        pendingRawWidth = 0f
    }

    for (illust in illusts) {
        val ratio = ptiloIllustAspectRatio(illust, settings.cardAspectMode)
        pending += illust to ratio
        pendingRawWidth += targetImageHeight.value * ratio

        val projected = pendingRawWidth + gap.value * (pending.size - 1)
        if (projected >= maxWidth.value) {
            val available = (maxWidth - gap * (pending.size - 1)).value
            val scale = if (pendingRawWidth > 0f && available > 0f) available / pendingRawWidth else 1f
            commitRow(scale)
            if (rows.size >= maxRows) break
        }
    }

    if (rows.size < maxRows && pending.isNotEmpty()) commitRow(1f)
    return rows
}

/**
 * 发现页三个插画 shelf 共用的 bento 网格。视觉与交互完全交给 [PtiloIllustMasonryCard]，
 * 这里只决定「每个格子分到多宽、哪些作品排在同一行」。
 */
@Composable
internal fun PtiloDiscoverBentoGrid(
    illusts: List<IllustSummaryDto>,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    modifier: Modifier = Modifier
) {
    val targetImageHeight = when (windowTier) {
        PtiloWindowTier.PHONE -> 132.dp
        PtiloWindowTier.TABLET -> 150.dp
        PtiloWindowTier.DESKTOP -> 168.dp
    }
    val gap = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        else -> 10.dp
    }
    val maxRows = when (windowTier) {
        PtiloWindowTier.DESKTOP -> 3
        else -> 2
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val rows = remember(maxWidth, illusts, settings.cardAspectMode, targetImageHeight, gap, maxRows) {
            buildBentoRows(illusts, settings, maxWidth, targetImageHeight, gap, maxRows)
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.Top
                ) {
                    row.cells.forEach { cell ->
                        Box(Modifier.width(cell.width)) {
                            PtiloIllustMasonryCard(
                                illust = cell.illust,
                                settings = settings,
                                selected = false,
                                onClick = { onSelectIllust(cell.illust) },
                                onDownload = { onQuickDownload(cell.illust) }
                            )
                        }
                    }
                }
            }
        }
    }
}
