package org.ptilo.infrastructure.sync

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.ptilo.core.domain.FeedProgressCheckpoint
import org.ptilo.core.domain.FeedProgressStreamKey
import org.ptilo.core.domain.FeedProgressSyncArchive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeedProgressCloudSyncTest {
    private val key = ReadingSyncKey.generate()
    private val codec = ReadingSyncCodec(key)

    private fun sampleCheckpoint(
        streamKey: String,
        updatedAt: Long,
        anchorWorkId: Long = 100L
    ) = FeedProgressCheckpoint(
        streamKey = streamKey,
        anchorWorkId = anchorWorkId,
        neighborWorkIds = listOf(anchorWorkId - 1, anchorWorkId + 1),
        approxIndex = 5,
        scrollOffsetRatio = 0.2f,
        batchId = "b1",
        nextCursor = "cur1",
        updatedAt = updatedAt,
        deviceId = "dev-1",
        deviceLabel = "Device 1"
    )

    @Test
    fun `codec round-trips feed progress archive and enforces authentication and kind check`() {
        val serializer = FeedProgressSyncArchive.serializer()
        val archive = FeedProgressSyncArchive(
            version = 1,
            checkpoints = mapOf(
                "k1" to sampleCheckpoint("k1", 1_700_000_000_000L),
                "k2" to sampleCheckpoint("k2", 1_700_000_001_000L)
            ),
            tombstones = mapOf("k3" to 1_700_000_002_000L)
        )

        val accountId = 12345L
        val encoded = codec.encode(serializer, archive, accountId, "feed_progress")
        assertTrue(encoded.isNotEmpty())

        val decoded = codec.decode(serializer, encoded, accountId, "feed_progress")
        assertEquals(archive, decoded)

        // Reject wrong kind
        assertFailsWith<ReadingSyncFailure> {
            codec.decode(serializer, encoded, accountId, "marks")
        }

        // Reject wrong account
        assertFailsWith<ReadingSyncFailure> {
            codec.decode(serializer, encoded, 99999L, "feed_progress")
        }

        // Reject wrong key
        val wrongCodec = ReadingSyncCodec(ReadingSyncKey.generate())
        assertFailsWith<ReadingSyncFailure> {
            wrongCodec.decode(serializer, encoded, accountId, "feed_progress")
        }
    }

    @Test
    fun `cross-device sync merges checkpoints with LWW and applies tombstones`() = runBlocking<Unit> {
        val server = FakeDav()
        val accountId = 777L
        val now = 1_700_000_000_000L

        // Device A initial state
        val streamA = FeedProgressStreamKey.ranking("daily", "all")
        val streamB = FeedProgressStreamKey.recommend("illust")
        val streamC = FeedProgressStreamKey.search("illust", "frieren", "h1")

        val deviceALocal = MemoryLocal(
            initialArchive = FeedProgressSyncArchive(
                checkpoints = mapOf(
                    streamA to sampleCheckpoint(streamA, updatedAt = now - 10_000L, anchorWorkId = 10L),
                    streamC to sampleCheckpoint(streamC, updatedAt = now - 5_000L, anchorWorkId = 30L)
                )
            ),
            clock = { now }
        )

        val deviceA = ReadingCloudSync(codec, server.client(), deviceALocal)
        deviceA.sync(accountId, recommendations = false, collections = false, feedProgress = true) { true }

        // Verify remote object created
        assertTrue(server.objects.keys.any { it.endsWith("-feed_progress.bin") })

        // Device B initial state:
        // - streamA: newer update (now - 2000L) -> should win over Device A
        // - streamB: new checkpoint on B
        // - streamC: tombstone on B (now - 3000L) -> should win over Device A's older checkpoint (now - 5000L)
        val deviceBLocal = MemoryLocal(
            initialArchive = FeedProgressSyncArchive(
                checkpoints = mapOf(
                    streamA to sampleCheckpoint(streamA, updatedAt = now - 2_000L, anchorWorkId = 11L),
                    streamB to sampleCheckpoint(streamB, updatedAt = now - 1_000L, anchorWorkId = 20L)
                ),
                tombstones = mapOf(
                    streamC to now - 3_000L
                )
            ),
            clock = { now }
        )

        val deviceB = ReadingCloudSync(codec, server.client(), deviceBLocal)
        deviceB.sync(accountId, recommendations = false, collections = false, feedProgress = true) { true }

        // Device B merged state should have:
        // - streamA from B (t = now - 2000L)
        // - streamB from B (t = now - 1000L)
        // - streamC tombstoned (tombstone now - 3000L beats checkpoint now - 5000L)
        assertEquals(now - 2_000L, deviceBLocal.archive.checkpoints[streamA]?.updatedAt)
        assertEquals(11L, deviceBLocal.archive.checkpoints[streamA]?.anchorWorkId)
        assertNotNull(deviceBLocal.archive.checkpoints[streamB])
        assertNull(deviceBLocal.archive.checkpoints[streamC])
        assertEquals(now - 3_000L, deviceBLocal.archive.tombstones[streamC])

        // Now Device A syncs again to receive B's changes
        deviceA.sync(accountId, recommendations = false, collections = false, feedProgress = true) { true }

        // Device A should now match Device B
        assertEquals(now - 2_000L, deviceALocal.archive.checkpoints[streamA]?.updatedAt)
        assertEquals(11L, deviceALocal.archive.checkpoints[streamA]?.anchorWorkId)
        assertNotNull(deviceALocal.archive.checkpoints[streamB])
        assertNull(deviceALocal.archive.checkpoints[streamC])
        assertEquals(now - 3_000L, deviceALocal.archive.tombstones[streamC])
    }

    @Test
    fun `feedProgress false flag skips feed progress sync`() = runBlocking<Unit> {
        val server = FakeDav()
        val accountId = 888L
        val local = MemoryLocal(
            initialArchive = FeedProgressSyncArchive(
                checkpoints = mapOf("k1" to sampleCheckpoint("k1", 1_700_000_000_000L))
            )
        )
        val cloud = ReadingCloudSync(codec, server.client(), local)
        cloud.sync(accountId, recommendations = false, collections = false, feedProgress = false) { true }

        assertTrue(server.objects.keys.none { it.endsWith("-feed_progress.bin") })
    }

    private class MemoryLocal(
        initialArchive: FeedProgressSyncArchive = FeedProgressSyncArchive(),
        private val clock: () -> Long = { System.currentTimeMillis() }
    ) : ReadingSyncLocal {
        var archive: FeedProgressSyncArchive = initialArchive

        override suspend fun mergeMarks(accountId: Long, remote: ReadingMarks): ReadingMarks = remote
        override suspend fun mergeReview(accountId: Long, remote: ReadingReviewState): ReadingReviewState = remote
        override suspend fun mergeRecommendations(accountId: Long, remote: org.ptilo.core.domain.RecommendationSyncArchive) = remote
        override suspend fun mergeReader(accountId: Long, remote: ReaderSyncArchive) = remote
        override suspend fun mergeStatistics(accountId: Long, remote: StatisticsSyncArchive) = remote
        override suspend fun mergeFeedProgress(accountId: Long, remote: FeedProgressSyncArchive): FeedProgressSyncArchive {
            val merged = archive.merge(remote, clock())
            archive = merged
            return merged
        }
    }

    private class FakeDav : Interceptor {
        val objects = mutableMapOf<String, Pair<String, ByteArray>>()
        private var seq = 0
        private fun tag() = "\"${++seq}\""

        fun client() = ReadingWebDavClient(
            "https://dav.example/remote/",
            "/Ptilo/config.json",
            "",
            "",
            OkHttpClient.Builder().addInterceptor(this).build()
        )

        override fun intercept(chain: Interceptor.Chain): Response {
            val req = chain.request()
            val name = req.url.pathSegments.last()
            fun response(code: Int, bytes: ByteArray = byteArrayOf(), etag: String? = null): Response =
                Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("fake DAV")
                    .body(bytes.toResponseBody()).apply { etag?.let { header("ETag", it) } }.build()
            val (existingTag, body) = objects[name] ?: (null to null)
            return when (req.method) {
                "GET" -> if (body != null) response(200, body, existingTag) else response(404)
                "PUT" -> {
                    val ifMatch = req.header("If-Match")
                    if (ifMatch != null && ifMatch != existingTag) return response(412)
                    if (ifMatch == null && existingTag != null) return response(412)
                    val buffer = okio.Buffer()
                    req.body?.writeTo(buffer)
                    val bytes = buffer.readByteArray()
                    val newTag = tag()
                    objects[name] = newTag to bytes
                    response(204, etag = newTag)
                }
                else -> response(200)
            }
        }
    }
}
