package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.optional
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.PagedResult

class TasksCommand : CliktCommand(name = "tasks") {
    override fun help(context: Context) = "查询与管理 GUI/CLI 共享下载任务"
    override fun run() = Unit
}

class TasksListCommand : CliktCommand(name = "list") {
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(50)
    private val offset by option("--offset").int().default(0)
    override fun run() {
        rt.emit(rt.download.listTasks(limit, offset), PagedResult.serializer(DownloadTaskDto.serializer())) { page ->
            if (page.items.isEmpty()) "当前无任务"
            else page.items.joinToString("\n") { "${it.taskId} | [${it.state}] | #${it.workId} ${it.title} (${it.downloadedBytes}/${it.totalBytes}B)" }
        }
    }
}

class TasksStatusCommand : CliktCommand(name = "status") {
    private val rt by requireObject<CliRuntime>()
    private val taskId by argument(help = "任务 ID")
    override fun run() {
        rt.emit(rt.download.getTaskStatus(taskId), DownloadTaskDto.serializer()) {
            "${it.taskId} [${it.state}] #${it.workId} ${it.title} (${it.downloadedBytes}/${it.totalBytes}B)"
        }
    }
}

class TasksCancelCommand : CliktCommand(name = "cancel") {
    private val rt by requireObject<CliRuntime>()
    private val taskId by argument(help = "任务 ID")
    override fun run() {
        rt.emit(rt.download.cancelTask(taskId), DownloadTaskDto.serializer()) {
            "任务 ${it.taskId} 状态已更新为 ${it.state}"
        }
    }
}

class TasksRetryCommand : CliktCommand(name = "retry") {
    override fun help(context: Context) = "重试指定或全部失败/已取消的下载任务"
    private val rt by requireObject<CliRuntime>()
    private val taskId by argument(help = "任务 ID（留空则重试全部失败任务）").optional()

    override fun run() = runBlocking {
        rt.emit(rt.download.retryTask(taskId), ListSerializer(DownloadTaskDto.serializer())) { list ->
            if (list.isEmpty()) "无需要重试的任务"
            else list.joinToString("\n") { "已重试任务: ${it.taskId} [${it.state}] #${it.workId} ${it.title}" }
        }
    }
}
