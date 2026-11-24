package org.nsh07.pomodoro.ui.reader

/*
 * Kototoro novel engine scene - 注释停用，目前暂时用不上。
 *
import org.ptilo.reader.kototoro.core.MutableReaderScene
import org.ptilo.reader.kototoro.core.PageGeometryHint
import org.ptilo.reader.kototoro.core.PageId
import org.ptilo.reader.kototoro.core.PagedPageSpec
import org.ptilo.reader.kototoro.core.PagedReaderScene
import org.ptilo.reader.kototoro.core.PagedSpreadConfig
import org.ptilo.reader.kototoro.core.SceneReadingDirection
import org.ptilo.reader.kototoro.core.VerticalReaderScene
import org.ptilo.reader.kototoro.core.ZoomMode

/**
 * Builds a Kototoro engine scene from the novel's already-measured text pages.
 *
 * A measured novel page has a known pixel size (innerWidth × innerHeight), so every page is
 * declared as [PageGeometryHint.Exact]. The engine then owns placement: continuous vertical
 * scroll uses [VerticalReaderScene]; left/right paged uses [PagedReaderScene] with direction
 * derived from the reader's RTL setting.
 */
internal fun buildNovelScene(
    pageCount: Int,
    innerWidthPx: Int,
    innerHeightPx: Int,
    paged: Boolean,
    rightToLeft: Boolean,
): MutableReaderScene {
    val w = innerWidthPx.coerceAtLeast(1)
    val h = innerHeightPx.coerceAtLeast(1)
    return if (!paged) {
        VerticalReaderScene(
            availableWidth = w,
            defaultViewportHeight = h,
            initialPages = List(pageCount) { index ->
                PageId(index.toLong()) to PageGeometryHint.Exact(w, h)
            },
        )
    } else {
        PagedReaderScene(
            viewportWidth = w,
            viewportHeight = h,
            config = PagedSpreadConfig(
                readingDirection = if (rightToLeft) SceneReadingDirection.RIGHT_TO_LEFT else SceneReadingDirection.LEFT_TO_RIGHT,
                zoomMode = ZoomMode.FIT_CENTER,
            ),
            initialSpecs = List(pageCount) { index ->
                PagedPageSpec(
                    pageId = PageId(index.toLong()),
                    geometryHint = PageGeometryHint.Exact(w, h),
                    chapterId = 0L,
                    chapterPageIndex = index,
                )
            },
        )
    }
}
*/
