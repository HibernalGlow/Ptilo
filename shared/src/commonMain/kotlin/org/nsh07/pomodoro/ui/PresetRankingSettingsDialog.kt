package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.PresetCollectionConditions
import org.ptilo.core.domain.PresetCollectionConfig

@Composable
internal fun PresetRankingSettingsDialog(
    initial: PresetCollectionConfig,
    initialConditions: PresetCollectionConditions,
    close: () -> Unit,
    apply: (PresetCollectionConfig, PresetCollectionConditions) -> Unit
) {
    var config by remember { mutableStateOf(initial) }
    var conditions by remember { mutableStateOf(initialConditions) }
    val values = remember {
        mutableStateListOf(
            initial.incrementalMinutes.toString(),
            initial.refreshMinutes.toString(),
            initial.maxPages.toString(),
            initial.newestMinutes.toString(),
            initial.recentMinutes.toString(),
            initial.olderMinutes.toString(),
            initial.maxDetailsPerRun.toString()
        )
    }
    val ranges = listOf(15..10_080, 15..43_200, 1..200, 1..43_200, 1..43_200, 1..43_200, 1..220)
    val labels = listOf(
        "增量间隔（分钟）",
        "后台重采间隔（分钟）",
        "每轮最多页数",
        "30 天内作品重采（分钟）",
        "30–180 天作品重采（分钟）",
        "180 天以上作品重采（分钟）",
        "单轮详情上限（1–220）"
    )
    val valid = values.indices.all { values[it].toIntOrNull() in ranges[it] }
    AlertDialog(
        onDismissRequest = close,
        shape = MaterialTheme.shapes.extraLargeIncreased,
        title = { Text("热度采集设置") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ConfigToggle("此预设自动采集", config.automatic) { config = config.copy(automatic = it) }
                if (config.automatic) {
                    ConfigToggle("启动后检查", config.onStartup) { config = config.copy(onStartup = it) }
                    ConfigToggle("打开预设时检查", config.onOpen) { config = config.copy(onOpen = it) }
                    ConfigToggle("联网恢复时检查", config.onNetworkRestored) { config = config.copy(onNetworkRestored = it) }
                }
                ConfigToggle("保存历史快照", config.captureSnapshots) { config = config.copy(captureSnapshots = it) }
                ConfigToggle("采集不限时间范围", config.unrestrictedTimeRange) { config = config.copy(unrestrictedTimeRange = it) }
                Text(
                    "开启后点击「立即更新 / 补采」将忽略预设日期限制，直接按最新全量采集。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                labels.forEachIndexed { i, label ->
                    OutlinedTextField(
                        values[i],
                        { values[i] = it.filter(Char::isDigit) },
                        label = { Text(label) },
                        singleLine = true,
                        isError = values[i].toIntOrNull() !in ranges[i],
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("Android 设备条件 · 所有预设共用", style = MaterialTheme.typography.titleSmall)
                Text("系统按实际网络、电量和空闲状态安排运行。", style = MaterialTheme.typography.bodySmall)
                ConfigToggle("仅 Wi-Fi", conditions.wifiOnly) { conditions = conditions.copy(wifiOnly = it) }
                ConfigToggle("仅充电时", conditions.charging) { conditions = conditions.copy(charging = it) }
                ConfigToggle("电量充足", conditions.batteryNotLow) { conditions = conditions.copy(batteryNotLow = it) }
                ConfigToggle("仅设备空闲时", conditions.deviceIdle) { conditions = conditions.copy(deviceIdle = it) }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                shape = CircleShape,
                onClick = {
                    apply(
                        config.copy(
                            incrementalMinutes = values[0].toInt(),
                            refreshMinutes = values[1].toInt(),
                            maxPages = values[2].toInt(),
                            newestMinutes = values[3].toInt(),
                            recentMinutes = values[4].toInt(),
                            olderMinutes = values[5].toInt(),
                            maxDetailsPerRun = values[6].toInt()
                        ),
                        conditions
                    )
                }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = close) { Text("取消") } }
    )
}

@Composable
private fun ConfigToggle(label: String, checked: Boolean, toggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, toggle, thumbContent = null)
    }
}
