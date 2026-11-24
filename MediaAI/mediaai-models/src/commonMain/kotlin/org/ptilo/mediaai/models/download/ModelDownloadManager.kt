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

            var currentUrl = urlString
            var connection: HttpURLConnection
            var redirectCount = 0
            while (true) {
                val url = URL(currentUrl)
                connection = url.openConnection() as HttpURLConnection
                connection.setRequestProperty("User-Agent", "Ptilo-MediaAI/1.0")
                connection.connectTimeout = 15000
                connection.readTimeout = 30000
                connection.instanceFollowRedirects = true
                val responseCode = connection.responseCode
                if (responseCode in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirected with code $responseCode but missing Location header")
                    currentUrl = location
                    connection.disconnect()
                    redirectCount++
                    if (redirectCount > 5) throw IllegalStateException("Too many redirects: $redirectCount")
                } else {
                    break
                }
            }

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
