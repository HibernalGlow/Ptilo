package org.nsh07.pomodoro.ui

import kotlinx.coroutines.delay
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.domain.SearchPreset

/**
 * 异步检查保存的搜索预设更新（从 PtiloPixivPanel 抽离，保持主面板精简）。
 */
suspend fun checkSearchPresetsForUpdates(
    pixivUseCases: PixivUseCases,
    presets: List<SearchPreset>,
    force: Boolean
): Pair<List<SearchPreset>, Int> {
    val now = System.currentTimeMillis()
    val targets = presets.filter { preset ->
        preset.autoCheckEnabled && (force || now - preset.lastCheckedAt >= 5 * 60 * 1000L)
    }
    if (targets.isEmpty()) return presets to -1

    var updatedPresets = presets
    var totalUpdatedPresets = 0
    for (preset in targets) {
        val resp = pixivUseCases.searchIllustrations(
            query = preset.query,
            sort = preset.sort,
            aiFilter = preset.aiFilter,
            r18Filter = preset.r18Filter,
            sizeFilter = preset.sizeFilter,
            searchTarget = preset.searchTarget,
            startDate = preset.startDate,
            endDate = preset.endDate,
            minBookmarks = preset.minBookmarks,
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
