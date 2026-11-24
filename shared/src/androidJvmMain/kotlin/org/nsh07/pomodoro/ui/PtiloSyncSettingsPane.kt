package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.settingsScreen.components.SliderListItem
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.bottomListItemShape
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.core.domain.PresetCollectionRepository
import org.ptilo.core.domain.PresetCollectionSyncRepository
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.SyncConflictPolicy
import org.ptilo.core.domain.SyncProviderType
import org.ptilo.infrastructure.config.WidgetBoardJsonCodec
import org.ptilo.infrastructure.sync.PtiloSyncCoordinator
import org.ptilo.infrastructure.sync.createDefaultSyncCredentialStore
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.github
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restore
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * 跨平台「同步与备份」CMP 界面（参考图风格 + NeriPlayer :sync 适配）：
 * - 顶部分区快速跳转胶囊（1/4 · 导出 / 2/4 · 导入 / 3/4 · 同步配置 / 4/4 · JSON 互导）
 * - 导出：ZIP 打包导出（可选包含已下载作品目录）
 * - 导入：ZIP 一键恢复本地元数据与设置
 * - 同步配置：WebDAV / GitHub 仓库切换、独立加密凭据保存、连接测试、新建私有仓库、立即同步、自动同步策略与三路合并
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloSyncSettingsPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean,
    onAccountRestored: () -> Unit = {},
    settingsRepository: SettingsRepository = koinInject(),
    historyRepository: HistoryRepository = koinInject(),
    muteRepository: MuteRepository = koinInject(),
    watchLaterRepository: WatchLaterRepository = koinInject(),
    accountRepository: AccountRepository = koinInject(),
    presetCollectionRepository: PresetCollectionSyncRepository? = koinInject<PresetCollectionRepository>() as? PresetCollectionSyncRepository
) {
    val s = LocalPtiloStrings.current
    val scope = rememberCoroutineScope()
    val credentialStore = remember { createDefaultSyncCredentialStore() }
    val coordinator = remember(settingsRepository, historyRepository, muteRepository, watchLaterRepository, credentialStore, accountRepository, presetCollectionRepository) {
        PtiloSyncCoordinator(
            settingsRepository = settingsRepository,
            historyRepository = historyRepository,
            muteRepository = muteRepository,
            watchLaterRepository = watchLaterRepository,
            favoriteTagStore = PtiloFavoriteTagStore,
            onMutesApplied = PtiloMuteStore::reloadAll,
            accountRepository = accountRepository,
            presetCollectionRepository = presetCollectionRepository,
            credentialStore = credentialStore
        )
    }

    var creds by remember { mutableStateOf(credentialStore.load()) }
    var webDavUrl by remember(settings.syncWebDavUrl) { mutableStateOf(settings.syncWebDavUrl) }
    var webDavPath by remember(settings.syncWebDavRemotePath) { mutableStateOf(settings.syncWebDavRemotePath) }
    var webDavUser by remember { mutableStateOf(creds.webDavUsername) }
    var webDavPass by remember { mutableStateOf(creds.webDavPassword) }

    var githubRepo by remember(settings.syncGithubRepo) { mutableStateOf(settings.syncGithubRepo) }
    var githubBranch by remember(settings.syncGithubBranch) { mutableStateOf(settings.syncGithubBranch) }
    var githubPath by remember(settings.syncGithubFilePath) { mutableStateOf(settings.syncGithubFilePath) }
    var githubToken by remember { mutableStateOf(creds.githubToken) }

    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var providerMenuExpanded by remember { mutableStateOf(false) }
    var jsonText by remember { mutableStateOf("") }

    fun persistSyncConfigAndCreds(): PtiloSettings {
        val nextCreds = credentialStore.load().copy(
            webDavUsername = webDavUser.trim(),
            webDavPassword = webDavPass,
            githubToken = githubToken.trim()
        )
        credentialStore.save(nextCreds)
        creds = nextCreds
        PtiloReadingSyncRuntime.refreshCredentials()
        val updated = settings.copy(
            sync = settings.sync.copy(
                syncWebDavUrl = webDavUrl.trim(),
                syncWebDavRemotePath = webDavPath.trim().ifBlank { "/Ptilo/ptilo-sync.json" },
                syncGithubRepo = githubRepo.trim(),
                syncGithubBranch = githubBranch.trim().ifBlank { "main" },
                syncGithubFilePath = githubPath.trim().ifBlank { "ptilo-sync.json" },
            ),
        )
        onUpdateSettings(updated)
        return updated
    }

    val jumpSections = remember {
        listOf(
            SettingJumpSection("导出", 0, Res.drawable.backup),
            SettingJumpSection("导入", 7, Res.drawable.restore),
            SettingJumpSection("同步配置", 11, Res.drawable.globe),
            SettingJumpSection("JSON 互导", 19, Res.drawable.info)
        )
    }

    DetailPaneScaffold(
        title = "同步",
        subtitle = "选择服务，统一管理同步策略",
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        // 0: 导出分区
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Icon(painterResource(Res.drawable.backup), contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("导出", style = typography.titleMediumEmphasized, color = colorScheme.primary)
            }
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.syncIncludeDownloadsInZip,
                icon = Res.drawable.folder,
                title = "包含下载的作品文件",
                description = "导出时一并打包已下载的插画与漫画文件",
                index = 0,
                count = 5,
                onCheckedChange = { onUpdateSettings(settings.copy(sync = settings.sync.copy(syncIncludeDownloadsInZip = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.syncIncludeAccount,
                icon = Res.drawable.pfp,
                title = "包含当前 Pixiv 账号",
                description = "将当前账号的 Token 写入备份，换设备导入后可免登录恢复；备份文件请妥善保管",
                index = 1,
                count = 5,
                onCheckedChange = { onUpdateSettings(settings.copy(sync = settings.sync.copy(syncIncludeAccount = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.syncIncludeWidgetLayouts,
                icon = Res.drawable.grid_view,
                title = "包含小组件布局",
                description = "同步与导出时包含「我的 / 发现 / 数据中心 / 推荐画师」小组件排布；关闭时自动保护本机布局不被覆盖",
                index = 2,
                count = 5,
                onCheckedChange = { onUpdateSettings(settings.copy(sync = settings.sync.copy(syncIncludeWidgetLayouts = it))) }
            )
        }
        item {
            SegmentedListItem(
                onClick = {
                    if (busy) return@SegmentedListItem
                    busy = true
                    statusMessage = "正在打包导出 ZIP..."
                    statusIsError = false
                    scope.launch {
                        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                        val outDir = File(System.getProperty("user.home"), "Downloads")
                        val dest = File(outDir, "ptilo-backup-$stamp.zip")
                        val res = coordinator.exportZip(dest, settings)
                        res.onSuccess { f ->
                            val widgetHint = if (settings.syncIncludeWidgetLayouts) {
                                "（含 ${settings.ptiloExtensions.widgetBoards.size} 个小组件面板）"
                            } else {
                                "（不含小组件布局）"
                            }
                            statusMessage = "已导出 ZIP 备份$widgetHint：${f.absolutePath}"
                            statusIsError = false
                        }.onFailure { err ->
                            statusMessage = "导出失败：${err.message}"
                            statusIsError = true
                        }
                        busy = false
                    }
                },
                leadingContent = { Icon(painterResource(Res.drawable.backup), contentDescription = null) },
                content = { Text("导出数据") },
                supportingContent = { Text("将设置、小组件布局、预设、历史与数据打包为 zip") },
                trailingContent = { Text(">", style = typography.titleMedium, color = colorScheme.onSurfaceVariant) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(3, 5)
            )
        }
        item {
            SegmentedListItem(
                onClick = {
                    if (busy) return@SegmentedListItem
                    busy = true
                    statusMessage = "正在导出小组件布局 JSON..."
                    statusIsError = false
                    scope.launch {
                        runCatching {
                            val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                            val outDir = File(System.getProperty("user.home"), "Downloads").also { it.mkdirs() }
                            val dest = File(outDir, "ptilo-widget-boards-$stamp.json")
                            dest.writeText(WidgetBoardJsonCodec.exportToJson(settings.ptiloExtensions.widgetBoards))
                            dest
                        }.onSuccess { f ->
                            statusMessage = "已导出 ${settings.ptiloExtensions.widgetBoards.size} 个小组件面板布局：${f.absolutePath}"
                            statusIsError = false
                        }.onFailure { err ->
                            statusMessage = "导出小组件布局失败：${err.message}"
                            statusIsError = true
                        }
                        busy = false
                    }
                },
                leadingContent = { Icon(painterResource(Res.drawable.grid_view), contentDescription = null) },
                content = { Text("单独导出小组件布局") },
                supportingContent = { Text("仅导出我的 / 发现 / 数据中心 / 推荐画师的排布配置（JSON）") },
                trailingContent = { Text(">", style = typography.titleMedium, color = colorScheme.onSurfaceVariant) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(4, 5)
            )
        }
        item { Spacer(Modifier.height(14.dp)) }

        // 7: 导入分区
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Icon(painterResource(Res.drawable.restore), contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("导入", style = typography.titleMediumEmphasized, color = colorScheme.primary)
            }
        }
        item {
            var showZipPathDialog by remember { mutableStateOf(false) }
            SegmentedListItem(
                onClick = { showZipPathDialog = true },
                leadingContent = { Icon(painterResource(Res.drawable.restore), contentDescription = null) },
                content = { Text("导入数据") },
                supportingContent = { Text("从 zip 文件恢复设置与同步数据") },
                trailingContent = { Text(">", style = typography.titleMedium, color = colorScheme.onSurfaceVariant) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 2)
            )
            if (showZipPathDialog) {
                var zipPath by remember { mutableStateOf(File(System.getProperty("user.home"), "Downloads").absolutePath) }
                AlertDialog(
                    onDismissRequest = { showZipPathDialog = false },
                    shape = shapes.extraLargeIncreased,
                    title = { Text("从 ZIP 恢复数据", style = typography.titleLargeEmphasized) },
                    text = {
                        OutlinedTextField(
                            value = zipPath,
                            onValueChange = { zipPath = it },
                            label = { Text("ZIP 备份文件完整路径") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        PtiloDisableSelection {
                            Button(
                                onClick = {
                                    showZipPathDialog = false
                                    busy = true
                                    scope.launch {
                                        val res = coordinator.importZip(File(zipPath.trim()), settings)
                                        res.onSuccess { restored ->
                                            onUpdateSettings(restored)
                                            onAccountRestored()
                                            val widgetHint = if (settings.syncIncludeWidgetLayouts) {
                                                " · 小组件面板 ${restored.ptiloExtensions.widgetBoards.size}"
                                            } else {
                                                "（已保留本机小组件布局）"
                                            }
                                            statusMessage = "已成功从 ZIP 恢复设置与元数据$widgetHint"
                                            statusIsError = false
                                        }.onFailure { err ->
                                            statusMessage = "ZIP 恢复失败：${err.message}"
                                            statusIsError = true
                                        }
                                        busy = false
                                    }
                                },
                                shape = CircleShape
                            ) { Text("开始恢复") }
                        }
                    },
                    dismissButton = {
                        PtiloDisableSelection {
                            TextButton(onClick = { showZipPathDialog = false }) { Text("取消") }
                        }
                    }
                )
            }
        }
        item {
            var showWidgetJsonDialog by remember { mutableStateOf(false) }
            SegmentedListItem(
                onClick = { showWidgetJsonDialog = true },
                leadingContent = { Icon(painterResource(Res.drawable.grid_view), contentDescription = null) },
                content = { Text("单独恢复小组件布局") },
                supportingContent = { Text("从独立小组件 JSON 或完整 Ptilo 设置 JSON 中提取并恢复排布") },
                trailingContent = { Text(">", style = typography.titleMedium, color = colorScheme.onSurfaceVariant) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2)
            )
            if (showWidgetJsonDialog) {
                var widgetJsonPath by remember { mutableStateOf(File(System.getProperty("user.home"), "Downloads").absolutePath) }
                AlertDialog(
                    onDismissRequest = { showWidgetJsonDialog = false },
                    shape = shapes.extraLargeIncreased,
                    title = { Text("恢复小组件布局 JSON", style = typography.titleLargeEmphasized) },
                    text = {
                        OutlinedTextField(
                            value = widgetJsonPath,
                            onValueChange = { widgetJsonPath = it },
                            label = { Text("小组件布局或完整设置 JSON 文件路径") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        PtiloDisableSelection {
                            Button(
                                onClick = {
                                    showWidgetJsonDialog = false
                                    busy = true
                                    scope.launch {
                                        runCatching {
                                            val file = File(widgetJsonPath.trim())
                                            require(file.exists() && file.isFile) { "文件不存在：${file.absolutePath}" }
                                            val parsed = WidgetBoardJsonCodec.importFromJson(file.readText())
                                                ?: error("JSON 中未找到有效的小组件布局 (widgetBoards)")
                                            parsed
                                        }.onSuccess { boards ->
                                            val updated = settings.copy(
                                                ptiloExtensions = settings.ptiloExtensions.copy(widgetBoards = boards)
                                            )
                                            onUpdateSettings(updated)
                                            statusMessage = "已恢复 ${boards.size} 个小组件面板布局"
                                            statusIsError = false
                                        }.onFailure { err ->
                                            statusMessage = "小组件布局恢复失败：${err.message}"
                                            statusIsError = true
                                        }
                                        busy = false
                                    }
                                },
                                shape = CircleShape
                            ) { Text("开始恢复") }
                        }
                    },
                    dismissButton = {
                        PtiloDisableSelection {
                            TextButton(onClick = { showWidgetJsonDialog = false }) { Text("取消") }
                        }
                    }
                )
            }
        }
        item { Spacer(Modifier.height(14.dp)) }

        // 7: 同步配置分区（WebDAV / GitHub 仓库）
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Icon(painterResource(Res.drawable.globe), contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("同步配置", style = typography.titleMediumEmphasized, color = colorScheme.primary)
            }
        }
        item {
            SegmentedListItem(
                onClick = { providerMenuExpanded = true },
                leadingContent = {
                    Icon(
                        painterResource(if (settings.syncProvider == SyncProviderType.GITHUB) Res.drawable.github else Res.drawable.globe),
                        contentDescription = null
                    )
                },
                content = { Text("同步服务") },
                supportingContent = { Text("选择 WebDAV 或自有 GitHub 仓库，数据不经过第三方中转") },
                trailingContent = {
                    PtiloDisableSelection {
                        Box {
                            FilledTonalButton(
                                onClick = { providerMenuExpanded = true },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("${settings.syncProvider.displayName} ▾", style = typography.labelMedium)
                            }
                            DropdownMenu(
                                expanded = providerMenuExpanded,
                                onDismissRequest = { providerMenuExpanded = false }
                            ) {
                                SyncProviderType.entries.forEach { provider ->
                                    DropdownMenuItem(
                                        text = { Text(provider.displayName) },
                                        onClick = {
                                            providerMenuExpanded = false
                                            onUpdateSettings(settings.copy(sync = settings.sync.copy(syncProvider = provider)))
                                        }
                                    )
                                }
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 4)
            )
        }

        // 服务参数配置表单（WebDAV / GitHub）
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 4),
                content = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        when (settings.syncProvider) {
                            SyncProviderType.NONE -> {
                                Text(
                                    "当前未启用云端同步。请在上方选择 WebDAV（兼容坚果云 / Nextcloud / Alist）或 GitHub 私有仓库。",
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            SyncProviderType.WEBDAV -> {
                                OutlinedTextField(
                                    value = webDavUrl,
                                    onValueChange = { webDavUrl = it },
                                    label = { Text("WebDAV 服务器地址（如 https://dav.jianguoyun.com/dav/）") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (webDavUrl.trim().startsWith("http://")) {
                                    Text(
                                        "⚠️ 检测到 HTTP 明文地址，存在凭据泄露风险，强烈建议改用 HTTPS。",
                                        style = typography.labelSmall,
                                        color = colorScheme.error
                                    )
                                }
                                OutlinedTextField(
                                    value = webDavPath,
                                    onValueChange = { webDavPath = it },
                                    label = { Text("远端文件路径") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = webDavUser,
                                        onValueChange = { webDavUser = it },
                                        label = { Text("用户名") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = webDavPass,
                                        onValueChange = { webDavPass = it },
                                        label = { Text("密码 / 应用密码") },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    "凭据仅保存在本机受限存储中，永不随配置导出；坚果云自动启用清单指纹保护。",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            SyncProviderType.GITHUB -> {
                                OutlinedTextField(
                                    value = githubToken,
                                    onValueChange = { githubToken = it },
                                    label = { Text("GitHub Personal Access Token (需 repo 权限)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = githubRepo,
                                        onValueChange = { githubRepo = it },
                                        label = { Text("仓库 (owner/repo)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.4f)
                                    )
                                    OutlinedTextField(
                                        value = githubBranch,
                                        onValueChange = { githubBranch = it },
                                        label = { Text("分支") },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.6f)
                                    )
                                }
                                OutlinedTextField(
                                    value = githubPath,
                                    onValueChange = { githubPath = it },
                                    label = { Text("同步文件路径") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PtiloDisableSelection {
                                        FilledTonalButton(
                                            onClick = {
                                                if (busy) return@FilledTonalButton
                                                val saved = persistSyncConfigAndCreds()
                                                busy = true
                                                statusMessage = "正在创建默认私有仓库..."
                                                scope.launch {
                                                    val res = coordinator.createPrivateGithubRepo(
                                                        saved.syncGithubRepo.ifBlank { "ptilo-sync-backup" }
                                                    )
                                                    res.onSuccess { fullName ->
                                                        githubRepo = fullName
                                                        onUpdateSettings(saved.copy(sync = saved.sync.copy(syncGithubRepo = fullName)))
                                                        statusMessage = "已创建私有仓库：$fullName"
                                                        statusIsError = false
                                                    }.onFailure { err ->
                                                        statusMessage = "创建失败：${err.message}"
                                                        statusIsError = true
                                                    }
                                                    busy = false
                                                }
                                            },
                                            enabled = !busy && githubToken.isNotBlank(),
                                            shape = CircleShape
                                        ) { Text("新建默认私有仓库") }
                                    }
                                }
                            }
                        }

                        if (settings.syncProvider != SyncProviderType.NONE) {
                            PtiloDisableSelection {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val saved = persistSyncConfigAndCreds()
                                            busy = true
                                            statusMessage = "正在测试连接..."
                                            statusIsError = false
                                            scope.launch {
                                                val res = coordinator.testConnection(saved)
                                                res.onSuccess { msg ->
                                                    statusMessage = msg
                                                    statusIsError = false
                                                }.onFailure { err ->
                                                    statusMessage = err.message ?: "连接失败"
                                                    statusIsError = true
                                                }
                                                busy = false
                                             }
                                        },
                                        enabled = !busy,
                                        shape = CircleShape
                                    ) { Text("保存并测试") }

                                    Button(
                                        onClick = {
                                            val saved = persistSyncConfigAndCreds()
                                            busy = true
                                            statusMessage = "正在执行双向同步..."
                                            statusIsError = false
                                            scope.launch {
                                                val (res, updated) = coordinator.syncNow(saved)
                                                onUpdateSettings(updated)
                                                statusMessage = res.message
                                                statusIsError = !res.ok
                                                busy = false
                                            }
                                        },
                                        enabled = !busy,
                                        shape = CircleShape
                                    ) {
                                        Icon(painterResource(Res.drawable.refresh), contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (busy) "同步中..." else "立即同步")
                                    }
                                }
                            }
                        }

                        statusMessage?.let { msg ->
                            PtiloSelectionContainer {
                                Text(
                                    text = msg,
                                    style = typography.bodySmall,
                                    color = if (statusIsError) colorScheme.error else colorScheme.primary
                                )
                            }
                        }

                        if (settings.syncLastTimestamp > 0L) {
                            val timeStr = remember(settings.syncLastTimestamp) {
                                Instant.ofEpochMilli(settings.syncLastTimestamp)
                                    .atZone(ZoneId.systemDefault())
                                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                            }
                            PtiloSelectionContainer {
                                Text(
                                    text = "上次同步：$timeStr · ${settings.syncLastSummary}",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            )
        }

        item {
            PtiloReadingSyncSettings(
                accountId = accountRepository.getActiveAccount()?.userId,
                url = settings.syncWebDavUrl,
                path = settings.syncWebDavRemotePath,
                credentials = creds,
                onSave = { update ->
                    val next = update(credentialStore.load())
                    credentialStore.save(next)
                    creds = next
                    PtiloReadingSyncRuntime.refreshCredentials()
                }
            )
        }

        // 冲突合并策略
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.bolt), contentDescription = null) },
                content = { Text("冲突合并策略") },
                supportingContent = {
                    PtiloDisableSelection {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            SyncConflictPolicy.entries.forEachIndexed { idx, policy ->
                                SegmentedButton(
                                    selected = settings.syncConflictPolicy == policy,
                                    onClick = { onUpdateSettings(settings.copy(sync = settings.sync.copy(syncConflictPolicy = policy))) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = SyncConflictPolicy.entries.size),
                                    label = { Text(policy.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(2, 4)
            )
        }

        // 自动后台同步 + 周期滑块
        item {
            ExpressiveSwitchItem(
                checked = settings.syncAutoEnabled,
                icon = Res.drawable.check,
                title = "启用自动后台同步",
                description = "Android 通过 WorkManager、桌面端通过后台调度器自动定时同步（变更 5 秒防抖）",
                index = 3,
                count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(sync = settings.sync.copy(syncAutoEnabled = it))) }
            )
        }

        item {
            PtiloDisableSelection {
                SliderListItem(
                    value = settings.syncIntervalMinutes.toFloat(),
                    valueRange = 15f..360f,
                    enabled = settings.syncAutoEnabled,
                    label = "周期同步间隔",
                    trailingLabel = { "${it.roundToInt()} 分钟" },
                    trailingIcon = { Icon(painterResource(Res.drawable.refresh), null) },
                    shape = bottomListItemShape,
                    onValueChangeFinished = { onUpdateSettings(settings.copy(sync = settings.sync.copy(syncIntervalMinutes = it.roundToInt()))) }
                )
            }
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 14: JSON 剪贴板互导（兼容原 Shaft 备份）
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Icon(painterResource(Res.drawable.info), contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(s.shaftJsonTitle, style = typography.titleMediumEmphasized, color = colorScheme.primary)
            }
        }
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 1),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(s.shaftJsonHint, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = jsonText,
                            onValueChange = { jsonText = it },
                            label = { Text("Ptilo / Shaft Settings JSON") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth()
                        )
                        PtiloDisableSelection {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val ok = onImportJson(jsonText)
                                        statusMessage = if (ok) s.restoreFileSuccess else "${s.restoreFailed}JSON 格式无效"
                                        statusIsError = !ok
                                    },
                                    enabled = jsonText.isNotBlank(),
                                    shape = CircleShape
                                ) { Text(s.importJsonBtn) }
                                FilledTonalButton(
                                    onClick = { jsonText = onExportJson() },
                                    shape = CircleShape
                                ) { Text(s.exportJsonBtn) }
                                OutlinedButton(
                                    onClick = {
                                        val boards = WidgetBoardJsonCodec.importFromJson(jsonText)
                                        if (boards != null) {
                                            onUpdateSettings(
                                                settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(widgetBoards = boards))
                                            )
                                            statusMessage = "已仅恢复 ${boards.size} 个小组件面板布局"
                                            statusIsError = false
                                        } else {
                                            statusMessage = "未在 JSON 中找到有效的小组件布局 (widgetBoards)"
                                            statusIsError = true
                                        }
                                    },
                                    enabled = jsonText.isNotBlank(),
                                    shape = CircleShape
                                ) { Text("仅恢复小组件") }
                            }
                        }
                    }
                }
            )
        }
    }
}
