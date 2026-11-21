package org.ptilo.infrastructure.network.shaft

import okhttp3.OkHttpClient

/** Shaft's separate desktop HTTP/3 adapter; it does not configure TLS or sockets for OkHttp. */
actual object ShaftQuicAdapter {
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
