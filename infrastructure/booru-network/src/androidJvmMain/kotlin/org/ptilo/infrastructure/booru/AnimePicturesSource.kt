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
import org.ptilo.core.domain.source.SourceCapability

/**
 * Anime-Pictures v3 API 引擎（对齐 BooruFlow Anime-Pictures 图源支持）。
 */
class AnimePicturesSource(
    private val site: BooruSiteConfig,
    private val client: OkHttpClient,
    private val rateLimiter: SiteRateLimiter = SiteRateLimiter(site.effectiveMinRequestIntervalMs())
) : ArtworkSource, PopularPostsCapable {

    private val baseUrl = site.normalizedBaseUrl()

    override val descriptor: ArtworkSourceDescriptor = ArtworkSourceDescriptor(
        sourceId = site.id,
        displayName = site.displayName,
        kind = ArtworkSourceKind.BOORU_BUILTIN,
        engineType = BooruEngineType.ANIME_PICTURES,
        baseUrl = baseUrl,
        capabilities = setOf(
            SourceCapability.SEARCH,
            SourceCapability.DETAIL,
            SourceCapability.POPULAR
        )
    )

    override suspend fun search(query: ArtworkQuery): ArtworkPage {
        val pageIndex = query.cursor?.toIntOrNull() ?: (query.page - 1).coerceAtLeast(0)
        val urlBuilder = "$baseUrl/api/v3/posts".toHttpUrl().newBuilder()
            .addQueryParameter("page", pageIndex.toString())
            .addQueryParameter("posts_per_page", query.limit.coerceIn(1, 80).toString())
            .addQueryParameter("lang", "en")
            .addQueryParameter("order_by", "date")
        val q = query.effectiveTagString()
        if (q.isNotEmpty()) {
            urlBuilder.addQueryParameter("search_tag", q)
        }
        if (query.mediaFilter == org.ptilo.core.domain.source.ArtworkMediaFilter.ANIMATED_GIF) {
            urlBuilder.addQueryParameter("ext_gif", "on")
        }
        return fetchPage(urlBuilder.build().toString(), pageIndex)
    }

    override suspend fun getPopularPosts(period: PopularPeriod, page: Int, limit: Int): ArtworkPage {
        val pageIndex = (page - 1).coerceAtLeast(0)
        val orderBy = when (period) {
            PopularPeriod.DAY -> "stars_date"
            PopularPeriod.WEEK -> "rating"
            PopularPeriod.MONTH -> "views"
        }
        val url = "$baseUrl/api/v3/posts".toHttpUrl().newBuilder()
            .addQueryParameter("page", pageIndex.toString())
            .addQueryParameter("posts_per_page", limit.coerceIn(1, 80).toString())
            .addQueryParameter("lang", "en")
            .addQueryParameter("order_by", orderBy)
            .build()
            .toString()
        return fetchPage(url, pageIndex)
    }

    override suspend fun getDetail(nativeId: String): UnifiedArtwork? {
        val url = "$baseUrl/api/v3/posts/${nativeId.trim()}?lang=en"
        val body = client.executeBooruGet(site, url, rateLimiter, useBearerToken = true)
        val root = BooruJson.instance.parseToJsonElement(body).asJsonObjectOrNull() ?: return null
        val post = root["post"]?.asJsonObjectOrNull() ?: root
        val tags = (root["tags"] as? JsonArray)?.mapNotNull { el ->
            val tObj = el.asJsonObjectOrNull()?.get("tag")?.asJsonObjectOrNull() ?: el.asJsonObjectOrNull() ?: return@mapNotNull null
            val name = tObj.str("tag")
            if (name.isEmpty()) return@mapNotNull null
            NormalizedTag(name = name, category = mapTagType(tObj.intVal("type", 0)))
        }.orEmpty()
        return parsePost(post, extraTags = tags)
    }

    override fun resolveMediaHeaders(url: String): Map<String, String> =
        buildBooruMediaHeaders(site)

    private suspend fun fetchPage(url: String, pageIndex: Int): ArtworkPage {
        val body = client.executeBooruGet(site, url, rateLimiter, useBearerToken = true)
        val root = BooruJson.instance.parseToJsonElement(body).asJsonObjectOrNull()
            ?: return ArtworkPage(site.id, emptyList())
        val posts = root["posts"] as? JsonArray ?: return ArtworkPage(site.id, emptyList())
        val items = posts.mapNotNull { it.asJsonObjectOrNull()?.let { obj -> parsePost(obj) } }
        val maxPages = root.intVal("max_pages", pageIndex)
        val nextCursor = if (pageIndex < maxPages && items.isNotEmpty()) (pageIndex + 1).toString() else null
        return ArtworkPage(sourceId = site.id, items = items, nextCursor = nextCursor, hasMore = nextCursor != null)
    }

    private fun parsePost(obj: JsonObject, extraTags: List<NormalizedTag> = emptyList()): UnifiedArtwork? {
        val id = obj.longOrNull("id")?.toString() ?: obj.strOrNull("id") ?: return null
        val width = obj.intVal("width", 0)
        val height = obj.intVal("height", 0)
        val md5 = obj.str("md5")
        val ext = obj.str("ext").trimStart('.')
        val mime = if (ext.isNotEmpty()) "image/$ext" else ""

        val preview = normalizeMediaUrl(baseUrl, obj.strOrNull("small_preview") ?: obj.strOrNull("medium_preview"))
        val sample = normalizeMediaUrl(baseUrl, obj.strOrNull("big_preview") ?: obj.strOrNull("medium_preview") ?: preview)
        val original = normalizeMediaUrl(
            baseUrl,
            obj.strOrNull("file_url")
                ?: if (md5.isNotEmpty() && ext.isNotEmpty()) "$baseUrl/pictures/download_image/$id" else sample
        )

        val variants = buildList {
            if (preview.isNotEmpty()) add(MediaVariant(MediaVariantRole.PREVIEW, preview, width, height, mime, md5))
            if (sample.isNotEmpty()) add(MediaVariant(MediaVariantRole.SAMPLE, sample, width, height, mime, md5))
            if (original.isNotEmpty()) add(MediaVariant(MediaVariantRole.ORIGINAL, original, width, height, mime, md5, obj.longOrNull("size") ?: 0L))
        }
        if (variants.isEmpty()) return null

        val rating = when (obj.intVal("erotics", 0)) {
            0 -> ContentRating.GENERAL
            1 -> ContentRating.SENSITIVE
            2 -> ContentRating.QUESTIONABLE
            else -> ContentRating.EXPLICIT
        }

        return UnifiedArtwork(
            key = MediaKey(site.id, id),
            mediaAssets = variants,
            tags = extraTags,
            rating = rating,
            score = obj.intVal("score_number", 0),
            favoriteCount = obj.intVal("score_number", 0),
            sourceUrl = "$baseUrl/posts/$id",
            createdAt = obj.str("pubtime"),
            extMetadata = buildMap {
                if (md5.isNotEmpty()) put("md5", md5)
                if (ext.isNotEmpty()) put("ext", ext)
            }
        )
    }

    private fun mapTagType(type: Int): TagCategory = when (type) {
        1 -> TagCategory.CHARACTER
        3 -> TagCategory.COPYRIGHT
        4 -> TagCategory.ARTIST
        else -> TagCategory.GENERAL
    }
}
