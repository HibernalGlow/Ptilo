package org.ptilo.infrastructure.network.shaft

import okhttp3.Request
import java.net.Proxy
import java.net.ProxySelector

/** Exact upstream Cronet allowlist; third-party proxies retain normal OkHttp policy. */
internal object DirectConnectPolicy {
    val hosts = setOf(
        "app-api.pixiv.net", "oauth.secure.pixiv.net", "www.pixiv.net",
        "accounts.pixiv.net", "comic.pixiv.net", "api.fanbox.cc"
    )
    val pinnedHosts = setOf("app-api.pixiv.net", "oauth.secure.pixiv.net", "www.pixiv.net")

    fun shouldIntercept(request: Request, proxy: Proxy?, selector: ProxySelector?): Boolean {
        if (!request.url.isHttps || request.url.port != 443 || request.url.host !in hosts) return false
        if (proxy != null) return proxy.type() == Proxy.Type.DIRECT
        return selector?.select(request.url.toUri()).orEmpty().none { it.type() != Proxy.Type.DIRECT }
    }
}
