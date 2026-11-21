package org.ptilo.infrastructure.network

import java.net.Inet4Address
import java.net.InetAddress

internal const val PIXIV_APP_API_HOST = "app-api.pixiv.net"
internal const val PIXIV_OAUTH_HOST = "oauth.secure.pixiv.net"
internal const val PIXIV_WEB_HOST = "www.pixiv.net"
internal val pixivEchHosts = setOf(PIXIV_APP_API_HOST, PIXIV_OAUTH_HOST, PIXIV_WEB_HOST)

// Route each verified origin via its CDN alias without changing the HTTPS origin.
internal fun pixivDirectDnsName(host: String): String =
    if (host in pixivEchHosts || host in DoHDnsResolver.PIXIV_IMAGE_HOSTS) "$host.cdn.cloudflare.net" else host

internal fun noFakePixivAddresses(addresses: List<InetAddress>): List<InetAddress> = addresses.filterNot { address ->
    val bytes = address.address
    address is Inet4Address && (bytes[0].toInt() and 0xff) == 198 && bytes[1].toInt() in 18..19
}
