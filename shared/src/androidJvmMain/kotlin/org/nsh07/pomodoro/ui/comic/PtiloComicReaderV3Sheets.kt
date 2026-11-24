package org.nsh07.pomodoro.ui.comic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ceui.pixiv.ui.comic.reader.ComicReaderSettings
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.reader.ComicReaderBookmark
import org.ptilo.core.domain.reader.ComicReaderPreferences
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.clear

/**
 * 漫画阅读器 V3 设置面板（Material 3 Expressive + 直接消费上游 Shaft ComicReaderSettings 枚举）：
 * 涵盖阅读模式、翻页方向、画面适配、4 种翻页动画、暖色护眼、预加载页数、双击缩放与按平台适配的窗口控制。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComicReaderV3SettingsSheet(
    preferences: ComicReaderPreferences,
    capabilities: ComicReaderPlatformCapabilities,
    onUpdate: (ComicReaderPreferences) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 680.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("漫画阅读器 V3 设置", style = typography.titleMediumEmphasized)
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. 阅读模式（复用上游 ReadingMode）
                    ComicSegmentedRow(
                        label = "阅读模式",
                        options = ComicReaderSettings.ReadingMode.entries.map {
                            it.name to when (it) {
                                ComicReaderSettings.ReadingMode.Paged -> "分页模式"
                                ComicReaderSettings.ReadingMode.Webtoon -> "条漫长图"
                            }
                        },
                        selected = preferences.readingMode,
                        onSelect = { onUpdate(preferences.copy(readingMode = it)) }
                    )

                    // 2. 翻页方向（复用上游 PageDirection）
                    ComicSegmentedRow(
                        label = "翻页方向",
                        options = ComicReaderSettings.PageDirection.entries.map {
                            it.name to when (it) {
                                ComicReaderSettings.PageDirection.LTR -> "从左到右 (LTR)"
                                ComicReaderSettings.PageDirection.RTL -> "从右到左 (RTL)"
                            }
                        },
                        selected = preferences.pageDirection,
                        onSelect = { onUpdate(preferences.copy(pageDirection = it)) }
                    )

                    // 3. 画面适配（复用上游 FitMode）
                    ComicSegmentedRow(
                        label = "画面适配",
                        options = ComicReaderSettings.FitMode.entries.map {
                            it.name to when (it) {
                                ComicReaderSettings.FitMode.FitWidth -> "适应宽度"
                                ComicReaderSettings.FitMode.FitScreen -> "适应屏幕"
                                ComicReaderSettings.FitMode.FitOriginal -> "原图比例"
                            }
                        },
                        selected = preferences.fitMode,
                        onSelect = { onUpdate(preferences.copy(fitMode = it)) }
                    )

                    // 4. 翻页动画（复用上游 FlipAnim）
                    ComicSegmentedRow(
                        label = "翻页动画",
                        options = ComicReaderSettings.FlipAnim.entries.map {
                            it.name to when (it) {
                                ComicReaderSettings.FlipAnim.Slide -> "平移"
                                ComicReaderSettings.FlipAnim.Cover -> "覆盖"
                                ComicReaderSettings.FlipAnim.Depth -> "景深"
                                ComicReaderSettings.FlipAnim.FlipBook -> "翻书"
                            }
                        },
                        selected = preferences.flipAnim,
                        onSelect = { onUpdate(preferences.copy(flipAnim = it)) }
                    )

                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // 5. 护眼暖色滤镜、预加载与双击缩放
                    ComicSliderRow(
                        label = "暖色护眼滤镜",
                        valueText = "${(preferences.warmFilterStrength * 100).roundToInt()}%",
                        value = preferences.warmFilterStrength,
                        range = 0f..0.6f,
                        onValueChange = { onUpdate(preferences.copy(warmFilterStrength = it)) }
                    )

                    ComicSliderRow(
                        label = "向后预加载页数",
                        valueText = "${preferences.preloadAhead} 页",
                        value = preferences.preloadAhead.toFloat(),
                        range = 0f..8f,
                        steps = 7,
                        onValueChange = { onUpdate(preferences.copy(preloadAhead = it.roundToInt())) }
                    )

                    ComicSliderRow(
                        label = "双击放大倍率",
                        valueText = "${"%.1f".format(preferences.doubleTapZoomLevel)}×",
                        value = preferences.doubleTapZoomLevel,
                        range = 1.5f..5f,
                        onValueChange = {
                            val snapped = (it * 10f).roundToInt() / 10f
                            onUpdate(preferences.copy(doubleTapZoomLevel = snapped))
                        }
                    )

                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // 6. 通用阅读开关
                    ComicSwitchRow(
                        label = "深色背景",
                        checked = preferences.backgroundDark,
                        onCheckedChange = { onUpdate(preferences.copy(backgroundDark = it)) }
                    )
                    ComicSwitchRow(
                        label = "优先加载原图",
                        checked = preferences.loadOriginal,
                        onCheckedChange = { onUpdate(preferences.copy(loadOriginal = it)) }
                    )
                    ComicSwitchRow(
                        label = "收起操作栏时显示右上角页码",
                        checked = preferences.showPageNumber,
                        onCheckedChange = { onUpdate(preferences.copy(showPageNumber = it)) }
                    )
                    ComicSwitchRow(
                        label = "反转左右点击翻页热区",
                        checked = preferences.tapZoneReversed,
                        onCheckedChange = { onUpdate(preferences.copy(tapZoneReversed = it)) }
                    )
                    ComicSwitchRow(
                        label = "横屏时允许点击两侧翻页",
                        checked = preferences.landscapeTapFlip,
                        onCheckedChange = { onUpdate(preferences.copy(landscapeTapFlip = it)) }
                    )

                    // 7. 移动端专属窗口能力（桌面端自动隐藏，避免无效选项）
                    if (capabilities.supportsBrightness || capabilities.supportsKeepScreenOn ||
                        capabilities.supportsImmersiveBars || capabilities.supportsAutoRotate
                    ) {
                        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))
                        if (capabilities.supportsBrightness) {
                            ComicSwitchRow(
                                label = "跟随系统亮度",
                                checked = preferences.useSystemBrightness,
                                onCheckedChange = { onUpdate(preferences.copy(useSystemBrightness = it)) }
                            )
                            if (!preferences.useSystemBrightness) {
                                ComicSliderRow(
                                    label = "阅读器自定义亮度",
                                    valueText = "${(preferences.customBrightness * 100).roundToInt()}%",
                                    value = preferences.customBrightness,
                                    range = 0.05f..1f,
                                    onValueChange = { onUpdate(preferences.copy(customBrightness = it)) }
                                )
                            }
                        }
                        if (capabilities.supportsKeepScreenOn) {
                            ComicSwitchRow(
                                label = "阅读时保持屏幕常亮",
                                checked = preferences.keepScreenOn,
                                onCheckedChange = { onUpdate(preferences.copy(keepScreenOn = it)) }
                            )
                        }
                        if (capabilities.supportsImmersiveBars) {
                            ComicSwitchRow(
                                label = "沉浸阅读（收起操作栏时隐藏导航栏）",
                                checked = preferences.immersive,
                                onCheckedChange = { onUpdate(preferences.copy(immersive = it)) }
                            )
                        }
                        if (capabilities.supportsAutoRotate) {
                            ComicSwitchRow(
                                label = "按图片横竖比自动横屏",
                                checked = preferences.autoRotateImage,
                                onCheckedChange = { onUpdate(preferences.copy(autoRotateImage = it)) }
                            )
                        }
                        if (capabilities.supportsVolumeKeyFlip) {
                            ComicSwitchRow(
                                label = "音量键翻页",
                                checked = preferences.volumeKeyFlip,
                                onCheckedChange = { onUpdate(preferences.copy(volumeKeyFlip = it)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 页内书签管理面板（对齐 Shaft ComicBookmarksSheet，支持备注与云端自动同步）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComicReaderV3BookmarksSheet(
    bookmarks: List<ComicReaderBookmark>,
    currentPage: Int,
    totalPages: Int,
    settings: PtiloSettings,
    onAddBookmark: (note: String) -> Unit,
    onJumpBookmark: (ComicReaderBookmark) -> Unit,
    onDeleteBookmark: (ComicReaderBookmark) -> Unit,
    onDismiss: () -> Unit
) {
    var noteDraft by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .heightIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("页内书签 (${bookmarks.size})", style = typography.titleMediumEmphasized)
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it.take(120) },
                        placeholder = { Text("为第 ${currentPage + 1}/$totalPages 页添加备注（可选）") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            onAddBookmark(noteDraft.trim())
                            noteDraft = ""
                        },
                        shape = CircleShape
                    ) {
                        Icon(painterResource(Res.drawable.bookmark), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("加书签")
                    }
                }

                if (bookmarks.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "暂无书签 · 添加后会自动同步到云端",
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(bookmarks, key = { _, item -> item.id }) { _, entry ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colorScheme.surfaceContainer,
                                border = if (entry.pageIndex == currentPage) {
                                    BorderStroke(1.5.dp, colorScheme.primary)
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onJumpBookmark(entry) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (entry.previewUrl.isNotBlank()) {
                                        PtiloAsyncImage(
                                            url = entry.previewUrl,
                                            settings = settings,
                                            contentDescription = "第 ${entry.pageIndex + 1} 页",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(44.dp, 58.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "第 ${entry.pageIndex + 1} / ${entry.totalPages.coerceAtLeast(1)} 页",
                                            style = typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (entry.pageIndex == currentPage) colorScheme.primary else colorScheme.onSurface
                                        )
                                        if (entry.note.isNotBlank()) {
                                            Text(
                                                text = entry.note,
                                                style = typography.bodySmall,
                                                color = colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    FilledTonalIconButton(
                                        onClick = { onDeleteBookmark(entry) },
                                        shapes = IconButtonDefaults.shapes(),
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(painterResource(Res.drawable.clear), contentDescription = "删除书签", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 同系列选话面板（对齐 Shaft ComicSeriesListSheet）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComicReaderV3SeriesSheet(
    seriesId: Long,
    seriesTitle: String?,
    currentIllustId: Long,
    pixivUseCases: PixivUseCases?,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onDismiss: () -> Unit
) {
    var loading by remember(seriesId) { mutableStateOf(true) }
    var error by remember(seriesId) { mutableStateOf<String?>(null) }
    var items by remember(seriesId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var resolvedTitle by remember(seriesId) { mutableStateOf(seriesTitle.orEmpty()) }

    LaunchedEffect(seriesId, pixivUseCases) {
        if (seriesId <= 0L || pixivUseCases == null) {
            loading = false
            error = "当前作品不属于任何系列"
            return@LaunchedEffect
        }
        loading = true
        error = null
        val resp = pixivUseCases.getIllustSeries(seriesId)
        if (resp.ok && resp.data != null) {
            items = resp.data!!.illusts
            if (resp.data!!.title.isNotBlank()) resolvedTitle = resp.data!!.title
        } else {
            error = resp.error?.message ?: "加载系列失败"
        }
        loading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .heightIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = resolvedTitle.ifBlank { "系列目录" },
                        style = typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                    }
                }

                when {
                    loading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    error != null -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        Text(error.orEmpty(), color = colorScheme.onSurfaceVariant, style = typography.bodyMedium)
                    }
                    items.isEmpty() -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        Text("该系列暂无更多章节", color = colorScheme.onSurfaceVariant, style = typography.bodyMedium)
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(items, key = { _, it -> it.id }) { idx, work ->
                                val isCurrent = work.id == currentIllustId
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isCurrent) colorScheme.primaryContainer else colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !isCurrent) { onSelectIllust(work) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "#${items.size - idx}",
                                            style = typography.labelMedium,
                                            color = if (isCurrent) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = work.title.ifBlank { "#${work.id}" },
                                            style = typography.bodyMedium,
                                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isCurrent) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isCurrent) {
                                            Text("当前", style = typography.labelSmall, color = colorScheme.primary)
                                        } else {
                                            Text("${work.pageCount}P", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComicSegmentedRow(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = typography.labelLarge, color = colorScheme.onSurface)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { idx, (key, title) ->
                SegmentedButton(
                    selected = selected == key,
                    onClick = { onSelect(key) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                    label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    }
}

@Composable
private fun ComicSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = typography.bodyMedium, color = colorScheme.onSurface)
            Text(valueText, style = typography.labelMedium, color = colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps
        )
    }
}

@Composable
private fun ComicSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = typography.bodyMedium,
            color = colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
