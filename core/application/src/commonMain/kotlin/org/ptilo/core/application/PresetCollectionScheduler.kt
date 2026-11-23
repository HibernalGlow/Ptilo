package org.ptilo.core.application

import org.ptilo.core.domain.*

class PresetCollectionScheduler(
    private val collector: PresetCollectorUseCases,
    private val settings: SettingsRepository,
    private val accounts: AccountRepository,
    private val clock: () -> Long = ::currentTimeMillis
) {
    fun conditions(): PresetCollectionConditions = settings.load().search.collectionConditions

    suspend fun runDue(trigger: PresetCollectionTrigger, presetId: String? = null,
                       mode: PresetCollectionMode? = null, allowed: () -> Boolean = { true }): List<PresetCollectionRun> {
        val accountId = accounts.getActiveAccount()?.userId ?: return emptyList()
        val presets = settings.load().searchPresets
        val now = clock()
        collector.repository.deleteMissing(accountId, presets.mapTo(mutableSetOf()) { it.id }, now)
        val today = pixivPublicationDay(now).toString()
        return buildList {
            for (preset in presets) {
                if (!allowed() || accounts.getActiveAccount()?.userId != accountId) break
                if (presetId != null && preset.id != presetId || !preset.collectionConfig.automatic || preset.query.isBlank()) continue
                val config = preset.collectionConfig
                if (trigger == PresetCollectionTrigger.STARTUP && !config.onStartup ||
                    trigger == PresetCollectionTrigger.PRESET_OPEN && !config.onOpen ||
                    trigger == PresetCollectionTrigger.NETWORK_RESTORED && !config.onNetworkRestored) continue
                val filter = filterFromSearchPreset(preset)
                val historical = !config.unrestrictedTimeRange && filter.durationBucket == null && filter.endDate?.let { it < today } == true
                val modes = if (mode != null) listOf(mode) else listOf(PresetCollectionMode.INCREMENTAL, PresetCollectionMode.SNAPSHOT_REFRESH)
                val version = collector.activeRevision(preset) ?: continue
                for (candidate in modes) {
                    if (!allowed() || accounts.getActiveAccount()?.userId != accountId) break
                    if (historical && candidate == PresetCollectionMode.INCREMENTAL) continue
                    val last = collector.repository.lastRun(accountId, version.id, candidate)
                    if (last == null && candidate == PresetCollectionMode.SNAPSHOT_REFRESH &&
                        collector.repository.totals(accountId, version.id, PresetRankQuery()).count == 0L) continue
                    val cooldown = (if (candidate == PresetCollectionMode.INCREMENTAL) config.incrementalMinutes else config.refreshMinutes)
                        .coerceIn(15, 10_080) * 60_000L
                    val due = when (last?.status) {
                        PresetRunStatus.PAUSED -> last.retryAt?.let { it <= now } == true
                        PresetRunStatus.PARTIAL -> last.reason != "coverage_incomplete" && (last.retryAt ?: last.updatedAt + 60_000L) <= now
                        PresetRunStatus.QUEUED, PresetRunStatus.UPDATING, PresetRunStatus.DISCOVERING -> true
                        PresetRunStatus.CANCELLED -> false
                        null -> true
                        else -> last.updatedAt + cooldown <= now
                    }
                    if (due) collector.collect(preset, candidate, trigger, allowed = allowed)?.let { add(it) }
                }
            }
        }
    }
}
