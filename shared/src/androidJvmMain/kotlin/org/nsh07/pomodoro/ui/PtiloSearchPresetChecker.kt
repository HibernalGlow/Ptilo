package org.nsh07.pomodoro.ui

import kotlinx.coroutines.delay
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.searchIllustrationsV3
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.filterFromSearchPreset
import org.ptilo.core.domain.shaftSearchKeyword
import java.time.LocalDate

internal const val SEARCH_PRESET_SNAPSHOT_LIMIT = 40

internal fun List<IllustSummaryDto>.presetPageIds(): List<Long> =
    take(SEARCH_PRESET_SNAPSHOT_LIMIT).map { it.id }.distinct()

/** 异步比较搜索预设首屏中的作品，不以返回数量或排序位置判断更新。 */
suspend fun checkSearchPresetsForUpdates(
    pixivUseCases: PixivUseCases,
    presets: List<SearchPreset>,
    force: Boolean,
    collected: Set<String> = emptySet()
): Pair<List<SearchPreset>, Int> {
    val now = System.currentTimeMillis()
    val todayIso = LocalDate.now().toString()
    val targets = presets.filter { preset ->
        preset.id !in collected && preset.autoCheckEnabled && (force || now - preset.lastCheckedAt >= 5 * 60 * 1000L)
    }
    if (targets.isEmpty()) return presets to -1

    var updatedPresets = presets
    var totalUpdatedPresets = 0
    for (preset in targets) {
        val filter = filterFromSearchPreset(preset)
        val resp = pixivUseCases.searchIllustrationsV3(
            query = shaftSearchKeyword(preset.query),
            filter = filter,
            todayIso = todayIso,
            limit = SEARCH_PRESET_SNAPSHOT_LIMIT
        )
        val page = resp.data
        if (resp.ok && page != null) {
            val latestIds = page.items.presetPageIds()
            // Keep the last acknowledged page so subsequent checks do not dismiss unread works.
            // Legacy presets without a snapshot have nothing comparable: seed them without a badge.
            val baseline = preset.lastWorkIds
            val unread = baseline?.toHashSet()?.let { seen -> latestIds.count { it !in seen } } ?: 0
            if (unread > 0) totalUpdatedPresets++
            val checked = preset.copy(
                lastWorkIds = baseline ?: latestIds,
                lastKnownCount = if (baseline == null) page.items.size else preset.lastKnownCount,
                lastTopIllustId = if (baseline == null) latestIds.firstOrNull() else preset.lastTopIllustId,
                lastCheckedAt = System.currentTimeMillis(),
                unreadNewCount = unread,
                countDelta = 0
            )
            updatedPresets = updatedPresets.map { if (it.id == preset.id) checked else it }
        }
        delay(250L)
    }
    return updatedPresets to totalUpdatedPresets
}

/** Discard late checks for a preset that has since been opened, edited, or removed. */
internal fun mergeSearchPresetChecks(
    current: List<SearchPreset>,
    before: List<SearchPreset>,
    checked: List<SearchPreset>
): List<SearchPreset> {
    val checkedById = checked.associateBy { it.id }
    val replacements = before.associateWith { checkedById[it.id] }
    return current.map { replacements[it] ?: it }
}
