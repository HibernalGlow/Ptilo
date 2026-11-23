package org.ptilo.infrastructure.sync

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.PresetCollectionSyncArchive
import org.ptilo.core.domain.RecommendationSyncArchive
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SyncedCollectedWork
import org.ptilo.core.domain.SyncedPopularitySnapshot
import org.ptilo.core.domain.SyncedPresetLink
import org.ptilo.core.domain.SyncedPresetRemoval
import org.ptilo.core.domain.SyncedPresetVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PresetCollectionSyncAndCompressionTest {

    @Test
    fun `unified compression significantly shrinks envelope and stays backward compatible with legacy plain json`() {
        val envelope = PtiloSyncEnvelope(
            exportedAt = 1_700_000_000_000L,
            searchPresets = (1..20).map { i ->
                SearchPreset(id = "preset-$i", name = "热门采集预设 $i", query = "原创 10000users入り tag_$i")
            },
            browseHistory = (1..80).map { i ->
                BrowseHistoryEntry(
                    workId = 100_000L + i,
                    workType = "illust",
                    title = "测试作品标题 #$i",
                    authorId = 1_000L + i,
                    authorName = "画师 $i",
                    coverUrl = "thumb-$i.jpg",
                    visitedAt = 1_700_000_000_000L + i * 1000L
                )
            }
        )
        val legacyJson = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
            .encodeToString(PtiloSyncEnvelope.serializer(), envelope)
            .encodeToByteArray()

        val compressed = SyncCompression.encodeJsonGzip(
            PtiloSyncEnvelope.serializer(),
            envelope,
            SyncCompression.MAX_ENVELOPE_CLEAR_BYTES
        )

        assertTrue(SyncCompression.isGzip(compressed))
        assertTrue(
            compressed.size * 3 < legacyJson.size,
            "Expected compressed (${compressed.size}B) to be < 1/3 of legacy pretty JSON (${legacyJson.size}B)"
        )

        // Round-trip compressed payload
        val decodedCompressed = SyncCompression.decodeJsonMaybeGzip(
            PtiloSyncEnvelope.serializer(),
            compressed,
            SyncCompression.MAX_ENVELOPE_CLEAR_BYTES
        )
        assertEquals(envelope.searchPresets, decodedCompressed.searchPresets)
        assertEquals(envelope.browseHistory, decodedCompressed.browseHistory)

        // Backward compatibility: legacy uncompressed JSON still decodes cleanly
        val decodedLegacy = SyncCompression.decodeJsonMaybeGzip(
            PtiloSyncEnvelope.serializer(),
            legacyJson,
            SyncCompression.MAX_ENVELOPE_CLEAR_BYTES
        )
        assertEquals(envelope.searchPresets, decodedLegacy.searchPresets)
        assertEquals(envelope.browseHistory, decodedLegacy.browseHistory)

        // Size limit enforcement
        assertFailsWith<IllegalArgumentException> {
            SyncCompression.decodeBytes(compressed, maxClearBytes = 64)
        }
    }

    @Test
    fun `webdav client pushes gzipped envelope and pulls both gzipped and legacy plain json`() = runBlocking {
        var storedBody: ByteArray? = null
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            when (req.method) {
                "MKCOL" -> Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(201).message("Created").body(ByteArray(0).toResponseBody()).build()
                "PUT" -> {
                    storedBody = Buffer().also { requireNotNull(req.body).writeTo(it) }.readByteArray()
                    Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(201).message("Created").header("ETag", "\"v1\"").body(ByteArray(0).toResponseBody()).build()
                }
                "GET" -> {
                    val body = storedBody ?: ByteArray(0)
                    Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK").header("ETag", "\"v1\"").body(body.toResponseBody()).build()
                }
                else -> Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(405).message("Method Not Allowed").body(ByteArray(0).toResponseBody()).build()
            }
        }
        val client = WebDavSyncClient(OkHttpClient.Builder().addInterceptor(interceptor).build())
        val creds = PtiloSyncCredentials("user", "pass")
        val env = PtiloSyncEnvelope(
            exportedAt = 123456L,
            searchPresets = listOf(SearchPreset(id = "p1", name = "风景", query = "landscape"))
        )

        val pushResult = client.push("https://dav.example", "/Ptilo/ptilo-sync.json", creds, env)
        assertTrue(pushResult.isSuccess)
        val pushedBytes = assertNotNull(storedBody)
        assertTrue(SyncCompression.isGzip(pushedBytes))

        val pulledCompressed = client.pull("https://dav.example", "/Ptilo/ptilo-sync.json", creds).getOrThrow()
        assertEquals(env.searchPresets, pulledCompressed.envelope?.searchPresets)

        // Simulate legacy uncompressed server file
        storedBody = Json { prettyPrint = true; encodeDefaults = true }
            .encodeToString(PtiloSyncEnvelope.serializer(), env)
            .encodeToByteArray()
        assertFalse(SyncCompression.isGzip(storedBody!!))
        val pulledLegacy = client.pull("https://dav.example", "/Ptilo/ptilo-sync.json", creds).getOrThrow()
        assertEquals(env.searchPresets, pulledLegacy.envelope?.searchPresets)
    }

    @Test
    fun `preset collection archive merges offline active revisions, deduplicates works, and caps snapshots`() {
        val now = 2_000_000_000L
        val work1Old = SyncedCollectedWork(id = 101L, title = "Work 1", authorId = 10L, author = "Alice", bookmarks = 100L, views = 1000L, observedAt = 1_000L)
        val work1New = SyncedCollectedWork(id = 101L, title = "Work 1", authorId = 10L, author = "Alice", bookmarks = 250L, views = 2500L, observedAt = 2_000L, isBookmarked = true)
        val work2 = SyncedCollectedWork(id = 102L, title = "Work 2", authorId = 20L, author = "Bob", bookmarks = 500L, views = 4000L, observedAt = 1_500L)

        val deviceA = PresetCollectionSyncArchive(
            versions = listOf(
                SyncedPresetVersion(
                    id = "rev-a", presetId = "p1", fingerprint = "fp-1", createdAt = 100L, seenAt = 500L,
                    links = listOf(SyncedPresetLink(workId = 101L, linkedAt = 1000L))
                )
            ),
            works = listOf(work1Old),
            snapshots = (1..30).map { i ->
                SyncedPopularitySnapshot(workId = 101L, capturedAt = i * 1000L, bookmarks = i * 10L, views = i * 100L)
            }
        )
        val deviceB = PresetCollectionSyncArchive(
            versions = listOf(
                SyncedPresetVersion(
                    id = "rev-b", presetId = "p1", fingerprint = "fp-1", createdAt = 200L, seenAt = 900L,
                    links = listOf(SyncedPresetLink(workId = 101L, linkedAt = 1200L), SyncedPresetLink(workId = 102L, linkedAt = 1500L))
                )
            ),
            works = listOf(work1New, work2),
            snapshots = listOf(SyncedPopularitySnapshot(workId = 102L, capturedAt = 1500L, bookmarks = 500L, views = 4000L))
        )

        val merged = deviceA.merge(deviceB, now)
        // Offline duplicate active revisions for (p1, fp-1) converge into one canonical revision (earliest createdAt: rev-a)
        assertEquals(1, merged.versions.size)
        val rev = merged.versions.single()
        assertEquals("rev-a", rev.id)
        assertEquals(900L, rev.seenAt)
        assertEquals(listOf(101L, 102L), rev.links.map { it.workId })

        // Work 101 picks newer observed metrics & preserves bookmark flag
        val merged101 = merged.works.first { it.id == 101L }
        assertEquals(250L, merged101.bookmarks)
        assertTrue(merged101.isBookmarked)

        // Snapshots for work 101 capped to 24, keeping earliest baseline (t=1000) + latest 23 (t=8000..30000)
        val snaps101 = merged.snapshots.filter { it.workId == 101L }
        assertEquals(PresetCollectionSyncArchive.MAX_SNAPSHOTS_PER_WORK, snaps101.size)
        assertEquals(1000L, snaps101.first().capturedAt)
        assertEquals(30_000L, snaps101.last().capturedAt)
    }

    @Test
    fun `removed preset revision stays removed when merged with a device that still has it`() {
        val now = 5_000L
        val version = SyncedPresetVersion(
            id = "rev-a", presetId = "p1", fingerprint = "fp", createdAt = 100L,
            links = listOf(SyncedPresetLink(workId = 101L, linkedAt = 100L))
        )
        val work = SyncedCollectedWork(id = 101L, bookmarks = 10L, views = 100L, observedAt = 500L)
        val survivor = PresetCollectionSyncArchive(versions = listOf(version), works = listOf(work))
        val deleting = survivor.copy(
            removals = listOf(SyncedPresetRemoval(revisionId = "rev-a", presetId = "p1", removedAt = 1_000L))
        )

        val merged = survivor.merge(deleting, now)
        assertTrue(merged.versions.isEmpty())
        assertTrue(merged.works.isEmpty())
        assertEquals(1, merged.removals.size)

        // A survivor archive merged again must not resurrect the deletion.
        val again = survivor.merge(merged, now + 1)
        assertTrue(again.versions.isEmpty())
        assertTrue(again.works.isEmpty())
    }

    @Test
    fun `link removal drops only that work and a later re-link survives`() {
        val version = SyncedPresetVersion(
            id = "rev-a", presetId = "p1", fingerprint = "fp", createdAt = 100L,
            links = listOf(SyncedPresetLink(workId = 101L, linkedAt = 100L), SyncedPresetLink(workId = 102L, linkedAt = 100L))
        )
        val removal = SyncedPresetRemoval("rev-a", "p1", "pixiv", 101L, removedAt = 500L)
        val survivor = PresetCollectionSyncArchive(
            versions = listOf(version),
            works = listOf(
                SyncedCollectedWork(id = 101L, bookmarks = 10L, views = 100L, observedAt = 100L),
                SyncedCollectedWork(id = 102L, bookmarks = 20L, views = 200L, observedAt = 100L)
            )
        )
        val deleting = survivor.copy(removals = listOf(removal))

        val merged = survivor.merge(deleting, 1_000L)
        assertEquals(listOf(102L), merged.versions.single().links.map { it.workId })
        assertEquals(listOf(102L), merged.works.map { it.id })

        val relinked = SyncedPresetVersion(
            id = "rev-a", presetId = "p1", fingerprint = "fp", createdAt = 100L,
            links = listOf(SyncedPresetLink(workId = 101L, linkedAt = 600L))
        )
        val mergedAgain = PresetCollectionSyncArchive(
            versions = listOf(relinked),
            works = listOf(SyncedCollectedWork(id = 101L, bookmarks = 10L, views = 100L, observedAt = 200L)),
            removals = listOf(removal)
        ).merge(PresetCollectionSyncArchive(), 2_000L)
        assertEquals(listOf(101L), mergedAgain.versions.single().links.map { it.workId })
    }

    @Test
    fun `newer observation with a sharp counter drop keeps the established metrics`() {
        val older = SyncedCollectedWork(id = 1L, title = "Work", bookmarks = 1_000L, views = 10_000L, observedAt = 1_000L)
        val stale = SyncedCollectedWork(id = 1L, title = "Work", bookmarks = 200L, views = 2_000L, observedAt = 2_000L)

        val merged = SyncedCollectedWork.mergePair(older, stale)
        assertEquals(1_000L, merged.bookmarks)
        assertEquals(10_000L, merged.views)
        assertEquals(2_000L, merged.observedAt)
        assertTrue(merged.regressed)

        // Normal drift still comes from the newer sample.
        val drifted = SyncedCollectedWork(id = 1L, bookmarks = 950L, views = 9_800L, observedAt = 3_000L)
        val accepted = SyncedCollectedWork.mergePair(older, drifted)
        assertEquals(950L, accepted.bookmarks)
        assertFalse(accepted.regressed)
    }

    @Test
    fun `reading cloud sync uploads compressed collections resource when enabled and skips when disabled`() = runBlocking {
        val key = ReadingSyncKey.generate()
        val codec = ReadingSyncCodec(key)
        val objects = mutableMapOf<String, Pair<String, ByteArray>>()
        var seq = 0
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val name = req.url.pathSegments.last()
            val (tag, body) = objects[name] ?: (null to null)
            fun resp(code: Int, bytes: ByteArray = ByteArray(0), etag: String? = null) =
                Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("OK")
                    .body(bytes.toResponseBody()).apply { etag?.let { header("ETag", it) } }.build()
            when (req.method) {
                "MKCOL" -> resp(201)
                "GET" -> if (body == null) resp(404) else resp(200, body, tag)
                "DELETE" -> { objects.remove(name); resp(204) }
                "PUT" -> {
                    val ifMatch = req.header("If-Match")
                    val ifNone = req.header("If-None-Match")
                    if ((ifMatch != null && ifMatch != tag) || (ifNone == "*" && tag != null)) resp(412)
                    else {
                        val bytes = Buffer().also { requireNotNull(req.body).writeTo(it) }.readByteArray()
                        objects[name] = "\"${++seq}\"" to bytes
                        resp(if (tag == null) 201 else 204)
                    }
                }
                else -> resp(405)
            }
        }
        val client = ReadingWebDavClient("https://dav.example/remote/", "/Ptilo/config.json", "", "", OkHttpClient.Builder().addInterceptor(interceptor).build())
        val sampleArchive = PresetCollectionSyncArchive(
            versions = listOf(SyncedPresetVersion("r1", "p1", "fp1", 100L, links = listOf(SyncedPresetLink(workId = 77L, linkedAt = 100L)))),
            works = listOf(SyncedCollectedWork(id = 77L, title = "Collected", authorId = 1L, author = "Auth", bookmarks = 42L, views = 420L, observedAt = 100L))
        )
        var localCollections = sampleArchive
        val local = object : ReadingSyncLocal {
            override suspend fun mergeMarks(accountId: Long, remote: ReadingMarks) = remote
            override suspend fun mergeReview(accountId: Long, remote: ReadingReviewState) = remote
            override suspend fun mergeRecommendations(accountId: Long, remote: RecommendationSyncArchive) = remote
            override suspend fun mergeReader(accountId: Long, remote: ReaderSyncArchive) = remote
            override suspend fun mergeStatistics(accountId: Long, remote: StatisticsSyncArchive) = remote
            override suspend fun mergeCollections(accountId: Long, remote: PresetCollectionSyncArchive): PresetCollectionSyncArchive =
                localCollections.merge(remote, 1000L).also { localCollections = it }
        }

        val cloud = ReadingCloudSync(codec, client, local)
        // When collections = false, no -collections.bin should be uploaded
        cloud.sync(42L, recommendations = false, collections = false) { true }
        assertFalse(objects.keys.any { it.endsWith("-collections.bin") })

        // When collections = true, -collections.bin is uploaded and decrypts cleanly
        cloud.sync(42L, recommendations = false, collections = true) { true }
        val keyName = objects.keys.firstOrNull { it.endsWith("-collections.bin") }
        assertNotNull(keyName)
        val decoded = codec.decode(PresetCollectionSyncArchive.serializer(), objects[keyName]!!.second, 42L, "collections")
        assertEquals(listOf(77L), decoded.works.map { it.id })
    }
}
