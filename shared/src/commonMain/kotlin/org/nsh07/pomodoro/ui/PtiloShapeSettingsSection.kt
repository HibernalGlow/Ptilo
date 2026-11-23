package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.settingsScreen.components.SliderListItem
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.bottomListItemShape
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.topListItemShape
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ShapeRandomTrigger
import org.ptilo.core.domain.ThemePaletteStyle
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.refresh

/**
 * Tomato 高级主题自定义区（挂载于外观设置页）：
 * - 自定义 HEX 种子色输入（在 Tomato 原版 11 组预设色之外，支持任意自定义色值）
 * - MaterialKolor 8 种色彩风格（TonalSpot / Expressive / Vibrant / Fidelity / FruitSalad / Rainbow / Neutral / Monochrome）
 * - 对比度等级（标准 / 中高 / 高对比度）
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun LazyListScope.tomatoAdvancedThemeSection(
    settings: PtiloSettings,
    seedColor: Color,
    onSeedColorChange: (Color) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    item { Spacer(Modifier.height(16.dp)) }
    item {
        Text(
            "Tomato 高级主题定制",
            style = typography.titleMediumEmphasized,
            color = colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
    }

    // 自定义 HEX 种子色
    item {
        var hexInput by remember(seedColor) {
            val rgb = seedColor.toArgb() and 0x00FFFFFF
            mutableStateOf("#%06X".format(rgb))
        }
        val parsedColor = remember(hexInput) {
            val cleaned = hexInput.trim().removePrefix("#")
            if (cleaned.length == 6) {
                cleaned.toLongOrNull(16)?.let { Color(0xFF000000L or it) }
            } else null
        }

        SegmentedListItem(
            onClick = {},
            leadingContent = {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(rememberRoleMorphShape(ExpressiveShapeRole.FEATURE_BADGE, groupKey = "theme_hex_swatch", index = 0))
                        .background(parsedColor ?: colorScheme.primary)
                )
            },
            content = { Text("自定义主题种子色 (HEX)") },
            supportingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { hexInput = it.take(7) },
                        label = { Text("#RRGGBB") },
                        singleLine = true,
                        shape = shapes.large,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = { parsedColor?.let(onSeedColorChange) },
                        enabled = parsedColor != null,
                        shape = CircleShape
                    ) {
                        Text("应用")
                    }
                }
            },
            colors = listItemColors,
            shapes = segmentedListItemShapes(0, 3)
        )
    }

    // MaterialKolor 色彩生成风格
    item {
        SegmentedListItem(
            onClick = {},
            leadingContent = { Icon(painterResource(Res.drawable.palette), contentDescription = null) },
            content = { Text("动态配色风格 (Palette Style)") },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Text("基于当前种子色切换 Material 3 色彩算法，实时平滑过渡")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(ThemePaletteStyle.entries) { _, style ->
                            FilterChip(
                                selected = settings.themePaletteStyle == style,
                                onClick = { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(themePaletteStyle = style))) },
                                label = { Text(style.displayName) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            },
            colors = listItemColors,
            shapes = segmentedListItemShapes(1, 3)
        )
    }

    // 对比度等级
    item {
        val contrastPresets = listOf(
            0.0f to "标准",
            0.5f to "中高对比",
            1.0f to "高对比度"
        )
        SegmentedListItem(
            onClick = {},
            leadingContent = { Icon(painterResource(Res.drawable.contrast), contentDescription = null) },
            content = { Text("视觉对比度") },
            supportingContent = {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    contrastPresets.forEachIndexed { idx, (value, label) ->
                        val selected = kotlin.math.abs(settings.themeContrastLevel - value) < 0.2f
                        SegmentedButton(
                            selected = selected,
                            onClick = { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(themeContrastLevel = value))) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = contrastPresets.size),
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            },
            colors = listItemColors,
            shapes = segmentedListItemShapes(2, 3)
        )
    }
}

/**
 * Material 3 Expressive 形状系统与随机变形设置区：
 * - 实时变形预览舞台（5 大装饰角色 + 一键摇一摇）
 * - 5 种触发时机（固定 / 启动时随机 / 切换页面时 / 刷新内容时 / 定时轮换）
 * - 定时轮换间隔滑块（10..300s）
 * - 全部 35 种 Tomato 原生 MaterialShapes 画廊选择器
 * - Spring 形状变形开关 + 5 类角色作用域开关（明确保持列表/文本卡片/输入框/工具栏结构稳定）
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun LazyListScope.expressiveShapeSystemSection(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    item { Spacer(Modifier.height(16.dp)) }
    item {
        Text(
            "M3E 形状系统与随机变形",
            style = typography.titleMediumEmphasized,
            color = colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
    }

    // 1. 实时变形预览舞台 + 手动摇一摇
    item {
        val shapeProvider = LocalExpressiveShapeProvider.current
        val rerollInteraction = remember { MutableInteractionSource() }
        val rerollShape = rememberInteractiveRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            interactionSource = rerollInteraction,
            groupKey = "settings_reroll_btn",
            index = 0
        )

        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceBright,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("受约束随机形状实时预览", style = typography.titleSmallEmphasized)
                        Text(
                            "当前触发：${settings.shapeRandomTrigger.displayName} · 第 ${shapeProvider.generation} 组 (${shapeProvider.lastTriggerReason})",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        shape = rerollShape,
                        modifier = Modifier
                            .clip(rerollShape)
                            .clickable(
                                interactionSource = rerollInteraction,
                                indication = ripple()
                            ) {
                                shapeProvider.reroll("手动摇一摇")
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(painterResource(Res.drawable.refresh), contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("换一组", style = typography.labelLarge)
                        }
                    }
                }

                // 5 类装饰角色实时变形展示（带相邻防重复与形状名标签）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val rolePalette = listOf(
                        ExpressiveShapeRole.HERO_DECOR to Pair(colorScheme.primaryContainer, colorScheme.onPrimaryContainer),
                        ExpressiveShapeRole.AVATAR to Pair(colorScheme.secondaryContainer, colorScheme.onSecondaryContainer),
                        ExpressiveShapeRole.EMPTY_STATE to Pair(colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer),
                        ExpressiveShapeRole.FEATURE_BADGE to Pair(colorScheme.primary, colorScheme.onPrimary),
                        ExpressiveShapeRole.MEDIA_ACCENT to Pair(colorScheme.secondary, colorScheme.onSecondary)
                    )
                    rolePalette.forEachIndexed { idx, (role, colors) ->
                        val resolved = shapeProvider.shapeFor(role = role, groupKey = "settings_stage", index = idx)
                        val animatedShape = rememberExpressiveMorphShape(resolved)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.width(86.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(animatedShape)
                                    .background(colors.first)
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = typography.titleSmallEmphasized,
                                    color = colors.second
                                )
                            }
                            Text(
                                text = role.displayName.take(4),
                                style = typography.labelSmall,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = resolved.displayNameZh().substringBefore(" "),
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Text(
                    "设计约束：随机与形变仅作用于装饰性视觉焦点，常规列表、长文本卡片、输入框、导航栏与工具栏保持结构稳定。",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // 2. 触发时机选择器
    val timedActive = settings.shapeRandomTrigger == ShapeRandomTrigger.TIMED
    val mainGroupCount = if (timedActive) 5 else 4

    item {
        SegmentedListItem(
            onClick = {},
            leadingContent = { Icon(painterResource(Res.drawable.bolt), contentDescription = null) },
            content = { Text("随机触发时机") },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Text(settings.shapeRandomTrigger.description)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(ShapeRandomTrigger.entries) { _, trigger ->
                            FilterChip(
                                selected = settings.shapeRandomTrigger == trigger,
                                onClick = { onUpdateSettings(settings.copy(
                                    appearance = settings.appearance.copy(shapeRandomTrigger = trigger),
                                )) },
                                label = { Text(trigger.displayName) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            },
            colors = listItemColors,
            shapes = segmentedListItemShapes(0, mainGroupCount)
        )
    }

    // 3. 定时轮换间隔滑块（仅 TIMED 模式展示）
    if (timedActive) {
        item {
            SliderListItem(
                value = settings.shapeRandomIntervalSeconds.toFloat(),
                valueRange = 10f..300f,
                enabled = true,
                label = "定时随机间隔",
                trailingLabel = { "${it.roundToInt()} 秒" },
                trailingIcon = { Icon(painterResource(Res.drawable.refresh), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = {
                    onUpdateSettings(settings.copy(
                        appearance = settings.appearance.copy(
                            shapeRandomIntervalSeconds = it.roundToInt().coerceIn(10, 300),
                        ),
                    ))
                }
            )
        }
    }

    // 4. 形状变形开关（Spring Polygon Morphing）+ 减弱动态效果
    item {
        ExpressiveSwitchItem(
            checked = settings.shapeMorphEnabled,
            icon = Res.drawable.palette,
            title = "启用几何形状变形 (Shape Morphing)",
            description = "状态切换（悬停/按下）与形状轮换时使用 M3E Spring 曲线平滑形变",
            index = if (timedActive) 2 else 1,
            count = mainGroupCount,
            onCheckedChange = { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(shapeMorphEnabled = it))) }
        )
    }
    item {
        ExpressiveSwitchItem(
            checked = settings.reducedMotion,
            icon = Res.drawable.bolt,
            title = "减弱动态效果 (Reduced Motion)",
            description = "关闭弹性按压缩放、交错入场与形状形变，将全局动效降级为瞬时切换",
            index = if (timedActive) 3 else 2,
            count = mainGroupCount,
            onCheckedChange = { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(reducedMotion = it))) }
        )
    }

    // 5. Tomato 35 种原生形状画廊（用于设置固定 Hero 基准形状）
    item {
        val currentFixed = TopicShape.entries.find { it.name == settings.shapeFixedHeroPreset }
            ?: TopicShape.COOKIE_12_SIDED
        SegmentedListItem(
            onClick = {},
            leadingContent = {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(rememberExpressiveMorphShape(currentFixed))
                        .background(colorScheme.primary)
                )
            },
            content = { Text("Tomato 35 种原生形状库（基准 Hero 形状）") },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Text("当前基准：${currentFixed.displayNameZh()}（固定模式或关闭 Hero 随机时使用）")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(TopicShape.entries) { _, shapeItem ->
                            val selected = shapeItem == currentFixed
                            val shapeGeometry = shapeItem.toShape()
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(shapes.medium)
                                    .clickable {
                                        onUpdateSettings(settings.copy(
                                            appearance = settings.appearance.copy(
                                                shapeFixedHeroPreset = shapeItem.name,
                                            ),
                                        ))
                                    }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(shapeGeometry)
                                        .background(
                                            if (selected) colorScheme.primary else colorScheme.surfaceContainerHighest
                                        )
                                ) {
                                    if (selected) {
                                        Icon(
                                            painterResource(Res.drawable.check),
                                            contentDescription = null,
                                            tint = colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = shapeItem.displayNameZh().substringBefore(" "),
                                    style = typography.labelSmall,
                                    color = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            },
            colors = listItemColors,
            shapes = if (timedActive) ListItemDefaults.shapes(bottomListItemShape) else segmentedListItemShapes(3, 4)
        )
    }

    // 6. 角色作用域独立开关（精细控制哪些装饰区域参与随机形状）
    item { Spacer(Modifier.height(10.dp)) }
    item {
        ExpressiveSwitchItem(
            checked = settings.shapeApplyHero,
            icon = Res.drawable.palette,
            title = "Hero 徽标与 Logo 容器",
            description = "顶栏与关于页 Ptilo 徽标参与受约束随机与悬停变形",
            index = 0,
            count = 5,
            onCheckedChange = { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(shapeApplyHero = it))) }
        )
    }
    item {
        ExpressiveSwitchItem(
            checked = settings.shapeApplyAvatars,
            icon = Res.drawable.pfp,
            title = "画师与用户头像容器",
            description = "从正圆、花朵、四叶草、八叶草、九瓣曲奇池中抽取，关闭后恢复正圆",
            index = 1,
            count = 5,
            onCheckedChange = { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(shapeApplyAvatars = it))) }
        )
    }
    item {
        ExpressiveSwitchItem(
            checked = settings.shapeApplyEmptyStates,
            icon = Res.drawable.info,
            title = "空状态装饰徽章",
            description = "收藏库、搜索与画师空状态卡片顶部展示小幽灵/团子/花朵等变形徽章",
            index = 2,
            count = 5,
            onCheckedChange = { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(shapeApplyEmptyStates = it))) }
        )
    }
    item {
        ExpressiveSwitchItem(
            checked = settings.shapeApplyBadges,
            icon = Res.drawable.bolt,
            title = "特色徽章与焦点容器",
            description = "设置页与交互强调按钮使用曲奇、暖阳、胶囊与宝石变形",
            index = 3,
            count = 5,
            onCheckedChange = { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(shapeApplyBadges = it))) }
        )
    }
    item {
        ExpressiveSwitchItem(
            checked = settings.shapeApplyMediaAccents,
            icon = Res.drawable.grid_view,
            title = "媒体与封面点缀",
            description = "热词标签与轻量封面点缀使用拱门、宝石、折扇与贝壳形状池",
            index = 4,
            count = 5,
            onCheckedChange = { onUpdateSettings(settings.copy(appearance = settings.appearance.copy(shapeApplyMediaAccents = it))) }
        )
    }
}
