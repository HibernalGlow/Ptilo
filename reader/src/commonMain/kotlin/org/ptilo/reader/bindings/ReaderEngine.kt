package org.ptilo.reader.bindings

/*
 * Kototoro / Operation bindings 注释停用，目前暂时用不上。
 */
/*

import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.reader.ReaderPage
import org.ptilo.reader.kototoro.core.PageGeometryHint
import org.ptilo.reader.kototoro.core.PageId
import org.ptilo.reader.kototoro.core.PagedPageSpec
import org.ptilo.reader.kototoro.core.PagedSlot
import org.ptilo.reader.kototoro.core.PagedReaderScene
import org.ptilo.reader.kototoro.core.PagedSpreadConfig
import org.ptilo.reader.kototoro.core.PagedSpreadResolver
import org.ptilo.reader.kototoro.core.SceneReadingDirection
import org.ptilo.reader.kototoro.core.ZoomMode

/**
 * Bridge between Ptilo's generic [ReaderPage] list and Kototoro's portable reader engine.
 *
 * The engine owns the reading semantics that used to be hand-rolled in Ptilo: which pages form a
 * spread, that wide/cover pages occupy a solo slot, RTL placement, and the deterministic progress
 * anchor. Ptilo still owns the Compose UI and the image slot.
 */
class ReaderEngine(
    private val isDoublePage: Boolean = false,
    private val zoomMode: ZoomMode = ZoomMode.FIT_CENTER,
) {
    /** Shared spec construction so slot resolution and the live scene use identical geometry. */
    fun specs(pages: List<ReaderPage>): List<PagedPageSpec> = pages.mapIndexed { index, page ->
        val hint = page.aspectRatio?.let { PageGeometryHint.AspectRatio(it) }
            ?: PageGeometryHint.Estimated(ReaderPage.DEFAULT_ASPECT_RATIO)
        PagedPageSpec(
            pageId = PageId(index.toLong()),
            geometryHint = hint,
            chapterId = 0L, // Ptilo reads one work at a time: a single implicit chapter.
            chapterPageIndex = index,
        )
    }

    private fun config(direction: ReadingDirection) = PagedSpreadConfig(
        isDoublePage = isDoublePage,
        zoomMode = zoomMode,
        readingDirection = direction.toSceneDirection(),
    )

    /** Resolve page specs into slots using Kototoro's `PagedSpreadResolver`. */
    fun resolveSlots(
        pages: List<ReaderPage>,
        viewportWidth: Int,
        viewportHeight: Int,
        direction: ReadingDirection,
    ): List<PagedSlot> = PagedSpreadResolver.resolveSlots(
        specs = specs(pages),
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        config = config(direction),
    )

    /** Build the live scene consumed by the engine-driven image layout. */
    fun buildPagedScene(
        pages: List<ReaderPage>,
        viewportWidth: Int,
        viewportHeight: Int,
        direction: ReadingDirection,
    ): PagedReaderScene = PagedReaderScene(
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        config = config(direction),
        initialSpecs = specs(pages),
    )

    /** Index of the page that should be active for a given slot, via the engine's progress anchor. */
    fun activePageIndex(slots: List<PagedSlot>, slotIndex: Int): Int? =
        slots.getOrNull(slotIndex)?.progressAnchorPageId?.value?.toInt()

    /** Which slot contains a given page index, or -1. */
    fun slotOfPage(slots: List<PagedSlot>, pageIndex: Int): Int =
        slots.indexOfFirst { it.containsPage(PageId(pageIndex.toLong())) }
}

fun ReadingDirection.toSceneDirection(): SceneReadingDirection = when (this) {
    ReadingDirection.LeftToRight -> SceneReadingDirection.LEFT_TO_RIGHT
    ReadingDirection.RightToLeft -> SceneReadingDirection.RIGHT_TO_LEFT
}

/** Resolve one input into a command using the supplied dispatcher (binding engine + direction). */
fun ReaderActionDispatcher.commandFor(input: InputDescriptor): List<ReaderCommand> = dispatch(input)

*/
