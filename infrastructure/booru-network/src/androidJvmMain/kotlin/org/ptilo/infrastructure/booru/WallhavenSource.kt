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
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.ArtworkSource
import org.ptilo.core.domain.source.ArtworkSourceDescriptor
import org.ptilo.core.domain.source.ArtworkSourceKind
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.PopularPeriod
import org.ptilo.core.domain.source.PopularPostsCapable
import org.ptilo.core.domain.source.SourceCapability

/**
 * Wallhaven v1 REST JSON 引擎（对齐 BooruFlow Wallhaven 图源支持）。
 */
class WallhavenSource(
    private val site: BooruSiteConfig,
    private val client: OkHttpClient,
    private val rateLimiter: SiteRateLimiter = SiteRateLimiter(site.effectiveMinRequestIntervalMs())
) : ArtworkSource, PopularPostsCapable {

    private val baseUrl = site.normalizedBaseUrl()

    override val descriptor: ArtworkSourceDescriptor = ArtworkSourceDescriptor(
        sourceId = site.id,
        displayName = site.displayName,
        kind = ArtworkSourceKind.BOORU_BUILTIN,
        engineType = BooruEngineType.WALLHAVEN,
        baseUrl = baseUrl,
        capabilities = setOf(
            SourceCapability.SEARCH,
            SourceCapability.DETAIL,
            SourceCapability.POPULAR
        )
    )

    override suspend fun search(query: ArtworkQuery): ArtworkPage {
        val pageNum = query.cursor?.toIntOrNull() ?: query.page.coerceAtLeast(1)
        val urlBuilder = "$baseUrl/api/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("page", pageNum.toString())
            .addQueryParameter("purity", purityMask(query.maxRating ?: site.maxRating, site.apiKey.isNotBlank()))
        val q = query.effectiveTagString()
        if (q.isNotEmpty()) {
            urlBuilder.addQueryParameter("q", q)
        }
        if (site.apiKey.isNotBlank()) {
            urlBuilder.addQueryParameter("apikey", site.apiKey.trim())
        }
        return fetchPage(urlBuilder.build().toString(), pageNum)
    }

    override suspend fun getPopularPosts(period: PopularPeriod, page: Int, limit: Int): ArtworkPage {
        val pageNum = page.coerceAtLeast(1)
        val topRange = when (period) {
            PopularPeriod.DAY -> "1d"
            PopularPeriod.WEEK -> "1w"
            PopularPeriod.MONTH -> "1M"
        }
        val urlBuilder = "$baseUrl/api/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("sorting", "toplist")
            .addQueryParameter("topRange", topRange)
            .addQueryParameter("page", pageNum.toString())
            .addQueryParameter("purity", purityMask(site.maxRating, site.apiKey.isNotBlank()))
        if (site.apiKey.isNotBlank()) {
            urlBuilder.addQueryParameter("apikey", site.apiKey.trim())
        }
        return fetchPage(urlBuilder.build().toString(), pageNum)
    }

    override suspend fun getDetail(nativeId: String): UnifiedArtwork? {
        val urlBuilder = "$baseUrl/api/v1/w/${nativeId.trim()}".toHttpUrl().newBuilder()
        if (site.apiKey.isNotBlank()) {
            urlBuilder.addQueryParameter("apikey", site.apiKey.trim())
        }
        val body = client.executeBooruGet(site, urlBuilder.build().toString(), rateLimiter)
        val root = BooruJson.instance.parseToJsonElement(body).asJsonObjectOrNull() ?: return null
        val data = root["data"]?.asJsonObjectOrNull() ?: root
        return parseWallpaper(data)
    }

    override fun resolveMediaHeaders(url: String): Map<String, String> =
        mapOf("User-Agent" to site.effectiveUserAgent(), "Referer" to "$baseUrl/")

    private suspend fun fetchPage(url: String, pageNum: Int): ArtworkPage {
        val body = client.executeBooruGet(site, url, rateLimiter)
        val root = BooruJson.instance.parseToJsonElement(body).asJsonObjectOrNull()
            ?: return ArtworkPage(site.id, emptyList())
        val data = root["data"] as? JsonArray ?: return ArtworkPage(site.id, emptyList())
        val items = data.mapNotNull { it.asJsonObjectOrNull()?.let(::parseWallpaper) }
        val lastPage = root["meta"]?.asJsonObjectOrNull()?.intVal("last_page", pageNum) ?: pageNum
        val nextCursor = if (pageNum < lastPage && items.isNotEmpty()) (pageNum + 1).toString() else null
        return ArtworkPage(sourceId = site.id, items = items, nextCursor = nextCursor, hasMore = nextCursor != null)
    }

    private fun parseWallpaper(obj: JsonObject): UnifiedArtwork? {
        val id = obj.strOrNull("id") ?: return null
        val width = obj.intVal("dimension_x", 0)
        val height = obj.intVal("dimension_y", 0)
        val mime = obj.str("file_type")
        val fileSize = obj.longOrNull("file_size") ?: 0L
        val thumbs = obj["thumbs"]?.asJsonObjectOrNull()
        val original = normalizeMediaUrl(baseUrl, obj.strOrNull("path"))
        val sample = normalizeMediaUrl(baseUrl, thumbs?.strOrNull("large") ?: thumbs?.strOrNull("original"))
        val preview = normalizeMediaUrl(baseUrl, thumbs?.strOrNull("small") ?: sample)

        val variants = buildList {
            if (preview.isNotEmpty()) add(MediaVariant(MediaVariantRole.PREVIEW, preview, width, height, mime))
            if (sample.isNotEmpty()) add(MediaVariant(MediaVariantRole.SAMPLE, sample, width, height, mime))
            if (original.isNotEmpty()) add(MediaVariant(MediaVariantRole.ORIGINAL, original, width, height, mime, fileSizeBytes = fileSize))
        }
        if (variants.isEmpty()) return null

        val tags = (obj["tags"] as? JsonArray)?.mapNotNull { el ->
            val tObj = el.asJsonObjectOrNull() ?: return@mapNotNull null
            val name = tObj.str("name")
            if (name.isEmpty()) return@mapNotNull null
            NormalizedTag(name = name, category = TagCategory.GENERAL)
        }.orEmpty()

        val uploader = obj["uploader"]?.asJsonObjectOrNull()?.str("username").orEmpty()
        val authors = if (uploader.isNotEmpty()) listOf(ArtworkAuthorRef(name = uploader)) else emptyList()
        val rating = when (obj.str("purity").lowercase()) {
            "sfw" -> ContentRating.GENERAL
            "sketchy" -> ContentRating.QUESTIONABLE
            "nsfw" -> ContentRating.EXPLICIT
            else -> ContentRating.UNKNOWN
        }

        return UnifiedArtwork(
            key = MediaKey(site.id, id),
            authors = authors,
            mediaAssets = variants,
            tags = tags,
            rating = rating,
            score = obj.intVal("favorites", 0),
            favoriteCount = obj.intVal("favorites", 0),
            sourceUrl = obj.strOrNull("source") ?: obj.strOrNull("url"),
            createdAt = obj.str("created_at"),
            extMetadata = buildMap {
                obj.strOrNull("category")?.let { put("category", it) }
                obj.strOrNull("ratio")?.let { put("ratio", it) }
                val views = obj.intVal("views", 0)
                if (views > 0) put("views", views.toString())
            }
        )
    }

    private fun purityMask(maxRating: ContentRating, hasApiKey: Boolean): String = when (maxRating) {
        ContentRating.GENERAL -> "100"
        ContentRating.SENSITIVE, ContentRating.QUESTIONABLE, ContentRating.UNKNOWN -> "110"
        ContentRating.EXPLICIT -> if (hasApiKey) "111" else "110"
    }
}
