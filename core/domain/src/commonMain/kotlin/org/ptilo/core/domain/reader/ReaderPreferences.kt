package org.ptilo.core.domain.reader

import kotlinx.serialization.Serializable

@Serializable
data class ReaderPreferences(
    val fontSize: Float = 20f,
    val lineHeight: Float = 1.65f,
    val paragraphSpacing: Float = 0.6f,
    val horizontalMargin: Float = 24f,
    val verticalMargin: Float = 20f,
    val maxWidth: Float = 800f,
    val letterSpacing: Float = 0f,
    val indent: Int = 2,
    val weight: Int = 400,
    val font: String = "serif",
    val mode: String = "scroll",
    val rightToLeft: Boolean = false,
    /** true = Kototoro engine-driven page placement; false = classic pager/scroll (Kototoro engine disabled). */
    val engineLayout: Boolean = false,
    val theme: String = "paper",
    val foreground: Long = 0xFF302B25,
    val background: Long = 0xFFF5EFDF,
    val keepScreenOn: Boolean = true,
    val brightness: Float = -1f,
    val autoScrollSpeed: Float = 24f,
    val eyeBreakMinutes: Int = 20,
    val speechRate: Float = 1f,
    val speechPitch: Float = 1f,
    val speechLocale: String = "",
    val fullscreen: Boolean = true
) {
    fun normalized(): ReaderPreferences = copy(
        fontSize = fontSize.safe(12f, 48f, 20f), lineHeight = lineHeight.safe(1f, 2.8f, 1.65f),
        paragraphSpacing = paragraphSpacing.safe(0f, 3f, .6f), horizontalMargin = horizontalMargin.safe(0f, 96f, 24f),
        verticalMargin = verticalMargin.safe(0f, 96f, 20f), maxWidth = maxWidth.safe(280f, 1600f, 800f),
        letterSpacing = letterSpacing.safe(-.5f, 4f, 0f), indent = indent.coerceIn(0, 4), weight = weight.coerceIn(100, 900),
        mode = if (mode == "paged") mode else "scroll", font = font.takeIf { it in listOf("serif", "sans", "mono", "system") } ?: "serif",
        theme = theme.takeIf { it in listOf("kraft", "light", "green", "paper", "butter", "night", "charcoal", "custom") } ?: "paper",
        brightness = brightness.safe(-1f, 1f, -1f), autoScrollSpeed = autoScrollSpeed.safe(4f, 150f, 24f),
        eyeBreakMinutes = eyeBreakMinutes.coerceIn(0, 120), speechRate = speechRate.safe(.5f, 3f, 1f),
        speechPitch = speechPitch.safe(.5f, 2f, 1f)
    )
}
private fun Float.safe(min: Float, max: Float, fallback: Float): Float = if (isFinite()) coerceIn(min, max) else fallback

@Serializable
data class ReaderAnchor(val offset: Int = 0, val context: String = "", val contextOffset: Int = 0) {
    fun resolve(source: String): Int {
        val clamped = offset.coerceIn(0, source.length)
        if (context.isEmpty()) return clamped
        val start = (clamped - contextOffset).coerceAtLeast(0)
        if (source.startsWith(context, start)) return clamped
        val candidates = mutableListOf<Int>()
        var at = source.indexOf(context)
        while (at >= 0 && candidates.size < 1000) {
            candidates += at + contextOffset
            at = source.indexOf(context, at + 1)
        }
        return candidates.minByOrNull { kotlin.math.abs(it - clamped) } ?: clamped
    }
    companion object {
        fun at(source: String, offset: Int): ReaderAnchor {
            val safe = offset.coerceIn(0, source.length)
            val start = (safe - 16).coerceAtLeast(0)
            return ReaderAnchor(safe, source.substring(start, (safe + 32).coerceAtMost(source.length)), safe - start)
        }
    }
}

@Serializable
data class ReaderMark(
    val id: String,
    val anchor: ReaderAnchor,
    val end: Int,
    val quote: String,
    val note: String = "",
    val color: Long = 0x66F1C453,
    val bookmark: Boolean = false
)
