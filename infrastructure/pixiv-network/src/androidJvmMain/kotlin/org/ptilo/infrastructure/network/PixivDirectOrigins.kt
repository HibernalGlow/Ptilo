package org.ptilo.infrastructure.network

import okhttp3.Dns
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException

internal const val PIXIV_APP_API_HOST = PiPixivApiBridge.APP_API_HOST
internal const val PIXIV_OAUTH_HOST = PiPixivApiBridge.OAUTH_HOST
internal const val PIXIV_WEB_HOST = "www.pixiv.net"
internal val pixivEchHosts = setOf(PIXIV_APP_API_HOST, PIXIV_OAUTH_HOST)

// Route each verified origin via its CDN alias without changing the HTTPS origin.
internal fun pixivDirectDnsName(host: String): String =
    if (host == PIXIV_WEB_HOST || host in pixivEchHosts || host in DoHDnsResolver.PIXIV_IMAGE_HOSTS) "$host.cdn.cloudflare.net" else host

internal fun noFakePixivAddresses(addresses: List<InetAddress>): List<InetAddress> = addresses.filterNot { address ->
    val bytes = address.address
    address is Inet4Address && (bytes[0].toInt() and 0xff) == 198 && bytes[1].toInt() in 18..19
}

/** Filter Ptilo's TUN fake-IP range without replacing PiPixiv's DNS or its fallback ordering. */
internal fun Dns.withoutFakeEchOrigins(): Dns = Dns { host ->
    val addresses = lookup(host)
    if (host.lowercase() !in pixivEchHosts) addresses else noFakePixivAddresses(addresses).ifEmpty {
        throw UnknownHostException("No usable direct addresses for $host")
    }
}
