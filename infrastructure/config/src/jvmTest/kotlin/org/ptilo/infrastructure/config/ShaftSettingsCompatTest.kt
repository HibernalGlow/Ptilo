package org.ptilo.infrastructure.config

import org.junit.Assert.*
import org.junit.Test
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.AppearanceSettings
import org.ptilo.core.domain.ArtworkDetailSettings
import org.ptilo.core.domain.BrowsingSettings
import org.ptilo.core.domain.CloudSyncSettings
import org.ptilo.core.domain.DownloadSettings
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings

class ShaftSettingsCompatTest {

    @Test
    fun testImportStripsSensitiveKeysAndPreservesUnknown() {
        val raw = """
            {
              "autoFuckChina": true,
              "useSecureDns": false,
              "imageHostMode": 2,
              "appApiProxy": "https://proxy.example.com",
              "accessToken": "secret_value",
              "cookie": "PHPSESSID=123",
              "unknownFutureFlag": 42
            }
        """.trimIndent()

        val result = ShaftSettingsCompat.importFromJson(raw)
        assertTrue(result.settings.directConnect)
        assertFalse(result.settings.useSecureDns)
        assertEquals(ImageHostMode.PIXIV_RE, result.settings.imageHostMode)
        assertEquals("https://proxy.example.com", result.settings.appApiProxy)
        assertEquals(1, result.preservedUnknownFields)
        assertEquals(2, result.strippedSensitiveKeys)
    }

    @Test
    fun testDotPathGetAndSet() {
        val initial = PtiloSettings()
        assertEquals("PIXIV", ShaftSettingsCompat.getByKey(initial, "network.imageHostMode"))

        val updated = ShaftSettingsCompat.setByKey(initial, "network.imageHostMode", "PIXIV_NL")
        assertNotNull(updated)
        assertEquals(ImageHostMode.PIXIV_NL, updated!!.imageHostMode)
        assertNull(ShaftSettingsCompat.setByKey(initial, "network.imageHostMode", "INVALID_MODE"))
    }

    @Test
    fun testAppearanceAndSidebarExportImportRoundTrip() {
        val custom = PtiloSettings(
            appearance = AppearanceSettings(
                appTheme = "dark",
                seedColorArgb = 0xFF336699L,
                blackTheme = true,
                appLanguage = "en",
            ),
            navigation = NavigationSettings(useSidebarNavigation = true),
            network = PixivConnectionSettings(githubProxy = "https://gh.example.com/"),
        )
        val exported = ShaftSettingsCompat.exportToJson(custom)
        val imported = ShaftSettingsCompat.importFromJson(exported).settings

        assertEquals("dark", imported.appTheme)
        assertEquals(0xFF336699L, imported.seedColorArgb)
        assertTrue(imported.blackTheme)
        assertTrue(imported.useSidebarNavigation)
        assertEquals("en", imported.appLanguage)
        assertEquals("https://gh.example.com/", imported.githubProxy)
    }

    @Test
    fun testPredictiveBackAndConfirmExitRoundTrip() {
        val custom = PtiloSettings(
            navigation = NavigationSettings(predictiveBackEnabled = false, confirmExitEnabled = true),
        )
        val exported = ShaftSettingsCompat.exportToJson(custom)
        val imported = ShaftSettingsCompat.importFromJson(exported).settings

        assertFalse(imported.predictiveBackEnabled)
        assertTrue(imported.confirmExitEnabled)

        assertEquals("false", ShaftSettingsCompat.getByKey(imported, "ui.predictiveback"))
        assertEquals("true", ShaftSettingsCompat.getByKey(imported, "ui.confirmexit"))

        val toggled = ShaftSettingsCompat.setByKey(imported, "ui.predictiveback", "true")!!
        assertTrue(toggled.predictiveBackEnabled)

        val exitToggled = ShaftSettingsCompat.setByKey(toggled, "ui.confirmexit", "false")!!
        assertFalse(exitToggled.confirmExitEnabled)
    }

    @Test
    fun testHideSingleArtworkTabDefaultsOnAndPersistsOptOut() {
        val legacy = ShaftSettingsCompat.importFromJson("{}").settings
        assertTrue(legacy.hideSingleArtworkTab)

        val custom = legacy.copy(artworkDetail = legacy.artworkDetail.copy(hideSingleArtworkTab = false))
        val imported = ShaftSettingsCompat.importFromJson(ShaftSettingsCompat.exportToJson(custom)).settings
        assertFalse(imported.hideSingleArtworkTab)
    }

    @Test
    fun testDetailSidebarWidthAndPlaceholderRoundTrip() {
        val custom = PtiloSettings(
            artworkDetail = ArtworkDetailSettings(detailSidebarWidthDp = 480, detailSidebarPlaceholderEnabled = true),
        )
        val imported = ShaftSettingsCompat.importFromJson(ShaftSettingsCompat.exportToJson(custom)).settings
        assertEquals(480, imported.detailSidebarWidthDp)
        assertTrue(imported.detailSidebarPlaceholderEnabled)

        val clamped = ShaftSettingsCompat.importFromJson(
            """{"ptiloExtensions":{"detailSidebarWidthDp":9999}}"""
        ).settings
        assertEquals(820, clamped.detailSidebarWidthDp) // matches UI slider max (DETAIL_SIDEBAR_MAX_WIDTH_DP)
        assertFalse(clamped.detailSidebarPlaceholderEnabled)
    }

    @Test
    fun testThumbnailBarSettingsRoundTrip() {
        val custom = PtiloSettings(
            artworkDetail = ArtworkDetailSettings(
                thumbnailBar = org.ptilo.core.domain.DetailThumbnailBarSettings(
                    indicatorPosition = org.ptilo.core.domain.ThumbnailPageIndicatorPosition.RIGHT,
                    containerStyle = org.ptilo.core.domain.ThumbnailStripContainerStyle.ROUNDED_CARD,
                    itemShape = org.ptilo.core.domain.ThumbnailItemShape.CIRCLE,
                    thumbnailSizeDp = 48,
                    maxVisibleThumbnails = 7,
                    showPageIndicator = true,
                    enableSpringMorph = false,
                )
            )
        )
        val exported = ShaftSettingsCompat.exportToJson(custom)
        val imported = ShaftSettingsCompat.importFromJson(exported).settings
        val bar = imported.thumbnailBar
        assertEquals(org.ptilo.core.domain.ThumbnailPageIndicatorPosition.RIGHT, bar.indicatorPosition)
        assertEquals(org.ptilo.core.domain.ThumbnailStripContainerStyle.ROUNDED_CARD, bar.containerStyle)
        assertEquals(org.ptilo.core.domain.ThumbnailItemShape.CIRCLE, bar.itemShape)
        assertEquals(48, bar.thumbnailSizeDp)
        assertEquals(7, bar.maxVisibleThumbnails)
        assertTrue(bar.showPageIndicator)
        assertFalse(bar.enableSpringMorph)
    }

    @Test
    fun testBusinessTogglesAndExternalProgramsSurviveRoundTrip() {
        val custom = PtiloSettings(
            browsing = BrowsingSettings(filterMutedInFeeds = true),
            navigation = NavigationSettings(showR18TabInRecommend = true),
        ).let { settings ->
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(
                    externalImageProgram = "/usr/bin/eog",
                    externalNovelProgram = "/usr/bin/okular",
                )
            )
        }
        val imported = ShaftSettingsCompat.importFromJson(ShaftSettingsCompat.exportToJson(custom)).settings
        assertTrue("filterMutedInFeeds must persist", imported.filterMutedInFeeds)
        assertTrue("showR18TabInRecommend must persist", imported.showR18TabInRecommend)
        assertEquals("/usr/bin/eog", imported.ptiloExtensions.externalImageProgram)
        assertEquals("/usr/bin/okular", imported.ptiloExtensions.externalNovelProgram)
        // defaultNovelExportFormat is consumed from novelReader; export now writes that copy.
        val withNovel = custom.copy(novelReader = custom.novelReader.copy(defaultNovelExportFormat = "md"))
        val importedNovel = ShaftSettingsCompat.importFromJson(ShaftSettingsCompat.exportToJson(withNovel)).settings
        assertEquals("md", importedNovel.defaultNovelExportFormat)
    }

    @Test
    fun testUpstreamShaftRootFieldsAndPtiloExtensionsIsolation() {
        val custom = PtiloSettings(
            network = PixivConnectionSettings(directConnect = true, imageReadTimeoutSeconds = 18),
            appearance = AppearanceSettings(legacyShaftAppLanguage = "ja", appLanguage = "zh", appTheme = "dark"),
            download = DownloadSettings(maxConcurrentDownloads = 5),
            browsing = BrowsingSettings(aiBlockStrength = 2, aiBlockExemptAuthorIds = listOf(1001L, 2002L)),
            navigation = NavigationSettings(useSidebarNavigation = true),
        )
        val exported = ShaftSettingsCompat.exportToJson(custom)
        // 验证根字段与 Shaft 原生字段 1:1 一致
        assertTrue(exported.contains("\"autoFuckChina\": true"))
        assertTrue(exported.contains("\"imageReadTimeoutSeconds\": 18"))
        assertTrue(exported.contains("\"maxConcurrentDownloads\": 5"))
        assertTrue(exported.contains("\"aiBlockStrength\": 2"))
        assertTrue(exported.contains("\"appLanguage\": \"ja\""))
        // 验证 Ptilo 专属设置隔离在 ptiloExtensions 下
        assertTrue(exported.contains("\"ptiloExtensions\""))

        val imported = ShaftSettingsCompat.importFromJson(exported).settings
        assertTrue(imported.directConnect)
        assertEquals("ja", imported.legacyShaftAppLanguage)
        assertEquals(18, imported.imageReadTimeoutSeconds)
        assertEquals(5, imported.maxConcurrentDownloads)
        assertEquals(2, imported.aiBlockStrength)
        assertEquals(listOf(1001L, 2002L), imported.aiBlockExemptAuthorIds)
        assertEquals("zh", imported.appLanguage)
        assertEquals("dark", imported.appTheme)
        assertTrue(imported.useSidebarNavigation)
    }

    @Test
    fun testAccountExportIsOptInAndRoundTrips() {
        val account = AccountSession(
            userId = 42L,
            userName = "tester",
            userAccount = "tester_account",
            avatarUrl = "https://example.com/a.png",
            accessToken = "access",
            refreshToken = "refresh",
            expiresAt = 1000L,
            isPremium = true
        )
        val settings = PtiloSettings(sync = CloudSyncSettings(syncIncludeAccount = true))

        val withoutAccount = ShaftSettingsCompat.exportToJson(settings)
        assertFalse(withoutAccount.contains("ptiloAccount"))
        assertFalse(withoutAccount.contains("\"refreshToken\""))

        val withAccount = ShaftSettingsCompat.exportToJson(settings, account = account)
        assertTrue(withAccount.contains("\"ptiloAccount\""))
        val result = ShaftSettingsCompat.importFromJson(withAccount)
        assertTrue(result.settings.syncIncludeAccount)
        assertNotNull(result.account)
        val restored = result.account!!
        assertEquals(42L, restored.userId)
        assertEquals("tester", restored.userName)
        assertEquals("access", restored.accessToken)
        assertEquals("refresh", restored.refreshToken)
        assertTrue(restored.isPremium)
        assertNull(ShaftSettingsCompat.importFromJson(withoutAccount).account)
    }
}
