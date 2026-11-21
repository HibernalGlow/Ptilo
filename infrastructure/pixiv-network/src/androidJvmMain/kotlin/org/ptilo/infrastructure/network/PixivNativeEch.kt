package org.ptilo.infrastructure.network

/** JNI boundary shared by Android and desktop. Native code has no insecure TLS mode. */
internal object PixivNativeEch {
    val available: Boolean by lazy {
        try {
            val path = System.getProperty("ptilo.ech.library") ?: System.getenv("PTILO_ECH_LIBRARY")
            if (path.isNullOrBlank()) System.loadLibrary("ptilo_ech") else System.load(path)
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    external fun exchange(echConfig: ByteArray, metadata: ByteArray, body: ByteArray): ByteArray
}
