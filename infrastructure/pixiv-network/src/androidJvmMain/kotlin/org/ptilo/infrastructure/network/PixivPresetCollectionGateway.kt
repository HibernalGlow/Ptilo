package org.ptilo.infrastructure.network

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.ptilo.core.domain.CollectedPresetWork
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PresetCollectionNetworkException
import org.ptilo.core.domain.accepts
import retrofit2.HttpException
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

internal fun PixivIllust.toCollectedWork(json: JsonObject): CollectedPresetWork {
    val published = runCatching { ZonedDateTime.parse(createDate) }.getOrNull()
    return CollectedPresetWork(
        id = id,
        title = title,
        authorId = user.id,
        author = user.name,
        thumb = previewUrl,
        tags = tags.map { it.name },
        restriction = xRestrict,
        aiType = illustAiType,
        publishedAt = published?.toInstant()?.toEpochMilli(),
        publishedDay = published?.withZoneSameInstant(java.time.ZoneId.of("Asia/Tokyo"))?.toLocalDate()?.toString(),
        bookmarks = json["total_bookmarks"]?.jsonPrimitive?.intOrNull?.toLong(),
        views = json["total_view"]?.jsonPrimitive?.intOrNull?.toLong(),
        width = width,
        height = height,
        pageCount = pageCount,
        authorAvatarUrl = user.avatarUrl,
        isBookmarked = isBookmarked,
        type = type.ifBlank { "illust" }
    )
}

internal fun collectionHttpError(code: Int, retryAfter: String?): PresetCollectionNetworkException {
    val after = retryAfter?.toLongOrNull()?.coerceIn(0, 604_800)?.times(1000)
        ?: runCatching {
            (ZonedDateTime.parse(retryAfter, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0)
        }.getOrNull()
    return PresetCollectionNetworkException(code, after)
}

internal inline fun <T> collectionRequest(block: () -> T): T = try {
    block()
} catch (error: HttpException) {
    throw collectionHttpError(error.code(), error.response()?.headers()?.get("Retry-After"))
} catch (_: IOException) {
    throw PresetCollectionNetworkException()
}

internal fun collectionMatches(work: PixivIllust, bookmarks: Long?, filter: org.ptilo.core.domain.ShaftSearchFilterV3,
                               settings: org.ptilo.core.domain.PtiloSettings): Boolean {
    if (filter.bookmarkFilter && work.isBookmarked) return false
    if (!filter.contentType.accepts(work.type)) return false
    if (filter.ratioPattern != null && !filter.ratioPattern!!.accepts(work.width, work.height)) return false
    if (filter.resolutionBucket != null && !filter.resolutionBucket!!.accepts(work.width, work.height)) return false
    val min = maxOf(filter.bookmarkRange?.min ?: 0, filter.keywordUsersBucket.min)
    val max = filter.bookmarkRange?.max
    if (bookmarks != null && (bookmarks < min || (max != null && bookmarks > max))) return false
    if (!filter.r18Mode.accepts(work.xRestrict)) return false
    val aiTagged = settings.aiTagAssistEnabled && org.ptilo.core.domain.PtiloAiTagRules.hasAiTag(
        work.tags.flatMap { listOfNotNull(it.name, it.translatedName) }, settings.aiTagDisabledTags, settings.aiTagCustomTags)
    return filter.aiMode.accepts(if (work.illustAiType == 2 || aiTagged) 2 else work.illustAiType)
}
