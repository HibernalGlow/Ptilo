package org.ptilo.core.domain

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class DanmakuSourceType(val displayName: String) {
    COMMENTS("作品评论"),
    TAGS("作品标签"),
    ARTIST_WORKS("作者图"),
    RELATED_WORKS("推荐图"),
}

@Serializable
enum class DanmakuStylePreset(val displayName: String) {
    OUTLINED_TEXT("描边纯字"),
    TRANSLUCENT_PILL("半透胶囊"),
    COMPACT_CARD("图文浮卡"),
}

@Serializable
enum class DanmakuLaneZone(val displayName: String) {
    AUTO("自动"),
    TOP("顶部"),
    BOTTOM("底部"),
}

@Serializable
enum class DanmakuColorMode(val displayName: String) {
    THEME("跟随主题"),
    SOURCE_ACCENT("按源区分"),
    CUSTOM("自定义"),
}

@Serializable
enum class DanmakuDisplayArea(val displayName: String) {
    TOP_QUARTER("顶部 25%"),
    TOP_HALF("上半屏"),
    EDGE_BANDS("避让中心"),
    FULL("全画幅"),
    CUSTOM("自定义"),
}

@Serializable
data class DanmakuCustomRegion(
    val left: Float = 0f,
    val top: Float = 0.08f,
    val right: Float = 1f,
    val bottom: Float = 0.64f,
) {
    fun normalized(): DanmakuCustomRegion {
        val minW = 0.12f
        val minH = 0.10f
        val l = minOf(left, right).coerceIn(0f, 1f - minW)
        val r = maxOf(left, right).coerceIn(l + minW, 1f)
        val t = minOf(top, bottom).coerceIn(0f, 1f - minH)
        val b = maxOf(top, bottom).coerceIn(t + minH, 1f)
        return DanmakuCustomRegion(left = l, top = t, right = r, bottom = b)
    }

    fun containsNormalized(x: Float, y: Float): Boolean =
        x in left..right && y in top..bottom
}

@Serializable
data class DanmakuChannelConfig(
    val enabled: Boolean = true,
    val stylePreset: DanmakuStylePreset = DanmakuStylePreset.TRANSLUCENT_PILL,
    val laneZone: DanmakuLaneZone = DanmakuLaneZone.AUTO,
    val fontScale: Float = 1.0f,
    val alphaOverride: Float? = null,
    val speedMultiplier: Float = 1.0f,
    val colorMode: DanmakuColorMode = DanmakuColorMode.SOURCE_ACCENT,
    val customColorArgb: Long = 0xFFFFFFFFL,
    val maxItems: Int = 40,
    val weight: Int = 2,
)

fun defaultDanmakuChannels(): Map<DanmakuSourceType, DanmakuChannelConfig> = mapOf(
    DanmakuSourceType.COMMENTS to DanmakuChannelConfig(
        enabled = true,
        stylePreset = DanmakuStylePreset.TRANSLUCENT_PILL,
        laneZone = DanmakuLaneZone.TOP,
        fontScale = 1.0f,
        speedMultiplier = 1.0f,
        colorMode = DanmakuColorMode.THEME,
        maxItems = 50,
        weight = 3,
    ),
    DanmakuSourceType.TAGS to DanmakuChannelConfig(
        enabled = false,
        stylePreset = DanmakuStylePreset.TRANSLUCENT_PILL,
        laneZone = DanmakuLaneZone.TOP,
        fontScale = 0.92f,
        speedMultiplier = 1.08f,
        colorMode = DanmakuColorMode.SOURCE_ACCENT,
        maxItems = 24,
        weight = 2,
    ),
    DanmakuSourceType.ARTIST_WORKS to DanmakuChannelConfig(
        enabled = false,
        stylePreset = DanmakuStylePreset.COMPACT_CARD,
        laneZone = DanmakuLaneZone.BOTTOM,
        fontScale = 0.95f,
        speedMultiplier = 0.82f,
        colorMode = DanmakuColorMode.SOURCE_ACCENT,
        maxItems = 12,
        weight = 1,
    ),
    DanmakuSourceType.RELATED_WORKS to DanmakuChannelConfig(
        enabled = false,
        stylePreset = DanmakuStylePreset.COMPACT_CARD,
        laneZone = DanmakuLaneZone.BOTTOM,
        fontScale = 0.95f,
        speedMultiplier = 0.82f,
        colorMode = DanmakuColorMode.SOURCE_ACCENT,
        maxItems = 12,
        weight = 1,
    ),
)

@Serializable
data class DanmakuSettings(
    val enabled: Boolean = false,
    val showInDetail: Boolean = true,
    val showInViewer: Boolean = false,
    val allowInteraction: Boolean = true,
    val loopPlayback: Boolean = true,
    val displayArea: DanmakuDisplayArea = DanmakuDisplayArea.EDGE_BANDS,
    val customAreaStart: Float = 0.08f,
    val customAreaEnd: Float = 0.64f,
    val customRegions: List<DanmakuCustomRegion> = listOf(
        DanmakuCustomRegion(
            left = 0.09539204f,
            top = 0.18182334f,
            right = 0.8674395f,
            bottom = 1.0f,
        )
    ),
    val filterSpamComments: Boolean = true,
    val filterEmptyComments: Boolean = true,
    val autoTranslateComments: Boolean = true,
    val globalSpeed: Float = 1.0f,
    val globalAlpha: Float = 0.88f,
    val maxOnScreen: Int = 18,
    val channels: Map<DanmakuSourceType, DanmakuChannelConfig> = defaultDanmakuChannels(),
) {
    fun channelConfig(type: DanmakuSourceType): DanmakuChannelConfig =
        channels[type] ?: defaultDanmakuChannels().getValue(type)

    fun withChannel(
        type: DanmakuSourceType,
        transform: (DanmakuChannelConfig) -> DanmakuChannelConfig,
    ): DanmakuSettings {
        val current = channelConfig(type)
        return copy(channels = channels + (type to transform(current)))
    }

    fun isSourceEnabled(type: DanmakuSourceType): Boolean =
        enabled && channelConfig(type).enabled

    fun normalizedCustomArea(): Pair<Float, Float> {
        val minSpan = 0.14f
        val start = customAreaStart.coerceIn(0f, 1f - minSpan)
        val end = customAreaEnd.coerceIn(start + minSpan, 1f)
        return start to end
    }

    fun normalizedCustomRegions(): List<DanmakuCustomRegion> {
        if (customRegions.isNotEmpty()) {
            return customRegions.map { it.normalized() }
        }
        val (s, e) = normalizedCustomArea()
        return listOf(DanmakuCustomRegion(left = 0f, top = s, right = 1f, bottom = e).normalized())
    }

    fun resolvedAreaRegions(): List<DanmakuCustomRegion> = when (displayArea) {
        DanmakuDisplayArea.TOP_QUARTER -> listOf(DanmakuCustomRegion(0f, 0f, 1f, 0.28f))
        DanmakuDisplayArea.TOP_HALF -> listOf(DanmakuCustomRegion(0f, 0f, 1f, 0.52f))
        DanmakuDisplayArea.EDGE_BANDS -> listOf(
            DanmakuCustomRegion(0f, 0f, 1f, 0.32f),
            DanmakuCustomRegion(0f, 0.68f, 1f, 1f),
        )
        DanmakuDisplayArea.FULL -> listOf(DanmakuCustomRegion(0f, 0f, 1f, 1f))
        DanmakuDisplayArea.CUSTOM -> normalizedCustomRegions()
    }

    fun resolvedAreaBands(): List<Pair<Float, Float>> =
        resolvedAreaRegions().map { it.top to it.bottom }

    fun resolvedAreaSummary(): String = when (displayArea) {
        DanmakuDisplayArea.CUSTOM -> {
            val regions = normalizedCustomRegions()
            if (regions.size == 1) {
                val r = regions.first()
                "自定义 ${(r.top * 100).roundToInt()}%~${(r.bottom * 100).roundToInt()}%"
            } else {
                "自定义 ${regions.size} 块区域"
            }
        }
        else -> displayArea.displayName
    }
}
