package org.ptilo.core.domain.source

import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.currentTimeMillis
import kotlin.math.min

/**
 * 跨图源标签映射器：
 * - 保留原始标签语义，不强制合并不同图源的标签定义；
 * - 支持 Booru 英文下划线标签 <-> Pixiv 日文/中文标签映射，并自动识别不支持的高级语法以安全降级。
 */
object TagCrossSourceMapper {
    private val booruToPixivJa: Map<String, String> = mapOf(
        "blue_eyes" to "青い目",
        "red_eyes" to "赤い目",
        "golden_eyes" to "金瞳",
        "long_hair" to "ロングヘア",
        "short_hair" to "ショートヘア",
        "silver_hair" to "銀髪",
        "white_hair" to "白髪",
        "black_hair" to "黒髪",
        "blonde_hair" to "金髪",
        "school_uniform" to "制服",
        "dress" to "ドレス",
        "glasses" to "眼鏡",
        "wings" to "翼",
        "scenery" to "風景",
        "landscape" to "風景",
        "sky" to "空",
        "sunset" to "夕焼け",
        "night" to "夜",
        "starry_sky" to "星空",
        "cityscape" to "街並み",
        "ocean" to "海",
        "forest" to "森",
        "snow" to "雪",
        "rain" to "雨",
        "cherry_blossoms" to "桜",
        "original" to "オリジナル",
        "arknights" to "アークナイツ",
        "ptilopsis_(arknights)" to "フィリオプシス",
        "ptilopsis" to "フィリオプシス",
        "genshin_impact" to "原神",
        "honkai:_star_rail" to "崩壊スターレイル",
        "blue_archive" to "ブルーアーカイブ",
        "azur_lane" to "アズールレーン",
        "fate/grand_order" to "FGO",
        "touhou" to "東方Project",
        "hatsune_miku" to "初音ミク",
        "monochrome" to "モノクロ",
        "sketch" to "落書き",
        "cyberpunk" to "サイバーパンク",
        "fantasy" to "ファンタジー",
        "mecha" to "メカ",
        "solo" to "ソロ",
        "wallpaper" to "壁紙"
    )

    private val pixivToBooru: Map<String, String> by lazy {
        val map = LinkedHashMap<String, String>()
        booruToPixivJa.forEach { (booru, ja) ->
            map.putIfAbsent(ja.lowercase(), booru)
        }
        // 中文常见词反查 Booru 标签
        mapOf(
            "蓝瞳" to "blue_eyes",
            "红瞳" to "red_eyes",
            "金瞳" to "golden_eyes",
            "长发" to "long_hair",
            "短发" to "short_hair",
            "银发" to "silver_hair",
            "白发" to "white_hair",
            "黑发" to "black_hair",
            "金发" to "blonde_hair",
            "校服" to "school_uniform",
            "制服" to "school_uniform",
            "连衣裙" to "dress",
            "眼镜" to "glasses",
            "风景" to "scenery",
            "星空" to "starry_sky",
            "樱花" to "cherry_blossoms",
            "原创" to "original",
            "明日方舟" to "arknights",
            "白面鸮" to "ptilopsis_(arknights)",
            "原神" to "genshin_impact",
            "碧蓝档案" to "blue_archive",
            "碧蓝航线" to "azur_lane",
            "初音未来" to "hatsune_miku",
            "赛博朋克" to "cyberpunk",
            "壁纸" to "wallpaper"
        ).forEach { (zh, booru) -> map.putIfAbsent(zh.lowercase(), booru) }
        map
    }

    fun mapQueryForSource(
        rawQuery: String,
        sourceId: String,
        sourceDisplayName: String,
        engineType: BooruEngineType?,
        workspaceSettings: TagWorkspaceSettings = TagWorkspaceSettings(),
        customTranslations: Map<String, String> = emptyMap()
    ): MappedSourceQuery {
        val tokens = rawQuery.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            return MappedSourceQuery(
                sourceId = sourceId,
                sourceDisplayName = sourceDisplayName,
                effectiveQuery = "",
                status = TagMappingStatus.EXACT_MATCH
            )
        }

        val isPixiv = sourceId == SourceIds.PIXIV
        val isWallhaven = engineType == BooruEngineType.WALLHAVEN
        val isAnimePictures = engineType == BooruEngineType.ANIME_PICTURES

        val mappedTokens = mutableListOf<String>()
        val entries = mutableListOf<TagMappingEntry>()
        val degraded = mutableListOf<String>()
        var translatedCount = 0

        for (rawToken in tokens) {
            val negated = rawToken.startsWith("-") && rawToken.length > 1
            val bare = if (negated) rawToken.substring(1) else rawToken
            val normalized = bare.lowercase()

            // 检测 Booru 专属元标签（如 score:>100 / rating:s / order:score）在非支持源中的降级
            val isMetaToken = normalized.startsWith("score:") ||
                normalized.startsWith("order:") ||
                normalized.startsWith("rating:") ||
                normalized.startsWith("width:") ||
                normalized.startsWith("height:")

            if (isMetaToken && (isPixiv || isWallhaven || isAnimePictures)) {
                degraded.add("已降级忽略不支持条件「$rawToken」")
                entries.add(
                    TagMappingEntry(
                        originalTag = rawToken,
                        mappedTag = "",
                        status = TagMappingStatus.PARTIAL_DEGRADED,
                        note = "$sourceDisplayName 不支持该元标签语法，已自动降级"
                    )
                )
                continue
            }

            if (negated && (isPixiv || isAnimePictures)) {
                degraded.add("「$rawToken」将转由本地结果过滤器排除")
                entries.add(
                    TagMappingEntry(
                        originalTag = rawToken,
                        mappedTag = "",
                        status = TagMappingStatus.PARTIAL_DEGRADED,
                        note = "由客户端本地排除过滤"
                    )
                )
                continue
            }

            // 1. 用户自定义映射优先
            val customMapped = workspaceSettings.customTagMappings[normalized]?.get(sourceId)
                ?: workspaceSettings.customTagMappings[bare]?.get(sourceId)
            if (!customMapped.isNullOrBlank()) {
                val finalToken = if (negated) "-$customMapped" else customMapped
                mappedTokens.add(finalToken)
                translatedCount++
                entries.add(
                    TagMappingEntry(
                        originalTag = rawToken,
                        mappedTag = finalToken,
                        status = TagMappingStatus.TRANSLATED_MAPPING,
                        note = "自定义映射"
                    )
                )
                continue
            }

            if (isPixiv) {
                val jaMapped = booruToPixivJa[normalized]
                if (jaMapped != null) {
                    mappedTokens.add(jaMapped)
                    translatedCount++
                    entries.add(
                        TagMappingEntry(
                            originalTag = rawToken,
                            mappedTag = jaMapped,
                            status = TagMappingStatus.TRANSLATED_MAPPING,
                            note = "Booru → Pixiv 日文标签"
                        )
                    )
                } else {
                    // 若是英文下划线词且在自定义/内置中文词典有译文，也优先保留原词并提示
                    val spaced = bare.replace('_', ' ')
                    val changed = spaced != bare
                    mappedTokens.add(spaced)
                    if (changed) translatedCount++
                    entries.add(
                        TagMappingEntry(
                            originalTag = rawToken,
                            mappedTag = spaced,
                            status = if (changed) TagMappingStatus.TRANSLATED_MAPPING else TagMappingStatus.EXACT_MATCH,
                            note = if (changed) "下划线转空格" else ""
                        )
                    )
                }
            } else {
                // Booru 站点：如果用户输入的是中文或日文词，尝试反查标准 Booru 英文标签
                val reverseCustom = customTranslations.entries
                    .firstOrNull { (_, zh) -> zh.equals(bare, ignoreCase = true) }
                    ?.key
                val booruMapped = reverseCustom ?: pixivToBooru[normalized]
                if (booruMapped != null) {
                    val finalToken = if (negated) "-$booruMapped" else booruMapped
                    mappedTokens.add(finalToken)
                    translatedCount++
                    entries.add(
                        TagMappingEntry(
                            originalTag = rawToken,
                            mappedTag = finalToken,
                            status = TagMappingStatus.TRANSLATED_MAPPING,
                            note = "中文/日文 → Booru 规范标签"
                        )
                    )
                } else {
                    val finalToken = if (negated) "-$bare" else bare
                    mappedTokens.add(finalToken)
                    entries.add(
                        TagMappingEntry(
                            originalTag = rawToken,
                            mappedTag = finalToken,
                            status = TagMappingStatus.EXACT_MATCH
                        )
                    )
                }
            }
        }

        val overallStatus = when {
            mappedTokens.isEmpty() && degraded.isNotEmpty() -> TagMappingStatus.UNSUPPORTED
            degraded.isNotEmpty() -> TagMappingStatus.PARTIAL_DEGRADED
            translatedCount > 0 -> TagMappingStatus.TRANSLATED_MAPPING
            else -> TagMappingStatus.EXACT_MATCH
        }

        return MappedSourceQuery(
            sourceId = sourceId,
            sourceDisplayName = sourceDisplayName,
            effectiveQuery = mappedTokens.joinToString(" "),
            mappings = entries,
            status = overallStatus,
            degradedConditions = degraded
        )
    }

    fun knownBooruVocabulary(): Set<String> = booruToPixivJa.keys
}

/**
 * 标签工作台核心引擎：
 * - 标签组一键组合查询
 * - 基于作品集的标签共现统计（Co-occurrence Explorer）
 * - 智能纠错（同义词、废弃标签、拼写误差与跨站语义提示）
 * - 标签使用频率与历史统计
 */
object TagWorkspaceEngine {
    private val builtInRelations: List<TagRelation> = listOf(
        TagRelation("fgo", "fate/grand_order", TagRelationKind.ALIAS, "Danbooru 标准版权标签"),
        TagRelation("miku", "hatsune_miku", TagRelationKind.ALIAS, "标准角色全称"),
        TagRelation("ptilopsis", "ptilopsis_(arknights)", TagRelationKind.ALIAS, "Danbooru 角色消歧后缀"),
        TagRelation("high_res", "highres", TagRelationKind.DEPRECATED_TO, "Booru 规范元标签为 highres"),
        TagRelation("1girl_solo", "1girl solo", TagRelationKind.DEPRECATED_TO, "拆分为 1girl 与 solo 两个独立标签"),
        TagRelation("school_uniform", "serafuku", TagRelationKind.SIBLING, "水手服常与校服共现"),
        TagRelation("blue_eyes", "long_hair", TagRelationKind.SIBLING, "高频视觉共现标签"),
        TagRelation("ptilopsis_(arknights)", "arknights", TagRelationKind.PARENT, "所属作品版权标签")
    )

    fun allRelations(settings: TagWorkspaceSettings): List<TagRelation> =
        (settings.tagRelations + builtInRelations).distinctBy {
            "${it.sourceTag.lowercase()}|${it.targetTag.lowercase()}|${it.kind.name}"
        }

    /**
     * 将选中的多个标签组与额外查询词组合成去重后的统一查询串。
     */
    fun composeGroupsQuery(groups: List<TagGroup>, extraQuery: String = ""): String {
        val includes = LinkedHashSet<String>()
        val excludes = LinkedHashSet<String>()
        for (group in groups) {
            group.includeTags.map { it.trim() }.filter { it.isNotEmpty() }.forEach { includes.add(it) }
            group.excludeTags.map { it.trim().removePrefix("-") }.filter { it.isNotEmpty() }.forEach { excludes.add(it) }
        }
        extraQuery.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { token ->
            if (token.startsWith("-") && token.length > 1) {
                excludes.add(token.substring(1))
            } else {
                includes.add(token)
            }
        }
        // 如果某个词同时出现在 include 与 exclude，以 include 为准
        excludes.removeAll(includes)
        return (includes.toList() + excludes.map { "-$it" }).joinToString(" ")
    }

    /**
     * 基于当前作品集合计算与 [anchorTag] 最常共同出现的标签及共现占比。
     */
    fun computeCooccurrence(
        anchorTag: String,
        artworks: List<UnifiedArtwork>,
        limit: Int = 20,
        customTranslations: Map<String, String> = emptyMap()
    ): List<TagCooccurrenceItem> {
        val anchor = anchorTag.trim().lowercase()
        if (anchor.isEmpty() || artworks.isEmpty()) return emptyList()

        val matchingWorks = artworks.filter { work ->
            work.tags.any { tag ->
                tag.name.equals(anchor, ignoreCase = true) ||
                    tag.translatedName?.equals(anchor, ignoreCase = true) == true
            }
        }
        if (matchingWorks.isEmpty()) return emptyList()

        val counts = LinkedHashMap<String, Int>()
        val categories = HashMap<String, TagCategory>()
        val translations = HashMap<String, String?>()

        for (work in matchingWorks) {
            val seenInWork = HashSet<String>()
            for (tag in work.tags) {
                val key = tag.name.trim().lowercase()
                if (key.isEmpty() || key == anchor || !seenInWork.add(key)) continue
                counts[key] = (counts[key] ?: 0) + 1
                categories.putIfAbsent(key, tag.category)
                if (!tag.translatedName.isNullOrBlank()) {
                    translations[key] = tag.translatedName
                }
            }
        }

        val total = matchingWorks.size
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit.coerceAtLeast(1))
            .map { (tag, count) ->
                TagCooccurrenceItem(
                    tag = tag,
                    translatedName = translations[tag] ?: BooruTagTranslator.translate(tag, customTranslations),
                    category = categories[tag] ?: TagCategory.GENERAL,
                    cooccurrenceCount = count,
                    totalAnchorWorks = total
                )
            }
    }

    /**
     * 对用户输入查询中的标签进行智能纠错与语义差异分析。
     */
    fun analyzeTagHints(
        rawQuery: String,
        settings: TagWorkspaceSettings = TagWorkspaceSettings(),
        knownTags: Set<String> = emptySet()
    ): List<TagCorrectionHint> {
        val tokens = rawQuery.trim().split(Regex("\\s+"))
            .map { it.removePrefix("-").trim() }
            .filter { it.length >= 2 }
            .distinct()
        if (tokens.isEmpty()) return emptyList()

        val relations = allRelations(settings)
        val vocab = (TagCrossSourceMapper.knownBooruVocabulary() + knownTags + settings.favoriteTags)
            .map { it.trim().lowercase() }
            .filter { it.length >= 3 }
            .toSet()

        val hints = mutableListOf<TagCorrectionHint>()
        for (token in tokens) {
            val lower = token.lowercase()
            // 1. 废弃/同义关系命中
            val matchedRelation = relations.firstOrNull {
                it.sourceTag.equals(lower, ignoreCase = true) &&
                    (it.kind == TagRelationKind.DEPRECATED_TO || it.kind == TagRelationKind.ALIAS)
            }
            if (matchedRelation != null) {
                hints.add(
                    TagCorrectionHint(
                        originalTag = token,
                        kind = if (matchedRelation.kind == TagRelationKind.DEPRECATED_TO) {
                            TagCorrectionKind.DEPRECATED
                        } else {
                            TagCorrectionKind.ALIAS
                        },
                        suggestedTag = matchedRelation.targetTag,
                        reason = matchedRelation.note.ifBlank { "${matchedRelation.kind.displayName} → ${matchedRelation.targetTag}" }
                    )
                )
                continue
            }

            // 2. 拼写纠错（仅当不在词表中且与已知词表编辑距离 <= 2）
            if (lower !in vocab && lower.all { it.isLetterOrDigit() || it == '_' }) {
                val bestCandidate = vocab
                    .filter { kotlin.math.abs(it.length - lower.length) <= 2 }
                    .map { it to levenshtein(lower, it) }
                    .filter { (_, dist) -> dist in 1..2 }
                    .minByOrNull { it.second }
                    ?.first
                if (bestCandidate != null) {
                    hints.add(
                        TagCorrectionHint(
                            originalTag = token,
                            kind = TagCorrectionKind.SPELLING,
                            suggestedTag = bestCandidate,
                            reason = "可能拼写有误，是否想搜「$bestCandidate」？"
                        )
                    )
                }
            }
        }
        return hints
    }

    /**
     * 更新标签使用频率与最近使用历史（上限 120 条）。
     */
    fun recordTagUsage(
        current: List<TagUsageEntry>,
        rawQuery: String,
        sourceIds: List<String>,
        nowMillis: Long = currentTimeMillis(),
        maxEntries: Int = 120
    ): List<TagUsageEntry> {
        val tokens = rawQuery.trim().split(Regex("\\s+"))
            .map { it.removePrefix("-").trim() }
            .filter { it.isNotEmpty() && !it.contains(":") }
            .distinct()
        if (tokens.isEmpty()) return current

        val byKey = current.associateBy { it.tag.lowercase() }.toMutableMap()
        for (token in tokens) {
            val key = token.lowercase()
            val prev = byKey[key]
            byKey[key] = if (prev != null) {
                prev.copy(
                    count = prev.count + 1,
                    lastUsedAt = nowMillis,
                    sourceIds = (prev.sourceIds + sourceIds).distinct()
                )
            } else {
                TagUsageEntry(
                    tag = token,
                    count = 1,
                    lastUsedAt = nowMillis,
                    sourceIds = sourceIds.distinct()
                )
            }
        }
        return byKey.values
            .sortedWith(compareByDescending<TagUsageEntry> { it.lastUsedAt }.thenByDescending { it.count })
            .take(maxEntries)
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
