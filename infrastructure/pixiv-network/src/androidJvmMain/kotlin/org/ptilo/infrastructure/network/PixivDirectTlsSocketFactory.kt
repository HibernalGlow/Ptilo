package org.ptilo.infrastructure.network

import org.conscrypt.Conscrypt
import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Keeps OkHttp's original URL/hostname verification; only the ClientHello is changed. */
internal class PixivDirectTlsSocketFactory(
    private val delegate: SSLSocketFactory,
    private val echConfig: (() -> ByteArray)? = null,
    private val imageNoSni: Boolean = false
) : SSLSocketFactory() {
    override fun createSocket(socket: Socket, host: String, port: Int, autoClose: Boolean): Socket {
        val omitSni = imageNoSni && host in DoHDnsResolver.PIXIV_IMAGE_HOSTS
        // A numeric peer name prevents SNI even if OkHttp enables TLS extensions (ALPN).
        val tls = delegate.createSocket(socket, if (omitSni) socket.inetAddress.hostAddress else host, port, autoClose)
        try {
            if (tls is SSLSocket) {
                if (omitSni) Conscrypt.setHostname(tls, null)
                if (host in pixivEchHosts && echConfig != null) PixivEchTls.configure(tls, echConfig.invoke())
            }
            return tls
        } catch (failure: Exception) {
            runCatching { tls.close() }
            throw failure
        }
    }

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
    override fun createSocket(): Socket = delegate.createSocket()
    override fun createSocket(host: String, port: Int): Socket = delegate.createSocket(host, port)
    override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int): Socket =
        delegate.createSocket(host, port, local, localPort)
    override fun createSocket(address: InetAddress, port: Int): Socket = delegate.createSocket(address, port)
    override fun createSocket(address: InetAddress, port: Int, local: InetAddress, localPort: Int): Socket =
        delegate.createSocket(address, port, local, localPort)
}
