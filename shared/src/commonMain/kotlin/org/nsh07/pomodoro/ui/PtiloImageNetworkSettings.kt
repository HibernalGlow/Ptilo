package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.PtiloSettings

internal data class PtiloImageNetworkSettings(
    val directConnect: Boolean,
    val useSecureDns: Boolean,
    val imageHostMode: org.ptilo.core.domain.ImageHostMode,
    val customImageHost: String,
    val proxyType: org.ptilo.core.domain.ProxyType,
    val proxyHost: String,
    val proxyPort: Int,
    val allowInsecureNoSniImageTls: Boolean,
    val imageReadTimeout: Int,
    val imageReadTimeoutSeconds: Int
)

internal fun PtiloSettings.imageNetworkSettings() = PtiloImageNetworkSettings(
    directConnect, useSecureDns, imageHostMode, customImageHost,
    desktopProxyType, desktopProxyHost, desktopProxyPort, allowInsecureNoSniImageTls,
    imageReadTimeout, imageReadTimeoutSeconds
)
