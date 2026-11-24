package org.ptilo.infrastructure.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PixivUgoiraMetadataLoaderTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun testAppApiMetadataParsing() = runBlocking {
        val appApiResponse = """
            {
                "ugoira_metadata": {
                    "zip_urls": {
                        "medium": "https://i.pximg.net/img-zip-ugoira600x600/sample.zip"
                    },
                    "frames": [
                        { "file": "000000.jpg", "delay": 120 },
                        { "file": "000001.jpg", "delay": 80 }
                    ]
                }
            }
        """.trimIndent()

        val meta = PixivUgoiraMetadataLoader.fetch(
            settings = PtiloSettings(),
            illustId = 123456L,
            getAppJson = { json.parseToJsonElement(appApiResponse).jsonObject }
        )

        assertEquals("https://i.pximg.net/img-zip-ugoira600x600/sample.zip", meta.zipUrl)
        assertEquals(2, meta.frames.size)
        assertEquals("000000.jpg", meta.frames[0].file)
        assertEquals(120, meta.frames[0].delay)
        assertEquals("000001.jpg", meta.frames[1].file)
        assertEquals(80, meta.frames[1].delay)
    }

    @Test
    fun testAppApiOriginalZipFallback() = runBlocking {
        val appApiResponse = """
            {
                "ugoira_metadata": {
                    "zip_urls": {
                        "original": "https://i.pximg.net/img-zip-ugoira1920x1080/sample.zip"
                    },
                    "frames": [
                        { "file": "000000.jpg", "delay": 60 }
                    ]
                }
            }
        """.trimIndent()

        val meta = PixivUgoiraMetadataLoader.fetch(
            settings = PtiloSettings(),
            illustId = 654321L,
            getAppJson = { json.parseToJsonElement(appApiResponse).jsonObject }
        )

        assertEquals("https://i.pximg.net/img-zip-ugoira1920x1080/sample.zip", meta.zipUrl)
        assertEquals(1, meta.frames.size)
        assertEquals(60, meta.frames[0].delay)
    }
}
