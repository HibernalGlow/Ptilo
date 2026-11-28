package org.ptilo.core.domain.source

import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.currentTimeMillis
import kotlin.math.ln

/**
 * 本地兴趣发现排序引擎（纯 Kotlin 领域层，零 ML 依赖，100% 可解释）：
 * - 核心公式：`Score(p) = Σ_{t ∈ Tags(p)} W(t) + W_artist(p) + R(p) - DiversityPenalty(p)`；
 * - 支持正向反馈（收藏/留存/下载/详情浏览）与负向反馈（Not Interested / 快速划过）；
 * - 内置角色与画师多样性惩罚，防止推荐流被单一角色/画师刷屏；
 * - 为每张作品生成透明的人类可读推荐理由列表。
 */
object LocalDiscoveryRanker {
    private const val MIN_WEIGHT = -20f
    private const val MAX_WEIGHT = 40f
    private const val MAX_TRACKED_TAGS = 300
    private const val MAX_TRACKED_ARTISTS = 150
    private const val MAX_DISMISSED_KEYS = 500

    fun recordFeedback(
        profile: LocalInterestProfile,
        artwork: UnifiedArtwork,
        action: InterestFeedbackAction,
        nowMillis: Long = currentTimeMillis()
    ): LocalInterestProfile {
        val nextTags = profile.tagWeights.toMutableMap()
        val relevantTags = artwork.tags
            .map { it.name.trim().lowercase() }
            .filter { it.isNotEmpty() && !it.startsWith("rating:") }
            .distinct()
            .take(15)

        for (tag in relevantTags) {
            val updated = ((nextTags[tag] ?: 0f) + action.tagWeightDelta).coerceIn(MIN_WEIGHT, MAX_WEIGHT)
            if (updated == 0f) nextTags.remove(tag) else nextTags[tag] = updated
        }

        val nextArtists = profile.artistWeights.toMutableMap()
        if (action.artistWeightDelta != 0f) {
            val artistNames = extractArtistKeys(artwork)
            for (artist in artistNames) {
                val updated = ((nextArtists[artist] ?: 0f) + action.artistWeightDelta).coerceIn(MIN_WEIGHT, MAX_WEIGHT)
                if (updated == 0f) nextArtists.remove(artist) else nextArtists[artist] = updated
            }
        }

        val nextDismissed = if (action == InterestFeedbackAction.NOT_INTERESTED) {
            (listOf(artwork.key.toCanonicalString()) + profile.dismissedArtworkKeys).distinct().take(MAX_DISMISSED_KEYS)
        } else {
            profile.dismissedArtworkKeys
        }

        return LocalInterestProfile(
            tagWeights = pruneWeights(nextTags, MAX_TRACKED_TAGS),
            artistWeights = pruneWeights(nextArtists, MAX_TRACKED_ARTISTS),
            dismissedArtworkKeys = nextDismissed,
            updatedAt = nowMillis
        )
    }

    /**
     * 按本地兴趣画像对候选作品评分、施加多样性控制并输出可解释推荐理由。
     */
    fun rankForYou(
        candidates: List<UnifiedArtwork>,
        profile: LocalInterestProfile,
        favoriteTags: List<String> = emptyList(),
        subscriptionMatchedKeys: Map<String, String> = emptyMap(),
        diversityPenaltyPerRepeat: Float = 2.5f,
        customTranslations: Map<String, String> = emptyMap()
    ): List<DiscoveryRecommendationItem> {
        val dismissedSet = profile.dismissedArtworkKeys.toSet()
        val favSet = favoriteTags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

        val scored = candidates
            .distinctBy { it.key.toCanonicalString() }
            .filterNot { it.key.toCanonicalString() in dismissedSet }
            .map { work ->
                scoreSingleArtwork(
                    work = work,
                    profile = profile,
                    favSet = favSet,
                    subscriptionName = subscriptionMatchedKeys[work.key.toCanonicalString()],
                    customTranslations = customTranslations
                )
            }
            .sortedByDescending { it.score }

        if (diversityPenaltyPerRepeat <= 0f || scored.size <= 2) {
            return scored
        }

        // 贪心多样性重排：同一画师或同一主角色连续出现时递减惩罚，保持列表丰富度
        val remaining = scored.toMutableList()
        val ordered = ArrayList<DiscoveryRecommendationItem>(scored.size)
        val artistCounts = HashMap<String, Int>()
        val characterCounts = HashMap<String, Int>()

        while (remaining.isNotEmpty()) {
            var bestIdx = 0
            var bestAdjusted = Float.NEGATIVE_INFINITY

            for (i in remaining.indices) {
                val cand = remaining[i]
                val primaryArtist = extractArtistKeys(cand.artwork).firstOrNull()
                val primaryChar = cand.artwork.tags
                    .firstOrNull { it.category == TagCategory.CHARACTER }
                    ?.name?.lowercase()
                val repeatCount = (primaryArtist?.let { artistCounts[it] ?: 0 } ?: 0) +
                    (primaryChar?.let { characterCounts[it] ?: 0 } ?: 0)
                val adjusted = cand.score - repeatCount * diversityPenaltyPerRepeat
                if (adjusted > bestAdjusted) {
                    bestAdjusted = adjusted
                    bestIdx = i
                }
            }

            val chosen = remaining.removeAt(bestIdx)
            ordered.add(chosen.copy(score = bestAdjusted))
            extractArtistKeys(chosen.artwork).firstOrNull()?.let {
                artistCounts[it] = (artistCounts[it] ?: 0) + 1
            }
            chosen.artwork.tags.firstOrNull { it.category == TagCategory.CHARACTER }
                ?.name?.lowercase()?.let {
                    characterCounts[it] = (characterCounts[it] ?: 0) + 1
                }
        }
        return ordered
    }

    /**
     * 找出用户高权重标签的相邻/共现但自身权重较低的「待探索标签」。
     */
    fun suggestUnderexploredTags(
        profile: LocalInterestProfile,
        tagWorkspace: TagWorkspaceSettings,
        limit: Int = 8
    ): List<String> {
        val topInterests = profile.tagWeights.entries
            .filter { it.value >= 1.5f }
            .sortedByDescending { it.value }
            .map { it.key }
            .ifEmpty { tagWorkspace.favoriteTags.map { it.trim().lowercase() } }
            .take(10)

        if (topInterests.isEmpty()) {
            return listOf("scenery", "starry_sky", "cyberpunk", "fantasy", "school_uniform").take(limit)
        }

        val relations = TagWorkspaceEngine.allRelations(tagWorkspace)
        val candidates = LinkedHashSet<String>()
        for (seed in topInterests) {
            relations.forEach { rel ->
                if (rel.sourceTag.equals(seed, ignoreCase = true)) candidates.add(rel.targetTag.lowercase())
                if (rel.targetTag.equals(seed, ignoreCase = true)) candidates.add(rel.sourceTag.lowercase())
            }
        }
        // 移除用户已经高频浏览或明确负反馈的标签
        val filtered = candidates.filter { cand ->
            val w = profile.tagWeights[cand] ?: 0f
            cand !in topInterests && w >= 0f && w < 2.0f
        }
        return if (filtered.isNotEmpty()) {
            filtered.take(limit)
        } else {
            TagCrossSourceMapper.knownBooruVocabulary()
                .filter { it !in topInterests && (profile.tagWeights[it] ?: 0f) == 0f }
                .take(limit)
        }
    }

    /**
     * 从本地兴趣画像与常用标签中提取最适合发起 For You 候选召回的种子标签。
     */
    fun topSeedTags(
        profile: LocalInterestProfile,
        favoriteTags: List<String>,
        limit: Int = 4
    ): List<String> {
        val fromProfile = profile.tagWeights.entries
            .filter { it.value > 0.5f }
            .sortedByDescending { it.value }
            .map { it.key }
        return (fromProfile + favoriteTags.map { it.trim() }.filter { it.isNotEmpty() })
            .distinct()
            .take(limit)
    }

    private fun scoreSingleArtwork(
        work: UnifiedArtwork,
        profile: LocalInterestProfile,
        favSet: Set<String>,
        subscriptionName: String?,
        customTranslations: Map<String, String>
    ): DiscoveryRecommendationItem {
        var score = 0f
        val reasons = mutableListOf<String>()
        val matchedPositiveTags = mutableListOf<Pair<String, Float>>()

        if (!subscriptionName.isNullOrBlank()) {
            score += 6.0f
            reasons.add("来自关注订阅「$subscriptionName」的新作")
        }

        val artistKeys = extractArtistKeys(work)
        val bestArtist = artistKeys
            .mapNotNull { key -> profile.artistWeights[key]?.let { key to it } }
            .maxByOrNull { it.second }
        if (bestArtist != null) {
            score += bestArtist.second
            if (bestArtist.second >= 2.0f) {
                reasons.add("因为你常收藏画师「${bestArtist.first}」")
            }
        }

        val seenTags = HashSet<String>()
        for (tag in work.tags) {
            val key = tag.name.trim().lowercase()
            if (key.isEmpty() || !seenTags.add(key)) continue
            val weight = profile.tagWeights[key] ?: 0f
            if (weight != 0f) {
                score += weight
                if (weight > 0f) matchedPositiveTags.add(key to weight)
            }
            if (key in favSet) {
                score += 2.0f
                if (matchedPositiveTags.none { it.first == key }) {
                    matchedPositiveTags.add(key to 2.0f)
                }
            }
        }

        val topTags = matchedPositiveTags.sortedByDescending { it.second }.take(2).map { it.first }
        if (topTags.isNotEmpty()) {
            val displayTags = topTags.joinToString(" / ") { t ->
                BooruTagTranslator.translate(t, customTranslations) ?: t
            }
            reasons.add("匹配你的偏好标签：$displayTags")
        }

        // 质量修正项 R(p)：基于站内热度对数平滑加分，避免大站点绝对分值碾压小站点
        val qualityBonus = if (work.score > 0) (ln(work.score.toDouble() + 1.0) * 0.65).toFloat() else 0f
        score += qualityBonus
        if (reasons.isEmpty()) {
            if (work.score >= 100) {
                reasons.add("高热度精选作品（★ ${work.score}）")
            } else {
                reasons.add("跨图源新鲜发现")
            }
        }

        return DiscoveryRecommendationItem(
            artwork = work,
            score = score,
            reasons = reasons.distinct().take(2),
            matchedTags = topTags
        )
    }

    private fun extractArtistKeys(work: UnifiedArtwork): List<String> = buildList {
        work.authors.map { it.name.trim().lowercase() }.filter { it.isNotEmpty() }.forEach { add(it) }
        work.tags.filter { it.category == TagCategory.ARTIST }
            .map { it.name.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .forEach { add(it) }
    }.distinct()

    private fun pruneWeights(map: Map<String, Float>, limit: Int): Map<String, Float> {
        if (map.size <= limit) return map
        return map.entries
            .sortedByDescending { kotlin.math.abs(it.value) }
            .take(limit)
            .associate { it.key to it.value }
    }
}
