package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.reader.PtiloNovelReader
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

@Composable
internal fun PtiloMainWorkspaceLayer(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    isPhone: Boolean,
    windowTier: PtiloWindowTier,
    hasSideRail: Boolean,
    hideBubbleBar: Boolean,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onOpenViewer: (IllustSummaryDto, List<String>, Int) -> Unit,
    onSearchTag: (String) -> Unit,
    onShowMessage: (String?) -> Unit,
    onRequireAuth: () -> Unit
) {
    LaunchedEffect(manager.lastWakeupMessage) {
        manager.lastWakeupMessage?.let { msg ->
            onShowMessage(msg)
            manager.consumeWakeupMessage()
        }
    }

    val activeWs = manager.activeWorkspace
    if (manager.isWorkspaceFocused && activeWs != null) {
        if (activeWs.kind == WorkspaceKind.NOVEL) {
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
                    PtiloNovelReader(
                        pixivUseCases = pixivUseCases,
                        novelId = activeWs.novelId,
                        accountId = activeWs.novelAccountId,
                        settings = settings,
                        onClose = { manager.collapseToFeed() },
                        onShowMessage = { onShowMessage(it) },
                        initialMarkerPage = activeWs.novelMarkerPage,
                        onProgressChanged = { pct ->
                            manager.updateNovelProgress(activeWs.novelId, activeWs.novelAccountId, pct)
                        },
                        onLoadedMeta = { loadedTitle ->
                            manager.updateNovelMeta(activeWs.novelId, activeWs.novelAccountId, loadedTitle)
                        }
                    )
                }
            }
        } else {
            PtiloArtistWorkspaceHost(
                workspace = activeWs,
                manager = manager,
                settings = settings,
                pixivUseCases = pixivUseCases,
                downloadUseCases = downloadUseCases,
                isPhone = isPhone,
                bottomPadding = 16.dp,
                onUpdateSettings = onUpdateSettings,
                onOpenSeries = onOpenSeries,
                onOpenViewer = onOpenViewer,
                onSearchTag = onSearchTag,
                onShowMessage = onShowMessage,
                onRequireAuth = onRequireAuth
            )
        }
    }

    if (!hideBubbleBar && manager.workspaces.isNotEmpty()) {
        PtiloWorkspaceBubbleBarOverlay(
            manager = manager,
            settings = settings,
            windowTier = windowTier,
            hasSideRail = hasSideRail,
            onSelectWorkspace = { wsId ->
                manager.selectWorkspace(wsId, collapseBar = isPhone || hasSideRail)
            },
            onDismissWorkspace = { wsId ->
                manager.dismissWorkspace(wsId)
            },
            onOpenDiscoverFeed = {
                manager.collapseToFeed()
            }
        )
    }
}
