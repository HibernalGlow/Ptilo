package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.items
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.refresh

private enum class PersonalProfileTab(val label: String) {
    BOOKMARKS("我的收藏"),
    WORKS("我的作品"),
    WATCH_LATER("稍后再看"),
    HISTORY("浏览历史")
}

/**
 * 登录用户专属的「个人主页」视图（Material 3 Expressive 规范）：
 * - 展示真实头像、昵称、@account、UID、个人简介与创作/关注统计
 * - 串联「关注的画师」管理弹窗与「切换/管理账号」入口
 * - 支持切换查看：我的收藏 / 我的作品 / 稍后再看 / 浏览历史
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun PtiloPersonalProfileDialog(
    activeAccount: AccountSummaryDto,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onOpenFollowingUsers: () -> Unit,
    onOpenAccountManage: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()

    var profile by remember(activeAccount.userId) { mutableStateOf<UserDetailDto?>(null) }
    var activeTab by remember(activeAccount.userId) { mutableStateOf(PersonalProfileTab.BOOKMARKS) }
    var bookmarks by remember(activeAccount.userId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var works by remember(activeAccount.userId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var history by remember(activeAccount.userId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var loading by remember(activeAccount.userId) { mutableStateOf(true) }
    var worksLoaded by remember(activeAccount.userId) { mutableStateOf(false) }

    fun loadHistorySnapshot() {
        history = pixivUseCases.getBrowseHistory(limit = 60).data.orEmpty()
            .filter { it.workType != "novel" }
            .map {
                IllustSummaryDto(
                    id = it.workId,
                    title = it.title,
                    authorId = it.authorId,
                    authorName = it.authorName,
                    width = 0,
                    height = 0,
                    pageCount = 1,
                    totalBookmarks = 0,
                    totalViews = 0,
                    isBookmarked = false,
                    isAi = false,
                    isR18 = false,
                    tags = emptyList(),
                    previewUrl = it.coverUrl
                )
            }
    }

    fun reloadProfileAndCurrentTab(forceRefresh: Boolean = false) {
        scope.launch {
            loading = true
            profile = pixivUseCases.getUserProfile(activeAccount.userId).data
            loadHistorySnapshot()
            if (forceRefresh || bookmarks.isEmpty()) {
                val loadedBookmarks = pixivUseCases.listBookmarks(limit = 40).data?.items.orEmpty()
                bookmarks = loadedBookmarks
                PtiloDesktopImageCache.prefetch(loadedBookmarks.map { it.previewUrl }, settings, maxCount = 16)
            }
            if (activeTab == PersonalProfileTab.WORKS && (forceRefresh || !worksLoaded)) {
                val loadedWorks = pixivUseCases.getUserIllustrations(activeAccount.userId, limit = 40).data?.items.orEmpty()
                works = loadedWorks
                worksLoaded = true
                PtiloDesktopImageCache.prefetch(loadedWorks.map { it.previewUrl }, settings, maxCount = 16)
            }
            loading = false
        }
    }

    LaunchedEffect(activeAccount.userId) {
        reloadProfileAndCurrentTab(forceRefresh = true)
    }

    LaunchedEffect(activeAccount.userId, activeTab) {
        if (activeTab == PersonalProfileTab.WORKS && !worksLoaded) {
            loading = true
            val loadedWorks = pixivUseCases.getUserIllustrations(activeAccount.userId, limit = 40).data?.items.orEmpty()
            works = loadedWorks
            worksLoaded = true
            PtiloDesktopImageCache.prefetch(loadedWorks.map { it.previewUrl }, settings, maxCount = 16)
            loading = false
        } else if (activeTab == PersonalProfileTab.HISTORY) {
            loadHistorySnapshot()
        }
    }

    val isPhone = windowTier == PtiloWindowTier.PHONE
    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> 140.dp
        PtiloWindowTier.TABLET -> 170.dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(155, 240).dp
    }

    PtiloExpressiveDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) { entrance ->
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(if (isPhone) 0.96f else 0.86f)
                .fillMaxHeight(if (isPhone) 0.92f else 0.88f)
                .then(entrance)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(if (isPhone) 16.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 个人资料头卡
                Surface(
                    shape = shapes.extraLargeIncreased,
                    color = colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(if (isPhone) 14.dp else 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (isPhone) 56.dp else 68.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val avatar = profile?.avatarUrl.orEmpty()
                                    if (avatar.isNotBlank()) {
                                        PtiloAsyncImage(
                                            url = avatar,
                                            settings = settings,
                                            contentDescription = profile?.name ?: activeAccount.userName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(Res.drawable.pfp),
                                            contentDescription = null,
                                            tint = colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = profile?.name ?: activeAccount.userName,
                                            style = if (isPhone) typography.titleLargeEmphasized else typography.headlineSmallEmphasized,
                                            color = colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (activeAccount.isPremium) {
                                            Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
                                                Text(
                                                    text = "Premium",
                                                    style = typography.labelSmall,
                                                    color = colorScheme.onTertiaryContainer,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "@${profile?.account?.takeIf { it.isNotBlank() } ?: activeAccount.userAccount} · UID ${activeAccount.userId}",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isPhone) {
                                    FilledTonalButton(
                                        onClick = onOpenFollowingUsers,
                                        shape = CircleShape
                                    ) {
                                        Text("关注的画师 (${profile?.totalFollowUsers ?: 0})")
                                    }
                                    OutlinedButton(
                                        onClick = onOpenAccountManage,
                                        shape = CircleShape
                                    ) {
                                        Text("切换账号")
                                    }
                                }
                                FilledTonalIconButton(
                                    onClick = { reloadProfileAndCurrentTab(forceRefresh = true) },
                                    enabled = !loading,
                                    shapes = IconButtonDefaults.shapes()
                                ) {
                                    Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新主页")
                                }
                                FilledTonalIconButton(
                                    onClick = onDismiss,
                                    shapes = IconButtonDefaults.shapes()
                                ) {
                                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                                }
                            }
                        }

                        if (isPhone) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = onOpenFollowingUsers,
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("关注的画师 (${profile?.totalFollowUsers ?: 0})", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onOpenAccountManage,
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("切换账号", maxLines = 1)
                                }
                            }
                        }

                        profile?.comment?.takeIf { it.isNotBlank() }?.let { bio ->
                            Text(
                                text = bio,
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Expressive 统计指标胶囊行
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProfileStatPill(
                                label = "我的收藏",
                                value = "${bookmarks.size}",
                                onClick = { activeTab = PersonalProfileTab.BOOKMARKS }
                            )
                            ProfileStatPill(
                                label = "公开插画",
                                value = "${profile?.totalIllusts ?: works.size}",
                                onClick = { activeTab = PersonalProfileTab.WORKS }
                            )
                            ProfileStatPill(
                                label = "关注画师",
                                value = "${profile?.totalFollowUsers ?: 0}",
                                onClick = onOpenFollowingUsers
                            )
                            ProfileStatPill(
                                label = "稍后再看",
                                value = "${watchLaterItems.size}",
                                onClick = { activeTab = PersonalProfileTab.WATCH_LATER }
                            )
                        }
                    }
                }

                // Expressive Connected Button Group 分段切换栏
                PtiloConnectedTabGroup(
                    items = PersonalProfileTab.entries,
                    selectedItem = activeTab,
                    label = { tab ->
                        val count = when (tab) {
                            PersonalProfileTab.BOOKMARKS -> bookmarks.size
                            PersonalProfileTab.WORKS -> profile?.totalIllusts?.takeIf { it > 0 } ?: works.size
                            PersonalProfileTab.WATCH_LATER -> watchLaterItems.size
                            PersonalProfileTab.HISTORY -> history.size
                        }
                        if (count > 0) "${tab.label} ($count)" else tab.label
                    },
                    onSelect = { activeTab = it },
                    scrollable = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 内容网格区
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { tab ->
                    when (tab) {
                        PersonalProfileTab.WATCH_LATER -> {
                            PtiloWatchLaterPage(
                                selectedId = null,
                                settings = settings,
                                windowTier = windowTier,
                                bottomPadding = 12.dp,
                                onSelectIllust = {
                                    onSelectIllust(it)
                                    onDismiss()
                                },
                                onQuickDownload = { illust ->
                                    scope.launch {
                                        onShowMessage("开始下载 #${illust.id}...")
                                        val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                        onShowMessage(if (res.ok) "已下载 #${illust.id}" else (res.error?.message ?: "下载失败"))
                                    }
                                }
                            )
                        }
                        else -> {
                            val items = when (tab) {
                                PersonalProfileTab.BOOKMARKS -> bookmarks
                                PersonalProfileTab.WORKS -> works
                                PersonalProfileTab.HISTORY -> history
                                PersonalProfileTab.WATCH_LATER -> emptyList()
                            }
                            when {
                                loading && items.isEmpty() -> {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        ContainedLoadingIndicator(
                                            modifier = Modifier.semantics { contentDescription = "正在加载个人主页" }
                                        )
                                    }
                                }
                                items.isEmpty() -> {
                                    ExpressiveEmptyCard(
                                        title = when (tab) {
                                            PersonalProfileTab.BOOKMARKS -> "还没有收藏作品"
                                            PersonalProfileTab.WORKS -> "暂无公开插画作品"
                                            PersonalProfileTab.HISTORY -> "暂无浏览历史"
                                            PersonalProfileTab.WATCH_LATER -> ""
                                        },
                                        subtitle = when (tab) {
                                            PersonalProfileTab.BOOKMARKS -> "在「发现」或「搜索」中收藏喜欢的插画后会显示在这里。"
                                            PersonalProfileTab.WORKS -> "当前账号还没有在 Pixiv 发布公开插画。"
                                            PersonalProfileTab.HISTORY -> "点开任意插画详情后会自动记录在本地历史中。"
                                            PersonalProfileTab.WATCH_LATER -> ""
                                        },
                                        actionLabel = null,
                                        onAction = {}
                                    )
                                }
                                else -> {
                                    PtiloSafeLazyVerticalStaggeredGrid(
                                        minCellWidth = gridMinDp,
                                        horizontalSpacing = 12.dp,
                                        verticalItemSpacing = 12.dp,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(items, key = { "${tab.name}_${it.id}" }) { illust ->
                                            PtiloIllustMasonryCard(
                                                illust = illust,
                                                settings = settings,
                                                selected = false,
                                                onClick = {
                                                    onSelectIllust(illust)
                                                    onDismiss()
                                                },
                                                onDownload = {
                                                    scope.launch {
                                                        onShowMessage("开始下载 #${illust.id}...")
                                                        val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                                        onShowMessage(if (res.ok) "已下载 #${illust.id}" else (res.error?.message ?: "下载失败"))
                                                    }
                                                }
                                            )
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

@Composable
private fun ProfileStatPill(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHigh,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(value, style = typography.labelLarge, color = colorScheme.primary, maxLines = 1, softWrap = false)
            Text(label, style = typography.labelMedium, color = colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
        }
    }
}
