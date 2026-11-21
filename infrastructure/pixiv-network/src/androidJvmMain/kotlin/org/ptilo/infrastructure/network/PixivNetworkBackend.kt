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

/** PiPixiv strict ECH over a separately configured OkHttp client. */
internal object PixivEchNetworkBackend : PixivNetworkBackend {
    override val id: String = "ech"
    override val available: Boolean by lazy {
        try {
            PixivEchTls.socketFactory
            true
        } catch (_: LinkageError) {
            false
        } catch (_: Exception) {
            false
        }
    }
    override val mode: PixivNetworkMode = PixivNetworkMode.ENHANCED
    override fun supports(target: PixivNetworkTarget): Boolean =
        target != PixivNetworkTarget.IMAGE

    override fun install(builder: OkHttpClient.Builder, settings: PtiloSettings, target: PixivNetworkTarget): Boolean {
        if (!available) return false
        builder.addInterceptor(PixivEchInterceptor(strict = settings.pixivNetworkPolicy.modeFor(target) == mode))
        return true
    }
}

internal object ShaftQuicNetworkBackend : PixivNetworkBackend {
    override val id: String = "shaft-quic"
    override val available: Boolean get() = PlatformDirectConnectBridge.supportsDirectApi
    override val mode: PixivNetworkMode = PixivNetworkMode.QUIC
    override fun supports(target: PixivNetworkTarget): Boolean = target != PixivNetworkTarget.IMAGE

    override fun install(builder: OkHttpClient.Builder, settings: PtiloSettings, target: PixivNetworkTarget): Boolean =
        PlatformDirectConnectBridge.installDirectApiInterceptor(builder)
}

internal object PixivCompatibleNetworkBackend : PixivNetworkBackend {
    override val id: String = "compatible"
    override val mode: PixivNetworkMode = PixivNetworkMode.COMPATIBLE
    override fun supports(target: PixivNetworkTarget): Boolean = true
    override fun install(builder: OkHttpClient.Builder, settings: PtiloSettings, target: PixivNetworkTarget): Boolean = true
}
