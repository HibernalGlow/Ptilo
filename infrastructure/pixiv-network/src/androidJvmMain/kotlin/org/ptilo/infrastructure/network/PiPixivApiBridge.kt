package org.ptilo.infrastructure.network

import okhttp3.OkHttpClient
import org.ptilo.infrastructure.network.pipixiv.PiPixivTransportAdapter
import java.io.IOException

/**
 * The only Ptilo-facing boundary for PiPixiv transport functionality.
 *
 * PiPixiv owns the ECH/TLS/socket implementation and canonical Pixiv hosts.
 * This bridge deliberately contains only delegation, so an upstream update is
 * absorbed by the transport module without copying implementation into Ptilo.
 */
internal object PiPixivApiBridge {
    const val APP_API_HOST: String = PiPixivTransportAdapter.APP_API_HOST
    const val OAUTH_HOST: String = PiPixivTransportAdapter.OAUTH_HOST
    const val IMAGE_HOST: String = PiPixivTransportAdapter.IMAGE_HOST
    const val STATIC_IMAGE_HOST: String = PiPixivTransportAdapter.STATIC_IMAGE_HOST

    val available: Boolean
        get() = PiPixivTransportAdapter.available

    fun direct(builder: OkHttpClient.Builder): OkHttpClient.Builder =
        PiPixivTransportAdapter.direct(builder)

    fun ech(builder: OkHttpClient.Builder): OkHttpClient.Builder =
        PiPixivTransportAdapter.ech(builder)

    fun wasEchRejected(failure: IOException): Boolean = PiPixivTransportAdapter.wasRejected(failure)

    fun images(builder: OkHttpClient.Builder): OkHttpClient.Builder =
        PiPixivTransportAdapter.images(builder)
}
