package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetAccentRole
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetCardShell
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetScope
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ThemePreset
import org.ptilo.core.domain.withDockProfile
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.palette

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MeCardStyleWidget(
    scope: PtiloWidgetScope,
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenCardCustomize: () -> Unit
) {
    val currentAspect = settings.cardAspectMode
    val currentInfo = settings.cardInfoStyle

    fun cycleAspect() {
        val entries = CardAspectMode.entries
        val next = entries[(entries.indexOf(currentAspect) + 1) % entries.size]
        onUpdateSettings(settings.copy(cards = settings.cards.copy(cardAspectMode = next)))
    }

    PtiloWidgetCardShell(
        scope = scope,
        icon = Res.drawable.grid_view,
        title = "插画卡片",
        subtitle = if (!scope.isCompact) "${currentAspect.displayName} · ${currentInfo.displayName}" else null,
        badgeText = if (scope.isWide) currentInfo.shortLabel() else null,
        accentRole = PtiloWidgetAccentRole.SECONDARY,
        index = 2,
        onCardClick = if (scope.isCompact) ::cycleAspect else null,
        onOpenFullView = if (!scope.isCompact) onOpenCardCustomize else null
    ) {
        when {
            scope.isCompact -> {
                Spacer(Modifier.weight(1f))
                Text(currentAspect.shortLabel(), style = typography.titleSmallEmphasized, color = colorScheme.secondary, maxLines = 1)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MeTinyBadge(currentInfo.shortLabel(), colorScheme.secondaryContainer, colorScheme.onSecondaryContainer, Modifier.weight(1f))
                    MeTinyBadge(if (settings.cardShowQuickDownload) "快下开" else "快下关", colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant, Modifier.weight(1f))
                }
            }

            scope.isWide -> {
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardAspectMode.entries.forEach { mode ->
                        MeSelectablePill(mode.shortLabel(), currentAspect == mode, {
                            onUpdateSettings(settings.copy(cards = settings.cards.copy(cardAspectMode = mode)))
                        }, Modifier.weight(1f))
                    }
                }
            }

            scope.isExpanded -> {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    MeMiniCardLivePreview(currentAspect, currentInfo, settings.cardShowTitle, settings.cardShowQuickDownload, Modifier.weight(0.36f).fillMaxHeight())
                    Column(Modifier.weight(0.64f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("卡片比例", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CardAspectMode.entries.forEach { mode ->
                                    MeSelectablePill(mode.shortLabel(), currentAspect == mode, {
                                        onUpdateSettings(settings.copy(cards = settings.cards.copy(cardAspectMode = mode)))
                                    }, Modifier.weight(1f))
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("信息呈现方式", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CardInfoStyle.entries.forEach { style ->
                                    MeSelectablePill(style.shortLabel(), currentInfo == style, {
                                        onUpdateSettings(settings.copy(cards = settings.cards.copy(cardInfoStyle = style)))
                                    }, Modifier.weight(1f))
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeTonalToggleCard("显示标题", null, settings.cardShowTitle, { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowTitle = it))) }, Modifier.weight(1f))
                            MeTonalToggleCard("显示作者", null, settings.cardShowAuthor, { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowAuthor = it))) }, Modifier.weight(1f))
                            MeTonalToggleCard("快捷下载", null, settings.cardShowQuickDownload, { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowQuickDownload = it))) }, Modifier.weight(1f))
                        }
                    }
                }
            }

            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardAspectMode.entries.forEach { mode ->
                        MeSelectablePill(mode.shortLabel(), currentAspect == mode, {
                            onUpdateSettings(settings.copy(cards = settings.cards.copy(cardAspectMode = mode)))
                        }, Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardInfoStyle.entries.forEach { style ->
                        MeSelectablePill(style.shortLabel(), currentInfo == style, {
                            onUpdateSettings(settings.copy(cards = settings.cards.copy(cardInfoStyle = style)))
                        }, Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeTonalToggleCard("显示标题", null, settings.cardShowTitle, { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowTitle = it))) }, Modifier.weight(1f))
                    MeTonalToggleCard("快捷下载", null, settings.cardShowQuickDownload, { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowQuickDownload = it))) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MeMiniCardLivePreview(
    aspectMode: CardAspectMode,
    infoStyle: CardInfoStyle,
    showTitle: Boolean,
    showQuickDownload: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(shape = RoundedCornerShape(16.dp), color = colorScheme.surfaceContainerHigh, modifier = modifier) {
        Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
            val ratio = when (aspectMode) {
                CardAspectMode.SQUARE -> 1f
                CardAspectMode.PORTRAIT -> 0.76f
                CardAspectMode.LANDSCAPE -> 1.32f
                CardAspectMode.MASONRY -> 0.85f
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colorScheme.primaryContainer.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxHeight().aspectRatio(ratio, matchHeightConstraintsFirst = true)
            ) {
                Column(Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Brush.linearGradient(listOf(colorScheme.primaryContainer, colorScheme.tertiaryContainer)))
                    ) {
                        if (showQuickDownload) {
                            Surface(shape = CircleShape, color = colorScheme.surface.copy(alpha = 0.85f), modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(12.dp))
                                }
                            }
                        }
                        if (infoStyle == CardInfoStyle.OVERLAY && showTitle) {
                            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                                Text("样张标题", style = typography.labelSmall, color = Color.White, maxLines = 1)
                            }
                        }
                    }
                    if (infoStyle == CardInfoStyle.BELOW && showTitle) {
                        Box(Modifier.fillMaxWidth().background(colorScheme.surfaceContainerLow).padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Text("样张标题", style = typography.labelSmall, color = colorScheme.onSurface, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MeAppearanceWidget(
    scope: PtiloWidgetScope,
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenSettings: () -> Unit
) {
    val themeMode = settings.appTheme
    val presets = BUILT_IN_THEME_PRESETS.take(6)

    fun setThemeMode(mode: String) {
        onUpdateSettings(settings.copy(appearance = settings.appearance.copy(appTheme = mode)))
    }

    fun applyPreset(preset: ThemePreset) {
        onUpdateSettings(
            settings.copy(
                appearance = settings.appearance.copy(
                    appTheme = preset.appTheme,
                    seedColorArgb = preset.seedColorArgb,
                    blackTheme = preset.blackTheme,
                    themePaletteStyle = preset.paletteStyle,
                    themeContrastLevel = preset.contrastLevel,
                    activeThemePresetId = preset.id
                )
            )
        )
    }

    fun cycleThemeMode() {
        val next = when (themeMode) {
            "auto" -> "light"
            "light" -> "dark"
            else -> "auto"
        }
        setThemeMode(next)
    }

    PtiloWidgetCardShell(
        scope = scope,
        icon = Res.drawable.palette,
        title = "外观与主题",
        subtitle = if (!scope.isCompact) "${themeModeLabel(themeMode)} · ${settings.themePaletteStyle.displayName}" else null,
        accentRole = PtiloWidgetAccentRole.PRIMARY,
        index = 3,
        onCardClick = if (scope.isCompact) ::cycleThemeMode else null,
        onOpenFullView = if (!scope.isCompact) onOpenSettings else null
    ) {
        when {
            scope.isCompact -> {
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(Color(settings.seedColorArgb)))
                    Text(themeModeLabel(themeMode), style = typography.titleSmallEmphasized, color = colorScheme.primary, maxLines = 1)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MeTinyBadge(if (settings.blackTheme) "OLED" else "标准暗", colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant, Modifier.weight(1f))
                    MeTinyBadge(if (settings.shapeMorphEnabled) "形变开" else "形变关", colorScheme.primaryContainer, colorScheme.onPrimaryContainer, Modifier.weight(1f))
                }
            }

            scope.isWide -> {
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("auto" to "自动", "light" to "浅", "dark" to "深").forEach { (mode, label) ->
                            MeSelectablePill(label, themeMode == mode, { setThemeMode(mode) }, Modifier.weight(1f))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.take(5).forEach { preset ->
                            val active = settings.activeThemePresetId == preset.id || settings.seedColorArgb == preset.seedColorArgb
                            Surface(
                                shape = CircleShape,
                                color = Color(preset.seedColorArgb),
                                border = if (active) BorderStroke(2.dp, colorScheme.onSurface) else null,
                                modifier = Modifier.size(22.dp).clip(CircleShape).clickable { if (!scope.isEditing) applyPreset(preset) }
                            ) {}
                        }
                    }
                }
            }

            scope.isExpanded -> {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(0.42f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(shape = RoundedCornerShape(14.dp), color = colorScheme.primaryContainer, modifier = Modifier.weight(1.2f).fillMaxHeight()) {
                                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                    Text("Primary", style = typography.labelMedium, color = colorScheme.onPrimaryContainer)
                                    MeTinyBadge("M3E 动态色", colorScheme.primary, colorScheme.onPrimary)
                                }
                            }
                            Column(Modifier.weight(0.8f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(shape = RoundedCornerShape(12.dp), color = colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().weight(1f)) {
                                    Box(contentAlignment = Alignment.Center) { Text("Secondary", style = typography.labelSmall, color = colorScheme.onSecondaryContainer) }
                                }
                                Surface(shape = RoundedCornerShape(12.dp), color = colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth().weight(1f)) {
                                    Box(contentAlignment = Alignment.Center) { Text("Tertiary", style = typography.labelSmall, color = colorScheme.onTertiaryContainer) }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("auto" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (mode, label) ->
                                MeSelectablePill(label, themeMode == mode, { setThemeMode(mode) }, Modifier.weight(1f))
                            }
                        }
                    }
                    Column(Modifier.weight(0.58f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        MeNamedPresetGrid(presets, settings, scope.isEditing, ::applyPreset)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeTonalToggleCard("AMOLED 纯黑", null, settings.blackTheme, { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(blackTheme = it))) }, Modifier.weight(1f))
                            MeTonalToggleCard("M3E 形状变形", null, settings.shapeMorphEnabled, { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(shapeMorphEnabled = it))) }, Modifier.weight(1f))
                        }
                    }
                }
            }

            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("auto" to "自动", "light" to "浅色", "dark" to "深色").forEach { (mode, label) ->
                        MeSelectablePill(label, themeMode == mode, { setThemeMode(mode) }, Modifier.weight(1f))
                    }
                }
                MeNamedPresetGrid(presets, settings, scope.isEditing, ::applyPreset)
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeTonalToggleCard("AMOLED 纯黑", null, settings.blackTheme, { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(blackTheme = it))) }, Modifier.weight(1f))
                    MeTonalToggleCard("M3E 形变", null, settings.shapeMorphEnabled, { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(shapeMorphEnabled = it))) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MeNamedPresetGrid(
    presets: List<ThemePreset>,
    settings: PtiloSettings,
    isEditing: Boolean,
    onSelect: (ThemePreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        presets.chunked(3).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowItems.forEach { preset ->
                    val active = settings.activeThemePresetId == preset.id || settings.seedColorArgb == preset.seedColorArgb
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                        border = if (active) BorderStroke(1.dp, colorScheme.primary) else null,
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { if (!isEditing) onSelect(preset) }
                    ) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(16.dp).clip(CircleShape).background(Color(preset.seedColorArgb))) {
                                if (active) Icon(painterResource(Res.drawable.check), contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
                            }
                            Text(preset.name, style = typography.labelSmall, color = if (active) colorScheme.onPrimaryContainer else colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MeDockNavWidget(
    scope: PtiloWidgetScope,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenDockCustomize: () -> Unit
) {
    val profile = settings.activeDockProfile
    val currentStyle = profile.styleAt(windowTier)

    fun setDockStyle(style: DockStyle) {
        val nextProfile = profile.copy(style = style)
        onUpdateSettings(
            settings
                .withDockProfile(ptiloDockPlatform, nextProfile)
                .copy(navigation = settings.navigation.copy(dockStyle = style, useSidebarNavigation = style == DockStyle.SIDE_RAIL))
        )
    }

    fun setLabelMode(mode: DockLabelMode) {
        val nextProfile = profile.copy(labelMode = mode)
        onUpdateSettings(
            settings
                .withDockProfile(ptiloDockPlatform, nextProfile)
                .copy(navigation = settings.navigation.copy(dockLabelMode = mode))
        )
    }

    PtiloWidgetCardShell(
        scope = scope,
        icon = Res.drawable.menu,
        title = "Dock 与导航",
        subtitle = if (!scope.isCompact) "${ptiloDockPlatform.label} · ${currentStyle.displayName}" else null,
        badgeText = if (scope.isWide) profile.labelMode.shortLabel() else null,
        accentRole = PtiloWidgetAccentRole.TERTIARY,
        index = 4,
        onCardClick = if (scope.isCompact) {
            {
                val entries = DockStyle.entries
                setDockStyle(entries[(entries.indexOf(currentStyle) + 1) % entries.size])
            }
        } else null,
        onOpenFullView = if (!scope.isCompact) onOpenDockCustomize else null
    ) {
        when {
            scope.isCompact -> {
                Spacer(Modifier.weight(1f))
                Text(currentStyle.shortLabel(), style = typography.titleSmallEmphasized, color = colorScheme.tertiary, maxLines = 1)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MeTinyBadge(ptiloDockPlatform.label, colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant, Modifier.weight(1f))
                    MeTinyBadge(profile.labelMode.shortLabel(), colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer, Modifier.weight(1f))
                }
            }

            scope.isWide -> {
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DockStyle.entries.forEach { style ->
                        MeSelectablePill(style.shortLabel(), currentStyle == style, { setDockStyle(style) }, Modifier.weight(1f))
                    }
                }
            }

            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DockStyle.entries.forEach { style ->
                        MeSelectablePill(style.shortLabel(), currentStyle == style, { setDockStyle(style) }, Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DockLabelMode.entries.forEach { mode ->
                        MeSelectablePill(mode.shortLabel(), profile.labelMode == mode, { setLabelMode(mode) }, Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeTonalToggleCard("侧栏展开", null, profile.sidebarExpanded, { expanded ->
                        val nextProfile = profile.copy(sidebarExpanded = expanded)
                        onUpdateSettings(settings.withDockProfile(ptiloDockPlatform, nextProfile).copy(navigation = settings.navigation.copy(sidebarExpanded = expanded)))
                    }, Modifier.weight(1f))
                    MeTonalToggleCard("活力配色", null, profile.vibrant, { vibrant ->
                        val nextProfile = profile.copy(vibrant = vibrant)
                        onUpdateSettings(settings.withDockProfile(ptiloDockPlatform, nextProfile).copy(navigation = settings.navigation.copy(dockVibrant = vibrant)))
                    }, Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MeSystemQuickWidget(
    scope: PtiloWidgetScope,
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenSettings: () -> Unit
) {
    val quickHosts = listOf(
        ImageHostMode.PIXIV to "原生",
        ImageHostMode.PIXIV_CAT to "cat",
        ImageHostMode.PIXIV_RE to "re",
        ImageHostMode.PIXIV_NL to "nl"
    )

    PtiloWidgetCardShell(
        scope = scope,
        icon = Res.drawable.globe,
        title = "图床与系统",
        subtitle = if (!scope.isCompact) settings.imageHostMode.displayName else null,
        badgeText = if (scope.isWide) (if (settings.directConnect) "直连开" else "直连关") else null,
        accentRole = PtiloWidgetAccentRole.NEUTRAL,
        index = 5,
        onCardClick = if (scope.isCompact) onOpenSettings else null,
        onOpenFullView = if (!scope.isCompact) onOpenSettings else null
    ) {
        when {
            scope.isCompact -> {
                Spacer(Modifier.weight(1f))
                Text(settings.imageHostMode.shortLabel(), style = typography.titleSmallEmphasized, color = colorScheme.onSurface, maxLines = 1)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MeTinyBadge(
                        if (settings.directConnect) "直连开" else "直连关",
                        if (settings.directConnect) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                        if (settings.directConnect) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                        Modifier.weight(1f)
                    )
                    MeTinyBadge("全部设置", colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant, Modifier.weight(1f))
                }
            }

            scope.isWide -> {
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickHosts.forEach { (host, label) ->
                        MeSelectablePill(label, settings.imageHostMode == host, {
                            onUpdateSettings(settings.copy(network = settings.network.copy(imageHostMode = host)))
                        }, Modifier.weight(1f))
                    }
                }
            }

            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickHosts.forEach { (host, label) ->
                        MeSelectablePill(label, settings.imageHostMode == host, {
                            onUpdateSettings(settings.copy(network = settings.network.copy(imageHostMode = host)))
                        }, Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeTonalToggleCard("网络直连加速", null, settings.directConnect, { onUpdateSettings(settings.copy(network = settings.network.copy(directConnect = it))) }, Modifier.weight(1f))
                    MeTonalToggleCard("安全 DNS", null, settings.useSecureDns, { onUpdateSettings(settings.copy(network = settings.network.copy(useSecureDns = it))) }, Modifier.weight(1f))
                }
                Spacer(Modifier.weight(1f))
                FilledTonalButton(onClick = onOpenSettings, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(34.dp)) {
                    Text("打开全部系统设置", style = typography.labelMedium)
                }
            }
        }
    }
}

private fun CardAspectMode.shortLabel(): String = when (this) {
    CardAspectMode.MASONRY -> "瀑布流"
    CardAspectMode.SQUARE -> "1:1"
    CardAspectMode.PORTRAIT -> "3:4"
    CardAspectMode.LANDSCAPE -> "4:3"
}

private fun CardInfoStyle.shortLabel(): String = when (this) {
    CardInfoStyle.BELOW -> "下方栏"
    CardInfoStyle.OVERLAY -> "叠层"
    CardInfoStyle.MINIMAL -> "纯图"
}

private fun DockStyle.shortLabel(): String = when (this) {
    DockStyle.FLOATING_BOTTOM -> "悬浮底栏"
    DockStyle.DOCKED_BOTTOM -> "通栏底栏"
    DockStyle.SIDE_RAIL -> "左侧边栏"
}

private fun DockLabelMode.shortLabel(): String = when (this) {
    DockLabelMode.SELECTED_ONLY -> "仅选中"
    DockLabelMode.ALWAYS -> "始终显示"
    DockLabelMode.ICON_ONLY -> "纯图标"
}

private fun ImageHostMode.shortLabel(): String = when (this) {
    ImageHostMode.PIXIV -> "官方原生"
    ImageHostMode.PIXIV_CAT -> "pixiv.cat"
    ImageHostMode.PIXIV_RE -> "pixiv.re"
    ImageHostMode.PIXIV_NL -> "pixiv.nl"
    ImageHostMode.CUSTOM -> "自定义"
}

private fun themeModeLabel(mode: String): String = when (mode) {
    "dark" -> "深色"
    "light" -> "浅色"
    else -> "跟随系统"
}
