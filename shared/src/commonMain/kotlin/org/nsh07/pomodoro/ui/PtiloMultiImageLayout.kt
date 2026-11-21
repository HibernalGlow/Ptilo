package org.nsh07.pomodoro.ui

import org.ptilo.core.contracts.IllustSummaryDto

internal const val INITIAL_SOCIAL_GRID_IMAGES = 4

/** Uses the cover for single-page works and for older snapshots missing all page URLs. */
internal fun resolveIllustMediaUrls(illust: IllustSummaryDto): List<String> {
    val pages = illust.pageUrls.filter(String::isNotBlank).distinct()
    val cover = illust.previewUrl.takeIf(String::isNotBlank)
    return when {
        cover == null -> pages
        illust.pageCount <= 1 && pages.size <= 1 -> listOf(cover)
        else -> pages.ifEmpty { listOf(cover) }
    }
}

internal fun socialPostSpan(illust: IllustSummaryDto, maxLineSpan: Int): Int =
    if (illust.pageCount > 1 || resolveIllustMediaUrls(illust).size > 1) maxLineSpan else 1

internal fun illustMediaAspectRatio(illust: IllustSummaryDto): Float =
    if (illust.width > 0 && illust.height > 0) {
        (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.58f, 1.85f)
    } else {
        0.82f
    }
