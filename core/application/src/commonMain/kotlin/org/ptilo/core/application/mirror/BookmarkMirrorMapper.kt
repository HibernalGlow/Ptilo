package org.ptilo.core.application.mirror

import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.mirror.BookmarkMirrorItem
import org.ptilo.core.domain.mirror.BookmarkMirrorTag
import org.ptilo.core.domain.mirror.BookmarkShelf
import org.ptilo.core.domain.mirror.MirrorIllustPayload
import org.ptilo.core.domain.mirror.MirrorNovelPayload
import org.ptilo.core.domain.mirror.MirrorOrientation
import org.ptilo.core.domain.mirror.MirrorRow
import org.ptilo.core.domain.mirror.MirrorTagPayload
import org.ptilo.core.domain.mirror.MirrorUserPreviewPayload

/**
 * 纯 Kotlin 跨平台本地镜像映射器，移植自 Shaft `BookmarkMirrorMapper`。
 * 负责将插画、小说、关注用户载荷映射为去规范化的可筛选行 + 标签倒排表行，并提供反序列化还原。
 */
object BookmarkMirrorMapper {

    const val WORK_TYPE_USER = "user"
    private const val SQUARE_TOLERANCE = 0.05f

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun fromIllust(
        shelf: BookmarkShelf,
        illust: MirrorIllustPayload,
        bookmarkSeq: Long,
        generation: Int,
        now: Long
    ): MirrorRow {
        val tagRows = tagRows(shelf, illust.id, illust.tags)
        return MirrorRow(
            row = BookmarkMirrorItem(
                shelfKey = shelf.key,
                targetId = illust.id,
                ownerUid = shelf.ownerUid,
                contentType = shelf.contentType.code,
                restrictCode = shelf.restrict.code,
                bookmarkSeq = bookmarkSeq,
                payloadJson = json.encodeToString(MirrorIllustPayload.serializer(), illust),
                title = illust.title,
                authorId = illust.authorId,
                authorName = illust.authorName,
                workType = illust.type.ifBlank { "illust" },
                pageCount = illust.pageCount.coerceAtLeast(1),
                width = illust.width,
                height = illust.height,
                aspectRatio = aspectRatioOf(illust.width, illust.height),
                orientation = orientationOf(illust.width, illust.height),
                totalBookmarks = illust.totalBookmarks,
                totalView = illust.totalViews,
                textLength = 0,
                createDateMs = parseCreateDate(illust.createDate),
                aiType = illust.aiType,
                xRestrict = illust.xRestrict,
                sanityLevel = illust.sanityLevel,
                isVisible = illust.visible,
                isMuted = illust.isMuted,
                seriesId = illust.seriesId ?: 0L,
                tagCount = tagRows.size,
                searchText = buildSearchText(illust.title, illust.authorName, illust.tags),
                syncedAt = now,
                generation = generation
            ),
            tags = tagRows
        )
    }

    fun fromNovel(
        shelf: BookmarkShelf,
        novel: MirrorNovelPayload,
        bookmarkSeq: Long,
        generation: Int,
        now: Long
    ): MirrorRow {
        val tagRows = tagRows(shelf, novel.id, novel.tags)
        return MirrorRow(
            row = BookmarkMirrorItem(
                shelfKey = shelf.key,
                targetId = novel.id,
                ownerUid = shelf.ownerUid,
                contentType = shelf.contentType.code,
                restrictCode = shelf.restrict.code,
                bookmarkSeq = bookmarkSeq,
                payloadJson = json.encodeToString(MirrorNovelPayload.serializer(), novel),
                title = novel.title,
                authorId = novel.authorId,
                authorName = novel.authorName,
                workType = "novel",
                pageCount = novel.pageCount.coerceAtLeast(1),
                width = 0,
                height = 0,
                aspectRatio = 0f,
                orientation = MirrorOrientation.UNKNOWN,
                totalBookmarks = novel.totalBookmarks,
                totalView = novel.totalViews,
                textLength = novel.textLength,
                createDateMs = parseCreateDate(novel.createDate),
                aiType = novel.aiType,
                xRestrict = novel.xRestrict,
                sanityLevel = 0,
                isVisible = novel.visible,
                isMuted = novel.isMuted,
                seriesId = novel.seriesId ?: 0L,
                tagCount = tagRows.size,
                searchText = buildSearchText(novel.title, novel.authorName, novel.tags),
                syncedAt = now,
                generation = generation
            ),
            tags = tagRows
        )
    }

    fun fromUserPreview(
        shelf: BookmarkShelf,
        preview: MirrorUserPreviewPayload,
        bookmarkSeq: Long,
        generation: Int,
        now: Long
    ): MirrorRow {
        val tags = preview.previewWorks.flatMap { it.tags }
        val tagRows = tagRows(shelf, preview.userId, tags)
        val latestWorkMs = preview.previewWorks.maxOfOrNull { parseCreateDate(it.createDate) } ?: 0L
        return MirrorRow(
            row = BookmarkMirrorItem(
                shelfKey = shelf.key,
                targetId = preview.userId,
                ownerUid = shelf.ownerUid,
                contentType = shelf.contentType.code,
                restrictCode = shelf.restrict.code,
                bookmarkSeq = bookmarkSeq,
                payloadJson = json.encodeToString(MirrorUserPreviewPayload.serializer(), preview),
                title = preview.name,
                authorId = preview.userId,
                authorName = preview.name,
                workType = WORK_TYPE_USER,
                pageCount = 0,
                width = 0,
                height = 0,
                aspectRatio = 0f,
                orientation = MirrorOrientation.UNKNOWN,
                totalBookmarks = 0,
                totalView = 0,
                textLength = 0,
                createDateMs = latestWorkMs,
                aiType = 0,
                xRestrict = 0,
                sanityLevel = 0,
                isVisible = true,
                isMuted = preview.isMuted,
                seriesId = 0L,
                tagCount = tagRows.size,
                searchText = buildSearchText(preview.name, preview.account, tags),
                syncedAt = now,
                generation = generation
            ),
            tags = tagRows
        )
    }

    fun decodeIllustPayload(payloadJson: String): MirrorIllustPayload? =
        runCatching { json.decodeFromString(MirrorIllustPayload.serializer(), payloadJson) }.getOrNull()

    fun decodeNovelPayload(payloadJson: String): MirrorNovelPayload? =
        runCatching { json.decodeFromString(MirrorNovelPayload.serializer(), payloadJson) }.getOrNull()

    fun decodeUserPreviewPayload(payloadJson: String): MirrorUserPreviewPayload? =
        runCatching { json.decodeFromString(MirrorUserPreviewPayload.serializer(), payloadJson) }.getOrNull()

    fun toIllustSummary(item: BookmarkMirrorItem): IllustSummaryDto {
        val payload = decodeIllustPayload(item.payloadJson)
        if (payload != null) {
            return IllustSummaryDto(
                id = payload.id,
                title = payload.title,
                authorId = payload.authorId,
                authorName = payload.authorName,
                width = payload.width,
                height = payload.height,
                pageCount = payload.pageCount,
                totalBookmarks = payload.totalBookmarks,
                totalViews = payload.totalViews,
                isBookmarked = true,
                isAi = payload.aiType == 2,
                isR18 = payload.xRestrict > 0,
                tags = payload.tags.map { it.translatedName.ifBlank { it.name } }.filter { it.isNotBlank() },
                pageUrls = payload.pageUrls,
                seriesId = payload.seriesId,
                seriesTitle = payload.seriesTitle,
                type = payload.type,
                authorAvatarUrl = payload.authorAvatarUrl,
                tagDetails = payload.tags.map { WorkTagDto(it.name, it.translatedName.ifBlank { null }) },
                previewUrl = payload.previewUrl,
                createDate = payload.createDate
            )
        }
        return IllustSummaryDto(
            id = item.targetId,
            title = item.title,
            authorId = item.authorId,
            authorName = item.authorName,
            width = item.width,
            height = item.height,
            pageCount = item.pageCount,
            totalBookmarks = item.totalBookmarks,
            totalViews = item.totalView,
            isBookmarked = true,
            isAi = item.aiType == 2,
            isR18 = item.xRestrict > 0,
            tags = emptyList(),
            previewUrl = "",
            type = item.workType
        )
    }

    fun toNovelSummary(item: BookmarkMirrorItem): NovelSummaryDto {
        val payload = decodeNovelPayload(item.payloadJson)
        if (payload != null) {
            return NovelSummaryDto(
                id = payload.id,
                title = payload.title,
                authorId = payload.authorId,
                authorName = payload.authorName,
                textLength = payload.textLength,
                totalBookmarks = payload.totalBookmarks,
                isBookmarked = true,
                seriesId = payload.seriesId,
                seriesTitle = payload.seriesTitle,
                tags = payload.tags.map { it.translatedName.ifBlank { it.name } }.filter { it.isNotBlank() },
                coverUrl = payload.coverUrl,
                caption = payload.caption,
                authorAvatarUrl = payload.authorAvatarUrl,
                tagDetails = payload.tags.map { WorkTagDto(it.name, it.translatedName.ifBlank { null }) }
            )
        }
        return NovelSummaryDto(
            id = item.targetId,
            title = item.title,
            authorId = item.authorId,
            authorName = item.authorName,
            textLength = item.textLength,
            totalBookmarks = item.totalBookmarks,
            isBookmarked = true,
            seriesId = item.seriesId.takeIf { it > 0L },
            tags = emptyList()
        )
    }

    fun illustSummaryToPayload(illust: IllustSummaryDto): MirrorIllustPayload = MirrorIllustPayload(
        id = illust.id,
        title = illust.title,
        type = illust.type,
        authorId = illust.authorId,
        authorName = illust.authorName,
        authorAvatarUrl = illust.authorAvatarUrl,
        width = illust.width,
        height = illust.height,
        pageCount = illust.pageCount,
        totalBookmarks = illust.totalBookmarks,
        totalViews = illust.totalViews,
        isBookmarked = true,
        aiType = if (illust.isAi) 2 else 1,
        xRestrict = if (illust.isR18) 1 else 0,
        visible = true,
        seriesId = illust.seriesId,
        seriesTitle = illust.seriesTitle,
        previewUrl = illust.previewUrl,
        pageUrls = illust.pageUrls,
        createDate = illust.createDate,
        tags = if (illust.tagDetails.isNotEmpty()) {
            illust.tagDetails.map { MirrorTagPayload(it.name, it.translatedName.orEmpty()) }
        } else {
            illust.tags.map { MirrorTagPayload(it) }
        }
    )

    fun novelSummaryToPayload(novel: NovelSummaryDto): MirrorNovelPayload = MirrorNovelPayload(
        id = novel.id,
        title = novel.title,
        caption = novel.caption,
        authorId = novel.authorId,
        authorName = novel.authorName,
        authorAvatarUrl = novel.authorAvatarUrl,
        textLength = novel.textLength,
        totalBookmarks = novel.totalBookmarks,
        isBookmarked = true,
        visible = true,
        seriesId = novel.seriesId,
        seriesTitle = novel.seriesTitle,
        coverUrl = novel.coverUrl,
        tags = if (novel.tagDetails.isNotEmpty()) {
            novel.tagDetails.map { MirrorTagPayload(it.name, it.translatedName.orEmpty()) }
        } else {
            novel.tags.map { MirrorTagPayload(it) }
        }
    )

    private fun tagRows(shelf: BookmarkShelf, targetId: Long, tags: List<MirrorTagPayload>): List<BookmarkMirrorTag> {
        if (tags.isEmpty()) return emptyList()
        return tags.asSequence()
            .mapNotNull { tag ->
                val display = tag.name.trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                BookmarkMirrorTag(
                    shelfKey = shelf.key,
                    targetId = targetId,
                    tagName = display.lowercase(),
                    displayName = display,
                    translatedName = tag.translatedName
                )
            }
            .distinctBy { it.tagName }
            .toList()
    }

    private fun buildSearchText(title: String, authorName: String, tags: List<MirrorTagPayload>): String {
        val builder = StringBuilder(title.length + authorName.length + tags.size * 12)
        builder.append(title).append(' ').append(authorName)
        tags.forEach { tag ->
            if (tag.name.isNotBlank()) builder.append(' ').append(tag.name)
            if (tag.translatedName.isNotBlank()) builder.append(' ').append(tag.translatedName)
        }
        return builder.toString().lowercase()
    }

    private fun aspectRatioOf(width: Int, height: Int): Float =
        if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 0f

    private fun orientationOf(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) return MirrorOrientation.UNKNOWN
        val ratio = width.toFloat() / height.toFloat()
        return when {
            ratio > 1f + SQUARE_TOLERANCE -> MirrorOrientation.LANDSCAPE
            ratio < 1f - SQUARE_TOLERANCE -> MirrorOrientation.PORTRAIT
            else -> MirrorOrientation.SQUARE
        }
    }

    /**
     * 纯 Kotlin 解析 ISO-8601 带时区时间戳（如 `2023-06-14T21:03:11+09:00` 或 `...Z`）为 epoch ms。
     * 解析失败返回 0（未知），避免编造假日期污染年份筛选。
     */
    fun parseCreateDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val m = ISO_DATE_REGEX.matchEntire(raw.trim()) ?: return 0L
        val year = m.groupValues[1].toIntOrNull() ?: return 0L
        val month = m.groupValues[2].toIntOrNull() ?: return 0L
        val day = m.groupValues[3].toIntOrNull() ?: return 0L
        val hour = m.groupValues[4].toIntOrNull() ?: return 0L
        val minute = m.groupValues[5].toIntOrNull() ?: return 0L
        val second = m.groupValues[6].toIntOrNull() ?: return 0L
        if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59 || second !in 0..59) return 0L

        val offsetSec = when (val tz = m.groupValues[7]) {
            "", "Z", "z" -> 0L
            else -> {
                val sign = if (tz[0] == '-') -1L else 1L
                val clean = tz.substring(1).replace(":", "")
                val oh = clean.substring(0, 2).toLongOrNull() ?: return 0L
                val om = clean.substring(2, 4).toLongOrNull() ?: 0L
                sign * (oh * 3600L + om * 60L)
            }
        }

        val epochDays = daysFromCivil(year, month, day)
        val epochSec = epochDays * 86_400L + hour * 3600L + minute * 60L + second - offsetSec
        return epochSec * 1000L
    }

    /** Howard Hinnant civil-to-days algorithm (UTC epoch 1970-01-01 = 0). */
    private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0L) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val m = month.toLong()
        val doy = (153L * (m + if (m > 2L) -3L else 9L) + 2L) / 5L + day.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146_097L + doe - 719_468L
    }

    private val ISO_DATE_REGEX = Regex(
        """^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})(?:\.\d+)?(Z|z|[+-]\d{2}:?\d{2})?$"""
    )
}
