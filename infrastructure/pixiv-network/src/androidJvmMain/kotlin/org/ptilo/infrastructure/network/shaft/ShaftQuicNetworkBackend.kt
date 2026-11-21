package org.ptilo.infrastructure.network.shaft

import okhttp3.OkHttpClient
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkTarget
import org.ptilo.infrastructure.network.PixivNetworkBackend

internal object ShaftQuicNetworkBackend : PixivNetworkBackend {
    override val id: String = "shaft-quic"
    override val available: Boolean get() = ShaftQuicAdapter.supportsDirectApi
    override val mode: PixivNetworkMode = PixivNetworkMode.QUIC
    override fun supports(target: PixivNetworkTarget): Boolean = target != PixivNetworkTarget.IMAGE

    override fun install(builder: OkHttpClient.Builder, settings: PtiloSettings, target: PixivNetworkTarget): Boolean =
        ShaftQuicAdapter.installDirectApiInterceptor(builder)
}
