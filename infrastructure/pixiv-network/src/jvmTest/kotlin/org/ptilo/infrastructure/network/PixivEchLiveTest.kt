package org.ptilo.infrastructure.network

import okhttp3.Request
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkPolicy

class PixivEchLiveTest {
    @Test
    fun appApiReturnsHttpOnlyAfterStrictVerifiedEch() {
        assumeTrue(System.getenv("PTILO_ECH_LIVE_TEST") == "1")
        check(PixivNativeEch.available) { "Set PTILO_ECH_LIBRARY to the built Rust JNI library" }
        val client = PixivNetworkFactory.createApiClient(PtiloSettings(
            pixivNetworkPolicy = PixivNetworkPolicy(appApi = PixivNetworkMode.ENHANCED)
        ))
        client.newCall(Request.Builder().url("https://app-api.pixiv.net/").build()).execute().use {
            println("Strict verified ECH: Pixiv App API returned HTTP ${it.code} (${it.protocol})")
            assertTrue(it.code in 200..599)
        }
    }
}
