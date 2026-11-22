package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetAccentRole
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetCardShell
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetScope
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.clocks
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MeLibraryWidget(
    scope: PtiloWidgetScope,
    settings: PtiloSettings,
    bookmarkItems: List<IllustSummaryDto>,
    watchLaterItems: List<IllustSummaryDto>,
    historyItems: List<IllustSummaryDto>,
    onOpenLibraryTab: (LibrarySubTab) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit
) {
    val defaultTab = remember(bookmarkItems.isEmpty(), watchLaterItems.isEmpty(), historyItems.isEmpty()) {
        when {
            bookmarkItems.isNotEmpty() -> LibrarySubTab.BOOKMARKS
            watchLaterItems.isNotEmpty() -> LibrarySubTab.WATCH_LATER
            historyItems.isNotEmpty() -> LibrarySubTab.HISTORY
            else -> LibrarySubTab.BOOKMARKS
        }
    }
    var activePreviewTab by remember(defaultTab) { mutableStateOf(defaultTab) }

    val previewWorks: List<IllustSummaryDto> = remember(activePreviewTab, bookmarkItems, watchLaterItems, historyItems) {
        when (activePreviewTab) {
            LibrarySubTab.BOOKMARKS -> bookmarkItems.take(8)
            LibrarySubTab.WATCH_LATER -> watchLaterItems.take(8)
            else -> historyItems.take(8)
        }
    }

    PtiloWidgetCardShell(
        scope = scope,
        icon = Res.drawable.favorite,
        title = "收藏与足迹",
        subtitle = if (scope.isMedium || scope.isExpanded) "收藏 · 稍后再看 · 浏览历史" else null,
        accentRole = PtiloWidgetAccentRole.PRIMARY,
        index = 0,
        onCardClick = if (scope.isCompact) ({ onOpenLibraryTab(defaultTab) }) else null,
        onOpenFullView = if (!scope.isCompact) ({ onOpenLibraryTab(activePreviewTab) }) else null
    ) {
        when {
            scope.isCompact -> {
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(bookmarkItems.size.toString(), style = typography.headlineSmallEmphasized, color = colorScheme.primary, maxLines = 1)
                    Text("收藏", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MeTinyBadge("稍后 ${watchLaterItems.size}", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer, Modifier.weight(1f))
                    MeTinyBadge("历史 ${historyItems.size}", colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer, Modifier.weight(1f))
                }
            }

            scope.isWide -> {
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeCountActionPill(Res.drawable.favorite, "收藏", bookmarkItems.size, colorScheme.primaryContainer, colorScheme.onPrimaryContainer, Modifier.weight(1f)) { onOpenLibraryTab(LibrarySubTab.BOOKMARKS) }
                    MeCountActionPill(Res.drawable.bookmark, "稍后再看", watchLaterItems.size, colorScheme.secondaryContainer, colorScheme.onSecondaryContainer, Modifier.weight(1f)) { onOpenLibraryTab(LibrarySubTab.WATCH_LATER) }
                    MeCountActionPill(Res.drawable.clocks, "历史", historyItems.size, colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer, Modifier.weight(1f)) { onOpenLibraryTab(LibrarySubTab.HISTORY) }
                }
            }

            scope.isExpanded -> {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(0.34f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MeLibrarySourceRow(Res.drawable.favorite, "我的收藏", bookmarkItems.size, activePreviewTab == LibrarySubTab.BOOKMARKS, { activePreviewTab = LibrarySubTab.BOOKMARKS }, Modifier.weight(1f))
                        MeLibrarySourceRow(Res.drawable.bookmark, "稍后再看", watchLaterItems.size, activePreviewTab == LibrarySubTab.WATCH_LATER, { activePreviewTab = LibrarySubTab.WATCH_LATER }, Modifier.weight(1f))
                        MeLibrarySourceRow(Res.drawable.clocks, "浏览历史", historyItems.size, activePreviewTab == LibrarySubTab.HISTORY, { activePreviewTab = LibrarySubTab.HISTORY }, Modifier.weight(1f))
                    }
                    MeLibraryPreviewStrip(previewWorks, activePreviewTab, settings, scope.isEditing, onSelectIllust, onOpenLibraryTab, Modifier.weight(0.66f).fillMaxHeight())
                }
            }

            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MeSelectablePill("收藏 ${bookmarkItems.size}", activePreviewTab == LibrarySubTab.BOOKMARKS, { activePreviewTab = LibrarySubTab.BOOKMARKS }, Modifier.weight(1f))
                    MeSelectablePill("稍后 ${watchLaterItems.size}", activePreviewTab == LibrarySubTab.WATCH_LATER, { activePreviewTab = LibrarySubTab.WATCH_LATER }, Modifier.weight(1f))
                    MeSelectablePill("历史 ${historyItems.size}", activePreviewTab == LibrarySubTab.HISTORY, { activePreviewTab = LibrarySubTab.HISTORY }, Modifier.weight(1f))
                }
                MeLibraryPreviewStrip(previewWorks, activePreviewTab, settings, scope.isEditing, onSelectIllust, onOpenLibraryTab, Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

@Composable
private fun MeLibrarySourceRow(
    icon: DrawableResource,
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        contentColor = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(label, style = typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(count.toString(), style = typography.titleSmall, maxLines = 1)
        }
    }
}

@Composable
private fun MeLibraryPreviewStrip(
    previewWorks: List<IllustSummaryDto>,
    activeTab: LibrarySubTab,
    settings: PtiloSettings,
    isEditing: Boolean,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onOpenLibraryTab: (LibrarySubTab) -> Unit,
    modifier: Modifier = Modifier
) {
    if (previewWorks.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
            modifier = modifier
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${activeTab.label}暂无本地缓存预览", style = typography.titleSmall, color = colorScheme.onSurface)
                    Text("点击下方按钮拉取云端列表，或切换已有内容的分页直接浏览。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = { onOpenLibraryTab(activeTab) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(32.dp)
                ) { Text("加载${activeTab.label}", style = typography.labelMedium) }
            }
        }
    } else {
        LazyRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(previewWorks, key = { "${activeTab.name}_${it.id}" }) { work ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(0.84f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { if (!isEditing) onSelectIllust(work) }
                ) {
                    Box(Modifier.fillMaxSize()) {
                        if (work.previewUrl.isNotBlank()) {
                            PtiloAsyncImage(
                                url = work.previewUrl,
                                settings = settings,
                                contentDescription = work.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(work.title.ifBlank { "#${work.id}" }, style = typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MeDownloadsWidget(
    scope: PtiloWidgetScope,
    tasks: List<DownloadTaskDto>,
    onOpenDownloads: () -> Unit,
    onRefreshTasks: () -> Unit,
    onRetryFailed: () -> Unit,
    onOpenDownloadFolder: () -> Unit
) {
    val activeCount = remember(tasks) { tasks.count { it.state == "RUNNING" || it.state == "QUEUED" } }
    val completedCount = remember(tasks) { tasks.count { it.state == "COMPLETED" } }
    val failedCount = remember(tasks) { tasks.count { it.state == "FAILED" } }
    val progress = if (tasks.isEmpty()) 1f else (completedCount.toFloat() / tasks.size.toFloat()).coerceIn(0f, 1f)
    val percentText = "${(progress * 100).toInt()}%"

    PtiloWidgetCardShell(
        scope = scope,
        icon = Res.drawable.download,
        title = "下载队列",
        subtitle = if (!scope.isCompact) "完成 $completedCount · 进行中 $activeCount · 失败 $failedCount" else null,
        badgeText = if (scope.isWide) percentText else null,
        accentRole = PtiloWidgetAccentRole.TERTIARY,
        index = 1,
        onCardClick = if (scope.isCompact) onOpenDownloads else null,
        onOpenFullView = if (!scope.isCompact) onOpenDownloads else null
    ) {
        when {
            scope.isCompact -> {
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tasks.size.toString(), style = typography.headlineSmallEmphasized, color = colorScheme.tertiary, maxLines = 1)
                    Text(percentText, style = typography.labelSmall, color = colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = colorScheme.tertiary,
                    trackColor = colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                )
            }

            scope.isWide -> {
                LinearProgressIndicator(
                    progress = { progress },
                    color = colorScheme.tertiary,
                    trackColor = colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                )
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MeTinyBadge("完成 $completedCount", colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer)
                        if (activeCount > 0) MeTinyBadge("下载中 $activeCount", colorScheme.primaryContainer, colorScheme.onPrimaryContainer)
                        else if (failedCount > 0) MeTinyBadge("失败 $failedCount", colorScheme.errorContainer, colorScheme.onErrorContainer)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MeCompactActionButton(Res.drawable.folder, "目录", onOpenDownloadFolder)
                        MeCompactActionButton(Res.drawable.refresh, "刷新", onRefreshTasks)
                        if (failedCount > 0) {
                            Button(onClick = onRetryFailed, shape = CircleShape, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.height(30.dp)) {
                                Text("重试", style = typography.labelSmall)
                            }
                        }
                    }
                }
            }

            scope.isExpanded -> {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(0.36f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MeMiniMetricBox("已完成", "$completedCount", Modifier.weight(1f))
                            MeMiniMetricBox("进行中", "$activeCount", Modifier.weight(1f))
                            MeMiniMetricBox("失败", "$failedCount", Modifier.weight(1f))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("总体进度", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                Text(percentText, style = typography.labelSmall, color = colorScheme.tertiary)
                            }
                            LinearProgressIndicator(progress = { progress }, color = colorScheme.tertiary, trackColor = colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MeCompactActionButton(Res.drawable.folder, "打开目录", onOpenDownloadFolder)
                            MeCompactActionButton(Res.drawable.refresh, "刷新", onRefreshTasks)
                            if (failedCount > 0) {
                                Button(onClick = onRetryFailed, shape = CircleShape, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.height(30.dp)) {
                                    Text("重试", style = typography.labelSmall)
                                }
                            }
                        }
                    }
                    MeDownloadTaskListBox(tasks.take(5), Modifier.weight(0.64f).fillMaxHeight())
                }
            }

            else -> {
                LinearProgressIndicator(progress = { progress }, color = colorScheme.tertiary, trackColor = colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
                MeDownloadTaskListBox(tasks.take(3), Modifier.fillMaxWidth().weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeCompactActionButton(Res.drawable.folder, "打开目录", onOpenDownloadFolder)
                    MeCompactActionButton(Res.drawable.refresh, "刷新队列", onRefreshTasks)
                    if (failedCount > 0) {
                        Button(onClick = onRetryFailed, shape = CircleShape, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.height(30.dp)) {
                            Text("重试 $failedCount", style = typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MeDownloadTaskListBox(tasks: List<DownloadTaskDto>, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(14.dp), color = colorScheme.surfaceContainerHigh.copy(alpha = 0.65f), modifier = modifier) {
        if (tasks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.CenterStart) {
                Text("当前下载队列为空", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tasks.forEach { task ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(6.dp), color = colorScheme.surfaceContainerHighest) {
                            Text(task.files.firstOrNull()?.format.orEmpty().uppercase().ifBlank { "IMG" }, style = typography.labelSmall, color = colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                        }
                        Text(task.title.ifBlank { "#${task.workId}" }, style = typography.bodySmall, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        val (label, bg, fg) = when (task.state) {
                            "RUNNING" -> Triple("下载中", colorScheme.primaryContainer, colorScheme.onPrimaryContainer)
                            "QUEUED" -> Triple("排队", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
                            "FAILED" -> Triple("失败", colorScheme.errorContainer, colorScheme.onErrorContainer)
                            "COMPLETED" -> Triple("完成", colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer)
                            else -> Triple(task.state, colorScheme.surfaceContainerHighest, colorScheme.onSurfaceVariant)
                        }
                        MeTinyBadge(label, bg, fg)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MeQuickReviewWidget(
    scope: PtiloWidgetScope,
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenQuickReview: () -> Unit
) {
    val currentLayout = settings.ptiloExtensions.quickReviewFeedLayout
    val autoAdvance = settings.ptiloExtensions.completeBatchAdvances

    PtiloWidgetCardShell(
        scope = scope,
        icon = Res.drawable.play,
        title = "快速回顾",
        subtitle = if (!scope.isCompact) "补看关注画师更新 · 收藏与历史回刷" else null,
        accentRole = PtiloWidgetAccentRole.SECONDARY,
        index = 6,
        onCardClick = if (scope.isCompact) onOpenQuickReview else null,
        onOpenFullView = if (!scope.isCompact) onOpenQuickReview else null
    ) {
        when {
            scope.isCompact -> {
                Spacer(Modifier.weight(1f))
                MeTinyBadge(currentLayout.displayName, colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
                Text(if (autoAdvance) "完成自动下一批" else "点击立即开刷", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1)
            }

            scope.isWide -> {
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FeedLayoutMode.entries.forEach { mode ->
                        MeSelectablePill(mode.displayName, currentLayout == mode, {
                            onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(quickReviewFeedLayout = mode)))
                        }, Modifier.weight(1f))
                    }
                    Button(onClick = onOpenQuickReview, shape = CircleShape, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), modifier = Modifier.height(30.dp)) {
                        Text("开始", style = typography.labelSmall)
                    }
                }
            }

            scope.isExpanded -> {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(16.dp), color = colorScheme.secondaryContainer.copy(alpha = 0.55f), modifier = Modifier.weight(0.42f).fillMaxHeight()) {
                        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("当前模式：${currentLayout.displayName}", style = typography.titleSmall, color = colorScheme.onSecondaryContainer)
                                Text("按批次高效刷完未读更新，减少翻页疲劳。", style = typography.bodySmall, color = colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                            }
                            Button(onClick = onOpenQuickReview, shape = CircleShape) { Text("立即开始回顾", style = typography.labelMedium) }
                        }
                    }
                    Column(Modifier.weight(0.58f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FeedLayoutMode.entries.forEach { mode ->
                                MeSelectablePill(mode.displayName, currentLayout == mode, {
                                    onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(quickReviewFeedLayout = mode)))
                                }, Modifier.weight(1f))
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeTonalToggleCard("自动下一批", "标为已读后前进", autoAdvance, { checked ->
                                onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(completeBatchAdvances = checked)))
                            }, Modifier.weight(1f))
                            MeTonalToggleCard("气泡工作区打开", "保留浏览进度", settings.navigation.quickReviewInBubble, { checked ->
                                onUpdateSettings(settings.copy(navigation = settings.navigation.copy(quickReviewInBubble = checked)))
                            }, Modifier.weight(1f))
                        }
                    }
                }
            }

            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FeedLayoutMode.entries.forEach { mode ->
                        MeSelectablePill(mode.displayName, currentLayout == mode, {
                            onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(quickReviewFeedLayout = mode)))
                        }, Modifier.weight(1f))
                    }
                }
                MeTonalToggleCard("完成当前批次后自动前进", "标为已读后立即切入下一批", autoAdvance, { checked ->
                    onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(completeBatchAdvances = checked)))
                }, Modifier.fillMaxWidth())
                Spacer(Modifier.weight(1f))
                Button(onClick = onOpenQuickReview, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(36.dp)) {
                    Text("开始快速回顾", style = typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MeStatisticsWidget(
    scope: PtiloWidgetScope,
    bookmarkCount: Int,
    watchLaterCount: Int,
    historyCount: Int,
    taskCount: Int,
    onOpenStats: () -> Unit
) {
    val total = (bookmarkCount + watchLaterCount + historyCount + taskCount).coerceAtLeast(1)

    PtiloWidgetCardShell(
        scope = scope,
        icon = Res.drawable.query_stats,
        title = "数据中心",
        subtitle = if (!scope.isCompact) "浏览行为、标签偏好与图库增长" else null,
        accentRole = PtiloWidgetAccentRole.PRIMARY,
        index = 7,
        onCardClick = onOpenStats,
        onOpenFullView = if (!scope.isCompact) onOpenStats else null
    ) {
        when {
            scope.isCompact -> {
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MeTinyBadge("藏 $bookmarkCount", colorScheme.primaryContainer, colorScheme.onPrimaryContainer, Modifier.weight(1f))
                    MeTinyBadge("下 $taskCount", colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer, Modifier.weight(1f))
                }
                Text("足迹 $historyCount · 稍后 $watchLaterCount", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1)
            }

            scope.isWide -> {
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeMiniMetricBox("收藏", "$bookmarkCount", Modifier.weight(1f))
                    MeMiniMetricBox("稍后再看", "$watchLaterCount", Modifier.weight(1f))
                    MeMiniMetricBox("下载", "$taskCount", Modifier.weight(1f))
                }
            }

            scope.isExpanded -> {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(0.45f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeMiniMetricBox("收藏作品", "$bookmarkCount", Modifier.weight(1f).fillMaxHeight())
                            MeMiniMetricBox("稍后再看", "$watchLaterCount", Modifier.weight(1f).fillMaxHeight())
                        }
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeMiniMetricBox("浏览足迹", "$historyCount", Modifier.weight(1f).fillMaxHeight())
                            MeMiniMetricBox("下载任务", "$taskCount", Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                    Surface(shape = RoundedCornerShape(16.dp), color = colorScheme.surfaceContainerHigh.copy(alpha = 0.72f), modifier = Modifier.weight(0.55f).fillMaxHeight()) {
                        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Text("本地内容占比概览", style = typography.titleSmall, color = colorScheme.onSurface)
                            MeRatioBarRow("收藏", bookmarkCount, total, colorScheme.primary)
                            MeRatioBarRow("稍后再看", watchLaterCount, total, colorScheme.secondary)
                            MeRatioBarRow("下载队列", taskCount, total, colorScheme.tertiary)
                            FilledTonalButton(onClick = onOpenStats, shape = CircleShape, modifier = Modifier.height(32.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                                Text("查看完整趋势与标签图表", style = typography.labelMedium)
                            }
                        }
                    }
                }
            }

            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeMiniMetricBox("收藏", "$bookmarkCount", Modifier.weight(1f))
                    MeMiniMetricBox("稍后", "$watchLaterCount", Modifier.weight(1f))
                    MeMiniMetricBox("下载", "$taskCount", Modifier.weight(1f))
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MeRatioBarRow("收藏占比", bookmarkCount, total, colorScheme.primary)
                    MeRatioBarRow("下载占比", taskCount, total, colorScheme.tertiary)
                }
                Spacer(Modifier.weight(1f))
                FilledTonalButton(onClick = onOpenStats, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(34.dp)) {
                    Text("进入数据中心", style = typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MeFollowingArtistsWidget(
    scope: PtiloWidgetScope,
    settings: PtiloSettings,
    onOpenFollowingUsers: () -> Unit
) {
    val pinned = settings.pinnedAuthors
    PtiloWidgetCardShell(
        scope = scope,
        icon = Res.drawable.pfp,
        title = "关注画师",
        subtitle = if (!scope.isCompact) "置顶与公开/私密关注管理" else null,
        accentRole = PtiloWidgetAccentRole.SECONDARY,
        index = 8,
        onCardClick = onOpenFollowingUsers,
        onOpenFullView = if (!scope.isCompact) onOpenFollowingUsers else null
    ) {
        when {
            scope.isCompact -> {
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(pinned.size.toString(), style = typography.headlineSmallEmphasized, color = colorScheme.secondary, maxLines = 1)
                    Text("位置顶", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
                }
                MeTinyBadge("公开 · 私密管理", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
            }

            scope.isWide -> {
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        if (pinned.isEmpty()) MeTinyBadge("暂无置顶画师", colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant)
                        else pinned.take(3).forEach { MeTinyBadge(it.name.take(6), colorScheme.secondaryContainer, colorScheme.onSecondaryContainer) }
                    }
                    FilledTonalButton(onClick = onOpenFollowingUsers, shape = CircleShape, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), modifier = Modifier.height(30.dp)) {
                        Text("管理", style = typography.labelSmall)
                    }
                }
            }

            else -> {
                if (pinned.isEmpty()) {
                    Surface(shape = RoundedCornerShape(14.dp), color = colorScheme.surfaceContainerHigh.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth().weight(1f)) {
                        Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.CenterStart) {
                            Text("在画师主页置顶常看创作者后，这里会直接展示快捷入口。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        pinned.take(if (scope.isExpanded) 5 else 3).forEach { author ->
                            Surface(shape = RoundedCornerShape(12.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PtiloAuthorAvatar(author.avatarUrl, author.name, settings, size = 24.dp)
                                    Text(author.name, style = typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                FilledTonalButton(onClick = onOpenFollowingUsers, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(34.dp)) {
                    Text("查看全部关注画师", style = typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun MeCountActionPill(
    icon: DrawableResource,
    label: String,
    count: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = containerColor, contentColor = contentColor, modifier = modifier.height(54.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp))
            Column(verticalArrangement = Arrangement.Center) {
                Text(count.toString(), style = typography.titleMedium, maxLines = 1)
                Text(label, style = typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun MeSelectablePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        contentColor = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        border = if (selected) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)) else null,
        modifier = modifier.height(30.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(text, style = typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun MeTonalToggleCard(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = RoundedCornerShape(16.dp),
        color = if (checked) colorScheme.primaryContainer.copy(alpha = 0.55f) else colorScheme.surfaceContainerHigh,
        border = if (checked) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.5f)) else null,
        modifier = modifier
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = typography.labelMedium, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Surface(shape = CircleShape, color = if (checked) colorScheme.primary else colorScheme.outlineVariant, modifier = Modifier.size(width = 30.dp, height = 18.dp)) {
                Box(contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart, modifier = Modifier.fillMaxSize().padding(2.dp)) {
                    Surface(shape = CircleShape, color = if (checked) colorScheme.onPrimary else colorScheme.surface, modifier = Modifier.size(14.dp)) {}
                }
            }
        }
    }
}

@Composable
internal fun MeTinyBadge(text: String, containerColor: Color, contentColor: Color, modifier: Modifier = Modifier) {
    Surface(shape = CircleShape, color = containerColor, contentColor = contentColor, modifier = modifier) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) {
            Text(text, style = typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MeCompactActionButton(icon: DrawableResource, label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, shape = CircleShape, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.height(30.dp)) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = typography.labelSmall)
    }
}

@Composable
private fun MeMiniMetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(14.dp), color = colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center) {
            Text(value, style = typography.titleMedium, color = colorScheme.primary, maxLines = 1)
            Text(label, style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun MeRatioBarRow(label: String, count: Int, total: Int, barColor: Color) {
    val ratio = (count.toFloat() / total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
            Text("$count", style = typography.labelSmall, color = colorScheme.onSurface)
        }
        LinearProgressIndicator(progress = { ratio }, color = barColor, trackColor = colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape))
    }
}
