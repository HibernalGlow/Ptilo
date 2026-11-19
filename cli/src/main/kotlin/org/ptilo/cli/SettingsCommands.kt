package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloResponse
import java.io.File

class SettingsCommand : CliktCommand(name = "settings") {
    override fun help(context: Context) = "读取、修改、导入/导出 Shaft 兼容设置及网络诊断"
    override fun run() = Unit
}

class SettingsGetCommand : CliktCommand(name = "get") {
    private val rt by requireObject<CliRuntime>()
    private val key by argument(help = "配置键，例如 network.imageHostMode")
    override fun run() {
        rt.emit(rt.settings.get(key), MapSerializer(String.serializer(), String.serializer())) {
            "${it["key"]} = ${it["value"]}"
        }
    }
}

class SettingsSetCommand : CliktCommand(name = "set") {
    private val rt by requireObject<CliRuntime>()
    private val key by argument(help = "配置键")
    private val value by argument(help = "配置值")
    override fun run() {
        rt.emit(rt.settings.set(key, value), MapSerializer(String.serializer(), String.serializer())) {
            "已更新 ${it["key"]} = ${it["value"]}"
        }
    }
}

class SettingsExportCommand : CliktCommand(name = "export") {
    private val rt by requireObject<CliRuntime>()
    override fun run() {
        rt.emit(rt.settings.exportJson(), MapSerializer(String.serializer(), String.serializer())) {
            it["json"].orEmpty()
        }
    }
}

class SettingsImportCommand : CliktCommand(name = "import") {
    private val rt by requireObject<CliRuntime>()
    private val filePath by argument(help = "Shaft Settings JSON 文件路径")
    override fun run() {
        val file = File(filePath)
        if (!file.exists()) {
            rt.emit(
                PtiloResponse.failure<Map<String, Int>>(ErrorCode.NOT_FOUND, "文件不存在: $filePath"),
                MapSerializer(String.serializer(), Int.serializer())
            ) { "" }
            return
        }
        rt.emit(rt.settings.importJson(file.readText()), MapSerializer(String.serializer(), Int.serializer())) {
            "导入完成：保留扩展字段 ${it["preservedUnknownFields"]} 个，剔除敏感凭据 ${it["strippedSensitiveKeys"]} 个"
        }
    }
}

class SettingsDiagnosticsCommand : CliktCommand(name = "diagnostics") {
    private val rt by requireObject<CliRuntime>()
    override fun run() = runBlocking {
        rt.emit(rt.settings.runDiagnostics(), DiagnosticReportDto.serializer()) { report ->
            report.items.joinToString("\n") { "${if (it.success) "[OK]" else "[FAIL]"} ${it.name}: ${it.message}" }
        }
    }
}
