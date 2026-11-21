package org.ptilo.infrastructure.network.pipixiv

import com.mrl.pixiv.common.data.Constants
import com.mrl.pixiv.common.network.DirectSocketFactory
import com.mrl.pixiv.common.network.PixivEchSslSocketFactory
import com.mrl.pixiv.common.network.PixivEchTls
import com.mrl.pixiv.common.network.bypassECH
import okhttp3.OkHttpClient
import org.conscrypt.EchRejectedException
import java.io.IOException
import java.net.Proxy

/** Only the pinned PiPixiv source set owns the TLS and socket implementations. */
object PiPixivTransportAdapter {
    const val APP_API_HOST = Constants.API_HOST
    const val OAUTH_HOST = Constants.AUTH_HOST
    const val IMAGE_HOST = Constants.IMAGE_HOST
    const val STATIC_IMAGE_HOST = Constants.STATIC_IMAGE_HOST

    val available: Boolean by lazy {
        try {
            PixivEchTls.socketFactory
            true
        } catch (_: LinkageError) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun direct(builder: OkHttpClient.Builder): OkHttpClient.Builder =
        builder.proxy(Proxy.NO_PROXY).socketFactory(DirectSocketFactory)

    fun ech(builder: OkHttpClient.Builder): OkHttpClient.Builder =
        direct(builder).bypassECH("https://223.6.6.6/resolve")

    fun wasRejected(failure: IOException): Boolean = failure is EchRejectedException

    fun images(builder: OkHttpClient.Builder): OkHttpClient.Builder = builder.sslSocketFactory(
        PixivEchSslSocketFactory(PixivEchTls.socketFactory) {
            throw IOException("Pixiv API requests must not use the image transport")
        },
        PixivEchTls.trustManager
    )
}
