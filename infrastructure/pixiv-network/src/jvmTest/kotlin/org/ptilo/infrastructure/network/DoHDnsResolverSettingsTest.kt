package org.ptilo.infrastructure.network

import com.sun.net.httpserver.HttpServer
import okhttp3.Dns
import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI
import java.net.SocketAddress
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class DoHDnsResolverSettingsTest {
    @Test
    fun secureDnsResolvesOfficialHostsAndCachesTheResult() {
        val calls = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/dns-query") { exchange ->
            calls.incrementAndGet()
            val response = """{"Answer":[{"type":1,"data":"192.0.2.10"}]}""".toByteArray()
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val resolver = DoHDnsResolver(
                useSecureDns = true,
                directConnect = false,
                dohEndpoints = listOf("http://127.0.0.1:${server.address.port}/dns-query")
            )
            assertEquals("192.0.2.10", resolver.lookup("i.pximg.net").single().hostAddress)
            assertEquals("192.0.2.10", resolver.lookup("i.pximg.net").single().hostAddress)
            assertEquals(1, calls.get())
            assertTrue(resolver.lookup("localhost").isNotEmpty())
            assertEquals(1, calls.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun directModeUsesImageFallbackWhenSecureDnsIsUnavailable() {
        val resolver = DoHDnsResolver(
            useSecureDns = true,
            directConnect = true,
            dohEndpoints = emptyList(),
            systemDns = fakeSystemDns("198.19.0.7")
        )
        assertEquals(
            DoHDnsResolver.FALLBACK_IMAGE_IPS,
            resolver.lookup("i.pximg.net").map { it.hostAddress }
        )
    }

    @Test
    fun directModeBypassesSystemProxyForSecureDns() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/dns-query") { exchange ->
            val response = if (exchange.requestURI.query.contains("name=app-api.pixiv.net.cdn.cloudflare.net&")) {
                """{"Answer":[{"type":1,"data":"192.0.2.11"},{"type":1,"data":"198.18.0.7"}]}"""
            } else """{"Answer":[]}"""
            exchange.sendResponseHeaders(200, response.length.toLong())
            exchange.responseBody.use { it.write(response.toByteArray()) }
        }
        val previous = ProxySelector.getDefault()
        server.start()
        try {
            ProxySelector.setDefault(object : ProxySelector() {
                override fun select(uri: URI): List<Proxy> =
                    listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 1)))
                override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
            })
            val resolver = DoHDnsResolver(
                useSecureDns = true,
                directConnect = true,
                dohEndpoints = listOf("http://127.0.0.1:${server.address.port}/dns-query"),
                bypassProxy = true
            )
            assertEquals(
                listOf("192.0.2.11") + DoHDnsResolver.FALLBACK_API_IPS,
                resolver.lookup("app-api.pixiv.net").map { it.hostAddress }
            )
        } finally {
            ProxySelector.setDefault(previous)
            server.stop(0)
        }
    }

    @Test
    fun directModeTriesNextResolverAfterFakeIpAnswer() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        for ((path, address) in listOf("/fake" to "198.18.0.7", "/real" to "192.0.2.12")) {
            server.createContext(path) { exchange ->
                val response = """{"Answer":[{"type":1,"data":"$address"}]}""".toByteArray()
                exchange.sendResponseHeaders(200, response.size.toLong())
                exchange.responseBody.use { it.write(response) }
            }
        }
        server.start()
        try {
            val endpoints = listOf("fake", "real").map { "http://127.0.0.1:${server.address.port}/$it" }
            val resolver = DoHDnsResolver(true, true, endpoints, bypassProxy = true, systemDns = fakeSystemDns("198.18.0.8"))
            assertEquals(
                listOf("192.0.2.12") + DoHDnsResolver.FALLBACK_API_IPS,
                resolver.lookup("app-api.pixiv.net").map { it.hostAddress }
            )
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun webOriginNeverFallsBackToAppApiEdge() {
        val resolver = DoHDnsResolver(true, true, emptyList(), systemDns = fakeSystemDns("198.18.0.55"))
        val addresses = resolver.lookup("www.pixiv.net").map { it.hostAddress }
        assertEquals(listOf("104.18.10.118", "104.18.11.118"), addresses)
        assertTrue(addresses.none { it in DoHDnsResolver.FALLBACK_API_IPS })
    }
    private fun fakeSystemDns(address: String): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> = listOf(InetAddress.getByName(address))
    }
}
