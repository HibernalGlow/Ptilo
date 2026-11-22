package org.nsh07.pomodoro.ui.reader

import org.ptilo.reader.kototoro.core.PageId
import org.ptilo.reader.kototoro.core.SceneReadingDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NovelEngineSceneTest {

    @Test
    fun scrollModeBuildsVerticalSceneWithExactPages() {
        val scene = buildNovelScene(pageCount = 4, innerWidthPx = 300, innerHeightPx = 500, paged = false, rightToLeft = false)
        assertEquals(SceneReadingDirection.TOP_TO_BOTTOM, scene.readingDirection)
        assertEquals(4, scene.pageCount)
        // Four pages × 500px each, no spacing.
        assertEquals(2000f, scene.totalSceneExtent)
    }

    @Test
    fun pagedModeBuildsPagedSceneWithDirection() {
        val rtl = buildNovelScene(3, 400, 600, paged = true, rightToLeft = true)
        val ltr = buildNovelScene(3, 400, 600, paged = true, rightToLeft = false)
        assertEquals(SceneReadingDirection.RIGHT_TO_LEFT, rtl.readingDirection)
        assertEquals(SceneReadingDirection.LEFT_TO_RIGHT, ltr.readingDirection)
        assertEquals(3, rtl.pageCount)
    }

    @Test
    fun pageOriginResolvesIntoSceneAndIsClampedByExtent() {
        val scene = buildNovelScene(4, 300, 500, paged = false, rightToLeft = false)
        val origin = scene.resolveViewportOriginForPage(PageId(2), 500f)
        assertNotNull(origin)
        assertEquals(1000f, origin)
        val frame = scene.resolve(
            org.ptilo.reader.kototoro.core.ReaderViewport(
                org.ptilo.reader.kototoro.core.FloatRect.fromLtwh(0f, origin, 300f, 500f)
            )
        )
        assertEquals(2L, frame.progress.activePageId?.value)
        assertTrue(frame.visibleNodes.isNotEmpty())
    }
}
