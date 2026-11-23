package org.ptilo.infrastructure.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.ptilo.core.domain.statistics.BehaviorEvent
import org.ptilo.core.domain.statistics.BehaviorEventType
import org.ptilo.core.domain.statistics.DiscoverySource

/** Wire projection of a behavior event. Enums are stored by name, never by ordinal. */
@Serializable
data class SyncedBehaviorEvent(
    @SerialName("i") val eventId: String,
    @SerialName("t") val eventType: String,
    @SerialName("o") val occurredAt: Long,
    @SerialName("a") val accountId: Long = 0L,
    @SerialName("w") val workId: Long = 0L,
    @SerialName("wt") val workType: String = "illust",
    @SerialName("au") val authorId: Long = 0L,
    @SerialName("an") val authorName: String = "",
    @SerialName("tg") val tags: List<String> = emptyList(),
    @SerialName("s") val source: String = "UNKNOWN",
    @SerialName("q") val queryText: String = "",
    @SerialName("pc") val pageCount: Int = 1,
    @SerialName("ff") val fileFormat: String = "",
    @SerialName("fb") val fileBytes: Long = 0L,
    @SerialName("d") val durationMs: Long = 0L,
    @SerialName("r") val isR18: Boolean = false,
    @SerialName("ai") val isAi: Boolean = false,
    @SerialName("sid") val sessionId: String = ""
) {
    /** Stable content key so duplicate ids converge on exactly one representation. */
    fun canonicalKey(): String = listOf(
        eventType, occurredAt.toString(), workId.toString(), workType, authorId.toString(), authorName,
        tags.joinToString("\u0001"), source, queryText, pageCount.toString(), fileFormat,
        fileBytes.toString(), durationMs.toString(), isR18.toString(), isAi.toString(), sessionId
    ).joinToString("\u0002")

    fun toDomain(accountId: Long): BehaviorEvent? {
        val type = runCatching { BehaviorEventType.valueOf(eventType) }.getOrNull() ?: return null
        val origin = runCatching { DiscoverySource.valueOf(source) }.getOrNull() ?: return null
        return BehaviorEvent(
            eventId = eventId, accountId = accountId, eventType = type, occurredAt = occurredAt,
            workId = workId, workType = workType, authorId = authorId, authorName = authorName,
            tags = tags, source = origin, queryText = queryText, pageCount = pageCount,
            fileFormat = fileFormat, fileBytes = fileBytes, durationMs = durationMs,
            isR18 = isR18, isAi = isAi, sessionId = sessionId
        )
    }

    companion object {
        fun from(event: BehaviorEvent) = SyncedBehaviorEvent(
            eventId = event.eventId, eventType = event.eventType.name, occurredAt = event.occurredAt,
            accountId = event.accountId, workId = event.workId, workType = event.workType,
            authorId = event.authorId, authorName = event.authorName, tags = event.tags,
            source = event.source.name, queryText = event.queryText, pageCount = event.pageCount,
            fileFormat = event.fileFormat, fileBytes = event.fileBytes, durationMs = event.durationMs,
            isR18 = event.isR18, isAi = event.isAi, sessionId = event.sessionId
        )
    }
}

/**
 * Account-scoped behavior archive. The cloud copy is a bounded mirror: local data is never pruned
 * by these caps, and imports only add events.
 */
@Serializable
data class StatisticsSyncArchive(
    @SerialName("e") val events: List<SyncedBehaviorEvent> = emptyList(),
    @SerialName("d") val deleted: Set<String> = emptySet(),
    @SerialName("c") val clearedThrough: Long = 0L
) {
    fun merge(other: StatisticsSyncArchive, now: Long): StatisticsSyncArchive {
        val clear = maxOf(clearedThrough, other.clearedThrough).coerceAtMost(now)
        val removed = (deleted + other.deleted).toList().sorted().take(MAX_DELETED).toSet()
        val merged = (events + other.events).asSequence()
            .filter { it.eventId.isNotBlank() && it.eventId !in removed && it.occurredAt > clear }
            .groupBy { it.eventId }.values
            .map { rows -> rows.maxWith(compareBy<SyncedBehaviorEvent> { it.occurredAt }.thenBy { it.canonicalKey() }) }
            .toList()
        return StatisticsSyncArchive(retain(merged.map(::clamp), now), removed, clear)
    }

    companion object {
        const val RETENTION_DAYS = 30
        const val MAX_NON_HEARTBEAT = 5_000
        const val MAX_HEARTBEATS = 900
        const val HEARTBEAT_BUCKET_MS = 30 * 60_000L
        const val MAX_DELETED = 2_000
        private const val MAX_TEXT = 160
        private const val MAX_AUTHOR = 80
        private const val MAX_TAGS = 12
        private const val MAX_TAG_LEN = 48
        private const val MAX_SHORT = 64
        const val HEARTBEAT = "SESSION_HEARTBEAT"

        fun clamp(event: SyncedBehaviorEvent) = event.copy(
            queryText = event.queryText.take(MAX_TEXT),
            authorName = event.authorName.take(MAX_AUTHOR),
            tags = event.tags.take(MAX_TAGS).map { it.take(MAX_TAG_LEN) },
            sessionId = event.sessionId.take(MAX_SHORT),
            workType = event.workType.take(16),
            fileFormat = event.fileFormat.take(16)
        )

        /** Deterministic, absolute-time retention: no oscillation between two devices. */
        fun retain(events: List<SyncedBehaviorEvent>, now: Long): List<SyncedBehaviorEvent> {
            val cutoff = now - RETENTION_DAYS * 86_400_000L
            val eligible = events.filter { it.occurredAt > cutoff }
            val heartbeats = eligible.filter { it.eventType == HEARTBEAT }
                .groupBy { it.occurredAt / HEARTBEAT_BUCKET_MS }.values
                .map { bucket -> bucket.maxWith(compareBy<SyncedBehaviorEvent> { it.occurredAt }.thenBy { it.eventId }) }
                .sortedByDescending { it.occurredAt }.take(MAX_HEARTBEATS)
            val others = eligible.filter { it.eventType != HEARTBEAT }
                .sortedWith(compareByDescending<SyncedBehaviorEvent> { it.occurredAt }.thenBy { it.eventId })
                .take(MAX_NON_HEARTBEAT)
            return (heartbeats + others)
                .sortedWith(compareByDescending<SyncedBehaviorEvent> { it.occurredAt }.thenBy { it.eventId })
        }

        fun fromEvents(events: List<BehaviorEvent>, deleted: Set<String>, clearedThrough: Long, now: Long) =
            StatisticsSyncArchive(retain(events.map(SyncedBehaviorEvent::from).map(::clamp), now), deleted, clearedThrough)
    }
}
