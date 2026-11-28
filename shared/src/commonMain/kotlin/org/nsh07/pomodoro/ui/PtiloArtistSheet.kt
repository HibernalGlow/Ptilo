package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*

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
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelFeed
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.search

/**
 * 迁移自 Pixiv-Shaft 的画师主页（User Profile）视图（Material 3 Expressive 规范）：
 * - `extraLargeIncreased` 弹窗容器 + `TonalToggleButton`（关注状态形状形变 + tertiaryContainer 强调色）
 * - `SingleChoiceSegmentedButtonRow` 切换画师作品 / 收藏，复用 `PtiloIllustMasonryCard` 与缓存预加载
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloArtistDialog(
    userId: Long,
    initialUserName: String,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val novelNavigation = LocalNovelNavigation.current
    val openArtistScopedSearch = LocalOpenArtistScopedSearch.current
    var profile by remember(userId) { mutableStateOf<UserDetailDto?>(null) }
    val orderedArtistTabs = remember(userId, settings.tabOrders, novelNavigation != null) {
        resolveTabOrder(settings, PtiloTabGroups.ARTIST_TAB).mapNotNull { key ->
            when (key) {
                "ILLUST", "WORKS" -> 0
                "BOOKMARKS" -> 1
                "NOVEL", "NOVELS" -> if (novelNavigation != null) 2 else null
                else -> null
            }
        }.distinct().ifEmpty { listOf(0, 1) }
    }
    var tab by remember(userId) { mutableIntStateOf(orderedArtistTabs.firstOrNull() ?: 0) }
    var works by remember(userId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var bookmarks by remember(userId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var loading by remember(userId) { mutableStateOf(true) }
    var followBusy by remember(userId) { mutableStateOf(false) }

    LaunchedEffect(userId) {
        loading = true
        profile = pixivUseCases.getUserProfile(userId).data
        val loadedWorks = pixivUseCases.getUserIllustrations(userId, limit = 40).data?.items.orEmpty()
        works = loadedWorks
        PtiloDesktopImageCache.prefetch(loadedWorks.map { it.previewUrl }, settings, maxCount = 16)
        loading = false
    }

    LaunchedEffect(userId, tab) {
        if (tab == 1 && bookmarks.isEmpty()) {
            loading = true
            val loadedBookmarks = pixivUseCases.getUserBookmarks(userId, limit = 40).data?.items.orEmpty()
            bookmarks = loadedBookmarks
            PtiloDesktopImageCache.prefetch(loadedBookmarks.map { it.previewUrl }, settings, maxCount = 16)
            loading = false
        }
    }

    PtiloExpressiveDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) { entrance ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val isPhone = maxWidth < 600.dp
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(if (isPhone) 0.96f else 0.86f)
                    .widthIn(max = 1040.dp)
                    .fillMaxHeight(if (isPhone) 0.92f else 0.86f)
                    .then(entrance)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(if (isPhone) 16.dp else 22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val isFollowed = profile?.isFollowed == true
                    val toggleFollow: () -> Unit = {
                        if (!followBusy) {
                            followBusy = true
                            scope.launch {
                                val res = if (isFollowed) pixivUseCases.unfollowUser(userId)
                                else pixivUseCases.followUser(userId)
                                if (res.ok) {
                                    profile = profile?.copy(isFollowed = !isFollowed)
                                    onShowMessage(if (!isFollowed) "已关注 ${profile?.name ?: initialUserName}" else "已取消关注")
                                } else {
                                    onShowMessage(res.error?.message ?: "操作失败")
                                }
                                followBusy = false
                            }
                        }
                    }
                    val batchDownload: () -> Unit = {
                        scope.launch {
                            onShowMessage("开始批量下载画师 #$userId 作品...")
                            val res = downloadUseCases.downloadUserIllustrations(userId, limit = 15)
                            onShowMessage(if (res.ok) "已批量加入 ${res.data?.count ?: 0} 个下载任务" else (res.error?.message ?: "批量下载失败"))
                        }
                    }

                    // 头部：窄屏拆成「头像+标题+关闭」与「关注+批量下载」两行，确保关闭按钮永不挤出屏幕
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val avatarShape = rememberRoleMorphShape(
                                role = ExpressiveShapeRole.AVATAR,
                                groupKey = "artist_profile_$userId",
                                index = 0
                            )
                            Box(modifier = Modifier.size(if (isPhone) 48.dp else 58.dp).clip(avatarShape)) {
                                PtiloAsyncImage(
                                    url = profile?.avatarUrl.orEmpty(),
                                    settings = settings,
                                    contentDescription = profile?.name ?: initialUserName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = profile?.name ?: initialUserName,
                                    style = if (isPhone) typography.titleMediumEmphasized else typography.titleLargeEmphasized,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append("UID $userId")
                                        profile?.account?.takeIf { it.isNotBlank() }?.let { append(" • @$it") }
                                        profile?.let {
                                            append(" • 插画 ${it.totalIllusts} • 关注 ${it.totalFollowUsers}")
                                        }
                                    },
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = if (isPhone) 2 else 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (!isPhone) {
                            ToggleButton(
                                checked = isFollowed,
                                onCheckedChange = { toggleFollow() },
                                enabled = !followBusy,
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = colorScheme.primaryContainer,
                                    contentColor = colorScheme.onPrimaryContainer,
                                    checkedContainerColor = colorScheme.tertiaryContainer,
                                    checkedContentColor = colorScheme.onTertiaryContainer
                                ),
                                shapes = ToggleButtonShapes(
                                    shape = shapes.medium,
                                    pressedShape = shapes.small,
                                    checkedShape = CircleShape
                                )
                            ) {
                                Text(if (isFollowed) "已关注 ✓" else "+ 关注画师", maxLines = 1, softWrap = false)
                            }
                            openArtistScopedSearch?.let { openSearch ->
                                FilledTonalButton(
                                    onClick = {
                                        onDismiss()
                                        openSearch(SearchArtistFilter(userId, profile?.name ?: initialUserName, profile?.avatarUrl.orEmpty()))
                                    },
                                    shape = CircleShape
                                ) {
                                    Icon(painterResource(Res.drawable.search), contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("搜作品", maxLines = 1, softWrap = false)
                                }
                            }
                            FilledTonalButton(onClick = batchDownload, shape = CircleShape) {
                                Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("批量下载", maxLines = 1, softWrap = false)
                            }
                        }

                        FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                        }
                    }

                    if (isPhone) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ToggleButton(
                                checked = isFollowed,
                                onCheckedChange = { toggleFollow() },
                                enabled = !followBusy,
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = colorScheme.primaryContainer,
                                    contentColor = colorScheme.onPrimaryContainer,
                                    checkedContainerColor = colorScheme.tertiaryContainer,
                                    checkedContentColor = colorScheme.onTertiaryContainer
                                ),
                                shapes = ToggleButtonShapes(
                                    shape = shapes.medium,
                                    pressedShape = shapes.small,
                                    checkedShape = CircleShape
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isFollowed) "已关注 ✓" else "+ 关注画师", maxLines = 1, softWrap = false)
                            }
                            openArtistScopedSearch?.let { openSearch ->
                                FilledTonalButton(
                                    onClick = {
                                        onDismiss()
                                        openSearch(SearchArtistFilter(userId, profile?.name ?: initialUserName, profile?.avatarUrl.orEmpty()))
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(painterResource(Res.drawable.search), contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("搜作品", maxLines = 1, softWrap = false)
                                }
                            }
                            FilledTonalButton(
                                onClick = batchDownload,
                                shape = CircleShape,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("批量下载", maxLines = 1, softWrap = false)
                            }
                        }
                    }

                profile?.comment?.takeIf { it.isNotBlank() }?.let { comment ->
                    Text(
                        text = comment,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PtiloConnectedTabGroup(
                        items = orderedArtistTabs,
                        selectedItem = tab,
                        label = { targetTab ->
                            when (targetTab) {
                                0 -> "插画/漫画 (${works.size})"
                                2 -> "小说"
                                else -> "画师收藏 (${bookmarks.size})"
                            }
                        },
                        onSelect = { tab = it },
                        scrollable = true,
                        compact = isPhone,
                        modifier = Modifier.weight(1f)
                    )
                    if (tab != 2) {
                        PtiloFeedLayoutSwitch(FeedLayoutDestination.ARTIST, settings, showLabel = false)
                    }
                }

                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { currentTab ->
                    if (currentTab == 2 && novelNavigation != null) {
                        PtiloNovelFeed(NovelFeedSource.Author(userId), pixivUseCases, novelNavigation.accountId, 8.dp,
                            onOpenNovel = { novelNavigation.selectNovel(it); onDismiss() },
                            onSearchTag = { novelNavigation.search(it); onDismiss() })
                        return@AnimatedContent
                    }
                    val currentItems = if (currentTab == 0) works else bookmarks
                    when {
                        loading && currentItems.isEmpty() -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载画师作品" })
                            }
                        }
                        currentItems.isEmpty() -> {
                            ExpressiveEmptyCard(
                                title = "暂无公开作品",
                                subtitle = if (currentTab == 0) "该画师尚未发布公开插画。" else "该画师未公开收藏列表。",
                                actionLabel = null,
                                onAction = {}
                            )
                        }
                        else -> {
                            val effectiveCardSettings = if (currentTab == 0) {
                                settings.copy(cards = settings.cards.copy(cardShowAuthorAvatar = false))
                            } else {
                                settings
                            }
                            PtiloIllustFeedLayout(
                                items = currentItems,
                                settings = effectiveCardSettings,
                                layoutMode = settings.artistFeedLayout,
                                selectedId = null,
                                bottomPadding = 8.dp,
                                minCardWidth = settings.cardMinWidthDp.coerceIn(140, 320).dp,
                                spacing = settings.cardGridSpacingDp.coerceIn(4, 24).dp,
                                itemKey = { _, illust -> "${currentTab}_${illust.id}" },
                                onSelectIllust = { illust ->
                                    onSelectIllust(illust)
                                    onDismiss()
                                },
                                onQuickDownload = { illust ->
                                    scope.launch {
                                        onShowMessage("开始下载 #${illust.id}...")
                                        val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                        onShowMessage(if (res.ok) "已下载 #${illust.id}" else (res.error?.message ?: "下载失败"))
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
