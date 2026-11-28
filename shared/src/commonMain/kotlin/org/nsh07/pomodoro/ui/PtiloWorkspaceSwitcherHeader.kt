package org.nsh07.pomodoro.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nsh07.pomodoro.ui.contextmenu.ptiloSecondaryMenuTrigger
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.workspace.FeatureId
import org.ptilo.core.domain.workspace.ProviderBinding
import org.ptilo.core.domain.workspace.ProviderIds
import org.ptilo.core.domain.workspace.WorkspaceDefinition
import org.ptilo.core.domain.workspace.WorkspaceNavigationConfig
import org.ptilo.core.domain.workspace.WorkspacePreferences
import org.ptilo.core.domain.workspace.WorkspaceSettings
import org.ptilo.core.domain.workspace.WorkspaceStateStore

/**
 * 全局应用级 Workspace 切换状态存储（切换空间时独立保留各空间 Tab/搜索/SourceScope 快照）。
 */
internal val LocalPtiloWorkspaceStateStore = compositionLocalOf { WorkspaceStateStore() }

internal val LocalPtiloSettingsSnapshot = compositionLocalOf<PtiloSettings?> { null }

/**
 * 将现有左上角品牌/标题区域包装为 Arc 风格 Workspace Switcher：
 * - 单击展开 Workspace Popover（按置顶与最近使用排序）
 * - 长按 / 右键或点击底部「管理工作空间」打开自定义工作空间编辑器
 * - 零新增底栏 Tab、零新增 Rail，不干扰现有自适应导航渲染器
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PtiloWorkspaceSwitcherAnchor(
    settings: PtiloSettings?,
    onUpdateSettings: ((PtiloSettings) -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable (activeWorkspace: WorkspaceDefinition?) -> Unit
) {
    val resolvedSettings = settings ?: LocalPtiloSettingsSnapshot.current
    val resolvedUpdate = onUpdateSettings ?: LocalPtiloUpdateSettings.current
    val latestSettings by rememberUpdatedState(resolvedSettings)
    val latestUpdate by rememberUpdatedState(resolvedUpdate)
    val haptic = LocalHapticFeedback.current
    var popoverExpanded by remember { mutableStateOf(false) }
    var showManagerDialog by remember { mutableStateOf(false) }

    val wsSettings = resolvedSettings?.ptiloExtensions?.workspaces
    val activeWorkspace = wsSettings?.activeWorkspace()

    fun commitWorkspaces(next: WorkspaceSettings) {
        val current = latestSettings ?: return
        val updater = latestUpdate ?: return
        updater(
            current.copy(
                ptiloExtensions = current.ptiloExtensions.copy(workspaces = next)
            )
        )
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (wsSettings != null && resolvedUpdate != null) {
                        Modifier
                            .ptiloSecondaryMenuTrigger { showManagerDialog = true }
                            .combinedClickable(
                                onClick = { popoverExpanded = true },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showManagerDialog = true
                                }
                            )
                    } else {
                        Modifier
                    }
                )
        ) {
            content(activeWorkspace)
        }

        if (wsSettings != null && resolvedUpdate != null) {
            DropdownMenu(
                expanded = popoverExpanded,
                onDismissRequest = { popoverExpanded = false },
                modifier = Modifier.widthIn(min = 248.dp, max = 300.dp)
            ) {
                Text(
                    text = "切换工作空间",
                    style = typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                wsSettings.orderedWorkspaces().forEach { ws ->
                    val isCurrent = ws.id == wsSettings.activeWorkspaceId
                    val providerCount = ws.enabledInstanceIds().size
                    DropdownMenuItem(
                        leadingIcon = {
                            Surface(
                                shape = CircleShape,
                                color = if (isCurrent) colorScheme.primary else colorScheme.surfaceContainerHighest,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = ws.icon.take(2).uppercase(),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCurrent) colorScheme.onPrimary else colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        text = {
                            Column {
                                Text(
                                    text = ws.name + if (ws.pinned) " ★" else "",
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = ws.subtitle.ifBlank { "已绑定 $providerCount 个图源实例" },
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        trailingIcon = if (isCurrent) {
                            { Text("当前", style = typography.labelSmall, color = colorScheme.primary) }
                        } else null,
                        onClick = {
                            popoverExpanded = false
                            commitWorkspaces(wsSettings.switchTo(ws.id))
                        }
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    text = { Text("管理 / 新建工作空间…", color = colorScheme.primary, fontWeight = FontWeight.SemiBold) },
                    onClick = {
                        popoverExpanded = false
                        showManagerDialog = true
                    }
                )
            }
        }
    }

    if (showManagerDialog && resolvedSettings != null && wsSettings != null && resolvedUpdate != null) {
        PtiloWorkspaceManagerDialog(
            settings = resolvedSettings,
            wsSettings = wsSettings,
            onDismiss = { showManagerDialog = false },
            onCommit = { next -> commitWorkspaces(next) }
        )
    }
}

@Composable
private fun PtiloWorkspaceManagerDialog(
    settings: PtiloSettings,
    wsSettings: WorkspaceSettings,
    onDismiss: () -> Unit,
    onCommit: (WorkspaceSettings) -> Unit
) {
    var editing by remember { mutableStateOf<WorkspaceDefinition?>(null) }
    var creating by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("工作空间管理（Workspace）") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "每个工作空间自由组合全局已注册的 Pixiv / Booru 图源实例，切换空间时各自保留导航与搜索状态。",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
                wsSettings.workspaces.forEachIndexed { index, ws ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (ws.id == wsSettings.activeWorkspaceId) {
                            colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.primaryContainer)
                            ) {
                                Text(
                                    text = ws.icon.take(2).uppercase(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onPrimaryContainer
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ws.name, style = typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${ws.enabledInstanceIds().size} 个图源 · ${ws.subtitle.ifBlank { "自定义组合" }}",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (index > 0) {
                                TextButton(onClick = { onCommit(wsSettings.moveWorkspace(index, index - 1)) }) { Text("↑") }
                            }
                            TextButton(
                                onClick = {
                                    onCommit(wsSettings.upsertWorkspace(ws.copy(pinned = !ws.pinned)))
                                }
                            ) {
                                Text(if (ws.pinned) "取消置顶" else "置顶")
                            }
                            TextButton(onClick = { editing = ws }) { Text("编辑") }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { creating = true }) { Text("新建自定义空间") }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        }
    )

    val target = editing ?: if (creating) {
        WorkspaceDefinition(
            id = "ws_custom_${System.currentTimeMillis()}",
            name = "",
            icon = "CS",
            subtitle = "自定义图源组合",
            providers = listOf(ProviderBinding(ProviderIds.PIXIV, SourceIds.PIXIV, enabled = true)),
            navigation = WorkspaceNavigationConfig(),
            preferences = WorkspacePreferences(defaultSearchInstanceId = SourceIds.PIXIV),
            builtIn = false
        )
    } else null

    if (target != null) {
        PtiloWorkspaceEditorDialog(
            initial = target,
            isNew = creating,
            settings = settings,
            onDismiss = {
                editing = null
                creating = false
            },
            onSave = { saved ->
                onCommit(wsSettings.upsertWorkspace(saved))
                editing = null
                creating = false
            },
            onDelete = if (!target.builtIn && !creating) {
                {
                    onCommit(wsSettings.deleteWorkspace(target.id))
                    editing = null
                }
            } else null
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PtiloWorkspaceEditorDialog(
    initial: WorkspaceDefinition,
    isNew: Boolean,
    settings: PtiloSettings,
    onDismiss: () -> Unit,
    onSave: (WorkspaceDefinition) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var icon by remember(initial) { mutableStateOf(initial.icon) }
    var subtitle by remember(initial) { mutableStateOf(initial.subtitle) }
    var selectedIds by remember(initial) { mutableStateOf(initial.enabledInstanceIds().toSet()) }

    val availableProviders: List<Triple<String, String, String>> = remember(settings.ptiloExtensions.booru.sites) {
        buildList {
            add(Triple(ProviderIds.PIXIV, SourceIds.PIXIV, "Pixiv"))
            settings.ptiloExtensions.booru.sites.forEach { site ->
                add(Triple(ProviderIds.fromBooruEngine(site.engineType), site.id, site.displayName))
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "新建自定义工作空间" else "编辑空间：${initial.name}") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("空间名称（如 Anime / 壁纸精选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = icon,
                        onValueChange = { icon = it.take(2) },
                        label = { Text("图标缩写") },
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                    OutlinedTextField(
                        value = subtitle,
                        onValueChange = { subtitle = it },
                        label = { Text("副标题说明") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                }
                Text("绑定图源实例（自由组合）", style = typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableProviders.forEach { (_, instanceId, label) ->
                        val checked = instanceId in selectedIds
                        FilterChip(
                            selected = checked,
                            onClick = {
                                selectedIds = if (checked) selectedIds - instanceId else selectedIds + instanceId
                            },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("删除", color = colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && selectedIds.isNotEmpty(),
                onClick = {
                    val bindings = availableProviders
                        .filter { it.second in selectedIds }
                        .map { (providerId, instanceId, _) ->
                            ProviderBinding(providerId = providerId, instanceId = instanceId, enabled = true)
                        }
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            icon = icon.trim().ifEmpty { name.trim().take(2).uppercase() },
                            subtitle = subtitle.trim(),
                            providers = bindings,
                            features = initial.features.ifEmpty {
                                setOf(FeatureId.GALLERY, FeatureId.DETAIL, FeatureId.SEARCH, FeatureId.COLLECTION, FeatureId.DOWNLOAD)
                            },
                            preferences = initial.preferences.copy(
                                defaultSearchInstanceId = bindings.firstOrNull()?.instanceId
                            )
                        )
                    )
                }
            ) {
                Text("保存")
            }
        }
    )
}
