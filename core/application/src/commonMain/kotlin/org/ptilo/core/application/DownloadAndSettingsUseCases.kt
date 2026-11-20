package org.ptilo.core.application

import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.DownloadTask
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.NetworkDiagnosticsGateway
import org.ptilo.core.domain.PixivGateway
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
    suspend fun downloadIllustration(
        illustId: Long,
        outputDir: String? = null,
        executeNow: Boolean = true
    ): PtiloResponse<DownloadTaskDto> {
        val settings = settingsRepository.load()
        val illust = runCatching { pixivGateway.getIllustDetail(settings, illustId) }.getOrElse { err ->
            return PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "获取插画详情失败", retryable = true)
        }
        val urls = illust.pageUrls
        if (urls.isEmpty()) {
            return PtiloResponse.failure(ErrorCode.NOT_FOUND, "作品 #$illustId 未包含可下载的图片地址")
        }

        val dir = resolveDownloadDir(settings, outputDir)
        val safeTitle = illust.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "illust_$illustId" }
        val taskId = randomUuidString()
        val files = mutableListOf<FileOutputInfo>()
        var totalDownloaded = 0L

        val firstUrl = urls.first()
        val firstExt = firstUrl.substringAfterLast('.', "jpg").substringBefore('?').take(4)
        val firstPath = fileSystem.joinPath(dir, buildFileName(settings, illustId, safeTitle, 0, firstExt))

        var task = DownloadTask(
            taskId = taskId,
            workId = illustId,
            title = illust.title,
            authorName = illust.user.name,
            workType = "illust",
            sourceUrl = firstUrl,
            destFilePath = firstPath,
            format = firstExt,
            state = if (executeNow) DownloadTaskState.RUNNING else DownloadTaskState.QUEUED
        )
        taskRepository.saveTask(task)

        if (!executeNow) {
            return PtiloResponse.success(task.toDto(), PtiloMeta(command = "download.illustration"))
        }

        for ((index, url) in urls.withIndex()) {
            val ext = url.substringAfterLast('.', "jpg").substringBefore('?').take(4)
            val destPath = fileSystem.joinPath(dir, buildFileName(settings, illustId, safeTitle, index, ext))
            val res = downloadGateway.downloadFile(url, destPath, settings) { downloaded, total ->
                val updated = task.copy(
                    downloadedBytes = totalDownloaded + downloaded,
                    totalBytes = totalDownloaded + total.coerceAtLeast(downloaded),
                    state = DownloadTaskState.RUNNING
                )
                taskRepository.saveTask(updated)
            }
            if (res.isFailure) {
                val failed = task.copy(
                    state = DownloadTaskState.FAILED,
                    errorMessage = res.exceptionOrNull()?.message ?: "下载失败"
                )
                taskRepository.saveTask(failed)
                return PtiloResponse.failure(
                    code = ErrorCode.NETWORK_ERROR,
                    message = failed.errorMessage ?: "下载失败",
                    retryable = true,
                    meta = PtiloMeta(command = "download.illustration")
                )
            }
            val bytes = res.getOrDefault(fileSystem.fileSize(destPath))
            totalDownloaded += bytes
            files.add(FileOutputInfo(path = destPath, format = ext, sizeBytes = bytes))
        }

        task = task.copy(
            downloadedBytes = totalDownloaded,
            totalBytes = totalDownloaded,
            state = DownloadTaskState.COMPLETED,
            completedAt = currentTimeMillis()
        )
        taskRepository.saveTask(task)
        return PtiloResponse.success(task.toDto(files), PtiloMeta(command = "download.illustration"))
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
        val results = mutableListOf<DownloadTaskDto>()
        for (illust in paged.items.take(limit)) {
            val resp = downloadIllustration(illust.id, outputDir, executeNow = true)
            resp.data?.let { results.add(it) }
        }
        return PtiloResponse.success(
            data = PagedResult(items = results, nextCursor = paged.nextCursor),
            meta = PtiloMeta(command = "download.user")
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
            val res = downloadIllustration(t.workId, fileSystem.parentPath(t.destFilePath), executeNow = true)
            retried.add(res.data ?: reset.toDto())
        }
        return PtiloResponse.success(retried, PtiloMeta(command = "tasks.retry"))
    }

    private fun resolveDownloadDir(settings: PtiloSettings, overrideDir: String?): String {
        val target = when {
            !overrideDir.isNullOrBlank() -> overrideDir
            settings.desktopDownloadDir.isNotBlank() -> settings.desktopDownloadDir
            else -> fileSystem.defaultDownloadsDir()
        }
        return fileSystem.ensureDirectory(target)
    }

    private fun buildFileName(settings: PtiloSettings, id: Long, title: String, page: Int, ext: String): String {
        return settings.fileNameTemplate
            .replace("{id}", id.toString())
            .replace("{title}", title)
            .replace("{page}", page.toString()) + ".$ext"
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
            createdAt = createdAt
        )
    }
}

class SettingsUseCases(
    private val settingsRepository: SettingsRepository,
    private val diagnosticsGateway: NetworkDiagnosticsGateway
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

    fun exportJson(includeDesktop: Boolean = true): PtiloResponse<Map<String, String>> {
        val settings = settingsRepository.load()
        val json = ShaftSettingsCompat.exportToJson(settings, includeDesktopSection = includeDesktop)
        return PtiloResponse.success(
            data = mapOf("json" to json),
            meta = PtiloMeta(command = "settings.export")
        )
    }

    fun importJson(rawJson: String): PtiloResponse<Map<String, Int>> {
        val result = ShaftSettingsCompat.importFromJson(rawJson)
        settingsRepository.save(result.settings)
        return PtiloResponse.success(
            data = mapOf(
                "preservedUnknownFields" to result.preservedUnknownFields,
                "strippedSensitiveKeys" to result.strippedSensitiveKeys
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
