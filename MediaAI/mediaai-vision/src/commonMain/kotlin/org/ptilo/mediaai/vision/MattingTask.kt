package org.ptilo.mediaai.vision

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.mediaai.core.task.AITask
import org.ptilo.mediaai.core.task.TaskProgress
import org.ptilo.mediaai.models.RembgModel
import org.ptilo.mediaai.runtime.cli.BinaryResolver
import org.ptilo.mediaai.runtime.cli.CliProcessRunner
import org.ptilo.mediaai.runtime.cli.NcnnProgressParser
import java.io.File

class MattingTask(
    override val id: String,
    private val inputFile: File,
    private val outputFile: File,
    private val model: RembgModel = RembgModel.U2NETP,
    private val modelDir: File,
    private val binDir: File? = null
) : AITask<File> {
    override val name: String = "Matting (${model.displayName})"

    private val runner = CliProcessRunner()

    override suspend fun execute(onProgress: (TaskProgress) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (outputFile.exists() && outputFile.length() > 0) {
                onProgress(TaskProgress(1f, 1f, "Cache hit"))
                return@runCatching outputFile
            }

            val executable = BinaryResolver.resolveNcnnExecutable(binDir, "rembg")
                ?: throw IllegalStateException("Could not resolve NCNN rembg binary (librembg_ncnn.so)")

            val effectiveModelDir = File(modelDir, model.assetDir).takeIf { it.isDirectory } ?: modelDir
            val args = listOf(
                "-i", inputFile.absolutePath,
                "-o", outputFile.absolutePath,
                "-m", effectiveModelDir.absolutePath,
                "-p", model.profileArg,
                "-g", "0"
            )

            val env = mutableMapOf<String, String>()
            binDir?.let { env["LD_LIBRARY_PATH"] = it.absolutePath }

            outputFile.parentFile?.mkdirs()

            val result = runner.execute(
                executable = executable,
                arguments = args,
                environment = env,
                progressParser = { line, cb ->
                    NcnnProgressParser.parseLine(line, 100, cb)
                },
                onProgress = onProgress
            )

            result.getOrThrow()
            if (!outputFile.exists() || outputFile.length() == 0L) {
                throw IllegalStateException("Matting failed: output file not created")
            }
            outputFile
        }
    }
}
