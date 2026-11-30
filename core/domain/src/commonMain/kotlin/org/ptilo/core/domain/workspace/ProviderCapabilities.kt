package org.ptilo.core.domain.workspace

import kotlinx.serialization.Serializable
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig

@Serializable
enum class PaginationType {
    PAGE_NUMBER,
    CURSOR,
    OFFSET
}

@Serializable
enum class SortOption {
    LATEST,
    POPULAR_DAY,
    POPULAR_WEEK,
    POPULAR_MONTH,
    SCORE,
    BOOKMARKS
}

/**
 * Provider 运行时能力状态：同一协议/同一站点会因是否登录或限流呈现不同能力上限。
 */
@Serializable
enum class RuntimeCapabilityState {
    ANONYMOUS,
    AUTHENTICATED,
    RATE_LIMITED,
    UNAVAILABLE
}

@Serializable
data class SearchCapabilities(
    val enabled: Boolean = true,
    val supportsText: Boolean = false,
    val supportsTags: Boolean = true,
    val supportsBooleanOperators: Boolean = true,
    val supportsExclude: Boolean = true,
    val supportsOr: Boolean = false,
    val supportsAutocomplete: Boolean = false,
    val supportsSavedSearch: Boolean = false,
    /** 已知固定单次查询标签上限；`null` 表示无已知固定上限（不代表绝对无限制）。 */
    val maxTags: Int? = null,
    val limitReason: String? = null,
    val supportedSorts: Set<SortOption> = setOf(SortOption.LATEST),
    val pagination: PaginationType = PaginationType.PAGE_NUMBER
)

@Serializable
data class GalleryCapabilities(
    val supportsWaterfall: Boolean = true,
    val supportsPopular: Boolean = false,
    val supportsRecommendations: Boolean = false,
    val supportsMultiPage: Boolean = false
)

@Serializable
data class DetailCapabilities(
    val supportsComments: Boolean = false,
    val supportsPools: Boolean = false,
    val supportsTranslationNotes: Boolean = false,
    val supportsRelatedPosts: Boolean = false,
    val supportsSourceBacklink: Boolean = true
)

@Serializable
data class TagCapabilities(
    val supportsAutocomplete: Boolean = false,
    val supportsCategories: Boolean = false,
    val supportsTranslations: Boolean = true
)

@Serializable
data class FavoriteCapabilities(
    val supportsRemoteFavorite: Boolean = false,
    val supportsLocalKeep: Boolean = true
)

@Serializable
data class MediaCapabilities(
    val supportsOriginalDownload: Boolean = true,
    val supportsUgoira: Boolean = false,
    val supportsVideo: Boolean = false
)

/**
 * 参数化能力声明契约：由具体 Provider 实例与运行时状态产出，UI 根据能力与限制决定控件与降级提示，
 * 不再通过 `if (isPixiv)` 或 `site.engineType` 硬编码。
 */
@Serializable
data class ProviderCapabilities(
    val search: SearchCapabilities = SearchCapabilities(),
    val gallery: GalleryCapabilities = GalleryCapabilities(),
    val detail: DetailCapabilities = DetailCapabilities(),
    val tags: TagCapabilities = TagCapabilities(),
    val favorites: FavoriteCapabilities = FavoriteCapabilities(),
    val media: MediaCapabilities = MediaCapabilities(),
    val runtimeState: RuntimeCapabilityState = RuntimeCapabilityState.ANONYMOUS
)

object ProviderCapabilityRegistry {
    fun forProvider(
        providerId: String,
        authenticated: Boolean = false,
        runtimeState: RuntimeCapabilityState = if (authenticated) {
            RuntimeCapabilityState.AUTHENTICATED
        } else {
            RuntimeCapabilityState.ANONYMOUS
        }
    ): ProviderCapabilities = when (providerId) {
        ProviderIds.PIXIV -> ProviderCapabilities(
            search = SearchCapabilities(
                enabled = true,
                supportsText = true,
                supportsTags = true,
                supportsBooleanOperators = true,
                supportsExclude = true,
                supportsOr = true,
                supportsAutocomplete = true,
                supportsSavedSearch = true,
                maxTags = null,
                supportedSorts = setOf(SortOption.LATEST, SortOption.POPULAR_DAY, SortOption.BOOKMARKS),
                pagination = PaginationType.OFFSET
            ),
            gallery = GalleryCapabilities(
                supportsWaterfall = true,
                supportsPopular = true,
                supportsRecommendations = true,
                supportsMultiPage = true
            ),
            detail = DetailCapabilities(
                supportsComments = true,
                supportsPools = false,
                supportsTranslationNotes = false,
                supportsRelatedPosts = true,
                supportsSourceBacklink = true
            ),
            tags = TagCapabilities(supportsAutocomplete = true, supportsCategories = false, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsRemoteFavorite = true, supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true, supportsUgoira = true, supportsVideo = false),
            runtimeState = runtimeState
        )

        ProviderIds.DANBOORU_V2 -> ProviderCapabilities(
            search = SearchCapabilities(
                enabled = true,
                supportsText = false,
                supportsTags = true,
                supportsBooleanOperators = true,
                supportsExclude = true,
                supportsOr = true,
                supportsAutocomplete = true,
                supportsSavedSearch = authenticated,
                maxTags = if (authenticated) null else 2,
                limitReason = if (authenticated) {
                    "已配置 Danbooru 账号凭证，按账号等级标签上限执行"
                } else {
                    "Danbooru 匿名/免费访问单次查询最多 2 个标签，超出标签将自动转为本地后置过滤"
                },
                supportedSorts = setOf(
                    SortOption.LATEST,
                    SortOption.POPULAR_DAY,
                    SortOption.POPULAR_WEEK,
                    SortOption.POPULAR_MONTH,
                    SortOption.SCORE
                ),
                pagination = PaginationType.CURSOR
            ),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = true),
            detail = DetailCapabilities(supportsPools = true, supportsTranslationNotes = true, supportsRelatedPosts = true),
            tags = TagCapabilities(supportsAutocomplete = true, supportsCategories = true, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsRemoteFavorite = false, supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true, supportsVideo = true),
            runtimeState = runtimeState
        )

        ProviderIds.GELBOORU_DAPI -> ProviderCapabilities(
            search = SearchCapabilities(
                enabled = true,
                supportsExclude = true,
                supportsOr = true,
                supportsAutocomplete = true,
                maxTags = null,
                pagination = PaginationType.PAGE_NUMBER
            ),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = false),
            detail = DetailCapabilities(supportsRelatedPosts = false),
            tags = TagCapabilities(supportsAutocomplete = true, supportsCategories = true, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true, supportsVideo = true),
            runtimeState = runtimeState
        )

        ProviderIds.MOEBOORU -> ProviderCapabilities(
            search = SearchCapabilities(
                enabled = true,
                supportsExclude = true,
                supportsOr = false,
                supportsAutocomplete = true,
                maxTags = if (authenticated) null else 6,
                limitReason = if (authenticated) {
                    null
                } else {
                    "部分 Moebooru 站点对匿名查询存在标签数量限制，超出部分将转为本地后置过滤"
                },
                supportedSorts = setOf(
                    SortOption.LATEST,
                    SortOption.POPULAR_DAY,
                    SortOption.POPULAR_WEEK,
                    SortOption.POPULAR_MONTH,
                    SortOption.SCORE
                ),
                pagination = PaginationType.PAGE_NUMBER
            ),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = true),
            detail = DetailCapabilities(supportsRelatedPosts = true),
            tags = TagCapabilities(supportsAutocomplete = true, supportsCategories = true, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true),
            runtimeState = runtimeState
        )

        ProviderIds.E621 -> ProviderCapabilities(
            search = SearchCapabilities(
                enabled = true,
                supportsExclude = true,
                supportsOr = true,
                supportsAutocomplete = true,
                maxTags = 40,
                limitReason = "e621 接口单次查询最多 40 个标签",
                pagination = PaginationType.CURSOR
            ),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = false),
            detail = DetailCapabilities(supportsRelatedPosts = true),
            tags = TagCapabilities(supportsAutocomplete = true, supportsCategories = true, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true, supportsVideo = true),
            runtimeState = runtimeState
        )

        ProviderIds.WALLHAVEN -> ProviderCapabilities(
            search = SearchCapabilities(
                enabled = true,
                supportsText = true,
                supportsTags = true,
                supportsExclude = true,
                supportsOr = false,
                supportsAutocomplete = false,
                maxTags = null,
                supportedSorts = setOf(
                    SortOption.LATEST,
                    SortOption.POPULAR_DAY,
                    SortOption.POPULAR_WEEK,
                    SortOption.POPULAR_MONTH
                ),
                pagination = PaginationType.PAGE_NUMBER
            ),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = true),
            detail = DetailCapabilities(supportsSourceBacklink = true),
            tags = TagCapabilities(supportsAutocomplete = false, supportsCategories = false, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true),
            runtimeState = runtimeState
        )

        ProviderIds.ANIME_PICTURES -> ProviderCapabilities(
            search = SearchCapabilities(
                enabled = true,
                supportsExclude = true,
                supportsOr = false,
                supportsAutocomplete = false,
                maxTags = null,
                supportedSorts = setOf(
                    SortOption.LATEST,
                    SortOption.POPULAR_DAY,
                    SortOption.POPULAR_WEEK,
                    SortOption.POPULAR_MONTH
                ),
                pagination = PaginationType.PAGE_NUMBER
            ),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = true),
            detail = DetailCapabilities(supportsSourceBacklink = true),
            tags = TagCapabilities(supportsAutocomplete = false, supportsCategories = true, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true),
            runtimeState = runtimeState
        )

        else -> ProviderCapabilities(runtimeState = runtimeState)
    }

    fun forBooruEngine(engineType: BooruEngineType, authenticated: Boolean = false): ProviderCapabilities =
        forProvider(ProviderIds.fromBooruEngine(engineType), authenticated = authenticated)

    fun forBooruSite(
        site: BooruSiteConfig,
        runtimeStateOverride: RuntimeCapabilityState? = null
    ): ProviderCapabilities {
        val authenticated = site.hasAccountCredentials()
        val effectiveState = runtimeStateOverride ?: if (authenticated) {
            RuntimeCapabilityState.AUTHENTICATED
        } else {
            RuntimeCapabilityState.ANONYMOUS
        }
        return forProvider(
            providerId = ProviderIds.fromBooruEngine(site.engineType),
            authenticated = authenticated,
            runtimeState = effectiveState
        )
    }
}
