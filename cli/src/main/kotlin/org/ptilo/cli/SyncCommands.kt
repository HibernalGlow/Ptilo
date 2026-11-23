package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.choice
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.SyncConflictPolicy
import org.ptilo.core.domain.SyncProviderType
import org.ptilo.core.domain.PresetCollectionSyncRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.infrastructure.sync.PtiloSyncCoordinator

@Serializable
data class CliSyncResult(
    val ok: Boolean,
    val provider: String,
    val direction: String,
    val message: String,
    val remoteRevision: String? = null,
    val timestamp: Long = 0L
)

/**
 * 立即执行一次云同步（设置 / 历史 / 稍后再看 / 屏蔽 / 搜索预设），
 * 复用桌面端同一份配置与同步凭据，输出合并摘要与覆盖/并入计数。
 */
class SyncCommand : CliktCommand(name = "sync") {
    private val runtime by requireObject<CliRuntime>()
    private val policyName by option("--policy", "-p", help = "冲突策略：merge（默认）/ local / remote")
        .choice("merge", "local", "remote")
    private val testOnly by option("--test", help = "只测试同步通道连接，不执行同步").flag(default = false)

    override fun help(context: Context) = "立即执行一次云同步（WebDAV / GitHub）并输出合并结果"

    override fun run() = runBlocking {
        val provider = runtime.storage ?: fail(ErrorCode.INTERNAL_ERROR, "当前运行环境未提供本地存储")
        val settings = provider.settingsRepository.load()
        if (settings.syncProvider == SyncProviderType.NONE) {
            fail(
                ErrorCode.INVALID_ARGUMENT,
                "尚未启用云同步：请先在桌面端设置中选择 WebDAV 或 GitHub 并填写同步凭据"
            )
        }
        val providerName = settings.syncProvider.name.lowercase()
        val coordinator = PtiloSyncCoordinator(
            settingsRepository = provider.settingsRepository,
            historyRepository = provider.historyRepository,
            watchLaterRepository = provider.watchLaterRepository,
            muteRepository = provider.muteRepository,
            accountRepository = provider.accountRepository,
            presetCollectionRepository = provider.presetCollectionRepository as? PresetCollectionSyncRepository
        )

        if (testOnly) {
            coordinator.testConnection(settings).fold(
                onSuccess = { message ->
                    emit(CliSyncResult(true, providerName, "TEST", message, timestamp = currentTimeMillis()))
                },
                onFailure = { error ->
                    fail(ErrorCode.INTERNAL_ERROR, "连接失败：${error.message ?: error::class.simpleName}")
                }
            )
            return@runBlocking
        }

        val override = when (policyName) {
            "local" -> SyncConflictPolicy.PREFER_LOCAL
            "remote" -> SyncConflictPolicy.PREFER_REMOTE
            else -> null
        }
        val (result, _) = coordinator.syncNow(settings, override)
        val data = CliSyncResult(
            ok = result.ok,
            provider = providerName,
            direction = result.direction.name.lowercase(),
            message = result.message,
            remoteRevision = result.remoteRevision,
            timestamp = result.timestamp
        )
        if (result.ok) {
            emit(data)
        } else {
            runtime.emit(
                PtiloResponse.failure<CliSyncResult>(ErrorCode.INTERNAL_ERROR, result.message),
                CliSyncResult.serializer()
            ) { it.message }
            throw ProgramResult(ErrorCode.INTERNAL_ERROR.exitCode)
        }
    }

    private fun emit(data: CliSyncResult) {
        runtime.emit(PtiloResponse.success(data), CliSyncResult.serializer()) { it.message }
    }

    private fun fail(code: ErrorCode, message: String): Nothing {
        runtime.emit(PtiloResponse.failure<CliSyncResult>(code, message), CliSyncResult.serializer()) { it.message }
        throw ProgramResult(code.exitCode)
    }
}
