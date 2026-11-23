package org.nsh07.pomodoro.ui

import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.ptilo.core.application.PresetCollectionScheduler
import org.ptilo.core.domain.*

internal data class PresetSearchBinding(
    val accountId: Long?,
    val active: SearchPreset?,
    val summaries: Map<String, PresetRankTotals>,
    val configure: (presetId: String, PresetCollectionConfig, PresetCollectionConditions) -> Unit
)

@Composable
internal fun rememberPresetSearchBinding(settings: PtiloSettings, accountId: Long?,
                                         commit: (PtiloSettings) -> Unit,
                                         repository: PresetCollectionRepository = koinInject()): PresetSearchBinding {
    val presets = settings.searchPresets
    var summaries by remember(accountId) { mutableStateOf(emptyMap<String, PresetRankTotals>()) }
    LaunchedEffect(accountId, presets) {
        val id = accountId ?: return@LaunchedEffect
        repository.deleteMissing(id, presets.mapTo(mutableSetOf()) { it.id }, org.ptilo.core.domain.currentTimeMillis())
        while (true) {
            summaries = buildMap {
                for (item in presets) {
                    val current = repository.versions(id, item.id).firstOrNull { it.archivedAt == null } ?: continue
                    val totals = repository.totals(id, current.id, PresetRankQuery())
                    if (totals.count > 0) put(item.id, totals)
                }
            }
            delay(2_500)
        }
    }
    return PresetSearchBinding(accountId, null, summaries) { targetId, config, conditions ->
        commit(settings.copy(search = settings.search.copy(collectionConditions = conditions,
            searchPresets = presets.map { if (it.id == targetId) it.copy(collectionConfig = config) else it })))
        PresetCollectionPlatform.settingsChanged()
    }
}

@Composable
internal fun PresetSearchBinding.forSession(
    settings: PtiloSettings,
    activeId: String?,
    scheduler: PresetCollectionScheduler = koinInject()
): PresetSearchBinding {
    val preset = settings.searchPresets.firstOrNull { it.id == activeId }
    LaunchedEffect(accountId, preset?.id, preset?.collectionConfig?.onOpen) {
        if (accountId != null && preset?.collectionConfig?.onOpen == true) withContext(Dispatchers.IO) {
            if (PresetCollectionPlatform.foregroundAutomaticAllowed()) scheduler.runDue(PresetCollectionTrigger.PRESET_OPEN, preset.id)
        }
    }
    return copy(active = preset)
}

/** Platform hosts install policy without making the shared Compose UI own a background scheduler. */
object PresetCollectionPlatform {
    @Volatile var settingsChanged: () -> Unit = {}
    @Volatile var foregroundAutomaticAllowed: () -> Boolean = { true }
}
