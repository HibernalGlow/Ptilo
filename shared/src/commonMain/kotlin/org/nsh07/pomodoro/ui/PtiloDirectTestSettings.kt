package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings

/** Select the official direct route for this diagnostic run. */
internal fun PtiloSettings.forDirectTest(bypassProxy: Boolean): PtiloSettings =
    if (bypassProxy) copy(
        network = network.copy(
            desktopProxyType = ProxyType.DIRECT,
            appApiProxy = "",
            imageHostMode = ImageHostMode.PIXIV,
            customImageHost = "",
            useSecureDns = true,
            directConnect = true,
        ),
    ) else this
