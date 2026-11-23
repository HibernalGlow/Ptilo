package org.ptilo.infrastructure.sync

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.ptilo.core.domain.RecommendationSyncArchive
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ReadingCloudSyncTest {
    private val key = ReadingSyncKey.generate()
    private val codec = ReadingSyncCodec(key)

    @Test fun `gzip and encrypted blobs round trip and reject tampering wrong keys and replay`() {
        val serializer = ReadingMarks.serializer()
        val state = ReadingMarks((1L..10_000).map { SeenWork(ReadingWorkRef(ReadingWorkKind.IMAGE, it), setOf(0)) })
        val packed = codec.encode(serializer, state, 42, "marks")
        assertTrue(packed.size < 60 * 1024)
        assertEquals(state, codec.decode(serializer, packed, 42, "marks"))
        assertNotEquals(packed.toList(), codec.encode(serializer, state, 42, "marks").toList())
        assertFailsWith<ReadingSyncFailure> { codec.decode(serializer, packed, 43, "marks") }
        assertFailsWith<ReadingSyncFailure> { codec.decode(serializer, packed, 42, "review") }
        assertFailsWith<ReadingSyncFailure> { ReadingSyncCodec(ReadingSyncKey.generate()).decode(serializer, packed, 42, "marks") }
        val corrupt = packed.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        assertFailsWith<ReadingSyncFailure> { codec.decode(serializer, corrupt, 42, "marks") }
        assertFailsWith<IllegalArgumentException> { codec.decode(serializer, ByteArray(MAX_READING_SYNC_BYTES + 1), 42, "marks") }
    }

    @Test fun `re-pull on conflict and do not rewrite unchanged records`() = runBlocking {
        val server = FakeDav()
        val a = SeenWork(ReadingWorkRef(ReadingWorkKind.IMAGE, 1), setOf(0))
        val b = SeenWork(ReadingWorkRef(ReadingWorkKind.IMAGE, 1), setOf(3))
        val local = Memory(ReadingMarks(listOf(a)))
        server.concurrentWrite = codec.encode(ReadingMarks.serializer(), ReadingMarks(listOf(b)), 42, "marks")
        val cloud = ReadingCloudSync(codec, server.client(), local)
        cloud.sync(42, recommendations = false) { true }
        assertEquals(listOf(a.copy(pages = setOf(0, 3))), local.marks.works)
        assertEquals(2, server.dataWriteAttempts)
        val before = server.objects.values.single().second
        cloud.sync(42, recommendations = false) { true }
        assertEquals(2, server.dataWriteAttempts)
        assertContentEquals(before, server.objects.values.single().second)
        assertTrue(server.objects.keys.single().endsWith("-marks.bin"))
    }

    @Test fun `statistics resource round trips even when recommendations are off`() = runBlocking {
        val server = FakeDav()
        val event = SyncedBehaviorEvent("e1", "WORK_VIEW", System.currentTimeMillis() - 1_000)
        val local = Memory(ReadingMarks(), StatisticsSyncArchive(listOf(event)))
        ReadingCloudSync(codec, server.client(), local).sync(42, recommendations = false) { true }
        assertTrue(server.objects.keys.any { it.endsWith("-statistics.bin") })
        assertEquals(listOf(event), local.statistics.events)
    }

    @Test fun `reject servers that ignore preconditions and never touch user data`() = runBlocking {
        val server = FakeDav(ignoreCondition = true)
        val local = Memory(ReadingMarks(listOf(SeenWork(ReadingWorkRef(ReadingWorkKind.NOVEL, 1), setOf(0)))))
        assertFailsWith<ReadingSyncFailure> {
            ReadingCloudSync(codec, server.client(), local).sync(42, recommendations = false) { true }
        }
        assertEquals(0, server.dataWriteAttempts)
        assertTrue(server.objects.isEmpty())
    }

    private class Memory(
        var marks: ReadingMarks,
        var statistics: StatisticsSyncArchive = StatisticsSyncArchive()
    ) : ReadingSyncLocal {
        override suspend fun mergeMarks(accountId: Long, remote: ReadingMarks) = marks.merge(remote).also { marks = it }
        override suspend fun mergeReview(accountId: Long, remote: ReadingReviewState) = remote
        override suspend fun mergeRecommendations(accountId: Long, remote: RecommendationSyncArchive) = remote
        override suspend fun mergeReader(accountId: Long, remote: ReaderSyncArchive) = remote
        override suspend fun mergeStatistics(accountId: Long, remote: StatisticsSyncArchive) =
            statistics.merge(remote, System.currentTimeMillis()).also { statistics = it }
    }

    private class FakeDav(private val ignoreCondition: Boolean = false) : Interceptor {
        val objects = mutableMapOf<String, Pair<String, ByteArray>>()
        var dataWriteAttempts = 0
        var concurrentWrite: ByteArray? = null
        private var seq = 0
        private fun tag() = "\"${++seq}\""
        fun client() = ReadingWebDavClient("https://dav.example/remote/", "/Ptilo/config.json", "", "",
            OkHttpClient.Builder().addInterceptor(this).build())

        override fun intercept(chain: Interceptor.Chain): Response {
            val req = chain.request()
            val name = req.url.pathSegments.last()
            fun response(code: Int, bytes: ByteArray = byteArrayOf(), etag: String? = null): Response =
                Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("fake DAV")
                    .body(bytes.toResponseBody()).apply { etag?.let { header("ETag", it) } }.build()
            val (existingTag, body) = objects[name] ?: (null to null)
            return when (req.method) {
                "MKCOL" -> response(201)
                "GET" -> if (body == null) response(404) else response(200, body, existingTag)
                "DELETE" -> { assertTrue(name.startsWith("probe-")); objects.remove(name); response(204) }
                "PUT" -> {
                    val ifMatch = req.header("If-Match")
                    val ifNone = req.header("If-None-Match")
                    assertTrue((ifMatch != null) xor (ifNone == "*"))
                    if (name.endsWith(".bin")) {
                        dataWriteAttempts++
                        concurrentWrite?.let {
                            concurrentWrite = null
                            objects[name] = tag() to it
                            return response(412)
                        }
                    }
                    if (!ignoreCondition && (ifMatch != null && ifMatch != existingTag || ifNone == "*" && existingTag != null)) {
                        response(412)
                    } else {
                        val bytes = Buffer().also { requireNotNull(req.body).writeTo(it) }.readByteArray()
                        objects[name] = tag() to bytes
                        response(if (existingTag == null) 201 else 204)
                    }
                }
                else -> response(405)
            }
        }
    }
}
