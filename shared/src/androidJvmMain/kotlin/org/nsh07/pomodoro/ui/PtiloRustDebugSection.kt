package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.query_stats

private val LOG_SIZE_CAPS_MB = listOf(1, 2, 5, 10)

/**
 * Rust 后端严格模式开关与实时调用日志设置面板（仅在注入 [LocalPtiloRustDebugController] 时展示）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PtiloRustDebugSection() {
    val controller = LocalPtiloRustDebugController.current ?: return
    val state by controller.snapshot.collectAsState()
    val clipboard = LocalClipboardManager.current
    var logFilterMode by remember { mutableIntStateOf(0) } // 0=全部, 1=异常与回退, 2=仅失败与拦截

    val displayedLogs = remember(state.recentLogs, logFilterMode) {
        val base = when (logFilterMode) {
            1 -> state.recentLogs.filter { line ->
                line.contains("[FALLBACK_KT]") || line.contains("[RUST_ERR]") || line.contains("[STRICT_BLOCK]")
            }
            2 -> state.recentLogs.filter { line ->
                line.contains("[RUST_ERR]") || line.contains("[STRICT_BLOCK]")
            }
            else -> state.recentLogs
        }
        base.asReversed()
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
        // 0: 状态与实时计数总览卡片
        SegmentedListItem(
            onClick = {},
            colors = listItemColors,
            shapes = segmentedListItemShapes(0, 7),
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Rust 后端、严格模式与日志",
                            style = typography.titleMedium,
                            color = colorScheme.onSurface
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (state.engineAvailable) colorScheme.primaryContainer else colorScheme.errorContainer
                        ) {
                            Text(
                                text = if (state.engineAvailable) "Rust 引擎已加载" else "未加载 Rust 引擎",
                                style = typography.labelSmall,
                                color = if (state.engineAvailable) colorScheme.onPrimaryContainer else colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    PtiloSelectionContainer {
                        Text(
                            text = state.enginePath ?: "Rust 引擎不可用",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.strictOverriddenByEnv || state.loggingOverriddenByEnv) {
                        val envNames = buildList {
                            if (state.strictOverriddenByEnv) add("PTILO_RUST_STRICT")
                            if (state.loggingOverriddenByEnv) add("PTILO_RUST_LOG")
                        }.joinToString(" / ")
                        Surface(shape = shapes.small, color = colorScheme.secondaryContainer) {
                            Text(
                                text = "当前启动受环境变量 $envNames 覆盖，重启后将继续优先读取环境变量；下方开关即时生效并写入配置。",
                                style = typography.labelSmall,
                                color = colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RustStatBadge("Rust 成功 ${state.rustOkCount}", colorScheme.primaryContainer, colorScheme.onPrimaryContainer)
                        RustStatBadge("Rust 失败 ${state.rustErrorCount}", colorScheme.errorContainer, colorScheme.onErrorContainer)
                        RustStatBadge("Kotlin 回退 ${state.kotlinFallbackCount}", colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer)
                        RustStatBadge("严格拦截 ${state.strictBlockedCount}", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
                    }
                }
            }
        )

        // 1: 开关 — 关闭 Kotlin 回退（纯 Rust 严格模式）
        ExpressiveSwitchItem(
            checked = state.strictRustNoFallback,
            icon = Res.drawable.bolt,
            title = "关闭 Kotlin 回退（纯 Rust 严格模式）",
            description = if (state.strictLockedByBuild) "测试包强制开启；已接入的路径失败时不会回退。"
                else "开启后所有已接入仓储与网关禁止静默回退至 OkHttp / Room，失败直接抛出 [RustStrict] 暴露缺口",
            index = 1,
            count = 7,
            enabled = !state.strictLockedByBuild,
            onCheckedChange = controller::setStrictRustNoFallback
        )

        // 2: 开关 — Rust 桥接调用日志总开关
        ExpressiveSwitchItem(
            checked = state.loggingEnabled,
            icon = Res.drawable.query_stats,
            title = "记录 Rust 桥接调用日志",
            description = "实时记录每次 RPC 走 Rust 还是回退 Kotlin（关闭后仅累加计数，不写入内存与磁盘日志）",
            index = 2,
            count = 7,
            onCheckedChange = controller::setLoggingEnabled
        )

        // 3: 开关 — 仅记录异常与回退（精简日志）
        ExpressiveSwitchItem(
            checked = state.onlyLogIssues,
            enabled = state.loggingEnabled,
            icon = Res.drawable.gavel,
            title = "仅记录异常与回退（精简日志）",
            description = "跳过常规 [RUST_OK] 记录（仍累加成功计数），避免高频列表读取冲刷 300 条环形缓冲区",
            index = 3,
            count = 7,
            onCheckedChange = controller::setOnlyLogIssues
        )

        // 4: 开关 — 异步写入本地日志文件
        ExpressiveSwitchItem(
            checked = state.fileLoggingEnabled,
            enabled = state.loggingEnabled,
            icon = Res.drawable.folder,
            title = "异步写入本地日志文件",
            description = "后台单线程异步追加写入 ${state.logFilePath}，达到上限后自动轮转清空",
            index = 4,
            count = 7,
            onCheckedChange = controller::setFileLoggingEnabled
        )

        // 5: 开关 — 日志包含脱敏参数摘要
        ExpressiveSwitchItem(
            checked = state.logParamsEnabled,
            enabled = state.loggingEnabled,
            icon = Res.drawable.info,
            title = "日志包含脱敏参数摘要",
            description = "附带精简请求参数；自动屏蔽 Token、Cookie、密码、密钥与 OAuth 回调码",
            index = 5,
            count = 7,
            onCheckedChange = controller::setLogParamsEnabled
        )

        // 6: 日志上限、操作按钮与实时查看区
        SegmentedListItem(
            onClick = {},
            colors = listItemColors,
            shapes = segmentedListItemShapes(6, 7),
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    PtiloDisableSelection {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "本地日志文件大小上限",
                                style = typography.labelMedium,
                                color = colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LOG_SIZE_CAPS_MB.forEach { sizeMb ->
                                    FilterChip(
                                        selected = state.maxLogFileSizeMb == sizeMb,
                                        enabled = state.loggingEnabled && state.fileLoggingEnabled,
                                        onClick = { controller.setMaxLogFileSizeMb(sizeMb) },
                                        label = { Text("$sizeMb MB") },
                                        shape = CircleShape
                                    )
                                }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(onClick = controller::runSelfPing) {
                                Text("Ping 检测")
                            }
                            OutlinedButton(onClick = controller::openLogDirectory) {
                                Text("打开日志目录")
                            }
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(displayedLogs.joinToString("\n")))
                                },
                                enabled = displayedLogs.isNotEmpty()
                            ) {
                                Text("复制日志")
                            }
                            OutlinedButton(onClick = controller::clearLogs) {
                                Text("清空日志")
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = logFilterMode == 0,
                                onClick = { logFilterMode = 0 },
                                label = { Text("全部 (${state.recentLogs.size})") },
                                shape = CircleShape
                            )
                            FilterChip(
                                selected = logFilterMode == 1,
                                onClick = { logFilterMode = 1 },
                                label = { Text("仅异常与回退") },
                                shape = CircleShape
                            )
                            FilterChip(
                                selected = logFilterMode == 2,
                                onClick = { logFilterMode = 2 },
                                label = { Text("仅失败与拦截") },
                                shape = CircleShape
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 110.dp, max = 260.dp)
                            .background(colorScheme.surfaceContainerLowest, RoundedCornerShape(14.dp))
                            .padding(10.dp)
                    ) {
                        val vScroll = rememberScrollState()
                        val hScroll = rememberScrollState()
                        PtiloSelectionContainer {
                            Text(
                                text = if (displayedLogs.isEmpty()) {
                                    if (state.loggingEnabled) "暂无匹配日志。触发任意刷新、详情或点击“Ping 检测”后将实时显示。"
                                    else "调用日志已关闭，打开上方开关后开始记录。"
                                } else {
                                    displayedLogs.joinToString("\n")
                                },
                                style = typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                ),
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(vScroll)
                                    .horizontalScroll(hScroll)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
        )
    }
}

@Composable
private fun RustStatBadge(
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(shape = shapes.small, color = containerColor) {
        Text(
            text = label,
            style = typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
