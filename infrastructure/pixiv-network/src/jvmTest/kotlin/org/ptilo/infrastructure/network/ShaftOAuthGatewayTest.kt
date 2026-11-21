package org.ptilo.infrastructure.network

import ceui.pixiv.login.PixivOAuthConfig
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ProxyType
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ShaftOAuthGatewayTest {
    private val settings = PtiloSettings(network = PixivConnectionSettings(desktopProxyType = ProxyType.DIRECT))
    private val successBody = """
        {
          "access_token": "test-access", "refresh_token": "test-refresh", "expires_in": 120,
          "token_type": "bearer", "scope": "read",
          "user": {"id": "123", "name": "Test User", "account": "tester", "is_premium": true,
            "profile_image_urls": {"px_170x170": "https://i.pximg.net/avatar.jpg"}}
        }
    """.trimIndent()

    @Test
    fun desktopPkceUsesShaftConfigAndS256WithFreshVerifier() {
        val gateway = gateway()
        val (login, verifier) = gateway.createPkceSession()
        val url = login.toHttpUrl()
        assertTrue(verifier.length in 43..128)
        assertTrue(verifier.matches(Regex("[A-Za-z0-9_-]+")))
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        )
        assertEquals(challenge, url.queryParameter("code_challenge"))
        assertEquals("S256", url.queryParameter("code_challenge_method"))
        assertEquals(PixivOAuthConfig.PIXIV_ANDROID.clientParam, url.queryParameter("client"))
        assertEquals(PixivOAuthConfig.PIXIV_ANDROID.loginUrl.toHttpUrl().host, url.host)
        assertNotEquals(verifier, gateway.createPkceSession().second)
    }

    @Test
    fun nativeLibraryExchangesCodeAndMapsAccountOnDesktop() {
        var request: Request? = null
        var clientSettings: PtiloSettings? = null
        val gateway = gateway(onRequest = { request = it }, onSettings = { clientSettings = it })
        val before = System.currentTimeMillis()
        val account = gateway.exchangeCode(settings, "pixiv://account/login?code=auth-code", "verifier").getOrThrow()
        val actual = requireNotNull(request)
        val form = actual.body as FormBody
        assertEquals(settings, clientSettings)
        assertEquals("https://oauth.secure.pixiv.net/auth/token", actual.url.toString())
        assertEquals("test-id", form.value("client_id"))
        assertEquals("test-secret", form.value("client_secret"))
        assertEquals("authorization_code", form.value("grant_type"))
        assertEquals("auth-code", form.value("code"))
        assertEquals("verifier", form.value("code_verifier"))
        assertEquals(PixivOAuthConfig.PIXIV_ANDROID.redirectUri, form.value("redirect_uri"))
        assertEquals("true", form.value("include_policy"))
        assertEquals(123L, account.userId)
        assertEquals("Test User", account.userName)
        assertEquals("tester", account.userAccount)
        assertEquals("https://i.pximg.net/avatar.jpg", account.avatarUrl)
        assertEquals("test-access", account.accessToken)
        assertEquals("test-refresh", account.refreshToken)
        assertTrue(account.isPremium)
        assertTrue(account.isActive)
        assertTrue(account.expiresAt in (before + 120_000)..(System.currentTimeMillis() + 120_000))
    }

    @Test
    fun nativeLibraryRefreshesTrimmedTokenOnDesktop() {
        var request: Request? = null
        val result = gateway(onRequest = { request = it }).refreshToken(settings, "  old-refresh  ").getOrThrow()
        val form = requireNotNull(request).body as FormBody
        assertEquals("refresh_token", form.value("grant_type"))
        assertEquals("old-refresh", form.value("refresh_token"))
        assertEquals("true", form.value("include_policy"))
        assertEquals("test-refresh", result.refreshToken)
    }

    @Test
    fun callbackFormatsAcceptedByExistingCallersKeepWorking() {
        val inputs = listOf("auth-code", "code=auth-code", "?code=auth-code", "pixiv://account/login?code=auth-code",
            "https://app-api.pixiv.net/web/v1/users/auth/pixiv/callback?code=auth-code&via=login")
        inputs.forEach { input ->
            var request: Request? = null
            gateway(onRequest = { request = it }).exchangeCode(settings, input, "verifier").getOrThrow()
            assertEquals("auth-code", (requireNotNull(request).body as FormBody).value("code"))
        }
    }

    @Test
    fun legacyNestedUserAndMediumAvatarStillDecodeThroughShaft() {
        val body = """{"access_token":"access","response":{"user":{"id":"7","account":"legacy",
            "profile_image_urls":{"medium":"https://i.pximg.net/legacy.jpg"}}}}"""
        val before = System.currentTimeMillis()
        val account = gateway(body = body).refreshToken(settings, "old-refresh").getOrThrow()
        assertEquals(7L, account.userId)
        assertEquals("Pixiv User", account.userName)
        assertEquals("legacy", account.userAccount)
        assertEquals("https://i.pximg.net/legacy.jpg", account.avatarUrl)
        assertEquals("", account.refreshToken)
        assertFalse(account.isPremium)
        assertTrue(account.expiresAt in (before + 3_600_000)..(System.currentTimeMillis() + 3_600_000))
    }

    @Test
    fun serverAndDecoderErrorsBecomeFailures() {
        val rejected = gateway(status = 400, body = "invalid_grant").refreshToken(settings, "old-refresh")
        assertIs<IOException>(rejected.exceptionOrNull())
        assertTrue(rejected.exceptionOrNull()?.message.orEmpty().contains("HTTP 400"))
        assertTrue(gateway(body = "not json").refreshToken(settings, "old-refresh").isFailure)
        assertTrue(gateway(body = "{\"access_token\":\"\"}").refreshToken(settings, "old-refresh").isFailure)
    }

    @Test
    fun invalidInputAndMissingCredentialsDoNotSendRequests() {
        var calls = 0
        val gateway = gateway(onRequest = { calls++ })
        assertTrue(gateway.exchangeCode(settings, " ", "verifier").isFailure)
        assertTrue(gateway.refreshToken(settings, " ").isFailure)
        val unconfigured = OkHttpPixivAuthGateway({ "" }, { "" }) { error("Unexpected request") }
        assertIs<IllegalStateException>(unconfigured.refreshToken(settings, "refresh").exceptionOrNull())
        assertEquals(0, calls)
    }

    @Test
    fun networkFailureRetainsOriginalCause() {
        val failure = IOException("network unavailable")
        val gateway = OkHttpPixivAuthGateway({ "test-id" }, { "test-secret" }) {
            OkHttpClient.Builder().addInterceptor { throw failure }.build()
        }
        val result = gateway.refreshToken(settings, "refresh")
        assertIs<IOException>(result.exceptionOrNull())
        assertEquals(failure, result.exceptionOrNull()?.cause)
    }

    private fun gateway(
        status: Int = 200,
        body: String = successBody,
        onRequest: (Request) -> Unit = {},
        onSettings: (PtiloSettings) -> Unit = {}
    ) = OkHttpPixivAuthGateway({ "test-id" }, { "test-secret" }) { settings ->
        onSettings(settings)
        OkHttpClient.Builder().addInterceptor { chain ->
            onRequest(chain.request())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(status).message("test").body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
    }

    private fun FormBody.value(name: String): String? =
        (0 until size).firstOrNull { name(it) == name }?.let { value(it) }
}
