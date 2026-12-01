package org.ptilo.infrastructure.booru

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.ArtworkSource
import org.ptilo.core.domain.source.ArtworkSourceDescriptor
import org.ptilo.core.domain.source.ArtworkSourceKind
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.PopularPeriod
import org.ptilo.core.domain.source.PopularPostsCapable
import org.ptilo.core.domain.source.PostRelationsCapable
import org.ptilo.core.domain.source.SourceCapability
import org.ptilo.core.domain.source.TagAutocompleteCapable
import org.ptilo.core.domain.source.TagSuggestion

/**
 * Moebooru 协议引擎（适用于 Yande.re / Konachan 等 Moebooru 派生站点）。
 */
class MoebooruSource(
    private val site: BooruSiteConfig,
    private val client: OkHttpClient,
    private val rateLimiter: SiteRateLimiter = SiteRateLimiter(site.effectiveMinRequestIntervalMs())
) : ArtworkSource, PopularPostsCapable, PostRelationsCapable, TagAutocompleteCapable {

    private val baseUrl = site.normalizedBaseUrl()

    override val descriptor: ArtworkSourceDescriptor = ArtworkSourceDescriptor(
        sourceId = site.id,
        displayName = site.displayName,
        kind = ArtworkSourceKind.BOORU_BUILTIN,
        engineType = BooruEngineType.MOEBOORU,
        baseUrl = baseUrl,
        capabilities = setOf(
            SourceCapability.SEARCH,
            SourceCapability.DETAIL,
            SourceCapability.POPULAR,
            SourceCapability.POST_RELATIONS,
            SourceCapability.TAG_AUTOCOMPLETE
        )
    )

    override suspend fun search(query: ArtworkQuery): ArtworkPage {
        val pageNum = query.cursor?.toIntOrNull() ?: query.page.coerceAtLeast(1)
        val urlBuilder = "$baseUrl/post.json".toHttpUrl().newBuilder()
            .addQueryParameter("limit", query.limit.coerceIn(1, 100).toString())
            .addQueryParameter("page", pageNum.toString())
        val tagQuery = query.effectiveTagString()
        if (tagQuery.isNotEmpty()) {
            urlBuilder.addQueryParameter("tags", tagQuery)
        }
        appendAuthParams(urlBuilder)
        val body = client.executeBooruGet(site, urlBuilder.build().toString(), rateLimiter)
        val array = BooruJson.instance.parseToJsonElement(body) as? JsonArray ?: return ArtworkPage(site.id, emptyList())
        val items = array.mapNotNull { it.asJsonObjectOrNull()?.let(::parsePost) }
        val nextCursor = if (items.size >= query.limit.coerceAtLeast(1)) (pageNum + 1).toString() else null
        return ArtworkPage(sourceId = site.id, items = items, nextCursor = nextCursor, hasMore = nextCursor != null)
    }

    override suspend fun getPopularPosts(period: PopularPeriod, page: Int, limit: Int): ArtworkPage {
        val periodParam = when (period) {
            PopularPeriod.DAY -> "1d"
            PopularPeriod.WEEK -> "1w"
            PopularPeriod.MONTH -> "1m"
        }
        val urlBuilder = "$baseUrl/post/popular_recent.json".toHttpUrl().newBuilder()
            .addQueryParameter("period", periodParam)
        appendAuthParams(urlBuilder)
        val body = client.executeBooruGet(site, urlBuilder.build().toString(), rateLimiter)
        val array = BooruJson.instance.parseToJsonElement(body) as? JsonArray ?: return ArtworkPage(site.id, emptyList())
        val items = array.mapNotNull { it.asJsonObjectOrNull()?.let(::parsePost) }.take(limit.coerceIn(1, 100))
        return ArtworkPage(sourceId = site.id, items = items, nextCursor = null, hasMore = false)
    }

    override suspend fun getRelatedPosts(nativeId: String): List<UnifiedArtwork> {
        val detail = getDetail(nativeId) ?: return emptyList()
        val rootId = detail.parentId ?: detail.key.nativeId
        return search(ArtworkQuery(tags = listOf("parent:$rootId"), limit = 20)).items
            .filterNot { it.key.nativeId == detail.key.nativeId }
    }

    override suspend fun getDetail(nativeId: String): UnifiedArtwork? =
        search(ArtworkQuery(tags = listOf("id:${nativeId.trim()}"), limit = 1)).items.firstOrNull()

    override suspend fun autocompleteTags(prefix: String, limit: Int): List<TagSuggestion> {
        val clean = prefix.trim()
        if (clean.isEmpty()) return emptyList()
        val urlBuilder = "$baseUrl/tag.json".toHttpUrl().newBuilder()
            .addQueryParameter("name", clean)
            .addQueryParameter("order", "count")
            .addQueryParameter("limit", limit.coerceIn(1, 30).toString())
        appendAuthParams(urlBuilder)
        val body = client.executeBooruGet(site, urlBuilder.build().toString(), rateLimiter)
        val array = BooruJson.instance.parseToJsonElement(body) as? JsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            val obj = el.asJsonObjectOrNull() ?: return@mapNotNull null
            val name = obj.str("name")
            if (name.isEmpty()) return@mapNotNull null
            TagSuggestion(
                name = name,
                category = mapMoebooruType(obj.intVal("type", 0)),
                postCount = obj.intVal("count", 0)
            )
        }
    }

    override fun resolveMediaHeaders(url: String): Map<String, String> =
        buildBooruMediaHeaders(site)

    private fun appendAuthParams(builder: okhttp3.HttpUrl.Builder) {
        val login = site.username.trim()
        val hash = site.passwordHash.trim().ifEmpty { site.apiKey.trim() }
        if (login.isNotEmpty() && hash.isNotEmpty()) {
            builder.addQueryParameter("login", login)
            builder.addQueryParameter("password_hash", hash)
        }
    }

    private fun parsePost(obj: JsonObject): UnifiedArtwork? {
        val id = obj.longOrNull("id")?.toString() ?: obj.strOrNull("id") ?: return null
        val width = obj.intVal("width", 0)
        val height = obj.intVal("height", 0)
        val md5 = obj.str("md5")
        val rawFileUrl = obj.strOrNull("file_url")
        val mime = org.ptilo.core.domain.source.ArtworkMediaFilterSupport.inferMimeFromUrlOrExt(rawFileUrl ?: obj.strOrNull("sample_url"))
        val variants = buildList {
            normalizeMediaUrl(baseUrl, obj.strOrNull("preview_url")).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.PREVIEW, it, obj.intVal("preview_width", width), obj.intVal("preview_height", height), mime, md5 = md5))
            }
            normalizeMediaUrl(baseUrl, obj.strOrNull("sample_url")).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.SAMPLE, it, obj.intVal("sample_width", width), obj.intVal("sample_height", height), mime, md5 = md5))
            }
            normalizeMediaUrl(baseUrl, rawFileUrl).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.ORIGINAL, it, width, height, mime, md5 = md5, fileSizeBytes = obj.longOrNull("file_size") ?: 0L))
            }
        }
        if (variants.isEmpty()) return null

        val tags = obj.str("tags")
            .split(' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { NormalizedTag(name = it, category = TagCategory.GENERAL) }

        return UnifiedArtwork(
            key = MediaKey(site.id, id),
            mediaAssets = variants,
            tags = tags,
            rating = ContentRating.fromBooruCode(obj.strOrNull("rating")),
            score = obj.intVal("score", 0),
            sourceUrl = obj.strOrNull("source"),
            parentId = obj.longOrNull("parent_id")?.toString(),
            hasChildren = obj.boolVal("has_children", false),
            createdAt = obj.longOrNull("created_at")?.toString() ?: obj.str("created_at"),
            extMetadata = if (md5.isNotEmpty()) mapOf("md5" to md5) else emptyMap()
        )
    }

    private fun mapMoebooruType(type: Int): TagCategory = when (type) {
        1 -> TagCategory.ARTIST
        3 -> TagCategory.COPYRIGHT
        4 -> TagCategory.CHARACTER
        5 -> TagCategory.META
        else -> TagCategory.GENERAL
    }
}
