package org.ptilo.infrastructure.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.PtiloExtensionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruProxyConfig
import org.ptilo.core.domain.source.BooruProxyMode
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruSourcesSettings

class BooruSettingsCodecTest {

    @Test
    fun roundTripsBooruSourcesSettingsUnderPtiloExtensions() {
        val customSite = BooruSiteConfig(
            id = "booru.custom",
            displayName = "My Booru",
            engineType = BooruEngineType.GELBOORU_DAPI,
            baseUrl = "https://booru.example.test",
            enabled = true,
            builtIn = false,
            apiKey = "secret_key",
            userId = "42",
            proxy = BooruProxyConfig(mode = BooruProxyMode.HTTP, host = "127.0.0.1", port = 8080),
            blacklistTags = listOf("sketch", "guro")
        )
        val original = PtiloSettings(
            ptiloExtensions = PtiloExtensionSettings(
                booru = BooruSourcesSettings(
                    enabled = true,
                    activeSourceId = "booru.custom",
                    globalBlacklistTags = listOf("comic monochrome"),
                    defaultMaxRating = ContentRating.GENERAL,
                    sites = listOf(customSite)
                )
            )
        )

        val json = ShaftSettingsCompat.exportToJson(original, includeDesktopSection = true)
        val restored = ShaftSettingsCompat.importFromJson(json).settings
        assertEquals(original.ptiloExtensions.booru, restored.ptiloExtensions.booru)
    }

    @Test
    fun missingBooruSectionFallsBackToDefaultsSafely() {
        val restored = ShaftSettingsCompat.importFromJson("""{"ptiloExtensions":{}}""").settings
        assertEquals(SourceIds.PIXIV, restored.ptiloExtensions.booru.activeSourceId)
        assertTrue(restored.ptiloExtensions.booru.sites.isNotEmpty())
    }
}
