package org.nsh07.pomodoro.ui.comic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ceui.pixiv.ui.comic.reader.ComicReaderSettings
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloConnectedTabGroup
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
 * 自适应 Expressive 面板容器（与小说阅读器 V3 ReaderExpressiveSheet 完全同源）：
 * - 宽屏（桌面/平板）：右侧悬浮大圆角侧卡（实时预览底布、护眼滤镜、排版变化，不遮挡画布）；
 * - 窄屏（手机）：底部圆顶抽屉。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComicExpressiveSheet(
    title: String,
    isWide: Boolean,
    close: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (isWide) 0.22f else 0.45f))
            .clickable(onClick = close),
        contentAlignment = if (isWide) Alignment.CenterEnd else Alignment.BottomCenter
    ) {
        val cardShape = if (isWide) shapes.extraLargeIncreased else RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        val cardModifier = if (isWide) {
            Modifier
                .safeDrawingPadding()
                .padding(end = 18.dp, top = 18.dp, bottom = 18.dp)
                .width(380.dp)
                .fillMaxHeight(0.88f)
        } else {
            Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
        }
        Surface(
            shape = cardShape,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 8.dp,
            shadowElevation = 20.dp,
            border = if (isWide) BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.30f)) else null,
            modifier = cardModifier.clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!isWide) Modifier.safeDrawingPadding() else Modifier)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isWide) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.34f),
                            modifier = Modifier.width(40.dp).height(4.dp)
                        ) {}
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, style = typography.titleLargeEmphasized, color = colorScheme.onSurface)
                    FilledTonalIconButton(
                        onClick = close,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                    }
                }
                content()
            }
        }
    }
}

/**
 * 漫画阅读器 V3 Expressive 设置面板（对齐小说阅读器 V3 ReaderSettingsPanel）：
 * 采用 PtiloConnectedTabGroup 三分区 + FilterChip 胶囊 + Surface(shapes.large) 滑块/开关卡片。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComicReaderV3SettingsContent(
    preferences: ComicReaderPreferences,
    capabilities: ComicReaderPlatformCapabilities,
    onUpdate: (ComicReaderPreferences) -> Unit
) {
    var section by remember { mutableIntStateOf(0) }
    val tabs = listOf("阅读排版", "画面护眼", "操控与显示")

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PtiloConnectedTabGroup(
            items = tabs.indices.toList(),
            selectedItem = section,
            label = { tabs[it] },
            onSelect = { section = it },
            fillWidth = true
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (section) {
                0 -> ComicLayoutSettingsSection(preferences, onUpdate)
                1 -> ComicVisualSettingsSection(preferences, capabilities, onUpdate)
                else -> ComicControlSettingsSection(preferences, capabilities, onUpdate)
            }
        }
    }
}

@Composable
private fun ComicLayoutSettingsSection(
    preferences: ComicReaderPreferences,
    onUpdate: (ComicReaderPreferences) -> Unit
) {
    ComicPillOptions(
        label = "阅读模式",
        selected = preferences.readingMode,
        options = ComicReaderSettings.ReadingMode.entries.map {
            it.name to when (it) {
                ComicReaderSettings.ReadingMode.Paged -> "分页模式"
                ComicReaderSettings.ReadingMode.Webtoon -> "条漫长图"
            }
        },
        onSelect = { onUpdate(preferences.copy(readingMode = it)) }
    )

    if (preferences.readingMode == ComicReaderSettings.ReadingMode.Paged.name) {
        ComicPillOptions(
            label = "翻页方向",
            selected = preferences.pageDirection,
            options = ComicReaderSettings.PageDirection.entries.map {
                it.name to when (it) {
                    ComicReaderSettings.PageDirection.LTR -> "左开 (LTR)"
                    ComicReaderSettings.PageDirection.RTL -> "右开 (RTL)"
                }
            },
            onSelect = { onUpdate(preferences.copy(pageDirection = it)) }
        )

        ComicPillOptions(
            label = "翻页动画",
            selected = preferences.flipAnim,
            options = ComicReaderSettings.FlipAnim.entries.map {
                it.name to when (it) {
                    ComicReaderSettings.FlipAnim.Slide -> "平移"
                    ComicReaderSettings.FlipAnim.Cover -> "覆盖"
                    ComicReaderSettings.FlipAnim.Depth -> "景深"
                    ComicReaderSettings.FlipAnim.FlipBook -> "翻书"
                }
            },
            onSelect = { onUpdate(preferences.copy(flipAnim = it)) }
        )
    }

    ComicPillOptions(
        label = "画面适配",
        selected = preferences.fitMode,
        options = ComicReaderSettings.FitMode.entries.map {
            it.name to when (it) {
                ComicReaderSettings.FitMode.FitWidth -> "适应宽度"
                ComicReaderSettings.FitMode.FitScreen -> "适应屏幕"
                ComicReaderSettings.FitMode.FitOriginal -> "原图比例"
            }
        },
        onSelect = { onUpdate(preferences.copy(fitMode = it)) }
    )

    ComicSliderCard(
        label = "双击放大倍率",
        valueText = "${"%.1f".format(preferences.doubleTapZoomLevel)}×",
        value = preferences.doubleTapZoomLevel,
        range = 1.5f..5f,
        onValueChange = {
            val snapped = (it * 10f).roundToInt() / 10f
            onUpdate(preferences.copy(doubleTapZoomLevel = snapped))
        }
    )
}

@Composable
private fun ComicVisualSettingsSection(
    preferences: ComicReaderPreferences,
    capabilities: ComicReaderPlatformCapabilities,
    onUpdate: (ComicReaderPreferences) -> Unit
) {
    // 纸张/底布双色圆形色板（对齐小说阅读器色板交互）
    Text("底布主题", style = typography.labelLarge, color = colorScheme.onSurface)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(
            Triple(true, "深墨底布", Color(0xFF0B0D0A) to Color.White),
            Triple(false, "柔白底布", Color(0xFFF6F6F4) to Color(0xFF222222))
        ).forEach { (dark, label, colors) ->
            val selected = preferences.backgroundDark == dark
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onUpdate(preferences.copy(backgroundDark = dark)) }
                    .padding(4.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.first,
                    border = BorderStroke(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) colorScheme.primary else colorScheme.outlineVariant
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (selected) "✓" else "图",
                            color = colors.second,
                            style = typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
                Text(
                    text = label,
                    style = typography.labelSmall,
                    color = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant
                )
            }
        }
    }

    ComicSliderCard(
        label = "暖色护眼滤镜",
        valueText = "${(preferences.warmFilterStrength * 100).roundToInt()}%",
        value = preferences.warmFilterStrength,
        range = 0f..0.6f,
        onValueChange = { onUpdate(preferences.copy(warmFilterStrength = it)) }
    )

    ComicSwitchCard("优先加载原图", preferences.loadOriginal) {
        onUpdate(preferences.copy(loadOriginal = it))
    }

    ComicSliderCard(
        label = "向后预加载页数",
        valueText = "${preferences.preloadAhead} 页",
        value = preferences.preloadAhead.toFloat(),
        range = 0f..8f,
        steps = 7,
        onValueChange = { onUpdate(preferences.copy(preloadAhead = it.roundToInt())) }
    )

    if (capabilities.supportsBrightness) {
        ComicSwitchCard("跟随系统亮度", preferences.useSystemBrightness) {
            onUpdate(preferences.copy(useSystemBrightness = it))
        }
        if (!preferences.useSystemBrightness) {
            ComicSliderCard(
                label = "阅读器自定义亮度",
                valueText = "${(preferences.customBrightness * 100).roundToInt()}%",
                value = preferences.customBrightness,
                range = 0.05f..1f,
                onValueChange = { onUpdate(preferences.copy(customBrightness = it)) }
            )
        }
    }
}

@Composable
private fun ComicControlSettingsSection(
    preferences: ComicReaderPreferences,
    capabilities: ComicReaderPlatformCapabilities,
    onUpdate: (ComicReaderPreferences) -> Unit
) {
    ComicSwitchCard("收起操作栏时显示右上角页码", preferences.showPageNumber) {
        onUpdate(preferences.copy(showPageNumber = it))
    }
    ComicSwitchCard("反转左右点击翻页热区", preferences.tapZoneReversed) {
        onUpdate(preferences.copy(tapZoneReversed = it))
    }
    ComicSwitchCard("横屏时允许点击两侧翻页", preferences.landscapeTapFlip) {
        onUpdate(preferences.copy(landscapeTapFlip = it))
    }
    if (capabilities.supportsKeepScreenOn) {
        ComicSwitchCard("阅读时保持屏幕常亮", preferences.keepScreenOn) {
            onUpdate(preferences.copy(keepScreenOn = it))
        }
    }
    if (capabilities.supportsImmersiveBars) {
        ComicSwitchCard("沉浸模式隐藏底部导航栏", preferences.immersive) {
            onUpdate(preferences.copy(immersive = it))
        }
    }
    if (capabilities.supportsAutoRotate) {
        ComicSwitchCard("按图片横竖比自动横屏", preferences.autoRotateImage) {
            onUpdate(preferences.copy(autoRotateImage = it))
        }
    }
    if (capabilities.supportsVolumeKeyFlip) {
        ComicSwitchCard("音量键翻页", preferences.volumeKeyFlip) {
            onUpdate(preferences.copy(volumeKeyFlip = it))
        }
    }
    Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterEnd) {
        OutlinedButton(onClick = { onUpdate(ComicReaderPreferences()) }, shape = CircleShape) {
            Text("恢复默认阅读设置")
        }
    }
}

/**
 * 页内书签管理面板内容（放入 ComicExpressiveSheet，自动云端同步）。
 */
@Composable
internal fun ComicReaderV3BookmarksContent(
    bookmarks: List<ComicReaderBookmark>,
    currentPage: Int,
    totalPages: Int,
    settings: PtiloSettings,
    onAddBookmark: (note: String) -> Unit,
    onJumpBookmark: (ComicReaderBookmark) -> Unit,
    onDeleteBookmark: (ComicReaderBookmark) -> Unit
) {
    var noteDraft by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = noteDraft,
            onValueChange = { noteDraft = it.take(120) },
            placeholder = { Text("为第 ${currentPage + 1}/$totalPages 页添加备注（可选）") },
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                onAddBookmark(noteDraft.trim())
                noteDraft = ""
            },
            shape = CircleShape
        ) {
            Icon(painterResource(Res.drawable.bookmark), contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("添加第 ${currentPage + 1} 页书签")
        }

        if (bookmarks.isEmpty()) {
            Text(
                "还没有页内书签 · 添加后会自动同步至云端",
                style = typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(bookmarks, key = { _, item -> item.id }) { _, entry ->
                    Surface(
                        shape = shapes.large,
                        color = colorScheme.surfaceContainer,
                        border = if (entry.pageIndex == currentPage) BorderStroke(1.5.dp, colorScheme.primary) else null,
                        modifier = Modifier.fillMaxWidth()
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
                                    modifier = Modifier.size(44.dp, 58.dp).clip(RoundedCornerShape(10.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalButton(
                                        onClick = { onJumpBookmark(entry) },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text("跳转", style = typography.labelMedium) }
                                    TextButton(
                                        onClick = { onDeleteBookmark(entry) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text("删除", color = colorScheme.error, style = typography.labelMedium) }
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
 * 同系列选话面板内容（放入 ComicExpressiveSheet）。
 */
@Composable
internal fun ComicReaderV3SeriesContent(
    seriesId: Long,
    currentIllustId: Long,
    pixivUseCases: PixivUseCases?,
    onSelectIllust: (IllustSummaryDto) -> Unit
) {
    var loading by remember(seriesId) { mutableStateOf(true) }
    var error by remember(seriesId) { mutableStateOf<String?>(null) }
    var items by remember(seriesId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }

    LaunchedEffect(seriesId, pixivUseCases) {
        if (seriesId <= 0L || pixivUseCases == null) {
            loading = false
            error = "当前作品不属于任何系列"
            return@LaunchedEffect
        }
        loading = true
        error = null
        val resp = pixivUseCases.getIllustSeries(seriesId)
        if (resp.ok && resp.data != null) items = resp.data!!.illusts
        else error = resp.error?.message ?: "加载系列失败"
        loading = false
    }

    when {
        loading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        error != null -> Text(error.orEmpty(), color = colorScheme.onSurfaceVariant, style = typography.bodyMedium)
        items.isEmpty() -> Text("该系列暂无更多章节", color = colorScheme.onSurfaceVariant, style = typography.bodyMedium)
        else -> LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(items, key = { _, it -> it.id }) { idx, work ->
                val isCurrent = work.id == currentIllustId
                Surface(
                    onClick = { if (!isCurrent) onSelectIllust(work) },
                    shape = shapes.large,
                    color = if (isCurrent) colorScheme.primaryContainer else colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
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
                        Text(
                            text = if (isCurrent) "当前" else "${work.pageCount}P",
                            style = typography.labelSmall,
                            color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * 更多操作面板（对齐小说阅读器 V3 ReaderMorePanel 的 FlowRow 胶囊操作组）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComicReaderV3MoreContent(
    illust: IllustSummaryDto,
    isWatchLater: Boolean,
    danmakuEnabled: Boolean,
    onSwitchToNativeViewer: (() -> Unit)?,
    onDownload: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onToggleDanmaku: () -> Unit,
    onOpenDanmakuConfig: () -> Unit,
    onOpenAiEnhance: () -> Unit,
    onOpenReverseSearch: () -> Unit,
    onOpenInfo: () -> Unit,
    onOpenMute: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (illust.authorName.isNotBlank()) {
            Text("画师：${illust.authorName}", style = typography.labelLarge, color = colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onSwitchToNativeViewer != null) {
                FilledTonalButton(onClick = onSwitchToNativeViewer, shape = CircleShape) { Text("切回原生查看器") }
            }
            FilledTonalButton(onClick = onDownload, shape = CircleShape) { Text("下载原图") }
            FilledTonalButton(onClick = onToggleWatchLater, shape = CircleShape) {
                Text(if (isWatchLater) "移出稍后再看" else "加入稍后再看")
            }
            FilledTonalButton(onClick = onOpenInfo, shape = CircleShape) { Text("作品信息与链接") }
        }
        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))
        Text("增强与辅助", style = typography.labelLarge, color = colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onOpenAiEnhance, shape = CircleShape) { Text("AI 画质增强 / 翻译") }
            FilledTonalButton(onClick = onOpenReverseSearch, shape = CircleShape) { Text("以图搜图") }
            FilledTonalButton(onClick = onToggleDanmaku, shape = CircleShape) {
                Text(if (danmakuEnabled) "关闭弹幕" else "开启弹幕")
            }
            OutlinedButton(onClick = onOpenDanmakuConfig, shape = CircleShape) { Text("弹幕样式") }
        }
        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))
        OutlinedButton(onClick = onOpenMute, shape = CircleShape) {
            Text("屏蔽作品 / 标签 / 画师", color = colorScheme.error)
        }
    }
}

@Composable
private fun ComicPillOptions(
    label: String,
    selected: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = typography.labelLarge, color = colorScheme.onSurface)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (value, name) ->
                FilterChip(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    label = { Text(name, maxLines = 1) },
                    shape = CircleShape
                )
            }
        }
    }
}

@Composable
private fun ComicSwitchCard(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun ComicSliderCard(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = typography.labelLarge)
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
}
