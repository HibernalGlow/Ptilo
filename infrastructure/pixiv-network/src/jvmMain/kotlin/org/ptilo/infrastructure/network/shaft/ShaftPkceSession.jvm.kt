package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import ceui.pixiv.login.PixivOAuthConfig
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

internal actual fun createShaftPkceSession(config: PixivOAuthConfig): Pair<String, String> {
    val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
    val encoder = Base64.getUrlEncoder().withoutPadding()
    val verifier = encoder.encodeToString(bytes)
    val challenge = encoder.encodeToString(
        MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
    )
    val url = config.loginUrl.toHttpUrl().newBuilder()
        .addQueryParameter("code_challenge", challenge)
        .addQueryParameter("code_challenge_method", "S256")
        .addQueryParameter("client", config.clientParam)
        .build()
    return url.toString() to verifier
}
