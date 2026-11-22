package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.*

private const val previewTime = 1_795_219_200_000L

@Preview(name = "热度榜 · 空榜", widthDp = 360, heightDp = 480)
@Composable private fun PresetEmptyPreview() = PresetExample(false, null, false)

@Preview(name = "热度榜 · 采集中", widthDp = 412, heightDp = 550)
@Composable private fun PresetRunningPreview() = PresetExample(false, PresetRunStatus.DISCOVERING, false)

@Preview(name = "热度榜 · 部分完成", widthDp = 820, heightDp = 520)
@Composable private fun PresetPartialPreview() = PresetExample(true, PresetRunStatus.PARTIAL, false)

@Preview(name = "热度榜 · 归档", widthDp = 820, heightDp = 520)
@Composable private fun PresetArchivePreview() = PresetExample(true, PresetRunStatus.COMPLETED, true)

@Composable
private fun PresetExample(dark: Boolean, status: PresetRunStatus?, archived: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            val run = status?.let {
                PresetCollectionRun(
                    "example", "v1", 1, PresetCollectionMode.BACKFILL,
                    PresetCollectionTrigger.MANUAL, it, PresetCollectionCheckpoint("2026-11-21", emptyList()),
                    previewTime, previewTime, 6, 42, 138, if (it == PresetRunStatus.PARTIAL) "page_budget" else null
                )
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetRankingSummary(
                    title = "示例插画预设",
                    archived = archived,
                    totals = if (run == null) PresetRankTotals(0, 0, null, 0, null, 0)
                    else PresetRankTotals(42, 41, 150.5, 20_000, previewTime, 0),
                    run = run,
                    busy = false,
                    error = null,
                    hasRows = run != null
                )
                PresetRankingFilters(PresetRankQuery(), {}, {}, {})
                if (run != null) {
                    val sampleRow = PresetRankRow(
                        CollectedPresetWork(42, "林间图书馆", 3, "示例画师", "", listOf("森林"), 0, 0, previewTime, "2026-11-21", 500, 5000),
                        previewTime, 500.0, null, null
                    )
                    PresetRankBadgeOverlay(1, sampleRow, PresetRankSort.BOOKMARKS, {})
                }
            }
        }
    }
}
