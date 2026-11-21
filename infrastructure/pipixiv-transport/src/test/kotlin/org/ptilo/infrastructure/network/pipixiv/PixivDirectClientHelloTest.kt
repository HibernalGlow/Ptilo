package org.ptilo.infrastructure.network.pipixiv

import com.mrl.pixiv.common.network.DirectSocketFactory
import com.mrl.pixiv.common.network.PixivEchSslSocketFactory
import com.mrl.pixiv.common.network.PixivEchTls
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Local wire test based on PiPixiv's PixivEchTlsTest (Apache-2.0). */
class PixivDirectClientHelloTest {
    @Test
    fun echHidesOriginalHostAndPinsOuterName() {
        val config = Base64.getDecoder().decode(
            "AEX+DQBBMAAgACCpWXjgfCszTextDRaGYJ7Pmcjt97+vFUzo9eu5OxjAFQAEAAEAAQAS" +
                "Y2xvdWRmbGFyZS1lY2guY29tAAA="
        )
        for (host in listOf(PiPixivTransportAdapter.APP_API_HOST, PiPixivTransportAdapter.OAUTH_HOST)) {
            val factory = PixivEchSslSocketFactory(PixivEchTls.socketFactory) { PixivEchTls.configure(it, config) }
            val hello = captureHello(host, factory)
            val extensions = extensions(hello)
            assertTrue(0xfe0d in extensions)
            assertTrue(extensions.getValue(0).toString(Charsets.US_ASCII).endsWith("cloudflare-ech.com"))
            assertFalse(hello.toString(Charsets.ISO_8859_1).contains(host))
        }
    }

    @Test
    fun omitsSniOnlyOnOfficialImageHosts() {
        val factory = PiPixivTransportAdapter.images(OkHttpClient.Builder()).build().sslSocketFactory
        for (host in listOf(PiPixivTransportAdapter.IMAGE_HOST, PiPixivTransportAdapter.STATIC_IMAGE_HOST)) {
            assertFalse(0 in extensions(captureHello(host, factory)))
        }
        assertTrue(0 in extensions(captureHello("custom.example", factory)))
    }

    private fun captureHello(host: String, factory: SSLSocketFactory): ByteArray {
        val executor = Executors.newSingleThreadExecutor()
        try {
            val loopback = InetAddress.getLoopbackAddress()
            ServerSocket(0, 1, loopback).use { server ->
                server.soTimeout = 3_000
                val captured = executor.submit<ByteArray> {
                    server.accept().use { peer ->
                        peer.soTimeout = 3_000
                        DataInputStream(peer.getInputStream()).run {
                            assertEquals(22, readUnsignedByte())
                            readUnsignedShort()
                            ByteArray(readUnsignedShort()).also(::readFully)
                        }
                    }
                }
                DirectSocketFactory.createSocket(loopback, server.localPort).use { raw ->
                    (factory.createSocket(raw, host, server.localPort, true) as SSLSocket).use { socket ->
                        socket.soTimeout = 3_000
                        assertThrows(SSLException::class.java) { socket.startHandshake() }
                    }
                }
                return captured.get(3, TimeUnit.SECONDS)
            }
        } finally {
            executor.shutdownNow()
        }
    }

    private fun extensions(hello: ByteArray): Map<Int, ByteArray> {
        val data = DataInputStream(hello.inputStream()).run {
            skipBytes(4 + 2 + 32)
            skipBytes(readUnsignedByte())
            skipBytes(readUnsignedShort())
            skipBytes(readUnsignedByte())
            ByteArray(readUnsignedShort()).also(::readFully)
        }
        return DataInputStream(data.inputStream()).run {
            buildMap {
                while (available() > 0) {
                    val type = readUnsignedShort()
                    put(type, ByteArray(readUnsignedShort()).also(::readFully))
                }
            }
        }
    }
}
