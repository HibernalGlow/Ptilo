package org.ptilo.core.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Compact, deduplicated wire projection of a collected work. */
@Serializable
data class SyncedCollectedWork(
    @SerialName("s") val source: String = "pixiv",
    @SerialName("w") val id: Long,
    @SerialName("t") val title: String = "",
    @SerialName("au") val authorId: Long = 0L,
    @SerialName("an") val author: String = "",
    @SerialName("th") val thumb: String = "",
    @SerialName("tg") val tags: List<String> = emptyList(),
    @SerialName("r") val restriction: Int = 0,
    @SerialName("ai") val aiType: Int = 0,
    @SerialName("pa") val publishedAt: Long? = null,
    @SerialName("pd") val publishedDay: String? = null,
    @SerialName("b") val bookmarks: Long? = null,
    @SerialName("v") val views: Long? = null,
    @SerialName("wd") val width: Int = 0,
    @SerialName("ht") val height: Int = 0,
    @SerialName("pc") val pageCount: Int = 1,
    @SerialName("av") val authorAvatarUrl: String = "",
    @SerialName("bm") val isBookmarked: Boolean = false,
    @SerialName("o") val observedAt: Long? = null,
    @SerialName("u") val unchanged: Int = 0,
    /** A newer observation dropped the counter sharply; its metrics were not trusted. */
    @SerialName("rg") val regressed: Boolean = false
) {
    fun key(): Pair<String, Long> = source to id

    fun toCollectedWork(): CollectedPresetWork = CollectedPresetWork(
        id = id,
        title = title,
        authorId = authorId,
        author = author,
        thumb = thumb,
        tags = tags,
        restriction = restriction,
        aiType = aiType,
        publishedAt = publishedAt,
        publishedDay = publishedDay,
        bookmarks = bookmarks,
        views = views,
        source = source,
        width = width,
        height = height,
        pageCount = pageCount,
        authorAvatarUrl = authorAvatarUrl,
        isBookmarked = isBookmarked
    )

    companion object {
        private const val SUSPECT_WINDOW_MS = 7L * 24 * 3_600_000
        private const val SUSPECT_MIN_BOOKMARKS = 50L
        private const val SUSPECT_MIN_VIEWS = 500L
        private const val SUSPECT_RATIO = 0.8

        fun from(work: CollectedPresetWork, observedAt: Long?, unchanged: Int = 0): SyncedCollectedWork =
            SyncedCollectedWork(
                source = work.source,
                id = work.id,
                title = work.title,
                authorId = work.authorId,
                author = work.author,
                thumb = work.thumb,
                tags = work.tags,
                restriction = work.restriction,
                aiType = work.aiType,
                publishedAt = work.publishedAt,
                publishedDay = work.publishedDay,
                bookmarks = work.bookmarks,
                views = work.views,
                width = work.width,
                height = work.height,
                pageCount = work.pageCount,
                authorAvatarUrl = work.authorAvatarUrl,
                isBookmarked = work.isBookmarked,
                observedAt = observedAt,
                unchanged = unchanged
            )

        fun mergePair(a: SyncedCollectedWork, b: SyncedCollectedWork): SyncedCollectedWork {
            val aObs = a.observedAt ?: Long.MIN_VALUE
            val bObs = b.observedAt ?: Long.MIN_VALUE
            val primary = when {
                aObs != bObs -> if (aObs > bObs) a else b
                (a.bookmarks ?: -1L) != (b.bookmarks ?: -1L) -> if ((a.bookmarks ?: -1L) >= (b.bookmarks ?: -1L)) a else b
                (a.views ?: -1L) != (b.views ?: -1L) -> if ((a.views ?: -1L) >= (b.views ?: -1L)) a else b
                else -> if (a.title.length >= b.title.length) a else b
            }
            val secondary = if (primary === a) b else a
            // A newer observation that loses most of its counters is more likely stale/cached data than a real drop.
            val suspicious = suspiciousDrop(primary, secondary)
            val metrics = if (suspicious) secondary else primary
            return primary.copy(
                title = primary.title.ifBlank { secondary.title },
                authorId = primary.authorId.takeIf { it != 0L } ?: secondary.authorId,
                author = primary.author.ifBlank { secondary.author },
                thumb = primary.thumb.ifBlank { secondary.thumb },
                tags = primary.tags.ifEmpty { secondary.tags },
                publishedAt = primary.publishedAt ?: secondary.publishedAt,
                publishedDay = primary.publishedDay ?: secondary.publishedDay,
                bookmarks = metrics.bookmarks ?: primary.bookmarks,
                views = metrics.views ?: primary.views,
                width = primary.width.takeIf { it > 0 } ?: secondary.width,
                height = primary.height.takeIf { it > 0 } ?: secondary.height,
                pageCount = maxOf(primary.pageCount, secondary.pageCount).coerceAtLeast(1),
                authorAvatarUrl = primary.authorAvatarUrl.ifBlank { secondary.authorAvatarUrl },
                isBookmarked = primary.isBookmarked || secondary.isBookmarked,
                observedAt = listOfNotNull(a.observedAt, b.observedAt).maxOrNull(),
                unchanged = if (primary.observedAt == secondary.observedAt) maxOf(primary.unchanged, secondary.unchanged) else primary.unchanged,
                regressed = primary.regressed || secondary.regressed || suspicious
            )
        }

        /**
         * Guards against a device writing a newer timestamp for stale metrics: when the newer sample
         * drops a well-established counter by more than [SUSPECT_RATIO] within [SUSPECT_WINDOW_MS],
         * the older numbers are kept and the row is flagged instead of silently regressing.
         */
        private fun suspiciousDrop(newer: SyncedCollectedWork, older: SyncedCollectedWork): Boolean {
            val newAt = newer.observedAt ?: return false
            val oldAt = older.observedAt ?: return false
            if (newAt - oldAt > SUSPECT_WINDOW_MS) return false
            val bookmarksDrop = newer.bookmarks != null && older.bookmarks != null &&
                older.bookmarks >= SUSPECT_MIN_BOOKMARKS && newer.bookmarks < older.bookmarks * SUSPECT_RATIO
            val viewsDrop = newer.views != null && older.views != null &&
                older.views >= SUSPECT_MIN_VIEWS && newer.views < older.views * SUSPECT_RATIO
            return bookmarksDrop || viewsDrop
        }
    }
}

/** Compact link referencing a work stored once in [PresetCollectionSyncArchive.works]. */
@Serializable
data class SyncedPresetLink(
    @SerialName("s") val source: String = "pixiv",
    @SerialName("w") val workId: Long,
    @SerialName("la") val linkedAt: Long = 0L,
    @SerialName("fb") val frozenBookmarks: Long? = null,
    @SerialName("fv") val frozenViews: Long? = null,
    @SerialName("fo") val frozenObservedAt: Long? = null
) {
    fun key(): Pair<String, Long> = source to workId

    companion object {
        fun mergePair(a: SyncedPresetLink, b: SyncedPresetLink): SyncedPresetLink {
            val aFo = a.frozenObservedAt ?: Long.MIN_VALUE
            val bFo = b.frozenObservedAt ?: Long.MIN_VALUE
            val newerFrozen = if (aFo >= bFo) a else b
            val olderFrozen = if (newerFrozen === a) b else a
            return SyncedPresetLink(
                source = a.source,
                workId = a.workId,
                linkedAt = maxOf(a.linkedAt, b.linkedAt),
                frozenBookmarks = newerFrozen.frozenBookmarks ?: olderFrozen.frozenBookmarks,
                frozenViews = newerFrozen.frozenViews ?: olderFrozen.frozenViews,
                frozenObservedAt = listOfNotNull(a.frozenObservedAt, b.frozenObservedAt).maxOrNull()
            )
        }
    }
}

@Serializable
data class SyncedPresetVersion(
    @SerialName("i") val id: String,
    @SerialName("p") val presetId: String,
    @SerialName("f") val fingerprint: String,
    @SerialName("c") val createdAt: Long,
    @SerialName("a") val archivedAt: Long? = null,
    @SerialName("s") val seenAt: Long = 0L,
    @SerialName("wt") val waterTime: Long? = null,
    @SerialName("wi") val waterId: Long? = null,
    @SerialName("l") val links: List<SyncedPresetLink> = emptyList()
)

@Serializable
data class SyncedPopularitySnapshot(
    @SerialName("s") val source: String = "pixiv",
    @SerialName("w") val workId: Long,
    @SerialName("t") val capturedAt: Long,
    @SerialName("b") val bookmarks: Long,
    @SerialName("v") val views: Long
)

/**
 * Deletion marker for a collected revision or a single work link.
 * Without it a removed preset resurrects on every sync because merging is a pure union.
 */
@Serializable
data class SyncedPresetRemoval(
    @SerialName("r") val revisionId: String,
    @SerialName("p") val presetId: String = "",
    /** Blank source marks the whole revision as removed. */
    @SerialName("s") val source: String = "",
    /** Negative id marks the whole revision as removed. */
    @SerialName("w") val workId: Long = -1L,
    @SerialName("t") val removedAt: Long
) {
    val wholeRevision: Boolean get() = source.isEmpty() && workId < 0
}

/** Merge counters reported by a collection sync so the UI can say who won. */
data class PresetCollectionMergeDelta(val localWins: Int = 0, val remoteWins: Int = 0)

data class PresetCollectionMerge(
    val archive: PresetCollectionSyncArchive,
    val delta: PresetCollectionMergeDelta = PresetCollectionMergeDelta()
)

/**
 * Account-scoped preset collection archive for cloud sync.
 * Deliberately excludes transient local run/lease tables and deduplicates works across presets.
 * Bounded mirror: local storage is never pruned by cloud retention caps.
 */
@Serializable
data class PresetCollectionSyncArchive(
    @SerialName("v") val versions: List<SyncedPresetVersion> = emptyList(),
    @SerialName("w") val works: List<SyncedCollectedWork> = emptyList(),
    @SerialName("sn") val snapshots: List<SyncedPopularitySnapshot> = emptyList(),
    @SerialName("rm") val removals: List<SyncedPresetRemoval> = emptyList()
) {
    fun merge(other: PresetCollectionSyncArchive, now: Long): PresetCollectionSyncArchive {
        // 1. Merge removal tombstones first: they prune revisions and links before any dedup.
        val mergedRemovals = (removals + other.removals)
            .filter { it.revisionId.isNotBlank() }
            .groupBy { Triple(it.revisionId, it.source, it.workId) }
            .values
            .map { group -> group.maxBy { it.removedAt } }
            .sortedByDescending { it.removedAt }
            .take(MAX_REMOVALS)
            .sortedWith(compareBy({ it.revisionId }, { it.source }, { it.workId }))
        val removedRevisions = mergedRemovals.filter { it.wholeRevision }.associate { it.revisionId to it.removedAt }
        val removedLinks = mergedRemovals.filterNot { it.wholeRevision }
            .associate { Triple(it.revisionId, it.source, it.workId) to it.removedAt }

        // 2. Merge versions by exact id, dropping anything deleted after it was created.
        val byId = (versions + other.versions)
            .filter { it.id.isNotBlank() && it.presetId.isNotBlank() }
            .filter { removedRevisions[it.id]?.let { removed -> removed >= it.createdAt } != true }
            .groupBy { it.id }
            .values
            .map { group -> mergeVersionGroup(group, removedLinks) }

        // 3. Converge duplicate active revisions created offline on different devices for the same (presetId, fingerprint).
        val activeGroups = byId.filter { it.archivedAt == null }.groupBy { it.presetId to it.fingerprint }
        val convergedActive = activeGroups.values.map { group -> mergeVersionGroup(group, removedLinks) }
        val archived = byId.filter { it.archivedAt != null }

        // 4. Retain all active versions + up to MAX_ARCHIVED_PER_PRESET newest archived versions per preset.
        val retainedVersions = (convergedActive + archived)
            .groupBy { it.presetId }
            .values
            .flatMap { perPreset ->
                val activeList = perPreset.filter { it.archivedAt == null }
                    .sortedWith(compareBy<SyncedPresetVersion> { it.createdAt }.thenBy { it.id })
                val archivedList = perPreset.filter { it.archivedAt != null }
                    .sortedWith(compareByDescending<SyncedPresetVersion> { it.archivedAt ?: 0L }.thenByDescending { it.createdAt }.thenBy { it.id })
                    .take(MAX_ARCHIVED_PER_PRESET)
                activeList + archivedList
            }
            .sortedWith(compareBy<SyncedPresetVersion> { it.presetId }.thenBy { it.archivedAt ?: Long.MAX_VALUE }.thenBy { it.createdAt }.thenBy { it.id })

        // 5. Merge deduplicated works and retain up to MAX_WORKS prioritizing works linked by retained versions.
        val referencedKeys = retainedVersions.asSequence().flatMap { it.links.asSequence() }.map { it.key() }.toSet()
        val mergedWorks = (works + other.works)
            .groupBy { it.key() }
            .values
            .map { group -> group.reduce(SyncedCollectedWork::mergePair) }
            .filter { it.key() in referencedKeys }
            .sortedWith(
                compareByDescending<SyncedCollectedWork> { it.observedAt ?: 0L }
                    .thenByDescending { it.publishedAt ?: 0L }
                    .thenBy { it.source }
                    .thenBy { it.id }
            )
            .take(MAX_WORKS)
        val retainedWorkKeys = mergedWorks.mapTo(HashSet()) { it.key() }

        // 6. Trim links to retained works and sort deterministically.
        val finalVersions = retainedVersions.map { version ->
            version.copy(
                links = version.links
                    .filter { it.key() in retainedWorkKeys }
                    .sortedWith(compareBy<SyncedPresetLink> { it.source }.thenBy { it.workId })
            )
        }

        // 7. Merge popularity snapshots for retained works, keeping earliest + latest snapshots per work.
        val mergedSnapshots = (snapshots + other.snapshots)
            .asSequence()
            .filter { (it.source to it.workId) in retainedWorkKeys && it.capturedAt <= now + 86_400_000L }
            .groupBy { Triple(it.source, it.workId, it.capturedAt) }
            .values
            .map { rows -> rows.maxWith(compareBy<SyncedPopularitySnapshot> { it.bookmarks }.thenBy { it.views }) }
            .groupBy { it.source to it.workId }
            .values
            .flatMap { perWork -> retainSnapshots(perWork) }
            .sortedWith(compareBy<SyncedPopularitySnapshot> { it.source }.thenBy { it.workId }.thenBy { it.capturedAt })

        return PresetCollectionSyncArchive(
            versions = finalVersions,
            works = mergedWorks,
            snapshots = mergedSnapshots,
            removals = mergedRemovals
        )
    }

    /** Per-item winner counts used by the sync status line. */
    fun deltaAgainst(remote: PresetCollectionSyncArchive): PresetCollectionMergeDelta {
        val mine = versions.associateBy { it.id }
        val theirs = remote.versions.associateBy { it.id }
        var localWins = 0
        var remoteWins = 0
        for (id in mine.keys + theirs.keys) {
            when {
                theirs[id] == null -> localWins++
                mine[id] == null -> remoteWins++
                mine.getValue(id).seenAt > theirs.getValue(id).seenAt -> localWins++
                theirs.getValue(id).seenAt > mine.getValue(id).seenAt -> remoteWins++
            }
        }
        val myWorks = works.associateBy { it.key() }
        val theirWorks = remote.works.associateBy { it.key() }
        for (key in myWorks.keys + theirWorks.keys) {
            val a = myWorks[key]
            val b = theirWorks[key]
            when {
                b == null -> localWins++
                a == null -> remoteWins++
                (a.observedAt ?: Long.MIN_VALUE) > (b.observedAt ?: Long.MIN_VALUE) -> localWins++
                (b.observedAt ?: Long.MIN_VALUE) > (a.observedAt ?: Long.MIN_VALUE) -> remoteWins++
            }
        }
        return PresetCollectionMergeDelta(localWins, remoteWins)
    }

    companion object {
        const val MAX_ARCHIVED_PER_PRESET = 3
        const val MAX_WORKS = 12_000
        const val MAX_SNAPSHOTS_PER_WORK = 24
        const val MAX_REMOVALS = 4_000

        private fun mergeVersionGroup(
            group: List<SyncedPresetVersion>,
            removedLinks: Map<Triple<String, String, Long>, Long>
        ): SyncedPresetVersion {
            val canonical = group.minWith(compareBy<SyncedPresetVersion> { it.createdAt }.thenBy { it.id })
            val mergedLinks = group.asSequence()
                .flatMap { version -> version.links.asSequence().map { version.id to it } }
                .filter { (revisionId, link) ->
                    removedLinks[Triple(revisionId, link.source, link.workId)]?.let { it >= link.linkedAt } != true
                }
                .map { it.second }
                .groupBy { it.key() }
                .values
                .map { links -> links.reduce(SyncedPresetLink::mergePair) }
                .sortedWith(compareBy<SyncedPresetLink> { it.source }.thenBy { it.workId })
            val oldestWater = group.mapNotNull { v -> v.waterTime?.let { t -> PresetWatermark(t, v.waterId ?: 0L) } }
                .minWithOrNull(compareBy<PresetWatermark> { it.publishedAt }.thenBy { it.workId })
            return canonical.copy(
                createdAt = group.minOf { it.createdAt },
                archivedAt = group.mapNotNull { it.archivedAt }.minOrNull(),
                seenAt = group.maxOf { it.seenAt },
                waterTime = oldestWater?.publishedAt,
                waterId = oldestWater?.workId,
                links = mergedLinks
            )
        }

        private fun retainSnapshots(perWork: List<SyncedPopularitySnapshot>): List<SyncedPopularitySnapshot> {
            val sorted = perWork.sortedBy { it.capturedAt }
            if (sorted.size <= MAX_SNAPSHOTS_PER_WORK) return sorted
            // Keep the earliest baseline snapshot + newest (MAX - 1) snapshots for accurate growth rate ranking.
            return listOf(sorted.first()) + sorted.takeLast(MAX_SNAPSHOTS_PER_WORK - 1)
        }
    }
}

/** Capture and merge preset collection data under a single storage transaction. */
interface PresetCollectionSyncRepository {
    val presetCollectionSyncChanges: Flow<Long>

    /** Snapshot of the account's collection archive, normalized for transport. */
    suspend fun captureCollectionArchive(accountId: Long, now: Long): PresetCollectionSyncArchive

    suspend fun mergeCollectionArchive(
        accountId: Long,
        remote: PresetCollectionSyncArchive,
        now: Long
    ): PresetCollectionSyncArchive

    /** Same merge, additionally reporting how many items each side contributed. */
    suspend fun mergeCollectionArchiveWithDelta(
        accountId: Long,
        remote: PresetCollectionSyncArchive,
        now: Long
    ): PresetCollectionMerge = PresetCollectionMerge(mergeCollectionArchive(accountId, remote, now))
}
