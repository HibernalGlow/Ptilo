package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.view_day

enum class MeSubDestination(val title: String) {
    ROOT("我的"),
    LIBRARY("收藏与历史"),
    NOVELS("小说工作区"),
    DOWNLOADS("下载中心"),
    SETTINGS("设置与定制")
}

/**
 * 对齐 Pixiv-Shaft「我的 (MeFragment / 侧栏)」页面并采用 Material 3 Expressive 层次：
 * - 顶部个人账号 Hero 卡片 + 快捷统计入口（收藏 / 历史 / 下载）；
 * - 个人内容与工具、个性化与系统设置两组 SegmentedListItem 分段卡片（统一 24dp 图标）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMePage(
    authStatus: AuthStatusDto?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    bookmarkCount: Int,
    historyCount: Int,
    taskCount: Int,
    bottomPadding: Dp,
    onOpenAuth: () -> Unit,
    onOpenPersonalProfile: () -> Unit,
    onOpenFollowingUsers: () -> Unit,
    onNavigateSub: (MeSubDestination) -> Unit,
    onOpenCardCustomize: () -> Unit,
    onOpenDockCustomize: () -> Unit
) {
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val horizontalPad = if (isPhone) 12.dp else 24.dp
    val activeAccount = authStatus?.activeAccount

    LazyColumn(
        contentPadding = PaddingValues(
            start = horizontalPad,
            end = horizontalPad,
            top = 8.dp,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. 个人账号 Hero 卡片 + 3 项 Expressive 快捷统计胶囊
        item {
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = rememberRoleMorphShape(ExpressiveShapeRole.AVATAR, groupKey = "me_avatar", index = 0),
                            color = colorScheme.primaryContainer,
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painterResource(Res.drawable.pfp),
                                    contentDescription = null,
                                    tint = colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = activeAccount?.userName ?: "未登录 Pixiv 账号",
                                style = typography.titleMediumEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (activeAccount != null) {
                                    "@${activeAccount.userAccount} · UID ${activeAccount.userId}"
                                } else {
                                    "与桌面端 / CLI 共用多账号登录态"
                                },
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (activeAccount != null) {
                                FilledTonalButton(
                                    onClick = onOpenPersonalProfile,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text("主页")
                                }
                            }
                            Button(
                                onClick = onOpenAuth,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(if (activeAccount != null) "切换" else "登录")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MeQuickStatTile(
                            label = "收藏",
                            value = bookmarkCount.toString(),
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigateSub(MeSubDestination.LIBRARY) }
                        )
                        MeQuickStatTile(
                            label = "历史",
                            value = historyCount.toString(),
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigateSub(MeSubDestination.LIBRARY) }
                        )
                        MeQuickStatTile(
                            label = "下载",
                            value = taskCount.toString(),
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigateSub(MeSubDestination.DOWNLOADS) }
                        )
                    }
                }
            }
        }

        // 2. 核心内容入口（收藏与历史 / 小说 / 下载 / 关注画师）
        item {
            Text(
                "个人内容与工具",
                style = typography.titleSmallEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(Modifier.height(6.dp))
            val entries: List<Triple<DrawableResource, String, Pair<String, () -> Unit>>> = listOf(
                Triple(Res.drawable.view_day, "我的收藏 · 稍后再看 · 历史", "已收藏 $bookmarkCount · 历史 $historyCount" to { onNavigateSub(MeSubDestination.LIBRARY) }),
                Triple(Res.drawable.mobile_text, "小说工作区", "搜索小说、书签与本地 TXT 阅读器" to { onNavigateSub(MeSubDestination.NOVELS) }),
                Triple(Res.drawable.arrow_down, "下载管理", "当前任务 $taskCount · 队列与断点续传" to { onNavigateSub(MeSubDestination.DOWNLOADS) }),
                Triple(Res.drawable.pfp, "关注画师列表", "查看已关注画师与私密关注" to onOpenFollowingUsers)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                entries.forEachIndexed { idx, (icon, title, meta) ->
                    SegmentedListItem(
                        onClick = meta.second,
                        leadingContent = {
                            Icon(
                                painterResource(icon),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        content = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(meta.first, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingContent = { Text("›", style = typography.titleMedium, color = colorScheme.onSurfaceVariant) },
                        colors = listItemColors,
                        shapes = segmentedListItemShapes(idx, entries.size)
                    )
                }
            }
        }

        // 3. 个性化与系统设置（卡片、Dock、顶栏、主题、网络与插件）
        item {
            Text(
                "个性化与系统设置",
                style = typography.titleSmallEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(Modifier.height(6.dp))
            val settingEntries: List<Triple<DrawableResource, String, Pair<String, () -> Unit>>> = listOf(
                Triple(Res.drawable.grid_view, "插画卡片自定义", "${settings.cardAspectMode.displayName} · ${settings.cardInfoStyle.displayName}" to onOpenCardCustomize),
                Triple(Res.drawable.menu, "Dock 与 Tab 顺序", "${settings.dockStyle.displayName} · 独立入口与排序" to onOpenDockCustomize),
                Triple(Res.drawable.palette, "外观、主题、形状与顶栏", "Tomato 主题 · M3E 随机形状 · 标题栏定制" to { onNavigateSub(MeSubDestination.SETTINGS) }),
                Triple(Res.drawable.settings, "全部系统设置", "网络直连/图床 · 屏蔽管理 · 备份与下载路径" to { onNavigateSub(MeSubDestination.SETTINGS) })
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                settingEntries.forEachIndexed { idx, (icon, title, meta) ->
                    SegmentedListItem(
                        onClick = meta.second,
                        leadingContent = {
                            Icon(
                                painterResource(icon),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        content = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(meta.first, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingContent = { Text("›", style = typography.titleMedium, color = colorScheme.onSurfaceVariant) },
                        colors = listItemColors,
                        shapes = segmentedListItemShapes(idx, settingEntries.size)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MeQuickStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = shapes.large,
        color = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                maxLines = 1
            )
            Text(
                text = label,
                style = typography.labelMedium,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PtiloMeHostView(
    subDest: MeSubDestination,
    authStatus: AuthStatusDto?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    librarySubTab: LibrarySubTab,
    bookmarkItems: List<org.ptilo.core.contracts.IllustSummaryDto>,
    historyItems: List<org.ptilo.core.contracts.IllustSummaryDto>,
    tasks: List<org.ptilo.core.contracts.DownloadTaskDto>,
    selectedIllustId: Long?,
    libraryLoading: Boolean,
    libraryError: String?,
    bottomPadding: Dp,
    pixivUseCases: org.ptilo.core.application.PixivUseCases,
    onOpenAuth: () -> Unit,
    onOpenPersonalProfile: () -> Unit,
    onOpenFollowingUsers: () -> Unit,
    onNavigateSub: (MeSubDestination) -> Unit,
    onOpenCardCustomize: () -> Unit,
    onOpenDockCustomize: () -> Unit,
    onSelectLibrarySubTab: (LibrarySubTab) -> Unit,
    onRefreshLibrary: () -> Unit,
    onClearHistory: () -> Unit,
    onSelectIllust: (org.ptilo.core.contracts.IllustSummaryDto) -> Unit,
    onQuickDownload: (org.ptilo.core.contracts.IllustSummaryDto) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onShowMessage: (String) -> Unit,
    onRefreshTasks: () -> Unit,
    onCancelTask: (String) -> Unit,
    onOpenDownloadFolder: () -> Unit,
    renderSettingsPage: @Composable () -> Unit
) {
    when (subDest) {
        MeSubDestination.ROOT -> PtiloMePage(
            authStatus = authStatus,
            settings = settings,
            windowTier = windowTier,
            bookmarkCount = bookmarkItems.size,
            historyCount = historyItems.size,
            taskCount = tasks.size,
            bottomPadding = bottomPadding,
            onOpenAuth = onOpenAuth,
            onOpenPersonalProfile = onOpenPersonalProfile,
            onOpenFollowingUsers = onOpenFollowingUsers,
            onNavigateSub = onNavigateSub,
            onOpenCardCustomize = onOpenCardCustomize,
            onOpenDockCustomize = onOpenDockCustomize
        )
        MeSubDestination.LIBRARY -> PtiloLibraryPage(
            subTab = librarySubTab,
            bookmarkItems = bookmarkItems,
            historyItems = historyItems,
            selectedId = selectedIllustId,
            settings = settings,
            windowTier = windowTier,
            isLoading = libraryLoading,
            error = libraryError,
            isLoggedIn = authStatus?.authenticated == true,
            bottomPadding = bottomPadding,
            onSelectSubTab = onSelectLibrarySubTab,
            onRefresh = onRefreshLibrary,
            onClearHistory = onClearHistory,
            onOpenLogin = onOpenAuth,
            onOpenPersonalProfile = onOpenPersonalProfile,
            onOpenFollowingUsers = onOpenFollowingUsers,
            onSelectIllust = onSelectIllust,
            onQuickDownload = onQuickDownload
        )
        MeSubDestination.NOVELS -> PtiloNovelScreen(
            pixivUseCases = pixivUseCases,
            settings = settings,
            windowTier = windowTier,
            bottomPadding = bottomPadding,
            onUpdateSettings = onUpdateSettings,
            onOpenLogin = onOpenAuth,
            onShowMessage = onShowMessage
        )
        MeSubDestination.DOWNLOADS -> DownloadsPage(
            tasks = tasks,
            settings = settings,
            bottomPadding = bottomPadding,
            onRefresh = onRefreshTasks,
            onCancel = onCancelTask,
            onOpenFolder = onOpenDownloadFolder
        )
        MeSubDestination.SETTINGS -> renderSettingsPage()
    }
}
