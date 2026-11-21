package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto

internal fun QuickReviewPreferences.startImagePage(
    work: IllustSummaryDto, mark: QuickReviewWorkState?, bookmarked: Boolean = work.isBookmarked
): Int? {
    val saved = mark ?: QuickReviewWorkState(work.id)
    val state = if (bookmarked && !saved.ignoreBookmarkRead) saved.withSeenPage(0) else saved
    if (state.status == QuickReviewReadState.SKIPPED) return null
    if (!filterRead) return 0
    if (!includePartialImages && state.hasSeenCover) return null
    return state.firstUnseen(work)
}

internal fun QuickReviewPreferences.acceptsImage(
    work: IllustSummaryDto, mark: QuickReviewWorkState?, bookmarked: Boolean = work.isBookmarked
): Boolean = startImagePage(work, mark, bookmarked || work.isBookmarked) != null

internal fun QuickReviewPreferences.acceptsNovel(
    novel: NovelSummaryDto, mark: QuickReviewWorkState?, bookmarked: Boolean = novel.isBookmarked
): Boolean = mark?.status != QuickReviewReadState.SKIPPED &&
    (!filterRead || (!((bookmarked || novel.isBookmarked) && mark?.ignoreBookmarkRead != true) && mark?.hasSeenCover != true))

internal val QuickReviewWorkState.hasSeenCover: Boolean
    get() = status == QuickReviewReadState.READ || 0 in seenPages ||
        (status == QuickReviewReadState.VIEWED && seenPages.isEmpty())

/** Novel batches retain real novel DTOs. The existing gallery only needs these cover fields. */
internal fun NovelSummaryDto.reviewCover() = IllustSummaryDto(
    id = id, title = title, authorId = authorId, authorName = authorName,
    width = 2, height = 3, pageCount = 1, totalBookmarks = totalBookmarks, totalViews = 0,
    isBookmarked = isBookmarked, isAi = false, isR18 = false, tags = tags, previewUrl = coverUrl
)
