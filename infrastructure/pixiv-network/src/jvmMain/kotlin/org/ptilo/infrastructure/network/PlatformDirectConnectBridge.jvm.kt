package org.ptilo.infrastructure.network

import okhttp3.OkHttpClient

/** Desktop API requests use HTTP/3 curl while images use Shaft's portable TLS source. */
actual object PlatformDirectConnectBridge {
    actual val engineName: String
        get() = if (supportsDirectApi) "JVM curl HTTP/3 + OkHttp 图床"
        else "JVM OkHttp (缺少 HTTP/3 curl)"
    actual val supportsNativeCronet: Boolean = false
    actual val supportsDirectApi: Boolean get() = CurlHttp3Runtime.executable != null

    actual fun installDirectApiInterceptor(builder: OkHttpClient.Builder): Boolean {
        val executable = CurlHttp3Runtime.executable ?: return false
        val policy = builder.build()
        builder.addInterceptor(
            CurlHttp3Interceptor(
                executable = executable,
                proxy = policy.proxy,
                proxySelector = policy.proxySelector,
                fallbackOnConnectivityFailure = true
            )
        )
        return true
    }
}
