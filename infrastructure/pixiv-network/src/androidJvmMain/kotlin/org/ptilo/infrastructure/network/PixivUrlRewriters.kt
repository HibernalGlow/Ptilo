package org.ptilo.infrastructure.network

import ceui.lisa.http.ImageHostManager
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.ptilo.core.domain.ImageHostMode

/**
 * 直接委托上游 `upstream/pixiv-shaft` 的 `ImageHostManager` 源码进行图片源改写，
 * 保证与 Shaft 的行为、枚举序号及 `s.pximg.net` 边界处理 100% 一致。
 */
object ImageUrlRewriter {

    fun rewrite(url: String, mode: ImageHostMode, customHost: String = ""): String {
        synchronized(ImageHostManager) {
            ImageHostManager.setModeOrdinal(mode.ordinalValue)
            ImageHostManager.setCustomHost(customHost)
            return ImageHostManager.rewrite(url)
        }
    }
}

object AppApiProxyRewriter {

    const val APP_API_HOST = "app-api.pixiv.net"
    const val OAUTH_HOST = "oauth.secure.pixiv.net"
    const val APP_API_PREFIX = "pixiv-app-api"
    const val OAUTH_PREFIX = "pixiv-oauth"

    internal fun parseProxyRoot(proxyRoot: String): HttpUrl? {
        val clean = proxyRoot.trim().trimEnd('/')
        if (clean.isEmpty()) return null
        return (if (clean.contains("://")) clean else "https://$clean").toHttpUrlOrNull()
    }

    fun rewrite(url: HttpUrl, proxyRoot: String): HttpUrl {
        val proxyUrl = parseProxyRoot(proxyRoot) ?: return url

        val targetPrefix = when (url.host.lowercase()) {
            APP_API_HOST -> APP_API_PREFIX
            OAUTH_HOST -> OAUTH_PREFIX
            else -> return url
        }

        val proxySegments = proxyUrl.pathSegments.filter { it.isNotEmpty() }.toMutableList()
        if (proxySegments.lastOrNull() == targetPrefix) {
            proxySegments.removeAt(proxySegments.lastIndex)
        }

        val builder = url.newBuilder()
            .scheme(proxyUrl.scheme)
            .host(proxyUrl.host)
            .port(proxyUrl.port)
            .encodedPath("/")

        proxySegments.forEach { builder.addPathSegment(it) }
        builder.addPathSegment(targetPrefix)
        url.pathSegments.filter { it.isNotEmpty() }.forEach { builder.addPathSegment(it) }

        return builder.build()
    }
}
