package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure decision rule for whether the desktop/tablet search bar should promote itself
 * to a dedicated full-width row.
 *
 * Includes a hysteresis band when collapsing back to a single row so typing or backspacing
 * near the width threshold never flickers between 1-row and 2-row layouts.
 */
internal fun shouldPromoteSearchBarToOwnRow(
    inlineBarWidthPx: Int,
    requiredBarWidthPx: Int,
    currentlySplit: Boolean,
    collapseHysteresisPx: Int
): Boolean {
    if (inlineBarWidthPx <= 0) return true
    val effectiveAvailable = if (currentlySplit) {
        (inlineBarWidthPx - collapseHysteresisPx).coerceAtLeast(0)
    } else {
        inlineBarWidthPx
    }
    return requiredBarWidthPx > effectiveAvailable
}

/**
 * Adaptive toolbar for Tablet/Desktop search:
 * - Keeps `[tabs] [searchBar] [actions]` on a single compact row when there is comfortable
 *   room for the current query text and bar controls.
 * - Automatically promotes `[searchBar]` to its own full-width second row when the window is
 *   tight or the query would be clipped, while keeping `[searchBar]` in the same composition
 *   slot so `BasicTextField` never loses focus, cursor position, or CJK IME composition state.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloAdaptiveSearchToolbar(
    query: String,
    showSavePresetButton: Boolean,
    modifier: Modifier = Modifier,
    horizontalGap: Dp = 10.dp,
    verticalGap: Dp = 8.dp,
    minInputWidth: Dp = 140.dp,
    textTailBuffer: Dp = 24.dp,
    collapseHysteresis: Dp = 28.dp,
    tabs: @Composable () -> Unit,
    searchBar: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 32)
    val inputStyle = typography.bodyMedium
    val presetLabelStyle = typography.labelMedium
    val searchLabelStyle = typography.labelLarge

    val measuredQueryWidthPx = remember(query, inputStyle) {
        if (query.isEmpty()) {
            0
        } else {
            textMeasurer.measure(
                text = query,
                style = inputStyle,
                maxLines = 1,
                softWrap = false
            ).size.width
        }
    }
    val presetButtonLabelPx = remember(showSavePresetButton, presetLabelStyle) {
        if (!showSavePresetButton) {
            0
        } else {
            textMeasurer.measure(
                text = "存为预设",
                style = presetLabelStyle,
                maxLines = 1,
                softWrap = false
            ).size.width
        }
    }
    val searchButtonLabelPx = remember(searchLabelStyle) {
        textMeasurer.measure(
            text = "搜索",
            style = searchLabelStyle,
            maxLines = 1,
            softWrap = false
        ).size.width
    }

    val requiredBarWidthPx = with(density) {
        // Row start(14) + leading icon(18) + gap(8) + gap before Search(8) + Search padding(32) + end(5)
        val baseChromePx = (14.dp + 18.dp + 8.dp + 8.dp + 32.dp + 5.dp).toPx() + searchButtonLabelPx
        // Clear icon button(28) + gap(8)
        val clearChromePx = if (query.isNotEmpty()) (28.dp + 8.dp).toPx() else 0f
        // Save preset tonal button horizontal padding(24) + label + gap(8)
        val presetChromePx = if (showSavePresetButton) {
            (24.dp + 8.dp).toPx() + presetButtonLabelPx
        } else {
            0f
        }
        val desiredInputPx = max(
            minInputWidth.toPx(),
            measuredQueryWidthPx + textTailBuffer.toPx()
        )
        (baseChromePx + clearChromePx + presetChromePx + desiredInputPx).roundToInt()
    }

    val horizontalGapPx = with(density) { horizontalGap.roundToPx() }
    val verticalGapPx = with(density) { verticalGap.roundToPx() }
    val collapseHysteresisPx = with(density) { collapseHysteresis.roundToPx() }
    val splitState = remember { booleanArrayOf(false) }

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = motionScheme.fastSpatialSpec()),
        content = {
            Box { tabs() }
            Box { searchBar() }
            Box { actions() }
        }
    ) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val tabsPlaceable = measurables[0].measure(loose)
        val actionsPlaceable = measurables[2].measure(loose)
        val hasActions = actionsPlaceable.width > 0
        val gapCount = if (hasActions) 2 else 1
        val inlineBarWidth = (maxWidth - tabsPlaceable.width - actionsPlaceable.width - horizontalGapPx * gapCount)
            .coerceAtLeast(0)

        val shouldSplit = shouldPromoteSearchBarToOwnRow(
            inlineBarWidthPx = inlineBarWidth,
            requiredBarWidthPx = requiredBarWidthPx,
            currentlySplit = splitState[0],
            collapseHysteresisPx = collapseHysteresisPx
        )
        splitState[0] = shouldSplit

        if (!shouldSplit) {
            val barPlaceable = measurables[1].measure(
                Constraints.fixedWidth(inlineBarWidth).copy(minHeight = 0, maxHeight = constraints.maxHeight)
            )
            val rowHeight = maxOf(tabsPlaceable.height, barPlaceable.height, actionsPlaceable.height)
            layout(maxWidth, rowHeight) {
                tabsPlaceable.placeRelative(0, (rowHeight - tabsPlaceable.height) / 2)
                barPlaceable.placeRelative(
                    tabsPlaceable.width + horizontalGapPx,
                    (rowHeight - barPlaceable.height) / 2
                )
                if (hasActions) {
                    actionsPlaceable.placeRelative(
                        (maxWidth - actionsPlaceable.width).coerceAtLeast(0),
                        (rowHeight - actionsPlaceable.height) / 2
                    )
                }
            }
        } else {
            val barPlaceable = measurables[1].measure(
                Constraints.fixedWidth(maxWidth).copy(minHeight = 0, maxHeight = constraints.maxHeight)
            )
            val topRowHeight = maxOf(tabsPlaceable.height, actionsPlaceable.height)
            val totalHeight = topRowHeight + verticalGapPx + barPlaceable.height
            layout(maxWidth, totalHeight) {
                tabsPlaceable.placeRelative(0, (topRowHeight - tabsPlaceable.height) / 2)
                if (hasActions) {
                    actionsPlaceable.placeRelative(
                        (maxWidth - actionsPlaceable.width).coerceAtLeast(0),
                        (topRowHeight - actionsPlaceable.height) / 2
                    )
                }
                barPlaceable.placeRelative(0, topRowHeight + verticalGapPx)
            }
        }
    }
}
