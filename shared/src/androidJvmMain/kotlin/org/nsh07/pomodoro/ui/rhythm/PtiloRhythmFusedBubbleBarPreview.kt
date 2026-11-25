package org.nsh07.pomodoro.ui.rhythm

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.PulseHubCard
import org.nsh07.pomodoro.ui.PulseHubCardKind
import org.nsh07.pomodoro.ui.hub.PtiloGlobalHubAction
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.workspace.ArtistWorkspace
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restore

private val previewWorkspace = ArtistWorkspace(
    workspaceId = "preview_workspace",
    artistId = 1001L,
    artistName = "预览画师"
)

private val previewInterruptCard = PulseHubCard(
    kind = PulseHubCardKind.RESUME_PROGRESS,
    title = "恢复阅读进度",
    compactLabel = "恢复进度",
    detailText = "上次看到第 12 项 · 点击立即恢复",
    actionLabel = "恢复",
    icon = Res.drawable.restore,
    isPriorityInterrupt = true,
    onPrimaryAction = {},
    onDismiss = {},
    onMuteForSession = {}
)

private val previewStatsCard = PulseHubCard(
    kind = PulseHubCardKind.TODAY_STATS,
    title = "今日浏览 128 张",
    compactLabel = "统计",
    detailText = "较昨日 +12% · 点击查看本周统计",
    actionLabel = "查看",
    icon = Res.drawable.restore,
    onPrimaryAction = {}
)

private val previewActions = listOf(
    PtiloGlobalHubAction("preview_refresh", "刷新当前页", Res.drawable.refresh, isPrimary = true, onClick = {}),
    PtiloGlobalHubAction("preview_review", "快速回顾", Res.drawable.play, onClick = {})
)

@Preview(name = "融合气泡条 · 360dp 紧凑", widthDp = 360, heightDp = 96)
@Composable
private fun FusedBubbleBarCompactPreview() {
    FusedBubbleBarPreviewHarness(
        entries = listOf(FusedBarEntry.WorkspaceBubble(previewWorkspace), FusedBarEntry.PulseCard(previewStatsCard))
    )
}

@Preview(name = "融合气泡条 · 400dp 高优通知", widthDp = 400, heightDp = 96)
@Composable
private fun FusedBubbleBarInterruptPreview() {
    FusedBubbleBarPreviewHarness(
        entries = listOf(
            FusedBarEntry.Interrupt(previewInterruptCard, progress = 0.6f),
            FusedBarEntry.WorkspaceBubble(previewWorkspace),
            FusedBarEntry.PulseCard(previewStatsCard)
        )
    )
}

@Preview(name = "融合气泡条 · 400dp 浅色", widthDp = 400, heightDp = 96)
@Composable
private fun FusedBubbleBarLightPreview() {
    FusedBubbleBarPreviewHarness(
        entries = listOf(FusedBarEntry.WorkspaceBubble(previewWorkspace)),
        dark = false
    )
}

@Composable
private fun FusedBubbleBarPreviewHarness(
    entries: List<FusedBarEntry>,
    dark: Boolean = true
) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface(color = colorScheme.background, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                PtiloRhythmFusedBubbleBar(
                    entries = entries,
                    registeredActions = previewActions,
                    settings = PtiloSettings(),
                    onOpenFullMenu = {},
                    onCollapse = {},
                    onActivateEntry = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
