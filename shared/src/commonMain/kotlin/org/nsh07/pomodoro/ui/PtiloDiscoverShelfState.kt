package org.nsh07.pomodoro.ui

import org.ptilo.infrastructure.network.shaft.*

import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PrimeTagIndexItem
import org.ptilo.core.contracts.PrimeTagsParser
import org.ptilo.core.contracts.ShaftDiscoverShelvesDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.infrastructure.network.shaft.ShaftDiscoverClient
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
    val subChannelArticles = mutableStateOf<List<SpotlightArticleDto>>(emptyList())
    val subChannelUsers = mutableStateOf<List<UserSummaryDto>>(emptyList())
    val subChannelNextCursor = mutableStateOf<String?>(null)
    val subChannelLoading = mutableStateOf(false)
    val subChannelError = mutableStateOf<String?>(null)
    private var subChannelRecommendationBatchId: String? = null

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
                // 1. Load Prime Tags from local bundled assets
                if (primeTags.value.isEmpty() || forceRefresh) {
                    val rawJson = withContext(Dispatchers.IO) {
                        try {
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
                    }
                    if (rawJson.isNotBlank()) {
                        val parsed = PrimeTagsParser.parse(rawJson)
                        primeTags.value = parsed
                        railPrimeTags.value = parsed.shuffled().take(15)
                    }
                }

                // 2. Parallel fetch for shelves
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

                val latest = latestDeferred.await()
                val spotlight = spotlightDeferred.await()
                val (shaftSite, shaftRecent) = shaftDiscoverDeferred.await()

                // If Shaft server is unreachable or offline, provide graceful fallback
                val finalSite = if (shaftSite.isNotEmpty()) shaftSite else {
                    val fallback = pixiv.getRankingFeed(mode = "month", limit = 12)
                    if (fallback.ok) fallback.data?.items.orEmpty() else emptyList()
                }

                val finalRecent = if (shaftRecent.isNotEmpty()) shaftRecent else {
                    val fallback = pixiv.getHomeFeed(mode = "day", limit = 12)
                    if (fallback.ok) fallback.data?.items.orEmpty() else emptyList()
                }

                val result = ShaftDiscoverShelvesDto(
                    siteRecommend = finalSite,
                    recentHot = finalRecent,
                    latest = latest,
                    spotlightArticles = spotlight,
                    primeTags = railPrimeTags.value
                )
                shelves.value = result

                val allIllusts = (finalSite + finalRecent + latest).distinctBy { it.id }
                prefetch(allIllusts)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                error.value = e.message ?: "发现货架加载失败"
            } finally {
                isLoading.value = false
            }
        }
    }

    fun openSubChannel(channel: ShaftDiscoverSubChannel) {
        activeSubChannel.value = channel
        subChannelItems.value = emptyList()
        subChannelArticles.value = emptyList()
        subChannelUsers.value = emptyList()
        subChannelNextCursor.value = null
        subChannelError.value = null
        subChannelRecommendationBatchId = null
        loadSubChannelPage(channel, append = false)
    }

    fun closeSubChannel() {
        activeSubChannel.value = null
        subChannelItems.value = emptyList()
        subChannelArticles.value = emptyList()
        subChannelUsers.value = emptyList()
        subChannelNextCursor.value = null
        subChannelError.value = null
        subChannelRecommendationBatchId = null
    }

    fun loadMoreSubChannel() {
        val channel = activeSubChannel.value ?: return
        if (subChannelLoading.value || subChannelNextCursor.value == null) return
        loadSubChannelPage(channel, append = true)
    }

    private fun loadSubChannelPage(channel: ShaftDiscoverSubChannel, append: Boolean) {
        val cursor = if (append) subChannelNextCursor.value else null
        subChannelLoading.value = true
        subChannelError.value = null

        scope.launch {
            try {
                val workShelf = PtiloDiscoverWorkShelf.forChannel(channel)
                if (workShelf != null) {
                    handleIllustResponse(workShelf.load(pixiv, limit = 30, cursor = cursor), append)
                    return@launch
                }
                when (channel) {
                    ShaftDiscoverSubChannel.PIVISION -> {
                        val resp = pixiv.getSpotlightArticles(category = "illust", limit = 20, cursor = cursor)
                        if (resp.ok) {
                            val data = resp.data!!
                            subChannelArticles.value = if (append) subChannelArticles.value + data.items else data.items
                            subChannelNextCursor.value = data.nextCursor
                        } else subChannelError.value = resp.error?.message
                    }
                    ShaftDiscoverSubChannel.TRENDING_ARTISTS -> {
                        val users = ShaftDiscoverClient.fetchArtistRankings(sort = "total", limit = 30)
                        subChannelUsers.value = if (append) subChannelUsers.value + users else users
                        subChannelNextCursor.value = null
                    }
                    ShaftDiscoverSubChannel.ARTIST_RANK -> {
                        val users = ShaftDiscoverClient.fetchArtistRankings(sort = "total", limit = 30)
                        subChannelUsers.value = if (append) subChannelUsers.value + users else users
                        subChannelNextCursor.value = null
                    }
                    ShaftDiscoverSubChannel.ARTIST_AVG_RANK -> {
                        val users = ShaftDiscoverClient.fetchArtistRankings(sort = "avg", limit = 30)
                        subChannelUsers.value = if (append) subChannelUsers.value + users else users
                        subChannelNextCursor.value = null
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
                        val resp = pixiv.getHomeFeed(
                            mode = "recommended",
                            limit = 30,
                            cursor = cursor,
                            recommendationBatchId = subChannelRecommendationBatchId.takeIf { append }
                        )
                        handleIllustResponse(resp, append)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                subChannelError.value = e.message ?: "加载失败"
            } finally {
                subChannelLoading.value = false
            }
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
