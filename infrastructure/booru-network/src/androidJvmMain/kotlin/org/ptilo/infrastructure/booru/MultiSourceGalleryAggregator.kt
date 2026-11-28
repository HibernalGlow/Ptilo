package org.ptilo.infrastructure.booru

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.ArtworkSource
import org.ptilo.core.domain.workspace.SourceScope

data class MultiSourceGalleryResult(
    val items: List<UnifiedArtwork>,
    val nextCursors: Map<String, String?>,
    val warnings: Map<String, String>,
    val succeededSources: Set<String>
) {
    val hasMore: Boolean get() = nextCursors.values.any { !it.isNullOrBlank() }
}

/**
 * 多来源 Gallery 聚合器（带严格单源故障隔离）：
 * - 并发向 [SourceScope] 解析出的全部 Provider 拉取内容；
 * - 任意单个 Provider 离线、超时或报错时，仅记入 [warnings] 与 [PtiloFaultRegistry]，
 *   其余健康 Provider 照常合并、去重并继续分页，绝不拖垮整个混合空间。
 */
class MultiSourceGalleryAggregator(
    private val resolveSource: (instanceId: String) -> ArtworkSource?
) {
    suspend fun fetch(
        scope: SourceScope,
        enabledInstanceIds: List<String>,
        query: ArtworkQuery,
        cursorsBySource: Map<String, String?> = emptyMap()
    ): MultiSourceGalleryResult = coroutineScope {
        val targetIds = scope.resolve(enabledInstanceIds)
        if (targetIds.isEmpty()) {
            return@coroutineScope MultiSourceGalleryResult(
                items = emptyList(),
                nextCursors = emptyMap(),
                warnings = emptyMap(),
                succeededSources = emptySet()
            )
        }

        val deferredResults = targetIds.map { instanceId ->
            async {
                val source = resolveSource(instanceId)
                if (source == null) {
                    return@async SourceFetchOutcome(
                        instanceId = instanceId,
                        page = null,
                        errorMessage = "未找到图源实例：$instanceId"
                    )
                }
                try {
                    val scopedQuery = query.copy(cursor = cursorsBySource[instanceId] ?: query.cursor)
                    val page = source.search(scopedQuery)
                    PtiloFaultRegistry.clearFault("workspace:source:$instanceId")
                    SourceFetchOutcome(instanceId = instanceId, page = page, errorMessage = null)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    PtiloFaultRegistry.recordFault(
                        featureId = "workspace:source:$instanceId",
                        featureTitle = "多源聚合图源: $instanceId",
                        throwable = t,
                        quarantine = false
                    )
                    SourceFetchOutcome(
                        instanceId = instanceId,
                        page = null,
                        errorMessage = t.message ?: t::class.simpleName ?: "请求失败"
                    )
                }
            }
        }

        val outcomes = deferredResults.awaitAll()
        val warnings = LinkedHashMap<String, String>()
        val nextCursors = LinkedHashMap<String, String?>()
        val succeeded = LinkedHashSet<String>()
        val perSourceLists = ArrayList<List<UnifiedArtwork>>()

        for (outcome in outcomes) {
            if (outcome.page != null) {
                succeeded.add(outcome.instanceId)
                nextCursors[outcome.instanceId] = outcome.page.nextCursor
                perSourceLists.add(outcome.page.items)
            } else if (outcome.errorMessage != null) {
                warnings[outcome.instanceId] = outcome.errorMessage
            }
        }

        // 轮转交错合并，保证多来源内容均匀呈现且严格按 MediaKey 去重
        val merged = ArrayList<UnifiedArtwork>()
        val seenKeys = HashSet<String>()
        val maxLen = perSourceLists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in perSourceLists) {
                if (i < list.size) {
                    val item = list[i]
                    if (seenKeys.add(item.key.toCanonicalString())) {
                        merged.add(item)
                    }
                }
            }
        }

        MultiSourceGalleryResult(
            items = merged,
            nextCursors = nextCursors,
            warnings = warnings,
            succeededSources = succeeded
        )
    }

    private data class SourceFetchOutcome(
        val instanceId: String,
        val page: ArtworkPage?,
        val errorMessage: String?
    )
}
