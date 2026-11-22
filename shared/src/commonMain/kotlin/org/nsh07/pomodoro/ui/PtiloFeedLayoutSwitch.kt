package org.nsh07.pomodoro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.view_day

internal val LocalPtiloUpdateFeedLayout = staticCompositionLocalOf<((FeedLayoutDestination, FeedLayoutMode) -> Unit)?> { null }

@Composable
internal fun PtiloFeedLayoutSwitch(
    destination: FeedLayoutDestination,
    settings: PtiloSettings,
    showLabel: Boolean = false
) {
    val update = LocalPtiloUpdateFeedLayout.current ?: return
    FeedLayoutSwitch(destination.mode(settings), showLabel) { update(destination, it) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FeedLayoutSwitch(
    current: FeedLayoutMode,
    showLabel: Boolean,
    onSelect: (FeedLayoutMode) -> Unit
) {
    val target = current.otherLayout()
    val label = if (target == FeedLayoutMode.SOCIAL) "信息流" else target.displayName
    val iconRes = if (target == FeedLayoutMode.SOCIAL) Res.drawable.view_day else Res.drawable.grid_view
    val currentLayout = Modifier.semantics { stateDescription = "当前：${current.displayName}" }
    val tip = "当前：${current.displayName} · 切换为${target.displayName}"
    if (showLabel) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
            tooltip = { PlainTooltip { Text(tip) } },
            state = rememberTooltipState()
        ) {
            FilledTonalButton(
                onClick = { onSelect(target) },
                shape = RoundedCornerShape(14.dp),
                modifier = currentLayout.heightIn(min = 44.dp)
            ) {
                Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, maxLines = 1, softWrap = false)
            }
        }
    } else {
        PtiloExpressiveIconAction(
            icon = iconRes,
            contentDescription = "切换为${target.displayName}",
            tooltipText = tip,
            onClick = { onSelect(target) },
            selected = current == FeedLayoutMode.SOCIAL,
            selectedContainerColor = colorScheme.secondaryContainer,
            selectedContentColor = colorScheme.onSecondaryContainer,
            size = 44.dp,
            morphGroupKey = "feed_layout_switch",
            morphIndex = 0,
            modifier = currentLayout
        )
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
