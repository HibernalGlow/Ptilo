package org.ptilo.infrastructure.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.PtiloSettings
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

class OkHttpPixivAuthGateway(
    private val oauthAppIdProvider: () -> String = { OAuthConfigStore.loadAppId() },
    private val oauthAppKeyProvider: () -> String = { OAuthConfigStore.loadAppKey() }
) : AuthGateway {

    private val redirectUri = "https://app-api.pixiv.net/web/v1/users/auth/pixiv/callback"
    private val loginBase = "https://app-api.pixiv.net/web/v1/login"
    private val tokenEndpoint = "https://oauth.secure.pixiv.net/auth/token"
    private val json = Json { ignoreUnknownKeys = true }

    override fun createPkceSession(): Pair<String, String> {
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        )
        val url = "$loginBase?code_challenge=$challenge&code_challenge_method=S256&client=pixiv-android"
        return url to verifier
    }

    override fun exchangeCode(settings: PtiloSettings, codeOrUrl: String, codeVerifier: String): Result<AccountSession> {
        val code = extractCode(codeOrUrl)
            ?: return Result.failure(IllegalArgumentException("未能从输入中解析出有效授权码 (code)"))

        val appId = oauthAppIdProvider()
        val appKey = oauthAppKeyProvider()
        if (appId.isBlank() || appKey.isBlank()) {
            return Result.failure(
                IllegalStateException("尚未配置 Pixiv OAuth Client ID / Secret，请在登录弹窗下方填写一次（自动保存至 ~/.ptilo/oauth.properties）")
            )
        }

        val form = FormBody.Builder()
            .add("client_id", appId)
            .add("client_secret", appKey)
            .add("code", code)
            .add("code_verifier", codeVerifier)
            .add("grant_type", "authorization_code")
            .add("include_policy", "true")
            .add("redirect_uri", redirectUri)
            .build()

        return executeTokenRequest(settings, form)
    }

    override fun refreshToken(settings: PtiloSettings, refreshToken: String): Result<AccountSession> {
        val clean = refreshToken.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("refresh_token 不能为空"))

        val appId = oauthAppIdProvider()
        val appKey = oauthAppKeyProvider()
        if (appId.isBlank() || appKey.isBlank()) {
            return Result.failure(
                IllegalStateException("尚未配置 Pixiv OAuth Client ID / Secret，请在登录弹窗下方填写一次（自动保存至 ~/.ptilo/oauth.properties）")
            )
        }

        val form = FormBody.Builder()
            .add("client_id", appId)
            .add("client_secret", appKey)
            .add("grant_type", "refresh_token")
            .add("include_policy", "true")
            .add("refresh_token", clean)
            .build()

        return executeTokenRequest(settings, form)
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

    private fun executeTokenRequest(settings: PtiloSettings, form: FormBody): Result<AccountSession> {
        val client = PixivNetworkFactory.createOAuthClient(settings)
        val req = Request.Builder().url(tokenEndpoint).post(form).build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException("OAuth HTTP ${resp.code}: ${body.take(180)}")
                }
                val root = json.parseToJsonElement(body).jsonObject
                val access = root["access_token"]?.jsonPrimitive?.content.orEmpty()
                val refresh = root["refresh_token"]?.jsonPrimitive?.content.orEmpty()
                val expiresIn = root["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
                val userObj = root["user"]?.jsonObject
                    ?: root["response"]?.jsonObject?.get("user")?.jsonObject
                    ?: JsonObject(emptyMap())
                if (access.isBlank()) throw IOException("OAuth response missing access_token")

                AccountSession(
                    userId = userObj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                    userName = userObj["name"]?.jsonPrimitive?.content ?: "Pixiv User",
                    userAccount = userObj["account"]?.jsonPrimitive?.content.orEmpty(),
                    avatarUrl = userObj["profile_image_urls"]?.jsonObject?.get("px_170x170")?.jsonPrimitive?.content
                        ?: userObj["profile_image_urls"]?.jsonObject?.get("medium")?.jsonPrimitive?.content
                        ?: "",
                    accessToken = access,
                    refreshToken = refresh,
                    expiresAt = System.currentTimeMillis() + expiresIn * 1000L,
                    isPremium = userObj["is_premium"]?.jsonPrimitive?.booleanOrNull ?: false,
                    isActive = true
                )
            }
        }
    }
}
