package org.ptilo.core.contracts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class PrimeTagsTest {
    @Test
    fun testParsePrimeTagsJson() {
        val sample = """
            [
              {
                "tag": {"name": "とある科学の超電磁砲", "translated_name": "某科学的超电磁炮"},
                "file_path": "pixiv_prime/prime_tag_for_b816eb6e5c79c2bdc52f08f4f69707de5513b1305d98dbef57b066ae166e9e62.txt",
                "preview_square_urls": [
                  "https://i.pximg.net/c/540x540_10_webp/img-master/img/2018/12/24/00/33/48/72255099_p0_square1200.jpg"
                ]
              }
            ]
        """.trimIndent()

        val list = PrimeTagsParser.parse(sample)
        assertEquals(1, list.size)
        val first = list[0]
        assertEquals("とある科学の超電磁砲", first.tag.name)
        assertEquals("某科学的超电磁炮", first.tag.translated_name)
        assertEquals("某科学的超电磁炮", first.displayName)
        assertEquals("b816eb6e5c79c2bdc52f08f4f69707de5513b1305d98dbef57b066ae166e9e62", first.tagKey)
        assertEquals(1, first.previewSquareUrls.size)
    }
}
