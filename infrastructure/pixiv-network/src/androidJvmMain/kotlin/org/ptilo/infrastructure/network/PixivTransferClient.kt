package org.ptilo.infrastructure.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.ptilo.core.contracts.DiagnosticItemDto
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.NetworkDiagnosticsGateway
import org.ptilo.core.domain.PtiloSettings
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class PixivDownloadClient : DownloadGateway {

    override suspend fun downloadFile(
        url: String,
        destPath: String,
        settings: PtiloSettings,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<Long> = withContext(Dispatchers.IO) {
        val destFile = File(destPath)
        destFile.parentFile?.mkdirs()
        val partFile = File(destFile.parentFile, "${destFile.name}.part")
        val existingBytes = if (partFile.exists()) partFile.length() else 0L

        val client = PixivNetworkFactory.createImageClient(settings)
        val reqBuilder = Request.Builder().url(url)
        if (existingBytes > 0L) reqBuilder.header("Range", "bytes=$existingBytes-")

        val call = client.newCall(reqBuilder.build())
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException("HTTP ${resp.code}: ${resp.message}"))
                }
                val isPartial = resp.code == 206 && existingBytes > 0L
                val startOffset = if (isPartial) existingBytes else 0L
                if (!isPartial && partFile.exists()) partFile.delete()

                val body = resp.body ?: return@withContext Result.failure(IOException("Empty body"))
                val totalBytes = if (body.contentLength() > 0L) startOffset + body.contentLength() else -1L
                var downloaded = startOffset
                onProgress(downloaded, totalBytes.coerceAtLeast(downloaded))

                val buf = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(partFile, isPartial).use { output ->
                        var lastEmit = 0L
                        while (true) {
                            if (!isActive) {
                                call.cancel()
                                return@withContext Result.failure(IOException("Paused"))
                            }
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L) {
                                lastEmit = now
                                onProgress(downloaded, totalBytes.coerceAtLeast(downloaded))
                            }
                        }
                        output.flush()
                    }
                }
                if (destFile.exists()) destFile.delete()
                if (!partFile.renameTo(destFile)) {
                    partFile.copyTo(destFile, overwrite = true)
                    partFile.delete()
                }
                val finalSize = destFile.length()
                onProgress(finalSize, finalSize)
                Result.success(finalSize)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

class PixivDiagnosticsClient : NetworkDiagnosticsGateway {

    override suspend fun runDiagnostics(settings: PtiloSettings): DiagnosticReportDto = withContext(Dispatchers.IO) {
        val apiClient = PixivNetworkFactory.createApiClient(settings)
        val imageClient = PixivNetworkFactory.createImageClient(settings)

        // 1. App API 连通性 + 提取真实样本图 URL
        val (appApiItem, sampleImageUrl) = probeAppApiAndExtractSample(apiClient)
        // 2. Web API 连通性
        val webApiItem = probe(apiClient, "Web API", "https://www.pixiv.net/", true)
        // 3. 图床握手（走当前 ImageHostMode 重写逻辑）
        val imageHostItem = probe(
            imageClient,
            "Image Host (${settings.imageHostMode.displayName})",
            "https://i.pximg.net/",
            true
        )
        // 4. 样本吞吐测速（优先使用 Walkthrough 返回的真实缩略图，否则回退 Web 静态资源）
        val throughputTarget = sampleImageUrl ?: "https://www.pixiv.net/favicon.ico"
        val throughputItem = probeThroughput(
            client = if (sampleImageUrl != null) imageClient else apiClient,
            name = "Sample Throughput",
            url = throughputTarget
        )

        val items = listOf(appApiItem, webApiItem, imageHostItem, throughputItem)
        DiagnosticReportDto(allSuccess = items.all { it.success }, items = items)
    }

    private fun probeAppApiAndExtractSample(client: okhttp3.OkHttpClient): Pair<DiagnosticItemDto, String?> {
        val url = "https://app-api.pixiv.net/v1/walkthrough/illusts"
        val start = System.currentTimeMillis()
        return try {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                val ms = System.currentTimeMillis() - start
                val bodyStr = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                val sampleUrl = Regex(""""medium"\s*:\s*"(https:[^"]+)"""")
                    .find(bodyStr)
                    ?.groupValues?.getOrNull(1)
                    ?.replace("\\/", "/")
                val ok = resp.code in 200..404
                DiagnosticItemDto("App API", url, ok, ms, resp.code, "HTTP ${resp.code} (${ms}ms)") to sampleUrl
            }
        } catch (e: Exception) {
            val ms = System.currentTimeMillis() - start
            DiagnosticItemDto("App API", url, false, ms, null, "${e.javaClass.simpleName}: ${e.message}") to null
        }
    }

    private fun probe(client: okhttp3.OkHttpClient, name: String, url: String, headOnly: Boolean): DiagnosticItemDto {
        val start = System.currentTimeMillis()
        return try {
            val req = Request.Builder().url(url).apply { if (headOnly) head() else get() }.build()
            client.newCall(req).execute().use { resp ->
                val ms = System.currentTimeMillis() - start
                val ok = resp.code in 200..404
                DiagnosticItemDto(name, url, ok, ms, resp.code, "HTTP ${resp.code} (${ms}ms)")
            }
        } catch (e: Exception) {
            val ms = System.currentTimeMillis() - start
            DiagnosticItemDto(name, url, false, ms, null, "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun probeThroughput(client: okhttp3.OkHttpClient, name: String, url: String): DiagnosticItemDto {
        val start = System.currentTimeMillis()
        return try {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                val bytes = resp.body?.bytes()?.size ?: 0
                val ms = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                val ok = resp.isSuccessful && bytes > 0
                val kbPerSec = (bytes / 1024.0) / (ms / 1000.0)
                val speedText = if (kbPerSec >= 1024.0) {
                    String.format("%.2f MB/s", kbPerSec / 1024.0)
                } else {
                    String.format("%.1f KB/s", kbPerSec)
                }
                DiagnosticItemDto(
                    name = name,
                    targetUrl = url,
                    success = ok,
                    latencyMs = ms,
                    httpStatus = resp.code,
                    message = "HTTP ${resp.code} · ${bytes / 1024}KB · $speedText (${ms}ms)"
                )
            }
        } catch (e: Exception) {
            val ms = System.currentTimeMillis() - start
            DiagnosticItemDto(name, url, false, ms, null, "${e.javaClass.simpleName}: ${e.message}")
        }
    }
}
