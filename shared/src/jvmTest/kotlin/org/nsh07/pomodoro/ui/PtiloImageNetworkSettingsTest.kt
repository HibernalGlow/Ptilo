package org.nsh07.pomodoro.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.PtiloSettings

class PtiloImageNetworkSettingsTest {
    @Test
    fun imageRequestIdentityTracksNetworkChanges() {
        val settings = PtiloSettings()
        val key = settings.imageNetworkSettings()
        assertNotEquals(key, settings.copy(network = settings.network.copy(imageReadTimeoutSeconds = 8)).imageNetworkSettings())
        assertNotEquals(key, settings.copy(network = settings.network.copy(imageHostMode = ImageHostMode.PIXIV_CAT)).imageNetworkSettings())
        assertNotEquals(key, settings.copy(network = settings.network.copy(directConnect = true)).imageNetworkSettings())
        assertEquals(key, settings.copy(bookmarks = settings.bookmarks.copy(privateStar = !settings.privateStar)).imageNetworkSettings())
    }
}
