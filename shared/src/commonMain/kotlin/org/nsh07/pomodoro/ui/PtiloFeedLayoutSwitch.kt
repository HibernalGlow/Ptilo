package org.nsh07.pomodoro.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.contextmenu.ptiloPreferRightClickMenu
import org.nsh07.pomodoro.ui.contextmenu.ptiloSecondaryMenuTrigger
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.detail_dock_center
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.view_day

internal val LocalPtiloUpdateFeedLayout = staticCompositionLocalOf<((FeedLayoutDestination, FeedLayoutMode) -> Unit)?> { null }

@Composable
internal fun PtiloFeedLayoutSwitch(
    destination: FeedLayoutDestination,
    settings: PtiloSettings,
    showLabel: Boolean = false,
    size: Dp = 44.dp,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null
) {
    val update = LocalPtiloUpdateFeedLayout.current ?: return
    val updateSettings = onUpdateSettings ?: LocalPtiloUpdateSettings.current
    val supportsStackLayout = destination == FeedLayoutDestination.QUICK_REVIEW && updateSettings != null
    val stackModeActive = supportsStackLayout && settings.ptiloExtensions.quickReviewUseStackMode
    FeedLayoutSwitch(
        current = destination.mode(settings),
        settings = settings,
        showLabel = showLabel,
        size = size,
        supportsStackLayout = supportsStackLayout,
        stackModeActive = stackModeActive,
        onSelect = { mode ->
            if (stackModeActive && updateSettings != null) {
                updateSettings(
                    settings.copy(
                        ptiloExtensions = settings.ptiloExtensions.copy(
                            quickReviewFeedLayout = mode,
                            quickReviewUseStackMode = false
                        )
                    )
                )
            } else {
                update(destination, mode)
            }
        },
        onSelectStackMode = if (supportsStackLayout && updateSettings != null) {
            { enabled ->
                updateSettings(
                    settings.copy(
                        ptiloExtensions = settings.ptiloExtensions.copy(quickReviewUseStackMode = enabled)
                    )
                )
            }
        } else null,
        onUpdateSettings = updateSettings
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
private fun FeedLayoutSwitch(
    current: FeedLayoutMode,
    settings: PtiloSettings,
    showLabel: Boolean,
    size: Dp = 44.dp,
    supportsStackLayout: Boolean = false,
    stackModeActive: Boolean = false,
    onSelect: (FeedLayoutMode) -> Unit,
    onSelectStackMode: ((Boolean) -> Unit)? = null,
    onUpdateSettings: ((PtiloSettings) -> Unit)?
) {
    var showDensityMenu by remember { mutableStateOf(false) }
    val currentLabel = when {
        stackModeActive -> "卡片栈"
        current == FeedLayoutMode.SOCIAL -> "信息流"
        else -> current.displayName
    }
    val nextAction: () -> Unit
    val targetLabel: String
    val iconRes = when {
        supportsStackLayout && stackModeActive -> {
            targetLabel = FeedLayoutMode.MASONRY.displayName
            nextAction = { onSelect(FeedLayoutMode.MASONRY) }
            Res.drawable.grid_view
        }
        supportsStackLayout && current == FeedLayoutMode.SOCIAL -> {
            targetLabel = "卡片栈"
            nextAction = { onSelectStackMode?.invoke(true) }
            Res.drawable.detail_dock_center
        }
        current == FeedLayoutMode.MASONRY -> {
            targetLabel = "信息流"
            nextAction = { onSelect(FeedLayoutMode.SOCIAL) }
            Res.drawable.view_day
        }
        else -> {
            targetLabel = FeedLayoutMode.MASONRY.displayName
            nextAction = { onSelect(FeedLayoutMode.MASONRY) }
            Res.drawable.grid_view
        }
    }
    val currentLayout = Modifier.semantics { stateDescription = "当前：$currentLabel" }
    val secondaryHint = if (ptiloPreferRightClickMenu) "右键调样式与参数" else "长按调样式与参数"
    val tip = if (onUpdateSettings != null) {
        "当前：$currentLabel · 切换为$targetLabel（$secondaryHint）"
    } else {
        "当前：$currentLabel · 切换为$targetLabel"
    }
    val openDensity: (() -> Unit)? = onUpdateSettings?.let { { showDensityMenu = true } }

    Box {
        if (showLabel) {
            val tooltipState = rememberTooltipState()
            val interactionSource = remember { MutableInteractionSource() }
            val shape = RoundedCornerShape(14.dp)
            val openWithDismiss = openDensity?.let { open ->
                {
                    tooltipState.dismiss()
                    open()
                }
            }
            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
                tooltip = { PlainTooltip { Text(tip) } },
                state = tooltipState,
                enableUserInput = openWithDismiss == null || ptiloPreferRightClickMenu
            ) {
                Surface(
                    shape = shape,
                    color = colorScheme.secondaryContainer,
                    contentColor = colorScheme.onSecondaryContainer,
                    modifier = currentLayout
                        .heightIn(min = size)
                        .clip(shape)
                        .ptiloSecondaryMenuTrigger(openWithDismiss)
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = ripple(),
                            role = Role.Button,
                            onClick = nextAction,
                            onLongClick = openWithDismiss
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(targetLabel, style = typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                }
            }
        } else {
            PtiloExpressiveIconAction(
                icon = iconRes,
                contentDescription = "切换为$targetLabel",
                tooltipText = tip,
                onClick = nextAction,
                onLongClick = openDensity,
                selected = stackModeActive || current == FeedLayoutMode.SOCIAL,
                selectedContainerColor = if (stackModeActive) colorScheme.tertiaryContainer else colorScheme.secondaryContainer,
                selectedContentColor = if (stackModeActive) colorScheme.onTertiaryContainer else colorScheme.onSecondaryContainer,
                size = size,
                morphGroupKey = "feed_layout_switch",
                morphIndex = 0,
                modifier = currentLayout
            )
        }

        if (onUpdateSettings != null) {
            PtiloFeedDensityPopover(
                expanded = showDensityMenu,
                currentMode = current,
                settings = settings,
                supportsStackLayout = supportsStackLayout,
                stackModeActive = stackModeActive,
                onSelectMode = onSelect,
                onSelectStackMode = onSelectStackMode,
                onUpdateSettings = onUpdateSettings,
                onDismiss = { showDensityMenu = false }
            )
        }
    }
}

/** Keeps the action fixed on the right; only the filters scroll when the pane is narrow. */
@Composable
internal fun PtiloFeedLayoutFilterBar(
    destination: FeedLayoutDestination,
    settings: PtiloSettings,
    showSwitch: Boolean = true,
    filters: @Composable RowScope.() -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val showLabel = maxWidth >= 400.dp && LocalDensity.current.fontScale <= 1.3f
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = filters
            )
            if (showSwitch) PtiloFeedLayoutSwitch(destination, settings, showLabel)
        }
    }
}
