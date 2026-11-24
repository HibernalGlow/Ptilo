package org.ptilo.reader

/*
 * Kototoro / Operation bindings 注释停用，目前暂时用不上。
 */
/*

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import org.ptilo.reader.kototoro.core.FloatRect
import org.ptilo.reader.kototoro.core.MutableReaderScene
import org.ptilo.reader.kototoro.core.ReaderFrame
import org.ptilo.reader.kototoro.core.ReaderViewport

/**
 * Renders one [MutableReaderScene] frame into Compose using the pixel rectangles computed by the
 * Kototoro engine. The engine owns geometry; this composable only translates scene px into Dp
 * offsets/sizes. Shared by the image and novel engine layouts.
 *
 * @param originPx viewport's left (horizontal) or top (vertical) coordinate in scene space.
 *   It is ALWAYS the viewport origin — never a content translation — so RTL needs no extra sign:
 *   the scene bounds already encode direction and `resolveViewportOriginForPage` returns this origin.
 */
@Composable
fun SceneCanvas(
    scene: MutableReaderScene,
    originPx: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    renderNode: @Composable (pageIndex: Int, rect: FloatRect, zIndex: Float) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "engine_page",
    contentDescription: (pageIndex: Int) -> String = { "" },
    onFrame: (ReaderFrame) -> Unit = {},
) {
    if (viewportWidthPx <= 0f || viewportHeightPx <= 0f) return
    val density = LocalDensity.current
    val horizontal = scene.readingDirection.isHorizontal

    val viewport = remember(originPx, viewportWidthPx, viewportHeightPx, horizontal) {
        val bounds = if (horizontal) {
            FloatRect.fromLtwh(originPx, 0f, viewportWidthPx, viewportHeightPx)
        } else {
            FloatRect.fromLtwh(0f, originPx, viewportWidthPx, viewportHeightPx)
        }
        ReaderViewport(bounds)
    }
    val frame = remember(viewport, scene.revision) { scene.resolve(viewport) }

    LaunchedEffect(frame) { onFrame(frame) }

    Box(modifier = modifier, contentAlignment = Alignment.TopStart) {
        frame.visibleNodes.forEach { node ->
            val pageIndex = scene.indexOf(node.pageId)
            if (pageIndex < 0) return@forEach
            // Translate full page bounds into viewport-local px; use sceneBounds (not the clipped
            // visibleRegion) so a partially visible page keeps its true size.
            val localLeft = node.sceneBounds.left - frame.viewport.bounds.left
            val localTop = node.sceneBounds.top - frame.viewport.bounds.top
            val desc = contentDescription(pageIndex)

            key(node.pageId.value) {
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(density) { localLeft.toDp() },
                            y = with(density) { localTop.toDp() },
                        )
                        .size(
                            width = with(density) { node.sceneBounds.width.toDp() },
                            height = with(density) { node.sceneBounds.height.toDp() },
                        )
                        .testTag("${testTagPrefix}_$pageIndex")
                        .semantics(mergeDescendants = true) {
                            role = Role.Image
                            if (desc.isNotBlank()) this.contentDescription = desc
                        },
                ) {
                    renderNode(pageIndex, node.sceneBounds, node.zIndex.toFloat())
                }
            }
        }
    }
}

*/
