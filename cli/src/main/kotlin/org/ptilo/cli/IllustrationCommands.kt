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
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult

class IllustrationCommand : CliktCommand(name = "illustration") {
    override fun help(context: Context) = "查询插画详情、相关作品与评论"
    override fun run() = Unit
}

class IllustrationInfoCommand : CliktCommand(name = "info") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getIllustrationInfo(illustId), IllustSummaryDto.serializer()) {
            "#${it.id} ${it.title} — ${it.authorName} (${it.width}x${it.height}, ${it.pageCount}P, ♥${it.totalBookmarks})"
        }
    }
}

class IllustrationRelatedCommand : CliktCommand(name = "related") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    private val limit by option("--limit").int().default(12)
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getRelatedIllustrations(illustId, limit), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ♥${it.totalBookmarks}" }
        }
    }
}

class IllustrationCommentsCommand : CliktCommand(name = "comments") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getIllustComments(illustId), ListSerializer(IllustCommentDto.serializer())) { list ->
            if (list.isEmpty()) "暂无评论"
            else list.joinToString("\n") { "${it.userName}: ${it.comment}" }
        }
    }
}

class IllustrationCommentAddCommand : CliktCommand(name = "comment") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    private val text by argument(help = "评论内容")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.postIllustComment(illustId, text), MapSerializer(String.serializer(), String.serializer())) {
            "已对作品 #$illustId 发表评论"
        }
    }
}
