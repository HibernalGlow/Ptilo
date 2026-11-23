package org.ptilo.core.application

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.domain.DownloadTask
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.download.DownloadPathContext
import org.ptilo.core.domain.download.DownloadPathPlanner
import org.ptilo.core.domain.download.OverwritePolicy
import org.ptilo.core.domain.randomUuidString

enum class MigrationItemStatus {
    READY,
    CONFLICT,
    MISSING_SOURCE,
    UNCHANGED,
}

enum class MigrationConflictResolution {
    SKIP,
    OVERWRITE,
}

data class MigrationPlanItem(
    val taskId: String,
    val workId: Long,
    val title: String,
    val sourcePath: String,
    val targetPath: String,
    val status: MigrationItemStatus,
)

data class MigrationPreview(
    val items: List<MigrationPlanItem>,
    val readyCount: Int,
    val conflictCount: Int,
    val missingCount: Int,
    val unchangedCount: Int,
) {
    val hasMovableItems: Boolean get() = readyCount > 0 || conflictCount > 0
}

@Serializable
data class MigrationJournalEntry(
    val taskId: String,
    val workId: Long,
    val sourcePath: String,
    val targetPath: String,
    val completed: Boolean = false,
    val reverted: Boolean = false,
    val error: String? = null,
)

@Serializable
data class MigrationJournal(
    val journalId: String,
    val createdAt: Long,
    val entries: List<MigrationJournalEntry>,
    val undone: Boolean = false,
)

data class MigrationExecutionReport(
    val journalId: String,
    val movedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val canUndo: Boolean,
)

class DownloadMigrationEngine(
    private val taskRepository: TaskRepository,
    private val fileSystem: PlatformFileSystem,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val journalFilePath: String
        get() = fileSystem.joinPath(fileSystem.defaultConfigDir(), "download_migration_journal.json")

    suspend fun planMigration(
        targetSettings: PtiloSettings,
        overrideRootDir: String? = null,
        metadataLookup: (suspend (Long) -> PixivIllust?)? = null,
        maxTasks: Int = 2000,
    ): MigrationPreview {
        val tasks = taskRepository.listTasks(limit = maxTasks, offset = 0)
            .filter { it.state == DownloadTaskState.COMPLETED && it.destFilePath.isNotBlank() }
        val rootDir = DownloadPathPlanner.resolveRoot(targetSettings.download, overrideRootDir, fileSystem)
        val items = mutableListOf<MigrationPlanItem>()

        for (task in tasks) {
            val sourcePath = task.destFilePath
            val illust = metadataLookup?.invoke(task.workId)
            val context = buildContextForTask(task, illust)
            val ext = task.format.ifBlank {
                sourcePath.substringAfterLast('.', "jpg")
            }
            val planned = DownloadPathPlanner.plan(
                settings = targetSettings.download,
                context = context,
                extension = ext,
                overwrite = OverwritePolicy.Replace,
            )
            val targetPath = fileSystem.joinPath(rootDir, planned.relativePath)
            val status = when {
                !fileSystem.exists(sourcePath) -> MigrationItemStatus.MISSING_SOURCE
                sourcePath == targetPath -> MigrationItemStatus.UNCHANGED
                fileSystem.exists(targetPath) -> MigrationItemStatus.CONFLICT
                else -> MigrationItemStatus.READY
            }
            items.add(
                MigrationPlanItem(
                    taskId = task.taskId,
                    workId = task.workId,
                    title = task.title,
                    sourcePath = sourcePath,
                    targetPath = targetPath,
                    status = status,
                )
            )
        }

        return MigrationPreview(
            items = items,
            readyCount = items.count { it.status == MigrationItemStatus.READY },
            conflictCount = items.count { it.status == MigrationItemStatus.CONFLICT },
            missingCount = items.count { it.status == MigrationItemStatus.MISSING_SOURCE },
            unchangedCount = items.count { it.status == MigrationItemStatus.UNCHANGED },
        )
    }

    fun executeMigration(
        preview: MigrationPreview,
        conflictResolution: MigrationConflictResolution = MigrationConflictResolution.SKIP,
        resumeJournalId: String? = null,
    ): MigrationExecutionReport {
        val existingJournal = resumeJournalId?.let { id -> loadJournal()?.takeIf { it.journalId == id && !it.undone } }
        val completedTaskIds = existingJournal?.entries
            ?.filter { it.completed }
            ?.mapTo(mutableSetOf()) { it.taskId }
            ?: emptySet()

        val journalId = existingJournal?.journalId ?: randomUuidString()
        val entries = mutableListOf<MigrationJournalEntry>()
        var moved = 0
        var skipped = 0
        var failed = 0

        for (item in preview.items) {
            if (item.taskId in completedTaskIds) {
                existingJournal?.entries?.firstOrNull { it.taskId == item.taskId }?.let(entries::add)
                continue
            }
            when (item.status) {
                MigrationItemStatus.UNCHANGED, MigrationItemStatus.MISSING_SOURCE -> {
                    skipped++
                }
                MigrationItemStatus.CONFLICT -> {
                    if (conflictResolution == MigrationConflictResolution.SKIP) {
                        skipped++
                    } else {
                        val ok = moveAndRecord(item, entries)
                        if (ok) moved++ else failed++
                    }
                }
                MigrationItemStatus.READY -> {
                    val ok = moveAndRecord(item, entries)
                    if (ok) moved++ else failed++
                }
            }
        }

        val journal = MigrationJournal(
            journalId = journalId,
            createdAt = existingJournal?.createdAt ?: currentTimeMillis(),
            entries = entries,
            undone = false,
        )
        saveJournal(journal)

        return MigrationExecutionReport(
            journalId = journalId,
            movedCount = moved,
            skippedCount = skipped,
            failedCount = failed,
            canUndo = entries.any { it.completed && !it.reverted },
        )
    }

    fun canUndoLastMigration(): Boolean {
        val journal = loadJournal() ?: return false
        return !journal.undone && journal.entries.any { it.completed && !it.reverted }
    }

    fun undoLastMigration(): MigrationExecutionReport {
        val journal = loadJournal()
            ?: return MigrationExecutionReport("", 0, 0, 0, canUndo = false)
        if (journal.undone) {
            return MigrationExecutionReport(journal.journalId, 0, journal.entries.size, 0, canUndo = false)
        }
        var restored = 0
        var skipped = 0
        var failed = 0
        val updatedEntries = journal.entries.map { entry ->
            if (!entry.completed || entry.reverted) {
                skipped++
                entry
            } else if (!fileSystem.exists(entry.targetPath)) {
                failed++
                entry.copy(error = "目标文件不存在，无法回滚")
            } else {
                val ok = runCatching { fileSystem.moveFile(entry.targetPath, entry.sourcePath) }.getOrDefault(false)
                if (ok) {
                    taskRepository.getTask(entry.taskId)?.let { task ->
                        taskRepository.saveTask(task.copy(destFilePath = entry.sourcePath))
                    }
                    restored++
                    entry.copy(reverted = true, error = null)
                } else {
                    failed++
                    entry.copy(error = "回滚移动失败")
                }
            }
        }
        saveJournal(journal.copy(entries = updatedEntries, undone = failed == 0))
        return MigrationExecutionReport(
            journalId = journal.journalId,
            movedCount = restored,
            skippedCount = skipped,
            failedCount = failed,
            canUndo = failed > 0,
        )
    }

    private fun moveAndRecord(
        item: MigrationPlanItem,
        entries: MutableList<MigrationJournalEntry>,
    ): Boolean {
        val movedOk = runCatching { fileSystem.moveFile(item.sourcePath, item.targetPath) }.getOrDefault(false)
        return if (movedOk) {
            taskRepository.getTask(item.taskId)?.let { task ->
                taskRepository.saveTask(task.copy(destFilePath = item.targetPath))
            }
            entries.add(
                MigrationJournalEntry(
                    taskId = item.taskId,
                    workId = item.workId,
                    sourcePath = item.sourcePath,
                    targetPath = item.targetPath,
                    completed = true,
                )
            )
            true
        } else {
            entries.add(
                MigrationJournalEntry(
                    taskId = item.taskId,
                    workId = item.workId,
                    sourcePath = item.sourcePath,
                    targetPath = item.targetPath,
                    completed = false,
                    error = "移动文件失败，已保留原文件",
                )
            )
            false
        }
    }

    private fun buildContextForTask(task: DownloadTask, illust: PixivIllust?): DownloadPathContext {
        if (illust != null) {
            return DownloadPathContext.fromIllust(
                illust = illust,
                page = 0,
                downloadedAtMillis = task.completedAt ?: task.createdAt,
            )
        }
        val pathLower = task.destFilePath.lowercase()
        val inferredR18 = pathLower.contains("/r-18/") || pathLower.contains("\\r-18\\")
        val inferredR18G = pathLower.contains("/r-18g/") || pathLower.contains("\\r-18g\\")
        val inferredAi = pathLower.contains("/ai/") || pathLower.contains("\\ai\\")
        val inferredAuthorId = Regex("""_(\d+)(?:/|\\)""").find(task.destFilePath)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        return DownloadPathContext(
            id = task.workId,
            title = task.title,
            authorId = inferredAuthorId,
            authorName = task.authorName,
            isR18 = inferredR18 || inferredR18G,
            isR18G = inferredR18G,
            isAi = inferredAi,
            createdAtMillis = task.createdAt,
            downloadedAtMillis = task.completedAt ?: task.createdAt,
        )
    }

    private fun loadJournal(): MigrationJournal? {
        if (!fileSystem.exists(journalFilePath)) return null
        return runCatching {
            json.decodeFromString(MigrationJournal.serializer(), fileSystem.readText(journalFilePath))
        }.getOrNull()
    }

    private fun saveJournal(journal: MigrationJournal) {
        fileSystem.parentPath(journalFilePath)?.let(fileSystem::ensureDirectory)
        fileSystem.writeText(journalFilePath, json.encodeToString(journal))
    }
}
