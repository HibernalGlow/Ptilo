package org.ptilo.infrastructure.network

import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode.*
import org.ptilo.core.domain.network.PixivNetworkPolicy
import org.ptilo.core.domain.network.PixivNetworkTarget.*
import java.io.IOException
import java.net.Proxy

class PixivNetworkDispatcherTest {
    @Test
    fun retiredTransportCannotSilentlyDowngradeExplicitEch() {
        val settings = PtiloSettings(network = PixivConnectionSettings(
            directConnect = true,
            pixivNetworkPolicy = PixivNetworkPolicy(appApi = ENHANCED, oauth = ENHANCED),
        ))
        for (target in listOf(APP_API, OAUTH)) {
            assertTrue(!PixivNetworkFactory.supportsEnhanced(target))
            assertNull(PixivNetworkDispatcher.plan(settings, target).backend)
        }
        val auto = PtiloSettings(network = PixivConnectionSettings(directConnect = true))
        assertTrue(PixivNetworkDispatcher.plan(auto, APP_API).directConnect)
    }

    @Test
    fun modesAreAppliedIndependentlyToClients() {
        val settings = PtiloSettings(
            network = PixivConnectionSettings(
                directConnect = true,
                pixivNetworkPolicy = PixivNetworkPolicy(appApi = STANDARD, oauth = ENHANCED, web = COMPATIBLE, image = QUIC),
            ),
        )
        assertNull(PixivNetworkFactory.createApiClient(settings).proxy)
        assertEquals(Proxy.NO_PROXY, PixivNetworkFactory.createWebClient(settings).proxy)
        assertEquals(Proxy.NO_PROXY, PixivNetworkFactory.createImageClient(settings).proxy)
        assertEquals(PixivCompatibleNetworkBackend, PixivNetworkDispatcher.plan(settings, IMAGE).backend)
        val call = PixivNetworkFactory.createOAuthClient(settings.copy(network = settings.network.copy(appApiProxy = "https://proxy.example"))).newCall(
            Request.Builder().url("https://oauth.secure.pixiv.net/auth/token").build()
        )
        assertTrue(assertThrows(IOException::class.java) { call.execute().close() }.message.orEmpty().contains("ECH"))
    }

    @Test
    fun webUsesVerifiedHttpsWithoutAdvertisingUnsupportedEch() {
        val settings = PtiloSettings(network = PixivConnectionSettings(directConnect = true))
        assertEquals(PixivCompatibleNetworkBackend, PixivNetworkDispatcher.plan(settings, WEB).backend)
        val enhanced = settings.copy(network = settings.network.copy(pixivNetworkPolicy = PixivNetworkPolicy(web = ENHANCED)))
        assertNull(PixivNetworkDispatcher.plan(enhanced, WEB).backend)
        assertTrue(!PixivNetworkFactory.supportsEnhanced(WEB))
    }

    @Test
    fun explicitProxyWinsWithoutChangingIndependentRoutes() {
        val settings = PtiloSettings(
            network = PixivConnectionSettings(
                desktopProxyType = ProxyType.HTTP,
                pixivNetworkPolicy = PixivNetworkPolicy(appApi = QUIC, oauth = ENHANCED),
            ),
        )
        assertEquals(Proxy.Type.HTTP, PixivNetworkFactory.createApiClient(settings).proxy!!.type())
        assertNull(PixivNetworkDispatcher.plan(settings, OAUTH).backend)
        val reverseProxy = settings.copy(
            network = settings.network.copy(
                desktopProxyType = ProxyType.SYSTEM,
                appApiProxy = "https://proxy.example",
            ),
        )
        assertEquals(StandardPixivNetworkBackend, PixivNetworkDispatcher.plan(reverseProxy, APP_API).backend)
        assertNull(PixivNetworkDispatcher.plan(reverseProxy, OAUTH).backend)
    }
}
