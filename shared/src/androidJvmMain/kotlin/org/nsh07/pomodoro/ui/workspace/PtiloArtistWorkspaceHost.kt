package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.DetailInspectorHost
import org.nsh07.pomodoro.ui.DetailStyleSwitcher
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloDesktopImageCache
import org.nsh07.pomodoro.ui.PtiloIllustMasonryCard
import org.nsh07.pomodoro.ui.PtiloMobileTabChip
import org.nsh07.pomodoro.ui.PtiloMobileTabStrip
import org.nsh07.pomodoro.ui.PtiloTabGroups
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelFeed
import org.nsh07.pomodoro.ui.rememberRoleMorphShape
import org.nsh07.pomodoro.ui.resolveTabOrder
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download

/**
 * 画师工作区宿主容器：
 * - 在平板/桌面端作为限定在主内容区内的 Expressive 圆角卡片容器呈现，不遮挡左侧主导航栏；
 * - 顶栏极简：仅展示画师头像、昵称、统计与关注切换；
 * - 所有高频操作（返回、布局模式切换、批量下载、同画师多开、关闭）集中在底部悬浮 Expressive 操作胶囊中。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloArtistWorkspaceHost(
    workspace: ArtistWorkspace,
    manager: WorkspaceManager,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    isPhone: Boolean,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onOpenViewer: (IllustSummaryDto, List<String>, Int) -> Unit,
    onSearchTag: (String) -> Unit,
    onShowMessage: (String?) -> Unit,
    onRequireAuth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val novelNavigation = LocalNovelNavigation.current

    var profile by remember(workspace.workspaceId) { mutableStateOf<UserDetailDto?>(null) }
    var works by remember(workspace.workspaceId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var bookmarks by remember(workspace.workspaceId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var loading by remember(workspace.workspaceId) { mutableStateOf(true) }
    var followBusy by remember(workspace.workspaceId) { mutableStateOf(false) }
    var multiSelectMode by remember(workspace.workspaceId) { mutableStateOf(false) }
    var showRangeSelectPanel by remember(workspace.workspaceId) { mutableStateOf(false) }
    var selectedWorkIds by remember(workspace.workspaceId) { mutableStateOf<Set<Long>>(emptySet()) }
    var batchConfirmState by remember(workspace.workspaceId) { mutableStateOf<BatchDownloadConfirmState?>(null) }

    val orderedArtistTabs = remember(workspace.workspaceId, settings.tabOrders, novelNavigation != null) {
        resolveTabOrder(settings, PtiloTabGroups.ARTIST_TAB).map { key ->
            when (key) {
                "BOOKMARKS" -> 1
                "NOVELS" -> 2
                else -> 0
            }
        }.filter { it != 2 || novelNavigation != null }
    }
    val currentTab = workspace.activeArtistTab.takeIf { it in orderedArtistTabs } ?: (orderedArtistTabs.firstOrNull() ?: 0)

    LaunchedEffect(workspace.workspaceId, workspace.artistId) {
        loading = true
        val loadedProfile = pixivUseCases.getUserProfile(workspace.artistId).data
        profile = loadedProfile
        if (loadedProfile != null) {
            manager.updateArtistMeta(workspace.workspaceId, loadedProfile.name, loadedProfile.avatarUrl)
        }
        val loadedWorks = pixivUseCases.getUserIllustrations(workspace.artistId, limit = 40).data?.items.orEmpty()
        works = loadedWorks
        PtiloDesktopImageCache.prefetch(loadedWorks.map { it.previewUrl }, settings, maxCount = 16)
        loading = false
    }

    LaunchedEffect(workspace.workspaceId, currentTab) {
        if (currentTab == 1 && bookmarks.isEmpty()) {
            loading = true
            val loadedBookmarks = pixivUseCases.getUserBookmarks(workspace.artistId, limit = 40).data?.items.orEmpty()
            bookmarks = loadedBookmarks
            PtiloDesktopImageCache.prefetch(loadedBookmarks.map { it.previewUrl }, settings, maxCount = 16)
            loading = false
        }
    }

    val effectiveStyle = if (isPhone && workspace.activeWork != null) {
        DetailPresentationStyle.DOME_SHEET
    } else {
        workspace.presentationState.style
    }
    val sidebarSide = workspace.presentationState.sidebarSide
    val showDockedLeft = workspace.activeWork != null &&
        effectiveStyle == DetailPresentationStyle.SIDE_PANEL &&
        sidebarSide == DetailSidebarSide.LEFT &&
        workspace.presentationState.sidebarPinned
    val showDockedRight = workspace.activeWork != null &&
        effectiveStyle == DetailPresentationStyle.SIDE_PANEL &&
        sidebarSide == DetailSidebarSide.RIGHT &&
        workspace.presentationState.sidebarPinned

    @Composable
    fun renderWorkspaceDetail(style: DetailPresentationStyle, isWideOverlay: Boolean) {
        val activeIllust = workspace.activeWork ?: return
        val detailContainerModifier = if (style == DetailPresentationStyle.SIDE_PANEL) {
            Modifier.width(settings.detailSidebarWidthDp.coerceIn(300, 640).dp).fillMaxHeight()
        } else {
            Modifier.fillMaxSize()
        }
        Column(modifier = detailContainerModifier) {
            if (workspace.artworkTabs.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colorScheme.surfaceContainer)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    workspace.artworkTabs.forEach { tabIllust ->
                        val active = tabIllust.id == activeIllust.id
                        Surface(
                            shape = if (active) shapes.small else CircleShape,
                            color = if (active) colorScheme.primary else colorScheme.surfaceContainerHighest,
                            contentColor = if (active) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(if (active) shapes.small else CircleShape)
                                .clickable { manager.openArtworkInWorkspace(workspace.workspaceId, tabIllust) }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = tabIllust.title.ifBlank { "#${tabIllust.id}" }.take(10),
                                    style = typography.labelMedium,
                                    maxLines = 1
                                )
                                Icon(
                                    painter = painterResource(Res.drawable.clear),
                                    contentDescription = "关闭作品标签",
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { manager.closeArtworkTab(workspace.workspaceId, tabIllust.id) }
                                )
                            }
                        }
                    }
                }
            }

            DetailInspectorHost(
                illust = activeIllust,
                novel = null,
                settings = settings.copy(
                    detailPresentationStyle = workspace.presentationState.style,
                    detailSidebarSide = workspace.presentationState.sidebarSide,
                    detailSidebarPinned = workspace.presentationState.sidebarPinned
                ),
                pixivUseCases = pixivUseCases,
                presentationStyle = style,
                isPhone = isPhone,
                isWideOverlay = isWideOverlay,
                bottomPadding = if (style == DetailPresentationStyle.SIDE_PANEL) bottomPadding else bottomPadding + 72.dp,
                onChangeStyle = { nextStyle, nextSide ->
                    manager.updatePresentation(workspace.workspaceId, nextStyle, nextSide)
                },
                onToggleSidebarPinned = { pinned ->
                    manager.updatePresentation(
                        workspace.workspaceId,
                        workspace.presentationState.style,
                        workspace.presentationState.sidebarSide,
                        pinned = pinned
                    )
                },
                onChangeSidebarWidth = { w -> onUpdateSettings(settings.copy(detailSidebarWidthDp = w)) },
                onUpdateSettings = onUpdateSettings,
                onClose = { manager.closeArtworkTab(workspace.workspaceId, activeIllust.id) },
                onOpenArtist = { target ->
                    if (target.authorId > 0L) {
                        manager.openArtist(
                            artistId = target.authorId,
                            artistName = target.authorName,
                            defaultPresentation = workspace.presentationState
                        )
                    }
                },
                onOpenSeries = onOpenSeries,
                onSelectRelated = { related -> manager.openArtworkInWorkspace(workspace.workspaceId, related) },
                onOpenViewer = onOpenViewer,
                onTagClick = { tag ->
                    manager.collapseToFeed()
                    onSearchTag(tag)
                },
                onBookmarkUpdated = { toggled ->
                    works = works.map { if (it.id == toggled.id) toggled else it }
                    bookmarks = bookmarks.map { if (it.id == toggled.id) toggled else it }
                    manager.openArtworkInWorkspace(workspace.workspaceId, toggled)
                },
                onDownloadRequested = { illust ->
                    scope.launch {
                        onShowMessage("开始下载 #${illust.id}...")
                        val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                        onShowMessage(if (res.ok) "已下载 #${illust.id}" else res.error?.message)
                    }
                },
                onMessage = onShowMessage,
                onRequireAuth = onRequireAuth,
                onCollapsePlaceholder = { manager.closeArtworkTab(workspace.workspaceId, activeIllust.id) }
            )
        }
    }

    // 桌面/平板端限定在内容区内的圆角悬浮容器（保留左侧栏与四周留白，点击外缘可收起回发现流）
    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(18f)
            .then(
                if (!isPhone) {
                    Modifier
                        .background(Color.Black.copy(alpha = 0.22f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            manager.collapseToFeed()
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val sheetShape = if (isPhone) RoundedCornerShape(0.dp) else shapes.extraLarge
        Surface(
            shape = sheetShape,
            color = colorScheme.surface,
            tonalElevation = if (isPhone) 0.dp else 4.dp,
            shadowElevation = if (isPhone) 0.dp else 12.dp,
            border = if (isPhone) null else BorderStroke(1.dp, colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize().then(if (isPhone) Modifier.statusBarsPadding() else Modifier)) {
                    // 极简画师头部：只保留身份信息、频道标签与关注按钮，不再堆放管理图标
                    Surface(
                        color = colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                val avatarShape = rememberRoleMorphShape(
                                    role = ExpressiveShapeRole.AVATAR,
                                    groupKey = "ws_header_${workspace.workspaceId}",
                                    index = 0
                                )
                                Box(modifier = Modifier.size(42.dp).clip(avatarShape)) {
                                    PtiloAsyncImage(
                                        url = profile?.avatarUrl ?: workspace.avatarUrl,
                                        settings = settings,
                                        contentDescription = workspace.artistName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile?.name ?: workspace.artistName,
                                        style = typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("UID ${workspace.artistId}")
                                            profile?.let { append(" • 插画 ${it.totalIllusts}") }
                                        },
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val isFollowed = profile?.isFollowed == true
                            ToggleButton(
                                checked = isFollowed,
                                onCheckedChange = {
                                    if (followBusy) return@ToggleButton
                                    followBusy = true
                                    scope.launch {
                                        val res = if (isFollowed) pixivUseCases.unfollowUser(workspace.artistId)
                                        else pixivUseCases.followUser(workspace.artistId)
                                        if (res.ok) {
                                            profile = profile?.copy(isFollowed = !isFollowed)
                                            onShowMessage(if (!isFollowed) "已关注 ${workspace.artistName}" else "已取消关注")
                                        } else {
                                            onShowMessage(res.error?.message ?: "操作失败")
                                        }
                                        followBusy = false
                                    }
                                },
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
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(if (isFollowed) "已关注" else "+ 关注", style = typography.labelMedium)
                            }
                        }
                    }

                    // 主工作区内容（同界面共享侧栏多标签详情与画师网格）
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AnimatedVisibility(
                            visible = showDockedLeft,
                            enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { -it },
                            exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { -it }
                        ) {
                            Box(modifier = Modifier.fillMaxHeight()) {
                                renderWorkspaceDetail(DetailPresentationStyle.SIDE_PANEL, false)
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PtiloMobileTabStrip(
                                selectedIndex = orderedArtistTabs.indexOf(currentTab).coerceAtLeast(0),
                                itemCount = orderedArtistTabs.size,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(orderedArtistTabs.size) { idx ->
                                    val targetTab = orderedArtistTabs[idx]
                                    val label = when (targetTab) {
                                        0 -> "插画 / 漫画 (${works.size})"
                                        2 -> "小说"
                                        else -> "画师收藏 (${bookmarks.size})"
                                    }
                                    PtiloMobileTabChip(
                                        label = label,
                                        selected = currentTab == targetTab,
                                        onClick = { manager.setActiveArtistSubTab(workspace.workspaceId, targetTab) }
                                    )
                                }
                            }

                            AnimatedVisibility(visible = multiSelectMode && showRangeSelectPanel && currentTab != 2) {
                                val activeList = if (currentTab == 0) works else bookmarks
                                PtiloWorkspaceRangeSelectPanel(
                                    allItems = activeList,
                                    selectedIds = selectedWorkIds,
                                    onApplySelection = { selectedWorkIds = it },
                                    onClosePanel = { showRangeSelectPanel = false }
                                )
                            }

                            AnimatedContent(
                                targetState = currentTab,
                                transitionSpec = { fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) { tabIndex ->
                                if (tabIndex == 2 && novelNavigation != null) {
                                    PtiloNovelFeed(
                                        source = NovelFeedSource.Author(workspace.artistId),
                                        pixiv = pixivUseCases,
                                        accountId = novelNavigation.accountId,
                                        bottomPadding = bottomPadding + 84.dp,
                                        onOpenNovel = { novelNavigation.selectNovel(it) },
                                        onSearchTag = {
                                            manager.collapseToFeed()
                                            novelNavigation.search(it)
                                        }
                                    )
                                    return@AnimatedContent
                                }
                                val currentItems = if (tabIndex == 0) works else bookmarks
                                when {
                                    loading && currentItems.isEmpty() -> {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载画师作品" })
                                        }
                                    }
                                    currentItems.isEmpty() -> {
                                        ExpressiveEmptyCard(
                                            title = "暂无公开作品",
                                            subtitle = if (tabIndex == 0) "该画师尚未发布公开插画。" else "该画师未公开收藏列表。",
                                            actionLabel = null,
                                            onAction = {}
                                        )
                                    }
                                    else -> {
                                        LazyVerticalStaggeredGrid(
                                            columns = StaggeredGridCells.Adaptive(minSize = 175.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalItemSpacing = 12.dp,
                                            contentPadding = PaddingValues(bottom = bottomPadding + 88.dp),
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            items(currentItems, key = { "${workspace.workspaceId}_${tabIndex}_${it.id}" }) { illust ->
                                                val isChecked = if (multiSelectMode) illust.id in selectedWorkIds else workspace.activeWorkId == illust.id
                                                PtiloIllustMasonryCard(
                                                    illust = illust,
                                                    settings = settings,
                                                    selected = isChecked,
                                                    multiSelectMode = multiSelectMode,
                                                    onClick = {
                                                        if (multiSelectMode) {
                                                            selectedWorkIds = if (illust.id in selectedWorkIds) selectedWorkIds - illust.id else selectedWorkIds + illust.id
                                                        } else {
                                                            manager.openArtworkInWorkspace(workspace.workspaceId, illust)
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (!multiSelectMode) {
                                                            multiSelectMode = true
                                                            showRangeSelectPanel = true
                                                            selectedWorkIds = selectedWorkIds + illust.id
                                                        }
                                                    },
                                                    onDownload = {
                                                        scope.launch {
                                                            onShowMessage("开始下载 #${illust.id}...")
                                                            val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                                            onShowMessage(if (res.ok) "已下载 #${illust.id}" else res.error?.message)
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = showDockedRight,
                            enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { it },
                            exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { it }
                        ) {
                            Box(modifier = Modifier.fillMaxHeight()) {
                                renderWorkspaceDetail(DetailPresentationStyle.SIDE_PANEL, false)
                            }
                        }
                    }
                }

                // 底部悬浮 MD3E Expressive 操作胶囊：返回、布局切换、批量下载、多开、关闭一触即达
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHigh,
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp)
                        .zIndex(14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = { manager.collapseToFeed() },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.arrow_back),
                                contentDescription = "返回发现流（保留工作区）",
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        if (!isPhone) {
                            DetailStyleSwitcher(
                                presentationStyle = workspace.presentationState.style,
                                sidebarSide = workspace.presentationState.sidebarSide,
                                onChangeStyle = { style, side ->
                                    manager.updatePresentation(workspace.workspaceId, style, side)
                                }
                            )
                        }

                        val activeList = if (currentTab == 1) bookmarks else works
                        if (multiSelectMode) {
                            FilledTonalButton(
                                onClick = { showRangeSelectPanel = !showRangeSelectPanel },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text("已选 ${selectedWorkIds.size} · 时间/数量", style = typography.labelMedium)
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (selectedWorkIds.isEmpty()) {
                                        onShowMessage("请先选择至少一个作品")
                                    } else {
                                        batchConfirmState = BatchDownloadConfirmState(
                                            artistName = profile?.name ?: workspace.artistName,
                                            illustIds = selectedWorkIds.toList(),
                                            scopeDescription = "多选列表已勾选的 ${selectedWorkIds.size} 个作品"
                                        )
                                    }
                                },
                                enabled = selectedWorkIds.isNotEmpty(),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("下载 (${selectedWorkIds.size})", style = typography.labelMedium)
                            }
                            FilledTonalIconButton(
                                onClick = {
                                    multiSelectMode = false
                                    showRangeSelectPanel = false
                                    selectedWorkIds = emptySet()
                                },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(painterResource(Res.drawable.clear), contentDescription = "退出多选", modifier = Modifier.size(18.dp))
                            }
                        } else {
                            FilledTonalIconButton(
                                onClick = {
                                    multiSelectMode = true
                                    showRangeSelectPanel = true
                                },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(painterResource(Res.drawable.check), contentDescription = "进入多选（支持按时间段与数量）", modifier = Modifier.size(18.dp))
                            }

                            FilledTonalButton(
                                onClick = {
                                    if (activeList.isEmpty()) {
                                        onShowMessage("当前列表暂无可下载作品")
                                    } else {
                                        batchConfirmState = BatchDownloadConfirmState(
                                            artistName = profile?.name ?: workspace.artistName,
                                            illustIds = activeList.map { it.id },
                                            scopeDescription = if (currentTab == 1) "画师收藏当前已加载的 ${activeList.size} 个作品" else "画师作品当前已加载的 ${activeList.size} 个作品"
                                        )
                                    }
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("批量下载 (${activeList.size})", style = typography.labelMedium)
                            }

                            FilledTonalIconButton(
                                onClick = {
                                    manager.openArtist(
                                        artistId = workspace.artistId,
                                        artistName = profile?.name ?: workspace.artistName,
                                        avatarUrl = profile?.avatarUrl ?: workspace.avatarUrl,
                                        defaultPresentation = workspace.presentationState,
                                        forceNew = true
                                    )
                                    onShowMessage("已为 ${workspace.artistName} 新建独立工作区")
                                },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.add),
                                    contentDescription = "同画师新开独立工作区",
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            FilledTonalIconButton(
                                onClick = { manager.dismissWorkspace(workspace.workspaceId) },
                                shapes = IconButtonDefaults.shapes(),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = colorScheme.errorContainer,
                                    contentColor = colorScheme.onErrorContainer
                                ),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.clear),
                                    contentDescription = "关闭当前工作区",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        val mergeBubblesInBottomBar = if (isPhone) settings.workspaceBubblesInBottomDockMobile else settings.workspaceBubblesInBottomDockDesktop
                        if (mergeBubblesInBottomBar && manager.workspaces.isNotEmpty()) {
                            PtiloBottomBarWorkspaceChip(manager = manager, settings = settings)
                        }
                    }
                }

                // 悬浮侧栏（取消固定时）
                AnimatedVisibility(
                    visible = workspace.activeWork != null && effectiveStyle == DetailPresentationStyle.SIDE_PANEL && !workspace.presentationState.sidebarPinned,
                    enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) {
                        if (sidebarSide == DetailSidebarSide.RIGHT) it else -it
                    },
                    exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) {
                        if (sidebarSide == DetailSidebarSide.RIGHT) it else -it
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.24f))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                workspace.activeWorkId?.let { manager.closeArtworkTab(workspace.workspaceId, it) }
                            },
                        contentAlignment = if (sidebarSide == DetailSidebarSide.RIGHT) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Box(modifier = Modifier.fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
                            renderWorkspaceDetail(DetailPresentationStyle.SIDE_PANEL, false)
                        }
                    }
                }

                // 悬浮居中详情
                AnimatedVisibility(
                    visible = workspace.activeWork != null && effectiveStyle == DetailPresentationStyle.FLOATING_CENTER,
                    enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f),
                    exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.92f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.58f))
                            .clickable {
                                workspace.activeWorkId?.let { manager.closeArtworkTab(workspace.workspaceId, it) }
                            }
                            .padding(if (isPhone) 8.dp else 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}) {
                            renderWorkspaceDetail(DetailPresentationStyle.FLOATING_CENTER, !isPhone)
                        }
                    }
                }

                // 圆顶展开详情
                AnimatedVisibility(
                    visible = workspace.activeWork != null && effectiveStyle == DetailPresentationStyle.DOME_SHEET,
                    enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it },
                    exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { it }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.50f))
                            .clickable {
                                workspace.activeWorkId?.let { manager.closeArtworkTab(workspace.workspaceId, it) }
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Surface(
                            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                            color = colorScheme.surfaceContainerLow,
                            tonalElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(if (isPhone) 0.95f else 0.92f)
                                .clickable(enabled = false) {}
                        ) {
                            renderWorkspaceDetail(DetailPresentationStyle.DOME_SHEET, !isPhone)
                        }
                    }
                }
            }
        }
    }
    batchConfirmState?.let { confirm ->
        PtiloBatchDownloadConfirmDialog(
            state = confirm,
            onConfirm = {
                val ids = confirm.illustIds
                batchConfirmState = null
                scope.launch {
                    onShowMessage("开始批量下载 ${ids.size} 个作品...")
                    val res = downloadUseCases.downloadIllustrations(ids)
                    onShowMessage(if (res.ok) "已完成 ${res.data?.items?.size ?: 0} / ${ids.size} 个作品下载" else res.error?.message)
                }
                if (multiSelectMode) {
                    multiSelectMode = false
                    showRangeSelectPanel = false
                    selectedWorkIds = emptySet()
                }
            },
            onDismiss = { batchConfirmState = null }
        )
    }
}
