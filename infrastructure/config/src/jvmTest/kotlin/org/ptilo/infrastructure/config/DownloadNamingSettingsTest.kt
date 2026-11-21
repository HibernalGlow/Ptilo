package org.ptilo.infrastructure.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.download.OverwritePolicy

class DownloadNamingSettingsTest {
    @Test
    fun defaultsPreserveExistingDownloadBehavior() {
        val settings = ShaftSettingsCompat.importFromJson("{}").settings
        assertEquals(OverwritePolicy.Replace, settings.downloadOverwritePolicy)
        assertTrue(settings.downloadPageIndexFrom1)
        assertFalse(settings.downloadPadPageNumber)
    }

    @Test
    fun extensionSettingsRoundTripAndSupportDotPathAccess() {
        val rename = requireNotNull(ShaftSettingsCompat.setByKey(PtiloSettings(), "download.overwrite", "rename"))
        val settings = rename.copy(download = rename.download.copy(downloadPageIndexFrom1 = false, downloadPadPageNumber = true))
        val decoded = ShaftSettingsCompat.importFromJson(ShaftSettingsCompat.exportToJson(settings)).settings
        assertEquals("Rename", ShaftSettingsCompat.getByKey(decoded, "download.overwrite"))
        assertEquals("false", ShaftSettingsCompat.getByKey(decoded, "download.pageIndexFrom1"))
        assertEquals("true", ShaftSettingsCompat.getByKey(decoded, "download.padPageNumber"))
        assertNull(ShaftSettingsCompat.setByKey(settings, "download.overwrite", "unknown"))
    }
}
