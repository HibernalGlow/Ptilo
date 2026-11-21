package org.ptilo.infrastructure.network.shaft

import java.io.File
import java.util.concurrent.TimeUnit

/** Find a real HTTP/3 build, including Homebrew when macOS's system curl lacks it. */
internal object CurlHttp3Runtime {
    val executable: String? by lazy {
        val override = System.getProperty("ptilo.curl.path") ?: System.getenv("PTILO_CURL")
        findExecutable(if (!override.isNullOrBlank()) listOf(override) else listOf(
            "curl", "/opt/homebrew/opt/curl/bin/curl", "/usr/local/opt/curl/bin/curl", "curl.exe"
        ))
    }

    fun findExecutable(candidates: List<String>): String? = candidates.firstOrNull { candidate ->
        val output = File.createTempFile("ptilo-curl-version-", ".txt")
        try {
            val process = ProcessBuilder(candidate, "--disable", "--version")
                .redirectErrorStream(true).redirectOutput(output).start()
            try {
                process.waitFor(2, TimeUnit.SECONDS) && process.exitValue() == 0 &&
                    output.length() < 64 * 1024 && output.readLines().any { line ->
                        line.startsWith("Features:") && line.split(Regex("\\s+")).contains("HTTP3")
                    }
            } finally {
                process.destroyForcibly()
            }
        } catch (_: Exception) {
            false
        } finally {
            output.delete()
        }
    }
}
