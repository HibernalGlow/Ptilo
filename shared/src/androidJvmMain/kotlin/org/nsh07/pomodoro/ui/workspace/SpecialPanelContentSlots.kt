package org.nsh07.pomodoro.ui.workspace

import androidx.compose.runtime.Composable
import org.ptilo.core.contracts.IllustSummaryDto

/**
 * 特殊界面（搜索、设置等）气泡宿主的内容插槽配置。
 *
 * 采用插槽注入方式解耦底层工作区宿主与上层业务页面（PtiloSearchPage、PtiloSettingsScreen），
 * 避免在工作区容器中直接产生对大型业务界面的紧耦合依赖。
 */
data class SpecialPanelContentSlots(
    val searchPanelContent: (@Composable (
        workspace: ArtistWorkspace,
        selectedIllustId: Long?,
        onSelectIllust: (IllustSummaryDto) -> Unit,
        onMinimize: () -> Unit,
        onDismiss: () -> Unit
    ) -> Unit)? = null,
    val settingsPanelContent: (@Composable (
        onMinimize: () -> Unit,
        onDismiss: () -> Unit,
        onSubPageActiveChange: (Boolean) -> Unit
    ) -> Unit)? = null
)
