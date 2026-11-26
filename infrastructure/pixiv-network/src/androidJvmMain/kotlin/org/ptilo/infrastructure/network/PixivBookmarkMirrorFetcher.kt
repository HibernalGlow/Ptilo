package org.ptilo.infrastructure.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.mirror.MirrorFetchedPage
import org.ptilo.core.domain.mirror.MirrorHttpException
import org.ptilo.core.domain.mirror.MirrorIllustPayload
import org.ptilo.core.domain.mirror.MirrorNovelPayload
import org.ptilo.core.domain.mirror.MirrorRestrict
import org.ptilo.core.domain.mirror.MirrorTagPayload
import org.ptilo.core.domain.mirror.MirrorUserPreviewPayload
import org.ptilo.core.domain.mirror.MirrorUserPreviewWork

/**
 * 本地镜像分页拉取器（插画收藏、小说收藏、关注画师），移植自 Shaft `BookmarkShelfFetcher`：
 * - 完整保留 `visible` / `is_muted` / `sanity_level` / `create_date` / `tags` 等筛选元数据
 * - 关注列表分页对齐 Shaft 的 `overlapNextUrl`（回退 5 格防翻页期间取关漏人）
 * - 遇到 HTTP 429 透传 `Retry-After`，供引擎执行阶梯冷却与会话降速
 */
internal object PixivBookmarkMirrorFetcher {

    private const val API_HOST = "https://app-api.pixiv.net"
    private const val FOLLOWING_PAGE_OVERLAP = 5
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchIllustBookmarks(
        clientProvider: (PtiloSettings) -> OkHttpClient,
        settings: PtiloSettings,
        ownerUid: Long,
        restrict: MirrorRestrict,
        nextUrl: String?
    ): MirrorFetchedPage<MirrorIllustPayload> = withContext(Dispatchers.IO) {
        val url = nextUrl ?: "$API_HOST/v1/user/bookmarks/illust?user_id=$ownerUid&restrict=${restrict.apiValue}"
        val root = executeMirrorJson(clientProvider(settings), url)
        val items = root["illusts"]?.jsonArray.orEmpty().mapNotNull { el ->
            parseMirrorIllust(el.jsonObject)
        }
        val next = root["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
        MirrorFetchedPage(items = items, nextUrl = next)
    }

    suspend fun fetchNovelBookmarks(
        clientProvider: (PtiloSettings) -> OkHttpClient,
        settings: PtiloSettings,
        ownerUid: Long,
        restrict: MirrorRestrict,
        nextUrl: String?
    ): MirrorFetchedPage<MirrorNovelPayload> = withContext(Dispatchers.IO) {
        val url = nextUrl ?: "$API_HOST/v1/user/bookmarks/novel?user_id=$ownerUid&restrict=${restrict.apiValue}"
        val root = executeMirrorJson(clientProvider(settings), url)
        val items = root["novels"]?.jsonArray.orEmpty().mapNotNull { el ->
            parseMirrorNovel(el.jsonObject)
        }
        val next = root["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
        MirrorFetchedPage(items = items, nextUrl = next)
    }

    suspend fun fetchFollowingUsers(
        clientProvider: (PtiloSettings) -> OkHttpClient,
        settings: PtiloSettings,
        ownerUid: Long,
        restrict: MirrorRestrict,
        nextUrl: String?
    ): MirrorFetchedPage<MirrorUserPreviewPayload> = withContext(Dispatchers.IO) {
        val url = nextUrl ?: "$API_HOST/v1/user/following?user_id=$ownerUid&restrict=${restrict.apiValue}"
        val root = executeMirrorJson(clientProvider(settings), url)
        val items = root["user_previews"]?.jsonArray.orEmpty().mapNotNull { el ->
            parseMirrorUserPreview(el.jsonObject)
        }
        val rawNext = root["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
        MirrorFetchedPage(
            items = items,
            nextUrl = overlapNextUrl(nextUrl, rawNext, FOLLOWING_PAGE_OVERLAP)
        )
    }

    private fun executeMirrorJson(client: OkHttpClient, url: String): JsonObject {
        val parsed = url.toHttpUrlOrNull()
        require(parsed != null && parsed.isHttps && parsed.host == "app-api.pixiv.net") {
            "无效的 Pixiv 镜像分页地址"
        }
        val req = Request.Builder().url(parsed).get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val retryAfterMs = resp.header("Retry-After")?.trim()?.toLongOrNull()?.times(1_000L)
                throw MirrorHttpException(
                    httpCode = resp.code,
                    retryAfterMs = retryAfterMs,
                    message = "API HTTP ${resp.code}: ${body.take(160)}"
                )
            }
            return json.parseToJsonElement(body).jsonObject
        }
    }

    internal fun overlapNextUrl(requested: String?, next: String?, overlap: Int): String? {
        val nextUrl = next?.toHttpUrlOrNull() ?: return next
        val nextOffset = nextUrl.queryParameter("offset")?.toIntOrNull() ?: return next
        val current = requested?.toHttpUrlOrNull()?.queryParameter("offset")?.toIntOrNull() ?: 0
        val rewound = maxOf(nextOffset - overlap, current + 1)
        if (rewound >= nextOffset) return next
        return nextUrl.newBuilder().setQueryParameter("offset", rewound.toString()).build().toString()
    }

    private fun parseMirrorIllust(obj: JsonObject): MirrorIllustPayload? {
        val id = obj["id"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L } ?: return null
        val userObj = obj["user"]?.jsonObject
        val imgs = obj["image_urls"]?.jsonObject
        val preview = imgs?.get("medium")?.jsonPrimitive?.contentOrNull
            ?: imgs?.get("square_medium")?.jsonPrimitive?.contentOrNull
            ?: ""
        val large = imgs?.get("large")?.jsonPrimitive?.contentOrNull ?: preview
        val metaPages = obj["meta_pages"]?.jsonArray
        val pageUrls = if (metaPages != null && metaPages.isNotEmpty()) {
            metaPages.mapNotNull { page ->
                val pImgs = page.jsonObject["image_urls"]?.jsonObject
                pImgs?.get("original")?.jsonPrimitive?.contentOrNull
                    ?: pImgs?.get("large")?.jsonPrimitive?.contentOrNull
                    ?: pImgs?.get("medium")?.jsonPrimitive?.contentOrNull
            }
        } else {
            val single = obj["meta_single_page"]?.jsonObject?.get("original_image_url")?.jsonPrimitive?.contentOrNull
            listOfNotNull(single ?: large.takeIf { it.isNotBlank() })
        }
        val series = obj["series"]?.let { el -> runCatching { el.jsonObject }.getOrNull() }
        return MirrorIllustPayload(
            id = id,
            title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            type = obj["type"]?.jsonPrimitive?.contentOrNull ?: "illust",
            authorId = userObj?.get("id")?.jsonPrimitive?.longOrNull ?: 0L,
            authorName = userObj?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty(),
            authorAvatarUrl = userObj?.get("profile_image_urls")?.jsonObject?.get("medium")?.jsonPrimitive?.contentOrNull.orEmpty(),
            width = obj["width"]?.jsonPrimitive?.intOrNull ?: 0,
            height = obj["height"]?.jsonPrimitive?.intOrNull ?: 0,
            pageCount = obj["page_count"]?.jsonPrimitive?.intOrNull ?: 1,
            totalBookmarks = obj["total_bookmarks"]?.jsonPrimitive?.intOrNull ?: 0,
            totalViews = obj["total_view"]?.jsonPrimitive?.intOrNull ?: 0,
            isBookmarked = obj["is_bookmarked"]?.jsonPrimitive?.booleanOrNull ?: true,
            aiType = obj["illust_ai_type"]?.jsonPrimitive?.intOrNull ?: 0,
            xRestrict = obj["x_restrict"]?.jsonPrimitive?.intOrNull ?: 0,
            sanityLevel = obj["sanity_level"]?.jsonPrimitive?.intOrNull ?: 0,
            visible = obj["visible"]?.jsonPrimitive?.booleanOrNull != false,
            isMuted = obj["is_muted"]?.jsonPrimitive?.booleanOrNull == true,
            seriesId = series?.get("id")?.jsonPrimitive?.longOrNull,
            seriesTitle = series?.get("title")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" },
            previewUrl = preview,
            pageUrls = pageUrls,
            createDate = obj["create_date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            tags = parseTags(obj["tags"]?.jsonArray)
        )
    }

    private fun parseMirrorNovel(obj: JsonObject): MirrorNovelPayload? {
        val id = obj["id"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L } ?: return null
        val userObj = obj["user"]?.jsonObject
        val imgs = obj["image_urls"]?.jsonObject
        val coverUrl = imgs?.get("medium")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
            ?: imgs?.get("large")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
            ?: imgs?.get("square_medium")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
            ?: ""
        val series = obj["series"]?.let { el -> runCatching { el.jsonObject }.getOrNull() }
        return MirrorNovelPayload(
            id = id,
            title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            caption = obj["caption"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            authorId = userObj?.get("id")?.jsonPrimitive?.longOrNull ?: 0L,
            authorName = userObj?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty(),
            authorAvatarUrl = userObj?.get("profile_image_urls")?.jsonObject?.get("medium")?.jsonPrimitive?.contentOrNull.orEmpty(),
            textLength = obj["text_length"]?.jsonPrimitive?.intOrNull ?: 0,
            pageCount = obj["page_count"]?.jsonPrimitive?.intOrNull ?: 1,
            totalBookmarks = obj["total_bookmarks"]?.jsonPrimitive?.intOrNull ?: 0,
            totalViews = obj["total_view"]?.jsonPrimitive?.intOrNull ?: 0,
            isBookmarked = obj["is_bookmarked"]?.jsonPrimitive?.booleanOrNull ?: true,
            aiType = obj["novel_ai_type"]?.jsonPrimitive?.intOrNull ?: 0,
            xRestrict = obj["x_restrict"]?.jsonPrimitive?.intOrNull ?: 0,
            visible = obj["visible"]?.jsonPrimitive?.booleanOrNull != false,
            isMuted = obj["is_muted"]?.jsonPrimitive?.booleanOrNull == true,
            seriesId = series?.get("id")?.jsonPrimitive?.longOrNull,
            seriesTitle = series?.get("title")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" },
            coverUrl = coverUrl,
            createDate = obj["create_date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            tags = parseTags(obj["tags"]?.jsonArray)
        )
    }

    private fun parseMirrorUserPreview(previewObj: JsonObject): MirrorUserPreviewPayload? {
        val uObj = previewObj["user"]?.jsonObject ?: return null
        val uid = uObj["id"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L } ?: return null
        val works = mutableListOf<MirrorUserPreviewWork>()
        previewObj["illusts"]?.jsonArray.orEmpty().forEach { el ->
            val o = el.jsonObject
            val imgObj = o["image_urls"]?.jsonObject
            val url = imgObj?.get("square_medium")?.jsonPrimitive?.contentOrNull
                ?: imgObj?.get("medium")?.jsonPrimitive?.contentOrNull
                ?: imgObj?.get("large")?.jsonPrimitive?.contentOrNull
                ?: ""
            works += MirrorUserPreviewWork(
                id = o["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                imageUrl = url,
                isNovel = false,
                createDate = o["create_date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                tags = parseTags(o["tags"]?.jsonArray)
            )
        }
        previewObj["novels"]?.jsonArray.orEmpty().forEach { el ->
            val o = el.jsonObject
            val imgObj = o["image_urls"]?.jsonObject
            val url = imgObj?.get("medium")?.jsonPrimitive?.contentOrNull
                ?: imgObj?.get("square_medium")?.jsonPrimitive?.contentOrNull
                ?: ""
            works += MirrorUserPreviewWork(
                id = o["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                imageUrl = url,
                isNovel = true,
                createDate = o["create_date"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                tags = parseTags(o["tags"]?.jsonArray)
            )
        }
        return MirrorUserPreviewPayload(
            userId = uid,
            name = uObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            account = uObj["account"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            avatarUrl = uObj["profile_image_urls"]?.jsonObject?.get("medium")?.jsonPrimitive?.contentOrNull.orEmpty(),
            isFollowed = uObj["is_followed"]?.jsonPrimitive?.booleanOrNull ?: true,
            isMuted = previewObj["is_muted"]?.jsonPrimitive?.booleanOrNull == true,
            previewWorks = works
        )
    }

    private fun parseTags(arr: JsonArray?): List<MirrorTagPayload> =
        arr.orEmpty().mapNotNull { el ->
            val t = el.jsonObject
            val name = t["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val translated = t["translated_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
            MirrorTagPayload(name = name, translatedName = translated)
        }
}
