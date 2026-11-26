package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.nsh07.pomodoro.ui.DiscoverChannel
import org.nsh07.pomodoro.ui.RankingPeriod
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.getNovelMarkers
import org.ptilo.core.application.loadNovelRecommendations
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.SearchSortType

enum class PtiloContentType(val label: String) {
    PICTURES("插画 / 漫画"), NOVELS("小说")
}

sealed interface NovelFeedSource {
    data object Recommended : NovelFeedSource
    data object New : NovelFeedSource
    data class Following(val restrict: String = "all") : NovelFeedSource
    data class Ranking(val mode: String, val date: String? = null) : NovelFeedSource
    data class Search(val query: String, val sort: SearchSortType) : NovelFeedSource
    data object Bookmarks : NovelFeedSource
    data object Markers : NovelFeedSource
    data object History : NovelFeedSource
    data class Author(val userId: Long) : NovelFeedSource
}

fun novelDiscoverSource(channel: DiscoverChannel, period: RankingPeriod, restrict: String = "all"): NovelFeedSource? =
    when (channel) {
        DiscoverChannel.RECOMMENDED -> NovelFeedSource.Recommended
        DiscoverChannel.NEW_ILLUSTS -> NovelFeedSource.New
        DiscoverChannel.FOLLOWING -> NovelFeedSource.Following(restrict)
        DiscoverChannel.RANKING -> NovelFeedSource.Ranking(period.apiMode)
        DiscoverChannel.MYPIXIV -> null // Pixiv has no parallel mypixiv novel endpoint.
    }

data class NovelFeedEntry(
    val novel: NovelSummaryDto,
    val markerPage: Int? = null,
    val fromHistory: Boolean = false
)

suspend fun PixivUseCases.fetchNovelFeed(source: NovelFeedSource, cursor: String?): FeedPage<NovelFeedEntry> {
    if (source == NovelFeedSource.Recommended) {
        val result = loadNovelRecommendations(cursor)
        return FeedPage(
            result.page.items.map { NovelFeedEntry(it) },
            result.page.nextCursor,
            result.rankingPreview.map { NovelFeedEntry(it) }
        )
    }
    if (source == NovelFeedSource.Markers) {
        val response = getNovelMarkers(limit = 100, cursor = cursor)
        check(response.ok) { response.error?.message ?: "读取小说书签失败" }
        val page = requireNotNull(response.data)
        return FeedPage(page.items.filterNot { it.marker.isCancelled }.map {
            NovelFeedEntry(it.novel, markerPage = it.marker.page)
        }, page.nextCursor)
    }
    if (source == NovelFeedSource.History) {
        val response = getBrowseHistory(limit = 1000)
        check(response.ok) { response.error?.message ?: "读取小说历史失败" }
        return FeedPage(response.data.orEmpty().filter { it.workType == "novel" }.map {
            NovelFeedEntry(
                NovelSummaryDto(
                    id = it.workId,
                    title = it.title,
                    authorId = it.authorId,
                    authorName = it.authorName,
                    textLength = 0,
                    totalBookmarks = 0,
                    isBookmarked = false,
                    tags = emptyList(),
                    coverUrl = it.coverUrl
                ),
                fromHistory = true
            )
        })
    }
    // Do not truncate a remote page: its cursor already points beyond every item it contains.
    val response = when (source) {
        NovelFeedSource.New -> getNewNovels(limit = 100, cursor = cursor)
        is NovelFeedSource.Following -> getFollowingNovels(source.restrict, limit = 100, cursor = cursor)
        is NovelFeedSource.Ranking -> getNovelRanking(source.mode, date = source.date, limit = 100, cursor = cursor)
        is NovelFeedSource.Search -> searchNovels(source.query, source.sort, limit = 100, cursor = cursor)
        NovelFeedSource.Bookmarks -> listNovelBookmarks(limit = 100, cursor = cursor)
        is NovelFeedSource.Author -> getUserNovels(source.userId, limit = 100, cursor = cursor)
        NovelFeedSource.Recommended, NovelFeedSource.Markers, NovelFeedSource.History -> error("Handled above")
    }
    check(response.ok) { response.error?.message ?: "小说加载失败" }
    val page = requireNotNull(response.data)
    return FeedPage(page.items.map { NovelFeedEntry(it) }, page.nextCursor)
}

/** Distinguishes a local import from a closed reader (both otherwise have a null novel id). */
data class NovelReaderTarget(val novelId: Long?, val accountId: Long?, val markerPage: Int? = null)

class NovelReaderRouter {
    var target by androidx.compose.runtime.mutableStateOf<NovelReaderTarget?>(null)
        private set

    fun open(novelId: Long?, accountId: Long?, markerPage: Int? = null) { target = NovelReaderTarget(novelId, accountId, markerPage) }
    fun close() { target = null }
    fun resetAccount(accountId: Long?) { if (target?.accountId != accountId) close() }
}
