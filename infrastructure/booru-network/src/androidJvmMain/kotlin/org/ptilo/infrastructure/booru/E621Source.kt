package org.ptilo.infrastructure.booru

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.ArtworkSource
import org.ptilo.core.domain.source.ArtworkSourceDescriptor
import org.ptilo.core.domain.source.ArtworkSourceKind
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.PopularPeriod
import org.ptilo.core.domain.source.PopularPostsCapable
import org.ptilo.core.domain.source.SourceCapability
import org.ptilo.core.domain.source.TagAutocompleteCapable
import org.ptilo.core.domain.source.TagSuggestion

/**
 * e621 / e926 REST JSON 协议引擎：
 * - 强制发送非浏览器自定义 User-Agent；
 * - 强制通过 [SiteRateLimiter] 保持 >= 1000ms 请求间隔，避免触发 503 限流。
 */
class E621Source(
    private val site: BooruSiteConfig,
    private val client: OkHttpClient,
    private val rateLimiter: SiteRateLimiter = SiteRateLimiter(site.effectiveMinRequestIntervalMs())
) : ArtworkSource, PopularPostsCapable, TagAutocompleteCapable {

    private val baseUrl = site.normalizedBaseUrl()

    override val descriptor: ArtworkSourceDescriptor = ArtworkSourceDescriptor(
        sourceId = site.id,
        displayName = site.displayName,
        kind = ArtworkSourceKind.BOORU_BUILTIN,
        engineType = BooruEngineType.E621,
        baseUrl = baseUrl,
        capabilities = setOf(
            SourceCapability.SEARCH,
            SourceCapability.DETAIL,
            SourceCapability.POPULAR,
            SourceCapability.TAG_AUTOCOMPLETE
        )
    )

    override suspend fun getPopularPosts(period: PopularPeriod, page: Int, limit: Int): ArtworkPage {
        val tagQuery = when (period) {
            PopularPeriod.DAY -> "order:hot"
            PopularPeriod.WEEK -> "date:week order:score"
            PopularPeriod.MONTH -> "date:month order:score"
        }
        return search(ArtworkQuery(rawQuery = tagQuery, page = page.coerceAtLeast(1), limit = limit.coerceIn(1, 320)))
    }

    override suspend fun search(query: ArtworkQuery): ArtworkPage {
        val urlBuilder = "$baseUrl/posts.json".toHttpUrl().newBuilder()
            .addQueryParameter("limit", query.limit.coerceIn(1, 320).toString())
        val tagQuery = query.effectiveTagString()
        if (tagQuery.isNotEmpty()) {
            urlBuilder.addQueryParameter("tags", tagQuery)
        }
        if (!query.cursor.isNullOrBlank()) {
            urlBuilder.addQueryParameter("page", query.cursor)
        } else if (query.page > 1) {
            urlBuilder.addQueryParameter("page", query.page.toString())
        }

        val body = client.executeBooruGet(site, urlBuilder.build().toString(), rateLimiter, useBasicAuth = true)
        val root = BooruJson.instance.parseToJsonElement(body).asJsonObjectOrNull() ?: return ArtworkPage(site.id, emptyList())
        val array = root["posts"] as? JsonArray ?: return ArtworkPage(site.id, emptyList())
        val items = array.mapNotNull { it.asJsonObjectOrNull()?.let(::parsePost) }
        val minId = items.mapNotNull { it.key.nativeId.toLongOrNull() }.minOrNull()
        val nextCursor = if (items.isNotEmpty() && minId != null) "b$minId" else null
        return ArtworkPage(sourceId = site.id, items = items, nextCursor = nextCursor, hasMore = nextCursor != null)
    }

    override suspend fun getDetail(nativeId: String): UnifiedArtwork? {
        val url = "$baseUrl/posts/${nativeId.trim()}.json"
        val body = client.executeBooruGet(site, url, rateLimiter, useBasicAuth = true)
        val root = BooruJson.instance.parseToJsonElement(body).asJsonObjectOrNull() ?: return null
        val post = root["post"]?.asJsonObjectOrNull() ?: root
        return parsePost(post)
    }

    override suspend fun autocompleteTags(prefix: String, limit: Int): List<TagSuggestion> {
        val clean = prefix.trim()
        if (clean.length < 3) return emptyList()
        val url = "$baseUrl/tags/autocomplete.json".toHttpUrl().newBuilder()
            .addQueryParameter("search[name_matches]", clean)
            .build()
            .toString()
        val body = client.executeBooruGet(site, url, rateLimiter, useBasicAuth = true)
        val array = BooruJson.instance.parseToJsonElement(body) as? JsonArray ?: return emptyList()
        return array.take(limit.coerceIn(1, 30)).mapNotNull { el ->
            val obj = el.asJsonObjectOrNull() ?: return@mapNotNull null
            val name = obj.str("name")
            if (name.isEmpty()) return@mapNotNull null
            TagSuggestion(
                name = name,
                category = mapCategory(obj.intVal("category", 0)),
                postCount = obj.intVal("post_count", 0)
            )
        }
    }

    override fun resolveMediaHeaders(url: String): Map<String, String> =
        buildBooruMediaHeaders(site)

    private fun parsePost(obj: JsonObject): UnifiedArtwork? {
        val id = obj.longOrNull("id")?.toString() ?: obj.strOrNull("id") ?: return null
        val fileObj = obj["file"]?.asJsonObjectOrNull()
        val previewObj = obj["preview"]?.asJsonObjectOrNull()
        val sampleObj = obj["sample"]?.asJsonObjectOrNull()
        val scoreObj = obj["score"]?.asJsonObjectOrNull()
        val relObj = obj["relationships"]?.asJsonObjectOrNull()
        val tagsObj = obj["tags"]?.asJsonObjectOrNull()

        val md5 = fileObj?.str("md5").orEmpty()
        val ext = fileObj?.str("ext").orEmpty()
        val mime = when (ext.lowercase()) {
            "webm" -> "video/webm"
            "mp4" -> "video/mp4"
            "" -> ""
            else -> "image/$ext"
        }

        val variants = buildList {
            normalizeMediaUrl(baseUrl, previewObj?.strOrNull("url")).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.PREVIEW, it, previewObj?.intVal("width", 0) ?: 0, previewObj?.intVal("height", 0) ?: 0, mime, md5))
            }
            normalizeMediaUrl(baseUrl, sampleObj?.strOrNull("url")).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.SAMPLE, it, sampleObj?.intVal("width", 0) ?: 0, sampleObj?.intVal("height", 0) ?: 0, mime, md5))
            }
            normalizeMediaUrl(baseUrl, fileObj?.strOrNull("url")).takeIf { it.isNotEmpty() }?.let {
                add(
                    MediaVariant(
                        role = MediaVariantRole.ORIGINAL,
                        url = it,
                        width = fileObj?.intVal("width", 0) ?: 0,
                        height = fileObj?.intVal("height", 0) ?: 0,
                        mimeType = mime,
                        md5 = md5,
                        fileSizeBytes = fileObj?.longOrNull("size") ?: 0L
                    )
                )
            }
        }
        if (variants.isEmpty()) return null

        val tags = buildList {
            appendArrayTags(tagsObj, "artist", TagCategory.ARTIST)
            appendArrayTags(tagsObj, "copyright", TagCategory.COPYRIGHT)
            appendArrayTags(tagsObj, "character", TagCategory.CHARACTER)
            appendArrayTags(tagsObj, "species", TagCategory.SPECIES)
            appendArrayTags(tagsObj, "general", TagCategory.GENERAL)
            appendArrayTags(tagsObj, "meta", TagCategory.META)
        }

        val sources = (obj["sources"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .orEmpty()
        val firstSource = sources.firstOrNull { it.contains("pixiv", ignoreCase = true) } ?: sources.firstOrNull()

        return UnifiedArtwork(
            key = MediaKey(site.id, id),
            authors = tags.filter { it.category == TagCategory.ARTIST }.map { ArtworkAuthorRef(name = it.name) },
            mediaAssets = variants,
            tags = tags,
            rating = ContentRating.fromBooruCode(obj.strOrNull("rating")),
            score = scoreObj?.intVal("total", 0) ?: obj.intVal("score", 0),
            favoriteCount = obj.intVal("fav_count", 0),
            sourceUrl = firstSource,
            parentId = relObj?.longOrNull("parent_id")?.toString(),
            hasChildren = relObj?.boolVal("has_children", false) ?: false,
            createdAt = obj.str("created_at"),
            extMetadata = buildMap {
                if (md5.isNotEmpty()) put("md5", md5)
                if (ext.isNotEmpty()) put("ext", ext)
            }
        )
    }

    private fun MutableList<NormalizedTag>.appendArrayTags(
        tagsObj: JsonObject?,
        field: String,
        category: TagCategory
    ) {
        val array = tagsObj?.get(field) as? JsonArray ?: return
        array.forEach { el ->
            val name = (el as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (name.isNotEmpty()) add(NormalizedTag(name = name, category = category))
        }
    }

    private fun mapCategory(code: Int): TagCategory = when (code) {
        1 -> TagCategory.ARTIST
        3 -> TagCategory.COPYRIGHT
        4 -> TagCategory.CHARACTER
        5 -> TagCategory.SPECIES
        7 -> TagCategory.META
        else -> TagCategory.GENERAL
    }
}
