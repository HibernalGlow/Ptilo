package org.nsh07.pomodoro.ui

import org.ptilo.core.contracts.IllustSummaryDto

internal data class SocialFeedRow(val anchorIndex: Int, val partnerIndex: Int? = null)

/** Group all eligible singles in the loaded snapshot, without moving full posts relative to each other. */
internal fun <T> groupSocialFeedRows(
    items: List<T>,
    illustOf: (T) -> IllustSummaryDto?
): List<SocialFeedRow> = buildList {
    var pendingRow: Int? = null
    items.forEachIndexed { index, item ->
        val illust = illustOf(item)
        if (illust == null || !isMergeableSinglePost(illust)) {
            add(SocialFeedRow(index))
        } else {
            val row = pendingRow
            if (row == null) {
                pendingRow = size
                add(SocialFeedRow(index))
            } else {
                set(row, get(row).copy(partnerIndex = index))
                pendingRow = null
            }
        }
    }
}

internal fun isMergeableSinglePost(illust: IllustSummaryDto): Boolean =
    illust.pageCount == 1 && resolveIllustMediaUrls(illust).size == 1
