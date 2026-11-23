package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.quickreview.recordBookmarkedWork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings

/** 层级顺序：工作区 18 < 气泡栏 19 < 详情 20 < 全屏图片查看器 24。 */
private const val DetailOverlayZIndex = 20f

/**
 * PtiloMainScreen 的浮层与弹窗层：作品详情浮层、图片查看器、画师/系列面板、
 * 自定义对话框、个人资料/关注列表以及账号管理弹窗。
 *
 * 从 PtiloMainScreen 拆出，仅为满足单文件行数上限；所有状态写入通过回调透传，
 * 组合行为与原实现一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PtiloMainOverlays(
    showIllustDetail: Boolean,
    effectiveDetailStyle: DetailPresentationStyle,
    isPhone: Boolean,
    windowTier: PtiloWindowTier,
    motion: MotionScheme,
    settings: PtiloSettings,
    selectedIllust: IllustSummaryDto?,
    artistTarget: Pair<Long, String>?,
    seriesTarget: Pair<Long, String>?,
    showCardCustomize: Boolean,
    showDockCustomize: Boolean,
    showPersonalProfile: Boolean,
    showFollowingUsers: Boolean,
    showAuthDialog: Boolean,
    authStatus: AuthStatusDto?,
    accounts: List<AccountSummaryDto>,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    authUseCases: AuthUseCases,
    isWorkspaceFocused: Boolean = false,
    renderInspector: @Composable (DetailPresentationStyle, Boolean, Dp) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onClearSelectedIllust: () -> Unit,
    onShowMessage: (String?) -> Unit,
    onClearArtistTarget: () -> Unit,
    onClearSeriesTarget: () -> Unit,
    onDismissCardCustomize: () -> Unit,
    onDismissDockCustomize: () -> Unit,
    onDismissPersonalProfile: () -> Unit,
    onOpenFollowingUsers: () -> Unit,
    onDismissFollowingUsers: () -> Unit,
    onSelectFollowingUser: (Long, String) -> Unit,
    onDismissAuthDialog: () -> Unit,
    onOpenAccountManage: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onRefreshAuth: () -> Unit,
    onReloadDiscover: () -> Unit
) {
    val isModalDetail = showIllustDetail && (effectiveDetailStyle != DetailPresentationStyle.SIDE_PANEL || !settings.detailSidebarPinned)
    // 固定侧栏模式下仍保留系统返回拦截关闭详情；若工作区在前台聚焦，优先让前台工作区消费返回
    PtiloPlatformBackHandler(
        enabled = showIllustDetail && !isModalDetail && !isWorkspaceFocused,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = onClearSelectedIllust
    )

    // 位于最外层容器（与工作区气泡同级），需完整避开顶部状态栏、侧边刘海与底部系统栏安全区。
    val modalSafeInsets = WindowInsets.safeDrawing

    PtiloPredictiveBackContainer(
        enabled = isModalDetail && !isWorkspaceFocused,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = onClearSelectedIllust,
        showDestinationScrim = false,
        modifier = Modifier.fillMaxSize().zIndex(DetailOverlayZIndex)
    ) {
    // 浮层形态 0：左右悬浮侧栏（取消 Pin 时覆盖在主内容之上，不触发布局重排）
    val isRightFloatingSide = settings.detailSidebarSide == DetailSidebarSide.RIGHT
    AnimatedVisibility(
        visible = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.SIDE_PANEL && !settings.detailSidebarPinned,
        enter = fadeIn(motion.fastEffectsSpec()) +
            slideInHorizontally(motion.defaultSpatialSpec()) { if (isRightFloatingSide) it else -it } +
            scaleIn(motion.defaultSpatialSpec(), initialScale = 0.97f),
        exit = fadeOut(motion.fastEffectsSpec()) +
            slideOutHorizontally(motion.defaultSpatialSpec()) { if (isRightFloatingSide) it else -it } +
            scaleOut(motion.defaultSpatialSpec(), targetScale = 0.97f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.24f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onClearSelectedIllust() },
            contentAlignment = if (isRightFloatingSide) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .windowInsetsPadding(modalSafeInsets)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
            ) {
                renderInspector(DetailPresentationStyle.SIDE_PANEL, false, 16.dp)
            }
        }
    }

    // 浮层形态 1：悬浮居中模态弹窗（带背景遮罩与缩放动效）
    AnimatedVisibility(
        visible = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.FLOATING_CENTER,
        modifier = Modifier.zIndex(DetailOverlayZIndex),
        enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f),
        exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.92f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable { onClearSelectedIllust() }
                .windowInsetsPadding(modalSafeInsets)
                .padding(if (isPhone) 0.dp else 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}) {
                renderInspector(DetailPresentationStyle.FLOATING_CENTER, !isPhone, 12.dp)
            }
        }
    }

    // 浮层形态 2：大圆顶自底向上滑出半屏/全屏抽屉（Dome Sheet）
    AnimatedVisibility(
        visible = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.DOME_SHEET,
        modifier = Modifier.zIndex(DetailOverlayZIndex),
        enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it },
        exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { it }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable { onClearSelectedIllust() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(if (isPhone) 0.96f else 0.94f)
                    .clickable(enabled = false) {}
            ) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(modalSafeInsets)) {
                    renderInspector(DetailPresentationStyle.DOME_SHEET, !isPhone, 12.dp)
                }
            }
        }
    }
    }

    artistTarget?.let { (uid, name) ->
        PtiloArtistDialog(
            userId = uid,
            initialUserName = name,
            settings = settings,
            pixivUseCases = pixivUseCases,
            downloadUseCases = downloadUseCases,
            onSelectIllust = { onSelectIllust(it) },
            onShowMessage = { onShowMessage(it) },
            onDismiss = { onClearArtistTarget() }
        )
    }

    seriesTarget?.let { (sid, stitle) ->
        PtiloIllustSeriesDialog(
            seriesId = sid,
            initialTitle = stitle,
            settings = settings,
            pixivUseCases = pixivUseCases,
            downloadUseCases = downloadUseCases,
            onSelectIllust = { onSelectIllust(it) },
            onShowMessage = { onShowMessage(it) },
            onDismiss = { onClearSeriesTarget() }
        )
    }

    if (showCardCustomize) {
        PtiloCardCustomizeDialog(
            settings = settings,
            onUpdateSettings = { onUpdateSettings(it) },
            onDismiss = { onDismissCardCustomize() }
        )
    }

    if (showDockCustomize) {
        PtiloDockCustomizeDialog(
            settings = settings,
            windowTier = windowTier,
            onUpdateSettings = { onUpdateSettings(it) },
            onDismiss = { onDismissDockCustomize() }
        )
    }

    if (showPersonalProfile) {
        authStatus?.activeAccount?.let { activeAcc ->
            PtiloPersonalProfileDialog(
                activeAccount = activeAcc,
                settings = settings,
                windowTier = windowTier,
                pixivUseCases = pixivUseCases,
                downloadUseCases = downloadUseCases,
                onSelectIllust = { onSelectIllust(it) },
                onOpenFollowingUsers = { onOpenFollowingUsers() },
                onOpenAccountManage = { onOpenAccountManage() },
                onShowMessage = { onShowMessage(it) },
                onDismiss = { onDismissPersonalProfile() }
            )
        }
    }

    if (showFollowingUsers) {
        PtiloFollowingUsersDialog(
            settings = settings,
            pixivUseCases = pixivUseCases,
            onSelectUser = { uid, name -> onSelectFollowingUser(uid, name) },
            onShowMessage = { onShowMessage(it) },
            onDismiss = { onDismissFollowingUsers() }
        )
    }

    if (showAuthDialog) {
        AuthManageDialog(
            accounts = accounts,
            activeAccount = authStatus?.activeAccount,
            onStartPkce = { authUseCases.startPkceLogin().data },
            onCompletePkce = { code, verifier ->
                val res = withContext(Dispatchers.IO) { authUseCases.completePkceLogin(code, verifier) }
                if (res.ok) {
                    onRefreshAuth()
                    onReloadDiscover()
                    onShowMessage("登录成功：${res.data?.userName}")
                }
                res.ok to (res.error?.message ?: "登录成功：${res.data?.userName}")
            },
            onRefreshTokenLogin = { token ->
                val res = withContext(Dispatchers.IO) { authUseCases.loginWithRefreshToken(token) }
                if (res.ok) {
                    onRefreshAuth()
                    onReloadDiscover()
                    onShowMessage("登录成功：${res.data?.userName}")
                }
                res.ok to (res.error?.message ?: "登录成功：${res.data?.userName}")
            },
            onCopyRefreshToken = { uid -> authUseCases.refreshTokenFor(uid) },
            onSwitch = { uid ->
                authUseCases.switchAccount(uid)
                onRefreshAuth()
                onReloadDiscover()
            },
            onRemove = { uid ->
                authUseCases.removeAccount(uid)
                onRefreshAuth()
            },
            onDismiss = { onDismissAuthDialog() }
        )
    }

    // 模态弹窗系统返回键拦截
    if (artistTarget != null) {
        PtiloPlatformBackHandler(
            enabled = true,
            predictiveEnabled = settings.predictiveBackEnabled,
            onBack = onClearArtistTarget
        )
    }
    if (seriesTarget != null) {
        PtiloPlatformBackHandler(
            enabled = true,
            predictiveEnabled = settings.predictiveBackEnabled,
            onBack = onClearSeriesTarget
        )
    }
    if (showCardCustomize) {
        PtiloPlatformBackHandler(
            enabled = true,
            predictiveEnabled = settings.predictiveBackEnabled,
            onBack = onDismissCardCustomize
        )
    }
    if (showDockCustomize) {
        PtiloPlatformBackHandler(
            enabled = true,
            predictiveEnabled = settings.predictiveBackEnabled,
            onBack = onDismissDockCustomize
        )
    }
    if (showPersonalProfile) {
        PtiloPlatformBackHandler(
            enabled = true,
            predictiveEnabled = settings.predictiveBackEnabled,
            onBack = onDismissPersonalProfile
        )
    }
    if (showFollowingUsers) {
        PtiloPlatformBackHandler(
            enabled = true,
            predictiveEnabled = settings.predictiveBackEnabled,
            onBack = onDismissFollowingUsers
        )
    }
    if (showAuthDialog) {
        PtiloPlatformBackHandler(
            enabled = true,
            predictiveEnabled = settings.predictiveBackEnabled,
            onBack = onDismissAuthDialog
        )
    }
}

/**
 * 全屏图片查看器独立顶层：
 * 画师工作区拥有 `zIndex(18f)`，若把查看器留在详情浮层内，会被工作区整层盖住。
 * 这里在 Scaffold 内容的最上层单独渲染，并用更高 `zIndex` 保证从任何入口打开都可见。
 */
@Composable
internal fun PtiloImageViewerLayer(
    viewerIllust: IllustSummaryDto?,
    viewerPageUrls: List<String>,
    viewerInitialPage: Int,
    settings: PtiloSettings,
    isPhone: Boolean,
    motion: MotionScheme,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    onClearViewer: () -> Unit,
    onRefreshTasks: () -> Unit,
    onShowMessage: (String?) -> Unit,
    onSelectFollowingUser: (Long, String) -> Unit
) {
    val scope = rememberCoroutineScope()

    PtiloPredictiveBackContainer(
        enabled = viewerIllust != null,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = onClearViewer,
        modifier = Modifier.fillMaxSize().zIndex(24f)
    ) {
        AnimatedVisibility(
            visible = viewerIllust != null,
            enter = fadeIn(motion.defaultEffectsSpec()),
            exit = fadeOut(motion.defaultEffectsSpec())
        ) {
            viewerIllust?.let { illust ->
                PtiloImageViewerOverlay(
                    illust = illust,
                    pageUrls = viewerPageUrls.ifEmpty { listOf(illust.previewUrl) },
                    initialPage = viewerInitialPage,
                    settings = settings,
                    isPhone = isPhone,
                    pixivUseCases = pixivUseCases,
                    onClose = { onClearViewer() },
                    onPageChange = { page -> settings.rememberSocialImagePage(illust.id, page) },
                    onDownload = {
                        scope.launch {
                            onShowMessage("开始下载 #${illust.id}...")
                            val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                            onRefreshTasks()
                            onShowMessage(if (res.ok) "已下载 #${illust.id}" else res.error?.message)
                        }
                    },
                    onBookmark = {
                        scope.launch {
                            val target = !PtiloBookmarkStore.isBookmarked(illust)
                            val res = if (target) pixivUseCases.addBookmark(illust.id) else pixivUseCases.removeBookmark(illust.id)
                            if (res.ok) {
                                PtiloBookmarkStore.recordServerState(illust.id, target)
                                if (target) recordBookmarkedWork(res.meta?.activeUserId, illust.id)
                                onShowMessage(if (target) "已收藏 #${illust.id}" else "已取消收藏")
                            } else {
                                onShowMessage(res.error?.message)
                            }
                        }
                    },
                    onOpenArtist = if (illust.authorId > 0L) ({
                        onClearViewer()
                        onSelectFollowingUser(illust.authorId, illust.authorName)
                    }) else null,
                    onShowMessage = { onShowMessage(it) }
                )
            }
        }
    }
}
