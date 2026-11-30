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

    @Test
    fun danbooruCapabilitiesReflectAnonymousVsAuthenticatedRuntimeState() {
        val anonSite = BooruSiteConfig(
            id = "booru.danbooru_test",
            displayName = "Danbooru Test",
            engineType = BooruEngineType.DANBOORU_V2,
            baseUrl = "https://example.test"
        )
        val authSite = anonSite.copy(username = "tester", cookieHeader = "session=1")

        val anonCaps = org.ptilo.core.domain.workspace.ProviderCapabilityRegistry.forBooruSite(anonSite)
        val authCaps = org.ptilo.core.domain.workspace.ProviderCapabilityRegistry.forBooruSite(authSite)

        assertEquals(2, anonCaps.search.maxTags)
        assertEquals(org.ptilo.core.domain.workspace.RuntimeCapabilityState.ANONYMOUS, anonCaps.runtimeState)
        assertTrue(!anonCaps.search.limitReason.isNullOrBlank())
        assertNull(authCaps.search.maxTags)
        assertEquals(org.ptilo.core.domain.workspace.RuntimeCapabilityState.AUTHENTICATED, authCaps.runtimeState)
        assertTrue(authCaps.search.supportsSavedSearch)
    }

    @Test
    fun queryExpressionPlannerCapsDanbooruAnonymousTagsToLocalPredicate() {
        val anonDanbooru = org.ptilo.core.domain.workspace.ProviderCapabilityRegistry.forBooruSite(
            BooruSiteConfig(
                id = "booru.danbooru_test",
                displayName = "Danbooru Test",
                engineType = BooruEngineType.DANBOORU_V2,
                baseUrl = "https://example.test"
            )
        )

        val plan = SearchExecutionPlanner.plan("blue_archive aris 1girl -ai_generated", anonDanbooru)

        assertEquals("blue_archive aris", plan.remoteQuery)
        assertEquals(2, plan.truncatedTagCount)
        assertTrue(plan.appliedLocalFilter)
        assertTrue(plan.warnings.any { it.contains("1girl") && it.contains("-ai_generated") })

        val matching = UnifiedArtwork(
            key = MediaKey("booru.danbooru_test", "1"),
            tags = listOf(NormalizedTag("blue_archive"), NormalizedTag("aris"), NormalizedTag("1girl")),
            rating = ContentRating.GENERAL
        )
        val missingThirdTag = UnifiedArtwork(
            key = MediaKey("booru.danbooru_test", "2"),
            tags = listOf(NormalizedTag("blue_archive"), NormalizedTag("aris")),
            rating = ContentRating.GENERAL
        )
        val excludedAi = UnifiedArtwork(
            key = MediaKey("booru.danbooru_test", "3"),
            tags = listOf(
                NormalizedTag("blue_archive"),
                NormalizedTag("aris"),
                NormalizedTag("1girl"),
                NormalizedTag("ai_generated")
            ),
            rating = ContentRating.GENERAL
        )

        val predicate = plan.localPredicate!!
        assertTrue(predicate(matching))
        assertFalse(predicate(missingThirdTag))
        assertFalse(predicate(excludedAi))
    }
}
