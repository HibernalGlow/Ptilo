package org.ptilo.core.contracts

import kotlinx.serialization.Serializable

/**
 * 预置图源标识常量：
 * - 历史纯数字作品 ID 默认归属 [PIXIV]，保证既有本地数据零破坏兼容。
 */
object SourceIds {
    const val PIXIV = "pixiv"
    const val BOORU_DANBOORU = "booru.danbooru"
    const val BOORU_SAFEBOORU_DONMAI = "booru.safebooru_donmai"
    const val BOORU_GELBOORU = "booru.gelbooru"
    const val BOORU_SAFEBOORU_ORG = "booru.safebooru_org"
    const val BOORU_YANDERE = "booru.yandere"
    const val BOORU_KONACHAN = "booru.konachan"
    const val BOORU_KONACHAN_COM = "booru.konachan_com"
    const val BOORU_E621 = "booru.e621"
    const val BOORU_E926 = "booru.e926"
    const val BOORU_AIBOORU = "booru.aibooru"
    const val BOORU_WALLHAVEN = "booru.wallhaven"
    const val BOORU_ANIME_PICTURES = "booru.anime_pictures"
}

/**
 * 跨图源复合作品主键。
 * 规范字符串格式：`"$sourceId:$nativeId"`；若输入为纯数字，自动兼容映射为 `pixiv:<id>`。
 */
@Serializable
data class MediaKey(
    val sourceId: String,
    val nativeId: String
) {
    val isPixiv: Boolean get() = sourceId == SourceIds.PIXIV

    fun pixivIdOrNull(): Long? = if (isPixiv) nativeId.toLongOrNull() else null

    fun toCanonicalString(): String = "$sourceId:$nativeId"

    companion object {
        fun pixiv(illustId: Long): MediaKey = MediaKey(SourceIds.PIXIV, illustId.toString())

        fun parse(raw: String): MediaKey? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val sep = trimmed.indexOf(':')
            if (sep < 0) {
                return if (trimmed.all { it.isDigit() }) {
                    MediaKey(SourceIds.PIXIV, trimmed)
                } else {
                    null
                }
            }
            val src = trimmed.substring(0, sep).trim()
            val id = trimmed.substring(sep + 1).trim()
            if (src.isEmpty() || id.isEmpty()) return null
            return MediaKey(src, id)
        }
    }
}

@Serializable
enum class TagCategory {
    GENERAL,
    ARTIST,
    CHARACTER,
    COPYRIGHT,
    META,
    SPECIES
}

@Serializable
enum class ContentRating(val severity: Int, val shortCode: String, val displayName: String) {
    GENERAL(0, "g", "全年龄"),
    SENSITIVE(1, "s", "轻度敏感"),
    QUESTIONABLE(2, "q", "擦边/存疑"),
    EXPLICIT(3, "e", "R-18 / 限制级"),
    UNKNOWN(1, "u", "未分级");

    fun isAllowedUnder(maxRating: ContentRating): Boolean = severity <= maxRating.severity

    companion object {
        fun fromBooruCode(raw: String?): ContentRating = when (raw?.trim()?.lowercase()) {
            "g", "general" -> GENERAL
            "s", "safe", "sensitive" -> SENSITIVE
            "q", "questionable" -> QUESTIONABLE
            "e", "explicit" -> EXPLICIT
            else -> UNKNOWN
        }
    }
}

@Serializable
enum class MediaVariantRole {
    PREVIEW,
    SAMPLE,
    ORIGINAL
}

@Serializable
data class MediaVariant(
    val role: MediaVariantRole,
    val url: String,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String = "",
    val md5: String = "",
    val fileSizeBytes: Long = 0L
)

@Serializable
data class NormalizedTag(
    val name: String,
    val translatedName: String? = null,
    val category: TagCategory = TagCategory.GENERAL,
    val postCount: Int = 0
)

@Serializable
data class ArtworkAuthorRef(
    val id: String = "",
    val name: String,
    val avatarUrl: String = ""
)

/**
 * 统一跨图源作品模型：仅收敛共有核心字段，Pixiv/Booru 专属能力由 Capability Facets 扩展暴露。
 */
@Serializable
data class UnifiedArtwork(
    val key: MediaKey,
    val title: String? = null,
    val authors: List<ArtworkAuthorRef> = emptyList(),
    val mediaAssets: List<MediaVariant> = emptyList(),
    val tags: List<NormalizedTag> = emptyList(),
    val rating: ContentRating = ContentRating.UNKNOWN,
    val score: Int = 0,
    val favoriteCount: Int = 0,
    val sourceUrl: String? = null,
    val parentId: String? = null,
    val hasChildren: Boolean = false,
    val pageCount: Int = 1,
    val createdAt: String = "",
    val extMetadata: Map<String, String> = emptyMap()
) {
    fun variantFor(role: MediaVariantRole): MediaVariant? =
        mediaAssets.firstOrNull { it.role == role && it.url.isNotBlank() }

    fun previewUrl(): String =
        variantFor(MediaVariantRole.PREVIEW)?.url
            ?: variantFor(MediaVariantRole.SAMPLE)?.url
            ?: variantFor(MediaVariantRole.ORIGINAL)?.url
            ?: ""

    fun sampleUrl(): String =
        variantFor(MediaVariantRole.SAMPLE)?.url
            ?: variantFor(MediaVariantRole.ORIGINAL)?.url
            ?: variantFor(MediaVariantRole.PREVIEW)?.url
            ?: ""

    fun originalUrl(): String =
        variantFor(MediaVariantRole.ORIGINAL)?.url
            ?: variantFor(MediaVariantRole.SAMPLE)?.url
            ?: variantFor(MediaVariantRole.PREVIEW)?.url
            ?: ""

    val width: Int
        get() = variantFor(MediaVariantRole.ORIGINAL)?.width?.takeIf { it > 0 }
            ?: variantFor(MediaVariantRole.SAMPLE)?.width?.takeIf { it > 0 }
            ?: variantFor(MediaVariantRole.PREVIEW)?.width
            ?: 0

    val height: Int
        get() = variantFor(MediaVariantRole.ORIGINAL)?.height?.takeIf { it > 0 }
            ?: variantFor(MediaVariantRole.SAMPLE)?.height?.takeIf { it > 0 }
            ?: variantFor(MediaVariantRole.PREVIEW)?.height
            ?: 0

    fun displayTitle(): String {
        title?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val character = tags.firstOrNull { it.category == TagCategory.CHARACTER }?.name
        val copyright = tags.firstOrNull { it.category == TagCategory.COPYRIGHT }?.name
        return when {
            !character.isNullOrBlank() && !copyright.isNullOrBlank() -> "$character ($copyright)"
            !character.isNullOrBlank() -> character
            !copyright.isNullOrBlank() -> copyright
            else -> "#${key.nativeId}"
        }
    }
}

@Serializable
data class MultiSourceKeepEntryDto(
    val key: MediaKey,
    val title: String = "",
    val previewUrl: String = "",
    val createdAt: Long
)
