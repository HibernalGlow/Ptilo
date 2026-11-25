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

    /**
     * MediaAI 全量内置/可下载模型目录，便于 UI 统一展示与巡检。
     */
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

    /**
     * 统计指定模型已占用的本地磁盘字节数（未就绪或不存在时返回 0）。
     */
    fun getInstalledSizeBytes(baseDir: File, model: DownloadableModel): Long {
        val modelDir = File(baseDir, model.assetDir)
        if (!modelDir.exists() || !modelDir.isDirectory) return 0L
        return modelDir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    /**
     * 删除已下载的本地模型目录与残留临时包。
     */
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

    /**
     * 若本地源码或上游中存在打包模型资产，自动同步至 baseDir，避免重复网络下载。
     */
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

            val rawUrl = model.downloadUrl
                ?: return@withContext Result.failure(
                    IllegalStateException("Model ${model.displayName} has no download URL and is not bundled.")
                )
            val urlString = urlTransformer(rawUrl)

            baseDir.mkdirs()
            val isZip = rawUrl.endsWith(".zip", ignoreCase = true)

            var currentUrl = urlString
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
                    throw IllegalStateException("HTTP $responseCode while downloading ${model.displayName}")
                } else {
                    break
                }
            }

            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L

            try {
                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(32768)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            coroutineContext.ensureActive()
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            onProgress(
                                TaskProgress(
                                    current = downloadedBytes.toFloat(),
                                    total = if (totalBytes > 0) totalBytes.toFloat() else 0f,
                                    stage = "Downloading ${model.displayName}..."
                                )
                            )
                        }
                    }
                }
            } finally {
                connection.disconnect()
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

                // 若 zip 内包含单层同名子目录，自动展平到 targetDir，确保 modelFiles 直接命中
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
