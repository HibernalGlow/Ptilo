package org.ptilo.reader

/*
 * Kototoro / Operation bindings 注释停用，目前暂时用不上。
 */
/*

import org.ptilo.reader.bindings.ReadingDirection
import org.ptilo.reader.bindings.ReaderEngine
import org.ptilo.reader.bindings.toSceneDirection
import org.ptilo.reader.kototoro.core.FloatRect
import org.ptilo.reader.kototoro.core.PageGeometryHint
import org.ptilo.reader.kototoro.core.PageId
import org.ptilo.reader.kototoro.core.PagedSpreadConfig
import org.ptilo.reader.kototoro.core.PagedReaderScene
import org.ptilo.reader.kototoro.core.ReaderViewport
import org.ptilo.reader.kototoro.core.SceneReadingDirection
import org.ptilo.reader.kototoro.core.VerticalReaderScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ScenePlacementTest {

    private fun viewport(origin: Float, w: Float, h: Float, horizontal: Boolean) = ReaderViewport(
        if (horizontal) FloatRect.fromLtwh(origin, 0f, w, h) else FloatRect.fromLtwh(0f, origin, w, h)
    )

    @Test
    fun pagedSceneResolvesActivePageAndOrigin() {
        val engine = ReaderEngine()
        val pages = listOf(ReaderPage("1", 1.5f), ReaderPage("2", 0.7f), ReaderPage("3", 0.7f))
        val scene = engine.buildPagedScene(pages, 400, 300, ReadingDirection.LeftToRight)
        assertEquals(3, scene.pageCount)

        val originForSecond = scene.resolveViewportOriginForPage(PageId(1), 400f)
        assertNotNull(originForSecond)
        val frame = scene.resolve(viewport(originForSecond, 400f, 300f, horizontal = true))
        assertEquals(1L, frame.progress.activePageId?.value)
        assertTrue(frame.visibleNodes.isNotEmpty())
        assertTrue(frame.visibleNodes.all { it.sceneBounds.width > 0f && it.sceneBounds.height > 0f })
    }

    @Test
    fun rtlOriginIsViewportLeftCoordinate() {
        val config = PagedSpreadConfig(readingDirection = SceneReadingDirection.RIGHT_TO_LEFT)
        val scene = PagedReaderScene(
            viewportWidth = 400,
            viewportHeight = 300,
            config = config,
            initialSpecs = listOf(
                org.ptilo.reader.kototoro.core.PagedPageSpec(PageId(0), PageGeometryHint.AspectRatio(1f), 0L, 0),
                org.ptilo.reader.kototoro.core.PagedPageSpec(PageId(1), PageGeometryHint.AspectRatio(1f), 0L, 1),
            ),
        )
        val first = scene.resolveViewportOriginForPage(PageId(0), 400f)
        val second = scene.resolveViewportOriginForPage(PageId(1), 400f)
        assertNotNull(first); assertNotNull(second)
        // PagedReaderScene slots advance along +axis (slotIndex * extent) for both directions;
        // RTL affects page placement inside a slot, not the origin stride.
        assertEquals(0f, first)
        assertEquals(400f, second)
    }

    @Test
    fun verticalSceneProgressUsesTopOrigin() {
        val scene = VerticalReaderScene(
            availableWidth = 300,
            defaultViewportHeight = 400,
            initialPages = List(3) { PageId(it.toLong()) to PageGeometryHint.Exact(300, 400) },
        )
        val origin = scene.resolveViewportOriginForPage(PageId(1), 400f)
        assertNotNull(origin)
        val frame = scene.resolve(viewport(origin, 300f, 400f, horizontal = false))
        assertEquals(1L, frame.progress.activePageId?.value)
        assertTrue(frame.progress.intraPageOffsetPx >= 0f)
    }
}


*/
