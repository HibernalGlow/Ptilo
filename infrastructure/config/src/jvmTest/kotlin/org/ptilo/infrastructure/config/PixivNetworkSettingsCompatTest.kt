package org.ptilo.infrastructure.config

import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode.*
import org.ptilo.core.domain.network.PixivNetworkPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PixivNetworkSettingsCompatTest {
    @Test
    fun perTargetPreferencesRoundTripThroughShaftExport() {
        val settings = PtiloSettings(
            network = PixivConnectionSettings(
                pixivNetworkPolicy = PixivNetworkPolicy(QUIC, ENHANCED, STANDARD, COMPATIBLE),
            ),
        )
        val imported = ShaftSettingsCompat.importFromJson(ShaftSettingsCompat.exportToJson(settings)).settings
        assertEquals(settings.pixivNetworkPolicy, imported.pixivNetworkPolicy)
    }

    @Test
    fun legacyAndMalformedFieldsKeepOtherTargetsIndependent() {
        val imported = ShaftSettingsCompat.importFromJson(
            """{"autoFuckChina":true,"ptiloExtensions":{"pixivNetworkPolicy":{"appApi":[],"oauth":"future","web":"QUIC"}}}"""
        ).settings
        assertEquals(PixivNetworkPolicy(web = QUIC), imported.pixivNetworkPolicy)
        val edited = assertNotNull(ShaftSettingsCompat.setByKey(imported, "network.imageMode", "compatible"))
        assertEquals(PixivNetworkPolicy(web = QUIC, image = COMPATIBLE), edited.pixivNetworkPolicy)
        assertEquals("COMPATIBLE", ShaftSettingsCompat.getByKey(edited, "NETWORK.IMAGEMODE"))
        assertNull(ShaftSettingsCompat.setByKey(edited, "network.imageMode", "unknown"))
    }
}
