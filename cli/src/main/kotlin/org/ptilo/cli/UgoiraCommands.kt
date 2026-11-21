package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.coroutines.runBlocking
import org.ptilo.core.application.exportUgoira
import org.ptilo.core.contracts.FileOutputInfo

class UgoiraCommand : CliktCommand(name = "ugoira") {
    override fun help(context: Context) = "Pixiv Ugoira 动图管理与导出"
    override fun run() = Unit
}

class UgoiraExportCommand : CliktCommand(name = "export") {
    override fun help(context: Context) = "下载并导出动图为动态 GIF 或原始帧 ZIP 包"
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "动图插画 ID").long()
    private val format by option("--format", help = "导出格式: gif, zip 或 webp").default("")
    private val outputDir by option("--output", "-o", help = "输出保存目录")

    override fun run() = runBlocking {
        val resp = rt.pixiv.exportUgoira(illustId, format, outputDir)
        rt.emit(resp, FileOutputInfo.serializer()) { file ->
            "已导出动图: ${file.path} (${file.format}, ${file.sizeBytes} bytes)"
        }
    }
}
