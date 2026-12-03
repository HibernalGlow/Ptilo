package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelCard
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restart

private enum class DownloadViewMode(val label: String) {
    CARDS("任务卡片"),
    GALLERY("作品画廊")
}

private enum class DownloadTypeFilter(val label: String) {
    ALL("全部类型"),
    ILLUST("插画"),
    NOVEL("小说")
}

private enum class DownloadSourceTab(val label: String) {
    PIXIV("Pixiv"),
    BOORU("Booru")
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun DownloadsPage(
    tasks: List<DownloadTaskDto>,
    settings: PtiloSettings,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onCancel: (String) -> Unit,
    onOpenFolder: () -> Unit,
    windowTier: PtiloWindowTier = PtiloWindowTier.DESKTOP,
    selectedIllustId: Long? = null,
    onRetry: (String?) -> Unit = {},
    onPause: (String) -> Unit = {},
    onResume: (String) -> Unit = {},
    onOpenIllust: (DownloadTaskDto) -> Unit = {},
    onOpenNovel: (DownloadTaskDto) -> Unit = {},
    onPauseAll: (() -> Unit)? = null,
    onResumeAll: (() -> Unit)? = null,
    onClearCompleted: (() -> Unit)? = null,
    onExportLinks: (() -> Unit)? = null,
    onOpenNovelMerge: (() -> Unit)? = null
) {
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
    val orderedFilters = remember(settings.tabOrders) {
        resolveTabOrder(settings, PtiloTabGroups.DOWNLOAD_FILTER).map { key ->
            when (key) {
                "RUNNING" -> 1
                "COMPLETED" -> 2
                "FAILED" -> 3
                else -> 0
            }
        }
    }
    var filterIndex by remember { mutableIntStateOf(orderedFilters.firstOrNull() ?: 0) }
    var viewMode by remember { mutableStateOf(DownloadViewMode.CARDS) }
    var typeFilter by remember { mutableStateOf(DownloadTypeFilter.ALL) }
    var sourceTab by remember { mutableStateOf(DownloadSourceTab.PIXIV) }
    var searchQuery by remember { mutableStateOf("") }

    val booruSummary = org.nsh07.pomodoro.ui.booru.rememberBooruDownloadSummary(settings)
    val pixivRunning = tasks.count { it.state == "QUEUED" || it.state == "RUNNING" || it.state == "PAUSED" }
    val pixivPaused = tasks.count { it.state == "PAUSED" }
    val pixivCompleted = tasks.count { it.state == "COMPLETED" }
    val pixivFailed = tasks.count { it.state == "FAILED" || it.state == "CANCELLED" }
    val runningCount = if (sourceTab == DownloadSourceTab.BOORU) booruSummary.running else pixivRunning
    val completedCount = if (sourceTab == DownloadSourceTab.BOORU) booruSummary.completed else pixivCompleted
    val failedCount = if (sourceTab == DownloadSourceTab.BOORU) booruSummary.failed else pixivFailed
    val activeTotalCount = if (sourceTab == DownloadSourceTab.BOORU) booruSummary.total else tasks.size
    val hasIllusts = tasks.any { !it.isNovelTask() }
    val hasNovels = tasks.any { it.isNovelTask() }

    val filteredTasks = remember(tasks, filterIndex, typeFilter, searchQuery) {
        val byState = when (filterIndex) {
            1 -> tasks.filter { it.state == "QUEUED" || it.state == "RUNNING" || it.state == "PAUSED" }
            2 -> tasks.filter { it.state == "COMPLETED" }
            3 -> tasks.filter { it.state == "FAILED" || it.state == "CANCELLED" }
            else -> tasks
        }
        val byType = when (typeFilter) {
            DownloadTypeFilter.ALL -> byState
            DownloadTypeFilter.ILLUST -> byState.filterNot { it.isNovelTask() }
            DownloadTypeFilter.NOVEL -> byState.filter { it.isNovelTask() }
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) byType else byType.filter { task ->
            task.title.contains(q, ignoreCase = true) ||
                task.authorName.contains(q, ignoreCase = true) ||
                task.workId.toString().contains(q)
        }
    }

    val thumbnailMap = remember(filteredTasks) {
        filteredTasks.associate { it.taskId to resolveDownloadThumbnailUrl(it) }
    }

    LaunchedEffect(thumbnailMap, settings) {
        PtiloDesktopImageCache.prefetch(thumbnailMap.values.filter { it.isNotBlank() }, settings, maxCount = 24)
    }

    PtiloScrollAwayHeader(
        // 桌面档同样让页头随内容滚走：固定页头会把列表锁在自己的区域里滚动。
        enabled = true,
        resetKey = Triple(filterIndex, typeFilter, viewMode),
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = if (isPhone) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (isPhone) 8.dp else 12.dp)
        ) {
        // 顶部标题与操作栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PtiloTomatoSectionTitle(
                    title = "下载中心",
                    style = typography.headlineSmallEmphasized,
                    accentRole = ExpressiveShapeRole.HERO_DECOR,
                    accentGroupKey = "downloads_page_title",
                    accentIndex = 3,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(shape = RoundedCornerShape(10.dp), color = colorScheme.secondaryContainer) {
                    val badgeText = if (sourceTab == DownloadSourceTab.BOORU) {
                        "Booru ${booruSummary.total}"
                    } else {
                        "${filteredTasks.size}/${tasks.size}"
                    }
                    Text(
                        text = badgeText,
                        style = typography.labelMedium,
                        color = colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isPhone && tasks.isNotEmpty()) {
                    PtiloConnectedTabGroup(
                        items = DownloadViewMode.entries,
                        selectedItem = viewMode,
                        label = { it.label },
                        onSelect = { viewMode = it }
                    )
                }
                PtiloExpressiveActionGroup {
                    if (isPhone && tasks.isNotEmpty()) {
                        PtiloExpressiveIconAction(
                            icon = if (viewMode == DownloadViewMode.CARDS) Res.drawable.palette else Res.drawable.download,
                            contentDescription = if (viewMode == DownloadViewMode.CARDS) "切换作品画廊" else "切换任务卡片",
                            tooltipText = if (viewMode == DownloadViewMode.CARDS) "切换作品画廊" else "切换任务卡片",
                            selected = viewMode == DownloadViewMode.GALLERY,
                            size = 42.dp,
                            morphGroupKey = "downloads_actions",
                            morphIndex = 0,
                            onClick = {
                                viewMode = if (viewMode == DownloadViewMode.CARDS) DownloadViewMode.GALLERY else DownloadViewMode.CARDS
                            }
                        )
                    }
                    if (failedCount > 0 && isPhone) {
                        PtiloExpressiveIconAction(
                            icon = Res.drawable.restart,
                            contentDescription = "全部重试",
                            tooltipText = "全部重试",
                            size = 42.dp,
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer,
                            morphGroupKey = "downloads_actions",
                            morphIndex = 1,
                            onClick = { onRetry(null) }
                        )
                    }
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.refresh,
                        contentDescription = "刷新",
                        tooltipText = "刷新下载列表",
                        size = 42.dp,
                        morphGroupKey = "downloads_actions",
                        morphIndex = 2,
                        onClick = onRefresh
                    )
                    if (isPhone) {
                        PtiloExpressiveIconAction(
                            icon = Res.drawable.folder,
                            contentDescription = "打开下载目录",
                            tooltipText = "打开下载目录",
                            size = 42.dp,
                            morphGroupKey = "downloads_actions",
                            morphIndex = 3,
                            onClick = onOpenFolder
                        )
                    }
                }
                if (failedCount > 0 && !isPhone) {
                    FilledTonalButton(
                        onClick = { onRetry(null) },
                        shape = shapes.medium,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer
                        )
                    ) {
                        Icon(painterResource(Res.drawable.restart), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("全部重试")
                    }
                }
                if (!isPhone) {
                    FilledTonalButton(onClick = onOpenFolder, shape = shapes.medium) {
                        Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("打开下载目录")
                    }
                }
            }
        }

        // Expressive 顶部三联统计卡片（手机端改为单行紧凑布局以保证列表首屏空间）
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (isPhone) 6.dp else 10.dp)) {
            DownloadMetricCard(
                label = "进行中",
                value = runningCount,
                containerColor = colorScheme.primaryContainer,
                contentColor = colorScheme.onPrimaryContainer,
                selected = filterIndex == 1,
                compact = isPhone,
                onClick = { filterIndex = if (filterIndex == 1) 0 else 1 },
                modifier = Modifier.weight(1f)
            )
            DownloadMetricCard(
                label = "已完成",
                value = completedCount,
                containerColor = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSecondaryContainer,
                selected = filterIndex == 2,
                compact = isPhone,
                onClick = { filterIndex = if (filterIndex == 2) 0 else 2 },
                modifier = Modifier.weight(1f)
            )
            DownloadMetricCard(
                label = if (isPhone) "失败" else "失败 / 取消",
                value = failedCount,
                containerColor = if (failedCount > 0) colorScheme.errorContainer else colorScheme.surfaceContainerHigh,
                contentColor = if (failedCount > 0) colorScheme.onErrorContainer else colorScheme.onSurfaceVariant,
                selected = filterIndex == 3,
                compact = isPhone,
                onClick = { filterIndex = if (filterIndex == 3) 0 else 3 },
                modifier = Modifier.weight(1f)
            )
        }

        // 状态与类型筛选行（手机端单行横向滚动不换行，桌面端保持 FlowRow）
        val filterTabsContent: @Composable () -> Unit = {
            PtiloConnectedTabGroup(
                items = orderedFilters,
                selectedItem = filterIndex,
                label = { targetFilter ->
                    when (targetFilter) {
                        1 -> "进行中 ($runningCount)"
                        2 -> "已完成 ($completedCount)"
                        3 -> "失败 ($failedCount)"
                        else -> "全部 ($activeTotalCount)"
                    }
                },
                onSelect = { filterIndex = it },
                scrollable = !isPhone,
                compact = isPhone
            )
            if (settings.ptiloExtensions.booru.enabled) {
                PtiloConnectedTabGroup(
                    items = DownloadSourceTab.entries,
                    selectedItem = sourceTab,
                    label = { tab ->
                        when (tab) {
                            DownloadSourceTab.PIXIV -> "Pixiv (${tasks.size})"
                            DownloadSourceTab.BOORU -> "Booru (${booruSummary.total})"
                        }
                    },
                    onSelect = { sourceTab = it },
                    checkedContainerColor = colorScheme.tertiaryContainer,
                    checkedContentColor = colorScheme.onTertiaryContainer,
                    compact = isPhone
                )
            }
            if (sourceTab == DownloadSourceTab.PIXIV && hasIllusts && hasNovels) {
                PtiloConnectedTabGroup(
                    items = DownloadTypeFilter.entries,
                    selectedItem = typeFilter,
                    label = { it.label },
                    onSelect = { typeFilter = it },
                    checkedContainerColor = colorScheme.secondaryContainer,
                    checkedContentColor = colorScheme.onSecondaryContainer,
                    compact = isPhone
                )
            }
        }
        if (isPhone) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { filterTabsContent() }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) { filterTabsContent() }
        }

        // Shaft 风格队列工具条 + 任务搜索 + 跨系列小说合并工坊入口
        if (sourceTab == DownloadSourceTab.PIXIV) {
            val hasQueueActions = onPauseAll != null || onResumeAll != null || onExportLinks != null ||
                onClearCompleted != null || onOpenNovelMerge != null
            if (hasQueueActions) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onOpenNovelMerge != null && hasNovels) {
                        AssistChip(
                            onClick = onOpenNovelMerge,
                            label = { Text("跨系列小说合并", style = typography.labelMedium) }
                        )
                    }
                    if (onPauseAll != null && pixivRunning > pixivPaused) {
                        AssistChip(
                            onClick = onPauseAll,
                            label = { Text("全部暂停", style = typography.labelMedium) }
                        )
                    }
                    if (onResumeAll != null && pixivPaused > 0) {
                        AssistChip(
                            onClick = onResumeAll,
                            label = { Text("全部继续 ($pixivPaused)", style = typography.labelMedium) }
                        )
                    }
                    if (onExportLinks != null && tasks.isNotEmpty()) {
                        AssistChip(
                            onClick = onExportLinks,
                            label = { Text("导出直链 .txt", style = typography.labelMedium) }
                        )
                    }
                    if (onClearCompleted != null && completedCount > 0) {
                        AssistChip(
                            onClick = onClearCompleted,
                            label = { Text("清理已完成", style = typography.labelMedium) }
                        )
                    }
                }
            }
            if (tasks.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索下载任务（标题 / 作者 / 作品 ID）") },
                    singleLine = true,
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(painterResource(Res.drawable.clear), contentDescription = "清空搜索")
                            }
                        }
                    } else null,
                    shape = shapes.large,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        } // end header Column
        }, // end header slot
        content = {
            Box(Modifier.fillMaxSize()) {
        if (sourceTab == DownloadSourceTab.BOORU) {
            org.nsh07.pomodoro.ui.booru.PtiloBooruDownloadsPanel(
                settings = settings,
                filterIndex = filterIndex,
                bottomPadding = bottomPadding,
                modifier = Modifier.fillMaxSize()
            )
        } else if (filteredTasks.isEmpty()) {
            ExpressiveEmptyCard(
                title = if (tasks.isEmpty()) "暂无下载任务" else "当前筛选下无任务",
                subtitle = if (tasks.isEmpty()) {
                    "通过图形界面或命令行 `ptilo download` 下载的插画与小说都会实时同步在此。"
                } else {
                    "尝试切换状态筛选或重置为「全部」查看所有下载记录。"
                },
                actionLabel = if (tasks.isNotEmpty()) "查看全部" else null,
                onAction = {
                    filterIndex = 0
                    typeFilter = DownloadTypeFilter.ALL
                }
            )
        } else {
            val motion = motionScheme
            AnimatedContent(
                targetState = viewMode,
                transitionSpec = {
                    fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                },
                label = "downloads_view_mode",
                modifier = Modifier.fillMaxSize()
            ) { currentMode ->
                when (currentMode) {
                    DownloadViewMode.CARDS -> {
                        LazyVerticalGrid(
                            columns = if (isPhone) GridCells.Fixed(1) else GridCells.Adaptive(minSize = 360.dp),
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredTasks, key = { it.taskId }) { task ->
                                val thumbUrl = thumbnailMap[task.taskId].orEmpty()
                                DownloadTaskExpressiveCard(
                                    task = task,
                                    thumbnailUrl = thumbUrl,
                                    settings = settings,
                                    selected = !task.isNovelTask() && task.workId == selectedIllustId,
                                    onOpen = {
                                        if (task.isNovelTask()) onOpenNovel(task) else onOpenIllust(task)
                                    },
                                    onCancel = { onCancel(task.taskId) },
                                    onRetry = { onRetry(task.taskId) },
                                    onPause = { onPause(task.taskId) },
                                    onResume = { onResume(task.taskId) }
                                )
                            }
                        }
                    }
                    DownloadViewMode.GALLERY -> {
                        val gridMinDp = when (windowTier) {
                            PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
                            PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
                            PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
                        }
                        val spacing = when (windowTier) {
                            PtiloWindowTier.PHONE -> 8.dp
                            PtiloWindowTier.TABLET -> 10.dp
                            PtiloWindowTier.DESKTOP -> 12.dp
                        }
                        val illustTasks = filteredTasks.filterNot { it.isNovelTask() }
                        val novelTasks = filteredTasks.filter { it.isNovelTask() }

                        PtiloSafeLazyVerticalStaggeredGrid(
                            minCellWidth = gridMinDp,
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            horizontalSpacing = spacing,
                            verticalItemSpacing = spacing,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(illustTasks, key = { "gal_ill_${it.taskId}" }) { task ->
                                val thumbUrl = thumbnailMap[task.taskId].orEmpty()
                                val illust = remember(task, thumbUrl) { task.toIllustSummary(thumbUrl) }
                                Box(
                                    Modifier.animateItem(
                                        fadeInSpec = motion.fastEffectsSpec(),
                                        placementSpec = motion.defaultSpatialSpec(),
                                        fadeOutSpec = motion.fastEffectsSpec()
                                    )
                                ) {
                                    PtiloIllustMasonryCard(
                                        illust = illust,
                                        settings = settings,
                                        selected = illust.id == selectedIllustId,
                                        onClick = { onOpenIllust(task) },
                                        onDownload = { onRetry(task.taskId) }
                                    )
                                    if (task.state != "COMPLETED") {
                                        DownloadGalleryOverlayBadge(
                                            task = task,
                                            onCancel = { onCancel(task.taskId) },
                                            onRetry = { onRetry(task.taskId) },
                                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                                        )
                                    }
                                }
                            }
                            if (novelTasks.isNotEmpty()) {
                                item(key = "gal_novel_header", span = StaggeredGridItemSpan.FullLine) {
                                    Text(
                                        text = "已下载小说 (${novelTasks.size})",
                                        style = typography.titleMediumEmphasized,
                                        color = colorScheme.onSurface,
                                        modifier = Modifier.padding(top = if (illustTasks.isNotEmpty()) 8.dp else 0.dp, bottom = 2.dp)
                                    )
                                }
                                items(novelTasks, key = { "gal_nov_${it.taskId}" }, span = { StaggeredGridItemSpan.FullLine }) { task ->
                                    val entry = remember(task) { task.toNovelFeedEntry() }
                                    PtiloNovelCard(
                                        entry = entry,
                                        onOpen = { onOpenNovel(task) },
                                        settings = settings
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
            } // end content Box
        } // end content slot
    ) // end PtiloScrollAwayHeader
}

@Composable
private fun DownloadTaskExpressiveCard(
    task: DownloadTaskDto,
    thumbnailUrl: String,
    settings: PtiloSettings,
    selected: Boolean,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onPause: () -> Unit = {},
    onResume: () -> Unit = {}
) {
    val isNovel = task.isNovelTask()
    val isRunning = task.state == "RUNNING" || task.state == "QUEUED"
    val isFailedOrCancelled = task.state == "FAILED" || task.state == "CANCELLED"
    val progress = if (task.totalBytes > 0L) {
        (task.downloadedBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val containerColor by animateColorAsState(
        targetValue = when {
            selected -> colorScheme.primaryContainer.copy(alpha = 0.48f)
            else -> colorScheme.surfaceContainerLow
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "download_card_bg"
    )
    val formatLabel = remember(task) {
        task.files.firstOrNull()?.format?.uppercase()
            ?: task.destFilePath.substringAfterLast('.', "").uppercase().takeIf { it.length in 2..5 }
            ?: if (isNovel) "TXT" else "IMG"
    }

    Surface(
        onClick = onOpen,
        shape = shapes.largeIncreased,
        color = containerColor,
        tonalElevation = 1.dp,
        border = if (selected) BorderStroke(1.5.dp, colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 缩略图 / 小说封面预览区
            Box(
                modifier = Modifier
                    .width(82.dp)
                    .height(104.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isNovel) colorScheme.tertiaryContainer else colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnailUrl.isNotBlank()) {
                    PtiloAsyncImage(
                        url = thumbnailUrl,
                        settings = settings,
                        contentDescription = task.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        painter = painterResource(if (isNovel) Res.drawable.mobile_text else Res.drawable.download),
                        contentDescription = null,
                        tint = if (isNovel) colorScheme.onTertiaryContainer else colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp)
                ) {
                    Text(
                        text = formatLabel,
                        style = typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = task.title.ifBlank { "作品 #${task.workId}" },
                        style = typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    DownloadStatePill(state = task.state)
                }

                val metaLine = buildList {
                    if (task.authorName.isNotBlank()) add(task.authorName)
                    add("#${task.workId}")
                    add("${formatDownloadBytes(task.downloadedBytes)} / ${formatDownloadBytes(task.totalBytes.coerceAtLeast(task.downloadedBytes))}")
                }.joinToString(" · ")
                Text(
                    text = metaLine,
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (task.destFilePath.isNotBlank()) {
                    Text(
                        text = task.destFilePath,
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.StartEllipsis
                    )
                }

                if (isRunning) {
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().semantics {
                            contentDescription = "下载进度 ${(progress * 100).toInt()}%"
                        }
                    )
                }

                task.errorMessage?.takeIf { it.isNotBlank() && task.state == "FAILED" }?.let { err ->
                    Text(
                        text = err,
                        style = typography.labelSmall,
                        color = colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (task.state == "COMPLETED" && task.destFilePath.isNotBlank()) {
                        val fs = defaultPlatformFileSystem()
                        val parent = fs.parentPath(task.destFilePath)
                        if (!parent.isNullOrBlank()) {
                            TextButton(
                                onClick = { openPtiloLocalDirectory(parent) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("打开目录")
                            }
                        }
                    }
                    TextButton(
                        onClick = onOpen,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(if (isNovel) "阅读小说" else "查看作品")
                    }
                    when {
                        isRunning -> {
                            OutlinedButton(
                                onClick = onPause,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("暂停", style = typography.labelMedium)
                            }
                            FilledTonalButton(
                                onClick = onCancel,
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.errorContainer,
                                    contentColor = colorScheme.onErrorContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("取消", style = typography.labelMedium)
                            }
                        }
                        task.state == "PAUSED" -> {
                            FilledTonalButton(
                                onClick = onResume,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("继续", style = typography.labelMedium)
                            }
                        }
                        isFailedOrCancelled -> {
                            FilledTonalButton(
                                onClick = onRetry,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(painterResource(Res.drawable.restart), contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("重试", style = typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadStatePill(state: String) {
    val (label, bg, fg) = when (state) {
        "RUNNING" -> Triple("下载中", colorScheme.primaryContainer, colorScheme.onPrimaryContainer)
        "QUEUED" -> Triple("排队中", colorScheme.primaryContainer.copy(alpha = 0.72f), colorScheme.onPrimaryContainer)
        "PAUSED" -> Triple("已暂停", colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer)
        "COMPLETED" -> Triple("已完成", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
        "FAILED" -> Triple("失败", colorScheme.errorContainer, colorScheme.onErrorContainer)
        "CANCELLED" -> Triple("已取消", colorScheme.surfaceContainerHighest, colorScheme.onSurfaceVariant)
        else -> Triple(state, colorScheme.surfaceContainerHighest, colorScheme.onSurfaceVariant)
    }
    Surface(shape = CircleShape, color = bg) {
        Text(
            text = label,
            style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun DownloadGalleryOverlayBadge(
    task: DownloadTaskDto,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRunning = task.state == "RUNNING" || task.state == "QUEUED"
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        DownloadStatePill(state = task.state)
        FilledTonalIconButton(
            onClick = if (isRunning) onCancel else onRetry,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                painterResource(if (isRunning) Res.drawable.clear else Res.drawable.restart),
                contentDescription = if (isRunning) "取消" else "重试",
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
internal fun DownloadMetricCard(
    label: String,
    value: Int,
    containerColor: Color,
    contentColor: Color,
    selected: Boolean = false,
    compact: Boolean = false,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = if (compact) shapes.large else shapes.largeIncreased,
        color = containerColor,
        border = if (selected) BorderStroke(1.5.dp, contentColor.copy(alpha = 0.65f)) else null,
        modifier = modifier
    ) {
        if (compact) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = typography.labelMedium,
                    color = contentColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value.toString(),
                    style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = contentColor,
                    maxLines = 1
                )
            }
        } else {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = typography.labelMedium,
                    color = contentColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value.toString(),
                    style = typography.headlineMediumEmphasized,
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

private fun DownloadTaskDto.isNovelTask(): Boolean = workType.equals("novel", ignoreCase = true)

private fun resolveDownloadThumbnailUrl(task: DownloadTaskDto): String {
    if (!task.isNovelTask() && task.state == "COMPLETED") {
        val fs = defaultPlatformFileSystem()
        val imageExts = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
        val candidatePath = task.files
            .firstOrNull { it.format.lowercase() in imageExts }?.path
            ?: task.destFilePath.takeIf { path ->
                path.isNotBlank() && path.substringAfterLast('.', "").lowercase() in imageExts
            }
        if (!candidatePath.isNullOrBlank() && fs.exists(candidatePath) && fs.fileSize(candidatePath) > 0L) {
            return "file://$candidatePath"
        }
    }
    return task.sourceUrl
}

internal fun DownloadTaskDto.toIllustSummary(previewUrlOverride: String = sourceUrl): IllustSummaryDto = IllustSummaryDto(
    id = workId,
    title = title.ifBlank { "作品 #$workId" },
    authorId = 0L,
    authorName = authorName,
    width = 0,
    height = 0,
    pageCount = files.count { it.format.lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif") }.coerceAtLeast(1),
    totalBookmarks = 0,
    totalViews = 0,
    isBookmarked = false,
    isAi = false,
    isR18 = false,
    tags = emptyList(),
    previewUrl = previewUrlOverride.ifBlank { sourceUrl },
    type = workType.ifBlank { "illust" }
)

internal fun DownloadTaskDto.toNovelFeedEntry(): NovelFeedEntry = NovelFeedEntry(
    novel = NovelSummaryDto(
        id = workId,
        title = title.ifBlank { "小说 #$workId" },
        authorId = 0L,
        authorName = authorName,
        textLength = 0,
        totalBookmarks = 0,
        isBookmarked = false,
        tags = emptyList(),
        coverUrl = sourceUrl
    )
)

private fun formatDownloadBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> {
        val mbTenths = (bytes * 10L) / (1024L * 1024L)
        "${mbTenths / 10}.${mbTenths % 10} MB"
    }
    else -> "${bytes / 1024L} KB"
}
