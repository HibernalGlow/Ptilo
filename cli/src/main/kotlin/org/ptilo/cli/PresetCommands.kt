package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.int
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import org.ptilo.core.application.PresetCollectionScheduler
import org.ptilo.core.application.PresetCollectorUseCases
import org.ptilo.core.application.exportPresetRankingCsv
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloError
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.*
import java.time.LocalDate

class CliPresetCollection(
    val collector: PresetCollectorUseCases,
    val scheduler: PresetCollectionScheduler,
    val accounts: AccountRepository,
    val settings: SettingsRepository
)

@Serializable
data class CliPresetSummary(
    val id: String,
    val name: String,
    val query: String,
    val durationBucket: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val unrestrictedTimeRange: Boolean = false,
    val automatic: Boolean = false,
    val maxPages: Int = 40,
    val collectedCount: Long? = null,
    val lastRunStatus: PresetRunStatus? = null
)

@Serializable
data class CliPresetListResult(val presets: List<CliPresetSummary>)

@Serializable
data class CliPresetRun(
    val id: String,
    val mode: PresetCollectionMode,
    val status: PresetRunStatus,
    val pages: Int,
    val newWorks: Int,
    val updatedWorks: Int,
    val reason: String?,
    val retryAt: Long?,
    val remainingWindows: Int = 0
)

@Serializable
data class CliPresetResult(val outcome: String, val runs: List<CliPresetRun>)

@Serializable
data class CliPresetRankItem(
    val rank: Int,
    val id: Long,
    val title: String,
    val authorId: Long,
    val author: String,
    val publishedDay: String?,
    val bookmarks: Long?,
    val views: Long?,
    val score: Double?,
    val tags: List<String>,
    val type: String = "illust"
)

@Serializable
data class CliPresetRankResult(
    val presetId: String,
    val presetName: String,
    val query: String,
    val totalCount: Long,
    val measuredCount: Long,
    val totalViews: Long,
    val rows: List<CliPresetRankItem>,
    val filteredCount: Long? = null
)

class PresetCommand : CliktCommand(name = "preset") {
    override fun help(context: Context) = "搜索预设的管理、本地采集与排行查询"
    override fun run() = Unit
}

class PresetListCommand : CliktCommand(name = "list") {
    private val runtime by requireObject<CliRuntime>()
    override fun help(context: Context) = "列出已保存的搜索预设及其采集概览"

    override fun run() = runBlocking {
        val services = checkNotNull(runtime.presetCollection)
        val presets = services.settings.load().searchPresets
        val accountId = services.accounts.getActiveAccount()?.userId
        val summaries = presets.map { preset ->
            val filter = filterFromSearchPreset(preset)
            var count: Long? = null
            var lastStatus: PresetRunStatus? = null
            if (accountId != null) {
                val version = services.collector.repository.versions(accountId, preset.id).firstOrNull { it.archivedAt == null }
                if (version != null) {
                    count = services.collector.repository.totals(accountId, version.id, PresetRankQuery()).count
                    lastStatus = services.collector.repository.lastRun(accountId, version.id)?.status
                }
            }
            CliPresetSummary(
                id = preset.id,
                name = preset.name,
                query = preset.query,
                durationBucket = filter.durationBucket?.name,
                startDate = filter.startDate,
                endDate = filter.endDate,
                unrestrictedTimeRange = preset.collectionConfig.unrestrictedTimeRange,
                automatic = preset.collectionConfig.automatic,
                maxPages = preset.collectionConfig.maxPages,
                collectedCount = count,
                lastRunStatus = lastStatus
            )
        }
        val result = CliPresetListResult(summaries)
        runtime.emit(PtiloResponse.success(result), CliPresetListResult.serializer()) { data ->
            if (data.presets.isEmpty()) "暂无已保存的搜索预设"
            else data.presets.joinToString("\n") { p ->
                val dateDesc = when {
                    p.unrestrictedTimeRange -> "不限时间"
                    p.durationBucket != null -> p.durationBucket
                    p.startDate != null || p.endDate != null -> "${p.startDate ?: "起"}~${p.endDate ?: "今"}"
                    else -> "默认"
                }
                val countDesc = p.collectedCount?.let { "已采 $it 篇" } ?: "未采集"
                "${p.id} | ${p.name} | 词: ${p.query} | 范围: $dateDesc | $countDesc"
            }
        }
    }
}

class PresetCollectCommand : CliktCommand(name = "collect") {
    private val runtime by requireObject<CliRuntime>()
    private val presetId by option("--preset", help = "指定搜索预设 ID，按手动触发处理")
    private val queryKeyword by option("--query", "-k", help = "按预设名称或搜索词匹配目标预设")
    private val mode by option("--mode").choice(
        "incremental" to PresetCollectionMode.INCREMENTAL,
        "refresh" to PresetCollectionMode.SNAPSHOT_REFRESH,
        "backfill" to PresetCollectionMode.BACKFILL
    )
    private val fromDate by option("--from", help = "补采开始日期（YYYY-MM-DD，可选）")
    private val toDate by option("--to", help = "补采结束日期（YYYY-MM-DD，可选）")
    private val unrestricted by option("--unrestricted", help = "不限日期范围，按最新顺序全量补采").flag(default = false)
    private val fresh by option("--fresh", help = "取消当前模式下未完成的旧任务后再启动新采集").flag(default = false)
    private val maxRounds by option("--max-rounds", help = "遇到分页/详情预算断点时自动连续续跑的最大轮数").int().default(1)

    override fun help(context: Context) = "续跑或启动预设采集；支持按 ID 或搜索词指定预设、按日期范围补采与多轮续跑"

    override fun run() = runBlocking {
        val services = checkNotNull(runtime.presetCollection)
        if (presetId != null && queryKeyword != null) {
            fail(ErrorCode.INVALID_ARGUMENT, "不能同时指定 --preset 和 --query，请只选其一")
        }
        val parsedFrom = fromDate?.let { parseIsoDate(it, "--from") }
        val parsedTo = toDate?.let { parseIsoDate(it, "--to") }
        if (parsedFrom != null && parsedTo != null && parsedFrom > parsedTo) {
            fail(ErrorCode.INVALID_ARGUMENT, "开始日期 $parsedFrom 不能晚于结束日期 $parsedTo")
        }
        if (maxRounds < 1) {
            fail(ErrorCode.INVALID_ARGUMENT, "--max-rounds 必须大于等于 1")
        }
        val hasExplicitWindow = unrestricted || parsedFrom != null || parsedTo != null
        val targetPreset = if (presetId != null || queryKeyword != null) {
            resolvePreset(services.settings.load().searchPresets, presetId, queryKeyword)
        } else null

        if (hasExplicitWindow && targetPreset == null) {
            fail(ErrorCode.INVALID_ARGUMENT, "指定 --from / --to / --unrestricted 时必须通过 --preset 或 --query 指定预设")
        }
        if (services.accounts.getActiveAccount() == null && targetPreset != null) {
            fail(ErrorCode.UNAUTHORIZED, "请先登录 Pixiv")
        }

        val effectivePreset = if (unrestricted && targetPreset != null) {
            targetPreset.copy(collectionConfig = targetPreset.collectionConfig.copy(unrestrictedTimeRange = true))
        } else targetPreset

        val effectiveMode = mode ?: if (hasExplicitWindow) PresetCollectionMode.BACKFILL else PresetCollectionMode.INCREMENTAL
        val explicitWindow = when {
            parsedFrom != null || parsedTo != null -> PresetDateWindow(from = parsedFrom, to = parsedTo)
            unrestricted -> PresetDateWindow(from = null, to = null)
            else -> null
        }

        val runs = if (effectivePreset == null) {
            services.scheduler.runDue(PresetCollectionTrigger.CLI, mode = mode)
        } else {
            if (fresh) {
                val revision = services.collector.activeRevision(effectivePreset)
                if (revision != null) {
                    val existing = services.collector.repository.lastRun(revision.accountId, revision.id, effectiveMode)
                    if (existing != null && existing.status in setOf(
                            PresetRunStatus.QUEUED, PresetRunStatus.DISCOVERING, PresetRunStatus.UPDATING,
                            PresetRunStatus.PAUSED, PresetRunStatus.PARTIAL
                        )
                    ) {
                        services.collector.repository.control(existing.accountId, existing.id, PresetRunStatus.CANCELLED, currentTimeMillis())
                    }
                }
            }
            val collected = mutableListOf<PresetCollectionRun>()
            for (round in 1..maxRounds) {
                val run = services.collector.collect(
                    preset = effectivePreset,
                    mode = effectiveMode,
                    trigger = PresetCollectionTrigger.MANUAL,
                    window = if (round == 1) explicitWindow else null,
                    resume = true
                ) ?: break
                collected += run
                val resumableBudget = run.status == PresetRunStatus.PARTIAL &&
                    run.reason in setOf("page_budget", "detail_budget", "yielded")
                if (!resumableBudget) break
            }
            collected
        }

        val outcome = when {
            runs.isEmpty() -> "no_due_work"
            runs.last().status == PresetRunStatus.COMPLETED -> "completed"
            else -> "partial"
        }
        val result = CliPresetResult(
            outcome = outcome,
            runs = runs.map {
                CliPresetRun(
                    id = it.id,
                    mode = it.mode,
                    status = it.status,
                    pages = it.pages,
                    newWorks = it.newWorks,
                    updatedWorks = it.updatedWorks,
                    reason = it.reason,
                    retryAt = it.retryAt,
                    remainingWindows = it.checkpoint.windows.size
                )
            }
        )
        val response = if (outcome == "partial") {
            PtiloResponse(
                ok = false,
                data = result,
                error = PtiloError(ErrorCode.NETWORK_ERROR, "预设采集未完整完成（${runs.lastOrNull()?.reason ?: runs.lastOrNull()?.status}）", retryable = true)
            )
        } else PtiloResponse.success(result)
        runtime.emit(response, CliPresetResult.serializer()) {
            if (it.runs.isEmpty()) "没有到期的预设采集"
            else it.runs.joinToString("\n") { run ->
                "${run.id}: ${run.status} (${run.mode}) · ${run.pages} 页 · 新增 ${run.newWorks} · 更新 ${run.updatedWorks}" +
                    (run.reason?.let { r -> " · reason=$r" } ?: "") +
                    (if (run.remainingWindows > 0) " · 剩余窗口=${run.remainingWindows}" else "")
            }
        }
    }

    private fun parseIsoDate(raw: String, flag: String): String =
        runCatching { LocalDate.parse(raw).toString() }.getOrElse {
            fail(ErrorCode.INVALID_ARGUMENT, "$flag 日期格式无效：$raw（需要 YYYY-MM-DD）")
        }

    private fun resolvePreset(presets: List<SearchPreset>, id: String?, keyword: String?): SearchPreset =
        findPresetOrFail(presets, id, keyword) { code, msg -> fail(code, msg) }

    private fun fail(code: ErrorCode, message: String): Nothing {
        runtime.emit(PtiloResponse.failure(code, message), CliPresetResult.serializer()) { message }
        throw ProgramResult(code.exitCode)
    }
}

class PresetRankCommand : CliktCommand(name = "rank") {
    private val runtime by requireObject<CliRuntime>()
    private val presetId by option("--preset", help = "指定搜索预设 ID")
    private val queryKeyword by option("--query", "-k", help = "按预设名称或搜索词匹配目标预设")
    private val fromDate by option("--from", help = "筛选发布开始日期（YYYY-MM-DD）")
    private val toDate by option("--to", help = "筛选发布结束日期（YYYY-MM-DD）")
    private val sort by option("--sort", help = "排序方式").choice(
        "bookmarks" to PresetRankSort.BOOKMARKS,
        "views" to PresetRankSort.VIEWS,
        "published" to PresetRankSort.PUBLISHED,
        "rate" to PresetRankSort.RATE,
        "bookmark_growth" to PresetRankSort.BOOKMARK_GROWTH,
        "view_growth" to PresetRankSort.VIEW_GROWTH,
        "formula" to PresetRankSort.FORMULA
    ).default(PresetRankSort.BOOKMARKS)
    private val filterKeyword by option("--filter-keyword", help = "二次筛选：标题/作者/标签关键词（不修改预设）")
    private val contentType by option("--type", "--content-type", help = "二次筛选：作品类别 (all/illust_and_ugoira/illust/ugoira/manga)")
    private val ai by option("--ai", help = "二次筛选：AI 过滤 (all/exclude_ai/only_ai)")
    private val r18 by option("--r18", help = "二次筛选：R-18 过滤 (all/safe_only/r18_only)")
    private val ratio by option("--ratio", help = "二次筛选：画幅 (landscape/portrait/square)")
    private val resolution by option("--resolution", help = "二次筛选：清晰度 (above_3000/1000_2999/below_1000)")
    private val minBookmarks by option("--min-bookmarks", help = "二次筛选：最小收藏数").int()
    private val maxBookmarks by option("--max-bookmarks", help = "二次筛选：最大收藏数").int()
    private val hideBookmarked by option("--hide-bookmarked", help = "二次筛选：过滤已收藏作品").flag(default = false)
    private val limit by option("--limit", help = "返回条数（1–200）").int().default(50)
    private val offset by option("--offset", help = "偏移量").int().default(0)
    private val format by option("--format", help = "非 --json 模式下的输出格式").choice("text", "csv").default("text")

    override fun help(context: Context) = "查询或导出指定搜索预设的本地采集排行数据（支持基于已有结果的临时二次筛选）"

    override fun run() = runBlocking {
        val services = checkNotNull(runtime.presetCollection)
        if (presetId == null && queryKeyword == null) {
            fail(ErrorCode.INVALID_ARGUMENT, "请通过 --preset 或 --query 指定目标预设")
        }
        if (presetId != null && queryKeyword != null) {
            fail(ErrorCode.INVALID_ARGUMENT, "不能同时指定 --preset 和 --query")
        }
        val accountId = services.accounts.getActiveAccount()?.userId
            ?: fail(ErrorCode.UNAUTHORIZED, "请先登录 Pixiv")
        val settings = services.settings.load()
        val preset = findPresetOrFail(settings.searchPresets, presetId, queryKeyword) { code, msg ->
            fail(code, msg)
        }
        val parsedFrom = fromDate?.let {
            runCatching { LocalDate.parse(it).toString() }.getOrElse { fail(ErrorCode.INVALID_ARGUMENT, "--from 日期格式无效：$it") }
        }
        val parsedTo = toDate?.let {
            runCatching { LocalDate.parse(it).toString() }.getOrElse { fail(ErrorCode.INVALID_ARGUMENT, "--to 日期格式无效：$it") }
        }
        val revision = services.collector.activeRevision(preset)
            ?: fail(ErrorCode.UNAUTHORIZED, "请先登录 Pixiv")
        val secondaryFilter = LocalRankingSecondaryFilter(
            keyword = filterKeyword.orEmpty(),
            contentType = contentType?.let(::parseCliContentType) ?: IllustContentType.IllustAndMangaAndUgoira,
            aiMode = ai?.let(::parseCliAiMode) ?: ShaftAiMode.All,
            r18Mode = r18?.let(::parseCliR18Mode) ?: ShaftR18Mode.All,
            ratioPattern = ratio?.let(::parseCliRatioPattern),
            resolutionBucket = resolution?.let(::parseCliResolutionBucket),
            minBookmarks = minBookmarks,
            maxBookmarks = maxBookmarks,
            hideBookmarked = hideBookmarked
        )
        val safeLimit = limit.coerceIn(1, 200)
        val safeOffset = offset.coerceAtLeast(0)
        val rankQuery = PresetRankQuery(
            fromDay = parsedFrom,
            toDay = parsedTo,
            sort = sort,
            limit = safeLimit,
            offset = safeOffset
        )
        val totals = services.collector.repository.totals(accountId, revision.id, rankQuery)
        val now = currentTimeMillis()
        val (rows, filteredCount) = if (!secondaryFilter.isActive) {
            services.collector.repository.rank(accountId, revision.id, rankQuery, now) to null
        } else {
            val allMatched = mutableListOf<PresetRankRow>()
            var pageOffset = 0
            while (pageOffset < totals.count) {
                val batch = services.collector.repository.rank(
                    accountId, revision.id, rankQuery.copy(limit = 200, offset = pageOffset), now
                )
                if (batch.isEmpty()) break
                allMatched += batch.filter { secondaryFilter.matches(it.work, settings) }
                if (batch.size < 200) break
                pageOffset += batch.size
            }
            allMatched.drop(safeOffset).take(safeLimit) to allMatched.size.toLong()
        }
        val items = rows.mapIndexed { idx, row ->
            CliPresetRankItem(
                rank = safeOffset + idx + 1,
                id = row.work.id,
                title = row.work.title,
                authorId = row.work.authorId,
                author = row.work.author,
                publishedDay = row.work.publishedDay,
                bookmarks = row.work.bookmarks,
                views = row.work.views,
                score = row.score,
                tags = row.work.tags,
                type = row.work.type
            )
        }
        val result = CliPresetRankResult(
            presetId = preset.id,
            presetName = preset.name,
            query = preset.query,
            totalCount = totals.count,
            measuredCount = totals.measured,
            totalViews = totals.totalViews,
            rows = items,
            filteredCount = filteredCount
        )
        runtime.emit(PtiloResponse.success(result), CliPresetRankResult.serializer()) {
            if (format == "csv") {
                exportPresetRankingCsv(rows)
            } else {
                val filterSuffix = filteredCount?.let { " · 二次筛选命中 $it 篇" }.orEmpty()
                val header = "${preset.name}（${preset.query}） · 共 ${totals.count} 篇（已测 ${totals.measured} 篇，总浏览 ${totals.totalViews}）$filterSuffix"
                if (items.isEmpty()) "$header\n暂无匹配作品"
                else buildString {
                    appendLine(header)
                    items.forEach { item ->
                        val typeTag = when {
                            item.type.equals("ugoira", ignoreCase = true) -> " [动图]"
                            item.type.equals("manga", ignoreCase = true) -> " [漫画]"
                            else -> ""
                        }
                        appendLine("#${item.rank} [${item.id}]$typeTag ${item.title} · ${item.author} · 收藏 ${item.bookmarks ?: "—"} · 浏览 ${item.views ?: "—"} · ${item.publishedDay ?: "—"}")
                    }
                }.trimEnd()
            }
        }
    }

    private fun fail(code: ErrorCode, message: String): Nothing {
        runtime.emit(PtiloResponse.failure(code, message), CliPresetRankResult.serializer()) { message }
        throw ProgramResult(code.exitCode)
    }
}

private fun findPresetOrFail(
    presets: List<SearchPreset>,
    id: String?,
    keyword: String?,
    onFail: (ErrorCode, String) -> Nothing
): SearchPreset {
    if (id != null) {
        return presets.firstOrNull { it.id == id }
            ?: onFail(ErrorCode.NOT_FOUND, "找不到搜索预设：$id")
    }
    val needle = keyword!!.trim()
    if (needle.isEmpty()) onFail(ErrorCode.INVALID_ARGUMENT, "--query 不能为空")
    val exact = presets.filter { it.query.equals(needle, ignoreCase = true) || it.name.equals(needle, ignoreCase = true) }
    if (exact.size == 1) return exact.single()
    val matched = if (exact.size > 1) exact else presets.filter {
        it.query.contains(needle, ignoreCase = true) || it.name.contains(needle, ignoreCase = true)
    }
    return when (matched.size) {
        0 -> onFail(ErrorCode.NOT_FOUND, "找不到匹配「$needle」的搜索预设，请先运行 ptilo preset list 查看")
        1 -> matched.single()
        else -> {
            val candidates = matched.joinToString("；") { "${it.id}(${it.name}: ${it.query})" }
            onFail(ErrorCode.INVALID_ARGUMENT, "匹配到多个预设，请改用 --preset 指定：$candidates")
        }
    }
}
