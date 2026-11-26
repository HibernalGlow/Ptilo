package org.ptilo.infrastructure.network.shaft

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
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
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.contracts.WorkTagDto

object ShaftDiscoverClient {
    const val DEFAULT_BASE_URL = "http://36.138.103.18:30009"

    const val UGOIRA_TAG = "うごイラ"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private data class HttpJsonResult(
        val json: JsonObject? = null,
        val error: String? = null
    )

    fun buildMostBookmarkedPath(
        type: String = "illust",
        limit: Int = 30,
        ai: String? = null,
        year: String? = null,
        month: String? = null,
        tag: String? = null,
        restrict: String? = null,
        q: String? = null,
        length: String? = null
    ): String {
        val params = buildList {
            add("type=${encodeParam(type)}")
            add("limit=$limit")
            if (!ai.isNullOrBlank()) add("ai=${encodeParam(ai)}")
            if (!year.isNullOrBlank()) add("year=${encodeParam(year)}")
            if (!month.isNullOrBlank()) add("month=${encodeParam(month)}")
            if (!tag.isNullOrBlank()) add("tag=${encodeParam(tag)}")
            if (!restrict.isNullOrBlank()) add("restrict=${encodeParam(restrict)}")
            if (!q.isNullOrBlank()) add("q=${encodeParam(q)}")
            if (type == "novel" && !length.isNullOrBlank()) add("length=${encodeParam(length)}")
        }
        return "api/v1/discover/most-bookmarked?${params.joinToString("&")}"
    }

    fun buildRecentWorksPath(
        type: String = "illust",
        limit: Int = 30,
        window: String? = null
    ): String {
        val params = buildList {
            add("type=${encodeParam(type)}")
            add("limit=$limit")
            if (!window.isNullOrBlank()) add("window=${encodeParam(window)}")
        }
        return "api/v1/recent/works?${params.joinToString("&")}"
    }

    fun buildTrendingWorksPath(
        type: String = "illust",
        window: String = "month",
        limit: Int = 30,
        sort: String = "bookmark"
    ): String {
        val params = listOf(
            "type=${encodeParam(type)}",
            "window=${encodeParam(window)}",
            "limit=$limit",
            "sort=${encodeParam(sort)}",
            "include_meta=1"
        )
        return "api/v1/trending/works?${params.joinToString("&")}"
    }

    private fun encodeParam(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun resolveUrl(pathOrUrl: String, baseUrl: String): String {
        val trimmed = pathOrUrl.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        val root = baseUrl.trimEnd('/')
        val cleanPath = trimmed.trimStart('/')
        return "$root/$cleanPath"
    }

    private fun executeGet(url: String): HttpJsonResult {
        return try {
            val req = Request.Builder().url(url).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return HttpJsonResult(error = "Shaft 榜单服务返回 HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) {
                    return HttpJsonResult(error = "Shaft 榜单服务返回空响应")
                }
                HttpJsonResult(json = jsonParser.parseToJsonElement(body).jsonObject)
            }
        } catch (e: Exception) {
            HttpJsonResult(error = "Shaft 榜单服务连接失败：${e.message ?: e::class.simpleName}")
        }
    }

    suspend fun fetchDiscover(baseUrl: String = DEFAULT_BASE_URL): Pair<List<IllustSummaryDto>, List<IllustSummaryDto>> = withContext(Dispatchers.IO) {
        val rootObj = executeGet(resolveUrl("api/v1/discover", baseUrl)).json
            ?: return@withContext emptyList<IllustSummaryDto>() to emptyList<IllustSummaryDto>()
        val siteItems = parseTrendingWorks(rootObj["site"]?.jsonObject?.get("items") as? JsonArray)
        val recentItems = parseTrendingWorks(rootObj["recent"]?.jsonObject?.get("items") as? JsonArray)
        siteItems to recentItems
    }

    suspend fun fetchRankings(
        path: String,
        baseUrl: String = DEFAULT_BASE_URL
    ): List<IllustSummaryDto> = fetchRankingsPage(path, baseUrl).items

    suspend fun fetchRankingsPage(
        pathOrUrl: String,
        baseUrl: String = DEFAULT_BASE_URL
    ): ShaftWorkPage = withContext(Dispatchers.IO) {
        val res = executeGet(resolveUrl(pathOrUrl, baseUrl))
        val rootObj = res.json ?: return@withContext ShaftWorkPage(error = res.error)
        val items = parseTrendingWorks(rootObj["items"] as? JsonArray)
        val nextUrl = rootObj["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val complete = rootObj["complete"]?.jsonPrimitive?.booleanOrNull ?: true
        ShaftWorkPage(items = items, nextUrl = nextUrl, complete = complete)
    }

    suspend fun fetchNovelRankingsPage(
        pathOrUrl: String,
        baseUrl: String = DEFAULT_BASE_URL
    ): ShaftNovelPage = withContext(Dispatchers.IO) {
        val res = executeGet(resolveUrl(pathOrUrl, baseUrl))
        val rootObj = res.json ?: return@withContext ShaftNovelPage(error = res.error)
        val items = parseTrendingNovels(rootObj["items"] as? JsonArray)
        val nextUrl = rootObj["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val complete = rootObj["complete"]?.jsonPrimitive?.booleanOrNull ?: true
        ShaftNovelPage(items = items, nextUrl = nextUrl, complete = complete)
    }

    suspend fun fetchArtistRankings(
        sort: String = "total",
        limit: Int = 30,
        baseUrl: String = DEFAULT_BASE_URL
    ): List<UserSummaryDto> = fetchArtistRankingsPage(sort = sort, limit = limit, baseUrl = baseUrl).items.map { it.user }

    suspend fun fetchArtistRankingsPage(
        sort: String = "total",
        limit: Int = 30,
        nextUrl: String? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): ShaftArtistRankPage = withContext(Dispatchers.IO) {
        val path = nextUrl ?: "api/v1/discover/artists?sort=${encodeParam(sort)}&limit=$limit"
        val res = executeGet(resolveUrl(path, baseUrl))
        val rootObj = res.json ?: return@withContext ShaftArtistRankPage(error = res.error)
        val arr = rootObj["user_previews"] as? JsonArray ?: return@withContext ShaftArtistRankPage()
        val items = arr.mapNotNull { previewEl ->
            val previewObj = previewEl as? JsonObject ?: return@mapNotNull null
            val u = previewObj["user"] as? JsonObject ?: return@mapNotNull null
            val uid = u["id"]?.jsonPrimitive?.longOrNull ?: previewObj["user_id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            if (uid == 0L) return@mapNotNull null
            val user = UserSummaryDto(
                id = uid,
                name = u["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                account = u["account"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                avatarUrl = u["profile_image_urls"]?.jsonObject?.get("medium")?.jsonPrimitive?.contentOrNull.orEmpty(),
                isFollowed = false
            )
            val illustArr = previewObj["illusts"] as? JsonArray
            val previews = illustArr.orEmpty().mapNotNull { el ->
                val bean = el as? JsonObject ?: return@mapNotNull null
                val id = bean["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                parseIllustBean(bean = bean, targetId = id, bookmarkCount = null, views = null)
            }
            val totalBookmarks = previewObj["total_bookmarks"]?.jsonPrimitive?.longOrNull ?: 0L
            val workCount = previewObj["work_count"]?.jsonPrimitive?.intOrNull ?: 0
            ShaftArtistRankItem(
                user = user,
                previews = previews,
                totalBookmarks = totalBookmarks,
                workCount = workCount
            )
        }
        val next = rootObj["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        ShaftArtistRankPage(items = items, nextUrl = next)
    }

    suspend fun fetchTrendingArtistsPage(
        window: String = "week",
        limit: Int = 30,
        nextUrl: String? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): ShaftArtistRankPage = withContext(Dispatchers.IO) {
        val path = nextUrl ?: "api/v1/trending/users?window=${encodeParam(window)}&limit=$limit"
        val res = executeGet(resolveUrl(path, baseUrl))
        val rootObj = res.json ?: return@withContext ShaftArtistRankPage(error = res.error)
        val arr = rootObj["items"] as? JsonArray ?: return@withContext ShaftArtistRankPage()
        val items = arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val uid = obj["target_id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            if (uid == 0L) return@mapNotNull null
            val meta = obj["meta"] as? JsonObject ?: return@mapNotNull null
            val name = meta["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val account = meta["account"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (name.isBlank() && account.isBlank()) return@mapNotNull null
            val avatarUrl = meta["avatar_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val followCount = obj["follow_count"]?.jsonPrimitive?.intOrNull ?: 0
            ShaftArtistRankItem(
                user = UserSummaryDto(
                    id = uid,
                    name = name.ifBlank { account },
                    account = account,
                    avatarUrl = avatarUrl,
                    isFollowed = false
                ),
                followCount = followCount
            )
        }
        val next = rootObj["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        ShaftArtistRankPage(items = items, nextUrl = next)
    }

    suspend fun fetchDiscoverSeries(
        type: String = "manga",
        limit: Int = 30,
        nextUrl: String? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): ShaftSeriesRankPage = withContext(Dispatchers.IO) {
        val path = nextUrl ?: "api/v1/discover/series?type=${encodeParam(type)}&limit=$limit"
        val res = executeGet(resolveUrl(path, baseUrl))
        val rootObj = res.json ?: return@withContext ShaftSeriesRankPage(error = res.error)
        val offset = rootObj["offset"]?.jsonPrimitive?.intOrNull ?: 0
        val complete = rootObj["complete"]?.jsonPrimitive?.booleanOrNull ?: true
        val next = rootObj["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val resolvedType = rootObj["type"]?.jsonPrimitive?.contentOrNull ?: type
        val arr = rootObj["items"] as? JsonArray ?: return@withContext ShaftSeriesRankPage(emptyList(), next, complete)
        val items = arr.mapIndexedNotNull { index, el ->
            val obj = el as? JsonObject ?: return@mapIndexedNotNull null
            val seriesId = obj["series_id"]?.jsonPrimitive?.longOrNull ?: 0L
            if (seriesId == 0L) return@mapIndexedNotNull null
            val userObj = obj["user"] as? JsonObject
            val userName = userObj?.get("name")?.jsonPrimitive?.contentOrNull
                ?: userObj?.get("account")?.jsonPrimitive?.contentOrNull.orEmpty()
            val avatar = userObj?.get("profile_image_urls")?.jsonObject?.get("medium")?.jsonPrimitive?.contentOrNull.orEmpty()
            val coverBean = obj["cover_bean"] as? JsonObject
            val coverImgs = coverBean?.get("image_urls") as? JsonObject
            val coverUrl = coverImgs?.get("square_medium")?.jsonPrimitive?.contentOrNull
                ?: coverImgs?.get("medium")?.jsonPrimitive?.contentOrNull
                ?: coverImgs?.get("large")?.jsonPrimitive?.contentOrNull
                ?: ""
            ShaftSeriesRankItem(
                type = resolvedType,
                seriesId = seriesId,
                title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                workCount = obj["work_count"]?.jsonPrimitive?.intOrNull ?: 0,
                totalBookmarks = obj["total_bookmarks"]?.jsonPrimitive?.intOrNull ?: 0,
                userId = userObj?.get("id")?.jsonPrimitive?.longOrNull ?: 0L,
                userName = userName,
                userAvatarUrl = avatar,
                coverUrl = coverUrl,
                rank = offset + index + 1
            )
        }
        ShaftSeriesRankPage(items = items, nextUrl = next, complete = complete)
    }

    suspend fun fetchDiscoverYears(
        type: String = "illust",
        baseUrl: String = DEFAULT_BASE_URL
    ): List<ShaftYearBucket> = withContext(Dispatchers.IO) {
        val rootObj = executeGet(resolveUrl("api/v1/discover/years?type=${encodeParam(type)}", baseUrl)).json
            ?: return@withContext emptyList()
        val arr = rootObj["years"] as? JsonArray ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val year = obj["year"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val count = obj["count"]?.jsonPrimitive?.intOrNull ?: 0
            ShaftYearBucket(year = year, count = count)
        }
    }

    suspend fun fetchDiscoverMonths(
        type: String = "illust",
        baseUrl: String = DEFAULT_BASE_URL
    ): List<ShaftMonthBucket> = withContext(Dispatchers.IO) {
        val rootObj = executeGet(resolveUrl("api/v1/discover/months?type=${encodeParam(type)}", baseUrl)).json
            ?: return@withContext emptyList()
        val arr = rootObj["months"] as? JsonArray ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val month = obj["month"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val count = obj["count"]?.jsonPrimitive?.intOrNull ?: 0
            ShaftMonthBucket(month = month, count = count)
        }
    }

    suspend fun fetchDiscoverTags(
        type: String = "illust",
        limit: Int = 50,
        query: String? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): List<ShaftTagBucket> = withContext(Dispatchers.IO) {
        val qParam = if (!query.isNullOrBlank()) "&q=${encodeParam(query)}" else ""
        val path = "api/v1/discover/tags?type=${encodeParam(type)}&limit=$limit$qParam"
        val rootObj = executeGet(resolveUrl(path, baseUrl)).json ?: return@withContext emptyList()
        val arr = rootObj["tags"] as? JsonArray ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val tag = obj["tag"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val translated = obj["translated"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val count = obj["count"]?.jsonPrimitive?.intOrNull ?: 0
            ShaftTagBucket(tag = tag, translated = translated, count = count)
        }
    }

    private fun parseTrendingWorks(arr: JsonArray?): List<IllustSummaryDto> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val bean = obj["bean"] as? JsonObject
            val meta = obj["meta"] as? JsonObject
            val targetId = obj["target_id"]?.jsonPrimitive?.longOrNull
                ?: bean?.get("id")?.jsonPrimitive?.longOrNull
                ?: return@mapNotNull null
            val bookmarkCount = obj["bookmark_count"]?.jsonPrimitive?.intOrNull
            val views = obj["view_count"]?.jsonPrimitive?.intOrNull

            if (bean != null) {
                parseIllustBean(bean, targetId, bookmarkCount, views, meta)
            } else if (meta != null) {
                val xRestrict = meta["x_restrict"]?.jsonPrimitive?.intOrNull ?: 0
                IllustSummaryDto(
                    id = targetId,
                    title = meta["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    authorId = meta["user_id"]?.jsonPrimitive?.longOrNull ?: 0L,
                    authorName = meta["user_name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    width = 1200,
                    height = 1200,
                    pageCount = 1,
                    totalBookmarks = bookmarkCount ?: 0,
                    totalViews = views ?: 0,
                    isBookmarked = false,
                    isAi = false,
                    isR18 = xRestrict > 0,
                    tags = emptyList(),
                    previewUrl = meta["thumb_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    pageUrls = listOfNotNull(
                        meta["original_url"]?.jsonPrimitive?.contentOrNull,
                        meta["original_image_url"]?.jsonPrimitive?.contentOrNull
                    ).distinct(),
                    type = "illust"
                )
            } else null
        }
    }

    private fun parseIllustBean(
        bean: JsonObject,
        targetId: Long,
        bookmarkCount: Int?,
        views: Int?,
        meta: JsonObject? = null
    ): IllustSummaryDto? {
        val imgs = bean["image_urls"] as? JsonObject
        val preview = imgs?.get("medium")?.jsonPrimitive?.contentOrNull
            ?: imgs?.get("square_medium")?.jsonPrimitive?.contentOrNull
            ?: meta?.get("thumb_url")?.jsonPrimitive?.contentOrNull
            ?: ""
        val user = bean["user"] as? JsonObject
        val authorId = user?.get("id")?.jsonPrimitive?.longOrNull ?: meta?.get("user_id")?.jsonPrimitive?.longOrNull ?: 0L
        val authorName = user?.get("name")?.jsonPrimitive?.contentOrNull ?: meta?.get("user_name")?.jsonPrimitive?.contentOrNull.orEmpty()
        val authorAvatarUrl = (user?.get("profile_image_urls") as? JsonObject)?.get("medium")?.jsonPrimitive?.contentOrNull.orEmpty()
        val title = bean["title"]?.jsonPrimitive?.contentOrNull ?: meta?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
        val xRestrict = bean["x_restrict"]?.jsonPrimitive?.intOrNull ?: meta?.get("x_restrict")?.jsonPrimitive?.intOrNull ?: 0
        val aiType = bean["illust_ai_type"]?.jsonPrimitive?.intOrNull ?: 0
        val tags = (bean["tags"] as? JsonArray).orEmpty().mapNotNull { item ->
            val tag = item as? JsonObject ?: return@mapNotNull null
            val name = (tag["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            WorkTagDto(name, (tag["translated_name"] as? JsonPrimitive)?.contentOrNull)
        }
        val width = bean["width"]?.jsonPrimitive?.intOrNull ?: 1200
        val height = bean["height"]?.jsonPrimitive?.intOrNull ?: 1200
        val pageCount = bean["page_count"]?.jsonPrimitive?.intOrNull ?: 1
        val type = bean["type"]?.jsonPrimitive?.contentOrNull ?: "illust"
        val pageUrls = parsePageUrls(bean)
        val series = bean["series"] as? JsonObject
        val resolvedBookmarks = bookmarkCount ?: bean["total_bookmarks"]?.jsonPrimitive?.intOrNull ?: 0
        val resolvedViews = views ?: bean["total_view"]?.jsonPrimitive?.intOrNull ?: 0

        return IllustSummaryDto(
            id = targetId,
            title = title,
            authorId = authorId,
            authorName = authorName,
            width = width,
            height = height,
            pageCount = pageCount,
            totalBookmarks = resolvedBookmarks,
            totalViews = resolvedViews,
            isBookmarked = false,
            isAi = aiType == 2,
            isR18 = xRestrict > 0,
            tags = tags.map { it.name },
            tagDetails = tags,
            previewUrl = preview,
            pageUrls = pageUrls,
            seriesId = series?.get("id")?.jsonPrimitive?.longOrNull,
            seriesTitle = series?.get("title")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" },
            type = type,
            authorAvatarUrl = authorAvatarUrl,
            createDate = bean["create_date"]?.jsonPrimitive?.contentOrNull.orEmpty()
        )
    }

    private fun parseTrendingNovels(arr: JsonArray?): List<NovelSummaryDto> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val bean = obj["bean"] as? JsonObject ?: return@mapNotNull null
            val targetId = obj["target_id"]?.jsonPrimitive?.longOrNull
                ?: bean["id"]?.jsonPrimitive?.longOrNull
                ?: return@mapNotNull null
            val imgs = bean["image_urls"] as? JsonObject
            val coverUrl = imgs?.get("medium")?.jsonPrimitive?.contentOrNull
                ?: imgs?.get("square_medium")?.jsonPrimitive?.contentOrNull
                ?: imgs?.get("large")?.jsonPrimitive?.contentOrNull
                ?: ""
            val user = bean["user"] as? JsonObject
            val authorId = user?.get("id")?.jsonPrimitive?.longOrNull ?: 0L
            val authorName = user?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
            val authorAvatarUrl = (user?.get("profile_image_urls") as? JsonObject)?.get("medium")?.jsonPrimitive?.contentOrNull.orEmpty()
            val series = bean["series"] as? JsonObject
            val tags = (bean["tags"] as? JsonArray).orEmpty().mapNotNull { item ->
                val tag = item as? JsonObject ?: return@mapNotNull null
                val name = (tag["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                WorkTagDto(name, (tag["translated_name"] as? JsonPrimitive)?.contentOrNull)
            }
            val bookmarkCount = obj["bookmark_count"]?.jsonPrimitive?.intOrNull
                ?: bean["total_bookmarks"]?.jsonPrimitive?.intOrNull
                ?: 0
            NovelSummaryDto(
                id = targetId,
                title = bean["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                authorId = authorId,
                authorName = authorName,
                textLength = bean["text_length"]?.jsonPrimitive?.intOrNull ?: 0,
                totalBookmarks = bookmarkCount,
                isBookmarked = false,
                seriesId = series?.get("id")?.jsonPrimitive?.longOrNull,
                seriesTitle = series?.get("title")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" },
                tags = tags.map { it.name },
                coverUrl = coverUrl,
                caption = bean["caption"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                authorAvatarUrl = authorAvatarUrl,
                tagDetails = tags
            )
        }
    }

    private fun parsePageUrls(bean: JsonObject): List<String> {
        val pages = (bean["meta_pages"] as? JsonArray).orEmpty().mapNotNull { page ->
            val images = (page as? JsonObject)?.get("image_urls") as? JsonObject
            images?.get("medium")?.jsonPrimitive?.contentOrNull
                ?: images?.get("large")?.jsonPrimitive?.contentOrNull
                ?: images?.get("original")?.jsonPrimitive?.contentOrNull
        }
        if (pages.isNotEmpty()) return pages
        val single = (bean["meta_single_page"] as? JsonObject)?.get("original_image_url")
            ?.jsonPrimitive?.contentOrNull
        return listOfNotNull(single)
    }
}
