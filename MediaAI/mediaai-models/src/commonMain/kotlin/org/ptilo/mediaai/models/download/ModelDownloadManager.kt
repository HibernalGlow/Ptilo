package org.ptilo.mediaai.models.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.ptilo.mediaai.core.task.TaskProgress
import org.ptilo.mediaai.models.ComicTextDetectorModel
import org.ptilo.mediaai.models.DownloadableModel
import org.ptilo.mediaai.models.MangaOcrModel
import org.ptilo.mediaai.models.RembgModel
import org.ptilo.mediaai.models.RifeModel
import org.ptilo.mediaai.models.TranslationModel
import org.ptilo.mediaai.models.UpscaleModel
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

object ModelDownloadManager {

    val allCatalogModels: List<DownloadableModel> = buildList {
        addAll(UpscaleModel.entries)
        addAll(RembgModel.entries)
        addAll(RifeModel.entries)
        addAll(ComicTextDetectorModel.entries)
        addAll(MangaOcrModel.entries)
        addAll(TranslationModel.entries)
    }

    fun getDefaultModelDir(): File {
        val home = System.getProperty("user.home") ?: "."
        return File(home, ".ptilo/models")
    }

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

    fun getInstalledSizeBytes(baseDir: File, model: DownloadableModel): Long {
        val modelDir = File(baseDir, model.assetDir)
        if (!modelDir.exists() || !modelDir.isDirectory) return 0L
        return modelDir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    fun deleteModel(baseDir: File, model: DownloadableModel): Boolean {
        val modelDir = File(baseDir, model.assetDir)
        val tempFile = File(baseDir, "${model.assetDir}_download.part")
        val stagingDir = File(baseDir, "${model.assetDir}_staging")
        tempFile.delete()
        stagingDir.deleteRecursively()
        return if (modelDir.exists()) modelDir.deleteRecursively() else true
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

    fun copyBundledModelsIfPresent(baseDir: File): Int {
        val searchRoots = listOf(
            File("upstream/pixiv-shaft/app/src/main/assets/models"),
            File("../upstream/pixiv-shaft/app/src/main/assets/models")
        )
        var copiedCount = 0
        for (root in searchRoots) {
            if (root.exists() && root.isDirectory) {
                val subDirs = root.listFiles { f -> f.isDirectory } ?: emptyArray()
                for (sub in subDirs) {
                    val dest = File(baseDir, sub.name)
                    if (!dest.exists() || (dest.list()?.isEmpty() == true)) {
                        sub.copyRecursively(dest, overwrite = false)
                        copiedCount++
                    }
                }
            }
        }
        return copiedCount
    }

    suspend fun downloadAndExtract(
        baseDir: File,
        model: DownloadableModel,
        expectedSha256: String? = null,
        urlTransformer: (String) -> String = { it },
        onProgress: (TaskProgress) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val targetDir = File(baseDir, model.assetDir)
        val tempFile = File(baseDir, "${model.assetDir}_download.part")
        val stagingDir = File(baseDir, "${model.assetDir}_staging")
        try {
            if (isModelReady(baseDir, model)) {
                onProgress(TaskProgress(1f, 1f, "Model already cached"))
                return@withContext Result.success(targetDir)
            }

            baseDir.mkdirs()

            // 多文件直链下载模式（如 Real-ESRGAN / Real-CUGAN / U2Net-P 的 .bin + .param）
            if (model.downloadUrl.isNullOrBlank() && model.downloadFileUrls.isNotEmpty()) {
                stagingDir.deleteRecursively()
                stagingDir.mkdirs()
                val entries = model.downloadFileUrls.entries.toList()
                var cumulativeBytes = 0L
                entries.forEachIndexed { idx, (fileName, rawUrl) ->
                    coroutineContext.ensureActive()
                    val destFile = File(stagingDir, fileName)
                    destFile.parentFile?.mkdirs()
                    downloadSingleUrlToFile(
                        rawUrl = rawUrl,
                        urlTransformer = urlTransformer,
                        destFile = destFile,
                        stageLabel = "Downloading ${model.displayName} (${idx + 1}/${entries.size})..."
                    ) { read, total ->
                        val stepTotal = if (total > 0L) total else 0L
                        onProgress(
                            TaskProgress(
                                current = (cumulativeBytes + read).toFloat(),
                                total = if (stepTotal > 0L) (cumulativeBytes + stepTotal).toFloat() else 0f,
                                stage = "Downloading ${model.displayName} ($fileName)..."
                            )
                        )
                    }
                    cumulativeBytes += destFile.length()
                }

                targetDir.deleteRecursively()
                targetDir.mkdirs()
                stagingDir.copyRecursively(targetDir, overwrite = true)
                stagingDir.deleteRecursively()

                if (!isModelReady(baseDir, model)) {
                    targetDir.deleteRecursively()
                    throw IllegalStateException("Downloaded files for ${model.displayName} are incomplete")
                }

                onProgress(TaskProgress(1f, 1f, "Ready"))
                return@withContext Result.success(targetDir)
            }

            val rawUrl = model.downloadUrl
                ?: return@withContext Result.failure(
                    IllegalStateException("Model ${model.displayName} has no download URL.")
                )
            val isZip = rawUrl.endsWith(".zip", ignoreCase = true)

            downloadSingleUrlToFile(
                rawUrl = rawUrl,
                urlTransformer = urlTransformer,
                destFile = tempFile,
                stageLabel = "Downloading ${model.displayName}..."
            ) { read, total ->
                onProgress(
                    TaskProgress(
                        current = read.toFloat(),
                        total = if (total > 0L) total.toFloat() else 0f,
                        stage = "Downloading ${model.displayName}..."
                    )
                )
            }

            coroutineContext.ensureActive()

            if (expectedSha256 != null) {
                val actualSha256 = computeSha256(tempFile)
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    tempFile.delete()
                    throw IllegalStateException("SHA-256 mismatch for ${model.displayName}: expected $expectedSha256, got $actualSha256")
                }
            }

            if (isZip) {
                onProgress(TaskProgress(1f, 1f, "Extracting ${model.displayName}..."))
                stagingDir.deleteRecursively()
                stagingDir.mkdirs()
                val canonicalStaging = stagingDir.canonicalPath
                ZipInputStream(FileInputStream(tempFile)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        coroutineContext.ensureActive()
                        val outFile = File(stagingDir, entry.name)
                        if (!outFile.canonicalPath.startsWith(canonicalStaging)) {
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

                val effectiveSource = resolveExtractedRoot(stagingDir, model)
                targetDir.deleteRecursively()
                targetDir.mkdirs()
                effectiveSource.copyRecursively(targetDir, overwrite = true)
                stagingDir.deleteRecursively()
            } else {
                targetDir.mkdirs()
                val finalFile = File(targetDir, model.modelFiles.firstOrNull() ?: tempFile.name)
                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
            }

            if (!isModelReady(baseDir, model)) {
                targetDir.deleteRecursively()
                throw IllegalStateException("Extracted archive for ${model.displayName} is missing required files: ${model.modelFiles.joinToString()}")
            }

            onProgress(TaskProgress(1f, 1f, "Ready"))
            Result.success(targetDir)
        } catch (ce: CancellationException) {
            tempFile.delete()
            stagingDir.deleteRecursively()
            throw ce
        } catch (t: Throwable) {
            tempFile.delete()
            stagingDir.deleteRecursively()
            Result.failure(t)
        }
    }

    private suspend fun downloadSingleUrlToFile(
        rawUrl: String,
        urlTransformer: (String) -> String,
        destFile: File,
        stageLabel: String,
        onBytes: (read: Long, total: Long) -> Unit
    ) {
        var currentUrl = urlTransformer(rawUrl)
        var connection: HttpURLConnection
        var redirectCount = 0
        while (true) {
            coroutineContext.ensureActive()
            val url = URL(currentUrl)
            connection = url.openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", "Ptilo-MediaAI/1.0")
            connection.connectTimeout = 15000
            connection.readTimeout = 45000
            connection.instanceFollowRedirects = true
            val responseCode = connection.responseCode
            if (responseCode in 300..399) {
                val location = connection.getHeaderField("Location")
                    ?: throw IllegalStateException("Redirected with code $responseCode but missing Location header")
                currentUrl = location
                connection.disconnect()
                redirectCount++
                if (redirectCount > 5) throw IllegalStateException("Too many redirects: $redirectCount")
            } else if (responseCode !in 200..299) {
                connection.disconnect()
                throw IllegalStateException("HTTP $responseCode ($stageLabel)")
            } else {
                break
            }
        }

        val totalBytes = connection.contentLengthLong
        var downloadedBytes = 0L
        try {
            connection.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(32768)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        coroutineContext.ensureActive()
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        onBytes(downloadedBytes, totalBytes)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun resolveExtractedRoot(stagingDir: File, model: DownloadableModel): File {
        val directMatch = model.modelFiles.all { File(stagingDir, it).isFile }
        if (directMatch) return stagingDir
        val subDirs = stagingDir.listFiles()?.filter { it.isDirectory }.orEmpty()
        for (sub in subDirs) {
            if (model.modelFiles.all { File(sub, it).isFile }) return sub
        }
        return stagingDir
    }
}
