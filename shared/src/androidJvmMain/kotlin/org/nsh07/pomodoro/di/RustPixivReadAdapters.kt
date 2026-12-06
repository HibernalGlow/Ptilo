package org.nsh07.pomodoro.di

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.domain.NovelContent

internal fun JsonObject.toNovelContent(requestedId: Long): NovelContent? {
    val text = primitive("text")?.takeIf { it.isString }?.content ?: return null
    val images = (this["images"] as? JsonObject)?.mapNotNull { (key, value) ->
        (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { key to it }
    }?.toMap().orEmpty()
    return NovelContent(
        novelId = primitive("id")?.longOrNull ?: primitive("novelId")?.longOrNull ?: requestedId,
        title = primitive("title")?.contentOrNull.orEmpty(),
        authorName = primitive("authorName")?.contentOrNull.orEmpty(),
        text = text,
        prevNovelId = primitive("prevNovelId")?.longOrNull,
        nextNovelId = primitive("nextNovelId")?.longOrNull,
        isBookmarked = primitive("isBookmarked")?.booleanOrNull ?: false,
        seriesId = primitive("seriesId")?.longOrNull,
        seriesTitle = primitive("seriesTitle")?.contentOrNull,
        images = images,
    )
}

internal fun JsonObject.toIllustComment(): IllustCommentDto = IllustCommentDto(
    id = primitive("id")?.longOrNull ?: 0L,
    comment = primitive("comment")?.contentOrNull.orEmpty(),
    date = primitive("date")?.contentOrNull.orEmpty(),
    userId = primitive("userId")?.longOrNull ?: 0L,
    userName = primitive("userName")?.contentOrNull.orEmpty(),
    userAvatarUrl = primitive("userAvatarUrl")?.contentOrNull.orEmpty(),
    parentCommentId = primitive("parentCommentId")?.longOrNull,
    hasReplies = primitive("hasReplies")?.booleanOrNull ?: false,
    replyCount = primitive("replyCount")?.intOrNull ?: 0,
    stampId = primitive("stampId")?.longOrNull,
    stampUrl = primitive("stampUrl")?.contentOrNull,
)

private fun JsonObject.primitive(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
