package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme

@Composable
private fun DetailSpotlightPreviewFrame(
    darkTheme: Boolean,
    edge: DetailSpotlightEdge,
    expanded: Boolean
) {
    TomatoTheme(darkTheme = darkTheme) {
        Surface(
            color = colorScheme.surfaceContainerLow,
            shape = shapes.extraLarge,
            modifier = Modifier
                .width(if (edge == DetailSpotlightEdge.END) 640.dp else 360.dp)
                .height(if (edge == DetailSpotlightEdge.END) 400.dp else 560.dp)
                .padding(12.dp)
        ) {
            val progress = if (expanded) 1f else 0f
            if (edge == DetailSpotlightEdge.END) {
                Row(Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (expanded) "主图按比例弹开态" else "标准主图区",
                            style = typography.titleMedium,
                            color = colorScheme.onPrimaryContainer
                        )
                        DetailSpotlightDefaultToggleButton(
                            defaultExpanded = expanded,
                            onToggleDefault = {},
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(if (expanded) 82.dp else 230.dp)
                            .fillMaxHeight()
                            .background(colorScheme.surfaceContainer)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("作品标题", style = typography.titleSmall)
                            Text("画师 · 标签 · 推荐 · 评论", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                        DetailSpotlightEdgeOverlay(
                            progress = progress,
                            edge = DetailSpotlightEdge.END,
                            onCollapse = {}
                        )
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(if (expanded) 1f else 0.55f)
                            .clip(shapes.extraLarge)
                            .background(colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (expanded) "侧栏主图按比例弹开态" else "标准主图区",
                            style = typography.titleMedium,
                            color = colorScheme.onPrimaryContainer
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (expanded) Modifier.height(86.dp) else Modifier.weight(0.45f))
                            .clip(shapes.large)
                            .background(colorScheme.surfaceContainer)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("元信息 · 标签 · 相关推荐", style = typography.titleSmall)
                            Text("推至底部边缘，点击即可恢复", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                        DetailSpotlightEdgeOverlay(
                            progress = progress,
                            edge = DetailSpotlightEdge.BOTTOM,
                            onCollapse = {}
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewDetailSpotlightEndExpandedLight() {
    DetailSpotlightPreviewFrame(darkTheme = false, edge = DetailSpotlightEdge.END, expanded = true)
}

@Preview
@Composable
private fun PreviewDetailSpotlightEndExpandedDark() {
    DetailSpotlightPreviewFrame(darkTheme = true, edge = DetailSpotlightEdge.END, expanded = true)
}

@Preview
@Composable
private fun PreviewDetailSpotlightBottomExpandedLight() {
    DetailSpotlightPreviewFrame(darkTheme = false, edge = DetailSpotlightEdge.BOTTOM, expanded = true)
}
