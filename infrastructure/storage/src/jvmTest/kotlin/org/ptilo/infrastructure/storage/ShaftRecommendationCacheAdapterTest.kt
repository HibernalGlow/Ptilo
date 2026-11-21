package org.ptilo.infrastructure.storage

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.RecommendationHistoryRepository
import java.nio.file.Files
import kotlin.test.*

class ShaftRecommendationCacheAdapterTest {
    private val directory = Files.createTempDirectory("ptilo-shaft-cache").toFile()
    private lateinit var repository: RecommendationHistoryRepository
    private lateinit var adapter: ShaftRecommendationCacheAdapter
    private val now = 1_800_000_000_000L
    private val key = "recmd-illust#42#ceui.pixiv.api.model.HomeIllustResponse"
    private val payload = """{"illusts":[
        {"id":9,"title":"First","user":{"id":17,"name":"Artist"},"width":800,"height":600,"page_count":2,
         "image_urls":{"medium":"https://i.pximg.net/9.jpg"},"illust_ai_type":2,"x_restrict":1,
         "tags":[{"name":"空","translated_name":"天空"}],"series":{"id":33,"title":"Series"}},
        {"id":7,"title":"Second"},{"id":9,"title":"Repeated"}],
        "ranking_illusts":[{"id":99,"title":"Ranking is not a recommendation"}],"next_url":"page-2"}""".trimIndent()

    @Before fun setup() {
        repository = JvmPtiloStorageProvider(directory).recommendationHistoryRepository
        adapter = ShaftRecommendationCacheAdapter(repository) { now }
    }
    @After fun cleanup() { directory.deleteRecursively() }

    @Test fun `current Shaft file format restores ordered cards and preserves known fields`() = runBlocking {
        val record = assertNotNull(adapter.decode(key, """{"v":1,"cursor":"page-2","savedAt":$now}""" + "\n" + payload))
        assertEquals(ShaftCacheImportResult.IMPORTED, adapter.import(record, 42))
        val batch = repository.listBatches(42).single()
        assertEquals(now, batch.createdAt)
        assertNull(batch.lastFetchedAt)
        assertEquals("shaft-first-page", batch.source)
        assertEquals("page-2", batch.nextCursor)
        val items = repository.listItems(42, batch.id)
        assertEquals(listOf(9L, 7L), items.map { it.artworkId })
        assertEquals(listOf(0, 1), items.map { it.position })
        assertEquals("Artist", items.first().snapshot.authorName)
        assertEquals("https://i.pximg.net/9.jpg", items.first().snapshot.previewUrl)
        assertEquals(listOf("天空"), items.first().snapshot.tags)
        assertEquals(listOf(WorkTagDto("空", "天空")), items.first().snapshot.tagDetails)
        assertEquals(33L, items.first().snapshot.seriesId)
        assertTrue(items.first().snapshot.isAi)
        assertTrue(items.first().snapshot.isR18)
        assertEquals("", items[1].snapshot.authorName)
    }

    @Test fun `former feed_cache_table row JSON can be read without fabricating account or timestamp`() = runBlocking {
        val row = buildJsonObject {
            put("cacheKey", key); put("schemaVersion", 1); put("payloadJson", payload)
            put("nextCursor", JsonNull); put("savedAt", now)
        }
        val record = assertNotNull(adapter.decode("exported-row.json", Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), row)))
        assertEquals(ShaftCacheImportResult.IMPORTED, adapter.import(record, 42))
        assertNull(repository.listBatches(42).single().nextCursor)
        assertEquals(now, repository.listBatches(42).single().createdAt)
    }

    @Test fun `Unicode escaped row exports accept the same bounded payload as current files`() = runBlocking {
        val title = "空".repeat(200_000)
        val largePayload = """{"illusts":[{"id":9,"title":"$title"}]}"""
        val current = assertNotNull(adapter.decode(key, """{"v":1,"savedAt":$now}""" + "\n" + largePayload))
        val row = buildJsonObject {
            put("cacheKey", key); put("schemaVersion", 1); put("payloadJson", largePayload); put("savedAt", now)
        }.toString().replace("空", "\\u7a7a")
        assertTrue(row.length > 1_100_000)
        val exported = assertNotNull(adapter.decode("row.json", row))
        assertEquals(current, exported)
        assertEquals(ShaftCacheImportResult.IMPORTED, adapter.import(exported, 42))
        assertEquals(title, repository.listItems(42, repository.listBatches(42).single().id).single().snapshot.title)
        assertEquals(ShaftCacheImportResult.IGNORED, adapter.import(exported.copy(payloadJson = " ".repeat(1_000_001)), 42))
        assertNull(adapter.decode("row.json", " ".repeat(6_100_001)))
    }

    @Test fun `same cache is imported once including after restart and deletion`() = runBlocking {
        val record = record()
        assertEquals(ShaftCacheImportResult.IMPORTED, adapter.import(record, 42))
        assertEquals(ShaftCacheImportResult.ALREADY_IMPORTED, adapter.import(record, 42))
        PtiloDatabase.initialize(directory)
        val restarted = ShaftRecommendationCacheAdapter(JvmPtiloStorageProvider(directory).recommendationHistoryRepository) { now }
        assertEquals(ShaftCacheImportResult.ALREADY_IMPORTED, restarted.import(record, 42))
        repository.clear(42)
        assertEquals(ShaftCacheImportResult.ALREADY_IMPORTED, restarted.import(record, 42))
        assertTrue(repository.listBatches(42).isEmpty())
    }

    @Test fun `new snapshot in same slot creates a different batch`() = runBlocking {
        adapter.import(record(savedAt = now - 1000), 42)
        adapter.import(record(), 42)
        assertEquals(2, repository.listBatches(42).size)
    }

    @Test fun `bad expired foreign-account unsupported future or malformed caches are ignored`() = runBlocking {
        assertNull(adapter.decode(key, "broken"))
        assertNull(adapter.decode(key, "{\"v\":1}"))
        assertNull(adapter.decode(key, ""))
        val rejected = listOf(
            record(savedAt = now - ShaftRecommendationCacheAdapter.MAX_AGE - 1), record(savedAt = now + 1),
            record().copy(schemaVersion = 2), record().copy(payloadJson = "broken"),
            record().copy(cacheKey = key.replace("#42#", "#43#")),
            record().copy(cacheKey = "recmd-illust"), record().copy(cacheKey = key.replace("HomeIllustResponse", "WrongResponse")),
            record().copy(payloadJson = "{\"illusts\":[]}"), record().copy(payloadJson = "{\"illusts\":[{\"title\":\"missing id\"}]}")
        )
        rejected.forEach { assertEquals(ShaftCacheImportResult.IGNORED, adapter.import(it, 42)) }
        assertTrue(repository.listBatches(42).isEmpty())
        // Positive control: the same adapter/repository must actually accept a valid record.
        assertEquals(ShaftCacheImportResult.IMPORTED, adapter.import(record(), 42))
    }

    @Test fun `manga slot imports into a separate recommendation type`() = runBlocking {
        adapter.import(record(), 42)
        adapter.import(record().copy(cacheKey = key.replace("recmd-illust", "recmd-manga")), 42)
        assertEquals(setOf("illust", "manga"), repository.listBatches(42).map { it.recommendationType }.toSet())
    }

    private fun record(savedAt: Long = now) = ShaftRecommendationCacheRecord(key, 1, payload, "page-2", savedAt)
}
