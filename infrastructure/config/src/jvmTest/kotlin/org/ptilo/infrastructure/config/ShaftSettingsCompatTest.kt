package org.ptilo.infrastructure.config

import org.junit.Assert.*
import org.junit.Test
import org.ptilo.core.domain.ImageHostMode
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
            appTheme = "dark",
            seedColorArgb = 0xFF336699L,
            blackTheme = true,
            useSidebarNavigation = true,
            appLanguage = "en",
            githubProxy = "https://gh.example.com/"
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
            predictiveBackEnabled = false,
            confirmExitEnabled = true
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
}
