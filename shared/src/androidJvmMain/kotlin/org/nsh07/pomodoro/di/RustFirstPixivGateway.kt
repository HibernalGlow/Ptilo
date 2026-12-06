package org.nsh07.pomodoro.di

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.SearchAutocompleteTagDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivTag
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.PresetCollectionGateway
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.UgoiraFrame
import org.ptilo.core.domain.UgoiraMetadata
import org.ptilo.core.domain.mirror.BookmarkMirrorGateway
import org.ptilo.infrastructure.network.PixivAppApiClient

/**
 * Rust-first [PixivGateway] replacing OkHttp for all core Pixiv App API endpoints via
 * `libptilo_engine` (`reqwest + rustls + DoH`), with explicit fallback logging and
 * strict-mode enforcement (`strictRustNoFallback`) to expose gaps without silent Kotlin fallback.
 */
class RustFirstPixivGateway(
    private val delegate: PixivAppApiClient
) : PixivGateway by delegate,
    BookmarkMirrorGateway by delegate,
    PresetCollectionGateway by delegate {

    // Gobley dispatch is synchronous; Reqwest must not block the Compose dispatcher.
    private suspend fun rustCall(method: String, params: JsonObject = buildJsonObject {}): JsonElement? =
        withContext(Dispatchers.IO) { PtiloRustEngineBridge.dispatchData(method, params) }

    private fun fallbackReason(cursor: String? = null): String = when {
        !PtiloRustEngineBridge.isAvailable -> "engine not loaded"
        cursor != null -> "cursor pagination not yet supported by Rust"
        else -> PtiloRustEngineBridge.lastError ?: "rust returned null/empty"
    }

    private suspend fun <T> readFeed(
        method: String,
        params: JsonObject = buildJsonObject {},
        decode: (JsonElement) -> T,
        fallback: suspend () -> T
    ): T {
        val bridge = PtiloRustEngineBridge
        val response = withContext(Dispatchers.IO) { bridge.dispatch(method, params) }
        if (response?.get("ok")?.jsonPrimitive?.booleanOrNull == true) {
            response["data"]?.let { return decode(it) }
        }
        // Use the error from this request, not the global diagnostic field shared by concurrent feeds.
        val reason = (response?.get("error") as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
            ?: if (bridge.isAvailable) "Rust returned no feed response" else "engine not loaded"
        return bridge.fallbackOrThrowSuspend(method, reason, fallback)
    }

    override suspend fun getWalkthroughIllusts(settings: PtiloSettings): PagedItems<PixivIllust> =
        readFeed("feed.walkthrough", decode = { parsePagedIllusts(it.jsonObject) }) {
            delegate.getWalkthroughIllusts(settings)
        }

    override suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String?): PagedItems<PixivIllust> =
        readFeed("feed.home", buildJsonObject { cursor?.let { put("cursor", it) } }, { parsePagedIllusts(it.jsonObject) }) {
            delegate.getRecommendedIllusts(settings, cursor)
        }

    override suspend fun getNewIllusts(settings: PtiloSettings, contentType: String, cursor: String?): PagedItems<PixivIllust> =
        readFeed("feed.new_illusts", buildJsonObject {
            put("contentType", contentType)
            cursor?.let { put("cursor", it) }
        }, { parsePagedIllusts(it.jsonObject) }) {
            delegate.getNewIllusts(settings, contentType, cursor)
        }

    override suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String, cursor: String?): PagedItems<PixivIllust> =
        readFeed("feed.following", buildJsonObject {
            put("restrict", restrict)
            cursor?.let { put("cursor", it) }
        }, { parsePagedIllusts(it.jsonObject) }) {
            delegate.getFollowingIllusts(settings, restrict, cursor)
        }

    override suspend fun getIllustRanking(
        settings: PtiloSettings,
        mode: String,
        date: String?,
        offset: Int,
        cursor: String?
    ): PagedItems<PixivIllust> =
        readFeed("ranking.feed", buildJsonObject {
            put("mode", mode)
            if (!date.isNullOrBlank()) put("date", date)
            if (offset > 0) put("offset", offset)
            cursor?.let { put("cursor", it) }
        }, { parsePagedIllusts(it.jsonObject) }) {
            delegate.getIllustRanking(settings, mode, date, offset, cursor)
        }

    override suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long): PixivIllust {
        rustCall("illustration.detail", buildJsonObject { put("illustId", illustId) })
            ?.jsonObject?.let { return parseIllust(it) }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("illustration.detail", fallbackReason()) {
            delegate.getIllustDetail(settings, illustId)
        }
    }

    override suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String?): PagedItems<PixivIllust> {
        if (cursor == null) {
            rustCall("illustration.related", buildJsonObject { put("illustId", illustId) })
                ?.jsonObject?.let { return parsePagedIllusts(it) }
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("illustration.related", fallbackReason(cursor)) {
            delegate.getRelatedIllusts(settings, illustId, cursor)
        }
    }

    override suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long): UgoiraMetadata {
        rustCall("illustration.ugoira_metadata", buildJsonObject { put("illustId", illustId) })
            ?.jsonObject?.let { obj ->
                val zipUrl = obj["zipUrl"]?.jsonPrimitive?.content.orEmpty()
                val frames = obj["frames"]?.jsonArray?.mapNotNull { f ->
                    val fo = f.jsonObject
                    UgoiraFrame(
                        file = fo["file"]?.jsonPrimitive?.content.orEmpty(),
                        delay = fo["delay"]?.jsonPrimitive?.intOrNull ?: 100
                    )
                }.orEmpty()
                if (zipUrl.isNotEmpty()) return UgoiraMetadata(zipUrl = zipUrl, frames = frames)
            }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("illustration.ugoira_metadata", fallbackReason()) {
            delegate.getUgoiraMetadata(settings, illustId)
        }
    }

    override suspend fun searchIllusts(
        settings: PtiloSettings,
        query: String,
        sort: SearchSortType,
        offset: Int,
        cursor: String?
    ): PagedItems<PixivIllust> {
        if (cursor == null) {
            rustCall("search.illustrations", buildJsonObject {
                put("query", query)
                put("sort", sort.apiValue)
                if (offset > 0) put("offset", offset)
            })?.jsonObject?.let { return parsePagedIllusts(it) }
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("search.illustrations", fallbackReason(cursor)) {
            delegate.searchIllusts(settings, query, sort, offset, cursor)
        }
    }

    override suspend fun searchIllustsAdvanced(
        settings: PtiloSettings,
        query: String,
        sort: SearchSortType,
        searchTarget: SearchTargetType,
        startDate: String?,
        endDate: String?,
        offset: Int,
        cursor: String?
    ): PagedItems<PixivIllust> {
        if (cursor == null) {
            rustCall("search.illustrations", buildJsonObject {
                put("query", query)
                put("sort", sort.apiValue)
                put("searchTarget", searchTarget.apiValue)
                if (!startDate.isNullOrBlank()) put("startDate", startDate)
                if (!endDate.isNullOrBlank()) put("endDate", endDate)
                if (offset > 0) put("offset", offset)
            })?.jsonObject?.let { return parsePagedIllusts(it) }
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("search.illustrations.advanced", fallbackReason(cursor)) {
            delegate.searchIllustsAdvanced(settings, query, sort, searchTarget, startDate, endDate, offset, cursor)
        }
    }

    override suspend fun searchNovels(
        settings: PtiloSettings,
        query: String,
        sort: SearchSortType,
        offset: Int,
        cursor: String?
    ): PagedItems<PixivNovel> {
        if (cursor == null) {
            rustCall("search.novels", buildJsonObject {
                put("query", query)
                if (offset > 0) put("offset", offset)
            })?.jsonObject?.let { return parsePagedNovels(it) }
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("search.novels", fallbackReason(cursor)) {
            delegate.searchNovels(settings, query, sort, offset, cursor)
        }
    }

    override suspend fun searchUsers(settings: PtiloSettings, query: String, offset: Int): PagedItems<PixivUser> {
        rustCall("search.users", buildJsonObject {
            put("query", query)
            if (offset > 0) put("offset", offset)
        })?.jsonObject?.let { obj ->
            val users = obj["items"]?.jsonArray?.map { elem ->
                val u = elem.jsonObject
                PixivUser(
                    id = u["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                    name = u["name"]?.jsonPrimitive?.content.orEmpty(),
                    account = u["account"]?.jsonPrimitive?.content.orEmpty(),
                    isFollowed = u["isFollowed"]?.jsonPrimitive?.booleanOrNull ?: false
                )
            }.orEmpty()
            return PagedItems(items = users, nextCursor = obj["nextCursor"]?.jsonPrimitive?.content)
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("search.users", fallbackReason()) {
            delegate.searchUsers(settings, query, offset)
        }
    }

    override suspend fun searchAutocomplete(settings: PtiloSettings, word: String): List<SearchAutocompleteTagDto> {
        rustCall("search.autocomplete", buildJsonObject { put("word", word) })
            ?.jsonArray?.let { arr ->
                return arr.map { elem ->
                    val o = elem.jsonObject
                    SearchAutocompleteTagDto(
                        name = o["name"]?.jsonPrimitive?.content.orEmpty(),
                        translatedName = o["translatedName"]?.jsonPrimitive?.content
                    )
                }
            }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("search.autocomplete", fallbackReason()) {
            delegate.searchAutocomplete(settings, word)
        }
    }

    override suspend fun getTrendingIllustTags(settings: PtiloSettings): List<TrendingTagDto> =
        readFeed("search.trending_tags", decode = { response ->
            response.jsonArray.map { elem ->
                val o = elem.jsonObject
                TrendingTagDto(
                    tag = o["tag"]?.jsonPrimitive?.contentOrNull ?: o["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    translatedName = o["translatedName"]?.jsonPrimitive?.contentOrNull,
                    previewUrl = o["previewUrl"]?.jsonPrimitive?.contentOrNull
                        ?: o["illustCoverUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
            }
        }) {
            delegate.getTrendingIllustTags(settings)
        }

    override suspend fun getSpotlightArticles(settings: PtiloSettings, category: String, cursor: String?): PagedItems<SpotlightArticleDto> {
        if (cursor == null) {
            rustCall("spotlight.articles", buildJsonObject { put("category", category) })
                ?.jsonObject?.let { obj ->
                    val items = obj["items"]?.jsonArray?.map { elem ->
                        val o = elem.jsonObject
                        SpotlightArticleDto(
                            id = o["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                            title = o["title"]?.jsonPrimitive?.content.orEmpty(),
                            thumbnailUrl = o["thumbnailUrl"]?.jsonPrimitive?.content
                                ?: o["thumbnail"]?.jsonPrimitive?.content.orEmpty(),
                            articleUrl = o["articleUrl"]?.jsonPrimitive?.content.orEmpty(),
                            category = o["category"]?.jsonPrimitive?.content.orEmpty(),
                            publishDate = o["publishDate"]?.jsonPrimitive?.content.orEmpty()
                        )
                    }.orEmpty()
                    return PagedItems(items = items, nextCursor = obj["nextCursor"]?.jsonPrimitive?.content)
                }
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("spotlight.articles", fallbackReason(cursor)) {
            delegate.getSpotlightArticles(settings, category, cursor)
        }
    }

    override suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String) {
        if (rustCall("bookmark.add", buildJsonObject { put("illustId", illustId); put("restrict", restrict) }) != null) return
        PtiloRustEngineBridge.fallbackOrThrowSuspend("bookmark.add", fallbackReason()) {
            delegate.addIllustBookmark(settings, illustId, restrict)
        }
    }

    override suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long) {
        if (rustCall("bookmark.remove", buildJsonObject { put("illustId", illustId) }) != null) return
        PtiloRustEngineBridge.fallbackOrThrowSuspend("bookmark.remove", fallbackReason()) {
            delegate.deleteIllustBookmark(settings, illustId)
        }
    }

    override suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String) {
        if (rustCall("user.follow", buildJsonObject { put("userId", userId); put("restrict", restrict) }) != null) return
        PtiloRustEngineBridge.fallbackOrThrowSuspend("user.follow", fallbackReason()) {
            delegate.followUser(settings, userId, restrict)
        }
    }

    override suspend fun unfollowUser(settings: PtiloSettings, userId: Long) {
        if (rustCall("user.unfollow", buildJsonObject { put("userId", userId) }) != null) return
        PtiloRustEngineBridge.fallbackOrThrowSuspend("user.unfollow", fallbackReason()) {
            delegate.unfollowUser(settings, userId)
        }
    }

    override suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?): PagedItems<PixivIllust> {
        if (cursor == null) {
            rustCall("user.illustrations", buildJsonObject {
                put("userId", userId)
                if (offset > 0) put("offset", offset)
            })?.jsonObject?.let { return parsePagedIllusts(it) }
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("user.illustrations", fallbackReason(cursor)) {
            delegate.getUserIllusts(settings, userId, offset, cursor)
        }
    }

    override suspend fun getUserManga(settings: PtiloSettings, userId: Long, offset: Int, cursor: String?): PagedItems<PixivIllust> {
        if (cursor == null) {
            rustCall("user.manga", buildJsonObject {
                put("userId", userId)
                if (offset > 0) put("offset", offset)
            })?.jsonObject?.let { return parsePagedIllusts(it) }
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("user.manga", fallbackReason(cursor)) {
            delegate.getUserManga(settings, userId, offset, cursor)
        }
    }

    override suspend fun getUserNovels(settings: PtiloSettings, userId: Long, cursor: String?): PagedItems<PixivNovel> {
        if (cursor == null) {
            rustCall("user.novels", buildJsonObject { put("userId", userId) })
                ?.jsonObject?.let { return parsePagedNovels(it) }
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("user.novels", fallbackReason(cursor)) {
            delegate.getUserNovels(settings, userId, cursor)
        }
    }

    override suspend fun getRecommendedNovels(settings: PtiloSettings, cursor: String?): PagedItems<PixivNovel> {
        if (cursor == null) {
            rustCall("novel.recommended")?.jsonObject?.let { return parsePagedNovels(it) }
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("novel.recommended", fallbackReason(cursor)) {
            delegate.getRecommendedNovels(settings, cursor)
        }
    }

    override suspend fun getFollowingNovels(settings: PtiloSettings, restrict: String, cursor: String?): PagedItems<PixivNovel> {
        if (cursor == null) {
            rustCall("novel.following", buildJsonObject { put("restrict", restrict) })
                ?.jsonObject?.let { return parsePagedNovels(it) }
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("novel.following", fallbackReason(cursor)) {
            delegate.getFollowingNovels(settings, restrict, cursor)
        }
    }

    override suspend fun getNovelContent(settings: PtiloSettings, novelId: Long): NovelContent {
        rustCall("novel.read", buildJsonObject { put("novelId", novelId) })
            ?.jsonObject?.let { it.toNovelContent(novelId) }?.let { return it }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("novel.read", fallbackReason()) {
            delegate.getNovelContent(settings, novelId)
        }
    }

    override suspend fun getIllustComments(settings: PtiloSettings, illustId: Long): List<IllustCommentDto> {
        rustCall("illustration.comments", buildJsonObject { put("illustId", illustId) })
            ?.jsonArray?.let { comments -> return comments.map { it.jsonObject.toIllustComment() } }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("illustration.comments", fallbackReason()) {
            delegate.getIllustComments(settings, illustId)
        }
    }

    override suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String) {
        if (rustCall("illustration.comment.add", buildJsonObject { put("illustId", illustId); put("comment", comment) }) != null) return
        PtiloRustEngineBridge.fallbackOrThrowSuspend("illustration.comment.add", fallbackReason()) {
            delegate.postIllustComment(settings, illustId, comment)
        }
    }

    override suspend fun getUserDetail(settings: PtiloSettings, userId: Long): UserDetailDto {
        rustCall("user.detail", buildJsonObject { put("userId", userId) })
            ?.takeUnless { it is JsonNull }
            ?.jsonObject
            ?.let { o ->
                val id = o["id"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull ?: 0L
                if (id > 0L) {
                    return UserDetailDto(
                        id = id,
                        name = o.str("name"),
                        account = o.str("account"),
                        avatarUrl = o.str("avatarUrl"),
                        comment = o.str("comment"),
                        isFollowed = o.bool("isFollowed"),
                        totalIllusts = o.int("totalIllusts"),
                        totalManga = o.int("totalManga"),
                        totalNovels = o.int("totalNovels"),
                        totalFollowUsers = o.int("totalFollowUsers"),
                        totalIllustBookmarksPublic = o.int("totalIllustBookmarksPublic"),
                        backgroundImageUrl = o.str("backgroundImageUrl"),
                        region = o.str("region"),
                        webpage = o.str("webpage"),
                        twitterAccount = o.str("twitterAccount"),
                        isPremium = o.bool("isPremium")
                    )
                }
            }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend("user.detail", fallbackReason()) {
            delegate.getUserDetail(settings, userId)
        }
    }

    private fun JsonObject.str(key: String): String =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun JsonObject.int(key: String): Int =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.intOrNull ?: 0

    private fun JsonObject.bool(key: String): Boolean =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.booleanOrNull ?: false

    private fun parsePagedIllusts(obj: JsonObject): PagedItems<PixivIllust> {
        val items = obj["items"]?.jsonArray?.map { parseIllust(it.jsonObject) }.orEmpty()
        return PagedItems(items = items, nextCursor = obj["nextCursor"]?.jsonPrimitive?.contentOrNull)
    }

    private fun parseIllust(o: JsonObject): PixivIllust {
        val pageUrls = (o["pageUrls"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content }.orEmpty()
        val tags = (o["tagDetails"] as? JsonArray)?.map { t ->
            val to = t.jsonObject
            PixivTag(
                name = to["name"]?.jsonPrimitive?.content.orEmpty(),
                translatedName = to["translatedName"]?.jsonPrimitive?.contentOrNull
            )
        } ?: (o["tags"] as? JsonArray)?.map { PixivTag(name = it.jsonPrimitive.content) }.orEmpty()
        return PixivIllust(
            id = o["id"]?.jsonPrimitive?.longOrNull ?: 0L,
            title = o["title"]?.jsonPrimitive?.content.orEmpty(),
            type = o["type"]?.jsonPrimitive?.content ?: "illust",
            caption = o["caption"]?.jsonPrimitive?.content.orEmpty(),
            user = PixivUser(
                id = o["authorId"]?.jsonPrimitive?.longOrNull ?: 0L,
                name = o["authorName"]?.jsonPrimitive?.content.orEmpty(),
                avatarUrl = o["authorAvatarUrl"]?.jsonPrimitive?.content.orEmpty()
            ),
            tags = tags,
            previewUrl = o["previewUrl"]?.jsonPrimitive?.content.orEmpty(),
            largeUrl = o["largeUrl"]?.jsonPrimitive?.content.orEmpty(),
            pageUrls = pageUrls,
            width = o["width"]?.jsonPrimitive?.intOrNull ?: 0,
            height = o["height"]?.jsonPrimitive?.intOrNull ?: 0,
            pageCount = o["pageCount"]?.jsonPrimitive?.intOrNull ?: pageUrls.size.coerceAtLeast(1),
            totalBookmarks = o["totalBookmarks"]?.jsonPrimitive?.intOrNull ?: 0,
            totalViews = o["totalViews"]?.jsonPrimitive?.intOrNull ?: 0,
            isBookmarked = o["isBookmarked"]?.jsonPrimitive?.booleanOrNull ?: false,
            xRestrict = o["xRestrict"]?.jsonPrimitive?.intOrNull ?: 0,
            illustAiType = o["illustAiType"]?.jsonPrimitive?.intOrNull ?: 0
        )
    }

    private fun parsePagedNovels(obj: JsonObject): PagedItems<PixivNovel> {
        val items = obj["items"]?.jsonArray?.map { elem ->
            val o = elem.jsonObject
            val tags = (o["tags"] as? JsonArray)?.map { PixivTag(name = it.jsonPrimitive.content) }.orEmpty()
            PixivNovel(
                id = o["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                title = o["title"]?.jsonPrimitive?.content.orEmpty(),
                caption = o["caption"]?.jsonPrimitive?.content.orEmpty(),
                user = PixivUser(
                    id = o["authorId"]?.jsonPrimitive?.longOrNull ?: 0L,
                    name = o["authorName"]?.jsonPrimitive?.content.orEmpty()
                ),
                tags = tags,
                textLength = o["textLength"]?.jsonPrimitive?.intOrNull ?: 0,
                totalBookmarks = o["totalBookmarks"]?.jsonPrimitive?.intOrNull ?: 0,
                isBookmarked = o["isBookmarked"]?.jsonPrimitive?.booleanOrNull ?: false,
                seriesId = o["seriesId"]?.jsonPrimitive?.longOrNull,
                seriesTitle = o["seriesTitle"]?.jsonPrimitive?.content,
                coverUrl = o["coverUrl"]?.jsonPrimitive?.content.orEmpty()
            )
        }.orEmpty()
        return PagedItems(items = items, nextCursor = obj["nextCursor"]?.jsonPrimitive?.content)
    }
}
