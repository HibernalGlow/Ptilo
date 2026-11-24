package org.nsh07.pomodoro.ui.danmaku

import org.ptilo.core.domain.DanmakuLaneZone
import org.ptilo.core.domain.DanmakuSettings
import org.ptilo.core.domain.DanmakuSourceType
import kotlin.math.floor
import kotlin.math.max

/**
 * 跨平台纯 Kotlin 弹幕轨道调度引擎：
 * - 双轨道池（紧凑文字轨道 + 富媒体浮卡轨道），避免图文混排高度不一致导致的错位或重叠；
 * - 支持多块 2D 自定义显示区域（每块区域独立计算水平进出边界与轨道）；
 * - 发射前执行尾部间隙校验 + 追尾预测校验，确保同轨弹幕零重叠；
 * - 无视频时间轴，支持按权重混合多数据源、循环播发、紧急插队（刚发评论）与单条悬停暂停。
 */
class DanmakuScheduler {

    private data class RegionLane(
        val laneIndex: Int,
        val yOffsetPx: Float,
        val leftPx: Float,
        val rightPx: Float,
    )

    private var viewportWidthPx: Float = 0f
    private var viewportHeightPx: Float = 0f
    private var textLaneHeightPx: Float = 42f
    private var mediaLaneHeightPx: Float = 72f
    private var baseSpeedPxPerSec: Float = 130f
    private var horizontalGapPx: Float = 28f

    private var settings: DanmakuSettings = DanmakuSettings()
    private val sourceItems = linkedMapOf<DanmakuSourceType, List<DanmakuItem>>()
    private val pendingQueue = ArrayDeque<DanmakuItem>()
    private val urgentQueue = ArrayDeque<DanmakuItem>()
    private val activeList = mutableListOf<ActiveDanmaku>()
    private val pausedIds = linkedSetOf<String>()
    private val measuredWidths = linkedMapOf<String, Float>()
    private var globalPaused: Boolean = false
    private var emitCooldownSec: Float = 0f

    val activeItems: List<ActiveDanmaku>
        get() = activeList

    fun updateViewport(
        widthPx: Float,
        heightPx: Float,
        density: Float,
    ) {
        val safeDensity = density.coerceAtLeast(1f)
        viewportWidthPx = widthPx.coerceAtLeast(0f)
        viewportHeightPx = heightPx.coerceAtLeast(0f)
        textLaneHeightPx = 40f * safeDensity
        mediaLaneHeightPx = 70f * safeDensity
        baseSpeedPxPerSec = (115f * safeDensity).coerceAtLeast(80f)
        horizontalGapPx = 28f * safeDensity
    }

    fun updateSettings(next: DanmakuSettings) {
        val prev = settings
        settings = next
        if (!next.enabled) {
            activeList.clear()
            pendingQueue.clear()
            urgentQueue.clear()
            return
        }
        val activeSourcesChanged = DanmakuSourceType.entries.any {
            prev.isSourceEnabled(it) != next.isSourceEnabled(it)
        }
        val areaChanged = prev.displayArea != next.displayArea ||
            prev.customAreaStart != next.customAreaStart ||
            prev.customAreaEnd != next.customAreaEnd ||
            prev.customRegions != next.customRegions
        if (activeSourcesChanged || areaChanged) {
            activeList.removeAll { !next.isSourceEnabled(it.item.sourceType) }
            if (areaChanged && viewportHeightPx > 1f && viewportWidthPx > 1f) {
                val allowedRegions = next.resolvedAreaRegions()
                activeList.removeAll { entry ->
                    val normX = ((entry.xPx + entry.widthPx * 0.5f) / viewportWidthPx).coerceIn(0f, 1f)
                    val normY = ((entry.yOffsetPx + entry.heightPx * 0.5f) / viewportHeightPx).coerceIn(0f, 1f)
                    allowedRegions.none { region -> region.containsNormalized(normX, normY) }
                }
            }
            rebuildPendingQueue()
        }
    }

    fun setSourceItems(
        sourceType: DanmakuSourceType,
        items: List<DanmakuItem>,
    ) {
        val maxItems = settings.channelConfig(sourceType).maxItems.coerceAtLeast(1)
        val trimmed = items.distinctBy { it.id }.take(maxItems)
        if (sourceItems[sourceType] == trimmed) return
        sourceItems[sourceType] = trimmed
        activeList.removeAll { it.item.sourceType == sourceType && trimmed.none { n -> n.id == it.item.id } }
        rebuildPendingQueue()
    }

    fun enqueueUrgent(item: DanmakuItem) {
        if (!settings.isSourceEnabled(item.sourceType)) return
        urgentQueue.removeAll { it.id == item.id }
        urgentQueue.addFirst(item)
    }

    fun registerMeasuredWidth(id: String, widthPx: Float) {
        if (widthPx > 1f) {
            measuredWidths[id] = widthPx
        }
    }

    fun setItemPaused(id: String, paused: Boolean) {
        if (paused) pausedIds.add(id) else pausedIds.remove(id)
    }

    fun setGlobalPaused(paused: Boolean) {
        globalPaused = paused
    }

    fun clearAll() {
        sourceItems.clear()
        pendingQueue.clear()
        urgentQueue.clear()
        activeList.clear()
        pausedIds.clear()
        measuredWidths.clear()
        emitCooldownSec = 0f
    }

    fun advanceFrame(deltaNanos: Long): List<ActiveDanmaku> {
        if (!settings.enabled || viewportWidthPx <= 1f || viewportHeightPx <= 1f) {
            return activeList
        }
        val dt = (deltaNanos.coerceIn(0L, 100_000_000L) / 1_000_000_000f)
        if (dt <= 0f) return activeList

        if (!globalPaused) {
            for (i in activeList.indices.reversed()) {
                val entry = activeList[i]
                val itemPaused = pausedIds.contains(entry.item.id)
                if (itemPaused) {
                    if (!entry.isPaused) activeList[i] = entry.copy(isPaused = true)
                    continue
                }
                val nextX = entry.xPx - entry.speedPxPerSec * dt
                if (nextX + entry.widthPx < entry.regionLeftPx - horizontalGapPx) {
                    activeList.removeAt(i)
                } else {
                    activeList[i] = entry.copy(xPx = nextX, isPaused = false)
                }
            }

            emitCooldownSec = (emitCooldownSec - dt).coerceAtLeast(0f)
            tryEmitNext()
        }
        return activeList
    }

    private fun tryEmitNext() {
        val maxActive = settings.maxOnScreen.coerceIn(1, 48)
        while (activeList.size < maxActive && emitCooldownSec <= 0f) {
            val next = pollNextItem() ?: break
            val placed = placeItem(next) ?: run {
                // 暂时无可用轨道：如果不是紧急插队，放回队列尾部等待下一帧
                if (next.priority > 0) urgentQueue.addLast(next) else pendingQueue.addLast(next)
                break
            }
            activeList.add(placed)
            emitCooldownSec = 0.22f
        }
    }

    private fun pollNextItem(): DanmakuItem? {
        if (urgentQueue.isNotEmpty()) return urgentQueue.removeFirst()
        while (pendingQueue.isNotEmpty()) {
            val candidate = pendingQueue.removeFirst()
            if (settings.isSourceEnabled(candidate.sourceType)) return candidate
        }
        if (settings.loopPlayback) {
            rebuildPendingQueue()
            if (pendingQueue.isNotEmpty()) return pendingQueue.removeFirst()
        }
        return null
    }

    private fun rebuildPendingQueue() {
        pendingQueue.clear()
        val buckets = DanmakuSourceType.entries
            .filter { settings.isSourceEnabled(it) }
            .mapNotNull { type ->
                val list = sourceItems[type].orEmpty()
                if (list.isEmpty()) null else Triple(type, ArrayDeque(list), settings.channelConfig(type).weight.coerceIn(1, 5))
            }
        if (buckets.isEmpty()) return

        var progressed = true
        while (progressed) {
            progressed = false
            for ((_, deque, weight) in buckets) {
                repeat(weight) {
                    if (deque.isNotEmpty()) {
                        pendingQueue.addLast(deque.removeFirst())
                        progressed = true
                    }
                }
            }
        }
    }

    private fun placeItem(item: DanmakuItem): ActiveDanmaku? {
        val cfg = settings.channelConfig(item.sourceType)
        val isMedia = item.isMediaCard
        val laneH = if (isMedia) mediaLaneHeightPx else textLaneHeightPx * cfg.fontScale.coerceIn(0.75f, 1.5f)
        val candidateLanes = computeCandidateLanes(
            laneHeight = laneH,
            zone = cfg.laneZone,
            isMedia = isMedia,
        )
        if (candidateLanes.isEmpty()) return null

        val estWidth = measuredWidths[item.id] ?: estimateWidthPx(item, cfg.fontScale)
        val speed = baseSpeedPxPerSec *
            settings.globalSpeed.coerceIn(0.4f, 2.2f) *
            cfg.speedMultiplier.coerceIn(0.5f, 2.0f) *
            (if (isMedia) 0.9f else 1.0f)

        for (lane in candidateLanes) {
            if (canFitInLane(lane.yOffsetPx, laneH, lane.leftPx, lane.rightPx, estWidth, speed)) {
                return ActiveDanmaku(
                    item = item,
                    laneIndex = lane.laneIndex,
                    isMediaLane = isMedia,
                    yOffsetPx = lane.yOffsetPx,
                    xPx = lane.rightPx + 12f,
                    widthPx = estWidth,
                    heightPx = laneH,
                    speedPxPerSec = speed,
                    isPaused = pausedIds.contains(item.id),
                    regionLeftPx = lane.leftPx,
                    regionRightPx = lane.rightPx,
                )
            }
        }
        return null
    }

    private fun canFitInLane(
        yOffset: Float,
        laneHeight: Float,
        regionLeftPx: Float,
        regionRightPx: Float,
        newWidth: Float,
        newSpeed: Float,
    ): Boolean {
        val yEnd = yOffset + laneHeight
        val sameBand = activeList.filter { entry ->
            val eEnd = entry.yOffsetPx + entry.heightPx
            val yOverlaps = !(eEnd <= yOffset + 2f || entry.yOffsetPx >= yEnd - 2f)
            val xRegionOverlaps = !(entry.regionRightPx <= regionLeftPx + 2f || entry.regionLeftPx >= regionRightPx - 2f)
            yOverlaps && xRegionOverlaps
        }
        if (sameBand.isEmpty()) return true
        val tail = sameBand.maxByOrNull { it.xPx + it.widthPx } ?: return true
        val tailRight = tail.xPx + tail.widthPx
        if (tailRight + horizontalGapPx > regionRightPx) return false
        if (newSpeed > tail.speedPxPerSec && !tail.isPaused) {
            val travelDist = (tailRight - regionLeftPx).coerceAtLeast(0f)
            val tailExitSec = travelDist / max(tail.speedPxPerSec, 1f)
            val catchUpDistance = (regionRightPx - tailRight - horizontalGapPx).coerceAtLeast(0f)
            val relativeSpeed = newSpeed - tail.speedPxPerSec
            if (relativeSpeed * tailExitSec >= catchUpDistance) return false
        }
        return true
    }

    private fun computeCandidateLanes(
        laneHeight: Float,
        zone: DanmakuLaneZone,
        isMedia: Boolean,
    ): List<RegionLane> {
        val regions = settings.resolvedAreaRegions()
        val allLanes = mutableListOf<RegionLane>()
        var idx = 0
        for (region in regions) {
            val leftPx = (viewportWidthPx * region.left).coerceIn(0f, viewportWidthPx)
            val rightPx = (viewportWidthPx * region.right).coerceIn(leftPx, viewportWidthPx)
            if (rightPx - leftPx < laneHeight * 1.4f) continue

            val startY = viewportHeightPx * region.top
            val endY = viewportHeightPx * region.bottom
            val span = (endY - startY).coerceAtLeast(0f)
            val count = floor(span / laneHeight).toInt().coerceAtLeast(0)
            if (count > 0) {
                for (i in 0 until count) {
                    allLanes.add(RegionLane(idx++, startY + i * laneHeight, leftPx, rightPx))
                }
            } else if (span >= laneHeight * 0.45f) {
                val clampedY = startY.coerceIn(0f, (viewportHeightPx - laneHeight).coerceAtLeast(0f))
                allLanes.add(RegionLane(idx++, clampedY, leftPx, rightPx))
            }
        }
        if (allLanes.isEmpty()) return emptyList()

        return when (zone) {
            DanmakuLaneZone.TOP -> allLanes
            DanmakuLaneZone.BOTTOM -> allLanes.reversed()
            DanmakuLaneZone.AUTO -> if (isMedia) allLanes.reversed() else allLanes
        }
    }

    private fun estimateWidthPx(item: DanmakuItem, fontScale: Float): Float {
        val baseUnit = textLaneHeightPx * 0.42f * fontScale
        return when (val p = item.payload) {
            is DanmakuPayload.Comment -> (p.text.length.coerceIn(4, 36) * baseUnit) + textLaneHeightPx * 2.2f
            is DanmakuPayload.Tag -> ((p.translatedTag ?: p.rawTag).length.coerceIn(2, 20) * baseUnit) + textLaneHeightPx * 1.4f
            is DanmakuPayload.ArtworkCard -> mediaLaneHeightPx * 3.1f
        }
    }
}
