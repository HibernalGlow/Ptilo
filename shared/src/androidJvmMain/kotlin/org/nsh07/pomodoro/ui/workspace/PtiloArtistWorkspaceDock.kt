package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.detail_dock_bottom
import tomato.shared.generated.resources.detail_dock_center
import tomato.shared.generated.resources.download

@Composable
internal fun ArtistWorkspaceDock(
    hasActiveWork: Boolean,
    multiSelectMode: Boolean,
    selectedCount: Int,
    onBack: () -> Unit,
    onToggleRangeSelect: () -> Unit,
    onEnterSelection: () -> Unit,
    onExitSelection: () -> Unit,
    onDownload: () -> Unit,
    onOpenAnother: () -> Unit,
    onDismiss: () -> Unit,
    onToggleFloating: (() -> Unit)? = LocalToggleWorkspaceFloating.current,
    windowMode: WorkspaceWindowMode = LocalWorkspaceWindowMode.current,
    modifier: Modifier = Modifier,
    workspaceBubbles: @Composable () -> Unit = {}
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ArtistWorkspaceDockIcon(
                icon = Res.drawable.arrow_back,
                label = if (hasActiveWork) "返回上一级" else "返回发现流（保留工作区）",
                onClick = onBack
            )
            if (multiSelectMode) {
                FilledTonalButton(
                    onClick = onToggleRangeSelect,
                    modifier = Modifier.weight(1f, fill = false),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "已选 $selectedCount · 时间/数量",
                        style = typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                ArtistWorkspaceDockIcon(Res.drawable.check, "进入多选（支持按时间段与数量）", onEnterSelection)
            }
            ArtistWorkspaceDockIcon(
                icon = Res.drawable.download,
                label = if (multiSelectMode) "下载所选作品" else "批量下载",
                onClick = onDownload,
                enabled = !multiSelectMode || selectedCount > 0
            )
            if (multiSelectMode) {
                ArtistWorkspaceDockIcon(Res.drawable.clear, "退出多选", onExitSelection)
            } else {
                val stageHostsWindowActions =
                    windowMode == WorkspaceWindowMode.FLOATING && LocalFloatingStageHostsWindowActions.current
                if (onToggleFloating != null && !stageHostsWindowActions) {
                    val isFloating = windowMode == WorkspaceWindowMode.FLOATING
                    ArtistWorkspaceDockIcon(
                        icon = if (isFloating) Res.drawable.detail_dock_center else Res.drawable.detail_dock_bottom,
                        label = if (isFloating) "切换为独占全屏" else "切换为悬浮台",
                        onClick = onToggleFloating,
                        modifier = Modifier.testTag("artist_dock_toggle_floating")
                    )
                }
                ArtistWorkspaceDockIcon(Res.drawable.add, "同画师新开独立工作区", onOpenAnother)
                if (!stageHostsWindowActions) {
                    ArtistWorkspaceDockIcon(Res.drawable.clear, "关闭当前工作区", onDismiss, destructive = true)
                }
            }
            if (windowMode != WorkspaceWindowMode.FLOATING) {
                workspaceBubbles()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ArtistWorkspaceDockIcon(
    icon: DrawableResource,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
    modifier: Modifier = Modifier
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        shapes = IconButtonDefaults.shapes(),
        colors = if (destructive) {
            IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = colorScheme.errorContainer,
                contentColor = colorScheme.onErrorContainer
            )
        } else {
            IconButtonDefaults.filledTonalIconButtonColors()
        },
        modifier = modifier.size(48.dp)
    ) {
        Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(18.dp))
    }
}
