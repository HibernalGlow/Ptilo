package org.nsh07.pomodoro.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.reader.ReaderPreferences
import org.ptilo.reader.SceneCanvas
import org.ptilo.reader.nearestPageOrigin
import org.ptilo.reader.rememberSceneScrollState
import org.ptilo.reader.sceneDrag
import org.ptilo.reader.kototoro.core.FloatRect
import org.ptilo.reader.kototoro.core.MutableReaderScene
import org.ptilo.reader.kototoro.core.PageId
import org.ptilo.reader.kototoro.core.ReaderFrame
import org.ptilo.reader.kototoro.core.ReaderViewport

/**
 * Novel layout driven by the Kototoro engine. Each measured text page is a scene page with an
 * exact pixel size; [SceneCanvas] places it and this composable renders that page's pieces inside
 * the engine rect. Classic pager/scroll remains available via `preferences.engineLayout = false`.
 */
@Composable
internal fun NovelEngineViewport(
    layout: ReaderLayout,
    session: ReaderSession,
    preferences: ReaderPreferences,
    settings: PtiloSettings,
    style: TextStyle,
    speech: ReaderSpeechState,
    innerWidthPx: Int,
    innerHeightPx: Int,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    autoScroll: Boolean,
    onToggleChrome: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (layout.pages.isEmpty()) return
    val density = LocalDensity.current
    val snapSpec: AnimationSpec<Float> = motionScheme.defaultSpatialSpec()
    val paged = preferences.mode == "paged"
    val scene = remember(layout, innerWidthPx, innerHeightPx, paged, preferences.rightToLeft) {
        buildNovelScene(layout.pages.size, innerWidthPx, innerHeightPx, paged, preferences.rightToLeft)
    }
    val extent = if (scene.readingDirection.isHorizontal) viewportWidthPx else viewportHeightPx
    val maxOrigin = scrollMax(scene, extent)
    val restoreOrigin = remember(session, layout.pages.size, extent) {
        val page = layout.pageAt(session.offset).coerceIn(0, layout.pages.size - 1)
        scene.resolveViewportOriginForPage(PageId(page.toLong()), extent) ?: 0f
    }
    val scroll = rememberSceneScrollState(restoreOrigin)

    var restoring by remember { mutableStateOf(true) }
    LaunchedEffect(restoreOrigin) {
        restoring = true
        scroll.snapTo(restoreOrigin, maxOrigin)
        restoring = false
    }

    // Auto-scroll advances the engine origin instead of a LazyList scroll offset.
    LaunchedEffect(autoScroll, preferences.autoScrollSpeed, scene) {
        if (!autoScroll) return@LaunchedEffect
        while (true) {
            delay(50)
            val next = scroll.value + preferences.autoScrollSpeed * density.density * 0.05f
            if (next >= maxOrigin) break
            scroll.snapTo(next, maxOrigin)
        }
    }

    var lastSource by remember { mutableIntStateOf(-1) }
    val chrome = modifier
        .sceneDrag(scroll, scene, extent)
        .readerSingleTap(layout, preferences.rightToLeft) { tap, widthPx ->
            if (session.selection != null) {
                session.selection = null
                return@readerSingleTap
            }
            val ratio = tap.x / widthPx.coerceAtLeast(1)
            val step = when {
                ratio < 0.25f -> if (preferences.rightToLeft) 1 else -1
                ratio > 0.75f -> if (preferences.rightToLeft) -1 else 1
                else -> 0
            }
            if (step == 0) {
                onToggleChrome()
                return@readerSingleTap
            }
            val active = scene.indexOf(PageId(currentPageId(scene, scroll.value, extent)))
            val target = (active + step).coerceIn(0, layout.pages.size - 1)
            scene.resolveViewportOriginForPage(PageId(target.toLong()), extent)?.let { origin ->
                scroll.animateToAsync(origin, maxOrigin, snapSpec)
            }
        }

    SceneCanvas(
        scene = scene,
        originPx = scroll.origin.value,
        viewportWidthPx = viewportWidthPx,
        viewportHeightPx = viewportHeightPx,
        testTagPrefix = "novel_engine_page",
        modifier = chrome,
        onFrame = { frame -> reportProgress(frame, scene, layout, restoring) { source ->
            if (source != lastSource) {
                lastSource = source
                session.visible(source)
            }
        } },
        renderNode = { index, _, _ ->
            Column(Modifier.fillMaxWidth().fillMaxHeight()) {
                layout.pages.getOrNull(index)?.forEach { piece ->
                    ReaderPieceView(piece, session, style, settings, preferences, speech, onMessage)
                }
            }
        },
    )
}

private fun scrollMax(scene: MutableReaderScene, extent: Float): Float = scene.totalSceneExtent - extent

/** Current page id at [origin] from the engine frame's progress anchor. */
private fun currentPageId(scene: MutableReaderScene, origin: Float, extent: Float): Long {
    val bounds = if (scene.readingDirection.isHorizontal) {
        FloatRect.fromLtwh(origin, 0f, extent, extent)
    } else {
        FloatRect.fromLtwh(0f, origin, extent, extent)
    }
    return scene.resolve(ReaderViewport(bounds)).progress.activePageId?.value ?: 0L
}

/** Map engine progress (active page + intra-page offset) back to a novel source offset. */
private fun reportProgress(
    frame: ReaderFrame,
    scene: MutableReaderScene,
    layout: ReaderLayout,
    restoring: Boolean,
    out: (Int) -> Unit,
) {
    if (restoring) return
    val id = frame.progress.activePageId ?: return
    val pageIndex = scene.indexOf(id)
    val page = layout.pages.getOrNull(pageIndex) ?: return
    val first = page.firstOrNull() ?: return
    val intra = frame.progress.intraPageOffsetPx
    var consumed = 0f
    var source = first.start
    for (piece in page) {
        if (consumed + piece.height >= intra) {
            source = piece.start
            break
        }
        consumed += piece.height
        source = piece.end
    }
    out(source)
}
