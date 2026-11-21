package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode

internal data class PtiloImageNetworkSettings(
    val directConnect: Boolean,
    val useSecureDns: Boolean,
    val imageHostMode: org.ptilo.core.domain.ImageHostMode,
    val customImageHost: String,
    val proxyType: org.ptilo.core.domain.ProxyType,
    val proxyHost: String,
    val proxyPort: Int,
    val mode: PixivNetworkMode,
    val imageReadTimeout: Int,
    val imageReadTimeoutSeconds: Int
)

internal fun PtiloSettings.imageNetworkSettings() = PtiloImageNetworkSettings(
    directConnect, useSecureDns, imageHostMode, customImageHost,
    desktopProxyType, desktopProxyHost, desktopProxyPort, pixivNetworkPolicy.image,
    imageReadTimeout, imageReadTimeoutSeconds
)
