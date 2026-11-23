package org.ptilo.core.domain.media

import kotlinx.serialization.Serializable
import org.ptilo.core.domain.UgoiraFrame

/**
 * 统一作品媒体类型：静态单图、多页组图、Ugoira 动图。
 * 将动图作为一等公民纳入核心领域模型，消除零散的类型判断。
 */
@Serializable
sealed interface ArtworkMedia {
    val previewUrl: String

    @Serializable
    data class StaticImage(
        val originalUrl: String,
        override val previewUrl: String = originalUrl,
        val width: Int = 0,
        val height: Int = 0
    ) : ArtworkMedia

    @Serializable
    data class MultiPage(
        val pages: List<String>,
        override val previewUrl: String = pages.firstOrNull().orEmpty()
    ) : ArtworkMedia

    @Serializable
    data class Ugoira(
        val illustId: Long,
        override val previewUrl: String,
        val zipUrl: String = "",
        val mimeType: String = "image/jpeg",
        val frames: List<UgoiraFrame> = emptyList()
    ) : ArtworkMedia {
        val frameCount: Int get() = frames.size
        val hasMetadata: Boolean get() = zipUrl.isNotBlank() && frames.isNotEmpty()
        val totalDurationMs: Long get() = frames.fold(0L) { acc, f -> acc + f.delay.coerceAtLeast(10) }
    }
}
