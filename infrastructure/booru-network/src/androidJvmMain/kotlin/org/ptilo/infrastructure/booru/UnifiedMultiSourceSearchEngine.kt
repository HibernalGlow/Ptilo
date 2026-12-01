package org.ptilo.infrastructure.booru

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.BooruFilterEvaluator
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruSourcesSettings
import org.ptilo.core.domain.source.SourceSearchReport
import org.ptilo.core.domain.source.TagCrossSourceMapper
import org.ptilo.core.domain.source.TagMappingStatus
import org.ptilo.core.domain.source.TagWorkspaceSettings
import org.ptilo.core.domain.source.UnifiedSearchSnapshot

/**
 * 跨图源统一搜索引擎（Phase 1 核心引擎）：
 * - 在同一查询下并行检索 Pixiv 与多个已启用的 Booru 图源；
 * - 每个图源独立执行 [TagCrossSourceMapper.mapQueryForSource] 标签跨源映射与语法降级；
 * - 任一图源报错、限流或不支持某条件时自动隔离并降级，其余健康图源照常合并返回；
 * - 轮转交错合并结果并按 `MediaKey` 严格去重，保留各图源分页游标与独立状态报告。
 */
class UnifiedMultiSourceSearchEngine(
    private val booruRegistry: BooruSourceRegistry,
    private val pixivSearchProvider: (suspend (mappedQuery: String, cursor: String?, limit: Int) -> ArtworkPage)? = null
) {
    suspend fun search(
        rawQuery: String,
        targetSourceIds: List<String>,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings = TagWorkspaceSettings(),
        maxRating: ContentRating? = null,
        mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter = org.ptilo.core.domain.source.ArtworkMediaFilter.ALL,
        cursorsBySource: Map<String, String?> = emptyMap(),
        limitPerSource: Int = 20
    ): UnifiedSearchSnapshot = coroutineScope {
        val cleanSources = targetSourceIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanSources.isEmpty()) {
            return@coroutineScope UnifiedSearchSnapshot(
                rawQuery = rawQuery,
                activeSourceIds = emptyList()
            )
        }

        val siteById = booruSettings.sites.associateBy { it.id }
        val localExcludedTokens = rawQuery.trim()
            .split(Regex("\\s+"))
            .filter { it.startsWith("-") && it.length > 1 }
            .map { it.substring(1).lowercase() }

        val deferredOutcomes = cleanSources.map { sourceId ->
            async {
                if (sourceId == SourceIds.PIXIV) {
                    executePixivSearch(
                        rawQuery = rawQuery,
                        cursor = cursorsBySource[SourceIds.PIXIV],
                        limit = limitPerSource,
                        maxRating = maxRating,
                        mediaFilter = mediaFilter,
                        booruSettings = booruSettings,
                        tagWorkspaceSettings = tagWorkspaceSettings,
                        localExcludedTokens = localExcludedTokens
                    )
                } else {
                    val site = siteById[sourceId]
                    if (site == null) {
                        SourceExecutionOutcome(
                            report = SourceSearchReport(
                                sourceId = sourceId,
                                displayName = sourceId,
                                mappedQuery = rawQuery,
                                mappingStatus = TagMappingStatus.UNSUPPORTED,
                                errorMessage = "未找到图源配置：$sourceId"
                            ),
                            items = emptyList(),
                            nextCursor = null
                        )
                    } else {
                        executeBooruSearch(
                            rawQuery = rawQuery,
                            site = site,
                            cursor = cursorsBySource[sourceId],
                            limit = limitPerSource,
                            maxRating = maxRating,
                            mediaFilter = mediaFilter,
                            booruSettings = booruSettings,
                            tagWorkspaceSettings = tagWorkspaceSettings,
                            localExcludedTokens = localExcludedTokens
                        )
                    }
                }
            }
        }

        val outcomes = deferredOutcomes.awaitAll()
        val reports = outcomes.map { it.report }
        val warnings = LinkedHashMap<String, String>()
        val nextCursors = LinkedHashMap<String, String?>()
        val perSourceItems = ArrayList<List<UnifiedArtwork>>()

        for (outcome in outcomes) {
            nextCursors[outcome.report.sourceId] = outcome.nextCursor
            val errMsg = outcome.report.errorMessage
            if (errMsg != null) {
                warnings[outcome.report.sourceId] = errMsg
            } else if (outcome.items.isNotEmpty()) {
                perSourceItems.add(outcome.items)
            }
        }

        val merged = interleaveAndDedupe(perSourceItems)
        UnifiedSearchSnapshot(
            rawQuery = rawQuery,
            activeSourceIds = cleanSources,
            items = merged,
            sourceReports = reports,
            nextCursorsBySource = nextCursors,
            warningsBySource = warnings
        )
    }

    private suspend fun executePixivSearch(
        rawQuery: String,
        cursor: String?,
        limit: Int,
        maxRating: ContentRating?,
        mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings,
        localExcludedTokens: List<String>
    ): SourceExecutionOutcome {
        val mapped = TagCrossSourceMapper.mapQueryForSource(
            rawQuery = rawQuery,
            sourceId = SourceIds.PIXIV,
            sourceDisplayName = "Pixiv",
            engineType = null,
            workspaceSettings = tagWorkspaceSettings,
            customTranslations = booruSettings.customTagTranslations
        )
        val mediaTranslation = org.ptilo.core.domain.source.ArtworkMediaFilterSupport.translateForEngine(
            engineType = null,
            siteDisplayName = "Pixiv",
            filter = mediaFilter
        )
        if (!mediaTranslation.supportedBySite) {
            return SourceExecutionOutcome(
                report = SourceSearchReport(
                    sourceId = SourceIds.PIXIV,
                    displayName = "Pixiv",
                    mappedQuery = mapped.effectiveQuery,
                    mappingStatus = mapped.status,
                    mappingEntries = mapped.mappings,
                    degradedNotes = buildList {
                        addAll(mapped.degradedConditions)
                        mediaTranslation.warning?.let { add(it) }
                    }.distinct()
                ),
                items = emptyList(),
                nextCursor = null
            )
        }
        val provider = pixivSearchProvider
            ?: return SourceExecutionOutcome(
                report = SourceSearchReport(
                    sourceId = SourceIds.PIXIV,
                    displayName = "Pixiv",
                    mappedQuery = mapped.effectiveQuery,
                    mappingStatus = mapped.status,
                    mappingEntries = mapped.mappings,
                    degradedNotes = mapped.degradedConditions,
                    errorMessage = "当前会话未接入 Pixiv 在线检索服务"
                ),
                items = emptyList(),
                nextCursor = null
            )

        if (mapped.effectiveQuery.isBlank() && rawQuery.isNotBlank()) {
            return SourceExecutionOutcome(
                report = SourceSearchReport(
                    sourceId = SourceIds.PIXIV,
                    displayName = "Pixiv",
                    mappedQuery = "",
                    mappingStatus = TagMappingStatus.UNSUPPORTED,
                    mappingEntries = mapped.mappings,
                    degradedNotes = mapped.degradedConditions + "有效关键词为空，已跳过请求"
                ),
                items = emptyList(),
                nextCursor = null
            )
        }

        val featureId = "unified_search:${SourceIds.PIXIV}"
        return try {
            val page = provider(mapped.effectiveQuery, cursor, limit)
            val filtered = applyClientFallbackFilters(
                items = page.items,
                maxRating = maxRating,
                blacklistRules = booruSettings.globalBlacklistTags,
                localExcludedTokens = localExcludedTokens
            ).filter { org.ptilo.core.domain.source.ArtworkMediaFilterSupport.matches(it, mediaFilter) }
            PtiloFaultRegistry.clearFault(featureId)
            SourceExecutionOutcome(
                report = SourceSearchReport(
                    sourceId = SourceIds.PIXIV,
                    displayName = "Pixiv",
                    mappedQuery = mapped.effectiveQuery,
                    mappingStatus = mapped.status,
                    mappingEntries = mapped.mappings,
                    degradedNotes = buildList {
                        addAll(mapped.degradedConditions)
                        mediaTranslation.warning?.let { add(it) }
                    }.distinct(),
                    fetchedCount = filtered.size,
                    hasMore = !page.nextCursor.isNullOrBlank()
                ),
                items = filtered,
                nextCursor = page.nextCursor
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(featureId, "跨源搜索: Pixiv", t, quarantine = false)
            SourceExecutionOutcome(
                report = SourceSearchReport(
                    sourceId = SourceIds.PIXIV,
                    displayName = "Pixiv",
                    mappedQuery = mapped.effectiveQuery,
                    mappingStatus = mapped.status,
                    mappingEntries = mapped.mappings,
                    degradedNotes = mapped.degradedConditions,
                    errorMessage = t.message ?: t::class.simpleName ?: "Pixiv 搜索失败"
                ),
                items = emptyList(),
                nextCursor = null
            )
        }
    }

    private suspend fun executeBooruSearch(
        rawQuery: String,
        site: BooruSiteConfig,
        cursor: String?,
        limit: Int,
        maxRating: ContentRating?,
        mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings,
        localExcludedTokens: List<String>
    ): SourceExecutionOutcome {
        val mapped = TagCrossSourceMapper.mapQueryForSource(
            rawQuery = rawQuery,
            sourceId = site.id,
            sourceDisplayName = site.displayName,
            engineType = site.engineType,
            workspaceSettings = tagWorkspaceSettings,
            customTranslations = booruSettings.customTagTranslations
        )

        val res = booruRegistry.searchSafely(
            settings = booruSettings,
            site = site,
            query = ArtworkQuery(
                rawQuery = mapped.effectiveQuery,
                maxRating = maxRating,
                mediaFilter = mediaFilter,
                cursor = cursor,
                limit = limit
            )
        )

        return res.fold(
            onSuccess = { page ->
                val filtered = applyClientFallbackFilters(
                    items = page.items,
                    maxRating = maxRating,
                    blacklistRules = emptyList(), // booruRegistry.searchSafely 已执行黑名单过滤
                    localExcludedTokens = localExcludedTokens
                )
                SourceExecutionOutcome(
                    report = SourceSearchReport(
                        sourceId = site.id,
                        displayName = site.displayName,
                        mappedQuery = mapped.effectiveQuery,
                        mappingStatus = mapped.status,
                        mappingEntries = mapped.mappings,
                        degradedNotes = buildList {
                            addAll(mapped.degradedConditions)
                            page.warning?.takeIf { it.isNotBlank() }?.let { add(it) }
                        }.distinct(),
                        fetchedCount = filtered.size,
                        hasMore = !page.nextCursor.isNullOrBlank()
                    ),
                    items = filtered,
                    nextCursor = page.nextCursor
                )
            },
            onFailure = { err ->
                SourceExecutionOutcome(
                    report = SourceSearchReport(
                        sourceId = site.id,
                        displayName = site.displayName,
                        mappedQuery = mapped.effectiveQuery,
                        mappingStatus = mapped.status,
                        mappingEntries = mapped.mappings,
                        degradedNotes = mapped.degradedConditions,
                        errorMessage = err.message ?: err::class.simpleName ?: "搜索失败"
                    ),
                    items = emptyList(),
                    nextCursor = null
                )
            }
        )
    }

    private fun applyClientFallbackFilters(
        items: List<UnifiedArtwork>,
        maxRating: ContentRating?,
        blacklistRules: List<String>,
        localExcludedTokens: List<String>
    ): List<UnifiedArtwork> {
        val afterBlacklist = BooruFilterEvaluator.filterArtworks(items, maxRating, blacklistRules)
        if (localExcludedTokens.isEmpty()) return afterBlacklist
        return afterBlacklist.filter { work ->
            val tagsLower = work.tags.flatMap { listOfNotNull(it.name.lowercase(), it.translatedName?.lowercase()) }
            val titleLower = work.title?.lowercase().orEmpty()
            localExcludedTokens.none { excluded ->
                tagsLower.any { it == excluded || it.contains(excluded) } || titleLower.contains(excluded)
            }
        }
    }

    private fun interleaveAndDedupe(lists: List<List<UnifiedArtwork>>): List<UnifiedArtwork> {
        val merged = ArrayList<UnifiedArtwork>()
        val seen = HashSet<String>()
        val maxLen = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in lists) {
                if (i < list.size) {
                    val item = list[i]
                    if (seen.add(item.key.toCanonicalString())) {
                        merged.add(item)
                    }
                }
            }
        }
        return merged
    }

    private data class SourceExecutionOutcome(
        val report: SourceSearchReport,
        val items: List<UnifiedArtwork>,
        val nextCursor: String?
    )
}
