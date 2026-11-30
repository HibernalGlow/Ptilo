package org.nsh07.pomodoro.ui.source

import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig

private const val DEFAULT_E621_UA = "Ptilo/2.0 (by HibernalGlow)"

/**
 * 纯函数、无状态的多图源媒体请求头解析器：
 * 依据图片 URL 域名与 [PtiloSettings.ptiloExtensions] 中的站点配置确定性地计算
 * `Referer`、`Cookie` 与 `User-Agent`，彻底取代全局内存旁路表，重启后依然有效。
 */
internal fun resolveMediaHeadersForUrl(
    url: String,
    settings: PtiloSettings
): Map<String, String> {
    val host = extractUrlHost(url) ?: return emptyMap()
    if (host.endsWith("pximg.net") || host.endsWith("pixiv.net")) {
        return emptyMap()
    }
    val sites = settings.ptiloExtensions.booru.sites
    val matchedSite = sites.firstOrNull { site -> matchesSiteHost(host, site) }
        ?: return emptyMap()

    return buildMap {
        val referer = matchedSite.effectiveReferer()
        if (referer.isNotBlank()) {
            put("Referer", referer)
        }
        val cookie = matchedSite.cookieHeader.trim()
        if (cookie.isNotEmpty()) {
            put("Cookie", cookie)
        }
        val customUa = matchedSite.customUserAgent.trim()
        if (customUa.isNotEmpty()) {
            put("User-Agent", customUa)
        } else if (matchedSite.engineType == BooruEngineType.E621) {
            put("User-Agent", DEFAULT_E621_UA)
        } else if (settings.ptiloExtensions.booru.defaultUserAgent.isNotBlank()) {
            put("User-Agent", settings.ptiloExtensions.booru.defaultUserAgent.trim())
        }
        matchedSite.customHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) put(k.trim(), v.trim())
        }
    }
}

private fun matchesSiteHost(mediaHost: String, site: BooruSiteConfig): Boolean {
    val baseHost = extractUrlHost(site.baseUrl)
    val proxyHost = extractUrlHost(site.imageProxyPrefix)
    val candidates = listOfNotNull(baseHost, proxyHost)
    if (candidates.any { base -> mediaHost == base || mediaHost.endsWith(".$base") || rootDomainOf(mediaHost) == rootDomainOf(base) }) {
        return true
    }
    // 兼容常见 Booru 图床域名（如 Danbooru 的 cdn.donmai.us、e621 的 static1.e621.net、Wallhaven 的 w.wallhaven.cc）
    return when {
        mediaHost.endsWith("donmai.us") && baseHost?.endsWith("donmai.us") == true -> true
        mediaHost.endsWith("yande.re") && baseHost?.endsWith("yande.re") == true -> true
        mediaHost.endsWith("konachan.com") && baseHost?.endsWith("konachan.com") == true -> true
        mediaHost.endsWith("konachan.net") && baseHost?.endsWith("konachan.net") == true -> true
        mediaHost.endsWith("gelbooru.com") && baseHost?.endsWith("gelbooru.com") == true -> true
        mediaHost.endsWith("safebooru.org") && baseHost?.endsWith("safebooru.org") == true -> true
        mediaHost.endsWith("e621.net") && baseHost?.endsWith("e621.net") == true -> true
        mediaHost.endsWith("e926.net") && baseHost?.endsWith("e926.net") == true -> true
        mediaHost.endsWith("wallhaven.cc") && baseHost?.endsWith("wallhaven.cc") == true -> true
        mediaHost.endsWith("anime-pictures.net") && baseHost?.endsWith("anime-pictures.net") == true -> true
        mediaHost.endsWith("aibooru.online") && baseHost?.endsWith("aibooru.online") == true -> true
        else -> false
    }
}

internal fun extractUrlHost(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return null
    val withoutScheme = trimmed.substringAfter("://", trimmed)
    val authority = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    val hostPort = authority.substringAfterLast('@')
    val host = hostPort.substringBefore(':').trim().lowercase()
    return host.takeIf { it.isNotEmpty() && '.' in it }
}

private fun rootDomainOf(host: String): String {
    val parts = host.split('.').filter { it.isNotEmpty() }
    return if (parts.size >= 2) "${parts[parts.size - 2]}.${parts.last()}" else host
}
