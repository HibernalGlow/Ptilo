package org.ptilo.core.domain

import org.junit.Assert.*
import org.junit.Test

class DomainModelsTest {

    @Test
    fun testImageHostModeOrdinalsMatchShaft() {
        assertEquals(ImageHostMode.PIXIV, ImageHostMode.fromOrdinal(0))
        assertEquals(ImageHostMode.PIXIV_CAT, ImageHostMode.fromOrdinal(1))
        assertEquals(ImageHostMode.PIXIV_RE, ImageHostMode.fromOrdinal(2))
        assertEquals(ImageHostMode.PIXIV_NL, ImageHostMode.fromOrdinal(3))
        assertEquals(ImageHostMode.CUSTOM, ImageHostMode.fromOrdinal(4))
        assertEquals(ImageHostMode.PIXIV, ImageHostMode.fromOrdinal(999))
    }

    @Test
    fun testIllustFlags() {
        val aiR18 = PixivIllust(id = 1L, xRestrict = 1, illustAiType = 2)
        assertTrue(aiR18.isAi)
        assertTrue(aiR18.isR18)

        val safeHuman = PixivIllust(id = 2L, xRestrict = 0, illustAiType = 1)
        assertFalse(safeHuman.isAi)
        assertFalse(safeHuman.isR18)
    }

    @Test
    fun testSixSortModesExist() {
        assertEquals(6, SearchSortType.entries.size)
    }
}
