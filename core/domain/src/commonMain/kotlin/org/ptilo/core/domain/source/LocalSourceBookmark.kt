package org.ptilo.core.domain.source

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.domain.currentTimeMillis

/**
 * 全站点本地收藏记录（适用于所有 Booru / 非 Pixiv 图源）：
 * - 以 [MediaKey] 为全局唯一主键，保留离线渲染与重新打开详情所需的完整元数据；
 * - 序列化为 JSON 持久化到本地配置目录，跨重启保留。
 */
@Serializable
data class LocalSourceBookmark(
    val key: MediaKey,
    val sourceDisplayName: String,
    val title: String,
    val authorName: String = "",
    val authorTag: String = "",
    val width: Int = 1000,
    val height: Int = 1000,
    val pageCount: Int = 1,
    val previewUrl: String = "",
    val pageUrls: List<String> = emptyList(),
    val tags: List<NormalizedTag> = emptyList(),
    val rating: ContentRating = ContentRating.UNKNOWN,
    val score: Int = 0,
    val favoriteCount: Int = 0,
    val sourceUrl: String? = null,
    val mediaType: String = "illust",
    val mediaHeaders: Map<String, String> = emptyMap(),
    val savedAtEpochMs: Long = currentTimeMillis()
) {
    val canonicalKey: String get() = key.toCanonicalString()
}

@Serializable
data class LocalSourceBookmarkDocument(
    val version: Int = 1,
    val items: List<LocalSourceBookmark> = emptyList()
)

object LocalSourceBookmarkCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun encode(items: List<LocalSourceBookmark>): String =
        json.encodeToString(LocalSourceBookmarkDocument(version = 1, items = items))

    fun decode(raw: String): List<LocalSourceBookmark> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        return runCatching {
            json.decodeFromString<LocalSourceBookmarkDocument>(trimmed).items
        }.getOrElse {
            runCatching { json.decodeFromString<List<LocalSourceBookmark>>(trimmed) }.getOrDefault(emptyList())
        }
    }
}
