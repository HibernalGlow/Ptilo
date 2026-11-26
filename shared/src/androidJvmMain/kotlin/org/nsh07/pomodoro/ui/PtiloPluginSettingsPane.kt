package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.plugin.api.InstalledPluginRecord
import org.ptilo.plugin.api.PluginLifecycleState
import org.ptilo.plugins.host.ContributedCommand
import org.ptilo.plugins.host.ContributedFilter
import org.ptilo.plugins.host.ContributedMcpTool
import org.ptilo.plugins.host.ContributedSearchProvider
import org.ptilo.plugins.host.ContributedSorter
import org.ptilo.plugins.host.ContributedWorkAction
import org.ptilo.plugins.host.PtiloPluginHost
import java.io.File
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.delete
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.refresh

/**
 * 跨平台共享「插件管理 (Plugins)」设置详情面板（Material 3 Expressive 规范）：
 * - Desktop / Android 统一渲染，与 CLI / MCP 共用 `PtiloPluginHost`
 * - 支持本地 `.ptplugin` 文件选择安装与 HTTPS URL 安装
 * - 支持启停切换、更新后新增权限二次确认审批、卸载（含可选清理隔离 KV 存储）
 * - 展示已聚合的命令、搜索提供者、过滤器、排序器、作品动作与 MCP 工具，并支持在 GUI 内直接试跑插件命令
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PtiloPluginSettingsPane(
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    pluginHost: PtiloPluginHost = koinInject()
) {
    val scope = rememberCoroutineScope()
    var plugins by remember { mutableStateOf(pluginHost.listPlugins()) }
    var commands by remember { mutableStateOf<List<ContributedCommand>>(emptyList()) }
    var searchProviders by remember { mutableStateOf<List<ContributedSearchProvider>>(emptyList()) }
    var filters by remember { mutableStateOf<List<ContributedFilter>>(emptyList()) }
    var sorters by remember { mutableStateOf<List<ContributedSorter>>(emptyList()) }
    var workActions by remember { mutableStateOf<List<ContributedWorkAction>>(emptyList()) }
    var mcpTools by remember { mutableStateOf<List<ContributedMcpTool>>(emptyList()) }

    var busy by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var urlInput by remember { mutableStateOf("") }
    var showUrlDialog by remember { mutableStateOf(false) }
    var uninstallTarget by remember { mutableStateOf<InstalledPluginRecord?>(null) }
    var purgeOnUninstall by remember { mutableStateOf(false) }
    var commandTarget by remember { mutableStateOf<ContributedCommand?>(null) }
    var commandArgInput by remember { mutableStateOf("") }

    fun reloadCapabilities() {
        plugins = pluginHost.listPlugins()
        scope.launch {
            busy = true
            runCatching {
                commands = pluginHost.listAllCommands()
                searchProviders = pluginHost.listSearchProviders()
                val (f, s) = pluginHost.listFiltersAndSorters()
                filters = f
                sorters = s
                workActions = pluginHost.listWorkActions()
                mcpTools = pluginHost.listMcpTools()
            }.onFailure { err ->
                feedbackMessage = "刷新插件扩展点失败：${err.message}"
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        reloadCapabilities()
    }

    val activeCount = plugins.count { it.enabled && it.pendingNewPermissions.isEmpty() }
    val pendingApprovalCount = plugins.count {
        it.pendingNewPermissions.isNotEmpty() || it.state == PluginLifecycleState.PENDING_PERMISSION_APPROVAL
    }

    DetailPaneScaffold(
        title = "插件管理",
        subtitle = "Zipline 沙盒扩展 · 与 CLI / MCP 共用插件目录",
        bottomPadding = bottomPadding,
        onBack = onBack
    ) {
        // 顶部概览与安装入口卡片
        item {
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "已安装 ${plugins.size} 个 · 已启用 $activeCount 个" +
                                    if (pendingApprovalCount > 0) " · 待审批 $pendingApprovalCount 个" else "",
                                style = typography.titleSmallEmphasized,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = "插件目录：${pluginHost.manager.pluginsRootDir.absolutePath}",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { reloadCapabilities() },
                            enabled = !busy,
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新插件列表")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val picked = pickPtiloTextFile("选择 .ptplugin 插件包", ".ptplugin")
                                if (picked != null) {
                                    val (fileName, bytes) = picked
                                    scope.launch {
                                        busy = true
                                        val tempFile = File.createTempFile("ptilo-plugin-", ".ptplugin")
                                        try {
                                            tempFile.writeBytes(bytes)
                                            val res = pluginHost.installLocal(tempFile.absolutePath, approvePermissions = true)
                                            feedbackMessage = res.fold(
                                                onSuccess = {
                                                    "已安装插件 ${it.manifest.name} (${it.manifest.id} v${it.manifest.version})"
                                                },
                                                onFailure = { "安装 $fileName 失败：${it.message}" }
                                            )
                                        } finally {
                                            tempFile.delete()
                                        }
                                        reloadCapabilities()
                                    }
                                }
                            },
                            enabled = !busy,
                            shape = CircleShape
                        ) {
                            Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("本地安装 .ptplugin", maxLines = 1, softWrap = false)
                        }

                        FilledTonalButton(
                            onClick = { showUrlDialog = true },
                            enabled = !busy,
                            shape = CircleShape
                        ) {
                            Icon(painterResource(Res.drawable.add), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("从 URL 安装", maxLines = 1, softWrap = false)
                        }
                    }

                    feedbackMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = msg,
                                    style = typography.bodySmall,
                                    color = colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { feedbackMessage = null },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭提示", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 已安装插件列表
        item {
            Text(
                text = "已安装插件 (${plugins.size})",
                style = typography.labelLarge,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }

        if (plugins.isEmpty()) {
            item {
                Surface(
                    shape = shapes.largeIncreased,
                    color = colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.bolt),
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Text("尚未安装任何插件", style = typography.titleSmall)
                        Text(
                            "点击上方「本地安装 .ptplugin」或通过 CLI `ptilo plugin install` 安装后，桌面端与 CLI 将自动同步。",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(plugins.size, key = { plugins[it].manifest.id }) { index ->
                val rec = plugins[index]
                val needsApproval = rec.pendingNewPermissions.isNotEmpty() ||
                    rec.state == PluginLifecycleState.PENDING_PERMISSION_APPROVAL

                val stateLabel = when {
                    needsApproval -> "待审批新权限"
                    rec.state == PluginLifecycleState.ERROR -> "异常"
                    rec.enabled -> "已启用"
                    else -> "已停用"
                }
                val stateBg = when {
                    needsApproval -> colorScheme.tertiaryContainer
                    rec.state == PluginLifecycleState.ERROR -> colorScheme.errorContainer
                    rec.enabled -> colorScheme.primaryContainer
                    else -> colorScheme.surfaceContainerHigh
                }
                val stateFg = when {
                    needsApproval -> colorScheme.onTertiaryContainer
                    rec.state == PluginLifecycleState.ERROR -> colorScheme.onErrorContainer
                    rec.enabled -> colorScheme.onPrimaryContainer
                    else -> colorScheme.onSurfaceVariant
                }

                SegmentedListItem(
                    onClick = {},
                    shapes = segmentedListItemShapes(index, plugins.size),
                    colors = listItemColors,
                    leadingContent = {
                        Surface(
                            shape = CircleShape,
                            color = stateBg,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painterResource(if (rec.enabled) Res.drawable.check else Res.drawable.bolt),
                                    contentDescription = null,
                                    tint = stateFg,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    content = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = rec.manifest.name,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(shape = CircleShape, color = colorScheme.surfaceContainerHighest) {
                                Text(
                                    text = "v${rec.manifest.version}",
                                    style = typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Surface(shape = CircleShape, color = stateBg) {
                                Text(
                                    text = stateLabel,
                                    style = typography.labelSmall,
                                    color = stateFg,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    supportingContent = {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Text(
                                text = rec.manifest.id +
                                    (rec.manifest.author.takeIf { it.isNotBlank() }?.let { " · by $it" } ?: "") +
                                    " · SHA256 ${rec.packageSha256.take(10)}",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                            if (rec.manifest.description.isNotBlank()) {
                                Text(rec.manifest.description, style = typography.bodySmall)
                            }
                            if (rec.approvedPermissions.isNotEmpty() || rec.pendingNewPermissions.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    rec.approvedPermissions.forEach { perm ->
                                        Surface(shape = CircleShape, color = colorScheme.surfaceContainerHigh) {
                                            Text(
                                                text = perm.name,
                                                style = typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    rec.pendingNewPermissions.forEach { perm ->
                                        Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
                                            Text(
                                                text = "+ ${perm.name} (待确认)",
                                                style = typography.labelSmall,
                                                color = colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            rec.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                                Text("最近错误：$err", style = typography.bodySmall, color = colorScheme.error)
                            }
                            if (needsApproval) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            val res = pluginHost.approvePermissions(rec.manifest.id)
                                            feedbackMessage = res.fold(
                                                onSuccess = { "已批准 ${it.manifest.name} 的新增权限" },
                                                onFailure = { "权限批准失败：${it.message}" }
                                            )
                                            reloadCapabilities()
                                        }
                                    },
                                    enabled = !busy,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text("批准新增权限并激活", style = typography.labelMedium)
                                }
                            }
                        }
                    },
                    trailingContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Switch(
                                checked = rec.enabled,
                                enabled = !busy,
                                onCheckedChange = { checked ->
                                    scope.launch {
                                        busy = true
                                        val res = pluginHost.setEnabled(rec.manifest.id, checked)
                                        feedbackMessage = res.fold(
                                            onSuccess = {
                                                if (checked) "已启用 ${it.manifest.name}" else "已停用 ${it.manifest.name}"
                                            },
                                            onFailure = { "切换状态失败：${it.message}" }
                                        )
                                        reloadCapabilities()
                                    }
                                }
                            )
                            IconButton(
                                onClick = {
                                    purgeOnUninstall = false
                                    uninstallTarget = rec
                                },
                                enabled = !busy
                            ) {
                                Icon(
                                    painterResource(Res.drawable.delete),
                                    contentDescription = "卸载插件",
                                    tint = colorScheme.error
                                )
                            }
                        }
                    }
                )
            }
        }

        // 已激活扩展点聚合概览
        item {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "已激活扩展点能力",
                style = typography.labelLarge,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }

        item {
            Surface(
                shape = shapes.largeIncreased,
                color = colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "命令 (${commands.size}) · 搜索源 (${searchProviders.size}) · 过滤器 (${filters.size}) · 排序器 (${sorters.size}) · 作品动作 (${workActions.size}) · MCP 工具 (${mcpTools.size})",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )

                    if (commands.isNotEmpty()) {
                        HorizontalDivider()
                        Text("可运行插件命令", style = typography.labelMedium, color = colorScheme.primary)
                        commands.forEach { cmd ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${cmd.spec.title} (${cmd.pluginId} :: ${cmd.spec.id})", style = typography.bodyMedium)
                                    if (cmd.spec.description.isNotBlank()) {
                                        Text(cmd.spec.description, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                                    }
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (cmd.spec.acceptsArgument) {
                                            commandArgInput = ""
                                            commandTarget = cmd
                                        } else {
                                            scope.launch {
                                                busy = true
                                                val res = pluginHost.executeCommand(cmd.pluginId, cmd.spec.id, "")
                                                feedbackMessage = "${cmd.spec.title}: ${res.message} ${res.outputJson}"
                                                busy = false
                                            }
                                        }
                                    },
                                    enabled = !busy,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("运行", style = typography.labelSmall)
                                }
                            }
                        }
                    }

                    if (mcpTools.isNotEmpty()) {
                        HorizontalDivider()
                        Text("已注册 MCP 工具", style = typography.labelMedium, color = colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            mcpTools.forEach { tool ->
                                Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                                    Text(
                                        text = "${tool.pluginId}.${tool.spec.name}",
                                        style = typography.labelSmall,
                                        color = colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            shape = shapes.extraLargeIncreased,
            title = { Text("从 URL 安装 .ptplugin", style = typography.titleLargeEmphasized) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "输入指向 .ptplugin 插件包的 HTTPS 下载地址（支持 GitHub Release 资产链接）。",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("插件包 URL") },
                        placeholder = { Text("https://.../example-plugin.ptplugin") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val url = urlInput.trim()
                        if (url.isNotBlank()) {
                            showUrlDialog = false
                            scope.launch {
                                busy = true
                                val res = pluginHost.installFromUrl(url, approvePermissions = true)
                                feedbackMessage = res.fold(
                                    onSuccess = { "已从 URL 安装 ${it.manifest.name} (${it.manifest.id})" },
                                    onFailure = { "URL 安装失败：${it.message}" }
                                )
                                urlInput = ""
                                reloadCapabilities()
                            }
                        }
                    },
                    enabled = urlInput.isNotBlank() && !busy,
                    shape = CircleShape
                ) { Text("安装") }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) { Text("取消") }
            }
        )
    }

    uninstallTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { uninstallTarget = null },
            shape = shapes.extraLargeIncreased,
            title = { Text("卸载插件「${target.manifest.name}」？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("将停止并移除 ${target.manifest.id} v${target.manifest.version}。")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Checkbox(checked = purgeOnUninstall, onCheckedChange = { purgeOnUninstall = it })
                        Text("同时清理该插件的独立 KV 存储数据", style = typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        uninstallTarget = null
                        scope.launch {
                            busy = true
                            val res = pluginHost.uninstall(target.manifest.id, purgeStorage = purgeOnUninstall)
                            feedbackMessage = if (res.getOrDefault(false)) {
                                "已卸载插件 ${target.manifest.name}"
                            } else {
                                "卸载失败：${res.exceptionOrNull()?.message ?: "未知错误"}"
                            }
                            reloadCapabilities()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.error),
                    shape = CircleShape
                ) { Text("确认卸载") }
            },
            dismissButton = {
                TextButton(onClick = { uninstallTarget = null }) { Text("取消") }
            }
        )
    }

    commandTarget?.let { cmd ->
        AlertDialog(
            onDismissRequest = { commandTarget = null },
            shape = shapes.extraLargeIncreased,
            title = { Text("运行命令：${cmd.spec.title}") },
            text = {
                OutlinedTextField(
                    value = commandArgInput,
                    onValueChange = { commandArgInput = it },
                    label = { Text("命令参数 (可选)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        commandTarget = null
                        scope.launch {
                            busy = true
                            val res = pluginHost.executeCommand(cmd.pluginId, cmd.spec.id, commandArgInput)
                            feedbackMessage = "${cmd.spec.title}: ${res.message} ${res.outputJson}"
                            busy = false
                        }
                    },
                    shape = CircleShape
                ) { Text("执行") }
            },
            dismissButton = {
                TextButton(onClick = { commandTarget = null }) { Text("取消") }
            }
        )
    }
}
