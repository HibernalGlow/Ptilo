package org.nsh07.pomodoro.ui

import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.infrastructure.network.shaft.ShaftDiscoverClient

/** Keep the browser and recall adapter on the same endpoints, filters, and fallback order. */
internal class PtiloDiscoverWorkShelf private constructor(
    private val pixivPath: String,
    private val shaftPath: String? = null,
    private val loadPixiv: suspend (PixivUseCases, Int, String?) -> PtiloResponse<PagedResult<IllustSummaryDto>>
) {
    suspend fun load(
        pixiv: PixivUseCases,
        limit: Int,
        cursor: String?,
        validateCursor: (String?, String) -> Unit = { _, _ -> },
        fetchRankings: suspend (String) -> List<IllustSummaryDto> = { ShaftDiscoverClient.fetchRankings(it) }
    ): PtiloResponse<PagedResult<IllustSummaryDto>> {
        if (cursor == null && shaftPath != null) {
            val items = fetchRankings(shaftPath)
            if (items.isNotEmpty()) return PtiloResponse.success(data = PagedResult(items.take(limit)))
        }
        validateCursor(cursor, pixivPath)
        return loadPixiv(pixiv, limit, cursor)
    }

    companion object {
        private fun newWorks(type: String) = PtiloDiscoverWorkShelf("/v1/illust/new") { pixiv, limit, cursor ->
            pixiv.getNewIllusts(contentType = type, limit = limit, cursor = cursor)
        }

        private fun ranking(path: String, mode: String, useRankingFeed: Boolean = false) =
            PtiloDiscoverWorkShelf("/v1/illust/ranking", path) { pixiv, limit, cursor ->
                if (useRankingFeed) pixiv.getRankingFeed(mode = mode, limit = limit, cursor = cursor)
                else pixiv.getHomeFeed(mode = mode, limit = limit, cursor = cursor)
            }

        private val shelves = mapOf(
            ShaftDiscoverSubChannel.LATEST to newWorks("illust"),
            ShaftDiscoverSubChannel.RECOMMENDED_MANGA to newWorks("manga"),
            ShaftDiscoverSubChannel.NICE_FRIENDS to PtiloDiscoverWorkShelf("/v2/illust/mypixiv") { pixiv, limit, cursor ->
                pixiv.getNiceFriendIllusts(limit = limit, cursor = cursor)
            },
            ShaftDiscoverSubChannel.RECENT_HOT to ranking("api/v1/recent/works", "day"),
            ShaftDiscoverSubChannel.SITE_RECOMMEND to ranking("api/v1/trending/works?window=month", "month", useRankingFeed = true),
            ShaftDiscoverSubChannel.VIEW_RANK to ranking("api/v1/discover/most-viewed", "day"),
            ShaftDiscoverSubChannel.BOOKMARK_RANK to ranking("api/v1/discover/most-bookmarked", "week"),
            ShaftDiscoverSubChannel.AI_RANK to ranking("api/v1/discover/most-bookmarked?ai=only", "day"),
            ShaftDiscoverSubChannel.YEAR_RANK to ranking("api/v1/discover/most-bookmarked?year=2024", "month"),
            ShaftDiscoverSubChannel.WALLPAPER_RANK to ranking("api/v1/trending/works?type=illust&window=month", "week_original"),
            ShaftDiscoverSubChannel.SERIES_RANK to ranking("api/v1/discover/series", "day"),
            ShaftDiscoverSubChannel.MONTH_RANK to ranking("api/v1/discover/most-bookmarked?window=month", "month"),
            ShaftDiscoverSubChannel.SFW_RANK to ranking("api/v1/discover/most-bookmarked?r18=exclude", "day"),
            ShaftDiscoverSubChannel.UGOIRA_RANK to ranking("api/v1/trending/works?type=ugoira", "day"),
            ShaftDiscoverSubChannel.TAG_RANK to ranking("api/v1/discover/most-bookmarked", "day")
        )

        fun forChannel(channel: ShaftDiscoverSubChannel?): PtiloDiscoverWorkShelf? = shelves[channel]
    }
}
