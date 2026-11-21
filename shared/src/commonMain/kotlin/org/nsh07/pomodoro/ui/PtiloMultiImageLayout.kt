package org.nsh07.pomodoro.ui

import org.ptilo.core.contracts.IllustSummaryDto

internal const val MAX_SOCIAL_GRID_IMAGES = 4

/**
 * Resolves media already present in a list response. Older Shaft responses only contain
 * previewUrl, so the social feed always has a safe single-image fallback.
 */
internal fun resolveIllustMediaUrls(illust: IllustSummaryDto): List<String> =
    (illust.pageUrls.ifEmpty { listOf(illust.previewUrl) })
        .filter(String::isNotBlank)
        .distinct()

internal fun socialGridMediaUrls(illust: IllustSummaryDto): List<String> =
    resolveIllustMediaUrls(illust).take(MAX_SOCIAL_GRID_IMAGES)

internal fun socialGridRemainingCount(illust: IllustSummaryDto): Int =
    (resolveIllustMediaUrls(illust).size - MAX_SOCIAL_GRID_IMAGES).coerceAtLeast(0)

internal fun socialTiledMediaUrls(illust: IllustSummaryDto): List<String> =
    resolveIllustMediaUrls(illust)

internal fun illustMediaAspectRatio(illust: IllustSummaryDto): Float =
    if (illust.width > 0 && illust.height > 0) {
        (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.58f, 1.85f)
    } else {
        0.82f
    }
