package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import org.nsh07.pomodoro.ui.novelfeed.CursorFeedState
import org.nsh07.pomodoro.ui.novelfeed.fetchNovelFeed
import org.nsh07.pomodoro.ui.novelfeed.searchModeId
import org.nsh07.pomodoro.ui.source.SharedMultiSourceSearchAdapter
import org.nsh07.pomodoro.ui.stats.PtiloStatsTracker
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.searchIllustrationsV3
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.recordSearchHistory
import java.time.LocalDate

@Composable
internal fun rememberPtiloSearchSessions(
    accountId: Long?,
    manager: WorkspaceManager,
    pixiv: PixivUseCases,
    scope: CoroutineScope,
    settings: () -> PtiloSettings,
    commit: (PtiloSettings) -> Unit
): PtiloSearchSessions {
    val latestSettings by rememberUpdatedState(settings)
    val latestCommit by rememberUpdatedState(commit)
    val sessions = remember(accountId, pixiv, manager, scope) {
        val currentAccount = { pixiv.accountRepository.getActiveAccount()?.userId }
        PtiloSearchSessions {
            PtiloSearchSession(
                initialMode = searchModeId(resolveTabOrder(latestSettings(), PtiloTabGroups.SEARCH_MODE).firstOrNull()),
                initialFilter = defaultIllustSearchFilter(latestSettings()),
                scope = scope,
                isCurrentAccount = { currentAccount() == accountId },
                searchIllusts = { word, filter, cursor ->
                    pixiv.searchIllustrationsV3(word, filter, LocalDate.now().toString(),
                        limit = SEARCH_PRESET_SNAPSHOT_LIMIT, cursor = cursor)
                },
                searchUsers = { word -> pixiv.searchUsers(word, limit = 30) },
                novelFeed = CursorFeedState(scope, currentAccount, { it.novel.id }, pixiv::fetchNovelFeed),
                onSubmit = { _, word ->
                    PtiloStatsTracker.recordSearch(word)
                },
                onSubmitForSource = { trimmed, _, sourceId ->
                    val current = latestSettings()
                    val updatedSearch = current.search.recordSearchHistory(trimmed, sourceId)
                    if (updatedSearch != current.search) {
                        latestCommit(current.copy(search = updatedSearch))
                    }
                },
                onFirstPage = { presetId, page ->
                    val current = latestSettings()
                    val updated = syncPresetOnSearchSuccess(current, presetId, page)
                    if (updated != current) latestCommit(updated)
                },
                prefetch = { PtiloDesktopImageCache.prefetch(it, latestSettings(), maxCount = 16) },
                accountId = accountId,
                searchByArtists = { artists, word, filter, cursor ->
                    searchIllustrationsByArtists(pixiv, artists, word, filter, cursor)
                },
                searchForSource = { sourceId, word, filter, cursor, mediaFilter ->
                    val outcome = SharedMultiSourceSearchAdapter.searchForSource(
                        sourceId = sourceId,
                        word = word,
                        filter = filter,
                        cursor = cursor,
                        settings = latestSettings(),
                        pixivUseCases = pixiv,
                        limit = SEARCH_PRESET_SNAPSHOT_LIMIT,
                        mediaFilter = mediaFilter
                    )
                    outcome.response to outcome.warnings
                }
            )
        }
    }
    LaunchedEffect(sessions, manager) {
        snapshotFlow { manager.workspaces.toList() }.collect(sessions::reconcile)
    }
    DisposableEffect(sessions) { onDispose { sessions.clear() } }
    return sessions
}
