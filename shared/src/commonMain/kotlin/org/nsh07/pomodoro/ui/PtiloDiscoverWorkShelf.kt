package org.nsh07.pomodoro.ui

import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.infrastructure.network.shaft.ShaftDiscoverClient
import org.ptilo.infrastructure.network.shaft.ShaftWorkPage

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
        fetchRankings: suspend (String) -> List<IllustSummaryDto> = { ShaftDiscoverClient.fetchRankings(it) },
        fetchRankingsPage: suspend (String) -> ShaftWorkPage = { ShaftDiscoverClient.fetchRankingsPage(it) }
    ): PtiloResponse<PagedResult<IllustSummaryDto>> {
        if (cursor != null && cursor.startsWith(SHAFT_CURSOR_PREFIX)) {
            val nextUrl = cursor.removePrefix(SHAFT_CURSOR_PREFIX)
            val page = fetchRankingsPage(nextUrl)
            return PtiloResponse.success(
                data = PagedResult(
                    items = page.items.take(limit),
                    nextCursor = page.nextUrl?.let { "$SHAFT_CURSOR_PREFIX$it" }
                )
            )
        }
        if (cursor == null && shaftPath != null) {
            val page = fetchRankingsPage(shaftPath)
            if (page.items.isNotEmpty()) {
                return PtiloResponse.success(
                    data = PagedResult(
                        items = page.items.take(limit),
                        nextCursor = page.nextUrl?.let { "$SHAFT_CURSOR_PREFIX$it" }
                    )
                )
            }
            val legacyItems = fetchRankings(shaftPath)
            if (legacyItems.isNotEmpty()) {
                return PtiloResponse.success(data = PagedResult(legacyItems.take(limit)))
            }
        }
        validateCursor(cursor, pixivPath)
        return loadPixiv(pixiv, limit, cursor)
    }

    companion object {
        internal const val SHAFT_CURSOR_PREFIX = "shaft-url:"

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
            ShaftDiscoverSubChannel.RECENT_HOT to ranking(ShaftDiscoverClient.buildRecentWorksPath(type = "illust"), "day"),
            ShaftDiscoverSubChannel.SITE_RECOMMEND to ranking(ShaftDiscoverClient.buildTrendingWorksPath(type = "illust", window = "month"), "month", useRankingFeed = true),
            ShaftDiscoverSubChannel.VIEW_RANK to ranking("api/v1/discover/most-viewed?type=illust&limit=30", "day"),
            ShaftDiscoverSubChannel.BOOKMARK_RANK to ranking(ShaftDiscoverClient.buildMostBookmarkedPath(type = "illust"), "week"),
            ShaftDiscoverSubChannel.AI_RANK to ranking(ShaftDiscoverClient.buildMostBookmarkedPath(type = "illust", ai = "only"), "day"),
            ShaftDiscoverSubChannel.YEAR_RANK to ranking(ShaftDiscoverClient.buildMostBookmarkedPath(type = "illust"), "month"),
            ShaftDiscoverSubChannel.WALLPAPER_RANK to ranking("api/v1/discover/wallpapers?screen=phone&limit=30", "week_original"),
            ShaftDiscoverSubChannel.MONTH_RANK to ranking(ShaftDiscoverClient.buildMostBookmarkedPath(type = "illust"), "month"),
            ShaftDiscoverSubChannel.SFW_RANK to ranking(ShaftDiscoverClient.buildMostBookmarkedPath(type = "illust", restrict = "sfw"), "day"),
            ShaftDiscoverSubChannel.UGOIRA_RANK to ranking(ShaftDiscoverClient.buildMostBookmarkedPath(type = "illust", tag = ShaftDiscoverClient.UGOIRA_TAG), "day"),
            ShaftDiscoverSubChannel.TAG_RANK to ranking(ShaftDiscoverClient.buildMostBookmarkedPath(type = "illust"), "day")
        )

        fun forChannel(channel: ShaftDiscoverSubChannel?): PtiloDiscoverWorkShelf? = shelves[channel]
    }
}
