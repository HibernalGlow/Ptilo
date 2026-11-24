package org.ptilo.mediaai.models.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.mediaai.core.task.TaskProgress
import org.ptilo.mediaai.models.DownloadableModel
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object ModelDownloadManager {

    fun isModelReady(baseDir: File, model: DownloadableModel): Boolean {
        val modelDir = File(baseDir, model.assetDir)
        if (!modelDir.exists() || !modelDir.isDirectory) return false
        return model.modelFiles.all { fileName ->
            val file = File(modelDir, fileName)
            file.exists() && file.length() > 0
        }
    }

    fun getModelDir(baseDir: File, model: DownloadableModel): File {
        return File(baseDir, model.assetDir)
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16384)
            var n: Int
            while (fis.read(buf).also { n = it } != -1) {
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun downloadAndExtract(
        baseDir: File,
        model: DownloadableModel,
        expectedSha256: String? = null,
        onProgress: (TaskProgress) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val targetDir = File(baseDir, model.assetDir)
            if (isModelReady(baseDir, model)) {
                onProgress(TaskProgress(1f, 1f, "Model already cached"))
                return@runCatching targetDir
            }

            val urlString = model.downloadUrl
                ?: throw IllegalStateException("Model ${model.displayName} has no download URL and is not bundled.")

            targetDir.mkdirs()
            val isZip = urlString.endsWith(".zip", ignoreCase = true)
            val tempFile = File(baseDir, "${model.assetDir}_download.part")

            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 30000

            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(32768)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0) {
                            onProgress(
                                TaskProgress(
                                    current = downloadedBytes.toFloat(),
                                    total = totalBytes.toFloat(),
                                    stage = "Downloading ${model.displayName}..."
                                )
                            )
                        }
                    }
                }
            }

            if (expectedSha256 != null) {
                val actualSha256 = computeSha256(tempFile)
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    tempFile.delete()
                    throw IllegalStateException("SHA-256 mismatch for ${model.displayName}: expected $expectedSha256, got $actualSha256")
                }
            }

            if (isZip) {
                onProgress(TaskProgress(1f, 1f, "Extracting ${model.displayName}..."))
                val canonicalTarget = targetDir.canonicalPath
                ZipInputStream(FileInputStream(tempFile)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val outFile = File(targetDir, entry.name)
                        if (!outFile.canonicalPath.startsWith(canonicalTarget)) {
                            throw SecurityException("Zip entry is outside target dir: ${entry.name}")
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                zis.copyTo(fos)
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                tempFile.delete()
            } else {
                val finalFile = File(targetDir, model.modelFiles.firstOrNull() ?: tempFile.name)
                tempFile.renameTo(finalFile)
            }

            onProgress(TaskProgress(1f, 1f, "Ready"))
            targetDir
        }
    }
}
