package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.ptilo.core.application.getFollowingUsers
import org.ptilo.core.contracts.BrowseHistoryDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.UserSummaryDto

class FeedCommand : CliktCommand(name = "feed") {
    override fun help(context: Context) = "查看首页排行、推荐、关注动态与浏览历史"
    override fun run() = Unit
}

class FeedHomeCommand : CliktCommand(name = "home") {
    override fun help(context: Context) = "获取首页排行榜或推荐动态 (支持全套 Shaft 榜单与历史日期回溯)"
    private val rt by requireObject<CliRuntime>()
    private val mode by option(
        "--mode",
        help = "排行榜模式 (day/week/month/day_manga/week_manga/month_manga/day_r18/day_male_r18/day_female_r18/week_r18/week_r18g/recommended)"
    ).default("day")
    private val date by option("--date", help = "指定历史榜单日期 (YYYY-MM-DD)")
    private val limit by option("--limit").int().default(20)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getHomeFeed(mode = mode, date = date, limit = limit, cursor = cursor), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ♥${it.totalBookmarks}" }
        }
    }
}

class FeedFollowingCommand : CliktCommand(name = "following") {
    override fun help(context: Context) = "获取关注画师的新作插画流"
    private val rt by requireObject<CliRuntime>()
    private val restrict by option("--restrict", help = "all/public/private").default("all")
    private val limit by option("--limit").int().default(20)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getFollowingFeed(restrict, limit, cursor), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ♥${it.totalBookmarks}" }
        }
    }
}

class FeedFollowingUsersCommand : CliktCommand(name = "following-users") {
    override fun help(context: Context) = "获取当前账号关注的画师/创作者列表"
    private val rt by requireObject<CliRuntime>()
    private val restrict by option("--restrict", help = "public/private").default("public")
    private val limit by option("--limit").int().default(30)
    private val offset by option("--offset").int().default(0)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        val resp = rt.pixiv.getFollowingUsers(
            restrict = restrict,
            limit = limit,
            offset = offset,
            cursor = cursor
        )
        rt.emit(resp, PagedResult.serializer(UserSummaryDto.serializer())) { page ->
            if (page.items.isEmpty()) "暂无关注的创作者"
            else page.items.joinToString("\n") { "UID ${it.id} | ${it.name} (@${it.account})" }
        }
    }
}

class FeedHistoryCommand : CliktCommand(name = "history") {
    override fun help(context: Context) = "查看本地浏览历史记录"
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(30)

    override fun run() {
        rt.emit(rt.pixiv.getBrowseHistory(limit), ListSerializer(BrowseHistoryDto.serializer())) { list ->
            if (list.isEmpty()) "暂无浏览历史"
            else list.joinToString("\n") { "[${it.workType}] #${it.workId} | ${it.title} | by ${it.authorName}" }
        }
    }
}
