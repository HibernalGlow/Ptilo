package org.ptilo.infrastructure.network

import com.mrl.pixiv.common.data.Constants
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import javax.net.SocketFactory
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

/**
 * The deliberately small Ptilo boundary around the PiPixiv submodule.
 *
 * PiPixiv owns the transport primitives and the canonical Pixiv host constants.
 * Ptilo owns request orchestration and maps responses into its existing domain
 * model. Keeping this bridge small means an upstream PiPixiv update does not
 * require copying or forking its implementation into Ptilo.
 */
internal object PiPixivApiBridge {
    const val appApiHost: String = Constants.API_HOST
    const val oauthHost: String = Constants.AUTH_HOST
    const val imageHost: String = Constants.IMAGE_HOST
    const val staticImageHost: String = Constants.STATIC_IMAGE_HOST

    val echSocketFactory: SSLSocketFactory
        get() = com.mrl.pixiv.common.network.PixivEchTls.socketFactory

    val echTrustManager: X509TrustManager
        get() = com.mrl.pixiv.common.network.PixivEchTls.trustManager

    val directSocketFactory: SocketFactory
        get() = com.mrl.pixiv.common.network.DirectSocketFactory

    fun configureEch(socket: SSLSocket, config: ByteArray) {
        com.mrl.pixiv.common.network.PixivEchTls.configure(socket, config)
    }

    fun appApiUrl(path: String): HttpUrl = url(appApiHost, path)

    fun oauthUrl(path: String): HttpUrl = url(oauthHost, path)

    private fun url(host: String, path: String): HttpUrl =
        "https://$host/${path.trimStart('/')}".toHttpUrl()
}

/**
 * Compatibility aliases for the existing Ptilo transport composition.
 * The implementation remains in PiPixiv; these names contain no TLS logic.
 */
internal object PixivEchTls {
    val socketFactory: SSLSocketFactory
        get() = PiPixivApiBridge.echSocketFactory
    val trustManager: X509TrustManager
        get() = PiPixivApiBridge.echTrustManager
    fun configure(socket: SSLSocket, config: ByteArray) =
        PiPixivApiBridge.configureEch(socket, config)
}

internal val DirectSocketFactory: SocketFactory
    get() = PiPixivApiBridge.directSocketFactory
