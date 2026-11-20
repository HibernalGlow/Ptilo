package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult

class NovelCommand : CliktCommand(name = "novel") {
    override fun help(context: Context) = "阅读、浏览榜单与导出 Pixiv 小说"
    override fun run() = Unit
}

class NovelReadCommand : CliktCommand(name = "read") {
    private val rt by requireObject<CliRuntime>()
    private val novelId by argument(help = "小说 ID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.readNovel(novelId), NovelReadDto.serializer()) {
            "${it.title} — ${it.authorName}\n\n${it.text}"
        }
    }
}

class NovelExportCommand : CliktCommand(name = "export") {
    private val rt by requireObject<CliRuntime>()
    private val novelId by argument(help = "小说 ID").long()
    private val format by option("--format").default("txt")
    private val outputDir by option("--output", "-o")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.exportNovel(novelId, format, outputDir), FileOutputInfo.serializer()) {
            "已导出: ${it.path} (${it.sizeBytes} bytes)"
        }
    }
}

class NovelRecommendedCommand : CliktCommand(name = "recommended") {
    override fun help(context: Context) = "获取推荐小说 (Shaft /v1/novel/recommended)"
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(20)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getRecommendedNovels(limit = limit, cursor = cursor), PagedResult.serializer(NovelSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ${it.textLength}字 | ♥${it.totalBookmarks}" }
        }
    }
}

class NovelNewCommand : CliktCommand(name = "new") {
    override fun help(context: Context) = "获取最新小说 (Shaft /v1/novel/new)"
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(20)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getNewNovels(limit = limit, cursor = cursor), PagedResult.serializer(NovelSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ${it.textLength}字 | ♥${it.totalBookmarks}" }
        }
    }
}

class NovelRankingCommand : CliktCommand(name = "ranking") {
    override fun help(context: Context) = "获取小说排行榜 (Shaft /v1/novel/ranking)"
    private val rt by requireObject<CliRuntime>()
    private val mode by option("--mode", help = "day/week/day_male/day_female/week_rookie").default("day")
    private val date by option("--date", help = "YYYY-MM-DD")
    private val limit by option("--limit").int().default(20)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getNovelRanking(mode = mode, date = date, limit = limit, cursor = cursor), PagedResult.serializer(NovelSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ${it.textLength}字 | ♥${it.totalBookmarks}" }
        }
    }
}

class NovelFollowingCommand : CliktCommand(name = "following") {
    override fun help(context: Context) = "获取关注画师的小说动态 (Shaft /v1/novel/follow)"
    private val rt by requireObject<CliRuntime>()
    private val restrict by option("--restrict", help = "all/public/private").default("all")
    private val limit by option("--limit").int().default(20)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getFollowingNovels(restrict = restrict, limit = limit, cursor = cursor), PagedResult.serializer(NovelSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ${it.textLength}字 | ♥${it.totalBookmarks}" }
        }
    }
}
