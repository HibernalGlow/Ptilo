package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import org.ptilo.core.application.PresetCollectionScheduler
import org.ptilo.core.application.PresetCollectorUseCases
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloError
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.*

class CliPresetCollection(val collector: PresetCollectorUseCases, val scheduler: PresetCollectionScheduler,
                          val accounts: AccountRepository, val settings: SettingsRepository)

@Serializable
data class CliPresetRun(val id: String, val mode: PresetCollectionMode, val status: PresetRunStatus,
                        val pages: Int, val newWorks: Int, val updatedWorks: Int, val reason: String?, val retryAt: Long?)

@Serializable
data class CliPresetResult(val outcome: String, val runs: List<CliPresetRun>)

class PresetCommand : CliktCommand(name = "preset") {
    override fun help(context: Context) = "搜索预设的本地采集"
    override fun run() = Unit
}

class PresetCollectCommand : CliktCommand(name = "collect") {
    private val runtime by requireObject<CliRuntime>()
    private val presetId by option("--preset", help = "指定搜索预设 ID，按手动触发处理")
    private val mode by option("--mode").choice("incremental" to PresetCollectionMode.INCREMENTAL, "refresh" to PresetCollectionMode.SNAPSHOT_REFRESH)
    override fun help(context: Context) = "续跑或启动预设采集；不指定预设时只处理到期的自动采集"

    override fun run() = runBlocking {
        val services = checkNotNull(runtime.presetCollection)
        val id = presetId
        if (services.accounts.getActiveAccount() == null && id != null) fail(ErrorCode.UNAUTHORIZED, "请先登录 Pixiv")
        val runs = if (id == null) services.scheduler.runDue(PresetCollectionTrigger.CLI, mode = mode)
        else {
            val preset = services.settings.load().searchPresets.firstOrNull { it.id == id }
                ?: fail(ErrorCode.NOT_FOUND, "找不到搜索预设：$id")
            listOfNotNull(services.collector.collect(preset, mode ?: PresetCollectionMode.INCREMENTAL, PresetCollectionTrigger.MANUAL, resume = true))
        }
        val outcome = when {
            runs.isEmpty() -> "no_due_work"
            runs.all { it.status == PresetRunStatus.COMPLETED } -> "completed"
            else -> "partial"
        }
        val result = CliPresetResult(outcome, runs.map { CliPresetRun(it.id, it.mode, it.status, it.pages, it.newWorks, it.updatedWorks, it.reason, it.retryAt) })
        val response = if (outcome == "partial") {
            // Keep the run details in JSON while making the process outcome non-success.
            PtiloResponse(
                ok = false,
                data = result,
                error = PtiloError(ErrorCode.NETWORK_ERROR, "预设采集未完整完成", retryable = true)
            )
        } else PtiloResponse.success(result)
        runtime.emit(response, CliPresetResult.serializer()) {
            if (it.runs.isEmpty()) "没有到期的预设采集" else it.runs.joinToString("\n") { run -> "${run.id}: ${run.status} · ${run.pages} 页 · 新增 ${run.newWorks} · 更新 ${run.updatedWorks}" }
        }
    }

    private fun fail(code: ErrorCode, message: String): Nothing {
        runtime.emit(PtiloResponse.failure(code, message), CliPresetResult.serializer()) { message }
        throw ProgramResult(code.exitCode)
    }
}
