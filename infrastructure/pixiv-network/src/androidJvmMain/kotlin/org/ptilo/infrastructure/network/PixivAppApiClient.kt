package org.ptilo.infrastructure.network

import org.ptilo.infrastructure.network.shaft.*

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
import org.ptilo.core.domain.PresetCollectionGateway
import org.ptilo.core.domain.PresetCollectionPage
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.toWorkTagDetails
import java.io.IOException

class PixivAppApiClient(
    private val accountRepository: AccountRepository,
    private val authGateway: AuthGateway
) : PixivGateway, PresetCollectionGateway, org.ptilo.core.domain.mirror.BookmarkMirrorGateway {

    private val apiHost = "https://app-api.pixiv.net"
    private val json = Json { ignoreUnknownKeys = true }
    private val refreshLock = Any()

    private fun getText(settings: PtiloSettings, url: String, boundAccount: org.ptilo.core.domain.AccountSession? = null): String {
        val client = createClient(settings, boundAccount)
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("API HTTP ${resp.code}: ${body.take(160)}")
            return body
        }
    }

    private fun getJson(settings: PtiloSettings, url: String, boundAccount: org.ptilo.core.domain.AccountSession? = null): JsonObject {
        return json.parseToJsonElement(getText(settings, url, boundAccount)).jsonObject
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

    private fun createClient(settings: PtiloSettings, boundAccount: org.ptilo.core.domain.AccountSession? = null) = PixivNetworkFactory.createApiClient(
        settings = settings,
        bearerTokenProvider = { boundAccount?.accessToken ?: accountRepository.getActiveAccount()?.accessToken },
        onRefreshToken = {
            synchronized(refreshLock) {
                val active = boundAccount ?: accountRepository.getActiveAccount() ?: return@synchronized null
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

    override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?): PagedItems<PixivIllust> {
        // Freeze the requesting account before the IO dispatch; retries must not pick up a newly active account.
        val account = accountRepository.getActiveAccount()
        return withContext(Dispatchers.IO) {
            if (cursor != null) {
                val parsed = cursor.toHttpUrlOrNull()
                require(parsed != null && parsed.isHttps && parsed.host == "app-api.pixiv.net" &&
                    parsed.encodedPath == "/v1/illust/recommended" && parsed.username.isEmpty() && parsed.password.isEmpty()) {
                    "推荐分页地址无效，已保存的历史仍可离线查看"
                }
            }
            val url = cursor ?: "$apiHost/v1/illust/recommended?content_type=illust&include_ranking_illusts=true"
            parseIllustList(getJson(settings, url, account))
        }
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

    override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long) =
        PixivUgoiraMetadataLoader.fetch(settings, illustId) { getJson(settings, it) }

    override suspend fun searchIllusts(
        settings: PtiloSettings,
        query: String,
        sort: SearchSortType,
        offset: Int,
        cursor: String?
    ) = searchIllustsAdvanced(
        settings = settings,
        query = query,
        sort = sort,
        searchTarget = SearchTargetType.PARTIAL_MATCH_FOR_TAGS,
        startDate = null,
        endDate = null,
        offset = offset,
        cursor = cursor
    )

    override suspend fun searchIllustsAdvanced(
        settings: PtiloSettings,
        query: String,
        sort: SearchSortType,
        searchTarget: SearchTargetType,
        startDate: String?,
        endDate: String?,
        offset: Int,
        cursor: String?
    ) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/search/illust".toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("word", query)
            .addQueryParameter("sort", sort.apiValue)
            .addQueryParameter("search_target", searchTarget.apiValue)
            .addQueryParameter("offset", offset.toString())
            .apply {
                if (!startDate.isNullOrBlank()) addQueryParameter("start_date", startDate)
                if (!endDate.isNullOrBlank()) addQueryParameter("end_date", endDate)
            }
            .build().toString()
        parseIllustList(getJson(settings, url))
    }

    override suspend fun searchIllustsV3(
        settings: PtiloSettings,
        query: String,
        filter: ShaftSearchFilterV3,
        todayIso: String,
        offset: Int,
        cursor: String?
    ): PagedItems<PixivIllust> = withContext(Dispatchers.IO) {
        parseIllustList(searchV3Json(settings, query, filter, todayIso, offset, cursor, accountRepository.getActiveAccount()))
    }

    private suspend fun searchV3Json(settings: PtiloSettings, query: String, filter: ShaftSearchFilterV3,
        today: String, offset: Int, cursor: String?, account: org.ptilo.core.domain.AccountSession?, collect: Boolean = false): JsonObject {
        if (cursor != null) return if (collect) collectionJson(settings, cursor, checkNotNull(account)) else getJson(settings, cursor, account)
        val client = createClient(settings, account).newBuilder().apply {
            if (offset > 0) addInterceptor { chain ->
                val request = chain.request()
                val url = if (request.url.encodedPath == "/v1/search/illust") {
                    request.url.newBuilder().addQueryParameter("offset", offset.toString()).build()
                } else request.url
                chain.proceed(request.newBuilder().url(url).build())
            }
        }.build()
        return shaftIllustSearchApi(apiHost, client).search(query, filter, today, account?.isPremium == true).use { body ->
            json.parseToJsonElement(body.string()).jsonObject
        }
    }

    override suspend fun searchCollectionPage(accountId: Long, settings: PtiloSettings, query: String, filter: ShaftSearchFilterV3,
        today: String, cursor: String?): PresetCollectionPage = withContext(Dispatchers.IO) {
        val obj = collectionRequest { searchV3Json(settings, query.trim(), filter, today, 0, cursor, collectionAccount(accountId), true) }
        val works = obj["illusts"]?.jsonArray.orEmpty().mapNotNull { element ->
            val raw = element.jsonObject
            val work = parseIllust(raw)
            work.toCollectedWork(raw).takeIf { collectionMatches(work, it.bookmarks, filter, settings) }
        }
        PresetCollectionPage(works, obj["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank))
    }

    override suspend fun collectionWork(accountId: Long, settings: PtiloSettings, id: Long) = withContext(Dispatchers.IO) {
        val obj = collectionRequest { collectionJson(settings, "$apiHost/v1/illust/detail?illust_id=$id", collectionAccount(accountId)) }
        val raw = obj["illust"]?.jsonObject ?: throw org.ptilo.core.domain.PresetCollectionNetworkException(404)
        parseIllust(raw).toCollectedWork(raw)
    }

    private fun collectionAccount(id: Long) = accountRepository.getActiveAccount()?.takeIf { it.userId == id }
        ?: throw org.ptilo.core.domain.PresetCollectionNetworkException(401)

    private fun collectionJson(settings: PtiloSettings, url: String, account: org.ptilo.core.domain.AccountSession): JsonObject {
        val target = url.toHttpUrlOrNull()?.takeIf { it.isHttps && it.host == "app-api.pixiv.net" && it.port == 443 }
            ?: throw org.ptilo.core.domain.PresetCollectionNetworkException(400)
        createClient(settings, account).newCall(Request.Builder().url(target).build()).execute().use { response ->
            if (!response.isSuccessful) throw collectionHttpError(response.code, response.header("Retry-After"))
            return json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
        }
    }

    override suspend fun getSearchOptions(
        settings: PtiloSettings,
        word: String
    ): org.ptilo.core.domain.ShaftSearchOptionsResponse? = withContext(Dispatchers.IO) {
        shaftIllustSearchApi(apiHost, createClient(settings)).searchOptions(word.ifBlank { "pixiv" }).use { body ->
            json.decodeFromString(org.ptilo.core.domain.ShaftSearchOptionsResponse.serializer(), body.string())
        }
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
        parseUserDetailDto(getJson(settings, "$apiHost/v1/user/detail?user_id=$userId"), userId, ::parseUser)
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

    override suspend fun getUserManga(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/illusts?user_id=$userId&type=manga&offset=$offset"
        parseIllustList(getJson(settings, url))
    }

    override suspend fun getUserMangaSeries(settings: PtiloSettings, userId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        parseUserMangaSeriesPage(getJson(settings, cursor ?: "$apiHost/v1/user/illust-series?user_id=$userId"))
    }

    override suspend fun getUserNovelSeries(settings: PtiloSettings, userId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        parseUserNovelSeriesPage(getJson(settings, cursor ?: "$apiHost/v1/user/novel-series?user_id=$userId"))
    }

    override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) = withContext(Dispatchers.IO) {
        postForm(settings, "$apiHost/v2/illust/bookmark/add", FormBody.Builder().add("illust_id", illustId.toString()).add("restrict", restrict).build())
    }

    override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) = withContext(Dispatchers.IO) {
        postForm(settings, "$apiHost/v1/illust/bookmark/delete", FormBody.Builder().add("illust_id", illustId.toString()).build())
    }

    override suspend fun postLike(settings: PtiloSettings, illustId: Long) = withContext(Dispatchers.IO) {
        postForm(settings, "$apiHost/v1/illust/like", FormBody.Builder().add("illust_id", illustId.toString()).build())
    }

    override suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long?) = withContext(Dispatchers.IO) {
        val url = buildString {
            append("$apiHost/v1/user/bookmarks/illust?user_id=$userId&restrict=public")
            if (maxBookmarkId != null) append("&max_bookmark_id=$maxBookmarkId")
        }
        parseIllustList(getJson(settings, url))
    }

    override suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v2/novel/detail?novel_id=$novelId")
        parseNovel(obj["novel"]?.jsonObject ?: throw IOException("Novel #$novelId not found"))
    }

    override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long) = withContext(Dispatchers.IO) {
        val detail = runCatching { getNovelDetail(settings, novelId) }.getOrNull()
        val html = getText(settings, "$apiHost/webview/v2/novel?id=$novelId")
        val parsed = WebNovelHtmlParser.parse(html)
            ?: throw IOException("无法解析小说 #$novelId 正文内容")
        NovelContent(
            novelId = novelId,
            title = detail?.title?.takeIf { it.isNotBlank() } ?: parsed.title.orEmpty(),
            authorName = detail?.user?.name.orEmpty(),
            text = parsed.text,
            prevNovelId = parsed.prevNovelId,
            nextNovelId = parsed.nextNovelId,
            isBookmarked = detail?.isBookmarked ?: false,
            seriesId = detail?.seriesId ?: parsed.seriesId,
            seriesTitle = detail?.seriesTitle ?: parsed.seriesTitle,
            images = parsed.images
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

    override suspend fun fetchIllustBookmarksPage(
        settings: PtiloSettings,
        ownerUid: Long,
        restrict: org.ptilo.core.domain.mirror.MirrorRestrict,
        nextUrl: String?
    ) = PixivBookmarkMirrorFetcher.fetchIllustBookmarks(::createClient, settings, ownerUid, restrict, nextUrl)

    override suspend fun fetchNovelBookmarksPage(
        settings: PtiloSettings,
        ownerUid: Long,
        restrict: org.ptilo.core.domain.mirror.MirrorRestrict,
        nextUrl: String?
    ) = PixivBookmarkMirrorFetcher.fetchNovelBookmarks(::createClient, settings, ownerUid, restrict, nextUrl)

    override suspend fun fetchFollowingUsersPage(
        settings: PtiloSettings,
        ownerUid: Long,
        restrict: org.ptilo.core.domain.mirror.MirrorRestrict,
        nextUrl: String?
    ) = PixivBookmarkMirrorFetcher.fetchFollowingUsers(::createClient, settings, ownerUid, restrict, nextUrl)

    override suspend fun getUserBookmarkIllustsByTag(
        settings: PtiloSettings,
        userId: Long,
        restrict: String,
        tag: String,
        cursor: String?
    ) = withContext(Dispatchers.IO) {
        val url = cursor ?: buildString {
            append("$apiHost/v1/user/bookmarks/illust?user_id=$userId&restrict=$restrict")
            if (tag.isNotBlank()) append("&tag=${java.net.URLEncoder.encode(tag, "UTF-8")}")
        }
        val response = getJson(settings, url)
        require(response["illusts"] is JsonArray) { "插画收藏列表缺失" }
        parseIllustList(response)
    }

    override suspend fun getUserBookmarkNovelsByTag(
        settings: PtiloSettings,
        userId: Long,
        restrict: String,
        tag: String,
        cursor: String?
    ) = withContext(Dispatchers.IO) {
        val url = cursor ?: buildString {
            append("$apiHost/v1/user/bookmarks/novel?user_id=$userId&restrict=$restrict")
            if (tag.isNotBlank()) append("&tag=${java.net.URLEncoder.encode(tag, "UTF-8")}")
        }
        val response = getJson(settings, url)
        require(response["novels"] is JsonArray) { "小说收藏列表缺失" }
        parseNovelList(response)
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
                    tagDetails = il.tags.toWorkTagDetails(),
                    previewUrl = il.previewUrl,
                    pageUrls = il.pageUrls,
                    seriesId = il.seriesId ?: seriesId,
                    seriesTitle = il.seriesTitle ?: detail?.get("title")?.jsonPrimitive?.content,
                    type = il.type,
                    authorAvatarUrl = il.user.avatarUrl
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
                    tags = n.tags.map { it.translatedName ?: it.name }.filter { it.isNotBlank() },
                    tagDetails = n.tags.toWorkTagDetails(),
                    coverUrl = n.coverUrl,
                    caption = n.caption,
                    authorAvatarUrl = n.user.avatarUrl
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
            val work = t["illust"]?.jsonObject
            val preview = work?.get("image_urls")?.jsonObject?.get("square_medium")?.jsonPrimitive?.content.orEmpty()
            org.ptilo.core.contracts.TrendingTagDto(
                tag = tag, translatedName = translated, previewUrl = preview,
                workId = work?.get("id")?.jsonPrimitive?.longOrNull,
                workTitle = work?.get("title")?.jsonPrimitive?.content.orEmpty()
            )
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

    // ── 上游 Shaft 完整迁移扩展端点实现 ──

    override suspend fun getNewIllusts(settings: PtiloSettings, contentType: String, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/illust/new?filter=for_ios&content_type=$contentType"
        parseIllustList(getJson(settings, url))
    }

    override suspend fun getNewNovels(settings: PtiloSettings, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/novel/new"
        parseNovelList(getJson(settings, url))
    }

    override suspend fun getRecommendedNovels(settings: PtiloSettings, cursor: String?) =
        getNovelRecommendations(settings, cursor).page

    override suspend fun getNovelRecommendations(settings: PtiloSettings, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/novel/recommended?include_privacy_policy=true&filter=for_ios&include_ranking_novels=true"
        val response = getJson(settings, url)
        parseNovelRecommendations(response, firstPage = cursor == null, ::parseNovel)
    }

    override suspend fun getFollowingNovels(settings: PtiloSettings, restrict: String, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/novel/follow?restrict=$restrict"
        parseNovelList(getJson(settings, url))
    }

    override suspend fun getNovelRanking(settings: PtiloSettings, mode: String, date: String?, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: buildString {
            append("$apiHost/v1/novel/ranking?filter=for_ios&mode=$mode")
            if (!date.isNullOrBlank()) append("&date=$date")
        }
        parseNovelList(getJson(settings, url))
    }

    override suspend fun getNiceFriendIllusts(settings: PtiloSettings, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v2/illust/mypixiv"
        parseIllustList(getJson(settings, url))
    }

    override suspend fun getSpotlightArticles(settings: PtiloSettings, category: String, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/spotlight/articles?filter=for_ios&category=$category"
        val obj = getJson(settings, url)
        val arr = obj["spotlight_articles"]?.jsonArray ?: JsonArray(emptyList())
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        val items = arr.mapNotNull { el ->
            val a = el.jsonObject
            val id = a["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            org.ptilo.core.contracts.SpotlightArticleDto(
                id = id,
                title = a["title"]?.jsonPrimitive?.content.orEmpty(),
                category = a["category"]?.jsonPrimitive?.content.orEmpty(),
                subcategoryLabel = a["subcategory_label"]?.jsonPrimitive?.content.orEmpty(),
                publishDate = a["publish_date"]?.jsonPrimitive?.content.orEmpty(),
                thumbnailUrl = a["thumbnail"]?.jsonPrimitive?.content.orEmpty(),
                articleUrl = a["article_url"]?.jsonPrimitive?.content.orEmpty()
            )
        }
        PagedItems(items, next)
    }

    override suspend fun searchAutocomplete(settings: PtiloSettings, word: String) = withContext(Dispatchers.IO) {
        val url = "$apiHost/v2/search/autocomplete?merge_plain_keyword_results=true".toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("word", word)
            .build().toString()
        val obj = getJson(settings, url)
        val arr = obj["tags"]?.jsonArray ?: JsonArray(emptyList())
        arr.mapNotNull { el ->
            val t = el.jsonObject
            val name = t["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val tr = t["translated_name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
            org.ptilo.core.contracts.SearchAutocompleteTagDto(name = name, translatedName = tr)
        }
    }

    override suspend fun getTrendingNovelTags(settings: PtiloSettings) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v1/trending-tags/novel?filter=for_ios")
        val arr = obj["trend_tags"]?.jsonArray ?: JsonArray(emptyList())
        arr.mapNotNull { el ->
            val t = el.jsonObject
            val tag = t["tag"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val translated = t["translated_name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
            org.ptilo.core.contracts.TrendingTagDto(tag = tag, translatedName = translated, previewUrl = "")
        }
    }

    override suspend fun getUserFans(settings: PtiloSettings, userId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/follower?filter=for_ios&user_id=$userId"
        parseUserPreviewList(getJson(settings, url))
    }

    override suspend fun getUserPixivFriends(settings: PtiloSettings, userId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/mypixiv?filter=for_android&user_id=$userId"
        parseUserPreviewList(getJson(settings, url))
    }

    override suspend fun getRecommendedUsers(settings: PtiloSettings, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/recommended?filter=for_ios"
        parseUserPreviewList(getJson(settings, url))
    }

    override suspend fun getRelatedUsers(settings: PtiloSettings, seedUserId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/related?filter=for_android&seed_user_id=$seedUserId"
        parseUserPreviewList(getJson(settings, url))
    }

    override suspend fun getUserNovels(settings: PtiloSettings, userId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/novels?user_id=$userId"
        parseNovelList(getJson(settings, url))
    }

    override suspend fun addIllustBookmarkWithTags(settings: PtiloSettings, illustId: Long, restrict: String, tags: List<String>) = withContext(Dispatchers.IO) {
        val builder = FormBody.Builder().add("illust_id", illustId.toString()).add("restrict", restrict)
        tags.filter { it.isNotBlank() }.forEach { builder.add("tags[]", it) }
        postForm(settings, "$apiHost/v2/illust/bookmark/add", builder.build())
    }

    override suspend fun addNovelBookmarkWithTags(settings: PtiloSettings, novelId: Long, restrict: String, tags: List<String>) = withContext(Dispatchers.IO) {
        val builder = FormBody.Builder().add("novel_id", novelId.toString()).add("restrict", restrict)
        tags.filter { it.isNotBlank() }.forEach { builder.add("tags[]", it) }
        postForm(settings, "$apiHost/v2/novel/bookmark/add", builder.build())
    }

    override suspend fun getAllIllustBookmarkTags(settings: PtiloSettings, userId: Long, restrict: String, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/bookmark-tags/illust?user_id=$userId&restrict=$restrict"
        parseBookmarkTagsPage(getJson(settings, url))
    }

    override suspend fun getAllNovelBookmarkTags(settings: PtiloSettings, userId: Long, restrict: String, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/user/bookmark-tags/novel?user_id=$userId&restrict=$restrict"
        parseBookmarkTagsPage(getJson(settings, url))
    }

    override suspend fun getIllustBookmarkDetailTags(settings: PtiloSettings, illustId: Long) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v2/illust/bookmark/detail?illust_id=$illustId")
        val arr = obj["bookmark_detail"]?.jsonObject?.get("tags")?.jsonArray ?: JsonArray(emptyList())
        arr.mapNotNull { el ->
            val t = el.jsonObject
            val name = t["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            org.ptilo.core.contracts.BookmarkTagDto(
                name = name,
                isRegistered = t["is_registered"]?.jsonPrimitive?.booleanOrNull ?: false
            )
        }
    }

    override suspend fun getNovelBookmarkDetailTags(settings: PtiloSettings, novelId: Long) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v2/novel/bookmark/detail?novel_id=$novelId")
        val arr = obj["bookmark_detail"]?.jsonObject?.get("tags")?.jsonArray ?: JsonArray(emptyList())
        arr.mapNotNull { el ->
            val t = el.jsonObject
            val name = t["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            org.ptilo.core.contracts.BookmarkTagDto(
                name = name,
                isRegistered = t["is_registered"]?.jsonPrimitive?.booleanOrNull ?: false
            )
        }
    }

    override suspend fun getBookmarkSyncState(settings: PtiloSettings, type: String, id: Long) = withContext(Dispatchers.IO) {
        require(type == "illust" || type == "novel")
        parseBookmarkSyncState(getJson(settings, "$apiHost/v2/$type/bookmark/detail?${type}_id=$id"))
    }

    override suspend fun getWatchlistManga(settings: PtiloSettings, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/watchlist/manga"
        parseWatchlist(getJson(settings, url), "manga")
    }

    override suspend fun getWatchlistNovel(settings: PtiloSettings, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/watchlist/novel"
        parseWatchlist(getJson(settings, url), "novel")
    }

    override suspend fun addWatchlistManga(settings: PtiloSettings, seriesId: Long) = withContext(Dispatchers.IO) {
        postForm(settings, "$apiHost/v1/watchlist/manga/add", FormBody.Builder().add("series_id", seriesId.toString()).build())
    }

    override suspend fun deleteWatchlistManga(settings: PtiloSettings, seriesId: Long) = withContext(Dispatchers.IO) {
        postForm(settings, "$apiHost/v1/watchlist/manga/delete", FormBody.Builder().add("series_id", seriesId.toString()).build())
    }

    override suspend fun addWatchlistNovel(settings: PtiloSettings, seriesId: Long) = withContext(Dispatchers.IO) {
        postForm(settings, "$apiHost/v1/watchlist/novel/add", FormBody.Builder().add("series_id", seriesId.toString()).build())
    }

    override suspend fun deleteWatchlistNovel(settings: PtiloSettings, seriesId: Long) = withContext(Dispatchers.IO) {
        postForm(settings, "$apiHost/v1/watchlist/novel/delete", FormBody.Builder().add("series_id", seriesId.toString()).build())
    }

    override suspend fun getNovelComments(settings: PtiloSettings, novelId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v3/novel/comments?novel_id=$novelId"
        parseCommentPage(getJson(settings, url))
    }

    override suspend fun postNovelComment(settings: PtiloSettings, novelId: Long, comment: String, parentCommentId: Long?, stampId: Long?) = withContext(Dispatchers.IO) {
        val builder = FormBody.Builder().add("novel_id", novelId.toString()).add("comment", comment.trim())
        parentCommentId?.let { builder.add("parent_comment_id", it.toString()) }
        stampId?.let { builder.add("stamp_id", it.toString()) }
        postForm(settings, "$apiHost/v1/novel/comment/add", builder.build())
    }

    override suspend fun getCommentReplies(settings: PtiloSettings, type: String, commentId: Long, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v2/$type/comment/replies?comment_id=$commentId"
        parseCommentPage(getJson(settings, url))
    }

    override suspend fun deleteComment(settings: PtiloSettings, type: String, commentId: Long) = withContext(Dispatchers.IO) {
        postForm(settings, "$apiHost/v1/$type/comment/delete", FormBody.Builder().add("comment_id", commentId.toString()).build())
    }

    override suspend fun getCommentStamps(settings: PtiloSettings) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v1/stamps")
        val arr = obj["stamps"]?.jsonArray ?: JsonArray(emptyList())
        arr.mapNotNull { el ->
            val s = el.jsonObject
            val id = s["stamp_id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val url = s["stamp_url"]?.jsonPrimitive?.content.orEmpty()
            org.ptilo.core.contracts.CommentStampDto(stampId = id, stampUrl = url)
        }
    }

    override suspend fun getIllustReportTopics(settings: PtiloSettings) = withContext(Dispatchers.IO) {
        val obj = getJson(settings, "$apiHost/v1/illust/report/topic-list")
        val arr = obj["topics"]?.jsonArray ?: JsonArray(emptyList())
        arr.mapNotNull { el ->
            val t = el.jsonObject
            val id = t["topic_id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            org.ptilo.core.contracts.ReportTopicDto(
                topicId = id,
                name = t["name"]?.jsonPrimitive?.content.orEmpty(),
                description = t["description"]?.jsonPrimitive?.content.orEmpty()
            )
        }
    }

    override suspend fun postIllustReport(settings: PtiloSettings, illustId: Long, topicId: Int, description: String) = withContext(Dispatchers.IO) {
        postForm(
            settings,
            "$apiHost/v2/illust/report",
            FormBody.Builder()
                .add("illust_id", illustId.toString())
                .add("topic_id", topicId.toString())
                .add("description", description.trim())
                .build()
        )
    }

    override suspend fun getNotifications(settings: PtiloSettings, cursor: String?) = withContext(Dispatchers.IO) {
        val url = cursor ?: "$apiHost/v1/notification/list"
        val obj = getJson(settings, url)
        val arr = obj["notifications"]?.jsonArray ?: JsonArray(emptyList())
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        val items = arr.mapNotNull { el ->
            val n = el.jsonObject
            val id = n["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            org.ptilo.core.contracts.NotificationItemDto(
                id = id,
                title = n["title"]?.jsonPrimitive?.content.orEmpty(),
                message = n["message"]?.jsonPrimitive?.content.orEmpty(),
                createdAt = n["created_at"]?.jsonPrimitive?.content.orEmpty(),
                targetUrl = n["target_url"]?.jsonPrimitive?.content.orEmpty(),
                thumbnailUrl = n["thumbnail_url"]?.jsonPrimitive?.content.orEmpty()
            )
        }
        PagedItems(items, next)
    }

    private fun parseUserPreviewList(obj: JsonObject): PagedItems<PixivUser> {
        val previews = obj["user_previews"]?.jsonArray ?: JsonArray(emptyList())
        val users = previews.mapNotNull { it.jsonObject["user"]?.jsonObject?.let(::parseUser) }
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        return PagedItems(users, next)
    }

    private fun parseBookmarkTagsPage(obj: JsonObject): PagedItems<org.ptilo.core.contracts.BookmarkTagDto> {
        val arr = obj["bookmark_tags"]?.jsonArray ?: JsonArray(emptyList())
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        val items = arr.mapNotNull { el ->
            val t = el.jsonObject
            val name = t["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            org.ptilo.core.contracts.BookmarkTagDto(
                name = name,
                count = t["count"]?.jsonPrimitive?.intOrNull ?: 0
            )
        }
        return PagedItems(items, next)
    }

    private fun parseWatchlist(obj: JsonObject, contentType: String): PagedItems<org.ptilo.core.contracts.WatchlistSeriesDto> {
        val arr = obj["series"]?.jsonArray ?: JsonArray(emptyList())
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        val items = arr.mapNotNull { el ->
            val s = el.jsonObject
            val id = s["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val userObj = s["user"]?.jsonObject
            org.ptilo.core.contracts.WatchlistSeriesDto(
                id = id,
                title = s["title"]?.jsonPrimitive?.content.orEmpty(),
                maskText = s["mask_text"]?.jsonPrimitive?.content.orEmpty(),
                url = s["url"]?.jsonPrimitive?.content.orEmpty(),
                contentType = contentType,
                lastPublishedContentTitle = s["last_published_content_datetime"]?.jsonPrimitive?.content.orEmpty(),
                publishedContentCount = s["published_content_count"]?.jsonPrimitive?.intOrNull ?: 0,
                userId = userObj?.get("id")?.jsonPrimitive?.longOrNull ?: 0L,
                userName = userObj?.get("name")?.jsonPrimitive?.content.orEmpty()
            )
        }
        return PagedItems(items, next)
    }

    private fun parseCommentPage(obj: JsonObject): PagedItems<org.ptilo.core.contracts.IllustCommentDto> {
        val arr = obj["comments"]?.jsonArray ?: JsonArray(emptyList())
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        val items = arr.map { el ->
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
        return PagedItems(items, next)
    }

    private fun parseIllustList(obj: JsonObject): PagedItems<PixivIllust> {
        val arr = obj["illusts"]?.jsonArray ?: JsonArray(emptyList())
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        return PagedItems(arr.map { parseIllust(it.jsonObject) }, next)
    }

    private fun parseIllust(obj: JsonObject) = parseIllust(obj, ::parseUser)

    private fun parseNovelList(obj: JsonObject): PagedItems<PixivNovel> {
        val arr = obj["novels"]?.jsonArray ?: JsonArray(emptyList())
        val next = obj["next_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
        return PagedItems(arr.map { parseNovel(it.jsonObject) }, next)
    }

    private fun parseNovel(obj: JsonObject): PixivNovel {
        val series = obj["series"] as? JsonObject
        val imgs = obj["image_urls"] as? JsonObject
        val coverUrl = imgs?.get("medium")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
            ?: imgs?.get("large")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
            ?: imgs?.get("square_medium")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
            ?: ""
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
            seriesTitle = series?.get("title")?.jsonPrimitive?.content?.takeIf { it != "null" },
            coverUrl = coverUrl
        )
    }

    private fun parseUser(obj: JsonObject) = PixivUser(
        id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
        name = obj["name"]?.jsonPrimitive?.content.orEmpty(),
        account = obj["account"]?.jsonPrimitive?.content.orEmpty(),
        avatarUrl = obj["profile_image_urls"]?.jsonObject?.get("medium")?.jsonPrimitive?.content.orEmpty(),
        isFollowed = obj["is_followed"]?.jsonPrimitive?.booleanOrNull ?: false
    )
}
