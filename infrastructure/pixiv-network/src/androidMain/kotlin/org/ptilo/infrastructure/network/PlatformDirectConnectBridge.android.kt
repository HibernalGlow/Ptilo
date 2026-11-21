package org.ptilo.infrastructure.network

import android.content.Context
import ceui.lisa.http.CronetInterceptor
import okhttp3.OkHttpClient
import org.chromium.net.NetworkException
import org.chromium.net.QuicException
import java.io.IOException

/** Uses the original Shaft Java adapter and embedded native Cronet library. */
actual object PlatformDirectConnectBridge {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var nativeUnavailable = false

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    actual val engineName: String
        get() = if (supportsNativeCronet) "Android Cronet/QUIC (Shaft 原生)"
        else "Android OkHttp (Cronet 未就绪)"

    actual val supportsNativeCronet: Boolean
        get() = appContext != null && !nativeUnavailable

    actual val supportsDirectApi: Boolean
        get() = supportsNativeCronet

    actual fun installDirectApiInterceptor(builder: OkHttpClient.Builder): Boolean {
        val context = appContext ?: return false
        val nativeBuilder = OkHttpClient.Builder()
        CronetInterceptor.installOn(nativeBuilder, context)
        val native = nativeBuilder.interceptors().filterIsInstance<CronetInterceptor>().firstOrNull()
        nativeUnavailable = native == null
        if (native != null) {
            val policy = builder.build()
            builder.addInterceptor { chain ->
                if (DirectConnectPolicy.shouldIntercept(chain.request(), policy.proxy, policy.proxySelector)) {
                    try {
                        native.intercept(chain)
                    } catch (failure: IOException) {
                        val request = chain.request()
                        val cause = failure.cause
                        val failedQuic = cause is QuicException && cause.errorCode == NetworkException.ERROR_QUIC_PROTOCOL_FAILED
                        if (!failedQuic || request.method !in setOf("GET", "HEAD") || request.body != null || chain.call().isCanceled()) {
                            throw failure
                        }
                        chain.proceed(request.withQuicFallback("Cronet QUIC 协商失败"))
                    }
                } else chain.proceed(chain.request())
            }
        }
        return native != null
    }

}
