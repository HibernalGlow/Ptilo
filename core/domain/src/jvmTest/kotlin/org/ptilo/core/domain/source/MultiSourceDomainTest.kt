package org.ptilo.core.domain.source

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork

class MultiSourceDomainTest {

    @Test
    fun mediaKeyParsesLegacyNumericIdAsPixiv() {
        val legacy = MediaKey.parse("12345678")
        assertEquals(MediaKey(SourceIds.PIXIV, "12345678"), legacy)
        assertTrue(legacy!!.isPixiv)
        assertEquals(12345678L, legacy.pixivIdOrNull())

        val booru = MediaKey.parse("booru.safebooru_donmai:998877")
        assertEquals(MediaKey(SourceIds.BOORU_SAFEBOORU_DONMAI, "998877"), booru)
        assertFalse(booru!!.isPixiv)
        assertNull(booru.pixivIdOrNull())
        assertEquals("booru.safebooru_donmai:998877", booru.toCanonicalString())
    }

    @Test
    fun pixivSourceLinkParserExtractsIllustIdFromCommonFormats() {
        val pixivHost = "pixiv.net"
        val imgHost = "i.pximg.net"
        assertEquals(11223344L, PixivSourceLinkParser.extractIllustId("https://www.$pixivHost/artworks/11223344"))
        assertEquals(11223344L, PixivSourceLinkParser.extractIllustId("https://www.$pixivHost/en/artworks/11223344"))
        assertEquals(556677L, PixivSourceLinkParser.extractIllustId("https://www.$pixivHost/member_illust.php?mode=medium&illust_id=556677"))
        assertEquals(889900L, PixivSourceLinkParser.extractIllustId("https://$imgHost/img-original/img/2026/01/01/00/00/00/889900_p0.png"))
        assertNull(PixivSourceLinkParser.extractIllustId("https://example.com/post/123"))
    }

    @Test
    fun pixivIllustDtoMapsCleanlyToUnifiedArtwork() {
        val dto = IllustSummaryDto(
            id = 42001L,
            title = "Ptilopsis",
            authorId = 77L,
            authorName = "ArtistA",
            width = 1200,
            height = 1600,
            pageCount = 2,
            totalBookmarks = 500,
            totalViews = 3000,
            isBookmarked = true,
            isAi = false,
            isR18 = false,
            tags = listOf("arknights", "ptilopsis"),
            previewUrl = "https://example.test/c/600x600/42001_p0.jpg",
            pageUrls = listOf("https://example.test/img-original/42001_p0.png")
        )
        val unified = dto.toUnifiedArtwork()
        assertEquals(MediaKey.pixiv(42001L), unified.key)
        assertEquals(42001L, unified.extractPixivIllustId())
        assertEquals(ContentRating.GENERAL, unified.rating)
        assertEquals("Ptilopsis", unified.displayTitle())
        assertEquals("https://example.test/img-original/42001_p0.png", unified.originalUrl())
    }

    @Test
    fun booruFilterEvaluatorHandlesBlacklistAndRatings() {
        val safeWork = UnifiedArtwork(
            key = MediaKey(SourceIds.BOORU_SAFEBOORU_DONMAI, "1"),
            tags = listOf(
                NormalizedTag("ptilopsis", category = TagCategory.CHARACTER),
                NormalizedTag("scenery", category = TagCategory.GENERAL)
            ),
            rating = ContentRating.GENERAL
        )
        val blockedWork = UnifiedArtwork(
            key = MediaKey(SourceIds.BOORU_SAFEBOORU_DONMAI, "2"),
            tags = listOf(
                NormalizedTag("scenery"),
                NormalizedTag("comic"),
                NormalizedTag("monochrome")
            ),
            rating = ContentRating.SENSITIVE
        )
        val higherRatingWork = UnifiedArtwork(
            key = MediaKey(SourceIds.BOORU_SAFEBOORU_DONMAI, "3"),
            tags = listOf(NormalizedTag("scenery")),
            rating = ContentRating.QUESTIONABLE
        )

        val rules = listOf("comic monochrome", "rating:q")
        assertFalse(BooruFilterEvaluator.matchesBlacklist(safeWork, rules))
        assertTrue(BooruFilterEvaluator.matchesBlacklist(blockedWork, rules))
        assertTrue(BooruFilterEvaluator.matchesBlacklist(higherRatingWork, rules))

        val filtered = BooruFilterEvaluator.filterArtworks(
            items = listOf(safeWork, blockedWork, higherRatingWork),
            maxRating = ContentRating.SENSITIVE,
            blacklistRules = listOf("comic monochrome")
        )
        assertEquals(listOf(safeWork), filtered)
    }

    @Test
    fun strictRateLimitedEngineEnforcesAtLeastOneSecondInterval() {
        val site = BooruSiteConfig(
            id = "booru.strict_rate_site",
            displayName = "Strict Rate Site",
            engineType = BooruEngineType.E621,
            baseUrl = "https://example.test/",
            minRequestIntervalMs = 100L
        )
        assertEquals(1000L, site.effectiveMinRequestIntervalMs())
        assertEquals("https://example.test", site.normalizedBaseUrl())
    }
}
