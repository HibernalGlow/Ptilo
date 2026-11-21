package org.nsh07.pomodoro.ui

import ceui.lisa.http.ImageReadTimeout
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.components.ColorSchemePickerListItem
import org.nsh07.pomodoro.ui.settingsScreen.components.LicenseBottomSheet
import org.nsh07.pomodoro.ui.settingsScreen.components.SliderListItem
import org.nsh07.pomodoro.ui.settingsScreen.components.ThemePickerListItem
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.CustomColors.switchColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.bottomListItemShape
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.topListItemShape
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.download.DownloadNaming

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.github
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.language
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restore
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.view_day

// DetailPaneScaffold 与 ExpressiveSwitchItem 已迁入 shared/commonMain/PtiloSettingsComponents.kt 供全端复用。

@Composable
internal fun NetworkSettingsDetailPane(
    settings: PtiloSettings,
    diagnostics: DiagnosticReportDto?,
    diagLoading: Boolean,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onRunDiagnostics: () -> Unit
) {
    val s = LocalPtiloStrings.current
    var showDirectTest by remember { mutableStateOf(false) }
    if (showDirectTest) {
        PtiloDirectTestPane(settings = settings, bottomPadding = bottomPadding, onBack = { showDirectTest = false })
        return
    }
    DetailPaneScaffold(title = s.catNetworkTitle, subtitle = s.networkPaneSub, bottomPadding = bottomPadding, onBack = onBack) {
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
        // 第 1 组：直连 / DoH / 隔离 No-SNI / 超时滑块
        item {
            ExpressiveSwitchItem(
                checked = settings.directConnect,
                icon = Res.drawable.bolt,
                title = s.directConnectTitle,
                description = s.directConnectDesc,
                index = 0,
                count = 4,
                onCheckedChange = {
                    val defaultTimeout = ImageReadTimeout.defaultSeconds(it)
                    onUpdateSettings(settings.copy(
                        directConnect = it,
                        imageReadTimeout = defaultTimeout,
                        imageReadTimeoutSeconds = defaultTimeout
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
                count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(useSecureDns = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.allowInsecureNoSniImageTls,
                icon = Res.drawable.contrast,
                title = s.noSniTitle,
                description = s.noSniDesc,
                index = 2,
                count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(allowInsecureNoSniImageTls = it)) }
            )
        }
        item {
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
                        onUpdateSettings(settings.copy(imageReadTimeout = seconds, imageReadTimeoutSeconds = seconds))
                    }) {
                        Icon(painterResource(Res.drawable.refresh), contentDescription = "重置")
                    }
                },
                shape = bottomListItemShape,
                onValueChangeFinished = {
                    val seconds = it.roundToInt()
                    onUpdateSettings(settings.copy(imageReadTimeout = seconds, imageReadTimeoutSeconds = seconds))
                }
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 2 组：完整 5 档 ImageHostMode（直接复用 Shaft ImageHostManager）
        itemsIndexed(ImageHostMode.entries) { index, mode ->
            SegmentedListItem(
                onClick = { onUpdateSettings(settings.copy(imageHostMode = mode)) },
                leadingContent = {
                    RadioButton(selected = settings.imageHostMode == mode, onClick = null)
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
                                onValueChange = { onUpdateSettings(settings.copy(customImageHost = it)) },
                                label = { Text(s.customImageHostLabel) },
                                singleLine = true,
                                shape = shapes.large,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = settings.appApiProxy,
                            onValueChange = { onUpdateSettings(settings.copy(appApiProxy = it)) },
                            label = { Text(s.appApiProxyLabel) },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.githubProxy,
                            onValueChange = { onUpdateSettings(settings.copy(githubProxy = it)) },
                            label = { Text(s.githubProxyLabel) },
                            singleLine = true,
                            shape = shapes.large,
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
                        if (settings.desktopProxyType == ProxyType.HTTP || settings.desktopProxyType == ProxyType.SOCKS5) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = settings.desktopProxyHost,
                                    onValueChange = { onUpdateSettings(settings.copy(desktopProxyHost = it)) },
                                    label = { Text(s.proxyHostLabel) },
                                    singleLine = true,
                                    shape = shapes.large,
                                    modifier = Modifier.weight(2f)
                                )
                                OutlinedTextField(
                                    value = settings.desktopProxyPort.toString(),
                                    onValueChange = { raw ->
                                        raw.filter { it.isDigit() }.toIntOrNull()?.let { port ->
                                            onUpdateSettings(settings.copy(desktopProxyPort = port.coerceIn(1, 65535)))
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
                leadingContent = { Icon(painterResource(Res.drawable.refresh), null) },
                content = { Text(if (diagLoading) s.diagnosticsRunning else s.diagnosticsRun) },
                supportingContent = {
                    if (diagnostics == null) {
                        Text(s.diagnosticsDesc)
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
internal fun AppearanceSettingsDetailPane(
    settings: PtiloSettings,
    appLanguage: String,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onLanguageChange: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenDockCustomize: () -> Unit,
    onOpenCardCustomize: () -> Unit = {}
) {
    val s = LocalPtiloStrings.current
    val jumpSections = remember {
        listOf(
            SettingJumpSection("导航与详情布局", 0, Res.drawable.menu),
            SettingJumpSection("形状与交互", 4, Res.drawable.palette),
            SettingJumpSection("独立入口与顶栏", 10, Res.drawable.view_day),
            SettingJumpSection("精细画框与卡片", 24, Res.drawable.grid_view)
        )
    }
    DetailPaneScaffold(
        title = s.catAppearanceTitle,
        subtitle = s.appearancePaneSub,
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        item {
            SegmentedListItem(
                onClick = onOpenDockCustomize,
                leadingContent = { Icon(painterResource(Res.drawable.menu), contentDescription = null) },
                content = { Text("自定义 Dock 与 Tab 顺序") },
                supportingContent = {
                    Text("${settings.dockStyle.displayName} · ${settings.dockLabelMode.displayName} · 全站 Tab 排序")
                },
                trailingContent = { Text("配置 >", color = colorScheme.primary, style = typography.labelMedium) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 3)
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.view_day), contentDescription = null) },
                content = { Text("作品详情默认展开方式") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text("支持左右侧栏停靠、悬浮居中弹窗与底部圆顶展开，也可在详情页顶栏随时切换")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            DetailPresentationStyle.entries.forEachIndexed { idx, style ->
                                SegmentedButton(
                                    selected = settings.detailPresentationStyle == style,
                                    onClick = { onUpdateSettings(settings.copy(detailPresentationStyle = style)) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = DetailPresentationStyle.entries.size),
                                    label = { Text(style.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                        if (settings.detailPresentationStyle == DetailPresentationStyle.SIDE_PANEL) {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                DetailSidebarSide.entries.forEachIndexed { idx, side ->
                                    SegmentedButton(
                                        selected = settings.detailSidebarSide == side,
                                        onClick = { onUpdateSettings(settings.copy(detailSidebarSide = side)) },
                                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = DetailSidebarSide.entries.size),
                                        label = { Text("Pin 在${side.displayName}", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    )
                                }
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 3)
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.language), contentDescription = null) },
                content = { Text(s.languageTitle) },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Text(s.languageDesc)
                        val langs = listOf("zh" to "简体中文", "en" to "English", "ja" to "日本語")
                        SingleChoiceSegmentedButtonRow {
                            langs.forEachIndexed { idx, (code, label) ->
                                SegmentedButton(
                                    selected = appLanguage.equals(code, ignoreCase = true),
                                    onClick = { onLanguageChange(code) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = langs.size),
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(2, 3)
            )
        }

        expressiveShapeSystemSection(
            settings = settings,
            onUpdateSettings = onUpdateSettings
        )

        item { Spacer(Modifier.height(16.dp)) }
        item {
            Text(
                "独立导航入口（底部 Dock）",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.searchAsTab,
                icon = Res.drawable.menu,
                title = "将「搜索」作为独立底部 Tab",
                description = "关闭时默认在顶部标题栏常驻搜索框；开启后在 Dock 中显示搜索标签",
                index = 0,
                count = 3,
                onCheckedChange = { enabled ->
                    val nextHidden = if (enabled) settings.dockHiddenTabs - "SEARCH" else (settings.dockHiddenTabs + "SEARCH").distinct()
                    onUpdateSettings(settings.copy(searchAsTab = enabled, dockHiddenTabs = nextHidden))
                }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.downloadsAsTab,
                icon = Res.drawable.download,
                title = "将「下载」作为独立底部 Tab",
                description = "默认收起在「我的」页面中，开启后作为独立底部入口直接访问",
                index = 1,
                count = 3,
                onCheckedChange = { enabled ->
                    val nextHidden = if (enabled) settings.dockHiddenTabs - "DOWNLOADS" else (settings.dockHiddenTabs + "DOWNLOADS").distinct()
                    onUpdateSettings(settings.copy(downloadsAsTab = enabled, dockHiddenTabs = nextHidden))
                }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.settingsAsTab,
                icon = Res.drawable.settings,
                title = "将「设置」作为独立底部 Tab",
                description = "默认收起在「我的」页面中，开启后作为独立底部入口直接访问",
                index = 2,
                count = 3,
                onCheckedChange = { enabled ->
                    val nextHidden = if (enabled) settings.dockHiddenTabs - "SETTINGS" else (settings.dockHiddenTabs + "SETTINGS").distinct()
                    onUpdateSettings(settings.copy(settingsAsTab = enabled, dockHiddenTabs = nextHidden))
                }
            )
        }

        item { Spacer(Modifier.height(12.dp)) }
        item {
            Text(
                "顶部标题栏自定义",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowLogo,
                icon = Res.drawable.palette,
                title = "顶栏显示应用图标与名称",
                description = "在顶部标题栏左侧展示 Ptilo Expressive 徽标",
                index = 0,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(topBarShowLogo = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowSearch,
                icon = Res.drawable.info,
                title = "顶栏显示搜索框",
                description = "搜索未作为独立 Tab 时，直接在顶部标题栏提供搜索输入",
                index = 1,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(topBarShowSearch = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowDownloads,
                icon = Res.drawable.download,
                title = "顶栏显示「下载」小图标",
                description = "在顶栏右侧展示 Expressive 风格下载快捷图标与任务角标",
                index = 2,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(topBarShowDownloads = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowSettings,
                icon = Res.drawable.settings,
                title = "顶栏显示「设置」小图标",
                description = "在顶栏右侧展示 Expressive 风格设置快捷图标",
                index = 3,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(topBarShowSettings = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowAccount,
                icon = Res.drawable.bolt,
                title = "顶栏显示账号入口",
                description = "默认收起在「我的」页面中，开启后在顶栏右侧展示快捷账号按钮",
                index = 4,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(topBarShowAccount = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowHostBadge,
                icon = Res.drawable.globe,
                title = "顶栏显示图床状态徽章",
                description = "在平板/桌面端顶栏展示当前窗口档位与图床镜像状态",
                index = 5,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(topBarShowHostBadge = it)) }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
        item {
            Text(
                "系统手势与返回交互",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.predictiveBackEnabled,
                icon = Res.drawable.arrow_back,
                title = s.predictiveBackTitle,
                description = s.predictiveBackDesc,
                index = 0,
                count = 2,
                onCheckedChange = { onUpdateSettings(settings.copy(predictiveBackEnabled = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.confirmExitEnabled,
                icon = Res.drawable.info,
                title = s.confirmExitTitle,
                description = s.confirmExitDesc,
                index = 1,
                count = 2,
                onCheckedChange = { onUpdateSettings(settings.copy(confirmExitEnabled = it)) }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "插画卡片显示自定义",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.primary
                )
                TextButton(onClick = onOpenCardCustomize) {
                    Text("打开卡片预览弹窗")
                }
            }
        }

        // 卡片比例模式 + 信息栏样式
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.grid_view), contentDescription = null) },
                content = { Text("图片裁剪比例与信息样式") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            CardAspectMode.entries.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = settings.cardAspectMode == mode,
                                    onClick = { onUpdateSettings(settings.copy(cardAspectMode = mode)) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = CardAspectMode.entries.size),
                                    label = { Text(mode.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            CardInfoStyle.entries.forEachIndexed { idx, style ->
                                SegmentedButton(
                                    selected = settings.cardInfoStyle == style,
                                    onClick = { onUpdateSettings(settings.copy(cardInfoStyle = style)) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = CardInfoStyle.entries.size),
                                    label = { Text(style.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 8)
            )
        }
        item {
            SliderListItem(
                value = settings.cardMinWidthDp.toFloat(),
                valueRange = 140f..320f,
                enabled = true,
                label = "卡片最小列宽（密度）",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.grid_view), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cardMinWidthDp = it.roundToInt())) }
            )
        }
        item {
            CardFrameLivePreview(settings = settings)
        }
        item {
            SliderListItem(
                value = settings.cardCornerRadiusDp.toFloat(),
                valueRange = 4f..32f,
                enabled = true,
                label = "画框圆角大小",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.palette), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cardCornerRadiusDp = it.roundToInt())) }
            )
        }
        item {
            SliderListItem(
                value = settings.cardGridSpacingDp.toFloat(),
                valueRange = 4f..24f,
                enabled = true,
                label = "画框网格间距",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.grid_view), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cardGridSpacingDp = it.roundToInt())) }
            )
        }
        item {
            SliderListItem(
                value = settings.cardBorderWidthDp.toFloat(),
                valueRange = 0f..4f,
                enabled = true,
                label = "画框描边宽度",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.contrast), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cardBorderWidthDp = it.roundToInt())) }
            )
        }
        item {
            SliderListItem(
                value = settings.cardElevationDp.toFloat(),
                valueRange = 0f..8f,
                enabled = true,
                label = "画框阴影层级",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.view_day), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cardElevationDp = it.roundToInt())) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowTitle,
                icon = Res.drawable.info,
                title = "显示作品标题",
                description = "在卡片下方栏或底部叠层展示插画标题",
                index = 3,
                count = 8,
                onCheckedChange = { onUpdateSettings(settings.copy(cardShowTitle = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowAuthor,
                icon = Res.drawable.menu,
                title = "显示画师名称",
                description = "在卡片副标题展示作者昵称",
                index = 4,
                count = 8,
                onCheckedChange = { onUpdateSettings(settings.copy(cardShowAuthor = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowBookmarks,
                icon = Res.drawable.bolt,
                title = "显示收藏数量",
                description = "展示作品热度与收藏数",
                index = 5,
                count = 8,
                onCheckedChange = { onUpdateSettings(settings.copy(cardShowBookmarks = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowBadges,
                icon = Res.drawable.contrast,
                title = "显示左上角角标",
                description = "显示多页 (2P+)、AI、R-18 与系列角标",
                index = 6,
                count = 8,
                onCheckedChange = { onUpdateSettings(settings.copy(cardShowBadges = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowQuickDownload,
                icon = Res.drawable.folder,
                title = "显示快捷下载按钮（可选）",
                description = "在卡片收藏按钮旁额外提供一键下载原图按钮；默认关闭",
                index = 7,
                count = 8,
                onCheckedChange = { onUpdateSettings(settings.copy(cardShowQuickDownload = it)) }
            )
        }
    }
}


@Composable
internal fun BrowseSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    DetailPaneScaffold(
        title = "浏览与过滤",
        subtitle = "足迹历史、私密收藏与关注、已收藏过滤、小说字数与评论过滤",
        bottomPadding = bottomPadding,
        onBack = onBack
    ) {
        // 第 1 组：浏览足迹、收藏与关注偏好
        item {
            Text(
                text = "足迹、收藏与关注",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.saveViewHistory,
                icon = Res.drawable.restore,
                title = "记录足迹",
                description = "查看作品时保存到历史足迹",
                index = 0, count = 5,
                onCheckedChange = { onUpdateSettings(settings.copy(saveViewHistory = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.privateStar,
                icon = Res.drawable.favorite,
                title = "默认私密收藏",
                description = "添加收藏时默认使用私密收藏模式",
                index = 1, count = 5,
                onCheckedChange = { onUpdateSettings(settings.copy(privateStar = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.deleteStarIllust,
                icon = Res.drawable.clear,
                title = "允许取消收藏",
                description = "再次点击已收藏按钮时取消收藏",
                index = 2, count = 5,
                onCheckedChange = { onUpdateSettings(settings.copy(deleteStarIllust = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.autoFollowAfterStar,
                icon = Res.drawable.check,
                title = "收藏后自动关注",
                description = "收藏画作后自动关注该作者",
                index = 3, count = 5,
                onCheckedChange = { onUpdateSettings(settings.copy(autoFollowAfterStar = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.privateFollow,
                icon = Res.drawable.contrast,
                title = "默认私密关注",
                description = "关注画师时默认使用私密关注模式",
                index = 4, count = 5,
                onCheckedChange = { onUpdateSettings(settings.copy(privateFollow = it)) }
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 2 组：已收藏过滤
        item {
            Text(
                text = "已收藏作品过滤",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.filterRankBookmarked,
                icon = Res.drawable.grid_view,
                title = "榜单过滤已收藏",
                description = "在日榜/周榜/月榜中自动过滤已收藏的作品",
                index = 0, count = 3,
                onCheckedChange = { onUpdateSettings(settings.copy(filterRankBookmarked = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.filterRecmdBookmarked,
                icon = Res.drawable.bolt,
                title = "推荐流过滤已收藏",
                description = "在首页发现推荐流中自动过滤已收藏的作品",
                index = 1, count = 3,
                onCheckedChange = { onUpdateSettings(settings.copy(filterRecmdBookmarked = it)) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.searchFilterBookmarked,
                icon = Res.drawable.query_stats,
                title = "搜索过滤已收藏",
                description = "在搜索结果中自动过滤已收藏的作品",
                index = 2, count = 3,
                onCheckedChange = { onUpdateSettings(settings.copy(searchFilterBookmarked = it)) }
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 3 组：评论过滤与小说长度过滤
        item {
            Text(
                text = "小说与评论过滤",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.filterComment,
                icon = Res.drawable.gavel,
                title = "过滤垃圾评论",
                description = "自动拦截纯表情、滥发与广告引流评论",
                index = 0, count = 1,
                onCheckedChange = { onUpdateSettings(settings.copy(filterComment = it)) }
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        Text("小说过滤规则（0 或留空表示不限）", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = if (settings.novelFilterMinTextLength <= 0) "" else settings.novelFilterMinTextLength.toString(),
                                onValueChange = { onUpdateSettings(settings.copy(novelFilterMinTextLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0)) },
                                label = { Text("最小字数") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = if (settings.novelFilterMaxTextLength <= 0) "" else settings.novelFilterMaxTextLength.toString(),
                                onValueChange = { onUpdateSettings(settings.copy(novelFilterMaxTextLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0)) },
                                label = { Text("最大字数") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = if (settings.novelFilterMaxTagNameLength <= 0) "" else settings.novelFilterMaxTagNameLength.toString(),
                            onValueChange = { onUpdateSettings(settings.copy(novelFilterMaxTagNameLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0)) },
                            label = { Text("标签最大长度（过滤引流广告）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            )
        }
    }
}
