package org.nsh07.pomodoro.ui.source

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.searchIllustrationsV3
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.SearchAutocompleteTagDto
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.toUnifiedArtwork
import org.ptilo.infrastructure.booru.BooruSourceRegistry
import org.ptilo.infrastructure.booru.GlobalProxyFallback
import org.ptilo.infrastructure.booru.UnifiedMultiSourceSearchEngine

internal const val SHARED_UNIFIED_SOURCE_ID = "__ptilo_shared_unified__"

internal data class SharedSourceSearchOutcome(
    val response: PtiloResponse<PagedResult<PtiloArtworkItem>>,
    val warnings: List<String> = emptyList()
)

/**
 * 共享多源检索适配器（方案 B · B4）：
 * 直接产出强类型 [PtiloArtworkItem] 结果流（以 `MediaKey` 为主键），零旁路表依赖。
 */
internal object SharedMultiSourceSearchAdapter {
    private val cursorJson = Json { ignoreUnknownKeys = true }

    @Volatile
    private var lastSettings: PtiloSettings? = null

    val booruRegistry: BooruSourceRegistry = BooruSourceRegistry(
        globalProxyProvider = {
            val s = lastSettings
            if (s != null) {
                GlobalProxyFallback(
                    type = s.desktopProxyType,
                    host = s.desktopProxyHost,
                    port = s.desktopProxyPort
                )
            } else {
                GlobalProxyFallback()
            }
        }
    )

    suspend fun searchForSource(
        sourceId: String,
        word: String,
        filter: ShaftSearchFilterV3,
        cursor: String?,
        settings: PtiloSettings,
        pixivUseCases: PixivUseCases,
        limit: Int,
        mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter = org.ptilo.core.domain.source.ArtworkMediaFilter.ALL
    ): SharedSourceSearchOutcome {
        lastSettings = settings
        return when (sourceId) {
            SourceIds.PIXIV -> {
                val mediaTrans = org.ptilo.core.domain.source.ArtworkMediaFilterSupport.translateForEngine(
                    engineType = null,
                    siteDisplayName = "Pixiv",
                    filter = mediaFilter
                )
                if (!mediaTrans.supportedBySite) {
                    return SharedSourceSearchOutcome(
                        response = PtiloResponse.success(PagedResult(items = emptyList(), nextCursor = null, count = 0)),
                        warnings = listOfNotNull(mediaTrans.warning)
                    )
                }
                val resp = pixivUseCases.searchIllustrationsV3(
                    word,
                    filter,
                    LocalDate.now().toString(),
                    limit = limit,
                    cursor = cursor
                )
                val mapped = resp.data?.let { page ->
                    val filteredItems = page.items.map { it.toPtiloArtworkItem() }.filter { item ->
                        when (mediaFilter) {
                            org.ptilo.core.domain.source.ArtworkMediaFilter.ALL -> true
                            org.ptilo.core.domain.source.ArtworkMediaFilter.ANIMATED_GIF ->
                                item.pixivMeta?.isUgoira == true || item.mediaType.equals("ugoira", ignoreCase = true)
                            org.ptilo.core.domain.source.ArtworkMediaFilter.IMAGE ->
                                item.pixivMeta?.isUgoira != true && !item.mediaType.equals("ugoira", ignoreCase = true)
                            org.ptilo.core.domain.source.ArtworkMediaFilter.VIDEO -> false
                        }
                    }
                    PagedResult(
                        items = filteredItems,
                        nextCursor = page.nextCursor,
                        count = filteredItems.size
                    )
                }
                SharedSourceSearchOutcome(
                    response = if (resp.ok && mapped != null) {
                        PtiloResponse.success(mapped)
                    } else {
                        PtiloResponse.failure(resp.error?.code ?: ErrorCode.NETWORK_ERROR, resp.error?.message ?: "搜索失败")
                    },
                    warnings = listOfNotNull(mediaTrans.warning)
                )
            }

            SHARED_UNIFIED_SOURCE_ID -> executeUnifiedSearch(
                word = word,
                filter = filter,
                cursor = cursor,
                settings = settings,
                pixivUseCases = pixivUseCases,
                limit = limit,
                mediaFilter = mediaFilter
            )

            else -> executeSingleBooruSearch(
                sourceId = sourceId,
                word = word,
                cursor = cursor,
                settings = settings,
                limit = limit,
                mediaFilter = mediaFilter
            )
        }
    }

    suspend fun autocompleteForSource(
        sourceId: String,
        draft: String,
        settings: PtiloSettings,
        pixivUseCases: PixivUseCases?
    ): List<SearchAutocompleteTagDto> {
        lastSettings = settings
        val clean = draft.trim()
        if (clean.isEmpty()) return emptyList()
        return when (sourceId) {
            SourceIds.PIXIV -> pixivUseCases?.searchAutocomplete(clean)?.data.orEmpty()
            SHARED_UNIFIED_SOURCE_ID -> {
                val pixivTags = runCatching { pixivUseCases?.searchAutocomplete(clean)?.data.orEmpty() }
                    .getOrDefault(emptyList())
                val firstBooru = settings.ptiloExtensions.booru.enabledSites()
                    .firstOrNull { booruRegistry.supportsAutocomplete(it) }
                val booruTags = if (firstBooru != null) {
                    booruRegistry.autocompleteTagsSafely(firstBooru, clean, limit = 10)
                        .map { SearchAutocompleteTagDto(name = it.name, translatedName = it.translatedName) }
                } else {
                    emptyList()
                }
                (pixivTags + booruTags).distinctBy { it.name.lowercase() }.take(18)
            }
            else -> {
                val site = settings.ptiloExtensions.booru.findSite(sourceId) ?: return emptyList()
                if (!booruRegistry.supportsAutocomplete(site)) return emptyList()
                booruRegistry.autocompleteTagsSafely(site, clean, limit = 15)
                    .map { SearchAutocompleteTagDto(name = it.name, translatedName = it.translatedName) }
            }
        }
    }

    private suspend fun executeSingleBooruSearch(
        sourceId: String,
        word: String,
        cursor: String?,
        settings: PtiloSettings,
        limit: Int,
        mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter
    ): SharedSourceSearchOutcome {
        val booruSettings = settings.ptiloExtensions.booru
        val site = booruSettings.findSite(sourceId)
            ?: return SharedSourceSearchOutcome(
                response = PtiloResponse.failure(ErrorCode.NOT_FOUND, "未找到图源配置：$sourceId")
            )
        val capabilities = booruRegistry.capabilitiesFor(site)
        val result = booruRegistry.searchSafely(
            settings = booruSettings,
            site = site,
            query = ArtworkQuery(
                rawQuery = word,
                mediaFilter = mediaFilter,
                cursor = cursor,
                limit = limit
            )
        )
        return result.fold(
            onSuccess = { page ->
                val mappedItems = page.items.map { artwork ->
                    val sampleOrPreview = artwork.previewUrl().ifBlank { artwork.sampleUrl().ifBlank { artwork.originalUrl() } }
                    val headers = booruRegistry.resolveMediaHeaders(site, sampleOrPreview)
                    artwork.toPtiloArtworkItem(
                        sourceDisplayName = site.displayName,
                        siteConfig = site,
                        capabilities = capabilities,
                        mediaHeaders = headers
                    )
                }
                val warnings = page.warning?.takeIf { it.isNotBlank() }?.let { listOf(it) }.orEmpty()
                SharedSourceSearchOutcome(
                    response = PtiloResponse.success(
                        PagedResult(
                            items = mappedItems,
                            nextCursor = page.nextCursor,
                            count = mappedItems.size
                        )
                    ),
                    warnings = warnings
                )
            },
            onFailure = { err ->
                SharedSourceSearchOutcome(
                    response = PtiloResponse.failure(
                        ErrorCode.NETWORK_ERROR,
                        err.message ?: "${site.displayName} 检索失败"
                    )
                )
            }
        )
    }

    private suspend fun executeUnifiedSearch(
        word: String,
        filter: ShaftSearchFilterV3,
        cursor: String?,
        settings: PtiloSettings,
        pixivUseCases: PixivUseCases,
        limit: Int,
        mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter
    ): SharedSourceSearchOutcome {
        val booruSettings = settings.ptiloExtensions.booru
        val activeWorkspace = settings.ptiloExtensions.workspaces.activeWorkspace()
        val boundIds = activeWorkspace.enabledInstanceIds().toSet()
        val includePixiv = (boundIds.isEmpty() || SourceIds.PIXIV in boundIds) && word.isNotBlank()
        val enabledSites = booruSettings.enabledSites().filter { site ->
            boundIds.isEmpty() || site.id in boundIds
        }
        val targetSources = buildList {
            if (includePixiv) add(SourceIds.PIXIV)
            enabledSites.forEach { add(it.id) }
        }
        if (targetSources.isEmpty()) {
            return SharedSourceSearchOutcome(
                response = PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "当前工作空间没有可用的图源")
            )
        }
        val cursorsMap: Map<String, String?> = cursor?.let { raw ->
            runCatching { cursorJson.decodeFromString<Map<String, String?>>(raw) }.getOrNull()
        }.orEmpty()

        val engine = UnifiedMultiSourceSearchEngine(
            booruRegistry = booruRegistry,
            pixivSearchProvider = { mappedQuery, pixivCursor, perSourceLimit ->
                val resp = pixivUseCases.searchIllustrationsV3(
                    mappedQuery,
                    filter,
                    LocalDate.now().toString(),
                    limit = perSourceLimit,
                    cursor = pixivCursor
                )
                val data = resp.data
                ArtworkPage(
                    sourceId = SourceIds.PIXIV,
                    items = data?.items.orEmpty().map { it.toUnifiedArtwork() },
                    nextCursor = data?.nextCursor,
                    hasMore = !data?.nextCursor.isNullOrBlank(),
                    warning = if (!resp.ok) resp.error?.message else null
                )
            }
        )

        val snapshot = engine.search(
            rawQuery = word,
            targetSourceIds = targetSources,
            booruSettings = booruSettings,
            tagWorkspaceSettings = settings.ptiloExtensions.tagWorkspace,
            mediaFilter = mediaFilter,
            cursorsBySource = cursorsMap,
            limitPerSource = (limit / targetSources.size.coerceAtLeast(1)).coerceIn(10, 24)
        )

        val siteById = enabledSites.associateBy { it.id }
        val mappedItems = snapshot.items.map { artwork ->
            val site = siteById[artwork.key.sourceId]
            val caps = site?.let { booruRegistry.capabilitiesFor(it) }
                ?: org.ptilo.core.domain.workspace.ProviderCapabilityRegistry.forProvider(artwork.key.sourceId)
            val headers = if (site != null) {
                val url = artwork.previewUrl().ifBlank { artwork.sampleUrl().ifBlank { artwork.originalUrl() } }
                booruRegistry.resolveMediaHeaders(site, url)
            } else {
                emptyMap()
            }
            artwork.toPtiloArtworkItem(
                sourceDisplayName = site?.displayName ?: if (artwork.key.isPixiv) "Pixiv" else artwork.key.sourceId,
                siteConfig = site,
                capabilities = caps,
                mediaHeaders = headers
            )
        }

        val hasNext = snapshot.nextCursorsBySource.values.any { !it.isNullOrBlank() }
        val encodedNextCursor = if (hasNext) {
            cursorJson.encodeToString(snapshot.nextCursorsBySource)
        } else {
            null
        }
        val warnings = buildList {
            snapshot.warningsBySource.forEach { (sid, msg) ->
                val label = siteById[sid]?.displayName ?: if (sid == SourceIds.PIXIV) "Pixiv" else sid
                add("$label: $msg")
            }
            snapshot.sourceReports.forEach { report ->
                report.degradedNotes.forEach { note ->
                    add("${report.displayName}: $note")
                }
            }
        }.distinct()

        return SharedSourceSearchOutcome(
            response = PtiloResponse.success(
                PagedResult(
                    items = mappedItems,
                    nextCursor = encodedNextCursor,
                    count = mappedItems.size
                )
            ),
            warnings = warnings
        )
    }

    suspend fun fetchDiscoverFeed(
        site: BooruSiteConfig,
        mode: SharedDiscoverFeedMode,
        cursor: String?,
        settings: PtiloSettings,
        limit: Int = 30
    ): SharedSourceSearchOutcome {
        lastSettings = settings
        val booruSettings = settings.ptiloExtensions.booru
        val capabilities = booruRegistry.capabilitiesFor(site)
        val result = when (mode) {
            SharedDiscoverFeedMode.LATEST -> booruRegistry.searchSafely(
                settings = booruSettings,
                site = site,
                query = ArtworkQuery(rawQuery = "", cursor = cursor, limit = limit)
            )
            SharedDiscoverFeedMode.POPULAR_DAY -> booruRegistry.getPopularSafely(
                settings = booruSettings,
                site = site,
                period = org.ptilo.core.domain.source.PopularPeriod.DAY,
                page = cursor?.toIntOrNull() ?: 1,
                limit = limit
            )
            SharedDiscoverFeedMode.POPULAR_WEEK -> booruRegistry.getPopularSafely(
                settings = booruSettings,
                site = site,
                period = org.ptilo.core.domain.source.PopularPeriod.WEEK,
                page = cursor?.toIntOrNull() ?: 1,
                limit = limit
            )
            SharedDiscoverFeedMode.POPULAR_MONTH -> booruRegistry.getPopularSafely(
                settings = booruSettings,
                site = site,
                period = org.ptilo.core.domain.source.PopularPeriod.MONTH,
                page = cursor?.toIntOrNull() ?: 1,
                limit = limit
            )
        }
        return result.fold(
            onSuccess = { page ->
                val mapped = page.items.map { art ->
                    val url = art.previewUrl().ifBlank { art.sampleUrl().ifBlank { art.originalUrl() } }
                    art.toPtiloArtworkItem(
                        sourceDisplayName = site.displayName,
                        siteConfig = site,
                        capabilities = capabilities,
                        mediaHeaders = booruRegistry.resolveMediaHeaders(site, url)
                    )
                }
                val warnings = page.warning?.takeIf { it.isNotBlank() }?.let { listOf(it) }.orEmpty()
                SharedSourceSearchOutcome(
                    response = PtiloResponse.success(
                        PagedResult(items = mapped, nextCursor = page.nextCursor, count = mapped.size)
                    ),
                    warnings = warnings
                )
            },
            onFailure = { err ->
                SharedSourceSearchOutcome(
                    response = PtiloResponse.failure(
                        ErrorCode.NETWORK_ERROR,
                        err.message ?: "${site.displayName} 加载失败"
                    )
                )
            }
        )
    }

    suspend fun fetchFollowingFeed(
        subscriptions: List<org.ptilo.core.domain.source.MultiSourceSubscription>,
        settings: PtiloSettings,
        limitPerSubscription: Int = 16
    ): SharedSourceSearchOutcome {
        lastSettings = settings
        val booruSettings = settings.ptiloExtensions.booru
        val activeSubs = subscriptions.filterNot { it.paused }
        if (activeSubs.isEmpty()) {
            return SharedSourceSearchOutcome(
                response = PtiloResponse.success(PagedResult(items = emptyList(), nextCursor = null, count = 0))
            )
        }
        val siteById = booruSettings.sites.associateBy { it.id }
        val enabledBooruIds = booruSettings.enabledSites().map { it.id }
        val engine = UnifiedMultiSourceSearchEngine(booruRegistry = booruRegistry)
        val perSubLists = mutableListOf<List<PtiloArtworkItem>>()
        val warnings = mutableListOf<String>()

        for (sub in activeSubs.take(12)) {
            val targetIds = sub.sourceIds.filter { it != SourceIds.PIXIV && it in siteById }
                .ifEmpty { enabledBooruIds.take(3) }
            if (targetIds.isEmpty()) continue
            val snapshot = engine.search(
                rawQuery = sub.query,
                targetSourceIds = targetIds,
                booruSettings = booruSettings,
                tagWorkspaceSettings = settings.ptiloExtensions.tagWorkspace,
                limitPerSource = limitPerSubscription
            )
            snapshot.warningsBySource.forEach { (sid, msg) ->
                val label = siteById[sid]?.displayName ?: sid
                warnings.add("${sub.name} ($label): $msg")
            }
            val mapped = snapshot.items.map { art ->
                val site = siteById[art.key.sourceId]
                val caps = site?.let { booruRegistry.capabilitiesFor(it) }
                    ?: org.ptilo.core.domain.workspace.ProviderCapabilityRegistry.forProvider(art.key.sourceId)
                val headers = if (site != null) {
                    val u = art.previewUrl().ifBlank { art.sampleUrl().ifBlank { art.originalUrl() } }
                    booruRegistry.resolveMediaHeaders(site, u)
                } else emptyMap()
                art.toPtiloArtworkItem(
                    sourceDisplayName = site?.displayName ?: art.key.sourceId,
                    siteConfig = site,
                    capabilities = caps,
                    mediaHeaders = headers
                )
            }
            if (mapped.isNotEmpty()) perSubLists.add(mapped)
        }

        val merged = mutableListOf<PtiloArtworkItem>()
        val seen = HashSet<String>()
        val maxLen = perSubLists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in perSubLists) {
                if (i < list.size && seen.add(list[i].canonicalKey)) {
                    merged.add(list[i])
                }
            }
        }
        return SharedSourceSearchOutcome(
            response = PtiloResponse.success(PagedResult(items = merged, nextCursor = null, count = merged.size)),
            warnings = warnings.distinct()
        )
    }
}

internal enum class SharedDiscoverFeedMode(val label: String) {
    LATEST("最新"),
    POPULAR_DAY("今日热门"),
    POPULAR_WEEK("本周热门"),
    POPULAR_MONTH("本月热门")
}
