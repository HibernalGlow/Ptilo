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
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.withDockProfile

@Composable
fun PtiloDockCustomizeDialog(
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var showPageOrder by remember { mutableStateOf(false) }
    var editedPlatform by remember { mutableStateOf(ptiloDockPlatform) }
    val scrollState = rememberScrollState()
    LaunchedEffect(showPageOrder, editedPlatform) { scrollState.scrollTo(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.expressiveDialogEntrance(),
        shape = shapes.extraLargeIncreased,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("自定义 Dock 与 Tab 顺序", style = typography.titleLargeEmphasized)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(false to "Dock 与侧栏", true to "页面内 Tab").forEachIndexed { index, (isPageOrder, label) ->
                        SegmentedButton(
                            selected = showPageOrder == isPageOrder,
                            onClick = { showPageOrder = isPageOrder },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).heightIn(max = 520.dp)
                    .fillMaxWidth().verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (showPageOrder) {
                    PtiloPageTabOrderSettings(settings, onUpdateSettings)
                } else {
                    PtiloDockProfileEditor(
                        settings = settings,
                        editedPlatform = editedPlatform,
                        currentPlatform = ptiloDockPlatform,
                        windowTier = windowTier,
                        onSelectPlatform = { editedPlatform = it },
                        onUpdateProfile = { onUpdateSettings(settings.withDockProfile(editedPlatform, it)) }
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onUpdateSettings(if (showPageOrder) settings.copy(navigation = settings.navigation.copy(tabOrders = emptyMap()))
                    else settings.withDockProfile(editedPlatform, editedPlatform.defaultProfile()))
            }) { Text(if (showPageOrder) "重置页面顺序" else "重置${editedPlatform.label}") }
        },
        confirmButton = { Button(onClick = onDismiss, shape = CircleShape) { Text("完成") } }
    )
}

@Composable
private fun PtiloPageTabOrderSettings(settings: PtiloSettings, onUpdateSettings: (PtiloSettings) -> Unit) {
    val strings = LocalPtiloStrings.current
    Text(
        "页面内顺序由两端共用。排在第一位的 Tab 将作为该页面的默认选项。",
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
                                onUpdateSettings(settings.copy(
                                    navigation = settings.navigation.copy(tabOrders = settings.tabOrders - groupKey),
                                ))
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
