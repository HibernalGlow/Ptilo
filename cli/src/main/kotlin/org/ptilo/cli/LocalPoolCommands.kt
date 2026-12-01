package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.optional
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.int
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.source.LocalCollectionPool
import org.ptilo.core.domain.source.LocalPoolArtworkRecord
import org.ptilo.core.domain.source.LocalPoolQueryCompiler
import org.ptilo.core.domain.source.LocalPoolSort
import org.ptilo.infrastructure.booru.BooruSourceRegistry
import org.ptilo.infrastructure.booru.GlobalProxyFallback
import org.ptilo.infrastructure.booru.LocalPoolCollectMode
import org.ptilo.infrastructure.booru.LocalPoolCollector

class PoolCommand : CliktCommand(name = "pool") {
    override fun help(context: Context) = "管理跨图源按需本地采集池（列表、创建、采集与本地多 Tag 检索）"
    override fun run() = Unit
}

class PoolListCommand : CliktCommand(name = "list") {
    private val runtime by requireObject<CliRuntime>()
    private val sourceId by option("--source", "-s", help = "按图源 ID 过滤（例如 booru.danbooru）")

    override fun help(context: Context) = "列出所有跨图源本地采集池"

    override fun run() {
        val repo = runtime.storage?.localCollectionPoolRepository
            ?: return runtime.emit(
                PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "当前运行时未挂载本地采集池存储"),
                ListSerializer(LocalCollectionPool.serializer())
            ) { "" }
        val pools = runBlocking { repo.listPools(sourceId) }
        runtime.emit(PtiloResponse.success(pools), ListSerializer(LocalCollectionPool.serializer())) { list ->
            if (list.isEmpty()) {
                "暂无本地采集池。可使用 ptilo pool create --source booru.danbooru --query <seed_tag> 创建。"
            } else {
                list.joinToString("\n") { p ->
                    "[${p.poolId}] ${p.name} | source=${p.sourceId} | seed=\"${p.seedQuery}\" | status=${p.status} | watermark=${p.watermarkId ?: "-"}"
                }
            }
        }
    }
}

class PoolCreateCommand : CliktCommand(name = "create") {
    private val runtime by requireObject<CliRuntime>()
    private val sourceId by option("--source", "-s", help = "目标图源 ID（如 booru.danbooru、booru.gelbooru、booru.wallhaven）").required()
    private val query by option("--query", "-q", help = "种子标签查询（建议 1~2 个核心标签）").required()
    private val name by option("--name", "-n", help = "采集池名称（默认使用种子查询）")
    private val maxPages by option("--max-pages", help = "单次采集最大页数预算").int().default(20)
    private val maxArtworks by option("--max-artworks", help = "池内最大作品数预算").int().default(5_000)
    private val maxRating by option("--max-rating", help = "最高分级（g/s/q/e）").default("s")

    override fun help(context: Context) = "创建新的跨图源按需本地采集池"

    override fun run() {
        val repo = runtime.storage?.localCollectionPoolRepository
            ?: return runtime.emit(
                PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "当前运行时未挂载本地采集池存储"),
                LocalCollectionPool.serializer()
            ) { "" }
        val now = currentTimeMillis()
        val pool = LocalCollectionPool(
            poolId = "pool_${UUID.randomUUID().toString().take(8)}",
            name = name?.trim().takeIf { !it.isNullOrEmpty() } ?: query.trim(),
            sourceId = sourceId.trim(),
            seedQuery = query.trim(),
            maxRating = ContentRating.fromBooruCode(maxRating),
            maxPagesPerRun = maxPages.coerceIn(1, 100),
            maxArtworks = maxArtworks.coerceIn(100, 100_000),
            createdAt = now,
            updatedAt = now
        )
        runBlocking { repo.upsertPool(pool) }
        runtime.emit(PtiloResponse.success(pool), LocalCollectionPool.serializer()) { created ->
            "已创建本地采集池 [${created.poolId}] ${created.name}（${created.sourceId} · ${created.seedQuery}）"
        }
    }
}

@Serializable
data class PoolDeleteResult(val poolId: String, val deleted: Boolean)

class PoolDeleteCommand : CliktCommand(name = "delete") {
    private val runtime by requireObject<CliRuntime>()
    private val poolId by option("--pool", "-p", help = "要删除的采集池 ID").required()

    override fun help(context: Context) = "删除指定本地采集池并清理孤立元数据"

    override fun run() {
        val repo = runtime.storage?.localCollectionPoolRepository
            ?: return runtime.emit(
                PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "当前运行时未挂载本地采集池存储"),
                PoolDeleteResult.serializer()
            ) { "" }
        val deleted = runBlocking { repo.deletePool(poolId.trim(), pruneOrphans = true) }
        runtime.emit(PtiloResponse.success(PoolDeleteResult(poolId.trim(), deleted)), PoolDeleteResult.serializer()) { res ->
            if (res.deleted) "已删除本地采集池 ${res.poolId}" else "未找到本地采集池 ${res.poolId}"
        }
    }
}

@Serializable
data class PoolCollectSummary(
    val poolId: String,
    val mode: String,
    val status: String,
    val pagesFetched: Int,
    val newArtworks: Int,
    val updatedArtworks: Int,
    val snapshotsCaptured: Int,
    val stoppedReason: String
)

class PoolCollectCommand : CliktCommand(name = "collect") {
    private val runtime by requireObject<CliRuntime>()
    private val poolId by option("--pool", "-p", help = "采集池 ID（不传则依次采集全部启用池）")
    private val mode by option("--mode", "-m", help = "采集模式：incremental | backfill | snapshot").default("incremental")

    override fun help(context: Context) = "执行本地采集池增量追新、历史回溯或热度快照刷新"

    override fun run() {
        val repo = runtime.storage?.localCollectionPoolRepository
            ?: return runtime.emit(
                PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "当前运行时未挂载本地采集池存储"),
                ListSerializer(PoolCollectSummary.serializer())
            ) { "" }

        val collectMode = when (mode.trim().lowercase()) {
            "backfill" -> LocalPoolCollectMode.BACKFILL
            "snapshot", "snapshot_refresh" -> LocalPoolCollectMode.SNAPSHOT_REFRESH
            else -> LocalPoolCollectMode.INCREMENTAL
        }
        val settings = runtime.storage?.settingsRepository?.load() ?: org.ptilo.core.domain.PtiloSettings()
        val booruSettings = settings.ptiloExtensions.booru
        val registry = BooruSourceRegistry(
            globalProxyProvider = {
                GlobalProxyFallback(
                    type = settings.desktopProxyType,
                    host = settings.desktopProxyHost,
                    port = settings.desktopProxyPort
                )
            }
        )
        val collector = LocalPoolCollector(registry, repo)
        val summaries = runBlocking {
            val targets = if (!poolId.isNullOrBlank()) {
                listOfNotNull(repo.getPool(poolId!!.trim()))
            } else {
                repo.listPools().filter { it.enabled }
            }
            targets.map { pool ->
                val report = collector.collect(pool.poolId, booruSettings, collectMode)
                PoolCollectSummary(
                    poolId = report.pool.poolId,
                    mode = report.mode.name,
                    status = report.pool.status.name,
                    pagesFetched = report.pagesFetched,
                    newArtworks = report.newArtworks,
                    updatedArtworks = report.updatedArtworks,
                    snapshotsCaptured = report.snapshotsCaptured,
                    stoppedReason = report.stoppedReason
                )
            }
        }
        runtime.emit(PtiloResponse.success(summaries), ListSerializer(PoolCollectSummary.serializer())) { list ->
            if (list.isEmpty()) {
                "没有可执行的采集池。"
            } else {
                list.joinToString("\n") { s ->
                    "[${s.poolId}] ${s.mode} -> ${s.status} | pages=${s.pagesFetched} new=${s.newArtworks} updated=${s.updatedArtworks} reason=${s.stoppedReason}"
                }
            }
        }
    }
}

class PoolQueryCommand : CliktCommand(name = "query") {
    private val runtime by requireObject<CliRuntime>()
    private val expression by argument(help = "自由多 Tag 查询表达式（支持 AND / OR / -NOT / rating: / score:>=N）").optional()
    private val poolId by option("--pool", "-p", help = "限定在指定采集池内检索")
    private val sourceId by option("--source", "-s", help = "限定图源 ID")
    private val sort by option("--sort", help = "排序：latest | score | growth | favorites | collected").default("latest")
    private val dedupeMd5 by option("--dedupe-md5", help = "按 MD5 折叠跨源重复作品").flag(default = false)
    private val limit by option("--limit", "-l", help = "返回条数上限").int().default(30)

    override fun help(context: Context) = "在本地倒排标签库中执行多 Tag 检索与本地榜单排序"

    override fun run() {
        val repo = runtime.storage?.localCollectionPoolRepository
            ?: return runtime.emit(
                PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "当前运行时未挂载本地采集池存储"),
                ListSerializer(LocalPoolArtworkRecord.serializer())
            ) { "" }
        val resolvedSort = when (sort.trim().lowercase()) {
            "score" -> LocalPoolSort.SCORE_DESC
            "growth" -> LocalPoolSort.SCORE_GROWTH_DESC
            "favorites", "fav" -> LocalPoolSort.FAVORITES_DESC
            "collected" -> LocalPoolSort.COLLECTED_AT_DESC
            else -> LocalPoolSort.LATEST
        }
        val compiled = LocalPoolQueryCompiler.compile(
            rawQuery = expression.orEmpty(),
            poolId = poolId?.trim()?.takeIf { it.isNotEmpty() },
            sourceIds = sourceId?.trim()?.takeIf { it.isNotEmpty() }?.let { setOf(it) } ?: emptySet(),
            deduplicateByMd5 = dedupeMd5,
            sort = resolvedSort,
            limit = limit.coerceIn(1, 200)
        )
        val items = runBlocking { repo.queryArtworks(compiled) }
        runtime.emit(PtiloResponse.success(items), ListSerializer(LocalPoolArtworkRecord.serializer())) { list ->
            if (list.isEmpty()) {
                "本地采集库未命中匹配作品。"
            } else {
                list.joinToString("\n") { rec ->
                    val delta = rec.scoreDelta?.let { " (Δ$it)" }.orEmpty()
                    "${rec.artwork.key.toCanonicalString()} | score=${rec.artwork.score}$delta | fav=${rec.artwork.favoriteCount} | ${rec.artwork.displayTitle()}"
                }
            }
        }
    }
}
