package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.ptilo.core.contracts.PtiloResponse

class McpCommand : CliktCommand(name = "mcp") {
    override fun help(context: Context) = "MCP Server 适配层（复用核心 Use Cases）"
    override fun run() = Unit
}

class McpToolsCommand : CliktCommand(name = "tools") {
    private val rt by requireObject<CliRuntime>()
    override fun run() {
        val specs = rt.mcp.listToolSpecs().associate { it.name to "${it.cliEquivalent} — ${it.description}" }
        rt.emit(PtiloResponse.success(specs), MapSerializer(String.serializer(), String.serializer())) { map ->
            map.entries.joinToString("\n") { "${it.key}: ${it.value}" }
        }
    }
}
