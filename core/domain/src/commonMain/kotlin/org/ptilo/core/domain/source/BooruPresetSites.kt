package org.ptilo.core.domain.source

import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.SourceIds

/**
 * 内置 Booru 站点预设列表（对齐 BooruFlow 全部 8 大图源）：
 * Yande.re、Konachan.net、Konachan.com、Danbooru、AIBooru、Gelbooru、Wallhaven、Anime-Pictures。
 * 用户可在设置页自由开关、配置账号凭据、修改地址或添加任意自定义站点。
 */
object BooruPresetSites {
    private fun httpsHost(vararg labels: String): String = "https://${labels.joinToString(".")}"

    fun defaults(): List<BooruSiteConfig> = listOf(
        BooruSiteConfig(
            id = SourceIds.BOORU_YANDERE,
            displayName = "Yande.re",
            engineType = BooruEngineType.MOEBOORU,
            baseUrl = httpsHost("yande", "re"),
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 300L,
            maxRating = ContentRating.SENSITIVE
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_KONACHAN,
            displayName = "Konachan.net",
            engineType = BooruEngineType.MOEBOORU,
            baseUrl = httpsHost("konachan", "net"),
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 300L,
            maxRating = ContentRating.GENERAL
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_KONACHAN_COM,
            displayName = "Konachan.com",
            engineType = BooruEngineType.MOEBOORU,
            baseUrl = httpsHost("konachan", "com"),
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 300L,
            maxRating = ContentRating.SENSITIVE
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_DANBOORU,
            displayName = "Danbooru",
            engineType = BooruEngineType.DANBOORU_V2,
            baseUrl = httpsHost("danbooru", "donmai", "us"),
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 250L,
            maxRating = ContentRating.SENSITIVE
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_AIBOORU,
            displayName = "AIBooru",
            engineType = BooruEngineType.DANBOORU_V2,
            baseUrl = httpsHost("aibooru", "online"),
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 250L,
            maxRating = ContentRating.SENSITIVE
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_GELBOORU,
            displayName = "Gelbooru",
            engineType = BooruEngineType.GELBOORU_DAPI,
            baseUrl = httpsHost("gelbooru", "com"),
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 300L,
            maxRating = ContentRating.SENSITIVE
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_WALLHAVEN,
            displayName = "Wallhaven",
            engineType = BooruEngineType.WALLHAVEN,
            baseUrl = httpsHost("wallhaven", "cc"),
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 1400L,
            maxRating = ContentRating.GENERAL
        ),
        BooruSiteConfig(
            id = SourceIds.BOORU_ANIME_PICTURES,
            displayName = "Anime-Pictures",
            engineType = BooruEngineType.ANIME_PICTURES,
            baseUrl = httpsHost("anime-pictures", "net"),
            enabled = true,
            builtIn = true,
            minRequestIntervalMs = 400L,
            maxRating = ContentRating.GENERAL
        )
    )

    /**
     * 为已有配置自动补齐新增的内置图源（保留用户已保存的账号、开关与自定义站点，不覆盖既有项）。
     */
    fun mergeMissingBuiltIns(existing: List<BooruSiteConfig>): List<BooruSiteConfig> {
        if (existing.isEmpty()) return defaults()
        val existingById = existing.associateBy { it.id }
        val builtIns = defaults()
        val mergedBuiltIns = builtIns.map { preset ->
            val saved = existingById[preset.id]
            if (saved != null) {
                if (saved.id == SourceIds.BOORU_KONACHAN && saved.displayName == "Konachan (Moebooru)") {
                    saved.copy(displayName = preset.displayName)
                } else {
                    saved
                }
            } else {
                preset
            }
        }
        val builtInIds = builtIns.mapTo(HashSet()) { it.id }
        val extras = existing.filterNot { it.id in builtInIds }
        return mergedBuiltIns + extras
    }
}
