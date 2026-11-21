package org.ptilo.infrastructure.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.SyncConflictPolicy
import org.ptilo.core.domain.SyncProviderType
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.infrastructure.config.ShaftSettingsCompat
import java.io.File

/**
 * Ptilo 云同步宿主协调器：
 * - 将 NeriPlayer 的同步流程完整适配到 Ptilo 的本地数据仓储（Settings / History / WatchLater / Mute）
 * - 支持 WebDAV、GitHub 仓库双向三路合并同步，以及本地 ZIP 完整打包导出/恢复
 */
class PtiloSyncCoordinator(
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository? = null,
    private val watchLaterRepository: WatchLaterRepository? = null,
    private val muteRepository: MuteRepository? = null,
    private val accountRepository: AccountRepository? = null,
    val credentialStore: PtiloSyncCredentialStore = createDefaultSyncCredentialStore(),
    private val webDavClient: WebDavSyncClient = WebDavSyncClient(),
    private val githubClient: GitHubRepoSyncClient = GitHubRepoSyncClient()
) {

    fun buildLocalEnvelope(
        settings: PtiloSettings = settingsRepository.load(),
        includeAccount: Boolean = false
    ): PtiloSyncEnvelope {
        val now = System.currentTimeMillis()
        val account = if (includeAccount) accountRepository?.getActiveAccount() else null
        val settingsJson = if (settings.syncIncludeSettings || account != null) {
            ShaftSettingsCompat.exportToJson(settings, includeDesktopSection = true, account = account)
        } else null

        return PtiloSyncEnvelope(
            schemaVersion = 4,
            app = "Ptilo",
            deviceId = "${System.getProperty("os.name").orEmpty()}-${System.getProperty("user.name").orEmpty()}".ifBlank { "ptilo" },
            exportedAt = now,
            settingsJson = settingsJson,
            searchPresets = if (settings.syncIncludeSearchPresets) settings.searchPresets else emptyList(),
            browseHistory = if (settings.syncIncludeHistory) historyRepository?.listRecent(200).orEmpty() else emptyList(),
            watchLater = if (settings.syncIncludeWatchLater) watchLaterRepository?.listWatchLater(300, 0).orEmpty() else emptyList(),
            mutedTags = if (settings.syncIncludeMutes) muteRepository?.getMutedTags().orEmpty() else emptyList(),
            mutedUsers = if (settings.syncIncludeMutes) muteRepository?.getMutedUsers().orEmpty() else emptyList(),
            mutedWorks = if (settings.syncIncludeMutes) muteRepository?.getMutedWorks().orEmpty() else emptyList(),
            pinnedAuthors = settings.pinnedAuthors
        )
    }

    fun applyEnvelopeToLocal(
        envelope: PtiloSyncEnvelope,
        currentSettings: PtiloSettings,
        restoreAccount: Boolean = false
    ): PtiloSettings {
        var nextSettings = currentSettings
        val imported = envelope.settingsJson
            ?.takeIf { it.isNotBlank() }
            ?.let { ShaftSettingsCompat.importFromJson(it) }
        if (restoreAccount) {
            imported?.account?.let { accountRepository?.saveAndActivate(it) }
        }
        if (currentSettings.syncIncludeSettings && imported != null) {
            // 保留本机同步配置字段避免被旧配置覆盖掉当前同步通道
            nextSettings = imported.settings.let { current ->
                current.copy(
                    sync = current.sync.copy(
                        syncProvider = currentSettings.syncProvider,
                        syncAutoEnabled = currentSettings.syncAutoEnabled,
                        syncIntervalMinutes = currentSettings.syncIntervalMinutes,
                        syncConflictPolicy = currentSettings.syncConflictPolicy,
                        syncWebDavUrl = currentSettings.syncWebDavUrl,
                        syncWebDavRemotePath = currentSettings.syncWebDavRemotePath,
                        syncGithubRepo = currentSettings.syncGithubRepo,
                        syncGithubBranch = currentSettings.syncGithubBranch,
                        syncGithubFilePath = currentSettings.syncGithubFilePath,
                    ),
                )
            }
        }
        if (currentSettings.syncIncludeSearchPresets && envelope.searchPresets.isNotEmpty()) {
            nextSettings = nextSettings.copy(search = nextSettings.search.copy(searchPresets = envelope.searchPresets))
        }
        if (envelope.pinnedAuthors.isNotEmpty()) {
            nextSettings = nextSettings.copy(bookmarks = nextSettings.bookmarks.copy(pinnedAuthors = envelope.pinnedAuthors))
        }
        if (envelope.pinnedAuthors.isNotEmpty()) {
            nextSettings = nextSettings.copy(bookmarks = nextSettings.bookmarks.copy(pinnedAuthors = envelope.pinnedAuthors))
        }
        settingsRepository.save(nextSettings)

        if (currentSettings.syncIncludeHistory && historyRepository != null) {
            envelope.browseHistory.forEach { historyRepository.recordVisit(it) }
        }
        if (currentSettings.syncIncludeWatchLater && watchLaterRepository != null) {
            envelope.watchLater.forEach { watchLaterRepository.addWatchLater(it) }
        }
        if (currentSettings.syncIncludeMutes && muteRepository != null) {
            envelope.mutedTags.forEach { muteRepository.addMuteTag(it.tagName) }
            envelope.mutedUsers.forEach { muteRepository.addMuteUser(it.userId, it.userName) }
            envelope.mutedWorks.forEach { muteRepository.addMuteWork(it.workId, it.workType, it.title) }
        }
        return nextSettings
    }

    suspend fun testConnection(settings: PtiloSettings = settingsRepository.load()): Result<String> {
        val creds = credentialStore.load()
        return when (settings.syncProvider) {
            SyncProviderType.NONE -> Result.failure(IllegalStateException("请先选择 WebDAV 或 GitHub 同步服务"))
            SyncProviderType.WEBDAV -> webDavClient.testConnection(settings.syncWebDavUrl, creds)
            SyncProviderType.GITHUB -> githubClient.testConnection(settings.syncGithubRepo, creds.githubToken)
        }
    }

    suspend fun createPrivateGithubRepo(repoName: String): Result<String> {
        val creds = credentialStore.load()
        return githubClient.createPrivateRepository(repoName, creds.githubToken)
    }

    suspend fun syncNow(
        settings: PtiloSettings = settingsRepository.load(),
        policyOverride: SyncConflictPolicy? = null
    ): Pair<PtiloSyncResult, PtiloSettings> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val creds = credentialStore.load()
        val policy = policyOverride ?: settings.syncConflictPolicy

        if (settings.syncProvider == SyncProviderType.NONE) {
            return@withContext PtiloSyncResult(false, SyncDirection.NO_OP, "尚未启用云同步服务", timestamp = now) to settings
        }

        val local = buildLocalEnvelope(settings)

        val pullResult = when (settings.syncProvider) {
            SyncProviderType.WEBDAV -> webDavClient.pull(settings.syncWebDavUrl, settings.syncWebDavRemotePath, creds)
            SyncProviderType.GITHUB -> githubClient.pull(settings.syncGithubRepo, settings.syncGithubBranch, settings.syncGithubFilePath, creds.githubToken)
            SyncProviderType.NONE -> Result.failure(IllegalStateException("未启用同步"))
        }

        val remotePayload = pullResult.getOrElse { err ->
            return@withContext PtiloSyncResult(false, SyncDirection.NO_OP, "拉取远端失败：${err.message}", timestamp = now) to settings
        }

        val (merged, direction) = if (!remotePayload.exists || remotePayload.envelope == null) {
            local to SyncDirection.PUSH
        } else {
            val m = PtiloSyncMergeEngine.merge(local, remotePayload.envelope, policy, now)
            val dir = when (policy) {
                SyncConflictPolicy.PREFER_LOCAL -> SyncDirection.PUSH
                SyncConflictPolicy.PREFER_REMOTE -> SyncDirection.PULL
                SyncConflictPolicy.MERGE_THREE_WAY -> SyncDirection.MERGE
            }
            m to dir
        }

        val pushResult = when (settings.syncProvider) {
            SyncProviderType.WEBDAV -> webDavClient.push(
                baseUrl = settings.syncWebDavUrl,
                remotePath = settings.syncWebDavRemotePath,
                credentials = creds,
                envelope = merged,
                expectedEtag = remotePayload.revision
            )
            SyncProviderType.GITHUB -> githubClient.push(
                repoFullName = settings.syncGithubRepo,
                branch = settings.syncGithubBranch,
                filePath = settings.syncGithubFilePath,
                token = creds.githubToken,
                envelope = merged,
                expectedSha = remotePayload.revision
            )
            SyncProviderType.NONE -> Result.failure(IllegalStateException("未启用同步"))
        }

        val rev = pushResult.getOrElse { err ->
            return@withContext PtiloSyncResult(false, direction, "推送远端失败：${err.message}", timestamp = now) to settings
        }

        val applied = applyEnvelopeToLocal(merged, settings)
        val summary = "${direction.label}成功 · 预设 ${merged.searchPresets.size} · 历史 ${merged.browseHistory.size} · 稍后再看 ${merged.watchLater.size}"
        val finalSettings = applied.copy(
            sync = applied.sync.copy(syncLastTimestamp = now, syncLastSummary = summary),
        )
        settingsRepository.save(finalSettings)

        PtiloSyncResult(
            ok = true,
            direction = direction,
            message = summary,
            remoteRevision = rev,
            mergedCountsSummary = summary,
            timestamp = now
        ) to finalSettings
    }

    suspend fun exportZip(destZip: File, settings: PtiloSettings = settingsRepository.load()): Result<File> =
        withContext(Dispatchers.IO) {
            val env = buildLocalEnvelope(settings, includeAccount = settings.syncIncludeAccount)
            val downloadsDir = if (settings.syncIncludeDownloadsInZip) {
                if (settings.desktopDownloadDir.isNotBlank()) File(settings.desktopDownloadDir)
                else File(System.getProperty("user.home"), "Downloads/PtiloDownloads")
            } else null
            PtiloZipBackupEngine.exportToZip(destZip, env, downloadsDir)
        }

    suspend fun importZip(sourceZip: File, settings: PtiloSettings = settingsRepository.load()): Result<PtiloSettings> =
        withContext(Dispatchers.IO) {
            val restoreDir = if (settings.desktopDownloadDir.isNotBlank()) File(settings.desktopDownloadDir)
            else File(System.getProperty("user.home"), "Downloads/PtiloDownloads")
            PtiloZipBackupEngine.importFromZip(sourceZip, restoreDir).map { env ->
                applyEnvelopeToLocal(env, settings, restoreAccount = true)
            }
        }
}
