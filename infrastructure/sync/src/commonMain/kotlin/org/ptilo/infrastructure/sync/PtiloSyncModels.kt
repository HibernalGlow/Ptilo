/*
 * Ptilo Cloud Sync Models & Three-Way Merge Engine
 * Inspired by NeriPlayer (:sync / :model) under GNU GPL v3.0
 * Upstream reference: https://github.com/cwuom/NeriPlayer
 */
package org.ptilo.infrastructure.sync

import kotlinx.serialization.Serializable
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.MutedTag
import org.ptilo.core.domain.MutedUser
import org.ptilo.core.domain.MutedWork
import org.ptilo.core.domain.PinnedAuthor
import org.ptilo.core.domain.PresetCollectionSyncArchive
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SyncConflictPolicy
import org.ptilo.core.domain.WatchLaterEntry
import org.ptilo.core.domain.WidgetBoardLayout

/**
 * 跨设备元数据同步包（默认不携带任何 Pixiv OAuth Token、WebDAV 密码或 GitHub PAT；
 * 仅本地 ZIP 备份在用户显式开启「包含当前 Pixiv 账号」时，settingsJson 内才会附带账号段）。
 */
@Serializable
data class PtiloSyncEnvelope(
    val schemaVersion: Int = 4,
    val app: String = "Ptilo",
    val deviceId: String = "ptilo-device",
    val exportedAt: Long = 0L,
    val contentFingerprint: String = "",
    val settingsJson: String? = null,
    /** Portable JSON of user gesture templates, activation preset, and command bindings. */
    val gestureCommandsJson: String? = null,
    val widgetBoards: Map<String, WidgetBoardLayout> = emptyMap(),
    val searchPresets: List<SearchPreset> = emptyList(),
    val browseHistory: List<BrowseHistoryEntry> = emptyList(),
    val watchLater: List<WatchLaterEntry> = emptyList(),
    val mutedTags: List<MutedTag> = emptyList(),
    /** Null means the sending client does not support favorite-tag sync. */
    val favoriteTags: List<SyncedFavoriteTag>? = null,
    val mutedUsers: List<MutedUser> = emptyList(),
    val mutedWorks: List<MutedWork> = emptyList(),
    val pinnedAuthors: List<PinnedAuthor> = emptyList(),
    /** Plain (gzip) collection archive; merged item-wise by the repository, not by this engine. */
    val presetCollections: PresetCollectionSyncArchive? = null,
    /** Comic reader V3 progress, bookmarks, and preferences archive. */
    val comicReaderArchive: ComicReaderSyncArchive? = null,
    val deletedWatchLaterKeys: List<String> = emptyList(),
    val deletedHistoryIds: List<Long> = emptyList()
)

/**
 * 同步与云端翻译凭据对象（仅驻留于本机安全存储，严禁写入 PtiloSyncEnvelope 或导出 JSON）。
 */
data class PtiloSyncCredentials(
    val webDavUsername: String = "",
    val webDavPassword: String = "",
    val githubToken: String = "",
    val aiTranslateApiKey: String = "",
    val readingSyncKey: String = "",
    val readingSyncAccountId: Long = 0,
    val readingSyncUrl: String = "",
    val readingSyncPath: String = "",
    val readingSyncRecommendations: Boolean = true,
    val readingSyncCollections: Boolean = true,
    val readingSyncFeedProgress: Boolean = true
)

enum class SyncDirection(val label: String) {
    PUSH("上传至云端"),
    PULL("从云端拉取"),
    MERGE("双向三路合并"),
    NO_OP("已是最新")
}

data class PtiloSyncResult(
    val ok: Boolean,
    val direction: SyncDirection = SyncDirection.NO_OP,
    val message: String,
    val remoteRevision: String? = null,
    val mergedCountsSummary: String = "",
    val timestamp: Long = 0L
)

/** Per-item winner counts between two envelopes, for the sync status line. */
data class PtiloSyncDelta(val localWins: Int = 0, val remoteWins: Int = 0) {
    val isEmpty: Boolean get() = localWins == 0 && remoteWins == 0
}

/**
 * 参考 NeriPlayer 三路合并理念，针对 Ptilo 本地数据模型执行去重与时间戳优先合并。
 */
object PtiloSyncMergeEngine {

    /**
     * 按面板 ID（me / discover / stats / following_recommended_artists 等）执行三路合并：
     * - 不同设备分别修改不同面板时互不覆盖
     * - 提供 base 时，仅一侧改动的面板直接采纳改动侧；同一面板双侧冲突时按策略或时间戳合并
     */
    fun mergeWidgetBoards(
        local: Map<String, WidgetBoardLayout>,
        remote: Map<String, WidgetBoardLayout>,
        policy: SyncConflictPolicy,
        localExportedAt: Long,
        remoteExportedAt: Long,
        base: Map<String, WidgetBoardLayout>? = null
    ): Map<String, WidgetBoardLayout> {
        if (policy == SyncConflictPolicy.PREFER_LOCAL) return local
        if (policy == SyncConflictPolicy.PREFER_REMOTE) return remote

        val allBoardIds = linkedSetOf<String>()
        allBoardIds.addAll(local.keys)
        allBoardIds.addAll(remote.keys)

        val merged = linkedMapOf<String, WidgetBoardLayout>()
        for (boardId in allBoardIds) {
            val l = local[boardId]
            val r = remote[boardId]
            val b = base?.get(boardId)
            val chosen: WidgetBoardLayout? = when {
                l != null && r != null -> when {
                    l == r -> l
                    b != null && l == b && r != b -> r
                    b != null && r == b && l != b -> l
                    remoteExportedAt > localExportedAt -> r
                    else -> l
                }
                l != null -> when {
                    b == null -> l
                    l == b -> null
                    remoteExportedAt > localExportedAt -> null
                    else -> l
                }
                r != null -> when {
                    b == null -> r
                    r == b -> null
                    remoteExportedAt > localExportedAt -> r
                    else -> null
                }
                else -> null
            }
            if (chosen != null) {
                merged[boardId] = chosen
            }
        }
        return merged
    }

    /** Counts which side won each item so a merge can report "本机覆盖 / 云端并入". */
    fun diff(local: PtiloSyncEnvelope, remote: PtiloSyncEnvelope): PtiloSyncDelta {
        var localWins = 0
        var remoteWins = 0
        fun <K, V> count(localItems: List<V>, remoteItems: List<V>, key: (V) -> K, newer: (V, V) -> V) {
            val mine = localItems.associateBy(key)
            val theirs = remoteItems.associateBy(key)
            for (itemKey in mine.keys + theirs.keys) {
                val a = mine[itemKey]
                val b = theirs[itemKey]
                when {
                    b == null -> localWins++
                    a == null -> remoteWins++
                    a == b -> Unit
                    newer(a, b) === a -> localWins++
                    else -> remoteWins++
                }
            }
        }
        count(local.browseHistory, remote.browseHistory, { it.workId }, { a, b -> if (a.visitedAt >= b.visitedAt) a else b })
        count(local.watchLater, remote.watchLater, { "${it.workType}:${it.workId}" }, { a, b -> if (a.addedAt >= b.addedAt) a else b })
        count(local.searchPresets, remote.searchPresets, { it.id }, { a, b -> if (a.lastCheckedAt >= b.lastCheckedAt) a else b })
        count(local.favoriteTags.orEmpty(), remote.favoriteTags.orEmpty(), { it.key }, { a, b -> if (a.updatedAt >= b.updatedAt) a else b })
        count(local.mutedTags, remote.mutedTags, { it.tagName.lowercase() }, { a, b -> if (a.createdAt >= b.createdAt) a else b })
        count(local.mutedUsers, remote.mutedUsers, { it.userId }, { a, b -> if (a.createdAt >= b.createdAt) a else b })
        count(local.mutedWorks, remote.mutedWorks, { "${it.workType}:${it.workId}" }, { a, b -> if (a.createdAt >= b.createdAt) a else b })
        count(local.pinnedAuthors, remote.pinnedAuthors, { it.userId }, { a, b -> if (a.pinnedAt >= b.pinnedAt) a else b })
        count(local.widgetBoards.entries.toList(), remote.widgetBoards.entries.toList(), { it.key }) { a, b ->
            if (remote.exportedAt > local.exportedAt) b else a
        }
        // settingsJson is excluded: it embeds syncLastSummary/syncLastTimestamp, so it differs after every run.
        return PtiloSyncDelta(localWins, remoteWins)
    }

    fun merge(
        local: PtiloSyncEnvelope,
        remote: PtiloSyncEnvelope,
        policy: SyncConflictPolicy,
        nowMs: Long,
        base: PtiloSyncEnvelope? = null
    ): PtiloSyncEnvelope {        if (policy == SyncConflictPolicy.PREFER_LOCAL) {
            return local.copy(exportedAt = nowMs)
        }
        if (policy == SyncConflictPolicy.PREFER_REMOTE) {
            return remote.copy(exportedAt = nowMs)
        }

        val deletedHistorySet = (local.deletedHistoryIds + remote.deletedHistoryIds).toSet()
        val deletedWatchLaterSet = (local.deletedWatchLaterKeys + remote.deletedWatchLaterKeys).toSet()

        val mergedHistory = (local.browseHistory + remote.browseHistory)
            .filterNot { it.workId in deletedHistorySet }
            .groupBy { it.workId }
            .values
            .map { group -> group.maxBy { it.visitedAt } }
            .sortedByDescending { it.visitedAt }
            .take(200)

        val mergedWatchLater = (local.watchLater + remote.watchLater)
            .filterNot { "${it.workType}:${it.workId}" in deletedWatchLaterSet }
            .groupBy { "${it.workType}:${it.workId}" }
            .values
            .map { group -> group.maxBy { it.addedAt } }
            .sortedByDescending { it.addedAt }
            .take(300)

        val mergedPresets = (local.searchPresets + remote.searchPresets)
            .groupBy { it.id }
            .values
            .map { group -> group.maxBy { it.lastCheckedAt } }
            .take(30)

        val mergedMutedTags = (local.mutedTags + remote.mutedTags)
            .associateBy { it.tagName.lowercase() }
            .values
            .sortedByDescending { it.createdAt }

        val mergedMutedUsers = (local.mutedUsers + remote.mutedUsers)
            .associateBy { it.userId }
            .values
            .sortedByDescending { it.createdAt }

        val mergedMutedWorks = (local.mutedWorks + remote.mutedWorks)
            .associateBy { "${it.workType}:${it.workId}" }
            .values
            .sortedByDescending { it.createdAt }

        val chosenSettingsJson = when {
            local.settingsJson == null -> remote.settingsJson
            remote.settingsJson == null -> local.settingsJson
            remote.exportedAt > local.exportedAt -> remote.settingsJson
            else -> local.settingsJson
        }

        val chosenGestureCommandsJson = when {
            local.gestureCommandsJson == null -> remote.gestureCommandsJson
            remote.gestureCommandsJson == null -> local.gestureCommandsJson
            remote.exportedAt > local.exportedAt -> remote.gestureCommandsJson
            else -> local.gestureCommandsJson
        }

        val mergedWidgetBoards = mergeWidgetBoards(
            local = local.widgetBoards,
            remote = remote.widgetBoards,
            policy = policy,
            localExportedAt = local.exportedAt,
            remoteExportedAt = remote.exportedAt,
            base = base?.widgetBoards
        )

        return PtiloSyncEnvelope(
            schemaVersion = 4,
            app = "Ptilo",
            deviceId = local.deviceId,
            exportedAt = nowMs,
            settingsJson = chosenSettingsJson,
            gestureCommandsJson = chosenGestureCommandsJson,
            widgetBoards = mergedWidgetBoards,
            searchPresets = mergedPresets,
            browseHistory = mergedHistory,
            watchLater = mergedWatchLater,
            mutedTags = mergedMutedTags,
            favoriteTags = mergeFavoriteTags(local.favoriteTags, remote.favoriteTags),
            mutedUsers = mergedMutedUsers,
            mutedWorks = mergedMutedWorks,
            pinnedAuthors = (local.pinnedAuthors + remote.pinnedAuthors)
                .groupBy { it.userId }
                .values
                .map { group -> group.maxBy { it.pinnedAt } }
                .sortedByDescending { it.pinnedAt }
                .take(60),
            presetCollections = local.presetCollections ?: remote.presetCollections,
            comicReaderArchive = when {
                local.comicReaderArchive == null -> remote.comicReaderArchive
                remote.comicReaderArchive == null -> local.comicReaderArchive
                else -> local.comicReaderArchive.merge(remote.comicReaderArchive)
            },
            deletedWatchLaterKeys = deletedWatchLaterSet.toList(),
            deletedHistoryIds = deletedHistorySet.toList()
        )
    }
}
