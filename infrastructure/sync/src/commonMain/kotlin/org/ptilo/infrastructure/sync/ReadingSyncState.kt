package org.ptilo.infrastructure.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Hybrid logical clock stamp: [tick] carries the physical wall clock, [counter] orders edits made
 * inside the same millisecond, and [device] is only the final tie-break.
 */
@Serializable
data class ReadingStamp(
    val tick: Long = 0,
    val device: String = "",
    @SerialName("c") val counter: Int = 0
) : Comparable<ReadingStamp> {
    override fun compareTo(other: ReadingStamp) =
        compareValuesBy(this, other, ReadingStamp::tick, ReadingStamp::counter, ReadingStamp::device)

    /** Next local stamp: never behind the wall clock, and strictly after this one inside the same tick. */
    fun advance(now: Long, device: String = this.device): ReadingStamp =
        if (now > tick) ReadingStamp(now, device) else ReadingStamp(tick, device, counter + 1)

    /** Move this clock past a remote stamp without adopting the remote device id. */
    fun observe(seen: ReadingStamp): ReadingStamp =
        if (seen > this) ReadingStamp(seen.tick, device, seen.counter) else this
}

/** How many items each side contributed to a merge, for the sync status line. */
@Serializable
data class MergeDelta(val localWins: Int = 0, val remoteWins: Int = 0) {
    val isEmpty: Boolean get() = localWins == 0 && remoteWins == 0

    operator fun plus(other: MergeDelta) = MergeDelta(localWins + other.localWins, remoteWins + other.remoteWins)
}

/** Counts per-work winners between a local and a remote marks snapshot. */
fun readingMergeDelta(local: ReadingMarks, remote: ReadingMarks): MergeDelta {
    val localRows = local.works.associateBy { it.work }
    val remoteRows = remote.works.associateBy { it.work }
    var localWins = 0
    var remoteWins = 0
    for (work in localRows.keys + remoteRows.keys) {
        val mine = localRows[work]
        val theirs = remoteRows[work]
        when {
            theirs == null -> localWins++
            mine == null -> remoteWins++
            mine.version > theirs.version -> localWins++
            theirs.version > mine.version -> remoteWins++
        }
    }
    when {
        remote.clearedThrough > local.clearedThrough -> remoteWins++
        local.clearedThrough > remote.clearedThrough -> localWins++
    }
    return MergeDelta(localWins, remoteWins)
}

@Serializable
enum class ReadingWorkKind { @SerialName("i") IMAGE, @SerialName("n") NOVEL }

@Serializable
data class ReadingWorkRef(@SerialName("k") val kind: ReadingWorkKind, @SerialName("i") val id: Long) {
    init { require(id > 0) }
}

@Serializable
enum class ReadingDecision { @SerialName("a") AUTOMATIC, @SerialName("r") READ, @SerialName("s") SKIP }

@Serializable
data class ReadingDecisionVersion(
    @SerialName("d") val decision: ReadingDecision,
    @SerialName("v") val version: ReadingStamp
)

/** A per-work reset marker. Rows older than [cleared] are discarded during merge. */
@Serializable
data class ReadingTombstone(
    @SerialName("w") val work: ReadingWorkRef,
    @SerialName("v") val cleared: ReadingStamp
)

@Serializable
data class SeenWork(
    @SerialName("w") val work: ReadingWorkRef,
    @SerialName("p") val pages: Set<Int> = emptySet(),
    @SerialName("d") val decision: ReadingDecisionVersion? = null,
    /** Logical last-change generation for this row; zero means "legacy / undated". */
    @SerialName("v") val version: ReadingStamp = ReadingStamp(),
    /** Last page opened for this work outside a batch. */
    @SerialName("l") val lastPage: Int = 0
) {
    init { require(pages.all { it >= 0 } && lastPage >= 0) }
}

@Serializable
data class ReadingMarks(
    val works: List<SeenWork> = emptyList(),
    @SerialName("cleared") val cleared: List<ReadingTombstone> = emptyList(),
    /** Account-wide reset generation; supersedes every per-work tombstone. */
    @SerialName("clearedThrough") val clearedThrough: ReadingStamp = ReadingStamp()
) {
    fun merge(other: ReadingMarks): ReadingMarks {
        val watermark = maxOf(clearedThrough, other.clearedThrough)
        val tombstones = (cleared + other.cleared)
            .groupBy { it.work }
            .mapValues { (_, rows) -> rows.maxOf { it.cleared } }
            .filterValues { it > watermark }
            .map { (work, stamp) -> ReadingTombstone(work, stamp) }
            .sortedWith(compareBy({ it.work.kind }, { it.work.id }))
            .take(MAX_TOMBSTONES)
        val byWork = tombstones.associate { it.work to it.cleared }
        val mergedWorks = (works + other.works).mapNotNull { row ->
            val clear = maxOf(watermark, byWork[row.work] ?: ReadingStamp())
            // A zero clear is "no reset"; never drop undated legacy rows because of it.
            if (clear > ReadingStamp() && row.version <= clear) null else row
        }.groupBy { it.work }.map { (work, rows) ->
            SeenWork(
                work = work,
                pages = rows.flatMap { it.pages }.distinct().sorted().toSet(),
                decision = rows.mapNotNull { it.decision }
                    .maxWithOrNull(compareBy({ it.version }, { it.decision.ordinal })),
                version = rows.maxOf { it.version },
                lastPage = rows.maxByOrNull { it.version }?.lastPage ?: 0
            )
        }.sortedWith(compareBy({ it.work.kind }, { it.work.id }))
        return ReadingMarks(mergedWorks, tombstones, watermark)
    }
}

private const val MAX_TOMBSTONES = 2000

@Serializable
data class ReadingReviewPreferences(
    val version: ReadingStamp,
    val layout: String,
    val source: String,
    val batchSize: Int,
    val filterRead: Boolean,
    val includePartial: Boolean,
    val media: String
)

@Serializable
data class ReadingReviewBatch(
    val id: String,
    val started: ReadingStamp,
    val positionVersion: ReadingStamp = started,
    val createdAt: Long,
    val source: String? = null,
    val order: List<ReadingWorkRef>,
    val current: Int = 0,
    val pages: Map<Int, Int> = emptyMap(),
    /** Separate generation so a scroll-only edit cannot win the whole batch via positionVersion. */
    @SerialName("sv") val viewportVersion: ReadingStamp = started,
    @SerialName("si") val scrollIndex: Int = 0,
    @SerialName("so") val scrollOffset: Int = 0
) {
    init {
        require(id.isNotBlank() && order.isNotEmpty() && current in order.indices &&
            pages.all { it.key in order.indices && it.value >= 0 } && scrollIndex >= 0 && scrollOffset >= 0)
    }
}

@Serializable
data class ReadingBatchOrigin(val stamp: ReadingStamp, val id: String) : Comparable<ReadingBatchOrigin> {
    override fun compareTo(other: ReadingBatchOrigin) = compareValuesBy(this, other, ReadingBatchOrigin::stamp, ReadingBatchOrigin::id)
}

val ReadingReviewBatch.origin: ReadingBatchOrigin get() = ReadingBatchOrigin(started, id)

@Serializable
data class ReadingReviewState(
    val batch: ReadingReviewBatch? = null,
    val closed: Set<String> = emptySet(),
    val preferences: ReadingReviewPreferences? = null,
    val latestStarted: ReadingBatchOrigin? = null
) {
    fun merge(other: ReadingReviewState): ReadingReviewState {
        val closedIds = (closed + other.closed).sorted().toSet()
        val newest = listOfNotNull(latestStarted, other.latestStarted, batch?.origin, other.batch?.origin).maxOrNull()
        val candidates = listOfNotNull(batch, other.batch).filter { it.origin == newest && it.id !in closedIds }
        val winner = candidates.maxByOrNull { it.positionVersion }
        // Position and viewport merge independently; scroll never leaks between batch ids.
        val next = winner?.let { w ->
            val scroll = candidates.filter { it.id == w.id }.maxByOrNull { it.viewportVersion } ?: w
            w.copy(
                viewportVersion = maxOf(w.viewportVersion, scroll.viewportVersion),
                scrollIndex = scroll.scrollIndex,
                scrollOffset = scroll.scrollOffset
            )
        }
        val prefs = listOfNotNull(preferences, other.preferences).maxByOrNull { it.version }
        return ReadingReviewState(next, closedIds, prefs, newest)
    }
}
