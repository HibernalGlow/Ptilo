package org.nsh07.pomodoro.ui.novelfeed

internal data class MediaLensPresentation(
    val labels: List<String?>,
    val itemWidths: List<Int>,
    val width: Int
)

internal fun mediaLensLabelVariants(
    options: List<PtiloMediaLens>,
    counts: Map<PtiloMediaLens, Int>,
    includeCounts: Boolean
): List<List<String?>> = buildList {
    if (includeCounts) {
        add(options.map { lens -> counts[lens]?.takeIf { it > 0 }?.let { "${lens.label} $it" } ?: lens.label })
    }
    add(options.map { it.label })
    add(options.map { it.compactLabel })
    add(List(options.size) { null })
}.distinct()

/** Below the icon group's minimum width, keep its targets intact and let the host scroll the group. */
internal fun selectMediaLensPresentation(
    presentations: List<MediaLensPresentation>,
    availableWidth: Int
): MediaLensPresentation = presentations.firstOrNull { it.width <= availableWidth } ?: presentations.last()
