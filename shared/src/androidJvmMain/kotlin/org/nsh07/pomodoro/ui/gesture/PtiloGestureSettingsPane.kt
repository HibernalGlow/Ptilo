package org.nsh07.pomodoro.ui.gesture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.gestureengine.compose.GestureRecorderPad
import dev.gestureengine.core.GestureCommandBinding
import dev.gestureengine.core.GestureCommandEngine
import dev.gestureengine.core.GestureStroke
import dev.gestureengine.core.GestureTemplate
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.clear

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloGestureSettingsPane(
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
) {
    val prefs by PtiloGestureCommandStore.state.collectAsState()
    val previewEngine = remember { GestureCommandEngine(initialConfig = prefs.engineConfig) }
    LaunchedEffect(prefs.engineConfig) {
        previewEngine.updateConfig(prefs.engineConfig)
    }

    var recordMode by remember { mutableStateOf(false) }
    var recordedStroke by remember { mutableStateOf<GestureStroke?>(null) }
    var customName by remember { mutableStateOf("") }
    var customSymbol by remember { mutableStateOf("✦") }
    var customOrientationSensitive by remember { mutableStateOf(true) }
    var customBindAction by remember { mutableStateOf<PtiloGestureAction?>(PtiloGestureAction.BOOKMARK_CURRENT) }
    var rebindTarget by remember { mutableStateOf<GestureTemplate?>(null) }
    var showJsonIoDialog by remember { mutableStateOf(false) }
    var jsonIoText by remember { mutableStateOf("") }
    var jsonIoStatus by remember { mutableStateOf<String?>(null) }

    val allTemplates = remember(prefs.engineConfig) {
        previewEngine.allTemplates().distinctBy { it.id }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onBack != null) {
                        FilledTonalIconButton(
                            onClick = onBack,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp).size(38.dp),
                        ) {
                            Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                        }
                    }
                },
                title = {
                    Text(
                        text = "手势命令",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    TextButton(
                        onClick = {
                            jsonIoText = PtiloGestureCommandStore.exportJson()
                            jsonIoStatus = "已导出当前配置（也会随 WebDAV/GitHub 云同步与 ZIP 备份自动同步）"
                            showJsonIoDialog = true
                        },
                    ) {
                        Text("导入导出")
                    }
                    TextButton(
                        onClick = { PtiloGestureCommandStore.resetDefaults() },
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text("恢复默认")
                    }
                },
                colors = detailPaneTopBarColors,
            )
        },
        containerColor = detailPaneTopBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomPadding + 24.dp,
                start = 16.dp,
                end = 16.dp,
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            // 1. 总开关与实时提示胶囊
            item(key = "gesture-master-switches") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SegmentedListItem(
                        supportingContent = { Text("在桌面端或移动端通过手绘轨迹直接触发 Ptilo 命令") },
                        trailingContent = {
                            Switch(
                                checked = prefs.enabled,
                                onCheckedChange = { PtiloGestureCommandStore.setEnabled(it) },
                            )
                        },
                        shapes = segmentedListItemShapes(0, 2),
                        colors = listItemColors,
                        onClick = { PtiloGestureCommandStore.setEnabled(!prefs.enabled) },
                    ) {
                        Text("启用全局手势命令")
                    }
                    SegmentedListItem(
                        supportingContent = { Text("绘制轨迹时顶部实时预览命中的手势符号、命令名与置信度") },
                        trailingContent = {
                            Switch(
                                checked = prefs.showLiveHud,
                                onCheckedChange = { PtiloGestureCommandStore.setShowLiveHud(it) },
                            )
                        },
                        shapes = segmentedListItemShapes(1, 2),
                        colors = listItemColors,
                        onClick = { PtiloGestureCommandStore.setShowLiveHud(!prefs.showLiveHud) },
                    ) {
                        Text("显示绘制预览胶囊")
                    }
                }
            }

            // 2. 跨平台触发方式
            item(key = "gesture-activation-presets") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "触发方式（无冲突设计）",
                        style = typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val presets = PtiloGestureActivationPreset.entries
                        presets.forEachIndexed { index, preset ->
                            val selected = prefs.activationPreset == preset
                            SegmentedListItem(
                                supportingContent = { Text(preset.subtitle) },
                                trailingContent = {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                                    ) {
                                        Text(
                                            text = if (selected) "当前" else "选择",
                                            style = typography.labelSmall,
                                            color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                },
                                shapes = segmentedListItemShapes(index, presets.size),
                                colors = listItemColors,
                                onClick = { PtiloGestureCommandStore.setActivationPreset(preset) },
                            ) {
                                Text(preset.title)
                            }
                        }
                    }
                }
            }

            // 3. 实时测试 & 自定义录制画板
            item(key = "gesture-recorder-pad") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "手势测试与自定义录制",
                                style = typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = !recordMode,
                                    onClick = { recordMode = false },
                                    label = { Text("测试") },
                                )
                                FilterChip(
                                    selected = recordMode,
                                    onClick = { recordMode = true },
                                    label = { Text("录制") },
                                )
                            }
                        }

                        GestureRecorderPad(
                            engine = previewEngine,
                            height = 210.dp,
                            placeholderText = if (recordMode) {
                                "在此一笔画录制新自定义手势（松手后下方保存）"
                            } else {
                                "在此画 ○、>、V、←、✓ 等验证实时识别与分数"
                            },
                            onStrokeCaptured = { stroke, _ ->
                                if (recordMode && stroke.size >= 5) {
                                    recordedStroke = stroke
                                }
                            },
                        )

                        if (recordMode) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedTextField(
                                    value = customName,
                                    onValueChange = { customName = it },
                                    label = { Text("手势名称") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = customSymbol,
                                    onValueChange = { customSymbol = it.take(3) },
                                    label = { Text("符号") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.45f),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilterChip(
                                    selected = customOrientationSensitive,
                                    onClick = { customOrientationSensitive = !customOrientationSensitive },
                                    label = {
                                        Text(if (customOrientationSensitive) "方向敏感（区分旋转）" else "旋转无关")
                                    },
                                )
                                Button(
                                    enabled = recordedStroke != null,
                                    onClick = {
                                        val stroke = recordedStroke ?: return@Button
                                        PtiloGestureCommandStore.saveCustomTemplate(
                                            name = customName,
                                            symbol = customSymbol,
                                            stroke = stroke,
                                            orientationSensitive = customOrientationSensitive,
                                            bindAction = customBindAction,
                                        )
                                        recordedStroke = null
                                        customName = ""
                                        recordMode = false
                                    },
                                ) {
                                    Text("保存手势")
                                }
                            }
                        }
                    }
                }
            }

            // 4. 手势 → 命令绑定列表
            item(key = "gesture-bindings-header") {
                Text(
                    text = "手势与命令绑定（点击重绑）",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                )
            }

            itemsIndexed(allTemplates, key = { _, t -> t.id }) { index, template ->
                val binding = prefs.engineConfig.bindings.firstOrNull {
                    it.gestureId == template.id && it.scope == GestureCommandBinding.SCOPE_GLOBAL
                }
                val actionLabel = binding?.actionId
                    ?.let { PtiloGestureAction.fromActionId(it)?.label ?: binding.label }
                    ?: "未绑定"
                SegmentedListItem(
                    leadingContent = {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Text(
                                    text = template.symbol.ifEmpty { "•" },
                                    style = typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    },
                    supportingContent = {
                        Text(
                            text = if (template.isBuiltIn) "内置模板 · $actionLabel" else "自定义模板 · $actionLabel",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalButton(onClick = { rebindTarget = template }) {
                                Text(if (binding == null) "绑定" else "重绑")
                            }
                            if (!template.isBuiltIn) {
                                FilledTonalIconButton(
                                    onClick = { PtiloGestureCommandStore.deleteCustomTemplate(template.id) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(painterResource(Res.drawable.clear), contentDescription = "删除自定义手势", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    },
                    shapes = segmentedListItemShapes(index, allTemplates.size),
                    colors = listItemColors,
                    onClick = { rebindTarget = template },
                ) {
                    Text(template.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    rebindTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { rebindTarget = null },
            title = { Text("为「${target.symbol} ${target.displayName}」绑定命令") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PtiloGestureAction.entries.forEach { action ->
                        TextButton(
                            onClick = {
                                PtiloGestureCommandStore.rebindGesture(target.id, action)
                                rebindTarget = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(action.label, fontWeight = FontWeight.SemiBold)
                                Text(
                                    action.description,
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = {
                            PtiloGestureCommandStore.rebindGesture(target.id, null)
                            rebindTarget = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("解除绑定", color = colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { rebindTarget = null }) {
                    Text("取消")
                }
            },
        )
    }

    if (showJsonIoDialog) {
        AlertDialog(
            onDismissRequest = { showJsonIoDialog = false },
            title = { Text("手势配置 JSON 导入 / 导出") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "复制下方 JSON 可分享自定义手势模板与绑定，或粘贴已有 JSON 点击导入恢复。",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = jsonIoText,
                        onValueChange = { jsonIoText = it },
                        minLines = 6,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    jsonIoStatus?.let { status ->
                        Text(
                            text = status,
                            style = typography.labelSmall,
                            color = colorScheme.primary,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ok = PtiloGestureCommandStore.importJson(jsonIoText)
                        jsonIoStatus = if (ok) "导入成功，已实时生效" else "JSON 格式无效，未修改当前配置"
                    },
                ) {
                    Text("导入覆盖")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJsonIoDialog = false }) {
                    Text("关闭")
                }
            },
        )
    }
}
