package org.ptilo.reader

/** How [PtiloReader] presents a batch of pages. */
enum class ReaderMode {
    /** One focused page with peeking neighbours; tap a neighbour to focus, tap the focused page to open it. */
    Paged,

    /** An adaptive grid: several pages shown at once, sized from viewport and aspect ratio, with gaps between them. */
    Adaptive,

    /*
    /** Kototoro engine-driven placement: scenes compute pixel rects that are rendered directly. */
    Engine,
    */
}
