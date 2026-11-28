package org.ptilo.core.domain.source

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.ptilo.core.contracts.ArtworkAuthorRef
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork

class LocalDiscoveryAndSubscriptionTest {

    @Test
    fun feedbackUpdatesWeightsAndSuppressesNotInterestedArtworks() {
        val liked = work("1", tags = listOf("blue_eyes", "long_hair"), artist = "artist_alpha")
        val disliked = work("2", tags = listOf("mecha"), artist = "artist_beta")

        var profile = LocalInterestProfile()
        profile = LocalDiscoveryRanker.recordFeedback(profile, liked, InterestFeedbackAction.KEEP_OR_FAVORITE)
        profile = LocalDiscoveryRanker.recordFeedback(profile, disliked, InterestFeedbackAction.NOT_INTERESTED)

        assertTrue((profile.tagWeights["blue_eyes"] ?: 0f) > 0f)
        assertTrue((profile.artistWeights["artist_alpha"] ?: 0f) > 0f)
        assertTrue((profile.tagWeights["mecha"] ?: 0f) < 0f)
        assertTrue(disliked.key.toCanonicalString() in profile.dismissedArtworkKeys)

        val candidates = listOf(
            work("3", tags = listOf("blue_eyes"), artist = "artist_alpha", score = 20),
            disliked,
            work("4", tags = listOf("mecha"), artist = "artist_beta", score = 500)
        )
        val ranked = LocalDiscoveryRanker.rankForYou(candidates, profile)
        assertEquals(2, ranked.size)
        assertEquals("3", ranked.first().artwork.key.nativeId)
        assertFalse(ranked.any { it.artwork.key == disliked.key })
        assertTrue(ranked.first().reasons.isNotEmpty())
    }

    @Test
    fun diversityControlPreventsSingleArtistFloodingTopResults() {
        val profile = LocalInterestProfile(
            tagWeights = mapOf("blue_eyes" to 4f),
            artistWeights = mapOf("artist_a" to 3f, "artist_b" to 2.5f)
        )
        val candidates = listOf(
            work("a1", listOf("blue_eyes"), artist = "artist_a", score = 100),
            work("a2", listOf("blue_eyes"), artist = "artist_a", score = 95),
            work("a3", listOf("blue_eyes"), artist = "artist_a", score = 90),
            work("b1", listOf("blue_eyes"), artist = "artist_b", score = 85)
        )
        val ranked = LocalDiscoveryRanker.rankForYou(
            candidates = candidates,
            profile = profile,
            diversityPenaltyPerRepeat = 4.0f
        )
        assertEquals("a1", ranked[0].artwork.key.nativeId)
        // 第二位应切换至 artist_b，而非继续堆叠 artist_a
        assertEquals("b1", ranked[1].artwork.key.nativeId)
    }

    @Test
    fun subscriptionAdaptiveCadenceAndQualityFeedbackBehaveAsExpected() {
        val highActivityInterval = SubscriptionPolicyEngine.computeNextIntervalMinutes(
            mode = SubscriptionCadenceMode.ADAPTIVE,
            newCount = 12,
            previousIntervalMinutes = 360,
            failed = false
        )
        assertEquals(60, highActivityInterval)

        val quietInterval = SubscriptionPolicyEngine.computeNextIntervalMinutes(
            mode = SubscriptionCadenceMode.ADAPTIVE,
            newCount = 0,
            previousIntervalMinutes = 360,
            failed = false
        )
        assertEquals(540, quietInterval)

        val noisySub = MultiSourceSubscription(
            id = "s1",
            name = "高频噪音标签",
            query = "1girl",
            totalDiscoveredCount = 200,
            totalKeptCount = 3
        )
        val advice = SubscriptionPolicyEngine.evaluateQualityAdvice(noisySub)
        assertNotNull(advice)
        assertTrue(advice.message.contains("200"))

        val healthySub = noisySub.copy(totalKeptCount = 40)
        assertNull(SubscriptionPolicyEngine.evaluateQualityAdvice(healthySub))
    }

    private fun work(
        id: String,
        tags: List<String>,
        artist: String,
        score: Int = 50
    ): UnifiedArtwork = UnifiedArtwork(
        key = MediaKey(SourceIds.BOORU_DANBOORU, id),
        title = "work-$id",
        authors = listOf(ArtworkAuthorRef(id = artist, name = artist)),
        tags = tags.map { NormalizedTag(it, category = TagCategory.GENERAL) },
        rating = ContentRating.GENERAL,
        score = score
    )
}
