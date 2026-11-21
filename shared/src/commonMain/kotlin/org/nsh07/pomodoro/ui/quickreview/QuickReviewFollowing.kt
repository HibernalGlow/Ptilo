package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult

internal fun QuickReviewWorkState.withSeenPage(page: Int) = copy(
    status = if (status == QuickReviewReadState.UNREAD) QuickReviewReadState.VIEWED else status,
    ignoreBookmarkRead = false,
    seenPages = if (seenPages.isEmpty() && status == QuickReviewReadState.VIEWED) setOf(0, page) else seenPages + page
)

internal val IllustSummaryDto.reviewPageCount: Int get() = maxOf(1, pageCount, pageUrls.size)

internal fun QuickReviewWorkState.firstUnseen(work: IllustSummaryDto): Int? {
    if (status == QuickReviewReadState.READ || status == QuickReviewReadState.SKIPPED) return null
    // A pre-page-tracking VIEWED mark meant the work was opened, not that every image was read.
    return (0 until work.reviewPageCount).firstOrNull { it !in seenPages &&
        !(it == 0 && seenPages.isEmpty() && status == QuickReviewReadState.VIEWED) }
}

internal fun QuickReviewWorkState.displayStatus(work: IllustSummaryDto): QuickReviewReadState {
    val effective = if (work.isBookmarked && !ignoreBookmarkRead) withSeenPage(0) else this
    return if (effective.status == QuickReviewReadState.VIEWED && effective.firstUnseen(work) == null)
        QuickReviewReadState.READ else effective.status
}

internal suspend fun collectUnseenFollowing(
    limit: Int,
    marks: Map<Long, QuickReviewWorkState>,
    preferences: QuickReviewPreferences = QuickReviewPreferences(),
    load: suspend (String?) -> PagedResult<IllustSummaryDto>
): List<IllustSummaryDto> = collectReviewWorks(limit, IllustSummaryDto::id, { preferences.acceptsImage(it, marks[it.id]) }, load)

internal suspend fun <T> collectReviewWorks(
    limit: Int, id: (T) -> Long, accepts: (T) -> Boolean, load: suspend (String?) -> PagedResult<T>
): List<T> {
    val works = linkedMapOf<Long, T>()
    val cursors = mutableSetOf<String>()
    var cursor: String? = null
    while (works.size < limit) {
        val page = load(cursor)
        for (work in page.items) {
            val workId = id(work)
            if (workId !in works && accepts(work)) {
                works[workId] = work
                if (works.size == limit) break
            }
        }
        cursor = page.nextCursor?.takeIf { it.isNotBlank() && cursors.add(it) } ?: break
    }
    return works.values.toList()
}
