package org.ptilo.core.domain.source

import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.workspace.ProviderCapabilities

/**
 * 统一查询抽象语法树（QueryExpression）：
 * 将用户输入解析为与具体图源无关的结构化条件，供 [SearchExecutionPlanner] 按 Provider 能力编译。
 */
sealed interface QueryExpression {
    data class Tag(val name: String) : QueryExpression
    data class Not(val expr: QueryExpression) : QueryExpression
    data class And(val children: List<QueryExpression>) : QueryExpression
    data class Or(val children: List<QueryExpression>) : QueryExpression
}

/**
 * 面向具体 Provider 的搜索执行计划：
 * - [remoteQuery]: 实际发往远端接口的合规查询字符串（绝不把 AND 静默拆成多次远端请求）；
 * - [localPredicate]: 因超限或语法不支持而下沉到本地执行的后置过滤谓词；
 * - [warnings]: 透明展示给用户的能力限制/降级说明。
 */
data class SearchExecutionPlan(
    val remoteQuery: String,
    val localPredicate: ((UnifiedArtwork) -> Boolean)? = null,
    val warnings: List<String> = emptyList(),
    val truncatedTagCount: Int = 0,
    val appliedLocalFilter: Boolean = localPredicate != null
)

object QueryExpressionParser {
    fun parse(rawQuery: String): QueryExpression? {
        val tokens = rawQuery.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null

        val andClauses = mutableListOf<QueryExpression>()
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index]
            if (token.equals("OR", ignoreCase = true)) {
                index++
                continue
            }
            val current = parseAtomicToken(token)
            if (index + 2 < tokens.size && tokens[index + 1].equals("OR", ignoreCase = true)) {
                val orGroup = mutableListOf(current)
                var cursor = index
                while (cursor + 2 < tokens.size && tokens[cursor + 1].equals("OR", ignoreCase = true)) {
                    orGroup.add(parseAtomicToken(tokens[cursor + 2]))
                    cursor += 2
                }
                andClauses.add(QueryExpression.Or(orGroup))
                index = cursor + 1
            } else {
                andClauses.add(current)
                index++
            }
        }

        // 将多个 `~tag` 归并为一个 Or 节点
        val tildeItems = mutableListOf<QueryExpression>()
        val normalClauses = mutableListOf<QueryExpression>()
        for (clause in andClauses) {
            if (clause is QueryExpression.Tag && clause.name.startsWith("~") && clause.name.length > 1) {
                tildeItems.add(QueryExpression.Tag(clause.name.substring(1)))
            } else {
                normalClauses.add(clause)
            }
        }
        if (tildeItems.size == 1) {
            normalClauses.add(tildeItems.first())
        } else if (tildeItems.size > 1) {
            normalClauses.add(QueryExpression.Or(tildeItems))
        }

        return when (normalClauses.size) {
            0 -> null
            1 -> normalClauses.first()
            else -> QueryExpression.And(normalClauses)
        }
    }

    private fun parseAtomicToken(token: String): QueryExpression {
        return if (token.startsWith("-") && token.length > 1) {
            QueryExpression.Not(QueryExpression.Tag(token.substring(1)))
        } else {
            QueryExpression.Tag(token)
        }
    }
}

object SearchExecutionPlanner {
    fun plan(
        rawQuery: String,
        capabilities: ProviderCapabilities
    ): SearchExecutionPlan {
        val expr = QueryExpressionParser.parse(rawQuery)
            ?: return SearchExecutionPlan(remoteQuery = "")

        val clauses = when (expr) {
            is QueryExpression.And -> expr.children
            else -> listOf(expr)
        }

        val remoteClauses = mutableListOf<QueryExpression>()
        val localClauses = mutableListOf<QueryExpression>()
        val warnings = mutableListOf<String>()

        // 第一步：按语法支持情况分流（Exclude / OR）
        for (clause in clauses) {
            when (clause) {
                is QueryExpression.Not -> {
                    if (capabilities.search.supportsExclude) {
                        remoteClauses.add(clause)
                    } else {
                        localClauses.add(clause)
                        warnings.add("当前图源不支持排除语法，已转为本地后置过滤")
                    }
                }
                is QueryExpression.Or -> {
                    if (capabilities.search.supportsOr) {
                        remoteClauses.add(clause)
                    } else {
                        // OR 不支持时取第一个主标签做远端召回过于狭隘；仅当无其他正向条件时保留第一个正向标签
                        localClauses.add(clause)
                        warnings.add("当前图源不支持 OR 组合语法，已转为本地后置过滤")
                    }
                }
                else -> remoteClauses.add(clause)
            }
        }

        // 第二步：按 maxTags 上限裁剪远端标签（不占配额的元标签优先保留，正向标签其次，溢出部分全部下沉到本地过滤）
        val maxTags = capabilities.search.maxTags
        val freePrefixes = capabilities.search.freeMetatagPrefixes
        var truncatedCount = 0
        val finalRemote = mutableListOf<QueryExpression>()
        if (maxTags != null && maxTags > 0) {
            val prioritized = remoteClauses.sortedBy { clause ->
                when {
                    tokenCost(clause, freePrefixes) == 0 -> -1
                    clause is QueryExpression.Tag -> 0
                    clause is QueryExpression.Or -> 1
                    clause is QueryExpression.Not -> 2
                    else -> 0
                }
            }
            var usedBudget = 0
            val droppedLabels = mutableListOf<String>()
            for (clause in prioritized) {
                val cost = tokenCost(clause, freePrefixes)
                if (usedBudget + cost <= maxTags) {
                    finalRemote.add(clause)
                    usedBudget += cost
                } else {
                    localClauses.add(clause)
                    truncatedCount += cost
                    droppedLabels.add(renderClause(clause))
                }
            }
            if (truncatedCount > 0) {
                val reasonPrefix = capabilities.search.limitReason?.takeIf { it.isNotBlank() }
                    ?: "当前图源单次最多支持 $maxTags 个查询标签"
                warnings.add("$reasonPrefix；已将 ${droppedLabels.joinToString(" ")} 转为本地后置过滤")
            }
        } else {
            finalRemote.addAll(remoteClauses)
        }

        val remoteQueryString = finalRemote.joinToString(" ") { renderClause(it) }.trim()
        val predicate: ((UnifiedArtwork) -> Boolean)? = if (localClauses.isNotEmpty()) {
            val combinedLocal = if (localClauses.size == 1) localClauses.first() else QueryExpression.And(localClauses)
            val evaluator: (UnifiedArtwork) -> Boolean = { artwork -> evaluate(combinedLocal, artwork) }
            evaluator
        } else {
            null
        }

        return SearchExecutionPlan(
            remoteQuery = remoteQueryString,
            localPredicate = predicate,
            warnings = warnings.distinct(),
            truncatedTagCount = truncatedCount,
            appliedLocalFilter = predicate != null
        )
    }

    fun evaluate(expr: QueryExpression, artwork: UnifiedArtwork): Boolean = when (expr) {
        is QueryExpression.Tag -> matchesTagToken(expr.name, artwork)
        is QueryExpression.Not -> !evaluate(expr.expr, artwork)
        is QueryExpression.And -> expr.children.all { evaluate(it, artwork) }
        is QueryExpression.Or -> expr.children.any { evaluate(it, artwork) }
    }

    private fun matchesTagToken(rawToken: String, artwork: UnifiedArtwork): Boolean {
        val token = rawToken.trim().lowercase()
        if (token.isEmpty()) return true
        if (token.startsWith("rating:")) {
            val target = token.removePrefix("rating:")
            return artwork.rating.shortCode.equals(target, ignoreCase = true) ||
                artwork.rating.name.equals(target, ignoreCase = true)
        }
        if (token.startsWith("score:")) {
            return matchesNumericComparison(token.removePrefix("score:"), artwork.score)
        }
        if (token.startsWith("artist:")) {
            val artistNeedle = token.removePrefix("artist:")
            if (artwork.authors.any { it.name.equals(artistNeedle, ignoreCase = true) }) return true
            return artwork.tags.any { it.name.equals(artistNeedle, ignoreCase = true) }
        }
        val normalizedSpace = token.replace('_', ' ')
        val normalizedUnderscore = token.replace(' ', '_')
        return artwork.tags.any { tag ->
            val n = tag.name.lowercase()
            val tr = tag.translatedName?.lowercase()
            n == token || n == normalizedUnderscore || n == normalizedSpace ||
                tr == token || tr == normalizedSpace
        } || artwork.title?.lowercase()?.contains(normalizedSpace) == true
    }

    private fun matchesNumericComparison(expr: String, actual: Int): Boolean = when {
        expr.startsWith(">=") -> expr.removePrefix(">=").toIntOrNull()?.let { actual >= it } ?: true
        expr.startsWith("<=") -> expr.removePrefix("<=").toIntOrNull()?.let { actual <= it } ?: true
        expr.startsWith(">") -> expr.removePrefix(">").toIntOrNull()?.let { actual > it } ?: true
        expr.startsWith("<") -> expr.removePrefix("<").toIntOrNull()?.let { actual < it } ?: true
        else -> expr.toIntOrNull()?.let { actual == it } ?: true
    }

    private fun tokenCost(expr: QueryExpression, freePrefixes: Set<String>): Int = when (expr) {
        is QueryExpression.Tag -> {
            val lower = expr.name.trim().lowercase()
            if (freePrefixes.any { prefix -> lower.startsWith(prefix.lowercase()) }) 0 else 1
        }
        is QueryExpression.Not -> tokenCost(expr.expr, freePrefixes)
        is QueryExpression.And -> expr.children.sumOf { tokenCost(it, freePrefixes) }
        is QueryExpression.Or -> expr.children.sumOf { tokenCost(it, freePrefixes) }
    }

    private fun renderClause(expr: QueryExpression): String = when (expr) {
        is QueryExpression.Tag -> expr.name
        is QueryExpression.Not -> "-${renderClause(expr.expr)}"
        is QueryExpression.And -> expr.children.joinToString(" ") { renderClause(it) }
        is QueryExpression.Or -> expr.children.joinToString(" ") { "~${renderClause(it)}" }
    }
}
