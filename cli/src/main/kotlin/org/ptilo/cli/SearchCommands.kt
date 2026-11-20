package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType

class SearchCommand : CliktCommand(name = "search") {
    override fun help(context: Context) = "搜索插画、小说或画师"
    override fun run() = Unit
}

class SearchIllustrationsCommand : CliktCommand(name = "illustrations") {
    private val rt by requireObject<CliRuntime>()
    private val keyword by argument(help = "搜索关键词")
    private val sort by option("--sort", help = "排序 (DATE_DESC/DATE_ASC/POPULAR_DESC/POPULAR_MALE_DESC/POPULAR_FEMALE_DESC/BOOKMARK_DESC)")
    private val ai by option("--ai", help = "AI 过滤 (DO_NOT_FILTER/HIDE_AI/SHOW_ONLY_AI)")
    private val r18 by option("--r18", help = "R-18 过滤 (ALL/SAFE_ONLY/R18_ONLY)")
    private val size by option("--size", help = "尺寸过滤 (ALL/MEDIUM_OR_ABOVE/LARGE_ONLY/LANDSCAPE/PORTRAIT)")
    private val limit by option("--limit").int().default(20)
    private val offset by option("--offset").int().default(0)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        val sortEnum = sort?.let { v -> SearchSortType.entries.find { it.name.equals(v, true) } }
        val aiEnum = ai?.let { v -> AiFilterMode.entries.find { it.name.equals(v, true) } }
        val r18Enum = r18?.let { v -> R18FilterMode.entries.find { it.name.equals(v, true) } }
        val sizeEnum = size?.let { v -> SearchSizeFilter.entries.find { it.name.equals(v, true) } }

        val resp = rt.pixiv.searchIllustrations(
            query = keyword,
            sort = sortEnum,
            aiFilter = aiEnum,
            r18Filter = r18Enum,
            sizeFilter = sizeEnum,
            limit = limit,
            offset = offset,
            cursor = cursor
        )
        rt.emit(resp, PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ♥${it.totalBookmarks} | ${it.pageCount}P" }
        }
    }
}

class SearchNovelsCommand : CliktCommand(name = "novels") {
    private val rt by requireObject<CliRuntime>()
    private val keyword by argument(help = "搜索关键词")
    private val limit by option("--limit").int().default(20)
    private val offset by option("--offset").int().default(0)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        val resp = rt.pixiv.searchNovels(keyword, limit = limit, offset = offset, cursor = cursor)
        rt.emit(resp, PagedResult.serializer(NovelSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ${it.textLength}字" }
        }
    }
}

class SearchUsersCommand : CliktCommand(name = "users") {
    private val rt by requireObject<CliRuntime>()
    private val keyword by argument(help = "画师关键词")
    private val limit by option("--limit").int().default(20)
    private val offset by option("--offset").int().default(0)

    override fun run() = runBlocking {
        val resp = rt.pixiv.searchUsers(keyword, limit, offset)
        rt.emit(resp, PagedResult.serializer(UserSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "UID ${it.id} | ${it.name} (@${it.account})" }
        }
    }
}

class SearchTrendingCommand : CliktCommand(name = "trending") {
    override fun help(context: Context) = "获取 Pixiv 热门标签趋势"
    private val rt by requireObject<CliRuntime>()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getTrendingTags(), ListSerializer(TrendingTagDto.serializer())) { list ->
            list.joinToString("\n") { t -> t.translatedName?.let { "${t.tag} ($it)" } ?: t.tag }
        }
    }
}
