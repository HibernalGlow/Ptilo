package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockPlatform
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.MobileBubblePlacement
import org.ptilo.core.domain.SidebarStyle
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.dockProfile

@Composable
internal fun PtiloDockProfileEditor(
    settings: PtiloSettings,
    editedPlatform: DockPlatform,
    currentPlatform: DockPlatform,
    windowTier: PtiloWindowTier,
    onSelectPlatform: (DockPlatform) -> Unit,
    onUpdateProfile: (DockProfile) -> Unit
) {
    val profile = settings.dockProfile(editedPlatform)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DockChoiceRow(DockPlatform.entries.map { it to it.label }, editedPlatform, onSelectPlatform)
        Text(
            "两端独立保存。此设备使用${currentPlatform.label}配置。",
            style = typography.bodySmall,
            color = colorScheme.onSurfaceVariant
        )
        key(editedPlatform) { DockStartupPicker(profile, onUpdateProfile) }

        Text("Dock 形态", style = typography.labelLarge, color = colorScheme.primary)
        DockChoiceRow(
            listOf(DockStyle.FLOATING_BOTTOM to "底部悬浮", DockStyle.DOCKED_BOTTOM to "底部通栏", DockStyle.SIDE_RAIL to "悬浮导航岛"),
            profile.style
        ) { onUpdateProfile(profile.copy(style = it)) }
        if (profile.style == DockStyle.SIDE_RAIL) {
            if (editedPlatform == currentPlatform && windowTier == PtiloWindowTier.PHONE) {
                Text("当前窗口较窄，暂用底部悬浮。窗口变宽后会恢复导航岛。", style = typography.bodySmall)
            }
            DockChoiceRow(
                SidebarStyle.entries.map { it to it.displayName },
                profile.sidebarStyle,
            ) { onUpdateProfile(profile.copy(sidebarStyle = it)) }
            DockProfileSwitch("展开导航岛", profile.sidebarExpanded) { onUpdateProfile(profile.copy(sidebarExpanded = it)) }
        }

        Text("标签文字", style = typography.labelLarge, color = colorScheme.primary)
        DockChoiceRow(
            listOf(DockLabelMode.SELECTED_ONLY to "仅选中", DockLabelMode.ALWAYS to "始终显示", DockLabelMode.ICON_ONLY to "纯图标"),
            profile.labelMode
        ) { onUpdateProfile(profile.copy(labelMode = it)) }
        Surface(shape = shapes.largeIncreased, color = colorScheme.surfaceContainerLow) {
            Column {
                DockProfileSwitch("使用强调色", profile.vibrant) { onUpdateProfile(profile.copy(vibrant = it)) }
                HorizontalDivider()
                if (editedPlatform == DockPlatform.MOBILE) {
                    Text("手机端工作区气泡位置", style = typography.labelMedium, color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    DockChoiceRow(
                        MobileBubblePlacement.entries.map { it to it.displayName },
                        profile.mobileBubblePlacement,
                    ) { onUpdateProfile(profile.copy(mobileBubblePlacement = it)) }
                } else {
                    DockProfileSwitch("将工作区气泡收进底栏", profile.workspaceBubblesInBottomDock) {
                        onUpdateProfile(profile.copy(workspaceBubblesInBottomDock = it))
                    }
                }
            }
        }

        Text("Dock 入口与顺序", style = typography.labelLarge, color = colorScheme.primary)
        DockNavigationOrder(profile, onUpdateProfile)
    }
}

@Composable
private fun DockStartupPicker(profile: DockProfile, onUpdateProfile: (DockProfile) -> Unit) {
    val strings = LocalPtiloStrings.current
    val visibleTabs = remember(profile) { profile.visibleTabs() }
    val selectedTab = visibleTabs.firstOrNull { it.name == profile.startupTab }
    var expanded by remember { mutableStateOf(false) }
    Surface(shape = shapes.largeIncreased, color = colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("启动页", style = typography.titleSmall)
            Text("下次打开应用时生效，不影响 Dock 的排列。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
            Box {
                OutlinedButton(onClick = { expanded = true }) {
                    Text(selectedTab?.label(strings) ?: "跟随 Dock 首项 · ${visibleTabs.first().label(strings)}")
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("跟随 Dock 首项") }, onClick = {
                        expanded = false
                        onUpdateProfile(profile.copy(startupTab = null))
                    })
                    visibleTabs.forEach { tab ->
                        DropdownMenuItem(text = { Text(tab.label(strings)) }, onClick = {
                            expanded = false
                            onUpdateProfile(profile.copy(startupTab = tab.name))
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun DockNavigationOrder(profile: DockProfile, onUpdateProfile: (DockProfile) -> Unit) {
    val strings = LocalPtiloStrings.current
    val orderedTabs = remember(profile) { profile.orderedTabs() }
    Surface(shape = shapes.largeIncreased, color = colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            orderedTabs.forEachIndexed { index, tab ->
                val label = tab.label(strings)
                fun moveTo(target: Int) {
                    val newOrder = orderedTabs.toMutableList().apply { add(target, removeAt(index)) }
                    onUpdateProfile(profile.copy(tabOrder = newOrder.map { it.name }))
                }
                Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = typography.bodyMedium)
                        if (tab.isRequiredInDock) Text("始终显示", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                    }
                    DockMoveButton("↑", "上移$label", index > 0) { moveTo(index - 1) }
                    DockMoveButton("↓", "下移$label", index < orderedTabs.lastIndex) { moveTo(index + 1) }
                    if (!tab.isRequiredInDock) {
                        Switch(
                            checked = profile.showsTab(tab),
                            onCheckedChange = { onUpdateProfile(profile.withTabVisibility(tab, it)) },
                            modifier = Modifier.semantics { contentDescription = "在 Dock 显示$label" }
                        )
                    } else {
                        Spacer(Modifier.width(52.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DockMoveButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.size(48.dp).semantics { contentDescription = description }
    ) { Text(symbol) }
}

@Composable
private fun DockProfileSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun <T> DockChoiceRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (options.size > 2 && maxWidth < 320.dp) {
            Column(Modifier.selectableGroup()) {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected = selected == value, onClick = { onSelect(value) }, role = Role.RadioButton)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected == value, onClick = null)
                        Text(label, style = typography.bodyMedium)
                    }
                }
            }
        } else {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = selected == value,
                        onClick = { onSelect(value) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    }
}
