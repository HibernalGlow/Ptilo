package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.PtiloSettings

/**
 * 自定义 Dock 导航栏与全站 Tab 顺序弹窗（Material 3 Expressive 规范）：
 * - Tab 0「Dock 与侧栏」：切换形态（底部悬浮胶囊 / 底部通栏导航 / 左侧边栏）、标签模式、活力配色、以及 Dock/侧栏各功能 Tab 的显隐与排列顺序。
 * - Tab 1「页面 Tab 顺序」：自定义发现页、排行榜周期、搜索模式、收藏库、小说工作区、下载筛选、设置分区、屏蔽管理与画师主页等所有 Tab 的排列顺序。
 */
@Composable
fun PtiloDockCustomizeDialog(
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalPtiloStrings.current
    val orderedDock = resolveDockTabOrder(settings)
    var customizeTab by remember { mutableIntStateOf(0) } // 0 = Dock/侧栏, 1 = 页面 Tab 顺序

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.expressiveDialogEntrance(),
        shape = shapes.extraLargeIncreased,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("自定义 Dock 与 Tab 顺序", style = typography.titleLargeEmphasized)
                    Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                        Text(
                            "当前：${windowTier.label}档",
                            style = typography.labelSmall,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("Dock 与侧栏", "所有页面 Tab 顺序").forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = customizeTab == idx,
                            onClick = { customizeTab = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .widthIn(min = 420.dp, max = 560.dp)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (customizeTab == 0) {
                    Text("Dock 形态（手机档强制底部）", style = typography.labelLarge, color = colorScheme.primary)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            DockStyle.FLOATING_BOTTOM to "底部悬浮",
                            DockStyle.DOCKED_BOTTOM to "底部通栏",
                            DockStyle.SIDE_RAIL to "左侧边栏"
                        ).forEachIndexed { idx, (style, label) ->
                            SegmentedButton(
                                selected = settings.dockStyle == style,
                                onClick = {
                                    onUpdateSettings(
                                        settings.copy(
                                            dockStyle = style,
                                            useSidebarNavigation = style == DockStyle.SIDE_RAIL
                                        )
                                    )
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    if (settings.dockStyle == DockStyle.SIDE_RAIL) {
                        Text("侧栏展开状态", style = typography.labelLarge, color = colorScheme.primary)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf(
                                false to "收起 (窄轨)",
                                true to "展开 (宽栏)"
                            ).forEachIndexed { idx, (expanded, label) ->
                                SegmentedButton(
                                    selected = settings.sidebarExpanded == expanded,
                                    onClick = { onUpdateSettings(settings.copy(sidebarExpanded = expanded)) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }

                        Surface(
                            shape = shapes.medium,
                            color = colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "💡 提示：侧栏底部 ☰ 按钮单击可快速展开或收起侧栏，长按可直接打开此自定义弹窗。",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    Text("标签文字显示策略", style = typography.labelLarge, color = colorScheme.primary)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        listOf(
                            DockLabelMode.SELECTED_ONLY to "仅选中展开",
                            DockLabelMode.ALWAYS to "始终显示",
                            DockLabelMode.ICON_ONLY to "纯图标"
                        ).forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = settings.dockLabelMode == mode,
                                onClick = { onUpdateSettings(settings.copy(dockLabelMode = mode)) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    Surface(
                        shape = shapes.largeIncreased,
                        color = colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("活力主色调 Dock 容器", style = typography.bodyMedium)
                                Text("使用 PrimaryContainer 高对比度强调色背景", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = settings.dockVibrant,
                                onCheckedChange = { onUpdateSettings(settings.copy(dockVibrant = it)) }
                            )
                        }
                    }
                    Surface(
                        shape = shapes.largeIncreased,
                        color = colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("移动端底栏融合工作区气泡", style = typography.bodyMedium)
                                    Text("隐藏边缘悬浮球，将画师头像收纳进底栏（点击展开 / 左右滑动切换）", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = settings.workspaceBubblesInBottomDockMobile,
                                    onCheckedChange = { onUpdateSettings(settings.copy(workspaceBubblesInBottomDockMobile = it)) }
                                )
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("桌面端底栏融合工作区气泡", style = typography.bodyMedium)
                                    Text("桌面使用底部 Dock 时同样将工作区头像收纳进底栏（默认关闭）", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = settings.workspaceBubblesInBottomDockDesktop,
                                    onCheckedChange = { onUpdateSettings(settings.copy(workspaceBubblesInBottomDockDesktop = it)) }
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Text("Dock / 侧栏导航项显隐与排序（推荐与我的强制显示）", style = typography.labelLarge, color = colorScheme.primary)
                    Surface(
                        shape = shapes.largeIncreased,
                        color = colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            orderedDock.forEachIndexed { idx, tabKey ->
                                val locked = tabKey in lockedDockTabs
                                val visible = tabKey !in settings.dockHiddenTabs
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("${idx + 1}. ${dockTabDisplayName(tabKey, strings)}", style = typography.bodyMedium)
                                        if (locked) {
                                            Surface(shape = CircleShape, color = colorScheme.surfaceContainerHigh) {
                                                Text(
                                                    "必显",
                                                    style = typography.labelSmall,
                                                    color = colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = {
                                                if (idx > 0) {
                                                    val mutable = orderedDock.toMutableList()
                                                    val tmp = mutable[idx - 1]
                                                    mutable[idx - 1] = mutable[idx]
                                                    mutable[idx] = tmp
                                                    onUpdateSettings(settings.copy(dockTabOrder = mutable))
                                                }
                                            },
                                            enabled = idx > 0,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) { Text("↑") }
                                        TextButton(
                                            onClick = {
                                                if (idx < orderedDock.lastIndex) {
                                                    val mutable = orderedDock.toMutableList()
                                                    val tmp = mutable[idx + 1]
                                                    mutable[idx + 1] = mutable[idx]
                                                    mutable[idx] = tmp
                                                    onUpdateSettings(settings.copy(dockTabOrder = mutable))
                                                }
                                            },
                                            enabled = idx < orderedDock.lastIndex,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) { Text("↓") }
                                        Switch(
                                            checked = visible,
                                            enabled = !locked,
                                            onCheckedChange = { checked ->
                                                val nextHidden = if (checked) settings.dockHiddenTabs - tabKey else (settings.dockHiddenTabs + tabKey).distinct()
                                                onUpdateSettings(
                                                    settings.copy(
                                                        dockHiddenTabs = nextHidden,
                                                        searchAsTab = if (tabKey == "SEARCH") checked else settings.searchAsTab,
                                                        downloadsAsTab = if (tabKey == "DOWNLOADS") checked else settings.downloadsAsTab,
                                                        settingsAsTab = if (tabKey == "SETTINGS") checked else settings.settingsAsTab
                                                    )
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        "调整各页面内分段 Tab 的展示先后顺序（排在第一位的 Tab 将作为默认首选项）",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    PtiloTabGroups.allGroupTitles.forEach { (groupKey, groupTitle) ->
                        val orderedItems = resolveTabOrder(settings, groupKey)
                        val defaults = PtiloTabGroups.defaultOrders[groupKey].orEmpty()
                        val isModified = orderedItems != defaults

                        Surface(
                            shape = shapes.largeIncreased,
                            color = colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(groupTitle, style = typography.labelLarge, color = colorScheme.primary)
                                    if (isModified) {
                                        TextButton(
                                            onClick = {
                                                onUpdateSettings(settings.copy(tabOrders = settings.tabOrders - groupKey))
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Text("重置", style = typography.labelSmall)
                                        }
                                    }
                                }
                                orderedItems.forEachIndexed { idx, itemKey ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "${idx + 1}. ${tabItemDisplayName(groupKey, itemKey, strings)}",
                                            style = typography.bodyMedium
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(
                                                onClick = {
                                                    if (idx > 0) {
                                                        val mutable = orderedItems.toMutableList()
                                                        val tmp = mutable[idx - 1]
                                                        mutable[idx - 1] = mutable[idx]
                                                        mutable[idx] = tmp
                                                        onUpdateSettings(updateTabOrder(settings, groupKey, mutable))
                                                    }
                                                },
                                                enabled = idx > 0,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.height(32.dp)
                                            ) { Text("↑") }
                                            TextButton(
                                                onClick = {
                                                    if (idx < orderedItems.lastIndex) {
                                                        val mutable = orderedItems.toMutableList()
                                                        val tmp = mutable[idx + 1]
                                                        mutable[idx + 1] = mutable[idx]
                                                        mutable[idx] = tmp
                                                        onUpdateSettings(updateTabOrder(settings, groupKey, mutable))
                                                    }
                                                },
                                                enabled = idx < orderedItems.lastIndex,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.height(32.dp)
                                            ) { Text("↓") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        onUpdateSettings(
                            settings.copy(
                                dockStyle = DockStyle.FLOATING_BOTTOM,
                                useSidebarNavigation = false,
                                dockLabelMode = DockLabelMode.SELECTED_ONLY,
                                dockVibrant = true,
                                workspaceBubblesInBottomDockMobile = true,
                                workspaceBubblesInBottomDockDesktop = false,
                                dockTabOrder = defaultDockOrder,
                                dockHiddenTabs = listOf("RANKING", "SEARCH", "LIBRARY", "DOWNLOADS", "SETTINGS"),
                                searchAsTab = false,
                                downloadsAsTab = false,
                                settingsAsTab = false,
                                tabOrders = emptyMap()
                            )
                        )
                    }
                ) { Text("恢复全部默认") }
                Button(onClick = onDismiss, shape = CircleShape) { Text("完成") }
            }
        }
    )
}
