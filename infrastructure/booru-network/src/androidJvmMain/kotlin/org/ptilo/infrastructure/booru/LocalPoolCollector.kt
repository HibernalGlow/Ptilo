package org.ptilo.infrastructure.booru

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruSourcesSettings
import org.ptilo.core.domain.source.LocalCollectionPool
import org.ptilo.core.domain.source.LocalCollectionPoolRepository
import org.ptilo.core.domain.source.LocalPoolSearchQuery
import org.ptilo.core.domain.source.LocalPoolSort
import org.ptilo.core.domain.source.LocalPoolStatus

enum class LocalPoolCollectMode {
    INCREMENTAL,
    BACKFILL,
    SNAPSHOT_REFRESH
}

data class LocalPoolCollectReport(
    val pool: LocalCollectionPool,
    val mode: LocalPoolCollectMode,
    val pagesFetched: Int = 0,
    val newArtworks: Int = 0,
    val updatedArtworks: Int = 0,
    val snapshotsCaptured: Int = 0,
    val retryAfterMs: Long? = null,
    val stoppedReason: String = ""
)

/**
 * 跨 Provider 按需本地标签池采集引擎（兼容 Room v14 [LocalCollectionPoolRepository]）：
 * - 解耦 Pixiv 登录态，直接基于 [BooruSourceRegistry] 驱动 Danbooru / Gelbooru / Moebooru / e621 / Wallhaven / Anime-Pictures；
 * - 内置池级互斥锁 + 断点续采（[LocalPoolStatus]）+ 429/503 指数退避；
 * - 按各站协议执行增量水位追新、历史游标回溯（含 Gelbooru 超深 `id:<=<minId>` 分段）与热度快照刷新。
 */
class LocalPoolCollector(
    private val booruRegistry: BooruSourceRegistry,
    private val repository: LocalCollectionPoolRepository,
    private val clock: () -> Long = ::currentTimeMillis
) {
    private val poolLocks = ConcurrentHashMap<String, Mutex>()

    suspend fun collect(
        poolId: String,
        booruSettings: BooruSourcesSettings,
        mode: LocalPoolCollectMode = LocalPoolCollectMode.INCREMENTAL,
        maxSnapshotItems: Int = 60,
        shouldContinue: () -> Boolean = { true }
    ): LocalPoolCollectReport {
        val initial = repository.getPool(poolId)
            ?: throw IllegalArgumentException("未找到本地采集池：$poolId")
        val site = booruSettings.findSite(initial.sourceId)
            ?: throw IllegalStateException("未找到图源配置：${initial.sourceId}")

        val lock = poolLocks.computeIfAbsent(poolId) { Mutex() }
        if (!lock.tryLock()) {
            return LocalPoolCollectReport(
                pool = initial,
                mode = mode,
                stoppedReason = "already_running"
            )
        }

        val startMs = clock()
        repository.updatePoolCheckpoint(
            poolId = poolId,
            status = LocalPoolStatus.RUNNING,
            watermarkId = initial.watermarkId,
            watermarkTime = initial.watermarkTime,
            backfillCursor = initial.backfillCursor,
            lastRunAt = initial.lastRunAt,
            lastError = null,
            updatedAt = startMs
        )

        return try {
            when (mode) {
                LocalPoolCollectMode.INCREMENTAL -> runIncremental(initial, site, booruSettings, shouldContinue)
                LocalPoolCollectMode.BACKFILL -> runBackfill(initial, site, booruSettings, shouldContinue)
                LocalPoolCollectMode.SNAPSHOT_REFRESH -> runSnapshotRefresh(initial, site, maxSnapshotItems, shouldContinue)
            }
        } catch (ce: CancellationException) {
            val now = clock()
            repository.updatePoolCheckpoint(
                poolId = poolId,
                status = LocalPoolStatus.PAUSED,
                watermarkId = initial.watermarkId,
                watermarkTime = initial.watermarkTime,
                backfillCursor = initial.backfillCursor,
                lastRunAt = initial.lastRunAt,
                lastError = "cancelled",
                updatedAt = now
            )
            throw ce
        } catch (httpErr: BooruHttpException) {
            val now = clock()
            val isRateLimited = httpErr.statusCode == 429 || httpErr.statusCode == 503
            val backoffMs = httpErr.retryAfterMs?.coerceIn(30_000L, 7_200_000L) ?: 60_000L
            val finalStatus = if (isRateLimited) LocalPoolStatus.PAUSED else LocalPoolStatus.FAILED
            repository.updatePoolCheckpoint(
                poolId = poolId,
                status = finalStatus,
                watermarkId = initial.watermarkId,
                watermarkTime = initial.watermarkTime,
                backfillCursor = initial.backfillCursor,
                lastRunAt = now,
                lastError = httpErr.message ?: "HTTP ${httpErr.statusCode}",
                updatedAt = now
            )
            val updated = repository.getPool(poolId) ?: initial.copy(status = finalStatus, lastError = httpErr.message)
            LocalPoolCollectReport(
                pool = updated,
                mode = mode,
                retryAfterMs = if (isRateLimited) backoffMs else null,
                stoppedReason = if (isRateLimited) "rate_limited_${httpErr.statusCode}" else "http_${httpErr.statusCode}"
            )
        } catch (t: Throwable) {
            val now = clock()
            repository.updatePoolCheckpoint(
                poolId = poolId,
                status = LocalPoolStatus.FAILED,
                watermarkId = initial.watermarkId,
                watermarkTime = initial.watermarkTime,
                backfillCursor = initial.backfillCursor,
                lastRunAt = now,
                lastError = t.message ?: t::class.simpleName ?: "采集失败",
                updatedAt = now
            )
            val updated = repository.getPool(poolId) ?: initial.copy(status = LocalPoolStatus.FAILED, lastError = t.message)
            LocalPoolCollectReport(
                pool = updated,
                mode = mode,
                stoppedReason = "error"
            )
        } finally {
            lock.unlock()
        }
    }

    private suspend fun runIncremental(
        pool: LocalCollectionPool,
        site: BooruSiteConfig,
        booruSettings: BooruSourcesSettings,
        shouldContinue: () -> Boolean
    ): LocalPoolCollectReport {
        val pageLimit = defaultPageLimit(site.engineType)
        val maxPages = pool.maxPagesPerRun.coerceIn(1, 100)
        var cursor: String? = null
        var pageNum = 1
        var pagesFetched = 0
        var totalNew = 0
        var totalUpdated = 0
        var topIdSeen: String? = null
        var topTimeSeen: Long? = null
        var stoppedReason = "completed"
        var reachedWatermark = false

        while (pagesFetched < maxPages && shouldContinue()) {
            val now = clock()
            val rawPage = booruRegistry.searchSafely(
                settings = booruSettings,
                site = site,
                query = ArtworkQuery(
                    rawQuery = pool.seedQuery,
                    maxRating = pool.maxRating,
                    cursor = cursor,
                    page = pageNum,
                    limit = pageLimit
                )
            ).getOrThrow()

            pagesFetched++
            if (rawPage.items.isEmpty()) {
                stoppedReason = "exhausted"
                break
            }

            if (topIdSeen == null) {
                topIdSeen = rawPage.items.first().key.nativeId
            }
            val pageMaxTime = rawPage.items.maxOfOrNull { estimateTimestampMs(it) }
            if (pageMaxTime != null && pageMaxTime > 0L && (topTimeSeen == null || pageMaxTime > topTimeSeen)) {
                topTimeSeen = pageMaxTime
            }

            val freshItems = filterBeforeWatermark(rawPage.items, pool, site.engineType)
            if (freshItems.size < rawPage.items.size) {
                reachedWatermark = true
            }

            if (freshItems.isNotEmpty()) {
                val inserted = repository.saveCollectedBatch(
                    poolId = pool.poolId,
                    artworks = freshItems,
                    collectedAt = now,
                    captureSnapshot = true
                )
                totalNew += inserted
                totalUpdated += (freshItems.size - inserted).coerceAtLeast(0)
            }

            if (reachedWatermark) {
                stoppedReason = "watermark_reached"
                break
            }
            if (!rawPage.hasMore || rawPage.nextCursor.isNullOrBlank()) {
                stoppedReason = "exhausted"
                break
            }
            cursor = rawPage.nextCursor
            pageNum++
        }

        val finishMs = clock()
        val finalStatus = if (!shouldContinue()) LocalPoolStatus.PARTIAL else LocalPoolStatus.COMPLETED
        val nextWmId = resolveNewWatermarkId(pool.watermarkId, topIdSeen, site.engineType)
        val nextWmTime = maxOfNullable(pool.watermarkTime, topTimeSeen)
        repository.updatePoolCheckpoint(
            poolId = pool.poolId,
            status = finalStatus,
            watermarkId = nextWmId,
            watermarkTime = nextWmTime,
            backfillCursor = pool.backfillCursor,
            lastRunAt = finishMs,
            lastError = null,
            updatedAt = finishMs
        )
        val updated = repository.getPool(pool.poolId) ?: pool.copy(
            status = finalStatus,
            watermarkId = nextWmId,
            watermarkTime = nextWmTime,
            lastRunAt = finishMs,
            updatedAt = finishMs
        )
        return LocalPoolCollectReport(
            pool = updated,
            mode = LocalPoolCollectMode.INCREMENTAL,
            pagesFetched = pagesFetched,
            newArtworks = totalNew,
            updatedArtworks = totalUpdated,
            snapshotsCaptured = totalNew + totalUpdated,
            stoppedReason = if (finalStatus == LocalPoolStatus.PARTIAL) "interrupted" else stoppedReason
        )
    }

    private suspend fun runBackfill(
        pool: LocalCollectionPool,
        site: BooruSiteConfig,
        booruSettings: BooruSourcesSettings,
        shouldContinue: () -> Boolean
    ): LocalPoolCollectReport {
        val pageLimit = defaultPageLimit(site.engineType)
        val maxPages = pool.maxPagesPerRun.coerceIn(1, 100)
        var cursor: String? = pool.backfillCursor
        var pageNum = cursor?.toIntOrNull() ?: 1
        var gelbooruIdAnchor: Long? = parseGelbooruAnchor(cursor)
        if (gelbooruIdAnchor != null) {
            cursor = null
            pageNum = 1
        }

        var pagesFetched = 0
        var totalNew = 0
        var totalUpdated = 0
        var lowestIdSeen: Long? = gelbooruIdAnchor
        var highestIdSeen: String? = pool.watermarkId
        var stoppedReason = "page_budget_reached"
        var exhausted = false

        while (pagesFetched < maxPages && shouldContinue()) {
            val currentCount = repository.countArtworks(poolId = pool.poolId)
            if (currentCount >= pool.maxArtworks) {
                stoppedReason = "item_budget_reached"
                break
            }

            val now = clock()
            val effectiveQuery = if (site.engineType == BooruEngineType.GELBOORU_DAPI && gelbooruIdAnchor != null) {
                "${pool.seedQuery.trim()} id:<=$gelbooruIdAnchor".trim()
            } else {
                pool.seedQuery
            }

            val rawPage = booruRegistry.searchSafely(
                settings = booruSettings,
                site = site,
                query = ArtworkQuery(
                    rawQuery = effectiveQuery,
                    maxRating = pool.maxRating,
                    cursor = cursor,
                    page = pageNum,
                    limit = pageLimit
                )
            ).getOrThrow()

            pagesFetched++
            if (rawPage.items.isEmpty()) {
                exhausted = true
                stoppedReason = "exhausted"
                break
            }

            if (highestIdSeen == null) {
                highestIdSeen = rawPage.items.first().key.nativeId
            }
            val pageMinId = rawPage.items.mapNotNull { it.key.nativeId.toLongOrNull() }.minOrNull()
            if (pageMinId != null && (lowestIdSeen == null || pageMinId < lowestIdSeen)) {
                lowestIdSeen = pageMinId
            }

            val inserted = repository.saveCollectedBatch(
                poolId = pool.poolId,
                artworks = rawPage.items,
                collectedAt = now,
                captureSnapshot = true
            )
            totalNew += inserted
            totalUpdated += (rawPage.items.size - inserted).coerceAtLeast(0)

            if (!rawPage.hasMore || rawPage.nextCursor.isNullOrBlank()) {
                exhausted = true
                stoppedReason = "exhausted"
                break
            }

            if (site.engineType == BooruEngineType.GELBOORU_DAPI &&
                (rawPage.nextCursor?.toIntOrNull() ?: 0) * pageLimit >= GELBOORU_SAFE_OFFSET_LIMIT &&
                lowestIdSeen != null
            ) {
                gelbooruIdAnchor = (lowestIdSeen - 1L).coerceAtLeast(1L)
                cursor = null
                pageNum = 1
            } else {
                cursor = rawPage.nextCursor
                pageNum++
            }
        }

        val finalCount = repository.countArtworks(poolId = pool.poolId)
        val finishMs = clock()
        val persistedCursor = when {
            exhausted -> null
            site.engineType == BooruEngineType.GELBOORU_DAPI && gelbooruIdAnchor != null -> "id<=$gelbooruIdAnchor"
            else -> cursor
        }
        val finalStatus = if (exhausted || finalCount >= pool.maxArtworks) {
            LocalPoolStatus.COMPLETED
        } else {
            LocalPoolStatus.PARTIAL
        }
        val nextWmId = resolveNewWatermarkId(pool.watermarkId, highestIdSeen, site.engineType)
        repository.updatePoolCheckpoint(
            poolId = pool.poolId,
            status = finalStatus,
            watermarkId = nextWmId,
            watermarkTime = pool.watermarkTime,
            backfillCursor = persistedCursor,
            lastRunAt = finishMs,
            lastError = null,
            updatedAt = finishMs
        )
        val updated = repository.getPool(pool.poolId) ?: pool.copy(
            status = finalStatus,
            watermarkId = nextWmId,
            backfillCursor = persistedCursor,
            lastRunAt = finishMs,
            updatedAt = finishMs
        )
        return LocalPoolCollectReport(
            pool = updated,
            mode = LocalPoolCollectMode.BACKFILL,
            pagesFetched = pagesFetched,
            newArtworks = totalNew,
            updatedArtworks = totalUpdated,
            snapshotsCaptured = totalNew + totalUpdated,
            stoppedReason = stoppedReason
        )
    }

    private suspend fun runSnapshotRefresh(
        pool: LocalCollectionPool,
        site: BooruSiteConfig,
        maxSnapshotItems: Int,
        shouldContinue: () -> Boolean
    ): LocalPoolCollectReport {
        val recent = repository.queryArtworks(
            LocalPoolSearchQuery(
                poolId = pool.poolId,
                sort = LocalPoolSort.LATEST,
                limit = maxSnapshotItems.coerceIn(1, 200)
            ),
            nowMs = clock()
        )
        val refreshedWorks = ArrayList<UnifiedArtwork>()
        var fetched = 0

        for (record in recent) {
            if (!shouldContinue()) break
            val detail = booruRegistry.getDetailSafely(site, record.artwork.key.nativeId).getOrThrow() ?: continue
            fetched++
            refreshedWorks.add(detail)
        }

        val finishMs = clock()
        if (refreshedWorks.isNotEmpty()) {
            repository.saveCollectedBatch(
                poolId = pool.poolId,
                artworks = refreshedWorks,
                collectedAt = finishMs,
                captureSnapshot = true
            )
        }
        val finalStatus = if (!shouldContinue()) LocalPoolStatus.PARTIAL else LocalPoolStatus.COMPLETED
        repository.updatePoolCheckpoint(
            poolId = pool.poolId,
            status = finalStatus,
            watermarkId = pool.watermarkId,
            watermarkTime = pool.watermarkTime,
            backfillCursor = pool.backfillCursor,
            lastRunAt = finishMs,
            lastError = null,
            updatedAt = finishMs
        )
        val updated = repository.getPool(pool.poolId) ?: pool.copy(status = finalStatus, lastRunAt = finishMs, updatedAt = finishMs)
        return LocalPoolCollectReport(
            pool = updated,
            mode = LocalPoolCollectMode.SNAPSHOT_REFRESH,
            pagesFetched = fetched,
            updatedArtworks = refreshedWorks.size,
            snapshotsCaptured = refreshedWorks.size,
            stoppedReason = if (finalStatus == LocalPoolStatus.PARTIAL) "interrupted" else "completed"
        )
    }

    private fun filterBeforeWatermark(
        items: List<UnifiedArtwork>,
        pool: LocalCollectionPool,
        engineType: BooruEngineType
    ): List<UnifiedArtwork> {
        val wmId = pool.watermarkId?.trim()?.takeIf { it.isNotEmpty() }
        val wmTime = pool.watermarkTime
        if (wmId == null && wmTime == null) return items

        if (engineType == BooruEngineType.WALLHAVEN) {
            val kept = ArrayList<UnifiedArtwork>()
            for (item in items) {
                if (wmId != null && item.key.nativeId == wmId) break
                val ts = estimateTimestampMs(item)
                if (wmTime != null && ts > 0L && ts <= wmTime) break
                kept.add(item)
            }
            return kept
        }

        val wmNumeric = wmId?.toLongOrNull()
        val kept = ArrayList<UnifiedArtwork>()
        for (item in items) {
            if (wmId != null && item.key.nativeId == wmId) break
            val itemNum = item.key.nativeId.toLongOrNull()
            if (wmNumeric != null && itemNum != null && itemNum <= wmNumeric) break
            kept.add(item)
        }
        return kept
    }

    private fun resolveNewWatermarkId(
        existing: String?,
        candidate: String?,
        engineType: BooruEngineType
    ): String? {
        if (candidate.isNullOrBlank()) return existing
        if (existing.isNullOrBlank()) return candidate
        if (engineType == BooruEngineType.WALLHAVEN) return candidate
        val oldNum = existing.toLongOrNull()
        val newNum = candidate.toLongOrNull()
        return if (oldNum != null && newNum != null) {
            if (newNum >= oldNum) candidate else existing
        } else {
            candidate
        }
    }

    private fun defaultPageLimit(engineType: BooruEngineType): Int = when (engineType) {
        BooruEngineType.DANBOORU_V2 -> 100
        BooruEngineType.E621 -> 100
        BooruEngineType.GELBOORU_DAPI -> 100
        BooruEngineType.MOEBOORU -> 100
        BooruEngineType.WALLHAVEN -> 24
        BooruEngineType.ANIME_PICTURES -> 80
    }

    private fun parseGelbooruAnchor(cursor: String?): Long? {
        val clean = cursor?.trim().orEmpty()
        return if (clean.startsWith("id<=")) clean.removePrefix("id<=").toLongOrNull() else null
    }

    private fun estimateTimestampMs(work: UnifiedArtwork): Long {
        val raw = work.createdAt.trim()
        if (raw.isEmpty()) return 0L
        raw.toLongOrNull()?.let { n ->
            return if (n in 1_000_000_000L..9_999_999_999L) n * 1000L else n
        }
        val m = Regex("""^(\d{4})-(\d{2})-(\d{2})(?:[T\s](\d{2}):(\d{2}):(\d{2}))?""").find(raw) ?: return 0L
        val y = m.groupValues[1].toIntOrNull() ?: return 0L
        val mo = m.groupValues[2].toIntOrNull() ?: return 0L
        val d = m.groupValues[3].toIntOrNull() ?: return 0L
        val hh = m.groupValues[4].toIntOrNull() ?: 0
        val mm = m.groupValues[5].toIntOrNull() ?: 0
        val ss = m.groupValues[6].toIntOrNull() ?: 0
        val adjY = y - if (mo <= 2) 1 else 0
        val era = (if (adjY >= 0) adjY else adjY - 399) / 400
        val yoe = adjY - era * 400
        val doy = (153 * (mo + if (mo > 2) -3 else 9) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        val days = era * 146097L + doe - 719468L
        return ((days * 86_400L) + hh * 3600L + mm * 60L + ss) * 1000L
    }

    private fun maxOfNullable(a: Long?, b: Long?): Long? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }

    companion object {
        private const val GELBOORU_SAFE_OFFSET_LIMIT = 19_000
    }
}
