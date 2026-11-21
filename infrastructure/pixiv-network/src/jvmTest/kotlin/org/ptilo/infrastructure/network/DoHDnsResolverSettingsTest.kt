package org.ptilo.infrastructure.network

import com.sun.net.httpserver.HttpServer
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
            dohEndpoints = emptyList()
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
            val response = """{"Answer":[{"type":1,"data":"192.0.2.11"}]}""".toByteArray()
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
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
            assertEquals("192.0.2.11", resolver.lookup("app-api.pixiv.net").single().hostAddress)
        } finally {
            ProxySelector.setDefault(previous)
            server.stop(0)
        }
    }

}
