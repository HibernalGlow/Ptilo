package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.ptilo.core.domain.*
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear

private data class SecondaryFilterChip(
    val label: String,
    val tertiary: Boolean = false,
    val onClear: () -> Unit
)

private fun IllustContentType.shortLabel(): String = when (this) {
    IllustContentType.IllustAndMangaAndUgoira -> "全部作品"
    IllustContentType.IllustAndUgoira -> "插画+动图"
    IllustContentType.Illust -> "仅插画"
    IllustContentType.Ugoira -> "仅动图"
    IllustContentType.Manga -> "仅漫画"
}

private fun RatioPattern.shortLabel(): String = when (this) {
    RatioPattern.Landscape -> "横图"
    RatioPattern.Portrait -> "竖图"
    RatioPattern.Square -> "方形"
}

private fun ResolutionBucket.shortLabel(): String = when (this) {
    ResolutionBucket.Above3000 -> "≥ 3000px"
    ResolutionBucket.Between1000And2999 -> "1k~3k"
    ResolutionBucket.Below1000 -> "≤ 999px"
}

private fun collectSecondaryChips(
    filter: LocalRankingSecondaryFilter,
    onChange: (LocalRankingSecondaryFilter) -> Unit
): List<SecondaryFilterChip> = buildList {
    if (filter.keyword.isNotBlank()) {
        add(SecondaryFilterChip("词 · ${filter.keyword.trim()}") { onChange(filter.copy(keyword = "")) })
    }
    if (filter.contentType != IllustContentType.IllustAndMangaAndUgoira) {
        add(SecondaryFilterChip(filter.contentType.shortLabel()) {
            onChange(filter.copy(contentType = IllustContentType.IllustAndMangaAndUgoira))
        })
    }
    if (filter.aiMode != ShaftAiMode.All) {
        val label = if (filter.aiMode == ShaftAiMode.ExcludeAi) "屏蔽 AI" else "仅看 AI"
        add(SecondaryFilterChip(label, tertiary = true) { onChange(filter.copy(aiMode = ShaftAiMode.All)) })
    }
    if (filter.r18Mode != ShaftR18Mode.All) {
        val label = if (filter.r18Mode == ShaftR18Mode.SafeOnly) "全年龄" else "仅 R-18"
        add(SecondaryFilterChip(label, tertiary = true) { onChange(filter.copy(r18Mode = ShaftR18Mode.All)) })
    }
    filter.ratioPattern?.let { rp ->
        add(SecondaryFilterChip(rp.shortLabel()) { onChange(filter.copy(ratioPattern = null)) })
    }
    filter.resolutionBucket?.let { rb ->
        add(SecondaryFilterChip(rb.shortLabel()) { onChange(filter.copy(resolutionBucket = null)) })
    }
    if (filter.minBookmarks != null || filter.maxBookmarks != null) {
        val label = when {
            filter.minBookmarks != null && filter.maxBookmarks != null -> "收藏 ${filter.minBookmarks}~${filter.maxBookmarks}"
            filter.minBookmarks != null -> "收藏 ≥${filter.minBookmarks}"
            else -> "收藏 ≤${filter.maxBookmarks}"
        }
        add(SecondaryFilterChip(label) { onChange(filter.copy(minBookmarks = null, maxBookmarks = null)) })
    }
    if (filter.hideBookmarked) {
        add(SecondaryFilterChip("过滤已收藏", tertiary = true) { onChange(filter.copy(hideBookmarked = false)) })
    }
}

/**
 * 本地热度榜「当前二次筛选」焦点带：显示命中数量与一键清除胶囊，不改变预设本身。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun LocalRankingActiveFilterRibbon(
    filter: LocalRankingSecondaryFilter,
    matchedCount: Int,
    scannedCount: Int,
    onChange: (LocalRankingSecondaryFilter) -> Unit,
    onOpenSheet: () -> Unit
) {
    val motion = motionScheme
    val chips = remember(filter) { collectSecondaryChips(filter, onChange) }
    AnimatedVisibility(
        visible = chips.isNotEmpty(),
        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
        exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
    ) {
        Surface(
            shape = shapes.large,
            color = colorScheme.secondaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.clip(CircleShape).clickable(onClick = onOpenSheet)
                ) {
                    Text(
                        text = "二次筛选 · 命中 $matchedCount / $scannedCount 篇",
                        style = typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                chips.forEach { chip ->
                    val bg = if (chip.tertiary) colorScheme.tertiaryContainer else colorScheme.primaryContainer
                    val fg = if (chip.tertiary) colorScheme.onTertiaryContainer else colorScheme.onPrimaryContainer
                    Surface(shape = CircleShape, color = bg) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(chip.label, style = typography.labelSmall, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "清除 ${chip.label}",
                                tint = fg.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp).clip(CircleShape).clickable(onClick = chip.onClear)
                            )
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest,
                    modifier = Modifier.clip(CircleShape).clickable { onChange(LocalRankingSecondaryFilter()) }
                ) {
                    Text(
                        text = "清除全部",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * 本地热度榜临时二次筛选弹窗：仅在已有排行结果上做客户端过滤，不修改预设配置。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun LocalRankingSecondaryFilterSheet(
    windowTier: PtiloWindowTier,
    filter: LocalRankingSecondaryFilter,
    onChange: (LocalRankingSecondaryFilter) -> Unit,
    onDismiss: () -> Unit
) {
    if (!LocalWorkspaceActive.current) return
    val isPhone = windowTier == PtiloWindowTier.PHONE
    var keywordText by remember(filter.keyword) { mutableStateOf(filter.keyword) }
    var minText by remember(filter.minBookmarks) { mutableStateOf(filter.minBookmarks?.toString().orEmpty()) }
    var maxText by remember(filter.maxBookmarks) { mutableStateOf(filter.maxBookmarks?.toString().orEmpty()) }

    val contentOptions = remember {
        listOf(
            IllustContentType.IllustAndUgoira to "插画+动图",
            IllustContentType.Illust to "仅插画",
            IllustContentType.Ugoira to "仅动图",
            IllustContentType.Manga to "仅漫画"
        )
    }
    val ratioOptions = remember {
        listOf(RatioPattern.Landscape to "横图", RatioPattern.Portrait to "竖图", RatioPattern.Square to "方形")
    }
    val resolutionOptions = remember {
        listOf(
            ResolutionBucket.Above3000 to "≥ 3000px",
            ResolutionBucket.Between1000And2999 to "1k~3k",
            ResolutionBucket.Below1000 to "≤ 999px"
        )
    }

    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isPhone) 16.dp else 20.dp, vertical = if (isPhone) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        text = "结果二次筛选",
                        style = if (isPhone) typography.titleMediumEmphasized else typography.headlineSmallEmphasized,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = "仅对当前已采集结果做临时筛选，不会修改搜索预设",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
                if (filter.isActive) {
                    FilledTonalButton(
                        onClick = {
                            keywordText = ""
                            minText = ""
                            maxText = ""
                            onChange(LocalRankingSecondaryFilter())
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) { Text("重置", style = typography.labelMedium) }
                }
            }

            // 关键词
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("标题 / 作者 / 标签关键词", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                SecondaryCapsuleField(
                    value = keywordText,
                    placeholder = "空格分隔多个关键词，如：祀 动图",
                    onValueChange = {
                        keywordText = it
                        onChange(filter.copy(keyword = it))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 作品类别
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("作品类别", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    contentOptions.forEach { (ct, label) ->
                        val selected = filter.contentType == ct
                        SecondaryPill(
                            label = label,
                            selected = selected,
                            onClick = {
                                onChange(filter.copy(contentType = if (selected) IllustContentType.IllustAndMangaAndUgoira else ct))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // AI & 年龄分级
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("内容分级与 AI", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SecondaryPill(
                        label = "屏蔽 AI",
                        selected = filter.aiMode == ShaftAiMode.ExcludeAi,
                        useTertiary = true,
                        onClick = {
                            onChange(filter.copy(aiMode = if (filter.aiMode == ShaftAiMode.ExcludeAi) ShaftAiMode.All else ShaftAiMode.ExcludeAi))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryPill(
                        label = "仅看 AI",
                        selected = filter.aiMode == ShaftAiMode.OnlyAi,
                        useTertiary = true,
                        onClick = {
                            onChange(filter.copy(aiMode = if (filter.aiMode == ShaftAiMode.OnlyAi) ShaftAiMode.All else ShaftAiMode.OnlyAi))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryPill(
                        label = "全年龄",
                        selected = filter.r18Mode == ShaftR18Mode.SafeOnly,
                        useTertiary = true,
                        onClick = {
                            onChange(filter.copy(r18Mode = if (filter.r18Mode == ShaftR18Mode.SafeOnly) ShaftR18Mode.All else ShaftR18Mode.SafeOnly))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryPill(
                        label = "仅 R-18",
                        selected = filter.r18Mode == ShaftR18Mode.R18Only,
                        useTertiary = true,
                        onClick = {
                            onChange(filter.copy(r18Mode = if (filter.r18Mode == ShaftR18Mode.R18Only) ShaftR18Mode.All else ShaftR18Mode.R18Only))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 画幅与清晰度
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("画幅与清晰度", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ratioOptions.forEach { (rp, label) ->
                        val selected = filter.ratioPattern == rp
                        SecondaryPill(
                            label = label,
                            selected = selected,
                            onClick = { onChange(filter.copy(ratioPattern = if (selected) null else rp)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    resolutionOptions.forEach { (rb, label) ->
                        val selected = filter.resolutionBucket == rb
                        SecondaryPill(
                            label = label,
                            selected = selected,
                            onClick = { onChange(filter.copy(resolutionBucket = if (selected) null else rb)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 收藏数区间
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("收藏数区间", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SecondaryCapsuleField(
                        value = minText,
                        placeholder = "最小收藏",
                        onValueChange = { raw ->
                            val clean = raw.filter(Char::isDigit)
                            minText = clean
                            onChange(filter.copy(minBookmarks = clean.toIntOrNull()?.takeIf { it > 0 }))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Text("~", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                    SecondaryCapsuleField(
                        value = maxText,
                        placeholder = "最大收藏",
                        onValueChange = { raw ->
                            val clean = raw.filter(Char::isDigit)
                            maxText = clean
                            onChange(filter.copy(maxBookmarks = clean.toIntOrNull()?.takeIf { it > 0 }))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 过滤已收藏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.medium)
                    .clickable { onChange(filter.copy(hideBookmarked = !filter.hideBookmarked)) }
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("过滤已收藏作品", style = typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text("仅隐藏你已加入收藏夹的结果", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = filter.hideBookmarked,
                    onCheckedChange = { onChange(filter.copy(hideBookmarked = it)) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = onDismiss, shape = CircleShape) { Text("完成") }
            }
        }
    }

    if (isPhone) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = shapes.extraLargeIncreased,
            containerColor = colorScheme.surfaceContainerLow
        ) {
            body()
            Spacer(Modifier.height(6.dp))
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 6.dp,
                modifier = Modifier.widthIn(min = 460.dp, max = 560.dp)
            ) { body() }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SecondaryPill(
    label: String,
    selected: Boolean,
    useTertiary: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val motion = motionScheme
    val activeBg = if (useTertiary) colorScheme.tertiaryContainer else colorScheme.primaryContainer
    val activeFg = if (useTertiary) colorScheme.onTertiaryContainer else colorScheme.onPrimaryContainer
    val activeBorder = if (useTertiary) colorScheme.tertiary else colorScheme.primary
    val bg by animateColorAsState(if (selected) activeBg else colorScheme.surfaceContainerHighest, motion.fastEffectsSpec(), label = "sec_bg")
    val fg by animateColorAsState(if (selected) activeFg else colorScheme.onSurfaceVariant, motion.fastEffectsSpec(), label = "sec_fg")
    val radius by animateDpAsState(if (selected) 16.dp else 9.dp, motion.defaultSpatialSpec(), label = "sec_r")
    val shape = RoundedCornerShape(radius)
    Surface(
        shape = shape,
        color = bg,
        border = if (selected) BorderStroke(1.dp, activeBorder.copy(alpha = 0.55f)) else null,
        modifier = modifier
            .height(32.dp)
            .clip(shape)
            .clickable {
                haptic.performSegmentTick()
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            if (selected) {
                Icon(painterResource(Res.drawable.check), contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
            }
            Text(
                text = label,
                style = typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SecondaryCapsuleField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHighest,
        modifier = modifier.height(34.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = typography.labelMedium.copy(color = colorScheme.onSurface),
                cursorBrush = SolidColor(colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
