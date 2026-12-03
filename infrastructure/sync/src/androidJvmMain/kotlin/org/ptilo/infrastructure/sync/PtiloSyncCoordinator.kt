package org.ptilo.infrastructure.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.PresetCollectionSyncArchive
import org.ptilo.core.domain.PresetCollectionSyncRepository
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.SyncConflictPolicy
import org.ptilo.core.domain.SyncProviderType
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.infrastructure.config.ShaftSettingsCompat
import org.ptilo.infrastructure.config.WidgetBoardJsonCodec
import java.io.File

/**
 * Ptilo 云同步宿主协调器：
 * - 将 NeriPlayer 的同步流程完整适配到 Ptilo 的本地数据仓储（Settings / History / WatchLater / Mute）
 * - 支持 WebDAV、GitHub 仓库双向三路合并同步，以及本地 ZIP 完整打包导出/恢复
 */
interface ComicReaderSyncBridge {
    fun capture(accountId: Long?): ComicReaderSyncArchive
    fun apply(accountId: Long?, archive: ComicReaderSyncArchive)
}

interface GestureCommandsSyncBridge {
    fun capture(): String?
    fun apply(rawJson: String)
}

class PtiloSyncCoordinator(
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository? = null,
    private val watchLaterRepository: WatchLaterRepository? = null,
    private val muteRepository: MuteRepository? = null,
    private val accountRepository: AccountRepository? = null,
    private val presetCollectionRepository: PresetCollectionSyncRepository? = null,
    val credentialStore: PtiloSyncCredentialStore = createDefaultSyncCredentialStore(),
    private val webDavClient: WebDavSyncClient = WebDavSyncClient(),
    private val githubClient: GitHubRepoSyncClient = GitHubRepoSyncClient(),
    private val favoriteTagStore: FavoriteTagSyncStore? = null,
    private val comicReaderSyncBridge: ComicReaderSyncBridge? = null,
    private val gestureCommandsSyncBridge: GestureCommandsSyncBridge? = null,
    private val onMutesApplied: (() -> Unit)? = null
) {

    fun buildLocalEnvelope(
        settings: PtiloSettings = settingsRepository.load(),
        includeAccount: Boolean = false,
        presetCollections: PresetCollectionSyncArchive? = null
    ): PtiloSyncEnvelope {
        val now = System.currentTimeMillis()
        val account = if (includeAccount) accountRepository?.getActiveAccount() else null
        // 当关闭「包含小组件布局」时，避免通用设置 JSON 附带本机 widgetBoards
        val settingsForExport = if (settings.syncIncludeWidgetLayouts) {
            settings
        } else {
            settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(widgetBoards = emptyMap()))
        }
        val settingsJson = if (settings.syncIncludeSettings || account != null) {
            ShaftSettingsCompat.exportToJson(settingsForExport, includeDesktopSection = true, account = account)
        } else null

        val gestureCommandsJson = if (settings.syncIncludeSettings) {
            gestureCommandsSyncBridge?.capture()?.takeIf { it.isNotBlank() }
        } else null

        return PtiloSyncEnvelope(
            schemaVersion = 4,
            app = "Ptilo",
            deviceId = "${System.getProperty("os.name").orEmpty()}-${System.getProperty("user.name").orEmpty()}".ifBlank { "ptilo" },
            exportedAt = now,
            settingsJson = settingsJson,
            gestureCommandsJson = gestureCommandsJson,
            widgetBoards = if (settings.syncIncludeWidgetLayouts) settings.ptiloExtensions.widgetBoards else emptyMap(),
            searchPresets = if (settings.syncIncludeSearchPresets) settings.searchPresets else emptyList(),
            browseHistory = if (settings.syncIncludeHistory) historyRepository?.listRecent(200).orEmpty() else emptyList(),
            watchLater = if (settings.syncIncludeWatchLater) watchLaterRepository?.listWatchLater(300, 0).orEmpty() else emptyList(),
            mutedTags = if (settings.syncIncludeMutes) muteRepository?.getMutedTags().orEmpty() else emptyList(),
            mutedUsers = if (settings.syncIncludeMutes) muteRepository?.getMutedUsers().orEmpty() else emptyList(),
            mutedWorks = if (settings.syncIncludeMutes) muteRepository?.getMutedWorks().orEmpty() else emptyList(),
            pinnedAuthors = settings.pinnedAuthors,
            presetCollections = presetCollections?.takeIf { settings.syncIncludeCollections }
        )
    }

    fun applyEnvelopeToLocal(
        envelope: PtiloSyncEnvelope,
        currentSettings: PtiloSettings,
        restoreAccount: Boolean = false
    ): PtiloSettings {
        var nextSettings = currentSettings
        val preservedLocalWidgetBoards = currentSettings.ptiloExtensions.widgetBoards
        val imported = envelope.settingsJson
            ?.takeIf { it.isNotBlank() }
            ?.let { ShaftSettingsCompat.importFromJson(it) }
        if (restoreAccount) {
            imported?.account?.let { accountRepository?.saveAndActivate(it) }
        }
        if (currentSettings.syncIncludeSettings && imported != null) {
            // 保留本机同步配置字段避免被旧配置覆盖掉当前同步通道与小组件开关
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
                        syncIncludeSettings = currentSettings.syncIncludeSettings,
                        syncIncludeSearchPresets = currentSettings.syncIncludeSearchPresets,
                        syncIncludeHistory = currentSettings.syncIncludeHistory,
                        syncIncludeWatchLater = currentSettings.syncIncludeWatchLater,
                        syncIncludeMutes = currentSettings.syncIncludeMutes,
                        syncIncludeWidgetLayouts = currentSettings.syncIncludeWidgetLayouts,
                        syncIncludeCollections = currentSettings.syncIncludeCollections,
                    ),
                )
            }
        }
        if (currentSettings.syncIncludeWidgetLayouts) {
            // 优先使用独立 widgetBoards 字段，并向后兼容旧版仅存于 settingsJson 内的布局
            val incomingBoards = envelope.widgetBoards.ifEmpty {
                imported?.settings?.ptiloExtensions?.widgetBoards.orEmpty()
            }
            if (incomingBoards.isNotEmpty()) {
                nextSettings = nextSettings.copy(
                    ptiloExtensions = nextSettings.ptiloExtensions.copy(widgetBoards = incomingBoards)
                )
            }
        } else {
            // 关闭「包含小组件布局」时自动保护本机排布不被通用设置覆盖
            nextSettings = nextSettings.copy(
                ptiloExtensions = nextSettings.ptiloExtensions.copy(widgetBoards = preservedLocalWidgetBoards)
            )
        }
        if (currentSettings.syncIncludeSearchPresets && envelope.searchPresets.isNotEmpty()) {
            nextSettings = nextSettings.copy(search = nextSettings.search.copy(searchPresets = envelope.searchPresets))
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
        if (currentSettings.syncIncludeSettings && gestureCommandsSyncBridge != null) {
            envelope.gestureCommandsJson?.takeIf { it.isNotBlank() }?.let {
                gestureCommandsSyncBridge.apply(it)
            }
        }
        if (currentSettings.syncIncludeMutes && muteRepository != null) {
            envelope.mutedTags.forEach { muteRepository.addMuteTag(it.tagName) }
            envelope.mutedUsers.forEach { muteRepository.addMuteUser(it.userId, it.userName) }
            envelope.mutedWorks.forEach { muteRepository.addMuteWork(it.workId, it.workType, it.title) }
            onMutesApplied?.invoke()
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

        val accountId = accountRepository?.getActiveAccount()?.userId
        val collectionsEnabled = settings.syncIncludeCollections && presetCollectionRepository != null && accountId != null
        var local = buildLocalEnvelope(settings)
        if (settings.syncIncludeSettings && favoriteTagStore != null) {
            local = local.copy(favoriteTags = favoriteTagStore.capture())
        }
        if (collectionsEnabled) {
            local = local.copy(presetCollections = presetCollectionRepository!!.captureCollectionArchive(accountId!!, now))
        }
        if (comicReaderSyncBridge != null) {
            local = local.copy(comicReaderArchive = comicReaderSyncBridge.capture(accountId))
        }

        val pullResult = when (settings.syncProvider) {
            SyncProviderType.WEBDAV -> webDavClient.pull(settings.syncWebDavUrl, settings.syncWebDavRemotePath, creds)
            SyncProviderType.GITHUB -> githubClient.pull(settings.syncGithubRepo, settings.syncGithubBranch, settings.syncGithubFilePath, creds.githubToken)
            SyncProviderType.NONE -> Result.failure(IllegalStateException("未启用同步"))
        }

        val remotePayload = pullResult.getOrElse { err ->
            return@withContext PtiloSyncResult(false, SyncDirection.NO_OP, "拉取远端失败：${err.message}", timestamp = now) to settings
        }

        var delta: PtiloSyncDelta? = null
        val (merged, direction) = if (!remotePayload.exists || remotePayload.envelope == null) {
            local to SyncDirection.PUSH
        } else {
            // 兼容旧版仅存于 settingsJson 的远端信封
            val remoteNormalized = if (remotePayload.envelope.widgetBoards.isEmpty() && !remotePayload.envelope.settingsJson.isNullOrBlank()) {
                val legacyBoards = WidgetBoardJsonCodec.importFromJson(remotePayload.envelope.settingsJson).orEmpty()
                if (legacyBoards.isNotEmpty()) remotePayload.envelope.copy(widgetBoards = legacyBoards) else remotePayload.envelope
            } else {
                remotePayload.envelope
            }
            // 采集归档由仓储做条目级合并（含删除墓碑），引擎只负责搬运。
            val mergedCollections = if (collectionsEnabled) {
                presetCollectionRepository!!.mergeCollectionArchive(
                    accountId!!,
                    remoteNormalized.presetCollections ?: PresetCollectionSyncArchive(),
                    now
                )
            } else null
            val baseMerged = PtiloSyncMergeEngine.merge(local, remoteNormalized, policy, now)
            // 本机关闭「包含小组件布局」时，避免以空列表覆盖远端其他设备已保存的小组件排布
            val m = if (!settings.syncIncludeWidgetLayouts && remoteNormalized.widgetBoards.isNotEmpty()) {
                baseMerged.copy(widgetBoards = remoteNormalized.widgetBoards)
            } else {
                baseMerged
            }
            val withMutes = if (!settings.syncIncludeMutes || muteRepository == null) {
                m.copy(mutedTags = remoteNormalized.mutedTags, mutedUsers = remoteNormalized.mutedUsers, mutedWorks = remoteNormalized.mutedWorks)
            } else m
            val withFavorites = if (!settings.syncIncludeSettings || favoriteTagStore == null) {
                withMutes.copy(favoriteTags = remoteNormalized.favoriteTags)
            } else withMutes
            val withCollections = if (mergedCollections != null) withFavorites.copy(presetCollections = mergedCollections) else withFavorites
            val dir = when (policy) {
                SyncConflictPolicy.PREFER_LOCAL -> SyncDirection.PUSH
                SyncConflictPolicy.PREFER_REMOTE -> SyncDirection.PULL
                SyncConflictPolicy.MERGE_THREE_WAY -> SyncDirection.MERGE
            }
            if (dir == SyncDirection.MERGE) delta = PtiloSyncMergeEngine.diff(local, remoteNormalized)
            withCollections to dir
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

        if (settings.syncIncludeSettings && favoriteTagStore != null) {
            merged.favoriteTags?.let { favoriteTagStore.merge(it) }
        }
        if (comicReaderSyncBridge != null) {
            merged.comicReaderArchive?.let { comicReaderSyncBridge.apply(accountId, it) }
        }
        val applied = applyEnvelopeToLocal(merged, settings)
        val widgetSummary = if (settings.syncIncludeWidgetLayouts) {
            " · 小组件面板 ${merged.widgetBoards.size}"
        } else {
            ""
        }
        val collectionsSummary = merged.presetCollections
            ?.takeIf { collectionsEnabled }
            ?.let { " · 采集 ${it.works.size}" }
            .orEmpty()
        val deltaSummary = delta?.takeUnless { it.isEmpty }?.let {
            " · 本机覆盖 ${it.localWins} 项 · 云端并入 ${it.remoteWins} 项"
        }.orEmpty()
        val summary = "${direction.label}成功 · 预设 ${merged.searchPresets.size} · 历史 ${merged.browseHistory.size} · 稍后再看 ${merged.watchLater.size}$widgetSummary$collectionsSummary$deltaSummary"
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
            val now = System.currentTimeMillis()
            val accountId = accountRepository?.getActiveAccount()?.userId
            val collections = if (settings.syncIncludeCollections && presetCollectionRepository != null && accountId != null) {
                presetCollectionRepository.captureCollectionArchive(accountId, now)
            } else null
            var env = buildLocalEnvelope(settings, includeAccount = settings.syncIncludeAccount, presetCollections = collections)
            if (settings.syncIncludeSettings && favoriteTagStore != null) env = env.copy(favoriteTags = favoriteTagStore.capture())
            if (comicReaderSyncBridge != null) env = env.copy(comicReaderArchive = comicReaderSyncBridge.capture(accountId))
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
                if (settings.syncIncludeSettings && favoriteTagStore != null) env.favoriteTags?.let { favoriteTagStore.merge(it) }
                val applied = applyEnvelopeToLocal(env, settings, restoreAccount = true)
                val accountId = accountRepository?.getActiveAccount()?.userId
                if (comicReaderSyncBridge != null) {
                    env.comicReaderArchive?.let { remote ->
                        val mergedComic = comicReaderSyncBridge.capture(accountId).merge(remote)
                        comicReaderSyncBridge.apply(accountId, mergedComic)
                    }
                }
                val collections = env.presetCollections
                if (collections != null && presetCollectionRepository != null && accountId != null) {
                    presetCollectionRepository.mergeCollectionArchive(accountId, collections, System.currentTimeMillis())
                }
                applied
            }
        }
}
