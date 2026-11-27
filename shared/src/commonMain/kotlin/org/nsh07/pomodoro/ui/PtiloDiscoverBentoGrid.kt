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
import org.ptilo.core.domain.CardInfoStyle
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
 * 整行恰好铺满可用宽度。同时受最小卡片宽度与单行最大列数约束，避免底部信息栏模式下窄卡被挤压变形。
 *
 * 末行保持自然比例不做拉伸，避免结尾出现不成比例的大卡片。
 */
internal fun buildBentoRows(
    illusts: List<IllustSummaryDto>,
    settings: PtiloSettings,
    maxWidth: Dp,
    targetImageHeight: Dp,
    gap: Dp,
    maxRows: Int,
    minCardWidth: Dp = 0.dp
): List<BentoRow> {
    if (illusts.isEmpty() || maxRows <= 0 || maxWidth <= 0.dp || targetImageHeight <= 0.dp) return emptyList()

    val rows = ArrayList<BentoRow>(maxRows)
    val pending = ArrayList<Pair<IllustSummaryDto, Float>>()
    var pendingRawWidth = 0f
    val maxItemsPerRow = if (minCardWidth > 0.dp) {
        ((maxWidth.value + gap.value) / (minCardWidth.value + gap.value)).toInt().coerceAtLeast(2)
    } else Int.MAX_VALUE

    fun commitRow(scale: Float) {
        if (pending.isEmpty()) return
        val safeScale = if (scale.isFinite() && scale > 0.05f) scale else 1f
        rows += BentoRow(
            cells = pending.map { (illust, ratio) ->
                val safeRatio = if (ratio.isFinite() && ratio > 0.05f) ratio else 1f
                BentoCell(illust, (targetImageHeight.value * safeRatio * safeScale).dp.coerceAtLeast(1.dp))
            },
            imageHeight = (targetImageHeight.value * safeScale).dp.coerceAtLeast(1.dp)
        )
        pending.clear()
        pendingRawWidth = 0f
    }

    fun scaleFor(rawWidth: Float, count: Int): Float {
        val available = (maxWidth - gap * (count - 1)).value
        val candidate = if (rawWidth.isFinite() && rawWidth > 0f && available > 0f) available / rawWidth else 1f
        return if (candidate.isFinite() && candidate > 0.05f) candidate else 1f
    }

    for (illust in illusts) {
        val rawRatio = ptiloIllustAspectRatio(illust, settings.cardAspectMode)
        val ratio = if (rawRatio.isFinite() && rawRatio > 0.05f) rawRatio else 1f
        val itemRawWidth = targetImageHeight.value * ratio

        if (pending.isNotEmpty() && minCardWidth > 0.dp) {
            val nextCount = pending.size + 1
            val nextRawWidth = pendingRawWidth + itemRawWidth
            val nextScale = scaleFor(nextRawWidth, nextCount).coerceAtMost(1f)
            val minResultWidth = (pending.minOf { targetImageHeight.value * it.second }.coerceAtMost(itemRawWidth)) * nextScale
            if (nextCount > maxItemsPerRow || (nextRawWidth + gap.value * (nextCount - 1) >= maxWidth.value && minResultWidth < minCardWidth.value)) {
                commitRow(scaleFor(pendingRawWidth, pending.size))
                if (rows.size >= maxRows) break
            }
        }

        pending += illust to ratio
        pendingRawWidth += itemRawWidth

        val projected = pendingRawWidth + gap.value * (pending.size - 1)
        if (projected >= maxWidth.value || pending.size >= maxItemsPerRow) {
            commitRow(scaleFor(pendingRawWidth, pending.size))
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
    val isBelowInfo = settings.cardInfoStyle == CardInfoStyle.BELOW
    val targetImageHeight = when (windowTier) {
        PtiloWindowTier.PHONE -> if (isBelowInfo) 164.dp else 136.dp
        PtiloWindowTier.TABLET -> if (isBelowInfo) 168.dp else 150.dp
        PtiloWindowTier.DESKTOP -> if (isBelowInfo) 180.dp else 168.dp
    }
    val minCardWidth = when (windowTier) {
        PtiloWindowTier.PHONE -> if (isBelowInfo) 136.dp else 104.dp
        PtiloWindowTier.TABLET -> if (isBelowInfo) 154.dp else 124.dp
        PtiloWindowTier.DESKTOP -> if (isBelowInfo) 164.dp else 132.dp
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
        val rows = remember(maxWidth, illusts, settings.cardAspectMode, settings.cardInfoStyle, targetImageHeight, minCardWidth, gap, maxRows) {
            buildBentoRows(illusts, settings, maxWidth, targetImageHeight, gap, maxRows, minCardWidth)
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
