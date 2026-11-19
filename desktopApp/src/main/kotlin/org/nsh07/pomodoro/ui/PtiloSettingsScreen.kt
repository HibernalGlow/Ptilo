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
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.components.ColorSchemePickerListItem
import org.nsh07.pomodoro.ui.settingsScreen.components.LicenseBottomSheet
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
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.github
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.language
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restore
import tomato.shared.generated.resources.view_day

private enum class PtiloSettingSection(
    val icon: DrawableResource
) {
    NETWORK(Res.drawable.globe),
    APPEARANCE(Res.drawable.palette),
    BACKUP(Res.drawable.backup),
    DOWNLOAD(Res.drawable.folder),
    ABOUT(Res.drawable.info);

    fun title(s: PtiloStrings): String = when (this) {
        NETWORK -> s.catNetworkTitle
        APPEARANCE -> s.catAppearanceTitle
        BACKUP -> s.catBackupTitle
        DOWNLOAD -> s.catDownloadTitle
        ABOUT -> s.catAboutTitle
    }

    fun subtitle(s: PtiloStrings): String = when (this) {
        NETWORK -> s.catNetworkSub
        APPEARANCE -> s.catAppearanceSub
        BACKUP -> s.catBackupSub
        DOWNLOAD -> s.catDownloadSub
        ABOUT -> s.catAboutSub
    }
}

/**
 * 原汁原味复用 Tomato 的设置页组件与动效体系：
 * - 左栏：Tomato `TopAppBar` + `SegmentedListItem`（5 大独立模块：网络与直连 / 外观与布局 / 备份与恢复 / 下载配置 / 关于 Ptilo）
 * - 右栏：Tomato `LargeFlexibleTopAppBar` + `detailPaneTopBarColors` + `ThemePickerListItem` + `ColorSchemePickerListItem` + `SliderListItem` + `LicenseBottomSheet`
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
    appLanguage: String,
    windowTier: PtiloWindowTier,
    bottomPadding: Dp,
    onThemeChange: (String) -> Unit,
    onSeedColorChange: (Color) -> Unit,
    onBlackThemeChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenDockCustomize: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean
) {
    val strings = LocalPtiloStrings.current
    val isCompact = windowTier == PtiloWindowTier.PHONE
    val isTablet = windowTier == PtiloWindowTier.TABLET
    var selectedSection by remember { mutableStateOf(PtiloSettingSection.NETWORK) }
    var showDetailOnCompact by remember { mutableStateOf(false) }
    val compactBack: (() -> Unit)? = if (isCompact) ({ showDetailOnCompact = false }) else null

    val categoryPane: @Composable (Modifier) -> Unit = { paneModifier ->
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            strings.settingsTitle,
                            style = LocalTextStyle.current.copy(
                                fontFamily = LocalAppFonts.current.topBarTitle,
                                fontSize = 32.sp,
                                lineHeight = 32.sp
                            ),
                            modifier = Modifier.padding(top = if (settings.useSidebarNavigation && !isCompact) 0.dp else 18.dp)
                        )
                    },
                    colors = topBarColors
                )
            },
            containerColor = topBarColors.containerColor,
            modifier = paneModifier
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
                            Text(section.subtitle(strings), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        shapes = segmentedListItemShapes(index, PtiloSettingSection.entries.size),
                        colors = listItemColors,
                        selected = !isCompact && selectedSection == section,
                        onClick = {
                            selectedSection = section
                            if (isCompact) showDetailOnCompact = true
                        }
                    ) {
                        Text(section.title(strings))
                    }
                }
            }
        }
    }

    val detailPane: @Composable (Modifier) -> Unit = { paneModifier ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = paneModifier.background(detailPaneTopBarColors.containerColor)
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
                        onBack = compactBack,
                        onUpdateSettings = onUpdateSettings,
                        onRunDiagnostics = onRunDiagnostics
                    )

                    PtiloSettingSection.APPEARANCE -> AppearanceSettingsDetailPane(
                        settings = settings,
                        appTheme = appTheme,
                        seedColor = seedColor,
                        blackTheme = blackTheme,
                        appLanguage = appLanguage,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        onThemeChange = onThemeChange,
                        onSeedColorChange = onSeedColorChange,
                        onBlackThemeChange = onBlackThemeChange,
                        onLanguageChange = onLanguageChange,
                        onUpdateSettings = onUpdateSettings,
                        onOpenDockCustomize = onOpenDockCustomize
                    )

                    PtiloSettingSection.BACKUP -> BackupRestoreDetailPane(
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        onExportJson = onExportJson,
                        onImportJson = onImportJson
                    )

                    PtiloSettingSection.DOWNLOAD -> DownloadSettingsDetailPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.ABOUT -> AboutPtiloDetailPane(
                        bottomPadding = bottomPadding,
                        onBack = compactBack
                    )
                }
            }
        }
    }

    if (isCompact) {
        Box(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
            if (showDetailOnCompact) { detailPane(Modifier.fillMaxSize()) } else { categoryPane(Modifier.fillMaxSize()) }
        }
    } else {
        Row(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
            categoryPane(Modifier.width(if (isTablet) 256.dp else 340.dp).fillMaxHeight())
            detailPane(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailPaneScaffold(
    title: String,
    subtitle: String,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                LargeFlexibleTopAppBar(
                    title = { Text(title, fontFamily = LocalAppFonts.current.topBarTitle) },
                    subtitle = { Text(subtitle) },
                    navigationIcon = {
                        if (onBack != null) {
                            FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes(), modifier = Modifier.padding(start = 8.dp)) {
                                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                            }
                        }
                    },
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
    onBack: (() -> Unit)? = null,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onRunDiagnostics: () -> Unit
) {
    val s = LocalPtiloStrings.current
    DetailPaneScaffold(title = s.catNetworkTitle, subtitle = s.networkPaneSub, bottomPadding = bottomPadding, onBack = onBack) {
        // 第 1 组：直连 / DoH / 隔离 No-SNI / 超时滑块
        item {
            ExpressiveSwitchItem(
                checked = settings.directConnect,
                icon = Res.drawable.bolt,
                title = s.directConnectTitle,
                description = s.directConnectDesc,
                index = 0,
                count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(directConnect = it)) }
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
                value = settings.imageReadTimeout.toFloat(),
                valueRange = 5f..60f,
                enabled = true,
                label = s.imageTimeoutLabel,
                trailingLabel = { "${it.roundToInt()} ${s.secondsUnit}" },
                trailingIcon = { Icon(painterResource(Res.drawable.refresh), null) },
                shape = bottomListItemShape,
                onValueChangeFinished = { onUpdateSettings(settings.copy(imageReadTimeout = it.roundToInt())) }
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
private fun AppearanceSettingsDetailPane(
    settings: PtiloSettings,
    appTheme: String,
    seedColor: Color,
    blackTheme: Boolean,
    appLanguage: String,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onThemeChange: (String) -> Unit,
    onSeedColorChange: (Color) -> Unit,
    onBlackThemeChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenDockCustomize: () -> Unit
) {
    val s = LocalPtiloStrings.current
    DetailPaneScaffold(title = s.catAppearanceTitle, subtitle = s.appearancePaneSub, bottomPadding = bottomPadding, onBack = onBack) {
        // 直接复用 Tomato 原版 ThemePickerListItem + ColorSchemePickerListItem（已持久化到 SQLite）
        item {
            ThemePickerListItem(
                theme = appTheme,
                onThemeChange = onThemeChange,
                items = 6,
                index = 0
            )
        }
        item {
            ColorSchemePickerListItem(
                color = seedColor,
                items = 6,
                index = 1,
                onColorChange = onSeedColorChange
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = blackTheme,
                icon = Res.drawable.contrast,
                title = s.amoledTitle,
                description = s.amoledDesc,
                index = 2,
                count = 6,
                onCheckedChange = onBlackThemeChange
            )
        }
        item {
            SegmentedListItem(
                onClick = onOpenDockCustomize,
                leadingContent = { Icon(painterResource(Res.drawable.menu), contentDescription = null) },
                content = { Text("自定义 Dock 导航栏") },
                supportingContent = {
                    Text("${settings.dockStyle.displayName} · ${settings.dockLabelMode.displayName} · 手机/平板/桌面三档自适应")
                },
                trailingContent = { Text("配置 >", color = colorScheme.primary, style = typography.labelMedium) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(3, 6)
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
                shapes = segmentedListItemShapes(4, 6)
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
                shapes = segmentedListItemShapes(5, 6)
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
        item {
            Text(
                "插画卡片显示自定义",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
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
            SliderListItem(
                value = settings.cardCornerRadiusDp.toFloat(),
                valueRange = 8f..28f,
                enabled = true,
                label = "卡片圆角大小",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.palette), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cardCornerRadiusDp = it.roundToInt())) }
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
                title = "显示收藏数量 (♥)",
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
                title = "显示快捷下载按钮",
                description = "在卡片右下角提供一键下载原图按钮",
                index = 7,
                count = 8,
                onCheckedChange = { onUpdateSettings(settings.copy(cardShowQuickDownload = it)) }
            )
        }
    }
}

/**
 * 独立备份与恢复界面（复用 Tomato `BackupRestoreScreen` 的 SegmentedListItem 分组结构）：
 * 支持原生文件对话框保存/恢复本地 JSON 备份，同时保留 Android Shaft JSON 剪贴板互导。
 */
@Composable
private fun BackupRestoreDetailPane(
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean
) {
    val s = LocalPtiloStrings.current
    var jsonText by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    DetailPaneScaffold(title = s.catBackupTitle, subtitle = s.backupPaneSub, bottomPadding = bottomPadding, onBack = onBack) {
        item {
            SegmentedListItem(
                onClick = {
                    val dialog = FileDialog(null as Frame?, s.exportFileTitle, FileDialog.SAVE).apply {
                        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                        file = "ptilo-backup-$stamp.json"
                        isVisible = true
                    }
                    if (dialog.directory != null && dialog.file != null) {
                        val target = File(dialog.directory, dialog.file)
                        runCatching {
                            val payload = onExportJson()
                            target.writeText(payload)
                            jsonText = payload
                            statusMessage = "${s.backupFileSaved}${target.absolutePath}"
                        }.onFailure { err ->
                            statusMessage = "${s.restoreFailed}${err.message}"
                        }
                    }
                },
                leadingContent = { Icon(painterResource(Res.drawable.backup), contentDescription = null) },
                content = { Text(s.exportFileTitle) },
                supportingContent = { Text(s.exportFileDesc) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 2)
            )
        }
        item {
            SegmentedListItem(
                onClick = {
                    val dialog = FileDialog(null as Frame?, s.importFileTitle, FileDialog.LOAD).apply {
                        isVisible = true
                    }
                    if (dialog.directory != null && dialog.file != null) {
                        val source = File(dialog.directory, dialog.file)
                        runCatching {
                            val raw = source.readText()
                            jsonText = raw
                            statusMessage = if (onImportJson(raw)) s.restoreFileSuccess else "${s.restoreFailed}JSON"
                        }.onFailure { err ->
                            statusMessage = "${s.restoreFailed}${err.message}"
                        }
                    }
                },
                leadingContent = { Icon(painterResource(Res.drawable.restore), contentDescription = null) },
                content = { Text(s.importFileTitle) },
                supportingContent = { Text(s.importFileDesc) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2)
            )
        }

        statusMessage?.let { msg ->
            item { Spacer(Modifier.height(10.dp)) }
            item {
                Surface(shape = shapes.large, color = colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = msg,
                        style = typography.bodyMedium,
                        color = colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }

        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 2),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(s.shaftJsonTitle, style = typography.titleSmall)
                        Text(s.shaftJsonHint, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = jsonText,
                            onValueChange = { jsonText = it },
                            label = { Text("Shaft / Ptilo JSON") },
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth().height(170.dp)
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
                        Button(
                            onClick = {
                                if (jsonText.isNotBlank()) {
                                    statusMessage = if (onImportJson(jsonText)) s.restoreFileSuccess else "${s.restoreFailed}JSON"
                                }
                            },
                            shape = CircleShape
                        ) { Text(s.importJsonBtn) }
                        FilledTonalButton(
                            onClick = { jsonText = onExportJson() },
                            shape = CircleShape
                        ) { Text(s.exportJsonBtn) }
                    }
                }
            )
        }
    }
}

@Composable
private fun DownloadSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val s = LocalPtiloStrings.current
    DetailPaneScaffold(title = s.catDownloadTitle, subtitle = s.downloadPaneSub, bottomPadding = bottomPadding, onBack = onBack) {
        item {
            SliderListItem(
                value = settings.downloadConcurrentTasks.toFloat(),
                valueRange = 1f..8f,
                enabled = true,
                label = s.concurrentTasksLabel,
                trailingLabel = { "${it.roundToInt()} ${s.threadsUnit}" },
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
                            label = { Text(s.downloadDirLabel) },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.fileNameTemplate,
                            onValueChange = { onUpdateSettings(settings.copy(fileNameTemplate = it)) },
                            label = { Text(s.fileTemplateLabel) },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            )
        }
    }
}

/**
 * 独立关于界面（仿 Tomato `AboutScreen.kt` Expressive 风格 + i18n）：
 * - 顶部大号 `PtiloExpressiveLogo`（12 瓣波浪徽章 + 羽毛笔尖 + 星芒）
 * - 上游 `nsh07/Tomato` 与 `CeuiLiSA/Pixiv-Shaft` 跳转卡片
 * - 复用 Tomato 原版 `LicenseBottomSheet` 展示完整 GPLv3 协议
 */
@Composable
private fun AboutPtiloDetailPane(
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null
) {
    val s = LocalPtiloStrings.current
    val uriHandler = LocalUriHandler.current
    var showLicense by remember { mutableStateOf(false) }

    DetailPaneScaffold(title = s.catAboutTitle, subtitle = s.aboutPaneSub, bottomPadding = bottomPadding, onBack = onBack) {
        item {
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surfaceBright,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    PtiloExpressiveLogo(size = 76.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ptilo",
                            style = typography.headlineMediumEmphasized,
                            color = colorScheme.primary
                        )
                        Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                            Text(
                                text = s.versionLabel,
                                style = typography.labelMedium,
                                color = colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = s.aboutTagline,
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            SegmentedListItem(
                onClick = { uriHandler.openUri("https://github.com/nsh07/Tomato") },
                leadingContent = { Icon(painterResource(Res.drawable.github), contentDescription = null) },
                content = { Text(s.upstreamTomatoTitle) },
                supportingContent = { Text(s.upstreamTomatoDesc) },
                trailingContent = { Text(s.openRepoBtn, style = typography.labelMedium, color = colorScheme.primary) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 4)
            )
        }
        item {
            SegmentedListItem(
                onClick = { uriHandler.openUri("https://github.com/CeuiLiSA/Pixiv-Shaft") },
                leadingContent = { Icon(painterResource(Res.drawable.github), contentDescription = null) },
                content = { Text(s.upstreamShaftTitle) },
                supportingContent = { Text(s.upstreamShaftDesc) },
                trailingContent = { Text(s.openRepoBtn, style = typography.labelMedium, color = colorScheme.primary) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 4)
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.info), contentDescription = null) },
                content = { Text(s.cliIntegrationTitle) },
                supportingContent = { Text(s.cliIntegrationDesc) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(2, 4)
            )
        }
        item {
            SegmentedListItem(
                onClick = { showLicense = true },
                leadingContent = { Icon(painterResource(Res.drawable.gavel), contentDescription = null) },
                content = { Text(s.licenseTitle) },
                supportingContent = { Text(s.licenseDesc) },
                trailingContent = { Text(s.viewLicenseBtn, style = typography.labelMedium, color = colorScheme.primary) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(3, 4)
            )
        }
    }

    if (showLicense) {
        LicenseBottomSheet(setShowSheet = { showLicense = it })
    }
}
