package org.ptilo.core.domain

data class CloudSyncSettings(
    val syncProvider: SyncProviderType = SyncProviderType.NONE,
    val syncAutoEnabled: Boolean = false,
    val syncIntervalMinutes: Int = 60,
    val syncConflictPolicy: SyncConflictPolicy = SyncConflictPolicy.MERGE_THREE_WAY,
    val syncWebDavUrl: String = "",
    val syncWebDavRemotePath: String = "/Ptilo/ptilo-sync.json",
    val syncGithubRepo: String = "",
    val syncGithubBranch: String = "main",
    val syncGithubFilePath: String = "ptilo-sync.json",
    val syncIncludeDownloadsInZip: Boolean = false,
    val syncIncludeAccount: Boolean = false,
    val syncIncludeSettings: Boolean = true,
    val syncIncludeSearchPresets: Boolean = true,
    val syncIncludeHistory: Boolean = true,
    val syncIncludeWatchLater: Boolean = true,
    val syncIncludeMutes: Boolean = true,
    val syncIncludeWidgetLayouts: Boolean = true,
    val syncIncludeCollections: Boolean = true,
    val syncLastTimestamp: Long = 0L,
    val syncLastSummary: String = "",
)
