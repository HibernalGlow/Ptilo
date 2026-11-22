package org.ptilo.reader

/**
 * A single page handed to [PtiloReader].
 *
 * The reader is deliberately agnostic about where an image comes from: [source]
 * is passed straight back to the host through the image composable slot, so this
 * module never depends on a networking or decoding engine.
 */
data class ReaderPage(
    val id: String,
    /** width / height. `null` means the host has not resolved it yet. */
    val aspectRatio: Float? = null,
    val source: Any? = null,
) {
    companion object {
        /** Default portrait-ish ratio used by the engine before intrinsic size is known. */
        const val DEFAULT_ASPECT_RATIO: Float = 1f / 1.2f
    }
}
