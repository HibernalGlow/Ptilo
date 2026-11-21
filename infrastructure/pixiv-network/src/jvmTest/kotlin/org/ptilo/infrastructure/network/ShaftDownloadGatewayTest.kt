package org.ptilo.infrastructure.network

import ceui.pixiv.download.StageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.ptilo.core.domain.PtiloSettings
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShaftDownloadGatewayTest {
    @get:Rule
    val folder = TemporaryFolder()
    private lateinit var server: MockWebServer
    private lateinit var destination: File
    private val settings = PtiloSettings()
    private val client = OkHttpClient.Builder().retryOnConnectionFailure(false).build()
    private val gateway = PixivDownloadClient { client }
    private val image = ByteArray(4096) { 0x20 }.apply {
        this[0] = 0xFF.toByte()
        this[1] = 0xD8.toByte()
        this[2] = 0xFF.toByte()
        this[lastIndex - 1] = 0xFF.toByte()
        this[lastIndex] = 0xD9.toByte()
    }
    private val part get() = File(destination.path + ".part")
    private val metadata get() = File(destination.path + ".part.meta")
    private val url get() = server.url("/image.jpg").newBuilder().host("127.0.0.1").build().toString()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        destination = File(folder.root, "image.jpg")
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun legacyPartialResumesThroughThePublicGateway() = runBlocking {
        part.writeBytes(image.copyOfRange(0, 100))
        server.enqueue(partialResponse(100))
        val progress = mutableListOf<Pair<Long, Long>>()
        assertEquals(image.size.toLong(), gateway.downloadFile(url, destination.path, settings) { done, total ->
            progress += done to total
        }.getOrThrow())
        assertEquals("bytes=100-", server.takeRequest().getHeader("Range"))
        assertContentEquals(image, destination.readBytes())
        assertEquals(image.size.toLong() to image.size.toLong(), progress.last())
        assertFalse(part.exists())
        assertFalse(metadata.exists())
    }

    @Test
    fun nativeManifestAddsIfRangeAndFullResponsesTruncateThePartial() = runBlocking {
        part.writeBytes(image.copyOfRange(0, 100))
        StageStore.writeManifest(metadata, StageStore.buildManifest(url, "\"v1\"", null, image.size.toLong()))
        server.enqueue(fullResponse())
        assertTrue(download().isSuccess)
        val request = server.takeRequest()
        assertEquals("bytes=100-", request.getHeader("Range"))
        assertEquals("\"v1\"", request.getHeader("If-Range"))
        assertContentEquals(image, destination.readBytes())
    }

    @Test
    fun wrongContentRangeClearsTheStageAndTheNextAttemptStartsFresh() = runBlocking {
        destination.writeText("previous download")
        part.writeBytes(image.copyOfRange(0, 100))
        server.enqueue(partialResponse(99))
        assertTrue(download().isFailure)
        assertEquals("previous download", destination.readText())
        assertFalse(part.exists())
        assertFalse(metadata.exists())
        server.takeRequest()
        server.enqueue(fullResponse())
        assertTrue(download().isSuccess)
        assertNull(server.takeRequest().getHeader("Range"))
        assertContentEquals(image, destination.readBytes())
    }

    @Test
    fun native416CompletionPublishesTheExistingPartial() = runBlocking {
        part.writeBytes(image)
        server.enqueue(MockResponse().setResponseCode(416).setHeader("Content-Range", "bytes */${image.size}"))
        assertTrue(download().isSuccess)
        assertEquals("bytes=${image.size}-", server.takeRequest().getHeader("Range"))
        assertContentEquals(image, destination.readBytes())
    }

    @Test
    fun completeManifestPublishesWithoutAnotherNetworkRequest() = runBlocking {
        part.writeBytes(image)
        StageStore.writeManifest(metadata, StageStore.buildManifest(url, "\"v1\"", null, image.size.toLong()))
        val offline = PixivDownloadClient { error("A completed stage must skip the network") }
        assertTrue(offline.downloadFile(url, destination.path, settings) { _, _ -> }.isSuccess)
        assertContentEquals(image, destination.readBytes())
    }

    @Test
    fun aDifferentSourceOrCorruptManifestRestartsFromZero() = runBlocking {
        val manifests = listOf("{broken", """{"url":"https://example.invalid/old.jpg","total":100}""")
        for (manifest in manifests) {
            part.writeBytes(image.copyOfRange(0, 100))
            metadata.writeText(manifest)
            server.enqueue(fullResponse())
            assertTrue(download().isSuccess)
            assertNull(server.takeRequest().getHeader("Range"))
            assertContentEquals(image, destination.readBytes())
        }
    }

    @Test
    fun brokenConnectionKeepsBytesAndValidatorForTheNextAttempt() = runBlocking {
        destination.writeText("previous download")
        server.enqueue(fullResponse().setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        assertTrue(download().isFailure)
        server.takeRequest()
        val offset = part.length().toInt()
        assertTrue(offset in 1 until image.size)
        assertEquals("previous download", destination.readText())
        assertEquals("\"v1\"", StageStore.readManifest(metadata)?.validator)
        server.enqueue(partialResponse(offset))
        download().getOrThrow()
        val request = server.takeRequest()
        assertEquals("bytes=$offset-", request.getHeader("Range"))
        assertEquals("\"v1\"", request.getHeader("If-Range"))
        assertContentEquals(image, destination.readBytes())
    }

    @Test
    fun incompleteRangeAndBrokenImageKeepThePreviousDestination() = runBlocking {
        val responses = listOf(
            MockResponse().setResponseCode(206).setHeader("Content-Range", "bytes 0-99/${image.size}")
                .setBody(Buffer().write(image.copyOfRange(0, 100))),
            MockResponse().setBody(Buffer().write(image.copyOf().apply { this[lastIndex] = 0 }))
        )
        for (response in responses) {
            destination.writeText("previous download")
            server.enqueue(response)
            assertTrue(download().isFailure)
            assertEquals("previous download", destination.readText())
            assertFalse(part.exists())
            assertFalse(metadata.exists())
        }
    }

    @Test
    fun cancellationClosesABlockedCallPromptly() = runBlocking {
        destination.writeText("previous download")
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val pending = async(Dispatchers.IO) { download() }
        assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
        val start = System.nanoTime()
        pending.cancelAndJoin()
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 3000)
        assertTrue(pending.isCancelled)
        assertEquals("previous download", destination.readText())
    }

    @Test
    fun separateGatewayInstancesSerializeTheSameDestination() = runBlocking {
        val entered = CountDownLatch(1)
        val released = CountDownLatch(1)
        val requests = AtomicInteger()
        val blockingClient = client.newBuilder().addInterceptor { chain ->
            if (requests.incrementAndGet() == 1) {
                entered.countDown()
                check(released.await(5, TimeUnit.SECONDS))
            }
            chain.proceed(chain.request())
        }.build()
        server.enqueue(fullResponse())
        server.enqueue(fullResponse())
        val first = async(Dispatchers.IO) {
            PixivDownloadClient { blockingClient }.downloadFile(url, destination.path, settings) { _, _ -> }
        }
        assertTrue(entered.await(3, TimeUnit.SECONDS))
        val secondStarted = CompletableDeferred<Unit>()
        val second = async(Dispatchers.IO) {
            secondStarted.complete(Unit)
            PixivDownloadClient { blockingClient }.downloadFile(url, destination.path, settings) { _, _ -> }
        }
        try {
            secondStarted.await()
            delay(100)
            assertEquals(1, requests.get())
        } finally {
            released.countDown()
        }
        assertTrue(first.await().isSuccess)
        assertTrue(second.await().isSuccess)
        assertContentEquals(image, destination.readBytes())
        assertFalse(part.exists())
    }

    @Test
    fun publicationFailureRetainsACompleteStageForOfflineRetry() = runBlocking {
        destination.mkdirs()
        File(destination, "keep").writeText("existing directory")
        server.enqueue(fullResponse())
        assertTrue(download().isFailure)
        assertTrue(destination.isDirectory)
        assertContentEquals(image, part.readBytes())
        File(destination, "keep").delete()
        destination.delete()
        val offline = PixivDownloadClient { error("Retry must reuse the complete stage") }
        assertTrue(offline.downloadFile(url, destination.path, settings) { _, _ -> }.isSuccess)
        assertContentEquals(image, destination.readBytes())
    }

    @Test
    fun genericDownloadCallersKeepSupportForShortAndEmptyPayloads() = runBlocking {
        for (body in listOf("zip", "")) {
            destination = File(folder.root, "archive.zip")
            server.enqueue(MockResponse().setBody(body))
            val result = gateway.downloadFile(server.url("/archive.zip").toString(), destination.path, settings) { _, _ -> }
            assertEquals(body.length.toLong(), result.getOrThrow())
            assertEquals(body, destination.readText())
        }
    }

    private suspend fun download() = gateway.downloadFile(url, destination.path, settings) { _, _ -> }

    private fun fullResponse() = MockResponse().setHeader("ETag", "\"v1\"").setBody(Buffer().write(image))

    private fun partialResponse(offset: Int) = MockResponse().setResponseCode(206)
        .setHeader("Content-Range", "bytes $offset-${image.lastIndex}/${image.size}")
        .setBody(Buffer().write(image.copyOfRange(offset, image.size)))
}
