package org.ptilo.infrastructure.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivTag
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchSortType
import java.io.IOException

class PixivAppApiClient(
    private val accountRepository: AccountRepository,
    private val authGateway: AuthGateway
) : PixivGateway {

    private val apiHost = "https://app-api.pixiv.net"
    private val json = Json { ignoreUnknownKeys = true }
    private val refreshLock = Any()

    private fun getJson(settings: PtiloSettings, url: String): JsonObject {
        val client = createClient(settings)
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("API HTTP ${resp.code}: ${body.take(160)}")
            return json.parseToJsonElement(body).jsonObject
        }
    }

    private fun postForm(settings: PtiloSettings, url: String, form: FormBody) {
        val client = createClient(settings)
        val req = Request.Builder().url(url).post(form).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("API HTTP ${resp.code}: ${resp.body?.string().orEmpty().take(160)}")
            }
        }
    }

    private fun createClient(settings: PtiloSettings) = PixivNetworkFactory.createApiClient(
        settings = settings,
        bearerTokenProvider = { accountRepository.getActiveAccount()?.accessToken },
        onRefreshToken = {
            synchronized(refreshLock) {
                val active = accountRepository.getActiveAccount() ?: return@synchronized null
                authGateway.refreshToken(settings, active.refreshToken).getOrNull()?.let { refreshed ->
                    accountRepository.updateTokens(
                        active.userId,
                        refreshed.accessToken,
                        refreshed.refreshToken.ifBlank { active.refreshToken },
                        refreshed.expiresAt
                    )
                    refreshed.accessToken
                }
            }
        }
    )

    override suspend fun getWalkthroughIllusts(settings: PtiloSettings) = withContext(Dispatchers.IO) {
        parseIllustList(getJson(settings, "$apiHost/v1/walkthrough/illusts"))
    }

    override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/illust/recommended?content_type=illust&include_ranking_illusts=true"
        parseIllustList(getJson(settings, url))
    }

    override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v2/illust/follow?restrict=$restrict"
        parseIllustList(getJson(settings, url))
    }

    override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v2/illust/related?illust_id=$illustId"
        parseIllustList(getJson(settings, url))
    }

    override suspend fun getIllustRanking(
        settings: PtiloSettings,
        mode: String,
        date: String?,
        offset: Int,
        cursor: String?
    ) = withContext(Dispatchers.IO) {
        val url = cursor ?: buildString {
            append("$apiHost/v1/illust/ranking?mode=$mode&offset=$offset")
            if (!date.isNullOrBlank()) append("&date=$date")
        }
        parseIllustList(getJson(settings, url))
    }

    override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v1/illust/detail?illust_id=$illustId")
        parseIllust(obj["illust"]?.jsonObject ?: throw IOException("Illust #$illustId not found"))
    }

    override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v1/ugoira/metadata?illust_id=$illustId")
        val meta = obj["ugoira_metadata"]?.jsonObject
            ?: throw IOException("Ugoira metadata for illust #$illustId not found")
        val zipUrl = meta["zip_urls"]?.jsonObject?.get("medium")?.jsonPrimitive?.content.orEmpty()
        val framesArray = meta["frames"]?.jsonArray ?: JsonArray(emptyList())
        val frames = framesArray.mapNotNull { el ->
            val f = el.jsonObject
            val file = f["file"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val delay = f["delay"]?.jsonPrimitive?.intOrNull ?: 60
            org.ptilo.core.domain.UgoiraFrame(file = file, delay = delay)
        }
        org.ptilo.core.domain.UgoiraMetadata(zipUrl = zipUrl, frames = frames)
    }

    override suspend fun searchIllusts(
        settings: PtiloSettings,
        query: String,
        sort: SearchSortType,
        offset: Int,
        cursor: String?
    ) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/search/illust".toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("word", query)
            .addQueryParameter("sort", sort.apiValue)
            .addQueryParameter("search_target", "partial_match_for_tags")
            .addQueryParameter("offset", offset.toString())
            .build().toString()
        parseIllustList(getJson(settings, url))
    }

    override suspend fun searchNovels(
        settings: PtiloSettings,
        query: String,
        sort: SearchSortType,
        offset: Int,
        cursor: String?
    ) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/search/novel".toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("word", query)
            .addQueryParameter("sort", sort.apiValue)
            .addQueryParameter("search_target", "partial_match_for_tags")
            .addQueryParameter("offset", offset.toString())
            .build().toString()
        parseNovelList(getJson(settings, url))
    }

    override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int) = withContext(Dispatchers.IO) {
        val url = "$apiHost/v1/search/user".toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("word", query)
            .addQueryParameter("offset", offset.toString())
            .build().toString()
        val obj = getJson(settings, url)
        val previews = obj["user_previews"]?.jsonArray ?: JsonArray(emptyList())
        val users = previews.mapNotNull { it.jsonObject["user"]?.jsonObject?.let(::parseUser) }
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        PagedItems(users, next)
    }

    override suspend fun getUserDetail(settings: PtiloSettings, userId: Long) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v1/user/detail?user_id=$userId")
        val userObj = obj["user"]?.jsonObject ?: throw IOException("User #$userId not found")
        val profileObj = obj["profile"]?.jsonObject
        val user = parseUser(userObj)
        org.ptilo.core.contracts.UserDetailDto(
            id = user.id,
            name = user.name,
            account = user.account,
            avatarUrl = user.avatarUrl,
            comment = userObj["comment"]?.jsonPrimitive?.content.orEmpty(),
            isFollowed = user.isFollowed,
            totalIllusts = profileObj?.get("total_illusts")?.jsonPrimitive?.intOrNull ?: 0,
            totalManga = profileObj?.get("total_manga")?.jsonPrimitive?.intOrNull ?: 0,
            totalNovels = profileObj?.get("total_novels")?.jsonPrimitive?.intOrNull ?: 0,
            totalFollowUsers = profileObj?.get("total_follow_users")?.jsonPrimitive?.intOrNull ?: 0
        )
    }

    override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) = withContext(Dispatchers.IO) {
        postForm(
            settings,
            "$apiHost/v1/user/follow/add",
            FormBody.Builder().add("user_id", userId.toString()).add("restrict", restrict).build()
        )
    }

    override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) = withContext(Dispatchers.IO) {
        postForm(
            settings,
            "$apiHost/v1/user/follow/delete",
            FormBody.Builder().add("user_id", userId.toString()).build()
        )
    }

    override suspend fun getUserFollowing(
        settings: PtiloSettings,
        userId: Long,
        restrict: String,
        offset: Int,
        cursor: String?
    ) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/following".toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("user_id", userId.toString())
            .addQueryParameter("restrict", restrict)
            .addQueryParameter("offset", offset.toString())
            .build().toString()
        val obj = getJson(settings, url)
        val previews = obj["user_previews"]?.jsonArray ?: JsonArray(emptyList())
        val users = previews.mapNotNull { it.jsonObject["user"]?.jsonObject?.let(::parseUser) }
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        PagedItems(users, next)
    }

    override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/illusts?user_id=$userId&type=illust&offset=$offset"
        parseIllustList(getJson(settings, url))
    }

    override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) = withContext(Dispatchers.IO) {
        postForm(settings, "$apiHost/v2/illust/bookmark/add", FormBody.Builder().add("illust_id", illustId.toString()).add("restrict", restrict).build())
    }

    override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) = withContext(Dispatchers.IO) {
        postForm(settings, "$apiHost/v1/illust/bookmark/delete", FormBody.Builder().add("illust_id", illustId.toString()).build())
    }

    override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?) = withContext(Dispatchers.IO) {
        val url = buildString {
            append("$apiHost/v1/user/bookmarks/illust?user_id=$userId&restrict=public")
            if (maxBookmarkId != null) append("&max_bookmark_id=$maxBookmarkId")
        }
        parseIllustList(getJson(settings, url))
    }

    override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v1/novel/detail?novel_id=$novelId")
        parseNovel(obj["novel"]?.jsonObject ?: throw IOException("Novel #$novelId not found"))
    }

    override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long) = withContext(Dispatchers.IO) {
        val detail = getNovelDetail(settings, novelId)
        val obj = getJson(settings, "$apiHost/v1/novel/text?novel_id=$novelId")
        NovelContent(
            novelId = novelId,
            title = detail.title,
            authorName = detail.user.name,
            text = obj["novel_text"]?.jsonPrimitive?.content.orEmpty(),
            prevNovelId = obj["series_prev"]?.jsonObject?.get("id")?.jsonPrimitive?.longOrNull,
            nextNovelId = obj["series_next"]?.jsonObject?.get("id")?.jsonPrimitive?.longOrNull,
            isBookmarked = detail.isBookmarked,
            seriesId = detail.seriesId,
            seriesTitle = detail.seriesTitle
        )
    }

    override suspend fun addNovelBookmark(settings: PtiloSettings, novelId: Long, restrict: String) = withContext(Dispatchers.IO) {
        postForm(
            settings,
            "$apiHost/v2/novel/bookmark/add",
            FormBody.Builder().add("novel_id", novelId.toString()).add("restrict", restrict).build()
        )
    }

    override suspend fun deleteNovelBookmark(settings: PtiloSettings, novelId: Long) = withContext(Dispatchers.IO) {
        postForm(
            settings,
            "$apiHost/v1/novel/bookmark/delete",
            FormBody.Builder().add("novel_id", novelId.toString()).build()
        )
    }

    override suspend fun getUserBookmarkNovels(settings: PtiloSettings, userId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/bookmarks/novel?user_id=$userId&restrict=public"
        parseNovelList(getJson(settings, url))
    }

    override suspend fun getNovelMarkers(settings: PtiloSettings, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v2/novel/markers"
        val obj = getJson(settings, url)
        val arr = obj["marked_novels"]?.jsonArray ?: JsonArray(emptyList())
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        val items = arr.mapNotNull { el ->
            val o = el.jsonObject
            val novelObj = o["novel"]?.jsonObject ?: return@mapNotNull null
            val markerObj = o["novel_marker"]?.jsonObject ?: return@mapNotNull null
            val novel = parseNovel(novelObj)
            val marker = org.ptilo.core.domain.NovelMarker(
                novelId = novel.id,
                page = markerObj["page"]?.jsonPrimitive?.intOrNull ?: 1,
                isCancelled = markerObj["is_cancelled"]?.jsonPrimitive?.booleanOrNull ?: false
            )
            org.ptilo.core.domain.MarkedNovel(novel = novel, marker = marker)
        }
        PagedItems(items, next)
    }

    override suspend fun addNovelMarker(settings: PtiloSettings, novelId: Long, page: Int) = withContext(Dispatchers.IO) {
        postForm(
            settings,
            "$apiHost/v1/novel/marker/add",
            FormBody.Builder().add("novel_id", novelId.toString()).add("page", page.toString()).build()
        )
    }

    override suspend fun deleteNovelMarker(settings: PtiloSettings, novelId: Long) = withContext(Dispatchers.IO) {
        postForm(
            settings,
            "$apiHost/v1/novel/marker/delete",
            FormBody.Builder().add("novel_id", novelId.toString()).build()
        )
    }

    override suspend fun getIllustSeries(settings: PtiloSettings, seriesId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/illust/series?illust_series_id=$seriesId"
        val obj = getJson(settings, url)
        val detail = obj["illust_series_detail"]?.jsonObject
        val user = detail?.get("user")?.jsonObject?.let(::parseUser) ?: PixivUser()
        val paged = parseIllustList(obj)
        org.ptilo.core.contracts.IllustSeriesDetailDto(
            id = detail?.get("id")?.jsonPrimitive?.longOrNull ?: seriesId,
            title = detail?.get("title")?.jsonPrimitive?.content.orEmpty(),
            caption = detail?.get("caption")?.jsonPrimitive?.content.orEmpty(),
            total = detail?.get("series_work_count")?.jsonPrimitive?.intOrNull ?: paged.items.size,
            authorId = user.id,
            authorName = user.name,
            illusts = paged.items.map { il ->
                org.ptilo.core.contracts.IllustSummaryDto(
                    id = il.id,
                    title = il.title,
                    authorId = il.user.id,
                    authorName = il.user.name,
                    width = il.width,
                    height = il.height,
                    pageCount = il.pageCount,
                    totalBookmarks = il.totalBookmarks,
                    totalViews = il.totalViews,
                    isBookmarked = il.isBookmarked,
                    isAi = il.isAi,
                    isR18 = il.isR18,
                    tags = il.tags.map { it.translatedName ?: it.name }.filter { it.isNotBlank() },
                    previewUrl = il.previewUrl,
                    seriesId = il.seriesId ?: seriesId,
                    seriesTitle = il.seriesTitle ?: detail?.get("title")?.jsonPrimitive?.content,
                    type = il.type
                )
            },
            nextCursor = paged.nextCursor
        )
    }

    override suspend fun getNovelSeries(settings: PtiloSettings, seriesId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v2/novel/series?series_id=$seriesId"
        val obj = getJson(settings, url)
        val detail = obj["novel_series_detail"]?.jsonObject
        val user = detail?.get("user")?.jsonObject?.let(::parseUser) ?: PixivUser()
        val paged = parseNovelList(obj)
        org.ptilo.core.contracts.NovelSeriesDetailDto(
            id = detail?.get("id")?.jsonPrimitive?.longOrNull ?: seriesId,
            title = detail?.get("title")?.jsonPrimitive?.content.orEmpty(),
            caption = detail?.get("caption")?.jsonPrimitive?.content.orEmpty(),
            total = detail?.get("content_count")?.jsonPrimitive?.intOrNull ?: paged.items.size,
            totalCharacters = detail?.get("total_character_count")?.jsonPrimitive?.intOrNull ?: 0,
            authorId = user.id,
            authorName = user.name,
            novels = paged.items.map { n ->
                org.ptilo.core.contracts.NovelSummaryDto(
                    id = n.id,
                    title = n.title,
                    authorId = n.user.id,
                    authorName = n.user.name,
                    textLength = n.textLength,
                    totalBookmarks = n.totalBookmarks,
                    isBookmarked = n.isBookmarked,
                    seriesId = n.seriesId ?: seriesId,
                    seriesTitle = n.seriesTitle ?: detail?.get("title")?.jsonPrimitive?.content,
                    tags = n.tags.map { it.translatedName ?: it.name }.filter { it.isNotBlank() }
                )
            },
            nextCursor = paged.nextCursor
        )
    }

    override suspend fun getTrendingIllustTags(settings: PtiloSettings) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v1/trending-tags/illust")
        val arr = obj["trend_tags"]?.jsonArray ?: JsonArray(emptyList())
        arr.mapNotNull { el ->
            val t = el.jsonObject
            val tag = t["tag"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val translated = t["translated_name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
            val preview = t["illust"]?.jsonObject?.get("image_urls")?.jsonObject?.get("square_medium")?.jsonPrimitive?.content.orEmpty()
            org.ptilo.core.contracts.TrendingTagDto(tag = tag, translatedName = translated, previewUrl = preview)
        }
    }

    override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v3/illust/comments?illust_id=$illustId")
        val arr = obj["comments"]?.jsonArray ?: JsonArray(emptyList())
        arr.map { el ->
            val c = el.jsonObject
            val userObj = c["user"]?.jsonObject
            org.ptilo.core.contracts.IllustCommentDto(
                id = c["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                comment = c["comment"]?.jsonPrimitive?.content.orEmpty(),
                date = c["date"]?.jsonPrimitive?.content.orEmpty(),
                userId = userObj?.get("id")?.jsonPrimitive?.longOrNull ?: 0L,
                userName = userObj?.get("name")?.jsonPrimitive?.content ?: "Pixiv User",
                userAvatarUrl = userObj?.get("profile_image_urls")?.jsonObject?.get("medium")?.jsonPrimitive?.content.orEmpty()
            )
        }
    }

    override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) = withContext(Dispatchers.IO) {
        postForm(
            settings,
            "$apiHost/v1/illust/comment/add",
            FormBody.Builder()
                .add("illust_id", illustId.toString())
                .add("comment", comment.trim())
                .build()
        )
    }

    private fun parseIllustList(obj: JsonObject): PagedItems<PixivIllust> {
        val arr = obj["illusts"]?.jsonArray ?: JsonArray(emptyList())
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        return PagedItems(arr.map { parseIllust(it.jsonObject) }, next)
    }

    private fun parseIllust(obj: JsonObject): PixivIllust {
        val imgs = obj["image_urls"]?.jsonObject
        val preview = imgs?.get("medium")?.jsonPrimitive?.content ?: imgs?.get("square_medium")?.jsonPrimitive?.content ?: ""
        val large = imgs?.get("large")?.jsonPrimitive?.content ?: preview
        val metaPages = obj["meta_pages"]?.jsonArray
        val pages = if (metaPages != null && metaPages.isNotEmpty()) {
            metaPages.mapNotNull { page ->
                val pImgs = page.jsonObject["image_urls"]?.jsonObject
                pImgs?.get("original")?.jsonPrimitive?.content ?: pImgs?.get("large")?.jsonPrimitive?.content
            }
        } else {
            val single = obj["meta_single_page"]?.jsonObject?.get("original_image_url")?.jsonPrimitive?.content
            listOfNotNull(single ?: large.takeIf { it.isNotBlank() })
        }
        val tags = obj["tags"]?.jsonArray?.map {
            val t = it.jsonObject
            PixivTag(t["name"]?.jsonPrimitive?.content.orEmpty(), t["translated_name"]?.jsonPrimitive?.content?.takeIf { s -> s != "null" })
        } ?: emptyList()
        val series = obj["series"]?.let { el -> runCatching { el.jsonObject }.getOrNull() }

        return PixivIllust(
            id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
            title = obj["title"]?.jsonPrimitive?.content.orEmpty(),
            type = obj["type"]?.jsonPrimitive?.content ?: "illust",
            caption = obj["caption"]?.jsonPrimitive?.content.orEmpty(),
            user = obj["user"]?.jsonObject?.let(::parseUser) ?: PixivUser(),
            tags = tags,
            previewUrl = preview,
            largeUrl = large,
            pageUrls = pages,
            width = obj["width"]?.jsonPrimitive?.intOrNull ?: 0,
            height = obj["height"]?.jsonPrimitive?.intOrNull ?: 0,
            pageCount = obj["page_count"]?.jsonPrimitive?.intOrNull ?: 1,
            totalBookmarks = obj["total_bookmarks"]?.jsonPrimitive?.intOrNull ?: 0,
            totalViews = obj["total_view"]?.jsonPrimitive?.intOrNull ?: 0,
            isBookmarked = obj["is_bookmarked"]?.jsonPrimitive?.booleanOrNull ?: false,
            xRestrict = obj["x_restrict"]?.jsonPrimitive?.intOrNull ?: 0,
            illustAiType = obj["illust_ai_type"]?.jsonPrimitive?.intOrNull ?: 0,
            seriesId = series?.get("id")?.jsonPrimitive?.longOrNull,
            seriesTitle = series?.get("title")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        )
    }

    private fun parseNovelList(obj: JsonObject): PagedItems<PixivNovel> {
        val arr = obj["novels"]?.jsonArray ?: JsonArray(emptyList())
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        return PagedItems(arr.map { parseNovel(it.jsonObject) }, next)
    }

    private fun parseNovel(obj: JsonObject): PixivNovel {
        val series = obj["series"]?.jsonObject
        val tags = obj["tags"]?.jsonArray?.map {
            val t = it.jsonObject
            PixivTag(t["name"]?.jsonPrimitive?.content.orEmpty(), t["translated_name"]?.jsonPrimitive?.content?.takeIf { s -> s != "null" })
        } ?: emptyList()
        return PixivNovel(
            id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
            title = obj["title"]?.jsonPrimitive?.content.orEmpty(),
            caption = obj["caption"]?.jsonPrimitive?.content.orEmpty(),
            user = obj["user"]?.jsonObject?.let(::parseUser) ?: PixivUser(),
            tags = tags,
            textLength = obj["text_length"]?.jsonPrimitive?.intOrNull ?: 0,
            totalBookmarks = obj["total_bookmarks"]?.jsonPrimitive?.intOrNull ?: 0,
            isBookmarked = obj["is_bookmarked"]?.jsonPrimitive?.booleanOrNull ?: false,
            seriesId = series?.get("id")?.jsonPrimitive?.longOrNull,
            seriesTitle = series?.get("title")?.jsonPrimitive?.content?.takeIf { it != "null" }
        )
    }

    private fun parseUser(obj: JsonObject) = PixivUser(
        id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
        name = obj["name"]?.jsonPrimitive?.content.orEmpty(),
        account = obj["account"]?.jsonPrimitive?.content.orEmpty(),
        avatarUrl = obj["profile_image_urls"]?.jsonObject?.get("medium")?.jsonPrimitive?.content.orEmpty(),
        isFollowed = obj["is_followed"]?.jsonPrimitive?.booleanOrNull ?: false
    )

    override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long): org.ptilo.core.domain.UgoiraMetadata? = withContext(Dispatchers.IO) {
        runCatching {
            val json = getJson(settings, "$apiHost/v1/ugoira/metadata?illust_id=$illustId")
            val metaObj = json["ugoira_metadata"]?.jsonObject ?: return@withContext null
            val zipUrl = metaObj["zip_urls"]?.jsonObject?.get("medium")?.jsonPrimitive?.content
                ?: metaObj["zip_urls"]?.jsonObject?.get("original")?.jsonPrimitive?.content.orEmpty()
            val frames = metaObj["frames"]?.jsonArray?.map { el ->
                val obj = el.jsonObject
                org.ptilo.core.domain.UgoiraFrame(
                    file = obj["file"]?.jsonPrimitive?.content.orEmpty(),
                    delay = obj["delay"]?.jsonPrimitive?.intOrNull ?: 100
                )
            } ?: emptyList()
            org.ptilo.core.domain.UgoiraMetadata(zipUrl = zipUrl, frames = frames)
        }.getOrNull()
    }
}
