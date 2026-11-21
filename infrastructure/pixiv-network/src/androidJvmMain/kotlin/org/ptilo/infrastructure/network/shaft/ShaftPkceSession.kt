package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import ceui.pixiv.login.PixivOAuthConfig

/** Android delegates to Shaft, desktop supplies its platform-specific Base64 and URL handling. */
internal expect fun createShaftPkceSession(config: PixivOAuthConfig): Pair<String, String>
