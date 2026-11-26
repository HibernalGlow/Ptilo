package org.ptilo.infrastructure.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.contracts.UserMangaSeriesItemDto
import org.ptilo.core.contracts.UserNovelSeriesItemDto
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivUser
import java.io.IOException

private fun JsonObject?.optStr(key: String): String =
    this?.get(key)?.jsonPrimitive?.contentOrNull?.takeUnless { it == "null" }.orEmpty()

internal fun parseUserDetailDto(
    obj: JsonObject,
    userId: Long,
    parseUser: (JsonObject) -> PixivUser
): UserDetailDto {
    val userObj = obj["user"]?.jsonObject ?: throw IOException("User #$userId not found")
    val profileObj = obj["profile"]?.jsonObject
    val wsObj = obj["workspace"]?.jsonObject
    val user = parseUser(userObj)
    val workspaceMap = buildMap {
        wsObj.optStr("pc").takeIf(String::isNotBlank)?.let { put("PC", it) }
        wsObj.optStr("monitor").takeIf(String::isNotBlank)?.let { put("Monitor", it) }
        wsObj.optStr("tool").takeIf(String::isNotBlank)?.let { put("Tool", it) }
        wsObj.optStr("tablet").takeIf(String::isNotBlank)?.let { put("Tablet", it) }
        wsObj.optStr("scanner").takeIf(String::isNotBlank)?.let { put("Scanner", it) }
        wsObj.optStr("mouse").takeIf(String::isNotBlank)?.let { put("Mouse", it) }
        wsObj.optStr("printer").takeIf(String::isNotBlank)?.let { put("Printer", it) }
        wsObj.optStr("desktop").takeIf(String::isNotBlank)?.let { put("Desktop", it) }
        wsObj.optStr("music").takeIf(String::isNotBlank)?.let { put("Music", it) }
        wsObj.optStr("desk").takeIf(String::isNotBlank)?.let { put("Desk", it) }
        wsObj.optStr("chair").takeIf(String::isNotBlank)?.let { put("Chair", it) }
        wsObj.optStr("comment").takeIf(String::isNotBlank)?.let { put("Comment", it) }
    }
    return UserDetailDto(
        id = user.id,
        name = user.name,
        account = user.account,
        avatarUrl = user.avatarUrl,
        comment = userObj.optStr("comment"),
        isFollowed = user.isFollowed,
        totalIllusts = profileObj?.get("total_illusts")?.jsonPrimitive?.intOrNull ?: 0,
        totalManga = profileObj?.get("total_manga")?.jsonPrimitive?.intOrNull ?: 0,
        totalNovels = profileObj?.get("total_novels")?.jsonPrimitive?.intOrNull ?: 0,
        totalFollowUsers = profileObj?.get("total_follow_users")?.jsonPrimitive?.intOrNull ?: 0,
        totalIllustSeries = profileObj?.get("total_illust_series")?.jsonPrimitive?.intOrNull ?: 0,
        totalNovelSeries = profileObj?.get("total_novel_series")?.jsonPrimitive?.intOrNull ?: 0,
        totalIllustBookmarksPublic = profileObj?.get("total_illust_bookmarks_public")?.jsonPrimitive?.intOrNull ?: 0,
        totalMypixivUsers = profileObj?.get("total_mypixiv_users")?.jsonPrimitive?.intOrNull ?: 0,
        backgroundImageUrl = profileObj.optStr("background_image_url"),
        gender = profileObj.optStr("gender"),
        region = profileObj.optStr("region"),
        birthDay = profileObj.optStr("birth_day"),
        job = profileObj.optStr("job"),
        webpage = profileObj.optStr("webpage"),
        twitterAccount = profileObj.optStr("twitter_account"),
        twitterUrl = profileObj.optStr("twitter_url"),
        pawooUrl = profileObj.optStr("pawoo_url"),
        isPremium = profileObj?.get("is_premium")?.jsonPrimitive?.booleanOrNull ?: false,
        workspaceInfo = workspaceMap
    )
}

internal fun parseUserMangaSeriesPage(obj: JsonObject): PagedItems<UserMangaSeriesItemDto> {
    val arr = obj["illust_series_details"]?.jsonArray ?: JsonArray(emptyList())
    val next = obj["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
    val items = arr.mapNotNull { el ->
        val s = el.jsonObject
        val id = s["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
        val cover = (s["cover_image_urls"] as? JsonObject)?.get("medium")?.jsonPrimitive?.contentOrNull.orEmpty()
        UserMangaSeriesItemDto(
            id = id,
            title = s["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            caption = s["caption"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            coverUrl = cover,
            workCount = s["series_work_count"]?.jsonPrimitive?.intOrNull ?: 0
        )
    }
    return PagedItems(items, next)
}

internal fun parseUserNovelSeriesPage(obj: JsonObject): PagedItems<UserNovelSeriesItemDto> {
    val arr = obj["novel_series_details"]?.jsonArray ?: JsonArray(emptyList())
    val next = obj["next_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
    val items = arr.mapNotNull { el ->
        val s = el.jsonObject
        val id = s["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
        UserNovelSeriesItemDto(
            id = id,
            title = s["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            caption = s["display_text"]?.jsonPrimitive?.contentOrNull
                ?: s["caption"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            contentCount = s["content_count"]?.jsonPrimitive?.intOrNull ?: 0,
            totalCharacterCount = s["total_character_count"]?.jsonPrimitive?.intOrNull ?: 0
        )
    }
    return PagedItems(items, next)
}
