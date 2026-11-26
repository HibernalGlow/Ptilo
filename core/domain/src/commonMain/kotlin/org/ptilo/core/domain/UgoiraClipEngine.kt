package org.ptilo.core.domain

import ceui.pixiv.ui.detail.frames.ClipRanges
import org.ptilo.core.contracts.UgoiraClipExportResultDto
import org.ptilo.core.contracts.UgoiraClipRangeDto
import org.ptilo.core.contracts.UgoiraClipSpecDto
import org.ptilo.core.domain.media.UgoiraFrameScheduler
import kotlin.math.roundToInt

/**
 * 跨平台 Ugoira 逐帧裁剪的单个帧输入描述。
 */
data class UgoiraClipFrame(
    val index: Int,
    val filePath: String,
    val delayMs: Int
)

/**
 * Ugoira 原帧序列输入源。
 */
data class UgoiraClipSource(
    val illustId: Long,
    val frames: List<UgoiraClipFrame>
) {
    val frameCount: Int get() = frames.size
}

/**
 * 经过 [ClipRanges] 钳制后的闭区间裁剪范围。
 */
data class UgoiraClipRange(
    val startFrame: Int,
    val endFrame: Int,
    val totalFrames: Int
) {
    val intRange: IntRange
        get() = startFrame..endFrame

    val frameCount: Int
        get() = (endFrame - startFrame + 1).coerceAtLeast(0)

    fun toClipSuffix(): String = ClipRanges.clipSuffix(intRange, totalFrames)

    fun toDto(): UgoiraClipRangeDto = UgoiraClipRangeDto(
        startFrame = startFrame,
        endFrame = endFrame,
        totalFrames = totalFrames
    )

    companion object {
        const val MIN_FRAMES: Int = ClipRanges.MIN_FRAMES

        fun full(totalFrames: Int): UgoiraClipRange = clamp(null, null, totalFrames)

        fun clamp(startFrame: Int?, endFrame: Int?, totalFrames: Int): UgoiraClipRange {
            val raw = if (startFrame != null && endFrame != null) intArrayOf(startFrame, endFrame) else null
            val range = ClipRanges.clamp(raw, totalFrames)
            return UgoiraClipRange(
                startFrame = range.first,
                endFrame = range.last,
                totalFrames = totalFrames
            )
        }

        fun withStart(current: UgoiraClipRange, frame: Int): UgoiraClipRange {
            val next = ClipRanges.withStart(current.intRange, frame, current.totalFrames)
            return current.copy(startFrame = next.first, endFrame = next.last)
        }

        fun withEnd(current: UgoiraClipRange, frame: Int): UgoiraClipRange {
            val next = ClipRanges.withEnd(current.intRange, frame, current.totalFrames)
            return current.copy(startFrame = next.first, endFrame = next.last)
        }

        fun dragStart(current: UgoiraClipRange, boundary: Int): UgoiraClipRange {
            val next = ClipRanges.dragStart(current.intRange, boundary)
            return current.copy(startFrame = next.first, endFrame = next.last)
        }

        fun dragEnd(current: UgoiraClipRange, boundary: Int): UgoiraClipRange {
            val next = ClipRanges.dragEnd(current.intRange, boundary, current.totalFrames)
            return current.copy(startFrame = next.first, endFrame = next.last)
        }

        fun frameSuffix(index: Int, totalFrames: Int): String = ClipRanges.frameSuffix(index, totalFrames)

        fun clipSuffix(range: UgoiraClipRange): String = ClipRanges.clipSuffix(range.intRange, range.totalFrames)
    }
}

/**
 * 纯 Kotlin Ugoira 裁剪序列构建与导出接口。
 */
interface UgoiraClipEngine {

    fun buildTrimmedSequence(
        source: UgoiraClipSource,
        range: UgoiraClipRange,
        speedMultiplier: Float = 1.0f
    ): List<UgoiraClipFrame> = defaultBuildTrimmedSequence(source, range, speedMultiplier)

    suspend fun exportClipped(
        source: UgoiraClipSource,
        spec: UgoiraClipSpecDto
    ): Result<UgoiraClipExportResultDto>

    companion object {
        fun defaultBuildTrimmedSequence(
            source: UgoiraClipSource,
            range: UgoiraClipRange,
            speedMultiplier: Float = 1.0f
        ): List<UgoiraClipFrame> {
            val total = source.frames.size
            if (total == 0) return emptyList()
            val clamped = ClipRanges.clamp(intArrayOf(range.startFrame, range.endFrame), total)
            if (clamped.isEmpty()) return emptyList()
            val speed = speedMultiplier.takeIf { it.isFinite() }?.coerceIn(0.1f, 10.0f) ?: 1.0f
            return source.frames
                .subList(clamped.first, clamped.last + 1)
                .mapIndexed { offset, frame ->
                    val scaledDelay = (frame.delayMs.coerceAtLeast(UgoiraFrameScheduler.MIN_DELAY_MS) / speed)
                        .roundToInt()
                        .coerceAtLeast(UgoiraFrameScheduler.MIN_DELAY_MS)
                    frame.copy(index = offset, delayMs = scaledDelay)
                }
        }
    }
}
