package org.ptilo.infrastructure.network

import okhttp3.OkHttpClient

/** Platform adapters for Shaft's Android Cronet transport and desktop HTTP/3 curl transport. */
expect object PlatformDirectConnectBridge {
    /** 当前平台直连引擎名称（供 UI / CLI 展示） */
    val engineName: String

    /** 当前平台是否支持原生 Cronet QUIC/HTTP3 通道 */
    val supportsNativeCronet: Boolean

    /** Native Cronet on Android, or an HTTP/3-enabled curl on desktop. */
    val supportsDirectApi: Boolean

    /** 在直连开启且未配置 PxveAPI 代理时，为 OkHttpClient.Builder 挂载平台直连拦截器 */
    fun installDirectApiInterceptor(builder: OkHttpClient.Builder): Boolean

}
