package org.nsh07.pomodoro.ui.workspace

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.PtiloWindowTier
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

    if (!hideBubbleBar && manager.workspaces.isNotEmpty()) {
        PtiloWorkspaceBubbleBarOverlay(
            manager = manager,
            settings = settings,
            windowTier = windowTier,
            onSelectWorkspace = { wsId ->
                manager.selectWorkspace(wsId, collapseBar = isPhone)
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
