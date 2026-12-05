package org.ptilo.rpc

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.ptilo.core.application.getKeptArtworks
import org.ptilo.core.application.isKept
import org.ptilo.core.application.toggleKeep
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.BrowseHistoryDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustDetailDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.KeepEntryDto
import org.ptilo.core.contracts.KeepStatusDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloJson
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.SearchAutocompleteTagDto
import org.ptilo.core.contracts.TrendingTagDto

class PtiloRpcDispatcher(
    private val runtime: PtiloRpcRuntime
) {
    private val json = PtiloJson.instance
    private val mapSerializer = MapSerializer(String.serializer(), String.serializer())

    suspend fun dispatch(method: String, params: JsonObject): String {
        return when (method) {
            "system.health" -> encode(
                PtiloResponse.success(
                    mapOf("status" to "ok", "platform" to runtime.platformLabel, "protocol" to "1"),
                    PtiloMeta(command = method)
                ),
                mapSerializer
            )

            "auth.status" -> encode(runtime.auth.status(), AuthStatusDto.serializer())
            "auth.list" -> encode(runtime.auth.listAccounts(), ListSerializer(AccountSummaryDto.serializer()))
            "auth.switch" -> {
                val userId = params.long("userId")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 userId", method)
                val res = runtime.auth.switchAccount(userId)
                if (res.ok) {
                    runtime.eventBus.emit("auth.changed", buildJsonObject { put("userId", userId) })
                }
                encode(res, AuthStatusDto.serializer())
            }

            "auth.login.refresh_token" -> {
                val token = params.str("refreshToken")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 refreshToken", method)
                val res = runtime.auth.loginWithRefreshToken(token)
                if (res.ok) {
                    runtime.eventBus.emit("auth.changed", buildJsonObject {
                        res.data?.userId?.let { put("userId", it) }
                    })
                }
                encode(res, AccountSummaryDto.serializer())
            }

            "feed.home" -> encode(
                runtime.pixiv.getHomeFeed(
                    mode = params.str("mode") ?: "day",
                    limit = params.int("limit") ?: 30,
                    cursor = params.str("cursor"),
                    date = params.str("date")
                ),
                PagedResult.serializer(IllustSummaryDto.serializer())
            )

            "feed.ranking" -> encode(
                runtime.pixiv.getRankingFeed(
                    mode = params.str("mode") ?: "day",
                    date = params.str("date"),
                    limit = params.int("limit") ?: 30,
                    offset = params.int("offset") ?: 0,
                    cursor = params.str("cursor")
                ),
                PagedResult.serializer(IllustSummaryDto.serializer())
            )

            "feed.following" -> encode(
                runtime.pixiv.getFollowingFeed(
                    restrict = params.str("restrict") ?: "all",
                    limit = params.int("limit") ?: 30,
                    cursor = params.str("cursor")
                ),
                PagedResult.serializer(IllustSummaryDto.serializer())
            )

            "feed.new_illusts" -> encode(
                runtime.pixiv.getNewIllusts(
                    contentType = params.str("contentType") ?: "illust",
                    limit = params.int("limit") ?: 30,
                    cursor = params.str("cursor")
                ),
                PagedResult.serializer(IllustSummaryDto.serializer())
            )

            "search.illustrations" -> {
                val query = params.str("query").orEmpty()
                encode(
                    runtime.pixiv.searchIllustrations(
                        query = query,
                        limit = params.int("limit") ?: 30,
                        offset = params.int("offset") ?: 0,
                        cursor = params.str("cursor")
                    ),
                    PagedResult.serializer(IllustSummaryDto.serializer())
                )
            }

            "search.trending_tags" -> encode(
                runtime.pixiv.getTrendingTags(),
                ListSerializer(TrendingTagDto.serializer())
            )

            "search.autocomplete" -> encode(
                runtime.pixiv.searchAutocomplete(params.str("word").orEmpty()),
                ListSerializer(SearchAutocompleteTagDto.serializer())
            )

            "illustration.detail" -> {
                val illustId = params.long("illustId")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 illustId", method)
                encode(runtime.pixiv.getIllustrationDetail(illustId), IllustDetailDto.serializer())
            }

            "illustration.related" -> {
                val illustId = params.long("illustId")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 illustId", method)
                encode(
                    runtime.pixiv.getRelatedIllustrations(illustId, limit = params.int("limit") ?: 18, cursor = params.str("cursor")),
                    PagedResult.serializer(IllustSummaryDto.serializer())
                )
            }

            "illustration.comments" -> {
                val illustId = params.long("illustId")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 illustId", method)
                encode(runtime.pixiv.getIllustComments(illustId), ListSerializer(IllustCommentDto.serializer()))
            }

            "bookmarks.list" -> encode(
                runtime.pixiv.listBookmarks(
                    limit = params.int("limit") ?: 30,
                    maxBookmarkId = params.long("maxBookmarkId")
                ),
                PagedResult.serializer(IllustSummaryDto.serializer())
            )

            "bookmarks.add" -> {
                val illustId = params.long("illustId")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 illustId", method)
                val res = runtime.pixiv.addBookmark(illustId, restrict = params.str("restrict") ?: "public")
                if (res.ok) {
                    runtime.eventBus.emit("bookmark.changed", buildJsonObject {
                        put("illustId", illustId)
                        put("bookmarked", true)
                    })
                }
                encode(res, mapSerializer)
            }

            "bookmarks.remove" -> {
                val illustId = params.long("illustId")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 illustId", method)
                val res = runtime.pixiv.removeBookmark(illustId)
                if (res.ok) {
                    runtime.eventBus.emit("bookmark.changed", buildJsonObject {
                        put("illustId", illustId)
                        put("bookmarked", false)
                    })
                }
                encode(res, mapSerializer)
            }

            "keep.list" -> encode(
                runtime.pixiv.getKeptArtworks(
                    limit = params.int("limit") ?: 100,
                    offset = params.int("offset") ?: 0,
                    ascending = params.bool("ascending") ?: false
                ),
                PagedResult.serializer(KeepEntryDto.serializer())
            )

            "keep.toggle" -> {
                val artworkId = params.long("artworkId")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 artworkId", method)
                val res = runtime.pixiv.toggleKeep(artworkId)
                if (res.ok) {
                    runtime.eventBus.emit("keep.changed", buildJsonObject {
                        put("artworkId", artworkId)
                        put("kept", res.data?.kept == true)
                    })
                }
                encode(res, KeepStatusDto.serializer())
            }

            "keep.status" -> {
                val artworkId = params.long("artworkId")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 artworkId", method)
                encode(runtime.pixiv.isKept(artworkId), KeepStatusDto.serializer())
            }

            "history.list" -> encode(
                runtime.pixiv.getBrowseHistory(limit = params.int("limit") ?: 60),
                ListSerializer(BrowseHistoryDto.serializer())
            )

            "settings.get" -> {
                val key = params.str("key")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 key", method)
                encode(runtime.settings.get(key), mapSerializer)
            }

            "settings.set" -> {
                val key = params.str("key")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 key", method)
                val value = params.str("value")
                    ?: return failureJson(ErrorCode.INVALID_ARGUMENT, "缺少参数 value", method)
                encode(runtime.settings.set(key, value), mapSerializer)
            }

            else -> failureJson(ErrorCode.NOT_FOUND, "未知 RPC 方法: $method", method)
        }
    }

    private fun <T> encode(response: PtiloResponse<T>, serializer: KSerializer<T>): String =
        json.encodeToString(PtiloResponse.serializer(serializer), response)

    private fun failureJson(code: ErrorCode, message: String, command: String): String =
        encode(PtiloResponse.failure(code = code, message = message, meta = PtiloMeta(command = command)), mapSerializer)

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}
