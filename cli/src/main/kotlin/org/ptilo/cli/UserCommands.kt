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
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.UserDetailDto

class UserCommand : CliktCommand(name = "user") {
    override fun help(context: Context) = "查看画师主页、作品、收藏及关注/取关"
    override fun run() = Unit
}

class UserInfoCommand : CliktCommand(name = "info") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getUserProfile(userId), UserDetailDto.serializer()) {
            "UID ${it.id} | ${it.name} (@${it.account}) | 插画 ${it.totalIllusts} | 关注 ${it.totalFollowUsers} | ${if (it.isFollowed) "已关注" else "未关注"}"
        }
    }
}

class UserWorksCommand : CliktCommand(name = "works") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    private val limit by option("--limit").int().default(20)
    private val cursor by option("--cursor")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getUserIllustrations(userId, limit, cursor), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | ♥${it.totalBookmarks} | ${it.pageCount}P" }
        }
    }
}

class UserBookmarksCommand : CliktCommand(name = "bookmarks") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    private val limit by option("--limit").int().default(20)
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getUserBookmarks(userId, limit), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName}" }
        }
    }
}

class UserFollowCommand : CliktCommand(name = "follow") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    private val restrict by option("--restrict", help = "public/private").default("public")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.followUser(userId, restrict), MapSerializer(String.serializer(), String.serializer())) {
            "已关注画师 UID=$userId ($restrict)"
        }
    }
}

class UserUnfollowCommand : CliktCommand(name = "unfollow") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.unfollowUser(userId), MapSerializer(String.serializer(), String.serializer())) {
            "已取消关注画师 UID=$userId"
        }
    }
}
