package org.ptilo.infrastructure.storage

import org.ptilo.core.domain.FeedMediaFilter.ALL
import org.ptilo.core.domain.FeedMediaFilter.NOVELS
import org.ptilo.core.domain.FeedMediaFilter.PICTURES
import org.ptilo.core.domain.FeedMediaSurface.FOLLOWING
import org.ptilo.core.domain.FeedMediaSurface.LIBRARY
import org.ptilo.core.domain.FeedMediaSurface.RANKING
import org.ptilo.core.domain.FeedMediaSurface.RECOMMENDATIONS
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedMediaFilterRepositoryTest {
    @Test
    fun restoresIndependentFiltersFromDesktopDatabase() {
        val directory = Files.createTempDirectory("ptilo-media-filters").toFile()
        try {
            val repo = JvmPtiloStorageProvider(directory).feedMediaFilterRepository
            assertEquals(ALL, repo.load(FOLLOWING))
            assertEquals(PICTURES, repo.load(RANKING))
            repo.save(FOLLOWING, NOVELS)
            repo.save(RECOMMENDATIONS, PICTURES)
            repo.save(RANKING, NOVELS)
            repo.save(RANKING, ALL)

            val reopened = JvmPtiloStorageProvider(directory).feedMediaFilterRepository
            assertEquals(NOVELS, reopened.load(FOLLOWING))
            assertEquals(PICTURES, reopened.load(RECOMMENDATIONS))
            assertEquals(ALL, reopened.load(LIBRARY))
            assertEquals(NOVELS, reopened.load(RANKING))
            reopened.save(FOLLOWING, ALL)
            assertEquals(ALL, repo.load(FOLLOWING))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun unknownStoredValuesUseThePageDefault() {
        val repo = StoredFeedMediaFilters({ "future_filter" }, { _, _ -> })
        assertEquals(ALL, repo.load(FOLLOWING))
        assertEquals(PICTURES, repo.load(RANKING))
    }
}
