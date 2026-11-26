package org.ptilo.core.domain

/**
 * 跨模块功能视图统一状态（加载 / 就绪 / 空 / 需登录 / 服务不可用 / 错误）。
 */
sealed interface PtiloFeatureState<out T> {
    data object Loading : PtiloFeatureState<Nothing>

    data class Ready<out T>(
        val data: T,
        val nextCursor: String? = null,
        val isAppending: Boolean = false
    ) : PtiloFeatureState<T>

    data class Empty(
        val hint: String = ""
    ) : PtiloFeatureState<Nothing>

    data class AuthRequired(
        val serviceName: String,
        val actionHint: String = ""
    ) : PtiloFeatureState<Nothing>

    data class ServiceUnavailable(
        val serviceName: String,
        val reason: String,
        val externalUrl: String? = null
    ) : PtiloFeatureState<Nothing>

    data class Error(
        val message: String,
        val retryable: Boolean = true
    ) : PtiloFeatureState<Nothing>

    val dataOrNull: T?
        get() = (this as? Ready<T>)?.data

    val isLoading: Boolean
        get() = this is Loading
}

inline fun <T, R> PtiloFeatureState<T>.mapReady(transform: (T) -> R): PtiloFeatureState<R> = when (this) {
    is PtiloFeatureState.Loading -> this
    is PtiloFeatureState.Ready -> PtiloFeatureState.Ready(
        data = transform(data),
        nextCursor = nextCursor,
        isAppending = isAppending
    )
    is PtiloFeatureState.Empty -> this
    is PtiloFeatureState.AuthRequired -> this
    is PtiloFeatureState.ServiceUnavailable -> this
    is PtiloFeatureState.Error -> this
}

/**
 * 频道或服务能力归属与可用性描述，避免将三方/自建/官方通道混为一谈。
 */
sealed interface ChannelCapability {
    data object OfficialPixiv : ChannelCapability
    data class ShaftBackend(val backendName: String) : ChannelCapability
    data object FanboxSession : ChannelCapability
    data class RequiresLogin(val serviceName: String) : ChannelCapability
    data class Unavailable(val reason: String) : ChannelCapability
}
