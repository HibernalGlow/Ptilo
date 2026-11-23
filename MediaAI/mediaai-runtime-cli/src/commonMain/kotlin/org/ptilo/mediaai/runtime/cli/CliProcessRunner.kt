package org.ptilo.mediaai.runtime.cli

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.ptilo.mediaai.core.task.TaskProgress
import java.io.File
import kotlin.coroutines.coroutineContext

class CliProcessRunner {

    suspend fun execute(
        executable: File,
        arguments: List<String>,
        workingDir: File? = null,
        environment: Map<String, String> = emptyMap(),
        progressParser: ((String, (TaskProgress) -> Unit) -> Unit)? = null,
        onProgress: (TaskProgress) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(executable.exists() && executable.canExecute()) {
                "Executable not found or not executable: ${executable.absolutePath}"
            }

            val command = mutableListOf(executable.absolutePath).apply { addAll(arguments) }
            val pb = ProcessBuilder(command)
            if (workingDir != null) {
                pb.directory(workingDir)
            }
            pb.environment().putAll(environment)
            pb.redirectErrorStream(true)

            val process = pb.start()

            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    coroutineContext.ensureActive()
                    progressParser?.invoke(line, onProgress)
                }

                val exitCode = process.waitFor()
                if (exitCode != 0) {
                    throw IllegalStateException("Process ${executable.name} exited with non-zero code: $exitCode")
                }
                exitCode
            } catch (e: CancellationException) {
                process.destroyForcibly()
                throw e
            }
        }
    }
}
