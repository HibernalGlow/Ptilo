package org.nsh07.pomodoro.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.LocalPtiloUpdateSettings
import org.nsh07.pomodoro.ui.PtiloConnectedTabGroup
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetGrid
import org.nsh07.pomodoro.ui.widgets.defaultWidgetColumnsForTier
import org.nsh07.pomodoro.ui.widgets.resolveWidgetBoard
import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.domain.PtiloWidgetBoardIds
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.WidgetBoardLayout
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.statistics.StatisticsRange
import org.ptilo.plugins.api.PluginStatsContext
import org.ptilo.plugins.host.ContributedStatsWidget
import org.ptilo.plugins.host.PtiloPluginHost

private enum class StatsSubTab(val title: String, val sectionKey: String) {
    OVERVIEW("总览", "overview"),
    BROWSING("浏览", "browsing"),
    INTERESTS("兴趣", "interests"),
    DISCOVERY("发现", "discovery"),
    LIBRARY("图库", "library")
}

@Composable
fun PtiloStatisticsPage(
    accountId: Long?,
    windowTier: PtiloWindowTier,
    bottomPadding: Dp,
    onSearchTag: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    statisticsUseCases: StatisticsUseCases = koinInject(),
    pluginHost: PtiloPluginHost = koinInject(),
    settingsRepository: SettingsRepository = koinInject()
) {
    var range by remember { mutableStateOf(StatisticsRange.DAYS_30) }
    var subTab by remember { mutableStateOf(StatsSubTab.OVERVIEW) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showCleanDialog by remember { mutableStateOf(false) }
    val updateSettingsLocal = LocalPtiloUpdateSettings.current
    var localSettings by remember { mutableStateOf(settingsRepository.load()) }
    val savedBoard = localSettings.ptiloExtensions.widgetBoards[PtiloWidgetBoardIds.STATS]
    var statsPlacements by remember(savedBoard) {
        mutableStateOf(resolveWidgetBoard(savedBoard, DEFAULT_STATS_WIDGET_PLACEMENTS))
    }
    var isStatsEditing by remember { mutableStateOf(false) }

    fun persistStatsBoard(nextItems: List<WidgetPlacement>) {
        val nextBoards = localSettings.ptiloExtensions.widgetBoards + (PtiloWidgetBoardIds.STATS to WidgetBoardLayout(nextItems))
        val updated = localSettings.copy(
            ptiloExtensions = localSettings.ptiloExtensions.copy(widgetBoards = nextBoards)
        )
        localSettings = updated
        if (updateSettingsLocal != null) updateSettingsLocal(updated)
        else settingsRepository.save(updated)
    }

    val imported by importedStatisticsRevision.collectAsState()
    val resolvedAccountId = accountId ?: 0L
    val snapshot = remember(resolvedAccountId, range, refreshTick, imported) {
        statisticsUseCases.getSnapshot(range = range, accountId = resolvedAccountId)
    }

    var pluginWidgets by remember { mutableStateOf<List<ContributedStatsWidget>>(emptyList()) }
    LaunchedEffect(resolvedAccountId, range, refreshTick, imported) {
        val ctx = PluginStatsContext(
            accountId = resolvedAccountId,
            range = range.name,
            totalViews = snapshot.overview.totalViews,
            totalBookmarks = snapshot.overview.totalBookmarks,
            totalDownloads = snapshot.overview.totalDownloads,
            topTags = snapshot.topTagsByViews.take(10).map { it.tag },
            topAuthors = snapshot.topArtistsByViews.take(10).map { it.authorName }
        )
        pluginWidgets = runCatching { pluginHost.listStatsWidgets(ctx) }.getOrDefault(emptyList())
    }

    val isPhone = windowTier == PtiloWindowTier.PHONE
    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 14.dp
        PtiloWindowTier.TABLET -> 20.dp
        PtiloWindowTier.DESKTOP -> 28.dp
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = horizontalPad,
                end = horizontalPad,
                top = 12.dp,
                bottom = bottomPadding + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxHeight().widthIn(max = 1080.dp).fillMaxWidth()
        ) {
            // 顶部标题 + 时间范围筛选 + 导出/清理操作
            item(key = "stats_header") {
                @OptIn(ExperimentalLayoutApi::class)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val exportActions: @Composable () -> Unit = {
                        FilledTonalButton(
                            onClick = {
                                val fs = defaultPlatformFileSystem()
                                val dir = fs.ensureDirectory(fs.defaultDownloadsDir())
                                val path = fs.joinPath(dir, "ptilo-stats-${resolvedAccountId}.csv")
                                fs.writeText(path, statisticsUseCases.exportEventsCsv(resolvedAccountId))
                                onShowMessage("已导出 CSV：$path")
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("导出 CSV", style = typography.labelMedium, maxLines = 1, softWrap = false) }

                        FilledTonalButton(
                            onClick = {
                                val fs = defaultPlatformFileSystem()
                                val dir = fs.ensureDirectory(fs.defaultDownloadsDir())
                                val path = fs.joinPath(dir, "ptilo-stats-${resolvedAccountId}.json")
                                fs.writeText(path, statisticsUseCases.exportEventsJson(resolvedAccountId))
                                onShowMessage("已导出 JSON：$path")
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("导出 JSON", style = typography.labelMedium, maxLines = 1, softWrap = false) }

                        OutlinedButton(
                            onClick = { showCleanDialog = true },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("清理", style = typography.labelMedium, maxLines = 1, softWrap = false) }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val stackActions = maxWidth < 520.dp
                        if (stackActions) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "数据中心 · Statistics",
                                        style = typography.headlineSmallEmphasized,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "本地优先行为分析 · 账号 ${if (resolvedAccountId > 0L) "#$resolvedAccountId" else "访客"}",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    exportActions()
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "数据中心 · Statistics",
                                        style = typography.headlineSmallEmphasized,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "本地优先行为分析 · 账号 ${if (resolvedAccountId > 0L) "#$resolvedAccountId" else "访客"}",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    exportActions()
                                }
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatisticsRange.entries.forEach { item ->
                            FilterChip(
                                selected = range == item,
                                onClick = { range = item },
                                label = { Text(item.displayName, style = typography.labelSmall, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }

            // 分类 Tab 切换（总览 / 浏览 / 兴趣 / 发现 / 图库）
            if (accountId != null) item(key = "preset_statistics") { PresetStatisticsCard(accountId) }

            item(key = "stats_tabs") {
                PtiloConnectedTabGroup(
                    items = StatsSubTab.entries,
                    selectedItem = subTab,
                    label = { it.title },
                    onSelect = { subTab = it },
                    fillWidth = !isPhone,
                    scrollable = isPhone
                )
            }

            item(key = "stats_tab_content") {
                val sectionWidgets = pluginWidgets.filter {
                    it.spec.section.equals(subTab.sectionKey, ignoreCase = true) ||
                        it.spec.section.equals("all", ignoreCase = true)
                }
                val motion = motionScheme
                AnimatedContent(
                    targetState = subTab,
                    transitionSpec = {
                        (fadeIn(animationSpec = motion.defaultEffectsSpec()) +
                            slideInVertically(animationSpec = motion.defaultSpatialSpec()) { it / 14 }) togetherWith
                            fadeOut(animationSpec = motion.fastEffectsSpec())
                    },
                    label = "stats_tab_content"
                ) { tab ->
                    when (tab) {
                        StatsSubTab.OVERVIEW -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            val statsDescriptors = remember(snapshot, range, refreshTick) {
                                buildStatsWidgetDescriptors(
                                    snapshot = snapshot,
                                    onSearchTag = onSearchTag,
                                    onJumpTab = { idx -> subTab = StatsSubTab.entries[idx.coerceIn(0, StatsSubTab.entries.lastIndex)] }
                                )
                            }
                            PtiloWidgetGrid(
                                placements = statsPlacements,
                                descriptors = statsDescriptors,
                                columns = defaultWidgetColumnsForTier(windowTier),
                                isEditing = isStatsEditing,
                                onEditingChange = { isStatsEditing = it },
                                onPlacementsChange = { next, persist ->
                                    statsPlacements = next
                                    if (persist) persistStatsBoard(next)
                                },
                                onResetDefault = {
                                    statsPlacements = DEFAULT_STATS_WIDGET_PLACEMENTS
                                    persistStatsBoard(DEFAULT_STATS_WIDGET_PLACEMENTS)
                                },
                                cellHeight = if (isPhone) 136.dp else 152.dp,
                                spacing = if (isPhone) 10.dp else 12.dp,
                                headerTitle = "数据中心小组件"
                            )
                            sectionWidgets.forEach { PtiloPluginStatsWidgetCard(it) }
                        }
                        StatsSubTab.BROWSING -> StatsBrowsingTab(snapshot, sectionWidgets)
                        StatsSubTab.INTERESTS -> StatsInterestsTab(snapshot, sectionWidgets, onSearchTag)
                        StatsSubTab.DISCOVERY -> StatsDiscoveryTab(snapshot, sectionWidgets)
                        StatsSubTab.LIBRARY -> StatsLibraryTab(snapshot, sectionWidgets)
                    }
                }
            }
        }
    }

    if (showCleanDialog) {
        AlertDialog(
            onDismissRequest = { showCleanDialog = false },
            title = { Text("清理本地统计事件") },
            text = { Text("仅清理当前账号的本地行为记录（不会影响 Pixiv 账号收藏或已下载文件）。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val removed = statisticsUseCases.pruneOldEvents(90, resolvedAccountId)
                        showCleanDialog = false
                        refreshTick++
                        onShowMessage("已清理 90 天前记录（$removed 条）")
                    }
                ) { Text("清理 90 天前") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            val removed = statisticsUseCases.clearAllEvents(resolvedAccountId)
                            showCleanDialog = false
                            refreshTick++
                            onShowMessage("已清空统计记录（$removed 条）")
                        }
                    ) { Text("全部清空", color = colorScheme.error) }
                    TextButton(onClick = { showCleanDialog = false }) { Text("取消") }
                }
            }
        )
    }
}

@Composable
private fun OverviewMetricCard(
    title: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = shapes.largeIncreased,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
            Text(value, style = typography.headlineMediumEmphasized, color = colorScheme.primary, maxLines = 1)
            Text(caption, style = typography.labelSmall, color = colorScheme.outline, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Preview(name = "Statistics metric cards")
@Composable
private fun PtiloStatisticsMetricCardsPreview() {
    TomatoTheme {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OverviewMetricCard("浏览作品", "78", "独立 64 件", Modifier.weight(1f))
                    OverviewMetricCard("收藏作品", "0", "取消 0 次", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OverviewMetricCard("浏览画师", "52", "标签 279 个", Modifier.weight(1f))
                    OverviewMetricCard("下载作品", "0", "0 B", Modifier.weight(1f))
                }
            }
        }
    }
}
