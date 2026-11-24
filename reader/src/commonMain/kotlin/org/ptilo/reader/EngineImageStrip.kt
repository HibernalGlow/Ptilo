package org.ptilo.reader

/*
 * Kototoro / Operation bindings 注释停用，目前暂时用不上。
 */
/*

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.ptilo.reader.bindings.ReaderEngine
import org.ptilo.reader.bindings.ReadingDirection
import org.ptilo.reader.kototoro.core.PageId
import org.ptilo.reader.kototoro.core.ReaderFrame

/**
 * Engine-driven image layout. The Kototoro [PagedReaderScene] computes every page's pixel rect;
 * [SceneCanvas] renders them. Kept beside the classic [PagedImageStrip] so users can switch
 * between the hand-rolled pager and this engine placement without losing either.
 */
@Composable
internal fun EngineImageStrip(
    pages: List<ReaderPage>,
    onOpen: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
    direction: ReadingDirection = ReadingDirection.LeftToRight,
    contentDescription: (index: Int) -> String = { "" },
    onCurrentPageChange: (Int) -> Unit = {},
    image: @Composable (index: Int, modifier: Modifier) -> Unit,
) {
    if (pages.isEmpty()) return
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val engine = remember { ReaderEngine() }
        val scene = remember(pages, wPx, hPx, direction) {
            engine.buildPagedScene(pages, wPx.toInt().coerceAtLeast(1), hPx.toInt().coerceAtLeast(1), direction)
        }
        val extent = if (scene.readingDirection.isHorizontal) wPx else hPx
        val startOrigin = remember(scene, initialPage) {
            scene.resolveViewportOriginForPage(PageId(initialPage.coerceIn(pages.indices).toLong()), extent) ?: 0f
        }
        val scroll = rememberSceneScrollState(startOrigin)
        val origin by scroll.origin

        var lastReported by remember { mutableIntStateOf(-1) }
        SceneCanvas(
            scene = scene,
            originPx = origin,
            viewportWidthPx = wPx,
            viewportHeightPx = hPx,
            testTagPrefix = "engine_page",
            contentDescription = contentDescription,
            modifier = Modifier.sceneDrag(scroll, scene, extent),
            onFrame = { frame -> reportActivePage(frame, scene, pages.size) { page ->
                if (page != lastReported) {
                    lastReported = page
                    onCurrentPageChange(page)
                }
            } },
            renderNode = { index, _, _ ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(role = Role.Button, onClickLabel = "查看大图") { onOpen(index) },
                ) {
                    image(index, Modifier.fillMaxSize())
                }
            },
        )
    }
}

/** Translate the engine's active page id into an index and forward it. */
private fun reportActivePage(frame: ReaderFrame, scene: org.ptilo.reader.kototoro.core.MutableReaderScene, count: Int, out: (Int) -> Unit) {
    val id = frame.progress.activePageId ?: return
    val index = scene.indexOf(id)
    if (index in 0 until count) out(index)
}

*/
