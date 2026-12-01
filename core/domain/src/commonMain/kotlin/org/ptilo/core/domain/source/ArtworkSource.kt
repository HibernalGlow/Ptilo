package org.ptilo.core.domain.source

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ArtworkAuthorRef
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork

@Serializable
enum class ArtworkSourceKind {
    CREATOR_PLATFORM,
    BOORU_BUILTIN,
    ZIPLINE_PLUGIN
}

@Serializable
enum class BooruEngineType(val displayName: String) {
    DANBOORU_V2("Danbooru v2"),
    GELBOORU_DAPI("Gelbooru DAPI"),
    MOEBOORU("Moebooru"),
    E621("e621 / e926"),
    WALLHAVEN("Wallhaven"),
    ANIME_PICTURES("Anime-Pictures")
}

@Serializable
enum class SourceCapability {
    SEARCH,
    DETAIL,
    POPULAR,
    TAG_AUTOCOMPLETE,
    POOLS,
    POST_RELATIONS,
    TRANSLATION_NOTES,
    REMOTE_FAVORITE
}

@Serializable
enum class PopularPeriod(val displayName: String) {
    DAY("今日热门"),
    WEEK("本周热门"),
    MONTH("本月热门")
}

@Serializable
data class ArtworkSourceDescriptor(
    val sourceId: String,
    val displayName: String,
    val kind: ArtworkSourceKind,
    val engineType: BooruEngineType? = null,
    val baseUrl: String = "",
    val capabilities: Set<SourceCapability> = setOf(SourceCapability.SEARCH, SourceCapability.DETAIL),
    val requiresAuth: Boolean = false
)

@Serializable
enum class ArtworkMediaFilter(val displayName: String, val shortLabel: String) {
    ALL("全部类型", "全部"),
    IMAGE("静态图片", "图片"),
    ANIMATED_GIF("动图 / GIF", "动图"),
    VIDEO("视频 (MP4/WebM)", "视频")
}

@Serializable
data class ArtworkQuery(
    val rawQuery: String = "",
    val tags: List<String> = emptyList(),
    val excludedTags: List<String> = emptyList(),
    val maxRating: ContentRating? = null,
    val mediaFilter: ArtworkMediaFilter = ArtworkMediaFilter.ALL,
    val cursor: String? = null,
    val page: Int = 1,
    val limit: Int = 40
) {
    fun effectiveTagString(): String {
        val parts = mutableListOf<String>()
        rawQuery.trim().takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        tags.map { it.trim() }.filter { it.isNotEmpty() }.forEach { parts.add(it) }
        excludedTags.map { it.trim().removePrefix("-") }.filter { it.isNotEmpty() }.forEach { parts.add("-$it") }
        return parts.joinToString(" ").trim()
    }
}

@Serializable
data class ArtworkPage(
    val sourceId: String,
    val items: List<UnifiedArtwork>,
    val nextCursor: String? = null,
    val hasMore: Boolean = nextCursor != null,
    val warning: String? = null
)

@Serializable
data class TagSuggestion(
    val name: String,
    val translatedName: String? = null,
    val category: TagCategory = TagCategory.GENERAL,
    val postCount: Int = 0
)

@Serializable
data class ArtworkPool(
    val id: String,
    val name: String,
    val description: String = "",
    val postCount: Int = 0,
    val coverUrl: String = ""
)

@Serializable
data class ArtworkTranslationNote(
    val id: String,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val body: String
)

/**
 * 跨图源统一核心契约：所有内置 Booru 引擎、Pixiv 适配器与 Zipline 插件均实现本接口。
 */
interface ArtworkSource {
    val descriptor: ArtworkSourceDescriptor

    suspend fun search(query: ArtworkQuery): ArtworkPage

    suspend fun getDetail(nativeId: String): UnifiedArtwork?

    fun resolveMediaHeaders(url: String): Map<String, String> = emptyMap()
}

/** 可选能力面：热门作品榜单（对齐 BooruFlow Popular 发现能力）。 */
interface PopularPostsCapable {
    suspend fun getPopularPosts(period: PopularPeriod = PopularPeriod.DAY, page: Int = 1, limit: Int = 30): ArtworkPage
}

/** 可选能力面：标签自动补全。 */
interface TagAutocompleteCapable {
    suspend fun autocompleteTags(prefix: String, limit: Int = 15): List<TagSuggestion>
}

/** 可选能力面：Pool / 图集连载池。 */
interface PoolCapable {
    suspend fun listPools(query: String = "", page: Int = 1): List<ArtworkPool>
    suspend fun getPoolPosts(poolId: String, page: Int = 1): ArtworkPage
}

/** 可选能力面：Parent/Child 差分关联作品。 */
interface PostRelationsCapable {
    suspend fun getRelatedPosts(nativeId: String): List<UnifiedArtwork>
}

/** 可选能力面：Danbooru 翻译便签（Notes）叠层。 */
interface TranslationNotesCapable {
    suspend fun getTranslationNotes(nativeId: String): List<ArtworkTranslationNote>
}

/**
 * 从 Booru 作品的 `sourceUrl` 提取 Pixiv 作品 ID，用于详情页一键跳转原生 Pixiv 作品页。
 */
object PixivSourceLinkParser {
    private val artworksRegex = Regex("""pixiv\.net/(?:[a-z]{2}/)?artworks/(\d+)""", RegexOption.IGNORE_CASE)
    private val legacyIllustRegex = Regex("""pixiv\.net/member_illust\.php\?[^#\s]*illust_id=(\d+)""", RegexOption.IGNORE_CASE)
    private val pximgRegex = Regex("""i\.pximg\.net/[^#\s]*/(\d+)_p\d+""", RegexOption.IGNORE_CASE)

    fun extractIllustId(sourceUrl: String?): Long? {
        val raw = sourceUrl?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val match = artworksRegex.find(raw)
            ?: legacyIllustRegex.find(raw)
            ?: pximgRegex.find(raw)
        return match?.groupValues?.getOrNull(1)?.toLongOrNull()
    }
}

fun UnifiedArtwork.extractPixivIllustId(): Long? =
    key.pixivIdOrNull() ?: PixivSourceLinkParser.extractIllustId(sourceUrl)

/**
 * Pixiv 现有 DTO 到 `UnifiedArtwork` 的零侵入薄映射，不修改任何 Pixiv 业务逻辑。
 */
fun IllustSummaryDto.toUnifiedArtwork(): UnifiedArtwork {
    val normalizedTags = if (tagDetails.isNotEmpty()) {
        tagDetails.map { NormalizedTag(name = it.name, translatedName = it.translatedName, category = TagCategory.GENERAL) }
    } else {
        tags.map { NormalizedTag(name = it, category = TagCategory.GENERAL) }
    }
    val variants = buildList {
        if (previewUrl.isNotBlank()) {
            add(MediaVariant(role = MediaVariantRole.PREVIEW, url = previewUrl, width = width, height = height))
        }
        pageUrls.firstOrNull()?.takeIf { it.isNotBlank() }?.let { firstOriginal ->
            add(MediaVariant(role = MediaVariantRole.ORIGINAL, url = firstOriginal, width = width, height = height))
        }
    }
    return UnifiedArtwork(
        key = MediaKey.pixiv(id),
        title = title,
        authors = listOf(ArtworkAuthorRef(id = authorId.toString(), name = authorName, avatarUrl = authorAvatarUrl)),
        mediaAssets = variants,
        tags = normalizedTags,
        rating = if (isR18) ContentRating.EXPLICIT else ContentRating.GENERAL,
        score = totalBookmarks,
        favoriteCount = totalBookmarks,
        sourceUrl = "https://www.pixiv.net/artworks/$id",
        pageCount = pageCount,
        createdAt = createDate,
        extMetadata = buildMap {
            put("type", type)
            put("isAi", isAi.toString())
            put("totalViews", totalViews.toString())
            seriesId?.let { put("seriesId", it.toString()) }
        }
    )
}
