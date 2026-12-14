package org.ptilo.infrastructure.network

import okhttp3.OkHttpClient
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkTarget

/** A concrete transport selected by [PixivNetworkDispatcher]. */
internal interface PixivNetworkBackend {
    val id: String
    val mode: PixivNetworkMode
    val available: Boolean get() = true
    fun supports(target: PixivNetworkTarget): Boolean
    fun install(builder: OkHttpClient.Builder, settings: PtiloSettings, target: PixivNetworkTarget): Boolean
}

internal object StandardPixivNetworkBackend : PixivNetworkBackend {
    override val id: String = "standard"
    override val mode: PixivNetworkMode = PixivNetworkMode.STANDARD
    override fun supports(target: PixivNetworkTarget): Boolean = true
    override fun install(builder: OkHttpClient.Builder, settings: PtiloSettings, target: PixivNetworkTarget): Boolean = true
}

internal object PixivCompatibleNetworkBackend : PixivNetworkBackend {
    override val id: String = "compatible"
    override val mode: PixivNetworkMode = PixivNetworkMode.COMPATIBLE
    override fun supports(target: PixivNetworkTarget): Boolean = true
    override fun install(builder: OkHttpClient.Builder, settings: PtiloSettings, target: PixivNetworkTarget): Boolean = true
}
