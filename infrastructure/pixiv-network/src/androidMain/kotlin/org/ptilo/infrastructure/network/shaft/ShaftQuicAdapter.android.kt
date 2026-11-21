package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.withQuicFallback
import android.content.Context
import ceui.lisa.http.CronetInterceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.chromium.net.NetworkException
import java.io.IOException

/** Uses the original Shaft Java adapter and embedded native Cronet library. */
actual object ShaftQuicAdapter {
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
                        if (chain.call().isCanceled() || !canFallbackFromCronet(request, failure)) throw failure
                        chain.proceed(request.withQuicFallback("Cronet 连接失败，回退到经验证的 HTTPS"))
                    }
                } else chain.proceed(chain.request())
            }
        }
        return native != null
    }

}

internal fun canFallbackFromCronet(request: Request, failure: IOException): Boolean {
    if ((request.method != "GET" && request.method != "HEAD") || request.body != null) return false
    val error = failure.cause as? NetworkException ?: return false
    // Do not treat ERROR_OTHER (which includes certificate failures) as a connectivity fallback.
    return when (error.errorCode) {
        NetworkException.ERROR_HOSTNAME_NOT_RESOLVED,
        NetworkException.ERROR_NETWORK_CHANGED,
        NetworkException.ERROR_TIMED_OUT,
        NetworkException.ERROR_CONNECTION_CLOSED,
        NetworkException.ERROR_CONNECTION_TIMED_OUT,
        NetworkException.ERROR_CONNECTION_REFUSED,
        NetworkException.ERROR_CONNECTION_RESET,
        NetworkException.ERROR_ADDRESS_UNREACHABLE,
        NetworkException.ERROR_QUIC_PROTOCOL_FAILED -> true
        else -> false
    }
}
