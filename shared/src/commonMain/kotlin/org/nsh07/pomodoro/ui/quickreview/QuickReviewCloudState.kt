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
import org.ptilo.infrastructure.sync.ReadingTombstone
import org.ptilo.infrastructure.sync.ReadingWorkKind
import org.ptilo.infrastructure.sync.ReadingWorkRef
import org.ptilo.infrastructure.sync.SeenWork

@Serializable
data class QuickReviewSyncMetadata(
    val device: String = "",
    val tick: Long = 0,
    @SerialName("tc") val counter: Int = 0,
    val started: ReadingStamp = ReadingStamp(),
    val cursor: ReadingStamp = ReadingStamp(),
    @SerialName("pf") val preferences: ReadingStamp? = null,
    val closed: Set<String> = emptySet(),
    val latestStarted: ReadingBatchOrigin? = null,
    val pendingReview: ReadingReviewState? = null,
    val marksCleared: ReadingStamp = ReadingStamp(),
    @SerialName("vp") val viewport: ReadingStamp = ReadingStamp()
)

private fun QuickReviewReadState.decision() = when (this) {
    QuickReviewReadState.READ -> ReadingDecision.READ
    QuickReviewReadState.SKIPPED -> ReadingDecision.SKIP
    else -> ReadingDecision.AUTOMATIC
}

internal fun QuickReviewAccountSnapshot.trackLocalReadingChange(
    old: QuickReviewAccountSnapshot,
    decision: Pair<QuickReviewMedia, Long>?,
    reset: QuickReviewResetScope?,
    resetWork: Pair<QuickReviewMedia, Long>?,
    now: () -> Long,
    newId: () -> String
): QuickReviewAccountSnapshot {
    var metadata = sync
    fun stamp(): ReadingStamp {
        val device = metadata.device.ifEmpty(newId)
        val next = ReadingStamp(metadata.tick, device, metadata.counter).advance(now())
        metadata = metadata.copy(device = device, tick = next.tick, counter = next.counter)
        return next
    }
    val batch = currentBatch
    val previous = old.currentBatch
    if (previous?.id != batch?.id) {
        if (batch != null) {
            val start = stamp()
            metadata = metadata.copy(
                started = start, cursor = start, viewport = start,
                latestStarted = ReadingBatchOrigin(start, batch.id)
            )
        }
        if (previous != null) metadata = metadata.copy(
            closed = metadata.closed + previous.id,
            latestStarted = metadata.latestStarted ?: ReadingBatchOrigin(old.sync.started, previous.id)
        )
        metadata = metadata.copy(pendingReview = null)
    } else if (batch != null && previous != null) {
        // Position and scroll have independent generations; a scroll-only edit must not win the batch.
        if (batch.currentIndex != previous.currentIndex || batch.lastPageByWork != previous.lastPageByWork) {
            metadata = metadata.copy(cursor = stamp())
        }
        if (batch.scrollIndex != previous.scrollIndex || batch.scrollOffset != previous.scrollOffset) {
            metadata = metadata.copy(viewport = stamp())
        }
    }
    if (preferences != old.preferences) metadata = metadata.copy(preferences = stamp())

    // Stamp every row whose readable content changed, including page-only views (no decision argument).
    fun restamp(media: QuickReviewMedia): List<QuickReviewWorkState> {
        val before = old.marksFor(media).associateBy { it.workId }
        return marksFor(media).map { state ->
            val prev = before[state.workId]
            val changed = prev == null || prev.status != state.status || prev.seenPages != state.seenPages ||
                prev.lastPage != state.lastPage || prev.decisionVersion != state.decisionVersion ||
                prev.clearedStamp != state.clearedStamp
            if (changed) state.copy(version = stamp()) else state
        }
    }
    var nextWorks = restamp(QuickReviewMedia.ILLUSTRATIONS)
    var nextNovels = restamp(QuickReviewMedia.NOVELS)

    if (reset != null) {
        val clear = stamp()
        if (reset == QuickReviewResetScope.ACCOUNT) metadata = metadata.copy(marksCleared = clear)
        metadata = metadata.copy(viewport = clear)
        // An already-cleared row keeps its original tombstone; a fresh reset only stamps new targets.
        fun applyClear(media: QuickReviewMedia): List<QuickReviewWorkState> {
            val before = old.marksFor(media).associateBy { it.workId }
            val states = if (media == QuickReviewMedia.NOVELS) nextNovels else nextWorks
            return states.map { state ->
                if (state.clearedStamp == null || before[state.workId]?.clearedStamp != null) state else state.copy(
                    clearedStamp = clear,
                    version = clear,
                    // SKIPPED is preserved on reset; re-stamp it so it outlives the tombstone.
                    decisionVersion = if (state.status == QuickReviewReadState.SKIPPED)
                        ReadingDecisionVersion(ReadingDecision.SKIP, ReadingStamp(clear.tick + 1, clear.device))
                    else null
                )
            }
        }
        nextWorks = applyClear(QuickReviewMedia.ILLUSTRATIONS)
        nextNovels = applyClear(QuickReviewMedia.NOVELS)
        // Keep the local clock strictly ahead of the SKIP re-stamp above.
        metadata = metadata.copy(tick = clear.tick + 1, counter = 0)
    }

    if (resetWork != null) {
        val clear = stamp()
        val (media, id) = resetWork
        fun markCleared(states: List<QuickReviewWorkState>): List<QuickReviewWorkState> = states.map { state ->
            if (state.workId == id) state.copy(
                version = clear,
                clearedStamp = clear,
                decisionVersion = null
            ) else state
        }
        if (media == QuickReviewMedia.NOVELS) nextNovels = markCleared(nextNovels)
        else nextWorks = markCleared(nextWorks)
    }

    if (decision == null) return copy(works = nextWorks, novels = nextNovels, sync = metadata)
    val (media, id) = decision
    fun decide(states: List<QuickReviewWorkState>) = states.map { state ->
        if (state.workId != id) state else state.copy(decisionVersion = ReadingDecisionVersion(state.status.decision(), stamp()))
    }
    return if (media == QuickReviewMedia.NOVELS)
        copy(works = nextWorks, novels = decide(nextNovels), sync = metadata)
    else
        copy(works = decide(nextWorks), novels = nextNovels, sync = metadata)
}

internal fun QuickReviewAccountSnapshot.cloudMarks(): ReadingMarks {
    val rows = works.mapNotNull { it.cloudWork(ReadingWorkKind.IMAGE) } + novels.mapNotNull { it.cloudWork(ReadingWorkKind.NOVEL) }
    val tombstones = works.mapNotNull { state ->
        state.clearedStamp?.takeIf { it > ReadingStamp() }
            ?.let { ReadingTombstone(ReadingWorkRef(ReadingWorkKind.IMAGE, state.workId), it) }
    } + novels.mapNotNull { state ->
        state.clearedStamp?.takeIf { it > ReadingStamp() }
            ?.let { ReadingTombstone(ReadingWorkRef(ReadingWorkKind.NOVEL, state.workId), it) }
    }
    return ReadingMarks(rows, tombstones, sync.marksCleared)
}

private fun QuickReviewWorkState.cloudWork(kind: ReadingWorkKind): SeenWork? {
    val pages = seenPages.ifEmpty { if (status == QuickReviewReadState.VIEWED) setOf(0) else emptySet() }
    val decision = decisionVersion ?: status.decision().takeUnless { it == ReadingDecision.AUTOMATIC }
        ?.let { ReadingDecisionVersion(it, ReadingStamp()) }
    return if (workId > 0 && (pages.isNotEmpty() || decision != null || lastPage > 0))
        SeenWork(ReadingWorkRef(kind, workId), pages, decision, version, lastPage) else null
}

internal fun QuickReviewAccountSnapshot.withCloudMarks(marks: ReadingMarks): QuickReviewAccountSnapshot {
    var clock = ReadingStamp(sync.tick, sync.device, sync.counter)
    fun observe(stamp: ReadingStamp) { clock = clock.observe(stamp) }
    marks.works.forEach { row ->
        observe(row.version)
        row.decision?.let { observe(it.version) }
    }
    marks.cleared.forEach { observe(it.cleared) }
    observe(marks.clearedThrough)

    val clearedByWork = marks.cleared.associate { it.work to it.cleared }
    fun clearFor(work: ReadingWorkRef) = maxOf(marks.clearedThrough, clearedByWork[work] ?: ReadingStamp())

    // Apply clears to local rows too: an absent remote row must not keep a reset read alive.
    fun applyClear(current: List<QuickReviewWorkState>, kind: ReadingWorkKind) = current.map { state ->
        val clear = clearFor(ReadingWorkRef(kind, state.workId))
        if (clear <= ReadingStamp() || state.version > clear) state else state.copy(
            status = if (state.status == QuickReviewReadState.SKIPPED) state.status else QuickReviewReadState.UNREAD,
            seenPages = emptySet(), lastPage = 0, version = clear, clearedStamp = clear,
            ignoreBookmarkRead = true, revision = state.revision + 1
        )
    }

    fun apply(current: List<QuickReviewWorkState>, kind: ReadingWorkKind): List<QuickReviewWorkState> {
        val indexed = current.associateBy { it.workId }.toMutableMap()
        for (row in marks.works) {
            if (row.work.kind != kind) continue
            val clear = clearFor(row.work)
            if (clear > ReadingStamp() && row.version <= clear) continue
            val state = indexed[row.work.id] ?: QuickReviewWorkState(row.work.id)
            val status = when (row.decision?.decision) {
                ReadingDecision.READ -> QuickReviewReadState.READ
                ReadingDecision.SKIP -> QuickReviewReadState.SKIPPED
                else -> if (row.pages.isEmpty()) QuickReviewReadState.UNREAD else QuickReviewReadState.VIEWED
            }
            if (state.status != status || state.seenPages != row.pages || state.decisionVersion != row.decision ||
                state.version != row.version || state.lastPage != row.lastPage
            ) {
                val decisionChanged = state.cloudWork(kind)?.decision != row.decision
                indexed[row.work.id] = state.copy(
                    status = status, seenPages = row.pages, decisionVersion = row.decision, lastPage = row.lastPage,
                    version = maxOf(state.version, row.version), ignoreBookmarkRead = false,
                    revision = if (decisionChanged) state.revision + 1 else state.revision
                )
            }
        }
        return indexed.values.toList()
    }

    return copy(
        works = apply(applyClear(works, ReadingWorkKind.IMAGE), ReadingWorkKind.IMAGE),
        novels = apply(applyClear(novels, ReadingWorkKind.NOVEL), ReadingWorkKind.NOVEL),
        sync = sync.copy(tick = clock.tick, counter = clock.counter, marksCleared = maxOf(sync.marksCleared, marks.clearedThrough))
    )
}

internal fun QuickReviewAccountSnapshot.cloudReview(): ReadingReviewState {
    val batch = currentBatch?.takeIf { it.workIds.isNotEmpty() }?.let { local ->
        val kind = if (local.media == QuickReviewMedia.NOVELS) ReadingWorkKind.NOVEL else ReadingWorkKind.IMAGE
        ReadingReviewBatch(local.id, sync.started, sync.cursor, local.createdAt, local.source?.name,
            local.workIds.map { ReadingWorkRef(kind, it) }, local.currentIndex,
            local.workIds.mapIndexedNotNull { index, id -> local.lastPageByWork[id]?.let { index to it } }.toMap(),
            viewportVersion = sync.viewport, scrollIndex = local.scrollIndex, scrollOffset = local.scrollOffset)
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
    val observed = listOfNotNull(
        cloud.latestStarted?.stamp, incoming?.started, incoming?.positionVersion,
        incoming?.viewportVersion, prefs?.version
    ).maxOrNull()
    val clock = ReadingStamp(sync.tick, sync.device, sync.counter).let { base ->
        observed?.let(base::observe) ?: base
    }
    return copy(currentBatch = batch, preferences = decodedPrefs ?: preferences, sync = sync.copy(
        tick = clock.tick, counter = clock.counter,
        started = incoming?.started ?: ReadingStamp(), cursor = incoming?.positionVersion ?: ReadingStamp(),
        viewport = incoming?.viewportVersion ?: sync.viewport,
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
        // Values come from the already-merged wire batch; echoing them back keeps sync idempotent.
        currentIndex = current, scrollIndex = scrollIndex, scrollOffset = scrollOffset,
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
