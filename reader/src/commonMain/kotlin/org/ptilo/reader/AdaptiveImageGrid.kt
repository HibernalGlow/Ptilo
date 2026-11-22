package org.ptilo.reader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Adaptive multi-image grid.
 *
 * [ReaderLayout] decides how many pages fit and where each one goes from the
 * viewport size and each page's aspect ratio; this composable only renders that
 * plan. Adjacent images are separated by [ReaderTokens.gap].
 */
@Composable
internal fun AdaptiveImageGrid(
    pages: List<ReaderPage>,
    tokens: ReaderTokens,
    onOpen: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: (index: Int) -> String = { "" },
    itemShape: Shape,
    image: @Composable (index: Int, modifier: Modifier) -> Unit,
) {
    if (pages.isEmpty()) return

    val motion = motionScheme
    BoxWithConstraints(modifier = modifier) {
        val layout = ReaderLayout.arrange(
            pages = pages,
            viewportWidth = maxWidth.value,
            viewportHeight = maxHeight.value,
            gap = tokens.gap.value,
            targetColumnWidth = tokens.targetColumnWidth.value,
            maxColumns = tokens.maxColumns,
            placeholderAspectRatio = ReaderDefaults.PlaceholderAspectRatio,
        )

        Box(modifier = Modifier.fillMaxSize()) {
            layout.placements.forEach { placed ->
                val page = pages[placed.index]
                val interactionSource = remember(placed.index) { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (pressed) 0.96f else 1f,
                    animationSpec = motion.defaultSpatialSpec(),
                    label = "reader_page_press_${placed.index}",
                )
                val desc = contentDescription(placed.index)

                Surface(
                    shape = itemShape,
                    color = Color.Transparent,
                    modifier = Modifier
                        .offset(x = placed.x.dp, y = placed.y.dp)
                        .size(width = placed.width.dp, height = placed.height.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(itemShape)
                        .testTag("adaptive_page_${placed.index}")
                        .semantics { if (desc.isNotBlank()) this.contentDescription = desc }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "查看第 ${placed.index + 1} 张",
                        ) { onOpen(placed.index) },
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        image(placed.index, Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}
