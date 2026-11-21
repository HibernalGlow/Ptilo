package org.ptilo.core.application

import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageKeywordWriterTest {
    @Test
    fun writesEscapedKeywordsAndPreservesJpegData() = runBlocking {
        val image = Files.createTempFile("ptilo-keywords", ".jpg").toFile()
        try {
            val original = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte(), 0xd9.toByte())
            image.writeBytes(original)
            assertTrue(writeImageKeywords(image.path, listOf("猫 & dog", "<tag>")))
            val result = image.readBytes()
            val text = result.decodeToString()
            assertTrue(text.contains("猫 &amp; dog"))
            assertTrue(text.contains("&lt;tag&gt;"))
            assertArrayEquals(original.take(2).toByteArray(), result.take(2).toByteArray())
            assertArrayEquals(original.drop(2).toByteArray(), result.takeLast(2).toByteArray())
            assertFalse(writeImageKeywords(image.path, listOf("again")))
            assertArrayEquals(result, image.readBytes())
        } finally {
            image.delete()
        }
    }

    @Test
    fun skipsUnsupportedImagesAndExcessiveKeywords() = runBlocking {
        val image = Files.createTempFile("ptilo-keywords", ".png").toFile()
        try {
            val bytes = byteArrayOf(1, 2, 3)
            image.writeBytes(bytes)
            assertFalse(writeImageKeywords(image.path, listOf("tag")))
            assertArrayEquals(bytes, image.readBytes())
            assertTrue(buildKeywordSegment(listOf("x".repeat(65536))) == null)
            assertTrue(buildKeywordSegment(listOf(" ")) == null)
        } finally {
            image.delete()
        }
    }
}
