package org.ptilo.core.application

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.ptilo.core.domain.*
import kotlin.time.Instant

private val pixivZone = TimeZone.of("Asia/Tokyo")

fun pixivPublicationDay(epochMs: Long): LocalDate = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(pixivZone).date

private fun LocalDate.shift(days: Int) = LocalDate.fromEpochDays(toEpochDays() + days)

internal fun presetCollectionWindows(
    filter: ShaftSearchFilterV3,
    mode: PresetCollectionMode,
    today: LocalDate,
    requested: PresetDateWindow?,
    watermark: PresetWatermark?
): List<PresetDateWindow> {
    val (start, end) = filter.resolvedDateRange(today.toString())
    val first = when (mode) {
        PresetCollectionMode.BACKFILL -> requested?.from?.let(LocalDate::parse) ?: start?.let(LocalDate::parse)
            ?: throw IllegalArgumentException("请选择补采的发布日期范围")
        PresetCollectionMode.INCREMENTAL -> watermark?.let { pixivPublicationDay(it.publishedAt).shift(-6) } ?: today.shift(-6)
        PresetCollectionMode.SNAPSHOT_REFRESH -> today.shift(-6)
    }
    val from = maxOf(first, start?.let(LocalDate::parse) ?: first)
    val to = minOf(today, end?.let(LocalDate::parse) ?: today, requested?.to?.let(LocalDate::parse) ?: today)
    if (to < from) return emptyList()
    if (mode == PresetCollectionMode.INCREMENTAL) return listOf(PresetDateWindow(from.toString(), to.toString()))
    return buildList {
        var last = to
        while (last >= from) {
            val piece = maxOf(from, last.shift(-6))
            add(PresetDateWindow(piece.toString(), last.toString()))
            last = piece.shift(-1)
        }
    }
}

internal fun PresetDateWindow.splitMostRecentFirst(): List<PresetDateWindow> {
    val start = LocalDate.parse(from)
    val end = LocalDate.parse(to)
    if (start == end) return emptyList()
    val mid = start.shift(((end.toEpochDays() - start.toEpochDays()) / 2).toInt())
    return listOf(PresetDateWindow(mid.shift(1).toString(), to), PresetDateWindow(from, mid.toString()))
}

internal fun SearchPreset.collectionFingerprint(settings: PtiloSettings): String {
    val filter = filterFromSearchPreset(this)
    // Only fields that the illustration path uses belong to this identity.
    val matchingFields = listOf(filter.effectiveWord(query.trim()), filter.searchTarget, filter.bookmarkRange,
        filter.keywordUsersBucket, filter.tool, filter.lang, filter.durationBucket,
        filter.startDate.takeIf { filter.durationBucket == null }, filter.endDate.takeIf { filter.durationBucket == null },
        filter.aiMode, filter.r18Mode, filter.bookmarkFilter, filter.includePotentialViolationWorks,
        filter.ratioPattern, filter.resolutionBucket, filter.contentType)
    val ai = if (filter.aiMode != ShaftAiMode.All && settings.aiTagAssistEnabled) {
        listOf(settings.aiTagDisabledTags.sorted(), settings.aiTagCustomTags.sorted())
    } else emptyList()
    return (matchingFields + ai).joinToString("") { value -> value?.toString()?.let { "${it.length}:$it" } ?: "-1:" }
}

internal fun PresetCollectionCheckpoint.advanceDiscovery(
    mode: PresetCollectionMode,
    works: List<CollectedPresetWork>,
    linked: Set<Long>,
    watermark: PresetWatermark?,
    next: String?
): PresetCollectionCheckpoint {
    var candidate = observedWatermark
    val tail = knownTailIds.toMutableList()
    val pageIds = mutableSetOf<Long>()
    for (work in works) {
        val time = work.publishedAt
        if (!pageIds.add(work.id)) continue
        if (time != null && (candidate == null || time > candidate.publishedAt || (time == candidate.publishedAt && work.id > candidate.workId))) {
            candidate = PresetWatermark(time, work.id)
        }
        if (mode != PresetCollectionMode.INCREMENTAL || tail.size >= 5) continue
        if (watermark != null && time != null && time < watermark.publishedAt && work.id in linked) {
            if (work.id !in tail) tail += work.id
        } else tail.clear()
    }
    val stuck = next != null && (next == cursor || next in visitedCursors || windowPages + 1 >= 50)
    val exhausted = next == null || tail.size >= 5
    val split = if (stuck && !exhausted) windows.first().splitMostRecentFirst() else emptyList()
    return copy(
        windows = if (stuck || exhausted) split + windows.drop(1) else windows,
        cursor = next.takeUnless { stuck || exhausted },
        visitedCursors = if (stuck || exhausted) emptyList() else visitedCursors + listOfNotNull(cursor),
        windowPages = if (stuck || exhausted) 0 else windowPages + 1,
        knownTailIds = tail,
        observedWatermark = candidate,
        coverageIncomplete = coverageIncomplete || (stuck && !exhausted && split.isEmpty())
    )
}
