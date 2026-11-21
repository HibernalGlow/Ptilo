package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.components.ColorSchemePickerListItem
import org.nsh07.pomodoro.ui.settingsScreen.components.ThemePickerListItem
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ThemePaletteStyle
import org.ptilo.core.domain.ThemePreset
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.view_day
import java.util.UUID

internal val BUILT_IN_THEME_PRESETS: List<ThemePreset> = listOf(
    ThemePreset(
        id = "preset_lavender",
        name = "薰衣草紫",
        appTheme = "auto",
        seedColorArgb = 0xFF6B5CE7L,
        blackTheme = false,
        paletteStyle = ThemePaletteStyle.TONAL_SPOT,
        contrastLevel = 0.0f,
        isBuiltIn = true
    ),
    ThemePreset(
        id = "preset_sakura",
        name = "樱花粉",
        appTheme = "light",
        seedColorArgb = 0xFFE86C9AL,
        blackTheme = false,
        paletteStyle = ThemePaletteStyle.EXPRESSIVE,
        contrastLevel = 0.0f,
        isBuiltIn = true
    ),
    ThemePreset(
        id = "preset_matcha",
        name = "抹茶青",
        appTheme = "auto",
        seedColorArgb = 0xFF4F8A5BL,
        blackTheme = false,
        paletteStyle = ThemePaletteStyle.VIBRANT,
        contrastLevel = 0.0f,
        isBuiltIn = true
    ),
    ThemePreset(
        id = "preset_sky",
        name = "晴空蓝",
        appTheme = "auto",
        seedColorArgb = 0xFF2B7DE9L,
        blackTheme = false,
        paletteStyle = ThemePaletteStyle.FIDELITY,
        contrastLevel = 0.0f,
        isBuiltIn = true
    ),
    ThemePreset(
        id = "preset_amber",
        name = "琥珀暖金",
        appTheme = "auto",
        seedColorArgb = 0xFFD9822BL,
        blackTheme = false,
        paletteStyle = ThemePaletteStyle.EXPRESSIVE,
        contrastLevel = 0.0f,
        isBuiltIn = true
    ),
    ThemePreset(
        id = "preset_amoled",
        name = "午夜纯黑",
        appTheme = "dark",
        seedColorArgb = 0xFF8B7CF6L,
        blackTheme = true,
        paletteStyle = ThemePaletteStyle.VIBRANT,
        contrastLevel = 0.5f,
        isBuiltIn = true
    ),
    ThemePreset(
        id = "preset_monochrome",
        name = "极简石墨",
        appTheme = "auto",
        seedColorArgb = 0xFF606875L,
        blackTheme = false,
        paletteStyle = ThemePaletteStyle.MONOCHROME,
        contrastLevel = 0.5f,
        isBuiltIn = true
    )
)

/**
 * 独立「主题」设置页（从「外观与布局」彻底分离，参考 Tomato 与 Rhythm 设计）：
 * - 实时互动主题预览卡片（色彩角色、按钮、标签、画框样张实时联动）
 * - 内置与自定义主题预设（一键切换、保存当前主题为新预设、覆盖修改已有预设、重命名与删除）
 * - 明暗模式、AMOLED 纯黑、种子色、HEX 自定义、MaterialKolor 色彩风格与对比度
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ThemeSettingsDetailPane(
    settings: PtiloSettings,
    appTheme: String,
    seedColor: Color,
    blackTheme: Boolean,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onThemeChange: (String) -> Unit,
    onSeedColorChange: (Color) -> Unit,
    onBlackThemeChange: (Boolean) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val s = LocalPtiloStrings.current
    val allPresets = remember(settings.themePresets) { BUILT_IN_THEME_PRESETS + settings.themePresets }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<ThemePreset?>(null) }

    fun applyPreset(preset: ThemePreset) {
        onThemeChange(preset.appTheme)
        onSeedColorChange(Color(preset.seedColorArgb))
        onBlackThemeChange(preset.blackTheme)
        onUpdateSettings(
            settings.copy(
                appearance = settings.appearance.copy(
                    appTheme = preset.appTheme,
                    seedColorArgb = preset.seedColorArgb,
                    blackTheme = preset.blackTheme,
                    themePaletteStyle = preset.paletteStyle,
                    themeContrastLevel = preset.contrastLevel,
                    activeThemePresetId = preset.id,
                ),
            )
        )
    }

    val jumpSections = remember {
        listOf(
            SettingJumpSection("实时主题预览", 0, Res.drawable.view_day),
            SettingJumpSection("主题预设管理", 2, Res.drawable.palette),
            SettingJumpSection("明暗与基础色", 5, Res.drawable.contrast),
            SettingJumpSection("高级配色引擎", 9, Res.drawable.palette)
        )
    }

    DetailPaneScaffold(
        title = s.catThemeTitle,
        subtitle = "实时预览、主题预设切换与修改、动态配色引擎",
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        // 0: 实时主题预览卡片
        item {
            ThemeLivePreviewCard(
                appTheme = appTheme,
                blackTheme = blackTheme,
                paletteStyle = settings.themePaletteStyle,
                contrastLevel = settings.themeContrastLevel
            )
        }
        item { Spacer(Modifier.height(14.dp)) }

        // 2: 主题预设切换与修改
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("主题预设（切换 / 修改）", style = typography.titleMediumEmphasized, color = colorScheme.primary)
                FilledTonalButton(
                    onClick = {
                        editingPreset = null
                        showSavePresetDialog = true
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(painterResource(Res.drawable.add), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("保存当前为预设", style = typography.labelMedium)
                }
            }
        }
        item {
            Surface(
                shape = shapes.extraLarge,
                color = colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        allPresets.forEach { preset ->
                            val isActive = settings.activeThemePresetId == preset.id
                            val swatch = Color(preset.seedColorArgb)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isActive) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                                border = if (isActive) BorderStroke(1.5.dp, colorScheme.primary) else null,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { applyPreset(preset) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                    ) {
                                        if (isActive) {
                                            Icon(
                                                painterResource(Res.drawable.check),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = preset.name,
                                            style = typography.labelLarge,
                                            color = if (isActive) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = buildString {
                                                append(preset.paletteStyle.displayName)
                                                if (preset.blackTheme) append(" · OLED")
                                            },
                                            style = typography.labelSmall,
                                            color = if (isActive) colorScheme.onPrimaryContainer.copy(alpha = 0.78f) else colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    if (!preset.isBuiltIn) {
                                        Text(
                                            text = "改",
                                            style = typography.labelSmall,
                                            color = colorScheme.primary,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable {
                                                    editingPreset = preset
                                                    showSavePresetDialog = true
                                                }
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                        Icon(
                                            painterResource(Res.drawable.clear),
                                            contentDescription = "删除预设",
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable {
                                                    val next = settings.themePresets.filterNot { it.id == preset.id }
                                                    onUpdateSettings(settings.copy(appearance = settings.appearance.copy(themePresets = next)))
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 若当前选中了自定义预设，提供一键「用当前配色覆盖更新该预设」
                    val currentCustom = settings.themePresets.find { it.id == settings.activeThemePresetId }
                    if (currentCustom != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    val updatedList = settings.themePresets.map { p ->
                                        if (p.id == currentCustom.id) {
                                            p.copy(
                                                appTheme = appTheme,
                                                seedColorArgb = seedColor.toArgb().toLong() and 0xFFFFFFFFL,
                                                blackTheme = blackTheme,
                                                paletteStyle = settings.themePaletteStyle,
                                                contrastLevel = settings.themeContrastLevel
                                            )
                                        } else p
                                    }
                                    onUpdateSettings(settings.copy(appearance = settings.appearance.copy(themePresets = updatedList)))
                                }
                            ) {
                                Text("用当前参数覆盖「${currentCustom.name}」")
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }

        // 5: 明暗模式、预设种子色、AMOLED 纯黑
        item {
            Text("明暗与基础色彩", style = typography.titleMediumEmphasized, color = colorScheme.primary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
        }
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
                title = s.amoledTitle,
                description = s.amoledDesc,
                index = 2,
                count = 3,
                onCheckedChange = onBlackThemeChange
            )
        }

        // 9+: Tomato 高级主题定制（HEX + PaletteStyle + Contrast）
        tomatoAdvancedThemeSection(
            settings = settings,
            seedColor = seedColor,
            onSeedColorChange = onSeedColorChange,
            onUpdateSettings = onUpdateSettings
        )
    }

    if (showSavePresetDialog) {
        val target = editingPreset
        var nameInput by remember(target) { mutableStateOf(target?.name ?: "自定义主题 ${settings.themePresets.size + 1}") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            shape = shapes.extraLargeIncreased,
            title = { Text(if (target == null) "保存为新主题预设" else "修改主题预设", style = typography.titleLargeEmphasized) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("预设名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "将保存当前明暗模式、种子色、AMOLED、色彩风格与对比度。",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = nameInput.trim().ifBlank { "我的主题" }
                        val argb = seedColor.toArgb().toLong() and 0xFFFFFFFFL
                        val nextList = if (target == null) {
                            val created = ThemePreset(
                                id = "custom_${UUID.randomUUID().toString().take(8)}",
                                name = finalName,
                                appTheme = appTheme,
                                seedColorArgb = argb,
                                blackTheme = blackTheme,
                                paletteStyle = settings.themePaletteStyle,
                                contrastLevel = settings.themeContrastLevel,
                                isBuiltIn = false
                            )
                            onUpdateSettings(settings.copy(
                                appearance = settings.appearance.copy(
                                    themePresets = settings.themePresets + created,
                                    activeThemePresetId = created.id,
                                ),
                            ))
                            showSavePresetDialog = false
                            return@Button
                        } else {
                            settings.themePresets.map { p ->
                                if (p.id == target.id) {
                                    p.copy(
                                        name = finalName,
                                        appTheme = appTheme,
                                        seedColorArgb = argb,
                                        blackTheme = blackTheme,
                                        paletteStyle = settings.themePaletteStyle,
                                        contrastLevel = settings.themeContrastLevel
                                    )
                                } else p
                            }
                        }
                        onUpdateSettings(settings.copy(appearance = settings.appearance.copy(themePresets = nextList)))
                        showSavePresetDialog = false
                    },
                    shape = CircleShape
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun ThemeLivePreviewCard(
    appTheme: String,
    blackTheme: Boolean,
    paletteStyle: ThemePaletteStyle,
    contrastLevel: Float
) {
    Surface(
        shape = shapes.extraLargeIncreased,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PtiloExpressiveLogo(size = 24.dp)
                    Text("实时主题预览", style = typography.titleMediumEmphasized, color = colorScheme.primary)
                }
                Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                    Text(
                        text = buildString {
                            append(paletteStyle.displayName)
                            if (blackTheme) append(" · AMOLED")
                            if (contrastLevel >= 0.4f) append(" · 高对比")
                        },
                        style = typography.labelSmall,
                        color = colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // 模拟卡片 + 调色板角色色块
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.primaryContainer,
                    modifier = Modifier.weight(1.2f).height(86.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Primary Container", style = typography.labelMedium, color = colorScheme.onPrimaryContainer)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(shape = CircleShape, color = colorScheme.primary) {
                                Text("推荐", style = typography.labelSmall, color = colorScheme.onPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                            }
                            Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
                                Text("收藏", style = typography.labelSmall, color = colorScheme.onTertiaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(0.8f).height(86.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Secondary", style = typography.labelSmall, color = colorScheme.onSecondaryContainer)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Tertiary", style = typography.labelSmall, color = colorScheme.onTertiaryContainer)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = {}, shape = CircleShape, modifier = Modifier.height(34.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)) {
                    Text("主按钮", style = typography.labelMedium)
                }
                FilledTonalButton(onClick = {}, shape = CircleShape, modifier = Modifier.height(34.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)) {
                    Text("次级按钮", style = typography.labelMedium)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = when (appTheme) {
                        "dark" -> "深色模式"
                        "light" -> "浅色模式"
                        else -> "跟随系统"
                    },
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
