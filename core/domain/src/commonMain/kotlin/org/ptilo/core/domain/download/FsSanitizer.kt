package org.ptilo.core.domain.download

/** Shaft's path-segment rules, adapted to Ptilo's relative path type. */
object FsSanitizer {

    const val MAX_SEGMENT_BYTES = 200
    const val FALLBACK_SEGMENT = "_"

    fun clean(path: RelativePath): RelativePath =
        path.mapSegments { idx, seg -> cleanSegment(seg, preserveExtension = idx == path.segments.lastIndex) }

    fun cleanSegment(raw: String, preserveExtension: Boolean = false): String =
        cleanShaftPathSegment(raw, preserveExtension)
}

internal expect fun cleanShaftPathSegment(raw: String, preserveExtension: Boolean): String
