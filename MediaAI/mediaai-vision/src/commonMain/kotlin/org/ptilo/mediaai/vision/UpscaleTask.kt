package org.ptilo.mediaai.vision

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.mediaai.core.task.AITask
import org.ptilo.mediaai.core.task.TaskProgress
import org.ptilo.mediaai.models.UpscaleModel
import org.ptilo.mediaai.runtime.cli.BinaryResolver
import org.ptilo.mediaai.runtime.cli.CliProcessRunner
import org.ptilo.mediaai.runtime.cli.NcnnProgressParser
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

class UpscaleTask(
    override val id: String,
    private val inputFile: File,
    private val outputFile: File,
    private val model: UpscaleModel = UpscaleModel.REAL_ESRGAN,
    private val modelDir: File,
    private val binDir: File? = null
) : AITask<File> {
    override val name: String = "Upscale (${model.displayName})"

    private val runner = CliProcessRunner()

    companion object {
        fun md5(file: File): String {
            val digest = MessageDigest.getInstance("MD5")
            FileInputStream(file).use { fis ->
                val buf = ByteArray(16384)
                var n: Int
                while (fis.read(buf).also { n = it } != -1) {
                    digest.update(buf, 0, n)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    override suspend fun execute(onProgress: (TaskProgress) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (outputFile.exists() && outputFile.length() > 0) {
                onProgress(TaskProgress(1f, 1f, "Cache hit"))
                return@runCatching outputFile
            }

            val executable = BinaryResolver.resolveNcnnExecutable(binDir, "realsr")
                ?: BinaryResolver.resolveNcnnExecutable(binDir, "realcugan")
                ?: throw IllegalStateException("Could not resolve NCNN upscale binary (${model.executableName})")

            val effectiveModelDir = File(modelDir, model.assetDir).takeIf { it.isDirectory } ?: modelDir
            val args = mutableListOf(
                "-i", inputFile.absolutePath,
                "-o", outputFile.absolutePath,
                "-m", effectiveModelDir.absolutePath,
                "-t", "64",
                "-g", "0"
            ).apply { addAll(model.extraArgs) }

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
                throw IllegalStateException("Upscale failed: output file not created")
            }
            outputFile
        }
    }
}
