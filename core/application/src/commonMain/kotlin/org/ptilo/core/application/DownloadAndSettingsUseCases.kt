package org.ptilo.core.application

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.DownloadTask
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.NetworkDiagnosticsGateway
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.randomUuidString
import org.ptilo.infrastructure.config.ShaftSettingsCompat

class DownloadAndTaskUseCases(
    private val pixivGateway: PixivGateway,
    private val downloadGateway: DownloadGateway,
    private val taskRepository: TaskRepository,
    private val settingsRepository: SettingsRepository,
    private val fileSystem: PlatformFileSystem = defaultPlatformFileSystem()
) {
    private val illustrationPaths = IllustrationDownloadPaths(fileSystem)
    private val illustrationCaptions = IllustrationCaptionExports(fileSystem)
    private val semaphoreMutex = Mutex()
    private var cachedSemaphore: Pair<Int, Semaphore>? = null

    private suspend fun getSemaphore(permits: Int): Semaphore {
        val count = permits.coerceAtLeast(1)
        return semaphoreMutex.withLock {
            val cached = cachedSemaphore
            if (cached != null && cached.first == count) {
                cached.second
            } else {
                val sem = Semaphore(count)
                cachedSemaphore = count to sem
                sem
            }
        }
    }

    private data class PageDownloadResult(
        val index: Int,
        val path: String,
        val format: String,
        val sizeBytes: Long,
        val failure: Throwable? = null
    )

    suspend fun downloadIllustration(
        illustId: Long,
        outputDir: String? = null,
        executeNow: Boolean = true,
        illustDetail: PixivIllust? = null,
        sharedSemaphore: Semaphore? = null,
    ): PtiloResponse<DownloadTaskDto> {
        val settings = settingsRepository.load()
        val illust = illustDetail ?: runCatching { pixivGateway.getIllustDetail(settings, illustId) }.getOrElse { err ->
            return PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取插画详情失败", retryable = true)
        }
        val allUrls = illust.pageUrls
        if (allUrls.isEmpty()) {
            return PtiloResponse.failure(ErrorCode.NOT_FOUND, "作品 #$illustId 未包含可下载的图片地址")
        }

        // Respect settings.directDownloadAllImage: if false, download page 0 only; if true, all pages
        val urls = if (!settings.directDownloadAllImage) {
            listOf(allUrls.first())
        } else {
            allUrls
        }

        val dir = resolveDownloadDir(settings, outputDir, illust)
        val taskId = randomUuidString()

        val firstPage = IllustrationDownloadPage(urls.first(), 0)
        val firstPath = illustrationPaths.canonicalPath(settings, illust, dir, firstPage)

        var task = DownloadTask(
            taskId = taskId,
            workId = illustId,
            title = illust.title,
            authorName = illust.user.name,
            workType = "illust",
            sourceUrl = firstPage.url,
            destFilePath = firstPath,
            format = firstPage.extension,
            state = if (executeNow) DownloadTaskState.RUNNING else DownloadTaskState.QUEUED
        )
        taskRepository.saveTask(task)

        if (!executeNow) {
            return PtiloResponse.success(task.toDto(), PtiloMeta(command = "download.illustration"))
        }

        val caption = try {
            illustrationCaptions.export(illust, settings, outputDir)?.also { cap ->
                onDownloadPathIo { fileSystem.notifyMediaScan(cap.path, "text/plain") }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null // A failed sidecar must not stop the illustration download.
        }

        // Respect settings.autoPostLikeWhenDownload: call pixivGateway.postLike if enabled
        if (settings.autoPostLikeWhenDownload) {
            runCatching { pixivGateway.postLike(settings, illustId) }
        }

        val semaphore = sharedSemaphore ?: getSemaphore(settings.downloadConcurrentTasks)
        val progressChannel = Channel<Pair<Int, Pair<Long, Long>>>(Channel.UNLIMITED)
        val pageDownloadedBytes = LongArray(urls.size)
        val pageTotalBytes = LongArray(urls.size)

        val pageResults = coroutineScope {
            val progressJob = launch {
                for ((idx, prog) in progressChannel) {
                    pageDownloadedBytes[idx] = prog.first
                    pageTotalBytes[idx] = prog.second
                    val sumDownloaded = pageDownloadedBytes.sum()
                    val sumTotal = pageTotalBytes.sum()
                    val updated = task.copy(
                        downloadedBytes = sumDownloaded,
                        totalBytes = sumTotal,
                        state = DownloadTaskState.RUNNING
                    )
                    taskRepository.saveTask(updated)
                }
            }

            val results = urls.mapIndexed { index, url ->
                async {
                    val page = IllustrationDownloadPage(url, index)
                    try {
                        semaphore.withPermit {
                            illustrationPaths.withDestination(settings, illust, dir, page) { destination ->
                                val path = destination.path
                                if (destination.skip) {
                                    val bytes = onDownloadPathIo { fileSystem.fileSize(path) }
                                    PageDownloadResult(index, path, page.extension, bytes)
                                } else {
                                    val download = downloadGateway.downloadFile(url, path, settings) { downloaded, total ->
                                        progressChannel.trySend(index to (downloaded to total))
                                    }
                                    val bytes = if (download.isSuccess && settings.writeTagsToImageExif &&
                                        writeImageKeywords(path, illust.tags.map { it.name })
                                    ) {
                                        fileSystem.fileSize(path).takeIf { it > 0L } ?: download.getOrThrow()
                                    } else {
                                        download.getOrDefault(0L)
                                    }
                                    if (download.isSuccess) {
                                        onDownloadPathIo {
                                            val mime = when (page.extension.lowercase()) {
                                                "jpg", "jpeg" -> "image/jpeg"
                                                "png" -> "image/png"
                                                "gif" -> "image/gif"
                                                "webp" -> "image/webp"
                                                else -> "image/jpeg"
                                            }
                                            fileSystem.notifyMediaScan(path, mime)
                                        }
                                    }
                                    PageDownloadResult(index, path, page.extension, bytes, download.exceptionOrNull())
                                }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (e: Exception) {
                        PageDownloadResult(index, firstPath, page.extension, 0L, e)
                    }
                }
            }.awaitAll()

            progressChannel.close()
            progressJob.join()
            results
        }

        val firstFailure = pageResults.firstOrNull { it.failure != null }
        if (firstFailure != null) {
            val failed = task.copy(
                state = DownloadTaskState.FAILED,
                errorMessage = firstFailure.failure?.message ?: "下载失败"
            )
            taskRepository.saveTask(failed)
            return PtiloResponse.failure(
                code = ErrorCode.NETWORK_ERROR,
                message = failed.errorMessage ?: "下载失败",
                retryable = true,
                meta = PtiloMeta(command = "download.illustration")
            )
        }

        val files = pageResults.map { FileOutputInfo(path = it.path, format = it.format, sizeBytes = it.sizeBytes) } +
            listOfNotNull(caption)
        val totalDownloaded = pageResults.sumOf { it.sizeBytes }

        task = task.copy(
            destFilePath = files.first().path,
            downloadedBytes = totalDownloaded,
            totalBytes = totalDownloaded,
            state = DownloadTaskState.COMPLETED,
            completedAt = currentTimeMillis()
        )
        taskRepository.saveTask(task)
        return PtiloResponse.success(task.toDto(files), PtiloMeta(command = "download.illustration"))
    }

    suspend fun exportIllustrationCaption(
        illustId: Long,
        outputDir: String? = null,
        illustDetail: PixivIllust? = null,
    ): PtiloResponse<FileOutputInfo> {
        val meta = PtiloMeta(command = "download.caption")
        val settings = settingsRepository.load()
        val illust = try {
            illustDetail ?: pixivGateway.getIllustDetail(settings, illustId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return PtiloResponse.failure(ErrorCode.NETWORK_ERROR, error.message ?: "无法读取作品简介", true, meta = meta)
        }
        return try {
            val file = illustrationCaptions.export(illust, settings, outputDir, manual = true)
                ?: return PtiloResponse.failure(ErrorCode.NOT_FOUND, "作品没有简介", meta = meta)
            onDownloadPathIo { fileSystem.notifyMediaScan(file.path, "text/plain") }
            PtiloResponse.success(file, meta)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            PtiloResponse.failure(ErrorCode.IO_ERROR, error.message ?: "无法保存作品简介", meta = meta)
        }
    }

    suspend fun downloadUserIllustrations(
        userId: Long,
        limit: Int = 20,
        outputDir: String? = null
    ): PtiloResponse<PagedResult<DownloadTaskDto>> {
        val settings = settingsRepository.load()
        val paged = runCatching { pixivGateway.getUserIllusts(settings, userId) }.getOrElse { err ->
            return PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取画师作品列表失败", retryable = true)
        }
        val items = paged.items.take(limit)
        val semaphore = getSemaphore(settings.downloadConcurrentTasks)
        val results = coroutineScope {
            items.map { illust ->
                async {
                    val resp = downloadIllustration(
                        illustId = illust.id,
                        outputDir = outputDir,
                        executeNow = true,
                        illustDetail = illust,
                        sharedSemaphore = semaphore
                    )
                    resp.data
                }
            }.awaitAll().filterNotNull()
        }
        return PtiloResponse.success(
            data = PagedResult(items = results, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "download.user")
        )
    }

    suspend fun downloadIllustrations(
        illustIds: List<Long>,
        outputDir: String? = null
    ): PtiloResponse<PagedResult<DownloadTaskDto>> {
        val uniqueIds = illustIds.distinct()
        if (uniqueIds.isEmpty()) {
            return PtiloResponse.success(
                data = PagedResult(items = emptyList(), nextCursor = null),
                meta = PtiloMeta(command = "download.batch")
            )
        }
        val settings = settingsRepository.load()
        val semaphore = getSemaphore(settings.downloadConcurrentTasks)
        val results = coroutineScope {
            uniqueIds.map { id ->
                async {
                    downloadIllustration(
                        illustId = id,
                        outputDir = outputDir,
                        executeNow = true,
                        sharedSemaphore = semaphore
                    ).data
                }
            }.awaitAll().filterNotNull()
        }
        return PtiloResponse.success(
            data = PagedResult(items = results, nextCursor = null),
            meta = PtiloMeta(command = "download.batch")
        )
    }

    fun listTasks(limit: Int = 50, offset: Int = 0): PtiloResponse<PagedResult<DownloadTaskDto>> {
        val list = taskRepository.listTasks(limit, offset).map { it.toDto() }
        return PtiloResponse.success(
            data = PagedResult(items = list, nextCursor = null),
            meta = PtiloMeta(command = "tasks.list")
        )
    }

    fun getTaskStatus(taskId: String): PtiloResponse<DownloadTaskDto> {
        val task = taskRepository.getTask(taskId)
            ?: return PtiloResponse.failure(ErrorCode.NOT_FOUND, "未找到任务: $taskId")
        return PtiloResponse.success(task.toDto(), PtiloMeta(command = "tasks.status"))
    }

    fun cancelTask(taskId: String): PtiloResponse<DownloadTaskDto> {
        val task = taskRepository.getTask(taskId)
            ?: return PtiloResponse.failure(ErrorCode.NOT_FOUND, "未找到任务: $taskId")
        val updated = task.copy(state = DownloadTaskState.CANCELLED)
        taskRepository.saveTask(updated)
        return PtiloResponse.success(updated.toDto(), PtiloMeta(command = "tasks.cancel"))
    }

    fun pauseTask(taskId: String): PtiloResponse<DownloadTaskDto> {
        val task = taskRepository.getTask(taskId)
            ?: return PtiloResponse.failure(ErrorCode.NOT_FOUND, "未找到任务: $taskId")
        val updated = task.copy(state = DownloadTaskState.PAUSED)
        taskRepository.saveTask(updated)
        return PtiloResponse.success(updated.toDto(), PtiloMeta(command = "tasks.pause"))
    }

    suspend fun resumeTask(taskId: String): PtiloResponse<DownloadTaskDto> {
        val task = taskRepository.getTask(taskId)
            ?: return PtiloResponse.failure(ErrorCode.NOT_FOUND, "未找到任务: $taskId")
        val reset = task.copy(state = DownloadTaskState.QUEUED, errorMessage = null)
        taskRepository.saveTask(reset)
        return downloadIllustration(task.workId, executeNow = true)
    }

    suspend fun retryTask(taskId: String? = null): PtiloResponse<List<DownloadTaskDto>> {
        val tasksToRetry = if (!taskId.isNullOrBlank()) {
            val task = taskRepository.getTask(taskId)
                ?: return PtiloResponse.failure(ErrorCode.NOT_FOUND, "未找到任务: $taskId")
            listOf(task)
        } else {
            taskRepository.listTasks(100, 0).filter {
                it.state == DownloadTaskState.FAILED || it.state == DownloadTaskState.CANCELLED
            }
        }
        val retried = mutableListOf<DownloadTaskDto>()
        for (t in tasksToRetry) {
            val reset = t.copy(state = DownloadTaskState.QUEUED, errorMessage = null)
            taskRepository.saveTask(reset)
            val res = downloadIllustration(t.workId, executeNow = true)
            retried.add(res.data ?: reset.toDto())
        }
        return PtiloResponse.success(retried, PtiloMeta(command = "tasks.retry"))
    }

    private fun resolveDownloadDir(
        settings: PtiloSettings,
        overrideDir: String?,
        illust: PixivIllust? = null
    ): String {
        val base = illustrationDownloadRoot(settings, overrideDir, fileSystem)
        return fileSystem.ensureDirectory(base)
    }

    private fun DownloadTask.toDto(files: List<FileOutputInfo> = emptyList()): DownloadTaskDto {
        val effectiveFiles = if (files.isNotEmpty()) {
            files
        } else {
            if (fileSystem.exists(destFilePath)) {
                listOf(FileOutputInfo(destFilePath, format, fileSystem.fileSize(destFilePath)))
            } else {
                emptyList()
            }
        }
        return DownloadTaskDto(
            taskId = taskId,
            workId = workId,
            title = title,
            workType = workType,
            state = state.name,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            files = effectiveFiles,
            errorMessage = errorMessage,
            createdAt = createdAt,
            authorName = authorName,
            sourceUrl = sourceUrl,
            destFilePath = destFilePath
        )
    }
}

class SettingsUseCases(
    private val settingsRepository: SettingsRepository,
    private val diagnosticsGateway: NetworkDiagnosticsGateway,
    private val accountRepository: AccountRepository
) {
    fun get(key: String): PtiloResponse<Map<String, String>> {
        val settings = settingsRepository.load()
        val value = ShaftSettingsCompat.getByKey(settings, key)
            ?: return PtiloResponse.failure(ErrorCode.NOT_FOUND, "未知配置项: $key")
        return PtiloResponse.success(
            data = mapOf("key" to key, "value" to value),
            meta = PtiloMeta(command = "settings.get")
        )
    }

    fun set(key: String, value: String): PtiloResponse<Map<String, String>> {
        val current = settingsRepository.load()
        val updated = ShaftSettingsCompat.setByKey(current, key, value)
            ?: return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "配置项不存在或值无效: $key = $value")
        settingsRepository.save(updated)
        return PtiloResponse.success(
            data = mapOf("key" to key, "value" to value),
            meta = PtiloMeta(command = "settings.set")
        )
    }

    fun exportJson(includeDesktop: Boolean = true, includeAccount: Boolean = false): PtiloResponse<Map<String, String>> {
        val settings = settingsRepository.load()
        val account = if (includeAccount) accountRepository.getActiveAccount() else null
        val json = ShaftSettingsCompat.exportToJson(settings, includeDesktopSection = includeDesktop, account = account)
        return PtiloResponse.success(
            data = mapOf("json" to json),
            meta = PtiloMeta(command = "settings.export")
        )
    }

    fun importJson(rawJson: String): PtiloResponse<Map<String, Int>> {
        val result = ShaftSettingsCompat.importFromJson(rawJson)
        settingsRepository.save(result.settings)
        val restoredAccount = result.account?.let { account ->
            accountRepository.saveAndActivate(account)
            1
        } ?: 0
        return PtiloResponse.success(
            data = mapOf(
                "preservedUnknownFields" to result.preservedUnknownFields,
                "strippedSensitiveKeys" to result.strippedSensitiveKeys,
                "restoredAccount" to restoredAccount
            ),
            meta = PtiloMeta(command = "settings.import")
        )
    }

    suspend fun runDiagnostics(): PtiloResponse<DiagnosticReportDto> {
        val settings = settingsRepository.load()
        val report = diagnosticsGateway.runDiagnostics(settings)
        return PtiloResponse.success(report, PtiloMeta(command = "settings.diagnostics"))
    }
}
