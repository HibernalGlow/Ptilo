package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.components.ColorSchemePickerListItem
import org.nsh07.pomodoro.ui.settingsScreen.components.SliderListItem
import org.nsh07.pomodoro.ui.settingsScreen.components.ThemePickerListItem
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.CustomColors.switchColors
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.bottomListItemShape
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.topListItemShape
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.refresh

private enum class PtiloSettingSection(
    val title: String,
    val subtitle: String,
    val icon: DrawableResource
) {
    NETWORK("网络与直连", "DoH、图片源、PxveAPI 代理、网络诊断", Res.drawable.globe),
    APPEARANCE("外观与主题", "浅色/深色、动态主题色、纯黑模式", Res.drawable.palette),
    SYNC("Shaft 设置同步", "Android Shaft JSON 往返导入与脱敏导出", Res.drawable.backup),
    DOWNLOAD("下载与关于", "并发任务数、保存目录、上游子仓库信息", Res.drawable.folder)
}

/**
 * 原汁原味复用 Tomato 的设置页组件与动效体系：
 * - 左栏：Tomato `TopAppBar` + `SegmentedListItem`（带 hover/press/selected 圆角形变）
 * - 右栏：Tomato `LargeFlexibleTopAppBar` + `detailPaneTopBarColors` + `SegmentedListItem` + `Switch` 内嵌图标 + `SliderListItem`
 * - 外观设置直接复用 Tomato 原版 `ThemePickerListItem` + `ColorSchemePickerListItem`
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PtiloSettingsScreen(
    settings: PtiloSettings,
    diagnostics: DiagnosticReportDto?,
    diagLoading: Boolean,
    appTheme: String,
    seedColor: Color,
    blackTheme: Boolean,
    bottomPadding: Dp,
    onThemeChange: (String) -> Unit,
    onSeedColorChange: (Color) -> Unit,
    onBlackThemeChange: (Boolean) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onRunDiagnostics: () -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Unit
) {
    var selectedSection by remember { mutableStateOf(PtiloSettingSection.NETWORK) }

    Row(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
        // 左栏：Tomato 原版 SettingsMainScreen 风格分类导航
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "设置",
                            style = LocalTextStyle.current.copy(
                                fontFamily = LocalAppFonts.current.topBarTitle,
                                fontSize = 32.sp,
                                lineHeight = 32.sp
                            )
                        )
                    },
                    colors = topBarColors
                )
            },
            containerColor = topBarColors.containerColor,
            modifier = Modifier.width(340.dp).fillMaxHeight()
        ) { innerPadding ->
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = bottomPadding,
                    start = 16.dp,
                    end = 16.dp
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(PtiloSettingSection.entries) { index, section ->
                    SegmentedListItem(
                        leadingContent = { Icon(painterResource(section.icon), contentDescription = null) },
                        supportingContent = {
                            Text(section.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        shapes = segmentedListItemShapes(index, PtiloSettingSection.entries.size),
                        colors = listItemColors,
                        selected = selectedSection == section,
                        onClick = { selectedSection = section }
                    ) {
                        Text(section.title)
                    }
                }
            }
        }

        // 右栏：Tomato 原版 Detail Pane（LargeFlexibleTopAppBar + detailPaneTopBarColors）
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(detailPaneTopBarColors.containerColor)
        ) {
            val motion = motionScheme
            AnimatedContent(
                targetState = selectedSection,
                transitionSpec = {
                    fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.defaultEffectsSpec())
                },
                modifier = Modifier.fillMaxSize()
            ) { section ->
                when (section) {
                    PtiloSettingSection.NETWORK -> NetworkSettingsDetailPane(
                        settings = settings,
                        diagnostics = diagnostics,
                        diagLoading = diagLoading,
                        bottomPadding = bottomPadding,
                        onUpdateSettings = onUpdateSettings,
                        onRunDiagnostics = onRunDiagnostics
                    )

                    PtiloSettingSection.APPEARANCE -> AppearanceSettingsDetailPane(
                        appTheme = appTheme,
                        seedColor = seedColor,
                        blackTheme = blackTheme,
                        bottomPadding = bottomPadding,
                        onThemeChange = onThemeChange,
                        onSeedColorChange = onSeedColorChange,
                        onBlackThemeChange = onBlackThemeChange
                    )

                    PtiloSettingSection.SYNC -> ShaftSyncDetailPane(
                        bottomPadding = bottomPadding,
                        onExportJson = onExportJson,
                        onImportJson = onImportJson
                    )

                    PtiloSettingSection.DOWNLOAD -> DownloadAndAboutDetailPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onUpdateSettings = onUpdateSettings
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailPaneScaffold(
    title: String,
    subtitle: String = "Ptilo 设置",
    bottomPadding: Dp,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                LargeFlexibleTopAppBar(
                    title = { Text(title, fontFamily = LocalAppFonts.current.topBarTitle) },
                    subtitle = { Text(subtitle) },
                    colors = detailPaneTopBarColors,
                    scrollBehavior = scrollBehavior
                )
            },
            containerColor = detailPaneTopBarColors.containerColor,
            modifier = Modifier
                .widthIn(max = PANE_MAX_WIDTH)
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
        ) { innerPadding ->
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = bottomPadding,
                    start = 16.dp,
                    end = 16.dp
                ),
                modifier = Modifier.fillMaxSize(),
                content = content
            )
        }
    }
}

@Composable
private fun ExpressiveSwitchItem(
    checked: Boolean,
    icon: DrawableResource,
    title: String,
    description: String,
    index: Int,
    count: Int,
    onCheckedChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    SegmentedListItem(
        onClick = {
            haptic.performToggle(!checked)
            onCheckedChange(!checked)
        },
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        content = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = {
                    haptic.performToggle(it)
                    onCheckedChange(it)
                },
                thumbContent = {
                    Icon(
                        painter = painterResource(if (checked) Res.drawable.check else Res.drawable.clear),
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize)
                    )
                },
                colors = switchColors
            )
        },
        colors = listItemColors,
        shapes = segmentedListItemShapes(index, count)
    )
}

@Composable
private fun NetworkSettingsDetailPane(
    settings: PtiloSettings,
    diagnostics: DiagnosticReportDto?,
    diagLoading: Boolean,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onRunDiagnostics: () -> Unit
) {
    DetailPaneScaffold(title = "网络与直连", subtitle = "Shaft 核心网络策略", bottomPadding = bottomPadding) {
        // 第 1 组：直连 / DoH / 隔离 No-SNI
        item {
            ExpressiveSwitchItem(
                checked = settings.directConnect,
                icon = Res.drawable.bolt,
                title = "免翻直连模式 (autoFuckChina)",
                description = "仅对 Pixiv 官方域名启用直连回退，不影响用户自建代理",
                index = 0,
                count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(directConnect = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.useSecureDns,
                icon = Res.drawable.globe,
                title = "启用 DoH 安全 DNS 解析 (useSecureDns)",
                description = "通过 Cloudflare / DNS.SB / AliDNS 解析官方域名，抵御污染",
                index = 1,
                count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(useSecureDns = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.allowInsecureNoSniImageTls,
                icon = Res.drawable.contrast,
                title = "隔离兼容：图片通道允许 No-SNI TLS（有风险）",
                description = "默认关闭。仅在直连 + 官方图片源不通时作为兜底兼容",
                index = 2,
                count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(allowInsecureNoSniImageTls = it)) }
            )
        }
        item {
            SliderListItem(
                value = settings.imageReadTimeout.toFloat(),
                valueRange = 5f..60f,
                enabled = true,
                label = "图片读取超时",
                trailingLabel = { "${it.roundToInt()} 秒" },
                trailingIcon = { Icon(painterResource(Res.drawable.refresh), null) },
                shape = bottomListItemShape,
                onValueChangeFinished = { onUpdateSettings(settings.copy(imageReadTimeout = it.roundToInt())) }
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 2 组：ImageHostMode（直接复用 Shaft ImageHostManager）
        itemsIndexed(ImageHostMode.entries) { index, mode ->
            SegmentedListItem(
                onClick = { onUpdateSettings(settings.copy(imageHostMode = mode)) },
                leadingContent = {
                    RadioButton(selected = settings.imageHostMode == mode, onClick = null)
                },
                content = { Text(mode.displayName) },
                supportingContent = {
                    Text(if (index == 0) "复用 Shaft ImageHostManager · 序号 ${mode.ordinalValue}" else "序号 ${mode.ordinalValue}")
                },
                selected = settings.imageHostMode == mode,
                colors = listItemColors,
                shapes = segmentedListItemShapes(index, ImageHostMode.entries.size)
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 3 组：代理地址与诊断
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
                                onValueChange = { onUpdateSettings(settings.copy(customImageHost = it)) },
                                label = { Text("自定义图片反代前缀") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = settings.appApiProxy,
                            onValueChange = { onUpdateSettings(settings.copy(appApiProxy = it)) },
                            label = { Text("App API 自定义代理 (PxveAPI)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProxyType.entries.forEach { p ->
                                FilterChip(
                                    selected = settings.desktopProxyType == p,
                                    onClick = { onUpdateSettings(settings.copy(desktopProxyType = p)) },
                                    label = { Text(p.displayName) },
                                    shape = CircleShape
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
                leadingContent = { Icon(painterResource(Res.drawable.refresh), null) },
                content = { Text(if (diagLoading) "正在执行网络诊断..." else "执行网络连通性诊断") },
                supportingContent = {
                    if (diagnostics == null) {
                        Text("分别探测 App API、Web 接口与图片源握手延迟")
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            diagnostics.items.forEach { item ->
                                Text(
                                    "${if (item.success) "✓" else "✗"} ${item.name}: ${item.message}",
                                    color = if (item.success) colorScheme.primary else colorScheme.error
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2)
            )
        }
    }
}

@Composable
private fun AppearanceSettingsDetailPane(
    appTheme: String,
    seedColor: Color,
    blackTheme: Boolean,
    bottomPadding: Dp,
    onThemeChange: (String) -> Unit,
    onSeedColorChange: (Color) -> Unit,
    onBlackThemeChange: (Boolean) -> Unit
) {
    DetailPaneScaffold(title = "外观与主题", subtitle = "Tomato MD3 Expressive 动态配色", bottomPadding = bottomPadding) {
        // 直接复用 Tomato 原版 ThemePickerListItem + ColorSchemePickerListItem + 纯黑主题开关
        item {
            ThemePickerListItem(
                theme = appTheme,
                onThemeChange = onThemeChange,
                items = 3,
                index = 0
            )
        }
        item {
            ColorSchemePickerListItem(
                color = seedColor,
                items = 3,
                index = 1,
                onColorChange = onSeedColorChange
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = blackTheme,
                icon = Res.drawable.contrast,
                title = "纯黑深色模式 (AMOLED)",
                description = "深色主题下使用纯黑背景以提升对比度",
                index = 2,
                count = 3,
                onCheckedChange = onBlackThemeChange
            )
        }
    }
}

@Composable
private fun ShaftSyncDetailPane(
    bottomPadding: Dp,
    onExportJson: () -> String,
    onImportJson: (String) -> Unit
) {
    var jsonText by remember { mutableStateOf("") }

    DetailPaneScaffold(title = "Shaft 设置同步", subtitle = "往返兼容 · 自动剥离敏感凭据", bottomPadding = bottomPadding) {
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 2),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        Text("粘贴 Android Shaft 导出的 Settings JSON，或导出当前桌面配置给移动端使用。", style = typography.bodySmall)
                        OutlinedTextField(
                            value = jsonText,
                            onValueChange = { jsonText = it },
                            label = { Text("Shaft Settings JSON") },
                            modifier = Modifier.fillMaxWidth().height(180.dp)
                        )
                    }
                }
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2),
                content = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        Button(onClick = { if (jsonText.isNotBlank()) onImportJson(jsonText) }, shape = CircleShape) {
                            Text("导入 JSON")
                        }
                        FilledTonalButton(onClick = { jsonText = onExportJson() }, shape = CircleShape) {
                            Text("导出当前为 Shaft JSON")
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun DownloadAndAboutDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    DetailPaneScaffold(title = "下载与关于", subtitle = "GUI 与 CLI 共享队列配置", bottomPadding = bottomPadding) {
        item {
            SliderListItem(
                value = settings.downloadConcurrentTasks.toFloat(),
                valueRange = 1f..8f,
                enabled = true,
                label = "并发下载任务数",
                trailingLabel = { "${it.roundToInt()} 线程" },
                trailingIcon = { Icon(painterResource(Res.drawable.bolt), null) },
                shape = topListItemShape,
                onValueChangeFinished = { onUpdateSettings(settings.copy(downloadConcurrentTasks = it.roundToInt())) }
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        OutlinedTextField(
                            value = settings.desktopDownloadDir,
                            onValueChange = { onUpdateSettings(settings.copy(desktopDownloadDir = it)) },
                            label = { Text("下载保存目录（留空默认 ~/Downloads/PtiloDownloads）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.fileNameTemplate,
                            onValueChange = { onUpdateSettings(settings.copy(fileNameTemplate = it)) },
                            label = { Text("文件命名模板 ({id} {title} {page})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.info), null) },
                content = { Text("Ptilo Desktop + Agent-First CLI") },
                supportingContent = { Text("UI 底座：nsh07/Tomato (MD3E) · 核心子仓：upstream/pixiv-shaft") },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 1)
            )
        }
    }
}
