package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.domain.PtiloSettings

internal data class SearchPresetCheckActions(val running: Boolean, val run: (Boolean) -> Unit)

@Composable
internal fun rememberSearchPresetChecks(
    pixivUseCases: PixivUseCases,
    inSearch: Boolean,
    accountId: Long?,
    presetCount: Int,
    settings: () -> PtiloSettings,
    commit: (PtiloSettings) -> Unit,
    showMessage: (String) -> Unit,
    collected: Set<String> = emptySet()
): SearchPresetCheckActions {
    val scope = rememberCoroutineScope()
    val latestAccountId by rememberUpdatedState(accountId)
    val latestCollected by rememberUpdatedState(collected)
    var checking by remember { mutableStateOf(false) }
    val run: (Boolean) -> Unit = run@{ force ->
        if (checking) return@run
        checking = true
        scope.launch {
            try {
                val before = settings().searchPresets
                val (checked, updateCount) = checkSearchPresetsForUpdates(pixivUseCases, before, force, collected)
                if (latestAccountId != accountId) return@launch
                if (updateCount < 0) {
                    if (force) showMessage("没有可检查的自动监测预设")
                    return@launch
                }
                val current = settings()
                val eligibleChecks = checked.filterNot { it.id in latestCollected }
                val merged = mergeSearchPresetChecks(current.searchPresets, before, eligibleChecks)
                val changedWithUpdates = current.searchPresets.zip(merged).count { (old, new) ->
                    old != new && new.unreadNewCount > 0
                }
                if (merged != current.searchPresets) commit(current.copy(search = current.search.copy(searchPresets = merged)))
                when {
                    changedWithUpdates > 0 -> showMessage("搜索预设检查完成：$changedWithUpdates 个预设有新增作品")
                    force && checked == before -> showMessage("搜索预设检查未完成，请稍后重试")
                    force -> showMessage("搜索预设检查完成，暂无新增作品")
                }
            } finally {
                checking = false
            }
        }
    }
    LaunchedEffect(inSearch, accountId, presetCount) {
        if (inSearch) run(false)
    }
    return SearchPresetCheckActions(checking, run)
}
