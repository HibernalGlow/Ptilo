package org.ptilo.core.domain.workspace

import kotlinx.serialization.Serializable
import org.ptilo.core.domain.source.BooruEngineType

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

@Serializable
data class SearchCapabilities(
    val supportsText: Boolean = false,
    val supportsTags: Boolean = true,
    val supportsBooleanOperators: Boolean = true,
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
 * 参数化能力声明契约：UI 根据能力决定呈现控件，而非写死 `if (isPixiv)`。
 */
@Serializable
data class ProviderCapabilities(
    val search: SearchCapabilities = SearchCapabilities(),
    val gallery: GalleryCapabilities = GalleryCapabilities(),
    val detail: DetailCapabilities = DetailCapabilities(),
    val tags: TagCapabilities = TagCapabilities(),
    val favorites: FavoriteCapabilities = FavoriteCapabilities(),
    val media: MediaCapabilities = MediaCapabilities()
)

object ProviderCapabilityRegistry {
    fun forProvider(providerId: String): ProviderCapabilities = when (providerId) {
        ProviderIds.PIXIV -> ProviderCapabilities(
            search = SearchCapabilities(
                supportsText = true,
                supportsTags = true,
                supportsBooleanOperators = true,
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
            media = MediaCapabilities(supportsOriginalDownload = true, supportsUgoira = true, supportsVideo = false)
        )

        ProviderIds.DANBOORU_V2 -> ProviderCapabilities(
            search = SearchCapabilities(
                supportsText = false,
                supportsTags = true,
                supportsBooleanOperators = true,
                supportedSorts = setOf(SortOption.LATEST, SortOption.POPULAR_DAY, SortOption.POPULAR_WEEK, SortOption.POPULAR_MONTH, SortOption.SCORE),
                pagination = PaginationType.CURSOR
            ),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = true),
            detail = DetailCapabilities(supportsPools = true, supportsTranslationNotes = true, supportsRelatedPosts = true),
            tags = TagCapabilities(supportsAutocomplete = true, supportsCategories = true, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsRemoteFavorite = false, supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true, supportsVideo = true)
        )

        ProviderIds.GELBOORU_DAPI -> ProviderCapabilities(
            search = SearchCapabilities(pagination = PaginationType.PAGE_NUMBER),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = false),
            detail = DetailCapabilities(supportsRelatedPosts = false),
            tags = TagCapabilities(supportsAutocomplete = true, supportsCategories = true, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true, supportsVideo = true)
        )

        ProviderIds.MOEBOORU -> ProviderCapabilities(
            search = SearchCapabilities(
                supportedSorts = setOf(SortOption.LATEST, SortOption.POPULAR_DAY, SortOption.POPULAR_WEEK, SortOption.POPULAR_MONTH, SortOption.SCORE),
                pagination = PaginationType.PAGE_NUMBER
            ),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = true),
            detail = DetailCapabilities(supportsRelatedPosts = true),
            tags = TagCapabilities(supportsAutocomplete = true, supportsCategories = true, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true)
        )

        ProviderIds.E621 -> ProviderCapabilities(
            search = SearchCapabilities(pagination = PaginationType.CURSOR),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = false),
            detail = DetailCapabilities(supportsRelatedPosts = true),
            tags = TagCapabilities(supportsAutocomplete = true, supportsCategories = true, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true, supportsVideo = true)
        )

        ProviderIds.WALLHAVEN -> ProviderCapabilities(
            search = SearchCapabilities(
                supportsText = true,
                supportsTags = true,
                supportedSorts = setOf(SortOption.LATEST, SortOption.POPULAR_DAY, SortOption.POPULAR_WEEK, SortOption.POPULAR_MONTH),
                pagination = PaginationType.PAGE_NUMBER
            ),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = true),
            detail = DetailCapabilities(supportsSourceBacklink = true),
            tags = TagCapabilities(supportsAutocomplete = false, supportsCategories = false, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true)
        )

        ProviderIds.ANIME_PICTURES -> ProviderCapabilities(
            search = SearchCapabilities(
                supportedSorts = setOf(SortOption.LATEST, SortOption.POPULAR_DAY, SortOption.POPULAR_WEEK, SortOption.POPULAR_MONTH),
                pagination = PaginationType.PAGE_NUMBER
            ),
            gallery = GalleryCapabilities(supportsWaterfall = true, supportsPopular = true),
            detail = DetailCapabilities(supportsSourceBacklink = true),
            tags = TagCapabilities(supportsAutocomplete = false, supportsCategories = true, supportsTranslations = true),
            favorites = FavoriteCapabilities(supportsLocalKeep = true),
            media = MediaCapabilities(supportsOriginalDownload = true)
        )

        else -> ProviderCapabilities()
    }

    fun forBooruEngine(engineType: BooruEngineType): ProviderCapabilities =
        forProvider(ProviderIds.fromBooruEngine(engineType))
}
