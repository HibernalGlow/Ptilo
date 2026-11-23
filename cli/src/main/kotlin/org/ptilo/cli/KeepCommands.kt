package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.long
import org.ptilo.core.application.addToKeep
import org.ptilo.core.application.getKeptArtworks
import org.ptilo.core.application.isKept
import org.ptilo.core.application.removeFromKeep
import org.ptilo.core.application.toggleKeep
import org.ptilo.core.contracts.KeepEntryDto
import org.ptilo.core.contracts.KeepStatusDto
import org.ptilo.core.contracts.PagedResult

class KeepCommand : CliktCommand(name = "keep") {
    override fun help(context: Context) = "本地留存 (Keep) 作品管理（独立于官方收藏与稍后再看）"
    override fun run() = Unit
}

class KeepListCommand : CliktCommand(name = "list") {
    override fun help(context: Context) = "分页获取本地留存作品列表"
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(50)
    private val offset by option("--offset").int().default(0)
    private val asc by option("--asc", help = "按加入时间正序排列").flag(default = false)

    override fun run() {
        val resp = rt.pixiv.getKeptArtworks(limit = limit, offset = offset, ascending = asc)
        rt.emit(resp, PagedResult.serializer(KeepEntryDto.serializer())) { page ->
            if (page.items.isEmpty()) "本地留存列表为空"
            else page.items.joinToString("\n") { "artworkId=${it.artworkId} createdAt=${it.createdAt}" }
        }
    }
}

class KeepAddCommand : CliktCommand(name = "add") {
    override fun help(context: Context) = "将作品加入本地留存（幂等）"
    private val rt by requireObject<CliRuntime>()
    private val artworkId by argument(help = "Pixiv 作品 ID").long()

    override fun run() {
        val resp = rt.pixiv.addToKeep(artworkId)
        rt.emit(resp, KeepStatusDto.serializer()) { status ->
            "已加入本地留存: artworkId=${status.artworkId} kept=${status.kept}"
        }
    }
}

class KeepRemoveCommand : CliktCommand(name = "remove") {
    override fun help(context: Context) = "将作品从本地留存移除"
    private val rt by requireObject<CliRuntime>()
    private val artworkId by argument(help = "Pixiv 作品 ID").long()

    override fun run() {
        val resp = rt.pixiv.removeFromKeep(artworkId)
        rt.emit(resp, KeepStatusDto.serializer()) { status ->
            "已取消本地留存: artworkId=${status.artworkId} kept=${status.kept}"
        }
    }
}

class KeepToggleCommand : CliktCommand(name = "toggle") {
    override fun help(context: Context) = "切换作品本地留存状态"
    private val rt by requireObject<CliRuntime>()
    private val artworkId by argument(help = "Pixiv 作品 ID").long()

    override fun run() {
        val resp = rt.pixiv.toggleKeep(artworkId)
        rt.emit(resp, KeepStatusDto.serializer()) { status ->
            "artworkId=${status.artworkId} kept=${status.kept}"
        }
    }
}

class KeepStatusCommand : CliktCommand(name = "status") {
    override fun help(context: Context) = "查询指定作品是否已加入本地留存"
    private val rt by requireObject<CliRuntime>()
    private val artworkId by argument(help = "Pixiv 作品 ID").long()

    override fun run() {
        val resp = rt.pixiv.isKept(artworkId)
        rt.emit(resp, KeepStatusDto.serializer()) { status ->
            "artworkId=${status.artworkId} kept=${status.kept}"
        }
    }
}
