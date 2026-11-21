package org.ptilo.infrastructure.network

import org.ptilo.infrastructure.network.shaft.*

import ceui.pixiv.login.PixivOAuthClient
import ceui.pixiv.login.PixivOAuthConfig
import ceui.pixiv.login.PixivOAuthResult
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.PtiloSettings
import java.io.IOException

/** Adapts Shaft's login library to the account contract used by GUI, CLI and MCP. */
class OkHttpPixivAuthGateway(
    private val oauthAppIdProvider: () -> String = { OAuthConfigStore.loadAppId() },
    private val oauthAppKeyProvider: () -> String = { OAuthConfigStore.loadAppKey() },
    private val httpClientFactory: (PtiloSettings) -> OkHttpClient = PixivNetworkFactory::createOAuthClient
) : AuthGateway {

    override fun createPkceSession(): Pair<String, String> =
        createShaftPkceSession(PixivOAuthConfig.PIXIV_ANDROID)

    override fun exchangeCode(settings: PtiloSettings, codeOrUrl: String, codeVerifier: String): Result<AccountSession> {
        val code = extractCode(codeOrUrl)
            ?: return Result.failure(IllegalArgumentException("未能从输入中解析出有效授权码 (code)"))
        return executeTokenRequest(settings) { it.exchangeCode(code, codeVerifier) }
    }

    override fun refreshToken(settings: PtiloSettings, refreshToken: String): Result<AccountSession> {
        val clean = refreshToken.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("refresh_token 不能为空"))
        return executeTokenRequest(settings) { it.refreshToken(clean) }
    }

    private fun extractCode(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.contains("://") && !trimmed.contains("?") && !trimmed.contains(" ")) {
            return trimmed.removePrefix("code=").takeIf { it.isNotBlank() }
        }
        val normalized = when {
            trimmed.startsWith("pixiv://", ignoreCase = true) -> "https://" + trimmed.substring("pixiv://".length)
            trimmed.startsWith("?") -> "https://localhost/$trimmed"
            else -> trimmed
        }
        normalized.toHttpUrlOrNull()?.queryParameter("code")?.takeIf { it.isNotBlank() }?.let { return it }
        return Regex("""[?&]code=([A-Za-z0-9_\-.~]+)""").find(trimmed)?.groupValues?.getOrNull(1)
    }

    private fun executeTokenRequest(
        settings: PtiloSettings,
        request: (PixivOAuthClient) -> PixivOAuthResult
    ): Result<AccountSession> = runCatching {
        val appId = oauthAppIdProvider()
        val appKey = oauthAppKeyProvider()
        check(appId.isNotBlank() && appKey.isNotBlank()) {
            "尚未配置 Pixiv OAuth Client ID / Secret，请在登录弹窗下方填写一次（自动保存至 ~/.ptilo/oauth.properties）"
        }
        val config = PixivOAuthConfig.PIXIV_ANDROID.copy(clientId = appId, clientSecret = appKey)
        val builder = httpClientFactory(settings).newBuilder()
        // Wrap terminal native transports as well as ordinary OkHttp responses.
        builder.interceptors().add(0, ShaftOAuthResponseCompatibility)
        // Ptilo already installs headers. Shaft's Android device-header/logging hooks stay disabled.
        val client = PixivOAuthClient(config, builder.build(), false, false)
        when (val result = request(client)) {
            is PixivOAuthResult.Success -> {
                val response = result.response
                if (response.accessToken.isBlank()) throw IOException("OAuth response missing access_token")
                val user = response.user
                AccountSession(
                    userId = user?.id ?: 0L,
                    userName = user?.name ?: "Pixiv User",
                    userAccount = user?.account.orEmpty(),
                    avatarUrl = user?.profileImageUrls?.largest.orEmpty(),
                    accessToken = response.accessToken,
                    refreshToken = response.refreshToken,
                    expiresAt = response.expiresAtMillis,
                    isPremium = user?.isPremium == true,
                    isActive = true
                )
            }
            is PixivOAuthResult.Failure.ServerRejected ->
                throw IOException("OAuth HTTP ${result.httpCode}: ${result.message}", result.cause)
            is PixivOAuthResult.Failure -> throw IOException(result.message, result.cause)
        }
    }
}
