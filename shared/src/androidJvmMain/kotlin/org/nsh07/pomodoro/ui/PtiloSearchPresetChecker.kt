package org.nsh07.pomodoro.ui

import kotlinx.coroutines.delay
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.searchIllustrationsV3
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.filterFromSearchPreset
import java.time.LocalDate

/**
 * 异步检查保存的搜索预设更新（复用 Shaft 原生 [ShaftSearchFilterV3]）。
 */
suspend fun checkSearchPresetsForUpdates(
    pixivUseCases: PixivUseCases,
    presets: List<SearchPreset>,
    force: Boolean
): Pair<List<SearchPreset>, Int> {
    val now = System.currentTimeMillis()
    val todayIso = LocalDate.now().toString()
    val targets = presets.filter { preset ->
        preset.autoCheckEnabled && (force || now - preset.lastCheckedAt >= 5 * 60 * 1000L)
    }
    if (targets.isEmpty()) return presets to -1

    var updatedPresets = presets
    var totalUpdatedPresets = 0
    for (preset in targets) {
        val resp = pixivUseCases.searchIllustrationsV3(
            query = preset.query,
            filter = filterFromSearchPreset(preset),
            todayIso = todayIso,
            limit = 40
        )
        if (resp.ok) {
            val fetched = resp.data?.items.orEmpty()
            val newCountByTop = when (val prevTop = preset.lastTopIllustId) {
                null -> 0
                else -> {
                    val idx = fetched.indexOfFirst { it.id == prevTop }
                    when {
                        idx >= 0 -> idx
                        fetched.isEmpty() -> 0
                        else -> fetched.count { it.id > prevTop }
                            .coerceAtLeast(if (fetched.size > preset.lastKnownCount) fetched.size - preset.lastKnownCount else 0)
                    }
                }
            }
            val delta = (fetched.size - preset.lastKnownCount).coerceAtLeast(0)
            if (newCountByTop > 0 || delta > 0) totalUpdatedPresets++
            updatedPresets = updatedPresets.map { current ->
                if (current.id == preset.id) {
                    current.copy(
                        lastCheckedAt = System.currentTimeMillis(),
                        unreadNewCount = maxOf(current.unreadNewCount, newCountByTop),
                        countDelta = maxOf(current.countDelta, delta)
                    )
                } else current
            }
        }
        delay(250L)
    }
    return updatedPresets to totalUpdatedPresets
}
