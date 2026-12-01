package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.view_day

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun IllustInspectorHeader(
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    sidebarPinned: Boolean,
    isPhone: Boolean,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onToggleSidebarPinned: (Boolean) -> Unit,
    onClose: () -> Unit,
    artworkTabs: (@Composable () -> Unit)? = null,
    showCloseButton: Boolean = true,
    defaultSpotlightExpanded: Boolean = false,
    spotlightContextLabel: String? = null,
    onToggleDefaultSpotlight: ((Boolean) -> Unit)? = null,
    contentLayout: org.ptilo.core.domain.DetailContentLayout = org.ptilo.core.domain.DetailContentLayout.CLASSIC,
    onChangeContentLayout: ((org.ptilo.core.domain.DetailContentLayout) -> Unit)? = null,
    title: String = "作品详情"
) {
    val headerBadgeShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        groupKey = "detail_header_badge",
        index = 0
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (artworkTabs != null) {
                artworkTabs()
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = headerBadgeShape,
                        color = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(Res.drawable.view_day),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = typography.titleMediumEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            /* 弹出模式（默认弹开大图）顶栏开关已注释停用
            if (onToggleDefaultSpotlight != null) {
                DetailSpotlightDefaultToggleButton(
                    defaultExpanded = defaultSpotlightExpanded,
                    onToggleDefault = onToggleDefaultSpotlight,
                    contextLabel = spotlightContextLabel,
                    compactIconOnly = true
                )
            }
            */
            /* 球冠模式暂已注释停用
            if (onChangeContentLayout != null) {
                DetailContentLayoutToggleButton(
                    contentLayout = contentLayout,
                    onChangeContentLayout = onChangeContentLayout
                )
            }
            */
            if (!isPhone && presentationStyle == DetailPresentationStyle.SIDE_PANEL) {
                DetailSidebarPinButton(
                    pinned = sidebarPinned,
                    onToggle = { onToggleSidebarPinned(!sidebarPinned) }
                )
            }
            if (!isPhone) {
                DetailStyleSwitcher(
                    presentationStyle = presentationStyle,
                    sidebarSide = sidebarSide,
                    onChangeStyle = onChangeStyle
                )
            }
            if (showCloseButton) {
                FilledTonalIconButton(
                    onClick = onClose,
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
