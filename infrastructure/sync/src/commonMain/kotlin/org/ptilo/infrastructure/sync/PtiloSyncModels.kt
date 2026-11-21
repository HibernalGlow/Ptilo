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
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SyncConflictPolicy
import org.ptilo.core.domain.WatchLaterEntry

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
    val searchPresets: List<SearchPreset> = emptyList(),
    val browseHistory: List<BrowseHistoryEntry> = emptyList(),
    val watchLater: List<WatchLaterEntry> = emptyList(),
    val mutedTags: List<MutedTag> = emptyList(),
    val mutedUsers: List<MutedUser> = emptyList(),
    val mutedWorks: List<MutedWork> = emptyList(),
    val pinnedAuthors: List<PinnedAuthor> = emptyList(),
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
    val readingSyncRecommendations: Boolean = true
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

/**
 * 参考 NeriPlayer 三路合并理念，针对 Ptilo 本地数据模型执行去重与时间戳优先合并。
 */
object PtiloSyncMergeEngine {

    fun merge(
        local: PtiloSyncEnvelope,
        remote: PtiloSyncEnvelope,
        policy: SyncConflictPolicy,
        nowMs: Long
    ): PtiloSyncEnvelope {
        if (policy == SyncConflictPolicy.PREFER_LOCAL) {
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

        return PtiloSyncEnvelope(
            schemaVersion = 4,
            app = "Ptilo",
            deviceId = local.deviceId,
            exportedAt = nowMs,
            settingsJson = chosenSettingsJson,
            searchPresets = mergedPresets,
            browseHistory = mergedHistory,
            watchLater = mergedWatchLater,
            mutedTags = mergedMutedTags,
            mutedUsers = mergedMutedUsers,
            mutedWorks = mergedMutedWorks,
            pinnedAuthors = (local.pinnedAuthors + remote.pinnedAuthors)
                .groupBy { it.userId }
                .values
                .map { group -> group.maxBy { it.pinnedAt } }
                .sortedByDescending { it.pinnedAt }
                .take(60),
            deletedWatchLaterKeys = deletedWatchLaterSet.toList(),
            deletedHistoryIds = deletedHistorySet.toList()
        )
    }
}
