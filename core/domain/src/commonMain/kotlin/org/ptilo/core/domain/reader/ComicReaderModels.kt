package org.ptilo.core.domain.reader

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 漫画阅读器 V3 持久化偏好（字段与默认值严格对齐 upstream/pixiv-shaft 的 ComicReaderSettings）。
 */
@Serializable
data class ComicReaderPreferences(
    val readingMode: String = "Paged",
    val pageDirection: String = "LTR",
    val fitMode: String = "FitScreen",
    val flipAnim: String = "Slide",
    val backgroundDark: Boolean = true,
    val useSystemBrightness: Boolean = true,
    val customBrightness: Float = 0.5f,
    val warmFilterStrength: Float = 0f,
    val keepScreenOn: Boolean = true,
    val immersive: Boolean = true,
    val autoRotateImage: Boolean = false,
    val tapZoneReversed: Boolean = false,
    val landscapeTapFlip: Boolean = true,
    val volumeKeyFlip: Boolean = true,
    val preloadAhead: Int = 2,
    val showPageNumber: Boolean = true,
    val loadOriginal: Boolean = true,
    val doubleTapZoomLevel: Float = 2.5f
) {
    fun normalized(): ComicReaderPreferences = copy(
        readingMode = readingMode.takeIf { it in VALID_READING_MODES } ?: "Paged",
        pageDirection = pageDirection.takeIf { it in VALID_DIRECTIONS } ?: "LTR",
        fitMode = fitMode.takeIf { it in VALID_FIT_MODES } ?: "FitScreen",
        flipAnim = flipAnim.takeIf { it in VALID_FLIP_ANIMS } ?: "Slide",
        customBrightness = customBrightness.safeRange(0.01f, 1f, 0.5f),
        warmFilterStrength = warmFilterStrength.safeRange(0f, 0.6f, 0f),
        preloadAhead = preloadAhead.coerceIn(0, 8),
        doubleTapZoomLevel = doubleTapZoomLevel.safeRange(1.5f, 5f, 2.5f)
    )

    companion object {
        private val VALID_READING_MODES = setOf("Paged", "Webtoon")
        private val VALID_DIRECTIONS = setOf("LTR", "RTL")
        private val VALID_FIT_MODES = setOf("FitWidth", "FitScreen", "FitOriginal")
        private val VALID_FLIP_ANIMS = setOf("Slide", "Cover", "Depth", "FlipBook")
    }
}

private fun Float.safeRange(min: Float, max: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(min, max) else fallback

/** 单个插画/漫画作品的阅读进度记录。 */
@Serializable
data class ComicReaderProgress(
    @SerialName("p") val pageIndex: Int = 0,
    @SerialName("t") val totalPages: Int = 1,
    @SerialName("u") val updatedAt: Long = 0L
) {
    fun normalized(): ComicReaderProgress {
        val safeTotal = totalPages.coerceAtLeast(1)
        return copy(
            pageIndex = pageIndex.coerceIn(0, safeTotal - 1),
            totalPages = safeTotal,
            updatedAt = updatedAt.coerceAtLeast(0L)
        )
    }
}

/** 漫画阅读器页内书签（对齐 Shaft ComicBookmarkEntity）。 */
@Serializable
data class ComicReaderBookmark(
    @SerialName("id") val id: String,
    @SerialName("i") val illustId: Long,
    @SerialName("p") val pageIndex: Int,
    @SerialName("t") val totalPages: Int = 1,
    @SerialName("u") val previewUrl: String = "",
    @SerialName("n") val note: String = "",
    @SerialName("c") val createdAt: Long = 0L
)
