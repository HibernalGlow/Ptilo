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
import org.ptilo.core.application.addWatchLater
import org.ptilo.core.application.listWatchLater
import org.ptilo.core.application.removeWatchLater
import org.ptilo.core.contracts.WatchLaterEntryDto

class WatchLaterCommand : CliktCommand(name = "watchlater") {
    override fun help(context: Context) = "本地稍后再看 (Watch Later) 队列管理"
    override fun run() = Unit
}

class WatchLaterListCommand : CliktCommand(name = "list") {
    override fun help(context: Context) = "列出本地稍后再看队列中的作品"
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(50)
    private val offset by option("--offset").int().default(0)

    override fun run() {
        val resp = rt.pixiv.listWatchLater(limit, offset)
        rt.emit(resp, ListSerializer(WatchLaterEntryDto.serializer())) { list ->
            if (list.isEmpty()) "稍后再看列表为空"
            else list.joinToString("\n") { "[${it.workType}] #${it.workId} ${it.title} by ${it.authorName}" }
        }
    }
}

class WatchLaterAddCommand : CliktCommand(name = "add") {
    override fun help(context: Context) = "将作品加入稍后再看队列"
    private val rt by requireObject<CliRuntime>()
    private val workId by argument(help = "作品 ID").long()
    private val type by option("--type", help = "作品类型 (illust 或 novel)").default("illust")

    override fun run() = runBlocking {
        // 尝试自动补全作品元数据（如作品名与作者）
        var title = ""
        var author = ""
        var cover = ""
        if (type == "illust") {
            val illustDetail = runCatching { rt.pixiv.getIllustrationInfo(workId) }.getOrNull()
            illustDetail?.data?.let {
                title = it.title
                author = it.authorName
                cover = it.previewUrl
            }
        }
        val resp = rt.pixiv.addWatchLater(
            workId = workId,
            workType = type,
            title = title,
            authorName = author,
            coverUrl = cover
        )
        rt.emit(resp, MapSerializer(String.serializer(), String.serializer())) {
            "已添加至稍后再看: [$type] #$workId ${if (title.isNotBlank()) "($title)" else ""}".trimEnd()
        }
    }
}

class WatchLaterRemoveCommand : CliktCommand(name = "remove") {
    override fun help(context: Context) = "从稍后再看队列中移除作品"
    private val rt by requireObject<CliRuntime>()
    private val workId by argument(help = "作品 ID").long()
    private val type by option("--type", help = "作品类型 (illust 或 novel)").default("illust")

    override fun run() {
        val resp = rt.pixiv.removeWatchLater(workId, type)
        rt.emit(resp, MapSerializer(String.serializer(), String.serializer())) {
            "已从稍后再看移除: [$type] #$workId"
        }
    }
}
