package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.clocks
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.view_day

enum class MeSubDestination(val title: String) {
    ROOT("我的"),
    LIBRARY("收藏与历史"),
    QUICK_REVIEW("快速回顾 · Quick Review"),
    DOWNLOADS("下载中心"),
    STATS("数据中心"),
    SETTINGS("设置与定制")
}

private data class MeEntrySpec(
    val icon: DrawableResource,
    val title: String,
    val subtitle: String,
    val badgeText: String? = null,
    val containerColor: Color,
    val contentColor: Color,
    val onClick: () -> Unit
)

/**
 * Material 3 Expressive「我的 (Me)」中心页：
 * - 桌面/平板端采用居中限宽（1040dp）+ 非对称 Bento 布局：顶部有机形变 Hero 账号卡片 + 4 项语义配色快捷统计磁贴，下方双列并排分组卡片；
 * - 手机端自动折叠为紧凑单列 + 2x2 统计网格；
 * - 每个入口配备独立色调的交互形变图标容器、状态徽章与悬停弹性反馈。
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
    onOpenLibraryTab: (LibrarySubTab) -> Unit = { onNavigateSub(MeSubDestination.LIBRARY) },
    onOpenCardCustomize: () -> Unit,
    onOpenDockCustomize: () -> Unit
) {
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val isDesktop = windowTier == PtiloWindowTier.DESKTOP
    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 14.dp
        PtiloWindowTier.TABLET -> 20.dp
        PtiloWindowTier.DESKTOP -> 28.dp
    }
    val activeAccount = authStatus?.activeAccount
    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
    val watchLaterCount = watchLaterItems.size

    val contentEntries = listOf(
        MeEntrySpec(
            icon = Res.drawable.view_day,
            title = "收藏 · 稍后再看 · 历史",
            subtitle = "已收藏 $bookmarkCount · 稍后再看 $watchLaterCount · 历史 $historyCount",
            badgeText = if (bookmarkCount + watchLaterCount > 0) "${bookmarkCount + watchLaterCount}" else null,
            containerColor = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
            onClick = { onOpenLibraryTab(LibrarySubTab.BOOKMARKS) }
        ),
        MeEntrySpec(
            icon = Res.drawable.play,
            title = MeSubDestination.QUICK_REVIEW.title,
            subtitle = "补看关注画师的更新，也可回顾收藏和浏览历史",
            containerColor = colorScheme.secondaryContainer,
            contentColor = colorScheme.onSecondaryContainer,
            onClick = { onNavigateSub(MeSubDestination.QUICK_REVIEW) }
        ),
        MeEntrySpec(
            icon = Res.drawable.download,
            title = "下载管理",
            subtitle = "任务队列、进度监控与断点续传",
            badgeText = if (taskCount > 0) "$taskCount 任务" else null,
            containerColor = colorScheme.tertiaryContainer,
            contentColor = colorScheme.onTertiaryContainer,
            onClick = { onNavigateSub(MeSubDestination.DOWNLOADS) }
        ),
        MeEntrySpec(
            icon = Res.drawable.pfp,
            title = "关注画师列表",
            subtitle = "管理公开关注与私密关注创作者",
            containerColor = colorScheme.primaryContainer.copy(alpha = 0.78f),
            contentColor = colorScheme.onPrimaryContainer,
            onClick = onOpenFollowingUsers
        ),
        MeEntrySpec(
            icon = Res.drawable.view_day,
            title = "数据中心 · Statistics",
            subtitle = "浏览行为、标签偏好、来源转化与图库增长",
            containerColor = colorScheme.secondaryContainer,
            contentColor = colorScheme.onSecondaryContainer,
            onClick = { onNavigateSub(MeSubDestination.STATS) }
        )
    )

    val settingEntries = listOf(
        MeEntrySpec(
            icon = Res.drawable.grid_view,
            title = "插画卡片自定义",
            subtitle = "${settings.cardAspectMode.displayName} · ${settings.cardInfoStyle.displayName}",
            badgeText = settings.cardAspectMode.displayName,
            containerColor = colorScheme.secondaryContainer,
            contentColor = colorScheme.onSecondaryContainer,
            onClick = onOpenCardCustomize
        ),
        MeEntrySpec(
            icon = Res.drawable.menu,
            title = "Dock 与 Tab 顺序",
            subtitle = "${ptiloDockPlatform.label} · 独立入口、顺序与启动页",
            badgeText = settings.activeDockProfile.styleAt(windowTier).displayName,
            containerColor = colorScheme.tertiaryContainer,
            contentColor = colorScheme.onTertiaryContainer,
            onClick = onOpenDockCustomize
        ),
        MeEntrySpec(
            icon = Res.drawable.palette,
            title = "外观、主题、形状与顶栏",
            subtitle = "Tomato 动态主题 · M3E 随机形状 · 标题栏定制",
            containerColor = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
            onClick = { onNavigateSub(MeSubDestination.SETTINGS) }
        ),
        MeEntrySpec(
            icon = Res.drawable.settings,
            title = "全部系统设置",
            subtitle = "网络直连/图床 · 屏蔽管理 · 同步备份与下载路径",
            containerColor = colorScheme.surfaceContainerHighest,
            contentColor = colorScheme.onSurfaceVariant,
            onClick = { onNavigateSub(MeSubDestination.SETTINGS) }
        )
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = horizontalPad,
                end = horizontalPad,
                top = 10.dp,
                bottom = bottomPadding + 8.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isPhone) 16.dp else 20.dp),
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 1040.dp)
                .fillMaxWidth()
        ) {
            // 1. Expressive Hero 账号卡片 + 4 项语义配色 Bento 快捷统计磁贴
            item(key = "me_hero") {
                MeHeroProfileCard(
                    activeAccount = activeAccount,
                    settings = settings,
                    isPhone = isPhone,
                    isDesktop = isDesktop,
                    bookmarkCount = bookmarkCount,
                    watchLaterCount = watchLaterCount,
                    historyCount = historyCount,
                    taskCount = taskCount,
                    onOpenAuth = onOpenAuth,
                    onOpenPersonalProfile = onOpenPersonalProfile,
                    onOpenLibraryTab = onOpenLibraryTab,
                    onOpenDownloads = { onNavigateSub(MeSubDestination.DOWNLOADS) },
                    modifier = Modifier.expressiveStaggeredEntrance(index = 0)
                )
            }

            // 2. 分组功能入口（桌面/平板双列并排，手机单列堆叠）
            if (!isPhone) {
                item(key = "me_bento_columns") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        MeSectionColumn(
                            title = "个人内容与工具",
                            countLabel = "${contentEntries.size} 项",
                            groupKey = "me_content",
                            entries = contentEntries,
                            modifier = Modifier
                                .weight(1f)
                                .expressiveStaggeredEntrance(index = 1)
                        )
                        MeSectionColumn(
                            title = "个性化与系统设置",
                            countLabel = "${settingEntries.size} 项",
                            groupKey = "me_settings",
                            entries = settingEntries,
                            modifier = Modifier
                                .weight(1f)
                                .expressiveStaggeredEntrance(index = 2)
                        )
                    }
                }
            } else {
                item(key = "me_content_section") {
                    MeSectionColumn(
                        title = "个人内容与工具",
                        countLabel = "${contentEntries.size} 项",
                        groupKey = "me_content",
                        entries = contentEntries,
                        modifier = Modifier
                            .fillMaxWidth()
                            .expressiveStaggeredEntrance(index = 1)
                    )
                }
                item(key = "me_settings_section") {
                    MeSectionColumn(
                        title = "个性化与系统设置",
                        countLabel = "${settingEntries.size} 项",
                        groupKey = "me_settings",
                        entries = settingEntries,
                        modifier = Modifier
                            .fillMaxWidth()
                            .expressiveStaggeredEntrance(index = 2)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MeHeroProfileCard(
    activeAccount: org.ptilo.core.contracts.AccountSummaryDto?,
    settings: PtiloSettings,
    isPhone: Boolean,
    isDesktop: Boolean,
    bookmarkCount: Int,
    watchLaterCount: Int,
    historyCount: Int,
    taskCount: Int,
    onOpenAuth: () -> Unit,
    onOpenPersonalProfile: () -> Unit,
    onOpenLibraryTab: (LibrarySubTab) -> Unit,
    onOpenDownloads: () -> Unit,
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
    val accentDecorShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.MEDIA_ACCENT,
        groupKey = "me_hero_decor",
        index = 1
    )

    Surface(
        shape = shapes.extraLargeIncreased,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth().clip(shapes.extraLargeIncreased)) {
            // 有机 M3E 低饱和几何装饰层（纯视觉氛围，不干扰信息阅读）
            Surface(
                shape = heroDecorShape,
                color = colorScheme.primaryContainer.copy(alpha = 0.22f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 34.dp, y = (-38).dp)
                    .size(if (isPhone) 120.dp else 168.dp)
            ) {}
            Surface(
                shape = accentDecorShape,
                color = colorScheme.tertiaryContainer.copy(alpha = 0.16f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-28).dp, y = 42.dp)
                    .size(if (isPhone) 96.dp else 128.dp)
            ) {}

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isPhone) 16.dp else 22.dp),
                verticalArrangement = Arrangement.spacedBy(if (isPhone) 16.dp else 18.dp)
            ) {
                // 账号信息与操作行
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
                            size = if (isPhone) 56.dp else 64.dp,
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
                                .size(if (isPhone) 56.dp else 64.dp)
                                .graphicsLayer {
                                    scaleX = avatarScale
                                    scaleY = avatarScale
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painterResource(Res.drawable.pfp),
                                    contentDescription = "个人账号",
                                    modifier = Modifier.size(if (isPhone) 26.dp else 30.dp)
                                )
                            }
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = activeAccount?.userName ?: "未登录 Pixiv 账号",
                                style = if (isPhone) typography.titleLargeEmphasized else typography.headlineSmallEmphasized,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (activeAccount != null) {
                                    colorScheme.primaryContainer
                                } else {
                                    colorScheme.surfaceContainerHighest
                                }
                            ) {
                                Text(
                                    text = if (activeAccount != null) "已登录" else "未登录",
                                    style = typography.labelSmall,
                                    color = if (activeAccount != null) {
                                        colorScheme.onPrimaryContainer
                                    } else {
                                        colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            text = if (activeAccount != null) {
                                "@${activeAccount.userAccount} · UID ${activeAccount.userId}"
                            } else {
                                "与桌面端 / CLI 共用多账号登录态"
                            },
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (isDesktop && activeAccount != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = "图床 · ${settings.imageHostMode.displayName}",
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = "卡片 · ${settings.cardAspectMode.displayName}",
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeAccount != null) {
                            FilledTonalButton(
                                onClick = onOpenPersonalProfile,
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer
                                ),
                                contentPadding = PaddingValues(
                                    horizontal = if (isPhone) 12.dp else 16.dp,
                                    vertical = 10.dp
                                )
                            ) {
                                Icon(
                                    painterResource(Res.drawable.pfp),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("主页", style = typography.labelLarge)
                            }
                        }
                        Button(
                            onClick = onOpenAuth,
                            shape = CircleShape,
                            contentPadding = PaddingValues(
                                horizontal = if (isPhone) 14.dp else 18.dp,
                                vertical = 10.dp
                            )
                        ) {
                            Text(
                                if (activeAccount != null) "切换账号" else "立即登录",
                                style = typography.labelLarge
                            )
                        }
                    }
                }

                // 4 项 Expressive Bento 统计磁贴
                if (isPhone) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MeQuickStatTile(
                                index = 0,
                                icon = Res.drawable.favorite,
                                label = "收藏作品",
                                value = bookmarkCount.toString(),
                                accentContainer = colorScheme.primaryContainer,
                                accentContent = colorScheme.onPrimaryContainer,
                                valueColor = colorScheme.primary,
                                modifier = Modifier.weight(1f),
                                onClick = { onOpenLibraryTab(LibrarySubTab.BOOKMARKS) }
                            )
                            MeQuickStatTile(
                                index = 1,
                                icon = Res.drawable.bookmark,
                                label = "稍后再看",
                                value = watchLaterCount.toString(),
                                accentContainer = colorScheme.secondaryContainer,
                                accentContent = colorScheme.onSecondaryContainer,
                                valueColor = colorScheme.secondary,
                                modifier = Modifier.weight(1f),
                                onClick = { onOpenLibraryTab(LibrarySubTab.WATCH_LATER) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MeQuickStatTile(
                                index = 2,
                                icon = Res.drawable.clocks,
                                label = "浏览历史",
                                value = historyCount.toString(),
                                accentContainer = colorScheme.tertiaryContainer,
                                accentContent = colorScheme.onTertiaryContainer,
                                valueColor = colorScheme.tertiary,
                                modifier = Modifier.weight(1f),
                                onClick = { onOpenLibraryTab(LibrarySubTab.HISTORY) }
                            )
                            MeQuickStatTile(
                                index = 3,
                                icon = Res.drawable.download,
                                label = "下载任务",
                                value = taskCount.toString(),
                                accentContainer = colorScheme.primaryContainer,
                                accentContent = colorScheme.onPrimaryContainer,
                                valueColor = colorScheme.primary,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenDownloads
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MeQuickStatTile(
                            index = 0,
                            icon = Res.drawable.favorite,
                            label = "收藏作品",
                            value = bookmarkCount.toString(),
                            accentContainer = colorScheme.primaryContainer,
                            accentContent = colorScheme.onPrimaryContainer,
                            valueColor = colorScheme.primary,
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenLibraryTab(LibrarySubTab.BOOKMARKS) }
                        )
                        MeQuickStatTile(
                            index = 1,
                            icon = Res.drawable.bookmark,
                            label = "稍后再看",
                            value = watchLaterCount.toString(),
                            accentContainer = colorScheme.secondaryContainer,
                            accentContent = colorScheme.onSecondaryContainer,
                            valueColor = colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenLibraryTab(LibrarySubTab.WATCH_LATER) }
                        )
                        MeQuickStatTile(
                            index = 2,
                            icon = Res.drawable.clocks,
                            label = "浏览历史",
                            value = historyCount.toString(),
                            accentContainer = colorScheme.tertiaryContainer,
                            accentContent = colorScheme.onTertiaryContainer,
                            valueColor = colorScheme.tertiary,
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenLibraryTab(LibrarySubTab.HISTORY) }
                        )
                        MeQuickStatTile(
                            index = 3,
                            icon = Res.drawable.download,
                            label = "下载任务",
                            value = taskCount.toString(),
                            accentContainer = colorScheme.primaryContainer,
                            accentContent = colorScheme.onPrimaryContainer,
                            valueColor = colorScheme.primary,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenDownloads
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MeQuickStatTile(
    index: Int,
    icon: DrawableResource,
    label: String,
    value: String,
    accentContainer: Color,
    accentContent: Color,
    valueColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.965f
            isHovered -> 1.018f
            else -> 1f
        },
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "stat_tile_scale"
    )
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isPressed -> 14.dp
            isHovered -> 26.dp
            else -> 20.dp
        },
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "stat_tile_corner"
    )
    val arrowShift by animateDpAsState(
        targetValue = if (isHovered) 3.dp else 0.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "stat_tile_arrow"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isHovered) {
            colorScheme.surfaceContainerHighest
        } else {
            colorScheme.surfaceContainerHigh
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "stat_tile_bg"
    )
    val badgeShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        interactionSource = interactionSource,
        groupKey = "me_stat_badge",
        index = index
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (isHovered) accentContainer.copy(alpha = 0.7f) else colorScheme.outlineVariant.copy(alpha = 0.22f)
        ),
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = badgeShape,
                    color = accentContainer,
                    contentColor = accentContent,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(icon),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Icon(
                    painterResource(Res.drawable.keyboard_arrow_right),
                    contentDescription = null,
                    tint = if (isHovered) valueColor else colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .size(18.dp)
                        .offset(x = arrowShift)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = value,
                    style = typography.headlineSmallEmphasized,
                    color = valueColor,
                    maxLines = 1
                )
                Text(
                    text = label,
                    style = typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MeSectionColumn(
    title: String,
    countLabel: String,
    groupKey: String,
    entries: List<MeEntrySpec>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary,
                    modifier = Modifier.size(width = 6.dp, height = 16.dp)
                ) {}
                Text(
                    text = title,
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSurface
                )
            }
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = countLabel,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            entries.forEachIndexed { idx, entry ->
                MeExpressiveEntryRow(
                    entry = entry,
                    index = idx,
                    totalCount = entries.size,
                    groupKey = groupKey
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MeExpressiveEntryRow(
    entry: MeEntrySpec,
    index: Int,
    totalCount: Int,
    groupKey: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val iconShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        interactionSource = interactionSource,
        groupKey = groupKey,
        index = index
    )
    val arrowShift by animateDpAsState(
        targetValue = if (isHovered) 3.dp else 0.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "me_row_arrow_shift"
    )
    val iconScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.92f
            isHovered -> 1.07f
            else -> 1f
        },
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "me_row_icon_scale"
    )
    val trailingContainerColor by animateColorAsState(
        targetValue = if (isHovered) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "me_row_trailing_bg"
    )
    val trailingContentColor by animateColorAsState(
        targetValue = if (isHovered) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "me_row_trailing_fg"
    )

    SegmentedListItem(
        onClick = entry.onClick,
        interactionSource = interactionSource,
        leadingContent = {
            Surface(
                shape = iconShape,
                color = entry.containerColor,
                contentColor = entry.contentColor,
                modifier = Modifier
                    .size(42.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(entry.icon),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        content = {
            Text(
                text = entry.title,
                style = typography.titleSmallEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        supportingContent = {
            Text(
                text = entry.subtitle,
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                entry.badgeText?.let { badge ->
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = badge,
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = trailingContainerColor,
                    contentColor = trailingContentColor,
                    modifier = Modifier
                        .size(28.dp)
                        .offset(x = arrowShift)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(Res.drawable.keyboard_arrow_right),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        },
        colors = listItemColors,
        shapes = segmentedListItemShapes(index, totalCount)
    )
}


