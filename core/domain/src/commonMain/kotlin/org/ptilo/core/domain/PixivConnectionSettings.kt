package org.ptilo.core.domain

import org.ptilo.core.domain.network.PixivNetworkPolicy

data class PixivConnectionSettings(
    val directConnect: Boolean = false, // Shaft @SerializedName("autoFuckChina")
    val useSecureDns: Boolean = true,
    val imageHostMode: ImageHostMode = ImageHostMode.PIXIV,
    val customImageHost: String = "",
    val appApiProxy: String = "",
    val githubProxy: String = "",
    val imageReadTimeout: Int = 15,
    val imageReadTimeoutSeconds: Int = 0,
    val imageLoadRetryOnStall: Boolean = false,
    val desktopProxyType: ProxyType = ProxyType.SYSTEM,
    val desktopProxyHost: String = "127.0.0.1",
    val desktopProxyPort: Int = 7890,
    val allowInsecureNoSniImageTls: Boolean = false,
    // Per-target policy; directConnect remains the legacy compatibility switch.
    val pixivNetworkPolicy: PixivNetworkPolicy = PixivNetworkPolicy(),
)
