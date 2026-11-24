package org.ptilo.core.domain

import kotlinx.serialization.Serializable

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
    TOP_HALF("上半屏 50%"),
    EDGE_BANDS("上下避让中心"),
    FULL("全画幅"),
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
        enabled = true,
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
    val enabled: Boolean = true,
    val showInDetail: Boolean = true,
    val showInViewer: Boolean = true,
    val allowInteraction: Boolean = true,
    val loopPlayback: Boolean = true,
    val displayArea: DanmakuDisplayArea = DanmakuDisplayArea.TOP_HALF,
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
}
