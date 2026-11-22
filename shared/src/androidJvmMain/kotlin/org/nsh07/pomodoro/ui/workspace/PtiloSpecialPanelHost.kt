package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.PtiloQuickReviewRoute
import org.nsh07.pomodoro.ui.PtiloRecommendedArtistsContent
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.activeDockProfile
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

/**
 * 第三种气泡（特殊界面气泡）宿主容器：
 * 与画师工作区气泡、小说阅读气泡采用同一层级的悬浮圆角容器逻辑，
 * 支持随时收起回主信息流并保留内部状态与进度。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloSpecialPanelHost(
    workspace: ArtistWorkspace,
    manager: WorkspaceManager,
    accountId: Long?,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    isPhone: Boolean,
    windowTier: PtiloWindowTier,
    selectedIllustId: Long?,
    bottomPadding: Dp,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onShowMessage: (String?) -> Unit
) {
    Box(
        modifier = Modifier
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
        Surface(
            shape = if (isPhone) RoundedCornerShape(0.dp) else shapes.extraLarge,
            color = colorScheme.surface,
            tonalElevation = if (isPhone) 0.dp else 4.dp,
            shadowElevation = if (isPhone) 0.dp else 12.dp,
            border = if (isPhone) null else BorderStroke(1.dp, colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isPhone) Modifier.statusBarsPadding() else Modifier)
            ) {
                when (workspace.specialPanelKind) {
                    SpecialPanelKind.RECOMMENDED_ARTISTS -> {
                        PtiloRecommendedArtistsContent(
                            pixiv = pixivUseCases,
                            settings = settings,
                            seedUsers = workspace.recommendedSeedUsers,
                            seedCursor = workspace.recommendedSeedCursor,
                            selectedId = selectedIllustId,
                            onSelectIllust = { illust ->
                                manager.collapseToFeed()
                                onSelectIllust(illust)
                            },
                            onQuickDownload = onQuickDownload,
                            onOpenArtist = { id, name ->
                                manager.openArtist(id, name)
                            },
                            onMinimize = { manager.collapseToFeed() },
                            onDismiss = { manager.dismissWorkspace(workspace.workspaceId) }
                        )
                    }

                    SpecialPanelKind.QUICK_REVIEW -> {
                        val showBottomBarBubble = manager.workspaces.isNotEmpty() &&
                            (isPhone || settings.activeDockProfile.workspaceBubblesInBottomDock)
                        Box(modifier = Modifier.fillMaxSize()) {
                            PtiloQuickReviewRoute(
                                accountId = accountId,
                                settings = settings,
                                windowTier = windowTier,
                                selectedIllustId = selectedIllustId,
                                bottomPadding = 0.dp,
                                pixiv = pixivUseCases,
                                onOpenWork = { work ->
                                    // 点作品只打开详情，不收起回顾气泡；详情关闭后应回到当前批次继续回顾。
                                    onSelectIllust(work)
                                },
                                onQuickDownload = onQuickDownload,
                                onShowMessage = { onShowMessage(it) },
                                onMinimize = { manager.collapseToFeed() },
                                onClose = { manager.dismissWorkspace(workspace.workspaceId) },
                                bottomBarTrailingSlot = if (showBottomBarBubble) {
                                    { PtiloBottomBarWorkspaceChip(manager = manager, settings = settings) }
                                } else {
                                    null
                                }
                            )
                        }
                    }

                    null -> {
                        manager.dismissWorkspace(workspace.workspaceId)
                    }
                }
            }
        }
    }
}
