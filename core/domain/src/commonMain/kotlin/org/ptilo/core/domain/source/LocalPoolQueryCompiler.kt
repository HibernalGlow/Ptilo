package org.ptilo.core.domain.source

import org.ptilo.core.contracts.ContentRating

/**
 * 将自由多 Tag 查询表达式（[QueryExpression]）编译为 [LocalPoolSearchQuery]，
 * 直接驱动 Room v14 的 `local_collected_artwork_tags` 倒排索引查询，绕开 Danbooru/Moebooru 远端标签数限制。
 */
object LocalPoolQueryCompiler {

    fun compile(
        rawQuery: String,
        poolId: String? = null,
        sourceIds: Set<String> = emptySet(),
        maxRating: ContentRating? = null,
        mediaFilter: ArtworkMediaFilter = ArtworkMediaFilter.ALL,
        minScore: Int? = null,
        publishedAfterMs: Long? = null,
        deduplicateByMd5: Boolean = false,
        sort: LocalPoolSort = LocalPoolSort.LATEST,
        growthWindowMs: Long = 7L * 86_400_000L,
        limit: Int = 50,
        offset: Int = 0
    ): LocalPoolSearchQuery {
        val includeTags = mutableListOf<String>()
        val anyTags = mutableListOf<String>()
        val excludeTags = mutableListOf<String>()
        var resolvedMaxRating = maxRating
        var resolvedMinScore = minScore
        var resolvedSort = sort

        val expr = QueryExpressionParser.parse(rawQuery)
        if (expr != null) {
            val clauses = when (expr) {
                is QueryExpression.And -> expr.children
                else -> listOf(expr)
            }
            for (clause in clauses) {
                when (clause) {
                    is QueryExpression.Tag -> {
                        val token = clause.name.trim().lowercase()
                        when {
                            token.startsWith("rating:") -> {
                                val parsed = ContentRating.fromBooruCode(token.removePrefix("rating:"))
                                resolvedMaxRating = if (resolvedMaxRating == null) {
                                    parsed
                                } else if (parsed.severity < resolvedMaxRating.severity) {
                                    parsed
                                } else {
                                    resolvedMaxRating
                                }
                            }
                            token.startsWith("score:>=") -> {
                                token.removePrefix("score:>=").toIntOrNull()?.let { score ->
                                    resolvedMinScore = maxOf(resolvedMinScore ?: score, score)
                                }
                            }
                            token.startsWith("score:>") -> {
                                token.removePrefix("score:>").toIntOrNull()?.let { score ->
                                    resolvedMinScore = maxOf(resolvedMinScore ?: (score + 1), score + 1)
                                }
                            }
                            token == "order:score" || token == "sort:score:desc" -> {
                                resolvedSort = LocalPoolSort.SCORE_DESC
                            }
                            token == "order:favcount" -> {
                                resolvedSort = LocalPoolSort.FAVORITES_DESC
                            }
                            token.startsWith("order:") || token.startsWith("sort:") || token.startsWith("limit:") -> {
                                // 排序/条数元标签由 LocalPoolSearchQuery 字段控制
                            }
                            token.isNotEmpty() -> includeTags.add(token)
                        }
                    }
                    is QueryExpression.Or -> {
                        clause.children.forEach { child ->
                            if (child is QueryExpression.Tag) {
                                val t = child.name.trim().lowercase()
                                if (t.isNotEmpty() && !t.contains(':')) {
                                    anyTags.add(t)
                                }
                            }
                        }
                    }
                    is QueryExpression.Not -> {
                        val inner = clause.expr
                        if (inner is QueryExpression.Tag) {
                            val t = inner.name.trim().lowercase()
                            if (t.isNotEmpty() && !t.contains(':')) {
                                excludeTags.add(t)
                            }
                        }
                    }
                    is QueryExpression.And -> Unit
                }
            }
        }

        return LocalPoolSearchQuery(
            poolId = poolId,
            sourceIds = sourceIds,
            includeTags = includeTags.distinct(),
            anyTags = anyTags.distinct(),
            excludeTags = excludeTags.distinct(),
            maxRating = resolvedMaxRating,
            mediaFilter = mediaFilter,
            minScore = resolvedMinScore,
            publishedAfterMs = publishedAfterMs,
            deduplicateByMd5 = deduplicateByMd5,
            sort = resolvedSort,
            growthWindowMs = growthWindowMs,
            limit = limit,
            offset = offset
        )
    }
}
