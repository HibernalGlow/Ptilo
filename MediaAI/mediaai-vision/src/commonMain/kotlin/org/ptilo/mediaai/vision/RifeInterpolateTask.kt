package org.ptilo.mediaai.vision

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.mediaai.core.task.AITask
import org.ptilo.mediaai.core.task.TaskProgress
import org.ptilo.mediaai.models.RifeModel
import org.ptilo.mediaai.runtime.cli.BinaryResolver
import org.ptilo.mediaai.runtime.cli.CliProcessRunner
import java.io.File

class RifeInterpolateTask(
    override val id: String,
    private val framesDir: File,
    private val outputFramesDir: File,
    private val multiplier: Int = 2,
    private val model: RifeModel = RifeModel.RIFE_V4_6,
    private val modelDir: File,
    private val binDir: File? = null
) : AITask<File> {
    override val name: String = "RIFE Interpolation (${multiplier}x)"

    private val runner = CliProcessRunner()

    override suspend fun execute(onProgress: (TaskProgress) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(framesDir.isDirectory) { "framesDir must be a directory" }
            val inputFiles = framesDir.listFiles()?.filter { it.isFile && (it.name.endsWith(".png") || it.name.endsWith(".jpg")) }
                ?.sortedBy { it.name }
                ?: throw IllegalStateException("No frames found in ${framesDir.absolutePath}")

            val n = inputFiles.size
            if (n < 2) throw IllegalStateException("At least 2 frames required for interpolation")

            val targetCount = n * multiplier
            outputFramesDir.mkdirs()

            val executable = BinaryResolver.resolveNcnnExecutable(binDir, "rife")
                ?: throw IllegalStateException("Could not resolve RIFE binary (librife_ncnn.so)")

            val args = listOf(
                "-i", framesDir.absolutePath,
                "-o", outputFramesDir.absolutePath,
                "-m", modelDir.absolutePath,
                "-n", targetCount.toString(),
                "-g", "0"
            )

            val env = mutableMapOf<String, String>()
            binDir?.let { env["LD_LIBRARY_PATH"] = it.absolutePath }

            val result = runner.execute(
                executable = executable,
                arguments = args,
                environment = env,
                onProgress = onProgress
            )

            result.getOrThrow()
            outputFramesDir
        }
    }
}
