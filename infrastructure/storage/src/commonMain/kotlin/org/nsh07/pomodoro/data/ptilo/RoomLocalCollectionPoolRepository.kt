package org.nsh07.pomodoro.data.ptilo

import androidx.room3.immediateTransaction
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteStatement
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.source.ArtworkMediaFilter
import org.ptilo.core.domain.source.LocalCollectionPool
import org.ptilo.core.domain.source.LocalCollectionPoolRepository
import org.ptilo.core.domain.source.LocalPoolArtworkRecord
import org.ptilo.core.domain.source.LocalPoolSearchQuery
import org.ptilo.core.domain.source.LocalPoolSnapshot
import org.ptilo.core.domain.source.LocalPoolSort
import org.ptilo.core.domain.source.LocalPoolStats
import org.ptilo.core.domain.source.LocalPoolStatus

internal class RoomLocalCollectionPoolRepository(
    private val db: PtiloRoomDatabase
) : LocalCollectionPoolRepository {

    private val dao: PtiloLocalCollectionPoolDao get() = db.localCollectionPoolDao()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    override suspend fun upsertPool(pool: LocalCollectionPool) {
        dao.upsertPool(pool.toEntity())
    }

    override suspend fun getPool(poolId: String): LocalCollectionPool? =
        dao.getPool(poolId)?.toDomain()

    override suspend fun listPools(sourceId: String?): List<LocalCollectionPool> =
        dao.listPools(sourceId).map { it.toDomain() }

    override fun observePools(): Flow<List<LocalCollectionPool>> =
        dao.observePools().map { rows -> rows.map { it.toDomain() } }

    override suspend fun deletePool(poolId: String, pruneOrphans: Boolean): Boolean {
        val deleted = dao.deletePool(poolId) > 0
        dao.deletePoolLinks(poolId)
        if (pruneOrphans) {
            pruneOrphanedArtworks()
        }
        return deleted
    }

    override suspend fun updatePoolCheckpoint(
        poolId: String,
        status: LocalPoolStatus,
        watermarkId: String?,
        watermarkTime: Long?,
        backfillCursor: String?,
        lastRunAt: Long?,
        lastError: String?,
        updatedAt: Long
    ) {
        dao.updatePoolCheckpoint(
            poolId = poolId,
            status = status.name,
            watermarkId = watermarkId,
            watermarkTime = watermarkTime,
            backfillCursor = backfillCursor,
            lastRunAt = lastRunAt,
            lastError = lastError,
            updatedAt = updatedAt
        )
    }

    override suspend fun saveCollectedBatch(
        poolId: String,
        artworks: List<UnifiedArtwork>,
        collectedAt: Long,
        captureSnapshot: Boolean
    ): Int {
        if (artworks.isEmpty()) return 0
        val distinctWorks = artworks.distinctBy { it.key }
        val entities = distinctWorks.map { it.toCollectedEntity(collectedAt, json) }
        val links = distinctWorks.map { work ->
            LocalPoolArtworkLinkEntity(
                poolId = poolId,
                sourceId = work.key.sourceId,
                nativeId = work.key.nativeId,
                linkedAt = collectedAt
            )
        }
        val snapshots = if (captureSnapshot) {
            distinctWorks.map { work ->
                LocalArtworkSnapshotEntity(
                    sourceId = work.key.sourceId,
                    nativeId = work.key.nativeId,
                    capturedAt = collectedAt,
                    score = work.score,
                    favoriteCount = work.favoriteCount
                )
            }
        } else {
            emptyList()
        }

        dao.upsertArtworks(entities)
        for (work in distinctWorks) {
            dao.deleteArtworkTags(work.key.sourceId, work.key.nativeId)
            val tagRows = work.tags
                .map { tag -> tag.name.trim().lowercase() to tag.category.name }
                .filter { (name, _) -> name.isNotEmpty() }
                .distinctBy { it.first }
                .map { (name, category) ->
                    LocalCollectedArtworkTagEntity(
                        sourceId = work.key.sourceId,
                        nativeId = work.key.nativeId,
                        tagName = name,
                        category = category
                    )
                }
            if (tagRows.isNotEmpty()) {
                dao.insertArtworkTags(tagRows)
            }
        }
        val insertedLinks = dao.insertPoolLinks(links)
        if (snapshots.isNotEmpty()) {
            dao.insertSnapshots(snapshots)
        }
        return insertedLinks.count { it != -1L }
    }

    override suspend fun queryArtworks(
        query: LocalPoolSearchQuery,
        nowMs: Long
    ): List<LocalPoolArtworkRecord> {
        val includeTags = query.includeTags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        val anyTags = query.anyTags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
        val excludeTags = query.excludeTags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()

        val args = mutableListOf<Any?>()
        val selectDeltaExpr = if (query.sort == LocalPoolSort.SCORE_GROWTH_DESC) {
            val windowStart = (nowMs - query.growthWindowMs.coerceAtLeast(1L)).coerceAtLeast(0L)
            args.add(windowStart)
            "(a.score - COALESCE((SELECT s.score FROM local_artwork_snapshots s " +
                "WHERE s.sourceId = a.sourceId AND s.nativeId = a.nativeId AND s.capturedAt >= ? " +
                "ORDER BY s.capturedAt ASC LIMIT 1), a.score)) AS scoreDelta"
        } else {
            "NULL AS scoreDelta"
        }

        val sql = StringBuilder()
        sql.append("SELECT a.payloadJson, a.md5, a.mediaType, a.publishedAt, a.collectedAt, a.updatedAt, ")
        sql.append(selectDeltaExpr)
        sql.append(" FROM local_collected_artworks a ")

        if (!query.poolId.isNullOrBlank()) {
            sql.append("INNER JOIN local_pool_artwork_links l ON l.sourceId = a.sourceId AND l.nativeId = a.nativeId AND l.poolId = ? ")
            args.add(query.poolId)
        }

        val where = mutableListOf<String>()
        if (query.sourceIds.isNotEmpty()) {
            val placeholders = query.sourceIds.joinToString(",") { "?" }
            where.add("a.sourceId IN ($placeholders)")
            args.addAll(query.sourceIds)
        }
        query.maxRating?.let { maxRating ->
            where.add("a.ratingSeverity <= ?")
            args.add(maxRating.severity)
        }
        if (query.mediaFilter != ArtworkMediaFilter.ALL) {
            where.add("a.mediaType = ?")
            args.add(query.mediaFilter.name)
        }
        query.minScore?.let { minScore ->
            where.add("a.score >= ?")
            args.add(minScore)
        }
        query.publishedAfterMs?.let { afterMs ->
            where.add("a.publishedAt IS NOT NULL AND a.publishedAt >= ?")
            args.add(afterMs)
        }
        if (includeTags.isNotEmpty()) {
            val placeholders = includeTags.joinToString(",") { "?" }
            where.add(
                "(SELECT COUNT(DISTINCT t.tagName) FROM local_collected_artwork_tags t " +
                    "WHERE t.sourceId = a.sourceId AND t.nativeId = a.nativeId AND t.tagName IN ($placeholders)) = ?"
            )
            args.addAll(includeTags)
            args.add(includeTags.size)
        }
        if (anyTags.isNotEmpty()) {
            val placeholders = anyTags.joinToString(",") { "?" }
            where.add(
                "EXISTS (SELECT 1 FROM local_collected_artwork_tags t " +
                    "WHERE t.sourceId = a.sourceId AND t.nativeId = a.nativeId AND t.tagName IN ($placeholders))"
            )
            args.addAll(anyTags)
        }
        if (excludeTags.isNotEmpty()) {
            val placeholders = excludeTags.joinToString(",") { "?" }
            where.add(
                "NOT EXISTS (SELECT 1 FROM local_collected_artwork_tags t " +
                    "WHERE t.sourceId = a.sourceId AND t.nativeId = a.nativeId AND t.tagName IN ($placeholders))"
            )
            args.addAll(excludeTags)
        }

        if (where.isNotEmpty()) {
            sql.append("WHERE ").append(where.joinToString(" AND ")).append(' ')
        }

        val orderBy = when (query.sort) {
            LocalPoolSort.LATEST -> "COALESCE(a.publishedAt, a.collectedAt) DESC, a.collectedAt DESC, a.nativeId DESC"
            LocalPoolSort.SCORE_DESC -> "a.score DESC, COALESCE(a.publishedAt, a.collectedAt) DESC"
            LocalPoolSort.SCORE_GROWTH_DESC -> "scoreDelta DESC, a.score DESC, a.collectedAt DESC"
            LocalPoolSort.FAVORITES_DESC -> "a.favoriteCount DESC, a.score DESC, a.collectedAt DESC"
            LocalPoolSort.COLLECTED_AT_DESC -> "a.collectedAt DESC, a.nativeId DESC"
        }
        sql.append("ORDER BY ").append(orderBy).append(' ')

        val safeLimit = query.limit.coerceIn(1, 500)
        val safeOffset = query.offset.coerceAtLeast(0)
        if (query.deduplicateByMd5) {
            val fetchLimit = ((safeOffset + safeLimit) * 2).coerceAtMost(2_000)
            sql.append("LIMIT ?")
            args.add(fetchLimit)
        } else {
            sql.append("LIMIT ? OFFSET ?")
            args.add(safeLimit)
            args.add(safeOffset)
        }

        val rawRows = db.useReaderConnection { conn ->
            conn.usePrepared(sql.toString()) { stmt ->
                stmt.bindPoolArgs(args)
                buildList {
                    while (stmt.step()) {
                        val payloadJson = stmt.getText(0)
                        val artwork = runCatching {
                            json.decodeFromString(UnifiedArtwork.serializer(), payloadJson)
                        }.getOrNull() ?: continue
                        val md5 = stmt.getText(1)
                        val mediaType = ArtworkMediaFilter.entries.find { it.name == stmt.getText(2) }
                            ?: ArtworkMediaFilter.IMAGE
                        val publishedAt = if (stmt.isNull(3)) null else stmt.getLong(3)
                        val collectedAt = stmt.getLong(4)
                        val updatedAt = stmt.getLong(5)
                        val scoreDelta = if (stmt.isNull(6)) null else stmt.getInt(6)
                        add(
                            LocalPoolArtworkRecord(
                                artwork = artwork,
                                md5 = md5,
                                mediaType = mediaType,
                                publishedAt = publishedAt,
                                collectedAt = collectedAt,
                                updatedAt = updatedAt,
                                scoreDelta = scoreDelta
                            )
                        )
                    }
                }
            }
        }

        if (!query.deduplicateByMd5) return rawRows
        val seenMd5 = HashSet<String>()
        val deduped = rawRows.filter { record ->
            val key = record.md5.trim().lowercase()
            key.isEmpty() || seenMd5.add(key)
        }
        return deduped.drop(safeOffset).take(safeLimit)
    }

    override suspend fun countArtworks(poolId: String?, sourceId: String?): Int =
        if (!poolId.isNullOrBlank()) dao.countPoolArtworks(poolId) else dao.countAllArtworks(sourceId)

    override suspend fun poolStats(poolId: String): LocalPoolStats = LocalPoolStats(
        poolId = poolId,
        artworkCount = dao.countPoolArtworks(poolId),
        uniqueTagCount = dao.countUniqueTagsInPool(poolId),
        snapshotCount = dao.countSnapshotsInPool(poolId),
        lastCollectedAt = dao.lastCollectedAt(poolId)
    )

    override suspend fun listSnapshots(key: MediaKey): List<LocalPoolSnapshot> =
        dao.listSnapshots(key.sourceId, key.nativeId).map {
            LocalPoolSnapshot(
                key = MediaKey(it.sourceId, it.nativeId),
                capturedAt = it.capturedAt,
                score = it.score,
                favoriteCount = it.favoriteCount
            )
        }

    override suspend fun pruneOrphanedArtworks(): Int {
        val removed = dao.pruneOrphanedArtworks()
        dao.pruneOrphanedTags()
        dao.pruneOrphanedSnapshots()
        return removed
    }
}

private fun SQLiteStatement.bindPoolArgs(args: List<Any?>) {
    args.forEachIndexed { index, value ->
        when (value) {
            null -> bindNull(index + 1)
            is Long -> bindLong(index + 1, value)
            is Int -> bindLong(index + 1, value.toLong())
            is Double -> bindDouble(index + 1, value)
            is Boolean -> bindLong(index + 1, if (value) 1L else 0L)
            is String -> bindText(index + 1, value)
            else -> error("Unsupported SQL argument: ${value::class}")
        }
    }
}

private fun LocalCollectionPool.toEntity() = LocalCollectionPoolEntity(
    poolId = poolId,
    name = name,
    sourceId = sourceId,
    seedQuery = seedQuery,
    maxRating = maxRating.name,
    maxPagesPerRun = maxPagesPerRun,
    maxArtworks = maxArtworks,
    autoIntervalMinutes = autoIntervalMinutes,
    enabled = enabled,
    status = status.name,
    watermarkId = watermarkId,
    watermarkTime = watermarkTime,
    backfillCursor = backfillCursor,
    lastRunAt = lastRunAt,
    lastError = lastError,
    createdAt = createdAt,
    updatedAt = updatedAt
)

private fun LocalCollectionPoolEntity.toDomain() = LocalCollectionPool(
    poolId = poolId,
    name = name,
    sourceId = sourceId,
    seedQuery = seedQuery,
    maxRating = ContentRating.entries.find { it.name == maxRating } ?: ContentRating.SENSITIVE,
    maxPagesPerRun = maxPagesPerRun,
    maxArtworks = maxArtworks,
    autoIntervalMinutes = autoIntervalMinutes,
    enabled = enabled,
    status = LocalPoolStatus.entries.find { it.name == status } ?: LocalPoolStatus.IDLE,
    watermarkId = watermarkId,
    watermarkTime = watermarkTime,
    backfillCursor = backfillCursor,
    lastRunAt = lastRunAt,
    lastError = lastError,
    createdAt = createdAt,
    updatedAt = updatedAt
)

private fun UnifiedArtwork.toCollectedEntity(collectedAt: Long, json: Json): LocalCollectedArtworkEntity {
    val md5 = variantFor(MediaVariantRole.ORIGINAL)?.md5?.takeIf { it.isNotBlank() }
        ?: variantFor(MediaVariantRole.SAMPLE)?.md5?.takeIf { it.isNotBlank() }
        ?: variantFor(MediaVariantRole.PREVIEW)?.md5?.takeIf { it.isNotBlank() }
        ?: extMetadata["md5"].orEmpty()
    val mediaType = inferLocalMediaFilter(this)
    return LocalCollectedArtworkEntity(
        sourceId = key.sourceId,
        nativeId = key.nativeId,
        title = title.orEmpty(),
        authorName = authors.firstOrNull()?.name.orEmpty(),
        rating = rating.name,
        ratingSeverity = rating.severity,
        mediaType = mediaType.name,
        score = score,
        favoriteCount = favoriteCount,
        width = width,
        height = height,
        md5 = md5.trim().lowercase(),
        sourceUrl = sourceUrl.orEmpty(),
        publishedAt = parsePublishedEpochMs(createdAt),
        collectedAt = collectedAt,
        updatedAt = collectedAt,
        payloadJson = json.encodeToString(UnifiedArtwork.serializer(), this)
    )
}

private fun inferLocalMediaFilter(artwork: UnifiedArtwork): ArtworkMediaFilter {
    val url = artwork.originalUrl().ifBlank { artwork.sampleUrl() }.lowercase()
    val mime = artwork.variantFor(MediaVariantRole.ORIGINAL)?.mimeType?.lowercase().orEmpty()
    return when {
        mime.startsWith("video/") || url.endsWith(".mp4") || url.endsWith(".webm") -> ArtworkMediaFilter.VIDEO
        mime == "image/gif" || url.endsWith(".gif") || artwork.extMetadata["type"] == "ugoira" -> ArtworkMediaFilter.ANIMATED_GIF
        else -> ArtworkMediaFilter.IMAGE
    }
}

private fun parsePublishedEpochMs(raw: String): Long? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    trimmed.toLongOrNull()?.let { numeric ->
        return if (numeric < 10_000_000_000L) numeric * 1000L else numeric
    }
    return runCatching {
        kotlinx.datetime.Instant.parse(trimmed).toEpochMilliseconds()
    }.getOrNull()
}
