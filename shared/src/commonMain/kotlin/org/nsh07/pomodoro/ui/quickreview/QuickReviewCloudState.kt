package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.infrastructure.sync.ReadingBatchOrigin
import org.ptilo.infrastructure.sync.ReadingDecision
import org.ptilo.infrastructure.sync.ReadingDecisionVersion
import org.ptilo.infrastructure.sync.ReadingMarks
import org.ptilo.infrastructure.sync.ReadingReviewBatch
import org.ptilo.infrastructure.sync.ReadingReviewPreferences
import org.ptilo.infrastructure.sync.ReadingReviewState
import org.ptilo.infrastructure.sync.ReadingStamp
import org.ptilo.infrastructure.sync.ReadingWorkKind
import org.ptilo.infrastructure.sync.ReadingWorkRef
import org.ptilo.infrastructure.sync.SeenWork

@Serializable
data class QuickReviewSyncMetadata(
    val device: String = "",
    val tick: Long = 0,
    val started: ReadingStamp = ReadingStamp(),
    val cursor: ReadingStamp = ReadingStamp(),
    @SerialName("pf") val preferences: ReadingStamp? = null,
    val closed: Set<String> = emptySet(),
    val latestStarted: ReadingBatchOrigin? = null,
    val pendingReview: ReadingReviewState? = null
)

private fun QuickReviewReadState.decision() = when (this) {
    QuickReviewReadState.READ -> ReadingDecision.READ
    QuickReviewReadState.SKIPPED -> ReadingDecision.SKIP
    else -> ReadingDecision.AUTOMATIC
}

internal fun QuickReviewAccountSnapshot.trackLocalReadingChange(
    old: QuickReviewAccountSnapshot,
    decision: Pair<QuickReviewMedia, Long>?,
    now: () -> Long,
    newId: () -> String
): QuickReviewAccountSnapshot {
    var metadata = sync
    fun stamp(): ReadingStamp {
        val device = metadata.device.ifEmpty(newId)
        val tick = maxOf(metadata.tick + 1, now())
        metadata = metadata.copy(device = device, tick = tick)
        return ReadingStamp(tick, device)
    }
    val batch = currentBatch
    val previous = old.currentBatch
    if (previous?.id != batch?.id) {
        if (batch != null) {
            val start = stamp()
            metadata = metadata.copy(started = start, cursor = start, latestStarted = ReadingBatchOrigin(start, batch.id))
        }
        if (previous != null) metadata = metadata.copy(
            closed = metadata.closed + previous.id,
            latestStarted = metadata.latestStarted ?: ReadingBatchOrigin(old.sync.started, previous.id)
        )
        metadata = metadata.copy(pendingReview = null)
    } else if (batch != null && previous != null &&
        (batch.currentIndex != previous.currentIndex || batch.lastPageByWork != previous.lastPageByWork)
    ) {
        metadata = metadata.copy(cursor = stamp())
    }
    if (preferences != old.preferences) metadata = metadata.copy(preferences = stamp())
    if (decision == null) return copy(sync = metadata)
    val (media, id) = decision
    val states = marksFor(media).map { state ->
        if (state.workId != id) state else state.copy(decisionVersion = ReadingDecisionVersion(state.status.decision(), stamp()))
    }
    return if (media == QuickReviewMedia.NOVELS) copy(sync = metadata, novels = states) else copy(sync = metadata, works = states)
}

internal fun QuickReviewAccountSnapshot.cloudMarks() = ReadingMarks(
    (works.mapNotNull { it.cloudWork(ReadingWorkKind.IMAGE) } + novels.mapNotNull { it.cloudWork(ReadingWorkKind.NOVEL) })
)

private fun QuickReviewWorkState.cloudWork(kind: ReadingWorkKind): SeenWork? {
    val pages = seenPages.ifEmpty { if (status == QuickReviewReadState.VIEWED) setOf(0) else emptySet() }
    val decision = decisionVersion ?: status.decision().takeUnless { it == ReadingDecision.AUTOMATIC }
        ?.let { ReadingDecisionVersion(it, ReadingStamp()) }
    return if (workId > 0 && (pages.isNotEmpty() || decision != null)) SeenWork(ReadingWorkRef(kind, workId), pages, decision) else null
}

internal fun QuickReviewAccountSnapshot.withCloudMarks(marks: ReadingMarks): QuickReviewAccountSnapshot {
    var tick = sync.tick
    fun apply(current: List<QuickReviewWorkState>, kind: ReadingWorkKind): List<QuickReviewWorkState> {
        val indexed = current.associateBy { it.workId }.toMutableMap()
        for ((work, pages, decision) in marks.works) {
            if (work.kind != kind) continue
            tick = maxOf(tick, decision?.version?.tick ?: 0)
            val state = indexed[work.id] ?: QuickReviewWorkState(work.id)
            val status = when (decision?.decision) {
                ReadingDecision.READ -> QuickReviewReadState.READ
                ReadingDecision.SKIP -> QuickReviewReadState.SKIPPED
                else -> if (pages.isEmpty()) QuickReviewReadState.UNREAD else QuickReviewReadState.VIEWED
            }
            if (state.status != status || state.seenPages != pages || state.decisionVersion != decision) {
                val decisionChanged = state.cloudWork(kind)?.decision != decision
                indexed[work.id] = state.copy(status = status, seenPages = pages, decisionVersion = decision,
                    revision = if (decisionChanged) state.revision + 1 else state.revision)
            }
        }
        return indexed.values.toList()
    }
    val images = apply(works, ReadingWorkKind.IMAGE)
    val novels = apply(novels, ReadingWorkKind.NOVEL)
    return copy(works = images, novels = novels, sync = sync.copy(tick = tick))
}

internal fun QuickReviewAccountSnapshot.cloudReview(): ReadingReviewState {
    val batch = currentBatch?.takeIf { it.workIds.isNotEmpty() }?.let { local ->
        val kind = if (local.media == QuickReviewMedia.NOVELS) ReadingWorkKind.NOVEL else ReadingWorkKind.IMAGE
        ReadingReviewBatch(local.id, sync.started, sync.cursor, local.createdAt, local.source?.name,
            local.workIds.map { ReadingWorkRef(kind, it) }, local.currentIndex,
            local.workIds.mapIndexedNotNull { index, id -> local.lastPageByWork[id]?.let { index to it } }.toMap())
    }
    val pref = preferences
    val version = sync.preferences ?: ReadingStamp().takeIf { pref != QuickReviewPreferences() }
    val prefs = version?.let {
        ReadingReviewPreferences(it, pref.layout.name, pref.source.name, pref.batchSize, pref.filterRead, pref.includePartialImages, pref.media.name)
    }
    return ReadingReviewState(batch, sync.closed, prefs, sync.latestStarted).let { local ->
        sync.pendingReview?.let(local::merge) ?: local
    }
}

internal fun QuickReviewAccountSnapshot.withCloudReview(accountId: Long, cloud: ReadingReviewState): QuickReviewAccountSnapshot {
    val incoming = cloud.batch
    val existing = currentBatch?.takeIf { it.id == incoming?.id }
    val prefs = cloud.preferences
    val decodedPrefs = prefs?.let {
        val layout = enumOrNull<QuickReviewLayout>(it.layout) ?: return@let null
        val source = enumOrNull<QuickReviewSource>(it.source) ?: return@let null
        val media = enumOrNull<QuickReviewMedia>(it.media) ?: return@let null
        QuickReviewPreferences(layout, source, it.batchSize, it.filterRead, it.includePartial, media).normalized()
    }
    // Keep future-format batches/preferences intact even if this client cannot display them.
    val batch = incoming?.toLocalBatch(accountId, existing)
    val pending = ReadingReviewState(incoming.takeIf { batch == null }, preferences = prefs.takeIf { decodedPrefs == null })
        .takeIf { it.batch != null || it.preferences != null }
    return copy(currentBatch = batch, preferences = decodedPrefs ?: preferences, sync = sync.copy(
        tick = maxOf(sync.tick, cloud.latestStarted?.stamp?.tick ?: 0, incoming?.positionVersion?.tick ?: 0, prefs?.version?.tick ?: 0),
        started = incoming?.started ?: ReadingStamp(), cursor = incoming?.positionVersion ?: ReadingStamp(),
        preferences = if (decodedPrefs != null) prefs?.version else sync.preferences,
        closed = cloud.closed, latestStarted = cloud.latestStarted, pendingReview = pending
    ))
}

private fun ReadingReviewBatch.toLocalBatch(accountId: Long, existing: QuickReviewBatchSnapshot?): QuickReviewBatchSnapshot? {
    val kind = order.first().kind
    if (order.any { it.kind != kind }) return null
    val images = existing?.works.orEmpty().associateBy { it.id }
    val novels = existing?.novels.orEmpty().associateBy { it.id }
    return QuickReviewBatchSnapshot(
        id, accountId, createdAt, order.map { it.id },
        if (kind == ReadingWorkKind.IMAGE) order.map { images[it.id] ?: cloudImagePlaceholder(it.id) } else emptyList(),
        currentIndex = current, scrollIndex = existing?.scrollIndex ?: current, scrollOffset = existing?.scrollOffset ?: 0,
        lastPageByWork = pages.mapKeys { (index, _) -> order[index].id },
        source = enumOrNull<QuickReviewSource>(source),
        novels = if (kind == ReadingWorkKind.NOVEL) order.map { novels[it.id] ?: cloudNovelPlaceholder(it.id) } else emptyList()
    )
}

private inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? = enumValues<E>().firstOrNull { it.name == name }

internal fun cloudImagePlaceholder(id: Long) = IllustSummaryDto(
    id, "作品 #$id", 0, "", 0, 0, 1, 0, 0, false, false, false, emptyList(), ""
)

internal fun cloudNovelPlaceholder(id: Long) = NovelSummaryDto(id, "小说 #$id", 0, "", 0, 0, false, tags = emptyList())
