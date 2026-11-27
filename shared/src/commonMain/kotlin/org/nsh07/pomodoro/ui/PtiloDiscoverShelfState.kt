package org.nsh07.pomodoro.ui

import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PrimeTagIndexItem
import org.ptilo.core.contracts.PrimeTagsParser
import org.ptilo.core.contracts.ShaftDiscoverShelvesDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.infrastructure.network.shaft.ShaftArtistRankItem
import org.ptilo.infrastructure.network.shaft.ShaftDiscoverClient
import org.ptilo.infrastructure.network.shaft.ShaftMonthBucket
import org.ptilo.infrastructure.network.shaft.ShaftSeriesRankItem
import org.ptilo.infrastructure.network.shaft.ShaftTagBucket
import org.ptilo.infrastructure.network.shaft.ShaftYearBucket
import tomato.shared.generated.resources.Res

class PtiloDiscoverShelfState(
    private val scope: CoroutineScope,
    private val pixiv: PixivUseCases,
    private val prefetch: (List<IllustSummaryDto>) -> Unit = {}
) {
    val shelves = mutableStateOf(ShaftDiscoverShelvesDto())
    val primeTags = mutableStateOf<List<PrimeTagIndexItem>>(emptyList())
    val railPrimeTags = mutableStateOf<List<PrimeTagIndexItem>>(emptyList())
    val isLoading = mutableStateOf(false)
    val error = mutableStateOf<String?>(null)

    // Sub-channel drilldown state
    val activeSubChannel = mutableStateOf<ShaftDiscoverSubChannel?>(null)
    val subChannelItems = mutableStateOf<List<IllustSummaryDto>>(emptyList())
    val subChannelNovels = mutableStateOf<List<NovelSummaryDto>>(emptyList())
    val subChannelArticles = mutableStateOf<List<SpotlightArticleDto>>(emptyList())
    val subChannelUsers = mutableStateOf<List<UserSummaryDto>>(emptyList())
    val subChannelArtistRanks = mutableStateOf<List<ShaftArtistRankItem>>(emptyList())
    val subChannelSeriesRanks = mutableStateOf<List<ShaftSeriesRankItem>>(emptyList())
    val subChannelNextCursor = mutableStateOf<String?>(null)
    val subChannelLoading = mutableStateOf(false)
    val subChannelError = mutableStateOf<String?>(null)
    val subChannelNotice = mutableStateOf<String?>(null)

    // Shaft 12-dimension filter & picker state
    val subChannelWorkType = mutableStateOf("illust")
    val subChannelWallpaperScreen = mutableStateOf("phone")
    val subChannelNovelLength = mutableStateOf("long")
    val subChannelTimeWindow = mutableStateOf<String?>(null)
    val subChannelYears = mutableStateOf<List<ShaftYearBucket>>(emptyList())
    val subChannelSelectedYear = mutableStateOf<String?>(null)
    val subChannelMonths = mutableStateOf<List<ShaftMonthBucket>>(emptyList())
    val subChannelSelectedMonth = mutableStateOf<String?>(null)
    val subChannelTags = mutableStateOf<List<ShaftTagBucket>>(emptyList())
    val subChannelSelectedTag = mutableStateOf<String?>(null)
    val subChannelTagQuery = mutableStateOf("")
    val subChannelTagsLoading = mutableStateOf(false)
    val subChannelBookmarkQuery = mutableStateOf("")

    private var subChannelRecommendationBatchId: String? = null
    private var activeSubChannelJob: Job? = null
    private var tagSearchJob: Job? = null
    private var hasLoaded = false

    fun start() {
        if (!hasLoaded) {
            hasLoaded = true
            loadShelves()
        }
    }

    fun loadShelves(forceRefresh: Boolean = false) {
        if (isLoading.value && !forceRefresh) return
        isLoading.value = true
        error.value = null

        scope.launch {
            try {
                if (primeTags.value.isEmpty() || forceRefresh) {
                    val parsed = withContext(Dispatchers.IO) {
                        val rawJson = try {
                            Res.readBytes("files/pixiv_prime/prime_index.json").decodeToString()
                        } catch (_: Throwable) {
                            try {
                                Thread.currentThread().contextClassLoader
                                    ?.getResourceAsStream("composeResources/tomato.shared.generated.resources/files/pixiv_prime/prime_index.json")
                                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                            } catch (_: Throwable) {
                                ""
                            }
                        }
                        if (rawJson.isNotBlank()) {
                            runCatching { PrimeTagsParser.parse(rawJson).distinctBy { it.tag.name } }
                                .getOrDefault(emptyList())
                        } else emptyList()
                    }
                    if (parsed.isNotEmpty()) {
                        primeTags.value = parsed
                        railPrimeTags.value = parsed.shuffled().take(15).distinctBy { it.tag.name }
                    }
                }

                val latestDeferred = async {
                    runCatching {
                        val resp = pixiv.getNewIllusts(limit = 12)
                        if (resp.ok) resp.data?.items.orEmpty() else emptyList()
                    }.getOrDefault(emptyList())
                }

                val spotlightDeferred = async {
                    runCatching {
                        val resp = pixiv.getSpotlightArticles(category = "illust", limit = 10)
                        if (resp.ok) resp.data?.items.orEmpty() else emptyList()
                    }.getOrDefault(emptyList())
                }

                val shaftDiscoverDeferred = async {
                    runCatching {
                        ShaftDiscoverClient.fetchDiscover()
                    }.getOrDefault(emptyList<IllustSummaryDto>() to emptyList<IllustSummaryDto>())
                }

                val latest = latestDeferred.await().distinctBy { it.id }
                val spotlight = spotlightDeferred.await().distinctBy { it.id }
                val (shaftSite, shaftRecent) = shaftDiscoverDeferred.await()

                val finalSite = (if (shaftSite.isNotEmpty()) shaftSite else {
                    runCatching {
                        val fallback = pixiv.getRankingFeed(mode = "month", limit = 12)
                        if (fallback.ok) fallback.data?.items.orEmpty() else emptyList()
                    }.getOrDefault(emptyList())
                }).distinctBy { it.id }

                val finalRecent = (if (shaftRecent.isNotEmpty()) shaftRecent else {
                    runCatching {
                        val fallback = pixiv.getHomeFeed(mode = "day", limit = 12)
                        if (fallback.ok) fallback.data?.items.orEmpty() else emptyList()
                    }.getOrDefault(emptyList())
                }).distinctBy { it.id }

                shelves.value = ShaftDiscoverShelvesDto(
                    siteRecommend = finalSite,
                    recentHot = finalRecent,
                    latest = latest,
                    spotlightArticles = spotlight,
                    primeTags = railPrimeTags.value.distinctBy { it.tag.name }
                )
                runCatching { prefetch((finalSite + finalRecent + latest).distinctBy { it.id }) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                org.ptilo.core.domain.PtiloFaultRegistry.recordFault(
                    featureId = "discover:shelves",
                    featureTitle = "发现货架",
                    throwable = t,
                    quarantine = false
                )
                error.value = t.message ?: "发现货架加载失败"
            } finally {
                isLoading.value = false
            }
        }
    }

    fun openSubChannel(channel: ShaftDiscoverSubChannel) {
        activeSubChannelJob?.cancel()
        tagSearchJob?.cancel()
        activeSubChannel.value = channel
        clearSubChannelContent()
        subChannelWorkType.value = when (channel) {
            ShaftDiscoverSubChannel.SERIES_RANK -> "manga"
            ShaftDiscoverSubChannel.NOVEL_LENGTH_RANK -> "novel"
            else -> "illust"
        }
        subChannelWallpaperScreen.value = "phone"
        subChannelNovelLength.value = "long"
        subChannelTimeWindow.value = when (channel) {
            ShaftDiscoverSubChannel.SITE_RECOMMEND -> "month"
            ShaftDiscoverSubChannel.TRENDING_ARTISTS -> "week"
            else -> null
        }
        subChannelYears.value = emptyList()
        subChannelSelectedYear.value = null
        subChannelMonths.value = emptyList()
        subChannelSelectedMonth.value = null
        subChannelTags.value = emptyList()
        subChannelSelectedTag.value = null
        subChannelTagQuery.value = ""
        subChannelBookmarkQuery.value = ""
        loadSubChannelPage(channel, append = false)
    }

    fun closeSubChannel() {
        activeSubChannelJob?.cancel()
        tagSearchJob?.cancel()
        activeSubChannel.value = null
        clearSubChannelContent()
    }

    fun selectSubChannelWorkType(type: String) {
        val channel = activeSubChannel.value ?: return
        if (subChannelWorkType.value == type) return
        activeSubChannelJob?.cancel()
        subChannelWorkType.value = type
        clearSubChannelContent()
        if (channel == ShaftDiscoverSubChannel.YEAR_RANK) {
            subChannelYears.value = emptyList()
            subChannelSelectedYear.value = null
        } else if (channel == ShaftDiscoverSubChannel.MONTH_RANK) {
            subChannelMonths.value = emptyList()
            subChannelSelectedMonth.value = null
        } else if (channel == ShaftDiscoverSubChannel.TAG_RANK) {
            subChannelTags.value = emptyList()
            subChannelSelectedTag.value = null
        }
        loadSubChannelPage(channel, append = false)
    }

    fun selectWallpaperScreen(screen: String) {
        val channel = activeSubChannel.value ?: return
        if (subChannelWallpaperScreen.value == screen) return
        activeSubChannelJob?.cancel()
        subChannelWallpaperScreen.value = screen
        clearSubChannelContent()
        loadSubChannelPage(channel, append = false)
    }

    fun selectNovelLength(length: String) {
        val channel = activeSubChannel.value ?: return
        if (subChannelNovelLength.value == length) return
        activeSubChannelJob?.cancel()
        subChannelNovelLength.value = length
        clearSubChannelContent()
        loadSubChannelPage(channel, append = false)
    }

    fun selectTimeWindow(window: String?) {
        val channel = activeSubChannel.value ?: return
        if (subChannelTimeWindow.value == window) return
        activeSubChannelJob?.cancel()
        subChannelTimeWindow.value = window
        clearSubChannelContent()
        loadSubChannelPage(channel, append = false)
    }

    fun selectYear(year: String) {
        val channel = activeSubChannel.value ?: return
        if (subChannelSelectedYear.value == year) return
        activeSubChannelJob?.cancel()
        subChannelSelectedYear.value = year
        clearSubChannelContent()
        loadSubChannelPage(channel, append = false)
    }

    fun selectMonth(month: String) {
        val channel = activeSubChannel.value ?: return
        if (subChannelSelectedMonth.value == month) return
        activeSubChannelJob?.cancel()
        subChannelSelectedMonth.value = month
        clearSubChannelContent()
        loadSubChannelPage(channel, append = false)
    }

    fun selectTag(tag: String) {
        val channel = activeSubChannel.value ?: return
        if (subChannelSelectedTag.value == tag) return
        activeSubChannelJob?.cancel()
        subChannelSelectedTag.value = tag
        clearSubChannelContent()
        loadSubChannelPage(channel, append = false)
    }

    fun searchTags(query: String) {
        subChannelTagQuery.value = query
        tagSearchJob?.cancel()
        tagSearchJob = scope.launch {
            subChannelTagsLoading.value = true
            try {
                subChannelTags.value = ShaftDiscoverClient.fetchDiscoverTags(
                    type = subChannelWorkType.value,
                    limit = 50,
                    query = query.trim().ifBlank { null }
                ).distinctBy { it.tag }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                org.ptilo.core.domain.PtiloFaultRegistry.recordFault(
                    featureId = "discover:tag_search",
                    featureTitle = "发现标签搜索",
                    throwable = t,
                    quarantine = false
                )
            } finally {
                subChannelTagsLoading.value = false
            }
        }
    }

    fun searchBookmarkRank(query: String) {
        val channel = activeSubChannel.value ?: return
        if (subChannelBookmarkQuery.value == query) return
        activeSubChannelJob?.cancel()
        subChannelBookmarkQuery.value = query
        clearSubChannelContent()
        loadSubChannelPage(channel, append = false)
    }

    fun loadMoreSubChannel() {
        val channel = activeSubChannel.value ?: return
        if (subChannelLoading.value || subChannelNextCursor.value == null) return
        loadSubChannelPage(channel, append = true)
    }

    private fun clearSubChannelContent() {
        subChannelItems.value = emptyList()
        subChannelNovels.value = emptyList()
        subChannelArticles.value = emptyList()
        subChannelUsers.value = emptyList()
        subChannelArtistRanks.value = emptyList()
        subChannelSeriesRanks.value = emptyList()
        subChannelNextCursor.value = null
        subChannelError.value = null
        subChannelNotice.value = null
        subChannelRecommendationBatchId = null
    }

    private fun loadSubChannelPage(channel: ShaftDiscoverSubChannel, append: Boolean) {
        val cursor = if (append) subChannelNextCursor.value else null
        subChannelLoading.value = true
        subChannelError.value = null

        activeSubChannelJob = scope.launch {
            try {
                when (channel) {
                    ShaftDiscoverSubChannel.PIVISION -> {
                        val resp = pixiv.getSpotlightArticles(category = "illust", limit = 20, cursor = cursor)
                        if (resp.ok) {
                            val data = resp.data!!
                            subChannelArticles.value = (if (append) subChannelArticles.value + data.items else data.items).distinctBy { it.id }
                            subChannelNextCursor.value = data.nextCursor
                        } else subChannelError.value = resp.error?.message
                    }
                    ShaftDiscoverSubChannel.ARTIST_RANK,
                    ShaftDiscoverSubChannel.ARTIST_AVG_RANK -> {
                        val sort = if (channel == ShaftDiscoverSubChannel.ARTIST_AVG_RANK) "avg" else "total"
                        val page = ShaftDiscoverClient.fetchArtistRankingsPage(sort = sort, limit = 30, nextUrl = cursor)
                        val merged = if (append) {
                            (subChannelArtistRanks.value + page.items).distinctBy { it.user.id }
                        } else {
                            page.items
                        }
                        subChannelArtistRanks.value = merged
                        subChannelUsers.value = merged.map { it.user }
                        subChannelNextCursor.value = page.nextUrl
                        prefetch(page.items.flatMap { it.previews })
                        if (!append && merged.isEmpty()) {
                            subChannelError.value = page.error ?: "暂未获取到画师榜单数据"
                        }
                    }
                    ShaftDiscoverSubChannel.TRENDING_ARTISTS -> {
                        val window = subChannelTimeWindow.value ?: "week"
                        val page = ShaftDiscoverClient.fetchTrendingArtistsPage(window = window, limit = 30, nextUrl = cursor)
                        val merged = if (append) {
                            (subChannelArtistRanks.value + page.items).distinctBy { it.user.id }
                        } else {
                            page.items
                        }
                        subChannelArtistRanks.value = merged
                        subChannelUsers.value = merged.map { it.user }
                        subChannelNextCursor.value = page.nextUrl
                        if (!append && merged.isEmpty()) {
                            subChannelError.value = page.error ?: "暂未获取到人气画师数据"
                        }
                    }
                    ShaftDiscoverSubChannel.SERIES_RANK -> {
                        val page = ShaftDiscoverClient.fetchDiscoverSeries(
                            type = subChannelWorkType.value,
                            limit = 30,
                            nextUrl = cursor
                        )
                        subChannelSeriesRanks.value = if (append) {
                            (subChannelSeriesRanks.value + page.items).distinctBy { "${it.type}:${it.seriesId}" }
                        } else {
                            page.items
                        }
                        subChannelNextCursor.value = page.nextUrl
                        if (!append) {
                            subChannelNotice.value = if (!page.complete && page.items.isNotEmpty()) {
                                "榜单统计中，部分系列仍在回填"
                            } else null
                            if (page.items.isEmpty()) {
                                subChannelError.value = page.error ?: "暂未获取到系列榜数据"
                            }
                        }
                    }
                    ShaftDiscoverSubChannel.VIEW_RANK,
                    ShaftDiscoverSubChannel.BOOKMARK_RANK,
                    ShaftDiscoverSubChannel.AI_RANK,
                    ShaftDiscoverSubChannel.YEAR_RANK,
                    ShaftDiscoverSubChannel.TAG_RANK,
                    ShaftDiscoverSubChannel.WALLPAPER_RANK,
                    ShaftDiscoverSubChannel.MONTH_RANK,
                    ShaftDiscoverSubChannel.SFW_RANK,
                    ShaftDiscoverSubChannel.UGOIRA_RANK,
                    ShaftDiscoverSubChannel.NOVEL_LENGTH_RANK,
                    ShaftDiscoverSubChannel.RECENT_HOT,
                    ShaftDiscoverSubChannel.SITE_RECOMMEND -> {
                        loadShaftWorkOrNovelRank(channel, append, cursor)
                    }
                    ShaftDiscoverSubChannel.WALKTHROUGH -> {
                        val resp = pixiv.getHomeFeed(mode = "walkthrough", limit = 30, cursor = cursor)
                        handleIllustResponse(resp, append)
                    }
                    ShaftDiscoverSubChannel.DISCOVERY_FEED, ShaftDiscoverSubChannel.WEB_DISCOVERY -> {
                        val resp = pixiv.getHomeFeed(
                            mode = "recommended",
                            limit = 30,
                            cursor = cursor,
                            recommendationBatchId = subChannelRecommendationBatchId.takeIf { append }
                        )
                        handleIllustResponse(resp, append)
                    }
                    else -> {
                        val workShelf = PtiloDiscoverWorkShelf.forChannel(channel)
                        if (workShelf != null) {
                            handleIllustResponse(workShelf.load(pixiv, limit = 30, cursor = cursor), append)
                        } else {
                            val resp = pixiv.getHomeFeed(
                                mode = "recommended",
                                limit = 30,
                                cursor = cursor,
                                recommendationBatchId = subChannelRecommendationBatchId.takeIf { append }
                            )
                            handleIllustResponse(resp, append)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                org.ptilo.core.domain.PtiloFaultRegistry.recordFault(
                    featureId = "discover:subchannel:${channel.name}",
                    featureTitle = channel.title,
                    throwable = t,
                    quarantine = false
                )
                subChannelError.value = t.message ?: "加载失败"
            } finally {
                subChannelLoading.value = false
            }
        }
    }

    private suspend fun loadShaftWorkOrNovelRank(
        channel: ShaftDiscoverSubChannel,
        append: Boolean,
        cursor: String?
    ) {
        val type = subChannelWorkType.value
        val path = cursor ?: when (channel) {
            ShaftDiscoverSubChannel.VIEW_RANK ->
                "api/v1/discover/most-viewed?type=$type&limit=30"
            ShaftDiscoverSubChannel.WALLPAPER_RANK ->
                "api/v1/discover/wallpapers?screen=${subChannelWallpaperScreen.value}&limit=30"
            ShaftDiscoverSubChannel.BOOKMARK_RANK ->
                ShaftDiscoverClient.buildMostBookmarkedPath(
                    type = type,
                    q = subChannelBookmarkQuery.value.trim().ifBlank { null }
                )
            ShaftDiscoverSubChannel.AI_RANK ->
                ShaftDiscoverClient.buildMostBookmarkedPath(type = type, ai = "only")
            ShaftDiscoverSubChannel.SFW_RANK ->
                ShaftDiscoverClient.buildMostBookmarkedPath(type = type, restrict = "sfw")
            ShaftDiscoverSubChannel.UGOIRA_RANK ->
                ShaftDiscoverClient.buildMostBookmarkedPath(type = "illust", tag = ShaftDiscoverClient.UGOIRA_TAG)
            ShaftDiscoverSubChannel.NOVEL_LENGTH_RANK ->
                ShaftDiscoverClient.buildMostBookmarkedPath(type = "novel", length = subChannelNovelLength.value)
            ShaftDiscoverSubChannel.RECENT_HOT ->
                ShaftDiscoverClient.buildRecentWorksPath(type = type, window = subChannelTimeWindow.value)
            ShaftDiscoverSubChannel.SITE_RECOMMEND ->
                ShaftDiscoverClient.buildTrendingWorksPath(type = type, window = subChannelTimeWindow.value ?: "month")
            ShaftDiscoverSubChannel.YEAR_RANK -> {
                if (subChannelYears.value.isEmpty()) {
                    subChannelYears.value = ShaftDiscoverClient.fetchDiscoverYears(type = type)
                }
                val year = subChannelSelectedYear.value ?: subChannelYears.value.firstOrNull()?.year
                subChannelSelectedYear.value = year
                if (year == null) {
                    subChannelError.value = "暂无年份分布数据"
                    return
                }
                ShaftDiscoverClient.buildMostBookmarkedPath(type = type, year = year)
            }
            ShaftDiscoverSubChannel.MONTH_RANK -> {
                if (subChannelMonths.value.isEmpty()) {
                    subChannelMonths.value = ShaftDiscoverClient.fetchDiscoverMonths(type = type)
                }
                val month = subChannelSelectedMonth.value ?: subChannelMonths.value.firstOrNull()?.month
                subChannelSelectedMonth.value = month
                if (month == null) {
                    subChannelError.value = "暂无月份分布数据"
                    return
                }
                ShaftDiscoverClient.buildMostBookmarkedPath(type = type, month = month)
            }
            ShaftDiscoverSubChannel.TAG_RANK -> {
                if (subChannelTags.value.isEmpty()) {
                    subChannelTags.value = ShaftDiscoverClient.fetchDiscoverTags(
                        type = type,
                        limit = 50,
                        query = subChannelTagQuery.value.trim().ifBlank { null }
                    )
                }
                val tag = subChannelSelectedTag.value ?: subChannelTags.value.firstOrNull()?.tag
                subChannelSelectedTag.value = tag
                if (tag == null) {
                    subChannelError.value = "暂无热门标签数据"
                    return
                }
                ShaftDiscoverClient.buildMostBookmarkedPath(type = type, tag = tag)
            }
            else -> return
        }

        if (type == "novel") {
            val page = ShaftDiscoverClient.fetchNovelRankingsPage(path)
            subChannelNovels.value = if (append) {
                (subChannelNovels.value + page.items).distinctBy { it.id }
            } else {
                page.items
            }
            subChannelNextCursor.value = page.nextUrl
            if (!append) {
                subChannelNotice.value = if (!page.complete && page.items.isNotEmpty()) {
                    "榜单统计中，部分作品仍在回填"
                } else null
                if (page.items.isEmpty()) {
                    subChannelError.value = page.error ?: "暂无符合条件的小说作品"
                }
            }
            return
        }

        val page = ShaftDiscoverClient.fetchRankingsPage(path)
        if (page.items.isNotEmpty()) {
            subChannelItems.value = if (append) {
                (subChannelItems.value + page.items).distinctBy { it.id }
            } else {
                page.items
            }
            subChannelNextCursor.value = page.nextUrl
            prefetch(page.items)
            if (!append) {
                subChannelNotice.value = if (!page.complete) "榜单统计中，部分作品仍在回填" else null
            }
            return
        }

        if (!append) {
            subChannelError.value = page.error ?: "暂无符合条件的作品"
        }
    }

    private fun handleIllustResponse(
        resp: org.ptilo.core.contracts.PtiloResponse<org.ptilo.core.contracts.PagedResult<IllustSummaryDto>>,
        append: Boolean
    ) {
        if (resp.ok) {
            val data = resp.data!!
            val merged = if (append) (subChannelItems.value + data.items).distinctBy { it.id } else data.items
            subChannelItems.value = merged
            subChannelNextCursor.value = data.nextCursor
            data.recommendationBatchId?.let { subChannelRecommendationBatchId = it }
            prefetch(data.items)
        } else {
            subChannelError.value = resp.error?.message ?: "加载失败"
        }
    }
}
