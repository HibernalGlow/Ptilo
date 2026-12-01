package org.ptilo.infrastructure.booru

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.ArtworkPool
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.ArtworkSource
import org.ptilo.core.domain.source.ArtworkTranslationNote
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruFilterEvaluator
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruSourcesSettings
import org.ptilo.core.domain.source.PoolCapable
import org.ptilo.core.domain.source.PopularPeriod
import org.ptilo.core.domain.source.PopularPostsCapable
import org.ptilo.core.domain.source.PostRelationsCapable
import org.ptilo.core.domain.source.SearchExecutionPlan
import org.ptilo.core.domain.source.SearchExecutionPlanner
import org.ptilo.core.domain.source.TagAutocompleteCapable
import org.ptilo.core.domain.source.TagSuggestion
import org.ptilo.core.domain.source.TranslationNotesCapable
import org.ptilo.core.domain.workspace.ProviderCapabilities
import org.ptilo.core.domain.workspace.ProviderCapabilityRegistry

/**
 * 统一 Booru 图源注册表与故障隔离门面：
 * - 按站点配置创建 6 大内置协议引擎（Danbooru v2 / Gelbooru DAPI / Moebooru / e621 / Wallhaven / Anime-Pictures）；
 * - 能力判断严格由具体 Provider 实例与账号运行时状态产出（[capabilitiesFor]），不再基于 `engineType` 硬编码；
 * - 检索自动经过 [SearchExecutionPlanner] 编译，超限条件诚实提示并转为本地后置过滤；
 * - 全部操作经由 [PtiloFaultRegistry] 隔离保护。
 */
class BooruSourceRegistry(
    private val baseClient: OkHttpClient = OkHttpClient(),
    private val globalProxyProvider: () -> GlobalProxyFallback = { GlobalProxyFallback() },
    private val rateLimiterFactory: (BooruSiteConfig) -> SiteRateLimiter = { SiteRateLimiter(it.effectiveMinRequestIntervalMs()) }
) {
    private val rateLimiters = ConcurrentHashMap<String, SiteRateLimiter>()

    fun createSource(site: BooruSiteConfig): ArtworkSource {
        val client = BooruHttpClientFactory.buildClient(site, globalProxyProvider(), baseClient)
        val limiter = rateLimiters.computeIfAbsent(site.id) { rateLimiterFactory(site) }
        return when (site.engineType) {
            BooruEngineType.DANBOORU_V2 -> DanbooruV2Source(site, client, limiter)
            BooruEngineType.GELBOORU_DAPI -> GelbooruDapiSource(site, client, limiter)
            BooruEngineType.MOEBOORU -> MoebooruSource(site, client, limiter)
            BooruEngineType.E621 -> E621Source(site, client, limiter)
            BooruEngineType.WALLHAVEN -> WallhavenSource(site, client, limiter)
            BooruEngineType.ANIME_PICTURES -> AnimePicturesSource(site, client, limiter)
        }
    }

    /**
     * 基于具体 Provider 实例 + 站点配置 + 账号运行时状态生成真实能力档案。
     */
    fun capabilitiesFor(site: BooruSiteConfig): ProviderCapabilities {
        val source = createSource(site)
        return resolveCapabilities(site, source)
    }

    fun planSearch(site: BooruSiteConfig, rawQuery: String): SearchExecutionPlan =
        SearchExecutionPlanner.plan(rawQuery, capabilitiesFor(site))

    fun supportsPopular(site: BooruSiteConfig): Boolean =
        capabilitiesFor(site).gallery.supportsPopular

    fun supportsPools(site: BooruSiteConfig): Boolean =
        capabilitiesFor(site).detail.supportsPools

    fun supportsNotes(site: BooruSiteConfig): Boolean =
        capabilitiesFor(site).detail.supportsTranslationNotes

    fun supportsAutocomplete(site: BooruSiteConfig): Boolean =
        capabilitiesFor(site).tags.supportsAutocomplete

    fun resolveMediaHeaders(site: BooruSiteConfig, url: String): Map<String, String> =
        createSource(site).resolveMediaHeaders(url)

    suspend fun searchSafely(
        settings: BooruSourcesSettings,
        site: BooruSiteConfig,
        query: ArtworkQuery
    ): Result<ArtworkPage> {
        val featureId = "source:booru:${site.id}"
        return try {
            val source = createSource(site)
            val capabilities = resolveCapabilities(site, source)
            val effectiveRating = minRating(query.maxRating, site.maxRating, settings.defaultMaxRating)
            val mediaTranslation = org.ptilo.core.domain.source.ArtworkMediaFilterSupport.translateForEngine(
                engineType = site.engineType,
                siteDisplayName = site.displayName,
                filter = query.mediaFilter
            )
            if (!mediaTranslation.supportedBySite) {
                PtiloFaultRegistry.clearFault(featureId)
                return Result.success(
                    ArtworkPage(
                        sourceId = site.id,
                        items = emptyList(),
                        nextCursor = null,
                        hasMore = false,
                        warning = mediaTranslation.warning
                    )
                )
            }
            val combinedTagQuery = buildList {
                query.effectiveTagString().takeIf { it.isNotBlank() }?.let { add(it) }
                addAll(mediaTranslation.remoteTokens)
            }.joinToString(" ").trim()
            val plan = SearchExecutionPlanner.plan(combinedTagQuery, capabilities)
            val remoteQuery = query.copy(
                rawQuery = plan.remoteQuery,
                tags = emptyList(),
                excludedTags = emptyList(),
                maxRating = effectiveRating
            )
            val rawPage = source.search(remoteQuery)
            val combinedBlacklist = settings.globalBlacklistTags + site.blacklistTags
            val afterBlacklist = BooruFilterEvaluator.filterArtworks(
                items = rawPage.items,
                maxRating = effectiveRating,
                blacklistRules = combinedBlacklist
            )
            val afterPlan = plan.localPredicate?.let { predicate ->
                afterBlacklist.filter(predicate)
            } ?: afterBlacklist
            val finalItems = if (query.mediaFilter != org.ptilo.core.domain.source.ArtworkMediaFilter.ALL) {
                afterPlan.filter { org.ptilo.core.domain.source.ArtworkMediaFilterSupport.matches(it, query.mediaFilter) }
            } else {
                afterPlan
            }
            val mergedWarning = buildList {
                mediaTranslation.warning?.takeIf { it.isNotBlank() }?.let { add(it) }
                rawPage.warning?.takeIf { it.isNotBlank() }?.let { add(it) }
                addAll(plan.warnings)
            }.distinct().joinToString("；").ifBlank { null }
            PtiloFaultRegistry.clearFault(featureId)
            Result.success(rawPage.copy(items = finalItems, warning = mergedWarning))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(
                featureId = featureId,
                featureTitle = "Booru 图源: ${site.displayName}",
                throwable = t,
                quarantine = false
            )
            Result.failure(t)
        }
    }

    suspend fun getPopularSafely(
        settings: BooruSourcesSettings,
        site: BooruSiteConfig,
        period: PopularPeriod = PopularPeriod.DAY,
        page: Int = 1,
        limit: Int = 30
    ): Result<ArtworkPage> {
        val featureId = "source:booru:${site.id}"
        return try {
            val source = createSource(site) as? PopularPostsCapable
                ?: return Result.failure(UnsupportedOperationException("${site.displayName} 暂不支持热门榜单"))
            val effectiveRating = minRating(null, site.maxRating, settings.defaultMaxRating)
            val rawPage = source.getPopularPosts(period = period, page = page, limit = limit)
            val combinedBlacklist = settings.globalBlacklistTags + site.blacklistTags
            val filtered = BooruFilterEvaluator.filterArtworks(
                items = rawPage.items,
                maxRating = effectiveRating,
                blacklistRules = combinedBlacklist
            )
            PtiloFaultRegistry.clearFault(featureId)
            Result.success(rawPage.copy(items = filtered))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(
                featureId = featureId,
                featureTitle = "Booru 热门: ${site.displayName}",
                throwable = t,
                quarantine = false
            )
            Result.failure(t)
        }
    }

    suspend fun getRelatedSafely(
        site: BooruSiteConfig,
        nativeId: String
    ): List<UnifiedArtwork> {
        val featureId = "source:booru:${site.id}"
        return try {
            val source = createSource(site) as? PostRelationsCapable ?: return emptyList()
            source.getRelatedPosts(nativeId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(
                featureId = featureId,
                featureTitle = "Booru 关联作品: ${site.displayName}",
                throwable = t,
                quarantine = false
            )
            emptyList()
        }
    }

    suspend fun getDetailSafely(
        site: BooruSiteConfig,
        nativeId: String
    ): Result<UnifiedArtwork?> {
        val featureId = "source:booru:${site.id}"
        return try {
            val item = createSource(site).getDetail(nativeId)
            PtiloFaultRegistry.clearFault(featureId)
            Result.success(item)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(
                featureId = featureId,
                featureTitle = "Booru 图源: ${site.displayName}",
                throwable = t,
                quarantine = false
            )
            Result.failure(t)
        }
    }

    suspend fun autocompleteTagsSafely(
        site: BooruSiteConfig,
        prefix: String,
        limit: Int = 15
    ): List<TagSuggestion> {
        val featureId = "source:booru:${site.id}"
        return try {
            val source = createSource(site) as? TagAutocompleteCapable ?: return emptyList()
            source.autocompleteTags(prefix, limit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(
                featureId = featureId,
                featureTitle = "Booru 标签补全: ${site.displayName}",
                throwable = t,
                quarantine = false
            )
            emptyList()
        }
    }

    suspend fun diagnoseSafely(site: BooruSiteConfig): BooruDiagnosticResult {
        val client = BooruHttpClientFactory.buildClient(site, globalProxyProvider(), baseClient)
        return BooruSourceDiagnostics.diagnose(site, client)
    }

    suspend fun verifyAccountSafely(site: BooruSiteConfig): BooruAccountVerifyResult {
        val client = BooruHttpClientFactory.buildClient(site, globalProxyProvider(), baseClient)
        return BooruSourceDiagnostics.verifyAccount(site, client)
    }

    suspend fun listPoolsSafely(
        site: BooruSiteConfig,
        query: String = "",
        page: Int = 1
    ): List<ArtworkPool> {
        val featureId = "source:booru:${site.id}"
        return try {
            val source = createSource(site) as? PoolCapable ?: return emptyList()
            source.listPools(query, page)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(featureId, "Booru 图集池: ${site.displayName}", t, quarantine = false)
            emptyList()
        }
    }

    suspend fun getPoolPostsSafely(
        settings: BooruSourcesSettings,
        site: BooruSiteConfig,
        poolId: String,
        page: Int = 1
    ): Result<ArtworkPage> {
        val featureId = "source:booru:${site.id}"
        return try {
            val source = createSource(site) as? PoolCapable
                ?: return Result.failure(UnsupportedOperationException("${site.displayName} 暂不支持图集池"))
            val rawPage = source.getPoolPosts(poolId, page)
            val effectiveRating = minRating(null, site.maxRating, settings.defaultMaxRating)
            val filtered = BooruFilterEvaluator.filterArtworks(
                items = rawPage.items,
                maxRating = effectiveRating,
                blacklistRules = settings.globalBlacklistTags + site.blacklistTags
            )
            Result.success(rawPage.copy(items = filtered))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(featureId, "Booru 图集作品: ${site.displayName}", t, quarantine = false)
            Result.failure(t)
        }
    }

    suspend fun getTranslationNotesSafely(
        site: BooruSiteConfig,
        nativeId: String
    ): List<ArtworkTranslationNote> {
        val featureId = "source:booru:${site.id}"
        return try {
            val source = createSource(site) as? TranslationNotesCapable ?: return emptyList()
            source.getTranslationNotes(nativeId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(featureId, "Booru 翻译便签: ${site.displayName}", t, quarantine = false)
            emptyList()
        }
    }

    private fun resolveCapabilities(site: BooruSiteConfig, source: ArtworkSource): ProviderCapabilities {
        val base = ProviderCapabilityRegistry.forBooruSite(site)
        return base.copy(
            search = base.search.copy(
                supportsAutocomplete = source is TagAutocompleteCapable
            ),
            gallery = base.gallery.copy(
                supportsPopular = source is PopularPostsCapable
            ),
            detail = base.detail.copy(
                supportsPools = source is PoolCapable,
                supportsTranslationNotes = source is TranslationNotesCapable,
                supportsRelatedPosts = source is PostRelationsCapable
            ),
            tags = base.tags.copy(
                supportsAutocomplete = source is TagAutocompleteCapable
            )
        )
    }

    private fun minRating(
        requested: ContentRating?,
        siteMax: ContentRating,
        globalDefault: ContentRating
    ): ContentRating {
        val candidates = listOfNotNull(requested, siteMax, globalDefault)
        return candidates.minByOrNull { it.severity } ?: ContentRating.SENSITIVE
    }
}
