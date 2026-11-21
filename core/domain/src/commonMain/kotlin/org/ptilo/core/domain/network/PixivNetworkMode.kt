package org.ptilo.core.domain.network

import kotlinx.serialization.Serializable

/**
 * Pixiv 请求使用的传输策略。
 *
 * ECH 与 HTTP/3 是两种独立的传输后端，不能把它们当成同一连接上的两个
 * TLS 开关。ENHANCED 在没有真正 ECH 实现时必须保持不可用，不能降级成普通 TLS。
 */
@Serializable
enum class PixivNetworkMode(val displayName: String) {
    AUTO("自动选择"),
    ENHANCED("ECH 加密连接"),
    QUIC("HTTP/3 / QUIC"),
    COMPATIBLE("兼容直连"),
    STANDARD("标准 HTTPS")
}
