package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult

private const val MAX_BOOKMARK_PAGES = 10
private val bookmarkCursor = Regex("(?:[?&])max_bookmark_id=([0-9]+)(?:[&#]|$)")

internal suspend fun collectReviewBookmarks(
    limit: Int,
    loadPage: suspend (maxBookmarkId: Long?) -> PagedResult<IllustSummaryDto>
): List<IllustSummaryDto> {
    val works = linkedMapOf<Long, IllustSummaryDto>()
    val seenCursors = mutableSetOf<Long>()
    var cursor: Long? = null
    repeat(MAX_BOOKMARK_PAGES) {
        if (works.size >= limit) return works.values.toList()
        val page = loadPage(cursor)
        for (work in page.items) {
            if (work.id !in works) works[work.id] = work
            if (works.size >= limit) return works.values.toList()
        }
        // Use only the cursor value; the gateway constructs the request URL itself.
        val next = page.nextCursor?.let(bookmarkCursor::find)?.groupValues?.get(1)?.toLongOrNull()
        if (next == null || !seenCursors.add(next)) return works.values.toList()
        cursor = next
    }
    return works.values.toList()
}
