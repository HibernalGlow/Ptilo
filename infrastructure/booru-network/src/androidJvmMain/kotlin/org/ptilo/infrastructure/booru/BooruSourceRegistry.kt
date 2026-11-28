package org.ptilo.infrastructure.booru

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.ArtworkSource
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruFilterEvaluator
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruSourcesSettings
import org.ptilo.core.domain.source.PopularPeriod
import org.ptilo.core.domain.source.PopularPostsCapable
import org.ptilo.core.domain.source.PostRelationsCapable
import org.ptilo.core.domain.source.TagAutocompleteCapable
import org.ptilo.core.domain.source.TagSuggestion

/**
 * 统一 Booru 图源注册表与故障隔离门面：
 * - 按站点配置创建/缓存 6 大内置协议引擎（Danbooru v2 / Gelbooru DAPI / Moebooru / e621 / Wallhaven / Anime-Pictures）；
 * - 统一提供检索、热门榜单、详情、关联作品、标签补全与连接诊断，全部经由 [PtiloFaultRegistry] 隔离保护。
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

    fun supportsPopular(site: BooruSiteConfig): Boolean = when (site.engineType) {
        BooruEngineType.DANBOORU_V2,
        BooruEngineType.MOEBOORU,
        BooruEngineType.WALLHAVEN,
        BooruEngineType.ANIME_PICTURES -> true
        else -> false
    }

    suspend fun searchSafely(
        settings: BooruSourcesSettings,
        site: BooruSiteConfig,
        query: ArtworkQuery
    ): Result<ArtworkPage> {
        val featureId = "source:booru:${site.id}"
        return try {
            val source = createSource(site)
            val effectiveRating = minRating(query.maxRating, site.maxRating, settings.defaultMaxRating)
            val rawPage = source.search(query.copy(maxRating = effectiveRating))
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

    fun supportsPools(site: BooruSiteConfig): Boolean = site.engineType == BooruEngineType.DANBOORU_V2

    fun supportsNotes(site: BooruSiteConfig): Boolean = site.engineType == BooruEngineType.DANBOORU_V2

    suspend fun listPoolsSafely(
        site: BooruSiteConfig,
        query: String = "",
        page: Int = 1
    ): List<org.ptilo.core.domain.source.ArtworkPool> {
        val featureId = "source:booru:${site.id}"
        return try {
            val source = createSource(site) as? org.ptilo.core.domain.source.PoolCapable ?: return emptyList()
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
            val source = createSource(site) as? org.ptilo.core.domain.source.PoolCapable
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
    ): List<org.ptilo.core.domain.source.ArtworkTranslationNote> {
        val featureId = "source:booru:${site.id}"
        return try {
            val source = createSource(site) as? org.ptilo.core.domain.source.TranslationNotesCapable ?: return emptyList()
            source.getTranslationNotes(nativeId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(featureId, "Booru 翻译便签: ${site.displayName}", t, quarantine = false)
            emptyList()
        }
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
