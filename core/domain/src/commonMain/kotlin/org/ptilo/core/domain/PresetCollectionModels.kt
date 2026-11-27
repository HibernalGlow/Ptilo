package org.ptilo.core.domain

import kotlinx.serialization.Serializable

@Serializable
data class PresetCollectionConfig(
    val automatic: Boolean = false,
    val onOpen: Boolean = false,
    val onStartup: Boolean = true,
    val onNetworkRestored: Boolean = true,
    val incrementalMinutes: Int = 360,
    val refreshMinutes: Int = 1440,
    val maxPages: Int = 40,
    val captureSnapshots: Boolean = true,
    val newestMinutes: Int = 360,
    val recentMinutes: Int = 2_880,
    val olderMinutes: Int = 43_200,
    val maxDetailsPerRun: Int = 220,
    val unrestrictedTimeRange: Boolean = false
)

@Serializable
data class PresetCollectionConditions(
    val wifiOnly: Boolean = false,
    val charging: Boolean = false,
    val batteryNotLow: Boolean = true,
    val deviceIdle: Boolean = false
)

@Serializable
enum class PresetCollectionMode { BACKFILL, INCREMENTAL, SNAPSHOT_REFRESH }

@Serializable
enum class PresetCollectionTrigger { MANUAL, PERIODIC, STARTUP, PRESET_OPEN, NETWORK_RESTORED, CLI }

@Serializable
enum class PresetRunStatus { QUEUED, DISCOVERING, UPDATING, PAUSED, PARTIAL, COMPLETED, FAILED, CANCELLED }

@Serializable
data class PresetDateWindow(val from: String? = null, val to: String? = null) {
    val isUnrestricted: Boolean get() = from == null && to == null
}

@Serializable
data class PresetWatermark(val publishedAt: Long, val workId: Long)

@Serializable
data class PresetCollectionCheckpoint(
    val anchorDay: String,
    val windows: List<PresetDateWindow>,
    val cursor: String? = null,
    val windowPages: Int = 0,
    val visitedCursors: List<String> = emptyList(),
    val knownTailIds: List<Long> = emptyList(),
    val observedWatermark: PresetWatermark? = null,
    val coverageIncomplete: Boolean = false,
    val detailFailures: Int = 0,
    val detailAfterId: Long = 0,
    val retryWorkIds: List<Long> = emptyList(),
    val unavailableWorkIds: List<Long> = emptyList()
)

@Serializable
data class PresetCollectionRun(
    val id: String,
    val revisionId: String,
    val accountId: Long,
    val mode: PresetCollectionMode,
    val trigger: PresetCollectionTrigger,
    val status: PresetRunStatus,
    val checkpoint: PresetCollectionCheckpoint,
    val startedAt: Long,
    val updatedAt: Long,
    val pages: Int = 0,
    val newWorks: Int = 0,
    val updatedWorks: Int = 0,
    val reason: String? = null,
    val retryAt: Long? = null,
    val attempts: Int = 0
)

data class PresetCollectionRevision(
    val id: String,
    val accountId: Long,
    val presetId: String,
    val fingerprint: String,
    val createdAt: Long,
    val archivedAt: Long?,
    val seenAt: Long,
    val watermark: PresetWatermark?
)

@Serializable
data class CollectedPresetWork(
    val id: Long,
    val title: String,
    val authorId: Long,
    val author: String,
    val thumb: String,
    val tags: List<String>,
    val restriction: Int,
    val aiType: Int,
    val publishedAt: Long?,
    val publishedDay: String?,
    val bookmarks: Long?,
    val views: Long?,
    val source: String = "pixiv",
    val width: Int = 0,
    val height: Int = 0,
    val pageCount: Int = 1,
    val authorAvatarUrl: String = "",
    val isBookmarked: Boolean = false,
    val type: String = "illust"
)

data class PresetWorkUpdate(
    val work: CollectedPresetWork,
    val observedAt: Long?,
    val unchangedCount: Int
)

data class PresetCollectionPage(val works: List<CollectedPresetWork>, val nextCursor: String?)

class PresetCollectionNetworkException(val status: Int? = null, val retryAfterMs: Long? = null) :
    Exception(status?.let { "Pixiv HTTP $it" } ?: "Pixiv network unavailable")

interface PresetCollectionGateway {
    suspend fun searchCollectionPage(accountId: Long, settings: PtiloSettings, query: String, filter: ShaftSearchFilterV3,
                                     today: String, cursor: String?): PresetCollectionPage
    suspend fun collectionWork(accountId: Long, settings: PtiloSettings, id: Long): CollectedPresetWork
}
