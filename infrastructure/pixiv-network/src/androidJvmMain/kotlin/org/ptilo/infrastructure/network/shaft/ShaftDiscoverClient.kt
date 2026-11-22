package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.contracts.WorkTagDto

object ShaftDiscoverClient {
    const val DEFAULT_BASE_URL = "http://36.138.103.18:30009"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun fetchDiscover(baseUrl: String = DEFAULT_BASE_URL): Pair<List<IllustSummaryDto>, List<IllustSummaryDto>> = withContext(Dispatchers.IO) {
        val root = baseUrl.trimEnd('/')
        val url = "$root/api/v1/discover"
        try {
            val req = Request.Builder().url(url).build()
            val resp = httpClient.newCall(req).execute()
            if (!resp.isSuccessful) return@withContext emptyList<IllustSummaryDto>() to emptyList<IllustSummaryDto>()
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return@withContext emptyList<IllustSummaryDto>() to emptyList<IllustSummaryDto>()
            val rootObj = jsonParser.parseToJsonElement(body).jsonObject
            val siteItems = parseTrendingWorks(rootObj["site"]?.jsonObject?.get("items")?.jsonArray)
            val recentItems = parseTrendingWorks(rootObj["recent"]?.jsonObject?.get("items")?.jsonArray)
            siteItems to recentItems
        } catch (_: Exception) {
            emptyList<IllustSummaryDto>() to emptyList<IllustSummaryDto>()
        }
    }

    suspend fun fetchRankings(
        path: String,
        baseUrl: String = DEFAULT_BASE_URL
    ): List<IllustSummaryDto> = withContext(Dispatchers.IO) {
        val root = baseUrl.trimEnd('/')
        val url = if (path.startsWith("http://") || path.startsWith("https://")) path else "$root/$path".replace("//", "/")
        try {
            val req = Request.Builder().url(url).build()
            val resp = httpClient.newCall(req).execute()
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return@withContext emptyList()
            val rootObj = jsonParser.parseToJsonElement(body).jsonObject
            val itemsArr = rootObj["items"]?.jsonArray
            parseTrendingWorks(itemsArr)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchArtistRankings(
        sort: String = "total",
        limit: Int = 30,
        baseUrl: String = DEFAULT_BASE_URL
    ): List<UserSummaryDto> = withContext(Dispatchers.IO) {
        val root = baseUrl.trimEnd('/')
        val url = "$root/api/v1/discover/artists?sort=$sort&limit=$limit"
        try {
            val req = Request.Builder().url(url).build()
            val resp = httpClient.newCall(req).execute()
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return@withContext emptyList()
            val rootObj = jsonParser.parseToJsonElement(body).jsonObject
            val arr = rootObj["user_previews"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { previewEl ->
                val u = previewEl.jsonObject["user"]?.jsonObject ?: return@mapNotNull null
                val uid = u["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                UserSummaryDto(
                    id = uid,
                    name = u["name"]?.jsonPrimitive?.content.orEmpty(),
                    account = u["account"]?.jsonPrimitive?.content.orEmpty(),
                    avatarUrl = u["profile_image_urls"]?.jsonObject?.get("medium")?.jsonPrimitive?.content.orEmpty(),
                    isFollowed = u["is_followed"]?.jsonPrimitive?.booleanOrNull ?: false
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseTrendingWorks(arr: JsonArray?): List<IllustSummaryDto> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val obj = el.jsonObject
            val bean = obj["bean"]?.jsonObject
            val meta = obj["meta"]?.jsonObject
            val targetId = obj["target_id"]?.jsonPrimitive?.longOrNull ?: bean?.get("id")?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val bookmarkCount = obj["bookmark_count"]?.jsonPrimitive?.intOrNull ?: bean?.get("total_bookmarks")?.jsonPrimitive?.intOrNull ?: 0
            val views = obj["view_count"]?.jsonPrimitive?.intOrNull ?: bean?.get("total_view")?.jsonPrimitive?.intOrNull ?: 0

            if (bean != null) {
                val imgs = bean["image_urls"]?.jsonObject
                val preview = imgs?.get("medium")?.jsonPrimitive?.content
                    ?: imgs?.get("square_medium")?.jsonPrimitive?.content
                    ?: meta?.get("thumb_url")?.jsonPrimitive?.content
                    ?: ""
                val user = bean["user"]?.jsonObject
                val authorId = user?.get("id")?.jsonPrimitive?.longOrNull ?: meta?.get("user_id")?.jsonPrimitive?.longOrNull ?: 0L
                val authorName = user?.get("name")?.jsonPrimitive?.content ?: meta?.get("user_name")?.jsonPrimitive?.content.orEmpty()
                val authorAvatarUrl = user?.get("profile_image_urls")?.jsonObject?.get("medium")?.jsonPrimitive?.content.orEmpty()
                val title = bean["title"]?.jsonPrimitive?.content ?: meta?.get("title")?.jsonPrimitive?.content.orEmpty()
                val xRestrict = bean["x_restrict"]?.jsonPrimitive?.intOrNull ?: meta?.get("x_restrict")?.jsonPrimitive?.intOrNull ?: 0
                val aiType = bean["illust_ai_type"]?.jsonPrimitive?.intOrNull ?: 0
                val isBookmarked = bean["is_bookmarked"]?.jsonPrimitive?.booleanOrNull ?: false
                val tags = (bean["tags"] as? JsonArray).orEmpty().mapNotNull { item ->
                    val tag = item as? JsonObject ?: return@mapNotNull null
                    val name = (tag["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    WorkTagDto(name, (tag["translated_name"] as? JsonPrimitive)?.contentOrNull)
                }
                val width = bean["width"]?.jsonPrimitive?.intOrNull ?: 1200
                val height = bean["height"]?.jsonPrimitive?.intOrNull ?: 1200
                val pageCount = bean["page_count"]?.jsonPrimitive?.intOrNull ?: 1
                val type = bean["type"]?.jsonPrimitive?.content ?: "illust"
                val pageUrls = parsePageUrls(bean)

                IllustSummaryDto(
                    id = targetId,
                    title = title,
                    authorId = authorId,
                    authorName = authorName,
                    width = width,
                    height = height,
                    pageCount = pageCount,
                    totalBookmarks = bookmarkCount,
                    totalViews = views,
                    isBookmarked = isBookmarked,
                    isAi = aiType == 2,
                    isR18 = xRestrict > 0,
                    tags = tags.map { it.name },
                    tagDetails = tags,
                    previewUrl = preview,
                    pageUrls = pageUrls,
                    type = type,
                    authorAvatarUrl = authorAvatarUrl
                )
            } else if (meta != null) {
                val xRestrict = meta["x_restrict"]?.jsonPrimitive?.intOrNull ?: 0
                IllustSummaryDto(
                    id = targetId,
                    title = meta["title"]?.jsonPrimitive?.content.orEmpty(),
                    authorId = meta["user_id"]?.jsonPrimitive?.longOrNull ?: 0L,
                    authorName = meta["user_name"]?.jsonPrimitive?.content.orEmpty(),
                    width = 1200,
                    height = 1200,
                    pageCount = 1,
                    totalBookmarks = bookmarkCount,
                    totalViews = views,
                    isBookmarked = false,
                    isAi = false,
                    isR18 = xRestrict > 0,
                    tags = emptyList(),
                    previewUrl = meta["thumb_url"]?.jsonPrimitive?.content.orEmpty(),
                    pageUrls = listOfNotNull(
                        meta["original_url"]?.jsonPrimitive?.contentOrNull,
                        meta["original_image_url"]?.jsonPrimitive?.contentOrNull
                    ).distinct(),
                    type = "illust"
                )
            } else null
        }
    }

    private fun parsePageUrls(bean: JsonObject): List<String> {
        val pages = bean["meta_pages"]?.jsonArray.orEmpty().mapNotNull { page ->
            val images = page.jsonObject["image_urls"]?.jsonObject
            images?.get("medium")?.jsonPrimitive?.contentOrNull
                ?: images?.get("large")?.jsonPrimitive?.contentOrNull
                ?: images?.get("original")?.jsonPrimitive?.contentOrNull
        }
        if (pages.isNotEmpty()) return pages
        val single = bean["meta_single_page"]?.jsonObject?.get("original_image_url")
            ?.jsonPrimitive?.contentOrNull
        return listOfNotNull(single)
    }
}
