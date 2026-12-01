package org.ptilo.infrastructure.booru

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.ptilo.core.contracts.ArtworkAuthorRef
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.ArtworkPool
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.ArtworkSource
import org.ptilo.core.domain.source.ArtworkSourceDescriptor
import org.ptilo.core.domain.source.ArtworkSourceKind
import org.ptilo.core.domain.source.ArtworkTranslationNote
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.PoolCapable
import org.ptilo.core.domain.source.PopularPeriod
import org.ptilo.core.domain.source.PopularPostsCapable
import org.ptilo.core.domain.source.PostRelationsCapable
import org.ptilo.core.domain.source.SourceCapability
import org.ptilo.core.domain.source.TagAutocompleteCapable
import org.ptilo.core.domain.source.TagSuggestion
import org.ptilo.core.domain.source.TranslationNotesCapable

/**
 * Danbooru v2 协议引擎（适用于 Danbooru / Safebooru.donmai / AIBooru 及兼容站点）。
 */
class DanbooruV2Source(
    private val site: BooruSiteConfig,
    private val client: OkHttpClient,
    private val rateLimiter: SiteRateLimiter = SiteRateLimiter(site.effectiveMinRequestIntervalMs()),
    private val popularRateLimiter: SiteRateLimiter = if (site.minRequestIntervalMs <= 0L) {
        rateLimiter
    } else {
        SiteRateLimiter(maxOf(site.effectiveMinRequestIntervalMs(), 1500L))
    }
) : ArtworkSource, PopularPostsCapable, PostRelationsCapable, TagAutocompleteCapable, PoolCapable, TranslationNotesCapable {

    private val baseUrl = site.normalizedBaseUrl()
    private val popularCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, ArtworkPage>>()

    override val descriptor: ArtworkSourceDescriptor = ArtworkSourceDescriptor(
        sourceId = site.id,
        displayName = site.displayName,
        kind = ArtworkSourceKind.BOORU_BUILTIN,
        engineType = BooruEngineType.DANBOORU_V2,
        baseUrl = baseUrl,
        capabilities = setOf(
            SourceCapability.SEARCH,
            SourceCapability.DETAIL,
            SourceCapability.POPULAR,
            SourceCapability.POST_RELATIONS,
            SourceCapability.TAG_AUTOCOMPLETE,
            SourceCapability.POOLS,
            SourceCapability.TRANSLATION_NOTES
        )
    )

    override suspend fun search(query: ArtworkQuery): ArtworkPage {
        val urlBuilder = "$baseUrl/posts.json".toHttpUrl().newBuilder()
            .addQueryParameter("limit", query.limit.coerceIn(1, 200).toString())
        val tagQuery = query.effectiveTagString()
        if (tagQuery.isNotEmpty()) {
            urlBuilder.addQueryParameter("tags", tagQuery)
        }
        if (!query.cursor.isNullOrBlank()) {
            urlBuilder.addQueryParameter("page", query.cursor)
        } else if (query.page > 1) {
            urlBuilder.addQueryParameter("page", query.page.toString())
        }

        val url = urlBuilder.build().toString()
        val body = client.executeBooruGet(site, url, rateLimiter, useBasicAuth = true)
        val array = parseBooruJsonArray(site, url, body)
        val items = array.mapNotNull { it.asJsonObjectOrNull()?.let(::parsePost) }
        val minId = items.mapNotNull { it.key.nativeId.toLongOrNull() }.minOrNull()
        val nextCursor = if (items.isNotEmpty() && minId != null) "b$minId" else null
        return ArtworkPage(sourceId = site.id, items = items, nextCursor = nextCursor, hasMore = nextCursor != null)
    }

    override suspend fun getPopularPosts(period: PopularPeriod, page: Int, limit: Int): ArtworkPage =
        getPopularPosts(period = period, page = page, limit = limit, date = null)

    suspend fun getPopularPosts(
        period: PopularPeriod,
        page: Int = 1,
        limit: Int = 30,
        date: String? = null
    ): ArtworkPage {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 200)
        val scale = when (period) {
            PopularPeriod.DAY -> "day"
            PopularPeriod.WEEK -> "week"
            PopularPeriod.MONTH -> "month"
        }
        val cleanDate = date?.trim()?.takeIf { it.isNotEmpty() }
        val cacheKey = "$scale|$safePage|$safeLimit|${cleanDate.orEmpty()}"
        val now = System.currentTimeMillis()
        popularCache[cacheKey]?.let { (cachedAt, cachedPage) ->
            if (now - cachedAt < POPULAR_CACHE_TTL_MS) return cachedPage
        }
        val urlBuilder = "$baseUrl/explore/posts/popular.json".toHttpUrl().newBuilder()
            .addQueryParameter("scale", scale)
            .addQueryParameter("page", safePage.toString())
            .addQueryParameter("limit", safeLimit.toString())
        if (cleanDate != null) {
            urlBuilder.addQueryParameter("date", cleanDate)
        }
        val url = urlBuilder.build().toString()
        val body = client.executeBooruGet(site, url, popularRateLimiter, useBasicAuth = true)
        val array = parseBooruJsonArray(site, url, body)
        val items = array.mapNotNull { it.asJsonObjectOrNull()?.let(::parsePost) }.take(safeLimit)
        val nextCursor = if (items.size >= safeLimit) (safePage + 1).toString() else null
        val pageResult = ArtworkPage(sourceId = site.id, items = items, nextCursor = nextCursor, hasMore = nextCursor != null)
        popularCache[cacheKey] = now to pageResult
        return pageResult
    }

    companion object {
        private const val POPULAR_CACHE_TTL_MS = 15L * 60_000L
    }

    override suspend fun getRelatedPosts(nativeId: String): List<UnifiedArtwork> {
        val detail = getDetail(nativeId) ?: return emptyList()
        val rootId = detail.parentId ?: detail.key.nativeId
        return search(ArtworkQuery(tags = listOf("parent:$rootId"), limit = 20)).items
            .filterNot { it.key.nativeId == detail.key.nativeId }
    }

    override suspend fun getDetail(nativeId: String): UnifiedArtwork? {
        val url = "$baseUrl/posts/${nativeId.trim()}.json"
        val body = client.executeBooruGet(site, url, rateLimiter, useBasicAuth = true)
        val obj = BooruJson.instance.parseToJsonElement(body).asJsonObjectOrNull() ?: return null
        return parsePost(obj)
    }

    override suspend fun autocompleteTags(prefix: String, limit: Int): List<TagSuggestion> {
        val clean = prefix.trim()
        if (clean.isEmpty()) return emptyList()
        val url = "$baseUrl/autocomplete.json".toHttpUrl().newBuilder()
            .addQueryParameter("search[query]", clean)
            .addQueryParameter("search[type]", "tag_query")
            .addQueryParameter("limit", limit.coerceIn(1, 30).toString())
            .build()
            .toString()
        val body = client.executeBooruGet(site, url, rateLimiter, useBasicAuth = true)
        val array = BooruJson.instance.parseToJsonElement(body) as? JsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            val obj = el.asJsonObjectOrNull() ?: return@mapNotNull null
            val name = obj.str("value").ifEmpty { obj.str("label") }
            if (name.isEmpty()) return@mapNotNull null
            TagSuggestion(
                name = name,
                category = mapDanbooruCategory(obj.intVal("category", 0)),
                postCount = obj.intVal("post_count", 0)
            )
        }
    }

    override suspend fun listPools(query: String, page: Int): List<ArtworkPool> {
        val urlBuilder = "$baseUrl/pools.json".toHttpUrl().newBuilder()
            .addQueryParameter("page", page.coerceAtLeast(1).toString())
        if (query.isNotBlank()) {
            urlBuilder.addQueryParameter("search[name_matches]", "*${query.trim()}*")
        }
        val body = client.executeBooruGet(site, urlBuilder.build().toString(), rateLimiter, useBasicAuth = true)
        val array = BooruJson.instance.parseToJsonElement(body) as? JsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            val obj = el.asJsonObjectOrNull() ?: return@mapNotNull null
            val id = obj.str("id")
            if (id.isEmpty()) return@mapNotNull null
            ArtworkPool(
                id = id,
                name = obj.str("name").replace('_', ' '),
                description = obj.str("description"),
                postCount = obj.intVal("post_count", 0)
            )
        }
    }

    override suspend fun getPoolPosts(poolId: String, page: Int): ArtworkPage =
        search(ArtworkQuery(tags = listOf("pool:${poolId.trim()}"), page = page))

    override suspend fun getTranslationNotes(nativeId: String): List<ArtworkTranslationNote> {
        val url = "$baseUrl/notes.json".toHttpUrl().newBuilder()
            .addQueryParameter("search[post_id]", nativeId.trim())
            .build()
            .toString()
        val body = client.executeBooruGet(site, url, rateLimiter, useBasicAuth = true)
        val array = BooruJson.instance.parseToJsonElement(body) as? JsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            val obj = el.asJsonObjectOrNull() ?: return@mapNotNull null
            if (!obj.boolVal("is_active", true)) return@mapNotNull null
            ArtworkTranslationNote(
                id = obj.str("id"),
                x = obj.intVal("x", 0),
                y = obj.intVal("y", 0),
                width = obj.intVal("width", 0),
                height = obj.intVal("height", 0),
                body = obj.str("body")
            )
        }
    }

    override fun resolveMediaHeaders(url: String): Map<String, String> =
        buildBooruMediaHeaders(site)

    private fun parsePost(obj: JsonObject): UnifiedArtwork? {
        val id = obj.longOrNull("id")?.toString() ?: obj.strOrNull("id") ?: return null
        val width = obj.intVal("image_width", 0)
        val height = obj.intVal("image_height", 0)
        val md5 = obj.str("md5")
        val ext = obj.str("file_ext")
        val mime = org.ptilo.core.domain.source.ArtworkMediaFilterSupport.inferMimeFromUrlOrExt(
            url = obj.strOrNull("file_url"),
            ext = ext
        )

        val variants = buildList {
            normalizeMediaUrl(baseUrl, obj.strOrNull("preview_file_url")).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.PREVIEW, it, width, height, mime, md5))
            }
            normalizeMediaUrl(baseUrl, obj.strOrNull("large_file_url")).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.SAMPLE, it, width, height, mime, md5))
            }
            normalizeMediaUrl(baseUrl, obj.strOrNull("file_url")).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.ORIGINAL, it, width, height, mime, md5, obj.longOrNull("file_size") ?: 0L))
            }
        }
        if (variants.isEmpty()) return null

        val tags = buildList {
            appendSplitTags(obj.str("tag_string_artist"), TagCategory.ARTIST)
            appendSplitTags(obj.str("tag_string_copyright"), TagCategory.COPYRIGHT)
            appendSplitTags(obj.str("tag_string_character"), TagCategory.CHARACTER)
            appendSplitTags(obj.str("tag_string_general"), TagCategory.GENERAL)
            appendSplitTags(obj.str("tag_string_meta"), TagCategory.META)
            if (isEmpty()) {
                appendSplitTags(obj.str("tag_string"), TagCategory.GENERAL)
            }
        }

        val authors = tags.filter { it.category == TagCategory.ARTIST }.map { ArtworkAuthorRef(name = it.name) }
        return UnifiedArtwork(
            key = MediaKey(site.id, id),
            authors = authors,
            mediaAssets = variants,
            tags = tags,
            rating = ContentRating.fromBooruCode(obj.strOrNull("rating")),
            score = obj.intVal("score", 0),
            favoriteCount = obj.intVal("fav_count", 0),
            sourceUrl = obj.strOrNull("source"),
            parentId = obj.longOrNull("parent_id")?.toString(),
            hasChildren = obj.boolVal("has_children", false),
            createdAt = obj.str("created_at"),
            extMetadata = buildMap {
                if (md5.isNotEmpty()) put("md5", md5)
                if (ext.isNotEmpty()) put("ext", ext)
            }
        )
    }

    private fun MutableList<NormalizedTag>.appendSplitTags(raw: String, category: TagCategory) {
        if (raw.isBlank()) return
        raw.split(' ').forEach { token ->
            val clean = token.trim()
            if (clean.isNotEmpty()) add(NormalizedTag(name = clean, category = category))
        }
    }

    private fun mapDanbooruCategory(code: Int): TagCategory = when (code) {
        1 -> TagCategory.ARTIST
        3 -> TagCategory.COPYRIGHT
        4 -> TagCategory.CHARACTER
        5 -> TagCategory.META
        else -> TagCategory.GENERAL
    }
}
