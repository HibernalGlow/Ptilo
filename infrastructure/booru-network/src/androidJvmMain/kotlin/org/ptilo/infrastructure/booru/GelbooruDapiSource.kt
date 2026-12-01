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
import org.ptilo.core.domain.source.SourceCapability
import org.ptilo.core.domain.source.TagAutocompleteCapable
import org.ptilo.core.domain.source.TagSuggestion

/**
 * Gelbooru DAPI 协议引擎（适用于 Gelbooru / Safebooru.org 等 DAPI JSON 站点）。
 * - 兼容 `{ "post": [...] }` 与顶层裸数组两种 JSON 形态；
 * - 当上游返回 HTTP 401 时抛出 `BooruAuthRequiredException`，引导填写 `api_key` 与 `user_id`。
 */
class GelbooruDapiSource(
    private val site: BooruSiteConfig,
    private val client: OkHttpClient,
    private val rateLimiter: SiteRateLimiter = SiteRateLimiter(site.effectiveMinRequestIntervalMs())
) : ArtworkSource, TagAutocompleteCapable {

    private val baseUrl = site.normalizedBaseUrl()

    override val descriptor: ArtworkSourceDescriptor = ArtworkSourceDescriptor(
        sourceId = site.id,
        displayName = site.displayName,
        kind = ArtworkSourceKind.BOORU_BUILTIN,
        engineType = BooruEngineType.GELBOORU_DAPI,
        baseUrl = baseUrl,
        capabilities = setOf(
            SourceCapability.SEARCH,
            SourceCapability.DETAIL,
            SourceCapability.TAG_AUTOCOMPLETE
        )
    )

    override suspend fun search(query: ArtworkQuery): ArtworkPage {
        val pid = query.cursor?.toIntOrNull() ?: (query.page - 1).coerceAtLeast(0)
        val urlBuilder = "$baseUrl/index.php".toHttpUrl().newBuilder()
            .addQueryParameter("page", "dapi")
            .addQueryParameter("s", "post")
            .addQueryParameter("q", "index")
            .addQueryParameter("json", "1")
            .addQueryParameter("limit", query.limit.coerceIn(1, 100).toString())
            .addQueryParameter("pid", pid.toString())
        val tagQuery = query.effectiveTagString()
        if (tagQuery.isNotEmpty()) {
            urlBuilder.addQueryParameter("tags", tagQuery)
        }
        appendAuthParams(urlBuilder)

        val body = client.executeBooruGet(site, urlBuilder.build().toString(), rateLimiter)
        val array = extractPostsArray(body) ?: return ArtworkPage(site.id, emptyList())
        val items = array.mapNotNull { it.asJsonObjectOrNull()?.let(::parsePost) }
        val nextCursor = if (items.size >= query.limit.coerceAtLeast(1)) (pid + 1).toString() else null
        return ArtworkPage(sourceId = site.id, items = items, nextCursor = nextCursor, hasMore = nextCursor != null)
    }

    override suspend fun getDetail(nativeId: String): UnifiedArtwork? {
        val urlBuilder = "$baseUrl/index.php".toHttpUrl().newBuilder()
            .addQueryParameter("page", "dapi")
            .addQueryParameter("s", "post")
            .addQueryParameter("q", "index")
            .addQueryParameter("json", "1")
            .addQueryParameter("id", nativeId.trim())
        appendAuthParams(urlBuilder)
        val body = client.executeBooruGet(site, urlBuilder.build().toString(), rateLimiter)
        val array = extractPostsArray(body) ?: return null
        return array.firstOrNull()?.asJsonObjectOrNull()?.let(::parsePost)
    }

    override suspend fun autocompleteTags(prefix: String, limit: Int): List<TagSuggestion> {
        val clean = prefix.trim()
        if (clean.isEmpty()) return emptyList()
        val urlBuilder = "$baseUrl/index.php".toHttpUrl().newBuilder()
            .addQueryParameter("page", "dapi")
            .addQueryParameter("s", "tag")
            .addQueryParameter("q", "index")
            .addQueryParameter("json", "1")
            .addQueryParameter("name_pattern", "$clean%")
            .addQueryParameter("orderby", "count")
            .addQueryParameter("limit", limit.coerceIn(1, 30).toString())
        appendAuthParams(urlBuilder)
        val body = client.executeBooruGet(site, urlBuilder.build().toString(), rateLimiter)
        if (body.isBlank()) return emptyList()
        val root = BooruJson.instance.parseToJsonElement(body)
        val array = (root as? JsonArray) ?: (root as? JsonObject)?.get("tag") as? JsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            val obj = el.asJsonObjectOrNull() ?: return@mapNotNull null
            val name = obj.str("name")
            if (name.isEmpty()) return@mapNotNull null
            TagSuggestion(
                name = name,
                category = mapGelbooruType(obj.intVal("type", 0)),
                postCount = obj.intVal("count", 0)
            )
        }
    }

    override fun resolveMediaHeaders(url: String): Map<String, String> =
        buildBooruMediaHeaders(site)

    private fun appendAuthParams(builder: okhttp3.HttpUrl.Builder) {
        if (site.apiKey.isNotBlank() && site.userId.isNotBlank()) {
            builder.addQueryParameter("api_key", site.apiKey.trim())
            builder.addQueryParameter("user_id", site.userId.trim())
        }
    }

    private fun extractPostsArray(body: String): JsonArray? {
        if (body.isBlank()) return null
        val root = BooruJson.instance.parseToJsonElement(body)
        return when (root) {
            is JsonArray -> root
            is JsonObject -> root["post"] as? JsonArray
            else -> null
        }
    }

    private fun parsePost(obj: JsonObject): UnifiedArtwork? {
        val id = obj.longOrNull("id")?.toString() ?: obj.strOrNull("id") ?: return null
        val width = obj.intVal("width", 0)
        val height = obj.intVal("height", 0)
        val md5 = obj.str("md5").ifEmpty { obj.str("hash") }
        val directory = obj.str("directory")
        val imageFile = obj.str("image")

        val rawOriginal = obj.strOrNull("file_url")
            ?: if (directory.isNotEmpty() && imageFile.isNotEmpty()) "$baseUrl/images/$directory/$imageFile" else null
        val rawSample = obj.strOrNull("sample_url")
        val rawPreview = obj.strOrNull("preview_url")
            ?: if (directory.isNotEmpty() && imageFile.isNotEmpty()) "$baseUrl/thumbnails/$directory/thumbnail_$imageFile" else null

        val mime = org.ptilo.core.domain.source.ArtworkMediaFilterSupport.inferMimeFromUrlOrExt(rawOriginal ?: rawSample ?: rawPreview)
        val variants = buildList {
            normalizeMediaUrl(baseUrl, rawPreview).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.PREVIEW, it, width, height, mime, md5 = md5))
            }
            normalizeMediaUrl(baseUrl, rawSample).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.SAMPLE, it, width, height, mime, md5 = md5))
            }
            normalizeMediaUrl(baseUrl, rawOriginal).takeIf { it.isNotEmpty() }?.let {
                add(MediaVariant(MediaVariantRole.ORIGINAL, it, width, height, mime, md5 = md5))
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
            parentId = obj.longOrNull("parent_id")?.takeIf { it > 0L }?.toString(),
            hasChildren = obj.str("has_children").equals("true", ignoreCase = true) || obj.boolVal("has_children", false),
            createdAt = obj.str("created_at"),
            extMetadata = if (md5.isNotEmpty()) mapOf("md5" to md5) else emptyMap()
        )
    }

    private fun mapGelbooruType(type: Int): TagCategory = when (type) {
        1 -> TagCategory.ARTIST
        3 -> TagCategory.COPYRIGHT
        4 -> TagCategory.CHARACTER
        5 -> TagCategory.META
        else -> TagCategory.GENERAL
    }
}
