package org.ptilo.core.domain.network

import kotlinx.serialization.Serializable

/**
 * 按请求目标保存网络策略，避免用一个全局直连开关覆盖 API、OAuth、Web 与图片。
 * 默认 AUTO 保持现有行为：开启 Shaft 直连时，API 优先 QUIC，图片使用兼容直连。
 */
@Serializable
data class PixivNetworkPolicy(
    val appApi: PixivNetworkMode = PixivNetworkMode.AUTO,
    val oauth: PixivNetworkMode = PixivNetworkMode.AUTO,
    val web: PixivNetworkMode = PixivNetworkMode.AUTO,
    val image: PixivNetworkMode = PixivNetworkMode.AUTO
) {
    fun modeFor(target: PixivNetworkTarget): PixivNetworkMode = when (target) {
        PixivNetworkTarget.APP_API -> appApi
        PixivNetworkTarget.OAUTH -> oauth
        PixivNetworkTarget.WEB -> web
        PixivNetworkTarget.IMAGE -> image
    }

    fun withMode(target: PixivNetworkTarget, mode: PixivNetworkMode): PixivNetworkPolicy = when (target) {
        PixivNetworkTarget.APP_API -> copy(appApi = mode)
        PixivNetworkTarget.OAUTH -> copy(oauth = mode)
        PixivNetworkTarget.WEB -> copy(web = mode)
        PixivNetworkTarget.IMAGE -> copy(image = mode)
    }
}
