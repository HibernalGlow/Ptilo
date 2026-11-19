package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.PtiloSettings

/**
 * Material 3 三档响应式窗口断点（手机 / 平板 / 桌面）：
 * - PHONE (< 600.dp): 移动端单栏布局、强制底部悬浮/通栏 Dock、作品详情底部弹出抽屉、设置与小说单栏返回导航
 * - TABLET (600.dp ..< 1024.dp): 平板中屏布局、支持左侧窄轨或底部 Dock、作品详情右侧悬浮覆盖不常驻挤压、设置/小说紧凑双栏
 * - DESKTOP (>= 1024.dp): 桌面宽屏布局、完整悬浮 Dock 或侧栏、作品详情右侧常驻分栏、设置/小说宽敞双栏
 */
enum class PtiloWindowTier(val label: String) {
    PHONE("手机"),
    TABLET("平板"),
    DESKTOP("桌面");

    companion object {
        fun fromWidth(width: Dp): PtiloWindowTier = when {
            width < 600.dp -> PHONE
            width < 1024.dp -> TABLET
            else -> DESKTOP
        }
    }
}

private val defaultDockOrder = listOf("DISCOVER", "SEARCH", "LIBRARY", "NOVELS", "DOWNLOADS", "SETTINGS")
private val lockedDockTabs = setOf("DISCOVER", "SETTINGS")

internal fun resolveDockTabOrder(settings: PtiloSettings): List<String> {
    val valid = settings.dockTabOrder.filter { it in defaultDockOrder }.distinct()
    return valid + defaultDockOrder.filterNot { it in valid }
}

internal fun dockTabDisplayName(key: String, s: PtiloStrings): String = when (key) {
    "DISCOVER" -> s.tabDiscover
    "SEARCH" -> s.tabSearch
    "LIBRARY" -> s.tabLibrary
    "NOVELS" -> s.tabNovels
    "DOWNLOADS" -> s.tabDownloads
    "SETTINGS" -> s.tabSettings
    else -> key
}

/**
 * 自定义 Dock 导航栏弹窗（Material 3 Expressive 规范）：
 * 支持实时切换形态（底部悬浮胶囊 / 底部通栏导航 / 左侧边栏）、标签模式（仅选中展开 / 始终显示 / 纯图标）、
 * 活力配色、以及各功能 Tab 的显隐与排列顺序。
 */
@Composable
fun PtiloDockCustomizeDialog(
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalPtiloStrings.current
    val ordered = resolveDockTabOrder(settings)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = shapes.extraLargeIncreased,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("自定义 Dock 导航栏", style = typography.titleLargeEmphasized)
                Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                    Text(
                        "当前：${windowTier.label}档",
                        style = typography.labelSmall,
                        color = colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.widthIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Dock 形态（手机档自动保持底部导航）", style = typography.labelLarge, color = colorScheme.primary)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    DockStyle.entries.forEachIndexed { idx, style ->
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
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = DockStyle.entries.size),
                            label = { Text(style.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                Text("标签文字显示方式", style = typography.labelLarge, color = colorScheme.primary)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    DockLabelMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = settings.dockLabelMode == mode,
                            onClick = { onUpdateSettings(settings.copy(dockLabelMode = mode)) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = DockLabelMode.entries.size),
                            label = { Text(mode.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("活力主题容器色", style = typography.bodyMedium)
                        Text("关闭后使用柔和的表面色容器", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = settings.dockVibrant,
                        onCheckedChange = { onUpdateSettings(settings.copy(dockVibrant = it)) }
                    )
                }

                HorizontalDivider()
                Text("Dock 模块显隐与顺序（发现/设置常驻）", style = typography.labelLarge, color = colorScheme.primary)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ordered.forEachIndexed { idx, tabKey ->
                        val locked = tabKey in lockedDockTabs
                        val visible = locked || tabKey !in settings.dockHiddenTabs
                        Surface(
                            shape = shapes.large,
                            color = colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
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
                                                val mutable = ordered.toMutableList()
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
                                            if (idx < ordered.lastIndex) {
                                                val mutable = ordered.toMutableList()
                                                val tmp = mutable[idx + 1]
                                                mutable[idx + 1] = mutable[idx]
                                                mutable[idx] = tmp
                                                onUpdateSettings(settings.copy(dockTabOrder = mutable))
                                            }
                                        },
                                        enabled = idx < ordered.lastIndex,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) { Text("↓") }
                                    Switch(
                                        checked = visible,
                                        enabled = !locked,
                                        onCheckedChange = { checked ->
                                            val nextHidden = if (checked) settings.dockHiddenTabs - tabKey else (settings.dockHiddenTabs + tabKey).distinct()
                                            onUpdateSettings(settings.copy(dockHiddenTabs = nextHidden))
                                        }
                                    )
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
                                dockTabOrder = defaultDockOrder,
                                dockHiddenTabs = emptyList()
                            )
                        )
                    }
                ) { Text("恢复默认") }
                Button(onClick = onDismiss, shape = CircleShape) { Text("完成") }
            }
        }
    )
}
