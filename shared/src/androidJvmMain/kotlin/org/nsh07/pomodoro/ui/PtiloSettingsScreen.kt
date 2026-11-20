package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.palette

private enum class PtiloSettingSection(
    val icon: DrawableResource
) {
    NETWORK(Res.drawable.globe),
    APPEARANCE(Res.drawable.palette),
    MUTE(Res.drawable.gavel),
    BACKUP(Res.drawable.backup),
    DOWNLOAD(Res.drawable.folder),
    ABOUT(Res.drawable.info);

    fun title(s: PtiloStrings): String = when (this) {
        NETWORK -> s.catNetworkTitle
        APPEARANCE -> s.catAppearanceTitle
        MUTE -> s.catMuteTitle
        BACKUP -> s.catBackupTitle
        DOWNLOAD -> s.catDownloadTitle
        ABOUT -> s.catAboutTitle
    }

    fun subtitle(s: PtiloStrings): String = when (this) {
        NETWORK -> s.catNetworkSub
        APPEARANCE -> s.catAppearanceSub
        MUTE -> s.catMuteSub
        BACKUP -> s.catBackupSub
        DOWNLOAD -> s.catDownloadSub
        ABOUT -> s.catAboutSub
    }
}

/**
 * 原汁原味复用 Tomato 的设置页组件与动效体系：
 * - 左栏：Tomato `TopAppBar` + `SegmentedListItem`（6 大独立模块：网络与直连 / 外观与布局 / 屏蔽管理 / 备份与恢复 / 下载配置 / 关于 Ptilo）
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
    onOpenCardCustomize: () -> Unit = {},
    onRunDiagnostics: () -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean
) {
    val strings = LocalPtiloStrings.current
    val isCompact = windowTier == PtiloWindowTier.PHONE
    val isTablet = windowTier == PtiloWindowTier.TABLET
    val orderedSections = remember(settings.tabOrders) {
        resolveTabOrder(settings, PtiloTabGroups.SETTINGS_SECTION)
            .mapNotNull { key -> PtiloSettingSection.entries.find { it.name == key } }
    }
    var selectedSection by remember { mutableStateOf(orderedSections.firstOrNull() ?: PtiloSettingSection.NETWORK) }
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
                            )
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
                itemsIndexed(orderedSections) { index, section ->
                    SegmentedListItem(
                        leadingContent = { Icon(painterResource(section.icon), contentDescription = null) },
                        supportingContent = {
                            Text(section.subtitle(strings), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        shapes = segmentedListItemShapes(index, orderedSections.size),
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
                        onOpenDockCustomize = onOpenDockCustomize,
                        onOpenCardCustomize = onOpenCardCustomize
                    )

                    PtiloSettingSection.MUTE -> MuteSettingsDetailPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack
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
