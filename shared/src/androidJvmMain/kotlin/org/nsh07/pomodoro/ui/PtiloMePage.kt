package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.widgets.DEFAULT_ME_WIDGET_PLACEMENTS
import org.nsh07.pomodoro.ui.widgets.ME_COMPACT_TO_SQUARE_SPANS
import org.nsh07.pomodoro.ui.widgets.ME_STANDARD_SPANS
import org.nsh07.pomodoro.ui.widgets.MeWidgetIds
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetAccentRole
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetDescriptor
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetGrid
import org.nsh07.pomodoro.ui.widgets.defaultWidgetColumnsForTier
import org.nsh07.pomodoro.ui.widgets.resolveWidgetBoard
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.PtiloWidgetBoardIds
import org.ptilo.core.domain.WidgetBoardLayout
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.WidgetSpan
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.pfp

enum class MeSubDestination(val title: String) {
    ROOT("我的"),
    LIBRARY("收藏与历史"),
    QUICK_REVIEW("快速回顾 · Quick Review"),
    DOWNLOADS("下载中心"),
    STATS("数据中心"),
    SETTINGS("设置与定制")
}

/**
 * Material 3 Expressive「我的 (Me)」小组件控制台：
 * - 顶部精简为轻量化 Expressive 账号条（彻底消除与下方收藏/下载入口的重复）；
 * - 主体由通用 `PtiloWidgetGrid` 驱动，支持长按拖拽排序、快捷尺寸胶囊与右下角拖拽缩放；
 * - 每个小组件在 1×1 / 2×1 / 2×2 / 4×2 下自适应展示，并支持就地调节功能而无需跳转二级界面。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMePage(
    authStatus: AuthStatusDto?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    bookmarkItems: List<IllustSummaryDto>,
    historyItems: List<IllustSummaryDto>,
    tasks: List<DownloadTaskDto>,
    bottomPadding: Dp,
    onOpenAuth: () -> Unit,
    onOpenPersonalProfile: () -> Unit,
    onOpenFollowingUsers: () -> Unit,
    onNavigateSub: (MeSubDestination) -> Unit,
    onOpenLibraryTab: (LibrarySubTab) -> Unit = { onNavigateSub(MeSubDestination.LIBRARY) },
    onSelectIllust: (IllustSummaryDto) -> Unit = {},
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    onRefreshTasks: () -> Unit = {},
    onRetryFailedTasks: () -> Unit = {},
    onOpenDownloadFolder: () -> Unit = {},
    onOpenCardCustomize: () -> Unit,
    onOpenDockCustomize: () -> Unit
) {
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 14.dp
        PtiloWindowTier.TABLET -> 20.dp
        PtiloWindowTier.DESKTOP -> 28.dp
    }
    val activeAccount = authStatus?.activeAccount
    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()

    val savedBoard = settings.ptiloExtensions.widgetBoards[PtiloWidgetBoardIds.ME]
    var placements by remember(savedBoard) {
        mutableStateOf(resolveWidgetBoard(savedBoard, DEFAULT_ME_WIDGET_PLACEMENTS))
    }
    var isEditing by remember { mutableStateOf(false) }

    fun persistBoard(nextItems: List<WidgetPlacement>) {
        val nextBoards = settings.ptiloExtensions.widgetBoards + (PtiloWidgetBoardIds.ME to WidgetBoardLayout(nextItems))
        onUpdateSettings(
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(widgetBoards = nextBoards)
            )
        )
    }

    val descriptors = remember(
        settings,
        windowTier,
        bookmarkItems,
        watchLaterItems,
        historyItems,
        tasks
    ) {
        mapOf(
            MeWidgetIds.LIBRARY to PtiloWidgetDescriptor(
                id = MeWidgetIds.LIBRARY,
                title = "收藏与足迹",
                subtitle = "收藏 · 稍后再看 · 浏览历史",
                defaultSpan = WidgetSpan.SQUARE_2X2,
                supportedSpans = ME_STANDARD_SPANS,
                accentRole = PtiloWidgetAccentRole.PRIMARY
            ) {
                MeLibraryWidget(
                    scope = this,
                    settings = settings,
                    bookmarkItems = bookmarkItems,
                    watchLaterItems = watchLaterItems,
                    historyItems = historyItems,
                    onOpenLibraryTab = onOpenLibraryTab,
                    onSelectIllust = onSelectIllust
                )
            },
            MeWidgetIds.DOWNLOADS to PtiloWidgetDescriptor(
                id = MeWidgetIds.DOWNLOADS,
                title = "下载队列",
                subtitle = "任务进度、重试与目录直达",
                defaultSpan = WidgetSpan.WIDE_2X1,
                supportedSpans = ME_STANDARD_SPANS,
                accentRole = PtiloWidgetAccentRole.TERTIARY
            ) {
                MeDownloadsWidget(
                    scope = this,
                    tasks = tasks,
                    onOpenDownloads = { onNavigateSub(MeSubDestination.DOWNLOADS) },
                    onRefreshTasks = onRefreshTasks,
                    onRetryFailed = onRetryFailedTasks,
                    onOpenDownloadFolder = onOpenDownloadFolder
                )
            },
            MeWidgetIds.CARD_STYLE to PtiloWidgetDescriptor(
                id = MeWidgetIds.CARD_STYLE,
                title = "插画卡片",
                subtitle = "比例与信息叠层就地调节",
                defaultSpan = WidgetSpan.WIDE_2X1,
                supportedSpans = ME_STANDARD_SPANS,
                accentRole = PtiloWidgetAccentRole.SECONDARY
            ) {
                MeCardStyleWidget(
                    scope = this,
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onOpenCardCustomize = onOpenCardCustomize
                )
            },
            MeWidgetIds.APPEARANCE to PtiloWidgetDescriptor(
                id = MeWidgetIds.APPEARANCE,
                title = "外观与主题",
                subtitle = "明暗模式、色板与 M3E 形变",
                defaultSpan = WidgetSpan.SQUARE_2X2,
                supportedSpans = ME_STANDARD_SPANS,
                accentRole = PtiloWidgetAccentRole.PRIMARY
            ) {
                MeAppearanceWidget(
                    scope = this,
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onOpenSettings = { onNavigateSub(MeSubDestination.SETTINGS) }
                )
            },
            MeWidgetIds.DOCK_NAV to PtiloWidgetDescriptor(
                id = MeWidgetIds.DOCK_NAV,
                title = "Dock 与导航",
                subtitle = "底栏 / 侧边栏样式就地切换",
                defaultSpan = WidgetSpan.WIDE_2X1,
                supportedSpans = ME_COMPACT_TO_SQUARE_SPANS,
                accentRole = PtiloWidgetAccentRole.TERTIARY
            ) {
                MeDockNavWidget(
                    scope = this,
                    settings = settings,
                    windowTier = windowTier,
                    onUpdateSettings = onUpdateSettings,
                    onOpenDockCustomize = onOpenDockCustomize
                )
            },
            MeWidgetIds.SYSTEM_QUICK to PtiloWidgetDescriptor(
                id = MeWidgetIds.SYSTEM_QUICK,
                title = "图床与系统",
                subtitle = "图片镜像与直连快捷切换",
                defaultSpan = WidgetSpan.WIDE_2X1,
                supportedSpans = ME_COMPACT_TO_SQUARE_SPANS,
                accentRole = PtiloWidgetAccentRole.NEUTRAL
            ) {
                MeSystemQuickWidget(
                    scope = this,
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onOpenSettings = { onNavigateSub(MeSubDestination.SETTINGS) }
                )
            },
            MeWidgetIds.QUICK_REVIEW to PtiloWidgetDescriptor(
                id = MeWidgetIds.QUICK_REVIEW,
                title = "快速回顾",
                subtitle = "补看关注更新与历史收藏",
                defaultSpan = WidgetSpan.WIDE_2X1,
                supportedSpans = ME_STANDARD_SPANS,
                accentRole = PtiloWidgetAccentRole.SECONDARY
            ) {
                MeQuickReviewWidget(
                    scope = this,
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onOpenQuickReview = { onNavigateSub(MeSubDestination.QUICK_REVIEW) }
                )
            },
            MeWidgetIds.STATISTICS to PtiloWidgetDescriptor(
                id = MeWidgetIds.STATISTICS,
                title = "数据中心",
                subtitle = "浏览行为、标签偏好与统计",
                defaultSpan = WidgetSpan.COMPACT_1X1,
                supportedSpans = ME_STANDARD_SPANS,
                accentRole = PtiloWidgetAccentRole.PRIMARY
            ) {
                MeStatisticsWidget(
                    scope = this,
                    bookmarkCount = bookmarkItems.size,
                    watchLaterCount = watchLaterItems.size,
                    historyCount = historyItems.size,
                    taskCount = tasks.size,
                    onOpenStats = { onNavigateSub(MeSubDestination.STATS) }
                )
            },
            MeWidgetIds.FOLLOWING_ARTISTS to PtiloWidgetDescriptor(
                id = MeWidgetIds.FOLLOWING_ARTISTS,
                title = "关注画师",
                subtitle = "管理公开与私密关注创作者",
                defaultSpan = WidgetSpan.COMPACT_1X1,
                supportedSpans = ME_COMPACT_TO_SQUARE_SPANS,
                accentRole = PtiloWidgetAccentRole.SECONDARY
            ) {
                MeFollowingArtistsWidget(
                    scope = this,
                    settings = settings,
                    onOpenFollowingUsers = onOpenFollowingUsers
                )
            }
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = horizontalPad,
                end = horizontalPad,
                top = 10.dp,
                bottom = bottomPadding + 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isPhone) 14.dp else 18.dp),
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 1040.dp)
                .fillMaxWidth()
        ) {
            item(key = "me_compact_account_header") {
                MeCompactAccountHeader(
                    activeAccount = activeAccount,
                    settings = settings,
                    isPhone = isPhone,
                    onOpenAuth = onOpenAuth,
                    onOpenPersonalProfile = onOpenPersonalProfile,
                    modifier = Modifier.expressiveStaggeredEntrance(index = 0)
                )
            }

            item(key = "me_widget_board") {
                PtiloWidgetGrid(
                    placements = placements,
                    descriptors = descriptors,
                    columns = defaultWidgetColumnsForTier(windowTier),
                    isEditing = isEditing,
                    onEditingChange = { isEditing = it },
                    onPlacementsChange = { next, persist ->
                        placements = next
                        if (persist) persistBoard(next)
                    },
                    onResetDefault = {
                        placements = DEFAULT_ME_WIDGET_PLACEMENTS
                        persistBoard(DEFAULT_ME_WIDGET_PLACEMENTS)
                    },
                    cellHeight = if (isPhone) 132.dp else 144.dp,
                    spacing = if (isPhone) 10.dp else 12.dp
                )
            }
        }
    }
}

/**
 * 精简版 Expressive 账号头部条：只承担身份展示与主页/切换账号入口，不再与下方小组件重复统计磁贴。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MeCompactAccountHeader(
    activeAccount: AccountSummaryDto?,
    settings: PtiloSettings,
    isPhone: Boolean,
    onOpenAuth: () -> Unit,
    onOpenPersonalProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val avatarInteraction = remember { MutableInteractionSource() }
    val avatarHovered by avatarInteraction.collectIsHoveredAsState()
    val avatarPressed by avatarInteraction.collectIsPressedAsState()
    val avatarScale by animateFloatAsState(
        targetValue = when {
            avatarPressed -> 0.93f
            avatarHovered -> 1.06f
            else -> 1f
        },
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "me_avatar_scale"
    )
    val avatarShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.AVATAR,
        interactionSource = avatarInteraction,
        groupKey = "me_avatar",
        index = 0
    )
    val heroDecorShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.HERO_DECOR,
        groupKey = "me_hero_decor",
        index = 0
    )

    Surface(
        shape = shapes.extraLargeIncreased,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth().clip(shapes.extraLargeIncreased)) {
            Surface(
                shape = heroDecorShape,
                color = colorScheme.primaryContainer.copy(alpha = 0.2f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 30.dp, y = (-34).dp)
                    .size(if (isPhone) 104.dp else 136.dp)
            ) {}

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isPhone) 14.dp else 20.dp, vertical = if (isPhone) 12.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isPhone) 12.dp else 16.dp)
            ) {
                if (activeAccount != null) {
                    PtiloAuthorAvatar(
                        avatarUrl = activeAccount.avatarUrl,
                        authorName = activeAccount.userName,
                        settings = settings,
                        size = if (isPhone) 50.dp else 58.dp,
                        shape = avatarShape,
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = avatarScale
                                scaleY = avatarScale
                            }
                            .clickable(
                                interactionSource = avatarInteraction,
                                indication = null,
                                onClick = onOpenPersonalProfile
                            )
                    )
                } else {
                    Surface(
                        onClick = onOpenAuth,
                        interactionSource = avatarInteraction,
                        shape = avatarShape,
                        color = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .size(if (isPhone) 50.dp else 58.dp)
                            .graphicsLayer {
                                scaleX = avatarScale
                                scaleY = avatarScale
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(Res.drawable.pfp),
                                contentDescription = "个人账号",
                                modifier = Modifier.size(if (isPhone) 24.dp else 28.dp)
                            )
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = activeAccount?.userName ?: "未登录 Pixiv 账号",
                            style = if (isPhone) typography.titleMediumEmphasized else typography.titleLargeEmphasized,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (activeAccount != null) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = if (activeAccount != null) "已登录" else "未登录",
                                style = typography.labelSmall,
                                color = if (activeAccount != null) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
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

                if (!isPhone) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeAccount != null) {
                            FilledTonalButton(
                                onClick = onOpenPersonalProfile,
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(painterResource(Res.drawable.pfp), contentDescription = "主页", modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("主页", style = typography.labelMedium, maxLines = 1, softWrap = false)
                            }
                        }
                        Button(
                            onClick = onOpenAuth,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = if (activeAccount != null) "切换账号" else "立即登录",
                                style = typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (isPhone) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeAccount != null) {
                        FilledTonalButton(
                            onClick = onOpenPersonalProfile,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(painterResource(Res.drawable.pfp), contentDescription = "主页", modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("个人主页", style = typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    }
                    Button(
                        onClick = onOpenAuth,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (activeAccount != null) "切换账号" else "立即登录",
                            style = typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            }
        }
    }
}
