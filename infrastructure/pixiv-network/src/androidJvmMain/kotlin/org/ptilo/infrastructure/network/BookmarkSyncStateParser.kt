package org.ptilo.infrastructure.network

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.ptilo.core.domain.BookmarkSyncState

/** Reject incomplete snapshots instead of accidentally replacing existing remote tags. */
internal fun parseBookmarkSyncState(response: JsonObject): BookmarkSyncState {
    val detail = response["bookmark_detail"]?.jsonObject ?: error("收藏详情缺失")
    check(detail["is_bookmarked"]?.jsonPrimitive?.booleanOrNull == true) { "作品已取消收藏或收藏状态缺失" }
    val restrict = detail["restrict"]?.jsonPrimitive?.contentOrNull
    check(restrict == "public" || restrict == "private") { "收藏公开范围缺失" }
    val tags = detail["tags"]?.jsonArray ?: error("收藏标签缺失")
    val registered = tags.mapNotNull { element ->
        val tag = element.jsonObject
        val name = tag["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: error("收藏标签名称缺失")
        val selected = tag["is_registered"]?.jsonPrimitive?.booleanOrNull ?: error("收藏标签状态缺失")
        name.takeIf { selected }
    }
    return BookmarkSyncState(restrict, registered)
}
