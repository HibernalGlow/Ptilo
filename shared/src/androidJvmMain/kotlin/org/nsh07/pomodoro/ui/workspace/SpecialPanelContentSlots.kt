package org.nsh07.pomodoro.ui.workspace

import androidx.compose.runtime.Composable
import org.ptilo.core.contracts.IllustSummaryDto

/**
 * 特殊界面（搜索、本地热度榜、设置等）气泡宿主的内容插槽配置。
 *
 * 采用插槽注入方式解耦底层工作区宿主与上层业务页面，
 * 并统一提供 [bottomBarBubbleSlot] 以便搜索/本地榜气泡在底栏内直接切换其他气泡。
 */
data class SpecialPanelContentSlots(
    val searchPanelContent: (@Composable (
        workspace: ArtistWorkspace,
        selectedIllustId: Long?,
        onSelectIllust: (IllustSummaryDto) -> Unit,
        onMinimize: () -> Unit,
        onDismiss: () -> Unit,
        bottomBarBubbleSlot: (@Composable () -> Unit)?
    ) -> Unit)? = null,
    val localRankingPanelContent: (@Composable (
        workspace: ArtistWorkspace,
        selectedIllustId: Long?,
        onSelectIllust: (IllustSummaryDto) -> Unit,
        onMinimize: () -> Unit,
        onDismiss: () -> Unit,
        bottomBarBubbleSlot: (@Composable () -> Unit)?
    ) -> Unit)? = null,
    val settingsPanelContent: (@Composable (
        onMinimize: () -> Unit,
        onDismiss: () -> Unit,
        onSubPageActiveChange: (Boolean) -> Unit
    ) -> Unit)? = null
)
