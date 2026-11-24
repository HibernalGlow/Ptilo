package org.nsh07.pomodoro.ui.danmaku

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DanmakuSourceType

sealed interface DanmakuPayload {
    data class Comment(
        val commentId: Long,
        val userName: String,
        val avatarUrl: String?,
        val text: String,
        val isSelf: Boolean = false,
    ) : DanmakuPayload

    data class Tag(
        val rawTag: String,
        val translatedTag: String?,
        val isBookmarked: Boolean = false,
    ) : DanmakuPayload

    data class ArtworkCard(
        val illust: IllustSummaryDto,
        val badge: String,
    ) : DanmakuPayload
}

data class DanmakuItem(
    val id: String,
    val sourceType: DanmakuSourceType,
    val payload: DanmakuPayload,
    val priority: Int = 0,
) {
    val isMediaCard: Boolean
        get() = payload is DanmakuPayload.ArtworkCard
}

data class ActiveDanmaku(
    val item: DanmakuItem,
    val laneIndex: Int,
    val isMediaLane: Boolean,
    val yOffsetPx: Float,
    val xPx: Float,
    val widthPx: Float,
    val heightPx: Float,
    val speedPxPerSec: Float,
    val isPaused: Boolean = false,
    val regionLeftPx: Float = 0f,
    val regionRightPx: Float = Float.POSITIVE_INFINITY,
)

sealed interface DanmakuAction {
    data class OpenComment(val commentId: Long) : DanmakuAction
    data class SearchTag(val tag: String) : DanmakuAction
    data class OpenArtwork(val illust: IllustSummaryDto) : DanmakuAction
}
