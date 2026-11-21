package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import okhttp3.Headers
import okhttp3.Response
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

internal object ShaftNetworkDiagnosticsUtils {

    const val APP_API_HOST = "app-api.pixiv.net"
    const val APP_API_PROBE_URL = "https://app-api.pixiv.net/v1/illust/ranking?mode=day"
    const val OAUTH_PROBE_URL = "https://oauth.secure.pixiv.net/auth/token"
    const val TRACE_PATH = "/cdn-cgi/trace"
    const val TRACE_TIMEOUT_SECONDS = 5L
    const val WEB_USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    const val HIGH_LATENCY_MS = 500
    const val EXTREME_LATENCY_MS = 1000
    const val IMAGE_TTFB_HIGH_MS = 1000
    const val IMAGE_TTFB_EXTREME_MS = 2000
    const val SLOW_THROUGHPUT_KBS = 50
    const val MIN_SPEED_SAMPLE_BYTES = 20 * 1024
    const val SAMPLE_ILLUST_ID = 73949833L
    const val MAX_IMAGE_DOWNLOAD_BYTES = 1024 * 1024
    const val FALLBACK_ILLUST_URL = "https://i.pximg.net/c/540x540_70/img-master/img/2019/03/30/16/33/50/73949833_p0_master1200.jpg"
    const val FALLBACK_AVATAR_URL = "https://i.pximg.net/user-profile/img/2017/04/27/10/00/38/12474975_a0a699ea19f387df0f98bc5a9b7d26d3_170.png"

    private val IPV4_PREFIX = Regex("""^(\d{1,3})\.(\d{1,3})\.\d{1,3}\.\d{1,3}""")
    private val NAT64_V4_OFFSETS = listOf(
        intArrayOf(4, 5, 6, 7),
        intArrayOf(5, 6, 7, 9),
        intArrayOf(6, 7, 9, 10),
        intArrayOf(7, 9, 10, 11),
        intArrayOf(9, 10, 11, 12),
        intArrayOf(12, 13, 14, 15)
    )
    val FAKE_IP_CIDRS = listOf(
        "198.18.0.0/15",
        "192.0.2.0/24",
        "198.51.100.0/24",
        "203.0.113.0/24"
    )
    val PIXIV_CIDRS = listOf(
        "173.245.48.0/20", "103.21.244.0/22", "103.22.200.0/22", "103.31.4.0/22",
        "141.101.64.0/18", "108.162.192.0/18", "190.93.240.0/20", "188.114.96.0/20",
        "197.234.240.0/22", "198.41.128.0/17", "162.158.0.0/15", "104.16.0.0/13",
        "104.24.0.0/14", "172.64.0.0/13", "131.0.72.0/22"
    )
    val PXIMG_CIDRS = listOf(
        "210.140.92.0/24", "210.140.131.0/24", "210.140.139.0/24", "210.140.140.0/24",
        "210.140.141.0/24", "210.140.142.0/24", "210.140.143.0/24", "210.140.144.0/24",
        "210.140.145.0/24", "210.140.146.0/24", "210.140.147.0/24", "210.140.148.0/24",
        "210.140.149.0/24", "210.140.150.0/24"
    )
    private val CF_PAGE_MARKERS = arrayOf(
        "cf-error-details", "cferror_details", "_error_1xxx", "_challenge_",
        "block_waf", "cloudflare-custom-page", "data-trans-key", "/cdn-cgi/challenge-platform/"
    )

    fun maskProxyUrl(url: String): String {
        val trimmed = url.trim()
        val scheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> "https://"
            trimmed.startsWith("http://", ignoreCase = true) -> "http://"
            else -> ""
        }
        val rest = if (scheme.isEmpty()) trimmed else trimmed.substring(scheme.length)
        val ipv4 = IPV4_PREFIX.find(rest)
        val visible = if (ipv4 != null) "${ipv4.groupValues[1]}.${ipv4.groupValues[2]}" else rest.take(4)
        return "$scheme$visible***"
    }

    data class CdnTraceInfo(val loc: String?, val colo: String?)

    fun parseCdnTrace(body: String): CdnTraceInfo {
        var loc: String? = null
        var colo: String? = null
        body.lineSequence().forEach { line ->
            val eq = line.indexOf('=')
            if (eq <= 0) return@forEach
            val value = line.substring(eq + 1).trim().takeIf { it.isNotEmpty() } ?: return@forEach
            val key = line.substring(0, eq).trim()
            when {
                key.equals("loc", ignoreCase = true) -> loc = value
                key.equals("colo", ignoreCase = true) -> colo = value
            }
        }
        return CdnTraceInfo(loc, colo)
    }

    fun maskIp(raw: String): String {
        val ip = raw.trim()
        if (ip.isEmpty()) return ip
        val octets = ip.split('.')
        if (octets.size == 4 && octets.all { it.isNotEmpty() && it.all(Char::isDigit) }) {
            return "${octets[0]}.${octets[1]}.${octets[2]}.*"
        }
        val hextets = ip.split(':')
        if (hextets.size >= 3) return hextets.take(3).joinToString(":") + ":*"
        return "*"
    }

    fun maskTraceIps(body: String): String = body.lineSequence().joinToString("\n") { line ->
        val eq = line.indexOf('=')
        val key = if (eq > 0) line.substring(0, eq).trim() else ""
        if (eq > 0 && key.equals("ip", ignoreCase = true)) "$key=${maskIp(line.substring(eq + 1))}" else line
    }

    fun isCfBlock(response: Response): Boolean {
        if (response.code != 403) return false
        val headers: Headers = response.headers
        if (headers["x-envoy-upstream-service-time"] != null || headers["cf-cache-status"] != null) return false
        val contentType = headers["content-type"].orEmpty()
        val headerMatch = contentType.startsWith("text/html", ignoreCase = true) && (
            headers["referrer-policy"].equals("same-origin", ignoreCase = true) ||
                headers["x-frame-options"].equals("SAMEORIGIN", ignoreCase = true)
            )
        if (headerMatch) return true
        val peek = runCatching { response.peekBody(64L * 1024).string() }.getOrNull() ?: return false
        return CF_PAGE_MARKERS.any { peek.contains(it, ignoreCase = true) }
    }

    fun isFakeIp(ip: String): Boolean = FAKE_IP_CIDRS.any { isIpInCidr(ip, it) }

    fun isPixivDomain(host: String): Boolean = host == APP_API_HOST || host == "www.pixiv.net"

    fun nat64EmbeddedIpv4Candidates(addr: Inet6Address): List<String> {
        val b = addr.address
        if (b.size != 16) return emptyList()
        return NAT64_V4_OFFSETS.map { idx -> idx.joinToString(".") { (b[it].toInt() and 0xFF).toString() } }
    }

    fun isNat64Synthesized(addr: Inet6Address, cidrs: List<String>?): Boolean {
        if (cidrs == null) return false
        return nat64EmbeddedIpv4Candidates(addr).any { v4 -> cidrs.any { isIpInCidr(v4, it) } }
    }

    fun isPublicIpv6(addr: InetAddress, cidrs: List<String>?): Boolean {
        if (addr !is Inet6Address) return false
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) return false
        if (isNat64Synthesized(addr, cidrs)) return false
        val host = addr.hostAddress?.lowercase() ?: return false
        return !host.startsWith("fc") && !host.startsWith("fd") &&
            !host.startsWith("64:ff9b:") && !host.startsWith("2001:db8:") &&
            !host.startsWith("::ffff:")
    }

    data class SysDnsResult(
        val all: List<InetAddress>,
        val ipv4: List<Inet4Address>,
        val ipv6: List<Inet6Address>,
        val fakeIps: List<String>,
        val publicIpv6: List<Inet6Address>
    ) {
        val hasFakeIp: Boolean get() = fakeIps.isNotEmpty()
        val hasPublicIpv6: Boolean get() = publicIpv6.isNotEmpty()
    }

    fun analyzeSysDns(addrs: List<InetAddress>, cidrs: List<String>?): SysDnsResult {
        val ipv4 = addrs.filterIsInstance<Inet4Address>()
        val ipv6 = addrs.filterIsInstance<Inet6Address>()
        return SysDnsResult(
            all = addrs,
            ipv4 = ipv4,
            ipv6 = ipv6,
            fakeIps = ipv4.mapNotNull { it.hostAddress }.filter(::isFakeIp),
            publicIpv6 = ipv6.filter { isPublicIpv6(it, cidrs) }
        )
    }

    fun isIpInCidr(ip: String, cidr: String): Boolean {
        val parts = cidr.split("/")
        if (parts.size != 2) return false
        val prefix = parts[1].toIntOrNull() ?: return false
        val ipInt = ipToInt(ip) ?: return false
        val netInt = ipToInt(parts[0]) ?: return false
        val mask = if (prefix == 0) 0 else (-1 shl (32 - prefix))
        return (ipInt and mask) == (netInt and mask)
    }

    private fun ipToInt(ip: String): Int? {
        val octets = ip.split(".")
        if (octets.size != 4) return null
        var result = 0
        for (part in octets) {
            val v = part.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            result = (result shl 8) or v
        }
        return result
    }
}
