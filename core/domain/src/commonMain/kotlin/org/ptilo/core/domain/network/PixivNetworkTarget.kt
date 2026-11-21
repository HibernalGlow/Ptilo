package org.ptilo.core.domain.network

import kotlinx.serialization.Serializable

/** Pixiv 的请求目标，允许 API 与图床采用不同策略。 */
@Serializable
enum class PixivNetworkTarget(val displayName: String) {
    APP_API("App API"),
    OAUTH("OAuth"),
    WEB("Web API"),
    IMAGE("图片")
}
