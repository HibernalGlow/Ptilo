package org.ptilo.infrastructure.network

import okhttp3.OkHttpClient
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkTarget
import org.ptilo.infrastructure.network.shaft.ShaftQuicNetworkBackend
import java.io.IOException

internal data class PixivNetworkPlan(
    val target: PixivNetworkTarget,
    val requestedMode: PixivNetworkMode,
    val backend: PixivNetworkBackend?,
    val reason: String
) {
    val directConnect: Boolean get() = backend != null && backend != StandardPixivNetworkBackend
}

/** Chooses a transport, not a measured handshake result. */
internal object PixivNetworkDispatcher {
    fun plan(settings: PtiloSettings, target: PixivNetworkTarget): PixivNetworkPlan {
        val requested = settings.pixivNetworkPolicy.modeFor(target)
        fun plan(backend: PixivNetworkBackend?, reason: String) = PixivNetworkPlan(target, requested, backend, reason)
        val explicitProxy = settings.desktopProxyType == ProxyType.HTTP || settings.desktopProxyType == ProxyType.SOCKS5
        val reverseProxy = settings.appApiProxy.isNotBlank() &&
            (target == PixivNetworkTarget.APP_API || target == PixivNetworkTarget.OAUTH)
        if (explicitProxy || reverseProxy) {
            return when (requested) {
                PixivNetworkMode.ENHANCED -> plan(null, "ECH 不能与显式代理或 API 反代同时使用")
                PixivNetworkMode.QUIC -> plan(StandardPixivNetworkBackend, "显式代理优先，未尝试 QUIC")
                else -> plan(StandardPixivNetworkBackend, "使用显式代理")
            }
        }
        if (requested == PixivNetworkMode.STANDARD || (requested == PixivNetworkMode.AUTO && !settings.directConnect)) {
            return plan(StandardPixivNetworkBackend, "使用标准 HTTPS")
        }
        val quic = ShaftQuicNetworkBackend
        val compatible = PixivCompatibleNetworkBackend
        return when (requested) {
            PixivNetworkMode.ENHANCED -> plan(null, "当前平台未提供 ECH 后端")
            PixivNetworkMode.QUIC -> if (quic.supports(target) && quic.available) plan(quic, "优先尝试 QUIC")
            else plan(compatible, if (quic.supports(target)) "没有可用的 QUIC 运行时" else "该目标不支持 Shaft QUIC")
            PixivNetworkMode.COMPATIBLE -> plan(compatible, "使用自定义 DNS 与经验证的 HTTPS")
            PixivNetworkMode.AUTO -> when {
                target != PixivNetworkTarget.WEB && quic.supports(target) && quic.available ->
                    plan(quic, "ECH 不可用，优先尝试 QUIC")
                else -> plan(compatible, "使用经验证的兼容直连")
            }
            PixivNetworkMode.STANDARD -> error("Standard HTTPS is handled above")
        }
    }

    fun install(builder: OkHttpClient.Builder, settings: PtiloSettings, plan: PixivNetworkPlan) {
        if (plan.backend?.install(builder, settings, plan.target) == true) {
            return
        }
        // OkHttp is already configured for verified compatibility when QUIC failed to load.
        if (plan.backend == ShaftQuicNetworkBackend) return
        builder.addInterceptor { throw IOException("Pixiv 网络后端不可用：${plan.reason}") }
    }
}
