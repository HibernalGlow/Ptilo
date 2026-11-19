package org.ptilo.infrastructure.network

import ceui.lisa.http.PixivHeaders

/**
 * Adapter for the header helpers this module needs.
 *
 * Upstream `ceui.lisa.http.PixivHeaders` only exposes an instance API (`xClientTime` / `xClientHash`),
 * while the values below are mirrored from `ceui.pixiv.network.HeaderInterceptor` in
 * `upstream/pixiv-shaft` (iOS client fingerprint 8.6.10 / iOS 26.5 / iPhone16,2).
 */
internal object PixivHeaderCompat {
    const val APP_VERSION = "8.6.10"
    const val APP_OS_VERSION = "26.5"
    const val DEVICE_MODEL = "iPhone16,2"
    const val USER_AGENT = "PixivIOSApp/$APP_VERSION (iOS $APP_OS_VERSION; $DEVICE_MODEL)"

    data class Nonce(val clientTime: String, val clientHash: String)

    fun createNonce(): Nonce {
        val headers = PixivHeaders()
        return Nonce(headers.xClientTime, headers.xClientHash)
    }
}
