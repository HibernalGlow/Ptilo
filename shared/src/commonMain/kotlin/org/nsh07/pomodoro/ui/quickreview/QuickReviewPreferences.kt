package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.IllustSummaryDto

@Serializable
enum class QuickReviewLayout { GRID, FOCUSED }

@Serializable
enum class QuickReviewSource { BOTH, BOOKMARKS, HISTORY }

@Serializable
data class QuickReviewPreferences(
    val layout: QuickReviewLayout = QuickReviewLayout.GRID,
    val source: QuickReviewSource = QuickReviewSource.BOTH,
    val batchSize: Int = 100
) {
    internal fun normalized() = copy(batchSize = batchSize.coerceIn(1, 100))
}

internal fun QuickReviewPreferences.batchItems(
    bookmarks: List<IllustSummaryDto>,
    history: List<IllustSummaryDto>
): List<IllustSummaryDto> {
    val bookmarkedById = bookmarks.associateBy { it.id }
    val candidates = when (source) {
        QuickReviewSource.BOOKMARKS -> bookmarks
        QuickReviewSource.HISTORY -> history
        QuickReviewSource.BOTH -> buildList {
            // Give both sources a chance to appear, even when the batch is smaller than either source.
            repeat(maxOf(bookmarks.size, history.size)) { index ->
                bookmarks.getOrNull(index)?.let(::add)
                history.getOrNull(index)?.let { add(bookmarkedById[it.id] ?: it) }
            }
        }
    }
    return candidates.distinctBy { it.id }.take(normalized().batchSize)
}

internal fun IllustSummaryDto.reviewPageUrls(): List<String> =
    pageUrls.filter { it.isNotBlank() }.ifEmpty { listOfNotNull(previewUrl.takeIf { it.isNotBlank() }) }

internal fun IllustSummaryDto.needsReviewPages(): Boolean =
    !isUgoira && (pageCount > reviewPageUrls().size || (width == 0 && pageUrls.isEmpty()))
