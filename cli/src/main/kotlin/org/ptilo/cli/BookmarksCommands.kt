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

class BookmarksCommand : CliktCommand(name = "bookmarks") {
    override fun help(context: Context) = "管理 Pixiv 收藏"
    override fun run() = Unit
}

class BookmarksListCommand : CliktCommand(name = "list") {
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(20)
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.listBookmarks(limit), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName}" }
        }
    }
}

class BookmarksAddCommand : CliktCommand(name = "add") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    private val restrict by option("--restrict").default("public")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.addBookmark(illustId, restrict), MapSerializer(String.serializer(), String.serializer())) {
            "已收藏插画 #$illustId ($restrict)"
        }
    }
}

class BookmarksRemoveCommand : CliktCommand(name = "remove") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.removeBookmark(illustId), MapSerializer(String.serializer(), String.serializer())) {
            "已取消收藏插画 #$illustId"
        }
    }
}
