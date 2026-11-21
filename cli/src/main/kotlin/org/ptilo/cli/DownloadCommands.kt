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
import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse

class DownloadCommand : CliktCommand(name = "download") {
    override fun help(context: Context) = "下载插画、画师作品、小说或作品简介"
    override fun run() = Unit
}

class DownloadIllustrationCommand : CliktCommand(name = "illustration") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    private val outputDir by option("--output", "-o", help = "保存目录")
    private val queueOnly by option("--queue-only", help = "仅写入队列返回 taskId，不立即执行").flag(default = false)

    override fun run() = runBlocking {
        val resp = rt.download.downloadIllustration(illustId, outputDir, executeNow = !queueOnly)
        rt.emit(resp, DownloadTaskDto.serializer()) { task ->
            "任务 ${task.taskId} [${task.state}] -> ${task.files.joinToString { "${it.path} (${it.sizeBytes}B)" }}"
        }
    }
}

class DownloadCaptionCommand : CliktCommand(name = "caption") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "作品 ID").long()
    private val outputDir by option("--output", "-o", help = "保存目录")

    override fun help(context: Context) = "将作品简介保存为 TXT"

    override fun run() = runBlocking {
        rt.emit(rt.download.exportIllustrationCaption(illustId, outputDir), FileOutputInfo.serializer()) {
            "已导出简介: ${it.path} (${it.sizeBytes} bytes)"
        }
    }
}

class DownloadUserCommand : CliktCommand(name = "user") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    private val all by option("--all", help = "批量下载画师作品").flag(default = false)
    private val limit by option("--limit").int().default(20)
    private val outputDir by option("--output", "-o", help = "保存目录")

    override fun run() = runBlocking {
        if (all && !rt.yes && rt.noInput) {
            rt.emit(
                PtiloResponse.failure<PagedResult<DownloadTaskDto>>(
                    code = ErrorCode.CONFIRMATION_REQUIRED,
                    message = "批量下载在 --no-input 模式下需要显式传入 --yes 确认"
                ),
                PagedResult.serializer(DownloadTaskDto.serializer())
            ) { "" }
            return@runBlocking
        }
        val resp = rt.download.downloadUserIllustrations(userId, limit, outputDir)
        rt.emit(resp, PagedResult.serializer(DownloadTaskDto.serializer())) { page ->
            "已处理 ${page.count} 个作品下载任务"
        }
    }
}

class DownloadNovelCommand : CliktCommand(name = "novel") {
    private val rt by requireObject<CliRuntime>()
    private val novelId by argument(help = "小说 ID").long()
    private val format by option("--format").default("txt")
    private val outputDir by option("--output", "-o")

    override fun run() = runBlocking {
        rt.emit(rt.pixiv.exportNovel(novelId, format, outputDir), FileOutputInfo.serializer()) {
            "已导出小说: ${it.path} (${it.format}, ${it.sizeBytes} bytes)"
        }
    }
}
