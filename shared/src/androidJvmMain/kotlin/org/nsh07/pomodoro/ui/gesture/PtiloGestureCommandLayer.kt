package org.nsh07.pomodoro.ui.gesture

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import dev.gestureengine.compose.GestureCommandHost
import dev.gestureengine.compose.GestureOverlayStyle
import dev.gestureengine.core.GestureCommandBinding
import dev.gestureengine.core.GestureCommandEngine
import org.nsh07.pomodoro.ui.LocalScrollToTopDispatcher
import org.nsh07.pomodoro.ui.PtiloBookmarkStore
import org.nsh07.pomodoro.ui.PtiloKeepStore
import org.nsh07.pomodoro.ui.PtiloWatchLaterStore
import org.ptilo.core.contracts.IllustSummaryDto

/**
 * Thin Ptilo adapter wrapping the generic [GestureCommandHost].
 * Bridges recognized gestures directly to Ptilo's live bookmark, watch-later, keep,
 * scroll-to-top, navigation back, refresh, search, and settings actions.
 */
@Composable
internal fun PtiloGestureCommandLayer(
    activeIllust: IllustSummaryDto?,
    isReaderOpen: Boolean,
    onNavigateBack: () -> Unit,
    onRefreshCurrent: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequireAuth: () -> Unit,
    onShowMessage: (String?) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val prefs by PtiloGestureCommandStore.state.collectAsState()
    val scrollToTopDispatcher = LocalScrollToTopDispatcher.current

    val currentIllust by rememberUpdatedState(activeIllust)
    val currentBack by rememberUpdatedState(onNavigateBack)
    val currentRefresh by rememberUpdatedState(onRefreshCurrent)
    val currentSearch by rememberUpdatedState(onOpenSearch)
    val currentSettings by rememberUpdatedState(onOpenSettings)
    val currentRequireAuth by rememberUpdatedState(onRequireAuth)
    val currentShowMessage by rememberUpdatedState(onShowMessage)
    val currentScrollToTop by rememberUpdatedState(scrollToTopDispatcher)

    val engine = remember {
        GestureCommandEngine(
            initialConfig = prefs.engineConfig,
            onDispatchAction = { actionId, _ ->
                when (PtiloGestureAction.fromActionId(actionId)) {
                    PtiloGestureAction.BOOKMARK_CURRENT -> {
                        val target = currentIllust
                        if (target != null) {
                            PtiloBookmarkStore.toggle(
                                illust = target,
                                onMessage = currentShowMessage,
                                onRequireAuth = currentRequireAuth,
                            )
                        } else {
                            currentShowMessage("请先选中或打开作品后再画圈收藏")
                        }
                        true
                    }
                    PtiloGestureAction.SCROLL_TO_TOP -> {
                        currentScrollToTop?.trigger()
                        true
                    }
                    PtiloGestureAction.WATCH_LATER_CURRENT -> {
                        val target = currentIllust
                        if (target != null) {
                            val wasSaved = PtiloWatchLaterStore.isSaved(target.id)
                            PtiloWatchLaterStore.toggle(target)
                            currentShowMessage(if (wasSaved) "已移出稍后再看" else "已加入稍后再看")
                        } else {
                            currentShowMessage("请先选中或打开作品后再加入稍后再看")
                        }
                        true
                    }
                    PtiloGestureAction.NAVIGATE_BACK -> {
                        currentBack()
                        true
                    }
                    PtiloGestureAction.KEEP_CURRENT -> {
                        val target = currentIllust
                        if (target != null) {
                            val kept = PtiloKeepStore.toggle(target)
                            currentShowMessage(if (kept) "已加入留存" else "已移出留存")
                        } else {
                            currentShowMessage("请先选中或打开作品后再留存")
                        }
                        true
                    }
                    PtiloGestureAction.REFRESH_CURRENT -> {
                        currentRefresh()
                        true
                    }
                    PtiloGestureAction.OPEN_SEARCH -> {
                        currentSearch()
                        true
                    }
                    PtiloGestureAction.OPEN_SETTINGS -> {
                        currentSettings()
                        true
                    }
                    null -> false
                }
            },
        )
    }

    LaunchedEffect(prefs.engineConfig) {
        engine.updateConfig(prefs.engineConfig)
    }

    val activeScopes = remember(activeIllust != null, isReaderOpen) {
        buildList {
            if (isReaderOpen) add("reader")
            if (activeIllust != null) add("detail")
            add(GestureCommandBinding.SCOPE_GLOBAL)
        }
    }

    GestureCommandHost(
        engine = engine,
        enabled = prefs.enabled,
        activeScopes = activeScopes,
        activationMode = prefs.activationPreset.toActivationMode(),
        style = GestureOverlayStyle(
            strokeColor = MaterialTheme.colorScheme.primary,
            glowColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
            showLiveHud = prefs.showLiveHud,
        ),
        modifier = modifier.fillMaxSize(),
        content = content,
    )
}

/**
 * Bridges [PtiloGestureCommandStore] into Ptilo's WebDAV/GitHub cloud sync and ZIP backup/restore.
 */
internal object PtiloGestureSyncBridge : org.ptilo.infrastructure.sync.GestureCommandsSyncBridge {
    override fun capture(): String = PtiloGestureCommandStore.exportJson()

    override fun apply(rawJson: String) {
        PtiloGestureCommandStore.importJson(rawJson)
    }
}
