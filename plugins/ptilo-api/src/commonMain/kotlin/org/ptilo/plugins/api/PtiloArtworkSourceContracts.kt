package org.ptilo.plugins.api

import app.cash.zipline.ZiplineService
import kotlinx.serialization.Serializable

/**
 * Zipline 沙箱插件多图源桥接契约（用于长尾 Booru / 自定义抓取站）：
 * - 全部参数与返回值均为纯 Kotlinx Serialization DTO，不暴露宿主 Socket/Token；
 * - 插件如需发起网络请求，必须通过 `plugin-system:api` 宿主受控 `HostHttpRequest` 代理。
 */
@Serializable
data class PluginArtworkSourceDescriptor(
    val sourceId: String,
    val displayName: String,
    val baseUrl: String = "",
    val supportsAutocomplete: Boolean = false,
    val description: String = ""
)

@Serializable
data class PluginArtworkTag(
    val name: String,
    val translatedName: String? = null,
    val category: String = "GENERAL"
)

@Serializable
data class PluginUnifiedArtwork(
    val sourceId: String,
    val nativeId: String,
    val title: String? = null,
    val authors: List<String> = emptyList(),
    val previewUrl: String = "",
    val sampleUrl: String = "",
    val originalUrl: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val rating: String = "UNKNOWN",
    val score: Int = 0,
    val sourceUrl: String? = null,
    val tags: List<PluginArtworkTag> = emptyList(),
    val createdAt: String = ""
)

@Serializable
data class PluginArtworkPage(
    val sourceId: String,
    val items: List<PluginUnifiedArtwork> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = nextCursor != null,
    val warning: String? = null
)

@Serializable
data class PluginTagSuggestion(
    val name: String,
    val translatedName: String? = null,
    val category: String = "GENERAL",
    val postCount: Int = 0
)

interface PtiloArtworkSourceService : ZiplineService {
    suspend fun listSources(): List<PluginArtworkSourceDescriptor>
    suspend fun search(sourceId: String, query: String, cursor: String? = null, limit: Int = 30): PluginArtworkPage
    suspend fun getDetail(sourceId: String, nativeId: String): PluginUnifiedArtwork?
    suspend fun autocompleteTags(sourceId: String, prefix: String, limit: Int = 15): List<PluginTagSuggestion>
}
