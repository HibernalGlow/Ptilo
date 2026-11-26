package org.ptilo.infrastructure.network.shaft

import ceui.pixiv.download.ImageIntegrityValidator
import ceui.pixiv.download.StageStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.PtiloSettings
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Adapts Shaft's staged transfer and integrity gate to Ptilo's shared download contract. */
internal class ShaftDownloadAdapter(
    private val httpClientFactory: (PtiloSettings) -> OkHttpClient
) : DownloadGateway {

    override suspend fun downloadFile(
        url: String,
        destPath: String,
        settings: PtiloSettings,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val destination = File(destPath).canonicalFile
            val lock = destinationLocks[(destination.path.hashCode() and Int.MAX_VALUE) % destinationLocks.size]
            val size = lock.withLock {
                download(url, destination, settings, onProgress)
            }
            Result.success(size)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    private suspend fun download(
        url: String,
        destination: File,
        settings: PtiloSettings,
        onProgress: (Long, Long) -> Unit
    ): Long {
        val fs = org.ptilo.core.domain.defaultPlatformFileSystem()
        val externalStageDir = fs.downloadStageDir(destination.absolutePath)?.let { File(it) }
        val stageDir = externalStageDir ?: requireNotNull(destination.parentFile)
        if (!stageDir.isDirectory && !stageDir.mkdirs() && !stageDir.isDirectory) {
            throw IOException("Cannot create download directory: $stageDir")
        }
        // Android 10+ 公共相册/下载目录在应用私有缓存暂存（哈希防冲突），桌面端与私有目录保持原有同目录 .part 行为。
        val key = if (externalStageDir != null) {
            "${(destination.absolutePath.hashCode() and Int.MAX_VALUE).toString(16)}_${destination.name}"
        } else {
            destination.name
        }
        val part = StageStore.partFile(stageDir, key)
        val metadata = StageStore.metaFile(stageDir, key)
        var manifest = StageStore.readManifest(metadata)
        if ((manifest != null && manifest.url != url) || (metadata.exists() && manifest == null) ||
            (manifest != null && manifest.total >= 0 && part.length() > manifest.total)) {
            clearStage(stageDir, key)
            manifest = null
        }
        val existingBytes = part.length()
        if (part.isFile && manifest != null && manifest.total >= 0 && existingBytes == manifest.total) {
            return commit(stageDir, key, part, destination, metadata, url, manifest.total, externalStageDir != null, onProgress)
        }
        val request = Request.Builder().url(url).apply {
            if (existingBytes > 0) {
                header("Range", "bytes=$existingBytes-")
                if (manifest?.validator != null && manifest.validatorType in validatorTypes) {
                    header("If-Range", manifest.validator)
                }
            }
        }.build()
        val call = httpClientFactory(settings).newCall(request)
        // Await in a separate coroutine so cancellation can close a blocked socket immediately.
        return coroutineScope {
            val worker = async(Dispatchers.IO) {
                transfer(call, stageDir, key, part, metadata, destination, url, existingBytes, externalStageDir != null, onProgress)
            }
            try {
                worker.await()
            } finally {
                call.cancel()
            }
        }
    }

    private suspend fun transfer(
        call: Call,
        directory: File,
        key: String,
        part: File,
        metadata: File,
        destination: File,
        url: String,
        existingBytes: Long,
        usePlatformPublish: Boolean,
        onProgress: (Long, Long) -> Unit
    ): Long {
        val expectedTotal = call.execute().use { response ->
            if (!response.isSuccessful && response.code != 416) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            val decision = StageStore.decideWrite(
                response.code, response.header("Content-Range"), response.body?.contentLength() ?: -1L, existingBytes
            )
            when (decision.mode) {
                StageStore.WriteMode.ABORT -> {
                    clearStage(directory, key)
                    throw IOException("Resume aborted (HTTP ${response.code}), restart fresh")
                }
                StageStore.WriteMode.ALREADY_COMPLETE -> Unit
                StageStore.WriteMode.FRESH, StageStore.WriteMode.APPEND -> {
                    val body = response.body ?: throw IOException("Empty response body")
                    val append = decision.mode == StageStore.WriteMode.APPEND
                    // Opening first ensures a failed fresh transfer cannot retain old complete bytes.
                    FileOutputStream(part, append).use { output ->
                        StageStore.writeManifest(metadata, StageStore.buildManifest(
                            url, response.header("ETag"), response.header("Last-Modified"), decision.total
                        ))
                        body.byteStream().use { input ->
                            var downloaded = decision.startOffset
                            onProgress(downloaded, decision.total.coerceAtLeast(downloaded))
                            val buffer = ByteArray(16 * 1024)
                            var lastEmit = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count == -1) break
                                output.write(buffer, 0, count)
                                downloaded += count
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 120L) {
                                    lastEmit = now
                                    onProgress(downloaded, decision.total.coerceAtLeast(downloaded))
                                }
                            }
                        }
                    }
                }
            }
            decision.total
        }
        return commit(directory, key, part, destination, metadata, url, expectedTotal, usePlatformPublish, onProgress)
    }

    private suspend fun commit(
        stageDir: File,
        key: String,
        part: File,
        destination: File,
        metadata: File,
        url: String,
        expectedTotal: Long,
        usePlatformPublish: Boolean,
        onProgress: (Long, Long) -> Unit
    ): Long {
        currentCoroutineContext().ensureActive()
        val size = part.length()
        if (!part.isFile || (expectedTotal >= 0 && size != expectedTotal)) {
            clearStage(stageDir, key)
            throw IOException("Stage length mismatch: $size != $expectedTotal")
        }
        // DownloadGateway also transfers archives and arbitrary files, including short payloads.
        val imageExtension = url.substringBefore('?').substringAfterLast('.').lowercase()
        if (size >= 8 || imageExtension in imageExtensions || destination.extension.lowercase() in imageExtensions) {
            val integrity = ImageIntegrityValidator.validateAndRepair(part)
            if (!integrity.isValid) {
                clearStage(stageDir, key)
                throw IOException("Image integrity check failed: ${integrity.reason}")
            }
        }
        currentCoroutineContext().ensureActive()
        if (usePlatformPublish) {
            val published = org.ptilo.core.domain.defaultPlatformFileSystem()
                .publishStagedFile(part.absolutePath, destination.absolutePath)
            if (!published) {
                throw IOException("Failed to publish downloaded file to ${destination.absolutePath}")
            }
        } else {
            try {
                Files.move(part.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(part.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            runCatching {
                org.ptilo.core.domain.defaultPlatformFileSystem().notifyMediaScan(destination.absolutePath)
            }
        }
        metadata.delete()
        onProgress(size, size)
        return size
    }

    private fun clearStage(directory: File, key: String) {
        StageStore.clear(directory, key)
        if (StageStore.partFile(directory, key).exists() || StageStore.metaFile(directory, key).exists()) {
            throw IOException("Cannot clear download stage for $key")
        }
    }

    private companion object {
        val destinationLocks = Array(64) { Mutex() }
        val validatorTypes = setOf(StageStore.VALIDATOR_ETAG, StageStore.VALIDATOR_LASTMOD)
        val imageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp")
    }
}
