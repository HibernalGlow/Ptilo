package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import ceui.pixiv.login.PixivOAuthClient
import ceui.pixiv.login.PixivOAuthConfig
import ceui.pixiv.login.PkceUtil

internal actual fun createShaftPkceSession(config: PixivOAuthConfig): Pair<String, String> {
    val pkce = PkceUtil.generate()
    val client = PixivOAuthClient(config, null, false, false)
    return client.buildLoginUrl(pkce.challenge) to pkce.verifier
}
