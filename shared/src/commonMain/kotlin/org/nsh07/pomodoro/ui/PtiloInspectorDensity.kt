package org.nsh07.pomodoro.ui

internal const val RELATED_PREVIEW_GAP_DP = 8
private const val RELATED_PREVIEW_MIN_WIDTH_DP = 72

internal fun showArtworkTabPicker(tabCount: Int, hideSingle: Boolean): Boolean =
    tabCount > 1 || (tabCount == 1 && !hideSingle)

internal fun relatedPreviewColumns(widthDp: Float): Int =
    ((widthDp + RELATED_PREVIEW_GAP_DP) / (RELATED_PREVIEW_MIN_WIDTH_DP + RELATED_PREVIEW_GAP_DP))
        .toInt().coerceIn(1, 5)
