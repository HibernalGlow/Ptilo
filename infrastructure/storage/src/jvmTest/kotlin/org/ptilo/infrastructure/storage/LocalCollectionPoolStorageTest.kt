package org.ptilo.infrastructure.storage

import androidx.room3.Room
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.nsh07.pomodoro.data.ptilo.PtiloRoomDatabase
import org.nsh07.pomodoro.data.ptilo.RoomPtiloStorageProvider
import org.nsh07.pomodoro.data.ptilo.buildPtiloRoomDatabase
import org.ptilo.core.contracts.ArtworkAuthorRef
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.source.ArtworkMediaFilter
import org.ptilo.core.domain.source.LocalCollectionPool
import org.ptilo.core.domain.source.LocalPoolSearchQuery
import org.ptilo.core.domain.source.LocalPoolSort
import org.ptilo.core.domain.source.LocalPoolStatus

class LocalCollectionPoolStorageTest {

    @Test
    fun supportsStringNativeIdsAndMultiTagInvertedIndexQueries() = runBlocking {
        val db = buildPtiloRoomDatabase(Room.inMemoryDatabaseBuilder<PtiloRoomDatabase>())
        try {
            val repo = RoomPtiloStorageProvider(db).localCollectionPoolRepository
            val now = 1_760_000_000_000L

            repo.upsertPool(
                LocalCollectionPool(
                    poolId = "pool.danbooru.ptilopsis",
                    name = "Danbooru Ptilopsis",
                    sourceId = SourceIds.BOORU_DANBOORU,
                    seedQuery = "ptilopsis_(arknights)",
                    createdAt = now,
                    updatedAt = now
                )
            )
            repo.upsertPool(
                LocalCollectionPool(
                    poolId = "pool.wallhaven.scenery",
                    name = "Wallhaven Scenery",
                    sourceId = SourceIds.BOORU_WALLHAVEN,
                    seedQuery = "anime landscape",
                    createdAt = now,
                    updatedAt = now
                )
            )

            val danbooruMatch = UnifiedArtwork(
                key = MediaKey(SourceIds.BOORU_DANBOORU, "800001"),
                title = "Ptilopsis at Sunset",
                authors = listOf(ArtworkAuthorRef(name = "artist_a")),
                mediaAssets = listOf(
                    MediaVariant(
                        role = MediaVariantRole.ORIGINAL,
                        url = "https://example.test/800001.png",
                        width = 1920,
                        height = 1080,
                        md5 = "md5_shared_001"
                    )
                ),
                tags = listOf(
                    NormalizedTag("ptilopsis_(arknights)", category = TagCategory.CHARACTER),
                    NormalizedTag("1girl"),
                    NormalizedTag("solo"),
                    NormalizedTag("white_hair"),
                    NormalizedTag("sunset")
                ),
                rating = ContentRating.GENERAL,
                score = 120,
                favoriteCount = 85,
                createdAt = "2026-11-28T10:00:00Z"
            )
            val danbooruAiExcluded = danbooruMatch.copy(
                key = MediaKey(SourceIds.BOORU_DANBOORU, "800002"),
                mediaAssets = listOf(
                    MediaVariant(
                        role = MediaVariantRole.ORIGINAL,
                        url = "https://example.test/800002.png",
                        md5 = "md5_unique_002"
                    )
                ),
                tags = danbooruMatch.tags + NormalizedTag("ai_generated")
            )
            val wallhavenAlphaId = UnifiedArtwork(
                key = MediaKey(SourceIds.BOORU_WALLHAVEN, "d688lg"),
                title = "Night Sky",
                mediaAssets = listOf(
                    MediaVariant(
                        role = MediaVariantRole.ORIGINAL,
                        url = "https://example.test/d688lg.mp4",
                        mimeType = "video/mp4",
                        md5 = "md5_wh_001"
                    )
                ),
                tags = listOf(NormalizedTag("scenery"), NormalizedTag("night_sky")),
                rating = ContentRating.GENERAL,
                score = 45,
                createdAt = "2026-11-29T12:00:00Z"
            )

            assertEquals(2, repo.saveCollectedBatch("pool.danbooru.ptilopsis", listOf(danbooruMatch, danbooruAiExcluded), collectedAt = now))
            assertEquals(1, repo.saveCollectedBatch("pool.wallhaven.scenery", listOf(wallhavenAlphaId), collectedAt = now))

            // 5-tag AND + 1 NOT query locally (impossible on anonymous/member Danbooru API)
            val filtered = repo.queryArtworks(
                LocalPoolSearchQuery(
                    poolId = "pool.danbooru.ptilopsis",
                    includeTags = listOf("ptilopsis_(arknights)", "1girl", "solo", "white_hair"),
                    anyTags = listOf("sunset", "sunrise"),
                    excludeTags = listOf("ai_generated"),
                    maxRating = ContentRating.SENSITIVE,
                    minScore = 100
                ),
                nowMs = now
            )
            assertEquals(listOf(MediaKey(SourceIds.BOORU_DANBOORU, "800001")), filtered.map { it.artwork.key })

            // Alphanumeric Wallhaven ID + video mediaType filter
            val videos = repo.queryArtworks(
                LocalPoolSearchQuery(
                    poolId = "pool.wallhaven.scenery",
                    mediaFilter = ArtworkMediaFilter.VIDEO
                ),
                nowMs = now
            )
            assertEquals(listOf(MediaKey(SourceIds.BOORU_WALLHAVEN, "d688lg")), videos.map { it.artwork.key })
            assertEquals(ArtworkMediaFilter.VIDEO, videos.single().mediaType)

            val stats = repo.poolStats("pool.danbooru.ptilopsis")
            assertEquals(2, stats.artworkCount)
            assertEquals(6, stats.uniqueTagCount)
            assertEquals(2, stats.snapshotCount)
            assertEquals(now, stats.lastCollectedAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun computesScoreGrowthRankingAndCrossSourceMd5Deduplication() = runBlocking {
        val db = buildPtiloRoomDatabase(Room.inMemoryDatabaseBuilder<PtiloRoomDatabase>())
        try {
            val repo = RoomPtiloStorageProvider(db).localCollectionPoolRepository
            val t1 = 1_760_000_000_000L
            val t2 = t1 + 86_400_000L

            repo.upsertPool(
                LocalCollectionPool(
                    poolId = "pool.gelbooru.arknights",
                    name = "Gelbooru Arknights",
                    sourceId = SourceIds.BOORU_GELBOORU,
                    seedQuery = "arknights",
                    createdAt = t1,
                    updatedAt = t1
                )
            )
            repo.upsertPool(
                LocalCollectionPool(
                    poolId = "pool.danbooru.arknights",
                    name = "Danbooru Arknights",
                    sourceId = SourceIds.BOORU_DANBOORU,
                    seedQuery = "arknights",
                    createdAt = t1,
                    updatedAt = t1
                )
            )

            val gelSlow = UnifiedArtwork(
                key = MediaKey(SourceIds.BOORU_GELBOORU, "101"),
                mediaAssets = listOf(MediaVariant(MediaVariantRole.ORIGINAL, "https://example.test/101.jpg", md5 = "same_md5")),
                tags = listOf(NormalizedTag("arknights")),
                rating = ContentRating.GENERAL,
                score = 200
            )
            val gelFast = UnifiedArtwork(
                key = MediaKey(SourceIds.BOORU_GELBOORU, "102"),
                mediaAssets = listOf(MediaVariant(MediaVariantRole.ORIGINAL, "https://example.test/102.jpg", md5 = "fast_md5")),
                tags = listOf(NormalizedTag("arknights")),
                rating = ContentRating.GENERAL,
                score = 30
            )
            val danbooruDup = UnifiedArtwork(
                key = MediaKey(SourceIds.BOORU_DANBOORU, "501"),
                mediaAssets = listOf(MediaVariant(MediaVariantRole.ORIGINAL, "https://example.test/501.jpg", md5 = "same_md5")),
                tags = listOf(NormalizedTag("arknights")),
                rating = ContentRating.GENERAL,
                score = 250
            )

            // Initial snapshot at t1
            repo.saveCollectedBatch("pool.gelbooru.arknights", listOf(gelSlow, gelFast), collectedAt = t1, captureSnapshot = true)
            repo.saveCollectedBatch("pool.danbooru.arknights", listOf(danbooruDup), collectedAt = t1, captureSnapshot = true)

            // Updated snapshot at t2: gelFast grows by +90, gelSlow grows by +5
            repo.saveCollectedBatch(
                "pool.gelbooru.arknights",
                listOf(gelSlow.copy(score = 205), gelFast.copy(score = 120)),
                collectedAt = t2,
                captureSnapshot = true
            )

            val growthRanked = repo.queryArtworks(
                LocalPoolSearchQuery(
                    poolId = "pool.gelbooru.arknights",
                    sort = LocalPoolSort.SCORE_GROWTH_DESC,
                    growthWindowMs = 7L * 86_400_000L
                ),
                nowMs = t2
            )
            assertEquals(listOf("102", "101"), growthRanked.map { it.artwork.key.nativeId })
            assertEquals(90, growthRanked[0].scoreDelta)
            assertEquals(5, growthRanked[1].scoreDelta)
            assertEquals(2, repo.listSnapshots(MediaKey(SourceIds.BOORU_GELBOORU, "102")).size)

            // Cross-source MD5 deduplication collapses gelSlow (score 205) and danbooruDup (score 250) into 1
            val deduped = repo.queryArtworks(
                LocalPoolSearchQuery(
                    sourceIds = setOf(SourceIds.BOORU_GELBOORU, SourceIds.BOORU_DANBOORU),
                    deduplicateByMd5 = true,
                    sort = LocalPoolSort.SCORE_DESC
                ),
                nowMs = t2
            )
            assertEquals(2, deduped.size)
            assertEquals(MediaKey(SourceIds.BOORU_DANBOORU, "501"), deduped[0].artwork.key)
            assertEquals(MediaKey(SourceIds.BOORU_GELBOORU, "102"), deduped[1].artwork.key)

            // Checkpoint update + deletion prunes orphaned artworks
            repo.updatePoolCheckpoint(
                poolId = "pool.gelbooru.arknights",
                status = LocalPoolStatus.COMPLETED,
                watermarkId = "102",
                watermarkTime = t2,
                backfillCursor = null,
                lastRunAt = t2,
                lastError = null,
                updatedAt = t2
            )
            val updatedPool = repo.getPool("pool.gelbooru.arknights")
            assertNotNull(updatedPool)
            assertEquals(LocalPoolStatus.COMPLETED, updatedPool.status)
            assertEquals("102", updatedPool.watermarkId)

            assertTrue(repo.deletePool("pool.gelbooru.arknights", pruneOrphans = true))
            assertEquals(1, repo.countArtworks())
        } finally {
            db.close()
        }
    }
}
