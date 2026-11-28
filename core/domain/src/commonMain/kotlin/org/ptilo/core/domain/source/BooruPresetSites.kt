package org.ptilo.core.domain.source

import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.SourceIds

/**
 * 内置 Booru 站点预设列表：默认提供安全分级预设，用户可在设置页自由启用、修改地址或添加任意自定义 Booru 站点。
 */
object BooruPresetSites {
    fun defaults(): List<BooruSiteConfig> = listOf(
        BooruSiteConfig(
            id = SourceIds.BOORU_SAFEBOORU_DONMAI,
            displayName = "Safebooru (Danbooru v2)",
            engineType = BooruEngineType.DANBOORU_V2,
            baseUrl = "https://safebooru.donmai.us",
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 250L,
            maxRating = ContentRating.GENERAL
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_SAFEBOORU_ORG,
            displayName = "Safebooru.org (Gelbooru DAPI)",
            engineType = BooruEngineType.GELBOORU_DAPI,
            baseUrl = "https://safebooru.org",
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 300L,
            maxRating = ContentRating.GENERAL
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_KONACHAN,
            displayName = "Konachan (Moebooru)",
            engineType = BooruEngineType.MOEBOORU,
            baseUrl = "https://konachan.net",
            enabled = false,
            builtIn = true,
            minRequestIntervalMs = 300L,
            maxRating = ContentRating.GENERAL
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_WALLHAVEN,
            displayName = "Wallhaven",
            engineType = BooruEngineType.WALLHAVEN,
            baseUrl = "https://wallhaven.cc",
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 400L,
            maxRating = ContentRating.GENERAL
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_ANIME_PICTURES,
            displayName = "Anime-Pictures",
            engineType = BooruEngineType.ANIME_PICTURES,
            baseUrl = "https://anime-pictures.net",
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 400L,
            maxRating = ContentRating.GENERAL
        )
    )
}
