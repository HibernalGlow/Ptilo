package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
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
    detailLayout: PtiloDetailLayout?,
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
    onNavigateBackDetail: () -> Unit = onClearSelectedIllust,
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
    val isModalDetail = detailLayout?.isDocked == false
    // 固定侧栏模式下仍保留系统返回拦截关闭详情；若工作区在前台聚焦，优先让前台工作区消费返回
    PtiloPlatformBackHandler(
        enabled = detailLayout?.isDocked == true && !isWorkspaceFocused,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = onNavigateBackDetail
    )

    PtiloPredictiveBackContainer(
        enabled = isModalDetail && !isWorkspaceFocused,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = onNavigateBackDetail,
        showDestinationScrim = false,
        modifier = Modifier.fillMaxSize().zIndex(DetailOverlayZIndex)
    ) {
        PtiloDetailOverlays(detailLayout, isPhone, motion, onClearSelectedIllust, renderInspector)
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

internal fun resolveInitialComicV3Mode(
    mode: org.ptilo.core.domain.FullscreenImageViewerMode,
    illust: IllustSummaryDto,
    pageCount: Int
): Boolean = when (mode) {
    org.ptilo.core.domain.FullscreenImageViewerMode.NATIVE -> false
    org.ptilo.core.domain.FullscreenImageViewerMode.COMIC_V3 -> true
    org.ptilo.core.domain.FullscreenImageViewerMode.AUTO_COMIC_FOR_MULTI_PAGE -> {
        pageCount > 1 ||
            illust.pageCount > 1 ||
            illust.type.equals("manga", ignoreCase = true) ||
            illust.tags.any { tag ->
                tag.equals("manga", ignoreCase = true) ||
                    tag.contains("漫画") ||
                    tag.contains("漫畫") ||
                    tag.contains("コミック")
            }
    }
}

/**
 * 全屏图片查看器独立顶层：
 * 画师工作区拥有 `zIndex(18f)`，若把查看器留在详情浮层内，会被工作区整层盖住。
 * 这里在 Scaffold 内容的最上层单独渲染，并用更高 `zIndex` 保证从任何入口打开都可见；
 * 同时支持原生默认查看器与 Shaft 漫画阅读器 V3 之间的一键热切换并保持当前页码。
 */
@Composable
internal fun PtiloImageViewerLayer(
    viewerIllust: IllustSummaryDto?,
    viewerPageUrls: List<String>,
    viewerInitialPage: Int,
    accountId: Long? = null,
    settings: PtiloSettings,
    isPhone: Boolean,
    motion: MotionScheme,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    onClearViewer: () -> Unit,
    onRefreshTasks: () -> Unit,
    onShowMessage: (String?) -> Unit,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null,
    onOpenSeriesIllust: ((IllustSummaryDto) -> Unit)? = null,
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
                val resolvedPages = viewerPageUrls.ifEmpty { listOf(illust.previewUrl) }
                var useComicV3 by androidx.compose.runtime.remember(illust.id, settings.ptiloExtensions.defaultImageViewerMode) {
                    androidx.compose.runtime.mutableStateOf(
                        resolveInitialComicV3Mode(
                            mode = settings.ptiloExtensions.defaultImageViewerMode,
                            illust = illust,
                            pageCount = resolvedPages.size
                        )
                    )
                }
                var activePage by androidx.compose.runtime.remember(illust.id, viewerInitialPage) {
                    androidx.compose.runtime.mutableIntStateOf(viewerInitialPage)
                }

                val sharedDownload: () -> Unit = {
                    scope.launch {
                        onShowMessage("开始下载 #${illust.id}...")
                        val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                        onRefreshTasks()
                        onShowMessage(if (res.ok) "已下载 #${illust.id}" else res.error?.message)
                    }
                }
                val sharedBookmark: () -> Unit = {
                    PtiloBookmarkStore.toggle(
                        illust = illust,
                        onMessage = { onShowMessage(it) }
                    )
                }
                val sharedOpenArtist: (() -> Unit)? = if (illust.authorId != 0L) ({
                    onClearViewer()
                    onSelectFollowingUser(illust.authorId, illust.authorName)
                }) else null

                val switchViewerMode: (Boolean, Int) -> Unit = { toComicV3, page ->
                    // 桌面端点击带 TooltipBox 的按钮时，延后 1 帧待 Tooltip 卸载后再切换阅读器。
                    scope.launch {
                        androidx.compose.runtime.withFrameNanos {}
                        activePage = page
                        useComicV3 = toComicV3
                    }
                }

                if (useComicV3) {
                    org.nsh07.pomodoro.ui.comic.PtiloComicReaderV3Overlay(
                        illust = illust,
                        pageUrls = resolvedPages,
                        initialPage = activePage,
                        accountId = accountId,
                        settings = settings,
                        isPhone = isPhone,
                        pixivUseCases = pixivUseCases,
                        onClose = { onClearViewer() },
                        onPageChange = { page ->
                            activePage = page
                            settings.rememberSocialImagePage(illust.id, page)
                        },
                        onUpdateSettings = onUpdateSettings,
                        onDownload = sharedDownload,
                        onBookmark = sharedBookmark,
                        onOpenArtist = sharedOpenArtist,
                        onOpenSeriesIllust = onOpenSeriesIllust,
                        onSwitchToNativeViewer = { page -> switchViewerMode(false, page) },
                        onShowMessage = { onShowMessage(it) }
                    )
                } else {
                    PtiloImageViewerOverlay(
                        illust = illust,
                        pageUrls = resolvedPages,
                        initialPage = activePage,
                        settings = settings,
                        isPhone = isPhone,
                        pixivUseCases = pixivUseCases,
                        onClose = { onClearViewer() },
                        onPageChange = { page ->
                            activePage = page
                            settings.rememberSocialImagePage(illust.id, page)
                        },
                        onUpdateSettings = onUpdateSettings,
                        onDownload = sharedDownload,
                        onBookmark = sharedBookmark,
                        onOpenArtist = sharedOpenArtist,
                        onSwitchToComicReader = { page -> switchViewerMode(true, page) },
                        onShowMessage = { onShowMessage(it) }
                    )
                }
            }
        }
    }
}
