package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.NovelReadDto

class NovelCommand : CliktCommand(name = "novel") {
    override fun help(context: Context) = "阅读与导出 Pixiv 小说"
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
