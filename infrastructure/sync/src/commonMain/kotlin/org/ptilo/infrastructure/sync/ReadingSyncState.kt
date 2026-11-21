package org.ptilo.infrastructure.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReadingStamp(val tick: Long = 0, val device: String = "") : Comparable<ReadingStamp> {
    override fun compareTo(other: ReadingStamp) = compareValuesBy(this, other, ReadingStamp::tick, ReadingStamp::device)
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

@Serializable
data class SeenWork(
    @SerialName("w") val work: ReadingWorkRef,
    @SerialName("p") val pages: Set<Int> = emptySet(),
    @SerialName("d") val decision: ReadingDecisionVersion? = null
) {
    init { require(pages.all { it >= 0 }) }
}

@Serializable
data class ReadingMarks(val works: List<SeenWork> = emptyList()) {
    fun merge(other: ReadingMarks): ReadingMarks = ReadingMarks(
        (works + other.works).groupBy { it.work }.map { (work, rows) ->
            SeenWork(work, rows.flatMap { it.pages }.distinct().sorted().toSet(), rows.mapNotNull { it.decision }
                .maxWithOrNull(compareBy({ it.version }, { it.decision.ordinal })))
        }.sortedWith(compareBy({ it.work.kind }, { it.work.id }))
    )
}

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
    val pages: Map<Int, Int> = emptyMap()
) {
    init { require(id.isNotBlank() && order.isNotEmpty() && current in order.indices && pages.all { it.key in order.indices && it.value >= 0 }) }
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
        val next = listOfNotNull(batch, other.batch).filter { it.origin == newest && it.id !in closedIds }
            .maxByOrNull { it.positionVersion }
        val prefs = listOfNotNull(preferences, other.preferences).maxByOrNull { it.version }
        return ReadingReviewState(next, closedIds, prefs, newest)
    }
}
