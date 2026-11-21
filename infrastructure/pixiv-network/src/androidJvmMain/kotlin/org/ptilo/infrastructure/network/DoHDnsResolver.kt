package org.ptilo.infrastructure.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
private data class DohAnswer(
    val type: Int = 0,
    val data: String = ""
)

@Serializable
private data class DohJsonResponse(
    val Answer: List<DohAnswer> = emptyList()
)

private data class DohCacheKey(
    val endpointKey: String,
    val hostname: String,
    val directConnect: Boolean
)

private data class DohCacheEntry(
    val addresses: List<InetAddress>,
    val expiresAtMs: Long
)

/**
 * Clean-room RFC 8484 JSON DoH + IPv4 优先 DNS 解析器。
 * 仅针对 Pixiv 官方域名启用 DoH 与直连回退；用户自定义代理/反代域名一律走系统 DNS。
 */
class DoHDnsResolver(
    private val useSecureDns: Boolean,
    private val directConnect: Boolean,
    private val dohEndpoints: List<String> = if (directConnect) DIRECT_DOH_ENDPOINTS else STANDARD_DOH_ENDPOINTS,
    private val bypassProxy: Boolean = false,
    private val systemDns: Dns = Dns.SYSTEM
) : Dns {

    private val endpointKey = dohEndpoints.joinToString("|")
    private val json = Json { ignoreUnknownKeys = true }
    private val dohClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .apply { if (bypassProxy) PiPixivApiBridge.direct(this) }
            .protocols(listOf(Protocol.HTTP_1_1))
            .followRedirects(false)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val host = hostname.lowercase()
        val isApiHost = host in PIXIV_API_HOSTS
        val isImageHost = host in PIXIV_IMAGE_HOSTS
        if (!isApiHost && !isImageHost) {
            return systemIpv4Preferred(hostname)
        }

        val lookupHost = if (directConnect) pixivDirectDnsName(host) else host
        val fallback = if (!directConnect) emptyList() else when {
            isImageHost -> literalAddresses(FALLBACK_IMAGE_IPS)
            host == PIXIV_WEB_HOST -> literalAddresses(FALLBACK_WEB_IPS)
            host in pixivEchHosts -> literalAddresses(FALLBACK_API_IPS)
            else -> emptyList()
        }
        if (useSecureDns) {
            val now = System.currentTimeMillis()
            val cacheKey = DohCacheKey(endpointKey, lookupHost, directConnect)
            val cached = sharedCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.addresses
            val resolved = cached ?: resolveViaDoH(lookupHost).also {
                if (it.isNotEmpty()) sharedCache[cacheKey] = DohCacheEntry(it, now + CACHE_TTL_MS)
            }
            val usable = if (directConnect) noFakePixivAddresses(resolved) else resolved
            if (usable.isNotEmpty()) return (usable + fallback).distinct()
        }

        val system = try {
            systemIpv4Preferred(lookupHost)
        } catch (failure: UnknownHostException) {
            if (fallback.isEmpty()) throw failure
            emptyList()
        }
        val usable = if (directConnect) noFakePixivAddresses(system) else system
        return (usable + fallback).distinct().ifEmpty { throw UnknownHostException("No usable addresses for $host") }
    }

    private fun resolveViaDoH(hostname: String): List<InetAddress> {
        for (endpoint in dohEndpoints) {
            val base = endpoint.toHttpUrlOrNull() ?: continue
            val queryUrl = base.newBuilder()
                .addQueryParameter("name", hostname)
                .addQueryParameter("type", "A")
                .build()
            val req = Request.Builder()
                .url(queryUrl)
                .header("Accept", "application/dns-json")
                .get()
                .build()
            try {
                dohClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) continue
                    val parsed = json.decodeFromString<DohJsonResponse>(body)
                    val ips = parsed.Answer
                        .filter { it.type == 1 && it.data.isNotBlank() }
                        .mapNotNull { parseIpv4Record(it.data) }
                    val usable = if (directConnect) noFakePixivAddresses(ips) else ips
                    if (usable.isNotEmpty()) return usable
                }
            } catch (_: Exception) {
            }
        }
        return emptyList()
    }

    private fun parseIpv4Record(record: String): InetAddress? {
        val octets = record.split('.')
        if (octets.size != 4) return null
        val bytes = octets.map { part ->
            if (part.isEmpty() || !part.all(Char::isDigit)) return null
            (part.toIntOrNull()?.takeIf { it in 0..255 } ?: return null).toByte()
        }
        return InetAddress.getByAddress(bytes.toByteArray())
    }

    private fun systemIpv4Preferred(hostname: String): List<InetAddress> {
        val all = systemDns.lookup(hostname)
        val v4 = all.filterIsInstance<Inet4Address>()
        return if (v4.isNotEmpty()) v4 else all
    }

    private fun literalAddresses(ips: List<String>): List<InetAddress> = ips.mapNotNull(::parseIpv4Record)

    companion object {
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
        private val sharedCache = ConcurrentHashMap<DohCacheKey, DohCacheEntry>()
        private val STANDARD_DOH_ENDPOINTS = listOf(
            "https://1.0.0.1/dns-query",
            "https://185.222.222.222/dns-query",
            "https://223.5.5.5/dns-query"
        )
        private val DIRECT_DOH_ENDPOINTS = listOf(
            "https://223.5.5.5/resolve", "https://223.6.6.6/resolve"
        ) + STANDARD_DOH_ENDPOINTS.take(2)

        private val FALLBACK_WEB_IPS = listOf("104.18.10.118", "104.18.11.118")
        val FALLBACK_API_IPS = listOf("104.18.42.239", "172.64.145.17")
        val FALLBACK_IMAGE_IPS = listOf("210.140.139.134", "210.140.139.133", "210.140.139.131",
            "210.140.139.129", "210.140.139.130", "210.140.139.132",
            "210.140.139.135", "210.140.139.136", "210.140.139.137", "210.140.139.138")

        val PIXIV_API_HOSTS = setOf(
            "app-api.pixiv.net",
            "oauth.secure.pixiv.net",
            "www.pixiv.net",
            "accounts.pixiv.net",
            "comic.pixiv.net",
            "api.fanbox.cc"
        )
        val PIXIV_IMAGE_HOSTS = setOf(PiPixivApiBridge.IMAGE_HOST, PiPixivApiBridge.STATIC_IMAGE_HOST)
    }
}
