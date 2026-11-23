package org.ptilo.cli

import com.github.ajalt.clikt.core.ProgramResult
import kotlinx.serialization.KSerializer
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.ExitCodes
import org.ptilo.core.contracts.PtiloJson
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.infrastructure.storage.PtiloStorageProvider
import org.ptilo.mcp.PtiloMcpToolRegistry
import org.ptilo.plugins.host.PtiloPluginHost

data class CliRuntime(
    val jsonOutput: Boolean,
    val quiet: Boolean,
    val noInput: Boolean,
    val yes: Boolean,
    val auth: AuthUseCases,
    val pixiv: PixivUseCases,
    val download: DownloadAndTaskUseCases,
    val settings: SettingsUseCases,
    val mcp: PtiloMcpToolRegistry,
    val storage: PtiloStorageProvider? = null,
    val pluginHostProvider: () -> PtiloPluginHost = { error("PluginHost 未配置") },
    val presetCollection: CliPresetCollection? = null,
    val startedAtNanos: Long = System.nanoTime(),
    /** Output sink provided by Clikt so tests can capture stdout/stderr via `command.test(...)`. */
    val echo: (String, Boolean) -> Unit
) {
    fun <T> emit(response: PtiloResponse<T>, dataSerializer: KSerializer<T>, humanSummary: (T) -> String) {
        val elapsedMs = ((System.nanoTime() - startedAtNanos) / 1_000_000L).coerceAtLeast(1L)
        val effectiveResponse = if (response.meta == null || response.meta!!.durationMs <= 0L) {
            response.copy(
                meta = (response.meta ?: org.ptilo.core.contracts.PtiloMeta()).copy(durationMs = elapsedMs)
            )
        } else {
            response
        }
        if (jsonOutput) {
            val encoded = PtiloJson.instance.encodeToString(PtiloResponse.serializer(dataSerializer), effectiveResponse)
            echo(encoded, false)
        } else if (effectiveResponse.data != null) {
            if (!quiet) echo(humanSummary(effectiveResponse.data!!), effectiveResponse.error != null)
            effectiveResponse.error?.let { err ->
                echo("[${err.code}] ${err.message}", true)
            }
        } else {
            val err = effectiveResponse.error
            echo("[${err?.code ?: ErrorCode.INTERNAL_ERROR}] ${err?.message ?: "未知错误"}", true)
        }
        val exitCode = if (effectiveResponse.ok) ExitCodes.SUCCESS else (effectiveResponse.error?.code?.exitCode ?: ExitCodes.INTERNAL_ERROR)
        if (exitCode != ExitCodes.SUCCESS) {
            throw ProgramResult(exitCode)
        }
    }
}

/**
 * 支持单次命令通过 `--account <uid>` 指定目标账号运行，不篡改全局默认活跃账号（适合多账号并发与 Agent 编排）。
 */
class ScopedAccountRepository(
    private val delegate: AccountRepository,
    private val targetUserId: Long
) : AccountRepository by delegate {
    override fun getActiveAccount(): AccountSession? =
        delegate.getAllAccounts().firstOrNull { it.userId == targetUserId }
}
