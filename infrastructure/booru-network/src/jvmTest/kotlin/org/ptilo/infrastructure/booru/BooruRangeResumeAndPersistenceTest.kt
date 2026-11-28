package org.ptilo.infrastructure.booru

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.source.BooruDownloadTaskRepository
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruPersistedDownloadTask
import org.ptilo.core.domain.source.BooruSiteConfig

class BooruRangeResumeAndPersistenceTest {

    private class InMemoryDownloadRepo : BooruDownloadTaskRepository {
        val map = LinkedHashMap<MediaKey, BooruPersistedDownloadTask>()
        override fun upsert(task: BooruPersistedDownloadTask) { map[task.key] = task }
        override fun listAll(limit: Int): List<BooruPersistedDownloadTask> = map.values.toList()
        override fun delete(key: MediaKey): Boolean = map.remove(key) != null
        override fun clearCompleted(): Int {
            val before = map.size
            map.entries.removeIf { it.value.state == DownloadTaskState.COMPLETED }
            return before - map.size
        }
    }

    @Test
    fun resumesPartialFileWithHttpRange206AndPersistsAcrossRestart(): Unit = runBlocking {
        val server = MockWebServer()
        server.start()
        val tempDir = Files.createTempDirectory("ptilo_range_test").toFile()
        try {
            val repo = InMemoryDownloadRepo()
            val key = MediaKey(SourceIds.BOORU_SAFEBOORU_DONMAI, "777")
            val destDir = File(tempDir, "booru.safebooru_donmai").apply { mkdirs() }
            val destFile = File(destDir, "777.png")
            val partFile = File(destDir, "777.png.part")
            partFile.writeText("HELLO_")

            // Simulate a task left RUNNING before app crash/restart -> must hydrate as PAUSED
            repo.upsert(
                BooruPersistedDownloadTask(
                    key = key,
                    sourceDisplayName = "Safebooru",
                    title = "Resume Test",
                    mediaUrl = server.url("/777.png").toString(),
                    destFilePath = destFile.absolutePath,
                    state = DownloadTaskState.RUNNING,
                    downloadedBytes = 6L,
                    totalBytes = 11L
                )
            )
            server.enqueue(
                MockResponse()
                    .setResponseCode(206)
                    .setHeader("Content-Range", "bytes 6-10/11")
                    .setBody("WORLD")
            )

            val manager = BooruDownloadManager(
                rootDir = tempDir,
                clientFactory = { OkHttpClient() },
                persistence = repo
            )
            assertEquals(DownloadTaskState.PAUSED, manager.tasks.value.single().state)

            val site = BooruSiteConfig(
                id = SourceIds.BOORU_SAFEBOORU_DONMAI,
                displayName = "Safebooru",
                engineType = BooruEngineType.DANBOORU_V2,
                baseUrl = server.url("/").toString(),
                cookieHeader = "cf_clearance=demo_cookie"
            )
            assertTrue(manager.resume(key, siteOverride = site))

            repeat(40) {
                if (manager.tasks.value.firstOrNull()?.state == DownloadTaskState.COMPLETED) return@repeat
                delay(50)
            }
            val req = server.takeRequest()
            assertEquals("bytes=6-", req.getHeader("Range"))
            assertEquals("cf_clearance=demo_cookie", req.getHeader("Cookie"))
            assertEquals(DownloadTaskState.COMPLETED, manager.tasks.value.single().state)
            assertEquals("HELLO_WORLD", destFile.readText())
            assertEquals(DownloadTaskState.COMPLETED, repo.map[key]?.state)
        } finally {
            tempDir.deleteRecursively()
            server.shutdown()
        }
    }
}
