package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.IllustSummaryDto

@Serializable
enum class QuickReviewLayout { GRID, FOCUSED }

@Serializable
enum class QuickReviewSource { FOLLOWING, BOOKMARKS, HISTORY, BOTH }

@Serializable
enum class QuickReviewMedia { ILLUSTRATIONS, NOVELS, BOTH }

@Serializable
data class QuickReviewPreferences(
    val layout: QuickReviewLayout = QuickReviewLayout.GRID,
    val source: QuickReviewSource = QuickReviewSource.FOLLOWING,
    val batchSize: Int = 100,
    val filterRead: Boolean = true,
    val includePartialImages: Boolean = true,
    val media: QuickReviewMedia = QuickReviewMedia.ILLUSTRATIONS,
    /** When false, tapping a work records a view but stays in the review batch. */
    val openDetailOnImageTap: Boolean = true
) {
    internal val limit: Int get() = if (batchSize == 0) Int.MAX_VALUE else batchSize.coerceAtLeast(1)
    internal fun normalized() = copy(batchSize = batchSize.coerceAtLeast(0))
}

internal fun QuickReviewPreferences.batchItems(
    bookmarks: List<IllustSummaryDto>,
    history: List<IllustSummaryDto>,
    marks: Map<Long, QuickReviewWorkState> = emptyMap()
): List<IllustSummaryDto> = candidates(bookmarks, history, IllustSummaryDto::id)
    .filter { acceptsImage(it, marks[it.id], bookmarked = source == QuickReviewSource.BOOKMARKS) }
    .take(limit).toList()

internal fun <T> QuickReviewPreferences.candidates(
    bookmarks: List<T>, history: List<T>, id: (T) -> Long
): Sequence<T> = when (source) {
    QuickReviewSource.FOLLOWING -> error("Following uses paged selection")
    QuickReviewSource.BOOKMARKS -> bookmarks.asSequence()
    QuickReviewSource.HISTORY -> history.asSequence()
    QuickReviewSource.BOTH -> sequence {
        val bookmarkedById = bookmarks.associateBy(id)
        // Give both sources a chance even when either alone can fill the batch.
        repeat(maxOf(bookmarks.size, history.size)) { index ->
            bookmarks.getOrNull(index)?.let { yield(it) }
            history.getOrNull(index)?.let { yield(bookmarkedById[id(it)] ?: it) }
        }
    }
}.distinctBy(id)

internal fun IllustSummaryDto.reviewPageUrls(): List<String> =
    pageUrls.filter { it.isNotBlank() }.ifEmpty { listOfNotNull(previewUrl.takeIf { it.isNotBlank() }) }

internal fun IllustSummaryDto.needsReviewPages(): Boolean =
    !isUgoira && (pageCount > reviewPageUrls().size || (width == 0 && pageUrls.isEmpty()))
