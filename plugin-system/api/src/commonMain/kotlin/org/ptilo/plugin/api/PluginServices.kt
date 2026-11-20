package org.ptilo.plugin.api

import app.cash.zipline.ZiplineService
import kotlinx.serialization.Serializable

/**
 * 所有 Zipline 插件必须实现的通用核心生命周期服务（对应 Spotube 的 CoreAPI 设计，但不含业务耦合）。
 */
interface PluginCoreService : ZiplineService {
    suspend fun getPluginInfo(): PluginRuntimeInfo
    suspend fun onActivate(capabilities: HostCapabilities): PluginActivationResult
    suspend fun onDeactivate()
}

@Serializable
data class PluginRuntimeInfo(
    val id: String,
    val name: String,
    val version: String,
    val description: String = "",
    val providedExtensions: List<String> = emptyList()
)

@Serializable
data class PluginActivationResult(
    val accepted: Boolean,
    val message: String = "",
    val unsupportedFeatures: List<String> = emptyList()
)

/**
 * 宿主向插件提供的通用日志服务。
 */
interface HostLogService : ZiplineService {
    fun log(level: String, tag: String, message: String)
}

/**
 * 宿主向插件提供的隔离键值对存储（仅限该插件自己的命名空间）。
 */
interface HostStorageService : ZiplineService {
    suspend fun getString(key: String): String?
    suspend fun putString(key: String, value: String): Boolean
    suspend fun remove(key: String): Boolean
    suspend fun keys(): List<String>
    suspend fun clear(): Boolean
}

@Serializable
data class HostHttpRequest(
    val method: String = "GET",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null
)

@Serializable
data class HostHttpResponse(
    val statusCode: Int,
    val body: String = "",
    val headers: Map<String, String> = emptyMap(),
    val error: String? = null
)

/**
 * 宿主向插件提供的受权限控制的 HTTP 请求代理（不暴露宿主 Token / Cookie）。
 */
interface HostHttpService : ZiplineService {
    suspend fun execute(request: HostHttpRequest): HostHttpResponse
}

object GenericPluginServices {
    const val PLUGIN_CORE = "ptilo.plugin.core"
    const val HOST_LOG = "ptilo.host.log"
    const val HOST_STORAGE = "ptilo.host.storage"
    const val HOST_HTTP = "ptilo.host.http"
}
