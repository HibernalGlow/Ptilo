package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ceui.lisa.http.ImageReadTimeout
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.components.SliderListItem
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.bottomListItemShape
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh

@Composable
internal fun NetworkSettingsDetailPane(
    settings: PtiloSettings,
    diagnostics: DiagnosticReportDto?,
    diagLoading: Boolean,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onRunDiagnostics: () -> Unit,
    onSubPageActiveChange: (Boolean) -> Unit = {},
    onOpenBooruSources: (() -> Unit)? = null
) {
    val s = LocalPtiloStrings.current
    var showDirectTest by remember { mutableStateOf(false) }
    LaunchedEffect(showDirectTest) { onSubPageActiveChange(showDirectTest) }
    DisposableEffect(Unit) { onDispose { onSubPageActiveChange(false) } }
    if (showDirectTest) {
        PtiloPlatformBackHandler(
            enabled = true,
            predictiveEnabled = settings.predictiveBackEnabled,
            onBack = { showDirectTest = false }
        )
        PtiloDirectTestPane(settings = settings, bottomPadding = bottomPadding, onBack = { showDirectTest = false })
        return
    }
    val hasRustDebug = LocalPtiloRustDebugController.current != null
    val jumpSections = remember(hasRustDebug) {
        val offset = if (hasRustDebug) 2 else 0
        buildList {
            if (hasRustDebug) add(SettingJumpSection("Rust 后端与日志", 0, Res.drawable.query_stats))
            add(SettingJumpSection("连接方式与直连", 0 + offset, Res.drawable.bolt))
            add(SettingJumpSection("直连、DoH 与超时", 3 + offset, Res.drawable.globe))
            add(SettingJumpSection("图床镜像", 7 + offset, Res.drawable.grid_view))
            add(SettingJumpSection("代理与网络诊断", 13 + offset, Res.drawable.query_stats))
        }
    }
    DetailPaneScaffold(
        title = s.catNetworkTitle,
        subtitle = s.networkPaneSub,
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        if (hasRustDebug) {
            item(key = "rust-debug-section") { PtiloRustDebugSection() }
            item { Spacer(Modifier.height(14.dp)) }
        }
        item(key = "pixiv-transports") { PtiloNetworkModeSettings(settings, onUpdateSettings) }
        item { Spacer(Modifier.height(14.dp)) }
        item {
            SegmentedListItem(
                onClick = { showDirectTest = true },
                content = { Text("Shaft 完整直连测试") },
                supportingContent = { Text("DNS 污染、QUIC/TLS、CDN 节点、图片下载与作品 API") },
                leadingContent = { Icon(painterResource(Res.drawable.query_stats), null) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 1)
            )
            Spacer(Modifier.height(14.dp))
        }
        // 第 1 组：直连 / DoH / 超时滑块
        item {
            ExpressiveSwitchItem(
                checked = settings.directConnect,
                icon = Res.drawable.bolt,
                title = s.directConnectTitle,
                description = s.directConnectDesc,
                index = 0,
                count = 3,
                onCheckedChange = {
                    val defaultTimeout = ImageReadTimeout.defaultSeconds(it)
                    onUpdateSettings(settings.copy(
                        network = settings.network.copy(
                            directConnect = it,
                            imageReadTimeout = defaultTimeout,
                            imageReadTimeoutSeconds = defaultTimeout,
                        ),
                    ))
                }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.useSecureDns,
                icon = Res.drawable.globe,
                title = s.secureDnsTitle,
                description = s.secureDnsDesc,
                index = 1,
                count = 3,
                onCheckedChange = { onUpdateSettings(settings.copy(network = settings.network.copy(useSecureDns = it))) }
            )
        }
        item {
            PtiloDisableSelection {
                SliderListItem(
                    value = ImageReadTimeout.clampSeconds(
                        if (settings.imageReadTimeoutSeconds > 0) settings.imageReadTimeoutSeconds else settings.imageReadTimeout,
                        settings.directConnect
                    ).toFloat(),
                    valueRange = ImageReadTimeout.MIN_SECONDS.toFloat()..ImageReadTimeout.maxSeconds(settings.directConnect).toFloat(),
                    enabled = true,
                    label = s.imageTimeoutLabel,
                    trailingLabel = { "${it.roundToInt()} ${s.secondsUnit}" },
                    trailingIcon = {
                        IconButton(onClick = {
                            val seconds = ImageReadTimeout.defaultSeconds(settings.directConnect)
                            onUpdateSettings(settings.copy(
                                network = settings.network.copy(
                                    imageReadTimeout = seconds,
                                    imageReadTimeoutSeconds = seconds,
                                ),
                            ))
                        }) {
                            Icon(painterResource(Res.drawable.refresh), contentDescription = "重置")
                        }
                    },
                    shape = bottomListItemShape,
                    onValueChangeFinished = {
                        val seconds = it.roundToInt()
                        onUpdateSettings(settings.copy(
                            network = settings.network.copy(
                                imageReadTimeout = seconds,
                                imageReadTimeoutSeconds = seconds,
                            ),
                        ))
                    }
                )
            }
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 2 组：完整 5 档 ImageHostMode（直接复用 Shaft ImageHostManager）
        itemsIndexed(ImageHostMode.entries) { index, mode ->
            SegmentedListItem(
                onClick = { onUpdateSettings(settings.copy(network = settings.network.copy(imageHostMode = mode))) },
                leadingContent = {
                    PtiloDisableSelection {
                        RadioButton(selected = settings.imageHostMode == mode, onClick = null)
                    }
                },
                content = { Text(mode.displayName) },
                supportingContent = {
                    Text(if (index == 0) "Shaft ImageHostManager · #${mode.ordinalValue}" else "#${mode.ordinalValue}")
                },
                selected = settings.imageHostMode == mode,
                colors = listItemColors,
                shapes = segmentedListItemShapes(index, ImageHostMode.entries.size)
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 3 组：完整 Shaft 反代前缀 + GitHub 代理 + 桌面 HTTP/SOCKS5 主机与端口
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 2),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        if (settings.imageHostMode == ImageHostMode.CUSTOM) {
                            OutlinedTextField(
                                value = settings.customImageHost,
                                onValueChange = { onUpdateSettings(settings.copy(network = settings.network.copy(customImageHost = it))) },
                                label = { Text(s.customImageHostLabel) },
                                singleLine = true,
                                shape = shapes.large,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = settings.appApiProxy,
                            onValueChange = { onUpdateSettings(settings.copy(network = settings.network.copy(appApiProxy = it))) },
                            label = { Text(s.appApiProxyLabel) },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.githubProxy,
                            onValueChange = { onUpdateSettings(settings.copy(network = settings.network.copy(githubProxy = it))) },
                            label = { Text(s.githubProxyLabel) },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                        PtiloDisableSelection {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProxyType.entries.forEach { p ->
                                    FilterChip(
                                        selected = settings.desktopProxyType == p,
                                        onClick = { onUpdateSettings(settings.copy(network = settings.network.copy(desktopProxyType = p))) },
                                        label = { Text(p.displayName) },
                                        shape = CircleShape
                                    )
                                }
                            }
                        }
                        if (settings.desktopProxyType == ProxyType.HTTP || settings.desktopProxyType == ProxyType.SOCKS5) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = settings.desktopProxyHost,
                                    onValueChange = { onUpdateSettings(settings.copy(network = settings.network.copy(desktopProxyHost = it))) },
                                    label = { Text(s.proxyHostLabel) },
                                    singleLine = true,
                                    shape = shapes.large,
                                    modifier = Modifier.weight(2f)
                                )
                                OutlinedTextField(
                                    value = settings.desktopProxyPort.toString(),
                                    onValueChange = { raw ->
                                        raw.filter { it.isDigit() }.toIntOrNull()?.let { port ->
                                            onUpdateSettings(settings.copy(
                                                network = settings.network.copy(
                                                    desktopProxyPort = port.coerceIn(1, 65535),
                                                ),
                                            ))
                                        }
                                    },
                                    label = { Text(s.proxyPortLabel) },
                                    singleLine = true,
                                    shape = shapes.large,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            )
        }
        item {
            SegmentedListItem(
                onClick = onRunDiagnostics,
                enabled = !diagLoading,
                leadingContent = {
                    PtiloDisableSelection {
                        Icon(painterResource(Res.drawable.refresh), null)
                    }
                },
                content = { Text(if (diagLoading) s.diagnosticsRunning else s.diagnosticsRun) },
                supportingContent = {
                    if (diagnostics == null) {
                        Text(s.diagnosticsDesc)
                    } else {
                        PtiloSelectionContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                diagnostics.items.forEach { item ->
                                    Text(
                                        "${if (item.success) "✓" else "✗"} ${item.name}: ${item.message}",
                                        color = if (item.success) colorScheme.primary else colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2)
            )
        }
        if (onOpenBooruSources != null) {
            item(key = "booru-network-shortcut") {
                val booru = settings.ptiloExtensions.booru
                val enabledCount = booru.enabledSites().size
                val accountCount = booru.sites.count { it.hasAccountCredentials() }
                val customProxyCount = booru.sites.count {
                    it.proxy.mode != org.ptilo.core.domain.source.BooruProxyMode.FOLLOW_GLOBAL
                }
                Spacer(Modifier.height(14.dp))
                SegmentedListItem(
                    onClick = onOpenBooruSources,
                    leadingContent = {
                        PtiloDisableSelection {
                            Icon(painterResource(Res.drawable.globe), null)
                        }
                    },
                    content = { Text("多图源站点账号与独立网络配置") },
                    supportingContent = {
                        Text("已启用 $enabledCount 站 · $accountCount 站已配账号 · $customProxyCount 站独立代理/直连")
                    },
                    colors = listItemColors,
                    shapes = segmentedListItemShapes(0, 1)
                )
            }
        }
    }
}
